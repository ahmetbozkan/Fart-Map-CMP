# Share a fart: owner test plan

Covers chunks 2–3 (#119, #120) and the close. This epic adds:
- **the share card:** a 9:16 image of one of your farts (avatar, flavor, intensity, your words, your name, your streak from 2 days, a made-up map). It never shows a place or a time of day;
- **Share** on your own fart's sheet (beside **Play sound**, and again at full height) and on the **Logged!** card after you log;
- **the preview sheet:** the exact image, **Share it** (the system share sheet) and **Save image** (Photos / Gallery);
- **share text** with the image: a voice line plus the store link(s).

Not part of this epic, so don't report these as bugs:
- sharing other people's farts, square or animated cards, card themes, QR codes, place names (journey decision 15);
- a web landing page or links that open the app (ADR-0035, post-launch);
- **the App Store link is missing** from the share text until the App Store Connect record exists (`OwnerTodo.md` F). Only the Google Play link shows, and it reaches a live page only once the app is published;
- Instagram Stories and TikTok drop the share text and keep only the image. That's how those apps work.

## Before you start
- [ ] Nothing to deploy: no backend change.
- [ ] Build the **dev** variant. Android: `./gradlew :androidApp:installDevDebug`. iOS (Mac): Xcode scheme `FartMap Dev`.
- [ ] Install **Instagram**, **TikTok** and **WhatsApp** (or another chat app) on both test phones, signed in.
- [ ] Accounts:
  - **A**: 18+, with a few farts: one PUBLIC, one FOLLOWERS, one PRIVATE, one with no words, one with a sound, and a streak of 2+ days if you have one (log on two days in a row);
  - **B**: someone else with a fart near A;
  - **T**: 13–17, with a FOLLOWERS fart.
- [ ] For case 7, an Android 9 (or older) phone or emulator if you have one; otherwise skip that part.

## Cases

**1. Share sits only on your own farts.** Android ☐ iOS ☐
As A, open one of your farts on the Map, then one of B's. Open your own fart from the Feed and from your profile's history too.
**Expected:**
- your fart: **↗ Share** next to **▶ Play sound** (or on its own when there's no sound), and a full-width **Share** at full height above the area line;
- B's fart and any official landmark: no Share anywhere;
- from the Feed and your profile, your fart's sheet has Share as well.

**2. The preview.** Android ☐ iOS ☐
Tap **Share** on your PUBLIC fart with words.
**Expected:**
- a sheet titled **Your fart, framed** with the card, a brief grey shimmer, then the card itself;
- the card shows your avatar, the intensity word (e.g. **RATTLER**) in the flavor colour with a meter, the flavor and percent, your words in quotes, **dropped by** your name, **🔥 N-day streak** if it's 2+, the day (e.g. **DEC 19**) and the footer **Fart Map · on the App Store & Google Play**;
- no place name, address, coordinates or time of day anywhere;
- **Share it** and **Save image** turn on once the card shows; **✕**, swipe down and Back close the sheet where you were.

**3. Share to Instagram Stories.** Android ☐ iOS ☐
In the preview tap **Share it**, pick **Instagram**, choose **Story**, and post (or post to Close Friends).
**Expected:**
- the system share sheet opens with the card image;
- the Story shows the full 9:16 card, sharp, with nothing cut off;
- back in Fart Map, the preview has closed and **Out in the wild. Godspeed. 💨** shows at the bottom.

**4. Share to TikTok.** Android ☐ iOS ☐
Repeat with **TikTok** (photo post or story).
**Expected:** TikTok receives the card image; back in the app, the preview has closed with the same line.

**5. Share to a chat: the text and link.** Android ☐ iOS ☐
Share to **WhatsApp** (or Messages) and send it to yourself.
**Expected:**
- the image plus the text **Just dropped a <word> on Fart Map 💨 Get it:** and the Google Play link on its own line;
- the link opens the Play Store page for Fart Map (a "not found" page is expected until the app is published).

**6. Back out of the share sheet.** Android ☐ iOS ☐
Tap **Share it**, then close the system share sheet without picking anything.
**Expected:** you're back on the preview, still open, no "Out in the wild" line; **Share it** works again right away.

**7. Save image.** Android ☐ iOS ☐
Tap **Save image**. On iOS, answer the Photos prompt with **Allow**. Then, on a second account or after resetting permissions, deny it and tap **Save image** again, then tap **Open Settings**.
**Expected:**
- a short spinner on **Save image**, then **Saved to your Photos. Frame it.** (iOS) / **Saved to your Gallery. Frame it.** (Android);
- the card is in Photos / the gallery (Android: the **Fart Map** album under Pictures), at full size;
- iOS asks only for permission to **add** photos, with a Fart Map voice line;
- denied: **Can't save without photo access.** with **Open Settings**, which opens the app's page in system settings; **Share it** still works;
- Android 10+: no permission prompt at all. Android 9 or older: one storage prompt, with the same refused behaviour.

**8. Share right after logging.** Android ☐ iOS ☐
Log a new fart with words. On the **Logged!** card, tap **Share** before it fades.
**Expected:**
- the card shows **Share** next to **View**; tapping it stops the fade bar and opens the preview over the map;
- the card shows the fart you just logged;
- if this log extends your streak, the streak on the card may update a moment later (the shimmer shows briefly again);
- after sharing, or closing the preview, the **Logged!** card is gone and the map is as before;
- when the card is asking a question (notifications or linking your account), it shows no Share button.

**9. Every visibility and age.** Android ☐ iOS ☐
As A, share your FOLLOWERS and PRIVATE farts. As T, share one of T's farts.
**Expected:** all three can be shared and look the same as case 2. Nothing on the card shows who can see the fart.

**10. No words, no streak.** Android ☐ iOS ☐
Share your fart with no words, from an account whose streak is 0 or 1.
**Expected:** the card says **No words. Just vibes.** in grey italics and has no streak chip, and the layout closes up without a gap.

**11. Offline.** Android ☐ iOS ☐
Turn on airplane mode and open the preview on one of your farts. Tap **Save image**, then **Share it** → a chat app (it will send later).
**Expected:** the card draws, saves and opens the share sheet offline.

## Edge cases worth a quick look
- **Double tap** on **Share it**: only one system share sheet opens.
- **Rotation** (Android) with the preview open: the preview closes; one tap on Share reopens it.
- **iPad** (if you have one): the share sheet opens as a popover and doesn't crash.
- **Largest text size:** the preview's title and buttons stay readable and tappable. The card itself is a fixed image and doesn't grow.
- **Screen reader:** the card reads as "Share card: <word>, <flavor>, dropped by <name>"; the shimmer reads "Drawing your card"; ✕ reads "Close".
- **Long words and names:** a caption of 4+ lines ends in "…" on the card; a long name fits.

## Reporting a bug
Use the GitHub **Bug report** form. Title it `share-fart case N: …` with the label `bug`. Include the device, the target app (Instagram, TikTok, …), the account type (adult or teen, not the email or uid) and what you saw versus what was expected. A screenshot of the shared card helps.

## When it passes
Tell me "share-fart passes" (or list what failed). I'll set the epic to Done, or fix the problems as follow-up chunks.
