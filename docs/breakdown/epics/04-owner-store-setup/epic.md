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
| Status | Building |

## Goal
Owner console work: launch cosmetic products and the all-access subscription (monthly and annual) in App Store Connect and Play Console, RevenueCat project with offerings and webhook, AdMob app and rewarded ad units with SSV, paid-apps agreements.

Done when: Products, subscription, offerings, ad units and keys exist in dev/sandbox and the ids are recorded for the code.

## Journey
n/a

## Screens
- Launch products (a few paid avatars/sounds) in App Store Connect and Play Console
- All-access subscription (monthly and annual) in both stores
- RevenueCat project, offerings, entitlement, webhook secret
- AdMob app + rewarded ad units with SSV URL
- Paid-apps agreements, tax and banking

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Write the console steps from the launch catalog: [`setup-guide.md`](setup-guide.md) (Android; iOS waits for `owner-apple`) | docs | Review |
| 2 | Owner does them and records the ids | owner | Not started |

## Builds on
- `launch-catalog.json` and the admin seed scripts

## Out of scope
- SDK and server code (`monetization-plumbing`)

## Rules that apply
- Prices live in RevenueCat offerings, never hardcoded
- iOS uses Apple IAP, Android uses Play Billing, via RevenueCat

## Decisions from the breakdown
- 5 free and 17 paid items plus 3 packs, each paid item also rewarded-ad unlockable (decision 1, as amended by the `store` epic)
- All-access sub, monthly and annual, + supporter badge at launch (decision 8, as amended by the `store` epic)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
None open. Prices, the annual plan and the shipped items are settled in the `store` epic, Journey decisions 1, 5 and 6.
