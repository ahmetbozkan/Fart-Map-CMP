// Deletes one account after a request by email (settings-safety decision 6, planning/OwnerTodo.md). Not exported from
// index.ts, so it is never deployed. Run by the owner in a terminal:
//   gcloud auth application-default login
//   gcloud auth application-default set-quota-project fart-map-dev
//   npm run account:delete -- --project fart-map-dev               looks only
//   npm run account:delete -- --project fart-map-dev --delete      asks for the name, then deletes
// Prod: its own project id in both places, plus --confirm-prod.
// The address is asked for and not shown, so it stays out of the shell history and the scrollback. The deletion is the
// app's own (`handleDeleteAccount`); the deployed triggers do the second pass and the RevenueCat customer.
import { createInterface } from "node:readline/promises";
import { Writable } from "node:stream";
import { initializeApp } from "firebase-admin/app";
import { getAuth, type Auth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { deleteUserData, handleDeleteAccount, scheduleSweep } from "../callables/deleteAccount";
import { errorCode } from "../lib/errors";
import {
  assertSamePlace,
  findAccountByEmail,
  isConfirmed,
  NO_NAME_CONFIRMATION,
  summarizeAccount,
  ToolError,
  type AccountSummary,
  type AuthUsers,
} from "./accountByEmail";
import { parseSeedArgs } from "./seedArgs";
import { assertSeedTarget } from "./starterCatalog";

const say = (text: string): void => void process.stdout.write(`${text}\n`);

/** Asks one question. [secret] hides what is typed. */
async function ask(question: string, secret = false): Promise<string> {
  const silent = new Writable({ write: (_chunk, _encoding, done) => done() });
  if (secret) process.stdout.write(question);
  const lines = createInterface({ input: process.stdin, output: secret ? silent : process.stdout, terminal: true });
  try {
    return await lines.question(secret ? "" : question);
  } finally {
    lines.close();
    if (secret) say("");
  }
}

const authUsers = (auth: Auth): AuthUsers => ({ list: (pageToken) => auth.listUsers(1000, pageToken) });

function show(summary: AccountSummary): void {
  say(`\n  Name        ${summary.name ?? "(none, or already gone)"}`);
  say(`  Farts       ${summary.farts}`);
  say(`  Reactions   ${summary.reactions}`);
  say(`  Follows     ${summary.follows}\n`);
}

/** The seeds' own check, whose messages only name the project and the flags. */
function target(project: string | undefined, allowProd: boolean): string {
  try {
    return assertSeedTarget(project, "account:delete", { allowProd });
  } catch (error) {
    throw new ToolError(error instanceof Error ? error.message : "Wrong --project.");
  }
}

async function main(): Promise<void> {
  const argv = process.argv.slice(2);
  const args = parseSeedArgs(argv);
  const projectId = target(args.project, args.confirmProd);
  assertSamePlace(projectId, process.env);
  if (!process.stdin.isTTY) throw new ToolError("Run this in a terminal: it asks before it deletes.");
  const app = initializeApp({ projectId });
  const db = getFirestore(app);
  const auth = getAuth(app);

  say(`Project: ${projectId}`);
  const user = await findAccountByEmail(authUsers(auth), await ask("Google address (hidden while you type): ", true));
  if (!user) {
    say("No account signs in with that address. Nothing was changed.");
    return;
  }
  const summary = await summarizeAccount(db, user.uid);
  say("Found one account that signs in with Google. Nothing has been changed.");
  show(summary);
  if (!argv.includes("--delete")) {
    say("Check that the name matches the email you got. To delete it, run this again with --delete.");
    return;
  }

  say("This can't be undone.");
  const typed = await ask(`Type ${summary.name ? "the name above" : NO_NAME_CONFIRMATION} to delete it: `);
  if (!isConfirmed(summary, typed)) {
    say("That doesn't match. Nothing was changed.");
    return;
  }
  await handleDeleteAccount(
    {
      deleteData: (uid) => deleteUserData(db, uid),
      deleteAuthUser: (uid) => auth.deleteUser(uid),
      scheduleSweep: (uid) => scheduleSweep(db, uid),
    },
    { uid: user.uid },
  );
  say("Deleted. A second clean-up runs by itself, normally within a day.");
}

main().catch((error: unknown) => {
  // Other errors can quote the address or the uid, so only our own messages are printed in full.
  say(error instanceof ToolError ? error.message : `Failed: ${errorCode(error)}`);
  say("If it was already deleting, run it again: repeating it is safe.");
  process.exitCode = 1;
});
