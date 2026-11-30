package com.photomed.app.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.photomed.app.align.AnnotLayer
import com.photomed.app.align.AnnotLine
import com.photomed.app.align.LineMetrics
import com.photomed.app.i18n.tr
import com.photomed.app.i18n.trData
import com.photomed.app.i18n.trn
import java.io.File
import java.util.Locale

/**
 * Informe PDF de una comparación y medidas en CSV (panel de expertos, recomendación 26): versión clínica (tabla de
 * medidas con su diferencia, leyenda, aviso y trazabilidad) y versión para el paciente en lenguaje llano.
 */
object Report {
    /** Valores numéricos de una medida, con su etiqueta y unidad (en español: se traduce al mostrarla). */
    fun values(m: LineMetrics): List<Pair<String, Float?>> = when {
        m.isFeature -> m.features
        m.areaMm2 != null || m.deltaE != null -> listOf(trn("Área, cm²") to m.areaMm2?.div(100f), trn("ΔL* frente a la mejilla") to m.deltaL,
            trn("ΔE*ab frente a la mejilla") to m.deltaE, trn("ITA°") to m.ita)
        else -> listOf(trn("Longitud, mm") to m.lengthMm, trn("Ancho, mm") to m.widthMm, trn("Profundidad, mm") to m.depthMm,
            trn("Contraste ΔL*") to m.contrastL, trn("Grado (0–5)") to m.grade?.toFloat())
    }

    /** Fila de la tabla: medida, magnitud, un valor por fecha y diferencia (última − primera con valor). */
    data class Row(val name: String, val label: String, val values: List<Float?>) {
        val delta: Float? get() { val v = values.filterNotNull(); return if (v.size >= 2) v.last() - v.first() else null }
    }

    /** Filas a partir de las líneas de cada foto (en el orden de [columns]), solo de las capas [layers]. */
    fun rows(columns: List<List<AnnotLine>>, layers: Set<AnnotLayer>): List<Row> {
        val byName = columns.map { c -> c.filter { it.layer in layers && it.metrics != null }.associateBy { it.metrics!!.name } }
        val names = LinkedHashSet<String>().apply { byName.forEach { addAll(it.keys) } }
        return names.flatMap { n ->
            val per = byName.map { it[n]?.metrics?.let(::values)?.toMap() }
            val labels = LinkedHashSet<String>().apply { per.forEach { it?.keys?.let(::addAll) } }
            labels.map { l -> Row(n, l, per.map { it?.get(l) }) }.filter { r -> r.values.any { it != null } }
        }
    }

    /** Repetibilidad de una medida (recomendación 38): media, desviación típica y coeficiente de variación (%). */
    data class Repeat(val name: String, val label: String, val n: Int, val mean: Double, val sd: Double) {
        val cv: Double? get() = if (kotlin.math.abs(mean) < 1e-9) null else sd / kotlin.math.abs(mean) * 100
    }

    /** Para cada medida con al menos 3 valores (fotos repetidas de la misma toma). */
    fun repeatability(rows: List<Row>): List<Repeat> = rows.mapNotNull { r ->
        val v = r.values.filterNotNull().map { it.toDouble() }
        if (v.size < 3) null else {
            val m = v.average(); val sd = kotlin.math.sqrt(v.sumOf { (it - m) * (it - m) } / (v.size - 1))
            Repeat(r.name, r.label, v.size, m, sd)
        }
    }

    private fun num(v: Float?) = v?.let { String.format(Locale.US, "%.2f", it) } ?: ""

