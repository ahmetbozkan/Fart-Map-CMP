import { describe, expect, it } from "vitest";
import { parseSeedArgs } from "../src/admin/seedArgs";
import { assertSeedTarget } from "../src/admin/starterCatalog";

describe("parseSeedArgs (STORY-01-06-01)", () => {
  it("reads the project and the prod flag in any order", () => {
    expect(parseSeedArgs(["--project", "fart-map-dev"])).toEqual({ project: "fart-map-dev", confirmProd: false });
    expect(parseSeedArgs(["--confirm-prod", "--project", "fart-map-1a558"]))
      .toEqual({ project: "fart-map-1a558", confirmProd: true });
    expect(parseSeedArgs(["--project", "fart-map-1a558", "--confirm-prod"]))
      .toEqual({ project: "fart-map-1a558", confirmProd: true });
  });

  it("never takes a flag or nothing as the project", () => {
    expect(parseSeedArgs(["--project", "--confirm-prod"])).toEqual({ project: undefined, confirmProd: true });
    expect(parseSeedArgs(["--project"])).toEqual({ project: undefined, confirmProd: false });
    expect(parseSeedArgs([])).toEqual({ project: undefined, confirmProd: false });
    // `=` syntax isn't supported; it fails safe as "no project".
    expect(parseSeedArgs(["--project=fart-map-1a558", "--confirm-prod"])).toEqual({ project: undefined, confirmProd: true });
  });

  it("feeds the allowlist: prod only with the flag, the flag harmless on dev", () => {
    const target = (argv: string[]): string => {
      const args = parseSeedArgs(argv);
      return assertSeedTarget(args.project, "seed:catalog", { allowProd: args.confirmProd });
    };
    expect(target(["--project", "fart-map-1a558", "--confirm-prod"])).toBe("fart-map-1a558");
    expect(() => target(["--project", "fart-map-1a558"])).toThrow(/only seeds/);
    expect(target(["--project", "fart-map-dev", "--confirm-prod"])).toBe("fart-map-dev");
    expect(() => target(["--project", "--confirm-prod"])).toThrow(/needs --project/);
    expect(() => target(["--project", "fart-map-staging", "--confirm-prod"])).toThrow(/only seeds/);
  });
});
