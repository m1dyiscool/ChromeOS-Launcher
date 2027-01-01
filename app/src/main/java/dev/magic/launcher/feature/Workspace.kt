package dev.magic.launcher.feature

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import dev.magic.launcher.core.data.*
import dev.magic.launcher.core.model.*
import dev.magic.launcher.core.theme.*
import kotlin.math.roundToInt

@Composable
fun WorkspacePage(page: Int, items: List<WorkspaceItem>, apps: Map<AppKey, AppModel>, config: LauncherConfig, tokens: MagicTokens,
                  layout: LayoutRepository, launch: (AppKey) -> Unit, openFolder: (String) -> Unit, menu: (WorkspaceItem, Rect) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(config.grid.paddingH.dp, config.grid.paddingV.dp)) {
        val w = maxWidth / config.grid.columns
        val h = maxHeight / config.grid.rows
        items.filter { it.page == page }.forEach { item ->
            key(item.id) {
                val current by rememberUpdatedState(item)
                val all by rememberUpdatedState(items)
                val tap by rememberUpdatedState<(Offset, IntSize) -> Unit> { at, size ->
                    val folder = current.folder
                    if (folder == null) current.app?.let(launch)
                    else if (folder.size == FolderSize.SMALL) openFolder(current.id)
                    else {
                        val columns = if (folder.size == FolderSize.LARGE_2X2) 3 else 4
                        val rows = if (folder.size == FolderSize.LARGE_2X2) 3 else 1
                        val slot = (at.y * rows / size.height).toInt().coerceIn(0, rows - 1) * columns + (at.x * columns / size.width).toInt().coerceIn(0, columns - 1)
                        if (slot < columns * rows - 1 && slot < folder.apps.size) launch(folder.apps[slot]) else openFolder(current.id)
                    }
                }
                var drag by remember { mutableStateOf<Offset?>(null) }
                var bounds by remember { mutableStateOf(Rect.Zero) }
                val haptic = LocalHapticFeedback.current
                Box(Modifier.offset(w * item.column, h * item.row).size(w * item.spanX, h * item.spanY)
                    .onGloballyPositioned { bounds = it.boundsInRoot() }
                    .zIndex(if (drag != null) 1f else 0f)
                    .graphicsLayer {
                        drag?.let { translationX = it.x; translationY = it.y; scaleX = 1.08f; scaleY = 1.08f }
                    }
                    .pointerInput(item.id, w, h) {
                        awaitEachGesture {
                            // App widgets consume touches themselves, so watch them first and ignore consumption.
                            val widget = current.widgetId != null
                            val pass = if (widget) PointerEventPass.Initial else PointerEventPass.Main
                            val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
                            if (!widget) { if (down.isConsumed) return@awaitEachGesture else down.consume() }
                            val quick = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val change = awaitPointerEvent(pass).changes.find { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (!widget && !change.isConsumed) { change.consume(); tap(change.position, size) }
                                        break
                                    }
                                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                                }
                                true
                            }
                            if (quick != null) return@awaitEachGesture
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            drag = Offset.Zero
                            var done = false
                            while (true) {
                                val change = awaitPointerEvent(pass).changes.find { it.id == down.id } ?: break
                                if (!change.pressed) { change.consume(); done = true; break }
                                drag = drag!! + change.positionChange()
                                change.consume()
                            }
                            val moved = drag!!
                            drag = null
                            if (!done) return@awaitEachGesture
                            val source = current
                            if (moved.getDistance() < viewConfiguration.touchSlop) {
                                menu(source, bounds)
                                return@awaitEachGesture
                            }
                            val x = source.column + (moved.x / w.toPx()).roundToInt()
                            val y = source.row + (moved.y / h.toPx()).roundToInt()
                            val rest = all.filter { it.id != source.id }
                            val pointerColumn = source.column + down.position.x / w.toPx() + moved.x / w.toPx()
                            if (pointerColumn < .15f && page > 0) layout.save(rest + layout.place(rest, source, page - 1, config.grid))
                            else if (pointerColumn > config.grid.columns - .15f) layout.save(rest + layout.place(rest, source, page + 1, config.grid))
                            else {
                                val target = rest.find { it.page == page && x in it.column until it.column + it.spanX && y in it.row until it.row + it.spanY }
                                val app = source.app
                                val moveTo = source.copy(column = x, row = y)
                                if (target != null && app != null && (target.type == ItemType.APP || target.type == ItemType.FOLDER)) {
                                    val folder = target.folder ?: FolderModel("Папка", apps = listOfNotNull(target.app))
                                    val merged = target.copy(id = if (target.folder == null) "folder:" + System.currentTimeMillis() else target.id,
                                        type = ItemType.FOLDER, app = null, folder = folder.copy(apps = folder.apps + app))
                                    layout.save(rest.filter { it.id != target.id } + merged)
                                } else if (layout.free(rest, moveTo, config.grid)) layout.save(rest + moveTo)
                            }
                        }
                    }, Alignment.Center) {
                    val folder = item.folder
                    if (folder == null && item.app == null) WidgetContent(item, config, tokens)
                    else if (folder == null) item.app?.let { apps[it] }?.let { Cell(it.label, config, tokens) { Icon(it, config, config.icons.size.dp) } }
                    else if (folder != null) FolderCard(folder, apps, config, tokens)
                }
            }
        }
    }
}

