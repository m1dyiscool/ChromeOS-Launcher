package dev.magic.launcher

import android.app.WallpaperManager
import android.app.role.RoleManager
import android.appwidget.*
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import dev.magic.launcher.core.model.*
import dev.magic.launcher.feature.LocalWidgetHost
import dev.magic.launcher.feature.LocalIconColors
import dev.magic.launcher.feature.LocalBadges
import dev.magic.launcher.core.system.MediaListener
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import android.content.*
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import dev.magic.launcher.core.data.AppRepository
import dev.magic.launcher.core.data.ConfigRepository
import dev.magic.launcher.core.data.LayoutRepository
import dev.magic.launcher.core.theme.magicTokens
import dev.magic.launcher.feature.HomeScreen

class MainActivity : ComponentActivity() {
    private val host by lazy { AppWidgetHost(applicationContext, 7) }
    private val manager by lazy { AppWidgetManager.getInstance(this) }
    private var providers by mutableStateOf<Int?>(null)
    private var wallpaper by mutableIntStateOf(0)
    private var home by mutableIntStateOf(0)
    private var pendingId = -1
    private var pendingPage = 0

    private val configs by lazy { ConfigRepository(applicationContext) }
    private val layout by lazy { LayoutRepository(applicationContext) }
    private val repo by lazy { AppRepository(applicationContext) }
    private var drawer by mutableStateOf(false)
    private var needsRole by mutableStateOf(false)
    private val packages = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { repo.reload() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingId = savedInstanceState?.getInt("id", -1) ?: -1
        pendingPage = savedInstanceState?.getInt("page") ?: 0
        if (Build.VERSION.SDK_INT >= 27) WallpaperManager.getInstance(this).addOnColorsChangedListener({ _, _ -> wallpaper++ }, Handler(Looper.getMainLooper()))
        repo.reload()
        registerReceiver(packages, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        setContent {
            val config by configs.config.collectAsState()
            val all by repo.apps.collectAsState()
            val apps = remember(all, config.overrides) {
                all.mapNotNull { app ->
                    val o = config.overrides[app.key.packageName + "/" + app.key.activity]
                    if (o?.hidden == true) null else app.copy(label = o?.label ?: app.label)
                }
            }
            val badges by MediaListener.badges.collectAsState()
            LaunchedEffect(config.icons.iconPack) { repo.reload(config.icons.iconPack) }
            val tokens = remember(config, wallpaper) { magicTokens(this, config) }
            val dock = remember { repo.dockPackages() }
            BackHandler { drawer = false }
            val iconColors = if (!config.icons.themed || config.icons.iconPack != null) null
                else if (config.theme.mode == ColorMode.LIGHT_GLASS) lerp(Color.White, tokens.accent, .2f) to lerp(Color.Black, tokens.accent, .55f)
                else lerp(Color(0xFF15171C), tokens.accent, .3f) to lerp(Color.White, tokens.accent, .35f)
            CompositionLocalProvider(LocalWidgetHost provides host, LocalIconColors provides iconColors, LocalBadges provides (config.badges to badges)) {
            HomeScreen(apps, config, tokens, dock, layout, configs::update, { providers = it }, drawer, { drawer = it }, needsRole, home, ::askRole) { drawer = false; repo.launch(it) }
            }
            providers?.let { page ->
                val list = remember { manager.installedProviders.map { it to it.loadLabel(packageManager) }.map { (info, label) -> info to (info.provider.packageName.let { p -> runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString() }.getOrDefault(p) } + " · " + label) }.sortedBy { it.second } }
                BackHandler { providers = null }
                LazyColumn(Modifier.fillMaxSize().background(tokens.menu).safeDrawingPadding().padding(16.dp)) {
                    items(list) { (info, label) ->
                        BasicText(label, Modifier.fillMaxWidth().clickable { providers = null; bind(info, page) }.padding(12.dp),
                            style = TextStyle(tokens.text, 15.sp))
                    }
                }
            }
        }
    }

    override fun onStart() { super.onStart(); host.startListening() }
    override fun onStop() { host.stopListening(); super.onStop() }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("id", pendingId)
        outState.putInt("page", pendingPage)
    }

    private fun bind(info: AppWidgetProviderInfo, page: Int) {
        pendingId = host.allocateAppWidgetId()
        pendingPage = page
        if (manager.bindAppWidgetIdIfAllowed(pendingId, info.profile, info.provider, null)) configure()
        else startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), 2)
    }

    private fun configure() {
        if (manager.getAppWidgetInfo(pendingId)?.configure != null &&
            runCatching { host.startAppWidgetConfigureActivityForResult(this, pendingId, 0, 3, null) }.isSuccess) return
        addWidget()
    }

    private fun addWidget() {
        val grid = configs.config.value.grid
        val info = manager.getAppWidgetInfo(pendingId)
        val density = resources.displayMetrics.density
        fun span(pixels: Int?, cell: Int, max: Int) = (((pixels ?: 0) / density).toInt() / cell + 1).coerceIn(1, max)
        val widget = WorkspaceItem("w:$pendingId", ItemType.WIDGET, 0, 0, 0, spanX = span(info?.minWidth, 88, grid.columns),
            spanY = span(info?.minHeight, 100, grid.rows), widgetId = pendingId)
        layout.save(layout.items.value + layout.place(layout.items.value, widget, pendingPage, grid))
        pendingId = -1
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode !in 2..3 || pendingId < 0) return
        if (resultCode != RESULT_OK) host.deleteAppWidgetId(pendingId)
        else if (requestCode == 2) configure()
        else addWidget()
    }

    override fun onResume() {
        super.onResume()
        needsRole = Build.VERSION.SDK_INT >= 29 && !getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); if (drawer) drawer = false else if (hasWindowFocus()) home++ }

    override fun onDestroy() { unregisterReceiver(packages); super.onDestroy() }

    private fun askRole() {
        if (Build.VERSION.SDK_INT >= 29)
            startActivityForResult(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME), 1)
        else startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    }
}
