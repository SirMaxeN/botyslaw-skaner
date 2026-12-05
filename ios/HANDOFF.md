# Botysław Skaner na iPhone’a i iPada

## Praca z Windowsa

Repozytorium to `SirMaxeN/botyslaw-skaner`, gałąź iOS to `ci/ios-xcode26`.
Na Windowsie można edytować Swift, Kotlin i pliki CI, robić commity i wysyłać je
na GitHuba oraz obsługiwać App Store Connect w przeglądarce. GitHub Actions buduje
aplikację na standardowym runnerze `xcode-27`. Xcode na lokalnym Macu przydaje
się do pracy z lokalnym symulatorem lub podpisywania poza CI. ReplayKit trzeba
sprawdzić na urządzeniu.

Standardowe runnery w repozytorium publicznym są bezpłatne. Kolejka macOS może
wydłużyć start przebiegu. [Rozliczanie runnerów](https://docs.github.com/en/actions/how-tos/write-workflows/choose-where-workflows-run/choose-the-runner-for-a-job)

Pobranie istniejącej gałęzi:

```powershell
git fetch origin
git switch --track origin/ci/ios-xcode26
```

Jeśli gałąź jest już lokalna, użyj `git switch ci/ios-xcode26` i
`git pull --ff-only`. Przed synchronizacją sprawdź, czy katalog roboczy jest czysty.

## Kod i zakres

- `ios/BotyslawSkaner` zawiera aplikację SwiftUI, a `ios/BroadcastExtension`
  zawiera rozszerzenie ReplayKit. `ios/project.yml` jest specyfikacją XcodeGen.
- Moduł Kotlin w `shared` odpowiada za geometrię, odczyty, liczenie list i
  symulację. Skan działa podczas transmisji. Użytkownik ręcznie zmienia ekrany gry
  i przewija po sygnale. Po powrocie może zakończyć transmisję przez systemowe
  sterowanie oraz przejrzeć odczyty i lokalne wycinki liczników.
- Aplikacja zawiera skan zasobów, symulator 1 na 1, parowanie i synchronizację
  z Discordem, listę wspierających z serwera i stopkę Buy Me a Coffee. Po
  sparowaniu przesyła tekstowe migawki diagnostyczne ostatnich odczytów zasobów
  i profili do `POST /mobile/logs`. Obrazy i wycinki nie są częścią tego żądania.
- Androidowe nakładki, automatyczne gesty oraz osobne moduły klanu i wojny nie
  wchodzą w zakres tej wersji Apple. Interfejs używa wspólnej palety, a transmisją
  steruje systemowy interfejs iOS.
- Minimalna wersja systemu w projekcie to iOS/iPadOS 16. Apple wymaga SDK 27
  dla nowych wysyłek od kwietnia 2027 r. Workflow już sprawdza Xcode i SDK ≥ 27.

## Build, TestFlight i materiały sklepu

The iOS workflow is `.github/workflows/ios-build.yml`. Ordinary branch pushes
do not start it. After the next signed build is approved, push a unique
`ios-testflight-*` tag from the intended commit on the iOS branch. The workflow
runs the JVM tests, builds the shared XCFramework, compiles both targets, then
signs and uploads the IPA to TestFlight using `ios/upload-testflight.sh`.

After the upload, the workflow captures screenshots and publishes them as
`app-store-screenshots`. To capture screenshots without uploading a build,
push a unique `ios-screenshots-*` tag instead.

```powershell
git tag ios-testflight-NAZWA-WYDANIA
git push origin refs/tags/ios-testflight-NAZWA-WYDANIA
gh run list --workflow ios-build.yml --limit 5
```

Wersja marketingowa to `0.1.0`, numer buildu to `1000 + GITHUB_RUN_NUMBER`.
App Store Connect pokazuje build po przetworzeniu. Wysłanie do TestFlight i
dodanie do grupy zewnętrznej to osobne kroki. Grupa `Testy iPad` ma testerkę
przypisaną do konta używanego na iPadzie. Build 1008 został zgłoszony do Beta App
Review z automatycznym powiadomieniem po zatwierdzeniu.

Przebieg [0.1.0 (1018)](https://github.com/SirMaxeN/botyslaw-skaner/actions/runs/46078309392)
przeszedł testy Kotlin i kompilację obu targetów w Xcode 27 oraz wysłał
podpisany build do TestFlight. Grupa `Testy iPad` ma osobno zgłoszony build
1008. Sprawdź aktualny stan recenzji przed dodaniem 1018 do grupy.
Zrzuty bez okna zgody na powiadomienia przygotowuje osobny
[przebieg materiałów sklepu](https://github.com/SirMaxeN/botyslaw-skaner/actions/runs/46079479003).

- Apple App ID w App Store Connect to `6840121507`.
- Bundle ID aplikacji to `com.sirmaxen.BotyslawSkaner`, a rozszerzenia
  `com.sirmaxen.BotyslawSkaner.broadcast`. Oba używają App Group
  `group.com.sirmaxen.BotyslawSkaner`.
- W szkicu karty sklepu ustawiono cenę bezpłatną z Polską jako krajem bazowym.
  Publiczne wydanie wymaga uzupełnienia metadanych, informacji o prywatności
  (w tym diagnostyki Apple), regionów dostępności i zrzutów z urządzeń.
- Ikona jest już w `ios/BotyslawSkaner/Assets.xcassets/AppIcon.appiconset`.
  Apple pobiera ją z buildu. Zrzuty do karty wgrywa się osobno w App Store Connect.
- [TestFlight](https://appstoreconnect.apple.com/apps/6840121507/testflight)
  · [GitHub Actions](https://github.com/SirMaxeN/botyslaw-skaner/actions)
  · [Rozmiary zrzutów Apple](https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications/)

## Podpisywanie i kopia zapasowa

Na prywatnym Dysku Google właściciela otwórz **Mój dysk → AppleBackup** i pobierz
`Botyslaw-Apple-Backup-2026-11-27.dmg`. Obok jest `README.md` z treścią
`[apple]`. Obraz DMG szyfrowano AES-256 i sprawdzono jego integralność.
Hasło jest przechowywane osobno przez właściciela. Na Macu otwórz obraz w
Finderze i wpisz hasło. W kopii są certyfikat Apple Distribution, prywatny
klucz i CSR, PKCS#12 z osobnym hasłem, profile aplikacji i ReplayKit oraz klucz
API App Store Connect pobrany jednorazowo z portalu. Certyfikat i oba profile
utworzono do 27 listopada 2027 r. Przed ich wygaśnięciem odnów podpis w CI.

Na Macu lokalny komplet jest w ignorowanym przez Git
`.local/apple-distribution/`. Kopia DMG znajduje się również w
`.local/apple-backup/`. Repozytorium jest publiczne. Trzymaj surowe
poświadczenia poza Gitem i czatem. Do pracy na Windowsie wystarczą
istniejące ustawienia GitHub Actions. Nie trzeba otwierać kopii kluczy.

- GitHub Actions Secrets: `ASC_API_KEY`, `IOS_DISTRIBUTION_P12`,
  `IOS_DISTRIBUTION_PASSWORD`, `IOS_APP_PROFILE`, `IOS_REPLAYKIT_PROFILE`.
- GitHub Actions Variables: `APPLE_TEAM_ID`, `ASC_API_KEY_ID`, `ASC_API_ISSUER`.
- Klucz API ma rolę Developer i służy do wysyłania buildów. Beta App Review
  oraz zarządzanie testerami odbywa się w App Store Connect.

## App interface and device checks

The main menu, resource scanner, battle menu, settings and supporter screen
follow the Android layout and use the shared SwiftUI appearance components.
The iOS scanner uses the system ReplayKit control. Clan and war tools remain
outside the scope of this version.

Verify an unpaired launch, successful Discord pairing, navigation to resources
and battles, returning to the menu, opening and dismissing the supporter screen,
and the support link. On an iPad, tap the green system broadcast control and
verify that the picker opens, Botyslaw starts and stops, and results update.
After iPadOS confirms the broadcast, switch to Forge Master manually and
check that the first recognized game screen produces a notification. For an
invalid session, note whether Control Center can start the same extension and
check the ReplayKit lifecycle messages from the broadcast process.

After pairing, the main menu shows setup before Resources and Battles. Both
require notification authorization, unlocked-device banners and notification
sound permission. The picker rechecks the same requirements before starting.
The setup button opens the app's notification settings. Returning to the app
refreshes the checklist. The main menu also requires the player to confirm
that Notifications → Screen Sharing → Allow Notifications is enabled. iPadOS
does not expose this global switch to the app. An active broadcast can still
be stopped. Focus,
silent mode and system sound volume can affect presentation even when the
checklist passes. iPadOS does not expose an app-level notification vibration
requirement to check.

## iPad geometry reference

The 1536 × 2048 portrait iPad reference captured on 2026-11-29 places the gray
hammer counter base around `[654, 1680, 883, 1739]` and its digits around
`[747, 1692, 828, 1722]`; the left blue Forge button is around
`[898, 1599, 1083, 1705]`. Boxes are `[left, top, right, bottom]` with a
top-left origin. On the 360 × 480 analysis frame, the digit envelope is about
`[175, 397, 195, 404]`. These are regression references, not capture settings.
The detector locates the gray base relative to the blue Forge button each frame.
The private screenshot is not in Git. Set `BOTYSLAW_IPAD_HOME_FIXTURE` to its
local path to run the geometry test, including a translated control panel.

## iPad resource screen fixtures

Keep the private iPad screenshots under the ignored folder
`.local/ipad-resource-fixtures` and set `BOTYSLAW_IPAD_SCREEN_FIXTURES` to that
folder before running `:shared:jvmTest`. The test checks the mount dialog,
skill summon controls, pet list, and technology wallet at the broadcast's
360-pixel analysis width. It verifies the cost multiplier from supplied OCR
text. Apple Vision and ReplayKit still need a device test.

## Remote iOS diagnostics

The app and the ReplayKit extension write separate bounded JSONL timelines in
the App Group. Each event carries a timestamp, build number, process session,
and a fixed event name. The app uploads changed snapshots to the authenticated
`POST /mobile/logs` endpoint after pairing and while it is open. Pre-pairing
and offline events remain local until the next successful upload.

On the server, inspect `ext/logs/ios-events-app.jsonl` and
`ext/logs/ios-events-broadcast.jsonl` for the paired tester. Pull the files
with `npm run diagnostics:pull` in the bot repository. Compare the picker tap,
system capture changes, extension start, first frame, game recognition,
notification scheduling, OCR stages and finish. In build 1023 the tested
resource broadcast reached its first frame and recognized Forge Master HOME,
then ended without an OCR result or a finish callback. The next build renders
individual bounded counter crops and sends them to Vision one at a time.
The OCR crop and request checkpoints distinguish rendering failures from a
termination during Vision recognition. If there is no extension
start entry, the failure is before that callback or App Group access failed.
iPadOS picker interactions, inputs in Forge Master, credentials, and images
are not recorded in this timeline.

Build 1029 logged two mount sessions ending immediately after
`scan.ocr_accurate_retry` for `mount_cost`, with no finish callback.
Resource scans use a single fast Vision request per crop on every screen.
Unreadable or invalid results use the normal retry and manual review path.
The first OCR pass after each detected screen change is logged.

## Manual review after OCR retries

A required counter that remains unconfirmed after ten read cycles on its
recognized game screen is marked for manual entry. Cycles count even when no
counter region is detected. The scan moves on and keeps its local crop when
available.
The Results screen can offer an unconfirmed numeric candidate, which must be
explicitly selected or replaced before submitting the results.

## Temporary notification banners

The notification gate requires the temporary banner style. Resource OCR waits
five seconds after Botyslaw posts an instruction so its banner can clear.
Inventory frames continue to be sampled during the wait. The home step waits
for the wallet after the hammer read. It sends the next navigation prompt
after both balances are confirmed or their retries are exhausted. Wallet
review crops require a detected counter instead of a reference rectangle.
The broadcast logs ReplayKit delivery and busy-frame drops separately from the
stored clip cadence. While the inventory viewport is known, the broadcast
writes its grayscale crop before handing the source frame to screen
recognition. A busy recognition queue no longer skips the inventory write.
The recorder reads the crop directly from supported Core Video buffers and
falls back to Core Image for other formats. It logs direct-frame counts and
render timings for diagnosis on a physical device.

## Resource scan timing

The broadcast keeps one bounded fast Vision pass in flight on a separate
queue from frame analysis. A result from an earlier screen is discarded.
The tablet coin, gem, and ticket crops isolate the digits before OCR and
require three matching reads. Returning to a counter screen reopens
manual-review counters for another attempt. The technology step asks the
player to open the tree, then announces completion after the vial attempts.

## Cost digits and long pet inventories

The iOS resource scan uses the bundled Android game-digit templates to read
the summon multiplier and its price independently. On a successful Discord
submission, explicitly edited costs may contribute matching digit examples.
Learned glyphs stay in App Group storage and are checked against the bundled
reference. Inconclusive shapes fall back to fast Vision.

The broadcast writes timestamped grayscale grid crops to App Group files and
checks the visible end during the scan. After a normal broadcast finish, the
app replays the crops off the main thread, then opens Results. The estimator
combines adjacent-frame motion with the last visible partial row. Offline
replay also feeds the complete clip to the Android scroll analyzer. Its
fallback requires a visible end and a result without a recorded failure or
low-confidence flag. An
unrecognized frame such as Control Center cannot by itself close the list.
The app removes the local mount clip after saving the results. The last pet
clip remains local until upload or the start of another resource scan. Only an
authorized tester can explicitly send it from Results to the paired server. Diagnostics report the number of stored frames and
the largest timestamp gap per list.
Replay the private iPad clip locally with `BOTYSLAW_IPAD_PETS_RGB` pointing to
its 360 × 480 packed RGB24 frames at the original frame cadence. Set
`BOTYSLAW_IPAD_PETS_DEVICE_CAPTURE` to an uploaded `.bspets` clip to replay the
saved crops and device timestamps directly. A gap that spans identical rows
can leave several plausible counts. The regression fixture withholds the
recorded incomplete result. Never put
the recorded clip or converted frames in Git.

## Inventory guidance and resource review

Each list gives one scrolling instruction: start at the top, scroll slowly,
and hold the drag at the bottom. The session preserves a row-based estimate
when the images contain enough evidence for one. Diagnostics record frame
gaps and inferred rows. Low-confidence counts are left for manual entry.
List estimates and missing
required values are marked in red in Results. Confirmed counts and counters
retain their crops too. If geometry fails on a recognized tablet screen, a
reference rectangle supplies a review-only crop. Captures are kept locally.
Results automatically open on return to the scanner after a new recording
finishes.

## First launch: Discord pairing

The timed supporter intro appears first. A fresh install then shows Discord
setup before the scanner and simulator. Open Discord from setup to copy
`/mobile pair`, run it on your server, and return with the resulting code. Successful pairing opens the main menu. Existing paired installations skip
setup and keep their current account.

## Pierwszy test na iPadzie i iPhonie

1. Poczekaj na zaproszenie TestFlight po zatwierdzeniu bety. Otwórz wiadomość
   na testowanym urządzeniu i wybierz View in TestFlight, a następnie Install.
2. Włącz powiadomienia, rozpocznij transmisję skanera i przejdź do Forge Master.
   Sprawdź podpowiedzi, w szczególności kolejne partie listy wierzchowców i jajek.
3. Wróć do skanera, zatrzymaj transmisję i sprawdź wyniki oraz wycinki. Jeśli
   picker systemowy nie pozwoli zakończyć transmisji, użyj czerwonego wskaźnika
   systemu lub Centrum sterowania.
4. Przed sprawdzaniem wysyłki do serwera weź pod uwagę, że sparowanie konta
   testowego może zastąpić wcześniejszą sesję tego konta. Zanotuj model,
   wersję systemu, etap skanu i zachowanie powiadomień.
