package com.devtoggle.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.graphics.PathParser
import kotlin.math.hypot
import kotlin.math.max

/**
 * Full-screen answer to a switch: the app's accent colour spreads from the switch, a line
 * drawing of the setting moves, and the colour runs back into the switch. A tap skips it.
 * Turning off plays the drawing backwards, in the accent colour on the dark card colour.
 */
class WaveFx(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    enum class Motif { DEV, USB, WIFI, AWAKE, UNPLUG, TIMER }

    private var motif = Motif.DEV
    private var timeline = WaveTimeline(true)
    private var ms = 0f
    private var originX = 0f
    private var originY = 0f
    private var title = ""
    private var note = ""
    private var ink = 0
    private var animator: ValueAnimator? = null

    val playing get() = animator != null

    private val dp = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val accent = context.getColor(R.color.accent)
    private val dark = context.getColor(R.color.card)
    private val ground = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3 * dp
        color = accent
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 9f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val spring = OvershootInterpolator(1.6f)
    private val slow = DecelerateInterpolator(1.8f)

    init {
        visibility = GONE
        setOnClickListener { skip() }
    }

    /**
     * [from] is the view the colour comes out of; null = the USB port, bottom centre.
     * [bright] = accent ground (something is on now), else the dark ground.
     */
    fun play(
        motif: Motif, on: Boolean, title: String, note: String, from: View?,
        fromEnd: Boolean = true, bright: Boolean = on
    ) {
        animator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) return // animations are turned off in the phone's settings
        this.motif = motif
        this.title = title
        this.note = note
        timeline = WaveTimeline(on)
        ground.color = if (bright) accent else dark
        ink = if (bright) context.getColor(R.color.bg) else accent
        val root = parent as View
        if (from == null) {
            originX = root.width / 2f
            originY = root.height.toFloat()
        } else {
            val a = IntArray(2)
            val b = IntArray(2)
            root.getLocationInWindow(a)
            from.getLocationInWindow(b)
            originX = b[0] - a[0] + if (fromEnd) from.width - 40 * dp else from.width / 2f
            originY = b[1] - a[1] + from.height / 2f
        }
        ms = 0f
        visibility = VISIBLE
        animator = ValueAnimator.ofFloat(0f, timeline.total).apply {
            duration = timeline.total.toLong()
            interpolator = LinearInterpolator()
            addUpdateListener { ms = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animator !== animation) return
                    animator = null
                    visibility = GONE
                }
            })
            start()
        }
    }

    private fun skip() {
        val a = animator ?: return
        if (ms < timeline.closeAt) a.setCurrentFraction(timeline.closeAt / timeline.total)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    private val clip = Path()

    override fun onDraw(canvas: Canvas) {
        val reach = hypot(max(originX, width - originX), max(originY, height - originY))
        clip.rewind()
        clip.addCircle(originX, originY, reach * timeline.cover(ms), Path.Direction.CW)
        // The disc is drawn (smooth edge); the clip only keeps the drawing inside it.
        canvas.drawCircle(originX, originY, reach * timeline.cover(ms), ground)
        if (ground.color == dark) canvas.drawCircle(originX, originY, reach * timeline.cover(ms), rim)
        canvas.save()
        canvas.clipPath(clip)

        val size = 210 * dp
        val top = height / 2f - size * 0.62f
        canvas.save()
        canvas.translate((width - size) / 2f, top)
        canvas.scale(size / 120f, size / 120f)
        drawMotif(canvas)
        canvas.restore()

        text.color = ink
        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = 24 * sp
        val base = top + size + 48 * dp
        canvas.drawText(title, width / 2f, base, text)
        text.typeface = Typeface.DEFAULT
        text.textSize = 17 * sp
        canvas.drawText(note, width / 2f, base + 28 * sp, text)
        canvas.restore()
    }

    // --- Drawings, on a 120 x 120 grid ------------------------------------

    private fun p(delay: Int, duration: Int) = timeline.part(ms, delay.toFloat(), duration.toFloat())

    private fun tint(alpha: Float) {
        val c = Color.argb((255 * alpha.coerceIn(0f, 1f)).toInt(), Color.red(ink), Color.green(ink), Color.blue(ink))
        line.color = c
        fill.color = c
    }

    private inline fun Canvas.at(dx: Float = 0f, dy: Float = 0f, scale: Float = 1f, turn: Float = 0f, draw: Canvas.() -> Unit) {
        save()
        translate(dx, dy)
        rotate(turn, 60f, 60f)
        scale(scale, scale, 60f, 60f)
        draw()
        restore()
    }

    private fun drawMotif(c: Canvas) {
        tint(1f)
        when (motif) {
            Motif.DEV -> {
                val t = p(60, 480)
                val s = 34 * (1 - spring.getInterpolation(t))
                tint(t * 2)
                c.at(dx = s) { drawPath(BRACKET_L, line) }
                c.at(dx = -s) { drawPath(BRACKET_R, line) }
                val m = slow.getInterpolation(p(260, 300))
                if (m > 0f) {
                    tint(1f)
                    c.drawLine(70f, 24f, 70f - 20 * m, 24f + 72 * m, line)
                }
            }
            Motif.USB -> {
                val s = 1 - spring.getInterpolation(p(40, 430))
                c.at(dx = -90 * s) { plug() }
                c.at(dx = 90 * s) { socket() }
                val t = p(430, 260)
                if (t > 0f) {
                    tint(t * 2)
                    c.at(scale = 0.6f + 0.4f * spring.getInterpolation(t)) { drawPath(SPARKS, line) }
                }
            }
            Motif.WIFI -> SIGNAL.forEachIndexed { i, arc ->
                val t = p(60 + i * 120, 340)
                if (t > 0f) {
                    val s = spring.getInterpolation(t)
                    tint(t * 2)
                    c.at(dy = 26 * (1 - s), scale = 0.5f + 0.5f * s) {
                        if (arc == null) drawCircle(60f, 98f, 9f, fill) else drawPath(arc, line)
                    }
                }
            }
            Motif.AWAKE -> {
                val t = p(40, 460)
                val s = spring.getInterpolation(t)
                tint(t * 2)
                c.at(dy = 50 * (1 - s), scale = 0.4f + 0.6f * s) { drawCircle(60f, 60f, 22f, fill) }
                val r = p(260, 480)
                if (r > 0f) {
                    val g = spring.getInterpolation(r)
                    tint(r * 2)
                    c.at(scale = 0.4f + 0.6f * g, turn = -90 * (1 - g)) { drawPath(RAYS, line) }
                }
            }
            Motif.UNPLUG -> {
                val s = spring.getInterpolation(p(220, 420))
                c.at(dx = -20 * s, turn = -8 * s) { plug() }
                c.at(dx = 20 * s) { socket() }
            }
            Motif.TIMER -> {
                val sweep = slow.getInterpolation(p(40, 620))
                if (sweep > 0f) c.drawArc(12f, 12f, 108f, 108f, -90f, 360 * sweep, false, line)
                c.drawLine(60f, 60f, 76f, 60f, line)
                c.at(turn = -360 * (1 - slow.getInterpolation(p(40, 680)))) { drawLine(60f, 60f, 60f, 30f, line) }
            }
        }
    }

    private fun Canvas.plug() {
        drawLine(-60f, 60f, 14f, 60f, line)
        drawRoundRect(14f, 38f, 48f, 82f, 9f, 9f, fill)
        drawLine(50f, 50f, 62f, 50f, line)
        drawLine(50f, 70f, 62f, 70f, line)
    }

    private fun Canvas.socket() {
        drawLine(106f, 60f, 180f, 60f, line)
        drawPath(SOCKET, fill)
    }

    private companion object {
        fun path(d: String): Path = PathParser.createPathFromPathData(d)
        val BRACKET_L = path("M38,34 L12,60 L38,86")
        val BRACKET_R = path("M82,34 L108,60 L82,86")
        val SOCKET = path("M66,38 h22 a18,18 0 0 1 18,18 v8 a18,18 0 0 1 -18,18 H66 z")
        val SPARKS = path("M64,24 V8 M44,28 L34,14 M84,28 L94,14 M64,96 v16 M44,92 L34,106 M84,92 L94,106")
        val RAYS = path(
            "M60,22 V6 M60,98 v16 M22,60 H6 M98,60 h16 M33,33 L22,22 M87,33 L98,22 M33,87 L22,98 M87,87 L98,98"
        )
        /** null = the dot. */
        val SIGNAL = listOf(
            null,
            path("M40,76 a28,28 0 0 1 40,0"),
            path("M23,57 a52,52 0 0 1 74,0"),
            path("M6,38 a76,76 0 0 1 108,0")
        )
    }
}
