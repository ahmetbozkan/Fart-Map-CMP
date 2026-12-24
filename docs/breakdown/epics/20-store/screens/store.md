# Store

| | |
|---|---|
| Epic / chunk | `store` / 4 |
| Size | M |
| Mockup | `mockups/store.html` (approved 2026-12-24) |
| Status | Done |

## Purpose
Browse every avatar, sound and pack, and buy, try once, wear or log with it. Store tab, Profile's Collection card, or "In the Store ›" on a fart → Store → the item's sheet, the log sheet or the paywall.

## Decisions
Agreed with the owner on 2026-12-24.

1. **One scroll:** all-access card, packs, avatars as a grid of three, sounds as rows.
2. **Every locked item and pack shows its live store price.**
3. **Every tap opens the same kind of sheet.** A usable avatar offers "Wear it" and "Log with it"; a usable sound "Hear it" and "Log with it".
4. **Locked items come first, usable ones last,** each group in catalog order. The order is fixed while the Store is open, so nothing jumps after a purchase; it's worked out again the next time the tab opens.
5. **Subscribers see "Included" and no prices,** and can't buy single items or packs.
6. **"In the Store ›" on a fart's paid sound** opens the Store scrolled to that sound, with its sheet up. Closing the sheet stays in the Store. "See in Store" for an avatar on someone's profile does the same.
7. **Packs** sit in a sideways row, the next one peeking in. Each shows its items, its price, and "You own 1 of 3" when partly owned. Fully owned packs move to the end with "Owned".
8. **Sounds play from their row** without opening the sheet. A new sound stops the last one.
9. **Labels:** the worn avatar says "ON"; an item with a usable ad unlock says "Good for one fart".
10. **A usable pack's sheet** lists its items, with Close.
11. **No price from the store:** the item shows a lock, and its sheet says the till is closed.
12. **Offline:** the last known Store stays, with one line on top. Prices come back with the connection.
13. **All-access card:** built here, opens the paywall (`paywall.md`); prod shows it once the legal pages exist. Subscribers get a small "All-access is on" card that opens their status page.
14. **Guests and teens see the same Store.** The name "Wardrobe" leaves the app.

## States
| State | What the user sees |
|---|---|
| Loading | Skeletons in the page's shape |
| Prices loading | Everything is there; a small skeleton where each price goes |
| Normal | Locked first with prices, usable ones after them |
| Owns everything | All "Owned" or "Free"; no all-access pitch is needed, but the card stays (future drops) |
| Subscriber | "All-access is on"; "Included" on what they haven't bought |
| No prices | Locks instead of prices |
| Offline | One line on top; locks instead of prices |
| No catalog yet (first run offline) | The bundled free items, and the offline line |

## Data and backend
- Reads the catalog, packs, `user_entitlements`, the ad tokens, `users.avatar_id` and `CosmeticStore.products()`. Writes only `users.avatar_id` ("Wear it"). No server change.

## Monetization and safety
- No countdowns, no "only today", no badge on the tab, nothing opens by itself.
- Prices are the store's own text, never built in the app.

## Analytics
- `wardrobe_opened` on opening the tab (name kept, so the numbers stay comparable), `cosmetic_sheet_shown` for a locked item only, `cosmetic_used` (wear or log).

## Existing code
- Kept: the status rules, `CosmeticStore`, `RewardedAds`, `UnlocksUnderway`, the unlock sheet. Rebuilt: the Wardrobe screen, its state and its ViewModel. New: a usable state in the unlock sheet for the Store, and a target for the Store tab.

## Build notes
- One visit runs from opening the tab to leaving it: it counts one `wardrobe_opened`, sorts the shelf and asks for prices again. A rotation continues the visit.
- After the locked items come the paid ones the user can use, then the free ones (as in the mockup, though free items come first in the catalog).
- While the Store shows, it checks the connection every 2 seconds, so the offline line and the prices follow it.
- A price seen earlier stays when the store doesn't answer the next time; the sheet asks for its own price before selling.
- "Playing" lasts as long as the clip (`SoundPlayer.playing`, from the WAV header).
- The free items got one-liners in `starter-catalog.json`; the dev catalog needs a re-seed to show them.

## Out of scope
- Search, filters, "new" tags (nothing in the catalog says when an item was added), frames and themes.
- The paywall and its line in the unlock sheet (`paywall.md`).
