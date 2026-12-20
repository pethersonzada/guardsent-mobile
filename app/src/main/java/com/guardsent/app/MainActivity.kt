package com.guardsent.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GuardsentApp() }
    }
}

private enum class Screen { HOME, INFORMATION }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardsentApp() {
    var screen by remember { mutableStateOf(Screen.HOME) }
    MaterialTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Scaffold(
                topBar = { TopAppBar(title = { Text("Guardsent") }) }
            ) { padding ->
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    when (screen) {
                        Screen.HOME -> {
                            Text("Proteção sob seu controle", style = MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.height(12.dp))
                            Text("Fundação Android pronta para validação. O bloqueio de aplicativos será implementado em uma etapa futura.")
                            Spacer(Modifier.height(24.dp))
                            Button(onClick = { screen = Screen.INFORMATION }, modifier = Modifier.fillMaxWidth()) {
                                Text("Informações do projeto")
                            }
                        }
                        Screen.INFORMATION -> {
                            Text("Privacidade e transparência", style = MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.height(12.dp))
                            Text("Offline, código aberto, sem contas, publicidade ou coleta de dados. Versão 0.1.0.")
                            Spacer(Modifier.height(24.dp))
                            Button(onClick = { screen = Screen.HOME }, modifier = Modifier.fillMaxWidth()) {
                                Text("Voltar")
                            }
                        }
                    }
                }
            }
        }
    }
}
