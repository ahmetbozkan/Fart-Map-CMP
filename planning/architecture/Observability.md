# Observability: Fart Map

> **Planning spine position:** authoritative error, logging, analytics, and operational telemetry contract.
> Upstream: `architecture/Architecture.md`, `architecture/Security.md`, ADR-0004.
> Downstream: error models, logging adapters, analytics emission points, alerting dashboards.
> This document defines how failures and key behaviors are observed. It does not define product KPIs (see `product/Metrics.md`).

---

## 1) Purpose

This document ensures the system is debuggable and safe in production by making failures explicit and observable.

Primary goals:

- no swallowed errors,
- typed failure propagation,
- privacy-safe telemetry,
- actionable operational signals for sync/auth/data issues.

---

## 2) Core Observability Principles

1. Every recoverable failure becomes typed app state or typed result.
2. Every important failure emits structured telemetry.
3. No sensitive payload leakage in logs/events.
4. Observability channels are separated by purpose.

---

## 3) Required Channels

1. **Application logs** (debug/diagnostic, structured, redacted).
2. **Error events** (operational failures with category and context) and **crash reports** via Firebase Crashlytics (ADR-0015), with custom keys limited to feature, operation and error category.
3. **Product analytics events** (behavioral signals, privacy-filtered).
4. **Security-sensitive audit events** (restricted access, stronger retention controls). *Phase 1 sizing for a solo owner: emit these as structured Cloud Functions logs with an `audit=true` label; a separate store with its own retention is deferred until there is an ops team or a compliance requirement.*

Do not merge these into one unstructured stream.

**Consent (channels 2 and 3 on the device, PRIV-03):** Crashlytics and Analytics collection is **off by default** in both flavors (Android manifest, iOS Info.plist, and `FirebaseTelemetry.configure()` as the first startup call). `TelemetryConsentGate` (`core/data/consent`) applies `telemetry_consent` (LocalData §5) through the `TelemetryCollection` contract: on only for GRANTED and only in `prod` builds (`dev` stays off, ADR-0015). UNDECIDED and DENIED also delete unsent crash reports. A read error keeps collection off without deleting. No analytics event records the choice itself; the gate's `apply_consent` log stays DEBUG, so it never reaches Crashlytics. While collection is off, `ConsentedLogSink` drops log records before Crashlytics sees them: it would keep them on the device and send them after a later "yes". Known gap, accepted (fails closed): collection comes back on only after Koin starts and DataStore is first read. A crash in that startup window is cached and sent on the next launch if consent still holds; otherwise it is deleted.

---

## 4) Error Modeling Contract

### Typed error model

Use shared typed errors (for example sealed error hierarchy) with stable categories such as:

- `NetworkUnavailable`,
- `Timeout`,
- `PermissionDenied`,
- `ValidationFailed`,
- `Conflict`,
- `AuthExpired`,
- `StoreUnavailable` (nothing can be bought here: no store in this build, purchases switched off, product not on sale),
- `Unknown`.

Repositories and use cases return typed outcomes (`AppResult<T>`, `core/observability`), not raw exception propagation.

### ViewModel contract

- ViewModel state includes explicit error states where needed.
- One-time error effects (snackbar/toast/navigation) use event channels.
- `printStackTrace()` and silent catches are prohibited.

---

## 5) Logging Contract

### Structured fields (minimum)

- `event_name`,
- `severity`,
- `feature`,
- `operation`,
- `error_category` (if failure),
- `correlation_id` or operation id,
- `timestamp`.

### Forbidden log data

- secrets/tokens/credentials,
- precise coordinates,
- raw private UGC text by default,
- raw audio URLs with sensitive query params,
- payment receipt payloads,
- moderation reporter identity in general logs.

Redaction happens at source before emission.

---

## 6) Analytics Event Rules

1. Analytics captures behavioral milestones, not sensitive payload content.
2. Use stable event naming and parameter schema owned centrally in `core/observability`.
3. Never use analytics as authority for permissions, entitlements, or ranking.
4. Location analytics use coarse bins/keys only.

