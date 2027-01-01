package com.hossa.centinela.nucleo

import java.net.IDN

data class EnlaceRevisado(val url: String, val sitio: String, val acortado: Boolean, val informe: Informe)

object ReglasEnlace {
    /** Marca y los dominios desde los que sí escribe. */
    private val MARCAS = mapOf(
        "nequi" to setOf("nequi.com.co", "nequi.com"),
        "bancolombia" to setOf(
            "bancolombia.com", "bancolombia.com.co", "grupobancolombia.com", "fundacionbancolombia.org", "transaccionesbancolombia.com", "bancol.co",
        ),
        "daviplata" to setOf("daviplata.com"),
        "davivienda" to setOf("davivienda.com"),
        "davibank" to setOf("davibank.com"),
        "bancodebogota" to setOf("bancodebogota.com", "bancodebogota.co", "bancodebogota.com.co"),
        "bancobogota" to setOf("bancodebogota.com", "bancodebogota.co"),
        "bancopopular" to setOf("bancopopular.com.co"),
        "bancocajasocial" to setOf("bancocajasocial.com"),
        "bancoagrario" to setOf("bancoagrario.gov.co"),
        "bancocolombia" to setOf("bancolombia.com"),
        "avvillas" to setOf("avvillas.com.co"),
        "bbva" to setOf("bbva.com", "bbva.com.co", "bbva.es", "bbva.mx", "bbva.pe", "bbvanet.com.co", "bbvaresearch.com"),
        "scotiabank" to setOf("scotiabank.com", "scotiabank.com.mx", "scotiabank.com.pe", "scotiabankcolpatria.com"),
        "nubank" to setOf("nubank.com.br", "nu.com.co"),
        "simit" to setOf("simit.org.co", "fcm.org.co"),
        "dian" to emptySet(),
        "servientrega" to setOf("servientrega.com"),
        "interrapidisimo" to setOf("interrapidisimo.com"),
        "coordinadora" to setOf("coordinadora.com"),
        "whatsapp" to setOf("whatsapp.com", "whatsapp.net", "whatsappbusiness.com"),
        "facebook" to setOf("facebook.com", "facebook.net", "fbcdn.net", "facebookmail.com"),
        "instagram" to setOf("instagram.com", "cdninstagram.com", "fbcdn.net"),
        "paypal" to setOf("paypal.com", "paypal.me", "paypalobjects.com", "paypal-community.com"),
        "netflix" to setOf("netflix.com", "netflix.net", "nflxext.com"),
        "mercadolibre" to setOf(
            "mercadolibre.com", "mercadolibre.com.co", "mercadolibre.com.mx", "mercadolibre.com.ar", "mercadolibre.cl",
            "mercadolibre.com.pe", "mercadolibre.com.ec", "mercadolibre.com.ve", "mercadolibre.com.uy",
        ),
        "mercadopago" to setOf("mercadopago.com", "mercadopago.com.co", "mercadopago.com.mx", "mercadopago.com.ar", "mercadopago.cl"),
        "falabella" to setOf("falabella.com", "falabella.com.co", "bancofalabella.com.co"),
        "binance" to setOf("binance.com"),
        "bancodeoccidente" to setOf("bancodeoccidente.com.co"),
        "colpatria" to setOf("scotiabankcolpatria.com", "davibank.com"),
        "lulobank" to setOf("lulobank.com"),
        "avianca" to setOf("avianca.com"),
        "ecopetrol" to setOf("ecopetrol.com.co"),
        "registraduria" to emptySet(),
        "ramajudicial" to emptySet(),
        "icloud" to setOf("icloud.com"),
    )
    /** Marcas que tienen página propia en cada país: «marca.com.pe» no es una imitación. */
    private val INTERNACIONALES = setOf(
        "bbva", "scotiabank", "paypal", "mercadolibre", "mercadopago", "claro", "movistar", "tigo", "rappi", "falabella",
        "netflix", "amazon", "google", "dhl", "avianca",
    )
    /** Palabras corrientes que también son marcas: solo cuentan como palabra completa y pesan menos. */
    private val COMUNES = mapOf(
        "claro" to setOf("claro.com.co", "claro.com"),
        "tigo" to setOf("tigo.com.co", "tigo.com"),
        "exito" to setOf("exito.com"),
        "pse" to setOf("pse.com.co"),
        "movistar" to setOf("movistar.com.co", "movistar.co", "movistar.com", "movistar.es"),
        "rappi" to setOf("rappi.com.co", "rappi.com", "rappi.app.link"),
        "runt" to emptySet(),
        "sisben" to emptySet(),
        "472" to setOf("4-72.com.co", "472.com.co"),
        "deprisa" to setOf("deprisa.com"),
        "amazon" to setOf("amazon.com", "amazonaws.com"),
        "google" to setOf("google.com", "googleapis.com", "googleusercontent.com", "google.dev"),
        "dhl" to setOf("dhl.com"),
        "enel" to setOf("enel.com.co", "enel.com"),
        "epm" to setOf("epm.com.co"),
    )
    private val OFICIALES = (MARCAS.values + COMUNES.values).flatten().toSet()
    /** Lo que suele ir pegado a una marca en una dirección falsa: «claropagos», «tigocolombia». */
    private val PEGADAS = Regex("(pagos?|colombia|recargas?|promo(ciones)?|puntos|facturas?|ofertas?|bonos?|clientes?|enlinea|virtual|soporte|envios?)")
    /** Palabras reales que quedan a una letra de una marca. */
    private val PARECIDAS_BUENAS = setOf("finance", "balance")
    private val ACORTADORES = setOf(
        "bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly", "rebrand.ly", "ow.ly", "goo.su", "shorturl.at",
        "rb.gy", "t.ly", "s.id", "tiny.cc", "acortar.link", "n9.cl", "v.gd", "bl.ink", "short.gy", "qrco.de",
        "shorturl.asia",
    )
    /** Sitios donde cualquiera publica una página gratis: el dominio no dice quién la hizo. */
    private val ALOJAMIENTOS = listOf(
        "sites.google.com", "forms.gle", "docs.google.com", "pages.dev", "workers.dev", "web.app", "firebaseapp.com",
        "github.io", "vercel.app", "netlify.app", "weebly.com", "wixsite.com", "blogspot.com", "wordpress.com",
        "glitch.me", "godaddysites.com", "webcindario.com", "000webhostapp.com", "r2.dev",
    )
    private val PRENSA = setOf(
        "eltiempo.com", "elespectador.com", "infobae.com", "portafolio.co", "semana.com", "caracol.com.co", "bluradio.com",
        "noticiascaracol.com", "noticiasrcn.com", "rcnradio.com", "elcolombiano.com", "elheraldo.co", "elpais.com.co",
        "vanguardia.com", "larepublica.co", "pulzo.com", "wradio.com.co", "lafm.com.co", "eluniversal.com.co",
        "publimetro.co", "asuntoslegales.com.co", "valoraanalitik.com", "colombiacheck.com",
        "wikipedia.org",
    )
    /** Sitios serios donde cualquiera publica: sirven de fachada, así que el mensaje sí cuenta. */
    private val PLATAFORMAS = setOf(
        "google.com", "goo.gl", "facebook.com", "instagram.com", "x.com", "twitter.com", "tiktok.com", "youtube.com", "youtu.be",
        "dropbox.com", "wetransfer.com", "mediafire.com", "onedrive.live.com", "1drv.ms", "t.me", "telegram.me", "wa.me", "forms.gle",
    )
    /** Quien firma el mensaje y las páginas desde las que sí escribe. */
    private val REMITENTES = MARCAS + COMUNES + mapOf(
        "bancodebogota" to setOf("bancodebogota.com", "bancodebogota.co"),
        "policianacional" to emptySet(), "policia" to emptySet(), "fiscalia" to emptySet(), "colpensiones" to emptySet(),
        "secretariademovilidad" to emptySet(), "movilidad" to emptySet(), "juzgado" to emptySet(), "icbf" to emptySet(),
        "prosperidadsocial" to emptySet(), "vanti" to setOf("grupovanti.com", "vanti.com.co"), "wom" to setOf("wom.co"),
        "disney" to setOf("disneyplus.com", "disney.com"), "spotify" to setOf("spotify.com"), "apple" to setOf("apple.com", "icloud.com"),
        "microsoft" to setOf("microsoft.com", "live.com", "office.com"), "fedex" to setOf("fedex.com"), "envia" to setOf("envia.co"),
    )
    private val TERMINACIONES = setOf(
        "top", "xyz", "icu", "cyou", "click", "buzz", "sbs", "cfd", "rest", "quest", "bond", "monster", "tk", "ml",
        "ga", "cf", "gq", "zip", "mov", "lol", "vip", "win", "loan", "mobi", "site", "online", "live", "shop", "store",
        "support", "help", "lat", "digital", "world", "fun", "space", "website",
    )
    private val SEGUNDOS = setOf("com", "gov", "org", "edu", "net", "mil", "co", "gob", "nom")
    private val PRESION = listOf(
        "\\b(bloquead[oa]|suspendid[oa]|inhabilitad[oa])\\b", "\\b(embargo|cobro jur|proceso penal)", "\\bultimo aviso\\b",
        "\\burgente\\b", "\\bverifi(que|ca|car) (su|tu)\\b", "\\bactuali(ce|za) (sus|tus|su|tu) (datos|pago|informacion)\\b",
        "\\bclave dinamica\\b", "\\b(ganaste|ganador|has sido seleccionad[oa])\\b", "\\bpremio\\b", "\\bsubsidio\\b",
        "\\bbono de\\b", "\\bpuntos (por vencer|vencen)\\b", "\\btransferencia pendiente\\b", "\\bevite sanciones\\b",
        "\\bvence hoy\\b", "\\bsaldo a favor\\b", "\\bpor (tu|nuestro) aniversario\\b",
    ).map(::Regex)
    internal val GOBIERNO = Regex(
        "\\b(simit|dian|fotomultas?|foto multas?|comparendos?|multas? de transito|infraccion(es)? de transito|sisben|" +
            "prosperidad social|renta ciudadana|mi casa ya|familias en accion|ingreso solidario|fiscalia|colpensiones|runt)\\b",
    )
    private val NOMBRADA = Regex(
        "\\b(nequi|bancolombia|daviplata|davivienda|davibank|bbva|banco de bogota|servientrega|interrapidisimo|" +
            "coordinadora|netflix|claro|movistar|tigo|falabella|mercado ?libre|mercado ?pago|paypal|whatsapp)\\b",
    )
    /** Habla de algo tuyo: así se distingue «su cuenta fue bloqueada» de «págame por Nequi». */
    internal val TUYO = Regex(
        "\\b(su|tu|sus|tus)\\s+([a-z]+\\s+){0,2}(cuentas?|facturas?|claves?|pedido|saldo|compra|linea|servicio|tarjetas?|datos|pagos?|" +
            "paquete|envio|dinero|plata|usuario|perfil|suscripcion|afiliacion|whatsapp|token|cupo|credito|identidad|ingreso)\\b",
    )
    private val PIDE = Regex(
        "\\b(ingres[ae]|activ[ae]|activala|actuali[cz][ae]|pag[au]e?|verifi(ca|que)|valid[ae]|consult[ae]|vence|cancel[ae]|descarg(a|ue)|renueva|renueve|apel[ae]|acept[ae]|" +
            "reclam[ae]|confirm[ae]|desbloque[ae]|registramos|registrate|registrese|inscrib[ae]te|solicit[ae])\\b",
    )
    private val ENVIO = Regex(
        "\\b(paquete|envio|pedido|encomienda)\\b.{0,60}\\b(retenido|detenido|aduana|en espera|no pudo ser entregado|direccion incorrecta)\\b",
    )
    internal val TRABAJO = Regex("\\b(gana|ganas|ganar)\\b.{0,20}\\d.{0,25}\\b(diarios?|al dia|por dia)\\b|\\bdando (me gusta|like)|" +
            "\\bhoja de vida\\b.{0,30}\\baprobada|\\d.{0,12}\\bpor hora\\b.{0,40}\\b(telegram|whatsapp|escrib)")
    internal val REGALO = Regex(
        "\\bregal(a|an|amos|ando)\\b.{0,30}\\b(bonos?|mercados?|tarjetas?|tiquetes?|celulares?|dinero)\\b|\\bcompart(e|a)lo con \\d+|" +
            "\\bcredito\\b.{0,15}\\b(pre)?aprobado\\b",
    )
    internal val FAMILIAR = Regex(
        "\\b(numero nuevo|nuevo numero|cambie de numero|se me (dano|perdio|cayo) el (celular|telefono))\\b",
    )
    private const val ETIQUETA = "[a-z0-9áéíóúñìа-яіѕјӏı-]"
    private val URL = Regex(
        "(?i)\\b(?:https?://|www\\.)[^\\s<>\"«»]{1,2000}|\\b(?:$ETIQUETA{1,63}\\.){1,10}(?:com|co|net|org|info|app|link|me|ly|" +
            "dev|io|pro|page|cc|ru|cn|us|es|gl|gle|gd|gy|at|cl|mx|pe|asia|bio|biz|tv|club|life|center|today|email|cloud|tech|" + TERMINACIONES.joinToString("|") +
            ")(?![a-z0-9@])(?:[.-]$ETIQUETA{1,63}){0,10}(?:[/?#][^\\s<>\"«»]{0,2000})?",
    )

