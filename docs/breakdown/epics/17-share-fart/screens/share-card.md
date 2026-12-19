# Share card (image)

| | |
|---|---|
| Epic / chunk | `share-fart` / 2 |
| Size | M |
| Mockup | `mockups/share-card.html` (approved 2026-12-19) |
| Status | Done (#119) |

## Purpose
The image that a share hands to the system share sheet. Chunk 3's preview sheet draws it scaled → [Share] or [Save image] → the OS takes it from there.

## Decisions
- One 9:16 card, a 360 × 640 dp layout drawn at 3× into a **1080 × 1920 PNG** in the app cache (epic decision 5).
- Order top to bottom: wordmark + day stamp, decorative map with your avatar marker (flavor ring and glow), intensity word, meter, flavor chip + percent, caption, "dropped by <name>", streak chip, footer.
- **Day stamp only** ("DEC 19"), in the device's time zone; never a time of day.
- **Map pattern:** made up, from a fixed set of shapes with a random rotation per render. Never derived from the fart's location.
- **Intensity word** uses the detail sheet's `IntensityWord` thresholds, in the flavor color, always one line (the type shrinks to fit).
- **Caption:** at most 4 lines, then "…"; with none, the voice line "No words. Just vibes." in muted italics.
- **Streak chip** at 2 days or more ("🔥 12-day streak"); hidden at 0 or 1. It comes from your own `UserStats` (`displayStreak(today)`).
- **Footer:** "Smell the map. Leave your mark." + "Fart Map · on the App Store & Google Play". No URL, no QR (ADR-0035).
- **Share text:** "Just dropped a <word> on Fart Map 💨 Get it:" + the App Store link + the Google Play link; the App Store link is left out while its id is unknown (`OwnerTodo.md`).
- **Save image:** Android 10+ writes to `Pictures/Fart Map` via MediaStore with no permission; Android 7–9 asks for storage access once, in context; iOS asks for add-only Photos access once. A refusal is a typed result; chunk 3 shows the message and Share keeps working.
- **Share completion:** the app learns which target you picked (Android: the chooser callback, on pick, so it can't tell a backed-out post; iOS: the activity type, on completion) for `share_created`, bucketed to `instagram | tiktok | snapchat | whatsapp | messages | other`. Cancelling sends nothing.

## States
| State | What the user sees |
|---|---|
| Full card | Every element, as in the mockup's first frame |
| No caption | The voice line in muted italics |
| Streak 0 or 1 | No streak chip; the layout closes up |
| Long caption / long name / 3-digit streak | 4-line clamp with "…"; name and chip fit |
| Rendering / failed | Owned by chunk 3's preview sheet (spinner, then error with retry) |

## Data and backend
- Reads the fart's `FartDetailContent` (flavor, intensity, caption, avatar, timestamp), your profile display name and your `UserStats`. No writes, no backend change.

## Monetization and safety
- Free; no prompts. Only your own non-hidden farts reach this card (epic decisions 1–2). Never carries location, time of day, fart id or links into the app.

## Analytics
- None fired in this chunk; the events ship with chunk 3 (`share_card_previewed`, `share_created`, `share_image_saved`). This chunk supplies the target bucket.

## Existing code
- Kept: `IntensityWord`, flavor colors and names (`Flavor.kt`), `Avatar`, `UserStats.displayStreak`. New: the card composable, image capture and PNG encode, and the `ShareSheet` platform capability (Android + iOS).

## Out of scope
- Square format, themes, animation or video, QR codes, place names.

## Build notes
- The emoji avatar is the stand-in until the avatar art lands; the card uses the same `Avatar` content as the sheet.
- Compose may not match the CSS glow exactly; the build uses the design system's `Glow` helpers.
