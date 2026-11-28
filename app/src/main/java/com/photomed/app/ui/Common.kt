package com.photomed.app.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.photomed.app.data.PhotoRepository
import com.photomed.app.i18n.I18n
import com.photomed.app.i18n.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val LocalRepository = staticCompositionLocalOf<PhotoRepository> { error("Repository not provided") }

private val spanish = Locale("es")

/**
 * Formato de fecha en el idioma de la interfaz: el patrón se traduce como un texto más; sin
 * traducción (interfaz en español), con el español de siempre.
 */
private fun dateFormat(pattern: String, translated: String): SimpleDateFormat =
    SimpleDateFormat(translated, if (translated == pattern) spanish else I18n.locale)

fun formatDateTime(millis: Long): String =
    dateFormat("d MMM yyyy, HH:mm", tr("d MMM yyyy, HH:mm")).format(Date(millis))

fun formatDate(millis: Long): String =
    dateFormat("d MMM yyyy", tr("d MMM yyyy")).format(Date(millis))

fun formatDayHeader(millis: Long): String =
    dateFormat("EEEE d 'de' MMMM 'de' yyyy", tr("EEEE d 'de' MMMM 'de' yyyy")).format(Date(millis)).replaceFirstChar { it.uppercase() }

fun initials(name: String): String =
    name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "#" }

/**
 * Escala del paciente del expediente [expId] (diámetro del iris calibrado) para los análisis de esta pantalla
 * (recomendación 29). Se fija al componer, antes del primer análisis, y se restaura al salir.
 */
@androidx.compose.runtime.Composable
fun PatientScaleScope(expId: String) {
    val repo = LocalRepository.current
    val previous = androidx.compose.runtime.remember(expId) {
        val prev = com.photomed.app.align.LineMeasure.patientHvidMm
        com.photomed.app.align.LineMeasure.patientHvidMm = repo.hvidOf(expId)
        prev
    }
    androidx.compose.runtime.DisposableEffect(expId) { onDispose { com.photomed.app.align.LineMeasure.patientHvidMm = previous } }
}
