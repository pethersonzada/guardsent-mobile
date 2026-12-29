package com.guardsent.app

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import android.provider.Settings
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.ImageView
import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.guardsent.app.child.ChildRuntime

/**
 * Experimental user-started foreground monitor. Uses only usage-event package names.
 * No accessibility, screen capture or node inspection. Automatic Activity launch is
 * best-effort and may be restricted by Android background-start policies.
 */
class UsageGuardService : Service() {
    companion object {
        internal const val CHANNEL = "guardsent_monitor"
        private const val NOTIFICATION_ID = 20
        const val ACTION_AUTH_SCREEN_VISIBLE = "com.guardsent.app.AUTH_SCREEN_VISIBLE"
        const val ACTION_AUTHENTICATED = "com.guardsent.app.AUTHENTICATED"
        const val ACTION_AUTH_CANCELLED = "com.guardsent.app.AUTH_CANCELLED"
        fun hasUsageAccess(context: Context): Boolean {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val windowManager by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
    private val usage by lazy { getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager }
    private var overlay: View? = null
    private var overlayPackage: String? = null
    private var overlaySession: Long = -1L
    private var autoAuthFocusListener: ViewTreeObserver.OnWindowFocusChangeListener? = null
    private var autoAuthFocusObserver: ViewTreeObserver? = null
    private var autoAuthDetachListener: View.OnAttachStateChangeListener? = null
    private var autoAuthFrame: Runnable? = null
    private val overlayHealth = OverlayHealthTracker()
    private var lastHealthNotificationState: String? = null
    private var lastNotificationVisibilityCheck = -1L
    private var notificationVisible = false
    private var permissionHealthDegraded = false
    private var permissionRecoveryStart: Long? = null

    /** Diagnóstico de falhas persistentes sem conceder acesso ao aplicativo. */
    private fun publishOverlayHealth() {
        val degraded = permissionHealthDegraded ||
            overlayHealth.status == OverlayHealthTracker.Status.DEGRADED
        val state = when {
            permissionHealthDegraded -> "permissions"
            overlayHealth.status == OverlayHealthTracker.Status.DEGRADED -> "overlay"
            else -> "normal"
        }
        GuardState.monitoringDegraded(degraded)
        if (!running) return
        val now = SystemClock.elapsedRealtime()
        if (lastNotificationVisibilityCheck < 0L || now - lastNotificationVisibilityCheck >= 5_000L ||
            lastHealthNotificationState != state && notificationVisible) {
            lastNotificationVisibilityCheck = now
            notificationVisible = monitoringNotificationsAvailable(this)
        }
        if (!notificationVisible) {
            lastHealthNotificationState = null
            return
        }
        if (lastHealthNotificationState == state) return
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(if (degraded) "Guardsent: proteção indisponível" else "Guardsent monitorando")
            .setContentText(when {
                permissionHealthDegraded -> "Não foi possível confirmar o monitoramento. Revise as permissões na Guardsent."
                overlayHealth.status == OverlayHealthTracker.Status.DEGRADED -> "Falha ao exibir o bloqueio. Abra a Guardsent para verificar."
                else -> "Toque para gerenciar a proteção"
            })
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        try {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, notification)
            lastHealthNotificationState = state
        } catch (_: SecurityException) {
            // Notification permission can change independently of monitoring access.
            // Keep the state uncached so the next health update can retry.
            lastHealthNotificationState = null
        } catch (_: IllegalArgumentException) {
            // OEM notification implementations can reject a channel or notification
            // while the user changes notification settings.
            lastHealthNotificationState = null
        } catch (_: IllegalStateException) {
            // A notification service transition must not terminate the guard loop.
            lastHealthNotificationState = null
        }
    }

    private fun clearOverlayHealthIfUnblocked() {
        if (GuardState.machine.blockedPackage() != null) return
        overlayHealth.clear()
        publishOverlayHealth()
    }
    private var running = false
    private var awaitingAuthWindow = false
    private var autoAuthAttemptedSession = -1L
    private var authVisibleSession = -1L
    private var receiverRegistered = false
    private var screenWasUnavailable = false
    private var initialReconciliationPending = true
    private var lastPollElapsed: Long? = null
    private var lastForegroundPackage: String? = null
    private val eventCursor = ForegroundEventCursor()
    // Reutilizado pelo loop serializado no Handler principal, sem alocação a cada consulta.
    private val reusableUsageEvent = UsageEvents.Event()
    private val childRuntime by lazy { ChildRuntime.get(this) }
    private var childEligible = emptySet<String>()
    private var childCatalogAt = -1L
    private val inactiveScreenPollMillis = 5_000L

    private fun refreshParentalPolicy(elapsed: Long): Boolean {
        if (!childRuntime.needsManagement()) {
            childCatalogAt = -1L
            childEligible = emptySet()
            return GuardState.machine.updateParentalRestricted(emptySet())
        }
        if (childCatalogAt < 0L || elapsed < childCatalogAt || elapsed - childCatalogAt >= 3_000L) {
            childEligible = queryHideableApps(this).mapTo(mutableSetOf()) { it.packageName }
            childCatalogAt = elapsed
        }
        return GuardState.machine.updateParentalRestricted(childRuntime.restrictions(childEligible))
    }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val screenEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenUnavailable()
                Intent.ACTION_SCREEN_ON -> if (running) {
                    handler.removeCallbacks(poll)
                    handler.post(poll)
                }
            }
        }
    }
    private val authWindowTimeout = Runnable {
        if (awaitingAuthWindow) {
            awaitingAuthWindow = false
            if (GuardState.machine.blockedPackage() != null) showOverlay()
        }
    }
    private val poll = object : Runnable {
        override fun run() {
            if (!running) return
            // AppOps/Settings can throw while permissions or user profiles change.
            // Treat an unreadable permission state as unavailable, not as a crash.
            val permissionsAvailable = try {
                hasUsageAccess(this@UsageGuardService) &&
                    Settings.canDrawOverlays(this@UsageGuardService)
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalStateException) {
                false
            }
            if (!permissionsAvailable) {
                if (!permissionHealthDegraded) {
                    permissionHealthDegraded = true
                    permissionRecoveryStart = System.currentTimeMillis().let { now ->
                        reconciliationQueryStart(now, maxOf(0L, now - 15_000L), eventCursor.lastTimestamp)
                    }
                    invalidateTemporaryAccess()
                }
                publishOverlayHealth()
                handler.postDelayed(this, 750L)
                return
            }
            if (permissionHealthDegraded) {
                // Do not advertise recovery before the usage query succeeds.
                // Replaying from the permission gap must survive a failed query.
                eventCursor.reset()
                lastPollElapsed = null
                lastForegroundPackage = null
                invalidateTemporaryAccess()
            }
            try {
                val elapsed = SystemClock.elapsedRealtime()
                val previousPoll = lastPollElapsed
                lastPollElapsed = elapsed
                if (power?.isInteractive != true || keyguard?.isKeyguardLocked != false) {
                    onScreenUnavailable()
                    // Tela apagada: aguarda o broadcast de despertar, com verificação periódica de reserva.
                    // Keyguard visível com tela ligada mantém a cadência rápida para não atrasar desbloqueios.
                    val delay = if (power?.isInteractive == true) 750L else inactiveScreenPollMillis
                    handler.postDelayed(this, delay)
                    return
                }
                // O catálogo de apps só é necessário durante o monitoramento ativo.
                // Evita consultas ao PackageManager com a tela apagada ou bloqueada.
                val parentalPolicyChanged = refreshParentalPolicy(elapsed)
                val now = System.currentTimeMillis()
                val clockReset = eventCursor.lastTimestamp?.let { now < it } == true
                if (clockReset) eventCursor.reset()
                // A long pause (e.g. suspend or delayed service) can conceal transitions.
                // Never preserve a temporary release over an unobserved gap.
                val gap = previousPoll != null && (elapsed < previousPoll || elapsed - previousPoll > 3_000L)
                val reconcile = initialReconciliationPending || screenWasUnavailable || gap || clockReset || permissionRecoveryStart != null
                screenWasUnavailable = false
                val authTargetBeforeReconcile = GuardState.machine.blockedPackage()
                if (reconcile) invalidateTemporaryAccess()

                // Include transitions missed while permissions were revoked. A fixed
                // 15-second window can miss an app that stayed open during recovery.
                val recoveryStart = permissionRecoveryStart
                val normalStart = eventCursor.queryStart(now, 15_000L)
                val reconcileStart = when {
                    initialReconciliationPending -> initialReconciliationQueryStart(now)
                    reconcile -> reconciliationQueryStart(now, normalStart, eventCursor.lastTimestamp)
                    else -> normalStart
                }
                val start = recoveryQueryStart(now, reconcileStart, recoveryStart)
                val events = usage.queryEvents(start, now)
                    ?: throw IllegalStateException("Usage events unavailable")
                val event = reusableUsageEvent
                val batch = mutableListOf<ForegroundEvent>()
                val transitions = if (reconcile) mutableListOf<ActivityTransition>() else null
                while (events.hasNextEvent()) {
                    events.getNextEvent(event)
                    val resumed = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                    val departed = event.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                        event.eventType == UsageEvents.Event.ACTIVITY_STOPPED
                    if (!resumed && !departed) continue
                    val foregroundPackage = event.packageName ?: continue
                    // The authentication Activity shares our package and must not
                    // masquerade as a departure from the currently protected app.
                    val className = event.className.orEmpty()
                    val isUnlockWindow = foregroundPackage == packageName && className == UnlockActivity::class.java.name
                    if (isUnlockWindow) {
                        transitions?.add(ActivityTransition(event.timeStamp, foregroundPackage, className, resumed))
                        continue
                    }
                    if (foregroundPackage == packageName &&
                        className != MainActivity::class.java.name &&
                        className != GuardHomeActivity::class.java.name
                    ) continue
                    transitions?.add(ActivityTransition(event.timeStamp, foregroundPackage, className, resumed))
                    if (resumed) {
                        batch.add(ForegroundEvent(event.timeStamp, foregroundPackage, event.className.orEmpty()))
                    }
                }
                val accepted = eventCursor.consume(batch)
                val reconciledPackage = if (reconcile) reconciledForegroundPackage(transitions.orEmpty(),
                    packageName, UnlockActivity::class.java.name, authTargetBeforeReconcile) else null
                // An empty or inconclusive replay after permission loss is not proof of recovery.
                // Keep the warning and retry on the next poll until an active window is observed.
                if (permissionHealthDegraded && reconcile && reconciledPackage == null) {
                    publishOverlayHealth()
                    handler.postDelayed(this, 750L)
                    return
                }
                // Keep the startup replay pending until a usage query has completed.
                initialReconciliationPending = false
                permissionRecoveryStart = null
                if (permissionHealthDegraded) permissionHealthDegraded = false
                var action = GuardMachine.Decision.IGNORE
                if (reconcile) {
                    // Historical resumes can belong to apps that have already left.
                    // Reconcile only the final active activity, never replay old blocks.
                    lastForegroundPackage = reconciledPackage
                    action = GuardState.machine.onForeground(lastForegroundPackage)
                } else {
                    for (foreground in accepted) {
                        lastForegroundPackage = foreground.packageName
                        val decision = GuardState.machine.onForeground(foreground.packageName)
                        if (decision != GuardMachine.Decision.IGNORE) action = decision
                    }
                    if (accepted.isEmpty() && (parentalPolicyChanged ||
                            GuardState.machine.needsForegroundReevaluation(lastForegroundPackage))) {
                        action = GuardState.machine.onForeground(lastForegroundPackage)
                    }
                }
                if (GuardState.machine.relockIfDue() == GuardMachine.Decision.SHOW) {
                    action = GuardMachine.Decision.SHOW
                }
                // Android can detach an overlay externally. Do not treat an old
                // View reference as proof that the protected content is covered.
                if (overlay?.isAttachedToWindow == false) hideOverlay()
                // Process all state transitions, but update the window only for
                // the final state. Never flash a historical app's overlay.
                when (action) {
                    GuardMachine.Decision.SHOW -> showOverlay()
                    GuardMachine.Decision.HIDE -> {
                        authVisibleSession = -1L
                        hideOverlay()
                        clearOverlayHealthIfUnblocked()
                    }
                    GuardMachine.Decision.IGNORE -> {
                        val blocked = GuardState.machine.blockedPackage()
                        if (blocked == null) {
                            if (overlay != null) hideOverlay()
                            clearOverlayHealthIfUnblocked()
                        }
                        else if (blocked != null && overlay == null && !awaitingAuthWindow &&
                            authVisibleSession != GuardState.machine.blockedSession()) {
                            // A transient WindowManager failure must not release a session.
                            showOverlay()
                        }
                    }
                }
            } catch (_: SecurityException) {
                // Usage access can be revoked between the permission check and
                // queryEvents. Do not silently discard the foreground warning.
                if (!permissionHealthDegraded) {
                    permissionHealthDegraded = true
                    permissionRecoveryStart = System.currentTimeMillis().let { now ->
                        reconciliationQueryStart(now, maxOf(0L, now - 15_000L), eventCursor.lastTimestamp)
                    }
                    invalidateTemporaryAccess()
                    publishOverlayHealth()
                }
            } catch (_: IllegalStateException) {
                // The usage-event provider can become unavailable during profile changes.
                if (!permissionHealthDegraded) {
                    permissionHealthDegraded = true
                    permissionRecoveryStart = System.currentTimeMillis().let { now ->
                        reconciliationQueryStart(now, maxOf(0L, now - 15_000L), eventCursor.lastTimestamp)
                    }
                    invalidateTemporaryAccess()
                    publishOverlayHealth()
                }
            }
            publishOverlayHealth()
            handler.postDelayed(this, 750L)
        }
    }

    private fun invalidateTemporaryAccess() {
        GuardState.machine.reset()
        authVisibleSession = -1L
        hideOverlay()
        clearOverlayHealthIfUnblocked()
    }

    private fun onScreenUnavailable() {
        if (!screenWasUnavailable) {
            screenWasUnavailable = true
            invalidateTemporaryAccess()
        }
    }

    override fun onCreate() {
        super.onCreate()
        GuardState.initialize(this)
        val screenFilter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenEvents, screenFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
        val notifications = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Monitoramento Guardsent", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_AUTH_SCREEN_VISIBLE) {
            val target = intent.getStringExtra(UnlockActivity.EXTRA_PACKAGE)
            val session = intent.getLongExtra(UnlockActivity.EXTRA_BLOCK_SESSION, -1L)
            if (target != null &&
                session >= 0 &&
                GuardState.machine.blockedPackage() == target &&
                GuardState.machine.blockedSession() == session
            ) {
                authVisibleSession = session
                awaitingAuthWindow = false
                handler.removeCallbacks(authWindowTimeout)
                hideOverlay()
            }
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_AUTHENTICATED) {
            val session = intent.getLongExtra(UnlockActivity.EXTRA_BLOCK_SESSION, -1L)
            // A queued success from an earlier prompt must not dismiss a new block.
            if (session >= 0 && GuardState.machine.blockedSession() == session &&
                GuardState.machine.blockedPackage() == null
            ) {
                authVisibleSession = -1L
                hideOverlay()
                clearOverlayHealthIfUnblocked()
            }
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_AUTH_CANCELLED) {
            val target = intent.getStringExtra(UnlockActivity.EXTRA_PACKAGE)
            val session = intent.getLongExtra(UnlockActivity.EXTRA_BLOCK_SESSION, -1L)
            // A stale Activity must not interrupt a newer authentication session.
            if (target != null && session >= 0 &&
                GuardState.machine.blockedPackage() == target &&
                GuardState.machine.blockedSession() == session
            ) {
                authVisibleSession = -1L
                awaitingAuthWindow = false
                handler.removeCallbacks(authWindowTimeout)
                val canRestoreOverlay = try {
                    hasUsageAccess(this) && Settings.canDrawOverlays(this)
                } catch (_: SecurityException) {
                    false
                } catch (_: IllegalStateException) {
                    false
                }
                if (canRestoreOverlay) showOverlay()
            }
            return START_NOT_STICKY
        }
        val permitted = try {
            hasUsageAccess(this) && Settings.canDrawOverlays(this)
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
        if (!permitted) {
            if (running) {
                // A duplicate start while permissions are missing must not stop recovery.
                handler.removeCallbacks(poll)
                handler.post(poll)
                return START_NOT_STICKY
            }
            stopSelf()
            return START_NOT_STICKY
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Guardsent monitorando")
            .setContentText("Toque para gerenciar a proteção")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        try {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (_: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        } catch (_: IllegalStateException) {
            stopSelf()
            return START_NOT_STICKY
        }
        lastHealthNotificationState = null
        lastNotificationVisibilityCheck = -1L
        if (!running) {
            permissionHealthDegraded = false
            running = true
            GuardState.serviceConnected(true)
            handler.post(poll)
        } else {
            publishOverlayHealth()
        }
        return START_NOT_STICKY
    }

    private fun showOverlay() {
        val blockedPackage = GuardState.machine.blockedPackage() ?: return
        val blockedSession = GuardState.machine.blockedSession()
        overlayHealth.begin(blockedPackage, blockedSession)
        val parentalBlock = GuardState.machine.isParentalRestricted(blockedPackage)
        // A default phone or home app can change between catalog refreshes.
        if (parentalBlock && blockedPackage in recoveryPackages(this)) {
            childEligible = childEligible - blockedPackage
            GuardState.machine.updateParentalRestricted(childRuntime.restrictions(childEligible))
            if (GuardState.machine.onForeground(blockedPackage) == GuardMachine.Decision.SHOW) showOverlay()
            else hideOverlay()
            return
        }
        if (screenWasUnavailable || power?.isInteractive != true || keyguard?.isKeyguardLocked != false ||
            authVisibleSession == blockedSession
        ) return
        // A different protected app needs a fresh overlay and accessibility label.
        // Never keep the previous app's icon or controls on the new lock session.
        if (overlay != null && (overlayPackage != blockedPackage || overlaySession != blockedSession)) {
            hideOverlay()
        }
        if (overlay != null) {
            overlayHealth.attached(blockedPackage, blockedSession)
            publishOverlayHealth()
            if (awaitingAuthWindow) return
            val view = overlay ?: return
            val params = view.layoutParams as? WindowManager.LayoutParams ?: return
            if (params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0) {
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                try {
                    windowManager.updateViewLayout(view, params)
                } catch (_: IllegalArgumentException) {
                    overlayHealth.attachmentFailed(blockedPackage, blockedSession)
                    publishOverlayHealth()
                    hideOverlay()
                } catch (_: SecurityException) {
                    overlayHealth.attachmentFailed(blockedPackage, blockedSession)
                    publishOverlayHealth()
                    hideOverlay()
                } catch (_: IllegalStateException) {
                    overlayHealth.attachmentFailed(blockedPackage, blockedSession)
                    publishOverlayHealth()
                    hideOverlay()
                }
            }
            return
        }
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density + 0.5f).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            setBackgroundColor(Color.BLACK)
        }
        fun action(label: String, primary: Boolean, click: () -> Unit): TextView =
            TextView(this).apply {
                text = label
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(if (primary) Color.BLACK else Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                minHeight = dp(54)
                isClickable = true
                isFocusable = true
                background = GradientDrawable().apply {
                    cornerRadius = dp(18).toFloat()
                    setColor(if (primary) Color.WHITE else Color.rgb(28, 28, 30))
                    if (!primary) setStroke(dp(1), Color.rgb(75, 75, 79))
                }
                setOnClickListener { click() }
            }
        fun addAction(view: TextView) {
            layout.addView(view, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) })
        }
        blockedPackage.let { target ->
            try {
                layout.addView(ImageView(this).apply {
                    setImageDrawable(packageManager.getApplicationIcon(target))
                    val appName = try {
                        packageManager.getApplicationLabel(
                            packageManager.getApplicationInfo(target, 0)
                        ).toString()
                    } catch (_: Exception) {
                        target
                    }
                    contentDescription = "Ícone do aplicativo bloqueado: $appName"
                }, LinearLayout.LayoutParams(dp(88), dp(88)).apply { bottomMargin = dp(20) })
            } catch (_: Exception) { }
        }
        val appLabel = try {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(blockedPackage, 0)
            ).toString()
        } catch (_: Exception) { "Aplicativo protegido" }
        layout.addView(TextView(this).apply {
            text = appLabel
            textSize = 26f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            isAccessibilityHeading = true
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        layout.addView(TextView(this).apply {
            text = if (parentalBlock) "Acesso restrito pelo modo criança" else "Protegido pela Guardsent"
            textSize = 14f
            setTextColor(Color.rgb(170, 170, 176))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(16))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addAction(action(if (parentalBlock) "Gerenciar sessão" else "Desbloquear com biometria", true) {
                // Ignore taps on an obsolete overlay during a rapid app switch.
                if (GuardState.machine.blockedPackage() != blockedPackage ||
                    GuardState.machine.blockedSession() != blockedSession
                ) {
                    showOverlay()
                    return@action
                }
                if (parentalBlock) openParentalControls(blockedPackage, blockedSession)
                else launchAuthentication(blockedPackage, blockedSession)
            })

        if (!parentalBlock) {
            addAction(action("Usar PIN do celular", false) {
                if (GuardState.machine.isBlockedSession(blockedPackage, blockedSession)) {
                    launchAuthentication(blockedPackage, blockedSession, useDeviceCredential = true)
                } else {
                    showOverlay()
                }
            })
        }
        addAction(action("Voltar ao início", false) {
                // Keep blocking until monitoring observes the actual HOME transition.
                // A background launch can be rejected or silently ignored by Android.
                if (!GuardState.machine.isBlockedSession(blockedPackage, blockedSession)) {
                    showOverlay()
                    return@action
                }
                try {
                    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(home)
                } catch (_: android.content.ActivityNotFoundException) {
                    android.widget.Toast.makeText(this, "Não foi possível abrir a tela inicial.", android.widget.Toast.LENGTH_SHORT).show()
                } catch (_: SecurityException) {
                    android.widget.Toast.makeText(this, "Não foi possível abrir a tela inicial.", android.widget.Toast.LENGTH_SHORT).show()
                } catch (_: IllegalStateException) {
                    android.widget.Toast.makeText(this, "Não foi possível abrir a tela inicial.", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
        // The overlay covers the app content; system bars belong to the underlying
        // app and may still be styled differently by Android.
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.OPAQUE
        )
        // Keep every action reachable at large font scales while retaining an opaque,
        // full-screen secure window over the protected application.
        val overlayRoot = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.BLACK)
            addView(layout, android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        try {
            windowManager.addView(overlayRoot, params)
            overlay = overlayRoot
            overlayPackage = blockedPackage
            overlaySession = blockedSession
            overlayHealth.attached(blockedPackage, blockedSession)
            publishOverlayHealth()
            // Recent Android versions require a visible overlay for this background
            // launch exception. Keep our overlay focusable and wait for window focus.
            if (!parentalBlock && autoAuthAttemptedSession != blockedSession) {
                scheduleAutomaticAuthentication(overlayRoot, blockedPackage, blockedSession)
            }
        } catch (_: WindowManager.BadTokenException) {
            overlayHealth.attachmentFailed(blockedPackage, blockedSession)
            publishOverlayHealth()
            // Keep the blocked session; the next poll retries if permitted.
        } catch (_: SecurityException) {
            overlayHealth.attachmentFailed(blockedPackage, blockedSession)
            publishOverlayHealth()
            // Revoked permissions are detected by the next poll.
        } catch (_: IllegalArgumentException) {
            overlayHealth.attachmentFailed(blockedPackage, blockedSession)
            publishOverlayHealth()
            // A transient window attachment failure must not grant access.
        }
    }

    private fun scheduleAutomaticAuthentication(view: View, target: String, session: Long) {
        removeAutoAuthFocusListener()
        val frame = Runnable {
            if (overlay === view && view.isAttachedToWindow && view.isShown &&
                view.windowVisibility == View.VISIBLE && view.hasWindowFocus() &&
                GuardState.machine.isBlockedSession(target, session) &&
                autoAuthAttemptedSession != session && !awaitingAuthWindow
            ) {
                launchAuthentication(target, session)
            }
        }
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            view.removeCallbacks(frame)
            if (hasFocus) view.postOnAnimation(frame)
        }
        val detachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                if (overlay !== v || autoAuthFocusListener !== listener) return
                // A ViewTreeObserver obtained before WindowManager attachment can be
                // replaced during attach. Listen on the live window observer instead.
                val current = v.viewTreeObserver
                if (current !== autoAuthFocusObserver) {
                    autoAuthFocusObserver?.takeIf { it.isAlive }?.removeOnWindowFocusChangeListener(listener)
                    autoAuthFocusObserver = current
                    current.addOnWindowFocusChangeListener(listener)
                }
                if (v.hasWindowFocus()) listener.onWindowFocusChanged(true)
            }
            override fun onViewDetachedFromWindow(v: View) {
                if (overlay === v) removeAutoAuthFocusListener()
            }
        }
        autoAuthFrame = frame
        autoAuthFocusListener = listener
        autoAuthDetachListener = detachListener
        view.addOnAttachStateChangeListener(detachListener)
        // The overlay is usually already attached here; register on its live observer.
        detachListener.onViewAttachedToWindow(view)
        // A focus transition can precede the first frame on some devices.
        view.postOnAnimation {
            if (overlay === view && autoAuthFocusListener === listener && view.hasWindowFocus())
                listener.onWindowFocusChanged(true)
        }
    }

    private fun removeAutoAuthFocusListener() {
        val view = overlay
        autoAuthFrame?.let { view?.removeCallbacks(it) }
        autoAuthFrame = null
        val observer = autoAuthFocusObserver
        autoAuthFocusObserver = null
        val listener = autoAuthFocusListener
        autoAuthFocusListener = null
        if (listener != null) {
            observer?.takeIf { it.isAlive }?.removeOnWindowFocusChangeListener(listener)
            // Android can merge the original observer into the attached window's observer.
            view?.viewTreeObserver?.takeIf { it !== observer && it.isAlive }
                ?.removeOnWindowFocusChangeListener(listener)
        }
        autoAuthDetachListener?.let { view?.removeOnAttachStateChangeListener(it) }
        autoAuthDetachListener = null
    }

    private fun openParentalControls(target: String, session: Long) {
        if (awaitingAuthWindow || GuardState.machine.blockedPackage() != target ||
            GuardState.machine.blockedSession() != session || !GuardState.machine.isParentalRestricted(target)) return
        try {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            awaitingAuthWindow = true
            yieldOverlayFocus()
            handler.removeCallbacks(authWindowTimeout)
            handler.postDelayed(authWindowTimeout, 5_000L)
        } catch (_: android.content.ActivityNotFoundException) {
            awaitingAuthWindow = false
            showOverlay()
        } catch (_: SecurityException) {
            awaitingAuthWindow = false
            showOverlay()
        }
    }

    private fun launchAuthentication(target: String, session: Long, useDeviceCredential: Boolean = false) {
        if (GuardState.machine.isParentalRestricted(target) || target in childRuntime.restrictions(childEligible)) return
        if (awaitingAuthWindow || !GuardState.machine.isBlockedSession(target, session) ||
            !monitoringPermissionsAvailable(this)) return
        // Both automatic activation and a manual tap consume this session’s auto attempt.
        autoAuthAttemptedSession = session
        removeAutoAuthFocusListener()
        try {
            startActivity(Intent(this, UnlockActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(UnlockActivity.EXTRA_PACKAGE, target)
                putExtra(UnlockActivity.EXTRA_BLOCK_SESSION, session)
                putExtra(UnlockActivity.EXTRA_USE_DEVICE_CREDENTIAL, useDeviceCredential)
            })
            awaitingAuthWindow = true
            yieldOverlayFocus()
            handler.removeCallbacks(authWindowTimeout)
            handler.postDelayed(authWindowTimeout, 5_000L)
        } catch (_: android.content.ActivityNotFoundException) {
            awaitingAuthWindow = false
            showOverlay()
        } catch (_: SecurityException) {
            awaitingAuthWindow = false
            showOverlay()
        } catch (_: IllegalStateException) {
            // The background Activity launch may be rejected during lifecycle changes.
            awaitingAuthWindow = false
            showOverlay()
        }
    }

    private fun yieldOverlayFocus() {
        val view = overlay ?: return
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: IllegalArgumentException) {
            // Keep the blocked session and let the next poll retry focus restoration.
            awaitingAuthWindow = false
            handler.removeCallbacks(authWindowTimeout)
            overlayPackage?.let { overlayHealth.attachmentFailed(it, overlaySession) }
            publishOverlayHealth()
        } catch (_: SecurityException) {
            awaitingAuthWindow = false
            handler.removeCallbacks(authWindowTimeout)
            overlayPackage?.let { overlayHealth.attachmentFailed(it, overlaySession) }
            publishOverlayHealth()
        } catch (_: IllegalStateException) {
            awaitingAuthWindow = false
            handler.removeCallbacks(authWindowTimeout)
            overlayPackage?.let { overlayHealth.attachmentFailed(it, overlaySession) }
            publishOverlayHealth()
        }
    }

    private fun hideOverlay() {
        removeAutoAuthFocusListener()
        awaitingAuthWindow = false
        handler.removeCallbacks(authWindowTimeout)
        val view = overlay ?: run {
            overlayPackage = null
            overlaySession = -1L
            return
        }
        overlayPackage?.let { pkg -> overlayHealth.detached(pkg, overlaySession) }
        overlay = null
        overlayPackage = null
        overlaySession = -1L
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: IllegalArgumentException) {
            // The view was already detached by WindowManager.
        } catch (_: SecurityException) {
            // A revoked overlay permission must not crash the monitoring service.
        } catch (_: IllegalStateException) {
            // Window teardown can race with the host activity or display removal.
        }
    }

    override fun onDestroy() {
        running = false
        if (receiverRegistered) {
            unregisterReceiver(screenEvents)
            receiverRegistered = false
        }
        handler.removeCallbacks(poll)
        handler.removeCallbacks(authWindowTimeout)
        hideOverlay()
        overlayHealth.clear()
        lastHealthNotificationState = null
        permissionHealthDegraded = false
        GuardState.serviceConnected(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
