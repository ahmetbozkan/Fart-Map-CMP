# Nearby carousel

| | |
|---|---|
| Epic / chunk | `explore-map` / 5 |
| Size | S |
| Mockup | `mockups/nearby-carousel.html` (approved 2026-12-12) |
| Status | Done (#80) |

## Purpose
A swipeable row of the newest farts in view, floating above 💨 on the map. It's the fast way to reach what's around without hunting markers: tap a card → the map flies there → the fart's sheet opens.

## Decisions
Agreed with the owner on 2026-12-12 (journey decision 7 sets the frame).

- **What's in it:** the farts inside the current view under the active tab (My / Global), newest first, at most 20, no "more" end card. Farts inside a cluster bubble count as in view. Official landmarks are cards too, sorted by time like the rest. It refreshes as the map comes to rest after a pan or zoom.
- **Card** (roomier after the owner test, [`mockups/nearby-card-v2.html`](../mockups/nearby-card-v2.html)):
  - the avatar in its flavor-colored ring;
  - the flavor name as the title, with the most-used reaction emoji and the total as a pill beside it, only when there are reactions;
  - the description on up to two lines (no line when the fart has no text);
  - meta: an hour-level age plus a rough distance, e.g. "2 h ago · ~3 km"; an official card leads it with the OFFICIAL tag;
  - cards in the row share the tallest card's height.
- **Reaction emoji** (approved with the mockup; the card badge and later the sheet): 😵 Dead · 🤢 Toxic · 🪦 RIP · 👃 Smelled it · 👑 Legend.
- **No username:** map farts don't carry one, and it costs a read per card. The sheet shows it.
- **Distance:**
  - measured from the user's own location to the fart's fuzzed point;
  - shown only once location is already allowed (never asked for this);
  - "< 1 km" below 1 km, because public points are fuzzed to about 1 km; whole km above that.
- **Official card:** the gold OFFICIAL look (gold ring, ⭐, tag), "Fart Map Official" as its title, and its joke as the snippet. No flavor.
- **Own farts** look like anyone's. One still posting reads "Posting…" in the meta at half opacity.
- **Tap:** the map flies to the fart at street zoom and its sheet opens. Its sound plays unless "Play sounds on tap" is off (journey decision 9). Logs `marker_opened` with `source = carousel` (journey decision 11).
- **One thing in the slot:** a location notice, the "couldn't open that fart" notice or the load error replaces the carousel until dismissed or resolved, then the carousel returns. With nothing in view, "be the first" shows instead (chunk 4). Center on me sits above whatever fills the slot.
- **Hidden** while a sheet is open, while loading with nothing loaded yet, and when zoomed out to region bubbles (those layers load no farts).
- **No swipe sync:** swiping only scrolls the cards. The map and its markers don't follow.
- **Accessibility:** each card is a button whose label reads the flavor, the snippet, the age, the distance and the reaction total. Targets are 48 dp or more, and the row scrolls with a screen reader.
- **Parity:** the same Compose row on Android and iOS.

## States
| State | What the user sees |
|---|---|
| Loading | No carousel; the status chip "Sniffing…" (chunk 4) |
| Empty (nothing in view) | No carousel; the "be the first" card in the slot |
| Error | The error card with Retry in the slot, no carousel |
| Offline | Cards from the cache; the offline chip at the top |
| Normal | Up to 20 cards, newest first, swipeable; the first card starts at the left edge |
| Location known | Each card adds "· ~3 km" / "· < 1 km" |
| Sheet open | Carousel hidden; back after the sheet closes |
| Zoomed out (region bubbles) | No carousel |
| Notice up | The notice in the slot; the carousel returns after dismiss |
| Own pending fart | Its card at half opacity, meta "Posting…" |
| Official landmark | Gold OFFICIAL card |

## Data and backend
- No new reads or writes. The carousel is computed from the farts `MapViewModel` already holds for the view (the viewport cut in State). The distance uses `MapState.myLocation`.
- Nothing server-side changes.

## Monetization and safety
- No purchase prompts (map surface). Avatars are the authors' cosmetics as already shown on markers.
- Blocked and hidden authors are already filtered out by `ObserveVisibleMapFarts`. Visibility rules come from the map query. Only fuzzed points and hour-level time are shown, and no coordinate text ever appears.

## Analytics
- `marker_opened` with `is_own` and `source = carousel` (new value of the existing param). No coordinates or distance.

## Existing code
- Kept: `MapViewModel` (the selection, fly-to and sound paths of a marker tap), `MapState.farts` and `myLocation`, the slot logic in `MapScreen` `MapBottom`.
- New or rebuilt: the `NearbyFartCard` component rebuilt to these contents (no name, reaction badge, official variant), the carousel row, and a `CarouselTapped` action (fly to street zoom + open).

## Out of scope
- Usernames on cards, swipe-to-marker sync, a "more in view" end card (decided against for now).
- The sheet's half height (chunk 6). Until it lands, the tap opens today's detail sheet.
- The Friends tab (`follow-graph`).

## Build notes
- The flavor names, the hour-level age and the reaction emoji come from existing strings and components.
- Card width, spacing and the snap behaviour are the build's call within the kit.
