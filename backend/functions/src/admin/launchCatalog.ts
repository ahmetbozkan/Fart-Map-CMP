import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { type CatalogItem, PRODUCT_ID, validateCatalog } from "./starterCatalog";

/** One `cosmetic_packs/{packId}` doc as stored, minus `updated_at` (DataContracts.md §3.13a). */
export interface CatalogPack {
  pack_id: string;
  name: string;
  description: string;
  item_ids: string[];
  store_product_id_android: string;
  store_product_id_ios: string;
  sort_order: number;
  is_active: boolean;
}

export interface LaunchCatalog {
  items: CatalogItem[];
  packs: CatalogPack[];
}

const PACK_ID = /^pack_[a-z0-9_]{1,59}$/;
const MIN_PACK_ITEMS = 2;

/** `backend/catalog/launch-catalog.json`; the same relative path works from `src/admin` and `lib/admin`. */
export const LAUNCH_CATALOG_PATH = resolve(__dirname, "../../../catalog/launch-catalog.json");

/** Reads and validates the paid launch catalog (STORY-01-06-01). Throws on any malformed item or pack. */
export function loadLaunchCatalog(path: string = LAUNCH_CATALOG_PATH): LaunchCatalog {
  const parsed = JSON.parse(readFileSync(path, "utf8")) as { items?: unknown; packs?: unknown };
  if (!Array.isArray(parsed.items)) throw new Error("launch catalog: `items` must be an array");
  if (!Array.isArray(parsed.packs)) throw new Error("launch catalog: `packs` must be an array");
  const items = assertLaunchItemsPaid(validateCatalog(parsed.items, "launch catalog"));
  return { items, packs: validatePacks(parsed.packs, items) };
}

/**
 * The launch file is paid items only, each with a description and both store product ids: a free item belongs in
 * the starter file, and a paid item without a product can never be bought.
 */
export function assertLaunchItemsPaid(items: CatalogItem[]): CatalogItem[] {
  for (const item of items) {
    const where = `launch catalog item ${item.item_id}`;
    if (item.is_free) throw new Error(`${where}: must be paid (free items belong in the starter catalog)`);
    if (!item.description) throw new Error(`${where}: missing description`);
    if (!item.store_product_id_android || !item.store_product_id_ios) {
      throw new Error(`${where}: missing store product id`);
    }
  }
  return items;
}

/**
 * Checks every pack field; each pack lists at least two distinct paid items of [items]. An active pack lists only
 * active items; a retired pack may keep retired ones (retire both in one edit).
 */
export function validatePacks(packs: unknown[], items: CatalogItem[]): CatalogPack[] {
  const byId = new Map(items.map((item) => [item.item_id, item]));
  const seen = new Set<string>();
  return packs.map((raw, index) => {
    const pack = raw as Partial<CatalogPack>;
    if (typeof pack.pack_id !== "string" || !PACK_ID.test(pack.pack_id)) {
      throw new Error(`launch catalog pack ${index}: bad pack_id`);
    }
    const where = `launch catalog pack ${pack.pack_id}`;
    if (seen.has(pack.pack_id)) throw new Error(`${where}: duplicate pack_id`);
    seen.add(pack.pack_id);
    if (typeof pack.name !== "string" || pack.name.length === 0) throw new Error(`${where}: missing name`);
    if (typeof pack.description !== "string" || pack.description.length === 0) {
      throw new Error(`${where}: missing description`);
    }
    for (const field of ["store_product_id_android", "store_product_id_ios"] as const) {
      const value = pack[field];
      if (typeof value !== "string" || !PRODUCT_ID.test(value)) throw new Error(`${where}: bad ${field}`);
    }
    if (typeof pack.sort_order !== "number" || !Number.isInteger(pack.sort_order)) {
      throw new Error(`${where}: sort_order must be an integer`);
    }
    if (typeof pack.is_active !== "boolean") throw new Error(`${where}: is_active must be a boolean`);
    const ids = pack.item_ids;
    if (!Array.isArray(ids) || ids.some((id) => typeof id !== "string")) {
      throw new Error(`${where}: item_ids must be an array of item ids`);
    }
    if (new Set(ids).size !== ids.length) throw new Error(`${where}: duplicate item in item_ids`);
    if (ids.length < MIN_PACK_ITEMS) throw new Error(`${where}: needs at least ${MIN_PACK_ITEMS} items`);
    for (const id of ids as string[]) {
      const item = byId.get(id);
      if (!item) throw new Error(`${where}: unknown item ${id}`);
      if (item.is_free) throw new Error(`${where}: item ${id} must be paid`);
      if (pack.is_active && !item.is_active) throw new Error(`${where}: active pack lists retired item ${id}`);
    }
    return {
      pack_id: pack.pack_id,
      name: pack.name,
      description: pack.description,
      item_ids: [...(ids as string[])],
      store_product_id_android: pack.store_product_id_android as string,
      store_product_id_ios: pack.store_product_id_ios as string,
      sort_order: pack.sort_order,
      is_active: pack.is_active,
    };
  });
}

/**
 * Cross-file checks: no item id in both files, and every store product id (items and packs, both platforms) maps
 * to exactly one grant. The same id on Android and iOS for one item or pack is expected.
 */
export function assertCatalogConsistent(starter: CatalogItem[], launch: LaunchCatalog): void {
  const starterIds = new Set(starter.map((item) => item.item_id));
  for (const item of launch.items) {
    if (starterIds.has(item.item_id)) throw new Error(`catalog: item ${item.item_id} is in both catalog files`);
  }
  const owners = new Map<string, string>();
  const claim = (productId: string | undefined, owner: string): void => {
    if (productId === undefined) return;
    const previous = owners.get(productId);
    if (previous !== undefined && previous !== owner) {
      throw new Error(`catalog: store product ${productId} is used by both ${previous} and ${owner}`);
    }
    owners.set(productId, owner);
  };
  for (const item of [...starter, ...launch.items]) {
    claim(item.store_product_id_android, item.item_id);
    claim(item.store_product_id_ios, item.item_id);
  }
  for (const pack of launch.packs) {
    claim(pack.store_product_id_android, pack.pack_id);
    claim(pack.store_product_id_ios, pack.pack_id);
  }
}

/** Firestore pack docs keyed by path, each stamped with [updatedAt] (a server timestamp when seeding). */
export function packDocs<T>(packs: CatalogPack[], updatedAt: T): Record<string, CatalogPack & { updated_at: T }> {
  const docs: Record<string, CatalogPack & { updated_at: T }> = {};
  for (const pack of packs) docs[`cosmetic_packs/${pack.pack_id}`] = { ...pack, updated_at: updatedAt };
  return docs;
}
