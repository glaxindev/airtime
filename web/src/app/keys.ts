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
  best?.focus();
  best?.scrollIntoView({ block: "nearest", inline: "center", behavior: matchMedia("(prefers-reduced-motion:reduce)").matches ? "auto" : "smooth" });
  return !!best;
}

let last: HTMLElement | undefined;
/** Closing the player returns to the button or card that opened it. */
export const focusBack = () => requestAnimationFrame(() => { if (last?.isConnected && document.activeElement === document.body) last.focus({ preventScroll: true }); });

export function startKeys() {
  window.addEventListener("focusin", (e) => { const at = e.target as HTMLElement; if (!at.closest(".player,.menu")) last = at; });
  window.addEventListener("keydown", (e) => {
    if (e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey || !/^Arrow/.test(e.key)) return;
    const at = document.activeElement;
    if (at instanceof HTMLInputElement && (e.key === "ArrowLeft" || e.key === "ArrowRight" || at.type === "range") || at?.closest("[role=menu],[role=alertdialog]")) return;
    if (moveFocus(e.key as Way)) e.preventDefault();
  });
}
