package dev.shulhi.rex

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow

/**
 * Animated cursor movement trail renderer inspired by Ghostty / Rex cursor shaders.
 * Computes a convex swept hull between the trailing and leading cursor rects and
 * paints shader-specific gradients and glow layers in terminal content coordinates.
 */
internal class TerminalCursorTrail {
    private val lastRect = RectF()
    private var hasLast = false

    private val fromRect = RectF()
    private val toRect = RectF()
    private val tailRect = RectF()
    private val headRect = RectF()
    private val innerTail = RectF()
    private val innerHead = RectF()
    private var startMs = 0L
    private var durationMs = 240L
    private var active = false

    private val trailPath = Path()
    private val corePath = Path()
    private val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private var cachedGlowRadius = -1f

    // Scratch buffers for 8-point 2D convex hull (zero allocation per frame)
    private val ptsX = FloatArray(8)
    private val ptsY = FloatArray(8)
    private val idx = IntArray(8)
    private val hull = IntArray(16)

    val isActive: Boolean get() = active

    fun reset() {
        hasLast = false
        active = false
    }

    /** Explicitly trigger a one-shot jump trail between two rects (e.g. cross-pane focus switch). */
    fun triggerJump(
        shader: TerminalCursorShader,
        from: RectF,
        to: RectF,
        nowMs: Long = SystemClock.uptimeMillis(),
    ) {
        if (shader == TerminalCursorShader.OFF) {
            active = false
            return
        }
        val dx = to.centerX() - from.centerX()
        val dy = to.centerY() - from.centerY()
        if (hypot(dx, dy) < 2f) {
            active = false
            return
        }
        fromRect.set(from)
        toRect.set(to)
        lastRect.set(to)
        hasLast = true
        startMs = nowMs
        durationMs = (durationFor(shader, hypot(dx, dy)) * 1.15f).toLong().coerceIn(220L, 380L)
        active = true
    }

