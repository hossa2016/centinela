package com.hossa.centinela.nucleo

import java.net.IDN
import java.text.Normalizer

data class EnlaceRevisado(val url: String, val sitio: String, val acortado: Boolean, val informe: Informe)

object ReglasEnlace {
    /** Marca y los dominios desde los que sí escribe. */
    private val MARCAS = mapOf(
        "nequi" to setOf("nequi.com.co", "nequi.com", "nequi.co"),
        "bancolombia" to setOf("bancolombia.com", "bancolombia.com.co", "grupobancolombia.com", "bancol.co"),
        "daviplata" to setOf("daviplata.com"),
        "davivienda" to setOf("davivienda.com"),
        "bancodebogota" to setOf("bancodebogota.com", "bancodebogota.com.co"),
        "bbva" to setOf("bbva.com", "bbva.com.co", "bbva.es", "bbva.mx"),
        "scotiabank" to setOf("scotiabank.com", "scotiabankcolpatria.com"),
        "simit" to setOf("simit.org.co", "fcm.org.co"),
        "dian" to emptySet(),
        "servientrega" to setOf("servientrega.com"),
        "interrapidisimo" to setOf("interrapidisimo.com"),
        "whatsapp" to setOf("whatsapp.com", "whatsapp.net"),
        "facebook" to setOf("facebook.com"),
        "instagram" to setOf("instagram.com"),
        "paypal" to setOf("paypal.com", "paypalobjects.com"),
        "netflix" to setOf("netflix.com"),
        "mercadolibre" to setOf("mercadolibre.com", "mercadolibre.com.co", "mercadolibre.com.mx", "mercadolibre.com.ar"),
        "binance" to setOf("binance.com"),
    )
    private val ACORTADORES = setOf(
        "bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly", "rebrand.ly", "ow.ly", "goo.su", "shorturl.at",
        "rb.gy", "t.ly", "s.id", "tiny.cc", "acortar.link", "n9.cl", "v.gd", "bl.ink", "short.gy", "qrco.de",
    )
    private val TERMINACIONES = setOf(
        "top", "xyz", "icu", "cyou", "click", "buzz", "sbs", "cfd", "rest", "quest", "bond", "monster", "tk", "ml",
        "ga", "cf", "gq", "zip", "mov", "lol", "vip", "win", "loan", "mobi",
    )
    private val SEGUNDOS = setOf("com", "gov", "org", "edu", "net", "mil", "co", "gob", "nom")
    private val PRESION = Regex(
        "bloquead|suspendid|embargo|cobro jur|ultimo aviso|urgente|verifi(que|ca|car) (su|tu)|actualice sus datos|" +
            "clave dinamica|ganaste|ganador|has sido seleccionad|premio|subsidio|bono de|paquete (retenido|en espera)|" +
            "no pudo ser entregado|puntos (por vencer|vencen)|transferencia pendiente|evite sanciones",
    )
    private val GOBIERNO = Regex("\\b(simit|dian|fotomulta|foto multa|comparendo|multa de transito|sisben|prosperidad social)")
    private val URL = Regex(
        "(?i)\\b(?:https?://|www\\.)[^\\s<>\"«»]+|\\b(?:[a-z0-9áéíóúñ-]+\\.)+(?:com|co|net|org|info|app|link|site|online|store|shop|live|me|ly|" +
            TERMINACIONES.joinToString("|") + ")\\b(?:/[^\\s<>\"«»]*)?",
    )

    fun buscar(texto: String): List<String> = URL.findAll(texto.take(10_000))
        .filter { it.range.first == 0 || texto[it.range.first - 1] != '@' }
        .map { it.value.trimEnd('.', ',', ')', ';', ':', '!', '?', ']', '\'', '*', '_') }.distinct().take(10).toList()

    fun revisar(texto: String): List<EnlaceRevisado> = buscar(texto).map { analizar(it, texto) }

