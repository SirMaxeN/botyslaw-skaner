package eu.komars.forgescanner.ui.tutorial

import android.app.Activity
import eu.komars.forgescanner.R
import eu.komars.forgescanner.ui.tutorial.MascotView.Mood
import eu.komars.forgescanner.ui.tutorial.TutorialOverlay.Step

/**
 * The first tutorial: Botysław greets the player on the home screen right after the supporters screen and walks
 * through it step by step (user decision 2026-12-05): for every control he first explains what will happen, then
 * highlights the real button; the player taps it, the action really runs (pairing, a permission screen), and the
 * tour continues when the player is back. Then it shows the menu buttons and ends with the first resource scan. Setup steps cannot be skipped: if a setting is still off on return,
 * Botysław says what he did not detect and explains it again. Steps follow the home screen's state, so finished setup steps drop
 * out and the scanner buttons join once everything is ready.
 */
object WelcomeTour {
    const val ID = "welcome"

    /** View tags set by the home screen on a section's labels; its button carries [button] of the same tag. */
    const val PAIR = "tutorial:pair"
    const val OVERLAY = "tutorial:overlay"
    const val GESTURES = "tutorial:gestures"
    const val NOTIFICATIONS = "tutorial:notifications"
    const val RESOURCES = "tutorial:resources"
    const val BATTLES = "tutorial:battles"
    const val RESEARCH = "tutorial:research"
    const val OPTIONS = "tutorial:options"

    fun button(tag: String) = "$tag:button"

    /**
     * Setup: a centred explanation card (no cut-out, user feedback 2026-12-05) shown only while [tag]'s button is on
     * screen, then the button itself to tap.
     */
    private fun explainThenTap(tag: String, title: String, explain: String, tap: String, image: Int? = null, mood: Mood = Mood.IDLE,
                               required: Boolean = false, missed: String? = null) = listOf(
        Step(title, explain, mood, requires = button(tag), image = image),
        Step(title, tap, target = button(tag), action = true, required = required, missed = missed),
    )

    val steps = buildList {
        add(Step("Cześć, jestem Botysław!", "Pomagam Twojemu klanowi: liczę zasoby, symuluję walki i przygotowuję listę wojenną. Przeprowadzę Cię krok po kroku: najpierw powiem, co się stanie, potem pokażę, co kliknąć.", Mood.HELLO))
        addAll(explainThenTap(PAIR, "Połącz z Discordem",
            "Na dowolnym kanale serwera klanu wpisz `/mobile pair` i wybierz komendę Botysława. Bot odpisze tylko Tobie jednorazowym kodem, ważnym 10 minut. Komendę skopiuję za Ciebie i otworzę Discorda.",
            "Dotknij „Połącz z Discordem”. Gdy wrócisz z kodem, wklej go w okienku i dotknij „Połącz”.",
            image = R.drawable.tutorial_discord_command, required = true, missed = "połączenia z Discordem"))
        addAll(explainThenTap(OVERLAY, "Okienko nad grą",
            "W czasie skanu pokazuję mały panel nad grą. Android otworzy listę aplikacji: znajdź Botysław Skaner, włącz przełącznik jak na obrazku i wróć strzałką.",
            "Dotknij przycisku. Po powrocie przejdziemy dalej.",
            image = R.drawable.tutorial_overlay_setting, required = true, missed = "zgody na wyświetlanie nad aplikacjami"))
        addAll(explainThenTap(GESTURES, "Sterowanie gestami",
            "Dzięki dostępności sam przejdę po ekranach gry i przewinę listy. Nie czytam innych aplikacji, a STOP zawsze mnie zatrzyma. W ustawieniach: 1. Zainstalowane aplikacje, 2. Botysław: automatyczny skan, 3. włącz przełącznik i potwierdź „Zezwól”. Potem wróć strzałką.",
            "Dotknij przycisku. Po powrocie przejdziemy dalej.",
            image = R.drawable.tutorial_accessibility_path, required = true, missed = "włączonej dostępności Botysława"))
        addAll(explainThenTap(NOTIFICATIONS, "Powiadomienia",
            "Z powiadomienia zakończysz udostępnianie ekranu w każdej chwili. Android zapyta o zgodę: wybierz „Zezwól”.",
            "Dotknij przycisku i zezwól na powiadomienia.", required = true, missed = "zgody na powiadomienia"))
        // The menu buttons are shown first, then the tour ends with the first automatic resource scan
        // (user decision 2026-12-05).
        add(Step("Skaner zasobów", "Tu liczysz młotki, wierzchowce, zwierzaki, umiejętności i badania, a wynik wysyłasz do bota.", target = button(RESOURCES)))
        add(Step("Walki", "Symulator walki 1 na 1 i ranking klanu. Zarząd ma tu też listę wojenną.", target = button(BATTLES)))
        // Shown to management only: the button is not there for members, so this step is skipped for them.
        add(Step("Badania klanu", "Drzewo badań wojennych klanu. Jako członek zarządu skanujesz je z gry, a cały klan widzi wynik na Discordzie.", target = button(RESEARCH)))
        // The help video (user decision 2026-12-05) is announced here, where the player learns where Help is.
        add(Step("Opcje", "Tu jest Pomoc z filmikiem, który krok po kroku pokazuje całą aplikację, oraz „Pokaż samouczek od nowa”, gdybyś chciał wrócić do moich wskazówek.", target = button(OPTIONS)))
        add(Step("Pierwszy skan zasobów", "Zróbmy razem pierwszy skan. Dotknij „Skaner zasobów”, a tam pokażę Ci, co i jak.", Mood.CHEER, target = button(RESOURCES), action = true))
    }

    fun showIfNeeded(activity: Activity, force: Boolean = false, refresh: () -> Unit = {}) {
        if (!force && !TutorialStore.shouldShow(activity, ID)) return
        TutorialOverlay.show(activity, ID, steps, refresh = refresh)
    }
}
