package com.hossa.centinela

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hossa.centinela.nucleo.Ajuste
import com.hossa.centinela.nucleo.Nivel
import com.hossa.centinela.nucleo.Punto

@Composable
fun PantallaCerrada(abrir: () -> Unit) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
        Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(R.drawable.ic_aviso), null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.secondary)
        Text("Centinela está bloqueada", Modifier.padding(top = 16.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Texto("La vigilancia sigue funcionando.", Modifier.padding(top = 4.dp))
        Principal("Desbloquear", Modifier.padding(top = 24.dp), tocar = abrir)
    }
}

@Composable
fun AjusteCandado(e: Estado, modelo: Modelo) = Tarjeta {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(e.candado, role = Role.Switch) { si ->
            if (si && !Candado.tieneBloqueo(ctx)) Toast.makeText(ctx, "Primero ponle PIN o huella al teléfono", Toast.LENGTH_LONG).show()
            else (ctx as? MainActivity)?.cambiarCandado(si, modelo::refrescar)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Bloquear Centinela", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Texto(if (e.candado) "Activo. Pide tu huella o el PIN del teléfono al abrirla." else "Apagado. Actívalo para que nadie más apague la vigilancia ni cambie en qué apps confías.")
        }
        Switch(e.candado, null)
    }
    Texto("Quien sepa el PIN del teléfono también podrá entrar, y Android deja desinstalar Centinela sin pasar por aquí.", Modifier.padding(top = 8.dp))
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PantallaRevision(e: Estado, modelo: Modelo, verApp: (String) -> Unit, volver: () -> Unit) = Hoja("¿Me vigilan?", volver) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { modelo.revisarEntorno() }
    val puntos = e.revision
    Tarjeta {
        Subtitulo("¿Crees que es alguien cercano?")
        Texto("No borres ni cambies nada todavía: esa persona puede darse cuenta y perderías las pruebas. Toma capturas y pide ayuda desde otro teléfono. Centinela se ve en tu lista de apps, así que quien tome tu celular sabrá que la usas.")
        Texto("En peligro: 123. Orientación a mujeres que viven violencia: 155, gratis, las 24 horas.", Modifier.padding(top = 6.dp))
        androidx.compose.foundation.layout.FlowRow {
            Enlace("Marcar 123") { abrir(ctx, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "123", null))) }
            Enlace("Marcar 155") { abrir(ctx, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "155", null))) }
        }
    }
    Tarjeta(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        val graves = puntos.orEmpty().count { it.nivel == Nivel.PELIGRO }
        val medios = puntos.orEmpty().count { it.nivel == Nivel.REVISAR }
        when {
            puntos == null -> Texto("Revisando el teléfono…")
            graves > 0 -> Etiqueta(Nivel.PELIGRO, plural(graves, "señal grave", "señales graves"))
            medios > 0 -> Etiqueta(Nivel.REVISAR, plural(medios, "cosa por revisar", "cosas por revisar"))
            else -> Etiqueta(Nivel.BAJO, "No vi señales de vigilancia")
        }
        if (puntos != null) Texto(
            when {
                graves > 0 -> "Antes de tocar nada, lee el aviso de arriba."
                medios > 0 -> "No quiere decir que te espíen. Mira si reconoces cada una y si la pusiste tú."
                else -> "Revisé apps, teclados, certificados, VPN y ajustes. No descarta un espionaje muy avanzado ni tus cuentas: sigue con los pasos de abajo."
            },
            Modifier.padding(top = 4.dp),
        )
        if (puntos != null) Enlace("Revisar otra vez") { modelo.revisarEntorno() }
    }
    puntos.orEmpty().forEach { p ->
        Tarjeta {
            Etiqueta(p.nivel, when (p.nivel) { Nivel.PELIGRO -> "Señal grave"; Nivel.REVISAR -> "Conviene revisar"; Nivel.BAJO -> "Para que lo sepas" })
            Text(p.titulo, Modifier.padding(top = 4.dp), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Texto(p.detalle)
            boton(p)?.let { texto ->
                Secundario(texto, Modifier.padding(top = 10.dp)) {
                    val paquete = p.paquete
                    if (p.ajuste == Ajuste.APP && paquete != null) verApp(paquete) else irA(ctx, p.ajuste)
                }
            }
        }
    }

    Titulo("Lo que tienes que mirar tú", "Centinela no puede ver tus cuentas. Son la forma más común de vigilar a alguien.")
    Guia("WhatsApp", "Abre el menú y entra a «Dispositivos vinculados». Si ves una sesión que no es tuya, tómale una captura antes de cerrarla.", "Abrir WhatsApp") {
        abrirWhatsApp(ctx)
    }
    Guia("Cuenta de Google", "Mira qué dispositivos tienen tu cuenta y si el teléfono y el correo de recuperación son tuyos.", "Revisar mi cuenta") {
        abrir(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/security-checkup")))
    }
    Guia("Ubicación compartida", "En Google Maps toca tu foto y entra a «Compartir ubicación». Ahí sale quién puede ver dónde estás.", "Abrir Maps") {
        abrir(ctx, ctx.packageManager.getLaunchIntentForPackage("com.google.android.apps.maps") ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/")))
    }
    Guia("Desvío de llamadas", "Abro el teléfono con *#21# ya marcado y tú decides si llamas. Dice si tus llamadas se desvían; que vayan al buzón de voz es normal.", "Marcar *#21#") {
        abrir(ctx, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "*#21#", null)))
    }
}

@Composable
private fun Guia(titulo: String, detalle: String, boton: String, hacer: () -> Unit) = Tarjeta {
    Subtitulo(titulo)
    Texto(detalle)
    Secundario(boton, Modifier.padding(top = 10.dp), tocar = hacer)
}

private fun boton(p: Punto) = when (p.ajuste) {
    Ajuste.NINGUNO -> null
    Ajuste.APP -> "Ver la app"
    Ajuste.ACCESIBILIDAD -> "Abrir accesibilidad"
    Ajuste.TECLADOS -> "Abrir teclados"
    Ajuste.VPN -> "Abrir ajustes de VPN"
    Ajuste.CERTIFICADOS -> "Abrir seguridad"
    Ajuste.RED -> "Abrir ajustes de red"
    Ajuste.DESARROLLADOR -> "Abrir opciones de desarrollador"
    Ajuste.BLOQUEO -> "Poner bloqueo"
    Ajuste.ACTUALIZACION -> "Buscar actualizaciones"
    Ajuste.PREDETERMINADAS -> "Ver apps predeterminadas"
}

private fun irA(ctx: Context, a: Ajuste) {
    val i = when (a) {
        Ajuste.ACCESIBILIDAD -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        Ajuste.TECLADOS -> Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
        Ajuste.VPN -> Intent(Settings.ACTION_VPN_SETTINGS)
        Ajuste.CERTIFICADOS, Ajuste.BLOQUEO -> Intent(Settings.ACTION_SECURITY_SETTINGS)
        Ajuste.RED -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
        Ajuste.DESARROLLADOR -> Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        // Xiaomi tiene su propio buscador de actualizaciones, distinto al de Android.
        Ajuste.ACTUALIZACION -> Intent().setComponent(ComponentName("com.android.updater", "com.android.updater.MainActivity"))
            .takeIf { ctx.packageManager.resolveActivity(it, 0) != null } ?: Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
        Ajuste.PREDETERMINADAS -> Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        Ajuste.APP, Ajuste.NINGUNO -> return
    }
    abrir(ctx, i)
}
