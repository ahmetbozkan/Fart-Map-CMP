import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { getRemoteConfig } from "firebase-admin/remote-config";
import { onCall, onRequest } from "firebase-functions/v2/https";
import { onDocumentCreated, onDocumentDeleted, onDocumentUpdated, onDocumentWritten } from "firebase-functions/v2/firestore";
import { defineSecret } from "firebase-functions/params";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { deleteUserData, handleDeleteAccount, scheduleSweep } from "./callables/deleteAccount";
import { handleGetFriendCode, handleLookUpFriendCode, handleResetFriendCode } from "./callables/friendCode";
import { handleSyncAccountProviders, syncAccountProviders as writeAccountProviders } from "./callables/syncAccountProviders";
import type { FollowMessage, PushSender } from "./lib/push";
import { DAILY_CAP_KEY, dailyCapReader } from "./lib/dailyCap";
import { errorCode } from "./lib/errors";
import { logError } from "./lib/log";
import { DEFAULT_DAILY_CAP } from "./lib/rewardedAds";
import { REGION } from "./region";
import { handleAccountDeletionExpired } from "./triggers/accountDeletionExpired";
import { handleBlockCreated } from "./triggers/blockCreated";
import { handleDeviceWritten } from "./triggers/deviceWritten";
import { handleFartBannedTerm } from "./triggers/fartBannedTerm";
import { handleProfileName } from "./triggers/profileName";
import { handleFartCreated } from "./triggers/fartCreated";
import { handleFartRemoved } from "./triggers/fartRemoved";
import { handleSweepFollowDeclines } from "./triggers/followDeclineSweep";
import { handleFollowPush } from "./triggers/followPush";
import { handleFollowWritten } from "./triggers/followWritten";
import { handleFartWrittenFriends, handleFollowWrittenFriends } from "./triggers/friendFarts";
import { handleReactionCreated } from "./triggers/reactionPush";
import { handleReactionWritten } from "./triggers/reactionWritten";
import { handlePruneRegionCounts } from "./triggers/regionCountPrune";
import { handleRegionCountWritten } from "./triggers/regionCountWritten";
import { handleFollowGate } from "./triggers/followGate";
import { handleUserStatsWritten } from "./triggers/publicStats";
import { handleReportCreated } from "./triggers/reportCreated";
import { handleRevenueCatCustomerDeletion } from "./triggers/revenueCatCustomerDeletion";
import { googleVerifierKeys, handleRewardCallback } from "./webhooks/admobRewardCallback";
import { handleRevenueCatWebhook, revenueCatCustomerDeleter, revenueCatSubscriberFetcher } from "./webhooks/revenueCatWebhook";

initializeApp();

/** Smoke function: proves deploy and routing. */
export const health = onRequest({ region: REGION }, (_req, res) => {
  res.json({ status: "ok", service: "fartmap-functions" });
});

/**
 * Re-validates a new fart's public projection against its private location (ADR-0019 §4, triggers/fartCreated.ts)
 * and counts it for the author (`user_stats`, STORY-01-07-04; the event time decides the active day).
 * `retry: true` so a transient failure is retried; `runOnce` keeps redeliveries idempotent.
 */
export const onFartCreated = onDocumentCreated(
  { document: "farts/{fartId}", region: REGION, retry: true },
  async (event) => {
    const eventTimeMs = Date.parse(event.time);
    await handleFartCreated(getFirestore(), event.id, event.params.fartId, Number.isNaN(eventTimeMs) ? Date.now() : eventTimeMs);
  },
);

/**
 * Deletes a removed fart's owner-only precise location (ADR-0019, triggers/fartRemoved.ts). `retry: true` so a
 * transient failure is retried; the handler ignores updates that don't flip `is_removed`.
 */
export const onFartRemoved = onDocumentUpdated(
  { document: "farts/{fartId}", region: REGION, retry: true },
  async (event) => {
    await handleFartRemoved(
      getFirestore(),
      event.id,
      event.params.fartId,
      event.data?.before.data(),
      event.data?.after.data(),
    );
  },
);

/**
 * Keeps `region_counts` (per-day counts of public farts per geohash-3/4 cell) in step with every fart write, for the
 * zoomed-out map (ADR-0023, explore-map decision 13; triggers/regionCountWritten.ts). `retry: true` with `runOnce`
 * keyed on the event; the event time decides the day window.
 */
