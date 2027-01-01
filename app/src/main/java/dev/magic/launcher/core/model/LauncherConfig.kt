package dev.magic.launcher.core.model

import kotlinx.serialization.Serializable

enum class PageEffect { DEFAULT, DEPTH, CUBE_IN, CUBE_OUT, PARALLAX_CARD, STACK, ACCORDION }
enum class IndicatorStyle { DOTS, PILL, LINE, NUMBERS, HIDDEN }
enum class IndicatorPosition { ABOVE_DOCK, BOTTOM }
enum class IconShape { SQUIRCLE, CIRCLE, ROUNDED, TEARDROP, HEXAGON, NONE }
enum class LabelColor { AUTO, WHITE, BLACK, CUSTOM }
enum class BadgeMode { OFF, DOT, COUNTER }
enum class BadgeCorner { TOP_END, TOP_START }
enum class BadgeColor { ACCENT, RED, ICON }
enum class Surface { GLASS, TRANSLUCENT, SOLID, TRANSPARENT }
enum class DockStyle { TRANSPARENT, FROSTED, TINTED, GRADIENT }
enum class DrawerMode { DISABLED, GRID, LIST, PAGED }
enum class ColorMode { WALLPAPER, OLED, LIGHT_GLASS, CUSTOM }
enum class ClockLayout { HORIZONTAL, STACKED, MINIMAL, STATUS }
enum class GestureTrigger { SWIPE_UP, SWIPE_DOWN, DOUBLE_TAP, PINCH_IN, PINCH_OUT, HOME }
enum class ActionType { NONE, DRAWER, SEARCH, NOTIFICATIONS, QUICK_SETTINGS, LOCK, EDIT_MODE, SETTINGS, APP }
enum class ItemType { APP, SHORTCUT, FOLDER, WIDGET, SMART_STACK }
enum class FolderSize { SMALL, LARGE_2X2, LARGE_2X1 }

@Serializable data class AppKey(val packageName: String, val activity: String)
@Serializable data class GestureAction(val type: ActionType = ActionType.NONE, val app: AppKey? = null)
@Serializable data class IconPackModel(val packageName: String, val name: String)
@Serializable data class AppOverride(val label: String? = null, val iconPack: String? = null, val iconName: String? = null, val iconUri: String? = null, val hidden: Boolean = false)
@Serializable data class FolderModel(val title: String = "", val size: FolderSize = FolderSize.SMALL, val apps: List<AppKey> = emptyList())
@Serializable data class WorkspaceItem(
    val id: String, val type: ItemType, val page: Int, val column: Int, val row: Int, val spanX: Int = 1, val spanY: Int = 1,
    val app: AppKey? = null, val shortcutId: String? = null, val folder: FolderModel? = null, val widgetId: Int? = null, val stack: List<String> = emptyList(),
    val alpha: Float? = null, val radius: Float? = null, val inset: Float = 4f, val frame: Boolean = true, val style: ClockLayout? = null
)

@Serializable data class GridConfig(val columns: Int = 5, val rows: Int = 6, val paddingH: Float = 14f, val paddingV: Float = 12f, val gapH: Float = 8f, val gapV: Float = 8f)
@Serializable data class PagerConfig(val loop: Boolean = false, val homePage: Int = 0, val pageCount: Int = 2, val effect: PageEffect = PageEffect.DEFAULT, val wallpaperParallax: Float = .5f)
@Serializable data class IndicatorConfig(val style: IndicatorStyle = IndicatorStyle.PILL, val position: IndicatorPosition = IndicatorPosition.ABOVE_DOCK, val scrubbing: Boolean = true, val dotSize: Float = 6f)
@Serializable data class IconConfig(val shape: IconShape = IconShape.SQUIRCLE, val corner: Float = .28f, val size: Float = 56f, val backgroundScale: Float = 1f, val uniformBacking: Boolean = true, val iconPack: String? = null, val themed: Boolean = true)
@Serializable data class LabelConfig(val onHome: Boolean = true, val inDock: Boolean = false, val inFolders: Boolean = true, val size: Float = 12f, val weight: Int = 400, val maxLines: Int = 1, val color: LabelColor = LabelColor.AUTO, val customColor: Long = 0xFFFFFFFF, val shadow: Boolean = true)
@Serializable data class BadgeConfig(val mode: BadgeMode = BadgeMode.DOT, val corner: BadgeCorner = BadgeCorner.TOP_END, val color: BadgeColor = BadgeColor.ACCENT)
@Serializable data class FolderConfig(val background: Surface = Surface.GLASS, val radius: Float = 24f, val strokeWidth: Float = .8f, val strokeAlpha: Float = .18f, val previewColumns: Int = 3, val expandedColumns: Int = 3)
@Serializable data class DockConfig(val enabled: Boolean = true, val floating: Boolean = true, val slots: Int = 4, val height: Float = 84f, val bottomPadding: Float = 10f, val sidePadding: Float = 14f, val radius: Float = 32f, val style: DockStyle = DockStyle.FROSTED, val pinned: List<String> = emptyList())
@Serializable data class DrawerConfig(val mode: DrawerMode = DrawerMode.GRID, val columns: Int = 4, val categories: Boolean = true, val alphabetScroller: Boolean = true, val haptics: Boolean = true, val lockHidden: Boolean = false, val calculator: Boolean = true, val homeApps: Boolean = true, val folders: Boolean = true, val webSearchUrl: String = "https://www.google.com/search?q=")
@Serializable data class WidgetConfig(val clockLayout: ClockLayout = ClockLayout.STACKED, val frameThirdParty: Boolean = true, val hubApps: List<AppKey> = emptyList(), val stackIndicator: Boolean = true)
@Serializable data class AnimationConfig(val speed: Float = 1f, val damping: Float = .82f, val stiffness: Float = 420f, val pressScale: Float = .92f)
@Serializable data class GlassConfig(val blurRadius: Float = 24f, val alpha: Float = .28f, val strokeWidth: Float = .8f, val strokeAlpha: Float = .2f, val cardRadius: Float = 24f, val performanceMode: Boolean = false)
@Serializable data class ThemeConfig(val mode: ColorMode = ColorMode.WALLPAPER, val accent: Long = 0xFF3D7BFF, val presetName: String = "Default")

@Serializable data class LauncherConfig(
    val grid: GridConfig = GridConfig(), val pager: PagerConfig = PagerConfig(), val indicator: IndicatorConfig = IndicatorConfig(),
    val icons: IconConfig = IconConfig(), val labels: LabelConfig = LabelConfig(), val badges: BadgeConfig = BadgeConfig(),
    val folders: FolderConfig = FolderConfig(), val dock: DockConfig = DockConfig(), val drawer: DrawerConfig = DrawerConfig(),
    val widgets: WidgetConfig = WidgetConfig(), val animation: AnimationConfig = AnimationConfig(), val glass: GlassConfig = GlassConfig(),
    val theme: ThemeConfig = ThemeConfig(), val overrides: Map<String, AppOverride> = emptyMap(),
    val gestures: Map<GestureTrigger, GestureAction> = mapOf(
        GestureTrigger.SWIPE_UP to GestureAction(ActionType.DRAWER), GestureTrigger.SWIPE_DOWN to GestureAction(ActionType.SEARCH),
        GestureTrigger.DOUBLE_TAP to GestureAction(ActionType.QUICK_SETTINGS))
)
