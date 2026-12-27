# Art bible

How every asset looks, sounds, is named, and where it goes. **Images:** Claude draws them as vector art (SVG) and the owner gives feedback (`AssetApproach.md`, decided 2026-12-26). **Sounds:** the owner generates them with an AI tool from the templates here. Claude converts, places and wires everything in (`assets-avatars`, `assets-sounds` and `assets-brand` in `docs/breakdown/epics/`).

- Decided with the owner on 2026-12-19 (epic `art-bible`). The image style changed on 2026-12-27 (§1).
- Visual reference sheet: `docs/breakdown/epics/05-art-bible/mockups/style.html`. Its mascots show the old style; the ring colors still apply.
- Builds on Neon Gas (ADR-0030, `DesignSpecification.md`) and the voice in `VoiceGuide.md`.
- The catalog ids come from `backend/catalog/*.json` and DataContracts §3.13.

## 1. Style

**Style v2, "printed gag comic" (owner, 2026-12-27).** It replaces the mint mascot in costumes and the cel-shaded sticker look, which read as generic and AI-made. The humor aims at adults, and the content stays safe for 13+.

### The characters
Every avatar is **its own character, caught in the act**. There is no shared body or face. These things tie the set together:

| Trait | Rule |
|---|---|
| The gag | Each image tells one fart joke that fits the character's name and catalog line. If you cover the gas and the joke is still there, it's a good one. |
| Toxic green gas | Always the same `#7CFF3A`, with a `#E4FF8A` core where it's strongest and `#2FA82A` dots. Its shape fits the character: a fire blast, a sneaky ribbon, square puffs. |
| The fly | One dead fly near the gas, with a white cross for an eye. It's a detail for the large view and doesn't need to read on a pin. |
| Face | The expression carries the joke: straining, pretending nothing happened, panicking. Uneven, bulging or half-closed eyes are welcome. Noses, teeth, tongues, ears and legs are allowed. |
| Attitude | Odd and a bit ugly beats cute. Avoid round baby proportions, sparkly eyes and a neutral smile. |

**The brand mascot** for the app icon and illustrations is **open**: the owner decides it separately, in this style.

### Render: cheap comic print
- **Ink:** `#120E14` lines, about 1.5 % of the canvas width, that swell on one side like a brush.
- **Misprint:** the color sits a few pixels up and to the right of the ink, so a thin cream sliver shows on the other side.
- **Shadows are halftone dots** in one darker tone, on the lower left. No gradients, no soft shading.
- **Cream die-cut edge** (`#FFF4DC`) around the whole figure, about 2.5 % of the canvas width. It separates the art from the dark map. There is no neon rim.
- Any view that sells the joke, on a **transparent background**: no ground shadow, scenery, text or watermark.

### Palette for art
Two or three strong, flat colors per character, plus the green gas. Avoid these as the dominant color of the **character**:
- the flavor hues (`#5BE4FF` `#7CFF3A` `#E9FF4A` `#FFA530` `#FF3B6B`), because the flavor ring around the pin carries them. The gas is the exception: it is always green;
- official gold `#FFC83D`, which is reserved for the official marker. Gas Monarch's crown is the one exception, as a small detail.

Good character colors are royal purple, deep blue, red, steel and white.

### Content limits (PG-13, store-safe)
- Gas is drawn only as **stylized puffs, swirls, ribbons and flames**. It may clearly come from behind a character, but the spot itself is covered by a tail, robe or clothes.
- Never draw buttocks, toilets, poop, stains, bodily fluids, nudity, weapons pointed at anyone, real brands, real people or flags.
- Nothing scary for a 13-year-old: the dragon and phantom are ridiculous, not menacing.
- The joke is on the character's situation, never mean about a kind of person (VoiceGuide: laugh with the absurd).
- App Store 4.3: the art sells a **character and a map**, not a soundboard. No speakers, sound waves or "fart button" imagery in the icon or store art.

### Free vs paid
Paid and free avatars have the same style and quality, with no rarity tiers or effects:
- a paid avatar gets a full scene: a character, a prop and a gag;
- a free one is simpler, with one character and a smaller gag.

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
1. Claude draws the item as SVG with the shared style code (ink, dots, cream edge, gas, fly), from its brief in §5, following the `avatar-art` skill.
2. Claude renders it and checks it against §7 before showing it.
3. The owner sees a large view plus the pin in all five rings, and gives feedback. At most three rounds per image; after that, stop and rethink.
4. After approval, Claude saves the SVG master, exports the WebP, wires it in and replaces the placeholder.

