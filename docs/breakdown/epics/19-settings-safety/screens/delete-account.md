# Delete account, appeal link, deletion by email

| | |
|---|---|
| Epic / chunk | `settings-safety` / 6 |
| Size | M |
| Mockup | `mockups/delete-account.html` (approved 2026-12-25) |
| Status | Review |

## Purpose
Delete the account knowing what goes and what doesn't. Settings → Delete account → final question → sign-in screen. Also adds "Ask us to look" to the hidden-fart banner (`fart-detail`), and the tool behind the web page's deletion by email.

## Decisions
Agreed with the owner on 2026-12-25.

1. **Two short lists,** "Gone for good" and "What stays", the same for everyone and in line with the web page. No personal numbers.
2. **Subscription:** with active all-access, a highlighted note says the store keeps charging, with a button to the store's subscription page. Everyone else gets one plain line.
3. **One delete button, then a final question.** No typing, no re-authentication, no "why are you leaving?", no offers.
4. **Opens offline;** deleting needs a connection.
5. **While deleting,** the page can't be left.
6. **Failed halfway:** the page says some things may already be gone and offers to finish. The text holds even if everything is already gone and only the answer got lost. If the profile was already gone, the same page shows in place of the age question, without a way back; after a restart the app has forgotten and asks the age question. Known to be offline before the start: nothing was deleted, and it says so.
7. **Afterwards:** the sign-in screen with a short goodbye note, shown once.
8. **"Ask us to look"** only on farts hidden after reports. The word filter's banner already promises a human look.
9. **The appeal email** holds the fart's reference and the app version, nothing else about the user. Without a mail app, the address and the reference are copied.
10. **No support address:** the link is hidden in prod and marked "(missing)" in dev (journey decision 14).
11. **Deletion by email** is a tool the owner runs on their computer: it takes the Google address, first shows the account's name and counts without changing anything, and deletes only after a second, explicit confirmation. It does the same as the in-app deletion.

## States
| State | What the user sees |
|---|---|
| Page | Lists, one line about store subscriptions, Delete account |
| All-access active | Highlighted note with "Cancel it there" |
| Final question | Keep my account / Delete for good |
| Deleting | "Clearing the air…", back disabled |
| Offline | Offline line, the button is disabled |
| Failed halfway | "Not everything went" + Finish deleting |
| Failed halfway, profile already gone | The same page as the app's only screen, no back |
| Deleted | Sign-in screen + goodbye note |
| Store page doesn't open | Message |
| Hidden after reports (own fart, both sheet heights) | Banner + Ask us to look |
| Hidden by the word filter | Banner as today, no link |
| No mail app | "We copied the address and the reference" |

## Data and backend
- `deleteAccount` and its sweep are unchanged. The tool reuses `deleteUserData`, the sweep marker and the Auth delete, never a second implementation.
- The tool never prints the email address or the uid, refuses prod without an extra flag, and stops unless exactly one account signs in with that address. The owner first confirms every request with a code sent to that address, because senders can be faked (`planning/OwnerTodo.md`).
- Appeals store nothing.

## Monetization and safety
- Deleting never cancels a store subscription; the page says so before the button.
- The unhide steps stay in `planning/OwnerTodo.md` (`is_hidden: false` and `report_count: 0`).

## Analytics
- Nothing new.

## Existing code
- Kept: `DeleteAccount`, `FirebaseAccountDeleter`, `Storefront.subscriptionsUrl`, `ContactHandoff`, `SupportContact`. Removed: the delete dialog in Settings. New: the page and its route, `DeletionProgress` (the one-time goodbye note on the sign-in screen, and finishing after the profile is gone), the banner's link, an owner-run script beside the other admin scripts in `backend/functions/src/admin/`.

## Out of scope
- Undoing a deletion, a waiting period, in-app appeals, data export.
