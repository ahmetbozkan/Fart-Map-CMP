# Art bible

How every asset looks, sounds, is named, and where it goes. **Images:** Claude draws them as vector art (SVG) and the owner gives feedback (`AssetApproach.md`, decided 2026-12-26). **Sounds:** the owner generates them with an AI tool from the templates here. Claude converts, places and wires everything in (`assets-avatars`, `assets-sounds` and `assets-brand` in `docs/breakdown/epics/`).

- Decided with the owner on 2026-12-19 (epic `art-bible`).
- Visual reference sheet: `docs/breakdown/epics/05-art-bible/mockups/style.html`.
- Builds on Neon Gas (ADR-0030, `DesignSpecification.md`) and the voice in `VoiceGuide.md`.
- The catalog ids come from `backend/catalog/*.json` and DataContracts §3.13.

## 1. Style

### The mascot
Fart Map has **one mascot**: a small, round **gas-cloud creature**. Every avatar is the same character in a different costume, and the icon and illustrations use it too.

| Trait | Rule |
|---|---|
| Body | A puffy cloud of 3–4 round lobes, wider than tall. Stubby arms, no legs; it floats. A small wispy curl trails at the bottom left. |
| Body color | **Pale mint `#EAFBE7`**, shaded with `#C9E6C4`. Costumes carry the color, and the body never changes tint. |
| Face | Two big oval eyes, small brows and a wide expressive mouth. No nose, ears or teeth detail. |
| Proportions | The head is the body. Eyes sit in the upper third. The character reads as a silhouette at 40 dp. |
| Free-avatar cousin | **Bean Bandit** is the mascot's bean-shaped cousin: the same face, outline and shading on a kidney-bean body in warm tan `#E8C9A0`. |

The first image batch is a **mascot reference sheet** (§5.1). Once the owner approves it, every later image reuses its body, face and proportions.

### Render: cel-shaded sticker
- Bold flat shapes with **2-step cel shading** (a base and one shadow tone, plus an optional small highlight). No gradients, textures or painterly strokes.
- A **thick dark outline** in `#08090A`, about 4 % of the canvas width on the outer silhouette and thinner inside.
- A **thin neon rim light** of `#7CFF3A` along one outer edge (upper right). It separates the character from the near-black map. This rim is drawn into the art; it isn't the app's glow, which stays reserved for key accents (ADR-0030).
- Front or three-quarter view, centered, on a **transparent background**: no ground shadow, scenery, border, text or watermark.

### Palette for art
The base colors are the mint body, the `#08090A` outline and the `#7CFF3A` rim. Costumes may use any saturated color, but avoid these as the dominant costume color:
- the five flavor hues (`#5BE4FF` `#7CFF3A` `#E9FF4A` `#FFA530` `#FF3B6B`), because the flavor ring around the pin carries them;
- official gold `#FFC83D`, which is reserved for the official marker. Gas Monarch's crown is the one exception, as a small detail.

Good costume colors are royal purple, deep blue, red, black, silver and white. The style sheet shows them against every ring.

### Content limits (PG-13, store-safe)
- Gas is drawn only as **stylized puffs and swirls**.
- Never draw buttocks, toilets, poop, stains, bodily fluids, nudity, weapons pointed at anyone, real brands, real people or flags.
- Nothing scary for a 13-year-old: the dragon and phantom are cute, not menacing.
- Faces stay friendly and mischievous, never mean (VoiceGuide: laugh with the absurd).
- App Store 4.3: the art sells a **character and a map**, not a soundboard. No speakers, sound waves or "fart button" imagery in the icon or store art.

### Free vs paid
Paid and free avatars have the same style and quality, with no rarity tiers or effects:
- a paid avatar gets a full costume with a prop;
- a free one is simpler, with at most one accessory.

Free must still look good. That keeps it honest under the "no dark patterns" rule.

## 2. Licences
Images are drawn by Claude. Which Claude terms apply, and whether the art can be protected, are open legal checks (`AssetApproach.md`, Risks). No sound tool is chosen, and the image fallback is Ideogram Plus. Before using any image or sound tool for real assets, check its **current** terms and record the answers in `art/LICENCES.md`, once per tool and plan:

