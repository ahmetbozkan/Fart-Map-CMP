# Prompt sheet: avatars, batch 1

Eleven images: the mascot reference sheet, then the 10 launch avatars (2 free, 8 paid). Built from the art bible's templates (`planning/design/ArtBible.md` §5.1, §5.2) and the names in `backend/catalog/`.

> **Out of date (2026-12-27).** Claude draws the images as vector art, and the style changed: avatars are separate comic characters, not one mascot in costumes. The current briefs are in `planning/design/ArtBible.md` §5.2. If an AI tool is ever needed, rewrite these prompts first. The catalog names and lines are still right.

## Before you start
1. **Pick the image tool.** The first candidate is Ideogram Plus. It needs to accept a reference image. Check its current terms and fill the "Tools" row in `art/LICENCES.md` (art bible §2): commercial use including in-app purchases, who owns the images, and whether they are public by default.
2. **Turn on private mode** if the tool has one, so the paid avatars don't show up in a public gallery.

## Order
1. **Mascot sheet first.** Make a few, pick one, save it as `art/inbox/mascot_reference_v1.png` and stop there. Claude checks it before you go on, because every avatar copies it.
2. **Cloud Nine and The Gas Monarch next,** as a test: the plainest and one of the busiest. If both look like the same character, the rest will work.
3. **Then the other eight.**

For each avatar, attach the approved mascot sheet, paste the prompt, make **4 variations** and pick one. Reuse the same seed if the tool has one.

## Saving
- PNG, square, at least 1024 × 1024, no upscaled screenshots.
- Put it in `art/inbox/` under the file name given with the prompt. The folder isn't committed; Claude moves the files on.
- **No transparent background in your tool?** Replace the sentence that starts with "Transparent background" by: `Plain solid magenta background (#FF00FF), no ground shadow, no scenery, no border, no text. Square 1:1.` Claude removes the magenta.
- **Separate field for things to avoid?** Move the "Avoid" part there, without the word "Avoid:".

## Pick the variation that
- is clearly the same character as the sheet: same eyes, mouth and mint body
- still reads when you shrink it to the size of a fingernail
- keeps hat, props and tail well inside the image, with empty space all around
- has no text, signature, extra arms or legs

## 0. Mascot reference sheet
Save as `mascot_reference_v1.png` (2048 × 1024 or larger, white background)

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

## 1. Cloud Nine
Free · "Light, fluffy, guilty." · Save as `avatar_free_cloud.png`

