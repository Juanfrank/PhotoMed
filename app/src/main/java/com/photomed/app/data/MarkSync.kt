package com.photomed.app.data

import com.photomed.app.align.InkSet
import com.photomed.app.align.InkStroke

/**
 * Marcas clínicas hechas en el modo anotación de una foto (puntos de inyección y lesiones) → registros del expediente
 * (recomendaciones 34 y 37). La foto manda: lo marcado en ella sustituye a lo que esa foto aportaba antes (borrar o
 * deshacer una marca también la quita del registro). Solo se escribe lo que cambia.
 */
object MarkSync {
    /** Lesión nueva: en el modo anotación se elige «nueva» y el número se asigna al colocarla. */
    const val NEW_LESION = "nueva"

    /**
     * Tratamiento al que van los puntos de [product] marcados en [photo]: el del mismo producto ese día (y esa zona, o
     * sin zonas); si no hay, se crea con el producto, su unidad y su lote.
     */
    fun treatmentFor(repo: PhotoRepository, exp: Expediente, photo: Photo, product: Product): Treatment {
        val day = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
        val d = day.format(java.util.Date(photo.takenAt))
        repo.treatments(exp).firstOrNull { it.product.equals(product.name, true) && day.format(java.util.Date(it.at)) == d &&
            (it.zones.isEmpty() || photo.zone in it.zones) }?.let { t ->
            return if (photo.zone in t.zones || t.zones.isEmpty()) t else t.copy(zones = t.zones + photo.zone).also { repo.saveTreatment(exp, it) }
        }
        return Treatment(at = photo.takenAt, product = product.name, unit = product.unit, lot = product.lot, zones = setOf(photo.zone))
            .also { repo.saveTreatment(exp, it) }
    }

    fun sync(repo: PhotoRepository, exp: Expediente, photo: Photo, ink: InkSet?) {
        val strokes = ink?.strokes.orEmpty()
        val name = photo.displayName
        // lesiones: una observación por marca en esta foto
        val marks = strokes.filter { it.mark == InkStroke.LESION && it.ref?.toIntOrNull() != null }
        val lesions = repo.lesions(exp)
        if (marks.isNotEmpty() || lesions.any { l -> l.observations.any { it.photo == name } }) {
            var list = lesions.map { l -> l.copy(observations = l.observations.filterNot { it.photo == name }) }
            marks.forEach { m ->
                val n = m.ref!!.toInt()
                // punto: su centro; zona: el centro de su contorno
                val p = if (m.points.isEmpty()) return@forEach else com.photomed.app.align.Pt(m.points.map { it.x }.average().toFloat(), m.points.map { it.y }.average().toFloat())
                val obs = LesionObservation(photo.takenAt, m.value.orEmpty(), photo = name)
                list = if (list.any { it.number == n }) list.map { if (it.number == n) it.copy(observations = (it.observations + obs).sortedBy { o -> o.at }) else it }
                    else list + Lesion(n, photo.zone, p.x, p.y, createdAt = photo.takenAt, observations = listOf(obs))
            }
            if (list != lesions) repo.saveLesions(exp, list, "marcas de la foto $name")
        }
        // inyecciones: los puntos de esta foto de cada tratamiento
        val inj = strokes.filter { it.mark == InkStroke.INJECTION && !it.ref.isNullOrBlank() }
        repo.treatments(exp).forEach { t ->
            val mine = inj.filter { it.ref == t.id }.mapNotNull { s -> s.points.firstOrNull()?.let { p -> InjectionPoint(photo.zone, p.x, p.y, s.value.orEmpty(), photo = name) } }
            val next = t.points.filterNot { it.photo == name } + mine
            if (next != t.points) {
                // dosis total: la suma de los puntos, si todos tienen dosis numérica
                val nums = next.map { ProductCatalog.number(it.dose) }
                val total = if (next.isNotEmpty() && nums.all { it != null }) nums.sumOf { it!! }.let { v ->
                    if (v % 1.0 == 0.0) v.toLong().toString() else String.format(java.util.Locale.getDefault(), "%.2f", v) } else t.dose
                repo.saveTreatment(exp, t.copy(points = next, dose = total))
            }
        }
    }
}
