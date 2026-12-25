package com.hossa.centinela.nucleo

enum class Nivel { BAJO, REVISAR, PELIGRO }

/** Una razón concreta, en lenguaje claro, por la que algo suma riesgo. */
data class Hallazgo(val titulo: String, val explicacion: String, val puntos: Int)

data class Informe(val puntaje: Int, val hallazgos: List<Hallazgo>) {
    val nivel: Nivel
        get() = when {
            puntaje >= 60 -> Nivel.PELIGRO
            puntaje >= 25 -> Nivel.REVISAR
            else -> Nivel.BAJO
        }

    companion object {
        fun de(hallazgos: List<Hallazgo>, factor: Double = 1.0): Informe {
            val total = (hallazgos.sumOf { it.puntos } * factor).toInt().coerceIn(0, 100)
            return Informe(total, hallazgos.sortedByDescending { it.puntos })
        }
    }
}

/** Lo que se sabe de una app, instalada o todavía dentro de un APK. */
data class FichaApp(
    val paquete: String,
    val nombre: String,
    val version: String = "",
    val instalada: Boolean = true,
    /** La instaló una tienda que venía de fábrica en el teléfono. */
    val deTienda: Boolean = false,
    val pedidos: Set<String> = emptySet(),
    val concedidos: Set<String> = emptySet(),
    val accesibilidadActiva: Boolean = false,
    val declaraAccesibilidad: Boolean = false,
    val administrador: Boolean = false,
    val leeNotificaciones: Boolean = false,
    /** null cuando no se puede saber (APK sin instalar). */
    val tieneIcono: Boolean? = null,
    val depurable: Boolean = false,
    val targetSdk: Int = 35,
    val firma: String = "",
) {
    val controlaTelefono: Boolean
        get() = accesibilidadActiva || administrador || leeNotificaciones
}
