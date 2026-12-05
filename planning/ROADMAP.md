# Roadmap

> Phases → epics → stories. Replaces the phase/epic/sprint files and templates (archived in `planning/archive/roadmap/`).
> - Phase content and gates: `planning/product/Scope.md`.
> - Story format and Definition of Done: `planning/WorkingAgreement.md`.
> - Author a story file only when its epic is next; don't generate a backlog beyond that.

## PHASE-01: Core Loop (Active)

**Goal:** install → first marker in under 60 s, fun and safe, on Android and iOS from one codebase.

**Exit:** Gate 1 in `Scope.md` §6 measurably passing, plus:
- rules and functions suites green;
- no entitlement bypass;
- no precise location in public read models;
- no secrets.

**Kernel features:**
- Map: MAP-01, MAP-02, MAP-03 (all filters).
- Create: CREATE-01–06, CREATE-07 (free + purchasable set), CREATE-09 (delete).
- Social and profile: SOCIAL-01, PROFILE-01, PROFILE-02 (light).
- Privacy and moderation: PRIV-01–03 (baseline), MOD-01, MOD-02 (baseline), MOD-03 (basic).
- Monetization and push: MON-01 (a la carte + Wardrobe shop + launch catalog + starter pack, ADR-0024), MON-03 (single-use), NOTIF-01 (reaction push; permission after first log, ADR-0023).
- Growth: SHARE-01-lite, SHARE-02 deep link + landing page, cold-start seeding (ADR-0023).

**Accepted 2026-11-22:** ADR-0022 (Firestore offline persistence), ADR-0023 (growth kernel, PUBLIC default for 18+ in Phase 1), ADR-0024 (monetization v2, single-use ads, no scope trims).

### EPIC-01-01: Bootstrap and walking skeleton (Done)

**Done when:**
- both apps launch to the four-tab shell (Map / Social / Rank / Profile) with placeholders;
- the auth entry shows Google / Continue without account (stubs allowed; Apple moved to Phase 2, owner 2026-11-25);
- the theme comes from `DesignSpecification.md` tokens;
- the observability base exists;
- `firebase deploy --only firestore:rules,functions` works against `dev` from CI;
- no tracked secrets.

**Stories:**
- [x] STORY-01-01-01: Project bootstrap and build pipeline (`stories/STORY-01-01-01.md`)
- [x] STORY-01-01-02 (`stories/STORY-01-01-02.md`): Core packages: Koin modules, typed navigation shell (four tabs + auth entry), theme tokens → `core/design`, observability base (`AppError`, `AppResult`, logger, Crashlytics/Analytics init, event contract), `StateViewModel` base class (makes the `new-feature` skill templates compile)
- [x] STORY-01-01-03 (`stories/STORY-01-01-03.md`): Local data layer (ADR-0022, `architecture/LocalData.md`): Firestore persistence settings at startup, `AppWriteScope` + `PendingWriteMonitor` (contracts in `shared`, implementation in `firebaseData`), sign-out `clearPersistence()`, DataStore keys from `LocalData.md` §5 including the age-band-aware visibility default, tests from §9. Also adds the `RemoteConfig` contract + GitLive config adapter with safe defaults (ADR-0024), and the `is_first_open` parameter of `app_open` (needs DataStore; deferred from STORY-01-01-02)
- [x] STORY-01-01-04 (`stories/STORY-01-01-04.md`): Backend: real rules skeleton per `DataContracts.md` §5 with a rules test per case, CI deploy to `dev`. Also fix `backend/functions/src/lib/idempotency.ts`, which claims the key before running the work (a failure is never retried) and has no TTL on `function_runs`; add tests for `runOnce` and `onFartCreated`. Keep `onFartCreated` out of prod until it does real work

### Planned epics (instantiate one at a time)

