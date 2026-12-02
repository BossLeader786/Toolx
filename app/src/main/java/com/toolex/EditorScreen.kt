package com.toolex

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun EditorScreen(vm: Workspace, connect: () -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.import(listOf(uri), true)
    }
    var colors by rememberSaveable { mutableStateOf(false) }
    var tool by rememberSaveable { mutableStateOf("Crop") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var ratio by rememberSaveable { mutableStateOf("Free") }
    var adjustment by rememberSaveable { mutableStateOf("Brightness") }
    var save by rememberSaveable { mutableStateOf(false) }
    val p = vm.photo
    val e = vm.edit
    Box {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ if (p != null) { vm.clearEditor(); expanded = false; tool = "Crop" } else vm.tab = vm.toolParent }) { Icon(Icons.Outlined.ArrowBack, "Back") }
                    if (p == null) Text("Image Editor", Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Black)
                    else {
                        Spacer(Modifier.weight(1f))
                        IconButton({ vm.history(true) }, enabled = vm.canUndo) { Icon(Icons.Outlined.Undo, "Undo") }
                        IconButton({ vm.history(false) }, enabled = vm.canRedo) { Icon(Icons.Outlined.Redo, "Redo") }
                        Button({ save = true }, colors = ButtonDefaults.buttonColors(containerColor = Red, contentColor = Color.White), contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Save") }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (p == null) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Image", style = MaterialTheme.typography.titleMedium)
                        FileSelectionArea("Select Image", "Choose an image to edit", Icons.Outlined.AddPhotoAlternate, !vm.importing) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(Modifier.weight(1f)); Text("or"); HorizontalDivider(Modifier.weight(1f))
                        }
                        Surface(onClick = { colors = true }, enabled = !vm.importing, modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Outlined.Palette, null, tint = Red)
                                Column(Modifier.weight(1f)) {
                                    Text("Create Color Background", fontWeight = FontWeight.SemiBold)
                                    Text("Start with a blank canvas", style = MaterialTheme.typography.bodySmall)
                                }
                                Icon(Icons.Outlined.ChevronRight, null)
                            }
                        }
                        if (vm.importing) CircularProgressIndicator(Modifier.size(24.dp))
                    }
                    else if (tool == "Crop" && expanded) CropView(vm, p, e, Modifier.fillMaxSize().padding(12.dp), ratio)
                    else key(p) {
                        val source by produceState<Bitmap?>(null, p) {
                            value = withContext(Dispatchers.IO) { runCatching { vm.studio.decode(p, 1200) }.getOrNull() }
                        }
                        val live by produceState<Bitmap?>(null, source, e) {
                            val original = source ?: return@produceState
                            value = withContext(Dispatchers.Default) {
                                runCatching {
                                    val (w, h) = vm.studio.dimensions(p, e)
                                    val scale = min(1.0, 1200.0 / max(w, h))
                                    vm.studio.render(original, e, max(1, (w * scale).roundToInt()), max(1, (h * scale).roundToInt()))
                                }.getOrNull()
                            }
                        }
                        live?.let { Image(it.asImageBitmap(), "Edited image", Modifier.fillMaxSize().padding(12.dp).clip(RoundedCornerShape(20.dp))) }
                            ?: Thumb(vm, p, 900, Modifier.fillMaxSize().padding(12.dp).clip(RoundedCornerShape(20.dp)))
                    }
                }
                if (expanded && p != null) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                            when (tool) {
                                "Crop" -> Row(Modifier.horizontalScroll(rememberScrollState())) {
                                    listOf("Free", "1:1", "4:3", "16:9").forEach { name ->
                                        TextButton({
                                            ratio = name
                                            if (name != "Free") {
                                                val a = name.substringBefore(':').toFloat() / name.substringAfter(':').toFloat() / (p.width.toFloat() / p.height)
                                                val w = min(1f, a)
                                                val h = min(1f, 1 / a)
                                                vm.change(e.copy(crop = Crop((1-w)/2, (1-h)/2, (1+w)/2, (1+h)/2), width = 0, height = 0))
                                            }
                                        }) { Text(name, color = if (ratio == name) Gold else MaterialTheme.colorScheme.onSurface) }
                                    }
                                }
                                "Adjust" -> {
                                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                                        listOf("Brightness", "Contrast", "Saturation").forEach { name ->
                                            TextButton({ adjustment = name }) { Text(name, color = if (adjustment == name) Gold else MaterialTheme.colorScheme.onSurface) }
                                        }
                                    }
                                    when (adjustment) {
                                        "Brightness" -> Dial("Brightness", e.brightness, -1f..1f) { vm.change(e.copy(brightness = it)) }
                                        "Contrast" -> Dial("Contrast", e.contrast, .2f..2f) { vm.change(e.copy(contrast = it)) }
                                        else -> Dial("Saturation", e.saturation, 0f..2f) { vm.change(e.copy(saturation = it)) }
                                    }
                                }
                                "Filters" -> Row { listOf("Natural", "Mono", "Warm").forEach { name ->
                                    TextButton({ vm.change(e.copy(filter = name)) }) { Text(name, color = if (e.filter == name) Gold else MaterialTheme.colorScheme.onSurface) }
                                } }
                                "Text" -> OutlinedTextField(e.text, { vm.change(e.copy(text = it.take(160))) }, label = { Text("Caption") }, singleLine = true)
                                "Rotate" -> Row {
                                    TextButton({ vm.change(e.copy(rotation = (e.rotation + 90) % 360, width = 0, height = 0)) }) { Text("Rotate 90°") }
                                    TextButton({ vm.change(e.copy(flip = !e.flip)) }) { Text("Flip horizontal") }
                                }
                                "Background" -> Row {
                                    TextButton({ colors = true }) { Text("Choose color") }
                                    TextButton({ vm.change(e.copy(background = null)) }) { Text("Clear") }
                                }
                            }
                        }
                    }
                }
                if (p != null) {
                val tools = listOf("Crop" to Icons.Outlined.Crop, "Adjust" to Icons.Outlined.Tune,
                    "Filters" to Icons.Outlined.FilterVintage, "Rotate" to Icons.Outlined.RotateRight,
                    "Text" to Icons.Outlined.TextFields, "Background" to Icons.Outlined.Palette)
                Surface(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 3.dp) {
                    Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        tools.forEach { (name, icon) ->
                            val selected = tool == name
                            Surface(onClick = { expanded = if (selected) !expanded else true; tool = name },
                                modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp),
                                color = if (selected && expanded) Red.copy(alpha = .14f) else Color.Transparent,
                                contentColor = if (selected && expanded) Red else MaterialTheme.colorScheme.onSurface) {
                                Column(Modifier.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(icon, name, Modifier.size(22.dp))
                                    Text(name, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                }
            }
        }
        if (colors) AlertDialog(onDismissRequest = { colors = false }, title = { Text("Choose background") },
            text = {
                Column {
                    listOf(listOf(Color.White, Color.Black, Red, Blue), listOf(Gold, Color(0xff158735), Color(0xff7851de), Color(0xfffaf8fc))).forEachIndexed { rowIndex, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            row.forEachIndexed { colorIndex, color ->
                                Surface(onClick = {
                                    val argb = color.toArgb()
                                    if (p == null) vm.colorCanvas(argb) else vm.change(e.copy(background = argb))
                                    colors = false
                                }, modifier = Modifier.size(48.dp).padding(4.dp).semantics { contentDescription = "Background color ${rowIndex * 4 + colorIndex}" }, shape = RoundedCornerShape(12.dp), color = color,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {}
                            }
                        }
                    }
                    if (p != null) Text("Background is visible through transparent image areas.", style = MaterialTheme.typography.bodySmall)
                }
            }, confirmButton = { TextButton({ colors = false }) { Text("Cancel") } })
        if (save && p != null) AlertDialog(onDismissRequest = { save = false }, title = { Text("Export image") },
            text = {
                Column {
                    Choice("Export format", e.format, listOf("JPG", "PNG")) { vm.change(e.copy(format = it)) }
                    if (e.format == "JPG") Dial("JPG quality", e.quality.toFloat(), 1f..100f) { vm.change(e.copy(quality = it.roundToInt())) }
                    if (vm.imageStatus.isNotEmpty()) Text(vm.imageStatus)
                    vm.image?.let { output ->
                        Text("${output.width} × ${output.height} · ${bytes(output.file.length())}")
                        Export(vm, output, p.name.substringBeforeLast('.', p.name) + "_edited", connect, "Image Editor")
                    }
                }
            }, confirmButton = { TextButton({ save = false }) { Text("Close") } })
    }
}

