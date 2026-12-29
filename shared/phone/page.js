import { complete, open, seal, tidy, unseal } from "./secure.js";
import s from "./strings.js";

const app = document.getElementById("app");
const me = Array.from(crypto.getRandomValues(new Uint8Array(12)), (b) => b.toString(16).padStart(2, "0")).join("");
let link, number = 0, tv = "TV";

/** el("p.dim", "text") or el("button", { onclick }, child, …). Text is always set as text, never as markup. */
function el(tag, ...parts) {
  const [name, ...classes] = tag.split("."), node = document.createElement(name);
  if (classes.length) node.className = classes.join(" ");
  for (const p of parts.flat()) {
    if (p == null || p === false) continue;
    if (typeof p === "string" || p instanceof Node) node.append(p);
    else for (const [k, v] of Object.entries(p)) if (k.startsWith("on")) node[k] = v; else if (v === true) node.setAttribute(k, ""); else if (v !== false && v != null) node.setAttribute(k, v);
  }
  return node;
}
function show(...parts) { app.replaceChildren(...parts.flat().filter(Boolean)); scrollTo(0, 0); }
const title = (head, text) => el("div", el("h1", head), text && el("p.dim", text));
const back = () => el("button.quiet", { type: "button", onclick: menu }, s.back);

async function send(kind, data = {}, file) {
  const n = ++number, body = seal(link.key, "phone", { ...data, kind, n, id: me }, file);
  let answer;
  try { answer = await fetch("/m/" + link.token, { method: "POST", body, headers: { "content-type": "application/octet-stream" }, cache: "no-store" }); } catch { throw new Error("lost"); }
  if (!answer.ok) throw new Error(answer.status === 413 ? "large" : "gone");
  return unseal(link.key, "tv:" + n, new Uint8Array(await answer.arrayBuffer()));
}
const failed = (e) => e.message === "gone" ? show(title(s.gone, s.goneText)) : show(title(s.lost, s.lostText), el("button", { onclick: () => connect() }, s.again));

function askCode(problem) {
  const code = el("input", { name: "code", autocomplete: "off", autocapitalize: "characters", spellcheck: "false", placeholder: "XXXX-XXXX-XXXX", "aria-invalid": !!problem && "true" });
  show(title(s.codeTitle, s.codeText), el("form", { onsubmit: (e) => { e.preventDefault(); complete(code.value) ? start(code.value) : askCode(s.codeWrong); } }, el("label", s.code, code), problem && el("p.alert", { role: "alert" }, problem), el("button", s.connect)));
  code.focus();
}
function start(code) {
  show(title(s.connecting), el("div.wait"));
  // The key takes a moment to work out, so the text above is drawn first.
  setTimeout(() => { link = open(code); connect(); }, 60);
}
async function connect() {
  show(title(s.connecting), el("div.wait"));
  try { tv = (await send("hello")).data.name || tv; menu(); } catch (e) { failed(e); }
}

function menu() {
  const card = (head, text, onclick) => el("button.card", { onclick }, el("b", head), el("span", text));
  show(title(s.menu, s.connected(tv)), card(s.add, s.addText, () => add("login")), card(s.save, s.saveText, () => save()), card(s.restore, s.restoreText, () => restore()), el("p.hint", s.private));
}

