# View and react: owner test plan

Covers chunks 2–4 (#86–#88). This epic built:
- the reaction push, batched per fart: the first reaction buzzes, later ones within the hour quietly update it with "+N more" (Android);
- the server-only `is_supporter` flag and the gold ⭐ SUPPORTER chip;
- the full-height fart detail: Flavor and Intensity cards, the sound card with the "In the Store ›" tag, the labeled reaction grid, the distance + blur footer, the hidden-after-reports banner;
- the rebuilt report sheet: reasons with hints, the danger line, "Also block them".

Still placeholders until their epics:
- iOS reaction push (`push-ios`);
- "In the Store ›" opens today's Wardrobe (`store`);
- nobody is a supporter unless you set the flag by hand (`store` sets it later);
- Share and author → profile (`share-fart`, `other-profiles`).

## Before you start
- [ ] The dev backend has chunk 2: the **Deploy backend** workflow ran green on its merge (c433cf1, done). It deployed the push batching and the `reaction_push_windows` TTL.
- [ ] Build the **dev** variant. Android: `./gradlew :androidApp:installDevDebug`. iOS (Mac): Xcode scheme `FartMap Dev`.
- [ ] Two accounts on two devices: **A** (the author, on Android for the push cases) and **B** (the viewer). A third account helps for case 4.
- [ ] A logs two farts with words, one with a **paid** sound (e.g. Foghorn) and one with a free sound. B must not own the paid sound.
- [ ] For case 2, in the Firestore console set `users/<A's uid>.is_supporter = true` (Boolean).
- [ ] Seeded official markers nearby (see the explore-map test plan, "Before you start").

## Cases

**1. Full detail of someone's fart.** Android ☐ iOS ☐
As B, open A's paid-sound fart from its marker and drag the sheet up.
**Expected:**
- the half-height preview grows into the full detail; the emoji row becomes a labeled grid (Dead · Toxic · RIP · Smelled it · Legend);
- the **Flavor** card shows dots filled to the level and the flavor name; the **Intensity** card shows a bar, the % and a word (Whisper · Toot · Rumble · Rattler · Window-shaker);
- the sound card names the sound and shows **In the Store ›**; tapping it switches to the Store tab, with no popup;
- the footer reads **📍 About N km from you. The blur is on purpose.** (or **Less than 1 km**); with location off, only **The blur is on purpose.**;
- ⋯ holds Report and Block; there are no text buttons at the bottom.

**2. Supporter badge.** Android ☐ iOS ☐
With `is_supporter = true` on A, open A's fart as B. Then set it to false and reopen.
**Expected:** a gold-outline **⭐ SUPPORTER** chip after A's name; gone when false. Never on official landmarks. B can't set it on themselves (rules refuse it).

**3. Sound and the Store tag.** Android ☐ iOS ☐
As B, play both of A's farts with ▶. As A, open your own paid-sound fart.
**Expected:**
- both sounds play for B; only the paid one has **In the Store ›**;
- on A's own fart there's no tag;
- the tag never flashes on then off while the detail opens.

**4. React and the batched push (Android author).** Android ☐
A puts the app in the background. B reacts to A's fart; then B and a third account react again within a minute or two. After an hour (or with the window doc deleted in the console), B reacts once more.
**Expected:**
- the first reaction buzzes on A's phone;
- each later one replaces that notification silently: the newest reaction's title and **+N more…**, no sound or vibration;
- after the hour, the next reaction buzzes again;
- tapping the notification opens that fart's sheet on the map;
- A reacting to their own fart counts on the fart but sends A no push.

**5. Reactions in the grid.** Android ☐ iOS ☐
As B, tap Toxic, then Legend, then Legend again.
**Expected:** Toxic highlights and its count rises; Legend replaces it; tapping Legend again takes it back. The counts match on A's device.

**6. Your own fart.** Android ☐ iOS ☐
As A, open your fart at full height, then ⋯ → Delete → confirm.
**Expected:** "You", the visibility pill, no Report or Block, no Store tag. Delete asks first, then the sheet closes and the marker disappears for both A and B.

**7. Hidden after reports.** Android ☐ iOS ☐
Have three different accounts report A's second fart.
**Expected:** B and the reporters no longer see it. A still sees it, with **Hidden after reports. Only you can see this. You can still delete it.** at both heights.

**8. Report sheet.** Android ☐ iOS ☐
As B, open a fart → ⋯ → Report.
**Expected:**
- **What's wrong with this one?**, reasons in order: Puts a minor at risk, Harassment threats or hate, Shares private info or location, Sexual content, Illegal stuff, Spam or scam, Something else; hints under the first three and spam;
- **Send report** is disabled until a reason is picked;
- picking **Puts a minor at risk** shows **If someone is in danger right now, contact local emergency services first.** above Send; picking another reason removes it;
- after Send: **Thanks. We'll take a sniff.**, **Done** and **Also block them**;
- swipe down or back closes the sheet and leaves the detail where it was.

**9. Also block them.** Android ☐ iOS ☐
After a report, tap **Also block them** → **Never mind**. Report another of A's farts, then **Also block them** → **Block**.
**Expected:** Never mind closes everything and blocks nothing. Block closes everything, A's farts leave B's map, and A is never told. Unblock from Settings → Blocked people.

**10. Report an official landmark.** Android ☐ iOS ☐
Open an official marker → ⋯ → Report → send.
**Expected:** ⋯ has Report only; the thank-you has **Done** but no **Also block them**; the landmark is not hidden.

**11. Repeat and offline report.** Android ☐ iOS ☐
Report the same fart twice. Then turn on airplane mode and report another.
**Expected:** both show the same thank-you, with no error. Online again, the offline report reaches `moderation_reports` in the console; the repeat leaves just one report.

**12. Official landmark and edge cases.** Android ☐ iOS ☐
Open an official marker at full height; then a fart with no words.
**Expected:** the landmark has no Flavor or Intensity cards and its footer reads **📍 A real place. Go sniff it.** The wordless fart reads **No words. Just vibes.**

**13. Feed uses the same detail.** Android ☐ iOS ☐
Open Feed, tap a row and drag the sheet up.
**Expected:** the same full detail, report sheet and Store link as on the map.

**14. Screen reader and text size.** Android ☐ iOS ☐
TalkBack / VoiceOver on: move through the full detail and the report sheet. Then the largest text size.
**Expected:**
- cards read as one sentence (**Intensity 72 percent, Rattler**; **Flavor Toxic, level 4 of 5**);
- reaction cells read like **Toxic, 12 reactions**;
- each reason reads its label and hint as one radio;
- the danger line is spoken when it appears (check this one: it can't be tested automatically);
- with large text, nothing important is cut off.

## If something fails
File a GitHub **Bug report** (`.github/ISSUE_TEMPLATE/bug.yml`) per failure, with the case number and the platform. Fixes come in as follow-up chunks of this epic.
