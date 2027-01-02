package com.hossa.centinela

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hossa.centinela.nucleo.Decision
import com.hossa.centinela.nucleo.Nivel
import com.hossa.centinela.nucleo.ReglasLlamada
import com.hossa.centinela.nucleo.Sospechoso
import com.hossa.centinela.nucleo.Telefonos
import com.hossa.centinela.nucleo.Textos

@Composable
fun Interruptor(titulo: String, detalle: String, puesto: Boolean, grande: Boolean = false, cambiar: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(puesto, role = Role.Switch, onValueChange = cambiar).padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(titulo, fontSize = if (grande) 17.sp else 16.sp, fontWeight = FontWeight.SemiBold)
        Texto(detalle)
    }
    Switch(puesto, null)
}

@Composable
fun PantallaSospechosos(e: Estado, modelo: Modelo, revisarMensaje: () -> Unit, volver: () -> Unit) = Column(Modifier.fillMaxSize()) {
    var vaciar by rememberSaveable { mutableStateOf(false) }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { it?.let(modelo::exportarSospechosos) }
    val orden = e.sospechosos.sortedByDescending { it.ultima }
    val mensajes = orden.filter { !it.llamada }
    val frenadas = orden.filter { it.llamada && it.decision == Decision.VISTO && it.frenadas > 0 }
    val otras = orden.filter { it.llamada && it.decision == Decision.VISTO && it.frenadas == 0 }
    val bloqueados = orden.filter { it.llamada && it.decision == Decision.BLOQUEADO }
    val confiables = orden.filter { it.llamada && it.decision == Decision.CONFIABLE }
    Barra("Llamadas y mensajes", volver)
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TarjetaLlamadas(e, modelo) }
        item {
            Tarjeta {
                Subtitulo("Mensajes")
                Texto("Mantén presionado el mensaje, toca «Compartir» y elige Centinela. También puedes copiarlo y pegarlo aquí. Si parece estafa, lo puedes guardar.")
                Secundario("Revisar un mensaje", Modifier.padding(top = 10.dp), tocar = revisarMensaje)
            }
        }
        seccion("Silenciadas", "No sonaron. Decide qué hacer con cada número.", frenadas, modelo)
        seccion("Mensajes guardados", "Son tu prueba si necesitas denunciar.", mensajes, modelo)
        seccion("Te llamaron y no los tienes", "Sonaron normal. Estar aquí no quiere decir que sean estafa.", otras, modelo)
        seccion("Bloqueados", "Se cortan antes de sonar.", bloqueados, modelo)
        seccion("De confianza", "Siempre suenan.", confiables, modelo)
        item { Agregar(e, modelo) }
        item {
            Tarjeta {
                Subtitulo("Qué se guarda")
                Texto("Solo en este teléfono. Las llamadas que no decidas se borran a los 90 días. Los mensajes se quedan hasta que los borres. El número que ves puede ser falso, así que esta lista no prueba quién llamó.")
                if (orden.isNotEmpty()) {
                    Secundario("Exportar la lista", Modifier.padding(top = 10.dp)) { exportar.launch("centinela-sospechosos.txt") }
                    Enlace("Vaciar lo no decidido") { vaciar = true }
                }
            }
        }
    }
    if (vaciar) Confirmar(
        "¿Vaciar la lista?", "Se borran las llamadas y los mensajes que no marcaste para conservar. Quedan los bloqueados y los de confianza.", "Vaciar",
        { vaciar = false }) { modelo.vaciarSospechosos() }
}

