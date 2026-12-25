# Global rules

Kept from `planning/` in the breakdown (2026-12-06, decisions 13–16 in `INTERVIEW.md`). They hold across every epic. Paths are under `planning/`.

## Privacy and location
- Public farts carry only fuzzed coordinates (geohash-6 cell centre + deterministic jitter); precise coordinates live in `farts/{id}/private/location`, author-only. (ADR-0019; architecture/Security.md §6)
- Hour-granular public time, no publication delay, no "live now"; changing this needs a superseding ADR. (ADR-0019)
- No location-history collection. (ADR-0019)
- Ad requests never carry location. (ADR-0017; product/Monetization.md §5)
- Location is foreground-only and asked at the first "center on me", never at launch. (product/Scope.md §4; product/Growth.md §2)

## Age and visibility
- Minimum age 13, self-declared, stored as a band (`AGE_13_17` / `AGE_18_PLUS`), never a date of birth; under-13 blocked, guests included. (ADR-0018, ADR-0025; architecture/DataContracts.md §3.1) **Kept over the owner's "18+" audience note: decision 13.**
- 13–17 can never post PUBLIC, enforced in rules; a missing account doc means no PUBLIC. (ADR-0023)
- Minors never appear in discovery. (product/SocialSystems.md)
- Visibility tiers are exactly Public / Followers / Private; unknown values read as PRIVATE, writes reject them. (ADR-0010; architecture/LocalData.md)
- **Default at launch: adults PUBLIC, 13–17 FOLLOWERS, last-used wins.** The ADR-0023 switch to FOLLOWERS for everyone once the follow graph ships is dropped (decision 15, ADR-0029).
- Following lists are private by default. (ADR-0012)

## Safety and moderation
- Report and block on every social surface. (product/ContentSafety.md §4)
- Auto-hide at 3 distinct reporters; `MINOR_SAFETY` reports reviewed first. (ADR-0015; DataContracts)
- Minor-safety, legal and precise-location items go to human review; agents never ship those decisions alone. (ContentSafety §5)
- Hard lines: sexual content involving minors, harassment, doxxing, illegal content. Humor is "laughing with the absurd", never aimed at a person. (ContentSafety §6)

## Store policy
- Apple 4.3: pitch Fart Map as a social map game; sounds are secondary; no placeholder UI or empty map at review. (Growth.md §2–3)
- UGC (Apple 1.2, Google Play): terms acceptance, banned-term filter, report, block, timely action, published contact. (Growth.md §2)
- In-app account deletion plus a web URL for Google Play. (features/privacy.md)
- Sign in with Apple ships at launch, on iPhone only (`first-run` decision 5), because Google sign-in is offered (App Store 4.8). (Growth.md §2; decision 12)
- Privacy labels and Data Safety are generated from the data map at release. (Growth.md §2)
- Review prompt never after an error, at most once per 90 days. (Growth.md §3)

## Monetization
- Cosmetics only. Logging, the map, reactions and safety tools stay free. (Monetization.md §2)
- No XP, rank, achievements or leaderboard advantage for sale. (Monetization.md §2; Product.md §3)
- Rewarded ads: opt-in, single-use (one action), 3/day cap enforced server-side from Remote Config; avatars and sounds only (never voice or marker themes). (ADR-0017, ADR-0024; Monetization.md §5)
- No banners, no interstitials, no ad as a transition. (Monetization.md §5)
- No dark patterns: no countdowns, fake scarcity or shaming copy. (Monetization.md §2)
- Locked items stay visible and open a bottom sheet; no auto-paywall. Starter pack once, after the first log, never in onboarding, dismissible. (Monetization.md §3; ADR-0024)
- iOS Apple IAP, Android Play Billing, both via RevenueCat; prices only in offerings. (ADR-0016, ADR-0024)
- **Subscription at launch:** one cheap all-access sub (monthly or annual) (every cosmetic now and future + supporter badge); never XP, rank or extra logs. Replaces ADR-0024's "Phase 2, 20+ items" gate (decision 8, ADR-0028).

## Server authority
- Rules enforce visibility, including PUBLIC only for `AGE_18_PLUS`. (DataContracts §5; Security §5)
- Entitlements come only from the server mirror; the client never grants an unlock. Unlock tokens are issued only by the SSV callback, single-use, consumed server-side. (ADR-0016, ADR-0017)
- Callables use `request.auth.uid` only; App Check enforcement is release-blocking. (Security §6; ADR-0015)
- Reports live in a restricted collection; reporter identity is never public. Default-deny, fail closed. (Security §2, §6)

## Voice and product
- Humor in every label, empty state, error, notification and monetization string. Edgier PG-13 with clear-first strings for safety, privacy, account and money. (Product.md; Monetization.md §2; `planning/design/VoiceGuide.md`)
- The map is the launch screen; the feed is never the default; every feed item has "View on Map". (Product.md §3)
- Onboarding and visibility copy say "your exact spot stays private". (ADR-0023)

## Data and logging
- Never log tokens, keys, precise coordinates, raw private text, signed URLs, receipts or reporter identity. (architecture/Observability.md; Security §9)
- Analytics are behavioural milestones with ids and categories only; location only as coarse keys. (Observability §6, §11)
- Crash and usage analytics are opt-in for every age band; ads consent (UMP/ATT) is separate. (features/privacy.md; ADR-0017)

## Accounts
- Providers: Google, Apple, guest (anonymous) only. Guests are full sessions; linking keeps the uid; signing out a guest needs confirmation. (ADR-0018)
- Deletion removes (not anonymizes) the user's farts, reactions, blocks, filed reports, entitlements, tokens and profile; a second pass runs after token expiry. Local cache cleared on sign-out. (features/privacy.md; Security §2)

## Definition of done
- A feature is done only when it behaves the same on Android and iOS (UX may follow platform conventions). (Architecture.md)
- A journey epic is done after the owner's Android + iOS journey test and its launch-bar items are met.

## Retired by the launch scope
- The Phase 1–5 gating order (Scope.md §2, §8) is replaced by the launch bar and the epic graph.
- The Rank tab and leaderboard teaser (ADR-0020) are gone; the bar is Map · Feed · (💨 log) · Store · Profile (ADR-0031).
