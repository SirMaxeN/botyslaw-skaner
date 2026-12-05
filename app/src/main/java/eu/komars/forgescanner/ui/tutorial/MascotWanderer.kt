package eu.komars.forgescanner.ui.tutorial

import android.app.Activity
import android.app.Application
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import eu.komars.forgescanner.ScannerApplication
import eu.komars.forgescanner.ui.ScannerAppearance as S

/**
 * Botysław outside the tutorial (user requests 2026-12-05): every 10 s he walks in from a screen edge, says one short
 * line ([BotyslawLines]) and leaves; touching him or his bubble sends him away at once. Each time the app opens he greets
 * the player first and right after that gives the war-day reminders.
 *
 * One window for the whole app ("ponad ekranami"), so he is shared by every screen and keeps talking while the player
 * moves between them. He also appears over the game while the scanner overlay is open but idle (nothing read, proposed or
 * selected, see [ScannerApplication.overlayIdle]) and leaves the moment a scan starts, so he never gets into a reading.
 * Never while a tutorial is on screen. Needs the overlay permission, which setup requires anyway.
 */
object MascotWanderer {
    /** Time between appearances (user decision 2026-12-05: 10 s). */
    private const val GAP = 10_000L
    /** Just after the home screen decided on the welcome tutorial (posted 360 ms after the supporters' screen). */
    private const val FIRST_DELAY = 450L

    private lateinit var app: ScannerApplication
    private val handler = Handler(Looper.getMainLooper())
    private var resumed: Activity? = null
    private var started = 0
    private var nextAt = Long.MAX_VALUE
    private val queue = ArrayDeque<BotyslawLines.Line>()

    private var window: LinearLayout? = null
    private var mascot: MascotView? = null
    private var bubble: TextView? = null
    private var onLeft = false
    private var inGame = false
    /** Help lines already said over the game, so each stage's tips come one by one and then start over. */
    private val saidInGame = mutableSetOf<String>()
    /** Nothing before the greeting after the supporters' screen (user report 2026-12-05: he showed up before it). */
    private var greeted = false

