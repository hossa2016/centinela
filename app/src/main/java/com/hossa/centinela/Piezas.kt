package com.hossa.centinela

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hossa.centinela.nucleo.Nivel

@Composable
fun Tarjeta(modifier: Modifier = Modifier, contenido: @Composable () -> Unit) = Surface(
    modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor = MaterialTheme.colorScheme.onSurface,
) { Column(Modifier.padding(16.dp)) { contenido() } }

@Composable
fun Titulo(t: String, detalle: String? = null) = Column(Modifier.padding(top = 16.dp)) {
    Text(t, Modifier.semantics { heading() }, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    if (detalle != null) Texto(detalle)
}

@Composable
fun Subtitulo(t: String) = Text(t, Modifier.semantics { heading() }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)

@Composable
fun Texto(t: String, modifier: Modifier = Modifier) =
    Text(t, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, lineHeight = 21.sp)

/** Forma, color y palabra: cualquiera de los tres basta para entender el nivel. */
@Composable
fun Etiqueta(nivel: Nivel, texto: String = nivel.texto, apagada: Boolean = false) = Row(verticalAlignment = Alignment.CenterVertically) {
    val color = if (apagada) MaterialTheme.colorScheme.onSurfaceVariant else nivel.color()
    // El icono crece con la letra.
    val lado = with(androidx.compose.ui.platform.LocalDensity.current) { 18.sp.toDp() }
    if (!apagada) Icon(painterResource(nivel.icono), null, Modifier.size(lado), tint = color)
    Text(texto, Modifier.padding(start = if (apagada) 0.dp else 6.dp), color = color, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
}

@Composable
fun Fila(nombre: String, detalle: String, nivel: Nivel, etiqueta: String = nivel.texto, tocar: () -> Unit) = Surface(
    Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor = MaterialTheme.colorScheme.onSurface,
) {
    Column(Modifier.clickable(onClickLabel = "Ver por qué", role = Role.Button, onClick = tocar).padding(16.dp)) {
        Text(nombre, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Texto(detalle, Modifier.padding(top = 2.dp, bottom = 8.dp))
        Etiqueta(nivel, etiqueta)
    }
}

@Composable
fun Barra(titulo: String, volver: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(volver) { Icon(painterResource(R.drawable.ic_volver), "Volver") }
    Text(titulo, Modifier.padding(start = 4.dp).semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Bold,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Pantalla secundaria con la barra siempre a la vista. */
@Composable
fun Hoja(titulo: String, volver: () -> Unit, contenido: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
    Barra(titulo, volver)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { contenido() }
}

@Composable
fun Principal(texto: String, modifier: Modifier = Modifier, activo: Boolean = true, tocar: () -> Unit) =
    Button(tocar, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = activo) { Text(texto, fontSize = 16.sp) }

@Composable
fun Secundario(texto: String, modifier: Modifier = Modifier, activo: Boolean = true, tocar: () -> Unit) =
    OutlinedButton(tocar, modifier.heightIn(min = 48.dp), enabled = activo) {
        Text(texto, color = if (activo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
    }

@Composable
fun Enlace(texto: String, activo: Boolean = true, tocar: () -> Unit) = TextButton(tocar, enabled = activo) {
    Text(texto, color = if (activo) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Destructivo(texto: String, tocar: () -> Unit) = Button(
    tocar, Modifier.fillMaxWidth().heightIn(min = 52.dp),
    colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError),
) { Text(texto, fontSize = 16.sp) }

@Composable
fun Confirmar(titulo: String, texto: String, accion: String, cerrar: () -> Unit, hacer: () -> Unit) = AlertDialog(
    onDismissRequest = cerrar, title = { Text(titulo) }, text = { Text(texto) },
    confirmButton = { TextButton({ hacer(); cerrar() }) { Text(accion, color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(cerrar) { Text("Cancelar", color = MaterialTheme.colorScheme.onSurface) } },
)

fun abrir(ctx: Context, i: Intent) {
    try {
        ctx.startActivity(i)
    } catch (e: SecurityException) {
        Toast.makeText(ctx, "Tu teléfono no deja abrir esa pantalla desde aquí", Toast.LENGTH_LONG).show()
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "Tu teléfono no tiene esa pantalla de ajustes", Toast.LENGTH_LONG).show()
    }
}

fun plural(n: Int, uno: String, varios: String) = if (n == 1) "1 $uno" else "$n $varios"

fun hora(ctx: Context, t: Long): String {
    val h = DateFormat.getTimeFormat(ctx).format(t)
    return if (DateUtils.isToday(t)) "hoy, $h" else "${DateFormat.getMediumDateFormat(ctx).format(t)}, $h"
}
