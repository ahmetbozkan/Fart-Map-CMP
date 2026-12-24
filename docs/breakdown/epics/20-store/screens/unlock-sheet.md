# Unlock sheet

| | |
|---|---|
| Epic / chunk | `store` / 3 |
| Size | M |
| Mockup | `mockups/unlock-sheet.html` (approved 2026-12-24) |
| Status | Built (draft PR) |

## Purpose
Unlock a locked avatar, sound or pack without leaving what you were doing. Entry: a locked tap in the log sheet or its pickers, the Store, or the profile (Collection card, Edit profile) → this sheet → back to where the user was, or on to the log sheet through "Log with it".

## Decisions
Agreed with the owner on 2026-12-24.

1. **Buy leads.** A filled Buy button with the store's price; "Watch ad" is a full-width outlined button below it. The quiet last line is "Or get everything, $1.99 a month" (`paywall.md` decision 6).
2. **A partly owned pack still sells at full price.** Its owned items are marked "Owned", and a line above Buy says how many the user owns and that the price stays the same (the stores can't discount it).
3. **Ad limit reached:** a line replaces the ad button and gives the clock time of the next ad. No ticking countdown. Ads switched off (cap 0): the ad option is hidden.
4. **A guest's purchase keeps the sheet open** with "Link an account" and "Done", because the usual auto-return is too short to read. Never after an ad. Linked users return automatically.
5. **No pack mention on an item's sheet.** Packs sell in the Store.
6. **Success:** in the log sheet the item is selected and the sheet closes. In the Store the sheet offers "Log with it", plus "Wear it" for a bought avatar. On the profile the avatar is worn (Collection card) or selected (Edit profile), as before.
7. **"Log with it"** opens the log sheet with the item picked. A saved draft keeps everything else.
8. **An item with a usable ad token, opened from the Store,** says until when it is good for one fart, and offers "Log with it" and Buy.
9. **Closing while a paid purchase is still unlocking is fine:** it unlocks by itself. When the server is more than 20 seconds late the sheet says so and offers Restore with its warning, never a second Buy. Nothing is restored unasked.
10. **Already bought on this store account:** the sheet offers Restore and first warns that it moves the purchases away from the other Fart Map account. Never run unasked (`monetization-plumbing` decision 8).
11. **Cancelling the purchase or closing the ad early** returns to the sheet with no error. A failure shows a short note and keeps the buttons.
12. **No price from the store** (iOS until `monetization-plumbing` chunk 6): a note replaces Buy, never a made-up price. The ad option stays if ads work.
13. **Offline:** both buttons are disabled with "Needs a connection"; they come back with the connection.
14. **Teens** get the same sheet; their ads are non-personalized.

## States
| State | What the user sees |
|---|---|
| Loading | Skeleton preview and a Close button; once the item is known, only Buy waits for its price |
| Ready: avatar / sound / pack | Preview, name, one-liner; Buy with price; "Watch ad" for items that allow it (never packs or the profile); "Hear it" for sounds; contents list for packs |
| Pack, partly owned | "Owned" marks and the full-price line |
| In the store / in the ad | Buttons busy; nothing else can be started |
| Unlocking | "Paid. Unwrapping it…" or "Ad done. Unlocking…"; the sheet can be closed |
| Bought | "It's yours." then auto-return (log, profile), actions (Store) or the link line (guest) |
| Unlocked by ad | "Good for one fart." then auto-return (log) or "Log with it" (Store) |
| Late | Paid or watched, still on its way; Restore for a purchase |
| Payment pending | Waiting for the store to clear the payment; unlocks by itself |
| Already bought | Restore with the warning |
| Ad limit / no ad / ads not allowed | A line in place of, or under, the ad button |
| Failed | A short note above the buttons |
| No price | A note in place of Buy |
| Offline | Both buttons disabled, "Needs a connection" |
| Missing | "This one wandered off" (as before) |

## Data and backend
- Reads the catalog, packs, `user_entitlements`, the unlock tokens (`RewardedUnlockRepository`) and the live prices (`CosmeticStore.products()`). Writes nothing; no rules change.
- Buys through `CosmeticStore.buy`, restores through `CosmeticStore.restore`, ads through `RewardedAds.watch`. Unlocked only on the server mirror or the server-issued token.

## Monetization and safety
- No ad option on the profile or for packs. No countdown, no shaming, no preselected subscription.
- One purchase or ad at a time; a paid purchase is never offered again while it is on its way.

## Analytics
- `cosmetic_sheet_shown` with `options` `none` / `buy` / `ad` / `buy_ad` (what the sheet can really offer), `cosmetic_used` (`wear` / `log`), `purchases_restored` (`source` = `unlock_sheet`), `account_linked`, `log_started` with `entry` = `store`. The purchase and ad events come from `CosmeticStore` and `RewardedAds`.

## Existing code
- Kept: target resolution and "only the server mirror unlocks" in `UnlockSheetViewModel`, `CosmeticStore`, `RewardedAds`, the log sheet's own token handling. Rebuilt: the sheet's UI and its state model.

## Out of scope
- The paywall behind the subscription line (`paywall.md`); the Store screen itself (chunk 4, `store.md`, which also adds the sheet's state for items the user can already use).
- Restore in Settings (`settings-safety`).

## Build notes
- **Purchases and ads outlive the sheet** (`UnlocksUnderway`): closing it stops nothing, and opening the same item again (or an item of a pack on its way) resumes the wait instead of offering Buy or the ad. A late ad is remembered for 10 minutes. Nothing is kept across an app restart; the store then refuses a second sale of the same product, but not of an item inside a pack that is still pending.
- **A restore never says "You paid"**: it has its own waiting line, and "Restored, but this one hasn't shown up yet" when nothing arrives within 20 seconds.
- "Restore purchases" on a late purchase says that it moves this store account's purchases here.
- When the picked Google account already has a profile, the guest reads that the purchase is safe and how to move it.
- **A failed purchase says "If you were charged, it unlocks by itself"**, not the mockup's "You weren't charged": the purchase SDK can also report an error after the payment.
- "Link an account" reads "Link Google", like everywhere else in the app (the only provider until Apple sign-in).
- A pack bought in the Store ends with "Done": there is no single item to wear or log.
- After "Wear it" the button turns into "Wearing it"; the sheet stays, so "Log with it" is still one tap away.
- The ad button is hidden in a build without ads (`RewardedAds.isAvailable`): iOS until `monetization-plumbing` chunk 6, and Android without an ad unit.
- The app can only ask for the connection, so an offline sheet checks every 2 seconds.
- Sounds and packs show 🔊 and 🎁 until the art exists.
