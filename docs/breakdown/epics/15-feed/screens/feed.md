# Feed

| | |
|---|---|
| Epic / chunk | `feed` / 2 |
| Size | M |
| Mockup | `mockups/feed.html` (Mockup approved 2026-12-18) |
| Status | Built (#116) |

## Purpose
The Feed tab (never the default) → Nearby or Following, newest first → open a fart in its sheet, jump to it on the map, or open its author's profile.

## Decisions
Agreed with the owner on 2026-12-18. Journey decisions 1–15 in `epic.md` apply (decision 6 amended by 4 below).

1. **Segments:** "Nearby | Following" at the top. On first open, Following if you follow anyone, otherwise Nearby; then the last one used (`feed_segment_last_selected`). Each segment keeps its list and scroll position while the app runs; switching back doesn't reload. Re-tapping the Feed tab scrolls the current list to the top.
2. **Row:** avatar + author name (tap → their profile, `ProfileSource.FEED`), relative time, flavor + intensity, description (2 lines), reaction total + top emoji, distance, [View on Map].
   - Your own rows say "You", aren't tappable as an author and show no distance.
   - Names come from `ProfileRepository`, cached per uid. Until a name loads, the row shows a short placeholder; a missing or deleted user reads "Someone" and isn't tappable.
   - Counts only on rows: reacting happens in the sheet. A row whose counts couldn't be read (`countsKnown = false`) hides them rather than showing 0.
   - Distance only with a device fix ("Under 1 km away", "~3 km away"; the existing `DistanceBucket`), never from the map camera.
3. **Taps:** the row or its count → the shared fart sheet over the Feed. [View on Map] → Map tab with that fart's sheet (`FartLink`, origin Feed). Back on the Map returns to the Feed; closing the sheet stays on the map.
4. **Nearby header** (amends journey decision 6): "Within ~N km of you", N computed from the area actually read, larger once widened. Without a device location: "Around where your map was" plus a [Use my location] chip. The chip asks for permission only when tapped; nothing asks on open, and no nag returns on later opens. Once granted, Nearby reloads around you.
5. **Empty states, one per case:**
   - Nearby, empty even after widening: "Dead air around here." + [Log the first one] (opens the log sheet) + [Open the map].
   - Following, and you follow nobody: "Your people list is empty." + [Find people on the map] (Map tab, filter Everyone).
   - Following, but nobody has posted: "Your people are holding it in." + [Check Nearby].
6. **Loading and errors:** the first load shows 4 skeleton rows. A failed next page keeps the rows, with a footer "That one got stuck. [Try again]". A failed first load shows a full-list card with retry. Offline: the cached rows (if any) under a thin "Offline · showing what we had" bar, with no load-more until back online.
7. **Paging and freshness:** pages of 20, infinite scroll, no cap; pull to refresh; an automatic refresh when you return to the tab after 5+ minutes. A widened Nearby start replaces the list (never appends).
8. **Accessibility:** each row is one screen-reader item ("Spicy fart by Gary, 4 minutes ago, 12 reactions, under 1 km away") with View on Map and the author as separate actions; touch targets at least 48 dp; text scales.
9. **Voice:** every empty and error state has at least 3 lines in the product voice; the copy here is a proposal, settled in the mockup and build.

## States
| State | What the user sees |
|---|---|
| Loading (first) | Segment switch, header, 4 skeleton rows |
| Nearby, content | Header "Within ~1 km of you", rows newest first |
| Nearby, widened | Header "Within ~2 km of you" (wider area) |
| Nearby, no location | Header "Around where your map was" + [Use my location]; rows without distance |
| Nearby, empty | "Dead air around here." + [Log the first one] + [Open the map] |
| Following, content | Rows from people you follow, anywhere |
| Following, follows nobody | "Your people list is empty." + [Find people on the map] |
| Following, quiet | "Your people are holding it in." + [Check Nearby] |
| Page error | Rows kept + footer "That one got stuck. [Try again]" |
| First-load error | Full-list card + retry |
| Offline | Cached rows + "Offline · showing what we had" bar, no load-more |
| Sheet open | Shared fart sheet over the Feed |

## Data and backend
- `LoadFeed` (chunk 1): `nearbyStart` / `nearbyNext` / `followingPage`; `FeedDistance` for rows. The centre: device fix if permission is granted, else `LastMapCamera`, else the default camera.
- Blocked authors hidden on the client from `SafetyRepository.observeBlockedUids` (as the map does), including rows already loaded.
- Author names: `ProfileRepository`. Whether you follow anyone (first-open default, empty-state split): `FollowRepository`.
- No backend change.

## Monetization and safety
- No purchase prompts in the Feed (Monetization.md). Report and block stay in the sheet.
- Nearby is PUBLIC only (adults by rules); Following shows a teen's farts only to their approved followers.

## Analytics
- `feed_segment_viewed(segment: nearby | following, widened)`.
- `marker_opened(source = feed)` (replaces `social_tab`); `profile_viewed(source = feed)`.
- No ids, no coordinates, no cells. Added to `Observability.md` in this chunk.

## Existing code
- Kept: `LoadFeed`, `FeedDistance`, `FartSheetHost` and its ViewModels, `MainShellAction.OpenUser`, the `FartLink` open-on-map path, `LastMapCamera`, `LocationProvider`.
- Rebuilt: `FeedViewModel` / `FeedScreen` / `FeedState` in `feature/feed/presentation`, and a feed row in `core/design`. `feature/social` and its tests are deleted; `MarkerSource.SOCIAL_TAB` becomes `FEED`.

## Out of scope
- Comments, place names, ranking boosts, a "new farts" pill, people suggestions, search.

## Build notes
- The Map's Back-to-Feed hand-off mirrors `UserProfileHandOff` (one pending return, cleared when leaving the Map tab).
- Built as planned, with these deviations:
  - distances use the existing `DistanceBucket` (see decision 2), so `FeedDistance` was dropped;
  - row times use the sheet's hour granularity for others' farts ("less than an hour ago");
  - each empty state has one copy line, not three rotating variants;
  - the row lives in `feature/feed/presentation/FeedScreen.kt`, not `core/design` (only the Feed uses it).
- The old Social slice (`feature/social`) is deleted; the Nearby live listener it used (`MapFartRepository.observeNearbyFarts`, `ObserveVisibleMapFarts.nearby`) had no caller left and was removed in the close.
