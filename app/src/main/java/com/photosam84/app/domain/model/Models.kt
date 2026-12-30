package com.photosam84.app.domain.model

import android.graphics.Bitmap
import androidx.annotation.StringRes
import com.photosam84.app.R

enum class BlendMode(val psdKey: String) {
    NORMAL("norm"),
    MULTIPLY("mul "),
    SCREEN("scrn"),
    OVERLAY("over"),
    SOFT_LIGHT("sLit"),
    HARD_LIGHT("hLit"),
    DIFFERENCE("diff"),
    COLOR_DODGE("div "),
    COLOR_BURN("idiv"),
    LIGHTEN("lite"),
    DARKEN("dark"),
    LINEAR_DODGE("lddg"),
    EXCLUSION("smud"),
    HUE("hue "),
    SATURATION("sat "),
    COLOR("colr"),
    LUMINOSITY("lum ");

    companion object {
        fun fromPsd(key: String): BlendMode = entries.firstOrNull { it.psdKey == key } ?: NORMAL
    }
}

enum class LayerKind { RASTER, TEXT, GROUP }

enum class Tool {
    BRUSH, ERASER, SMUDGE, CLONE, HEAL, EYEDROPPER, FILL, GRADIENT,
    TEXT, SHAPE, SELECT_RECT, SELECT_ELLIPSE, LASSO, WAND, TRANSFORM, CROP, AI_CUTOUT
}

fun Tool.isSelectionTool(): Boolean =
    this == Tool.SELECT_RECT || this == Tool.SELECT_ELLIPSE || this == Tool.LASSO || this == Tool.WAND || this == Tool.AI_CUTOUT

fun Tool.isPaintTool(): Boolean =
    this == Tool.BRUSH || this == Tool.ERASER || this == Tool.SMUDGE || this == Tool.CLONE || this == Tool.HEAL

enum class BrushType { ROUND, CALLIGRAPHY, TEXTURE, AIRBRUSH, SPRAY }

data class BrushSettings(
    val type: BrushType = BrushType.ROUND,
    val size: Float = 48f,
    val hardness: Float = 0.7f,
    val opacity: Float = 0.9f,
    val flow: Float = 0.8f,
    val spacing: Float = 0.22f,
    val jitter: Float = 0f,
    val stabilizer: Float = 0.35f,
    val pressureSize: Boolean = true,
    val pressureOpacity: Boolean = false,
    val paintTarget: PaintTarget = PaintTarget.LAYER
)

enum class PaintTarget { LAYER, MASK }

enum class ShapeType { RECT, ELLIPSE, LINE, ARROW, STAR, POLYGON, HEART, BUBBLE }

enum class GradientType { LINEAR, RADIAL, ANGLE, REFLECTED, DIAMOND }

enum class FontChoice(val familyName: String) {
    SANS("sans-serif"), SANS_BOLD("sans-serif"), SANS_BLACK("sans-serif-black"),
    SANS_LIGHT("sans-serif-light"), SERIF("serif"), SERIF_BOLD("serif"),
    MONO("monospace"), CURSIVE("cursive"), CONDENSED("sans-serif-condensed"),
    MEDIUM("sans-serif-medium")
}

data class TextData(
    val text: String = "",
    val font: FontChoice = FontChoice.SANS,
    val fontSize: Float = 96f,
    val color: Int = 0xFF101820.toInt(),
    val letterSpacing: Float = 0f,
    val lineHeight: Float = 1.2f,
    val align: Int = 0,
    val outlineWidth: Float = 0f,
    val outlineColor: Int = 0xFF000000.toInt(),
    val shadow: Boolean = false,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val x: Float = 0f,
    val y: Float = 0f
)

data class FilterParam(
    val key: String,
    @StringRes val label: Int,
    val min: Float,
    val max: Float,
    val default: Float,
    val step: Float = 1f
)

