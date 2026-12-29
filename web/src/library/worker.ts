import { SourceError } from "../core/models";
import { Library } from "./library";

const library = new Library();
const ready = library.importer.cleanUp();

const calls = {
  sources: library.sources,
  addXtream: library.addXtream.bind(library),
  addPlaylist: library.addPlaylist.bind(library),
  remove: library.remove.bind(library),
  categories: library.categories.bind(library),
  inCategory: library.inCategory.bind(library),
  search: library.search.bind(library),
  episodes: library.episodes.bind(library),
  playable: library.playable.bind(library),
  nowAndNext: library.nowAndNext.bind(library),
  refresh: library.refresh.bind(library),
  addFile: library.addFile.bind(library),
  remember: library.remember.bind(library),
  shelves: library.shelves.bind(library),
  rows: library.rows.bind(library),
  placeOf: library.placeOf.bind(library),
  favouriteKeys: library.favouriteKeys,
  setFavourite: library.setFavourite.bind(library),
  addRecent: library.addRecent.bind(library),
  saveProgress: library.saveProgress.bind(library),
  home: library.home.bind(library),
  details: library.details.bind(library),
  start: library.start.bind(library),
  checkAccount: library.checkAccount.bind(library),
};
export type Calls = typeof calls;

self.onmessage = async ({ data: { id, name, args } }: MessageEvent<{ id: number; name: keyof Calls; args: unknown[] }>) => {
  try {
    await ready;
    if (name === "refresh") args[2] = (saved: number) => self.postMessage({ id, saved });
    const result = await (calls[name] as (...a: unknown[]) => Promise<unknown>)(...args);
    self.postMessage({ id, result });
  } catch (e) {
    // The kind of problem only: other messages can contain an address, and so a login.
    self.postMessage({ id, problem: e instanceof SourceError ? e.problem : `Internal ${(e as Error).name}` });
  }
};
