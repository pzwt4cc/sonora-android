package io.github.pzwt4cc.sonora_android.ui

import android.graphics.Bitmap
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.pzwt4cc.sonora_android.i18n.Stage3Strings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

@Immutable
internal data class SonoraPalette(
    val background: Color,
    val popover: Color,
    val surface: Color,
    val muted: Color,
    val border: Color,
    val rowDivider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val primary: Color,
    val onPrimary: Color,
    val progressBar: Color,
    val tableActive: Color,
    val danger: Color,
    val isDark: Boolean,
)

@Immutable
internal data class CoverTint(
    val hueDeg: Float,
    val sat: Float,
    val lightness: Float = 0.5f,
    val secondaryHueDeg: Float? = null,
    val secondarySat: Float = 0f,
    val secondaryLightness: Float = 0.5f,
)

internal enum class ThemeKindOption(val id: String) {
    System("system"),
    Dark("dark"),
    Light("light");

    fun label(s3: Stage3Strings): String = when (this) {
        System -> s3.themeSystem
        Dark -> s3.themeDark
        Light -> s3.themeLight
    }
}

@Immutable
internal data class BundledThemeVariant(
    val id: String,
    val familyId: String,
    val name: String,
    val title: String,
    val palette: SonoraPalette,
)

@Immutable
internal data class BundledThemeFamily(
    val id: String,
    val name: String,
    val variants: List<BundledThemeVariant>,
)

internal val SonoraDarkPalette = SonoraPalette(
    background = Color(0xFF0B0B0B),
    popover = Color(0xFF141414),
    surface = Color(0xFF171717),
    muted = Color(0xFF262626),
    border = Color(0x66505050),
    rowDivider = Color(0xB3262626),
    textPrimary = Color(0xFFFAFAFA),
    textSecondary = Color(0xFF919191),
    textMuted = Color(0xFF8A8A8A),
    primary = Color(0xFFFAFAFA),
    onPrimary = Color(0xFF171717),
    progressBar = Color(0xFFF5F5F5),
    tableActive = Color(0x331E40AF),
    danger = Color(0xFF7F1D1D),
    isDark = true,
)

internal val SonoraLightPalette = SonoraPalette(
    background = Color(0xFFFAFAFA),
    popover = Color(0xFFFFFFFF),
    surface = Color(0xFFF5F5F5),
    muted = Color(0xFFE5E5E5),
    border = Color(0x669B9B9B),
    rowDivider = Color(0xB3D4D4D4),
    textPrimary = Color(0xFF171717),
    textSecondary = Color(0xFF5E5E5E),
    textMuted = Color(0xFF666666),
    primary = Color(0xFF171717),
    onPrimary = Color(0xFFFAFAFA),
    progressBar = Color(0xFF262626),
    tableActive = Color(0x1F2563EB),
    danger = Color(0xFFB91C1C),
    isDark = false,
)

