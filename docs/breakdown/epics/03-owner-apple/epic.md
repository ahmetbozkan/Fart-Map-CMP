# Apple account setup

| | |
|---|---|
| ID | `owner-apple` |
| Kind | Owner |
| Size | S |
| Wave | 1 |
| Depends on | none |
| Unlocks | `first-run`, `push-ios` |
| Launch bar | Core loop, no dead ends; Store-safe, stable, voiced |
| Status | Not started |

## Goal
Owner console work: Sign in with Apple capability and service config in Firebase, APNs key uploaded to Firebase, bundle ids and capabilities for dev and prod.

Done when: Sign in with Apple and APNs are configured for dev and prod and the instructions in OwnerTodo are ticked.

## Journey
n/a

## Screens
- Sign in with Apple capability + Firebase Apple provider for dev and prod
- APNs auth key uploaded to Firebase for dev and prod
- Steps written into `planning/OwnerTodo.md` with instructions

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Write the console steps | docs | Not started |
| 2 | Owner does them and ticks | owner | Not started |

## Builds on
- Existing Firebase projects (dev/prod) and the iOS app ids

## Out of scope
- Code for Apple sign-in (`first-run`) and iOS push (`push-ios`)

## Rules that apply
- No secrets in git; configs are injected

## Decisions from the breakdown
- Sign in with Apple ships at launch (App Store 4.8, because Google sign-in is offered)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Is the Apple Developer Program membership active on the owner's account?