1. Commercial use in a paid app is allowed on your plan, including in-app purchases.
2. You own the outputs, or the licence is exclusive enough to sell them. Note any revenue or company-size threshold that moves you to a higher plan.
3. Whether generations are public by default (a community gallery). Use the private mode if one exists, so unreleased paid avatars don't leak.
4. Any attribution requirement. If there is one, add the attribution to the app's licences screen.
5. The tool forbids or filters generating trademarked characters, and your prompts never name one.
6. Save a dated copy or screenshot of the terms page in the log.

Per batch, `art/LICENCES.md` gets one row per asset: the asset id, the tool, the plan, the date and the prompt file or brief. A sample row is in the file. Never commit an asset with no row.

## 3. Workflow per batch
**Images (Claude vector):**
1. Claude draws the item as SVG on top of the shared mascot file, from its brief in §5.
2. Claude renders it and checks it against §7 before showing it.
3. The owner sees a large view plus the pin in all five rings, and gives feedback. At most three rounds per image; after that, stop and rethink.
4. After approval, Claude saves the SVG master, exports the WebP, wires it in and replaces the placeholder.

The mascot sheet and three avatars go first, as the trial in `AssetApproach.md`.

**Sounds, and images if the vector trial fails (AI tool):**
1. Claude writes a prompt sheet for the batch from the templates below: one filled prompt per item, in `art/prompts/<batch>.md`.
2. The owner generates **4 variations per item**, with the approved reference sheet attached as an image reference every time (plus the tool's character-reference feature and a fixed seed, if it has them). The owner picks one.
3. The owner drops the masters (§6) into `art/inbox/`, named with the asset id, for example `avatar_silent_ninja.png`.
4. Claude reviews each against the checklist in §7, converts and places it, wires it in and replaces the placeholder. Rejects go back with the reason.

## 4. Sizes, formats and naming (summary)

| Asset | Master | Shipped (Claude converts) | Path | Name |
|---|---|---|---|---|
| Avatar / pin | SVG, 1024 × 1024 canvas, transparent | 384 × 384 WebP, transparent, quality 90 | `shared/src/commonMain/composeResources/drawable/` | `<item_id>.webp`, for example `avatar_gas_monarch.webp` |
| Mascot reference sheet | SVG, 2048 × 1024 canvas | not shipped | `art/masters/mascot/` | `mascot_reference_v<N>.svg` |
| Illustration | SVG, 1024 × 1024 canvas, transparent | 600 px wide WebP, transparent | `shared/src/commonMain/composeResources/drawable/` | `illo_<slot>.webp`, for example `illo_empty_feed.webp` |
| App icon | SVG, 1024 × 1024 canvas, **opaque**, no text | platform sets (§5.3) | `androidApp/src/{main,dev}/res/`, `iosApp/iosApp/Assets.xcassets/AppIcon*.appiconset/` | platform names |
| Sound | the generator's WAV or MP3, best quality | WAV PCM 16-bit mono 44.1 kHz, normalized (§5.5) | `shared/src/commonMain/composeResources/files/sounds/` | `<item_id>.wav` |

- Masters are kept in `art/masters/<type>/`, named like the shipped file, so an asset can be re-exported at a new size without redrawing it. If an image comes from an AI tool instead, its master is a PNG of the same size.
- The file name is always the catalog `item_id`, and `asset_ref` equals `item_id` (DataContracts §3.13). Compose resource names allow only lowercase letters, digits and `_`, which the ids already satisfy.
- A new item gets a new id. Ids are permanent once a store product uses them (OwnerTodo §F).
- Why 384 px: the largest avatar is the 96 dp profile hero, which at the 4× Android density is 384 px. The 112 dp share-card marker is drawn into the share image at a lower scale.

## 5. Templates

For images drawn by Claude, the **specs and briefs** below are the instructions, and the prompt text is only for the AI-tool fallback. Sounds use the templates.

Fill the `[BRACKETS]`. Keep the rest word for word: the fixed text is what keeps a batch consistent. **Avoid** lists are for tools with a negative-prompt field; otherwise append "Avoid: …".

### 5.1 Mascot reference sheet (first batch, once)
```
Character reference sheet for an original cartoon mascot: a small, round, puffy gas-cloud creature
made of 3–4 soft round lobes, wider than tall, pale mint body (#EAFBE7) with soft mint shadow (#C9E6C4),
stubby arms, no legs, floating, a small wispy curl trailing at the bottom left. Two big oval eyes,
small brows, wide expressive mouth, no nose. Friendly and mischievous.
Show: front view, three-quarter view, side view, back view, and six expressions (smug, surprised,
laughing, sneaky, proud, embarrassed). Cel-shaded sticker style: bold flat shapes, two-step cel shading,
thick dark charcoal outline (#08090A), thin neon green rim light (#7CFF3A) on the upper right edge.
Plain white background, evenly spaced, no text, no labels.
Avoid: realistic, 3D render, gradients, texture, photo, text, watermark, legs, teeth, nose, scary.
```
The owner approves one sheet. It becomes `art/masters/mascot/mascot_reference_v<N>.svg` (starting at v1), and every later image reuses its shapes. With an AI tool, a PNG export of it is attached to every prompt.

### 5.2 Avatar / pin
**Spec:**
- The art sits inside the circular avatar and the flavor-ringed map pin (46 dp pin with a 3 dp ring, so about 40 dp of art; `MapMarkerGeometry`).
- The character, costume and prop must fit inside the **central circle at 80 % of the canvas**; nothing important outside it. The app draws the art on a dark surface inside the ring.
- The same file serves the pin, the profile avatar (24–96 dp), the wardrobe tile and the share card.

**Template:**
```
Cel-shaded cartoon sticker of the mascot from the attached reference sheet: the pale mint (#EAFBE7)
round gas-cloud creature, same face and proportions, dressed as [COSTUME], [PROP].
Expression: [EXPRESSION]. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: [COSTUME COLORS].
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Briefs for the launch avatars.** Names and lines come from the catalog. Claude turns each row into a filled prompt sheet in the `assets-avatars` epic.

| Item id | Name | Costume | Prop | Expression | Costume colors |
|---|---|---|---|---|---|
| `avatar_free_cloud` | Cloud Nine | none: the plain mascot | none | content, eyes half-closed, little smile | none |
| `avatar_free_bean` | Bean Bandit | the **bean cousin** body (§1), a black bandit eye-mask | none | sneaky grin | black mask |
| `avatar_gas_monarch` | The Gas Monarch | a royal robe with an ermine collar, a small crown | a scepter topped with a swirl puff | smug, chin up | royal purple, white, small gold crown |
| `avatar_silent_ninja` | Silent Ninja | a ninja hood and mask with only the eyes showing | one tiny puff trailing behind | sly, narrowed eyes | charcoal black, deep blue sash |
| `avatar_methane_astronaut` | Methane Astronaut | a bubble space helmet, a small chest panel | a mini jetpack puffing gas | thrilled, wide eyes | white, silver, red accents |
| `avatar_wind_wizard` | Wind Wizard | a pointy wizard hat and robe with swirl patterns | a wooden staff with a spiral top | mischievous, one brow raised | deep blue, silver swirls |
| `avatar_chef_chili` | Chef Chili | a tall chef's toque and neckerchief | a big red chili pepper held up | proud, cheeks puffed | white, red neckerchief, red chili |
| `avatar_toot_bot` | Toot-Bot 3000 | a boxy robot shell: antenna, rivets, a dial on the chest, mint face on a screen | an exhaust pipe puffing | cheerful, pixel-ish eyes | silver, steel blue |
| `avatar_phantom_whiff` | Phantom Whiff | a ghost sheet in solid color (a see-through one turns muddy on the dark map) draped over the body, wispy edges | none | spooky-cute "boo", playful | white with a faint lavender tint |
| `avatar_backdraft_dragon` | Backdraft Dragon | a dragon onesie hood with small horns, little wings, a spiky tail | a small cute flame puff behind it (not menacing) | cocky grin | deep red, warm orange belly |

### 5.3 App icon
**Direction:** the mascot's face forming, or peeking out of, a **map pin**, on near-black `#08090A` with a soft neon `#7CFF3A` glow behind it. No text and no sound imagery (4.3).

**Template:**
```
App icon. The mascot from the attached reference sheet (pale mint round gas-cloud creature, same face)
[peeking out of the top of / shaped as] a bold map pin, centered, large and simple, readable at 29 px.
Near-black background (#08090A) with a soft neon green (#7CFF3A) glow behind the pin.
Cel-shaded sticker style, thick dark outline, thin neon rim light. Square 1:1, full-bleed, opaque,
no rounded corners, no text, no letters, no border.
Avoid: text, speaker, sound waves, toilet, buttocks, poop, gradients-heavy, photo, 3D render.
```

**Deliverables:** the owner approves one master; Claude derives the rest.
- **iOS:** 1024 px light (opaque); **dark** (the pin and mascot on a transparent background, with the glow removed; iOS adds the dark backdrop); **tinted** (a grayscale version of the dark one).
- **Android adaptive icon:**
  - foreground: 108 dp canvas, with the pin and mascot inside the **central 66 dp safe zone**;
  - background: solid `#08090A`;
  - **monochrome** layer: a single-color silhouette, for themed icons.
- **Legacy PNGs** for the mipmap densities.
- **Play Store icon:** 512 px.
- **Dev variant:** the same art with a lime `#E9FF4A` band labeled "DEV" across the bottom, added by Claude. It goes in the `dev` flavor and the Debug-dev / Release-dev icon sets, so the two installs are easy to tell apart.

### 5.4 Illustrations (empty states, onboarding, errors, share card)
**Spec:**
- A **spot illustration**: the mascot (Cloud Nine, uncostumed, unless the slot says otherwise) acting out the situation with one or two props, on a transparent background with no scenery rectangle.
- It shows at about 160–200 dp (`EmptyState` / `ErrorState` art slot, `StateViews.kt`).
- Keep it readable at 120 dp: one action and one idea.
- The `assets-brand` epic lists the slots. Examples: `illo_empty_map` (a confused cloud with a question mark, DesignSpecification §9.9), `illo_empty_feed`, `illo_offline`, `illo_error`, `illo_onboarding_<n>`, `illo_share_card`.

**Template:**
```
Spot illustration of the mascot from the attached reference sheet (pale mint round gas-cloud creature,
same face and proportions) [ACTION], with [PROP(S)]. Expression: [EXPRESSION].
Cel-shaded sticker style: bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A),
thin neon green rim light (#7CFF3A) on the upper right edge. Centered, the whole scene fits inside a
centered circle covering 85% of the image. Transparent background, no scenery, no ground, no text.
Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, buttocks, toilet, poop, scary.
```

### 5.5 Sounds
**Spec** (Claude normalizes; the owner only picks the takes):

| Property | Target |
|---|---|
| Format | WAV, PCM 16-bit, **mono**, 44.1 kHz (`bundledSoundPath` expects `.wav`) |
| Length | 0.4–2.0 s. Most land at 0.8–1.5 s. Rapid Fire and Drumroll Finale may use the full 2.0 s. |
| Loudness | **-16 LUFS** integrated (±1 LU), true peak ≤ **-1 dBTP**, so every sound plays at the same level. Very short clips are matched by ear to the others. |
| Edges | ≤ 20 ms of silence before the onset, a 30 ms fade-out, no click at either end |
| Size | ≤ 180 KB per file (2 s × 44.1 kHz × 16-bit mono ≈ 176 KB) |
| Content | **Dry, comedic, cartoon-style.** No voices or words, no music bed (a short brass or drum element is fine where the brief names it), no wet or splat sounds (PG-13), no background noise, no long reverb tail. |
| Brand sting | none: the sounds are the item, nothing is added (owner decision 2026-12-19) |

**Template** (for a text-to-sound-effect generator; set the duration field to `[SECONDS]` if the tool has one):
```
Short comedic cartoon fart sound effect: [CHARACTER]. [SECONDS] seconds, single sound, dry close
microphone, clean start, no music, no voice, no words, no background noise, no reverb, not wet.
```
Generate **4–8 takes** per sound and pick the funniest one that is also clean.

**Briefs for the launch sounds:**

| Item id | Name | `[CHARACTER]` | `[SECONDS]` |
|---|---|---|---|
| `sound_free_classic` | The Classic | a medium, round, honest toot with a slight rise at the end | 1.0 |
| `sound_free_squeak` | Polite Squeak | a tiny, high, embarrassed squeak, quick and polite | 0.6 |
| `sound_free_thunder` | Rolling Thunder | a deep, low, rumbling blast that rolls on and fades | 1.6 |
| `sound_trumpet_solo` | Trumpet Solo | a brassy, trumpet-like toot with a proud fanfare shape | 1.4 |
| `sound_motorboat` | Motorboat | a rapid, rubbery, flapping putter like a small outboard motor revving | 1.6 |
| `sound_sad_balloon` | Sad Balloon | a slow, deflating, descending squeal like air leaking from a balloon | 1.8 |
| `sound_startled_duck` | Startled Duck | two short quack-like honks, surprised | 0.8 |
| `sound_drumroll` | Drumroll Finale | a fluttering buildup like a drumroll, then one punchy final pop | 2.0 |
| `sound_bathtub_bubbles` | Bathtub Bubbles | muffled, bubbly blub-blub, like bubbles rising in bathwater (playful, not wet-gross) | 1.2 |
| `sound_squeaky_chair` | Squeaky Chair Alibi | a creaky, squeaky stretch that could almost be a leather chair | 1.0 |
| `sound_foghorn` | Foghorn | a long, deep, booming horn-like blast | 1.8 |
| `sound_rapid_fire` | Rapid Fire | a quick machine-gun series of short pops | 1.6 |

### 5.6 UI icons
The tab bar, buttons and inline icons stay **vector line icons**, made by Claude as Compose vector drawables: a 2 dp stroke, rounded caps, in the DesignSpecification "Icon style" section. The mascot style is for characters and illustrations only. Emoji stand-ins (for example 🏛️ ⭐ on the official marker) are replaced in the epic that owns the screen.

## 6. Repo layout
```
art/
  LICENCES.md            one row per shipped asset (§2)
  prompts/<batch>.md     filled prompt sheets
  inbox/                 owner drops tool-made files (sounds) here; emptied after intake (git-ignored)
  masters/
    mascot/  avatars/  illustrations/  icon/   SVG masters (tracked)
    sounds/              the chosen raw takes, before normalization (tracked)
shared/src/commonMain/composeResources/
  drawable/<item_id>.webp, illo_<slot>.webp      shipped images
  files/sounds/<item_id>.wav                     shipped sounds
```
Claude runs the conversion at intake:
- images: render the SVG master to a 1024 px transparent PNG, then `cwebp -q 90 -alpha_q 100 -resize 384 384` (illustrations: `-resize 600 0`);
- sounds: two-pass `ffmpeg … loudnorm=I=-16:TP=-1:LRA=7`, then `-ac 1 -ar 44100 -sample_fmt s16`, trim and fade.

## 7. Intake checklist (Claude, per asset)
- [ ] It's the same mascot as the reference sheet: face, proportions, mint body, outline and rim.
- [ ] It fits the safe circle (80 % for avatars, 85 % for illustrations, 66/108 for the Android icon foreground).
- [ ] The background is transparent (the icon master is opaque). There are no stray pixels, text, signatures or watermarks.
- [ ] It reads at its smallest size: avatars on a 40 dp pin in all five flavor rings (style sheet), illustrations at 120 dp.
- [ ] Content limits (§1) are respected, with no flavor hue or gold as the dominant costume color.
- [ ] Sounds meet the spec in §5.5, measured, not guessed.
- [ ] The `art/LICENCES.md` row exists.
- [ ] It's named `<item_id>` and placed per §4. The parity tests (`BundledSoundsParityTest`, catalog tests) pass.
