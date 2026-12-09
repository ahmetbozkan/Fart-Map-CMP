# Fart Map: Breakdown to launch

> Created with project-breakdown on 2026-12-06. Starting context for the epic sessions, not a living spec: each epic's folder holds its real decisions and mockups. Decisions log: `INTERVIEW.md`.

## Vision
Fart Map is a humor-first social map: people log fart moments on a shared map, react to each other, and build a funny identity. It is made to spread on TikTok, Reels and Shorts through creator videos and a branded share card. It earns money as a freemium app: cosmetics, opt-in rewarded ads and a cheap monthly all-access subscription. Solo developer, Android and iOS together, worldwide, as many languages as possible, launch target 1–2 months (flexible).

## Launch bar
- [ ] **Core loop, no dead ends:** log → on the map → others react → push → the author returns, on Android and iOS; no placeholder or "coming soon" screen. (`explore-map`, `first-run`, `log-fart`, `fart-detail`, `push-ios`, `my-profile`, `feed`, `other-profiles`, `follow-graph`)
- [ ] **Share card:** a fart can be shared as a branded image card to Stories/TikTok, with a link back. (`share-fart`)
- [ ] **Monetization and safety live:** store with 1 free + a few paid avatars/sounds, each rewarded-ad unlockable; monthly all-access sub with supporter badge; tested end to end. Report, block, moderation work. (`owner-store-setup`, `monetization-plumbing`, `store`, `fart-detail`, `settings-safety`)
- [ ] **Store-safe, stable, voiced:** listing, privacy labels and data safety, 4.3 and UGC risks handled, Sign in with Apple, crash-free target, fast first run, every string in the voice, localized. (`owner-apple`, `first-run`, `design-system`, `assets-*`, `launch-readiness`)

