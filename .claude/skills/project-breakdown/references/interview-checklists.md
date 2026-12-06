# Interview checklists

Use these to find what the owner didn't mention. Each item is here because its answer changes the graph or the scope. Skip anything the vision, the repo or `INTERVIEW.md` already answers.

## Launch bar candidates (phase 1)

Propose these as a starting point; the owner keeps, edits or drops each one.

- No placeholder, empty or "coming soon" screen anywhere a user can reach.
- Each core loop works end to end on Android and iOS: log → appears on the map → others react → notification → the author comes back.
- A first-run experience that gets a new user to their first log quickly.
- At least one built-in share or invite loop that brings new users.
- Profiles have real content from day one (stats, history, identity).
- Monetization live in its launch form (cosmetic store, rewarded unlocks) and tested end to end.
- Safety: report, block, moderation and age-band rules work.
- Store-safe: listing, privacy labels, data safety form, review-guideline risks handled.
- Stable: crash-free rate and performance targets met on the test devices.
- The voice: every string in the product's humor voice.

## Scope candidates (phase 1)

Ask area by area which are in the MVP. Candidates from the vision, the old mockups and the 0.0.1 app:

| Area | Candidates |
|---|---|
| Logging | location, time, avatar/type, story text, "flavor" rating, intensity, voice recording, hashtags |
| Map | My / Friends / Global filters, clustering, "you are here", map layers, heat or regional counts |
| Detail and social | full detail screen, reactions, comments, follow, user profiles of others, verified badges |
| Identity and progression | profile avatar, stats, streaks, achievements/badges, XP and levels, global/regional rank, challenges, countries marked |
| Growth | share card, invite link, deep links, landing page |
| Monetization | cosmetic store, premium sounds, avatar frames, rewarded unlocks, subscription |
| Notifications | reactions, comments, follows, streak reminders |
| Safety | report, block, privacy zones, visibility per post |

## Journey inventory prompts (phase 1)

For each in-scope feature: which journey does a user do it in? Typical journeys: first run and onboarding · explore the map · log a fart · view and react to a fart · someone else's profile · my profile and progress · social graph · store and cosmetics · settings, privacy and safety · notifications and return.

## Global rules to mine from `planning/` (phase 2)

Look for these with `spec-scout`; ask keep / change / drop for each.

- Privacy: location precision, fuzzing, owner-only precise coordinates, privacy zones.
- Age: minimum age, age bands, what under-18s can and can't do.
- Visibility defaults and how unknown values map.
- Safety and moderation: report, block, content rules.
- Store policy risks: guideline 4.3 framing, user-generated content rules, data safety.
- Monetization hard rules: cosmetics only, what stays free, rewarded-ad rules, no dark patterns.
- What the server must enforce (counters, entitlements, unlocks, caps).
- Voice and tone; map-first launch.
- Analytics and logging: no PII or coordinates.
- Parity: done means Android and iOS.

## Foundation checklist (phase 3)

Confirm each is needed and whether it stands alone or folds into another epic.

- **Design system** (always): visual direction, tokens, type, components, motion, the HTML mockup kit.
- **Art bible** (always, if assets are in scope): style references, prompt templates per asset type, formats and sizes, naming.
- **Navigation shell** rebuilt on the new design (tabs, deep links), if journeys share it.
- **Shared backend systems** used by several journeys: progression counters and leaderboards, follow graph, comments, notification fan-out, sharing.
- **Platform capabilities** new to the app: audio recording and playback, share sheet and share images, haptics.
- **Content and copy**: the voice guide and string catalog, if not part of the design system.
- **Analytics** for the launch-bar metrics, if not covered per epic.

## Signs you've gone too deep

Stop and park it as an open question when you're asking about:
- what a screen shows, its layout, states or copy;
- payloads, schema fields, rules details;
- library choices inside the fixed stack;
- edge cases, error handling, limits and caps;
- prices and exact reward values (unless they add or remove an epic).
