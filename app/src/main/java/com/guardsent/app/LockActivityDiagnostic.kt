package com.guardsent.app

import android.os.Bundle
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
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 80, 48, 48)
            addView(TextView(context).apply {
                text = "Teste de tela sem sobreposição"
                textSize = 22f
            })
            addView(TextView(context).apply {
                text = "Esta tela foi aberta manualmente. O Android 16 pode impedir que o serviço a abra automaticamente sobre outro aplicativo."
            })
            addView(Button(context).apply {
                text = "Fechar teste"
                setOnClickListener { finish() }
            })
        }
        setContentView(layout)
    }
}