```
Cel-shaded cartoon sticker of the mascot from the attached reference sheet: the pale mint (#EAFBE7)
round gas-cloud creature, same face and proportions, with no costume and no prop.
Expression: content, eyes half-closed, a small blissful smile. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: none, only the mint body.
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Watch for:** It's the plain mascot, so it must match the reference sheet exactly. Every other avatar is judged against it.

## 2. Bean Bandit
Free · "Steals beans, leaves clues." · Save as `avatar_free_bean.png`

```
Cel-shaded cartoon sticker of the bean-shaped cousin of the mascot from the attached reference sheet: the same
eyes, brows, mouth, stubby arms, outline and shading, but on a plump kidney-bean body in warm tan (#E8C9A0)
with a darker tan shadow (#CFA877), no cloud lobes, no legs, floating. It wears only a black bandit eye-mask, no prop.
Expression: a sneaky sideways grin. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: black mask.
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Watch for:** The only avatar with another body. Reject it if the body has cloud lobes or turns mint.

## 3. The Gas Monarch
Paid · "Rules the room. Clears it too." · Save as `avatar_gas_monarch.png`

```
Cel-shaded cartoon sticker of the mascot from the attached reference sheet: the pale mint (#EAFBE7)
round gas-cloud creature, same face and proportions, dressed as a monarch in a royal
robe with a white ermine collar and a small crown, holding a scepter topped with a swirl-shaped puff.
Expression: smug, chin up. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: royal purple robe, white collar, a small gold crown as the only gold.
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Watch for:** Gold stays small: a big golden crown would look like the official marker.

## 4. Silent Ninja
Paid · "Strikes without a sound. Leaves a trace." · Save as `avatar_silent_ninja.png`

```
Cel-shaded cartoon sticker of the mascot from the attached reference sheet: the pale mint (#EAFBE7)
round gas-cloud creature, same face and proportions, dressed as a ninja in a hood
and mask that leave only the eyes showing, with a sash and one tiny round puff trailing behind, empty hands.
Expression: sly, narrowed eyes. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: charcoal black hood (#2A2D33, clearly lighter than the outline), deep blue sash.
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Watch for:** Black on a black map: check that the hood stands out from the outline. No sword or throwing star.

## 5. Methane Astronaut
Paid · "Powered by questionable fuel." · Save as `avatar_methane_astronaut.png`

```
Cel-shaded cartoon sticker of the mascot from the attached reference sheet: the pale mint (#EAFBE7)
round gas-cloud creature, same face and proportions, dressed as an astronaut in a
round clear bubble helmet and a white suit with a small chest panel, wearing a mini jetpack that puffs small round clouds.
Expression: thrilled, wide eyes. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: white, silver, red accents.
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Watch for:** The face must stay clear behind the helmet, with one small highlight at most. No flag or agency logo.

## 6. Wind Wizard
Paid · "Summons gusts on command. Mostly on command." · Save as `avatar_wind_wizard.png`

```
Cel-shaded cartoon sticker of the mascot from the attached reference sheet: the pale mint (#EAFBE7)
round gas-cloud creature, same face and proportions, dressed as a wizard in a pointy
hat and a robe with swirl patterns, holding a wooden staff with a spiral top.
Expression: mischievous, one brow raised. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: deep blue hat and robe, silver swirls, brown staff.
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Watch for:** The hat tip and the staff are the parts most likely to leave the circle.

## 7. Chef Chili
Paid · "Every recipe ends the same way." · Save as `avatar_chef_chili.png`

```
Cel-shaded cartoon sticker of the mascot from the attached reference sheet: the pale mint (#EAFBE7)
round gas-cloud creature, same face and proportions, dressed as a chef in a tall white
toque and a red neckerchief, proudly holding up one big red chili pepper.
Expression: proud, cheeks puffed. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: white toque, red neckerchief, red chili with a green stem.
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Watch for:** It's in the starter pack, so many people see it first. The chili must read at pin size.

## 8. Toot-Bot 3000
Paid · "Fully automated emissions." · Save as `avatar_toot_bot.png`

```
Cel-shaded cartoon sticker of the mascot from the attached reference sheet: the pale mint (#EAFBE7)
round gas-cloud creature, same face and proportions, dressed as a robot in a boxy metal
shell with an antenna, rivets and a round dial on the chest, its mint face shown on a square screen, with a small
exhaust pipe on its side puffing small round clouds.
Expression: cheerful, blocky pixel-style eyes. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: silver, steel blue.
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Watch for:** The mint face on the screen keeps it recognizable. No letters or numbers on the dial.

## 9. Phantom Whiff
Paid · "You can't see it. You know it's there." · Save as `avatar_phantom_whiff.png`

```
Cel-shaded cartoon sticker of the mascot from the attached reference sheet: the pale mint (#EAFBE7)
round gas-cloud creature, same face and proportions, dressed as a cute ghost under a
simple draped sheet with wispy edges and cut-out holes for the big eyes and the mouth, no prop. The sheet is drawn
as solid flat color, not see-through.
Expression: spooky-cute, mid "boo", playful. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: white with a faint lavender tint (#EDE6FA), lavender shadow (#C9BCE6).
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Watch for:** Solid color on purpose: a see-through ghost would turn muddy on the dark map.

## 10. Backdraft Dragon
Paid · "Breathes fire. From the wrong end." · Save as `avatar_backdraft_dragon.png`

```
Cel-shaded cartoon sticker of the mascot from the attached reference sheet: the pale mint (#EAFBE7)
round gas-cloud creature, same face and proportions, dressed in a dragon onesie: a hood
with two small horns framing the mint face, little wings and a spiky tail, with one small cute flame puff floating
behind the tail.
Expression: cocky grin. Three-quarter front view, centered, the whole character including the prop
fits inside a centered circle covering 80% of the image, generous empty margin.
Bold flat shapes, two-step cel shading, thick dark charcoal outline (#08090A), thin neon green rim light
(#7CFF3A) on the upper right edge. Costume colors: deep red onesie (#9E1F24), warm orange belly patch.
Transparent background, no ground shadow, no scenery, no border, no text. Square 1:1.
Avoid: realistic, 3D render, gradients, texture, text, watermark, nose, teeth, legs, buttocks, toilet, poop, stains,
scary, weapons, real brands.
```

**Watch for:** Keep the flame small and separate from the body, and cute. It's a costume, so the mint face stays visible.

## When the files are in
Claude checks each one against the art bible §7 (same mascot, safe circle, transparency, readable at 40 dp in all five ring colors, content limits). Rejects come back with the reason and a changed prompt. Add one row per avatar under "Assets" in `art/LICENCES.md`, or tell Claude the tool, plan and date to fill in.
