package com.hossa.centinela.nucleo

/** Revisa un mensaje completo, aunque no traiga enlaces: muchas estafas solo piden que llames, respondas o consignes. */
object ReglasMensaje {
    private const val PLATA = "(plata|platica|dinero|efectivo|\\$ ?\\d|\\d+ ?(mil|millon(es)?|lucas|pesos)\\b|\\d{1,3}(\\.\\d{3})+)"
    private const val TEL = "\\+?\\d[\\d ]{6,}"
    private val NEGADO = Regex("\\b(no|nunca|jamas|ni)\\b(\\s+[a-z]+){0,3}\\s*$")
    private val CODIGO = Regex(
        "\\b((me|nos) (lo |la )?(env|reenv|mand|pas|dict|compart|das?\\b|des\\b|dices|dig)[a-z]*|" +
            "(env|reenv|mand|pas|dict|compart)[a-z]*(me|nos|melo|noslo|mela)|deme|dame|digame|dime)\\b",
    )
    private val SECRETO = Regex("\\b(codigos?|clave|token|otp|pin|contrasena)\\b")
    private val INOCENTE = Regex("\\b(wi ?fi|internet|netflix|postal|descuento|promocional|producto|barras|qr|pedido|porton|edificio|referencia)\\b")
    private val LLEGO = Regex("\\b(te|le) (llego|va a llegar|llega|llegara|enviaron|enviamos)\\b|\\bpor error\\b|\\bdinamica\\b|\\banular\\b|\\bverificacion\\b")
    private val PIDE_PLATA = Regex(
        "\\b(prest[a-z]*|consign[a-z]*|transf(ier|er)[a-z]*|gir(a|e|ar|eme|ame)|envi[a-z]*|mand[a-z]*|colabor[a-z]*)\\b.{0,40}\\b$PLATA|\\bconsign(e|a|ar|ame|eme)\\b (ya|hoy|urgente)",
    )
    private val CONSIGNA = Regex("\\b(consign|transfier|transfer|gire|depos)[a-z]*\\b")
    private val PREMIO = Regex("\\b(ganaste|gano|ganador[a]?|(has|ha) sido (seleccionad|favorecid)[oa]|sorteo|premio)\\b")
    private val CONTACTA = Regex("\\b(llam|comuni|marqu|escrib|whatsapp)[a-z]*\\b.{0,30}$TEL")
    private val CAIDA = Regex("\\b(bloquead[oa]|suspendid[oa]|inhabilitad[oa]|cancelad[oa])\\b")
    private val GRUPO = Regex("\\b(comandante|aguilas negras|clan del golfo|guerrilla|autodefensas?|paramilitar(es)?|bloque [a-z]+|frente \\d+)\\b")
    private val VACUNA = Regex("\\b(vacuna|colabor[a-z]*|pag[a-z]*|atent[a-z]*|familia|consign[a-z]*|objetivo militar)\\b")
    private val AMENAZA = Regex("\\b(atentamos|atentaremos|objetivo militar|lo vamos a matar|te vamos a matar|le vamos a hacer dano)\\b")
    private val INTIMO = Regex("\\b(videos?|fotos?|imagenes)\\b.{0,25}\\b(intim[oa]s?|desnud[oa]s?|sexual(es)?)\\b|\\b(intim[oa]s?|desnud[oa]s?)\\b.{0,25}\\b(videos?|fotos?)\\b")
    private val PUBLICAR = Regex("\\b(public|difund|mand|envi|compart|contactos|pag)[a-z]*\\b")
    private val INVERSION = Regex("\\b(duplic|triplic|multiplic)[a-z]* (tu|su) (dinero|plata|inversion)\\b|\\b(inviert|deposit|inversion)[a-z]*\\b.{0,60}\\b(recib|gan|retir|garantizad|rentab)[a-z]*\\b")
    private val RAPIDO = Regex("\\b\\d+ (horas?|dias?|minutos?)\\b|\\bgarantizad[oa]\\b|\\bseguro\\b|\\bcripto|\\bbitcoin\\b|\\bdiari[oa]s?\\b")
    private val REMOTO = Regex("\\b(any ?desk|team ?viewer|rust ?desk|quick ?support|ultraviewer|airdroid)\\b")
    private val CREDITO = Regex("\\b(credito|prestamo)\\b.{0,60}\\b(sin codeudor|reportados?|sin papeleo|sin estudio|inmediato)\\b")
    private val DETENIDO = Regex(
        "\\b(familiar|hijo|hija|sobrino|nieto|hermano|esposo)\\b.{0,40}\\b(detenid[oa]|capturad[oa]|accidente|judicializ[a-z]*|preso)\\b|\\bno judicializar",
    )

