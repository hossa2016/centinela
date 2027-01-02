package com.hossa.centinela.nucleo

/** Un número escrito siempre igual, para que «300 123 4567» y «+573001234567» sean el mismo. */
object Telefonos {
    private val PAISES = listOf(
        "1809" to "República Dominicana", "1829" to "República Dominicana", "1849" to "República Dominicana", "1787" to "Puerto Rico", "1939" to "Puerto Rico",
        "502" to "Guatemala", "503" to "El Salvador", "504" to "Honduras", "505" to "Nicaragua", "506" to "Costa Rica", "507" to "Panamá", "509" to "Haití",
        "591" to "Bolivia", "593" to "Ecuador", "595" to "Paraguay", "598" to "Uruguay", "212" to "Marruecos", "213" to "Argelia", "216" to "Túnez",
        "225" to "Costa de Marfil", "233" to "Ghana", "234" to "Nigeria", "237" to "Camerún", "254" to "Kenia", "351" to "Portugal", "353" to "Irlanda",
        "380" to "Ucrania", "852" to "Hong Kong", "855" to "Camboya", "880" to "Bangladés", "971" to "Emiratos Árabes", "972" to "Israel",
        "20" to "Egipto", "27" to "Sudáfrica", "30" to "Grecia", "31" to "Países Bajos", "32" to "Bélgica", "33" to "Francia", "34" to "España", "39" to "Italia",
        "40" to "Rumania", "41" to "Suiza", "44" to "Reino Unido", "46" to "Suecia", "48" to "Polonia", "49" to "Alemania", "51" to "Perú", "52" to "México",
        "53" to "Cuba", "54" to "Argentina", "55" to "Brasil", "56" to "Chile", "58" to "Venezuela", "60" to "Malasia", "61" to "Australia", "62" to "Indonesia",
        "63" to "Filipinas", "65" to "Singapur", "66" to "Tailandia", "81" to "Japón", "82" to "Corea del Sur", "84" to "Vietnam", "86" to "China",
        "90" to "Turquía", "91" to "India", "92" to "Pakistán", "98" to "Irán", "1" to "Estados Unidos o Canadá", "7" to "Rusia o Kazajistán",
    )
    private val REGIONES = mapOf(
        '1' to "Bogotá y Cundinamarca", '2' to "Valle, Cauca o Nariño", '4' to "Antioquia, Chocó o Córdoba", '5' to "la costa Caribe",
        '6' to "el Eje Cafetero", '7' to "Santander, Norte de Santander o Arauca", '8' to "Tolima, Huila, Boyacá, Meta u otra zona del centro, sur y oriente",
    )

    /** Como se guarda y se compara. Los números de Colombia quedan con +57; los cortos, tal cual. */
    fun clave(numero: String): String {
        val n = numero.filter { it in '0'..'9' || it == '+' }
        val d = n.filter { it != '+' }
        return when {
            n.startsWith("+") -> "+$d"
            d.startsWith("00") && d.length > 10 -> "+" + d.drop(2)
            d.length == 10 && (d[0] == '3' || d.startsWith("60")) -> "+57$d"
            d.length == 12 && d.startsWith("57") && (d[2] == '3' || d.startsWith("5760")) -> "+$d"
            else -> d
        }
    }

    fun esNumero(s: String) = s.count(Char::isDigit) >= 7 && s.all { it.isDigit() || it in "+ -().\u00A0\u202A\u202C" }
    fun deColombia(clave: String) = !clave.startsWith("+") || clave.startsWith("+57")

    fun legible(clave: String): String = Regex("^\\+57(\\d{3})(\\d{3})(\\d{4})$").matchEntire(clave)
        ?.destructured?.let { (a, b, c) -> "$a $b $c" } ?: clave

    /** Lo que dice el propio número. Es una pista: el número que se ve puede ser falso. */
    fun describir(clave: String): String {
        val local = clave.removePrefix("+57")
        return when {
            clave.startsWith("+57") && local.length == 10 && local[0] == '3' -> "Celular de Colombia"
            clave.startsWith("+57") && local.length == 10 && local.startsWith("60") ->
                REGIONES[local[2]]?.let { "Fijo de $it".replace("de el ", "del ") } ?: "Fijo de Colombia"
            clave.startsWith("+57") -> "Número de Colombia"
            clave.startsWith("+") -> PAISES.firstOrNull { clave.startsWith("+" + it.first) }?.let { "De otro país: ${it.second}" } ?: "De otro país"
            clave.startsWith("018000") || clave.startsWith("01800") -> "Línea gratuita"
            clave.length < 7 -> "Número corto, de una empresa o servicio"
            else -> "Número sin identificar"
        }
    }

    /** Un prefijo demasiado corto bloquearía medio país. Devuelve null si no sirve. */
    fun prefijo(escrito: String): String? {
        val crudo = escrito.filter { it in '0'..'9' || it == '+' }
        val digitos = crudo.filter { it != '+' }
        // «0058» es lo mismo que «+58», y «57300» lo mismo que «+57300»: se guardan como llegan las llamadas.
        val n = when {
            crudo.startsWith("+") -> "+$digitos"
            digitos.startsWith("00") -> "+" + digitos.drop(2)
            digitos.startsWith("57") -> "+$digitos"
            digitos.length >= 3 && (digitos[0] == '3' || digitos.startsWith("60")) -> "+57$digitos"
            else -> digitos
        }
        return when {
            // «+5» es el comienzo de «+57»: cortaría toda Colombia.
            "+57".startsWith(n) -> null
            n.startsWith("+57") -> n.takeIf { it.length >= 6 }
            n.startsWith("+") -> n
            n.length < 3 -> null
            // Ninguna llamada llega así, salvo las líneas gratuitas: daría una falsa seguridad.
            n[0] == '0' && !n.startsWith("018") && n != "01" -> null
            else -> n
        }
    }
}

