# ADR-0028: Monthly all-access subscription at launch
- Status: Accepted (2026-12-07, owner)
- Date: 2026-12-07
- Supersedes / affects: ADR-0024 item 6 ("Fart Map+" in Phase 2, gated on 20+ items); `product/Monetization.md` §4; CLAUDE.md "a subscription later"

## Context
- The owner wants Fart Map to launch as freemium: fully usable for free, with a paid option from day one (breakdown decision 8, `docs/breakdown/INTERVIEW.md`).
- At launch the catalog is small: one free item plus a few paid avatars and sounds, each also unlockable with a rewarded ad (breakdown decision 1).
- RevenueCat (ADR-0016) handles subscriptions with the same SDK as one-time purchases, so the extra build cost is one paywall screen and restore purchases.
- Apple guideline 3.1.2 requires auto-renewing subscriptions to give ongoing value. A sub that only unlocks the few items already for sale is thin.

## Decision (accepted)
1. Launch with one cheap **monthly** auto-renewing subscription: every cosmetic now **and every future drop**, plus a visible **supporter badge** on the subscriber's profile and fart detail.
2. Items stay buyable one by one and rewarded-ad unlockable (single-use, ADR-0017); the sub never includes XP, rank, extra logs or anything functional.
3. Price, paywall entry points and an annual plan are settled in the `store` epic; prices live in RevenueCat offerings.
4. More tiers or a higher price come once the catalog grows. New subscribers pay the new price; existing ones can keep theirs.

## Alternatives
- **Keep ADR-0024 (Phase 2, 20+ items):** no launch revenue data and no price anchor; rejected by the owner.
- **All-access without the badge:** less work, but less status value and a weaker 3.1.2 case.

## Consequences
- `owner-store-setup` creates the subscription product; `monetization-plumbing` mirrors it as an entitlement; `store` builds the paywall and badge; `settings-safety` restores purchases.
- The owner commits to regular cosmetic drops; a long gap weakens the "ongoing value" claim at review.
- **Applied (2026-12-07):** ADR-0024 item 6 marked superseded; `product/Monetization.md` §4 phase assignment; CLAUDE.md.
