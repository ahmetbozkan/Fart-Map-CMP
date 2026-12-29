# Data Contracts: Fart Map (Remote/Firestore Contract)

> **Planning spine position:** authoritative remote data contract and security-rule intent.
> Upstream: `architecture/Architecture.md`, `architecture/Security.md`, `architecture/LocalData.md`, `product/features/`, `product/SocialSystems.md`, `product/ProgressionSystems.md`, ADR-0002/0007/0009/0010/0012/0014.
> Downstream: Firestore schema implementation, security rules, repository remote mappers, sync policy implementation.
> This document defines canonical remote entities and rule intent. Documents defined here are also the local shape: Firestore's offline cache stores them as-is (ADR-0022, `LocalData.md`).

---

## 1) Purpose

This document defines the remote data model and access control contract for backend-backed features.

It ensures:

- consistent client-backend data shape,
- enforceable visibility/privacy boundaries,
- backend authority over sensitive decisions,
- reliable local-first synchronization mapping.

---

## 2) Contract Principles

1. **Backend is authoritative for access control.**
2. **Remote schema must round-trip all required product fields.**
3. **Visibility rules are explicit and enforceable (ADR-0010).**
4. **Follow approval gates follower-only content (ADR-0009).**
5. **Following-list privacy defaults private (ADR-0012).**
6. **No unlock-expiry time field for rewarded ads in MVP policy context (single-use action model).**
7. **Remote models are stable contracts; additive evolution only unless migration strategy approved.**

---

## 3) Canonical Collections and Documents

Collection names are canonical for planning; implementation may add namespace prefixes by environment.

## 3.1 `users/{userId}` (public profile, ADR-0025)

| Field | Type | Required | Notes |
|---|---|---|---|
| `user_id` | String | Yes | Must equal path `userId` |
| `display_name` | String | Yes | Public profile |
| `avatar_id` | String | Yes | Profile avatar |
| `bio` | String? | No | Optional |
| `signature_style_id` | String? | No | ADR-0013 single style |
| `follower_count` | Int | Yes | Denormalized, server-written |
| `following_count` | Int | Yes | Denormalized, server-written |
| `is_following_list_public` | Boolean | Yes | ADR-0012 flag; default false |
| `is_supporter` | Boolean? | No | **Server-only** (Admin SDK). Absent = false. Supporter badge on the profile and fart detail (ADR-0028; fart-detail decision 15); `revenueCatWebhook` sets it from the all-access entitlement (§3.14) |
| `created_at` | Timestamp | Yes | Server timestamp |
| `updated_at` | Timestamp | Yes | Server timestamp |

Readable by any signed-in user. The owner creates it and edits only `display_name`, `avatar_id`, `bio`, `signature_style_id`, `is_following_list_public`. At launch the app edits `display_name` and `avatar_id` together from the Edit profile sheet (`my-profile` decision 8, `screens/edit-profile.md`), online only. The rules re-check a changed avatar like a fart's (free and active, or owned). A **changed** `display_name` must be 3–24 characters with no line break or tab and no leading or trailing space, and the same batch must stamp `private/rename_guard` (§3.1.3); an unchanged name keeps the 1–50 check, so an older long name still allows an avatar-only save. `onProfileNameWritten` checks every new or changed name against the banned-terms list and, on a match, swaps in a generated name and sets `private/account.name_reset_notice` (edit-profile decision 7).

**Creation (STORY-01-02-02):** the app creates the doc once the session is Active and the server confirms the doc is missing. It writes:
- a generated display name, `<Adjective> <Noun> <10–99>`;
- a free starter avatar.

It does not set `bio` or `signature_style_id`. The create is tried once per uid per app process.

### 3.1.1 `users/{userId}/private/account` (owner-only, ADR-0025)

| Field | Type | Required | Notes |
|---|---|---|---|
| `age_band` | String enum | Yes | AGE_13_17 / AGE_18_PLUS (under-13 is blocked at sign-up; `ContentSafety.md` §5). Set once by the owner, immutable |
| `linked_providers` | Array<String> | Yes | e.g. `google`, `apple`; empty for anonymous. Server-managed: `[]` on the client create, then derived from the Firebase Auth record by the `syncAccountProviders` callable (STORY-01-02-04) |
| `is_anonymous` | Boolean | Yes | ADR-0018; flips to false on account linking. Server-managed: set on the client create from the sign-in provider (rules check it), then re-derived by `syncAccountProviders`, which the client calls when a linked session's doc is stale |
| `is_suspended` | Boolean | Yes | Moderation enforcement. Server-managed |
| `terms_version` | Int | Yes* | The Terms version accepted at sign-up, 1 or higher (`first-run` decision 9). Set once on create, together with `terms_accepted_at` |
| `terms_accepted_at` | Timestamp | Yes* | Server time of that acceptance |
| `name_reset_notice` | Boolean | No | `true` when `onProfileNameWritten` swapped a banned name; Profile shows a one-time notice. The owner may only set it to `false` (edit-profile decision 7) |
| `created_at` | Timestamp | Yes | Server timestamp |
| `updated_at` | Timestamp | Yes | Server timestamp |

\* The rules refuse a create without them. Accounts created before 2026-12-26 stay without them.

Readable by the owner only; never readable by other users (it reveals whether a user is a minor).

### 3.1.2 `users/{userId}/private/log_guard` (owner-only; ADR-0033, log-fart decision 16)

| Field | Type | Required | Notes |
|---|---|---|---|
| `last_fart_at` | Timestamp | Yes | Request time of the author's last fart create |
| `last_fart_id` | String | Yes | Id of that fart; the create rule requires it to match, so one batch can't carry two farts |

Written by the client in every fart-create batch (the rules require it there, stamped with the request time); the fart create is denied when the stamp before the batch is under 60 s old. Owner read and write only, never deleted by clients; a guard written alone only throttles its own author. Removed with the user tree on account deletion.

### 3.1.3 `users/{userId}/private/rename_guard` (owner-only; edit-profile decision 6)

| Field | Type | Required | Notes |
|---|---|---|---|
| `day` | Int | Yes | UTC day index (`floor(ms / 86 400 000)`) of the request; the rules require today's |
| `count` | Int | Yes | Renames on `day`: 1 on a new day (or no doc), else the previous count + 1, at most 3 |
| `updated_at` | Timestamp | Yes | Request time; the profile update's rule requires this stamp in the same batch |

Exactly these three fields. Written by the client in every batch that changes `display_name`; owner read and write only. Removed with the user tree on account deletion.

### 3.1.4 `users/{userId}/private/notification_prefs` (owner-only; settings-safety decision 1)

| Field | Type | Required | Notes |
|---|---|---|---|
| `reactions` | Boolean | No | Reaction pushes. Absent = on |
| `follows` | Boolean | No | `new_follower`, `follow_request` and `follow_accepted` pushes. Absent = on |
| `updated_at` | Timestamp | Yes | Request time |

