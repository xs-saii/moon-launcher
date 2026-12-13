import { useState, useEffect } from "react";

export interface DownloadProgress {
  total_files: number;
  completed_files: number;
  total_bytes: number;
  downloaded_bytes: number;
  current_file: string;
  speed_bps: number;
  percent: number;
  status: string;
}

export function useDownloader() {
  const [progress, setProgress] = useState<DownloadProgress | null>(null);
  const [isDownloading, setIsDownloading] = useState(false);

  useEffect(() => {
    let unlistenProgress: (() => void) | undefined;
    let unlistenCompleted: (() => void) | undefined;

    const setupListeners = async () => {
      try {
        const { listen } = await import("@tauri-apps/api/event");

        unlistenProgress = await listen<DownloadProgress>("download://progress", (event) => {
          setProgress(event.payload);
          setIsDownloading(event.payload.percent < 100);
        });

        unlistenCompleted = await listen("download://completed", () => {
          setIsDownloading(false);
          setProgress((prev) => (prev ? { ...prev, percent: 100, status: "Finished" } : null));
        });
      } catch (err) {
        console.warn("Tauri event listener setup skipped (browser preview mode)", err);
      }
    };

    setupListeners();

    return () => {
      if (unlistenProgress) unlistenProgress();
      if (unlistenCompleted) unlistenCompleted();
    };
  }, []);

  return {
    progress,
    isDownloading,
  };
}