@Composable
private fun TarjetaLlamadas(e: Estado, modelo: Modelo) = Tarjeta {
    val ctx = LocalContext.current
    val f = e.filtros
    var avisar by rememberSaveable { mutableStateOf(false) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        modelo.refrescar()
        if (Filtro.elegida(ctx)) modelo.filtrar { it.copy(activo = true) }
        else Toast.makeText(ctx, "Sin elegir a Centinela, Android no le deja ver las llamadas", Toast.LENGTH_LONG).show()
    }
    val funciona = f.activo && e.filtroElegido
    Interruptor(
        "Filtro de llamadas",
        when {
            !Filtro.disponible(ctx) -> "Este teléfono no permite filtrar llamadas."
            funciona -> "Activo. Te digo qué se sabe de los números que no tienes en contactos. Si te están llamando, baja las notificaciones para verlo."
            f.activo -> "Detenido: otra app filtra las llamadas ahora."
            else -> "Apagado. Te avisa si un número no está en tus contactos y bloquea los que elijas."
        },
        funciona, grande = true,
    ) { si ->
        when {
            !si -> modelo.filtrar { it.copy(activo = false) }
            Filtro.elegida(ctx) -> modelo.filtrar { it.copy(activo = true) }
            Filtro.disponible(ctx) -> pedir.launch(Filtro.pedir(ctx))
        }
    }
    if (!funciona) Texto("Android deja que una sola app haga esto: si usas Truecaller u otra, dejará de filtrar. El identificador de Google normalmente sigue funcionando, pero compruébalo en tu teléfono. No pido permiso para leer tus contactos.", Modifier.padding(top = 4.dp))
    else {
        if (!e.permisoAvisos) Text("No puedo avisarte: faltan las notificaciones.", color = Nivel.REVISAR.color())
        Text("Silenciar sin colgar", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Texto("No suena, pero verás la llamada en pantalla y queda en tu registro. Si insisten en menos de cinco minutos, suena.")
        Interruptor("Del exterior", "Números que no son de Colombia.", f.exterior) { si -> modelo.filtrar { it.copy(exterior = si) } }
        Interruptor("Números ocultos", "Los que no dejan ver quién llama. Algunos hospitales llaman así.", f.ocultas) { si -> modelo.filtrar { it.copy(ocultas = si) } }
        Interruptor("Todo el que no esté en contactos", "Incluye los números ocultos.", f.desconocidas) { si -> if (si) avisar = true else modelo.filtrar { it.copy(desconocidas = false) } }
    }
    if (avisar) Confirmar(
        "¿Silenciar a todos los desconocidos?", "También se silencian el médico, un domicilio, el colegio o el banco si no los tienes guardados. Revisa esta lista seguido.",
        "Silenciar", { avisar = false }) { modelo.filtrar { it.copy(desconocidas = true) } }
}

private fun LazyListScope.seccion(titulo: String, detalle: String, lista: List<Sospechoso>, modelo: Modelo) {
    if (lista.isEmpty()) return
    item { Titulo("$titulo (${lista.size})", detalle) }
    items(lista, key = { it.id }) { Ficha(it, modelo) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ficha(s: Sospechoso, modelo: Modelo) = Tarjeta {
    val ctx = LocalContext.current
    var borrar by rememberSaveable { mutableStateOf(false) }
    val oculto = s.id == ReglasLlamada.OCULTO
    Text(
        when { oculto -> "Número oculto"; s.llamada -> Telefonos.legible(s.id); s.quien.isEmpty() -> "Mensaje sin remitente"; else -> Textos.visible(s.quien, 60) },
        fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
    )
    if (s.llamada) {
        if (!oculto) Texto(Telefonos.describir(s.id))
        if (s.veces > 0) Texto("${plural(s.veces, "llamada", "llamadas")}. La última, ${hora(ctx, s.ultima)}.")
        if (s.veces >= 4 && s.decision == Decision.VISTO && !oculto) Etiqueta(Nivel.REVISAR, "Insiste mucho: piensa en bloquearlo")
    } else {
        Texto("Guardado ${hora(ctx, s.primera)}")
        Text(Textos.visible(s.texto, 400), Modifier.padding(top = 6.dp))
    }
    if (s.motivos.isNotEmpty() && s.decision == Decision.VISTO) Texto("Por qué: ${s.motivos.joinToString("; ")}.", Modifier.padding(top = 4.dp))
    FlowRow {
        if (s.llamada && !oculto) {
            if (s.decision != Decision.BLOQUEADO) Enlace("Bloquear") { modelo.decidir(s.id, Decision.BLOQUEADO) }
            if (s.decision != Decision.CONFIABLE) Enlace("Es de confianza") { modelo.decidir(s.id, Decision.CONFIABLE) }
        }
        if (!s.llamada && Telefonos.esNumero(s.quien)) Enlace("Bloquear sus llamadas") { modelo.bloquear(s.quien) }
        if (s.decision == Decision.VISTO) Enlace(if (s.conservar) "No conservar" else "Conservar") { modelo.conservar(s.id, !s.conservar) }
        Enlace(if (s.decision == Decision.VISTO) "Borrar" else "Quitar") { if (s.llamada) modelo.borrarSospechoso(s.id) else borrar = true }
    }
    if (borrar) Confirmar("¿Borrar este mensaje?", "Si piensas denunciar, es tu prueba. No se puede recuperar.", "Borrar", { borrar = false }) { modelo.borrarSospechoso(s.id) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Agregar(e: Estado, modelo: Modelo) = Tarjeta {
    var numero by rememberSaveable { mutableStateOf("") }
    Subtitulo("Bloquear un número o prefijo")
    Texto("Un prefijo corta todo lo que empiece así: 601777 o +58, por ejemplo. Solo funciona con el filtro activo y con números que no tengas en contactos.")
    OutlinedTextField(
        numero, { numero = it.take(20) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Número o prefijo") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
    )
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Secundario("Bloquear número", activo = Telefonos.esNumero(numero)) { modelo.bloquear(numero); numero = "" }
        Secundario("Bloquear prefijo", activo = Telefonos.prefijo(numero) != null) { modelo.prefijo(numero, true); numero = "" }
    }
    if (e.filtros.prefijos.isNotEmpty()) Text("Prefijos bloqueados", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
    e.filtros.prefijos.sorted().forEach { p -> Enlace("$p  ·  Quitar") { modelo.prefijo(p, false) } }
    Texto("Para no recibir SMS o WhatsApp de ese número, bloquéalo también en esa app.", Modifier.padding(top = 8.dp))
}
