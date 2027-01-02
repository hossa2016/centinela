package com.hossa.centinela

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hossa.centinela.nucleo.Hallazgo
import com.hossa.centinela.nucleo.Informe
import com.hossa.centinela.nucleo.Nivel
import com.hossa.centinela.nucleo.Textos

@Composable
fun Pantallas(modelo: Modelo) {
    val e by modelo.estado.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var paquete by rememberSaveable { mutableStateOf<String?>(null) }
    var ruta by rememberSaveable { mutableStateOf<String?>(null) }
    var pantalla by rememberSaveable { mutableStateOf<String?>(null) }
    var tranquilas by rememberSaveable { mutableStateOf(false) }
    var filtro by rememberSaveable { mutableStateOf("") }
    val lista = rememberLazyListState()

    LaunchedEffect(e.aviso) {
        e.aviso?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); modelo.avisoVisto() }
    }
    LaunchedEffect(e.abrirPaquete, e.abrirRuta, e.abrirPantalla) {
        if (e.abrirPaquete != null || e.abrirRuta != null || e.abrirPantalla != null) {
            paquete = e.abrirPaquete
            ruta = e.abrirRuta
            e.abrirPantalla?.let { pantalla = it }
            modelo.abierto()
        }
    }
    val app = e.app(paquete)
    val archivo = e.archivo(ruta)
    val cerrarDetalle = { paquete = null; ruta = null }
    val cerrarPantalla = { pantalla = null }
    BackHandler(pantalla != null && app == null && archivo == null) { cerrarPantalla() }
    BackHandler(app != null || archivo != null) { cerrarDetalle() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            when {
                app != null -> DetalleApp(app, cerrarDetalle, { modelo.aceptarCambios(app) }) { modelo.confiar(app, it) }
                archivo != null -> DetalleArchivo(archivo, cerrarDetalle) { cerrarDetalle(); modelo.borrar(archivo.archivo) }
                pantalla == "enlaces" -> PantallaEnlaces(e, modelo, { pantalla = "ayuda" }, cerrarPantalla)
                pantalla == "historial" -> PantallaHistorial(e, modelo, cerrarPantalla)
                pantalla == "revision" -> PantallaRevision(e, modelo, { modelo.abrir(it, null) }, cerrarPantalla)
                pantalla == "sospechosos" -> PantallaSospechosos(e, modelo, { pantalla = "enlaces" }, cerrarPantalla)
                pantalla == "ayuda" -> PantallaAyuda({ pantalla = "revision" }, cerrarPantalla)
                pantalla == "ajustes" -> PantallaAjustes(e, modelo, cerrarPantalla)
                else -> LazyColumn(
                    state = lista,
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { Cabecera(e, modelo) }
                    e.novedad?.let { n ->
                        item {
                            Tarjeta {
                                Subtitulo("Hay una versión nueva: ${n.nombre}")
                                if (n.cambios.isNotEmpty()) Texto(n.cambios)
                                Texto("Se abre la página de descargas. Baja centinela.apk e instálala encima: no pierdes nada.", Modifier.padding(top = 4.dp))
                                Secundario("Ver la descarga", Modifier.padding(top = 10.dp)) { abrir(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(Versiones.PAGINA))) }
                            }
                        }
                    }
                    if (!e.listo && !e.analizando && e.fecha == 0L) item { PrimerosPasos(e, modelo) }
                    if (e.nuevas > 0 && !e.analizando) item { AlertasNuevas(e) { pantalla = "historial" } }
                    if (e.listo) porRevisar(e, { paquete = it }, { ruta = it })
                    if (e.fecha != 0L && !e.analizando) item { Proteccion(e, modelo) { pantalla = "ajustes" } }
                    if (e.fecha != 0L) item { Vigilancia(e, modelo) }
                    item {
                        val n = e.sospechosos.count { it.decision == com.hossa.centinela.nucleo.Decision.VISTO && (!it.llamada || it.frenadas > 0) }
                        Secundario(if (n == 0) "Llamadas y mensajes" else "Llamadas y mensajes ($n)", Modifier.fillMaxWidth()) { pantalla = "sospechosos" }
                    }
                    item { Secundario("Ya caí, ¿qué hago?", Modifier.fillMaxWidth()) { pantalla = "ayuda" } }
                    item { Secundario("¿Me vigilan?", Modifier.fillMaxWidth()) { pantalla = "revision" } }
                    item {
                        val juntos = LocalDensity.current.fontScale <= 1.3f
                        val historial = if (e.historial.isEmpty()) "Historial" else "Historial (${e.historial.size})"
                        if (juntos) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Secundario("Revisar mensaje", Modifier.weight(1f)) { pantalla = "enlaces" }
                            Secundario(historial, Modifier.weight(1f)) { pantalla = "historial" }
                        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Secundario("Revisar mensaje", Modifier.fillMaxWidth()) { pantalla = "enlaces" }
                            Secundario(historial, Modifier.fillMaxWidth()) { pantalla = "historial" }
                        }
                    }
                    item { Secundario("Ajustes y respaldo", Modifier.fillMaxWidth()) { pantalla = "ajustes" } }
                    if (e.listo) resultados(e, tranquilas, { tranquilas = it }, filtro, { filtro = it }) { paquete = it }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.porRevisar(e: Estado, verApp: (String) -> Unit, verArchivo: (String) -> Unit) {
    val todas = e.apps + e.fabrica
    val appsMalas = todas.filter { it.nivel != Nivel.BAJO }
    // Una sola lista, de lo más grave a lo menos, sin repetir.
    val revisar = (appsMalas.map { it to it.informe.puntaje } + e.archivos.map { it to it.informe.puntaje }).sortedByDescending { it.second }
    if (revisar.isEmpty()) return
    item { Titulo("Para revisar (${revisar.size})", "Lo más grave va primero. Toca cada uno para ver el motivo.") }
    items(revisar, key = { (x, _) -> if (x is AppRevisada) "a:" + x.ficha.paquete else "f:" + (x as ArchivoRevisado).archivo.path }) { (x, _) ->
        if (x is AppRevisada) Fila(x.ficha.nombre, x.informe.hallazgos.first().titulo, x.nivel, x.informe.etiqueta) { verApp(x.ficha.paquete) }
        else if (x is ArchivoRevisado) Fila(
            Textos.visible(x.archivo.name, 80), x.informe.hallazgos.firstOrNull()?.titulo.orEmpty(), x.informe.nivel, x.informe.etiqueta,
        ) { verArchivo(x.archivo.path) }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.resultados(
    e: Estado, abiertas: Boolean, abrir: (Boolean) -> Unit, filtro: String, filtrar: (String) -> Unit, verApp: (String) -> Unit,
) {
    val todas = e.apps + e.fabrica
    val cambiadas = todas.filter { it.cambios.isNotEmpty() && it.nivel == Nivel.BAJO }
    if (cambiadas.isNotEmpty()) {
        item { Titulo("Cambiaron", "Ahora piden o pueden hacer algo nuevo") }
        items(cambiadas, key = { "c:" + it.ficha.paquete }) { Fila(it.ficha.nombre, it.cambios.first(), it.nivel, etiqueta(it)) { verApp(it.ficha.paquete) } }
    }
    val control = todas.filter { it.ficha.controlaTelefono && it.nivel == Nivel.BAJO && it.cambios.isEmpty() }
    if (control.isNotEmpty()) item {
        Plegable("Con control del teléfono (${control.size})", "Riesgo bajo, pero conviene que las reconozcas", "las que tienen control") {
            control.forEach { Fila(it.ficha.nombre, permisosDeControl(it), it.nivel, etiqueta(it)) { verApp(it.ficha.paquete) } }
        }
    }
    val resto = e.apps.filter { it.nivel == Nivel.BAJO && it.cambios.isEmpty() && !it.ficha.controlaTelefono }
    if (resto.isNotEmpty()) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Titulo(plural(resto.size, "app con riesgo bajo", "apps con riesgo bajo"), "No vi señales importantes en ellas")
                Secundario(if (abiertas) "Ocultar estas apps" else "Ver ${plural(resto.size, "app", "apps")}", Modifier.fillMaxWidth()) { abrir(!abiertas) }
                if (abiertas && resto.size > 8) OutlinedTextField(filtro, filtrar, Modifier.fillMaxWidth(), label = { Text("Buscar app") }, singleLine = true)
            }
        }
        if (abiertas) {
            val busca = Textos.plano(filtro)
            val hallan = resto.filter { busca in Textos.plano(it.ficha.nombre) }
            if (hallan.isEmpty()) item { Texto("Ninguna app se llama así.") }
            items(hallan, key = { "t:" + it.ficha.paquete }) {
                Fila(it.ficha.nombre, it.informe.hallazgos.firstOrNull()?.titulo ?: "Sin señales de riesgo", it.nivel, etiqueta(it)) { verApp(it.ficha.paquete) }
            }
        }
    }
    item {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Subtitulo("Qué revisé")
            Texto("${plural(e.apps.size, "app tuya", "apps tuyas")} y ${e.totalFabrica} de fábrica. De estas solo miro cuáles controlan el teléfono, porque tienen permisos amplios por diseño.")
            if (e.archivosIncluidos) Texto(plural(e.archivosRevisados, "archivo", "archivos") + " en la memoria compartida.")
            if (e.sinLeer + e.appsSinLeer > 0) Texto("No pude leer ${plural(e.sinLeer, "archivo", "archivos")} y ${plural(e.appsSinLeer, "app", "apps")}.")
            if (e.problemaNube != null) Texto("No pude terminar la consulta en línea: ${e.problemaNube}.")
            Texto("Android no me deja ver los datos privados de cada app, ni las apps duales o del segundo espacio de Xiaomi.")
        }
    }
}

