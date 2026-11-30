package com.photomed.app.ui.gallery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import com.photomed.app.data.Lesion
import com.photomed.app.i18n.tr
import com.photomed.app.ui.formatDate

/**
 * Lesión de la marca (como el catálogo de productos): las del paciente para elegir, una nueva con su descripción o
 * editar la descripción. El número lo pone la app y no se reutiliza.
 */
@Composable
fun LesionPickerDialog(lesions: List<Lesion>, next: Int, selected: Int?, onDismiss: () -> Unit,
                       onPick: (Int) -> Unit, onCreate: (String) -> Unit, onRename: (Lesion, String) -> Unit) {
    var editing by remember { mutableStateOf<Lesion?>(null) }
    var creating by remember { mutableStateOf(lesions.isEmpty()) }
    val e = editing
    if (creating || e != null) {
        var label by remember(e, creating) { mutableStateOf(e?.label ?: "") }
        AlertDialog(onDismissRequest = { if (lesions.isEmpty()) onDismiss() else { creating = false; editing = null } },
            title = { Text(if (e != null) tr("Editar %1\$s", e.code) else tr("Nueva lesión L%1\$d", next)) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(label, { label = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Descripción (opcional)")) })
                Text(tr("Por ejemplo: lunar del hombro, cicatriz, mancha. El número sigue a la lesión en todas las fotos."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } },
            confirmButton = { TextButton(onClick = {
                if (e != null) onRename(e, label.trim()) else onCreate(label.trim())
                creating = false; editing = null
            }) { Text(tr("Guardar")) } },
            dismissButton = { TextButton(onClick = { if (lesions.isEmpty()) onDismiss() else { creating = false; editing = null } }) { Text(tr("Cancelar")) } })
        return
    }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(tr("Lesión de la marca")) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            lesions.sortedBy { it.number }.forEach { l ->
                Row(Modifier.fillMaxWidth().clickable(onClickLabel = tr("Elegir")) { onPick(l.number) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(l.number == selected, { onPick(l.number) })
                    Column(Modifier.weight(1f)) {
                        Text(listOf(l.code, l.label).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
                        Text(listOfNotNull(l.zone.label, tr("desde %1\$s", formatDate(l.createdAt)),
                            l.observations.lastOrNull()?.diameterMm?.takeIf { it.isNotBlank() }?.let { "$it mm" }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { editing = l }) { Icon(Icons.Default.Edit, tr("Editar %1\$s", l.code)) }
                }
                HorizontalDivider()
            }
            TextButton(onClick = { creating = true }, modifier = Modifier.padding(top = 4.dp)) {
                Icon(Icons.Default.Add, null); Text(" " + tr("Nueva lesión L%1\$d", next))
            }
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar")) } })
}
