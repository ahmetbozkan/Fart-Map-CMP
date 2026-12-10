import { encodeGeohash, GEOHASH_PRECISION } from "../lib/location";
import { OFFICIAL_AUTHOR_ID } from "../lib/official";

export { OFFICIAL_AUTHOR_ID };

// "Fart Map Official" landmark markers (ADR-0023 cold start; explore-map decision 12). They are ordinary `farts`
// docs with `is_official: true` and the reserved author `OFFICIAL_AUTHOR_ID` (`lib/official.ts`), written only by
// the Admin SDK through `seed:official`. No real account sits behind the author, so no push, stats or profile exist
// for it. They mark places, not people, so the public doc carries the exact landmark point and there is no
// `private/location` (DataContracts §3.2, §6).

/** Each marker is one write; a batch holds 500. */
export const MAX_OFFICIAL_MARKERS = 200;
/** Same limit and unit (UTF-16 code units) as the client-written `description_text` (DataContracts §4 rule 11). */
export const MAX_OFFICIAL_TEXT = 500;
export const DEFAULT_OFFICIAL_FLAVOR = 3;
const OFFICIAL_INTENSITY = 0.55; // never 0 or 1: Node would store an integer (§3.2 says Float)
const SLUG = /^[a-z0-9-]{1,40}$/;

export interface OfficialMarker {
  /** Stable id part: the doc is `farts/official_<slug>`, so a re-run upserts the same marker. */
  slug: string;
  lat: number;
  lng: number;
  /** The joke shown on the marker sheet. */
  text: string;
  flavor: number;
}

export function officialFartId(slug: string): string {
  return `official_${slug}`;
}

/** Validates the owner's markers file (`{ "markers": [...] }`); errors name the slug once known. */
export function parseOfficialFile(parsed: unknown): OfficialMarker[] {
  const markers = (parsed as { markers?: unknown } | null)?.markers;
  if (!Array.isArray(markers)) throw new Error("official markers: `markers` must be an array");
  if (markers.length === 0) throw new Error("official markers: the file has no markers");
  if (markers.length > MAX_OFFICIAL_MARKERS) {
    throw new Error(`official markers: at most ${MAX_OFFICIAL_MARKERS} per file`);
  }
  const seen = new Set<string>();
  return markers.map((raw, index) => {
    const m = (raw ?? {}) as Record<string, unknown>;
    const label = typeof m.slug === "string" ? `"${m.slug}"` : `#${index + 1}`;
    if (typeof m.slug !== "string" || !SLUG.test(m.slug)) {
      throw new Error(`official marker ${label}: slug must match ${SLUG}`);
    }
    if (seen.has(m.slug)) throw new Error(`official marker ${label}: duplicate slug`);
    seen.add(m.slug);
    if (typeof m.lat !== "number" || !Number.isFinite(m.lat) || m.lat < -85 || m.lat > 85) {
      throw new Error(`official marker ${label}: lat must be within -85..85`);
    }
    if (typeof m.lng !== "number" || !Number.isFinite(m.lng) || m.lng < -180 || m.lng > 180) {
      throw new Error(`official marker ${label}: lng must be within -180..180`);
    }
    if (typeof m.text !== "string" || m.text.trim().length === 0 || m.text.length > MAX_OFFICIAL_TEXT) {
      throw new Error(`official marker ${label}: text must be 1..${MAX_OFFICIAL_TEXT} characters`);
    }
    const flavor = m.flavor ?? DEFAULT_OFFICIAL_FLAVOR;
    if (typeof flavor !== "number" || !Number.isInteger(flavor) || flavor < 1 || flavor > 5) {
      throw new Error(`official marker ${label}: flavor must be an integer 1..5`);
    }
    return { slug: m.slug, lat: m.lat, lng: m.lng, text: m.text.trim(), flavor };
  });
}

/**
 * The content fields of each official marker, keyed by doc path. Written with `set(..., { merge: true })`, so a
 * re-run updates the joke and position but never resets reactions, reports, moderation or retirement on an existing
 * marker: counters, visibility and `is_removed` are written only by [officialMarkerCreateFields] for a new doc. A
 * retired marker stays retired; bring a place back under a new slug.
 */
export function officialMarkerDocs<T>(
  markers: OfficialMarker[],
  options: { avatarId: string },
  serverTs: T,
): Record<string, Record<string, unknown>> {
  if (options.avatarId.length === 0) throw new Error("official markers need an avatar id");
  const docs: Record<string, Record<string, unknown>> = {};
  for (const marker of markers) {
    const fartId = officialFartId(marker.slug);
    docs[`farts/${fartId}`] = {
      fart_id: fartId,
      author_user_id: OFFICIAL_AUTHOR_ID,
      is_official: true,
      public_lat: marker.lat,
      public_lng: marker.lng,
      coarse_location_key: encodeGeohash(marker.lat, marker.lng, GEOHASH_PRECISION),
      avatar_id: options.avatarId,
      flavor_level: marker.flavor,
      intensity_value: OFFICIAL_INTENSITY,
      description_text: marker.text,
      updated_at: serverTs,
    };
  }
  return docs;
}

/** Fields only a brand-new official marker gets: PUBLIC and live, zeroed counters, and its timestamps. */
export function officialMarkerCreateFields<T>(nowMs: number, serverTs: T): Record<string, unknown> {
  return {
    visibility_mode: "PUBLIC",
    is_removed: false,
    timestamp_epoch_ms: nowMs,
    reaction_count: 0,
    reaction_breakdown: {},
    comment_count: 0,
    report_count: 0,
    is_hidden: false,
    created_at: serverTs,
  };
}

/** The update that retires an official marker: soft removal, like a user's delete, with its own audit reason. */
export function officialRemoval<T>(serverTs: T): Record<string, unknown> {
  return { is_removed: true, removed_reason: "OFFICIAL_RETIRED", updated_at: serverTs };
}

/** Parses `--remove a,b,c` into validated slugs; undefined when the flag is absent. */
export function parseRemoveSlugs(value: string | undefined): string[] | undefined {
  if (value === undefined) return undefined;
  const slugs = value.split(",").map((s) => s.trim()).filter((s) => s.length > 0);
  if (slugs.length === 0 || slugs.length > MAX_OFFICIAL_MARKERS || slugs.some((s) => !SLUG.test(s))) {
    throw new Error(`seed:official --remove needs 1..${MAX_OFFICIAL_MARKERS} comma-separated slugs`);
  }
  return slugs;
}
