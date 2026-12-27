---
name: avatar-art
description: Draw or change a Fart Map avatar / map pin image as vector art in the printed gag-comic style, fit it to the pin circle, show drafts and save the approved SVG. Use for a new avatar, a cosmetic drop, a seasonal pack, or a fix to an existing avatar drawing. Not for sounds, and not for the app icon or mascot until their style is decided.
---

# Avatar art

Claude draws, the owner gives feedback only. The style is `planning/design/ArtBible.md` §1, the briefs are §5.2. All drawings live in `art/source/comic.py`; `art/source/render.py` fits and checks them (Python 3.8+ and Chrome, no packages; on the Mac the command is `python3`).

## 1. Agree on the gag
Before drawing, give the owner one line per avatar: who it is, what goes wrong, what the face does.
- Start from the fart joke that fits the name and catalog line, not from a cute character. A detail that isn't part of the joke (a pretty flame, a sparkle) doesn't count.
- The audience is mainly 18+, but 13-year-olds and the stores see it too. The humor is in the face and the timing.
- Pick a different gas shape, pose and dominant color from the existing set. Look at the whole set first.
- A new item needs the owner's OK on its name and id. Ids are permanent once a store product uses them.

## 2. Draw it
Add one function to `comic.py`, and one `(item id, function)` pair to `ORDER`. Read `dragon()` and `bean()` first as examples.

| Helper | Use |
|---|---|
| `a=Art('key')` | New drawing. The key is short and unique |
| `a.part(path, color, dots, ...)` | Inked shape with a halftone shadow. Draw back to front |
| `a.raw(...)` with `ink()`, `blob()`, `el()` | Lines, flat patches and ellipses without a cream edge |
| `a.open(transform)` / `a.close()` | Tilt or move a group |
| `scal(points)` | Puffy cloud outline |
| `eye()`, `sweat()`, `swirl()`, `fly()` | The shared details |

- Canvas 1024 × 1024. Keep parts near the center; the tool scales and centers the result, so overall size doesn't matter.
- Every avatar has green gas (`GAS`, `GASL`, `GASD`) and one dead fly.
- Pass `sil=False` for parts inside the body, and `il=` to leave the line open where a limb joins the body.

## 3. Render and look
```bash
python art/source/render.py <id> [<id> ...]   # fits them, checks them, makes art/inbox/render/review.png
```
Open `review.png` and check it yourself before the owner sees it:
- [ ] The joke is clear without the name.
- [ ] The gas and the face still read on the small pins, in all five rings. Tiny gas is the most common miss: make it bigger than feels right.
- [ ] It doesn't look like something else. Seen before: arms that became cat ears, a brown bean and stepped puffs that looked like poop.
- [ ] No bare butt, toilet, poop, stains or weapons (art bible §1, content limits). A tail, robe or clothes cover the spot the gas comes from.
- [ ] No flavor hue or official gold as the character's main color.
- [ ] No stray slivers, cut-off lines, or brows and lines that vanish on dark parts.
- [ ] It fits next to the rest of the set (bottom row).

Fix what fails, then render again.

## 4. Show the owner
Send `review.png`, with one line on the joke and an honest note on the weakest part. At most three feedback rounds per image; after that, stop and rethink the gag. Drafts stay uncommitted until the owner approves.

## 5. Save the approved ones
Only after a clear yes:
```bash
python art/source/render.py --approve <id> [<id> ...]   # writes art/masters/avatars/<id>.svg
python art/source/render.py                             # every avatar must say "same as master"
```
- Add a row per avatar in `art/LICENCES.md` (tool "Claude (vector)", the approval date, the brief). Never write a plan or terms the owner hasn't confirmed.
- Update the brief in `ArtBible.md` §5.2 so it matches the drawing.
- Commit `comic.py`, `fits.json` and the SVG together.

## 6. Put them in the app
```bash
python art/source/render.py --export <id> [<id> ...]   # writes the 384 px <id>.webp into composeResources/drawable/
```
- Add the id to `avatarImages` in `shared/.../core/design/components/AvatarArt.kt`. Every screen, both map hosts and the share card read it from there.
- A changed master needs a new export too: nothing else notices an outdated WebP.
- `BundledAvatarsParityTest` fails until the catalog, that map and the files match: `./gradlew :shared:testAndroidHostTest`.

"DIFFERS from master" on an avatar you didn't mean to change means a shared helper or `fits.json` changed. Undo that, or show the owner the new look.

## Not covered here
- Selling a new item: catalog entry, store product and price follow the `monetization` skill and DataContracts §3.13.
