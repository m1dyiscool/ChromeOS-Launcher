package dev.magic.launcher.core.data

import android.content.*
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.magic.launcher.core.model.AppKey
import dev.magic.launcher.core.model.LauncherConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.concurrent.thread
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class AppModel(val key: AppKey, val label: String, val icon: ImageBitmap)

class ConfigRepository(context: Context) {
    private val prefs = context.getSharedPreferences("config", Context.MODE_PRIVATE)
    val config = MutableStateFlow(runCatching { Json.decodeFromString<LauncherConfig>(prefs.getString("json", "")!!) }.getOrDefault(LauncherConfig()))

    fun update(value: LauncherConfig) {
        config.value = value
        prefs.edit().putString("json", Json.encodeToString(value)).apply()
    }
}

class AppRepository(private val context: Context) {
    val apps = MutableStateFlow<List<AppModel>>(emptyList())

    fun reload() {
        thread {
            val pm = context.packageManager
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            apps.value = pm.queryIntentActivities(query, 0).filter { it.activityInfo.packageName != context.packageName }.map {
                val bitmap = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888)
                val icon = it.loadIcon(pm)
                icon.setBounds(0, 0, 168, 168)
                icon.draw(Canvas(bitmap))
                AppModel(AppKey(it.activityInfo.packageName, it.activityInfo.name), it.loadLabel(pm).toString(), bitmap.asImageBitmap())
            }.sortedBy { it.label.lowercase() }
        }
    }

    fun dockPackages(): List<String> = listOf(
        Intent(Intent.ACTION_DIAL), Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
    ).mapNotNull { context.packageManager.resolveActivity(it, 0)?.activityInfo?.packageName }

    fun launch(key: AppKey) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(key.packageName, key.activity))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { context.startActivity(intent) }
    }
}
