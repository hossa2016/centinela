package com.hossa.centinela

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class Alerta(val cuando: Long, val titulo: String, val texto: String, val tipo: String, val valor: String)

/** Las últimas alertas, para que no se pierdan al borrar la notificación. */
class Historial(ctx: Context) {
    private val archivo = AtomicFile(File(ctx.filesDir, "historial.json"))

    @Synchronized
    fun agregar(a: Alerta) {
        val todas = cargar().toMutableList().apply { add(a) }
        // Si sobra, se van primero las de archivos: una avalancha no debe borrar las de apps.
        while (todas.size > TOPE) todas.removeAt(todas.indexOfFirst { it.tipo == "ruta" }.coerceAtLeast(0))
        guardar(todas)
    }

    /** De la más nueva a la más vieja. */
    @Synchronized
    fun leer(): List<Alerta> = cargar().reversed()

    @Synchronized
    fun vaciar() = archivo.delete()

    @Synchronized
    fun exportar(): JSONArray = json(cargar())

    /** Lanza JSONException si alguna alerta no tiene el formato esperado. */
    fun comprobar(j: JSONArray) { desde(j) }

    @Synchronized
    fun importar(j: JSONArray) =
        guardar((desde(j) + cargar()).distinct().sortedBy { it.cuando }.takeLast(TOPE))

    private fun cargar(): List<Alerta> = try {
        if (!archivo.baseFile.exists()) emptyList() else desde(JSONArray(String(archivo.readFully())))
    } catch (e: IOException) {
        Log.w("Centinela", "No se pudo leer el historial", e); emptyList()
    } catch (e: JSONException) {
        Log.w("Centinela", "Historial dañado", e); emptyList()
    }

    private fun desde(j: JSONArray) = (0 until j.length()).map {
        val o = j.getJSONObject(it)
        Alerta(o.getLong("c"), o.getString("t"), o.getString("x"), o.getString("k"), o.getString("v"))
    }

    private fun json(l: List<Alerta>) = JSONArray(l.map {
        JSONObject().put("c", it.cuando).put("t", it.titulo).put("x", it.texto).put("k", it.tipo).put("v", it.valor)
    })

    private fun guardar(l: List<Alerta>) {
        val s = archivo.startWrite()
        try {
            s.write(json(l).toString().toByteArray())
            archivo.finishWrite(s)
        } catch (e: IOException) {
            archivo.failWrite(s)
            throw e
        }
    }

    private companion object { const val TOPE = 200 }
}