@Composable
private fun CropView(vm: Workspace, p: Photo, e: Edit, modifier: Modifier, ratioName: String) {
    val ratio =
        when (ratioName) {
            "1:1" -> 1f
            "4:3" -> 4f / 3
            "16:9" -> 16f / 9
            else -> 0f
        }
    val aspect = p.width.toFloat() / p.height
    var draft by remember(e.crop, p) { mutableStateOf(e.crop) }
    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.Center,
    ) {
        val w = minOf(maxWidth, maxHeight * aspect)
        Box(Modifier.size(w, (w / aspect).coerceAtMost(maxHeight))) {
            Thumb(vm, p, 900, Modifier.fillMaxSize())
            Canvas(
                Modifier.fillMaxSize().pointerInput(p, e, ratio) {
                    var left = false
                    var top = false
                    var moving = false
                    detectDragGestures(
                        onDragStart = { pos ->
                            val x = pos.x / size.width
                            val y = pos.y / size.height
                            left = x < (draft.left + draft.right) / 2
                            top = y < (draft.top + draft.bottom) / 2
                            moving =
                                x > draft.left + .07f &&
                                    x < draft.right - .07f &&
                                    y > draft.top + .07f &&
                                    y < draft.bottom - .07f
                        },
                        onDragEnd = { vm.change(e.copy(crop = draft, width = 0, height = 0)) },
                        onDragCancel = { draft = e.crop },
                    ) { change, drag ->
                        change.consume()
                        val c = draft
                        if (moving) {
                            val dx = (drag.x / size.width).coerceIn(-c.left, 1 - c.right)
                            val dy = (drag.y / size.height).coerceIn(-c.top, 1 - c.bottom)
                            draft = Crop(c.left + dx, c.top + dy, c.right + dx, c.bottom + dy)
                        } else {
                            val ax = if (left) c.right else c.left
                            val ay = if (top) c.bottom else c.top
                            val maxW = if (left) ax else 1 - ax
                            val maxH = if (top) ay else 1 - ay
                            var cw =
                                ((c.right - c.left) + (if (left) -1 else 1) * drag.x / size.width)
                                    .coerceIn(min(.03f, maxW), maxW)
                            var ch =
                                ((c.bottom - c.top) + (if (top) -1 else 1) * drag.y / size.height)
                                    .coerceIn(min(.03f, maxH), maxH)
                            if (ratio > 0) {
                                val r = ratio / aspect
                                cw =
                                    min(
                                        maxW,
                                        min(maxH * r, if (abs(drag.x) > abs(drag.y)) cw else ch * r),
                                    )
                                ch = cw / r
                            }
                            draft =
                                Crop(
                                    if (left) ax - cw else ax,
                                    if (top) ay - ch else ay,
                                    if (left) ax else ax + cw,
                                    if (top) ay else ay + ch,
                                )
                        }
                    }
                }
            ) {
                val l = draft.left * size.width
                val t = draft.top * size.height
                val r = draft.right * size.width
                val b = draft.bottom * size.height
                drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
                for (part in listOf(1f / 3, 2f / 3)) {
                    val x = l + (r - l) * part
                    val y = t + (b - t) * part
                    drawLine(Color.White.copy(alpha = .65f), Offset(x, t), Offset(x, b), 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = .65f), Offset(l, y), Offset(r, y), 1.dp.toPx())
                }
                for (x in listOf(l, r)) for (y in listOf(t, b)) drawCircle(
                    Color.White,
                    5.dp.toPx(),
                    Offset(x, y),
                )
            }
        }
    }
}
