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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt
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
        var ratios by remember { mutableStateOf<List<Float>>(emptyList()) }
        var jump by remember { mutableIntStateOf(0) }
        var error by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("PDF document") }
        var searching by remember { mutableStateOf(false) }
        var headerVisible by remember { mutableStateOf(true) }

        var query by remember { mutableStateOf("") }
        var matches by remember { mutableStateOf<List<ViewerMatch>>(emptyList()) }
        var matchIndex by remember { mutableIntStateOf(0) }
        var searchBusy by remember { mutableStateOf(false) }
        var searchError by remember { mutableStateOf(false) }
        var menu by remember { mutableStateOf(false) }
        var notice by remember { mutableStateOf("") }
        val scope = rememberCoroutineScope()
        val focus = remember { FocusRequester() }
        val download = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { destination ->
            if (destination != null) scope.launch {
                notice = try {
                    withContext(Dispatchers.IO) {
                        requireNotNull(contentResolver.openInputStream(uri)).use { input ->
                            requireNotNull(contentResolver.openOutputStream(destination)).use { input.copyTo(it) }
                        }
                    }
                    "PDF saved"
                } catch (e: Exception) { "Unable to save PDF" }
            }
        }
        val list = rememberLazyListState()
        val keepHeader by rememberUpdatedState(searching || menu || file == null)
        val headerScroll = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (!keepHeader && kotlin.math.abs(available.y) > kotlin.math.abs(available.x) && kotlin.math.abs(available.y) > 2f) {
                        headerVisible = available.y > 0f
                    }
                    return Offset.Zero
                }
            }
        }
        LaunchedEffect(searching) { if (searching) headerVisible = true }
        var password by remember { mutableStateOf("") }
        var submitted by remember { mutableStateOf("") }
        var attempt by remember { mutableIntStateOf(0) }
        var locked by remember { mutableStateOf(false) }
        var wrongPassword by remember { mutableStateOf(false) }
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
                        val dimensions = PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer -> (0 until renderer.pageCount).map { index -> renderer.openPage(index).use { it.height.toFloat() / it.width } } }
                        val pages = dimensions.size
                        val title = runCatching { contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()
                        withContext(Dispatchers.Main) { file = f; ratios = dimensions; count = pages; name = title ?: "PDF document" }
                    } catch (e: Exception) { f.delete(); throw e }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) { wrongPassword = attempt > 0; locked = true; password = "" }
            catch (e: Exception) { error = "Unable to open PDF. It may be damaged or unsupported." }
        }
        LaunchedEffect(query, file) {
            matches = emptyList()
            matchIndex = 0
            searchError = false
            searchBusy = false
            val source = file ?: return@LaunchedEffect
            val term = query.trim()
            if (term.isEmpty()) return@LaunchedEffect
            searchBusy = true
            try {
                delay(300)
                matches = withContext(Dispatchers.IO) {
                    com.tom_roush.pdfbox.pdmodel.PDDocument.load(source, com.tom_roush.pdfbox.io.MemoryUsageSetting.setupTempFileOnly()).use { document ->
                        val stripper = ViewerTextSearch(term)
                        (1..document.numberOfPages).flatMap { page ->
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            stripper.find(document, page)
                        }
                    }
                }
                if (matches.isNotEmpty()) jump++
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { searchError = true }
            finally { searchBusy = false }
        }
        LaunchedEffect(searching) { if (searching) focus.requestFocus() }
        LaunchedEffect(notice) { if (notice.isNotEmpty()) { delay(2500); notice = "" } }
        DisposableEffect(file) { val current = file; onDispose { current?.delete() } }
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            if (notice.isNotEmpty()) Text(notice, Modifier.padding(8.dp), fontSize = 12.sp)
            if (locked) {
                var revealPassword by remember { mutableStateOf(false) }
                val invalid = wrongPassword
                val red = Color(0xffed342a)
                AlertDialog(
                    onDismissRequest = { finish() },
                    containerColor = Color(0xfffff5f0),
                    shape = RoundedCornerShape(20.dp),
                    title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Lock, null, tint = Color(0xff141413))
                        Text("Protected PDF", fontSize = 20.sp, color = Color(0xff141413))
                    } },
                    text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Enter password to open this PDF.", color = Color(0xff81736e), fontSize = 14.sp)
                        TextField(password, { password = it; wrongPassword = false },
                            modifier = Modifier.fillMaxWidth(), placeholder = { Text("Password") }, singleLine = true,
                            shape = RoundedCornerShape(10.dp), isError = invalid,
                            colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, errorContainerColor = Color.Transparent, focusedIndicatorColor = Color(0xffb7a8a1), unfocusedIndicatorColor = Color(0xffb7a8a1), errorIndicatorColor = red),
                            visualTransformation = if (revealPassword) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            trailingIcon = { IconButton({ revealPassword = !revealPassword }) {
                                Icon(if (revealPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (revealPassword) "Hide password" else "Show password")
                            } })
                        if (invalid) Text("Incorrect password. Try again.", color = red, fontSize = 12.sp)
                    } },
                    confirmButton = { Button({ wrongPassword = false; locked = false; submitted = password; password = ""; attempt++ }, enabled = password.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = red, contentColor = Color.White),
                        shape = RoundedCornerShape(24.dp)) { Text("Open") } },
                    dismissButton = { TextButton({ finish() }) { Text("Cancel", color = Color(0xff81736e)) } })
            } else if (error.isNotEmpty()) Text(error, Modifier.padding(20.dp))
            else if (file == null) GentleWaveLoader()
            else {
                var zoom by remember { mutableFloatStateOf(1f) }
                var pan by remember { mutableFloatStateOf(0f) }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBoundsCompat()) {
                    val viewport = maxWidth
                    val railHeight = (maxHeight - 70.dp).coerceAtLeast(0.dp)
                    val density = LocalDensity.current
                    val heights = remember(ratios, viewport, zoom, density) { with(density) { ratios.map { (viewport * .96f * zoom * it).toPx() + 6.dp.toPx() } } }
                    val offsets = remember(heights) { FloatArray(heights.size + 1).also { a -> heights.forEachIndexed { i, h -> a[i+1] = a[i] + h } } }
                    val total = (offsets.last() - with(density) { maxHeight.toPx() }).coerceAtLeast(1f)
                    var dragPosition by remember { mutableFloatStateOf(0f) }
                    var dragging by remember { mutableStateOf(false) }
                    var sliderVisible by remember { mutableStateOf(false) }
                    LaunchedEffect(list.isScrollInProgress, dragging) {
                        if (list.isScrollInProgress || dragging) sliderVisible = true
                        else { delay(1500); sliderVisible = false }
                    }
                    LaunchedEffect(jump, matches) {
                        val hit = matches.getOrNull(matchIndex) ?: return@LaunchedEffect
                        val height = heights.getOrNull(hit.page) ?: return@LaunchedEffect
                        list.scrollToItem(hit.page, (hit.top * height - with(density) { maxHeight.toPx() } * .35f).roundToInt().coerceAtLeast(0))
                    }
                    LaunchedEffect(dragging, total) {
                        if (dragging) snapshotFlow { dragPosition }.collectLatest { fraction ->
                            val position = fraction * total
                            val index = offsets.binarySearch(position).let { if (it >= 0) it else -it-2 }.coerceIn(0, count-1)
                            list.scrollToItem(index, (position-offsets[index]).roundToInt().coerceAtLeast(0))
                        }
                    }
                    LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxSize().background(Color(0xffe8e7e5)).nestedScroll(headerScroll).pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                val initialZoom = zoom
                                do {
                                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    if (event.changes.count { it.pressed } > 1) {
                                        val factor = event.calculateZoom()
                                        zoom = (zoom * factor).coerceIn(maxOf(.55f, initialZoom * .78f).coerceAtMost(zoom), 3f)
                                        pan = (pan + event.calculatePan().x).coerceIn(-size.width * (zoom - 1f).coerceAtLeast(0f)/2, size.width * (zoom - 1f).coerceAtLeast(0f)/2)
                                        event.changes.forEach { it.consume() }
                                    } else if (zoom > 1f) {
                                        val dx = event.calculatePan().x
                                        if (kotlin.math.abs(dx) > kotlin.math.abs(event.calculatePan().y)) {
                                            pan = (pan + dx).coerceIn(-size.width * (zoom - 1f).coerceAtLeast(0f)/2, size.width * (zoom - 1f).coerceAtLeast(0f)/2)
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(top = 60.dp, bottom = 4.dp)
                    ) {
                        items(count) { index ->
                            ViewerPage(file!!, index, viewport * .96f * zoom, pan, ratios.getOrElse(index) { 1.414f }, matches.filter { it.page == index }, matches.getOrNull(matchIndex), singleTap = { if (!searching && !menu) headerVisible = !headerVisible }) {
                                zoom = if (kotlin.math.abs(zoom - 1f) > .02f) 1f else 2f
                                pan = 0f
                            }
                        }
                    }
                    if (sliderVisible && count > 1) {
                        val fraction = if (dragging) dragPosition else if (!list.canScrollForward) 1f else ((offsets[list.firstVisibleItemIndex] + list.firstVisibleItemScrollOffset) / total).coerceIn(0f, 1f)
                        Row(Modifier.align(Alignment.TopEnd).offset(y = railHeight * fraction + 6.dp).padding(end = 5.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(shape = RoundedCornerShape(20.dp), color = Color(0xff4d4947)) {
                                Text("${list.firstVisibleItemIndex + 1} / $count", Modifier.padding(horizontal = 13.dp, vertical = 8.dp), color = Color.White, fontSize = 12.sp)
                            }
                            Surface(Modifier.size(28.dp, 58.dp).pointerInput(count, railHeight, total) {
                                val travel = with(density) { railHeight.toPx() }.coerceAtLeast(1f)
                                detectDragGestures(onDragStart = {
                                    dragging = true
                                    dragPosition = ((offsets[list.firstVisibleItemIndex] + list.firstVisibleItemScrollOffset) / total).coerceIn(0f,1f)
                                }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { change, amount ->
                                    change.consume()
                                    dragPosition = (dragPosition + amount.y / travel).coerceIn(0f,1f)

                                }
                            }, shape = RoundedCornerShape(18.dp), color = Color(0xff4d4947)) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Icon(Icons.Outlined.KeyboardArrowUp, "Drag to scroll", Modifier.size(18.dp), tint = Color.White)
                                    Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(18.dp), tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
            AnimatedVisibility(modifier = Modifier.align(Alignment.TopCenter), visible = headerVisible || searching || menu || file == null,
                enter = androidx.compose.animation.slideInVertically(tween(180)) { -it } + fadeIn(tween(120)),
                exit = androidx.compose.animation.slideOutVertically(tween(180)) { -it } + fadeOut(tween(120))) {
            Row(Modifier.fillMaxWidth().height(56.dp).background(Color(0xfffff5f0)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ if (searching) { searching = false; query = "" } else finish() }) { Icon(Icons.Outlined.ArrowBack, "Back") }
                if (searching) {
                    Row(Modifier.weight(1f).height(36.dp).background(Color(0xfff0e8e4), RoundedCornerShape(20.dp)).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.text.BasicTextField(query, { query = it }, Modifier.weight(1f).focusRequester(focus),
                            singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = Color(0xff141413), fontSize = 13.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(0xff141413)),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) Text("Search in PDF", fontSize = 13.sp, color = Color(0xff81736e), maxLines = 1)
                                    inner()
                                }
                            })
                        if (query.isNotBlank()) {
                            Spacer(Modifier.width(4.dp))
                            Text(when { searchBusy -> "…"; searchError -> "Error"; matches.isEmpty() -> "0/0"; else -> "${matchIndex+1}/${matches.size}" },
                                fontSize = 11.sp, color = Color(0xff81736e), maxLines = 1)
                        }
                    }
                    IconButton({ matchIndex = (matchIndex-1).coerceAtLeast(0); jump++ }, Modifier.size(36.dp), enabled = !searchBusy && matchIndex > 0) { Icon(Icons.Outlined.KeyboardArrowUp, "Previous match") }
                    IconButton({ matchIndex++; jump++ }, Modifier.size(36.dp), enabled = !searchBusy && matchIndex < matches.lastIndex) { Icon(Icons.Outlined.KeyboardArrowDown, "Next match") }
                    IconButton({ searching = false; query = "" }, Modifier.size(36.dp)) { Icon(Icons.Outlined.Close, "Close search") }
                } else {
                    Spacer(Modifier.weight(1f))
                    IconButton({ searching = true }, enabled = file != null) { Icon(Icons.Outlined.Search, "Search") }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Outlined.MoreVert, "More options") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(Icons.Outlined.Share, null) }, onClick = {
                            menu = false
                            runCatching { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share PDF")) }.onFailure { notice = "Unable to share PDF" }
                        })
                        DropdownMenuItem(text = { Text("Open with…") }, leadingIcon = { Icon(Icons.Outlined.OpenInNew, null) }, onClick = {
                            menu = false
                            val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            val chooser = Intent.createChooser(view, "Open with…")
                            if (android.os.Build.VERSION.SDK_INT >= 24) chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(android.content.ComponentName(this@PdfViewerActivity, PdfViewerActivity::class.java)))
                            runCatching { startActivity(chooser) }.onFailure { notice = "No other PDF app available" }
                        })
                        DropdownMenuItem(text = { Text("Download") }, leadingIcon = { Icon(Icons.Outlined.FileDownload, null) }, onClick = { menu = false; download.launch(name) })
                        DropdownMenuItem(text = { Text("Print") }, leadingIcon = { Icon(Icons.Outlined.Print, null) }, enabled = file != null, onClick = {
                            menu = false
                            val source = file
                            if (source != null) {
                                val manager = getSystemService(android.content.Context.PRINT_SERVICE) as android.print.PrintManager
                                manager.print(name, ViewerPrintAdapter(source, name), null)
                            }
                        })
                    }
                }
                }
            }
            }
        }

    }
}

