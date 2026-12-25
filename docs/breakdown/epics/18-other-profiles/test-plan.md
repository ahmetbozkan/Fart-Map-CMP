# Other people: owner test plan

Covers chunks 2–4 (#110–#112). This epic built:
- the backend: a public copy of each user's numbers (`public_stats`), the Follow signal the rules control (`follow_gates`), "farts by author" for followers, and user reports;
- **someone's profile:** identity, Followers · Following counts, the Follow button (Follow / Request / Requested / Following) with its confirm sheets, the 🔥 streak and Farts / Countries cards, "Their farts", the ⋯ menu with Report and Block, the blocked and "left the building" cards, and "Get this look" on their avatar;
- **ways in:** the author row on a fart's map sheet and Android follow-push taps;
- **Followers / Following lists:** Remove, a teen's request inbox, "+N young fans", the "Show who I follow" switch, someone's opted-in Following list, and the counts on My profile.

Not built yet, so don't report these as bugs:
- **iOS push taps** come with `push-ios`, which waits on the Apple account. On iOS, check everything except tapping a push.
- There is **no people search** at launch (journey decision 5).
- "Unblock in Settings" in the block dialog points at `settings-safety`; today you unblock from the profile itself.

## Before you start
- [ ] The dev backend has chunk 2. The **Deploy backend** workflow ran green on its merge (ae35207).
- [ ] The one-time backfill ran on dev (`planning/OwnerTodo.md`, "Backfill public stats and follow gates"). Without it, accounts older than that deploy show zeros and no Follow button.
- [ ] Build the **dev** variant. Android: `./gradlew :androidApp:installDevDebug`. iOS (Mac): Xcode scheme `FartMap Dev`.
- [ ] Accounts. Each needs a name and a few farts, and for D, ideally a fart in a second country:
  - **A** and **B**: two 18+ accounts, signed in on two devices (or switch between them);
  - **T** and **U**: two 13–17 accounts (age band chosen at first run).
- [ ] Android: notifications allowed for the app, so case 5 can show a push.

## Cases

**1. Opening someone from the map.** Android ☐ iOS ☐
As A, open one of B's farts on the Map (Everyone tab) and tap the author row on its sheet.
**Expected:**
- a full-screen page with no bottom bar: ← and ⋯ on top;
- B's avatar, name and "N followers · M following";
- a **Follow** button;
- the 🔥 streak card with "best N";
- **Farts** and **Countries** cards with the same numbers B sees on their own Profile tab;
- **Their farts**, newest first, with no location shown.

Back returns to the Map with the sheet still open. On one of your own farts, the author row opens your Profile tab instead. Official markers have no tappable author.

**2. Follow and unfollow an adult.** Android ☐ iOS ☐
As A on B's profile, tap **Follow**. Then tap **Following**.
**Expected:**
- following is instant: a short spinner, then **Following**, and B's follower count goes up by 1;
- B's friends-only farts now appear under **Their farts** with a small **Friends** tag;
- tapping **Following** opens **Unfollow B?** with "They won't be told…". **Unfollow** goes back to **Follow**; **Cancel** keeps it;
- in airplane mode, tapping Follow says "You're offline. Following needs a connection."

**3. Their farts open on the Map, and Back returns.** Android ☐ iOS ☐
On B's profile, tap one of their farts. Close the sheet (or press Back). Then repeat with two different farts.
**Expected:**
- the app switches to the Map with that fart's sheet open;
- closing the sheet or pressing Back brings you back to B's profile, at the top;
- hopping profile → fart → profile a few times doesn't pile up pages: a few presses of Back always gets you home;
- with 25+ farts, more rows load as you scroll down.

**4. Friends map tab (the epic's "done when").** Android ☐ iOS ☐
As A, follow B. Open the Map's **Friends** tab where B has farts.
**Expected:** B's farts show there. After you unfollow B, they leave the Friends tab.

**5. Follow push to the profile.** Android ☐ iOS: not yet (`push-ios`)
As B, have the app in the background. As A, follow B.
**Expected:**
- B gets a new-follower push; tapping it opens A's profile over the Map;
- a request push (case 7) opens B's lists on **Followers**, with the request on top;
- if B's lists were already open on **Following**, the push switches to **Followers**.

**6. Teens: no Follow for adults, Request between teens.** Android ☐ iOS ☐
Open T's profile as A (from a link or an old push: T's farts aren't on A's map). Then open T's profile as U (from a FOLLOWERS fart if they follow each other, or from T's list).
**Expected:**
- as A: name, avatar, counts and stats, **no button**, and "Nothing public here yet." Nothing on the page says "teen";
- as U: **Request** → **Requested**. Tapping **Requested** asks **Cancel request?** with **Cancel request** / **Keep it**.