Exactly these fields. No doc means both on; the app creates it with the first change and merges one switch at a time, so two devices don't undo each other. Owner read and write only, never deleted by clients. `onReactionCreated` and `onFollowPush` read the recipient's doc before each push and send nothing when the switch is `false` (Backend.md §6b rule 6). Removed with the user tree on account deletion.

### 3.1.5 `users/{userId}/private/friend_code` (server-written, owner-read; add-friend decisions 5–6, ADR-0036)

| Field | Type | Required | Notes |
|---|---|---|---|
| `code` | String | Yes | The user's current friend code in its stored form, `LOUD-TACO-7K4Q` |
| `created_at` | Timestamp | Yes | Server timestamp |

A copy of the user's entry in `friend_codes` (§3.20), so the app can show it offline. Created by the first `getFriendCode` call, replaced by `resetFriendCode`. No client writes. Removed with the user tree on account deletion.

### 3.1a `user_stats/{userId}` (server-written, owner-read; STORY-01-07-04, ADR-0027; streak and countries: `my-profile` decisions 16–18)

| Field | Type | Required | Notes |
|---|---|---|---|
| `user_id` | String | Yes | Equals path `userId` |
| `fart_count` | Int | Yes | Farts logged minus farts removed (author delete or moderation), any visibility. May be −1 for a moment when events arrive out of order; clients show `max(0, n)` |
| `reactions_received_count` | Int | Yes | Other users' reaction docs on this user's farts (own reactions excluded; a type change isn't a new reaction; an unreact lowers it; removing the fart doesn't) |
| `days_active_count` | Int | Yes | Distinct UTC days on which the server saw this user log a fart (trigger event time, never the client-picked fart time) |
| `last_active_day` | String | Yes | `YYYY-MM-DD` (UTC) of the latest counted day |
| `current_streak` | Int | No | Consecutive local days with a logged fart, as of `last_streak_day`. The server only changes it on a log (same day: no change; the next day: +1; later: 1), so clients show 0 once `last_streak_day` is before yesterday in the user's local date. Removal never lowers it |
| `best_streak` | Int | No | Highest `current_streak` ever reached |
| `last_streak_day` | String | No | `YYYY-MM-DD` in the zone sent with that fart (§3.2.1 `time_zone`, UTC when missing or unknown), of the fart's `timestamp_epoch_ms` clamped to the 48 h before the trigger event time (an offline log counts on its own day, `my-profile` decision 23) |
| `countries` | Array<String> | No | ISO 3166-1 alpha-2 codes of the countries the user's farts were logged in, each once (`arrayUnion`). From the fuzzed public point and the bundled Natural Earth borders (`functions/src/lib/countries.ts`): a point within 20 km of a coast takes the nearest country; open sea or a breakaway/disputed area adds none. Removal never takes one back |
| `country_count` | Int | No | Size of `countries` |
| `updated_at` | Timestamp | Yes | Server timestamp |

Written only by `onFartCreated` (+1 fart, maybe +1 day, the streak, maybe a country), `onFartRemoved` (−1 fart) and `onReactionWritten` (±1 received), through `backend/functions/src/lib/userStats.ts`, and only while `users/{uid}/private/account` exists, so nothing is re-created after an account deletion. Readable by the owner only; no client writes. A missing doc means all zeros. Repair or backfill (dev): `npm run backfill:stats -- --project fart-map-dev`. The public subset is copied to `public_stats` (§3.1b); the rest (reactions, days active, the country list) stays owner-only.

### 3.1b `public_stats/{userId}` (server-written, signed-in read; other-profiles decision 16)

The streak and counts other people see on a profile. A copy of §3.1a, so it counts **every fart, PRIVATE included**, the same numbers as the owner's own profile (owner decision 2026-12-17: "private" hides the pin, not the count). Accepted consequences: a PRIVATE log can show as a rise in `fart_count` or the streak, and a PRIVATE fart in a new country as a rise in `country_count` (never which country). The doc has no block or age-band check on purpose: a refusal only between blocked users would tell the blocked person they were blocked, and a teen's numbers are shown to adults like anyone's (other-profiles decision 2).

| Field | Type | Required | Notes |
|---|---|---|---|
| `user_id` | String | Yes | Equals path `userId` |
| `current_streak` | Int | Yes | As §3.1a (0 when none); clients show 0 once `last_streak_day` is before yesterday in their local date |
| `best_streak` | Int | Yes | As §3.1a (0 when none) |
| `last_streak_day` | String | Yes | `YYYY-MM-DD`, or null when the user has no streak yet |
| `fart_count` | Int | Yes | As §3.1a; clients show `max(0, n)` |
| `country_count` | Int | Yes | As §3.1a (0 when none) |
| `updated_at` | Timestamp | Yes | Server timestamp of the copy |

Kept by `onUserStatsWritten` (`triggers/publicStats.ts`): on every `user_stats` write it copies the live counters when one of these fields changed (a reaction alone changes nothing here, so no copy write), and deletes the copy when `user_stats` is deleted. Backfill (dev): `npm run backfill:publicProfile -- --project fart-map-dev`. A missing doc means the user has no stats yet (clients show zeros). Removed on account deletion (§3.18).

---

## 3.2 `farts/{fartId}`

| Field | Type | Required | Notes |
|---|---|---|---|
| `fart_id` | String | Yes | Must equal path `fartId` |
| `author_user_id` | String | Yes | Owner uid |
| `public_lat` | Double | Yes | Fuzzed coordinate (ADR-0019); never the true position |
| `public_lng` | Double | Yes | Fuzzed coordinate (ADR-0019) |
| `coarse_location_key` | String | Yes | Public-safe bucket: a geohash-6 cell (rules enforce the format) |
| `timestamp_epoch_ms` | Long | Yes | Event time |
| `avatar_id` | String | Yes | CREATE-03.3 |
| `flavor_level` | Int | Yes | 1..5 |
| `intensity_value` | Float | Yes | 0.0..1.0 |
| `description_text` | String? | No | Optional |
| `sound_id` | String? | No | Optional |
| `voice_url` | String? | No | Optional; ADR-0014 |
| `visibility_mode` | String enum | Yes | PUBLIC / FOLLOWERS / PRIVATE |
| `reaction_count` | Int | Yes | Denormalized |
| `reaction_breakdown` | Map<String, Int> | Yes | Denormalized by type |
| `comment_count` | Int | Yes | Denormalized |
| `report_count` | Int | Yes | Backend-written |
| `is_hidden` | Boolean | Yes | Backend-written; true after 3 distinct reports pending review |
| `is_removed` | Boolean | Yes | moderation/user delete |
| `hidden_reason` | String? | No | Server-only: `BANNED_TERM` when the banned-term check hid it (log-fart decision 19); absent for report auto-hide |
| `removed_reason` | String? | No | audit reason: `USER_DELETED` (client), `OFFICIAL_RETIRED` (seed script) |
| `is_official` | Boolean? | No | Server-only (Admin SDK); absent = false. True only on "Fart Map Official" landmark markers, together with `author_user_id == fart_map_official` (see below) |
| `created_at` | Timestamp | Yes | server set |
| `updated_at` | Timestamp | Yes | server set |

