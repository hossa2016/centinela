package com.hossa.centinela.nucleo

enum class Nivel { BAJO, REVISAR, PELIGRO }

/** Una razón concreta, en lenguaje claro, por la que algo suma riesgo. */
data class Hallazgo(val titulo: String, val explicacion: String, val puntos: Int)

/** [confirmado]: coincide con una lista de amenazas conocidas, no es solo una sospecha. */
data class Informe(val puntaje: Int, val hallazgos: List<Hallazgo>, val confirmado: Boolean = false) {
    val nivel: Nivel
        get() = when {
            puntaje >= 60 -> Nivel.PELIGRO
            puntaje >= 25 -> Nivel.REVISAR
            else -> Nivel.BAJO
        }

    companion object {
        /** Los [fijos] vienen de listas de amenazas conocidas y nunca se rebajan. */
        fun de(hallazgos: List<Hallazgo>, factor: Double = 1.0, fijos: List<Hallazgo> = emptyList()): Informe {
            val total = ((hallazgos.sumOf { it.puntos } * factor).toInt() + fijos.sumOf { it.puntos }).coerceIn(0, 100)
            return Informe(total, (fijos + hallazgos).sortedByDescending { it.puntos }, fijos.isNotEmpty())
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
    val deFabrica: Boolean = false,
    /** Certificados en SHA-1, como vienen en las listas públicas. */
    val certificados: Set<String> = emptySet(),
    /** SHA-256 del APK; vacío si no se calculó. */
    val huella: String = "",
    /** Nombre de la familia si está en la lista de apps espía. */
    val espia: String? = null,
    /** Descripción si está en MalwareBazaar. */
    val malware: String? = null,
) {
    val controlaTelefono: Boolean
        get() = accesibilidadActiva || administrador || leeNotificaciones
}
