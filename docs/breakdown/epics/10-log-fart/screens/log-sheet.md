# Log sheet

| | |
|---|---|
| Epic / chunk | `log-fart` / 3 |
| Size | L |
| Mockup | `mockups/log-sheet.html` (approved 2026-12-14) |
| Status | In review |

## Purpose
Log a fart without leaving the map. 💨 (or the map/Feed empty-state CTA) opens the sheet over the Map tab; "Let It Rip" hands the new fart to the map's confirmation (chunk 5); swiping away keeps the draft.

## Decisions
Agreed with the owner on 2026-12-14. Journey decisions 1–15 and 16–19 in `epic.md` apply; these are the screen-level ones.

1. **Opening height** (partly expanded): location card, avatar row, flavor steps. Below the fold, in order: intensity, when, story, sound, visibility. "Let It Rip" is pinned at the bottom at every height. Drag up for full height; the sheet scrolls.
2. **Location card:** a non-interactive map thumbnail with the pin, a status line and "Adjust". Never coordinate text.
3. **Adjust on the real map:** the sheet drops to a small bar ("Use this spot" / "Cancel"); the live map behind shows a fixed centre pin and a faint 500 m circle around the fix; the camera target is clamped to the circle (Google Maps target bounds, MapKit camera boundary). "Use this spot" returns to the sheet at its previous height. A pin the user placed is never overwritten by a later fix.
4. **Cooldown:** within 60 s of the last log the button is dimmed and counts down ("Reloading the cannon… 42s"), then lights up. Fields stay editable. The count starts from the last successful hand-off on this device; the server's rule stays authoritative.
5. **When:** chips "Just now" (default) · "1 h ago" · "This morning" / "Last night" (each only when it falls within the last 24 h) · "Pick…", which opens the platform time picker clamped to the last 24 h. No future.
6. **Avatar row:** free and owned first, then locked with a lock badge; "All ›" opens the picker sheet (chunk 4). Locked tap opens today's unlock sheet; the selection changes only when the server-mirrored unlock arrives.
7. **Sound row:** "No sound" first, then sounds. Tap selects and plays the sound once (respects silent mode). Locked tap opens the unlock sheet. "All ›" as for avatars. The "Play sounds on tap" switch is removed.
8. **Flavor:** five steps (🌸 Fresh · 🤔 Hmm · 🧀 Stinky · ☣️ Toxic · 💀 Lethal), default Stinky. **Intensity:** slider Whisper → Window-shaker with the fart-detail word bands, default 50.
9. **Story:** optional, 280 characters with a counter. A banned term (from `app_config/banned_terms`, bundled fallback) gets an error underline and one line under the field: "Keep it funny, not foul. Swap that word." "Let It Rip" stays disabled until it's gone.
10. **Visibility:** segmented Public · Followers · Private with a one-line explainer for the current choice and "Your exact spot stays private." 13–17 (and unknown band) see only Followers · Private, with no mention of Public. Default: adults PUBLIC, teens FOLLOWERS, last-used wins.
11. **Let It Rip:** heavy haptic, and the chosen sound plays (nothing for "No sound" or silent mode) as the sheet slides away; chunk 5's marker drop takes over.
12. **Close:** swipe down or back keeps the draft silently. Back first leaves adjust mode. The next open shows "Picked up where you left off." with a "Discard" link. The draft never holds a location.
13. **Hidden-by-filter banner (fart detail):** when the author's own fart has `hidden_reason == BANNED_TERM`, the existing hidden banner reads "A word in this one tripped our filter. A human will take a look." instead of the report wording. `MapFart`/detail model gains `hiddenReason`.

