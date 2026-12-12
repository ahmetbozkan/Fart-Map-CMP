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
| Status | Not started |

## Goal
Profile tab rebuilt: identity, daily streak, totals, countries marked, my farts history, edit profile. Backend extends user_stats with streak and countries, server-kept.

Done when: The owner sees their streak, totals, countries and history update after logging, on Android and iOS, and edits their profile.

## Journey
taps Profile → sees identity, streak, totals, countries → scrolls my farts → opens one → edits profile

## Screens
- My profile (identity, streak, totals, countries, my farts history)
- Edit profile

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | Backend: streak + countries in user_stats (also feeds the map HUD streak, `explore-map` screens/map.md) | backend | Not started |
| 3 | Screen: my profile | screen | Not started |
| 4 | Screen: edit profile | screen | Not started |
| 5 | Journey close | close | Not started |

## Builds on
- `user_stats`, `onFartCreated` stats bump, backfill scripts, Profile avatar editing

## Out of scope
- Leaderboards, achievements, XP (post-launch, decision 6)
- Settings (`settings-safety`)
- Store entry (`store` adds it)

## Rules that apply
- Server keeps counters; no XP or rank for sale

## Decisions from the breakdown
- Streaks + richer stats in; Rank tab dropped, stats live here (decisions 6, 11)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Streak qualifier and timezone (open in planning/)
- How countries are derived from fuzzed locations
- Display name / handle rules
