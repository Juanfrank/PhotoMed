package com.photomed.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Catálogo de productos reutilizables (toxinas, rellenos, inductores…), común a todos los pacientes: nombre, unidad,
 * dosis por punto habitual y lote en uso. Lo rellena el profesional; la app no trae productos ni sugiere dosis.
 */
data class Product(val id: String = UUID.randomUUID().toString().take(8), val name: String, val unit: String = "U",
                   val dosePerPoint: String = "", val lot: String = "", val notes: String = "")

object ProductCatalog {
    const val FILE = "productos.json"
    private fun file(context: Context) = File(context.filesDir, FILE)

    fun read(context: Context): List<Product> = fromJson(runCatching { file(context).readText() }.getOrNull())
    fun save(context: Context, list: List<Product>) = com.photomed.app.align.AtomicFile.write(file(context), toJson(list))

    fun upsert(context: Context, p: Product) = save(context, read(context).filterNot { it.id == p.id } + p)
    fun delete(context: Context, id: String) = save(context, read(context).filterNot { it.id == id })

    fun toJson(list: List<Product>): String = JSONArray().apply { list.sortedBy { it.name.lowercase() }.forEach { p ->
        put(JSONObject().put("id", p.id).put("name", p.name).put("unit", p.unit).put("dose", p.dosePerPoint).put("lot", p.lot).put("notes", p.notes)) } }.toString(2)

    fun fromJson(json: String?): List<Product> = runCatching {
        val a = JSONArray(json ?: return emptyList())
        (0 until a.length()).map { i -> a.getJSONObject(i).let { o -> Product(o.getString("id"), o.getString("name"), o.optString("unit", "U"),
            o.optString("dose"), o.optString("lot"), o.optString("notes")) } }
    }.getOrDefault(emptyList())

    /** Une un catálogo restaurado con el actual: los productos con el mismo nombre no se duplican. */
    fun merge(context: Context, incoming: List<Product>) {
        val cur = read(context); val names = cur.map { it.name.lowercase() }.toSet()
        save(context, cur + incoming.filter { it.name.lowercase() !in names })
    }

    /** Dosis numérica de un texto («4», «4 U», «0,1 ml») o null. */
    fun number(dose: String): Double? = Regex("""^\s*(\d+(?:[.,]\d+)?)""").find(dose)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
}
