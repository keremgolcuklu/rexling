package dev.shulhi.rex

import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import androidx.annotation.RequiresApi
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import kotlin.math.ceil
import kotlin.math.roundToInt

data class TerminalMetrics(val cellWidth: Float, val cellHeight: Float, val baseline: Float)

/** Nerd Font Mono keeps icon glyphs and text on the same fixed grid on every device. */
class TerminalFonts(private val context: Context,private val compositeFallback: Boolean=Build.VERSION.SDK_INT>=29) {
    internal var family: TerminalFontFamily = TerminalFontFamily.JETBRAINS_NERD
        set(value) {
            if (field != value) {
                field = value
                faces = loadFaces(value)
                fallback.clear()
            }
        }
    internal var ligatures: Boolean = false
    private var faces: List<Typeface> = loadFaces(family)
    private fun loadFaces(fontFamily: TerminalFontFamily): List<Typeface> = when (fontFamily) {
        TerminalFontFamily.SYSTEM_MONO -> listOf(
            Typeface.MONOSPACE,
            Typeface.create(Typeface.MONOSPACE, Typeface.BOLD),
            Typeface.create(Typeface.MONOSPACE, Typeface.ITALIC),
            Typeface.create(Typeface.MONOSPACE, Typeface.BOLD_ITALIC),
        )
        TerminalFontFamily.GEIST_MONO -> {
            if (compositeFallback && Build.VERSION.SDK_INT >= 29) Api29.faces(context.resources, fontFamily)
            else {
                val reg = context.resources.getFont(R.font.geist_mono_regular)
                val bold = context.resources.getFont(R.font.geist_mono_bold)
                listOf(reg, bold, Typeface.create(reg, Typeface.ITALIC), Typeface.create(bold, Typeface.BOLD_ITALIC))
            }
        }
        TerminalFontFamily.FIRA_CODE -> {
            if (compositeFallback && Build.VERSION.SDK_INT >= 29) Api29.faces(context.resources, fontFamily)
            else {
                val reg = context.resources.getFont(R.font.fira_code_regular)
                val bold = context.resources.getFont(R.font.fira_code_bold)
                listOf(reg, bold, Typeface.create(reg, Typeface.ITALIC), Typeface.create(bold, Typeface.BOLD_ITALIC))
            }
        }
        TerminalFontFamily.ROBOTO_MONO -> {
            if (compositeFallback && Build.VERSION.SDK_INT >= 29) Api29.faces(context.resources, fontFamily)
            else listOf(R.font.roboto_mono_regular, R.font.roboto_mono_bold, R.font.roboto_mono_italic, R.font.roboto_mono_bold_italic).map(context.resources::getFont)
        }
        TerminalFontFamily.JETBRAINS_MONO -> {
            if (compositeFallback && Build.VERSION.SDK_INT >= 29) Api29.faces(context.resources, fontFamily)
            else listOf(R.font.jetbrains_mono_regular, R.font.jetbrains_mono_bold, R.font.jetbrains_mono_italic, R.font.jetbrains_mono_bold_italic).map(context.resources::getFont)
        }
        TerminalFontFamily.JETBRAINS_NERD -> {
            if (compositeFallback && Build.VERSION.SDK_INT >= 29) Api29.faces(context.resources, fontFamily)
            else listOf(R.font.jetbrains_nerd_regular, R.font.jetbrains_nerd_bold, R.font.jetbrains_nerd_italic, R.font.jetbrains_nerd_bold_italic).map(context.resources::getFont)
        }
    }
    val regular: Typeface get()=faces[0]
    val bold: Typeface get()=faces[1]
    val italic: Typeface get()=faces[2]
    val boldItalic: Typeface get()=faces[3]
    private val symbols by lazy {context.resources.getFont(R.font.noto_sans_symbols2)}
    private val probe by lazy {Paint().apply {textSize=32f}}
    private val fallback=object: LinkedHashMap<Pair<Int,String>,Typeface>(64,.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Int,String>,Typeface>?)=size>512
    }
    /** Android 9 has no custom font chains; resolve missing non-ASCII cells explicitly. */
    fun typefaceFor(style: Int,text: String): Typeface {
        val primary=faces[style and 3]
        if(compositeFallback && Build.VERSION.SDK_INT>=29 && family!=TerminalFontFamily.SYSTEM_MONO || text.all {it in ' '..'~'}) return primary
        return fallback.getOrPut((style and 3) to text) {
            probe.typeface=primary
            if(probe.hasGlyph(text)) primary else {
                probe.typeface=symbols
                if(probe.hasGlyph(text)) symbols else primary
            }
        }
    }

    @RequiresApi(29)
    private object Api29 {
        private val cache = HashMap<TerminalFontFamily, List<Typeface>>()
        fun faces(resources: Resources, fontFamily: TerminalFontFamily): List<Typeface> = synchronized(this) {
            cache.getOrPut(fontFamily) {
                fun style(index: Int) = FontStyle(if (index and 1 != 0) 700 else 400, if (index and 2 != 0) FontStyle.FONT_SLANT_ITALIC else FontStyle.FONT_SLANT_UPRIGHT)
                val primary = when (fontFamily) {
                    TerminalFontFamily.GEIST_MONO -> FontFamily.Builder(
                        Font.Builder(resources, R.font.geist_mono_regular).setWeight(400).setSlant(FontStyle.FONT_SLANT_UPRIGHT).build(),
                    ).addFont(
                        Font.Builder(resources, R.font.geist_mono_bold).setWeight(700).setSlant(FontStyle.FONT_SLANT_UPRIGHT).build(),
                    ).build()
                    TerminalFontFamily.FIRA_CODE -> FontFamily.Builder(
                        Font.Builder(resources, R.font.fira_code_regular).setWeight(400).setSlant(FontStyle.FONT_SLANT_UPRIGHT).build(),
                    ).addFont(
                        Font.Builder(resources, R.font.fira_code_bold).setWeight(700).setSlant(FontStyle.FONT_SLANT_UPRIGHT).build(),
                    ).build()
                    TerminalFontFamily.ROBOTO_MONO -> {
                        val ids = listOf(R.font.roboto_mono_regular, R.font.roboto_mono_bold, R.font.roboto_mono_italic, R.font.roboto_mono_bold_italic)
                        val b = FontFamily.Builder(Font.Builder(resources, ids[0]).setWeight(400).setSlant(FontStyle.FONT_SLANT_UPRIGHT).build())
                        for (i in 1..3) b.addFont(Font.Builder(resources, ids[i]).setWeight(style(i).weight).setSlant(style(i).slant).build())
                        b.build()
                    }
                    TerminalFontFamily.JETBRAINS_MONO -> {
                        val ids = listOf(R.font.jetbrains_mono_regular, R.font.jetbrains_mono_bold, R.font.jetbrains_mono_italic, R.font.jetbrains_mono_bold_italic)
                        val b = FontFamily.Builder(Font.Builder(resources, ids[0]).setWeight(400).setSlant(FontStyle.FONT_SLANT_UPRIGHT).build())
                        for (i in 1..3) b.addFont(Font.Builder(resources, ids[i]).setWeight(style(i).weight).setSlant(style(i).slant).build())
                        b.build()
                    }
                    else -> {
                        val ids = listOf(R.font.jetbrains_nerd_regular, R.font.jetbrains_nerd_bold, R.font.jetbrains_nerd_italic, R.font.jetbrains_nerd_bold_italic)
                        val b = FontFamily.Builder(Font.Builder(resources, ids[0]).setWeight(400).setSlant(FontStyle.FONT_SLANT_UPRIGHT).build())
                        for (i in 1..3) b.addFont(Font.Builder(resources, ids[i]).setWeight(style(i).weight).setSlant(style(i).slant).build())
                        b.build()
                    }
                }
                val nerdFallback = if (fontFamily != TerminalFontFamily.JETBRAINS_NERD) {
                    FontFamily.Builder(Font.Builder(resources, R.font.jetbrains_nerd_regular).build()).build()
                } else null
                val symbols = FontFamily.Builder(Font.Builder(resources, R.font.noto_sans_symbols2).build()).build()
                List(4) { index ->
                    val chain = Typeface.CustomFallbackBuilder(primary)
                    if (nerdFallback != null) chain.addCustomFallback(nerdFallback)
                    chain.addCustomFallback(symbols).setSystemFallback("monospace").setStyle(style(index)).build()
                }
            }
        }
    }

    fun configure(paint: Paint, sizeSp: Float): TerminalMetrics {
        paint.typeface = regular
        paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, context.resources.displayMetrics)
        paint.textScaleX = 1f
        paint.isAntiAlias = true
        paint.isSubpixelText = true
        paint.hinting = Paint.HINTING_ON
        paint.fontFeatureSettings = if (ligatures) "'liga' 1, 'calt' 1, 'kern' 0" else "'liga' 0, 'calt' 0, 'kern' 0"
        val advance = paint.measureText("M").coerceAtLeast(1f)
        val width = advance.roundToInt().coerceAtLeast(1).toFloat()
        // Match glyph advance to the integer pixel grid instead of adding tracking.
        paint.textScaleX = width / advance
        val metrics = paint.fontMetrics
        val height = ceil(metrics.descent - metrics.ascent).coerceAtLeast(1f)
        return TerminalMetrics(width, height, -metrics.ascent)
    }
}