---

## 7) Sync and Auth Telemetry Requirements

### Write telemetry (required; ADR-0022)

- pending write acknowledged: time-to-ack bucket and whether it was queued offline,
- pending write rejected: operation and sanitized error category (from `PendingWriteMonitor`),
- count of writes still pending at app background (bucketed).

### Monetization and notification telemetry (required, Phase 1)

- purchase flow: offering shown, purchase started, purchase succeeded/failed/cancelled (category only, no receipt payloads),
- rewarded ad: sheet shown, ad requested, ad completed, unlock token issued/consumed/expired, daily cap reached,
- entitlement mirror lag (webhook to Firestore) bucketed,
- push: token registered/refreshed/removed, notification sent (server), notification opened (deep link resolved).

### Auth telemetry (required)

- sign-in start/success/failure (category only),
- token/session expiration transitions,
- sign-out transitions and cache-clear trigger outcomes.

---

## 8) Severity and Escalation Guidelines

- `DEBUG`: local diagnostics only, disabled or sampled in production.
- `INFO`: expected lifecycle milestones.
- `WARN`: recoverable anomalies needing attention.
- `ERROR`: operation failure affecting user flow or data correctness.
- `CRITICAL`: security/privacy risk or data-loss risk; immediate escalation.

Critical-class events require explicit escalation path per execution guardrails.

---

## 9) Testing Contract

Minimum observability tests:

1. caught exception maps to typed error state/event,
2. repository failure emits structured error event with sanitized fields,
3. forbidden-sensitive fields are redacted/absent,
4. sync terminal failures emit required telemetry,
5. auth-expired path emits session transition event and user-visible state.

---

## 10) Anti-Patterns (Forbidden)

- `printStackTrace()` as primary error handling.
- Empty catch blocks.
- Logging raw exceptions without context classification.
- Logging sensitive content for convenience debugging.
- Analytics event sprawl with inconsistent naming.

---

## 11) Phase 1 Analytics Event Taxonomy

The minimum event set that makes `Metrics.md` §4–§8 measurable in Phase 1. Names are stable; parameters carry ids and categories only, never free text, precise coordinates or tokens. Owned by `core/observability`.

