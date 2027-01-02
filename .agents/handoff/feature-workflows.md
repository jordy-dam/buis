# Handoff — feature work

---
session_date: 2027-01-02
tool: Claude Code
session_focus: Series detail screen repaired (Person of Interest), stills borrowed between versions, playback measurements kept on Home; on both tvs.
status: open
claimed_by: ""
---

## TL;DR for the next person
This checkout is **BUIS Vibe**, branch `vibe` (package `nl.jordy.iptv.vibe`, next to the plain BUIS on the tvs). Plain BUIS
lives in `../iptv` (remote `buis` here, push disabled). Code: `git@github-personal:jordy-dam/buis.git` (private).
versionCode 3 / 0.3.0, DB schema 38. Decisions: `.agents/decisions/`. Everything here is committed and pushed.

| Tv | Address | BUIS Vibe |
|---|---|---|
| Living room, TCL (Android 14, wired) | `192.168.68.98`, MAC `d0:65:b3:b1:4c:82` | release of 2027-01-02 13:05 |
| Bedroom, Google TV Streamer | `192.168.68.100` | the same APK (equal checksum), not opened there |
| Yasper, Chromecast HD | `192.168.68.104` | release of 2026-12-31 15:03 |

Addresses move: find a tv with `adb mdns services` or a scan of port 5555. The 13:05 APK holds the same code as
the 2 January commits, but was built before them, so Instellingen → Versie shows an older hash.

## State

**Series detail (2 Jan):** the facts stay on one line (the genres give way), episodes without a picture borrow it from another
version by season and number (`borrowStills`), and "MULTI | Series - S01E01 - Pilot" reads "Pilot". Seen on the living-room tv
with all three versions of Person of Interest.

**Live stutter, bedroom tv, 1 Jan 22:53-23:15, cause open:** sound gone for 28 s (22:55) and 20 s (22:59), no dropped frames;
the stream was opened again each time, a zap or a lost line can't be told apart. Afspeelkwaliteit now also keeps what played
when leaving with Home. Next: read its lines of 1 January around 23:00 on that tv.

**Long OK with the buttons showing** opens the cards too, instead of pausing (`onHoldOk`): unit tests only, not seen on a tv.

**Posters at Films:** the provider's film list now has no usable poster link for many films (cause at the provider; what it
sends exactly was not looked at). The grid takes the link from the film's details and keeps it. Seen in the living room on
about 40 films, all with a poster. Zoeken, Favorieten,
Verder kijken and "Voor jou" do the same, and a sync no longer empties a poster that was there. "Voor jou" seen complete on
the living-room tv; Zoeken and Favorieten on the emulator with the mock (two in three films without a link).
"Leer mijn smaak" takes films without a link too and looks up the round's posters at its start: seen on the emulator with
no poster in the whole catalog. That and the deadlock fix in own guides and calendars are installed
on both tvs, not looked at there yet.

**Picture quality (27cd642):** label in front of the year on the detail screen. On the living-room tv 3 of 3 series show it
(SD, SD, 1080p), 0 of 6 films: no size came with those and their names say nothing.

**Also new:** two own titles, then one unseen title to taste in the screensaver (109e9f7, seen on the tv); avatar marks in a
dark shade of the profile's colour (289ccd2, seen on the tv); "Mission_ Cross 2" reads "Mission: Cross 2".

**Screensaver (b06acb6, on top of 3d039d0):** only the title and the time; title in Instrument Serif 40 sp, upper and lower
case, left and right in turn; small line and time in Instrument Sans; square brackets become round; a dot in the profile's
colour for series with new episodes. Start it at once with Instellingen › Kijken › "Screensaver bekijken". All unit tests
green; seen on the living-room tv with four titles, no crash. The dot was only seen in a rendered test.

**Closing (a5d24d4):** BUIS goes out like an old tube (`BuisOutro`, from `MainActivity.finish()`). Recorded on the emulator
and on the TCL: about 50 frames per second, no visible jumps.

**Not seen on a device yet** (built 29-31 December, tests green, walked on the emulator):
- Favorieten › Programma's (`Shows`, schema 38): a real past episode on the subscription, an episode kept over a guide
  refresh, "Alle afleveringen bij Series".
- Own guides: the starter guide with real channel names, on a kids profile, and a profile switch while ticking.
  (`GuideRepositoryTest` no longer hangs: `create` waited for the profile inside a transaction that held the only connection.)
- Zoeken after the ANR fix (f14245a, c1d2dd1): fast on the emulator (2.5 s for "john", was 13.6 s), not tried on a tv.
- Card rows over the picture on a long OK (749cce6): the heart on a favourite, film cards with the real catalog, picture
  and check on an episode card, smoothness.
- `BuisIntro`: its sound on the tv, smoothness, and Back during it.
- Speed of Films with the real catalog (20,000+ rows in memory). Open: is Stingray Classica the same channel as Stingray Lite?
- A reminder over a player card (`CornerTurn`).

**Yasper's tv:** Vibe offers "Overnemen van BUIS"; Jordy still has to press it. That wifi only receives 1-3 Mbit/s, so judge
no stutter there until it is on a cable.

**Last completed step:** the release of 2 January 13:05 on both tvs with `install -r`; not opened in the bedroom.

**Mid-flight:** nothing.

## Next up
0. BUIS Vibe, still to see on a real tv: the dot at a series with new episodes (none had any yet), the screensaver
   and closing (`BuisOutro`) in the bedroom, and everything under "Not seen on a device yet" above.
   Yasper's Chromecast HD still has the Vibe build of 31 Dec 15:03; update it only when Jordy asks.
1. Real-remote round on the tv, nothing of it confirmed yet: player "i" and track lists (Back keeps focus), ⇄
   Andere versie and fast zapping, the Gids grid (holding Right/Down, a reminder card over it), watched checks
   and the thumbs card after a film, idle testbeeld and the corner cards.
2. Bioscoopmodus: a film evening on the living-room tv (start, pause, close; the sfeerlicht strip). Known gaps:
   club channels like "Feyenoord One" don't count as sport; lights stay dimmed if BUIS dies mid-film; the snapshot
   scene is lost if HA restarts.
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
  then `adb -s 192.168.68.98:5555 install -r app/build/outputs/apk/release/app-release.apk`), then
  `adb disconnect 192.168.68.98:5555` so `installDebug` can't reach the tv. Same for the bedroom tv.
- adb "No route to host" while the tv answers = stale adb server: `adb kill-server` + `start-server`.
- Bump versionCode whenever icon, banner or label change, or Google TV home keeps the old tile. After a
  guide-parser change each tv needs one "Gids vernieuwen".
- Back arrives as a key on the tv (API 34) and as key plus callback on the emulator (API 36): Back changes
  need a test on the tv.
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
