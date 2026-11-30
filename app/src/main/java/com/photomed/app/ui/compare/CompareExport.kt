package com.photomed.app.ui.compare

import com.photomed.app.i18n.trn
import com.photomed.app.i18n.tr
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.photomed.app.align.AlignmentResult
import com.photomed.app.align.ColorAdjust
import com.photomed.app.align.ImageOps
import com.photomed.app.align.Perspective
import com.photomed.app.align.Similarity
import com.photomed.app.data.Expediente
import com.photomed.app.data.Photo
import com.photomed.app.data.PhotoMetadata
import com.photomed.app.data.PhotoRepository
import com.photomed.app.ui.formatDate
import com.photomed.app.ui.gallery.anonymizedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Exportación de la comparación tal como se ve: cada foto con la perspectiva corregida, el color
 * igualado y la alineación a la referencia aplicados (mismo encuadre 3:4), y opcionalmente una
 * composición en cuadrícula con las fechas. Se guarda en el subálbum `<expediente>/Exportadas` de
 * la galería o se comparte; sin datos del paciente por defecto.
 */
object CompareExport {
    const val WIDTH = 1080

    /**
     * Foto ajustada (perspectiva → color → semejanza a la referencia → recorte [crop] según la
     * alineación), en el encuadre 3:4.
     */
    suspend fun render(context: Context, photo: Photo, result: AlignmentResult?, color: ColorAdjust?, width: Int = WIDTH,
                       crop: Similarity? = null,
                       /** Líneas de anotación (en la foto corregida) y capas visibles, dibujadas como en pantalla. */
                       annots: List<com.photomed.app.align.AnnotLine>? = null,
                       layers: Set<com.photomed.app.align.AnnotLayer> = emptySet(),
                       /** Giro y espejo de la vista (después de alinear y recortar). */
                       orient: com.photomed.app.align.ImageEdit? = null,
                       /** Números de las líneas (comunes a todas las fotos, como en la tabla). */
                       numbers: Map<String, Int>? = null,
                       /** Opacidad de los trazos y los números (la de la pantalla). */
                       annotAlpha: Float = 1f,
                       /** Capas: imagen, diagrama y anotaciones (el overlay son las etiquetas). */
                       view: ViewLayers = ViewLayers(),
                       /** Anotaciones (en la foto corregida, como [annots]). */
                       ink: List<com.photomed.app.align.InkStroke> = emptyList()): Bitmap {
        var bmp = ImageOps.load34(context, photo.uri, width)
        val ks = result?.keystoneDeg ?: 0f
        return withContext(Dispatchers.Default) {
            if (ks != 0f) bmp = ImageOps.correctPerspective(bmp, ks, Perspective.DEFAULT_FOCAL)
            if (color != null) {
                val px = IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
                bmp = Bitmap.createBitmap(color.apply(px), bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
            }
            // capa 1: sin la imagen, fondo negro del mismo tamaño
            if (!view.image) bmp = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLACK) }
            // capa 2: diagrama facial
            if (view.diagram && annots != null && layers.isNotEmpty()) bmp = drawAnnotations(bmp, annots, layers,
                numbers ?: com.photomed.app.align.MeasureNumbering.of(listOf(annots)), annotAlpha)
            // capa 3: anotaciones
            if (view.notes && ink.isNotEmpty()) {
                bmp = if (bmp.isMutable) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true)
                val w = bmp.width.toFloat()
                com.photomed.app.align.InkRenderer.draw(Canvas(bmp), com.photomed.app.ui.gallery.MarkLayers.filter(ink), w, { p -> android.graphics.PointF(p.x * w, p.y * w) }, textScale = w / 400f)
            }
            val out = transformed(bmp, withCrop(result?.transform, crop))
            if (orient == null || orient.isIdentity) out else orient.copy(crop = null).apply(out)
        }
    }

    /** Dibuja las anotaciones visibles sobre una copia de la foto (mismo estilo que en pantalla). */
    fun drawAnnotations(src: Bitmap, lines: List<com.photomed.app.align.AnnotLine>, layers: Set<com.photomed.app.align.AnnotLayer>,
                        numbers: Map<String, Int> = com.photomed.app.align.MeasureNumbering.of(listOf(lines)),
                        /** Opacidad de los trazos y los números (como en pantalla). */
                        alpha: Float = 1f): Bitmap {
        val b = src.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(b); val w = b.width.toFloat()
        val k = w / 1080f * 3f
        for (l in lines) {
            if (l.layer !in layers || l.points.size < 2) continue
            val path = android.graphics.Path()
            l.points.forEachIndexed { i, q -> if (i == 0) path.moveTo(q.x * w, q.y * w) else path.lineTo(q.x * w, q.y * w) }
            if (l.closed) path.close()
            val col = com.photomed.app.ui.camera.lineColor(l).let { android.graphics.Color.argb((it.alpha * alpha * 255).toInt(), (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) }
            if (l.filled) {
                c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = (col and 0x00FFFFFF) or ((0x48 * alpha).toInt() shl 24) })
                continue
            }
            val dash = if (l.estimated) android.graphics.DashPathEffect(floatArrayOf(7f * k, 5f * k), 0f) else null
            fun paint(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = width; this.color = color; strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND; pathEffect = dash
            }
            c.drawPath(path, paint(android.graphics.Color.argb((255 * com.photomed.app.ui.camera.LayerPalette.HALO_ALPHA * alpha).toInt(), 0, 0, 0), 3.6f * k))
            c.drawPath(path, paint(col, 1.5f * k))
        }
        // números (los mismos que en la tabla de medidas)
        val r = 5.5f * k
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textAlign = Paint.Align.CENTER; textSize = r * 1.15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD; this.alpha = (255 * alpha).toInt() }
        val visible = lines.filter { it.layer in layers }
        for (pl in com.photomed.app.align.MeasureNumbering.place(visible, numbers, r / w, visible)) {
            val n = numbers[pl.line.metrics!!.name] ?: continue
            val x = pl.at.x * w; val y = pl.at.y * w; val tx = pl.target.x * w; val ty = pl.target.y * w
            val col = com.photomed.app.ui.camera.lineColor(pl.line).let { android.graphics.Color.argb((255 * alpha).toInt(), (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) }
            val dl = kotlin.math.hypot(tx - x, ty - y).coerceAtLeast(1f)
            c.drawLine(x + (tx - x) / dl * r, y + (ty - y) / dl * r, tx, ty, Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 0.7f * k; color = col })
            c.drawCircle(x, y, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb((230 * alpha).toInt(), 32, 32, 32) })
            c.drawCircle(x, y, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f * k / 1.5f; color = col })
            c.drawText(n.toString(), x, y + txt.textSize * 0.36f, txt)
        }
        return b
    }

    /** Semejanza de la foto seguida del recorte común (si lo hay). */
    fun withCrop(t: Similarity?, crop: Similarity?): Similarity? = if (crop == null) t else crop.compose(t ?: Similarity.IDENTITY)

    /** Aplica la semejanza (unidades del ancho, origen arriba-izquierda) como en la vista previa. */
    fun transformed(src: Bitmap, t: Similarity?): Bitmap {
        if (t == null || (t.scale == 1f && t.rotation == 0f && t.tx == 0f && t.ty == 0f)) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val m = matrixOf(t, src.width.toFloat())
        Canvas(out).apply { drawColor(android.graphics.Color.BLACK); drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG)) }
        return out
    }

    /** Matriz equivalente a [Modifier.alignedBy]: p' = T + R·S·p. */
    fun matrixOf(t: Similarity, width: Float) = Matrix().apply {
        setScale(t.scale, t.scale)
        postRotate(t.rotationDegrees)
        postTranslate(t.tx * width, t.ty * width)
    }

    /** Composición en cuadrícula (celdas 3:4) con la etiqueta de cada foto; [cols] fija las columnas (lado a lado = n). */
    fun composite(images: List<Pair<Bitmap, String>>, cellW: Int = 540, cols0: Int? = null): Bitmap {
        val n = images.size
        val cols = cols0 ?: if (n <= 3) n else ceil(sqrt(n.toDouble())).toInt()
        val rows = (n + cols - 1) / cols
        // celdas con la proporción de las fotos (3:4, o 4:3 si la vista está girada)
        val cellH = images.firstOrNull()?.first?.let { cellW * it.height / it.width } ?: (cellW * 4 / 3); val gap = 8
        val out = Bitmap.createBitmap(cols * cellW + (cols + 1) * gap, rows * cellH + (rows + 1) * gap, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(android.graphics.Color.rgb(0x1B, 0x1B, 0x1F))
        val img = Paint(Paint.FILTER_BITMAP_FLAG)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = cellW * 0.05f; typeface = Typeface.DEFAULT_BOLD }
        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
        images.forEachIndexed { i, (b, label) ->
            val x = gap + (i % cols) * (cellW + gap); val y = gap + (i / cols) * (cellH + gap)
            c.drawBitmap(b, null, RectF(x.toFloat(), y.toFloat(), (x + cellW).toFloat(), (y + cellH).toFloat()), img)
            if (label.isEmpty()) return@forEachIndexed
            val pad = cellW * 0.02f
            val tw = text.measureText(label)
            c.drawRoundRect(RectF(x + pad, y + pad, x + pad * 3 + tw, y + pad * 3 + text.textSize), pad, pad, pill)
            c.drawText(label, x + pad * 2, y + pad * 1.6f + text.textSize, text)
        }
        return out
    }

    /** Animación GIF: [SLIDE] desplazamiento (cortinilla como el deslizador) o [FADE] fundido. */
    enum class GifMode(private val labelEs: String) {
        SLIDE(trn("Desplazamiento")), FADE(trn("Fundido"));
        val label: String get() = tr(labelEs)
    }

    const val GIF_W = 480
    /**
     * Duración de cada cuadro de la transición del GIF: 40 ms = 25 cuadros/s (los retardos del GIF van
     * en centésimas y por debajo de 20 ms varios visores los ralentizan a 100 ms).
     */
    const val GIF_STEP_MS = 40

    /** Tiempos del GIF: [holdMs] cada foto quieta y [transitionMs] el paso a la siguiente (0 = corte). */
    data class GifTiming(val holdMs: Int = 1200, val transitionMs: Int = 700) {
        /** Cuadros intermedios de la transición en el GIF. */
        val steps: Int get() = if (transitionMs <= 0) 0 else (transitionMs / GIF_STEP_MS.toFloat()).roundToInt().coerceIn(2, 75)
        val stepMs: Int get() = if (steps == 0) 0 else GIF_STEP_MS
        /** Duración de un ciclo completo (ida y vuelta) con [n] fotos. */
        fun cycleMs(n: Int) = gifSchedule(n, this).sumOf { it.ms }
    }

    /**
     * Un cuadro de la animación: par de fotos [a] → [a]+1 con avance [t] (0 = solo [a], 1 = solo la
     * siguiente, ambas a pantalla completa) y su duración.
     */
    data class GifStep(val a: Int, val t: Float, val ms: Int)

    /** Tramo de la línea de tiempo: par [a] de [from] a [to] (iguales: foto quieta) durante [ms]. */
    data class Segment(val a: Int, val from: Float, val to: Float, val ms: Int)

    /** Aceleración y frenado suaves (smoothstep): el movimiento no arranca ni para de golpe. */
    fun ease(u: Float): Float { val x = u.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }

    /**
     * Línea de tiempo en ida y vuelta (ping-pong): 1 → 2 → … → n y de vuelta n → … → 2, de modo que al
     * repetirse en bucle el final enlaza con el principio sin salto. Cada foto se muestra quieta y
     * completa [GifTiming.holdMs] (una sola vez por pasada: los extremos no se duplican).
     */
    fun timeline(n: Int, timing: GifTiming): List<Segment> {
        if (n < 2) return listOf(Segment(0, 0f, 0f, timing.holdMs.coerceAtLeast(100)))
        val trans = timing.steps * timing.stepMs
        val hold = timing.holdMs.coerceAtLeast(if (trans == 0) 100 else 0)
        fun full(j: Int) = if (j == n - 1) Segment(n - 2, 1f, 1f, hold) else Segment(j, 0f, 0f, hold)
        val out = ArrayList<Segment>()
        fun add(s: Segment) { if (s.ms > 0) out += s }
        for (j in 0 until n - 1) { add(full(j)); add(Segment(j, 0f, 1f, trans)) }          // ida
        for (j in n - 1 downTo 1) { add(full(j)); add(Segment(j - 1, 1f, 0f, trans)) }     // vuelta
        return out
    }

    /**
     * Guion del GIF: la [timeline] con cada transición en [GifTiming.steps] cuadros de
     * [GIF_STEP_MS] estrictamente entre 0 y 1, con aceleración y frenado suaves ([ease]).
     */
    fun gifSchedule(n: Int, timing: GifTiming): List<GifStep> {
        val out = ArrayList<GifStep>()
        for (sg in timeline(n, timing)) {
            if (sg.from == sg.to) { out += GifStep(sg.a, sg.from, sg.ms); continue }
            for (k in 1..timing.steps) out += GifStep(sg.a, sg.from + (sg.to - sg.from) * ease(k / (timing.steps + 1f)), timing.stepMs)
        }
        return out
    }

    /**
     * Estado de la animación en el instante [timeMs] (en bucle): par de fotos y avance, según el
     * mismo guion que el GIF ([gifSchedule]) para que la vista previa sea idéntica.
     */
    fun gifStateAt(timeMs: Long, n: Int, timing: GifTiming): Pair<Int, Float> {
        if (n < 2) return 0 to 0f
        val s = gifSchedule(n, timing)
        val total = s.sumOf { it.ms }.coerceAtLeast(1)
        var t = (timeMs % total).toInt()
        for (f in s) { if (t < f.ms) return f.a to f.t; t -= f.ms }
        return s.last().a to s.last().t
    }

    /**
     * Estado continuo en [timeMs] (vídeo y vista previa del MP4): el avance exacto de ese instante, sin
     * cuantizar en los pasos del GIF.
     */
    fun smoothStateAt(timeMs: Double, n: Int, timing: GifTiming): Pair<Int, Float> {
        if (n < 2) return 0 to 0f
        val tl = timeline(n, timing)
        val total = tl.sumOf { it.ms }.coerceAtLeast(1)
        var t = ((timeMs % total) + total) % total
        for (sg in tl) {
            if (t < sg.ms) return sg.a to (if (sg.from == sg.to) sg.from else sg.from + (sg.to - sg.from) * ease((t / sg.ms).toFloat()))
            t -= sg.ms
        }
        return tl.last().a to tl.last().to
    }

    /** Dibuja un cuadro: foto [a] → [b] con avance [t] (fundido o cortinilla) y sus etiquetas. */
    fun drawGifFrame(c: Canvas, w: Int, h: Int, a: Bitmap, b: Bitmap, la: String, lb: String, t: Float, mode: GifMode) {
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = w * 0.045f; typeface = Typeface.DEFAULT_BOLD }
        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
        fun label(s: String, right: Boolean) {
            if (s.isEmpty()) return
            val pad = w * 0.02f; val tw = text.measureText(s)
            // la segunda («después») abajo a la derecha: no se superpone con la primera
            val x0 = if (right) w - pad * 3 - tw else pad
            val y0 = if (right) h - pad * 3 - text.textSize else pad
            c.drawRoundRect(RectF(x0, y0, x0 + pad * 2 + tw, y0 + pad * 2 + text.textSize), pad, pad, pill)
            c.drawText(s, x0 + pad, y0 + pad * 0.6f + text.textSize, text)
        }
        val dst = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val img = Paint(Paint.FILTER_BITMAP_FLAG)
        // extremos: una sola foto completa (sin franja ni línea divisoria)
        if (t <= 0f) { c.drawBitmap(a, null, dst, img); label(la, false); return }
        if (t >= 1f) { c.drawBitmap(b, null, dst, img); label(lb, false); return }
        c.drawBitmap(a, null, dst, img)
        when (mode) {
            GifMode.FADE -> {
                c.drawBitmap(b, null, dst, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (t * 255).roundToInt() })
                label(if (t < 0.5f) la else lb, false)
            }
            GifMode.SLIDE -> {
                val x = w * (1f - t)
                c.save(); c.clipRect(x, 0f, w.toFloat(), h.toFloat()); c.drawBitmap(b, null, dst, img); c.restore()
                c.drawLine(x, 0f, x, h.toFloat(), Paint().apply { color = android.graphics.Color.WHITE; strokeWidth = w * 0.006f })
                label(la, false); label(lb, true)
            }
        }
    }

    /** Tamaño de los cuadros para [images] con ancho [w] (alto par, proporción de la primera). */
    fun frameSize(images: List<Pair<Bitmap, String>>, w: Int, align: Int = 2): Pair<Int, Int> {
        val h0 = images.firstOrNull()?.first?.let { w * it.height / it.width } ?: (w * 4 / 3)
        return w to (h0 / align * align).coerceAtLeast(align)
    }

    /** Pinta el estado ([a], [t]) en [bmp] (fotos ya escaladas a su tamaño), con el logo. */
    fun paintState(bmp: Bitmap, scaled: List<Pair<Bitmap, String>>, a: Int, t: Float, mode: GifMode,
                   watermark: com.photomed.app.export.Watermark.Mark?) {
        val w = bmp.width; val h = bmp.height
        val (ba, la) = scaled[a]; val (bb, lb) = scaled[(a + 1).coerceAtMost(scaled.size - 1)]
        bmp.eraseColor(android.graphics.Color.BLACK)
        Canvas(bmp).let { c -> drawGifFrame(c, w, h, ba, bb, la, lb, t, mode); com.photomed.app.export.Watermark.draw(c, w, h, watermark) }
    }

    /** Pinta cada cuadro del guion ([gifSchedule]) a [w]×[h] y lo entrega con su duración. */
    fun renderFrames(images: List<Pair<Bitmap, String>>, mode: GifMode, timing: GifTiming, w: Int, h: Int,
                     watermark: com.photomed.app.export.Watermark.Mark? = null,
                     sink: (IntArray, Int) -> Unit) {
        val scaled = images.map { (b, l) -> Bitmap.createScaledBitmap(b, w, h, true) to l }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (s in gifSchedule(scaled.size, timing)) {
            paintState(bmp, scaled, s.a, s.t, mode, watermark)
            sink(IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }, s.ms)
        }
    }

    /** Cuadros del GIF (ida y vuelta, ver [gifSchedule]) por fundido o cortinilla (como el deslizador). */
    fun gifFrames(images: List<Pair<Bitmap, String>>, mode: GifMode, timing: GifTiming = GifTiming()): List<Pair<IntArray, Int>> {
        val (w, h) = frameSize(images, GIF_W)
        val out = ArrayList<Pair<IntArray, Int>>()
        renderFrames(images, mode, timing, w, h) { px, ms -> out += px to ms }
        return out
    }

    /** Texto de la franja de trazabilidad: orientativo, escala de las medidas y versión de la app (que fija la del análisis). */
    fun traceFooter(scale: String?): String =
        tr("Trazos y medidas orientativos, no diagnósticos") + (scale?.let { " · " + tr("escala: %1\$s", scaleLabel(it)) } ?: "") +
            " · PhotoMed " + com.photomed.app.BuildConfig.VERSION_NAME

    /** [b] con una franja oscura debajo con [text] (no tapa la foto). */
    fun withFooter(b: Bitmap, text: String): Bitmap {
        val h = (b.width * 0.035f).coerceAtLeast(18f)
        val out = Bitmap.createBitmap(b.width, b.height + h.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(android.graphics.Color.rgb(24, 24, 24)); c.drawBitmap(b, 0f, 0f, null)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(220, 220, 220); textSize = h * 0.5f }
        // si no cabe, se reduce
        val tw = p.measureText(text); if (tw > b.width * 0.96f) p.textSize *= b.width * 0.96f / tw
        c.drawText(text, b.width * 0.02f, b.height + h * 0.68f, p)
        return out
    }

    private fun jpeg(b: Bitmap, f: File): File = f.also { out -> out.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) } }

    /** [eyesMissed]: fotos en que se pidió tapar los ojos y no se encontró la cara (van sin banda). */
    data class Result(val files: List<File>, val failed: Int, val eyesMissed: Int = 0)

    /**
     * Genera los archivos de la exportación en [dir]. Con [anonymize] los nombres no contienen
     * datos del paciente y no se escriben metadatos; si no, se copian los del original (EXIF/XMP).
     */
    suspend fun build(
        context: Context, repo: PhotoRepository, seq: List<Photo>,
        results: Map<String, AlignmentResult>, colors: Map<String, ColorAdjust>,
        individual: Boolean, grid: Boolean, anonymize: Boolean, dir: File,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
        /** Composición lado a lado (una fila). */
        side: Boolean = false,
        /** Animación GIF (null = no). */
        gif: GifMode? = null,
        gifTiming: GifTiming = GifTiming(),
        /** La animación como vídeo MP4 (H.264) en lugar de GIF. */
        mp4: Boolean = false,
        /** Logo para las imágenes exportadas (ver [com.photomed.app.export.Watermark]). */
        watermark: com.photomed.app.export.Watermark.Mark? = null,
        /** Recorte común según la alineación (ver [overlapCrop]). */
        crop: Similarity? = null,
        /** Etiquetas (fecha, y hora si hay fotos del mismo día); por defecto, la fecha. */
        labels: List<String>? = null,
        /** Anotaciones por clave de foto y capas visibles. */
        annots: Map<String, List<com.photomed.app.align.AnnotLine>> = emptyMap(),
        layers: Set<com.photomed.app.align.AnnotLayer> = emptySet(),
        annotAlpha: Float = 1f,
        /** Giro y espejo de la vista. */
        orient: com.photomed.app.align.ImageEdit? = null,
        /** Orden de presentación (índices de [seq]) para la cuadrícula y lado a lado. */
        order: List<Int>? = null,
        /** Capas de la imagen exportada (sin overlay: sin etiquetas de fecha). */
        view: ViewLayers = ViewLayers(),
        ink: Map<String, List<com.photomed.app.align.InkStroke>> = emptyMap(),
        /** Banda ocular en las fotos en que se reconoce al paciente (ver [com.photomed.app.align.Deidentify]). */
        coverEyes: Boolean = false,
        /** Informe PDF (clínico o para el paciente) o medidas en CSV (ver [com.photomed.app.export.Report]). */
        document: ExportKind? = null,
        /** Paciente y expediente para el encabezado del informe clínico (null: anonimizado). */
        patientLine: String? = null,
        /** Trazabilidad del informe (alineación, color, recorte). */
        trace: List<String> = emptyList(),
        /** Tratamientos del expediente (los de la zona hasta la última foto entran en el informe). */
        treatments: List<com.photomed.app.data.Treatment> = emptyList(),
    ): Result {
        dir.mkdirs()
        val files = mutableListOf<File>(); var failed = 0; var eyesMissed = 0
        val rendered = mutableListOf<Pair<Bitmap, String>>()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val numbers = com.photomed.app.align.MeasureNumbering.of(annots.values.toList())
        // con trazos o medidas visibles: franja de trazabilidad (orientativo · escala · versión) en las imágenes fijas
        val visible = if (view.diagram) annots.values.flatten().filter { it.layer in layers } else emptyList()
        val footer = if (visible.isEmpty()) null else traceFooter(visible.firstNotNullOfOrNull { it.metrics?.scale })
        fun stamped(b: Bitmap) = footer?.let { withFooter(b, it) } ?: b
        seq.forEachIndexed { i, p ->
            coroutineContext.ensureActive()
            onProgress(i, seq.size)
            val b0 = runCatching { render(context, p, results[p.key], colors[p.key], crop = crop, annots = annots[p.key], layers = layers, orient = orient, numbers = numbers, annotAlpha = annotAlpha,
                view = view, ink = ink[p.key].orEmpty()) }.getOrNull()
            if (b0 == null) { failed++; return@forEachIndexed }
            val b = if (coverEyes && com.photomed.app.align.Deidentify.identifiable(p.zone))
                com.photomed.app.align.Deidentify.coverEyes(context, b0) ?: b0.also { eyesMissed++ } else b0
            val d = labels?.getOrNull(i) ?: formatDate(p.takenAt)
            val label = if (!view.overlay) "" else if (seq.size == 2) (if (i == 0) tr("Antes · %1\$s", d) else tr("Después · %1\$s", d)) else "${i + 1} · $d"
            rendered += (if (grid || side || gif != null || document != null) Bitmap.createScaledBitmap(b, 540, 540 * b.height / b.width, true) else b) to label
            if (individual) withContext(Dispatchers.IO) {
                val name = if (anonymize) anonymizedName(p, i + 1, seq.minOf { it.takenAt }).removeSuffix(".jpg") + "_ajustada.jpg"
                else p.displayName.removeSuffix(".jpg") + "_ajustada.jpg"
                val f = jpeg(com.photomed.app.export.Watermark.apply(stamped(b), watermark), File(dir, name))
                if (!anonymize) runCatching { repo.readInfo(p)?.let { PhotoMetadata.write(f, it) } }
                files += f
            }
        }
        val zone = seq.first().zone.id
        val shown = order?.filter { it in rendered.indices }?.takeIf { it.size == rendered.size }?.map { rendered[it] } ?: rendered
        if (grid && rendered.size >= 2) withContext(Dispatchers.IO) {
            val g = withContext(Dispatchers.Default) { composite(shown) }
            files += jpeg(com.photomed.app.export.Watermark.apply(stamped(g), watermark), File(dir, "PhotoMed_${zone}_comparacion_${rendered.size}_$stamp.jpg"))
        }
        if (side && rendered.size >= 2) withContext(Dispatchers.IO) {
            val g = withContext(Dispatchers.Default) { composite(shown, cols0 = shown.size) }
            files += jpeg(com.photomed.app.export.Watermark.apply(stamped(g), watermark), File(dir, "PhotoMed_${zone}_lado_a_lado_${rendered.size}_$stamp.jpg"))
        }
        if (gif != null && rendered.size >= 2) {
            coroutineContext.ensureActive()
            val kind = if (gif == GifMode.FADE) "fundido" else "desplazamiento"
            if (mp4) {
                val f = File(dir, "PhotoMed_${zone}_${kind}_${rendered.size}_$stamp.mp4")
                withContext(Dispatchers.Default) { Mp4Encoder.encode(rendered, gif, gifTiming, f, watermark) }
                files += f
            } else {
                val bytes = withContext(Dispatchers.Default) {
                    val (w, h) = frameSize(rendered, GIF_W)
                    val enc = GifEncoder(w, h)
                    renderFrames(rendered, gif, gifTiming, w, h, watermark) { px, ms -> enc.add(px, ms) }
                    enc.toByteArray()
                }
                withContext(Dispatchers.IO) {
                    files += File(dir, "PhotoMed_${zone}_${kind}_${rendered.size}_$stamp.gif").also { it.writeBytes(bytes) }
                }
            }
        }
        if (document != null && rendered.isNotEmpty()) withContext(Dispatchers.IO) {
            val dates = seq.mapIndexed { i, p -> labels?.getOrNull(i) ?: formatDate(p.takenAt) }
            val rows = com.photomed.app.export.Report.rows(seq.map { annots[it.key].orEmpty() }, layers)
            if (document == ExportKind.CSV) {
                files += File(dir, "PhotoMed_${zone}_medidas_$stamp.csv").also { it.writeText("\uFEFF" + com.photomed.app.export.Report.csv(dates, rows)) }
            } else {
                val patient = document == ExportKind.REPORT_PATIENT
                val scale = visible.firstNotNullOfOrNull { it.metrics?.scale }
                val content = com.photomed.app.export.Report.Content(
                    title = if (patient) tr("Su seguimiento fotográfico") else tr("Informe de comparación fotográfica"),
                    patient = patientLine,
                    subtitle = tr("%1\$s · %2\$s", seq.first().zone.label, if (dates.size >= 2) tr("%1\$s a %2\$s", dates.first(), dates.last()) else dates.first()),
                    images = shown.map { (b, _) -> b }.zip(order?.takeIf { it.size == dates.size }?.map { dates[it] } ?: dates),
                    dates = dates, rows = if (patient) rows else rows,
                    legend = layers.filter { l -> visible.any { it.layer == l } }.map { it.label to com.photomed.app.ui.camera.annotColor(it).toArgbInt() },
                    trace = listOf(tr("Generado: %1\$s", formatDate(System.currentTimeMillis())), "PhotoMed " + com.photomed.app.BuildConfig.VERSION_NAME) +
                        listOfNotNull(scale?.let { tr("escala: %1\$s", scaleLabel(it)) }) + trace,
                    forPatient = patient,
                    treatments = treatmentLines(treatments, seq, patient))
                files += File(dir, "PhotoMed_${zone}_${if (patient) "informe_paciente" else "informe"}_$stamp.pdf").also { com.photomed.app.export.Report.pdf(content, it) }
            }
        }
        onProgress(seq.size, seq.size)
        return Result(files, failed, eyesMissed)
    }

    /** Tratamientos de la zona hasta la última foto, una línea por tratamiento (el del paciente, sin lote ni puntos). */
    fun treatmentLines(list: List<com.photomed.app.data.Treatment>, seq: List<Photo>, patient: Boolean): List<String> {
        val zone = seq.firstOrNull()?.zone ?: return emptyList()
        val end = seq.maxOf { it.takenAt } + 43_200_000L
        return list.filter { it.at <= end && (it.zones.isEmpty() || zone in it.zones) }.sortedBy { it.at }.map { t ->
            listOfNotNull(formatDate(t.at), t.product, "${t.dose} ${t.unit}".trim().takeIf { it.isNotEmpty() },
                t.lot.takeIf { !patient && it.isNotBlank() }?.let { tr("lote %1\$s", it) },
                t.points.takeIf { !patient && it.isNotEmpty() }?.let { com.photomed.app.ui.expediente.injectionSummary(t) },
                t.scales.takeIf { !patient && it.isNotEmpty() }?.entries?.joinToString(", ") { "${it.key} ${it.value}" }).joinToString(" · ")
        }
    }

    /** Guarda los archivos en la galería (subálbum Exportadas del expediente). */
    suspend fun saveToGallery(repo: PhotoRepository, exp: Expediente, files: List<File>): Int = withContext(Dispatchers.IO) {
        files.count { f -> runCatching { repo.saveExport(exp, f, f.name) }.isSuccess }
    }

    fun share(context: Context, files: List<File>, anonymize: Boolean) {
        val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris[0]) }
        else Intent(Intent.ACTION_SEND_MULTIPLE).apply { putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris)) }
        val exts = files.map { it.extension.lowercase() }.toSet()
        intent.type = when {
            exts == setOf("pdf") -> "application/pdf"
            exts == setOf("csv") -> "text/csv"
            "pdf" in exts || "csv" in exts -> "*/*"
            exts == setOf("mp4") -> "video/mp4"
            "mp4" in exts -> "*/*"
            exts == setOf("gif") -> "image/gif"
            "gif" in exts -> "image/*"
            else -> "image/jpeg"
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, if (anonymize) tr("Compartir (anonimizada)") else tr("Compartir")))
    }
}

private fun androidx.compose.ui.graphics.Color.toArgbInt(): Int = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())
