import { geohashBounds } from "./location";
import { isOfficialFart } from "./official";
import { utcDay } from "./userStats";

/**
 * Regional activity counts for the zoomed-out map (ADR-0023 "aggregated regional counts"; explore-map decision 13).
 * `region_counts/{cell}` holds per-UTC-day counts of countable farts for a geohash cell at two levels; the client sums
 * the last [WINDOW_DAYS] days. Pure, so the trigger and the prune job share one definition.
 */
export const REGION_LEVELS = [3, 4] as const;
/** The client shows "this week": today plus the 6 days before it. The prune job keeps one spare day. */
export const WINDOW_DAYS = 7;
const DAY_MS = 24 * 60 * 60 * 1000;
/** Days older than this are never touched again; the prune job deletes them. */
export const KEEP_DAYS = WINDOW_DAYS + 1;
const GEOHASH_6 = /^[0-9b-hjkmnp-z]{6}$/;

export type FartFields = Record<string, unknown> | undefined;

/** A fart counts when anyone may see it on the public map: PUBLIC, visible, not removed, and not an official marker. */
export function countable(fart: FartFields): boolean {
  return fart !== undefined
    && fart.visibility_mode === "PUBLIC"
    && fart.is_hidden === false
    && fart.is_removed === false
    && !isOfficialFart(fart)
    && typeof fart.coarse_location_key === "string" && GEOHASH_6.test(fart.coarse_location_key)
    && createdMs(fart) !== undefined;
}

/**
 * The day a fart is counted on comes from the server-set `created_at`, never the client-picked
 * `timestamp_epoch_ms`, so nobody can pile counts onto a chosen day. Undefined until the server timestamp resolves.
 */
function createdMs(fart: Record<string, unknown>): number | undefined {
  const created = fart.created_at as { toMillis?: unknown } | undefined;
  if (created === undefined || created === null || typeof created.toMillis !== "function") return undefined;
  const ms = (created.toMillis as () => number).call(created);
  return Number.isFinite(ms) ? ms : undefined;
}

/** The oldest day still written to, and the newest allowed (one day ahead absorbs clock skew at midnight). */
export function dayRange(nowMs: number): { oldest: string; newest: string } {
  return { oldest: utcDay(nowMs - (KEEP_DAYS - 1) * DAY_MS), newest: utcDay(nowMs + DAY_MS) };
}

/** `region_counts` doc id → `day` → delta. */
export type RegionDeltas = Map<string, Map<string, number>>;

function add(deltas: RegionDeltas, fart: FartFields, sign: 1 | -1, range: { oldest: string; newest: string }): void {
  if (!countable(fart)) return;
  const day = utcDay(createdMs(fart!)!);
  if (day < range.oldest || day > range.newest) return;
  const key = fart!.coarse_location_key as string;
  for (const level of REGION_LEVELS) {
    const cell = key.slice(0, level);
    const days = deltas.get(cell) ?? new Map<string, number>();
    const next = (days.get(day) ?? 0) + sign;
    if (next === 0) days.delete(day);
    else days.set(day, next);
    if (days.size === 0) deltas.delete(cell);
    else deltas.set(cell, days);
  }
}

/**
 * What one fart write changes: −1 where [before] counted, +1 where [after] counts. Covers create, delete, the
 * projection correction (a new key), hiding, removal and visibility changes in one rule. Days outside [dayRange]
 * are skipped on both sides, so a late removal never drives a pruned day negative.
 */
export function regionDeltas(before: FartFields, after: FartFields, nowMs: number): RegionDeltas {
  const range = dayRange(nowMs);
  const deltas: RegionDeltas = new Map();
  add(deltas, before, -1, range);
  add(deltas, after, 1, range);
  return deltas;
}

/** The static fields of a `region_counts` doc: its level, cell and the cell's centre for drawing the bubble. */
export function regionCellFields(cell: string): { level: number; cell: string; center_lat: number; center_lng: number } {
  const b = geohashBounds(cell);
  return { level: cell.length, cell, center_lat: (b.latMin + b.latMax) / 2, center_lng: (b.lngMin + b.lngMax) / 2 };
}

/** The day keys the prune job deletes: older than [dayRange]'s oldest day, or no longer positive. */
export function staleDays(days: Record<string, unknown> | undefined, nowMs: number): string[] {
  const { oldest } = dayRange(nowMs);
  return Object.entries(days ?? {})
    .filter(([day, count]) => day < oldest || typeof count !== "number" || count <= 0)
    .map(([day]) => day);
}

/**
 * Recomputes every cell's days from scratch: the counts the trigger would hold had it seen each of [farts] created
 * (same window and rule). Used by the one-off `backfill:regionCounts` repair, never by the trigger.
 */
export function regionCountsFromFarts(farts: Iterable<FartFields>, nowMs: number): RegionDeltas {
  const range = dayRange(nowMs);
  const totals: RegionDeltas = new Map();
  for (const fart of farts) add(totals, fart, 1, range);
  return totals;
}
