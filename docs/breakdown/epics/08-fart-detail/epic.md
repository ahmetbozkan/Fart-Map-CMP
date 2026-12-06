# View and react

| | |
|---|---|
| ID | `fart-detail` |
| Kind | Journey |
| Size | M |
| Wave | 3 |
| Depends on | `explore-map` |
| Unlocks | `push-ios`, `share-fart`, `my-profile`, `feed` |
| Launch bar | Core loop, no dead ends; Monetization and safety live |
| Status | Not started |

## Goal
Full fart detail screen opened from the preview sheet: author, avatar, flavor, intensity, story, sound playback, reactions with counts, supporter badge slot, report sheet, delete own.

Done when: The owner opens a fart from the map on Android and iOS, reacts, plays its sound and reports it, and the author gets the reaction push on Android.

## Journey
opens a fart from the preview sheet → reads author, avatar, flavor, intensity, story → plays its sound → reacts → (author gets a push) → reports or deletes own

## Screens
- Fart detail screen (with supporter-badge slot)
- Report sheet

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | Screen: detail + reactions + sound | screen | Not started |
| 3 | Screen: report sheet | screen | Not started |
| 4 | Journey close | close | Not started |

## Builds on
- `reactions` + `onReactionWritten` counters, `onReactionCreated` push (Android), `moderation_reports` + `onReportCreated`, `SoundPlayer`

## Out of scope
- Share button's card (`share-fart`)
- Author tap → profile (`other-profiles`)
- Comments (post-launch)
- iOS push (`push-ios`)

## Rules that apply
- Report + block on every social surface
- Reporter identity never public
- Auto-hide at 3 reporters

## Decisions from the breakdown
- Full detail screen in the MVP (decision 5)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Which reactions (today's set vs the mockup's 4)?
- Show precise or fuzzed location text to the owner?
- Delete vs soft-remove UX
