import { defineConfig } from "@playwright/test";

export default defineConfig({
  testDir: "tests",
  timeout: 30_000,
  workers: 1, // The tests count connections on one shared server.
  reporter: [["list"]],
  // Real Chrome, because plain Chromium has no H.264 or AAC.
  use: { baseURL: "http://localhost:5173", channel: "chrome", viewport: { width: 1280, height: 720 }, launchOptions: { args: ["--autoplay-policy=no-user-gesture-required", "--mute-audio"] } },
  webServer: [
    { command: "npm run dev", port: 5173, reuseExistingServer: true },
    { command: "node ../shared/test-streams/server.mjs", port: 8090, reuseExistingServer: true },
  ],
});
