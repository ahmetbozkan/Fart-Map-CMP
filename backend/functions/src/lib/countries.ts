import { readFileSync } from "node:fs";
import { join } from "node:path";

/**
 * Country of a point from the bundled Natural Earth borders (my-profile decision 18; built by
 * `scripts/buildCountryBorders.js`, copied next to the compiled code by `npm run build`).
 * - Returns the ISO 3166-1 alpha-2 code, or null at sea or inside a breakaway/disputed area (neutral, owner 2026-12-14).
 * - Run on the fuzzed public point only; a fart within ~1 km of a border may land in the neighbour (accepted).
 * - 1:50m coastlines are generalized (Manhattan, Istanbul or Lisbon fall "at sea"), and the fuzz can push a beach log
 *   offshore, so a point in no shape takes the nearest shape within [COAST_KM]; when that shape is a disputed area, no
 *   country. Open ocean stays null.
 * - The file (~1.7 MB) is read on first use, so functions that never ask pay nothing at cold start.
 */

type Ring = [number, number][];
type Polygon = Ring[];
interface Shape { bbox: [number, number, number, number]; polygons: Polygon[] }
interface CountryShape extends Shape { code: string }
export interface Borders { countries: CountryShape[]; disputed: Shape[] }

/** How far offshore a point still belongs to the nearest coast. */
export const COAST_KM = 20;
const KM_PER_DEG_LAT = 110.57;
const KM_PER_DEG_LNG = 111.32;

let cached: Borders | null = null;

function borders(): Borders {
  cached ??= JSON.parse(readFileSync(join(__dirname, "../data/country-borders.json"), "utf8")) as Borders;
  return cached;
}

/** Even-odd ray cast on one ring of [lng, lat]. */
function inRing(ring: Ring, lng: number, lat: number): boolean {
  let inside = false;
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const [xi, yi] = ring[i];
    const [xj, yj] = ring[j];
    if ((yi > lat) !== (yj > lat) && lng < ((xj - xi) * (lat - yi)) / (yj - yi) + xi) inside = !inside;
  }
  return inside;
}

/** Inside the outer ring and outside every hole. */
function inPolygon(polygon: Polygon, lng: number, lat: number): boolean {
  if (polygon.length === 0 || !inRing(polygon[0], lng, lat)) return false;
  return !polygon.slice(1).some((hole) => inRing(hole, lng, lat));
}

function inShape(shape: Shape, lng: number, lat: number): boolean {
  const [minLng, minLat, maxLng, maxLat] = shape.bbox;
  if (lng < minLng || lng > maxLng || lat < minLat || lat > maxLat) return false;
  return shape.polygons.some((polygon) => inPolygon(polygon, lng, lat));
}

/** Distance in km from the point to segment a–b, in a local equirectangular projection (fine at <= tens of km). */
function segmentKm(lng: number, lat: number, a: [number, number], b: [number, number]): number {
  const kx = KM_PER_DEG_LNG * Math.cos((lat * Math.PI) / 180);
  const ax = (a[0] - lng) * kx, ay = (a[1] - lat) * KM_PER_DEG_LAT;
  const bx = (b[0] - lng) * kx, by = (b[1] - lat) * KM_PER_DEG_LAT;
  const dx = bx - ax, dy = by - ay;
  const len2 = dx * dx + dy * dy;
  const t = len2 === 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / len2));
  return Math.hypot(ax + t * dx, ay + t * dy);
}

/** Nearest edge distance from the point to [shape] in km, or Infinity when its bbox is farther than [COAST_KM]. */
function shapeKm(shape: Shape, lng: number, lat: number): number {
  const [minLng, minLat, maxLng, maxLat] = shape.bbox;
  const padLat = COAST_KM / KM_PER_DEG_LAT;
  const padLng = COAST_KM / (KM_PER_DEG_LNG * Math.max(0.01, Math.cos((lat * Math.PI) / 180)));
  if (lng < minLng - padLng || lng > maxLng + padLng || lat < minLat - padLat || lat > maxLat + padLat) return Infinity;
  let best = Infinity;
  for (const polygon of shape.polygons) for (const ring of polygon) {
    for (let i = 1; i < ring.length; i++) best = Math.min(best, segmentKm(lng, lat, ring[i - 1], ring[i]));
  }
  return best;
}

/** ISO alpha-2 code of the country at [lat]/[lng], or null (open sea, disputed, invalid input). */
export function countryAt(lat: number, lng: number, data: Borders = borders()): string | null {
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
  if (data.disputed.some((shape) => inShape(shape, lng, lat))) return null;
  const inside = data.countries.find((shape) => inShape(shape, lng, lat));
  if (inside) return inside.code;

  let nearest: { code: string | null; km: number } = { code: null, km: COAST_KM };
  for (const shape of data.disputed) {
    const km = shapeKm(shape, lng, lat);
    if (km <= nearest.km) nearest = { code: null, km };
  }
  for (const shape of data.countries) {
    const km = shapeKm(shape, lng, lat);
    if (km < nearest.km) nearest = { code: shape.code, km };
  }
  return nearest.code;
}
