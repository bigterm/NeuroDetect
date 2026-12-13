export function createRequestId(scope: string): string {
  const safeScope = scope.toLowerCase().replace(/[^a-z0-9-]/g, "-").slice(0, 24);
  const randomPart = globalThis.crypto?.randomUUID?.() ??
    `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`;
  return `${safeScope}-${randomPart}`.slice(0, 128);
}
