/**
 * "Fart Map Official" landmark markers (ADR-0023 cold start; explore-map decision 12): `farts` docs with
 * `is_official: true` and this reserved author, written only by the Admin SDK (`admin/seedOfficial.ts`).
 * Shared by the triggers that treat them differently (no re-fuzz, no auto-hide, not counted per region).
 */
export const OFFICIAL_AUTHOR_ID = "fart_map_official";

/** True for a doc the seed script wrote: the flag alone is not enough, the reserved author must match too. */
export function isOfficialFart(doc: { is_official?: unknown; author_user_id?: unknown } | undefined): boolean {
  return doc?.is_official === true && doc.author_user_id === OFFICIAL_AUTHOR_ID;
}
