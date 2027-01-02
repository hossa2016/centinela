package com.hossa.centinela

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.hossa.centinela.nucleo.Cambios
import com.hossa.centinela.nucleo.FichaApp
import com.hossa.centinela.nucleo.ReglasArchivo
import com.hossa.centinela.nucleo.Textos
import java.io.File
import java.security.MessageDigest

/** Reúne lo que Android deja ver de cada app y de las carpetas compartidas. */
class Lector(private val ctx: Context) {
    private val pm = ctx.packageManager
    private val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or
        PackageManager.GET_RECEIVERS or
        PackageManager.GET_SIGNING_CERTIFICATES
    private val tiendas = setOf(
        "com.android.vending", "com.xiaomi.mipicks", "com.xiaomi.market",
        "com.sec.android.app.samsungapps", "com.huawei.appmarket",
    )

    fun apps(): List<String> =
        pm.getInstalledApplications(0).map { it.packageName }.filter { it != ctx.packageName }

    /** Apps tuyas instaladas o actualizadas después de [desde]. */
    fun appsDesde(desde: Long): List<String> = pm.getInstalledPackages(0).filter {
        it.lastUpdateTime > desde && it.packageName != ctx.packageName &&
            (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0
    }.map { it.packageName }

    fun apkDe(paquete: String): File? = try {
        File(pm.getApplicationInfo(paquete, 0).sourceDir)
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    /** Apps que pueden crear una VPN. */
    fun appsVpn(): List<String> = pm.queryIntentServices(android.content.Intent("android.net.VpnService"), 0)
        .map { it.serviceInfo.packageName }.distinct().filter { it != ctx.packageName }

    /** Foto muy barata de lo que cada app tuya tiene concedido, para notar si cambia sin revisarlas todas. */
    fun permisosDeTodas(): Map<String, String> {
        val conIcono = pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.toSet()
        return pm.getInstalledPackages(PackageManager.GET_PERMISSIONS).filter {
            it.packageName != ctx.packageName && (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0
        }.associate { i ->
            val dados = i.requestedPermissions.orEmpty().filterIndexed { n, p ->
                p in Cambios.INTIMOS && (i.requestedPermissionsFlags?.getOrNull(n) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
            }
            i.packageName to dados.map { it.substringAfterLast('.') }.sorted().joinToString(",") + if (i.packageName in conIcono) "" else ";oculta"
        }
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

        /** Todo el que controla algo, para notar cuando aparece uno nuevo. */
        val accesos: Set<Pair<String, String>> =
            accesibilidad.map { it to "accesibilidad" }.toSet() + notificaciones.map { it to "notificaciones" } +
                admins.map { it to "administrador" }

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
        fun servicio(permiso: String) = info.services.orEmpty().any { it.permission == "android.permission.$permiso" }
        val firmas = info.signingInfo?.apkContentsSigners.orEmpty().map { it.toByteArray() }
        return FichaApp(
            paquete = info.packageName,
            // El nombre lo elige la app: se limpia para que no pueda alterar los avisos.
            nombre = Textos.visible(ai.loadLabel(pm).toString(), 60).ifBlank { info.packageName },
            version = info.versionName.orEmpty(),
            instalada = instalada,
            pedidos = pedidos.toSet(),
            concedidos = concedidos.toSet(),
            declaraAccesibilidad = servicio("BIND_ACCESSIBILITY_SERVICE"),
            declaraNotificaciones = servicio("BIND_NOTIFICATION_LISTENER_SERVICE"),
            declaraVpn = servicio("BIND_VPN_SERVICE"),
            emulaTarjeta = servicio("BIND_NFC_SERVICE"),
            declaraAdministrador = info.receivers.orEmpty().any { it.permission == "android.permission.BIND_DEVICE_ADMIN" },
            actualizada = info.lastUpdateTime,
            depurable = ai.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
            targetSdk = ai.targetSdkVersion,
            firma = firmas.map { resumen("SHA-256", it) }.sorted().joinToString(","),
            certificados = firmas.map { resumen("SHA-1", it).uppercase() }.toSet(),
            deFabrica = instalada && ai.flags and ApplicationInfo.FLAG_SYSTEM != 0,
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

    private fun resumen(algoritmo: String, b: ByteArray) = hex(MessageDigest.getInstance(algoritmo).digest(b))
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    fun huella(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { e ->
            val b = ByteArray(256 * 1024)
            while (true) {
                val n = e.read(b)
                if (n < 0) break
                md.update(b, 0, n)
            }
        }
        return hex(md.digest())
    }

    /** Memoria interna y tarjeta SD. */
    private fun raices(): List<File> =
        ctx.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { it.directory }

    /** Android/data y Android/obb son privadas de cada app: Android no deja verlas. */
    private fun entrar(d: File) = d.name != ".thumbnails" && d.name != ".trashed" &&
        !(d.parentFile?.name == "Android" && d.name in setOf("data", "obb"))

    fun archivos(): Sequence<File> = raices().asSequence()
        .flatMap { r -> r.walkTopDown().onEnter(::entrar).filter { it.isFile } }

    /** Primero donde más llegan archivos; el resto por niveles, hasta el tope. */
    fun carpetasVigiladas(): List<File> {
        val salida = LinkedHashSet<File>()
        val cola = ArrayDeque<File>()
        for (r in raices()) {
            listOf(
                "Download", "Documents", "Bluetooth", "Telegram", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents",
                "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Documents",
                "Android/media/org.telegram.messenger",
            ).map { File(r, it) }.filterTo(salida) { it.isDirectory }
            cola += r
        }
        while (cola.isNotEmpty() && salida.size < 800) {
            val d = cola.removeFirst()
            salida += d
            d.listFiles { h -> h.isDirectory && entrar(h) }?.let { cola += it }
        }
        return salida.toList()
    }

    /** Borra temporales de una revisión que el sistema cortó a la mitad. */
    fun limpiarTemporales() = ctx.cacheDir.listFiles { f -> f.name.startsWith("interno") }?.forEach { it.delete() }

    /**
     * Fichas de todos los instaladores que trae un .xapk o .apks: uno grande y limpio podría tapar a otro peligroso.
     * Devuelve null si algo no se pudo leer, para no darlo por bueno.
     */
    fun fichasInternas(paquete: File): List<FichaApp>? {
        val fichas = mutableListOf<FichaApp>()
        java.util.zip.ZipFile(paquete).use { z ->
            val apks = z.entries().asSequence().take(20_000).filter { ReglasArchivo.extension(it.name) == "apk" }.toList()
            if (apks.isEmpty() || apks.size > 60) return null
            for (e in apks) {
                // Las partes de idioma o pantalla («config.es.apk») no son apps completas y Android no las lee solas.
                val f = conCopia(z, e, ::fichaDeApk)
                if (f != null) fichas += f
                else if (!Regex("(^|/)(split_)?config\\.").containsMatchIn(e.name) && !e.name.contains("split")) return null
            }
        }
        return fichas.ifEmpty { null }
    }

    private fun <T> conCopia(z: java.util.zip.ZipFile, e: java.util.zip.ZipEntry, ver: (File) -> T): T? {
        val temporal = File.createTempFile("interno", ".apk", ctx.cacheDir)
        try {
            run {
                z.getInputStream(e).use { entra ->
                    temporal.outputStream().use { sale ->
                        val b = ByteArray(128 * 1024)
                        var total = 0L
                        while (true) {
                            val n = entra.read(b)
                            if (n < 0) break
                            total += n
                            if (total > 400_000_000L) return null
                            sale.write(b, 0, n)
                        }
                    }
                }
            }
            return ver(temporal)
        } finally {
            temporal.delete()
        }
    }
}
