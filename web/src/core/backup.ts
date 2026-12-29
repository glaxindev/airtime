/** The encrypted backup file. The TV and web apps read the same format; see shared/backup.schema.json. */
const FORMAT = "airtime-backup";
export const ITERATIONS = 600_000;

export class BackupError extends Error {
  constructor(readonly wrongPassphrase: boolean) { super(wrongPassphrase ? "Wrong passphrase" : "Not a backup file"); }
}

const utf8 = new TextEncoder();
const toBase64 = (b: Uint8Array) => { let s = ""; for (const x of b) s += String.fromCharCode(x); return btoa(s); };
const fromBase64 = (s: unknown) => Uint8Array.from(atob(String(s)), (c) => c.charCodeAt(0));

async function key(passphrase: string, salt: Uint8Array<ArrayBuffer>, iterations: number, use: KeyUsage) {
  const base = await crypto.subtle.importKey("raw", utf8.encode(passphrase), "PBKDF2", false, ["deriveKey"]);
  return crypto.subtle.deriveKey({ name: "PBKDF2", hash: "SHA-256", salt, iterations }, base, { name: "AES-GCM", length: 256 }, false, [use]);
}
const cipher = (iv: Uint8Array<ArrayBuffer>) => ({ name: "AES-GCM", iv, additionalData: utf8.encode(`${FORMAT}:1`) });

export async function seal(content: string, passphrase: string, iterations = ITERATIONS): Promise<string> {
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const nonce = crypto.getRandomValues(new Uint8Array(12));
  const data = new Uint8Array(await crypto.subtle.encrypt(cipher(nonce), await key(passphrase, salt, iterations, "encrypt"), utf8.encode(content)));
  return JSON.stringify({ format: FORMAT, version: 1, kdf: { name: "PBKDF2-HMAC-SHA256", iterations, salt: toBase64(salt) }, cipher: "AES-256-GCM", nonce: toBase64(nonce), data: toBase64(data) });
}

export async function open(file: string, passphrase: string): Promise<string> {
  let salt, nonce, data, iterations: number;
  try {
    const root = JSON.parse(file);
    iterations = root.kdf.iterations;
    // The limit stops a prepared file from keeping the device busy for hours.
    if (root.format !== FORMAT || root.version !== 1 || !(iterations >= 1 && iterations <= 5_000_000)) throw new BackupError(false);
    [salt, nonce, data] = [fromBase64(root.kdf.salt), fromBase64(root.nonce), fromBase64(root.data)];
  } catch { throw new BackupError(false); }
  try {
    return new TextDecoder().decode(await crypto.subtle.decrypt(cipher(nonce), await key(passphrase, salt, iterations, "decrypt"), data));
  } catch { throw new BackupError(true); }
}
