package dev.shulhi.rex

import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.pow

enum class Appearance { SYSTEM, DARK, LIGHT }

data class TerminalPalette(val dark: Boolean, val background: Int, val foreground: Int, val accent: Int, val ansi: List<Int>, val cursorText: Int = 0xffffffff.toInt()) {
    fun foreground(cell: TerminalCell): Int = when {
        cell.attributes and 128 != 0 -> foreground
        cell.attributes and 512 != 0 -> ansi.getOrNull((cell.attributes ushr 11) and 255) ?: cell.foreground
        else -> cell.foreground
    }
    fun background(cell: TerminalCell): Int = when {
        cell.attributes and 256 != 0 -> background
        cell.attributes and 1024 != 0 -> ansi.getOrNull((cell.attributes ushr 19) and 255) ?: cell.background
        else -> cell.background
    }
    companion object {
        private fun rgb(value: Long) = (0xff000000 or value).toInt()
        val Dark = TerminalPalette(true, rgb(0x10141b), rgb(0xdce1eb), rgb(0x315cf4),
            listOf(0x232833,0xf08088,0x7293ff,0xe9b65a,0x7293ff,0xbba2f7,0x83c8d7,0xdce1eb,0x929aaf,0xff9aa3,0x88a4ff,0xffcb75,0x88a4ff,0xcdb4ff,0x9ce1ec,0xf2f5fc).map { rgb(it.toLong()) })
        val Light = TerminalPalette(false, rgb(0xffffff), rgb(0x202432), rgb(0x3156f4),
            listOf(0x202432,0xc03e47,0x3156f4,0xa65b00,0x3156f4,0x873bff,0x087d91,0xe3e5ee,0x62697c,0xd13f50,0x3156f4,0x995200,0x3156f4,0x873bff,0x007d91,0xf4f5fa).map { rgb(it.toLong()) })
    }
}
internal val LocalTerminalPalette = staticCompositionLocalOf { TerminalPalette.Dark }

/** Keep text readable where a theme color meets a color pinned by the terminal program. */
internal enum class ActivePaneHighlight(val key: String, val label: String) {
    ACCENT("accent", "Accent"),
    SUBTLE("subtle", "Subtle"),
    OFF("off", "Off");

    fun next(): ActivePaneHighlight = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): ActivePaneHighlight =
            entries.firstOrNull { it.key == raw } ?: ACCENT
    }
}

internal data class TerminalColorOptions(
    val improveContrast: Boolean = true,
    val forceThemePalette: Boolean = false,
)

internal data class TerminalSelectionOptions(
    val copyOnSelection: Boolean = true,
    val playAnimationOnCopy: Boolean = true,
    val roundedCorners: Boolean = true,
)

internal enum class TerminalPaddingMode(val key: String, val label: String, val horizontalDp: Int, val topDp: Int) {
    COMPACT("compact", "Compact", 6, 4),
    NORMAL("normal", "Normal", 12, 8),
    SPACIOUS("spacious", "Spacious", 18, 14);

    fun next(): TerminalPaddingMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): TerminalPaddingMode =
            entries.firstOrNull { it.key == raw } ?: NORMAL
    }
}

internal enum class TerminalCursorStyle(val key: String, val label: String) {
    AUTO("auto", "Auto"),
    BLOCK("block", "Block"),
    BAR("bar", "Bar"),
    UNDERLINE("underline", "Underline");

    fun next(): TerminalCursorStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): TerminalCursorStyle =
            entries.firstOrNull { it.key == raw } ?: AUTO
    }
}

internal enum class TerminalLineHeight(val key: String, val label: String, val multiplier: Float) {
    TIGHT("1.0", "1.0x", 1.0f),
    NORMAL("1.1", "1.1x", 1.1f),
    RELAXED("1.2", "1.2x", 1.2f),
    SPACIOUS("1.3", "1.3x", 1.3f);

    fun next(): TerminalLineHeight = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): TerminalLineHeight =
            entries.firstOrNull { it.key == raw } ?: TIGHT
    }
}

