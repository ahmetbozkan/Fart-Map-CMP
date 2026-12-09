# ADR-0031: Launch tab bar: Map · Feed · (💨) · Store · Profile
- Status: Accepted (2026-12-09, owner)
- Date: 2026-12-09
- Supersedes / affects: amends ADR-0020 (four tabs Map | Social | Rank | Profile); `DesignSpecification.md` §9.4

## Context
ADR-0020 (Accepted) set four tabs: Map | Social | Rank | Profile. Breakdown decision 11 (`docs/breakdown/INTERVIEW.md`) and `docs/breakdown/RULES.md` dropped Rank at launch (Map / Feed / Profile), so two authoritative docs disagree. In the `design-system` epic the owner chose a map with a docked center 💨 (log) button. With three tabs that button can't be centered, and an empty Rank tab would be a dead end and a store-review risk (placeholder screens). Store & cosmetics is a launch journey (`20-store`) and a main monetization point.

## Decision
- The bottom bar at launch is **Map · Feed · (💨) · Store · Profile**. Map is the default and launch screen.
- 💨 is a docked center action (it opens Log a fart), not a tab. It pulses its glow, carries a "FART" label and ripples. After ~20 s idle on the map it shows a dismissible "Pressure building?" bubble, at most once per session.
- Rank stays post-launch. Achievements / challenges later arrive as Profile tabs (Challenges / Achievements / Diary), not as a bottom tab.

## Alternatives
- **Three tabs plus center button:** off-center and visually unbalanced.
- **Empty Rank tab:** reverses decision 11; a dead end and a store-rejection risk.
- **Big floating "FART NOW" pill above the bar:** too crowded (owner).
- **Activity tab:** needs an in-app activity list that isn't in launch scope.

## Consequences
- ADR-0020's tab list is amended. RULES.md "tabs are Map / Feed / Profile" becomes Map / Feed / Store / Profile plus the center log action. `DesignSpecification.md` §9.4, §10 and §16 are updated (2026-12-09).
- `explore-map` (owns the app shell) builds this bar. `store` provides the Store tab screen.
- The idle nudge must stay dismissible and once per session (no dark patterns, RULES.md).
