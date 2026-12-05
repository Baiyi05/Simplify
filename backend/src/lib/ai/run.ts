import "server-only";
import { HumanMessage, type MessageContent } from "@langchain/core/messages";
import { z } from "zod";
import { createSimplifyAgent } from "./agent";
import { withOpenRouterKey } from "./keys";
import { ApiError } from "../api/http";

export async function runStructured<T extends z.ZodObject>(
  schema: T, instruction: string, content: MessageContent, request: Request,
  kind: "text" | "vision" = "text", longOutput = false,
): Promise<z.output<T>> {
  const maxOutputTokens = longOutput && typeof content === "string"
    ? Math.min(8000, Math.max(2048, Math.ceil(content.length / 2))) : 2048;
  const timeout = AbortSignal.timeout(90_000);
  const signal = AbortSignal.any([timeout, request.signal]);
  try {
    const result = await withOpenRouterKey(signal, async key => {
      let agent;
      try { agent = createSimplifyAgent(schema, kind, maxOutputTokens, key); }
      catch { throw new ApiError(503, "AI_NOT_CONFIGURED", "Simplify AI is not configured."); }
      return agent.invoke({ messages: [
      new HumanMessage({ content: instruction }), new HumanMessage({ content }),
    ] }, { signal, recursionLimit: 8 });
    });
    const parsed = schema.safeParse(result.structuredResponse);
    if (!parsed.success) throw new ApiError(502, "INVALID_AI_RESPONSE", "Simplify AI returned an invalid result.");
    return parsed.data;
  } catch (error) {
    if (error instanceof ApiError) throw error;
    if (signal.aborted) throw new ApiError(504, "AI_TIMEOUT", "Simplify AI timed out.");
    throw new ApiError(502, "AI_UNAVAILABLE", "Couldn't reach Simplify AI.");
  }
}
