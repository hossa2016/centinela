package com.hossa.centinela.nucleo

/** Una app que cumple un papel delicado: teclado, control, SMS… */
data class AppEntorno(
    val paquete: String, val nombre: String, val deFabrica: Boolean, val deTienda: Boolean, val confiable: Boolean,
    val accesos: List<String> = emptyList(),
    val sinIcono: Boolean = false,
)

/** Todo lo que Android deja saber sobre quién podría estar mirando. */
data class Entorno(
    val espias: List<AppEntorno> = emptyList(),
    val control: List<AppEntorno> = emptyList(),
    /** Apps que no controlan el teléfono, pero juntan acceso a lo íntimo; en accesos va cada cosa. */
    val intimas: List<AppEntorno> = emptyList(),
    val duenos: List<AppEntorno> = emptyList(),
    val teclados: List<AppEntorno> = emptyList(),
    val tecladoActivo: String = "",
    val sms: AppEntorno? = null,
    val llamadas: AppEntorno? = null,
    val vpnActiva: Boolean = false,
    val appsVpn: List<String> = emptyList(),
    val certificados: List<String> = emptyList(),
    /** Huella de cada certificado, en el mismo orden: dos pueden llamarse igual. */
    val huellas: List<String> = emptyList(),
    val proxy: String? = null,
    val dns: String? = null,
    val depuracion: Boolean = false,
    val bloqueoPantalla: Boolean = true,
    /** Como lo da Android: «2026-11-01». */
    val parche: String = "",
    /** Lecturas que fallaron. Lo que no se pudo leer no es lo mismo que «no hay». */
    val fallidas: Set<String> = emptySet(),
)

/** A qué pantalla del teléfono lleva el botón de cada punto. */
enum class Ajuste { NINGUNO, APP, ACCESIBILIDAD, TECLADOS, VPN, CERTIFICADOS, RED, DESARROLLADOR, BLOQUEO, ACTUALIZACION, PREDETERMINADAS }

data class Punto(val nivel: Nivel, val titulo: String, val detalle: String, val ajuste: Ajuste = Ajuste.NINGUNO, val paquete: String? = null)