private fun etiqueta(a: AppRevisada) = if (a.deConfianza) "De confianza" else a.informe.etiqueta

private fun permisosDeControl(a: AppRevisada) = listOfNotNull(
    "accesibilidad".takeIf { a.ficha.accesibilidadActiva }, "administrador".takeIf { a.ficha.administrador },
    "notificaciones".takeIf { a.ficha.leeNotificaciones },
).joinToString(", ").replaceFirstChar { it.uppercase() }

@Composable
private fun Plegable(titulo: String, detalle: String, cuales: String, contenido: @Composable () -> Unit) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Titulo(titulo, detalle)
        Secundario((if (abierto) "Ocultar " else "Ver ") + cuales, Modifier.fillMaxWidth()) { abierto = !abierto }
        if (abierto) contenido()
    }
}

@Composable
private fun Cabecera(e: Estado, modelo: Modelo) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_aviso), null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.secondary)
            Text("Centinela", Modifier.padding(start = 10.dp).semantics { heading() }, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        val conDatos = e.listo || (e.fecha != 0L && !e.analizando)
        val alto = if (e.listo) e.peligros else e.resumenAlto
        val medio = if (e.listo) e.porRevisar else e.resumenRevisar
        val incompleto = conDatos && !e.fechaConArchivos
        val (grande, chico) = when {
            e.analizando -> "${(e.avance * 100).toInt()} %" to "Analizando"
            !conDatos -> "" to "Sin analizar"
            incompleto && alto + medio == 0 -> "" to "Incompleto"
            alto > 0 -> "$alto" to "con riesgo alto"
            medio > 0 -> "$medio" to "por revisar"
            e.nuevas > 0 -> "${e.nuevas}" to if (e.nuevas == 1) "alerta nueva" else "alertas nuevas"
            else -> "0" to "alertas"
        }
        // Con letra muy grande el texto no cabe dentro del anillo y se pone debajo.
        val letra = LocalDensity.current.fontScale
        val dentro = letra <= 1.1f
        val leido = when {
            e.analizando -> "Analizando"
            !conDatos -> "Todavía no has analizado el teléfono"
            else -> "Resultado${if (incompleto) " incompleto, faltan los archivos" else ""}: ${plural(alto, "elemento", "elementos")} con riesgo alto y $medio por revisar"
        }
        Column(
            Modifier.padding(vertical = 20.dp).clearAndSetSemantics {
                contentDescription = leido
                liveRegion = LiveRegionMode.Polite
                if (e.analizando) progressBarRangeInfo = ProgressBarRangeInfo(e.avance, 0f..1f)
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (letra < 1.5f) Box(Modifier.size(if (e.listo && !e.analizando) 168.dp else 204.dp), contentAlignment = Alignment.Center) {
                Anillo(e, alto, medio)
                if (dentro) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (grande.isNotEmpty()) Text(grande, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                    Texto(chico)
                }
            }
            if (!dentro) {
                if (grande.isNotEmpty()) Text(grande, Modifier.padding(top = 12.dp), fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Texto(chico)
            }
        }
        if (e.listo && !e.analizando) Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Etiqueta(Nivel.PELIGRO, "$alto con riesgo alto", apagada = alto == 0)
            Etiqueta(Nivel.REVISAR, "$medio por revisar", apagada = medio == 0)
            Etiqueta(Nivel.BAJO, "${(e.total - alto - medio).coerceAtLeast(0)} con riesgo bajo")
        }
        Text(
            when {
                e.analizando -> e.paso
                !conDatos -> "Revisa tus apps y los archivos que te llegan. Tus archivos no salen del teléfono."
                !e.listo && incompleto -> "El último análisis (${hora(ctx, e.fecha)}) fue solo de apps. Faltan los archivos, así que está a medias."
                !e.listo -> "Último análisis: ${hora(ctx, e.fecha)}. Analiza de nuevo para ver los detalles."
                incompleto && alto + medio == 0 -> "Solo revisé tus apps. Faltan los archivos, así que este resultado está a medias."
                alto > 0 -> "Empieza por las de riesgo alto y lee el motivo antes de borrar."
                medio > 0 -> "No vi nada de riesgo alto. Mira si reconoces lo que está marcado «Conviene revisar»."
                else -> "Nada llega a riesgo medio o alto en lo que revisé. Eso no garantiza que todo sea seguro: mantén activo Play Protect."
            },
            Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        )
        if (e.analizando) Secundario("Cancelar", Modifier.fillMaxWidth().padding(top = 16.dp)) { modelo.cancelar() }
        else if (e.fecha != 0L) {
            val texto = if (incompleto && e.permisoArchivos) "Analizar con archivos" else "Analizar de nuevo"
            // Si hay algo grave o falta un permiso, lo que debe resaltar es eso y no este botón.
            if ((e.listo && alto > 0) || !e.permisoArchivos) Secundario(texto, Modifier.fillMaxWidth().padding(top = 16.dp)) { modelo.analizar() }
            else Principal(texto, Modifier.padding(top = 16.dp)) { modelo.analizar() }
        }
        if (e.listo && !e.analizando) Texto("Último análisis: ${hora(ctx, e.fecha)}", Modifier.padding(top = 8.dp))
    }
}

