package com.hossa.centinela

import android.app.ActivityManager
import android.app.AlarmManager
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
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.FileObserver
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.security.KeyChain
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hossa.centinela.nucleo.Informe
import com.hossa.centinela.nucleo.Nivel
import com.hossa.centinela.nucleo.ReglasEntorno
import com.hossa.centinela.nucleo.Textos
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Revisa cada app y cada archivo que entra, mientras la vigilancia esté activada. */
class Vigilante : Service() {
    private sealed interface Tarea {
        data class App(val paquete: String) : Tarea
        data class Archivo(val archivo: File, val reintento: Boolean = false) : Tarea
        /** Se guarda solo cuando lo anterior de la cola ya se revisó: si el sistema mata la app, no se salta nada. */
        data class Marca(val clave: String, val valor: Long) : Tarea
        data object Accesos : Tarea
        data object Entorno : Tarea
        data object Carpetas : Tarea
        data object RepasarEspias : Tarea
    }

    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Dos colas: mil fotos nuevas no pueden hacer esperar a una app recién instalada.
    private val urgentes = Channel<Tarea>(Channel.UNLIMITED)
    private val archivos = Channel<Tarea>(Channel.UNLIMITED)
    private val recientes = Channel<Unit>(Channel.CONFLATED)
    private val encolados = ConcurrentHashMap.newKeySet<String>()
    /** Lo que no se pudo consultar en línea o leer. En disco, para no olvidarlo si el sistema cierra la app. */
    private val pendientes = ConcurrentHashMap.newKeySet<String>()
    private val intentos = ConcurrentHashMap<String, Int>()
    private val avisados = ConcurrentHashMap.newKeySet<String>()
    private var ultimaFija = 0L
    private var revisadosDesdeFija = 0
    private val carpetas = ConcurrentHashMap<String, FileObserver>()
    private val vistos = object : LinkedHashMap<String, String>() {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 20_000
    }
    private val rafaga = ArrayDeque<Long>()
    private var consultadoHasta = 0L
    private var iniciada = false
    private val analizador by lazy { Analizador.de(this) }
    private val ajustes by lazy { ajustes(this) }

