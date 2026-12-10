import { describe, expect, it } from "vitest";
import { OFFICIAL_AUTHOR_ID } from "../src/lib/official";
import { countable, dayRange, regionCellFields, regionCountsFromFarts, regionDeltas, staleDays } from "../src/lib/regionCounts";

const NOW = Date.parse("2026-12-10T12:00:00Z");
const DAY = 24 * 60 * 60 * 1000;
const at = (ms: number) => ({ toMillis: () => ms });
const fart = (overrides: Record<string, unknown> = {}) => ({
  author_user_id: "alice", visibility_mode: "PUBLIC", is_hidden: false, is_removed: false,
  coarse_location_key: "sxk97b", timestamp_epoch_ms: NOW - 60_000, created_at: at(NOW - 60_000), ...overrides,
});
const flat = (deltas: ReturnType<typeof regionDeltas>) =>
  Object.fromEntries([...deltas].map(([cell, days]) => [cell, Object.fromEntries(days)]));

describe("countable (explore-map decision 13)", () => {
  it("counts a visible PUBLIC fart", () => expect(countable(fart())).toBe(true));
  it.each([
    ["FOLLOWERS", { visibility_mode: "FOLLOWERS" }],
    ["PRIVATE", { visibility_mode: "PRIVATE" }],
    ["unknown visibility", { visibility_mode: "WHATEVER" }],
    ["hidden", { is_hidden: true }],
    ["removed", { is_removed: true }],
    ["official", { is_official: true, author_user_id: OFFICIAL_AUTHOR_ID }],
    ["a bad key", { coarse_location_key: "sxk9" }],
    ["no server created_at yet", { created_at: undefined }],
    ["a non-timestamp created_at", { created_at: 12345 }],
  ])("skips %s", (_name, overrides) => expect(countable(fart(overrides))).toBe(false));
  it("skips a missing doc", () => expect(countable(undefined)).toBe(false));
});

describe("regionDeltas", () => {
  it("adds one per level on create", () => {
    expect(flat(regionDeltas(undefined, fart(), NOW))).toEqual({ sxk: { "2026-12-10": 1 }, sxk9: { "2026-12-10": 1 } });
  });

  it("removes one per level when a fart is hidden, removed, made non-public or deleted", () => {
    const expected = { sxk: { "2026-12-10": -1 }, sxk9: { "2026-12-10": -1 } };
    expect(flat(regionDeltas(fart(), fart({ is_hidden: true }), NOW))).toEqual(expected);
    expect(flat(regionDeltas(fart(), fart({ is_removed: true }), NOW))).toEqual(expected);
    expect(flat(regionDeltas(fart(), fart({ visibility_mode: "FOLLOWERS" }), NOW))).toEqual(expected);
    expect(flat(regionDeltas(fart(), undefined, NOW))).toEqual(expected);
  });

  it("is empty for an unrelated update", () => {
    expect(regionDeltas(fart(), fart({ reaction_count: 3 }), NOW).size).toBe(0);
  });

  it("moves the count when the projection correction changes the key", () => {
    expect(flat(regionDeltas(fart(), fart({ coarse_location_key: "sxk3bb" }), NOW)))
      .toEqual({ sxk9: { "2026-12-10": -1 }, sxk3: { "2026-12-10": 1 } });
    expect(flat(regionDeltas(fart(), fart({ coarse_location_key: "sxm0bb" }), NOW))).toEqual({
      sxk: { "2026-12-10": -1 }, sxk9: { "2026-12-10": -1 }, sxm: { "2026-12-10": 1 }, sxm0: { "2026-12-10": 1 },
    });
  });

  it("skips days outside the kept window on both sides", () => {
    expect(regionDeltas(undefined, fart({ created_at: at(NOW - 9 * DAY) }), NOW).size).toBe(0);
    expect(regionDeltas(fart({ created_at: at(NOW - 9 * DAY) }), undefined, NOW).size).toBe(0);
    expect(regionDeltas(undefined, fart({ created_at: at(NOW + 3 * DAY) }), NOW).size).toBe(0);
    expect(regionDeltas(undefined, fart({ created_at: at(NOW - 7 * DAY) }), NOW).size).toBe(2);
  });

  it("buckets by the server's created_at UTC day, never the client-picked fart time", () => {
    expect(flat(regionDeltas(undefined, fart({ created_at: at(Date.parse("2026-12-08T23:59:00Z")) }), NOW)).sxk)
      .toEqual({ "2026-12-08": 1 });
    expect(flat(regionDeltas(undefined, fart({ timestamp_epoch_ms: NOW - 5 * DAY }), NOW)).sxk)
      .toEqual({ "2026-12-10": 1 });
  });
});

describe("dayRange, staleDays, regionCellFields", () => {
  it("keeps today and the 7 days before, plus tomorrow", () => {
    expect(dayRange(NOW)).toEqual({ oldest: "2026-12-03", newest: "2026-12-11" });
  });

  it("marks old, zero and negative days stale", () => {
    expect(staleDays({ "2026-12-02": 4, "2026-12-03": 1, "2026-12-09": 0, "2026-12-10": -1, "2026-12-11": 2 }, NOW))
      .toEqual(["2026-12-02", "2026-12-09", "2026-12-10"]);
    expect(staleDays(undefined, NOW)).toEqual([]);
  });

  it("gives the cell level and centre", () => {
    const f = regionCellFields("sxk9");
    expect(f).toMatchObject({ level: 4, cell: "sxk9" });
    expect(f.center_lat).toBeGreaterThan(40);
    expect(f.center_lat).toBeLessThan(42);
  });
});

describe("regionCountsFromFarts (backfill)", () => {
  it("sums countable farts in the window per cell and day, skipping the rest", () => {
    const totals = regionCountsFromFarts([
      fart(), fart(), fart({ created_at: at(NOW - DAY) }), fart({ is_hidden: true }),
      fart({ created_at: at(NOW - 20 * DAY) }), fart({ coarse_location_key: "u33dbb" }),
    ], NOW);
    expect(flat(totals)).toEqual({
      sxk: { "2026-12-10": 2, "2026-12-09": 1 }, sxk9: { "2026-12-10": 2, "2026-12-09": 1 },
      u33: { "2026-12-10": 1 }, u33d: { "2026-12-10": 1 },
    });
  });
});