export const onFartWrittenRegionCount = onDocumentWritten(
  { document: "farts/{fartId}", region: REGION, retry: true },
  async (event) => {
    const eventTimeMs = Date.parse(event.time);
    await handleRegionCountWritten(
      getFirestore(),
      event.id,
      event.params.fartId,
      event.data?.before.data(),
      event.data?.after.data(),
      Number.isNaN(eventTimeMs) ? Date.now() : eventTimeMs,
    );
  },
);

/** Drops `region_counts` days older than the 7-day window, daily (triggers/regionCountPrune.ts). Idempotent. */
export const pruneRegionCounts = onSchedule(
  { schedule: "0 3 * * *", timeZone: "UTC", region: REGION },
  async () => {
    await handlePruneRegionCounts(getFirestore(), Date.now());
  },
);

/**
 * Keeps a fart's `reaction_count` / `reaction_breakdown` equal to its reaction docs (SOCIAL-01, triggers/reactionWritten.ts).
 * `retry: true` with `runOnce` keyed on the event, so a redelivery never applies a delta twice.
 */
export const onReactionWritten = onDocumentWritten(
  { document: "farts/{fartId}/reactions/{userId}", region: REGION, retry: true },
  async (event) => {
    await handleReactionWritten(
      getFirestore(),
      event.id,
      event.params.fartId,
      event.params.userId,
      event.data?.before.data(),
      event.data?.after.data(),
    );
  },
);

/**
 * Hides a fart whose story contains a banned term and files a system moderation report (log-fart decision 19,
 * triggers/fartBannedTerm.ts). Runs on create and when `description_text` changes; the list is `app_config/banned_terms`
 * (bundled copy as fallback). `retry: true` with `runOnce` keyed on the event; the report is created only if absent.
 */
export const onFartBannedTerm = onDocumentWritten(
  { document: "farts/{fartId}", region: REGION, retry: true },
  async (event) => {
    await handleFartBannedTerm(
      getFirestore(),
      event.id,
      event.params.fartId,
      event.data?.before.data(),
      event.data?.after.data(),
    );
  },
);

/**
 * Swaps a display name holding a banned term for a generated one and leaves the owner a one-time notice (my-profile
 * edit-profile decision 7, triggers/profileName.ts). Runs on create and when `display_name` changes. `retry: true`
 * with `runOnce` keyed on the event.
 */
export const onProfileNameWritten = onDocumentWritten(
  { document: "users/{uid}", region: REGION, retry: true },
  async (event) => {
    await handleProfileName(
      getFirestore(),
      event.id,
      event.params.uid,
      event.data?.before.data(),
      event.data?.after.data(),
    );
  },
);

/**
 * Counts a fart report and hides the fart at three distinct reporters (MOD-02 baseline, triggers/reportCreated.ts).
 * `retry: true` with `runOnce` keyed on the event, so a redelivery never counts a report twice.
 */
export const onReportCreated = onDocumentCreated(
  { document: "moderation_reports/{reportId}", region: REGION, retry: true },
  async (event) => {
    await handleReportCreated(getFirestore(), event.id, event.data?.data());
  },
);

/** FCM adapter for the reaction push: one result per token, in token order. */
const sendReactionPush: PushSender = async (message) =>
  (await getMessaging().sendEachForMulticast(message)).responses
    .map((response) => ({ success: response.success, errorCode: response.error?.code }));

/**
 * Pushes a new reaction to the fart author's devices (NOTIF-01 minimal, triggers/reactionPush.ts). `retry: true` with
 * `runOnce` per fart and reactor; a delivery older than a day is dropped. Batched per fart: the first buzzes, later
 * ones within 1 h quietly update it with "+N more" (fart-detail decisions 13–14).
 */
// maxInstances caps spend until App Check enforcement lands (STORY-01-02-05, Security.md §6).
export const onReactionCreated = onDocumentCreated(
  { document: "farts/{fartId}/reactions/{userId}", region: REGION, retry: true, maxInstances: 10 },
  async (event) => {
    const eventTimeMs = Date.parse(event.time);
    const now = Date.now();
    await handleReactionCreated(
      getFirestore(),
      sendReactionPush,
      event.params.fartId,
      event.params.userId,
      event.data?.data(),
      Number.isNaN(eventTimeMs) ? now : eventTimeMs,
      now,
    );
  },
);

