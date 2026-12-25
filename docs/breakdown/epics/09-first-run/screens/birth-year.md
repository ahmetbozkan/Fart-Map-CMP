# Birth year and Terms

| | |
|---|---|
| Epic / chunk | `first-run` / 4 |
| Size | M |
| Mockup | `mockups/birth-year.html` (approved 2026-12-26) |
| Status | In review |

## Purpose
The one question every new account answers before the map, and where it accepts the Terms. Shown to anyone signed in without an age band, guest or Google. Returning people never see it.

## Decisions
Agreed with the owner on 2026-12-26.

1. **A wheel of years,** no keyboard. It opens on a neutral "Year" entry between 2000 and 2001. The button works only while a real year is in the middle.
2. **Range:** this year back to 120 years ago, so it gives no hint about the age limit.
3. **Screen readers** treat the wheel as one adjustable control: one swipe up or down moves one year.
4. **Back** (arrow and system back) signs out and returns to Welcome. A guest account made a moment ago stays unused on the server, without a profile; after a Google sign-in, so does the sign-in record with its email address. No back while the answer is being saved or once blocked.
5. **Copy:** "We only keep your age group, never the year." stays. The button says "Let me in".
6. **Terms line** right above the button: "By tapping 'Let me in' you accept the Terms. Our Privacy Policy says what we keep." Both are links. No checkbox and no house rules line; the rules are in the Terms.
7. **Under 13:** "Born in 2015. Is that right?" with "Fix it" and "Yes". Closing the question any other way means "Fix it". Only years that lead to a block are asked, and only once per install: after that, another year under 13 blocks at once, also after going back or restarting the app (`age_question_asked`, a flag without the year). As before, the youngest possible age counts: whoever turns 13 this year is still blocked, because we don't ask for the birthday.
8. **Blocked page** says only that Fart Map is for ages 13 and up. No "come back": the block on this install doesn't end.
9. **Problems** stay in a line above the button until the next try, and the chosen year is kept.
10. **The server refuses a new account document without an accepted Terms version** and its time (journey decision 9).
11. **No live build without the pages:** a prod release build fails while Terms or Privacy has no address; dev marks the links "(missing)" (journey decision 10).
12. **Accepted gap:** PRIVATE and FOLLOWERS farts and reactions still don't check the account document. A modified client could skip this page and create them. PUBLIC farts and follows stay protected. The owner chose to leave it.

## States
| State | What the user sees |
|---|---|
| Opened | Wheel on "Year", button dimmed |
| Year chosen | Year in the middle, button ready |
| Under 13 chosen, button tapped | The question; "Fix it" returns to the wheel |
| Saving | Spinner in the button, wheel, links and back dimmed |
| Something failed | Line above the button |
| Dev build without addresses | Links marked "(missing)", not tappable |
| Large text or small phone | Wheel shows three years instead of five, then the page scrolls |
| Blocked | Own page, nothing to tap |

## Data and backend
- `SessionRepository.declareBirthYear(year, CURRENT_TERMS_VERSION)`. The year is never stored or logged.
- Rules: `terms_version` and `terms_accepted_at` become mandatory on creating `users/{uid}/private/account`. Existing documents are left alone. `security-reviewer`.
- Then the Privacy page's sentence about the stored acceptance is true; update the hosting README.
- Offline, the answer is saved on the phone and sent later, like every write (ADR-0022), so people go on to the map. Only a failed sign-in or sign-out shows the line.
- No new analytics.

## Out of scope
Asking existing accounts to accept newer Terms, parental consent, the pages' final wording.
