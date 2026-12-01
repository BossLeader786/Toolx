package com.toolex

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class PdfViewerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Color(0xfffff5f0)) {
                    if (uri == null) Text("No PDF selected") else Viewer(uri)
                }
            }
        }
    }

    @Composable
    private fun Viewer(uri: Uri) {
        var file by remember { mutableStateOf<File?>(null) }
        var count by remember { mutableIntStateOf(0) }
        var error by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("PDF document") }
        val list = rememberLazyListState()
        var password by remember { mutableStateOf("") }
        var submitted by remember { mutableStateOf("") }
        var attempt by remember { mutableIntStateOf(0) }
        var locked by remember { mutableStateOf(false) }
        LaunchedEffect(uri, attempt) {
            error = ""
            locked = false
            try {
                withContext(Dispatchers.IO) {
                    val f = File.createTempFile("viewer-", ".pdf", cacheDir)
                    try {
                        requireNotNull(contentResolver.openInputStream(uri)).use { input -> f.outputStream().use { input.copyTo(it) } }
                        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(applicationContext)
                        com.tom_roush.pdfbox.pdmodel.PDDocument.load(f, submitted).use { document ->
                            if (document.isEncrypted) {
                                val unlocked = File.createTempFile("unlocked-", ".pdf", cacheDir)
                                try {
                                    document.setAllSecurityToBeRemoved(true)
                                    document.save(unlocked)
                                    check(unlocked.copyTo(f, overwrite = true).exists())
                                } finally { unlocked.delete() }
                            }
                        }
                        val pages = PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)).use { it.pageCount }
                        val title = runCatching { contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()
                        withContext(Dispatchers.Main) { file = f; count = pages; name = title ?: "PDF document" }
                    } catch (e: Exception) { f.delete(); throw e }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) { locked = true; password = "" }
            catch (e: Exception) { error = "Unable to open PDF. It may be damaged or unsupported." }
        }
        DisposableEffect(file) { val current = file; onDispose { current?.delete() } }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ finish() }) { Text("Back") }
                Text(name, Modifier.weight(1f), maxLines = 1)
                TextButton({
                    runCatching { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share PDF")) }
                }) { Text("Share") }
            }
            if (locked) {
                AlertDialog(onDismissRequest = { finish() }, title = { Text("Password protected PDF") },
                    text = { Column { Text(if (attempt == 0) "Enter the document password." else "Incorrect password. Try again.")
                        OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                    } },
                    confirmButton = { TextButton({ submitted = password; password = ""; attempt++ }) { Text("Open") } },
                    dismissButton = { TextButton({ finish() }) { Text("Cancel") } })
            } else if (error.isNotEmpty()) Text(error, Modifier.padding(20.dp))
            else if (file == null) GentleWaveLoader()
            else {
                var zoom by remember { mutableFloatStateOf(1f) }
                var pan by remember { mutableFloatStateOf(0f) }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBoundsCompat()) {
                    val viewport = maxWidth
                    LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    if (event.changes.count { it.pressed } > 1) {
                                        val factor = event.calculateZoom()
                                        zoom = (zoom * factor).coerceIn(1f, 5f)
                                        pan = (pan + event.calculatePan().x).coerceIn(-size.width * (zoom - 1f)/2, size.width * (zoom - 1f)/2)
                                        event.changes.forEach { it.consume() }
                                    } else if (zoom > 1f) {
                                        val dx = event.calculatePan().x
                                        if (kotlin.math.abs(dx) > kotlin.math.abs(event.calculatePan().y)) {
                                            pan = (pan + dx).coerceIn(-size.width * (zoom - 1f)/2, size.width * (zoom - 1f)/2)
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(count) { index ->
                            ViewerPage(file!!, index, viewport * zoom, pan) {
                                zoom = if (zoom > 1f) 1f else 2.5f
                                pan = 0f
                            }
                        }
                    }
                    Surface(Modifier.align(Alignment.BottomEnd).padding(12.dp), shape = MaterialTheme.shapes.small, color = Color(0xcc303030)) {
                        Text("${list.firstVisibleItemIndex + 1} / $count", Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerPage(file: File, index: Int, pageWidth: androidx.compose.ui.unit.Dp, pan: Float, doubleTap: () -> Unit) {
    val bitmap by produceState<Bitmap?>(null, file, index) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                    renderer.openPage(index).use { page ->
                        val scale = 1600f / maxOf(page.width, page.height)
                        Bitmap.createBitmap(maxOf(1, (page.width * scale).toInt()), maxOf(1, (page.height * scale).toInt()), Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(android.graphics.Color.WHITE)
                            page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }.getOrNull()
        }
    }
    bitmap?.let { image ->
        Box(Modifier.fillMaxWidth().height(pageWidth * (image.height.toFloat() / image.width)), contentAlignment = Alignment.Center) {
            Image(image.asImageBitmap(), "Page ${index + 1}",
                Modifier.requiredWidth(pageWidth).fillMaxHeight().graphicsLayer { translationX = pan }
                    .pointerInput(doubleTap) { detectTapGestures(onDoubleTap = { doubleTap() }) })
        }
    } ?: Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) { Text("Page ${index + 1}") }
}

private fun Modifier.clipToBoundsCompat() = this.graphicsLayer { clip = true }
