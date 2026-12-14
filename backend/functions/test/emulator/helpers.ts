import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { initializeTestEnvironment, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import firebase from "firebase/compat/app";
import "firebase/compat/firestore";
import "firebase/compat/storage";

export type Db = firebase.firestore.Firestore;
export type Data = Record<string, unknown>;
export type Storage = firebase.storage.Storage;

export const ALICE = "alice";
export const BOB = "bob";
export const CAROL = "carol";

/** One environment per test file; files run sequentially (see the test:emulator script). */
export async function createEnv(): Promise<RulesTestEnvironment> {
  const env = await initializeTestEnvironment({
    projectId: "demo-fartmap",
    firestore: {
      rules: readFileSync(resolve(__dirname, "../../../firestore.rules"), "utf8"),
      host: "127.0.0.1",
      port: 8080,
    },
  });
  firestoreEnv = env;
  return env;
}

let firestoreEnv: RulesTestEnvironment | undefined;

/** Storage rules environment (Storage emulator, port 9199 in firebase.json). Separate from createEnv on purpose. */
export function createStorageEnv(): Promise<RulesTestEnvironment> {
  return initializeTestEnvironment({
    projectId: "demo-fartmap",
    storage: {
      rules: readFileSync(resolve(__dirname, "../../../storage.rules"), "utf8"),
      host: "127.0.0.1",
      port: 9199,
    },
  });
}

export const serverNow = (): firebase.firestore.FieldValue => firebase.firestore.FieldValue.serverTimestamp();

/** A signed-in user with a non-anonymous provider (Google/Apple). */
export function user(env: RulesTestEnvironment, uid: string): Db {
  return env.authenticatedContext(uid, { firebase: { sign_in_provider: "google.com" } }).firestore();
}

/** An anonymous Firebase session (ADR-0018): counts as signed in. */
export function anonymous(env: RulesTestEnvironment, uid = "anon-1"): Db {
  return env.authenticatedContext(uid, { firebase: { sign_in_provider: "anonymous" } }).firestore();
}

export function signedOut(env: RulesTestEnvironment): Db {
  return env.unauthenticatedContext().firestore();
}

/** Writes fixtures bypassing the rules. */
export async function seed(env: RulesTestEnvironment, docs: Record<string, Data>): Promise<void> {
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    for (const [path, data] of Object.entries(docs)) await db.doc(path).set(data);
  });
}

export const FREE_AVATAR = "avatar-free";
export const PAID_AVATAR = "avatar-paid";
export const FREE_SOUND = "sound-free";
export const PAID_SOUND = "sound-paid";

export const catalog: Record<string, Data> = {
  [`cosmetic_items/${FREE_AVATAR}`]: { item_id: FREE_AVATAR, type: "AVATAR", is_free: true, is_active: true },
  [`cosmetic_items/${PAID_AVATAR}`]: { item_id: PAID_AVATAR, type: "AVATAR", is_free: false, is_active: true },
  [`cosmetic_items/${FREE_SOUND}`]: { item_id: FREE_SOUND, type: "SOUND", is_free: true, is_active: true },
  [`cosmetic_items/${PAID_SOUND}`]: { item_id: PAID_SOUND, type: "SOUND", is_free: false, is_active: true },
};

/** A valid new public fart doc as the client writes it (DataContracts.md §3.2). */
export function newFart(fartId: string, author: string, overrides: Data = {}): Data {
  return {
    fart_id: fartId,
    author_user_id: author,
    public_lat: 41.01,
    public_lng: 28.97,
    coarse_location_key: "sxk9w2",
    timestamp_epoch_ms: 1_700_000_000_000,
    avatar_id: FREE_AVATAR,
    flavor_level: 3,
    intensity_value: 0.5,
    visibility_mode: "PUBLIC",
    reaction_count: 0,
    reaction_breakdown: {},
    comment_count: 0,
    report_count: 0,
    is_hidden: false,
    is_removed: false,
    created_at: serverNow(),
    updated_at: serverNow(),
    ...overrides,
  };
}

/** The precise point of a test fart (owner-only `private/location`, ADR-0019). */
export const PRECISE = { lat: 41.008234, lng: 28.978359 };

export interface CreateFartOptions {
  /** Stamp `users/{author}/private/log_guard` in the batch, as the client does (default true). */
  stampGuard?: boolean;
  /**
   * Delete the author's existing guard first so a test can log several farts in a row without waiting 60 s
   * (default true). Pass false to exercise the throttle against the guard as it stands.
   */
  resetGuard?: boolean;
}

/**
 * Creates a fart the way the client does (FirestoreFartRepository): one batch with the public doc, its
 * `private/location` and the author's `log_guard` stamp (the 60 s throttle, log-fart decision 16). The rules deny a
 * fart without its private location or its guard stamp in the same batch.
 */
export async function createFart(
  db: Db,
  fartId: string,
  fart: Data,
  location: Data = PRECISE,
  options: CreateFartOptions = {},
): Promise<void> {
  const author = String(fart.author_user_id);
  const guardPath = `users/${author}/private/log_guard`;
  if ((options.resetGuard ?? true) && firestoreEnv) {
    await firestoreEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().doc(guardPath).delete();
    });
  }
  const batch = db.batch();
  batch.set(db.doc(`farts/${fartId}`), fart);
  batch.set(db.doc(`farts/${fartId}/private/location`), { ...location, updated_at: serverNow() });
  if (options.stampGuard ?? true) batch.set(db.doc(guardPath), { last_fart_at: serverNow(), last_fart_id: fartId });
  return batch.commit();
}

/** A stored fart for read tests (seeded with rules disabled). */
export function storedFart(fartId: string, author: string, overrides: Data = {}): Data {
  return newFart(fartId, author, overrides);
}
