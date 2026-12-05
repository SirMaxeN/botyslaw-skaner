package eu.komars.forgescanner.ui.tutorial

import android.app.Activity
import eu.komars.forgescanner.R
import eu.komars.forgescanner.ui.tutorial.MascotView.Mood
import eu.komars.forgescanner.ui.tutorial.TutorialOverlay.Step

/**
 * Guides outside the welcome tour (user decisions 2026-12-05):
 * - a screen tour the first time the player opens the resource scanner or the battle screen, even without the welcome
 *   tour: Botysław shows every button there (highlighted), then leads to the first real run;
 * - a process guide the first time the player taps a feature button (automatic or manual reading, results, battle
 *   setup, simulator, ...): Botysław says what will happen there first, then the feature starts.
 * Views on those screens carry the tags below.
 */
object FeatureGuides {
    // Resource scanner screen.
    const val RES_CAPTURE = "guide:res:capture"
    const val RES_AUTO = "guide:res:auto"
    const val RES_MANUAL = "guide:res:manual"
    const val RES_RESULTS = "guide:res:results"
    const val RES_MENU = "guide:res:menu"
    // Results (review) screen.
    const val REV_TITLE = "guide:rev:title"
    const val REV_FIELD = "guide:rev:field"
    const val REV_COSTS = "guide:rev:costs"
    const val REV_COPY = "guide:rev:copy"
    const val REV_SEND = "guide:rev:send"
    // Battle screen.
    const val BATTLE_CAPTURE = "guide:battle:capture"
    const val BATTLE_SETUP = "guide:battle:setup"
    const val BATTLE_SIM = "guide:battle:sim"
    const val BATTLE_WAR = "guide:battle:war"
    const val BATTLE_BRAWL = "guide:battle:brawl"
    const val BATTLE_RANKING = "guide:battle:ranking"

    // Tour ids (stored as seen once finished or skipped).
    const val RESOURCES = "resources"
    const val BATTLES = "battles"
    const val AUTO_SCAN = "res-auto"
    const val MANUAL_SCAN = "res-manual"
    const val RESULTS = "res-results"
    /** First time scanned results are on screen (after the first scan, also the one started from the welcome tour). */
    const val REVIEW = "res-review"
    const val BATTLE_SETUP_GUIDE = "battle-setup"
    const val SIMULATOR = "battle-sim"
    const val WAR_LIST = "battle-war"
    const val BRAWL = "battle-brawl"
    const val RANKING = "battle-ranking"

    private val screens = mapOf(
        RESOURCES to listOf(
            Step("Skaner zasobów", "Tu liczę Twoje zasoby z Forge Master: młotki, bilety, klucze, wierzchowce, zwierzaki, umiejętności i badania. Najpierw pokażę przyciski, potem zrobimy razem pierwszy skan.", Mood.HELLO),
            Step("Odczyt ekranu gry", "Android zapyta o zgodę na udostępnienie ekranu. Obraz analizuję tylko na telefonie, do bota trafiają wyłącznie liczby, które zatwierdzisz.", target = RES_CAPTURE),
            Step("Automatyczny odczyt", "Sam przechodzę po ekranach gry i przewijam listy. Ty tylko patrzysz, a STOP zatrzymuje mnie w każdej chwili.", target = RES_AUTO),
            Step("Manualny odczyt", "Ty przechodzisz po ekranach gry, a ja czytam to, co widać. Przydaje się, gdy automat się pogubi.", target = RES_MANUAL),
            Step("Wyniki", "Tu sprawdzisz odczytane liczby, poprawisz je i wyślesz do bota na Discordzie.", target = RES_RESULTS),
            Step("Menu główne", "Powrót do ekranu startowego z walkami i badaniami.", target = RES_MENU),
            Step("Pierwszy skan", "Zróbmy pierwszy automatyczny skan. Dotknij „Automatyczny odczyt”, a powiem Ci, co się będzie działo.", Mood.CHEER, target = RES_AUTO, action = true),
        ),
        BATTLES to listOf(
            Step("Walki", "Tu sprawdzisz swoje szanse w walce 1 na 1, a klan przygotuje się do wojny. Najpierw pokażę przyciski, potem zrobimy to razem.", Mood.HELLO),
            Step("Odczyt ekranu gry", "Tak jak przy zasobach: Android zapyta o udostępnienie ekranu, a obraz zostaje na telefonie.", target = BATTLE_CAPTURE),
            Step("Konfiguracja", "Za pierwszym razem pokażę pola profilu postaci w grze. Zatwierdzasz je albo poprawiasz ramkę. Robisz to tylko raz.", target = BATTLE_SETUP),
            Step("Symulator walki", "Odczytuję Twoją postać i postać przeciwnika, a potem symuluję walkę i pokazuję, kto ma większe szanse.", target = BATTLE_SIM),
            Step("Odczyt listy wojennej", "Tylko dla zarządu: przygotowuje listę wojenną klanu na Discordzie.", target = BATTLE_WAR),
            Step("Symulacja bitki", "Tylko dla zarządu: walka w wojnie klanów, z bonusami wojennymi obu klanów.", target = BATTLE_BRAWL),
            Step("Odczyt rankingu klanu", "Odczytuję ranking klanu z gry i wysyłam go na Discorda (/report).", target = BATTLE_RANKING),
            Step("Zróbmy to razem", "Dotknij „Konfiguracja”. Najpierw powiem, jak to przebiega.", Mood.CHEER, target = BATTLE_SETUP, action = true),
            Step("Zróbmy to razem", "Dotknij „Symulator walki”. Najpierw powiem, jak przebiega walka.", Mood.CHEER, target = BATTLE_SIM, action = true),
        ),
    )

