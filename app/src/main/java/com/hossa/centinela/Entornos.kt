package com.hossa.centinela

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.util.Log
import android.view.inputmethod.InputMethodManager
import com.hossa.centinela.nucleo.AppEntorno
import com.hossa.centinela.nucleo.Entorno
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate

/** Lee del teléfono lo que dice quién podría estar mirando. Cada lectura va aparte: si una falla, se anota y las demás siguen. */
class Entornos(private val ctx: Context, private val analizador: Analizador) {
    private val fallidas = mutableSetOf<String>()

    /** [completo] recorre todas las apps, para la pantalla. La vigilancia no lo necesita: las apps nuevas ya se revisan al entrar. */
    fun leer(completo: Boolean): Entorno {
        val control = analizador.lector.Control()
        fun app(paquete: String, accesos: List<String> = emptyList()): AppEntorno? = analizador.ligera(paquete, control)?.copy(accesos = accesos)
        val red = ctx.getSystemService(ConnectivityManager::class.java)
        val redes = probar("redes", emptyList()) {
            @Suppress("DEPRECATION") red.allNetworks.mapNotNull { n -> red.getNetworkCapabilities(n)?.let { n to it } }
        }
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
        val fichas = if (!completo) emptyList() else probar("lista de apps", emptyList()) { analizador.lector.apps() }.mapNotNull { p ->
            // Una app con problemas no puede tumbar toda la revisión.
            probar("una app ($p)", null) { analizador.repasar(p, control) }
        }
        val certificados = probar("certificados", emptyList()) { certificados() }
        val controlan = control.accesos.groupBy({ it.first }, { it.second }).filterKeys { it != ctx.packageName }
        return Entorno(
            espias = fichas.filter { it.espia }.map { it.app },
            intimas = fichas.filter { !it.espia && it.app.paquete !in controlan && it.app.accesos.isNotEmpty() }.map { it.app },
            control = controlan.mapNotNull { (p, a) -> probar("control del teléfono", null) { app(p, a.sorted()) } },
            // Solo puede serlo una app que ya es administradora.
            duenos = probar("administrador general", emptyList()) {
                controlan.filterValues { "administrador" in it }.keys.filter { dpm.isDeviceOwnerApp(it) }.mapNotNull { app(it) }
            },
            teclados = probar("teclados", emptyList()) {
                ctx.getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }.distinct().mapNotNull { app(it) }
            },
            tecladoActivo = ComponentName.unflattenFromString(
                Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty(),
            )?.packageName.orEmpty(),
            sms = probar("app de SMS", null) { Telephony.Sms.getDefaultSmsPackage(ctx)?.let { app(it) } },
            llamadas = probar("app de llamadas", null) { ctx.getSystemService(TelecomManager::class.java).defaultDialerPackage?.let { app(it) } },
            vpnActiva = redes.any { it.second.hasTransport(NetworkCapabilities.TRANSPORT_VPN) },
            appsVpn = probar("apps de VPN", emptyList()) { analizador.lector.appsVpn().mapNotNull { app(it) }.filterNot { it.deFabrica }.map { it.nombre } },
            certificados = certificados.map { it.first }, huellas = certificados.map { it.second },
            proxy = probar("proxy", null) { red.defaultProxy?.host?.takeIf { it.isNotBlank() } },
            dns = probar("dns", null) { redes.firstNotNullOfOrNull { red.getLinkProperties(it.first)?.privateDnsServerName } },
            depuracion = listOf(Settings.Global.ADB_ENABLED, "adb_wifi_enabled").any {
                try { Settings.Global.getInt(ctx.contentResolver, it, 0) == 1 } catch (e: SecurityException) { false }
            },
            bloqueoPantalla = ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure,
            parche = Build.VERSION.SECURITY_PATCH,
            fallidas = fallidas.map { if (it.startsWith("una app")) "algunas apps" else it }.toSet(),
        )
    }

    /** Nombre y huella. Solo los que añadió alguien («user:»), no los que trae Android. */
    private fun certificados(): List<Pair<String, String>> {
        val almacen = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        return almacen.aliases().asSequence().filter { it.startsWith("user:") }.mapNotNull { almacen.getCertificate(it) as? X509Certificate }.map { c ->
            val nombre = Regex("(?:^|,)(?:CN|O)=([^,|]+)").find(c.subjectX500Principal.name)?.groupValues?.get(1) ?: "sin nombre"
            nombre to MessageDigest.getInstance("SHA-256").digest(c.encoded).take(8).joinToString("") { "%02x".format(it) }
        }.distinct().sortedBy { it.first + it.second }.toList()
    }

    private fun <T> probar(que: String, siFalla: T, leer: () -> T): T = try {
        leer()
    } catch (e: Exception) {
        Log.w("Centinela", "No se pudo leer: $que", e)
        fallidas += que
        siFalla
    }
}
