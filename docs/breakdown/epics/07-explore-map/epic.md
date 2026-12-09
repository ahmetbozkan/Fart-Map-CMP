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
| Status | Not started |

## Goal
The launch screen rebuilt: app shell with the Map · Feed · (💨) · Store · Profile bar (ADR-0031), the map with My / Friends / Global tabs, clustering, you-are-here with the location primer on first 'center on me', and the fart preview sheet.

Done when: The owner opens the app on Android and iOS, lands on the map, switches tabs, sees clustered fuzzed farts and opens a preview sheet.

## Journey
opens the app → lands on the map (Global tab) → pans/zooms, clusters split → taps 'center on me' (location primer the first time) → switches My / Friends / Global → taps a marker → preview sheet

## Screens
- App shell + tab bar (Map · Feed · (💨) · Store · Profile, ADR-0031), with placeholders for tabs not built yet hidden, never 'coming soon'
- Map screen: My / Friends / Global tabs, clustering, you-are-here, CTA to log
- Fart preview sheet

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | Backend: clustering/query support if needed | backend | Not started |
| 3 | Screen: app shell + tab bar | screen | Not started |
| 4 | Screen: map with tabs + clustering | screen | Not started |
| 5 | Screen: preview sheet | screen | Not started |
| 6 | Journey close | close | Not started |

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

## Open questions for the epic session
- Friends tab before `follow-graph` lands: hide or empty state?
- Map style and marker design (design session)
- Clustering on device vs server-side
- What does a new user in an empty city see? (seeded official markers were suggested by the growth scan)
