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
import org.json.JSONArray
import org.json.JSONObject

data class AppRevisada(
    val ficha: FichaApp, val informe: Informe, val confiable: Boolean, val cambios: List<String> = emptyList(),
) {
    /** Confiar en una app no tapa una coincidencia con una lista de amenazas. */
    val nivel get() = if (confiable && !informe.confirmado) Nivel.BAJO else informe.nivel
}

data class ArchivoRevisado(val archivo: File, val tipo: Tipo, val app: FichaApp?, val informe: Informe)

/** Junta lectura, reglas, listas y memoria. Lo usan la pantalla y la vigilancia. */
class Analizador private constructor(ctx: Context) {
    val lector = Lector(ctx)
    val nube = Nube(ctx)
    private val confianza = ctx.getSharedPreferences("confianza", Context.MODE_PRIVATE)
    private val memoria = ctx.getSharedPreferences("memoria", Context.MODE_PRIVATE)
    val historial = Historial(ctx)
    val lista = ListaEspias(ctx)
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
        if (!f.deFabrica && !f.deTienda) {
            // Las de tienda no se calculan: son muchas y la tienda ya las comparó con su propia base.
            val huella = try { lector.apkDe(paquete)?.let(lector::huella) } catch (e: Exception) { null }
            if (huella != null) f = f.copy(huella = huella, malware = nube.consultar(huella))
        }
        f = f.copy(espia = conocidas.app(f))
        var cambios = emptyList<String>()
        if (!f.deFabrica) {
            val antes = recordar(paquete)
            if (antes == null) guardar(f) else cambios = Cambios.comparar(antes, f)
        }
        return AppRevisada(f, ReglasApp.evaluar(f), esConfiable(f), cambios)
    }

    fun archivo(f: File): ArchivoRevisado {
        val a = ReglasArchivo.analizar(f)
        val programa = a.tipo in setOf(Tipo.APK, Tipo.DEX, Tipo.ELF, Tipo.EXE)
        var ficha = if (a.tipo == Tipo.APK) lector.fichaDeApk(f) else null
        var espia: String? = null
        var malware: String? = null
        if (programa || Informe.de(a.hallazgos).nivel != Nivel.BAJO) {
            val h = lector.huella(f)
            ficha = ficha?.copy(huella = h)
            espia = ficha?.let(conocidas::app) ?: conocidas.archivo(h)
            malware = nube.consultar(h)
        }
        val deApp = ficha?.let { ReglasApp.evaluar(it).hallazgos }.orEmpty()
        return ArchivoRevisado(f, a.tipo, ficha, Informe.de(a.hallazgos + deApp, 1.0, ReglasApp.conocidos(espia, malware)))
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
        memoria.edit().putString(f.paquete, j.toString()).apply()
    }

    private fun recordar(paquete: String): Foto? = try {
        memoria.getString(paquete, null)?.let { JSONObject(it) }?.let { j ->
            val p = j.getJSONArray("p")
            Foto(
                j.getString("f"), (0 until p.length()).map { p.getString(it) }.toSet(),
                j.getBoolean("a"), j.getBoolean("d"), j.getBoolean("n"),
            )
        }
    } catch (e: org.json.JSONException) {
        null
    }

    companion object {
        @Volatile private var unico: Analizador? = null
        fun de(ctx: Context): Analizador = unico ?: synchronized(this) {
            unico ?: Analizador(ctx.applicationContext).also { unico = it }
        }
    }
}
