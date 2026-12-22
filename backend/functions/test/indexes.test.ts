import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

// The emulator does not enforce composite indexes, so a wrong firestore.indexes.json would only show up after the
// dev deploy (FAILED_PRECONDITION on the map). These are the shapes FirestoreMapFartRepository sends (STORY-01-03-03):
// equality filters first, then the coarse_location_key range.
interface IndexField { fieldPath: string; order?: string }
interface Index { collectionGroup: string; queryScope: string; fields: IndexField[] }

interface OverrideIndex { order?: string; arrayConfig?: string; queryScope: string }
interface FieldOverride { collectionGroup: string; fieldPath: string; ttl?: boolean; indexes: OverrideIndex[] }

const file = resolve(__dirname, "../../firestore.indexes.json");
const config = JSON.parse(readFileSync(file, "utf8")) as { indexes: Index[]; fieldOverrides: FieldOverride[] };
const indexes = config.indexes;
const override = (group: string, field: string) =>
  config.fieldOverrides.find((o) => o.collectionGroup === group && o.fieldPath === field);

const shape = (index: Index) => index.fields.map((f) => `${f.fieldPath}:${f.order}`);

describe("firestore.indexes.json: map queries", () => {
  it.each([
    ["public cells", ["visibility_mode", "is_hidden", "is_removed", "coarse_location_key"]],
    ["Mine cells", ["author_user_id", "is_removed", "coarse_location_key"]],
  ])("has the %s index", (_name, fields) => {
    const expected = fields.map((f) => `${f}:ASCENDING`);
    const match = indexes.find((index) =>
      index.collectionGroup === "farts" && index.queryScope === "COLLECTION"
      && JSON.stringify(shape(index)) === JSON.stringify(expected));
    expect(match, `missing farts index ${expected.join(", ")}`).toBeDefined();
  });
});

describe("firestore.indexes.json: nearby query (STORY-01-07-06)", () => {
  it("has the Social tab's public cells, newest first index", () => {
    const expected = [
      "visibility_mode:ASCENDING", "is_hidden:ASCENDING", "is_removed:ASCENDING",
      "coarse_location_key:ASCENDING", "timestamp_epoch_ms:DESCENDING",
    ];
    const match = indexes.find((index) =>
      index.collectionGroup === "farts" && index.queryScope === "COLLECTION"
      && JSON.stringify(shape(index)) === JSON.stringify(expected));
    expect(match, `missing farts index ${expected.join(", ")}`).toBeDefined();
  });
});

describe("firestore.indexes.json: account deletion (STORY-01-07-03)", () => {
  // Only the collection-group index: clients never query reactions (the rules allow single-doc gets only), so the
  // collection-scope single-field indexes would cost writes for nothing.
  it("indexes reactions.user_id for the collection-group query only", () => {
    const scopes = override("reactions", "user_id")?.indexes.map((i) => `${i.queryScope}:${i.order ?? i.arrayConfig}`);
    expect(scopes).toEqual(["COLLECTION_GROUP:ASCENDING"]);
  });

  it("expires account_deletions markers through a TTL policy", () => {
    expect(override("account_deletions", "expire_at")?.ttl).toBe(true);
  });

  it("expires reaction push windows through a TTL policy (fart-detail decision 14)", () => {
    expect(override("reaction_push_windows", "expire_at")?.ttl).toBe(true);
  });

  it("expires rewarded-ad unlock tokens through a TTL policy (monetization-plumbing chunk 3)", () => {
    expect(override("tokens", "expires_at")?.ttl).toBe(true);
  });
});

describe("firestore.indexes.json: push tokens (STORY-01-08-03)", () => {
  // onDeviceWritten finds every device doc holding a token across users; nothing queries devices by token per user.
  it("indexes devices.fcm_token for the collection-group query only", () => {
    const scopes = override("devices", "fcm_token")?.indexes.map((i) => `${i.queryScope}:${i.order ?? i.arrayConfig}`);
    expect(scopes).toEqual(["COLLECTION_GROUP:ASCENDING"]);
  });
});

describe("firestore.indexes.json: region counts (explore-map decision 13)", () => {
  // Day keys are dynamic map keys read by doc id only; indexing them would cost writes for nothing.
  it("does not index region_counts.days", () => {
    expect(override("region_counts", "days")?.indexes).toEqual([]);
  });
});

describe("firestore.indexes.json: my farts history (my-profile decision 20)", () => {
  it("has the author's farts, newest first index", () => {
    const expected = ["author_user_id:ASCENDING", "is_removed:ASCENDING", "timestamp_epoch_ms:DESCENDING"];
    const match = indexes.find((index) =>
      index.collectionGroup === "farts" && index.queryScope === "COLLECTION"
      && JSON.stringify(shape(index)) === JSON.stringify(expected));
    expect(match, "missing my-farts history index").toBeDefined();
  });
});

describe("firestore.indexes.json: follow graph (follow-graph chunk 3)", () => {
  it("has the followers fan-out index (to_user_id, status, from_user_id)", () => {
    const expected = ["to_user_id:ASCENDING", "status:ASCENDING", "from_user_id:ASCENDING"];
    const match = indexes.find((index) => index.collectionGroup === "follow_relationships"
      && JSON.stringify(shape(index)) === JSON.stringify(expected));
    expect(match, "missing follow_relationships followers index").toBeDefined();
  });

  it("has the Friends backfill index (an author's eligible farts, newest first)", () => {
    const expected = [
      "author_user_id:ASCENDING", "is_hidden:ASCENDING", "is_removed:ASCENDING", "visibility_mode:ASCENDING",
      "timestamp_epoch_ms:DESCENDING",
    ];
    const match = indexes.find((index) => index.collectionGroup === "farts"
      && JSON.stringify(shape(index)) === JSON.stringify(expected));
    expect(match, "missing farts backfill index").toBeDefined();
  });

  it("indexes friend_farts.fart_id for the collection-group cleanup", () => {
    expect(override("friend_farts", "fart_id")?.indexes)
      .toContainEqual({ order: "ASCENDING", queryScope: "COLLECTION_GROUP" });
  });

  it("expires follow push windows by TTL", () => {
    expect(override("follow_push_windows", "expire_at")?.ttl).toBe(true);
  });
});

describe("firestore.indexes.json: farts by author (other-profiles decision 18)", () => {
  // The profile's list runs `author == X, visibility in [PUBLIC, FOLLOWERS] (or one mode), is_hidden == false,
  // is_removed == false, order by time desc`. Equality and `in` fields share one index whatever their order, so the
  // Friends backfill index (author, is_hidden, is_removed, visibility_mode, time desc) serves it.
  it("is served by the author's eligible farts, newest first index", () => {
    const expected = new Set([
      "author_user_id:ASCENDING", "is_hidden:ASCENDING", "is_removed:ASCENDING", "visibility_mode:ASCENDING",
    ]);
    const match = indexes.find((index) => index.collectionGroup === "farts" && index.queryScope === "COLLECTION"
      && index.fields.length === 5
      && index.fields.slice(0, 4).every((f) => expected.has(`${f.fieldPath}:${f.order}`))
      && shape(index)[4] === "timestamp_epoch_ms:DESCENDING");
    expect(match, "missing farts-by-author index").toBeDefined();
  });
});