| Event | When | Parameters | Metric served |
|---|---|---|---|
| `app_open` | cold/warm start | `session_kind` (anonymous/linked), `is_first_open` | Activation funnel |
| `onboarding_completed` | first-launch flow finished | `duration_bucket` | Activation |
| `map_viewed` | Map tab shown, after its first result | `marker_count_bucket` (`0`/`1_9`/`10_49`/`50_plus`, markers in view), `filter` (mine/followers/everyone) | L1/L3 health |
| `log_started` | Log sheet opened | `entry` (`fab` / `map_empty` / `feed_empty` / `rejected`: "Open" on a refused log's snackbar / `profile_empty`: "Log your first" on Profile's empty history / `store`: "Log with it" in the Store) | L1 |
| `log_abandoned` | Log sheet closed without a hand-off (swipe down or back; the draft is kept silently) | `step_reached` (`location`: no point yet / `details`: a point is resolved / `failed`: the last submit failed) | L1 leak rate |
| `log_throttled` | The 60 s throttle countdown showed on the log sheet (ADR-0033); once per open | none | L1 friction |
| `story_blocked` | The story's banned-term check blocked "Let It Rip" (log-fart decision 10); once per open | none (never the term or the text) | Safety |
| `marker_appeared` | The new fart's marker dropped onto the map after a hand-off (log-fart chunk 5); not sent when it didn't show within 5 s | `delay_bucket` (`lt_1s` / `1_3s` / `3_10s` / `gt_10s`), `offline` | L1 feedback |
| `log_submitted` | submit tapped | `visibility`, `has_description`, `has_sound`, `avatar_is_free`, `offline` | Activation, L1 |
| `marker_opened` | marker tapped / detail sheet opened (the same tap once the sheet exists, EPIC-01-05; tracked once) | `is_own`, `source` (map/feed/push/link/carousel; `feed` = a row of the Feed tab; `link` = a `fartmap://` URL that isn't a push; `carousel` = a nearby carousel card on the map; `logged_card` = "View" on the logged confirmation card; `profile` = a row of "My farts" on Profile; `user_profile` = a row of "Their farts" on someone's profile) | L2/L3 |
| `reaction_given` / `reaction_removed` | reaction tapped (a replace counts as given) | `type` (lowercase), `is_own_fart` | First social touch, L2 |
| `fart_expanded` | the fart sheet reached full height (the fart detail; once per open fart) | `is_own`, `is_official` | L2 engagement depth |
| `sound_played` | a fart's sound played: on open (`auto`) or from ▶ (`button`) | `trigger` (auto/button), `is_paid` | Sound showcase → monetization funnel |
| `reaction_received` | server-side, on fan-out: a structured Cloud Logging entry (`type`, `devices`, `delivered`; no user id, so no Analytics consent bypass) | `type` | L2 reciprocity |
| `fart_deleted` | delete confirmed by the user (intent: the write isn't awaited, so a rare server rejection is still counted) | `age_bucket` (`13_17` / `18_plus`) | Trust |
| `report_submitted` / `block_applied` | report submitted (intent: the write isn't awaited) / block confirmed | `target_type` (`fart`/`user`); `report_submitted` also `reason_code` (the lowercase DataContracts §3.12 code). Never the reporter, the target id or who blocked whom | Counter-metrics (§8) |
| `account_link_prompted` / `account_linked` | nudge shown / link success (`account_linked` from the logged card's link question, the unlock sheet and paywall after a guest's purchase, and Settings; the Profile card joins in EPIC-01-11) | `provider` (`google`) | Identity, retention |
| `notification_permission_prompted` / `notification_permission_result` | in-context prompt; the result also after "Turn on" in Settings, when the phone still asks | `granted` (false also for "Not now") | Notification trust |
| `location_permission_result` | a foreground location request ("center on me") ended with a decision; not sent when already granted, already blocked, or undecided | `result` (granted/denied/blocked) | Location trust, map activation |
| `notification_opened` | a tapped push opened into the app (any outcome; plain links don't count) | `type` (`reaction`/`new_follower`/`follow_request`/`follow_accepted`/`unknown`) | Retention via social trigger |
| `follow_created` / `follow_request_resolved` / `unfollowed` / `follower_removed` | a follow the server accepted / a pending request approved, declined or cancelled / an unfollow / a follower removed (follow-graph decision 12) | `follow_created`: `path` (`open`/`request`); `follow_request_resolved`: `result` (`approved`/`declined`/`cancelled`); the others none. Never a uid | Social graph growth |
| `profile_viewed` | someone else's profile opened (other-profiles decision 14) | `source` (`map_sheet`/`push`/`list`/`feed`). Never a uid | Social discovery |
| `feed_segment_viewed` | a Feed segment shown with its first page loaded (on first view, on a switch, after a refresh on first view; feed decision 12) | `segment` (`nearby`/`following`), `widened` (Nearby looked past the 3×3 cells) | Feed engagement |
| `look_viewed` / `look_tapped` | "Get this look" opened from someone's avatar / one of its buttons (other-profiles screen decision 11) | `look_tapped`: `target` (`wear`/`store`); `look_viewed` none. Never the item or a uid | Monetization funnel |
| `following_list_visibility_changed` | the owner turned "Show who I follow" on or off (ADR-0012, other-profiles decision 10) | `on` (bool). Never a uid | Privacy settings use |
| `cosmetic_picker_opened` | "All ›" opened the avatar or sound picker sheet on the log sheet | `type` (`avatar`/`sound`) | Monetization funnel |
| `cosmetic_sheet_shown` | the unlock sheet shown for a locked item or pack (once per open; not sent when the target is already usable) | `item_type` (avatar/sound/pack), `options` (what it could offer: `buy_ad` / `buy` / `ad` when the store gave no price / `none`, e.g. offline). Sent once the price is known, or when the sheet closes before that | Monetization funnel |
| `purchase_started` / `purchase_completed` / `purchase_failed` | the store sheet was asked for / the store confirmed the payment / it ended without one (sent by `DefaultCosmeticStore`) | `item_type` (`avatar`/`sound`/`pack`/`subscription`); `plan` (`monthly`/`annual`), subscriptions only; `result_category`: `completed`, or for `purchase_failed` `cancelled`/`payment_pending`/`already_owned`/an error category (§4). Never a product id, price or receipt | Conversion |
| `rewarded_ad_requested` / `rewarded_ad_completed` / `rewarded_ad_failed` / `rewarded_unlock_consumed` | an ad was asked for / watched to the end / it ended without a reward (sent by `DefaultRewardedAds`) / a fart that spends a token was handed off (log sheet) | `item_type` (`avatar`/`sound`); `rewarded_ad_failed` adds `result_category`: `cap_reached` (no ad was asked for), `dismissed`, `no_ad`, `not_allowed` (consent), or an error category (§4) | Ad funnel, cap monitoring |
| `write_rejected` | `PendingWriteMonitor` sees a server rejection | `operation`, `error_category` | Correctness |
| `share_card_previewed` / `share_created` / `share_image_saved` | the share preview opened / the OS share sheet reported a target (iOS: completed; Android: the app picked) / the card saved to the gallery (share-fart decision 13) | `surface` (`detail`/`post_log`); `share_created` adds `target` (`instagram`/`tiktok`/`snapchat`/`whatsapp`/`messages`/`other`, a bucket, never a package or activity id) | Virality (ADR-0023) |
| `share_link_opened` | landing page or app link opened | `surface` | Post-launch: waits for the landing page (ADR-0035) |
| `profile_edited` | An Edit profile save the server accepted, one per changed field (edit-profile decision 8) | `field` (`name` / `avatar`); never the name | Identity investment |
| `collection_viewed` / `collection_tapped` | Profile's Collection card shown (once per visit) / tapped (my-profile screen decision 15) | `collection_viewed`: none; `collection_tapped`: `target` (`store` = Store › or Browse, `locked_item` = a locked tile, which opens the unlock sheet) | Monetization funnel |
| `streak_extended` | the server-kept streak rose while the app was open (fired once by the shell; never on app start) | `length_bucket` (`2` / `3_6` / `7_13` / `14_29` / `30_plus`) | Retention habit |
| `wardrobe_opened` / `starter_offer_shown` / `starter_offer_result` | the Store opened / the one-time starter pack sheet shown after the first log / how it ended (store decision 6) | `starter_offer_result`: `result_category` (`bought`, also when closed after paying but before it unlocked / `dismissed`; a failed try is a `purchase_failed`); the others none | Conversion (ADR-0024) |
| `paywall_shown` / `paywall_dismissed` | the all-access paywall opened from a tap (once per open) / closed without subscribing (store decision 4) | `source` (`store`/`unlock_sheet`; `profile`/`settings` only if all-access ends while the status page opened from the own badge or from Settings is up) | Subscription funnel (ADR-0028) |
| `cosmetic_used` | "Wear it" or "Log with it" tapped in the Store, on the unlock sheet or on the bought starter pack (store decision 3) | `item_type` (`avatar`/`sound`), `action` (`wear`/`log`). Never the item | Monetization funnel |
| `purchases_restored` | a restore ended; the user always asked for it | `source` (`paywall`/`unlock_sheet`/`settings`), `result_category` (`completed` or an error category, §4) | Purchase trust |

Funnel transitions in `Metrics.md` §7 are derived from these events; no additional events are added without updating this table.

## 12) Review Checklist

- [ ] All failure paths map to typed outcomes.
- [ ] Structured telemetry emitted for operationally important failures.
- [ ] Sensitive data redaction rules are enforced.
- [ ] Sync/auth telemetry requirements are implemented.
- [ ] No swallowed errors remain in state flow paths.

---

*This is the observability contract. If failures are not typed and visible, the implementation is incomplete.*
