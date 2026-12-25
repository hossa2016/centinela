package com.hossa.centinela

import android.app.Application
import android.content.Context
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hossa.centinela.nucleo.FichaApp
import com.hossa.centinela.nucleo.Informe
import com.hossa.centinela.nucleo.Nivel
import com.hossa.centinela.nucleo.ReglasApp
import com.hossa.centinela.nucleo.ReglasArchivo
import com.hossa.centinela.nucleo.Tipo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppRevisada(val ficha: FichaApp, val informe: Informe, val confiable: Boolean) {
    val nivel get() = if (confiable) Nivel.BAJO else informe.nivel
}

data class ArchivoRevisado(val archivo: File, val tipo: Tipo, val app: FichaApp?, val informe: Informe)

data class Estado(
    val analizando: Boolean = false,
    val paso: String = "",
    val avance: Float = 0f,
    val listo: Boolean = false,
    val permisoArchivos: Boolean = false,
    val archivosIncluidos: Boolean = false,
    val apps: List<AppRevisada> = emptyList(),
    /** Solo los archivos que piden atención. */
    val archivos: List<ArchivoRevisado> = emptyList(),
    val archivosRevisados: Int = 0,
    val sinLeer: Int = 0,
    val deFabrica: Int = 0,
    val aviso: String? = null,
) {
    val peligros get() = apps.count { it.nivel == Nivel.PELIGRO } + archivos.count { it.informe.nivel == Nivel.PELIGRO }
    val porRevisar get() = apps.count { it.nivel == Nivel.REVISAR } + archivos.count { it.informe.nivel == Nivel.REVISAR }
}

class Modelo(app: Application) : AndroidViewModel(app) {
    private val lector = Lector(app)
    private val confianza = app.getSharedPreferences("confianza", Context.MODE_PRIVATE)
    private val _estado = MutableStateFlow(Estado())
    val estado = _estado.asStateFlow()

    /** Al volver a la app: quita lo desinstalado y mira si ya hay permiso. */
    fun alVolver() {
        _estado.update { it.copy(permisoArchivos = Environment.isExternalStorageManager()) }
        if (_estado.value.analizando) return
        viewModelScope.launch {
            val paquetes = _estado.value.apps.map { it.ficha.paquete }
            val faltan = withContext(Dispatchers.IO) { paquetes.filterNot(lector::instalada).toSet() }
            if (faltan.isNotEmpty()) _estado.update { e -> e.copy(apps = e.apps.filterNot { it.ficha.paquete in faltan }) }
        }
    }

    fun analizar() {
        if (_estado.value.analizando) return
        val conArchivos = Environment.isExternalStorageManager()
        _estado.value = Estado(analizando = true, paso = "Preparando…", permisoArchivos = conArchivos)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { trabajar(conArchivos) }
            } catch (e: Exception) {
                _estado.value = Estado(
                    permisoArchivos = conArchivos,
                    aviso = "El análisis se interrumpió y no hay resultado. Inténtalo de nuevo.",
                )
            }
        }
    }

    private fun trabajar(conArchivos: Boolean) {
        val lista = lector.apps()
        val control = lector.Control()
        val apps = lista.analizar.mapIndexedNotNull { i, paquete ->
            val ficha = control.ficha(paquete)
            _estado.update { it.copy(paso = ficha?.nombre ?: paquete, avance = 0.5f * (i + 1) / lista.analizar.size) }
            ficha?.let { AppRevisada(it, ReglasApp.evaluar(it), esConfiable(it)) }
        }
        val hallados = mutableListOf<ArchivoRevisado>()
        var revisados = 0
        var sinLeer = 0
        if (conArchivos) {
            _estado.update { it.copy(paso = "Buscando archivos…", avance = 0.5f) }
            val archivos = lector.archivos()
            archivos.forEachIndexed { i, f ->
                if (i % 25 == 0) _estado.update { it.copy(paso = f.name, avance = 0.5f + 0.5f * i / archivos.size) }
                try {
                    val a = ReglasArchivo.analizar(f)
                    val ficha = if (a.tipo == Tipo.APK) lector.fichaDeApk(f) else null
                    val informe = Informe.de(a.hallazgos + (ficha?.let { ReglasApp.evaluar(it).hallazgos } ?: emptyList()))
                    if (informe.nivel != Nivel.BAJO) hallados += ArchivoRevisado(f, a.tipo, ficha, informe)
                    revisados++
                } catch (e: Exception) {
                    sinLeer++
                }
            }
        }
        _estado.update {
            it.copy(
                analizando = false, listo = true, avance = 1f, archivosIncluidos = conArchivos,
                apps = ordenar(apps), archivos = hallados.sortedByDescending { a -> a.informe.puntaje },
                archivosRevisados = revisados, sinLeer = sinLeer, deFabrica = lista.deFabrica,
            )
        }
    }

    private fun ordenar(l: List<AppRevisada>) =
        l.sortedWith(compareBy({ it.confiable }, { -it.informe.puntaje }, { it.ficha.nombre.lowercase() }))

    // La confianza va atada a la firma: si alguien cambia la app por otra, se pierde.
    private fun esConfiable(f: FichaApp) = f.firma.isNotEmpty() && confianza.getString(f.paquete, null) == f.firma

    fun confiar(paquete: String, si: Boolean) {
        val f = _estado.value.apps.find { it.ficha.paquete == paquete }?.ficha ?: return
        confianza.edit().apply { if (si) putString(paquete, f.firma) else remove(paquete) }.apply()
        _estado.update { e ->
            e.copy(apps = ordenar(e.apps.map {
                if (it.ficha.paquete == paquete) it.copy(confiable = si && f.firma.isNotEmpty()) else it
            }))
        }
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
