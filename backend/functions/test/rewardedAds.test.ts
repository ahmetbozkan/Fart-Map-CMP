import { generateKeyPairSync, sign } from "node:crypto";
import { describe, expect, it, vi } from "vitest";
import { dailyCapReader } from "../src/lib/dailyCap";
import { isFresh, isSignatureValid, parseCallback, sanitizeCap, splitSignedQuery, tokenIdFor } from "../src/lib/rewardedAds";
import { googleVerifierKeys } from "../src/webhooks/admobRewardCallback";

const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
const pem = publicKey.export({ type: "spki", format: "pem" }).toString();
const signatureOf = (content: string) => sign("sha256", Buffer.from(content), privateKey).toString("base64url");

const NOW = Date.UTC(2026, 11, 22, 12);
const CONTENT = `ad_network=5450213213286189855&ad_unit=2747237135&custom_data=avatar_gas_monarch&reward_amount=1`
  + `&reward_item=One unlock&timestamp=${NOW}&transaction_id=abc123&user_id=uidAlice`;

describe("signature", () => {
  it("accepts Google's signature over the URL-decoded query", () => {
    const signed = splitSignedQuery(`${CONTENT.replace("One unlock", "One%20unlock")}&signature=${signatureOf(CONTENT)}&key_id=42`);
    expect(signed).toMatchObject({ content: CONTENT, keyId: "42" });
    expect(isSignatureValid(signed!, pem)).toBe(true);
  });

  it("refuses changed content, another key's signature and garbage", () => {
    const signature = signatureOf(CONTENT);
    expect(isSignatureValid({ content: CONTENT.replace("uidAlice", "uidBob"), signature, keyId: "42" }, pem)).toBe(false);
    const other = generateKeyPairSync("ec", { namedCurve: "P-256" }).publicKey.export({ type: "spki", format: "pem" }).toString();
    expect(isSignatureValid({ content: CONTENT, signature, keyId: "42" }, other)).toBe(false);
    expect(isSignatureValid({ content: CONTENT, signature: "AAAA", keyId: "42" }, pem)).toBe(false);
  });

  it("needs signature and key_id as the last two parameters", () => {
    for (const query of ["", CONTENT, `${CONTENT}&signature=abc`, `${CONTENT}&key_id=1&signature=abc`,
      `${CONTENT}&signature=abc&key_id=1&user_id=x`, "a=%E0%A4%A&signature=abc&key_id=1"]) {
      expect(splitSignedQuery(query), query).toBeNull();
    }
  });
});

describe("parseCallback", () => {
  it("reads the signed fields", () => {
    expect(parseCallback(CONTENT)).toEqual({
      transactionId: "abc123", adUnit: "2747237135", timestampMs: NOW, userId: "uidAlice", itemId: "avatar_gas_monarch",
    });
  });

  it("refuses a parameter smuggled in through custom_data", () => {
    expect(parseCallback(CONTENT.replace("avatar_gas_monarch", "avatar_gas_monarch&transaction_id=other"))).toBeNull();
  });

  it("drops a user or item id that can't be ours, and needs a transaction, an ad unit and a time", () => {
    expect(parseCallback(CONTENT.replace("uidAlice", "a/b"))?.userId).toBeNull();
    expect(parseCallback(CONTENT.replace("avatar_gas_monarch", "../x"))?.itemId).toBeNull();
    expect(parseCallback(CONTENT.replace("&user_id=uidAlice", ""))?.userId).toBeNull();
    expect(parseCallback(CONTENT.replace("&transaction_id=abc123", ""))).toBeNull();
    expect(parseCallback(CONTENT.replace("ad_unit=2747237135&", ""))).toBeNull();
    expect(parseCallback(CONTENT.replace(String(NOW), "soon"))).toBeNull();
  });

  it("reads a timestamp in milliseconds or microseconds", () => {
    expect(parseCallback(CONTENT.replace(String(NOW), `${NOW}123`))?.timestampMs).toBe(NOW);
    expect(isFresh(NOW - 5_000, NOW)).toBe(true);
    expect(isFresh(NOW - 2 * 60 * 60 * 1000, NOW)).toBe(false);
  });
});

it("tokenIdFor is a stable, safe doc id", () => {
  expect(tokenIdFor("a/b")).toMatch(/^[0-9a-f]{64}$/);
  expect(tokenIdFor("a/b")).toBe(tokenIdFor("a/b"));
  expect(tokenIdFor("a/b")).not.toBe(tokenIdFor("a_b"));
});

