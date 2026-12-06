# Competitor and virality scan (short), 2026-12-06

Scope: a short scan (5 searches). Claims marked (est.) are my judgment or general knowledge, not verified in this scan. Access date for all URLs: 2026-12-06.

## 1) Competitors and analogues

- **Poop Map (closest analogue).** Launched 2013, charted in Feb 2021 after one TikTok video (~5M views) brought hundreds of thousands of new users a day ([Wikipedia](https://en.wikipedia.org/wiki/Poop_Map), [tag24](https://tag24.com/internet/poop-map-app-causes-a-stink-on-tiktok-1854957)). The Huxiu analysis cites SimilarWeb: US iOS downloads rose more than 11x that month ([Huxiu](https://m.huxiu.com/article/416757.html)). Android: ~1.5M installs, trend declining ([AppGoblin](https://appgoblin.info/apps/net.poopmap)). iOS rating 4.8 from ~62K ratings ([App Store](https://apps.apple.com/us/app/-/id1303269455)).
  - Features: pin where you dropped, calendar, streaks, stats, countries logged, widgets, Siri, Watch, friends and a friends map, leagues (join, search, share), likes, achievements, sharing pins to Instagram/TikTok.
  - Monetization: free plus IAP. Pro unlocks stickers, pin colors, icons, 30-day and 1-year rankings, translated comments, and "who flushed your toilet". Also a $1.99 pin-color picker, a $1.99 sticker pack and a $2.99 ad removal (same App Store listing). Ad removal and a "who reacted" reveal are not options for Fart Map: banners are banned, and gating reactions or social info collides with the hard rules. Check each against Monetization.md §2.
- **Poop-tracker clones** (iPoop: head-to-head "poop-offs" and trophies; PoopMates: premium global leaderboard; Poopie: social bathroom app). They show the category copies Poop Map's pattern of league plus leaderboard plus premium cosmetics ([App Store: iPoop](https://apps.apple.com/us/app/id723140052), [PoopMates](https://apps.apple.com/app/id6758252235)). Traction not found.
- **Fart sound/prank apps** (est.): large install volume from search demand, monetized by ads and subscriptions, low retention, no social graph. This is the saturated category for Apple 4.3. Not verified in this scan.
- **Zenly / BeReal** (est., not researched): both won through a tight friend graph and a daily ritual, not a novelty hook. Zenly was shut down by Snap in 2022. Their lesson is that location-social needs friends, which a cold map lacks.

Takeaway: Poop Map's install spike came from one organic TikTok. Its retention and revenue came from the social layer (friends, leagues, stats) and cosmetic Pro. The Android decline suggests the spike did not hold without ongoing content.

## 2) What drives virality, top 5 (evidence is thin; ranked by Poop Map evidence first, then judgment)

1. **Short-video content hook, creator-led.** Strongest evidence: Poop Map's whole surge. Fart Map's log, marker, reaction loop is filmable. Seed with creators and the owner's own account.
2. **Shareable card to Stories/TikTok/WhatsApp.** Huxiu notes users shared pins to Instagram/TikTok. Already planned (SHARE-01-lite).
3. **Leagues / group competition.** Poop Map and clones all build it; it forces a user to invite friends. Evidence is "category consensus", not measured effect.
4. **Friends map and invite loop** (needs the follow graph; SOCIAL-03). Zenly-style (est.).
5. **Streaks and stats.** Retention driver rather than acquisition (est.). Leaderboards ride on the same data.

Sound-based virality (est.): audio clips posted to TikTok are likely a content multiplier for a fart theme, but I found no evidence in this scan.

## 3) Store-policy risks

- **Apple 4.3 spam.** The scan could not retrieve the full 4.3 text; the only fragment was about duplicate bundle IDs per city. Growth.md §2 asserts that fart apps are named as saturated, so re-read the official page before submission ([Apple guidelines](https://developer.apple.com/app-store/review/guidelines/)). Poop Map being live for years suggests the "social map with real features" framing passes (est.).
- **Apple 1.2 UGC.** Requires filtering objectionable material, a report mechanism with timely responses, and the ability to block abusive users; Apple's 2025-26 update adds nonconsensual intimate imagery, including AI-generated ([Apple news](https://developer.apple.com/news/?id=vvzx6cul)). Forum claims of a 24-hour response expectation are unverified.
- **Google Play UGC.** Requires terms acceptance before creating UGC, an objectionable-content definition, moderation suited to the content, in-app report and block, and timely action ([Play policy](https://support.google.com/googleplay/android-developer/answer/9876937?hl=en)).
- **Age rating.** Growth.md says 12+/Teen with a 13+ band, but the owner brief says 18+. Poop Map's own listing varies by storefront (9+ in IE/IS, 17+ in AU) ([App Store AU](https://apps.apple.com/au/app/id1303269455?l=en-au)). Pick the rating from the questionnaire answers, not by guess. A 17+/18+ rating does not remove the 1.2 duties. It would conflict with the 13-17 band in ADR-0023, so that is an owner question.

## 4) Must-have at launch vs later (growth view)

Must-have: share card plus landing page and deep links; report/block/terms; seeded official markers and aggregated counts; one-city launch; a filmable log-to-reaction flow; push permission after first log; ASO listing positioned as a social map; ratings prompt.

Can wait: leagues (build right after the friends graph; highest-ranked retention-plus-invite feature, so do not defer past Phase 2); streaks and stats (cheap, add early if time); Pro subscription; translated comments; widgets/Watch/Siri; sound clip export (candidate, test with TikTok content first).

Candidate ADRs: age-rating target (18+ vs 13+ band); whether a league feature moves into Phase 1 scope.

## Open questions for the owner
1. Is the audience 18+ only or the 13+ band in ADR-0023? It decides the store rating.
2. Will the owner post short videos from launch week, and is there a creator budget?
3. Should leagues be pulled forward, given they are the main Poop Map-style invite mechanic?
