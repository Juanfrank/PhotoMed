package com.photomed.app.data

import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Registro de auditoría del expediente (panel de expertos, recomendación 27): cada operación (foto guardada, fecha
 * corregida, borrado, consentimiento, edición, exportación) queda en `auditoria.jsonl`, encadenada con SHA-256 a la
 * anterior: cambiar o quitar una línea rompe la cadena y [verify] lo detecta. Cada foto guarda la huella SHA-256 del
 * archivo tal como se guardó, para comprobar después si se modificó fuera de la app.
 */
object AuditLog {
    const val FILE = "auditoria.jsonl"
    private const val GENESIS = "0000000000000000000000000000000000000000000000000000000000000000"

    // acciones (se guardan así, en español)
    const val PHOTO_SAVED = "foto_guardada"
    const val DATE_CORRECTED = "fecha_corregida"
    const val PHOTO_DELETED = "foto_borrada"
    const val CONSENT = "consentimiento"
    const val RECORD_CREATED = "expediente_creado"
    const val RECORD_EDITED = "expediente_editado"
    const val EXPORTED = "exportacion"
    const val PSEUDONYMIZED = "album_renombrado"
    const val SCALE = "escala_calibrada"
    const val TREATMENT = "tratamiento"
    const val BACKUP = "copia_de_seguridad"
    const val RESTORED = "restaurado"
    const val PATIENT_EXPORT = "entrega_al_paciente"
    const val STORAGE = "almacenamiento"
    const val SKIN_RECORD = "ficha_dermatologica"
    const val LESIONS = "lesiones"

    data class Entry(val at: Long, val action: String, val target: String, val details: Map<String, String>, val prev: String, val hash: String)

    fun sha256(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256(f: File): String = f.inputStream().use { sha256(it) }

    private fun digest(prev: String, at: Long, action: String, target: String, details: Map<String, String>): String {
        val d = JSONObject().apply { details.toSortedMap().forEach { (k, v) -> put(k, v) } }.toString()
        return sha256("$prev|$at|$action|$target|$d".byteInputStream(Charsets.UTF_8))
    }

    @Synchronized
    fun append(dir: File, action: String, target: String, details: Map<String, String> = emptyMap(), at: Long = System.currentTimeMillis()): Entry {
        val f = File(dir, FILE)
        val prev = entries(dir).lastOrNull()?.hash ?: GENESIS
        val e = Entry(at, action, target, details, prev, digest(prev, at, action, target, details))
        dir.mkdirs()
        f.appendText(JSONObject().put("at", at).put("action", action).put("target", target)
            .put("details", JSONObject(details)).put("prev", prev).put("hash", e.hash).toString() + "\n")
        return e
    }

    fun entries(dir: File): List<Entry> {
        val f = File(dir, FILE); if (!f.exists()) return emptyList()
        return f.readLines().filter { it.isNotBlank() }.mapNotNull { l -> runCatching {
            val o = JSONObject(l); val d = o.optJSONObject("details") ?: JSONObject()
            Entry(o.getLong("at"), o.getString("action"), o.getString("target"), d.keys().asSequence().associateWith { d.getString(it) },
                o.getString("prev"), o.getString("hash"))
        }.getOrNull() }
    }

    /** Índice de la primera entrada alterada o fuera de la cadena; null si la cadena está íntegra. */
    fun verify(dir: File): Int? {
        val f = File(dir, FILE); if (!f.exists()) return null
        val lines = f.readLines().filter { it.isNotBlank() }
        val es = entries(dir)
        if (es.size != lines.size) return es.size
        var prev = GENESIS
        es.forEachIndexed { i, e ->
            if (e.prev != prev || digest(e.prev, e.at, e.action, e.target, e.details) != e.hash) return i
            prev = e.hash
        }
        return null
    }

    /** Huella registrada del archivo [name] (la última: al corregir la fecha cambian el nombre y el archivo). */
    fun recordedHash(es: List<Entry>, name: String): String? =
        es.lastOrNull { it.target == name && (it.action == PHOTO_SAVED || it.action == DATE_CORRECTED) }?.details?.get("sha256")

    /** Fecha original si se corrigió la de [name] (siguiendo los cambios de nombre hasta la primera). */
    fun originalDate(es: List<Entry>, name: String): Long? {
        var n = name; var first: Long? = null
        while (true) {
            val e = es.lastOrNull { it.action == DATE_CORRECTED && it.target == n } ?: return first
            first = e.details["fechaAnterior"]?.toLongOrNull() ?: return first
            n = e.details["nombreAnterior"] ?: return first
        }
    }
}
