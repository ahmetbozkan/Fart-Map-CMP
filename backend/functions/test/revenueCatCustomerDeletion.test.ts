import { logger } from "firebase-functions";
import { afterEach, describe, expect, it, vi } from "vitest";
import { handleRevenueCatCustomerDeletion } from "../src/triggers/revenueCatCustomerDeletion";
import { revenueCatCustomerDeleter } from "../src/webhooks/revenueCatWebhook";

// The RevenueCat customer of a deleted account (monetization-plumbing chunk 4). `fetch` is stubbed.

const KEY = "sk_test";
const respond = (status: number) => {
  const fetchMock = vi.fn(async (_url: string, _init: RequestInit) => new Response("{}", { status }));
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
};

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("onAccountDeletionRevenueCat handler", () => {
  it("deletes the customer named by the marker", async () => {
    const fetchMock = respond(200);
    await handleRevenueCatCustomerDeletion(revenueCatCustomerDeleter(KEY), "uid1");
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe("https://api.revenuecat.com/v1/subscribers/uid1");
    expect(init.method).toBe("DELETE");
  });

  it("treats an unknown customer as deleted", async () => {
    respond(404);
    await expect(handleRevenueCatCustomerDeletion(revenueCatCustomerDeleter(KEY), "uid1")).resolves.toBeUndefined();
  });

  it("rethrows a RevenueCat failure so the trigger retries", async () => {
    respond(503);
    await expect(handleRevenueCatCustomerDeletion(revenueCatCustomerDeleter(KEY), "uid1")).rejects.toMatchObject({
      code: "rc_http_503",
    });
  });

  it("does not retry, or call RevenueCat, before a real key exists", async () => {
    const fetchMock = respond(200);
    await handleRevenueCatCustomerDeletion(revenueCatCustomerDeleter("placeholder"), "uid1");
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("never logs the uid", async () => {
    const lines: unknown[] = [];
    for (const method of ["info", "error"] as const) {
      vi.spyOn(logger, method).mockImplementation((...args) => void lines.push(...args));
    }
    respond(503);
    await handleRevenueCatCustomerDeletion(revenueCatCustomerDeleter(KEY), "secretUid").catch(() => undefined);
    expect(lines).not.toHaveLength(0);
    expect(JSON.stringify(lines)).not.toContain("secretUid");
  });
});
