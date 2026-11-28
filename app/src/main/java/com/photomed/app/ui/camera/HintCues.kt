package com.photomed.app.ui.camera

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Expand
import androidx.compose.material.icons.filled.SentimentNeutral
import androidx.compose.material.icons.filled.SentimentSatisfied
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FaceRetouchingOff
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SocialDistance
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.ui.graphics.vector.ImageVector
import com.photomed.app.i18n.tr
import com.photomed.app.i18n.trn

/**
 * Indicación como icono: [icon] (qué: cabeza, barbilla, mirada, luz, cámara, distancia…), [badge]
 * (hacia dónde: flecha, giro, más/menos) y, si hace falta, un valor corto ([value], p. ej. "8°").
 * [description] es el texto completo, solo para TalkBack.
 */
data class HintCue(val icon: ImageVector, val badge: ImageVector?, val value: String?, val description: String)

object HintCues {
    private val deg = Regex("(\\d+)°")
    private fun degrees(h: String) = deg.find(h)?.groupValues?.get(1)?.let { "$it°" }

    /**
     * Prioridad (menor = antes): primero lo que cambia todo el encuadre (detección, distancia,
     * zoom, inclinación de la cámara), luego la pose de la cabeza, después mirada y luz.
     */
    fun priority(h: String): Int {
        val t = h.lowercase()
        return when {
            t.startsWith("no se detecta") || t.startsWith("detector") -> 0
            t.startsWith("≈") || t.startsWith("distancia") -> 1
            t.startsWith("zoom") -> 2
            t.startsWith("cámara") -> 3
            t.startsWith("cara:") || t.startsWith("cabeza: girar") || t.startsWith("cabeza: corregir") -> 4
            t.startsWith("barbilla") -> 5
            t.startsWith("cabeza: enderezar") -> 6
            t.startsWith("mirada") -> 7
            t.startsWith("expresión") -> 7
            // estado (no es una corrección): detrás de todas
            t.startsWith("comprobando") || t.startsWith("buscando") || t.startsWith("checking") || t.startsWith("looking for") -> 10
            t.startsWith("mantenga el teléfono quieto") || t.startsWith("hold the phone still") -> 9
            else -> 8
        }
    }

    /** Icono para una indicación de texto; null si no tiene equivalente (se muestra el texto). */
    fun of(h: String): HintCue? = cue(h)?.let { it.copy(description = HintText.imperative(h)) }

