package dev.magic.launcher.core.data

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import dev.magic.launcher.core.model.IconPackModel
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

object IconPackParser {
    fun installed(context: Context): List<IconPackModel> = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")
        .flatMap { context.packageManager.queryIntentActivities(Intent(it), 0) }
        .map { IconPackModel(it.activityInfo.packageName, it.loadLabel(context.packageManager).toString()) }
        .distinctBy { it.packageName }

    /** "package/activity" to icon, read from the pack's appfilter.xml. */
    @Suppress("DiscouragedApi")
    fun load(context: Context, pack: String): (String) -> Drawable? = runCatching {
        val res = context.packageManager.getResourcesForApplication(pack)
        val id = res.getIdentifier("appfilter", "xml", pack)
        val parser: XmlPullParser = if (id != 0) res.getXml(id)
            else XmlPullParserFactory.newInstance().newPullParser().apply { setInput(res.assets.open("appfilter.xml"), "utf-8") }
        val map = HashMap<String, String>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
            val component = parser.getAttributeValue(null, "component") ?: continue
            val drawable = parser.getAttributeValue(null, "drawable") ?: continue
            val key = component.substringAfter('{').substringBefore('}')
            val full = if (key.substringAfter('/').startsWith(".")) key.replace("/", "/" + key.substringBefore('/')) else key
            map[full] = drawable
        }
        val find: (String) -> Drawable? = { key ->
            map[key]?.let { res.getIdentifier(it, "drawable", pack) }?.takeIf { it != 0 }?.let { res.getDrawable(it, null) }
        }
        find
    }.getOrDefault({ _ -> null })
}
