package com.photomed.app.ui.expediente

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import com.photomed.app.data.Treatment
import com.photomed.app.data.Zone
import com.photomed.app.data.ZoneCategory
import com.photomed.app.i18n.tr
import com.photomed.app.ui.formatDate

/** Tratamientos del expediente (recomendación 25): el último arriba, con su control; «Añadir». */
@Composable
fun TreatmentsCard(list: List<Treatment>, onAdd: () -> Unit, onOpen: (Treatment) -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Vaccines, null, tint = MaterialTheme.colorScheme.primary)
                Text(if (list.isEmpty()) tr("Tratamientos") else tr("Tratamientos (%1\$d)", list.size), style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).padding(start = 8.dp))
                TextButton(onClick = onAdd) { Icon(Icons.Default.Add, null); Text(" " + tr("Registrar")) }
            }
            if (list.isEmpty()) Text(tr("Registre el tratamiento para ver las fotos como «día N» tras él y programar el control."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            list.sortedByDescending { it.at }.take(4).forEach { t ->
                Column(Modifier.fillMaxWidth().clickable(onClickLabel = tr("Editar")) { onOpen(t) }.padding(vertical = 4.dp)) {
                    Text(listOf(formatDate(t.at), t.product, "${t.dose} ${t.unit}".trim()).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium)
                    val sub = listOfNotNull(t.zones.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.label },
                        t.lot.takeIf { it.isNotBlank() }?.let { tr("lote %1\$s", it) },
                        t.controlAt?.let { tr("control: %1\$s", formatDate(it)) })
                    if (sub.isNotEmpty()) Text(sub.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Días de control habituales tras el tratamiento. */
val CONTROL_DAYS = listOf(7, 14, 30, 90)

/** Registro o edición de un tratamiento. Solo registra lo que anota el profesional (no sugiere dosis). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TreatmentDialog(initial: Treatment?, previousProducts: List<String>, onDismiss: () -> Unit, onDelete: (() -> Unit)?,
                    onEditPoints: ((Treatment) -> Unit)? = null, onSave: (Treatment) -> Unit) {
    var at by remember { mutableStateOf(initial?.at ?: System.currentTimeMillis()) }
    var product by remember { mutableStateOf(initial?.product ?: "") }
    var dose by remember { mutableStateOf(initial?.dose ?: "") }
    var unit by remember { mutableStateOf(initial?.unit ?: "U") }
    var lot by remember { mutableStateOf(initial?.lot ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var zones by remember { mutableStateOf(initial?.zones ?: emptySet()) }
    var controlDays by remember { mutableStateOf(initial?.controlAt?.let { c -> ((c - (initial.at)) / 86_400_000L).toInt() }) }
    var scales by remember { mutableStateOf(initial?.scales ?: emptyMap()) }
    var pickDate by remember { mutableStateOf(false) }
    fun current() = (initial ?: Treatment(at = at, product = "")).copy(at = at, product = product.trim(), dose = dose.trim(), unit = unit.trim(),
        lot = lot.trim(), zones = zones, notes = notes.trim(), controlAt = controlDays?.let { at + it * 86_400_000L }, scales = scales)
    if (pickDate) com.photomed.app.ui.components.DateTimePickerDialog(at, onDismiss = { pickDate = false }, onPick = { at = it; pickDate = false },
        title = tr("Fecha del tratamiento"))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) tr("Registrar tratamiento") else tr("Tratamiento")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { pickDate = true }) { Text(tr("Fecha: %1\$s", formatDate(at))) }
                OutlinedTextField(product, { product = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Producto o procedimiento")) })
                val sugg = previousProducts.filter { it.isNotBlank() && it != product && (product.isBlank() || it.contains(product, true)) }.take(4)
                if (sugg.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    sugg.forEach { p -> androidx.compose.material3.AssistChip(onClick = { product = p }, label = { Text(p) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(dose, { dose = it.take(12) }, Modifier.weight(1f), singleLine = true, label = { Text(tr("Dosis")) })
                    OutlinedTextField(unit, { unit = it.take(10) }, Modifier.weight(1f), singleLine = true, label = { Text(tr("Unidad")) })
                }
                OutlinedTextField(lot, { lot = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Lote")) })
                Text(tr("Zonas tratadas"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Zone.entries.filter { it.category != ZoneCategory.FREE }.forEach { z ->
                        FilterChip(z in zones, { zones = if (z in zones) zones - z else zones + z }, label = { Text(z.label) })
                    }
                }
                Text(tr("Control"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(controlDays == null, { controlDays = null }, label = { Text(tr("Sin control")) })
                    CONTROL_DAYS.forEach { d -> FilterChip(controlDays == d, { controlDays = d }, label = { Text(tr("%1\$d días", d)) }) }
                }
                ScalesEditor(scales) { scales = it }
                OutlinedTextField(notes, { notes = it.take(500) }, Modifier.fillMaxWidth(), label = { Text(tr("Notas")) })
                if (onEditPoints != null) TextButton(onClick = { onEditPoints(current()) }, enabled = product.isNotBlank() && zones.isNotEmpty()) {
                    Text(if (initial?.points.isNullOrEmpty()) tr("Marcar puntos de inyección") else tr("Puntos de inyección (%1\$d)", initial!!.points.size))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(current()) }, enabled = product.isNotBlank()) { Text(tr("Guardar")) } },
        dismissButton = {
            Row {
                onDelete?.let { TextButton(onClick = it) { Text(tr("Eliminar"), color = MaterialTheme.colorScheme.error) } }
                TextButton(onClick = onDismiss) { Text(tr("Cancelar")) }
            }
        },
    )
}

/**
 * Escalas clínicas que anota el profesional (recomendación 34): GAIS (mejoría global, 1–5) y WSRS (gravedad del surco,
 * 1–5) por defecto, o cualquier otra con su nombre. La app no las calcula ni las sugiere (uso previsto).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScalesEditor(scales: Map<String, String>, onChange: (Map<String, String>) -> Unit) {
    Text(tr("Escalas (valoración del profesional)"), style = MaterialTheme.typography.titleSmall)
    listOf("GAIS", "WSRS").forEach { name ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
            // fila simple: un FlowRow dentro de una Row entra en bucle de medida en los diálogos (medida intrínseca)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).forEach { v ->
                    FilterChip(scales[name] == "$v", { onChange(if (scales[name] == "$v") scales - name else scales + (name to "$v")) }, label = { Text("$v") })
                }
            }
        }
    }
    var other by remember { mutableStateOf("") }; var otherVal by remember { mutableStateOf("") }
    scales.filterKeys { it != "GAIS" && it != "WSRS" }.forEach { (k, v) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$k: $v", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { onChange(scales - k) }) { Text(tr("Quitar")) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(other, { other = it.take(30) }, Modifier.weight(1f), singleLine = true, label = { Text(tr("Otra escala")) })
        OutlinedTextField(otherVal, { otherVal = it.take(10) }, Modifier.weight(0.6f), singleLine = true, label = { Text(tr("Valor")) })
        TextButton(onClick = { onChange(scales + (other.trim() to otherVal.trim())); other = ""; otherVal = "" },
            enabled = other.isNotBlank() && otherVal.isNotBlank()) { Text(tr("Añadir")) }
    }
}
