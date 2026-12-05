package eu.komars.forgescanner.ui.tutorial

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import eu.komars.forgescanner.ui.ScannerAppearance as S
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Botysław, the tutorial mascot: a flat cartoon forge hammer with a face and Polish hussar wings, drawn in code (no
 * bitmap assets): polished steel head with rounded striking faces, leather-wrapped handle, white and red collar.
 * It moves only by a very slight lean, squash and stretch and hops (no rotation, user decision 2026-12-05): it bobs,
 * blinks, talks while a tip is typed, waves, points at the highlighted control, worries on problem tips and cheers.
 */
class MascotView(context: Context) : View(context) {
    private companion object {
        const val BODY = .76f
        /** Design y of the button edge in peek mode: below the head, where the licking tongue tip reaches. */
        const val PEEK_EDGE = 61f
        /** Gradient fills multiply by the paint alpha on Android: reset it so earlier translucent strokes do not leak. */
        const val OPAQUE = -0x1000000
    }
    /** LICK: hugs the button on its left and licks it like a sweet, eyes squeezed happily, hearts floating. */
    enum class Mood { HELLO, IDLE, POINT_LEFT, POINT_RIGHT, POINT_UP, POINT_DOWN, WORRY, CHEER, SLEEP, LICK }

    var mood = Mood.HELLO
        set(value) { field = value; invalidate() }
    /** True while the bubble text is being typed: the mouth moves. */
    var talking = false
    /**
     * Peeking from behind a button (user's choice 2026-12-05, idea 3): everything below [edgePx] is hidden as if
     * behind the button, the hands hold its top edge and the tongue licks it. Used with [Mood.LICK].
     */
    var peek = false

    private fun scaleNow() = minOf(width / 108f, height / 138f)
    private fun originX(scale: Float) = (width - 100f * scale) / 2f
    private fun originY(scale: Float) = (height - 138f * scale) / 2f + 18f * scale
    /** View y (px) of the button edge in peek mode: just under the head, where the tongue tip reaches. */
    fun edgePx(): Float { val s = scaleNow(); return originY(s) + (82f + (PEEK_EDGE - 82f) * BODY) * s }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private var time = 0f
    private var blinkAt = 2.2f
    private val animated = ValueAnimator.areAnimatorsEnabled()
    private val ticker = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        var last = 0L
        addUpdateListener {
            val now = it.currentPlayTime
            time += ((now - last).coerceIn(0, 100)) / 1000f; last = now
            invalidate()
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (animated) ticker.start() }
    override fun onDetachedFromWindow() { ticker.cancel(); super.onDetachedFromWindow() }

    private fun shade(top: Int, bottom: Int, y0: Float, y1: Float) =
        LinearGradient(0f, y0, 0f, y1, top, bottom, Shader.TileMode.CLAMP)