    private fun cue(h: String): HintCue? {
        val t = h.lowercase()
        return when {
            // cabeza: giro (guiñada), perfil, lado, enderezar (alabeo)
            t.startsWith("cabeza: girar a la izquierda") -> HintCue(Icons.Default.Face, Icons.AutoMirrored.Filled.ArrowBack, degrees(h), h)
            t.startsWith("cabeza: girar a la derecha") -> HintCue(Icons.Default.Face, Icons.AutoMirrored.Filled.ArrowForward, degrees(h), h)
            t.startsWith("cabeza: girar hasta el perfil") -> HintCue(Icons.Default.Face, Icons.Default.RotateRight, degrees(h)?.let { "+$it" }, h)
            t.startsWith("cabeza: girar más") -> HintCue(Icons.Default.Face, Icons.Default.Add, degrees(h), h)
            t.startsWith("cabeza: girar menos") -> HintCue(Icons.Default.Face, Icons.Default.Remove, degrees(h), h)
            t.startsWith("cabeza: corregir giro") -> HintCue(Icons.Default.Face, Icons.Default.SwapHoriz, degrees(h), h)
            t.startsWith("cara: mirar a la") -> HintCue(Icons.Default.Face,
                if ("derecha" in t) Icons.AutoMirrored.Filled.ArrowForward else Icons.AutoMirrored.Filled.ArrowBack, null, h)
            // inclinada a la derecha → girar a la izquierda (antihorario), y viceversa
            t.startsWith("cabeza: enderezar") -> HintCue(Icons.Default.Face,
                if ("derecha" in t) Icons.Default.RotateLeft else Icons.Default.RotateRight, degrees(h), h)
            // barbilla (cabeceo, plano de Frankfort)
            t.startsWith("barbilla: bajar") -> HintCue(Icons.Default.Face, Icons.Default.ArrowDownward, degrees(h), h)
            t.startsWith("barbilla: subir") -> HintCue(Icons.Default.Face, Icons.Default.ArrowUpward, degrees(h), h)
            // expresión
            t.startsWith("expresión: abrir los ojos") -> HintCue(Icons.Default.Visibility, Icons.Default.Add, null, h)
            t.startsWith("expresión: entrecerrar") -> HintCue(Icons.Default.Visibility, Icons.Default.Remove, null, h)
            t.startsWith("expresión: relajar la sonrisa") -> HintCue(Icons.Default.SentimentNeutral, null, null, h)
            t.startsWith("expresión: sonreír") -> HintCue(Icons.Default.SentimentSatisfied, null, null, h)
            t.startsWith("expresión: juntar los labios") -> HintCue(Icons.Default.Face, Icons.Default.Compress, null, h)
            t.startsWith("expresión: separar los labios") -> HintCue(Icons.Default.Face, Icons.Default.Expand, null, h)
            t.startsWith("expresión: relajar las cejas") -> HintCue(Icons.Default.Face, Icons.Default.ArrowDownward, null, h)
            t.startsWith("expresión: subir las cejas") -> HintCue(Icons.Default.Face, Icons.Default.ArrowUpward, null, h)
            // mirada
            t.startsWith("mirada") -> HintCue(Icons.Default.Visibility, when {
                "izquierda" in t -> Icons.AutoMirrored.Filled.ArrowBack
                "derecha" in t -> Icons.AutoMirrored.Filled.ArrowForward
                "arriba" in t -> Icons.Default.ArrowUpward
                "abajo" in t -> Icons.Default.ArrowDownward
                else -> Icons.Default.CenterFocusStrong
            }, null, h)
            // luz
            t.startsWith("luz desigual") -> HintCue(Icons.Default.Contrast,
                if ("izquierdo" in t) Icons.AutoMirrored.Filled.ArrowBack else Icons.AutoMirrored.Filled.ArrowForward, null, h)
            t.startsWith("poca luz") -> HintCue(Icons.Default.BrightnessLow, Icons.Default.Add, null, h)
            t.startsWith("demasiada luz") -> HintCue(Icons.Default.FlashOff, null, null, h)
            // ángulo de la cámara (vistas del cuero cabelludo)
            t.startsWith("cámara: apuntar más abajo") -> HintCue(Icons.Default.PhotoCamera, Icons.Default.ArrowDownward, degrees(h), h)
            t.startsWith("cámara: apuntar más arriba") -> HintCue(Icons.Default.PhotoCamera, Icons.Default.ArrowUpward, degrees(h), h)
            // cámara: perspectiva vertical
            t.startsWith("cámara: inclinar hacia abajo") -> HintCue(Icons.Default.PhotoCamera, Icons.Default.ArrowDownward, null, h)
            t.startsWith("cámara: inclinar hacia arriba") -> HintCue(Icons.Default.PhotoCamera, Icons.Default.ArrowUpward, null, h)
            // distancia y zoom
            t.startsWith("distancia:") -> HintCue(Icons.Default.SocialDistance,
                if (Regex("(\\d+) cm → (\\d+)").find(h)?.groupValues?.let { it[1].toInt() > it[2].toInt() } == true) Icons.Default.ZoomIn else Icons.Default.ZoomOut,
                Regex("(\\d+) cm → (\\d+) cm").find(h)?.let { "${it.groupValues[1]}→${it.groupValues[2]} cm" }, h)
            t.startsWith("≈") && "aléjese" in t -> HintCue(Icons.Default.SocialDistance, Icons.Default.ZoomIn,
                Regex("≈ ?(\\d+) ?cm").find(h)?.groupValues?.get(1)?.let { "$it cm → 1 m" }, h)
            t.startsWith("≈") -> HintCue(Icons.Default.Straighten, null, Regex("(\\d+) ?cm").find(h)?.groupValues?.get(1)?.let { "$it cm" }, h)
            t.startsWith("zoom") -> HintCue(Icons.Default.ZoomIn, null, Regex("([\\d.,]+) ?×").find(h)?.groupValues?.get(1)?.let { "$it×" }, h)
            // detección
            t.startsWith("no se detecta el rostro") -> HintCue(Icons.Default.FaceRetouchingOff, null, null, h)
            t.startsWith("no se detecta el cuerpo") -> HintCue(Icons.Default.PersonSearch, null, null, h)
            t.startsWith("detector") -> HintCue(Icons.Default.ErrorOutline, null, null, h)
            // zona descentrada (las flechas del borde indican hacia dónde)
            t.startsWith("centre la zona") || t.startsWith("center the area") -> HintCue(Icons.Default.CenterFocusStrong, null, null, h)
            else -> null
        }
    }
}

