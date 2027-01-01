package dev.magic.launcher.feature

import android.Manifest
import android.content.*
import android.hardware.biometrics.BiometricPrompt
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import dev.magic.launcher.core.data.*
import dev.magic.launcher.core.model.*
import dev.magic.launcher.core.theme.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

@Serializable data class Backup(val config: LauncherConfig, val items: List<WorkspaceItem>)

fun unlock(context: Context, success: () -> Unit) {
    if (Build.VERSION.SDK_INT < 29) return success()
    BiometricPrompt.Builder(context).setTitle("Скрытые приложения").setDeviceCredentialAllowed(true).build()
        .authenticate(CancellationSignal(), context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = success()
        })
}

@Composable
private fun Bar(title: String, value: Float, range: ClosedFloatingPointRange<Float>, tokens: MagicTokens, change: (Float) -> Unit) {
    val set by rememberUpdatedState(change)
    val part = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    fun pick(x: Float, width: Int) = set(range.start + (x / width).coerceIn(0f, 1f) * (range.endInclusive - range.start))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(title, style = TextStyle(tokens.text, 13.sp))
        Box(Modifier.fillMaxWidth().height(28.dp).clip(CircleShape).background(tokens.text.copy(alpha = .1f))
            .pointerInput(range) { detectTapGestures { pick(it.x, size.width) } }
            .pointerInput(range) { detectHorizontalDragGestures { c, _ -> pick(c.position.x, size.width) } }) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(part.coerceAtLeast(.08f)).clip(CircleShape).background(tokens.accent))
        }
    }
}

@Composable
private fun Card(tokens: MagicTokens, title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(tokens.text.copy(alpha = .06f)).padding(16.dp), Arrangement.spacedBy(10.dp)) {
        BasicText(title, style = TextStyle(tokens.accent, 15.sp))
        content()
    }
}

private inline fun <reified T : Enum<T>> next(value: T) = enumValues<T>().let { it[(value.ordinal + 1) % it.size] }

@Composable
fun SettingsScreen(apps: List<AppModel>, config: LauncherConfig, tokens: MagicTokens, layout: LayoutRepository,
                   update: (LauncherConfig) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(Json.encodeToString(Backup(config, layout.items.value)).toByteArray()) }
        }.onFailure { toast("Не удалось сохранить") }.onSuccess { toast("Сохранено") }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            val backup = Json.decodeFromString(Backup.serializer(), text)
            layout.save(backup.items.filter { it.widgetId == null })
            update(backup.config)
        }.onFailure { toast("Это не бэкап лаунчера") }
    }
    BackHandler(onBack = close)
    Column(Modifier.fillMaxSize().background(tokens.menu.copy(alpha = 1f)).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        Arrangement.spacedBy(12.dp)) {
        BasicText("Настройки", style = TextStyle(tokens.text, 28.sp))
        Row(Modifier.fillMaxWidth().glass(tokens, RoundedCornerShape(config.glass.cardRadius.dp), config.glass.strokeWidth).padding(12.dp), Arrangement.SpaceEvenly) {
            apps.take(4).forEach { app ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AppImage(app, config.icons, Modifier.size(config.icons.size.coerceAtMost(64f).dp))
                    if (config.labels.onHome) BasicText(app.label.take(8), style = TextStyle(tokens.text, config.labels.size.sp))
                }
            }
        }
        val grid = config.grid
        Card(tokens, "Сетка") {
            Bar("Столбцы: ${grid.columns}", grid.columns.toFloat(), 4f..7f, tokens) { update(config.copy(grid = grid.copy(columns = it.roundToInt()))) }
            Bar("Строки: ${grid.rows}", grid.rows.toFloat(), 5f..9f, tokens) { update(config.copy(grid = grid.copy(rows = it.roundToInt()))) }
            Bar("Отступы: ${grid.paddingH.roundToInt()}", grid.paddingH, 0f..32f, tokens) { update(config.copy(grid = grid.copy(paddingH = it))) }
        }
        Card(tokens, "Иконки и подписи") {
            Bar("Размер: ${config.icons.size.roundToInt()}", config.icons.size, 32f..76f, tokens) { update(config.copy(icons = config.icons.copy(size = it))) }
            Bar("Текст: ${config.labels.size.roundToInt()}", config.labels.size, 9f..16f, tokens) { update(config.copy(labels = config.labels.copy(size = it))) }
            Chip("Форма: " + config.icons.shape.name.lowercase(), tokens) { update(config.copy(icons = config.icons.copy(shape = next(config.icons.shape)))) }
            Chip("Под обои", tokens, config.icons.themed) { update(config.copy(icons = config.icons.copy(themed = !config.icons.themed))) }
        }
        val dock = config.dock
        Card(tokens, "Док") {
            Chip("Показывать", tokens, dock.enabled) { update(config.copy(dock = dock.copy(enabled = !dock.enabled))) }
            Bar("Иконок: ${dock.slots}", dock.slots.toFloat(), 4f..6f, tokens) { update(config.copy(dock = dock.copy(slots = it.roundToInt()))) }
            Bar("Высота: ${dock.height.roundToInt()}", dock.height, 64f..110f, tokens) { update(config.copy(dock = dock.copy(height = it))) }
            Bar("Скругление: ${dock.radius.roundToInt()}", dock.radius, 0f..48f, tokens) { update(config.copy(dock = dock.copy(radius = it))) }
        }
        Card(tokens, "Стекло, тема, анимации") {
            Chip("Тема: " + config.theme.mode.name.lowercase(), tokens) { update(config.copy(theme = config.theme.copy(mode = next(config.theme.mode)))) }
            Bar("Плотность стекла", config.glass.alpha, .05f..0.8f, tokens) { update(config.copy(glass = config.glass.copy(alpha = it))) }
            Bar("Скругление карточек", config.glass.cardRadius, 12f..36f, tokens) { update(config.copy(glass = config.glass.copy(cardRadius = it))) }
            Bar("Замедление анимаций", config.animation.speed, 0f..1.5f, tokens) { update(config.copy(animation = config.animation.copy(speed = it))) }
            Chip("Эффект: " + config.pager.effect.name.lowercase(), tokens) { update(config.copy(pager = config.pager.copy(effect = next(config.pager.effect)))) }
            Chip("Режим производительности", tokens, config.glass.performanceMode) { update(config.copy(glass = config.glass.copy(performanceMode = !config.glass.performanceMode))) }
        }
        Card(tokens, "Жесты") {
            val actions = listOf(ActionType.NONE, ActionType.DRAWER, ActionType.SEARCH, ActionType.NOTIFICATIONS, ActionType.QUICK_SETTINGS, ActionType.SETTINGS)
            listOf(GestureTrigger.SWIPE_UP to "Свайп вверх", GestureTrigger.SWIPE_DOWN to "Свайп вниз",
                GestureTrigger.DOUBLE_TAP to "Двойной тап", GestureTrigger.HOME to "Кнопка «Домой»").forEach { (trigger, name) ->
                val current = config.gestures[trigger]?.type ?: ActionType.NONE
                Chip("$name: ${current.name.lowercase()}", tokens) {
                    val picked = actions[(actions.indexOf(current) + 1) % actions.size]
                    update(config.copy(gestures = config.gestures + (trigger to GestureAction(picked))))
                }
            }
        }
        Card(tokens, "Защита и бэкап") {
            Chip("Отпечаток для скрытых", tokens, config.drawer.lockHidden) {
                unlock(context) { update(config.copy(drawer = config.drawer.copy(lockHidden = !config.drawer.lockHidden))) }
            }
            Chip("Сохранить бэкап", tokens) { export.launch("magic-launcher.json") }
            Chip("Восстановить", tokens) { restore.launch(arrayOf("*/*")) }
        }
    }
}