enum class FilterType(@StringRes val titleRes: Int, val params: List<FilterParam>) {
    BRIGHTNESS(R.string.filter_brightness, listOf(FilterParam("amount", R.string.filter_amount, -100f, 100f, 0f, 1f))),
    CONTRAST(R.string.filter_contrast, listOf(FilterParam("amount", R.string.filter_amount, -100f, 100f, 0f, 1f))),
    EXPOSURE(R.string.filter_exposure, listOf(FilterParam("amount", R.string.filter_amount, -2f, 2f, 0f, 0.05f))),
    GAMMA(R.string.filter_gamma, listOf(FilterParam("amount", R.string.filter_amount, 0.2f, 3f, 1f, 0.02f))),
    SATURATION(R.string.filter_saturation, listOf(FilterParam("amount", R.string.filter_amount, -100f, 100f, 0f, 1f))),
    HUE(R.string.filter_hue, listOf(FilterParam("amount", R.string.filter_amount, -180f, 180f, 0f, 1f))),
    TEMPERATURE(R.string.filter_temperature, listOf(FilterParam("amount", R.string.filter_amount, -100f, 100f, 0f, 1f))),
    TINT(R.string.filter_tint, listOf(FilterParam("amount", R.string.filter_amount, -100f, 100f, 0f, 1f))),
    COLOR_BALANCE(
        R.string.filter_color_balance,
        listOf(
            FilterParam("red", R.string.filter_red, -100f, 100f, 0f, 1f),
            FilterParam("green", R.string.filter_green, -100f, 100f, 0f, 1f),
            FilterParam("blue", R.string.filter_blue, -100f, 100f, 0f, 1f)
        )
    ),
    VIGNETTE(
        R.string.filter_vignette,
        listOf(
            FilterParam("amount", R.string.filter_amount, 0f, 100f, 40f, 1f),
            FilterParam("softness", R.string.filter_softness, 5f, 100f, 50f, 1f)
        )
    ),
    GRAIN(R.string.filter_grain, listOf(FilterParam("amount", R.string.filter_amount, 0f, 100f, 30f, 1f))),
    BLUR(R.string.filter_blur, listOf(FilterParam("amount", R.string.filter_radius, 0f, 24f, 6f, 0.5f))),
    SHARPEN(R.string.filter_sharpen, listOf(FilterParam("amount", R.string.filter_amount, 0f, 200f, 80f, 1f))),
    PIXELATE(R.string.filter_pixelate, listOf(FilterParam("amount", R.string.filter_cells, 2f, 128f, 16f, 1f))),
    POSTERIZE(R.string.filter_posterize, listOf(FilterParam("amount", R.string.filter_levels, 2f, 16f, 6f, 1f))),
    INVERT(R.string.filter_invert, listOf(FilterParam("amount", R.string.filter_mix, 0f, 100f, 100f, 1f))),
    GRAYSCALE(R.string.filter_grayscale, listOf(FilterParam("amount", R.string.filter_amount, 0f, 100f, 100f, 1f))),
    SEPIA(R.string.filter_sepia, listOf(FilterParam("amount", R.string.filter_amount, 0f, 100f, 100f, 1f))),
    DUOTONE(
        R.string.filter_duotone,
        listOf(
            FilterParam("amount", R.string.filter_amount, 0f, 100f, 100f, 1f),
            FilterParam("dark", R.string.filter_dark_hue, 0f, 360f, 205f, 1f),
            FilterParam("light", R.string.filter_light_hue, 0f, 360f, 35f, 1f)
        )
    ),
    GLOW(R.string.filter_glow, listOf(FilterParam("amount", R.string.filter_amount, 0f, 100f, 55f, 1f))),
    CHROMATIC(R.string.filter_chromatic, listOf(FilterParam("amount", R.string.filter_amount, 0f, 24f, 6f, 0.5f))),
    HALFTONE(R.string.filter_halftone, listOf(FilterParam("amount", R.string.filter_cells, 2f, 24f, 8f, 1f))),
    GLITCH(R.string.filter_glitch, listOf(FilterParam("amount", R.string.filter_amount, 0f, 100f, 45f, 1f))),
    COMIC(R.string.filter_comic, listOf(FilterParam("amount", R.string.filter_amount, 0f, 100f, 75f, 1f)))
}

