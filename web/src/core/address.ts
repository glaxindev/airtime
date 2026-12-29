import type { ItemType, Login } from "./models";

export interface Address { server: string; login?: Login }

const HOST = /^(\[[0-9a-f:.]+\]|[^/?#:@\s]+)(?::(\d{1,5}))?$/i;

/** Turns whatever was pasted into a server address, and finds a login inside a playlist link. Undefined if it is not one. */
export function parseAddress(input: string): Address | undefined {
  let text = input.replace(/\s/g, "").replace(/^(https?)\/\//i, "$1://");
  let scheme = "http";
  for (;;) {
    const match = /^([a-z][a-z0-9+.-]*):\/*/i.exec(text);
    if (!match) break;
    const name = match[1]!.toLowerCase();
    if (name !== "http" && name !== "https") {
      // "example.com:8080" looks like a scheme too.
      if (/^\d/.test(text.slice(name.length + 1))) break;
      return undefined;
    }
    scheme = name;
    text = text.slice(match[0].length);
  }
  const authority = text.split(/[/?#]/, 1)[0]!;
  const match = HOST.exec(authority.slice(authority.lastIndexOf("@") + 1));
  if (!match) return undefined;
  const [, host, port] = match;
  if (port && (+port < 1 || +port > 65535)) return undefined;
  const server = `${scheme}://${host!.toLowerCase()}${!port || port === (scheme === "https" ? "443" : "80") ? "" : `:${port}`}`;
  const query = new Map((text.split("?").slice(1).join("?").split("#")[0] ?? "").split("&").filter((p) => p.includes("=")).map((p) => {
    const at = p.indexOf("=");
    return [p.slice(0, at).toLowerCase(), decode(p.slice(at + 1))];
  }));
  const username = query.get("username");
  const password = query.get("password");
  return { server, login: username && password ? { username, password } : undefined };
}

export function decode(text: string): string {
  try { return decodeURIComponent(text.replaceAll("+", " ")); } catch { return text; }
}

/** Escapes everything except letters, digits and - . _ ~ so it is safe inside a path or a query. */
export const escape = (text: string) => encodeURIComponent(text).replace(/[!'()*]/g, (c) => `%${c.charCodeAt(0).toString(16).toUpperCase()}`);

export function playerApi(server: string, login: Login, action?: string, extra: Record<string, string> = {}): string {
  const rest = Object.entries(extra).map(([k, v]) => `&${k}=${escape(v)}`).join("");
  return `${server}/player_api.php?username=${escape(login.username)}&password=${escape(login.password)}${action ? `&action=${action}` : ""}${rest}`;
}

/** `ext` is "ts" or "m3u8" for live, and the container for movies and episodes. */
export const xtreamLink = (server: string, login: Login, type: ItemType, id: string, ext: string) =>
  `${server}/${type}/${escape(login.username)}/${escape(login.password)}/${escape(id)}.${escape(ext)}`;

/** Removes logins from text that may be logged, shown or shared. */
export const redact = (text: string) => text
  .replace(/:\/\/[^/@\s]+@/g, "://***@")
  .replace(/([?&](?:username|password|user|pass|token|key|auth|sig|signature)=)[^&\s"']*/gi, "$1***")
  .replace(/(:\/\/[^/\s]+\/(?:live\/|movie\/|series\/|timeshift\/)?)[^/\s?]+\/[^/\s?]+(\/\d+(?:\.\w+)?)/g, "$1***/***$2");

/** Playlist links repeat the login in every line. Only the source keeps it; the list stores markers. */
export const hideLogin = (url: string, login?: Login) => !login ? url
  : url.replace(`/${escape(login.username)}/${escape(login.password)}/`, "/{user}/{pass}/").replace(`/${login.username}/${login.password}/`, "/{user}/{pass}/");
export const fillLogin = (url: string, login?: Login) => !login ? url
  : url.replace("/{user}/{pass}/", () => `/${escape(login.username)}/${escape(login.password)}/`);
