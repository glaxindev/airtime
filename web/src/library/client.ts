import { SourceError, type ItemType, type Problem } from "../core/models";
import type { ImportCount } from "./importer";
import type { Calls } from "./worker";

type Remote = { [K in Exclude<keyof Calls, "refresh">]: (...args: Parameters<Calls[K]>) => ReturnType<Calls[K]> } & {
  refresh: (sourceId: number, type: ItemType, onProgress?: (saved: number) => void) => Promise<ImportCount>;
};
interface Answer { id: number; result?: unknown; problem?: Problem; saved?: number }

let worker: Worker | undefined;
let next = 0;
const open = new Map<number, { done: (v: unknown) => void; failed: (e: Error) => void; onProgress?: (saved: number) => void }>();

function start() {
  const w = new Worker(new URL("./worker.ts", import.meta.url), { type: "module" });
  w.onmessage = ({ data }: MessageEvent<Answer>) => {
    const call = open.get(data.id);
    if (data.saved !== undefined) return call?.onProgress?.(data.saved);
    open.delete(data.id);
    if (data.problem) call?.failed(new SourceError(data.problem)); else call?.done(data.result);
  };
  return w;
}

/** The library, as if it were on this page. The worker starts with the first call. */
export const library = new Proxy({} as Remote, {
  get: (_, name: string) => (...args: unknown[]) => new Promise((done, failed) => {
    const id = next++;
    const onProgress = name === "refresh" ? (args.splice(2, 1)[0] as (saved: number) => void) : undefined;
    open.set(id, { done, failed, onProgress });
    (worker ??= start()).postMessage({ id, name, args });
  }),
});
