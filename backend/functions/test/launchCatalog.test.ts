import { describe, expect, it } from "vitest";
import {
  type CatalogPack, assertCatalogConsistent, assertLaunchItemsPaid, loadLaunchCatalog, packDocs, validatePacks,
} from "../src/admin/launchCatalog";
import { type CatalogItem, loadStarterCatalog, validateCatalog } from "../src/admin/starterCatalog";

describe("launch catalog (backend/catalog/launch-catalog.json, ADR-0024 §2)", () => {
  const starter = loadStarterCatalog();
  const launch = loadLaunchCatalog();
  const all = [...starter, ...launch.items];
  const count = (type: string, free: boolean): number =>
    all.filter((item) => item.type === type && item.is_free === free && item.is_active).length;

  it("meets the launch sizes: 2 free + 8 paid avatars, 3 free + 9 paid sounds, 3 packs", () => {
    expect(count("AVATAR", true)).toBeGreaterThanOrEqual(2);
    expect(count("AVATAR", false)).toBeGreaterThanOrEqual(8);
    expect(count("SOUND", true)).toBeGreaterThanOrEqual(3);
    expect(count("SOUND", false)).toBeGreaterThanOrEqual(9);
    expect(launch.packs.length).toBeGreaterThanOrEqual(3);
    for (const pack of launch.packs) expect(pack.item_ids.length).toBeGreaterThanOrEqual(2);
  });

  it("has the starter pack, and no item sits in two packs (store decision 6)", () => {
    const starterPack = launch.packs.find((pack) => pack.pack_id === "pack_starter");
    expect(starterPack?.item_ids).toEqual(["avatar_chef_chili", "sound_startled_duck", "sound_drumroll"]);
    expect(starterPack?.is_active).toBe(true);
    const packed = launch.packs.flatMap((pack) => pack.item_ids);
    expect(new Set(packed).size).toBe(packed.length);
  });

  it("is paid, ad-unlockable, and consistent with the starter file", () => {
    expect(launch.items.every((item) => !item.is_free && item.rewarded_unlockable)).toBe(true);
    expect(() => assertCatalogConsistent(starter, launch)).not.toThrow();
  });

  it("uses asset_ref == item_id and product id == item id (or pack id)", () => {
    for (const item of launch.items) {
      expect(item.asset_ref).toBe(item.item_id);
      expect(item.store_product_id_android).toBe(item.item_id);
      expect(item.store_product_id_ios).toBe(item.item_id);
    }
    for (const pack of launch.packs) {
      expect(pack.store_product_id_android).toBe(pack.pack_id);
      expect(pack.store_product_id_ios).toBe(pack.pack_id);
    }
  });

  it("keys pack docs by pack_id and stamps updated_at; same input, same paths", () => {
    const docs = packDocs(launch.packs, "now");
    expect(Object.keys(docs).sort()).toEqual(launch.packs.map((pack) => `cosmetic_packs/${pack.pack_id}`).sort());
    for (const [path, data] of Object.entries(docs)) {
      expect(path).toBe(`cosmetic_packs/${data.pack_id}`);
      expect(data.updated_at).toBe("now");
    }
    expect(Object.keys(packDocs(launch.packs, "later"))).toEqual(Object.keys(docs));
  });
});

const paid: CatalogItem = {
  item_id: "avatar_x", type: "AVATAR", name: "X", description: "An x.", asset_ref: "avatar_x", is_free: false,
  store_product_id_android: "avatar_x", store_product_id_ios: "avatar_x", rewarded_unlockable: true,
  sort_order: 100, is_active: true,
};
const paidSound: CatalogItem = {
  ...paid, item_id: "sound_y", type: "SOUND", asset_ref: "sound_y",
  store_product_id_android: "sound_y", store_product_id_ios: "sound_y",
};
const pack: CatalogPack = {
  pack_id: "pack_z", name: "Z", description: "A z.", item_ids: ["avatar_x", "sound_y"],
  store_product_id_android: "pack_z", store_product_id_ios: "pack_z", sort_order: 10, is_active: true,
};

describe("assertLaunchItemsPaid", () => {
  it("passes paid items with description and product ids", () => {
    expect(assertLaunchItemsPaid([paid])).toEqual([paid]);
  });

  it("refuses a free item, a missing description or product id, naming the item", () => {
    expect(() => assertLaunchItemsPaid([{ ...paid, is_free: true }])).toThrow(/avatar_x: must be paid/);
    expect(() => assertLaunchItemsPaid([{ ...paid, description: undefined }])).toThrow(/avatar_x: missing description/);
    expect(() => assertLaunchItemsPaid([{ ...paid, store_product_id_ios: undefined }])).toThrow(/avatar_x: missing store/);
    expect(() => assertLaunchItemsPaid([{ ...paid, store_product_id_android: undefined }])).toThrow(/avatar_x/);
  });
});