    /** CSV (separador «;», decimales con punto) con las medidas: una columna por fecha y la diferencia. */
    fun csv(dates: List<String>, rows: List<Row>): String = buildString {
        fun cell(s: String) = if (s.any { it == ';' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        appendLine((listOf(tr("Medida"), tr("Magnitud")) + dates + tr("Diferencia")).joinToString(";") { cell(it) })
        rows.forEach { r -> appendLine((listOf(trData(r.name), tr(r.label)) + r.values.map(::num) + num(r.delta)).joinToString(";") { cell(it) }) }
    }

    /** Frase llana para el paciente sobre una arruga o surco (por el grado o la profundidad), o null si no aplica. */
    fun plain(r: List<Row>): String? {
        val g = r.firstOrNull { it.label == "Grado (0–5)" }?.values?.filterNotNull()
        val d = r.firstOrNull { it.label == "Profundidad, mm" }?.values?.filterNotNull()
        val change = when {
            g != null && g.size >= 2 && g.last() != g.first() -> if (g.last() < g.first()) -1 else 1
            d != null && d.size >= 2 && d.first() > 0f && kotlin.math.abs(d.last() - d.first()) / d.first() > 0.15f -> if (d.last() < d.first()) -1 else 1
            g != null && g.size >= 2 || d != null && d.size >= 2 -> 0
            else -> return null
        }
        return when (change) { -1 -> tr("se ve más suave"); 1 -> tr("se ve más marcada"); else -> tr("sin cambios apreciables") }
    }

    /** Página A4 en puntos. */
    private const val PW = 595; private const val PH = 842; private const val M = 36f

    class Content(
        val title: String,
        /** Paciente y expediente (solo en el informe clínico sin anonimizar). */
        val patient: String?,
        val subtitle: String,
        val images: List<Pair<Bitmap, String>>,
        val dates: List<String>,
        val rows: List<Row>,
        /** Capas visibles con su color, para la leyenda. */
        val legend: List<Pair<String, Int>>,
        /** Trazabilidad: versión de la app, escala, alineación y color. */
        val trace: List<String>,
        val forPatient: Boolean,
        /** Tratamientos registrados entre las fechas (recomendación 25 y 34), una línea cada uno. */
        val treatments: List<String> = emptyList(),
    )

    /** Destino de las páginas (el PDF; en las pruebas, mapas de bits). */
    interface Pages { fun start(n: Int, w: Int, h: Int): Canvas; fun finish() }

    fun pdf(c: Content, out: File) {
        val doc = PdfDocument()
        var cur: PdfDocument.Page? = null
        render(c, object : Pages {
            override fun start(n: Int, w: Int, h: Int) = doc.startPage(PdfDocument.PageInfo.Builder(w, h, n).create()).also { cur = it }.canvas
            override fun finish() { cur?.let { doc.finishPage(it) }; cur = null }
        })
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
    }

    /** Compone el informe en páginas A4; devuelve el número de páginas. */
    fun render(c: Content, sink: Pages): Int {
        var pageNo = 0
        var page: Canvas? = null
        var y = 0f
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = android.graphics.Color.BLACK }
        val small = TextPaint(text).apply { textSize = 8f; color = android.graphics.Color.DKGRAY }
        val bold = TextPaint(text).apply { isFakeBoldText = true }
        val big = TextPaint(bold).apply { textSize = 16f }
        val footer = if (c.forPatient) tr("Las fotos y cifras muestran cómo se ve la zona en cada visita; son orientativas y la valoración es de su médico.")
            else tr("Trazos, medidas y resultados automáticos orientativos, no diagnósticos ni validados clínicamente. No sustituyen la valoración clínica.")
        fun finish() { page?.let { cv ->
            cv.drawLine(M, PH - 44f, PW - M, PH - 44f, small)
            cv.drawText(footer, M, PH - 32f, small)
            cv.drawText(tr("PhotoMed %1\$s · página %2\$d", com.photomed.app.BuildConfig.VERSION_NAME, pageNo), M, PH - 20f, small)
            sink.finish() } }
        fun newPage(): Canvas { finish(); pageNo++; page = sink.start(pageNo, PW, PH); y = M; return page!! }
        fun ensure(h: Float): Canvas { if (page == null || y + h > PH - 56f) newPage(); return page!! }
        fun para(s: String, p: TextPaint, gap: Float = 4f) {
            val l = StaticLayout.Builder.obtain(s, 0, s.length, p, (PW - 2 * M).toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            val cv = ensure(l.height.toFloat()); cv.save(); cv.translate(M, y); l.draw(cv); cv.restore(); y += l.height + gap
        }

        newPage()
        para(c.title, big, 2f)
        c.patient?.let { para(it, bold, 2f) }
        para(c.subtitle, text, 10f)
        // fotos: hasta 3 por fila, con su fecha debajo
        if (c.images.isNotEmpty()) {
            val cols = minOf(3, c.images.size)
            // como mucho ~ 40 % del alto de la página por fila
            val maxH = PH * 0.4f
            val cw0 = (PW - 2 * M - (cols - 1) * 8f) / cols
            c.images.chunked(cols).forEach { row ->
                val ratio = row.maxOf { (b, _) -> b.height.toFloat() / b.width }
                val cw = minOf(cw0, maxH / ratio); val ch = cw * ratio
                val cv = ensure(ch + 16f)
                row.forEachIndexed { i, (b, label) ->
                    val x = M + i * (cw + 8f)
                    cv.drawBitmap(b, null, RectF(x, y, x + cw, y + cw * b.height / b.width), Paint(Paint.FILTER_BITMAP_FLAG))
                    cv.drawText(label, x, y + ch + 11f, small)
                }
                y += ch + 20f
            }
        }
        if (c.legend.isNotEmpty() && !c.forPatient) {
            val cv = ensure(14f)
            var x = M
            c.legend.forEach { (name, color) ->
                val w = small.measureText(name) + 18f
                if (x + w > PW - M) { x = M; y += 12f }
                cv.drawRect(x, y + 2f, x + 8f, y + 10f, Paint().apply { this.color = color })
                cv.drawText(name, x + 11f, y + 9f, small); x += w
            }
            y += 18f
        }
        if (c.treatments.isNotEmpty()) {
            para(tr("Tratamientos registrados"), bold)
            c.treatments.forEach { para("• $it", text, 2f) }
            y += 6f
        }
        if (c.forPatient) {
            val groups = c.rows.groupBy { it.name }.mapNotNull { (n, r) -> plain(r)?.let { n to it } }
            if (groups.isNotEmpty()) {
                para(tr("Cambios entre %1\$s y %2\$s", c.dates.first(), c.dates.last()), bold)
                groups.forEach { (n, s) -> para("• " + trData(n) + ": " + s, text, 2f) }
            }
        } else if (c.rows.isNotEmpty()) {
            para(tr("Medidas"), bold)
            val labelW = 210f
            val n = c.dates.size + 1
            val colW = (PW - 2 * M - labelW) / n
            fun fit(t: String, p: TextPaint, w: Float): String =
                if (p.measureText(t) <= w) t else android.text.TextUtils.ellipsize(t, p, w, android.text.TextUtils.TruncateAt.END).toString()
            fun line(cells: List<String>, p: TextPaint, indent: Float = 0f) {
                val cv = ensure(13f)
                cv.drawText(fit(cells[0], p, labelW - 6f - indent), M + indent, y + 9f, p)
                cells.drop(1).forEachIndexed { i, s -> cv.drawText(fit(s, p, colW - 4f), M + labelW + i * colW, y + 9f, p) }
                y += 13f
            }
            line(listOf(tr("Medida")) + c.dates + tr("Diferencia"), bold)
            c.rows.groupBy { it.name }.forEach { (name, rs) ->
                ensure(13f * (1 + minOf(rs.size, 3)))
                line(listOf(trData(name)), bold)
                rs.forEach { r ->
                    line(listOf(tr(r.label)) + r.values.map { v -> v?.let { String.format(Locale.getDefault(), "%.2f", it) } ?: "—" } +
                        (r.delta?.let { String.format(Locale.getDefault(), "%+.2f", it) } ?: "—"), text, 10f)
                }
            }
            y += 8f
        }
        if (!c.forPatient && c.trace.isNotEmpty()) { para(tr("Trazabilidad"), bold, 2f); c.trace.forEach { para(it, small, 1f) } }
        finish(); page = null
        return pageNo
    }
}
