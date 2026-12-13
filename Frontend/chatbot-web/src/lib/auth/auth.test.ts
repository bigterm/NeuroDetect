import { describe, expect, it } from "vitest";
import { openTransaction, sealTransaction, type AuthTransaction } from "./transaction";
import { applicationRoles, decodeAccessToken } from "./session";

// 32 bytes base64 encoded for testing
process.env.AUTH_TRANSACTION_SECRET = Buffer.alloc(32, 7).toString("base64");

describe("AuthTransaction (AES-256-GCM)", () => {
  it("seals and unseals transaction round-trip", () => {
    const tx: AuthTransaction = {
      verifier: "test-verifier-string-1234567890",
      state: "state-abc",
      nonce: "nonce-xyz",
      returnTo: "/parent/dashboard",
      expiresAt: Date.now() + 60_000,
    };

    const sealed = sealTransaction(tx);
    expect(typeof sealed).toBe("string");
    expect(sealed.length).toBeGreaterThan(30);

    const opened = openTransaction(sealed);
    expect(opened).toEqual(tx);
  });

  it("rejects an expired transaction", () => {
    const tx: AuthTransaction = {
      verifier: "test-verifier",
      state: "state-abc",
      nonce: "nonce-xyz",
      returnTo: "/",
      expiresAt: Date.now() - 1000,
    };

    const sealed = sealTransaction(tx);
    expect(() => openTransaction(sealed)).toThrow("Authentication transaction expired");
  });

  it("rejects tampered transaction ciphertext", () => {
    const tx: AuthTransaction = {
      verifier: "test-verifier",
      state: "state-abc",
      nonce: "nonce-xyz",
      returnTo: "/",
      expiresAt: Date.now() + 60_000,
    };

    const sealed = sealTransaction(tx);
    // Tamper with one character
    const tampered = sealed.substring(0, 10) + (sealed[10] === "a" ? "b" : "a") + sealed.substring(11);
    expect(() => openTransaction(tampered)).toThrow();
  });
});

describe("Token decoding and applicationRoles", () => {
  function makeJwt(payload: Record<string, unknown>): string {
    const header = Buffer.from(JSON.stringify({ alg: "RS256", typ: "JWT" })).toString("base64url");
    const body = Buffer.from(JSON.stringify(payload)).toString("base64url");
    const sig = Buffer.from("dummy-signature").toString("base64url");
    return `${header}.${body}.${sig}`;
  }

  it("decodes valid JWT payload", () => {
    const token = makeJwt({ sub: "user-123", email: "user@example.com" });
    const decoded = decodeAccessToken(token);
    expect(decoded.sub).toBe("user-123");
    expect(decoded.email).toBe("user@example.com");
  });

  it("throws on malformed token", () => {
    expect(() => decodeAccessToken("not.a.valid.jwt.token")).toThrow("Malformed access token");
    expect(() => decodeAccessToken("not-even-parts")).toThrow("Malformed access token");
  });

  it("extracts PARENT, DOCTOR, ADMIN roles correctly", () => {
    const parentToken = makeJwt({
      realm_access: { roles: ["PARENT", "default-roles-neurodetect", "offline_access"] },
    });
    expect(applicationRoles(parentToken)).toEqual(["PARENT"]);

    const doctorToken = makeJwt({
      realm_access: { roles: ["DOCTOR", "some_other_role"] },
    });
    expect(applicationRoles(doctorToken)).toEqual(["DOCTOR"]);

    const adminToken = makeJwt({
      realm_access: { roles: ["ADMIN", "PARENT"] },
    });
    expect(applicationRoles(adminToken)).toEqual(["ADMIN", "PARENT"]);
  });

  it("returns empty array when realm_access or roles are missing", () => {
    const tokenWithoutRoles = makeJwt({ sub: "user-456" });
    expect(applicationRoles(tokenWithoutRoles)).toEqual([]);

    const tokenWithInvalidRoles = makeJwt({ realm_access: { roles: "not-an-array" } });
    expect(applicationRoles(tokenWithInvalidRoles)).toEqual([]);
  });
});
