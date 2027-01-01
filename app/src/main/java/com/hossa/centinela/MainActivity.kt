package com.hossa.centinela

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    private val modelo by viewModels<Modelo>()
    private var cerrada by mutableStateOf(true)
    private var pidiendo = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Ninguna otra app puede dibujar encima mientras decides si confiar en algo o borrarlo.
        if (Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        cerrada = Candado.cerrado(this)
        setContent { Tema { if (cerrada) PantallaCerrada(::desbloquear) else Pantallas(modelo) } }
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
        // Solo valen los avisos propios: otra app no puede elegir qué ficha se abre con el botón de borrar a la vista.
        if (i.getStringExtra("sello") != Vigilante.sello(this)) return
        when (u.fragment) {
            "paquete" -> modelo.abrir(u.schemeSpecificPart, null)
            "ruta" -> modelo.abrir(null, u.schemeSpecificPart)
            "historial", "revision", "sospechosos" -> modelo.abrirPantalla(u.fragment.orEmpty())
        }
    }

    override fun onStart() {
        super.onStart()
        if (!pidiendo) Candado.alEntrar()
    }

    override fun onResume() {
        super.onResume()
        // En recientes no se ve el contenido si la app está bloqueada con huella.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!Candado.puesto(this))
        cerrada = Candado.cerrado(this)
        if (cerrada && !pidiendo) desbloquear()
        modelo.alVolver()
    }

    override fun onStop() {
        super.onStop()
        if (!pidiendo) Candado.alSalir()
    }

    private fun desbloquear() {
        if (pidiendo) return
        if (!Candado.tieneBloqueo(this)) {
            // Quien quitó el PIN del teléfono ya lo conocía. Dejar la app cerrada para siempre no protegería a nadie.
            Candado.poner(this, false)
            cerrada = false
            Toast.makeText(this, "El teléfono ya no tiene bloqueo de pantalla, así que el de Centinela se apagó", Toast.LENGTH_LONG).show()
            return
        }
        pidiendo = true
        Candado.pedir(this, "Confirma que eres tú", { Candado.abrir(); cerrada = false }) { pidiendo = false }
    }

    /** Poner o quitar el bloqueo exige la huella, para que no lo quite quien encuentre la app abierta. */
    fun cambiarCandado(si: Boolean, listo: () -> Unit) {
        if (pidiendo) return
        pidiendo = true
        Candado.pedir(this, if (si) "Confirma para activar el bloqueo" else "Confirma para quitar el bloqueo", {
            Candado.poner(this, si)
            if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!si)
            listo()
        }) { pidiendo = false }
    }
}
