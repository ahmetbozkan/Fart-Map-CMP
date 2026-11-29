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
- Default tier (ADR-0023): Public in Phase 1 for the 18+ age band, Followers for 13–17; reverts to Followers for users without a last-used choice when SOCIAL-03 ships. Public content always uses the fuzzed projection (ADR-0019).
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
- Asked **once**, as a dialog on the map after the age gate ("Sure, share" / "No thanks", equal weight). Back or tapping outside counts as "No thanks", and the dialog is never shown again.
- Changeable any time from a switch in Settings (Profile → Settings, STORY-01-07-01).
- The choice is per device (it survives sign-out). A refusal deletes crash reports cached on the device. The choice itself is never tracked.
- Ads consent (UMP/ATT, ADR-0017) is separate.

**Notes / open questions**
- Must align with Firebase/data architecture docs later.

---
