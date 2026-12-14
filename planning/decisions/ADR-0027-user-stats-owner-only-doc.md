# ADR-0027: Activity counters in an owner-only `user_stats/{uid}` doc
- Status: Accepted (owner, 2026-12-14, `my-profile` framing; the epic extends the doc with streak, best streak and countries)
- Date: 2026-11-29
- Supersedes / affects: the data source named in `design/screens/RankTabScreen.md` ("numbers come from `users/{uid}` counters"); `Scope.md` §3 "basic public profile: … fart count" (PROFILE-02 light); DataContracts §3.1

## Context
- The Rank tab shows the user's own farts logged, reactions received and days active, kept by the server (ADR-0020 §6, RankTabScreen.md). The Profile header (STORY-01-07-05) shows the fart count. Both specs say the numbers come from the user document.
- `users/{uid}` is created by the client with an exact key set, once the server confirms it is missing (ADR-0025, STORY-01-02-02). A server write that lands before that create (a fart can be logged before the profile exists, because the fart rules never check `users/{uid}`) would block the create or leave a profile without a name.
- `users/{uid}` is readable by every signed-in user. A public `fart_count` goes up when someone logs a PRIVATE fart, so others could watch it. A public `days_active` shows when someone is active.
- Phase 1 has no screen that shows another user's profile or stats. Scope's "public profile with fart count" is visible only to the owner today.

## Decision
1. The counters live in `user_stats/{uid}` (`fart_count`, `reactions_received_count`, `days_active_count`, `last_active_day`, `updated_at`). Only the existing triggers write it, through the Admin SDK.
2. Only the owner can read it in Phase 1. Clients can't write it.
3. When a screen that shows another user's profile ships (full PROFILE-02, Phase 2), that story decides which counters others may see. It can open reads on this doc, or copy selected counters to a public doc. Either way it is a rules change, not a migration.

## Alternatives
- **A. Counters on `users/{uid}` (as the screen spec says).** One read for the profile. The cost: the server would need the profile to exist first (or retry until it does), and every counter would be public from day one, PRIVATE activity included.
- **B. `user_stats/{uid}` readable by every signed-in user now.** Ready for Phase 2, but it exposes activity nobody needs to see yet.

## Consequences
- STORY-01-07-04 ships this design. It is the safer option, so the story doesn't depend on acceptance. Rejecting the ADR in favour of A or B means a follow-up story.
- `deleteUserData` deletes the doc (DataContracts §3.18).
- The counters are vanity numbers, not trust signals. A second account can raise `reactions_received_count`, and days active only counts delivered log events. They must not drive entitlements, leaderboards (Phase 3) or purchases without an anti-abuse rule (for example distinct linked reactors) designed in that story.
- Docs to update on acceptance: RankTabScreen.md (data source), `Scope.md` §3 note (owner-only in Phase 1).

## Owner choice
- **Recommended:** this decision (owner-only `user_stats`).
- Or B (readable by any signed-in user now).
- Or A (fields on `users/{uid}`).