/**
 * Traducción de las indicaciones al mostrarlas. Las indicaciones se generan en español (en `align/`)
 * y [HintCues] las analiza por su texto; aquí solo se traducen para pintarlas o anunciarlas, sin
 * cambiar el texto interno. En español devuelve el mismo texto.
 */
object HintText {
    /** Indicaciones fijas (sin datos). */
    private val FIXED = setOf(
        trn("Perfil: alinee la oreja y el plano de Frankfort con la guía"),
        trn("No se detecta el rostro del paciente"),
        trn("Hay otra persona en el encuadre"),
        trn("No se detecta el cuerpo del paciente"),
        trn("Mantenga el teléfono quieto"),
        trn("Encuadre la zona dentro de la guía"),
        trn("Mirada: al frente"),
        trn("Luz desigual: lado izquierdo más oscuro"),
        trn("Luz desigual: lado derecho más oscuro"),
        trn("Poca luz en el rostro"),
        trn("Poca luz en la zona"),
        trn("Demasiada luz en la zona: sin flash"),
        trn("Demasiada luz: sin flash"),
        trn("Buscando referencias anatómicas…"),
        trn("← Mueva la cámara a la izquierda"),
        trn("Mueva la cámara a la derecha →"),
        trn("↑ Suba la cámara"),
        trn("↓ Baje la cámara"),
        trn("Acérquese"),
        trn("Aléjese"),
        trn("Gire la cámara ↺"),
        trn("Gire la cámara ↻"),
        trn("Cámara: inclinar hacia abajo"),
        trn("Cámara: inclinar hacia arriba"),
        trn("Cara: mirar a la derecha de la imagen"),
        trn("Cara: mirar a la izquierda de la imagen"),
        trn("Expresión: abrir los ojos"),
        trn("Expresión: entrecerrar los ojos como en la referencia"),
        trn("Expresión: relajar la sonrisa"),
        trn("Expresión: sonreír como en la referencia"),
        trn("Expresión: juntar los labios"),
        trn("Expresión: separar los labios como en la referencia"),
        trn("Expresión: relajar las cejas"),
        trn("Expresión: subir las cejas como en la referencia"),
        trn("Expresión: subir más las cejas"),
        trn("Expresión: sonreír al máximo"),
        trn("Expresión: apretar los ojos"),
        trn("Expresión: fruncir más los labios"),
        trn("Expresión: fruncir más el ceño (bajar las cejas)"),
        trn("Expresión: bajar las comisuras de la boca"),
    )

    /** Partes de "Mirada: … y …". */
    private val GAZE_PARTS = setOf(trn("más a la izquierda"), trn("más a la derecha"), trn("más arriba"), trn("más abajo"))

