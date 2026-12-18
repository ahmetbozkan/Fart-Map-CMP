# Feed

| | |
|---|---|
| ID | `feed` |
| Kind | Journey |
| Size | S |
| Wave | 4 |
| Depends on | `fart-detail`, `follow-graph` |
| Unlocks | `launch-readiness` |
| Launch bar | Core loop, no dead ends |
| Status | Owner test |

## Goal
Feed tab rebuilt: nearby public farts plus farts from people you follow, each with 'View on Map' and opening the detail screen.

Done when: The owner scrolls nearby and followed farts on Android and iOS, opens one, and jumps to it on the map.

## Journey
taps Feed → scrolls nearby and followed farts → opens one → 'View on Map'

## Screens
- Feed screen (nearby + following)

## Chunks
| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Feed data layer: paged Nearby (3×3 → 5×5 widen) and Following (`friend_farts`) queries, live counts for Following rows, author names, no rules change expected | data | M | Done (#115) |
| 2 | Feed screen: Nearby / Following segments, feed row, sheet in place, View on Map, author taps (`screens/feed.md`, `mockups/feed.html`) | screen | M | Done (#116) |
| 3 | Close: end-to-end pass, launch-bar check, `test-plan.md` | close | S | In review |

Flow map: `mockups/flow.html`.

## Launch-bar check (close, 2026-12-18)
Device test plan: [`test-plan.md`](test-plan.md).
- **Done when** (scroll nearby and followed farts, open one, jump to it on the map): met in code on Android and iOS (shared Compose; iOS verified by the CI build only until the owner test).
- **Core loop, no dead ends:** met. Every row opens the fart sheet and has View on Map; Back on the Map returns to the Feed (and no longer does after a deep link takes over the Map); authors open profiles with `feed`; every empty state has a way out (log, Map, Map on Everyone, Nearby); loading, page-error, first-load error and offline states exist; no placeholder screens.
- **Rules that apply:**
  - Feed is never the default tab: met (`TabRoute.default` is Map).
  - Every item has 'View on Map': met.
  - Minors never in discovery: met (Nearby is PUBLIC only, which rules restrict to 18+; Following is the approved-follower `friend_farts` fan-out).
- Close clean-up: the unused Nearby live listener from the old Social tab (`observeNearbyFarts`, `ObserveVisibleMapFarts.nearby`) is removed.

## Builds on
- Social feed paging, `follow-graph` queries, detail screen

## Out of scope
- Comments (post-launch)

## Rules that apply
- Feed is never the default tab
- Every item has 'View on Map'
- Minors never in discovery

## Decisions from the breakdown
- Feed tab kept: nearby + followed (decision 11)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Journey decisions
Agreed with the owner on 2026-12-18.

1. **Two segments:** Nearby | Following at the top of the Feed tab, each paged on its own (answers "one mixed list or segments?").
2. **Default segment:** on first open, Following if you follow anyone, otherwise Nearby; after that, the last one used (kept on the device).
3. **Ranking:** newest first in both (answers "newest only?"). No boost at launch; one can come later as an experiment.
4. **Author on rows:** name and avatar, tap → their profile over the Feed via `MainShellAction.OpenUser` with a new `ProfileSource.FEED`. Your own rows say "You" and aren't tappable. Names come from `ProfileRepository`, as on the map sheet.
5. **Row tap** opens the shared fart sheet (`FartSheetHost`) over the Feed: react, report, block, sound, author row. **View on Map** switches to the Map tab with that fart's sheet open (`FartLink` with a new origin `Feed`). System Back on the Map returns to the Feed; closing the sheet stays on the map.
6. **Nearby area:** your geohash-6 cell and its 8 neighbours. If that gives fewer than 20 farts, it widens to the 5×5 block without its corners (21 cells, one `in` query; 25 would break Firestore's 100-filter limit, found in chunk 1). The header says how far it reaches. The centre is the device fix, else the map's last camera. The Feed never asks for location on its own; *amended 2026-12-18 (screen chunk):* without a location, a [Use my location] chip asks only when tapped (`screens/feed.md` decision 4).
7. **Paging:** cursor pages of 20 (timestamp, id), infinite scroll, no cap. Pull to refresh, and an automatic refresh when you return to the tab after 5+ minutes. No live listener and no "new farts" pill.
8. **Reaction counts on every row** (total plus top emoji). Following rows read each fart's live doc after the page loads (the `friend_farts` copies carry no counters, and rules don't allow listing several authors' FOLLOWERS farts in one query).
9. **Distance on every row** ("Under 1 km away", "~3 km away"), taken from the fuzzed public point and bucketed like the map's carousel (`DistanceBucket`: nothing finer than "under 1 km", since public points are fuzzed by about 1 km; amended 2026-12-18 from "~800 m"). Shown only when the device location is known (not from the map camera).
10. **Contents:** Nearby = PUBLIC only, your own included as "You"; PUBLIC is adults-only by rules, so minors never appear in Nearby. Following = PUBLIC + FOLLOWERS farts of people you follow (`users/{uid}/friend_farts`), from anywhere, without your own; a teen's farts reach only their approved followers, which isn't discovery.
11. **Safety and money:** blocked authors are hidden on the client (`ObserveVisibleMapFarts` block set), as on the map; report and block live in the sheet. No purchase prompts in the Feed (Monetization.md).
12. **Analytics (no ids):** `marker_opened.source` gains `feed` (replacing `social_tab`); `profile_viewed.source` gains `feed`; new `feed_segment_viewed(segment: nearby | following, widened)`. Added to `Observability.md` in the chunk that ships them.
13. **Backend:** none expected. The Nearby query fits the existing PUBLIC list rule and the nearby index; `friend_farts` is owner-readable and ordered by time; per-row reads go through `canReadFart`. Chunk 1 confirms this and stops for the owner if an index or rule is needed.
14. **Kept vs rebuilt.** Kept: the client block filter, `FartSheetHost` and its ViewModels, the shell's `OpenUser` and `FartLink` flows. Rebuilt: `FeedViewModel`, the Feed screen and its row (built in `feature/feed`, not `core/design`: only the Feed uses it). The old `feature/social` slice is deleted.
15. **Out of scope:** comments, place names (reverse geocoding), ranking boosts, a "new farts" pill, search.
