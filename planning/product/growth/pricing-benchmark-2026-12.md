# Pricing benchmark for the launch store, 2026-12

Access date for every URL: **2026-12-24**. **Fact** means read from the linked page (through an automated page summary, so re-check policy wording and fee tables before submission). **Inference** and **est.** are my judgment. US prices.

> **Owner decision (2026-12-24, `store` epic decisions 5 and 6):** the recommendation below, except the starter pack: 3 items (1 avatar + 2 sounds) at $1.99. With that pack, owning the whole catalog costs $12.92. The annual plan needs no new ADR, because ADR-0028 item 3 left it to the `store` epic.

## Recommendation

| Product | US price | Confidence |
|---|---|---|
| All-access monthly | $1.99 | Medium-low |
| All-access annual | $14.99 (37% below 12 x monthly) | Medium-low |
| Single avatar or sound | $0.99 | Medium |
| Pack | $2.99 | Medium |
| Starter pack (1 avatar + 1 sound, neither in a pack) | $0.99 | Low |
| Free trial | None at launch | Medium-low |

## 1) Key findings

### Comparable prices (facts)

| Product | Monthly | Annual | Source |
|---|---|---|---|
| Discord Nitro Basic | $2.99 | $29.99 | [Discord blog, 2026-05-11](https://discord.com/blog/beginners-guide-to-nitro) |
| Telegram Premium | $4.99 | $35.99 | [App Store](https://apps.apple.com/us/app/telegram-messenger/id686449807) |
| Reddit Premium | $6.99 | $59.99 | [App Store](https://apps.apple.com/us/app/reddit/id1064216828) |
| Snapchat+ | $4.99 (in-app) | $39.99 reported by unofficial sites only, and reports conflict | [App Store](https://apps.apple.com/us/app/snapchat/id447188370), [blog](https://socialrails.com/blog/snapchat-plus-premium-guide) |
| Widgetable Premium (pets, widgets) | $1.99 and $4.99 both listed | $19.99 | [App Store](https://apps.apple.com/us/app/widgetable-besties-couples/id1641107226) |
| Locket Gold | $1.99 to $4.99 listed | $16.00 and $36.00 listed (periods not labeled) | [App Store](https://apps.apple.com/us/app/locket-widget/id1600525061) |

| One-time item | Price | Source |
|---|---|---|
| Poop Map sticker pack; pin color picker | $1.99 each | [App Store](https://apps.apple.com/us/app/poop-map-pin-and-track/id1303269455) |
| Poop Map Pro; Pro Lifetime | $1.99 and $5.99; $19.99 | same |
| Fart soundboards, one unlock for everything | $1.99 | [The Fart App](https://apps.apple.com/us/app/the-fart-app-fart-sounds/id6758254796) |
| | $2.99 | [Prank Soundboard](https://apps.apple.com/us/app/prank-sounds-funny-fart-app/id1546478341) |
| | $0.99 and $1.99 | [Fart Sounds & Annoying Games](https://apps.apple.com/us/app/fart-sounds-annoying-games/id1087999877) |
| Reddit collectible avatars (artist items, weak comparable) | $4.99, $9.99 | [App Store](https://apps.apple.com/us/app/reddit/id1064216828) |
| Widgetable small consumables | from $0.99 | App Store link above |

No comparable selling a sub-$2 "all cosmetics plus supporter badge" subscription was found. Evidence for that exact product is absent.

### Benchmarks

Facts, from [RevenueCat State of Subscription Apps 2026](https://www.revenuecat.com/state-of-subscription-apps) unless noted. "Low price" means below the average of measured apps, not a dollar level. These are correlations across different apps, not a price test on one app.

| Measure | Low price | Mid | High |
|---|---|---|---|
| Download to paid by day 35, median | 1.4% | 2.0% | 2.8% |
| First renewal, monthly | 60% | 55% | 51% |
| Year-1 retention, annual plans | 36% | 26% | 23% |
| Lifetime value per payer, monthly plans | $6.67 | $15.78 | $35.89 |
| Refund rate | 2.7% | 3.9% | 4.5% |

- Median prices: monthly $8, annual $34.80 (same report). Fart Map at $1.99 is far below the market.
- Social & Lifestyle: monthly first renewal 42% (lowest of any category), year-1 annual retention about 25%, 43.6% of apps use no trial (same report).
- Plan mix overall is roughly a third each weekly, monthly, annual; annual's share fell from 41.4% to 33.6% (same report). Category-level monthly vs annual mix for social apps: not found.
- Annual discount norm: no published benchmark found. From the comparables: Discord 16%, Reddit 28%, Snapchat+ 33% (unofficial annual), Telegram 40% (all est. from listed prices). The rule in `Monetization.md` §7.3 is at least 20%.
- Trials: median trial-to-paid 25.5% for trials of 4 days or less, 42.5% for 17 to 32 days ([RevenueCat](https://www.revenuecat.com/state-of-subscription-apps)); 55.4% of 3-day trial cancellations happen on day 0 ([RevenueCat blog](https://www.revenuecat.com/blog/growth/subscription-app-trends-benchmarks-2026)). Adapty reports direct buyers in Lifestyle are worth 21% more over 12 months than trial starters ([Adapty, 2026-03-24](https://adapty.io/blog/free-trial-vs-direct-purchase-subscription-apps/)). No trial data for sub-$3 plans was found.
- Starter pack: no solid price-by-conversion benchmark found. [Meta's guidance](https://developers.facebook.com/documentation/games/monetize/best-practices) ranks $0.99 highest for conversion (qualitative) and suggests testing $0.99 against $1.99. [Unity](https://unity.com/resources/in-app-purchases-guide) suggests $1.99 to $4.99. Both concern games.

### Store facts

- Apple price points start at $0.29; $0.99, $1.99 and $14.99 are ordinary points ([Apple](https://developer.apple.com/help/app-store-connect/reference/pricing-and-availability/in-app-purchase-and-subscriptions-pricing-and-availability/), [Apple In-App Purchase](https://developer.apple.com/in-app-purchase/)). Google's US minimum price was not confirmed; check in Play Console.
- Apple Small Business Program: 15% up to $1M proceeds a year, **requires enrollment** ([Apple](https://developer.apple.com/app-store/small-business-program/)). Without it, subscriptions pay 70% in a subscriber's first year and 85% after ([Apple](https://developer.apple.com/app-store/subscriptions/)).
- Google Play, US/EEA/UK since 2026-06-30: subscriptions 10% plus a 5% billing fee; first $1M of one-time sales also 10% plus 5%. Other regions roll out later (Turkey 2026-12-31, rest of world 2027-09-30) and stay at 15% until then ([fees](https://support.google.com/googleplay/android-developer/answer/112622), [dates](https://support.google.com/googleplay/android-developer/answer/16954621)). The fee table is hard to read; verify it. The reduced tier needs an account group ([Google](https://support.google.com/googleplay/android-developer/answer/10632485)).
- RevenueCat is free to $2.5K monthly tracked revenue, then 1% ([RevenueCat](https://www.revenuecat.com/pricing/)).

Left per sale before tax and the RevenueCat fee (arithmetic):

| Price | At 15% | At 30% (Apple, not enrolled) |
|---|---|---|
| $0.99 | $0.84 | $0.69 |
| $1.99 | $1.69 | $1.39 |
| $2.99 | $2.54 | $2.09 |
| $7.99 | $6.79 | $5.59 |
| $14.99 | $12.74 | $10.49 |
| $19.99 | $16.99 | $13.99 |

Where the store price includes VAT, less is left (est.: at 20% VAT, a 1.99 sale nets about 1.41).

## 2) Implications for Fart Map

The seeded catalog (`backend/catalog/launch-catalog.json`) has packs of 5 and 4 paid items. So owning all 17 paid items costs **$13.90** (two packs $5.98 plus eight singles $7.92), not $16.83. The pack discounts are 40% and 25%.

| Level | Months of monthly to reach $13.90 | Annual vs $13.90 | Annual discount |
|---|---|---|---|
| A: $1.99 / $14.99 | 7.0 | slightly above | 37% |
| B: $2.99 / $19.99 | 4.6 | 44% above | 44% |
| C: $0.99 / $7.99 | 14.0 | 43% below | 33% |

Inference:
- **A** fits "cheap", sits under Nitro Basic, and keeps buying and subscribing both sensible.
- **B** is defensible and earns more per subscriber ($2.54 vs $1.69 net a month). A only wins if it gets at least 50% more subscribers or keeps them longer. The benchmarks do **not** show that a lower price converts better. B's annual costs much more than owning the launch catalog, so it depends on steady drops.
- **C** rents everything for the price of one item and undercuts single sales, against `Monetization.md` §7.4.
- Start at A and test B for new users with RevenueCat Experiments. With a small install base the test may take months to say anything.
- **Items:** the soundboards unlock everything once for $0.99 to $2.99. Raising singles above $0.99 is hard to justify.
- **Starter pack:** $0.99 for two items is an honest 50% off singles, shown once after the first log. No countdown, crossed-out price or "limited" wording (`Monetization.md` §2 rule 7, §7.6). Test $1.99 for three items later.
- **No trial:** the price is already an impulse price, rewarded ads already give a free taste, and a trial would open the whole catalog for free for its duration.

## 3) Required paywall disclosures

| Requirement | Store | Source |
|---|---|---|
| Subscription name, length, what is included during the period | Apple | [Subscriptions](https://developer.apple.com/app-store/subscriptions/), [Guideline 3.1.2(c)](https://developer.apple.com/app-store/review/guidelines/) |
| Full renewal price, clear and localized; the billed amount is the most prominent price. Any per-month equivalent or saving is smaller and subordinate | Apple | [Subscriptions](https://developer.apple.com/app-store/subscriptions/) |
| Offer terms, cost, billing frequency, that it renews automatically; visible without extra taps | Google | [Subscriptions policy](https://support.google.com/googleplay/android-developer/answer/9900533) |
| An annual plan must not show monthly cost most prominently | Google | same |
| Terms of Use and Privacy Policy links in the app and in store metadata | Apple | [Subscriptions](https://developer.apple.com/app-store/subscriptions/), [Schedule 2 §3.8(b)](https://developer.apple.com/support/downloads/terms/schedules/Schedule-2-and-3-English.pdf) (PDF text not readable here; wording taken from search extracts) |
| Privacy policy link in Play Console and in the app | Google | [User data policy](https://support.google.com/googleplay/android-developer/answer/10144311) |
| Restore purchases (or sign in) on the sign-up screen | Apple | [Subscriptions](https://developer.apple.com/app-store/subscriptions/), Guideline 3.1.1 |
| Easy in-app access to an online cancel/manage method | Google (required); Apple (recommended) | Google policy above; [Apple](https://developer.apple.com/app-store/subscriptions/) |
| If there is ever a trial: how long it lasts and the price billed after | Both | both pages above |

Also: subscriptions need ongoing value and must work across the user's devices ([Guideline 3.1.2(a)](https://developer.apple.com/app-store/review/guidelines/)).

## 4) Recommendations, ranked by impact versus effort

1. Enroll in the Apple Small Business Program and the Play 15% tier before the first sale (owner, low effort; about 21% more net per Apple sale than at 30%).
2. Put restore, manage subscription, renewal text and both legal links on the paywall. `store` epic currently lists restore as out of scope (`settings-safety`), which would leave the paywall short of Apple's requirement until then. Low effort, avoids rejection.
3. Launch prices: $0.99 / $2.99 / $1.99 monthly / $14.99 annual, set in the consoles.
4. Starter pack at $0.99 with one non-pack avatar and one non-pack sound. Low to medium effort (one more store product).
5. Plan a regular drop cadence before selling the annual plan. Medium, ongoing.
6. Test $1.99 vs $2.99 monthly once traffic allows. Medium.

## 5) Open questions for the owner

1. **Candidate ADR:** ADR-0028 and the `store` epic say monthly only. Adding an annual plan needs that recorded.
2. How often can new items ship? An annual subscriber is owed a year of them.
3. Are Apple and Google developer accounts eligible for and enrolled in the 15% programs?
4. Do you want local price overrides for lower-income countries, or the stores' automatic conversion? Not researched here.
