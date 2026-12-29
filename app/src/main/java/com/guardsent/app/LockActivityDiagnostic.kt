package com.guardsent.app

import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity

/**
 * Diagnóstico de Activity sem permissão de sobreposição.
 * Aberta somente por ação explícita do usuário; não demonstra abertura automática
 * a partir de um serviço em segundo plano.
 */
class LockActivityDiagnostic : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setRecentsScreenshotEnabled(false)
        window.setBackgroundDrawableResource(android.R.color.black)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(48, 80, 48, 48)
            addView(TextView(context).apply {
                text = "Teste de tela imersiva"
                textSize = 22f
                setTextColor(Color.WHITE)
            })
            addView(TextView(context).apply {
                text = "As barras amarela e branca devem desaparecer nesta tela. Este teste não comprova que o Android permitirá abri-la automaticamente sobre o 99."
                setTextColor(Color.WHITE)
            })
            addView(Button(context).apply {
                text = "Fechar teste"
                setOnClickListener { finish() }
            })
        }
        setContentView(layout)
    }
}