/** El anillo reparte sus tramos según cuántas cosas hay en cada nivel. */
@Composable
private fun Anillo(e: Estado, alto: Int, medio: Int) {
    val fondo = MaterialTheme.colorScheme.outlineVariant
    val marca = MaterialTheme.colorScheme.secondary
    val colores: List<Color> = listOf(Nivel.PELIGRO.color(), Nivel.REVISAR.color(), Nivel.BAJO.color())
    Canvas(Modifier.fillMaxSize()) {
        val g = 14.dp.toPx()
        val origen = Offset(g / 2, g / 2)
        val tam = Size(size.width - g, size.height - g)
        drawArc(fondo, 0f, 360f, false, origen, tam, style = Stroke(g))
        if (e.analizando) drawArc(marca, -90f, 360f * e.avance, false, origen, tam, style = Stroke(g))
        else if (e.listo && e.fechaConArchivos && e.total > 0) {
            val total = e.total
            val partes = colores.zip(listOf(alto, medio, (total - alto - medio).coerceAtLeast(0))).filter { it.second > 0 }
            val corte = if (partes.size > 1) 4f else 0f
            // Cada tramo mide al menos 12 grados para que un solo peligro no quede invisible.
            val libre = 360f - 12f * partes.size
            var inicio = -90f
            partes.forEach { (color, n) ->
                val arco = 12f + libre * n / total
                drawArc(color, inicio + corte / 2, arco - corte, false, origen, tam, style = Stroke(g))
                inicio += arco
            }
        }
    }
}

