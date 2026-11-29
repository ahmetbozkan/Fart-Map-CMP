import { describe, expect, it } from "vitest";
import { isNewActiveDay, utcDay } from "../src/lib/userStats";

describe("utcDay (STORY-01-07-04)", () => {
  it("is the UTC calendar day, whatever the local time zone", () => {
    expect(utcDay(Date.UTC(2026, 10, 29, 0, 0, 0))).toBe("2026-11-29");
    expect(utcDay(Date.UTC(2026, 10, 29, 23, 59, 59, 999))).toBe("2026-11-29");
    expect(utcDay(Date.UTC(2026, 10, 30, 0, 0, 0))).toBe("2026-11-30");
    expect(utcDay(Date.UTC(2027, 0, 1, 12))).toBe("2027-01-01");
  });
});

describe("isNewActiveDay", () => {
  it("counts the first day and later days, never the same or an earlier one", () => {
    expect(isNewActiveDay(undefined, "2026-11-29")).toBe(true);
    expect(isNewActiveDay("2026-11-28", "2026-11-29")).toBe(true);
    expect(isNewActiveDay("2026-11-29", "2026-11-29")).toBe(false);
    expect(isNewActiveDay("2026-11-30", "2026-11-29")).toBe(false);
    expect(isNewActiveDay("2026-12-31", "2027-01-01")).toBe(true);
  });
});
