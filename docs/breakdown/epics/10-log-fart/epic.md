# Log a fart

| | |
|---|---|
| ID | `log-fart` |
| Kind | Journey |
| Size | M |
| Wave | 3 |
| Depends on | `explore-map` |
| Unlocks | `store`, `add-friend` |
| Launch bar | Core loop, no dead ends |
| Status | Owner test |

## Goal
The log flow rebuilt from the map CTA: quick log and the detailed form (time, avatar/type, story, flavor, intensity, visibility), the avatar/sound picker sheet with locked items, the logged confirmation and the notification primer after the first log.

Done when: The owner logs a fart on Android and iOS from the map, sees it on the map with the chosen avatar, and gets the notification primer once.

## Journey
taps the log CTA on the map → quick log, or opens details (time, avatar/type, story, flavor, intensity, visibility) → picks an avatar/sound (locked items open the unlock sheet) → logs → confirmation → sees it on the map → notification primer after the first log

## Screens
- Log screen (quick + detailed)
- Avatar/sound picker sheet with locked items
- Logged confirmation
- Notification primer (first log only)

## Chunks

Flow map: [`mockups/flow.html`](mockups/flow.html).

| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing | frame | S | Done |
| 2 | Backend: 60 s spam throttle, server banned-term check (list editable without a release), future-time bound, rules + tests | backend | M | Done |
| 3 | Screen: log sheet ([screen file](screens/log-sheet.md)) | screen | L | Done |
| 4 | Screen: "All" avatar/sound picker sheet ([screen file](screens/picker-sheet.md)) | screen | S | Done |
| 5 | Screen: logged confirmation (marker drop + card) and post-log prompts ([screen file](screens/logged-confirmation.md)) | screen | M | Done |
| 6 | Journey close ([test plan](test-plan.md)) | close | — | In review |

## Journey decisions
Agreed with the owner on 2026-12-14.

