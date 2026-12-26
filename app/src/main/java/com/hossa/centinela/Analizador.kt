package com.hossa.centinela

import android.content.Context
import com.hossa.centinela.nucleo.Cambios
import com.hossa.centinela.nucleo.Conocidas
import com.hossa.centinela.nucleo.FichaApp
import com.hossa.centinela.nucleo.Foto
import com.hossa.centinela.nucleo.Informe
import com.hossa.centinela.nucleo.Nivel
import com.hossa.centinela.nucleo.ReglasApp
import com.hossa.centinela.nucleo.ReglasArchivo
import com.hossa.centinela.nucleo.Tipo
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class AppRevisada(
    val ficha: FichaApp, val informe: Informe, val confiable: Boolean, val cambios: List<String> = emptyList(),
    /** No se pudo preguntar a la base en línea: «sin señales» no incluye esa consulta. */
    val sinConsultar: Boolean = false,
) {
    /** Confiar en una app no tapa una coincidencia con una lista de amenazas. */
    val deConfianza get() = confiable && !informe.confirmado
    val nivel get() = if (deConfianza) Nivel.BAJO else informe.nivel
}

data class ArchivoRevisado(
    val archivo: File, val tipo: Tipo, val app: FichaApp?, val informe: Informe, val sinConsultar: Boolean = false,
)

/** Junta lectura, reglas, listas y memoria. Lo usan la pantalla y la vigilancia. */
class Analizador private constructor(ctx: Context) {
    val lector = Lector(ctx)
    val nube = Nube(ctx)
    val historial = Historial(ctx)
    val lista = ListaEspias(ctx)
    private val confianza = ctx.getSharedPreferences("confianza", Context.MODE_PRIVATE)
    private val memoria = ctx.getSharedPreferences("memoria", Context.MODE_PRIVATE)
    @Volatile private var cargada: Conocidas? = null
    private val conocidas: Conocidas
        get() = cargada ?: synchronized(this) { cargada ?: lista.leer { Conocidas(it) }.also { cargada = it } }

    /** Baja la lista nueva y la usa desde ya. */
    fun actualizarLista() {
        lista.actualizar()
        cargada = lista.leer { Conocidas(it) }
    }

    fun app(paquete: String, control: Lector.Control = lector.Control()): AppRevisada? {
        var f = control.ficha(paquete) ?: return null
        var pendiente = false
        if (!f.deFabrica && !f.deTienda) {
            // Las de tienda no se calculan: son muchas y la tienda ya las comparó con su propia base.
            val huella = try { lector.apkDe(paquete)?.let(lector::huella) } catch (e: IOException) { null }
            if (huella != null) {
                val r = nube.consultar(huella)
                f = f.copy(huella = huella, malware = r.malware)
                pendiente = r.pendiente
            }
        }
        f = f.copy(espia = conocidas.app(f))
        var cambios = emptyList<String>()
        if (!f.deFabrica) {
            val antes = recordar(paquete)
            if (antes == null) guardar(f) else cambios = Cambios.comparar(antes, f)
        }
        return AppRevisada(f, ReglasApp.evaluar(f), esConfiable(f), cambios, pendiente)
    }

    /** Repaso rápido contra la lista de apps espía, sin calcular huellas. */
    fun esEspia(paquete: String, control: Lector.Control): Boolean =
        control.ficha(paquete)?.let(conocidas::app) != null

    fun archivo(f: File): ArchivoRevisado {
        val a = ReglasArchivo.analizar(f)
        val programa = a.tipo in setOf(Tipo.APK, Tipo.PAQUETE, Tipo.DEX, Tipo.ELF, Tipo.EXE)
        var ficha = when (a.tipo) {
            Tipo.APK -> lector.fichaDeApk(f)
            Tipo.PAQUETE -> try { lector.conApkInterno(f, lector::fichaDeApk) } catch (e: IOException) { null }
            else -> null
        }
        var espia: String? = null
        var nube = Nube.Respuesta(null)
        if (programa || Informe.de(a.hallazgos).nivel != Nivel.BAJO) {
            val h = lector.huella(f)
            ficha = ficha?.copy(huella = h)
            espia = ficha?.let(conocidas::app) ?: conocidas.archivo(h)
            nube = this.nube.consultar(h)
        }
        val deApp = ficha?.let { ReglasApp.evaluar(it).hallazgos }.orEmpty()
        val informe = Informe.de(a.hallazgos + deApp, 1.0, ReglasApp.conocidos(espia, nube.malware, instalada = false))
        return ArchivoRevisado(f, a.tipo, ficha, informe, nube.pendiente)
    }

    // La confianza va atada a la firma: si alguien cambia la app por otra, se pierde.
    private fun esConfiable(f: FichaApp) = f.firma.isNotEmpty() && confianza.getString(f.paquete, null) == f.firma

    fun confiar(f: FichaApp, si: Boolean) =
        confianza.edit().apply { if (si) putString(f.paquete, f.firma) else remove(f.paquete) }.apply()

    /** Toma el estado actual de la app como el normal. */
    fun guardar(f: FichaApp) {
        val x = Cambios.foto(f)
        val j = JSONObject().put("f", x.firma).put("p", JSONArray(x.permisos.toList()))
            .put("a", x.accesibilidad).put("d", x.administrador).put("n", x.notificaciones)
            .put("t", x.deTienda).put("i", x.icono).put("da", x.declaraAccesibilidad).put("no", x.nombre)
            .put("c", JSONArray(x.concedidos.toList()))
        memoria.edit().putString(f.paquete, j.toString()).apply()
    }

    private fun recordar(paquete: String): Foto? = try {
        memoria.getString(paquete, null)?.let { JSONObject(it) }?.let { j ->
            Foto(
                j.getString("f"), j.getJSONArray("p").textos(), j.getBoolean("a"), j.getBoolean("d"), j.getBoolean("n"),
                j.getBoolean("t"), j.getBoolean("i"), j.getBoolean("da"), j.getString("no"), j.getJSONArray("c").textos(),
            )
        }
    } catch (e: JSONException) {
        null
    }

    private fun JSONArray.textos() = (0 until length()).map { getString(it) }.toSet()

    /** Todo lo que se perdería al reinstalar, menos la clave de abuse.ch. */
    fun exportar(): String {
        fun mapa(p: android.content.SharedPreferences) = JSONObject(p.all.filterValues { it is String })
        return JSONObject().put("centinela", 1).put("confianza", mapa(confianza)).put("memoria", mapa(memoria))
            .put("historial", historial.exportar()).toString(1)
    }

    /** Lanza JSONException si el archivo no es un respaldo de Centinela. */
    fun importar(texto: String) {
        val j = JSONObject(texto)
        if (j.optInt("centinela") != 1) throw JSONException("No es un respaldo de Centinela")
        val c = j.getJSONObject("confianza")
        val m = j.getJSONObject("memoria")
        historial.importar(j.getJSONArray("historial"))
        confianza.edit().apply { c.keys().forEach { putString(it, c.getString(it)) } }.apply()
        memoria.edit().apply { m.keys().forEach { putString(it, m.getString(it)) } }.apply()
    }

    companion object {
        @Volatile private var unico: Analizador? = null
        fun de(ctx: Context): Analizador = unico ?: synchronized(this) {
            unico ?: Analizador(ctx.applicationContext).also { unico = it }
        }
    }
}
