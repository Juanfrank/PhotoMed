package com.photomed.app.data

import com.photomed.app.i18n.tr
import com.photomed.app.i18n.trn
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Ficha dermatológica del expediente (panel de expertos, recomendación 44): lo que anota el profesional (fototipo,
 * envejecimiento, tipo de piel, precauciones y alergias). La app no lo calcula (ver docs/USO_PREVISTO.md).
 */
data class SkinRecord(
    /** Fototipo de Fitzpatrick 1–6 (null: sin anotar). */
    val phototype: Int? = null,
    /** Envejecimiento de Glogau 1–4. */
    val glogau: Int? = null,
    val skinType: String = "",
    val flags: Set<String> = emptySet(),
    val allergies: String = "",
    val notes: String = "",
    val updatedAt: Long = 0L,
) {
    val empty: Boolean get() = phototype == null && glogau == null && skinType.isBlank() && flags.isEmpty() && allergies.isBlank() && notes.isBlank()

    /** Resumen de una línea («Fototipo III · Glogau II · mixta · embarazo»). */
    fun summary(): String = listOfNotNull(phototype?.let { tr("Fototipo %1\$s", ROMAN[it]) }, glogau?.let { tr("Glogau %1\$s", ROMAN[it]) },
        skinType.takeIf { it.isNotBlank() }?.let { tr(it) }) .plus(flags.map { tr(it) }).joinToString(" · ")

    companion object {
        const val FILE = "ficha.json"
        val ROMAN = listOf("", "I", "II", "III", "IV", "V", "VI")
        val SKIN_TYPES = listOf(trn("normal"), trn("seca"), trn("grasa"), trn("mixta"), trn("sensible"))
        /** Precauciones habituales en estética (se guardan en español). */
        val FLAGS = listOf(trn("embarazo o lactancia"), trn("isotretinoína (6 meses)"), trn("anticoagulantes"), trn("herpes recurrente"),
            trn("queloides"), trn("enfermedad autoinmune"), trn("rellenos permanentes previos"))

        fun read(dir: File): SkinRecord = runCatching {
            val o = JSONObject(File(dir, FILE).readText())
            val f = o.optJSONArray("flags") ?: JSONArray()
            SkinRecord(o.optInt("phototype", 0).takeIf { it in 1..6 }, o.optInt("glogau", 0).takeIf { it in 1..4 }, o.optString("skinType"),
                (0 until f.length()).map { f.getString(it) }.toSet(), o.optString("allergies"), o.optString("notes"), o.optLong("updatedAt"))
        }.getOrDefault(SkinRecord())

        fun write(dir: File, r: SkinRecord) = com.photomed.app.align.AtomicFile.write(File(dir, FILE), JSONObject()
            .put("phototype", r.phototype ?: 0).put("glogau", r.glogau ?: 0).put("skinType", r.skinType).put("flags", JSONArray(r.flags.toList()))
            .put("allergies", r.allergies).put("notes", r.notes).put("updatedAt", r.updatedAt).toString(2))
    }
}
