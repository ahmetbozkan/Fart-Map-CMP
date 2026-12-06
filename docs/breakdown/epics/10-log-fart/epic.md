# Log a fart

| | |
|---|---|
| ID | `log-fart` |
| Kind | Journey |
| Size | M |
| Wave | 3 |
| Depends on | `explore-map` |
| Unlocks | `store` |
| Launch bar | Core loop, no dead ends |
| Status | Not started |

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

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | Screen: log screen | screen | Not started |
| 3 | Screen: picker sheet | screen | Not started |
| 4 | Screen: confirmation + notification primer | screen | Not started |
| 5 | Journey close | close | Not started |

## Builds on
- LogFart ViewModel/domain (draft autosave, location states), `onFartCreated` projection + stats, cosmetic catalog

## Out of scope
- Voice recording and hashtags (post-launch, decision 3)
- Buying from the unlock sheet (`store`)

## Rules that apply
- Logging stays free
- Visibility default: adults PUBLIC, 13–17 FOLLOWERS, last-used wins
- Notification permission asked after the first log

## Decisions from the breakdown
- Today's logging set only (decision 3)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Keep both quick and detailed, or one adaptive flow?
- Daily log cap (Monetization.md vs Product.md conflict)
- Which locked-item behavior before `store` lands
