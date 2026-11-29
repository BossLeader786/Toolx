package com.toolex

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.*

@Composable
fun ImageUtility(vm: Workspace, resize: Boolean, connect: () -> Unit) {
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<Photo?>(null) }
    var output by remember { mutableStateOf<Product?>(null) }
    var format by remember { mutableStateOf(vm.defaults.format) }
    var quality by remember { mutableIntStateOf(100) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var percent by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(true) }
    var width by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            error = ""
            try {
                val selected = withContext(Dispatchers.IO) { vm.studio.inspect(uri) }
                photo = selected
                format = selected.format
                width = if (percent) "100" else selected.width.toString()
                height = if (percent) "100" else selected.height.toString()
                output = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Could not open this image."
            } finally {
                busy = false
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("Image", style = MaterialTheme.typography.titleMedium)
    if (photo == null) FileSelectionArea("Select Image", "Tap to select an image", Icons.Outlined.Image, !busy) { picker.launch(arrayOf("image/*")) }
    else OutlinedButton({ picker.launch(arrayOf("image/*")) }, enabled = !busy) { Text("Select Image") }
    photo?.let { source ->
        Thumb(vm, source, 720, Modifier.fillMaxWidth().height(190.dp))
        Text("Original · ${source.width} × ${source.height} · ${bytes(source.bytes)}")
        Text("Image configuration", style = MaterialTheme.typography.titleMedium)
        ConfigurationCard {
        if (resize) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Pixels", "Percentage").forEachIndexed { index, text ->
                    val asPercent = index == 1
                    FilterChip(percent == asPercent, {
                        if (percent != asPercent) {
                            val w = width.toDoubleOrNull()
                            val h = height.toDoubleOrNull()
                            width = w?.let { if (asPercent) (100 * it / source.width).toString() else (source.width * it / 100).roundToInt().toString() }.orEmpty()
                            height = h?.let { if (asPercent) (100 * it / source.height).toString() else (source.height * it / 100).roundToInt().toString() }.orEmpty()
                            percent = asPercent
                            output = null
                        }
                    }, { Text(text) }, enabled = !busy)
                }
            }
            val unit = if (percent) "%" else "px"
            val ratio = if (percent) 1.0 else source.width.toDouble() / source.height
            val keyboard = KeyboardOptions(keyboardType = if (percent) KeyboardType.Decimal else KeyboardType.Number)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(width, {
                    width = it.take(16)
                    if (locked) height = width.toDoubleOrNull()?.takeIf { it.isFinite() }
                        ?.let { n -> if (percent) width else (n / ratio).roundToInt().toString() }.orEmpty()
                    output = null
                }, Modifier.weight(1f), label = { Text("Width ($unit)") }, singleLine = true,
                    enabled = !busy, keyboardOptions = keyboard)
                OutlinedTextField(height, {
                    height = it.take(16)
                    if (locked) width = height.toDoubleOrNull()?.takeIf { it.isFinite() }
                        ?.let { n -> if (percent) height else (n * ratio).roundToInt().toString() }.orEmpty()
                    output = null
                }, Modifier.weight(1f), label = { Text("Height ($unit)") }, singleLine = true,
                    enabled = !busy, keyboardOptions = keyboard)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Switch(locked, {
                    locked = it
                    if (it) {
                        height = width.toDoubleOrNull()?.takeIf { n -> n.isFinite() }
                            ?.let { n -> if (percent) width else (n / ratio).roundToInt().toString() }.orEmpty()
                        output = null
                    }
                }, enabled = !busy)
                Text("Maintain Aspect Ratio")
            }
        }
        if (!busy) {
            Choice("Output format", format, listOf("JPG", "PNG")) { format = it; output = null }
            if (format == "JPG") Dial("Output quality", quality.toFloat(), 1f..100f) {
                quality = it.roundToInt()
                output = null
            }
        }
        }
        output?.let {
            Text("Output · ${it.width} × ${it.height} · ${bytes(it.file.length())}")
            Export(vm, it, source.name.substringBeforeLast('.') + if (resize) "_resized" else "_converted", connect)
        }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
    val source = photo
    if (source != null) {
        PrimaryAction(if (resize) "Resize" else "Convert", !busy) {
            scope.launch {
                busy = true
                error = ""
                output = null
                var pending: Product? = null
                try {
                    fun dimension(text: String, original: Int): Int {
                        if (!resize) return original
                        val n = requireNotNull(text.toDoubleOrNull()) { "Enter a valid width and height." }
                        val pixels = if (percent) n * original / 100 else n
                        require(pixels.isFinite() && pixels >= .5 && pixels <= 8192) {
                            "Output dimensions must be between 1 and 8192 pixels."
                        }
                        return pixels.roundToInt()
                    }
                    val edit = Edit(width = dimension(width, source.width), height = dimension(height, source.height),
                        format = format, quality = quality)
                    withContext(Dispatchers.IO) { pending = vm.studio.encode(source, edit) }
                    output = pending
                    pending = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message ?: "Image export failed."
                } catch (e: OutOfMemoryError) {
                    error = "Choose smaller output dimensions."
                } finally {
                    pending?.file?.delete()
                    busy = false
                }
            }
        }
    } else PrimaryAction(if (resize) "Resize" else "Convert", false) {}
    }
    }
}