@Composable
fun QuickPanel(tokens: MagicTokens, openSettings: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    var light by remember { mutableFloatStateOf(Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128).toFloat()) }
    var torch by remember { mutableStateOf(false) }
    fun open(intent: Intent) { close(); runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }) {
        Column(Modifier.statusBarsPadding().padding(10.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(tokens.menu)
            .pointerInput(Unit) { detectTapGestures {} }.padding(16.dp), Arrangement.spacedBy(10.dp)) {
            val tiles = listOf(
                "Wi-Fi" to Intent(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS),
                "Bluetooth" to Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
                "Авиарежим" to Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS),
                "Не беспокоить" to Intent("android.settings.ZEN_MODE_SETTINGS"),
                "Батарея" to Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
                "Система" to Intent(Settings.ACTION_SETTINGS))
            tiles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { (name, intent) -> Tile(name, tokens, Modifier.weight(1f)) { open(intent) } } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile("Фонарик", tokens, Modifier.weight(1f), torch) {
                    runCatching {
                        val camera = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                        camera.setTorchMode(camera.cameraIdList.first(), !torch)
                        torch = !torch
                    }
                }
                Tile("Лаунчер", tokens, Modifier.weight(1f), true) { openSettings() }
            }
            Bar("Громкость", volume, 0f..max, tokens) { volume = it; audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.roundToInt(), 0) }
            if (Settings.System.canWrite(context)) Bar("Яркость", light, 5f..255f, tokens) {
                light = it
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, it.roundToInt())
            } else Chip("Разрешить яркость", tokens) { open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName))) }
        }
    }
}

@Composable
private fun Tile(name: String, tokens: MagicTokens, modifier: Modifier, active: Boolean = false, click: () -> Unit) {
    Box(modifier.height(56.dp).clip(RoundedCornerShape(20.dp)).background(if (active) tokens.accent else tokens.text.copy(alpha = .1f))
        .clickable(onClick = click).padding(horizontal = 16.dp), Alignment.CenterStart) {
        BasicText(name, maxLines = 1, style = TextStyle(tokens.text, 14.sp))
    }
}
