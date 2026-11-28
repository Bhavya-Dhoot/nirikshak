/// <reference types="vitest/config" />
import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import path from "node:path";

const repoRoot = path.resolve(import.meta.dirname, "..");

export default defineConfig({
  plugins: [react()],
  server: { fs: { allow: [repoRoot] } },
  test: { environment: "node", include: ["src/**/*.test.ts"] },
});
