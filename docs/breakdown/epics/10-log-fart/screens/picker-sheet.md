# "All" picker sheet

| | |
|---|---|
| Epic / chunk | `log-fart` / 4 |
| Size | S |
| Mockup | `mockups/picker-sheet.html` (approved 2026-12-14) |
| Status | In review |

## Purpose
The full set of avatars or sounds. "All ›" on the log sheet's avatar or sound row → this sheet over the log sheet → pick, then back to the log sheet with the choice selected.

## Decisions
Agreed with the owner on 2026-12-14. Journey decisions 5 and 6 in `epic.md` and log-sheet decisions 6 and 7 apply.

1. **"All ›" is always drawn** on the avatar and sound rows, whatever the catalog size (a consistent affordance; at launch the catalog has 2 avatars and 3 sounds).
2. **One sheet per row:** avatar "All" opens the avatar grid, sound "All" opens the sound list. No tabs.
3. **Unlocked tap:** an avatar selects and closes the sheet. A sound selects, plays once (silent mode respected) and the sheet stays open to audition others; leave with "Done", swipe down or back.
4. **Two sections:** "Yours" (free and owned, catalog order; the sound sheet starts with "No sound"), then "Unlock more" (locked, with a lock badge). "Unlock more" is hidden when nothing is locked.
5. **Locked sound preview:** a locked sound row has a ▶ button that plays it once; the row itself opens the unlock sheet. No button when the clip isn't bundled.
6. **Locked tap** opens today's unlock sheet over the picker. When the server-mirrored unlock arrives, the item is selected (the log sheet's existing logic): an avatar then closes the picker; a sound stays open with the item now under "Yours".
7. **Layout:** avatars in a 3-column grid with the name under each; sounds as list rows (▶, name, ✓ for the selected one or 🔒). The current selection is highlighted.

## States
| State | What the user sees |
|---|---|
| Normal | "Yours", then "Unlock more" if anything is locked; the current choice highlighted |
| Nothing locked | "Yours" only (today's starter catalog) |
| Catalog not loaded / offline first run | The bundled starter items only, no locked section |
| Submitting | The rows are not editable, so "All ›" is disabled |

## Data and backend
- Reads the log sheet's state (`avatars`, `sounds`, `avatarId`, `soundId`); no new reads or writes. Selection goes through the existing `AvatarSelected` / `SoundSelected` actions; the server still checks every cosmetic on write.

## Monetization and safety
- Locked items visible with a lock; the tap opens the unlock sheet (Buy is a placeholder until `store`). Previewing a locked sound is free and grants nothing. No paywall, no countdowns, no nags.

## Analytics
- New `cosmetic_picker_opened` (`type` = `avatar` | `sound`).
- Locked taps reuse `cosmetic_sheet_shown` (from the unlock sheet, unchanged).

## Accessibility
- Every item's name is its screen-reader label; locked items announce "locked"; the ▶ button announces "Preview <name>". Touch targets at least 48 dp.

## Existing code
- Kept: `LogFartViewModel` (selection, locked → `OpenUnlock`, `UnlockedFromSheet`), `CosmeticUnlockSheet`, `SoundPlayer`, the `Avatar` component.
- New: the picker sheet composable, the "All ›" link on `AvatarRow` / `SoundRow`, a preview action for locked sounds.

## Out of scope
- Buying and ad unlocks (`store`, `monetization-plumbing`); packs (Wardrobe).
- Search or filters (the catalog is small).

## Build notes
- Copy is a proposal; final strings go through the string catalogs.
- The picker is part of `LogFartState` (`picker`), so a rotation keeps it open; the ViewModel closes it on an avatar pick and when an unlocked avatar becomes selected (directly or once a pending unlock arrives).
- Differs from the mockup (frame 4): no "playing" state on the ▶ (the `SoundPlayer` contract doesn't report clip length or end); the ▶ only triggers playback. Usable sound rows show ▶ as a glyph and the whole row is the tap target; a locked row's ▶ is a separate button so screen readers reach it.
- The avatar picker has no "Done" (as in the mockup): a pick closes it, and swipe, scrim tap or back leave it unchanged.
- Preview availability uses the bundled clip set (`hasBundledSound`); remote clips don't exist yet.
