package dev.magic.launcher.feature

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.*
import android.widget.Toast
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.net.Uri
import android.os.Process
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import dev.magic.launcher.core.data.AppModel
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import dev.magic.launcher.core.data.IconPackParser
import dev.magic.launcher.core.model.*
import dev.magic.launcher.core.theme.*

@Composable
private fun Entry(text: String, tokens: MagicTokens, modifier: Modifier = Modifier.fillMaxWidth(), click: () -> Unit) {
    BasicText(text, modifier.clip(RoundedCornerShape(16.dp)).background(tokens.text.copy(alpha = .08f)).clickable(onClick = click).padding(14.dp, 12.dp),
        maxLines = 1, style = TextStyle(tokens.text, 14.sp))
}

/** Popup next to a long-pressed icon or widget. */
@Composable
fun ItemMenu(item: WorkspaceItem, anchor: Rect, tokens: MagicTokens, config: LauncherConfig, close: () -> Unit,
             openFolder: () -> Unit, change: (WorkspaceItem?) -> Unit, update: (LauncherConfig) -> Unit, model: AppModel?, editApp: (AppKey) -> Unit) {
    val context = LocalContext.current
    fun open(intent: Intent) { close(); runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    val app = item.app
    val launcher = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    val shortcuts = remember(item.id) {
        if (app == null) emptyList<ShortcutInfo>() else runCatching {
            val query = LauncherApps.ShortcutQuery().setPackage(app.packageName).setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
            launcher.getShortcuts(query, Process.myUserHandle()).orEmpty().take(5)
        }.getOrDefault(emptyList())
    }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }.layout { measurable, c ->
        val p = measurable.measure(c.copy(minWidth = 0, minHeight = 0))
        val x = (anchor.center.x - p.width / 2).toInt().coerceIn(0, maxOf(0, c.maxWidth - p.width))
        val y = (if (anchor.center.y > c.maxHeight / 2) anchor.top - p.height else anchor.bottom).toInt().coerceIn(0, maxOf(0, c.maxHeight - p.height))
        layout(c.maxWidth, c.maxHeight) { p.place(x, y) }
    }) {
        Column(Modifier.width(270.dp).heightIn(max = 440.dp).clip(RoundedCornerShape(24.dp)).background(tokens.menu)
            .pointerInput(Unit) { detectTapGestures {} }.verticalScroll(rememberScrollState()).padding(10.dp), Arrangement.spacedBy(6.dp)) {
            if (app != null) {
                if (model != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppImage(model, config.icons, Modifier.size(40.dp))
                    BasicText(model.label, maxLines = 1, style = TextStyle(tokens.text, 17.sp))
                }
                shortcuts.forEach { s ->
                    Entry(s.shortLabel?.toString().orEmpty(), tokens) { close(); runCatching { launcher.startShortcut(s, null, null) } }
                }
                val id = app.packageName + "/" + app.activity
                val uri = Uri.parse("package:" + app.packageName)
                Pair2({ Entry("Изменить", tokens, it) { close(); editApp(app) } }, { Entry("Скрыть", tokens, it) {
                    val old = config.overrides[id] ?: AppOverride()
                    update(config.copy(overrides = config.overrides + (id to old.copy(hidden = true)))); close()
                } })
                Entry("Закрепить в доке", tokens) {
                    val pinned = (listOf(id) + config.dock.pinned).distinct().take(config.dock.slots)
                    update(config.copy(dock = config.dock.copy(pinned = pinned))); close()
                }
                if (id in config.dock.pinned) Entry("Открепить от дока", tokens) {
                    update(config.copy(dock = config.dock.copy(pinned = config.dock.pinned - id))); close()
                }
                Pair2({ Entry("На страницу ←", tokens, it) { if (item.page > 0) change(item.copy(page = item.page - 1)); close() } },
                    { Entry("На страницу →", tokens, it) { change(item.copy(page = item.page + 1)); close() } })
                Entry("Поделиться", tokens) {
                    open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "https://play.google.com/store/apps/details?id=" + app.packageName), null))
                }
                Pair2({ Entry("О приложении", tokens, it) { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) } },
                    { Entry("Удалить", tokens, it) { open(Intent(Intent.ACTION_DELETE, uri)) } })
            } else if (item.folder != null) {
                Entry("Открыть и настроить", tokens) { close(); openFolder() }
            } else WidgetSettings(item, tokens, config, close, change)
        }
    }
}

@Composable
private fun Pair2(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        first(Modifier.weight(1f))
        second(Modifier.weight(1f))
    }
}

@Composable
private fun Stepper(name: String, value: Int, tokens: MagicTokens, set: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText("$name: $value", Modifier.weight(1f), style = TextStyle(tokens.text, 14.sp))
        Chip("−", tokens) { if (value > 1) set(value - 1) }
        Chip("+", tokens) { set(value + 1) }
    }
}

