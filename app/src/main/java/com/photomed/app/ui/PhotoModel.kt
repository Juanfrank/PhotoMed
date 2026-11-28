package com.photomed.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil.request.ImageRequest
import coil.size.Size
import coil.transform.Transformation
import com.photomed.app.align.ImageEdit
import com.photomed.app.align.PhotoEdits

/** Transformación de Coil que aplica la edición guardada de una foto (giro, espejo, recorte). */
class EditTransformation(private val edit: ImageEdit) : Transformation {
    override val cacheKey: String = "edit:${edit.rot}:${edit.mirror}:${edit.crop?.joinToString(",")}"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap = edit.apply(input)
}

/** Modelo para mostrar una foto con su edición (la URI tal cual si no tiene). */
fun photoModel(context: Context, uri: Uri): Any {
    val e = PhotoEdits.of(context, uri.toString())
    return if (e.isIdentity) uri else ImageRequest.Builder(context).data(uri).transformations(EditTransformation(e)).build()
}

/** Pixela la imagen (miniatura discreta de una zona íntima): se reduce a [cells] de ancho y se amplía sin suavizar. */
class PixelateTransformation(private val cells: Int = 10) : Transformation {
    override val cacheKey: String = "pixelate:$cells"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = cells.coerceAtLeast(2); val h = (w * input.height / input.width.coerceAtLeast(1)).coerceAtLeast(2)
        val small = Bitmap.createScaledBitmap(input, w, h, true)
        return Bitmap.createScaledBitmap(small, input.width, input.height, false).also { if (it !== small) small.recycle() }
    }
}

/**
 * Modelo de la miniatura de una foto en las listas: con su edición y, en las zonas íntimas con «Miniaturas discretas»
 * activado (ver [com.photomed.app.ui.privacy.AppPrivacy]), pixelada.
 */
fun thumbModel(context: Context, uri: Uri, zone: com.photomed.app.data.Zone): Any {
    if (!com.photomed.app.ui.privacy.AppPrivacy.discreet(zone)) return photoModel(context, uri)
    val e = PhotoEdits.of(context, uri.toString())
    return ImageRequest.Builder(context).data(uri)
        .transformations(listOfNotNull(e.takeIf { !it.isIdentity }?.let { EditTransformation(it) }, PixelateTransformation())).build()
}
