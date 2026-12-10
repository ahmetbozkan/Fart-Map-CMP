# Design system: owner test plan

Covers chunks 1–4 (#70–#74). This epic built:
- the Neon Gas identity (dark only);
- the tokens and core components in Compose (`core/design`);
- the HTML mockup kit (`docs/breakdown/design/`);
- the voice guide and translation readiness.

It did **not** restyle the existing screens. Each screen epic (`explore-map`, `log-fart`, …) rebuilds its screen on these components. So you test the components in the dev-only **Component gallery**, plus the theme-wide changes that already reach existing screens: dark Neon Gas colors, the green press ripple and the location prompt.

## Before you start
- [ ] Build the **dev** variant. The gallery only appears when `AppEnvironment` is DEV.
  - Android: `./gradlew :androidApp:installDevDebug`.
  - iOS (Mac): Xcode scheme `FartMap Dev`.
- [ ] Firebase configs injected (`scripts/inject-config.sh`, README). Nothing else from `planning/OwnerTodo.md` is needed.
- [ ] One Android phone and one iPhone (or simulators). For case 8, find the OS settings for text size, reduce motion / remove animations, and the screen reader (TalkBack / VoiceOver).
- [ ] Open the gallery: Profile tab → Settings → **Component gallery (dev only)**, at the bottom of the list.
- [ ] Keep `docs/breakdown/design/reference.html` open in a browser to compare against. It holds every approved design.

## Cases

**1. Theme and colors.** Android ☐ iOS ☐
Launch the app and move around the map, Settings and the gallery.
**Expected:**
- dark everywhere, with a near-black background and neon green (`#7CFF3A`) as the accent;
- no light-theme flashes, white system bars or unreadable grey-on-black text;
- with the phone set to light mode, the app stays dark.

**2. Buttons and press feedback.** Android ☐ iOS ☐
In the gallery's **Buttons** section, tap each button and hold one.
**Expected:**
- **"💨 Release it"** is green with a glow. Pressing it shows a dark wash and a slight shrink. "Releasing…" shows a spinner. "Pick a spot first" is disabled (dimmed, no response).
- Secondary, tonal, text and **"Delete this fart"** (red) buttons each show a ripple in their own color, and every button shrinks slightly on press.
- The round icon buttons (⚙, ◎) show a circular ripple, not a square one.
- Every button is easy to hit with a thumb, including the small ones.

**3. Chips and the segmented control.** Android ☐ iOS ☐
In **Chips & segmented**, tap the chips, then **My Farts / Friends / Global**.
**Expected:**
- the selected chip or segment turns green with a glow;
- exactly one segment is selected at a time;
- a press shows a green ripple.

**4. Cards, top bars, tab bar and 💨.** Android ☐ iOS ☐
Scroll through **Cards & stats** and **Top bars, tab bar & 💨**.
**Expected:**
- stat cards show 128 / 3 days / 24 / 2.4k;
- the HUD bar shows the avatar, 🔥 streak, 💨 total and settings;
- the tab bar reads Map · Feed · 💨 · Store · Profile, with a "new" badge on Feed;
- the round 💨 button sits above the bar, breathes slowly with a glow, shows ripple rings and reads **FART** in caps underneath;
- tapping 💨 shrinks it and shows a ripple, and the whole button is tappable, including the part above the bar;
- the "Pressure building? 💨" bubble shows and goes away on dismiss.

**5. Avatars, flavor and inputs.** Android ☐ iOS ☐
Look through **Avatars & collection**, **Flavor & intensity** and **Text field, reactions, player**.
**Expected:**
- locked items show a 🔒 badge and the equipped tile is highlighted;
- the flavor stepper moves through **Fresh · Hmm · Stinky · Toxic · Lethal**, and its color goes cyan → green → lime → orange → pink;
- dragging the intensity slider runs from **Whisper** to **Thunderclap**, with the color gradient spread across the whole track and whole numbers only;
- typing past the text field limit turns the counter red and shows "Even legends need an editor. Trim it to N.";
- tapping a reaction toggles it as yours;
- the player row shows "0:01 / 0:03".

**6. Rows, markers and states.** Android ☐ iOS ☐
Look through **Rows & nearby card**, **Map markers** and **Loading, empty, error, offline**.
**Expected:**
- rows show "Ferry queue incident · Toxic · 12 min";
- your marker glows, and the "posting" marker is dimmed;
- the cluster shows a count;
- "you are here" is a green dot in a soft halo, with a "You are here" tag;
- the empty state reads **"Suspiciously fresh air"** with a **"💨 Drop one"** button;
- the skeleton shimmers;
- the offline banner reads "Offline. Your farts wait in line and go out when you're back.";
- the snackbar reads "Logged. The world felt it." with **View**.

**7. Match against the approved designs.** Android ☐ iOS ☐
Compare the gallery with `reference.html` side by side.
**Expected:** the same colors, shapes, glow placement and layout. Note anything that differs by more than a pixel or two of spacing; report it as a design bug with a screenshot.

**8. Accessibility settings.** Android ☐ iOS ☐
1. Set the system text size to the largest and reopen the gallery.
2. Turn on reduce motion (iOS: Accessibility → Motion; Android: Remove animations).
3. Turn on TalkBack / VoiceOver and swipe through the Avatars, tab bar, Map markers and reactions.

**Expected:**
- at the largest text size, text grows and wraps or ellipsizes, with nothing cut off mid-letter or overlapping;
- with reduced motion, 💨 stops breathing, its ripple rings and the skeleton shimmer stop, and buttons no longer shrink on press;
- the screen reader speaks plain phrases, for example:
  - "Alien, locked";
  - "Map, selected, 1 of 5";
  - "1 fart here" / "12 farts here" (singular and plural correct);
  - "Your fart, Fresh, posting";
  - a reaction "…, 42 reactions, …".

**9. Location permission prompt (fresh install).** Android ☐ iOS ☐
Uninstall, reinstall the dev build and open the map.
**Expected:**
- iOS shows "Fart Map uses your location only to center the map on you. Nobody else sees where you are." (now served from `InfoPlist.xcstrings`);
- Android shows the system location dialog.

**10. Notification channel name (Android only).** Android ☐
Open System settings → Apps → Fart Map Dev → Notifications.
**Expected:** a channel named **Reactions**, described as "Pings when someone reacts to your farts."

## Not in this epic
- Existing screens still have their old layouts. They're rebuilt in the screen epics, so report only theme-wide problems (colors, ripple, dark mode) here.
- Platform-default fonts. The three font families are an open owner decision.
- Only English. Translations come in `launch-readiness`.
- The celebration burst on log and react ships with the `log-fart` and `fart-detail` epics.
- The gallery is dev-only and doesn't appear in the prod build.

## Reporting a bug
Use **New issue → Bug report** on GitHub (`.github/ISSUE_TEMPLATE/bug.yml`). Pick Epic "01 design-system", fill in the case number, and keep one bug per issue. The form adds the `bug` label and asks for the platform, device, steps, expected vs. actual, and a screenshot. No emails, tokens or uids.
