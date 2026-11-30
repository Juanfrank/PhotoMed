package com.photomed.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Copia de seguridad cifrada de todos los expedientes (panel de expertos, recomendación 32): fotos con sus metadatos,
 * carpeta privada de cada expediente (consentimiento, tratamientos, auditoría…) y los datos de cada foto (trazos,
 * anotaciones, relieve). Cifrada con AES-256-GCM por bloques de 1 MB y una clave derivada de la contraseña
 * (PBKDF2-HMAC-SHA256); sin la contraseña no se puede leer ni restaurar. Al restaurar, lo que ya existe no se pisa.
 */
object Backup {
    private val MAGIC = "PMBK1".toByteArray()
    const val EXTENSION = "pmbackup"
    const val MIN_PASSWORD = 8
    private const val ITERATIONS = 200_000
    private const val CHUNK = 1 shl 20

    class WrongPassword : Exception("contraseña incorrecta o copia dañada")
    data class Summary(val expedientes: Int, val photos: Int, val skipped: Int = 0)

    private fun key(password: CharArray, salt: ByteArray): SecretKeySpec =
        SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password, salt, ITERATIONS, 256)).encoded, "AES")

    /** Flujo cifrado por bloques: [longitud][bloque GCM]…, el último marcado en sus datos asociados. */
    private class SealOut(private val out: DataOutputStream, private val key: SecretKeySpec, private val nonce: ByteArray) : FilterOutputStream(out) {
        private val buf = ByteArrayOutputStream(CHUNK); private var n = 0L
        override fun write(b: Int) { buf.write(b); if (buf.size() >= CHUNK) flushChunk(false) }
        override fun write(b: ByteArray, off: Int, len: Int) {
            var o = off; var l = len
            while (l > 0) { val k = minOf(l, CHUNK - buf.size()); buf.write(b, o, k); o += k; l -= k; if (buf.size() >= CHUNK) flushChunk(false) }
        }
        private fun flushChunk(last: Boolean) {
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv(nonce, n++))); updateAAD(byteArrayOf(if (last) 1 else 0)) }
            val sealed = c.doFinal(buf.toByteArray()); buf.reset()
            out.writeInt(sealed.size); out.writeBoolean(last); out.write(sealed)
        }
        override fun close() { flushChunk(true); out.flush(); out.close() }
    }

    private class SealIn(private val inp: DataInputStream, private val key: SecretKeySpec, private val nonce: ByteArray) : InputStream() {
        private var cur = ByteArray(0); private var pos = 0; private var n = 0L; private var done = false
        private fun next(): Boolean {
            if (done) return false
            val len = inp.readInt(); val last = inp.readBoolean()
            if (len < 0 || len > CHUNK + 64) throw WrongPassword()
            val sealed = ByteArray(len).also { inp.readFully(it) }
            cur = try {
                Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv(nonce, n++))); updateAAD(byteArrayOf(if (last) 1 else 0)) }.doFinal(sealed)
            } catch (e: javax.crypto.AEADBadTagException) { throw WrongPassword() }
            pos = 0; done = last; return true
        }
        override fun read(): Int { while (pos >= cur.size) if (!next()) return -1; return cur[pos++].toInt() and 0xFF }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            while (pos >= cur.size) if (!next()) return -1
            val k = minOf(len, cur.size - pos); System.arraycopy(cur, pos, b, off, k); pos += k; return k
        }
    }

    private fun iv(nonce: ByteArray, n: Long) = nonce.copyOf(12).also { for (i in 0 until 8) it[4 + i] = (it[4 + i].toInt() xor (n shr (8 * i)).toInt()).toByte() }

    /** Escribe la copia de todos los expedientes en [out] (lo cierra). */
    fun write(context: Context, repo: PhotoRepository, out: OutputStream, password: CharArray, onProgress: (Int, Int) -> Unit = { _, _ -> }): Summary {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }; val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val data = DataOutputStream(out)
        data.write(MAGIC); data.write(salt); data.write(nonce)
        val ids = repo.expedienteIds()
        var photos = 0
        ZipOutputStream(SealOut(data, key(password, salt), nonce)).use { zip ->
            fun put(name: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
            put("manifest.json", JSONObject().put("format", "photomed.backup").put("version", 1).put("created", System.currentTimeMillis())
                .put("app", com.photomed.app.BuildConfig.VERSION_NAME).put("expedientes", JSONArray(ids)).toString(2).toByteArray())
            // catálogo de productos (común a todos los pacientes)
            put("app/" + ProductCatalog.FILE, ProductCatalog.toJson(ProductCatalog.read(context)).toByteArray())
            ids.forEachIndexed { i, id ->
                onProgress(i, ids.size)
                val dir = repo.metaDirOf(id)
                dir.walkTopDown().filter { it.isFile }.forEach { f -> put("exp/$id/meta/" + f.relativeTo(dir).invariantSeparatorsPath, f.readBytes()) }
                repo.storedPhotos(id).forEach { p ->
                    repo.openPhoto(p.uri)?.use { s -> zip.putNextEntry(ZipEntry("exp/$id/fotos/${p.displayName}").apply { time = p.dateTaken }); s.copyTo(zip); zip.closeEntry(); photos++ }
                    com.photomed.app.align.PhotoKeys.export(context, p.uri.toString()).forEach { (k, v) -> put("exp/$id/datos/${p.displayName}/$k", v) }
                }
            }
            onProgress(ids.size, ids.size)
        }
        ids.forEach { repo.auditOf(it, AuditLog.BACKUP) }
        return Summary(ids.size, photos)
    }

    /**
     * Restaura una copia: crea los expedientes que no existen y añade las fotos que faltan (por nombre); lo que ya
     * existe no se toca. [WrongPassword] si la contraseña no es la de la copia.
     */
    fun restore(context: Context, repo: PhotoRepository, input: InputStream, password: CharArray, tmp: File): Summary {
        val data = DataInputStream(input.buffered())
        val magic = ByteArray(MAGIC.size).also { data.readFully(it) }
        if (!magic.contentEquals(MAGIC)) throw IllegalArgumentException(com.photomed.app.i18n.tr("El archivo no es una copia de PhotoMed."))
        val salt = ByteArray(16).also { data.readFully(it) }; val nonce = ByteArray(12).also { data.readFully(it) }
        val existing = repo.expedienteIds().toSet()
        val created = HashSet<String>(); var photos = 0; var skipped = 0
        val names = HashMap<String, MutableSet<String>>()
        val pending = HashMap<Pair<String, String>, MutableMap<String, ByteArray>>()
        val restoredUris = HashMap<Pair<String, String>, String>()
        tmp.mkdirs()
        ZipInputStream(SealIn(data, key(password, salt), nonce)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val parts = e.name.split('/')
                if (e.name == "app/" + ProductCatalog.FILE) { ProductCatalog.merge(context, ProductCatalog.fromJson(String(zip.readBytes()))); continue }
                if (parts.size < 4 || parts[0] != "exp" || parts.any { it == ".." }) continue
                val id = parts[1]
                when (parts[2]) {
                    "meta" -> if (id !in existing) {
                        val f = File(repo.metaDirOf(id), parts.drop(3).joinToString("/"))
                        f.parentFile?.mkdirs(); f.outputStream().use { zip.copyTo(it) }; created += id
                    }
                    "fotos" -> {
                        val name = parts[3]
                        val have = names.getOrPut(id) { repo.storedPhotos(id).map { it.displayName }.toMutableSet() }
                        if (name in have) skipped++ else {
                            val t = File(tmp, "r_$name"); t.outputStream().use { zip.copyTo(it) }
                            val uri = repo.restorePhoto(id, name, t, if (e.time > 0) e.time else System.currentTimeMillis()); t.delete()
                            have += name; photos++
                            restoredUris[id to name] = uri.toString()
                            pending.remove(id to name)?.let { com.photomed.app.align.PhotoKeys.import(context, uri.toString(), it) }
                        }
                    }
                    "datos" -> if (parts.size >= 5) {
                        val key = id to parts[3]; val k = parts.drop(4).joinToString("/"); val v = zip.readBytes()
                        restoredUris[key]?.let { com.photomed.app.align.PhotoKeys.import(context, it, mapOf(k to v)) }
                            ?: pending.getOrPut(key) { HashMap() }.put(k, v)
                    }
                }
            }
        }
        (created + restoredUris.keys.map { it.first }).forEach { repo.auditOf(it, AuditLog.RESTORED, mapOf("fotos" to restoredUris.keys.count { k -> k.first == it }.toString())) }
        return Summary(created.size, photos, skipped)
    }
}
