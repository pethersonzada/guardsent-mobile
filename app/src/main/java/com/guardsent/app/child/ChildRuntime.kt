package com.guardsent.app.child

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.guardsent.app.MainActivity
import com.guardsent.app.GuardState
import com.guardsent.app.UsageGuardService
import com.guardsent.app.queryHideableApps
import com.guardsent.app.HiddenAppsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A restriction policy applies only to selectable apps, never system recovery apps. */
internal fun childRestrictedPackages(state: ChildSessionResult, eligible: Set<String>): Set<String> =
    when (state) {
        ChildSessionResult.Idle -> emptySet()
        is ChildSessionResult.Running -> if (state.session.expired) eligible else eligible - state.session.allowedPackages
        else -> eligible // Unreadable state is not an authorized end.
    }

internal fun childSessionNeedsManagement(state: ChildSessionResult): Boolean = state != ChildSessionResult.Idle

internal fun isGuardsentHome(context: Context): Boolean = try {
    context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
} catch (_: SecurityException) { false } catch (_: IllegalStateException) { false }

/**
 * One runtime per process, shared by Activity, launcher and foreground service.
 * PIN work and durable checkpoints run off the main thread. The projected
 * policy can be checked synchronously even when the periodic job is delayed.
 */
internal class ChildRuntime private constructor(private val context: Context) {
    companion object {
        @Volatile private var instance: ChildRuntime? = null
        fun get(context: Context): ChildRuntime =
            instance ?: synchronized(this) {
                instance ?: ChildRuntime(context.applicationContext).also { instance = it }
            }
        internal const val CHANNEL = "guardsent_child_time"
        private const val NOTIFICATION_ID = 21
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val gate = Mutex()
    private val bootCount = readChildClock(context).bootCount
    private val power = context.getSystemService(PowerManager::class.java)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private val sessions = ChildSessionRepository(ChildSessionPreferences(context))
    private val profiles = MonitoringProfileStore(context)
    private val biometricKeys = AndroidParentBiometricKeys()
    private val biometricGate = ParentBiometricGate(biometricKeys)
    private val pins = ParentPinRepository(ParentPinPreferences(context),
        ParentPinCrypto(AndroidParentPinSealer()), biometricKeys)
    private val controller = ParentSessionController(sessions, pins, ::clock, ::interactiveUnlocked)
    private val mutableState = MutableStateFlow(sessions.read())
    val state = mutableState.asStateFlow()
    private val mutableHomeRoleHeld = MutableStateFlow(isGuardsentHome(context))
    val homeRoleHeld = mutableHomeRoleHeld.asStateFlow()

    fun refreshHomeRole() {
        mutableHomeRoleHeld.value = isGuardsentHome(context)
    }
    private val mutablePinStatus = MutableStateFlow(pins.status())
    val pinStatus = mutablePinStatus.asStateFlow()
    private val mutableRecoveryConfigured = MutableStateFlow(pins.recoveryConfigured())
    val recoveryConfigured = mutableRecoveryConfigured.asStateFlow()
    private val mutableBiometricEnabled = MutableStateFlow(pins.biometricId() != null)
    val biometricEnabled = mutableBiometricEnabled.asStateFlow()

    private fun refreshCredentialState() {
        mutablePinStatus.value = pins.status()
        mutableRecoveryConfigured.value = pins.recoveryConfigured()
        mutableBiometricEnabled.value = pins.biometricId() != null
    }
    @Volatile private var recoveryPending = mutableState.value is ChildSessionResult.Running

    private val screenEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            scope.launch { checkpoint() }
        }
    }

    init {
        // Register the channel before setup so the corresponding settings exist.
        try {
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL, "Tempo do modo criança", NotificationManager.IMPORTANCE_DEFAULT))
        } catch (_: SecurityException) { }
        catch (_: IllegalStateException) { }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        // Application context and process-lifetime scope; no Activity is retained.
        ContextCompat.registerReceiver(context, screenEvents, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        scope.launch { checkpoint() }
        scope.launch {
            state.map(::childSessionNeedsManagement).distinctUntilChanged().collectLatest { active ->
                if (active) while (isActive) {
                    refreshHomeRole()
                    delay(2_000L)
                }
            }
        }
        scope.launch {
            state.map { it is ChildSessionResult.Running && !it.session.expired && !it.session.unlimited || it == ChildSessionResult.PersistenceFailed }
                .distinctUntilChanged().collectLatest { shouldTick ->
                    if (shouldTick) while (isActive) {
                        delay(2_000L)
                        checkpoint()
                    }
                }
        }
    }

    private fun clock() = ChildClock(SystemClock.elapsedRealtime(), System.currentTimeMillis().coerceAtLeast(0L), bootCount)
    private fun interactiveUnlocked(): Boolean = power?.isInteractive == true && keyguard?.isKeyguardLocked == false

    fun projected(): ChildSessionResult {
        val value = state.value
        if (value !is ChildSessionResult.Running || value.session.expired || value.session.unlimited) return value
        val tick = ChildSessionEngine.tick(value.session, clock(), interactiveUnlocked(), recoveryPending)
        return value.copy(session = tick.session)
    }

    fun restrictions(eligible: Set<String>): Set<String> = childRestrictedPackages(projected(), eligible)

    fun needsManagement(): Boolean = childSessionNeedsManagement(projected())

    suspend fun checkpoint() = withContext(Dispatchers.IO) {
        gate.withLock {
            val saved = state.value
            if (saved == ChildSessionResult.Idle || saved == ChildSessionResult.Corrupt ||
                (saved is ChildSessionResult.Running && (saved.session.expired || saved.session.unlimited))) return@withLock
            val result = controller.checkpoint()
            mutableState.value = result
            if (result is ChildSessionResult.Running || result == ChildSessionResult.Idle) recoveryPending = false
            if (result is ChildSessionResult.Running) {
                if (result.justExpired) notifyTime("Tempo encerrado")
                else result.warningMinutes?.let { notifyTime(if (it == 1) "Falta 1 minuto" else "Faltam $it minutos") }
            }
        }
    }

    /** Caller must be in the initial, natively authenticated configuration screen. */
    suspend fun configurePin(pin: CharArray): ParentPinResult = try {
        withContext(Dispatchers.IO) {
            gate.withLock {
                if (state.value != ChildSessionResult.Idle) return@withLock ParentPinResult.Unavailable
                pins.configure(pin).also { refreshCredentialState() }
            }
        }
    } finally { pin.fill('\u0000') }

    suspend fun changePin(old: CharArray, new: CharArray): ParentPinResult = try {
        withContext(Dispatchers.IO) {
            gate.withLock {
                if (state.value != ChildSessionResult.Idle) return@withLock ParentPinResult.Unavailable
                pins.change(old, new, clock()).also { refreshCredentialState() }
            }
        }
    } finally { old.fill('\u0000'); new.fill('\u0000') }

    suspend fun setBiometric(pin: CharArray, enabled: Boolean): ParentPinResult = try {
        withContext(Dispatchers.IO) {
            gate.withLock {
                if (state.value != ChildSessionResult.Idle) return@withLock ParentPinResult.Unavailable
                pins.setBiometric(pin, enabled, clock()).also { refreshCredentialState() }
            }
        }
    } finally { pin.fill('\u0000') }

    suspend fun prepareBiometric(action: ParentBiometricAction): ParentBiometricRequest? =
        withContext(Dispatchers.IO) {
            gate.withLock {
                val active = controller.read() as? ChildSessionResult.Running ?: return@withLock null
                if (!ChildSessionEngine.matches(active.session, action.ticket)) return@withLock null
                val key = pins.biometricId() ?: return@withLock null
                biometricGate.prepare(action, key, clock().elapsedMillis)
            }
        }

    fun cancelBiometric(request: ParentBiometricRequest) = biometricGate.cancel(request)

    suspend fun completeBiometric(request: ParentBiometricRequest, cipher: javax.crypto.Cipher?): ParentSessionActionResult =
        withContext(Dispatchers.IO) {
            gate.withLock { publishAction(controller.completeBiometric(biometricGate, request, cipher)) }
        }

    suspend fun setRecovery(pin: CharArray, code: CharArray): ParentPinResult = try {
        withContext(Dispatchers.IO) {
            gate.withLock {
                if (state.value != ChildSessionResult.Idle) return@withLock ParentPinResult.Unavailable
                pins.setRecovery(pin, code, clock()).also { refreshCredentialState() }
            }
        }
    } finally { pin.fill('\u0000'); code.fill('\u0000') }

    suspend fun revokeRecovery(pin: CharArray): ParentPinResult = try {
        withContext(Dispatchers.IO) {
            gate.withLock {
                if (state.value != ChildSessionResult.Idle) return@withLock ParentPinResult.Unavailable
                pins.revokeRecovery(pin, clock()).also { refreshCredentialState() }
            }
        }
    } finally { pin.fill('\u0000') }

    /** A successful recovery changes the credential only, even if the session is expired. */
    suspend fun recoverPin(code: CharArray, newPin: CharArray): ParentPinResult = try {
        withContext(Dispatchers.IO) {
            gate.withLock {
                pins.recover(code, newPin, clock()).also { refreshCredentialState() }
            }
        }
    } finally { code.fill('\u0000'); newPin.fill('\u0000') }

    suspend fun readProfiles(): List<MonitoringProfile> = withContext(Dispatchers.IO) {
        gate.withLock { profiles.read() }
    }

    /** Changing a saved policy requires the parental PIN and an idle session. */
    suspend fun saveProfile(pin: CharArray, profile: MonitoringProfile, expected: MonitoringProfile?): ParentPinResult = try {
        withContext(Dispatchers.IO) {
            gate.withLock {
                fun eligible(): Boolean = try {
                    val stored = profiles.read()
                    val visible = queryHideableApps(context).mapTo(mutableSetOf()) { it.packageName } -
                        HiddenAppsStore.effectiveHidden(context)
                    MonitoringProfilePolicy.canSave(stored, profile) &&
                        MonitoringProfilePolicy.matchesEditSnapshot(profile, expected, stored) &&
                        profile.allowedPackages.isNotEmpty() && profile.allowedPackages.all { it in visible }
                } catch (_: Exception) { false }
                if (!eligible()) return@withLock ParentPinResult.Unavailable
                mutateProfileWhenAuthorized(controller.read(), { pins.verify(pin, clock()) }) {
                    eligible() && profiles.save(profile, expected)
                }
            }
        }
    } finally { pin.fill('\u0000') }

    /** Deleting a template never changes an active child session. */
    suspend fun deleteProfile(pin: CharArray, id: String): ParentPinResult = try {
        withContext(Dispatchers.IO) {
            gate.withLock {
                if (id.isBlank()) return@withLock ParentPinResult.Unavailable
                mutateProfileWhenAuthorized(controller.read(), { pins.verify(pin, clock()) }) {
                    profiles.delete(id)
                }
            }
        }
    } finally { pin.fill('\u0000') }

    suspend fun start(pin: CharArray, mode: ChildTimeMode, allowed: Set<String>, minutes: Int?): ParentSessionActionResult =
        action(pin) { startValidated(pin, mode, allowed, minutes) }

    /** A saved profile must still match the approved snapshot when the PIN is submitted. */
    suspend fun startProfile(pin: CharArray, profile: MonitoringProfile): ParentSessionActionResult = action(pin) {
        if (!profileMatchesStored(profile)) ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest)
        else startValidated(pin, profile.timeMode, profile.allowedPackages, profile.durationMinutes) {
            profileMatchesStored(profile)
        }
    }

    private fun profileMatchesStored(profile: MonitoringProfile): Boolean = try {
        MonitoringProfilePolicy.canStart(profile, profiles.read(),
            queryHideableApps(context).mapTo(mutableSetOf()) { it.packageName } - HiddenAppsStore.effectiveHidden(context))
    } catch (_: Exception) { false }

    private fun startValidated(
        pin: CharArray, mode: ChildTimeMode, allowed: Set<String>, minutes: Int?,
        extraCheck: () -> Boolean = { true }
    ): ParentSessionActionResult {
        val selection = allowed.toSet()
        fun eligible(): Boolean = try {
            val visible = queryHideableApps(context).mapTo(mutableSetOf()) { it.packageName } - HiddenAppsStore.effectiveHidden(context)
            isGuardsentHome(context) && GuardState.connected.value && !GuardState.degraded.value && UsageGuardService.hasUsageAccess(context) &&
                Settings.canDrawOverlays(context) && selection.isNotEmpty() && selection.all { it in visible } && extraCheck()
        } catch (_: Exception) { false }
        if (!eligible()) return ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest)
        return controller.start(pin, mode, selection, minutes, ::eligible)
    }

    suspend fun authorizeHomeChange(ticket: ChildSessionTicket, pin: CharArray): ParentPinResult = try {
        withContext(Dispatchers.IO) {
            gate.withLock { controller.authorizeHomeChange(ticket, pin) }
        }
    } finally { pin.fill('\u0000') }

    suspend fun extend(ticket: ChildSessionTicket, minutes: Int, pin: CharArray): ParentSessionActionResult =
        action(pin) { controller.extend(ticket, minutes, pin) }

    suspend fun end(ticket: ChildSessionTicket, pin: CharArray): ParentSessionActionResult =
        action(pin) { controller.end(ticket, pin) }

    suspend fun updateAllowed(ticket: ChildSessionTicket, pin: CharArray, allowed: Set<String>): ParentSessionActionResult =
        action(pin) {
            val selection = allowed.toSet()
            fun eligible(): Boolean = try {
                val visible = queryHideableApps(context).mapTo(mutableSetOf()) { it.packageName } - HiddenAppsStore.effectiveHidden(context)
                selection.isNotEmpty() && selection.all { it in visible }
            } catch (_: Exception) { false }
            if (!eligible()) ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest)
            else controller.updateAllowed(ticket, pin, selection, ::eligible)
        }

    private fun publishAction(result: ParentSessionActionResult): ParentSessionActionResult {
        // Only publish a new session state after durable mutation.
        val outcome = (result as? ParentSessionActionResult.Session)?.result
        when (outcome) {
            is ChildSessionResult.Running -> {
                mutableState.value = requireNotNull(outcome)
                recoveryPending = false
                if (outcome.justExpired) notifyTime("Tempo encerrado")
                else outcome.warningMinutes?.let { notifyTime(if (it == 1) "Falta 1 minuto" else "Faltam $it minutos") }
            }
            ChildSessionResult.Idle -> {
                mutableState.value = outcome
                recoveryPending = false
            }
            ChildSessionResult.PersistenceFailed -> {
                val durable = controller.read()
                mutableState.value = if (durable == ChildSessionResult.Idle) durable else ChildSessionResult.PersistenceFailed
            }
            ChildSessionResult.Corrupt -> mutableState.value = ChildSessionResult.Corrupt
            else -> Unit
        }
        refreshCredentialState()
        return result
    }

    private suspend fun action(pin: CharArray, operation: () -> ParentSessionActionResult): ParentSessionActionResult =
        try {
            withContext(Dispatchers.IO) {
                gate.withLock { publishAction(operation()) }
            }
        } finally { pin.fill('\u0000') }

    private fun notifyTime(message: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!com.guardsent.app.notificationsAvailable(context, CHANNEL)) return
        try {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Tempo do modo criança", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(context, 21, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            manager.notify(NOTIFICATION_ID, Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("Modo criança").setContentText(message)
                .setContentIntent(open).setAutoCancel(true).build())
        } catch (_: SecurityException) { /* Permission may have changed while publishing. */ }
        catch (_: IllegalStateException) { /* Notification service can be unavailable during transition. */ }
    }
}
