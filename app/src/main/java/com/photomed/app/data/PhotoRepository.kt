package com.photomed.app.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Expedientes y fotografías.
 *
 * - Metadatos del expediente: almacenamiento privado `files/expedientes/<id>/expediente.json`.
 * - Fotografías: galería del teléfono, álbum `Pictures/PhotoMed/<id>/` (el id no lleva el nombre del paciente: el
 *   número de expediente o P0001…, ver [pseudonymousId]), nombre
 *   `<zona>_<yyyyMMdd_HHmmss_SSS>.jpg`, con los datos del paciente en EXIF/XMP.
 */
class PhotoRepository(
    private val metaRoot: File,
    private val store: PhotoStore,
    private val openStream: (Uri) -> InputStream? = { null },
    /** Limpieza de los datos privados de una foto ya borrada (relieve, trazos, anotaciones, ediciones). */
    private val forgetPhoto: (Uri) -> Unit = {},
) {
    init {
        metaRoot.mkdirs()
    }

    private val stampFormat get() = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)

    // ---------- Expedientes ----------

    /** Expedientes con sus fotos de una sola consulta a la galería (antes una por expediente). */
    fun listExpedientes(): List<Expediente> {
        val all = runCatching { store.listAll() }.getOrNull()
        return metaRoot.listFiles { f -> f.isDirectory }.orEmpty()
            .mapNotNull { readExpediente(it, all?.let { m -> toPhotos(m[it.name].orEmpty()) }) }
            .sortedByDescending { it.lastPhotoAt ?: it.createdAt }
    }

    /** Fotos de todos los expedientes (carpeta → fotos), de una sola consulta. */
    fun photosByExpediente(): Map<String, List<Photo>> = store.listAll().mapValues { (_, v) -> toPhotos(v) }

    fun getExpediente(id: String): Expediente? = readExpediente(File(metaRoot, id))

    /**
     * Carpeta (y álbum de la galería) de un expediente nuevo, sin el nombre del paciente: el número de expediente o,
     * si no tiene, un número secuencial (P0001, P0002…). El álbum es visible para cualquier app con acceso a la galería
     * y para las copias en la nube.
     */
    private fun pseudonymousId(recordNumber: String, taken: Set<String>): String {
        val rec = sanitize(recordNumber)
        if (rec.isNotBlank()) {
            var name = rec; var i = 2
            while (name in taken) name = "${rec}_${i++}"
            return name
        }
        var n = 1
        while ("P%04d".format(n) in taken) n++
        return "P%04d".format(n)
    }

    private fun takenIds() = (metaRoot.listFiles()?.map { it.name }.orEmpty() + store.folders()).toSet()

    fun createExpediente(patientName: String, recordNumber: String, notes: String, consent: Boolean): Expediente {
        val name = pseudonymousId(recordNumber, takenIds())
        val dir = File(metaRoot, name).apply { mkdirs() }
        writeMeta(dir, patientName.trim(), recordNumber.trim(), notes.trim(), consent, System.currentTimeMillis())
        audit(dir, AuditLog.RECORD_CREATED, name)
        return readExpediente(dir)!!
    }

    fun updateExpediente(exp: Expediente, patientName: String, recordNumber: String, notes: String, consent: Boolean) {
        writeMeta(exp.metaDir, patientName.trim(), recordNumber.trim(), notes.trim(), consent, exp.createdAt)
        audit(exp.metaDir, AuditLog.RECORD_EDITED, exp.id, buildMap {
            if (patientName.trim() != exp.patientName) put("nombre", "cambiado")
            if (recordNumber.trim() != exp.recordNumber) put("numero", "cambiado")
            if (notes.trim() != exp.notes) put("notas", "cambiadas")
            if (consent != exp.consent) put("consentimiento", if (consent) "sí" else "no")
        })
    }

    /** Anota en el registro de auditoría del expediente; un fallo al anotar nunca impide la operación. */
    private fun audit(dir: File, action: String, target: String, details: Map<String, String> = emptyMap()) {
        runCatching { AuditLog.append(dir, action, target, details) }
    }

    // --- copia de seguridad y modo clínico (recomendaciones 32 y 39) ---
    /** Carpeta privada del expediente [id] (exista o no). */
    fun metaDirOf(id: String): File = File(metaRoot, id)
    /** Fotos del álbum [id] tal como están en el almacén. */
    fun storedPhotos(id: String): List<StoredPhoto> = store.list(id)
    fun openPhoto(uri: Uri): java.io.InputStream? = openStream(uri)
    /** Guarda en el álbum [id] una foto restaurada (con sus metadatos ya dentro). */
    fun restorePhoto(id: String, name: String, file: File, takenAt: Long): Uri = store.save(id, name, file, takenAt)
    fun expedienteIds(): List<String> = (metaRoot.listFiles() ?: emptyArray()).filter { File(it, META).exists() }.map { it.name }.sorted()
    /** Anota en la auditoría de [id] (para operaciones fuera del repositorio: copias, cambio de almacenamiento). */
    fun auditOf(id: String, action: String, details: Map<String, String> = emptyMap()) = audit(metaDirOf(id), action, id, details)

    fun lesions(exp: Expediente): List<Lesion> = Lesions.read(exp.metaDir)
    fun saveLesions(exp: Expediente, list: List<Lesion>, what: String) {
        Lesions.write(exp.metaDir, list)
        audit(exp.metaDir, AuditLog.LESIONS, exp.id, mapOf("cambio" to what))
    }

    fun skinRecord(exp: Expediente): SkinRecord = SkinRecord.read(exp.metaDir)
    fun saveSkinRecord(exp: Expediente, r: SkinRecord) {
        SkinRecord.write(exp.metaDir, r.copy(updatedAt = System.currentTimeMillis()))
        audit(exp.metaDir, AuditLog.SKIN_RECORD, exp.id)
    }

    fun treatments(exp: Expediente): List<Treatment> = Treatments.read(exp.metaDir)
    fun treatments(expId: String): List<Treatment> = Treatments.read(File(metaRoot, expId))

    /** Añade o reemplaza (mismo id) un tratamiento; queda en la auditoría. */
    fun saveTreatment(exp: Expediente, t: Treatment) {
        val list = treatments(exp)
        val existed = list.any { it.id == t.id }
        Treatments.write(exp.metaDir, list.filterNot { it.id == t.id } + t)
        audit(exp.metaDir, AuditLog.TREATMENT, t.id, mapOf("accion" to if (existed) "editado" else "registrado", "producto" to t.product,
            "dosis" to "${t.dose} ${t.unit}".trim(), "lote" to t.lot, "fecha" to t.at.toString()))
    }

    fun deleteTreatment(exp: Expediente, id: String) {
        Treatments.write(exp.metaDir, treatments(exp).filterNot { it.id == id })
        audit(exp.metaDir, AuditLog.TREATMENT, id, mapOf("accion" to "borrado"))
    }

    /** Controles programados de todos los expedientes (para recordarlos y reprogramarlos al reiniciar). */
    fun upcomingControls(after: Long = 0L): List<Pair<String, Treatment>> =
        (metaRoot.listFiles() ?: emptyArray()).filter { it.isDirectory }.flatMap { d ->
            Treatments.read(d).filter { (it.controlAt ?: 0L) > after }.map { d.name to it }
        }.sortedBy { it.second.controlAt }

    /** Diámetro del iris calibrado del expediente [id] (lee solo su expediente.json), o null. */
    fun hvidOf(id: String): Float? = runCatching {
        JSONObject(File(File(metaRoot, id), META).readText()).optDouble("hvidMm", Double.NaN).toFloat().takeIf { !it.isNaN() }
    }.getOrNull()

    /**
     * Calibra la escala del paciente con su diámetro del iris en mm (medido en consulta o con regla); null vuelve a
     * la media adulta. Queda en el registro de auditoría.
     */
    fun setHvid(exp: Expediente, mm: Float?) {
        val f = File(exp.metaDir, META)
        val json = runCatching { JSONObject(f.readText()) }.getOrNull() ?: return
        if (mm == null) json.remove("hvidMm") else json.put("hvidMm", mm.toDouble())
        com.photomed.app.align.AtomicFile.write(f, json.toString(2))
        audit(exp.metaDir, AuditLog.SCALE, exp.id, mapOf("iris_mm" to (mm?.toString() ?: "media")))
    }

    /** Consentimiento registrado del expediente (null si solo se marcó el sí / no de versiones anteriores). */
    fun consentOf(exp: Expediente): ConsentRecord? = Consent.read(exp.metaDir)

    /**
     * Registra (o revoca) el consentimiento: se añade al historial, la firma (PNG) queda en la carpeta privada y el
     * sí / no del expediente pasa a ser «consentimiento vigente».
     */
    fun saveConsent(exp: Expediente, r: ConsentRecord, signaturePng: ByteArray? = null) {
        signaturePng?.let { com.photomed.app.align.AtomicFile.writeBytes(File(exp.metaDir, Consent.SIGNATURE), it) }
        Consent.write(exp.metaDir, r.copy(hasSignature = r.hasSignature || signaturePng != null))
        audit(exp.metaDir, AuditLog.CONSENT, exp.id, mapOf("estado" to if (r.revokedAt != null) "revocado" else "registrado",
            "finalidades" to r.purposes.joinToString(",") { it.code }, "forma" to r.method.code, "version" to r.textVersion))
        writeMeta(exp.metaDir, exp.patientName, exp.recordNumber, exp.notes, r.active, exp.createdAt)
    }

    /** El álbum del expediente lleva el nombre del paciente (creado antes de los álbumes seudónimos). */
    fun albumHasName(exp: Expediente): Boolean {
        val n = sanitize(exp.patientName)
        return n.length >= 3 && n.lowercase() in exp.id.lowercase()
    }

    /**
     * Renombra el álbum de [exp] (y su carpeta de datos) a un nombre sin el paciente ([pseudonymousId]): mueve cada foto
     * y exportación conservando su URI. Si alguna no se puede mover (fotos de una instalación anterior, sin permiso), se
     * deshace lo movido y se deja como estaba. Devuelve el expediente con su nuevo id, o null si no se pudo.
     */
    fun pseudonymize(exp: Expediente): Expediente? {
        if (!albumHasName(exp)) return exp
        val newId = pseudonymousId(exp.recordNumber, takenIds() - exp.id)
        val photos = store.list(exp.id).map { it.uri to newId } +
            runCatching { store.list("${exp.id}/$EXPORT_DIR") }.getOrDefault(emptyList()).map { it.uri to "$newId/$EXPORT_DIR" }
        val moved = ArrayList<Pair<Uri, String>>()
        for ((uri, folder) in photos) {
            if (store.move(uri, folder)) moved += uri to folder
            else {
                // deshacer: todo vuelve a la carpeta anterior
                moved.forEach { (u, f) -> store.move(u, if (f.endsWith("/$EXPORT_DIR")) "${exp.id}/$EXPORT_DIR" else exp.id) }
                return null
            }
        }
        val newDir = File(metaRoot, newId)
        if (!exp.metaDir.renameTo(newDir)) {
            moved.forEach { (u, f) -> store.move(u, if (f.endsWith("/$EXPORT_DIR")) "${exp.id}/$EXPORT_DIR" else exp.id) }
            return null
        }
        // sin el nombre anterior (llevaba el del paciente)
        audit(newDir, AuditLog.PSEUDONYMIZED, newId)
        return readExpediente(newDir)
    }

    private val pendingForget = HashMap<String, List<Uri>>()

    /** Borra el expediente y sus fotos de la galería. */
    fun deleteExpediente(exp: Expediente): DeleteResult {
        // todas las imágenes del álbum (también las de nombre no reconocido) y sus exportaciones (antes quedaban)
        val uris = (store.list(exp.id) + runCatching { store.list("${exp.id}/$EXPORT_DIR") }.getOrDefault(emptyList())).map { it.uri }.distinct()
        val result = store.delete(uris)
        // con confirmación del sistema, al volver a llamar las fotos ya no aparecen: se recuerdan para limpiar sus datos
        if (result !is DeleteResult.Done) synchronized(pendingForget) { pendingForget[exp.id] = uris }
        if (result is DeleteResult.Done) {
            // datos privados de cada foto (antes quedaban huérfanos)
            (uris + synchronized(pendingForget) { pendingForget.remove(exp.id).orEmpty() }).distinct().forEach { runCatching { forgetPhoto(it) } }
            exp.metaDir.deleteRecursively()
        }
        return result
    }

    /**
     * Reconstruye expedientes a partir de álbumes PhotoMed de la galería que no tienen
     * metadatos locales (p. ej. tras reinstalar), leyendo los datos incrustados en las fotos.
     * Devuelve cuántos expedientes se recuperaron.
     */
    fun recoverFromGallery(): Int {
        var count = 0
        for (folder in store.folders()) {
            if (File(metaRoot, folder).exists()) continue
            val first = store.list(folder).firstOrNull() ?: continue
            val info = openStream(first.uri)?.use { PhotoMetadata.read(it) }
            val dir = File(metaRoot, folder).apply { mkdirs() }
            writeMeta(
                dir, info?.patientName?.ifBlank { null } ?: folder.replace('_', ' '),
                info?.recordNumber.orEmpty(), "Recuperado desde la galería", info?.consent ?: false,
                first.dateTaken,
            )
            count++
        }
        return count
    }

    private fun writeMeta(dir: File, name: String, record: String, notes: String, consent: Boolean, createdAt: Long) {
        // se conservan las demás claves (p. ej. la escala del paciente)
        val json = (runCatching { JSONObject(File(dir, META).readText()) }.getOrNull() ?: JSONObject())
            .put("patientName", name)
            .put("recordNumber", record)
            .put("notes", notes)
            .put("consent", consent)
            .put("createdAt", createdAt)
        // atómico (temporal + fsync + renombrado): un corte a medias ya no deja el expediente ilegible
        com.photomed.app.align.AtomicFile.write(File(dir, META), json.toString(2))
    }

    private fun readExpediente(dir: File, prefetched: List<Photo>? = null): Expediente? {
        val meta = File(dir, META)
        if (!dir.isDirectory || !meta.exists()) return null
        return try {
            val json = JSONObject(meta.readText())
            val photos = prefetched ?: photos(dir.name)
            Expediente(
                id = dir.name,
                patientName = json.optString("patientName"),
                recordNumber = json.optString("recordNumber"),
                notes = json.optString("notes"),
                consent = json.optBoolean("consent", false),
                createdAt = json.optLong("createdAt", dir.lastModified()),
                metaDir = dir,
                photoCount = photos.size,
                lastPhotoAt = photos.maxOfOrNull { it.takenAt },
                hvidMm = json.optDouble("hvidMm", Double.NaN).toFloat().takeIf { !it.isNaN() },
            )
        } catch (e: Exception) {
            // expediente.json ilegible (corte a medias en versiones anteriores): se reconstruye con los datos
            // incrustados en sus fotos, como al recuperar desde la galería, en lugar de hacer desaparecer el expediente
            com.photomed.app.CrashLog.crumb("expediente ilegible: ${dir.name} (${e.javaClass.simpleName})")
            rebuildMeta(dir)
        }
    }

    /** Reescribe expediente.json desde el XMP de la primera foto del álbum; null si no hay fotos. */
    private fun rebuildMeta(dir: File): Expediente? = runCatching {
        val photos = photos(dir.name)
        val first = photos.minByOrNull { it.takenAt } ?: return null
        val info = openStream(first.uri)?.use { PhotoMetadata.read(it) }
        val broken = File(dir, META)
        broken.renameTo(File(dir, "$META.danado-${System.currentTimeMillis()}"))
        writeMeta(dir, info?.patientName?.ifBlank { null } ?: dir.name.replace('_', ' '), info?.recordNumber.orEmpty(),
            "Recuperado (archivo del expediente dañado)", info?.consent ?: false, first.takenAt)
        val json = JSONObject(File(dir, META).readText())
        Expediente(id = dir.name, patientName = json.optString("patientName"), recordNumber = json.optString("recordNumber"),
            notes = json.optString("notes"), consent = json.optBoolean("consent", false), createdAt = json.optLong("createdAt"),
            metaDir = dir, photoCount = photos.size, lastPhotoAt = photos.maxOfOrNull { it.takenAt })
    }.getOrNull()

    // ---------- Fotos ----------

    fun photos(exp: Expediente, zone: Zone? = null): List<Photo> = photos(exp.id, zone)

    private fun photos(folder: String, zone: Zone? = null): List<Photo> = toPhotos(store.list(folder), zone)

    private fun toPhotos(stored: List<StoredPhoto>, zone: Zone? = null): List<Photo> =
        stored.mapNotNull { sp ->
            val z = zoneOf(sp.displayName) ?: return@mapNotNull null
            if (zone != null && z != zone) return@mapNotNull null
            Photo(sp.uri, sp.displayName, z, timestampOf(sp.displayName) ?: sp.dateTaken)
        }.sortedBy { it.takenAt }

    /**
     * Guarda en la galería una captura (archivo temporal), incrustando los datos del paciente.
     */
    fun savePhoto(
        exp: Expediente, zone: Zone, capture: File, takenAt: Long = System.currentTimeMillis(),
        cameraPitch: Float? = null, roll: Float? = null, focalNorm: Float? = null,
        conditions: Map<String, String> = emptyMap(),
        /** Variante (p. ej. lado "der"/"izq" en el modo individual de extremidades): va en el nombre. */
        variant: String? = null,
    ): Photo {
        PhotoMetadata.write(
            capture,
            PhotoInfo(exp.patientName, exp.recordNumber, exp.id, zone.id, zone.labelEs, takenAt, exp.consent,
                cameraPitch, roll, focalNorm, PhotoMetadata.exposureOf(capture) + Consent.conditions(consentOf(exp)) + conditions),
        )
        val name = "${zone.id}_${variant?.let { "${it}_" } ?: ""}${stampFormat.format(Date(takenAt))}.jpg"
        val hash = runCatching { AuditLog.sha256(capture) }.getOrNull()
        val uri = store.save(exp.id, name, capture, takenAt)
        audit(exp.metaDir, AuditLog.PHOTO_SAVED, name, listOfNotNull(hash?.let { "sha256" to it }, "zona" to zone.id).toMap())
        return Photo(uri, name, zone, takenAt)
    }

    /**
     * Guarda una imagen exportada (ajustada o composición) en el subálbum `<expediente>/Exportadas`:
     * visible en la galería, pero fuera de las fotos clínicas del expediente.
     */
    fun saveExport(exp: Expediente, file: File, displayName: String, takenAt: Long = System.currentTimeMillis()): Uri =
        store.save("${exp.id}/$EXPORT_DIR", displayName, file, takenAt).also {
            audit(exp.metaDir, AuditLog.EXPORTED, displayName, listOfNotNull(runCatching { AuditLog.sha256(file) }.getOrNull()?.let { "sha256" to it }).toMap())
        }

    /**
     * Borra las fotos; sus datos privados solo cuando el borrado está hecho. Si pide confirmación al usuario,
     * se vuelve a llamar tras aceptarla (en Android 10 eso completa el borrado; en 11+ ya está hecho y solo limpia).
     */
    fun deletePhotos(photos: List<Photo>): DeleteResult {
        // el expediente de cada foto, antes de borrarla (después ya no está en la galería)
        val dirs = runCatching { store.listAll() }.getOrDefault(emptyMap()).let { all ->
            photos.associateWith { p -> all.entries.firstOrNull { (_, v) -> v.any { it.uri == p.uri } }?.key?.let { File(metaRoot, it) }?.takeIf { it.isDirectory } }
        }
        return store.delete(photos.map { it.uri }).also { r ->
            if (r is DeleteResult.Done) photos.forEach { p ->
                runCatching { forgetPhoto(p.uri) }
                dirs[p]?.let { audit(it, AuditLog.PHOTO_DELETED, p.displayName) }
            }
        }
    }

    /**
     * Cambia la fecha de captura de una foto: nombre del archivo (lleva la fecha) y fecha de toma de la
     * galería. Devuelve la foto con su nuevo nombre (la URI es la misma en la galería; en archivo cambia).
     * Los metadatos EXIF/XMP los actualiza quien llama (ver CaptureDate).
     */
    fun setCaptureDate(exp: Expediente, photo: Photo, takenAt: Long): Photo {
        val prefix = photo.displayName.substringBeforeLast('.').dropLast(19)
        val used = store.list(exp.id).map { it.displayName }.toSet() - photo.displayName
        var t = takenAt
        var name = "$prefix${stampFormat.format(Date(t))}.jpg"
        while (name in used) { t++; name = "$prefix${stampFormat.format(Date(t))}.jpg" }
        val uri = store.rename(photo.uri, name, t)
        // «fecha corregida»: la anterior, el nombre anterior y la huella del archivo con los metadatos ya cambiados
        audit(exp.metaDir, AuditLog.DATE_CORRECTED, name, listOfNotNull("fechaAnterior" to photo.takenAt.toString(), "fechaNueva" to t.toString(),
            "nombreAnterior" to photo.displayName, runCatching { openStream(uri)?.use { AuditLog.sha256(it) } }.getOrNull()?.let { "sha256" to it }).toMap())
        return Photo(uri, name, photo.zone, t)
    }

    fun readInfo(photo: Photo): PhotoInfo? = openStream(photo.uri)?.use { PhotoMetadata.read(it) }

    /**
     * Migra la versión 1 (fotos en almacenamiento privado) a la galería.
     */
    fun migrateLegacy(legacyRoot: File) {
        if (!legacyRoot.isDirectory) return
        legacyRoot.listFiles { f -> f.isDirectory }.orEmpty().forEach { oldDir ->
            val oldMeta = File(oldDir, META)
            if (!oldMeta.exists()) return@forEach
            val newDir = File(metaRoot, oldDir.name).apply { mkdirs() }
            if (!File(newDir, META).exists()) oldMeta.copyTo(File(newDir, META))
            val exp = readExpediente(newDir) ?: return@forEach
            Zone.entries.forEach { zone ->
                File(oldDir, zone.id).listFiles { f -> f.extension.equals("jpg", true) }.orEmpty().forEach { f ->
                    val t = timestampOf(f.name) ?: f.lastModified()
                    // una foto que falla no detiene la migración de las demás (se queda donde estaba)
                    runCatching { savePhoto(exp, zone, f, t) }
                        .onSuccess { f.delete() }
                        .onFailure { com.photomed.app.CrashLog.write("Migrar una foto de la versión 1", it) }
                }
            }
            // solo si ya no queda ninguna foto sin migrar
            if (oldDir.walkTopDown().none { it.isFile && it.extension.equals("jpg", true) }) oldDir.deleteRecursively()
        }
    }

    private fun timestampOf(name: String): Long? {
        val stamp = name.substringBeforeLast('.').takeLast(19) // yyyyMMdd_HHmmss_SSS
        return try {
            stampFormat.parse(stamp)?.time
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        const val EXPORT_DIR = "Exportadas"
        private const val META = "expediente.json"

        fun create(context: Context): PhotoRepository {
            val repo = PhotoRepository(
                File(context.filesDir, "expedientes"),
                PhotoStore.create(context),
                openStream = { uri -> context.contentResolver.openInputStream(uri) },
                forgetPhoto = { uri -> com.photomed.app.align.PhotoKeys.forget(context.applicationContext, uri.toString()) },
            )
            return repo
        }

        fun legacyRoot(context: Context): File? =
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)?.let { File(it, "PhotoMed") }

        /** Zona a partir del nombre de archivo (`<zona>_<fecha>.jpg`); gana el prefijo más largo. */
        fun zoneOf(displayName: String): Zone? =
            Zone.entries.filter { displayName.startsWith(it.id + "_") }.maxByOrNull { it.id.length }

        fun sanitize(s: String): String =
            Normalizer.normalize(s.trim(), Normalizer.Form.NFD)
                .replace("\\p{M}+".toRegex(), "")
                .replace("[^A-Za-z0-9_-]+".toRegex(), "_")
                .trim('_')
                .take(60)
    }
}
