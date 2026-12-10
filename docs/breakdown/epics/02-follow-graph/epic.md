# Follow graph

| | |
|---|---|
| ID | `follow-graph` |
| Kind | Foundation |
| Size | M |
| Wave | 1 |
| Depends on | none |
| Unlocks | `feed`, `other-profiles` |
| Launch bar | Core loop, no dead ends |
| Status | Not started |

## Goal
Backend for following: collection, rules, follower/following counters, new-follower push, and the queries behind the Friends map tab and the followed part of the Feed. Shared repository contract in shared.

Done when: Follow/unfollow, counts, lists and followed-farts queries work against the emulator with rules tests, and the new-follower push is sent.

## Journey
n/a

## Screens
- Follows collection + rules + emulator rules tests
- Server-kept follower/following counters
- New-follower push (function)
- Queries/contracts for the Friends map tab and followed farts in the Feed
- Repository contract in `shared` + fake, implementation in `firebaseData`

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | Collection, rules, counters + tests | backend | Not started |
| 3 | New-follower push + followed-farts query | backend | Not started |
| 4 | Shared contract + firebaseData implementation | shared | Not started |
| 5 | Map Friends tab: show the tab, wire the FOLLOWERS map query, empty state that offers to follow someone (explore-map decision 3) | screen | Not started |

## Builds on
- `users`, `farts` visibility (FOLLOWERS tier already exists), `blocks`, push via `lib/push.ts`

## Out of scope
- Profile screens and follow buttons (`other-profiles`)
- Feed UI (`feed`)

## Rules that apply
- Following list is private by default (ADR-0012)
- Server is authoritative for counters and visibility
- Blocked users can't follow or see each other's content

## Decisions from the breakdown
- Follow graph is in the MVP; it powers the Friends map tab, Feed and follow push (decisions 4, 5, 9)
- Visibility default stays adults PUBLIC, teens FOLLOWERS (decision 15)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- ADR-0009 (accepted) says follow-only with approval: does approval still fit the viral goal, or does it need a Proposed ADR for open follow?
- How followers-only farts are queried at scale (fan-out on read vs write)
- Minors in discovery: can adults find/follow 13–17 users?
- Block both ways vs blocker-only (parked)
