package com.toolex

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.viewmodel.compose.viewModel

val Red = Color(0xffed342a)
val Blue = Color(0xff0757df)
val Gold = Color(0xffffbc08)
private val Cream = Color(0xfffff5f0)
private val Ink = Color(0xff141413)
val sizes = listOf("A4", "A5", "Letter", "Original")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: Workspace = viewModel()
            val dark =
                when (vm.defaults.theme) {
                    "Dark" -> true
                    "Light" -> false
                    else -> isSystemInDarkTheme()
                }
            SideEffect {
                val style =
                    if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.DKGRAY,
                        )
                enableEdgeToEdge(style, style)
            }
            MaterialTheme(
                colorScheme =
                    if (dark)
                        darkColorScheme(
                            background = Color(0xff211f1c),
                            surface = Color(0xff211f1c),
                            primary = Color(0xffff9482),
                            secondary = Color(0xff91c1f2),
                        )
                    else
                        lightColorScheme(
                            background = Cream,
                            surface = Cream,
                            onSurface = Ink,
                            onBackground = Ink,
                            primary = Red,
                            secondary = Blue,
                            surfaceContainerLow = Color(0xfffffaf7),
                            surfaceContainer = Color(0xfff8eae5),
                            outline = Color(0xff77746d),
                        )
            ) {
                Box(Modifier.fillMaxSize()) {
                    App(vm)
                    if (savedInstanceState == null) OpeningArtwork()
                }
            }
        }
    }
}

@Composable
private fun OpeningArtwork() {
    val opacity = remember { Animatable(1f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(450); opacity.animateTo(0f, tween(420)) }
    if (opacity.value <= 0f) return
    Box(Modifier.fillMaxSize().alpha(opacity.value).background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(112.dp)) {
                Box(Modifier.align(Alignment.TopStart).offset(x = 12.dp, y = 8.dp).size(46.dp, 78.dp).clip(RoundedCornerShape(40.dp)).background(Brush.verticalGradient(listOf(Red, Color(0xffb90927)))))
                Box(Modifier.align(Alignment.BottomEnd).offset(x = (-12).dp, y = (-8).dp).size(46.dp, 78.dp).clip(RoundedCornerShape(40.dp)).background(Brush.verticalGradient(listOf(Blue, Gold))))
            }
            Text(buildAnnotatedString { append("Tool"); withStyle(SpanStyle(color = Red)) { append("x") } }, fontWeight = FontWeight.Black, fontSize = 56.sp)
            Text("ALL TOOLS IN ONE", letterSpacing = 3.sp, fontSize = 12.sp)

        }
    }
}

@Composable
private fun App(vm: Workspace) {
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var explain by rememberSaveable { mutableStateOf(false) }
    val folder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null)
                try {
                    vm.storage.connect(uri)
                    vm.connected = true
                    vm.notice = "Toolex folder connected."
                } catch (e: Exception) {
                    vm.notice = e.message ?: "Folder access was denied."
                }
            else vm.notice = "Folder access cancelled. Your export is still available."
        }
    LaunchedEffect(vm.notice) {
        if (vm.notice.isNotBlank()) {
            snackbar.showSnackbar(vm.notice)
            vm.notice = ""
        }
    }
    val roots = listOf("Home", "Tools", "Settings")
    val icons = listOf(Icons.Outlined.Home, Icons.Outlined.GridView, Icons.Outlined.Settings)
    val tab = vm.tab
    val back = { if (tab == 6 && vm.photo != null) vm.clearEditor() else vm.tab = if (tab > 3) vm.toolParent else 0 }
    BackHandler(tab != 0, onBack = back)
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (tab in roots.indices) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(32.dp)), tonalElevation = 3.dp) {
                    roots.forEachIndexed { i, title ->
                        NavigationBarItem(tab == i, { vm.tab = i },
                            { Icon(icons[i], null) }, modifier = Modifier.testTag("nav-$i"), label = { Text(title) }, colors = NavigationBarItemDefaults.colors(indicatorColor = Red, selectedIconColor = Color.White, selectedTextColor = MaterialTheme.colorScheme.onSurface))
                    }
                }
            }
        },
    ) { padding ->
        if (tab == 6) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding)) {
                EditorScreen(vm) { explain = true }
            }
        } else Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            key(tab) {
                val title = when (tab) {
                    0 -> "Toolx"
                    1, 3 -> "Tools"
                    2 -> "Settings"
                    else -> tools.first { it.route == tab }.title
                }
                Column(
                    Modifier.widthIn(max = 660.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(bottom = 24.dp)
                ) {
                    ToolHeader(title, if (tab > 2) back else null)
                    Column(Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val open: (Int) -> Unit = { route ->
                            if (route > 3) vm.toolParent = tab
                            if (route == 6) vm.clearEditor()
                            vm.tab = route
                        }
                        when (tab) {
                            0 -> { PremiumHero(); Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("Explore Tools", fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); TextButton({ open(1) }) { Text("View All →") } }; ToolGrid(homeTools, 3, open, homeStyle = true) }
                            1, 3 -> ToolCatalogue(tab == 3, open)
                            2 -> Settings(vm) { explain = true }
                            5 -> PdfScreen(vm) { explain = true }
                            9, 10 -> ImageUtility(vm, resize = tab == 9) { explain = true }
                            else -> PdfUtility(tab, vm) { explain = true }
                        }
                    }
                }
            }
        }
    }
    if (explain)
        AlertDialog(
            onDismissRequest = { explain = false },
            title = { Text("Connect your export folder") },
            text = {
                Text(
                    "Open Internal storage. Choose Toolex, or create a folder named Toolex there. Tap “Use this folder”. Your images and PDFs stay there after uninstalling."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        explain = false
                        val initial =
                            if (android.os.Build.VERSION.SDK_INT >= 26)
                                DocumentsContract.buildDocumentUri(
                                    "com.android.externalstorage.documents",
                                    "primary:Toolex",
                                )
                            else null
                        try {
                            folder.launch(initial)
                        } catch (e: Exception) {
                            vm.notice = "System folder picker is unavailable."
                        }
                    }
                ) {
                    Text("Choose folder")
                }
            },
            dismissButton = { TextButton(onClick = { explain = false }) { Text("Later") } },
        )
}

