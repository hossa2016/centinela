package com.hossa.centinela.nucleo

/** Lo que se recuerda de una app para notar si cambia. */
data class Foto(
    val firma: String, val permisos: Set<String>,
    val accesibilidad: Boolean, val administrador: Boolean, val notificaciones: Boolean,
    val deTienda: Boolean = false, val icono: Boolean = true, val declaraAccesibilidad: Boolean = false,
    val nombre: String = "", val concedidos: Set<String> = emptySet(),
)

object Cambios {
    private val SENSIBLES = mapOf(
        "READ_SMS" to "leer tus SMS", "RECEIVE_SMS" to "recibir tus SMS", "SEND_SMS" to "enviar SMS",
        "RECORD_AUDIO" to "usar el micrófono", "CAMERA" to "usar la cámara",
        "ACCESS_FINE_LOCATION" to "ver tu ubicación exacta",
        "ACCESS_BACKGROUND_LOCATION" to "ver tu ubicación aunque no la uses",
        "READ_CONTACTS" to "leer tus contactos", "READ_CALL_LOG" to "leer tu registro de llamadas",
        "CALL_PHONE" to "hacer llamadas", "ANSWER_PHONE_CALLS" to "contestar llamadas",
        "READ_MEDIA_IMAGES" to "ver tus fotos", "NFC" to "usar el NFC",
        "SYSTEM_ALERT_WINDOW" to "dibujar encima de otras apps",
        "REQUEST_INSTALL_PACKAGES" to "instalar otras apps",
        "MANAGE_EXTERNAL_STORAGE" to "ver todos tus archivos",
    ).mapKeys { "android.permission." + it.key }
    /** Lo que se recuerda concedido. Antes de la 0.8 solo se guardaban los SMS. */
    val INTIMOS = setOf("READ_SMS", "RECEIVE_SMS", "RECORD_AUDIO", "CAMERA", "ACCESS_FINE_LOCATION", "ACCESS_BACKGROUND_LOCATION", "READ_CONTACTS", "READ_CALL_LOG")
        .map { "android.permission.$it" }.toSet()
    private val SMS = setOf("android.permission.READ_SMS", "android.permission.RECEIVE_SMS")

    fun foto(f: FichaApp) = Foto(
        f.firma, f.pedidos intersect SENSIBLES.keys, f.accesibilidadActiva, f.administrador, f.leeNotificaciones,
        f.deTienda, f.tieneIcono != false, f.declaraAccesibilidad, f.nombre, f.concedidos intersect INTIMOS,
    )

    /** Un recuerdo viejo no sabe qué más estaba concedido: se toma lo de hoy como normal para no avisar de cosas viejas. */
    fun ponerAlDia(antes: Foto, f: FichaApp) = antes.copy(concedidos = antes.concedidos + (foto(f).concedidos - SMS))

    /** Cosas íntimas que ya puede hacer, en palabras. Leer y recibir SMS cuentan una vez; las dos ubicaciones, también. */
    fun intimos(f: FichaApp): List<String> {
        val c = f.concedidos.map { it.removePrefix("android.permission.") }.toSet()
        return buildList {
            if ("RECORD_AUDIO" in c) add("usar el micrófono")
            if ("CAMERA" in c) add("usar la cámara")
            if ("ACCESS_BACKGROUND_LOCATION" in c) add("ver dónde estás todo el tiempo") else if ("ACCESS_FINE_LOCATION" in c) add("ver tu ubicación")
            if ("READ_SMS" in c || "RECEIVE_SMS" in c) add("leer tus SMS")
            if ("READ_CALL_LOG" in c) add("ver tus llamadas")
            if ("READ_CONTACTS" in c) add("leer tus contactos")
        }
    }

    fun comparar(antes: Foto, f: FichaApp): List<String> {
        val hoy = foto(f)
        val nuevos = hoy.permisos - antes.permisos
        return buildList {
            if (antes.firma.isNotEmpty() && antes.firma != hoy.firma)
                add("Ahora está firmada por alguien distinto. Es normal si la reinstalaste desde otra fuente; si no, desconfía.")
            if (hoy.accesibilidad && !antes.accesibilidad) add("Ahora puede ver y manejar tu pantalla.")
            if (hoy.administrador && !antes.administrador) add("Ahora es administradora del teléfono.")
            if (hoy.notificaciones && !antes.notificaciones) add("Ahora lee tus notificaciones.")
            if (antes.deTienda && !hoy.deTienda) add("Antes venía de una tienda y ahora no.")
            if (antes.icono && !hoy.icono) add("Escondió su ícono: ya no aparece en tu lista de apps.")
            if (antes.nombre.isNotEmpty() && antes.nombre != hoy.nombre)
                add("Cambió de nombre: antes era «${Textos.visible(antes.nombre)}».")
            if (hoy.declaraAccesibilidad && !antes.declaraAccesibilidad && !hoy.accesibilidad)
                add("Ahora está preparada para pedirte el control de la pantalla.")
            nuevos.forEach { add("Ahora pide permiso para ${SENSIBLES[it]}.") }
            val dados = hoy.concedidos - antes.concedidos - nuevos
            if (dados.any { it in SMS }) add("Ahora tiene permiso para leer tus SMS.")
            // Dar un permiso suelto es normal. Se avisa si una app de fuera de tienda va juntando acceso a lo íntimo.
            val otros = dados - SMS
            if (!hoy.deTienda && otros.isNotEmpty() && hoy.concedidos.size >= 3)
                add("Recibió permiso para ${otros.mapNotNull { SENSIBLES[it] }.joinToString(", ")}. Ya tiene acceso a varias cosas íntimas.")
        }
    }
}