/**
 * One device doc per FCM token (newest wins, any uid) and at most 10 per user (triggers/deviceWritten.ts).
 * `retry: true` with `runOnce` keyed on the event.
 */
// maxInstances caps spend until App Check enforcement lands (STORY-01-02-05, Security.md §6).
export const onDeviceWritten = onDocumentWritten(
  { document: "users/{userId}/devices/{deviceId}", region: REGION, retry: true, maxInstances: 10 },
  async (event) => {
    await handleDeviceWritten(
      getFirestore(),
      event.id,
      event.params.userId,
      event.params.deviceId,
      event.data?.after.data(),
    );
  },
);

/** Re-derives the caller's server-managed account fields after account linking (callables/syncAccountProviders.ts). */
// maxInstances caps spend until App Check enforcement lands (STORY-01-02-05, Security.md §6).
export const syncAccountProviders = onCall({ region: REGION, maxInstances: 10 }, (request) =>
  handleSyncAccountProviders(
    {
      lookupProviders: async (uid) => (await getAuth().getUser(uid)).providerData.map((p) => p.providerId),
      writeAccount: (uid, providerIds) => writeAccountProviders(getFirestore(), uid, providerIds),
    },
    request.auth,
  ),
);

/**
 * Deletes the caller's data and Auth user, then schedules the sweep (callables/deleteAccount.ts, STORY-01-07-03).
 * maxInstances caps spend until App Check enforcement lands (STORY-01-02-05); 300 s covers users with many farts
 * (the client waits 330 s).
 */
export const deleteAccount = onCall({ region: REGION, maxInstances: 10, timeoutSeconds: 300 }, (request) =>
  handleDeleteAccount(
    {
      deleteData: (uid) => deleteUserData(getFirestore(), uid),
      deleteAuthUser: (uid) => getAuth().deleteUser(uid),
      scheduleSweep: (uid) => scheduleSweep(getFirestore(), uid),
    },
    request.auth,
  ),
);

/**
 * Friend codes (callables/friendCode.ts, add-friend decisions 5–12, ADR-0036). maxInstances caps spend and guessing
 * speed until App Check enforcement lands (STORY-01-02-05).
 */
export const getFriendCode = onCall({ region: REGION, maxInstances: 10 }, (request) =>
  handleGetFriendCode({ db: getFirestore() }, request.auth),
);

export const resetFriendCode = onCall({ region: REGION, maxInstances: 10 }, (request) =>
  handleResetFriendCode({ db: getFirestore() }, request.auth),
);

export const lookUpFriendCode = onCall({ region: REGION, maxInstances: 10 }, (request) =>
  handleLookUpFriendCode({ db: getFirestore() }, request.auth, request.data),
);

/**
 * Second data pass for a deleted account once Firestore TTL removes its `account_deletions` marker
 * (triggers/accountDeletionExpired.ts). `retry: true`; `runOnce` keeps redeliveries idempotent.
 */
export const onAccountDeletionExpired = onDocumentDeleted(
  { document: "account_deletions/{uid}", region: REGION, retry: true },
  async (event) => {
    await handleAccountDeletionExpired(getFirestore(), event.id, event.params.uid);
  },
);

/**
 * Keeps `follower_count` / `following_count` equal to the active (APPROVED) follows (follow-graph decision 8,
 * triggers/followWritten.ts). `retry: true` with `runOnce` keyed on the event, so a redelivery never counts twice.
 */
export const onFollowWritten = onDocumentWritten(
  { document: "follow_relationships/{relId}", region: REGION, retry: true },
  async (event) => {
    await handleFollowWritten(getFirestore(), event.id, event.data?.before.data(), event.data?.after.data());
  },
);

/**
 * A block deletes follows and requests in both directions (follow-graph decision 4, ADR-0034;
 * triggers/blockCreated.ts). `retry: true` with `runOnce` keyed on the event.
 */
export const onBlockCreated = onDocumentCreated(
  { document: "blocks/{blockId}", region: REGION, retry: true },
  async (event) => {
    await handleBlockCreated(getFirestore(), event.id, event.data?.data());
  },
);

/**
 * Hourly: a silent decline 7 days old is cleared with its still-pending request, so the requester may ask again
 * (follow-graph decision 3, triggers/followDeclineSweep.ts). Idempotent.
 */
