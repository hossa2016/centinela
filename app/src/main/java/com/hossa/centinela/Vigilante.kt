package com.hossa.centinela

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.FileObserver
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hossa.centinela.nucleo.Nivel
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Revisa cada app y cada archivo que entra, mientras la vigilancia esté activada. */
class Vigilante : Service() {
    private sealed interface Tarea {
        data class App(val paquete: String) : Tarea
        data class Archivo(val archivo: File) : Tarea
        data object Accesos : Tarea
        data object Recientes : Tarea
        data object Carpetas : Tarea
    }

    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cola = Channel<Tarea>(Channel.UNLIMITED)
    private val carpetas = ConcurrentHashMap<String, FileObserver>()
    private val vistos = object : LinkedHashMap<String, String>() {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 3000
    }
    private var accesos: Set<Pair<String, String>>? = null
    private val analizador by lazy { Analizador.de(this) }
    private val ajustes by lazy { ajustes(this) }

    private val apps = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            i.data?.schemeSpecificPart?.let { cola.trySend(Tarea.App(it)) }
        }
    }
    private val medios = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(propio: Boolean) { cola.trySend(Tarea.Recientes) }
    }
    private val permisos = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(propio: Boolean) { cola.trySend(Tarea.Accesos) }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        crearCanales(this)
        val tipo = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, FIJA, fija("Atenta a apps y archivos nuevos"), tipo)
        activo = true
        ContextCompat.registerReceiver(
            this, apps, IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, medios)
        listOf(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "enabled_notification_listeners").forEach {
            contentResolver.registerContentObserver(Settings.Secure.getUriFor(it), false, permisos)
        }
        ambito.launch { for (t in cola) atender(t) }
        // Respaldo: el sistema a veces no avisa de un archivo o congela el servicio un rato.
        ambito.launch {
            while (isActive) {
                cola.trySend(Tarea.Accesos)
                ponerseAlDia()
                if (analizador.lista.toca()) try {
                    analizador.actualizarLista()
                } catch (e: Exception) {
                    Log.w("Centinela", "No se pudo actualizar la lista", e)
                }
                delay(30 * 60_000L)
            }
        }
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        cola.trySend(Tarea.Carpetas)
        return START_STICKY
    }

    override fun onDestroy() {
        activo = false
        unregisterReceiver(apps)
        contentResolver.unregisterContentObserver(medios)
        contentResolver.unregisterContentObserver(permisos)
        carpetas.values.forEach { it.stopWatching() }
        ambito.cancel()
        super.onDestroy()
    }

    /** Lo que se instaló o llegó mientras la vigilancia estaba detenida. */
    private fun ponerseAlDia() {
        val ahora = System.currentTimeMillis()
        analizador.lector.appsDesde(ajustes.getLong("apps", ahora)).forEach { cola.trySend(Tarea.App(it)) }
        ajustes.edit().putLong("apps", ahora).apply()
        cola.trySend(Tarea.Recientes)
    }

    private suspend fun atender(t: Tarea) {
        try {
            when (t) {
                is Tarea.App -> revisarApp(t.paquete)
                is Tarea.Archivo -> revisarArchivo(t.archivo)
                Tarea.Accesos -> revisarAccesos()
                Tarea.Recientes -> { delay(1500); revisarRecientes() }
                Tarea.Carpetas -> if (Environment.isExternalStorageManager())
                    analizador.lector.carpetasVigiladas().forEach(::mirar)
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w("Centinela", "No se pudo atender $t", e)
        }
    }

    private fun revisarApp(paquete: String) {
        if (paquete == packageName) return
        val a = analizador.app(paquete) ?: return
        val clave = "$paquete|${a.ficha.version}|${a.nivel}|${a.cambios}"
        if (vistos.put("app:$paquete", clave) == clave) return
        when {
            a.nivel != Nivel.BAJO -> avisar(
                "${a.ficha.nombre}: ${a.nivel.texto.lowercase()}",
                a.informe.hallazgos.first().let { "${it.titulo}. ${it.explicacion}" }, "paquete", paquete,
            )
            a.cambios.isNotEmpty() -> avisar("${a.ficha.nombre} cambió", a.cambios.joinToString("\n"), "paquete", paquete)
            else -> actualizarFija("Revisé ${a.ficha.nombre}: riesgo bajo")
        }
    }

    private fun revisarArchivo(f: File) {
        if (!f.isFile || f.name.startsWith(".pending-") || f.name.startsWith(".trashed-") ||
            f.extension.lowercase() in setOf("crdownload", "part", "tmp", "download")
        ) return
        val marca = "${f.length()}|${f.lastModified()}"
        if (vistos.put(f.path, marca) == marca) return
        val a = analizador.archivo(f)
        if (a.informe.nivel == Nivel.BAJO) actualizarFija("Revisé ${f.name}: riesgo bajo")
        else avisar(
            "${f.name}: ${a.informe.nivel.texto.lowercase()}",
            a.informe.hallazgos.first().let { "${it.titulo}. ${it.explicacion}" }, "ruta", f.path,
        )
    }

    /** Avisa cuando una app acaba de recibir accesibilidad, notificaciones o administración. */
    private fun revisarAccesos() {
        val control = analizador.lector.Control()
        val antes = accesos
        accesos = control.accesos
        if (antes == null) return
        (control.accesos - antes).groupBy({ it.first }, { it.second }).forEach { (paquete, cuales) ->
            if (paquete == packageName) return@forEach
            val a = analizador.app(paquete, control) ?: return@forEach
            if (a.ficha.deFabrica || a.confiable) return@forEach
            avisar(
                "${a.ficha.nombre} recibió control del teléfono",
                "Acaba de activarse: ${cuales.joinToString(", ")}. Si no fuiste tú, quítaselo ya.", "paquete", paquete,
            )
        }
    }

    private fun revisarRecientes() {
        if (!Environment.isExternalStorageManager()) return
        val ahora = System.currentTimeMillis() / 1000
        val desde = ajustes.getLong("archivos", ahora)
        @Suppress("DEPRECATION") val ruta = MediaStore.Files.FileColumns.DATA
        contentResolver.query(
            MediaStore.Files.getContentUri("external"), arrayOf(ruta),
            "${MediaStore.Files.FileColumns.DATE_ADDED} >= ? OR ${MediaStore.Files.FileColumns.DATE_MODIFIED} >= ?",
            arrayOf("$desde", "$desde"), null,
        )?.use { c -> while (c.moveToNext()) c.getString(0)?.let { cola.trySend(Tarea.Archivo(File(it))) } }
        // Un margen, porque un archivo puede registrarse un poco después de llegar; los repetidos se saltan.
        ajustes.edit().putLong("archivos", ahora - 60).apply()
    }

    private fun mirar(d: File) {
        if (carpetas.containsKey(d.path)) return
        val o = object : FileObserver(d, FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or FileObserver.CREATE) {
            override fun onEvent(evento: Int, nombre: String?) {
                val f = File(d, nombre ?: return)
                if (evento and ES_CARPETA != 0) { if (carpetas.size < 3000) mirar(f) }
                else if (evento and (CLOSE_WRITE or MOVED_TO) != 0) cola.trySend(Tarea.Archivo(f))
            }
        }
        carpetas[d.path] = o
        o.startWatching()
    }

    private fun fija(texto: String): Notification = NotificationCompat.Builder(this, "vigilancia")
        .setSmallIcon(R.drawable.ic_aviso).setContentTitle("Vigilancia activa").setContentText(texto)
        .setOngoing(true).setSilent(true).setContentIntent(abrir(null, null)).build()

    private fun actualizarFija(texto: String) = notificar(FIJA, fija(texto))

    private fun avisar(titulo: String, texto: String, tipo: String, valor: String) {
        analizador.historial.agregar(Alerta(System.currentTimeMillis(), titulo, texto, tipo, valor))
        notificar(
        valor.hashCode(),
        NotificationCompat.Builder(this, "alertas").setSmallIcon(R.drawable.ic_aviso)
            .setContentTitle(titulo).setContentText(texto).setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(abrir(tipo, valor)).build(),
        )
    }

    // Sin permiso de notificaciones, Android simplemente no la muestra.
    private fun notificar(id: Int, n: Notification) = getSystemService(NotificationManager::class.java).notify(id, n)

    private fun abrir(tipo: String?, valor: String?): PendingIntent = PendingIntent.getActivity(
        this, valor.hashCode(),
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (tipo != null) { data = Uri.fromParts("centinela", valor, tipo) } },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val FIJA = 1
        private const val ES_CARPETA = 0x40000000
        @Volatile var activo = false
            private set

        fun ajustes(c: Context) = c.getSharedPreferences("vigilancia", Context.MODE_PRIVATE)
        fun activada(c: Context) = ajustes(c).getBoolean("activada", false)

        fun activar(c: Context, si: Boolean) {
            val e = ajustes(c).edit().putBoolean("activada", si)
            // Al encenderla se cuenta desde ahora; lo anterior lo cubre el análisis completo.
            if (si) e.putLong("apps", System.currentTimeMillis()).putLong("archivos", System.currentTimeMillis() / 1000)
            e.apply()
            if (si) arrancar(c) else c.stopService(Intent(c, Vigilante::class.java))
        }

        fun arrancar(c: Context) {
            if (!activada(c)) return
            try {
                ContextCompat.startForegroundService(c, Intent(c, Vigilante::class.java))
            } catch (e: IllegalStateException) {
                Log.w("Centinela", "Android no dejó iniciar la vigilancia", e)
            }
        }

        fun crearCanales(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel("vigilancia", "Vigilancia activa", NotificationManager.IMPORTANCE_LOW),
                NotificationChannel("alertas", "Alertas de riesgo", NotificationManager.IMPORTANCE_HIGH),
            ),
        )
    }
}

/** Reanuda la vigilancia al encender el teléfono o al actualizar Centinela. */
class AlEncender : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) Vigilante.arrancar(c)
    }
}