    override fun onDraw(canvas: Canvas) {
        // Design space 100 x 120, centred and scaled into the view, with room around it for hops (up to 18 above),
        // squash (wider) and the wing tips, so nothing is clipped by the view bounds.
        val scale = scaleNow()
        canvas.save()
        if (peek) canvas.clipRect(0f, 0f, width.toFloat(), edgePx())
        canvas.translate(originX(scale), originY(scale))
        canvas.scale(scale, scale)
        val sleeping = mood == Mood.SLEEP
        // Flat cartoon motion: a very slight lean (skew around the feet), squash and stretch, and hops. No rotation.
        var lift = 0f; var lean: Float; var sx = 1f; var sy = 1f
        when (mood) {
            Mood.CHEER -> {
                val p = (time % 2.4f) / 2.4f
                when {
                    p < .12f -> { val q = sin(p / .12f * PI.toFloat()); sx = 1f + .14f * q; sy = 1f - .16f * q } // crouch
                    p < .52f -> { val q = (p - .12f) / .4f; lift = -sin(q * PI.toFloat()) * 18f; sy = 1f + .12f * (1f - q); sx = 1f - .08f * (1f - q) } // jump
                    p < .64f -> { val q = sin((p - .52f) / .12f * PI.toFloat()); sx = 1f + .16f * q; sy = 1f - .14f * q } // land
                }
                lean = sin(time * 3f) * .015f
            }
            Mood.HELLO -> {
                val p = (time % 3.2f) / 3.2f
                if (p < .22f) { val q = p / .22f; lift = -sin(q * PI.toFloat()) * 8f; sy = 1f + .06f * sin(q * PI.toFloat()) }
                else if (p < .3f) { val q = sin((p - .22f) / .08f * PI.toFloat()); sx = 1f + .1f * q; sy = 1f - .1f * q }
                lean = sin(time * 2.2f) * .02f
            }
            Mood.POINT_LEFT -> lean = -.04f + sin(time * 3f) * .008f
            Mood.POINT_RIGHT -> lean = .04f + sin(time * 3f) * .008f
            Mood.POINT_UP -> { lean = 0f; sy = 1f + .04f * abs(sin(time * 3f)); sx = 2f - sy }
            Mood.POINT_DOWN -> { lean = sin(time * 2f) * .01f; sy = 1f - .04f * abs(sin(time * 3f)); sx = 2f - sy }
            Mood.WORRY -> { lean = sin(time * 11f) * .012f; sx = 1f + .015f * sin(time * 11f) }
            Mood.SLEEP -> { lean = -.015f; sy = 1f + .025f * sin(time * 1.4f); sx = 2f - sy }
            Mood.IDLE -> { lean = sin(time * 1.3f) * .02f; sy = 1f + .02f * sin(time * 2.6f); sx = 2f - sy }
            Mood.LICK -> { lean = if (peek) 0f else -.05f + sin(time * 6f) * .015f; sy = 1f + .02f * abs(sin(time * 6f)); sx = 2f - sy }
        }
        if (talking && !sleeping) sy += .015f * sin(time * 14f)
        val bob = if (peek) -abs(sin(time * 3f)) * 1.2f else if (sleeping) sin(time * 1.4f) * 1.2f else sin(time * 2.6f) * 1.6f

        // Ground shadow stays put and shrinks while the body is in the air.
        paint.shader = null; paint.style = Paint.Style.FILL
        paint.color = 0x55000000
        val air = 1f + lift / 40f
        val rx = 20f * air * maxOf(.6f, abs(sx)); val ry = 3f * air
        if (!peek) { rect.set(50f - rx, 115f - ry, 50f + rx, 115f + ry); canvas.drawOval(rect, paint) }

        canvas.translate(0f, bob + lift)
        canvas.translate(50f, 114f); canvas.skew(-lean, 0f); canvas.scale(sx, sy); canvas.translate(-50f, -114f)
        // The body is drawn smaller than the design space so the hussar wings fit above the head.
        canvas.scale(BODY, BODY, 50f, 82f)

        drawWings(canvas)
        drawHandle(canvas)
        drawHead(canvas)
        drawFace(canvas, sleeping)
        if (!peek) drawArms(canvas)
        canvas.save(); canvas.scale(BODY, BODY, 50f, 82f); drawExtras(canvas); canvas.restore()
        canvas.restore()
        if (peek) drawEdgeHands(canvas, scale)
    }

    /** Peek mode: two hands gripping the button's top edge, outside the clip so they sit on the button. */
    private fun drawEdgeHands(canvas: Canvas, scale: Float) {
        val y = edgePx(); val r = 4.2f * BODY * scale
        for (dx in floatArrayOf(-18f, 18f)) {
            val x = originX(scale) + (50f + dx * BODY) * scale
            paint.color = OPAQUE; paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(x - r, y - r, x + r, y + r, 0xFFE6ECF3.toInt(), 0xFF9AA6B6.toInt(), Shader.TileMode.CLAMP)
            canvas.drawCircle(x, y, r, paint)
        }
        paint.shader = null
    }