enum class Accion { SONAR, SILENCIAR, BLOQUEAR }
enum class Decision { VISTO, BLOQUEADO, CONFIABLE }

/** Un número que llamó sin estar en los contactos, o un mensaje que guardaste. */
data class Sospechoso(
    val id: String, val llamada: Boolean, val quien: String, val texto: String = "", val motivos: List<String> = emptyList(),
    val primera: Long, val ultima: Long, val veces: Int = 1, val frenadas: Int = 0,
    val decision: Decision = Decision.VISTO, val conservar: Boolean = false,
)

data class Filtros(
    val activo: Boolean = false, val exterior: Boolean = false, val ocultas: Boolean = false, val desconocidas: Boolean = false,
    val prefijos: Set<String> = emptySet(),
)

object ReglasLlamada {
    const val OCULTO = "oculto"
    private const val INSISTE = 5 * 60_000L
    private const val GUARDA = 90L * 24 * 60 * 60_000
    const val TOPE = 500

    /** Android solo pregunta por números que no están en los contactos. Ante la duda, suena. */
    fun decidir(id: String, f: Filtros, lista: List<Sospechoso>, ahora: Long): Pair<Accion, String> {
        if (!f.activo) return Accion.SONAR to ""
        val antes = lista.firstOrNull { it.llamada && it.id == id }
        if (antes?.decision == Decision.CONFIABLE) return Accion.SONAR to "Lo marcaste de confianza"
        // Quien llama por algo urgente suele insistir: la segunda vez seguida suena.
        val insiste = antes != null && ahora - antes.ultima in 0..INSISTE
        fun callar(motivo: String) = if (insiste) Accion.SONAR to "Insistió en menos de cinco minutos" else Accion.SILENCIAR to motivo
        if (id == OCULTO) return if (f.ocultas || f.desconocidas) callar("Número oculto") else Accion.SONAR to ""
        if (antes?.decision == Decision.BLOQUEADO) return Accion.BLOQUEAR to "Lo bloqueaste"
        f.prefijos.firstOrNull { id.startsWith(it) }?.let { return Accion.BLOQUEAR to "Bloqueaste los que empiezan por $it" }
        // 123, 165 o el número corto de una empresa: nunca se callan solos.
        if (id.length < 7) return Accion.SONAR to ""
        if (lista.any { !it.llamada && it.decision == Decision.VISTO && Telefonos.esNumero(it.quien) && Telefonos.clave(it.quien) == id })
            return Accion.SILENCIAR to "Guardaste un mensaje sospechoso de este número"
        if (f.exterior && !Telefonos.deColombia(id)) return callar("Viene de otro país")
        if (f.desconocidas) return callar("No está en tus contactos")
        return Accion.SONAR to ""
    }

    fun anotar(lista: List<Sospechoso>, id: String, accion: Accion, motivo: String, ahora: Long): List<Sospechoso> {
        val antes = lista.firstOrNull { it.llamada && it.id == id } ?: Sospechoso(id, true, id, primera = ahora, ultima = ahora, veces = 0)
        val frena = accion != Accion.SONAR
        val nuevo = antes.copy(
            ultima = ahora, veces = antes.veces + 1, frenadas = antes.frenadas + if (frena) 1 else 0,
            motivos = if (frena && motivo.isNotEmpty()) listOf(motivo) else antes.motivos,
        )
        return limpiar(lista.filterNot { it.llamada && it.id == id } + nuevo, ahora)
    }

    /** Lo que no decidiste ni marcaste para conservar se va a los 90 días. Bloqueados y de confianza se quedan. */
    fun limpiar(lista: List<Sospechoso>, ahora: Long): List<Sospechoso> {
        fun fijo(s: Sospechoso) = s.conservar || s.decision != Decision.VISTO
        val vivos = lista.filter { fijo(it) || ahora - it.ultima < GUARDA }
        val sobran = (vivos.size - TOPE).coerceAtLeast(0)
        val fuera = vivos.filterNot(::fijo).sortedBy { it.ultima }.take(sobran).toSet()
        return vivos.filterNot { it in fuera }
    }

    /** Lista para entregar al banco o a la policía. */
    fun informe(lista: List<Sospechoso>, prefijos: Set<String>, fecha: (Long) -> String): String = buildString {
        append("Llamadas y mensajes sospechosos guardados por Centinela\n")
        append("El número que se ve puede ser falso: esto no prueba quién llamó o escribió.\n")
        lista.sortedByDescending { it.ultima }.forEach { s ->
            append("\n").append(if (s.llamada) "LLAMADA" else "MENSAJE").append("  ")
            append(if (s.id == OCULTO) "Número oculto" else s.quien.ifEmpty { "Sin remitente" }).append("\n")
            if (s.llamada) append("${Telefonos.describir(s.id).takeIf { s.id != OCULTO } ?: "Sin número"}\n")
            append("Primera vez: ${fecha(s.primera)}\nÚltima vez: ${fecha(s.ultima)}\nVeces: ${s.veces}")
            if (s.frenadas > 0) append(", silenciadas o bloqueadas: ${s.frenadas}")
            append("\n")
            when (s.decision) { Decision.BLOQUEADO -> append("Estado: bloqueado\n"); Decision.CONFIABLE -> append("Estado: de confianza\n"); else -> {} }
            if (s.motivos.isNotEmpty()) append("Motivos: ${s.motivos.joinToString("; ")}\n")
            if (s.texto.isNotEmpty()) append("Texto: ${s.texto}\n")
        }
        if (prefijos.isNotEmpty()) append("\nPrefijos bloqueados: ${prefijos.sorted().joinToString(", ")}\n")
    }
}