    private val processes = mapOf(
        AUTO_SCAN to listOf(
            Step("Ustawianie (tylko za pierwszym razem)", "Android zapyta o udostępnienie ekranu: wybierz Forge Master. Na każdym ekranie pokażę proponowaną ramkę. Pasuje? Dotknij „Zatwierdź”. Nie pasuje? Narysuj nową.", Mood.HELLO, video = R.raw.guide_auto_setup),
            Step("Gdy nie jestem pewny liczby", "Pokażę kilka propozycji, np. 4370 / 4371 / 480. Wybierz tę, którą widzisz w grze, i dotknij „Zatwierdź”. „Odczytaj ponownie” czyta jeszcze raz, a „Popraw pole” pozwala zaznaczyć licznik od nowa."),
            Step("Odczyt", "Kolejne skany idą same: przechodzę po ekranach i przewijam listy. Gdy widzisz „NIE DOTYKAJ EKRANU”, odłóż telefon. Na końcu sprawdzisz liczby w Wynikach i wyślesz je do bota.", Mood.CHEER, video = R.raw.guide_auto_read),
            Step("Co może pójść nie tak", "• Ramka w złym miejscu: „Popraw pole”.\n• Skaner się zgubił: STOP i uruchom odczyt jeszcze raz, zatwierdzone pola zostają.\n• Lista policzona źle: „Zakończ listę” albo popraw liczbę w Wynikach.\n• „≈ ESTYMACJA”: sprawdź tę liczbę przed wysłaniem.\n• Gesty nie działają: wyłącz i włącz dostępność Botysława.", Mood.WORRY),
        ),
        MANUAL_SCAN to listOf(
            Step("Jak wygląda manualny odczyt", "Android zapyta o udostępnienie ekranu, a nad grą pojawi się panel z krokami. Sam otwierasz w grze ekran, o który proszę, a ja odczytuję liczby i przewijane listy. Pola ustawiasz tak samo jak przy automatycznym odczycie.", Mood.HELLO),
            Step("Co może pójść nie tak", "• Zła liczba: wybierz właściwą z propozycji albo „Popraw pole”.\n• Lista przewinięta za szybko: przewijaj wolniej i na końcu przytrzymaj ją chwilę albo „Zakończ listę”.\n• Odczytane liczby zawsze sprawdzisz w Wynikach przed wysłaniem.", Mood.WORRY),
        ),
        BATTLE_SETUP_GUIDE to listOf(
            Step("Jak wygląda konfiguracja", "Android zapyta o udostępnienie ekranu. Otwórz w grze profil swojej postaci. Pokażę proponowane pola (obrażenia, zdrowie, broń…): zatwierdzaj je albo popraw ramkę. Robisz to tylko raz.", Mood.HELLO, video = R.raw.guide_battle_setup),
            Step("Co może pójść nie tak", "• Ramka nie obejmuje całej liczby: popraw ją przed zatwierdzeniem.\n• Konfiguracja przerwana: wybierz „Kontynuuj”, wrócę do brakującego pola.\n• Gdy widzisz „Nie dotykaj gry”, poczekaj chwilę. STOP zatrzymuje mnie w każdej chwili.", Mood.WORRY),
        ),
        SIMULATOR to listOf(
            Step("Jak wygląda walka", "1. Otwórz swój profil i dotknij „Skanuj moje”.\n2. Otwórz profil przeciwnika i dotknij „Skanuj przeciwnika”.\n3. Wybierz rodzaj walki, a pokażę szansę wygranej z 1000 symulacji.", Mood.HELLO, video = R.raw.guide_battle_sim),
            Step("Co może pójść nie tak", "• Nie rozpoznałem profilu: wróć do głównego ekranu gry i wybierz „Skanuj moje”.\n• Brakuje jakiejś wartości: wpiszesz ją ręcznie z gry.\n• Dane postaci z innego dnia: ponów „Skanuj moje”.\n• Gdy widzisz „NIE DOTYKAJ”, poczekaj chwilę.", Mood.WORRY),
        ),
        WAR_LIST to listOf(
            Step("Lista wojenna", "Przejdę po ekranach wojny klanów w grze i przygotuję listę na Discordzie. W niedzielę listę na daną wojnę tworzy się tylko raz.", Mood.HELLO),
        ),
        BRAWL to listOf(
            Step("Symulacja bitki", "Odczytam Twoją postać i przeciwnika z wojny klanów, razem z bonusami wojennymi, i pokażę wynik walki.", Mood.HELLO),
        ),
        RANKING to listOf(
            Step("Ranking klanu", "Otworzę ranking klanu w grze i przewinę go do końca. Wynik trafi na Discorda, gdzie zobaczysz go przez /report.", Mood.HELLO),
        ),
    )

