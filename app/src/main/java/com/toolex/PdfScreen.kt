package com.toolex

import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun bytes(n: Long) = java.text.NumberFormat.getIntegerInstance().format(n) + " B"

@Composable
fun Thumb(vm: Workspace, p: Photo, side: Int, modifier: Modifier, scale: ContentScale = ContentScale.Fit) {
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
    bitmap?.let { Image(it.asImageBitmap(), p.name, modifier, contentScale = scale) } ?: Spacer(modifier)
}

@Composable
fun PdfScreen(vm: Workspace, connect: () -> Unit) {
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) {
            vm.import(it, false)
        }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var arranged by remember { mutableStateOf<Int?>(null) }
    val pages = vm.pages
    val busy = vm.importing || vm.generating
    Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Images", style = MaterialTheme.typography.titleMedium); Text("${pages.size} selected", color = Color(0xff81736e), fontSize = 12.sp) }
    if (pages.isEmpty()) FileSelectionArea("Select images", "Choose from your device", Icons.Outlined.Collections, !busy) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    else Row(Modifier.fillMaxWidth().height(200.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            (pages.indices.toList() + listOf(-1)).forEach { i ->
                val shape = RoundedCornerShape(10.dp)
                if (i == -1) {
                    Surface(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy,
                        modifier = Modifier.width(82.dp).height(105.dp), shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            Icon(Icons.Outlined.Add, null)
                            Text("Add Images", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                } else {
                    val item = pages[i]
                    Box(Modifier.width(82.dp).height(105.dp).clip(shape)) {
                        Thumb(vm, item, 240, Modifier.fillMaxSize().clickable { arranged = i }, ContentScale.Crop)
                        FilledIconButton(onClick = { vm.move(i, -1) }, enabled = !busy,
                            modifier = Modifier.align(Alignment.TopEnd).size(40.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = .8f),
                                contentColor = androidx.compose.ui.graphics.Color.White)) {
                            Icon(Icons.Outlined.Close, "Remove page ${i + 1}", Modifier.size(16.dp))
                        }
                    }
                }
            }
    }
    arranged?.takeIf { it in pages.indices }?.let { i ->
        AlertDialog(
            onDismissRequest = { arranged = null },
            title = { Text("Page ${i + 1} of ${pages.size}") },
            text = { Thumb(vm, pages[i], 500, Modifier.fillMaxWidth().height(230.dp)) },
            confirmButton = { TextButton({ arranged = null }) { Text("Done") } },
            dismissButton = {
                Row {
                    IconButton({ vm.move(i, i - 1); arranged = i - 1 }, enabled = i > 0 && !busy) {
                        Icon(Icons.Outlined.ArrowBack, "Move earlier")
                    }
                    IconButton({ vm.move(i, i + 1); arranged = i + 1 }, enabled = i < pages.lastIndex && !busy) {
                        Icon(Icons.Outlined.ArrowForward, "Move later")
                    }
                }
            },
        )
    }
    val paper = vm.paper
    ConfigurationCard {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("PDF configuration", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        ToolInfo("Choose the paper size and direction of your PDF pages.")
    }
    Spacer(Modifier.height(10.dp))
    Text("Page Size", color = Color(0xff81736e), fontSize = 12.sp)
    var sizeOpen by remember { mutableStateOf(false) }
    Box {
        Surface(onClick = { sizeOpen = true }, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp), color = Color.Transparent,
            border = BorderStroke(1.dp, Color(0xffe1d7d2))) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(paper.size, Modifier.weight(1f), fontSize = 14.sp)
                Icon(Icons.Outlined.ArrowDropDown, null)
            }
        }
        DropdownMenu(sizeOpen, { sizeOpen = false }) {
            sizes.forEach { size -> DropdownMenuItem(text = { Text(size) }, onClick = { sizeOpen = false; vm.configure(paper.copy(size = size)) }) }
        }
    }
    Spacer(Modifier.height(10.dp))
    Text("Orientation", color = Color(0xff81736e), fontSize = 12.sp)
    ToolSegments(listOf("Auto", "Portrait", "Landscape"), paper.orientation) { vm.configure(paper.copy(orientation = it)) }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (advanced) "Hide PDF options" else "More PDF options", Modifier.weight(1f).clickable { advanced = !advanced }, color = Red, fontSize = 14.sp)
        ToolInfo("Adjust page margins, image quality, placement and target file size.")
    }
    androidx.compose.animation.AnimatedVisibility(advanced) {
        val p = vm.paper
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    }
    if (vm.generating) ProcessingScreen("Creating PDF…")
    if (vm.pdfStatus.isNotEmpty()) Text(vm.pdfStatus)
    vm.pdf?.let { product ->
        Export(vm, product, "Images_001", connect, "Images to PDF")
    }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
    DocumentAction(
        busy = vm.generating || vm.importing,
        action = { if (pages.isEmpty()) picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) else vm.generate() },
        hasPages = pages.isNotEmpty(),
    )
    }
    }
}

