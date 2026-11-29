# STATE

> Live operating state. Keep it under about 40 lines; history belongs in git and PRs, decisions in `planning/decisions/`. The SessionStart hook prints the "Now" block. Update it with every story status change.
> Last updated: 2026-11-29.

## Now
- Phase 1, EPIC-01-01. STORY-01-01-01 Done. Planning consolidation, `.claude/` setup, static analysis and ADR-0022/0023/0024 acceptance merged (PRs #2–#5).
- Backend deploys to `fart-map-dev` from CI on every merge to `main` (first green run 2026-11-22: rules, indexes, `health`, `onFartCreated`, `europe-west1`).
- STORY-01-01-02/-03/-04 Done (PRs #6–#8): Koin, navigation shell, theme, observability, `StateViewModel`; Firestore cache, write path, preferences, Remote Config contract; rules skeleton + CI dev deploy. **EPIC-01-01 complete.**
- EPIC-01-02: STORY-01-02-01 Done (PR #9 merged as `96ac220`): anonymous session + 13+ age gate.
- Autopilot workflow merged (PR #10), with the hook-checked squash merge (PR #11, `4ddec11`).
- STORY-01-02-02 Done (PR #13): public profile `users/{uid}` (generated name + free starter avatar, created on Active), starter catalog in `backend/catalog/starter-catalog.json` + `npm run seed:catalog`.
- STORY-01-02-03 Done (PR #15): Google sign-in on Android (Credential Manager) and iOS (GoogleSignIn SDK). Apple moved to Phase 2, and -05 App Check is deferred (owner, issue #14).
- STORY-01-02-04 Done (PR #16): a guest links Google from the Profile tab; the `syncAccountProviders` callable re-derives `is_anonymous` / `linked_providers`. **EPIC-01-02 complete** except the deferred -05 (App Check). The repo is public now, so CI minutes are free (owner, issue #17).
- EPIC-01-03 (map) started and split into -01..-04 (ROADMAP). STORY-01-03-01 Done (PR #22): geohash-6 fuzzed projection in Kotlin (`core/domain/location`) and TS (`backend/functions/src/lib/location.ts`), proven equal by shared vectors; dev fart seed `npm run seed:farts`.
- STORY-01-03-02 Done (PR #23): the Map tab is a native map (Google Maps Compose / MapKit in Kotlin) behind `core/platform/MapHost`; default camera Istanbul, no permission asked; the camera survives tab switches.
- STORY-01-03-03 Done (PR #24): live markers from geohash-range listeners (`GeohashCover`, composite indexes), Mine / Followers (humorous card) / Everyone persisted in `map_filter_last_selected`, loading / empty / error+retry / offline states, `map_viewed` and `marker_opened`.
- STORY-01-03-04 Done: `core/platform/LocationProvider` (Play Services Location, coarse only / Core Location, in Kotlin), "center on me" asks on the first tap, denied / blocked / location-off notices, later starts open on the user, `location_permission_result`. **EPIC-01-03 complete.**
- EPIC-01-04 (Log Fart) started and split into -01..-06 (ROADMAP). STORY-01-04-01 Done: `FartRepository.createFart` (one never-awaited batch: public doc with the fuzzed point + owner-only `private/location`). Rules now require the private location in the creating batch and make it create-only. `onFartCreated` re-validates the public projection and is now in `PROD_FUNCTIONS`.
- STORY-01-04-02 Done (PR #29): quick log from the map FAB: location step (fix / "Use my location" / centre-pin picker, approximate hint), ADR-0023 visibility default, "Let It Rip" with success / offline / failed, pending markers at half opacity, `NetworkStatus` capability, fart rejections in a shell snackbar, `log_started` / `log_submitted`.
- STORY-01-04-03 Done: detailed fields on Log Fart (date/time pickers, avatar and sound chips from `cosmetic_items` + `user_entitlements` with a bundled starter fallback, flavor stepper, intensity slider, caption with a 280 stop, locked voice row + info sheet). Locked items are drawn but inert until EPIC-01-06; sound playback, preview and the sound toggle moved to EPIC-01-05.
- STORY-01-04-04 Done: Log Fart drafts. A changed form autosaves to `log_draft` (user-scoped; never coordinates; the time only if picked), is restored on the next open with a note, is cleared on hand-off and saved at once on failure. Back on a changed form asks Keep / Discard. `log_abandoned` with `step_reached`.
- STORY-01-04-05 Done: delete own fart. Tapping an own marker asks "Take this one back?"; Delete soft-deletes (`USER_DELETED`, never awaited, so the marker leaves at once, offline too). New `onFartRemoved` function purges `private/location` (in `PROD_FUNCTIONS`), and `onFartCreated` now skips a removed fart quietly. `fart_deleted` with `age_bucket`.

- STORY-01-04-06 Done: one-time account-link nudge. After a guest's first online log the shell shows "Keep this one forever?" (Link Google / Not now), once per user (`account_link_nudge_shown_at`, user-scoped); an offline log defers it. `account_link_prompted` / `account_linked`. **EPIC-01-04 complete**; test plan `planning/testing/EPIC-01-04.md`.

- EPIC-01-05 (reactions, detail sheet, safety, sound) split into -01..-04 (ROADMAP). STORY-01-05-01 Done (PR #34): marker tap opens the fart detail sheet. STORY-01-05-02 Done (PR #35): five reactions, one per user, toggle and replace; `onReactionWritten` keeps the parent counts.
- STORY-01-05-03 Done (PR #38): Report (seven reasons, `moderation_reports`) and Block (the blocker's map drops the blocked user's farts) on others' farts; `onReportCreated` hides a fart at 3 distinct reporters; reports reviewed in the console (`OwnerTodo.md` A). Owner chose blocker-side hiding only for Phase 1 (issue #37 "A"), so -05 is closed.
- STORY-01-05-04 Done: the fart's sound plays on marker tap, "Hear it rip" in the sheet, Log Fart chips preview, "Play sounds on tap" (`play_marker_sounds_enabled`, device-scoped). `core/platform/SoundPlayer` (common, latest request wins) over `AudioClipPlayer` (`MediaPlayer` / `AVAudioPlayer` ambient). Three generated placeholder sounds are bundled (`OwnerTodo.md` F to replace). **EPIC-01-05 complete**; test plan `planning/testing/EPIC-01-05.md`.
- EPIC-01-06 (cosmetics monetization) split into -01..-06 (ROADMAP). STORY-01-06-01 Done: launch catalog `backend/catalog/launch-catalog.json` (8 paid avatars, 9 paid sounds with bundled placeholder clips, 2 packs in the new `cosmetic_packs`), product id = item/pack id, `seed:catalog` validates both files and seeds prod only with `--confirm-prod` (after -03). -03/-04 wait for `OwnerTodo.md` F.
- STORY-01-06-02 Done: Profile → Wardrobe (avatars, sounds, packs with Free / Owned / Locked, "Hear it" for any sound) and the unlock sheet shell (`core/presentation/unlock`) opened from locked Wardrobe rows and Log Fart chips. Buy is shown disabled ("The till opens soon") until -03; "It's yours." only from the server mirror. One status rule (`cosmeticStatus` / `packStatus`) for pickers, Wardrobe and sheet.
- STORY-01-06-06 Done: crash and analytics consent. Collection is off by default in both flavors; a one-time map dialog ("Help us fix the stink?") and a Profile switch store `telemetry_consent` (device-scoped); `TelemetryConsentGate` turns collection on only for GRANTED in `prod`, and a refusal deletes unsent crash reports. **EPIC-01-06 done except the deferred -03 to -05** (OwnerTodo F, issue #45 "B"); test plan `planning/testing/EPIC-01-06.md`.
- EPIC-01-07 (Settings, Social, Rank, Profile) split into -01..-06 (ROADMAP). STORY-01-07-01 Done: Profile → Settings with "Play sounds on tap", the crash/usage switch (moved off Profile), "Bin the saved draft" and sign-out (guest warning per ADR-0018 §4; the way out of a link conflict). `SignOut` runs non-cancellably; an unconfirmed cache wipe (`local_reset_pending`) is redone at the auth entry before any sign-in.
- STORY-01-07-02 Done: Settings → Blocked people lists the user's blocks by public display name (`ProfileRepository.observePublicProfile`; "Someone you blocked" when there's no name) with Loading / Empty / Error+Retry, and Unblock after a confirmation (one never-awaited batch delete, offline-safe; the map shows their farts again at once). No rules change.
- STORY-01-07-03 Done: Settings → Delete account (one confirmation, guests and linked alike). The `deleteAccount` callable removes the user's farts, reactions, blocks, filed reports, entitlements and profile, then the Auth user; an `account_deletions` TTL marker reruns the data pass (`onAccountDeletionExpired`) after the last ID token expired. Firestore's network is paused during the request; then the existing `SignOut` wipe. Every new per-user collection must extend `deleteUserData` (DataContracts §3.18).
- STORY-01-07-04 Done: server-kept counters in the owner-only `user_stats/{uid}` (farts logged, reactions received, days active), kept by the existing fart and reaction triggers (no new function), deleted with the account, `npm run backfill:stats` for older dev data (`OwnerTodo.md` A). The Rank tab shows them with Loading / Empty / Error+Retry, the "Leaderboards are brewing" teaser and the guest link card (now `core/design/components/LinkAccountCard`). Placement is Proposed ADR-0027.
- STORY-01-07-05 Done: the Profile tab opens on a header (name-initial avatar circle, generated name, "Wearing: <avatar>", fart count from `user_stats`). Edit avatar is a sheet of free / owned / locked avatars: a pick writes `avatar_id` at once (offline too, rules re-check it), a locked one opens the unlock sheet, a refused write shows a shell snackbar. No rules change; the name stays generated.

## Next
1. Owner: run the EPIC-01-06 test plan (`planning/testing/EPIC-01-06.md`; re-seed the dev catalog first, `OwnerTodo.md` A) and file failures as `bug` issues.
2. Owner: run the EPIC-01-05, -04, -03 and -02 test plans (`planning/testing/`) if not done yet; seed the dev catalog and dev test farts first (`OwnerTodo.md` A, D).
3. EPIC-01-07 continues with -06 (Social tab), its last story. Owner: backfill the dev stats once (`OwnerTodo.md` A). EPIC-01-06 -03/-04/-05 are deferred until the `OwnerTodo.md` F account work (owner, issue #45 "B"); account and console work never stops the autopilot (`autopilot-story` §1). Owner: re-seed the dev catalog (`OwnerTodo.md` A); review `launch-catalog.json` ids before creating store products; decide launch prices and ADR-0026 (location precision); the `.claude/rules/ios-shell.md` wording update suggested in `stories/STORY-01-03-02.md` Evidence.
4. On the Mac: commit the `Package.resolved` Xcode updates (GoogleSignIn + FirebaseFunctions pins).

## Pending owner decisions
- ADR-0027 (Proposed): activity counters in an owner-only `user_stats/{uid}` doc instead of public fields on `users/{uid}` (the screen spec's wording). Recommended as shipped in STORY-01-07-04; alternatives are reads for any signed-in user now, or fields on the profile. The Profile header's fart count (STORY-01-07-05) reads the same doc.
- No "Watch Ad to Try Once" from Profile → Edit avatar, decided by the agent in STORY-01-07-05 (ADR-0024 §7: an ad unlock covers one fart; `CosmeticUnlockSheet.md` didn't say). Owner may reverse before STORY-01-06-04 ships.
- ADR-0026 (Proposed): Log Fart location precision. Recommended: Android stays coarse, and an approximate fix shows a "move the pin" hint. The alternative is a fine-location ask on Log Fart. STORY-01-04-02 shipped with today's permissions and the hint.
- Further minor-safe defaults for the 13–17 band (PUBLIC is already blocked for them) and the other Phase 1 launch items in `planning/product/Scope.md` §7a.
- Launch catalog prices (RevenueCat Offerings) and the owned domain for App Links / Universal Links (ADR-0023/0024).
- Minimum iOS version (the template uses 18.2).
- Open items in `planning/product/Scope.md` §7a marked "Phase 1 launch": push preferences, sensitive zones.
- Auto-hide abuse: three cheap anonymous accounts can hide any fart until App Check (STORY-01-02-05) lands. Keep 3 distinct reporters (ADR-0015), or weight reports (e.g. linked accounts only)?
- Account deletion, decided by the agent in STORY-01-07-03 (owner may reverse): no re-authentication before deleting, and hidden/reported farts are hard-deleted with the account (the reports others filed stay).
- Fart detail sheet shows no author name or avatar yet (needs the public profile read; STORY-01-05-01 Decisions). Owner to confirm it can wait for a later story.

## Owner actions (external consoles)
The full checklist, with instructions, is `planning/OwnerTodo.md`: A now (CI minutes, dev catalog seed), B the Mac/iOS manual check, C prod parity, D the Maps key, E the paid Apple account (Apple sign-in, App Check), F monetization and launch consoles.

## Decided (owner)
- Crash and analytics collection is opt-in for every age band (2026-11-29, issue #43 "A A A A"): one dialog on the map after the age gate, dismiss = "No thanks" (never re-asked), a switch in Settings; PRIV-03.
- PUBLIC is adults-only, enforced in rules (2026-11-23, ADR-0023 amendment): 13–17 users post FOLLOWERS or PRIVATE only.
- Autopilot may merge its own PRs after review and green CI, checked by the guard hook (2026-11-23; GitHub Free, no auto-merge). Defaults: stop at each epic boundary, merge everything that passes (flags `--cross-epics`, `--hold-sensitive`).
- Location permission (2026-11-26, issue #25): asked on the first "center on me" tap, never at launch; once granted, later starts open on the user.
- Phase 1 implementation prioritizes functionality; visual design (contrast, `surfaceContainer*` roles, fonts, icons) is revisited after implementation.
- Block hiding is blocker-side only in Phase 1 (2026-11-28, issue #37 "A"); a server-filtered map ("C") may be revisited later.

## Provisional
- Rate limits and cooldowns in `SocialSystems.md` §4/§9 (Phase 2).
