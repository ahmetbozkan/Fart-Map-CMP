# Push on iOS and push routing

| | |
|---|---|
| ID | `push-ios` |
| Kind | Foundation |
| Size | S |
| Wave | 4 |
| Depends on | `owner-apple`, `fart-detail` |
| Unlocks | `launch-readiness` |
| Launch bar | Core loop, no dead ends |
| Status | Not started |

## Goal
APNs token source on iOS, permission handling parity, and tap routing from any push (reaction, new follower) to the right screen on both platforms.

Done when: A reaction push arrives on iOS and Android, and tapping it opens that fart's detail screen.

## Journey
n/a

## Screens
- APNs push token source on iOS (replacing `UnsupportedPushTokenSource`)
- Notification permission parity
- Tap routing from reaction and follower pushes to detail/profile on both platforms

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | iOS token + permission | platform | Not started |
| 2 | Push routing on both platforms | shared | Not started |

## Builds on
- FCM on Android, `users/{uid}/devices`, `onDeviceWritten`, `lib/push.ts`

## Out of scope
- New push types (only reaction and follower at launch)

## Rules that apply
- No PII in push payloads or logs

## Decisions from the breakdown
- Reaction + new-follower pushes on both platforms; streak reminder post-launch (decision 9)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## From follow-graph chunk 4 (2026-12-16)
- Follow pushes (`new_follower`, `follow_request`, `follow_accepted`) carry `link` `fartmap://user/{uid}` or `fartmap://followers`. On iOS, a tap and a foreground `willPresent` must hand `link` + `notification_type` to `DeepLinkInbox.offerPush`; follow links land in `DeepLinkInbox.social`. Android has `follows` / `follows_quiet` channels; iOS collapses by `apns-collapse-id`.

## Open questions for the epic session
- Notification settings granularity (NOTIF-01 vs -02 open question)
- Follower push routes to a profile that `other-profiles` builds: settled, route to the real profile (`follow-graph` decision 5). Three follow push types: new follower, teen follow request, request accepted.