@Composable
fun Export(vm: Workspace, p: Product, initial: String, connect: () -> Unit, title: String = "Result") {
    var name by rememberSaveable(initial) { mutableStateOf(initial) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mime = p.mime
    val displayName = name.trim().ifEmpty { initial }.removeSuffix("." + p.ext) + "." + p.ext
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
    var rename by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    var pageIndex by remember(p) { mutableIntStateOf(0) }
    var pageCount by remember(p) { mutableIntStateOf(0) }
    val bitmap by produceState<Bitmap?>(null, p, pageIndex) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (p.mime == "application/pdf") {
                    PdfRenderer(ParcelFileDescriptor.open(p.file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                        pageCount = renderer.pageCount
                        renderer.openPage(pageIndex.coerceIn(0, renderer.pageCount - 1)).use { page ->
                            val scale = 700f / maxOf(page.width, page.height)
                            Bitmap.createBitmap(maxOf(1,(page.width*scale).toInt()),maxOf(1,(page.height*scale).toInt()),Bitmap.Config.ARGB_8888).also {
                                it.eraseColor(android.graphics.Color.WHITE)
                                page.render(it,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                    }
                } else if (p.mime.startsWith("image/")) {
                    android.graphics.BitmapFactory.decodeFile(p.file.absolutePath, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })
                } else null
            }.getOrNull()
        }
    }
    var resultOpen by remember(p) { mutableStateOf(true) }
    if (!resultOpen) TextButton({ resultOpen = true }) { Text("View result") }
    if (resultOpen) androidx.compose.ui.window.Dialog(
        onDismissRequest = { resultOpen = false },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)
    ) {
        var entered by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { entered = true }
        val offset by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (entered) 0f else 1f,
            animationSpec = androidx.compose.animation.core.tween(380, easing = androidx.compose.animation.core.CubicBezierEasing(.2f,.8f,.2f,1f)), label = "Result push"
        )
        Surface(Modifier.fillMaxSize().graphicsLayer { translationX = size.width * offset }, color = Color(0xfffff5f0)) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(bottom = 96.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IconButton({ resultOpen = false }, Modifier.size(24.dp)) { Icon(Icons.Outlined.ArrowBack, "Back") }
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Surface(Modifier.width(166.dp).height(222.dp), color = Color.White, shadowElevation = 2.dp) {
                Box(Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                    bitmap?.let { Image(it.asImageBitmap(), "Output preview", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                        ?: Icon(if (p.mime == "application/pdf") Icons.Outlined.PictureAsPdf else Icons.Outlined.Description, null, tint = Red)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (p.mime == "application/pdf" && pageCount > 0) Row(Modifier.width(170.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton({ pageIndex-- }, enabled = pageIndex > 0, modifier = Modifier.size(32.dp)) { Icon(Icons.Outlined.ChevronLeft, "Previous page") }
                Text("Page ${pageIndex+1} of $pageCount", color = Color(0xff81736e), fontSize = 12.sp)
                IconButton({ pageIndex++ }, enabled = pageIndex < pageCount-1, modifier = Modifier.size(32.dp)) { Icon(Icons.Outlined.ChevronRight, "Next page") }
            }
            Row(Modifier.padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Outlined.CheckCircle, null, Modifier.size(16.dp), tint = Red)
                Text(if (p.mime == "application/pdf") "PDF created successfully" else "File created successfully", color = Red, fontSize = 13.sp)
            }
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = Color(0xfffffaf7), border = BorderStroke(1.dp, Color(0xffeee4de))) {
                Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    Icon(if (p.mime == "application/pdf") Icons.Outlined.PictureAsPdf else Icons.Outlined.Description, null, Modifier.size(36.dp), tint = Red)
                    Column(Modifier.weight(1f)) {
                        Text(displayName, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text((if (pageCount > 0) "$pageCount pages · " else "") + android.text.format.Formatter.formatFileSize(context, p.file.length()), fontSize = 12.sp, color = Color(0xff81736e))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                ResultAction("Preview", Icons.Outlined.Visibility, p.mime == "application/pdf" || bitmap != null) { vm.keepForViewer(p); preview = true }
                ResultAction("Share", Icons.Outlined.Share) {
                    try {
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", p.file, displayName)
                        vm.keepForViewer(p)
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(p.mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share file"))
                    } catch (e: Exception) { vm.notice = "No compatible sharing app is available." }
                }
                ResultAction("Rename", Icons.Outlined.Edit) { rename = true }
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp)) {
            PrimaryAction(if (p.mime == "application/pdf") "Save PDF" else "Save file") {
                vm.keepForViewer(p)
                save.launch(displayName)
            }
        }
    }
        }
    }

    if (rename) AlertDialog(onDismissRequest = { rename = false }, title = { Text("Rename file") },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, suffix = { Text("." + p.ext) }) },
        confirmButton = { TextButton({ rename = false }) { Text("Done") } })
    if (preview) {
        if (p.mime == "application/pdf") PdfPreview(p, 0) { preview = false }
        else AlertDialog(onDismissRequest = { preview = false }, text = { bitmap?.let { Image(it.asImageBitmap(), "Preview", Modifier.fillMaxWidth()) } }, confirmButton = { TextButton({ preview = false }) { Text("Close") } })
    }


}

@Composable
private fun ResultAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean = true, action: () -> Unit) {
    Column(Modifier.clickable(enabled = enabled, onClick = action).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(23.dp))
        Text(label, fontSize = 12.sp)
    }
}

@Composable
fun ProcessingScreen(message: String) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = {},
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = false, dismissOnClickOutside = false,
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = Color(0xfffff5f0)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                GentleWaveLoader()
                Spacer(Modifier.height(22.dp))
                Text(message, color = Color(0xff81736e), fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun GentleWaveLoader() {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "Gentle wave")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1250, easing = androidx.compose.animation.core.LinearEasing)
        ), label = "Wave phase"
    )
    Row(Modifier.fillMaxWidth().height(28.dp), horizontalArrangement = Arrangement.spacedBy(17.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        listOf(Color(0xffe82340), Color(0xffe5ac52), Color(0xff17477f)).forEachIndexed { index, color ->
            val offset = (5.0 * kotlin.math.cos(2.0 * Math.PI * (phase + index * .128))).toFloat()
            Box(Modifier.offset(y = offset.dp).size(28.dp).background(color, androidx.compose.foundation.shape.CircleShape))
        }
    }
}

@Composable
fun PdfPreview(p: Product, count: Int, close: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(p) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", p.file)
        context.startActivity(Intent(context, PdfViewerActivity::class.java).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        close()
    }
}
