package dev.magic.launcher.feature

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import dev.magic.launcher.core.data.AppModel
import dev.magic.launcher.core.model.IconConfig
import dev.magic.launcher.core.theme.iconShape

/** Background and glyph colors of themed icons; null keeps the original icons. */
val LocalIconColors = compositionLocalOf<Pair<Color, Color>?> { null }

@Composable
fun AppImage(app: AppModel, icons: IconConfig, modifier: Modifier) {
    val colors = LocalIconColors.current
    val shaped = modifier.clip(iconShape(icons))
    if (colors == null) Image(app.icon, app.label, shaped)
    else Box(shaped.background(colors.first)) {
        Image(app.glyph, app.label, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(colors.second))
    }
}
