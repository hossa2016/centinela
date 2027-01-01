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
import java.security.cert.X509Certificate

/** Lee del teléfono lo que dice quién podría estar mirando. Cada lectura va aparte: si una falla, las demás siguen. */
class Entornos(private val ctx: Context, private val analizador: Analizador) {
    fun leer(): Entorno {
        val control = analizador.lector.Control()
        fun app(paquete: String, accesos: List<String> = emptyList()): AppEntorno? = analizador.ligera(paquete, control)?.copy(accesos = accesos)
        val paquetes = analizador.lector.apps()
        val red = ctx.getSystemService(ConnectivityManager::class.java)
        val redes = probar("redes", emptyList()) {
            @Suppress("DEPRECATION") red.allNetworks.mapNotNull { n -> red.getNetworkCapabilities(n)?.let { n to it } }
        }
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
        return Entorno(
            espias = paquetes.filter { analizador.esEspia(it, control) }.mapNotNull { app(it) },
            control = control.accesos.groupBy({ it.first }, { it.second }).filterKeys { it != ctx.packageName }.mapNotNull { (p, a) -> app(p, a.sorted()) },
            duenos = probar("dueño", emptyList()) { paquetes.filter { dpm.isDeviceOwnerApp(it) }.mapNotNull { app(it) } },
            teclados = probar("teclados", emptyList()) {
                ctx.getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }.distinct().mapNotNull { app(it) }
            },
            tecladoActivo = ComponentName.unflattenFromString(
                Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty(),
            )?.packageName.orEmpty(),
            sms = probar("sms", null) { Telephony.Sms.getDefaultSmsPackage(ctx)?.let { app(it) } },
            llamadas = probar("llamadas", null) { ctx.getSystemService(TelecomManager::class.java).defaultDialerPackage?.let { app(it) } },
            vpnActiva = redes.any { it.second.hasTransport(NetworkCapabilities.TRANSPORT_VPN) },
            appsVpn = paquetes.filter { analizador.lector.esVpn(it) }.mapNotNull { app(it) }.filterNot { it.deFabrica }.map { it.nombre },
            certificados = probar("certificados", emptyList()) { certificados() },
            proxy = probar("proxy", null) { red.defaultProxy?.host?.takeIf { it.isNotBlank() } },
            dns = probar("dns", null) { redes.firstNotNullOfOrNull { red.getLinkProperties(it.first)?.privateDnsServerName } },
            depuracion = Settings.Global.getInt(ctx.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1,
            bloqueoPantalla = ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure,
            parche = Build.VERSION.SECURITY_PATCH,
        )
    }

    /** Solo los que añadió alguien («user:»), no los que trae Android. */
    private fun certificados(): List<String> {
        val almacen = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        return almacen.aliases().asSequence().filter { it.startsWith("user:") }.map { alias ->
            val dn = (almacen.getCertificate(alias) as? X509Certificate)?.subjectX500Principal?.name.orEmpty()
            Regex("(?:^|,)(?:CN|O)=([^,]+)").find(dn)?.groupValues?.get(1) ?: "sin nombre"
        }.distinct().sorted().toList()
    }

    private fun <T> probar(que: String, siFalla: T, leer: () -> T): T = try {
        leer()
    } catch (e: Exception) {
        Log.w("Centinela", "No se pudo leer: $que", e)
        siFalla
    }
}
