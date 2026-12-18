# Feed: owner test plan

Covers chunks 1–2 (#115, #116) and the close. This epic rebuilt the Feed tab:
- **two segments**, Nearby | Following, each in pages of 20, newest first. Pull to refresh, and an automatic refresh when you come back after 5+ minutes;
- **Nearby:** public farts in your area (your geohash cell and its neighbours, widened when it's quiet), with a header that says how far it looks and a **Use my location** chip when the app has no location;
- **Following:** farts from people you follow, with live reaction counts;
- **rows:** author (opens their profile), time, flavor and intensity, words, reactions, distance, **View on Map**;
- the shared **fart sheet** in place, and **View on Map** that jumps to the Map and comes back with Back;
- empty, error and offline states. The old Social screen is gone.

Not part of this epic, so don't report these as bugs:
- comments, place names, a "new farts" pill and search (journey decision 15);
- reaction counts on rows don't change live: they update on refresh (pull down) or when you come back after 5 minutes;
- iOS push taps (`push-ios`) only matter here through case 7's last check.

## Before you start
- [ ] Nothing to deploy: the Feed needs no backend change.
- [ ] Build the **dev** variant. Android: `./gradlew :androidApp:installDevDebug`. iOS (Mac): Xcode scheme `FartMap Dev`.
- [ ] Accounts:
  - **A**: 18+, on the device you test with, with location allowed (you'll revoke it in case 3);
  - **B** and **C**: 18+, each with a few PUBLIC farts near A and at least one FOLLOWERS fart;
  - **T**: 13–17, with a few farts near A.
- [ ] For case 4, a spot with fewer than 20 public farts within about 2 km (most places on dev), and for case 2's paging, 25+ public farts near A (log a batch with B and C, or use a busy area).

## Cases

**1. First open picks the right segment, then remembers.** Android ☐ iOS ☐
As a fresh A who follows nobody, tap **Feed**. Then follow B (from B's profile), sign out and back in as A, and open Feed again. Switch to the other segment, leave the app, and come back.
**Expected:**
- the app still opens on the Map; Feed is never the first screen;
- following nobody: Feed opens on **Nearby**;
- after following B (fresh sign-in): Feed opens on **Following**;
- after you switch segments yourself, Feed opens on the one you used last, also after restarting the app.

**2. Nearby list.** Android ☐ iOS ☐
As A with location allowed, open **Nearby** and scroll.
**Expected:**
- a header line **Within ~N km of you**;
- rows newest first:
  - avatar and name (B, C), or **You** on your own farts;
  - "N hours ago", or "less than an hour ago" for others' recent farts;
  - flavor badge, intensity bars, the words (or the no-words line);
  - "💀🤢 12 reactions" style counts, or **Be the first to react**;
  - **Under 1 km away** / **~3 km away** on others' farts (never on yours, never finer than 1 km);
  - **View on Map**;
- with 25+ farts, more rows load as you near the bottom, with a small spinner;
- pulling down refreshes the list;
- no exact address or coordinates anywhere on a row.

**3. No location: map area and the chip.** Android ☐ iOS ☐
Turn off location for the app in system settings (or start fresh and deny it on the map). Pan the Map somewhere with farts, then open **Feed → Nearby**. Tap **Use my location**, allow it. Then deny permanently (Android: "Don't allow" twice; iOS: Settings → Never) and tap the chip again.
**Expected:**
- opening the Feed never shows a permission prompt by itself;
- without location: **Around where your map was** and a **Use my location** chip; the rows are around the last map position and show no distances;
- tapping the chip asks for location once; after allowing, the list reloads around you and the header switches to **Within ~N km of you**;
- when permanently denied, the chip opens the app's system settings instead.

**4. Quiet area widens.** Android ☐ iOS ☐
As A in a spot with fewer than 20 nearby public farts, open **Nearby**.
**Expected:** the header reads **Within ~2 km of you** (instead of ~1 km) and the line **It's quiet nearby, so we looked further.** shows under it.

**5. Following list.** Android ☐ iOS ☐
As A following B (not C), open **Following**.
**Expected:**
- B's PUBLIC and FOLLOWERS farts, newest first, from anywhere (including far away), with distances when A has a location;
- no farts by C, and none of A's own;
- reaction counts match what the fart's sheet shows;
- after B deletes a fart, it's gone from the list on the next refresh.

**6. Open a fart in place.** Android ☐ iOS ☐
Tap a row (not the button). React. Drag the sheet up, then down. Pull the list to refresh.
**Expected:**
- the shared fart sheet opens over the Feed at half height; the list above stays scrollable, and tapping another row swaps the sheet;
- react, sound, report and block all work as on the Map;
- dragging down or Back closes the sheet and stays on the Feed;
- after the refresh, the row's count includes your reaction.

**7. View on Map and back.** Android ☐ iOS ☐
On any row, tap **View on Map**. Press Back. Repeat, but this time close the sheet on the Map first, then press Back.
**Expected:**
- the app switches to the Map with that fart's sheet open, centred on it;
- Back from the Map (sheet open or closed) returns to the Feed, on the same segment and scroll position;
- closing the sheet alone keeps you on the Map;
- after switching to another tab from the Map, Back no longer returns to the Feed (normal tab behaviour);
- Android: with the Map showing a fart from the Feed, tap a fart push. Back then follows the push, not the Feed.

**8. Authors open profiles.** Android ☐ iOS ☐
Tap B's name or avatar on a row, then press Back. Tap your own **You** row's name. Open a fart's sheet and tap its author row.
**Expected:**
- B's profile opens over the Feed; Back returns to the Feed where you were;
- your own name does nothing (the row tap still opens the sheet);
- the sheet's author row also opens B's profile.

**9. Empty states.** Android ☐ iOS ☐
- Nearby in a spot with no public farts at all (even widened).
- Following as an account that follows nobody.
- Following as an account whose people haven't logged anything.

**Expected:**
- Nearby: **Dead air around here.** with **Log the first one** (opens the log sheet on the Map) and **Open the map**;
- follows nobody: **Your people list is empty.** with **Find people on the map**, which opens the Map on the **Everyone** tab;
- people quiet: **Your people are holding it in.** with **Check Nearby**, which switches segments.

**10. Block from the Feed.** Android ☐ iOS ☐
On one of C's rows, open the sheet → ⋯ → **Block** and confirm.
**Expected:** all of C's rows disappear from both segments right away; your own rows never disappear. After unblocking C (Settings or C's profile), C's rows return on the next refresh.

**11. Teens stay out of Nearby.** Android ☐ iOS ☐
As A near T's farts, open **Nearby**. Then sign in as T and open **Nearby** and **Following**.
**Expected:**
- A never sees T's farts in Nearby (teens can't post PUBLIC);
- as T, Nearby shows adults' public farts (if any), and the Feed works the same, with no Following content unless T follows someone who approved;
- nothing on the Feed offers a purchase.

**12. Offline and errors.** Android ☐ iOS ☐
- With the Feed loaded, turn on airplane mode, leave the app for a moment, come back and pull to refresh.
- In airplane mode, scroll to the end of a long list.
- Force-quit, turn on airplane mode on a fresh install or a segment you never opened, and open it.

**Expected:**
- an **Offline · showing what we had** banner over the cached rows;
- a failed next page shows **That one got stuck.** with **Try again** at the bottom; it works once you're back online;
- a failed refresh keeps the rows you had;
- with nothing cached: **The feed got clogged.** with **Try again**;
- first loads show 4 grey placeholder rows, not a spinner.

**13. Coming back to the tab.** Android ☐ iOS ☐
Scroll down Nearby. Switch to the Map and back. Tap **Feed** in the bottom bar while already on it. Then leave the Feed for 5+ minutes and come back.
**Expected:**
- switching tabs keeps your scroll position;
- tapping **Feed** while on it scrolls to the top;
- after 5+ minutes away, the list refreshes by itself (a quick pull-to-refresh spinner).

**14. Delete your own fart.** Android ☐ iOS ☐
Open one of your own rows' sheet and delete it.
**Expected:** the delete confirmation, then the row is gone from both segments. If it was your only row in Nearby, the empty state shows.

## Edge cases worth a quick look
- **Double taps** on a row, **View on Map** or an author: only one sheet, map jump or profile opens.
- **Rotation** on the Feed with a sheet open: the list, segment and sheet survive.
- **Largest text size:** rows, the segment switch and the header stay readable; buttons stay tappable.
- **Screen reader:** each segment reads as a tab with its position; the author reads "Open B's profile"; **View on Map** and the location chip are buttons; placeholder rows read "Loading".
- **Official landmark farts** in Nearby (if any on dev): the author reads **Fart Map Official** and doesn't open a profile.

## Reporting a bug
Use the GitHub **Bug report** form. Title it `feed case N: …` with the label `bug`. Include the device, the account type (adult or teen, not the email or uid) and what you saw versus what was expected.

## When it passes
Tell me "feed passes" (or list what failed). I'll set the epic to Done, or fix the problems as follow-up chunks.