    private const val N = "(-?[\\d.,]+)"
    private val R_AIM_DOWN = Regex("^Cámara: apuntar más abajo $N°$")
    private val R_AIM_UP = Regex("^Cámara: apuntar más arriba $N°$")
    private val R_PROFILE = Regex("^Cabeza: girar hasta el perfil \\(faltan $N°\\)$")
    private val R_TURN_LEFT = Regex("^Cabeza: girar a la izquierda $N°$")
    private val R_TURN_RIGHT = Regex("^Cabeza: girar a la derecha $N°$")
    private val R_TURN_MORE = Regex("^Cabeza: girar más \\($N° de 45°\\)$")
    private val R_TURN_LESS = Regex("^Cabeza: girar menos \\($N° de 45°\\)$")
    private val R_YAW = Regex("^Cabeza: corregir giro $N°$")
    private val R_CHIN_DOWN_F = Regex("^Barbilla: bajar $N° \\(Frankfort\\)$")
    private val R_CHIN_UP_F = Regex("^Barbilla: subir $N° \\(Frankfort\\)$")
    private val R_CHIN_DOWN = Regex("^Barbilla: bajar $N°$")
    private val R_CHIN_UP = Regex("^Barbilla: subir $N°$")
    private val R_ROLL_RIGHT = Regex("^Cabeza: enderezar $N° \\(inclinada a la derecha\\)$")
    private val R_ROLL_LEFT = Regex("^Cabeza: enderezar $N° \\(inclinada a la izquierda\\)$")
    private val R_DISTANCE = Regex("^Distancia: $N cm → $N cm$")
    private val R_TOO_CLOSE = Regex("^≈ $N cm: aléjese ≥ 1 m y use zoom$")
    private val R_ABOUT = Regex("^≈ $N cm$")
    private val R_ZOOM = Regex("^zoom asistido $N×$")

    /**
     * La indicación dicha en voz alta al paciente (recomendación 30): solo lo que hace el paciente, sin grados y con los
     * lados desde el propio paciente. Con la cámara trasera la izquierda de la imagen es la derecha del paciente; con la
     * frontal el paciente ve la pantalla, y los giros se dicen sin lado. null si la indicación es para el operador.
     */
    fun spoken(h: String, rearCamera: Boolean): String? {
        fun m(r: Regex) = r.containsMatchIn(h)
        // lado de la imagen → lado del paciente (cámara trasera)
        fun side(imageLeft: Boolean) = if (!rearCamera) null else if (imageLeft) tr("su derecha") else tr("su izquierda")
        return when {
            m(R_TURN_LEFT) -> side(true)?.let { tr("Gire la cabeza un poco hacia %1\$s", it) } ?: tr("Gire la cabeza un poco, despacio")
            m(R_TURN_RIGHT) -> side(false)?.let { tr("Gire la cabeza un poco hacia %1\$s", it) } ?: tr("Gire la cabeza un poco, despacio")
            m(R_PROFILE) -> tr("Siga girando la cabeza, despacio")
            m(R_TURN_MORE) -> tr("Gire un poco más")
            m(R_TURN_LESS) -> tr("Gire un poco menos")
            m(R_YAW) -> tr("Ponga la cara de frente a la cámara")
            m(R_CHIN_DOWN_F) || m(R_CHIN_DOWN) -> tr("Baje un poco la barbilla")
            m(R_CHIN_UP_F) || m(R_CHIN_UP) -> tr("Suba un poco la barbilla")
            m(R_ROLL_RIGHT) || m(R_ROLL_LEFT) -> tr("Enderece la cabeza")
            h == "Mirada: al frente" -> tr("Mire al frente, a la cámara")
            h == "Cara: mirar a la derecha de la imagen" -> side(false)?.let { tr("Mire hacia %1\$s", it) }
            h == "Cara: mirar a la izquierda de la imagen" -> side(true)?.let { tr("Mire hacia %1\$s", it) }
            h.startsWith("Expresión: ") -> imperative(h).removePrefix(tr("Paciente: %1\$s").substringBefore("%")).replaceFirstChar { it.uppercase() }
            else -> null
        }
    }