@Composable
private fun WidgetSettings(item: WorkspaceItem, tokens: MagicTokens, config: LauncherConfig, close: () -> Unit, change: (WorkspaceItem?) -> Unit) {
    val context = LocalContext.current
    val widgetId = item.widgetId
    BasicText("Виджет", style = TextStyle(tokens.text, 17.sp))
    Stepper("Ширина", item.spanX, tokens) { change(item.copy(spanX = it)) }
    Stepper("Высота", item.spanY, tokens) { change(item.copy(spanY = it)) }
    Stepper("Отступ", item.inset.toInt() / 4 + 1, tokens) { change(item.copy(inset = ((it - 1) * 4f).coerceAtMost(24f))) }
    Entry(if (item.frame) "Рамка и фон: есть" else "Рамка и фон: нет", tokens) { change(item.copy(frame = !item.frame)) }
    val alpha = item.alpha ?: config.glass.alpha
    Stepper("Плотность фона", (alpha * 10).toInt(), tokens) { change(item.copy(alpha = (it / 10f).coerceAtMost(1f))) }
    val radius = item.radius ?: config.glass.cardRadius
    Stepper("Скругление", (radius / 4).toInt(), tokens) { change(item.copy(radius = (it * 4f).coerceAtMost(48f))) }
    if (item.shortcutId == "clock" || "clock" in item.stack) {
        val style = item.style ?: config.widgets.clockLayout
        Entry("Вид часов: " + style.name.lowercase(), tokens) { change(item.copy(style = ClockLayout.entries[(style.ordinal + 1) % ClockLayout.entries.size])) }
    }
    if (item.type == ItemType.SMART_STACK) listOf("clock" to "Часы", "media" to "Музыка", "hub" to "Мини-хаб").forEach { (kind, name) ->
        Entry((if (kind in item.stack) "✓ " else "○ ") + name, tokens) {
            val stack = if (kind in item.stack) item.stack - kind else item.stack + kind
            if (stack.isNotEmpty()) change(item.copy(stack = stack))
        }
    }
    if (widgetId != null) {
        val host = LocalWidgetHost.current
        val info = remember(widgetId) { AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId) }
        if (info?.configure != null) Entry("Настройки самого виджета", tokens) {
            close()
            runCatching { host?.startAppWidgetConfigureActivityForResult(context as Activity, widgetId, 0, 4, null) }
                .onFailure { Toast.makeText(context, "Настройки виджета недоступны", Toast.LENGTH_SHORT).show() }
        }
        if (info != null) Entry("О приложении виджета", tokens) {
            close()
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + info.provider.packageName)))
        }
    } else Entry("Дублировать", tokens) { change(item.copy(id = "w:" + System.currentTimeMillis())); close() }
    Pair2({ Entry("Страница ←", tokens, it) { if (item.page > 0) change(item.copy(page = item.page - 1)); close() } },
        { Entry("Страница →", tokens, it) { change(item.copy(page = item.page + 1)); close() } })
    Entry("Убрать", tokens) { change(null); close() }
}

/** Bottom sheet shown after a long press on an empty spot. */
@Composable
fun HomeMenu(tokens: MagicTokens, config: LauncherConfig, pages: Int, update: (LauncherConfig) -> Unit, addWidget: (String) -> Unit,
             pickWidget: () -> Unit, openSettings: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    var widgets by remember { mutableStateOf(false) }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }, Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(tokens.menu)
            .pointerInput(Unit) { detectTapGestures {} }.navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(8.dp)) {
            val half = Modifier.weight(1f)
            if (widgets) {
                Entry("Часы", tokens) { addWidget("clock") }
                Entry("Музыка", tokens) { addWidget("media") }
                Entry("Мини-хаб", tokens) { addWidget("hub") }
                Entry("Умная стопка", tokens) { addWidget("stack") }
                Entry("Виджеты приложений…", tokens) { close(); pickWidget() }
            } else {
                Entry("Настройки лаунчера", tokens) { openSettings() }
                Entry(if (config.drawer.homeApps) "Скрыть приложения с рабочего стола" else "Вернуть приложения на рабочий стол", tokens) {
                    update(config.copy(drawer = config.drawer.copy(homeApps = !config.drawer.homeApps))); close()
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Entry("Обои", tokens, Modifier.weight(1f)) {
                        close(); context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Обои"))
                    }
                    Entry("Виджеты", tokens, Modifier.weight(1f)) { widgets = true }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Entry("Эффект: " + config.pager.effect.name.lowercase(), tokens, Modifier.weight(1f)) {
                        update(config.copy(pager = config.pager.copy(effect = PageEffect.entries[(config.pager.effect.ordinal + 1) % PageEffect.entries.size])))
                    }
                    Entry("Форма: " + config.icons.shape.name.lowercase(), tokens, Modifier.weight(1f)) {
                        update(config.copy(icons = config.icons.copy(shape = IconShape.entries[(config.icons.shape.ordinal + 1) % IconShape.entries.size])))
                    }
                }
                Entry(if (config.icons.themed) "Иконки: под обои" else "Иконки: оригинальные", tokens) {
                    update(config.copy(icons = config.icons.copy(themed = !config.icons.themed)))
                }
                val context2 = LocalContext.current
                val packs = remember { IconPackParser.installed(context2) }
                Entry("Иконпак: " + (packs.find { it.packageName == config.icons.iconPack }?.name ?: "нет"), tokens) {
                    val next = packs.getOrNull(packs.indexOfFirst { it.packageName == config.icons.iconPack } + 1)?.packageName
                    update(config.copy(icons = config.icons.copy(iconPack = next)))
                }
                Entry("Бейджи: " + config.badges.mode.name.lowercase(), tokens) {
                    update(config.copy(badges = config.badges.copy(mode = BadgeMode.entries[(config.badges.mode.ordinal + 1) % BadgeMode.entries.size])))
                    if (Settings.Secure.getString(context2.contentResolver, "enabled_notification_listeners")?.contains(context2.packageName) != true) context2.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Entry(if (config.labels.onHome) "Подписи: вкл" else "Подписи: выкл", tokens, Modifier.weight(1f)) {
                        update(config.copy(labels = config.labels.copy(onHome = !config.labels.onHome)))
                    }
                    Entry("+ Страница", tokens, Modifier.weight(1f)) { update(config.copy(pager = config.pager.copy(pageCount = pages + 1))) }
                }
            }
        }
    }
}
