package com.hossa.centinela

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hossa.centinela.nucleo.Decision
import com.hossa.centinela.nucleo.EnlaceRevisado
import com.hossa.centinela.nucleo.Filtros
import com.hossa.centinela.nucleo.Informe
import com.hossa.centinela.nucleo.Nivel
import com.hossa.centinela.nucleo.Novedad
import com.hossa.centinela.nucleo.Punto
import com.hossa.centinela.nucleo.ReglasArchivo
import com.hossa.centinela.nucleo.ReglasEnlace
import com.hossa.centinela.nucleo.ReglasEntorno
import com.hossa.centinela.nucleo.ReglasLlamada
import com.hossa.centinela.nucleo.ReglasMensaje
import com.hossa.centinela.nucleo.Sospechoso
import com.hossa.centinela.nucleo.Telefonos
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException

data class Estado(
    val analizando: Boolean = false,
    val paso: String = "",
    val avance: Float = 0f,
    val listo: Boolean = false,
    /** Momento del último análisis completo, aunque sus detalles ya no estén en memoria. */
    val fecha: Long = 0,
    val resumenAlto: Int = 0,
    val resumenRevisar: Int = 0,
    /** Si el último análisis incluyó los archivos. Se guarda: un resultado a medias no debe parecer completo. */
    val fechaConArchivos: Boolean = false,
    /** Alertas de la vigilancia posteriores al último análisis. */
    val nuevas: Int = 0,
    val permisoArchivos: Boolean = false,
    val permisoAvisos: Boolean = true,
    val bateriaLibre: Boolean = false,
    val vigilancia: Boolean = false,
    val vigilando: Boolean = false,
    val arrancando: Boolean = false,
    val huecoDesde: Long = 0,
    val huecoHasta: Long = 0,
    val probando: Boolean = false,
    val prueba: String? = null,
    val conClave: Boolean = false,
    val problemaNube: String? = null,
    val archivosIncluidos: Boolean = false,
    val apps: List<AppRevisada> = emptyList(),
    val appsSinLeer: Int = 0,
    /** Solo las de fábrica que tienen algo que mostrar. */
    val fabrica: List<AppRevisada> = emptyList(),
    val totalFabrica: Int = 0,
    /** Solo los archivos que piden atención. */
    val archivos: List<ArchivoRevisado> = emptyList(),
    val archivosRevisados: Int = 0,
    val sinLeer: Int = 0,
    val aviso: String? = null,
    /** Lo que llega de una notificación se muestra aparte, sin mezclarlo con el último análisis. */
    val sueltaApp: AppRevisada? = null,
    val sueltoArchivo: ArchivoRevisado? = null,
    val abrirPaquete: String? = null,
    val abrirRuta: String? = null,
    val abrirPantalla: String? = null,
    val historial: List<Alerta> = emptyList(),
    val fechaLista: Long = 0,
    val actualizandoLista: Boolean = false,
    val textoEnlace: String = "",
    val enlaces: List<EnlaceRevisado> = emptyList(),
    val enlacesRevisados: Boolean = false,
    /** Resultado de las consultas de cada enlace. */
    val notas: Map<String, String> = emptyMap(),
    /** Respaldo leído, a la espera de que el usuario confirme en qué apps va a confiar. */
    val respaldo: Analizador.Respaldo? = null,
    val respaldoApps: List<String> = emptyList(),
    val candado: Boolean = false,
    /** Versión más nueva que esta, si la hay. */
    val novedad: Novedad? = null,
    val filtros: Filtros = Filtros(),
    val filtroElegido: Boolean = false,
    val sospechosos: List<Sospechoso> = emptyList(),
    /** El mensaje completo, aunque no traiga enlaces. */
    val mensaje: Informe? = null,
    val mensajeGuardado: Boolean = false,
    /** Resultado de «¿Me vigilan?»; null mientras se revisa. */
    val revision: List<Punto>? = null,
) {
    private val niveles get() = (apps + fabrica).map { it.nivel } + archivos.map { it.informe.nivel }
    val peligros get() = niveles.count { it == Nivel.PELIGRO }
    val porRevisar get() = niveles.count { it == Nivel.REVISAR }
    val total get() = apps.size + totalFabrica + if (archivosIncluidos) archivosRevisados else 0
    // Lo recién revisado manda sobre el último análisis, que puede ser de antes de que la app cambiara.
    fun app(paquete: String?) = sueltaApp?.takeIf { it.ficha.paquete == paquete } ?: (apps + fabrica).find { it.ficha.paquete == paquete }
    fun archivo(ruta: String?) = sueltoArchivo?.takeIf { it.archivo.path == ruta } ?: archivos.find { it.archivo.path == ruta }
}