@Composable
private fun ViewerPage(file: File, index: Int, pageWidth: androidx.compose.ui.unit.Dp, pan: Float, ratio: Float, hits: List<ViewerMatch>, active: ViewerMatch?, singleTap: () -> Unit, doubleTap: () -> Unit) {
    val onSingleTap by rememberUpdatedState(singleTap)
    val onDoubleTap by rememberUpdatedState(doubleTap)
    val density = LocalDensity.current
    val requestedWidth = with(density) { pageWidth.toPx() }.toInt().coerceAtLeast(1)
    val renderWidth = ((requestedWidth + 255) / 256) * 256
    val bitmap by produceState<Bitmap?>(null, file, index, renderWidth) {
        delay(100)
        value = withContext(Dispatchers.IO) {
            runCatching {
                PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                    renderer.openPage(index).use { page ->
                        val scale = minOf(renderWidth.toFloat() / page.width, kotlin.math.sqrt(16_000_000.0 / (page.width.toDouble() * page.height)).toFloat(), 8192f / maxOf(page.width, page.height))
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
                    .drawWithContent {
                        drawContent()
                        hits.forEach { hit -> hit.boxes.forEach { box ->
                            drawRect(if (hit == active) Color(0x99ff9800) else Color(0x77ffeb00),
                                topLeft = Offset(box.left * size.width, box.top * size.height),
                                size = Size((box.right-box.left)*size.width, (box.bottom-box.top)*size.height))
                        } }
                    }
                    .pointerInput(Unit) { detectTapGestures(onTap = { onSingleTap() }, onDoubleTap = { onDoubleTap() }) })
        }
    } ?: Box(Modifier.fillMaxWidth().height(pageWidth * ratio), contentAlignment = Alignment.Center) { Text("Page ${index + 1}") }
}

private fun Modifier.clipToBoundsCompat() = this.graphicsLayer { clip = true }

private class ViewerPrintAdapter(private val source: File, private val title: String) : android.print.PrintDocumentAdapter() {
    override fun onLayout(oldAttributes: android.print.PrintAttributes?, newAttributes: android.print.PrintAttributes?, cancellationSignal: android.os.CancellationSignal?, callback: LayoutResultCallback, extras: Bundle?) {
        if (cancellationSignal?.isCanceled == true) { callback.onLayoutCancelled(); return }
        callback.onLayoutFinished(android.print.PrintDocumentInfo.Builder(title).setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), oldAttributes != newAttributes)
    }
    override fun onWrite(pages: Array<out android.print.PageRange>?, destination: ParcelFileDescriptor?, cancellationSignal: android.os.CancellationSignal?, callback: WriteResultCallback) {
        try {
            if (cancellationSignal?.isCanceled == true) { callback.onWriteCancelled(); return }
            source.inputStream().use { input -> java.io.FileOutputStream(requireNotNull(destination).fileDescriptor).use { input.copyTo(it) } }
            callback.onWriteFinished(arrayOf(android.print.PageRange.ALL_PAGES))
        } catch (e: Exception) { callback.onWriteFailed("Unable to print PDF") }
    }
}

