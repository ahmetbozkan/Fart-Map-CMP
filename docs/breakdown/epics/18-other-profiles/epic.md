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
- Private following list vs showing followers/following lists: settled by `follow-graph` decision 6
- Block both ways vs blocker-only: settled, mutual in effect (`follow-graph` decision 4, ADR-0034)
- How the Follow button knows the target's age band (from follow-graph chunk 4). A user's band is owner-only, so the client can't tell "Follow" from "Request", or hide the button for an adult viewing a teen, before trying. Today `FollowRepository.follow` tries an instant follow and, for a 13–17 viewer, falls back to a request; an adult following a teen gets `PermissionDenied`, the same as across a block. Hiding the button up front needs a server-provided signal, which tells adults which profiles are teens. Decide which matters more.

## From follow-graph framing (2026-12-15)
- This epic also builds: your own Followers / Following lists (Remove follower, Unfollow) and the teen request inbox (Approve / Decline) on top of Followers.
- The Follow button follows the model in ADR-0034: instant for an 18+ target, "Request" for a teen viewing a teen, and no button when an adult views a teen. A declined request still shows "Requested" for 7 days.
- Push taps reach `DeepLinkInbox.social` (a `SocialLink`: `User(uid)` or `Followers`); this epic consumes it.
- Push taps land here: new follower / request accepted → that person's profile; teen request → Followers with requests; an anonymous new follower → Followers.
- Teen fans of an adult are anonymous (follow-graph decision 14): the adult's Followers query adds `from_minor == false`, and the gap between `follower_count` and the listed followers shows as "+N young fans" with no names or links. A teen sees their own followers normally.
