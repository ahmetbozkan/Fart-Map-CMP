# Privacy Systems

> Implementation spec split from the original Features.md (strategy fields such as pillar impact, personas, loops, monetization ideas and future expansion live in `planning/archive/product/Features.md`). Phase placement authority: `planning/product/Scope.md`.

## PRIV-01 Visibility Model
**Purpose**
Let users control who can see each fart post.

**Phase**
- Phase 1

**Dependencies**
- ADR-0010
- SOCIAL-03 follow requests

**Notes / open questions**
- MVP tiers are fixed: `Public / Followers / Private`.
- Default tier (ADR-0023): Public in Phase 1 for the 18+ age band, Followers for 13–17; last-used wins after that, and the follow graph does not change it (ADR-0029). Public content always uses the fuzzed projection (ADR-0019).
- Block list: the blocker sees and undoes their blocks in Settings → Blocked people (STORY-01-07-02); block rules live in `planning/product/SocialSystems.md` §5.

## PRIV-02 Location Privacy and Precision Control
**Purpose**
Preserve the fun of place without exposing precise real-world risk.

**Phase**
- Phase 1

**Dependencies**
- `ContentSafety.md`
- architecture location rules

**Notes / open questions**
- Public outputs must use fuzzed/coarse location.

## PRIV-03 Consent, Account, and Data Controls
**Purpose**
Give users control over permissions, export, deletion, and notification/privacy settings.

**Phase**
- Phase 1 baseline, Phase 2 richer settings

**Dependencies**
- PRIV-01 visibility model
- PRIV-02 location privacy and precision control
- NOTIF-02

**Phase 1 baseline: crash reports and usage stats (STORY-01-06-06, owner issue #43)**
- **Opt-in** for every age band: nothing is collected until the user says yes.
- Asked **once**, as a dialog on the map. Today it comes right after the age gate; `first-run` chunk 5 moves it to after a first look around (decision 4) ("Sure, share" / "No thanks", equal weight). Back or tapping outside counts as "No thanks", and the dialog is never shown again.
- Changeable any time from a switch in Settings (Profile → Settings, STORY-01-07-01).
- The choice is per device (it survives sign-out). A refusal deletes crash reports cached on the device. The choice itself is never tracked.
- Ads consent (UMP/ATT, ADR-0017) is separate.

**Phase 1 baseline: delete account (STORY-01-07-03)**
- Settings → "Delete account" opens a page that lists what goes and what stays, then one confirmation dialog (same for guests and linked users, no re-authentication). Online-only. A deletion that breaks off can be finished from the same page (`settings-safety` chunk 6).
- The server **removes** (doesn't anonymize) the user's farts with their precise locations and reactions, the user's reactions on other farts, blocks in both directions, the reports the user filed, entitlements and unlock tokens, the profile and the private account doc, then the Firebase Auth user. Reports other people filed about the user's farts stay, kept for safety and moderation: they hold a reason code, the (now deleted) fart id and the other reporter's uid, nothing the deleted user wrote and no location.
- A second pass runs after the user's last ID token has expired (normally within a day), catching anything another signed-in device wrote meanwhile. It keeps only the deleted uid and an expiry until then (`account_deletions`, DataContracts).
- The device then signs out and wipes its local data (LocalData §7) and shows the auth entry with a short goodbye note.
- Without the app: a web page explains deletion by email (`backend/hosting/`), which the owner carries out with the `account:delete` script (`OwnerTodo.md`).
- When Sign in with Apple ships (Phase 2), deletion must also revoke the Apple token (App Store 5.1.1(v)).

**Notes / open questions**
- Must align with Firebase/data architecture docs later.

---