export const sweepFollowDeclines = onSchedule(
  { schedule: "every 60 minutes", region: REGION },
  async () => {
    await handleSweepFollowDeclines(getFirestore(), Date.now());
  },
);

/**
 * Keeps every follower's copy of a fart in `users/{uid}/friend_farts` in step with it: written for PUBLIC/FOLLOWERS,
 * deleted when removed, hidden or PRIVATE (follow-graph decision 11, triggers/friendFarts.ts). `retry: true` with
 * `runOnce` keyed on the event; writes that change no copied field do nothing.
 */
export const onFartWrittenFriends = onDocumentWritten(
  // maxInstances caps the write burst of many fan-outs at once; events queue and retry meanwhile.
  { document: "farts/{fartId}", region: REGION, retry: true, timeoutSeconds: 300, maxInstances: 20 },
  async (event) => {
    await handleFartWrittenFriends(
      getFirestore(), event.id, event.params.fartId, event.data?.before.data(), event.data?.after.data(),
    );
  },
);

/**
 * A new follow copies the author's newest farts into the follower's Friends list; an ended one removes them
 * (triggers/friendFarts.ts). `retry: true` with `runOnce` keyed on the event.
 */
export const onFollowWrittenFriends = onDocumentWritten(
  { document: "follow_relationships/{relId}", region: REGION, retry: true, timeoutSeconds: 300, maxInstances: 20 },
  async (event) => {
    await handleFollowWrittenFriends(getFirestore(), event.id, event.data?.before.data(), event.data?.after.data());
  },
);

/** FCM adapter for the follow pushes: one result per token, in token order. */
const sendFollowPush: PushSender<FollowMessage> = async (message) =>
  (await getMessaging().sendEachForMulticast(message)).responses
    .map((response) => ({ success: response.success, errorCode: response.error?.code }));

/**
 * New follower, follow request and request accepted pushes (follow-graph decision 5, triggers/followPush.ts).
 * `retry: true` with `runOnce` per type, recipient, actor and day; new-follower pushes are batched per hour.
 */
// maxInstances caps spend until App Check enforcement lands (STORY-01-02-05, Security.md §6).
export const onFollowPush = onDocumentWritten(
  { document: "follow_relationships/{relId}", region: REGION, retry: true, maxInstances: 10 },
  async (event) => {
    const eventTimeMs = Date.parse(event.time);
    const now = Date.now();
    await handleFollowPush(
      getFirestore(),
      sendFollowPush,
      event.data?.before.data(),
      event.data?.after.data(),
      Number.isNaN(eventTimeMs) ? now : eventTimeMs,
      now,
    );
  },
);

/**
 * Mirrors `user_stats/{uid}` into the public `public_stats/{uid}` and deletes the copy with it (other-profiles decision
 * 16, triggers/publicStats.ts). `retry: true` with `runOnce` keyed on the event; a write that changes no copied field
 * does nothing.
 */
export const onUserStatsWritten = onDocumentWritten(
  { document: "user_stats/{uid}", region: REGION, retry: true },
  async (event) => {
    await handleUserStatsWritten(
      getFirestore(), event.id, event.params.uid, event.data?.before.data(), event.data?.after.data(),
    );
  },
);

/**
 * Writes `follow_gates/{uid}` (OPEN for an 18+ user, REQUEST for 13-17) when the owner-only account doc is created
 * (other-profiles decision 17, triggers/followGate.ts). `retry: true` with `runOnce` keyed on the event; an unknown
 * age band writes nothing.
 */
export const onAccountWrittenFollowGate = onDocumentWritten(
  { document: "users/{uid}/private/account", region: REGION, retry: true },
  async (event) => {
    await handleFollowGate(
      getFirestore(), event.id, event.params.uid, "account", event.data?.before.data(), event.data?.after.data(),
    );
  },
);

/**
 * Store sandbox purchases count only on the dev project (monetization-plumbing decision 7). Fails closed: prod, or a
 * project id the runtime didn't provide, mirrors production purchases only.
 */
const SANDBOX_PROJECT_IDS = new Set(["fart-map-dev"]);

