import { describe, expect, it } from "vitest";
import { PUSH_TTL_MS, STALE_TOKEN_CODES } from "../src/lib/push";
import {
  buildReactionMessage,
  REACTION_COPY,
  reactionPushKey,
  reactionPushWindowId,
  reactionUpdateBody,
} from "../src/triggers/reactionPush";
import { REACTION_TYPES } from "../src/triggers/reactionWritten";

const NOW = 1_800_000_000_000;

describe("buildReactionMessage (STORY-01-08-03)", () => {
  it.each(REACTION_TYPES)("builds the %s push with fixed copy and only the fart id and link", (type) => {
    const message = buildReactionMessage("f1", type, ["t1", "t2"], NOW);
    expect(message.tokens).toEqual(["t1", "t2"]);
    expect(message.notification).toEqual(REACTION_COPY[type]);
    expect(message.notification.title).not.toBe("");
    expect(message.notification.body).not.toBe("");
    expect(message.notification.title).not.toContain("f1");
    expect(message.notification.body).not.toContain("f1");
    expect(message.data).toEqual({ notification_type: "reaction", fart_id: "f1", link: "fartmap://fart/f1" });
    expect(message.android).toEqual({
      collapseKey: "f1",
      ttl: 86_400_000,
      notification: { channelId: "reactions", tag: "f1" },
    });
    expect(message.apns.headers["apns-collapse-id"]).toBe("f1");
    expect(message.apns.headers["apns-expiration"]).toBe(String(NOW / 1000 + 86_400));
    expect(message.apns.payload.aps.sound).toBe("default");
  });

  it("builds the quiet update: newest title, +N body, quiet channel, same tag, passive on iOS", () => {
    const message = buildReactionMessage("f1", "TOXIC", ["t1"], NOW, { kind: "update", extraCount: 4 });
    expect(message.notification).toEqual({ title: REACTION_COPY.TOXIC.title, body: "+4 more. Your fart is having a moment." });
    expect(message.android).toEqual({
      collapseKey: "f1",
      ttl: 86_400_000,
      notification: { channelId: "reactions_quiet", tag: "f1" },
    });
    expect(message.apns.headers["apns-collapse-id"]).toBe("f1");
    expect(message.apns.payload.aps).toEqual({ "interruption-level": "passive" });
    expect(message.data).toEqual({ notification_type: "reaction", fart_id: "f1", link: "fartmap://fart/f1" });
  });

  it("words one more and many more", () => {
    expect(reactionUpdateBody(1)).toBe("+1 more. Your fart is having a moment.");
    expect(reactionUpdateBody(12)).toBe("+12 more. Your fart is having a moment.");
  });

  it("uses the DEAD copy of the story", () => {
    expect(REACTION_COPY.DEAD).toEqual({ title: "Someone's dead 💀", body: "Your fart took them out. Go see the damage." });
  });

  it("cuts the APNs collapse id to 64 characters", () => {
    const longId = "x".repeat(100);
    const message = buildReactionMessage(longId, "RIP", ["t"], NOW);
    expect(message.apns.headers["apns-collapse-id"]).toHaveLength(64);
    expect(message.android.collapseKey).toBe(longId);
  });

  it("keeps the TTL at one day", () => {
    expect(PUSH_TTL_MS).toBe(86_400_000);
  });
});

describe("reactionPushKey (STORY-01-08-03)", () => {
  it("hashes both ids, is stable and differs per fart and reactor", () => {
    const key = reactionPushKey("fart-one", "bob");
    expect(key).not.toContain("fart-one");
    expect(key).not.toContain("bob");
    expect(reactionPushKey("fart-one", "bob")).toBe(key);
    expect(reactionPushKey("fart-one", "carol")).not.toBe(key);
    expect(reactionPushKey("fart-two", "bob")).not.toBe(key);
    expect(key).not.toContain("/");
  });

  it("stays within the doc id limit for a very long fart id", () => {
    expect(Buffer.byteLength(reactionPushKey("x".repeat(2000), "bob"))).toBeLessThan(100);
  });
});

describe("reactionPushWindowId (fart-detail decision 14)", () => {
  it("hashes the fart id into a short stable doc id", () => {
    expect(reactionPushWindowId("fart-one")).toBe(reactionPushWindowId("fart-one"));
    expect(reactionPushWindowId("fart-one")).not.toContain("fart-one");
    expect(reactionPushWindowId("fart-two")).not.toBe(reactionPushWindowId("fart-one"));
    expect(Buffer.byteLength(reactionPushWindowId("x".repeat(2000)))).toBeLessThan(100);
  });
});

describe("STALE_TOKEN_CODES (STORY-01-08-03)", () => {
  it("holds exactly the two dead-token codes", () => {
    expect([...STALE_TOKEN_CODES].sort()).toEqual([
      "messaging/invalid-registration-token",
      "messaging/registration-token-not-registered",
    ]);
  });
});
