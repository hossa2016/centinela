package com.hossa.centinela

import android.app.role.RoleManager
import android.content.Context
import android.net.Uri
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import com.hossa.centinela.nucleo.Accion
import com.hossa.centinela.nucleo.ReglasLlamada
import com.hossa.centinela.nucleo.Telefonos
import java.util.concurrent.Executors

/**
 * Android pregunta aquí antes de que suene una llamada de alguien que no está en los contactos.
 * No hace falta permiso de contactos ni de registro de llamadas. Si algo falla, la llamada suena.
 */
class Filtro : CallScreeningService() {
    override fun onScreenCall(d: Call.Details) {
        val respuesta = CallResponse.Builder()
        if (d.callDirection != Call.Details.DIRECTION_INCOMING) return respondToCall(d, respuesta.build())
        var hecho = false
        try {
            val s = Analizador.de(this).sospechosos
            val numero = d.handle?.takeIf { it.scheme == "tel" }?.let { Uri.decode(it.schemeSpecificPart) }.orEmpty()
            val id = Telefonos.clave(numero).ifEmpty { ReglasLlamada.OCULTO }
            val ahora = System.currentTimeMillis()
            val filtros = s.filtros
            val (accion, motivo) = ReglasLlamada.decidir(id, filtros, s.lista.value, ahora)
            when (accion) {
                Accion.BLOQUEAR -> respuesta.setDisallowCall(true).setRejectCall(true).setSkipNotification(true)
                Accion.SILENCIAR -> respuesta.setSilenceCall(true)
                Accion.SONAR -> {}
            }
            respondToCall(d, respuesta.build())
            hecho = true
            // Primero se contesta a Android; guardar y avisar viene después y no retrasa el timbre.
            if (filtros.activo) cola.execute {
                // Aunque la memoria esté llena y no se pueda anotar, tienes que enterarte de la llamada.
                try { s.anotar(id, accion, motivo, ahora) } catch (e: java.io.IOException) { Log.w("Centinela", "No se pudo anotar la llamada", e) }
                try {
                    avisar(id, accion, motivo, s.lista.value.firstOrNull { it.llamada && it.id == id }?.veces ?: 1)
                } catch (e: Exception) {
                    Log.w("Centinela", "No se pudo avisar de la llamada", e)
                }
            }
        } catch (e: Exception) {
            Log.w("Centinela", "No se pudo revisar la llamada", e)
            if (!hecho) respondToCall(d, CallResponse.Builder().build())
        }
    }

    private fun avisar(id: String, accion: Accion, motivo: String, veces: Int) {
        val quien = if (id == ReglasLlamada.OCULTO) "Número oculto" else Telefonos.legible(id)
        val pista = if (id == ReglasLlamada.OCULTO) "No deja ver quién llama" else Telefonos.describir(id)
        val cuantas = if (veces > 1) " Ha llamado $veces veces." else " Es la primera vez que lo veo."
        val titulo = when (accion) {
            Accion.BLOQUEAR -> "Bloqueé a $quien"
            Accion.SILENCIAR -> "Silencié a $quien"
            Accion.SONAR -> "No está en tus contactos: $quien"
        }
        Vigilante.avisarLlamada(this, titulo, "$pista.$cuantas" + if (motivo.isNotEmpty()) " $motivo." else "", id)
    }

    companion object {
        private val cola = Executors.newSingleThreadExecutor()
        /** Si Android tiene a Centinela como la app que filtra llamadas. */
        fun elegida(c: Context) = c.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        fun disponible(c: Context) = c.getSystemService(RoleManager::class.java).isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)
        fun pedir(c: Context) = c.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
    }
}
