package dev.magic.launcher.core.theme

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import dev.magic.launcher.core.model.*
import kotlin.math.*

data class MagicTokens(val accent: Color, val glass: Color, val stroke: Color, val text: Color, val menu: Color)

fun magicTokens(context: Context, c: LauncherConfig): MagicTokens {
    val wall = if (c.theme.mode == ColorMode.WALLPAPER && Build.VERSION.SDK_INT >= 27)
        WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb() else null
    val light = c.theme.mode == ColorMode.LIGHT_GLASS
    val base = if (light) Color.White else if (c.theme.mode == ColorMode.OLED) Color(0xFF141414) else Color(0xFF20242C)
    val extra = if (c.glass.performanceMode || Build.VERSION.SDK_INT < 31) .2f else 0f
    val accent = wall?.let { Color(it) } ?: Color(c.theme.accent)
    val tinted = lerp(base, accent, if (light) .15f else .28f)
    return MagicTokens(accent, tinted.copy(alpha = c.glass.alpha + extra),
        Color.White.copy(alpha = c.glass.strokeAlpha), if (light) Color(0xFF16181C) else Color.White, tinted.copy(alpha = .96f))
}

object Squircle : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        for (i in 0..96) {
            val t = i / 96f * 2f * PI.toFloat()
            val x = size.width / 2 * (1 + sign(cos(t)) * abs(cos(t)).pow(.5f))
            val y = size.height / 2 * (1 + sign(sin(t)) * abs(sin(t)).pow(.5f))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

fun iconShape(c: IconConfig): Shape = when (c.shape) {
    IconShape.SQUIRCLE -> Squircle
    IconShape.CIRCLE -> CircleShape
    IconShape.ROUNDED -> RoundedCornerShape((c.corner * 100).toInt())
    IconShape.TEARDROP -> RoundedCornerShape(50, 50, 12, 50)
    IconShape.HEXAGON -> CutCornerShape(25)
    IconShape.NONE -> RectangleShape
}

fun Modifier.glass(t: MagicTokens, shape: Shape, strokeWidth: Float) =
    clip(shape).background(t.glass).border(strokeWidth.dp, t.stroke, shape)

/** Blur of a background layer only; a no-op below Android 12. */
fun Modifier.layerBlur(c: GlassConfig, active: Boolean) =
    if (active && !c.performanceMode && Build.VERSION.SDK_INT >= 31) blur(c.blurRadius.dp, BlurredEdgeTreatment.Unbounded) else this