## Scope
**In the MVP**
- Logging: location, time, avatar/type, story, flavor, intensity, visibility (today's set).
- Map: My / Friends / Global tabs, clustering, you-are-here, preview sheet.
- Social: full detail screen, reactions, follow graph, other users' profiles, followers/following, Feed (nearby + followed).
- Identity: profile with daily streak, totals, countries marked, my farts, edit profile.
- Growth: share card.
- Monetization: small cosmetic store (avatars/pins, sounds), rewarded unlocks, monthly all-access sub + supporter badge, starter pack.
- Notifications: reaction and new-follower pushes on both platforms.
- Safety and accounts: report, block, visibility, fuzzed location, Google / Apple / guest, age gate 13+, account deletion.
- Tabs: Map / Feed / Profile.

**Post-launch**
- Voice recording: L-sized with storage and audio moderation.
- Hashtags: only worth it with browsing/search.
- Heat / regional counts, map layers: nice to have, not on the bar.
- Comments: a backend system plus text moderation.
- Verified badges: manual, low launch value.
- Leaderboards: need ranking aggregation and anti-abuse first.
- Achievements, XP / levels / challenges: rule engine, tuning and badge art.
- Profile frames, share-card themes: more cosmetic types after launch.
- Streak reminder, "friend posted" pushes: scheduling and fan-out cost.
- Privacy zones: public pins are already fuzzed.
- Invite deep link / landing page: the share card comes first.

## Existing foundations
Kept and extended: KMP architecture (`shared` / `firebaseData` / `umbrella` / shells), Koin, typed routes, StateViewModel, offline cache; Firestore collections for users, farts (with private precise location and reactions), blocks, reports, stats, cosmetics, entitlements and unlock tokens; Cloud Functions for location projection, stats, reaction counters and push, reports, devices, account linking and deletion; anonymous + Google auth with linking; FCM on Android; typed analytics + Crashlytics with consent; CI for Android, iOS (macOS), backend, deploys. **Existing UI is rebuilt fresh** on the new design system. Missing today: Apple sign-in, iOS push, RevenueCat/AdMob code, follow graph, share images, localization beyond English.

## Global rules
See `RULES.md`. Headlines: fuzzed public location, precise coords owner-only; 13+ with teens never PUBLIC; launch default adults PUBLIC / teens FOLLOWERS; cosmetics only, nothing core paywalled, no banners or interstitials, rewarded ads single-use with a 3/day server cap; the server is authoritative; humor in every string; map-first; done means Android and iOS.

## Journeys and screens
| Journey epic | Screens it builds | Screens it extends |
|---|---|---|
| `explore-map` | App shell + tab bar, Map, preview sheet | — |
| `first-run` | Welcome + sign-in, age gate, terms | — |
| `log-fart` | Log screen, avatar/sound picker sheet, confirmation, notification primer | — |
| `fart-detail` | Fart detail, report sheet | preview sheet (open detail) |
| `share-fart` | Share card render, share preview | Fart detail (share button) |
| `my-profile` | My profile, edit profile | — |
| `feed` | Feed | — |
| `other-profiles` | Followers/following list | Profile screen (someone else's), Fart detail (author tap), Map (Friends tab data) |
| `store` | Store/wardrobe, unlock sheet, paywall, starter pack sheet | Picker sheet (buy), profile and detail (supporter badge) |
| `settings-safety` | Settings, blocked people, deletion flow, legal | — |

## Waves
| Wave | Epics (parallelizable) |
|---|---|
| 1 | `design-system` (Foundation, M), `follow-graph` (Foundation, M), `owner-apple` (Owner, S), `owner-store-setup` (Owner, S) |
| 2 | `art-bible` (Foundation, S), `monetization-plumbing` (Foundation, M), `explore-map` (Journey, M) |
| 3 | `fart-detail` (Journey, M), `first-run` (Journey, M), `log-fart` (Journey, M), `assets-avatars` (Assets, S), `assets-brand` (Assets, S), `assets-sounds` (Assets, S) |
| 4 | `push-ios` (Foundation, S), `feed` (Journey, S), `my-profile` (Journey, M), `share-fart` (Journey, M) |
| 5 | `other-profiles` (Journey, M), `settings-safety` (Journey, M), `store` (Journey, L) |
| 6 | `launch-readiness` (Foundation, M) |

**Critical path:** `design-system` → `explore-map` → `fart-detail` → `my-profile` → `store` → `launch-readiness`.
**Gated by the owner:** `owner-apple` gates `first-run` and `push-ios`; `owner-store-setup` gates `monetization-plumbing` (and so `store` and `settings-safety`); the three assets batches (generated by the owner) gate `launch-readiness`.

## Epic index
| # | Epic | Kind | Size | Wave | Depends on | Unlocks | Status |
|---|---|---|---|---|---|---|---|
| 01 | [Design system](epics/01-design-system/epic.md) | Foundation | M | 1 | — | `art-bible`, `explore-map` | Building |
| 02 | [Follow graph](epics/02-follow-graph/epic.md) | Foundation | M | 1 | — | `feed`, `other-profiles` | Not started |
| 03 | [Apple account setup](epics/03-owner-apple/epic.md) | Owner | S | 1 | — | `first-run`, `push-ios` | Not started |
| 04 | [Store, RevenueCat and AdMob setup](epics/04-owner-store-setup/epic.md) | Owner | S | 1 | — | `monetization-plumbing` | Not started |
| 05 | [Art bible](epics/05-art-bible/epic.md) | Foundation | S | 2 | `design-system` | `assets-avatars`, `assets-sounds`, `assets-brand` | Not started |
| 06 | [Monetization plumbing](epics/06-monetization-plumbing/epic.md) | Foundation | M | 2 | `owner-store-setup` | `store`, `settings-safety` | Not started |
| 07 | [Explore the map](epics/07-explore-map/epic.md) | Journey | M | 2 | `design-system` | `first-run`, `log-fart`, `fart-detail` | Not started |
| 08 | [View and react](epics/08-fart-detail/epic.md) | Journey | M | 3 | `explore-map` | `push-ios`, `share-fart`, `my-profile`, `feed` | Not started |
| 09 | [First run](epics/09-first-run/epic.md) | Journey | M | 3 | `explore-map`, `owner-apple` | `launch-readiness` | Not started |
| 10 | [Log a fart](epics/10-log-fart/epic.md) | Journey | M | 3 | `explore-map` | `store` | Not started |
| 11 | [Assets: fart avatars and pins](epics/11-assets-avatars/epic.md) | Assets | S | 3 | `art-bible` | `launch-readiness` | Not started |
| 12 | [Assets: icon and illustrations](epics/12-assets-brand/epic.md) | Assets | S | 3 | `art-bible` | `launch-readiness` | Not started |
| 13 | [Assets: fart sounds](epics/13-assets-sounds/epic.md) | Assets | S | 3 | `art-bible` | `launch-readiness` | Not started |
| 14 | [Push on iOS and push routing](epics/14-push-ios/epic.md) | Foundation | S | 4 | `owner-apple`, `fart-detail` | `launch-readiness` | Not started |
| 15 | [Feed](epics/15-feed/epic.md) | Journey | S | 4 | `fart-detail`, `follow-graph` | `launch-readiness` | Not started |
| 16 | [My profile and progress](epics/16-my-profile/epic.md) | Journey | M | 4 | `fart-detail` | `other-profiles`, `store`, `settings-safety` | Not started |
| 17 | [Share a fart](epics/17-share-fart/epic.md) | Journey | M | 4 | `fart-detail` | `launch-readiness` | Not started |
| 18 | [Other people](epics/18-other-profiles/epic.md) | Journey | M | 5 | `my-profile`, `follow-graph` | `launch-readiness` | Not started |
| 19 | [Settings and safety](epics/19-settings-safety/epic.md) | Journey | M | 5 | `my-profile`, `monetization-plumbing` | `launch-readiness` | Not started |
| 20 | [Store and cosmetics](epics/20-store/epic.md) | Journey | L | 5 | `monetization-plumbing`, `my-profile`, `log-fart` | `launch-readiness` | Not started |
| 21 | [Launch readiness](epics/21-launch-readiness/epic.md) | Foundation | M | 6 | 10 epics (see graph) | — | Not started |

## Global open questions
- Empty-map problem at launch: seeded official markers, one-city soft launch or worldwide at once? (growth scan; settle in `explore-map`, confirm in `launch-readiness`).
- Creator/short-video plan for launch week (growth scan): owner's marketing call, outside the app.
- Block both ways vs blocker-only (first of `follow-graph` / `other-profiles` / `settings-safety` to reach it).
- Daily log cap and streak qualifier (conflicts in `planning/`; `log-fart` / `my-profile`).
- ADR-0030 (Proposed): Neon Gas dark-only visual identity (`design-system`).
- ADR-0031 (Proposed): tab bar Map · Feed · (💨) · Store · Profile, amends ADR-0020 (`design-system`, `explore-map`).

## Viewing the graph
Open `graph.html` in a browser. After editing `graph.json`, regenerate:
`python3 .claude/skills/project-breakdown/scripts/build_graph.py docs/breakdown/graph.json`

## Starting an epic
Run the `epic` skill with the epic id: `/epic <id>` (it starts in `frame` mode for a new epic, then continues with the next open chunk).
