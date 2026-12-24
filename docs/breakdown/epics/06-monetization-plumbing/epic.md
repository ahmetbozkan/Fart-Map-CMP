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
| Status | Building |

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

## Chunks
Framed 2026-12-21. Android first; iOS parked until the paid Apple account exists (decision 1).

| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing | frame | S | Done |
| 2 | RevenueCat webhook, entitlement + all-access mirror, `is_supporter`, premium in the rules, tests | backend | M | Done (#128, dev-only until chunk 7) |
| 3 | AdMob SSV callback, unlock tokens, rolling cap, token path in the rules, consumption on fart write, tests | backend | M | Done (#129, dev-only until chunk 7) |
| 4 | Purchases contract + RevenueCat SDK (Android), Firebase Remote Config adapter | shared + Android | M | Done (sandbox purchase waits for the dev Play app; chunk 7) |
| 5 | Rewarded-ads contract + AdMob SDK (Android), UMP consent, teen under-age tagging | shared + Android | M | Done (test ads only; the real reward callback waits for the AdMob ad unit; chunk 7) |
| 6 | iOS: RevenueCat, AdMob, UMP + ATT behind the same contracts | iOS | M | Parked (Apple account) |
| 7 | Close: sandbox purchase, subscription and test ad end to end; test plan | close | S | Not started |

Owner work it waits on (`owner-store-setup`, `planning/OwnerTodo.md` F): chunks 2–3 need nothing (emulator tests); chunk 4's sandbox check needs the dev Play app with products and RevenueCat; chunk 5 runs on Google's test ad units, and its real callback test needs the AdMob ad unit.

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

## Journey decisions
Agreed with the owner on 2026-12-21. They answer the breakdown's open questions.

1. **iOS parked, not dropped.** Backend and Android are built now. Chunk 6 (iOS SDKs, UMP and ATT) waits for the paid Apple account, and the epic can't close without it (CLAUDE.md parity).
2. **The subscription is one all-access flag.** `user_entitlements` carries `premium_active` and its expiry, mirrored from RevenueCat. The rules allow a paid item when it's in `items` **or** premium is active, so every future drop is covered with no backfill. On lapse only the flag drops; bought items stay (Monetization.md §4). The flag replaces the "False until MON-02 ships" note in DataContracts §3.14, per ADR-0028; chunk 2 updates the contract.
3. **The rewarded cap is per rolling 24 hours.** At most 3 tokens are issued in any 24 hours, counted on the server. The number comes from the server-side Remote Config `rewarded_ad_daily_cap`; the client copy is display-only (ADR-0024).
4. **An unused token is valid for 24 hours.** It unlocks exactly one fart and is used up by the fart write trigger (DataContracts §3.15). An expired token still counted toward the cap.
5. **Teens get non-personalized ads only.** For 13–17 every ad request is tagged under the age of consent. 18+ follow their UMP choice. In the SDK this is `AgeRestrictedTreatment.CHILD`, Google's replacement for the deprecated tag (no personalization, no advertising id, no third-party trackers), plus the UMP under-age tag. No ad request carries location (ADR-0017).
6. **Consent is asked in context.** The UMP form runs at the first "Watch ad" tap, never at app start. It is separate from analytics consent (RULES.md).
7. **Purchases are tested in a separate dev Play app.** An internal-only "Fart Map Dev" Play app (`com.ahmetbozkan.fartmap.dev`) gets the same product ids. RevenueCat holds both Android apps; the dev webhook writes only to `fart-map-dev`, and prod never sees test purchases.
8. **Restore moves purchases.** RevenueCat's "transfer to new App User ID" behavior: restoring on another account (a guest after a reinstall) moves the purchases there, and the old account loses them. A refund or revocation re-locks the item.
9. **Technical calls (agent's, owner informed):**
   - The webhook checks a shared secret from Secret Manager (`defineSecret`) in the Authorization header.
   - Each event runs once (`runOnce` on the event id) and re-reads the subscriber's current state from the RevenueCat REST API, so out-of-order or duplicate events can't corrupt the mirror.
   - The webhook also sets `users.is_supporter` from the all-access state.
   - The SSV callback verifies Google's ECDSA signature against its published keys and is idempotent on the transaction id.
   - New identifiers (`app_user_id`, `signature`, transaction ids) join the redacted log keys.

## Handed to other epics
- **`store`:** buying goes through `CosmeticStore` (`core/domain/purchases`). `AlreadyOwned` and `Delayed` offer Restore and never run it unasked (owner, 2026-12-24: the automatic restore for a late purchase was removed). The app has no Buy button before `store`, so chunk 7 needs that button, or a debug one, for the sandbox purchase.
- **`store`:** "Watch ad to try once" goes through `RewardedAds.watch(item)` (`core/domain/rewards`), and has no button before `store` either. `Dismissed` closes the sheet without an error (ADR-0017). `UnlockSheetViewModel` watches only the owned set, so it must also react to `Unlocked`; the log sheet already offers an item with a token.
- **`settings-safety`:** an "Ad privacy" entry, shown when `RewardedAdProvider.needsPrivacyOptions` says so. Google requires it wherever the consent form was shown.
- **`settings-safety`:** the delete-account dialog must say that deleting the account doesn't cancel a Google Play subscription, with a link to cancel it, before the subscription is on sale.
- **Chunk 6 (iOS):** in `Info.plist`, `GOOGLE_ANALYTICS_DEFAULT_ALLOW_AD_PERSONALIZATION_SIGNALS` = NO, like the Android manifest.
- **Chunk 7:** put `revenueCatWebhook` and `onAccountDeletionRevenueCat` into `PROD_FUNCTIONS` before any prod build carries the RevenueCat SDK key. Put the AdMob ids into `androidApp/build.gradle.kts` and `REWARDED_AD_UNITS`. Capture the network traffic of a cold start without a "Watch ad" tap: the ads SDK's own start-up provider runs in every build, and decision 6 wants nothing sent before the tap. In the sandbox, also test a cash payment that finishes while signed out, and backgrounding during Play's payment sheet.

## Open questions for the epic session
None open. The three from the breakdown are answered by Journey decisions 2, 9 and 7. Flow map: `mockups/flow.html`.