/** The project the function runs in; empty when the runtime doesn't say (then sandbox stays off). */
function runtimeProjectId(): string {
  const fromEnv = process.env.GCLOUD_PROJECT ?? process.env.GOOGLE_CLOUD_PROJECT;
  if (fromEnv) return fromEnv;
  try {
    const config = JSON.parse(process.env.FIREBASE_CONFIG ?? "{}") as { projectId?: unknown };
    return typeof config.projectId === "string" ? config.projectId : "";
  } catch (error) {
    // Unparseable FIREBASE_CONFIG: treated as unknown, which keeps sandbox purchases off (fail closed).
    logError("firebase_config_unreadable", { error: errorCode(error) });
    return "";
  }
}
// The Authorization header value set on the RevenueCat webhook, and the RevenueCat secret API key (v1, read access
// to subscribers). Both live in Secret Manager per project (planning/OwnerTodo.md, RevenueCat).
const revenueCatWebhookAuth = defineSecret("REVENUECAT_WEBHOOK_AUTH");
const revenueCatApiKey = defineSecret("REVENUECAT_API_KEY");

/**
 * RevenueCat webhook → `user_entitlements/{uid}` and `users/{uid}.is_supporter` (ADR-0016, ADR-0028;
 * webhooks/revenueCatWebhook.ts). Checks the shared Authorization header, runs once per event id, and rebuilds the
 * mirror from the RevenueCat REST API; a 5xx makes RevenueCat retry.
 */
export const revenueCatWebhook = onRequest(
  { region: REGION, secrets: [revenueCatWebhookAuth, revenueCatApiKey], maxInstances: 10, timeoutSeconds: 60 },
  async (req, res) => {
    const result = await handleRevenueCatWebhook(
      { method: req.method, authorization: req.get("authorization"), body: req.body },
      {
        db: getFirestore(),
        expectedAuthorization: revenueCatWebhookAuth.value().trim(),
        fetchSubscriber: revenueCatSubscriberFetcher(revenueCatApiKey.value().trim()),
        acceptSandbox: SANDBOX_PROJECT_IDS.has(runtimeProjectId()),
      },
    );
    res.status(result.status).json(result.body);
  },
);

/**
 * Our rewarded ad units per project: the digits after the `/` of `ca-app-pub-…/…`, as the callback sends them (not
 * secret). An empty list trusts no ad unit, so no token is issued until the owner's AdMob unit is added here.
 */
const REWARDED_AD_UNITS: Record<string, string[]> = {
  "fart-map-dev": [],
  "fart-map-1a558": [],
};
const verifierKeys = googleVerifierKeys();
const rewardedDailyCap = dailyCapReader(async () => {
  const template = await getRemoteConfig().getServerTemplate({ defaultConfig: { [DAILY_CAP_KEY]: DEFAULT_DAILY_CAP } });
  return template.evaluate().getString(DAILY_CAP_KEY);
});

/**
 * AdMob rewarded-ad server-side verification → one single-use token in `rewarded_unlocks/{uid}/tokens` (ADR-0017;
 * webhooks/admobRewardCallback.ts). Public endpoint: Google's signature is the authentication. The cap, the item and
 * the ad unit are checked before a token is issued; onFartCreated uses the token up.
 */
export const admobRewardCallback = onRequest(
  { region: REGION, maxInstances: 10, timeoutSeconds: 30 },
  async (req, res) => {
    const url = req.originalUrl;
    const result = await handleRewardCallback(
      { method: req.method, rawQuery: url.includes("?") ? url.slice(url.indexOf("?") + 1) : "" },
      {
        db: getFirestore(),
        verifierKey: verifierKeys,
        adUnits: new Set(REWARDED_AD_UNITS[runtimeProjectId()] ?? []),
        dailyCap: rewardedDailyCap,
      },
    );
    res.status(result.status).json(result.body);
  },
);

/**
 * Deletes a deleted account's customer record at RevenueCat (triggers/revenueCatCustomerDeletion.ts), on the marker
 * `deleteAccount` writes and again when its TTL removes it. A trigger of its own, not a step of `deleteAccount`: a
 * RevenueCat outage must not block an account deletion, and that callable runs in prod before the store does.
 */
export const onAccountDeletionRevenueCat = onDocumentWritten(
  { document: "account_deletions/{uid}", region: REGION, retry: true, secrets: [revenueCatApiKey] },
  async (event) => {
    await handleRevenueCatCustomerDeletion(revenueCatCustomerDeleter(revenueCatApiKey.value().trim()), event.params.uid);
  },
);
