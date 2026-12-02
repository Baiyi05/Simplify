import { access, readdir, writeFile } from "node:fs/promises";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

// langgraph-sdk currently vendors ESM .js files without their package metadata.
// Lambda disables Node's automatic ESM detection, so restore the missing scope.
// See https://github.com/langchain-ai/openwiki/issues/442.
const sdkDist = dirname(fileURLToPath(import.meta.resolve("@langchain/langgraph-sdk")));
const vendorRoot = join(sdkDist, "node_modules", ".pnpm");
const affected = ["p-retry", "p-timeout", "p-queue", "is-network-error", "eventemitter3"];
let entries;
try { entries = await readdir(vendorRoot, { withFileTypes: true }); }
catch (error) { if (error.code !== "ENOENT") throw error; }

let restored = 0;
for (const entry of entries ?? []) {
  if (!entry.isDirectory()) continue;
  const name = affected.find(candidate => entry.name.startsWith(`${candidate}@`));
  if (!name) continue;
  const directory = join(vendorRoot, entry.name, "node_modules", name);
  await access(directory);
  try {
    await writeFile(join(directory, "package.json"), '{"type":"module"}\n', { flag: "wx" });
    restored++;
  } catch (error) { if (error.code !== "EEXIST") throw error; }
}
console.log(`LangGraph SDK: restored ${restored} missing ESM package scopes.`);
