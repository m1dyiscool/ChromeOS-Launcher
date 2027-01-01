@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package dev.magic.launcher.feature

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import dev.magic.launcher.core.data.LayoutRepository
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.activity.compose.BackHandler
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import dev.magic.launcher.core.data.AppModel
import dev.magic.launcher.core.model.*
import dev.magic.launcher.core.theme.*

@Composable
fun HomeScreen(apps: List<AppModel>, config: LauncherConfig, tokens: MagicTokens, dockPackages: List<String>, layout: LayoutRepository, update: (LauncherConfig) -> Unit,
               pickWidget: (Int) -> Unit, drawer: Boolean, setDrawer: (Boolean) -> Unit, needsRole: Boolean, home: Int, askRole: () -> Unit, launch: (AppKey) -> Unit) {
    val dock = (config.dock.pinned.mapNotNull { id -> apps.find { it.key.packageName + "/" + it.key.activity == id } } + dockPackages.mapNotNull { p -> apps.find { it.key.packageName == p } } + apps).distinct().take(config.dock.slots)
    val items by layout.items.collectAsState()
    val byKey = remember(apps) { apps.associateBy { it.key } }
    LaunchedEffect(apps, config.grid, config.drawer.homeApps, config.dock.pinned) {
        if (apps.isEmpty()) return@LaunchedEffect
        layout.showApps(config.drawer.homeApps)
        layout.sync(apps.map { it.key }, (if (config.drawer.homeApps) dock else apps).map { it.key }, config.grid)
    }
    val count = maxOf(config.pager.pageCount, (items.maxOfOrNull { it.page } ?: 0) + 1)
    val pager = rememberPagerState { count }
    var folderId by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val folder = items.find { it.id == folderId }
    var searching by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    fun act(trigger: GestureTrigger) {
        when (config.gestures[trigger]?.type) {
            ActionType.DRAWER -> setDrawer(true)
            ActionType.SEARCH -> searching = true
            ActionType.SETTINGS -> settings = true
            ActionType.QUICK_SETTINGS -> quick = true
            ActionType.NOTIFICATIONS -> runCatching {
                @android.annotation.SuppressLint("WrongConstant")
                val bar = context.getSystemService("statusbar")
                Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(bar)
            }
            else -> {}
        }
    }
    val gesture by rememberUpdatedState(::act)
    LaunchedEffect(home) {
        if (home > 0) {
            if (searching || settings || quick || folderId != null) { searching = false; settings = false; quick = false; folderId = null }
            else gesture(GestureTrigger.HOME)
        }
    }
    var editing by remember { mutableStateOf<AppKey?>(null) }
    var selected by remember { mutableStateOf<Pair<String, Rect>?>(null) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().layerBlur(config.glass, drawer || folder != null).safeDrawingPadding()
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = {
                    if (total < -80) gesture(GestureTrigger.SWIPE_UP) else if (total > 80) gesture(GestureTrigger.SWIPE_DOWN)
                }) { _, dy -> total += dy }
            }) {
            if (needsRole) BasicText("Сделать лаунчером по умолчанию",
                Modifier.align(Alignment.CenterHorizontally).glass(tokens, CircleShape, config.glass.strokeWidth).clickable(onClick = askRole).padding(16.dp, 10.dp),
                style = TextStyle(tokens.text, 13.sp))
            HorizontalPager(pager, Modifier.weight(1f).pointerInput(Unit) { detectTapGestures(onLongPress = { if (selected == null) menu = true }, onDoubleTap = { gesture(GestureTrigger.DOUBLE_TAP) }) }) { page ->
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val o = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                    val far = kotlin.math.abs(o)
                    val pivot = TransformOrigin(if (o < 0) 0f else 1f, .5f)
                    when (config.pager.effect) {
                        PageEffect.DEFAULT -> {}
                        PageEffect.DEPTH -> if (o < 0) { translationX = o * size.width; alpha = 1 - far; scaleX = 1 - far * .25f; scaleY = scaleX }
                        PageEffect.STACK -> if (o < 0) { translationX = o * size.width; alpha = 1 - far }
                        PageEffect.CUBE_OUT -> { transformOrigin = pivot; rotationY = -90f * o }
                        PageEffect.CUBE_IN -> { transformOrigin = pivot; rotationY = 90f * o }
                        PageEffect.PARALLAX_CARD -> { translationX = o * size.width * .2f; scaleX = 1 - far * .12f; scaleY = scaleX }
                        PageEffect.ACCORDION -> { transformOrigin = pivot; scaleX = 1 - far }
                    }
                }) { WorkspacePage(page, items, byKey, config, tokens, layout, launch, { folderId = it }) { item, rect -> menu = false; selected = item.id to rect } }
            }
            Row(Modifier.align(Alignment.CenterHorizontally).padding(8.dp), Arrangement.spacedBy(6.dp)) {
                repeat(count) { i ->
                    val size = config.indicator.dotSize
                    Box(Modifier.size(if (i == pager.currentPage) (size * 3).dp else size.dp, size.dp).clip(CircleShape)
                        .background(tokens.text.copy(alpha = if (i == pager.currentPage) 1f else .4f)))
                }
            }
            BasicText("Поиск", Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)
                .glass(tokens, CircleShape, config.glass.strokeWidth).clickable { searching = true }.padding(22.dp, 7.dp), style = TextStyle(tokens.text, 12.sp))
            if (config.dock.enabled) Row(Modifier.padding(config.dock.sidePadding.dp, 0.dp).padding(bottom = config.dock.bottomPadding.dp)
                .fillMaxWidth().height(config.dock.height.dp).glass(tokens, RoundedCornerShape(config.dock.radius.dp), config.glass.strokeWidth),
                Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                dock.forEach { AppIcon(it, config, tokens, config.labels.inDock, launch) }
            }
        }
        if (folder != null && !drawer) ExpandedFolder(folder, items, byKey, config, tokens, layout, launch) { folderId = null }
        val chosen = items.find { it.id == selected?.first }
        if (chosen != null) ItemMenu(chosen, selected!!.second, tokens, config, { selected = null }, { folderId = chosen.id }, { changed ->
            val rest = items.filter { it.id != chosen.id }
            if (changed == null) layout.save(rest)
            else if (changed.id != chosen.id || changed.page != chosen.page) layout.save(
                (if (changed.id != chosen.id) items else rest) + layout.place(if (changed.id != chosen.id) items else rest, changed, changed.page, config.grid))
            else if (layout.free(rest, changed, config.grid)) layout.save(rest + changed)
            else android.widget.Toast.makeText(context, "Здесь не хватает места", android.widget.Toast.LENGTH_SHORT).show()
        }, update, apps.find { it.key == chosen.app }) { editing = it }
        if (menu) HomeMenu(tokens, config, count, update, { kind ->
            val stack = if (kind == "stack") listOf("clock", "media", "hub") else emptyList()
            val widget = WorkspaceItem("w:" + System.currentTimeMillis(), if (stack.isEmpty()) ItemType.WIDGET else ItemType.SMART_STACK, 0, 0, 0,
                spanX = minOf(4, config.grid.columns), spanY = 2, shortcutId = kind, stack = stack)
            layout.save(items + layout.place(items, widget, pager.currentPage, config.grid))
            menu = false
        }, { pickWidget(pager.currentPage) }, { menu = false; settings = true }) { menu = false }
        val a = config.animation
        val motion: FiniteAnimationSpec<IntOffset> = if (a.speed == 0f) snap() else spring(a.damping, a.stiffness / (a.speed * a.speed))
        AnimatedVisibility(drawer, enter = slideInVertically(motion) { it } + fadeIn(), exit = slideOutVertically(motion) { it } + fadeOut()) {
            Drawer(apps, config, tokens, update, launch) { setDrawer(false) }
        }
    }
}

