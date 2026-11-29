package com.photomed.app.data

import com.photomed.app.i18n.tr
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Entrega al paciente de todos sus datos (recomendación 32, derecho de acceso y portabilidad): un ZIP con sus fotos
 * originales (con sus metadatos), un resumen legible y los registros (consentimiento, tratamientos, auditoría).
 * No incluye datos de otros pacientes ni los ajustes de la app.
 */
object PatientExport {
    fun write(repo: PhotoRepository, exp: Expediente, out: File): Int {
        val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        var n = 0
        ZipOutputStream(out.outputStream()).use { zip ->
            fun put(name: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
            repo.storedPhotos(exp.id).sortedBy { it.dateTaken }.forEach { p ->
                repo.openPhoto(p.uri)?.use { s -> zip.putNextEntry(ZipEntry("fotos/${p.displayName}")); s.copyTo(zip); zip.closeEntry(); n++ }
            }
            val consent = Consent.read(exp.metaDir)
            val treatments = repo.treatments(exp)
            val summary = buildString {
                appendLine(tr("Datos de %1\$s en PhotoMed", exp.patientName))
                if (exp.recordNumber.isNotBlank()) appendLine(tr("Expediente: %1\$s", exp.recordNumber))
                appendLine(tr("Generado: %1\$s", df.format(Date())))
                appendLine()
                appendLine(tr("Fotografías: %1\$d (carpeta «fotos»)", n))
                appendLine()
                appendLine(tr("Consentimiento:"))
                if (consent == null) appendLine("  " + tr("sin registro detallado")) else {
                    appendLine("  " + (if (consent.revokedAt != null) tr("revocado el %1\$s", df.format(Date(consent.revokedAt))) else tr("vigente desde %1\$s", df.format(Date(consent.signedAt)))))
                    consent.purposes.forEach { appendLine("  - " + it.label) }
                }
                appendLine()
                SkinRecord.read(exp.metaDir).takeIf { !it.empty }?.let { appendLine(tr("Ficha: %1\$s", it.summary())); appendLine() }
                appendLine(tr("Tratamientos:"))
                if (treatments.isEmpty()) appendLine("  " + tr("ninguno registrado"))
                treatments.forEach { t -> appendLine("  - " + listOf(df.format(Date(t.at)), t.product, "${t.dose} ${t.unit}".trim(), t.zones.joinToString(", ") { it.label })
                    .filter { it.isNotBlank() }.joinToString(" · ")) }
                appendLine()
                appendLine(tr("El archivo auditoria.jsonl recoge cada operación sobre sus datos (fecha, acción), encadenada para detectar cambios."))
            }
            put("LEAME.txt", summary.toByteArray())
            listOf(Consent.FILE, Consent.SIGNATURE, Treatments.FILE, SkinRecord.FILE, Lesions.FILE, AuditLog.FILE).forEach { f ->
                File(exp.metaDir, f).takeIf { it.exists() }?.let { put("registros/$f", it.readBytes()) }
            }
        }
        repo.auditOf(exp.id, AuditLog.PATIENT_EXPORT, mapOf("fotos" to n.toString()))
        return n
    }
}
