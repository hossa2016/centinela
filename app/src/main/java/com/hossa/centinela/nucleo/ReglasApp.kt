package com.hossa.centinela.nucleo

object ReglasApp {
    private const val P = "android.permission."
    private val SMS = setOf(P + "READ_SMS", P + "RECEIVE_SMS")
    private val ENVIAR_SMS = P + "SEND_SMS"
    private val ENCIMA = P + "SYSTEM_ALERT_WINDOW"
    private val INSTALAR = P + "REQUEST_INSTALL_PACKAGES"
    private val VER_APPS = P + "QUERY_ALL_PACKAGES"
    private val ARCHIVOS = setOf(
        P + "READ_MEDIA_IMAGES", P + "READ_EXTERNAL_STORAGE", P + "MANAGE_EXTERNAL_STORAGE", P + "READ_MEDIA_VIDEO",
    )
    private val ESPIA = listOf(
        setOf(P + "RECORD_AUDIO"),
        setOf(P + "ACCESS_BACKGROUND_LOCATION"),
        setOf(P + "READ_CALL_LOG"),
        setOf(P + "READ_CONTACTS"),
        SMS,
    )

    /** Marcas muy imitadas, con los identificadores de sus apps originales. */
    private val MARCAS = mapOf(
        "whatsapp" to setOf("com.whatsapp", "com.whatsapp.w4b"),
        "facebook" to setOf("com.facebook.katana", "com.facebook.lite"),
        "instagram" to setOf("com.instagram.android", "com.instagram.lite"),
        "telegram" to setOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram"),
        "google play" to setOf("com.android.vending", "com.google.android.gms"),
        "play store" to setOf("com.android.vending"),
        "play protect" to emptySet(),
        "chrome" to setOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary"),
    )
    private val DINERO = setOf(
        "nequi", "bancolombia", "daviplata", "davivienda", "davibank", "bbva", "banco de bogota", "banco popular",
        "av villas", "scotiabank", "colpatria", "nubank", "lulo bank", "movii", "banco agrario",
        "banco caja social", "itau", "banco falabella", "bancoomeva", "serfinanza", "global66", "pibank", "tpaga", "transfiya", "banco w", "paypal", "binance", "mercado pago", "banco bogota", "banco de occidente", "rappipay", "bre-b",
    )
    private val DINERO_EXACTO = setOf("bold", "addi", "pse", "uala", "nu", "dale!", "dale", "nu colombia", "nu cuenta", "nu bank")
    private val ENTIDADES = setOf("simit", "dian", "sisben", "runt", "fiscalia", "policia nacional", "colpensiones", "registraduria", "renta ciudadana", "prosperidad social", "migracion colombia", "multas de transito")

