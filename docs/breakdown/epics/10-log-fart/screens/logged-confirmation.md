# Logged confirmation and post-log prompts

| | |
|---|---|
| Epic / chunk | `log-fart` / 5 |
| Size | M |
| Mockup | `mockups/logged-confirmation.html` (approved 2026-12-14) |
| Status | In review |

## Purpose
The moment after "Let It Rip": the log sheet hands the new fart to the Map tab → the marker drops and a card celebrates it → at most one follow-up question → back to the map (or "View" opens the fart's sheet).

## Decisions
Agreed with the owner on 2026-12-14. Journey decisions 8 and 9 in `epic.md` and log-sheet decision 11 apply.

1. **Drop:** the sheet slides away, the camera flies to the fart's public (fuzzed) point, the chosen avatar marker drops in with a puff and a light haptic on landing. Replaces today's snackbar.
2. **Card:** a small card above the tab bar with a voice line and "View" (opens the fart's sheet, closes the card). It fades after ~5 s, or at once on any map touch or swipe-down.
3. **Voice line:** "Logged. The world felt it." on the user's first log; after that a random line from a pool of ~8, never the same line twice in a row.
4. **Offline:** the same drop with the marker half-transparent ("posting"); the card reads "Queued. It'll post when you're back online." and keeps "View".
5. **Server rejects it later** (e.g. an offline log hitting the 60 s throttle): the last log is kept locally until the server confirms it; on rejection it becomes the log-sheet draft again (location never stored, so the sheet re-finds it), the marker disappears, and a snackbar says "Didn't make it out. It's back in your log sheet." with "Open" (opens the log sheet). The next log replaces the copy; a newer draft is never overwritten.
6. **Questions after a log: at most one per log, each asked once ever.** Order: notification question ("Want to know when someone reacts?"), then the guest link question ("Keep this one forever? Link Google"), then the starter pack (added by `store`). Each log takes the first one still due **and** askable now; one that can't be asked (notifications already allowed or blocked; signed in; offline log for the link question) is skipped, and the next one due takes the slot.
7. **The question grows out of the card** about 1.5 s after it appears: the voice line and "View" stay at the top, the question and its two buttons appear below. It does not fade; "Not now", swipe-down or a map tap close it (counted as "Not now"). A question counts as asked once it shows.
8. **Notification question:** "Ping me" opens the system permission popup; "Not now" closes. **Link question:** "Link Google" starts today's linking flow; the result shows as today's snackbar.

## States
| State | What the user sees |
|---|---|
| Logged (online) | Marker drops; card: voice line · View; fades after ~5 s |
| Logged, first time | Card line is "Logged. The world felt it." (then the notification question grows out of it, if askable) |
| Queued offline | Half-transparent marker drops; card: "Queued. It'll post when you're back online." · View |
| Notification question | Card expanded: line · View, then "Want to know when someone reacts?" / "We'll nudge you when someone reacts. No spam." · Ping me · Not now |
| Link question (guest) | Card expanded: line · View, then "Keep this one forever?" / "Link Google and your farts survive a lost or new phone." · Link Google · Not now |
| Linking | Buttons disabled, spinner on "Link Google"; result as a snackbar; card closes |
| Rejected later | Marker gone; snackbar "Didn't make it out. It's back in your log sheet." · Open |
| Reduced motion | No drop or puff: the marker fades in; camera moves without the fly animation |

## Data and backend
- Reads: the `LoggedFart` hand-off (gains the avatar id), the map's farts listener (the new marker comes from the local cache with pending writes), notification permission status, session (guest or not), the prompt markers, first-log flag.
- Writes (local only): `notification_permission_prompted` (device), `account_link_nudge_shown_at` (user), a "first log done" flag for the line choice, the pending-log copy for decision 5.
- No server change. `PendingWriteMonitor` rejections already arrive in the shell.

## Monetization and safety
- No monetization surface in this chunk; the starter pack slot is reserved for `store` (once, dismissible, no countdown; ADR-0024).
- The marker and camera use only the public fuzzed point; precise coordinates never leave the owner-only doc.
- Questions are opt-in, once each, always with "Not now"; never at launch.

## Analytics
- New `marker_appeared` with `delay_bucket` (time from Let It Rip to the marker showing: `<1s`, `1-3s`, `3-10s`, `>10s`) and `offline` (bool). No ids, no coordinates.
- Kept: `notification_permission_prompted` / `notification_permission_result`, `account_link_prompted`, `account_linked`.

## Existing code
- Kept: `MainShellViewModel` prompt logic (re-ordered per decision 6, the consent dialog still goes first), `NotificationPermissionProvider`, `NotificationPromptMarker`, `SessionRepository.linkGoogle`, `MapViewModel.onFocusLogged` (camera move and the temporary switch to "Mine" when the filter would hide the fart), `LocationFuzzer`, `PendingWriteMonitor`.
- Rebuilt: the post-log snackbar and the link / notification dialogs become the confirmation card; the marker drop animation is new on both map hosts.

## Out of scope
- Share on the card (`share-fart`).
- Starter pack offer (`store`).
- "Link Apple" in the link question: added when Apple linking exists.

## Build notes
- Copy is a proposal; final strings go through the string catalogs. The ~8-line pool is written in the build in the product voice.
- The drop plays when the logged fart's id first appears in the map's marker list (the cache emits it right after the write); if it hasn't appeared within ~3 s, the card still shows.
- The telemetry consent dialog, if undecided, still goes first; then no question shows on that log.
- A new 💨 tap or opening another sheet closes the card.
- Screen readers: the card is announced as a polite live region (also when the question grows in); the question title is a heading.

### As built (log-fart chunk 5 build)
- The drop is a Compose overlay at the map's centre over the native map (the camera rests on the point), so Android and iOS share it; the real marker is left out until the overlay lands. It plays once the camera rests on the fart and its marker is drawn singly; within 5 s or not at all.
- The card takes the map's bottom slot (over the carousel and notices) above 💨. It closes on a map or marker tap, "Not now", swipe-down, View, or 💨; pans don't close it (a plain card fades anyway).
- The card's detail line is flavor · who sees it (avatar names aren't in the shell yet).
- `fart.create` writes carry the fart id (`AppWriteScope.launchWrite(key)`), so a rejection finds its kept copy.
- `log_started.entry` gains `rejected`; `marker_opened.source` gains `logged_card`.
