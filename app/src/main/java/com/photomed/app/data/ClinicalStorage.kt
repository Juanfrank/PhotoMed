package com.photomed.app.data

import android.content.Context
import java.io.File

/**
 * Modo clínico (panel de expertos, recomendación 39): las fotos se guardan dentro de PhotoMed y no en la galería
 * del teléfono. Así no las ven otras apps con acceso a fotos, ni las sube la copia en la nube de la galería, ni se
 * copian al conectar el teléfono al ordenador; quedan cifradas por Android con el bloqueo del dispositivo (cifrado
 * por archivo). Para sacarlas: compartir, exportar o la copia de seguridad cifrada.
 */
object ClinicalStorage {
    const val PREF = "clinical_private_storage"

    fun enabled(context: Context) = context.getSharedPreferences("photomed", Context.MODE_PRIVATE).getBoolean(PREF, false)
    fun privateRoot(context: Context) = File(context.filesDir, "fotos")
    private fun setEnabled(context: Context, on: Boolean) =
        context.getSharedPreferences("photomed", Context.MODE_PRIVATE).edit().putBoolean(PREF, on).commit()

    data class Result(val moved: Int, val failed: Int, val keptInSource: Int)

    /**
     * Mueve todas las fotos (y exportaciones) de [from] a [to]: copia, comprueba que el archivo nuevo es idéntico
     * (SHA-256), lleva los datos privados de la foto a la nueva URI y solo entonces borra el original. Si una foto no
     * se puede copiar, se queda donde estaba. [keptInSource]: originales que el sistema no dejó borrar (se avisa).
     */
    fun migrate(context: Context, repo: PhotoRepository, from: PhotoStore, to: PhotoStore, tmp: File, onProgress: (Int, Int) -> Unit = { _, _ -> }): Result {
        // fotos de cada álbum y sus imágenes exportadas (subcarpeta Exportadas)
        val all = from.listAll().flatMap { (folder, list) ->
            list.map { folder to it } + runCatching { from.list("$folder/${PhotoRepository.EXPORT_DIR}") }.getOrDefault(emptyList())
                .map { "$folder/${PhotoRepository.EXPORT_DIR}" to it }
        }
        var moved = 0; var failed = 0; val done = ArrayList<android.net.Uri>()
        tmp.mkdirs()
        all.forEachIndexed { i, (folder, p) ->
            onProgress(i, all.size)
            val ok = runCatching {
                val t = File(tmp, "m_${p.displayName}")
                repo.openPhoto(p.uri)!!.use { s -> t.outputStream().use { s.copyTo(it) } }
                val h = AuditLog.sha256(t)
                val nu = to.save(folder, p.displayName, t, p.dateTaken)
                t.delete()
                val h2 = repo.openPhoto(nu)!!.use { AuditLog.sha256(it) }
                if (h != h2) { to.delete(listOf(nu)); error("copia distinta") }
                com.photomed.app.align.PhotoKeys.move(context, p.uri.toString(), nu.toString())
                done += p.uri
            }.isSuccess
            if (ok) moved++ else failed++
        }
        onProgress(all.size, all.size)
        val kept = when (val r = runCatching { from.delete(done) }.getOrNull()) { is DeleteResult.Done -> 0; else -> done.size }
        all.map { it.first.substringBefore('/') }.distinct().forEach {
            repo.auditOf(it, AuditLog.STORAGE, mapOf("destino" to if (to is FilePhotoStore) "privado" else "galeria", "fotos" to moved.toString()))
        }
        return Result(moved, failed, kept)
    }

    private fun stores(context: Context, on: Boolean): Pair<PhotoStore, PhotoStore> {
        val gallery = PhotoStore.gallery(context); val private = FilePhotoStore(privateRoot(context))
        return if (on) gallery to private else private to gallery
    }

    /**
     * Activa o desactiva el modo moviendo las fotos. El modo cambia si se movió alguna (o no había ninguna): así la app
     * lee siempre de donde está la mayoría; las que fallaron quedan en el sitio anterior y se reintentan con
     * [moveRemaining] (ver [leftBehind]).
     */
    fun switch(context: Context, repo: PhotoRepository, on: Boolean, onProgress: (Int, Int) -> Unit = { _, _ -> }): Result {
        val (from, to) = stores(context, on)
        val r = migrate(context, repo, from, to, File(context.cacheDir, "migracion"), onProgress)
        if (r.moved > 0 || r.failed == 0) setEnabled(context, on)
        return r
    }

    /** Fotos que siguen en el almacén que no se usa (traslado incompleto). */
    fun leftBehind(context: Context): Int = runCatching {
        stores(context, enabled(context)).first.listAll().values.sumOf { it.size }
    }.getOrDefault(0)

    /** Reintenta mover al almacén en uso las fotos que quedaron en el otro. */
    fun moveRemaining(context: Context, repo: PhotoRepository, onProgress: (Int, Int) -> Unit = { _, _ -> }): Result {
        val (from, to) = stores(context, enabled(context))
        return migrate(context, repo, from, to, File(context.cacheDir, "migracion"), onProgress)
    }
}