describe("validateCatalog optional fields", () => {
  it("rejects an empty description or a malformed product id, naming the item", () => {
    expect(() => validateCatalog([{ ...paid, description: "" }], "launch catalog")).toThrow(/avatar_x: description/);
    expect(() => validateCatalog([{ ...paid, store_product_id_ios: "Bad Id" }])).toThrow(/avatar_x: bad store_product_id_ios/);
    expect(() => validateCatalog([{ ...paid, store_product_id_android: 7 }])).toThrow(/avatar_x: bad store_product_id_android/);
  });

  it("keeps the optional fields when present", () => {
    expect(validateCatalog([paid])).toEqual([paid]);
  });
});

describe("validatePacks", () => {
  const items = [paid, paidSound];

  it("accepts a well-formed pack mixing avatars and sounds", () => {
    expect(validatePacks([pack], items)).toEqual([pack]);
  });

  it("refuses bad, duplicate or incomplete packs, naming the pack", () => {
    expect(() => validatePacks([{ ...pack, pack_id: "royal" }], items)).toThrow(/pack 0: bad pack_id/);
    expect(() => validatePacks([pack, pack], items)).toThrow(/pack_z: duplicate/);
    expect(() => validatePacks([{ ...pack, name: "" }], items)).toThrow(/pack_z: missing name/);
    expect(() => validatePacks([{ ...pack, description: "" }], items)).toThrow(/pack_z: missing description/);
    expect(() => validatePacks([{ ...pack, store_product_id_ios: undefined }], items)).toThrow(/pack_z: bad store/);
    expect(() => validatePacks([{ ...pack, sort_order: 1.5 }], items)).toThrow(/pack_z: sort_order/);
    expect(() => validatePacks([{ ...pack, is_active: "yes" }], items)).toThrow(/pack_z: is_active/);
  });

  it("refuses unknown, free, inactive, duplicate or too few items", () => {
    expect(() => validatePacks([{ ...pack, item_ids: ["avatar_x", "nope"] }], items)).toThrow(/pack_z: unknown item nope/);
    const free = { ...paidSound, is_free: true };
    expect(() => validatePacks([pack], [paid, free])).toThrow(/pack_z: item sound_y must be paid/);
    const inactive = { ...paidSound, is_active: false };
    expect(() => validatePacks([pack], [paid, inactive])).toThrow(/pack_z: active pack lists retired item sound_y/);
    expect(() => validatePacks([{ ...pack, item_ids: ["avatar_x", "avatar_x"] }], items)).toThrow(/pack_z: duplicate item/);
    expect(() => validatePacks([{ ...pack, item_ids: ["avatar_x"] }], items)).toThrow(/pack_z: needs at least 2/);
    expect(() => validatePacks([{ ...pack, item_ids: "avatar_x" }], items)).toThrow(/pack_z: item_ids/);
  });

  it("lets a retired pack keep retired items (retire both in one edit)", () => {
    const retiredItems = [{ ...paid, is_active: false }, paidSound];
    const retiredPack = { ...pack, is_active: false };
    expect(validatePacks([retiredPack], retiredItems)).toEqual([retiredPack]);
  });
});

describe("assertCatalogConsistent", () => {
  const starterItem: CatalogItem = {
    item_id: "avatar_free", type: "AVATAR", name: "F", asset_ref: "avatar_free", is_free: true,
    rewarded_unlockable: false, sort_order: 10, is_active: true,
  };

  it("accepts disjoint files with one product per grant", () => {
    expect(() => assertCatalogConsistent([starterItem], { items: [paid, paidSound], packs: [pack] })).not.toThrow();
  });

  it("refuses an id in both files", () => {
    expect(() => assertCatalogConsistent([{ ...starterItem, item_id: "avatar_x" }], { items: [paid], packs: [] }))
      .toThrow(/avatar_x is in both/);
  });

  it("refuses a product id used by two grants", () => {
    const clash = { ...paidSound, store_product_id_ios: "avatar_x" };
    expect(() => assertCatalogConsistent([], { items: [paid, clash], packs: [] })).toThrow(/avatar_x is used by both/);
    const packClash = { ...pack, store_product_id_android: "sound_y" };
    expect(() => assertCatalogConsistent([], { items: [paid, paidSound], packs: [packClash] }))
      .toThrow(/sound_y is used by both sound_y and pack_z/);
  });
});