**Sounds, and images if the vector trial fails (AI tool):**
1. Claude writes a prompt sheet for the batch from the templates below: one filled prompt per item, in `art/prompts/<batch>.md`.
2. The owner generates **4 variations per item**, with the approved reference sheet attached as an image reference every time (plus the tool's character-reference feature and a fixed seed, if it has them). The owner picks one.
3. The owner drops the masters (§6) into `art/inbox/`, named with the asset id, for example `avatar_silent_ninja.png`.
4. Claude reviews each against the checklist in §7, converts and places it, wires it in and replaces the placeholder. Rejects go back with the reason.

## 4. Sizes, formats and naming (summary)

| Asset | Master | Shipped (Claude converts) | Path | Name |
|---|---|---|---|---|
| Avatar / pin | SVG, 1024 × 1024 canvas, transparent | 384 × 384 WebP, transparent, quality 90 | `shared/src/commonMain/composeResources/drawable/` | `<item_id>.webp`, for example `avatar_gas_monarch.webp` |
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

### 5.1 Mascot reference sheet
Dropped on 2026-12-27: avatars no longer share one mascot. The brand mascot for the icon and illustrations is decided separately.

### 5.2 Avatar / pin
**Spec:**
- The art sits inside the circular avatar and the flavor-ringed map pin (46 dp pin with a 3 dp ring, so about 40 dp of art; `MapMarkerGeometry`).
- The character, gas, fly and prop must fit inside the **central circle at 80 % of the canvas**; nothing important outside it. The app draws the art on a dark surface inside the ring.
- The same file serves the pin, the profile avatar (24–96 dp), the wardrobe tile and the share card.

**Briefs for the launch avatars.** Names and lines come from the catalog.

| Item id | Name | The gag | Expression | Colors |
|---|---|---|---|---|
| `avatar_free_cloud` | Cloud Nine | He lies back on his own green cloud with his feet up. The fly went to heaven and has a halo. | pure relief, eyes rolled up | pale blue-white, pink cheeks |
| `avatar_free_bean` | Bean Bandit | A masked bean tiptoes away, and the puffs right behind him give him away. | shifty side-eye, crooked grin with a gold tooth | light tan with red speckles (never plain brown), black mask |
| `avatar_gas_monarch` | The Gas Monarch | An old king sips tea on his throne, pinky out, while a green cloud creeps from under his robe. | bored, looking away | purple, white, wood, small gold crown |
| `avatar_silent_ninja` | Silent Ninja | He tiptoes away with a finger to his mask, trailing a long green ribbon. | sly side-eye, one sweat drop | deep blue, red headband |
| `avatar_methane_astronaut` | Methane Astronaut | Gas is his thruster, and it's filling his helmet up to the nose. The fly's helmet didn't help either. | panic, eyes on the rising gas | white, red collar |
| `avatar_wind_wizard` | Wind Wizard | His own gust blows up under his robe, and he holds it down with both hands. Striped socks show. | shocked "oh" | deep blue, white beard |
| `avatar_chef_chili` | Chef Chili | He proudly holds up the chili while his face turns red, his cheeks puff and it leaks out behind him. | about to burst | white, red |
| `avatar_toot_bot` | Toot-Bot 3000 | Its exhaust pipe makes identical square puffs on schedule. | blank pixel smile, thumbs-up | steel, yellow claw |
| `avatar_phantom_whiff` | Phantom Whiff | Someone in a bedsheet and sneakers has a clothespin on the nose, and it isn't helping. | one eye bulging, tongue out | white, faint lavender |
| `avatar_backdraft_dragon` | Backdraft Dragon | His tail is thrown out of the way of a toxic green fire blast. | straining: one eye shut, one popping, teeth gritted | red, orange |

### 5.3 App icon
> **Style open (2026-12-27).** The mascot and icon are decided separately, in style v2. The mascot look in the direction and template below is out of date; the deliverables still apply.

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
> **Style open (2026-12-27),** like the icon. The sizes and slots still apply.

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
  source/                the code that draws the avatars: `comic.py` (style and characters), `render.py` (fits and checks them); how-to in the `avatar-art` skill
  masters/
    mascot/  avatars/  illustrations/  icon/   SVG masters (tracked)
    sounds/              the chosen raw takes, before normalization (tracked)
shared/src/commonMain/composeResources/
  drawable/<item_id>.webp, illo_<slot>.webp      shipped images
  files/sounds/<item_id>.wav                     shipped sounds
```
Claude runs the conversion at intake:
- avatars: `python art/source/render.py --export` draws the SVG masters straight to 384 px transparent WebP at quality 90, using Chrome (no `cwebp` needed). Illustrations will need the same at 600 px wide;
- sounds: two-pass `ffmpeg … loudnorm=I=-16:TP=-1:LRA=7`, then `-ac 1 -ar 44100 -sample_fmt s16`, trim and fade.

## 7. Intake checklist (Claude, per asset)
- [ ] It follows style v2 (§1): own character, one clear gag, green gas, fly, ink, halftone dots and cream edge.
- [ ] It fits the safe circle (80 % for avatars, 85 % for illustrations, 66/108 for the Android icon foreground).
- [ ] The background is transparent (the icon master is opaque). There are no stray pixels, text, signatures or watermarks.
- [ ] It reads at its smallest size: avatars on a 40 dp pin in all five flavor rings (style sheet), illustrations at 120 dp.
- [ ] Content limits (§1) are respected, with no flavor hue or gold as the character's dominant color.
- [ ] Sounds meet the spec in §5.5, measured, not guessed.
- [ ] The `art/LICENCES.md` row exists.
- [ ] It's named `<item_id>` and placed per §4. The parity tests (`BundledSoundsParityTest`, catalog tests) pass.