object ReglasEntorno {
    /** [hoy] en formato «2026-12-31». De lo más grave a lo menos. */
    fun revisar(e: Entorno, hoy: String): List<Punto> = buildList {
        e.espias.forEach {
            add(Punto(Nivel.PELIGRO, "App de espionaje conocida: ${it.nombre}",
                "Está en una lista pública de apps que sirven para vigilar a otra persona. Antes de quitarla, lee el aviso de arriba.", Ajuste.APP, it.paquete))
        }
        e.duenos.forEach {
            add(Punto(Nivel.PELIGRO, "Otra app administra todo el teléfono: ${it.nombre}",
                "Tiene el control más alto que existe. Es normal en un celular de empresa; en uno personal, no.", Ajuste.APP, it.paquete))
        }
        if (e.certificados.isNotEmpty()) add(Punto(
            if (e.vpnActiva || e.proxy != null) Nivel.PELIGRO else Nivel.REVISAR, "Hay certificados añadidos a mano",
            "Permiten leer conexiones que deberían ir cifradas: ${lista(e.certificados)}. Los usan algunos trabajos, colegios y bloqueadores " +
                "de anuncios. Si no sabes de dónde salieron, quítalos.", Ajuste.CERTIFICADOS,
        ))
        e.proxy?.let {
            add(Punto(Nivel.REVISAR, "Tu conexión pasa por un intermediario", "El wifi usa el proxy «$it», que puede ver por dónde navegas. " +
                "Si no lo configuraste tú, quítalo de los ajustes de esa red.", Ajuste.RED))
        }
        e.control.filterNot { it.deFabrica }.forEach {
            val que = it.accesos.joinToString(", ") { a ->
                when (a) { "accesibilidad" -> "ver y manejar tu pantalla"; "notificaciones" -> "leer tus notificaciones"; else -> "administrar el teléfono" }
            }
            // Dos controles a la vez en una app de fuera de tienda no es una duda: es lo que hace un troyano o un espía.
            add(Punto(if (it.confiable) Nivel.BAJO else if (!it.deTienda && (it.accesos.size >= 2 || it.sinIcono)) Nivel.PELIGRO else Nivel.REVISAR, it.nombre,
                "Puede $que." + if (it.confiable) " Dijiste que confías en ella." else " Si no la reconoces o no usas esa función, quítale el permiso.",
                if ("accesibilidad" in it.accesos) Ajuste.ACCESIBILIDAD else Ajuste.APP, it.paquete))
        }
        e.intimas.forEach {
            add(Punto(if (it.sinIcono && !it.deTienda) Nivel.PELIGRO else Nivel.REVISAR, "Tiene acceso propio de una app espía: ${it.nombre}",
                "Puede ${it.accesos.joinToString(", ")}." + (if (it.sinIcono) " Además, no muestra su ícono." else "") +
                    " Si la reconoces y la usas, márcala de confianza. Si no, lee primero el aviso de arriba.", Ajuste.APP, it.paquete))
        }
        if (e.fallidas.isNotEmpty()) add(Punto(Nivel.REVISAR, "No pude revisar todo",
            "El teléfono no me dejó leer: ${e.fallidas.sorted().joinToString(", ")}. Toca «Revisar otra vez».", Ajuste.NINGUNO))
        e.teclados.filterNot { it.deFabrica }.forEach {
            val activo = it.paquete == e.tecladoActivo
            add(Punto(
                if (it.confiable || it.deTienda) Nivel.BAJO else Nivel.REVISAR, "Teclado añadido: ${it.nombre}",
                "Un teclado puede ver todo lo que escribes" + (if (activo) ", y este es el que usas ahora. " else ". No es el que usas ahora. ") +
                    when {
                        it.confiable -> "Dijiste que confías en él."
                        it.deTienda -> "Viene de una tienda. Déjalo solo si lo pusiste tú."
                        else -> "No viene de una tienda. Si no lo pusiste tú, desactívalo."
                    },
                Ajuste.TECLADOS,
            ))
        }
        listOf(e.sms to "tus SMS", e.llamadas to "tus llamadas").forEach { (a, que) ->
            if (a != null && !a.deFabrica) add(Punto(
                if (a.confiable || a.deTienda) Nivel.BAJO else Nivel.REVISAR, "${a.nombre} maneja $que",
                "Es la app predeterminada para $que. Si no la elegiste tú, cámbiala.", Ajuste.PREDETERMINADAS,
            ))
        }
        if (e.vpnActiva) add(Punto(
            Nivel.REVISAR, "Hay una VPN encendida",
            "Todo tu internet pasa por ella. " + (if (e.appsVpn.isEmpty()) "No encontré qué app la usa" else "Puede ser de: ${lista(e.appsVpn)}") +
                ". Está bien si la encendiste tú.", Ajuste.VPN,
        ))
        e.dns?.let {
            add(Punto(Nivel.BAJO, "Usas un DNS privado", "Es «$it», y puede ver qué sitios visitas. Es normal si lo pusiste para bloquear anuncios.", Ajuste.RED))
        }
        if (!e.bloqueoPantalla) add(Punto(
            Nivel.REVISAR, "El teléfono no tiene bloqueo de pantalla",
            "Cualquiera que lo tome puede instalar algo o leer tus chats. Ponle un PIN que nadie conozca.", Ajuste.BLOQUEO,
        ))
        if (e.depuracion) add(Punto(
            Nivel.REVISAR, "La depuración USB está encendida",
            "Permite controlar el teléfono desde un computador. Si no la usas, apágala.", Ajuste.DESARROLLADOR,
        ))
        meses(e.parche, hoy)?.takeIf { it >= 6 }?.let {
            add(Punto(Nivel.REVISAR, "Faltan parches de seguridad",
                "El último es de hace $it meses (${e.parche}). Los programas espía aprovechan fallos viejos. Busca actualizaciones.", Ajuste.ACTUALIZACION))
        }
    }.sortedByDescending { it.nivel }