    fun revisar(texto: String): Informe {
        val t = Textos.latino(texto.take(10_000)).replace(Regex("\\s+"), " ")
        val h = mutableListOf<Hallazgo>()
        // El peor enlace aporta sus motivos; sumar todos inflaría un mensaje con muchos enlaces normales.
        ReglasEnlace.revisar(texto).firstOrNull()?.let { h += it.informe.hallazgos }
        fun nuevo(titulo: String, explicacion: String, puntos: Int) {
            if (h.none { it.titulo == titulo }) h += Hallazgo(titulo, explicacion, puntos)
        }

        val pedido = CODIGO.findAll(t).any { !NEGADO.containsMatchIn(t.take(it.range.first)) }
        if (pedido && SECRETO.containsMatchIn(t) && !INOCENTE.containsMatchIn(t)) nuevo(
            "Te pide un código o una clave",
            "Con ese código pueden robarte WhatsApp o sacar plata de tu cuenta. Ningún banco ni empresa lo pide. No lo mandes.",
            if (LLEGO.containsMatchIn(t)) 65 else 35,
        )
        val plata = PIDE_PLATA.containsMatchIn(t)
        if (ReglasEnlace.FAMILIAR.containsMatchIn(t) && (plata || "nuevo" in t || "cambie de numero" in t)) {
            nuevo("Dice que cambió de número", "Así empieza el engaño del «familiar» que luego pide plata. Llama al número de siempre antes de responder.", 35)
            if (plata) nuevo("Y además pide plata", "Cambio de número y plata urgente, juntos, son el engaño más conocido. Confirma por llamada con esa persona.", 30)
        }
        if (DETENIDO.containsMatchIn(t) && (plata || CONSIGNA.containsMatchIn(t))) nuevo(
            "Historia del familiar en problemas",
            "Dicen que un familiar está detenido o tuvo un accidente para que pagues con miedo. Cuelga y llama tú a ese familiar.", 65,
        )
        if ((GRUPO.containsMatchIn(t) && VACUNA.containsMatchIn(t)) || AMENAZA.containsMatchIn(t)) nuevo(
            "Parece una extorsión",
            "No respondas ni pagues, y no borres el mensaje: es una prueba. En Colombia puedes llamar gratis al Gaula, línea 165.", 70,
        )
        if (INTIMO.containsMatchIn(t) && PUBLICAR.containsMatchIn(t) && ("si no" in t || "pag" in t)) nuevo(
            "Amenaza con publicar algo íntimo",
            "Muchas veces no tienen nada. No pagues, porque vuelven a pedir. Guarda el mensaje y busca ayuda en la línea 165 o con alguien de confianza.", 65,
        )
        if (REMOTO.containsMatchIn(t)) nuevo(
            "Nombra una app de control remoto",
            "Con ella otra persona maneja tu teléfono y puede entrar a tu banco. No la instales si te lo pide alguien que te contactó.", 60,
        )
        if (PREMIO.containsMatchIn(t) && CONTACTA.containsMatchIn(t)) nuevo(
            "Premio que no pediste", "Te piden llamar para reclamarlo y luego consignar o dar tus datos. Si no participaste, no ganaste.", 45,
        )
        if (CAIDA.containsMatchIn(t) && ReglasEnlace.TUYO.containsMatchIn(t) && CONTACTA.containsMatchIn(t)) nuevo(
            "Te manda a llamar a un número por un bloqueo",
            "No llames a ese número. Usa el que está detrás de tu tarjeta o en la app oficial.", 45,
        )
        if (ReglasEnlace.GOBIERNO.containsMatchIn(t) && CONSIGNA.containsMatchIn(t)) nuevo(
            "Multa o trámite que se paga consignando", "Las multas se consultan en la página del SIMIT. Nadie las cobra por mensaje a un número de celular.", 45,
        )
        if (INVERSION.containsMatchIn(t) && RAPIDO.containsMatchIn(t)) nuevo(
            "Ganancia rápida y segura", "Ninguna inversión seria promete multiplicar tu plata en horas o días.", 45,
        )
        if (ReglasEnlace.TRABAJO.containsMatchIn(t)) nuevo(
            "Oferta de trabajo demasiado buena", "Prometer ganancias diarias por tareas fáciles es una estafa muy común: al final te piden consignar.", 40,
        )
        if (ReglasEnlace.REGALO.containsMatchIn(t) || CREDITO.containsMatchIn(t)) nuevo(
            "Regalo o crédito demasiado fácil",
            "Prometen algo gratis o un crédito ya aprobado para que des tus datos, compartas la cadena o consignes primero.", 35,
        )
        return Informe.de(h)
    }
}