## States
| State | What the user sees |
|---|---|
| Locating | Thumbnail shimmer, "Sniffing out your spot…"; Let It Rip disabled; other fields usable |
| Not asked yet | "We need your spot to drop it. Your exact spot stays private." + "Use my location" (OS prompt; Android asks fine) |
| Blocked / services off | Same card, "Location is off for Fart Map." + "Open settings" |
| Fix timed out | "Can't find you right now." + "Try again" |
| Approximate fix | Thumbnail + "Roughly here" + "Turn on precise" (settings); log allowed |
| Resolved | Thumbnail + "Right here" + "Adjust" |
| Adjusting | Sheet as a bar; map with centre pin, 500 m circle; "Use this spot" / "Cancel" |
| Restored draft | Note at the top: "Picked up where you left off." · "Discard" |
| Cooldown | Button dimmed: "Reloading the cannon… 42s" |
| Banned word | Underlined word, error line, button disabled |
| Offline | Allowed; small line above the button: "Offline: it'll post when you're back." |
| Failed | Inline card "That one didn't make it out." + "Try again"; fields kept, draft saved |
| Catalog not loaded | Starter avatars and sounds (bundled), no locked items yet |

## Data and backend
- Reads: location provider, cosmetic catalog + owned ids, `app_config/banned_terms` (cached; bundled fallback), last-used visibility and age band, draft (DataStore), last log time (local, for the cooldown).
- Writes: one batch through `FartRepository.createFart` (fart + `private/location` + `log_guard`), unchanged from chunk 2. Draft, last-used visibility and last log time locally.
- Server enforces: 60 s throttle, no future time beyond 10 min, cosmetics, PUBLIC 18+, banned-term re-check. A server rejection reaches `PendingWriteMonitor` as today.

## Monetization and safety
- Locked avatars and sounds visible with a lock; the tap opens the unlock sheet (Buy is a placeholder until `store`). Logging itself is always free.
- Visibility rules as above; PUBLIC never offered to 13–17 or unknown band.
- Banned-term check client-side for UX; the server is authoritative.

## Analytics
- `log_started` `entry` = `fab` | `map_empty` | `feed_empty`.
- `location_permission_result`, `log_submitted` (existing params), `log_abandoned` (`step_reached`).
- New: `log_throttled` (no params), `story_blocked` (no params; never the term or text), `marker_appeared` is chunk 5.

## Existing code
- Kept: `LogFartViewModel` logic (draft autosave, location states, validation, visibility default), `LogFartDraft`, `DraftAutosave`, `validateNewFart`, `CosmeticUnlockSheet` + `UnlockSheetViewModel`, `SoundPlayer`, `FirestoreFartRepository`.
- Rebuilt: `LogFartScreen` and its cards as a sheet hosted on the Map tab (no `LogFartRoute` push), the adjust mode on the Map's own map, the When chips, the story check, the cooldown.
- Removed: Voice row and info sheet, the "Play sounds on tap" switch, the full-screen pin picker, the keep/discard dialog, the manual-pin fallback.

## Out of scope
- The "All" picker sheet (chunk 4), the confirmation card and post-log prompts (chunk 5).
- Buying from the unlock sheet (`store`).

## Build notes
- Android adds `ACCESS_FINE_LOCATION` (manifest + the in-context ask); map centring keeps coarse (ADR-0032).
- The sheet must share the Map tab's map for adjust mode; the 500 m clamp lives in the platform map implementations.
- Copy is a proposal; final strings go through the string catalogs.
- "All ›" on the avatar and sound rows is not drawn until chunk 4 ships the picker sheet (a link with nowhere to go would be a dead end).
- `log_throttled` fires once per open, when the countdown shows; `story_blocked` once per open, the first time the story blocks.
- The banned-term matcher is a Kotlin port of `backend/functions/src/lib/bannedTerms.ts` (`core/domain/moderation`); both sides run the shared vectors in `backend/moderation/banned-terms-vectors.json`. Folding is per code point so the underline maps back to the typed text (tiny divergence: final sigma, letters outside the BMP).
- The sheet is an M3 bottom sheet over the Map tab; "Let It Rip" stays fixed at the bottom while the sheet is dragged (the mockup's dock follows the sheet below the peek).
- Approximate fix: the card offers "Turn on precise" (Android asks for fine once, then opens Settings; iOS opens Settings). "Adjust" shows once the fix is precise.
