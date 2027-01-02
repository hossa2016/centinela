package com.hossa.centinela

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private class Accion(val texto: String, val hacer: (Context) -> Unit)
private class Caso(val titulo: String, val primero: String, val pasos: List<String>, val acciones: List<Accion> = emptyList())

private fun marcar(numero: String) = Accion("Marcar $numero") { abrir(it, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", numero, null))) }
private fun sitio(texto: String, url: String) = Accion(texto) { abrir(it, Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
private val DENUNCIAR = sitio("Denunciar en línea", "https://adenunciar.policia.gov.co/adenunciar/default.aspx")
private val CAI = sitio("Hablar con el CAI Virtual", "https://caivirtual.policia.gov.co/")
fun abrirWhatsApp(ctx: Context) {
    val i = ctx.packageManager.getLaunchIntentForPackage("com.whatsapp") ?: ctx.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")
    if (i != null) abrir(ctx, i) else Toast.makeText(ctx, "No encontré WhatsApp", Toast.LENGTH_LONG).show()
}

private val CASOS = listOf(
    Caso(
        "Di un código de WhatsApp", "Recupera tu cuenta ya: cada minuto escriben a tus contactos.",
        listOf(
            "Abre WhatsApp, pon tu número y pide un código nuevo. Al escribirlo, sacas a quien haya entrado.",
            "Si te pide un PIN que no conoces, igual lo sacaste. WhatsApp te dirá cuándo puedes entrar.",
            "Entra a «Dispositivos vinculados» y cierra lo que no sea tuyo.",
            "Activa la verificación en dos pasos en los ajustes de WhatsApp.",
            "Avisa a tu familia por llamada: que no manden plata aunque «tú» la pidas.",
        ),
        listOf(Accion("Abrir WhatsApp", ::abrirWhatsApp), CAI),
    ),
    Caso(
        "Di la clave del banco o transferí plata", "Llama ya al banco y pide bloquear la cuenta y la transferencia.",
        listOf(
            "Usa el número que está detrás de tu tarjeta o en la app oficial, no uno que te hayan mandado.",
            "Pide un número de radicado y anota la hora.",
            "Cambia la clave desde la app oficial del banco.",
            "Guarda capturas: el chat, el número, la cuenta a la que enviaste y el comprobante.",
            "Denuncia. El banco puede pedirte la denuncia para estudiar el caso.",
            "Desconfía de quien ofrezca recuperar tu plata cobrando: suele ser otra estafa.",
        ),
        listOf(DENUNCIAR, CAI),
    ),
    Caso(
        "Instalé algo que me pidieron", "Pon el teléfono en modo avión. Así dejan de manejarlo.",
        listOf(
            "Desde otro teléfono, llama a tu banco y pide bloquear tus cuentas.",
            "Desinstala la app. Si no se deja, quítale antes accesibilidad y administración en los ajustes.",
            "Vuelve a Centinela y toca «Analizar».",
            "Cambia tus claves desde otro dispositivo, empezando por el correo.",
            "Si después sigue raro, guarda tus fotos y restablece el teléfono de fábrica.",
        ),
        listOf(Accion("Abrir modo avión") { abrir(it, Intent(android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS)) }, Accion("Ver mis apps") { abrir(it, Intent(android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)) }),
    ),
    Caso(
        "Escribí mis datos en una página falsa", "Cambia esa clave ahora, entrando tú mismo a la app o página oficial.",
        listOf(
            "Si usas la misma clave en otros sitios, cámbiala también ahí.",
            "Si diste datos de una tarjeta, llama al banco y pide bloquearla.",
            "Si diste tu cédula o una selfi, revisa estos meses que nadie pida créditos a tu nombre.",
            "No borres el mensaje: guárdalo en Centinela como prueba.",
        ),
        listOf(DENUNCIAR, CAI),
    ),
    Caso(
        "Me están extorsionando", "No pagues. Llama al Gaula, línea 165. Es gratis.",
        listOf(
            "Si estás en peligro ahora mismo, llama al 123.",
            "No des nombres, direcciones ni rutinas de tu familia.",
            "No borres nada. Guarda números, audios y cuentas.",
            "Si dicen tener a un familiar, llámalo tú mismo antes de creerlo.",
        ),
        listOf(marcar("165"), marcar("123")),
    ),
    Caso(
        "Amenazan con publicar fotos íntimas", "No es tu culpa. No pagues: casi siempre vuelven a pedir.",
        listOf(
            "No mandes más fotos ni respondas.",
            "Toma capturas del perfil, el número y los mensajes. Después bloquea.",
            "Denuncia el perfil en la misma red social.",
            "Cuéntaselo a alguien de confianza y pide ayuda en la línea 165.",
            "Si eres menor de edad, habla con un adulto de confianza. También puedes llamar gratis al 141, del ICBF.",
        ),
        listOf(marcar("165"), marcar("141"), DENUNCIAR),
    ),
)

@Composable
fun PantallaAyuda(revisarVigilancia: () -> Unit, volver: () -> Unit) {
    val ctx = LocalContext.current
    var abierto by rememberSaveable { mutableStateOf<Int?>(null) }
    val caso = abierto?.let(CASOS::getOrNull)
    BackHandler(caso != null) { abierto = null }
    if (caso == null) Hoja("Ya caí, ¿qué hago?", volver) {
        Texto("Le pasa a mucha gente. Si actúas rápido, puedes evitar más daño. ¿Qué pasó?")
        CASOS.forEachIndexed { n, c -> Secundario(c.titulo, Modifier.fillMaxWidth()) { abierto = n } }
        Secundario("Creo que alguien me vigila", Modifier.fillMaxWidth(), tocar = revisarVigilancia)
        Texto("Esta guía es para Colombia y funciona sin internet. Revisé los teléfonos en enero de 2027.", Modifier.padding(top = 8.dp))
    } else Hoja(caso.titulo, { abierto = null }) {
        Tarjeta {
            Text("Primero", fontWeight = FontWeight.Bold, color = com.hossa.centinela.nucleo.Nivel.PELIGRO.color())
            Text(caso.primero, Modifier.padding(top = 4.dp), fontWeight = FontWeight.SemiBold)
            caso.acciones.forEachIndexed { n, a ->
                if (n == 0) Principal(a.texto, Modifier.fillMaxWidth().padding(top = 12.dp)) { a.hacer(ctx) }
                else Secundario(a.texto, Modifier.fillMaxWidth().padding(top = 8.dp)) { a.hacer(ctx) }
            }
        }
        Tarjeta {
            Subtitulo("Después")
            caso.pasos.forEachIndexed { n, p -> Text("${n + 1}. $p", Modifier.padding(top = 8.dp)) }
        }
    }
}
