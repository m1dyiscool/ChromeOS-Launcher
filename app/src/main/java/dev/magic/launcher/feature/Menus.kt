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
             openFolder: () -> Unit, change: (WorkspaceItem?) -> Unit, update: (LauncherConfig) -> Unit, editApp: (AppKey) -> Unit) {
    val context = LocalContext.current
    fun open(intent: Intent) { close(); runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    val app = item.app
    val launcher = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    val shortcuts = remember(item.id) {
        if (app == null) emptyList<ShortcutInfo>() else runCatching {
            val query = LauncherApps.ShortcutQuery().setPackage(app.packageName).setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
            launcher.getShortcuts(query, Process.myUserHandle()).orEmpty().take(4)
        }.getOrDefault(emptyList())
    }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }.layout { measurable, c ->
        val p = measurable.measure(c.copy(minWidth = 0, minHeight = 0))
        val x = (anchor.center.x - p.width / 2).toInt().coerceIn(0, maxOf(0, c.maxWidth - p.width))
        val y = (if (anchor.center.y > c.maxHeight / 2) anchor.top - p.height else anchor.bottom).toInt().coerceIn(0, maxOf(0, c.maxHeight - p.height))
        layout(c.maxWidth, c.maxHeight) { p.place(x, y) }
    }) {
        Column(Modifier.width(240.dp).clip(RoundedCornerShape(24.dp)).background(tokens.menu).padding(8.dp), Arrangement.spacedBy(4.dp)) {
            if (app != null) {
                shortcuts.forEach { s ->
                    Entry(s.shortLabel?.toString().orEmpty(), tokens) { close(); runCatching { launcher.startShortcut(s, null, null) } }
                }
                val uri = Uri.parse("package:" + app.packageName)
                Entry("Изменить", tokens) { close(); editApp(app) }
                Entry("О приложении", tokens) { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }
                Entry("Удалить приложение", tokens) { open(Intent(Intent.ACTION_DELETE, uri)) }
            } else if (item.folder != null) {
                Entry("Открыть и настроить", tokens) { close(); openFolder() }
            } else {
                val widgetId = item.widgetId
                if (widgetId != null) {
                    val host = LocalWidgetHost.current
                    val info = remember(widgetId) { AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId) }
                    if (info?.configure != null) Entry("Настроить виджет", tokens) {
                        close()
                        runCatching { host?.startAppWidgetConfigureActivityForResult(context as Activity, widgetId, 0, 4, null) }
                            .onFailure { Toast.makeText(context, "Настройки виджета недоступны", Toast.LENGTH_SHORT).show() }
                    }
                    if (info != null) Entry("О приложении", tokens) {
                        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + info.provider.packageName)))
                    }
                }
                Entry("Шире", tokens) { change(item.copy(spanX = item.spanX + 1)) }
                Entry("Уже", tokens) { change(item.copy(spanX = maxOf(1, item.spanX - 1))) }
                Entry("Выше", tokens) { change(item.copy(spanY = item.spanY + 1)) }
                Entry("Ниже", tokens) { change(item.copy(spanY = maxOf(1, item.spanY - 1))) }
                if (item.shortcutId == "clock" || "clock" in item.stack) Entry("Другой вид часов", tokens) {
                    val next = ClockLayout.entries[(config.widgets.clockLayout.ordinal + 1) % ClockLayout.entries.size]
                    update(config.copy(widgets = config.widgets.copy(clockLayout = next)))
                }
                Entry("Убрать", tokens) { change(null); close() }
            }
        }
    }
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
