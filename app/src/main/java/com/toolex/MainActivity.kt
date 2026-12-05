package com.toolex

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInHorizontally
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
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
val sizes = listOf("Original", "A4", "A3", "Letter", "A5")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: Workspace = viewModel()
            val prefs = remember { getSharedPreferences("appearance", MODE_PRIVATE) }
            var appearance by remember { mutableStateOf(prefs.getString("theme", "Light") ?: "Light") }
            val dark = appearance == "Dark" || (appearance == "System default" && isSystemInDarkTheme())
            LaunchedEffect(dark) {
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
                            background = Color(0xff191817),
                            surface = Color(0xff191817),
                            onSurface = Color(0xfff4efeb),
                            onBackground = Color(0xfff4efeb),
                            surfaceContainerLow = Color(0xff242220),
                            surfaceContainer = Color(0xff302623),
                            primary = Color(0xffff766c),
                            secondary = Color(0xff91b7f5),
                            outline = Color(0xffb6aaa3),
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
                    var ready by rememberSaveable { mutableStateOf(savedInstanceState != null) }
                    var showOpening by rememberSaveable { mutableStateOf(!ready) }
                    if (ready) App(vm, appearance) { appearance = it; prefs.edit().putString("theme", it).apply() }
                    if (showOpening) OpeningArtwork(
                        onHome = { ready = true },
                        onFinished = { showOpening = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun OpeningArtwork(onHome: () -> Unit, onFinished: () -> Unit) {
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        clock.animateTo(1.55f, tween(1550, easing = LinearEasing))
        onHome()
        clock.animateTo(1.95f, tween(400, easing = LinearEasing))
        onFinished()
    }
    fun phase(start: Float, duration: Float): Float =
        FastOutSlowInEasing.transform(((clock.value - start) / duration).coerceIn(0f, 1f))
    fun mix(a: Float, b: Float, p: Float) = a + (b - a) * p
    val palette = remember { listOf(Color(0xffe82340), Color(0xffe5ac52), Color(0xff17477f)) }
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer {
        alpha = 1f - phase(1.55f, .4f)
    }.background(MaterialTheme.colorScheme.background)) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.width / 530f
            for (i in 0..2) {
                val p = phase(.1f + i * .09f, .9f)
                val q = phase(.45f + i * .06f, .85f)
                val x = mix(175f + i * 90f, listOf(210f,272f,318f)[i], q) * unit
                val y = size.height * .38f + (mix(390f, listOf(320f,390f,352f)[i], q) - 355f + 12f * (1f-p)) * unit
                val w = mix(56f, listOf(96f,84f,96f)[i], q) * unit
                val h = mix(56f, listOf(176f,160f,176f)[i], q) * unit
                rotate(listOf(42f,22f,38f)[i] * q, Offset(x,y)) {
                    drawRoundRect(palette[i], Offset(x-w/2,y-h/2), Size(w,h), CornerRadius(w/2), alpha = p)
                }
            }
        }
        Column(Modifier.align(Alignment.TopCenter)
            .offset(y = maxHeight * .48f)
            .graphicsLayer { alpha = phase(.7f,.65f) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(buildAnnotatedString { append("Tool"); withStyle(SpanStyle(color = Red)) { append("x") } },
                fontWeight = FontWeight.Black, fontSize = 72.sp, letterSpacing = (-2).sp)
            Text("ALL TOOLS IN ONE", letterSpacing = 3.sp, fontSize = 12.sp)
        }
    }
}

