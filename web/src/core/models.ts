export type ItemType = "live" | "movie" | "series";
export const ITEM_TYPES: ItemType[] = ["live", "movie", "series"];
export type SourceKind = "xtream" | "m3u" | "free";

export interface Login { username: string; password: string }
export interface Category { id: string; name: string; adult: boolean }

/** One channel, movie or series, as read from a provider. */
export interface Item {
  type: ItemType;
  id: string;
  name: string;
  categoryId: string;
  number?: number;
  logo?: string;
  epgId?: string;
  /** File ending of a movie. */
  ext?: string;
  /** Playlist sources only. Xtream links are built when needed. */
  url?: string;
  userAgent?: string;
  referrer?: string;
  added?: number;
  rating?: number;
  adult?: boolean;
}

export interface Episode { seriesId: string; id: string; season: number; number: number; name: string; ext?: string; url?: string; plot?: string; seconds?: number }
export interface Details { plot?: string; genre?: string; released?: string; seconds?: number; rating?: number; backdrop?: string; cast?: string }
export interface Programme { title: string; description: string; start: number; end: number }

export type AccountStatus = "active" | "expired" | "banned" | "disabled";
export interface Account { status: AccountStatus; expires?: number; active?: number; max?: number; formats: string[]; httpsPort?: number; timezone?: string }

export const limitReached = (a: Account) => !!a.max && a.active !== undefined && a.active >= a.max;

/** Why a source could not be opened. The text shown to the user belongs to the app. */
export type Problem =
  | "WrongLogin" | "Expired" | "Banned" | "Disabled" | "Refused" | "TooManyRequests" | "NotFound" | "ServerError" | "Unreachable" | "TimedOut" | "NoInternet"
  | "NotThisKind" | "TooLarge" | "Empty"
  | "WrongPassphrase" | "NotBackup"
  /** The server does not allow web pages, or cannot be reached. A browser does not say which. */
  | "BlockedOrUnreachable"
  /** A secure page may not load this address, because it is not encrypted. */
  | "NotEncrypted";

export class SourceError extends Error {
  constructor(readonly problem: Problem) { super(problem); }
}
