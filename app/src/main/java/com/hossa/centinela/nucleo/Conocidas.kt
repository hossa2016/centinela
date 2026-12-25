package com.hossa.centinela.nucleo

/** Lista de apps espía conocidas que viaja dentro de la app. */
class Conocidas(lineas: Sequence<String>) {
    private val paquetes = HashMap<String, String>()
    private val certificados = HashMap<String, String>()
    private val archivos = HashMap<String, String>()
    val total get() = paquetes.size + certificados.size + archivos.size

    init {
        lineas.filterNot { it.startsWith("#") }.map { it.split('\t') }.filter { it.size == 3 }.forEach { (t, v, n) ->
            when (t) { "P" -> paquetes[v] = n; "C" -> certificados[v] = n; "H" -> archivos[v] = n }
        }
    }

    /** En apps de fábrica no se mira la firma: comparten llaves del fabricante. */
    fun app(f: FichaApp): String? = paquetes[f.paquete]
        ?: (if (f.deFabrica) null else f.certificados.firstNotNullOfOrNull { certificados[it] })
        ?: archivos[f.huella]

    fun archivo(sha256: String): String? = archivos[sha256]
}