data class SmartFilter(
    val id: String,
    val type: FilterType,
    val values: Map<String, Float> = type.params.associate { it.key to it.default },
    val enabled: Boolean = true
) {
    fun value(key: String): Float = values[key] ?: type.params.firstOrNull { it.key == key }?.default ?: 0f
    fun withValue(key: String, v: Float): SmartFilter = copy(values = values + (key to v))
}

/** One-tap look: a named stack of smart filters that stays fully editable afterwards. */
data class LookPreset(@StringRes val nameRes: Int, val filters: List<Pair<FilterType, Map<String, Float>>>)

object LookPresets {
    private fun f(type: FilterType, vararg v: Pair<String, Float>): Pair<FilterType, Map<String, Float>> = type to v.toMap()

    val ALL: List<LookPreset> = listOf(
        LookPreset(R.string.look_vintage, listOf(
            f(FilterType.SEPIA, "amount" to 45f),
            f(FilterType.SATURATION, "amount" to -18f),
            f(FilterType.TEMPERATURE, "amount" to 14f),
            f(FilterType.CONTRAST, "amount" to -8f),
            f(FilterType.VIGNETTE, "amount" to 55f, "softness" to 45f),
            f(FilterType.GRAIN, "amount" to 22f)
        )),
        LookPreset(R.string.look_bw, listOf(
            f(FilterType.GRAYSCALE, "amount" to 100f),
            f(FilterType.CONTRAST, "amount" to 22f),
            f(FilterType.GRAIN, "amount" to 14f),
            f(FilterType.VIGNETTE, "amount" to 30f)
        )),
        LookPreset(R.string.look_cinema, listOf(
            f(FilterType.CONTRAST, "amount" to 18f),
            f(FilterType.TEMPERATURE, "amount" to 10f),
            f(FilterType.TINT, "amount" to -8f),
            f(FilterType.COLOR_BALANCE, "red" to 8f, "blue" to -10f),
            f(FilterType.VIGNETTE, "amount" to 35f),
            f(FilterType.GRAIN, "amount" to 10f),
            f(FilterType.GLOW, "amount" to 25f)
        )),
        LookPreset(R.string.look_polaroid, listOf(
            f(FilterType.SEPIA, "amount" to 25f),
            f(FilterType.GAMMA, "amount" to 1.1f),
            f(FilterType.SATURATION, "amount" to 12f),
            f(FilterType.BRIGHTNESS, "amount" to 4f),
            f(FilterType.VIGNETTE, "amount" to 40f),
            f(FilterType.GLOW, "amount" to 35f)
        )),
        LookPreset(R.string.look_neon, listOf(
            f(FilterType.SATURATION, "amount" to 45f),
            f(FilterType.HUE, "amount" to -12f),
            f(FilterType.CONTRAST, "amount" to 15f),
            f(FilterType.GLOW, "amount" to 70f),
            f(FilterType.CHROMATIC, "amount" to 4f),
            f(FilterType.VIGNETTE, "amount" to 25f)
        )),
        LookPreset(R.string.look_pastel, listOf(
            f(FilterType.EXPOSURE, "amount" to 0.2f),
            f(FilterType.BRIGHTNESS, "amount" to 8f),
            f(FilterType.CONTRAST, "amount" to -20f),
            f(FilterType.SATURATION, "amount" to -18f),
            f(FilterType.GLOW, "amount" to 30f)
        )),
        LookPreset(R.string.look_night, listOf(
            f(FilterType.EXPOSURE, "amount" to -0.4f),
            f(FilterType.CONTRAST, "amount" to 20f),
            f(FilterType.TEMPERATURE, "amount" to -25f),
            f(FilterType.SATURATION, "amount" to -15f),
            f(FilterType.VIGNETTE, "amount" to 55f),
            f(FilterType.GRAIN, "amount" to 20f)
        )),
        LookPreset(R.string.look_fade, listOf(
            f(FilterType.CONTRAST, "amount" to -30f),
            f(FilterType.BRIGHTNESS, "amount" to 6f),
            f(FilterType.GAMMA, "amount" to 0.9f),
            f(FilterType.SATURATION, "amount" to -15f)
        )),
        LookPreset(R.string.look_comic, listOf(
            f(FilterType.COMIC, "amount" to 85f),
            f(FilterType.SATURATION, "amount" to 28f),
            f(FilterType.CONTRAST, "amount" to 12f)
        )),
        LookPreset(R.string.look_news, listOf(
            f(FilterType.HALFTONE, "amount" to 8f),
            f(FilterType.GRAYSCALE, "amount" to 100f),
            f(FilterType.CONTRAST, "amount" to 12f)
        )),
        LookPreset(R.string.look_vhs, listOf(
            f(FilterType.GLITCH, "amount" to 55f),
            f(FilterType.CHROMATIC, "amount" to 6f),
            f(FilterType.SATURATION, "amount" to 18f),
            f(FilterType.GRAIN, "amount" to 22f)
        )),
        LookPreset(R.string.look_cyber, listOf(
            f(FilterType.DUOTONE, "amount" to 100f, "dark" to 205f, "light" to 175f),
            f(FilterType.CONTRAST, "amount" to 18f),
            f(FilterType.GLOW, "amount" to 30f)
        ))
    )
}

