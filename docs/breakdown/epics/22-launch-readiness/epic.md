# Launch readiness

| | |
|---|---|
| ID | `launch-readiness` |
| Kind | Foundation |
| Size | M |
| Wave | 7 |
| Depends on | `first-run`, `push-ios`, `share-fart`, `feed`, `other-profiles`, `add-friend`, `store`, `settings-safety`, `assets-avatars`, `assets-sounds`, `assets-brand` |
| Unlocks | none |
| Launch bar | Core loop, no dead ends; Share card; Monetization and safety live; Store-safe, stable, voiced |
| Status | Not started |

## Goal
Translation pass into the launch languages, store listings and screenshots, privacy labels and data safety, App Check enforcement, crash and performance check, release builds and submission.

Done when: Every launch-bar item is checked, and release builds are submitted to both stores.

## Journey
n/a

## Screens
- Translation pass into the launch languages (string catalog from `design-system`)
- Store listings, screenshots, preview video (store-listing skill), localized
- Privacy labels + data safety from the data map
- App Check enforcement
- Crash-free and performance check on test devices
- Release builds + submission on both stores

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Translation pass | shared | Not started |
| 2 | App Check + release hardening | backend | Not started |
| 3 | Store listings + screenshots | docs | Not started |
| 4 | Privacy forms + submission | owner | Not started |
| 5 | Final launch-bar check | close | Not started |

## Builds on
- Every other epic

## Out of scope
- Post-launch features

## Rules that apply
- 4.3: pitch as a social map game; no placeholder UI or empty map at review
- UGC 1.2: filter, report, block, contact
- App Check release-blocking
- Review prompt never after an error, max once per 90 days

## Decisions from the breakdown
- Localization: as many languages as possible (owner)
- Age rating follows the 13+ band (decision 13)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Which launch languages, and machine vs human translation
- Age rating answers (Apple 13+ / Google Teen?)
- Launch markets: worldwide at once or a soft launch city/country first (growth scan suggests one city)
- Crash-free target
