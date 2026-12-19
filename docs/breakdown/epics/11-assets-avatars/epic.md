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
| Status | Not started |

## Goal
Owner generates the free and paid fart avatars/pin icons from the art bible; Claude integrates them into the catalog and replaces placeholders.

Done when: The launch avatar set is in the repo and the catalog, with no placeholders left.

## Journey
n/a

## Screens
- Free + paid fart avatars / pin icons per the art bible
- Catalog entries and placeholder swap

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Prompts + owner generation + integration | assets | Not started |

## Builds on
- `art-bible`, cosmetic catalog, seed scripts

## Out of scope
- Store UI (`store`)

## Rules that apply
- Cosmetic only

## Decisions from the breakdown
- Launch cosmetic types: avatars/pins and sounds (decision 7)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- How many avatars at launch (free / paid split)? The catalog has 2 free + 8 paid with briefs in the art bible §5.2; confirm or change.
- Image tool chosen and logged in `art/LICENCES.md`? Rendering images in `Avatar`, `FartMarker` and the iOS MapKit marker views replaces the emoji `avatarGlyph()`.
