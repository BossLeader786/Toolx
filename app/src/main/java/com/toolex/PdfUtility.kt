package com.toolex

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.Alignment
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.File
import java.util.UUID
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlinx.coroutines.*

internal data class PdfInput(val file: File, val name: String, val pages: Int)

internal class PdfOperations(private val studio: Studio) {
    init {
        PDFBoxResourceLoader.init(studio.context.applicationContext)
    }

    private fun load(file: File) = PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())

    fun read(uri: Uri): PdfInput {
        val resolver = studio.context.contentResolver
        val file = studio.temp("pdf")
        try {
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Document.pdf"
            requireNotNull(resolver.openInputStream(uri)) { "Document is unavailable." }.use { input ->
                file.outputStream().buffered().use { output ->
                    val buffer = ByteArray(32_768)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 256L * 1024 * 1024) { "Choose a PDF up to 256 MB." }
                        output.write(buffer, 0, count)
                    }
                }
            }
            val pages = load(file).use { it.numberOfPages }
            require(pages > 0) { "This PDF contains no pages." }
            return PdfInput(file, name, pages)
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
    }

    suspend fun process(
        route: Int, inputs: List<PdfInput>, level: Int, first: Int, last: Int, password: String,
    ): Product {
        val input = inputs.first()
        val image = route == 7
        val allPages = image && first == -1
        val ext = if (allPages) "zip" else if (image) "jpg" else "pdf"
        val output = studio.temp(ext)
        try {
            when (route) {
                4 -> compress(input.file, output, level)
                7 -> render(input.file, output, first)
                8 -> {
                    require(inputs.size >= 2) { "Select at least two PDFs." }
                    PDFMergerUtility().apply {
                        destinationFileName = output.path
                        inputs.forEach { addSource(it.file) }
                        mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
                    }
                }
                11 -> {
                    require(first in 1..input.pages && last in first..input.pages) { "Enter a valid page range." }
                    load(input.file).use { source ->
                        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { result ->
                            val merger = PDFMergerUtility()
                            // Copy the source resources into the destination before dropping unselected pages.
                            merger.appendDocument(result, source)
                            for (index in result.numberOfPages - 1 downTo 0) {
                                currentCoroutineContext().ensureActive()
                                if (index !in (first - 1) until last) result.removePage(index)
                            }
                            result.save(output)
                        }
                    }
                }
                12 -> {
                    require(password.length in 8..64 && password.all { it in ' '..'~' }) {
                        "Use 8–64 printable ASCII characters for the password."
                    }
                    load(input.file).use { doc ->
                        doc.protect(StandardProtectionPolicy(UUID.randomUUID().toString(), password, AccessPermission())
                            .apply { encryptionKeyLength = 256 })
                        doc.save(output)
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            check(output.length() > 0) { "The output file is empty." }
            val mime = if (allPages) "application/zip" else if (image) "image/jpeg" else "application/pdf"
            return Product(output, ext, mime)
        } catch (e: Throwable) {
            output.delete()
            throw e
        }
    }

    private suspend fun compress(input: File, output: File, level: Int) {
        val side = listOf(2400, 1650, 1150)[level]
        val quality = listOf(.86f, .73f, .55f)[level]
        load(input).use { doc ->
            val visited = mutableSetOf<Any>()
            suspend fun replace(resources: PDResources?) {
                if (resources == null || !visited.add(resources.cosObject)) return
                for (key in resources.xObjectNames.toList()) {
                    currentCoroutineContext().ensureActive()
                    when (val obj = resources.getXObject(key)) {
                        is PDFormXObject -> replace(obj.resources)
                        is PDImageXObject -> {
                            val stream = obj.cosObject
                            if (obj.isStencil || stream.containsKey(COSName.MASK) ||
                                stream.containsKey(COSName.SMASK) || stream.containsKey(COSName.DECODE) ||
                                obj.width.toLong() * obj.height > minOf(10_000_000L, Runtime.getRuntime().maxMemory() / 40)
                            ) continue
                            val bitmap = obj.image ?: continue
                            val scale = minOf(1.0, side.toDouble() / max(bitmap.width, bitmap.height))
                            val scaled = if (scale == 1.0) bitmap else Bitmap.createScaledBitmap(
                                bitmap, max(1, (bitmap.width * scale).toInt()),
                                max(1, (bitmap.height * scale).toInt()), true)
                            try {
                                val replacement = JPEGFactory.createFromImage(doc, scaled, quality)
                                if (replacement.cosObject.getLong(COSName.LENGTH) < stream.getLong(COSName.LENGTH)) {
                                    resources.put(key, replacement)
                                }
                            } finally {
                                // PDFBox can cache and share the source bitmap across resources.
                                if (scaled !== bitmap) scaled.recycle()
                            }
                        }
                    }
                }
            }
            for (page in doc.pages) replace(page.resources)
            doc.save(output)
        }
        if (output.length() >= input.length()) input.copyTo(output, overwrite = true)
    }

    private suspend fun render(input: File, output: File, page: Int) {
        val fd = ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = try {
            PdfRenderer(fd)
        } catch (e: Throwable) {
            fd.close()
            throw e
        }
        renderer.use { doc ->
            if (page == -1) {
                ZipOutputStream(output.outputStream().buffered()).use { zip ->
                    for (index in 0 until doc.pageCount) {
                        currentCoroutineContext().ensureActive()
                        zip.putNextEntry(ZipEntry("page-${(index + 1).toString().padStart(4, '0')}.jpg"))
                        renderPage(doc, index, zip)
                        zip.closeEntry()
                    }
                }
            } else {
                require(page in 1..doc.pageCount) { "Select a valid page number." }
                output.outputStream().use { renderPage(doc, page - 1, it) }
            }
        }
    }

    private fun renderPage(doc: PdfRenderer, index: Int, output: OutputStream) {
        doc.openPage(index).use { source ->
            val scale = 1800.0 / max(source.width, source.height)
            val bitmap = Bitmap.createBitmap(max(1, (source.width * scale).toInt()),
                max(1, (source.height * scale).toInt()), Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.WHITE)
                source.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output))
            } finally {
                bitmap.recycle()
            }
        }
    }

}

