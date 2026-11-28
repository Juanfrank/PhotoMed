package com.photomed.app.ui.expediente

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.photomed.app.data.ConsentMethod
import com.photomed.app.data.ConsentPurpose
import com.photomed.app.data.ConsentRecord
import com.photomed.app.data.Expediente
import com.photomed.app.i18n.tr
import java.io.ByteArrayOutputStream
import java.text.DateFormat
import java.util.Date

/**
 * Registro del consentimiento (recomendación 17). Solo informa y deja constancia: no bloquea la cámara ni la
 * exportación. Con un registro vigente se puede ver y revocar; revocar no borra fotos, queda en el historial.
 */
@Composable
fun ConsentDialog(exp: Expediente, current: ConsentRecord?, onDismiss: () -> Unit, onSave: (ConsentRecord, ByteArray?) -> Unit) {
    val viewing = current != null && current.revokedAt == null
    var editing by remember { mutableStateOf(!viewing) }
    val purposes = remember { mutableStateListOf<ConsentPurpose>().apply {
        addAll(current?.takeIf { it.revokedAt == null }?.purposes ?: setOf(ConsentPurpose.CLINICAL)) } }
    var method by remember { mutableStateOf(current?.method ?: ConsentMethod.PAPER) }
    var witness by remember { mutableStateOf(current?.witness ?: "") }
    var representative by remember { mutableStateOf(current?.representative ?: "") }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var live by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Consentimiento de %1\$s", exp.patientName)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (current != null) {
                    val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    Text(if (current.revokedAt != null) tr("Revocado el %1\$s", df.format(Date(current.revokedAt)))
                        else tr("Registrado el %1\$s · %2\$s · texto v%3\$s", df.format(Date(current.signedAt)), current.method.label, current.textVersion),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(tr("Finalidades autorizadas"), style = MaterialTheme.typography.titleSmall)
                ConsentPurpose.entries.forEach { p ->
                    Row(Modifier.fillMaxWidth().toggleable(p in purposes, enabled = editing, role = Role.Checkbox) {
                        if (it) purposes.add(p) else purposes.remove(p) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(p in purposes, null, enabled = editing); Text(p.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (editing) {
                    Text(tr("Cómo se obtuvo"), style = MaterialTheme.typography.titleSmall)
                    ConsentMethod.entries.forEach { m ->
                        Row(Modifier.fillMaxWidth().selectable(method == m, role = Role.RadioButton) { method = m },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(method == m, null); Text(m.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedTextField(witness, { witness = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(if (method == ConsentMethod.VERBAL) tr("Testigo") else tr("Profesional que lo recoge")) })
                    OutlinedTextField(representative, { representative = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(tr("Representante legal y relación (si aplica)")) })
                    if (method == ConsentMethod.SIGNATURE) {
                        Text(tr("Firma del paciente o representante"), style = MaterialTheme.typography.titleSmall)
                        Canvas(Modifier.fillMaxWidth().height(140.dp).background(Color.White)
                            .border(1.dp, MaterialTheme.colorScheme.outline).onSizeChanged { padSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(onDragStart = { live = listOf(it) }, onDragEnd = { strokes.add(live); live = emptyList() }) { ch, _ ->
                                    live = live + ch.position
                                }
                            }) {
                            (strokes + listOf(live)).forEach { s ->
                                if (s.size > 1) drawPath(Path().apply { moveTo(s[0].x, s[0].y); s.drop(1).forEach { lineTo(it.x, it.y) } },
                                    Color.Black, style = Stroke(3.dp.toPx()))
                            }
                        }
                        if (strokes.isNotEmpty()) TextButton(onClick = { strokes.clear() }) { Text(tr("Borrar firma")) }
                    }
                    if (ConsentPurpose.CLINICAL !in purposes)
                        Text(tr("Sin la finalidad clínica el expediente figurará sin consentimiento vigente."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Text(tr("Informativo: la app no impide fotografiar ni exportar; deja constancia en el expediente y en los datos de cada foto."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            if (editing) TextButton(enabled = purposes.isNotEmpty() && (method != ConsentMethod.SIGNATURE || strokes.isNotEmpty() || current?.hasSignature == true),
                onClick = {
                    val png = if (method == ConsentMethod.SIGNATURE && strokes.isNotEmpty()) signaturePng(strokes, padSize) else null
                    onSave(ConsentRecord(purposes.toSet(), method, System.currentTimeMillis(), witness = witness.trim(),
                        representative = representative.trim(), hasSignature = png != null), png)
                }) { Text(tr("Guardar")) }
            else TextButton(onClick = { editing = true }) { Text(tr("Modificar")) }
        },
        dismissButton = {
            Row {
                if (viewing && current != null) TextButton(onClick = { onSave(current.copy(revokedAt = System.currentTimeMillis()), null) }) {
                    Text(tr("Revocar"), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text(tr("Cerrar")) }
            }
        },
    )
}

/** Firma a PNG (fondo blanco, trazo negro) para guardarla en la carpeta privada del expediente. */
internal fun signaturePng(strokes: List<List<Offset>>, size: IntSize): ByteArray {
    val w = size.width.coerceAtLeast(1); val h = size.height.coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp); c.drawColor(android.graphics.Color.WHITE)
    val p = Paint().apply { color = android.graphics.Color.BLACK; strokeWidth = h / 40f + 2f; style = Paint.Style.STROKE; isAntiAlias = true
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    strokes.filter { it.size > 1 }.forEach { s ->
        val path = android.graphics.Path().apply { moveTo(s[0].x, s[0].y); s.drop(1).forEach { lineTo(it.x, it.y) } }
        c.drawPath(path, p)
    }
    return ByteArrayOutputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it); bmp.recycle(); it.toByteArray() }
}
