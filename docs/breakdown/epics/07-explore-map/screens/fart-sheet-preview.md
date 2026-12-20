# Fart sheet: half-height preview

| | |
|---|---|
| Epic / chunk | `explore-map` / 6 |
| Size | M |
| Mockup | `mockups/fart-sheet-preview.html` (approved 2026-12-12) |
| Status | Done (#81) |

## Purpose
What you see the moment you open a fart: a half-height sheet over the live map with who, what, when, the text, its sound and the reactions. Most taps end here; dragging up gives the full fart. Comes from a marker, a carousel card, a push or a link, and from the Feed tab's list.

## Decisions
Agreed with the owner on 2026-12-12 (journey decision 1 sets the frame: one sheet, two heights).

> **Changed 2026-12-20 (owner, issue #123):** no separate half-height layout and no "Open full fart" button. The sheet has one layout with all the content (the full detail) and opens at half the screen like a native sheet; dragging up, or tapping the grab handle, shows the rest. The "half height shows" list below now describes what is at the top of that one layout.

- **Opening:** a marker, a carousel card, a push or a `fartmap://` link opens the sheet at half height. Drag up, or tap "Open full fart" (also the screen-reader path), for full height. Drag down to close.
- **Half height shows:**
  - the avatar in its flavor ring (official: the gold look);
  - one line: the author's display name (one public-profile read for the opened fart; "Fart Map Official" for landmarks), the flavor, an hour-level age, and a rough distance when the user's location is known (the carousel's rule: "< 1 km", else whole km);
  - up to 3 lines of the text;
  - a play button when the fart has a sound;
  - the reaction row: react in place, your reaction highlighted, with counts and the approved emoji (😵 Dead · 🤢 Toxic · 🪦 RIP · 👃 Smelled it · 👑 Legend);
  - a ⋯ menu: Report and Block for others' farts, Delete for your own (with today's confirmation dialog). Your own fart also shows its visibility.
- **Map stays live at half height:**
  - no scrim, and the map pans freely;
  - tapping another marker swaps the preview to that fart;
  - tapping empty map closes the sheet.
  - Full height covers the map.
- **Full height:** today's detail content (the `fart-detail` epic rebuilds it), plus the author line. Its reaction chips switch to the same emoji.
- **Back:** full → half → closed.
- **Carousel:** hidden while the sheet is open, as decided in chunk 5.
- **Feed tab:** uses the same sheet, with the list visible above it at half height.
- **Sound:** the fart's sound still plays on open unless turned off (journey decision 9). The play button replays it.

## States
| State | What the user sees |
|---|---|
| Half height, someone else's fart | Identity line, text (3 lines), play button if any, reaction row, ⋯ with Report and Block |
| Half height, own fart | Same, plus its visibility; ⋯ has Delete |
| Official landmark | Gold avatar and the "Fart Map Official" name, the joke as text, reactions; ⋯ has Report |
| Author name loading | The name slot shows a short placeholder shimmer; nothing else waits |
| Author name unavailable | The line starts with the flavor (no name), nothing broken |
| No text | No text block; the identity line and reactions remain |
| Offline | The cached fart shows; reacting follows today's offline behaviour (queued write, rejection snackbar) |
| Full height | Today's detail content with the author line and emoji reaction chips |
| Report / block flow | Today's report sheet and block dialog, opened from ⋯ |

## Data and backend
- One public-profile read (`ProfileRepository.observePublicProfile(authorUid)`) for the opened fart's display name; skipped for official farts (no profile behind the reserved author).
- Reactions as today (`ReactionsViewModel`, `reactions` collection, server counters). Report and block as today (`FartSafetyViewModel`).
- No backend change.

## Monetization and safety
- No purchase prompts (sheets on the map are a no-prompt surface).
- Report and Block stay one tap away (⋯) on every fart that isn't yours. Rules about reporter identity and auto-hide are unchanged.
- No coordinates or exact time: hour-level age and a coarse distance only.

## Analytics
- None new: `marker_opened` already fires on open, with its source.

## Existing code
- Kept: `FartDetailContent` (now with official, avatar and distance), `ReactionsViewModel`, `FartSafetyViewModel`, the delete dialog, `MapViewModel` / `SocialViewModel` selection.
- Rebuilt: `FartSheetHost` (was `FartDetailHost`) wraps the screen in a non-modal `BottomSheetScaffold` with two heights; `FartSheetContent` (was `FartDetailSheet`) holds the preview on top and today's detail below. `ReactionBar` now draws the design system's `ReactionRow` with the emoji.
- New: `FartAuthorViewModel` (the author's display name, one read per open author); `MapHost` reports a tap on the map itself (`onMapTap`: Google Maps `onMapClick`; on iOS a tap recognizer that ignores markers and waits out a double tap), and `MapAction.MapTapped` closes the sheet.

## Out of scope
- The full-height redesign, sound playback UI and the supporter badge (`fart-detail`).
- Tapping the author to open their profile (`other-profiles`). Share (`share-fart`). Comments (post-launch).

## Build notes
- Compose's `ModalBottomSheet` always scrims, so the sheet is Material's standard (non-modal) sheet in a `BottomSheetScaffold`. Its half height is half the area above the 💨 dock strip, plus that strip (issue #123; it used to be the measured preview part).
