# Starter pack sheet and supporter badge

| | |
|---|---|
| Epic / chunk | `store` / 6 |
| Size | M |
| Mockup | `mockups/starter-pack.html` (approved 2026-12-25) |
| Status | Done |

## Purpose
Offer the starter pack once, after the first log, and show the supporter badge on profiles. First-log celebration card closes → the map is calm → this sheet → buy (then wear Chef Chili) or "No thanks" → the map. Journey decisions 5–8, 10, 12 and 13 apply.

## Decisions
Agreed with the owner on 2026-12-25.

1. **It waits for a calm map.** The sheet shows when the map tab is in front with nothing open on it (no card, question, sheet, dialog or pushed screen), also in a later session. View, Share or a tab switch after the first log only delays it.
2. **"Save N%" badge,** computed from the store's real amounts: the pack against its items one by one, same currency, rounded down like the paywall's (today's prices give 32%). Hidden when any amount is missing or it isn't positive. No crossed-out price.
3. **After buying:** "Wear Chef Chili" leads, "Done" is second. Guests also see the link-account line and button.
4. **The supporter badge** sits under the name on both profiles. On your own it opens the all-access status page; on other people's it does nothing.
5. **Who sees the sheet:** adults only. Never a subscriber or someone who owns one of the pack's items. While the age band or the entitlements aren't known, nothing shows.
6. **The one chance is spent only when the sheet really appears.** Offline or without a store price for the pack it waits.
7. **It follows the first log that showed the celebration card** (journey decision 13).
8. **"No thanks", a swipe, back and a tap outside** all end it for good. A quiet line says the pack is always in the Store.
9. **Both sounds can be played.** No ad button, no all-access line.
10. **Pending, late, failed, cancelled and already-bought purchases** behave as in the unlock sheet, with the Restore warning. A purchase goes on after closing.
11. **Remote Config `starter_pack_offer_enabled`** turns the sheet off. It never affects the pack in the Store.

## States
| State | What the user sees |
|---|---|
| Not due, not allowed, no price, offline | Nothing, no trace |
| Ready | Pack, its three items, saving, Buy, "No thanks" |
| No saving to show | The same without the badge |
| In the store | Buy busy, nothing else can be started |
| Unlocking | "Paid. Unwrapping it…"; can be closed |
| Bought | "It's all yours.", Wear / Done; guests also the link line |
| Failed / late / payment pending / bought before | As in the unlock sheet |
| Connection lost while open | Buy disabled, "Needs a connection" |
| Profile of a supporter | Badge under the name |
| Profile of anyone else | No badge, no gap |

## Data and backend
- Reads `cosmetic_packs`, `cosmetic_items`, `CosmeticStore.products()`, `user_entitlements`, the session (age band, guest) and `users.is_supporter`. Writes `users.avatar_id` through "Wear". No rules or server change.
- Local, user-scoped (wiped by sign-out): `starter_pack_offer_shown`, plus a mark that the first celebration card has shown, so the offer can wait for a later session.

## Monetization and safety
- The only unprompted offer in the app. Never for 13–17, never in onboarding, once, no countdown, no "only now".

## Analytics
- `starter_offer_shown` once; `starter_offer_result` with `bought` or `dismissed`; `cosmetic_used` for "Wear". Purchase events come from `CosmeticStore`.

## Existing code
- Kept: the logged card and its question in `MainShellViewModel`, `UnlocksUnderway`, the unlock sheet's purchase states, `SupporterChip`. New: the offer rule, the sheet's first state, the badge on both headers.

## Build notes
- `StarterOfferViewModel` decides when; the sheet is the unlock sheet with `UnlockHost.STARTER` and its own content (`StarterPackContent`). "Calm" is the shell's half (no card, question, log sheet, bubble or pushed screen) and the map's (`MapState.isCalm`), for one second without a touch or camera move, with the app in front.
- iOS: a drag that MapKit keeps from Compose is only seen when the camera rests. Harmless while iOS has no store prices (the offer needs one); report the start of a camera move there when `monetization-plumbing` chunk 6 adds buying.
- A rotation after buying keeps "It's all yours." with its buttons.
- It also waits while one of the pack's items, all-access or a restore is on its way.
- Closing it after paying but before it unlocks counts as `bought`.
- Tapping your own badge does nothing in the short time it can outlive the subscription: the page would then be an offer.
- "The duck and the drumroll" is fixed copy: change it together with the pack's contents.
- What the user already has is asked of the server right before the offer; without an answer nothing shows and the chance is kept.

## Out of scope
- The badge in the feed, a hide switch, other timed offers.