- **EPIC-01-02:** Session and identity: anonymous, Google, linking, 13+ age band.
  - **Owner, 2026-11-25 (issue #14):**
    - Sign in with Apple moves to Phase 2, because there is no paid Apple Developer account yet. App Store guideline 4.8 must be met before the iOS store release (`product/Growth.md` §2).
    - After -04, EPIC-01-03 starts.
  - [x] STORY-01-02-01: Anonymous session + 13+ age gate + private account doc (`stories/STORY-01-02-01.md`)
  - [x] STORY-01-02-02: Public profile (generated display name, free starter avatar) + dev seed of free starter catalog items (`stories/STORY-01-02-02.md`)
  - [x] STORY-01-02-03: Google sign-in on Android and iOS (`stories/STORY-01-02-03.md`)
  - [x] STORY-01-02-04: Link anonymous → Google (same uid, ADR-0018; Google only) from the Profile tab, plus the `syncAccountProviders` callable (`stories/STORY-01-02-04.md`)
  - [ ] STORY-01-02-05: App Check (Play Integrity / App Attest) + enforcement. **Deferred** until the paid Apple account exists (App Attest). Stays Phase 1 and release-blocking (ADR-0015); not needed to start EPIC-01-03
- **EPIC-01-03 (Done):** Map and markers on both platforms: filters, fuzzed projection, marker parity. Split in `stories/STORY-01-03-01.md` §Decisions. Manual test plan: `testing/EPIC-01-03.md`.
  - [x] STORY-01-03-01: Fuzzed location projection (Kotlin + TS twin, shared vectors) + dev fart seed (`stories/STORY-01-03-01.md`)
  - [x] STORY-01-03-02 (`stories/STORY-01-03-02.md`): Map host platform capability: Google Maps Compose (Android) and MapKit through `UIKitView` (iOS) behind one shared contract; renders shared marker models, reports marker taps and viewport changes; replaces the Map tab placeholder (default camera)
  - [x] STORY-01-03-03 (`stories/STORY-01-03-03.md`): Map data and filters: `observeMapFarts(viewport, filter)` over geohash range queries + composite indexes; Mine / Followers (humorous empty state, ADR-0020) / Everyone persisted in `map_filter_last_selected`; loading / empty / success / error / offline states; `map_viewed` and `marker_opened` events (the detail sheet is EPIC-01-05). Its acceptance also proves on device what -02 only compiles: markers render and are removed, a tap reports the id (twice on the same marker too), and the TalkBack/VoiceOver marker label
  - [x] STORY-01-03-04 (`stories/STORY-01-03-04.md`): Device location: `LocationProvider` contract (Play Services Location / Core Location), foreground permission asked on the first "center on me" tap (owner, issue #25), denied / blocked / location-off notices, later starts open on the user
- **EPIC-01-04 (Done):** Log Fart: quick log + detailed log, drafts, offline (Firestore queue), delete, visibility default per ADR-0023. Also the one-time account-link nudge after the first successful log (ADR-0018 §3; reuses `SessionRepository.linkGoogle`, throttle key `account_link_nudge_shown_at`). Split in `stories/STORY-01-04-01.md` §Decisions.
  - [x] STORY-01-04-01: Fart create path: `FartRepository.createFart` (one batch, public + private location, never awaited), rules require the private location in the creating batch, `onFartCreated` re-validates the public projection (`stories/STORY-01-04-01.md`)
  - [x] STORY-01-04-02: Quick log: map action → Log Fart screen with the location step (device fix, "Adjust location" pin, the approximate-fix hint per ADR-0026), visibility selector with the ADR-0023 default, defaults for the other fields, "Let It Rip", uploading / success / failed / offline states, the new marker with the pending style, `last_visibility_mode`, `log_started` / `log_submitted` (`stories/STORY-01-04-02.md`)
  - [x] STORY-01-04-03: Detailed fields: date/time, avatar and sound pickers (free + owned; locked items wait for EPIC-01-06's unlock sheet), flavor stepper, intensity slider, description (rotating placeholders, 280 counter), the locked voice row (`stories/STORY-01-04-03.md`)
  - [x] STORY-01-04-04: Drafts: `log_draft` survives process death, restored on reopen, cleared on hand-off, kept on failure; keep-or-discard on back; `log_abandoned` (`stories/STORY-01-04-04.md`)
  - [x] STORY-01-04-05: Delete own fart (CREATE-09): owner action on the user's own marker, soft delete `USER_DELETED`, server purge of `private/location`
  - [x] STORY-01-04-06: One-time account-link nudge after a guest's first successful log (ADR-0018 §3). Manual test plan: `testing/EPIC-01-04.md`.
- **EPIC-01-05 (Done):** Reactions, detail sheet and safety: report, block, auto-hide at 3. Also the marker sound on tap, the sound preview in the Log Fart picker and the "Play sounds on tap" toggle (CREATE-03.1 step 7; moved from STORY-01-04-03, which ships the picker without playback). Split in `stories/STORY-01-05-01.md` §Decisions.
  - [x] STORY-01-05-01 (`stories/STORY-01-05-01.md`): Fart detail sheet: marker tap opens it (own and others'), content and coarse area, no coordinates; own farts delete from the sheet (CREATE-09 confirmation kept)
  - [x] STORY-01-05-02 (`stories/STORY-01-05-02.md`): Reactions: the five types (SOCIAL-01), one per user per fart, toggle and replace, optimistic with silent rollback, counts from the parent doc (`onReactionWritten`); numeric rate limit deferred (story Decisions)
  - [x] STORY-01-05-03 (`stories/STORY-01-05-03.md`): Safety: report (reason sheet, `moderation_reports`), block (confirmation; the blocker stops seeing the blocked user's farts, rules already refuse reactions and FOLLOWERS reads both ways), auto-hide at 3 distinct reporters (`onReportCreated`)
  - [x] STORY-01-05-04 (`stories/STORY-01-05-04.md`): Marker sound on tap, "Hear it rip" in the sheet, sound preview in the Log Fart picker, "Play sounds on tap" toggle (CREATE-03.1 step 7); three bundled, generated starter sounds
  - ~~STORY-01-05-05~~: The blocked user's side of map hiding. **Closed as not needed:** the owner chose "A" on issue #37 (blocker-side hiding only in Phase 1; server-side filtering "C" may be revisited later). Test plan `testing/EPIC-01-05.md`
- **EPIC-01-06 (Done except the deferred -03 to -05):** Cosmetics monetization: launch catalog, Wardrobe shop, starter pack offer, RevenueCat purchases + Offerings, AdMob rewarded (single-use) with server-side verification and Remote Config cap, entitlements mirror (ADR-0016/0017/0024). Split in `stories/STORY-01-06-01.md` §Decisions. -03 needs `OwnerTodo.md` F (Play account, RevenueCat, store products), -04 needs F AdMob, -05 needs -03.
  - [x] STORY-01-06-01 (`stories/STORY-01-06-01.md`): Launch catalog: 8 paid avatars, 9 paid sounds (bundled placeholder clips), 2 packs (`cosmetic_packs`) in `backend/catalog/launch-catalog.json`; seed with validation and a `--confirm-prod` opt-in; product id = item/pack id
  - [x] STORY-01-06-02 (`stories/STORY-01-06-02.md`): Wardrobe shop (Profile → Wardrobe): browse avatars, sounds and packs with owned / free / locked state and sound preview; the unlock sheet shell (CosmeticUnlockSheet.md) opened from locked items in the Wardrobe and the Log Fart pickers
  - **Owner, 2026-11-29 (issue #45 "B"):** -03 to -05 are deferred until the `OwnerTodo.md` F account work is done; autopilot continues with EPIC-01-07. Account and console work never stops the run (`autopilot-plan` §1).
  - [ ] STORY-01-06-03: RevenueCat purchases: SDK on both platforms, Offerings prices, Buy and restore in the unlock sheet, webhook function → `user_entitlements` (items and packs; grants only from the authenticated RevenueCat event, unknown product ids rejected); then the prod catalog seed **Deferred (OwnerTodo F: Play developer account + store products, RevenueCat Offerings, launch prices; App Store needs E)**
  - [ ] STORY-01-06-04: Rewarded ads: AdMob + UMP consent, SSV callback function issuing `rewarded_unlocks` tokens under the Remote Config cap, rules accept a token, the fart trigger consumes it; no ad option when the sheet is opened from Profile → Edit avatar (STORY-01-07-05 Decisions) **Deferred (OwnerTodo F: AdMob app ids, rewarded units, SSV callback)**
  - [ ] STORY-01-06-05: Starter pack offer once after the first successful log (dismissible, no countdown; Remote Config timing and copy) **Deferred (needs STORY-01-06-03)**
  - [x] STORY-01-06-06: Analytics and crash consent (opt-in, owner issue #43)
- **EPIC-01-07 (Done):** Social tab, Rank tab, Profile and Settings (Phase 1 variants; all four tabs stay, ADR-0024 accepted with no trims). Keep the guest link card on Profile (STORY-01-02-04) and add it to Rank (`RankTabScreen.md`). Sign-out with the anonymous-loss warning (ADR-0018 §4) is also the way out for a guest whose Google account already has its own Fart Map account (link conflict). Split in `stories/STORY-01-07-01.md` §Decisions. Manual test plan: `testing/EPIC-01-07.md`.
  - [x] STORY-01-07-01 (`stories/STORY-01-07-01.md`): Settings screen (Profile → Settings): sign-out with the ADR-0018 §4 guest warning (the way out of a link conflict), "Play sounds on tap", "Bin the saved draft", and the crash/usage switch moved from Profile
  - [x] STORY-01-07-02 (`stories/STORY-01-07-02.md`): Blocked people in Settings: list the user's blocks and unblock (PRIV-01; rules let the blocker delete their own block)
  - [x] STORY-01-07-03 (`stories/STORY-01-07-03.md`): Delete account (PRIV-03 baseline, App Store 5.1.1(v)): Settings → confirm → a callable that deletes the user's data and auth account (plus a TTL-driven second pass), back to the auth entry
  - [x] STORY-01-07-04 (`stories/STORY-01-07-04.md`): Server-kept stat counters (farts logged, reactions received, days active) in the owner-only `user_stats/{uid}` (Proposed ADR-0027) and the Rank tab (stat cards, "Leaderboards are brewing" teaser, guest link card; `RankTabScreen.md`); joins `deleteUserData`
  - [x] STORY-01-07-05 (`stories/STORY-01-07-05.md`): Profile tab: header with avatar, generated name and fart count; Edit avatar (free + owned; locked opens the unlock sheet)
  - [x] STORY-01-07-06 (`stories/STORY-01-07-06.md`): Fart detail sheet, reactions, safety flow and fart domain moved from `feature/map` to core (no map behaviour change); `Geohash.neighbourhood`; the nearby query (PUBLIC, not hidden, the user's geohash-6 cell + neighbours, newest first, blocked authors hidden) with its index. Split from the Social tab line for size (story Decisions)
  - [x] STORY-01-07-07: Social tab (`SocialTabScreen.md`): nearby cards around the device fix (if location is granted; never asked here) or else the map's last camera, 20 per page with "load more", Loading / Empty (Log CTA) / Error+Retry / Offline, card → the shared detail sheet, "View on Map" → Map tab centred on the fart through the shell, `marker_opened` with source `social_tab`
- **EPIC-01-08 (Done except the deferred -05):** Manual test plan: `testing/EPIC-01-08.md`. Reaction push notification and deep link; permission prompt after the first successful log (ADR-0023). Split in `stories/STORY-01-08-01.md` §Decisions. iOS delivery needs the APNs key (`OwnerTodo.md` E), so -05 is deferred; -01 to -04, -06 and -07 are provable without it (Android end to end, iOS ask and URL-scheme deep link). -02 was split into -02 (shared core) and -06 (Android FCM) for size; -04 into -04 (deep link) and -07 (Android foreground display, epic test plan).
  - [x] STORY-01-08-01 (`stories/STORY-01-08-01.md`): Notification permission ask: one soft-ask in the shell after the first successful log ("Want to know when someone reacts?"; consent prompt and link nudge go first), then the OS prompt (Android 13+ `POST_NOTIFICATIONS`, iOS `UNUserNotificationCenter`); device-scoped `notification_permission_prompted`; `notification_permission_prompted` / `_result` events
  - [x] STORY-01-08-02 (`stories/STORY-01-08-02.md`): Device token registration, shared core: `PushTokenSource` contract (inert on both platforms for now), `DefaultPushDeviceRegistration` (register while Active and permitted, on session start, app resume and token change; remove when the permission is gone and, bounded, before sign-out), user-scoped `push_device_id`, `FirestoreDeviceTokenRepository`; the full emulator test matrix for the existing owner-only `devices` rules (`deleteUserData` already covers devices). Split for size (story Decisions)
  - [x] STORY-01-08-06 (`stories/STORY-01-08-06.md`): Android FCM token: Firebase Messaging `PushTokenSource` (auto-init off until the user is signed in and permitted, off again after `deleteToken` at sign-out), `FirebaseMessagingService.onNewToken` into `tokenChanges`, the `reactions` notification channel (FCM default channel meta-data), manifest entries; manual check that the device doc appears and goes away on a real Android device; bound `token()` with a timeout; rotate the token (retried at next start) whenever a session ends without a successful `deleteToken`, account deletion included; keep `push_device_id` out of Android backup restores
  - [x] STORY-01-08-03 (`stories/STORY-01-08-03.md`): Reaction push function: on a new reaction (not a type change, not self, fart not hidden or deleted, reactor not blocked by the author), server-built payload with no names, caption or coordinates and the `fartmap://fart/{id}` link, Android channel `reactions`, collapse per fart, stale-token cleanup, idempotent; a token written under one uid removes older device docs carrying the same token under other uids (offline sign-out leftovers, STORY-01-08-02 Decisions), treating that cross-uid cleanup as abusable (a client chooses its token string); cap device docs per user; the cross-uid cleanup is required, not optional: the app doesn't rotate when the process never saw the ended session as Active (STORY-01-08-06 Evidence); `reaction_received` server event
  - [x] STORY-01-08-04 (`stories/STORY-01-08-04.md`): Opening a push and the `fartmap://fart/{id}` deep link on both platforms (cold and warm start): Map tab centred on the fart with the detail sheet, a gone or hidden fart gets a humorous notice; `notification_opened`, `marker_opened` with source `push` / `link`; validate the fart id taken from the link (PR #61 review); Android push-tap extras and VIEW intents, iOS URL scheme. Split for size: the foreground display moved to -07 (story Decisions)
  - [x] STORY-01-08-07 (`stories/STORY-01-08-07.md`): Foreground reaction push on Android: `FirebaseMessagingService.onMessageReceived` posts a push that arrives while the app is in the foreground on the `reactions` channel (FCM doesn't for a foreground app; STORY-01-08-06 Decisions), tag = fart id, only when notifications are enabled, tap extras identical to FCM's system notification so -04's handler opens it; validate the payload with -04's parser; the EPIC-01-08 manual test plan (written by this story under `testing/`, incl. -04 AC 12) and the epic tick
  - [ ] STORY-01-08-05: iOS push delivery: Push Notifications capability, APNs registration, FCM token on iOS through the -02 contract (auto-init off until signed in and permitted, matching -06), notification tap (`userInfo` `link` / `notification_type`) into -04's `DeepLinkInbox.offerPush`, foreground presentation (`willPresent` → banner), the preferences file (`push_device_id`) excluded from iCloud backup and device transfer like Android's (STORY-01-08-06); cut `apns-collapse-id` by bytes, not characters (PR #61 review) **Deferred (OwnerTodo E: paid Apple account, APNs auth key)**
- **EPIC-01-09 (Done):** Backend rules, functions, emulator tests and CI deploy (cross-cutting; grows with each epic). Split in `stories/STORY-01-09-01.md` §Decisions: one story closes the gaps provable today; the remaining backend work rides with the deferred STORY-01-02-05, -06-03/-04 and -08-05. Manual test plan: `testing/EPIC-01-09.md`.
  - [x] STORY-01-09-01 (`stories/STORY-01-09-01.md`): Backend contract coverage: Storage default-deny rules tests, the closed-collection matrix, reactions on hidden / removed / FOLLOWERS farts, the prod deploy-list guard, a coverage table in `backend/README.md` mapping DataContracts §9 and Backend.md §11 to tests; EPIC-01-09 test plan
- **EPIC-01-10 (Deferred, owner 2026-12-05):** not started until after the owner's project breakdown; its share card and landing page depend on the coming redesign. Growth kernel (ADR-0023): share card rendering on both platforms, App Links / Universal Links on an owned domain, web landing page, Play Install Referrer, official landmark markers (admin script), aggregated regional counts.
- **EPIC-01-11 (Deferred, owner 2026-12-05):** release preparation is planned after the project breakdown. Launch readiness (`planning/product/Growth.md` §8): store listings, privacy labels / Data Safety, review notes, analytics funnels incl. revenue metrics, closed test.

## PHASE-02 … PHASE-05

Not instantiated. Scope is in `Scope.md` §3–§5. Start only after Gate 1 passes, unless the owner accepts a proposal that moves something earlier.
