import { spawnSync } from "node:child_process";
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

// The public pages in backend/hosting (settings-safety decisions 6 and 7).
const hosting = join(__dirname, "../../hosting");
const read = (file: string) => readFileSync(join(hosting, "public", file), "utf8");
const pages = readdirSync(join(hosting, "public")).filter((name) => name.endsWith(".html"));

describe("public web pages", () => {
  it("has the three pages the stores ask for, each naming the app", () => {
    for (const file of ["terms.html", "privacy.html", "delete-account.html"]) {
      expect(pages).toContain(file);
      expect(read(file)).toMatch(/<title>[^<]*Fart Map/);
    }
    expect(read("privacy.html")).toMatch(/<title>Privacy Policy/);
  });

  it("links only to pages and sections that exist, and loads nothing from elsewhere", () => {
    for (const file of pages) {
      const html = read(file);
      for (const [, path, anchor] of html.matchAll(/href="\/([a-z-]*)(?:\.css)?(?:#([a-z-]+))?"/g)) {
        if (path === "style") continue;
        const target = path === "" ? "index.html" : `${path}.html`;
        expect(existsSync(join(hosting, "public", target)), `${file} -> ${target}`).toBe(true);
        if (anchor) expect(read(target), `${file} -> #${anchor}`).toContain(`id="${anchor}"`);
      }
      expect(html).not.toMatch(/<script|<img|<iframe|src=/);
    }
  });

  it("the deploy check fails exactly while a placeholder is left", () => {
    const left = pages.some((file) => read(file).includes("[["));
    expect(spawnSync(process.execPath, [join(hosting, "check-ready.mjs")]).status).toBe(left ? 1 : 0);
  });

  it("every hosting deploy runs that check, and CI doesn't deploy hosting", () => {
    const config = JSON.parse(readFileSync(join(hosting, "../firebase.json"), "utf8")) as { hosting: { predeploy: string[] } };
    expect(config.hosting.predeploy).toContain("node hosting/check-ready.mjs");
    const deploys = readFileSync(join(hosting, "../../.github/workflows/deploy-backend.yml"), "utf8")
      .split("\n").filter((line) => line.includes("firebase deploy"));
    expect(deploys.length).toBeGreaterThan(0);
    for (const line of deploys) {
      expect(line).toContain("--only");
      expect(line).not.toContain("hosting");
    }
  });
});
