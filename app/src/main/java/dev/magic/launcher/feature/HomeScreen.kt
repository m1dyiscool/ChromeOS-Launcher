@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package dev.magic.launcher.feature

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import dev.magic.launcher.core.data.AppModel
import dev.magic.launcher.core.model.*
import dev.magic.launcher.core.theme.*

@Composable
fun HomeScreen(apps: List<AppModel>, config: LauncherConfig, tokens: MagicTokens, dockPackages: List<String>,
               drawer: Boolean, setDrawer: (Boolean) -> Unit, needsRole: Boolean, askRole: () -> Unit, launch: (AppKey) -> Unit) {
    val dock = (dockPackages.mapNotNull { p -> apps.find { it.key.packageName == p } } + apps).distinct().take(config.dock.slots)
    val pages = apps.filter { it !in dock }.chunked(config.grid.columns * config.grid.rows).ifEmpty { listOf(emptyList()) }
    val pager = rememberPagerState { pages.size }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().layerBlur(config.glass, drawer).safeDrawingPadding()
            .pointerInput(Unit) { detectVerticalDragGestures { _, dy -> if (dy < -20) setDrawer(true) } }) {
            if (needsRole) BasicText("Сделать лаунчером по умолчанию",
                Modifier.align(Alignment.CenterHorizontally).glass(tokens, CircleShape, config.glass.strokeWidth).clickable(onClick = askRole).padding(16.dp, 10.dp),
                style = TextStyle(tokens.text, 13.sp))
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                BoxWithConstraints(Modifier.fillMaxSize().padding(config.grid.paddingH.dp, config.grid.paddingV.dp)) {
                    val w = maxWidth / config.grid.columns
                    val h = maxHeight / config.grid.rows
                    pages[page].forEachIndexed { i, app ->
                        Box(Modifier.offset(w * (i % config.grid.columns), h * (i / config.grid.columns)).size(w, h), Alignment.Center) {
                            AppIcon(app, config, tokens, config.labels.onHome, launch)
                        }
                    }
                }
            }
            Row(Modifier.align(Alignment.CenterHorizontally).padding(8.dp), Arrangement.spacedBy(6.dp)) {
                repeat(pages.size) { i ->
                    val size = config.indicator.dotSize
                    Box(Modifier.size(if (i == pager.currentPage) (size * 3).dp else size.dp, size.dp).clip(CircleShape)
                        .background(tokens.text.copy(alpha = if (i == pager.currentPage) 1f else .4f)))
                }
            }
            if (config.dock.enabled) Row(Modifier.padding(config.dock.sidePadding.dp, 0.dp).padding(bottom = config.dock.bottomPadding.dp)
                .fillMaxWidth().height(config.dock.height.dp).glass(tokens, RoundedCornerShape(config.dock.radius.dp), config.glass.strokeWidth),
                Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                dock.forEach { AppIcon(it, config, tokens, config.labels.inDock, launch) }
            }
        }
        val a = config.animation
        val motion: FiniteAnimationSpec<IntOffset> = if (a.speed == 0f) snap() else spring(a.damping, a.stiffness / (a.speed * a.speed))
        AnimatedVisibility(drawer, enter = slideInVertically(motion) { it } + fadeIn(), exit = slideOutVertically(motion) { it } + fadeOut()) {
            Drawer(apps, config, tokens, launch)
        }
    }
}

@Composable
private fun Drawer(apps: List<AppModel>, config: LauncherConfig, tokens: MagicTokens, launch: (AppKey) -> Unit) {
    var query by remember { mutableStateOf("") }
    val shown = remember(apps, query) { apps.filter { it.label.contains(query, true) || it.key.packageName.contains(query, true) } }
    Column(Modifier.fillMaxSize().background(tokens.glass).background(tokens.glass).safeDrawingPadding().padding(config.grid.paddingH.dp)) {
        Box(Modifier.fillMaxWidth().glass(tokens, CircleShape, config.glass.strokeWidth).padding(20.dp, 14.dp)) {
            if (query.isEmpty()) BasicText("Поиск", style = TextStyle(tokens.text.copy(alpha = .6f), 15.sp))
            BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(tokens.text, 15.sp), cursorBrush = SolidColor(tokens.accent))
        }
        LazyVerticalGrid(GridCells.Fixed(config.drawer.columns), Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(shown, key = { it.key.packageName + it.key.activity }) { Box(contentAlignment = Alignment.Center) { AppIcon(it, config, tokens, true, launch) } }
        }
    }
}

@Composable
private fun AppIcon(app: AppModel, config: LauncherConfig, tokens: MagicTokens, label: Boolean, launch: (AppKey) -> Unit) {
    Column(Modifier.clickable { launch(app.key) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(app.icon, app.label, Modifier.size(config.icons.size.dp).clip(iconShape(config.icons))
            .then(if (config.icons.uniformBacking) Modifier.background(Color.White) else Modifier))
        if (label) BasicText(app.label, Modifier.padding(top = 4.dp), maxLines = config.labels.maxLines, overflow = TextOverflow.Ellipsis,
            style = TextStyle(tokens.text, config.labels.size.sp, FontWeight(config.labels.weight), textAlign = TextAlign.Center,
                shadow = if (config.labels.shadow) Shadow(Color.Black.copy(alpha = .5f), blurRadius = 6f) else null))
    }
}
