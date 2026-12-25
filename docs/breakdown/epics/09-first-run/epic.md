# First run

| | |
|---|---|
| ID | `first-run` |
| Kind | Journey |
| Size | M |
| Wave | 3 |
| Depends on | `explore-map`; `owner-apple` for chunk 6 only |
| Unlocks | `launch-readiness` |
| Launch bar | Core loop, no dead ends; Store-safe, stable, voiced |
| Status | Building |

## Goal
Welcome and sign-in (Google, Apple, guest), age gate with the 13+ band, terms acceptance for UGC, landing on the map. Adds Sign in with Apple on iPhone.

Done when: A brand-new install on Android and iOS gets from launch to the map through each sign-in path it offers (Apple on iPhone only), and under-13 is blocked.

## Journey
installs → welcome → Start as a guest, or Google / Apple (iPhone) → birth year with the Terms line → map → one hint at the log button → later, the stats question. Flow map: `mockups/flow.html`.

## Screens
- Welcome + sign-in
- Birth year with Terms acceptance, the under-13 confirmation and the blocked page
- Map: log-button hint and the stats question (extends the map)

## Chunks
Framed 2026-12-25.

| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing | frame | S | Done |
| 2 | Terms acceptance: version and time on the private account, rules and tests; account creation can carry it | backend + shared | S | In review |
| 3 | Screen: welcome + sign-in | screen | M | Not started |
| 4 | Screen: birth year + Terms line, under-13 confirmation, blocked page. Sends `CURRENT_TERMS_VERSION`, makes the fields mandatory in the rules, adds the prod build check (decision 10) | screen | M | Not started |
| 5 | Map: log-button hint, and the stats question moved to after a first look around | screen | S | Not started |
| 6 | Sign in with Apple on iPhone: sign in, link a guest, revoke on deletion | iOS + backend | M | Parked (`owner-apple`) |
| 7 | Journey close | close | S | Not started |

Chunks 2–5 don't need the Apple account. The epic can't close without chunk 6, because the App Store requires it next to Google sign-in. The rules may only *require* the acceptance once the app sends it with the Terms line on screen: chunk 2 allows the fields, chunk 4 makes them mandatory.

## Journey decisions
Agreed with the owner on 2026-12-25.

1. **Two pages:** Welcome, then birth year. Welcome leads with one big Start button for guests; Google and Apple sit below it. Nobody has to sign in.
2. **Terms:** a line right above the button on the birth-year page ("By tapping … you accept the Terms", with links to Terms and Privacy). No checkbox. It covers every new account, whichever way they came in. The wording is checked together with the Terms.
3. **Under 13:** the app asks once whether the year is right ("Fix it" / "Yes"). After Yes it is blocked on this install, as today. Only years that lead to a block are confirmed.
4. **Stats question** (crash reports and usage, opt-in): no longer on arrival. It comes after a first look around: once the user has closed an opened fart, or after their first log.
5. **Sign in with Apple on iPhone only.** Not on Android, which is an accepted exception to parity: someone who used only Apple can't get into that account on Android.
6. **One hint on the first map:** a bubble at the log button ("Farted? Put it on the map."). Any tap closes it, and it never returns. No tour.

Details proposed by the agent, confirmed by the owner:

7. **Returning people** (Google or Apple account that already has a profile) skip the birth year and go straight to the map.
8. **Welcome says "Your exact spot stays private"** (ADR-0023).
9. **The accepted Terms version and the time** are stored in the owner-only account document. The server refuses new accounts without them. Accounts from before this change are left alone; only test accounts exist.
10. **No live build without the pages:** a prod release build fails while Terms or Privacy has no public address. Dev marks the links "(missing)", like the paywall.
11. **One prompt at a time:** the hint, the stats question, the notification primer, the guest link nudge and the starter pack never show together. The stats question comes in the second session at the latest.
12. **No connection:** Start and sign-in say so and offer to try again.
13. **On iPhone, guests can also link Apple** wherever Google linking is offered, and deleting the account revokes the app's Apple access (App Store 5.1.1(v)).
14. **Everything Apple is one chunk** that waits for the paid Apple account. Until then the button isn't shown.

### Data and analytics
- **New data:** Terms version and acceptance time in `users/{uid}/private/account`; chunk 2 settles the names, rules, tests and `DataContracts.md`. `security-reviewer`.
- **Local:** two one-time flags (hint shown, stats question due) in the preferences.
- **Kept logic:** `SessionRepository` (guest, Google, linking, age gate, install block), `DeletionProgress`, the goodbye note, the consent storage. **Rebuilt UI:** Welcome, birth year, blocked page, stats question.
- **Events:** none new. Nothing may be collected before the stats question is answered, so the first minutes can't be measured.

### For chunk 4
- Only PUBLIC farts and follows check that the account document exists. A modified client could skip it, and with it the age question and the Terms, and still create PRIVATE or FOLLOWERS farts and reactions. Decide with `security-reviewer` whether those creates should require it too (mind the rules' lookup limit).

### For chunk 6
- The email-deletion tool and its web page speak of a Google address. Apple can hide the real address behind a relay one, so both need another look.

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
None open. The three from the breakdown are answered by Journey decisions 1, 5 and 8.
