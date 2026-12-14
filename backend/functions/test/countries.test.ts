import { describe, expect, it } from "vitest";
import { countryAt, type Borders } from "../src/lib/countries";

describe("countryAt on the bundled Natural Earth borders (my-profile decision 18)", () => {
  it.each([
    ["Paris", 48.8566, 2.3522, "FR"],
    ["Oslo", 59.9139, 10.7522, "NO"], // ISO_A2 is -99 in Natural Earth: falls back to ISO_A2_EH
    ["Taipei", 25.033, 121.5654, "TW"],
    ["Pristina", 42.6629, 21.1655, "XK"],
    ["Maseru (Lesotho, a hole in South Africa)", -29.31, 27.48, "LS"],
    ["Johannesburg", -26.2041, 28.0473, "ZA"],
    // Coastal cities 1:50m generalizes into the sea: the nearest coast within 20 km.
    ["Istanbul", 41.0082, 28.9784, "TR"],
    ["Manhattan", 40.758, -73.9855, "US"],
    ["Lisbon", 38.7223, -9.1393, "PT"],
    ["Copenhagen", 55.6761, 12.5683, "DK"],
    ["Stockholm", 59.3293, 18.0686, "SE"],
    ["Miami", 25.7617, -80.1918, "US"],
    ["Venice", 45.4408, 12.3155, "IT"],
    ["Rio de Janeiro", -22.9068, -43.1729, "BR"],
    ["Hong Kong", 22.2819, 114.1582, "HK"],
  ])("%s → %s", (_name, lat, lng, code) => {
    expect(countryAt(lat, lng)).toBe(code);
  });

  it.each([
    ["mid-Atlantic", 30, -40],
    ["Simferopol (disputed layer)", 44.9521, 34.1024],
    ["Golan Heights (disputed layer)", 33.0, 35.75],
    ["just off Crimea's coast (nearest shape is disputed)", 44.40, 33.90],
    ["50 km off Lisbon", 38.7, -9.8],
  ])("%s → no country", (_name, lat, lng) => {
    expect(countryAt(lat, lng)).toBeNull();
  });

  it("rejects non-finite input", () => {
    expect(countryAt(Number.NaN, 2)).toBeNull();
    expect(countryAt(48, Number.POSITIVE_INFINITY)).toBeNull();
  });

  it("checks the disputed layer before countries, and holes inside polygons", () => {
    const square = (x0: number, y0: number, x1: number, y1: number): [number, number][] =>
      [[x0, y0], [x1, y0], [x1, y1], [x0, y1], [x0, y0]];
    const data: Borders = {
      countries: [{ code: "AA", bbox: [0, 0, 10, 10], polygons: [[square(0, 0, 10, 10), square(4, 4, 6, 6)]] }],
      disputed: [
        { bbox: [8, 8, 9, 9], polygons: [[square(8, 8, 9, 9)]] },
        { bbox: [10.05, 0, 10.5, 1], polygons: [[square(10.05, 0, 10.5, 1)]] },
      ],
    };
    expect(countryAt(1, 1, data)).toBe("AA");
    expect(countryAt(5, 5, data)).toBeNull(); // in the hole
    expect(countryAt(8.5, 8.5, data)).toBeNull(); // disputed
    expect(countryAt(20, 20, data)).toBeNull();
    expect(countryAt(5, 10.1, data)).toBe("AA"); // ~11 km offshore: nearest coast
    expect(countryAt(0.5, 10.04, data)).toBeNull(); // offshore, nearer the disputed shape than the country
  });
});
