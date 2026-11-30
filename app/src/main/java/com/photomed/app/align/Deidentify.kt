package com.photomed.app.align

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.photomed.app.data.Zone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Desidentificación visual al compartir o exportar (panel de expertos, recomendación 19): nunca se impide exportar;
 * se avisa cuando la foto permite reconocer al paciente y se ofrece tapar los ojos con una banda negra.
 */
object Deidentify {
    /** Zonas en las que la cara (o los dos ojos) quedan a la vista: se reconoce al paciente. El modo libre, por si acaso. */
    val IDENTIFIABLE = setOf(Zone.FACE_FRONTAL, Zone.FACE_OBLIQUE_R, Zone.FACE_OBLIQUE_L, Zone.FACE_PROFILE_R,
        Zone.FACE_PROFILE_L, Zone.PERIOCULAR, Zone.FREE)

    fun identifiable(zone: Zone) = zone in IDENTIFIABLE

    /** La banda sobrepasa cada ojo esta fracción de su anchura, y su alto es este múltiplo de la anchura del ojo. */
    const val MARGIN = 0.45f
    const val HEIGHT = 0.95f

    /**
     * Banda ocular (cuatro esquinas) a partir de los contornos de los ojos (`eye_l_*`, `eye_r_*`): orientada según
     * la línea que une los ojos; con un solo ojo (perfil), horizontal sobre ese ojo. Null si no hay ojos.
     */
    fun eyeBand(points: Map<String, Pt>): List<Pt>? {
        val eyes = listOf("eye_l_", "eye_r_").mapNotNull { g -> points.filterKeys { it.startsWith(g) }.values.toList().takeIf { it.size >= 4 } }
        if (eyes.isEmpty()) return null
        val all = eyes.flatten()
        val centres = eyes.map { e -> Pt(e.map { it.x }.average().toFloat(), e.map { it.y }.average().toFloat()) }
        val angle = if (centres.size == 2) atan2(centres[1].y - centres[0].y, centres[1].x - centres[0].x).let {
            // siempre de izquierda a derecha de la imagen
            if (centres[1].x < centres[0].x) atan2(centres[0].y - centres[1].y, centres[0].x - centres[1].x) else it } else 0f
        val ux = cos(angle); val uy = sin(angle); val vx = -uy; val vy = ux
        val cx = all.map { it.x }.average().toFloat(); val cy = all.map { it.y }.average().toFloat()
        val us = all.map { (it.x - cx) * ux + (it.y - cy) * uy }
        val eyeW = eyes.maxOf { e -> e.maxOf { a -> e.maxOf { b -> hypot(a.x - b.x, a.y - b.y) } } }
        val u0 = us.min() - MARGIN * eyeW; val u1 = us.max() + MARGIN * eyeW
        val half = HEIGHT * eyeW / 2f
        return listOf(u0 to -half, u1 to -half, u1 to half, u0 to half).map { (u, v) -> Pt(cx + u * ux + v * vx, cy + u * uy + v * vy) }
    }

    /** Banda en píxeles a partir de los puntos del detector (fracciones del ancho de la foto de [width] px). */
    fun eyeBandPx(points: Map<String, Pt>, width: Int): List<Pt>? =
        eyeBand(points.mapValues { (_, p) -> Pt(p.x * width, p.y * width) })

    /** Pinta la banda en una copia mutable. */
    fun drawBand(src: Bitmap, band: List<Pt>): Bitmap {
        val out = if (src.isMutable) src else src.copy(Bitmap.Config.ARGB_8888, true)
        val path = Path().apply { moveTo(band[0].x, band[0].y); band.drop(1).forEach { lineTo(it.x, it.y) }; close() }
        Canvas(out).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; style = Paint.Style.FILL })
        return out
    }

    /** Tapa los ojos en un bitmap (puntos del rostro con el detector de fotos fijas). Null si no se encontró la cara. */
    suspend fun coverEyes(context: Context, bmp: Bitmap): Bitmap? = NativeGate.run("banda ocular") {
        withContext(Dispatchers.Default) {
            val pts = runCatching { LandmarkDetector(stream = false, context, FaceEngine.get(context)).use { it.detect(Detector.FACE, bmp) } }
                .getOrDefault(emptyMap())
            // los puntos del detector van en fracciones del ancho de la foto: a píxeles (antes la banda salía diminuta en la esquina)
            eyeBandPx(pts, bmp.width)?.let { drawBand(bmp, it) }
        }
    }

    /** Tapa los ojos de un JPEG (ya sin metadatos y con la orientación aplicada) y lo reescribe. */
    suspend fun coverEyes(context: Context, file: File): Boolean {
        val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path) } ?: return false
        val out = coverEyes(context, bmp) ?: return false.also { bmp.recycle() }
        withContext(Dispatchers.IO) { file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 95, it) } }
        if (out !== bmp) bmp.recycle(); out.recycle()
        return true
    }
}
