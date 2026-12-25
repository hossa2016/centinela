package com.hossa.centinela

import android.content.Context
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONException
import org.json.JSONObject

/**
 * Consulta opcional a MalwareBazaar con la clave personal del dueño del teléfono.
 * Solo sale la huella SHA-256, nunca el archivo ni su nombre. Sin clave no hay ninguna conexión.
 */
class Nube(ctx: Context) {
    private val ajustes = ctx.getSharedPreferences("nube", Context.MODE_PRIVATE)
    private val vistas = ctx.getSharedPreferences("consultas", Context.MODE_PRIVATE)

    var clave: String
        get() = ajustes.getString("clave", "").orEmpty()
        set(v) { ajustes.edit().putString("clave", v.trim()).apply(); problema = null }

    /** Último motivo por el que no se pudo consultar, para mostrarlo en vez de callarlo. */
    @Volatile var problema: String? = null
        private set
    @Volatile private var pausaHasta = 0L

    fun reiniciar() { problema = null; pausaHasta = 0 }

    /** Devuelve la familia ("" si no tiene nombre) cuando está en la base, o null si no está o no se pudo consultar. */
    @Synchronized
    fun consultar(sha256: String): String? {
        val k = clave
        if (k.isEmpty()) return null
        vistas.getString(sha256, null)?.split('|', limit = 3)?.takeIf { it.size == 3 }?.let { (si, cuando, nombre) ->
            if (si == "1") return nombre
            // «No está» caduca: una muestra nueva puede tardar días en aparecer.
            if (System.currentTimeMillis() - (cuando.toLongOrNull() ?: 0) < 3 * 86_400_000L) return null
        }
        if (System.currentTimeMillis() < pausaHasta) return null
        return try {
            val r = pedir(sha256, k)
            val nombre = when (r.optString("query_status")) {
                "ok" -> r.optJSONArray("data")?.optJSONObject(0)?.let { if (it.isNull("signature")) "" else it.optString("signature") }.orEmpty()
                "hash_not_found" -> null
                else -> throw IOException("MalwareBazaar respondió «${r.optString("query_status")}»")
            }
            vistas.edit().putString(sha256, "${if (nombre != null) 1 else 0}|${System.currentTimeMillis()}|${nombre.orEmpty()}").apply()
            nombre
        } catch (e: IOException) {
            fallo(e.message)
        } catch (e: JSONException) {
            fallo("MalwareBazaar dio una respuesta que no entiendo")
        }
    }

    private fun fallo(motivo: String?): String? {
        problema = motivo ?: "Sin conexión con MalwareBazaar"
        pausaHasta = System.currentTimeMillis() + 60_000
        return null
    }

    private fun pedir(sha256: String, clave: String): JSONObject {
        val c = URL("https://mb-api.abuse.ch/api/v1/").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.doOutput = true
            c.setRequestProperty("Auth-Key", clave)
            c.outputStream.use { it.write("query=get_info&hash=$sha256".toByteArray()) }
            when (val codigo = c.responseCode) {
                200 -> Unit
                401, 403 -> throw IOException("MalwareBazaar rechazó la clave. Revísala")
                429 -> throw IOException("Llegaste al límite de consultas de MalwareBazaar")
                else -> throw IOException("MalwareBazaar no está disponible (error $codigo)")
            }
            return JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } catch (e: java.net.UnknownHostException) {
            throw IOException("No hay conexión a internet")
        } catch (e: java.net.SocketTimeoutException) {
            throw IOException("MalwareBazaar tardó demasiado en responder")
        } finally {
            c.disconnect()
        }
    }
}
