# Map

| | |
|---|---|
| Epic / chunk | `explore-map` / 4 |
| Size | L |
| Mockup | `mockups/map.html` (approved 2026-12-12) |
| Status | Done (#79) |

## Purpose
The launch screen: a live, dark map of farts around you or the launch city, filtered to yours or everyone's, with a way to center on yourself and a nudge to log when an area is empty.

## Decisions
Agreed with the owner on 2026-12-12.

- **First camera:** the launch city at city zoom, a config value (`MapCamera.DEFAULT`, Istanbul until the owner picks the city). Later launches center on the user if location was already granted (today's behavior).
- **HUD** (`MapHudBar`): avatar (opens the Profile tab) · map-level LIVE badge · the user's farts-logged total from `user_stats` · settings (opens Settings). No streak yet: `my-profile` adds the server-kept streak, and the HUD shows it then.
- **Tabs:** `SegmentedControl` **My / Global**; the last-used one is saved (`map_filter_last_selected`), Global the first time. `follow-graph` adds Friends between them (journey decisions 2, 3).
- **Map style:** dark neon style on both platforms (Google Maps style JSON on Android, MapKit dark/muted on iOS); no stock pins.
- **Markers** (design-system visuals drawn into both native maps):
  - fart: the author's avatar in a flavor-colored ring, at the fuzzed public point; the user's own glows and sits at its precise point, for the user only (decision 14); pending (not yet on the server) at half opacity with ", posting" in its screen-reader label;
  - official (`is_official`): gold ring, ⭐ badge, "OFFICIAL" tag, no flavor color or avatar;
  - cluster: a number bubble, clustered on device in shared Kotlin (journey decision 4);
  - tapping a fart centers the map on it at the same zoom, a little above the middle so the half-height sheet doesn't cover it (a carousel tap does the same at street zoom);
  - you-are-here dot once location is known.
- **Zoom levels:** zoomed in, loaded farts (clustered). Below city level, regional count bubbles from `region_counts` (sum of the last 7 days; geohash-4 cells, then geohash-3 further out), any count ≥ 1, no place name. Tapping a cluster or a region bubble zooms into it. Under **My**, zoomed out keeps showing the user's own farts (clustered), not region counts (those cover everyone's public farts).
- **Center on me:** the first tap shows a primer sheet (why we ask; others only ever see a fuzzed ~1 km area), then the OS prompt. Never at launch. Denied / blocked (with "Open settings") / services off / no fix keep today's dismissible notice cards.
- **Empty view** (zoomed in, data loaded, nothing under the active tab): a "be the first" card in the carousel's slot above the bar (never over 💨); its button opens Log a fart at the current camera. Hidden as soon as a marker is in view.
- **Kept, restyled:** loading spinner, offline chip, error card with Retry, "zoom in to see more" when a cell hit its limit, the session-only filter switch after a log or link, after-log fly-to, deep-link open notices.
- **Not on this screen:** pull-to-refresh and long-press (the map is live; pin adjust belongs to Log a fart). The sheet's half height is chunk 6, the nearby carousel chunk 5.

## States
| State | What the user sees |
|---|---|
| Loading | Map + HUD, a small spinner chip under the tabs |
| Ready, zoomed in | Markers, clusters, official pins |
| Ready, zoomed out | Regional count bubbles |
| Empty area | "Be the first" card above the bar |
| Capped | "Zoom in to see more" card |
| Offline / cached | Offline chip once cached data has lasted ~3 s with no server answer (a pan's cache-first answer doesn't flash it); cached markers stay |
| Error | Error card with Retry; map stays usable |
| Location primer | Sheet before the OS prompt (first center-on-me) |
| Location notice | Denied / blocked / off / no fix card, dismissible |
| Pending marker | Half-opacity marker until the server has it |

## Copy direction
Product voice (VoiceGuide). Empty card: "Nobody's claimed this air yet." / "Be the first". Primer: honest about fuzzing, one joke at most.

## Analytics
Existing `map_viewed`, `marker_opened` (source map), `location_permission_result`. No new events.

## Accessibility
Markers keep their screen-reader labels ("A level-[flavor] fart, [time ago]", "Your …", official: "Fart Map Official: [text]"); clusters and region bubbles read their count. Reduced motion: no marker drop or LIVE pulse.
