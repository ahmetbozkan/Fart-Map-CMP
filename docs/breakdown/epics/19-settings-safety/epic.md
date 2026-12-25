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
| Status | Building |

## Goal
Settings rebuilt: account, restore purchases, notification switches, sound and consent switches, blocked people, contact, legal links and an account deletion page. Plus the public Terms, Privacy and account-deletion web pages.

Done when: The owner manages blocks, restores purchases, changes consent and notifications, and deletes a test account on Android and iOS; the three web pages are live.

## Journey
Profile → ⚙ Settings → manages account, purchases, notifications, sounds, consent, blocks → contacts us or reads legal pages → can delete the account on its own page. Separately: a fart hidden after reports → "Ask us to look" → email.

Flow map: `mockups/flow.html`.

## Screens
- Settings
- Blocked people
- Delete account page
- "Ask us to look" on the hidden-fart banner (extends fart detail)
- Web: Terms, Privacy, delete your account

## Chunks
Framed 2026-12-25.

| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing | frame | S | Done |
| 2 | Notification choices: stored per account, checked before every push | backend + shared | S | Done (#139) |
| 3 | Web pages: Terms, Privacy and account deletion on Firebase Hosting (drafts for the owner's review) | web | S | Done (#141) |
| 4 | Screen: Settings, with restore, notifications, contact and legal links | screen | M | Done (#142) |
| 5 | Screen: blocked people | screen | S | Done (#144) |
| 6 | Screen: delete account page, plus "Ask us to look" on the hidden-fart banner and an owner-run script for deletion by email (the web page can't go live without it) | screen | M | Done (#145) |
| 7 | Journey close | close | S | Not started |

Chunks 2 and 3 don't depend on each other. The close needs the support address, the reviewed pages online and, for real restores, the dev Play app (`planning/OwnerTodo.md`).

## Journey decisions
Agreed with the owner on 2026-12-25.

1. **Notifications:** two switches, Reactions and Follows, both on by default. The choice belongs to the account and the server checks it before each push. Only the owner can read it; it is never on the public profile.
2. **Copy of my data:** by email request, answered by hand. No export button at launch (settles the ContentSafety / PRIV-03 conflict).
3. **Contact:** an email row that fills in the app version. One public support address, not the owner's personal one; it also takes data requests, appeals and bug reports.
4. **Appeals:** the "Hidden after reports" banner gets "Ask us to look", an email with the fart's reference. The owner checks and unhides by hand.
5. **Deletion** has its own page: what disappears, what doesn't, one delete button, then a final dialog. It says a store subscription keeps running and links to where it's cancelled. No typing to confirm, no re-authentication.
6. **Deletion from the web:** a page that explains the in-app way and the email way. Requests by email are checked before anything is deleted; guests can't be verified by email, so the page sends them to the app.
7. **Web pages** live on Firebase Hosting under the free `web.app` address; an own domain can follow. Claude drafts, the owner has Terms and Privacy checked before they go live.
8. **Reported or hidden farts** are deleted with the account like all others. Reports by other people stay, without the fart's text, as today.
9. **Notifications off in the phone's settings:** the switches say so and link there.
10. **Restore purchases** asks first, with the paywall's warning that purchases move to this account.
11. **Manage all-access** shows only for subscribers and opens the existing status page.
12. **Ad privacy** shows only where `RewardedAdProvider.needsPrivacyOptions` says so.
13. **"Show who I follow"** stays in My Following (ADR-0012); Settings links to it.
14. **Missing addresses:** a row without its web or email address is hidden in prod and marked "(missing)" in dev, like the paywall's links.
15. **Revoking the Apple sign-in** on deletion comes with Sign in with Apple (`first-run`).

Already settled elsewhere: a block works both ways, except that PUBLIC farts stay visible to the blocked person (`SocialSystems.md` §5, owner decision 2026-12-25), signing out a guest asks first (ADR-0018), consent is opt-in and per device (PRIV-03).

### Data and analytics
- **New data:** the two notification choices; where they live is chunk 2's call (owner-only, removed with the account). Rules and emulator tests, `security-reviewer`.
- **Server:** the reaction and follow pushes read the choice; a missing one means on.
- **Kept logic:** `SettingsViewModel` flows (sign-out, consent, sounds, draft), `ObserveBlockedPeople`, `DeleteAccount` and its server sweep, `UnlocksUnderway` restore. **Rebuilt UI:** Settings, Blocked people.
- **Events:** `purchases_restored` with `source=settings` exists. Others are decided per screen.

## Builds on
- SettingsScreen, BlockedPeopleScreen, `deleteAccount` + deferred sweep, consent gate, `monetization-plumbing` restore, `LegalLinks`, the all-access status page

## Out of scope
- Privacy zones (post-launch, decision 10)
- Data export button, in-app appeals and support form, web sign-in for deletion
- Sign in with Apple (`first-run`), receiving pushes on iOS (`push-ios`)

## Rules that apply
- In-app deletion + web URL for Google Play
- Analytics opt-in; ads consent separate
- Sign-out of a guest session needs confirmation

## Decisions from the breakdown
- Safety = existing report, block, visibility, fuzzing (decision 10)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- None. Per-screen details are settled in each chunk's brainstorm.
