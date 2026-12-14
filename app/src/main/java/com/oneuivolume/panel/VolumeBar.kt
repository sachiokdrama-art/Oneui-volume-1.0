package com.oneuivolume.panel

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs
import kotlin.math.roundToInt

/** Satu bar volume vertikal ala One UI: isi terang naik dari bawah, ikon di dalam bar. */
class VolumeBar(context: Context, val def: StreamDef) : View(context) {

    var onUserChange: ((Int) -> Unit)? = null
    var onIconTap: (() -> Unit)? = null
    var onTouching: ((Boolean) -> Unit)? = null
    var haptic = true

    var level = 0
        private set
    private var maxLevel = 15
    private var shown = 0f              // 0..1 yang ditampilkan

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3A3A3F.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF1F1F6.toInt() }
    private val clip = Path()
    private val iconSize = context.dp(22)

    private fun tinted(res: Int, color: Int): Drawable =
        ContextCompat.getDrawable(context, res)!!.mutate().also { it.setTint(color) }

    private val iconLight = tinted(def.icon, 0xFFD6D6DB.toInt())
    private val iconDark = tinted(def.icon, 0xFF1B1B1D.toInt())
    private val muteLight = tinted(R.drawable.ic_mute, 0xFFD6D6DB.toInt())
    private val muteDark = tinted(R.drawable.ic_mute, 0xFF1B1B1D.toInt())

    private val holder = FloatValueHolder(0f)
    private val spring = SpringAnimation(holder)
        .setSpring(SpringForce().setStiffness(500f).setDampingRatio(0.8f))
        .also { it.addUpdateListener { _, v, _ -> shown = v / 1000f; invalidate() } }

    private var dragging = false
    private var downY = 0f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        clip.reset()
        val r = w / 2f
        clip.addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, Path.Direction.CW)
    }

    fun setLevel(l: Int, max: Int, animate: Boolean = true) {
        maxLevel = max.coerceAtLeast(1)
        level = l
        if (dragging) { invalidate(); return }
        val t = 1000f * l / maxLevel
        if (animate) spring.animateToFinalPosition(t)
        else { spring.cancel(); holder.value = t; shown = t / 1000f }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val frac = shown.coerceIn(0f, 1f)
        val top = h * (1f - frac)
        val l = ((w - iconSize) / 2).toInt()
        val t = (h - iconSize - context.dp(12)).toInt()
        val muted = level == 0

        canvas.save()
        canvas.clipPath(clip)
        canvas.drawRect(0f, 0f, w, h, track)
        canvas.drawRect(0f, top, w, h, fill)

        val a = if (muted) muteLight else iconLight
        a.setBounds(l, t, l + iconSize, t + iconSize)
        a.draw(canvas)

        canvas.save()
        canvas.clipRect(0f, top, w, h)
        val b = if (muted) muteDark else iconDark
        b.setBounds(l, t, l + iconSize, t + iconSize)
        b.draw(canvas)
        canvas.restore()
        canvas.restore()
    }

    private fun press(p: Boolean) {
        animate().scaleX(if (p) 1.08f else 1f).setDuration(180).start()
    }

    private fun fromTouch(y: Float, animate: Boolean) {
        val frac = (1f - y / height).coerceIn(0f, 1f)
        val nl = (frac * maxLevel).roundToInt()
        if (animate) {
            spring.animateToFinalPosition(1000f * nl / maxLevel)
        } else {
            spring.cancel(); holder.value = frac * 1000f; shown = frac
        }
        if (nl != level) {
            level = nl
            if (haptic) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onUserChange?.invoke(nl)
        }
        invalidate()
    }

    private fun finish() {
        if (dragging) spring.animateToFinalPosition(1000f * level / maxLevel)
        dragging = false
        press(false)
        onTouching?.invoke(false)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                downY = e.y; dragging = false
                press(true); onTouching?.invoke(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(e.y - downY) > slop) { dragging = true; spring.cancel() }
                if (dragging) fromTouch(e.y, false)
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging) {
                    if (downY > height - context.dp(56)) onIconTap?.invoke()
                    else fromTouch(e.y, true)
                }
                finish()
            }
            MotionEvent.ACTION_CANCEL -> finish()
        }
        return true
    }

    override fun onDetachedFromWindow() {
        spring.cancel()
        super.onDetachedFromWindow()
    }
}