**Official landmark markers** (ADR-0023 cold start; `docs/breakdown/epics/07-explore-map/epic.md` decision 12): owner-seeded farts written only by `npm run seed:official` (`backend/functions/src/admin/seedOfficial.ts`) with `is_official = true`, the reserved author `fart_map_official` (no account, profile, devices or stats behind it), PUBLIC visibility and the joke in `description_text`. They mark places, not people, so `public_lat`/`public_lng` are the **exact landmark point** and there is no `private/location`; `onFartCreated` skips re-fuzzing them. Clients can never set `is_official` (it is outside both write allowlists), and client creates under an `official_*` id are denied, so no one can squat a marker id before it is seeded; the seed refuses to merge over a non-official doc. Reactions work as on any fart; reports are counted but never auto-hide them (§3.12); they are never counted in `region_counts` (§3.19). Retired with `--remove` (`is_removed = true`, `removed_reason = OFFICIAL_RETIRED`).

### 3.2.1 `farts/{fartId}/private/location`

| Field | Type | Required | Notes |
|---|---|---|---|
| `lat` | Double | Yes | Precise coordinate |
| `lng` | Double | Yes | Precise coordinate |
| `time_zone` | String | No | The device's IANA zone at log time (or null), for the local-day streak (`my-profile` decision 16). Rules: 1–64 chars, zone-shaped; the server re-checks it and falls back to UTC |
| `avatar_unlock_token_id`, `sound_unlock_token_id` | String | No | The rewarded-ad token (§3.15) that pays for this fart's avatar or sound. Send it only when the item is neither owned nor covered by the subscription: a named token alone decides (an invalid one denies the fart, even for an owned item) and is used up |
| `updated_at` | Timestamp | Yes | Server set |

Readable by the author only (ADR-0019). The client reads it once per own fart on the map, to draw the author's own markers at their precise point for the author alone (explore-map decision 14); it is never shown to anyone else or logged, and it lives only in memory and in the Firestore local cache, which sign-out wipes. The author writes it exactly once, in the same batch that creates the fart. Rules require it there, and it can't be created later or updated (STORY-01-04-01; moving a fart is not in Phase 1). The `onFartCreated` trigger recomputes `public_lat`/`public_lng`/`coarse_location_key` from this document and overwrites the public fields on mismatch (`backend/functions/src/triggers/fartCreated.ts`; a fart that is already removed is skipped quietly). When the author soft-deletes the fart (`is_removed = true`, `removed_reason = USER_DELETED`), the `onFartRemoved` trigger deletes this document through the Admin SDK (`triggers/fartRemoved.ts`, STORY-01-04-05); clients never delete it.

**How the public fields are computed (ADR-0019 §3, STORY-01-03-01):**
- `coarse_location_key` = the geohash-6 cell of the precise point.
- `public_lat`/`public_lng` = the cell center plus `(u − 0.5) × 0.8 × cell size` on each axis. `u` = FNV-1a 32-bit of the UTF-8 bytes of `"<fartId>:lat"` (or `":lng"`) divided by 2³², so the point stays in the middle 80% of the cell and is stable per fart.
- If that point equals the precise one, the offset is mirrored (or, at offset 0, moved by +0.25 × cell size).
- Two implementations with identical results: `shared` `core/domain/location/LocationFuzzer` (client, at write time) and `backend/functions/src/lib/location.ts` (re-validation, admin scripts). Both test suites assert `backend/functions/test/fixtures/location-fuzz-vectors.json`. Changing the algorithm changes every stored public point, so it needs a superseding ADR.
- Dev test farts: `npm run seed:farts -- --project fart-map-dev` (dev and emulator only; `OwnerTodo.md` D).

---

## 3.3 `farts/{fartId}/reactions/{userId}`

| Field | Type | Required |
|---|---|---|
| `fart_id` | String | Yes |
| `user_id` | String | Yes |
| `type` | String enum | Yes — DEAD / TOXIC / RIP / SMELLED / LEGEND (`SocialSystems.md` §2) |
| `created_at` | Timestamp | Yes |

Document identity enforces one reaction per user per fart. `reaction_count` and `reaction_breakdown` on the parent are maintained by a Cloud Function trigger (ADR-0015). Read: the reacting user's own doc only (by document `get`, for the fart's readers); the reactor list is never readable, so reactor ids stay hidden.

---

## 3.4 `farts/{fartId}/comments/{commentId}`

| Field | Type | Required |
|---|---|---|
| `comment_id` | String | Yes |
| `fart_id` | String | Yes |
| `author_id` | String | Yes |
| `body` | String | Yes |
| `mentions` | Array<String> | No |
| `created_at` | Timestamp | Yes |
| `deleted_at` | Timestamp? | No |

---

## 3.5 `follow_relationships/{fromUserId_toUserId}`

| Field | Type | Required |
|---|---|---|
| `from_user_id` | String | Yes |
| `to_user_id` | String | Yes |
| `status` | String enum | Yes | APPROVED / PENDING (ADR-0034). An instant follow is written APPROVED; only a 13–17 → 13–17 request starts PENDING. Unfollow, cancel, remove, block and account deletion delete the doc |
| `from_minor` | Boolean | Yes | The follower is 13–17; rules check it against their age band. An adult target can't read edges with `from_minor == true` (follow-graph decision 14): teen fans count but stay anonymous to adults |
| `requested_at` | Timestamp | Yes |
| `resolved_at` | Timestamp? | No | Set when a PENDING request is approved |

---

Counts: `onFollowWritten` keeps `users/{to}.follower_count` and `users/{from}.following_count` equal to the APPROVED edges (follow-graph decision 8). Reads: the follower; the target, except an adult never reads (or deletes) a 13–17 follower's edge (their followers query adds `from_minor == false`; blocking removes such a fan); a requester without a known age band can't follow; anyone may read the APPROVED edges of a following list whose owner opted in (`is_following_list_public`, ADR-0012), never across a block; a 13–17 owner's opened list is readable by 13–17 users only (minors never appear in discovery for adults). Nobody else reads a follower list.

## 3.5a `follow_declines/{fromUserId_toUserId}` (target-only, follow-graph decision 3)

A silent decline of a pending teen request. Kept apart from the edge so the requester can never read that a decline happened: their request just stays "Requested".

| Field | Type | Required | Notes |
|---|---|---|---|
| `from_user_id` | String | Yes | The requester |
| `to_user_id` | String | Yes | The target; the only client that may create or read the marker |
| `declined_at` | Timestamp | Yes | server time (rules) |

The target's request inbox hides requests with a marker, and no request push goes out while one exists. The hourly `sweepFollowDeclines` job deletes a marker once `declined_at` is 7 days old, together with its request if still PENDING, so the requester may ask again. Clients never update or delete a marker.

## 3.5b `users/{userId}/friend_farts/{fartId}` (owner read, server-written; follow-graph decision 11)

The Friends list: a copy of every PUBLIC / FOLLOWERS fart of everyone the user actively follows. List rules can't check a follow per document, so the Friends map tab and the followed Feed read this list instead of querying `farts`.

