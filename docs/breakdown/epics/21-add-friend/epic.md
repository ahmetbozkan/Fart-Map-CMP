# Add a friend

| | |
|---|---|
| ID | `add-friend` |
| Kind | Journey |
| Size | M |
| Wave | 6 |
| Depends on | `other-profiles`, `log-fart`, `share-fart` |
| Unlocks | `launch-readiness` |
| Launch bar | Core loop, no dead ends |
| Status | Building |

## Goal
Two friends who both have the app can connect without finding each other's farts first: a short funny friend code on your profile, a button that shares it, a place to enter someone else's, and an easy way to follow back.

Done when: On Android and iOS, the owner shares a code from one phone, enters it on a second, follows that person, follows back from the first, and both see each other's farts on the Friends tab.

## Why now
Added to the launch scope by the owner on 2026-12-29, after the competitor teardown of the same day. Until now the only way to follow someone was to tap their name on a fart. Poop Map seems to have grown through real friend groups before its 2021 TikTok spike; that reading is a judgment, not proof.

## Journey
Profile, the Friends tab or the 2nd log → **Add a friend** sheet → Share → the system share sheet → the friend installs, opens the same sheet, enters or pastes the code → card with name and avatar → Add → they follow you → you get a push and a "Follow back" card on the Friends tab → you see each other.

Flow map: [`mockups/flow.html`](mockups/flow.html). Mockup of every state: [`mockups/add-friend.html`](mockups/add-friend.html).

## Screens
- Add a friend sheet (new): your code, Share, Get a new code, Enter a code, the friend card
- My profile (extended): "Add a friend" button
- Map, Friends tab (extended): empty card, small add button, "Follow back" card
- Followers list (extended): "Follow back" on each row
- Logged confirmation card (extended): the "Add a friend" question

## Chunks
| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing: decisions, flow map, mockup, ADR-0036 | frame | S | Done |
| 2 | Backend: code storage, get / reset / look up callables, limits, word list, rules, account deletion, emulator tests, DataContracts; `security-reviewer` | backend | M | Done |
| 3 | Screen: Add a friend sheet, shared contract and data layer, share text, entry points on Profile and the Friends tab, analytics | screen | M | Not started |
| 4 | Screen: "Follow back" on the Followers list and the Friends tab card | screen | S | Not started |
| 5 | Screen: the 2nd-log question, guest link question moves to the 3rd | screen | S | Not started |
| 6 | Close: end-to-end pass, launch bar, `test-plan.md` | close | S | Not started |

Chunk 2 comes first; 3 needs it; 4 needs nothing from it; 5 needs 3.

## Journey decisions
Agreed with the owner on 2026-12-29, together with the chunk table. Mockup approved 2026-12-29.

1. **Own epic**, not a chunk of `other-profiles` or `follow-graph`, which are both in owner test.
2. **Entering a code shows who it is first:** a card with name and avatar and one Add button. Nothing happens before that tap.
3. **One way, then ask back.** Add makes you follow them, with the same rules as the Follow button (ADR-0034 unchanged). They are asked to follow back; nobody follows anyone without tapping.
4. **Follow back lives in two places,** for every new follower, whether or not they used a code:
   - each row of my Followers list;
   - one small card on the Friends tab ("Mighty Tuba follows you. Follow back?"). Each person shows there once, one person at a time, newest first.

   The new-follower push keeps opening their profile. Teen fans of an adult stay anonymous (`follow-graph` decision 14), so they never appear in either place. Between teens the button says "Request back".
