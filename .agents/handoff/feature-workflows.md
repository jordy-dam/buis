# Handoff — feature work

---
session_date: 2026-12-10
tool: Claude Code
session_focus: Bioscoopmodus (Home Assistant) built on branch feature/bioscoopmodus, not merged, not on a tv. Earlier: handoff brought up to date with main at c19418f (2026-12-01).
---

## TL;DR for the next person
BUIS runs on two real tvs with Jordy's subscription, as a release build: the living-room TCL (Android 14,
wired, `192.168.68.77`) and the bedroom Google TV Streamer (`192.168.68.100` since 2026-11-25; it keeps
moving, find it with `adb mdns services` or a scan of port 5555). Both run a release of `main` at **c19418f**
(installed 2026-11-25 ~21:15), versionCode 3 / 0.3.0, DB schema 34. Code: `git@github-personal:jordy-dam/buis.git`
(private). main is pushed and equals origin/main. Decisions: `.agents/decisions/`.

## State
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

**Last completed step:** 2026-11-25 ~21:15, release of c19418f on both tvs (`install -r`, living room after
Jordy's yes; BUIS reopened without a crash).

**Mid-flight:** branch `feature/bioscoopmodus` (2026-12-10): Instellingen → Bioscoopmodus talks to Home
Assistant's REST API (address + long-lived token, stored encrypted); per tv a choice of lights and speakers, per kind
of watching (Films en series / Sport) lights at start and pause and music pausing; restore via an HA snapshot scene.
Decision in `product.md` (2026-12-10). Tested: unit tests (`data/home/`) and the emulator against a fake HA on the Mac
(film start/pause/verder/stop, Viaplay F1 as sport, Test row). Not yet: Jordy's real HA and a real tv. The emulator
IME mangles typed tokens with dashes; on the tv the token goes in via the Google TV phone app's keyboard.
Earlier: Untracked on purpose: `docs/popups-2026-11-14.png`,
`docs/kijkmeldingen-2026-11-14.png`, `docs/aftellen-overschakelen.gif`. Stash `wip-besides-guide` and the local
branch `claude/vigilant-davinci-78ce7a` (merged) are leftovers; Jordy can drop them.

## Next up
1. Real-remote round on the tv, nothing of it confirmed yet: player "i" and track lists (Back keeps focus), ⇄
   Andere versie and fast zapping, the Gids grid (holding Right/Down, a reminder card over it), watched checks
   and the thumbs card after a film, idle testbeeld and the corner cards.
2. Bioscoopmodus on the real tv: Jordy makes a long-lived token in HA (profile → Beveiliging), enters address +
   token on the living-room tv, picks the woonkamer lights and Sonos, presses Testen; then a film evening. Merge
   `feature/bioscoopmodus` after that. (Background catalog sync: confirmed on the living-room tv 2026-12-10.)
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
