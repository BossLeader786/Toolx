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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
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
    val progress = remember { Animatable(0f) }
    val opacity = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1050))
        opacity.animateTo(0f, tween(350))
    }
    if (opacity.value <= 0f) return
    Box(Modifier.fillMaxSize().alpha(opacity.value).background(MaterialTheme.colorScheme.background)) {
        RibbonArt(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.43f))
        Column(Modifier.align(Alignment.Center).offset(y = (-38).dp).scale(.88f + .12f * progress.value), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(128.dp, 118.dp)) {
                Box(Modifier.align(Alignment.CenterStart).offset(x = 15.dp, y = (-16).dp).rotate(42f).size(48.dp, 88.dp).clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(Color(0xffff3548), Color(0xffa90022)))))
                Box(Modifier.align(Alignment.BottomCenter).offset(x = 6.dp).rotate(22f).size(42.dp, 80.dp).clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(Color(0xffffdc8b), Color(0xffc17b19)))))
                Box(Modifier.align(Alignment.BottomEnd).offset(x = (-12).dp).rotate(38f).size(48.dp, 88.dp).clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(Color(0xff2862aa), Color(0xff002451)))))
            }
            Text(buildAnnotatedString { append("Tool"); withStyle(SpanStyle(color = Red)) { append("x") } }, fontWeight = FontWeight.Black, fontSize = 72.sp, letterSpacing = (-4).sp)
            Text("ALL TOOLS IN ONE", letterSpacing = 3.5.sp, fontSize = 12.sp)
        }
        LinearProgressIndicator(progress = { progress.value }, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 78.dp).width(174.dp).height(8.dp).clip(RoundedCornerShape(50)), color = Red, trackColor = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun RibbonArt(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        fun ribbon(y: Float, end: Float, depth: Float): Path = Path().apply {
            moveTo(0f,h*y); cubicTo(w*.35f,h*(y-.45f),w*.60f,h*(y+.35f),w,h*end)
            lineTo(w,h*(end+depth)); cubicTo(w*.65f,h*(y+.55f),w*.20f,h*(y-.12f),0f,h*(y+depth)); close()
        }
        drawPath(ribbon(.32f,.02f,.24f), Brush.linearGradient(listOf(Color(0xffffe5d8),Gold.copy(alpha=.65f))))
        drawPath(ribbon(.43f,.39f,.29f), Brush.linearGradient(listOf(Red,Color(0xffffc6c6),Color.Transparent)))
        drawPath(ribbon(.88f,.45f,.4f), Brush.linearGradient(listOf(Color.Transparent,Color(0xff124f9b))))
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
    val back = { if (tab == 6 && vm.photo != null) vm.clearEditor() else vm.tab = if (tab > 3 && tab != 13) vm.toolParent else 0 }
    BackHandler(tab != 0, onBack = back)
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (tab in roots.indices) {
                Surface(Modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp).fillMaxWidth(), shape = RoundedCornerShape(40.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 6.dp) {
                    Row(Modifier.padding(7.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        roots.forEachIndexed { i, title ->
                            val selected = tab == i
                            val emphasis by animateFloatAsState(if (selected) 1f else 0f, label = "navigation")
                            Column(Modifier.weight(1f).height(62.dp).testTag("nav-$i").clip(RoundedCornerShape(32.dp)).background(Brush.verticalGradient(listOf(Red.copy(alpha = emphasis), Color(0xffbc1029).copy(alpha = emphasis)))).clickable { vm.tab = i }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                val tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                Icon(icons[i], null, Modifier.size(25.dp), tint = tint)
                                Text(title, color = tint, fontSize = 12.sp)
                            }
                        }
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
                    1 -> "Tools"
                    3 -> "PDF Tools"
                    13 -> "Image Tools"
                    2 -> "Settings"
                    else -> tools.first { it.route == tab }.title
                }
                Column(
                    Modifier.widthIn(max = 660.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(bottom = 24.dp)
                ) {
                    ToolHeader(title, if (tab > 2) back else null, if (tab == 0) ({ vm.tab = 1 }) else null, if (tab == 0) ({ vm.tab = 2 }) else null)
                    Column(Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val open: (Int) -> Unit = { route ->
                            if (route > 3) vm.toolParent = tab
                            if (route == 6) vm.clearEditor()
                            vm.tab = route
                        }
                        when (tab) {
                            0 -> { PremiumHero { open(1) }; Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("Explore Tools", fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); TextButton({ open(1) }) { Text("View All →") } }; ToolGrid(homeTools, 3, open, homeStyle = true) }
                            1 -> ToolCatalogue(false, open)
                            3, 13 -> { CategoryHero(tab == 13); ToolGrid(tools.filter { it.category == if (tab == 13) "Image" else "PDF" }, 3, open) }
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
    Tool("Image Tools", 13, Icons.Outlined.Image, Red, "Image"),
    Tool("PDF Tools", 3, Icons.Outlined.Description, Blue, "PDF"),
    tools[4].copy(color = Gold), tools[6].copy(color = Color(0xff7851de)), tools[3], tools[0].copy(color = Gold)
)

@Composable
private fun ToolHeader(title: String, back: (() -> Unit)?, search: (() -> Unit)? = null, settings: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) IconButton(back) { Icon(Icons.Outlined.ArrowBack, "Back") }
        Text(buildAnnotatedString { if (title == "Toolx") { append("Tool"); withStyle(SpanStyle(color = Red)) { append("x") } } else append(title) }, modifier = Modifier.weight(1f),
            fontSize = if (title == "Toolx") 36.sp else 25.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
        if (search != null) IconButton(search) { Icon(Icons.Outlined.Search, "Search tools") }
        if (settings != null) IconButton(settings) { Icon(Icons.Outlined.Settings, "Open settings") }
    }
}

@Composable
private fun PremiumHero(open: () -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), shadowElevation = 5.dp) {
        Box(Modifier.fillMaxWidth().height(190.dp).background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceContainerLow, Red.copy(alpha = .13f))))) {
            Canvas(Modifier.matchParentSize()) {
                val w = size.width; val h = size.height
                val p = Path().apply { moveTo(w*.42f,h); cubicTo(w*.83f,h*.94f,w*.53f,h*.24f,w*.95f,0f); lineTo(w,0f); lineTo(w,h); close() }
                drawPath(p,Brush.linearGradient(listOf(Color(0xffff6573),Color(0xffa6001b))))
                val q = Path().apply { moveTo(w*.55f,h); cubicTo(w*.68f,h*.56f,w*.79f,h*.54f,w,h*.56f); lineTo(w,h); close() }
                drawPath(q,Brush.linearGradient(listOf(Color(0xff3974b8),Color(0xff00244e))))
            }
            Column(Modifier.padding(22.dp).widthIn(max = 220.dp)) {
                Text("All Essential\nTools in\nOne Place", fontSize = 29.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(9.dp))
                Text("Edit · Convert · Compress ·\nCreate · More", fontSize = 13.sp)
            }
            Surface(onClick = open, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).size(46.dp), shape = RoundedCornerShape(50), color = Color.White) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.ArrowForward, "All tools", tint = Ink) } }
        }
    }
}