5. **Code format:** `LOUD-TACO-7K4Q`, two funny words plus 4 characters. The words come from their own lists of 100 each (approved by the owner 2026-12-29, `backend/functions/src/lib/friendCode.ts`), never from the display-name lists. The tail has no vowels and no lookalike characters, and tails with a nasty reading are never handed out. Case, spaces and dashes don't matter, and pasting the whole shared message finds the code in it.
6. **Reset any time.** "Get a new code" kills the old one at once and keeps the friends you have. Otherwise a code never expires. At most 3 resets a day.
7. **Guests can do everything:** they have a code, share it and enter others. The age gate must be passed first.
8. **Post-log order:** 1st log → notification question, 2nd → Add a friend, 3rd → guest link question. Still at most one per log, each once; a question that can't be asked gives its slot to the next. The friend question is skipped for anyone who already follows someone. The starter pack sheet is unchanged. Amends `log-fart` decision 9.
9. **Fixed entry points:** a button on My profile, the main button on the empty Friends tab ("Find farters" becomes the second one), and a small button on the Friends tab once you follow someone. All open the same sheet. Not on the Feed.
10. **Share text:** "I log my farts on {app name}. Yes, really. Add me: LOUD-TACO-7K4Q" plus the store links from `StoreLinks`. The name comes from one string, so a rename changes it everywhere. No tappable invite link at launch (ADR-0035).
11. **An adult who enters a teen's code gets the wrong-code answer:** "That code leads nowhere. Check it, or send them yours." Same words, same timing class and same count toward the limit as a wrong, reset or blocked code.
12. **Limits:** 10 wrong codes an hour and 30 a day per account, then a plain "Too many wrong codes. Give it an hour." / "Try again tomorrow." The hour and the day (24 hours) start at the first wrong try; while locked out, correct codes don't work either. Resets count the same way over 24 hours.
13. **Two teens:** Add sends a request that the other approves, as today. A teen entering an adult's code follows at once, and the adult sees only an anonymous new fan.
14. **Offline:** your own code still shows and can be shared once it has loaded. Entering, adding and resetting need a connection.
15. **Special answers:** your own code: "That's you. We admire the confidence." Someone you already follow: "Already in your crew." Neither counts as a wrong code.
16. **Account deletion** deletes the code and the limit counters.
17. **Layout consequences:** on the Followers list "Remove" becomes a ✕ that still asks first; on My profile "Edit profile" shortens to "Edit" next to "Add a friend".
18. **Analytics (no code, no ids):** `friend_code_shared(surface)`, `friend_code_entered(result)`, `friend_code_reset`, `friend_prompt_shown`, `follow_back_tapped(surface)`. The follow itself fires today's `follow_created`. The `friend_code_entered` result for wrong, reset, blocked and adult-to-teen codes is one value, `not_found`.

## Safety design
| Risk | Answer |
|---|---|
| Listing or scanning codes | `friend_codes` can't be read or written by any client; only a callable looks up one code at a time |
| Guessing | Over 2 billion possible codes, the limits in decision 12, a `maxInstances` cap, and App Check once `launch-readiness` enforces it. New guest accounts can dodge a per-account limit, so the size of the code space is the main defence |
| A code leaks | Reset; the old code dies at once. Existing followers stay and can be removed or blocked |
| Blocked people | Either direction of a block gives the wrong-code answer |
| Finding out someone is a teen | Decision 11. The answer never says why |
| Adult reaching a teen | No name, avatar or uid is returned to them, and the follow rules refuse the write anyway |
| Unknown age band, on either side | Fails closed: the wrong-code answer |
| Trusting the client | The caller is `request.auth.uid`; the lookup only identifies. The follow goes through the existing rules, which check everything again |
| Logs | Never the code or the uid it belongs to |

## Data (settled in chunk 2; DataContracts §3.1.5 and §3.20)
- `friend_codes/{code}` → uid. Server-only.
- `users/{uid}/private/friend_code` → my code. Owner reads, server writes, created the first time the sheet opens.
- `friend_code_limits/{uid}` → wrong tries and resets. Server-only.
- Callables: `getFriendCode`, `resetFriendCode`, `lookUpFriendCode` (returns uid, name and avatar, or one generic `not_found`; also `self` and `limited`). The server finds the code inside a pasted message, so the app sends the text as it is (up to 500 characters).
- Local, user-scoped: the friend question was shown; which followers the card has shown.

## Builds on
- `FollowRepository.follow` and `followGate`, the share sheet from `share-fart`, `StoreLinks`, the logged card's question logic in `MainShellViewModel`, the Followers list, the Friends tab cards

## Out of scope
- Tappable invite link, QR code, landing page (post-launch, need the domain)
- Name search, contacts access, suggested friends
- Private leagues (post-launch)
- Ready-made captions and a "blame the dog" reaction (in the research, not approved)
- Rewards for inviting

## Rules that apply
- Minors never appear in discovery; adults can't follow 13–17s (ADR-0034)
- Block and report available: the friend card leads to a profile that has both
- Server authority; callables use `request.auth.uid` only
- Humor in every string, clear-first for the limits
- Never log codes or uids tied to them
- Done means Android and iOS

## Known gaps
- iPhones get no push until `push-ios`; the Friends tab card covers it.
- The App Store link joins the share text once the listing exists (`planning/OwnerTodo.md`).
