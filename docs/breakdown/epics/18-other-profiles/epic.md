# Other people

| | |
|---|---|
| ID | `other-profiles` |
| Kind | Journey |
| Size | M |
| Wave | 5 |
| Depends on | `my-profile`, `follow-graph` |
| Unlocks | `launch-readiness` |
| Launch bar | Core loop, no dead ends |
| Status | Not started |

## Goal
Someone else's profile (reached from detail and feed authors) with follow/unfollow, their visible farts and stats, followers/following lists, block and report from the profile. Extends the profile screen from my-profile.

Done when: The owner opens another user's profile on Android and iOS, follows them, sees them on the Friends map tab, and the other user gets the follow push.

## Journey
taps an author on detail or feed → their profile → follows → sees them on the Friends map tab → (they get a push) → opens followers/following → can block or report

## Screens
- Someone's profile (extends the my-profile screen)
- Followers / following list

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | Screen: someone's profile + follow | screen | Not started |
| 3 | Screen: followers/following | screen | Not started |
| 4 | Journey close | close | Not started |

## Builds on
- `follow-graph`, my-profile screen, `blocks`, report flow

## Out of scope
- Verified badges (post-launch)

## Rules that apply
- Following list private by default
- Minors not in discovery
- Block + report available

## Decisions from the breakdown
- Follow + others' profiles in the MVP (decision 5)
- Profile screen built once in `my-profile`, extended here (gate 2, call 3)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- What others see of a 13–17 user's profile
- Private following list vs showing followers/following lists
- Block both ways vs blocker-only
