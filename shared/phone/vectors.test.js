// The same vector is checked in Kotlin (ChannelTest), so both ends stay in step.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { complete, open, seal, tidy, unseal } from "./secure.js";
const v = JSON.parse(readFileSync(new URL("../fixtures/phone.json", import.meta.url)));
const hex = (b) => Buffer.from(b).toString("hex");
test("key and token", () => { const l = open(v.code); assert.equal(hex(l.key), v.key); assert.equal(l.token, v.token); });
test("a sealed message", () => {
  const l = open(v.code), sealed = seal(l.key, "phone", v.data, Buffer.from(v.file), Buffer.from(v.nonce, "hex"));
  assert.equal(hex(sealed), v.sealed);
  const back = unseal(l.key, "phone", sealed);
  assert.deepEqual(back.data, v.data);
  assert.equal(Buffer.from(back.file).toString(), v.file);
  assert.throws(() => unseal(l.key, "tv:1", sealed));
});
test("codes typed by hand", () => { assert.equal(tidy(" abcd-efgh-jkmo "), "ABCDEFGHJKM0"); assert.ok(complete("abcd efgh jkmn")); assert.ok(!complete("ABCD-EFGH")); });
