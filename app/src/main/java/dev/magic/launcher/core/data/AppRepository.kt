package dev.magic.launcher.core.data

import android.content.*
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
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

data class AppModel(val key: AppKey, val label: String, val icon: ImageBitmap, val glyph: ImageBitmap, val category: String = "Другое")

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

    @Volatile private var pack: String? = null

    fun reload(iconPack: String? = pack) {
        pack = iconPack
        thread {
            val pm = context.packageManager
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val themed = iconPack?.let { IconPackParser.load(context, it) }
            apps.value = pm.queryIntentActivities(query, 0).filter { it.activityInfo.packageName != context.packageName }.map {
                val bitmap = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888)
                val icon = themed?.invoke(it.activityInfo.packageName + "/" + it.activityInfo.name) ?: it.loadIcon(pm)
                icon.setBounds(0, 0, 168, 168)
                icon.draw(Canvas(bitmap))
                AppModel(AppKey(it.activityInfo.packageName, it.activityInfo.name), it.loadLabel(pm).toString(), bitmap.asImageBitmap(), glyph(icon).asImageBitmap(), category(it.activityInfo.applicationInfo))
            }.sortedBy { it.label.lowercase() }
        }
    }

    /** Alpha mask for themed icons: the app's monochrome layer when it has one, otherwise derived from brightness. */
    private fun glyph(icon: Drawable): Bitmap {
        val result = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val adaptive = icon as? AdaptiveIconDrawable
        val mono = if (Build.VERSION.SDK_INT >= 33) adaptive?.monochrome else null
        val layer = mono ?: adaptive?.foreground
        if (layer != null) {
            layer.setBounds(-42, -42, 210, 210)
            layer.draw(canvas)
        } else {
            icon.setBounds(28, 28, 140, 140)
            icon.draw(canvas)
        }
        if (mono == null) {
            val pixels = IntArray(168 * 168)
            result.getPixels(pixels, 0, 168, 0, 0, 168, 168)
            for (i in pixels.indices) {
                val p = pixels[i]
                val light = (android.graphics.Color.red(p) * 3 + android.graphics.Color.green(p) * 6 + android.graphics.Color.blue(p)) / 10
                val alpha = android.graphics.Color.alpha(p) * (64 + light * 3 / 4) / 255
                pixels[i] = android.graphics.Color.argb(alpha, 255, 255, 255)
            }
            result.setPixels(pixels, 0, 168, 0, 0, 168, 168)
        }
        return result
    }

    private fun category(info: ApplicationInfo) = when (info.category) {
        ApplicationInfo.CATEGORY_GAME -> "Игры"
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> "Медиа"
        ApplicationInfo.CATEGORY_IMAGE -> "Фото"
        ApplicationInfo.CATEGORY_SOCIAL -> "Общение"
        ApplicationInfo.CATEGORY_NEWS -> "Новости"
        ApplicationInfo.CATEGORY_MAPS -> "Навигация"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Работа"
        else -> if (info.flags and ApplicationInfo.FLAG_SYSTEM != 0) "Система" else "Другое"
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
