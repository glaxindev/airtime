// The private channel between a phone and the TV. The Kotlin side is android/app-tv/.../phone/Channel.kt.
// Browsers offer no built-in encryption on plain HTTP pages, so the audited noble libraries are part of the page.
import { gcm } from "@noble/ciphers/aes.js";
import { hmac } from "@noble/hashes/hmac.js";
import { pbkdf2 } from "@noble/hashes/pbkdf2.js";
import { sha256 } from "@noble/hashes/sha2.js";

const text = new TextEncoder(), read = new TextDecoder();
const SALT = "airtime-phone:1", ROUNDS = 50_000;

/** Codes are typed by people, so look-alike letters count as the digit they resemble. */
export const tidy = (code) => code.toUpperCase().replace(/[^0-9A-Z]/g, "").replace(/[IL]/g, "1").replace(/O/g, "0");
export const complete = (code) => /^[0-9A-HJKMNP-TV-Z]{12}$/.test(tidy(code));

export function open(code) {
  const key = pbkdf2(sha256, text.encode(tidy(code)), text.encode(SALT), { c: ROUNDS, dkLen: 32 });
  // The address holds a one-way product of the key, so it can be seen without giving anything away.
  const token = Array.from(hmac(sha256, key, text.encode("token")).slice(0, 16), (b) => b.toString(16).padStart(2, "0")).join("");
  return { key, token };
}

/** [data] is a plain object, [file] optional bytes. [label] ties a message to its direction and number. */
export function seal(key, label, data, file = new Uint8Array(0), nonce = crypto.getRandomValues(new Uint8Array(12))) {
  const head = text.encode(JSON.stringify(data)), plain = new Uint8Array(4 + head.length + file.length);
  new DataView(plain.buffer).setUint32(0, head.length);
  plain.set(head, 4);
  plain.set(file, 4 + head.length);
  const sealed = gcm(key, nonce, text.encode(label)).encrypt(plain), out = new Uint8Array(12 + sealed.length);
  out.set(nonce);
  out.set(sealed, 12);
  return out;
}

export function unseal(key, label, bytes) {
  const plain = gcm(key, bytes.slice(0, 12), text.encode(label)).decrypt(bytes.slice(12));
  const length = new DataView(plain.buffer, plain.byteOffset).getUint32(0);
  return { data: JSON.parse(read.decode(plain.subarray(4, 4 + length))), file: plain.slice(4 + length) };
}