@Composable
private fun CategoryHero(image: Boolean) {
    Surface(shape = RoundedCornerShape(26.dp), shadowElevation = 4.dp) {
        Box(Modifier.fillMaxWidth().height(166.dp).background(Brush.linearGradient(listOf(Color(0xff325c91),Color(0xff10264c))))) {
            if (image) Image(painterResource(R.drawable.studio_photo), null, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.65f), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xff234775),Color(0xff234775).copy(alpha=.8f),Color.Transparent))))
            Column(Modifier.padding(22.dp)) {
                Icon(if (image) Icons.Outlined.Image else Icons.Outlined.Description, null, tint = Color.White, modifier = Modifier.size(30.dp))
                Spacer(Modifier.height(10.dp))
                Text(if (image) "Image Tools" else "PDF Tools", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(if (image) "Edit · Enhance · Create" else "Merge · Convert · Compress", color = Color.White)
            }
        }
    }
}

@Composable
private fun ToolCatalogue(pdfOnly: Boolean, open: (Int) -> Unit) {
    var category by rememberSaveable { mutableStateOf(if (pdfOnly) "PDF" else "All") }
    var query by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Search tools") }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, shape = RoundedCornerShape(24.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("All", "PDF", "Image", "More").forEach { name ->
            FilterChip(category == name, { category = name }, { Text(name) })
        }
    }
    BoxWithConstraints {
        ToolGrid(tools.filter { (category == "All" || it.category == category) && it.title.contains(query, ignoreCase = true) },
            if (maxWidth >= 350.dp) 3 else 2, open)
    }
}

@Composable
private fun ToolGrid(items: List<Tool>, columns: Int, open: (Int) -> Unit, homeStyle: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { tool ->
                    Surface(onClick = { open(tool.route) }, modifier = Modifier.weight(1f).heightIn(min = 116.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = if (homeStyle) androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.surfaceContainerLow, tool.color, .12f) else MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 4.dp) {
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
                                    Icon(tool.icon, null, Modifier.padding(5.dp).size(32.dp), tint = tint)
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
