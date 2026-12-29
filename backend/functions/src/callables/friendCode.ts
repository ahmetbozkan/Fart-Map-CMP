import {
  FieldValue,
  Timestamp,
  type DocumentData,
  type DocumentReference,
  type Firestore,
  type Transaction,
} from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { errorCode } from "../lib/errors";
import { MAX_CODE_INPUT, generateFriendCode, parseFriendCode } from "../lib/friendCode";
import { logError, logInfo } from "../lib/log";

/**
 * The friend code callables (add-friend decisions 5, 6, 11, 12, 16; ADR-0036; DataContracts §3.1.5 and §3.20):
 * `getFriendCode`, `resetFriendCode` and `lookUpFriendCode`. The caller is always `request.auth.uid`. A lookup only
 * identifies a person; the follow goes through the Firestore rules, which check everything again.
 * Logs carry the outcome only: never a code, a uid or who looked up whom.
 */

export const MAX_RESETS_PER_DAY = 3;
export const MAX_WRONG_PER_HOUR = 10;
export const MAX_WRONG_PER_DAY = 30;
export const HOUR_MS = 60 * 60 * 1000;
export const DAY_MS = 24 * HOUR_MS;

/** Free codes are plentiful (2 billion), so a handful of tries only fails when something is broken. */
const MAX_DRAWS = 5;

/** Stands in for a missing code or person, so every "not found" reads the same number of documents. */
const NOBODY = "-";

export interface FriendCodeDeps {
  db: Firestore;
  now?: () => number;
  draw?: () => string;
}

export type ResetResult = { status: "ok"; code: string } | { status: "limited" };

export type LookupResult =
  | { status: "found"; user_id: string; display_name: string; avatar_id: string }
  | { status: "self" }
  | { status: "not_found" }
  | { status: "limited"; retry: "hour" | "day" };

type Auth = { uid: string } | undefined;

const codeRef = (db: Firestore, code: string) => db.doc(`friend_codes/${code}`);
const ownCodeRef = (db: Firestore, uid: string) => db.doc(`users/${uid}/private/friend_code`);
const accountRef = (db: Firestore, uid: string) => db.doc(`users/${uid}/private/account`);
const limitsRef = (db: Firestore, uid: string) => db.doc(`friend_code_limits/${uid}`);

/** The caller's code, created on the first call. */
export async function handleGetFriendCode(deps: FriendCodeDeps, auth: Auth): Promise<{ code: string }> {
  const uid = requireUid(auth);
  return guarded("get_friend_code", async () => {
    const result = await deps.db.runTransaction(async (tx) => {
      const [account, own] = await tx.getAll(accountRef(deps.db, uid), ownCodeRef(deps.db, uid));
      requireAccount(account.exists);
      const current = codeOf(own.data());
      if (current !== null) return { code: current, created: false };
      const code = await freeCode(deps, tx);
      assign(deps.db, tx, uid, code);
      return { code, created: true };
    });
    logInfo("get_friend_code_done", { created: result.created });
    return { code: result.code };
  });
}

/** Replaces the caller's code; the old one stops working in the same commit. At most 3 per 24 hours. */
export async function handleResetFriendCode(deps: FriendCodeDeps, auth: Auth): Promise<ResetResult> {
  const uid = requireUid(auth);
  return guarded("reset_friend_code", async () => {
    const result = await deps.db.runTransaction<ResetResult>(async (tx) => {
      const now = nowOf(deps);
      const [account, own, limits] = await tx.getAll(
        accountRef(deps.db, uid), ownCodeRef(deps.db, uid), limitsRef(deps.db, uid),
      );
      requireAccount(account.exists);
      const resets = windowOf(limits.data(), "resets_day", DAY_MS, now);
      if (resets.count >= MAX_RESETS_PER_DAY) return { status: "limited" };
      const code = await freeCode(deps, tx);
      const old = codeOf(own.data());
      if (old !== null) tx.delete(codeRef(deps.db, old));
      assign(deps.db, tx, uid, code);
      tx.set(limits.ref, { resets_day: counted(resets) }, { merge: true });
      return { status: "ok", code };
    });
    logInfo("reset_friend_code_done", { outcome: result.status });
    return result;
  });
}

/**
 * Who a code belongs to. A wrong or reset code, a block in either direction, an adult entering a teen's code and an
 * unknown age band on either side are one answer: same words, same reads, same count toward the limit. While the caller
 * is locked out nothing is looked up. Every lookup reads and writes the limits doc in its transaction, hits included:
 * otherwise hits in a parallel burst would come back while the wrong guesses beside them fail uncounted.
 */