internal val BUNDLED_THEME_VARIANTS: List<BundledThemeVariant> = listOf(
    BundledThemeVariant(
        id = "catppuccin/latte",
        familyId = "catppuccin",
        name = "Latte",
        title = "Catppuccin Latte",
        palette = SonoraPalette(
            background = Color(0xFFEFF1F5),
            popover = Color(0xFFEFF1F5),
            surface = Color(0xFFE6E9EF),
            muted = Color(0xFFCED2DB),
            border = Color(0x66ACB0BE),
            rowDivider = Color(0xB3CCD0DA),
            textPrimary = Color(0xFF484B64),
            textSecondary = Color(0xFF53556D),
            textMuted = Color(0xFF5C5F77),
            primary = Color(0xFF8839EF),
            onPrimary = Color(0xFFEFF1F5),
            progressBar = Color(0xFF8839EF),
            tableActive = Color(0xFF8839EF).copy(alpha = 0.22f),
            danger = Color(0xFFD20F39),
            isDark = false,
        ),
    ),
    BundledThemeVariant(
        id = "catppuccin/frappe",
        familyId = "catppuccin",
        name = "Frappé",
        title = "Catppuccin Frappé",
        palette = SonoraPalette(
            background = Color(0xFF303446),
            popover = Color(0xFF292C3C),
            surface = Color(0xFF414559),
            muted = Color(0xFF494E63),
            border = Color(0x66626880),
            rowDivider = Color(0xB3414559),
            textPrimary = Color(0xFFC6D0F5),
            textSecondary = Color(0xFFB5BFE2),
            textMuted = Color(0xFFA5ADCE),
            primary = Color(0xFFCA9EE6),
            onPrimary = Color(0xFF232634),
            progressBar = Color(0xFFCA9EE6),
            tableActive = Color(0xFFCA9EE6).copy(alpha = 0.22f),
            danger = Color(0xFFE78284),
            isDark = true,
        ),
    ),
    BundledThemeVariant(
        id = "catppuccin/macchiato",
        familyId = "catppuccin",
        name = "Macchiato",
        title = "Catppuccin Macchiato",
        palette = SonoraPalette(
            background = Color(0xFF24273A),
            popover = Color(0xFF1E2030),
            surface = Color(0xFF363A4F),
            muted = Color(0xFF3F4258),
            border = Color(0x665B6078),
            rowDivider = Color(0xB3363A4F),
            textPrimary = Color(0xFFCAD3F5),
            textSecondary = Color(0xFFA6AFCD),
            textMuted = Color(0xFF939AB7),
            primary = Color(0xFFC6A0F6),
            onPrimary = Color(0xFF181926),
            progressBar = Color(0xFFC6A0F6),
            tableActive = Color(0xFFC6A0F6).copy(alpha = 0.22f),
            danger = Color(0xFFED8796),
            isDark = true,
        ),
    ),
    BundledThemeVariant(
        id = "catppuccin/mocha",
        familyId = "catppuccin",
        name = "Mocha",
        title = "Catppuccin Mocha",
        palette = SonoraPalette(
            background = Color(0xFF1E1E2E),
            popover = Color(0xFF181825),
            surface = Color(0xFF313244),
            muted = Color(0xFF3F4153),
            border = Color(0x66585B70),
            rowDivider = Color(0xB3313244),
            textPrimary = Color(0xFFCDD6F4),
            textSecondary = Color(0xFFA6ADC8),
            textMuted = Color(0xFF9399B2),
            primary = Color(0xFFCBA6F7),
            onPrimary = Color(0xFF11111B),
            progressBar = Color(0xFFCBA6F7),
            tableActive = Color(0xFFCBA6F7).copy(alpha = 0.22f),
            danger = Color(0xFFF38BA8),
            isDark = true,
        ),
    ),
    BundledThemeVariant(
        id = "rose-pine/main",
        familyId = "rose-pine",
        name = "Main",
        title = "Rosé Pine Main",
        palette = SonoraPalette(
            background = Color(0xFF191724),
            popover = Color(0xFF26233A),
            surface = Color(0xFF1F1D2E),
            muted = Color(0xFF383549),
            border = Color(0x66524F67),
            rowDivider = Color(0xB3403D52),
            textPrimary = Color(0xFFE0DEF4),
            textSecondary = Color(0xFFAEACC3),
            textMuted = Color(0xFF908CAA),
            primary = Color(0xFFC4A7E7),
            onPrimary = Color(0xFF191724),
            progressBar = Color(0xFFC4A7E7),
            tableActive = Color(0xFFC4A7E7).copy(alpha = 0.22f),
            danger = Color(0xFFEB6F92),
            isDark = true,
        ),
    ),
    BundledThemeVariant(
        id = "rose-pine/moon",
        familyId = "rose-pine",
        name = "Moon",
        title = "Rosé Pine Moon",
        palette = SonoraPalette(
            background = Color(0xFF232136),
            popover = Color(0xFF393552),
            surface = Color(0xFF2A273F),
            muted = Color(0xFF403D56),
            border = Color(0x6656526E),
            rowDivider = Color(0xB344415A),
            textPrimary = Color(0xFFEEEDF9),
            textSecondary = Color(0xFFC4C2D3),
            textMuted = Color(0xFF908CAA),
            primary = Color(0xFFC4A7E7),
            onPrimary = Color(0xFF232136),
            progressBar = Color(0xFFC4A7E7),
            tableActive = Color(0xFFC4A7E7).copy(alpha = 0.22f),
            danger = Color(0xFFEB6F92),
            isDark = true,
        ),
    ),
    BundledThemeVariant(
        id = "rose-pine/dawn",
        familyId = "rose-pine",
        name = "Dawn",
        title = "Rosé Pine Dawn",
        palette = SonoraPalette(
            background = Color(0xFFFAF4ED),
            popover = Color(0xFFF2E9E1),
            surface = Color(0xFFFFFAF3),
            muted = Color(0xFFDFDAD9),
            border = Color(0x66CECACD),
            rowDivider = Color(0xB3DFDAD9),
            textPrimary = Color(0xFF514C71),
            textSecondary = Color(0xFF5D5976),
            textMuted = Color(0xFF797593),
            primary = Color(0xFF82699E),
            onPrimary = Color(0xFFFFFAF3),
            progressBar = Color(0xFF907AA9),
            tableActive = Color(0xFF82699E).copy(alpha = 0.22f),
            danger = Color(0xFFAF5971),
            isDark = false,
        ),
    ),
    BundledThemeVariant(
        id = "gruvbox/dark",
        familyId = "gruvbox",
        name = "Dark",
        title = "Gruvbox Dark",
        palette = SonoraPalette(
            background = Color(0xFF282828),
            popover = Color(0xFF32302F),
            surface = Color(0xFF32302F),
            muted = Color(0xFF3C3836),
            border = Color(0x66665C54),
            rowDivider = Color(0xB33C3836),
            textPrimary = Color(0xFFEBDBB2),
            textSecondary = Color(0xFFC0B197),
            textMuted = Color(0xFFA89984),
            primary = Color(0xFFFE8019),
            onPrimary = Color(0xFF282828),
            progressBar = Color(0xFFFE8019),
            tableActive = Color(0xFFFE8019).copy(alpha = 0.22f),
            danger = Color(0xFFFB4934),
            isDark = true,
        ),
    ),
    BundledThemeVariant(
        id = "gruvbox/dark-hard",
        familyId = "gruvbox",
        name = "Dark Hard",
        title = "Gruvbox Dark Hard",
        palette = SonoraPalette(
            background = Color(0xFF1D2021),
            popover = Color(0xFF282828),
            surface = Color(0xFF282828),
            muted = Color(0xFF3B3735),
            border = Color(0x66665C54),
            rowDivider = Color(0xB33C3836),
            textPrimary = Color(0xFFEBDBB2),
            textSecondary = Color(0xFFB5A893),
            textMuted = Color(0xFFA89984),
            primary = Color(0xFFFE8019),
            onPrimary = Color(0xFF1D2021),
            progressBar = Color(0xFFFE8019),
            tableActive = Color(0xFFFE8019).copy(alpha = 0.22f),
            danger = Color(0xFFFB4934),
            isDark = true,
        ),
    ),
    BundledThemeVariant(
        id = "gruvbox/light",
        familyId = "gruvbox",
        name = "Light",
        title = "Gruvbox Light",
        palette = SonoraPalette(
            background = Color(0xFFFBF1C7),
            popover = Color(0xFFFBF1C7),
            surface = Color(0xFFF2E5BC),
            muted = Color(0xFFEBDBB2),
            border = Color(0x66A89984),
            rowDivider = Color(0xB3D5C4A1),
            textPrimary = Color(0xFF3C3836),
            textSecondary = Color(0xFF5B524B),
            textMuted = Color(0xFF665C54),
            primary = Color(0xFFAF3A03),
            onPrimary = Color(0xFFFBF1C7),
            progressBar = Color(0xFFAF3A03),
            tableActive = Color(0xFFAF3A03).copy(alpha = 0.22f),
            danger = Color(0xFF9D0006),
            isDark = false,
        ),
    ),
    BundledThemeVariant(
        id = "gruvbox/light-hard",
        familyId = "gruvbox",
        name = "Light Hard",
        title = "Gruvbox Light Hard",
        palette = SonoraPalette(
            background = Color(0xFFF9F5D7),
            popover = Color(0xFFF9F5D7),
            surface = Color(0xFFF2E5BC),
            muted = Color(0xFFEBDBB2),
            border = Color(0x66A89984),
            rowDivider = Color(0xB3D5C4A1),
            textPrimary = Color(0xFF3C3836),
            textSecondary = Color(0xFF5B524C),
            textMuted = Color(0xFF665C54),
            primary = Color(0xFFAF3A03),
            onPrimary = Color(0xFFF9F5D7),
            progressBar = Color(0xFFAF3A03),
            tableActive = Color(0xFFAF3A03).copy(alpha = 0.22f),
            danger = Color(0xFF9D0006),
            isDark = false,
        ),
    ),
    BundledThemeVariant(
        id = "solarized/dark",
        familyId = "solarized",
        name = "Dark",
        title = "Solarized Dark",
        palette = SonoraPalette(
            background = Color(0xFF002B36),
            popover = Color(0xFF073642),
            surface = Color(0xFF073642),
            muted = Color(0xFF163F49),
            border = Color(0x66586E75),
            rowDivider = Color(0xB3073642),
            textPrimary = Color(0xFFB2BCBC),
            textSecondary = Color(0xFFA0ACAC),
            textMuted = Color(0xFF839496),
            primary = Color(0xFF268BD2),
            onPrimary = Color(0xFF00212B),
            progressBar = Color(0xFF268BD2),
            tableActive = Color(0xFF268BD2).copy(alpha = 0.22f),
            danger = Color(0xFFDA2825),
            isDark = true,
        ),
    ),
    BundledThemeVariant(
        id = "solarized/light",
        familyId = "solarized",
        name = "Light",
        title = "Solarized Light",
        palette = SonoraPalette(
            background = Color(0xFFFDF6E3),
            popover = Color(0xFFFDF6E3),
            surface = Color(0xFFEEE8D5),
            muted = Color(0xFFDCDACB),
            border = Color(0x6693A1A1),
            rowDivider = Color(0xB3EEE8D5),
            textPrimary = Color(0xFF405055),
            textSecondary = Color(0xFF4B5B60),
            textMuted = Color(0xFF586E75),
            primary = Color(0xFF2076B2),
            onPrimary = Color(0xFFFDF6E3),
            progressBar = Color(0xFF268BD2),
            tableActive = Color(0xFF2076B2).copy(alpha = 0.22f),
            danger = Color(0xFFDA2825),
            isDark = false,
        ),
    ),
    BundledThemeVariant(
        id = "nord",
        familyId = "nord",
        name = "Nord",
        title = "Nord",
        palette = SonoraPalette(
            background = Color(0xFF2E3440),
            popover = Color(0xFF3B4252),
            surface = Color(0xFF3B4252),
            muted = Color(0xFF434C5E),
            border = Color(0x664C566A),
            rowDivider = Color(0xB33B4252),
            textPrimary = Color(0xFFEDF0F5),
            textSecondary = Color(0xFFCBD0D8),
            textMuted = Color(0xFFA0A8B6),
            primary = Color(0xFF88C0D0),
            onPrimary = Color(0xFF2E3440),
            progressBar = Color(0xFF88C0D0),
            tableActive = Color(0xFF88C0D0).copy(alpha = 0.22f),
            danger = Color(0xFFBF616A),
            isDark = true,
        ),
    ),
    BundledThemeVariant(
        id = "dracula",
        familyId = "dracula",
        name = "Dracula",
        title = "Dracula",
        palette = SonoraPalette(
            background = Color(0xFF282A36),
            popover = Color(0xFF21222C),
            surface = Color(0xFF343746),
            muted = Color(0xFF44475A),
            border = Color(0x666272A4),
            rowDivider = Color(0xB3343746),
            textPrimary = Color(0xFFF8F8F2),
            textSecondary = Color(0xFFB4BCCF),
            textMuted = Color(0xFF9EA6BC),
            primary = Color(0xFFBD93F9),
            onPrimary = Color(0xFF282A36),
            progressBar = Color(0xFFBD93F9),
            tableActive = Color(0xFFBD93F9).copy(alpha = 0.22f),
            danger = Color(0xFFFF5555),
            isDark = true,
        ),
    ),
)

