import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

export default defineConfig({
  plugins: [react(), tailwindcss()],
  // Found in the worker, too late for the first page load of the development server.
  optimizeDeps: { include: ["dexie", "@noble/hashes/sha2.js", "@noble/hashes/utils.js", "hls.js", "mpegts.js"] },
  server: { port: 5173, strictPort: true, fs: { allow: [".."] } },
  preview: { port: 4173, strictPort: true },
});
