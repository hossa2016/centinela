package com.hossa.centinela

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hossa.centinela.nucleo.Hallazgo
import com.hossa.centinela.nucleo.Nivel

@Composable
fun Pantallas(modelo: Modelo) {
    val e by modelo.estado.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var paquete by rememberSaveable { mutableStateOf<String?>(null) }
    var ruta by rememberSaveable { mutableStateOf<String?>(null) }
    val lista = rememberLazyListState()

    LaunchedEffect(e.aviso) {
        e.aviso?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); modelo.avisoVisto() }
    }
    val app = e.apps.find { it.ficha.paquete == paquete }
    val archivo = e.archivos.find { it.archivo.path == ruta }
    val volver = { paquete = null; ruta = null }
    BackHandler(app != null || archivo != null) { volver() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            when {
                app != null -> DetalleApp(app, volver) { modelo.confiar(app.ficha.paquete, it) }
                archivo != null -> DetalleArchivo(archivo, volver) { modelo.borrar(archivo.archivo) }
                else -> LazyColumn(
                    state = lista,
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { Resumen(e, modelo::analizar) }
                    if (!e.permisoArchivos && !e.analizando) item { PedirArchivos(ctx) }
                    if (e.listo) {
                        val control = e.apps.filter { it.ficha.controlaTelefono }
                        if (control.isNotEmpty()) {
                            item { Titulo("Tienen control del teléfono", "Accesibilidad, administrador o notificaciones") }
                            items(control, key = { "control:" + it.ficha.paquete }) { FilaApp(it, true) { paquete = it.ficha.paquete } }
                        }
                        if (e.archivosIncluidos) {
                            item {
                                Titulo(
                                    "Archivos",
                                    "${e.archivosRevisados} revisados en Descargas y WhatsApp" +
                                        if (e.sinLeer > 0) ". ${e.sinLeer} no se pudieron leer" else "",
                                )
                            }
                            if (e.archivos.isEmpty()) item { Texto("Ninguno pide atención.") }
                            items(e.archivos, key = { it.archivo.path }) { a ->
                                Fila(a.archivo.name, a.informe.hallazgos.first().titulo, a.informe.nivel, a.informe.puntaje) {
                                    ruta = a.archivo.path
                                }
                            }
                        }
                        item {
                            Titulo("Tus apps", "${e.apps.size} revisadas. No se incluyen ${e.deFabrica} que venían de fábrica")
                        }
                        items(e.apps, key = { it.ficha.paquete }) { FilaApp(it, false) { paquete = it.ficha.paquete } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Resumen(e: Estado, analizar: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Centinela", Modifier.fillMaxWidth(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.padding(vertical = 24.dp).size(220.dp), contentAlignment = Alignment.Center) {
            Anillo(e)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val (grande, chico) = when {
                    e.analizando -> "${(e.avance * 100).toInt()}%" to "Analizando"
                    !e.listo -> "—" to "Sin analizar"
                    e.peligros > 0 -> "${e.peligros}" to "con riesgo alto"
                    e.porRevisar > 0 -> "${e.porRevisar}" to "por revisar"
                    else -> "0" to "alertas"
                }
                Text(grande, fontSize = 52.sp, fontWeight = FontWeight.Bold)
                Texto(chico)
            }
        }
        Text(
            when {
                e.analizando -> e.paso
                !e.listo -> "Revisa tus apps y los archivos que te llegan. Todo se analiza en el teléfono."
                e.peligros > 0 -> "Empieza por lo que está en rojo y lee por qué salió antes de borrar."
                e.porRevisar > 0 -> "No vi nada de riesgo alto. Mira si reconoces lo que está en amarillo."
                else -> "No encontré señales de riesgo en lo que revisé. Mantén también activo Play Protect."
            },
            Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = if (e.analizando) 1 else 4,
            overflow = TextOverflow.Ellipsis,
        )
        Button(analizar, Modifier.fillMaxWidth().padding(top = 20.dp), enabled = !e.analizando) {
            Text(if (e.listo) "Analizar de nuevo" else "Analizar ahora", Modifier.padding(6.dp))
        }
    }
}

/** El anillo reparte sus tramos según cuántas cosas hay en cada nivel. */
@Composable
private fun Anillo(e: Estado) {
    val fondo = MaterialTheme.colorScheme.outlineVariant
    val azul = MaterialTheme.colorScheme.primary
    val bajo = Nivel.BAJO.color()
    val medio = Nivel.REVISAR.color()
    val alto = Nivel.PELIGRO.color()
    Canvas(Modifier.fillMaxSize()) {
        val g = 16.dp.toPx()
        val trazo = Stroke(g, cap = StrokeCap.Butt)
        val origen = Offset(g / 2, g / 2)
        val tam = Size(size.width - g, size.height - g)
        drawArc(fondo, 0f, 360f, false, origen, tam, style = trazo)
        if (e.analizando) drawArc(azul, -90f, 360f * e.avance, false, origen, tam, style = trazo)
        else if (e.listo) {
            val total = e.apps.size + e.archivos.size
            val partes = listOf(alto to e.peligros, medio to e.porRevisar, bajo to total - e.peligros - e.porRevisar)
                .filter { it.second > 0 }
            val corte = if (partes.size > 1) 4f else 0f
            // Cada tramo mide al menos 12 grados para que un solo peligro no quede invisible.
            val libre = 360f - 12f * partes.size
            var inicio = -90f
            partes.forEach { (color, n) ->
                val arco = 12f + libre * n / total
                drawArc(color, inicio + corte / 2, arco - corte, false, origen, tam, style = trazo)
                inicio += arco
            }
        }
    }
}

@Composable
private fun PedirArchivos(ctx: Context) = Tarjeta {
    Text("Falta revisar los archivos", fontWeight = FontWeight.SemiBold)
    Texto("Para mirar Descargas y WhatsApp, Android exige el permiso «Acceso a todos los archivos». Centinela no tiene internet, así que no puede enviarlos a nadie.")
    OutlinedButton({
        abrir(ctx, Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
    }, Modifier.padding(top = 10.dp)) { Text("Dar permiso") }
}

@Composable
private fun FilaApp(a: AppRevisada, control: Boolean, tocar: () -> Unit) {
    val f = a.ficha
    val detalle = when {
        control -> listOfNotNull(
            "accesibilidad".takeIf { f.accesibilidadActiva },
            "administrador".takeIf { f.administrador },
            "notificaciones".takeIf { f.leeNotificaciones },
        ).joinToString(", ").replaceFirstChar { it.uppercase() }
        a.confiable -> "Marcada como de confianza"
        else -> a.informe.hallazgos.firstOrNull()?.titulo ?: "Sin señales de riesgo"
    }
    Fila(f.nombre, detalle, a.nivel, a.informe.puntaje, tocar)
}

@Composable
private fun Fila(nombre: String, detalle: String, nivel: Nivel, puntaje: Int, tocar: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(Modifier.clickable(onClick = tocar).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(nombre, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Texto(detalle)
            }
            Column(Modifier.padding(start = 12.dp), horizontalAlignment = Alignment.End) {
                Text("$puntaje", color = nivel.color(), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(
                    when (nivel) { Nivel.BAJO -> "bajo"; Nivel.REVISAR -> "revisar"; Nivel.PELIGRO -> "alto" },
                    color = nivel.color(), fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun DetalleApp(a: AppRevisada, volver: () -> Unit, confiar: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val f = a.ficha
    val uri = Uri.parse("package:${f.paquete}")
    Detalle(
        f.nombre, "${f.paquete}\nVersión ${f.version}\n" + if (f.deTienda) "Instalada desde una tienda" else "Instalada por fuera de una tienda",
        if (a.confiable) "De confianza" else a.nivel.texto, a.nivel, a.informe.puntaje, a.informe.hallazgos, volver,
    ) {
        if (f.administrador) Texto("Para desinstalarla, primero quítale el permiso de administrador en los ajustes de seguridad.")
        Button({ abrir(ctx, Intent(Intent.ACTION_DELETE, uri)) }, Modifier.fillMaxWidth()) { Text("Desinstalar") }
        OutlinedButton(
            { abrir(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }, Modifier.fillMaxWidth(),
        ) { Text("Ver y quitar permisos") }
        if (f.accesibilidadActiva) OutlinedButton(
            { abrir(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, Modifier.fillMaxWidth(),
        ) { Text("Abrir accesibilidad") }
        TextButton({ confiar(!a.confiable) }, Modifier.fillMaxWidth()) {
            Text(if (a.confiable) "Dejar de confiar" else "La conozco y confío en ella")
        }
    }
}

@Composable
private fun DetalleArchivo(a: ArchivoRevisado, volver: () -> Unit, borrar: () -> Unit) {
    val ctx = LocalContext.current
    var confirmar by rememberSaveable { mutableStateOf(false) }
    val datos = listOfNotNull(
        a.archivo.parent,
        "Es: ${a.tipo.texto}, ${Formatter.formatShortFileSize(ctx, a.archivo.length())}",
        a.app?.let { "Instala: ${it.nombre} (${it.paquete})" },
    ).joinToString("\n")
    Detalle(a.archivo.name, datos, a.informe.nivel.texto, a.informe.nivel, a.informe.puntaje, a.informe.hallazgos, volver) {
        Button({ confirmar = true }, Modifier.fillMaxWidth()) { Text("Borrar archivo") }
    }
    if (confirmar) AlertDialog(
        onDismissRequest = { confirmar = false },
        title = { Text("¿Borrar este archivo?") },
        text = { Text("«${a.archivo.name}» se borra para siempre, sin pasar por la papelera.") },
        confirmButton = { TextButton({ confirmar = false; borrar() }) { Text("Borrar") } },
        dismissButton = { TextButton({ confirmar = false }) { Text("Cancelar") } },
    )
}

@Composable
private fun Detalle(
    titulo: String, datos: String, estado: String, nivel: Nivel, puntaje: Int, hallazgos: List<Hallazgo>,
    volver: () -> Unit, acciones: @Composable () -> Unit,
) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    TextButton(volver) { Text("Volver") }
    Text(titulo, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
    Text("$estado: $puntaje de 100", color = nivel.color(), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    Texto(datos)
    Tarjeta {
        if (hallazgos.isEmpty()) Text("No encontré señales de riesgo en esta app.")
        hallazgos.forEachIndexed { i, h ->
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text(h.titulo, fontWeight = FontWeight.SemiBold)
            Texto(h.explicacion)
        }
    }
    acciones()
}

@Composable
private fun Tarjeta(contenido: @Composable () -> Unit) = Surface(
    Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor = MaterialTheme.colorScheme.onSurface,
) { Column(Modifier.padding(16.dp)) { contenido() } }

@Composable
private fun Titulo(t: String, detalle: String) = Column(Modifier.padding(top = 16.dp)) {
    Text(t, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    Texto(detalle)
}

@Composable
private fun Texto(t: String) = Text(t, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, lineHeight = 21.sp)

private fun abrir(ctx: Context, i: Intent) = try {
    ctx.startActivity(i)
} catch (e: ActivityNotFoundException) {
    Toast.makeText(ctx, "Tu teléfono no tiene esa pantalla de ajustes", Toast.LENGTH_LONG).show()
}
