# Edit profile

| | |
|---|---|
| Epic / chunk | `my-profile` / 4 |
| Size | M (was S: the name check, rename limit and notice need backend work) |
| Mockup | `mockups/edit-profile.html` (Mockup approved 2026-12-15) |
| Status | In review |

## Purpose
Profile → "Edit profile" → change the display name and avatar in one sheet → Save → back on Profile with the new identity.

## Decisions
Agreed with the owner on 2026-12-15. Journey decisions 8–9 and 13 in `epic.md` apply.

1. **One sheet over Profile**, opened by "Edit profile": a name field, then the avatar grid (today's picker options inline), Save and close. It replaces the avatar picker sheet on Profile.
2. **Name:** trimmed, 3–24 characters, letters, numbers, spaces and emoji, no line breaks. A 🎲 button fills a fresh generated name ("Zesty Tuba 12"). A live counter and inline errors: too short, too long, or a banned term (the app checks the same banned list the server uses).
3. **Avatar:** tap an owned or free one to select it (ON marks the current one). A locked one opens the unlock sheet (no ad option from Profile); once unlocked it becomes the selection.
4. **Nothing changes until Save.** Closing with changes asks "Discard?". Save is disabled when nothing changed or the name is invalid.
5. **Online only.** Offline, a short note shows and Save is disabled. Save waits for the server (spinner), then the sheet closes with a short snackbar; a failure keeps the sheet open with a retry message.
6. **Rename limit: 3 a day**, enforced by the rules. Hitting it shows a clear "try again tomorrow" message on the name field; the avatar can still be changed.
7. **Server name check:** a trigger checks every name change against the banned list. A match swaps in a generated name, logs it (no name in the log), and sets a one-time notice on the owner-only account doc. The next Profile visit shows it once ("That name didn't pass our filter, so we picked a new one. Edit it any time.").
8. **Analytics:** `profile_edited(field = name | avatar)`, one event per changed field after a successful save. No names in params.

## States
| State | What shows |
|---|---|
| Default | Current name and avatar selected; Save disabled |
| Editing | Counter; Save enabled when valid and changed |
| Invalid name | Inline error under the field (too short / too long / not allowed); Save disabled |
| Rename limit hit | Field message "3 renames a day. Try again tomorrow."; Save works for an avatar-only change |
| Saving | Spinner on Save, inputs disabled |
| Save failed | Sheet stays open, error line with Retry |
| Offline | Note at the top, Save disabled |
| Discard? | Confirm dialog when closing with changes |
| Avatars loading | Placeholder tiles |

## Data and backend
- `users/{uid}`: `display_name` (rules tighten to 3–24, no line breaks), `avatar_id`; a rename stamps a per-day counter the rules check (max 3 a day).
- New trigger on `users/{uid}` updates: banned-term check on `display_name`; on a match writes a generated name and `users/{uid}/private/account.name_reset_notice = true`.
- The app clears the notice after showing it (owner-only field, client may only set it to false).

## Monetization and safety
- Locked avatars stay visible; a tap opens the server-verified unlock sheet. No ad option, no price nudges here.
- Names are public: the server is the gate (decision 7); the app check is UX only.

## Analytics
| Event | When | Params |
|---|---|---|
| `profile_edited` | Save succeeded | `field`: `name` \| `avatar` (one event per changed field) |

## Existing code
Kept: `ProfileViewModel` avatar logic and options, `ProfileRepository.updateAvatar`, the unlock sheet, `DisplayNameGenerator`, `BannedTermMatcher`. Rebuilt: the sheet UI (replaces `AvatarPickerSheet`).

## Out of scope
Bio, @handle, signature style (post-launch).

## Build notes
- Rename limit: a separate owner-only `users/{uid}/private/rename_guard` (`day` = UTC day index, `count`), stamped in the same batch as the rename (DataContracts §3.1.3). Not the profile doc (public) or the account doc (server-managed).
- Names also refuse hidden characters (control, zero-width, line/paragraph separators, bidi overrides) in the app and the rules; the app shows them as the "one line of plain text" error.
- When the guard shows no renames left while the sheet is open, the typed name reverts so an avatar-only change can still save; the name field shows the limit.
- A refused save is shown as the limit only when the guard says 0 renames left; otherwise it's the generic retry message (it may be a skewed clock or the avatar).
- A save that times out stays queued in the Firestore cache and may still apply later; a retry stamps the next guard count, so the two apply in order.
- The server never creates a partial `private/account` doc: without one, a banned name is still reset, just without the notice.
- Compose: the sheet holds back a swipe-down while there are changes or a save runs, and routes it to "Discard?".
