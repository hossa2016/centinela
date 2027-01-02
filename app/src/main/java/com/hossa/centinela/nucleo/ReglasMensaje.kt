package com.hossa.centinela.nucleo

/** Revisa un mensaje completo, aunque no traiga enlaces: muchas estafas solo piden que llames, respondas o consignes. */
object ReglasMensaje {
    private const val PLATA = "(\\b(plata|platica|dinero|efectivo)\\b|\\$ ?\\d|\\b\\d+ ?(mil|k|millon(es)?|lucas|pesos)\\b|\\b\\d{1,3}([.,]\\d{3})+|\\b\\d{2,4}000\\b)"
    private const val TEL = "\\+?\\d[\\d ]{6,}"
    private val NEGADO = Regex("\\b(no|nunca|jamas|ni)\\b(\\s+[a-z]+){0,3}\\s*$")
    private val CODIGO = Regex(
        "\\b((me|nos) (lo |la |los )?((puedes?|podrias?|podes|quieres?|haces? el favor de|ayudas? a|ayudas? con) ){0,2}" +
            "(env|reenv|mand|pas|dict|compart|regal|confirm|le[ae]|das?\\b|des\\b|dar\\b|dices|dig)[a-z]*|" +
            "(env|reenv|mand|pas|dict|compart|regal|confirm|le[ae]|respond)[a-z]*(me|nos|melo|noslo|mela|melos)|" +
            "deme|dame|digame|dime|respond[ae] con|necesito (el|la|ese|esa)|indiqu?eme|pas[ae]me|(envie|mande|digite|responda|reenvie) (el|la|ese|su))\\b",
    )
    private val SECRETO = Regex("\\b(codigos?|clave|token|otp|pin|contrasena)\\b|\\b(numero|numeros|digitos) que (te|le) (llego|va a llegar|llega)")
    /** «La clave del wifi» no es un engaño, pero solo si va junto a la clave: «tengo un pedido, dame el código» sí puede serlo. */
    private val INOCENTE = Regex(
        "\\b(codigo|clave|contrasena|pin)s?( (de|del|de la|para|para el|para la|a|al))*( (el|la|tu|su|mi))? " +
            "(wi ?fi|internet|netflix|postal|descuento|promocional|producto|barras|qr|pedido|porton|puerta|edificio|referencia|promocion|exito|materia|clase|reunion)\\b",
    )
    private val LLEGO = Regex("\\b(te|le) (llego|va a llegar|llega|llegara|enviaron|enviamos|acaba de llegar|debio llegar)\\b|\\b\\d digitos\\b|\\bpor error\\b|\\bdinamica\\b|\\banular\\b|\\bverificacion\\b")
    private val PIDE_PLATA = Regex(
        "\\b(prest[a-z]*|consign[a-z]*|transf(ier|er)[a-z]*|gir(a|e|ar|eme|ame)|envi[a-z]*|mand[a-z]*|colabor[a-z]*)\\b.{0,40}$PLATA|\\bconsign(e|a|ar|ame|eme)\\b (ya|hoy|urgente)",
    )
    /** Solo formas de pedir: «su mesada fue consignada» no pide nada. */
    private const val PAGA = "(consign(e|a|ar|ando|ame|eme|elo|en)|transfier(a|e|ame|eme)|transferir|transfiriendo|gir(e|ar|eme|ame)|deposit(e|a|ar|ando)|pag(a|ar|ue|ando|uen|ueme)|cancel(a|ar|e|ando))"
    private val CONSIGNA = Regex("\\b(consign(e|a|ar|ando|ame|eme|elo|en)|transfier(a|e|ame|eme)|transferir|transfiriendo|gir(e|ar|eme|ame)|deposit(e|a|ar|ando))\\b")
    private val PREMIO = Regex("\\b(ganaste|gano|ganador[a]?|(has|ha) sido (seleccionad|favorecid)[oa]|sorteo|premio)\\b")
    private val CONTACTA = Regex("\\b(llam|comuni|marqu|escrib|whatsapp)[a-z]*\\b.{0,30}$TEL")
    private val CAIDA = Regex("\\b(bloquead[oa]|suspendid[oa]|inhabilitad[oa]|cancelad[oa])\\b")
    private val GRUPO = Regex("\\b(comandante|aguilas negras|clan del golfo|guerrilla|autodefensas?|paramilitar(es)?|(el|del|somos el) frente \\d+|grupo armado|disidencias)\\b")
    private val VACUNA = Regex("\\b(vacuna|colaboracion economica|(debe|tiene que|le toca|va a) (colaborar|pagar)|pag(ue|a|ar) (o|para que|si no)|atent[a-z]*|consign[a-z]*|objetivo militar|plata|cuota)\\b")
    private val COMANDANTE = Regex("\\bcomandante\\b")
    /** Extorsión sin nombrar a un grupo: la amenaza y la exigencia van juntas. */
    private val CHANTAJE = Regex(
        "\\b(menor de edad|una menor|denuncia(do|rlo|rte)?|sabemos donde vive[s]?|tenemos (sus|los|tus) datos|direccion de su casa|datos de su casa|" +
            "(su|tu|sus|tus) (foto|fotos|contactos|familia).{0,40}(ladron|estafador|morosa?|deudora?|contactos)|aten[gt]ase a las consecuencias|le va a pasar algo)\\b",
    )
    private val EXIGE = Regex("\\b$PAGA\\b|\\b(plata|dinero|multa|arreglar|arreglo|acuerdo economico|solucionar)\\b|$PLATA")
    private val AMENAZA = Regex("\\b(atentamos|atentaremos|objetivo militar|lo vamos a matar|te vamos a matar|le vamos a hacer dano)\\b")
    private val INTIMO = Regex("\\b(videos?|fotos?|imagenes)\\b.{0,25}\\b(intim[oa]s?|desnud[oa]s?|sexual(es)?)\\b|\\b(intim[oa]s?|desnud[oa]s?)\\b.{0,25}\\b(videos?|fotos?)\\b")
    private val PUBLICAR = Regex("\\b(public|difund|mand|envi|compart|contactos|pag)[a-z]*\\b")
    private val INVERSION = Regex("\\b(duplic|triplic|multiplic)[a-z]* (tu|su) (dinero|plata|inversion)\\b|\\b(inviert|deposit|inversion)[a-z]*\\b.{0,60}\\b(recib|gan|retir|garantizad|rentab)[a-z]*\\b")
    private val RAPIDO = Regex("\\b\\d+ (horas?|dias?|minutos?)\\b|\\bgarantizad[oa]\\b|\\bseguro\\b|\\bcripto|\\bbitcoin\\b|\\bdiari[oa]s?\\b")
    private val REMOTO = Regex("\\b(any ?desk|team ?viewer|rust ?desk|quick ?support|ultraviewer|airdroid)\\b")
    private val CREDITO = Regex("\\b(creditos?|prestamos?)\\b.{0,60}\\b(sin codeudor|reportados?|sin papeleo|sin estudio|inmediato)\\b")
    private val DETENIDO = Regex(
        "\\b(familiar|hijo|hija|sobrino|nieto|hermano|esposo)\\b.{0,40}\\b(detenid[oa]|capturad[oa]|accidente|judicializ[a-z]*|preso)\\b|\\bno judicializar",
    )

