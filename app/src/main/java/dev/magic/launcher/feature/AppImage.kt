package dev.magic.launcher.feature

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import dev.magic.launcher.core.model.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import dev.magic.launcher.core.data.AppModel
import dev.magic.launcher.core.theme.iconShape

/** Background and glyph colors of themed icons; null keeps the original icons. */
val LocalIconColors = compositionLocalOf<Pair<Color, Color>?> { null }

val LocalBadges = compositionLocalOf<Pair<BadgeConfig, Map<String, Int>>> { BadgeConfig() to emptyMap() }

@Composable
fun AppImage(app: AppModel, icons: IconConfig, modifier: Modifier) {
    val colors = LocalIconColors.current
    val (badge, counts) = LocalBadges.current
    val count = counts[app.key.packageName] ?: 0
    Box(modifier) {
        val shaped = Modifier.fillMaxSize().clip(iconShape(icons))
        if (colors == null) Image(app.icon, app.label, shaped)
        else Box(shaped.background(colors.first)) {
            Image(app.glyph, app.label, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(colors.second))
        }
        if (count > 0 && badge.mode != BadgeMode.OFF) Box(
            Modifier.align(if (badge.corner == BadgeCorner.TOP_END) Alignment.TopEnd else Alignment.TopStart)
                .size(if (badge.mode == BadgeMode.DOT) 12.dp else 18.dp).background(Color(0xFFE5484D), CircleShape), Alignment.Center) {
            if (badge.mode == BadgeMode.COUNTER) BasicText(if (count > 99) "99" else "$count", style = TextStyle(Color.White, 10.sp))
        }
    }
}
