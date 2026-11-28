package com.photomed.app.ui.gallery

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.compose.material.icons.outlined.PrivacyTip
import com.photomed.app.align.Deidentify
import com.photomed.app.data.Photo
import com.photomed.app.data.PhotoMetadata
import com.photomed.app.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Nombre de archivo para compartir sin datos del paciente: zona, día relativo a [base] (la primera foto del envío; la
 * fecha real identifica) e índice si hay varias.
 */
fun anonymizedName(photo: Photo, index: Int? = null, base: Long = photo.takenAt): String =
    "PhotoMed_${photo.zone.id}_dia${((photo.takenAt - base) / 86_400_000L).coerceAtLeast(0)}" +
        (index?.let { "_%02d".format(it) } ?: "") + ".jpg"

/**
 * Copia las fotos a la caché (opcionalmente sin metadatos del paciente) y abre el selector para
 * compartir (una o varias). Devuelve false si alguna no se pudo leer.
 */
suspend fun sharePhotos(context: Context, photos: List<Photo>, anonymize: Boolean,
                        /** Tapar los ojos en las fotos en que se reconoce al paciente (ver [Deidentify]). */
                        coverEyes: Boolean = false): Boolean {
    if (photos.isEmpty()) return false
    val uris: List<Uri> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val base = photos.minOf { it.takenAt }
        photos.mapIndexedNotNull { i, photo ->
            runCatching {
                val name = if (anonymize) anonymizedName(photo, if (photos.size > 1) i + 1 else null, base) else photo.displayName
                val f = File(dir, name)
                context.contentResolver.openInputStream(photo.uri)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
                if (anonymize) PhotoMetadata.anonymize(f)
                if (coverEyes && Deidentify.identifiable(photo.zone)) {
                    val info = if (anonymize) null else context.contentResolver.openInputStream(photo.uri)?.use { PhotoMetadata.read(it) }
                    if (!anonymize) PhotoMetadata.anonymize(f) // orientación aplicada antes de pintar
                    Deidentify.coverEyes(context, f)
                    info?.let { PhotoMetadata.write(f, it) }
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            }.getOrNull()
        }
    }
    if (uris.isEmpty()) return false
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris[0]) }
    else Intent(Intent.ACTION_SEND_MULTIPLE).apply { putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris)) }
    intent.type = "image/jpeg"
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, if (anonymize) tr("Compartir sin datos del paciente (la cara sigue visible)") else tr("Compartir")))
    return uris.size == photos.size
}

/**
 * Aviso al compartir o exportar fotos en que se reconoce al paciente (recomendación 19): nunca impide; ofrece tapar
 * los ojos. [onChoice] recibe true para tapar los ojos.
 */
@androidx.compose.runtime.Composable
fun IdentifiableNotice(onDismiss: () -> Unit, onChoice: (Boolean) -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.PrivacyTip, null) },
        title = { androidx.compose.material3.Text(tr("Se puede reconocer al paciente")) },
        text = { androidx.compose.material3.Text(tr("Quitar los datos no oculta la cara. Puede tapar los ojos con una banda negra antes de enviarla; la foto original no cambia.")) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { onChoice(true) }) { androidx.compose.material3.Text(tr("Tapar los ojos")) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { onChoice(false) }) { androidx.compose.material3.Text(tr("Enviar así")) } },
    )
}