    fun start(application: ScannerApplication) {
        app = application
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                // Back in the app (e.g. from the game): ordinary lines go on, no new greeting.
                if (started++ == 0 && nextAt == Long.MAX_VALUE) schedule()
            }
            override fun onActivityStopped(activity: Activity) { started = (started - 1).coerceAtLeast(0) }
            override fun onActivityResumed(activity: Activity) { resumed = activity }
            override fun onActivityPaused(activity: Activity) { if (resumed === activity) resumed = null }
            override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        handler.post(tick)
    }

    /**
     * App start, right after the supporters' thank-you screen (user decision 2026-12-05): the greeting, then the war-day
     * reminders. The only place greetings are said.
     */
    fun greet() {
        greeted = true
        queue.clear(); queue += BotyslawLines.pick(app, app.mobile.name, greeting = true); queue += BotyslawLines.reminders()
        nextAt = SystemClock.uptimeMillis() + FIRST_DELAY
        // At once after the supporters' screen (user decision 2026-12-05), unless a tutorial took the screen: then after it.
        handler.postDelayed({ if (window == null && allowed()) appear() }, FIRST_DELAY)
    }

    /** A tutorial is starting: Botysław walks away at once. */
    fun leave() = hide(animated = true)

    /** A scan is starting: gone this instant, so he never appears in a read frame. */
    fun vanish() = hide(animated = false)

    private val tick = object : Runnable {
        override fun run() {
            handler.postDelayed(this, 500)
            val allowed = allowed()
            if (window != null) { if (!allowed) hide(animated = resumed != null); return }
            if (allowed && SystemClock.uptimeMillis() >= nextAt) appear()
        }
    }

    private fun allowed(): Boolean {
        if (!greeted || !Settings.canDrawOverlays(app) || eu.komars.forgescanner.ui.HelpVideo.fullscreen) return false
        val activity = resumed
        // Not on the update check, and not while a dialog covers the screen (it takes the window focus), e.g. the update
        // offer or "Aktualizacja danych" after sending (user report 2026-12-05).
        if (activity != null) return !activity.isFinishing && activity.hasWindowFocus() &&
            activity !is eu.komars.forgescanner.update.UpdateActivity && !TutorialOverlay.isShowing(activity) &&
            !eu.komars.forgescanner.ui.SupportersIntro.isShowing(activity)
        // Outside the app: only over the game while the scanner overlay is open and idle.
        return app.overlayIdle()
    }

    private fun dp(value: Int) = S.dp(app, value)
    private val manager get() = app.getSystemService(WindowManager::class.java)

    private fun appear() {
        inGame = resumed == null
        // Over the game: only help for the overlay's current stage, never trivia (user decision 2026-12-05).
        val line = if (inGame) gameLine() ?: run { schedule(); return }
            else queue.removeFirstOrNull() ?: BotyslawLines.pick(app, app.mobile.name, greeting = false)
        onLeft = Math.random() < .5
        val mascotView = MascotView(app).apply { mood = line.mood }
        val text = TextView(app).apply {
            textSize = 14f; setTextColor(S.ON_BUBBLE); setLineSpacing(dp(2).toFloat(), 1f)
            background = S.speechBubble(app); setPadding(dp(12), dp(9), dp(12), dp(10)); maxWidth = dp(230)
        }
        val group = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL; gravity = if (onLeft) Gravity.START else Gravity.END
            addView(text, LinearLayout.LayoutParams(-2, -2))
            addView(mascotView, LinearLayout.LayoutParams(dp(70), dp(90)).apply { topMargin = dp(2) })
            setOnClickListener { hide(animated = true) }
        }
        mascotView.setOnClickListener { hide(animated = true) }; text.setOnClickListener { hide(animated = true) }
        // Small window around Botysław only: touches elsewhere go to the app or the game below.
        val params = WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.BOTTOM or if (onLeft) Gravity.START else Gravity.END
            x = dp(10); y = dp(110)
        }
        // The window gets the first line's size and the bubble stays hidden, so no empty white bubble shows while he
        // walks in (user report 2026-12-05); it unfolds in [say] once he is on screen.
        fit(text, line.text); text.alpha = 0f
        if (runCatching { manager.addView(group, params) }.isFailure) { schedule(); return }
        window = group; mascot = mascotView; bubble = text
        if (inGame) {
            // Over the game no walking in: he pops up half see-through, so the game stays visible.
            group.pivotX = if (onLeft) 0f else dp(240).toFloat(); group.pivotY = dp(160).toFloat()
            group.alpha = 0f; group.scaleX = .6f; group.scaleY = .6f
            group.animate().alpha(.88f).scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(OvershootInterpolator(1.2f)).start()
        } else {
            group.translationX = (if (onLeft) -1 else 1) * dp(140).toFloat()
            group.animate().translationX(0f).setDuration(480).setInterpolator(OvershootInterpolator(1.4f)).start()
        }
        // First Botysław, then at once the bubble (user decision 2026-12-05): it starts while he settles in.
        handler.postDelayed({ if (bubble === text) say(line) }, if (inGame) 220L else 300L)
    }

    /**
     * The bubble takes the full line's size before typing starts, so the window does not resize with every letter
     * (user report 2026-12-05: on the right side he shook while talking, the window grew to the left).
     */
    private fun fit(text: TextView, line: String) {
        text.text = line
        text.layoutParams = text.layoutParams.apply { width = -2; height = -2 }
        text.measure(View.MeasureSpec.makeMeasureSpec(dp(230), View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        text.layoutParams = text.layoutParams.apply { width = text.measuredWidth; height = text.measuredHeight }
        text.text = ""
    }

    private fun say(line: BotyslawLines.Line) {
        val text = bubble ?: return
        val view = mascot ?: return
        view.mood = line.mood; view.talking = true
        fit(text, line.text)
        // The first line: the bubble fades in and unfolds from Botysław's side.
        val unfold = text.alpha < 1f
        if (unfold) {
            val width = text.layoutParams.width; val height = text.layoutParams.height
            text.pivotX = (if (onLeft) dp(24) else width - dp(24)).toFloat(); text.pivotY = height.toFloat()
            text.scaleX = .2f; text.scaleY = .2f
            text.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(OvershootInterpolator(1.1f)).start()
        }
        var count = 0
        val step = object : Runnable {
            override fun run() {
                if (bubble !== text) return
                count = minOf(line.text.length, count + 2); text.text = line.text.substring(0, count)
                if (count < line.text.length) { handler.postDelayed(this, 26); return }
                view.talking = false
                handler.postDelayed({
                    if (bubble !== text) return@postDelayed
                    // Reminders follow the greeting without leaving the screen.
                    val next = if (inGame) null else queue.removeFirstOrNull()
                    if (next != null) say(next) else hide(animated = true)
                }, 1_800L + line.text.length * 28L)
            }
        }
        handler.postDelayed(step, if (unfold) 160L else 0L)
    }

    private fun hide(animated: Boolean) {
        val group = window ?: return
        window = null; mascot = null; bubble = null
        fun remove() { runCatching { manager.removeView(group) } }
        if (animated && group.isAttachedToWindow && inGame) group.animate().alpha(0f).scaleX(.7f).scaleY(.7f)
            .setDuration(220).withEndAction { remove() }.start()
        else if (animated && group.isAttachedToWindow) group.animate().translationX((if (onLeft) -1 else 1) * dp(160).toFloat()).alpha(0f)
            .setDuration(300).withEndAction { remove() }.start()
        else remove()
        schedule()
    }

    /** The next unsaid help line for the overlay's current stage; when all were said, they start over. */
    private fun gameLine(): BotyslawLines.Line? {
        val help = app.gameHelp().filter { it.isNotBlank() }.ifEmpty { return null }
        val fresh = help.filter { it !in saidInGame }.ifEmpty { saidInGame.removeAll(help.toSet()); help }
        val text = fresh.first(); saidInGame += text
        val worried = text.startsWith("Nie ") || text.contains("Nie udało") || text.contains("nie skończył")
        return BotyslawLines.Line(text, if (worried) MascotView.Mood.WORRY else MascotView.Mood.IDLE)
    }

    /** Unsaid reminders come back soon; otherwise the next line in 10–15 s. */
    private fun schedule() {
        nextAt = SystemClock.uptimeMillis() + if (queue.isNotEmpty()) 1_500L else GAP
    }
}
