# Log a fart: owner test plan

Covers chunks 2–5 (#91, #93, #94, #96). This epic built:
- the server side: a one-log-per-60-s throttle, a future-time bound, and a banned-word check that hides a matching fart and files a report;
- the log sheet over the map: location card with Adjust (500 m), avatar and sound rows, flavor, intensity, when, story, visibility, the draft that survives a close;
- the "All" picker sheets for avatars and sounds, with locked items and the unlock sheet;
- the confirmation: marker drop, the logged card, one question per log (notifications, then Link Google for guests), and a refused log coming back as the draft.

Still placeholders until their epics:
- Buy on the unlock sheet says it opens soon (`store`); rewarded ads arrive with `monetization-plumbing`;
- the starter-pack offer after a log (`store`) and Share on the logged card (`share-fart`);
- iOS push for reactions (`push-ios`).

## Before you start
- [ ] The dev backend has chunks 2–3: the **Deploy backend** workflow ran green on their merges (300df26 and 8fad71c, done).
- [ ] `planning/OwnerTodo.md`: **Re-seed the dev catalog** (so locked avatars and sounds exist) and **Review and seed the banned-term list** (so the as-you-type check knows the words).
- [ ] Build the **dev** variant. Android: `./gradlew :androidApp:installDevDebug`. iOS (Mac): Xcode scheme `FartMap Dev`.
- [ ] Fresh installs (or Settings → sign out), so the "first log" moments happen: one **guest** account and one **Google-linked** account. For case 6, one account whose age band is 13–17.
- [ ] Android 13+ for the notification question (older Android never asks; it goes straight to the Link question for a guest).

## Cases

**1. Every way in.** Android ☐ iOS ☐
Tap 💨. Close the sheet. Pan the map to an area with no farts and tap **Be the first** on the empty card. Close. Open the Feed tab with nothing in it and tap its log button.
**Expected:** each opens the same log sheet over the Map tab, with the tab bar hidden. The Feed button switches to the Map tab first. Closing brings the tab bar back.

**2. Location.** Android ☐ iOS ☐
On a fresh install, open the sheet. Tap **Use my location** and allow. Then repeat with the permission denied for good ("Don't allow" twice on Android, "Don't Allow" on iOS), with location services off, and (Android) with **Approximate** only.
**Expected:**
- before asking: "We need your spot to drop it. Your exact spot stays private." and **Let It Rip** disabled, while the other fields already work;
- allowed: a shimmer ("Sniffing out your spot…"), then a map thumbnail and "Right here";
- denied or services off: "Location is off for Fart Map." with **Open settings**;
- approximate: "Roughly here" with **Turn on precise**, and logging still allowed;
- no coordinates written anywhere.

**3. Adjust the spot.** Android ☐ iOS ☐
Tap **Adjust**, drag the map far away, then **Use this spot**. Adjust again and press back.
**Expected:** the sheet shrinks to a bar, the map shows a centre pin and a faint 500 m circle, and the map can't be dragged outside it. **Use this spot** moves the thumbnail's pin. Back leaves adjust mode first; the sheet stays.

**4. The fun fields.** Android ☐ iOS ☐
Pick an avatar, a sound (it plays once; silent mode stays silent), each flavor step, slide the intensity, try the **When** chips and **Pick…**, type a story past 280 characters.
**Expected:** flavor runs 🌸 Fresh → 💀 Lethal (Stinky first), intensity Whisper → Window-shaker. **Pick…** won't allow the future or more than 24 h back. The counter turns red past 280. There is no Voice row.

**5. Banned word.** Android ☐ iOS ☐
Type a word from the seeded list into the story, then remove it.
**Expected:** the word is underlined, "Keep it funny, not foul. Swap that word." shows and **Let It Rip** is disabled; removing it lights the button again.

**6. Who sees it.** Android ☐ iOS ☐
On an adult account look at the visibility control, pick Private and log. Open the sheet again. Then on the 13–17 account.
**Expected:** adult: Public · Followers · Private with Public first time, and "Your exact spot stays private."; the next sheet remembers Private. 13–17: only Followers · Private, no mention of Public.

**7. Picker sheets and locked items.** Android ☐ iOS ☐
Tap **All ›** on the avatar row, then on the sound row. Tap a locked sound's ▶, then the locked row. Back out of each sheet.
**Expected:**
- avatars in a 3-column grid, sounds as a list starting with "No sound"; **Yours** first, **Unlock more** with 🔒 after;
- an avatar tap selects and closes; a sound tap selects, plays and stays open (**Done** closes);
- ▶ plays a locked sound once; the locked row opens the unlock sheet over the picker, where Buy says it opens soon;
- back closes only the top sheet each time, and the log sheet keeps everything.

**8. Let it rip (online).** Android ☐ iOS ☐
On a fresh account, log with a sound and an avatar.
**Expected:**
- a heavy buzz, the sound plays, the sheet slides away and the map flies to the fart;
- the avatar marker drops in with a puff and a light buzz (with reduce motion on, it just fades in);
- the card above 💨 reads **Logged. The world felt it.** with **View**; **View** opens the fart's sheet.

**9. One question per log.** Android ☐ iOS ☐
On the guest account: log (case 8), wait. Answer **Not now**. Wait 60 s, log again, wait. Then log a third time.
**Expected:**
- 1st log: after about 1.5 s the card grows "Want to know when someone reacts?" with **Ping me** / **Not now**. It doesn't fade. **Ping me** shows the system popup and then the card closes;
- 2nd log: "Keep this one forever?" with **Link Google**; the button shows a spinner while linking and the result shows as a snackbar;
- 3rd log: a plain card that fades after about 5 s. Neither question ever comes back, also after restarting the app;
- on a linked account, only the notification question ever shows.

**10. The card goes away.** Android ☐ iOS ☐
After a log, tap the map; next log, swipe the card down; next, switch to the Feed tab; next, tap 💨.
**Expected:** each closes the card at once. A pan alone doesn't, but the plain card still fades after about 5 s. The voice lines change from log to log and never repeat back to back.

**11. Cooldown.** Android ☐ iOS ☐
Log, then open the sheet again right away.
**Expected:** the button is dimmed and counts down "Reloading the cannon… 42s"; the fields stay editable; at 0 it lights up.

**12. Close keeps the draft.** Android ☐ iOS ☐
Fill in a story and a flavor, swipe the sheet down. Open it again; then close, kill the app, open it and the sheet again. Tap **Discard**.
**Expected:** "Picked up where you left off." with everything as you left it, also after the kill (but the location is found again). **Discard** resets the form.

**13. Offline.** Android ☐ iOS ☐
Turn on airplane mode, open the sheet and log. Turn it off.
**Expected:** "Offline: it'll post when you're back." above the button. After the log the marker drops half-transparent and the orange card reads "Queued. It'll post when you're back online." Back online the marker turns solid; others see it.

**14. A refused log comes back.** Android ☐ iOS ☐
Turn on airplane mode. Log once, wait out the 60 s countdown, log again. Turn airplane mode off: both logs reach the server at the same moment, so the server's 60 s throttle refuses the second.
**Expected:** the first fart posts. The second fart's marker disappears and a snackbar says "Didn't make it out. It's back in your log sheet." with **Open**, which opens the sheet with that log's story and picks.

**15. Hidden by the word filter.** Android ☐ iOS ☐ (optional)
In the Firestore console, put a word from the list into the `description_text` of one of your own Public farts.
**Expected:** within seconds it's hidden for others; you still see it, with "A word in this one tripped our filter. A human will take a look." A `system_banned_term_…` report appears in `moderation_reports`.

**16. Screen reader and text size.** Android ☐ iOS ☐
With TalkBack / VoiceOver, go through the sheet and log; then repeat with the largest text size.
**Expected:** every row and chip is read with its name and state (locked, selected); the logged card is announced and its question title is read as a heading; nothing important is cut off at large text.

## If something fails
File a GitHub **Bug report** (`.github/ISSUE_TEMPLATE/bug.yml`) per failure, with the case number and the platform. Fixes come in as follow-up chunks of this epic.
