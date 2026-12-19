# Art bible: owner review

A docs epic: there is nothing to run on a device. It passes when the owner can generate a batch from it.

1. Open `planning/design/ArtBible.md` and `docs/breakdown/epics/05-art-bible/mockups/style.html` (in a browser).
   - Expect: the decisions from 2026-12-19 (mascot, cel-shaded sticker, pins in the flavor ring, icon, sounds, no sting) read the way you meant them.
2. Avatar briefs (§5.2): read the 10 rows.
   - Expect: each costume, prop and expression fits the item's name and line; change any you don't like (names and lines live in `backend/catalog/*.json`).
3. Sound briefs (§5.5): read the 12 rows.
   - Expect: each description matches the sound you'd want to sell.
4. Dry run (optional, 10 minutes): paste the §5.1 mascot reference-sheet prompt into any image tool you're considering.
   - Expect: a usable first mascot; if the tool can't hold the style, that's a reason to try another tool before `assets-avatars`.
5. Licences (§2): pick an image tool and a sound tool, and fill the "Tools" table in `art/LICENCES.md` before the first real batch.

Report: "passes", or the lines to change.
