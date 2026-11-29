package com.photomed.app

import androidx.test.core.app.ApplicationProvider
import com.photomed.app.data.Backup
import com.photomed.app.data.ConsentMethod
import com.photomed.app.data.ConsentPurpose
import com.photomed.app.data.ConsentRecord
import com.photomed.app.data.FilePhotoStore
import com.photomed.app.data.PatientExport
import com.photomed.app.data.PhotoRepository
import com.photomed.app.data.Treatment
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
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupTest {
    @get:Rule val tmp = TemporaryFolder()
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun repo(n: String) = PhotoRepository(File(tmp.root, "$n/p"), FilePhotoStore(File(tmp.root, "$n/g")), openStream = { File(it.path!!).inputStream() })
    private fun jpeg(n: String) = File(tmp.root, n).also { it.writeBytes(javaClass.getResourceAsStream("/blank.jpg")!!.readBytes()) }

    @Test
    fun encryptedBackupRestoresEverythingAndRejectsWrongPassword() {
        val a = repo("a")
        val e = a.createExpediente("Ana", "7", "nota", consent = true)
        a.saveConsent(e, ConsentRecord(setOf(ConsentPurpose.CLINICAL), ConsentMethod.PAPER, 5L))
        a.saveTreatment(e, Treatment(at = 10L, product = "Toxina", zones = setOf(Zone.FOREHEAD)))
        val ph = a.savePhoto(e, Zone.FACE_FRONTAL, jpeg("c.jpg"))
        ctx.getSharedPreferences("photo_edits", 0).edit().putString(ph.uri.toString(), "{\"rot\":1}").commit()
        val f = File(tmp.root, "copia.pmbackup")
        val s = Backup.write(ctx, a, f.outputStream(), "clave-segura".toCharArray())
        assertEquals(1, s.expedientes); assertEquals(1, s.photos)
        // el contenido no aparece en claro
        assertTrue(!String(f.readBytes(), Charsets.ISO_8859_1).contains("Toxina"))

        val b = repo("b")
        try { Backup.restore(ctx, b, f.inputStream(), "otra-clave".toCharArray(), tmp.newFolder("t0")); error("debía fallar") }
        catch (x: Backup.WrongPassword) {}
        val r = Backup.restore(ctx, b, f.inputStream(), "clave-segura".toCharArray(), tmp.newFolder("t1"))
        assertEquals(1, r.expedientes); assertEquals(1, r.photos)
        val e2 = b.getExpediente(e.id)!!
        assertEquals("Ana", e2.patientName); assertEquals("Toxina", b.treatments(e2).single().product)
        assertTrue(b.consentOf(e2)!!.active)
        val newUri = b.photos(e2).single().uri.toString()
        assertEquals("{\"rot\":1}", ctx.getSharedPreferences("photo_edits", 0).getString(newUri, null))
        // restaurar otra vez no duplica
        assertEquals(1, Backup.restore(ctx, b, f.inputStream(), "clave-segura".toCharArray(), tmp.newFolder("t2")).skipped)
        assertEquals(1, b.photos(e2).size)
    }

    @Test
    fun patientPackageHasPhotosSummaryAndRecords() {
        val a = repo("c")
        val e = a.createExpediente("Luis", "9", "", consent = true)
        a.savePhoto(e, Zone.LIPS, jpeg("d.jpg"))
        a.saveTreatment(e, Treatment(at = 10L, product = "Relleno", zones = setOf(Zone.LIPS)))
        val out = File(tmp.root, "luis.zip")
        assertEquals(1, PatientExport.write(a, a.getExpediente(e.id)!!, out))
        val names = ZipFile(out).use { z -> z.entries().toList().map { it.name } }
        assertTrue(names.toString(), names.any { it.startsWith("fotos/") } && "LEAME.txt" in names && "registros/tratamientos.json" in names && "registros/auditoria.jsonl" in names)
    }
}
