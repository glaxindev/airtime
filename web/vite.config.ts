import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { readFileSync } from "node:fs";
import { defineConfig, type Plugin } from "vite";

const { version } = JSON.parse(readFileSync(new URL("package.json", import.meta.url), "utf8")) as { version: string };

/**
 * Only the site's own code may run. Lists, artwork and streams may come from anywhere, because users add their own sources.
 * It is written into the finished page, so it holds on every host. The development server needs inline scripts and goes without.
 */
const policy = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; connect-src * data: blob:; img-src * data: blob:; media-src * data: blob:; worker-src 'self' blob:; object-src 'none'; base-uri 'none'; form-action 'none'";
const secure: Plugin = { name: "policy", apply: "build", transformIndexHtml: () => [{ tag: "meta", attrs: { "http-equiv": "Content-Security-Policy", content: policy }, injectTo: "head-prepend" }] };

export default defineConfig({
  define: { __VERSION__: JSON.stringify(version), __VERCEL__: JSON.stringify(process.env.VERCEL === "1") },
  plugins: [secure, react(), tailwindcss()],
  // Found in the worker, too late for the first page load of the development server.
  optimizeDeps: { include: ["dexie", "@noble/hashes/sha2.js", "@noble/hashes/utils.js", "hls.js", "mpegts.js"] },
  server: { port: 5173, strictPort: true, fs: { allow: [".."] } },
  preview: { port: 4173, strictPort: true },
});