@Composable
private fun App(vm: Workspace, appearance: String, setAppearance: (String) -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    var explain by rememberSaveable { mutableStateOf(false) }
    val folder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null)
                try {
                    vm.storage.connect(uri)
                    vm.connected = true
                    vm.notice = "Toolx folder connected."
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
    var previousTab by remember { mutableIntStateOf(tab) }
    val from = remember(tab) { previousTab }
    SideEffect { previousTab = tab }
    val toolTransition = from > 2 || tab > 2
    val returning = from > 2 && (tab <= 2 || tab == vm.toolParent)
    val back = { if (tab == 5) vm.clearPdfWorkspace(); if (tab == 6 && vm.photo != null) vm.clearEditor() else vm.tab = if (tab > 3 && tab != 13) vm.toolParent else 0 }
    BackHandler(tab != 0, onBack = back)
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (tab in roots.indices) {
                Surface(Modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp).fillMaxWidth(), shape = RoundedCornerShape(40.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 6.dp) {
                    Row(Modifier.padding(7.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        roots.forEachIndexed { i, title ->
                            val selected = tab == i
                            val emphasis by animateFloatAsState(if (selected) 1f else 0f, tween(220, easing = FastOutSlowInEasing), label = "navigation")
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
        val entrance = remember(tab) { Animatable(if (from == tab) 1f else 0f) }
        LaunchedEffect(tab) {
            entrance.animateTo(1f, tween(if (toolTransition) 310 else 180, easing = FastOutSlowInEasing))
        }
        // Root transitions keep the old root visible; utility workspaces remain single-instance.
        if (tab <= 2) {
            AnimatedContent(targetState = tab, transitionSpec = {
                slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { if (targetState > initialState) it else -it } togetherWith ExitTransition.None
            }, label = "root reveal") { root ->
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    ToolHeader(roots[root].let { if (root == 0) "Toolx" else it }, null, if (root == 0) ({ vm.tab = 1 }) else null, null)
                    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val open: (Int) -> Unit = { route -> if (route > 3) vm.toolParent = root; if (route == 5) vm.clearPdfWorkspace(); if (route == 6) vm.clearEditor(); vm.tab = route }
                        when (root) {
                            0 -> { PremiumHero { open(1) }; Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text("Explore Tools", fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)) }; ToolGrid(homeTools, 3, open, homeStyle = true) }
                            1 -> ToolCatalogue(false, open)
                            2 -> Settings(vm, appearance, setAppearance) { explain = true }
                        }
                    }
                }
            }
        } else Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = entrance.value
            translationX = if (toolTransition) (if (returning) -1f else 1f) * 24.dp.toPx() * (1f - entrance.value) else 0f
        }) {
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
                        .then(if (tab in 4..12) Modifier.fillMaxHeight() else Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp))
                ) {
                    ToolHeader(title, if (tab > 2) back else null, if (tab == 0) ({ vm.tab = 1 }) else null, null)
                    Column(Modifier.padding(horizontal = 20.dp).then(if (tab in 4..12) Modifier.weight(1f) else Modifier),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val open: (Int) -> Unit = { route ->
                            if (route > 3) vm.toolParent = tab
                            if (route == 5) vm.clearPdfWorkspace(); if (route == 6) vm.clearEditor()
                            vm.tab = route
                        }
                        when (tab) {
                            0 -> { PremiumHero { open(1) }; Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text("Explore Tools", fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)) }; ToolGrid(homeTools, 3, open, homeStyle = true) }
                            1 -> ToolCatalogue(false, open)
                            3, 13 -> { CategoryHero(tab == 13); ToolGrid(tools.filter { it.category == if (tab == 13) "Image" else "PDF" }, 3, open) }
                            2 -> Settings(vm, appearance, setAppearance) { explain = true }
                            5 -> PdfScreen(vm) { explain = true }
                            9, 10 -> ImageUtility(vm, resize = tab == 9) { explain = true }
                            else -> PdfUtility(tab, vm) { explain = true }
                        }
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
                    "Open Internal storage. Choose Toolx, or create a folder named Toolx there. Tap “Use this folder”. Your images and PDFs stay there after uninstalling."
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
                                    "primary:Toolx",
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
    Tool("Unlock PDF", 14, Icons.Outlined.LockOpen, Color(0xffbd155f), "PDF"),
    Tool("Image Editor", 6, Icons.Outlined.Crop, Blue, "Image"),
    Tool("Image Resize", 9, Icons.Outlined.AspectRatio, Color(0xff7851de), "Image"),
    Tool("PNG ↔ JPG", 10, Icons.Outlined.Transform, Color(0xff9a6400), "Image"),
)
private val homeTools = listOf(
    tools[3], tools[4].copy(color = Gold), tools[0].copy(color = Gold),
    Tool("Image Tools", 13, Icons.Outlined.Image, Red, "Image"),
    Tool("PDF Tools", 3, Icons.Outlined.Description, Blue, "PDF"),
    tools[6].copy(color = Color(0xff7851de))
)

