import { sha256 } from "@noble/hashes/sha2.js";
import { bytesToHex, utf8ToBytes } from "@noble/hashes/utils.js";

/** A stable id for a link that has none. The Android app makes the same one, so backups work across apps. */
export const hash = (text: string) => bytesToHex(sha256(utf8ToBytes(text)).subarray(0, 8));