private data class ViewerTextBox(val left: Float, val top: Float, val right: Float, val bottom: Float)
private data class ViewerMatch(val page: Int, val boxes: List<ViewerTextBox>) {
    val top: Float get() = boxes.first().top
}
private class ViewerTextSearch(private val term: String) : PDFTextStripper() {
    private val found = mutableListOf<ViewerMatch>()
    private var index = 0
    init { sortByPosition = true }
    fun find(document: com.tom_roush.pdfbox.pdmodel.PDDocument, page: Int): List<ViewerMatch> {
        found.clear()
        index = page - 1
        startPage = page
        endPage = page
        getText(document)
        return found.toList()
    }
    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
        val chars = StringBuilder()
        val positions = mutableListOf<TextPosition>()
        textPositions.forEach { p -> p.unicode.forEach { c -> chars.append(c); positions.add(p) } }
        var start = chars.toString().indexOf(term, ignoreCase = true)
        while (start >= 0) {
            val boxes = positions.subList(start, start + term.length).distinct().map { p ->
                val w = p.pageWidth.coerceAtLeast(1f)
                val h = p.pageHeight.coerceAtLeast(1f)
                ViewerTextBox((p.xDirAdj/w).coerceIn(0f,1f), ((p.yDirAdj-p.heightDir)/h).coerceIn(0f,1f),
                    ((p.xDirAdj+p.widthDirAdj)/w).coerceIn(0f,1f), ((p.yDirAdj+1f)/h).coerceIn(0f,1f))
            }
            if (boxes.isNotEmpty()) found.add(ViewerMatch(index, boxes))
            start = chars.toString().indexOf(term, start + term.length, ignoreCase = true)
        }
    }
}
