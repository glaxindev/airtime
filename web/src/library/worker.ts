import { SourceError } from "../core/models";
import { Library } from "./library";

const library = new Library();
const ready = library.importer.cleanUp();

/** What a page may ask for. */
const CALLS = [
  "sources", "addXtream", "addPlaylist", "addFile", "remove", "secrets", "changeXtream", "changePlaylist", "remember", "refresh", "checkAccount", "shelves",
  "categories", "allCategories", "chooseCategory", "orderCategories", "inCategory", "rows", "placeOf", "item", "search", "home", "titles", "details", "episodes",
  "hide", "hiddenItems", "accept", "holdNew", "favouriteKeys", "setFavourite", "addRecent", "start", "progressOf", "saveProgress", "setWatched", "playable", "nowAndNext", "backup", "restore",
] as const;
export type Calls = Pick<Library, (typeof CALLS)[number]>;

self.onmessage = async ({ data: { id, name, args } }: MessageEvent<{ id: number; name: keyof Calls; args: unknown[] }>) => {
  try {
    await ready;
    if (!CALLS.includes(name)) throw new Error();
    if (name === "refresh") args[2] = (saved: number) => self.postMessage({ id, saved });
    const result = await (library[name] as (...a: unknown[]) => Promise<unknown>).apply(library, args);
    self.postMessage({ id, result });
  } catch (e) {
    // The kind of problem only: other messages can contain an address, and so a login.
    self.postMessage({ id, problem: e instanceof SourceError ? e.problem : `Internal ${(e as Error).name}` });
  }
};
