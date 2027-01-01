# Handoff — feature work

---
session_date: 2026-12-28
tool: Claude Code
session_focus: Bioscoopmodus (Home Assistant) merged to main, pushed, and on the living-room tv. Earlier: handoff brought up to date with main at c19418f (2026-12-01).
---

## TL;DR for the next person
BUIS runs on two real tvs with Jordy's subscription, as a release build: the living-room TCL (Android 14,
wired, `192.168.68.98` since 2026-12-10; the .77 Deco reservation didn't hold, find it by MAC `d0:65:b3:b1:4c:82`) and the bedroom Google TV Streamer (`192.168.68.100` since 2026-11-25; it keeps
moving, find it with `adb mdns services` or a scan of port 5555). The bedroom runs a release of `main` at **c19418f**
(installed 2026-11-25 ~21:15); the living room runs the Bioscoopmodus (f122c5e, 2026-12-10 11:25). versionCode 3 / 0.3.0, DB schema 34. Code: `git@github-personal:jordy-dam/buis.git`
(private). main is pushed and equals origin/main (30b6e50, 2026-12-10). Decisions: `.agents/decisions/`.

## State

**2027-01-01 13:36, branch `vibe`, committed, not pushed, release on the living-room tv (bedroom and Yasper's not):** the screensaver shows only title and time (Instrument Sans, compact capitals), a star for series with new episodes, one grade and dark edges, see decisions; "Screensaver bekijken" is now in Instellingen › Kijken, also in the release. Includes the uncommitted `BuisOutro`. All unit tests green; seen on the TCL after 5 minutes and from the button. Not seen on a device: the star (no series got new episodes yet).

**2026-12-31, branch `vibe`, committed and pushed, release of d4f36eb on the living-room and bedroom tv (13:31, same APK checksum on both; opened in the living room up to Home, profiles intact, not opened in the bedroom, that tv was asleep):** the screensaver of film stills (b0d20f8, title design 3970955, lighter letter d4f36eb); seen on the TCL within 6.5 minutes without a key, new design, no crash. Measured there over ~25 s: about 40 frames per second, 39% janky (`dumpsys gfxinfo`), but Jordy finds it runs smoothly. Favorieten › Programma's (`Shows`, `ShowRepository`, `ShowCards`, schema 38): follow a programme, watch its episodes back, see decisions. Unit tests green; walked on the emulator with the mock server: following from the Tijdlijn (holding OK) and Live TV's channel guide, the card, playing a past episode (timeshift request right), Back onto the card, unfollowing, Home. Not checked: a real past episode on the subscription, an episode kept over a guide refresh on a device (unit test only), and "Alle afleveringen bij Series" on a device. The real catalog keeps 3 days on NPO 1/3, RTL 4, SBS 6 and NET 5, only in the list NEDERLAND. Also the player: the position stands above the knob of the progress line (`ScrubLine`), as "0:23" in a film and "11:30:23" in a programme watched back; seen on the emulator for both.

**2026-12-31, branch `vibe`, committed (60c16e3), release on the living-room and bedroom tv (about 11:47, not opened there yet):** own guides made easy: ticking channels in Live TV (`GuideDraft`), one guide button that folds out in Live TV and Favorieten (`GuideButton`), and a starter guide of ten channels (`StarterGuide`), see decisions. 514 tests green, lint without errors, d-pad walked on the emulator with the mock server: starter guide on a fresh profile, new guide, changing, switching, timeline and Back, deleting (stays away after a restart). Jordy approved Favorieten on the tv. `GuideRepositoryTest` "changing the ticks…" hung once (1 min timeout) early on; not again since, nor in 600 repeats, cause unknown. Not checked: the starter guide with the real channel names, a kids profile's on a device, and a profile switch while ticking.

**2026-12-31, branch `vibe`, committed (f14245a, c1d2dd1), pushed, release on both tvs (11:03), search not tried on a tv yet:** Zoeken froze on the living-room tv until Android closed BUIS (ANR 10:43): the people search took every actor's name apart on the main thread. Now everything in Zoeken and `FilmSeriesOrder` runs off it, titles show before people, `SearchRepository.people` reads only the credits first and loads the films of the top names, typing on reuses those credits, and `SearchIdeas` keeps its cards for an hour. Emulator, 5000 films with 15 names each, "john": 13.6 s to the first result before, 2.5 s after. TMDB pictures of w300 and smaller are asked as w780 (`Artwork`), for the episode cards.

**2026-12-31, branch `vibe`, committed and pushed (749cce6), release on the living-room (10:38) and bedroom tv (10:39), not opened on either yet:** a long OK opens cards over the picture: the channels in live (`ChannelCarousel`, instead of the list), the episodes with their seasons in a series (`EpisodeCarousel`), "Meer zoals deze" in a film (`FilmCarousel`, chosen by `MoreLikeThis`, which also gives the "Volgend deel" button); all on `CardCarousel`. 501 tests green, `lintDebug` has no errors any more, d-pad checked on the emulator with the mock server. Not seen yet: the heart on a favourite, film cards with the real catalog (does the choice make sense, how long it takes), the check and picture on an episode card (the mock has no episode pictures), and how smooth it is on a real tv.
**2026-12-30, branch `vibe`, committed (d243d44, f423f87, b3019ea), release on the living-room and bedroom tv (19:17, not opened there yet):** Home shows "Binnenkort" before "Nu op tv", with three cards of now at most. 475 tests green, order and d-pad checked on the emulator with test data. Also: the intro sound remade and played through `AudioTrack` (was silent on the living-room tv, and crackled); playing and skipping seen in the emulator's audio log, still to be heard on the tv. And: a small turning arc at Instellingen in the rail while catalog or guide refresh, seen on the emulator during a real refresh.
**2026-12-30, branch `vibe`, committed (d195cf1, 9e65ba8), release on the living-room tv (16:00, with the handover "Overnemen van BUIS", committed right after it, so Instellingen → Versie says 9e65ba8; not opened there yet):** `BuisIntro` (tube switching on, with sound, any key skips) and the number of seasons on the large text of a series. Checked on the emulator against the mock server; the intro's smoothness and Back during it still need a look on a real tv.
**2026-12-29, branch `feature/alle-zenders`, not committed, on no tv yet:** Live TV opens on "Alle zenders" (`ChannelMerge`, `ChannelLineup`), "Per aanbieder" folded, pinning removed everywhere; and Films and Series are one grid each (`VodCatalog`, `VodViewModel`, `VodBrowser`) with the service as label and filter; series have a version choice on the detail screen. Checked on the emulator with a debug build. Next: Jordy tries it on a real tv; watch how fast Films opens there (20,000 rows in memory). Open: is Stingray Classica the same channel as Stingray Lite?
**2026-12-29, branch `feature/alle-zenders` (uncommitted), release on the living-room (23:04) and bedroom tv (same evening; schema 36, not opened on either yet); Yasper's waits for Jordy's word:** channels, films and series once each instead of per service, bigger posters, Home order Nu op tv / Verder kijken / Voor jou, theme lists always shown. To check there: speed of Films (20,000+ rows in memory).

**2026-12-28, branch `feature/speler-en-kijkcomfort`, merged to main, the 18:11 release build (schema 36) is on all three tvs since 28 Dec 19:35:** player along the edges, fast
forward 2×/3×/5× instead of the intro jump, next episode from 90 %, one "Verder kijken" tile per series with the next
episode, larger film buffer plus Afspeelkwaliteit (logcat `BUIS-quality`), Kijkmodus off by default and only in the dark,
widening posters on Home and in the Films/Series grids (`GridPosterTile`, panel over the neighbours, a missing plot is
fetched once), Home in three rows that fit one screen (Verder kijken, Nu op tv, Voor jou; Back returns to the opened tile), all dialogs on `popupPanel()`, Favorieten under Home in the rail, clear button in Zoeken, films and episodes resume by themselves after a dropped connection (`LiveReconnect.VOD_DELAYS_MS`, five tries, then "Opnieuw proberen"), subtitle size and font in the player's subtitle list (`SubtitleStyleStore`, per tv), Dutch and English first in the language lists. 403 tests green, checked on the emulator, release APK built.
Also in that build: widening posters in Zoeken and Favorieten too (`PosterTexts`, shared with Films/Series),
and Instellingen → Volgen has one row "Waar je op wacht" that opens the list (`WaitListDialog`, OK removes) instead of a row per title. Film series in order of release in Zoeken and Favorieten (`FilmSeries`, schema 36).
**2026-12-28, on all three tvs (release; Yasper's 19:51, living room and bedroom 19:58, those two not opened yet):** the background catalog sync gives way to playback (`whenNothingPlays` in
`CatalogRefresh`): starts after 20 s without a player, stops when one opens, starts over when it closes. 418 tests green. Why: a film opened there during the 5-minute
full sync (every app install causes one) kept loading. Measured there otherwise: wifi ~150 Mbit/s, an episode needed 6 and got 63 Mbit/s without a stall. Cause not proven:
the wifi also dropped twice at 19:40 (that switches wireless debugging off), and the provider once reported every connection in use while nothing played. Yasper has their own account there, so that was most
likely the count lagging behind the tv's own last stream; a minute and a half later the speed test ran: 94 Mbit/s over wifi.
**In that build too:** Instellingen → Kijken → "Snelheid testen" (`SpeedTest`, `SpeedTestRow`): downloads a recent film from the
provider for 10 s and shows Mbit/s; refuses when `active_cons` has reached `max_connections`, stops when you leave the section. Checked on the emulator.
**Newest, 80806e6, release on all three tvs since 2026-12-28 20:19 (not opened there yet):** reminders and bedtime sit above the player bar and never share the corner with a player card (`CornerTurn`).
421 tests green; on the emulator bedtime above the bar and bedtime after the sleep timer were seen, a reminder over a player card was not.
Started without a crash on the bedroom tv and Yasper's; not opened in the living room (NLZIET was playing). Next: an evening on Yasper's Chromecast and read Afspeelkwaliteit there. Known: many quick
Right presses in one burst on the progress line move less than expected (older behaviour); a held key is untested.

**2026-12-26:** on main: the pause/music fix, the led strip
fix, series artwork via TMDB, and `feature/kijkt-nu-ha` merged in (`sensor.buis_<tv name>` in Home Assistant). Release
on all three tvs at 14:22, Yasper's Chromecast HD too (first login to do). Jordy confirmed
the strip and the title on the dashboard.

**Where we are** (all on main, pushed, on both tvs):
- **2026-11-01:** OpenSubtitles (cba9a01), player Back (d28c807, bcd040b), Garage car per profile (34036e3),
  text from a phone or Home Assistant (327c312, 50aec08), reminder bar (5e52d28), new logo + versionCode 2 (db9eb4f, b7c7f6a).
- **2026-11-03:** zap rule, live reconnect, "Andere versie" ⇄, stay at live (56369b3); Gids timeline grid for
  own guides (3abb712, merged e321d8a).
- **2026-11-05:** reminder card with one Kijken button (edc6e1a); Live-vertraging Kort/Normaal/Veilig with a
  week line (2a05daa, 8de8233).
- **2026-11-10:** Films and Series voor jou, thumbs, Mijn smaak, Wil ik zien (6113405, d6867ed, 24efac3);
  Kijkgeschiedenis in numbers, search on people and periods, watched check on films and episodes, mark by hand
  (871adf0, af0a96b, 4746c27, b3228aa).
- **2026-11-14:** idle testbeeld, one text-only corner card, tidier dialogs (bf96c9d), fast-OK fix (64c4a2c),
  "BUIS IPTV" logo + versionCode 3 (f12bb4b).
- **2026-11-15:** programme and film info from the guide, player "i" (f689bcf), Back/focus and bar overlap fix (d965df9).
- **2026-11-25:** catalog sync in quiet moments, only what changed (29c6800); Voor jou: next parts first, fewer
  old films (da2504f); rate afterwards, superleuk, adult out of the history (c19418f).
- **2026-12-10:** Bioscoopmodus via Home Assistant (f627629 … f122c5e, pushed; on the living-room tv only):
  Instellingen → Bioscoopmodus, HA address + long-lived token (encrypted), lamps picked room first, real speakers
  only, per Films en series / Sport the lights at start and pause and music pausing, sfeerlicht (a led strip that
  goes on during a film, 1/5/10 %), restore via an HA snapshot scene. Decisions in `product.md` (2026-12-10).
  Jordy entered the token on the tv and Testen works; no film evening yet.

**Last completed step:** 2026-11-25 ~21:15, release of c19418f on both tvs (`install -r`, living room after
Jordy's yes; BUIS reopened without a crash).

**Mid-flight:** nothing. Untracked on purpose: `docs/popups-2026-11-14.png`,
`docs/kijkmeldingen-2026-11-14.png`, `docs/aftellen-overschakelen.gif`. Stash `wip-besides-guide` and the local
branch `claude/vigilant-davinci-78ce7a` (merged) are leftovers; Jordy can drop them.

## Next up
1. Real-remote round on the tv, nothing of it confirmed yet: player "i" and track lists (Back keeps focus), ⇄
   Andere versie and fast zapping, the Gids grid (holding Right/Down, a reminder card over it), watched checks
   and the thumbs card after a film, idle testbeeld and the corner cards.
2. Bioscoopmodus: a film evening on the living-room tv (start, pause, close; the sfeerlicht strip). Known gaps:
   club channels like "Feyenoord One" don't count as sport; lights stay dimmed if BUIS dies mid-film; the snapshot
   scene is lost if HA restarts. Then push main and put the release on the bedroom tv if wanted.
   (Background catalog sync: confirmed on the living-room tv 2026-12-10.)
3. Testavond for Voor jou: everyone swipes ten on their own profile; judge by the revisit lists in `product.md`.
4. Live-vertraging: Jordy tries Kort/Normaal on match nights; judge from the week line in Instellingen → Kijken.
5. Still open from October: Jordy adds F1 / FC Utrecht calendars on the tv and says which VIAPLAY FORMULE 1
   "versie" is live; real-remote test of own guides; vanaf begin on real channels.
6. Not built: `NameParser` speed-up (plan in `docs/plans/2026-10-30-sync-names-speed.md`; possibly unnecessary
   since 29c6800 skips unchanged rows), Garage
   round 2 (texture or focus treatment, only if Jordy wants it; hard-coded colours in Avatar, PinDialog,
   CalendarDialog, Testbeeld, SettingsScreen don't follow the look yet).

## Open questions
- Does Jordy's panel allow seeking inside a timeshift stream?
- BUIS as the tvs' screensaver (BuisDream instead of Backdrop)? Asked 2026-11-25, no answer; it needs his explicit OK.
- The logo decision in `product.md` (plain condensed word, no effects) is outdated by the ring logo; not yet superseded there.

## Don't forget
- Every `adb install` stops BUIS if it's in front: check `topResumedActivity` first; always `install -r`
  (an uninstall wipes the household). The tv gets the **release** APK only (`./gradlew :app:assembleRelease`,
  then `adb -s 192.168.68.77:5555 install -r app/build/outputs/apk/release/app-release.apk`), then
  `adb disconnect 192.168.68.77:5555` so `installDebug` can't reach the tv. Same for the bedroom tv.
- adb "No route to host" while the tv answers = stale adb server: `adb kill-server` + `start-server`.
- Bump versionCode whenever icon, banner or label change, or Google TV home keeps the old tile. After a
  guide-parser change each tv needs one "Gids vernieuwen".
- Back arrives as a key on the tv (API 34) and as key plus callback on the emulator (API 36): Back changes
  need a test on the tv. `./gradlew lint` fails on two pre-existing RememberInComposition errors.
- adb: `/opt/homebrew/share/android-commandlinetools/platform-tools/adb`. In zsh, wrap it in a function; a
  `$E="-s emulator-5554"` variable doesn't word-split.
- The context-mode hook blocks gradle in Bash: run builds through `ctx_execute`.
- Parallel sessions may hold uncommitted work in this checkout: commit only your own files.
- Room schema JSON is written during the build; gh CLI is on the work account (push via SSH alias).

## Emulator gotchas
- Start the app with `am start -n nl.jordy.iptv/.MainActivity` (monkey with LAUNCHER lands on the Google TV
  account screen: Back out, never touch accounts). The picker focuses the last used profile (Bas, no PIN):
  look before sending keys; Profiel 1 and "Profielen beheren" ask a PIN. The emulator is logged into the
  real subscription: playing there uses Jordy's one connection.
- Rail from Home: Left, Down×6, Right = Instellingen content; Uiterlijk is the 3rd row of Profiel.
- Clock drift after suspend: `adb -s emulator-5554 shell cmd alarm set-time $(($(date +%s)*1000))`.
- Mock server: `./gradlew :mockserver:run` (demo/demo at 10.0.2.2:8080).

## Who to ask
- Jordy: owner, tests on the real Google TV.

<!-- RESUME PROMPT: Read AGENTS.md, .agents/handoff/feature-workflows.md and the last 5 entries of
     .agents/decisions/product.md. Give a 3-bullet status, then wait for instruction. -->