    /** Lo que se compara para avisar de un cambio: clave estable, título y texto del aviso. */
    fun claves(e: Entorno): Map<String, Pair<String, String>> = buildMap {
        e.teclados.filterNot { it.deFabrica }.forEach {
            put("teclado|${it.paquete}", "Teclado nuevo: ${it.nombre}" to "Un teclado puede ver todo lo que escribes, incluidas tus claves. Si no lo activaste tú, quítalo.")
        }
        e.certificados.forEachIndexed { n, it ->
            put("certificado|${e.huellas.getOrNull(n)?.let { h -> "$h|" }.orEmpty()}$it", "Certificado nuevo en el teléfono" to "Alguien añadió «$it», que permite leer conexiones cifradas. Si no fuiste tú, quítalo.")
        }
        e.duenos.forEach { put("dueno|${it.paquete}", "Una app administra todo el teléfono" to "${it.nombre} tiene ahora el control más alto que existe. En un celular personal no es normal.") }
        if (e.vpnActiva) put("vpn|${e.appsVpn.sorted().joinToString(",")}", "Se encendió una VPN" to "Todo tu internet pasa ahora por ella. Está bien si la encendiste tú. No volveré a avisarte mientras tengas las mismas apps de VPN.")
        e.proxy?.let { put("proxy|$it", "Tu conexión pasa por un intermediario" to "El wifi usa el proxy «$it». Si no lo configuraste tú, quítalo de esa red.") }
        if (e.depuracion) put("depuracion", "Se encendió la depuración USB" to "Permite controlar el teléfono desde un computador. Si no fuiste tú, apágala.")
        if (!e.bloqueoPantalla) put("bloqueo", "El teléfono quedó sin bloqueo" to "Se quitó el PIN, patrón o clave de la pantalla. Cualquiera puede abrirlo.")
        listOf(e.sms to "los SMS", e.llamadas to "las llamadas").forEach { (a, que) ->
            if (a != null && !a.deFabrica) put("predeterminada|$que|${a.paquete}", "${a.nombre} maneja ahora $que" to "Quedó como app predeterminada. Si no la elegiste tú, cámbiala.")
        }
    }

    /** Lo nuevo desde la última vez. */
    fun nuevas(antes: Set<String>, hoy: Map<String, Pair<String, String>>) = hoy.filterKeys {
        // Antes de la 0.8 los certificados se recordaban solo por el nombre.
        it !in antes && !(it.startsWith("certificado|") && "certificado|" + it.substringAfterLast('|') in antes)
    }

    /** Qué recordar: las VPN ya avisadas se guardan aunque estén apagadas, para no molestar cada vez que se encienden. */
    fun recordar(antes: Set<String>, hoy: Set<String>, fallidas: Set<String> = emptySet()): Set<String> {
        val prefijos = fallidas.mapNotNull { mapOf("teclados" to "teclado|", "certificados" to "certificado|", "proxy" to "proxy|", "administrador general" to "dueno|", "app de SMS" to "predeterminada|", "app de llamadas" to "predeterminada|")[it] } + "vpn|"
        return hoy + antes.filter { a -> prefijos.any { a.startsWith(it) } }
    }

    private fun lista(l: List<String>) = l.take(4).joinToString(", ") { Textos.visible(it, 50) } + if (l.size > 4) " y ${l.size - 4} más" else ""

    private fun meses(parche: String, hoy: String): Int? {
        fun m(s: String) = Regex("^(\\d{4})-(\\d{2})").find(s)?.let { it.groupValues[1].toInt() * 12 + it.groupValues[2].toInt() }
        return (m(hoy) ?: return null) - (m(parche) ?: return null)
    }
}
