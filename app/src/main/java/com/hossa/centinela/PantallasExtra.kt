package com.hossa.centinela

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hossa.centinela.nucleo.Nivel

@Composable
fun PantallaEnlaces(e: Estado, modelo: Modelo, volver: () -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    var texto by rememberSaveable { mutableStateOf(e.textoEnlace) }
    LaunchedEffect(e.textoEnlace) { if (e.textoEnlace.isNotEmpty()) texto = e.textoEnlace }
    TextButton(volver) { Text("Volver") }
    Text("Revisar un enlace", fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Texto("Pega el mensaje completo, no solo el enlace: el texto también da pistas. O compártelo con Centinela desde WhatsApp, Mensajes o el navegador. Se revisa en el teléfono y no se abre.")
    OutlinedTextField(texto, { texto = it }, Modifier.fillMaxWidth(), label = { Text("Mensaje o enlace") }, minLines = 3, maxLines = 8)
    Button({ modelo.revisarEnlaces(texto) }, Modifier.fillMaxWidth(), enabled = texto.isNotBlank()) { Text("Revisar") }
    if (e.enlacesRevisados && e.enlaces.isEmpty()) Texto("No encontré ningún enlace en ese texto.")
    e.enlaces.forEach { a ->
        Tarjeta {
            Text(a.sitio, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Text(
                if (a.informe.hallazgos.isEmpty()) "Sin señales de engaño" else "${a.informe.nivel.texto}: ${a.informe.puntaje} de 100",
                color = a.informe.nivel.color(), fontWeight = FontWeight.SemiBold,
            )
            Texto(a.url.take(300))
            a.informe.hallazgos.forEach {
                Text(it.titulo, Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
                Texto(it.explicacion)
            }
            if (a.informe.nivel == Nivel.BAJO) Column(Modifier.padding(top = 12.dp)) {
                Texto("Eso no garantiza que sea segura. Si te pide claves o dinero, sal y entra tú escribiendo la dirección o desde la app oficial.")
            }
            e.notas[a.url]?.let { Text(it, Modifier.padding(top = 12.dp)) }
            if (a.acortado) OutlinedButton({ modelo.verDestino(a) }, Modifier.padding(top = 12.dp)) { Text("Ver a dónde lleva") }
            if (e.conClave && !a.informe.confirmado) {
                TextButton({ modelo.buscarEnlace(a) }) { Text("Buscarlo en URLhaus") }
                Texto("Esto sí envía el enlace completo a URLhaus. No lo uses con enlaces privados.")
            }
        }
    }
}

@Composable
fun PantallaHistorial(e: Estado, modelo: Modelo, volver: () -> Unit) = LazyColumn(
    Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    item { TextButton(volver) { Text("Volver") } }
    item { Text("Historial de alertas", fontSize = 26.sp, fontWeight = FontWeight.Bold) }
    if (e.historial.isEmpty()) item {
        Texto(
            if (e.vigilancia) "Todavía no hay alertas. Aquí quedan las que envíe la vigilancia automática."
            else "No hay alertas. Activa la vigilancia automática para que empiece a avisarte.",
        )
    }
    items(e.historial) { a ->
        Tarjeta {
            Column(Modifier.fillMaxWidth().clickable { modelo.abrir(a.valor.takeIf { a.tipo == "paquete" }, a.valor.takeIf { a.tipo == "ruta" }) }) {
                Texto(DateUtils.getRelativeTimeSpanString(a.cuando, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString())
                Text(a.titulo, fontWeight = FontWeight.SemiBold)
                Texto(a.texto)
            }
        }
    }
    if (e.historial.isNotEmpty()) item { TextButton(modelo::vaciarHistorial) { Text("Vaciar historial") } }
}
