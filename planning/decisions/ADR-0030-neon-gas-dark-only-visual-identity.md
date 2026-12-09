# ADR-0030: Neon Gas, a dark-only visual identity
- Status: Accepted (2026-12-09, owner)
- Date: 2026-12-09
- Supersedes / affects: `planning/design/DesignSpecification.md` §2–§4, §12 (motion); no ADR

## Context
The `design-system` epic rebuilds the UI on a new system. The spec describes light ("warm paper") and dark ("deep indigo") themes in amber and teal, with Inter and JetBrains Mono, and subtle 200–300 ms motion. The owner compared three dark directions (`docs/breakdown/epics/01-design-system/mockups/directions.html`) and chose Neon Gas, which carries over the old mockups, then the layouts in `mockups/neon-picks.html`. Strings also need to be ready for translation (launch bar: "localized").

## Decision
1. **Dark only** at launch. No light theme and no system light/dark switch.
2. **Neon Gas palette:** near-black base (`#08090A`, surfaces `#121512` / `#1B201B`), neon green primary `#7CFF3A`, lime secondary `#E9FF4A`, and a five-step flavor scale (Fresh → Lethal: `#5BE4FF`, `#7CFF3A`, `#E9FF4A`, `#FFA530`, `#FF3B6B`). Exact roles are set in the tokens chunk.
3. **Type:** the Material 3 typography roles (size, weight, line height, tracking) with three font-family slots: display (condensed), body and numeric (mono). Each slot uses the platform default until the owner picks families.
4. **Caps:** uppercase only for short display roles (screen titles, CTAs, badges, stats), applied in the component with locale-aware uppercasing (Turkish i → İ). Body and long text stay mixed case.
5. **Glow** only on key accents: primary CTA / 💨 button, selected states, your own marker, success moments. Everything else stays flat.
6. **Motion:** snappy 150–250 ms with springy overshoot on taps, plus one celebration burst (puff + haptic) on logging and reacting. The OS reduced-motion setting always turns these off.
7. **Accessibility** stays as in the spec §13: 200 % font scale, 4.5:1 contrast, 48 dp targets, nothing conveyed by color alone.
8. **Strings:** Compose Resources stays the single UI catalog for both platforms. OS-owned strings get small native catalogs: iOS `InfoPlist.xcstrings` (permission prompts), Android `res` (notification channels, app name). Store listing copy lives with the store-listing work.

## Alternatives
- **Light + dark, amber/teal (current spec):** cheapest to build and safest, but the least distinctive, and it doubles design and QA work.
- **Sticker Bomb:** the most shareable, but busy, and it needs custom outline modifiers plus an art bible built around outlines.
- **Fixed font families now:** deferred by the owner. The slots make the swap a single change.
- **One generated string catalog, or native per platform:** custom tooling, or every string duplicated and the shared Compose UI broken.

## Consequences
- `DesignSpecification.md` §2–§4, §7, §12, §15 and §16 are rewritten to this system (2026-12-09). Tokens live in `core/design` and `docs/breakdown/design/kit.css`.
- Glow needs a custom blurred shadow modifier that works on Android and iOS (Skia).
- Revisit if store reviewers or users report readability problems, or if a light theme is requested after launch.
