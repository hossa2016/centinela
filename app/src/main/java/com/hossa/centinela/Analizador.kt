package com.hossa.centinela

import android.content.Context
import com.hossa.centinela.nucleo.AppEntorno
import com.hossa.centinela.nucleo.Cambios
import com.hossa.centinela.nucleo.Conocidas
import com.hossa.centinela.nucleo.FichaApp
import com.hossa.centinela.nucleo.Foto
import com.hossa.centinela.nucleo.Hallazgo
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
    val sospechosos = Sospechosos(ctx)
    val versiones = Versiones(ctx)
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
            f = f.copy(instaladorDentro = lector.apkDe(paquete)?.let(::traeInstalador) == true)
        }
        f = f.copy(espia = conocidas.app(f))
        var cambios = emptyList<String>()
        if (!f.deFabrica) {
            val antes = recordar(f)
            if (antes == null) guardar(f) else cambios = Cambios.comparar(antes, f)
        }
        return AppRevisada(f, ReglasApp.evaluar(f), esConfiable(f), cambios, pendiente)
    }

    /** Solo se abre otra vez si el archivo cambió. */
    private val instaladores = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private fun traeInstalador(apk: File): Boolean =
        instaladores.getOrPut("${apk.path}|${apk.length()}|${apk.lastModified()}") { ReglasArchivo.instaladorDentro(apk) }

    class Repasada(val app: AppEntorno, val espia: Boolean)

    /** Para «¿Me vigilan?»: si está en la lista de apps espía o si junta accesos íntimos sin estarlo. */
    fun repasar(paquete: String, control: Lector.Control): Repasada? = control.ficha(paquete)?.let { f ->
        val oculta = f.tieneIcono == false
        val confiable = esConfiable(f)
        val cosas = if (f.deFabrica || confiable) emptyList() else Cambios.intimos(f)
        // Una app de tienda con ícono y muchos permisos es lo normal: WhatsApp los tiene todos.
        val rara = if (oculta) cosas.size >= 2 else !f.deTienda && cosas.size >= 3
        Repasada(
            AppEntorno(f.paquete, f.nombre, f.deFabrica, f.deTienda, confiable, if (rara) cosas else emptyList(), oculta), conocidas.app(f) != null,
        )
    }

    /** Repaso rápido contra la lista de apps espía, sin calcular huellas. */
    fun esEspia(paquete: String, control: Lector.Control): Boolean =
        control.ficha(paquete)?.let(conocidas::app) != null

    /** Quién es una app, sin calcular huellas ni tocar lo que se recuerda de ella. */
    fun ligera(paquete: String, control: Lector.Control): AppEntorno? = control.ficha(paquete)?.let {
        AppEntorno(it.paquete, it.nombre, it.deFabrica, it.deTienda, esConfiable(it), sinIcono = it.tieneIcono == false)
    }

    fun archivo(f: File): ArchivoRevisado {
        val a = ReglasArchivo.analizar(f)
        val programa = a.tipo in setOf(Tipo.APK, Tipo.PAQUETE, Tipo.DEX, Tipo.ELF, Tipo.EXE)
        val instalador = a.tipo == Tipo.APK || a.tipo == Tipo.PAQUETE
        var fichas = when (a.tipo) {
            Tipo.APK -> lector.fichaDeApk(f)?.let(::listOf)
            Tipo.PAQUETE -> try { lector.fichasInternas(f) } catch (e: IOException) { null } catch (e: SecurityException) { null }
            else -> null
        }.orEmpty()
        var espia: String? = null
        var nube = Nube.Respuesta(null)
        if (programa || Informe.de(a.hallazgos).nivel != Nivel.BAJO) {
            val h = lector.huella(f)
            fichas = fichas.map { it.copy(huella = h, instaladorDentro = a.tipo == Tipo.APK && ReglasArchivo.instaladorDentro(f)) }
            espia = fichas.firstNotNullOfOrNull(conocidas::app) ?: conocidas.archivo(h)
            nube = this.nube.consultar(h)
        }
        // De varios instaladores manda el más peligroso.
        val peor = fichas.map { it to ReglasApp.evaluar(it) }.maxByOrNull { it.second.puntaje }
        val ciego = if (instalador && peor == null) listOf(
            Hallazgo(
                "No pude revisar esta app por dentro",
                "Android no logra leerla. Puede estar incompleta o alterada para que no la revisen. No la instales si no sabes de dónde salió.",
                35, ciego = true,
            ),
        ) else emptyList()
        val informe = Informe.de(
            a.hallazgos + peor?.second?.hallazgos.orEmpty() + ciego, 1.0, ReglasApp.conocidos(espia, nube.malware, instalada = false),
        )
        return ArchivoRevisado(f, a.tipo, peor?.first, informe, nube.pendiente)
    }

    // La confianza va atada a la firma: si alguien cambia la app por otra, se pierde.
    private fun esConfiable(f: FichaApp) = f.firma.isNotEmpty() && confianza.getString(f.paquete, null) == f.firma

    fun confiar(f: FichaApp, si: Boolean) =
        confianza.edit().apply { if (si) putString(f.paquete, f.firma) else remove(f.paquete) }.apply()

    /** Toma el estado actual de la app como el normal. */
    fun guardar(f: FichaApp) = guardar(f.paquete, Cambios.foto(f))

    private fun guardar(paquete: String, x: Foto) {
        val j = JSONObject().put("f", x.firma).put("p", JSONArray(x.permisos.toList()))
            .put("a", x.accesibilidad).put("d", x.administrador).put("n", x.notificaciones)
            .put("t", x.deTienda).put("i", x.icono).put("da", x.declaraAccesibilidad).put("no", x.nombre)
            .put("c", JSONArray(x.concedidos.toList())).put("v", 2)
        memoria.edit().putString(paquete, j.toString()).apply()
    }

    private fun recordar(f: FichaApp): Foto? = try {
        memoria.getString(f.paquete, null)?.let { JSONObject(it) }?.let { j ->
            Foto(
                j.getString("f"), j.getJSONArray("p").textos(), j.getBoolean("a"), j.getBoolean("d"), j.getBoolean("n"),
                j.getBoolean("t"), j.getBoolean("i"), j.getBoolean("da"), j.getString("no"), j.getJSONArray("c").textos(),
            ).let { if (j.optInt("v") >= 2) it else Cambios.ponerAlDia(it, f).also { x -> guardar(f.paquete, x) } }
        }
    } catch (e: JSONException) {
        null
    }

    private fun JSONArray.textos() = (0 until length()).map { getString(it) }.toSet()

    /** Todo lo que se perdería al reinstalar, menos la clave de abuse.ch. */
    fun exportar(): String {
        fun mapa(p: android.content.SharedPreferences) = JSONObject(p.all.filterValues { it is String })
        return JSONObject().put("centinela", 1).put("confianza", mapa(confianza)).put("memoria", mapa(memoria))
            .put("historial", historial.exportar()).put("sospechosos", sospechosos.exportar()).toString(1)
    }

    /** Un respaldo ya comprobado, listo para que el usuario vea qué trae antes de aceptarlo. */
    class Respaldo(val confianza: Map<String, String>, val memoria: Map<String, String>, val historial: JSONArray, val sospechosos: JSONObject?) {
        /** Cuántos números o mensajes y cuántos prefijos trae. */
        val llamadas get() = (sospechosos?.getJSONArray("lista")?.length() ?: 0) to (sospechosos?.getJSONArray("prefijos")?.length() ?: 0)
    }

    /** Lanza JSONException si el archivo no es un respaldo de Centinela. No cambia nada. */
    fun leerRespaldo(texto: String): Respaldo {
        val j = JSONObject(texto)
        if (j.optInt("centinela") != 1) throw JSONException("No es un respaldo de Centinela")
        fun mapa(o: JSONObject) = o.keys().asSequence().associateWith { k ->
            o.get(k) as? String ?: throw JSONException("Valor inesperado en $k")
        }
        val h = j.getJSONArray("historial")
        historial.comprobar(h)
        // Los respaldos de antes de la 0.7 no lo traen.
        val s = if (j.has("sospechosos")) j.getJSONObject("sospechosos").also(sospechosos::comprobar) else null
        return Respaldo(mapa(j.getJSONObject("confianza")), mapa(j.getJSONObject("memoria")), h, s)
    }

    /** Devuelve los nombres de las apps a las que no les devolvió la confianza por salir hoy con riesgo alto. */
    fun aplicarRespaldo(r: Respaldo): List<String> {
        val dudosas = mutableListOf<String>()
        val control = lector.Control()
        val buenas = r.confianza.filterKeys { p ->
            val a = try { app(p, control) } catch (e: Exception) { null }
            if (a != null && a.informe.nivel == Nivel.PELIGRO) { dudosas += a.ficha.nombre; false } else true
        }
        historial.importar(r.historial)
        r.sospechosos?.let(sospechosos::importar)
        confianza.edit().apply { buenas.forEach { (k, v) -> putString(k, v) } }.apply()
        memoria.edit().apply { r.memoria.forEach { (k, v) -> putString(k, v) } }.apply()
        return dudosas
    }

    fun nombreDe(paquete: String) = try { lector.Control().ficha(paquete)?.nombre } catch (e: RuntimeException) { null } ?: paquete

    companion object {
        @Volatile private var unico: Analizador? = null
        fun de(ctx: Context): Analizador = unico ?: synchronized(this) {
            unico ?: Analizador(ctx.applicationContext).also { unico = it }
        }
    }
}
