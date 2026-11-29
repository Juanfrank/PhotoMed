package com.photomed.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Registro de lesiones del expediente (panel de expertos, recomendación 37, con marcas manuales por el uso previsto):
 * cada lesión tiene un número fijo (L1, L2…) y su sitio en el dibujo de la zona; el profesional anota observaciones
 * fechadas (diámetro, nota). La app no detecta lesiones ni compara su evolución: solo lo guarda y lo muestra.
 */
data class Lesion(val number: Int, val zone: Zone, val x: Float, val y: Float, val label: String = "", val createdAt: Long,
                  val observations: List<LesionObservation> = emptyList(), val removedAt: Long? = null) {
    val code: String get() = "L$number"
}

data class LesionObservation(val at: Long, val diameterMm: String = "", val note: String = "",
                             /** Foto en la que se marcó (modo anotación). */
                             val photo: String = "")

object Lesions {
    const val FILE = "lesiones.json"

    fun read(dir: File): List<Lesion> = runCatching {
        val a = JSONArray(File(dir, FILE).readText())
        (0 until a.length()).mapNotNull { i -> a.getJSONObject(i).let { o -> Zone.fromId(o.optString("zone"))?.let { z ->
            val obs = o.optJSONArray("obs") ?: JSONArray()
            Lesion(o.getInt("n"), z, o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.optString("label"), o.optLong("created"),
                (0 until obs.length()).map { k -> obs.getJSONObject(k).let { LesionObservation(it.getLong("at"), it.optString("d"), it.optString("note"), it.optString("photo")) } },
                if (o.has("removed")) o.getLong("removed") else null)
        } } }
    }.getOrDefault(emptyList())

    fun write(dir: File, list: List<Lesion>) = com.photomed.app.align.AtomicFile.write(File(dir, FILE), JSONArray().apply {
        list.sortedBy { it.number }.forEach { l -> put(JSONObject().put("n", l.number).put("zone", l.zone.id).put("x", l.x.toDouble()).put("y", l.y.toDouble())
            .put("label", l.label).put("created", l.createdAt).apply { l.removedAt?.let { put("removed", it) } }
            .put("obs", JSONArray().apply { l.observations.forEach { o -> put(JSONObject().put("at", o.at).put("d", o.diameterMm).put("note", o.note).put("photo", o.photo)) } })) }
    }.toString(2))

    /** Siguiente número (no se reutilizan: una lesión retirada conserva el suyo). */
    fun nextNumber(list: List<Lesion>) = (list.maxOfOrNull { it.number } ?: 0) + 1
}