internal enum class TerminalCursorShader(val key: String, val label: String) {
    OFF("off", "Off"),
    COMET("comet", "Comet"),
    WARP("warp", "Warp"),
    SWEEP("sweep", "Sweep"),
    BLAZE("blaze", "Blaze"),
    TAPERED("tapered", "Tapered"),
    RAINBOW("rainbow", "Rainbow");

    fun next(): TerminalCursorShader = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): TerminalCursorShader =
            entries.firstOrNull { it.key == raw } ?: OFF
    }
}

internal enum class TerminalFontFamily(val key: String, val label: String, val shortLabel: String) {
    JETBRAINS_NERD("jetbrains_nerd", "JetBrains Nerd", "JB Nerd"),
    GEIST_MONO("geist_mono", "Geist Mono", "Geist Mono"),
    FIRA_CODE("fira_code", "Fira Code", "Fira Code"),
    ROBOTO_MONO("roboto_mono", "Roboto Mono", "Roboto Mono"),
    JETBRAINS_MONO("jetbrains_mono", "JetBrains Mono", "JB Mono"),
    SYSTEM_MONO("system_mono", "System Mono", "System");

    fun next(): TerminalFontFamily = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): TerminalFontFamily =
            entries.firstOrNull { it.key == raw } ?: JETBRAINS_NERD
    }
}

internal enum class TerminalCursorBlinkSpeed(val key: String, val label: String, val intervalMs: Long) {
    OFF("off", "Off", 0L),
    SLOW("slow", "Slow", 750L),
    NORMAL("normal", "Normal", 500L),
    FAST("fast", "Fast", 280L);

    fun next(): TerminalCursorBlinkSpeed = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?, legacyBlink: Boolean = true): TerminalCursorBlinkSpeed =
            entries.firstOrNull { it.key == raw } ?: if (legacyBlink) NORMAL else OFF
    }
}

internal data class TerminalCursorOptions(
    val style: TerminalCursorStyle = TerminalCursorStyle.AUTO,
    val forceStyle: Boolean = false,
    val blinkSpeed: TerminalCursorBlinkSpeed = TerminalCursorBlinkSpeed.NORMAL,
    val shader: TerminalCursorShader = TerminalCursorShader.OFF,
)

internal data class TerminalLayoutOptions(
    val padding: TerminalPaddingMode = TerminalPaddingMode.NORMAL,
    val lineHeight: TerminalLineHeight = TerminalLineHeight.TIGHT,
    val fontFamily: TerminalFontFamily = TerminalFontFamily.JETBRAINS_NERD,
    val ligatures: Boolean = false,
    val smoothScrolling: Boolean = true,
    val matchProgramBackgrounds: Boolean = false,
)

internal val LocalTerminalColorOptions = androidx.compose.runtime.compositionLocalOf { TerminalColorOptions() }
internal val LocalTerminalSelectionOptions = androidx.compose.runtime.compositionLocalOf { TerminalSelectionOptions() }
internal val LocalTerminalCursorOptions = androidx.compose.runtime.compositionLocalOf { TerminalCursorOptions() }
internal val LocalTerminalLayoutOptions = androidx.compose.runtime.compositionLocalOf { TerminalLayoutOptions() }
internal val LocalActivePaneHighlight = androidx.compose.runtime.compositionLocalOf { ActivePaneHighlight.ACCENT }
internal val LocalFadeUnfocusedPanes = androidx.compose.runtime.compositionLocalOf { true }
internal data class KeyboardToolbarStyleOptions(
    val useSymbols: Boolean = true,
    val haptics: Boolean = true,
)

internal val LocalKeyboardSuggestions = androidx.compose.runtime.compositionLocalOf { false }
internal val LocalOpenKeyboardManually = androidx.compose.runtime.compositionLocalOf { false }
internal val LocalKeyboardToolbarStyle = androidx.compose.runtime.compositionLocalOf { KeyboardToolbarStyleOptions() }

