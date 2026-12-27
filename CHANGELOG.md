# Change log

## Unreleased

- Numbers above "t" are read: "q" (10^15) for power, damage, health and bonuses, also when typed by hand; "Qa", "Qi", "Sx" and "Sp" are accepted too. All suffixes live in `GameUnits`. The game's notation above "q" is not confirmed.
- Resource counters read "t" up to the 9 trillion limit; a larger value is left for manual entry instead of being cut to its first digit.
- War list: a profile filled in or accepted by hand is final. Its damage and health are no longer compared with the roster power, which can itself be misread (MOOSSO's list power was read as 131m next to 223t health, so the correct values were rejected every time).
- "Przelicz zapisane profile" calculates at once from the saved profiles and no longer returns to the game to read the missing ones. Skipped players no longer block the calculation or the upload: they are judged by power. The message about missing profiles has a new "Pomiń brakujących i przelicz" action.
- Saved profiles are reused by nickname and power even when the clan name is read differently ("I Black_EYE[SEE]" and "Black_EYE[SEE]" used to be two clans, so all rivals were scanned twice). Nicknames that differ only in I/l/1 or O/0 match too.
- The nine new skills (Falling Blades, Barrel Roll, Ghost Rush, Stomp, Firing Squad, Infinite Renewal, Death Laser, Giant Forge, Eternal Leaves) are known, with their icons and values.
- Skill icons are recognized with every ascension star artwork. The round slot is located first and only its upper part is compared, because the level text and the star cover the rest.

## 1.7.14 (81) — prepared for Google Play (2026-12-25, clan check and start screen)

- "Kontrola klanu" (management only): opens every clan member's profile from the Członkowie tab, takes a screenshot of each once the profile has loaded and sends it to the control channel on Discord while the next one is opened. At the end the app lists the players: ticked ones are photographed again, slower, and the bot replaces their screenshots. "Skanuj tego gracza" adds the profile the user has opened, or replaces that player's screenshot. "Wszystko OK" sorts them into the players' records. A separate one-time configuration confirms the fields on one player, including both red X; the scan then taps the saved places without asking. Only avatars and the red X are ever tapped; in the member window the avatar must match the chosen player. An interrupted check can be continued for 6 hours. Needs the bot release that accepts `X-Botyslaw-Revision` (corrected screenshots) and a channel chosen under `/setup`. New menu icon.
- New centred start screen for the update check and app start: Botysław's hammer strikes a glowing bar (new cut-out `startup_hammer.png` of the app's own icon). It respects disabled system animations. The dark background is used from the first system frame.
- Tutorial: "Wiem już wszystko" is a large framed control instead of a small checkbox.
- The privacy policy and in-app privacy text describe the clan check's screenshots.

## 1.7.13 (80) — built 2026-12-14

- The home screen appears only after the supporters' screen; a loading screen is shown until then.
- Clan ranking uses the 60 s duel rules and 1024 trials per pair; the war list starts with 256 trials.
- English skill damage and skill cooldown bonuses are read.

## 1.7.12 (79) — Google Play test (2026-12-06, vertical help video)

- Help shows the tutorial video in a vertical 9:20 player (the video is a phone screen recording), centred and at most three quarters of the screen high.
- The player's fullscreen button works: the video fills the screen with the system bars hidden; Back or the button exits. Botysław stays away while it is fullscreen.

## 1.7.11 (78) — Google Play test (2026-12-05, pre-production: help video)

