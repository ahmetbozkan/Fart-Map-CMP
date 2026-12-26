# Design Specification: Fart Map

> **Authority level:** Master design specification. All design tokens, components, and screen layouts derive from this document.
> Upstream: `product/Product.md`, `product/features/`.
> Downstream: all screen-level design files, all Compose Multiplatform UI code, all accessibility decisions.
> **When any downstream design artifact conflicts with this document, this document wins.**

---

## Contents

1. [Product Overview](#1-product-overview)
2. [Design Language](#2-design-language)
3. [Theme System](#3-theme-system)
4. [Typography System](#4-typography-system)
5. [Spacing System](#5-spacing-system)
6. [Shape System](#6-shape-system)
7. [Elevation System](#7-elevation-system)
8. [Iconography](#8-iconography)
9. [Component Library](#9-component-library)
10. [Navigation Architecture](#10-navigation-architecture)
11. [Screen Specifications](#11-screen-specifications)
12. [Motion & Animation](#12-motion--animation)
13. [Accessibility](#13-accessibility)
14. [Responsive Behavior](#14-responsive-behavior)
15. [Compose Implementation Notes](#15-compose-implementation-notes)
16. [Consistency Rules](#16-consistency-rules)

---

## 1) Product Overview

### App purpose

Fart Map is a location-based social entertainment application. Users log fart moments anchored to real-world locations, and those moments appear as playful markers on a shared map. The map becomes a living, funny social canvas where users explore, react, compete, and build identity.

### Target audience

- **Primary:** 18–34 year-olds who enjoy humor apps, meme culture, and light social competition
- **Secondary:** Friend groups looking for a shared inside-joke platform
- **Anti-personas:** Users seeking serious social networking, productivity tools, or professional networking

### Primary user goals

1. Log a funny moment quickly and see it appear on the map (<60s first-time flow)
2. Explore the map and discover funny content near them
3. React to and engage with followed users' and strangers' content
4. Build personal identity through activity, style, and progression
5. Share funny moments outside the app

### Key user flows

1. **Open → Map → Log → See:** User opens app, sees the map, taps to log, fills a fast form, submits, marker appears immediately
2. **Explore → Discover → React:** User pans the map, sees markers, taps one to see details, reacts or comments
3. **Profile → History → Identity:** User views their profile, sees accumulated stats, history, and reputation
4. **Social → Follow → Feed:** User discovers another user, follows them, sees their content in a feed

### Design principles

| Principle | Explanation |
|---|---|
| **Playful but polished** | The app is about farts, but the design is not childish. Humor lives in content, not in broken UI. Every interaction feels intentional. |
| **Map-first** | The map is the product center, not the feed. The map occupies maximum screen space. Navigation never obscures the map unnecessarily. |
| **Fast and frictionless** | The core action — logging a fart — must be completable in under 60 seconds on the first session. The design removes every non-essential tap. |
| **Warm and welcoming** | Colors, shapes, and micro-interactions feel friendly and approachable. The app invites play, not performance. |
| **Confident whitespace** | Content breathes. Information density is low. Every element earns its place on screen. |
| **Privacy-respecting** | Sensitive controls (visibility, location precision) are visible but not intrusive. The safe option is always the default. |

---

## 2) Design Language

### Design inspiration

The visual language draws from three sources:
- **Modern Material 3** — foundation for layout, motion, and component behavior
- **Arcade / neon night** — the map at night: near-black canvas, radioactive neon-green accents with glow, condensed display type (ADR-0030)
- **Internet-native humor culture** — sticker-like avatars, meme-friendly typographic moments, reaction GIF-like interaction patterns

### Visual personality

```
Playful ──────────────────────────────────── Professional
    ●                                      ○
  Fart Map                             Banking app

Warm ────────────────────────────────────── Cool
    ●                                      ○
  Fart Map                          Productivity app

Bold ────────────────────────────────────── Minimal
    ●                                      ○
  Fart Map                            Luxury retail

Social ──────────────────────────────────── Solo
    ●                                      ○
  Fart Map                            Note-taking app
```

### Mood board (textual)

- A near-black night map where neon markers glow like arcade lights
- Toxic neon green as the signature, lime as its partner, a cyan → hot-pink flavor scale for escalation
- Condensed all-caps display moments (titles, CTAs, badges, stats); everything else mixed case
- Markers that feel like collectible pins on a living canvas
- Dark only (ADR-0030); there is no light theme at launch

### Brand feeling

**"A warm, funny place where you leave your mark on the world."** The app feels like: a coffee shop bulletin board, a shared inside joke, a playful competition with friends, and a personal scrapbook of ridiculous moments — all at once. It does not feel: cold, corporate, childish, or utilitarian.

### Interaction philosophy

- **Direct manipulation:** Tapping on the map positions a marker. Sliding adjusts intensity. Gestures replace buttons where natural.
- **Immediate feedback:** Every action produces a visible response within 100ms. The app never leaves the user wondering if something happened.
- **Forgiving:** Destructive actions (delete, discard) require confirmation. Navigation back is always available. Drafts are preserved.
- **Delightful micro-interactions:** Markers animate onto the map. Reactions produce subtle particle effects. Streak milestones get a celebratory moment. These are small and infrequent — never exhausting.

---

## 3) Theme System

**Dark only (ADR-0030).** One Material 3 `darkColorScheme`; there is no light theme and no system light/dark switch. Values below are the starting point; the tokens chunk of the `design-system` epic may tune them for contrast, and the code in `core/design` plus `docs/breakdown/design/kit.css` are then the source of truth.

### Neon Gas color scheme

| Token | Hex | Usage |
|---|---|---|
| **Primary** | `#7CFF3A` | Neon green: primary actions, selected states, the 💨 button |
| **On Primary** | `#071300` | Text/icons on primary |
| **Primary Container** | `#1E3A12` | Tinted selected backgrounds |
| **On Primary Container** | `#C8FFA8` | Text on primary container |
| **Secondary** | `#E9FF4A` | Lime: secondary accent, sound player, locked-item badge |
| **On Secondary** | `#141600` | Text on secondary |
| **Tertiary** | `#5BE4FF` | Cyan: info accents |
| **On Tertiary** | `#002A33` | Text on tertiary |
| **Background** | `#08090A` | App background |
| **On Background / On Surface** | `#EAFBE7` | Primary text |
| **Surface** | `#121512` | Cards, sheets, bars |
| **Surface Container High** | `#1B201B` | Inputs, chips, raised rows |
| **Surface Container Highest** | `#252B25` | Tracks, pressed rows |
| **On Surface Variant** | `#83977F` | Secondary text, captions |
| **Outline** | `#3A5A33` | Input and secondary-button borders |
| **Outline Variant** | `#263026` | Dividers, card borders |
| **Error** | `#FF5C7A` | Errors, destructive actions |
| **On Error** | `#2A0010` | Text on error |
| **Inverse Surface** | `#EAFBE7` | Snackbar background |
| **Inverse On Surface** | `#121512` | Snackbar text |

### Flavor scale

Used for markers, flavor chips and badges. Color is never the only signal: each step also has its label and emoji.

| Step | Hex |
|---|---|
| Fresh | `#5BE4FF` |
| Hmm | `#7CFF3A` |
| Stinky | `#E9FF4A` |
| Toxic | `#FFA530` |
| Lethal | `#FF3B6B` |

### Glow

A blurred primary-colored shadow (about 12–22dp blur, 45–55 % opacity), used **only** on key accents: the primary CTA and 💨 button, selected states, the user's own marker and success moments. Everything else is flat.

### Semantic Colors

| Token | Hex | Usage |
|---|---|---|
| **Success** | `#7CFF3A` | Successful operations |
| **Warning** | `#FFA530` | Warnings, near-limits |
| **Error** | `#FF5C7A` | Error states |
| **Info** | `#5BE4FF` | Informational states |
| **Neutral** | `#5E6B5B` | Placeholder, disabled, inactive |
| **Official** | `#FFC83D` (on: `#1A1300`) | "Fart Map Official" landmark markers only: gold ring, glow, OFFICIAL tag |

---

## 4) Typography System

Typography uses the Material 3 roles with **three font-family slots** (ADR-0030): **display** (condensed; Display and Headline roles), **body** (Title, Body and Label roles) and **numeric** (mono). Each slot uses the platform default until the owner picks families; swapping one is a single change in `core/design`.

**Caps:** only short display text is uppercase (screen titles, CTAs, badges, stats). The component uppercases with the current locale (Turkish i → İ); strings stay mixed case in the catalog.

| Token | Slot | Weight | Size | Line Height | Letter Spacing | Usage |
|---|---|---|---|---|---|---|
| **Display Large** | display | Bold (700) | 57sp | 64sp | -0.25sp | Hero moments, empty states, milestone celebrations |
| **Display Medium** | display | Bold (700) | 45sp | 52sp | 0sp | Large headers, profile name |
| **Display Small** | display | SemiBold (600) | 36sp | 44sp | 0sp | Screen titles, section headers |
| **Headline Large** | display | SemiBold (600) | 32sp | 40sp | 0sp | Feature headers, dialog titles |
| **Headline Medium** | display | SemiBold (600) | 28sp | 36sp | 0sp | Card titles, screen section headers |
| **Headline Small** | display | Medium (500) | 24sp | 32sp | 0sp | Subsection headers, list item titles |
| **Title Large** | body | Medium (500) | 22sp | 28sp | 0sp | Bottom sheet headers, expanded state titles |
| **Title Medium** | body | Medium (500) | 16sp | 24sp | 0.15sp | Standard card titles, list item titles |
| **Title Small** | body | Medium (500) | 14sp | 20sp | 0.1sp | Chip labels, small card titles |
| **Body Large** | body | Regular (400) | 16sp | 24sp | 0.5sp | Primary reading text, descriptions |
| **Body Medium** | body | Regular (400) | 14sp | 20sp | 0.25sp | Secondary text, comments, feed content |
| **Body Small** | body | Regular (400) | 12sp | 16sp | 0.4sp | Captions, timestamps, helper text |
| **Label Large** | body | Medium (500) | 14sp | 20sp | 0.1sp | Button text, tab labels, bottom nav labels |
| **Label Medium** | body | Medium (500) | 12sp | 16sp | 0.5sp | Small button text, chip text |
| **Label Small** | body | Medium (500) | 11sp | 16sp | 0.5sp | Badge text, small metadata |

### Numeric data (streaks, counts, stats)

When displaying numeric data (streak counts, totals, reaction counts), use the **numeric slot** to ensure consistent digit widths. This prevents jarring layout shifts as numbers change and improves data readability.

| Token | Font | Weight | Size | Usage |
|---|---|---|---|---|
| **Numeric Display** | numeric | Bold | Match surrounding text | Streak counts, totals |
| **Numeric Body** | numeric | Regular | Match surrounding body | Stats, timestamps |

---

## 5) Spacing System

| Token | Value | Usage |
|---|---|---|
| **Space 0** | 0dp | No spacing |
| **Space 2** | 2dp | Micro spacing inside components (icon-to-text padding) |
| **Space 4** | 4dp | Tight spacing, inline element gaps |
| **Space 8** | 8dp | Standard small spacing between related elements |
| **Space 12** | 12dp | Default padding for cards, content-to-border |
| **Space 16** | 16dp | Standard screen-edge padding, between sections |
| **Space 20** | 20dp | Generous spacing between distinct content groups |
| **Space 24** | 24dp | Large spacing, section separators |
| **Space 32** | 32dp | Extra-large spacing, between major screen sections |
| **Space 48** | 48dp | Top-level padding, dialog margins |
| **Space 64** | 64dp | Maximum spacing between hero content |

### Spacing conventions

- Screen edge padding: always **16dp** horizontal
- Between cards in a list: **12dp**
- Between content within a card: **16dp**
- Card inner padding: **16dp**
- Bottom sheet inner padding: **24dp**
- Bottom navigation bar height: **80dp** (including safe area)
- Top app bar height: **56dp** (compact) / **64dp** (with search)
- Minimum touch target: **48dp**

---

## 6) Shape System

| Token | Value | Usage |
|---|---|---|
| **Shape Extra Small** | 4dp | Checkboxes, switches, small chips |
| **Shape Small** | 8dp | Text field borders, standard buttons, cards in lists |
| **Shape Medium** | 12dp | Elevated cards, dialogs, bottom sheets |
| **Shape Large** | 16dp | Top-level containers, full-screen sheets |
| **Shape Extra Large** | 24dp | FAB, modals |
| **Shape Full** | 50% of height | Pill-shaped badges, avatar containers |

### Shape rules

- All corners use the same radius value (symmetric) — no mixed corner radii on a single component
- Cards always have rounded corners — never sharp
- Bottom sheets have rounded top corners only (16dp), flat bottom (fills screen)
- Dialogs have rounded corners on all four corners (16dp)
- Buttons are pill-shaped (Shape Full) for primary, small radius (8dp) for secondary

---

## 7) Elevation System

| Token | Value | Usage |
|---|---|---|
| **Elevation 0** | 0dp | Flat surfaces, cards without elevation |
| **Elevation 1** | 1dp | Subtle surface separation, pressed states |
| **Elevation 2** | 2dp | Standard cards, dropdown menus, chips |
| **Elevation 3** | 4dp | Elevated cards, bottom sheets (resting) |
| **Elevation 4** | 8dp | FAB (resting), dialogs, bottom sheets (expanded) |
| **Elevation 5** | 12dp | Top app bar, modal bottom sheets |

### Shadow color

Dark only: shadows are `#000000` (12 % at 1dp up to 36 % at 12dp). Neon glow is a separate token (§3 Glow), not an elevation level.

---

## 8) Iconography

### Icon style

- **Material Symbols (Outlined)** — primary icon set. Outlined style is used for all navigation icons, action icons, and information icons.
- **Filled variant** — used only for active states (filled bookmark, filled bottom navigation tab when selected)
- **Custom emoji-styled icons** — for humor-specific content: flavors, reactions, avatar expressions. These are not part of Material Symbols but follow the same weight and sizing conventions.

### Stroke weight

- Material Symbols: **300 weight** (thin but legible)
- Custom icons: **2dp stroke**, matching the 300-weight feel

### Icon sizes

| Token | Value | Usage |
|---|---|---|
| **Icon Tiny** | 12dp | Badge indicators, inline metadata |
| **Icon Small** | 16dp | Inline with body text, list item secondary actions |
| **Icon Medium** | 20dp | Action icons in top app bar, chip icons |
| **Icon Standard** | 24dp | Bottom navigation, FAB icons, primary actions |
| **Icon Large** | 32dp | Section header icons, empty state hero icons |
| **Icon Extra Large** | 48dp | Empty state primary illustration |

### Icon usage rules

- Icons are always left-aligned to labels in buttons and list items
- Icons in navigation are centered (no label for bottom nav when using icons only)
- Decorative icons (empty states) may use custom illustration-style icons
- Icons never substitute for text labels in critical action areas

---

## 9) Component Library

**Built (design-system chunk 3, 2026-12-09).** The approved sheet is `docs/breakdown/design/components.html`; the Compose components live in `core/design/components`, and dev builds show them all under Settings → Component gallery. Build screens from these instead of raw Material components.

| Component | Compose | HTML kit class |
|---|---|---|
| Buttons | `FartButton` (Primary, Secondary, Tonal, Text, Destructive; Small), `FartIconButton` | `c-btn`, `c-iconbtn` |
| Chips, segmented control | `FartChip`, `SegmentedControl` | `c-chip`, `c-seg` |
| Cards, stats, section label | `FartCard`, `StatCard`, `SectionHeader` | `c-card`, `c-stat`, `c-section` |
| Top bars | `MapHudBar`, `FartTopBar` | `c-hud`, `c-topbar` |
| Tab bar, 💨, idle nudge (ADR-0031) | `FartNavBar`, `LogFartAction`, `IdleNudgeBubble`, `LogHintBubble` (no ✕) | `c-navbar`, `c-logfart`, `c-nudge` |
| Avatar, lock, collection | `Avatar`, `LockBadge`, `CollectionTile` | `c-avatar`, `c-lock`, `c-tile` |
| Flavor, intensity | `FlavorBadge`, `FlavorStepper`, `IntensitySlider`, `IntensityMeter` | `c-badge`, `c-stepper`, `c-slider`, `c-meter` |
| Text field | `FartTextField` | `c-field` |
| Reactions, sound | `ReactionRow`, `SoundPlayerRow` | `c-reacts`, `c-player` |
| Rows | `DiaryRow`, `NearbyFartCard` | `c-row`, `c-nearby` |
| Map markers | `FartMarker`, `ClusterMarker`, `YouAreHere` | `c-marker`, `c-cluster`, `c-me` |
| Sheet, dialog, snackbar | `FartBottomSheet`, `FartDialog`, `FartSnackbar` | `c-sheet`, `c-dialog`, `c-snack` |
| States | `LoadingState`, `Skeleton`, `EmptyState`, `ErrorState`, `OfflineBanner` | `c-spinner`, `c-skeleton`, `c-state`, `c-offline` |

The subsections below are the original component descriptions; where they differ from the approved sheet, the sheet wins.

### 9.1 Buttons

#### Primary Button

| Property | Specification |
|---|---|
| **Purpose** | Primary call-to-action. One per screen maximum. |
| **Shape** | Pill (Shape Full), 56dp height |
| **Colors** | Primary background, On Primary text |
| **Typography** | Label Large, all caps optional |
| **Padding** | Horizontal 24dp minimum, vertical 16dp |
| **Icon slot** | Leading icon optional, 20dp |

**States:**

| State | Visual |
|---|---|
| Enabled | Primary fill, On Primary text |
| Hovered/pressed | Primary + 12% overlay (darker) |
| Disabled | Surface Variant fill, On Surface Variant text at 38% opacity |
| Loading | Primary fill with centered CircularProgressIndicator (onPrimary color) |

**Accessibility:** Minimum touch target 48dp. Content description required when no visible label.

#### Secondary Button

| Property | Specification |
|---|---|
| **Purpose** | Secondary action, non-primary CTA |
| **Shape** | Small radius (8dp), 40dp height |
| **Colors** | Surface (outlined variant) or Surface Variant (filled variant) |
| **Typography** | Label Medium |
| **Border** | 1.5dp Outline stroke (outlined variant) |

#### Text Button

| Property | Specification |
|---|---|
| **Purpose** | Tertiary action, less emphasis |
| **Shape** | None (transparent background) |
| **Colors** | Primary text, no background |
| **Typography** | Label Large |
| **Min width** | 48dp |

#### Icon Button

| Property | Specification |
|---|---|
| **Purpose** | Toolbar actions, secondary controls |
| **Size** | 48dp touch target, 24dp icon |
| **Colors** | On Surface text, no background |
| **States** | Same as text button |

#### Floating Action Button

| Property | Specification |
|---|---|
| **Purpose** | Primary action on map screen (Log Fart) |
| **Shape** | Extra Large (24dp) or pill-shaped extended variant |
| **Size** | Standard: 56dp. Extended: 56dp height × auto width |
| **Elevation** | 4 (resting), 8 (pressed) |
| **Colors** | Primary container, On Primary Container icon |
| **Position** | Bottom-right, 16dp from edges, 80dp above bottom nav if present |

---

### 9.2 Text Inputs

#### Filled Text Field (preferred)

| Property | Specification |
|---|---|
| **Shape** | Small (8dp) top corners, flat bottom |
| **Colors** | Surface Variant fill, On Surface Variant label/input |
| **Active indicator** | Primary 2dp bottom line |
| **Error indicator** | Error 2dp bottom line + Error label below |
| **Height** | 56dp standard, 48dp compact |
| **Typography** | Body Large input, Body Small label/helper |

#### Outlined Text Field

| Property | Specification |
|---|---|
| **Shape** | Small (8dp) all corners |
| **Colors** | Surface fill, Outline border |
| **Active border** | Primary 2dp |
| **Usage** | Longer form inputs where visual separation matters (Log Fart description) |

#### Search Field

| Property | Specification |
|---|---|
| **Shape** | Full pill (Shape Full) |
| **Icon** | Leading search icon (20dp), trailing clear icon when text present |
| **Colors** | Surface Variant fill |
| **Behavior** | Debounced 300ms on text change |

#### Password Field

| Property | Specification |
|---|---|
| **Variant** | Filled Text Field |
| **Trailing icon** | Visibility toggle (eye icon) |
| **Autofill** | Configure autofill hints |

---

### 9.3 Cards

#### Standard Card

| Property | Specification |
|---|---|
| **Shape** | Medium (12dp) |
| **Elevation** | 1 |
| **Inner padding** | 16dp |
| **Colors** | Surface background |
| **Usage** | Fart detail cards, profile info sections |

#### Elevated Card

| Property | Specification |
|---|---|
| **Shape** | Medium (12dp) |
| **Elevation** | 3 |
| **Usage** | Fart marker cards (when opened from map), featured content |

#### Action Card

| Property | Specification |
|---|---|
| **Shape** | Small (8dp) |
| **Elevation** | 1 |
| **Usage** | Tappable list items with chevron, settings items |
| **Trailing element** | Chevron icon, switch, or badge |

---

### 9.4 Navigation

#### Top App Bar

| Property | Specification |
|---|---|
| **Height** | 56dp (compact), 64dp (with search) |
| **Elevation** | 0 (flat on map), 5 (on non-map screens) |
| **Colors** | Surface with scrim below when elevated |
| **Content** | Title (Headline Small) centered or start-aligned, action icons end-aligned |

**Variants:**
- **Map Top App Bar:** Transparent background, no elevation, overlaid on map with scrim for legibility
- **Standard Top App Bar:** Surface background, 5dp elevation, standard content layout
- **Large Top App Bar:** 64dp height, Display Small title, used for profile screen only

#### Bottom Navigation

| Property | Specification |
|---|---|
| **Height** | 64dp + safe area (total ~80dp) |
| **Elevation** | 5 |
| **Items** | 4–5 items maximum |
| **Active indicator** | Primary icon + label (Label Medium, Medium weight) |
| **Inactive** | On Surface Variant icon and label |
| **Badge** | Small red dot (8dp) for unread notifications |

**Tab order (ADR-0031):** Map · Feed · (💨) · Store · Profile. 💨 is a docked center action that opens Log a fart, not a tab. It pulses its glow, carries a "FART" label and ripples; after ~20 s idle on the map it shows a dismissible "Pressure building?" bubble, at most once per session. Rank is post-launch; challenges and achievements later arrive as Profile tabs.

#### Navigation Rail (tablet)

| Property | Specification |
|---|---|
| **Width** | 72dp |
| **Position** | Left edge, below top app bar |
| **Items** | Icons only, 48dp touch targets |
| **Active indicator** | Primary pill background on icon |
| **Usage** | Replaces bottom navigation on >=600dp width screens |

---

### 9.5 Feedback Components

#### Snackbar

| Property | Specification |
|---|---|
| **Shape** | Small (8dp) |
| **Elevation** | 5 |
| **Colors** | Inverse Surface background, Inverse On Surface text |
| **Position** | Bottom, 16dp from edges, above bottom nav |
| **Duration** | 4 seconds (informational), indefinite (with action) |
| **Action** | Text button (Label Medium, Primary or Secondary color) |
| **Usage** | Non-blocking operation feedback, sync status |

#### Toast Equivalent (Anchored Snackbar)

No Android Toast. All transient messages are Compose Snackbars anchored above the bottom nav.

#### Dialog

| Property | Specification |
|---|---|
| **Shape** | Large (16dp) |
| **Elevation** | 8 |
| **Max width** | 320dp on phone, 400dp on tablet |
| **Inner padding** | 24dp |
| **Title** | Headline Medium |
| **Body** | Body Medium |
| **Actions** | Text buttons end-aligned (minimum 2, maximum 3) |
| **Scrim** | Background at 60% opacity |
| **Dismiss** | Tap scrim to dismiss (unless confirmation required) |

#### Bottom Sheet

| Property | Specification |
|---|---|
| **Shape** | Large (16dp) top, flat bottom |
| **Elevation** | 4 (resting), 8 (expanded) |
| **Drag handle** | 32dp × 4dp rounded rectangle, Surface Variant, centered top |
| **Peek height** | Defined per use case |
| **Content padding** | 24dp |
| **Scrim** | Background at 40% opacity |
| **Usage** | Fart detail, flavor picker, filter selection |

#### Loading State (Skeleton)

| Property | Specification |
|---|---|
| **Shape** | Matches the content component shape |
| **Animation** | Shimmer — gradient sweep left to right (1.5s cycle) |
| **Colors** | Surface Variant base with Surface shimmer highlight |
| **Opacity** | 60% of normal content |
| **Usage** | All async content areas while data loads |

---

### 9.6 Lists

#### List Item

| Property | Specification |
|---|---|
| **Height** | 56dp minimum (one-line), 72dp (two-line) |
| **Inner padding** | 16dp start, 12dp end |
| **Leading element** | Icon (24dp) or avatar (40dp) |
| **Trailing element** | Chevron, switch, badge, or timestamp |
| **Divider** | Full-width Outline Variant, 0.5dp, no start inset |
| **Selection** | Surface Variant background on selected/tapped |

#### Section Header

| Property | Specification |
|---|---|
| **Typography** | Label Large, On Surface Variant color |
| **Padding** | 16dp horizontal, 8dp top (section separator) |
| **Trailing action** | Optional text button (See All) |

#### Expandable Item

| Property | Specification |
|---|---|
| **Variant** | List Item |
| **Trailing icon** | Chevron that rotates 180° on expand |
| **Expand content** | Body Medium, 16dp inner padding, 8dp animation duration |

---

### 9.7 Selection Components

#### Checkbox

| Property | Specification |
|---|---|
| **Size** | 20dp box, 48dp touch target |
| **Shape** | Extra Small (4dp) |
| **Colors** | Primary checked, Outline unchecked |
| **States** | Checked, unchecked, indeterminate, disabled |

#### Radio Button

| Property | Specification |
|---|---|
| **Size** | 20dp outer circle, 10dp inner fill, 48dp touch target |
| **Colors** | Primary selected, Outline unselected |

#### Switch

| Property | Specification |
|---|---|
| **Size** | 32dp × 20dp (thumb 16dp) |
| **Colors** | Primary on, Surface Variant off |
| **Usage** | Binary settings toggles |

#### Chips

| Property | Specification |
|---|---|
| **Shape** | Extra Small (4dp) or pill (Shape Full) |
| **Height** | 32dp |
| **Colors** | Surface Variant default, Primary selected |
| **Variants** | Filter chip (with close icon when selected), Input chip (with leading avatar), Action chip (no close) |

---

### 9.8 Media Components

#### Avatar

| Property | Specification |
|---|---|
| **Sizes** | 24dp (inline), 32dp (comment), 40dp (list item), 64dp (profile header), 96dp (profile hero) |
| **Shape** | Shape Full (circle) |
| **Fallback** | First letter of username, Primary Container background, On Primary Container text |

#### Image Card

| Property | Specification |
|---|---|
| **Shape** | Small (8dp) |
| **Aspect ratio** | 16:9 default, 1:1 for thumbnails |
| **Overlay** | Bottom gradient (80% → 0% black) for text on images |
| **Placeholder** | Surface Variant with icon |

#### Thumbnail

| Property | Specification |
|---|---|
| **Size** | 56dp × 56dp standard |
| **Shape** | Small (8dp) |
| **Usage** | Map marker image preview in lists |

---

### 9.9 Empty States

| Property | Specification |
|---|---|
| **Layout** | Centered vertically and horizontally |
| **Icon** | Custom illustration, Large (48dp) or Extra Large (48dp) |
| **Title** | Headline Small |
| **Body** | Body Medium, On Surface Variant color, max 280dp width |
| **Action** | Optional primary button below body |
| **Usage** | Empty map, empty feed, no results, first-login welcome |

Empty state illustrations should be playful and on-brand. Use custom emoji-styled illustrations rather than generic icons. Example: an empty map shows a confused cloud with a question mark.

---

### 9.10 Error States

| Property | Specification |
|---|---|
| **Layout** | Centered vertically and horizontally |
| **Icon** | Warning or error icon, Large (48dp) |
| **Title** | "Something went wrong" or context-specific |
| **Body** | Body Medium, user-friendly explanation |
| **Action** | "Try again" primary button |
| **Secondary** | "Contact support" text button (future) |

Error states should:
- Never show raw error codes or stack traces to users
- Provide a clear recovery path
- Be dismissable (user can navigate away)
- Not imply user error unless user error caused the issue

---

## 10) Navigation Architecture

### Navigation philosophy

The app uses a **map-centered hub-and-spoke model.** The map is the permanent hub. All other screens are spokes that return to the map.

```
                    [Settings]
                        │
        [Store] [Profile] │
                  │     │
    [Feed] ──── [MAP] ──── [Fart Detail]
                  │
            [Log Fart]
                  │
           [Flavor picker]
           [Intensity slider]
```

### Hierarchy

| Level | Screens | Behavior |
|---|---|---|
| **Hub** | Map | Always in back stack. Cannot be removed. |
| **Modal spokes** | Log Fart, Fart Detail | Pushed on top of map. Dismissed via back or swipe down. |
| **Tab spokes** | Feed, Store, Profile | Switched via bottom nav. Each has its own back stack within the tab. |
| **Full-screen** | Settings, Auth/Login | Covers entire screen, replaces tab context. |

### Back behavior

| From | Back action |
|---|---|
| Modal spoke (Log Fart) | Save draft, dismiss to map |
| Tab spoke (Feed → Post detail) | Return to feed within tab |
| Tab switching | Preserve individual tab back stacks |
| Full-screen (Settings) | Return to previous screen |
| Auth screen (post-auth) | Remove auth from back stack (can't go back to login) |

### Deep linking considerations

- **Map with coordinates:** `fartmap://map?lat=X&lng=Y` — opens map centered on coordinates
- **Fart detail:** `fartmap://fart/{fartId}` — opens fart detail bottom sheet
- **Profile:** `fartmap://user/{userId}` — opens user profile
- **URLs must contain only public data** — no private user identifiers in paths

---

## 11) Screen Specifications

Screen-level specs live in `screens/*.md` (one per screen) and the Log Fart interaction model in `planning/product/features/create.md` (CREATE-03.1). The previous in-document re-specification was archived (`planning/archive/design/DesignSpecification-section11-screens.md`) because it conflicted with those sources.

## 12) Motion & Animation

### Principles

- **Snappy by default** (ADR-0030) — transitions are 150–250ms, taps get a springy overshoot, and one celebration burst (puff + haptic) marks logging and reacting. The OS reduced-motion setting turns off overshoot, bursts, glow pulses and ripples
- **Purposeful** — every animation communicates a state change or spatial relationship
- **Never blocking** — animations are non-blocking; user interaction is never queued behind an animation
- **Consistent curves** — Material 3 standard easing for transitions, springs for taps

### Timing

| Type | Duration | Easing |
|---|---|---|
| Micro-interaction (hover, press) | 50–100ms | Fast-out linear-in |
| Component enter/exit | 150–200ms | Standard deceleration |
| Screen transition | 250ms | Standard deceleration |
| Sheet expand/collapse | 250ms | Standard deceleration |
| Tap feedback | 150ms | Spring with slight overshoot |
| 💨 button glow pulse | 2.4s cycle | Ease in-out (off under reduced motion) |
| Loading shimmer | 1.5s cycle | Linear |
| Marker drop animation | 400ms | Overshoot (spring-like) |

### Screen transitions

| Transition | Direction | Duration | Easing |
|---|---|---|---|
| Push (forward navigation) | Slide in from right | 300ms | Standard deceleration |
| Pop (back navigation) | Slide out to right | 300ms | Standard acceleration |
| Modal present | Slide up from bottom | 300ms | Standard deceleration |
| Modal dismiss | Slide down | 250ms | Standard acceleration |
| Bottom sheet present | Slide up | 300ms | Standard deceleration |

### Component animations

| Component | Trigger | Animation |
|---|---|---|
| **Marker appear** | After fart submission | Drop from top of screen at marker position, bounce settle, 400ms. Followed by a small radial ripple expanding outward. |
| **Reaction toggle** | Tap reaction | Scale up 1.2x → scale back to 1.0x over 150ms. |
| **FAB press** | Tap | Scale down to 0.95x → back to 1.0x over 100ms. |
| **Bottom sheet** | Open | Slide up, content fades in with 50ms stagger per row. |
| **Switch toggle** | Tap | Thumb slides 16dp, background color transitions, 200ms. |
| **Card press** | Tap | Elevation increase from 1→3, scale 1.0→0.98, 100ms. |
| **Like/reaction burst** | Tap reaction | 3–5 small particles emanate from reaction icon, fade out over 300ms. |
| **Badge earned** | Achievement unlock | Badge scales from 0→1.2→1.0 over 400ms with a brief glow. |
| **Streak milestone** | Day 7, 30, etc. | Brief full-screen celebration (subtle confetti-like particles, 1.5s) — used sparingly. |

### Loading animations

| Type | Animation |
|---|---|
| **Skeleton shimmer** | Gradient sweep left to right over content-shaped placeholders, 1.5s cycle |
| **Button loading** | Text fades to CircularProgressIndicator (20dp) centered in button, 200ms |
| **Pull to refresh** | Standard Material pull indicator, colored Primary |
| **Image loading** | Crossfade from placeholder to loaded image, 300ms |

### Gesture behavior

| Gesture | Result |
|---|---|
| **Pull down (map)** | Refresh markers |
| **Pull down (feed)** | Refresh feed |
| **Swipe left/right (carousel)** | Navigate between carousel items |
| **Long press (map)** | Drop pin for location adjustment |
| **Swipe down (bottom sheet)** | Dismiss sheet |
| **Pinch (map)** | Zoom in/out |

---

## 13) Accessibility

### Minimum touch targets

All interactive elements must have a minimum touch target of **48dp × 48dp**, regardless of visual size. If a visual element is smaller (e.g., a 24dp icon button), the touch target extends invisibly to 48dp.

### Contrast requirements

- Text-level contrast ratio: **minimum 4.5:1** (normal text), **3:1** (large text ≥18sp bold or ≥24sp regular)
- All interactive element borders must meet 3:1 contrast against their background
- Primary text on backgrounds: always meet AA standard
- Placeholder and disabled text: minimum 3:1 ratio against background

### Dynamic font support

- All text uses `sp` units and scales with system font size settings
- Layouts must accommodate up to 200% font scaling without text truncation or overlapping
- Cards and containers use min-height rather than fixed height to accommodate scaled text

### Screen reader support

- All icons must have `contentDescription` (descriptive) or `contentDescription = null` (decorative)
- Bottom navigation tabs announce: "Map tab, selected" / "Feed tab, not selected"
- Map markers announce: "Fart by [username], [flavor], [time ago]". Interim (STORY-01-03-03): "A level-[flavor] fart, [time ago]" ("Your …" for your own), because the public fart doc carries no display name; the username joins when the detail sheet loads the author (EPIC-01-05)
- Reaction toggles announce: "Laugh reaction, 42 people, double tap to react"
- Sliders announce current value on focus and on change
- Bottom sheets announce their content role on open
- Navigation actions announce: "Back, double tap to navigate back"

### Color blindness

- No information is conveyed through color alone. All color-coded states have redundant indicators:
  - Visibility: icon + label (not just color)
  - Reaction state: filled/unfilled icon + count change
  - Active/inactive: shape/icon change + color change
  - Error states: icon + text + border change

### Focus management

- Focus order follows visual order (left to right, top to bottom)
- Modal screens trap focus until dismissed
- Bottom sheets move focus to first interactive element on open
- When a dialog closes, focus returns to the element that triggered it

---

## 14) Responsive Behavior

### Phone portrait (primary target)

| Property | Value |
|---|---|
| **Width** | 360–428dp |
| **Orientation** | Portrait (locked for most screens except map) |
| **Edge padding** | 16dp |
| **Bottom nav** | Bottom navigation bar visible |
| **Top app bar** | Standard height (56dp) |
| **Map** | Full width, full remaining height |

### Phone landscape

| Property | Value |
|---|---|
| **Width** | 568–926dp |
| **Orientation** | Landscape supported on map screen only |
| **Bottom nav** | Optional auto-hide. Navigation rail if width >= 600dp. |
| **Map** | Full screen with overlay controls |
| **Log Fart** | Portrait-locked (creation is portrait-only) |

### Foldable (posture-aware)

| Property | Value |
|---|---|
| **Tabletop mode** | Map on top half, controls on bottom half |
| **Dual screen** | Map on left screen, fart detail / feed on right screen |
| **Hinge** | Content avoids hinge area |
| **Continuity** | Screen state preserved across fold/unfold |

### Tablet (≥600dp)

| Property | Value |
|---|---|
| **Layout** | Master-detail where applicable |
| **Navigation** | Side navigation rail (72dp) replaces bottom nav |
| **Map** | Map occupies left 60%, right panel shows detail/context |
| **Log Fart** | Centered modal with max width 480dp |
| **Feed** | Two-column grid layout instead of single column list |
| **Edge padding** | 24dp (more breathing room) |

---

## 15) Compose Implementation Notes

### Design token structure

Define design tokens as a Kotlin object hierarchy for type-safe access:

```kotlin
// Color.kt
object FartMapColors {
    // Neon Gas core palette (dark only, ADR-0030)
    val Primary = Color(0xFF7CFF3A)
    val OnPrimary = Color(0xFF071300)
    val Secondary = Color(0xFFE9FF4A)
    val Background = Color(0xFF08090A)
    // ... all scheme colors, plus the flavor scale and glow token
}

// Typography.kt
val FartMapTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DisplayFamily, // display slot; platform default until a family is picked
        fontWeight = FontWeight.Bold,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp
    ),
    // ... all type styles
)
```

### Theme architecture

```kotlin
// Theme.kt
@Composable
fun FartMapTheme(
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(/* Neon Gas, dark only (ADR-0030) */)

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FartMapTypography,
        content = content
    )
}
```

The three family slots (`DisplayFamily`, `BodyFamily`, `NumericFamily`) are defined once in `core/design` and referenced by the typography roles, so picking a font later changes one place.

### Component architecture

Each component follows this structure:

```kotlin
@Composable
fun FartMapButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: @Composable (() -> Unit)? = null,
    variant: ButtonVariant = ButtonVariant.Primary
) {
    // Internal composable, never exposes raw Material Button
}
```

Rules:
- No composable exposes raw Material 3 component types as public API
- All composables accept `modifier: Modifier = Modifier` for external layout control
- Loading states are built into components, not layered externally
- Color overrides are not exposed — colors come from the theme

### Reusable composable strategy

| Pattern | When to use |
|---|---|
| **Atom composable** | Single component (Button, Chip, TextField) — `core/design/` |
| **Molecule composable** | Composed atom group (AvatarWithName, FartMetadataRow) — `core/design/` |
| **Organism composable** | Feature-specific composite (FartCard, ProfileHeader) — `feature/*/presentation/` |
| **Screen composable** | Full screen layout (MapScreen, LogFartScreen) — `feature/*/presentation/` |

### State handling recommendations

- Screens observe ViewModel state via `collectAsStateWithLifecycle()`
- Local UI state (text field values, scroll position) uses `remember` / `mutableStateOf`
- Animations use `animateXAsState` for simple transitions, `Animatable` for more control
- Bottom sheet state managed via `rememberBottomSheetState()` + `BottomSheetScaffold`
- Snackbar state managed via `rememberSnackbarHostState()`

### Material 3 usage guidelines

- Use `MaterialTheme.colorScheme` for all colors — never hardcode color values in components
- Use `MaterialTheme.typography` for all text — never hardcode font sizes in composables
- Use `M3.*` shapes through `Shape` tokens — define `FartMapShapes` and reference them
- Use `MaterialTheme.shapes` for all shape references
- Prefer Material 3 adaptive components (`BottomSheetScaffold`, `NavigationSuiteScaffold`) where available
- Avoid experimental Material 3 APIs in production code unless documented

---

## 16) Consistency Rules

These rules are mandatory. Every screen must pass all rules before it is considered complete.

### Spacing

- [ ] Screen content uses 16dp horizontal edge padding (exception: full-bleed map)
- [ ] Cards have 16dp inner padding
- [ ] Between stacked cards: 12dp
- [ ] Between related elements: 8dp
- [ ] Between section headers and content: 16dp
- [ ] Bottom sheets have 24dp inner padding

### Typography

- [ ] Screen titles use Display Small (36sp) or Headline Large (32sp) — not custom sizes
- [ ] Body text uses Body Large (16sp) for primary content, Body Medium (14sp) for secondary
- [ ] Button text uses Label Large (14sp)
- [ ] Captions and timestamps use Body Small (12sp)
- [ ] No text uses font sizes outside the defined typography scale
- [ ] Numeric data (counts, streaks) uses the numeric slot

### Icons

- [ ] Navigation icons: 24dp, Outlined variant, inactive = On Surface Variant 38% opacity, active = Primary
- [ ] Action icons in top app bar: 24dp, On Surface color
- [ ] Inline icons with labels: 20dp, label uses matching typography
- [ ] Decorative icons (empty states): 48dp+, custom illustration style
- [ ] No icon substitutes for a critical text label

### Button hierarchy

- [ ] Maximum one Primary Button per screen
- [ ] Destructive actions use Error-colored Outline Button, never Primary Button
- [ ] Primary = filled pill, Secondary = outlined small radius, Tertiary = text button
- [ ] The docked 💨 center action is the only bar entry to Log a fart

### Navigation

- [ ] Bottom nav bar visible on all main tab screens (Map, Feed, Store, Profile)
- [ ] Log a fart is launched from the 💨 center action, not a bottom nav tab
- [ ] Back navigation preserves draft state
- [ ] Map is always in the back stack, never removed
- [ ] Settings and Auth are full-screen overlays, not tab destinations

### Interaction patterns

- [ ] Every tappable element has a visual press state (scale, background tint, or elevation change)
- [ ] Every action shows feedback within 100ms (optimistic UI for data changes)
- [ ] Confirm destructive actions with a dialog
- [ ] Swipe-to-dismiss available on bottom sheets and modals
- [ ] Loading states (skeleton or spinner) shown for all async content areas
- [ ] Error states always provide a recovery action

### Color

- [ ] No information conveyed through color alone — always pair with icon, label, or shape
- [ ] Disabled components use 38% opacity on On Surface Variant
- [ ] Link text uses Primary color
- [ ] Error text uses Error color
- [ ] Success text uses Success color

### Animation

- [ ] Duration: 200–300ms for most transitions, 100ms for micro-interactions
- [ ] Easing: Material 3 standard easing (deceleration for enter, acceleration for exit)
- [ ] Animations never block user interaction
- [ ] Skeleton shimmer uses 1.5s cycle
- [ ] Celebratory animations (badge, milestone) used sparingly — maximum once per session

---

*This design specification is the authoritative source for all visual and interaction design decisions. Every screen, component, and animation must be consistent with this document. Inconsistencies between this document and any downstream design artifact are resolved in favor of this document.*
