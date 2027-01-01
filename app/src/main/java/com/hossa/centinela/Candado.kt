package com.hossa.centinela

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.ComponentActivity

/**
 * Bloqueo de la propia app con la huella o el PIN del teléfono. Evita que alguien con el celular en la mano apague la
 * vigilancia o marque una app como de confianza. No puede evitar que desinstale Centinela: eso lo decide Android.
 */
object Candado {
    private const val GRACIA = 60_000L
    private var abierto = false
    private var salida = 0L

    private fun ajustes(c: Context) = c.getSharedPreferences("candado", Context.MODE_PRIVATE)
    fun puesto(c: Context) = ajustes(c).getBoolean("puesto", false)
    fun poner(c: Context, si: Boolean) {
        ajustes(c).edit().putBoolean("puesto", si).apply()
        abierto = true
    }

    fun tieneBloqueo(c: Context) = c.getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun cerrado(c: Context) = puesto(c) && !abierto
    fun abrir() { abierto = true; salida = 0 }
    fun alSalir() { salida = SystemClock.elapsedRealtime() }

    /** Un minuto de gracia, para poder ir a los ajustes del teléfono y volver. */
    fun alEntrar() {
        if (salida > 0 && SystemClock.elapsedRealtime() - salida > GRACIA) abierto = false
        salida = 0
    }

    fun pedir(a: ComponentActivity, motivo: String, alLograrlo: () -> Unit, alTerminar: () -> Unit = {}) {
        BiometricPrompt.Builder(a).setTitle("Centinela").setSubtitle(motivo)
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL).build()
            .authenticate(CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { alLograrlo(); alTerminar() }
                override fun onAuthenticationError(codigo: Int, texto: CharSequence?) = alTerminar()
            })
    }
}
