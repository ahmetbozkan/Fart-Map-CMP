# View and react

| | |
|---|---|
| ID | `fart-detail` |
| Kind | Journey |
| Size | M |
| Wave | 3 |
| Depends on | `explore-map` |
| Unlocks | `push-ios`, `share-fart`, `my-profile`, `feed` |
| Launch bar | Core loop, no dead ends; Monetization and safety live |
| Status | Owner test |

## Goal
Full fart detail screen opened from the preview sheet: author, avatar, flavor, intensity, story, sound playback, reactions with counts, supporter badge slot, report sheet, delete own.

Done when: The owner opens a fart from the map on Android and iOS, reacts, plays its sound and reports it, and the author gets the reaction push on Android.

## Journey
opens a fart from the preview sheet → reads author, avatar, flavor, intensity, story → plays its sound → reacts → (author gets a push) → reports or deletes own

## Screens
- Fart detail screen (with supporter-badge slot)
- Report sheet

## Chunks

Flow map: [`mockups/flow.html`](mockups/flow.html).

| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing | frame | S | Done |
| 2 | Backend: reaction push batching per fart, `is_supporter` on the public profile (server-only), rules + tests | backend | M | Done (#86) |
| 3 | Screen: full-height fart detail ([screen file](screens/fart-detail.md)) | screen | M | Done (#87) |
| 4 | Screen: report sheet ([screen file](screens/report-sheet.md)) | screen | S | Done (#88) |
| 5 | Journey close ([test plan](test-plan.md)) | close | — | In review |

## Journey decisions
Agreed with the owner on 2026-12-13.

1. **Detail is the sheet at full height** (explore-map decision 1). No separate route; push and `fartmap://fart/{id}` links keep landing on the Map tab's sheet. Back: report sheet → full → half → closed.
2. **Reactions:** the 5 emoji approved in explore-map chunk 6 (😵 Dead · 🤢 Toxic · 🪦 RIP · 👃 Smelled it · 👑 Legend); one per user, the same tap removes it, another replaces it. This settles "today's set vs the mockup's 4".
3. **Authors may react to their own fart.** It counts on the fart, not in their stats, and sends no push (the server already skips self).
4. **Reaction push is batched per fart** (owner to-do #62): the first reaction pushes at once; later ones within 1 h fold into one "+N more" push for that fart. The backend chunk picks the mechanism. Android only here; iOS in `push-ios`.
5. **Supporter badge:** a server-only `is_supporter` field on the public profile, with rules and tests, built in chunk 2. The detail shows the badge beside the author when it is true. The `store` epic sets it from the entitlement.
6. **Location text:** the same coarse "approximate area" line for everyone, the author included. Never precise on the detail (screenshot-safe); the author's own map pin already sits at the precise point.
7. **Paid sounds play for everyone.** Full height names the sound with a quiet tap-through to the Store tab (today's Wardrobe until `store`). No popup, no lock icon, no prompt.
8. **Delete:** keep the confirm dialog and the soft delete. Final, no undo; the sheet closes and the marker leaves at once.
9. **Hidden own fart:** the author sees a calm banner ("Hidden after reports. Only you can see this."); delete still works. `settings-safety` adds the appeal path. `MapFart` gains the hidden flag for this.
10. **Report and block** stay in ⋯ on others' farts. The report sheet is rebuilt in chunk 4; block direction stays parked (`settings-safety` / `other-profiles`).
11. **Analytics:** add `reaction_given` / `reaction_removed` (type, is_own_fart, as Observability.md specifies), `sound_played` and `fart_expanded`. Kept: `marker_opened`, `notification_opened`, `report_submitted`, `block_applied`, `fart_deleted`.
12. **Kept vs rebuilt:** kept: `FartSheetHost` (two heights), `ReactionsViewModel`, `FartSafetyViewModel`, `FartAuthorViewModel`, `OwnFartDeleter`, `SoundPlayer`, deep-link routing, the delete and block dialogs. Rebuilt: the full-height content and the report sheet.

### Backend decisions (chunk 2, agreed 2026-12-13)
13. **Batching is a quiet live update.** A reaction that opens a fart's window buzzes as today. Every later counted reaction on that fart within 1 h of the buzz silently replaces the tray notification: the newest reaction's title, body "+N more" in the product voice. No delay and no scheduler. Android: a new low-importance `reactions_quiet` channel (the app creates it), same tag as today, so it replaces in place. iOS: same collapse id, no sound, `interruption-level: passive` (wired fully in `push-ios`). After the hour, the next reaction buzzes and opens a new window.
14. **Window state is server-only:** `reaction_push_windows/{fartId}` (`opened_at`, `extra_count`, `expire_at` with a Firestore TTL like `function_runs`); rules deny all client access. What counts toward N is what pushes today: not self, not blocked, not hidden or removed, once per reactor per fart (`runOnce`). A failed buzz send rolls the window back and retries as today; a failed quiet update is logged, not retried (the next update carries the right number).
15. **`is_supporter`** is an optional Boolean on the public profile `users/{uid}` (absent = false). Only the Admin SDK writes it: it is outside the client create and update allowlists. The client maps it into the public profile model. The `store` epic sets it from the entitlement; until then it is set by hand in the console for testing.

## Launch bar check (close, 2026-12-14)
- **Core loop, no dead ends:** this epic's part is met: open → full detail → react → the author gets the push (Android, batched) → tapping it returns to the fart. No placeholder in the detail itself. Still open elsewhere: the iOS push (`push-ios`), and the Store tag lands on today's Wardrobe until `store`.
- **Monetization and safety live:** this epic's part is met: report (rebuilt) and block on every fart sheet (map and Feed), reporter identity never shown, auto-hide at 3 reporters with the author's banner, the supporter badge slot driven by a server-only flag. Still open elsewhere: the subscription that sets the flag (`store`), moderation tooling and appeals (`settings-safety`).

## Builds on
- `reactions` + `onReactionWritten` counters, `onReactionCreated` push (Android), `moderation_reports` + `onReportCreated`, `SoundPlayer`

## Out of scope
- Share button's card (`share-fart`)
- Author tap → profile (`other-profiles`)
- Comments (post-launch)
- iOS push (`push-ios`)

## Rules that apply
- Report + block on every social surface
- Reporter identity never public
- Auto-hide at 3 reporters

## Decisions from the breakdown
- Full detail screen in the MVP (decision 5)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the chunk sessions
- None open. The area line (distance + blur joke) was decided in chunk 3, the report reason copy in chunk 4.
