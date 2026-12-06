# Settings and safety

| | |
|---|---|
| ID | `settings-safety` |
| Kind | Journey |
| Size | M |
| Wave | 5 |
| Depends on | `my-profile`, `monetization-plumbing` |
| Unlocks | `launch-readiness` |
| Launch bar | Monetization and safety live; Store-safe, stable, voiced |
| Status | Not started |

## Goal
Settings rebuilt: account and sign-out, blocked people, account deletion (+ web URL), restore purchases, consent toggles, notification settings, legal links and contact.

Done when: The owner manages blocks, restores purchases, changes consent and deletes a test account on Android and iOS.

## Journey
Profile → Settings → manages account, blocks, consent, notifications → restores purchases → reads legal → can delete account

## Screens
- Settings
- Blocked people
- Account deletion flow
- Legal + contact

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | Screen: settings + restore purchases | screen | Not started |
| 3 | Screen: blocked people | screen | Not started |
| 4 | Screen: deletion + legal | screen | Not started |
| 5 | Journey close | close | Not started |

## Builds on
- SettingsScreen, BlockedPeopleScreen, `deleteAccount` + deferred sweep, consent gate, `monetization-plumbing` restore

## Out of scope
- Privacy zones (post-launch, decision 10)

## Rules that apply
- In-app deletion + web URL for Google Play
- Analytics opt-in; ads consent separate
- Sign-out of a guest session needs confirmation

## Decisions from the breakdown
- Safety = existing report, block, visibility, fuzzing (decision 10)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Data export at launch? (ContentSafety vs PRIV-03 conflict)
- Appeal path and moderated-content retention
- Notification settings granularity