internal val BUNDLED_THEME_FAMILIES: List<BundledThemeFamily> = listOf(
    BundledThemeFamily(
        id = "catppuccin",
        name = "Catppuccin",
        variants = BUNDLED_THEME_VARIANTS.filter { it.familyId == "catppuccin" },
    ),
    BundledThemeFamily(
        id = "rose-pine",
        name = "Rosé Pine",
        variants = BUNDLED_THEME_VARIANTS.filter { it.familyId == "rose-pine" },
    ),
    BundledThemeFamily(
        id = "gruvbox",
        name = "Gruvbox",
        variants = BUNDLED_THEME_VARIANTS.filter { it.familyId == "gruvbox" },
    ),
    BundledThemeFamily(
        id = "solarized",
        name = "Solarized",
        variants = BUNDLED_THEME_VARIANTS.filter { it.familyId == "solarized" },
    ),
    BundledThemeFamily(
        id = "nord",
        name = "Nord",
        variants = BUNDLED_THEME_VARIANTS.filter { it.familyId == "nord" },
    ),
    BundledThemeFamily(
        id = "dracula",
        name = "Dracula",
        variants = BUNDLED_THEME_VARIANTS.filter { it.familyId == "dracula" },
    ),
)

internal fun isNeutralThemeId(themeId: String): Boolean =
    themeId == ThemeKindOption.System.id ||
        themeId == ThemeKindOption.Dark.id ||
        themeId == ThemeKindOption.Light.id

