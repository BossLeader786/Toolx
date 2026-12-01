package com.toolex

import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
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
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            vm.import(it, false)
        }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var arranged by remember { mutableStateOf<Int?>(null) }
    val pages = vm.pages
    val busy = vm.importing || vm.generating
    Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Images", style = MaterialTheme.typography.titleMedium); Text("${pages.size} selected", color = Color(0xff81736e), fontSize = 12.sp) }
    if (pages.isEmpty()) FileSelectionArea("Select images", "Choose from your device", Icons.Outlined.Collections, !busy) { picker.launch(arrayOf("image/*")) }
    else Row(Modifier.fillMaxWidth().height(200.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            (pages.indices.toList() + listOf(-1)).forEach { i ->
                val shape = RoundedCornerShape(10.dp)
                if (i == -1) {
                    Surface(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !busy,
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
        action = { if (pages.isEmpty()) picker.launch(arrayOf("image/*")) else vm.generate() },
        hasPages = pages.isNotEmpty(),
    )
    }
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
    var rename by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, p) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (p.mime == "application/pdf") {
                    PdfRenderer(ParcelFileDescriptor.open(p.file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                        renderer.openPage(0).use { page ->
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
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        var entered by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { entered = true }
        val offset by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (entered) 0f else 1f,
            animationSpec = androidx.compose.animation.core.tween(380), label = "Result push"
        )
        Surface(Modifier.fillMaxSize().graphicsLayer { translationX = size.width * offset }, color = Color(0xfffff5f0)) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(22.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { TextButton({ resultOpen = false }) { Text("Back") }; Text(if (p.mime == "application/pdf") "PDF result" else "Success & Preview", style = MaterialTheme.typography.titleLarge) }
        bitmap?.let { Image(it.asImageBitmap(), "Output preview", Modifier.fillMaxWidth().height(280.dp), contentScale = ContentScale.Fit) }
        Text(if (p.mime == "application/pdf") "✓ PDF created successfully" else "✓ File created successfully", color = Red)
        Surface(shape = MaterialTheme.shapes.large, color = Color(0xfffffaf7)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(name + "." + p.ext, style = MaterialTheme.typography.titleMedium)
                Text(bytes(p.file.length()), style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton({ vm.keepForViewer(p); preview = true }, enabled = p.mime == "application/pdf" || bitmap != null) { Text("Preview") }
            TextButton({
                try {
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", p.file)
                    vm.keepForViewer(p)
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(p.mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share file"))
                } catch (e: Exception) { vm.notice = "No compatible sharing app is available." }
            }) { Text("Share") }
            TextButton({ rename = true }) { Text("Rename") }
        }
        PrimaryAction(if (p.mime == "application/pdf") "Save PDF" else "Save file", true) {
            vm.keepForViewer(p)
            save.launch(name.trim().ifEmpty { initial } + "." + p.ext)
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
                Text(message, color = Color(0xff716b67), style = MaterialTheme.typography.bodyMedium)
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
    Row(Modifier.fillMaxWidth().height(85.dp), horizontalArrangement = Arrangement.spacedBy(17.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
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
