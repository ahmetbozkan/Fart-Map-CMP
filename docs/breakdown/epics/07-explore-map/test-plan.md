# Explore the map: owner test plan

Covers chunks 2–6 (#77–#81). This epic built:
- the app shell with the tab bar (Map · Feed · 💨 · Store · Profile);
- the map:
  - the HUD with LIVE;
  - the My / Global tabs (Friends arrives with `follow-graph`);
  - regional count bubbles when zoomed out and clusters when zoomed in;
  - official landmark markers;
  - "center on me" with the location primer;
- the nearby carousel;
- the fart sheet at half height (the preview), with today's detail at full height.

Still placeholders until their epics:
- Feed shows the old Social list (`feed`);
- Store shows today's Wardrobe (`store`);
- Profile shows the old profile (`my-profile`);
- the full-height sheet keeps today's detail layout (`fart-detail`).

## Before you start
- [ ] Build the **dev** variant.
  - Android: `./gradlew :androidApp:installDevDebug`.
  - iOS (Mac): Xcode scheme `FartMap Dev`.
- [ ] Firebase configs injected (`scripts/inject-config.sh`, README).
- [ ] Dev has markers to look at. Run `npm --prefix backend/functions run seed:farts -- --project fart-map-dev --center <lat>,<lng>` near where you are (`planning/OwnerTodo.md` §D). Re-running replaces the same docs.
- [ ] For case 5, official markers on dev. Until you've written the real `markers.json` (OwnerTodo "Official markers for the launch city"), seed the example file:
  - seed: `npm --prefix backend/functions run seed:official -- --project fart-map-dev --file official/markers.example.json`;
  - remove afterwards with `--remove <slug>`.
- [ ] Two accounts on two devices (any mix of Android and iPhone), so one can react to and report the other's farts. Log one fart with words and a sound from each.
- [ ] Fresh install for the location cases: uninstall first, so the primer and the OS prompt show again.
- [ ] For case 13, know how to send a deep link:
  - Android: `adb shell am start -a android.intent.action.VIEW -d "fartmap://fart/<id>"`;
  - iOS simulator: `xcrun simctl openurl booted "fartmap://fart/<id>"`;
  - take a fart id from the Firestore console (`farts`).

## Cases

**1. Launch lands on the map.** Android ☐ iOS ☐
Fresh install, sign in, open the app.
**Expected:**
- the map is the first screen;
- the Global tab is selected;
- there is no location prompt at launch;
- the HUD shows your avatar, the LIVE badge and ⚙.

**2. Tab bar and back.** Android ☐ iOS ☐
Tap Feed, Store and Profile, then back. Tap 💨.
**Expected:**
- the bar reads **Map · Feed · 💨 · Store · Profile**, with 💨 centered above it;
- back from Feed, Store or Profile returns to Map;
- back on the map with nothing open leaves the app (Android);
- 💨 opens Log a fart at the map's current spot, and after logging the map shows your new fart.

**3. My / Global tabs.** Android ☐ iOS ☐
Switch between **My** and **Global**, then kill and reopen the app.
**Expected:**
- My shows only your farts and Global shows everyone's public ones;
- there is no Friends tab yet;
- the last tab you picked is still selected after the restart.

**4. Zoom levels.** Android ☐ iOS ☐
Zoom all the way out, then back in over the seeded area. Tap a cluster.
**Expected:**
- zoomed out, count bubbles show with no place names;
- zooming in, the bubbles give way to clusters and then to single fart markers;
- tapping a cluster zooms in until it splits;
- other people's markers sit near, not on, where they were logged (fuzzed to about 1 km).

**5. Official markers.** Android ☐ iOS ☐
Find a seeded official marker.
**Expected:**
- a gold marker with ⭐ and an **OFFICIAL** tag, exactly on the landmark;
- it stays on top of other markers, as on Android.

**6. Center on me and the primer.** Android ☐ iOS ☐
Fresh install. Tap ◎ → **Not now**. Tap ◎ → **Sure, locate me** → deny. Then allow it in Settings and tap ◎ again. Restart the app.
**Expected:**
- the primer reads **Find yourself on the map?**;
- **Not now** asks nothing;
- denying shows the **No location, no problem** card, with **Got it**;
- once allowed, the map flies to you and the you-are-here dot shows;
- after the restart the map starts on you without asking again;
- with location blocked in Settings, ◎ shows **Location is switched off for Fart Map** with **Open settings**.

**7. Empty area.** Android ☐ iOS ☐
Pan to an area with no farts, at fart zoom.
**Expected:** a card reads **Nobody's claimed this air yet.** with **Be the first**, which opens Log a fart.

**8. Nearby carousel.** Android ☐ iOS ☐
Pan over the seeded area with no sheet open.
**Expected:**
- **The row:**
  - holds up to 20 cards above 💨, newest first, including officials;
  - can be swiped sideways.
- **Each card shows:**
  - avatar, flavor and a one-line snippet;
  - "2 h ago" or similar, never minutes;
  - "< 1 km" or "~3 km", only once location is allowed;
  - the top reaction emoji with a count.
- **Tapping a card:** the map flies in to street level, the sheet opens and the sound plays.
- **When it hides:**
  - while a sheet is open;
  - zoomed out to bubbles;
  - while a location card or error takes the slot.
- **Posting:** a fart you just logged shows **Posting…**, dimmed, until it lands.

**9. The sheet at half height.** Android ☐ iOS ☐
Tap someone else's marker.
**Expected:**
- **Opening:** the sheet rises to about half the screen with no dark overlay, and the fart's sound plays (unless "Play sounds on tap" is off in Settings).
- **It shows:**
  - the avatar and the author's name (a short grey placeholder for a moment, then the name);
  - flavor · age · distance;
  - up to 3 lines of text;
  - **▶ Hear it rip**, which replays the sound;
  - the five reactions 😵 🤢 🪦 👃 👑 with counts;
  - ⋯ and **Open full fart**.
- **The map above stays live:**
  - you can pan it;
  - tapping another marker swaps the sheet to that fart;
  - tapping empty map closes it;
  - double-tapping the map zooms without closing the sheet.
- **Officials** read **Fart Map Official** and show no flavor.
- **Your own fart** reads **You** and shows its visibility (e.g. Public).

**10. Reactions.** Android ☐ iOS ☐
On the other account's fart, tap 🤢, then 👑, then 👑 again.
**Expected:**
- the tapped reaction is outlined green and its count goes up;
- switching moves your reaction;
- tapping yours again removes it;
- the other device's sheet and carousel card show the new counts within a few seconds.

**11. ⋯ menu: report, block, delete.** Android ☐ iOS ☐
On someone else's fart: ⋯ → **Report**, pick a reason; then ⋯ → **Block**. On your own fart: ⋯ → **Delete** → confirm.
**Expected:**
- Report opens the report sheet, and sending shows **Thanks. We'll take a sniff.**;
- Block asks for confirmation, then the blocked person's farts leave the map;
- officials offer Report only;
- Delete asks **Take this one back?** and, once confirmed, the sheet closes and the marker disappears.

**12. Full height and back.** Android ☐ iOS ☐
Drag the sheet up (or tap **Open full fart**, or the grab bar). Then press back twice.
**Expected:**
- the sheet covers most of the screen;
- it shows the whole text plus "A level-N fart", "Logged … ago", intensity, "Approximate area. The blur is on purpose." and Report / Block (or Delete for yours);
- the first back returns to half height and the second closes the sheet;
- dragging down from half height also closes it.

**13. Deep links and push.** Android ☐ iOS ☐
Send `fartmap://fart/<id>` with the app on Feed, then with it killed. Send a link to an id that doesn't exist, and `fartmap://map?lat=<lat>&lng=<lng>`. On Android, tap a reaction push from the other account (iOS push comes with `push-ios`).
**Expected:**
- a fart link switches to Map, flies to the fart and opens its half-height sheet;
- a bad id shows **This one's gone with the wind 💨** above 💨, with **Got it**;
- the map link flies to that spot;
- the push (Android) opens the fart the same way.

**14. Feed tab uses the same sheet.** Android ☐ iOS ☐
Open Feed and tap a row, then another row.
**Expected:**
- the same half-height sheet opens over the list;
- the list above stays scrollable, and tapping another row swaps the sheet;
- back closes it.

**15. Offline.** Android ☐ iOS ☐
After browsing, turn on airplane mode and reopen the app. Then reinstall and open it offline.
**Expected:**
- **With a cache:** the cached markers and carousel still show. Opening a fart works, and the author name either shows or the line starts with the flavor after about 5 s.
- **Fresh install offline:** **The map lost the scent.** with Retry.
- **Back online:** Retry loads the map.

**16. Screen reader and text size.** Android ☐ iOS ☐
Turn on TalkBack / VoiceOver and move through the map, the carousel and the sheet. Then set the largest text size.
**Expected:**
- markers, cards, reactions, ⋯, ▶ and the grab bar all read out what they are;
- the grab bar says **Open full fart** or **Back to the preview**;
- nothing on the closed sheet can be focused;
- with large text, nothing important is cut off.

## If something fails
File a GitHub **Bug report** (`.github/ISSUE_TEMPLATE/bug.yml`) per failure, with the case number and the platform. Fixes come in as follow-up chunks of this epic.
