package com.hossa.centinela.nucleo

/**
 * Convierte los archivos originales de Echap (ioc.yaml y samples.csv) al formato de la app.
 * Hace lo mismo que herramientas/lista_espias.py, pero dentro del teléfono.
 */
object ListaEchap {
    /** Llaves públicas de prueba de Android: las usan muchas apps que no tienen nada que ver. */
    private val COMUNES = setOf(
        "61ED377E85D386A8DFEE6B864BD85B0BFAA5AF81", "27196E386B875E76ADF700E7EA84E4C6EEE33DFA",
        "5B368CFF2DA2686996BC95EAC190EAA4F5630FE5", "B79DF4A82E90B57EA76525AB7037AB238A42F5D3",
    )

    fun convertir(ioc: String, muestras: String): List<String> {
        val filas = sortedSetOf<String>()
        var nombre = ""
        var seccion = ""
        for (cruda in ioc.lineSequence()) {
            val l = cruda.trimEnd()
            when {
                Regex("^- name *:.*").matches(l) -> { nombre = limpio(l.substringAfter(':')); seccion = "" }
                Regex("^  [a-z0-9_]+:.*").matches(l) -> seccion = l.trim().substringBefore(':')
                Regex("^ {2,}- .+").matches(l) && nombre.isNotEmpty() -> {
                    val v = limpio(l.substringAfter("- ").substringBefore(" #"))
                    if (seccion == "packages") filas += "P\t$v\t$nombre"
                    if (seccion == "certificates" && v.uppercase() !in COMUNES) filas += "C\t${v.uppercase()}\t$nombre"
                }
            }
        }
        for (l in muestras.lineSequence().drop(1)) {
            val c = l.trim().split(',')
            if (c.size >= 5 && c[0].length == 64) filas += "H\t${c[0].lowercase()}\t${c.last()}"
        }
        return filas.toList()
    }

    /** Una descarga cortada o cambiada no debe dejar a la app sin lista. */
    fun pareceCompleta(filas: List<String>) =
        filas.count { it.startsWith("P\t") } >= 400 && filas.count { it.startsWith("C\t") } >= 300 &&
            filas.count { it.startsWith("H\t") } >= 2000

    private fun limpio(s: String) = s.trim().trim('"', '\'')
}
