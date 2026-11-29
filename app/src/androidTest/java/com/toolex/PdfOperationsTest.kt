package com.toolex

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfOperationsTest {
    @Test
    fun producesReadableDocumentsAndPageImages() = runBlocking {
        val studio = Studio(InstrumentationRegistry.getInstrumentation().targetContext)
        val operations = PdfOperations(studio)
        val source = studio.temp("pdf")
        val outputs = mutableListOf<File>()
        try {
            PDDocument().use { doc ->
                repeat(2) { doc.addPage(PDPage()) }
                doc.save(source)
            }
            val input = PdfInput(source, "Source.pdf", 2)
            suspend fun process(route: Int, first: Int = 1, last: Int = 1, password: String = "") =
                operations.process(route, if (route == 8) listOf(input, input) else listOf(input),
                    1, first, last, password).file.also { outputs.add(it) }

            val compressed = process(4)
            assertTrue(compressed.length() <= source.length())
            PDDocument.load(compressed).use { assertEquals(2, it.numberOfPages) }
            PDDocument.load(process(8)).use { assertEquals(4, it.numberOfPages) }
            PDDocument.load(process(11, first = 2, last = 2)).use { assertEquals(1, it.numberOfPages) }
            PDDocument.load(process(12, password = "Toolx-test"), "Toolx-test").use {
                assertTrue(it.isEncrypted)
                assertEquals(2, it.numberOfPages)
            }
            ZipFile(process(7, first = -1)).use {
                assertEquals(2, it.size())
                val jpg = it.getInputStream(it.getEntry("page-0001.jpg"))
                jpg.use { stream ->
                    assertEquals(0xff, stream.read())
                    assertEquals(0xd8, stream.read())
                }
            }
        } finally {
            source.delete()
            outputs.forEach { it.delete() }
        }
    }
}
