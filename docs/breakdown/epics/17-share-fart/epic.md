# Share a fart

| | |
|---|---|
| ID | `share-fart` |
| Kind | Journey |
| Size | M |
| Wave | 4 |
| Depends on | `fart-detail` |
| Unlocks | `launch-readiness` |
| Launch bar | Share card |
| Status | Building |

## Goal
Branded share card rendered from a fart (avatar, flavor, intensity, the user's streak, app link) as an image on both platforms, handed to the system share sheet for Stories/TikTok.

Done when: The owner shares a fart from its detail screen to Instagram Stories and TikTok on Android and iOS, and the card links back to the store.

## Journey
on a fart's detail → taps Share → sees the branded card preview → picks Stories / TikTok / other → posts; the card links back to the app

## Screens
- Share card render (image)
- Share preview + system share sheet hand-off

## Chunks
| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing: journey decisions, flow map, ADR-0035 (Proposed) | frame | S | Done (#118) |
| 2 | Card + platform: the 9:16 card composable rendered to a 1080×1920 PNG, and a `ShareSheet` capability (share image + text, save to Photos/Gallery, completion target) on Android and iOS (`screens/share-card.md`, `mockups/share-card.html`) | platform | M | Done (#119) |
| 3 | Screen: share preview sheet, Share in your own fart's sheet and on the post-log confirmation card, analytics (`screens/share-preview.md`, `mockups/share-preview.html`) | screen | M | In review |
| 4 | Close: end-to-end pass, launch-bar check, `test-plan.md` | close | S | Not started |

No backend chunk: nothing changes on the server (decision 11).

Flow map: `mockups/flow.html`.

## Builds on
- Detail screen (`fart-detail`), cosmetic avatars

## Out of scope
- Invite deep link / landing page, App Links / Universal Links, Install Referrer (post-launch, ADR-0035)
- Premium card themes (post-launch)
- Sharing other people's farts, animated or video cards, QR codes, place names

## Rules that apply
- Card never carries precise location
- Voice in the card copy

## Decisions from the breakdown
- Share card is a launch-bar item (decision 2)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Journey decisions
Agreed with the owner on 2026-12-19. They answer the breakdown's open questions (card contents, link target, video later, own vs anyone's).

1. **Own farts only.** Share shows only when `isOwn`; others' farts never get it (ContentSafety L8, and a streak on someone else's card would leak their PRIVATE logs through `public_stats`).
2. **Any visibility, any age.** PUBLIC, FOLLOWERS and PRIVATE own farts can all be shared, by adults and 13–17 alike: it's your moment, and the card carries nothing that locates you. **Hidden farts** (banned term, report auto-hide) get no Share. A pending (offline) fart can be shared: the card is drawn on the device.
3. **Entry points:** Share in your own fart's sheet (`FartSheetHost`, so over the Map, the Feed and profiles), and a Share action on the post-log confirmation card (log-fart decision 8). Both open the same preview with a `surface` of `detail` or `post_log`.
4. **Flow:** tap Share → **preview sheet** with the whole card, [Share] and [Save image] → the system share sheet (Android chooser, iOS `UIActivityViewController`). Closing either returns to where you were; nothing navigates.
5. **One 9:16 card**, 1080×1920 PNG, drawn on the device from a Compose layout (no server render).
6. **On the card:** avatar, flavor name and colour, intensity word with a meter, your caption (a voice line when there is none), your display name, your streak when it's 2 days or more, and a decorative made-up map pattern behind your marker (no real geography). Footer: "Fart Map · on the App Store & Google Play" with no URL and no QR.
7. **Never on the card:** any location (coordinates, geohash, place name, real map tiles), a time finer than the hour, the fart id or the in-app link.
8. **Share text** with the image: a voice line plus the App Store and Google Play links. Stories and TikTok drop the text and keep the image. Until the App Store id exists (`OwnerTodo.md`), the text carries only the Play link.
9. **Link target: store links only** (ADR-0035, Proposed, amends ADR-0023). No landing page, App Links or Install Referrer at launch.
10. **Save image** writes to the gallery: Android 10+ via MediaStore with no permission; iOS asks add-only Photos access once (`NSPhotoLibraryAddUsageDescription`, voice copy). A refusal shows a clear message and keeps Share working.
11. **Backend: none.** The streak comes from `UserStats` the app already observes; card data is the sheet's `FartDetailContent` plus your profile.
12. **Free and clean:** no paywall, prompt or ad anywhere in the flow. Card themes are post-launch cosmetics (`Monetization.md`).
13. **Analytics (no ids, no location):** `share_card_previewed(surface)`, `share_created(surface, target)` when the system sheet completes with `target` bucketed to `instagram | tiktok | snapchat | whatsapp | messages | other` (Android: the chooser callback's package; iOS: the activity type; `other` when unknown), `share_image_saved(surface)`. `share_link_opened` waits for the landing page. Added to `Observability.md` in chunk 3.
14. **Kept vs rebuilt.** Kept: `FartSheetHost` and its ViewModels, the log confirmation card. New: the card composable and image capture, a `ShareSheet` platform contract (`platform-capability` skill) with Android (`FileProvider` + chooser, MediaStore) and iOS implementations, and a share preview ViewModel. `FartSheetActions` gains `onShare`.
15. **Out of scope:** others' farts, animated or video cards, card themes, QR codes, place names, the landing page, App Links / Universal Links, Install Referrer.
