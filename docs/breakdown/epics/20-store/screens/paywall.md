# All-access paywall

| | |
|---|---|
| Epic / chunk | `store` / 5 |
| Size | M |
| Mockup | `mockups/paywall.html` (approved 2026-12-25) |
| Status | Done |

## Purpose
Explain and sell the all-access subscription, and show subscribers what they have. The all-access card in the Store, or the last line of an unlock sheet → this screen → the store's own purchase sheet → thank-you → back to where the user was.

## Decisions
Agreed with the owner on 2026-12-25.

1. **Full screen with an X.** Closing it (X or back) returns to exactly where the user was, including the unlock sheet and an unfinished log.
2. **Annual is on top and selected,** labeled with its saving ("Save 37%"). The button names the plan and the full amount: "Subscribe for $14.99 a year".
3. **After paying:** a short thank-you on the same screen with the supporter badge and one button back to the Store or the log. Guests also see the link-account line.
4. **Subscribers get a status page** from the "All-access is on" card: "Paid until <date>", what's included, and "Manage or cancel", which opens the store's subscription page. The wording holds whether it renews or not: the server knows neither the plan nor the renewal state.
5. **Terms and Privacy links** come from one place in the code (`LegalLinks.Published`, for both platforms). Until both addresses exist, the prod app hides every all-access offer (card and unlock sheet line); the dev app shows them with the links marked as missing.
6. **The unlock sheet's last line** shows the monthly price: "Or get everything, $1.99 a month". No price from the store, no line.
7. **The saving is computed from the store's real amounts** (same currency, annual against 12 months, rounded down) and hidden when it can't be or isn't positive.
8. **No per-month price for annual:** the billed amount stays the only and clearest number.
9. **One plan available:** only that one shows. None: the till is closed, no Subscribe button.
10. **Coming from an unlock sheet,** the wanted item is picked (log), worn (Collection card) or selected (Edit profile) on return, as after buying it.
11. **Late, pending, failed, cancelled and offline purchases** behave as in the unlock sheet. A purchase goes on after closing, and reopening picks it up.
12. **Restore asks first:** it moves this store account's purchases to this Fart Map account. It never runs by itself, also not for a late purchase.
13. **Someone who already bought items** reads that those stay theirs, also after all-access ends.
14. **Teens (13–17)** see the same screen and are never pitched it.

## States
| State | What the user sees |
|---|---|
| Loading prices | Everything but the prices; skeletons for the plans, no Subscribe yet |
| Ready | Both plans, annual selected; the button follows the selection |
| Ready, already bought items | One extra line (decision 13) |
| One plan / no plan | Decision 9 |
| In the store | Button busy, nothing else can be started |
| Unlocking | "Paid. Opening everything…"; can be closed |
| Subscribed | Thank-you; guests also see the link line |
| Late / payment pending | It opens by itself; Restore for a late one; never a second Subscribe |
| Restore asked / no all-access turned up / failed | The warning first; then a short result line |
| Already bought on this store account | Restore, with the warning |
| Failed | A short note above the button |
| Offline | Button disabled, "Needs a connection" |
| Subscriber | The status page (decision 4) |

## Data and backend
- Reads `CosmeticStore.products()` (needs the numeric amount and currency next to the price text), `user_entitlements`, the profile (name, avatar) and the session (guest). Writes nothing. No rules or server change.
- "It's on" comes only from the server mirror, never from the store's answer.

## Monetization and safety
- Opens from a tap only. No countdown, no "today only", no shaming on close, no second offer after closing.
- Renewal terms and how to cancel are visible without an extra tap.

## Analytics
- `paywall_shown` once per open (offer only, not the status page), `paywall_dismissed` when closed without subscribing, both with `source`; `purchases_restored` with `source` = `paywall`. The purchase events with `plan` come from `CosmeticStore`.

## Existing code
- Kept: `CosmeticStore`, `UnlocksUnderway`, the guest link flow, the hidden all-access card. New: the screen, its ViewModel and route, the legal addresses (`LegalLinks`) and the selling rule (`AllAccessOffer`).

## Build notes
- The screen is an overlay on top of whatever opened it (`FullScreenOverlay`), not a route: a route would lose the open unlock sheet and the log behind it. A rotation closes it, like the unlock sheet; a purchase on its way goes on.
- While it is open, the unlock sheet behind it waits. On return it uses the item at once, without a second "It's yours.".
- The two plans never run at the same time, and a paid all-access purchase on its way also blocks buying a single item. One whose payment is still pending doesn't: it can take days or never clear.
- A restore also goes on after closing; until it is settled, neither the paywall nor the unlock sheet sells anything.
- "Everything you bought is here" is the only line after a restore on the status page.
- From the Collection card or Edit profile the button says "Back to my profile" (not in the mockup). The badge point reads "A badge by your name" followed by the badge.
- Paid avatars have no art yet, so the parade shows the 💨 placeholder until `assets-avatars` delivers.

## Out of scope
- Writing the Terms and Privacy pages (owner; `settings-safety` adds the legal screen), Restore in Settings, plan switching inside the app (the store's page does it), free trials, the badge on profiles (chunk 6).
