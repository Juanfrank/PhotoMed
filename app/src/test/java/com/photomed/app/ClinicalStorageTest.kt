package com.photomed.app

import androidx.test.core.app.ApplicationProvider
import com.photomed.app.data.AuditLog
import com.photomed.app.data.ClinicalStorage
import com.photomed.app.data.FilePhotoStore
import com.photomed.app.data.PhotoRepository
import com.photomed.app.data.Zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClinicalStorageTest {
    @get:Rule val tmp = TemporaryFolder()
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun photosMoveWithTheirDataAndIdenticalBytes() {
        val gallery = FilePhotoStore(File(tmp.root, "g")); val private = FilePhotoStore(File(tmp.root, "priv"))
        val repo = PhotoRepository(File(tmp.root, "p"), gallery, openStream = { File(it.path!!).inputStream() })
        val e = repo.createExpediente("Ana", "4", "", consent = true)
        val cap = File(tmp.root, "c.jpg").also { it.writeBytes(javaClass.getResourceAsStream("/blank.jpg")!!.readBytes()) }
        val ph = repo.savePhoto(e, Zone.FACE_FRONTAL, cap)
        repo.saveExport(e, File(tmp.root, "x.jpg").also { cap.copyTo(it) }, "PhotoMed_x.jpg")
        val before = AuditLog.sha256(File(ph.uri.path!!))
        ctx.getSharedPreferences("annot_user", 0).edit().putString(ph.uri.toString(), "u").commit()
        val r = ClinicalStorage.migrate(ctx, repo, gallery, private, tmp.newFolder("t"))
        assertEquals(2, r.moved); assertEquals(0, r.failed); assertEquals(0, r.keptInSource)
        assertTrue(gallery.list(e.id).isEmpty())
        val moved = private.list(e.id).single()
        assertEquals(before, AuditLog.sha256(File(moved.uri.path!!)))
        assertEquals(1, private.list("${e.id}/Exportadas").size)
        assertEquals("u", ctx.getSharedPreferences("annot_user", 0).getString(moved.uri.toString(), null))
        assertTrue(AuditLog.entries(e.metaDir).any { it.action == AuditLog.STORAGE })
    }
}
