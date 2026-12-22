import { DEFAULT_DAILY_CAP, sanitizeCap } from "./rewardedAds";
import { errorCode } from "./errors";
import { logError } from "./log";

/** The server-side Remote Config key; the client template's copy is display-only (ADR-0024, decision 3). */
export const DAILY_CAP_KEY = "rewarded_ad_daily_cap";
const CACHE_MS = 5 * 60 * 1000;

/**
 * The rewarded-ad cap, cached for five minutes. [read] returns the raw Remote Config text: its number getter turns a
 * typo into 0, which would switch rewards off. An unreadable Remote Config (no server template yet) is logged and
 * falls back to the last known value or the default of 3. Parallel callers share one read, so none sees a stale cap.
 */
export function dailyCapReader(read: () => Promise<string>, now: () => number = Date.now): () => Promise<number> {
  let last = DEFAULT_DAILY_CAP;
  let readAt = Number.NEGATIVE_INFINITY;
  let current: Promise<number> = Promise.resolve(last);
  const refresh = async (): Promise<number> => {
    try {
      const text = (await read()).trim();
      last = sanitizeCap(text === "" ? undefined : Number(text));
    } catch (error) {
      logError("rewarded_cap_unreadable", { error: errorCode(error), cap: last });
    }
    return last;
  };
  return () => {
    if (now() - readAt > CACHE_MS) {
      readAt = now();
      current = refresh();
    }
    return current;
  };
}
