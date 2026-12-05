import "server-only";
import { ApiError } from "../api/http";

// Per warm server instance. No secrets, bodies or provider error messages are logged.
const cooling = new Map<string, number>();
let preferred: string | undefined;

export function resetKeyPoolForTests() { cooling.clear(); preferred = undefined; }

export function configuredKeys() {
  const first = Number(process.env.OPEN_ROUTER_KEY_INDEX?.trim() || "1");
  if (!Number.isInteger(first) || first < 1 || first > 20) throw new ApiError(503, "AI_NOT_CONFIGURED", "Invalid AI configuration.");
  const keys = [...new Set(Array.from({ length: 20 }, (_, n) =>
    process.env[`OPEN_ROUTER_KEY_${(first - 1 + n) % 20 + 1}`]?.trim()).filter((v): v is string => !!v))];
  if (!keys.length) throw new ApiError(503, "AI_NOT_CONFIGURED", "Simplify AI is not configured.");
  if (preferred && keys.includes(preferred)) return [preferred, ...keys.filter(k => k !== preferred)];
  return keys;
}

function details(error: unknown): { status?: number; headers?: Record<string, string> | Headers; metadata?: Record<string, unknown> } {
  if (!error || typeof error !== "object") return {};
  const e = error as { statusCode?: number; status?: number; headers?: Record<string, string> | Headers; metadata?: Record<string, unknown> };
  return { status: e.statusCode ?? e.status, headers: e.headers, metadata: e.metadata };
}

function retryDelay(headers?: Record<string, string> | Headers) {
  const value = headers instanceof Headers ? headers.get("retry-after") :
    Object.entries(headers ?? {}).find(([k]) => k.toLowerCase() === "retry-after")?.[1];
  if (!value) return 60_000;
  const seconds = Number(value);
  const delay = Number.isFinite(seconds) ? seconds * 1000 : Date.parse(value) - Date.now();
  return Number.isFinite(delay) ? Math.max(1000, delay) : 60_000;
}

export async function withOpenRouterKey<T>(signal: AbortSignal, work: (apiKey: string) => Promise<T>,
  canRetry: () => boolean = () => true): Promise<T> {
  const keys = configuredKeys();
  let lastStatus = 429;
  for (const key of keys) {
    signal.throwIfAborted();
    if ((cooling.get(key) ?? 0) > Date.now()) continue;
    try {
      const result = await work(key);
      preferred = key;
      cooling.delete(key);
      return result;
    } catch (error) {
      if (signal.aborted) throw error;
      const { status, headers, metadata } = details(error);
      // 403 can be a policy or regional restriction. Only explicit key budget caps qualify.
      const retryable = status === 401 || status === 402 || status === 429 ||
        (status === 403 && metadata?.limit_source === "key_limit");
      if (!retryable) throw error;
      lastStatus = status!;
      cooling.set(key, Date.now() + (status === 429 ? retryDelay(headers) : 5 * 60_000));
      if (preferred === key) preferred = undefined;
      if (!canRetry()) throw error;
    }
  }
  throw new ApiError(lastStatus === 429 ? 429 : 503, lastStatus === 429 ? "AI_RATE_LIMITED" : "AI_KEYS_UNAVAILABLE",
    lastStatus === 429 ? "AI is busy. Try again later." : "AI credentials are temporarily unavailable.");
}
