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
| Status | Owner test |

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
| 2 | Backend: streak, best streak, timezone and countries in `user_stats`; own-farts history query + index; rules, `deleteUserData`, DataContracts, tests | backend | M | Done (#99) |
| 3 | Screen: my profile (identity, streak, stat cards, countries, Collection card, my farts history; HUD streak; `streak_extended`) | screen | M | Done (#100) |
| 4 | Sheet: edit profile (display name + avatar; name check, rename limit) | screen | M | Done (#101) |
| 5 | Journey close: end-to-end check, launch bar, [`test-plan.md`](test-plan.md) | close | — | In review |

## Journey decisions
Agreed with the owner on 2026-12-14.

1. **Opening a fart from "my farts"** switches to the Map tab and opens its sheet, through the existing `FartLink` hand-off (new origin `Profile`). No separate detail route.
2. **Back from that sheet stays on the Map.** Profile keeps its scroll position for the next tab visit.
3. **Streak qualifier: logging a fart.** Reacting or opening the app doesn't count. Official markers never count.
4. **Streak day is the user's local day.** The server computes the local date in the timezone the app sends with the fart (decision 16), from the fart's own time clamped to the 48 h before the server saw it (decision 23). Changing timezone can at most shift a day; harmless, nothing is for sale.
5. **Missed day: the current streak resets to 0; a server-kept best streak stays.** The server updates only on a log (same day: no-op, yesterday: +1, older: 1). The client shows 0 when the last streak day is before yesterday in local time. No freezes, no loss-aversion copy, no streak push (non-punitive, `Monetization.md`).
6. **Countries** come from a bundled country-borders lookup in `onFartCreated`, run on the fuzzed public point. No outside API; coordinates never leave the backend. A fart within ~1 km of a border may land in the neighbour; accepted.
7. **Deleting a fart lowers only the total.** Streak, best streak and countries stay as earned (like `days_active`).
8. **Editable fields at launch: display name (not unique; 3–24 on change, 3 renames a day, per `screens/edit-profile.md`) and avatar.** Bio and @handle are post-launch. This replaces "In Phase 1 the app edits only `avatar_id`" in DataContracts §3.1.
9. **Edit profile is one sheet over Profile:** name field + an inline avatar grid that replaces the old picker (`screens/edit-profile.md`); a locked avatar opens the unlock sheet (kept, no ad option from Profile per `CosmeticUnlockSheet.md`).
10. **"My farts" lists every non-deleted own fart** of any visibility, newest first, paged; each shows its visibility, and a moderation-hidden one shows a "hidden" badge. Needs a new index `author_user_id + is_removed + timestamp_epoch_ms desc`.
11. **ADR-0027 accepted:** the new fields live in the owner-only `user_stats/{uid}`, written only by functions. Whether others see any stats is decided in `other-profiles`.
12. **Map HUD shows the streak** (🔥) from the same stats, filling `MapHudBar`'s existing slot.
13. **Analytics:** `marker_opened` gains source `profile`; new `profile_edited(field: name|avatar)` and `streak_extended(length_bucket)`, both fired by the app (decision 19). No names or coordinates in params. Added to `Observability.md` §11 in the chunks that ship them.
14. **Monetization on Profile: a Collection card replaces the Wardrobe card** (amended by the owner on 2026-12-15, `screens/my-profile.md` decision 15): owned and locked premium avatars with a Store link; a locked tile opens the unlock sheet (no ad option from Profile). The store entry and supporter badge come with `store`; full "Collections" sets (PROFILE-05) and achievements stay post-launch.
15. **Kept vs rebuilt:** kept: `ProfileViewModel` logic for avatar edit and guest linking, `ProfileRepository`, `UserStatsRepository`, `userStats.ts` triggers, the FartLink hand-off. Rebuilt: the Profile UI and the edit sheet.

### Backend decisions (chunk 2, agreed 2026-12-14)
16. **Timezone travels with each fart:** an optional `time_zone` (IANA id) on the owner-only `farts/{id}/private/location` doc, written in the same batch; rules check it is a short id-shaped string. The server validates it (`Intl`) and falls back to UTC when it is missing or invalid. It is purged with the location on delete (the streak was already counted). Accepted risk: a user switching zones (e.g. UTC−12 then UTC+14) can gain about one day on the streak; harmless while the streak gates nothing (clamp `localDay` to ±1 of the UTC day if it ever does).
17. **Streak fields in `user_stats`:** `current_streak`, `best_streak`, `last_streak_day` (local `YYYY-MM-DD`). Only `onFartCreated` changes them: same day no-op, the next day +1, later or first ever 1; `best_streak` = max. Removal never touches them.
18. **Countries:** a bundled Natural Earth 1:50m (public domain) admin-0 borders file, checked against the fuzzed public point. Every territory with an ISO 3166 code counts as itself (Taiwan, Kosovo, Western Sahara, Palestine…); inside Natural Earth's breakaway/disputed-areas layer (Crimea, Kashmir zones, Golan, N. Cyprus…) no country (neutral, owner 2026-12-14). 1:50m coasts are generalized, so a point within 20 km of a coast takes the nearest country (a nearer disputed area still gives none); open sea gives none. Stored as `countries` (ISO 3166-1 alpha-2, `arrayUnion`) + `country_count` in `user_stats` only; no country field on the fart. Removal never takes a country away.
19. **`streak_extended(length_bucket)` is fired by the app** when its `user_stats` listener sees `current_streak` rise (Cloud Functions can't send Analytics events); the number stays server-kept. Built in chunk 3, from one app-level observer, so the HUD and Profile don't both fire it.
20. **History query:** composite index `author_user_id + is_removed + timestamp_epoch_ms desc`; the data layer gets a paged own-farts query (all visibilities, hidden included, removed excluded).
21. **Rules:** `user_stats` stays owner-read, `write: false`; `deleteUserData` already deletes it. Emulator tests cover the new `time_zone` field (allowed and denied) and the unchanged stats access.
22. **This chunk also ships the data layer, no UI:** `UserStats` model + DTO gain the streak and country fields, the fart write sends the device timezone, and the dev-only stats backfill fills countries from existing farts.
23. **An offline log counts on its own day** (owner, 2026-12-15): the streak day comes from the fart's own time (`timestamp_epoch_ms`), clamped to the 48 h before the server saw it (never later), in the zone sent with it. The "when" picker can backdate a log by up to ~1 day; accepted. `days_active_count` keeps the server time.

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

## Launch bar (close, 2026-12-15)
- **Core loop, no dead ends:** this epic's part is met in code. Logging updates the streak, totals, countries and history live; a history row opens the fart on the Map; the empty history leads to the log sheet; the Collection card leads to the Store; every error and offline state has a retry. There are no "coming soon" screens. Device confirmation is in [`test-plan.md`](test-plan.md). The rest of the bar belongs to other epics (`push-ios`, `feed`, `other-profiles`, `follow-graph`).

## Open questions for the epic session
None; settled in Journey decisions 3–8.
