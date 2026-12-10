# Design system

| | |
|---|---|
| ID | `design-system` |
| Kind | Foundation |
| Size | M |
| Wave | 1 |
| Depends on | none |
| Unlocks | `art-bible`, `explore-map` |
| Launch bar | Core loop, no dead ends; Store-safe, stable, voiced |
| Status | Owner test |

## Goal
2-3 visual directions as HTML mockups, owner picks one, then tokens, type, components, motion and the phone-frame mockup kit in Compose and HTML. Includes the voice guide and a localizable string catalog for Android and iOS.

Done when: Every journey can build screens from the Compose components, mock up with the HTML kit, and add strings that are ready for translation.

## Journey
n/a

## Screens
- 2–3 visual directions as HTML mockups (map, detail, log, profile), owner picks one
- Compose tokens (color, type, spacing, shape, motion) and core components (buttons, cards, sheets, tab bar, chips, inputs, reaction bar, locked-item badge)
- HTML phone-frame mockup kit matching the Compose components
- Voice guide (do/don't, examples) and a localizable string catalog for Android and iOS

## Chunks
| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Directions as HTML mockups → Neon Gas + layout picks | design | M | Done (2026-12-09) |
| 2 | Tokens in Compose + `docs/breakdown/design/kit.css` tokens (color, type roles, spacing, shape, glow, motion) | shared | M | Done (2026-12-09, #71) |
| 3 | Core components: `docs/breakdown/design/components.html` (owner approves), then Compose | shared | L | Done (2026-12-10, #73) |
| 4 | Voice guide + translation readiness (native catalogs, string audit) | shared | M | Done (2026-12-10, #74; voice: edgier PG-13, `planning/design/VoiceGuide.md`; readiness: `planning/architecture/Localization.md`, `scripts/check-strings.sh`) |
| 5 | Close: launch-bar check, `test-plan.md` | close | S | Owner test (2026-12-10) |

Chunk 3 component list: buttons (primary with glow, secondary, text), docked 💨 center action, 5-slot bottom bar, HUD top bar, segmented control, chips, cards, stat card, bottom sheet (rich detail sheet), nearby carousel card, inputs/text field with counter, flavor stepper, intensity slider, reaction bar, sound player row, avatar + locked-item badge, collection row/tile, diary list item, map marker / cluster / "you are here", idle nudge bubble, loading / empty / error states.

## Design decisions (2026-12-09, owner)
Recorded as ADR-0030 (identity) and ADR-0031 (tab bar), both accepted 2026-12-09.
- **Dark only.** No light theme at launch.
- **Neon Gas:** near-black base, neon green `#7CFF3A`, lime `#E9FF4A`, flavor scale Fresh→Lethal `#5BE4FF` `#7CFF3A` `#E9FF4A` `#FFA530` `#FF3B6B`.
- **Type:** M3 typography roles; three family slots (display condensed, body, numeric mono), platform default until the owner picks families.
- **Caps** only for short display roles (titles, CTAs, badges, stats), locale-aware uppercasing.
- **Glow** only on key accents (primary CTA / 💨, selected states, own marker, success moments).
- **Motion:** snappy 150–250 ms, springy taps, one celebration burst (puff + haptic) on log and react; reduced motion respected.
- **Accessibility** per `DesignSpecification.md` §13 (200 % type, 4.5:1, 48 dp, not color alone).
- **Strings:** Compose Resources is the UI catalog; iOS `InfoPlist.xcstrings` and Android `res` only for OS-owned strings.
- **Tab bar:** Map · Feed · (💨) · Store · Profile. 💨 is a docked center action with breathing glow, "FART" label and ripple; after ~20 s idle on the map a dismissible "Pressure building?" bubble, once per session.
- **Reference layouts** (`mockups/neon-picks.html`; screen epics refine them): Map = HUD top bar (avatar, streak, total, LIVE, settings) + My / Friends / Global + nearby carousel; Log = one dense page; Detail = rich bottom sheet; Profile = header + stat grid, collection row, Diary (Challenges / Achievements / Diary tabs when progression ships).
- **Accepted reference (start here):** `docs/breakdown/design/reference.html`, everything approved in one page.
- Mockups: `mockups/directions.html` (3 directions), `mockups/neon-layouts.html` (layout variants), `mockups/neon-picks.html` (picks).

## Launch-bar check (close, 2026-12-10)
- **Core loop, no dead ends:** this epic's part is met. The Compose components cover every screen in the core loop, the HTML kit covers the mockups, and the dev gallery has no dead ends (back returns to Settings). The screens themselves are rebuilt in the journey epics.
- **Store-safe, stable, voiced:**
  - *Voiced* is met for the foundation: the voice guide, the strings rule, and the check in `verify`.
  - *Localized* is ready but not translated: there are catalogs on both platforms and English only. Translations are owned by `launch-readiness`.
  - Store safety and stability are owned by other epics.
- **Open:** the font families for the three type slots (an owner decision; platform defaults until then).
- Owner test plan: `test-plan.md`.

## Builds on
- Existing Compose resources (289 English strings) and theme code in `shared`

## Out of scope
- Screen designs (each journey's screen sessions)
- Asset style (`art-bible`)

## Rules that apply
- Voice: humor in every string
- Map-first
- Parity: same behavior on Android and iOS

## Decisions from the breakdown
- Existing UI is rebuilt fresh on this system (owner, before the breakdown)
- Localization plumbing lands here; the translation pass is in `launch-readiness` (decision 18)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
- Font families for the three slots (owner, later).
