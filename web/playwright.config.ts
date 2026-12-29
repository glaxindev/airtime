import { defineConfig } from "@playwright/test";

export default defineConfig({
  testDir: "tests",
  timeout: 30_000,
  workers: 3,
  reporter: [["list"]],
  // The finished build, as users get it: `npm run test:e2e` makes it first. React's development version is several times slower.
  // Real Chrome, because plain Chromium has no H.264 or AAC.
  use: { baseURL: "http://localhost:4173", channel: "chrome", serviceWorkers: "block", viewport: { width: 1280, height: 720 }, launchOptions: { args: ["--autoplay-policy=no-user-gesture-required", "--mute-audio"] } },
  webServer: [
    { command: "npm run preview -- --port 4173 --strictPort --outDir dist-test", port: 4173, reuseExistingServer: true },
    ...[8191, 8192, 8193].map((port) => ({ command: `node ../shared/test-streams/server.mjs ${port}`, port, reuseExistingServer: true })), // One for each worker
  ],
});
