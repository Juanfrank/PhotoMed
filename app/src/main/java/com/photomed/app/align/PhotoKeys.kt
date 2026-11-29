package com.photomed.app.align

import android.content.Context
import java.io.File

/**
 * Datos de la app guardados por URI de la foto (edición, correcciones, trazos confirmados, memoria de
 * líneas, relieve, anotaciones). Si la URI cambia (p. ej. al cambiar la fecha de una foto guardada en
 * archivo), se mueven a la nueva.
 */
object PhotoKeys {
    fun move(context: Context, from: String, to: String) {
        if (from == to) return
        // preferencias por URI
        for (prefs in listOf("photo_edits", "annot_user")) {
            val p = context.getSharedPreferences(prefs, Context.MODE_PRIVATE)
            p.getString(from, null)?.let { v -> p.edit().remove(from).putString(to, v).commit() }
        }
        PhotoEdits.clearCache()
        // archivos con la huella de la URI en el nombre
        fun sha(u: String) = java.security.MessageDigest.getInstance("SHA-1").digest(u.toByteArray()).joinToString("") { "%02x".format(it) }
        for (dir in listOf("trazos", "lineas", "relieve", "anotaciones")) {
            File(context.filesDir, dir).listFiles { f -> f.name.startsWith(sha(from)) }?.forEach { f ->
                f.renameTo(File(f.parentFile, sha(to) + f.name.removePrefix(sha(from))))
            }
        }
        ConfirmedTraces.forget(context, from)
    }

    private val PREFS = listOf("photo_edits", "annot_user")
    private val DIRS = listOf("trazos", "lineas", "relieve", "anotaciones")
    private fun sha(u: String) = java.security.MessageDigest.getInstance("SHA-1").digest(u.toByteArray()).joinToString("") { "%02x".format(it) }

    /**
     * Datos privados de la foto para la copia de seguridad (recomendación 32): «pref/<archivo>» → valor y
     * «file/<carpeta>/<sufijo>» → contenido. Independiente de la URI, que cambia al restaurar.
     */
    fun export(context: Context, uri: String): Map<String, ByteArray> = buildMap {
        for (prefs in PREFS) context.getSharedPreferences(prefs, Context.MODE_PRIVATE).getString(uri, null)?.let { put("pref/$prefs", it.toByteArray()) }
        val h = sha(uri)
        for (dir in DIRS) File(context.filesDir, dir).listFiles { f -> f.name.startsWith(h) }?.forEach { f -> put("file/$dir/" + f.name.removePrefix(h), f.readBytes()) }
    }

    /** Restaura lo exportado con [export] para la foto con la URI nueva [uri]. */
    fun import(context: Context, uri: String, data: Map<String, ByteArray>) {
        val h = sha(uri)
        data.forEach { (k, v) ->
            when {
                k.startsWith("pref/") -> k.removePrefix("pref/").takeIf { it in PREFS }?.let { p ->
                    context.getSharedPreferences(p, Context.MODE_PRIVATE).edit().putString(uri, String(v)).commit() }
                k.startsWith("file/") -> {
                    val (dir, suffix) = k.removePrefix("file/").split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                    if (dir in DIRS && !suffix.contains("..") && !suffix.contains('/')) File(context.filesDir, dir).apply { mkdirs() }.let { File(it, h + suffix).writeBytes(v) }
                }
            }
        }
        PhotoEdits.clearCache()
    }

    /**
     * Borra todos los datos privados de la foto (edición, correcciones, trazos, memoria de líneas, relieve,
     * anotaciones). Solo tras confirmarse el borrado de la foto: antes se borraban antes de que el usuario lo
     * aceptara, y al cancelar se perdían; y al borrar un expediente quedaban huérfanos.
     */
    fun forget(context: Context, uri: String) {
        for (prefs in listOf("photo_edits", "annot_user")) {
            val p = context.getSharedPreferences(prefs, Context.MODE_PRIVATE)
            if (p.contains(uri)) p.edit().remove(uri).apply()
        }
        PhotoEdits.clearCache()
        fun sha(u: String) = java.security.MessageDigest.getInstance("SHA-1").digest(u.toByteArray()).joinToString("") { "%02x".format(it) }
        val h = sha(uri)
        for (dir in listOf("trazos", "lineas", "relieve", "anotaciones")) {
            File(context.filesDir, dir).listFiles { f -> f.name.startsWith(h) }?.forEach { it.delete() }
        }
        ConfirmedTraces.forget(context, uri)
    }
}