    /** Polish hussar wings behind the head: a wooden arc with a gold tip and white feathers, gently flapping. */
    private fun drawWings(canvas: Canvas) {
        val flap = if (mood == Mood.CHEER || mood == Mood.HELLO || mood == Mood.LICK) sin(time * 8f) * 6f else sin(time * 1.6f) * 2f
        for (side in intArrayOf(-1, 1)) {
            val sd = side.toFloat()
            val x0 = 50f + sd * 6f; val y0 = 50f
            val x1 = 50f + sd * 47f; val y1 = 30f
            val x2 = 50f + sd * 27f; val y2 = -13f
            canvas.save(); canvas.rotate(sd * flap, x0, y0)
            for (i in 0 until 13) {
                val t = .2f + i * .066f; val u = 1f - t
                val x = u * u * x0 + 2f * u * t * x1 + t * t * x2
                val y = u * u * y0 + 2f * u * t * y1 + t * t * y2
                val tx = 2f * u * (x1 - x0) + 2f * t * (x2 - x1)
                val ty = 2f * u * (y1 - y0) + 2f * t * (y2 - y1)
                val l = kotlin.math.hypot(tx, ty)
                var nx = ty / l * sd; var ny = -tx / l * sd
                if (nx * sd < 0f) { nx = -nx; ny = -ny }
                var dx = nx * .75f; var dy = ny * .75f - .55f
                val dl = kotlin.math.hypot(dx, dy); dx /= dl; dy /= dl
                val len = 11f + 8f * t
                val ex = x + dx * len; val ey = y + dy * len
                val px = -dy * 2.7f; val py = dx * 2.7f
                paint.style = Paint.Style.FILL
                paint.color = OPAQUE; paint.shader = LinearGradient(x, y, ex, ey, 0xFFC9D2DE.toInt(), 0xFFFFFFFF.toInt(), Shader.TileMode.CLAMP)
                path.reset(); path.moveTo(x + px, y + py); path.quadTo(ex + px * 1.2f, ey + py * 1.2f, ex, ey)
                path.quadTo(ex - px * 1.2f, ey - py * 1.2f, x - px, y - py); path.close(); canvas.drawPath(path, paint)
                paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = .7f; paint.color = 0x8C465264.toInt()
                canvas.drawLine(x, y, ex - dx * 2f, ey - dy * 2f, paint)
            }
            path.reset(); path.moveTo(x0, y0); path.quadTo(x1, y1, x2, y2)
            paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND
            paint.color = 0xFF7A4A26.toInt(); paint.strokeWidth = 3.6f; canvas.drawPath(path, paint)
            paint.color = 0xFFD9A441.toInt(); paint.strokeWidth = 1.4f; canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL; paint.color = 0xFFE8B84E.toInt(); canvas.drawCircle(x2, y2, 2.6f, paint)
            canvas.restore()
        }
    }

    private fun drawHandle(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = OPAQUE; paint.shader = LinearGradient(44f, 0f, 56f, 0f, 0xFF8B5A35.toInt(), 0xFF5A371F.toInt(), Shader.TileMode.CLAMP)
        rect.set(44f, 54f, 56f, 106f); canvas.drawRoundRect(rect, 4f, 4f, paint)
        paint.shader = null; paint.color = 0xFF3F2615.toInt(); paint.strokeWidth = 1.4f; paint.style = Paint.Style.STROKE
        canvas.save(); canvas.clipRect(44f, 54f, 56f, 106f)
        var y = 56f
        while (y < 108f) { canvas.drawLine(43f, y + 3f, 57f, y - 1f, paint); y += 6f }
        canvas.restore()
        // Steel pommel, and a white and red collar: a small nod to the Polish flag.
        paint.style = Paint.Style.FILL
        paint.color = OPAQUE; paint.shader = shade(0xFFE3EAF2.toInt(), 0xFF5E6B7C.toInt(), 103f, 113f)
        rect.set(42f, 103f, 58f, 113f); canvas.drawRoundRect(rect, 4f, 4f, paint)
        paint.shader = null
        paint.color = 0xFFF4F6FA.toInt(); rect.set(41f, 50f, 59f, 55f); canvas.drawRoundRect(rect, 2f, 2f, paint)
        paint.color = 0xFFD8303D.toInt(); rect.set(41f, 54.5f, 59f, 59f); canvas.drawRoundRect(rect, 2f, 2f, paint)
    }

