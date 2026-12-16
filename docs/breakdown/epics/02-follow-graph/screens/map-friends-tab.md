# Map: Friends tab

| | |
|---|---|
| Epic / chunk | `follow-graph` / 5 |
| Size | S |
| Mockup | `mockups/map-friends-tab.html` (approved 2026-12-16) |
| Status | Done (#107) |

## Purpose
The map's middle tab: farts from the people you follow, on the same map as My and Global. Reached from the tab bar on the map; "Find farters" sends you to Global, where tapping a fart leads to its author (`other-profiles`).

## Decisions
Agreed with the owner on 2026-12-16. Extends `07-explore-map/screens/map.md`; everything not listed here works as there.
- **Tabs:** `SegmentedControl` **My · Friends · Global**. The last-used tab is saved (`map_filter_last_selected`), including Friends; a stored Friends is no longer turned into Global (journey decision 9). Global stays the first-time default.
- **What it shows:** PUBLIC and FOLLOWERS farts from people you actively follow, from your Friends list (`users/{uid}/friend_farts`). Your own farts never show here; blocked authors are filtered out as on the other tabs.
- **Zoom:** like My, every zoom shows farts (clustered); zoomed out reads the newest 200 friend farts worldwide. Region count bubbles stay Global-only.
- **Carousel:** the nearby carousel works under Friends (newest friend farts in view). Friend farts carry no reaction counts, so cards show no reaction chip.
- **Fart sheet:** opening a friend's fart reads the live fart for its reactions (the Friends copy has no counts).
- **Empty, follows nobody** (following count 0): card "No crew yet." / "Follow some farters and their farts land here." + **Find farters** → switches to Global (saved like a tab tap).
- **Empty, nothing in view** (follows people, zoomed in, nothing here): card "Your crew hasn't hit this air yet." / "They're out there somewhere. Probably." + **Zoom out** → pulls the camera back a few zoom levels around the current center.
- **After a log:** unchanged: your new fart isn't on Friends, so the map switches to My for the session.
- **Opening a fart** (push, link, carousel, Profile): someone else's FOLLOWERS-only fart switches the session to Friends (it's the only tab that shows it); someone else's PUBLIC fart switches to Global as today; your own as today.

## States
| State | What the user sees |
|---|---|
| Loading | Spinner chip under the tabs (as on the other tabs) |
| Ready | Friend farts, clusters, carousel |
| Empty, follows nobody | "No crew yet" card with Find farters |
| Empty, nothing in view | "Your crew hasn't hit this air yet" card with Zoom out |
| Capped | "Zoom in to see more" (a cell hit its limit) |
| Offline / cached | Offline chip; cached friend farts stay |
| Error | Error card with Retry |

## Data and backend
- Reads `MapFartRepository.observeMapFarts(MapQuery(MapSource.Friends(uid), area))` (chunk 4) through `ObserveVisibleMapFarts`; following count from `FollowRepository.observeCounts(uid)`; the live fart for the sheet via the existing fetch.
- Server: the Friends list is written by functions only and readable by its owner (chunk 3); the per-doc FOLLOWERS rule lets a follower read the live fart.

## Monetization and safety
- Free, as the whole map. Fuzzed coordinates only (copies never hold the private location). Teens see teens' and adults' farts they follow; adults never follow teens (ADR-0034).

## Analytics
- Existing `map_viewed` with `filter` = `followers`; `marker_opened` (source map). No new events.

## Existing code
- Kept: `MapViewModel`, `MapScreen`, filter persistence, clustering, carousel, sheet host. Changed: the FOLLOWERS branch reads `MapSource.Friends` instead of an empty list; `MapLayer` already keeps Friends on the farts layer; the open-fart filter switch; the slot cards.

## Out of scope
- Following people, profiles and the Follow button (`other-profiles`); the Feed's followed section.

## Build notes
- "Zoom out" is 3 levels; the card doesn't show when the map is already fully zoomed out.
- Known limit: if the one-off live read of a friend fart fails (mostly offline), its sheet shows the copy's empty reaction counts. Counts don't update live while the sheet is open (Global's do, through its listener).
