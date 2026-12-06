# STATE

> Live operating state. Keep it under about 40 lines; history belongs in git and PRs, decisions in `planning/decisions/`. "Now" holds at most 5 items (per-story history is in ROADMAP, stories and git). The SessionStart hook prints "Next". Update it with every story status change.
> Last updated: 2026-12-05.

## Now
- Phase 1. Done: EPIC-01-01 to -05 (`ROADMAP.md`; owner test plans in `planning/testing/`). EPIC-01-06 shipped except -03 to -05, deferred until `OwnerTodo.md` F (issue #45 "B"); STORY-01-02-05 (App Check) deferred until `OwnerTodo.md` E.
- EPIC-01-07 (Settings, Social, Rank, Profile): done; all seven stories Done; test plan `testing/EPIC-01-07.md`.
- EPIC-01-08 (reaction push): done except -05 (iOS APNs), deferred until `OwnerTodo.md` E; test plan `testing/EPIC-01-08.md`. EPIC-01-09 (backend contract coverage): done; check `testing/EPIC-01-09.md`.
- Backend deploys to `fart-map-dev` from CI on every merge to `main`; prod waits behind the `prod` environment approval. The repository is public, so CI minutes are free.
- Autopilot: hook-checked squash merge, Sonnet sessions with an Opus advisor, account and console work deferred instead of stopping (`.claude/README.md` "Autopilot").

## Next
1. Owner: run the EPIC-01-09 check (`planning/testing/EPIC-01-09.md`; CI, dev deploy, console) and the EPIC-01-08 test plan (`planning/testing/EPIC-01-08.md`; Android end to end) and file failures as `bug` issues.
2. Owner: run the EPIC-01-07 test plan (`planning/testing/EPIC-01-07.md`; backfill the dev stats and seed the dev catalog first, `OwnerTodo.md` A) and file failures as `bug` issues.
3. Owner: run the EPIC-01-06 test plan (`planning/testing/EPIC-01-06.md`; re-seed the dev catalog first, `OwnerTodo.md` A) and file failures as `bug` issues. The consent switch it expects on Profile now lives in Settings.
4. Owner: run the EPIC-01-05, -04, -03 and -02 test plans (`planning/testing/`) if not done yet; seed the dev catalog and dev test farts first (`OwnerTodo.md` A, D).
5. EPIC-01-06 -03/-04/-05 are deferred until the `OwnerTodo.md` F account work (owner, issue #45 "B"); account and console work never stops the autopilot (`autopilot-plan` §1). Owner: review `launch-catalog.json` ids before creating store products; decide launch prices and ADR-0026 (location precision); the `.claude/rules/ios-shell.md` wording update suggested in `stories/STORY-01-03-02.md` Evidence.
6. On the Mac: commit the `Package.resolved` Xcode updates (GoogleSignIn + FirebaseFunctions pins).
7. Autopilot: only open `bug` issues remain, then it stops (`roadmap-done`). EPIC-01-10 and -11 are deferred until after the owner's project breakdown (owner, 2026-12-05).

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
- Push ask vs the link nudge (STORY-01-08-01, decided by the agent): a guest's online first log shows the link nudge, and the notification soft-ask comes on the next log. The owner may swap the order.
- The Social cards and the fart detail sheet show no author name or avatar yet (needs the public profile read; STORY-01-05-01 and STORY-01-07-07 Decisions). Owner to confirm it can wait for a later story.
- Android backup (STORY-01-08-06, decided by the agent): the whole preferences file is excluded, so the under-13 block (`age_gate_blocked`) no longer follows to a new phone (a reinstall already resets it). Owner may ask for it to stay backed up.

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
