# Welcome and sign-in

| | |
|---|---|
| Epic / chunk | `first-run` / 3 |
| Size | M |
| Mockup | `mockups/welcome.html` (approved 2026-12-26) |
| Status | In review |

## Purpose
The first thing anyone sees: what the app is, and one tap to get going. Shown whenever nobody is signed in. Start or a new Google account → birth year; a returning Google account → map.

## Decisions
Agreed with the owner on 2026-12-26.

1. **Picture:** a drawn, dark map with a few gas-cloud pins that puff softly. No network, no location, not the real map. A placeholder until the mascot art exists. It holds still when the phone reduces motion, and screen readers skip it.
2. **Buttons:** one big "Start farting" with "No account needed." below it, then "Been here before?" and one full-width outlined button per provider.
3. **Problems** show in a line above the buttons and stay until the next try; the same buttons are the retry. No dialog, no vanishing message.
4. **Privacy line:** "Your exact spot stays private." under the tagline.
5. **While working,** the tapped button shows a spinner and nothing else can be tapped.
6. **Closing the provider's window** says nothing.
7. **Small phone or large text:** the picture shrinks first, then the page scrolls. No button is ever cut off.
8. **After deleting an account,** "Account deleted. The air is clear." stays a short vanishing message.
9. **Apple** is in the mockup only. Its button is built in chunk 6, on iPhone, equal to Google's.
10. **No Terms line here;** it sits on the birth-year page (journey decision 2). No new analytics.

## States
| State | What the user sees |
|---|---|
| Android / iPhone until chunk 6 | Picture, title, tagline, privacy line, Start, Google |
| iPhone after chunk 6 | The same plus Apple |
| Starting as a guest | Spinner in Start, the rest dimmed |
| Signing in | Spinner in that provider's button, the rest dimmed |
| Offline | "No connection. Even farts need air." |
| Anything else failed | "That fizzled out. Try again." |
| Account just deleted | Vanishing message |
| Small phone, large text | Smaller picture, page scrolls |

## Data and backend
None. `AuthViewModel` stays, except that a failure becomes state (the line) instead of an event. The unconfirmed-sign-out wipe still runs before every sign-in.

Android's Google sheet shows its own "no network" page. When it then fails while the phone is offline, the line says so too (`NetworkStatus`).

## Out of scope
The final art, sound, a tablet or landscape layout.
