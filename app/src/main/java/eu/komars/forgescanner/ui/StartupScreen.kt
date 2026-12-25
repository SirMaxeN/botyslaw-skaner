package eu.komars.forgescanner.ui

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import eu.komars.forgescanner.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import eu.komars.forgescanner.ui.ScannerAppearance as S

/**
 * The one loading screen of app start: Botysław's hammer forges a glowing bar, everything centred. The update check and
 * the home screen both show it; the animation runs on a common clock, so changing the activity does not restart it.
 */
object StartupScreen {
    /** Shortest time on screen: at least one full strike, so the screen never just flashes. */
    const val MINIMUM_MILLIS = 1500L
    private var startedAt = 0L
    private var seenAt = 0L

    fun show(activity: Activity, message: String) {
        val now = SystemClock.uptimeMillis()
        val fresh = now - seenAt > 3000
        if (fresh) startedAt = now
        seenAt = now
        activity.window.statusBarColor = S.BACKGROUND
        activity.window.navigationBarColor = S.BACKGROUND
        fun dp(value: Int) = S.dp(activity, value)
        activity.setContentView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            clipChildren = false // The glow is wider than the picture.
            setBackgroundColor(S.BACKGROUND); setPadding(dp(24), dp(24), dp(24), dp(24))
            addView(Forge(activity), LinearLayout.LayoutParams(dp(220), dp(220)))
            addView(TextView(activity).apply {
                text = "Botysław Skaner"; textSize = 28f; setTextColor(S.FOREGROUND)
                setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(28) })
            addView(TextView(activity).apply {
                text = message; textSize = 14f; setTextColor(S.MUTED); gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
            addView(Shimmer(activity), LinearLayout.LayoutParams(dp(160), dp(4)).apply { topMargin = dp(24) })
            if (fresh && ValueAnimator.areAnimatorsEnabled()) {
                alpha = 0f; animate().alpha(1f).setDuration(260).start()
            }
        })
    }

    /** Time still needed before the next screen may replace this one. */
    fun remainingMillis() = (startedAt + MINIMUM_MILLIS - SystemClock.uptimeMillis()).coerceIn(0L, MINIMUM_MILLIS)

    private abstract class Animated(context: Context) : View(context) {
        protected val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val moving = ValueAnimator.areAnimatorsEnabled()
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        /** With system animations off: one still picture of the strike. */
        protected fun time(): Long = if (moving) SystemClock.uptimeMillis() - startedAt else StartupMotion.STILL_MILLIS
        override fun onDraw(canvas: Canvas) {
            seenAt = SystemClock.uptimeMillis()
            draw(canvas, time())
            if (moving) postInvalidateOnAnimation()
        }
        abstract fun draw(canvas: Canvas, time: Long)
    }

    private fun alpha(color: Int, value: Float) = Color.argb((value.coerceIn(0f, 1f) * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))
    private fun blend(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())

    private class Forge(context: Context) : Animated(context) {
        private val hammer = BitmapFactory.decodeResource(resources, R.drawable.startup_hammer)
        private val matrix = Matrix()
        private val area = RectF()
        private val hot = S.WARNING
        private val ember = S.STEP_COLORS[6]

