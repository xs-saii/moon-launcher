import { create } from "zustand";
import { persist } from "zustand/middleware";
import { listen } from "@tauri-apps/api/event";
import { DownloadProgress } from "../hooks/useDownloader";

export type DownloadCategory = "all" | "mods" | "versions" | "updates";

export interface TrackedDownload {
  id: string;
  name: string;
  category: "mods" | "versions" | "updates";
  downloadedBytes: number;
  totalBytes: number;
  percent: number;
  speedBps: number;
  status: "downloading" | "completed" | "error";
  error?: string;
  timestamp: number;
}

interface DownloadStoreState {
  downloads: TrackedDownload[];
  filter: DownloadCategory;
  setFilter: (filter: DownloadCategory) => void;
  addOrUpdateDownload: (download: Partial<TrackedDownload> & { id: string; name: string; category: "mods" | "versions" | "updates" }) => void;
  completeDownload: (id: string) => void;
  clearCompleted: () => void;
}

export const useDownloadStore = create<DownloadStoreState>()(
  persist(
    (set) => ({
      downloads: [],
      filter: "all",

      setFilter: (filter) => set({ filter }),

      addOrUpdateDownload: (item) => {
        set((state) => {
          const existingIndex = state.downloads.findIndex((d) => d.id === item.id);
          if (existingIndex >= 0) {
            const updated = [...state.downloads];
            updated[existingIndex] = {
              ...updated[existingIndex],
              ...item,
            };
            return { downloads: updated };
          }
          const newItem: TrackedDownload = {
            id: item.id,
            name: item.name,
            category: item.category,
            downloadedBytes: item.downloadedBytes || 0,
            totalBytes: item.totalBytes || 0,
            percent: item.percent || 0,
            speedBps: item.speedBps || 0,
            status: item.status || "downloading",
            error: item.error,
            timestamp: item.timestamp || Date.now(),
          };
          return { downloads: [newItem, ...state.downloads].slice(0, 100) };
        });
      },

      completeDownload: (id) => {
        set((state) => ({
          downloads: state.downloads.map((d) =>
            d.id === id ? { ...d, percent: 100, status: "completed" } : d
          ),
        }));
      },

      clearCompleted: () => {
        set((state) => ({
          downloads: state.downloads.filter((d) => d.status === "downloading"),
        }));
      },
    }),
    {
      name: "flux-download-history",
      partialize: (state) => ({
        downloads: state.downloads.filter((d) => d.status === "completed").slice(0, 50),
      }),
    }
  )
);

// Global background listener to capture and categorize all incoming download events
let hasInitListener = false;

export function initGlobalDownloadListener() {
  if (hasInitListener) return;
  hasInitListener = true;

  listen<DownloadProgress>("download://progress", (event) => {
    const payload = event.payload;
    if (!payload || !payload.current_file) return;

    const file = payload.current_file.toLowerCase();
    let category: "mods" | "versions" | "updates" = "mods";

    if (file.includes("setup") || file.includes("update") || file.includes("installer") || file.endsWith(".exe")) {
      category = "updates";
    } else if (
      file.includes("jre") ||
      file.includes("jdk") ||
      file.includes("adoptium") ||
      file.includes("java-") ||
      file.includes("client") ||
      file.includes("intermediary") ||
      file.includes("fabric-loader") ||
      file.includes("libraries") ||
      file.includes("natives") ||
      file.includes("assets") ||
      (file.endsWith(".jar") && !file.includes("fabric-api") && (file.startsWith("1.") || file.startsWith("26.") || file.includes("minecraft")))
    ) {
      category = "versions";
    } else {
      category = "mods";
    }

    const calculatedPercent =
      payload.total_bytes > 0
        ? (payload.downloaded_bytes / payload.total_bytes) * 100
        : payload.percent;

    const percent = Math.min(100, Math.max(1, calculatedPercent || 1));
    const isCompleted = percent >= 99.9 || payload.status === "Completed";

    const id = `dl-${payload.current_file}`;
    useDownloadStore.getState().addOrUpdateDownload({
      id,
      name: payload.current_file,
      category,
      downloadedBytes: payload.downloaded_bytes,
      totalBytes: payload.total_bytes,
      percent,
      speedBps: payload.speed_bps,
      status: isCompleted ? "completed" : "downloading",
      timestamp: Date.now(),
    });
  }).catch(() => {});

  listen("download://completed", () => {
    // Mark any active downloads as completed
    const active = useDownloadStore.getState().downloads.filter((d) => d.status === "downloading");
    active.forEach((d) => useDownloadStore.getState().completeDownload(d.id));
  }).catch(() => {});
}