    /** Cobrar antes de entregar: cuota, seguro o exámenes para un premio, un empleo, un crédito o un paquete. */
    private val ADELANTO = Regex(
        "\\b(cuota|seguro|poliza|examen(es)?( medicos?)?|impuestos?|gastos? (notariales|de (envio|legalizacion|estudio|papeleria))|estudio|legalizacion|inscripcion|dotacion|uniforme|arancel|tramite|deposito|anticipo|separar|reservar?)\\b",
    )
    private val PROMESA = Regex(
        "\\b(creditos?|prestamos?|desembols[a-z]*|empleo|trabajo|vacante|contrato|contratacion|premio|ganador[a]?|giro|herencia|paquete|apartamento|apto|arriendo|subsidio|beca)\\b",
    )
    private const val CELULAR = "(\\+?57 ?)?3\\d{2}[ .-]?\\d{3}[ .-]?\\d{2}[ .-]?\\d{2}"
    private val A_CELULAR = Regex("\\b(llam|comuni|marqu|marca|escrib|whatsapp|contact|wa)[a-z]*\\b.{0,45}$CELULAR")
    private val ALARMA = Regex(
        "\\b(compra|transaccion|retiro|transferencia|avance|cargo)\\b.{0,70}\\b(no (la |lo )?(reconoce|reconoces|autorizo|autorizaste|realizo|hiciste|fue usted|fuiste tu)|anular|cancelar|rechazar)\\b|" +
            "\\b(bloquead[oa]|suspendid[oa]|suspension|inhabilitad[oa]|comparendo|fotomulta|embargo|vencid[oa])\\b",
    )
    private val LLAVE = Regex("\\bbre ?-?b\\b|\\b(tu|su|la|una) llave\\b")
    private val LLAVE_PIDE = Regex("\\b(confirm|actualiz|activ|valid|regist|bloque|suspend|inscrib|acept|reclam)[a-z]*\\b")
    private val OTRO_CEL = Regex(
        "\\b(este es mi (otro|nuevo) (numero|celular|cel)|guarda(me)? este numero|sin el otro (cel|celular)|estoy escribiendo (de|desde) (otro|este)|(es|este es) mi numero nuevo|" +
            "microfono no (me )?(sirve|funciona)|no (puedo|me deja) (hablar|contestar|llamar))\\b",
    )
    private val FAMILIA = Regex("\\b(mam[ai]?|ma|papa|papi|pa|hij[oa]|ti[oa]|abuel[oa]|prim[oa]|herman[oa]|amig[oa]|amor|sobrin[oa])\\b")
    private val PLATA_RX = Regex(PLATA)
    private val FACTURA = Regex("\\b(factura|administracion|cuota (del mes|mensual|numero)|vence el)\\b")
    private val PIDE_FAVOR = Regex("\\b(favor|urgente|necesito|ayuda(me)?|prest[a-z]*|consign[a-z]*|transf[a-z]*)\\b")
    private val DOLARES = Regex("\\b(vendo|cambio|remato|tengo)\\b.{0,25}\\b(dolares|euros)\\b")