internal fun normalizeThemeId(raw: String?): String = when {
    raw == null -> ThemeKindOption.System.id
    isNeutralThemeId(raw) -> raw
    BUNDLED_THEME_VARIANTS.any { it.id == raw } -> raw
    else -> ThemeKindOption.Dark.id
}

internal fun resolvePalette(
    themeId: String,
    systemDark: Boolean,
    adaptiveTheme: Boolean,
    coverTint: CoverTint?,
): SonoraPalette {
    val base = when (themeId) {
        ThemeKindOption.System.id -> if (systemDark) SonoraDarkPalette else SonoraLightPalette
        ThemeKindOption.Dark.id -> SonoraDarkPalette
        ThemeKindOption.Light.id -> SonoraLightPalette
        else -> BUNDLED_THEME_VARIANTS.firstOrNull { it.id == themeId }?.palette ?: SonoraDarkPalette
    }
    return if (isNeutralThemeId(themeId) && adaptiveTheme && coverTint != null) {
        base.tinted(coverTint.hueDeg, coverTint.sat)
    } else {
        base
    }
}

internal fun lerpPalette(from: SonoraPalette, to: SonoraPalette, fraction: Float): SonoraPalette {
    val t = fraction.coerceIn(0f, 1f)
    if (t <= 0f) return from.copy(isDark = to.isDark)
    if (t >= 1f) return to
    return SonoraPalette(
        background = lerp(from.background, to.background, t),
        popover = lerp(from.popover, to.popover, t),
        surface = lerp(from.surface, to.surface, t),
        muted = lerp(from.muted, to.muted, t),
        border = lerp(from.border, to.border, t),
        rowDivider = lerp(from.rowDivider, to.rowDivider, t),
        textPrimary = lerp(from.textPrimary, to.textPrimary, t),
        textSecondary = lerp(from.textSecondary, to.textSecondary, t),
        textMuted = lerp(from.textMuted, to.textMuted, t),
        primary = lerp(from.primary, to.primary, t),
        onPrimary = lerp(from.onPrimary, to.onPrimary, t),
        progressBar = lerp(from.progressBar, to.progressBar, t),
        tableActive = lerp(from.tableActive, to.tableActive, t),
        danger = lerp(from.danger, to.danger, t),
        isDark = to.isDark,
    )
}

