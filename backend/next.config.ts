import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  poweredByHeader: false,
  // Keep the Node.js agent SDK and its optional sandbox integrations native.
  serverExternalPackages: ["deepagents", "langchain", "@langchain/core", "@langchain/openrouter", "unpdf"],
  outputFileTracingIncludes: {
    "/*": ["./node_modules/@langchain/langgraph-sdk/dist/node_modules/.pnpm/*/node_modules/*/package.json"],
  },
};

export default nextConfig;