data class LayerTransform(
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotation: Float = 0f,
    val tx: Float = 0f,
    val ty: Float = 0f,
    val flipH: Boolean = false,
    val flipV: Boolean = false
) {
    val isIdentity: Boolean
        get() = scaleX == 1f && scaleY == 1f && rotation == 0f && tx == 0f && ty == 0f && !flipH && !flipV
}

class Layer(
    val id: String,
    var name: String,
    var kind: LayerKind = LayerKind.RASTER,
    var visible: Boolean = true,
    var opacity: Float = 1f,
    var blendMode: BlendMode = BlendMode.NORMAL,
    var bitmap: Bitmap? = null,
    var mask: Bitmap? = null,
    var maskEnabled: Boolean = true,
    var clipped: Boolean = false,
    var smartFilters: MutableList<SmartFilter> = mutableListOf(),
    var textData: TextData? = null,
    var bitmapVersion: Int = 0,
    var maskVersion: Int = 0,
    var filterVersion: Int = 0,
    val isBackground: Boolean = false,
    var effectsEnabled: Boolean = true
) {
    var transform: LayerTransform = LayerTransform()
}

enum class DocumentKind { IMAGE, PDF, TEXT }

class Document(
    var name: String,
    var width: Int,
    var height: Int,
    var dpi: Int = 72,
    val kind: DocumentKind = DocumentKind.IMAGE,
    var layers: MutableList<Layer> = mutableListOf(),
    var activeLayerId: String? = null,
    var pdfPageCount: Int = 0,
    var pdfPageIndex: Int = 0,
    var sourceText: String? = null,
    var sourceUri: String? = null,
    var backgroundArgb: Int = 0xFFFFFFFF.toInt()
) {
    fun activeLayer(): Layer? = layers.firstOrNull { it.id == activeLayerId } ?: layers.lastOrNull()
    fun layerById(id: String): Layer? = layers.firstOrNull { it.id == id }
}

data class LayerUi(
    val id: String,
    val name: String,
    val kind: LayerKind,
    val visible: Boolean,
    val opacity: Float,
    val blendMode: BlendMode,
    val hasMask: Boolean,
    val maskEnabled: Boolean,
    val clipped: Boolean,
    val filterCount: Int,
    val isBackground: Boolean,
    val textData: TextData?,
    val isActive: Boolean,
    val thumbnail: Bitmap?
)

data class HistoryUi(val id: Long, val label: String)

data class DocumentInfo(val name: String, val path: String, val mime: String, val timestamp: Long, val width: Int, val height: Int)

data class RecentItem(
    val name: String,
    val path: String,
    val kind: String,
    val timestamp: Long,
    val width: Int,
    val height: Int,
    val thumbPath: String?
)

data class ExportOptions(
    val format: String = "PNG",
    val quality: Int = 92,
    val metadata: Boolean = false,
    val watermark: String? = null
)

data class ProjectData(
    val name: String,
    val width: Int,
    val height: Int,
    val dpi: Int,
    val kind: DocumentKind,
    val layers: List<Layer>,
    val activeLayerId: String?,
    val sourceText: String?
)
