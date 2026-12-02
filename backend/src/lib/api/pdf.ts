import { extractText, getDocumentProxy } from "unpdf";
import { ApiError } from "./http";

export async function statementText(data: string) {
  let document;
  try {
    document = await getDocumentProxy(new Uint8Array(Buffer.from(data, "base64")));
    if (document.numPages > 20) throw new ApiError(413, "PDF_TOO_LARGE", "Split statements into at most 20 pages.");
    const { text } = await extractText(document, { mergePages: false });
    const pages = text as string[];
    if (pages.some(page => page.trim().length < 15)) {
      throw new ApiError(422, "UNREADABLE_FILE", "Use a text PDF; scanned or empty pages are not supported.");
    }
    const combined = pages.join("\n\n");
    if (combined.length > 80_000) throw new ApiError(413, "PDF_TOO_LARGE", "Split this statement into smaller files.");
    // Drop common identity header rows before sending statement text upstream.
    return combined.split("\n").filter(line => !/^\s*(?:wallet\s*(?:id|number|no\.?)|account\s*(?:id|number|no\.?)|(?:mobile|phone|telephone)\s*(?:number|no\.?)?)\s*[:#]/i.test(line))
      .join("\n").replace(/(?:\+?60|0)1\d[-\s]?\d{3,4}[-\s]?\d{4}\b/g, "[phone redacted]");
  } catch (error) {
    if (error instanceof ApiError) throw error;
    throw new ApiError(422, "UNREADABLE_FILE", "Couldn't read file. Upload an unlocked text PDF.");
  } finally { await document?.loadingTask.destroy(); }
}
