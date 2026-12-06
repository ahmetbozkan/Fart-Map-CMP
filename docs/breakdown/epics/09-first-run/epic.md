# First run

| | |
|---|---|
| ID | `first-run` |
| Kind | Journey |
| Size | M |
| Wave | 3 |
| Depends on | `explore-map`, `owner-apple` |
| Unlocks | `launch-readiness` |
| Launch bar | Core loop, no dead ends; Store-safe, stable, voiced |
| Status | Not started |

## Goal
Welcome and sign-in (Google, Apple, guest), age gate with the 13+ band, terms acceptance for UGC, landing on the map. Adds Sign in with Apple on both platforms.

Done when: A brand-new install on Android and iOS gets from launch to the map through each sign-in path, and under-13 is blocked.

## Journey
installs → welcome → picks Google / Apple / guest → age gate (13+, band only) → accepts terms → lands on the map

## Screens
- Welcome + sign-in (Google, Apple, guest)
- Age gate
- Terms acceptance (UGC)

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | Sign in with Apple on Android and iOS | shared | Not started |
| 3 | Screen: welcome + sign-in | screen | Not started |
| 4 | Screen: age gate + terms | screen | Not started |
| 5 | Journey close | close | Not started |

## Builds on
- Auth (anonymous + Google, guest linking), AgeGate band storage in `users/{uid}/private/account`, `syncAccountProviders`

## Out of scope
- Location primer (`explore-map`), notification primer (`log-fart`)

## Rules that apply
- Minimum age 13, band only, never a date of birth; under-13 blocked including guests
- Providers: Google, Apple, guest only
- UGC terms acceptance before posting

## Decisions from the breakdown
- 13+ with teen limits stays (decision 13)
- Sign in with Apple at launch (gate 1)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- How short can first run be? Guest-first with sign-in later?
- Sign in with Apple on Android: web flow or skip on Android?
- Where 'your exact spot stays private' copy goes