private fun colorToHsl(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val l = (maxC + minC) * 0.5f
    val d = maxC - minC
    if (d == 0f) {
        return floatArrayOf(0f, 0f, l)
    }
    val s = d / (1f - abs(2f * l - 1f))
    val h = when (maxC) {
        r -> ((g - b) / d + (if (g < b) 6f else 0f)) * 60f
        g -> ((b - r) / d + 2f) * 60f
        else -> ((r - g) / d + 4f) * 60f
    }
    return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

private fun washColor(base: Color, hueDeg: Float, tintSat: Float, strength: Float): Color {
    val hsl = colorToHsl(base)
    val s = (hsl[1] + tintSat * strength).coerceAtMost(0.7f)
    return Color.hsl(hue = hueDeg, saturation = s, lightness = hsl[2], alpha = base.alpha)
}

private fun relativeLuminance(color: Color): Float {
    fun linear(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * linear(color.red) + 0.7152f * linear(color.green) + 0.0722f * linear(color.blue)
}

private fun wcagContrast(a: Color, b: Color): Float {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}

private fun blendOver(ground: Color, fill: Color): Color {
    val a = fill.alpha
    return Color(
        red = ground.red * (1f - a) + fill.red * a,
        green = ground.green * (1f - a) + fill.green * a,
        blue = ground.blue * (1f - a) + fill.blue * a,
        alpha = 1f,
    )
}

internal fun SonoraPalette.tinted(hueDeg: Float, sat: Float): SonoraPalette {
    val surfaceStrength = 0.5f
    val borderStrength = 0.4f
    val textStrength = 0.12f

    val bg = washColor(background, hueDeg, sat, surfaceStrength)
    val pop = washColor(popover, hueDeg, sat, surfaceStrength)
    val surf = washColor(surface, hueDeg, sat, surfaceStrength)
    val mut = washColor(muted, hueDeg, sat, surfaceStrength)
    val brd = washColor(border, hueDeg, sat, borderStrength)
    val div = washColor(rowDivider, hueDeg, sat, borderStrength)
    val txtPrim = washColor(textPrimary, hueDeg, sat, textStrength)
    val txtMut = washColor(textMuted, hueDeg, sat, textStrength)

    val accentSat = sat.coerceIn(0.6f, 0.85f)
    val prim = Color.hsl(
        hue = hueDeg,
        saturation = accentSat,
        lightness = if (isDark) 0.72f else 0.42f,
    )
    val onPrim = Color.hsl(
        hue = hueDeg,
        saturation = min(sat, 0.25f),
        lightness = if (isDark) 0.08f else 0.98f,
    )
    val selection = Color.hsl(
        hue = hueDeg,
        saturation = accentSat,
        lightness = if (isDark) 0.44f else 0.50f,
    )
    val tblActive = selection.copy(alpha = 0.22f)

    var txtSec = washColor(textSecondary, hueDeg, sat, textStrength)
    val secHsl = colorToHsl(txtSec)
    var secL = secHsl[2]
    val step = if (isDark) 0.005f else -0.005f
    val grounds = listOf(bg, pop)
    val fills = listOf(tblActive, surf, mut)

    fun readable(candidate: Color): Boolean =
        grounds.all { ground ->
            wcagContrast(candidate, ground) >= 4.5f &&
                fills.all { fill -> wcagContrast(candidate, blendOver(ground, fill)) >= 4.5f }
        }

    while (!readable(txtSec) && (secL + step) in 0f..1f) {
        secL += step
        txtSec = Color.hsl(hue = secHsl[0], saturation = secHsl[1], lightness = secL, alpha = txtSec.alpha)
    }

    return copy(
        background = bg,
        popover = pop,
        surface = surf,
        muted = mut,
        border = brd,
        rowDivider = div,
        textPrimary = txtPrim,
        textSecondary = txtSec,
        textMuted = txtMut,
        primary = prim,
        onPrimary = onPrim,
        progressBar = prim,
        tableActive = tblActive,
    )
}

internal fun extractCoverTint(bitmap: Bitmap): CoverTint? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    return extractCoverTintFromArgbPixels(pixels)
}

internal fun extractCoverTintFromArgbPixels(pixels: IntArray): CoverTint? {
    if (pixels.isEmpty()) return null

    val bins = 24
    val samples = 6000
    val minAlpha = 128
    val minSat = 0.14f
    val minLight = 0.10f
    val maxLight = 0.94f
    val minShare = 0.01f
    val minWeight = 25f
    val secondaryShare = 0.02f
    val secondaryWeight = 10f
    val secondaryGap = 3
    val secondaryHue = 0.05f
    val secondarySpread = 0.05f
    val secondaryVivid = 0.35f

    val binWeight = FloatArray(bins)
    val binCount = FloatArray(bins)
    val binX = FloatArray(bins)
    val binY = FloatArray(bins)
    val binSat = FloatArray(bins)
    val binLight = FloatArray(bins)

    val stride = (pixels.size / samples).coerceAtLeast(1)
    var sampled = 0f
    var totalLightness = 0f

    var i = 0
    while (i < pixels.size) {
        val px = pixels[i]
        i += stride
        val alpha = (px ushr 24) and 0xFF
        if (alpha < minAlpha) continue
        sampled += 1f

        val r = ((px ushr 16) and 0xFF) / 255f
        val g = ((px ushr 8) and 0xFF) / 255f
        val b = (px and 0xFF) / 255f

        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) * 0.5f
        totalLightness += l
        val delta = max - min
        if (delta == 0f) continue

        val s = delta / (1f - abs(2f * l - 1f))
        if (s < minSat || l < minLight || l > maxLight) continue

        val hNorm = when (max) {
            r -> ((g - b) / delta + (if (g < b) 6f else 0f)) / 6f
            g -> ((b - r) / delta + 2f) / 6f
            else -> ((r - g) / delta + 4f) / 6f
        }
        val idx = (hNorm * bins).toInt().coerceIn(0, bins - 1)
        val weight = s * (0.3f + 0.7f * l)
        val angle = hNorm * (2.0 * PI).toFloat()
        binWeight[idx] += weight
        binCount[idx] += 1f
        binX[idx] += cos(angle) * weight
        binY[idx] += sin(angle) * weight
        binSat[idx] += s * weight
        binLight[idx] += l * weight
    }

    if (sampled <= 0f) return null
    val meanLightness = (totalLightness / sampled).coerceIn(0f, 1f)

    fun binScore(idx: Int): Float =
        binWeight[idx] + (binWeight[(idx + bins - 1) % bins] + binWeight[(idx + 1) % bins]) * 0.5f

    fun clusterColor(center: Int): Triple<Float, Float, Float>? {
        val prev = (center + bins - 1) % bins
        val next = (center + 1) % bins
        val w = binWeight[center] + binWeight[prev] + binWeight[next]
        if (w <= 0f) return null
        val x = binX[center] + binX[prev] + binX[next]
        val y = binY[center] + binY[prev] + binY[next]
        val hNorm = (atan2(y, x) / (2.0 * PI).toFloat()).let { if (it < 0f) it + 1f else it }
        val sat = ((binSat[center] + binSat[prev] + binSat[next]) / w).coerceIn(0f, 1f)
        val light = ((binLight[center] + binLight[prev] + binLight[next]) / w).coerceIn(0f, 1f)
        return Triple(hNorm, sat, light)
    }

    fun isVivid(center: Int): Boolean {
        val prev = (center + bins - 1) % bins
        val next = (center + 1) % bins
        val w = binWeight[center] + binWeight[prev] + binWeight[next]
        if (w <= 0f) return false
        val count = binCount[center] + binCount[prev] + binCount[next]
        val satSum = binSat[center] + binSat[prev] + binSat[next]
        return count >= sampled * secondarySpread && (satSum / w) >= secondaryVivid
    }

    var peak = 0
    var peakScore = -1f
    for (idx in 0 until bins) {
        val sc = binScore(idx)
        if (sc > peakScore) {
            peakScore = sc
            peak = idx
        }
    }
    if (peakScore < (sampled * minShare).coerceAtLeast(minWeight)) return null

    val primary = clusterColor(peak) ?: return null

    var runnerIdx = -1
    var runnerScore = -1f
    val secondaryFloor = (sampled * secondaryShare).coerceAtLeast(secondaryWeight)
    for (idx in 0 until bins) {
        val rawGap = abs(idx - peak)
        val gap = min(rawGap, bins - rawGap)
        if (gap < secondaryGap) continue
        val sc = binScore(idx)
        if (sc < secondaryFloor && !isVivid(idx)) continue
        if (sc > runnerScore) {
            runnerScore = sc
            runnerIdx = idx
        }
    }

    val secondary = if (runnerIdx >= 0) {
        clusterColor(runnerIdx)?.takeIf { (secH, _, _) ->
            val hueDiff = abs(secH - primary.first)
            min(hueDiff, 1f - hueDiff) >= secondaryHue
        }
    } else {
        null
    }

    return CoverTint(
        hueDeg = primary.first * 360f,
        sat = primary.second,
        lightness = meanLightness,
        secondaryHueDeg = secondary?.let { it.first * 360f },
        secondarySat = secondary?.second ?: 0f,
        secondaryLightness = secondary?.third ?: 0.5f,
    )
}

