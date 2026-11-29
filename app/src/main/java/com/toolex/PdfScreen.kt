package com.toolex

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun bytes(n: Long) = java.text.NumberFormat.getIntegerInstance().format(n) + " B"

@Composable
fun Thumb(vm: Workspace, p: Photo, side: Int, modifier: Modifier) {
    val bitmap by
        produceState<Bitmap?>(null, p, side) {
            value =
                withContext(Dispatchers.IO) {
                    try {
                        vm.studio.decode(p, side)
                    } catch (e: Exception) {
                        null
                    } catch (e: OutOfMemoryError) {
                        null
                    }
                }
        }
    bitmap?.let { Image(it.asImageBitmap(), p.name, modifier) } ?: Spacer(modifier)
}

@Composable
fun PdfScreen(vm: Workspace, connect: () -> Unit) {
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            vm.import(it, false)
        }
    var options by rememberSaveable { mutableStateOf(true) }
    val pages = vm.pages
    var arrange by rememberSaveable { mutableStateOf(true) }
    OutlinedButton({ picker.launch(arrayOf("image/*")) }, enabled = !vm.importing) {
        Icon(Icons.Outlined.AddPhotoAlternate, null)
        Spacer(Modifier.width(8.dp))
        Text(if (vm.importing) "Reading images…" else "Add Images")
    }
    Entry(
        "Arrange Pages",
        if (pages.isEmpty()) "Add images to arrange pages"
        else "${pages.size} pages · original ${bytes(pages.sumOf { it.bytes })}",
        Icons.Outlined.Collections,
    ) {
        if (pages.isEmpty()) picker.launch(arrayOf("image/*")) else arrange = !arrange
    }
    if (pages.isNotEmpty() && arrange) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(pages) { i, p ->
                Column(Modifier.width(154.dp)) {
                    Thumb(vm, p, 224, Modifier.fillMaxWidth().height(94.dp))
                    Text(
                        "${i+1} · ${p.name}",
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Text(bytes(p.bytes), style = MaterialTheme.typography.bodySmall)
                    Row {
                        IconButton(onClick = { vm.move(i, i - 1) }, enabled = i > 0) {
                            Icon(Icons.Outlined.ArrowBack, "Move earlier")
                        }
                        IconButton(onClick = { vm.move(i, i + 1) }, enabled = i < pages.lastIndex) {
                            Icon(Icons.Outlined.ArrowForward, "Move later")
                        }
                        IconButton(onClick = { vm.move(i, -1) }) {
                            Icon(Icons.Outlined.Close, "Remove page")
                        }
                    }
                }
            }
        }
    }
    Entry(
        "PDF Settings",
        "${vm.paper.size} · ${vm.paper.orientation} · ${vm.paper.fit}",
        Icons.Outlined.Tune,
    ) {
        options = !options
    }
    androidx.compose.animation.AnimatedVisibility(options) {
        val p = vm.paper
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("Page size", p.size, sizes) { vm.configure(p.copy(size = it)) }
            Choice("Orientation", p.orientation, listOf("Auto", "Portrait", "Landscape")) {
                vm.configure(p.copy(orientation = it))
            }
            Choice("Placement", p.fit, listOf("Fit", "Fill")) { vm.configure(p.copy(fit = it)) }
            Dial("Margin (pt)", p.margin.toFloat(), 0f..72f) {
                vm.configure(p.copy(margin = it.toInt()))
            }
            Dial("JPEG quality", p.quality.toFloat(), 10f..100f) {
                vm.configure(p.copy(quality = it.toInt()))
            }
            OutlinedTextField(
                p.target,
                { vm.configure(p.copy(target = it)) },
                label = { Text("Target size (optional)") },
                singleLine = true,
            )
            Choice("Target unit", p.unit, listOf("KB", "MB")) { vm.configure(p.copy(unit = it)) }
        }
    }
    DocumentAction(
        busy = vm.generating || vm.importing,
        action = { if (pages.isEmpty()) picker.launch(arrayOf("image/*")) else vm.generate() },
        hasPages = pages.isNotEmpty(),
    )
    if (vm.pdfStatus.isNotEmpty()) Text(vm.pdfStatus)
    vm.pdf?.let { product ->
        Text(
            "Generated PDF · ${bytes(product.file.length())}",
            style = MaterialTheme.typography.titleMedium,
        )
        var preview by remember(product) { mutableStateOf(false) }
        TextButton({ preview = true }) { Text("Preview") }
        Export(vm, product, "Document", connect)
        if (preview) PdfPreview(product, pages.size) { preview = false }
    }
}

@Composable
fun Export(vm: Workspace, p: Product, initial: String, connect: () -> Unit) {
    var name by rememberSaveable(initial) { mutableStateOf(initial) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mime = p.mime
    val save = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(mime)
    ) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { stream ->
                        p.file.inputStream().use { it.copyTo(stream) }
                    }
                }
                vm.notice = "File saved."
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                vm.notice = "Could not save the file."
            }
        }
    }
    OutlinedTextField(
        name,
        { name = it },
        Modifier.fillMaxWidth(),
        label = { Text("File name") },
        suffix = { Text(".${p.ext}") },
        singleLine = true,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ save.launch(name.trim().ifEmpty { initial } + "." + p.ext) }) { Text("Save") }
        OutlinedButton({
            try {
                val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", p.file)
                val intent = Intent(Intent.ACTION_SEND).setType(p.mime)
                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                vm.keepForViewer(p)
                context.startActivity(Intent.createChooser(intent, "Share file"))
            } catch (e: Exception) {
                vm.notice = "No compatible sharing app is available."
            }
        }) { Text("Share") }
    }
    TextButton({ if (vm.connected) vm.save(p, name) else connect() }, enabled = !vm.saving) {
        Text(if (vm.connected) "Save to export folder" else "Connect export folder")
    }
}

@Composable
fun PdfPreview(p: Product, count: Int, close: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val bm by
        produceState<Bitmap?>(null, page, p) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                            ParcelFileDescriptor.open(p.file, ParcelFileDescriptor.MODE_READ_ONLY)
                                .use { fd ->
                                    PdfRenderer(fd).use { renderer ->
                                        renderer.openPage(page).use { pdfPage ->
                                            val scale = 1000.0 / max(pdfPage.width, pdfPage.height)
                                            Bitmap.createBitmap(
                                                    max(1, (pdfPage.width * scale).toInt()),
                                                    max(1, (pdfPage.height * scale).toInt()),
                                                    Bitmap.Config.ARGB_8888,
                                                )
                                                .also {
                                                    it.eraseColor(android.graphics.Color.WHITE)
                                                    pdfPage.render(
                                                        it,
                                                        null,
                                                        null,
                                                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                                                    )
                                                }
                                        }
                                    }
                                }
                        }
                        .getOrNull()
                }
        }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Page ${page+1} of $count") },
        text = {
            bm?.let {
                Image(
                    it.asImageBitmap(),
                    "PDF page ${page+1}",
                    Modifier.fillMaxWidth().heightIn(max = 420.dp),
                )
            }
        },
        confirmButton = { TextButton(close) { Text("Close") } },
        dismissButton = {
            Row {
                IconButton({ page-- }, enabled = page > 0) {
                    Icon(Icons.Outlined.ArrowBack, "Previous page")
                }
                IconButton({ page++ }, enabled = page < count - 1) {
                    Icon(Icons.Outlined.ArrowForward, "Next page")
                }
            }
        },
    )
}
