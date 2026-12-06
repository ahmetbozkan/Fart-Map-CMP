# Design system

| | |
|---|---|
| ID | `design-system` |
| Kind | Foundation |
| Size | M |
| Wave | 1 |
| Depends on | none |
| Unlocks | `art-bible`, `explore-map` |
| Launch bar | Core loop, no dead ends; Store-safe, stable, voiced |
| Status | Not started |

## Goal
2-3 visual directions as HTML mockups, owner picks one, then tokens, type, components, motion and the phone-frame mockup kit in Compose and HTML. Includes the voice guide and a localizable string catalog for Android and iOS.

Done when: Every journey can build screens from the Compose components, mock up with the HTML kit, and add strings that are ready for translation.

## Journey
n/a

## Screens
- 2–3 visual directions as HTML mockups (map, detail, log, profile), owner picks one
- Compose tokens (color, type, spacing, shape, motion) and core components (buttons, cards, sheets, tab bar, chips, inputs, reaction bar, locked-item badge)
- HTML phone-frame mockup kit matching the Compose components
- Voice guide (do/don't, examples) and a localizable string catalog for Android and iOS

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Directions as HTML mockups | design | Not started |
| 2 | Tokens + type in Compose | shared | Not started |
| 3 | Core components in Compose | shared | Not started |
| 4 | HTML mockup kit + voice guide + string catalog | shared | Not started |

## Builds on
- Existing Compose resources (289 English strings) and theme code in `shared`

## Out of scope
- Screen designs (each journey's screen sessions)
- Asset style (`art-bible`)

## Rules that apply
- Voice: humor in every string
- Map-first
- Parity: same behavior on Android and iOS

## Decisions from the breakdown
- Existing UI is rebuilt fresh on this system (owner, before the breakdown)
- Localization plumbing lands here; the translation pass is in `launch-readiness` (decision 18)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Dark-only, or light + dark?
- Which direction from the old mockups (neon green on black) carries over?
- Dynamic type / accessibility targets
- Compose resources vs a single shared catalog that iOS can use for the store listing too
