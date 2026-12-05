package eu.komars.forgescanner.ui.tutorial

import eu.komars.forgescanner.ui.tutorial.MascotView.Mood

/**
 * Short lines Botysław says when he wanders around the app (user request 2026-12-05): greetings, positive messages,
 * Forge Master tips, general trivia and war-day reminders. Every game tip was checked on 2026-12-05 against the
 * community beginner guide (clashiverse.com/forge-master-beginner-guide); a tip that other guides contradict (hoarding
 * keys) was dropped. The fan wiki (forge-master.fandom.com) refuses automated reading. Polish text: shown to players.
 */
object BotyslawLines {
    data class Line(val text: String, val mood: Mood)

    /** `{name}` is replaced by the player's Discord name (or dropped when unknown). */
    private val greetings = listOf(
        "Cześć{name}! Miło Cię widzieć w kuźni.",
        "O, jesteś{name}! Kowadło już ciepłe.",
        "Witaj z powrotem{name}! Co dziś liczymy?",
        "Hej{name}! Skrzydła wyczyszczone, możemy działać.",
        "Dzień dobry{name}! Gotowy na kucie?",
        "Czołem{name}! Husaria melduje się na służbie.",
        "Siemka{name}! Młotki czekają na liczenie.",
        "Hejka{name}! Dobrze, że wpadłeś do kuźni.",
        "Witaj w kuźni{name}! Rozpalam palenisko.",
        "Cześć{name}! Skrzydła w gotowości, młot naostrzony.",
        "Dobrze Cię widzieć{name}! Klan liczy na Ciebie.",
        "Hej hej{name}! Co dziś zeskanujemy?",
        "Ahoj{name}! Botysław melduje gotowość.",
        "Uszanowanie{name}! Kowadło wypolerowane.",
        "Witaj, wojowniku{name}! Do boju!",
        "Cześć{name}! Mam nadzieję, że dzień mija Ci dobrze.",
        "No proszę{name}! Właśnie o Tobie myślałem.",
        "Hej{name}! Kuźnia bez Ciebie była jakaś cicha.",
        "Dzień dobry{name}! Kawa wypita? Bo ja już po oleju.",
        "Cześć{name}! Husaria w komplecie, możemy ruszać.",
    ).map { Line(it, Mood.HELLO) }

    private val positive = listOf(
        "Każdy skan pomaga klanowi lepiej zaplanować wojnę.",
        "Jesteś ważną częścią tego klanu!",
        "Małe kroki też prowadzą na szczyt rankingu.",
        "Dobra robota! Kuźnia jest z Ciebie dumna.",
        "Nawet najlepszy młot zaczynał jako kawałek żelaza.",
        "Razem jesteśmy silniejsi niż każdy z osobna.",
        "Dziś będzie dobry dzień na mocne trafienia!",
        "Uśmiechnij się, to nic nie kosztuje, nawet klejnotów.",
        "Pamiętaj o przerwie i szklance wody, wojownik też odpoczywa.",
        "Trzymam za Ciebie kciuki!",
        "Świetnie Ci idzie, tak trzymaj!",
        "Każdy młotek się liczy, a Ty liczysz je najlepiej.",
        "Klan ma szczęście, że jesteś z nami.",
        "Wierzę w Ciebie, wojowniku!",
        "Twoja wytrwałość robi wrażenie nawet na kowadle.",
        "Dzięki, że dbasz o klan. To naprawdę widać.",
        "Każda wojna to nowa szansa. Damy radę!",
        "Twoje liczby rosną, widać postęp!",
        "Nie ma złych dni w kuźni, są tylko dni na rozgrzewkę.",
        "Masz w sobie ducha husarii!",
        "Dobrze, że jesteś. Z Tobą kuźnia jest weselsza.",
        "Krok po kroku, młot po młocie, aż na szczyt!",
        "Jestem dumny, że mogę Ci pomagać.",
        "Nawet porażka czegoś uczy. Następnym razem będzie lepiej!",
        "Twój wkład w klan jest bezcenny.",
    ).map { Line(it, Mood.CHEER) }

    /** Few game tips (user decision 2026-12-05: fewer tips, more positive messages). */
    private val game = listOf(
        "Ciekawostka: duplikaty umiejętności podnoszą ich poziom.",
        "Rada: nagrody offline mają limit. Zaglądaj do gry co kilka godzin.",
        "Rada: długie ulepszenie kuźni najlepiej włączyć przed snem.",
        "Forge Master to maraton, nie sprint. Spokojnie, kuźnia nie ucieknie.",
        "Symulator walki podpowie, z kim warto się zmierzyć.",
    ).map { Line(it, Mood.IDLE) }

