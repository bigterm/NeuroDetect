import "server-only";

import * as oidc from "openid-client";

const issuer = process.env.KEYCLOAK_ISSUER_URI ?? "http://127.0.0.1:8080/realms/neurodetect";
export const webClientId = process.env.KEYCLOAK_WEB_CLIENT_ID ?? "neurodetect-web";
const serviceClientId = process.env.KEYCLOAK_BFF_CLIENT_ID ?? "neurodetect-bff-service";

let webConfigPromise: Promise<oidc.Configuration> | undefined;
let serviceConfigPromise: Promise<oidc.Configuration> | undefined;

const discoveryOptions = issuer.startsWith("http://")
  ? { execute: [oidc.allowInsecureRequests] }
  : undefined;

export function webOidcConfig() {
  webConfigPromise ??= oidc.discovery(
    new URL(issuer),
    webClientId,
    undefined,
    undefined,
    discoveryOptions,
  );
  return webConfigPromise;
}

export function serviceOidcConfig() {
  const secret = required("KEYCLOAK_BFF_CLIENT_SECRET");
  serviceConfigPromise ??= oidc.discovery(
    new URL(issuer),
    serviceClientId,
    { client_secret: secret },
    oidc.ClientSecretPost(secret),
    discoveryOptions,
  );
  return serviceConfigPromise;
}

export function applicationUrl() {
  return process.env.APP_BASE_URL ?? "http://localhost:3000";
}

export function identityServiceUrl() {
  return (process.env.IDENTITY_SERVICE_URL ?? "http://127.0.0.1:8084").replace(/\/$/, "");
}

export function required(name: string): string {
  const value = process.env[name];
  if (!value) throw new Error(`${name} is required`);
  return value;
}
