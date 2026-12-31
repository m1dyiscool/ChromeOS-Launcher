package dev.magic.launcher

import android.app.role.RoleManager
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
        repo.reload()
        registerReceiver(packages, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        setContent {
            val config by configs.config.collectAsState()
            val apps by repo.apps.collectAsState()
            val tokens = remember(config) { magicTokens(this, config) }
            val dock = remember { repo.dockPackages() }
            BackHandler { drawer = false }
            HomeScreen(apps, config, tokens, dock, layout, configs::update, drawer, { drawer = it }, needsRole, ::askRole) { drawer = false; repo.launch(it) }
        }
    }

    override fun onResume() {
        super.onResume()
        needsRole = Build.VERSION.SDK_INT >= 29 && !getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); drawer = false }

    override fun onDestroy() { unregisterReceiver(packages); super.onDestroy() }

    private fun askRole() {
        if (Build.VERSION.SDK_INT >= 29)
            startActivityForResult(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME), 1)
        else startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    }
}
