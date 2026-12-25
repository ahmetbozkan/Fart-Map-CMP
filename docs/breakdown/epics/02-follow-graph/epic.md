# Follow graph

| | |
|---|---|
| ID | `follow-graph` |
| Kind | Foundation |
| Size | M |
| Wave | 1 |
| Depends on | none |
| Unlocks | `feed`, `other-profiles` |
| Launch bar | Core loop, no dead ends |
| Status | Owner test |

## Goal
Backend for following: collection, rules, follower/following counters, new-follower push, and the queries behind the Friends map tab and the followed part of the Feed. Shared repository contract in shared.

Done when: Follow/unfollow, counts, lists and followed-farts queries work against the emulator with rules tests, and the new-follower push is sent.

## Journey
No screens of its own except the Friends map tab. Flow map: `mockups/flow.html`.
other-profiles: Follow (or Request) on someone's profile → instant follow for an 18+ target / pending request for a 13–17 target (13–17 requester only) → push to the target → their farts reach the follower's Friends list → Friends map tab (and later the Feed).

## Screens
- Follows collection + rules + emulator rules tests
- Server-kept follower/following counters
- New-follower push (function)
- Queries/contracts for the Friends map tab and followed farts in the Feed
- Repository contract in `shared` + fake, implementation in `firebaseData`

