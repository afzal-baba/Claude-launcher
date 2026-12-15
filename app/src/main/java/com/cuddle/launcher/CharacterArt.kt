package com.cuddle.launcher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Original cute characters and shapes, drawn in code (used for themes and stickers). */
object CharacterArt {
    const val BUNNY = 0
    const val BEAR = 1
    const val CHICK = 2
    const val KITTY = 3
    const val HEART = 4
    const val STAR = 5
    const val CLOUD = 6

    val names = listOf("Bunny", "Bear", "Chick", "Kitty", "Heart", "Star", "Cloud")

    fun defaultColor(type: Int): Int = when (type) {
        BUNNY -> 0xFFFFFFFF
        BEAR -> 0xFFC98F65
        CHICK -> 0xFFFFD84D
        KITTY -> 0xFFFFB37A
        HEART -> 0xFFFF7A9A
        STAR -> 0xFFFFD84D
        else -> 0xFFFFFFFF
    }.toInt()

    private val ink = 0xFF3A2E39.toInt()
    private val pink = 0xFFFFB3C6.toInt()
    private val blush = 0x66FF6F91
    private val beak = 0xFFFF9F43.toInt()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val mouthPath = Path()

    fun draw(c: Canvas, type: Int, cx: Float, cy: Float, size: Float, col: Int) {
        when (type) {
            BUNNY -> bunny(c, cx, cy, size, col)
            BEAR -> bear(c, cx, cy, size, col)
            CHICK -> chick(c, cx, cy, size, col)
            KITTY -> kitty(c, cx, cy, size, col)
            HEART -> heart(c, cx, cy, size, col)
            STAR -> star(c, cx, cy, size, col)
            else -> cloud(c, cx, cy, size, col)
        }
    }

    private fun outline(col: Int): Int {
        val f = 0.72f
        return Color.rgb((Color.red(col) * f).toInt(), (Color.green(col) * f).toInt(), (Color.blue(col) * f).toInt())
    }

    private fun lighten(col: Int): Int =
        Color.rgb((Color.red(col) + 255) / 2, (Color.green(col) + 255) / 2, (Color.blue(col) + 255) / 2)

    /** Draws the outline first, then the fill on top, so overlapping parts merge into one soft shape. */
    private inline fun body(col: Int, r: Float, drawShape: (Paint) -> Unit) {
        stroke.color = outline(col)
        stroke.strokeWidth = r * 0.1f
        drawShape(stroke)
        fill.color = col
        drawShape(fill)
    }

    private fun mouthW(c: Canvas, cx: Float, y: Float, r: Float) {
        stroke.color = ink
        stroke.strokeWidth = r * 0.05f
        mouthPath.reset()
        mouthPath.moveTo(cx - r * 0.14f, y)
        mouthPath.quadTo(cx - r * 0.07f, y + r * 0.11f, cx, y)
        mouthPath.quadTo(cx + r * 0.07f, y + r * 0.11f, cx + r * 0.14f, y)
        c.drawPath(mouthPath, stroke)
    }

    private fun face(c: Canvas, cx: Float, fy: Float, r: Float, mouth: Boolean = true) {
        fill.color = blush
        c.drawCircle(cx - r * 0.58f, fy + r * 0.22f, r * 0.15f, fill)
        c.drawCircle(cx + r * 0.58f, fy + r * 0.22f, r * 0.15f, fill)
        fill.color = ink
        c.drawCircle(cx - r * 0.34f, fy - r * 0.04f, r * 0.09f, fill)
        c.drawCircle(cx + r * 0.34f, fy - r * 0.04f, r * 0.09f, fill)
        fill.color = Color.WHITE
        c.drawCircle(cx - r * 0.31f, fy - r * 0.08f, r * 0.03f, fill)
        c.drawCircle(cx + r * 0.37f, fy - r * 0.08f, r * 0.03f, fill)
        if (mouth) mouthW(c, cx, fy + r * 0.16f, r)
    }

    private fun bunny(c: Canvas, cx: Float, cy: Float, size: Float, col: Int) {
        val r = size / 3.6f
        val hc = cy + r * 0.55f
        val earW = r * 0.46f
        val top = hc - r * 2.1f
        val bottom = hc - r * 0.5f
        val ears = listOf(
            RectF(cx - r * 0.5f - earW / 2, top, cx - r * 0.5f + earW / 2, bottom),
            RectF(cx + r * 0.5f - earW / 2, top, cx + r * 0.5f + earW / 2, bottom)
        )
        body(col, r) { p ->
            ears.forEach { e -> c.drawOval(e, p) }
            c.drawCircle(cx, hc, r, p)
        }
        fill.color = pink
        ears.forEach { e ->
            c.drawOval(RectF(e.centerX() - earW * 0.22f, e.top + r * 0.22f, e.centerX() + earW * 0.22f, hc - r * 1.05f), fill)
        }
        face(c, cx, hc + r * 0.05f, r)
    }

    private fun bear(c: Canvas, cx: Float, cy: Float, size: Float, col: Int) {
        val r = size / 2.45f
        val hc = cy + r * 0.1f
        body(col, r) { p ->
            c.drawCircle(cx - r * 0.72f, hc - r * 0.72f, r * 0.36f, p)
            c.drawCircle(cx + r * 0.72f, hc - r * 0.72f, r * 0.36f, p)
            c.drawCircle(cx, hc, r, p)
        }
        fill.color = lighten(col)
        c.drawCircle(cx - r * 0.8f, hc - r * 0.8f, r * 0.15f, fill)
        c.drawCircle(cx + r * 0.8f, hc - r * 0.8f, r * 0.15f, fill)
        c.drawOval(RectF(cx - r * 0.36f, hc + r * 0.08f, cx + r * 0.36f, hc + r * 0.55f), fill)
        face(c, cx, hc - r * 0.12f, r, mouth = false)
        fill.color = ink
        c.drawOval(RectF(cx - r * 0.12f, hc + r * 0.14f, cx + r * 0.12f, hc + r * 0.28f), fill)
        mouthW(c, cx, hc + r * 0.33f, r)
    }

