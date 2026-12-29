import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "./app/App";
import "./index.css";

// The app's own files stay on this device, so the installed app also opens without internet.
if (import.meta.env.PROD && "serviceWorker" in navigator) void navigator.serviceWorker.register("/sw.js").catch(() => {});

createRoot(document.getElementById("root")!).render(<StrictMode><App /></StrictMode>);

// After the app, so counting never delays it.
if (__VERCEL__) void import("./stats").then((s) => s.start()).catch(() => {});
