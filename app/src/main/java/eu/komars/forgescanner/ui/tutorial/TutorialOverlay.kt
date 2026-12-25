package eu.komars.forgescanner.ui.tutorial

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import eu.komars.forgescanner.ui.ScannerAppearance as S
import kotlin.math.sin

/**
 * Interactive in-app tutorial layer: dims the screen, cuts a hole around the control a step talks about, and shows
 * Botysław with a speech bubble. Action steps pass the player's tap through the hole to the real control, so the action
 * runs (a dialog, a settings screen, a scanner); the card hides meanwhile and the tour moves on when the window has
 * focus again. Other target steps only show the area they talk about. Added to the activity's window decor,
 * so the screen may rebuild its content underneath; targets are looked up by view tag on every frame.
 * Text between backticks in a step (`/mobile pair`) is shown as an unbreakable code chip.
 */
@SuppressLint("ViewConstructor")
class TutorialOverlay private constructor(
    private val activity: Activity,
    private val tutorialId: String,
    private val allSteps: List<Step>,
    /** Called when the overlay is gone: true when the player went through or skipped it, false when it was closed with Back. */
    private val onFinished: (Boolean) -> Unit,
    /** Rebuilds the screen underneath, so a setting that was just turned on drops its control. */
    private val refresh: () -> Unit,
) : FrameLayout(activity) {

    data class Step(
        val title: String,
        val text: String,
        val mood: MascotView.Mood = MascotView.Mood.IDLE,
        /** View tag(s) of the highlighted area, `|`-separated; null for a centred card. Steps whose target is missing are skipped. */
        val target: String? = null,
        val problem: Boolean = false,
        /** Centred cards: shown only while a view with this tag is on screen. */
        val requires: String? = null,
        /** Picture under the text, e.g. what the player will see in Discord. */
        val image: Int? = null,
        /** Short looping clip under the text (res/raw), e.g. how the overlay looks in the game. */
        val video: Int? = null,
        /** The tap on the target really runs it; the tour continues once the player is back. */
        val action: Boolean = false,
        /** Cannot be skipped (Discord pairing): no skip buttons, and the step repeats until its control is gone. */
        val required: Boolean = false,
        /**
         * A setup step: its control disappears from the screen once the setting is on. If it is still there when the
         * player comes back, the tour says so and explains again ([missed] names the setting).
         */
        val missed: String? = null,
    )

    companion object {
        private const val TAG = "tutorial-overlay"
        /** How many times (once a second) a setup step is checked again before "Nie wykryłem" is shown. */
        private const val MAX_CHECKS = 12

        fun show(activity: Activity, tutorialId: String, steps: List<Step>, onFinished: (Boolean) -> Unit = {}, refresh: () -> Unit = {}): Boolean {
            val decor = activity.window.decorView as ViewGroup
            if (activity.isFinishing) return false
            // A tour that is fading out makes room at once (its last tap opened the next guide).
            decor.findViewWithTag<TutorialOverlay>(TAG)?.let { if (it.closing) it.removeNow() else return false }
            MascotWanderer.leave()
            val overlay = TutorialOverlay(activity, tutorialId, steps, onFinished, refresh)
            decor.addView(overlay, LayoutParams(-1, -1))
            overlay.start()
            return true
        }

        fun isShowing(activity: Activity) = (activity.window.decorView as ViewGroup).findViewWithTag<View>(TAG) != null

        /**
         * The screen knows how a setup action ended (e.g. the pairing dialog): continue at once instead of polling.
         * [ok] false shows the step's "Nie wykryłem" message right away, with [reason] when given (user report
         * 2026-12-05: after closing the pairing dialog without a code the tour stayed silent for about 10 s).
         */
        fun actionResult(activity: Activity, ok: Boolean, reason: String? = null) {
            val overlay = (activity.window.decorView as ViewGroup).findViewWithTag<TutorialOverlay>(TAG) ?: return
            overlay.actionResult(ok, reason)
        }

        /** Back while the tutorial shows: one step back, or close it on the first step. */
        fun handleBack(activity: Activity): Boolean {
            val overlay = (activity.window.decorView as ViewGroup).findViewWithTag<TutorialOverlay>(TAG) ?: return false
            overlay.back(); return true
        }

        /** Views carrying any of the `|`-separated [tags] anywhere under [root]. */
        fun findAll(root: View, tags: String) = tags.split('|').flatMap { findTagged(root, it) }

        /** Views carrying [tag] anywhere under [root]. */
        fun findTagged(root: View, tag: String, into: MutableList<View> = mutableListOf()): List<View> {
            if (root.tag == tag && root.isShown) into += root
            if (root is ViewGroup) for (i in 0 until root.childCount) findTagged(root.getChildAt(i), tag, into)
            return into
        }
    }

    private fun dp(value: Int) = S.dp(activity, value)
    private val content: View get() = activity.findViewById(android.R.id.content)
    private val handler = Handler(Looper.getMainLooper())
    private val dim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = S.TUTORIAL_DIM }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = S.ACCENT }
    private val hole = RectF()
    private var hasHole = false
    private val path = Path()
    private var steps = allSteps
    private var index = 0
    private var touched = false
    private var typing: Runnable? = null
    var closing = false; private set
    private var insetTop = 0; private var insetBottom = 0
    private val frame = object : Runnable { override fun run() { if (!closing) { updateHole(); place(); placeHelper(); invalidate(); postOnAnimation(this) } } }

    private val mascot = MascotView(activity)
    /** On action steps Botysław leaves the card and sits on the highlighted button, hugging and licking it. */
    private val helper = MascotView(activity).apply { mood = MascotView.Mood.LICK; peek = true; visibility = View.INVISIBLE }
    private val title = TextView(activity).apply { textSize = 16f; setTextColor(S.ON_BUBBLE); setTypeface(typeface, android.graphics.Typeface.BOLD) }
    private val body = TextView(activity).apply { textSize = 14f; setTextColor(S.ON_BUBBLE); setLineSpacing(dp(2).toFloat(), 1f) }
    private val picture = android.widget.ImageView(activity).apply {
        adjustViewBounds = true; scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        clipToOutline = true; background = S.rounded(activity, S.BACKGROUND, 10, S.BACKGROUND)
        visibility = View.GONE
    }
    private val video = GuideVideo(activity).apply { visibility = View.GONE }
    private val hint = TextView(activity).apply { textSize = 13f; setTextColor(S.ON_BUBBLE_MUTED); setPadding(0, dp(6), 0, 0) }
    private val bubble = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL; background = S.speechBubble(activity); setPadding(dp(14), dp(11), dp(14), dp(12))
        addView(title); addView(body)
        addView(picture, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        // Clip height: a share of the screen, so the card with the clip still fits on small phones.
        addView(video, LinearLayout.LayoutParams(-2, minOf(dp(300), (activity.resources.displayMetrics.heightPixels * .36f).toInt()))
            .apply { topMargin = dp(8); gravity = Gravity.CENTER_HORIZONTAL })
        addView(hint)
        setOnClickListener { finishTyping() }
    }
    // Secondary (bordered) buttons, not quiet ones: quiet buttons vanish on the dimmed background.
    private val backButton = S.button(activity, "Wstecz") { back() }
    private val nextButton = S.button(activity, "Dalej", primary = true) { next() }
    private val progress = TextView(activity).apply { textSize = 13f; setTextColor(S.FOREGROUND); gravity = Gravity.CENTER }
    // "Pomiń ten etap samouczka" skips the current tour; with "Wiem już wszystko" ticked it skips every tour
    // (user decision 2026-12-05).
    private val knowAll = S.checkBox(activity, "Wiem już wszystko")
    private val skipButton = S.button(activity, "Pomiń ten etap samouczka") { if (knowAll.isChecked) skipAll() else skipStage() }
    private val skip = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; isClickable = true
        addView(knowAll, LinearLayout.LayoutParams(-2, -2))
        addView(skipButton, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        knowAll.setOnCheckedChangeListener { _, checked -> skipButton.text = if (checked) "Pomiń cały samouczek" else "Pomiń ten etap samouczka" }
    }
    private val card = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL; isClickable = true
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        row.addView(mascot, LinearLayout.LayoutParams(dp(100), dp(128)))
        row.addView(bubble, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6); bottomMargin = dp(20) })
        addView(row)
        val controls = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        controls.addView(backButton, LinearLayout.LayoutParams(-2, -2))
        controls.addView(progress, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12); marginEnd = dp(12) })
        controls.addView(nextButton, LinearLayout.LayoutParams(-2, -2))
        addView(controls, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
    }

    init {
        tag = TAG; isClickable = true; setWillNotDraw(false); alpha = 0f
        addView(card, LayoutParams(-1, -2, Gravity.BOTTOM).apply { leftMargin = dp(16); rightMargin = dp(16) })
        // "Pomiń cały samouczek" sits alone at the bottom centre of the screen, apart from the card.
        addView(skip, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        addView(helper, LayoutParams(dp(78), dp(100)))
        // The tutorial may open when the window is already laid out: take the current insets, then follow changes.
        fun pad(insets: WindowInsets?) {
            if (Build.VERSION.SDK_INT >= 30 && insets != null) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                insetTop = bars.top; insetBottom = bars.bottom
            } else { insetTop = dp(24); insetBottom = dp(16) }
            place()
        }
        pad(activity.window.decorView.rootWindowInsets)
        setOnApplyWindowInsetsListener { _, insets -> pad(insets); insets }
    }

    /** The step whose control the player tapped; the tour waits until the window has focus again. */
    private var waiting: Step? = null
    private var leftWindow = false
    /** Checks already made after a setup action; while above zero the tour polls instead of waiting for focus. */
    private var checks = 0
    private val focusListener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
        if (waiting == null || checks > 0) return@OnWindowFocusChangeListener
        if (!focused) leftWindow = true else if (leftWindow) handler.postDelayed({ continueAfterAction() }, 350)
    }

    private fun start() {
        viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        animate().alpha(1f).setDuration(260).start()
        requestApplyInsets()
        postOnAnimation(frame)
        // Resume where the player left the tour last time.
        val saved = TutorialStore.progress(activity, tutorialId)
        if (saved > 0) { steps = available(); index = steps.indexOfFirst { allSteps.indexOf(it) >= saved }.coerceAtLeast(0) }
        render(enter = true)
    }

    /** Steps whose target is on screen right now (centred cards always). */
    private fun available() = allSteps.filter { step ->
        val tag = step.target ?: step.requires
        tag == null || findAll(content, tag).isNotEmpty()
    }

    private fun render(enter: Boolean = false) {
        if (sleeping) return // after "Pomiń cały samouczek" only the goodbye is shown
        steps = available()
        if (index >= steps.size) { TutorialStore.markSeen(activity, tutorialId); finish(true); return }
        val step = steps[index]
        TutorialStore.saveProgress(activity, tutorialId, allSteps.indexOf(step))
        touched = false; waiting = null
        card.animate().cancel(); card.alpha = 1f
        // Setup cannot be skipped (user decision 2026-12-05): "Pomiń cały samouczek" appears once setup is done.
        skip.visibility = if (steps.any { it.required }) View.GONE else View.VISIBLE
        step.target?.let { findAll(content, it) }?.firstOrNull()?.let { scrollIntoView(it) }
        updateHole()
        mascot.mood = when {
            step.target == null -> step.mood
            step.problem -> MascotView.Mood.WORRY
            else -> pointMood()
        }
        title.text = (if (step.problem) "⚠ " else "") + step.title
        hint.setTextColor(S.ON_BUBBLE_MUTED)
        hint.text = when {
            step.action -> "Dotknij podświetlonego przycisku."
            step.target != null -> "Spójrz na podświetlone miejsce."
            else -> ""
        }
        picture.visibility = if (step.image != null) View.VISIBLE else View.GONE
        step.image?.let { picture.setImageResource(it) }
        video.visibility = if (step.video != null) View.VISIBLE else View.GONE
        video.play(step.video ?: 0)
        hint.visibility = if (step.target != null) View.VISIBLE else View.GONE
        backButton.isEnabled = index > 0; backButton.alpha = if (index > 0) 1f else .4f
        val last = index == steps.lastIndex
        nextButton.text = if (last) "Gotowe" else "Dalej"
        // Explanation steps only show the area they talk about (user feedback 2026-12-05); "Dalej" is always active.
        setNextEnabled(true)
        // A step that asks for a tap has no "Dalej"/"Gotowe": the tap on the highlighted control moves on
        // (user feedback 2026-12-05); "Pomiń ten etap samouczka" stays for players who do not want to.
        nextButton.visibility = if (step.action || step.required) View.INVISIBLE else View.VISIBLE
        progress.text = "${index + 1}/${steps.size}"
        type(step.text)
        place()
        if (enter) {
            mascot.scaleX = 0f; mascot.scaleY = 0f
            mascot.animate().scaleX(1f).scaleY(1f).setDuration(480).setInterpolator(OvershootInterpolator(2.2f)).start()
        }
        bubble.translationY = dp(8).toFloat(); bubble.alpha = 0f
        bubble.animate().translationY(0f).alpha(1f).setDuration(240).start()
    }

    private fun setNextEnabled(enabled: Boolean) { nextButton.isEnabled = enabled; nextButton.alpha = if (enabled) 1f else .45f }

    private fun pointMood(): MascotView.Mood {
        if (!hasHole) return MascotView.Mood.IDLE
        val cardTop = card.top.toFloat(); val cardBottom = card.bottom.toFloat()
        return when {
            hole.bottom <= cardTop + dp(8) -> MascotView.Mood.POINT_UP
            hole.top >= cardBottom - dp(8) -> MascotView.Mood.POINT_DOWN
            hole.centerX() < width / 2f -> MascotView.Mood.POINT_LEFT
            else -> MascotView.Mood.POINT_RIGHT
        }
    }

    /** Typed text while the mascot talks; touching the bubble shows it at once. */
    private fun type(text: String) {
        typing?.let { handler.removeCallbacks(it) }
        val (plain, codes) = parseCode(text)
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) { body.text = styled(plain, codes, plain.length); mascot.talking = false; return }
        var shown = 0
        mascot.talking = true
        val tick = object : Runnable {
            override fun run() {
                shown = minOf(plain.length, shown + 2)
                // A code chip appears whole, never half typed.
                codes.firstOrNull { shown > it.first && shown < it.last + 1 }?.let { shown = it.last + 1 }
                body.text = styled(plain, codes, shown)
                if (shown < plain.length) handler.postDelayed(this, 24) else { mascot.talking = false; typing = null }
            }
        }
        typing = tick; handler.post(tick)
    }

    private fun finishTyping() {
        if (sleeping) return // the goodbye text stays; the step's text must not come back
        val step = steps.getOrNull(index) ?: return
        typing?.let { handler.removeCallbacks(it) }; typing = null
        val (plain, codes) = parseCode(step.text)
        body.text = styled(plain, codes, plain.length); mascot.talking = false
    }

    /** Text without backticks and the ranges that were between them. */
    private fun parseCode(text: String): Pair<String, List<IntRange>> {
        val out = StringBuilder(); val ranges = mutableListOf<IntRange>()
        var open = -1
        for (c in text) {
            if (c == '`') { if (open < 0) open = out.length else { if (out.length > open) ranges += open until out.length; open = -1 } }
            else out.append(c)
        }
        return out.toString() to ranges
    }

    private fun styled(plain: String, codes: List<IntRange>, shown: Int): CharSequence {
        val text = android.text.SpannableString(plain.substring(0, shown))
        for (r in codes) if (r.last < shown) text.setSpan(CodeChip(activity), r.first, r.last + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return text
    }

    /**
     * Scrolls the screen so the discussed area sits near the top and the card fits under it (user decision
     * 2026-12-05). Where the page cannot scroll that far, [place] puts the card above the area instead.
     */
    /** Scroll view holding the current target, and when it was last scrolled there (the animation needs a moment). */
    private var targetScroll: android.widget.ScrollView? = null
    private var scrolledAt = 0L

    private fun scrollIntoView(view: View) {
        scrolledAt = android.os.SystemClock.uptimeMillis(); targetScroll = null
        var offset = 0; var child: View = view; var parent = view.parent
        while (parent is View && parent !is android.widget.ScrollView) { offset += child.top; child = parent; parent = parent.parent }
        if (parent is android.widget.ScrollView) { offset += child.top; targetScroll = parent; parent.smoothScrollTo(0, (offset - dp(56)).coerceAtLeast(0)) }
        else view.requestRectangleOnScreen(Rect(0, -dp(24), view.width, view.height + dp(220)), false)
    }

    /** After "Pomiń cały samouczek" only the goodbye card is left: no cut-out. */
    private var sleeping = false

    private fun updateHole() {
        val step = if (sleeping) null else steps.getOrNull(index)
        val views = step?.target?.let { findAll(content, it) }.orEmpty()
        if (views.isEmpty()) { hasHole = false; return }
        val mine = IntArray(2).also { getLocationInWindow(it) }
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        val at = IntArray(2)
        for (v in views) {
            v.getLocationInWindow(at)
            l = minOf(l, (at[0] - mine[0]).toFloat()); t = minOf(t, (at[1] - mine[1]).toFloat())
            r = maxOf(r, (at[0] - mine[0] + v.width).toFloat()); b = maxOf(b, (at[1] - mine[1] + v.height).toFloat())
        }
        val pad = dp(8).toFloat()
        hole.set(l - pad, t - pad, r + pad, b + pad); hasHole = true
    }

    /** Helper mascot peeking over the highlighted button's top edge near its right end, licking the edge. */
    private fun placeHelper() {
        val step = steps.getOrNull(index)
        // After the tap he stays on the button (user report 2026-12-05: he jumped aside to the fading card);
        // the card's Botysław comes back only with the "Sprawdzam…" card or the next step.
        val tapped = waiting != null && waiting === step && checks == 0
        val show = step?.action == true && hasHole && (waiting == null || tapped)
        if (!show) {
            if (helper.visibility == View.VISIBLE) helper.visibility = View.INVISIBLE
            mascot.visibility = View.VISIBLE
            return
        }
        mascot.visibility = View.INVISIBLE
        val w = dp(78)
        // Laid out while invisible, so its size is known before the first appearance.
        if (helper.width == 0) return
        val buttonTop = hole.top + dp(8)
        helper.translationX = (hole.right - dp(8) - w - dp(12)).coerceIn(0f, (width - w).toFloat())
        helper.translationY = buttonTop - helper.edgePx()
        if (helper.visibility != View.VISIBLE) {
            helper.visibility = View.VISIBLE
            // Pops up from behind the button edge.
            helper.pivotX = w / 2f; helper.pivotY = helper.edgePx()
            helper.scaleX = .6f; helper.scaleY = 0f
            helper.animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(OvershootInterpolator(2f)).start()
        }
    }

    /**
     * The card goes under the highlighted area when it fits there, otherwise above it; centred cards stay in the middle.
     * The skip controls ("Wiem już wszystko" + "Pomiń…") sit on the same side as the card (user decision 2026-12-05).
     */
    private fun place() {
        val step = if (sleeping) null else steps.getOrNull(index)
        val skipHeight = if (skip.visibility == View.VISIBLE) (skip.height.takeIf { it > 0 } ?: dp(120)) + dp(8) else 0
        val cardHeight = card.height.takeIf { it > 0 } ?: dp(260)
        val onTop = step?.target != null && hasHole && run {
            val below = height - insetBottom - hole.bottom
            val above = hole.top - insetTop
            below < cardHeight + skipHeight + dp(20) && above > below
        }
        val gravity = when { step?.target == null -> Gravity.CENTER_VERTICAL; onTop -> Gravity.TOP; else -> Gravity.BOTTOM }
        val lp = card.layoutParams as LayoutParams
        val top = insetTop + dp(12) + if (onTop) skipHeight else 0
        val bottom = insetBottom + dp(8) + if (onTop) 0 else skipHeight
        if (lp.gravity != gravity || lp.topMargin != top || lp.bottomMargin != bottom) {
            lp.gravity = gravity; lp.topMargin = top; lp.bottomMargin = bottom; card.layoutParams = lp
        }
        keepHoleClear(onTop, top, bottom, cardHeight)
        val sp = skip.layoutParams as? LayoutParams ?: return
        val skipGravity = (if (onTop) Gravity.TOP else Gravity.BOTTOM) or Gravity.CENTER_HORIZONTAL
        if (sp.gravity != skipGravity || sp.topMargin != insetTop + dp(8) || sp.bottomMargin != insetBottom + dp(12)) {
            sp.gravity = skipGravity; sp.topMargin = insetTop + dp(8); sp.bottomMargin = insetBottom + dp(12); skip.layoutParams = sp
        }
    }

    /** If the card still covers the highlighted area, scroll the screen by the missing distance (never off screen). */
    private fun keepHoleClear(onTop: Boolean, topMargin: Int, bottomMargin: Int, cardHeight: Int) {
        val scroll = targetScroll ?: return
        if (!hasHole || waiting != null || android.os.SystemClock.uptimeMillis() - scrolledAt < 450) return
        val gap = dp(8)
        // Overlap of card and area, and how far the area may move before it leaves the screen.
        val overlap = if (onTop) topMargin + cardHeight + gap - hole.top else hole.bottom + gap - (height - bottomMargin - cardHeight)
        val room = if (onTop) height - insetBottom - gap - hole.bottom else hole.top - insetTop - gap
        val amount = minOf(overlap, room)
        if (overlap > dp(4) && amount > dp(4)) scroll.scrollBy(0, (if (onTop) -amount else amount).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        path.reset()
        path.fillType = Path.FillType.EVEN_ODD
        path.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        val radius = dp(14).toFloat()
        if (hasHole) path.addRoundRect(hole, radius, radius, Path.Direction.CW)
        canvas.drawPath(path, dim)
        if (hasHole) {
            val pulse = if (touched) 0f else (sin(System.currentTimeMillis() / 260.0).toFloat() + 1f) / 2f
            ring.strokeWidth = dp(2).toFloat() + pulse * dp(2)
            ring.alpha = if (touched) 140 else (255 - pulse * 110).toInt()
            val grow = pulse * dp(3)
            canvas.drawRoundRect(hole.left - grow, hole.top - grow, hole.right + grow, hole.bottom + grow, radius + grow, radius + grow, ring)
        }
    }

    private fun inside(view: View, x: Float, y: Float) =
        view.isShown && x >= view.left && x < view.right && y >= view.top && y < view.bottom

    /** On an action step a tap in the hole goes through to the real control below, so its action runs. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val step = steps.getOrNull(index)
        if (event.actionMasked == MotionEvent.ACTION_DOWN && step?.action == true && waiting == null && hasHole &&
            hole.contains(event.x, event.y) && !inside(card, event.x, event.y) && !inside(skip, event.x, event.y)) {
            waiting = step; leftWindow = false
            if (available().none { allSteps.indexOf(it) > allSteps.indexOf(step) }) {
                // The last step's tap opens the next screen or guide: the tour is done and makes room for it.
                TutorialStore.markSeen(activity, tutorialId); finish(true)
                return false
            }
            typing?.let { handler.removeCallbacks(it) }; typing = null; mascot.talking = false
            card.animate().alpha(0f).setDuration(160).start(); skip.visibility = View.INVISIBLE
            // Some actions run in place without leaving the window: continue anyway after a moment.
            handler.postDelayed({ if (waiting === step && !leftWindow) continueAfterAction() }, 1600)
            return false
        }
        if (waiting != null) return true
        return super.dispatchTouchEvent(event)
    }

    private var failReason: String? = null

    private fun actionResult(ok: Boolean, reason: String?) {
        if (waiting == null || closing) return
        handler.removeCallbacksAndMessages(null)
        typing = null
        if (ok) { checks = 0; refresh() } else { checks = MAX_CHECKS; failReason = reason }
        continueAfterAction()
    }

    /** Next step after the one whose action ran; the screen may have changed, so look it up again by position. */
    private fun continueAfterAction() {
        val done = waiting ?: return
        if (closing) return
        waiting = null
        val position = allSteps.indexOf(done)
        val now = available()
        if (done.missed != null && done in now && checks < MAX_CHECKS) {
            // Pairing and some settings finish asynchronously: refresh the screen and look again for a while before
            // telling the player something is missing (user feedback 2026-12-05: the error came too early).
            if (checks == 0) showChecking()
            checks++
            waiting = done
            refresh()
            handler.postDelayed({ continueAfterAction() }, 1000)
            return
        }
        checks = 0
        if (done.missed != null && done in now) {
            // The setting is still off: go back to its explanation (with the picture) and say what was not detected.
            val explanation = allSteps.getOrNull(position - 1)?.takeIf { !it.action && (it.target ?: it.requires) != null && it in now }
            index = now.indexOf(explanation ?: done); render()
            hint.visibility = View.VISIBLE
            hint.text = (failReason?.let { "⚠ $it Spróbujmy jeszcze raz." } ?: "⚠ Nie wykryłem: ${done.missed}. Spróbujmy jeszcze raz.") +
                if (done.required) " Bez tego aplikacja nie działa." else ""
            failReason = null
            hint.setTextColor(S.ON_BUBBLE_WARNING)
            mascot.mood = MascotView.Mood.WORRY
            return
        }
        val next = now.indexOfFirst { allSteps.indexOf(it) > position }
        if (next < 0) { TutorialStore.markSeen(activity, tutorialId); finish(true); return }
        index = next; render()
    }

    /** Card shown while a setup step is being checked again. */
    private fun showChecking() {
        val step = waiting ?: return
        typing?.let { handler.removeCallbacks(it) }; typing = null
        card.animate().cancel(); card.alpha = 1f
        mascot.visibility = View.VISIBLE; mascot.mood = MascotView.Mood.IDLE; mascot.talking = false
        title.text = "Sprawdzam…"
        body.text = "Chwilka, sprawdzam ${step.missed ?: "ustawienie"}."
        picture.visibility = View.GONE; video.visibility = View.GONE; video.play(0); hint.visibility = View.GONE
        setNextEnabled(false)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Touches outside the card never reach the screen below. A touch on the highlighted control unlocks "Dalej".
        // Touches outside the card never reach the screen below; a touch anywhere shows the whole text at once.
        if (event.actionMasked == MotionEvent.ACTION_UP) finishTyping()
        return true
    }

    private fun next() {
        if (index >= steps.lastIndex) { TutorialStore.markSeen(activity, tutorialId); finish(true); return }
        index++; render()
    }

    fun back() {
        if (waiting != null) return
        // The system Back key must not close the tour while setup is unfinished.
        if (index == 0 && steps.any { it.required }) return
        if (index == 0) { TutorialStore.markSeen(activity, tutorialId); finish(false); return }
        index--; render()
    }

    private fun skipStage() {
        TutorialStore.markSeen(activity, tutorialId); finish(true)
    }

    private fun skipAll() {
        TutorialStore.skipAll(activity)
        // Stop typing, checks and pending steps: nothing may bring the step back over the goodbye.
        handler.removeCallbacksAndMessages(null); typing = null
        picture.visibility = View.GONE; video.visibility = View.GONE; video.play(0)
        sleeping = true; hasHole = false; mascot.mood = MascotView.Mood.SLEEP; mascot.talking = false
        title.text = "Dobrze, nie przeszkadzam"
        body.text = "Pokażę tylko nowości po aktualizacji. Samouczek wrócisz w Opcjach → „Pokaż samouczek od nowa”."
        hint.visibility = View.GONE
        backButton.visibility = View.INVISIBLE; skip.visibility = View.GONE; progress.text = ""
        nextButton.text = "OK"; setNextEnabled(true)
        // Action steps hide this button; the goodbye always needs it.
        nextButton.visibility = View.VISIBLE
        nextButton.setOnClickListener { finish(true) }
        card.setOnClickListener { finish(true) }
        hint.visibility = View.GONE
        // Goes away by itself too, so the player is never stuck behind it.
        handler.postDelayed({ finish(true) }, 3_500)
    }

    private var completed = false

    private fun finish(completed: Boolean) {
        if (closing) return
        closing = true; this.completed = completed
        typing?.let { handler.removeCallbacks(it) }
        handler.removeCallbacksAndMessages(null)
        viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
        animate().alpha(0f).setDuration(240).withEndAction { removeNow() }.start()
    }

    /** Takes the overlay off the screen at once (also when the next guide needs its place while it fades out). */
    private fun removeNow() {
        val parent = parent as? ViewGroup ?: return
        animate().cancel(); parent.removeView(this)
        onFinished(completed)
    }
}

/** Inline code chip for commands like /mobile pair: monospace on a light rounded box, never split across lines. */
private class CodeChip(context: android.content.Context) : android.text.style.ReplacementSpan() {
    private val density = context.resources.displayMetrics.density
    private val padX = 5f * density
    private val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = S.CODE_BACKGROUND }
    private fun mono(paint: Paint) = android.text.TextPaint(paint).apply {
        typeface = android.graphics.Typeface.MONOSPACE; isFakeBoldText = true; color = S.ON_BUBBLE
    }

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        fm?.let { paint.getFontMetricsInt(it) }
        return (mono(paint).measureText(text, start, end) + padX * 2).toInt()
    }

    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val p = mono(paint)
        val width = p.measureText(text, start, end) + padX * 2
        val fm = paint.fontMetrics
        canvas.drawRoundRect(x, y + fm.ascent - density, x + width, y + fm.descent + density, 5f * density, 5f * density, box)
        canvas.drawText(text, start, end, x + padX, y.toFloat(), p)
    }
}