    fun analizar(enlace: String, mensaje: String = enlace): EnlaceRevisado {
        val conProtocolo = if (enlace.contains("://")) enlace else "https://$enlace"
        // Un navegador trata «\\» como «/», así que se corta en cualquiera de los dos.
        val autoridad = conProtocolo.substringAfter("://").takeWhile { it !in "/?#\\" }
        val ruta = conProtocolo.substringAfter("://").drop(autoridad.length)
        val crudo = autoridad.substringAfterLast('@').substringBefore(':').trimEnd('.').lowercase()
        val host = try { IDN.toUnicode(crudo).lowercase() } catch (e: IllegalArgumentException) { crudo }
        val ascii = try { IDN.toASCII(host).lowercase() } catch (e: IllegalArgumentException) { host }
        val base = dominio(ascii)
        val h = mutableListOf<Hallazgo>()

        val oficial = ascii.endsWith(".gov.co") || MARCAS.values.any { base in it }
        val marca = if (oficial) null else imitada(host)
        if (marca != null) h += Hallazgo(
            "Se hace pasar por ${marca.first.replaceFirstChar { it.uppercase() }}",
            "La dirección real es «$base», que no es una de las oficiales que conozco" +
                (if (marca.second.isEmpty()) ": las del Gobierno terminan en .gov.co." else " (${marca.second.first()}).") +
                " No escribas claves ni datos.", 65,
        )
        val msj = plano(mensaje)
        if (!oficial && marca == null && GOBIERNO.containsMatchIn(msj)) h += Hallazgo(
            "Habla de multas o trámites, pero no lleva a una página oficial",
            "Las páginas del Gobierno terminan en .gov.co, y el SIMIT está en fcm.org.co. Entra tú escribiendo la dirección.", 45,
        )
        if (!oficial && PRESION.containsMatchIn(msj)) h += Hallazgo(
            "El mensaje mete presión u ofrece un premio",
            "Usa frases típicas de los engaños para que abras el enlace sin pensar.", 25,
        )
        if (autoridad.contains('@')) h += Hallazgo(
            "Esconde a dónde va",
            "Lo que está antes de la «@» es un adorno. En realidad abre «$base».", 60,
        )
        if (Regex("^(\\d{1,3}\\.){3}\\d{1,3}$").matches(ascii) || Regex("^(0x[0-9a-f]+|\\d{8,})$").matches(ascii) || autoridad.startsWith("["))
            h += Hallazgo("Usa números en vez de un nombre", "Las páginas serias tienen un nombre, no una dirección numérica.", 40)
        if (mezclaLetras(host)) h += Hallazgo(
            "Usa letras que imitan a otras",
            "Mezcla alfabetos distintos para parecerse a una página conocida.", 65,
        )
        if (Regex("(?i)\\.(apk|apks|xapk|apkm)([?#]|$)").containsMatchIn(ruta)) h += Hallazgo(
            "Descarga una app por fuera de la tienda",
            "Si lo abres, baja un instalador. Las empresas serias te mandan a Google Play.", 35,
        )
        val acortado = base in ACORTADORES
        if (acortado) h += Hallazgo(
            "Enlace acortado",
            "No deja ver a qué página lleva. Puedes averiguarlo aquí sin abrirla.", 25,
        )
        if (base.substringAfterLast('.') in TERMINACIONES) h += Hallazgo(
            "Terminación poco común",
            "«.${base.substringAfterLast('.')}» es barata y se usa mucho en engaños, aunque también hay páginas legítimas.", 15,
        )
        if (conProtocolo.startsWith("http://", ignoreCase = true)) h += Hallazgo(
            "Conexión sin cifrar", "Lo que escribas en esa página puede verse por el camino.", 10,
        )
        if (!oficial && ascii.count { it == '.' } - base.count { it == '.' } >= 3) h += Hallazgo(
            "Dirección demasiado larga", "Pone muchos nombres delante para que no veas el verdadero, que es «$base».", 15,
        )
        return EnlaceRevisado(conProtocolo, base, acortado, Informe.de(h))
    }

    /** El enlace exacto está en URLhaus, una base de enlaces que reparten malware. */
    fun confirmado(e: EnlaceRevisado) = e.copy(
        informe = Informe.de(
            e.informe.hallazgos, 1.0,
            listOf(Hallazgo("Está en una base de enlaces peligrosos", "URLhaus lo tiene registrado por repartir malware. No lo abras.", 100)),
        ),
    )

    fun esAcortador(url: String) = analizar(url).acortado

    /** Marca que aparece en la dirección, escrita bien o con cambios de letras. */
    private fun imitada(host: String): Pair<String, Set<String>>? {
        val partes = plano(host).split('.', '-', '_').filter { it.isNotEmpty() }
        val disfraz = partes.map { it.map { c -> CIFRAS[c] ?: c }.joinToString("") }
        val pegado = plano(host).replace("-", "")
        return MARCAS.entries.firstOrNull { (m, _) ->
            m in partes || m in disfraz ||
                (m.length >= 7 && (m in pegado || disfraz.any { m in it || (it.length >= 7 && distancia1(it, m)) })) ||
                // Las cortas solo al principio o al final de una palabra: «nequicolombia» sí, «meridiano» no.
                (m.length == 5 && disfraz.any { it.startsWith(m) || it.endsWith(m) })
        }?.toPair()
    }

    private val CIFRAS = mapOf('0' to 'o', '1' to 'l', '3' to 'e', '4' to 'a', '5' to 's')

    private fun dominio(host: String): String {
        val p = host.split('.')
        if (p.size <= 2 || p.all { it.toIntOrNull() != null }) return host
        val n = if (p.last().length == 2 && p[p.size - 2] in SEGUNDOS) 3 else 2
        return p.takeLast(n).joinToString(".")
    }

    /** Una sola letra cambiada, sobrante, faltante o dos vecinas volteadas. */
    private fun distancia1(a: String, b: String): Boolean {
        if (a == b) return true
        val i = a.zip(b).indexOfFirst { it.first != it.second }.let { if (it < 0) minOf(a.length, b.length) else it }
        return when (a.length - b.length) {
            0 -> a.drop(i + 1) == b.drop(i + 1) ||
                (i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a.drop(i + 2) == b.drop(i + 2))
            1 -> a.drop(i + 1) == b.drop(i)
            -1 -> a.drop(i) == b.drop(i + 1)
            else -> false
        }
    }

    private fun mezclaLetras(host: String) = host.split('.').any { parte ->
        parte.filter { it.isLetter() }.map { Character.UnicodeScript.of(it.code) }.toSet().size > 1
    }

    private fun plano(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()
}
