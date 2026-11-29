package com.photomed.app.ui.expediente

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.photomed.app.data.Lesion
import com.photomed.app.data.LesionObservation
import com.photomed.app.data.Lesions
import com.photomed.app.data.Zone
import com.photomed.app.i18n.tr
import com.photomed.app.ui.camera.GuideArtByZone
import com.photomed.app.ui.formatDate
import kotlin.math.hypot

/** Lesiones marcadas del expediente (recomendación 37): número, zona y última observación. */
@Composable
fun LesionsCard(list: List<Lesion>, onOpen: () -> Unit) {
    val active = list.filter { it.removedAt == null }
    OutlinedCard(Modifier.fillMaxWidth().clickable(onClickLabel = tr("Abrir el mapa de lesiones"), onClick = onOpen)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Adjust, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(if (active.isEmpty()) tr("Lesiones marcadas") else tr("Lesiones marcadas (%1\$d)", active.size), style = MaterialTheme.typography.titleSmall)
                Text(if (active.isEmpty()) tr("Marque a mano lunares o lesiones a seguir; cada una conserva su número en todas las visitas.")
                    else active.take(4).joinToString(" · ") { l -> l.code + " " + l.zone.label + (l.observations.lastOrNull()?.diameterMm?.takeIf { it.isNotBlank() }?.let { " $it mm" } ?: "") },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Mapa de lesiones sobre el dibujo de cada zona (recomendación 37): tocar un sitio vacío crea una lesión con el siguiente
 * número; tocar una existente abre su ficha (observaciones fechadas, retirar). Todo lo marca el profesional; la app no
 * detecta ni compara. En la ventana de la app (sin diálogo a pantalla completa).
 */
@Composable
fun LesionMapOverlay(initial: List<Lesion>, onDone: (List<Lesion>, String) -> Unit) {
    val zones = Zone.entries.filter { GuideArtByZone.containsKey(it.id) }
    var lesions by remember { mutableStateOf(initial) }
    var zone by remember { mutableStateOf(initial.lastOrNull()?.zone ?: zones.firstOrNull { it == Zone.BACK } ?: zones.first()) }
    var pending by remember { mutableStateOf<Offset?>(null) }
    var open by remember { mutableStateOf<Lesion?>(null) }
    var changes by remember { mutableStateOf(listOf<String>()) }
    fun done() = onDone(lesions, changes.joinToString("; ").ifEmpty { "sin cambios" })
    androidx.activity.compose.BackHandler { done() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().navigationBarsPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Mapa de lesiones"), style = MaterialTheme.typography.titleLarge)
        Text(tr("Toque para marcar una lesión nueva; toque un número para ver o anotar su evolución. Registro del profesional: la app no detecta ni compara lesiones."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val rowState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = zones.indexOf(zone).coerceAtLeast(0))
        LazyRow(state = rowState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(zones) { z -> val n = lesions.count { it.zone == z && it.removedAt == null }
                FilterChip(z == zone, { zone = z }, label = { Text(z.label + if (n > 0) " ($n)" else "") }) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.aspectRatio(3f / 4f).background(Color(0xFF263238))
                .semantics { contentDescription = tr("Dibujo de %1\$s con %2\$d lesiones", zone.label, lesions.count { it.zone == zone && it.removedAt == null }) }
                .pointerInput(zone, lesions) {
                    detectTapGestures { o ->
                        val x = o.x / size.width; val y = o.y / size.height
                        val hit = lesions.filter { it.zone == zone && it.removedAt == null }
                            .minByOrNull { hypot((it.x - x) * size.width, (it.y - y) * size.height) }
                            ?.takeIf { hypot((it.x - x) * size.width, (it.y - y) * size.height) < 24.dp.toPx() }
                        if (hit != null) open = hit else pending = Offset(x, y)
                    }
                }) {
                GuideArtByZone[zone.id]?.let { Image(painterResource(it.drawable), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                Canvas(Modifier.fillMaxSize()) {
                    lesions.filter { it.zone == zone && it.removedAt == null }.forEach { l ->
                        val c = Offset(l.x * size.width, l.y * size.height)
                        drawCircle(Color.Black.copy(alpha = 0.6f), 11.dp.toPx(), c)
                        drawCircle(Color(0xFFFFD180), 8.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                        drawContext.canvas.nativeCanvas.drawText(l.code, c.x + 12.dp.toPx(), c.y - 8.dp.toPx(),
                            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.WHITE; textSize = 13.dp.toPx(); isFakeBoldText = true; setShadowLayer(3f, 0f, 0f, android.graphics.Color.BLACK) })
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("%1\$d lesiones", lesions.count { it.removedAt == null }), Modifier.weight(1f))
            Button(onClick = { done() }) { Text(tr("Listo")) }
        }
    }
    pending?.let { o ->
        var label by remember(o) { mutableStateOf("") }; var diam by remember(o) { mutableStateOf("") }
        val n = Lesions.nextNumber(lesions)
        AlertDialog(onDismissRequest = { pending = null },
            title = { Text(tr("Nueva lesión L%1\$d", n)) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(label, { label = it.take(60) }, singleLine = true, label = { Text(tr("Descripción (opcional)")) })
                OutlinedTextField(diam, { diam = it.take(8) }, singleLine = true, label = { Text(tr("Diámetro medido, mm (opcional)")) })
            } },
            confirmButton = { TextButton(onClick = {
                val now = System.currentTimeMillis()
                lesions = lesions + Lesion(n, zone, o.x, o.y, label.trim(), now,
                    if (diam.isNotBlank()) listOf(LesionObservation(now, diam.trim())) else emptyList())
                changes = changes + "L$n creada"; pending = null
            }) { Text(tr("Añadir")) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(tr("Cancelar")) } })
    }
    open?.let { l ->
        var diam by remember(l) { mutableStateOf("") }; var note by remember(l) { mutableStateOf("") }
        AlertDialog(onDismissRequest = { open = null },
            title = { Text(listOf(l.code, l.zone.label, l.label).filter { it.isNotBlank() }.joinToString(" · ")) },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Marcada el %1\$s", formatDate(l.createdAt)), style = MaterialTheme.typography.bodySmall)
                if (l.observations.isEmpty()) Text(tr("Sin observaciones."), style = MaterialTheme.typography.bodySmall)
                l.observations.forEach { ob -> Text("• " + listOf(formatDate(ob.at), ob.diameterMm.takeIf { it.isNotBlank() }?.let { "$it mm" }, ob.note.takeIf { it.isNotBlank() })
                    .filterNotNull().joinToString(" · "), style = MaterialTheme.typography.bodyMedium) }
                Text(tr("Nueva observación"), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(diam, { diam = it.take(8) }, singleLine = true, label = { Text(tr("Diámetro medido, mm")) })
                OutlinedTextField(note, { note = it.take(200) }, label = { Text(tr("Nota")) })
            } },
            confirmButton = { TextButton(enabled = diam.isNotBlank() || note.isNotBlank(), onClick = {
                lesions = lesions.map { if (it.number == l.number) it.copy(observations = it.observations + LesionObservation(System.currentTimeMillis(), diam.trim(), note.trim())) else it }
                changes = changes + "${l.code} observación"; open = null
            }) { Text(tr("Anotar")) } },
            dismissButton = { Row {
                TextButton(onClick = {
                    lesions = lesions.map { if (it.number == l.number) it.copy(removedAt = System.currentTimeMillis()) else it }
                    changes = changes + "${l.code} retirada"; open = null
                }) { Text(tr("Retirar"), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { open = null }) { Text(tr("Cerrar")) }
            } })
    }
}