**7. Teen request inbox.** Android ☐ iOS ☐
As U, request T. As T, open Profile and tap the follower count.
**Expected:**
- the lists page opens on **Followers**, with U's request on top and **Approve** / **Decline**;
- **Approve**: U moves into the followers, and U's button turns into **Following**;
- **Decline**: the request disappears without a confirm, and U is not told (U still sees **Requested**);
- the requests header counts the pending requests.

**8. My Followers and Following.** Android ☐ iOS ☐
As B (followed by A and by teen T), tap **followers** on My profile, then swipe to **Following**.
**Expected:**
- **Followers** lists A with **Remove**. Remove asks "Remove A?" ("…They won't be told, and they can follow again."); confirming removes A, and A's button on B's profile goes back to **Follow**;
- a last line reads **+1 young fan**, with "Under 18, so they stay anonymous. They still count." It shows no name and can't be tapped;
- **Following** lists who B follows, each with **Following** (opens the Unfollow sheet);
- tapping a row opens that person's profile;
- swiping and tapping the tabs both switch lists, and the tab you tapped stays put.

**9. "Show who I follow".** Android ☐ iOS ☐
As B on **Following**, read the switch line. Turn **Show who I follow** on. As A, open B's profile and tap **following**. Then, as B, turn it off.
**Expected:**
- off: "Off: only you can see this list." On (adult): "On: anyone who opens your profile can see this list.";
- as A, with B's switch on: the count is tappable (a small ›) and opens **B follows**, which lists rows only, with no buttons;
- with B's switch off: the count is plain text and doesn't open anything;
- as T (teen) with the switch on: "On: other teens who open your profile can see this list." A never gets a tappable count on T's profile; U does.

**10. Report a user.** Android ☐ iOS ☐
As A on B's profile, tap ⋯ → **Report**, pick a reason, and send.
**Expected:**
- the sheet says **Report B** with "About their name or avatar. They won't know it was you.";
- the minor-safety reason is listed first;
- after sending, it offers to also block;
- in the Firestore console, a new `moderation_reports` doc has `target_type: "USER"` and B's uid. Nothing happens to B automatically (review queue only).

**11. Block and unblock.** Android ☐ iOS ☐
As A (following B), tap ⋯ → **Block**, then confirm. Then tap **Unblock**.
**Expected:**
- the dialog reads **Block B?** with the "You won't see their farts…" text, which also says that your public farts stay visible to them;
- after blocking, the page becomes B's avatar and name, "You blocked them. Out of sight, out of nose." and **Unblock**. A's follow of B is gone;
- as B on A's profile: no Follow button and "Nothing public here yet." Nothing says "blocked";
- after **Unblock**, the normal profile returns with **Follow**. The old follow doesn't come back.

**12. "Get this look".** Android ☐ iOS ☐
On B's profile, tap B's avatar: first with B wearing a premium avatar you don't own, then a free one.
**Expected:**
- premium: the avatar art, its name, **Premium**, "B is rocking this one. It could be yours." and **See in Store**, which switches to the Store tab;
- free or owned: **Wear it** swaps your avatar, with "New look on. Looking sharp.";
- if you already wear it: "You're already wearing it. Twins!";
- no ad option, no timer and no pressure copy.

**13. Missing, failed and offline.** Android ☐ iOS ☐
- Open the profile of an account that was deleted (from an old push or a fart still on your map).
- Open a profile in airplane mode, both one you've seen before and a new one.
- Open your lists in airplane mode and tap **Remove**.

**Expected:**
- a deleted account shows **This farter has left the building** with **Back**;
- offline, a profile you've seen before shows its cached data with a quiet offline line;
- a profile you've never opened shows **Couldn't sniff this one out** with Retry after about 10 seconds, and Retry works once you're back online;
- in the lists offline, actions say "That needs a connection. Try again when you're back online." The **Show who I follow** switch still flips and syncs later.

**14. My profile counts.** Android ☐ iOS ☐
On your own Profile tab, look under your name.
**Expected:** "N followers · M following", both tappable, each opening the lists on that tab. The numbers match the lists (plus any young fans).

## Edge cases worth a quick look
- **Double taps:** double-tap an author row, a list row or a push. Only one page opens.
- **Rotation:** rotate on someone's profile and on the lists page. Nothing resets oddly, and an open confirm sheet stays or closes cleanly.
- **Largest text size:** the counts line, the Follow button and list rows stay readable and tappable.
- **Screen reader:**
  - the Follow button reads its state ("Following B. Double tap to unfollow.");
  - the counts read as buttons only when they open something;
  - the switch reads as a switch.
- **Private farts:** log a PRIVATE fart as B. B's public **Farts** count goes up for A, as decided, but the fart never shows under **Their farts**.

## Reporting a bug
Use the GitHub **Bug report** form. Title it `other-profiles case N: …` with the label `bug`. Include the device, the account type (adult or teen, not the email or uid) and what you saw versus what was expected.

## When it passes
Tell me "other-profiles passes" (or list what failed). I'll set the epic to Done, or fix the problems as follow-up chunks.
