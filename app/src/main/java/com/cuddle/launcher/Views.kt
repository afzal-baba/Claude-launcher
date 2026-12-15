package com.cuddle.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.hypot
import kotlin.math.min
import kotlin.random.Random

data class IconStyle(val iconPx: Int, val showLabels: Boolean, val look: CuddleTheme)

object IconViews {
    fun shapeDrawable(kind: Int, color: Int, size: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        if (kind == 0) shape = GradientDrawable.OVAL
        else cornerRadius = size * (if (kind == 1) 0.34f else 0.22f)
    }

    fun make(ctx: Context, style: IconStyle): Triple<LinearLayout, ImageView, TextView> {
        val d = ctx.resources.displayMetrics.density
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((2 * d).toInt(), (6 * d).toInt(), (2 * d).toInt(), (6 * d).toInt())
            isClickable = true
            isFocusable = true
            val tv = TypedValue()
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
            if (tv.resourceId != 0) foreground = ctx.getDrawable(tv.resourceId)
        }
        val img = ImageView(ctx).apply {
            background = shapeDrawable(style.look.shape, style.look.iconBg, style.iconPx)
            val p = (style.iconPx * 0.14f).toInt()
            setPadding(p, p, p, p)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        root.addView(img, LinearLayout.LayoutParams(style.iconPx, style.iconPx))
        val label = TextView(ctx).apply {
            textSize = 12f
            setTextColor(style.look.text)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setShadowLayer(3f, 0f, 1f, style.look.labelShadow)
            visibility = if (style.showLabels) View.VISIBLE else View.GONE
        }
        root.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (4 * d).toInt()
        })
        return Triple(root, img, label)
    }
}

class IconAdapter(
    private val style: IconStyle,
    private val onClick: (AppInfo) -> Unit,
    private val onLong: (AppInfo) -> Unit,
) : RecyclerView.Adapter<IconAdapter.VH>() {

    var items: List<AppInfo> = emptyList()
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    class VH(val root: LinearLayout, val img: ImageView, val label: TextView) : RecyclerView.ViewHolder(root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val (root, img, label) = IconViews.make(parent.context, style)
        root.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        return VH(root, img, label)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val app = items[position]
        h.img.setImageDrawable(app.icon)
        h.label.text = app.label
        h.root.contentDescription = app.label
        h.root.setOnClickListener { onClick(app) }
        h.root.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onLong(app)
            true
        }
    }

    override fun getItemCount() = items.size
}

/** Gradient wallpaper with soft dots and a big faded character. */
class WallpaperView(ctx: Context, private val look: CuddleTheme) : View(ctx) {
    private val bg = Paint()
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        bg.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), look.bgTop, look.bgBottom, Shader.TileMode.CLAMP)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawRect(0f, 0f, w, h, bg)
        val rnd = Random(7)
        val d = resources.displayMetrics.density
        dot.color = look.dots
        repeat(40) {
            c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, (2 + rnd.nextInt(5)) * d, dot)
        }
        val save = c.saveLayerAlpha(0f, 0f, w, h, look.charAlpha)
        CharacterArt.draw(c, look.character, w * 0.7f, h * 0.62f, w * 0.62f, CharacterArt.defaultColor(look.character))
        c.restoreToCount(save)
    }
}

/** Small preview of a sticker, used in the picker. */
class StickerPreview(ctx: Context, private val type: Int) : View(ctx) {
    override fun onDraw(c: Canvas) {
        val s = min(width, height).toFloat()
        CharacterArt.draw(c, type, width / 2f, height / 2f, s * 0.85f, CharacterArt.defaultColor(type))
    }
}

/** A sticker on the home screen: tap to open, drag to move, long-press for options. */
class StickerView(
    ctx: Context,
    val sticker: Sticker,
    private val listener: Listener,
) : View(ctx) {

    interface Listener {
        fun onTap(s: Sticker)
        fun onLongPress(s: Sticker)
        fun onDragState(dragging: Boolean)
        fun onMoved(s: Sticker)
    }

    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var startX = 0f
    private var startY = 0f
    private var dragging = false
    private var longFired = false
    private val color = CharacterArt.defaultColor(sticker.type)

    private val longPress = Runnable {
        longFired = true
        animate().scaleX(1f).scaleY(1f).setDuration(100).start()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        listener.onLongPress(sticker)
    }

    init {
        contentDescription = "Sticker: ${sticker.label}"
    }

    override fun onDraw(c: Canvas) {
        val s = min(width, height).toFloat()
        CharacterArt.draw(c, sticker.type, width / 2f, height / 2f, s * 0.9f, color)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY
                startX = x; startY = y
                dragging = false; longFired = false
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                parent?.requestDisallowInterceptTouchEvent(true)
                animate().scaleX(1.08f).scaleY(1.08f).setDuration(100).start()
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downX
                val dy = e.rawY - downY
                if (!dragging && !longFired && hypot(dx, dy) > slop) {
                    dragging = true
                    removeCallbacks(longPress)
                    listener.onDragState(true)
                }
                if (dragging) {
                    val p = parent as View
                    val maxX = (p.width - width * 0.7f).coerceAtLeast(0f)
                    val maxY = (p.height - height * 0.7f).coerceAtLeast(0f)
                    x = (startX + dx).coerceIn(-width * 0.3f, maxX)
                    y = (startY + dy).coerceIn(0f, maxY)
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPress)
                animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                if (dragging) {
                    sticker.x = x
                    sticker.y = y
                    listener.onDragState(false)
                    listener.onMoved(sticker)
                } else if (!longFired) {
                    performClick()
                    listener.onTap(sticker)
                }
                dragging = false
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPress)
                animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                if (dragging) listener.onDragState(false)
                dragging = false
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
