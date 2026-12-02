export function GET() {
  return Response.json({ service: "Simplify AI backend", version: "0", health: "/health" });
}
