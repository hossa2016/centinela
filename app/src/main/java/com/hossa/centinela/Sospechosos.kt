package com.hossa.centinela

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.hossa.centinela.nucleo.Accion
import com.hossa.centinela.nucleo.Decision
import com.hossa.centinela.nucleo.Filtros
import com.hossa.centinela.nucleo.ReglasLlamada
import com.hossa.centinela.nucleo.Sospechoso
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Llamadas de números que no conoces y mensajes que guardaste. Solo en este teléfono. */
class Sospechosos(ctx: Context) {
    private val archivo = AtomicFile(File(ctx.filesDir, "sospechosos.json"))
    private val ajustes = ctx.getSharedPreferences("llamadas", Context.MODE_PRIVATE)
    private val _lista = MutableStateFlow(ReglasLlamada.limpiar(cargar(), System.currentTimeMillis()))
    val lista = _lista.asStateFlow()

    var filtros: Filtros
        get() = Filtros(
            ajustes.getBoolean("activo", false), ajustes.getBoolean("exterior", false), ajustes.getBoolean("ocultas", false),
            ajustes.getBoolean("desconocidas", false), ajustes.getStringSet("prefijos", null).orEmpty().mapNotNull(com.hossa.centinela.nucleo.Telefonos::prefijo).toSet(),
        )
        set(f) = ajustes.edit().putBoolean("activo", f.activo).putBoolean("exterior", f.exterior).putBoolean("ocultas", f.ocultas)
            .putBoolean("desconocidas", f.desconocidas).putStringSet("prefijos", f.prefijos).apply()

    @Synchronized
    fun anotar(id: String, accion: Accion, motivo: String, ahora: Long) = poner(ReglasLlamada.anotar(_lista.value, id, accion, motivo, ahora))

    /** Agrega o reemplaza. */
    @Synchronized
    fun guardar(s: Sospechoso) = poner(ReglasLlamada.limpiar(_lista.value.filterNot { it.id == s.id } + s, System.currentTimeMillis()))

    @Synchronized
    fun cambiar(id: String, f: (Sospechoso) -> Sospechoso) = poner(_lista.value.map { if (it.id == id) f(it) else it })

    @Synchronized
    fun borrar(id: String) = poner(_lista.value.filterNot { it.id == id })

    /** Deja bloqueados, de confianza y lo que marcaste para conservar. */
    @Synchronized
    fun vaciar() = poner(_lista.value.filter { it.decision != Decision.VISTO || it.conservar })

    fun exportar(): JSONObject = JSONObject().put("lista", json(_lista.value)).put("prefijos", JSONArray(filtros.prefijos.toList()))

    /** Lanza JSONException si algo no tiene el formato esperado. */
    fun comprobar(j: JSONObject) { desde(j.getJSONArray("lista")); prefijos(j) }

    /** Lo que ya decidiste en este teléfono manda sobre el respaldo. */
    @Synchronized
    fun importar(j: JSONObject) {
        val hay = _lista.value.map { it.id }.toSet()
        poner(ReglasLlamada.limpiar(_lista.value + desde(j.getJSONArray("lista")).filterNot { it.id in hay }.distinctBy { it.id }, System.currentTimeMillis()))
        filtros = filtros.let { it.copy(prefijos = it.prefijos + prefijos(j)) }
    }

    private fun prefijos(j: JSONObject) = j.getJSONArray("prefijos").let { a -> (0 until a.length()).mapNotNull { com.hossa.centinela.nucleo.Telefonos.prefijo(a.getString(it)) } }

    private fun poner(l: List<Sospechoso>) {
        _lista.value = l
        val s = archivo.startWrite()
        try {
            s.write(json(l).toString().toByteArray())
            archivo.finishWrite(s)
        } catch (e: IOException) {
            archivo.failWrite(s)
            throw e
        }
    }

    private fun cargar(): List<Sospechoso> = try {
        if (!archivo.baseFile.exists()) emptyList() else desde(JSONArray(String(archivo.readFully())))
    } catch (e: IOException) {
        Log.w("Centinela", "No se pudo leer la lista de sospechosos", e); emptyList()
    } catch (e: JSONException) {
        Log.w("Centinela", "Lista de sospechosos dañada", e); emptyList()
    }

    private fun json(l: List<Sospechoso>) = JSONArray(l.map {
        JSONObject().put("i", it.id).put("l", it.llamada).put("q", it.quien).put("x", it.texto).put("m", JSONArray(it.motivos))
            .put("p", it.primera).put("u", it.ultima).put("v", it.veces).put("f", it.frenadas).put("d", it.decision.name).put("c", it.conservar)
    })

    private fun desde(a: JSONArray) = (0 until a.length()).map { n ->
        val o = a.getJSONObject(n)
        val m = o.getJSONArray("m")
        Sospechoso(
            o.getString("i"), o.getBoolean("l"), o.getString("q"), o.getString("x"), (0 until m.length()).map { m.getString(it) },
            o.getLong("p"), o.getLong("u"), o.getInt("v"), o.getInt("f"),
            Decision.entries.firstOrNull { it.name == o.getString("d") } ?: throw JSONException("Estado desconocido"), o.getBoolean("c"),
        )
    }
}