    fun revisar(texto: String): Informe {
        val t = Textos.latino(texto.take(10_000)).replace(Regex("\\s+"), " ")
        val h = mutableListOf<Hallazgo>()
        // El peor enlace aporta sus motivos; sumar todos inflaría un mensaje con muchos enlaces normales.
        ReglasEnlace.revisar(texto).firstOrNull()?.let { h += it.informe.hallazgos }
        fun nuevo(titulo: String, explicacion: String, puntos: Int) {
            if (h.none { it.titulo == titulo }) h += Hallazgo(titulo, explicacion, puntos)
        }

        val llego = LLEGO.containsMatchIn(t)
        val pedido = CODIGO.findAll(t).any { !NEGADO.containsMatchIn(t.take(it.range.first)) }
        if (pedido && SECRETO.containsMatchIn(t) && (Regex("\\b(te|le) (llego|va a llegar|acaba de llegar)\\b").containsMatchIn(t) || !INOCENTE.containsMatchIn(t))) nuevo(
            "Te pide un código o una clave",
            "Con ese código pueden robarte WhatsApp o sacar plata de tu cuenta. Ningún banco ni empresa lo pide. No lo mandes.",
            if (llego) 65 else 35,
        )
        val plata = PIDE_PLATA.containsMatchIn(t)
        val otroCel = OTRO_CEL.containsMatchIn(t) && FAMILIA.containsMatchIn(t)
        if ((ReglasEnlace.FAMILIAR.containsMatchIn(t) && (plata || "nuevo" in t || "cambie de numero" in t)) || (otroCel && (plata || PIDE_FAVOR.containsMatchIn(t)))) {
            nuevo("Dice que cambió de número", "Así empieza el engaño del «familiar» que luego pide plata. Llama al número de siempre antes de responder.", 35)
            if (plata) nuevo("Y además pide plata", "Cambio de número y plata urgente, juntos, son el engaño más conocido. Confirma por llamada con esa persona.", 30)
        }
        if (DETENIDO.containsMatchIn(t) && (plata || CONSIGNA.containsMatchIn(t))) nuevo(
            "Historia del familiar en problemas",
            "Dicen que un familiar está detenido o tuvo un accidente para que pagues con miedo. Cuelga y llama tú a ese familiar.", 65,
        )
        if (((GRUPO.containsMatchIn(t) || COMANDANTE.containsMatchIn(t) && "bombero" !in t && "polici" !in t) && VACUNA.containsMatchIn(t)) ||
            AMENAZA.containsMatchIn(t) || (CHANTAJE.containsMatchIn(t) && EXIGE.containsMatchIn(t))) nuevo(
            "Parece una extorsión",
            "No respondas ni pagues, y no borres el mensaje: es una prueba. En Colombia puedes llamar gratis al Gaula, línea 165.", 70,
        )
        if (INTIMO.containsMatchIn(t) && PUBLICAR.containsMatchIn(t) && ("si no" in t || "pag" in t)) nuevo(
            "Amenaza con publicar algo íntimo",
            "Muchas veces no tienen nada. No pagues, porque vuelven a pedir. Guarda el mensaje y busca ayuda en la línea 165 o con alguien de confianza.", 65,
        )
        if (REMOTO.containsMatchIn(t)) nuevo(
            "Nombra una app de control remoto",
            "Con ella otra persona maneja tu teléfono y puede entrar a tu banco. No la instales si te lo pide alguien que te contactó.",
            if (Regex("\\b(instal|descarg|baj|abr)[a-z]*\\b").containsMatchIn(t)) 60 else 30,
        )
        if (PREMIO.containsMatchIn(t) && CONTACTA.containsMatchIn(t)) nuevo(
            "Premio que no pediste", "Te piden llamar para reclamarlo y luego consignar o dar tus datos. Si no participaste, no ganaste.", 45,
        )
        val aCelular = A_CELULAR.containsMatchIn(t)
        if (aCelular && (ALARMA.containsMatchIn(t) || (CAIDA.containsMatchIn(t) && ReglasEnlace.TUYO.containsMatchIn(t)))) nuevo(
            "Te asusta y te manda a un celular",
            "Los bancos y las entidades no atienden desde un celular cualquiera. Llama al número que está detrás de tu tarjeta o en la app oficial.", 50,
        )
        if (ADELANTO.containsMatchIn(t) && PROMESA.containsMatchIn(t) && Regex("\\b$PAGA\\b").containsMatchIn(t) && PLATA_RX.containsMatchIn(t) && !FACTURA.containsMatchIn(t)) nuevo(
            "Te pide pagar antes de recibir",
            "Un empleo, un premio o un crédito de verdad no cobra por adelantado. En arriendos, no pagues nada sin ver el sitio y comprobar quién es el dueño.", 40,
        )
        if (LLAVE.containsMatchIn(t) && LLAVE_PIDE.containsMatchIn(t) && ("http" in t || ReglasEnlace.revisar(texto).isNotEmpty() || aCelular)) nuevo(
            "Habla de tu llave Bre-B y te manda a otro lado",
            "Las llaves de Bre-B solo se manejan dentro de la app de tu banco. No las confirmes por un enlace ni por teléfono.", 45,
        )
        if (DOLARES.containsMatchIn(t) && Regex("\\b(barat[oa]s?|economic[oa]s?|buen precio|por debajo|urgente)\\b").containsMatchIn(t)) nuevo(
            "Venta de dólares muy barata", "Es una historia común para robarte en el encuentro o quedarse con el pago.", 35,
        )
        if (ReglasEnlace.GOBIERNO.containsMatchIn(t) && (CONSIGNA.containsMatchIn(t) || (aCelular && Regex("\\b$PAGA\\b").containsMatchIn(t)))) nuevo(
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