        override fun draw(canvas: Canvas, time: Long) {
            val s = minOf(width, height).toFloat()
            val since = StartupMotion.sinceStrike(time)
            val heat = if (since == null) .35f else .35f + .65f * (1 - since).let { it * it }
            // The strike shakes the whole picture a little.
            val shake = if (since != null && since < .18f) sin(since * 70f) * (1 - since / .18f) * s * .010f else 0f
            canvas.save(); canvas.translate(0f, shake)
            brackets(canvas, s, time)
            val x = StartupMotion.IMPACT_X * s; val y = StartupMotion.IMPACT_Y * s

            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(x, y, s * .42f, alpha(ember, .42f * heat), alpha(ember, 0f), Shader.TileMode.CLAMP)
            canvas.drawCircle(x, y, s * .42f, paint)
            // The glowing bar: hottest where the hammer lands, cooling towards its ends.
            area.set(s * .24f, y, s * .82f, y + s * .055f)
            val edge = blend(S.CONTROL, ember, heat * .55f)
            paint.shader = LinearGradient(area.left, 0f, area.right, 0f, intArrayOf(edge, blend(ember, hot, heat), edge), floatArrayOf(0f, (x - area.left) / area.width(), 1f), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(area, s * .018f, s * .018f, paint)
            paint.shader = null

            if (since != null) {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = s * .012f * (1 - since)
                paint.color = alpha(hot, .55f * (1 - since) * (1 - since))
                val reach = s * (.06f + .30f * since)
                area.set(x - reach, y - reach * .32f, x + reach, y + reach * .32f)
                canvas.drawOval(area, paint)
            }
            val scale = s * StartupMotion.HAMMER_HEIGHT / hammer.height
            matrix.setScale(scale, scale)
            matrix.postTranslate((StartupMotion.PIVOT_X * s) - hammer.width * StartupMotion.GRIP_X * scale, (StartupMotion.PIVOT_Y * s) - hammer.height * StartupMotion.GRIP_Y * scale)
            matrix.postRotate(StartupMotion.angle(time), StartupMotion.PIVOT_X * s, StartupMotion.PIVOT_Y * s)
            canvas.drawBitmap(hammer, matrix, paint.apply { style = Paint.Style.FILL; color = Color.WHITE })
            if (since != null) sparks(canvas, s, x, y, since, StartupMotion.cycle(time))
            canvas.restore()
        }

        private fun brackets(canvas: Canvas, s: Float, time: Long) {
            val pulse = (sin(time / 1000.0 * PI) * .5 + .5).toFloat()
            val inset = s * (.03f + .012f * pulse); val length = s * .15f; val radius = s * .05f
            paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = s * .022f; paint.strokeCap = Paint.Cap.ROUND
            paint.color = alpha(S.ACCENT, .55f + .45f * pulse)
            for (corner in 0 until 4) {
                canvas.save()
                canvas.scale(if (corner % 2 == 0) 1f else -1f, if (corner < 2) 1f else -1f, s / 2, s / 2)
                canvas.drawLine(inset, inset + length, inset, inset + radius, paint)
                area.set(inset, inset, inset + radius * 2, inset + radius * 2); canvas.drawArc(area, 180f, 90f, false, paint)
                canvas.drawLine(inset + radius, inset, inset + length, inset, paint)
                canvas.restore()
            }
        }

        private fun sparks(canvas: Canvas, s: Float, x: Float, y: Float, since: Float, cycle: Long) {
            paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND
            for (i in 0 until 18) {
                fun random(salt: Int): Float { val v = sin((cycle * 57 + i * 131 + salt * 17) * 12.9898) * 43758.5453; return (v - kotlin.math.floor(v)).toFloat() }
                val life = .45f + .55f * random(1); if (since > life) continue
                val direction = (-PI * (.06 + .88 * random(2))).toFloat(); val speed = s * (.30f + .42f * random(3))
                fun px(t: Float) = x + cos(direction) * speed * t
                fun py(t: Float) = y + sin(direction) * speed * t + s * .55f * t * t
                val fade = 1 - since / life; val tail = (since - .05f).coerceAtLeast(0f)
                paint.strokeWidth = s * (.007f + .009f * random(4)) * (.4f + .6f * fade)
                paint.color = alpha(blend(ember, hot, fade), fade)
                canvas.drawLine(px(tail), py(tail), px(since), py(since), paint)
            }
        }
    }

    /** Slim progress line: a light runs along it because the length of the work is not known. */
    private class Shimmer(context: Context) : Animated(context) {
        override fun draw(canvas: Canvas, time: Long) {
            val w = width.toFloat(); val h = height.toFloat()
            paint.style = Paint.Style.FILL; paint.shader = null; paint.color = S.CONTROL
            canvas.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, paint)
            val at = (time % 1500) / 1500f; val eased = at * at * (3 - 2 * at)
            val length = w * .42f; val left = -length + (w + length) * eased
            paint.shader = LinearGradient(left, 0f, left + length, 0f, intArrayOf(alpha(S.ACCENT, 0f), S.ACCENT, S.WARNING), floatArrayOf(0f, .7f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(left.coerceAtLeast(0f), 0f, (left + length).coerceAtMost(w), h, h / 2, h / 2, paint)
            paint.shader = null
        }
    }
}

/** The hammer's timing, free of Android so it can be unit-tested. Positions are shares of the square picture. */
internal object StartupMotion {
    const val CYCLE_MILLIS = 1500L
    const val PIVOT_X = .16f; const val PIVOT_Y = .62f
    const val HAMMER_HEIGHT = .62f
    /** The hammer is held at the end of its handle; shares of the picture of the hammer. */
    const val GRIP_X = .21f; const val GRIP_Y = .90f
    const val IMPACT_X = .57f; const val IMPACT_Y = .806f
    private const val RAISED = -15f; private const val DOWN = 55f; private const val REST = 35f
    private const val STRIKE = .72f
    /** The first cycle starts with the hammer going up, close to the top. */
    private const val OFFSET = 450L
    const val STILL_MILLIS = 400L

    private fun phase(time: Long) = ((time + OFFSET) % CYCLE_MILLIS) / CYCLE_MILLIS.toFloat()
    fun cycle(time: Long) = ((time + OFFSET) - (STRIKE * CYCLE_MILLIS).toLong()).coerceAtLeast(0) / CYCLE_MILLIS
    private fun smooth(t: Float) = t * t * (3 - 2 * t)
    fun angle(time: Long): Float {
        val t = phase(time)
        return when {
            t < .50f -> REST + (RAISED - REST) * smooth(t / .50f)
            t < .60f -> RAISED
            t < STRIKE -> { val fall = (t - .60f) / (STRIKE - .60f); RAISED + (DOWN - RAISED) * fall * fall }
            else -> DOWN + (REST - DOWN) * smooth((t - STRIKE) / (1 - STRIKE))
        }
    }
    /** 0..1 through the glow and sparks after the latest strike, or null while there are none. */
    fun sinceStrike(time: Long): Float? {
        val passed = time + OFFSET - (STRIKE * CYCLE_MILLIS).toLong()
        if (passed < 0) return null
        return ((passed % CYCLE_MILLIS) / 850f).takeIf { it < 1f }
    }
}