    fun buscar(texto: String): List<String> {
        val t = texto.take(10_000)
        return URL.findAll(t)
            .filter { it.range.first == 0 || t[it.range.first - 1] != '@' }
            .map { it.value.trimEnd('.', ',', ')', ';', ':', '!', '?', ']', '\'', '*', '_', '-') }.distinct().take(30).toList()
    }

    /** Del más peligroso al menos, para que uno malo no quede escondido entre muchos. */
    fun revisar(texto: String): List<EnlaceRevisado> =
        buscar(texto).map { analizar(it, texto) }.sortedByDescending { it.informe.puntaje }

    fun analizar(enlace: String, mensaje: String = enlace): EnlaceRevisado {
        val conProtocolo = if (enlace.contains("://")) enlace else "https://$enlace"
        // Un navegador trata «\» como «/», así que se corta en cualquiera de los dos.
        val autoridad = conProtocolo.substringAfter("://").takeWhile { it !in "/?#\\" }
        val ruta = conProtocolo.substringAfter("://").drop(autoridad.length)
        val crudo = autoridad.substringAfterLast('@').substringBefore(':').trimEnd('.').lowercase()
        val host = try { IDN.toUnicode(crudo).lowercase() } catch (e: IllegalArgumentException) { crudo }
        val ascii = try { IDN.toASCII(host).lowercase() } catch (e: IllegalArgumentException) { host }
        val base = dominio(ascii)

        // Google y otros envuelven el enlace real dentro del suyo.
        if ((base == "google.com" && ruta.startsWith("/url")) || (base == "facebook.com" && ruta.startsWith("/l.php")) ||
            (base == "youtube.com" && ruta.startsWith("/redirect"))
        ) {
            Regex("[?&](?:q|url|u)=([^&]+)").find(ruta)?.let { m ->
                val dentro = try { java.net.URLDecoder.decode(m.groupValues[1], "UTF-8") } catch (e: IllegalArgumentException) { "" }
                if (dentro.startsWith("http") && dentro.length < conProtocolo.length) return analizar(dentro, mensaje)
            }
        }

        if (base == "google.com" && ruta.startsWith("/amp/s/")) return analizar("https://" + ruta.removePrefix("/amp/s/"), mensaje)

        val h = mutableListOf<Hallazgo>()
        val alojamiento = ALOJAMIENTOS.firstOrNull { ascii == it || ascii.endsWith(".$it") }
        val alojado = alojamiento != null
        val oficial = ascii == "gov.co" || ascii.endsWith(".gov.co") || ((base in OFICIALES || ascii in OFICIALES) && !alojado && base !in PLATAFORMAS)
        val prensa = base in PRENSA && !alojado
        val plataforma = base in PLATAFORMAS && !alojado
        val conocido = oficial || prensa || plataforma
        val pais = if (conocido) null else dePais(base)
        // En «nequi.vercel.app» solo importa lo que puso quien hizo la página.
        val propio = if (alojamiento != null) host.removeSuffix(alojamiento).trimEnd('.') else host
        val marca = if (conocido || pais != null) null else imitada(propio)
        val comun = if (conocido || pais != null || marca != null) null else COMUNES.entries.firstOrNull { (m, _) -> usa(propio, m) }?.toPair()
        if (pais != null) h += Hallazgo(
            "No es la página de Colombia",
            "Parece la de ${pais.replaceFirstChar { it.uppercase() }} en otro país. Si te hablan de una cuenta colombiana, desconfía.", 15,
        )
        (marca ?: comun)?.let { (nombre, buenos) ->
            h += Hallazgo(
                (if (marca != null) "Se hace pasar por " else "Usa el nombre de ") + nombre.replaceFirstChar { it.uppercase() },
                "La dirección real es «$base», que no es una de las oficiales que conozco" +
                    (if (buenos.isEmpty()) ": las del Gobierno terminan en .gov.co." else " (${buenos.first()}).") +
                    " No escribas claves ni datos.", if (marca != null) 65 else 45,
            )
        }
        val msj = Textos.plano(mensaje)
        val soloTexto = msj.replace(Textos.plano(enlace), " ")
        val sospechaMarca = marca != null || comun != null
        val libre = !oficial && !prensa
        val firma = if (libre) remitente(mensaje.replace(enlace, " ")) else null
        // En Drive o Facebook también hay noticias y trámites: ahí hace falta que el mensaje hable de lo tuyo o firme como empresa.
        val pide = PIDE.containsMatchIn(soloTexto) || TUYO.containsMatchIn(soloTexto)
        if (libre && !sospechaMarca && firma != null && base !in firma.second &&
            !(plataforma && base.substringBefore('.') == firma.first)
        ) h += Hallazgo(
            "Dice ser de una empresa o entidad, pero el enlace no es suyo",
            "El mensaje viene firmado como «${Textos.visible(mensaje.replace(enlace, " ").trimStart().substringBefore(':'), 40)}», pero lleva a «$base», " +
                "que no es una dirección suya que yo conozca. Entra tú escribiendo la página oficial.", 45,
        ) else if (libre && !sospechaMarca) {
            if (GOBIERNO.containsMatchIn(soloTexto) && (!plataforma || pide)) h += Hallazgo(
                "Habla de multas o trámites, pero no lleva a una página oficial",
                "Las páginas del Gobierno terminan en .gov.co, y el SIMIT está en fcm.org.co. Entra tú escribiendo la dirección.", 45,
            ) else if (NOMBRADA.containsMatchIn(soloTexto) && TUYO.containsMatchIn(soloTexto) && pide &&
                !(plataforma && base.substringBefore('.') in soloTexto)
            ) h += Hallazgo(
                "Nombra una empresa, pero lleva a otra página",
                "El mensaje habla de una empresa conocida y te pide hacer algo, pero «$base» no es una dirección suya que yo conozca.", 40,
            )
            if (alojado || base.substringAfterLast('.') in TERMINACIONES) {
                val enRuta = Textos.latino(ruta).split(Regex("[^a-z0-9]+"))
                MARCAS.keys.firstOrNull { it in enRuta }?.let {
                    h += Hallazgo(
                        "Usa el nombre de ${it.replaceFirstChar { c -> c.uppercase() }} en una página ajena",
                        "Está en un sitio donde cualquiera puede publicar. La empresa no pone ahí sus páginas.", 45,
                    )
                }
            }
        }
        if (libre) {
            val presion = PRESION.count { it.containsMatchIn(soloTexto) }
            if (presion > 0) h += Hallazgo(
                "El mensaje mete presión u ofrece un premio",
                "Usa frases típicas de los engaños para que abras el enlace sin pensar.", if (presion > 1) 35 else 15,
            )
            if (ENVIO.containsMatchIn(soloTexto)) h += Hallazgo(
                "Historia típica del paquete retenido",
                "Es uno de los engaños más comunes. Antes de pagar algo, busca tu guía en la página oficial de la transportadora.", 40,
            )
        }
        if (!oficial && !prensa && REGALO.containsMatchIn(soloTexto)) h += Hallazgo(
            "Regalo o crédito demasiado fácil",
            "Prometen algo gratis o un crédito ya aprobado para que des tus datos, compartas la cadena o consignes primero.", 35,
        )
        if (TRABAJO.containsMatchIn(soloTexto)) h += Hallazgo(
            "Oferta de trabajo demasiado buena",
            "Prometer ganancias diarias por tareas fáciles es una estafa muy común: al final te piden consignar.", 40,
        )
        if (FAMILIAR.containsMatchIn(soloTexto)) h += Hallazgo(
            "Dice que cambió de número",
            "Así empieza el engaño del «familiar» que luego pide plata. Llama al número de siempre antes de responder.", 35,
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
        if (Regex("(?i)\\.(apk|apks|xapk|apkm)([?#&/]|$)").containsMatchIn(ruta) && base != "github.com") h += Hallazgo(
            "Descarga una app por fuera de la tienda",
            "Si lo abres, baja un instalador. Las empresas serias te mandan a Google Play.", 35,
        )
        val acortado = ascii in ACORTADORES || base in ACORTADORES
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
        if (libre && ascii.count { it == '.' } - base.count { it == '.' } >= 3) h += Hallazgo(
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

    private fun partes(host: String) = Textos.latino(host).split('.', '-', '_').filter { it.isNotEmpty() }

    /** Marca internacional con la terminación de un país: «bbva.com.ar», «scotiabank.cl». */
    private fun dePais(base: String): String? {
        val p = base.split('.')
        val bien = p.size in 2..3 && p.last().length == 2 && (p.size == 2 || p[1] in setOf("com", "co"))
        return p[0].takeIf { bien && it in INTERNACIONALES && base !in OFICIALES }
    }

    private fun usa(host: String, m: String): Boolean {
        val partes = partes(host)
        if (m == "472") return ("472" in partes || "4-72" in host) && base472(host)
        return m in partes || partes.any { it.startsWith(m) && PEGADAS.matches(it.removePrefix(m)) || it.endsWith(m) && PEGADAS.matches(it.removeSuffix(m)) }
    }

    private fun base472(host: String) = "4-72" in host || Regex("env|pag|colombia|guia|paquete|rastre").containsMatchIn(host)

    /** «Bancolombia:», «ENEL informa:», «Policía Nacional:» al comienzo del mensaje. */
    private fun remitente(mensaje: String): Pair<String, Set<String>>? {
        val inicio = Textos.latino(mensaje.trimStart().take(60))
        val corte = Regex("^([a-z0-9 .+&-]{2,40}?)\\s*(:|,? (le |te )?(informa|recuerda|notifica|avisa)\\b)").find(inicio) ?: return null
        val quien = corte.groupValues[1].filter { it.isLetterOrDigit() }
        return REMITENTES.entries.firstOrNull { (m, _) -> quien == m || (m.length >= 5 && quien.startsWith(m)) }?.toPair()
    }

    /** Marca que aparece en la dirección, escrita bien o con cambios de letras. */
    private fun imitada(host: String): Pair<String, Set<String>>? {
        val partes = partes(host)
        // El «1» se usa como «l» y también como «i».
        val disfraz = partes.flatMap { p -> listOf('l', 'i').map { uno -> p.map { c -> if (c == '1') uno else CIFRAS[c] ?: c }.joinToString("") } }
            .plus(partes).filterNot { it in PARECIDAS_BUENAS }
            // «rn» se ve como «m», «vv» como «w» y una i mayúscula como «l».
            .flatMap { listOf(it, it.replace("rn", "m").replace("vv", "w"), it.replace('i', 'l'), it.replace('l', 'i')) }.distinct()
        val pegado = Textos.latino(host).replace("-", "")
        return MARCAS.entries.firstOrNull { (m, _) ->
            m in disfraz ||
                (m.length >= 7 && (m in pegado || disfraz.any { m in it || (it.length >= 7 && distancia1(it, m)) })) ||
                // Las cortas solo al principio o al final de una palabra: «nequicolombia» sí, «meridiano» no.
                (m.length in 5..6 && disfraz.any { it.startsWith(m) || it.endsWith(m) }) ||
                (m == "bbva" && disfraz.any { it.startsWith(m) }) ||
                (m == "nequi" && disfraz.any { it.length == 5 && distancia1(it, m) })
        }?.toPair()
    }

    private val CIFRAS = mapOf('0' to 'o', '3' to 'e', '4' to 'a', '5' to 's')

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
}
