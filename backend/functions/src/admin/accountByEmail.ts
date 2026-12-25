import type { Firestore } from "firebase-admin/firestore";

/**
 * Finding and describing the one account behind a deletion request by email (settings-safety decision 6). Reads only;
 * the deletion itself is `handleDeleteAccount`, the same code the app calls.
 */

/** The parts of an Auth user record used here. */
export interface AuthUser {
  uid: string;
  email?: string;
  providerData: { providerId: string; email?: string }[];
}

export interface AuthUsers {
  /** One page of all users. */
  list(pageToken?: string): Promise<{ users: AuthUser[]; pageToken?: string }>;
}

/** A message written here, safe to print. Any other error may quote the address or the uid. */
export class ToolError extends Error {}

/**
 * Auth and Firestore must be the same place: with only one of them on an emulator, the real sign-in would go and the
 * data would stay.
 */
export function assertSamePlace(projectId: string, env: Record<string, string | undefined>): void {
  const emulators = [env.FIRESTORE_EMULATOR_HOST, env.FIREBASE_AUTH_EMULATOR_HOST].filter(Boolean).length;
  if (projectId.startsWith("demo-") ? emulators !== 2 : emulators !== 0) {
    throw new ToolError(
      "FIRESTORE_EMULATOR_HOST and FIREBASE_AUTH_EMULATOR_HOST must both be set for a demo project, and neither otherwise.",
    );
  }
}

const GOOGLE = "google.com";
const normalized = (email: string | undefined): string => email?.trim().toLowerCase() ?? "";

/** The address must be the one they sign in to Google with: that is what the email they sent proves. */
function signsInWith(user: AuthUser, email: string): boolean {
  return user.providerData.some((provider) => provider.providerId === GOOGLE && normalized(provider.email) === email);
}

/**
 * The account that signs in with Google as [email], or null. Everyone is searched: a guest who linked Google later may
 * have the address only on the provider entry, where Auth can't look it up, and a second match must never be missed.
 */
export async function findAccountByEmail(auth: AuthUsers, email: string): Promise<AuthUser | null> {
  const wanted = normalized(email);
  if (!wanted.includes("@")) throw new ToolError("That is not an email address.");
  const found: AuthUser[] = [];
  let pageToken: string | undefined;
  do {
    const page = await auth.list(pageToken);
    found.push(...page.users.filter((user) => signsInWith(user, wanted)));
    pageToken = page.pageToken;
  } while (pageToken);
  if (found.length > 1) throw new ToolError("More than one account signs in with that address. Nothing was changed.");
  return found[0] ?? null;
}

/** Users pick their names, and these end up in the owner's terminal: no control, invisible or line-break characters. */
export const printable = (name: unknown): string =>
  typeof name === "string" ? name.replace(/[\p{C}\p{Zl}\p{Zp}]/gu, "").trim() : "";

export interface AccountSummary {
  /** [printable]. Null when there is none, for example after a deletion that broke off. */
  name: string | null;
  farts: number;
  reactions: number;
  follows: number;
}

/** What the owner compares with the email. Changes nothing. */
export async function summarizeAccount(db: Firestore, uid: string): Promise<AccountSummary> {
  const follows = db.collection("follow_relationships");
  const [profile, farts, reactions, following, followers] = await Promise.all([
    db.doc(`users/${uid}`).get(),
    db.collection("farts").where("author_user_id", "==", uid).count().get(),
    db.collectionGroup("reactions").where("user_id", "==", uid).count().get(),
    follows.where("from_user_id", "==", uid).count().get(),
    follows.where("to_user_id", "==", uid).count().get(),
  ]);
  const name = printable(profile.get("display_name"));
  return {
    name: name.length > 0 ? name : null,
    farts: farts.data().count,
    reactions: reactions.data().count,
    follows: following.data().count + followers.data().count,
  };
}

/** What must be typed to delete: the name, or this word when no name is left. */
export const NO_NAME_CONFIRMATION = "DELETE";

export function isConfirmed(summary: AccountSummary, typed: string): boolean {
  return typed.trim() === (summary.name ?? NO_NAME_CONFIRMATION);
}