    private val world = listOf(
        "Ciekawostka: polska husaria nosiła skrzydła na plecach. Stąd moje!",
        "Ciekawostka: pod Kłuszynem w 1610 roku husaria pokonała dużo liczniejszą armię.",
        "Ciekawostka: ośmiornica ma trzy serca.",
        "Ciekawostka: miód dobrze przechowywany praktycznie się nie psuje.",
        "Ciekawostka: banan jest botanicznie jagodą, a truskawka nie.",
        "Ciekawostka: kolibry potrafią latać do tyłu.",
        "Ciekawostka: na Wenus doba trwa dłużej niż rok.",
        "Ciekawostka: Maria Skłodowska-Curie dostała Nobla z fizyki i z chemii.",
        "Ciekawostka: Kopernik „wstrzymał Słońce, ruszył Ziemię”.",
        "Ciekawostka: żubr to najcięższe dzikie zwierzę lądowe Europy.",
        "Ciekawostka: w kopalni soli w Wieliczce jest kaplica wyrzeźbiona w soli.",
        "Ciekawostka: latem wieża Eiffla jest o kilkanaście centymetrów wyższa.",
        "Ciekawostka: wydry morskie śpią, trzymając się za łapki.",
        "Ciekawostka: kowale hartują stal, szybko ją schładzając w wodzie lub oleju.",
    ).map { Line(it, Mood.IDLE) }

    /** Lines between greetings; greetings are said only at app start ([MascotWanderer.greet]). */
    private val all = positive + game + world

    /**
     * War days of the clan's week, as the clan bot announces them (polska-moc-bot DailyReminders, game reset at
     * 00:00 UTC): research on day 2 (Wednesday) and day 5 (Saturday), hatching on day 3 (Thursday) and day 5 (Saturday).
     * Community guides list other days; the clan bot's calendar wins.
     */
    private val researchDays = setOf(java.time.DayOfWeek.WEDNESDAY, java.time.DayOfWeek.SATURDAY)
    private val hatchingDays = setOf(java.time.DayOfWeek.THURSDAY, java.time.DayOfWeek.SATURDAY)
    private val onDay = mapOf(java.time.DayOfWeek.WEDNESDAY to "w środę", java.time.DayOfWeek.THURSDAY to "w czwartek",
        java.time.DayOfWeek.SATURDAY to "w sobotę")

    /**
     * Reminders shown right after the greeting each time the app opens (user request 2026-12-05): research 1 or 2 days
     * before a research day, hatching 1 day before a hatching day. On Saturday and Sunday always first: war day 6
     * (Sunday) is fought by the war list, everyone has an assigned opponent (user decision 2026-12-05).
     */
    fun reminders(today: java.time.LocalDate = java.time.LocalDate.now(java.time.ZoneOffset.UTC)): List<Line> = buildList {
        val tomorrow = today.plusDays(1).dayOfWeek
        val later = today.plusDays(2).dayOfWeek
        when (today.dayOfWeek) {
            java.time.DayOfWeek.SATURDAY -> add(Line("⚔️ Pamiętaj: jutro (w niedzielę) jest 6. dzień wojny. Walczymy według listy wojennej, każdy ma wyznaczonego przeciwnika.", Mood.WORRY))
            java.time.DayOfWeek.SUNDAY -> add(Line("⚔️ Pamiętaj: dziś jest 6. dzień wojny. Walczymy według listy wojennej, każdy ma wyznaczonego przeciwnika.", Mood.WORRY))
            else -> Unit
        }
        when {
            tomorrow in researchDays -> add(Line("⏰ Przypominam: jutro (${onDay[tomorrow]}) jest dzień badań w wojnie. Ustaw badania tak, żeby kończyły się jutro po resecie.", Mood.WORRY))
            later in researchDays -> add(Line("⏰ Przypominam: pojutrze (${onDay[later]}) jest dzień badań w wojnie. Zaplanuj badania tak, żeby kończyły się w tym dniu.", Mood.WORRY))
        }
        if (tomorrow in hatchingDays) add(Line("⏰ Przypominam: jutro (${onDay[tomorrow]}) wykluwamy jaja w wojnie. Ustaw wykluwanie tak, żeby kończyło się jutro po resecie.", Mood.WORRY))
    }
    /**
     * A greeting when the app opens, otherwise any other line. Botysław remembers on this phone which lines he already
     * said and picks only new ones; when a pool is used up it starts over (user decision 2026-12-05). Greetings are a
     * separate pool.
     */
    fun pick(context: android.content.Context, name: String?, greeting: Boolean): Line {
        val pool = if (greeting) greetings else all
        val key = if (greeting) "greetings" else "lines"
        val prefs = context.applicationContext.getSharedPreferences("botyslaw_lines", android.content.Context.MODE_PRIVATE)
        val said = prefs.getStringSet(key, emptySet()).orEmpty()
        val fresh = pool.filter { it.text !in said }
        val line = fresh.ifEmpty { pool }.random()
        prefs.edit().putStringSet(key, (if (fresh.isEmpty()) emptySet() else said) + line.text).apply()
        val who = name?.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()
        return line.copy(text = line.text.replace("{name}", who))
    }
}
