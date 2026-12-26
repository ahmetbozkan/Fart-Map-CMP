# App shell + tab bar

| | |
|---|---|
| Epic / chunk | `explore-map` / 3 |
| Size | M |
| Mockup | `mockups/app-shell.html` (approved 2026-12-12) |
| Status | Done (#78) |

## Purpose
The frame around every tab: session past the age gate → shell (Map first) → tabs, the 💨 log action, pushed full screens, app-wide dialogs and snackbars.

## Decisions
- Bar: `FartNavBar` with **Map · Feed · 💨 · Store · Profile** (ADR-0031); Map is the default. Stand-in glyph icons until the art bible; plain labels (Map, Feed, Store, Profile).
- Interim tab content: Feed → today's Social screen, Profile → today's Profile screen, **Store → today's Wardrobe screen** until `feed` / `my-profile` / `store` rebuild them. Profile's "Wardrobe" entry switches to the Store tab. Rank is deleted. (Amends journey decision 8: the bar needs four tabs to keep 💨 centered.)
- 💨 from any tab: switch to Map, open Log a fart from the map's last camera; after logging the user lands on the map with the new fart. Light haptic on press. Glow, ripple and "FART" label; motion off under reduced motion.
- Idle nudge "Pressure building?" above 💨: after ~20 s with no map interaction, only on the Map tab, at most once per session, dismissible (ADR-0031). Never in the first session on the map, which has its own hint (`first-run` first-map.md).
- Reselecting the current tab pops it to its root; on Map it does nothing.
- Back: within the tab's stack; a non-Map tab's root → Map; Map → leave the app.
- Pushed full screens (Log a fart, Settings, Blocked people, component gallery) hide the bar. The map draws under the bar's transparent top edge where 💨 rises.
- No badge dots at launch (no activity list to point to).

## States
| State | What the user sees |
|---|---|
| Map tab (default) | Map, bar with Map selected, 💨 breathing |
| Other tab | Its screen, that tab selected; 💨 still available |
| Pushed screen | Full screen, no bar |
| Idle on map | Nudge bubble above 💨 (once per session) |
| App-wide prompts | Consent, link nudge or notification soft-ask dialog (one at a time, existing logic) |
| Write rejected / logged | Snackbar above the bar (existing logic) |

## Data and backend
- None new. Tab back stacks are in-memory; the existing hand-offs to the map (deep link `FartLink`, `MapCamera` from Feed, `LoggedFart` from Log) stay.

## Monetization and safety
- Store tab is the cosmetics entry; nothing on the map or bar sells (ADR-0024). The nudge is dismissible and once per session (no dark patterns).

## Analytics
- No new events (`map_viewed` already fires on the map).

## Accessibility
- Tabs announced "Map, 1 of 4" etc.; 💨 has a content description; touch targets ≥ 48 dp.

## Existing code
- Kept: `MainShellViewModel`, `ShellEffects` dialogs and snackbars, `DeepLinkInbox` hand-off, `switchTab` per-tab stacks, routes for pushed screens.
- Rebuilt: the bar (`FartNavBar` + `LogFartAction` + `IdleNudgeBubble` replace Material `NavigationBar`), `TabRoute` set (Map, Feed, Store, Profile), Wardrobe moves from pushed route to the Store tab, Rank feature removed.

## Out of scope
- Rebuilt Feed, Store, Profile screens (their epics). Real tab icons (art bible / assets).

## Build notes
- Open for the build: how the map reports "idle" to the shell (a callback or shared state), and the exact padding so the map draws under the bar's top edge.
