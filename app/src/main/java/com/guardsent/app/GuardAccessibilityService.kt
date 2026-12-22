package com.guardsent.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Window-state metadata only. Does not request/retrieve nodes, text, gestures or screenshots.
 * Accessibility overlay avoids background Activity launch restrictions on Android 14+.
 */
class GuardAccessibilityService : AccessibilityService() {
    private val manager by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
    private var overlay: View? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        GuardState.initialize(this)
        GuardState.serviceConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        when (GuardState.machine.onForeground(event.packageName?.toString())) {
            GuardMachine.Decision.SHOW -> showOverlay()
            GuardMachine.Decision.HIDE -> hideOverlay()
            GuardMachine.Decision.IGNORE -> Unit
        }
    }

    override fun onInterrupt() {
        hideOverlay()
        GuardState.machine.reset()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        hideOverlay()
        GuardState.serviceConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hideOverlay()
        GuardState.serviceConnected(false)
        super.onDestroy()
    }

    private fun showOverlay() {
        if (overlay != null) return
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.BLACK)
            isClickable = true
            isFocusable = true
        }
        val title = TextView(this).apply {
            text = "Guardsent"
            textSize = 30f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val warning = TextView(this).apply {
            text = "Bloqueio experimental. Isto não é autenticação nem proteção definitiva."
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 30, 0, 30)
        }
        val leave = Button(this).apply {
            text = "Voltar à tela inicial"
            setOnClickListener {
                GuardState.machine.returnHome()
                hideOverlay()
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
        val temporary = Button(this).apply {
            text = "Liberar para teste (sem autenticação)"
            setOnClickListener {
                GuardState.machine.releaseForTesting()
                hideOverlay()
            }
        }
        layout.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        layout.addView(warning, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        layout.addView(leave, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        layout.addView(temporary, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE
        ).apply { gravity = Gravity.TOP or Gravity.START; setTitle("Guardsent: bloqueio experimental") }
        try {
            manager.addView(layout, params)
            overlay = layout
        } catch (_: WindowManager.BadTokenException) {
            GuardState.machine.reset()
        } catch (_: SecurityException) {
            GuardState.machine.reset()
        } catch (_: IllegalArgumentException) {
            GuardState.machine.reset()
        }
    }

    private fun hideOverlay() {
        val current = overlay ?: return
        overlay = null
        try {
            manager.removeViewImmediate(current)
        } catch (_: IllegalArgumentException) {
            // A system-driven window removal can race with service shutdown.
        } catch (_: SecurityException) {
            // Permission can be revoked while the accessibility service shuts down.
        }
    }
}
