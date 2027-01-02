package com.hossa.centinela.nucleo

/** Versión publicada. El archivo son líneas «clave=valor», para no depender de nada al leerlo. */
data class Novedad(val codigo: Int, val nombre: String, val cambios: String) {
    companion object {
        /** null si el archivo no tiene el formato esperado. */
        fun leer(texto: String): Novedad? {
            val m = texto.take(4000).lines().mapNotNull { l -> l.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() } }.toMap()
            val codigo = m["codigo"]?.toIntOrNull()?.takeIf { it > 0 } ?: return null
            val nombre = m["version"]?.takeIf { Regex("\\d+(\\.\\d+){1,3}").matches(it) } ?: return null
            return Novedad(codigo, nombre, Textos.visible(m["cambios"].orEmpty(), 300))
        }
    }
}
