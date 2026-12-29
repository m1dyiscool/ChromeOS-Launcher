@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package dev.webdesk

import android.content.*
import android.app.Activity
import android.appwidget.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.concurrent.thread
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.AudioManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import org.json.*
import java.util.*

data class App(val key: String, val name: String, val icon: ImageBitmap)
data class Widget(val id: Long, val type: String, val x: Float = 24f, val y: Float = 48f, val w: Float = 220f,
    val h: Float = 110f, val size: Float = 40f, val alpha: Float = .6f, val radius: Float = 24f, val color: Int = 0, val text: String = "Заметка", val appId: Int = -1)

val palette = listOf(0xFF282A2F, 0xFF0B57D0, 0xFF146C2E, 0xFFB3261E, 0xFF6750A4).map { Color(it) }

class Main : ComponentActivity() {
    private val apps = mutableStateListOf<App>()
    private val widgets = mutableStateListOf<Widget>()
    private val prefs by lazy { getSharedPreferences("shelf", MODE_PRIVATE) }
    private var panel by mutableStateOf("")
    private var edit by mutableStateOf(false)
    private var version by mutableIntStateOf(0)
    private var menu by mutableStateOf<App?>(null)
    private var picker by mutableStateOf(false)
    private val host by lazy { AppWidgetHost(this, 1) }
    private val manager by lazy { AppWidgetManager.getInstance(this) }
    private val packages = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = loadApps()
    }

    private fun int(key: String, def: Int = 0): Int { version; return prefs.getInt(key, def) }
    private fun str(key: String): String { version; return prefs.getString(key, "") ?: "" }
    private fun put(key: String, value: Any) {
        prefs.edit().apply { if (value is Int) putInt(key, value) else putString(key, value.toString()) }.apply()
        version++
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        loadWidgets()
        loadApps()
        registerReceiver(packages, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package")
        })
        setContent { Theme { Home() } }
    }
    override fun onDestroy() { unregisterReceiver(packages); super.onDestroy() }
    override fun onStart() { super.onStart(); host.startListening() }
    override fun onStop() { host.stopListening(); super.onStop() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); panel = ""; edit = false }

    private fun loadApps() {
        thread {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val found = packageManager.queryIntentActivities(query, 0).filter { it.activityInfo.packageName != packageName }.map {
            val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
            it.loadIcon(packageManager).apply { setBounds(0, 0, 144, 144); draw(Canvas(bitmap)) }
            App(ComponentName(it.activityInfo.packageName, it.activityInfo.name).flattenToString(), it.loadLabel(packageManager).toString(), bitmap.asImageBitmap())
        }.sortedBy { it.name.lowercase() }
        runOnUiThread { apps.clear(); apps.addAll(found) }
        }
    }

    private fun open(intent: Intent) {
        panel = ""
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    private fun launch(app: App) {
        put("recents", (listOf(app.key) + str("recents").split(";")).filter { it.isNotEmpty() }.distinct().take(5).joinToString(";"))
        open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName.unflattenFromString(app.key)))
    }
    private fun togglePin(app: App) {
        val pins = str("pins").split(";").filter { it.isNotEmpty() }
        put("pins", (if (app.key in pins) pins - app.key else pins + app.key).joinToString(";"))
    }

    @Composable
    private fun Theme(content: @Composable () -> Unit) {
        val dark = when (int("theme")) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
        val context = LocalContext.current
        val scheme = when {
            int("accent") == 0 && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dark -> darkColorScheme(primary = Color(0xFFA8C7FA), onPrimary = Color(0xFF062E6F), surface = Color(0xFF1E2025), surfaceVariant = Color(0xFF3A3D44))
            else -> lightColorScheme(primary = Color(0xFF0B57D0), surface = Color(0xFFF0F4F9), surfaceVariant = Color(0xFFE9EEF6))
        }
        MaterialTheme(scheme, content = content)
    }

    @Composable
    private fun Home() {
        BackHandler { panel = ""; edit = false }
        menu?.let { app ->
            val pinned = app.key in str("pins").split(";")
            val pkg = Uri.parse("package:" + app.key.substringBefore('/'))
            AlertDialog({ menu = null }, confirmButton = {}, title = { Text(app.name) }, text = {
                Column {
                    TextButton({ togglePin(app); menu = null }) { Text(if (pinned) "Открепить" else "Закрепить на полке") }
                    TextButton({ menu = null; open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) }) { Text("О приложении") }
                    TextButton({ menu = null; open(Intent(Intent.ACTION_DELETE, pkg)) }) { Text("Удалить") }
                }
            })
        }
        if (picker) {
            val providers = remember { manager.installedProviders.map { it to it.loadLabel(packageManager) }.sortedBy { it.second } }
            AlertDialog({ picker = false }, confirmButton = {}, title = { Text("Виджеты приложений") }, text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    providers.forEach { (info, label) -> TextButton({ picker = false; bind(info) }) { Text(label) } }
                }
            })
        }
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            Desk(Modifier.weight(1f).fillMaxWidth())
            Shelf()
        }
    }

    @Composable
    private fun Desk(modifier: Modifier) {
        val motion = spring<Float>(dampingRatio = .85f, stiffness = 400f)
        Box(modifier.pointerInput(Unit) { detectTapGestures(onTap = { panel = "" }, onLongPress = { panel = "tray" }) }) {
            widgets.forEach { key(it.id) { WidgetView(it) } }
            for ((name, align) in listOf("apps" to Alignment.BottomStart, "tray" to Alignment.BottomEnd)) {
                AnimatedVisibility(panel == name, Modifier.align(align),
                    enter = fadeIn(motion) + scaleIn(motion, .95f) + slideInVertically { it / 6 },
                    exit = fadeOut() + slideOutVertically { it / 6 }) {
                    Surface(Modifier.padding(8.dp).widthIn(max = if (name == "apps") 560.dp else 360.dp),
                        shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = .94f)) {
                        if (name == "apps") Launcher() else Tray()
                    }
                }
            }
        }
    }

    @Composable
    private fun Icon(app: App, size: Dp, modifier: Modifier = Modifier) {
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val scale by animateFloatAsState(if (pressed) .92f else 1f, label = "press")
        val shape = if (int("shape") == 1) RoundedCornerShape(30) else CircleShape
        Image(app.icon, app.name, modifier.size(size).scale(scale).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(source, LocalIndication.current, onLongClick = { menu = app }) { launch(app) }
            .padding(5.dp))
    }

    @Composable
    private fun Cell(app: App) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(app, int("icon", 52).dp)
        if (int("labels", 1) == 1) Text(app.name, Modifier.padding(top = 4.dp), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }

    @Composable
    private fun Launcher() {
        var query by remember { mutableStateOf("") }
        val columns = int("cols")
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            TextField(query, { query = it }, Modifier.fillMaxWidth().clip(CircleShape), placeholder = { Text("Поиск приложений и веба…") }, singleLine = true)
            val shown = remember(query, apps.toList()) { apps.filter { it.name.contains(query, true) } }
            if (query.isEmpty()) Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.SpaceEvenly) {
                str("recents").split(";").take(4).mapNotNull { k -> apps.find { it.key == k } }.forEach { Box(Modifier.weight(1f), Alignment.Center) { Cell(it) } }
            } else if (shown.isEmpty()) TextButton({ open(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)))) }) { Text("Искать в вебе") }
            LazyVerticalGrid(if (columns == 0) GridCells.Adaptive(80.dp) else GridCells.Fixed(columns), Modifier.padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(shown, key = { it.key }) { Cell(it) }
            }
        }
    }

    @Composable
    private fun Tile(name: String, modifier: Modifier = Modifier, action: () -> Unit) =
        FilledTonalButton(action, modifier.height(56.dp)) { Text(name, fontSize = 13.sp, maxLines = 1) }

    @Composable
    private fun Tray() {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
        val tiles = listOf("Wi-Fi" to Settings.ACTION_WIFI_SETTINGS, "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
            "Не беспокоить" to "android.settings.ZEN_MODE_SETTINGS", "Экран" to Settings.ACTION_DISPLAY_SETTINGS,
            "Настройки" to Settings.ACTION_SETTINGS, "Дом. экран" to Settings.ACTION_HOME_SETTINGS, "Обои" to Intent.ACTION_SET_WALLPAPER)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(8.dp)) {
            tiles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (name, action) -> Tile(name, Modifier.weight(1f)) { open(Intent(action)) } }
                }
            }
            Text("Громкость", fontSize = 12.sp)
            Slider(volume, { volume = it; audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0) },
                valueRange = 0f..audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat())
            var light by remember { mutableFloatStateOf(Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128).toFloat()) }
            Text("Яркость", fontSize = 12.sp)
            if (Settings.System.canWrite(this@Main)) Slider(light, {
                light = it
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, it.toInt())
            }, valueRange = 5f..255f)
            else TextButton({ open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))) }) { Text("Разрешить управление яркостью") }
            Cycle("Подписи", "labels", listOf(1, 0), listOf("есть", "нет"))
            Cycle("Полка", "alpha", listOf(80, 95, 50), listOf("обычная", "плотная", "прозрачная"))
            Tile("Виджет приложения", Modifier.fillMaxWidth()) { panel = ""; picker = true }
            Cycle("Тема", "theme", listOf(0, 1, 2), listOf("авто", "светлая", "тёмная"))
            Cycle("Акцент", "accent", listOf(0, 1), listOf("из обоев", "синий"))
            Cycle("Иконки", "shape", listOf(0, 1), listOf("круг", "сквиркл"))
            Cycle("Размер", "icon", listOf(52, 62, 44), listOf("средний", "крупный", "мелкий"))
            Cycle("Колонки", "cols", listOf(0, 4, 5, 6), listOf("авто", "4", "5", "6"))
            Text("Добавить виджет", fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("clock" to "Часы", "date" to "Дата", "battery" to "Заряд", "note" to "Текст").forEach { (type, name) ->
                    TextButton({ widgets.add(Widget(System.currentTimeMillis(), type)); edit = true; panel = ""; saveWidgets() }) { Text(name) }
                }
            }
            Tile(if (edit) "Закончить редактирование" else "Редактировать виджеты", Modifier.fillMaxWidth()) { edit = !edit; panel = "" }
        }
    }

    @Composable
    private fun Cycle(title: String, key: String, values: List<Int>, names: List<String>) {
        val index = values.indexOf(int(key, values[0])).coerceAtLeast(0)
        Tile("$title: ${names[index]}", Modifier.fillMaxWidth()) { put(key, values[(index + 1) % values.size]) }
    }

    @Composable
    private fun Shelf() {
        val time by produceState("") {
            while (true) { value = android.text.format.DateFormat.getTimeFormat(this@Main).format(Date()) + "  " + battery(); delay(5000) }
        }
        Surface(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth()
            .pointerInput(Unit) { detectVerticalDragGestures { _, dy -> if (dy < -8) panel = "apps" } },
            shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = int("alpha", 80) / 100f)) {
            Row(Modifier.height(64.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { panel = if (panel == "apps") "" else "apps" }, Alignment.Center) {
                    Box(Modifier.size(16.dp).border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape))
                }
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    str("pins").split(";").mapNotNull { k -> apps.find { it.key == k } }.forEach { Icon(it, 44.dp) }
                }
                FilledTonalButton({ panel = if (panel == "tray") "" else "tray" }) { Text(time, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")) }
            }
        }
    }

    private fun battery() = "${(getSystemService(BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%"

    private fun update(w: Widget) {
        val i = widgets.indexOfFirst { it.id == w.id }
        if (i >= 0) widgets[i] = w
    }

    @Composable
    private fun WidgetView(w: Widget) {
        val current by rememberUpdatedState(w)
        var settings by remember { mutableStateOf(false) }
        val text by produceState("", w.type, w.text) {
            while (true) {
                value = when (w.type) {
                    "clock" -> android.text.format.DateFormat.getTimeFormat(this@Main).format(Date())
                    "date" -> android.text.format.DateFormat.format("EEEE, d MMMM", Date()).toString()
                    "battery" -> battery()
                    else -> w.text
                }
                delay(if (w.type == "note") 60000 else 2000)
            }
        }
        fun drag(resize: Boolean) = Modifier.pointerInput(w.id) {
            detectDragGestures(onDragEnd = { saveWidgets() }) { change, d ->
                change.consume()
                val c = current
                val dx = d.x.toDp().value
                val dy = d.y.toDp().value
                update(if (resize) c.copy(w = (c.w + dx).coerceAtLeast(80f), h = (c.h + dy).coerceAtLeast(56f))
                    else c.copy(x = (c.x + dx).coerceAtLeast(0f), y = (c.y + dy).coerceAtLeast(0f)))
            }
        }
        Box(Modifier.offset(w.x.dp, w.y.dp).size(w.w.dp, w.h.dp).clip(RoundedCornerShape(w.radius.dp))
            .background(palette[w.color].copy(alpha = w.alpha))) {
            if (w.type == "app") {
                val info = remember(w.appId) { manager.getAppWidgetInfo(w.appId) }
                if (info != null) AndroidView({ host.createView(applicationContext, w.appId, info) }, Modifier.fillMaxSize())
                else Text("Виджет недоступен", Modifier.align(Alignment.Center), color = Color.White)
            } else Text(text, Modifier.align(Alignment.Center).padding(12.dp), color = Color.White, fontSize = w.size.sp,
                lineHeight = (w.size * 1.2f).sp, textAlign = TextAlign.Center)
            if (edit) {
                Box(Modifier.matchParentSize().border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(w.radius.dp))
                    .then(drag(false)).pointerInput(w.id) { detectTapGestures { settings = true } })
                Box(Modifier.align(Alignment.BottomEnd).size(32.dp).background(MaterialTheme.colorScheme.primary, CircleShape).then(drag(true)))
            }
        }
        if (settings) AlertDialog(
            onDismissRequest = { settings = false; saveWidgets() },
            confirmButton = { TextButton({ settings = false; saveWidgets() }) { Text("Готово") } },
            dismissButton = { TextButton({ if (w.appId >= 0) host.deleteAppWidgetId(w.appId); widgets.removeAll { it.id == w.id }; saveWidgets() }) { Text("Удалить") } },
            title = { Text("Виджет") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Размер текста"); Slider(w.size, { update(current.copy(size = it)) }, valueRange = 12f..96f)
                    Text("Непрозрачность"); Slider(w.alpha, { update(current.copy(alpha = it)) })
                    Text("Скругление"); Slider(w.radius, { update(current.copy(radius = it)) }, valueRange = 0f..56f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        palette.forEachIndexed { i, c -> Box(Modifier.size(36.dp).background(c, CircleShape).clickable { update(current.copy(color = i)) }) }
                    }
                    if (w.type == "note") TextField(w.text, { update(current.copy(text = it)) })
                }
            })
    }

    private fun bind(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        prefs.edit().putInt("pending", id).apply()
        if (manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) configure(id)
        else startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), 1)
    }

    private fun configure(id: Int) {
        if (manager.getAppWidgetInfo(id)?.configure != null &&
            runCatching { host.startAppWidgetConfigureActivityForResult(this, id, 0, 2, null) }.isSuccess) return
        addApp(id)
    }

    private fun addApp(id: Int) {
        widgets.add(Widget(System.currentTimeMillis(), "app", w = 280f, h = 160f, appId = id))
        prefs.edit().remove("pending").apply()
        edit = true
        saveWidgets()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val id = prefs.getInt("pending", -1)
        if (id < 0 || requestCode !in 1..2) return
        if (resultCode != Activity.RESULT_OK) host.deleteAppWidgetId(id)
        else if (requestCode == 1) configure(id)
        else addApp(id)
    }

    private fun saveWidgets() {
        val list = JSONArray()
        widgets.forEach {
            list.put(JSONObject().put("id", it.id).put("type", it.type).put("x", it.x).put("y", it.y).put("w", it.w).put("h", it.h)
                .put("size", it.size).put("alpha", it.alpha).put("radius", it.radius).put("color", it.color).put("text", it.text).put("appId", it.appId))
        }
        prefs.edit().putString("widgets2", list.toString()).apply()
    }

    private fun loadWidgets() {
        val list = JSONArray(prefs.getString("widgets2", "[{\"id\":1,\"type\":\"clock\"}]"))
        for (i in 0 until list.length()) list.getJSONObject(i).let { o ->
            val d = Widget(o.getLong("id"), o.getString("type"))
            fun f(k: String, v: Float) = o.optDouble(k, v.toDouble()).toFloat()
            widgets.add(d.copy(x = f("x", d.x), y = f("y", d.y), w = f("w", d.w), h = f("h", d.h), size = f("size", d.size),
                alpha = f("alpha", d.alpha), radius = f("radius", d.radius), color = o.optInt("color"), text = o.optString("text", d.text), appId = o.optInt("appId", -1)))
        }
    }
}
