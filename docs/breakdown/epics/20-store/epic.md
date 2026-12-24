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
| Status | Building |

## Goal
Store tab with the full launch catalog (5 free items, 17 paid, 3 packs), unlock sheet (buy or watch an ad), all-access paywall (monthly and annual), wear and log from the store, starter pack after the first log, supporter badge on profiles and detail. L because store, unlock sheet and paywall share one purchase state and must be tested together.

Done when: The owner buys an item, unlocks one with a rewarded ad, subscribes and sees the badge, in sandbox on Android and iOS.

## Journey
Store tab (or Profile → Collection card) → browses avatars, sounds and packs → taps a locked item → unlock sheet: buy, watch an ad, or "get everything" → paywall → subscribes → supporter badge appears → wears the avatar or logs with the item. Separately: first log → celebration closes → starter pack sheet, once.

Flow map: `mockups/flow.html`.

## Screens
- Unlock sheet (buy / watch ad / get everything)
- Store (Store tab)
- All-access paywall
- Starter pack sheet (once, after the first log)
- Supporter badge on both profile headers (fart detail already shows it)

## Chunks
Framed 2026-12-24. The unlock sheet comes before the store: its hosts already exist, and `monetization-plumbing` chunk 7 needs its Buy button.

| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing | frame | S | Done |
| 2 | Catalog and contracts: `pack_starter`, plan period on `StoreProduct`, analytics events, fakes for `CosmeticStore` and `RewardedAds` | backend + shared | S | Done |
| 3 | Screen: unlock sheet (items and packs), "Log with it" handoff, guest link line | screen | M | Not started |
| 4 | Screen: store (browse, wear, log, all-access card) | screen | M | Not started |
| 5 | Screen: paywall, plus its line in the unlock sheet | screen | M | Not started |
| 6 | Screen: starter pack sheet + supporter badge on profiles | screen | M | Not started |
| 7 | Journey close | close | S | Not started |

The close waits for the sandbox: the dev Play app with its products (`planning/OwnerTodo.md` F) and, for iOS, `monetization-plumbing` chunk 6.

## Journey decisions
Agreed with the owner on 2026-12-24.

1. **Full seeded catalog.** 2 free + 8 paid avatars, 3 free + 9 paid sounds, 2 packs, plus the starter pack (decision 6). This replaces "1 free + a few paid" from breakdown decision 1.
2. **Ads work in the Store too.** "Watch ad to try once" is offered there. Afterwards the sheet says the item is good for one fart in the next 24 hours, and "Log with it" opens the log sheet with the item picked. The profile's Collection card and Edit profile keep having no ad option (`my-profile` decision 15): a token can't change the profile avatar.
3. **Equip means wear or log.** An owned avatar offers "Wear it" (`users.avatar_id`) and "Log with it"; an owned sound offers "Hear it" and "Log with it". No default sound, no new field.
4. **The paywall opens from two places:** an all-access card at the top of the Store and a quiet third line in every unlock sheet. Never by itself.
5. **Prices (US base):** item $0.99, pack $2.99, starter pack $1.99, all-access $1.99 a month or $14.99 a year. No free trial. Prices live in the store consoles and RevenueCat, never in code. Research: `planning/product/growth/pricing-benchmark-2026-12.md`. ADR-0028 item 3 left the annual plan to this epic. Owning today's whole catalog costs $12.92, so the annual plan depends on regular drops.
6. **Starter pack** (`pack_starter`): Chef Chili, Startled Duck, Drumroll Finale; none is in another pack. The sheet shows once, after the first-log celebration card (with its one question) closes. The pack stays in the Store at the same price, so dismissing it loses nothing. No countdown, no "only now". Skipped for anyone who owns one of its items.
7. **Teens (13–17) can buy and subscribe, but are never pitched:** the starter pack sheet, the only unprompted offer, isn't shown to them.
8. **Guests can buy.** After the success moment they see one skippable line suggesting to link an account.
9. **After all-access ends,** a worn avatar stays until the user changes it; then it's locked. Bought items stay, the badge goes, past farts keep their look.
10. **The supporter badge** shows on My profile, other people's profiles and fart detail. Not in the feed; no hide switch.
11. **The paywall carries what store review needs:** plan name, period and what's included; the billed price as the most prominent price; renewal terms without an extra tap; Terms and Privacy links; Restore purchases; a way to manage or cancel. So Restore on the paywall belongs here; the Settings entry stays in `settings-safety`.
12. **Subscribers see "Included"** on items they haven't bought ("Owned" on the ones they have), and no offers: no all-access card pitch, no starter pack sheet.
13. **Offline first log:** the starter pack waits for the first log that shows the celebration card.
14. **No push or deep link** opens the Store or the paywall at launch.
15. **iOS:** the screens are shared, but buying and ads there report "unavailable" until `monetization-plumbing` chunk 6. The epic can't close before that.

### Data and analytics
- **Reads:** `cosmetic_items`, `cosmetic_packs`, `user_entitlements/{uid}`, `rewarded_unlocks/{uid}/tokens`, RevenueCat offering, `users.is_supporter`. **Writes:** `users.avatar_id` only. No rules change.
- **Local:** `starter_pack_offer_shown` (documented in `LocalData.md`, not built yet). Remote Config `starter_pack_offer_enabled` turns the sheet off.
- **New events (chunk 2; each is sent by the screen chunk that adds its button):** `paywall_shown` / `paywall_dismissed`, `starter_offer_shown` / `starter_offer_result`, `cosmetic_used` (wear or log), `purchases_restored`; purchase events carry the `plan`. See `Observability.md` §11.
- **Plan ids (chunk 2):** Play `all_access` with base plans `monthly` and `annual`; App Store `all_access_monthly` and `all_access_annual`. The app tells the plans apart by period (DataContracts §3.13).
- **Kept logic:** `CosmeticStore`, `RewardedAds`, `RewardedUnlocks`, entitlement merge. **Rebuilt UI:** Wardrobe screen, unlock sheet.

## Builds on
- `monetization-plumbing` (see its "Handed to other epics"), Wardrobe, `CosmeticUnlockSheet`, cosmetic catalog, `user_entitlements`

## Out of scope
- Profile frames and share-card themes (post-launch, decision 7)
- Restore purchases entry in Settings (`settings-safety`)
- Avatar art and produced sounds (`assets-avatars`, `assets-sounds`); until then paid avatars share a placeholder

## Rules that apply
- Cosmetics only; locked items stay visible and open a sheet; no auto-paywall
- No dark patterns: no countdowns, fake scarcity, shaming
- Rewarded unlock is single-use (one action); avatars and sounds only
- Monetization copy in the voice

## Decisions from the breakdown
- One free + a few paid items, rewarded-unlockable (decision 1; the counts are replaced by journey decision 1)
- Monthly all-access sub + supporter badge (decision 8; ADR-0028, accepted)
- L: store, unlock sheet and paywall share one purchase state and are tested together

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
None open. The four from the breakdown are answered by Journey decisions 1, 4, 5 and 6, and by `monetization-plumbing` decision 4 (one ad = one fart, within 24 hours).
