import { readFileSync } from "node:fs";
import { expect, test } from "vitest";
import cases from "../../../shared/fixtures/cases.json";
import want from "../../../shared/fixtures/oddities.json";
import { fillLogin, hideLogin, parseAddress, redact, xtreamLink } from "./address";
import { open, seal } from "./backup";
import { M3uReader, type M3uEntry } from "./m3u";
import type { ItemType } from "./models";
import { cleanName, decodeTitle, isAdult } from "./names";
import { explain, findSaved, liveFormats, nextAttempt } from "./playback";
import { RecordReader } from "./records";
import { readAccount, readEpisodes, readLive } from "./xtream";

// The Android app runs the same cases, in SharedCasesTest.kt.
const fixture = (name: string) => readFileSync(new URL(`../../../shared/fixtures/${name}`, import.meta.url), "utf8").replaceAll("\r\n", "\n");

test.each(cases.address)("address $in", (c) => {
  const got = parseAddress(c.in);
  expect([got?.server ?? null, got?.login?.username, got?.login?.password]).toEqual([c.server, c.username, c.password]);
});
test.each(cases.cleanName)("clean name $in", (c) => expect(cleanName(c.in)).toBe(c.out));
test.each(cases.adult)("adult $in", (c) => expect(isAdult(c.in)).toBe(c.out));
test.each(cases.title)("title $in", (c) => expect(decodeTitle(c.in)).toBe(c.out));
test.each(cases.redact)("redact $in", (c) => expect(redact(c.in)).toBe(c.out));
test.each(cases.xtreamLink)("link $out", (c) => expect(xtreamLink(c.server, c, c.type as ItemType, c.id, c.ext)).toBe(c.out));
test.each(cases.help)("help $why", (c) => expect(explain(c)).toEqual({ cause: c.cause, certain: c.certain }));
test.each(cases.favourite)("favourite $why", (c) => {
  const items = c.items.map(([id, name]) => ({ id: id!, cleanName: name! }));
  const saved = { id: c.saved[0]!, cleanName: c.saved[1]! };
  expect(findSaved(saved, items.find((i) => i.id === saved.id), () => items.find((i) => i.cleanName === saved.cleanName))?.id ?? null).toBe(c.out);
});

const text = fixture("oddities.m3u");
test.each([["LF", text], ["CRLF", text.replaceAll("\n", "\r\n")], ["CR", text.replaceAll("\n", "\r")], ["BOM", `\uFEFF${text}`], ["no header", text.slice(text.indexOf("\n") + 1)]])("playlist with %s", (_, playlist) => {
  for (const size of [1, 7, 1e6]) {
    const got: M3uEntry[] = [];
    const reader = new M3uReader((e) => got.push(e));
    for (let i = 0; i < playlist.length; i += size) reader.push(playlist.slice(i, i + size));
    reader.end();
    expect(reader.skipped).toBe(want.skipped);
    expect(got.map(({ id: _id, ...e }) => JSON.parse(JSON.stringify(e)))).toEqual(want.items.map(({ id: _id, ...e }: Record<string, unknown>) => e));
    want.items.forEach((w, i) => { if ("id" in w) expect(got[i]!.id).toBe(w.id); });
  }
});

test("one broken record does not lose the rest, whatever the read size", () => {
  const messy = fixture("messy-live.json");
  for (const size of [1, 13, 1e6]) {
    const ids: string[] = [];
    const reader = new RecordReader((o) => { const item = readLive(o); if (item) ids.push(item.id); });
    for (let i = 0; i < messy.length; i += size) reader.push(messy.slice(i, i + size));
    reader.end();
    expect(ids).toEqual(["10001", "10002", "10004", "10006", "10007", "10008"]);
  }
});

test("a runaway record does not stop the list", () => {
  let n = 0;
  const reader = new RecordReader((o) => { if (readLive(o)) n++; });
  reader.push(`[{"stream_id":1,"name":"open,${"x".repeat(300_000)}},${Array.from({ length: 499 }, (_, i) => `{"stream_id":${i + 2},"name":"Channel"}`).join(",")}]`);
  reader.end();
  expect(n).toBe(499);
});

test("accounts", () => {
  const account = (user: object) => readAccount({ user_info: user, server_info: [] }, 1000);
  expect(account({ auth: "1", status: "Active", exp_date: null, max_connections: "2" })).toMatchObject({ status: "active", max: 2, expires: undefined });
  expect(account({ auth: 1, status: "Active", exp_date: "999" }).status).toBe("expired");
  expect(account({ auth: 1, status: "Banned" }).status).toBe("banned");
  expect(() => account({ auth: 0 })).toThrow("WrongLogin");
  expect(() => readAccount({}, 0)).toThrow("NotThisKind");
});

test("episodes as object or list", () => {
  const one = [{ id: "5", episode_num: "2", season: 1, info: [] }, { id: 4, episode_num: 1, season: "1", info: { duration_secs: "60" } }];
  for (const episodes of [{ 1: one }, [one], one]) expect(readEpisodes("9", { episodes }).map((e) => [e.id, e.seconds])).toEqual([["4", 60], ["5", undefined]]);
  expect(readEpisodes("9", { episodes: [] })).toEqual([]);
});

test("retries twice, switches format, then stops", () => {
  expect([nextAttempt(0, 1, 2, true), nextAttempt(0, 2, 2, true), nextAttempt(0, 3, 2, true), nextAttempt(1, 1, 2, true)]).toEqual([{ format: 0, waitMs: 1000 }, { format: 0, waitMs: 2500 }, { format: 1, waitMs: 0 }, undefined]);
  expect(nextAttempt(0, 1, 2, false)).toEqual({ format: 1, waitMs: 0 });
  expect(liveFormats(["ts", "m3u8", "rtmp"], "ts")).toEqual(["ts", "m3u8"]);
});

test("playlists keep no login", () => {
  const login = { username: "ana+b", password: "p&w$&" };
  const hidden = hideLogin(xtreamLink("http://h", login, "live", "1", "ts"), login);
  expect(hidden).toBe("http://h/live/{user}/{pass}/1.ts");
  expect(fillLogin(hidden, login)).toBe(xtreamLink("http://h", login, "live", "1", "ts"));
});

test("backup", async () => {
  const sealed = await seal('{"a":"é"}', "pässphrase", 1000);
  expect(await open(sealed, "pässphrase")).toBe('{"a":"é"}');
  await expect(open(sealed, "wrong")).rejects.toMatchObject({ wrongPassphrase: true });
  await expect(open("hello", "x")).rejects.toMatchObject({ wrongPassphrase: false });
  expect(await open(JSON.stringify(cases.backup.file), cases.backup.passphrase)).toBe(cases.backup.content);
});
