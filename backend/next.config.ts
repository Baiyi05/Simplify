import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  poweredByHeader: false,
  // Keep the Node.js agent SDK and its optional sandbox integrations native.
  serverExternalPackages: ["deepagents", "langchain", "@langchain/core", "@langchain/openrouter", "unpdf"],
};

export default nextConfig;
