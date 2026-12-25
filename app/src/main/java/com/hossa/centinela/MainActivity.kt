package com.hossa.centinela

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val modelo by viewModels<Modelo>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Tema { Pantallas(modelo) } }
        if (savedInstanceState == null) atender(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        atender(intent)
    }

    private fun atender(i: Intent) {
        val texto = when (i.action) {
            Intent.ACTION_SEND -> i.getCharSequenceExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_PROCESS_TEXT -> i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            else -> null
        }
        if (texto != null) return modelo.recibirTexto(texto.take(10_000).toString())
        val u = i.data?.takeIf { it.scheme == "centinela" } ?: return
        if (u.fragment == "paquete") modelo.abrir(u.schemeSpecificPart, null) else modelo.abrir(null, u.schemeSpecificPart)
    }

    override fun onResume() {
        super.onResume()
        modelo.alVolver()
    }
}
