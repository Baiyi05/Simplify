import "server-only";
import { configuredKeys } from "./keys";

export function getOpenRouterConfig(kind: "text" | "vision" = "text") {
  const index = process.env.OPEN_ROUTER_KEY_INDEX?.trim() || "1";
  if (!/^(?:[1-9]|1\d|20)$/.test(index)) {
    throw new Error("OPEN_ROUTER_KEY_INDEX must be an integer from 1 to 20.");
  }
  const apiKey = configuredKeys()[0];
  if (!apiKey) {
    throw new Error(`Missing OPEN_ROUTER_KEY_${index} in server environment.`);
  }
  const model = (kind === "vision" ? process.env.OPENROUTER_VISION_MODEL : process.env.OPENROUTER_MODEL)?.trim();
  if (!model) {
    throw new Error("Set the OpenRouter model ID in the server environment.");
  }
  return { apiKey, model };
}
