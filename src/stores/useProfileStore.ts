import { create } from "zustand";
import { invoke } from "@tauri-apps/api/core";
import { useThemeStore, ThemeId } from "./useThemeStore";

export interface ProfileMetadata {
  id: string;
  name: string;
  theme: string;
  instance_count: number;
  created_at: number;
  updated_at: number;
}

export interface ProfileRegistryResponse {
  active_profile_id: string;
  profiles: ProfileMetadata[];
}

interface ProfileStore {
  profiles: ProfileMetadata[];
  activeProfileId: string;
  isLoading: boolean;
  error: string | null;

  fetchProfiles: () => Promise<void>;
  switchProfile: (profileId: string) => Promise<ProfileMetadata>;
  createProfile: (name: string, theme?: string) => Promise<ProfileMetadata>;
  renameProfile: (profileId: string, newName: string) => Promise<ProfileMetadata>;
  deleteProfile: (profileId: string) => Promise<void>;
  exportProfile: (profileId: string, exportPath: string) => Promise<string>;
  importProfile: (importPath: string) => Promise<ProfileMetadata>;
}

export const useProfileStore = create<ProfileStore>((set, get) => ({
  profiles: [],
  activeProfileId: "default",
  isLoading: false,
  error: null,

  fetchProfiles: async () => {
    set({ isLoading: true, error: null });
    try {
      const res = await invoke<ProfileRegistryResponse>("list_profiles");
      set({
        profiles: res.profiles,
        activeProfileId: res.active_profile_id,
        isLoading: false,
      });

      // Synchronize theme with active profile
      const active = res.profiles.find((p) => p.id === res.active_profile_id);
      if (active && ["flux", "black", "rose"].includes(active.theme)) {
        useThemeStore.getState().setTheme(active.theme as ThemeId);
      }
    } catch (err: unknown) {
      set({ error: String(err), isLoading: false });
    }
  },

  switchProfile: async (profileId: string) => {
    set({ isLoading: true, error: null });
    try {
      const switched = await invoke<ProfileMetadata>("switch_profile", { profileId });
      set({
        activeProfileId: switched.id,
        isLoading: false,
      });

      // Sync theme store instantly
      if (["flux", "black", "rose"].includes(switched.theme)) {
        useThemeStore.getState().setTheme(switched.theme as ThemeId);
      }

      // Re-fetch registry to update instance counts
      await get().fetchProfiles();
      return switched;
    } catch (err: unknown) {
      set({ error: String(err), isLoading: false });
      throw err;
    }
  },

  createProfile: async (name: string, theme?: string) => {
    set({ isLoading: true, error: null });
    try {
      const created = await invoke<ProfileMetadata>("create_profile", { name, theme });
      await get().fetchProfiles();
      set({ isLoading: false });
      return created;
    } catch (err: unknown) {
      set({ error: String(err), isLoading: false });
      throw err;
    }
  },

  renameProfile: async (profileId: string, newName: string) => {
    set({ isLoading: true, error: null });
    try {
      const updated = await invoke<ProfileMetadata>("rename_profile", {
        profileId,
        newName,
      });
      await get().fetchProfiles();
      set({ isLoading: false });
      return updated;
    } catch (err: unknown) {
      set({ error: String(err), isLoading: false });
      throw err;
    }
  },

  deleteProfile: async (profileId: string) => {
    set({ isLoading: true, error: null });
    try {
      const res = await invoke<ProfileRegistryResponse>("delete_profile", { profileId });
      set({
        profiles: res.profiles,
        activeProfileId: res.active_profile_id,
        isLoading: false,
      });

      // Sync theme if active profile changed
      const active = res.profiles.find((p) => p.id === res.active_profile_id);
      if (active && ["flux", "black", "rose"].includes(active.theme)) {
        useThemeStore.getState().setTheme(active.theme as ThemeId);
      }
    } catch (err: unknown) {
      set({ error: String(err), isLoading: false });
      throw err;
    }
  },

  exportProfile: async (profileId: string, exportPath: string) => {
    try {
      return await invoke<string>("export_profile", { profileId, exportPath });
    } catch (err: unknown) {
      throw err;
    }
  },

  importProfile: async (importPath: string) => {
    set({ isLoading: true, error: null });
    try {
      const imported = await invoke<ProfileMetadata>("import_profile", { importPath });
      await get().fetchProfiles();
      set({ isLoading: false });
      return imported;
    } catch (err: unknown) {
      set({ error: String(err), isLoading: false });
      throw err;
    }
  },
}));
