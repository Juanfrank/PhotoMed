package com.photomed.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.photomed.app.data.Backup
import com.photomed.app.data.ClinicalStorage
import com.photomed.app.i18n.tr
import com.photomed.app.ui.LocalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Modo clínico (39) y copias de seguridad cifradas (32), en Ajustes. */
@Composable
fun DataSettings() {
    val context = LocalContext.current
    val repo = LocalRepository.current
    val scope = rememberCoroutineScope()
    var clinical by remember { mutableStateOf(ClinicalStorage.enabled(context)) }
    var confirmClinical by remember { mutableStateOf<Boolean?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    // contraseña pedida para crear (true) o restaurar (false) y el archivo elegido
    var askPassword by remember { mutableStateOf<Pair<Boolean, android.net.Uri>?>(null) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri -> if (uri != null) askPassword = true to uri }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) askPassword = false to uri }

    ListItem(headlineContent = { Text(tr("Modo clínico: fotos solo dentro de PhotoMed")) },
        supportingContent = { Text(tr("Las fotos salen de la galería: otras apps y la copia en la nube no las ven, y Android las cifra con el bloqueo del teléfono. Para sacarlas: compartir, exportar o copia de seguridad.")) },
        trailingContent = { Switch(checked = clinical, onCheckedChange = null) },
        modifier = Modifier.fillMaxWidth().toggleable(clinical, enabled = progress == null, role = Role.Switch) { confirmClinical = it })
    // traslado incompleto: fotos que siguen en el otro almacén
    val behind by androidx.compose.runtime.produceState(0, msg) { value = withContext(Dispatchers.IO) { ClinicalStorage.leftBehind(context) } }
    if (behind > 0) ListItem(headlineContent = { Text(tr("%1\$d fotos sin mover", behind)) },
        supportingContent = { Text(if (clinical) tr("Siguen en la galería: la app no las muestra hasta moverlas.") else tr("Siguen dentro de PhotoMed: la app no las muestra hasta moverlas.")) },
        trailingContent = { TextButton(enabled = progress == null, onClick = {
            progress = 0f
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { ClinicalStorage.moveRemaining(context, repo) { i, n -> progress = if (n > 0) i / n.toFloat() else 1f } }.getOrNull() }
                progress = null
                msg = r?.let { tr("Movidas %1\$d fotos.", it.moved) + if (it.failed > 0) " " + tr("%1\$d siguen sin poder moverse.", it.failed) else "" } ?: tr("No se pudo mover.")
                if ((r?.moved ?: 0) > 0) (context as? android.app.Activity)?.recreate()
            }
        }) { Text(tr("Mover")) } })
    ListItem(headlineContent = { Text(tr("Copia de seguridad cifrada")) },
        supportingContent = { Text(tr("Todos los expedientes, fotos, consentimientos, tratamientos y trazos en un archivo protegido con contraseña. Guárdela fuera del teléfono.")) },
        trailingContent = { TextButton(enabled = progress == null, onClick = {
            create.launch("PhotoMed_copia_" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + "." + Backup.EXTENSION) }) { Text(tr("Crear")) } })
    ListItem(headlineContent = { Text(tr("Restaurar una copia")) },
        supportingContent = { Text(tr("Añade los expedientes y las fotos que falten; lo que ya está en el teléfono no se toca.")) },
        trailingContent = { TextButton(enabled = progress == null, onClick = { open.launch(arrayOf("*/*")) }) { Text(tr("Restaurar")) } })
    ListItem(headlineContent = { Text(tr("Tarjeta de calibración")) },
        supportingContent = { Text(tr("Imprímala y póngala junto a la zona del cuerpo, en el mismo plano: las fotos dan medidas en cm y el gris de referencia del color.")) },
        trailingContent = { TextButton(onClick = {
            scope.launch {
                val f = withContext(Dispatchers.IO) { runCatching {
                    File(File(context.cacheDir, "share").apply { mkdirs() }, "PhotoMed_tarjeta_calibracion.pdf").also { out ->
                        out.outputStream().use { com.photomed.app.align.CalibrationCard.pdf(it, listOf(
                            tr("Imprima al 100 % (sin «ajustar a la página») y compruebe que la barra mide 50 mm."),
                            tr("Papel mate; si la plastifica, que sea mate. Recorte una tarjeta por consulta."),
                            tr("Colóquela junto a la zona, en el mismo plano y entera en la foto; las medidas en cm valen en ese plano."))) }
                    }
                }.getOrNull() }
                if (f != null) context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "application/pdf"; putExtra(android.content.Intent.EXTRA_STREAM, androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f))
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }, tr("Imprimir o guardar la tarjeta")))
            }
        }) { Text(tr("PDF")) } })
    progress?.let { LinearProgressIndicator({ it }, Modifier.fillMaxWidth().padding16()) }
    msg?.let { Text(it, Modifier.padding16(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }

    confirmClinical?.let { on ->
        AlertDialog(onDismissRequest = { confirmClinical = null },
            title = { Text(if (on) tr("¿Activar el modo clínico?") else tr("¿Volver a guardar en la galería?")) },
            text = { Text(if (on) tr("Las fotos se moverán de la galería a PhotoMed (se comprueba cada archivo antes de borrar el original). Si desinstala la app sin una copia de seguridad, se pierden.")
                else tr("Las fotos se moverán de PhotoMed a la galería (Pictures/PhotoMed), donde otras apps con permiso las pueden ver.")) },
            confirmButton = { TextButton(onClick = {
                confirmClinical = null; progress = 0f; msg = null
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { ClinicalStorage.switch(context, repo, on) { i, n -> progress = if (n > 0) i / n.toFloat() else 1f } } }
                    progress = null
                    val res = r.getOrNull()
                    msg = when {
                        res == null -> tr("No se pudo cambiar: %1\$s", r.exceptionOrNull()?.message ?: "")
                        res.failed > 0 -> tr("Movidas %1\$d fotos; %2\$d no se pudieron mover y siguen en el sitio anterior (puede reintentarlo abajo).", res.moved, res.failed)
                        else -> tr("Movidas %1\$d fotos.", res.moved) + if (res.keptInSource > 0) " " + tr("%1\$d originales de la galería no se pudieron borrar: bórrelos a mano.", res.keptInSource) else ""
                    }
                    if (res != null && (res.moved > 0 || res.failed == 0)) { clinical = on; (context as? android.app.Activity)?.recreate() }
                }
            }) { Text(tr("Mover las fotos")) } },
            dismissButton = { TextButton(onClick = { confirmClinical = null }) { Text(tr("Cancelar")) } })
    }

    askPassword?.let { (creating, uri) ->
        PasswordDialog(creating, onDismiss = { askPassword = null }) { pw ->
            askPassword = null; progress = 0f; msg = null
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching {
                    if (creating) context.contentResolver.openOutputStream(uri)!!.use { Backup.write(context, repo, it, pw) { i, n -> progress = if (n > 0) i / n.toFloat() else 1f } }
                    else context.contentResolver.openInputStream(uri)!!.use { Backup.restore(context, repo, it, pw, File(context.cacheDir, "restaurar")) }
                } }
                java.util.Arrays.fill(pw, ' ')
                progress = null
                msg = r.fold({ s -> if (creating) tr("Copia creada: %1\$d expedientes, %2\$d fotos.", s.expedientes, s.photos)
                    else tr("Restaurados %1\$d expedientes nuevos y %2\$d fotos (%3\$d ya estaban).", s.expedientes, s.photos, s.skipped) },
                    { e -> if (e is Backup.WrongPassword) tr("Contraseña incorrecta o copia dañada.") else tr("No se pudo: %1\$s", e.message ?: e.javaClass.simpleName) })
            }
        }
    }
}

private fun Modifier.padding16() = this.padding(horizontal = 24.dp, vertical = 4.dp)

@Composable
private fun PasswordDialog(creating: Boolean, onDismiss: () -> Unit, onOk: (CharArray) -> Unit) {
    var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }
    val ok = a.length >= Backup.MIN_PASSWORD && (!creating || a == b)
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (creating) tr("Contraseña de la copia") else tr("Contraseña de la copia")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (creating) Text(tr("Sin ella no se puede restaurar: no hay forma de recuperarla."), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(a, { a = it }, singleLine = true, label = { Text(tr("Contraseña (mín. %1\$d caracteres)", Backup.MIN_PASSWORD)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password))
                if (creating) OutlinedTextField(b, { b = it }, singleLine = true, label = { Text(tr("Repetir la contraseña")) },
                    visualTransformation = PasswordVisualTransformation(), isError = b.isNotEmpty() && a != b,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password))
            }
        },
        confirmButton = { TextButton(onClick = { onOk(a.toCharArray()) }, enabled = ok) { Text(if (creating) tr("Crear") else tr("Restaurar")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar")) } })
}