- The accessibility service description (Android settings) and the home screen note now also name opening player profiles for battle and war-list scans and closing the game's popups with their red X; still no summons, forging, merging, purchases or fights.
- Help shows the step-by-step tutorial video from YouTube (https://youtu.be/GVuSkPZ4xYY, embedded player plus "Otwórz w YouTube").
- The welcome tutorial's Options step tells the player that Help has a video explaining everything step by step.
- Android 15: page content no longer scrolls under the transparent status bar (shared `ScannerAppearance.pageRoot`).
- Removed leftover "wersja testowa" wording from the battle screen and its permission messages.
- Botysław walks in first and his bubble then fades in and unfolds from his side; no empty white bubble before he appears.
- Botysław stays away from the update check and from any dialog on screen (e.g. the update offer or "Aktualizacja danych" after sending).
- Fewer game tips (5) and many more positive messages.
- Saturday and Sunday: a mandatory first reminder that war day 6 (Sunday) is fought by the war list, everyone has an assigned opponent.

## 1.7.10 (77) — Google Play test (2026-12-05, Botysław greeting and bubble)

- Botysław greets right after the supporters' screen (after the welcome tutorial when it shows) and comes back every 10 s.
- His speech bubble keeps the full line's size while typing, so on the right side he no longer shakes.

## 1.7.9 (76) — Google Play test (2026-12-05, Botysław timing fixes)

- Botysław appears only after the greeting that follows the supporters' screen, never before it.
- After tapping a button he was licking, he stays on it instead of jumping aside to the fading tutorial card.

## 1.7.8 (75) — Google Play test (2026-12-05, tutorial, startup screens, management-only features)

- Before every scan (resources, battle setup and simulator, war list, brawl, ranking, research) the app waits while the game shows "Łączenie…" / "Connecting…" and closes popups such as "Nagroda offline" with their red X.
- Clan research, the brawl and the battle simulator are shown only to clan management; members' battle setup skips the research and war-list setup.
- Tutorial: continues on the first results (check the data, scroll down, send to the bot), "Pomiń cały samouczek" no longer leaves the goodbye card stuck, the pairing step reacts at once when the dialog is closed without a code or the code is wrong, accessibility is not asked for again when it is already on.
- Botysław over the game says only help for the current overlay step, appears semi-transparent with a pop-up animation, does not repeat lines until a pool is used up, and greets only at app start after the supporters screen.
- Results screen has a "Wróć" button at the bottom; "Zatrzymaj nakładkę" stays on Options and is greyed out when no overlay runs.
- Setup clips play at 1.5× instead of 4×; the app is locked to portrait.
- Admin mode needs exactly five taps on the Help title twice, is cleared at every app start, and offers "Wyczyść aplikację, zresetuj samouczek i rozpocznij jako członek".
- Demo mode is hidden: entering the pairing code `demo` in "Połącz z Discordem" starts it (for Google Play review). Nothing is sent to the server or Discord; "Odłącz od Discorda" ends it.

## 1.7.7 (74) — Google Play (2026-11-30)

- Detect stalled pet and mount inventories even when the last row animates, and request manual input when the gesture-based estimate diverges substantially from the observed count.
- Fetch the latest supporters list before showing the thank-you screen, using the local copy when the server is unavailable.

## 1.7.6 (73) — Google Play (2026-11-28, skill rarity colours in the profile editor)

- The skill pickers in the manual profile editor show each skill's rarity with a coloured dot, like the fairy picker: ⚪ common, 🟢 rare, 🔵 epic, 🟡 legendary, 🔴 ultimate, 🟣 mythic (three skills per rarity, per forgemaster.pro). Selection and saved data are unchanged.

## 1.7.5 (72) — Google Play (2026-11-27)

- Profiles remain scannable with empty equipment slots. A confirmed empty weapon slot skips the weapon detail screen and keeps the displayed damage and health.
- Resume clan scans with private, saved profile crops and bonus snippets available for manual review.
- Retry uncertain nicknames with several contrasts, then ask for confirmation if the identity is still unclear.
- Report validation identifies the rejected player and field and opens the correct editor. Unambiguous legacy profiles retain the roster spelling.

## 1.7.4 (71) — Google Play (2026-11-26)

- Counter confirmation shows the game notation, such as 24.4k or 1.25m, while saving the full numeric value.

## 1.7.3 (70) — Google Play (2026-11-26)

- Retry waits up to ten seconds for the Forge Master home screen and resumes as soon as it is recognized. Confirmed setup fields are retained.
- Manual profile review shows multiple bonus-list crops and identifies fairies by color and effect. Clan reports require complete profiles before upload.

## 1.7.2 (69) — Google Play (2026-11-22, game crops in the manual profile editor)

- **Manual fill-in shows what the game showed.** When a profile field is not read and the player fills it in by hand, the editor now shows a small crop of the scanned game screen above each field: nick, damage and health (header), fairy, weapon (the weapon detail tooltip when it was read, else the weapon slot), bonuses, each skill, pets and mount. The player no longer has to minimise the overlay and switch to the game to look it up. In compact mode a crop is shown with the fields it belongs to; fields marked invalid show their crop too. Used in battle setup, 1v1, the war list and clan scans (the "external" side).
- Crops are kept in memory only (scaled to at most 480 px wide), replaced on the next profile read, and never saved, logged or sent.

## 1.7.1 (68) — Google Play (2026-11-22, war list stuck on "Brak nowej klatki", manual profile kept)

- **War list stuck on one profile (SirMaxeN log 2026-11-21, H8fakeBongers):** while the fairy detail was read the game stopped rendering (a static screen; with single-app sharing the captured app renders only when it changes), so every read waited 3 s and failed with "Brak nowej klatki". Every resume failed the same way, and closing the profile after a manual fill-in failed too. War flow and profile reads now ask for a *settled* frame: a new image when the screen changes, otherwise, after the 3 s timeout, the latest image (the screen did not change, so it is what is shown). The resource scan keeps strict fresh frames.
- **A complete profile is no longer overwritten by a failed retry.** The manual H8fakeBongers profile saved at 23:04 was replaced by the next failed read at 23:05, so the app asked for it again and again. A complete profile of the same player with unchanged power (from this run, within the reuse window) is now kept and the failed read is only logged (`kept-complete`).

## 1.7.0 (67) — Google Play (2026-11-20, any game theme in battle setup and clan lists, battle setup diagnostics)

- **Game themes change window colours.** PiasekHIT's profile screenshot (2026-11-20) shows a white player card on a green screen where every earlier capture had the dark slate card. Field detection looked only for the dark card, so step 2 (profile fields) proposed nothing. Windows are now found by their icons and shape, not by a fixed colour:
  - **Profile card** (battle setup, 1v1, war list and clan ranking member profiles): when the dark card and the home-screen "i" are not found, the equipment rows (5 slots above the weapon row) locate the weapon slot, and the card is the flat area of any colour around it. It must enclose the slot, be centred, taller than wide and keep a margin on every side. On PiasekHIT's screenshot: profile recognized, weapon, skills, pets, mount, fairy, header and bonuses fields in place.
  - **Weapon tooltip:** a flat, compact, centred box of any colour.
  - **Clan member list:** rows are still anchored on the closed avatar frames; the card colour is now read from each row (most common colour right of the avatar) instead of the fixed gray/blue, so recoloured cards are still found (test with the real roster captures recoloured; the old code lost rows there).
  - All private fixtures still pass (own, opponent and skin profiles, home, weapon tooltip, roster captures), plus synthetic cards and tooltips in white, cream, dark blue, light blue and dark red.

- **Battle field setup log (`files/logs/battle-setup.jsonl`, no screenshots):** start (side, steps, resume), every field proposal (key, found or not, reason, box, frame size, detected layout: profile card or weapon panel and found regions), what the player confirmed and whether the frame was changed, the profile-field proposals and changes, done or the failure message. Sent to the bot right after the setup finishes or fails. Reason: PiasekHIT (Xiaomi MI 9, 1080×2340, 1.6.9) got no automatic fields on 2026-11-20 and nothing on the server showed why.

## 1.6.9 (66) — Google Play (2026-11-20, logs on the server, damage misread fix, clean scan)

- **App logs uploaded to the bot (`POST /mobile/logs`):** after every resource scan, war list, ranking or clan-tech run (finished or failed) and on returning to the home or battle screen (at most every 30 s), the app sends what is new in its text logs: `Android/data/…/files/logs` (resource scan, war/ranking events, quick skills, crop readings), `files/profiles` (read profiles) and small text diagnostics in the cache. Growing `*.jsonl` logs send only new complete lines; `*.json`/`*.txt` snapshots are sent again when they change. Never images. Only when paired, never in DEMO. No USB cable needed to diagnose a scan.
- **Clan ranking 2026-11-20 fix (found in the server data):** 18 of our profiles read on 2026-11-18 from the war-day view had the player's power as total damage (e.g. oliwiusz 927m instead of 23.4m, GumowyPrzetyk 174b instead of 43.5m): OCR placed the power between "Łączne" and "obrażenia". Being reused for 30 days with unchanged power, they put those players at the top of the ranking. The header parser now takes the value written before "Łączne"; a profile whose damage or health is half of the power or more is kept only as a draft to check, saved profiles like that are rescanned, and shared copies like that are ignored (the bot also refuses and deletes them).
- **Enemy profiles too:** 67 enemy profiles read on 2026-11-17/18 had the same error, so this week's war list simulation was also affected. The parser now also handles the OCR noise seen there before the power ("N 824m", "&337m", "-2b") and the "Łaączne" typo. Run over all 307 profile headers stored on the server: 0 implausible results (3 headers were empty). Every profile reader (1v1, war list, brawl, clan ranking, recording) uses this one parser, so the fix covers them all.
- **Clean scan:** the war list and clan ranking panels have a new button, "Czysty skan", that reads every profile again and ignores saved and shared profiles from before the scan started. They stay stored (nothing is deleted), and the normal "update only changes" scan works as before.
- The bot stores them as files per player (`data/diagnostics/devices/`) and mirrors the kept clan-ranking scans and shared profiles (`data/diagnostics/server/`); `npm run diagnostics:pull` downloads everything.

## 1.6.8 (65) — Google Play (2026-11-16, full credits once)

- **Full credits once:** the thank-you intro runs 3x longer (scroll, pauses) on the first start, after an app update and when the people on the list change (added, removed or renamed; order does not matter). Afterwards it is quick again. Skipping it with a tap or Back also marks it as seen. A new list downloaded in the background counts from the next start.

## 1.6.7 (64) — AUTO Test (2026-11-16, thank-you intro)

- **Supporters intro at app start:** "Dziękuję za wsparcie ❤" with the supporters' names as colored chips (one column for a handful, up to four as the list grows), a slow automatic scroll through the whole list (110 dp/s, at most 9 s), then a fade to the home screen. A tap anywhere or Back skips it; shown once per start, not after rotation or returning to the home screen. With system animations off it is a still screen that closes after 3 s.
- The list comes from the bot (`GET /mobile/supporters`, public, from `config/supporters.json`; update it with `npm run supporters` in the bot repo). The app shows the last downloaded copy at once (built-in list on the first start) and refreshes it in the background for the next start; DEMO mode does not connect.

## 1.6.6 (63) — Google Play (2026-11-16, egg count from forge2.mp4, mounts stuck at the list end)

- **Recording (Play 1.6.0, automatic scan):** the app showed 359 pets/eggs (356 without the 3 base ones), the friend counted 315. Tracking the list frame by frame in the 57 fps video gives 59.7 rows of travel, i.e. 64 rows = 319 items (316 without the base ones). The app was ~8 rows too high.
- **Replay of those 729 frames through the current analyzer:** the image alone gives 150–309 depending on the capture rate (it loses or doubles rows on identical eggs). 1.6.5 with finger + still frames gave 345: the row accumulator keeps every row the image ever reached, so an image that ran ahead and slipped back was counted twice once the finger correction was added.
- **Count from the last rest frame:** with finger marks the result (and the live count) is now read from the still frame of the latest rest at its corrected position: rows above it are full, the frame gives the partial last row.
- **Press slop from the still frames:** the finger slop per press is measured from the grid phase itself (finger travel minus grid shift, wrapped to ±half a row), not from image stretches that may all be wrong.
- **Exact sampled row height:** the recorder picks the sample scale so one row is a whole number of sampled pixels (it was 29.6 rounded to 30, which shifted the grid phase ~1.5 px per stretch and row numbers by almost a row over 60 rows).
- Stretches pushed against the end keep the image travel, now snapped to the still-frame grid phase.
- **Mounts stuck at the end (server diagnostics, two Play 1.6.5 scans of the same player):** mounts read 211 and 336 while the image saw 91 both times. The list ended inside the third stretch, the end was not detected and 7–16 further strokes moved nothing (clear image, 0 px); the finger counted ~3.6 rows for each. A clear image that sees under 20% of the finger travel now marks the stretch as stuck (no finger evidence), and clear stretches keep the image's whole rows in the still-frame mode (only the fraction snaps to the grid).
- **Slop fitted to all stretches at once:** the diagnostics show ~0.25 row slop per press and two presses per stretch, more than the half row one stretch can resolve; the slop is now the single value whose predicted grid shift agrees with most still frames.
- Replay result after the fix: **319** at every capture rate (1–4× frame skipping) with an exact or 0.3-row-biased finger; with the last stretch marked as pushing against the end, 319 at realistic rates (0.3–0.5 row per frame).

## 1.6.5 (62) — AUTO Test (2026-11-16, fast mode: still-frame grid phase, live count, hammers font)

- **Log 1.6.4:** pets 380 = image 290 (lost 18 rows, two stretches even ran backwards) + finger +18 rows; hammers still prompted (9807 in 8/9 frames) because the game font gave no vote.
- **Fast mode for lists:** on every still frame the app measures where the gaps between rows fall (grid phase, centre of the bright band). The finger gives the whole rows of a stretch, the phase gives its exact fraction, so the count no longer depends on following each moving frame. Used when at least half of the stretches have a phase; else the finger alone. Synthetic list with the finger 0.3 row off on every stretch: same count as an exact finger.
- **Live count = final count:** the number shown while scrolling now includes the same finger/still-frame correction.
- **Hammers font:** the hammer icon touching "9307" was cut as the first glyph and the strict read gave nothing. A leading glyph that resembles no digit (best error > 0.40) is skipped; on the saved crop the font now reads 9307 (OCR wobble 9307/9807 is settled by the font).
- The `inventory` log shows `postoje N rz. -> correction` next to the finger and image.

## 1.6.4 (61) — AUTO Test (2026-11-16, finger marks on still frames, hammers 9307/9807)

- **Log 1.6.3 (recording 16:30):** pets 387 (finger) vs 372 (image) vs 380 true; 1.6.2 at the slower speed gave 380. Two of ten stretches were not whole rows: the rest frame could still be moving.
- **Finger marks only on a still frame:** a mark is measured on the first frame identical to the one before it (list stopped); none within 500 ms drops the mark (its stretch joins the next). Rest before the check 150 ms (was 90).
- **Every stretch logged:** `finger` in the `inventory` event lists finger/image rows per stretch ("~" ambiguous, "|" end, "+n" presses) and skipped rests.
- **Hammers 9307 vs 9807 (30 s + prompt):** with six or more frames, a value read in every frame wins over an alternative seen in up to two thirds of them (3 read as 8). Three frames still need agreement.

## 1.6.3 (60) — AUTO Test (2026-11-16, faster start and list scroll, no second trip to accessibility settings)

- **Accessibility already on:** turning the service on from the home screen did not record the scan disclosure, so the first resource scan showed it and then opened accessibility settings again. When the service is already enabled the disclosure now says so and "Zgadzam się — skanuj" starts the scan directly.
- **No whole-screen recognition on a normal start or tab tap (~2 s each):** a scan starts at once from the hammers screen; tabs (skills, pets, tech) are trusted. The screen is recognised only after a failed/stopped scan (the next start, i.e. "Kontynuuj"), right after our prompt, or when a counter reads empty (existing recovery).
- **Faster list scroll (pets, mounts):** up to 0.45 row per captured frame (was 0.28), minimum pass 400 ms (was 600). The finger odometer keeps the whole rows; very slow capture (passes over 2.5 s, < ~6 fps) still stops. Log 1.6.2: pets 383 = finger 69.01 rows vs image 69.35, slop 3.8 px, ~15 fps, 27 s.
- **Finger-confirmed lists are no longer "niska pewność":** when finger and image agree on every stretch, fast motion over identical rows is not flagged as an estimate.

## 1.6.2 (59) — AUTO Test (2026-11-16, finger odometer for eggs, scan diagnostics)

- **Eggs counted from the finger too:** the automatic scroll now holds the finger still ~90 ms after each pass and records finger travel at that rest frame. Image matching keeps the exact row phase; on stretches where it matched identical rows (eggs), the whole-row count comes from the finger (ratio and press "slop" learned from distinct rows such as pets). A disagreement gives an estimate ("≈ ESTYMACJA z ruchu palca"), never a prompt. Pushes against the list end are ignored.
- **Scan diagnostics on our server:** after each automatic scan the app sends the scan log (step timings, counter readings per frame, list counts: image vs finger, frames, gaps, row size; no images) to `POST /mobile/diagnostics`. The bot keeps the last three per player; `npm run diagnostics [name]` on the server writes them to `data/diagnostics/`.
- Test: synthetic list of 101 identical rows counted exactly at 0.28 and 0.44 row per frame; at 0.6 row per frame (image alone: 20) the finger recovers 495–505.

## 1.6.1 (58) — Google Play AAB (2026-11-16, fewer number prompts, "k"/"m" fix, clan tag, compact prompt)

- **"m"/"M" (millions):** OCR misreads of the suffix right after a number ("1.25rn", "1.2IVI", "1.2MI", "16.2|<", "16.2kl") are repaired before parsing; plain numbers made of an "m"/"b" abbreviation's digits plus up to two more (the wide m split into two glyphs) lose to the abbreviation.
- **Clan tag:** a clan name always ends with [TAG]; a lost opening bracket ("PolskaMoc PL J", "PolskaMoc PL]", "PolskaMocPL]", "PolskaMoc PL") is now read as "PolskaMoc[PL]".

- **"k" read as a digit:** learning from a confirmed number split "16.2k" into 1·6·2·k and could store the k as a 0, after which the game font read 16.2k as 1620 (and shared that sample). Now: no learning from abbreviated labels; learned/shared digit samples must look like their digit to the bundled font (`GameDigitFont.plausible`, 0/54 genuine samples rejected), which also neutralises samples already poisoned; plain numbers made of an abbreviation's digits plus one ("1620"/"162" beside "16.2k") are treated as the same label misread, so the abbreviation wins without a prompt.
- **Noise and wobble (log: hammers 0 / 8951 / 8950 in all 9 frames):** a lone digit next to a 3+ digit number is dropped; two values that only ever appear together are an OCR wobble the game font may settle.
- **Compact prompt:** ~330 dp wide, no dimming, placed at the edge away from the field being read, with the field's crop shown in the prompt and a small "Podejrzyj" button.
- **Diagnostics:** the scan log records per-frame readings and font votes; prompted crops are kept in `files/logs/resource-crops` (last 40).

## 1.6.0 (57) — Google Play (2026-11-16, resource scan robustness)

- **Tab not switched after a number prompt (after tickets, before shells):** our prompt takes focus from the game; the next tab tap came within milliseconds and the game (Unity) dropped it, then the next counter was read on the wrong screen. Navigation now waits ~0.7 s and for the game to be in front after any prompt, and tab taps (skills/pets/tech) — or any tap shortly after a prompt — are checked on one fresh frame; a clearly different screen starts the existing recovery that taps again.
- **Fewer "choose the number" prompts:** a value present in every frame that read anything (and alternatives in at most one frame) is accepted; the game-font reader settles with 2 of 3 frames; consistent abbreviations ("≈ 9,88k" vs 9 876) no longer count as conflicts.
- **More data instead of asking:** when frames disagree, up to two more bursts of three fresh frames are taken and all frames (up to 9) are judged together (clear majority ≥ 60 %, rare slips allowed); real ties and two readers that disagree still ask.
- **Resource scan log:** `files/logs/resource-scan.jsonl` records steps, readings, prompts and destination checks for diagnosis.

## 1.5.1 (48) — AUTO Test (clan race, clan research, extra resources)

Fifth test build (2026-11-09):
- **Section headers decide where icons may match.** One OCR pass per page finds the centred section headers in the tree area ("Wojna klanów", "Klanowe mikstury techniczne", "Moc", …; tabs, the top bar and the "Bonusy Wzniesienia" bubble are ignored). A node belongs to the nearest header above it (or the section carried from the previous page); the 16 war icons match only inside "Wojna klanów" and the 2 potion icons only inside "Klanowe mikstury techniczne", so a look-alike icon in another section is never tapped.

Fourth test build (2026-11-09):
- **Badania klanu: no manual icon picking any more.** "Konfiguracja" works like the war-list setup: the route buttons are proposed and confirmed, the 18 tracked research icons are found automatically (no taps on other nodes), the shared research info window is proposed once for confirmation, and the result says "Znaleziono X/18" with the missing names. The thumbnail grid (too tall, its save button was off-screen) is removed. A tracked icon already read is re-read only for a clearly better match (checked on a real phone frame: the 13 "Moc" nodes are detected and none is mistaken for a tracked icon).

Third test build (icons from the player, 2026-11-09):
- **Default research set:** the 16 war-point nodes of "Wojna klanów" and the 2 green-potion nodes of "Klanowe mikstury techniczne" are tracked out of the box (`ClanTechPresets`: icon fingerprints generated from the player's screenshots by `ClanTechPresetsTest`; the screenshots stay in ignored `.local/`). The scan taps only these; "Konfiguracja" replaces the set. Verified at 1.0/0.8/0.64 scale and with blue↔green discs swapped (maxed nodes); damage/health and reward nodes are never tapped.
- Maxed nodes ("Maks." instead of "x/y") are read and sent as `maxed`; the bot shows them as "Maks.".
- "Bot skanuje" sits at the very top-left (also over the cut-out strip) and jumps to the right corner while a field under it is read; coin proposals ignore the player's power (yellow swords on the left).

Second test build (feedback 2026-11-09):
- **Badania klanu = configuration first, then scan.** Configuration scrolls the clan research tree without tapping nodes, collects every icon and shows a grid of thumbnails to tick the research to track. Scans then tap only the tracked icons, matched by an icon fingerprint that ignores the disc colour (blue in progress / green maxed); Day 1–6 icons are told apart by a global most-certain-first assignment (tested on the user's screenshot at 0.85× scale). New menu icon `menu_research`.
- **Setup proposes the new counters automatically:** gems (pink), coins (crown, home), shells (left pill on pets), red/green vials (left pills on the tech tree) — `TopCounters`, tested on the user's screenshots.
- **"Bot skanuje" indicator** moved to the top centre (it covered the gems/coins counters in the top-right corner).
- **Accessibility prompt** no longer appears when the service is enabled but still binding after an update/app start: the app waits up to 3 s; if Android did not start it, it says so instead of asking to enable it again.
- **Manual counter choice teaches immediately:** the chosen number trains the game-font digits of that crop and is shared through `/mobile/learning` right away; the same set of OCR readings is resolved from the remembered choice next time.

- **Extra resources in the automatic scan (optional, never scored):** coins and gems on the home screen, shells on the pets tab, red and green vials on the tech tree tab (new route step "Otwórz drzewo technologii"). Configure them once via "Konfiguracja"/"Ustaw od początku" (new fields on the home, pets and tabs screens plus a new "Drzewo technologii" screen). Not configured → skipped; the scan works as before. Sent to the bot as `coins`, `gems`, `shells`, `red_vials`, `green_vials`; empty in the review = skipped.
- **New main menu "Badania klanu":** opens the clan research tree by the war-list route, taps every node (blue/green disc with "x/10"), reads its name, level and current bonus from the info window, scrolls to the end and sends everything to `/mobile/clan-tech` (`/report clan-tech`, donation race bonus). First run asks for the same buttons as the war list; frames go to `files/logs/clan-tech/`.
- **War list tech hint:** rivals nobody beats (best chance < 50%) get, at the top of the list, how many Clan War Damage / Health / both levels (+100% per level, max 100) our best three attackers would need, with the cost (492 green potions or 246 gems per level, forgemaster.pro game 2.11) and how many defeats are missing for the 45-defeat reset.

## 1.5.0 (47) — Google Play

Fixes from the 2026-11-08 Sunday scan (logs: 3 auto-retries for one rival, "Zapis został zablokowany" for management):
- Management (and the server owner) uploading over an existing Sunday list now gets the four-option update dialog: the bot checks the role on every list upload, not only on a confirmed overwrite; the app also opens the dialog when the pre-scan status already confirmed management.
- A profile that still cannot be read in the last automatic retry round opens the profile editor while the player's profile is open in the game ("Wróć do gry" skips it as before).
- An unreadable clan-list card at the report step opens the manual entry dialog right away (plus an "Uzupełnij ręcznie" button) instead of only "Kontynuuj".
- After a saved war list or clan ranking the panel offers "↩ Wróć do aplikacji".
- Back (and "‹ Wróć") from Options opened in the main menu returns to the main menu instead of the resource screen.

Groundwork for the iOS version (no behaviour change):
- New Kotlin Multiplatform module `:shared` holds the platform-independent scan and battle logic (screen detection, game font, OCR consensus, scroll counting, scan steps, battle model and engine). The Android app uses it exactly as before.
- Game number parser no longer uses BigDecimal; a parity test pins it to the previous implementation on 300k random inputs.
- Verified: unit tests and lint three times from scratch (524 tests, 0 failures); the 1.4.9 and 1.5.0 bundles contain the same classes and method signatures apart from the intended changes.

## 1.4.9 (46) — Google Play

Regression fixes from reviewing 1.4.8:
- A dragged resource panel position is used only while idle; the running scan, validation and return-home panels stay at their fixed spot so the panel cannot cover automated tap targets.
- Retrying a failed war-list upload keeps its mode (preview only / update with or without ping) instead of falling back to a plain upload.

## 1.4.8 (45) — Google Play

- "Przeskanuj listę od góry" after a roster failure now clears the stale saved member list (profiles stay) before reading it again, instead of re-hitting the same identity mismatch.
- The stale-roster message says it directly: "Zapis listy klanu jest nieaktualny — czytam ją od nowa." (no longer suggests a problem with the current view).
- The resource-scan panel over the game can be dragged by its "⠿" header while idle; a running scan keeps it fixed for the touch shield.

## 1.4.7 (44) — Google Play / AUTO Test 87 (1.4.6 was built but never uploaded)

- A war-list or ranking run left for more than 2 hours (e.g. overnight) is not resumed: members' powers changed, so the saved roster did not match the screen and the scan stopped with "Nie udało się potwierdzić tożsamości na bieżącym widoku" (2026-11-08, 1.4.5). Saved profiles are kept; the member list is read anew.
- Top of the clan member list is recognised with 6% tolerance (changing "X godz. temu", avatars, highlight) instead of 2%, so the scan no longer rewinds up to eight times when it is already at the top. The end-of-list check stays strict.
- Clan membership changes (someone left, joined or was swapped): on resume a changed member count re-reads that side's list, and a list that no longer matches the screen is rebuilt once from the top instead of stopping. Saved profiles of remaining members are kept; Discord ranking and list always reflect the latest read.
- Management list update asks "Zaktualizuj i pinguj / Zaktualizuj / Nie aktualizuj": the silent option replaces the list without the @everyone notice (bot update required).
- When the Sunday list already exists, management chooses from four options: update with @everyone, update without ping, "Tylko podgląd" (refresh the preview with the real enemy tech; the official list stays and can later be promoted on Discord), or keep it.
- Hints point to the new bot commands: official list `/report war-list` (Sunday only), previews `/report war-list-preview`, game chat copy `/copy war-list`.

## 1.4.5 (42) — Google Play / AUTO Test 85

- Skill icons are recognised without opening the window again. Cause found on real scan captures (Sunday 2026-11-08): the fixed slot box shifts a few pixels between profiles, so 16×16 thumbnails of the same skill were 25–80 apart while different skills were 35+, and nothing ever matched; the conflict rule also erased what was learned.
- New icon fingerprint: tight box around the round artwork, 40×40, compared with the best offset within ±4 px. On 27 captured icons: 23 recognised, 0 wrong, 4 left to the detail window. A doubtful icon is no longer erased, only not stored.
- War scan: a short bonus list that fits the box (≤6 bonuses, cannot scroll) is accepted as complete. Before, the war scan failed such profiles ("Nie potwierdzono końca listy bonusów") and repeated the whole roster walk three times (SroczkinssPL, 2026-11-08). Longer unmoved lists now ask "Widzę całą listę / Popraw pole" instead of failing.
- "Poz. N" under skill icons: the crop is centred on the real icon and placed on the white text row (ascension stars move it up); a digit cut by the crop edge is refused instead of read as "1". On 2026-11-08 captures: 39 read, 0 wrong (before: two-digit levels such as "Poz. 14" were read as 1).
- Skill ascension stars (1–3, one level for all skills) are counted under the skill icons and stored as `skillAscension`; the battle engine multiplies skill damage and healing by ×50 / ×2500 / ×125 000 (AscensionConfigsLibrary Skills, game data 2026-10-08). Counted only when all three skill slots agree.
- War simulations (war list and clan ranking) use 120 s war battles (GuildWarBattleMatchTimerSeconds) instead of the 60 s arena default; cached pair results are recomputed.
- Management (roles from /setup → Role zarządu, or administrators) can redo the Sunday war list: the start screen keeps the button, and at the end the app asks "Zaktualizować listę wojenną?" before replacing it (bot update required).
- Clan tag with the closing bracket read as "J" ("PolskaMoc(PLJ", "LeChauvin(HEXAJ") becomes "[PL]" / "[HEXA]" instead of "[PLJ]".
- Shared reading knowledge: learned skill icons and game-font digits are synced with the bot server (`/mobile/learning`) at start and after scans; every phone downloads what others learned, so updates and new installs start trained. Up to 12 icons per skill (four star artworks) and 40 samples per digit; only icons that differ from the known ones are uploaded.
- Profile backup: complete profiles are also saved on the bot server per Discord server (`/mobile/profiles`); before opening members of a roster page, the app fetches profiles it has nothing for (same clan, nickname, power ±0.6%).
- Profiles with unchanged power are reused for 30 days instead of 7 (seasons can change rules, so not forever).
- Single fight (1 na 1) scans use the same first-frame reads as clan scans: skills and "Poz. N" without opening windows, ascension stars, pets and mount pre-filled for review.
- The one-image skill read log (`quick-skills.jsonl`) is written in the store build too, to `Android/data/<package>/files/logs`.

## 1.4.4 (41) — Google Play / AUTO Test 84 (code 40 was already used by an earlier 1.4.3 upload)

- Rival war bonus: read in three contrast variants; "°/o" accepted as "%"; when exactly two percentages are in the window they are taken in game order (damage, health) even if OCR garbles a label. A failure now shows the text that was read.
- Options show the app version.
- The war/ranking event log is also written to `Android/data/<package>/files/logs`, readable over USB from the store build.
- If the rival bonus still cannot be read, a window asks for the two numbers (with or without "%").

- Setup only configures: after the battle/war field setup the app returns to the game's home screen and stops ("Konfiguracja zakończona"); it no longer scans the character automatically.
- Clan tech is read only by "Odczyt listy wojennej"; approving a character scan no longer starts a tech read.
- Every saved war/ranking profile is also written as readable JSON to `Android/data/<package>/files/profiles` (one file per member), so scans can be recovered over USB even from the store build. Profiles saved before this version are exported once on first start.

## 1.4.2 (39) — Google Play hotfix / AUTO Test 82

- Rival war bonus: a rival without tech shows "0% Obrażenia i 0% Zdrowie" (no plus sign), which stopped Sunday step 6 with "Nie odczytano obu nazwanych bonusów rywala". Zeros, unsigned values and an OCR "O%" are accepted.

## 1.4.1 (38) — Google Play hotfix

- The app opens on the main menu again (1.4.0 Play started on the resource screen).
- Resource scan: the red unread-chat badge on the game's home screen was mistaken for a close X, so the scan stopped with "Nie rozpoznaję głównego ekranu". The badge zone is ignored; private screenshot regression added.
- One-time reset of screen fields saved by 1.3.x (scan calibrations, navigation, read checkpoints) on the first start after the update. Discord pairing, drafts and learned reading data are kept. The AUTO Test build is not affected.

## 1.4.0 (37) — Google Play Alpha / AUTO Test 80

- Clan war tools from AUTO Tests 70–79 ship in the full version: "Odczyt listy wojennej" (unique opponent per player, short Discord report), "Odczyt rankingu klanu" (round-robin, all players), incremental rescans, pause/resume, game-font digits and learned skill icons.
- Start screen shows when the war list and clan ranking were last updated on Discord (/report) before any scan.
- Confirmation before a scan: ranking is only a data update (~30 min) and results are already on Discord; the war list takes ~1 hour and on Sunday can be created only once. A Sunday list that already exists blocks a new one.
- The final war-list panel no longer shows the confusing "Wróć do aplikacji i wznów braki"; "Doczytaj brakujące profile (N)" appears only when profiles are actually missing, and a locked Sunday list offers no recompute.

## AUTO Test 79 (1.3.1-auto-test, unreleased)

- Fix Test 78 regression "Nie można bezpiecznie otworzyć obszaru gestu": a hidden panel still occupied the gesture corridor. When the panel does not fit beside the target it first becomes slim (no banner and recovery buttons; step, status, Pause and STOP stay); only if that is not enough it collapses to icons and expands again at the next step.
- Smaller overlay typography and controls in the shared style (titles 15 sp, text and buttons 12 sp, 40 dp buttons, 36 dp panel header), so panels cover less of the game.

## AUTO Test 78 (1.3.1-auto-test, unreleased)

- The war/ranking panel never collapses to icons by itself: when it cannot sit beside a target it is hidden for that action and shown again at the next step.
- Compact icon bar width counts every visible icon (expand, pause, boundary, close), so the close X is no longer clipped.
- Upside-down nicknames: "euepz" on the profile matches roster name "zdana" (the only missing profile, 5 failed attempts).
- Clan tag read without its opening bracket ("PolskaMOC_PL_J") is shown as "PolskaMOC[PL]".
- Ranking and war-list uploads log their result (ok/error) to the private event log.
- Skill icon memory: entries learned before aligned icon boxes are removed once; unidentified icon crops are kept (last 40, debug only) to build a reliable matcher from real data.

## AUTO Test 77 (1.3.1-auto-test, unreleased)

- Pause / resume for long clan scans: pause cancels taps, keeps screen sharing and saved progress, and lets the user leave the game; resume re-detects the screen and continues from the checkpoint.
- Skill detail window: the "Poz. N" label on the icon is read with the game font and decides the level when OCR has nothing or agrees (the 3× failed Błyskawica "Poz. 18" case). OCR-settled levels teach the font.
- Resource counters: a value confirmed by the user teaches the font the digits of that counter's last crop (e.g. hammers).
- Skill icon learning: the same freshly detected icon box is used for learning and for the one-image read; an icon that matches another skill's learned icon (Morale vs Higher Morale mislabel) is not stored and the conflicting entries are removed. Diagnostics show the nearest learned icons.
- Fairy window: wait for the opening animation and tap once more before treating the fairy as missing (Ultralegion stop).

## AUTO Test 76 (1.3.1-auto-test, unreleased)

- Game-font reader extended to resource counters (counter mode: rightmost digit run, leading resource icon skipped). Private fixtures: anvil hammer counter 9383 read correctly in 3/3 screenshots; "Poz." labels 25/27 correct, 0 wrong. Templates now cover digits 0–9.
- Resource counters: the font is a per-frame vote that settles unstable OCR (e.g. 3/5/8 disagreement) only when all three frames give the same value and that value is also an OCR candidate. It never overrides stable OCR. Three agreeing OCR frames teach the font new digits.

## AUTO Test 75 (1.3.1-auto-test, unreleased)

- Game-font digit reader for "Poz. N" labels: templates cut from real 1080×2340 screenshots (14/18 correct, 0 wrong in leave-one-out on private fixtures) plus digits learned from labels confirmed by two agreeing OCR passes. It is a second vote: one OCR pass that agrees with it is enough, and it never overrides contradicting OCR.
- One-image skill reads fall back to learned skill artwork when the wiki template is not decisive; fairy level can be confirmed by the font reading when it agrees with OCR candidates and the progression.
- Private quick-skill diagnostics (cache/quick-skills.jsonl): icon error/margin, OCR votes and font reading per slot.

## AUTO Test 74 (1.3.1-auto-test, unreleased)

- One "Odczyt listy wojennej" button replaces the power-only list, list test and full-profile test buttons. Sunday: rival bonuses are scanned and the list is saved once. Other days: the rival gets our clan's bonuses, the read is repeatable and the list disappears with the weekly reset.
- "Odczyt rankingu klanu" is a regular button; overlay titles follow the new names.
- Missing profiles are revisited automatically (up to 3 rounds) before simulations; power is only the last resort.
- Nickname check tolerates OCR spacing and confusable characters (0/o, 1/l/i, 5/s, one edit for 5+ letters) after the avatar match.
- Clan tags read as "(_PL_J" or "[_PL_]" are shown as "[PL]".

## AUTO Test 73 (1.3.1-auto-test, unreleased)

- Shared overlay button rows (ScannerAppearance.actionRow/rowItem): no baseline alignment, equal heights and a fixed gap, so a two-line label no longer pushes its neighbour down. Applied to war/ranking, battle, automatic resource scan and the field selector; the battle overlay's remaining platform buttons use the shared overlay style.

## AUTO Test 72 (1.3.1-auto-test, unreleased)

- Ignore transient SystemUI FrameLayout windows (heads-up notifications, status-bar chips) in the foreground check; they stopped scans every few minutes although the game kept focus. SystemUI dialogs, permission screens and other apps still stop the scan.
- Show the real gesture-arming error instead of a generic "turn accessibility back on" message.
- Overlay buttons have their own vertical spacing; ranking/full-profile panels show their own title and no "step 7/6" counter.

## AUTO Test 71 (1.3.1-auto-test, unreleased)

- Calculate Mira's critical-damage reduction from its per-step coefficient and the scanned skill-cooldown bonus (whole -4% steps, 70% pool cap). The Mira window never shows a current bonus.
- Simulate Tira under the season 2026-11 rules (damage per health, already part of displayed damage) instead of rejecting every pair.
- Accept an unambiguous single fairy-level suggestion automatically; 3/5/8 still need agreement with the progression calculation.
- Incremental full scans: reuse a profile for 7 days while nickname and roster power match (±0.6%). "New scan" keeps profiles; deleting them is a separate confirmed action.
- New Ranking klanu mode: scan or reuse our clan, round-robin simulations without war bonuses, upload to /report clan-ranking.
- One visual system for all screens and overlays (ScannerAppearance): single accent, panel background, step palette, overlay buttons and hands-off warning.
- Private foreground-loss diagnostics (window owner/class) in cache/foreground-loss.txt.

## 1.2.10 (34)

- Restore the normal saved-coordinate route without screen classification before or after each navigation tap. Retain foreground, gesture-session, geometry, touch-shield and STOP checks.
- Publish the step before tapping, yield one UI frame for its label, and wait for the gesture callback plus a fixed settling gap before advancing. Closing waits 600 ms; opening research waits 450 ms, mounts 400 ms and tabs 320 ms.
- Reserve screen-aware recovery for two consecutive complete numeric OCR bursts with zero usable candidates. Valid zeroes, ambiguous digits, incomplete captures and list-count failures do not start navigation recovery.
- Preserve accepted resources, permit at most one failed-field retry after restoring a different recognized screen, and clear only that counter pair's cached values. Correct or unknown screen identity opens the existing read-resolution prompt instead of starting a navigation loop.
- Add direct saved-route tests and an integration test proving close-state publication, gesture completion, settling, duplicate-callback handling and STOP ordering before research opens.

## 1.2.9 (33)

- Reconcile the current recognized screen before every navigation action. An already-reached destination completes after settling without another tap; a wrong known window is restored before any saved coordinate is used.
- Inspect the latest rendered image rather than discarding an already-rendered destination while waiting for another frame. Numeric OCR retains its independent three-frame requirement.
- Run structural navigation classification on a background worker, reuse one analysis for a recovery X, and discard results from cancelled or superseded observations.
- Allow a bounded late-transition settling grace while retaining one recovery route, source checks and a global navigation deadline.
- Keep valid navigation calibration after a transition failure instead of forcing the user to remark a button that already worked.
- Add the actual failed-close HOME screenshot as a private regression and cover already-closed windows, wrong source states, late captures and cancellation.

## 1.2.8 (32)

- Propose full mount and pets/eggs scroll viewports from modal/header/footer/equipment controls, including empty space for short inventories. Both proposals always require user confirmation or redrawing.
- Fit approved viewport grids strictly inside those bounds and retain the empty lower viewport instead of shrinking to the currently visible items. Manual redraws retain their existing loose-grid fitting.
- Verify that each runtime navigation reaches a stable expected screen before another step runs; closing transitions receive a longer settle interval.
- Restore a known wrong screen through one bounded navigation route after a missed transition. Recovery closes only recognized windows using a freshly detected X and may retry a missed button only from a recognized state.
- Stop on unknown screens, capture stalls, unsuccessful recovery or the global navigation deadline. No recovery action purchases, summons, merges or forges resources.
- Add automated regressions for short inventories, full viewport proposals, slow transitions, missed taps, wrong windows, cancellation and recovery limits.

## 1.2.7 (31)

- Prefetch one fresh numeric source frame while OCR processes the previous one, retaining three independent source votes and all contrast checks. Cancellation affects only the owning screenshot request and releases late images.
- Reuse the running overlay window, STOP controls and stable layout across step changes; move it only when a protected field requires another position.
- Reuse grayscale crops only for the same native source frame and identical crop/output geometry, with a two-entry memory bound and capture-lifecycle invalidation.
- Prune provably ineligible motion matches while preserving exhaustive-search peaks, tie order and exact subpixel fits. Regression tests compare 420 scenarios to the previous exhaustive matcher.
- Preserve the accepted scroll pacing and end-of-list evidence. These changes reduce processing and window overhead; physical-device speed gains remain for user verification.

## 1.2.6 (30)

- Recognize screens from fixed modal, header, footer and tab controls rather than inventory contents or full-screen pixel similarity.
- Recognize enabled and disabled summon controls, including gray buttons and red prices after currency is spent; a price failure no longer hides an independent currency field.
- Restrict control searches to stable UI zones so mount/pet artwork cannot create competing currency bars or buttons.
- Recognize the technology tab as part of the shared research screen for return-home and tab navigation; no upgrade action is added.
- Remove the remaining setup-close pixel-change fallback. Unknown destinations require explicit confirmation after bounded read-only checks; close taps are never repeated blindly.
- Add regressions for changed inventories, currency values and button states, including the actual five-mount /17-key screen.

## 1.2.5 (29)

- Retry uncertain numeric setup reads once on the same rectangle instead of treating OCR ambiguity as invalid geometry.
- Offer explicit value confirmation, same-region retry and optional redraw during setup and scanning when contrast passes disagree; never silently resolve 8/3 ambiguity or preselect an answer.
- Use more of the saved viewport for longer strokes and a slightly faster source-frame budget; keep the independent short tail probes and capture-stall guards.
- Add transport-budget and faster repeated-row regressions; manual speed verification remains with the user.

## 1.2.4 (28)

- Keep the narrow scroll corridor open for a complete inventory read instead of rebuilding touch-shield windows between every stroke; skip input-window waits once the geometry is stable.
- Feed full-detail frames to one shared incremental analysis session for progress and final results, replacing the separate lower-resolution live counter.
- Keep six-frame lookahead for repeated-row ambiguity while processing continuously; finishing flushes pending work rather than replaying the complete recording a second time.
- Open the results screen automatically after the entire automatic route completes successfully. Partial/failing reads still preserve the previous session and never send data automatically.
- Add a 505-item synthetic regression for live/final agreement, plus capture-gap warning coverage.

## 1.2.3 (27)

- Replace cadence-dependent tiny movements with logical passes of about five rows, split into balanced long physical strokes that respect the saved viewport and Android gesture bounds.
- Measure source cadence only while a scroll gesture is moving; idle, release and reposition gaps no longer shrink later movements. Slow capture lengthens a pass rather than reducing its distance to a few pixels.
- Retain shorter controlled probes near a blocked final row, with independent visible-end checks and manual Finish.
- Read mount keys/cost and skill tickets/cost together from the same three fresh source frames and reuse verified costs in the following route step.
- Ignore Samsung launcher's generic transient FrameLayout events while continuing to stop on actual launcher, recents, Settings or other application activities.
- Add value-free debug timing for numerical reads, route steps and capture throughput.

## 1.2.2 (26)

- Propose whole counter bars with their icons and horizontal/vertical headroom, including the complete lower anvil counter for hammers; every proposal still needs confirmation.
- Keep three fresh source frames for numeric verification while avoiding redundant contrast work on clean follow-up frames; conflicting variants use the full verification path.
- Pace longer controlled scrolls from actual fresh-frame intervals instead of repeated tiny gestures; retain viewport overlap and bounded gesture distances.
- Pause scrolling while checking a visible bottom, including a partial final row, rather than continuously bouncing against the list boundary.
- Separate end checks from expensive live counting and retain captured frames for final analysis.
- Reuse the narrow touch-shield corridor during a continued drag while keeping STOP protected and available.
- Preserve pairing and reset only calibration when installing the separate AUTO Test build.

## 1.2.1 (25)

- Make Automatic read the primary home action and retain the original manual overlay under Manual read.
- Show every proposed setup region, including detected close buttons, for confirmation or redrawing before it is saved or used.
- Reuse confirmed counter regions and navigation coordinates during scanning instead of repeatedly detecting layouts or comparing full-screen checkpoints.
- Read counters using a three-frame contrast burst, with one retry on the same saved region when needed; repair remains limited to the failed field.
- Use the manual inventory recording/counting pipeline with controlled scrolling in automatic mode; keep visible progress, STOP, Finish list and estimation warnings.
- Return to the recognized main game screen before repeated reads using saved close controls, without repeating a failed close.
- Keep a prominent hands-off warning and stable STOP panel; shorten and align the setup button.
- Preserve Discord pairing when installing the separate AUTO Test build, resetting only calibration settings.

## 1.0.11 (20)

- Check hammers across three fresh source frames, with original, inverse and white-digit contrast variants.
- Treat contrast variants as one vote per source frame; conflicting or incomplete reads require confirmation, with no preference for the larger number.
- Keep cached MediaProjection images from counting as fresh evidence; release all burst frames and cancel on overlay close or screen changes.

- Move demo mode into a dedicated Options screen, available before overlay permission.
- Add a Help page containing setup, scanning, export and privacy instructions.
- Replace the repeated app capture popup with an inline disclosure immediately before the explicit Start action. Android screen-capture consent remains mandatory.
- Preserve navigation state and restore real results when leaving demo mode.


## 1.0.10 (19)

- Reduce cumulative fractional scroll drift by retaining a reference over several captures; live progress and final analysis use the same policy.
- Preserve incomplete final inventory rows, including the confirmed two-item tail in the 372-item replay.
- Distinguish a stationary image from an older identical reference reached after moving a complete repeated row.
- Measure fast-motion warnings using consecutive movement.
- Keep explicit estimate warnings for ambiguous repeated rows, capture gaps and unconfirmed list ends.

The scanner supports local capture/OCR, reviewed resource export, optional Discord pairing and synchronization, a public offline demo, and separate website/Google Play update channels.
