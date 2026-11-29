package com.photomed.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Tratamiento como evento del expediente (panel de expertos, recomendación 25): qué se aplicó, cuánto, el lote, en qué
 * zonas y cuándo; las fotos se rotulan «día N» desde el último tratamiento anterior, y el control queda programado.
 * Es registro del profesional: la app no propone ni calcula dosis (ver docs/USO_PREVISTO.md).
 */
data class Treatment(
    val id: String = UUID.randomUUID().toString().take(8),
    val at: Long,
    val product: String,
    val dose: String = "",
    val unit: String = "",
    val lot: String = "",
    val zones: Set<Zone> = emptySet(),
    val notes: String = "",
    /** Fecha del control programado (null: sin control). */
    val controlAt: Long? = null,
    /** Puntos de inyección marcados en el diagrama (ver [InjectionPoint]); recomendación 34. */
    val points: List<InjectionPoint> = emptyList(),
    /** Escalas registradas por el profesional (nombre → valor), p. ej. GAIS, WSRS; no las calcula la app. */
    val scales: Map<String, String> = emptyMap(),
)

/** Punto de inyección en el diagrama de la zona (coordenadas en fracción del ancho y del alto) con su dosis. */
data class InjectionPoint(val zone: Zone, val x: Float, val y: Float, val dose: String = "", val note: String = "",
                          /** Foto en la que se marcó (modo anotación); las coordenadas son de esa foto. */
                          val photo: String = "")

object Treatments {
    const val FILE = "tratamientos.json"
    private const val DAY = 86_400_000L

    fun read(dir: File): List<Treatment> = runCatching {
        val a = JSONArray(File(dir, FILE).readText())
        (0 until a.length()).map { fromJson(a.getJSONObject(it)) }.sortedBy { it.at }
    }.getOrDefault(emptyList())

    fun write(dir: File, list: List<Treatment>) {
        com.photomed.app.align.AtomicFile.write(File(dir, FILE), JSONArray().apply { list.sortedBy { it.at }.forEach { put(toJson(it)) } }.toString(2))
    }

    /** Último tratamiento hasta [t] (el mismo día cuenta) que afecta a [zone] (o a cualquier zona si no se indicó). */
    fun lastBefore(list: List<Treatment>, t: Long, zone: Zone?): Treatment? =
        list.filter { it.at <= t + DAY / 2 && (zone == null || it.zones.isEmpty() || zone in it.zones) }.maxByOrNull { it.at }

    /** Días enteros desde el tratamiento [tr] hasta [t] (por fecha de calendario). */
    fun dayN(tr: Treatment, t: Long): Int {
        val cal = { ms: Long -> java.util.Calendar.getInstance().apply { timeInMillis = ms; set(java.util.Calendar.HOUR_OF_DAY, 12)
            set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis }
        return Math.round((cal(t) - cal(tr.at)) / DAY.toDouble()).toInt()
    }

    private fun toJson(t: Treatment) = JSONObject().put("id", t.id).put("at", t.at).put("product", t.product).put("dose", t.dose)
        .put("unit", t.unit).put("lot", t.lot).put("zones", JSONArray(t.zones.map { it.id })).put("notes", t.notes)
        .apply { t.controlAt?.let { put("controlAt", it) } }
        .put("points", JSONArray().apply { t.points.forEach { p -> put(JSONObject().put("zone", p.zone.id).put("x", p.x.toDouble())
            .put("y", p.y.toDouble()).put("dose", p.dose).put("note", p.note).put("photo", p.photo)) } })
        .put("scales", JSONObject(t.scales))

    private fun fromJson(o: JSONObject): Treatment {
        val zs = o.optJSONArray("zones") ?: JSONArray()
        val ps = o.optJSONArray("points") ?: JSONArray()
        val sc = o.optJSONObject("scales") ?: JSONObject()
        return Treatment(o.getString("id"), o.getLong("at"), o.optString("product"), o.optString("dose"), o.optString("unit"),
            o.optString("lot"), (0 until zs.length()).mapNotNull { Zone.fromId(zs.getString(it)) }.toSet(), o.optString("notes"),
            if (o.has("controlAt")) o.getLong("controlAt") else null,
            (0 until ps.length()).mapNotNull { i -> ps.getJSONObject(i).let { p -> Zone.fromId(p.optString("zone"))?.let { z ->
                InjectionPoint(z, p.getDouble("x").toFloat(), p.getDouble("y").toFloat(), p.optString("dose"), p.optString("note"), p.optString("photo")) } } },
            sc.keys().asSequence().associateWith { sc.getString(it) })
    }
}
