# Monetization plumbing

| | |
|---|---|
| ID | `monetization-plumbing` |
| Kind | Foundation |
| Size | M |
| Wave | 2 |
| Depends on | `owner-store-setup` |
| Unlocks | `store`, `settings-safety` |
| Launch bar | Monetization and safety live |
| Status | Not started |

## Goal
RevenueCat and AdMob SDKs behind shared contracts on both platforms, RevenueCat webhook mirroring entitlements and the subscription, AdMob SSV callback issuing single-use unlock tokens with the 3/day cap, ads consent (UMP/ATT).

Done when: A sandbox purchase, a sandbox subscription and a test rewarded ad each produce the right server-side entitlement or token on Android and iOS.

## Journey
n/a

## Screens
- RevenueCat SDK behind a shared purchases contract (Android + iOS)
- AdMob rewarded SDK behind a shared ads contract (Android + iOS)
- RevenueCat webhook function mirroring entitlements and the subscription into `user_entitlements`
- AdMob SSV callback issuing single-use unlock tokens with the server-side 3/day cap
- Ads consent: UMP and ATT

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | RevenueCat webhook + entitlement mirror + tests | backend | Not started |
| 3 | AdMob SSV + token issuing + cap + tests | backend | Not started |
| 4 | Purchases contract + platform SDKs | shared | Not started |
| 5 | Ads contract + platform SDKs + consent | shared | Not started |

## Builds on
- `user_entitlements`, `rewarded_unlocks/{uid}/tokens` rules, Remote Config `rewarded_ad_daily_cap`, `CosmeticUnlockSheet`
- RevenueCat 3.14.0 and play-services-ads 25.5.0 already in the version catalog

## Out of scope
- Store, unlock sheet and paywall UI (`store`)
- Restore purchases UI (`settings-safety`)

## Rules that apply
- The client never grants itself an unlock
- Unlock tokens: issued only by SSV, single-use, consumed server-side, 3/day cap
- No location in ad requests
- Ads consent separate from analytics consent
- No banners or interstitials

## Decisions from the breakdown
- Plumbing is a foundation apart from the Store journey so it can be sandbox-tested first (gate 2, call 1)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- How the subscription entitlement maps onto per-item entitlements (all-access check)
- Webhook idempotency and out-of-order events
- Test devices/accounts for sandbox and AdMob test ads