    fun updateCursor(
        shader: TerminalCursorShader,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        nowMs: Long = SystemClock.uptimeMillis(),
    ) {
        if (shader == TerminalCursorShader.OFF) {
            lastRect.set(left, top, right, bottom)
            hasLast = true
            active = false
            return
        }
        if (!hasLast) {
            lastRect.set(left, top, right, bottom)
            hasLast = true
            active = false
            return
        }
        val dx = left - lastRect.left
        val dy = top - lastRect.top
        if (abs(dx) < 0.5f && abs(dy) < 0.5f) {
            lastRect.set(left, top, right, bottom)
            return
        }

        // Chain smoothly during rapid same-line typing, but clamp the trailing tail
        // to at most ~2.5 cursor widths so it never lags across whole words or lines.
        // For line jumps or big hops, always start cleanly from the exact previous cursor.
        val cursorW = max(1f, right - left)
        val cursorH = max(1f, bottom - top)
        val sameLineStep = abs(dy) < cursorH * 0.5f && abs(dx) <= cursorW * 2.5f
        if (active && sameLineStep) {
            val p = ((nowMs - startMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            if (p < 1f) {
                val tailT = easeOutCubic(p)
                lerpRect(fromRect, toRect, tailT, tailRect)
                val maxLag = cursorW * 2.4f
                val lagX = left - tailRect.left
                if (abs(lagX) > maxLag) {
                    val shift = lagX - (if (lagX > 0f) maxLag else -maxLag)
                    tailRect.offset(shift, 0f)
                }
                fromRect.set(tailRect)
            } else {
                fromRect.set(lastRect)
            }
        } else {
            fromRect.set(lastRect)
        }

        toRect.set(left, top, right, bottom)
        lastRect.set(left, top, right, bottom)
        startMs = nowMs
        durationMs = durationFor(shader, hypot(dx, dy))
        active = true
    }

    /**
     * Draws the active cursor trail onto [canvas] (already translated into terminal content space).
     * Returns true if the animation is still running and another frame should be scheduled.
     */
    fun draw(
        canvas: Canvas,
        shader: TerminalCursorShader,
        accentColor: Int,
        dark: Boolean,
        density: Float,
        nowMs: Long = SystemClock.uptimeMillis(),
    ): Boolean {
        if (!active || shader == TerminalCursorShader.OFF) {
            active = false
            return false
        }
        val elapsed = (nowMs - startMs).coerceAtLeast(0L)
        val rawT = elapsed.toFloat() / durationMs.toFloat()
        if (rawT >= 1f) {
            active = false
            return false
        }

        val tailEase = when (shader) {
            TerminalCursorShader.WARP -> easeOutCubic(rawT)
            TerminalCursorShader.TAPERED -> easeOutCubic(rawT)
            TerminalCursorShader.SWEEP -> easeInOutCubic(rawT)
            else -> easeOutCubic(rawT)
        }
        val headEase = when (shader) {
            TerminalCursorShader.WARP -> easeOutCubic((rawT * 2.2f).coerceAtMost(1f))
            TerminalCursorShader.SWEEP -> easeOutCubic((rawT * 1.8f).coerceAtMost(1f))
            else -> 1f
        }

        lerpRect(fromRect, toRect, tailEase, tailRect)
        lerpRect(fromRect, toRect, headEase, headRect)

        // Ensure bar/underline cursors still project a rich, visible trail body
        val minSpan = 3.5f * density
        if (tailRect.width() < minSpan) {
            val cx = tailRect.centerX()
            tailRect.left = cx - minSpan * 0.5f
            tailRect.right = cx + minSpan * 0.5f
        }
        if (tailRect.height() < minSpan) {
            val cy = tailRect.centerY()
            tailRect.top = cy - minSpan * 0.5f
            tailRect.bottom = cy + minSpan * 0.5f
        }

        // Taper tail rect toward its center for Comet / Blaze / Tapered / Rainbow
        val taperScale = when (shader) {
            TerminalCursorShader.TAPERED -> 0.10f
            TerminalCursorShader.COMET -> 0.32f
            TerminalCursorShader.BLAZE -> 0.38f
            TerminalCursorShader.RAINBOW -> 0.58f
            TerminalCursorShader.SWEEP -> 0.85f
            TerminalCursorShader.WARP -> 0.92f
            TerminalCursorShader.OFF -> 1f
        }
        if (taperScale < 1f) {
            scaleRectAboutCenter(tailRect, taperScale)
        }

        val cx1 = tailRect.centerX()
        val cy1 = tailRect.centerY()
        val cx2 = headRect.centerX()
        val cy2 = headRect.centerY()
        if (hypot(cx2 - cx1, cy2 - cy1) < 0.75f && tailRect.width() <= headRect.width() && tailRect.height() <= headRect.height()) {
            return rawT < 1f
        }

        buildConvexHullPath(tailRect, headRect, trailPath)

        val fade = (1f - rawT).pow(0.68f).coerceIn(0f, 1f)
        val baseAlpha = if (dark) 1f else 0.92f

        when (shader) {
            TerminalCursorShader.COMET -> {
                drawGlow(canvas, trailPath, accentColor, (110 * fade * baseAlpha).toInt(), 6f * density)
                mainPaint.shader = LinearGradient(
                    cx1, cy1, cx2, cy2,
                    intArrayOf(
                        withAlpha(accentColor, 0),
                        withAlpha(accentColor, (145 * fade * baseAlpha).toInt()),
                        withAlpha(blendToWhite(accentColor, 0.35f), (225 * fade * baseAlpha).toInt()),
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawPath(trailPath, mainPaint)
                drawCoreFilament(canvas, blendToWhite(accentColor, 0.72f), (170 * fade * baseAlpha).toInt())
            }

            TerminalCursorShader.WARP -> {
                drawGlow(canvas, trailPath, accentColor, (75 * fade * baseAlpha).toInt(), 3.5f * density)
                mainPaint.shader = LinearGradient(
                    cx1, cy1, cx2, cy2,
                    intArrayOf(
                        withAlpha(accentColor, (40 * fade * baseAlpha).toInt()),
                        withAlpha(accentColor, (195 * fade * baseAlpha).toInt()),
                        withAlpha(accentColor, (235 * fade * baseAlpha).toInt()),
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawPath(trailPath, mainPaint)
            }

            TerminalCursorShader.SWEEP -> {
                drawGlow(canvas, trailPath, accentColor, (90 * fade * baseAlpha).toInt(), 7f * density)
                mainPaint.shader = LinearGradient(
                    cx1, cy1, cx2, cy2,
                    intArrayOf(
                        withAlpha(accentColor, 0),
                        withAlpha(accentColor, (115 * fade * baseAlpha).toInt()),
                        withAlpha(blendToWhite(accentColor, 0.2f), (185 * fade * baseAlpha).toInt()),
                    ),
                    floatArrayOf(0f, 0.6f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawPath(trailPath, mainPaint)
            }

            TerminalCursorShader.BLAZE -> {
                val ember = 0xFFE63946.toInt()
                val flame = 0xFFFF8A1F.toInt()
                val gold = 0xFFFFE066.toInt()
                val hot = 0xFFFFF8D6.toInt()
                drawGlow(canvas, trailPath, flame, (145 * fade * baseAlpha).toInt(), 7.5f * density)
                mainPaint.shader = LinearGradient(
                    cx1, cy1, cx2, cy2,
                    intArrayOf(
                        withAlpha(ember, 0),
                        withAlpha(ember, (150 * fade * baseAlpha).toInt()),
                        withAlpha(flame, (215 * fade * baseAlpha).toInt()),
                        withAlpha(gold, (240 * fade * baseAlpha).toInt()),
                    ),
                    floatArrayOf(0f, 0.35f, 0.72f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawPath(trailPath, mainPaint)
                drawCoreFilament(canvas, hot, (195 * fade * baseAlpha).toInt())
            }

            TerminalCursorShader.TAPERED -> {
                mainPaint.shader = LinearGradient(
                    cx1, cy1, cx2, cy2,
                    intArrayOf(
                        withAlpha(accentColor, 0),
                        withAlpha(accentColor, (175 * fade * baseAlpha).toInt()),
                        withAlpha(accentColor, (235 * fade * baseAlpha).toInt()),
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawPath(trailPath, mainPaint)
            }

            TerminalCursorShader.RAINBOW -> {
                val shift = ((nowMs / 18L) % 360L).toFloat()
                val c0 = hsvColor((shift + 260f) % 360f, 0.85f, 1f, 0)
                val c1 = hsvColor((shift + 210f) % 360f, 0.85f, 1f, (165 * fade * baseAlpha).toInt())
                val c2 = hsvColor((shift + 140f) % 360f, 0.85f, 1f, (195 * fade * baseAlpha).toInt())
                val c3 = hsvColor((shift + 55f) % 360f, 0.90f, 1f, (215 * fade * baseAlpha).toInt())
                val c4 = hsvColor((shift + 5f) % 360f, 0.90f, 1f, (235 * fade * baseAlpha).toInt())
                drawGlow(canvas, trailPath, c2, (110 * fade * baseAlpha).toInt(), 6f * density)
                mainPaint.shader = LinearGradient(
                    cx1, cy1, cx2, cy2,
                    intArrayOf(c0, c1, c2, c3, c4),
                    floatArrayOf(0f, 0.25f, 0.52f, 0.78f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawPath(trailPath, mainPaint)
            }

            TerminalCursorShader.OFF -> Unit
        }
        return true
    }

    private fun drawGlow(canvas: Canvas, path: Path, color: Int, alpha: Int, radius: Float) {
        if (alpha <= 2 || radius <= 0.5f) return
        if (abs(cachedGlowRadius - radius) > 0.25f) {
            glowPaint.maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
            cachedGlowRadius = radius
        }
        glowPaint.color = withAlpha(color, alpha)
        canvas.drawPath(path, glowPaint)
    }

    private fun drawCoreFilament(canvas: Canvas, color: Int, alpha: Int) {
        if (alpha <= 2) return
        innerTail.set(tailRect)
        innerHead.set(headRect)
        scaleRectAboutCenter(innerTail, 0.42f)
        scaleRectAboutCenter(innerHead, 0.48f)
        buildConvexHullPath(innerTail, innerHead, corePath)
        corePaint.shader = LinearGradient(
            innerTail.centerX(), innerTail.centerY(), innerHead.centerX(), innerHead.centerY(),
            intArrayOf(withAlpha(color, 0), withAlpha(color, alpha)),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(corePath, corePaint)
    }

    private fun buildConvexHullPath(a: RectF, b: RectF, out: Path) {
        ptsX[0] = a.left; ptsY[0] = a.top
        ptsX[1] = a.right; ptsY[1] = a.top
        ptsX[2] = a.right; ptsY[2] = a.bottom
        ptsX[3] = a.left; ptsY[3] = a.bottom
        ptsX[4] = b.left; ptsY[4] = b.top
        ptsX[5] = b.right; ptsY[5] = b.top
        ptsX[6] = b.right; ptsY[6] = b.bottom
        ptsX[7] = b.left; ptsY[7] = b.bottom

        for (i in 0 until 8) idx[i] = i
        // Insertion sort 8 indices lexicographically by (x, y)
        for (i in 1 until 8) {
            val key = idx[i]
            val kx = ptsX[key]; val ky = ptsY[key]
            var j = i - 1
            while (j >= 0 && (ptsX[idx[j]] > kx || (ptsX[idx[j]] == kx && ptsY[idx[j]] > ky))) {
                idx[j + 1] = idx[j]
                j--
            }
            idx[j + 1] = key
        }

        var k = 0
        for (i in 0 until 8) {
            val p = idx[i]
            while (k >= 2 && cross(hull[k - 2], hull[k - 1], p) <= 0f) k--
            hull[k++] = p
        }
        val lower = k + 1
        for (i in 6 downTo 0) {
            val p = idx[i]
            while (k >= lower && cross(hull[k - 2], hull[k - 1], p) <= 0f) k--
            hull[k++] = p
        }

        out.reset()
        val count = max(0, k - 1)
        if (count >= 3) {
            out.moveTo(ptsX[hull[0]], ptsY[hull[0]])
            for (i in 1 until count) {
                out.lineTo(ptsX[hull[i]], ptsY[hull[i]])
            }
            out.close()
        } else {
            out.addRect(b, Path.Direction.CW)
        }
    }

    private fun cross(o: Int, a: Int, b: Int): Float =
        (ptsX[a] - ptsX[o]) * (ptsY[b] - ptsY[o]) - (ptsY[a] - ptsY[o]) * (ptsX[b] - ptsX[o])

    private companion object {
        fun durationFor(shader: TerminalCursorShader, distancePx: Float): Long {
            val base = when (shader) {
                TerminalCursorShader.WARP -> 165L
                TerminalCursorShader.TAPERED -> 195L
                TerminalCursorShader.COMET -> 225L
                TerminalCursorShader.SWEEP -> 240L
                TerminalCursorShader.BLAZE -> 250L
                TerminalCursorShader.RAINBOW -> 265L
                TerminalCursorShader.OFF -> 0L
            }
            val scale = (0.82f + (distancePx / 420f).coerceIn(0f, 0.35f))
            return (base * scale).toLong().coerceAtLeast(145L)
        }

        fun lerpRect(a: RectF, b: RectF, t: Float, out: RectF) {
            out.set(
                a.left + (b.left - a.left) * t,
                a.top + (b.top - a.top) * t,
                a.right + (b.right - a.right) * t,
                a.bottom + (b.bottom - a.bottom) * t,
            )
        }

        fun scaleRectAboutCenter(rect: RectF, scale: Float) {
            val cx = rect.centerX()
            val cy = rect.centerY()
            val hw = rect.width() * 0.5f * scale
            val hh = rect.height() * 0.5f * scale
            rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
        }

        fun easeOutCubic(t: Float): Float = 1f - (1f - t).pow(3)
        fun easeInOutCubic(t: Float): Float =
            if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f

        fun withAlpha(color: Int, alpha: Int): Int =
            (alpha.coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)

        fun blendToWhite(color: Int, ratio: Float): Int {
            val r = (((color ushr 16) and 0xFF) + (255 - ((color ushr 16) and 0xFF)) * ratio).toInt().coerceIn(0, 255)
            val g = (((color ushr 8) and 0xFF) + (255 - ((color ushr 8) and 0xFF)) * ratio).toInt().coerceIn(0, 255)
            val b = ((color and 0xFF) + (255 - (color and 0xFF)) * ratio).toInt().coerceIn(0, 255)
            return Color.rgb(r, g, b)
        }

        fun hsvColor(hue: Float, sat: Float, value: Float, alpha: Int): Int =
            withAlpha(Color.HSVToColor(floatArrayOf(hue, sat, value)), alpha)
    }
}