    val IDS = screens.keys + processes.keys + REVIEW

    /**
     * The first scanned results (user request 2026-12-05): check the numbers, then scroll down and send them to the bot.
     * Not paired with Discord: the last step leads to "Skopiuj komendę" instead. The tour ends on that tap.
     */
    fun showReviewTour(activity: Activity, paired: Boolean) {
        if (!TutorialStore.shouldShow(activity, REVIEW)) return
        val steps = listOf(
            Step("Sprawdź dane", "Skan gotowy! Oto liczby, które odczytałem. Teraz sprawdzimy je razem, zanim trafią do bota.", Mood.CHEER, target = REV_TITLE),
            Step("Porównaj z grą", "Porównaj każde pole z tym, co widzisz w grze. Gdy coś się nie zgadza, dotknij pola i wpisz właściwą liczbę. Pole oznaczone „≈ ESTYMACJA” sprawdź szczególnie dokładnie. Puste pole znaczy brak odczytu, wpisz 0, jeśli nic nie masz.", target = REV_FIELD),
            Step("Koszty przyzwań", "Niżej są koszty przyzwań umiejętności i wierzchowców. Masz zniżkę? Wpisz własne. Jeśli nie, „Domyślne koszty” uzupełni je za Ciebie.", target = REV_COSTS),
            if (paired) Step("Wyślij do bota", "Wszystko się zgadza? Dotknij „Wyślij dane do bota”. Po potwierdzeniu liczby trafią do raportów klanu na Discordzie.", Mood.CHEER, target = REV_SEND, action = true)
            else Step("Skopiuj komendę", "Telefon nie jest połączony z Discordem, więc dotknij „Skopiuj komendę” i wklej ją na Discordzie. Po połączeniu wyślesz dane jednym przyciskiem.", Mood.CHEER, target = REV_COPY, action = true),
        )
        activity.window.decorView.post {
            if (!activity.isFinishing && !TutorialOverlay.isShowing(activity)) TutorialOverlay.show(activity, REVIEW, steps)
        }
    }

    /** First visit of a screen: its tour. Call after the screen is built (from onResume). */
    fun showScreenTour(activity: Activity, id: String) {
        val steps = screens[id] ?: return
        if (!TutorialStore.shouldShow(activity, id)) return
        activity.window.decorView.post {
            if (!activity.isFinishing && !TutorialOverlay.isShowing(activity)) TutorialOverlay.show(activity, id, steps)
        }
    }

    /**
     * First tap on a feature: its guide first, then [action] (also after "Pomiń…"). Closing the guide with Back does
     * not start the feature. Later taps run [action] at once.
     */
    fun guard(activity: Activity, id: String, action: () -> Unit) {
        val steps = processes[id]
        if (steps == null || !TutorialStore.shouldShow(activity, id) ||
            !TutorialOverlay.show(activity, id, steps, onFinished = { go -> if (go && !activity.isFinishing) action() })) action()
    }
}