Fields: the map marker's fields of `farts/{fartId}` only (§3.2): `fart_id`, `author_user_id`, `public_lat`, `public_lng`, `coarse_location_key`, `timestamp_epoch_ms`, `avatar_id`, `flavor_level`, `intensity_value`, `visibility_mode`, optional `description_text` and `sound_id`. Fuzzed coordinates only (ADR-0019). **No reaction counters**: copying them would rewrite every follower's copy on every reaction, so the client reads the live fart doc for counts (the per-doc FOLLOWERS rule lets a follower read it).

Kept by functions (`triggers/friendFarts.ts`):
- `onFartWrittenFriends`: a write that changes a copied field rewrites the copy for every active follower; a fart that is removed, hidden, PRIVATE (or unknown visibility), official or deleted loses every copy (collection-group query on `fart_id`, field override in `firestore.indexes.json`).
- `onFollowWrittenFriends`: a new active follow copies the author's newest 200 eligible farts; an ended one (unfollow, removed follower, block, account deletion) deletes that author's copies.

Account deletion removes the user's own list with the profile tree, and their farts' copies through the fart deletes. Clients never write it.

## 3.5c `follow_gates/{userId}` (server-written, single-doc read; other-profiles decision 17)

Tells a viewer whether a profile can be followed, without exposing the owner-only age band.

| Field | Type | Required | Notes |
|---|---|---|---|
| `mode` | String enum | Yes | `OPEN` (the user is 18+: anyone follows at once) or `REQUEST` (the user is 13-17: only a 13-17 viewer may ask, §3.5) |
| `updated_at` | Timestamp | Yes | Server timestamp |

Written by `onAccountWrittenFollowGate` (`triggers/followGate.ts`) when `users/{uid}/private/account` is created (the age band is immutable, a changed band rewrites it). An unknown or missing band writes nothing (fails closed). Backfill (dev): `npm run backfill:publicProfile -- --project fart-map-dev`. Removed on account deletion (§3.18).

Read by document id only (`get`, never a list). The read is denied when the viewer is the target (the app never needs its own gate), when there is a block either way, when the mode is `REQUEST` and the viewer is not 13-17, and when the doc is missing. The client treats any denied or missing read as "no Follow button and no farts list", which covers adult to teen and the blocked side without saying which.

## 3.6 `blocks/{blockerId_blockedId}`

| Field | Type | Required |
|---|---|---|
| `blocker_id` | String | Yes |
| `blocked_id` | String | Yes |
| `created_at` | Timestamp | Yes |

---

## 3.7 `user_progress/{userId}`

| Field | Type | Required |
|---|---|---|
| `user_id` | String | Yes |
| `total_xp` | Int | Yes |
| `current_level` | Int | Yes |
| `xp_to_next` | Int | Yes |
| `xp_today` | Int | Yes |
| `current_streak_days` | Int | Yes |
| `longest_streak_days` | Int | Yes |
| `last_streak_action_at` | Timestamp? | No |
| `trust_score` | Float | Yes |
| `updated_at` | Timestamp | Yes |

---

## 3.8 `xp_events/{eventId}` (append-only)

| Field | Type | Required |
|---|---|---|
| `event_id` | String | Yes |
| `user_id` | String | Yes |
| `source` | String enum | Yes |
| `amount` | Int | Yes |
| `fart_id` | String? | No |
| `created_at` | Timestamp | Yes |

---

## 3.9 `achievements/{achievementId}` and `user_achievements/{userId_achievementId}`

`achievements` (static/reference):

| Field | Type | Required |
|---|---|---|
| `achievement_id` | String | Yes |
| `title` | String | Yes |
| `description` | String | Yes |
| `category` | String enum | Yes |
| `xp_reward` | Int | Yes |
| `badge_asset_id` | String | Yes |
| `is_secret` | Boolean | Yes |

`user_achievements`:

| Field | Type | Required |
|---|---|---|
| `user_id` | String | Yes |
| `achievement_id` | String | Yes |
| `unlocked_at` | Timestamp | Yes |

---

## 3.10 `challenges/{challengeId}` and `user_challenge_progress/{userId_challengeId}`

`challenges`:

| Field | Type | Required |
|---|---|---|
| `challenge_id` | String | Yes |
| `title` | String | Yes |
| `type` | String enum | Yes |
| `goal` | Int | Yes |
| `start_at` | Timestamp | Yes |
| `end_at` | Timestamp | Yes |
| `xp_reward` | Int | Yes |
| `badge_id` | String? | No |

`user_challenge_progress`:

| Field | Type | Required |
|---|---|---|
| `user_id` | String | Yes |
| `challenge_id` | String | Yes |
| `progress_value` | Int | Yes |
| `is_completed` | Boolean | Yes |
| `completed_at` | Timestamp? | No |

---

## 3.11 `leaderboard_entries/{scope_period_userId}`

Precomputed read model written by backend jobs/functions.

| Field | Type | Required |
|---|---|---|
| `scope` | String enum | Yes | GLOBAL / LOCAL / FOLLOWERS |
| `period` | String enum | Yes | DAILY / WEEKLY / ALL_TIME |
| `user_id` | String | Yes |
| `rank` | Int | Yes |
| `score` | Float | Yes |
| `updated_at` | Timestamp | Yes |

Client must not compute ranks.

---

## 3.12 `moderation_reports/{reportId}`

Restricted moderation collection. The document id is `{reporter_user_id}_{target_type}_{target_id}`, so one account files at most one report per target (rules enforce it); auto-hide counts distinct reporters.