const field = (label, name, attributes = {}, value = "") => el("label", label, el("input", { name, autocomplete: "off", autocapitalize: "none", spellcheck: "false", ...attributes, value }));
/** Reads a form. Marks the first empty field that must be filled in, and returns null. */
function values(form, problem) {
  const out = {};
  for (const i of form.querySelectorAll("input")) {
    const empty = i.type === "file" ? !i.files.length : !i.value.trim();
    i.toggleAttribute("aria-invalid", false);
    if (empty && i.name !== "name") { i.setAttribute("aria-invalid", "true"); i.focus(); problem.textContent = s.missing; return null; }
    out[i.name] = i.type === "file" ? i.files[0] : i.type === "password" || i.name.startsWith("pass") ? i.value : i.value.trim();
  }
  return out;
}
/** A playlist link from a provider holds the whole login. */
function loginIn(text) {
  try {
    const u = new URL(/^https?:\/\//i.test(text.trim()) ? text.trim() : "http://" + text.trim()), username = u.searchParams.get("username"), password = u.searchParams.get("password");
    return username && password ? { server: u.origin, username, password } : null;
  } catch { return null; }
}

function add(tab, filled = {}, note) {
  const problem = el("p.alert", { role: "alert" });
  const tabs = el("div.tabs", { role: "tablist" }, ["login", "link", "file"].map((t) => el("button", { type: "button", role: "tab", "aria-selected": String(t === tab), onclick: () => add(t) }, s[t])));
  const name = field(s.name, "name", { placeholder: s.nameHint }, filled.name);
  const fields = {
    login: () => [field(s.server, "server", { inputmode: "url", placeholder: s.serverHint }, filled.server), field(s.username, "username", {}, filled.username), field(s.password, "password", {}, filled.password)],
    link: () => [field(s.playlistLink, "link", { inputmode: "url", placeholder: s.linkHint })],
    file: () => [field(s.playlistFile, "file", { type: "file" })],
  }[tab]();
  const form = el("form", { onsubmit: async (e) => {
    e.preventDefault();
    const v = values(form, problem);
    if (!v) return;
    if (tab !== "file") return ask(tab, v, null, () => add(tab, v));
    if (v.file.size > 20e6) { problem.textContent = s.tooLarge; return; }
    ask("file", { name: v.name || v.file.name.replace(/\.[^.]*$/, "") }, new Uint8Array(await v.file.arrayBuffer()), () => add(tab));
  }, oninput: (e) => {
    const found = tab !== "file" && e.target.name !== "name" && loginIn(e.target.value);
    if (found) add("login", { ...found, name: form.elements.name.value }, s.foundLogin);
  } }, name, fields, note && el("p.hint", note), problem, el("button", s.send));
  show(back(), title(s.add), tabs, form);
}

function save() {
  const problem = el("p.alert", { role: "alert" });
  const form = el("form", { onsubmit: (e) => {
    e.preventDefault();
    const v = values(form, problem);
    if (!v) return;
    if (v.passphrase.length < 8) { problem.textContent = s.passphraseShort; return; }
    if (v.passphrase !== v.passagain) { problem.textContent = s.passphraseDifferent; return; }
    ask("backup", { passphrase: v.passphrase }, null, save);
  } }, field(s.passphraseNew, "passphrase", { type: "password", autocomplete: "new-password" }), field(s.passphraseAgain, "passagain", { type: "password", autocomplete: "new-password" }), el("p.hint", s.passphraseText), problem, el("button", s.save));
  show(back(), title(s.save), form);
}
function restore() {
  const problem = el("p.alert", { role: "alert" });
  const form = el("form", { onsubmit: async (e) => {
    e.preventDefault();
    const v = values(form, problem);
    if (!v) return;
    if (v.file.size > 20e6) { problem.textContent = s.tooLarge; return; }
    ask("restore", { passphrase: v.passphrase }, new Uint8Array(await v.file.arrayBuffer()), restore);
  } }, field(s.backupFile, "file", { type: "file" }), field(s.passphrase, "passphrase", { type: "password" }), problem, el("button", s.send));
  show(back(), title(s.restore), form);
}

/** Sends a request and follows it until the TV has answered. [again] shows the form once more, with what was typed. */
async function ask(kind, data, file, again) {
  show(title(s.waiting, s.waitingText), el("div.wait"));
  try {
    let state = (await send(kind, data, file ?? undefined)).data, busy = false;
    while (state.state === "waiting" || state.state === "working") {
      if (state.state === "working" && !busy) { busy = true; show(title(s.working), el("div.wait")); }
      await new Promise((r) => setTimeout(r, 900));
      state = (await send("status")).data;
    }
    if (state.state === "refused") return show(title(s.refused, s.refusedText), el("button", { onclick: menu }, s.back));
    if (state.state === "failed") { again(); const p = app.querySelector(".alert"); if (p) p.textContent = state.text; return; }
    if (kind === "backup") {
      const { file: bytes, data: about } = await send("take"), url = URL.createObjectURL(new Blob([bytes], { type: "application/json" }));
      return show(title(s.saved, s.savedText), el("a.button", { href: url, download: about.name }, s.download));
    }
    show(title(kind === "restore" ? s.restored : s.added(state.name), kind === "restore" ? s.restoredText : s.addedText), el("p.hint", s.done));
  } catch (e) { failed(e); }
}

const code = tidy(decodeURIComponent(location.hash.slice(1)));
// The code leaves the address bar, so it is not kept in the phone's history.
if (code) history.replaceState(null, "", location.pathname);
complete(code) ? start(code) : askCode();
