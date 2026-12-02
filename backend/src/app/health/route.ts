export const dynamic = "force-dynamic";

// Liveness only; no OpenRouter request or configuration disclosure.
export function GET() {
  return Response.json({ status: "ok" }, {
    headers: { "Cache-Control": "no-store" },
  });
}