| Field | Type | Required |
|---|---|---|
| `report_id` | String | Yes |
| `reporter_user_id` | String | Yes |
| `target_type` | String enum | Yes | FART / COMMENT / USER (the app files FART from the fart sheet and USER from other people's profiles, `other-profiles` decision 19; `onReportCreated` counts FART only, a USER report is stored for moderators and triggers no automation) |
| `target_id` | String | Yes |
| `reason_code` | String | Yes | HARASSMENT / PRIVATE_INFO / MINOR_SAFETY / SEXUAL / ILLEGAL / SPAM / OTHER (`ReportReason`, STORY-01-05-03). Review MINOR_SAFETY first (`ContentSafety.md` §5) |
| `status` | String enum | Yes | OPEN / UNDER_REVIEW / ACTIONED / DISMISSED |
| `created_at` | Timestamp | Yes |
| `updated_at` | Timestamp | Yes |

**Auto-hide (`onReportCreated`, ADR-0015):** each created FART report increments the fart's `report_count`; at 3 the fart gets `is_hidden = true` and leaves public reads (its author still sees it). Reports by the fart's author, and reports on PRIVATE, removed or missing farts, aren't counted. The rules accept only the listed `reason_code` values. Only moderation (Admin SDK) un-hides, and then also resets `report_count` to 0, or the next report hides it again. Official landmark markers (§3.2) are counted but never auto-hidden; the owner reviews their reports and retires one with the seed script.

**System reports (log-fart decision 19):** when the banned-term check hides a fart it files `system_banned_term_{fartId}` with `reporter_user_id = system` and `reason_code = BANNED_TERM` (server-only; clients can't file it). It queues human review and is never counted toward `report_count` or auto-hide.

---

## 3.13 `cosmetic_items/{itemId}` (catalog, backend-managed)

| Field | Type | Required | Notes |
|---|---|---|---|
| `item_id` | String | Yes | Must equal path |
| `type` | String enum | Yes | AVATAR / SOUND |
| `name` | String | Yes | Humor copy |
| `description` | String? | No | One-line humor copy for the unlock sheet and the Store; every launch item has one |
| `asset_ref` | String | Yes | Bundled asset id or Storage path |
| `is_free` | Boolean | Yes | Free-tier guarantee |
| `store_product_id_android` | String? | No | Play product id |
| `store_product_id_ios` | String? | No | App Store product id |
| `rewarded_unlockable` | Boolean | Yes | Avatars and sounds only (`Monetization.md` §5) |
| `sort_order` | Int | Yes | |
| `is_active` | Boolean | Yes | |
| `updated_at` | Timestamp | Yes | |

Readable by all authenticated users; writable by backend/admin only.

**Catalog files (the single source):**
- Free starter items: `backend/catalog/starter-catalog.json` (free items only). The app's starter list must match it; `StarterCatalogParityTest` checks this.
- Paid launch items and packs (§3.13a): `backend/catalog/launch-catalog.json` (paid items only, each with a `description` and both store product ids). For items and packs alike, the store product id equals the item or pack id on both stores; ids are permanent once the store products exist. Prices live in RevenueCat Offerings, never in the repo (ADR-0024).
- The all-access plans aren't in the catalog. Play: one subscription `all_access` with the base plans `monthly` and `annual`, so Play itself stops someone from holding both. App Store: `all_access_monthly` and `all_access_annual` in one subscription group. The app tells them apart by their billing period, never by id, and both grant the RevenueCat entitlement `all_access`.
- Every SOUND's `asset_ref` equals its id and has a bundled clip (`BundledSoundsParityTest`).
- `npm run seed:catalog -- --project <id>` in `backend/functions` upserts both files (Admin SDK + ADC). It accepts `fart-map-dev`, `demo-*` emulator projects, and prod only with `--confirm-prod`. It never deletes: retire an item or pack with `is_active: false`. It merges, so a field removed from the JSON stays in Firestore until it is cleared in the console. An owned item stays usable after it is retired (rules `cosmeticAllowed`).

## 3.13a `cosmetic_packs/{packId}` (catalog, backend-managed)

| Field | Type | Required | Notes |
|---|---|---|---|
| `pack_id` | String | Yes | Must equal path; `pack_*` |
| `name` | String | Yes | Humor copy |
| `description` | String | Yes | One-line humor copy |
| `item_ids` | Array<String> | Yes | ≥ 2 distinct paid `cosmetic_items` ids, all active while the pack is active; avatars and sounds may mix |
| `store_product_id_android` | String | Yes | Play product id (= `pack_id`) |
| `store_product_id_ios` | String | Yes | App Store product id (= `pack_id`) |
| `sort_order` | Int | Yes | |
| `is_active` | Boolean | Yes | |
| `updated_at` | Timestamp | Yes | |

`pack_starter` is the starter pack (store decision 6): offered once after the first log, and always sold in the Store. No item sits in two packs, so packs never overlap. Someone who already owns one of its items is not shown the sheet, but can still buy the pack in the Store.

A pack is a store product that grants several items; a fart never references a pack. Readable by all authenticated users; writable by backend/admin only. The purchase webhook grants each listed item in `user_entitlements` (EPIC-01-06).

## 3.14 `user_entitlements/{userId}` (backend-written, ADR-0016)

| Field | Type | Required | Notes |
|---|---|---|---|
| `user_id` | String | Yes | Must equal path |
| `items` | Map<String, { `source`: PURCHASE / REWARDED_AD / EARNED / SUBSCRIPTION, `granted_at`: Timestamp, `expires_at`: Timestamp? }> | Yes | Keyed by `item_id` |
| `premium_active` | Boolean | Yes | The all-access subscription (ADR-0028; monthly or annual) is active: every active paid cosmetic is usable without being in `items` (monetization-plumbing decision 2) |
| `premium_expires_at` | Timestamp? | No | When the current subscription period ends; null with `premium_active: false`. The rules also check it, so a missed expiry event can't keep premium on |
| `rc_synced_at` | Timestamp? | No | When the webhook read the RevenueCat state it wrote. A write from an older read is dropped, so two events for one user racing can't leave stale state |
| `updated_at` | Timestamp | Yes | |

Written only by `revenueCatWebhook` (monetization-plumbing chunk 2), which re-reads the subscriber's current state from the RevenueCat REST API on every event instead of trusting the event body. That makes duplicate or out-of-order events harmless.
- `items` with source PURCHASE are rebuilt from the store's one-time purchases. A pack grants each of its `item_ids`, and a refunded purchase drops out, so its item re-locks (decision 8).
- Items with any other source are written back exactly as stored (`expires_at` included).
- `granted_at` keeps the first grant time.
- Each sync replaces the whole document, so a field another writer adds later must be kept explicitly in the webhook.
- A uid with neither a profile nor a mirror (a deleted account) gets nothing written; the skip is logged as an error. RevenueCat app user ids are only used when they look like a Firebase uid (alphanumeric, at most 128).
- Prod mirrors production purchases only; dev also accepts sandbox purchases (decision 7).
- The webhook also sets `users/{uid}.is_supporter` to `premium_active` when the profile exists (§3.1).

Readable by the owner.

## 3.15 `rewarded_unlocks/{userId}/tokens/{tokenId}` (backend-written, ADR-0017)

| Field | Type | Required | Notes |
|---|---|---|---|
| `token_id` | String | Yes | Issued by the SSV callback function; the SHA-256 of the ad's transaction id, so a repeated callback can't issue twice |
| `item_id` | String | Yes | |
| `issued_at` | Timestamp | Yes | |
| `expires_at` | Timestamp | Yes | `issued_at` + 24 h (monetization-plumbing decision 4), and the TTL field that deletes the record. Validity window for *redeeming* the token. It is not an unlock duration: a redeemed token unlocks exactly one fart and the item re-locks (the "no `unlock_expiry`" rule) |
| `consumed_by_fart_id` | String? | No | Null until consumed |
| `consumed_at` | Timestamp? | No | Set with it |

Readable by the owner; never client-written.
- **Issued** by `admobRewardCallback` after it has verified Google's signature. The app sends the uid as the SSV `user_id` and the item id as `custom_data`. The ad unit must be one of ours (`REWARDED_AD_UNITS` in `backend/functions/src/index.ts`), the item active and `rewarded_unlockable` (avatar or sound), and the profile must exist.
- **Cap:** at most 3 tokens issued in any rolling 24 hours, used or not (decision 3). The number is `rewarded_ad_daily_cap` in the **server** template of Remote Config; without one it is 3. Anything that is not a whole number from 0 to 10 also counts as 3; 0 switches rewards off.
- **Redeemed** by naming the token in the fart's `private/location` (§3.2.1). The rules accept it once, for exactly that item, on a fart only: a token never sets the profile avatar.
- **Consumed** by `onFartCreated` (or `onFartRemoved`, if the fart is deleted first). The 60 s log throttle covers the moment in between; a reuse after a longer trigger delay is logged as an error (`unlock_token_consumption`, outcome `reused`).
- A fart logged offline is checked when it syncs: with a token that has expired by then, the whole write is denied.
- **Client** (`RewardedUnlockRepository`): stops offering a token 60 s before it expires, and once a fart naming it was handed off, unless the server refuses that fart. That memory lasts one app run.

## 3.16 `users/{userId}/devices/{deviceId}`

| Field | Type | Required | Notes |
|---|---|---|---|
| `fcm_token` | String | Yes | Sensitive identifier |
| `platform` | String enum | Yes | ANDROID / IOS |
| `updated_at` | Timestamp | Yes | |

Owner read/write only; removed on sign-out.

`deviceId`: a random UUID per user per install (`push_device_id`, user-scoped, LocalData §5). The client overwrites all three fields when a session becomes active, on app resume and on a token change, only while the OS permission is granted. It deletes the doc when the permission is gone and, best effort and bounded, before sign-out (STORY-01-08-02). `deleteUserData` removes the rest. On Android the FCM token only exists after sign-in with the permission granted (auto-init off). When a session ends without a confirmed token delete, the token is rotated, retried at the next start, and no doc is written while that is pending (STORY-01-08-06).

Server hygiene (STORY-01-08-03): on every device write, `onDeviceWritten` keeps one doc per token: the newest `updated_at` (ties to the greater path) wins across all uids and device ids, and the others are deleted (collection-group index on `fcm_token`). It also keeps at most 10 docs per user (newest `updated_at`). `onReactionCreated` sends to at most those 10 and deletes a doc whose token FCM reports as unregistered or invalid, unless it changed meanwhile.

## 3.17 `account_deletions/{userId}` (server-only, STORY-01-07-03)

| Field | Type | Required | Notes |
|---|---|---|---|
| `expire_at` | Timestamp | Yes | Deletion time + 2 h (above the ID token lifetime). TTL policy in `firestore.indexes.json` |

Written by the `deleteAccount` callable after the data pass and before the Auth user is deleted, so a deleted account always gets its second pass. When TTL removes it, `onAccountDeletionExpired` runs the data pass again (Backend.md §6a rule 5). Clients have no access (catch-all deny).

### 3.17a `reaction_push_windows/{windowId}` (server-only, fart-detail decisions 13–14)

| Field | Type | Required | Notes |
|---|---|---|---|
| `opened_at` | Timestamp | Yes | When the window's buzzing reaction push was sent |
| `extra_count` | Int | Yes | Reactions folded into the quiet "+N more" update since then |
| `alerted` | Boolean | Yes | The window's buzz has been sent |
| `alert_holder` | String | Yes | Hashed `runOnce` key (fart + reactor) of the delivery that holds the buzz; no uid |
| `alert_lease_until` | Timestamp? | Yes | While set and in the future, other deliveries update quietly; null once sent or after a failed send |
| `expire_at` | Timestamp | Yes | `opened_at` + 1 h + 1 day. TTL policy in `firestore.indexes.json` |

`windowId` is a SHA-256 prefix of the fart id; the doc carries no uid. `onReactionCreated` (`triggers/reactionPush.ts`) opens a window with the push that buzzes; every later counted reaction on that fart within 1 h increments `extra_count` and sends a quiet update that replaces the push in the tray (Backend.md §6b rule 4). Counted = what would push at all: not the author, not across a block, not on a hidden or removed fart, once per reactor per fart. A failed buzz frees the alert (`alert_lease_until` = null) and keeps the window and its count, so its retry, or the next reaction, buzzes; a crashed sender's 60 s lease runs out the same way. A failed quiet update is logged and not retried; contention on the window skips that push (logged). Clients have no access (catch-all deny). It holds no per-user data, so account deletion needs nothing here.

### 3.17c `follow_push_windows/{windowId}` (server-only, follow-graph decision 5)

`opened_at`, `extra_count`, `alerted`, `alert_holder` (hashed `runOnce` key), `expire_at` (`opened_at` + 1 h + 1 day, TTL). `windowId` is a SHA-256 prefix of the recipient's uid. `onFollowPush` (`triggers/followPush.ts`) opens a window with the new-follower push that buzzes; each later new follower within 1 h increments `extra_count` and sends a quiet "X and N others" update in the same tray slot. A failed buzz is retried by the same delivery. Clients have no access (catch-all deny); no per-user data.

### 3.17b `app_config/banned_terms` (server-written, signed-in read; log-fart decision 18)

`version` (Int), `terms` (Array<String>, normalized), `updated_at`. Only this doc id is readable. Seeded from `backend/moderation/banned-terms.json` by `npm run seed:bannedTerms`; the app checks the story against it as you type, and the banned-term trigger re-checks every created fart and every story change (whole words and phrases, after normalizing case, accents, leetspeak and stretched letters). A match sets `is_hidden` and `hidden_reason = BANNED_TERM` and files a system report (§3.12). PRIVATE farts are skipped (nobody else sees them, and a report would show private text to moderators); the check runs when a fart becomes non-PRIVATE. A later edit never un-hides; moderation does.

### 3.18 Account deletion coverage

`deleteUserData` in `backend/functions/src/callables/deleteAccount.ts` lists every collection that holds per-user data (§3.1–§3.3 with §3.1a stats, §3.1b `public_stats`, §3.5c `follow_gates`, §3.20 `friend_codes` and `friend_code_limits`, §3.5 / §3.5a follows and decline markers in both directions, §3.6, §3.12 filed reports, §3.14–§3.16). **A story that adds a per-user collection or field outside these (comments, progress, XP, achievements, challenges, leaderboards) extends `deleteUserData` and its emulator test in the same PR.** The caller's reactions are found through a collection-group query on `reactions.user_id` (field override in `firestore.indexes.json`). The same applies outside Firestore: the story that sends the uid to a third party (an Analytics user id, push providers) deletes it there on account deletion, or clears it at sign-out where the processor has no delete API.

**RevenueCat** gets the uid as its app user id, guests included. `onAccountDeletionRevenueCat` (`triggers/revenueCatCustomerDeletion.ts`) deletes the customer when the `account_deletions` marker is written, and again when its TTL removes it. It is a trigger with retries rather than a step of `deleteAccount`, so a RevenueCat outage can't block an account deletion. Dev-only until `monetization-plumbing` chunk 7, together with the webhook. The app also signs the SDK out when the session ends. Deleting the customer does **not** cancel a Google Play subscription: only the user can, in Play.

## 3.19 `region_counts/{cell}` (server-written, signed-in read; ADR-0023, explore-map decision 13)

| Field | Type | Required | Notes |
|---|---|---|---|
| `level` | Int | Yes | 3 or 4: the geohash precision of the cell (≈ 150 km / ≈ 40 km) |
| `cell` | String | Yes | Equals the doc id |
| `center_lat` / `center_lng` | Double | Yes | Centre of the geohash cell, where the bubble is drawn |
| `days` | Map<String, Int> | Yes | UTC day (`YYYY-MM-DD`) of the server-set `created_at` (never the client-picked fart time, so counts can't be piled onto a chosen day) → number of countable farts in the cell. Not indexed (field override) |
| `updated_at` | Timestamp | Yes | server set |

Aggregates for the zoomed-out map: a fart counts while it is PUBLIC, not hidden, not removed and not official. `onFartWrittenRegionCount` (`triggers/regionCountWritten.ts`) applies −1/+1 on every fart write, so hiding, removal, a visibility change and the projection correction all move the count. Only days from 7 days ago to tomorrow are written; the client sums the last 7 days; the daily `pruneRegionCounts` job drops older and non-positive days and deletes empty cells. It carries no uids and no points finer than a geohash-4 cell. Clients read only; there is no per-user data, so account deletion needs nothing here beyond the fart write it already causes. `npm run backfill:regionCounts` (`admin/backfillRegionCounts.ts`) recomputes every cell from the farts: run once after the first deploy, and any time as a repair.

**Client read** (`FirestoreRegionCountRepository`, map chunk 4): under Global, below zoom 10 the map reads level 4, and below zoom 8 level 3. It runs one listener per geohash cover prefix (`level ==` plus a `cell` range ordered by `cell`, limit 100, composite index `level`+`cell`), or one world listener (limit 300). It sums today − 6 through tomorrow (UTC). It drops a doc whose level isn't 3 or 4, doesn't match its id's length, or has no real centre.

## 3.20 `friend_codes/{code}` and `friend_code_limits/{userId}` (server-only; ADR-0036, add-friend epic)

`friend_codes/{code}`: `user_id` (String), `created_at` (Timestamp). The doc id is the stored form: one of 100 first words, one of 100 second words and a 4-character tail (22 characters, no vowels or lookalikes, nasty readings never handed out; `lib/friendCode.ts`), over 2 billion codes. One per user.

`friend_code_limits/{userId}`: `wrong_hour`, `wrong_day`, `resets_day`, each `{ since: Timestamp, count: Int }` and each absent until first used, plus `looked_at` (Timestamp), written by every lookup, hits included, so parallel guesses queue on this doc and can't outrun the limit. A window starts at the first counted action and ends an hour or 24 hours later.

No client reads or writes either (catch-all deny). Callables (`callables/friendCode.ts`), all for `request.auth.uid` and only once `private/account` exists (otherwise `failed-precondition`):

| Callable | Input | Answer |
|---|---|---|
| `getFriendCode` | none | `{ code }`; creates it the first time |
| `resetFriendCode` | none | `{ status: "ok", code }` or `{ status: "limited" }` after 3 in 24 hours. The old code dies in the same commit |
| `lookUpFriendCode` | `{ code }`, text up to 500 characters; the whole shared message works | `found` with `user_id`, `display_name`, `avatar_id`; `self`; `not_found`; or `limited` with `retry` = `hour` (10 wrong) or `day` (30 wrong) |

`not_found` is one answer for a wrong or reset code, text without a code, a block in either direction, an adult entering a 13–17 user's code, and an unknown age band on either side: same reads, and each counts as one wrong try. `found` and `self` never count. While limited, nothing is looked up. The lookup only identifies; the follow goes through §3.5 and its rules. Codes, uids and who looked up whom are never logged. Both are removed on account deletion (§3.18).

## 4) Contract-Level Validation Rules

1. `fart_id`, `author_user_id`, and path IDs must match identity context.
2. `visibility_mode` must be one of PUBLIC/FOLLOWERS/PRIVATE.
3. `flavor_level` range 1..5.
4. `intensity_value` range 0.0..1.0.
5. Voice recording URLs must reference allowed media storage path and validated media constraints.
6. Reaction doc identity enforces one reaction per user per fart.
7. Follow transitions must respect lifecycle and block state constraints.
8. XP and leaderboard writes are server-authoritative (not client-calculated final source).
9. A fart using a non-free `avatar_id` or `sound_id` is accepted only if `user_entitlements` grants the item, the all-access subscription is active (`premium_active` and `premium_expires_at` in the future; active catalog items only), or the batch's `private/location` names the author's unconsumed, unexpired `rewarded_unlocks` token for it. The token is consumed by the write trigger (ADR-0016, ADR-0017, ADR-0028).
10. `public_lat`/`public_lng` must lie inside the `coarse_location_key` cell; a function re-validates from the private location (ADR-0019).
11. `description_text` is rejected above 500 characters (`features/` CREATE-03.1 Step 6). The rules count UTF-16 code units, so an emoji counts 2. The client validates with the same unit (STORY-01-04-01).
12. `visibility_mode == PUBLIC` is accepted only when the author's `users/{uid}/private/account.age_band == AGE_18_PLUS` (ADR-0023 amendment); a missing account doc means no PUBLIC.
13. A fart is rejected within ~60 s of the same author's previous fart; no daily cap (ADR-0033). The batch stamps `users/{uid}/private/log_guard` (§3.1.2).
14. `timestamp_epoch_ms` is rejected more than 10 min ahead of the server clock; there is no past bound in the rules (the app limits backdating to 24 h; offline queues can arrive late).

---

## 5) Firestore Security Rule Intent (Authoritative Behavior)

This section defines required behavior; exact rule code lives in implementation.

### 5.1 Authentication baseline

- All write operations require authenticated user context; anonymous Firebase sessions count as authenticated (ADR-0018). App Check is enforced on every client request.
- Reads of non-public user-specific data require authenticated user context and eligibility checks.

### 5.2 Fart visibility access

`canReadFart(requester, fart)` behavior:

1. If `fart.visibility_mode == PUBLIC`: allow read (subject to moderation removal flags and suspension policies).
2. If `fart.visibility_mode == FOLLOWERS`: allow only if an APPROVED follow relation exists from requester -> author and no block relation either direction.
3. If `fart.visibility_mode == PRIVATE`: allow only author.

**Writing PUBLIC:** only authors in the 18+ band (from `users/{uid}/private/account`) may create a PUBLIC fart or switch one to PUBLIC (ADR-0023 amendment, 2026-11-23).

**Queries (implemented in STORY-01-01-04):** rules can only authorize a query from its constraints, so list reads are allowed for exactly three shapes: `visibility_mode == PUBLIC && is_hidden == false && is_removed == false` (the map, plus the geohash range of EPIC-01-03), `visibility_mode == FOLLOWERS && is_hidden == false && is_removed == false` with the author pinned (`author_user_id == X`) when the caller is an APPROVED follower of X and neither blocked the other (a profile's "farts by author", `other-profiles` decision 18; the query `author_user_id == X, visibility_mode in [PUBLIC, FOLLOWERS], is_hidden == false, is_removed == false, order by timestamp_epoch_ms desc` is accepted for an approved follower and rejected for anyone else, and is served by the author + hidden + removed + visibility + time index; two single-mode queries also work), and `author_user_id == auth.uid` (own profile; the Profile history orders it `timestamp_epoch_ms desc, __name__ desc` with `is_removed == false`, `my-profile` decision 20). Hidden or removed farts are visible to their author only. Friends-map and followed-Feed lists read the owner-only `users/{uid}/friend_farts` copies that a function keeps (`follow-graph` decision 11); a single FOLLOWERS fart read uses the per-doc rule above. PUBLIC reads are not block-filtered by rules; the client hides blocked authors.

### 5.3 Follow and block constraints

- User can create a follow only as self (`from_user_id == auth.uid`), never to themselves (ADR-0034).
- Target 18+: the follow is created APPROVED. Target 13–17: only a 13–17 requester may create it, and only as PENDING; an 18+ requester is denied.
- No new follow or request while a block exists in either direction, or while one already exists for the pair (the doc id is the pair). The target profile and both age bands must exist (fail closed).
- Only the target approves (PENDING → APPROVED, server-time `resolved_at`) a request (`to_user_id == auth.uid`), never across a block. A decline is the target's `follow_declines` marker (§3.5a).
- A new block deletes follows, requests and decline markers in both directions (`onBlockCreated`); unblocking restores nothing.
- Either side may delete the doc (unfollow, cancel, remove follower). Counts are server-written.
- Block relations can only be created/deleted by blocker identity.
- If block exists either direction, follower-only access denied regardless of previous approval state.

### 5.4 Comments/reactions constraints

- Reactions/comments require read eligibility for target fart.
- Comment author identity must equal auth uid.
- Soft-delete actions allowed for comment author or fart author, not arbitrary users.

### 5.5 User profile and following-list privacy

- `users/{userId}` (public profile fields only) is readable by any signed-in user; `users/{userId}/private/account` (age band, providers, anonymity, suspension) only by its owner (ADR-0025).
- `users/{userId}/private/notification_prefs` (push switches) is readable and writable by its owner only (§3.1.4); the server enforces the choice.
- `user_stats/{userId}` (activity counters) is readable by its owner only and written by functions only (§3.1a, Proposed ADR-0027).
- `public_stats/{userId}` is readable by any signed-in user and written by functions only (§3.1b); it counts PRIVATE farts too (owner decision 2026-12-17).
- `follow_gates/{userId}`: single-doc `get` only, by a signed-in viewer who isn't the target, with no block either way, and only when `mode == OPEN` or the viewer is 13-17; no list, no client write (§3.5c).
- Following list identities readable only when owner opted in (`is_following_list_public == true`) or by owner.
- Follower count may remain public.

### 5.6 Moderation and report isolation

- Report creation allowed for authenticated users.
- Report read/update restricted to moderation/admin path only.

---

### 5.7 Entitlements, unlocks and catalog

- `user_entitlements` and `rewarded_unlocks` are written by Cloud Functions only; the owner may read their own documents.
- `cosmetic_items` and `cosmetic_packs` are readable by authenticated users and written by backend/admin only.
- Fart writes that use non-free items are validated by rules (entitlement read) and finalized by the write trigger (token consumption).

### 5.8 Private location

- `farts/{fartId}/private/location` is readable by the fart author only. The author creates it once, in the batch that creates the fart; a fart without it is denied. It has no update and no client delete. This narrows ADR-0019 §2 and doesn't reverse it.

### 5.9 Devices and hidden content

- `users/{userId}/devices/*` is owner-only.
- Farts with `is_hidden == true` are excluded from public reads except for the author and moderation paths.

### 5.10 Official markers and regional counts

- `is_official` is server-only: client creates and updates that carry it are denied, and client creates under an `official_*` doc id are denied. Nobody can write as `fart_map_official`, since `author_user_id` must equal the caller's uid.
- `region_counts/*` is readable by any signed-in user (anonymous included) and writable by no client.

## 6) Data Projection Rules (Privacy)

1. Public-facing reads must not include precise coordinates where not required.
2. Public/share surfaces use `coarse_location_key` and derived display values.
3. Private exact coordinates live only in `farts/{fartId}/private/location` (ADR-0019); public documents never carry them. The one exception is an official landmark marker (§3.2), whose public point is a public place chosen by the owner, never a person's position.
4. Analytics or notification payloads must not include precise coordinates.

---

## 7) Sync Contract Coupling Rules

1. Client DTOs in `firebaseData` map these documents 1:1; every field round-trips (ADR-0022: there is no separate local model).
2. Pending-write state comes from snapshot metadata (`hasPendingWrites`) and is never persisted as a document field.
3. Server timestamps are authoritative for conflict ordering where applicable.
4. Deleted/removed states must converge across local and remote with explicit reason semantics.

---

## 8) Versioning and Evolution Rules

1. Additive field evolution preferred.
2. Breaking contract changes require migration plan + ADR if cross-feature impact exists.
3. New enum values require forward-compatible parser behavior.
4. Rule-intent changes (access behavior changes) require explicit planning update and potential user approval depending on privacy/scope impact.

---

## 9) Test Contract for Remote Data Layer

Minimum required validation suite:

1. Visibility read rule tests for PUBLIC/FOLLOWERS/PRIVATE.
2. Follow model (ADR-0034: open for 18+, teen-to-teen requests, adult → teen denied, silent decline and retry) and block precedence rule tests.
3. Comment/reaction authorization tests against hidden content.
4. Following-list privacy tests (ADR-0012 behavior).
5. Progression integrity tests (client cannot directly write protected ranking outcomes).
6. Report isolation tests (reporter cannot read others' reports).
7. Projection tests ensuring precise location not leaked in public read models.
8. Entitlement tests: a non-free cosmetic without entitlement or token is rejected; a token is single use.
9. Private-location tests: non-authors cannot read `farts/{fartId}/private/location`; a fart without it in the creating batch is denied; it can't be created later or updated.
10. Anonymous-session tests: anonymous uid can create and react; linking preserves ownership.
11. Official-marker and region-count tests: clients can't set `is_official` or write `region_counts`; signed-out users can't read `region_counts`.
12. Log throttle and time tests: a fart without the guard stamp, or within 60 s of the last one, or more than 10 min in the future is denied; clients can't set `hidden_reason`, file a system report or write `app_config`.
13. Notification choices: only the owner reads or writes `notification_prefs`, with booleans only; a switched-off push is never sent and never counts towards a batch.
14. Friend codes: no client reads or writes `friend_codes` or `friend_code_limits`; only the owner reads `private/friend_code`; every `not_found` case answers and counts alike; parallel guesses can't pass the limit.

---

## 10) Explicit Non-Goals

This document does not define:

- local cache configuration and write pattern (`LocalData.md`),
- SDK initialization and environment wiring (`Backend.md`),
- analytics taxonomy (`Observability.md`).

---

*This is the remote data and access-control contract. Any backend implementation that diverges from this document without approved update is out of spec.*
