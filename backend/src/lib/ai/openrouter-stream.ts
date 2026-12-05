import "server-only";

export async function* openRouterText(apiKey: string, model: string, messages: Array<{role: string; content: string}>, signal: AbortSignal) {
  const response = await fetch("https://openrouter.ai/api/v1/chat/completions", {
    method: "POST", signal, headers: { Authorization: `Bearer ${apiKey}`, "Content-Type": "application/json", "X-Title": "Simplify" },
    body: JSON.stringify({ model, messages, temperature: 0, max_tokens: 2048, stream: true }),
  });
  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    throw Object.assign(new Error("Provider unavailable"), { status: response.status, headers: response.headers, metadata: body?.error?.metadata });
  }
  if (!response.body || !response.headers.get("content-type")?.includes("text/event-stream")) throw new Error("Invalid stream");
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "", data = "", finished = false, done = false;
  try {
    while (!done) {
      signal.throwIfAborted();
      const piece = await reader.read();
      buffer += decoder.decode(piece.value, { stream: !piece.done });
      let end: number;
      while ((end = buffer.indexOf("\n")) >= 0) {
        const line = buffer.slice(0, end).replace(/\r$/, "");
        buffer = buffer.slice(end + 1);
        if (line.length > 65536) throw new Error("Event too large");
        if (line.startsWith("data:")) data += line.slice(5).trimStart() + "\n";
        if (data.length > 65536) throw new Error("Event too large");
        if (line !== "" || !data) continue;
        const event = data.trim();
        data = "";
        if (event === "[DONE]") { done = true; break; }
        const chunk = JSON.parse(event);
        if (chunk.error) throw Object.assign(new Error("Provider stream failed"), { status: Number(chunk.error.code) });
        const choice = chunk.choices?.[0];
        if (!choice) continue;
        if (choice.finish_reason) {
          if (choice.finish_reason !== "stop") throw new Error("Incomplete response");
          finished = true;
        }
        const delta = choice.delta?.content;
        if (typeof delta === "string" && delta) yield delta;
      }
      if (buffer.length > 65536) throw new Error("Event too large");
      if (piece.done) break;
    }
    if (!finished || !done) throw new Error("Incomplete response");
  } finally {
    await reader.cancel().catch(() => {});
    reader.releaseLock();
  }
}
