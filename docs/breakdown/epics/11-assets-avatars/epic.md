# Assets: fart avatars and pins

| | |
|---|---|
| ID | `assets-avatars` |
| Kind | Assets |
| Size | S |
| Wave | 3 |
| Depends on | `art-bible` |
| Unlocks | `launch-readiness` |
| Launch bar | Monetization and safety live; Store-safe, stable, voiced |
| Status | Building |

## Goal
Owner generates the free and paid fart avatars/pin icons from the art bible; Claude integrates them into the catalog and replaces placeholders.

Done when: The launch avatar set is in the repo and the catalog, with no placeholders left.

## Journey
n/a

## Screens
- Free + paid fart avatars / pin icons per the art bible
- Catalog entries and placeholder swap

## Chunks
| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Prompt sheet: mascot reference + 10 avatars (`art/prompts/avatars-1.md`) | assets | S | In review |
| 2 | Owner picks the image tool and makes the mascot sheet; Claude checks it | owner + assets | S | Not started |
| 3 | Owner makes the 10 avatars, Cloud Nine and Gas Monarch first; Claude checks each | owner + assets | S | Not started |
| 4 | Images in the app: conversion, `Avatar`, `FartMarker`, iOS marker views, share card; `avatarGlyph()` goes | assets + app | M | Not started |

## Builds on
- `art-bible`, cosmetic catalog, seed scripts

## Out of scope
- Store UI (`store`)

## Rules that apply
- Cosmetic only

## Decisions from the breakdown
- Launch cosmetic types: avatars/pins and sounds (decision 7)
- The full seeded catalog, 2 free + 8 paid avatars (owner, `store` framing)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Which image tool? Logged in `art/LICENCES.md` before the first image.
- Chunk 4: rendering images in `Avatar`, `FartMarker` and the iOS MapKit marker views replaces the emoji `avatarGlyph()`.
