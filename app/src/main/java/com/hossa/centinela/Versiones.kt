package com.hossa.centinela

import android.content.Context
import com.hossa.centinela.nucleo.Novedad
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Mira si hay una Centinela más nueva. Solo avisa: descargarla e instalarla lo haces tú. No envía nada del teléfono. */
class Versiones(private val ctx: Context) {
    private val ajustes = ctx.getSharedPreferences("version", Context.MODE_PRIVATE)
    private val mia: Long = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode

    /** La última publicada, si es más nueva que esta. */
    val nueva: Novedad? get() = ajustes.getString("publicada", null)?.let(Novedad::leer)?.takeIf { it.codigo > mia }

    fun toca() = System.currentTimeMillis() - ajustes.getLong("intento", 0) !in 0..DIA

    /** Lanza IOException si no se pudo consultar. */
    @Synchronized
    fun consultar() {
        ajustes.edit().putLong("intento", System.currentTimeMillis()).apply()
        val c = URL("$SITIO/download/ultima/version.txt").openConnection() as HttpURLConnection
        try {
            c.setRequestProperty("User-Agent", AGENTE)
            c.connectTimeout = 15_000
            c.readTimeout = 15_000
            if (c.responseCode != 200) throw IOException("Error ${c.responseCode} al buscar la versión")
            val b = ByteArray(4000)
            var n = 0
            c.inputStream.use { e -> while (n < b.size) { val r = e.read(b, n, b.size - n); if (r < 0) break; n += r } }
            val texto = String(b, 0, n)
            if (Novedad.leer(texto) == null) throw IOException("No entendí la respuesta")
            ajustes.edit().putString("publicada", texto).apply()
        } finally {
            c.disconnect()
        }
    }

    /** true una sola vez por versión. */
    fun porAvisar(n: Novedad): Boolean = (ajustes.getInt("avisada", 0) < n.codigo).also { if (it) ajustes.edit().putInt("avisada", n.codigo).apply() }

    companion object {
        private const val DIA = 86_400_000L
        private const val SITIO = "https://github.com/hossa2016/centinela/releases"
        const val PAGINA = "$SITIO/tag/ultima"
    }
}
