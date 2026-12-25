# Blocked people

| | |
|---|---|
| Epic / chunk | `settings-safety` / 5 |
| Size | S |
| Mockup | `mockups/blocked-people.html` (approved 2026-12-25) |
| Status | Done (#144) |

## Purpose
See who you blocked and undo it. Settings → Blocked people → a person's blocked profile, or Unblock → back to Settings. Also changes the Unblock button on someone's profile (`other-profiles`, someone-profile decision 9).

## Decisions
Agreed with the owner on 2026-12-25.

1. **Rows** show avatar and name with an Unblock button, like the follower lists. A tap on the row opens their blocked profile.
2. **Unblock asks first,** here and on the profile, with the same dialog. It says that old follows don't come back and that they won't be told.
3. **Newest block first.** A renamed person keeps their place.
4. **No readable profile:** "Someone you blocked" with a neutral avatar. Not tappable, Unblock works.
5. **Names and avatars fill in** as they load; rows never jump.
6. **Unblock works offline** and the row goes at once.
7. **No search and no count.**
8. **The empty page** says how to block someone.
9. **Report from the blocked profile:** it gets a ⋯ menu with Report only. Today the menu disappears once someone is blocked.
10. **A block doesn't hide your PUBLIC farts** from the blocked person; anyone with another account could see them anyway. The block question on a profile says so, and the unblock question speaks only of their farts coming back.

## States
| State | What the user sees |
|---|---|
| Loading | Placeholder rows |
| Loaded | Rows, newest block first |
| Name not loaded, or no profile | "Someone you blocked", neutral avatar |
| Unblock asked | Dialog: Keep blocked / Unblock |
| Unblocked | The row is gone + message |
| Unblock refused by the server | The row comes back |
| Empty | Funny line + how to block |
| Offline, list saved on the phone | The list and the quiet offline line |
| Offline or no answer in 10 s, nothing blocked on the phone's copy | "Can't check that offline", never the empty page (Firestore can't tell "never loaded" from "nobody") |
| Failed | Funny line + Try again |
| Profile: Unblock asked | The same dialog over the blocked profile |
| Profile: ⋯ | Report only, opens the existing report sheet |

## Data and backend
- `SafetyRepository.observeBlockedUids` returns a set without dates; this list needs `created_at` (already stored, readable by the blocker) and whether an empty answer came only from the phone's cache. A block not confirmed by the server yet counts as newest. The map's and feed's use of the set stays as it is.
- Public profiles give name and avatar. No rules, index or server change.

## Monetization and safety
- The dialog never says whether the other person blocked them too.
- A blocked person can still be reported (decision 9); the "also block" step is skipped, they already are.

## Analytics
- Nothing new.

## Existing code
- Kept: `BlockedPeopleViewModel` flow, `ObserveBlockedPeople` (order and avatar change), `SafetyRepository.unblockUser`. Rebuilt: the screen. New in `core`: `UnblockUserDialog`, used by Settings and the profile, and `SafetyRepository.observeBlockList` (ordered, says when it is only the phone's copy).

## Out of scope
- Mute, block reasons, showing the block date.