    private val apps = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            i.data?.schemeSpecificPart?.let { urgentes.trySend(Tarea.App(it)) }
        }
    }
    private val medios = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(propio: Boolean) { recientes.trySend(Unit) }
    }
    private val permisos = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(propio: Boolean) { urgentes.trySend(Tarea.Accesos) }
    }

    private val entorno = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(propio: Boolean) { urgentes.trySend(Tarea.Entorno) }
    }
    private val certificados = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { urgentes.trySend(Tarea.Entorno) }
    }
    private val vpn = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { urgentes.trySend(Tarea.Entorno) }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        crearCanales(this)
        val tipo = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, FIJA, fija("Atenta a apps y archivos nuevos"), tipo)
        } catch (e: RuntimeException) {
            // Android puede negarlo si lo revive en segundo plano. Mejor avisar que cerrarse con un error.
            Log.w("Centinela", "Android no dejó mantener la vigilancia", e)
            avisarCaida(this)
            stopSelf()
            return
        }
        iniciada = true
        anotarHueco()
        ajustes.edit().putBoolean("viva", true).putLong("inicio", System.currentTimeMillis())
            .remove("detenida").remove("caidaAvisada").apply()
        pendientes += ajustes.getStringSet("pendientes", emptySet()).orEmpty()
        analizador.lector.limpiarTemporales()
        ambito.launch { proteger("archivo que cerró la app") { saltarElQueCerro() } }
        getSystemService(NotificationManager::class.java).cancel(CAIDA)
        consultadoHasta = ajustes.getLong("archivos", System.currentTimeMillis() / 1000)
        ContextCompat.registerReceiver(
            this, apps, IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, medios)
        listOf(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "enabled_notification_listeners").forEach {
            contentResolver.registerContentObserver(Settings.Secure.getUriFor(it), false, permisos)
        }
        listOf(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_INPUT_METHODS),
            Settings.Global.getUriFor(Settings.Global.ADB_ENABLED),
        ).forEach { contentResolver.registerContentObserver(it, false, entorno) }
        ContextCompat.registerReceiver(this, certificados, IntentFilter(KeyChain.ACTION_TRUST_STORE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        getSystemService(ConnectivityManager::class.java).registerNetworkCallback(
            NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_VPN).removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), vpn,
        )
        _activo.value = true
        ambito.launch { for (t in urgentes) atender(t) }
        ambito.launch { for (t in archivos) atender(t) }
        ambito.launch {
            for (x in recientes) {
                proteger("archivos recientes") { revisarRecientes() }
                delay(2000)
            }
        }
        // Respaldo: el sistema a veces no avisa de un archivo o congela el servicio un rato.
        ambito.launch {
            while (isActive) {
                proteger("repaso") { repaso() }
                delay(30 * 60_000L)
            }
        }
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (!iniciada) return START_NOT_STICKY
        urgentes.trySend(Tarea.Carpetas)
        recientes.trySend(Unit)
        return START_STICKY
    }

    override fun onDestroy() {
        if (iniciada) {
            _activo.value = false
            // Si no la apagaste tú, la cerró el sistema: se anota la hora para contártelo.
            if (activada(this)) ajustes.edit().putLong("detenida", System.currentTimeMillis()).apply()
            else ajustes.edit().putBoolean("viva", false).apply()
            unregisterReceiver(apps)
            contentResolver.unregisterContentObserver(medios)
            contentResolver.unregisterContentObserver(permisos)
            contentResolver.unregisterContentObserver(entorno)
            unregisterReceiver(certificados)
            getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(vpn)
            carpetas.values.forEach { it.stopWatching() }
        }
        ambito.cancel()
        super.onDestroy()
    }

    /** Si la vigilancia se cortó sin apagarla tú, guarda desde cuándo para contarlo en pantalla. */
    private fun anotarHueco() {
        if (!ajustes.getBoolean("viva", false)) return
        val inicio = ajustes.getLong("inicio", 0)
        // La primera salida después de arrancar es la caída de verdad; las siguientes son de procesos abiertos solo un momento.
        val salidas = try {
            getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(packageName, 0, 0)
                .map { it.timestamp }.filter { it > inicio }
        } catch (e: RuntimeException) {
            emptyList()
        }
        val encendido = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val desde = (salidas + ajustes.getLong("detenida", 0)).filter { it > inicio }.minOrNull()
            // Tras un reinicio puede no quedar registro: cuenta desde que el teléfono encendió.
            ?: encendido.takeIf { it > inicio } ?: return
        val ahora = System.currentTimeMillis()
        // Un par de minutos es lo normal al actualizar la app o encender el teléfono.
        if (ahora - desde > 5 * 60_000L) ajustes.edit().putLong("huecoDesde", desde).putLong("huecoHasta", ahora).apply()
    }

    private suspend fun repaso() {
        urgentes.trySend(Tarea.Accesos)
        urgentes.trySend(Tarea.Entorno)
        buscarVersion()
        // Una app puede entrar sin permisos y recibirlos días después: ahí se vuelve a revisar.
        proteger("permisos") { revisarPermisos() }
        val ahora = System.currentTimeMillis()
        analizador.lector.appsDesde(ajustes.getLong("apps", ahora)).forEach { urgentes.trySend(Tarea.App(it)) }
        urgentes.trySend(Tarea.Marca("apps", ahora))
        recientes.trySend(Unit)
        // Lo que no se pudo consultar o leer se intenta otra vez, sin repetir el aviso si nada cambió.
        val otra = pendientes.toList()
        pendientes -= otra.toSet()
        otra.forEach { if (it.startsWith("/")) encolar(File(it), reintento = true) else urgentes.trySend(Tarea.App(it)) }
        if (analizador.lista.toca()) try {
            analizador.actualizarLista()
        } catch (e: IOException) {
            Log.w("Centinela", "No se pudo actualizar la lista", e)
        }
        // La lista también se puede actualizar desde la pantalla: se repasa siempre que haya cambiado.
        if (ajustes.getLong("listaRepasada", 0) != analizador.lista.fecha) {
            urgentes.trySend(Tarea.RepasarEspias)
            urgentes.trySend(Tarea.Marca("listaRepasada", analizador.lista.fecha))
        }
    }

    private fun revisarPermisos() {
        val hoy = analizador.lector.permisosDeTodas()
        val guardado = ajustes.getStringSet("permisosVistos", null)
        val antes = guardado?.associate { it.substringBefore('=') to it.substringAfter('=') }
        if (antes != null) hoy.filter { (p, v) -> p in antes && antes[p] != v }.keys.forEach { urgentes.trySend(Tarea.App(it)) }
        val nuevo = hoy.map { "${it.key}=${it.value}" }.toSet()
        if (nuevo != guardado) ajustes.edit().putStringSet("permisosVistos", nuevo).apply()
    }

    private fun buscarVersion() {
        val v = analizador.versiones
        if (v.toca()) try { v.consultar() } catch (e: IOException) { Log.w("Centinela", "No se pudo buscar una versión nueva", e) }
        v.nueva?.let { if (v.porAvisar(it)) notificar(this, VERSION, alerta(this, "Hay una Centinela nueva: ${it.nombre}", it.cambios.ifEmpty { "Toca para ver cómo actualizarla." }, null, null)) }
    }

    private fun guardarPendientes() = ajustes.edit().putStringSet("pendientes", pendientes.toSet()).apply()

    private fun dejarPendiente(que: String) {
        if (pendientes.size < 300 && pendientes.add(que)) guardarPendientes()
    }

    /** Si un instalador cerró la app al revisarlo, no se vuelve a abrir en cada arranque: se avisa y se salta. */
    private fun saltarElQueCerro() {
        val ruta = ajustes.getString("enCurso", null) ?: return
        val f = File(ruta)
        val cual = "$ruta|${marca(f)}"
        // Pudo ser casualidad: un reinicio o una actualización justo en ese momento. Se le da otra oportunidad antes de culparlo.
        if (ajustes.getString("cerroUnaVez", null) != cual) {
            ajustes.edit().remove("enCurso").putString("cerroUnaVez", cual).apply()
            if (f.isFile) encolar(f, reintento = true)
            return
        }
        ajustes.edit().remove("enCurso").remove("cerroUnaVez").putString("saltado", cual).apply()
        if (f.isFile) avisar(
            "No pude revisarlo: ${Textos.visible(f.name)}",
            "Este archivo cerró a Centinela mientras lo revisaba. Si no lo esperabas, no lo abras y bórralo.", "ruta", ruta, Nivel.PELIGRO,
        )
    }

    private fun marca(f: File) = "${f.length()}|${f.lastModified()}"

    private suspend fun atender(t: Tarea) = proteger(t.toString()) {
        when (t) {
            is Tarea.App -> revisarApp(t.paquete)
            is Tarea.Archivo -> {
                encolados -= t.archivo.path
                try {
                    revisarArchivo(t.archivo, t.reintento)
                } catch (e: IOException) {
                    // Puede estar todavía copiándose. Tres intentos y se deja.
                    if (t.archivo.isFile && intentos.merge(t.archivo.path, 1, Int::plus)!! <= 3) dejarPendiente(t.archivo.path)
                    throw e
                } catch (e: OutOfMemoryError) {
                    avisar("No pude revisarlo: ${Textos.visible(t.archivo.name)}", "Necesita más memoria de la que tengo. Si no lo esperabas, no lo abras.", "ruta", t.archivo.path, Nivel.REVISAR)
                }
            }
            is Tarea.Marca -> ajustes.edit().putLong(t.clave, t.valor).apply()
            Tarea.Accesos -> revisarAccesos()
            Tarea.Entorno -> revisarEntorno()
            Tarea.RepasarEspias -> repasarEspias()
            Tarea.Carpetas -> if (Environment.isExternalStorageManager())
                analizador.lector.carpetasVigiladas().forEach(::mirar)
        }
    }

    /** Un archivo o una app con problemas no puede tumbar la vigilancia. */
    private suspend fun proteger(que: String, hacer: suspend () -> Unit) {
        try {
            hacer()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Centinela", "No se pudo atender: $que", e)
        } catch (e: OutOfMemoryError) {
            Log.w("Centinela", "Sin memoria al atender: $que")
        } catch (e: StackOverflowError) {
            Log.w("Centinela", "Demasiado anidado: $que")
        }
    }

    private fun encolar(f: File, reintento: Boolean = false) {
        // La prueba del usuario no espera detrás de una avalancha.
        val cola = if (f.name.startsWith(PRUEBA)) urgentes else archivos
        if (encolados.add(f.path)) cola.trySend(Tarea.Archivo(f, reintento))
    }

    private fun visto(clave: String): String? = synchronized(vistos) { vistos[clave] }
    private fun marcarVisto(clave: String, marca: String) = synchronized(vistos) { vistos[clave] = marca }

    private fun revisarApp(paquete: String) {
        if (paquete == packageName) return
        val a = analizador.app(paquete) ?: return
        if (a.sinConsultar) dejarPendiente(paquete)
        val marca = "${a.ficha.actualizada}|${a.informe.puntaje}|${a.nivel}|${a.cambios}"
        if (visto("app:$paquete") == marca) return
        when {
            a.nivel != Nivel.BAJO -> avisar("${a.nivel.texto}: ${Textos.visible(a.ficha.nombre)}", motivo(a.informe), "paquete", paquete, a.nivel)
            a.cambios.isNotEmpty() -> avisar("Cambió: ${Textos.visible(a.ficha.nombre)}", a.cambios.joinToString("\n"), "paquete", paquete, Nivel.REVISAR)
            else -> actualizarFija("${Textos.visible(a.ficha.nombre)}: ${if (a.sinConsultar) "sin señales, falta la consulta en línea" else "riesgo bajo"}")
        }
        marcarVisto("app:$paquete", marca)
    }

    private fun motivo(i: Informe) = i.hallazgos.firstOrNull()?.let { "${it.titulo}. ${it.explicacion}" }.orEmpty()

    private fun revisarArchivo(f: File, reintento: Boolean) {
        if (!f.isFile || f.name.startsWith(".pending-") || f.name.startsWith(".trashed-") ||
            f.extension.lowercase() in setOf("crdownload", "part", "tmp", "download")
        ) return
        val marca = marca(f)
        val antes = visto(f.path)
        if (!reintento && antes?.substringBeforeLast('|') == marca) return
        if (ajustes.getString("saltado", null) == "${f.path}|$marca") return
        // Se anota en disco antes de abrir un instalador, por si está hecho para tumbar a quien lo revise.
        val delicado = f.extension.lowercase() in setOf("apk", "apks", "xapk", "apkm", "zip", "pdf", "html", "htm", "svg")
        if (delicado) ajustes.edit().putString("enCurso", f.path).commit()
        val a = try {
            analizador.archivo(f)
        } finally {
            if (delicado) ajustes.edit().remove("enCurso").apply()
        }
        intentos.remove(f.path)
        if (a.sinConsultar) dejarPendiente(f.path)
        val completa = "$marca|${a.informe.puntaje}"
        marcarVisto(f.path, completa)
        // Al reintentar solo se avisa si el resultado es otro.
        if (antes == completa) return
        val nombre = Textos.visible(f.name)
        when {
            a.informe.nivel == Nivel.BAJO -> {
                // Pudo haber un aviso de cuando la descarga iba por la mitad.
                if (avisados.remove(f.path)) getSystemService(NotificationManager::class.java).cancel(f.path.hashCode())
                revisadosDesdeFija++
                actualizarFija("$nombre: ${if (a.sinConsultar) "sin señales, falta la consulta en línea" else "riesgo bajo"}")
            }
            a.informe.esPrueba -> avisar(
                "Prueba superada", "Centinela detectó el archivo de prueba y te pudo avisar.", "prueba", f.path, Nivel.BAJO,
            )
            else -> avisar("${a.informe.etiqueta}: $nombre", motivo(a.informe), "ruta", f.path, a.informe.nivel)
        }
    }

    /** Avisa cuando una app acaba de recibir accesibilidad, notificaciones o administración. */
    private fun revisarAccesos() {
        val control = analizador.lector.Control()
        val hoy = control.accesos.map { "${it.first}|${it.second}" }.toSet()
        // En disco, para notar también lo que cambió mientras la vigilancia estaba caída.
        val antes = ajustes.getStringSet("accesos", null)
        if (antes != null) (hoy - antes).groupBy({ it.substringBefore('|') }, { it.substringAfter('|') }).forEach { (paquete, cuales) ->
            if (paquete == packageName) return@forEach
            val a = analizador.app(paquete, control) ?: return@forEach
            if (a.ficha.deFabrica) return@forEach
            avisar(
                "Recibió control del teléfono: ${Textos.visible(a.ficha.nombre)}",
                "Acaba de activarse: ${cuales.joinToString(", ")}. Si no fuiste tú, quítaselo ya.", "paquete", paquete, Nivel.PELIGRO,
            )
        }
        if (antes != hoy) ajustes.edit().putStringSet("accesos", hoy).apply()
    }

    /** Avisa si aparece un teclado, un certificado o una VPN, o si alguien enciende la depuración USB. */
    private fun revisarEntorno() {
        val leido = Entornos(this, analizador).leer(completo = false)
        val hoy = ReglasEntorno.claves(leido)
        val antes = ajustes.getStringSet("entorno", null)
        // La primera vez solo se anota cómo está el teléfono; lo que ya había se ve en «¿Me vigilan?».
        if (antes != null) ReglasEntorno.nuevas(antes, hoy).forEach { (clave, aviso) ->
            avisar(aviso.first, aviso.second, "revision", clave, Nivel.REVISAR)
        }
        val guardar = ReglasEntorno.recordar(antes.orEmpty(), hoy.keys, leido.fallidas)
        if (antes != guardar) ajustes.edit().putStringSet("entorno", guardar).apply()
    }

    /** La lista nueva puede incluir apps que ya estaban instaladas. */
    private fun repasarEspias() {
        val control = analizador.lector.Control()
        analizador.lector.apps().filter { analizador.esEspia(it, control) }.forEach(::revisarApp)
    }

    private fun revisarRecientes() {
        if (!Environment.isExternalStorageManager()) return
        val ahora = System.currentTimeMillis() / 1000
        @Suppress("DEPRECATION") val ruta = MediaStore.Files.FileColumns.DATA
        contentResolver.query(
            MediaStore.Files.getContentUri("external"), arrayOf(ruta),
            "${MediaStore.Files.FileColumns.DATE_ADDED} >= ? OR ${MediaStore.Files.FileColumns.DATE_MODIFIED} >= ?",
            arrayOf("$consultadoHasta", "$consultadoHasta"), null,
        )?.use { c -> while (c.moveToNext()) c.getString(0)?.let { encolar(File(it)) } }
        // Un margen, porque un archivo puede registrarse un poco después de llegar; los repetidos se saltan.
        consultadoHasta = ahora - 60
        archivos.trySend(Tarea.Marca("archivos", consultadoHasta))
    }

    private fun mirar(d: File) {
        if (carpetas.size >= 1500 || carpetas.containsKey(d.path)) return
        val o = object : FileObserver(
            d, FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or FileObserver.CREATE or
                FileObserver.DELETE_SELF or FileObserver.MOVE_SELF,
        ) {
            override fun onEvent(evento: Int, nombre: String?) {
                if (evento and (DELETE_SELF or MOVE_SELF) != 0) {
                    carpetas.remove(d.path)?.stopWatching()
                    return
                }
                val f = File(d, nombre ?: return)
                if (evento and ES_CARPETA != 0) {
                    // Una carpeta puede llegar ya con cosas adentro.
                    ambito.launch {
                        proteger("carpeta nueva") {
                            f.walkTopDown().maxDepth(6).take(5000).forEach { if (it.isDirectory) mirar(it) else encolar(it) }
                        }
                    }
                } else if (evento and (CLOSE_WRITE or MOVED_TO) != 0) encolar(f)
            }
        }
        carpetas[d.path] = o
        o.startWatching()
    }

    private fun fija(texto: String): Notification = NotificationCompat.Builder(this, "vigilancia")
        .setSmallIcon(R.drawable.ic_aviso).setColor(DORADO).setContentTitle("Vigilancia activa").setContentText(texto)
        .setVisibility(NotificationCompat.VISIBILITY_SECRET).setOngoing(true).setSilent(true).setOnlyAlertOnce(true).setContentIntent(abrir(this, null, null)).build()

    /** Como mucho una vez cada diez segundos: con mil fotos, reescribirla mil veces solo gasta batería. */
    private fun actualizarFija(ultimo: String) {
        val ahora = System.currentTimeMillis()
        if (!_activo.value || ahora - ultimaFija < 10_000) return
        ultimaFija = ahora
        notificar(this, FIJA, fija(if (revisadosDesdeFija > 1) "Revisé $revisadosDesdeFija archivos seguidos" else "Revisé $ultimo"))
        revisadosDesdeFija = 0
    }

    private fun avisar(titulo: String, texto: String, tipo: String, valor: String, nivel: Nivel) {
        val ahora = System.currentTimeMillis()
        // Solo se agrupa lo dudoso. Lo de riesgo alto siempre sale con su nombre.
        val seguidos = if (tipo != "ruta" || nivel == Nivel.PELIGRO) 0 else synchronized(rafaga) {
            while (rafaga.isNotEmpty() && ahora - rafaga.first() > 10 * 60_000L) rafaga.removeFirst()
            rafaga.addLast(ahora)
            rafaga.size
        }
        // Primero el aviso y después el historial: si la memoria está llena, al menos te enteras.
        if (seguidos > 5) notificar(
            this, VARIOS, alerta(this, "$seguidos archivos por revisar", "Llegaron muchos seguidos. Míralos en el historial.", "historial", ""),
        ) else notificar(this, valor.hashCode(), alerta(this, titulo, texto, tipo, valor))
        avisados += valor
        try {
            analizador.historial.agregar(Alerta(ahora, titulo, texto, tipo, valor))
        } catch (e: IOException) {
            Log.w("Centinela", "No se pudo guardar en el historial", e)
        }
    }

    companion object {
        private const val FIJA = 1
        private const val CAIDA = 2
        private const val VARIOS = 3
        private const val VERSION = 4
        const val PRUEBA = "centinela-prueba-"
        private const val ES_CARPETA = 0x40000000
        private const val DORADO = 0xFF7A5A00.toInt()
        private val _activo = MutableStateFlow(false)
        /** Si el servicio está corriendo de verdad, no solo si el interruptor está encendido. */
        val activo = _activo.asStateFlow()

        fun ajustes(c: Context) = c.getSharedPreferences("vigilancia", Context.MODE_PRIVATE)
        fun activada(c: Context) = ajustes(c).getBoolean("activada", false)

        fun activar(c: Context, si: Boolean) {
            val estaba = activada(c)
            val e = ajustes(c).edit().putBoolean("activada", si)
            // Solo al encenderla de verdad se cuenta desde ahora. Si estaba encendida y se cayó, hay que revisar lo que se perdió.
            if (si && !estaba) e.putLong("apps", System.currentTimeMillis()).putLong("archivos", System.currentTimeMillis() / 1000)
                .remove("accesos").remove("entorno").remove("permisosVistos").remove("huecoDesde").remove("huecoHasta").putBoolean("viva", false).remove("detenida")
            e.apply()
            if (si) arrancar(c) else {
                c.stopService(Intent(c, Vigilante::class.java))
                c.getSystemService(AlarmManager::class.java).cancel(revivir(c))
            }
        }

        fun arrancar(c: Context): Boolean {
            if (!activada(c)) return false
            // Antes de arrancar: si Android lo niega, la alarma queda para volver a intentarlo.
            programarRevivir(c)
            return try {
                ContextCompat.startForegroundService(c, Intent(c, Vigilante::class.java)); true
            } catch (e: IllegalStateException) {
                Log.w("Centinela", "Android no dejó iniciar la vigilancia", e); false
            }
        }

        private fun revivir(c: Context) = PendingIntent.getBroadcast(
            c, 0, Intent(c, Revivir::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** Una alarma sobrevive aunque el sistema cierre la app; así se nota que la vigilancia murió. */
        private fun programarRevivir(c: Context) = c.getSystemService(AlarmManager::class.java).setInexactRepeating(
            AlarmManager.RTC, System.currentTimeMillis() + AlarmManager.INTERVAL_HALF_HOUR, AlarmManager.INTERVAL_HALF_HOUR, revivir(c),
        )

        /** Una sola vez por caída: repetirlo cada media hora solo lograría que silencies las alertas. */
        fun avisarCaida(c: Context) {
            if (ajustes(c).getBoolean("caidaAvisada", false)) return
            ajustes(c).edit().putBoolean("caidaAvisada", true).apply()
            crearCanales(c)
            notificar(c, CAIDA, alerta(c, "La vigilancia se detuvo", "El teléfono cerró Centinela. Toca para reanudarla y revisar lo que llegó.", null, null))
        }

        /** No sale en la pantalla bloqueada: ahí podría leerla justo la persona que te vigila. */
        private fun alerta(c: Context, titulo: String, texto: String, tipo: String?, valor: String?) =
            NotificationCompat.Builder(c, "alertas").setVisibility(NotificationCompat.VISIBILITY_SECRET).setSmallIcon(R.drawable.ic_aviso).setColor(DORADO)
                .setContentTitle(titulo).setContentText(texto).setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setOnlyAlertOnce(true).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(abrir(c, tipo, valor)).build()

        /** Un aviso por número, sin sonido: el teléfono ya está sonando o pediste que no suene. */
        fun avisarLlamada(c: Context, titulo: String, texto: String, id: String) {
            crearCanales(c)
            notificar(c, "llamada:$id".hashCode(), NotificationCompat.Builder(c, "llamadas").setVisibility(NotificationCompat.VISIBILITY_SECRET).setTimeoutAfter(24 * 60 * 60_000L).setSmallIcon(R.drawable.ic_aviso).setColor(DORADO)
                .setContentTitle(titulo).setContentText(texto).setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setAutoCancel(true).setContentIntent(abrir(c, "sospechosos", "")).build())
        }

        // Sin permiso de notificaciones, Android simplemente no la muestra.
        private fun notificar(c: Context, id: Int, n: Notification) = c.getSystemService(NotificationManager::class.java).notify(id, n)

        private fun abrir(c: Context, tipo: String?, valor: String?): PendingIntent = PendingIntent.getActivity(
            c, "$tipo$valor".hashCode(),
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply {
                    if (tipo != null) data = Uri.fromParts("centinela", valor.orEmpty(), tipo)
                    putExtra("sello", sello(c))
                },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** Contraseña interna: así solo los avisos de Centinela pueden abrir una ficha, y no cualquier app. */
        fun sello(c: Context): String = ajustes(c).getString("sello", null)
            ?: java.util.UUID.randomUUID().toString().also { ajustes(c).edit().putString("sello", it).apply() }

        fun crearCanales(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel("vigilancia", "Vigilancia activa", NotificationManager.IMPORTANCE_LOW),
                NotificationChannel("alertas", "Alertas de riesgo", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel("llamadas", "Números que no conoces", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false) },
            ),
        )
    }
}

/** Reanuda la vigilancia al encender el teléfono o al actualizar Centinela. */
class AlEncender : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (Vigilante.activada(c) && !Vigilante.arrancar(c)) Vigilante.avisarCaida(c)
        }
    }
}

/** Cada media hora: si la vigilancia debería estar encendida y no lo está, la revive o avisa. */
class Revivir : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Vigilante.activada(c) && !Vigilante.activo.value && !Vigilante.arrancar(c)) Vigilante.avisarCaida(c)
    }
}