private fun permisoArchivos(ctx: Context) =
    abrir(ctx, Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))

@Composable
private fun PrimerosPasos(e: Estado, modelo: Modelo) = Tarjeta {
    val ctx = LocalContext.current
    Subtitulo("Para empezar")
    Text(if (e.permisoArchivos) "1. Permiso de archivos: listo" else "1. Permite revisar los archivos", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
    if (!e.permisoArchivos) {
        Texto("Reviso Descargas, WhatsApp y las demás carpetas compartidas. Android llama a este permiso «Acceso a todos los archivos».")
        Principal("Dar permiso", Modifier.padding(top = 10.dp)) { permisoArchivos(ctx) }
    }
    Text("2. Analiza el teléfono", Modifier.padding(top = 16.dp), fontWeight = FontWeight.SemiBold)
    if (e.permisoArchivos) Principal("Analizar ahora", Modifier.padding(top = 10.dp)) { modelo.analizar() }
    else Secundario("Analizar solo apps por ahora", Modifier.fillMaxWidth().padding(top = 10.dp)) { modelo.analizar() }
    Text("3. Activa la vigilancia", Modifier.padding(top = 16.dp), fontWeight = FontWeight.SemiBold)
    Texto("Te lo propongo cuando termine el primer análisis.")
}

@Composable
private fun AlertasNuevas(e: Estado, ver: () -> Unit) = Tarjeta {
    Etiqueta(Nivel.REVISAR, plural(e.nuevas, "alerta nueva", "alertas nuevas"))
    Texto("La vigilancia avisó después del último análisis.", Modifier.padding(top = 4.dp))
    Principal("Ver alertas", Modifier.padding(top = 10.dp)) { ver() }
}

/** Solo muestra lo que falta. Cuando todo está en orden, desaparece. */
@Composable
private fun Proteccion(e: Estado, modelo: Modelo, ajustes: () -> Unit) {
    val ctx = LocalContext.current
    val faltan = listOf(!e.permisoArchivos, !e.vigilancia, e.vigilancia && !e.permisoAvisos, e.vigilancia && !e.bateriaLibre).count { it }
    if (faltan == 0) return
    Tarjeta {
        Subtitulo("Tu protección")
        Texto(if (faltan == 1) "Falta un paso para completarla." else "Faltan $faltan pasos para completarla.")
        // Un solo botón principal: el del paso que más importa ahora.
        when {
            !e.permisoArchivos -> Paso("Permiso de archivos", "Sin él no puedo revisar Descargas, WhatsApp ni las demás carpetas.", "Dar permiso de archivos") { permisoArchivos(ctx) }
            !e.vigilancia -> Paso("Vigilancia automática", "Revisa las apps nuevas y los archivos que lleguen, y te avisa. Enciéndela aquí abajo.", null) {}
            !e.permisoAvisos -> Paso("Notificaciones", "La vigilancia está activa, pero no puede avisarte.", "Permitir notificaciones") {
                abrir(ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
            }
            else -> Paso(
                "Que el teléfono no la cierre",
                if (esXiaomi()) "Xiaomi cierra las apps que trabajan en segundo plano. Son tres ajustes rápidos." else "Quita la restricción de batería para que siga activa.",
                "Terminar de protegerla", ajustes,
            )
        }
    }
}

@Composable
private fun Paso(titulo: String, detalle: String, boton: String?, hacer: () -> Unit) {
    Text(titulo, Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
    Texto(detalle)
    if (boton != null) Principal(boton, Modifier.padding(top = 10.dp)) { hacer() }
}

private fun esXiaomi() = Build.MANUFACTURER.equals("xiaomi", ignoreCase = true)

@Composable
private fun Vigilancia(e: Estado, modelo: Modelo) = Tarjeta {
    val ctx = LocalContext.current
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { modelo.vigilar(true) }
    fun cambiar(si: Boolean) {
        if (si && Build.VERSION.SDK_INT >= 33) pedir.launch(Manifest.permission.POST_NOTIFICATIONS) else modelo.vigilar(si)
    }
    val estado = when {
        !e.vigilancia -> "Apagada. Al activarla reviso las apps nuevas y los archivos que lleguen, y te aviso."
        !e.vigilando && e.arrancando -> "Iniciando…"
        !e.vigilando -> "Se detuvo. El teléfono la cerró."
        !e.permisoAvisos -> "Activa, pero no puedo avisarte: faltan las notificaciones."
        !e.permisoArchivos -> "Activa solo para apps. Falta el permiso de archivos."
        !e.bateriaLibre -> "Activa, pero el teléfono puede cerrarla."
        else -> "Activa para apps y archivos nuevos."
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(e.vigilancia, role = Role.Switch) { cambiar(it) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Vigilancia automática", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Texto(estado)
        }
        Switch(e.vigilancia, null)
    }
    if (e.vigilancia) {
        if (!e.vigilando && !e.arrancando) Principal("Reanudar", Modifier.padding(top = 10.dp)) { modelo.reanudar() }
        if (e.huecoDesde > 0) {
            Etiqueta(Nivel.REVISAR, "Estuvo detenida")
            Texto("Entre ${hora(ctx, e.huecoDesde)} y ${hora(ctx, e.huecoHasta)}. Al volver reviso lo que llegó en ese rato. Si se repite, haz los pasos de Ajustes o copia el diagnóstico.")
            Enlace("Entendido") { modelo.olvidarHueco() }
        }
        if (e.vigilando && e.permisoArchivos) {
            Enlace(if (e.probando) "Probando…" else "Probar ahora", !e.probando) { modelo.probarVigilancia() }
            e.prueba?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        }
    }
}

@Composable
private fun DetalleApp(a: AppRevisada, volver: () -> Unit, aceptar: () -> Unit, confiar: (Boolean) -> Unit) = Hoja("Detalle de la app", volver) {
    val ctx = LocalContext.current
    val f = a.ficha
    val uri = Uri.parse("package:${f.paquete}")
    var confirmar by rememberSaveable { mutableStateOf(false) }
    val desinstalar = { abrir(ctx, Intent(Intent.ACTION_DELETE, uri)) }
    Text(f.nombre, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
    Puntaje(a.nivel, etiqueta(a), a.informe, f.deTienda)
    Tarjeta {
        Subtitulo("Qué hacer")
        Texto(
            when {
                f.espia != null && f.malware == null -> "Esta app puede enviarle a otra persona lo que haces. Si no la pusiste tú, no la quites todavía: lee «Antes de quitarla». Si la pusiste tú y ya no la usas, desinstálala."
                f.malware != null -> "Desinstálala ya. Si escribiste claves mientras estaba instalada, cámbialas desde otro teléfono."
                a.deConfianza -> "Dijiste que confías en ella. Te avisaré si cambia mientras la vigilancia esté activa, o en el próximo análisis."
                f.deFabrica -> "Venía con el teléfono. Si no usas esa función, quítale el permiso."
                a.nivel == Nivel.PELIGRO -> "Si no la reconoces o no recuerdas haberla instalado, desinstálala. No escribas claves mientras tanto."
                a.cambios.isNotEmpty() -> "Mira qué cambió. Si no lo esperabas, quítale permisos o desinstálala."
                a.nivel == Nivel.REVISAR -> "Mira si la reconoces y si necesita esos permisos. Si dudas, quítaselos."
                f.controlaTelefono -> "¿Usas esa función? Si no la necesitas, quítale el permiso."
                else -> "No hace falta que hagas nada."
            },
        )
    }
    if (f.espia != null) Tarjeta {
        Subtitulo("Antes de quitarla")
        Texto("Quien la instaló puede darse cuenta. Si temes por tu seguridad, pide ayuda primero desde otro teléfono, a alguien de confianza o a la línea de emergencias.")
    }
    if (a.cambios.isNotEmpty()) Tarjeta {
        Subtitulo("Cambió desde la última vez")
        a.cambios.forEach { Texto(it) }
        Enlace("Entendido, es normal") { aceptar() }
    }
    Motivos(a.informe.hallazgos, "No encontré señales de riesgo en esta app.")
    if (a.sinConsultar) Texto("No pude consultar la base en línea. Analiza de nuevo cuando tengas internet.")
    if (f.administrador && !f.deFabrica) Texto("Para desinstalarla, primero quítale el permiso de administrador.")
    if (f.administrador) Secundario("Abrir administradores", Modifier.fillMaxWidth()) {
        abrir(ctx, Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.DeviceAdminSettings")))
    }
    if (!f.deFabrica) {
        if (f.espia != null) Secundario("Desinstalar", Modifier.fillMaxWidth()) { confirmar = true }
        else if (a.nivel == Nivel.BAJO) Secundario("Desinstalar", Modifier.fillMaxWidth()) { desinstalar() }
        else Destructivo("Desinstalar") { desinstalar() }
    }
    Secundario("Ver y quitar permisos", Modifier.fillMaxWidth()) { abrir(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }
    if (f.accesibilidadActiva) Secundario("Abrir accesibilidad", Modifier.fillMaxWidth()) { abrir(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    if (!f.deFabrica && !a.informe.confirmado) Enlace(if (a.confiable) "Dejar de confiar" else "La conozco y confío en ella") { confiar(!a.confiable) }
    Texto(
        f.paquete + (if (f.version.isNotEmpty()) "\nVersión ${f.version}" else "") + "\n" + when {
            f.deFabrica -> "Venía de fábrica"
            f.deTienda -> "Instalada desde una tienda"
            else -> "Instalada por fuera de una tienda"
        },
    )
    if (confirmar) Confirmar(
        "¿Desinstalar esta app?", "Quien la puso puede notar que ya no está. Hazlo solo si te sientes en un lugar seguro.", "Desinstalar",
        { confirmar = false }, desinstalar,
    )
}

@Composable
private fun DetalleArchivo(a: ArchivoRevisado, volver: () -> Unit, borrar: () -> Unit) = Hoja("Detalle del archivo", volver) {
    val ctx = LocalContext.current
    var confirmar by rememberSaveable { mutableStateOf(false) }
    val prueba = a.informe.esPrueba
    Text(Textos.visible(a.archivo.name, 120), fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
    if (prueba) Etiqueta(Nivel.BAJO, "Prueba superada") else Puntaje(a.informe.nivel, a.informe.etiqueta, a.informe, false)
    Tarjeta {
        Subtitulo("Qué hacer")
        Texto(
            when {
                prueba -> "Es inofensivo. Sirve para comprobar que Centinela detecta. Puedes borrarlo."
                a.informe.sinRevisar -> "No sé si es peligroso, porque no pude mirar adentro. Ábrelo solo si lo esperabas y sabes quién lo mandó."
                a.informe.nivel == Nivel.PELIGRO -> "No lo abras. Bórralo, aunque te lo haya mandado alguien conocido: pudo caer en el engaño."
                a.informe.nivel == Nivel.REVISAR -> "Ábrelo solo si lo esperabas y sabes quién lo mandó. Si dudas, bórralo."
                a.app != null -> "No vi señales claras, pero es un instalador. Instálalo solo si tú lo buscaste y sabes de dónde salió."
                else -> "No hace falta que hagas nada."
            },
        )
    }
    Motivos(a.informe.hallazgos, "No encontré señales de riesgo en este archivo.")
    if (a.sinConsultar) Texto("No pude consultar la base en línea. Analiza de nuevo cuando tengas internet.")
    if (a.informe.nivel == Nivel.BAJO) Secundario("Borrar archivo", Modifier.fillMaxWidth()) { confirmar = true }
    else Destructivo("Borrar archivo") { confirmar = true }
    Texto(
        listOfNotNull(
            "Está en ${a.archivo.parent}",
            "Por dentro es: ${a.tipo.texto}, ${Formatter.formatShortFileSize(ctx, a.archivo.length())}",
            a.app?.let { "Instala: ${it.nombre} (${it.paquete})" },
        ).joinToString("\n"),
    )
    if (confirmar) Confirmar(
        "¿Borrar este archivo?", "«${Textos.visible(a.archivo.name, 80)}» se borra para siempre, sin pasar por la papelera.", "Borrar",
        { confirmar = false }, borrar,
    )
}

@Composable
private fun Puntaje(nivel: Nivel, etiqueta: String, informe: Informe, deTienda: Boolean) = Column {
    Etiqueta(nivel, etiqueta)
    if (informe.hallazgos.isNotEmpty()) Texto(
        "${informe.puntaje} de 100. Más alto, más riesgo." + if (deTienda) " Cuenta menos porque viene de una tienda." else "",
    )
}

@Composable
private fun Motivos(hallazgos: List<Hallazgo>, vacio: String) = Tarjeta {
    Subtitulo("Por qué")
    if (hallazgos.isEmpty()) Texto(vacio)
    hallazgos.forEachIndexed { i, h ->
        if (i > 0) HorizontalDivider(Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text(h.titulo, Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
        Texto(h.explicacion)
    }
}

@Composable
private fun PantallaEnlaces(e: Estado, modelo: Modelo, ayuda: () -> Unit, volver: () -> Unit) = Hoja("Revisar un mensaje", volver) {
    val portapapeles = LocalClipboardManager.current
    val ctx = LocalContext.current
    var texto by rememberSaveable { mutableStateOf(e.textoEnlace) }
    LaunchedEffect(e.textoEnlace) { if (e.textoEnlace.isNotEmpty()) texto = e.textoEnlace }
    Texto("Copia el mensaje completo, tenga enlace o no. O compártelo con Centinela desde WhatsApp, Mensajes o el navegador. Ningún enlace se abre.")
    Principal("Pegar y revisar") {
        val t = portapapeles.getText()?.text.orEmpty()
        if (t.isNotBlank()) { texto = t; modelo.revisarEnlaces(t) } else Toast.makeText(ctx, "No hay texto copiado. Copia el mensaje y vuelve", Toast.LENGTH_LONG).show()
    }
    OutlinedTextField(texto, { texto = it }, Modifier.fillMaxWidth(), label = { Text("Mensaje o enlace") }, minLines = 3, maxLines = 8)
    Secundario("Revisar", Modifier.fillMaxWidth(), texto.isNotBlank()) { modelo.revisarEnlaces(texto) }
    e.mensaje?.let { m ->
        val enEnlaces = e.enlaces.flatMap { it.informe.hallazgos }.map { it.titulo }.toSet()
        val propios = m.hallazgos.filterNot { it.titulo in enEnlaces }
        if (e.enlaces.isEmpty() || propios.isNotEmpty()) Tarjeta(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Etiqueta(m.nivel, when (m.nivel) { Nivel.PELIGRO -> "Parece una estafa"; Nivel.REVISAR -> "Desconfía de este mensaje"; Nivel.BAJO -> "No reconocí un engaño" })
            propios.forEach {
                Text(it.titulo, Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
                Texto(it.explicacion)
            }
            if (m.nivel == Nivel.BAJO) Texto("Puedo equivocarme. Si te piden plata, claves o un código, confirma llamando tú al número de siempre.", Modifier.padding(top = 8.dp))
        }
        if (m.nivel != Nivel.BAJO) Enlace("Ya respondí o ya di mis datos", tocar = ayuda)
    }
    e.enlaces.forEach { a ->
        Tarjeta(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Etiqueta(
                a.informe.nivel,
                when (a.informe.nivel) { Nivel.PELIGRO -> "No lo abras"; Nivel.REVISAR -> "Ten cuidado"; Nivel.BAJO -> if (a.informe.hallazgos.isEmpty()) "Sin señales de engaño" else "Pocas señales. Confirma antes" },
            )
            Text(Textos.visible(a.sitio, 100), Modifier.padding(top = 4.dp), fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Texto(Textos.visible(a.url, 300))
            a.informe.hallazgos.forEach {
                Text(it.titulo, Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
                Texto(it.explicacion)
            }
            if (a.informe.nivel == Nivel.BAJO)
                Texto("Eso no garantiza que sea segura. Si te pide claves o dinero, sal y entra tú escribiendo la dirección o desde la app oficial.", Modifier.padding(top = 12.dp))
            e.notas[a.url]?.let { Text(it, Modifier.padding(top = 12.dp)) }
            if (a.acortado) {
                Secundario("Ver a dónde lleva", Modifier.padding(top = 12.dp)) { modelo.verDestino(a) }
                Texto("Le pregunta al acortador, que puede registrar una visita. La página final no se abre.")
            }
            if (e.conClave && !a.informe.confirmado) {
                Enlace("Buscarlo en URLhaus") { modelo.buscarEnlace(a) }
                Texto("Esto envía el enlace completo a URLhaus. No lo uses con enlaces privados.")
            }
        }
    }
    if (e.mensaje != null) GuardarMensaje(e.mensajeGuardado, modelo::guardarMensaje)
}

@Composable
private fun GuardarMensaje(guardado: Boolean, guardar: (String) -> Unit) = Tarjeta {
    var quien by rememberSaveable { mutableStateOf("") }
    Subtitulo("Guardar como sospechoso")
    if (guardado) Texto("Guardado. Está en «Llamadas y mensajes».")
    else {
        Texto("Queda una copia en este teléfono. Si pones el número y usas el filtro, también silencio sus llamadas.")
        OutlinedTextField(quien, { quien = it.take(60) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Quién lo mandó (opcional)") }, singleLine = true)
        Secundario("Guardar en Sospechosos", Modifier.padding(top = 10.dp)) { guardar(quien) }
    }
}

@Composable
private fun PantallaHistorial(e: Estado, modelo: Modelo, volver: () -> Unit) = Column(Modifier.fillMaxSize()) {
    val ctx = LocalContext.current
    var confirmar by rememberSaveable { mutableStateOf(false) }
    Barra("Historial de alertas", volver)
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (e.historial.isEmpty()) item {
            Texto(
                if (e.vigilancia) "Todavía no hay alertas. Aquí quedan las que envíe la vigilancia automática."
                else "No hay alertas. Activa la vigilancia automática para que empiece a avisarte.",
            )
        }
        items(e.historial) { a ->
            Surface(
                { if (a.tipo == "revision") modelo.abrirPantalla("revision") else modelo.abrir(a.valor.takeIf { a.tipo == "paquete" }, a.valor.takeIf { a.tipo == "ruta" }) }, Modifier.fillMaxWidth(),
                enabled = a.tipo !in setOf("prueba", "nota"),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Texto(hora(ctx, a.cuando))
                    Text(a.titulo, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    Texto(a.texto)
                    if (a.tipo !in setOf("prueba", "nota")) Text("Ver detalle", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (e.historial.isNotEmpty()) item { Enlace("Vaciar historial") { confirmar = true } }
    }
    if (confirmar) Confirmar(
        "¿Vaciar el historial?", "Se borran ${plural(e.historial.size, "alerta", "alertas")}. No se puede deshacer.", "Vaciar",
        { confirmar = false }) { modelo.vaciarHistorial() }
}

@Composable
private fun PantallaAjustes(e: Estado, modelo: Modelo, volver: () -> Unit) = Hoja("Ajustes y respaldo", volver) {
    val ctx = LocalContext.current
    var clave by rememberSaveable { mutableStateOf("") }
    var confirmar by rememberSaveable { mutableStateOf(false) }
    val guardar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(modelo::exportar) }
    val traer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(modelo::importar) }
    val xiaomi = esXiaomi()
    val portapapeles = LocalClipboardManager.current

    AjusteCandado(e, modelo)
    Tarjeta {
        Subtitulo("Que el teléfono no cierre la vigilancia")
        Text(if (e.bateriaLibre) "Batería sin restricción: listo" else "Batería sin restricción: falta", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
        if (!e.bateriaLibre) {
            Texto("Busca Centinela en la lista y elige «No optimizar» o «Sin restricciones».")
            Secundario("Abrir ajustes de batería", Modifier.padding(top = 8.dp)) { abrir(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
        if (xiaomi) {
            Text("Inicio automático", Modifier.padding(top = 16.dp), fontWeight = FontWeight.SemiBold)
            Texto("Actívalo para Centinela. Sin esto no arranca al encender el teléfono ni puede avisarte si la cierran. No puedo comprobar si ya está hecho.")
            Secundario("Abrir inicio automático", Modifier.padding(top = 8.dp)) {
                abrir(ctx, Intent().setComponent(ComponentName(
                    "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity",
                )))
            }
            Text("Candado en recientes", Modifier.padding(top = 16.dp), fontWeight = FontWeight.SemiBold)
            Texto("Abre las apps recientes, mantén presionada Centinela y toca el candado.")
        }
    }
    Tarjeta {
        Subtitulo("Respaldo")
        Texto("Guarda en un archivo las apps de confianza, la memoria de cambios, el historial y la lista de llamadas y mensajes, para recuperarlos si reinstalas. No incluye la clave de abuse.ch. Es un archivo legible: guárdalo donde solo tú lo veas.")
        Secundario("Guardar respaldo", Modifier.fillMaxWidth().padding(top = 10.dp)) { guardar.launch("centinela-respaldo.json") }
        Secundario("Recuperar respaldo", Modifier.fillMaxWidth().padding(top = 8.dp)) { traer.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
    }
    Tarjeta {
        Subtitulo("Versión de Centinela")
        Texto(e.novedad?.let { "Hay una nueva: ${it.nombre}. ${it.cambios}" } ?: "Busco sola una vez al día y te aviso. No se instala nada sin ti.")
        Secundario(if (e.novedad == null) "Buscar versión nueva" else "Ver la descarga", Modifier.fillMaxWidth().padding(top = 10.dp)) {
            if (e.novedad == null) modelo.buscarVersion(true) else abrir(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(Versiones.PAGINA)))
        }
    }
    Tarjeta {
        Subtitulo("Diagnóstico")
        Texto("Si algo falla, copia este resumen y mándaselo a quien te ayuda. Lleva el modelo del teléfono y los cierres de Centinela, no tus apps ni tus archivos.")
        Secundario("Copiar diagnóstico", Modifier.fillMaxWidth().padding(top = 10.dp)) {
            portapapeles.setText(AnnotatedString(modelo.diagnostico()))
            Toast.makeText(ctx, "Diagnóstico copiado", Toast.LENGTH_SHORT).show()
        }
    }
    Tarjeta {
        Subtitulo("Virus conocidos en línea")
        if (e.conClave) {
            Texto("Activa. Consulto en MalwareBazaar la huella de los instaladores, de los archivos sospechosos y de las apps que no son de tienda. Nunca envío el archivo, pero esas consultas quedan ligadas a tu clave.")
            e.problemaNube?.let { Text("La última consulta falló: $it.", color = Nivel.REVISAR.color()) }
            Enlace("Apagar y borrar la clave") { confirmar = true }
        } else {
            Texto("Opcional y apagada. Sin clave, Centinela solo se conecta para bajar la lista de apps espía, ver si hay una versión nueva y, si tú lo pides, para ver a dónde lleva un enlace acortado. La clave es gratis para uso personal.")
            Enlace("Conseguir la clave") { abrir(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://auth.abuse.ch/"))) }
            OutlinedTextField(
                clave, { clave = it }, Modifier.fillMaxWidth(), label = { Text("Clave de abuse.ch") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            Secundario("Guardar clave", Modifier.padding(top = 10.dp), clave.isNotBlank()) { modelo.guardarClave(clave); clave = "" }
        }
    }
    Tarjeta {
        Subtitulo("Lista de apps espía")
        Texto(
            (if (e.fechaLista == 0L) "Uso la que vino con la app." else "Actualizada: ${hora(ctx, e.fechaLista)}.") +
                " Se renueva cada semana cuando abres Centinela o si la vigilancia está activa.",
        )
        Enlace(if (e.actualizandoLista) "Actualizando…" else "Actualizar ahora", !e.actualizandoLista) { modelo.actualizarLista() }
        Texto("Fuente: Echap, stalkerware-indicators, licencia CC BY 4.0.")
    }
    if (e.respaldo != null) Confirmar(
        "¿Recuperar este respaldo?",
        (if (e.respaldoApps.isEmpty()) "No marca ninguna app como de confianza." else "Vas a confiar en: ${e.respaldoApps.joinToString(", ")}.") +
            e.respaldo.llamadas.let { (n, p) -> if (n + p > 0) " También trae ${plural(n, "número o mensaje guardado", "números y mensajes guardados")} y ${plural(p, "prefijo bloqueado", "prefijos bloqueados")}." else "" } +
            " Acéptalo solo si lo guardaste tú.",
        "Recuperar", modelo::rechazarRespaldo,
    ) { modelo.aceptarRespaldo() }
    if (confirmar) Confirmar("¿Borrar la clave?", "Dejaré de consultar en línea. Puedes volver a ponerla después.", "Borrar", { confirmar = false }) { modelo.guardarClave("") }
}
