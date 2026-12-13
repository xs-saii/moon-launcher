import { create } from "zustand";

export interface Account {
  id: string; // UUID
  username: string;
  account_type: "microsoft" | "offline";
  skin_url: string | null;
  skin_variant?: "classic" | "slim" | null;
  is_active: boolean;
  created_at: number;
}

export interface DeviceCodeResponse {
  user_code: string;
  device_code: string;
  verification_uri: string;
  expires_in: number;
  interval: number;
}

interface AuthStore {
  accounts: Account[];
  activeAccount: Account | null;
  isLoading: boolean;
  hasFetched: boolean;
  fetchAccounts: () => Promise<void>;
  setActiveAccount: (id: string) => Promise<void>;
  addOfflineAccount: (username: string) => Promise<Account>;
  removeAccount: (id: string) => Promise<void>;
  startMicrosoftLogin: () => Promise<DeviceCodeResponse>;
  pollMicrosoftLogin: (deviceCode: string) => Promise<Account>;
  setOfflineSkin: (accountId: string, skinData: string, variant?: string) => Promise<Account>;
  fetchSkinByUsername: (accountId: string, username: string) => Promise<Account>;
  removeOfflineSkin: (accountId: string) => Promise<Account>;
}

export const useAuthStore = create<AuthStore>((set, get) => ({
  accounts: [],
  activeAccount: null,
  isLoading: false,
  hasFetched: false,

  fetchAccounts: async () => {
    try {
      set({ isLoading: true });
      const { invoke } = await import("@tauri-apps/api/core");
      const list = await invoke<Account[]>("auth_list_accounts");
      const active = list.find((a) => a.is_active) || list[0] || null;
      set({ accounts: list, activeAccount: active, isLoading: false, hasFetched: true });
    } catch {
      set({ accounts: [], activeAccount: null, isLoading: false, hasFetched: true });
    }
  },

  setActiveAccount: async (id: string) => {
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      const active = await invoke<Account>("auth_set_active_account", { id });
      set((state) => ({
        activeAccount: active,
        accounts: state.accounts.map((a) => ({
          ...a,
          is_active: a.id === id,
        })),
      }));
    } catch (err) {
      console.error("Failed to set active account:", err);
      throw err;
    }
  },

  addOfflineAccount: async (username: string) => {
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      const account = await invoke<Account>("auth_add_offline_account", { username });
      await get().fetchAccounts();
      return account;
    } catch (err) {
      console.error("Failed to add offline account:", err);
      throw err;
    }
  },

  removeAccount: async (id: string) => {
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      await invoke("auth_remove_account", { id });
      await get().fetchAccounts();
    } catch (err) {
      console.error("Failed to remove account:", err);
      throw err;
    }
  },

  startMicrosoftLogin: async () => {
    const { invoke } = await import("@tauri-apps/api/core");
    return await invoke<DeviceCodeResponse>("auth_start_microsoft_login");
  },

  pollMicrosoftLogin: async (deviceCode: string) => {
    const { invoke } = await import("@tauri-apps/api/core");
    const account = await invoke<Account>("auth_poll_microsoft_login", { deviceCode });
    await get().fetchAccounts();
    return account;
  },

  setOfflineSkin: async (accountId: string, skinData: string, variant?: string) => {
    const { invoke } = await import("@tauri-apps/api/core");
    const updated = await invoke<Account>("auth_set_offline_skin", {
      accountId,
      skinData,
      variant: variant || "classic",
    });
    await get().fetchAccounts();
    return updated;
  },

  fetchSkinByUsername: async (accountId: string, username: string) => {
    const { invoke } = await import("@tauri-apps/api/core");
    const updated = await invoke<Account>("auth_fetch_skin_by_username", {
      accountId,
      username,
    });
    await get().fetchAccounts();
    return updated;
  },

  removeOfflineSkin: async (accountId: string) => {
    const { invoke } = await import("@tauri-apps/api/core");
    const updated = await invoke<Account>("auth_remove_offline_skin", {
      accountId,
    });
    await get().fetchAccounts();
    return updated;
  },
}));
