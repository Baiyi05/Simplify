import { z } from "zod";
import { categoriesSchema } from "./schemas";

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string) { super(message); }
}

export function jsonResponse(data: unknown, status = 200) {
  return Response.json(data, { status, headers: { "Cache-Control": "no-store" } });
}

export function withErrors(handler: (request: Request) => Promise<Response>) {
  return async (request: Request) => {
    try { return await handler(request); }
    catch (error) {
      if (error instanceof ApiError) {
        return jsonResponse({ error: { code: error.code, message: error.message } }, error.status);
      }
      // Never return/log raw provider errors: they can contain financial data or credentials.
      return jsonResponse({ error: { code: "INTERNAL_ERROR", message: "Couldn't reach Simplify AI." } }, 500);
    }
  };
}

// Enforce the limit while reading, including requests without Content-Length.
async function limitedBody(request: Request, limit: number) {
  const declared = request.headers.get("content-length");
  if (declared && Number(declared) > limit) throw new ApiError(413, "BODY_TOO_LARGE", "Request is too large.");
  const reader = request.body?.getReader();
  if (!reader) throw new ApiError(400, "INVALID_BODY", "Request body is required.");
  const chunks: Uint8Array[] = [];
  let size = 0;
  try {
    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      size += value.byteLength;
      if (size > limit) {
        await reader.cancel();
        throw new ApiError(413, "BODY_TOO_LARGE", "Request is too large.");
      }
      chunks.push(value);
    }
  } finally { reader.releaseLock(); }
  return Buffer.concat(chunks, size);
}

export async function readJson<T extends z.ZodType>(request: Request, schema: T): Promise<z.output<T>> {
  if (request.headers.get("content-type")?.split(";")[0].trim().toLowerCase() !== "application/json") {
    throw new ApiError(415, "UNSUPPORTED_MEDIA_TYPE", "Use application/json.");
  }
  const body = await limitedBody(request, 1024 * 1024);
  let data: unknown;
  try { data = JSON.parse(body.toString("utf8")); }
  catch { throw new ApiError(400, "INVALID_JSON", "Malformed JSON body."); }
  const result = schema.safeParse(data);
  if (!result.success) throw new ApiError(400, "INVALID_REQUEST", "Request does not match the API contract.");
  return result.data;
}

const MAX_FILE_BYTES = 4 * 1024 * 1024;
export async function readUpload(request: Request, field: "file" | "image") {
  const contentType = request.headers.get("content-type") ?? "";
  if (!contentType.toLowerCase().startsWith("multipart/form-data;")) {
    throw new ApiError(415, "UNSUPPORTED_MEDIA_TYPE", "Use multipart/form-data.");
  }
  const body = await limitedBody(request, MAX_FILE_BYTES + 64 * 1024);
  let form: FormData;
  try { form = await new Response(body, { headers: { "Content-Type": contentType } }).formData(); }
  catch { throw new ApiError(400, "INVALID_MULTIPART", "Malformed multipart body."); }
  const fields = [...form.entries()];
  const files = fields.filter(([name]) => name === field);
  const categoryFields = fields.filter(([name]) => name === "categories");
  if (files.length !== 1 || !(files[0][1] instanceof File) || categoryFields.length > 1 || fields.length !== files.length + categoryFields.length) {
    throw new ApiError(400, "INVALID_UPLOAD", `Send one '${field}' file and optional categories.`);
  }
  let categories: z.infer<typeof categoriesSchema> | undefined;
  if (categoryFields.length) {
    const raw = categoryFields[0][1];
    if (typeof raw !== "string" || raw.length > 20000) throw new ApiError(400, "INVALID_CATEGORIES", "Invalid category catalogue.");
    try { categories = categoriesSchema.parse(JSON.parse(raw)); }
    catch { throw new ApiError(400, "INVALID_CATEGORIES", "Invalid category catalogue."); }
  }
  const file = files[0][1] as File;
  if (file.size === 0) throw new ApiError(400, "EMPTY_FILE", "The uploaded file is empty.");
  if (file.size > MAX_FILE_BYTES) throw new ApiError(413, "FILE_TOO_LARGE", "File limit is 4 MiB.");
  const bytes = Buffer.from(await file.arrayBuffer());
  let mime: string | undefined;
  if (bytes.subarray(0, 5).toString("ascii") === "%PDF-") mime = "application/pdf";
  if (bytes.subarray(0, 8).equals(Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]))) mime = "image/png";
  if (bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) mime = "image/jpeg";
  if (bytes.subarray(0, 4).toString() === "RIFF" && bytes.subarray(8, 12).toString() === "WEBP") mime = "image/webp";
  if (!mime || (field === "file" ? mime !== "application/pdf" : !mime.startsWith("image/")) ||
      (file.type && file.type !== "application/octet-stream" && file.type !== mime)) {
    throw new ApiError(415, "UNSUPPORTED_FILE", field === "file" ? "Upload a PDF file." : "Upload a PNG, JPEG or WebP image.");
  }
  return { mime, data: bytes.toString("base64"), categories };
}
