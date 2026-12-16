# Follow graph: owner test plan

Covers chunks 2–5 (#104–#107). This epic built:
- the follow model (ADR-0034): instant follows of 18+ users, teen-to-teen requests with silent decline, mutual blocks;
- server-kept follower / following counts, cleanup on unfollow, block and account deletion;
- the three follow pushes and the per-user Friends list;
- the map's **Friends** tab (My · Friends · Global) with its two empty cards.

Not in the app yet, so this plan makes follows by hand in the Firebase console:
- profiles, the Follow button, Followers / Following lists and the request inbox (`other-profiles`);
- tapping a follow push opens nothing beyond the app (the profile it should open comes with `other-profiles`; iOS taps with `push-ios`).

A console write skips the security rules but fires the same server functions an app follow does, so counts, pushes and the Friends list behave as they will. The rules themselves are covered by 360+ emulator tests in CI.

## Before you start
- [ ] The dev backend has chunk 3: the **Deploy backend** runs for #104 and #105 are green (they are, 2026-12-15).
- [ ] Build the **dev** variant. Android: `./gradlew :androidApp:installDevDebug`. iOS (Mac): Xcode scheme `FartMap Dev`.
- [ ] Two 18+ accounts: **A** (the follower) and **B** (the one followed), on two devices, or on one device switching accounts. B has logged a few farts: at least one **Public** and one **Followers**. Push notifications are allowed for B (Android).
- [ ] Optional for case 9: a 13–17 account **T**.
- [ ] The uids of A, B (and T): Firebase console → Authentication → Users → "User UID".

**Making a follow by hand** (cases 2, 8, 9): Firebase console → Firestore → `follow_relationships` → Add document. Document ID `<followerUid>_<targetUid>`, fields:

| Field | Type | Value |
|---|---|---|
| `from_user_id` | string | follower's uid |
| `to_user_id` | string | target's uid |
| `status` | string | `APPROVED` |
| `from_minor` | boolean | `false` (`true` when the follower is T) |
| `requested_at` | timestamp | now |

Unfollowing by hand = deleting that document.

## Cases

**1. Friends with nobody followed.** Android ☐ iOS ☐
As A (following nobody), open the Map and tap **Friends**.
**Expected:**
- the tabs read **My · Friends · Global**;
- no markers, and the card "No crew yet." / "Follow some farters and their farts land here." with **Find farters**;
- **Find farters** switches to **Global**; close and reopen the app: it opens on Global.

**2. A follows B.** Android ☐ iOS ☐
Make the follow A → B by hand.
**Expected:**
- B gets "A is now following you" (Android; iOS needs `push-ios`). Tapping it opens the app without a crash;
- in the console, `users/<B>.follower_count` and `users/<A>.following_count` become 1 within a few seconds;
- `users/<A>/friend_farts` fills with B's Public and Followers farts (none of B's Private ones).

**3. Friends shows B's farts.** Android ☐ iOS ☐
As A, open Friends where B's farts are.
**Expected:**
- B's Public **and** Followers farts are on the map; none of A's own farts;
- the nearby carousel lists them, without a reaction chip;
- zoomed all the way out, B's farts stay as markers or clusters (no region count bubbles; those stay on Global);
- on **Global**, only B's Public farts show.

**4. A friend's fart sheet.** Android ☐ iOS ☐
As A, tap one of B's farts on Friends; react to it; close and reopen it.
**Expected:**
- the sheet shows its real reaction counts (not 0), and A's reaction counts once;
- B's Followers fart shows its 👥 Followers tag.

**5. New farts reach A.** Android ☐ iOS ☐
As B, log a new **Followers** fart. As A, look at Friends near it.
**Expected:** within a few seconds it appears on A's Friends tab; it never appears on A's Global.

**6. Nothing of the crew in view.** Android ☐ iOS ☐
As A on Friends, pan to a city where B has no farts and zoom in.
**Expected:**
- the card "Your crew hasn't hit this air yet." / "They're out there somewhere. Probably." with **Zoom out**;
- **Zoom out** pulls the map back a few levels around the same spot; the card goes once a marker is in view;
- fully zoomed out, the card doesn't show.

**7. Tabs and logging.** Android ☐ iOS ☐
As A, pick Friends, close the app fully, reopen. Then log a fart while on Friends.
**Expected:**
- the app reopens on **Friends**;
- after the log, the map switches to **My** (your own farts never show on Friends) and your new marker drops in; reopening the app goes back to Friends.

**8. Unfollow and block.** Android ☐ iOS ☐
Delete the follow document. Then make it again, and as A block B from one of B's fart sheets.
**Expected:**
- after the delete: B's farts leave A's Friends tab, `friend_farts` empties, both counts go back to 0, and B gets no push;
- after the block: the follow document is gone (blocks end follows both ways), A's Friends tab is empty and shows "No crew yet.";
- unblock B afterwards (Settings → Blocked people): the follow does **not** come back.

**9. A teen fan stays anonymous (optional).** Android ☐
Make the follow T → B by hand with `from_minor` = `true`.
**Expected:**
- B's push says "Someone new is following you", without T's name;
- B's `follower_count` goes up by 1.

## Edge cases worth a look
- Switch from account A to another account on the same device while on Friends: the "No crew yet." card never flashes for the wrong account.
- Airplane mode on Friends: the offline chip shows and the markers already loaded stay. Opening a friend's fart offline may show 0 reactions (a known limit).
- Opening B's **Followers** fart from a link (Android: `adb shell am start -a android.intent.action.VIEW -d "fartmap://fart/<id>"`; iOS: paste the link in Safari): as A, the map switches to Friends and opens it; as an account that doesn't follow B, "This one's gone with the wind 💨".

## Report
Tick each box, or tell me the case number and what you saw. Problems become follow-up chunks in this epic.