## Chunks
| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing | frame | S | Done |
| 2 | Follows collection + rules (open / teen request / decline + 7-day retry / cancel / remove / unfollow), server-kept counters, block and account-deletion cleanup, emulator rules tests | backend | M | Done (#104) |
| 3 | Three pushes (new follower batched, teen request, request accepted) + per-user Friends list (fan-out on write, backfill on follow, cleanup on unfollow/block/remove/visibility change) + its query and index | backend | M | Done (#105) |
| 4 | Shared `FollowRepository` contract + fake, firebaseData implementation, Friends source in `MapFartRepository` (reads `users/{uid}/friend_farts`; counts from the live fart doc), analytics events, push types in `DeepLink` / `NotificationType` (`new_follower`, `follow_request`, `follow_accepted`; links `fartmap://user/{uid}`, `fartmap://followers`), Android channels `follows` / `follows_quiet` | shared | S | Done (#106) |
| 5 | Map Friends tab: show the tab, wire the Friends query, "Find farters" empty state | screen | S | Done (#107) |
| 6 | Close: launch-bar check, device test plan (`test-plan.md`) | close | S | In review |

## Close (2026-12-16)
**Done when** (Goal): met. Follow / unfollow, requests, counts, lists and the Friends list work against the emulator with rules tests (chunks 2–3, 360+ emulator tests), the new-follower push is sent (chunk 3), and the shared contract reads them (chunk 4).

**Journey wiring.** The parts this epic owns are wired: the Friends tab, its empty cards, opening a friend's followers-only fart from a link or push. Follow push taps queue their target in `DeepLinkInbox.social`; the screens they open come with `other-profiles` (Android) and `push-ios` (iOS taps). Until then a tap opens the app on the Map.

**Launch bar: "Core loop, no dead ends"** (shared with eight epics). This epic's part is met: the Friends tab never dead-ends (Find farters → Global, Zoom out), and no placeholder screen was added. Not yet met overall: a follow push tap and "tap a fart → author's profile → Follow" need `other-profiles`; iOS taps need `push-ios`.

**Owner test.** `test-plan.md`: follows made by hand in the Firebase console, since the Follow button ships with `other-profiles`.

## Builds on
- `users`, `farts` visibility (FOLLOWERS tier already exists), `blocks`, push via `lib/push.ts`

## Out of scope
- Profile screens and follow buttons (`other-profiles`)
- Followers / Following lists, Remove follower, Unfollow, the teen request inbox (`other-profiles`, journey decision 6)
- Feed UI (`feed`)

## Rules that apply
- Following list is private by default (ADR-0012)
- Server is authoritative for counters and visibility
- Blocked users can't follow each other or see each other's FOLLOWERS farts

## Decisions from the breakdown
- Follow graph is in the MVP; it powers the Friends map tab, Feed and follow push (decisions 4, 5, 9)
- Visibility default stays adults PUBLIC, teens FOLLOWERS (decision 15)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Journey decisions (framing, 2026-12-15)
1. **Follow model (ADR-0034, accepted 2026-12-15).** An 18+ target: following is instant. A 13–17 target: approval required.
2. **Minors.** Only 13–17 users may request to follow a 13–17 user; the server rejects adult requests and adults never see a Follow button on a teen. Teens follow adults instantly.
3. **Requests.** Pending until approved, declined or cancelled. A decline is silent: the requester sees "Requested" for 7 days after the decline, then the request resets and they may ask again. The requester can cancel any time.
4. **Block: mutual in effect.** A block deletes follows (and pending requests) both ways, and neither side can follow, see the other's FOLLOWERS farts or appear on the other's Friends map. Unblocking restores nothing, and the blocked person isn't told. Settles the OVERVIEW open question.
5. **Pushes (all three, batched).**
   - "X is now following you" goes to an 18+ target. It's batched per hour like reactions ("X and 3 others"), at most one per follower per day, and a tap opens the follower's profile.
   - "X wants to follow you" goes to a teen target; a tap opens the Followers list with requests on top.
   - "X accepted your request" goes to the requester; a tap opens the target's profile.
   - Routes target `other-profiles` screens (this answers epic 14's open question: route to the real profile, no placeholder).
6. **Lists and their UI.**
   - The owner always sees their own Followers and Following and can silently remove a follower.
   - Others see the counts only, plus the Following list when "Show who I follow" is on (ADR-0012). No one else sees a Followers list.
   - The screens for these (lists, Remove, Unfollow, the teen request inbox on top of Followers) are built in `other-profiles`.
7. **Unfollow / remove follower.** Instant and silent. That person's FOLLOWERS farts vanish from the ex-follower at once (rules and Friends list).
8. **Counters.** Server-kept `follower_count` / `following_count`, counting active follows only (pending ones don't count). Account deletion deletes the user's follows both ways and corrects both sides' counts, plus their Friends-list copies.
9. **Friends map tab.**
   - It sits between Mine and Everyone and shows PUBLIC + FOLLOWERS farts from active follows. Your own farts are excluded, the time window is the same as Everyone, and coordinates are fuzzed only.
   - Empty state: a funny line plus **"Find farters"**, which switches to Everyone. From there, tapping a fart opens the author's profile with Follow (`other-profiles`).
   - A stored FOLLOWERS filter is no longer turned into EVERYONE.
10. **Limits.** No follow-rate or following caps at launch (ADR-0034 §7). Revisit if spam shows up.
11. **How Friends reads work (implementation).** List rules can't check a follow per document, so a function fans each PUBLIC/FOLLOWERS fart out to `users/{uid}/friend_farts/{fartId}` for each active follower. Each copy holds fuzzed fields only and is read-only for the owner. The function also backfills recent farts on a new follow, and deletes copies on unfollow, removal, block, account deletion, fart removal or hiding, and visibility change to PRIVATE. The Feed's followed part reuses this list. Single FOLLOWERS fart reads keep the existing per-doc rule.
12. **Analytics (no ids).** `follow_created` (`path`: open/request), `follow_request_resolved` (`result`: approved/declined/cancelled), `unfollowed`, `follower_removed`. `map_viewed` already carries `filter`.
13. **Data contract.** `follow_relationships/{from}_{to}`: `status` is APPROVED (instant or approved) or PENDING, plus `requested_at` and `resolved_at`. A decline is a target-only `follow_declines` marker that an hourly sweep clears with the pending request after 7 days (DataContracts §3.5a). REJECTED, REVOKED and BLOCKED become deletions (ADR-0034 consequences).
14. **Teen fans are anonymous to adults** (owner, 2026-12-15, from the chunk 3 security review). A 13–17 user who follows an adult counts in the adult's follower count, but the adult never learns who:
   - their push says "Someone new is following you" and opens Followers, with no name and no profile link;
   - their Followers list shows such followers as young fans without names or links (`other-profiles`);
   - the rules hide those edges from adults (`from_minor` on the edge, DataContracts §3.5).