@Composable
private fun Drawer(apps: List<AppModel>, config: LauncherConfig, tokens: MagicTokens, update: (LauncherConfig) -> Unit, launch: (AppKey) -> Unit, close: () -> Unit) {
    val dismiss by rememberUpdatedState(close)
    val pull = remember {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                pulled = if (available.y > 0 && source == NestedScrollSource.UserInput) pulled + available.y else 0f
                if (pulled > 160f) { pulled = 0f; dismiss() }
                return Offset.Zero
            }
        }
    }
    var query by remember { mutableStateOf("") }
    val shown = remember(apps, query) { apps.filter { it.label.contains(query, true) || it.key.packageName.contains(query, true) } }
    Column(Modifier.fillMaxSize().nestedScroll(pull).background(tokens.glass).background(tokens.glass).safeDrawingPadding().padding(config.grid.paddingH.dp)) {
        Box(Modifier.fillMaxWidth().glass(tokens, CircleShape, config.glass.strokeWidth).padding(20.dp, 14.dp)) {
            if (query.isEmpty()) BasicText("Поиск", style = TextStyle(tokens.text.copy(alpha = .6f), 15.sp))
            BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(tokens.text, 15.sp), cursorBrush = SolidColor(tokens.accent))
        }
        var category by remember { mutableStateOf<String?>(null) }
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
            Chip("Все", tokens, !config.drawer.folders) { update(config.copy(drawer = config.drawer.copy(folders = false))) }
            Chip("Папки", tokens, config.drawer.folders) { update(config.copy(drawer = config.drawer.copy(folders = true))); category = null }
        }
        if (config.drawer.folders && query.isEmpty()) {
            BackHandler(category != null) { category = null }
            val groups = remember(apps) { apps.groupBy { it.category }.toList().sortedByDescending { it.second.size } }
            val open = groups.find { it.first == category }
            if (open == null) LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(groups, key = { it.first }) { (name, list) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(Modifier.fillMaxWidth().aspectRatio(1f).glass(tokens, RoundedCornerShape(config.folders.radius.dp), config.folders.strokeWidth)
                            .clickable { category = name }.padding(12.dp), Arrangement.SpaceEvenly) {
                            list.take(4).chunked(2).forEach { pair ->
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                                    pair.forEach { AppImage(it, config.icons, Modifier.size(52.dp).clickable { launch(it.key) }) }
                                }
                            }
                        }
                        BasicText("$name · ${list.size}", Modifier.padding(top = 4.dp), style = TextStyle(tokens.text, 13.sp))
                    }
                }
            } else {
                Chip("‹ " + open.first, tokens) { category = null }
                LazyVerticalGrid(GridCells.Fixed(config.drawer.columns), Modifier.fillMaxSize().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(open.second) { Box(contentAlignment = Alignment.Center) { AppIcon(it, config, tokens, true, launch) } }
                }
            }
            return@Column
        }
        val state = rememberLazyGridState()
        val scope = rememberCoroutineScope()
        val haptic = LocalHapticFeedback.current
        var active by remember { mutableStateOf(-1) }
        val letters = shown.map { (it.label.firstOrNull()?.uppercaseChar() ?: '#') }.distinct()
        Row(Modifier.fillMaxSize()) {
            LazyVerticalGrid(GridCells.Fixed(config.drawer.columns), Modifier.weight(1f).padding(top = 16.dp), state, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(shown, key = { it.key.packageName + it.key.activity }) { Box(contentAlignment = Alignment.Center) { AppIcon(it, config, tokens, true, launch) } }
            }
            if (config.drawer.alphabetScroller && letters.isNotEmpty()) Column(Modifier.width(22.dp).fillMaxHeight()
                .pointerInput(letters) {
                    fun pick(y: Float) {
                        val i = (y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                        if (i == active) return
                        active = i
                        if (config.drawer.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch { state.scrollToItem(shown.indexOfFirst { (it.label.firstOrNull()?.uppercaseChar() ?: '#') == letters[i] }) }
                    }
                    detectVerticalDragGestures(onDragStart = { pick(it.y) }, onDragEnd = { active = -1 }, onDragCancel = { active = -1 }) { c, _ -> pick(c.position.y) }
                }) {
                letters.forEachIndexed { i, letter ->
                    Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                        BasicText(letter.toString(), style = TextStyle(if (i == active) tokens.accent else tokens.text, if (i == active) 18.sp else 10.sp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIcon(app: AppModel, config: LauncherConfig, tokens: MagicTokens, label: Boolean, launch: (AppKey) -> Unit) {
    Column(Modifier.clickable { launch(app.key) }, horizontalAlignment = Alignment.CenterHorizontally) {
        AppImage(app, config.icons, Modifier.size(config.icons.size.dp))
        if (label) BasicText(app.label, Modifier.padding(top = 4.dp), maxLines = config.labels.maxLines, overflow = TextOverflow.Ellipsis,
            style = TextStyle(tokens.text, config.labels.size.sp, FontWeight(config.labels.weight), textAlign = TextAlign.Center,
                shadow = if (config.labels.shadow) Shadow(Color.Black.copy(alpha = .5f), blurRadius = 6f) else null))
    }
}
