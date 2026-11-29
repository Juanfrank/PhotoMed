package com.photomed.app.ui.expediente

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.photomed.app.data.InjectionPoint
import com.photomed.app.data.Treatment
import com.photomed.app.data.Zone
import com.photomed.app.i18n.tr
import com.photomed.app.ui.camera.GuideArtByZone
import kotlin.math.hypot

/**
 * Mapa de inyección (recomendación 34): sobre el dibujo de cada zona tratada, el profesional marca los puntos y la
 * dosis de cada uno. Es registro: la app no sugiere puntos ni dosis. Se muestra en la ventana de la app (sin diálogo a
 * pantalla completa).
 */
@Composable
fun InjectionMapOverlay(t: Treatment, onDone: (Treatment) -> Unit) {
    val zones = t.zones.filter { GuideArtByZone.containsKey(it.id) }.ifEmpty { t.zones.toList() }
    var zone by remember { mutableStateOf(zones.firstOrNull()) }
    var points by remember { mutableStateOf(t.points) }
    var pending by remember { mutableStateOf<Offset?>(null) }
    var defaultDose by remember { mutableStateOf("") }
    androidx.activity.compose.BackHandler { onDone(t.copy(points = points)) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().navigationBarsPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Puntos de inyección · %1\$s", t.product), style = MaterialTheme.typography.titleLarge)
        Text(tr("Toque para marcar un punto con su dosis; toque un punto para quitarlo. Es el registro del profesional: la app no sugiere puntos ni dosis."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(zones) { z -> FilterChip(z == zone, { zone = z }, label = { Text(z.label + (points.count { it.zone == z }.takeIf { it > 0 }?.let { " ($it)" } ?: "")) }) }
        }
        val z = zone
        if (z == null) Text(tr("Elija primero las zonas tratadas."))
        else Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.aspectRatio(3f / 4f).background(Color(0xFF263238))
                .semantics { contentDescription = tr("Dibujo de %1\$s con %2\$d puntos", z.label, points.count { it.zone == z }) }
                .pointerInput(z, points) {
                    detectTapGestures { o ->
                        val x = o.x / size.width; val y = o.y / size.height
                        val hit = points.filter { it.zone == z }.minByOrNull { hypot((it.x - x) * size.width, (it.y - y) * size.height) }
                            ?.takeIf { hypot((it.x - x) * size.width, (it.y - y) * size.height) < 24.dp.toPx() }
                        if (hit != null) points = points - hit else pending = Offset(x, y)
                    }
                }) {
                GuideArtByZone[z.id]?.let { Image(painterResource(it.drawable), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                Canvas(Modifier.fillMaxSize()) {
                    points.filter { it.zone == z }.forEachIndexed { i, p ->
                        val c = Offset(p.x * size.width, p.y * size.height)
                        drawCircle(Color.Black.copy(alpha = 0.6f), 11.dp.toPx(), c)
                        drawCircle(Color(0xFFFFD54F), 8.dp.toPx(), c)
                        drawCircle(Color.White, 8.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
                        // solo el número (la dosis, en la leyenda de abajo: las etiquetas se pisaban)
                        drawContext.canvas.nativeCanvas.drawText("${i + 1}", c.x, c.y + 4.dp.toPx(), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.BLACK; textSize = 11.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true })
                    }
                }
            }
        }
        // leyenda: número y dosis de cada punto de la zona
        z?.let { zz -> points.filter { it.zone == zz }.takeIf { it.isNotEmpty() }?.let { ps ->
            Text(ps.mapIndexed { i, p -> "${i + 1}: " + p.dose.ifBlank { "—" } }.joinToString("   "), style = MaterialTheme.typography.bodyMedium)
        } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("%1\$d puntos", points.size), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { onDone(t.copy(points = points)) }) { Text(tr("Listo")) }
        }
    }
    pending?.let { o ->
        var dose by remember(o) { mutableStateOf(defaultDose) }
        AlertDialog(onDismissRequest = { pending = null },
            title = { Text(tr("Dosis del punto")) },
            text = { OutlinedTextField(dose, { dose = it.take(12) }, singleLine = true, label = { Text(tr("Dosis (p. ej. 4 U, 0,1 ml)")) }) },
            confirmButton = { TextButton(onClick = {
                zone?.let { points = points + InjectionPoint(it, o.x, o.y, dose.trim()) }; defaultDose = dose.trim(); pending = null
            }) { Text(tr("Añadir")) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(tr("Cancelar")) } })
    }
}

/** Puntos de inyección y su recuento por zona, para el informe (recomendación 34). */
fun injectionSummary(t: Treatment): String =
    t.points.groupBy { it.zone }.entries.joinToString("; ") { (z, ps) -> "${z.label}: " + tr("%1\$d puntos", ps.size) +
        ps.mapNotNull { it.dose.takeIf { d -> d.isNotBlank() } }.takeIf { it.isNotEmpty() }?.let { " (${it.joinToString(", ")})" }.orEmpty() }