    /**
     * La indicación como frase imperativa con sujeto explícito: «Paciente: …» lo que hace el paciente (cabeza, barbilla,
     * mirada, expresión; los lados, de la imagen) y «Operador: …» lo que hace quien sostiene el teléfono (cámara,
     * distancia). Para el texto principal y para TalkBack; si no se reconoce, [display].
     */
    fun imperative(h: String): String {
        fun m(r: Regex) = r.find(h)?.groupValues
        val p = tr("Paciente: %1\$s"); val o = tr("Operador: %1\$s")
        fun pa(s: String) = p.format(s)
        fun op(s: String) = o.format(s)
        m(R_TURN_LEFT)?.let { return pa(tr("gire la cabeza hacia la izquierda de la imagen %1\$s°", it[1])) }
        m(R_TURN_RIGHT)?.let { return pa(tr("gire la cabeza hacia la derecha de la imagen %1\$s°", it[1])) }
        m(R_PROFILE)?.let { return pa(tr("siga girando la cabeza hasta el perfil (faltan %1\$s°)", it[1])) }
        m(R_TURN_MORE)?.let { return pa(tr("gire un poco más la cabeza (%1\$s° de 45°)", it[1])) }
        m(R_TURN_LESS)?.let { return pa(tr("gire un poco menos la cabeza (%1\$s° de 45°)", it[1])) }
        m(R_YAW)?.let { return pa(tr("corrija el giro de la cabeza %1\$s°", it[1])) }
        (m(R_CHIN_DOWN_F) ?: m(R_CHIN_DOWN))?.let { return pa(tr("baje la barbilla %1\$s°", it[1])) }
        (m(R_CHIN_UP_F) ?: m(R_CHIN_UP))?.let { return pa(tr("suba la barbilla %1\$s°", it[1])) }
        m(R_ROLL_RIGHT)?.let { return pa(tr("enderece la cabeza %1\$s° (está inclinada a la derecha de la imagen)", it[1])) }
        m(R_ROLL_LEFT)?.let { return pa(tr("enderece la cabeza %1\$s° (está inclinada a la izquierda de la imagen)", it[1])) }
        m(R_AIM_DOWN)?.let { return op(tr("apunte la cámara más abajo %1\$s°", it[1])) }
        m(R_AIM_UP)?.let { return op(tr("apunte la cámara más arriba %1\$s°", it[1])) }
        m(R_DISTANCE)?.let { return op(tr("ajuste la distancia de %1\$s cm a %2\$s cm", it[1], it[2])) }
        m(R_TOO_CLOSE)?.let { return op(tr("está a ≈ %1\$s cm: aléjese al menos 1 m y use el zoom", it[1])) }
        when (h) {
            "Mirada: al frente" -> return pa(tr("mire al frente"))
            "Cara: mirar a la derecha de la imagen" -> return pa(tr("mire hacia la derecha de la imagen"))
            "Cara: mirar a la izquierda de la imagen" -> return pa(tr("mire hacia la izquierda de la imagen"))
            "Cámara: inclinar hacia abajo" -> return op(tr("incline la cámara hacia abajo"))
            "Cámara: inclinar hacia arriba" -> return op(tr("incline la cámara hacia arriba"))
            "← Mueva la cámara a la izquierda" -> return op(tr("mueva la cámara a la izquierda"))
            "Mueva la cámara a la derecha →" -> return op(tr("mueva la cámara a la derecha"))
            "↑ Suba la cámara" -> return op(tr("suba la cámara"))
            "↓ Baje la cámara" -> return op(tr("baje la cámara"))
            "Acérquese" -> return op(tr("acérquese"))
            "Aléjese" -> return op(tr("aléjese"))
            "Gire la cámara ↺" -> return op(tr("gire la cámara en sentido antihorario"))
            "Gire la cámara ↻" -> return op(tr("gire la cámara en sentido horario"))
            "Mantenga el teléfono quieto" -> return op(tr("mantenga el teléfono quieto"))
            "Hay otra persona en el encuadre" -> return op(tr("deje solo al paciente en el encuadre (se usa la cara más grande)"))
        }
        if (h.startsWith("Mirada: ")) {
            val parts = h.removePrefix("Mirada: ").split(" y ")
            if (parts.all { it in GAZE_PARTS }) return pa(tr("mire %1\$s", parts.joinToString(tr(" y ")) { tr(it) }))
        }
        // expresión pedida: el verbo en infinitivo pasa a imperativo («abrir los ojos» → «abra los ojos»)
        if (h.startsWith("Expresión: ")) {
            val rest = tr(h.removePrefix("Expresión: "))
            val imp = IMPERATIVE.entries.firstOrNull { rest.startsWith(it.key + " ") || rest == it.key }?.let { (inf, im) -> im + rest.removePrefix(inf) }
            return pa(imp ?: rest)
        }
        return display(h)
    }

