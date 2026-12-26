package com.example

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.data.DeckImageStorage
import com.example.data.ZipDeckImporter
import com.example.data.ZipImportResult
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZipDeckImporterTest {

    private lateinit var importer: ZipDeckImporter

    @Before
    fun setup() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(app).isEmpty()) {
            FirebaseApp.initializeApp(
                app,
                FirebaseOptions.Builder()
                    .setProjectId("test-project")
                    .setApplicationId("1:123456:android:abcdef")
                    .setApiKey("test-api-key")
                    .build(),
            )
        }
        val db = FirebaseFirestore.getInstance()
        val storage = DeckImageStorage(app, db, "guest_test_123")
        importer = ZipDeckImporter(app, storage)
    }

    private fun createValidPngBytes(width: Int = 64, height: Int = 64): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    @Test
    fun `ignores system files and resolves names from json csv and filenames`() = runTest {
        val png = createValidPngBytes()
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zip ->
            zip.putNextEntry(ZipEntry("__MACOSX/._alice.png"))
            zip.write(png)
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(".DS_Store"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(".hidden_folder/secret.png"))
            zip.write(png)
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("names.json"))
            zip.write("""{"01_hero.png": "Captain Maya"}""".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("names.csv"))
            zip.write("file,name\n02_sidekick.jpg,Professor Leo\n".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("chars/01_hero.png"))
            zip.write(png)
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("chars/02_sidekick.jpg"))
            zip.write(png)
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("chars/red-panda_jr.webp"))
            zip.write(png)
            zip.closeEntry()
        }

        val result = importer.importFromStream(
            inputStream = ByteArrayInputStream(zipOut.toByteArray()),
            suggestedDeckName = "My Zip Deck",
        )

        assertTrue(result is ZipImportResult.Success)
        val success = result as ZipImportResult.Success
        assertEquals(3, success.cards.size)
        assertEquals(3, success.totalImagesFound)
        assertFalse(success.truncatedOver24)
        assertEquals("Captain Maya", success.cards[0].name)
        assertEquals("Professor Leo", success.cards[1].name)
        assertEquals("Red Panda Jr", success.cards[2].name)
        assertTrue(success.cards.all { it.photoPath.endsWith(".jpg") })
    }

    @Test
    fun `caps imported cards at 24 and flags truncation`() = runTest {
        val png = createValidPngBytes()
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zip ->
            for (i in 1..27) {
                val num = i.toString().padStart(2, '0')
                zip.putNextEntry(ZipEntry("char_$num.png"))
                zip.write(png)
                zip.closeEntry()
            }
        }

        val result = importer.importFromStream(ByteArrayInputStream(zipOut.toByteArray()))
        assertTrue(result is ZipImportResult.Success)
        val success = result as ZipImportResult.Success
        assertEquals(24, success.cards.size)
        assertEquals(27, success.totalImagesFound)
        assertTrue(success.truncatedOver24)
    }

    @Test
    fun `returns error when zip contains zero valid images`() = runTest {
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zip ->
            zip.putNextEntry(ZipEntry("__MACOSX/._ghost.png"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("readme.txt"))
            zip.write("hello".toByteArray())
            zip.closeEntry()
        }

        val result = importer.importFromStream(ByteArrayInputStream(zipOut.toByteArray()))
        assertTrue(result is ZipImportResult.Error)
    }
}
