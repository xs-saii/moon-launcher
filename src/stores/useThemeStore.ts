import { create } from "zustand";

export type ThemeId = "black" | "flux" | "rose";
export type AccentMode = "monochrome";

export interface ThemeDefinition {
  id: ThemeId;
  name: string;
  tagline: string;
  description: string;
  bgHex: string;
  panelHex: string;
  accentStart: string;
  accentMid: string;
  accentEnd: string;
  previewGradient: string;
}

export const THEMES: Record<string, ThemeDefinition> = {
  black: {
    id: "black",
    name: "Black",
    tagline: "Minimal Monochrome",
    description: "Ultra-clean esports focus with flat neutral white fills and pure monochrome typography.",
    bgHex: "#09090B",
    panelHex: "#111114",
    accentStart: "#FFFFFF",
    accentMid: "#F4F4F5",
    accentEnd: "#E4E4E7",
    previewGradient: "linear-gradient(135deg, #FFFFFF 0%, #F4F4F5 50%, #E4E4E7 100%)",
  },
};

interface ThemeStore {
  theme: ThemeId;
  accentMode: AccentMode;
  isLoading: boolean;
  setTheme: (newTheme: ThemeId) => Promise<void>;
  setAccentMode: (mode: AccentMode) => void;
  fetchTheme: () => Promise<void>;
}

export const useThemeStore = create<ThemeStore>((set) => ({
  theme: "black",
  accentMode: "monochrome",
  isLoading: false,

  fetchTheme: async () => {
    try {
      document.documentElement.setAttribute("data-theme", "black");
      document.documentElement.setAttribute("data-accent", "monochrome");
      localStorage.setItem("flux_accent_mode", "monochrome");
      localStorage.setItem("flux_theme", "black");
    } catch {}
    set({
      theme: "black",
      accentMode: "monochrome",
      isLoading: false,
    });
  },

  setTheme: async (_newTheme?: ThemeId) => {
    document.documentElement.setAttribute("data-theme", "black");
    document.documentElement.setAttribute("data-accent", "monochrome");
    try {
      localStorage.setItem("flux_theme", "black");
      localStorage.setItem("flux_accent_mode", "monochrome");
    } catch {}
    set({ theme: "black", accentMode: "monochrome" });
  },

  setAccentMode: (_mode: AccentMode) => {
    document.documentElement.setAttribute("data-accent", "monochrome");
    try {
      localStorage.setItem("flux_accent_mode", "monochrome");
    } catch {}
    set({ accentMode: "monochrome" });
  },
}));