1. **One log sheet over the map**, not a pushed screen. It opens partly expanded with every field reachable by scrolling and drags to full height. No "open full" step.
2. **Location: no fix, no log** (ADR-0032). The location thumbnail card stays in the sheet. No manual-pin fallback. The pin can be moved at most **500 m** from the fix, clamped in the picker on Android and iOS.
3. **Android asks fine location** on the log sheet (ADR-0032, replaces ADR-0026); map centring keeps coarse. **An approximate fix is allowed**: "Roughly here" plus a link to turn on precise.
4. **Permission is asked in the sheet**: the thumbnail card explains ("your exact spot stays private") with "Use my location"; Let It Rip is disabled until a fix. Blocked or services off: "Open settings". The fun fields can be filled meanwhile.
5. **Avatars and sounds:** an inline horizontal row each, locked items visible with a lock; "All" opens a picker sheet with the grid.
6. **Locked tap opens today's unlock sheet** unchanged (Buy shows "till opens soon" until `store`; ads arrive with `monetization-plumbing`). The selection does not change until the server-mirrored unlock arrives.
7. **No daily log cap; a spam throttle of one log per ~60 s**, enforced by rules, with a client message in the product voice (ADR-0033). Settles the `Product.md` vs `Monetization.md` conflict.
8. **Confirmation:** the sheet slides away, the camera flies to the public point, the avatar marker drops with a puff and a haptic, and a small card shows a voice line with "View" (opens the fart's sheet). `share-fart` adds Share to this card later. Replaces today's snackbar (the offline variant says it will post when back online).
9. **Post-log prompts: at most one per log, each once:** 1st log → notification primer; 2nd log → guest link nudge; a later log after `store` ships → starter pack. Never stacked on the same log. Reorders today's `MainShellViewModel` hand-off (link nudge first today). Amended by ADR-0036: once `add-friend` ships, the 2nd log offers "Add a friend" and the guest link nudge moves to the 3rd.
10. **Banned-term filter, client + server:** the sheet checks as you type and blocks Let It Rip ("Keep it funny, not foul."-style copy); `onFartCreated` re-checks and hides the fart if a match slips through. The term list lives server-side / Remote Config so it can grow without a release.
11. **The locked Voice row is removed** (voice is post-launch; no placeholder UI).
12. **Time:** defaults to sheet open; backdate up to 24 h; no future. The 24 h bound is client-side (an offline-queued log can reach the server late); rules reject future timestamps beyond a small clock skew.
13. **Dismiss with content keeps the draft silently** (swipe down or back). The next 💨 restores it with "Picked up where you left off." and a Discard link. No keep/discard dialog.
14. **Analytics:** `log_started.entry` reports the real source (`fab`, `map_empty`, `feed_empty`); add `marker_appeared` (time bucket), `log_throttled`, `story_blocked`. Kept: `location_permission_result`, `log_submitted`, `log_abandoned`, `cosmetic_sheet_shown`, `notification_permission_prompted` / `_result`, `account_link_prompted`.
15. **Kept vs rebuilt:** kept: `LogFartViewModel` logic (draft autosave, location states, validation, visibility default), `CosmeticUnlockSheet` + `UnlockSheetViewModel`, the offline queue and `PendingWriteMonitor`, `MainShellViewModel` prompt logic (reordered), `onFartCreated`. Rebuilt: all log UI (sheet, rows, picker grid, confirmation card, primer).

### Backend decisions (chunk 2, agreed 2026-12-14)
16. **Throttle mechanism:** the fart-creating batch also writes `users/{uid}/private/log_guard` (`last_fart_at` = request time, `last_fart_id` = the new fart, so one batch can't carry two farts). Rules reject the fart unless that stamp was absent or at least 60 s old before the batch, and require it be stamped in the same batch. Server time, so an offline-queued log is checked on arrival. The doc is owner-readable; it only ever throttles its own author.
17. **Future bound:** rules reject `timestamp_epoch_ms` more than 10 min ahead of the server clock. The 24 h past bound stays client-only (decision 12).
18. **Banned terms:** English list in `backend/moderation/banned-terms.json` (slurs, explicit sexual terms, threats and self-harm; mild swearing allowed), written from scratch and reviewed by the owner in the PR. A seed script copies it to `app_config/banned_terms` (signed-in read, server-only write) so the app checks as you type (chunk 3). Matching: whole words and phrases, case-insensitive, normalising leetspeak, accents and stretched letters.
19. **Server check on create and on any story change:** a match sets `is_hidden: true` and server-only `hidden_reason: 'BANNED_TERM'`, and files a system moderation report (`system_banned_term_{fartId}`) for human review. A system report does not count toward the 3-reporter auto-hide. **PRIVATE farts are skipped** (owner, 2026-12-14: nobody else sees them, and a report would show private text to moderators); the check runs when a fart is created or switched to Followers/Public. Account deletion also removes `log_guard`.

Entry points stay: the 💨 tab button and the map/Feed empty-state CTAs. Visibility follows the launch rule (adults PUBLIC, 13–17 FOLLOWERS, last-used wins; PUBLIC adults-only in rules).

## Launch bar check (close, 2026-12-14)
- **Core loop, no dead ends:** this epic's part is met: from 💨, the map's or the Feed's empty state → the log sheet → the fart on the map with the chosen avatar → the notification question once → View opens it. Every sheet state (locating, blocked, approximate, cooldown, banned word, offline, failed, restored draft) has its own UI, back never strands the user, and a refused log comes back as the draft. No placeholder in the journey. Still open elsewhere: Buy on the unlock sheet (`store`), Share on the card (`share-fart`), the starter-pack question (`store`).
- **Rules that apply:** logging stays free; location is asked in context, foreground only, precise point owner-only (the card and the drop use the fuzzed point); banned-term filter as you type and on the server; visibility default adults PUBLIC, 13–17 FOLLOWERS, last-used wins; notification permission asked after the first log. All met.
- **Known edges (accepted):** tapping **Open** on a refused log while the sheet is already open keeps the open sheet (the copy only restores when there's no draft); `marker_appeared` counts only drops that play (documented in Observability.md).

Device test plan: [`test-plan.md`](test-plan.md).

## Builds on
- LogFart ViewModel/domain (draft autosave, location states), `onFartCreated` projection + stats, cosmetic catalog

## Out of scope
- Voice recording and hashtags (post-launch, decision 3)
- Buying from the unlock sheet (`store`)

## Rules that apply
- Logging stays free
- Location foreground-only, asked in context; precise point owner-only
- UGC banned-term filter (store policy)
- Visibility default: adults PUBLIC, 13–17 FOLLOWERS, last-used wins
- Notification permission asked after the first log

## Decisions from the breakdown
- Today's logging set only (decision 3)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the chunk sessions
- ADR-0032 and ADR-0033 accepted by the owner on 2026-12-14.
- Screen-level: primer copy and timing after the marker drop (chunk 5), throttle and filter copy (chunk 3).