describe("daily cap", () => {
  it("falls back to 3 for anything that isn't a whole number from 0 to 10", () => {
    expect([0, 1, 10].map(sanitizeCap)).toEqual([0, 1, 10]);
    expect([-1, 11, 2.5, Number.NaN, "5", undefined].map(sanitizeCap)).toEqual([3, 3, 3, 3, 3, 3]);
  });

  it("is cached, and keeps the last value when Remote Config fails", async () => {
    let now = NOW;
    const read = vi.fn<() => Promise<string>>().mockResolvedValueOnce("2").mockRejectedValue(new Error("down"));
    const cap = dailyCapReader(read, () => now);
    expect(await cap()).toBe(2);
    expect(await cap()).toBe(2);
    expect(read).toHaveBeenCalledTimes(1);
    now += 6 * 60 * 1000;
    expect(await cap()).toBe(2);
    expect(read).toHaveBeenCalledTimes(2);
  });

  it("a typo falls back to 3 instead of switching rewards off; a real 0 does", async () => {
    for (const text of ["three", "3x", "3,0", "", " ", "99"]) expect(await dailyCapReader(async () => text)(), text).toBe(3);
    expect(await dailyCapReader(async () => "0")()).toBe(0);
  });

  it("parallel first callers all get the configured cap", async () => {
    const read = vi.fn(async () => "1");
    const cap = dailyCapReader(read);
    expect(await Promise.all([cap(), cap(), cap()])).toEqual([1, 1, 1]);
    expect(read).toHaveBeenCalledTimes(1);
  });

  it("is 3 when Remote Config was never readable", async () => {
    expect(await dailyCapReader(() => Promise.reject(new Error("no template")))()).toBe(3);
  });
});

describe("googleVerifierKeys", () => {
  it("caches the keys, refetching for an unknown id at most once a minute", async () => {
    let now = NOW;
    const fetchKeys = vi.fn(async () => ({ keys: [{ keyId: 42, pem }] }));
    const lookup = googleVerifierKeys(fetchKeys, () => now);
    expect(await lookup("42")).toBe(pem);
    expect(await lookup("42")).toBe(pem);
    expect(await lookup("7")).toBeNull();
    expect(fetchKeys).toHaveBeenCalledTimes(1);
    now += 61_000;
    expect(await lookup("7")).toBeNull();
    expect(fetchKeys).toHaveBeenCalledTimes(2);
    now += 13 * 60 * 60 * 1000;
    await lookup("42");
    expect(fetchKeys).toHaveBeenCalledTimes(3);
  });

  it("throws without usable keys, and waits a minute before downloading again", async () => {
    let now = NOW;
    const fetchKeys = vi.fn<() => Promise<unknown>>().mockResolvedValueOnce({}).mockResolvedValue({ keys: [{ keyId: 42, pem }] });
    const lookup = googleVerifierKeys(fetchKeys, () => now);
    await expect(lookup("42")).rejects.toMatchObject({ code: "admob_keys_unavailable" });
    await expect(lookup("42")).rejects.toMatchObject({ code: "admob_keys_unavailable" });
    expect(fetchKeys).toHaveBeenCalledTimes(1);
    now += 61_000;
    expect(await lookup("42")).toBe(pem);
  });

  it("keeps using cached keys through an outage, but not past 24 hours", async () => {
    let now = NOW;
    const fetchKeys = vi.fn<() => Promise<unknown>>()
      .mockResolvedValueOnce({ keys: [{ keyId: 42, pem }] }).mockRejectedValue(new Error("down"));
    const lookup = googleVerifierKeys(fetchKeys, () => now);
    await lookup("42");
    now += 13 * 60 * 60 * 1000;
    expect(await lookup("42")).toBe(pem);
    now += 12 * 60 * 60 * 1000;
    await expect(lookup("42")).rejects.toMatchObject({ code: "admob_keys_unavailable" });
  });

  it("parallel first callers share one download", async () => {
    const fetchKeys = vi.fn(async () => ({ keys: [{ keyId: 42, pem }] }));
    const lookup = googleVerifierKeys(fetchKeys);
    expect(await Promise.all([lookup("42"), lookup("42")])).toEqual([pem, pem]);
    expect(fetchKeys).toHaveBeenCalledTimes(1);
  });
});
