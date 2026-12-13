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
| Status | Done (owner test passed 2026-12-13) |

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
| 2 | Backend: official markers + regional counts (flag, exact pins, rules + tests, seed script, 7-day region buckets, prune job) | backend | M | Done (#77) |
| 3 | Screen: app shell + tab bar ([screen file](screens/app-shell.md)) | screen | M | Done (#78) |
| 4 | Screen: map ([screen file](screens/map.md)) | screen | L | Done (#79) |
| 5 | Screen: nearby carousel ([screen file](screens/nearby-carousel.md)) | screen | S | Done (#80) |
| 6 | Screen: fart sheet half-height preview ([screen file](screens/fart-sheet-preview.md)) | screen | M | Done (#81) |
| 7 | Journey close ([test plan](test-plan.md)) | close | — | Done (#82) |
| 8 | Owner-test fixes 1: offline chip flicker, pin tap centers, instant reaction counts, tab press shape, roomier nearby card ([mockup](mockups/nearby-card-v2.html)), own farts at their precise point | fix | M | Done (#83) |

Flow map: [`mockups/flow.html`](mockups/flow.html).

## Journey decisions
Agreed with the owner on 2026-12-10.

1. **Marker tap opens one sheet with two heights.** Half height is the preview (this epic); dragging up gives the full detail (`fart-detail`). No separate preview card.
2. **Tab labels are My / Friends / Global.** The internal enum and stored value stay `MINE` / `FOLLOWERS` / `EVERYONE` (`map_filter_last_selected`, analytics `filter` param); only the user-facing labels change. Last-used tab persists; Global the first time.
3. **Friends is hidden until `follow-graph` ships.** That epic adds the Friends map query and the tab, with a real empty state that offers to follow someone. No dead end, nothing "coming soon".
4. **Clustering on device, in one shared Kotlin pass,** drawn with the design-system `ClusterMarker` / `FartMarker` on both platforms (both map hosts stop drawing stock pins). ~~Zoomed-out counts reflect what is loaded; no server aggregation at launch.~~ Amended 2026-12-10 (chunk 2): this bent ADR-0023, so zoomed out the map shows server-kept regional counts (decision 13); clusters of loaded markers apply when zoomed in.
5. **Empty city: "Fart Map Official" markers are built here** (Scope.md cold start): an official flag, rules, an owner-run admin seed script and their own marker look, plus a "be the first" nudge in empty areas. Never fake users. The owner picks the launch city and places later.
6. **HUD keeps a map-level LIVE badge** (the map updates in real time). Nothing per fart says "now"; time stays hour-level everywhere (ADR-0019, clarified).
7. **Nearby carousel:** farts inside the current view under the active tab, newest first, refreshing as the map pans. Tapping a card flies to the marker and opens its half-height sheet. Hidden while a sheet is open. Cards show the fuzzed area and hour-level time only.
8. **Tab bar during the build:** new `FartNavBar` with Map · Feed · 💨 · Store · Profile. Feed shows the old Social screen and Profile the old Profile screen until `feed` / `my-profile` rebuild them; ~~Store stays hidden until `store`~~ Amended 2026-12-12 (chunk 3): the bar needs four tabs to keep 💨 centered, so Store shows today's Wardrobe until `store`; Rank is removed (ADR-0031). 💨 opens Log a fart with the map's camera as the start.
9. **Settled before framing:** location is asked only at the first "center on me", after a primer; later starts center on the user without asking. Marker open plays the sound unless turned off. Deep links stay `fartmap://fart/{id}` and `fartmap://map?lat=…&lng=…`. Back: sheet → map → leave the app.
10. **Kept vs rebuilt:** kept: `MapViewModel` and its State/Action/Event, map domain (`MapFartRepository`, `ObserveVisibleMapFarts`, geohash cover), `FirestoreMapFartRepository`, `LocationProvider`, deep-link plumbing, delete dialog. Rebuilt: shell, map screen UI, both `MapHost` marker rendering, the sheet's half-height state.
11. **Analytics:** existing `map_viewed`, `marker_opened`, `location_permission_result`; `marker_opened` gains `source = carousel`.

### Backend decisions (chunk 2, agreed 2026-12-10)
12. **Official markers are `farts` docs** with `is_official: true` and the reserved author id `fart_map_official`, written only by the Admin SDK (client creates already reject unknown fields). They are PUBLIC, carry the joke in `description_text`, and flow through the existing map query, sheet and reactions. **Exact pin:** the location trigger does not re-fuzz official docs (they mark places, not people); user farts are unchanged. Reactions work; with no account behind the author, no push or stats are produced. Reports are stored but never auto-hide an official marker; the owner removes one with the script. Seeding: `npm run seed:official` from a JSON file (stable ids, `--remove`, `--allow-prod` required for production, text and coordinates validated). The owner picks the city and writes the jokes later.
13. **Regional counts (ADR-0023):** a server trigger counts PUBLIC, not hidden, not removed, not official farts into per-UTC-day buckets per region at two levels (geohash-4 ≈ 40 km, geohash-3 ≈ 150 km) in `region_counts`. The client sums the last 7 days; a daily scheduled job prunes older days. A fart that turns hidden, removed or non-public leaves its count. Any count ≥ 1 shows a number bubble, no place name. Signed-in users read; only the server writes. Client display is part of chunk 4.

### Owner-test decisions (agreed 2026-12-13)
14. **Your own farts sit at their precise point, for you only.** The map reads each own fart's owner-only `private/location` once and draws it there; everyone else, and every other fart, stays at the fuzzed public point. Prompted by own pins sitting up to ~600 m off.
15. **Zoomed-out counts keep the 7-day window for launch.** All-time counts are a possible post-launch change (a running per-region total kept by the same trigger, plus a one-off backfill); not scheduled.
16. **Nearby card is roomier** (approved `mockups/nearby-card-v2.html`): 300 px wide, 16 padding, 48 avatar, text on up to 2 lines, the reaction as a pill beside the title, the OFFICIAL tag on the meta line, cards in the row share one height.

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
- First-launch camera without location (map chunk; likely the launch city)
