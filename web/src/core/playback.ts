export const RETRY_WAITS_MS = [1000, 2500];

/** Try the same format twice more with short waits, then the next format once, then give up. Same rules as Playback.kt. */
export function nextAttempt(format: number, triesSoFar: number, formats: number, retryable: boolean): { format: number; waitMs: number } | undefined {
  if (format === 0 && retryable && triesSoFar <= RETRY_WAITS_MS.length) return { format: 0, waitMs: RETRY_WAITS_MS[triesSoFar - 1]! };
  return format + 1 < formats ? { format: format + 1, waitMs: 0 } : undefined;
}

/** The formats to try for a live channel: the last one that worked, then the others the account allows. HLS first, as browsers handle it best. */
export function liveFormats(allowed: string[], lastWorking?: string): string[] {
  const usable = ["m3u8", "ts"].filter((f) => !allowed.length || allowed.includes(f));
  return (usable.length ? usable : ["m3u8", "ts"]).sort((a, b) => Number(b === lastWorking) - Number(a === lastWorking));
}

export type Cause = "AccountExpired" | "ConnectionLimit" | "ChannelOffline" | "Region" | "NoInternet" | "FormatNotSupported" | "BrowserBlocked";
export interface Failure { online?: boolean; http?: number; format?: boolean; expired?: boolean; limitReached?: boolean; blocked?: boolean }

/** `certain` decides whether the help says "likely". */
export function explain(f: Failure): { cause: Cause; certain: boolean } {
  if (f.online === false) return { cause: "NoInternet", certain: true };
  if (f.expired) return { cause: "AccountExpired", certain: true };
  if (f.format) return { cause: "FormatNotSupported", certain: true };
  if (f.blocked) return { cause: "BrowserBlocked", certain: false };
  if (f.http === 451) return { cause: "Region", certain: false };
  if (f.http === 429 || (f.limitReached && f.http && f.http >= 400 && f.http < 500)) return { cause: "ConnectionLimit", certain: false };
  return { cause: f.http === 403 ? "Region" : "ChannelOffline", certain: false };
}

export interface SavedKey { id: string; cleanName: string }

/** Finds a saved item in a refreshed library. The id wins, unless it now has another name while the old name still exists. */
export function findSaved<T extends SavedKey>(saved: SavedKey, byId: T | undefined, byName: () => T | undefined): T | undefined {
  return byId?.cleanName === saved.cleanName ? byId : (byName() ?? byId);
}
