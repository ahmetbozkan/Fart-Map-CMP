# Share preview (sheet) + Share entry points

| | |
|---|---|
| Epic / chunk | `share-fart` / 3 |
| Size | M |
| Mockup | `mockups/share-preview.html` (approved 2026-12-19) |
| Status | Building |

## Purpose
The step between tapping Share and the system share sheet: you see the exact card you're about to post, then [Share it] or [Save image]. Opened from your own fart's sheet or from the post-log card; closing it returns you to where you were (epic decisions 3–4).

## Decisions
Agreed with the owner on 2026-12-19.

1. **Share on your fart's sheet:** a tonal [Share] beside [Play sound] in the half-height preview, and in the full view's action area. Only when the fart is yours and not hidden (epic decisions 1–2). Others' farts never show it.
2. **Share on the post-log card:** [Share] beside [View]. Tapping it stops the card's auto-hide (its fade bar goes) and opens the preview over the map; when the preview closes, shared or not, the card goes too. Hidden while the card asks its question (`LoggedCardQuestion`).
3. **Preview:** a modal sheet over the current screen with the whole card scaled to fit, [Share it] (primary) and [Save image] (secondary). Back or swipe-down closes it.
4. **Drawing:** a card-shaped skeleton with a shimmer while the PNG renders (normally well under a second); both buttons disabled until it's ready. **Failure:** "The card got stage fright." with [Try again]; the buttons stay disabled.
5. **After sharing:** when the OS reports a target (`ShareSheet.completions`), the preview closes and a snackbar says a voice line ("Out in the wild. Godspeed."). Backing out of the OS sheet leaves the preview open. Android reports the picked app, not a finished post (share-card.md).
6. **Save image:** success → snackbar "Saved to your Photos" (iOS) / "Saved to your Gallery" (Android). Refused access → "Can't save without photo access." with [Open Settings], and Share keeps working. Other failure → "Couldn't save. Try again?" One save at a time (the button shows a spinner).
7. **Offline:** everything works; the card is drawn on the device and the store links are fixed text.
8. **No money, no prompts** anywhere in the flow (epic decision 12).

## States
| State | What the user sees |
|---|---|
| Drawing | Skeleton card with shimmer; [Share it] and [Save image] disabled |
| Ready | The card, both buttons enabled |
| Render failed | Voice error + [Try again]; buttons disabled |
| Sharing | OS share sheet on top; the preview waits behind it |
| Shared | Preview closes; snackbar over the screen underneath |
| Saving | [Save image] shows a spinner; [Share it] still enabled |
| Saved / save refused / save failed | Snackbar (refused carries [Open Settings]) |

## Data and backend
- Reads the fart's `FartDetailContent` (or the just-logged fart), your profile display name and your `UserStats`. No writes, no backend change (epic decision 11).

## Analytics (no ids, no location)
- `share_card_previewed(surface)` when the preview opens.
- `share_created(surface, target)` on a reported target; `target` from `ShareTarget`.
- `share_image_saved(surface)` on a successful save.
- `surface` = `detail | post_log`. Added to `Observability.md`.

## Accessibility
- The card image uses the card's description string (`share_card_description`). Buttons are 48 dp+. The snackbar is announced.

## Android vs iOS
- Android: chooser + MediaStore; [Open Settings] opens the app's details page. iOS: `UIActivityViewController` (popover-safe on iPad) + add-only Photos; [Open Settings] opens the app's Settings page. Same behavior otherwise.

## Existing code
- Kept: the card composable and `ShareSheet` (chunk 2), `FartSheetHost`, `LoggedCard`. New: the share preview ViewModel and sheet, `onShare` on `FartSheetActions`, a Share action on `LoggedCard`, an open-settings call on `ShareSheet`, the three analytics events.

## Out of scope
- Sharing others' farts, picking a format or theme, editing the card, direct Instagram/TikTok buttons.
