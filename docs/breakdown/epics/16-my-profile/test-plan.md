# My profile and progress: owner test plan

Covers chunks 2–4 (#99–#101). This epic built:
- the server-kept streak (local day, best streak), countries marked (bundled borders, disputed areas count as none) and the timezone sent with each fart;
- the Profile tab as one scroll: identity, 🔥 streak, Farts / Reactions / Countries cards, the countries sheet, the Collection card, "My farts" history with paging;
- the 🔥 streak on the Map top bar;
- the Edit profile sheet: name (3–24, 🎲 random), avatar grid, Save online only, 3 renames a day, the server swapping a banned name and the one-time notice.

Still placeholders until their epics:
- the Store tab is today's Wardrobe (`store`);
- Achievements and Tasks are not shown (post-launch);
- others can't see your stats (`other-profiles`).

## Before you start
- [ ] The dev backend has chunk 4: the **Deploy backend** workflow ran green on its merge (0109f0f). It deploys the rename rules and `onProfileNameWritten`. Chunk 2's run (49fbef2) is already green.
- [ ] Build the **dev** variant. Android: `./gradlew :androidApp:installDevDebug`. iOS (Mac): Xcode scheme `FartMap Dev`.
- [ ] Account **A** on both devices (or one each). A second account **B** helps for case 9.
- [ ] Know the phone's local time: cases 2–3 depend on the local day.

## Cases

**1. Profile at a glance.** Android ☐ iOS ☐
Open the Profile tab with an account that has a few farts.
**Expected:**
- one scroll: avatar, name and "Wearing …", **Edit profile**; the 🔥 streak with "day streak" and "best N" in orange; three cards with icons: **Farts**, **Reactions**, **Countries**;
- a guest sees the **Link Google** card; a linked account doesn't;
- the **Collection** card shows owned avatars (ON on the worn one), at least one locked premium avatar, "N looks still out there", **Store ›** and **Browse**;
- **My farts** below, newest first, each row with flavor and intensity, a story line, time ago, a visibility tag and the reaction count;
- ⚙ in the top bar opens Settings.

**2. Logging updates everything.** Android ☐ iOS ☐
Note the streak, Farts and Countries. Log a fart (first one today), then go back to Profile.
**Expected:**
- within a few seconds: Farts +1; the new fart tops **My farts**;
- the streak: first fart ever → 1; logged yesterday too → +1; nothing yesterday → 1 (best stays);
- the Map top bar shows the same 🔥 number;
- a second fart today changes the total but not the streak.

**3. Calm streak copy.** Android ☐ iOS ☐
Look at the streak block on a day you haven't logged yet but did yesterday; on an account with no farts; and after a missed day.
**Expected:** "today's still open"-style hint with no countdown or warning; a fresh account invites a first log; a lapsed streak shows 0 · best N with a cheeky restart line. Never "you'll lose it".

**4. Countries.** Android ☐ iOS ☐
Tap the Countries card. If you can, log one fart in a second country (or ask a tester abroad on your account).
**Expected:** a sheet listing each country with flag, name and ISO code; the new country appears after the log. A fart at sea or in a disputed area adds none.

**5. Opening a fart from history.** Android ☐ iOS ☐
Scroll **My farts**, tap a row, then close the sheet.
**Expected:** the app switches to the Map with that fart's sheet open. Closing it stays on the Map. Back on Profile, the list is where you left it.

**6. Long history and paging.** Android ☐ iOS ☐
With 25+ farts, scroll to the bottom of **My farts**. Then turn on airplane mode and scroll further.
**Expected:** more rows load as you near the end, no duplicates or gaps; offline, a retry row appears and loads once you're back online. A moderation-hidden fart carries a "hidden" badge; a deleted one is gone.

**7. Empty profile.** Android ☐ iOS ☐
Sign in as a fresh guest (no farts).
**Expected:** a joke and **Log your first**; tapping it switches to the Map with the log sheet open.

**8. Collection card.** Android ☐ iOS ☐
Tap **Store ›**, then **Browse**, then a locked tile.
**Expected:** Store and Browse switch to the Store tab. A locked tile opens the unlock sheet with no ad option; unlocking (if you can) wears the avatar.

**9. Edit profile: name and avatar.** Android ☐ iOS ☐
Tap **Edit profile**. Type "Yo", then 25 characters, then a name with a line break pasted in, then a clean name. Tap 🎲. Pick another avatar. Save.
**Expected:**
- inline errors: too short, too long, "one line of plain text"; Save is off while there's an error or nothing changed;
- 🎲 fills a funny generated name;
- Save shows a spinner, then the sheet closes with **Looking good, <name>.**;
- the header shows the new name and avatar at once; as B, your new name shows on your farts.

**10. Discard.** Android ☐ iOS ☐
Open Edit profile, change the name, then swipe the sheet down (and try ✕ and system back).
**Expected:** **Discard changes?** with **Discard** / **Keep editing**; Keep editing keeps what you typed; with no changes the sheet just closes.

**11. Locked avatar in the sheet.** Android ☐ iOS ☐
In Edit profile, tap a locked avatar.
**Expected:** the unlock sheet opens. After an unlock the avatar becomes selected in the edit sheet (not saved until Save).

**12. Rename limit.** Android ☐ iOS ☐
Rename three times today, then open Edit profile again.
**Expected:** the name field is locked with **3 renames a day. Try again tomorrow.**; changing only the avatar still saves. Tomorrow (UTC day) renames work again.

**13. Offline Save.** Android ☐ iOS ☐
Open Edit profile in airplane mode, change the name, tap Save. Turn the connection back on and tap Save again.
**Expected:** an offline note and nothing saved while offline; after reconnecting, Save works without reopening the sheet.

**14. Banned name reset.** Android ☐ iOS ☐
Typing a banned word is blocked in the app. To test the server, in the Firestore console set `users/<A's uid>.display_name` to a name with a banned word.
**Expected:** within seconds the name changes to a generated one; next time A opens Profile a notice says the name didn't pass the filter, with **Got it**; after Got it it doesn't come back.

## Edge cases worth a quick look
- Rotate the phone with the edit sheet open: it closes (one tap reopens it); nothing is half-saved.
- Log a fart offline before midnight and sync after: the streak counts the day you logged (within 48 h).
- Change the phone's timezone and log: the streak follows the new local day.
- Text size at the largest setting: Profile cards and the edit sheet stay readable and scrollable.
- Screen reader: the streak, the stat cards and the avatar tiles read their value and state ("locked", "equipped").

## When it passes
Tell me "my-profile passes" (or list what failed). I'll set the epic to Done, or fix the problems as follow-up chunks.