private data class Tool(val title: String, val route: Int, val icon: ImageVector, val color: Color, val category: String)

private val tools = listOf(
    Tool("Merge PDF", 8, Icons.Outlined.Layers, Color(0xff7851de), "PDF"),
    Tool("Split PDF", 11, Icons.Outlined.CallSplit, Red, "PDF"),
    Tool("PDF to Images", 7, Icons.Outlined.Collections, Color(0xff9a6400), "PDF"),
    Tool("Images to PDF", 5, Icons.Outlined.Image, Blue, "PDF"),
    Tool("PDF Compressor", 4, Icons.Outlined.FileDownload, Color(0xff158735), "PDF"),
    Tool("Protect PDF", 12, Icons.Outlined.Lock, Color(0xffbd155f), "PDF"),
    Tool("Image Editor", 6, Icons.Outlined.Crop, Blue, "Image"),
    Tool("Image Resize", 9, Icons.Outlined.AspectRatio, Color(0xff7851de), "Image"),
    Tool("Image Converter", 10, Icons.Outlined.Transform, Color(0xff9a6400), "Image"),
    Tool("Settings", 2, Icons.Outlined.Settings, Blue, "More"),
)
private val homeTools = listOf(
    tools[4].copy(color = Red), tools[3],
    Tool("PDF Tools", 3, Icons.Outlined.GridView, Gold, "PDF"),
    tools[6], tools[2].copy(color = Color(0xff7851de)), tools[0].copy(color = Red),
)

@Composable
private fun ToolHeader(title: String, back: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) IconButton(back) { Icon(Icons.Outlined.ArrowBack, "Back") }
        Text(buildAnnotatedString { if (title == "Toolx") { append("Tool"); withStyle(SpanStyle(color = Red)) { append("x") } } else append(title) },
            fontSize = if (title == "Toolx") 36.sp else 28.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.7).sp)
    }
}

