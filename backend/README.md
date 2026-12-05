# backend

Firebase rules, indexes and Cloud Functions for Fart Map (`planning/architecture/Backend.md` §6a–§8, `DataContracts.md` §5).

- Projects: `dev` = `fart-map-dev` (default alias), `prod` = `fart-map-1a558` (`.firebaserc`).
- Runtime: Cloud Functions 2nd generation, TypeScript, Node.js 22 (`firebase.json`). Install Node 22 LTS locally (macOS `brew install node@22`, Windows `winget install OpenJS.NodeJS.LTS`, or nvm). The emulator suite needs Java 21 on `PATH`/`JAVA_HOME` (`firebase-tools` 15 refuses older JDKs); the same JDK 21 the Gradle daemon uses works.
- Region: `europe-west1` for functions (`functions/src/region.ts`) and for the Firestore database (`firestore.location` in `firebase.json`, used when a deploy has to create the database). Keep the two equal; a database's location can't be changed after creation.

## Commands

```bash
cd backend/functions
npm ci                      # install
npm run build               # type-check and compile to lib/
npm run lint                # eslint
npm test                    # unit tests, then rules and trigger tests against the Firestore and Storage emulators on a demo project
```

Deploy (CI does this; locally only with explicit intent):

```bash
cd backend
firebase deploy --only firestore:rules,firestore:indexes,storage -P dev
firebase deploy --only functions -P dev
```

Both projects must be on the Blaze plan before `functions` can be deployed. Service-account credentials for CI live in the GitHub environment secret `FIREBASE_SERVICE_ACCOUNT`, set separately in the `dev` and `prod` environments (`.github/workflows/deploy-backend.yml`); never commit them.

## Layout

- `firestore.rules`, `storage.rules`, `firestore.indexes.json` — default deny; feature stories add rules above the catch-all.
- `functions/src/index.ts` — exported functions; `src/lib/` — idempotency and redacted logging helpers.
- `functions/test/` — vitest; `test/emulator/*.test.ts` run against the emulators through `firebase emulators:exec`, `test/*.test.ts` are unit tests.

## Test coverage (DataContracts.md §9, Backend.md §11)

Emulator test files are in `functions/test/emulator/`, unit test files in `functions/test/`. Quoted names are the start of `describe` titles or, where marked, of single tests.

| Contract item | Where it's proven |
|---|---|
| §9.1 visibility reads | `farts.rules.test.ts` "farts: single reads", "farts: queries", "farts: map queries", "farts: nearby query" |
| §9.2 follow approval and block precedence | `farts.rules.test.ts` "farts: single reads" (FOLLOWERS tests); `social.rules.test.ts` "reactions", "reactions on unreadable farts". The follow lifecycle is Phase 2 (SOCIAL-03); client follow access is closed (`defaultDeny.rules.test.ts` "closed collections") |
| §9.3 comment/reaction vs hidden content | `social.rules.test.ts` "reactions on unreadable farts". Comments stay closed (`defaultDeny.rules.test.ts`) until their story |
| §9.4 following-list privacy | `defaultDeny.rules.test.ts` "closed collections" (`follow_relationships`); `users.rules.test.ts` "users: public profile" |
| §9.5 progression integrity | `defaultDeny.rules.test.ts` "closed collections" (progress, XP, achievements, challenges, leaderboards); `users.rules.test.ts` "user_stats"; `userStats.test.ts` |
| §9.6 report isolation | `social.rules.test.ts` "moderation reports" |
| §9.7 projection | `farts.rules.test.ts` "farts: create" (test "denies precise coordinates or unknown keys on the public doc"); `fartCreated.test.ts`; `location.test.ts`; `reactionPush.test.ts` "buildReactionMessage" |
| §9.8 entitlements | `farts.rules.test.ts` "farts: create" (paid cosmetics tests); `users.rules.test.ts` "users: public profile"; `monetization.rules.test.ts` "entitlements and unlock tokens". Token single use: STORY-01-06-04 (deferred, `OwnerTodo.md` F) |
| §9.9 private location | `farts.rules.test.ts` "farts: private location"; `fartRemoved.test.ts` |
| §9.10 anonymous sessions | anonymous create and react cases in `farts.rules.test.ts` "farts: create" and `social.rules.test.ts` "reactions". Linking, server side: `syncAccountProviders.test.ts`, `accountProviders.test.ts`; keeping the uid is the client's `linkWithCredential` (STORY-01-02-04) |
| Backend §11.4 Storage | `storage.rules.test.ts` "storage default deny" (Phase 1 opens no path) |
| Backend §11.6 functions | counters: `reactionWritten.test.ts`, `userStats.test.ts`; fan-out: `reactionPush.test.ts`, `deviceWritten.test.ts`; auto-hide: `reportCreated.test.ts`; projection re-validation: `fartCreated.test.ts`; purge: `fartRemoved.test.ts`; account deletion: `deleteAccount.test.ts` (unit and emulator). Entitlement mirror: STORY-01-06-03; token lifecycle: STORY-01-06-04 (both deferred) |
| Prod deploy list | `deployFunctions.test.ts` "prod deploy list" |
