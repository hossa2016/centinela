package com.hossa.centinela.nucleo

import java.text.Normalizer

object ReglasApp {
    private const val P = "android.permission."
    private val SMS = setOf(P + "READ_SMS", P + "RECEIVE_SMS")
    private val ENVIAR_SMS = P + "SEND_SMS"
    private val ENCIMA = P + "SYSTEM_ALERT_WINDOW"
    private val INSTALAR = P + "REQUEST_INSTALL_PACKAGES"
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
        "whatsapp business" to setOf("com.whatsapp.w4b"),
        "facebook" to setOf("com.facebook.katana"),
        "instagram" to setOf("com.instagram.android"),
        "telegram" to setOf("org.telegram.messenger", "org.telegram.messenger.web"),
        "google play" to setOf("com.android.vending"),
        "google play store" to setOf("com.android.vending"),
        "chrome" to setOf("com.android.chrome"),
    )
    private val BANCOS = setOf(
        "nequi", "bancolombia", "mi bancolombia", "daviplata", "davivienda", "bbva", "bbva colombia",
        "banco de bogota", "banco popular", "av villas", "scotiabank colpatria", "nu", "nubank",
        "lulo bank", "dale!", "movii", "banco agrario", "banco caja social", "paypal", "binance",
    )

    fun conocidos(espia: String?, malware: String?): List<Hallazgo> = listOfNotNull(
        espia?.let {
            Hallazgo(
                "App de espionaje conocida",
                "Coincide con «$it», de una lista pública de apps que se instalan para vigilar a otra persona. " +
                    "Si crees que alguien te controla, ten en cuenta que quitarla puede avisarle: busca apoyo primero.", 90,
            )
        },
        malware?.let {
            Hallazgo(
                "Está en una base de malware",
                "Este archivo exacto aparece en MalwareBazaar" + (if (it.isBlank()) "." else " como «$it».") + " No lo abras y bórralo.", 100,
            )
        },
    )

    fun evaluar(f: FichaApp): Informe {
        val fijos = conocidos(f.espia, f.malware)
        // Las apps de fábrica tienen permisos amplios por diseño: solo se mira quién controla el teléfono.
        if (f.deFabrica) return Informe.de(control(f), 0.4, fijos)
        val h = mutableListOf<Hallazgo>()
        val nombre = simple(f.nombre)
        val verbo = if (f.instalada) "Puede" else "Si la instalas y aceptas sus permisos, podrá"

        fun tiene(permisos: Set<String>) =
            if (f.instalada) permisos.any { it in f.concedidos } else permisos.any { it in f.pedidos }

        if (!f.deTienda) {
            MARCAS[nombre]?.let { originales ->
                if (f.paquete !in originales) h += Hallazgo(
                    "Usa el nombre de otra app",
                    "Se llama «${f.nombre}», pero su identificador (${f.paquete}) no es el de la app original. " +
                        "Puede ser una copia falsa o una versión modificada.", 60,
                )
            }
            if (nombre in BANCOS) h += Hallazgo(
                "App de dinero instalada por fuera de una tienda",
                "Se llama «${f.nombre}» y no viene de Google Play. No escribas tu clave: " +
                    "bórrala e instálala desde la tienda.", 60,
            )
            if (f.instalada) h += Hallazgo(
                "No viene de una tienda",
                "Se instaló desde un archivo o no se sabe de dónde salió. Si tú la instalaste y confías en ella, " +
                    "esto solo no es un problema.", 10,
            )
        }

        h += control(f)
        if (!f.accesibilidadActiva && f.declaraAccesibilidad && ENCIMA in f.pedidos) h += Hallazgo(
            "Podría pedir el control de tu pantalla",
            "Está preparada para pedirte accesibilidad y para dibujar encima de otras apps. " +
                "No actives accesibilidad si no sabes para qué la necesita.", 20,
        )

        val sms = tiene(SMS)
        if (sms) h += Hallazgo(
            "Lee tus SMS",
            "$verbo leer tus mensajes, incluidos los códigos que manda tu banco.", 20,
        )
        if (sms && ENCIMA in f.pedidos) h += Hallazgo(
            "Combinación típica de robo bancario",
            "Junta lectura de SMS con dibujar encima de otras apps: así se muestra una pantalla falsa del banco " +
                "y se captura el código de seguridad.", 25,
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
        if (ENCIMA in f.pedidos) h += Hallazgo(
            "Pide dibujar encima de otras apps",
            "Muchas apps lo usan para burbujas o ventanas flotantes, pero también sirve para tapar otra app " +
                "con una pantalla falsa.", 5,
        )
        if (INSTALAR in f.pedidos) h += Hallazgo(
            "Pide instalar otras apps",
            "Podría proponerte instalar más programas. Android siempre te pedirá confirmar.", 5,
        )
        if (f.tieneIcono == false && !f.deTienda) h += Hallazgo(
            "No aparece en tu lista de apps",
            "No tiene ícono para abrirla. Hay complementos legítimos así, pero el malware también se esconde de esa forma.", 25,
        )
        if (f.targetSdk < 23) h += Hallazgo(
            "Hecha para un Android muy viejo",
            "Con ese truco recibe sus permisos sin preguntarte uno por uno.", 25,
        )
        if (f.depurable && !f.deTienda) h += Hallazgo(
            "Es una versión de prueba",
            "Está compilada para desarrollo y queda menos protegida. Es normal en apps que tú mismo compilas.", 5,
        )
        // Una tienda ya revisó la app y muchas necesitan estos permisos: pesa menos, pero se muestra igual.
        return Informe.de(h, if (f.deTienda) 0.4 else 1.0, fijos)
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

    private fun simple(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("[\\p{M}\\p{Cf}]"), "").trim().lowercase()
}
