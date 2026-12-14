# Fart detail (full-height sheet)

| | |
|---|---|
| Epic / chunk | `fart-detail` / 3 |
| Size | M |
| Mockup | `mockups/fart-detail.html` (approved 2026-12-13) |
| Status | Done (#87) |

## Purpose
The whole fart: the sheet dragged up from the half-height preview (journey decision 1). It comes from a marker, a carousel card, a push, a link or the Feed list. You react, play its sound, report, block or delete, then drag down to the preview or the map.

## Decisions
Agreed with the owner on 2026-12-13.

1. **Layout:** the preview part stays on top (identity, text, ⋯). Below it: a 2-up card row (Flavor · Intensity), the sound card, the reactions grid, then the area footer.
2. **Reactions:** the compact emoji row of the preview grows into a labeled grid at full height (😵 Dead 3 · 🤢 Toxic 12 · 🪦 RIP · 👃 Smelled it · 👑 Legend). It is one control, with the same toggle/replace rules. Authors may react to their own fart.
3. **Flavor card:** 5 dots filled to the level in the flavor color, plus the flavor name.
4. **Intensity card:** a bar filled to the percent, plus a word: Whisper (0–19) · Toot (20–39) · Rumble (40–59) · Rattler (60–79) · Window-shaker (80–100). The number is shown small. Screen reader: "Intensity 70 percent, Rattler".
5. **Sound card:**
   - ▶ plus the sound's catalog name. "In the Store ›" (opens the Store tab) only when the sound is paid, not owned by the viewer, and not on their own fart. No lock icons, no prompt.
   - No sound: no card.
   - Catalog not loaded: ▶ "Hear it rip" without a name.
6. **Area footer (everyone, author included):**
   - "📍 About N km from you. The blur is on purpose." ("Less than 1 km" under 1 km).
   - Without the viewer's location, only the joke.
   - Official landmarks: "📍 A real place. Go sniff it."
7. **Supporter badge:** a small gold "⭐ SUPPORTER" chip after the author's name when `PublicProfile.isSupporter` is true. Never on officials or while the name loads.
8. **Own fart:** the visibility pill. When it was hidden after reports, a calm banner at the top at both heights: "Hidden after reports. Only you can see this." Delete still works.
9. **Actions live only in ⋯:**
   - Report and Block on others' farts, Report on officials, Delete (confirm dialog) on your own.
   - Today's duplicate text buttons at the bottom go.
10. **Official landmark:** no Flavor or Intensity cards. It shows the joke text, the reactions grid and the landmark footer.
11. **No text:** "No words. Just vibes." in the text slot.
12. **Back:** full → half → closed. Drag works both ways; "Back to the preview" is the grab handle's label.

## States
| State | What the user sees |
|---|---|
| Someone else's fart | Identity (name, ⭐ chip if supporter), text, Flavor + Intensity cards, sound card (Store tag if paid and not owned), reactions grid, area footer |
| Own fart | As above, name "You", visibility pill, no Store tag, ⋯ = Delete |
| Own fart, hidden after reports | Banner on top, then the same; ⋯ = Delete |
| Official landmark | Gold avatar, "Fart Map Official" + OFFICIAL tag, joke text, reactions grid, landmark footer |
| No sound | No sound card |
| No text | "No words. Just vibes." |
| Author name loading | Shimmer in the name slot; no chip yet |
| Catalog not loaded | Sound card shows "Hear it rip", no name, no tag |
| No viewer location | Footer shows only the blur joke |
| Offline | Cached fart; reacting queues as today |

## Data and backend
- The fart (`MapFart`, now carrying the hidden flag) and reactions as today (`ReactionsViewModel`, server counters).
- Author name and supporter flag from `ProfileRepository.observePublicProfile` (`FartAuthorViewModel`, extended with `isSupporter`).
- The sound name, its paid flag and the viewer's owned ids come from `CosmeticRepository` (`observeCatalog`, `observeOwnedItemIds`).
- No backend change (chunk 2 shipped `is_supporter`).

## Monetization and safety
- The sound tag is the only monetization touch: a quiet link, never a popup or prompt (journey decision 7). Supporter chip only reflects the server flag.
- Report and Block one tap away in ⋯ on every fart that isn't yours. No coordinates or exact time: hour-level age, coarse distance.

## Analytics
- `fart_expanded` (is_own, is_official): the sheet reaches full height.
- `sound_played` (trigger = auto | button, is_paid).
- `reaction_given` / `reaction_removed` (type, is_own_fart), as Observability.md specifies.

## Existing code
- Kept: `FartSheetHost`, `ReactionsViewModel`, `FartSafetyViewModel`, `OwnFartDeleter`, `DeleteFartDialog`, `SoundPlayer`, `FartDetailContent` (extended).
- Extended: `FartAuthorViewModel` (supporter flag).
- Rebuilt: `FartSheetContent`'s full part (`FullDetails` goes) and `ReactionBar` (row ↔ grid).

## Out of scope
- Tapping the author (`other-profiles`). Share (`share-fart`). Comments (post-launch). The report sheet (chunk 4).

## Build notes
- Code: `core/presentation/fart/FartDetailFull.kt` (the full-height part), `FartSoundViewModel.kt` (sound name + Store tag), `FartSheetContent.kt` (preview part, hidden banner, supporter chip), `FartSheetHost.kt` (`onExpanded` once per open fart, `onOpenStore`). Design pieces: `core/design/components/DetailParts.kt` (`DetailStatCard`, `FlavorDots`, `IntensityGauge`, `SupporterChip`) and `ReactionGrid` in `ReactionRow.kt`; kit classes `.c-statcard`, `.c-dots`, `.c-gauge`, `.c-supporter`, `.c-reactgrid` (`docs/breakdown/design/components.html` § Fart detail pieces).
- The intensity word comes from the stored percent: Whisper < 20 ≤ Toot < 40 ≤ Rumble < 60 ≤ Rattler < 80 ≤ Window-shaker.
- Before the catalog loads, the sound card says "Hear it rip" and has no tag. Before owned ids load, the tag can show for a paid sound and then go away; it only ever links to the Store tab and grants nothing.
- Differences from the mockup: the sound card's waveform is a fixed decorative shape, not the clip's real waveform, and the card plays rather than scrubs. Grid cells put the name and count on one line under the emoji.
- Hidden banner: `is_hidden` is now read into `MapFart`; only the author's own farts can carry it (public reads exclude hidden farts).
