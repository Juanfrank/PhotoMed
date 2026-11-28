package com.photomed.app.data

import com.photomed.app.i18n.tr
import com.photomed.app.i18n.trn
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Registro de consentimiento del paciente (panel de expertos, recomendación 17): finalidades, cómo se dio, fecha,
 * versión del texto, testigo o representante, y revocación, con su historial. Se guarda en la carpeta privada del
 * expediente (`consent.json` y, si se firmó en el dispositivo, `consent_firma.png`). Informa y queda registrado; no
 * bloquea la cámara ni la exportación.
 */
data class ConsentRecord(
    val purposes: Set<ConsentPurpose>,
    val method: ConsentMethod,
    val signedAt: Long,
    val textVersion: String = Consent.TEXT_VERSION,
    /** Testigo (consentimiento verbal) o profesional que lo recoge. */
    val witness: String = "",
    /** Representante legal (menores o personas que no pueden consentir), con su relación. */
    val representative: String = "",
    val revokedAt: Long? = null,
    val hasSignature: Boolean = false,
) {
    val active: Boolean get() = revokedAt == null && ConsentPurpose.CLINICAL in purposes
    fun allows(p: ConsentPurpose) = revokedAt == null && p in purposes
}

enum class ConsentPurpose(val code: String, private val labelEs: String) {
    CLINICAL("clinico", trn("Historia clínica y seguimiento del tratamiento")),
    TEAM("equipo", trn("Compartir con otros profesionales que le atienden")),
    TEACHING_ANON("docencia_anonima", trn("Docencia o publicación sin que se le pueda reconocer")),
    TEACHING_ID("docencia_identificable", trn("Docencia o publicación en la que se le puede reconocer")),
    INTIMATE("zonas_intimas", trn("Fotos de zonas íntimas (mamas, glúteos)"));
    val label: String get() = tr(labelEs)
}

enum class ConsentMethod(val code: String, private val labelEs: String) {
    PAPER("papel", trn("Firmado en papel (documento del centro)")),
    SIGNATURE("firma", trn("Firmado en este dispositivo")),
    VERBAL("verbal", trn("Verbal, con testigo"));
    val label: String get() = tr(labelEs)
}

object Consent {
    /** Versión del texto de consentimiento de la app (cambia si cambia el texto). */
    const val TEXT_VERSION = "1"
    const val FILE = "consent.json"
    const val SIGNATURE = "consent_firma.png"

    fun read(dir: File): ConsentRecord? = runCatching {
        val f = File(dir, FILE); if (!f.exists()) return null
        fromJson(JSONObject(f.readText()).getJSONObject("current"))
    }.getOrNull()

    /** Historial (registros y revocaciones, del más antiguo al más reciente). */
    fun history(dir: File): List<ConsentRecord> = runCatching {
        val a = JSONObject(File(dir, FILE).readText()).optJSONArray("history") ?: JSONArray()
        (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun write(dir: File, r: ConsentRecord) {
        val f = File(dir, FILE)
        val hist = runCatching { JSONObject(f.readText()).optJSONArray("history") }.getOrNull() ?: JSONArray()
        hist.put(toJson(r))
        com.photomed.app.align.AtomicFile.write(f, JSONObject().put("current", toJson(r)).put("history", hist).toString(2))
    }

    /** Resumen para los metadatos de cada foto (finalidades y versión vigentes al tomarla). */
    fun conditions(r: ConsentRecord?): Map<String, String> = if (r == null) mapOf("Consent" to "sin registrar")
        else mapOf("Consent" to if (r.revokedAt != null) "revocado" else r.purposes.joinToString(",") { it.code },
            "ConsentVersion" to r.textVersion, "ConsentMethod" to r.method.code)

    private fun toJson(r: ConsentRecord) = JSONObject().put("purposes", JSONArray(r.purposes.map { it.code })).put("method", r.method.code)
        .put("signedAt", r.signedAt).put("textVersion", r.textVersion).put("witness", r.witness).put("representative", r.representative)
        .put("signature", r.hasSignature).apply { r.revokedAt?.let { put("revokedAt", it) } }

    private fun fromJson(o: JSONObject): ConsentRecord {
        val ps = o.optJSONArray("purposes") ?: JSONArray()
        return ConsentRecord((0 until ps.length()).mapNotNull { i -> ConsentPurpose.entries.firstOrNull { it.code == ps.getString(i) } }.toSet(),
            ConsentMethod.entries.firstOrNull { it.code == o.optString("method") } ?: ConsentMethod.PAPER, o.optLong("signedAt"),
            o.optString("textVersion", TEXT_VERSION), o.optString("witness"), o.optString("representative"),
            if (o.has("revokedAt")) o.getLong("revokedAt") else null, o.optBoolean("signature"))
    }
}
