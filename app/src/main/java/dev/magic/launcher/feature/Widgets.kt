package dev.magic.launcher.feature

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.*
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import dev.magic.launcher.core.model.*
import dev.magic.launcher.core.system.MediaListener
import dev.magic.launcher.core.theme.*
import kotlinx.coroutines.delay
import java.util.Date

val LocalWidgetHost = staticCompositionLocalOf<AppWidgetHost?> { null }

@Composable
fun WidgetContent(item: WorkspaceItem, config: LauncherConfig, tokens: MagicTokens) {
    val shape = RoundedCornerShape((item.radius ?: config.glass.cardRadius).dp)
    val card = Modifier.fillMaxSize().padding(item.inset.dp)
    val backed = if (!item.frame) card else card.glass(
        tokens.copy(glass = tokens.glass.copy(alpha = item.alpha ?: tokens.glass.alpha)), shape, config.glass.strokeWidth)
    val widgetId = item.widgetId
    if (widgetId != null) {
        val context = LocalContext.current
        val host = LocalWidgetHost.current
        val info = remember(widgetId) { AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId) }
        if (host != null && info != null) BoxWithConstraints(if (item.frame) backed else card.clip(shape)) {
            val width = maxWidth.value.toInt()
            val height = maxHeight.value.toInt()
            AndroidView({ host.createView(context.applicationContext, widgetId, info) }, Modifier.fillMaxSize()) {
                @Suppress("DEPRECATION")
                it.updateAppWidgetSize(null, width, height, width, height)
            }
        }
        else Box(backed, Alignment.Center) { Label("Виджет недоступен", tokens, 13) }
    } else if (item.type == ItemType.SMART_STACK) {
        val pager = key(item.stack) { rememberPagerState { item.stack.size } }
        Box(backed) {
            VerticalPager(pager, Modifier.fillMaxSize()) { Builtin(item.stack[it], item.style ?: config.widgets.clockLayout, tokens) }
            Column(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp), Arrangement.spacedBy(4.dp)) {
                repeat(item.stack.size) { Box(Modifier.size(5.dp).clip(CircleShape).background(tokens.text.copy(alpha = if (it == pager.currentPage) 1f else .35f))) }
            }
        }
    } else Box(backed) { Builtin(item.shortcutId.orEmpty(), item.style ?: config.widgets.clockLayout, tokens) }
}

@Composable
private fun Label(text: String, tokens: MagicTokens, size: Int, weight: FontWeight = FontWeight.Normal) =
    BasicText(text, maxLines = 1, style = TextStyle(tokens.text, size.sp, weight))

@Composable
private fun Builtin(kind: String, clock: ClockLayout, tokens: MagicTokens) {
    Box(Modifier.fillMaxSize().padding(14.dp), Alignment.Center) {
        when (kind) {
            "clock" -> Clock(clock, tokens)
            "media" -> Media(tokens)
            else -> Hub(tokens)
        }
    }
}

@Composable
private fun Clock(layout: ClockLayout, tokens: MagicTokens) {
    val context = LocalContext.current
    val now by produceState(Date()) { while (true) { value = Date(); delay(1000) } }
    val time = android.text.format.DateFormat.getTimeFormat(context).format(now)
    val date = android.text.format.DateFormat.format("EEEE, d MMMM", now).toString()
    val battery = (context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    if (layout == ClockLayout.HORIZONTAL) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Label(time, tokens, 40, FontWeight.Light)
        Label(date, tokens, 13)
    } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Label(time, tokens, 52, FontWeight.Light)
        if (layout != ClockLayout.MINIMAL) Label(if (layout == ClockLayout.STATUS) "$date · $battery%" else date, tokens, 13)
    }
}

@Composable
private fun Media(tokens: MagicTokens) {
    val context = LocalContext.current
    val controller by produceState<android.media.session.MediaController?>(null) {
        while (true) {
            value = runCatching {
                (context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager)
                    .getActiveSessions(ComponentName(context, MediaListener::class.java)).firstOrNull()
            }.getOrNull()
            delay(1500)
        }
    }
    val tick by produceState(0) { while (true) { delay(1000); value++ } }
    val data = remember(controller, tick) { controller?.metadata }
    val playing = remember(controller, tick) { controller?.playbackState?.state == PlaybackState.STATE_PLAYING }
    val art = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (art != null) Image(art.asImageBitmap(), null, Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)))
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Label(data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Тишина", tokens, 15, FontWeight.Medium)
            Label(data?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "Нажми, чтобы дать доступ", tokens, 12)
            val active = controller
            if (active == null) Chip("Доступ", tokens) {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("◀◀", tokens) { active.transportControls.skipToPrevious() }
                Chip(if (playing) "❚❚" else "▶", tokens, true) { if (playing) active.transportControls.pause() else active.transportControls.play() }
                Chip("▶▶", tokens) { active.transportControls.skipToNext() }
            }
        }
    }
}

@Composable
private fun Hub(tokens: MagicTokens) {
    val context = LocalContext.current
    var torch by remember { mutableStateOf(false) }
    fun open(action: String) { runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Wi-Fi", tokens) { open(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS) }
            Chip("BT", tokens) { open(Settings.ACTION_BLUETOOTH_SETTINGS) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Фонарик", tokens, torch) {
                runCatching {
                    val camera = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                    val id = camera.cameraIdList.first { camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                    camera.setTorchMode(id, !torch)
                    torch = !torch
                }
            }
            Chip("Звук", tokens) { open(Settings.ACTION_SOUND_SETTINGS) }
        }
    }
}
