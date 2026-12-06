# Store and cosmetics

| | |
|---|---|
| ID | `store` |
| Kind | Journey |
| Size | L (store, unlock sheet and paywall share one purchase state; split would duplicate the store screen) |
| Wave | 5 |
| Depends on | `monetization-plumbing`, `my-profile`, `log-fart` |
| Unlocks | `launch-readiness` |
| Launch bar | Monetization and safety live |
| Status | Not started |

## Goal
Store/wardrobe (1 free + a few paid avatars and sounds), unlock sheet (buy or watch an ad), monthly all-access subscription paywall, equip, starter pack after first log, supporter badge on profile and detail. L because store, unlock sheet and paywall share one purchase state and must be tested together.

Done when: The owner buys an item, unlocks one with a rewarded ad, subscribes and sees the badge, in sandbox on Android and iOS.

## Journey
Profile → Store → browses avatars and sounds (1 free + a few paid) → taps a locked item → unlock sheet: buy or watch an ad → or opens the all-access paywall → subscribes → supporter badge appears → equips → starter pack offered once after the first log

## Screens
- Store / wardrobe
- Unlock sheet (buy / watch ad)
- Subscription paywall
- Starter pack sheet (once, after first log)
- Supporter badge on profile and detail (extends both)

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | Backend: launch catalog + all-access + badge | backend | Not started |
| 3 | Screen: store/wardrobe + equip | screen | Not started |
| 4 | Screen: unlock sheet | screen | Not started |
| 5 | Screen: paywall | screen | Not started |
| 6 | Screen: starter pack + badge | screen | Not started |
| 7 | Journey close | close | Not started |

## Builds on
- `monetization-plumbing`, Wardrobe, `CosmeticUnlockSheet`, cosmetic catalog, `user_entitlements`

## Out of scope
- Profile frames and share-card themes (post-launch, decision 7)
- Restore purchases (`settings-safety`)

## Rules that apply
- Cosmetics only; locked items stay visible and open a sheet; no auto-paywall
- No dark patterns: no countdowns, fake scarcity, shaming
- Rewarded unlock is single-use (one action); avatars and sounds only
- Monetization copy in the voice

## Decisions from the breakdown
- One free + a few paid items, rewarded-unlockable (decision 1)
- Monthly all-access sub + supporter badge (decision 8; Proposed ADR needed)
- L: store, unlock sheet and paywall share one purchase state and are tested together

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Free sound count (≥3 in Scope.md vs one free item)
- What 'single-use' means for an avatar (one fart?)
- Paywall entry points
- Starter pack contents and price
