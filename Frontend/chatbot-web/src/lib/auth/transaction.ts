import "server-only";

import { createCipheriv, createDecipheriv, randomBytes } from "node:crypto";
import { required } from "./config";

export const TRANSACTION_COOKIE = "nd_oidc_transaction";

export interface AuthTransaction {
  verifier: string;
  state: string;
  nonce: string;
  returnTo: string;
  expiresAt: number;
}

function key() {
  const value = Buffer.from(required("AUTH_TRANSACTION_SECRET"), "base64");
  if (value.length !== 32) throw new Error("AUTH_TRANSACTION_SECRET must decode to exactly 32 bytes");
  return value;
}

export function sealTransaction(transaction: AuthTransaction): string {
  const nonce = randomBytes(12);
  const cipher = createCipheriv("aes-256-gcm", key(), nonce);
  cipher.setAAD(Buffer.from("neurodetect-oidc-transaction-v1"));
  const ciphertext = Buffer.concat([cipher.update(JSON.stringify(transaction), "utf8"), cipher.final()]);
  return Buffer.concat([nonce, cipher.getAuthTag(), ciphertext]).toString("base64url");
}

export function openTransaction(value: string): AuthTransaction {
  const bytes = Buffer.from(value, "base64url");
  if (bytes.length < 29) throw new Error("Invalid authentication transaction");
  const decipher = createDecipheriv("aes-256-gcm", key(), bytes.subarray(0, 12));
  decipher.setAAD(Buffer.from("neurodetect-oidc-transaction-v1"));
  decipher.setAuthTag(bytes.subarray(12, 28));
  const transaction = JSON.parse(Buffer.concat([decipher.update(bytes.subarray(28)), decipher.final()]).toString("utf8")) as AuthTransaction;
  if (transaction.expiresAt < Date.now()) throw new Error("Authentication transaction expired");
  return transaction;
}