class Modelo(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication()
    private val analizador = Analizador.de(app)
    private val lector = analizador.lector
    private val resumen = app.getSharedPreferences("resumen", Context.MODE_PRIVATE)
    private val _estado = MutableStateFlow(situacion(Estado()))
    val estado = _estado.asStateFlow()
    private var trabajo: Job? = null

    init {
        viewModelScope.launch { analizador.sospechosos.lista.collect { l -> _estado.update { it.copy(sospechosos = l) } } }
        viewModelScope.launch { Vigilante.activo.collect { a -> _estado.update { situacion(it).copy(vigilando = a) } } }
    }

    /** Refresca lo que depende del teléfono: permisos, vigilancia, historial. */
    private fun situacion(e: Estado): Estado {
        val v = Vigilante.ajustes(ctx)
        return e.copy(
            permisoArchivos = Environment.isExternalStorageManager(),
            permisoAvisos = NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
            bateriaLibre = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName),
            vigilancia = Vigilante.activada(ctx), vigilando = Vigilante.activo.value,
            huecoDesde = v.getLong("huecoDesde", 0), huecoHasta = v.getLong("huecoHasta", 0),
            filtros = analizador.sospechosos.filtros, filtroElegido = Filtro.elegida(ctx), sospechosos = analizador.sospechosos.lista.value,
            candado = Candado.puesto(ctx), novedad = analizador.versiones.nueva, conClave = analizador.nube.clave.isNotEmpty(), fechaLista = analizador.lista.fecha,
            fecha = resumen.getLong("fecha", 0), resumenAlto = resumen.getInt("alto", 0), resumenRevisar = resumen.getInt("revisar", 0),
            fechaConArchivos = resumen.getBoolean("archivos", false),
        )
    }

    /** Al volver a la app: mira permisos, quita lo desinstalado y reanuda la vigilancia si el sistema la cerró. */
    fun alVolver() {
        val antes = _estado.value.permisoArchivos
        _estado.update { situacion(it) }
        if (Vigilante.activada(ctx) && (!Vigilante.activo.value || (_estado.value.permisoArchivos && !antes))) Vigilante.arrancar(ctx)
        if (analizador.lista.toca()) actualizarLista(false)
        if (analizador.versiones.toca()) buscarVersion(false)
        // Si vienes de quitar algo en los ajustes, tiene que dejar de salir.
        if (_estado.value.revision != null) revisarEntorno(callado = true)
        _estado.value.sueltaApp?.ficha?.paquete?.let { p ->
            viewModelScope.launch {
                val hoy = withContext(Dispatchers.IO) { try { analizador.app(p) } catch (e: RuntimeException) { _estado.value.sueltaApp } }
                _estado.update { if (it.sueltaApp?.ficha?.paquete == p) it.copy(sueltaApp = hoy) else it }
            }
        }
        viewModelScope.launch {
            leerHistorial()
            if (_estado.value.analizando) return@launch
            val paquetes = _estado.value.apps.map { it.ficha.paquete }
            val rutas = _estado.value.archivos.map { it.archivo }
            val (faltan, idos) = withContext(Dispatchers.IO) {
                paquetes.filterNot(lector::instalada).toSet() to rutas.filterNot { it.exists() }.toSet()
            }
            if (faltan.isNotEmpty() || idos.isNotEmpty()) _estado.update { e ->
                e.copy(apps = e.apps.filterNot { it.ficha.paquete in faltan }, archivos = e.archivos.filterNot { it.archivo in idos })
            }
        }
    }

    fun vigilar(si: Boolean) {
        Vigilante.activar(ctx, si)
        _estado.update { situacion(it).copy(prueba = null) }
        if (si) esperarArranque() else viewModelScope.launch {
            // Queda escrito: si alguien la apaga a tus espaldas, lo verás en el historial.
            withContext(Dispatchers.IO) {
                try {
                    analizador.historial.agregar(Alerta(System.currentTimeMillis(), "Vigilancia apagada", "Alguien la apagó desde Centinela. Si no fuiste tú, enciéndela y activa el bloqueo en Ajustes.", "nota", "vigilancia"))
                } catch (e: IOException) {
                    Log.w("Centinela", "No se pudo guardar en el historial", e)
                }
            }
            leerHistorial()
        }
    }

    fun refrescar() = _estado.update { situacion(it) }

    fun filtrar(f: (Filtros) -> Filtros) {
        analizador.sospechosos.filtros = f(analizador.sospechosos.filtros)
        refrescar()
    }

    private fun lista(bien: String? = null, hacer: Sospechosos.() -> Unit) {
        viewModelScope.launch {
            val aviso = withContext(Dispatchers.IO) {
                try { analizador.sospechosos.hacer(); bien } catch (e: IOException) { "No pude guardarlo. Revisa si queda espacio" }
            }
            if (aviso != null) _estado.update { it.copy(aviso = aviso) }
        }
    }

    fun decidir(id: String, d: Decision) = lista { cambiar(id) { it.copy(decision = d) } }
    fun conservar(id: String, si: Boolean) = lista { cambiar(id) { it.copy(conservar = si) } }
    fun borrarSospechoso(id: String) = lista { borrar(id) }
    fun vaciarSospechosos() = lista { vaciar() }

    fun bloquear(numero: String) {
        val id = Telefonos.clave(numero)
        val ahora = System.currentTimeMillis()
        val aviso = if (_estado.value.filtros.activo && _estado.value.filtroElegido) "Bloqueado" else "Guardado. Enciende el filtro de llamadas para que funcione"
        lista(aviso) {
            val antes = lista.value.firstOrNull { it.llamada && it.id == id }
            guardar((antes ?: Sospechoso(id, true, id, primera = ahora, ultima = ahora, veces = 0)).copy(decision = Decision.BLOQUEADO))
        }
    }

    fun prefijo(escrito: String, poner: Boolean) {
        val p = Telefonos.prefijo(escrito) ?: return
        filtrar { it.copy(prefijos = if (poner) it.prefijos + p else it.prefijos - p) }
    }

    fun guardarMensaje(quien: String) {
        val e = _estado.value
        val informe = e.mensaje ?: return
        val texto = e.textoEnlace.trim().take(4000)
        val ahora = System.currentTimeMillis()
        val id = "m:" + java.security.MessageDigest.getInstance("SHA-256").digest("$quien|$texto".toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        _estado.update { it.copy(mensajeGuardado = true) }
        lista("Guardado en Sospechosos") {
            guardar(Sospechoso(id, false, quien.trim().take(60), texto, informe.hallazgos.map { it.titulo }.distinct().take(4), ahora, ahora, conservar = true))
        }
    }

    fun exportarSospechosos(destino: Uri) = respaldo("Lista exportada") {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
        val salida = ctx.contentResolver.openOutputStream(destino, "wt") ?: throw IOException("sin acceso")
        val s = analizador.sospechosos
        salida.use { it.write(ReglasLlamada.informe(s.lista.value, s.filtros.prefijos) { t -> f.format(t) }.toByteArray()) }
    }

    fun buscarVersion(pedida: Boolean) {
        viewModelScope.launch {
            val fallo = withContext(Dispatchers.IO) { try { analizador.versiones.consultar(); null } catch (e: IOException) { Log.w("Centinela", "Sin versión", e); "No pude buscar. Revisa tu conexión" } }
            _estado.update { s -> situacion(s).let { if (pedida) it.copy(aviso = fallo ?: if (it.novedad == null) "Ya tienes la última versión" else "Hay una versión nueva") else it } }
        }
    }

    fun revisarEntorno(callado: Boolean = false) {
        if (!callado) _estado.update { it.copy(revision = null) }
        viewModelScope.launch {
            val puntos = withContext(Dispatchers.IO) {
                val hoy = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(System.currentTimeMillis())
                try {
                    ReglasEntorno.revisar(Entornos(ctx, analizador).leer(completo = true), hoy)
                } catch (e: Exception) {
                    Log.w("Centinela", "Falló la revisión", e)
                    listOf(Punto(Nivel.REVISAR, "No pude terminar la revisión", "Algo del teléfono no se dejó leer. Toca «Revisar otra vez»."))
                }
            }
            _estado.update { it.copy(revision = puntos) }
        }
    }

    /** Vuelve a encenderla sin olvidar lo que llegó mientras estaba caída. */
    fun reanudar() {
        Vigilante.arrancar(ctx)
        esperarArranque()
    }

    private fun esperarArranque() {
        _estado.update { it.copy(arrancando = true) }
        viewModelScope.launch {
            delay(4000)
            _estado.update { situacion(it).copy(arrancando = false) }
        }
    }

    private suspend fun leerHistorial() {
        val historial = withContext(Dispatchers.IO) { analizador.historial.leer() }
        _estado.update { e ->
            // Solo cuentan las que siguen en el teléfono.
            e.copy(historial = historial, nuevas = historial.filter { it.cuando > e.fecha && e.fecha > 0 && it.tipo != "prueba" }
                .distinctBy { it.valor }.count {
                    when (it.tipo) {
                        "ruta" -> File(it.valor).exists()
                        "paquete" -> lector.instalada(it.valor)
                        else -> it.tipo == "revision"
                    }
                })
        }
    }

    /** Texto para mandar cuando algo falla. Lleva datos del teléfono y de la vigilancia, no apps ni archivos. */
    fun diagnostico(): String {
        val e = situacion(_estado.value)
        val v = Vigilante.ajustes(ctx)
        fun f(t: Long) = if (t == 0L) "nunca" else java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(t)
        val version = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (x: Exception) { "?" }
        val salidas = try {
            ctx.getSystemService(android.app.ActivityManager::class.java).getHistoricalProcessExitReasons(ctx.packageName, 0, 8)
                .joinToString("\n") { "  ${f(it.timestamp)} motivo ${it.reason} ${it.description.orEmpty().take(80)}" }
        } catch (x: RuntimeException) {
            "  no disponible"
        }
        return """
            Centinela $version
            Teléfono: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}, ${android.os.Build.VERSION.INCREMENTAL}
            Vigilancia: encendida=${e.vigilancia} corriendo=${e.vigilando} desde=${f(v.getLong("inicio", 0))}
            Última caída: ${f(e.huecoDesde)} a ${f(e.huecoHasta)}
            Permisos: archivos=${e.permisoArchivos} avisos=${e.permisoAvisos} batería libre=${e.bateriaLibre}
            Último análisis: ${f(e.fecha)} con archivos=${e.fechaConArchivos} apps=${e.apps.size} revisados=${e.archivosRevisados} sin leer=${e.sinLeer}+${e.appsSinLeer}
            Lista espía: ${f(e.fechaLista)}, consulta en línea=${e.conClave} ${e.problemaNube.orEmpty()}
            Filtro de llamadas: encendido=${e.filtros.activo} elegida=${e.filtroElegido} guardados=${e.sospechosos.size}
            Últimos cierres:
        """.trimIndent() + "\n" + salidas
    }

    fun olvidarHueco() {
        Vigilante.ajustes(ctx).edit().remove("huecoDesde").remove("huecoHasta").apply()
        _estado.update { situacion(it) }
    }

    /** Deja un archivo de prueba inofensivo y espera a que la vigilancia avise de verdad. */
    fun probarVigilancia() {
        if (_estado.value.probando) return
        _estado.update { it.copy(probando = true, prueba = null) }
        viewModelScope.launch {
            val resultado = withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                val carpeta = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val f = File(carpeta, "${Vigilante.PRUEBA}${System.currentTimeMillis() % 100_000}.txt")
                try {
                    f.writeText(ReglasArchivo.EICAR)
                    val inicio = System.currentTimeMillis()
                    var aviso = false
                    while (!aviso && System.currentTimeMillis() - inicio < 45_000) {
                        delay(500)
                        aviso = analizador.historial.leer().any { it.valor == f.path }
                    }
                    val s = (System.currentTimeMillis() - inicio + 999) / 1000
                    if (aviso && !_estado.value.permisoAvisos) "Detecta, pero no puede avisarte: faltan las notificaciones."
                    else if (aviso) "Funciona: detectó el archivo de prueba en $s\u00A0s. Debió llegarte una notificación."
                    else "No reaccionó en 45 segundos. Reinicia el teléfono, repite la prueba y, si sigue igual, copia el diagnóstico en Ajustes."
                } catch (e: IOException) {
                    "No pude crear el archivo de prueba en Descargas."
                } finally {
                    f.delete()
                }
            }
            _estado.update { it.copy(probando = false, prueba = resultado) }
            leerHistorial()
        }
    }

    fun guardarClave(clave: String) {
        analizador.nube.clave = clave
        _estado.update {
            it.copy(
                conClave = analizador.nube.clave.isNotEmpty(), problemaNube = null,
                aviso = if (clave.isBlank()) "Consulta en línea apagada" else "Clave guardada. Analiza de nuevo para usarla",
            )
        }
    }

    fun analizar() {
        if (_estado.value.analizando) return
        _estado.update { situacion(it).copy(analizando = true, paso = "Preparando…", avance = 0f) }
        trabajo = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { trabajar(_estado.value.permisoArchivos) }
            } catch (e: CancellationException) {
                _estado.update { it.copy(analizando = false, aviso = "Análisis cancelado") }
                throw e
            } catch (e: Exception) {
                Log.w("Centinela", "Falló el análisis", e)
                _estado.update { it.copy(analizando = false, aviso = if (it.fecha > 0) "El análisis se interrumpió. Sigues viendo el anterior" else "El análisis se interrumpió. Inténtalo de nuevo") }
            }
        }
    }

    fun cancelar() {
        _estado.update { it.copy(paso = "Cancelando…") }
        trabajo?.cancel()
    }

    private suspend fun trabajar(conArchivos: Boolean) {
        val contexto = currentCoroutineContext()
        analizador.nube.reiniciar()
        val paquetes = lector.apps()
        val control = lector.Control()
        var appsSinLeer = 0
        val todas = paquetes.mapIndexedNotNull { i, p ->
            contexto.ensureActive()
            _estado.update { it.copy(paso = "App ${i + 1} de ${paquetes.size}", avance = 0.5f * (i + 1) / paquetes.size) }
            try {
                analizador.app(p, control)
            } catch (e: Exception) {
                Log.w("Centinela", "No se pudo revisar $p", e)
                appsSinLeer++
                null
            } catch (e: OutOfMemoryError) {
                appsSinLeer++
                null
            }
        }
        val (fabrica, tuyas) = todas.partition { it.ficha.deFabrica }
        val hallados = mutableListOf<ArchivoRevisado>()
        var revisados = 0
        var sinLeer = 0
        if (conArchivos) {
            _estado.update { it.copy(paso = "Buscando archivos…", avance = 0.5f) }
            val archivos = lector.archivos().onEach { contexto.ensureActive() }.toList()
            archivos.forEachIndexed { i, f ->
                contexto.ensureActive()
                if (i % 50 == 0) _estado.update {
                    it.copy(paso = "Archivo ${i + 1} de ${archivos.size}", avance = 0.5f + 0.5f * i / archivos.size)
                }
                try {
                    val a = analizador.archivo(f)
                    if (a.informe.nivel != Nivel.BAJO) hallados += a
                    revisados++
                } catch (e: Exception) {
                    sinLeer++
                } catch (e: OutOfMemoryError) {
                    sinLeer++
                } catch (e: StackOverflowError) {
                    sinLeer++
                }
            }
        }
        contexto.ensureActive()
        _estado.update {
            it.copy(
                analizando = false, listo = true, avance = 1f, archivosIncluidos = conArchivos, appsSinLeer = appsSinLeer,
                apps = ordenar(tuyas), fabrica = ordenar(fabrica.filter { a -> a.informe.hallazgos.isNotEmpty() }),
                totalFabrica = fabrica.size, archivos = hallados.sortedByDescending { a -> a.informe.puntaje },
                archivosRevisados = revisados, sinLeer = sinLeer, problemaNube = analizador.nube.problema,
            )
        }
        val e = _estado.value
        resumen.edit().putLong("fecha", System.currentTimeMillis()).putInt("alto", e.peligros).putInt("revisar", e.porRevisar)
            .putBoolean("archivos", conArchivos).apply()
        _estado.update { situacion(it).copy(sueltaApp = null, sueltoArchivo = null) }
        leerHistorial()
    }

    private fun ordenar(l: List<AppRevisada>) = l.sortedWith(
        compareByDescending<AppRevisada> { it.nivel }.thenBy { it.confiable }
            .thenByDescending { it.informe.puntaje }.thenBy { it.ficha.nombre.lowercase() },
    )

    /** Llega de una notificación o del historial: revisa solo eso y lo abre. */
    fun abrir(paquete: String?, ruta: String?) {
        viewModelScope.launch {
            val (a, f) = withContext(Dispatchers.IO) {
                try {
                    paquete?.let { analizador.app(it) } to ruta?.let { File(it) }?.takeIf { it.isFile }?.let { analizador.archivo(it) }
                } catch (e: Exception) {
                    Log.w("Centinela", "No se pudo abrir", e); null to null
                } catch (e: OutOfMemoryError) {
                    null to null
                }
            }
            _estado.update { e ->
                when {
                    a != null -> e.copy(sueltaApp = a, abrirPaquete = paquete)
                    f != null -> e.copy(sueltoArchivo = f, abrirRuta = ruta)
                    else -> e.copy(aviso = "Eso ya no está en el teléfono")
                }
            }
        }
    }

    fun abrirPantalla(cual: String) = _estado.update { it.copy(abrirPantalla = cual) }

    fun abierto() = _estado.update { it.copy(abrirPaquete = null, abrirRuta = null, abrirPantalla = null) }

    fun vaciarHistorial() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { analizador.historial.vaciar() }
            _estado.update { it.copy(historial = emptyList(), nuevas = 0) }
        }
    }

    fun actualizarLista(avisar: Boolean = true) {
        if (_estado.value.actualizandoLista) return
        _estado.update { it.copy(actualizandoLista = true) }
        viewModelScope.launch {
            val fallo = withContext(Dispatchers.IO) {
                try { analizador.actualizarLista(); null } catch (e: IOException) { "No se pudo actualizar la lista. Sigo con la que tenía" }
            }
            _estado.update {
                it.copy(
                    actualizandoLista = false, fechaLista = analizador.lista.fecha,
                    aviso = if (avisar) fallo ?: "Lista de apps espía actualizada" else it.aviso,
                )
            }
        }
    }

    fun exportar(destino: Uri) = respaldo("Respaldo guardado") {
        val salida = ctx.contentResolver.openOutputStream(destino, "wt") ?: throw IOException("sin acceso")
        salida.use { it.write(analizador.exportar().toByteArray()) }
    }

    /** Lee el respaldo y enseña en qué apps se va a confiar; no cambia nada hasta confirmar. */
    fun importar(origen: Uri) {
        viewModelScope.launch {
            val (r, aviso) = withContext(Dispatchers.IO) {
                try {
                    val b = ctx.contentResolver.openInputStream(origen)?.use { e ->
                        val salida = java.io.ByteArrayOutputStream()
                        val t = ByteArray(64 * 1024)
                        while (true) {
                            val n = e.read(t)
                            if (n < 0) break
                            salida.write(t, 0, n)
                            if (salida.size() > 5_000_000) throw IOException("demasiado grande")
                        }
                        salida.toString("UTF-8")
                    } ?: throw IOException("sin acceso")
                    analizador.leerRespaldo(b) to null
                } catch (e: IOException) {
                    null to "No pude leer ese archivo"
                } catch (e: SecurityException) {
                    null to "No pude leer ese archivo"
                } catch (e: JSONException) {
                    null to "Ese archivo no es un respaldo de Centinela"
                }
            }
            val nombres = withContext(Dispatchers.IO) { r?.confianza?.keys.orEmpty().map(analizador::nombreDe).sorted() }
            _estado.update { it.copy(respaldo = r, respaldoApps = nombres, aviso = aviso) }
        }
    }

    fun rechazarRespaldo() = _estado.update { it.copy(respaldo = null, respaldoApps = emptyList()) }

    fun aceptarRespaldo() {
        val r = _estado.value.respaldo ?: return
        rechazarRespaldo()
        viewModelScope.launch {
            val aviso = withContext(Dispatchers.IO) {
                try {
                    val dudosas = analizador.aplicarRespaldo(r)
                    if (dudosas.isEmpty()) "Respaldo recuperado" else "Recuperado, menos la confianza en: ${dudosas.joinToString(", ")}. Hoy salen con riesgo alto"
                } catch (e: IOException) {
                    "No pude guardar el respaldo. Revisa si queda espacio"
                }
            }
            _estado.update { it.copy(aviso = aviso) }
            leerHistorial()
        }
    }

    private fun respaldo(bien: String, hacer: () -> Unit) {
        viewModelScope.launch {
            val aviso = withContext(Dispatchers.IO) {
                try { hacer(); bien } catch (e: IOException) { "No pude guardar ese archivo" } catch (e: SecurityException) { "No pude guardar ese archivo" }
            }
            _estado.update { it.copy(aviso = aviso) }
        }
    }

    /** Texto compartido desde otra app. */
    fun recibirTexto(texto: String) {
        revisarEnlaces(texto)
        abrirPantalla("enlaces")
    }

    fun revisarEnlaces(texto: String) {
        _estado.update { it.copy(textoEnlace = texto, enlaces = emptyList(), enlacesRevisados = false, notas = emptyMap(), mensaje = null, mensajeGuardado = false) }
        viewModelScope.launch {
            val r = withContext(Dispatchers.Default) { ReglasEnlace.revisar(texto) to ReglasMensaje.revisar(texto) }
            _estado.update { if (it.textoEnlace == texto) it.copy(enlaces = r.first, mensaje = r.second, enlacesRevisados = true) else it }
        }
    }

    private fun consultar(e: EnlaceRevisado, hacer: () -> Unit) {
        _estado.update { it.copy(notas = it.notas + (e.url to "Consultando…")) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                hacer()
            } catch (x: IOException) {
                _estado.update { it.copy(notas = it.notas + (e.url to "No se pudo consultar: ${x.message ?: "sin conexión"}.")) }
            }
        }
    }

    fun verDestino(e: EnlaceRevisado) = consultar(e) {
        val destino = Acortados.destino(e.url)
        _estado.update { s ->
            // Se revisa con el mensaje original, que también da pistas.
            val nuevo = ReglasEnlace.analizar(destino, s.textoEnlace)
            s.copy(
                notas = s.notas + (e.url to "Lleva a ${nuevo.sitio}. Abajo está el resultado."),
                enlaces = s.enlaces.map { if (it.url == e.url) it.copy(acortado = false) else it }.filterNot { it.url == nuevo.url } + nuevo,
            )
        }
    }

    fun buscarEnlace(e: EnlaceRevisado) = consultar(e) {
        val malo = analizador.nube.enlacePeligroso(e.url)
        _estado.update { s ->
            s.copy(
                notas = s.notas + (e.url to if (malo) "URLhaus lo tiene como peligroso." else "No está en URLhaus. Un enlace nuevo puede tardar en aparecer."),
                enlaces = if (malo) s.enlaces.map { if (it.url == e.url) ReglasEnlace.confirmado(it) else it } else s.enlaces,
            )
        }
    }

    private fun cambiar(paquete: String, f: (AppRevisada) -> AppRevisada) = _estado.update { e ->
        e.copy(
            apps = ordenar(e.apps.map { if (it.ficha.paquete == paquete) f(it) else it }),
            sueltaApp = e.sueltaApp?.let { if (it.ficha.paquete == paquete) f(it) else it },
        )
    }

    fun confiar(a: AppRevisada, si: Boolean) {
        if (a.ficha.firma.isEmpty()) return
        analizador.confiar(a.ficha, si)
        cambiar(a.ficha.paquete) { it.copy(confiable = si) }
    }

    fun aceptarCambios(a: AppRevisada) {
        analizador.guardar(a.ficha)
        cambiar(a.ficha.paquete) { it.copy(cambios = emptyList()) }
    }

    fun borrar(archivo: File) {
        viewModelScope.launch {
            val fuera = withContext(Dispatchers.IO) { archivo.delete() || !archivo.exists() }
            _estado.update { e ->
                if (fuera) e.copy(
                    archivos = e.archivos.filterNot { it.archivo == archivo },
                    sueltoArchivo = e.sueltoArchivo?.takeIf { it.archivo != archivo }, aviso = "Archivo borrado",
                ) else e.copy(aviso = "Android no dejó borrar ese archivo")
            }
        }
    }

    fun avisoVisto() = _estado.update { it.copy(aviso = null) }
}