@Composable
private fun ToolHeader(title: String, back: (() -> Unit)?, search: (() -> Unit)? = null, settings: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) IconButton(back) { Icon(Icons.Outlined.ArrowBack, "Back") }
        Text(buildAnnotatedString { if (title == "Toolx") { append("Tool"); withStyle(SpanStyle(color = Red)) { append("x") } } else append(title) }, modifier = Modifier.weight(1f),
            fontSize = if (title == "Toolx") 36.sp else if (back != null) 20.sp else 25.sp, fontWeight = if (back != null) FontWeight.Bold else FontWeight.Black, letterSpacing = if (back != null) 0.sp else (-1).sp)
        if (search != null) IconButton(search) { Icon(Icons.Outlined.Search, "Search tools") }
        if (settings != null) IconButton(settings) { Icon(Icons.Outlined.Settings, "Open settings") }
    }
}

@Composable
private fun PremiumHero(open: () -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), shadowElevation = 5.dp) {
        Box(Modifier.fillMaxWidth().height(190.dp).background(Brush.linearGradient(if (MaterialTheme.colorScheme.background == Color(0xff191817)) listOf(Color(0xff302623), Color(0xff42292b)) else listOf(MaterialTheme.colorScheme.surfaceContainerLow, Red.copy(alpha = .13f))))) {
            Canvas(Modifier.matchParentSize()) {
                val w = size.width; val h = size.height
                val p = Path().apply { moveTo(w*.42f,h); cubicTo(w*.83f,h*.94f,w*.53f,h*.24f,w*.95f,0f); lineTo(w,0f); lineTo(w,h); close() }
                drawPath(p,Brush.linearGradient(listOf(Color(0xffff6573),Color(0xffa6001b))))
                val q = Path().apply { moveTo(w*.55f,h); cubicTo(w*.68f,h*.56f,w*.79f,h*.54f,w,h*.56f); lineTo(w,h); close() }
                drawPath(q,Brush.linearGradient(listOf(Color(0xff3974b8),Color(0xff00244e))))
            }
            Column(Modifier.padding(22.dp).widthIn(max = 250.dp)) {
                FitLabel("All Essential\nTools in\nOne Place", 29, 3, FontWeight.Black, TextAlign.Start)
                Spacer(Modifier.height(9.dp))
                FitLabel("Edit · Convert · Compress ·\nCreate · More", 13, 2, FontWeight.Normal, TextAlign.Start)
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
        listOf("All", "PDF", "Image").forEach { name ->
            FilterChip(category == name, { category = name }, { Text(name) })
        }
    }
    BoxWithConstraints {
        ToolGrid(tools.filter { (category == "All" || it.category == category) && it.title.contains(query, ignoreCase = true) },
            3, open)
    }
}

@Composable
private fun ToolGrid(items: List<Tool>, columns: Int, open: (Int) -> Unit, homeStyle: Boolean = false) {
    BoxWithConstraints {
    val count = if (maxWidth < 260.dp) 2 else columns
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.chunked(count).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { tool ->
                    Surface(onClick = { open(tool.route) }, modifier = Modifier.weight(1f).height(116.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = if (homeStyle && MaterialTheme.colorScheme.background == Color(0xff191817)) when (tool.color) {
                            Blue -> Color(0xff232e40)
                            Gold -> Color(0xff352d21)
                            Red -> Color(0xff392725)
                            else -> Color(0xff30283d)
                        } else if (homeStyle) androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.surfaceContainerLow, tool.color, .12f) else MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 4.dp) {
                        Box {
                            Column(
                                Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                            ) {
                                Surface(
                                    color = Color.Transparent,
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    val tint = when {
                                        homeStyle && MaterialTheme.colorScheme.background == Color(0xff191817) -> when (tool.color) {
                                            Blue -> Color(0xff91b7f5)
                                            Gold -> Color(0xffe9bd72)
                                            Red -> Color(0xffff766c)
                                            else -> Color(0xffc1a7f5)
                                        }
                                        homeStyle && tool.color == Gold -> Color(0xff946000)
                                        homeStyle -> tool.color
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    Icon(tool.icon, null, Modifier.padding(5.dp).size(32.dp), tint = tint)
                                }
                                FitLabel(tool.title, 14, 2, FontWeight.Bold)
                            }
                        }
                    }
                }
                repeat(count - row.size) { Spacer(Modifier.weight(1f)) }
            }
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
fun Settings(vm: Workspace, appearance: String, setAppearance: (String) -> Unit, connect: () -> Unit) {
    val c = LocalContext.current
    Choice("Appearance", appearance, listOf("Light", "Dark", "System default"), setAppearance)
    Text(
        "App version   " +
            remember { c.packageManager.getPackageInfo(c.packageName, 0).versionName },
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
fun PrimaryAction(label: String, enabled: Boolean = true, action: () -> Unit) {
    Button(onClick = action, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
        shape = RoundedCornerShape(40.dp), contentPadding = PaddingValues(horizontal = 22.dp, vertical = 17.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Red, contentColor = Color.White)) {
        Text(label, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Icon(if (label.startsWith("Save")) Icons.Outlined.FileDownload else Icons.Outlined.ArrowForward, null)
    }
}

@Composable
fun DocumentAction(busy: Boolean, action: () -> Unit, hasPages: Boolean) {
    PrimaryAction(if (busy) "Generating…" else if (hasPages) "Create PDF" else "Add Images", !busy, action)
}

@Composable
fun FileSelectionArea(label: String, subtitle: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().height(200.dp).clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        Icon(icon, null, Modifier.size(45.dp), tint = Red)
        Text(label, color = Red, fontSize = 16.sp)
        Text(subtitle, color = Color(0xff81736e), fontSize = 12.sp)
    }
}

@Composable
fun ConfigurationCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = Color(0xfffcf8f5),
        border = BorderStroke(1.dp, Color(0xffeee4de))) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun ToolSegments(options: List<String>, selected: String, enabled: Boolean = true, choose: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xfff0e8e4)).padding(3.dp)) {
        options.forEach { option ->
            Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                .background(if (option == selected) Color(0xffe6dcf6) else Color.Transparent)
                .clickable(enabled = enabled) { choose(option) }.padding(vertical = 11.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center) { FitLabel(option, 12) }
        }
    }
}

@Composable
fun ToolInfo(message: String) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }, Modifier.size(28.dp)) {
            Icon(Icons.Outlined.Info, "Information", Modifier.size(18.dp), tint = Color(0xff81736e))
        }
        DropdownMenu(open, { open = false }) { Text(message, Modifier.widthIn(max = 240.dp).padding(14.dp), fontSize = 12.sp) }
    }
}

@Composable
fun FitLabel(value: String, preferred: Int, lines: Int = 1, weight: FontWeight = FontWeight.Normal, alignment: TextAlign = TextAlign.Center) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints {
        val width = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val style = MaterialTheme.typography.bodyMedium
        val font = remember(value, width, density, style, preferred, lines, weight) {
            (preferred downTo 8).firstOrNull { n ->
                val candidate = style.copy(fontSize = n.sp, lineHeight = (n * 1.15f).sp, fontWeight = weight)
                val result = measurer.measure(value, style = candidate, maxLines = lines, constraints = Constraints(maxWidth = width))
                !result.hasVisualOverflow && value.split(Regex("\\s+")).all { word ->
                    measurer.measure(word, style = candidate, softWrap = false).size.width <= width
                }
            } ?: 8
        }
        Text(value, fontSize = font.sp, lineHeight = (font * 1.15f).sp, fontWeight = weight, textAlign = alignment, maxLines = lines)
    }
}