@Composable
private fun Icon(app: AppModel, config: LauncherConfig, size: Dp) =
    AppImage(app, config.icons, Modifier.size(size))

@Composable
private fun Cell(label: String, config: LauncherConfig, tokens: MagicTokens, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        content()
        if (config.labels.onHome) BasicText(label, Modifier.padding(top = 4.dp), maxLines = 1, style = TextStyle(tokens.text, config.labels.size.sp))
    }
}

@Composable
private fun FolderCard(folder: FolderModel, apps: Map<AppKey, AppModel>, config: LauncherConfig, tokens: MagicTokens) {
    val shape = RoundedCornerShape(config.folders.radius.dp)
    val models = folder.apps.mapNotNull { apps[it] }
    if (folder.size == FolderSize.SMALL) Cell(folder.title, config, tokens) {
        Box(Modifier.size(config.icons.size.dp).glass(tokens, RoundedCornerShape(30), config.folders.strokeWidth), Alignment.Center) {
            Mini(models.take(4), config)
        }
    } else {
        val columns = if (folder.size == FolderSize.LARGE_2X2) 3 else 4
        val rows = if (folder.size == FolderSize.LARGE_2X2) 3 else 1
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(4.dp).glass(tokens, shape, config.folders.strokeWidth)) {
            repeat(rows) { row ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    repeat(columns) { column ->
                        val slot = row * columns + column
                        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
                            val size = minOf(maxWidth, maxHeight) * .82f
                            if (slot == columns * rows - 1) Box(Modifier.size(size), Alignment.Center) { Mini(models.drop(slot).take(4), config) }
                            else models.getOrNull(slot)?.let { Icon(it, config, size) }
                        }
                    }
                }
            }
            }
            if (config.labels.onHome) BasicText(folder.title, maxLines = 1, style = TextStyle(tokens.text, config.labels.size.sp))
        }
    }
}

@Composable
private fun Mini(models: List<AppModel>, config: LauncherConfig) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        models.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { row.forEach { Icon(it, config, (config.icons.size * .34f).dp) } }
        }
    }
}

@Composable
fun ExpandedFolder(item: WorkspaceItem, items: List<WorkspaceItem>, apps: Map<AppKey, AppModel>, config: LauncherConfig, tokens: MagicTokens,
                   layout: LayoutRepository, launch: (AppKey) -> Unit, close: () -> Unit) {
    val folder = item.folder ?: return
    val rest = items.filter { it.id != item.id }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).pointerInput(Unit) { detectTapGestures { close() } }, Alignment.Center) {
        Column(Modifier.padding(28.dp).fillMaxWidth().glass(tokens, RoundedCornerShape(config.folders.radius.dp), config.folders.strokeWidth)
            .pointerInput(Unit) { detectTapGestures {} }.padding(20.dp), Arrangement.spacedBy(16.dp)) {
            BasicTextField(folder.title, { layout.save(rest + item.copy(folder = folder.copy(title = it))) }, singleLine = true,
                textStyle = TextStyle(tokens.text, 20.sp), cursorBrush = SolidColor(tokens.accent))
            folder.apps.chunked(config.folders.expandedColumns).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { key ->
                        Box(Modifier.weight(1f).pointerInput(key, item) {
                            detectTapGestures(onTap = { close(); launch(key) }, onLongPress = {
                                val remaining = folder.apps - key
                                val base = if (remaining.isEmpty()) rest
                                    else rest + item.copy(folder = folder.copy(apps = remaining))
                                layout.save(base + layout.place(base, WorkspaceItem(key.id(), ItemType.APP, 0, 0, 0, app = key), item.page, config.grid))
                                if (remaining.isEmpty()) close()
                            })
                        }, Alignment.Center) { apps[key]?.let { app -> Cell(app.label, config, tokens) { Icon(app, config, config.icons.size.dp) } } }
                    }
                    repeat(config.folders.expandedColumns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(FolderSize.SMALL to "1×1", FolderSize.LARGE_2X1 to "2×1", FolderSize.LARGE_2X2 to "2×2").forEach { (size, name) ->
                    Chip(name, tokens, size == folder.size) {
                        val resized = item.copy(spanX = if (size == FolderSize.SMALL) 1 else 2,
                            spanY = if (size == FolderSize.LARGE_2X2) 2 else 1, folder = folder.copy(size = size))
                        layout.save(rest + if (layout.free(rest, resized, config.grid)) resized else layout.place(rest, resized, item.page, config.grid))
                        close()
                    }
                }
            }
        }
    }
}

@Composable
fun Chip(text: String, tokens: MagicTokens, active: Boolean = false, click: () -> Unit) {
    BasicText(text, Modifier.clip(CircleShape).background(if (active) tokens.accent else tokens.glass).clickable(onClick = click).padding(16.dp, 10.dp),
        style = TextStyle(if (active) Color.White else tokens.text, 13.sp))
}
