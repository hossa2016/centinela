package com.hossa.centinela.nucleo

import java.text.Normalizer

/** Limpieza de nombres que vienen de fuera: apps, archivos y direcciones. */
object Textos {
    /** Letras de otros alfabetos que se ven igual a las nuestras. */
    private val GEMELAS = mapOf(
        'а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'х' to 'x', 'у' to 'y', 'і' to 'i', 'ѕ' to 's',
        'ј' to 'j', 'ӏ' to 'l', 'ԁ' to 'd', 'ո' to 'n', 'ԛ' to 'q', 'ѵ' to 'v', 'ԝ' to 'w', 'в' to 'b', 'к' to 'k',
        'м' to 'm', 'н' to 'h', 'т' to 't', 'ı' to 'i', 'α' to 'a', 'ο' to 'o', 'ρ' to 'p', 'ν' to 'v', 'ι' to 'i',
        'ε' to 'e', 'κ' to 'k', 'ɑ' to 'a', 'ɡ' to 'g',
    )

    /** Minúsculas, sin tildes ni caracteres invisibles. */
    fun plano(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKD)
        .replace(Regex("[\\p{M}\\p{Cf}]"), "").lowercase()

    /** Como [plano], pero además cambia las letras gemelas por las latinas. */
    fun latino(s: String): String = plano(s).map { GEMELAS[it] ?: it }.joinToString("")

    /** Para avisos: una app no debe poder meter saltos de línea ni empujar el texto con un nombre eterno. */
    fun visible(s: String, max: Int = 40): String {
        val l = s.replace(Regex("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]"), " ").replace(Regex("\\s+"), " ").trim()
        return if (l.length <= max) l else l.take(max - 1).trimEnd() + "…"
    }
}