    /** Firma de WhatsApp, en SHA-256 y SHA-1. */
    private val FIRMA_WHATSAPP = setOf(
        "3987d043d10aefaf5a8710b3671418fe57e0e19b653c9df82558feb5ffce5d44", "38A0F7D505FE18FEC64FBF343ECAAAF310DBD799",
    )
    private val CIFRAS = mapOf('0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's')
    /** Palabras que aparecen dentro de otras: «monochrome». */
    private val SOLO_PALABRA = setOf("chrome", "colpatria", "movii", "tpaga", "banco w")
    private val REMOTAS = listOf(
        "com.anydesk.", "com.teamviewer.", "com.carriez.flutter_hbb", "com.sand.airdroid", "com.sand.airmirror",
        "com.logmein.rescuemobile", "com.splashtop.streamer", "com.zoho.assist", "com.rsupport.",
    )
    private val CARNADA = Regex(
        "^(factura|actualizacion|actualizar|update|invitacion|citacion|comparendo|multa|fotomulta|comprobante|" +
            "notificacion judicial|proteccion (de )?tarjeta|mi tarjeta|soporte tecnico|seguridad bancaria)\\b",
    )
    private val CREDITO = Regex("\\b(credi(to|tos|ya|facil|rapido|plata|cash)?\\b|(presta|presti|prestamo|prestamos)|plata\\b|efectivo\\b|cash\\b|loans?\\b(?! calc)|dinero (rapido|ya|facil)|lana rapida|rapicredit|ultracredito|flash ?peso|solventa\\b|money ?man\\b)")

    fun conocidos(espia: String?, malware: String?, instalada: Boolean = true): List<Hallazgo> = listOfNotNull(
        espia?.let {
            Hallazgo(
                "App de espionaje conocida",
                "Coincide con «$it», de una lista pública de apps que sirven para vigilar a otra persona. " +
                    if (instalada) "Puede ser legítima si tú la instalaste, por ejemplo como control parental."
                    else "No la abras ni la instales, y borra el archivo.", 90,
            )
        },
        malware?.let {
            Hallazgo(
                "Está en una base de malware",
                "Este archivo exacto aparece en MalwareBazaar" + (if (it.isBlank()) "." else " como «$it».") + " No lo abras y bórralo.", 100,
            )
        },
    )

    /** Factor de rebaja: una tienda ya revisó la app y muchas necesitan estos permisos. */
    fun factor(f: FichaApp) = when {
        f.deFabrica -> 0.4
        !f.deTienda -> 1.0
        f.accesibilidadActiva || f.administrador -> 0.4
        else -> 0.2
    }

    fun evaluar(f: FichaApp): Informe {
        val fijos = conocidos(f.espia, f.malware, f.instalada)
        // Las apps de fábrica tienen permisos amplios por diseño: solo se mira quién controla el teléfono.
        if (f.deFabrica) return Informe.de(control(f), factor(f), fijos)
        val h = mutableListOf<Hallazgo>()
        val nombre = Textos.latino(f.nombre).trim()
        val verbo = if (f.instalada) "Puede" else "Si la instalas y aceptas sus permisos, podrá"

        fun tiene(permisos: Set<String>) =
            if (f.instalada) permisos.any { it in f.concedidos } else permisos.any { it in f.pedidos }

        if (!f.deTienda) identidad(f, nombre, h)

        h += control(f)
        val sms = tiene(SMS)
        val encima = ENCIMA in f.pedidos
        if (!f.deTienda) {
            if (f.declaraAccesibilidad && !f.accesibilidadActiva) h += Hallazgo(
                "Podría pedir el control de tu pantalla",
                "Está preparada para pedirte accesibilidad, el permiso que más usan los troyanos bancarios. " +
                    "No lo actives si no sabes para qué lo necesita.", 25,
            )
            if (f.declaraAdministrador && !f.administrador) h += Hallazgo(
                "Podría pedir ser administradora",
                "Si se lo permites, no se dejará desinstalar hasta que le quites ese permiso.", 10,
            )
            if (f.declaraNotificaciones && !f.leeNotificaciones) h += Hallazgo(
                "Podría pedir leer tus notificaciones",
                "Ahí llegan tus chats y los códigos de verificación.", 10,
            )
            if (INSTALAR in f.pedidos && VER_APPS in f.pedidos) h += Hallazgo(
                "Se comporta como un instalador oculto",
                "Pide ver todas tus apps e instalar otras. Así llega mucho malware: primero una app que parece normal " +
                    "y después la peligrosa.", 20,
            )
            if (INSTALAR in f.pedidos && f.declaraVpn) h += Hallazgo(
                "Puede instalar apps y desviar tu internet",
                "Junta dos permisos que usan los instaladores trampa: crean una VPN para estorbar a Google Play Protect y luego instalan la app " +
                    "peligrosa. Algunos bloqueadores de anuncios también los piden.", 20,
            )
            if (f.instaladorDentro) h += Hallazgo(
                "Trae otra app escondida",
                "Entre sus archivos hay otro instalador. Así entra mucho malware: primero una app que parece normal y después la peligrosa.", 25,
            )
            if (!f.emulaTarjeta && P + "NFC" in f.pedidos && Regex("\\b(tarjetas?|datafono|pagos?|cartao|cartoes|cards?|pay|nfc|banco|protec[a-z]*)\\b").containsMatchIn(nombre)) h += Hallazgo(
                "Podría leer tu tarjeta",
                "Se llama como una app de pagos y usa el NFC. Hay estafas que piden acercar tu tarjeta al celular: no lo hagas.", 25,
            )
            if (f.emulaTarjeta) h += Hallazgo(
                "Puede hacerse pasar por una tarjeta",
                "Usa el NFC para imitar una tarjeta sin contacto. Hay estafas que piden acercar tu tarjeta al celular " +
                    "para copiarla: no lo hagas.", 40,
            )
        }
        if (sms) h += Hallazgo(
            "Lee tus SMS",
            "$verbo leer tus mensajes, incluidos los códigos que manda tu banco.", 20,
        )
        if (sms && encima) h += Hallazgo(
            "Combinación típica de robo bancario",
            "Junta lectura de SMS con dibujar encima de otras apps: así se muestra una pantalla falsa del banco " +
                "y se captura el código de seguridad.", 25, pleno = f.accesibilidadActiva,
        )
        if (f.accesibilidadActiva && encima && !f.deTienda) h += Hallazgo(
            "Puede taparte la pantalla y manejarla",
            "Con esos dos permisos juntos, los troyanos bancarios ponen una pantalla falsa encima del banco y tocan por ti.", 15, pleno = true,
        )
        if (tiene(setOf(ENVIAR_SMS))) h += Hallazgo(
            "Envía SMS", "$verbo mandar mensajes desde tu línea, lo que puede costarte dinero.", 10,
        )
        val espia = ESPIA.count { tiene(it) }
        if (espia >= 4) h += Hallazgo(
            "Acceso propio de una app espía",
            "$verbo acceder a la vez a varios datos íntimos: micrófono, ubicación en segundo plano, " +
                "llamadas, contactos o SMS.", 30,
        )
        if (REMOTAS.any { f.paquete.startsWith(it) }) h += Hallazgo(
            "Permite manejar tu teléfono a distancia",
            "Es una app de soporte remoto legítima, pero es la favorita de las estafas por teléfono. " +
                "Si alguien te llamó y te pidió instalarla, cuelga y desinstálala.", 30, pleno = true,
        )
        val extras = listOf(
            ARCHIVOS, SMS, setOf(P + "READ_CALL_LOG"), setOf(P + "ACCESS_FINE_LOCATION", P + "ACCESS_COARSE_LOCATION"),
        ).count { grupo -> grupo.any { it in f.pedidos } }
        val pideDatos = P + "READ_CONTACTS" in f.pedidos && extras >= 2
        if (pideDatos && CREDITO.containsMatchIn(nombre)) h += Hallazgo(
            "Se parece a una app de préstamos extorsivos",
            "Ofrece dinero y pide tus contactos y otros datos personales. Las apps «gota a gota» los usan para " +
                "amenazar a tus conocidos. Desconfía si te los exige para prestarte.", 45, pleno = true,
        )
        if (encima) h += Hallazgo(
            "Pide dibujar encima de otras apps",
            "Muchas apps lo usan para burbujas o ventanas flotantes, pero también sirve para tapar otra app " +
                "con una pantalla falsa.", 3,
        )
        if (INSTALAR in f.pedidos) h += Hallazgo(
            "Pide instalar otras apps",
            "Podría proponerte instalar más programas. Android siempre te pedirá confirmar.", 5,
        )
        if (f.tieneIcono == false && !f.deTienda) {
            h += Hallazgo(
                "No aparece en tu lista de apps",
                "No tiene ícono para abrirla. Hay complementos legítimos así, pero el malware también se esconde de esa forma.", 25,
            )
            if (espia >= 2) h += Hallazgo(
                "Está escondida y puede vigilarte",
                "No muestra ícono y tiene acceso a datos íntimos como el micrófono o tu ubicación.", 30,
            )
        }
        if (f.targetSdk < 23) h += Hallazgo(
            "Hecha para un Android muy viejo",
            "Con ese truco recibe sus permisos sin preguntarte uno por uno.", 25,
        )
        if (f.depurable && !f.deTienda) h += Hallazgo(
            "Es una versión de prueba",
            "Está compilada para desarrollo y queda menos protegida. Es normal en apps que tú mismo compilas.", 5,
        )
        return Informe.de(h, factor(f), fijos)
    }

    /** ¿Es quien dice ser? Solo tiene sentido en apps que no vienen de una tienda. */
    private fun identidad(f: FichaApp, nombre: String, h: MutableList<Hallazgo>) {
        // «NequiApp», «GBWhatsApp», «Davi Plata» y «Bancol0mbia» también cuentan.
        val pegado = nombre.map { CIFRAS[it] ?: it }.filter { it.isLetterOrDigit() }.joinToString("")
        fun nombra(marca: String): Boolean {
            val junta = marca.filter { it.isLetterOrDigit() }
            return Regex("(^|[^a-z0-9])" + Regex.escape(marca) + "($|[^a-z0-9])").containsMatchIn(nombre) ||
                (junta.length >= 5 && marca !in SOLO_PALABRA && junta in pegado)
        }
        val marca = MARCAS.entries.firstOrNull { nombra(it.key) }
        // «Stickers para WhatsApp» habla de la marca, no se hace pasar por ella.
        val complemento = Regex("\\b(para|for)\\s+(tu\\s+)?${Regex.escape(marca?.key ?: "-")}").containsMatchIn(nombre) &&
            marca?.key !in setOf("play protect", "google play", "play store")
        when {
            marca != null && f.paquete !in marca.value && !complemento -> h += Hallazgo(
                "Usa el nombre de otra app",
                "Se llama «${Textos.visible(f.nombre)}», pero su identificador (${f.paquete}) no es el de la app original. " +
                    "Puede ser una copia falsa o una versión modificada.", 60,
            )
            f.paquete == "com.whatsapp" && f.firma.isNotEmpty() &&
                f.firma !in FIRMA_WHATSAPP && f.certificados.none { it in FIRMA_WHATSAPP } -> h += Hallazgo(
                "WhatsApp modificado",
                "Dice ser WhatsApp, pero no lo firmó WhatsApp. Quien lo modificó podría leer tus chats.", 60,
            )
            nombre in DINERO_EXACTO || DINERO.any { nombra(it) } -> h += Hallazgo(
                "App de dinero instalada por fuera de una tienda",
                "Se llama «${Textos.visible(f.nombre)}» y no viene de Google Play. No escribas tu clave: " +
                    "bórrala e instálala desde la tienda.", 60,
            )
            ENTIDADES.any { nombra(it) } -> h += Hallazgo(
                "Dice ser de una entidad oficial",
                "Usa el nombre de una entidad pública, pero no viene de Google Play. Las entidades no mandan apps por chat.", 55,
            )
            CARNADA.containsMatchIn(nombre) -> h += Hallazgo(
                "Se presenta como un documento o una actualización",
                "Una factura, una citación o una actualización no llegan como una app aparte. Es una carnada muy común.", 30,
            )
        }
        if (f.instalada) h += Hallazgo(
            "No viene de una tienda",
            "Se instaló desde un archivo o no se sabe de dónde salió. Si tú la instalaste y confías en ella, " +
                "esto solo no es un problema.", 10,
        )
    }

    private fun control(f: FichaApp): List<Hallazgo> = buildList {
        if (f.accesibilidadActiva) add(Hallazgo(
            "Puede ver y manejar tu pantalla",
            "Tiene activo el permiso de accesibilidad: lee lo que aparece en pantalla y puede tocar botones por ti. " +
                "Es el permiso que más usan los troyanos bancarios.", 45,
        ))
        if (f.administrador) add(Hallazgo(
            "Es administradora del teléfono",
            "Puede bloquear la pantalla y no se deja desinstalar hasta que le quites ese permiso.", 20,
        ))
        if (f.leeNotificaciones) add(Hallazgo(
            "Lee tus notificaciones",
            "Ve todo lo que te llega: chats, correos y códigos de verificación.", 15,
        ))
    }
}
