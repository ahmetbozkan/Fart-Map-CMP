import { assertFails, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { afterAll, beforeAll, beforeEach, describe, it } from "vitest";
import { ALICE, BOB, createStorageEnv, type Storage } from "./helpers";

// Phase 1 opens no Storage path (STORY-01-09-01 Decisions). The story that opens one adds its allowed cases here
// and keeps the denied ones.

let env: RulesTestEnvironment;

const PATHS = [
  "avatars/avatar-free.png",
  "sounds/sound-free.m4a",
  "catalog/x.bin",
  `voice/${ALICE}/clip.m4a`,
  `users/${ALICE}/x.bin`,
  "farts/f1/voice.m4a",
  "x.txt",
];

const BYTES = new Uint8Array([1, 2, 3]);
const METADATA = { contentType: "application/octet-stream" };

const signedIn = (uid: string, provider: string): Storage =>
  env.authenticatedContext(uid, { firebase: { sign_in_provider: provider } }).storage();

const CALLERS: Array<[string, () => Storage]> = [
  ["owner alice", () => signedIn(ALICE, "google.com")],
  ["other user bob", () => signedIn(BOB, "google.com")],
  ["anonymous", () => signedIn("anon-1", "anonymous")],
  ["signed out", () => env.unauthenticatedContext().storage()],
];

/** Fails with the caller, operation and path when the rules let a call through. */
async function expectDenied(label: string, call: PromiseLike<unknown>): Promise<void> {
  try {
    await assertFails(Promise.resolve(call));
  } catch (error) {
    throw new Error(`expected denied: ${label}`, { cause: error });
  }
}

beforeAll(async () => {
  env = await createStorageEnv();
});
afterAll(async () => {
  await env.cleanup();
});
beforeEach(async () => {
  await env.clearStorage();
  await env.withSecurityRulesDisabled(async (ctx) => {
    for (const path of PATHS) await ctx.storage().ref(path).put(BYTES, METADATA).then();
  });
});

describe("storage default deny (Backend.md §11.4)", () => {
  it.each(CALLERS)("denies every operation on every path: %s", async (caller, storageFor) => {
    const storage = storageFor();
    for (const path of PATHS) {
      const ref = storage.ref(path);
      const folder = path.slice(0, Math.max(path.lastIndexOf("/"), 0));
      const folderRef = folder ? storage.ref(folder) : storage.ref();

      await expectDenied(`${caller} getDownloadURL ${path}`, ref.getDownloadURL());
      await expectDenied(`${caller} getMetadata ${path}`, ref.getMetadata());
      await expectDenied(`${caller} create ${path}.new`, storage.ref(`${path}.new`).put(BYTES, METADATA).then());
      await expectDenied(`${caller} overwrite ${path}`, ref.put(BYTES, METADATA).then());
      await expectDenied(`${caller} updateMetadata ${path}`, ref.updateMetadata({ customMetadata: { k: "v" } }));
      await expectDenied(`${caller} delete ${path}`, ref.delete());
      await expectDenied(`${caller} list /${folder}`, folderRef.listAll());
    }
  });
});