    /** Verbos de las indicaciones de expresión: infinitivo → imperativo (usted). */
    private val IMPERATIVE = linkedMapOf("entrecerrar" to "entrecierre", "abrir" to "abra", "relajar" to "relaje", "sonreír" to "sonría",
        "juntar" to "junte", "separar" to "separe", "subir" to "suba", "apretar" to "apriete", "fruncir" to "frunza", "bajar" to "baje",
        "cerrar" to "cierre", "mirar" to "mire", "girar" to "gire", "levantar" to "levante", "elevar" to "eleve", "inflar" to "infle")

    fun display(h: String): String {
        if (h in FIXED) return tr(h)
        fun m(r: Regex) = r.find(h)?.groupValues
        m(R_AIM_DOWN)?.let { return tr("Cámara: apuntar más abajo %1\$s°", it[1]) }
        m(R_AIM_UP)?.let { return tr("Cámara: apuntar más arriba %1\$s°", it[1]) }
        m(R_PROFILE)?.let { return tr("Cabeza: girar hasta el perfil (faltan %1\$s°)", it[1]) }
        m(R_TURN_LEFT)?.let { return tr("Cabeza: girar a la izquierda %1\$s°", it[1]) }
        m(R_TURN_RIGHT)?.let { return tr("Cabeza: girar a la derecha %1\$s°", it[1]) }
        m(R_TURN_MORE)?.let { return tr("Cabeza: girar más (%1\$s° de 45°)", it[1]) }
        m(R_TURN_LESS)?.let { return tr("Cabeza: girar menos (%1\$s° de 45°)", it[1]) }
        m(R_YAW)?.let { return tr("Cabeza: corregir giro %1\$s°", it[1]) }
        m(R_CHIN_DOWN_F)?.let { return tr("Barbilla: bajar %1\$s° (Frankfort)", it[1]) }
        m(R_CHIN_UP_F)?.let { return tr("Barbilla: subir %1\$s° (Frankfort)", it[1]) }
        m(R_CHIN_DOWN)?.let { return tr("Barbilla: bajar %1\$s°", it[1]) }
        m(R_CHIN_UP)?.let { return tr("Barbilla: subir %1\$s°", it[1]) }
        m(R_ROLL_RIGHT)?.let { return tr("Cabeza: enderezar %1\$s° (inclinada a la derecha)", it[1]) }
        m(R_ROLL_LEFT)?.let { return tr("Cabeza: enderezar %1\$s° (inclinada a la izquierda)", it[1]) }
        m(R_DISTANCE)?.let { return tr("Distancia: %1\$s cm → %2\$s cm", it[1], it[2]) }
        m(R_TOO_CLOSE)?.let { return tr("≈ %1\$s cm: aléjese ≥ 1 m y use zoom", it[1]) }
        m(R_ABOUT)?.let { return h }
        m(R_ZOOM)?.let { return tr("zoom asistido %1\$s×", it[1]) }
        if (h.startsWith("Mirada: ")) {
            val parts = h.removePrefix("Mirada: ").split(" y ")
            if (parts.all { it in GAZE_PARTS }) return when (parts.size) {
                1 -> tr("Mirada: %1\$s", tr(parts[0]))
                else -> tr("Mirada: %1\$s y %2\$s", tr(parts[0]), tr(parts[1]))
            }
        }
        // "Expresión: <indicación de la expresión pedida>" (ya traducida en FacialExpression o en español)
        if (h.startsWith("Expresión: ")) return tr("Expresión: %1\$s", tr(h.removePrefix("Expresión: ")))
        if (h.startsWith("Detector (pelo y piel): ")) {
            val rest = h.removePrefix("Detector (pelo y piel): ")
            return tr("Detector (pelo y piel): %1\$s", if (rest == "no disponible") tr("no disponible") else rest)
        }
        return h
    }
}
