import Dexie, { type EntityTable, type Table } from "dexie";
import type { AccountStatus, Episode, Item, ItemType, SourceKind } from "../core/models";

export interface SourceRow {
  id: number; kind: SourceKind; name: string;
  /** Server only, never a login. Shown on the card. */
  address: string;
  /** Browser storage is not a secure vault, and the app says so before anything is saved here. */
  username?: string; password?: string; link?: string;
  /** A playlist file, kept so it can be read again. */
  file?: Blob;
  lastRefresh?: number; problem?: string; status?: AccountStatus; expires?: number; max?: number; active?: number; formats: string[];
  lastGroup?: string; lastChannel?: string; lastFormat?: string;
  /** Channels that arrive with a refresh wait in the New list until the user accepts them. */
  holdNew?: boolean;
}
/** One import of one kind of item. A refresh fills a new library while the old one stays in use, then they swap. */
export interface LibraryRow { id: number; sourceId: number; type: ItemType; ready: 0 | 1; items: number; skipped: number; finished?: number }
export interface CategoryRow { libraryId: number; id: string; name: string; position: number; adult: boolean }
export interface ItemRow extends Item { libraryId: number; position: number; cleanName: string }
/** Clean names in blocks, so the search list loads quickly. */
export interface NamesRow { libraryId: number; from: number; names: string[]; categories: string[]; adult: number[]; added?: number[] }
export interface EpisodeRow extends Episode { libraryId: number }

/** Everything the user made is keyed by the provider's id, with the clean name as a second way to find it. */
export interface ItemKey { sourceId: number; type: ItemType; providerId: string }
export interface FavouriteRow extends ItemKey { name: string; cleanName: string; logo?: string; position: number; added: number }
export interface ProgressRow extends ItemKey { episodeId: string; cleanName: string; seconds: number; length: number; watched: 0 | 1; updated: number }
export interface RecentRow extends ItemKey { cleanName: string; watched: number }
export interface HiddenItemRow extends ItemKey { cleanName: string }
/** `hidden` undefined means the default: adult categories start hidden. */
export interface CategoryChoiceRow { sourceId: number; type: ItemType; categoryId: string; hidden?: boolean; pinned?: boolean; position?: number }

export class AirtimeDb extends Dexie {
  sources!: EntityTable<SourceRow, "id">;
  libraries!: EntityTable<LibraryRow, "id">;
  categories!: Table<CategoryRow, [number, string]>;
  items!: Table<ItemRow, [number, number]>;
  names!: Table<NamesRow, [number, number]>;
  episodes!: Table<EpisodeRow>;
  favourites!: Table<FavouriteRow>;
  progress!: Table<ProgressRow>;
  recents!: Table<RecentRow>;
  hiddenItems!: Table<HiddenItemRow>;
  newItems!: Table<ItemKey>;
  categoryChoices!: Table<CategoryChoiceRow>;

  constructor(name = "airtime") {
    super(name);
    this.version(1).stores({
      sources: "++id",
      libraries: "++id, [sourceId+type]",
      categories: "[libraryId+id]",
      items: "[libraryId+position], [libraryId+categoryId+position], [libraryId+id], [libraryId+cleanName]",
      names: "[libraryId+from]",
      episodes: "[libraryId+seriesId+season+number+id]",
      favourites: "[sourceId+type+providerId], sourceId",
      progress: "[sourceId+type+providerId+episodeId], sourceId",
      recents: "[sourceId+type+providerId], sourceId",
      hiddenItems: "[sourceId+type+providerId], sourceId",
      categoryChoices: "[sourceId+type+categoryId], sourceId",
    });
    this.version(2).stores({ newItems: "[sourceId+type+providerId], sourceId" });
  }
}