    private fun chick(c: Canvas, cx: Float, cy: Float, size: Float, col: Int) {
        val r = size / 2.4f
        val hc = cy + r * 0.12f
        body(col, r) { p ->
            c.drawOval(RectF(cx - r * 0.14f, hc - r * 1.28f, cx + r * 0.06f, hc - r * 0.8f), p)
            c.drawOval(RectF(cx - r * 0.02f, hc - r * 1.22f, cx + r * 0.2f, hc - r * 0.82f), p)
            c.drawCircle(cx, hc, r, p)
        }
        face(c, cx, hc - r * 0.05f, r, mouth = false)
        fill.color = beak
        val tri = Path().apply {
            moveTo(cx - r * 0.15f, hc + r * 0.1f)
            lineTo(cx + r * 0.15f, hc + r * 0.1f)
            lineTo(cx, hc + r * 0.3f)
            close()
        }
        c.drawPath(tri, fill)
    }

    private fun kitty(c: Canvas, cx: Float, cy: Float, size: Float, col: Int) {
        val r = size / 2.5f
        val hc = cy + r * 0.2f
        val earL = Path().apply {
            moveTo(cx - r * 0.92f, hc - r * 0.2f); lineTo(cx - r * 0.72f, hc - r * 1.15f); lineTo(cx - r * 0.15f, hc - r * 0.82f); close()
        }
        val earR = Path().apply {
            moveTo(cx + r * 0.92f, hc - r * 0.2f); lineTo(cx + r * 0.72f, hc - r * 1.15f); lineTo(cx + r * 0.15f, hc - r * 0.82f); close()
        }
        body(col, r) { p ->
            c.drawPath(earL, p)
            c.drawPath(earR, p)
            c.drawCircle(cx, hc, r, p)
        }
        fill.color = pink
        c.drawPath(Path().apply {
            moveTo(cx - r * 0.75f, hc - r * 0.78f); lineTo(cx - r * 0.68f, hc - r * 1.02f); lineTo(cx - r * 0.45f, hc - r * 0.93f); close()
        }, fill)
        c.drawPath(Path().apply {
            moveTo(cx + r * 0.75f, hc - r * 0.78f); lineTo(cx + r * 0.68f, hc - r * 1.02f); lineTo(cx + r * 0.45f, hc - r * 0.93f); close()
        }, fill)
        stroke.color = ink
        stroke.strokeWidth = r * 0.035f
        for (s in listOf(-1f, 1f)) {
            c.drawLine(cx + s * r * 0.55f, hc + r * 0.12f, cx + s * r * 1.05f, hc + r * 0.05f, stroke)
            c.drawLine(cx + s * r * 0.55f, hc + r * 0.22f, cx + s * r * 1.05f, hc + r * 0.28f, stroke)
        }
        face(c, cx, hc + r * 0.02f, r)
    }

    private fun heart(c: Canvas, cx: Float, cy: Float, s: Float, col: Int) {
        val path = Path().apply {
            moveTo(cx, cy + s * 0.4f)
            cubicTo(cx - s * 0.62f, cy + s * 0.02f, cx - s * 0.5f, cy - s * 0.48f, cx, cy - s * 0.22f)
            cubicTo(cx + s * 0.5f, cy - s * 0.48f, cx + s * 0.62f, cy + s * 0.02f, cx, cy + s * 0.4f)
            close()
        }
        val r = s * 0.3f
        body(col, r) { p -> c.drawPath(path, p) }
        face(c, cx, cy - s * 0.02f, r)
    }

    private fun star(c: Canvas, cx: Float, cy: Float, size: Float, col: Int) {
        val outer = size * 0.5f
        val inner = outer * 0.5f
        val path = Path()
        for (i in 0 until 10) {
            val ang = -PI / 2 + i * PI / 5
            val rad = if (i % 2 == 0) outer else inner
            val px = cx + (cos(ang) * rad).toFloat()
            val py = cy + (sin(ang) * rad).toFloat() + size * 0.04f
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        val corner = CornerPathEffect(size * 0.08f)
        fill.pathEffect = corner
        stroke.pathEffect = corner
        body(col, size * 0.28f) { p -> c.drawPath(path, p) }
        fill.pathEffect = null
        stroke.pathEffect = null
        face(c, cx, cy + size * 0.06f, size * 0.26f)
    }

    private fun cloud(c: Canvas, cx: Float, cy: Float, s: Float, col: Int) {
        body(col, s * 0.3f) { p ->
            c.drawCircle(cx - s * 0.2f, cy + s * 0.04f, s * 0.2f, p)
            c.drawCircle(cx + s * 0.06f, cy - s * 0.08f, s * 0.26f, p)
            c.drawCircle(cx + s * 0.28f, cy + s * 0.08f, s * 0.17f, p)
            c.drawRoundRect(RectF(cx - s * 0.42f, cy + s * 0.02f, cx + s * 0.45f, cy + s * 0.25f), s * 0.12f, s * 0.12f, p)
        }
        face(c, cx + s * 0.03f, cy + s * 0.06f, s * 0.28f)
    }
}