@Composable
fun PdfUtility(route: Int, vm: Workspace, connect: () -> Unit) {
    val engine = remember(vm) { PdfOperations(vm.studio) }
    val scope = rememberCoroutineScope()
    var inputs by remember { mutableStateOf(emptyList<PdfInput>()) }
    var result by remember { mutableStateOf<Product?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var level by remember { mutableIntStateOf(1) }
    var allPages by remember { mutableStateOf(true) }
    var first by remember { mutableStateOf("1") }
    var last by remember { mutableStateOf("1") }
    var password by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            error = ""
            val incoming = mutableListOf<PdfInput>()
            try {
                require(uris.size <= 16) { "Choose up to 16 PDFs at a time." }
                withContext(Dispatchers.IO) {
                    for (uri in if (route == 8) uris else uris.take(1)) {
                        ensureActive()
                        incoming.add(engine.read(uri))
                    }
                }
                if (route == 8) {
                    require(inputs.size + incoming.size <= 16) { "Choose up to 16 PDFs." }
                    inputs = inputs + incoming
                } else {
                    inputs.forEach { it.file.delete() }
                    inputs = incoming.toList()
                }
                incoming.clear()
                last = inputs.first().pages.toString()
                first = "1"
                result = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Unable to open PDF. Check that it is readable and unlocked."
            } catch (e: OutOfMemoryError) {
                error = "This PDF is too large to open on this device."
            } finally {
                incoming.forEach { it.file.delete() }
                busy = false
            }
        }
    }
    val action = when (route) {
        4 -> "Compress"
        7 -> if (allPages) "Export Images" else "Export Page"
        8 -> "Merge PDFs"
        11 -> "Extract Pages"
        else -> "Protect PDF"
    }
    Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Documents", style = MaterialTheme.typography.titleMedium); Text("${inputs.size} selected") }
    if (route == 8 && inputs.isEmpty()) {
        Surface(onClick = { picker.launch(arrayOf("application/pdf")) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.PictureAsPdf, null, Modifier.size(36.dp), tint = Red)
                    Text("+")
                    Icon(Icons.Outlined.PictureAsPdf, null, Modifier.size(36.dp), tint = Red)
                }
                Text("↓", style = MaterialTheme.typography.titleLarge)
                Icon(Icons.Outlined.PictureAsPdf, null, Modifier.size(36.dp), tint = Red)
                Text("Select PDFs", style = MaterialTheme.typography.titleMedium)
                Text("Combine multiple PDFs into one file", style = MaterialTheme.typography.bodySmall)
            }
        }
    } else if (route == 8) {
        OutlinedButton({ picker.launch(arrayOf("application/pdf")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Add more PDFs") }
        Text("Files merge in the order shown", style = MaterialTheme.typography.bodySmall)
    } else FileSelectionArea("Select PDF", "Tap to choose a PDF", Icons.Outlined.PictureAsPdf, !busy) { picker.launch(arrayOf("application/pdf")) }
    inputs.forEachIndexed { index, input ->
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = 2.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                Entry(if (route == 8) "${index + 1}. ${input.name}" else input.name, "${bytes(input.file.length())} · ${input.pages} pages",
                    Icons.Outlined.PictureAsPdf) { if (!busy) picker.launch(arrayOf("application/pdf")) }
                if (route == 8) {
                    Row {
                        TextButton({
                            inputs = inputs.toMutableList().apply { add(index - 1, removeAt(index)) }
                            result = null
                        }, enabled = !busy && index > 0) { Text("Move earlier") }
                        TextButton({
                            inputs = inputs.toMutableList().apply { add(index + 1, removeAt(index)) }
                            result = null
                        }, enabled = !busy && index < inputs.lastIndex) { Text("Move later") }
                        TextButton({
                            inputs = inputs.toMutableList().apply { removeAt(index).file.delete() }
                            result = null
                        }, enabled = !busy) { Text("Remove") }
                    }
                }
            }
        }
    }
    if (route == 8 && inputs.isNotEmpty()) Text("${inputs.size} PDFs → 1 PDF · ${inputs.sumOf { it.pages }} total pages", style = MaterialTheme.typography.bodySmall)
    if (route != 8) ConfigurationCard {
    if (route == 4) {
        Text("Compression Level", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Low", "Medium", "High").forEachIndexed { index, name ->
                FilterChip(level == index, { level = index; result = null }, { FitLabel(name, 14) },
                    modifier = Modifier.weight(1f), enabled = !busy, leadingIcon = { Canvas(Modifier.size(15.dp)) {
                        for (j in 0..2) { val h = size.height * (.35f + .3f*j); drawRect(if (j <= index) ComposeColor(0xff75618f) else ComposeColor(0xffded6d1), androidx.compose.ui.geometry.Offset(j*size.width/3, size.height-h), androidx.compose.ui.geometry.Size(size.width/5,h)) }
                    } })
            }
        }
        Text(listOf("Higher quality · Larger file", "Balanced quality and file size", "Smaller file · Reduced image quality")[level])
    }
    if (route == 7) {
        Choice("Pages", if (allPages) "All pages (ZIP)" else "One page (JPG)",
            listOf("All pages (ZIP)", "One page (JPG)")) {
            if (!busy) { allPages = it == "All pages (ZIP)"; result = null }
        }
    }
    if ((route == 7 && !allPages) || route == 11) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(first, { first = it; result = null }, Modifier.weight(1f),
                label = { Text(if (route == 7) "Page number" else "First page") }, enabled = !busy,
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            if (route == 11) OutlinedTextField(last, { last = it; result = null }, Modifier.weight(1f),
                label = { Text("Last page") }, enabled = !busy, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
    }
    if (route == 12) OutlinedTextField(password, { password = it; result = null }, enabled = !busy,
        label = { Text("Open password") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
    }
    if (route == 4 && result == null && !busy && inputs.isNotEmpty()) {
        Text("Output size is measured after compression.", style = MaterialTheme.typography.bodySmall)
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    result?.let { product ->
        val length = product.file.length()
        Text("Output size · ${bytes(length)}")
        if (route == 4) {
            val reduction = 100.0 * (inputs.first().file.length() - length) / inputs.first().file.length()
            Text(if (reduction == 0.0) "No size reduction for this document."
                else "%.1f%% smaller".format(reduction))
            TextButton({ preview = true }) { Text("Preview") }
            if (preview) PdfPreview(product, inputs.first().pages) { preview = false }
        }
        Export(vm, product, "Toolx-${action.substringBefore(' ').lowercase()}", connect)
    }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
    PrimaryAction(action, !busy && inputs.size >= (if (route == 8) 2 else 1)) {
        scope.launch {
            busy = true
            error = ""
            result = null
            var pending: Product? = null
            try {
                withContext(Dispatchers.IO) {
                    pending = engine.process(route, inputs, level, if (route == 7 && allPages) -1 else (first.toIntOrNull() ?: 0),
                        last.toIntOrNull() ?: 0, password)
                }
                result = pending
                pending = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Unable to process this PDF."
            } catch (e: OutOfMemoryError) {
                error = "This PDF is too large to process on this device."
            } finally {
                pending?.file?.delete()
                busy = false
            }
        }
    }
    }
    }
}
