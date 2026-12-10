import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import {
  MAX_OFFICIAL_MARKERS, MAX_OFFICIAL_TEXT, OFFICIAL_AUTHOR_ID, officialFartId, officialMarkerCreateFields,
  officialMarkerDocs, officialRemoval, parseOfficialFile, parseRemoveSlugs,
} from "../src/admin/officialMarkers";
import { encodeGeohash } from "../src/lib/location";
import { isOfficialFart } from "../src/lib/official";

const marker = (overrides: Record<string, unknown> = {}) =>
  ({ slug: "galata-tower", lat: 41.025631, lng: 28.974156, text: "A joke.", ...overrides });

describe("parseOfficialFile (explore-map decision 12)", () => {
  it("accepts the example file", () => {
    const parsed = JSON.parse(readFileSync(resolve(__dirname, "../official/markers.example.json"), "utf8"));
    const markers = parseOfficialFile(parsed);
    expect(markers.length).toBeGreaterThan(0);
    expect(new Set(markers.map((m) => m.slug)).size).toBe(markers.length);
  });

  it("defaults flavor to 3 and trims the text", () => {
    expect(parseOfficialFile({ markers: [marker({ text: "  Hi  " })] })[0]).toMatchObject({ flavor: 3, text: "Hi" });
  });

  it.each([
    ["no markers array", {}],
    ["an empty list", { markers: [] }],
    ["a bad slug", { markers: [marker({ slug: "Bad Slug" })] }],
    ["a duplicate slug", { markers: [marker(), marker()] }],
    ["lat out of range", { markers: [marker({ lat: 86 })] }],
    ["lng not a number", { markers: [marker({ lng: "28" })] }],
    ["blank text", { markers: [marker({ text: "   " })] }],
    ["text too long", { markers: [marker({ text: "x".repeat(MAX_OFFICIAL_TEXT + 1) })] }],
    ["flavor out of range", { markers: [marker({ flavor: 6 })] }],
    ["flavor not an integer", { markers: [marker({ flavor: 2.5 })] }],
    ["too many markers", { markers: Array.from({ length: MAX_OFFICIAL_MARKERS + 1 }, (_, i) => marker({ slug: `m${i}` })) }],
  ])("rejects %s", (_name, file) => {
    expect(() => parseOfficialFile(file)).toThrow();
  });
});

describe("officialMarkerDocs", () => {
  const [m] = parseOfficialFile({ markers: [marker({ flavor: 5 })] });
  const docs = officialMarkerDocs([m], { avatarId: "avatar-free" }, "TS");

  it("writes farts/official_<slug> as an official PUBLIC fart with the exact point", () => {
    expect(Object.keys(docs)).toEqual(["farts/official_galata-tower"]);
    expect(docs["farts/official_galata-tower"]).toMatchObject({
      fart_id: officialFartId("galata-tower"),
      author_user_id: OFFICIAL_AUTHOR_ID,
      is_official: true,
      public_lat: m.lat,
      public_lng: m.lng,
      coarse_location_key: encodeGeohash(m.lat, m.lng, 6),
      flavor_level: 5,
      description_text: "A joke.",
      updated_at: "TS",
    });
  });

  it("never writes counters or moderation fields on an upsert", () => {
    const doc = docs["farts/official_galata-tower"];
    // ...nor visibility or retirement, so a retired marker still in the file stays retired.
    for (const key of ["reaction_count", "reaction_breakdown", "report_count", "is_hidden", "created_at",
      "is_removed", "removed_reason", "visibility_mode"]) {
      expect(doc, key).not.toHaveProperty(key);
    }
  });

  it("zeroes counters only for a new marker", () => {
    expect(officialMarkerCreateFields(1234, "TS")).toEqual({
      visibility_mode: "PUBLIC", is_removed: false, timestamp_epoch_ms: 1234, reaction_count: 0, reaction_breakdown: {}, comment_count: 0, report_count: 0,
      is_hidden: false, created_at: "TS",
    });
  });

  it("is recognised by isOfficialFart, which needs both the flag and the reserved author", () => {
    expect(isOfficialFart(docs["farts/official_galata-tower"])).toBe(true);
    expect(isOfficialFart({ is_official: true, author_user_id: "alice" })).toBe(false);
    expect(isOfficialFart({ author_user_id: OFFICIAL_AUTHOR_ID })).toBe(false);
    expect(isOfficialFart(undefined)).toBe(false);
  });

  it("retires with a soft removal", () => {
    expect(officialRemoval("TS")).toEqual({ is_removed: true, removed_reason: "OFFICIAL_RETIRED", updated_at: "TS" });
  });
});

describe("parseRemoveSlugs", () => {
  it("parses a comma list and is undefined without the flag", () => {
    expect(parseRemoveSlugs("a, b-2")).toEqual(["a", "b-2"]);
    expect(parseRemoveSlugs(undefined)).toBeUndefined();
  });
  it("rejects empty or malformed slugs", () => {
    expect(() => parseRemoveSlugs(",")).toThrow();
    expect(() => parseRemoveSlugs("ok,Not OK")).toThrow();
    expect(() => parseRemoveSlugs(Array.from({ length: 201 }, (_, i) => `s${i}`).join(","))).toThrow();
  });
});
