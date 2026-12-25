# Settings

| | |
|---|---|
| Epic / chunk | `settings-safety` / 4 |
| Size | M |
| Mockup | `mockups/settings.html` (approved 2026-12-25) |
| Status | Done (#142) |

## Purpose
One place for the account, purchases, notifications, sounds, consent, safety, contact and legal links. Profile ⚙ or the map HUD ⚙ → Settings → back to where they were. Journey decisions 1, 3 and 9–14 apply.

## Decisions
Agreed with the owner on 2026-12-25.

1. **One list in titled groups,** no subpages: Account · Purchases · Notifications · Map · Privacy and safety · Help and legal, then Sign out, Delete account and the version. An explanation line only where it's needed.
2. **Account row.** A guest sees "Guest account" with "Link Google"; a linked user sees "Signed in with Google", never the email address.
3. **Guest sign-out dialog** gets "Link Google" next to the warning. "Sign out anyway" stays one tap, "Stay" closes. Linked users keep the short dialog.
4. **"Bin the saved draft" is removed.** Drafts are discarded in the log sheet.
5. **Notifications off on this phone:** a notice with "Turn on" sits above the switches, which stay usable because the choice belongs to the account. The button shows the system's question while it can be asked, otherwise it opens the phone's settings.
6. **Restore purchases** asks first (the paywall's warning), shows progress in its row, then says how it went. It goes on after leaving. Hidden in builds that can't sell (iOS until `monetization-plumbing` adds buying).
7. **Manage all-access** shows only for subscribers; **Ad privacy** only when `needsPrivacyOptions` says so.
8. **The notification switches** work offline. Until the account's choice is known they show a placeholder, never a guessed "on".
9. **Contact us** opens the mail app with only the app version and phone type filled in. Without a mail app the address is copied and a message says so.
10. **Who I follow** opens My Following, which holds the "Show who I follow" switch.
11. **Delete account** keeps today's dialog until chunk 6 builds the page.
12. **Terms, Privacy, Contact:** hidden in prod while their address is missing, marked "(missing)" in dev.
13. **The app version** closes the list. Dev builds also keep the component gallery row.

## States
| State | What the user sees |
|---|---|
| Guest | "Guest account" + Link Google |
| Linking | Spinner in the button |
| Link conflict / failed / cancelled | The existing conflict text / a message / nothing |
| Linked | "Signed in with Google" |
| Subscriber | "Manage all-access" in Purchases |
| Phone blocks or never asked | Notice + "Turn on" above the switches |
| Choice not known yet | Placeholder instead of the two switches |
| A switch couldn't be saved | It returns to the stored value + message |
| Restore: asks / running / done / failed / offline | Dialog / row spinner / message / message / message |
| Sign out: guest / linked / running | Three choices / two choices / "Signing out…", the rest disabled |
| Delete: asks / running | Today's dialog / "Clearing the air…", the rest disabled |
| Restore found nothing | "Nothing to restore…", after the server had 20 seconds |
| No mail app | "No mail app here. We copied the address for you." |

## Data and backend
- `NotificationChoicesRepository.observe` / `setEnabled`; rejected writes through `PendingWriteMonitor` (`NOTIFICATION_CHOICE_WRITE_OP`). `UnlocksUnderway.restore`, entitlements (subscriber), session kind, preferences (sounds, telemetry consent). No rules or server change.
- A choice the server refuses is reported by the shell (`MainShellEvent.NotificationChoiceRejected`), the one collector of refused writes.
- The support address lives in `SupportContact.Published`, next to `LegalLinks.Published`.
- New capability: open the phone's notification settings, open a mail draft, the app version and phone type (Android and iOS).

## Monetization and safety
- No offers here: a non-subscriber sees no all-access row. Restore never runs without the question.

## Analytics
- `purchases_restored` with `source=settings`. The notification permission result reuses its event. The switches' values aren't tracked (chunk 2 stores them owner-only); the consent choice is never tracked.

## Existing code
- Kept: `SettingsViewModel` flows for sounds, consent, sign-out and deletion; `SessionRepository.linkGoogle`, as on the profile; the paywall's status page. Rebuilt: the whole screen. Removed: the draft row.

## Out of scope
- Blocked people's own redesign (chunk 5), the delete page and appeals (chunk 6), a theme or language setting.
