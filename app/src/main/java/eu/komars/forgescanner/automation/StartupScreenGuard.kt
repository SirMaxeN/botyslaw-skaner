package eu.komars.forgescanner.automation

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import eu.komars.forgescanner.model.StartupScreenDetector

/**
 * Before the first frame of any scan (resources, battle setup and simulator, war list, brawl, ranking, clan research):
 * after a long break Forge Master first shows "Łączenie…" and often a popup such as "Nagroda offline" (user report
 * 2026-12-05). Wait while the game connects and close popups with their red X, then go on. Only at the start of a run,
 * because research and war steps open red-X popups on purpose.
 */
class StartupScreenGuard(
    /** A fresh frame of the game; the callee owns and recycles nothing, the guard recycles it. */
    private val frame: ((Bitmap) -> Unit) -> Unit,
    /** Taps the popup's X at physical pixels, then calls back (the overlay handles failures itself). */
    private val tap: (Float, Float, () -> Unit) -> Unit,
    private val say: (String) -> Unit,
    /** False once the run was stopped or replaced; the guard then does nothing more. */
    private val alive: () -> Boolean,
    private val fail: (String) -> Unit,
    private val log: (String) -> Unit = {},
) {
    private val handler = Handler(Looper.getMainLooper())

    fun run(then: () -> Unit) = check(0, 0, then)

    private fun check(attempt: Int, closed: Int, then: () -> Unit) {
        if (!alive()) return
        frame { bitmap ->
            if (!alive()) { if (!bitmap.isRecycled) bitmap.recycle(); return@frame }
            val found = find(bitmap)
            if (!bitmap.isRecycled) bitmap.recycle()
            if (found != StartupScreenDetector.Result.None) log("startup-screen $found attempt=$attempt closed=$closed")
            when (found) {
                StartupScreenDetector.Result.None -> then()
                StartupScreenDetector.Result.Connecting ->
                    if (attempt >= MAX_WAITS) fail("Gra wciąż się łączy. Poczekaj na ekran główny i spróbuj ponownie.")
                    else {
                        say("Gra jeszcze się łączy. Czekam na ekran główny…")
                        handler.postDelayed({ check(attempt + 1, closed, then) }, 1_000)
                    }
                is StartupScreenDetector.Result.Popup ->
                    if (closed >= MAX_POPUPS) fail("Nie mogę zamknąć okienka gry. Zamknij je czerwonym X i spróbuj ponownie.")
                    else {
                        say("Zamykam okienko gry (np. Nagroda offline)…")
                        tap(found.closeX.toFloat(), found.closeY.toFloat()) {
                            handler.postDelayed({ check(attempt, closed + 1, then) }, 800)
                        }
                    }
            }
        }
    }

    companion object {
        private const val MAX_WAITS = 45
        private const val MAX_POPUPS = 3

        /** Detection on a 360 px wide copy; the X is returned in the frame's own pixels. */
        fun find(bitmap: Bitmap): StartupScreenDetector.Result {
            val small = if (bitmap.width > 360) Bitmap.createScaledBitmap(bitmap, 360, maxOf(1, bitmap.height * 360 / bitmap.width), true) else bitmap
            val pixels = IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }
            val found = StartupScreenDetector.detect(small.width, small.height, pixels)
            val back = bitmap.width.toFloat() / small.width
            if (small !== bitmap) small.recycle()
            return if (found is StartupScreenDetector.Result.Popup)
                StartupScreenDetector.Result.Popup((found.closeX * back).toInt(), (found.closeY * back).toInt()) else found
        }
    }
}
