# My profile and progress

| | |
|---|---|
| ID | `my-profile` |
| Kind | Journey |
| Size | M |
| Wave | 4 |
| Depends on | `fart-detail` |
| Unlocks | `other-profiles`, `store`, `settings-safety` |
| Launch bar | Core loop, no dead ends |
| Status | Building |

## Goal
Profile tab rebuilt: identity, daily streak, totals, countries marked, my farts history, edit profile. Backend extends user_stats with streak and countries, server-kept.

Done when: The owner sees their streak, totals, countries and history update after logging, on Android and iOS, and edits their profile.

## Journey
taps Profile → sees identity, streak, totals, countries → scrolls my farts → opens one → edits profile

## Screens
- My profile (identity, streak, totals, countries, my farts history)
- Edit profile

## Chunks

Flow map: [`mockups/flow.html`](mockups/flow.html).

| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing | frame | S | Done |
| 2 | Backend: streak, best streak, timezone and countries in `user_stats`; own-farts history query + index; rules, `deleteUserData`, DataContracts, tests | backend | M | Not started |
| 3 | Screen: my profile (identity, streak, totals, countries, my farts history; HUD streak) | screen | M | Not started |
| 4 | Sheet: edit profile (display name + avatar) | screen | S | Not started |
| 5 | Journey close | close | — | Not started |

## Journey decisions
Agreed with the owner on 2026-12-14.

1. **Opening a fart from "my farts"** switches to the Map tab and opens its sheet, through the existing `FartLink` hand-off (new origin `Profile`). No separate detail route.
2. **Back from that sheet stays on the Map.** Profile keeps its scroll position for the next tab visit.
3. **Streak qualifier: logging a fart.** Reacting or opening the app doesn't count. Official markers never count.
4. **Streak day is the user's local day.** The app writes the device's IANA timezone to the owner-only `users/{uid}/private/account`; the server computes the local date from its own event time (never the client-picked fart time). Changing timezone can at most shift a day; harmless, nothing is for sale.
5. **Missed day: the current streak resets to 0; a server-kept best streak stays.** The server updates only on a log (same day: no-op, yesterday: +1, older: 1). The client shows 0 when the last streak day is before yesterday in local time. No freezes, no loss-aversion copy, no streak push (non-punitive, `Monetization.md`).
6. **Countries** come from a bundled country-borders lookup in `onFartCreated`, run on the fuzzed public point. No outside API; coordinates never leave the backend. A fart within ~1 km of a border may land in the neighbour; accepted.
7. **Deleting a fart lowers only the total.** Streak, best streak and countries stay as earned (like `days_active`).
8. **Editable fields at launch: display name (1–50, not unique) and avatar.** Bio and @handle are post-launch. This replaces "In Phase 1 the app edits only `avatar_id`" in DataContracts §3.1.
9. **Edit profile is one sheet over Profile:** name field + avatar row; the avatar row opens today's picker, a locked avatar opens the unlock sheet (kept, no ad option from Profile per `CosmeticUnlockSheet.md`).
10. **"My farts" lists every non-deleted own fart** of any visibility, newest first, paged; each shows its visibility, and a moderation-hidden one shows a "hidden" badge. Needs a new index `author_user_id + is_removed + timestamp_epoch_ms desc`.
11. **ADR-0027 accepted:** the new fields live in the owner-only `user_stats/{uid}`, written only by functions. Whether others see any stats is decided in `other-profiles`.
12. **Map HUD shows the streak** (🔥) from the same stats, filling `MapHudBar`'s existing slot.
13. **Analytics:** `marker_opened` gains source `profile`; new `profile_edited(field: name|avatar)` (client) and `streak_extended(length_bucket)` (server). No names or coordinates in params. Added to `Observability.md` §11 in the chunks that ship them.
14. **Monetization on Profile stays as today** (Wardrobe card, unlock sheet from the avatar picker). The store entry and supporter badge come with `store`; "Collections" (PROFILE-05) is achievements, post-launch.
15. **Kept vs rebuilt:** kept: `ProfileViewModel` logic for avatar edit and guest linking, `ProfileRepository`, `UserStatsRepository`, `userStats.ts` triggers, the FartLink hand-off. Rebuilt: the Profile UI and the edit sheet.

## Builds on
- `user_stats`, `onFartCreated` stats bump, backfill scripts, Profile avatar editing

## Out of scope
- Leaderboards, achievements, XP (post-launch, decision 6)
- Settings (`settings-safety`)
- Store entry and supporter badge (`store` adds them)
- Bio, @handle, collections (post-launch)
- Others seeing my stats (`other-profiles`)

## Rules that apply
- Server keeps counters; no XP or rank for sale

## Decisions from the breakdown
- Streaks + richer stats in; Rank tab dropped, stats live here (decisions 6, 11)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
None; settled in Journey decisions 3–8.