internal class TerminalTextColors {
    private val adjustedColors = HashMap<Long, Int>()
    private var lastImproveContrast = true
    private var lastForceThemePalette = false

    fun foreground(
        palette: TerminalPalette,
        cell: TerminalCell,
        improveContrast: Boolean = true,
        forceThemePalette: Boolean = false,
    ): Int {
        if (improveContrast != lastImproveContrast || forceThemePalette != lastForceThemePalette) {
            adjustedColors.clear()
            lastImproveContrast = improveContrast
            lastForceThemePalette = forceThemePalette
        }
        val inverse = cell.attributes and 8 != 0
        var text = if (inverse) palette.background(cell) else palette.foreground(cell)
        val foregroundFollowsTheme = cell.attributes and 128 != 0 ||
            cell.attributes and 512 != 0 && ((cell.attributes ushr 11) and 255) < palette.ansi.size
        val backgroundFollowsTheme = cell.attributes and 256 != 0 ||
            cell.attributes and 1024 != 0 && ((cell.attributes ushr 19) and 255) < palette.ansi.size

        if (forceThemePalette && !foregroundFollowsTheme && palette.ansi.isNotEmpty()) {
            text = nearestPaletteColor(text, palette)
        }
        if (!improveContrast || foregroundFollowsTheme == backgroundFollowsTheme) return text

        val surface = if (inverse) palette.foreground(cell) else palette.background(cell)
        val key = (text.toLong() shl 32) or (surface.toLong() and 0xffffffffL)
        adjustedColors[key]?.let { return it }
        val adjusted = readableColor(text, surface)
        if (adjustedColors.size >= 512) adjustedColors.clear()
        adjustedColors[key] = adjusted
        return adjusted
    }

    private fun nearestPaletteColor(color: Int, palette: TerminalPalette): Int {
        val r = (color ushr 16) and 0xff
        val g = (color ushr 8) and 0xff
        val b = color and 0xff
        var best = palette.foreground
        var bestDist = colorDistSq(r, g, b, best)
        for (candidate in palette.ansi) {
            val d = colorDistSq(r, g, b, candidate)
            if (d < bestDist) {
                bestDist = d
                best = candidate
            }
        }
        return best
    }

    private fun colorDistSq(r: Int, g: Int, b: Int, candidate: Int): Int {
        val dr = r - ((candidate ushr 16) and 0xff)
        val dg = g - ((candidate ushr 8) and 0xff)
        val db = b - (candidate and 0xff)
        return dr * dr + dg * dg + db * db
    }

    private fun readableColor(text: Int, surface: Int): Int {
        val surfaceLuminance = luminance(surface)
        if (contrast(luminance(text), surfaceLuminance) >= MIN_CONTRAST) return text
        val toward = if (contrast(0.0, surfaceLuminance) >= contrast(1.0, surfaceLuminance)) 0 else 255
        var low = 1
        var high = 255
        while (low < high) {
            val amount = (low + high) / 2
            val candidate = blend(text, toward, amount)
            if (contrast(luminance(candidate), surfaceLuminance) >= MIN_CONTRAST) high = amount else low = amount + 1
        }
        return blend(text, toward, low)
    }

    private fun blend(color: Int, toward: Int, amount: Int): Int {
        fun mix(shift: Int) = (((color ushr shift) and 255) * (255 - amount) + toward * amount + 127) / 255
        return (color and 0xff000000.toInt()) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private companion object {
        const val MIN_CONTRAST = 4.5
        val linear = DoubleArray(256) { channel ->
            val value = channel / 255.0
            if (value <= .04045) value / 12.92 else ((value + .055) / 1.055).pow(2.4)
        }
        fun luminance(color: Int) =
            .2126 * linear[(color ushr 16) and 255] + .7152 * linear[(color ushr 8) and 255] + .0722 * linear[color and 255]

        fun contrast(first: Double, second: Double) =
            (maxOf(first, second) + .05) / (minOf(first, second) + .05)
    }
}
