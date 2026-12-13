import React from "react";
import ReactDOM from "react-dom/client";
import App from "./App";
import "@fontsource-variable/inter";
import "./index.css";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { initGlobalDownloadListener } from "./stores/useDownloadStore";

// Initialize global download event listener for the Download Center
initGlobalDownloadListener();

// Globally disable WebView2 / Edge default context menu
window.addEventListener("contextmenu", (e) => e.preventDefault(), true);
document.addEventListener("contextmenu", (e) => e.preventDefault(), true);

ReactDOM.createRoot(document.getElementById("root") as HTMLElement).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);

// Seamlessly reveal window after first paint to eliminate any white flash
requestAnimationFrame(() => {
  try {
    getCurrentWindow().show().catch(() => {});
    getCurrentWindow().setFocus().catch(() => {});
  } catch {
    // Browser / mock environment fallback
  }
});

