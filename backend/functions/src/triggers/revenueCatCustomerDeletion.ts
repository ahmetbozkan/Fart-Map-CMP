import { errorCode } from "../lib/errors";
import { logError, logInfo } from "../lib/log";

/** Deletes one RevenueCat customer by app user id; resolves when the customer is gone (or never existed). */
export type DeleteCustomer = (uid: string) => Promise<void>;

/**
 * Handler behind `onAccountDeletionRevenueCat` (monetization-plumbing chunk 4): a deleted account leaves no customer
 * record at RevenueCat (DataContracts.md §3.18). It runs on every write of the `account_deletions/{uid}` marker: once
 * when the account is deleted, and again when TTL removes the marker, which catches a customer that another device
 * re-created in between. Deleting twice is harmless, so it needs no `runOnce`. A failure is rethrown for the trigger's
 * retry, except a missing API key: retrying can't help, and no app build carries a RevenueCat SDK key before the secret
 * is stored (the order in planning/OwnerTodo.md §F). Logs never carry the uid.
 */
export async function handleRevenueCatCustomerDeletion(deleteCustomer: DeleteCustomer, uid: string): Promise<void> {
  try {
    await deleteCustomer(uid);
  } catch (error) {
    const code = errorCode(error);
    logError("rc_customer_delete_failed", { code });
    if (code === "rc_no_api_key") return;
    throw error;
  }
  logInfo("rc_customer_deleted");
}
