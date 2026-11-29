package com.photomed.app.data

import com.photomed.app.i18n.tr
import com.photomed.app.i18n.trn
import android.content.Context
import com.photomed.app.align.LiveMatch
import org.json.JSONArray

/**
 * Protocolos predefinidos (las antiguas plantillas de sesión: todo es un protocolo). Se crean una sola
 * vez en la biblioteca, editables y eliminables como cualquier otro; las plantillas propias guardadas
 * por versiones anteriores se convierten en protocolos.
 */
object BuiltInProtocols {
    private const val SEEDED = "protocols_builtin_v1"
    private const val OLD_TEMPLATES = "session_templates"

    /** Nombres en español; al crearlos se guardan en el idioma de la interfaz. */
    val ALL: List<Pair<String, List<Zone>>> = listOf(
        trn("Rostro 5 vistas") to listOf(Zone.FACE_FRONTAL, Zone.FACE_OBLIQUE_R, Zone.FACE_OBLIQUE_L, Zone.FACE_PROFILE_R, Zone.FACE_PROFILE_L),
        trn("Rostro 3 vistas") to listOf(Zone.FACE_FRONTAL, Zone.FACE_OBLIQUE_R, Zone.FACE_OBLIQUE_L),
        trn("Tercios faciales") to listOf(Zone.FOREHEAD, Zone.PERIOCULAR, Zone.LIPS),
        trn("Tricología") to listOf(Zone.SCALP_FRONTAL, Zone.SCALP_VERTEX, Zone.SCALP_CROWN, Zone.SCALP_PARIETAL_R, Zone.SCALP_PARIETAL_L, Zone.FOREHEAD),
        trn("Ojos") to listOf(Zone.EYE_R, Zone.EYE_L, Zone.PERIOCULAR),
        trn("Tronco") to listOf(Zone.TORSO_FRONT, Zone.TORSO_SIDE, Zone.TORSO_SIDE_L, Zone.BACK),
        trn("Manos y pies") to listOf(Zone.HANDS_DORSAL, Zone.HANDS_PALMAR, Zone.FEET_DORSAL, Zone.FEET_PLANTAR),
        // recomendación 31: mapeo corporal total (de la cabeza a los pies, delante, lados y detrás) y venoso de piernas
        trn("Mapeo corporal total") to listOf(Zone.FACE_FRONTAL, Zone.NECK, Zone.TORSO_FRONT, Zone.TORSO_SIDE, Zone.TORSO_SIDE_L, Zone.BACK,
            Zone.ARM_R, Zone.ARM_L, Zone.HANDS_DORSAL, Zone.HANDS_PALMAR, Zone.GLUTES, Zone.LEGS, Zone.FEET_DORSAL, Zone.FEET_PLANTAR),
        trn("Venoso de piernas") to listOf(Zone.LEGS, Zone.GLUTES, Zone.FEET_DORSAL),
    )

    /** Predefinidos añadidos después de la primera versión: se crean una vez en las instalaciones existentes. */
    private const val SEEDED_V2 = "protocols_builtin_v2"
    private const val FIRST_V2 = 7

    private const val SEEDED_V3 = "protocols_builtin_v3"
    const val CELLULITE_ID = "predefinido-celulitis"

    /**
     * Celulitis en reposo y en contracción (recomendación 44): la misma zona dos veces, relajada y contraída (o con
     * pellizco suave), con la misma luz rasante; documenta la textura, no la gradúa.
     */
    fun cellulite(): Protocol = Protocol(id = CELLULITE_ID, name = tr("Celulitis: reposo y contracción"), steps = listOf(
        ProtocolDefaults.step(Zone.GLUTES, threshold = LiveMatch.DEFAULT_THRESHOLD).copy(label = tr("Glúteos en reposo")),
        ProtocolDefaults.step(Zone.GLUTES, threshold = LiveMatch.DEFAULT_THRESHOLD).copy(label = tr("Glúteos contraídos"),
            instructions = tr("Pida que apriete los glúteos (o un pellizco suave), misma distancia y luz.")),
        ProtocolDefaults.step(Zone.LEGS, threshold = LiveMatch.DEFAULT_THRESHOLD).copy(label = tr("Muslos en reposo")),
        ProtocolDefaults.step(Zone.LEGS, threshold = LiveMatch.DEFAULT_THRESHOLD).copy(label = tr("Muslos contraídos"),
            instructions = tr("Pida que contraiga los muslos (o un pellizco suave), misma distancia y luz.")),
    ))

    /** Protocolo de [zones] en orden, una foto por zona, con la coincidencia, la luz y el disparo por defecto. */
    fun of(name: String, zones: List<Zone>, id: String? = null): Protocol {
        val steps = zones.map { ProtocolDefaults.step(it, threshold = LiveMatch.DEFAULT_THRESHOLD) }
        return if (id != null) Protocol(id = id, name = name, steps = steps) else Protocol(name = name, steps = steps)
    }

    /** Crea los predefinidos y migra las plantillas propias (una sola vez por instalación). */
    fun seed(context: Context) {
        val prefs = context.getSharedPreferences("photomed", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(SEEDED_V2, false)) {
            ALL.forEachIndexed { i, (name, zones) ->
                val id = "predefinido-${i + 1}"
                if (i >= FIRST_V2 && Protocols.get(context, id) == null) Protocols.save(context, of(tr(name), zones, id))
            }
            prefs.edit().putBoolean(SEEDED_V2, true).apply()
        }
        if (!prefs.getBoolean(SEEDED_V3, false)) {
            if (Protocols.get(context, CELLULITE_ID) == null) Protocols.save(context, cellulite())
            prefs.edit().putBoolean(SEEDED_V3, true).apply()
        }
        if (prefs.getBoolean(SEEDED, false)) return
        ALL.forEachIndexed { i, (name, zones) ->
            val id = "predefinido-${i + 1}"
            if (Protocols.get(context, id) == null) Protocols.save(context, of(tr(name), zones, id))
        }
        migrate(context, prefs.getString(OLD_TEMPLATES, null))
        prefs.edit().putBoolean(SEEDED, true).remove(OLD_TEMPLATES).apply()
    }

    /** Plantillas propias antiguas (JSON: nombre y zonas) → protocolos. */
    fun migrate(context: Context, json: String?): Int {
        if (json.isNullOrBlank()) return 0
        val a = runCatching { JSONArray(json) }.getOrNull() ?: return 0
        val existing = Protocols.list(context).map { it.name }.toSet()
        var n = 0
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val zones = o.optJSONArray("zones")?.let { arr -> (0 until arr.length()).mapNotNull { Zone.fromId(arr.optString(it)) } }.orEmpty()
            val name = o.optString("name")
            if (name.isBlank() || zones.isEmpty() || name in existing) continue
            Protocols.save(context, of(name, zones)); n++
        }
        return n
    }
}
