# My profile

| | |
|---|---|
| Epic / chunk | `my-profile` / 3 |
| Size | M |
| Mockup | `mockups/my-profile.html` (Mockup approved 2026-12-15) |
| Status | In review |

## Purpose
The Profile tab (bottom bar or the map HUD avatar) → the user's identity, streak, totals, countries and every fart they've logged → a fart opens on the Map; Edit profile, Wardrobe (Store tab) and Settings lead on.

## Decisions
Agreed with the owner on 2026-12-15. Journey decisions 1–15 and backend decisions 16–23 in `epic.md` apply.

1. **One scroll:** identity (avatar, name, Edit profile) → streak → stat cards → guest link card → Collection → "My farts", paged 20 at a time as the user scrolls. Achievements and Tasks slot in above "My farts" post-launch; nothing is built for them now.
2. **Top bar:** Settings becomes a gear icon. The Google link card stays guests-only. The old Wardrobe card is replaced by the Collection card (decision 15).
3. **Edit profile** button: today's avatar picker until chunk 4 replaces it with the edit sheet.
4. **Streak:** a big "🔥 N" with a larger "day streak" label and "best M" stacked beside it, calm, no countdown or loss framing (`Monetization.md`). Before the first fart: a "log one to start" line. Lapsed (`displayStreak` = 0, best > 0): 0 · best M with a cheeky restart line. Alive but not logged today: a light "today's still open" hint.
5. **Stat cards** (three, each with a leading icon bubble): Farts, Reactions, Countries. Farts and Reactions aren't tappable (no leaderboards). Days active is not shown.
6. **Countries:** the Countries stat card shows only the count. Tapping it opens a sheet listing each country (flag, name in the device language, ISO code) in the order marked.
7. **History row:** avatar · flavor + intensity · one-line story snippet · time ago · visibility tag · reaction count; "hidden" (moderation) and "posting…" (pending write) badges. No location at all. Tap → Map tab with the fart's sheet (`FartLink`, origin `Profile`); closing stays on the Map (journey decisions 1–2).
8. **Freshness:** the newest page is live (a new log, a delete or a reaction shows at once); older pages reload on the next tab visit. Scroll position is kept across tab switches.
9. **Empty history:** a joke line + "Log your first", which switches to the Map and opens the log sheet (log entry `profile_empty`).
10. **Loading:** placeholder blocks for identity and stats; a spinner row at the list's end while the next page loads.
11. **Errors and offline:** stats failed → the stats block shows a funny line + Retry; a history page failed → an inline Retry row; offline → cached data plus a quiet offline line.
12. **Map HUD** shows 🔥 N (same `displayStreak`) while it is above 0.
13. **Analytics:** `marker_opened` gains source `profile`; `streak_extended(length_bucket)` fires from one app-level stats observer when the server-kept `current_streak` rises (journey decision 19); log entry `profile_empty`.
14. **Same for every age band:** all visibilities shown are the user's own; nothing new is for sale.
15. **Collection card (the money entry):** "Collection · owned of total" with "Store ›"; a row of four avatar tiles: owned ones first (ON on the worn one), then at least one not-owned premium avatar (locked, PREMIUM tag); below, "N looks still out there" + Browse. Store › / Browse → Store tab; a locked tile → today's unlock sheet. No ad option on this surface, no countdowns or fake scarcity. Analytics: `collection_viewed` once per visit when the card is on screen, `collection_tapped(target = store | locked_item)`.

## States
| State | What the user sees |
|---|---|
| Loading | Placeholder blocks for identity, streak and totals; history placeholder rows |
| Brand new (no farts) | Streak 0 with the "log one to start" line; zero stat cards; Collection with the starter avatar plus locked premium ones; empty history joke + "Log your first" |
| Active | Streak N · best M; totals; flags; history rows newest first |
| Not logged today | Streak N with the "today's still open" hint |
| Lapsed | 🔥 0 · best M with the restart line |
| Guest | Google link card above Collection |
| Countries sheet | From the Countries card: flag + name + code per row, in the order marked |
| Paging | Spinner row at the end; then more rows, or nothing once the last page is in |
| Stats failed | Streak block: funny line + Retry, stat cards hidden (Collection and history still work) |
| History page failed | Inline row: funny line + Retry |
| Offline | Cached data; quiet "You're offline. Showing what we've got." line under the top bar |

## Data and backend
- Reads: owned cosmetics + catalog (`CosmeticRepository`, for the Collection card), public profile (`ProfileRepository`), `user_stats` (`UserStatsRepository`, owner-only), `OwnFartsRepository.observeRecent` (20) + `pageAfter`, the catalog for avatar names, the session (guest?).
- Writes: none here (the avatar picker keeps today's write path).
- `displayStreak(today)` uses the device's local date (`Clock` + `TimeZone`, injected).
- Country names: a small platform seam (`expect`/`actual`) mapping an ISO code to the device-language name; the flag emoji is built from the code.

## Monetization and safety
- Collection card (decision 15) replaces the Wardrobe card: owned + locked premium avatars and a Store link; locked tile → unlock sheet as today (no ad option from Profile). No countdowns, no fake scarcity.
- Own content only: no report or block here. Hidden farts carry their badge; the map sheet shows the hidden banner (fart-detail decision 9).

## Analytics
- `marker_opened(is_own = true, source = profile)`.
- `streak_extended(length_bucket)`: buckets 2, 3–6, 7–13, 14–29, 30+.
- `log_started(entry = profile_empty)`.
- `collection_viewed`, `collection_tapped(target)` (decision 15).
- No names, ids, countries or coordinates in params.

## Existing code
- Kept: `ProfileViewModel` avatar edit + unlock + guest linking logic, `ProfileRepository`, `UserStatsRepository`, `OwnFartsRepository` (chunk 2), the `FartLink` hand-off, `MapHudBar(streak)`.
- Rebuilt: `ProfileScreen` / header UI; the Settings card becomes a top-bar gear; the Wardrobe card becomes the Collection card.

## Out of scope
- Edit profile sheet (chunk 4), store entry and supporter badge (`store`), others viewing this profile (`other-profiles`), achievements and tasks (post-launch), full Collections sets (PROFILE-05, post-launch).

## Build notes
- Open for the build: exact placeholder shapes, the voice-line pools (≥3 per hint), flag-row overflow count by width.
