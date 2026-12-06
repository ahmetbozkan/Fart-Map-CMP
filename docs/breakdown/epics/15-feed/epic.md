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
| Status | Not started |

## Goal
Feed tab rebuilt: nearby public farts plus farts from people you follow, each with 'View on Map' and opening the detail screen.

Done when: The owner scrolls nearby and followed farts on Android and iOS, opens one, and jumps to it on the map.

## Journey
taps Feed → scrolls nearby and followed farts → opens one → 'View on Map'

## Screens
- Feed screen (nearby + following)

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Feed screen + close | screen | Not started |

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

## Open questions for the epic session
- One mixed list or Nearby / Following segments?
- Ranking: newest only?
