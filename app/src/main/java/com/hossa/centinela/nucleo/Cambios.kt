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
    private val SMS = setOf("android.permission.READ_SMS", "android.permission.RECEIVE_SMS")

    fun foto(f: FichaApp) = Foto(
        f.firma, f.pedidos intersect SENSIBLES.keys, f.accesibilidadActiva, f.administrador, f.leeNotificaciones,
        f.deTienda, f.tieneIcono != false, f.declaraAccesibilidad, f.nombre, f.concedidos intersect SMS,
    )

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
            if ((hoy.concedidos - antes.concedidos - nuevos).isNotEmpty()) add("Ahora tiene permiso para leer tus SMS.")
        }
    }
}
