package com.hossa.centinela

import android.content.Context
import android.util.Log
import com.hossa.centinela.nucleo.ListaEchap
import com.hossa.centinela.nucleo.ReglasEnlace
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Baja la lista de apps espía directamente de Echap. Solo descarga: no envía nada del teléfono. */
class ListaEspias(private val ctx: Context) {
    private val ajustes = ctx.getSharedPreferences("lista", Context.MODE_PRIVATE)
    private val archivo = File(ctx.filesDir, "espias.tsv")

    /** Fecha de la última descarga buena, o 0 si se usa la que vino con la app. */
    val fecha get() = if (archivo.exists()) ajustes.getLong("fecha", 0) else 0

    fun <T> leer(usar: (Sequence<String>) -> T): T =
        (if (archivo.exists()) archivo.inputStream() else ctx.assets.open("espias.tsv")).bufferedReader().useLines(usar)

    fun toca(): Boolean {
        val ahora = System.currentTimeMillis()
        return ahora - fecha > 7 * DIA && ahora - ajustes.getLong("intento", 0) > DIA / 4
    }

    /** Lanza IOException si no se pudo; en ese caso la lista anterior sigue intacta. */
    @Synchronized
    fun actualizar() {
        ajustes.edit().putLong("intento", System.currentTimeMillis()).apply()
        val filas = ListaEchap.convertir(bajar("ioc.yaml"), bajar("samples.csv"))
        if (!ListaEchap.pareceCompleta(filas)) throw IOException("La lista llegó incompleta")
        val nueva = File(ctx.filesDir, "espias.nueva")
        nueva.writeText(filas.joinToString("\n", postfix = "\n"))
        if (!nueva.renameTo(archivo)) throw IOException("No se pudo guardar la lista")
        ajustes.edit().putLong("fecha", System.currentTimeMillis()).apply()
    }

    private fun bajar(nombre: String): String {
        val c = URL("https://raw.githubusercontent.com/AssoEchap/stalkerware-indicators/master/$nombre")
            .openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            if (c.responseCode != 200) throw IOException("Error ${c.responseCode} al bajar la lista")
            val b = java.io.ByteArrayOutputStream()
            c.inputStream.use { e ->
                val t = ByteArray(64 * 1024)
                while (true) {
                    val n = e.read(t)
                    if (n < 0) break
                    b.write(t, 0, n)
                    if (b.size() > 10_000_000) throw IOException("La lista es demasiado grande")
                }
            }
            return b.toString("UTF-8")
        } finally {
            c.disconnect()
        }
    }

    private companion object { const val DIA = 86_400_000L }
}

/** Averigua a dónde lleva un enlace acortado preguntándole solo al acortador, sin abrir la página final. */
object Acortados {
    fun destino(enlace: String): String {
        var actual = enlace
        repeat(5) {
            if (!ReglasEnlace.esAcortador(actual)) return actual
            val c = URL(actual.replaceFirst(Regex("(?i)^http://"), "https://")).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 10_000
                c.readTimeout = 10_000
                val codigo = c.responseCode
                val sigue = c.getHeaderField("Location")
                if (codigo !in 300..399 || sigue.isNullOrBlank())
                    throw IOException("El acortador no dijo a dónde lleva. Puede estar vencido o mostrar un aviso antes")
                actual = URL(URL(actual), sigue).toString()
            } catch (e: java.net.UnknownHostException) {
                throw IOException("No hay conexión a internet")
            } finally {
                c.disconnect()
            }
        }
        return actual
    }
}

data class Alerta(val cuando: Long, val titulo: String, val texto: String, val tipo: String, val valor: String)

/** Las últimas alertas, para que no se pierdan al borrar la notificación. */
class Historial(ctx: Context) {
    private val archivo = File(ctx.filesDir, "historial.jsonl")

    @Synchronized
    fun agregar(a: Alerta) {
        val l = org.json.JSONObject().put("c", a.cuando).put("t", a.titulo).put("x", a.texto).put("k", a.tipo).put("v", a.valor).toString()
        val previas = if (archivo.exists()) archivo.readLines() else emptyList()
        archivo.writeText((previas.takeLast(199) + l).joinToString("\n", postfix = "\n"))
    }

    /** De la más nueva a la más vieja. */
    @Synchronized
    fun leer(): List<Alerta> = if (!archivo.exists()) emptyList() else archivo.readLines().mapNotNull {
        try {
            val j = org.json.JSONObject(it)
            Alerta(j.getLong("c"), j.getString("t"), j.getString("x"), j.getString("k"), j.getString("v"))
        } catch (e: org.json.JSONException) {
            Log.w("Centinela", "Línea del historial dañada", e); null
        }
    }.reversed()

    @Synchronized
    fun vaciar() { archivo.delete() }
}
