package com.hossa.centinela

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.hossa.centinela.nucleo.FichaApp
import java.io.File
import java.security.MessageDigest

/** Reúne lo que Android deja ver de cada app y de las carpetas compartidas. */
class Lector(private val ctx: Context) {
    private val pm = ctx.packageManager
    private val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or
        PackageManager.GET_SIGNING_CERTIFICATES
    private val tiendas = setOf(
        "com.android.vending", "com.xiaomi.mipicks", "com.xiaomi.market",
        "com.sec.android.app.samsungapps", "com.huawei.appmarket",
    )

    data class Lista(val analizar: List<String>, val deFabrica: Int)

    fun apps(): Lista {
        val todas = pm.getInstalledApplications(0).filter { it.packageName != ctx.packageName }
        val (fabrica, tuyas) = todas.partition { it.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
        return Lista(tuyas.map { it.packageName }, fabrica.size)
    }

    fun instalada(paquete: String): Boolean = try {
        pm.getPackageInfo(paquete, 0); true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** Apps con control del teléfono en este momento. Se lee una vez por análisis. */
    inner class Control {
        private val accesibilidad: Set<String> = Settings.Secure
            .getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').mapNotNull { ComponentName.unflattenFromString(it)?.packageName }.toSet()
        private val admins: Set<String> = ctx.getSystemService(DevicePolicyManager::class.java)
            ?.activeAdmins.orEmpty().map { it.packageName }.toSet()
        private val notificaciones: Set<String> = NotificationManagerCompat.getEnabledListenerPackages(ctx)

        fun ficha(paquete: String): FichaApp? {
            val info = try {
                pm.getPackageInfo(paquete, flags)
            } catch (e: PackageManager.NameNotFoundException) {
                return null
            }
            val base = ficha(info, true) ?: return null
            return base.copy(
                deTienda = deTienda(paquete),
                accesibilidadActiva = paquete in accesibilidad,
                administrador = paquete in admins,
                leeNotificaciones = paquete in notificaciones,
                tieneIcono = pm.getLaunchIntentForPackage(paquete) != null,
            )
        }
    }

    fun fichaDeApk(archivo: File): FichaApp? {
        val info = pm.getPackageArchiveInfo(archivo.path, flags) ?: return null
        info.applicationInfo?.let { it.sourceDir = archivo.path; it.publicSourceDir = archivo.path }
        return ficha(info, false)
    }

    private fun ficha(info: PackageInfo, instalada: Boolean): FichaApp? {
        val ai = info.applicationInfo ?: return null
        val pedidos = info.requestedPermissions ?: emptyArray<String>()
        val estado = info.requestedPermissionsFlags
        val concedidos = pedidos.filterIndexed { i, _ ->
            estado != null && i < estado.size && estado[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
        }
        return FichaApp(
            paquete = info.packageName,
            nombre = ai.loadLabel(pm).toString().ifBlank { info.packageName },
            version = info.versionName.orEmpty(),
            instalada = instalada,
            pedidos = pedidos.toSet(),
            concedidos = concedidos.toSet(),
            declaraAccesibilidad = info.services.orEmpty()
                .any { it.permission == "android.permission.BIND_ACCESSIBILITY_SERVICE" },
            depurable = ai.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
            targetSdk = ai.targetSdkVersion,
            firma = info.signingInfo?.apkContentsSigners.orEmpty()
                .map { huella(it.toByteArray()) }.sorted().joinToString(","),
        )
    }

    /** Solo vale una tienda de fábrica: otra app podría copiarle el nombre de paquete. */
    private fun deTienda(paquete: String): Boolean {
        val tienda = try {
            pm.getInstallSourceInfo(paquete).installingPackageName
        } catch (e: PackageManager.NameNotFoundException) {
            null
        } ?: return false
        if (tienda !in tiendas) return false
        return try {
            pm.getApplicationInfo(tienda, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun huella(b: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    fun archivos(): List<File> {
        @Suppress("DEPRECATION")
        val raiz = Environment.getExternalStorageDirectory()
        return listOf(
            "Download",
            "WhatsApp/Media", "WhatsApp Business/Media",
            "Android/media/com.whatsapp/WhatsApp/Media",
            "Android/media/com.whatsapp.w4b/WhatsApp Business/Media",
        ).map { File(raiz, it) }.filter { it.isDirectory }
            .flatMap { d -> d.walkTopDown().filter { it.isFile }.toList() }
    }
}
