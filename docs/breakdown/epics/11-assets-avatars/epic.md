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
Claude draws the free and paid fart avatars/pin icons as vector art from the art bible, with the owner's feedback, integrates them into the catalog and replaces the placeholders.

Done when: The launch avatar set is in the repo and the catalog, with no placeholders left.

## Journey
n/a

## Screens
- Free + paid fart avatars / pin icons per the art bible
- Catalog entries and placeholder swap

## Chunks
| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Prompt sheet: mascot reference + 10 avatars (`art/prompts/avatars-1.md`) | assets | S | Done (2026-12-27) |
| 2 | The 8 paid avatars in style v2, drawn by Claude; the owner approves each (`planning/design/ArtBible.md` §5.2) | assets + owner | M | Done (2026-12-27) |
| 3 | The 2 free avatars in style v2, and the `avatar-art` skill for later drops | assets + owner | S | Done (2026-12-27) |
| 4 | Images in the app: conversion, `Avatar`, `FartMarker`, iOS marker views, share card; `avatarGlyph()` goes | assets + app | M | In review |

## Builds on
- `art-bible`, cosmetic catalog, seed scripts

## Out of scope
- Store UI (`store`)

## Rules that apply
- Cosmetic only

## Decisions from the breakdown
- Launch cosmetic types: avatars/pins and sounds (decision 7)
- The full seeded catalog, 2 free + 8 paid avatars (owner, `store` framing)
- Claude draws the images as SVG, the owner gives feedback only, and a trial comes first (owner, 2026-12-26, `planning/design/AssetApproach.md`)
- Style v2: separate characters caught in the act, printed-comic look, toxic green gas and a dead fly; paid avatars first, mascot and app icon separately (owner, 2026-12-27, `ArtBible.md` §1)
- If vector art fails: an AI image tool, Ideogram Plus first. The owner decides then.

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- ~~Which image tool?~~ Claude vector art, decided 2026-12-26.
- Which Claude terms apply, and can the art be protected? Legal check before launch (`planning/OwnerTodo.md` §F).
- ~~Chunk 4: how do images replace the emoji `avatarGlyph()`?~~ `avatarArt(id)` gives the bundled image, and an id the app does not know still shows the neutral 💨.
