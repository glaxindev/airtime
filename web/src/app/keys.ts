import { back, route } from "./state";

/** Arrow keys move between everything on the page, like a remote does. Lists, menus and the player handle their own keys first. */
const CAN = "a[href],button:not(:disabled),input:not(:disabled),[tabindex='0']";
type Way = "ArrowLeft" | "ArrowRight" | "ArrowUp" | "ArrowDown";

export function moveFocus(way: Way, from: Element | null = document.activeElement): boolean {
  const all = [...document.querySelectorAll<HTMLElement>(CAN)].filter((e) => e !== from && e.checkVisibility({ visibilityProperty: true }) && !e.closest("[inert]"));
  if (!from || from === document.body) { const first = document.querySelector<HTMLElement>("[data-first]") ?? all[0]; first?.focus(); return !!first; }
  const a = from.getBoundingClientRect(), across = way === "ArrowLeft" || way === "ArrowRight", forward = way === "ArrowRight" || way === "ArrowDown";
  const track = from.closest("[data-track]");
  let best: HTMLElement | undefined, least = Infinity;
  for (const e of all) {
    const b = e.getBoundingClientRect();
    // Left and right stay inside a row. Up and down only reach what is on screen from side to side.
    if (across ? track && !track.contains(e) : b.right < 8 || b.left > innerWidth - 8) continue;
    const ahead = across ? (forward ? b.left - a.right : a.left - b.right) : forward ? b.top - a.bottom : a.top - b.bottom;
    if (ahead < -12) continue;
    const beside = across ? Math.max(0, b.top - a.bottom, a.top - b.bottom) : Math.max(0, b.left - a.right, a.left - b.right);
    const score = Math.max(0, ahead) + beside * 3 + Math.abs(across ? b.top - a.top : b.left - a.left) * 0.1;
    if (across && beside > 0 || score >= least) continue;
    best = e; least = score;
  }
  // The browser's own scrolling would move the whole page sideways, so only the row and the page's content are moved.
  best?.focus({ preventScroll: true });
  if (best) reveal(best);
  return !!best;
}

const smooth = () => (matchMedia("(prefers-reduced-motion:reduce)").matches || document.documentElement.dataset.calm ? "auto" : "smooth") as ScrollBehavior;
/** Brings what has focus into view: its row sideways, and the page up or down with the row's title. */
export function reveal(el: HTMLElement) {
  const track = el.closest<HTMLElement>("[data-track]"), page = el.closest<HTMLElement>(".page"), a = el.getBoundingClientRect(), behavior = smooth();
  if (track) { const t = track.getBoundingClientRect(); track.scrollBy({ left: a.left + a.width / 2 - t.left - t.width / 2, behavior }); }
  // A list or a panel with its own scrolling.
  for (let p = el.parentElement; p && p !== page; p = p.parentElement) if (p.scrollHeight > p.clientHeight + 1 && /auto|scroll/.test(getComputedStyle(p).overflowY)) { const b = p.getBoundingClientRect(), d = a.top < b.top + 12 ? a.top - b.top - 12 : Math.max(0, a.bottom - b.bottom + 12); if (d) p.scrollBy({ top: d, behavior }); return; }
  if (!page || el.closest("header")) return;
  if (el.closest(".hero")) return page.scrollTo({ top: 0, behavior });
  const box = (el.closest(".row") ?? el).getBoundingClientRect(), top = 84, bottom = innerHeight - 48;
  const d = box.top < top ? box.top - top : box.bottom > bottom ? Math.min(box.top - top, box.bottom - bottom) : 0;
  if (d) page.scrollBy({ top: d, behavior });
}

let last: HTMLElement | undefined;
/** What had focus last, by its own mark, to give it back when the page is opened again. */
export const lastMark = () => last?.closest<HTMLElement>("[data-k]")?.dataset.k;
/** Closing the player returns to the button or card that opened it. */
export const focusBack = () => requestAnimationFrame(() => { if (last?.isConnected && document.activeElement === document.body) last.focus({ preventScroll: true }); });

export function startKeys() {
  window.addEventListener("focusin", (e) => { const at = e.target as HTMLElement; if (!at.closest(".player,.menu")) last = at; });
  window.addEventListener("keydown", (e) => {
    if (e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey) return;
    if (e.key === "Escape" && !document.querySelector("[role=menu],[role=alertdialog]") && !["sources", "watch", "check"].includes(route.value.page)) return back();
    if (!/^Arrow/.test(e.key)) return;
    const at = document.activeElement;
    if ((at instanceof HTMLInputElement && !["checkbox", "file"].includes(at.type)) && (e.key === "ArrowLeft" || e.key === "ArrowRight" || at.type === "range") || at?.closest("[role=menu],[role=alertdialog]")) return;
    if (moveFocus(e.key as Way)) e.preventDefault();
  });
}
