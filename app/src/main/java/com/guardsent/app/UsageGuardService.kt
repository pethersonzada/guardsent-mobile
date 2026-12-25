package com.guardsent.app

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Experimental user-started foreground monitor. Uses only usage-event package names.
 * No accessibility, screen capture or node inspection. Automatic Activity launch is
 * best-effort and may be restricted by Android background-start policies.
 */
class UsageGuardService : Service() {
    companion object {
        private const val CHANNEL = "guardsent_monitor"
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
    private var running = false
    private var awaitingAuthWindow = false
    private var autoAuthAttemptedSession = -1L
    private val authWindowTimeout = Runnable {
        if (awaitingAuthWindow) {
            awaitingAuthWindow = false
            if (GuardState.machine.blockedPackage() != null) showOverlay()
        }
    }
    private var lastEventTime = 0L
    private val poll = object : Runnable {
        override fun run() {
            if (!running) return
            if (!hasUsageAccess(this@UsageGuardService) || !Settings.canDrawOverlays(this@UsageGuardService)) {
                stopSelf()
                return
            }
            try {
                val now = System.currentTimeMillis()
                val events = usage.queryEvents((now - 15_000L).coerceAtLeast(lastEventTime + 1L), now)
                val event = UsageEvents.Event()
                // Process transitions in order. Keeping only the latest event
                // misses a leave-and-return within one 750 ms polling interval,
                // potentially preserving an earlier temporary unlock.
                while (events.hasNextEvent()) {
                    events.getNextEvent(event)
                    if (event.eventType != UsageEvents.Event.ACTIVITY_RESUMED) continue
                    lastEventTime = event.timeStamp
                    val foregroundPackage = event.packageName ?: continue
                    // UnlockActivity shares our package name and must not clear
                    // the protected session while the biometric prompt is shown.
                    if (foregroundPackage == packageName &&
                        event.className != MainActivity::class.java.name &&
                        event.className != GuardHomeActivity::class.java.name
                    ) continue
                    when (GuardState.machine.onForeground(foregroundPackage)) {
                        GuardMachine.Decision.SHOW -> showOverlay()
                        GuardMachine.Decision.HIDE -> hideOverlay()
                        GuardMachine.Decision.IGNORE -> Unit
                    }
                }
            } catch (_: SecurityException) {
                stopSelf()
                return
            }
            handler.postDelayed(this, 750L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        GuardState.initialize(this)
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
                awaitingAuthWindow = false
                handler.removeCallbacks(authWindowTimeout)
                hideOverlay()
            }
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_AUTHENTICATED) {
            awaitingAuthWindow = false
            handler.removeCallbacks(authWindowTimeout)
            if (GuardState.machine.blockedPackage() == null) hideOverlay()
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
                awaitingAuthWindow = false
                handler.removeCallbacks(authWindowTimeout)
                if (hasUsageAccess(this) && Settings.canDrawOverlays(this)) showOverlay()
            }
            return START_NOT_STICKY
        }
        if (!hasUsageAccess(this) || !Settings.canDrawOverlays(this)) {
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
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (!running) {
            running = true
            GuardState.serviceConnected(true)
            handler.post(poll)
        }
        return START_NOT_STICKY
    }

    private fun showOverlay() {
        val blockedPackage = GuardState.machine.blockedPackage() ?: return
        val blockedSession = GuardState.machine.blockedSession()
        // A different protected app needs a fresh overlay and accessibility label.
        // Never keep the previous app's icon or controls on the new lock session.
        if (overlay != null && (overlayPackage != blockedPackage || overlaySession != blockedSession)) {
            hideOverlay()
        }
        if (overlay != null) {
            if (awaitingAuthWindow) return
            val view = overlay ?: return
            val params = view.layoutParams as? WindowManager.LayoutParams ?: return
            if (params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0) {
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                try { windowManager.updateViewLayout(view, params) } catch (_: IllegalArgumentException) { }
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
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54)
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
            text = "Protegido pela Guardsent"
            textSize = 14f
            setTextColor(Color.rgb(170, 170, 176))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(16))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addAction(action("Desbloquear com biometria", true) {
                // Ignore taps on an obsolete overlay during a rapid app switch.
                if (GuardState.machine.blockedPackage() != blockedPackage ||
                    GuardState.machine.blockedSession() != blockedSession
                ) {
                    showOverlay()
                    return@action
                }
                launchAuthentication(blockedPackage, blockedSession)
            })

        addAction(action("Voltar ao início", false) {
                GuardState.machine.returnHome()
                hideOverlay()
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(home)
            })
        // The overlay covers the app content; system bars belong to the underlying
        // app and may still be styled differently by Android.
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE
        )
        try {
            windowManager.addView(layout, params)
            overlay = layout
            overlayPackage = blockedPackage
            overlaySession = blockedSession
            // Best-effort automatic authentication. Android 16 may reject
            // background Activity launches; the overlay button remains the fallback.
            if (autoAuthAttemptedSession != blockedSession) {
                autoAuthAttemptedSession = blockedSession
                // Let WindowManager attach and display the overlay before trying
                // to launch an Activity from this background service. Android may
                // otherwise reject the launch without throwing an exception.
                handler.postDelayed({
                    if (overlayPackage == blockedPackage && overlaySession == blockedSession) {
                        launchAuthentication(blockedPackage, blockedSession)
                    }
                }, 300L)
            }
        } catch (_: WindowManager.BadTokenException) {
            GuardState.machine.reset()
        } catch (_: SecurityException) {
            GuardState.machine.reset()
        } catch (_: IllegalArgumentException) {
            GuardState.machine.reset()
        }
    }

    private fun launchAuthentication(target: String, session: Long) {
        if (awaitingAuthWindow || GuardState.machine.blockedPackage() != target ||
            GuardState.machine.blockedSession() != session) return
        try {
            startActivity(Intent(this, UnlockActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(UnlockActivity.EXTRA_PACKAGE, target)
                putExtra(UnlockActivity.EXTRA_BLOCK_SESSION, session)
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
        }
    }

    private fun yieldOverlayFocus() {
        val view = overlay ?: return
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: IllegalArgumentException) { }
    }

    private fun hideOverlay() {
        awaitingAuthWindow = false
        handler.removeCallbacks(authWindowTimeout)
        val view = overlay ?: run {
            overlayPackage = null
            overlaySession = -1L
            return
        }
        overlay = null
        overlayPackage = null
        overlaySession = -1L
        try { windowManager.removeViewImmediate(view) } catch (_: IllegalArgumentException) { }
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(poll)
        handler.removeCallbacks(authWindowTimeout)
        hideOverlay()
        GuardState.serviceConnected(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
