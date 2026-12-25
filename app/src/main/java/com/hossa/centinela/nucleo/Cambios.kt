package com.hossa.centinela.nucleo

/** Lo que se recuerda de una app para notar si cambia. */
data class Foto(
    val firma: String, val permisos: Set<String>,
    val accesibilidad: Boolean, val administrador: Boolean, val notificaciones: Boolean,
)

object Cambios {
    private val SENSIBLES = mapOf(
        "READ_SMS" to "leer tus SMS", "RECEIVE_SMS" to "recibir tus SMS", "SEND_SMS" to "enviar SMS",
        "RECORD_AUDIO" to "usar el micrófono", "CAMERA" to "usar la cámara",
        "ACCESS_FINE_LOCATION" to "ver tu ubicación exacta",
        "ACCESS_BACKGROUND_LOCATION" to "ver tu ubicación aunque no la uses",
        "READ_CONTACTS" to "leer tus contactos", "READ_CALL_LOG" to "leer tu registro de llamadas",
        "SYSTEM_ALERT_WINDOW" to "dibujar encima de otras apps",
        "REQUEST_INSTALL_PACKAGES" to "instalar otras apps",
        "MANAGE_EXTERNAL_STORAGE" to "ver todos tus archivos",
    ).mapKeys { "android.permission." + it.key }

    fun foto(f: FichaApp) = Foto(
        f.firma, f.pedidos intersect SENSIBLES.keys, f.accesibilidadActiva, f.administrador, f.leeNotificaciones,
    )

    fun comparar(antes: Foto, f: FichaApp): List<String> {
        val hoy = foto(f)
        return buildList {
            if (antes.firma.isNotEmpty() && antes.firma != hoy.firma)
                add("Ahora está firmada por alguien distinto. Es normal si la reinstalaste desde otra fuente; si no, desconfía.")
            if (hoy.accesibilidad && !antes.accesibilidad) add("Ahora puede ver y manejar tu pantalla.")
            if (hoy.administrador && !antes.administrador) add("Ahora es administradora del teléfono.")
            if (hoy.notificaciones && !antes.notificaciones) add("Ahora lee tus notificaciones.")
            (hoy.permisos - antes.permisos).forEach { add("Ahora pide permiso para ${SENSIBLES[it]}.") }
        }
    }
}