internal fun resolveAmbientColors(
    background: Color,
    isDark: Boolean,
    coverTint: CoverTint?,
): List<Color> {
    val bgHsl = colorToHsl(background)
    val floor = (0.13f + bgHsl[2] * 0.8f).coerceIn(0.13f, 0.30f)

    fun shade(color: Color): Color {
        if (!isDark) return color
        val kept = 1f - 0.55f
        return Color(
            red = color.red * kept,
            green = color.green * kept,
            blue = color.blue * kept,
            alpha = 1f,
        )
    }

    fun neutral(light: Float): Color = Color.hsl(
        hue = 0.06f * 360f,
        saturation = 0.12f,
        lightness = if (isDark) light else (1f - light * 0.42f).coerceIn(0.84f, 0.96f),
    )

    if (coverTint == null) {
        return listOf(
            neutral(floor),
            neutral(floor + 0.025f),
            neutral(floor + 0.05f),
            neutral(floor + 0.015f),
            neutral(floor + 0.04f),
        ).map(::shade)
    }

    val accentSat = coverTint.sat.coerceIn(0.60f, 0.85f)
    val accentL = if (isDark) 0.44f else 0.50f
    val base = Color.hsl(
        hue = coverTint.hueDeg,
        saturation = if (isDark) (accentSat * 0.9f + 0.04f).coerceIn(0.45f, 0.75f) else (accentSat * 0.45f).coerceIn(0.22f, 0.48f),
        lightness = if (isDark) (0.40f + (accentL - 0.45f) * 0.5f).coerceIn(0.28f, 0.52f) else 0.88f,
    )
    val baseHsl = colorToHsl(base)
    val highlight = Color.hsl(
        hue = baseHsl[0],
        saturation = (baseHsl[1] - 0.08f).coerceIn(if (isDark) 0.40f else 0.20f, 0.75f),
        lightness = if (isDark) (baseHsl[2] + 0.14f).coerceIn(0.30f, 0.62f) else 0.93f,
    )
    val second = if (coverTint.secondaryHueDeg != null) {
        Color.hsl(
            hue = coverTint.secondaryHueDeg,
            saturation = if (isDark) (coverTint.secondarySat * 0.9f).coerceIn(0.40f, 0.72f) else (coverTint.secondarySat * 0.42f).coerceIn(0.20f, 0.45f),
            lightness = if (isDark) (0.38f + (coverTint.secondaryLightness - 0.45f) * 0.5f).coerceIn(0.28f, 0.50f) else 0.86f,
        )
    } else {
        neutral(floor + 0.03f)
    }
    val shadow = Color.hsl(
        hue = baseHsl[0],
        saturation = (baseHsl[1] + 0.04f).coerceIn(if (isDark) 0.45f else 0.22f, 0.80f),
        lightness = if (isDark) (baseHsl[2] - 0.13f).coerceIn(0.18f, 0.45f) else 0.84f,
    )
    val deep = Color.hsl(
        hue = (baseHsl[0] + 349.2f) % 360f,
        saturation = (baseHsl[1] - 0.02f).coerceIn(if (isDark) 0.40f else 0.20f, 0.78f),
        lightness = if (isDark) (baseHsl[2] - 0.16f).coerceIn(0.16f, 0.40f) else 0.82f,
    )
    return listOf(base, highlight, second, shadow, deep).map(::shade)
}

internal fun CoverTint.accentForPalette(isDark: Boolean): Color = Color.hsl(
    hue = hueDeg,
    saturation = sat.coerceIn(0.60f, 0.85f),
    lightness = if (isDark) 0.72f else 0.42f,
)

internal object SonoraThemeState {
    var palette by mutableStateOf(SonoraDarkPalette)
        private set

    fun update(newPalette: SonoraPalette) {
        if (palette != newPalette) {
            palette = newPalette
        }
    }

    fun materialColorScheme(): ColorScheme {
        val p = palette
        return if (p.isDark) {
            darkColorScheme(
                background = p.background,
                surface = p.popover,
                surfaceVariant = p.surface,
                primary = p.primary,
                onPrimary = p.onPrimary,
                onBackground = p.textPrimary,
                onSurface = p.textPrimary,
                onSurfaceVariant = p.textSecondary,
                outline = p.border,
            )
        } else {
            lightColorScheme(
                background = p.background,
                surface = p.popover,
                surfaceVariant = p.surface,
                primary = p.primary,
                onPrimary = p.onPrimary,
                onBackground = p.textPrimary,
                onSurface = p.textPrimary,
                onSurfaceVariant = p.textSecondary,
                outline = p.border,
            )
        }
    }
}
