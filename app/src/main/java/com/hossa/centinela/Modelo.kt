package com.hossa.centinela

import android.app.Application
import android.content.Context
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hossa.centinela.nucleo.EnlaceRevisado
import com.hossa.centinela.nucleo.Nivel
import com.hossa.centinela.nucleo.ReglasEnlace
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Estado(
    val analizando: Boolean = false,
    val paso: String = "",
    val avance: Float = 0f,
    val listo: Boolean = false,
    val permisoArchivos: Boolean = false,
    val vigilancia: Boolean = false,
    val conClave: Boolean = false,
    val problemaNube: String? = null,
    val archivosIncluidos: Boolean = false,
    val apps: List<AppRevisada> = emptyList(),
    /** Solo las de fábrica que tienen algo que mostrar. */
    val fabrica: List<AppRevisada> = emptyList(),
    val totalFabrica: Int = 0,
    /** Solo los archivos que piden atención. */
    val archivos: List<ArchivoRevisado> = emptyList(),
    val archivosRevisados: Int = 0,
    val sinLeer: Int = 0,
    val aviso: String? = null,
    /** Lo que hay que abrir al llegar desde una notificación. */
    val abrirPaquete: String? = null,
    val abrirRuta: String? = null,
    val historial: List<Alerta> = emptyList(),
    val fechaLista: Long = 0,
    val actualizandoLista: Boolean = false,
    val textoEnlace: String = "",
    val enlaces: List<EnlaceRevisado> = emptyList(),
    val enlacesRevisados: Boolean = false,
    /** Resultado de las consultas de cada enlace. */
    val notas: Map<String, String> = emptyMap(),
    val abrirEnlaces: Boolean = false,
) {
    private val niveles get() = (apps + fabrica).map { it.nivel } + archivos.map { it.informe.nivel }
    val peligros get() = niveles.count { it == Nivel.PELIGRO }
    val porRevisar get() = niveles.count { it == Nivel.REVISAR }
    val total get() = niveles.size
    fun app(paquete: String?) = (apps + fabrica).find { it.ficha.paquete == paquete }
}

