"use strict";

/**
 * Opens a downloaded recipe list (contracts/list.md §3): the list wrapped together with the maintainer's
 * signatures. Whoever serves the file, or stands between the server and that place, cannot change what the parser
 * reads without the maintainer's private key. ECDSA P-256 with SHA-256, as in the app.
 */

const crypto = require("node:crypto");
const { trimBlank } = require("./text.js");

/** A downloaded file is never bigger than this. */
const MAX_BYTES = 2 * 1024 * 1024;

/** The wrapping this parser opens. */
const SCHEMA = 1;

/** In front of the signed bytes, so that something else signed with the same key cannot pass for a recipe list. */
const PREFIX = Buffer.from("pickyrelay-recipes/1\n", "ascii");

/** Only this many signatures are looked at, the first ones. */
const MAX_SIGNATURES = 8;

const BASE64 = /^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}(?:==)?|[A-Za-z0-9+/]{3}=?)?$/;

/** The bytes a standard Base64 text stands for; null when it is not one (Buffer alone would skip what it does not know). */
function decode(base64) {
  return typeof base64 === "string" && BASE64.test(base64) ? Buffer.from(base64, "base64") : null;
}

/** The key of a line (X.509 SubjectPublicKeyInfo in Base64), or null when the line is no P-256 key. */
function publicKey(line) {
  if (typeof line !== "string") return null;
  const der = decode(trimBlank(line));
  if (der === null) return null;
  try {
    const key = crypto.createPublicKey({ key: der, format: "der", type: "spki" });
    const curve = key.asymmetricKeyDetails && key.asymmetricKeyDetails.namedCurve;
    return key.asymmetricKeyType === "ec" && curve === "prime256v1" ? key : null;
  } catch (e) {
    return null;
  }
}

function signs(key, list, signature) {
  try {
    return crypto.verify("sha256", Buffer.concat([PREFIX, list]), { key, dsaEncoding: "der" }, signature);
  } catch (e) {
    return false;
  }
}

/**
 * The bytes of the list inside `file`, when one of its signatures is by one of `publicKeys`; else null. Nothing of
 * a file that is not taken is used. A file, a key or a signature that is broken gives null, never an exception.
 *
 * @param {Uint8Array | string} file the downloaded file as it came
 * @param {string[]} publicKeys X.509 SubjectPublicKeyInfo in Base64, one line each, as brand.json holds them.
 *   With none, no downloaded list is ever taken.
 * @returns {Buffer | null}
 */
function open(file, publicKeys) {
  if (typeof file !== "string" && !(file instanceof Uint8Array)) return null;
  const bytes = typeof file === "string" ? Buffer.from(file, "utf8") : Buffer.from(file.buffer, file.byteOffset, file.byteLength);
  if (bytes.length > MAX_BYTES || !Array.isArray(publicKeys) || publicKeys.length === 0) return null;
  const keys = publicKeys.map(publicKey).filter((key) => key !== null);
  if (keys.length === 0) return null;
  let wrapping;
  try {
    wrapping = JSON.parse(bytes.toString("utf8"));
  } catch (e) {
    return null;
  }
  if (typeof wrapping !== "object" || wrapping === null || Array.isArray(wrapping)) return null;
  if (wrapping.schema !== SCHEMA || typeof wrapping.list !== "string" || !Array.isArray(wrapping.signatures)) return null;
  const list = decode(wrapping.list);
  if (list === null) return null;
  for (const entry of wrapping.signatures.slice(0, MAX_SIGNATURES)) {
    const signature = decode(entry);
    if (signature === null) continue;
    if (keys.some((key) => signs(key, list, signature))) return list;
  }
  return null;
}

module.exports = { open, MAX_BYTES, MAX_SIGNATURES };