@Composable
private fun PremiumHero() {
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    Surface(shape = RoundedCornerShape(28.dp), shadowElevation = 3.dp) {
        Box(Modifier.fillMaxWidth().height(174.dp).background(Brush.linearGradient(listOf(base, Red.copy(alpha = .18f), Gold.copy(alpha = .15f))))) {
            Canvas(Modifier.align(Alignment.BottomEnd).size(128.dp, 140.dp)) {
                drawCircle(Red.copy(alpha = .9f), size.width * .62f, Offset(size.width, size.height * .38f))
                drawCircle(Blue, size.width * .62f, Offset(size.width, size.height * 1.05f))
                drawCircle(Gold, size.width * .26f, Offset(size.width * .36f, size.height))
            }
            Column(Modifier.padding(20.dp).widthIn(max = 210.dp)) {
                Text("All Essential\nTools in\nOne Place", fontSize = 27.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(8.dp))
                Text("Edit · Convert · Compress", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ToolCatalogue(pdfOnly: Boolean, open: (Int) -> Unit) {
    var category by rememberSaveable { mutableStateOf(if (pdfOnly) "PDF" else "All") }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("All", "PDF", "Image", "More").forEach { name ->
            FilterChip(category == name, { category = name }, { Text(name) })
        }
    }
    BoxWithConstraints {
        ToolGrid(tools.filter { category == "All" || it.category == category },
            if (maxWidth >= 350.dp) 3 else 2, open)
    }
}

@Composable
private fun ToolGrid(items: List<Tool>, columns: Int, open: (Int) -> Unit, homeStyle: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { tool ->
                    Surface(onClick = { open(tool.route) }, modifier = Modifier.weight(1f).heightIn(min = 112.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = if (homeStyle) androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.surfaceContainerLow, tool.color, .09f) else MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 2.dp) {
                        Box {
                            Column(
                                Modifier.fillMaxWidth().padding(if (homeStyle) 14.dp else 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                            ) {
                                Surface(
                                    color = Color.Transparent,
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    val tint = when {
                                        homeStyle && tool.color == Gold -> Color(0xff946000)
                                        homeStyle -> tool.color
                                        isSystemInDarkTheme() -> MaterialTheme.colorScheme.onSurface
                                        else -> tool.color
                                    }
                                    Icon(tool.icon, null, Modifier.padding(9.dp).size(24.dp), tint = tint)
                                }
                                Text(tool.title, textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun Entry(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 1.dp) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(icon, null, modifier = Modifier.size(27.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 18.sp)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(19.dp))
        }
    }
    }
}

@Composable
fun Choice(label: String, value: String, items: List<String>, set: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { open = true }) {
                Text(value)
                Icon(Icons.Outlined.ArrowDropDown, null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                items.forEach {
                    DropdownMenuItem(
                        text = { Text(it) },
                        onClick = {
                            open = false
                            set(it)
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun Dial(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    set: (Float) -> Unit,
) {
    Column {
        Text(
            "$label   ${kotlin.math.round(value*100)/100}",
            style = MaterialTheme.typography.labelLarge,
        )
        Slider(value = value.coerceIn(range), onValueChange = set, valueRange = range)
    }
}

@Composable
fun Settings(vm: Workspace, connect: () -> Unit) {
    val d = vm.defaults
    var section by rememberSaveable { mutableStateOf("") }
    fun toggle(value: String) {
        section = if (section == value) "" else value
    }
    Entry("Appearance", d.theme, Icons.Outlined.DarkMode) { toggle("theme") }
    if (section == "theme")
        Choice("Appearance", d.theme, listOf("System", "Light", "Dark")) {
            vm.preferences(d.copy(theme = it))
        }
    Entry("PDF Options", "Default size, quality", Icons.Outlined.Description) { toggle("pdf") }
    if (section == "pdf") {
        Choice("Default page size", d.paper, sizes) { vm.preferences(d.copy(paper = it)) }
        Dial("Default PDF quality", d.pdf.toFloat(), 10f..100f) {
            vm.preferences(d.copy(pdf = it.toInt()))
        }
    }
    Entry("Image Options", "Default format, JPG quality", Icons.Outlined.Image) { toggle("image") }
    if (section == "image") {
        Choice("Default image format", d.format, listOf("JPG", "PNG")) {
            vm.preferences(d.copy(format = it))
        }
        Dial("Default JPG quality", d.jpg.toFloat(), 1f..100f) {
            vm.preferences(d.copy(jpg = it.toInt()))
        }
    }
    Entry(
        "Save location",
        "/storage/emulated/0/Toolex/ · " + if (vm.connected) "Connected" else "Connect folder",
        Icons.Outlined.Folder,
        connect,
    )
    Text("ABOUT", style = MaterialTheme.typography.labelSmall)
    Entry("Privacy", "Offline processing", Icons.Outlined.VerifiedUser) { toggle("privacy") }
    if (section == "privacy")
        Text(
            "All processing happens on your device. No accounts, analytics, ads or network access."
        )
    val c = LocalContext.current
    Text(
        "App version   " +
            remember { c.packageManager.getPackageInfo(c.packageName, 0).versionName },
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
fun PrimaryAction(label: String, enabled: Boolean = true, action: () -> Unit) {
    Button(onClick = action, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Red, contentColor = Color.White)) {
        Text(label, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        Icon(Icons.Outlined.ArrowForward, null)
    }
}

@Composable
fun DocumentAction(busy: Boolean, action: () -> Unit, hasPages: Boolean) {
    PrimaryAction(if (busy) "Generating…" else if (hasPages) "Create PDF" else "Add Images", !busy, action)
}
