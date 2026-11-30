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
import androidx.compose.material.icons.filled.Delete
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
import com.photomed.app.data.Product
import com.photomed.app.i18n.tr

/**
 * Catálogo de productos (reutilizable entre pacientes): elegir el del punto de inyección, añadir uno nuevo, editarlo
 * o quitarlo. Al elegirlo, los puntos marcados en la foto van al tratamiento de ese producto en el día de la foto (se
 * crea solo si no existe).
 */
@Composable
fun ProductCatalogDialog(products: List<Product>, selectedId: String?, onDismiss: () -> Unit, onSave: (Product) -> Unit,
                         onDelete: (Product) -> Unit, onPick: (Product) -> Unit) {
    var editing by remember { mutableStateOf<Product?>(if (products.isEmpty()) Product(name = "") else null) }
    val e = editing
    if (e != null) {
        var name by remember(e) { mutableStateOf(e.name) }; var unit by remember(e) { mutableStateOf(e.unit) }
        var dose by remember(e) { mutableStateOf(e.dosePerPoint) }; var lot by remember(e) { mutableStateOf(e.lot) }
        AlertDialog(onDismissRequest = { if (products.isEmpty()) onDismiss() else editing = null },
            title = { Text(if (e.name.isBlank()) tr("Nuevo producto") else tr("Editar producto")) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Nombre (marca o principio activo)")) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(dose, { dose = it.take(10) }, Modifier.weight(1f), singleLine = true, label = { Text(tr("Dosis por punto")) })
                    OutlinedTextField(unit, { unit = it.take(10) }, Modifier.weight(1f), singleLine = true, label = { Text(tr("Unidad")) })
                }
                OutlinedTextField(lot, { lot = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Lote en uso")) })
                Text(tr("Se guarda para todos los pacientes; la dosis por punto se propone al marcar y se puede cambiar en cada punto."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                val p = e.copy(name = name.trim(), unit = unit.trim(), dosePerPoint = dose.trim(), lot = lot.trim())
                onSave(p); editing = null; if (e.name.isBlank()) onPick(p)
            }) { Text(tr("Guardar")) } },
            dismissButton = { TextButton(onClick = { if (products.isEmpty()) onDismiss() else editing = null }) { Text(tr("Cancelar")) } })
        return
    }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(tr("Producto del punto de inyección")) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            products.forEach { p ->
                Row(Modifier.fillMaxWidth().clickable(onClickLabel = tr("Elegir")) { onPick(p) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(p.id == selectedId, { onPick(p) })
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.bodyLarge)
                        Text(listOfNotNull(p.dosePerPoint.takeIf { it.isNotBlank() }?.let { tr("%1\$s %2\$s por punto", it, p.unit) },
                            p.lot.takeIf { it.isNotBlank() }?.let { tr("lote %1\$s", it) }).joinToString(" · ").ifEmpty { p.unit },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { editing = p }) { Icon(Icons.Default.Edit, tr("Editar %1\$s", p.name)) }
                    IconButton(onClick = { onDelete(p) }) { Icon(Icons.Default.Delete, tr("Quitar %1\$s del catálogo", p.name)) }
                }
                HorizontalDivider()
            }
            TextButton(onClick = { editing = Product(name = "") }, modifier = Modifier.padding(top = 4.dp)) {
                Icon(Icons.Default.Add, null); Text(" " + tr("Añadir producto"))
            }
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar")) } })
}
