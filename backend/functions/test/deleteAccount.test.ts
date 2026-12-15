import { describe, expect, it } from "vitest";
import {
  handleDeleteAccount,
  outcomeOf,
  settle,
  type DeleteDeps,
  type DeletionCounts,
} from "../src/callables/deleteAccount";

const COUNTS: DeletionCounts = { farts: 2, reactions: 1, blocks: 1, follows: 0, reports: 0, monetization: 0, profile: 1 };

function deps(overrides: Partial<DeleteDeps> = {}): DeleteDeps & { calls: string[] } {
  const calls: string[] = [];
  return {
    calls,
    deleteData: async (uid) => {
      calls.push(`data:${uid}`);
      return COUNTS;
    },
    deleteAuthUser: async (uid) => {
      calls.push(`auth:${uid}`);
    },
    scheduleSweep: async (uid) => {
      calls.push(`sweep:${uid}`);
    },
    ...overrides,
  };
}

const failWith = (code: string) => async () => {
  throw Object.assign(new Error("failed for alice@example.com"), { code });
};

describe("handleDeleteAccount", () => {
  it("refuses a caller without auth and touches nothing", async () => {
    const d = deps();
    await expect(handleDeleteAccount(d, undefined)).rejects.toMatchObject({ code: "unauthenticated" });
    expect(d.calls).toEqual([]);
  });

  it("deletes the data, then schedules the sweep, then deletes the Auth user, for the caller only", async () => {
    const d = deps();
    await expect(handleDeleteAccount(d, { uid: "alice" })).resolves.toEqual({ status: "deleted" });
    expect(d.calls).toEqual(["data:alice", "sweep:alice", "auth:alice"]);
  });

  it("keeps the Auth user and schedules nothing when the data pass fails", async () => {
    const d = deps({ deleteData: failWith("unavailable") });
    await expect(handleDeleteAccount(d, { uid: "alice" })).rejects.toMatchObject({ code: "internal" });
    expect(d.calls).toEqual([]);
  });

  it("counts an Auth user that is already gone as deleted (a retry)", async () => {
    const d = deps({ deleteAuthUser: failWith("auth/user-not-found") });
    await expect(handleDeleteAccount(d, { uid: "alice" })).resolves.toEqual({ status: "deleted" });
    expect(d.calls).toEqual(["data:alice", "sweep:alice"]);
  });

  it("fails when the Auth delete fails, leaving the sweep scheduled for the account its owner asked to delete", async () => {
    const d = deps({ deleteAuthUser: failWith("auth/internal-error") });
    await expect(handleDeleteAccount(d, { uid: "alice" })).rejects.toMatchObject({ code: "internal" });
    expect(d.calls).toEqual(["data:alice", "sweep:alice"]);
  });

  it("keeps the Auth user when the sweep marker can't be written, so the client can retry", async () => {
    const d = deps({ scheduleSweep: failWith("unavailable") });
    await expect(handleDeleteAccount(d, { uid: "alice" })).rejects.toMatchObject({ code: "internal" });
    expect(d.calls).toEqual(["data:alice"]);
  });

  it("uses the auth uid, never anything the caller could send", async () => {
    const d = deps();
    // The handler has no payload parameter at all; the uid can only come from request.auth.
    await handleDeleteAccount(d, { uid: "bob" });
    expect(d.calls.every((call) => call.endsWith(":bob"))).toBe(true);
  });
});

describe("settle", () => {
  it("fails the pass when any delete failed, after all of them finished", async () => {
    let finished = 0;
    const slowOk = new Promise((resolve) => setTimeout(() => {
      finished++;
      resolve(undefined);
    }, 5));
    const pending = [outcomeOf(Promise.reject(new Error("denied"))), outcomeOf(slowOk)];
    await expect(settle({ flush: async () => {} }, pending)).rejects.toThrow("data_pass_incomplete");
    expect(finished).toBe(1);
    expect(pending).toEqual([]);
  });

  it("passes when every delete succeeded", async () => {
    await expect(settle({ flush: async () => {} }, [outcomeOf(Promise.resolve())])).resolves.toBeUndefined();
  });
});
