# Explore the map

| | |
|---|---|
| ID | `explore-map` |
| Kind | Journey |
| Size | M |
| Wave | 2 |
| Depends on | `design-system` |
| Unlocks | `first-run`, `log-fart`, `fart-detail` |
| Launch bar | Core loop, no dead ends |
| Status | Building |

## Goal
The launch screen rebuilt: app shell with the Map · Feed · (💨) · Store · Profile bar (ADR-0031), the map with My / Friends / Global tabs, clustering, official markers, a nearby carousel, you-are-here with the location primer on first 'center on me', and the fart sheet at half height (the preview).

Done when: The owner opens the app on Android and iOS, lands on the map, switches tabs, sees clustered fuzzed farts and opens a preview sheet.

## Journey
opens the app → lands on the map (Global tab) → pans/zooms, clusters split → taps 'center on me' (location primer the first time) → switches My / Friends / Global → taps a marker → preview sheet

## Screens
- App shell + tab bar (`FartNavBar`: Map · Feed · (💨) · Profile now, Store when epic 20 lands)
- Map screen: HUD with LIVE badge, My / Global tabs (+ Friends after `follow-graph`), clustering, official markers, you-are-here, location primer
- Nearby carousel (on the map)
- Fart sheet, half-height state (the preview)

## Chunks
| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing | frame | S | Done |
| 2 | Backend: official markers (flag, rules + tests, admin seed script) | backend | S | Not started |
| 3 | Screen: app shell + tab bar | screen | M | Not started |
| 4 | Screen: map (HUD, tabs, shared clustering, design-system markers in both hosts, you-are-here, primer, states, empty nudge) | screen | L | Not started |
| 5 | Screen: nearby carousel | screen | S | Not started |
| 6 | Screen: fart sheet half-height preview | screen | M | Not started |
| 7 | Journey close | close | — | Not started |

Flow map: [`mockups/flow.html`](mockups/flow.html).

## Journey decisions
Agreed with the owner on 2026-12-10.

1. **Marker tap opens one sheet with two heights.** Half height is the preview (this epic); dragging up gives the full detail (`fart-detail`). No separate preview card.
2. **Tab labels are My / Friends / Global.** The internal enum and stored value stay `MINE` / `FOLLOWERS` / `EVERYONE` (`map_filter_last_selected`, analytics `filter` param); only the user-facing labels change. Last-used tab persists; Global the first time.
3. **Friends is hidden until `follow-graph` ships.** That epic adds the Friends map query and the tab, with a real empty state that offers to follow someone. No dead end, nothing "coming soon".
4. **Clustering on device, in one shared Kotlin pass,** drawn with the design-system `ClusterMarker` / `FartMarker` on both platforms (both map hosts stop drawing stock pins). Zoomed-out counts reflect what is loaded (the existing 50-per-cell / 200-world caps), not true totals. No server aggregation at launch.
5. **Empty city: "Fart Map Official" markers are built here** (Scope.md cold start): an official flag, rules, an owner-run admin seed script and their own marker look, plus a "be the first" nudge in empty areas. Never fake users. The owner picks the launch city and places later.
6. **HUD keeps a map-level LIVE badge** (the map updates in real time). Nothing per fart says "now"; time stays hour-level everywhere (ADR-0019, clarified).
7. **Nearby carousel:** farts inside the current view under the active tab, newest first, refreshing as the map pans. Tapping a card flies to the marker and opens its half-height sheet. Hidden while a sheet is open. Cards show the fuzzed area and hour-level time only.
8. **Tab bar during the build:** new `FartNavBar` with Map · Feed · 💨 · Profile. Feed shows the old Social screen and Profile the old Profile screen until `feed` / `my-profile` rebuild them; Store stays hidden until `store`; Rank is removed (ADR-0031). 💨 opens Log a fart with the map's camera as the start.
9. **Settled before framing:** location is asked only at the first "center on me", after a primer; later starts center on the user without asking. Marker open plays the sound unless turned off. Deep links stay `fartmap://fart/{id}` and `fartmap://map?lat=…&lng=…`. Back: sheet → map → leave the app.
10. **Kept vs rebuilt:** kept: `MapViewModel` and its State/Action/Event, map domain (`MapFartRepository`, `ObserveVisibleMapFarts`, geohash cover), `FirestoreMapFartRepository`, `LocationProvider`, deep-link plumbing, delete dialog. Rebuilt: shell, map screen UI, both `MapHost` marker rendering, the sheet's half-height state.
11. **Analytics:** existing `map_viewed`, `marker_opened`, `location_permission_result`; `marker_opened` gains `source = carousel`.

## Builds on
- Map feature (viewport query, offline cache, fuzzed public coordinates), `farts` collection, map SDKs on both platforms

## Out of scope
- Detail screen (`fart-detail`)
- Log flow (`log-fart`)
- Follow data for the Friends tab (`follow-graph`; the tab shows an empty state until it lands)

## Rules that apply
- Map is the launch screen
- Public pins fuzzed; precise coords owner-only
- Location asked at first 'center on me', never at launch
- No 'coming soon' screens

## Decisions from the breakdown
- Clustering and My / Friends / Global tabs in; heat counts and layers post-launch (decision 4)
- Tabs at launch: Map · Feed · (💨) · Store · Profile (decision 11 as amended by ADR-0031)
- This journey owns the app shell (gate 2, call 2)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the chunk sessions
- Map style and marker design (map chunk mockup)
- Official marker schema and who authors them (backend chunk)
- First-launch camera without location (map chunk; likely the launch city)