    private fun drawHead(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = OPAQUE; paint.shader = shade(0xFFF1F5FA.toInt(), 0xFF7D8A9C.toInt(), 13f, 53f)
        rect.set(14f, 13f, 86f, 53f); canvas.drawRoundRect(rect, 4f, 4f, paint)
        paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.strokeCap = Paint.Cap.ROUND
        paint.color = 0x8CFFFFFF.toInt(); canvas.drawLine(24f, 17f, 68f, 17f, paint)
        // Striking faces: rounded steel drums, darker towards the outer edge, with a seam where they meet the body.
        val edge = 0xFF5D6A7C.toInt(); val mid = 0xFFC9D2DD.toInt(); val hi = 0xFFEEF2F7.toInt()
        for ((x0, x1, outer) in listOf(Triple(5f, 19f, false), Triple(81f, 95f, true))) {
            paint.style = Paint.Style.FILL
            paint.color = OPAQUE; paint.shader = if (outer) LinearGradient(x0, 0f, x1, 0f, intArrayOf(mid, hi, edge), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
                else LinearGradient(x0, 0f, x1, 0f, intArrayOf(edge, hi, mid), floatArrayOf(0f, .65f, 1f), Shader.TileMode.CLAMP)
            rect.set(x0, 9f, x1, 57f); canvas.drawRoundRect(rect, 7f, 7f, paint)
            paint.color = OPAQUE; paint.shader = shade(0x2EFFFFFF, 0x59141E2D, 9f, 57f); canvas.drawRoundRect(rect, 7f, 7f, paint)
            paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.2f; paint.color = 0x731E2837
            val seam = if (outer) x0 + .6f else x1 - .6f
            canvas.drawLine(seam, 12f, seam, 54f, paint)
        }
    }

    /** Arm angles in degrees (0 = right, 90 = down) for the current mood and moment. */
    private fun armAngles(): Pair<Float, Float> {
        val wave = sin(time * 7f) * 22f
        return when (mood) {
            Mood.HELLO -> 125f to (-50f + wave)
            Mood.POINT_LEFT -> (180f + sin(time * 4f) * 4f) to 70f
            Mood.POINT_RIGHT -> 110f to (sin(time * 4f) * 4f)
            Mood.POINT_UP -> 115f to (-80f + sin(time * 4f) * 4f)
            Mood.POINT_DOWN -> 110f to (85f + sin(time * 4f) * 4f)
            Mood.WORRY -> (-140f + sin(time * 9f) * 6f) to (-40f - sin(time * 9f) * 6f)
            Mood.CHEER -> (-125f + wave * .5f) to (-55f - wave * .5f)
            Mood.SLEEP -> 105f to 75f
            Mood.IDLE -> (118f + sin(time * 2f) * 4f) to (62f - sin(time * 2f) * 4f)
            Mood.LICK -> (172f + sin(time * 6f) * 5f) to (158f - sin(time * 6f) * 5f)
        }
    }

    /** Arms are drawn last, in front of the face, so a wave or a point is never hidden by the head. */
    private fun drawArms(canvas: Canvas) {
        val (left, right) = armAngles()
        fun arm(x: Float, y: Float, degrees: Float, pointing: Boolean = false) {
            val a = degrees * PI.toFloat() / 180f
            val ex = x + cos(a) * 17f; val ey = y + sin(a) * 17f
            paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND
            paint.strokeWidth = 4.6f; paint.color = 0xFF34404F.toInt()
            canvas.drawLine(x, y, ex, ey, paint)
            if (pointing) {
                // Index finger along the upper edge of the hand, pointing the same way as the arm.
                val dx = cos(a); val dy = sin(a)
                var px = dy; var py = -dx
                if (py > 0f) { px = -px; py = -py }
                val bx = ex + px * 2.3f + dx * 1.5f; val by = ey + py * 2.3f + dy * 1.5f
                paint.strokeWidth = 2.6f; paint.color = 0xFF9AA6B6.toInt()
                canvas.drawLine(bx, by, bx + dx * 6.5f, by + dy * 6.5f, paint)
                paint.strokeWidth = 1.3f; paint.color = 0xFFE6ECF3.toInt()
                canvas.drawLine(bx + px * .4f, by + py * .4f, bx + dx * 6f + px * .4f, by + dy * 6f + py * .4f, paint)
            }
            paint.style = Paint.Style.FILL
            paint.color = OPAQUE; paint.shader = LinearGradient(ex - 4f, ey - 4f, ex + 4f, ey + 4f, 0xFFE6ECF3.toInt(), 0xFF9AA6B6.toInt(), Shader.TileMode.CLAMP)
            canvas.drawCircle(ex, ey, 4f, paint)
            paint.shader = null
        }
        arm(45f, 66f, left, pointing = mood == Mood.POINT_LEFT)
        arm(55f, 66f, right, pointing = mood == Mood.POINT_RIGHT || mood == Mood.POINT_UP || mood == Mood.POINT_DOWN)
    }

    private fun drawFace(canvas: Canvas, sleeping: Boolean) {
        // Blink: a quick close every few seconds.
        if (time > blinkAt + .16f) blinkAt = time + 2.4f + (time * 37f % 2.2f)
        val blink = if (time in blinkAt..(blinkAt + .16f)) 1f - abs((time - blinkAt) / .08f - 1f) else 0f
        val open = if (sleeping) 0f else 1f - blink
        val (gx, gy) = when (mood) {
            Mood.POINT_LEFT, Mood.LICK -> -2.4f to 0f
            Mood.POINT_RIGHT -> 2.4f to 0f
            Mood.POINT_UP -> 0f to -2.2f
            Mood.POINT_DOWN -> 0f to 2.2f
            else -> sin(time * .7f) * 1.2f to 0f
        }
        for (x in listOf(37f, 63f)) {
            paint.shader = null; paint.style = Paint.Style.FILL
            if (mood == Mood.LICK) {
                // Happily squeezed eyes: ^ ^
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.2f; paint.strokeCap = Paint.Cap.ROUND; paint.color = S.BACKGROUND
                path.reset(); path.moveTo(x - 6f, 33f); path.quadTo(x, 24f, x + 6f, 33f); canvas.drawPath(path, paint)
            } else if (open > .15f) {
                paint.color = 0xFFFFFFFF.toInt(); rect.set(x - 7.5f, 31f - 9f * open, x + 7.5f, 31f + 9f * open); canvas.drawOval(rect, paint)
                paint.color = S.BACKGROUND; canvas.drawCircle(x + gx, 31f + gy * open, 4.3f * minOf(1f, open + .2f), paint)
                paint.color = 0xFFFFFFFF.toInt(); canvas.drawCircle(x + gx + 1.6f, 29.4f + gy * open, 1.4f, paint)
            } else {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.8f; paint.color = S.BACKGROUND
                rect.set(x - 6f, 27f, x + 6f, 35f); canvas.drawArc(rect, 20f, 140f, false, paint)
            }
            // Eyebrows: raised and tilted when worried, low and calm when asleep.
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.2f; paint.color = 0xFF2A3342.toInt()
            val inner = if (x < 50f) 1f else -1f
            val tilt = when (mood) { Mood.WORRY -> -3f; Mood.CHEER, Mood.HELLO, Mood.LICK -> 1.2f; else -> 0f }
            canvas.drawLine(x - 6f, 19.5f - tilt * inner * -1f, x + 6f, 19.5f + tilt * inner * -1f, paint)
        }
        // Mouth.
        paint.style = Paint.Style.FILL; paint.color = 0xFF2A1A22.toInt()
        val talk = if (talking && !sleeping) (abs(sin(time * 14f)) * .8f + .2f) else 0f
        when {
            mood == Mood.LICK -> {
                // Open mouth and a tongue reaching out to the left in little licks.
                val lick = abs(sin(time * 6f))
                rect.set(43f, 41f, 53f, 49f); canvas.drawOval(rect, paint)
                paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = 5f; paint.color = 0xFFFF7E95.toInt()
                // Sideways at a button on the left, or straight down over the edge when peeking from behind it.
                val tipX = if (peek) 48f + sin(time * 12f) * 1.5f else 38f - 6f * lick
                val tipY = if (peek) 51f + 10f * lick else 47f + 2.5f * sin(time * 12f)
                val ctrlX = if (peek) 45f else 42f; val ctrlY = if (peek) 50f else 50f
                path.reset(); path.moveTo(46f, 46f); path.quadTo(ctrlX, ctrlY, tipX, tipY); canvas.drawPath(path, paint)
                paint.strokeWidth = 1.2f; paint.color = 0xFFFFB3C0.toInt()
                path.reset(); path.moveTo(45f, 45.2f); path.quadTo(ctrlX, ctrlY - 1.4f, tipX + 1.5f, tipY - .8f); canvas.drawPath(path, paint)
                paint.style = Paint.Style.FILL
            }
            mood == Mood.CHEER || mood == Mood.HELLO && !talking -> {
                path.reset(); path.moveTo(43f, 43f); path.quadTo(50f, 52f, 57f, 43f); path.close(); canvas.drawPath(path, paint)
                paint.color = 0xFFFF8A8A.toInt(); canvas.drawCircle(50f, 47.6f, 2f, paint)
            }
            talk > 0f -> { rect.set(45.5f, 43f - talk, 54.5f, 45f + 4f * talk); canvas.drawOval(rect, paint) }
            mood == Mood.WORRY -> {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.8f
                path.reset(); path.moveTo(44f, 47f); path.quadTo(47f, 44f, 50f, 47f); path.quadTo(53f, 50f, 56f, 46f); canvas.drawPath(path, paint)
            }
            else -> {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.9f; paint.strokeCap = Paint.Cap.ROUND
                rect.set(44f, 39f, 56f, 47f); canvas.drawArc(rect, 25f, 130f, false, paint)
            }
        }
        // Cheeks.
        paint.style = Paint.Style.FILL; paint.color = 0x40FF7A7A
        canvas.drawCircle(27f, 41f, 3.4f, paint); canvas.drawCircle(73f, 41f, 3.4f, paint)
    }

    private fun drawExtras(canvas: Canvas) {
        paint.shader = null; paint.style = Paint.Style.FILL
        when (mood) {
            Mood.WORRY -> {
                val drip = (time * .9f) % 1f
                paint.color = 0xFF8FD3FF.toInt()
                path.reset(); path.moveTo(88f, 10f + drip * 8f); path.quadTo(93f, 18f + drip * 8f, 88f, 21f + drip * 8f)
                path.quadTo(83f, 18f + drip * 8f, 88f, 10f + drip * 8f); canvas.drawPath(path, paint)
            }
            Mood.CHEER, Mood.HELLO -> {
                val stars = if (mood == Mood.CHEER) listOf(8f to 6f, 92f to 4f, 98f to 40f, 2f to 44f) else listOf(96f to 6f)
                stars.forEachIndexed { i, (x, y) ->
                    val s = 2.5f + abs(sin(time * 4f + i)) * 3f
                    paint.color = 0xFFFFD36A.toInt()
                    path.reset(); path.moveTo(x, y - s); path.quadTo(x, y, x + s, y); path.quadTo(x, y, x, y + s)
                    path.quadTo(x, y, x - s, y); path.quadTo(x, y, x, y - s); canvas.drawPath(path, paint)
                }
            }
            Mood.LICK -> {
                // Hearts drifting up from the sweet button.
                for (i in 0 until 3) {
                    val rise = (time * .7f + i / 3f) % 1f
                    val x = 14f + i * 9f + sin(time * 3f + i) * 2f; val y = 40f - rise * 34f; val r = 2.6f + i * .5f
                    paint.color = 0xFFFF7E95.toInt(); paint.alpha = (255 * (1f - rise)).toInt()
                    path.reset(); path.moveTo(x, y + r * 1.4f)
                    path.cubicTo(x - r * 2.2f, y, x - r, y - r * 1.4f, x, y - r * .4f)
                    path.cubicTo(x + r, y - r * 1.4f, x + r * 2.2f, y, x, y + r * 1.4f)
                    canvas.drawPath(path, paint)
                }
                paint.alpha = 255
            }
            Mood.SLEEP -> {
                paint.color = S.MUTED; paint.textSize = 9f; paint.isFakeBoldText = true
                val rise = (time * .6f) % 1f
                paint.alpha = (255 * (1f - rise)).toInt(); canvas.drawText("z", 84f, 10f - rise * 8f, paint)
                paint.alpha = (255 * (1f - (rise + .5f) % 1f)).toInt(); paint.textSize = 12f
                canvas.drawText("Z", 90f, 2f - ((rise + .5f) % 1f) * 8f, paint)
                paint.alpha = 255; paint.isFakeBoldText = false
            }
            else -> Unit
        }
    }
}
