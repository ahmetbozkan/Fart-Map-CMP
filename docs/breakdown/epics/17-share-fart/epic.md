# Share a fart

| | |
|---|---|
| ID | `share-fart` |
| Kind | Journey |
| Size | M |
| Wave | 4 |
| Depends on | `fart-detail` |
| Unlocks | `launch-readiness` |
| Launch bar | Share card |
| Status | Not started |

## Goal
Branded share card rendered from a fart (avatar, flavor, intensity, the user's streak, app link) as an image on both platforms, handed to the system share sheet for Stories/TikTok.

Done when: The owner shares a fart from its detail screen to Instagram Stories and TikTok on Android and iOS, and the card links back to the store.

## Journey
on a fart's detail → taps Share → sees the branded card preview → picks Stories / TikTok / other → posts; the card links back to the app

## Screens
- Share card render (image)
- Share preview + system share sheet hand-off

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | Card render to image on Android and iOS | platform | Not started |
| 3 | Screen: share preview + share sheet | screen | Not started |
| 4 | Journey close | close | Not started |

## Builds on
- Detail screen (`fart-detail`), cosmetic avatars

## Out of scope
- Invite deep link / landing page (post-launch)
- Premium card themes (post-launch)

## Rules that apply
- Card never carries precise location
- Voice in the card copy

## Decisions from the breakdown
- Share card is a launch-bar item (decision 2)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- What's on the card: streak, flavor, map snippet?
- Link target: store link or a web page?
- Video/animated card later?
- Share own farts only, or anyone's public fart?
