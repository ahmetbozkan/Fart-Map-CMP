import { describe, expect, it } from "vitest";
import { assertSamePlace, findAccountByEmail, isConfirmed, printable, type AuthUser, type AuthUsers } from "../src/admin/accountByEmail";

const google = (uid: string, email: string): AuthUser => ({ uid, providerData: [{ providerId: "google.com", email }] });

/** Two users a page. */
function auth(users: AuthUser[]): AuthUsers {
  return {
    list: async (token) => {
      const start = Number(token ?? 0);
      return { users: users.slice(start, start + 2), pageToken: start + 2 < users.length ? String(start + 2) : undefined };
    },
  };
}

describe("findAccountByEmail", () => {
  const others = [google("a", "a@example.com"), google("b", "b@example.com"), google("c", "c@example.com")];

  it("finds the Google account, whatever the case and spaces", async () => {
    expect((await findAccountByEmail(auth(others), " B@Example.com "))?.uid).toBe("b");
  });

  it("searches every page", async () => {
    expect((await findAccountByEmail(auth([...others, google("g", "Guest@example.com")]), "guest@example.com"))?.uid).toBe("g");
  });

  it("ignores an account that has the address but doesn't sign in with Google as it", async () => {
    const other: AuthUser = { uid: "p", providerData: [{ providerId: "password", email: "p@example.com" }] };
    expect(await findAccountByEmail(auth([other]), "p@example.com")).toBeNull();
  });

  it("stops when nobody, or more than one account, matches", async () => {
    expect(await findAccountByEmail(auth(others), "nobody@example.com")).toBeNull();
    const twins = [google("1", "t@example.com"), ...others, google("2", "t@example.com")];
    await expect(findAccountByEmail(auth(twins), "t@example.com")).rejects.toThrow(/More than one/);
    await expect(findAccountByEmail(auth(others), "")).rejects.toThrow(/not an email/);
  });
});

describe("printable", () => {
  it("removes what could rewrite the terminal or can't be typed back", () => {
    expect(printable("\u001b[2JZesty\u009b1m\r\n Tuba\u202e\u2028\u200b ")).toBe("[2JZesty1m Tuba");
    expect(printable("\u001b\u0007")).toBe("");
    expect(printable("Gürültü 💨 7")).toBe("Gürültü 💨 7");
    expect(printable(undefined)).toBe("");
  });
});

describe("assertSamePlace", () => {
  const firestore = { FIRESTORE_EMULATOR_HOST: "127.0.0.1:8080" };
  const both = { ...firestore, FIREBASE_AUTH_EMULATOR_HOST: "127.0.0.1:9099" };

  it("refuses any emulator for a real project", () => {
    expect(() => assertSamePlace("fart-map-dev", {})).not.toThrow();
    expect(() => assertSamePlace("fart-map-dev", firestore)).toThrow();
    expect(() => assertSamePlace("fart-map-dev", both)).toThrow();
  });

  it("needs both emulators for a demo project", () => {
    expect(() => assertSamePlace("demo-fartmap", both)).not.toThrow();
    expect(() => assertSamePlace("demo-fartmap", firestore)).toThrow();
    expect(() => assertSamePlace("demo-fartmap", {})).toThrow();
  });
});

describe("isConfirmed", () => {
  const summary = { name: "Zesty Tuba 12", farts: 1, reactions: 0, follows: 0 };

  it("needs the exact name", () => {
    expect(isConfirmed(summary, "Zesty Tuba 12 ")).toBe(true);
    for (const typed of ["", "zesty tuba 12", "Zesty Tuba 1", "DELETE", "yes"]) {
      expect(isConfirmed(summary, typed)).toBe(false);
    }
  });

  it("needs the word when the profile is already gone, never just Enter", () => {
    expect(isConfirmed({ ...summary, name: null }, "DELETE")).toBe(true);
    expect(isConfirmed({ ...summary, name: null }, "")).toBe(false);
  });
});
