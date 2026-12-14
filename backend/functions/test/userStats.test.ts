import { describe, expect, it } from "vitest";
import {
  isNewActiveDay, isValidTimeZone, localDay, nextDay, nextStreak, STREAK_BACKDATE_MS, streakInstant, utcDay,
} from "../src/lib/userStats";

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

describe("nextDay / nextStreak (my-profile decisions 3-5)", () => {
  const empty = { current: 0, best: 0, lastDay: null };

  it("steps over month and year ends and leap days", () => {
    expect(nextDay("2026-11-30")).toBe("2026-12-01");
    expect(nextDay("2026-12-31")).toBe("2027-01-01");
    expect(nextDay("2028-02-28")).toBe("2028-02-29");
  });

  it("starts at 1, ignores the same or an earlier day, extends the next day, restarts after a gap, keeps best", () => {
    const first = nextStreak(empty, "2026-12-30");
    expect(first).toEqual({ current: 1, best: 1, lastDay: "2026-12-30" });
    expect(nextStreak(first, "2026-12-30")).toBe(first);
    expect(nextStreak(first, "2026-12-29")).toBe(first);
    const second = nextStreak(nextStreak(first, "2026-12-31"), "2027-01-01");
    expect(second).toEqual({ current: 3, best: 3, lastDay: "2027-01-01" });
    expect(nextStreak(second, "2027-01-03")).toEqual({ current: 1, best: 3, lastDay: "2027-01-03" });
  });
});

describe("localDay / isValidTimeZone (my-profile decision 16)", () => {
  const LATE_UTC = Date.UTC(2026, 11, 14, 23, 30);

  it("uses the zone's calendar day on both sides of the date line", () => {
    expect(localDay(LATE_UTC, "Europe/Istanbul")).toBe("2026-12-15");
    expect(localDay(LATE_UTC, "Pacific/Kiritimati")).toBe("2026-12-15");
    expect(localDay(Date.UTC(2026, 11, 15, 2), "America/New_York")).toBe("2026-12-14");
    expect(localDay(Date.UTC(2026, 11, 15, 2), "Pacific/Pago_Pago")).toBe("2026-12-14");
  });

  it("falls back to UTC for a missing, unknown or malformed zone", () => {
    for (const zone of [undefined, null, "", "Mars/Olympus_Mons", 42, "x".repeat(65)]) {
      expect(isValidTimeZone(zone)).toBe(false);
      expect(localDay(LATE_UTC, zone)).toBe("2026-12-14");
    }
    expect(isValidTimeZone("UTC")).toBe(true);
  });
});

describe("streakInstant (my-profile decision 23)", () => {
  const server = Date.UTC(2026, 11, 16, 9);

  it("uses the fart's own time within the 48 h before the server saw it", () => {
    expect(streakInstant(server - 30 * 3_600_000, server)).toBe(server - 30 * 3_600_000);
  });

  it("clamps older or future client times, and falls back to the server time when missing", () => {
    expect(streakInstant(server - 5 * 86_400_000, server)).toBe(server - STREAK_BACKDATE_MS);
    expect(streakInstant(server + 3_600_000, server)).toBe(server);
    expect(streakInstant(undefined, server)).toBe(server);
    expect(streakInstant(Number.NaN, server)).toBe(server);
  });
});