export async function handleLookUpFriendCode(deps: FriendCodeDeps, auth: Auth, data: unknown): Promise<LookupResult> {
  const uid = requireUid(auth);
  const code = parseFriendCode(requireText(data)) ?? NOBODY;
  return guarded("look_up_friend_code", async () => {
    const { db } = deps;
    const result = await db.runTransaction<LookupResult>(async (tx) => {
      const now = nowOf(deps);
      const [account, limits] = await tx.getAll(accountRef(db, uid), limitsRef(db, uid));
      requireAccount(account.exists);
      const hour = windowOf(limits.data(), "wrong_hour", HOUR_MS, now);
      const day = windowOf(limits.data(), "wrong_day", DAY_MS, now);
      if (day.count >= MAX_WRONG_PER_DAY) return { status: "limited", retry: "day" };
      if (hour.count >= MAX_WRONG_PER_HOUR) return { status: "limited", retry: "hour" };

      const owner = (await tx.get(codeRef(db, code))).data()?.user_id;
      const target = typeof owner === "string" && owner !== "" ? owner : NOBODY;
      const [profile, targetAccount, blocked, blockedBy] = await tx.getAll(
        db.doc(`users/${target}`),
        accountRef(db, target),
        db.doc(`blocks/${uid}_${target}`),
        db.doc(`blocks/${target}_${uid}`),
      );
      tx.set(limits.ref, { looked_at: FieldValue.serverTimestamp() }, { merge: true });
      if (target === uid) return { status: "self" };
      const person = profile.data();
      if (person !== undefined && !blocked.exists && !blockedBy.exists
        && mayMeet(account.data()?.age_band, targetAccount.data()?.age_band)) {
        return {
          status: "found",
          user_id: target,
          display_name: String(person.display_name ?? ""),
          avatar_id: String(person.avatar_id ?? ""),
        };
      }
      tx.set(limits.ref, { wrong_hour: counted(hour), wrong_day: counted(day) }, { merge: true });
      return { status: "not_found" };
    });
    logInfo("look_up_friend_code_done", { outcome: result.status });
    return result;
  });
}

/** The follow rules' age check (ADR-0034): anyone may meet an adult, only a teen may meet a teen. Unknown fails closed. */
export function mayMeet(caller: unknown, target: unknown): boolean {
  if (caller !== "AGE_18_PLUS" && caller !== "AGE_13_17") return false;
  return target === "AGE_18_PLUS" || (target === "AGE_13_17" && caller === "AGE_13_17");
}

/** Every friend code of [uid] (one, unless something broke) and their limit counters, for `deleteUserData`. */
export async function friendCodeRefs(db: Firestore, uid: string): Promise<DocumentReference[]> {
  const codes = await db.collection("friend_codes").where("user_id", "==", uid).select().get();
  return [...codes.docs.map((doc) => doc.ref), limitsRef(db, uid)];
}

interface Window {
  since: number;
  count: number;
}

/** The running window stored under [field], or a fresh one from [now] when it is absent or over. */
function windowOf(limits: DocumentData | undefined, field: string, length: number, now: number): Window {
  const stored = limits?.[field];
  if (stored?.since instanceof Timestamp && typeof stored.count === "number" && now - stored.since.toMillis() < length) {
    return { since: stored.since.toMillis(), count: stored.count };
  }
  return { since: now, count: 0 };
}

const counted = (window: Window) => ({ since: Timestamp.fromMillis(window.since), count: window.count + 1 });

/** Draws until a code is free. Reads only, so it must run before the transaction's first write. */
async function freeCode(deps: FriendCodeDeps, tx: Transaction): Promise<string> {
  const draw = deps.draw ?? generateFriendCode;
  for (let i = 0; i < MAX_DRAWS; i++) {
    const code = draw();
    if (!(await tx.get(codeRef(deps.db, code))).exists) return code;
  }
  throw new Error("no_free_friend_code");
}

function assign(db: Firestore, tx: Transaction, uid: string, code: string): void {
  const created_at = FieldValue.serverTimestamp();
  tx.create(codeRef(db, code), { user_id: uid, created_at });
  tx.set(ownCodeRef(db, uid), { code, created_at });
}

const codeOf = (own: DocumentData | undefined): string | null => (typeof own?.code === "string" ? own.code : null);

const nowOf = (deps: FriendCodeDeps): number => (deps.now ?? Date.now)();

function requireUid(auth: Auth): string {
  if (!auth?.uid) throw new HttpsError("unauthenticated", "Sign in first.");
  return auth.uid;
}

/** No account doc means the age gate wasn't passed, or the account is being deleted: nothing is created for it. */
function requireAccount(exists: boolean): void {
  if (!exists) throw new HttpsError("failed-precondition", "Finish setting up first.");
}

function requireText(data: unknown): string {
  const code = typeof data === "object" && data !== null ? (data as { code?: unknown }).code : undefined;
  if (typeof code !== "string" || code.trim() === "" || code.length > MAX_CODE_INPUT) {
    throw new HttpsError("invalid-argument", "Send the code as text.");
  }
  return code;
}

/** Passes our own errors on; anything else is logged by its code only and becomes `internal`. */
async function guarded<T>(event: string, body: () => Promise<T>): Promise<T> {
  try {
    return await body();
  } catch (error) {
    if (error instanceof HttpsError) throw error;
    logError(`${event}_failed`, { code: errorCode(error) });
    throw new HttpsError("internal", "Something went wrong. Try again.");
  }
}