class Modelo(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication()
    private val analizador = Analizador.de(app)
    private val lector = analizador.lector
    private val _estado = MutableStateFlow(base())
    val estado = _estado.asStateFlow()

    private fun base() = Estado(
        permisoArchivos = Environment.isExternalStorageManager(),
        vigilancia = Vigilante.activada(ctx), conClave = analizador.nube.clave.isNotEmpty(),
        historial = analizador.historial.leer(), fechaLista = analizador.lista.fecha,
    )

    /** Al volver a la app: quita lo desinstalado, mira permisos y reanuda la vigilancia si el sistema la cerró. */
    fun alVolver() {
        val permiso = Environment.isExternalStorageManager()
        val nuevo = permiso && !_estado.value.permisoArchivos
        _estado.update {
            it.copy(permisoArchivos = permiso, historial = analizador.historial.leer(), fechaLista = analizador.lista.fecha)
        }
        if (analizador.lista.toca()) actualizarLista(false)
        if (Vigilante.activada(ctx) && (!Vigilante.activo || nuevo)) Vigilante.arrancar(ctx)
        if (_estado.value.analizando) return
        viewModelScope.launch {
            val paquetes = _estado.value.apps.map { it.ficha.paquete }
            val faltan = withContext(Dispatchers.IO) { paquetes.filterNot(lector::instalada).toSet() }
            if (faltan.isNotEmpty()) _estado.update { e -> e.copy(apps = e.apps.filterNot { it.ficha.paquete in faltan }) }
        }
    }

    fun vigilar(si: Boolean) {
        Vigilante.activar(ctx, si)
        _estado.update { it.copy(vigilancia = si) }
    }

    fun guardarClave(clave: String) {
        analizador.nube.clave = clave
        _estado.update {
            it.copy(
                conClave = clave.isNotBlank(), problemaNube = null,
                aviso = if (clave.isBlank()) "Consulta en línea apagada" else "Clave guardada. Analiza de nuevo para usarla",
            )
        }
    }

    fun analizar() {
        if (_estado.value.analizando) return
        _estado.value = base().copy(analizando = true, paso = "Preparando…")
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { trabajar(_estado.value.permisoArchivos) }
            } catch (e: Exception) {
                _estado.value = base().copy(aviso = "El análisis se interrumpió y no hay resultado. Inténtalo de nuevo.")
            }
        }
    }

    private fun trabajar(conArchivos: Boolean) {
        analizador.nube.reiniciar()
        val paquetes = lector.apps()
        val control = lector.Control()
        val todas = paquetes.mapIndexedNotNull { i, p ->
            _estado.update { it.copy(paso = "App ${i + 1} de ${paquetes.size}", avance = 0.5f * (i + 1) / paquetes.size) }
            analizador.app(p, control)
        }
        val (fabrica, tuyas) = todas.partition { it.ficha.deFabrica }
        val hallados = mutableListOf<ArchivoRevisado>()
        var revisados = 0
        var sinLeer = 0
        if (conArchivos) {
            _estado.update { it.copy(paso = "Buscando archivos…", avance = 0.5f) }
            val archivos = lector.archivos().toList()
            archivos.forEachIndexed { i, f ->
                if (i % 50 == 0) _estado.update {
                    it.copy(paso = "Archivo ${i + 1} de ${archivos.size}", avance = 0.5f + 0.5f * i / archivos.size)
                }
                try {
                    val a = analizador.archivo(f)
                    if (a.informe.nivel != Nivel.BAJO) hallados += a
                    revisados++
                } catch (e: Exception) {
                    sinLeer++
                }
            }
        }
        _estado.update {
            it.copy(
                analizando = false, listo = true, avance = 1f, archivosIncluidos = conArchivos,
                apps = ordenar(tuyas), fabrica = ordenar(fabrica.filter { a -> a.informe.hallazgos.isNotEmpty() }),
                totalFabrica = fabrica.size, archivos = hallados.sortedByDescending { a -> a.informe.puntaje },
                archivosRevisados = revisados, sinLeer = sinLeer, problemaNube = analizador.nube.problema,
            )
        }
    }

    private fun ordenar(l: List<AppRevisada>) = l.sortedWith(
        compareByDescending<AppRevisada> { it.nivel }.thenBy { it.confiable }
            .thenByDescending { it.informe.puntaje }.thenBy { it.ficha.nombre.lowercase() },
    )

    /** Llega de una notificación: revisa solo eso y lo abre. */
    fun abrir(paquete: String?, ruta: String?) {
        viewModelScope.launch {
            val a = withContext(Dispatchers.IO) { paquete?.let { analizador.app(it) } }
            val f = withContext(Dispatchers.IO) {
                try { ruta?.let { analizador.archivo(File(it)) } } catch (e: Exception) { null }
            }
            _estado.update { e ->
                when {
                    a != null && a.ficha.deFabrica -> e.copy(
                        fabrica = e.fabrica.filterNot { it.ficha.paquete == paquete } + a, abrirPaquete = paquete,
                    )
                    a != null -> e.copy(
                        apps = ordenar(e.apps.filterNot { it.ficha.paquete == paquete } + a), abrirPaquete = paquete,
                    )
                    f != null -> e.copy(archivos = e.archivos.filterNot { it.archivo == f.archivo } + f, abrirRuta = ruta)
                    else -> e.copy(aviso = "Eso ya no está en el teléfono")
                }
            }
        }
    }

    fun abierto() = _estado.update { it.copy(abrirPaquete = null, abrirRuta = null, abrirEnlaces = false) }

    fun vaciarHistorial() {
        analizador.historial.vaciar()
        _estado.update { it.copy(historial = emptyList()) }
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

    /** Texto compartido desde otra app. */
    fun recibirTexto(texto: String) {
        revisarEnlaces(texto)
        _estado.update { it.copy(abrirEnlaces = true) }
    }

    fun revisarEnlaces(texto: String) = _estado.update {
        it.copy(textoEnlace = texto, enlaces = ReglasEnlace.revisar(texto), enlacesRevisados = true, notas = emptyMap())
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
        e.copy(apps = ordenar(e.apps.map { if (it.ficha.paquete == paquete) f(it) else it }))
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
                if (fuera) e.copy(archivos = e.archivos.filterNot { it.archivo == archivo }, aviso = "Archivo borrado")
                else e.copy(aviso = "Android no dejó borrar ese archivo")
            }
        }
    }

    fun avisoVisto() = _estado.update { it.copy(aviso = null) }
}
