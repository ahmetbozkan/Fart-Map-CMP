// Builds src/data/country-borders.json, the bundled borders onFartCreated uses to mark countries (my-profile decision 18).
//
// Source: Natural Earth v5 1:50m (public domain, https://www.naturalearthdata.com), from
// github.com/nvkelso/natural-earth-vector/geojson:
//   - ne_50m_admin_0_countries.geojson
//   - ne_50m_admin_0_breakaway_disputed_areas.geojson
// Usage: node scripts/buildCountryBorders.js <countries.geojson> <disputed.geojson>
//
// Rules (owner, 2026-12-14): a country counts by its ISO 3166-1 alpha-2 code (ISO_A2 when it is two letters, else
// ISO_A2_EH, e.g. Taiwan's ISO_A2 is "CN-TW"; skipped when neither is). A point inside the breakaway/disputed-areas
// layer adds no country. Coordinates are rounded to 3 decimals (~100 m, well inside the ~1 km fuzz) to keep it small.
const fs = require("node:fs");
const path = require("node:path");

const [countriesPath, disputedPath] = process.argv.slice(2);
if (!countriesPath || !disputedPath) {
  console.error("usage: node scripts/buildCountryBorders.js <countries.geojson> <disputed.geojson>");
  process.exit(1);
}

const round = (n) => Math.round(n * 1000) / 1000;

/** GeoJSON Polygon/MultiPolygon → list of polygons, each a list of rings of [lng, lat]. */
function polygonsOf(geometry) {
  const polys = geometry.type === "Polygon" ? [geometry.coordinates] : geometry.type === "MultiPolygon" ? geometry.coordinates : [];
  return polys.map((rings) => rings.map((ring) => {
    const out = [];
    for (const [lng, lat] of ring) {
      const point = [round(lng), round(lat)];
      const last = out[out.length - 1];
      if (!last || last[0] !== point[0] || last[1] !== point[1]) out.push(point);
    }
    return out;
  }).filter((ring) => ring.length >= 4));
}

function bboxOf(polygons) {
  let minLng = 180, minLat = 90, maxLng = -180, maxLat = -90;
  for (const rings of polygons) for (const [lng, lat] of rings[0] ?? []) {
    minLng = Math.min(minLng, lng); maxLng = Math.max(maxLng, lng);
    minLat = Math.min(minLat, lat); maxLat = Math.max(maxLat, lat);
  }
  return [minLng, minLat, maxLng, maxLat];
}

function shape(polygons) {
  const kept = polygons.filter((rings) => rings.length > 0);
  return { bbox: bboxOf(kept), polygons: kept };
}

const countries = JSON.parse(fs.readFileSync(countriesPath, "utf8")).features.flatMap((f) => {
  const p = f.properties;
  const code = [p.ISO_A2, p.ISO_A2_EH].find((c) => /^[A-Z]{2}$/.test(c ?? ""));
  if (!code) return [];
  return [{ code, ...shape(polygonsOf(f.geometry)) }];
});
const disputed = JSON.parse(fs.readFileSync(disputedPath, "utf8")).features.map((f) => shape(polygonsOf(f.geometry)));

const out = path.join(__dirname, "../src/data/country-borders.json");
fs.mkdirSync(path.dirname(out), { recursive: true });
fs.writeFileSync(out, JSON.stringify({ source: "Natural Earth v5 1:50m (public domain)", countries, disputed }));
console.log(`countries: ${countries.length}, disputed: ${disputed.length}, bytes: ${fs.statSync(out).size}`);
