# HTML mockups

A mockup is how the owner sees and approves a screen before any Kotlin is written. It's a reference for the build, not code to port.

## Rules

- **One file per screen:** `docs/breakdown/epics/NN-<id>/mockups/<screen>.html`, self-contained (inline CSS, no network, no build step). The journey flow map is `mockups/flow.html`.
- **Use the kit.** Once the design system exists, link the design system's kit (`docs/breakdown/design/kit.css`) with a relative path, and use only its tokens and components. A screen that needs something the kit lacks says so; adding it to the kit and to Compose is part of that chunk.
- **Phone frame:** 390 × 844 logical px per state, dark theme first if that's the app's theme, safe areas shown.
- **All states side by side** in one file: normal, loading, empty, error/offline, plus any state the screen file lists (locked item, first-time user, own vs someone else's post). Label each frame.
- **Real copy** in the product's humor voice, not lorem ipsum. Copy is a proposal; final strings get settled in the build.
- **Placeholder art** is clearly marked (a labeled box or a simple vector), with the asset's id from the art bible when known.
- **Interactions:** describe taps, transitions and animation in short notes beside the frame; a click-through between states only when the interaction is the point.

## Design-system chunk (before the kit exists)

Make 2–3 genuinely different directions as one file each (or one file with the directions side by side), each showing the same 2–3 key screens (map, log, detail) so they're comparable. After the owner picks, the chosen direction becomes `kit.css` plus a component sheet (`docs/breakdown/design/components.html`).

## Showing and iterating

- Show the file with `SendUserFile` (`display: "render"`) or open it in the browser pane. Take a screenshot to check it yourself before showing it.
- Iterate on comments with small edits, not rewrites. When the owner approves, write "Mockup approved <date>" in the screen file.
- Keep approved mockups in the repo: later screens copy their patterns, and the owner's device test compares against them.
