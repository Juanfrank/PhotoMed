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
                Text(if (active.isEmpty()) tr("Márquelas en la foto (modo anotación, herramienta «Lesión»); cada una conserva su número en todas las visitas.")
                    else active.take(4).joinToString(" · ") { l -> l.code + " " + l.zone.label + (l.observations.lastOrNull()?.diameterMm?.takeIf { it.isNotBlank() }?.let { " $it mm" } ?: "") },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Lista de las lesiones del expediente con su evolución (consulta). Se marcan sobre la foto en el modo anotación
 * (herramienta «Lesión»): cada marca es una observación de esa foto; borrarla la quita. Aquí solo se pueden retirar.
 */
@Composable
fun LesionListDialog(list: List<Lesion>, onDismiss: () -> Unit, onRetire: (Lesion) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(tr("Lesiones marcadas")) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Se marcan en la foto: abra la foto, modo anotación, herramienta «Lesión». Cada marca guarda su número y, si lo anota, el diámetro."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val active = list.filter { it.removedAt == null }
            if (active.isEmpty()) Text(tr("Ninguna todavía."))
            active.sortedBy { it.number }.forEach { l ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(listOf(l.code, l.zone.label, l.label).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                        Text(l.observations.joinToString("   ") { o -> formatDate(o.at) + (o.diameterMm.takeIf { it.isNotBlank() }?.let { " · $it mm" } ?: "") }
                            .ifEmpty { tr("sin observaciones") }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { onRetire(l) }) { Text(tr("Retirar"), color = MaterialTheme.colorScheme.error) }
                }
            }
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar")) } })
}

/**
 * Pestaña «Lesiones» del paciente: cada lesión con su número, zona, primera marca y evolución (fecha y diámetro de
 * cada observación). Se marcan en la foto (modo anotación, herramienta «Lesión»); aquí se consultan y se retiran.
 */
@Composable
fun LesionsTab(list: List<Lesion>, onRetire: (Lesion) -> Unit) {
    val active = list.filter { it.removedAt == null }.sortedBy { it.number }
    val retired = list.filter { it.removedAt != null }.sortedBy { it.number }
    if (active.isEmpty() && retired.isEmpty()) {
        com.photomed.app.ui.components.EmptyState(Icons.Default.Adjust, tr("Sin lesiones marcadas"),
            tr("Abra una foto, entre en el modo anotación y use la herramienta «Lesión» (punto o zona). Cada lesión conserva su número en todas las visitas."))
        return
    }
    var confirm by remember { mutableStateOf<Lesion?>(null) }
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp, 8.dp, 12.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(tr("Se marcan en la foto (modo anotación, herramienta «Lesión»); cada marca es una observación de esa fecha."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(active.size) { i -> LesionCard(active[i], onRetire = { confirm = active[i] }) }
        if (retired.isNotEmpty()) {
            item { Text(tr("Retiradas"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp)) }
            items(retired.size) { i -> LesionCard(retired[i], onRetire = null) }
        }
    }
    confirm?.let { l ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text(tr("¿Retirar %1\$s?", l.code)) },
            text = { Text(tr("Deja de seguirse (p. ej., extirpada). Su historial y sus marcas en las fotos se conservan; el número no se reutiliza.")) },
            confirmButton = { TextButton(onClick = { onRetire(l); confirm = null }) { Text(tr("Retirar"), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(tr("Cancelar")) } })
    }
}

@Composable
private fun LesionCard(l: Lesion, onRetire: (() -> Unit)?) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l.code, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text("  " + listOf(l.zone.label, l.label).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f))
                if (onRetire != null) TextButton(onClick = onRetire) { Text(tr("Retirar"), color = MaterialTheme.colorScheme.error) }
            }
            Text(listOfNotNull(tr("desde %1\$s", formatDate(l.createdAt)), l.removedAt?.let { tr("retirada el %1\$s", formatDate(it)) }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (l.observations.isEmpty()) Text(tr("sin observaciones"), style = MaterialTheme.typography.bodySmall)
            l.observations.sortedBy { it.at }.forEach { o ->
                Text("• " + listOfNotNull(formatDate(o.at), o.diameterMm.takeIf { it.isNotBlank() }?.let { "$it mm" }, o.note.takeIf { it.isNotBlank() })
                    .joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
