# Store, RevenueCat and AdMob setup

| | |
|---|---|
| ID | `owner-store-setup` |
| Kind | Owner |
| Size | S |
| Wave | 1 |
| Depends on | none |
| Unlocks | `monetization-plumbing` |
| Launch bar | Monetization and safety live |
| Status | Not started |

## Goal
Owner console work: launch cosmetic products and the monthly subscription in App Store Connect and Play Console, RevenueCat project with offerings and webhook, AdMob app and rewarded ad units with SSV, paid-apps agreements.

Done when: Products, subscription, offerings, ad units and keys exist in dev/sandbox and the ids are recorded for the code.

## Journey
n/a

## Screens
- Launch products (a few paid avatars/sounds) in App Store Connect and Play Console
- Monthly all-access subscription in both stores
- RevenueCat project, offerings, entitlement, webhook secret
- AdMob app + rewarded ad units with SSV URL
- Paid-apps agreements, tax and banking

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Write the console steps from the launch catalog | docs | Not started |
| 2 | Owner does them and records the ids | owner | Not started |

## Builds on
- `launch-catalog.json` and the admin seed scripts

## Out of scope
- SDK and server code (`monetization-plumbing`)

## Rules that apply
- Prices live in RevenueCat offerings, never hardcoded
- iOS uses Apple IAP, Android uses Play Billing, via RevenueCat

## Decisions from the breakdown
- One free + a few paid items, each also rewarded-ad unlockable (decision 1)
- Monthly all-access sub + supporter badge at launch (decision 8)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Launch prices (item and subscription)
- Annual plan at launch or later?
- Which exact item ids from `launch-catalog.json` ship
