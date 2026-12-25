# Production release kit

Prepared on 2026-12-05 for the first production release of Botysław Skaner (`com.sirmaxen.BotyslawSkaner`). Everything the Play Console asks for is collected here, ready to paste. Store texts are Polish (the listing's default language is pl-PL); notes for Google are English.

Status on 2026-12-05, checked in Play Console:

- Production: inactive; access request sent 2026-12-05 23:13, waiting for Google. The dashboard shows all three closed-test conditions as met (a closed-test release was published, at least 12 testers opted in, the test ran with 12+ testers for at least 14 days). The button **Poproś o opublikowanie wersji produkcyjnej** is available; the request form asks the questions answered below.
- Alpha (closed test): 1.7.9 (76) published on 2026-12-05; 1.7.10 (77) was prepared afterwards; 1.7.11 (78) with the help video was built on 2026-12-05 as the production candidate.
- Store listing: published 2026-10-24. On 2026-12-05 the new short and full description (PolskaMoc only, user decision 2026-12-05: "napisz w opisie produkcji że to jest tylko do klanu PolskaMoc") were saved as a draft (Claude), no video; the new screenshots and feature graphic still have to be uploaded, then the change sent for review.
- Accessibility declaration (2026-12-05): the form has no description field; its answers (app functionality, no sensitive data, demo video link) are still true. The service description in the app was updated in 1.7.11 instead.

## Order of work

1. Ship the last pre-production update to Alpha: 1.7.11 (78) with the step-by-step tutorial video in Help (done in code, `VIDEO_ID = GVuSkPZ4xYY`).
2. Update the store listing (texts, screenshots, video link) — this can be saved and sent for review before production access, it shows to testers too.
3. Re-check **Zawartość aplikacji** (App content) against the current app, see the checklist below. The accessibility declaration in particular was written for 1.3.0.
4. Submit the production access request with the answers below. Google answers in about 7 days.
5. After access is granted: promote the tested Alpha release to Production (Testuj i publikuj → Alpha → Promuj wersję → Produkcja), countries: all available countries (user decision 2026-12-05: "wrzucamy na wszystkie kraje bo mamy klanowiczów wszędzie, na wsystkie dostepne kraje"; the production track is locked until access is granted), release notes below.
6. After the production release is live: update the public site (see "Website").

## Store listing

### App name (max 30)

`Botysław Skaner`

### Short description (max 80)

`Zasoby, walki i lista wojenna z Forge Master do bota klanu PolskaMoc.` (69 characters)

### Full description (max 4000)

```
Botysław Skaner to pomocnik klanu PolskaMoc w Forge Master. Odczytuje zasoby i profile z ekranu gry, symuluje walki i przekazuje sprawdzone wyniki do bota BotysławSmith na Discordzie klanu.

TYLKO DLA KLANU POLSKAMOC
Aplikacja jest przeznaczona wyłącznie dla członków klanu PolskaMoc. Działa tylko po połączeniu z botem BotysławSmith na serwerze Discord klanu — bez tego nie da się jej używać.

SKANER ZASOBÓW
• Automatyczny odczyt: skaner sam przechodzi po ekranach gry i przewija listy — młotki, klucze i koszty przyzwań, wierzchowce, zwierzaki lub jajka, bilety i umiejętności oraz badania.
• Za pierwszym razem zatwierdzasz proponowane pola; kolejne skany korzystają z zapisanych ustawień.
• Manualny odczyt: sam otwierasz ekrany, a skaner czyta liczniki i przewijane listy. Działa bez usługi dostępności.
• Każdy wynik sprawdzasz i poprawiasz przed wysłaniem. Wartości szacowane są wyraźnie oznaczone.

WALKI
• Symulator walki 1 na 1: zeskanuj swój profil i profil przeciwnika, a Botysław policzy wynik.
• Ranking klanu trafia na Discorda.
• Dla zarządu klanu: odczyt listy wojennej, symulacja bitki, badania i kontrola klanu.

BOTYSŁAW CI POMOŻE
• Samouczek krok po kroku przy pierwszym uruchomieniu i przy każdej nowej funkcji.
• W czasie skanu Botysław podpowiada, co zrobić na bieżącym etapie.
• W Pomocy znajdziesz filmik, który pokazuje całą aplikację.

JAK ZACZĄĆ
Na serwerze Discord klanu PolskaMoc wpisz /mobile pair, a bot BotysławSmith prywatnie odpisze jednorazowym kodem. Wklej go w aplikacji — samouczek przeprowadzi Cię przez resztę.

PRYWATNOŚĆ I KONTROLA
• Obraz gry jest analizowany na telefonie. Nagrania nie są wysyłane.
• Do bota trafiają tylko zatwierdzone przez Ciebie liczby oraz logi techniczne. Wyjątek: zarząd klanu może wysłać na Discorda zrzuty profili graczy w funkcji „Kontrola klanu”.
• Udostępnianie ekranu i każdy skan uruchamiasz samodzielnie. STOP zatrzymuje skaner w każdej chwili.
• Opcjonalna usługa dostępności służy wyłącznie do przechodzenia po ekranach gry, przewijania list, otwierania profili graczy i zamykania okienek gry. Skaner nie kupuje, nie przyzywa, nie kuje, nie łączy przedmiotów i nie walczy.

Aplikacja jest bezpłatna i nie wyświetla reklam.

Niezależny projekt SirMaxeN. Aplikacja nie jest oficjalnym produktem twórców Forge Master ani Discorda.
```

Check before pasting: the brawl simulator, war list and clan research are management-only in 1.7.8+; the 1v1 simulator and ranking are for everyone. Do not add claims about features that are not in the submitted build.

### Graphics

| Asset | Requirement | File | State |
|---|---|---|---|
| App icon | 512 × 512 PNG, 32-bit | `assets/icon-512.png` | in the listing, current |
| Feature graphic | 1024 × 500 PNG/JPG, no alpha | `assets/store/feature-1024x500-botyslaw.png` | new, with Botysław (the listing still has `assets/feature-1024x500.png`) |
| Phone screenshots | 2–8, longer side at most 2× the shorter | `assets/store/phone-*.png` | new set of 7, see below |
| Video | YouTube URL | none | user decision 2026-12-05: the tutorial video is only embedded in Help, not in the listing |

Screenshots (`assets/store/`, 1080 × 2160 = 2:1, the Play maximum; captured on an API 35 emulator with sample data and the demo pairing renamed to "Kowal", status and navigation bars cropped, no personal data):

1. `phone-1-welcome.png` — Botysław introduces himself (welcome tutorial).
2. `phone-2-pairing.png` — tutorial step "Połącz z Discordem" with the `/mobile pair` picture.
3. `phone-3-home.png` — home screen with the scanner menu and Botysław's tip.
4. `phone-4-results.png` — reviewed results ("Sprawdź dane").
5. `phone-5-send.png` — end of the results with "Wyślij dane do bota".
6. `phone-6-battle.png` — battles: the screen is analysed on the phone, images are not sent.
7. `phone-7-overlay.png` — the scanner panel over the game ("Skaner działa nad grą"): the user's own phone capture, the game blurred and dimmed so no nicknames, avatar or chat are readable, the overlay panel sharp. Generated by `assets/store/compose_overlay_shot.py`. User decision 2026-12-06, the one allowed exception to "no game screenshots in the listing": "ok tak zrób jeden sceren".
8. Later: Help with the tutorial video, once `VIDEO_ID` is set.

Feature graphic with Botysław: `assets/store/feature-1024x500-botyslaw.png` (1024 × 500, RGB, no alpha), generated by `assets/store/compose_feature_graphic.py` from `assets/icon-512.png` and the mascot in the first version `feature-1024x500-botyslaw2.png`. The icon's navy background is keyed out so the hammer floats on a navy scanner background (user feedback 2026-12-06: the icon box looked pasted on). The supporters' thank-you screen shows real nicknames and is not used.

To retake them: install the AUTO Test app and its androidTest APK on an emulator, pair with `demo`, then `adb shell am instrument -w -e storeShots 120 [-e storeScreen options|battle] com.sirmaxen.BotyslawSkaner.autotest.test/eu.komars.forgescanner.ScannerSmokeInstrumentation` and `adb exec-out screencap -p`. Set the app locale to Polish first (`adb shell cmd locale set-app-locales com.sirmaxen.BotyslawSkaner.autotest --locales pl-PL`) so dates read "5 gru 2026".

Use the in-game captures only if they show no other players' names, clan chat or account screens (AGENTS.md).

### Tutorial video

Published on 2026-12-05: "Botysław Skaner Samouczek" by SirMaxeN, https://youtu.be/GVuSkPZ4xYY (oEmbed answers, so embedding is allowed). Thumbnail: `assets/youtube/tutorial-thumbnail-1280x720.png` (Codex-generated background + `compose_thumbnail.py`).

1. Put its id in `app/src/main/java/eu/komars/forgescanner/ui/HelpVideo.kt` (`VIDEO_ID`). Help then shows an embedded player and an "Otwórz w YouTube" button; the welcome tutorial already mentions the video at its "Opcje" step.
2. Not in the store listing (user decision 2026-12-05: "ten film to nie w produkcyjnym ten film to osadź w pomocy").
3. Optionally link it from the public site.

The embedded player was checked on the emulator with a public sample video before the real id was set; the real id is in 1.7.11 (78).

## Production release notes (pl-PL, max 500)

```
<pl-PL>
Pierwsze wydanie Botysław Skaner w Google Play.
• Automatyczny i manualny skan zasobów Forge Master z wysyłką do bota klanu.
• Symulator walki 1 na 1, a dla zarządu: lista wojenna, symulacja bitki i badania klanu.
• Samouczek z Botysławem krok po kroku i filmik w Pomocy.
• Przed skanem aplikacja czeka na połączenie gry i zamyka okienka typu Nagroda offline.
</pl-PL>
```

## Release 1.7.14 (81), prepared 2026-12-25

The clan check sends images for the first time, so before this build is sent for review:

1. Publish `privacy.html` on komars.eu.
2. Update **Bezpieczeństwo danych**: photos/images are collected and shared (posted on the clan's Discord), optional, sent during the scan the user starts, encrypted in transit; purpose: app functionality.
3. Replace the full description of the listing (the old one says that screenshots are not sent).
4. Walk through the clan check once in the game.

```
<pl-PL>
• Kontrola klanu dla zarządu: screeny profili wszystkich graczy trafiają w tle na Discorda. Wybrane poprawisz, a po „Wszystko OK” bot je posortuje i napisze, co się zmieniło w ekwipunku.
• Nowy ekran startowy z młotem Botysława.
• Większy i lepiej widoczny przycisk „Wiem już wszystko” w samouczku.
• Dokładniejszy ranking klanu i odczyt angielskich bonusów umiejętności.
</pl-PL>
```

## Production access request (answers in English)

2026-12-05: Claude filled the request form in Play Console with shortened (max 300 characters each) versions of these answers, PolskaMoc only, 25 testers, 10-13 devices with the app installed per day, expected installs 0-10k, recruitment "Łatwo". Sent on 2026-12-05 at 23:13 after the user's "Tak, wyślij wniosek"; Play Console shows "Otrzymaliśmy Twoją prośbę", answer by e-mail usually within 7 days. Alpha 1.7.11 (78) was sent for review the same evening.

Replace the bracketed parts with the real numbers from the console before sending.

**How did you recruit users for your closed test?**
Testers are members of Forge Master guilds that use our Discord bot BotysławSmith. We announced the test on the guilds' Discord servers and added the testers' Google accounts to the closed-test list.

**How easy was it to recruit testers?**
Easy: the app is made for these guilds, and members were already using the bot's Discord commands that the app now fills in automatically.

**Describe the engagement you received from testers during your closed test.**
[N] testers opted in; Play Console shows [11] monthly active devices and [39] users over the last 28 days. Testers scanned their resources before guild reports, used the 1v1 battle simulator, and guild management used the war-list scan. The app uploads optional technical logs to our server when a scan fails, which we reviewed after each release.

**Provide a summary of the feedback you received from testers and how you collected it.**
Feedback came through a Discord channel and the in-app log upload. Main topics: misread counters on some phones and game themes, game screens that appear after a long break (connecting screen, offline reward popup), the setup being hard to follow for new members, and features that only guild management should see.

**Who is the intended audience of your app?**
Adult and teenage players of Forge Master who belong to a guild that uses the BotysławSmith Discord bot.

**Describe how your app provides value to users.**
Guild reports need each member's resources and profile stats. Typing them by hand is slow and error-prone; the app reads them from the game screen on the device, lets the player review them, and sends the confirmed numbers to the guild's bot. It also simulates battles so members can plan fights.

**How many installs do you expect in your first year?**
[Fewer than 1,000] — the app is useful to guilds that use our bot.

**What changes did you make to your app based on what you learned during closed testing?**
About 40 test releases (1.0 to 1.7.10): automatic navigation and list scrolling, support for other phone layouts, game themes and English game text, recovery when a profile scan fails, a hidden demo for review, a step-by-step tutorial with an in-app guide, handling of the game's connecting screen and popups, management-only features, and many recognition fixes.

**How did you decide that your app is ready for production?**
Recent releases ran through full guild report cycles without blocking issues, testers can complete setup with the tutorial alone, and the remaining feedback is about convenience rather than failures.

## App content checklist (Zawartość aplikacji)

Re-check each declaration against the submitted build:

- **Dostęp do aplikacji / Login credentials** — hidden demo: pairing code `demo` (updated 2026-12-05, in review with 1.7.8).
- **Reklamy** — no ads.
- **Ocena treści** — utility app; re-run only if the questionnaire changed.
- **Grupa docelowa** — 13+ (the app is for players of a game rated for teens; do not target children).
- **Bezpieczeństwo danych** — compare with `privacy.html`: Discord pairing token, reviewed numeric resources and profile stats, technical logs (diagnostics), install/update data through Google Play libraries and ML Kit. Encrypted in transit; deletion on request (privacy page).
- **Uprawnienia usługi dostępności** — the declaration was saved for 1.3.0. Since then gestures also open profiles for battle and war-list scans and tap the red X of the game's startup popups. The description must still be true: gestures only navigate game screens, scroll lists and close the game's own popups; no purchases, summons, forging or merging. Update the description (and the reviewer video if Google asks) before production.
- **Usługa na pierwszym planie (media projection)** — screen capture only while a scan runs, with the persistent notification.
- **Polityka prywatności** — https://komars.eu/botyslaw-skaner/privacy.html
- **Aplikacja informacyjna / finansowa / zdrowotna** — not applicable.

## Website

After the production release is live, update `docs/play-console/index.html`: replace the "Testy w Google Play" button and the "Dostęp do testów wymaga dodania do listy testerów" note with a Google Play link (`https://play.google.com/store/apps/details?id=com.sirmaxen.BotyslawSkaner`), add the tutorial video, then upload the page (WinSCP, as before).
