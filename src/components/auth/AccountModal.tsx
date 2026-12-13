import React, { useState, useEffect, useRef } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { GlassPanel } from "../common/GlassPanel";
import { GlassButton } from "../common/GlassButton";
import {
  IconClose,
  IconUser,
  IconCheck,
  IconAlertCircle,
  IconTrash,
  IconKey,
  IconPalette,
  IconUpload,
  IconArrowLeft,
} from "../icons";
import { useAuthStore, DeviceCodeResponse, Account } from "../../stores/useAuthStore";
import { toast } from "../../stores/useToastStore";
import { PlayerAvatar } from "../common/PlayerAvatar";
import { SkinPreview } from "./SkinPreview";

interface AccountModalProps {
  isOpen: boolean;
  onClose: () => void;
}

export const AccountModal: React.FC<AccountModalProps> = ({ isOpen, onClose }) => {
  const {
    accounts,
    activeAccount,
    fetchAccounts,
    setActiveAccount,
    addOfflineAccount,
    removeAccount,
    startMicrosoftLogin,
    pollMicrosoftLogin,
    setOfflineSkin,
    fetchSkinByUsername,
    removeOfflineSkin,
  } = useAuthStore();

  const [activeTab, setActiveTab] = useState<"list" | "add">("list");
  const [addMode, setAddMode] = useState<"microsoft" | "offline">("microsoft");
  const [offlineUsername, setOfflineUsername] = useState("");
  const [msDeviceCode, setMsDeviceCode] = useState<DeviceCodeResponse | null>(null);
  const [isPolling, setIsPolling] = useState(false);
  const [pollStatus, setPollStatus] = useState<string | null>(null);

  // Offline Skin Management State
  const [skinEditAccount, setSkinEditAccount] = useState<Account | null>(null);
  const [fetchUsername, setFetchUsername] = useState("");
  const [isFetchingSkin, setIsFetchingSkin] = useState(false);
  const [isUploadingSkin, setIsUploadingSkin] = useState(false);
  const [selectedVariant, setSelectedVariant] = useState<"classic" | "slim">("classic");
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (isOpen) {
      fetchAccounts();
      setMsDeviceCode(null);
      setIsPolling(false);
      setPollStatus(null);
      setSkinEditAccount(null);
    }
  }, [isOpen, fetchAccounts]);

  useEffect(() => {
    if (isOpen && accounts.length === 0) {
      setActiveTab("add");
    }
  }, [isOpen, accounts.length]);

  // Keep skinEditAccount synced with any background store updates
  useEffect(() => {
    if (skinEditAccount) {
      const updated = accounts.find((a) => a.id === skinEditAccount.id);
      if (updated) {
        setSkinEditAccount(updated);
      }
    }
  }, [accounts]);

  // Polling loop for Microsoft device code authorization
  useEffect(() => {
    if (!msDeviceCode || !isPolling) return;

    let isMounted = true;
    let timer: NodeJS.Timeout;

    const poll = async () => {
      try {
        setPollStatus("Waiting for approval on microsoft.com/link...");
        const account = await pollMicrosoftLogin(msDeviceCode.device_code);
        if (isMounted) {
          toast.success(`Welcome back, ${account.username}! Microsoft account linked.`);
          setIsPolling(false);
          setMsDeviceCode(null);
          setActiveTab("list");
        }
      } catch (err: any) {
        if (!isMounted) return;
        const msg = err.toString();
        if (msg.includes("PENDING")) {
          // Schedule next poll
          timer = setTimeout(poll, (msDeviceCode.interval || 5) * 1000);
        } else {
          setIsPolling(false);
          setPollStatus(`Login error: ${msg}`);
          toast.error(msg);
        }
      }
    };

    timer = setTimeout(poll, (msDeviceCode.interval || 5) * 1000);

    return () => {
      isMounted = false;
      clearTimeout(timer);
    };
  }, [msDeviceCode, isPolling, pollMicrosoftLogin]);

  const handleStartMicrosoftLogin = async () => {
    try {
      setPollStatus("Contacting Microsoft authentication service...");
      const res = await startMicrosoftLogin();
      setMsDeviceCode(res);
      setIsPolling(true);
      setPollStatus("Code generated! Opening browser to authorize...");

      // Automatically copy user code to clipboard
      try {
        await navigator.clipboard.writeText(res.user_code);
        toast.success(`Code ${res.user_code} copied! Opening browser...`);
      } catch {
        // clipboard write fallback
      }

      // Automatically open Microsoft link in default browser
      try {
        const { open } = await import("@tauri-apps/plugin-shell");
        await open(res.verification_uri);
      } catch {
        window.open(res.verification_uri, "_blank");
      }
    } catch (err: any) {
      setPollStatus(`Failed to initiate login: ${err.toString()}`);
      toast.error(`Microsoft login error: ${err.toString()}`);
    }
  };

  const handleOpenMicrosoftLink = async () => {
    if (!msDeviceCode) return;
    try {
      // Copy code to clipboard
      await navigator.clipboard.writeText(msDeviceCode.user_code);
      toast.info(`Code ${msDeviceCode.user_code} copied to clipboard!`);

      // Open URL in default browser
      const { open } = await import("@tauri-apps/plugin-shell");
      await open(msDeviceCode.verification_uri);
    } catch {
      window.open(msDeviceCode.verification_uri, "_blank");
    }
  };

  const handleAddOffline = async () => {
    const trimmed = offlineUsername.trim();
    if (!trimmed) {
      toast.warning("Please enter a player username.");
      return;
    }

    try {
      const account = await addOfflineAccount(trimmed);
      toast.success(`Offline player "${account.username}" created!`);
      setOfflineUsername("");
      setActiveTab("list");
    } catch (err: any) {
      toast.error(`Error: ${err.toString()}`);
    }
  };

  const handleSwitchAccount = async (id: string) => {
    try {
      await setActiveAccount(id);
      const acc = accounts.find((a) => a.id === id);
      toast.success(`Switched active account to ${acc?.username || "Player"}`);
    } catch (err: any) {
      toast.error(`Failed to switch account: ${err.toString()}`);
    }
  };

  const handleRemove = async (id: string, name: string) => {
    try {
      await removeAccount(id);
      toast.info(`Removed account "${name}"`);
    } catch (err: any) {
      toast.error(`Failed to remove: ${err.toString()}`);
    }
  };

  // Offline Skin Handlers
  const handleOpenSkinEditor = (acc: Account) => {
    setSkinEditAccount(acc);
    setSelectedVariant((acc.skin_variant as "classic" | "slim") || "classic");
    setFetchUsername("");
  };

  const handleSkinFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !skinEditAccount) return;
    if (!file.name.toLowerCase().endsWith(".png")) {
      toast.error("Skin file must be a .png image");
      return;
    }
    if (file.size > 2 * 1024 * 1024) {
      toast.error("Skin file must be smaller than 2MB");
      return;
    }

    setIsUploadingSkin(true);
    try {
      const reader = new FileReader();
      reader.onload = async () => {
        try {
          const dataUrl = reader.result as string;
          const updated = await setOfflineSkin(skinEditAccount.id, dataUrl, selectedVariant);
          setSkinEditAccount(updated);
          toast.success(`Custom skin applied for ${updated.username}!`);
        } catch (err: any) {
          toast.error(`Failed to apply skin: ${err.toString()}`);
        } finally {
          setIsUploadingSkin(false);
        }
      };
      reader.onerror = () => {
        toast.error("Failed to read skin file");
        setIsUploadingSkin(false);
      };
      reader.readAsDataURL(file);
    } catch (err: any) {
      toast.error(`Error: ${err.toString()}`);
      setIsUploadingSkin(false);
    } finally {
      e.target.value = "";
    }
  };

  const handleFetchSkinByUsername = async () => {
    if (!skinEditAccount || !fetchUsername.trim()) return;
    setIsFetchingSkin(true);
    try {
      const updated = await fetchSkinByUsername(skinEditAccount.id, fetchUsername.trim());
      setSkinEditAccount(updated);
      if (updated.skin_variant) {
        setSelectedVariant(updated.skin_variant as "classic" | "slim");
      }
      toast.success(`Fetched skin from "${fetchUsername.trim()}"!`);
      setFetchUsername("");
    } catch (err: any) {
      toast.error(`Could not fetch skin: ${err.toString()}`);
    } finally {
      setIsFetchingSkin(false);
    }
  };

  const handleResetSkin = async () => {
    if (!skinEditAccount) return;
    try {
      const updated = await removeOfflineSkin(skinEditAccount.id);
      setSkinEditAccount(updated);
      toast.info("Offline skin removed. Reverted to default.");
    } catch (err: any) {
      toast.error(`Failed to remove skin: ${err.toString()}`);
    }
  };

  const handleVariantChange = async (v: "classic" | "slim") => {
    setSelectedVariant(v);
    if (skinEditAccount && skinEditAccount.skin_url) {
      try {
        const updated = await setOfflineSkin(skinEditAccount.id, skinEditAccount.skin_url, v);
        setSkinEditAccount(updated);
        toast.success(`Skin model changed to ${v === "slim" ? "Slim (Alex)" : "Classic (Steve)"}`);
      } catch (err: any) {
        console.error(err);
      }
    }
  };

  return (
    <AnimatePresence>
      {isOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm">
          <motion.div
            initial={{ opacity: 0, scale: 0.96, y: 10 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.96, y: 10 }}
            transition={{ duration: 0.16 }}
            className="w-full max-w-xl"
          >
            <GlassPanel className="p-6 border border-white/[0.1] bg-[#13151b] space-y-5">
              {/* Header */}
              <div className="flex items-center justify-between border-b border-white/[0.06] pb-4">
                <div className="flex items-center gap-3">
                  <div className="w-9 h-9 rounded-xl bg-white/[0.08] border border-white/20 flex items-center justify-center text-white">
                    {skinEditAccount ? <IconPalette size={20} /> : <IconUser size={20} />}
                  </div>
                  <div>
                    <h3 className="text-lg font-bold text-white">
                      {skinEditAccount ? "Offline Skin Manager" : "Account Manager"}
                    </h3>
                    <p className="text-xs text-zinc-400">
                      {skinEditAccount
                        ? `Customize player appearance for ${skinEditAccount.username}`
                        : "Manage Microsoft and offline player profiles."}
                    </p>
                  </div>
                </div>
                <button
                  onClick={onClose}
                  className="w-8 h-8 rounded-lg flex items-center justify-center text-zinc-400 hover:text-white hover:bg-white/10 transition-colors"
                >
                  <IconClose size={18} />
                </button>
              </div>

              {/* Skin Management Subview */}
              {skinEditAccount ? (
                <div className="space-y-4">
                  {/* Top return bar */}
                  <div className="flex items-center justify-between pb-2 border-b border-white/[0.06]">
                    <button
                      type="button"
                      onClick={() => setSkinEditAccount(null)}
                      className="flex items-center gap-2 text-xs font-semibold text-zinc-200 hover:text-white transition-colors group"
                    >
                      <IconArrowLeft size={16} className="text-zinc-400 group-hover:text-white transition-colors" />
                      <span>Back to Accounts</span>
                    </button>
                    <div className="text-xs font-mono text-zinc-400">
                      Target: <span className="font-semibold text-zinc-100">{skinEditAccount.username}</span>
                    </div>
                  </div>

                  <div className="grid grid-cols-1 md:grid-cols-5 gap-5 items-start">
                    {/* Character Preview */}
                    <div className="md:col-span-2 flex flex-col items-center justify-center p-3 rounded-xl bg-zinc-900/40 border border-white/[0.06] space-y-2.5">
                      <SkinPreview
                        skinUrl={skinEditAccount.skin_url}
                        variant={selectedVariant}
                      />
                      <div className="flex items-center gap-2 text-[11px] font-mono text-zinc-200">
                        <span className="w-2 h-2 rounded-full bg-white shadow-[0_0_6px_rgba(255,255,255,0.7)]" />
                        <span>{selectedVariant === "slim" ? "Slim 3px (Alex)" : "Classic 4px (Steve)"}</span>
                      </div>
                    </div>

                    {/* Skin Controls */}
                    <div className="md:col-span-3 space-y-4">
                      {/* Model variant selector */}
                      <div className="space-y-1.5">
                        <label className="text-xs font-semibold text-zinc-200 uppercase tracking-wide">
                          Model Variant
                        </label>
                        <div className="grid grid-cols-2 gap-2">
                          <button
                            type="button"
                            onClick={() => handleVariantChange("classic")}
                            className={`py-2 px-3 rounded-lg border text-xs font-semibold transition-all ${
                              selectedVariant === "classic"
                                ? "bg-white/[0.08] text-white border-white/30 shadow-sm"
                                : "bg-zinc-900/60 border-white/10 text-zinc-400 hover:text-zinc-100"
                            }`}
                          >
                            Classic (4px)
                          </button>
                          <button
                            type="button"
                            onClick={() => handleVariantChange("slim")}
                            className={`py-2 px-3 rounded-lg border text-xs font-semibold transition-all ${
                              selectedVariant === "slim"
                                ? "bg-white/[0.08] text-white border-white/30 shadow-sm"
                                : "bg-zinc-900/60 border-white/10 text-zinc-400 hover:text-zinc-100"
                            }`}
                          >
                            Slim (3px)
                          </button>
                        </div>
                      </div>

                      {/* Upload PNG Skin File */}
                      <div className="space-y-1.5">
                        <label className="text-xs font-semibold text-zinc-200 uppercase tracking-wide">
                          Upload Custom Skin
                        </label>
                        <input
                          type="file"
                          ref={fileInputRef}
                          accept="image/png"
                          onChange={handleSkinFileChange}
                          className="hidden"
                        />
                        <GlassButton
                          variant="primary"
                          size="md"
                          onClick={() => fileInputRef.current?.click()}
                          disabled={isUploadingSkin}
                          className="w-full justify-center"
                        >
                          <IconUpload size={16} />
                          <span>{isUploadingSkin ? "Uploading..." : "Upload Skin File (.png)"}</span>
                        </GlassButton>
                        <p className="text-[11px] text-zinc-500">
                          Supports modern 64x64 or legacy 64x32 PNG textures.
                        </p>
                      </div>

                      {/* Fetch from Minecraft Username */}
                      <div className="space-y-1.5 pt-1">
                        <label className="text-xs font-semibold text-zinc-200 uppercase tracking-wide">
                          Fetch from Minecraft Player
                        </label>
                        <div className="flex gap-2">
                          <input
                            type="text"
                            value={fetchUsername}
                            onChange={(e) => setFetchUsername(e.target.value)}
                            placeholder="e.g. Technoblade"
                            maxLength={16}
                            onKeyDown={(e) => {
                              if (e.key === "Enter") handleFetchSkinByUsername();
                            }}
                            className="flex-1 px-3 py-2 rounded-xl bg-zinc-900/60 border border-white/10 text-xs text-zinc-100 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 transition-colors font-mono"
                          />
                          <GlassButton
                            variant="secondary"
                            size="sm"
                            onClick={handleFetchSkinByUsername}
                            disabled={isFetchingSkin || !fetchUsername.trim()}
                          >
                            <span>{isFetchingSkin ? "Fetching..." : "Fetch"}</span>
                          </GlassButton>
                        </div>
                        <p className="text-[11px] text-zinc-500">
                          Retrieves player textures from Mojang session servers.
                        </p>
                      </div>

                      {/* Reset Skin */}
                      {skinEditAccount.skin_url && (
                        <div className="pt-2 border-t border-white/[0.06] flex items-center justify-between">
                          <span className="text-xs text-zinc-400">Custom skin active</span>
                          <button
                            type="button"
                            onClick={handleResetSkin}
                            className="text-xs text-red-400 hover:text-red-300 hover:underline flex items-center gap-1 transition-colors"
                          >
                            <IconTrash size={12} />
                            <span>Reset to Default</span>
                          </button>
                        </div>
                      )}
                    </div>
                  </div>
                </div>
              ) : (
                <>
                  {/* Tab Selector */}
                  <div className="flex rounded-lg bg-[#0c0c0f] p-1 border border-white/[0.08]">
                    <button
                      type="button"
                      onClick={() => setActiveTab("list")}
                      className={`flex-1 py-2 text-xs font-mono font-medium rounded-md transition-all ${
                        activeTab === "list"
                          ? "bg-white/[0.1] text-white font-semibold shadow-sm border border-white/20"
                          : "text-zinc-400 hover:text-white border border-transparent"
                      }`}
                    >
                      Linked Accounts ({accounts.length})
                    </button>
                    <button
                      type="button"
                      onClick={() => setActiveTab("add")}
                      className={`flex-1 py-2 text-xs font-mono font-medium rounded-md transition-all ${
                        activeTab === "add"
                          ? "bg-white/[0.1] text-white font-semibold shadow-sm border border-white/20"
                          : "text-zinc-400 hover:text-white border border-transparent"
                      }`}
                    >
                      + Add Account
                    </button>
                  </div>

                  {/* View 1: Accounts List */}
                  {activeTab === "list" && (
                    <div className="space-y-3 max-h-80 overflow-y-auto pr-2.5">
                      {accounts.length === 0 ? (
                        <div className="text-center py-8 text-xs text-zinc-500">
                          No accounts registered. Click "+ Add Account" to get started.
                        </div>
                      ) : (
                        accounts.map((acc) => {
                          const isActive = activeAccount?.id === acc.id;
                          return (
                            <div
                              key={acc.id}
                              onClick={() => handleSwitchAccount(acc.id)}
                              className={`p-3.5 rounded-xl border flex items-center justify-between cursor-pointer transition-all ${
                                isActive
                                  ? "bg-white/[0.08] border-white/25 shadow-sm"
                                  : "bg-zinc-900/60 border-white/[0.06] hover:border-white/20 hover:bg-white/[0.02]"
                              }`}
                            >
                              <div className="flex items-center gap-3">
                                {/* Avatar */}
                                <PlayerAvatar
                                  skinUrl={acc.skin_url}
                                  username={acc.username}
                                  uuid={acc.id}
                                  accountType={acc.account_type}
                                  size={40}
                                />

                                <div className="overflow-hidden">
                                  <div className="flex items-center gap-2">
                                    <span className="font-semibold text-sm text-white">
                                      {acc.username}
                                    </span>
                                    {isActive && (
                                      <span className="text-[10px] font-mono px-2 py-0.5 rounded-full bg-white/[0.08] text-white border border-white/20 flex items-center gap-1">
                                        <IconCheck size={10} /> Active
                                      </span>
                                    )}
                                  </div>
                                  <div className="flex items-center gap-2 mt-0.5">
                                    <span
                                      className={`text-[10px] font-mono px-2 py-0.5 rounded border font-medium ${
                                        acc.account_type === "microsoft"
                                          ? "bg-white/[0.08] text-white border-white/20"
                                          : "bg-zinc-800 text-zinc-300 border-zinc-700/60"
                                      }`}
                                    >
                                      {acc.account_type === "microsoft"
                                        ? "Microsoft"
                                        : "Offline"}
                                    </span>
                                    <span className="text-[11px] font-mono text-zinc-400 font-mono text-[11px] truncate max-w-xs">
                                      {acc.id}
                                    </span>
                                  </div>
                                </div>
                              </div>

                              <div className="flex items-center gap-2">
                                {acc.account_type === "offline" && (
                                  <button
                                    type="button"
                                    onClick={(e) => {
                                      e.stopPropagation();
                                      handleOpenSkinEditor(acc);
                                    }}
                                    className="px-2.5 py-1.5 rounded-lg flex items-center gap-1.5 text-xs font-semibold text-zinc-200 hover:text-white bg-white/5 hover:bg-white/10 border border-white/10 transition-colors"
                                    title="Customize Offline Skin"
                                  >
                                    <IconPalette size={14} className="text-white" />
                                    <span>Skin</span>
                                  </button>
                                )}
                                {accounts.length > 1 && (
                                  <button
                                    type="button"
                                    onClick={(e) => {
                                      e.stopPropagation();
                                      handleRemove(acc.id, acc.username);
                                    }}
                                    className="w-8 h-8 rounded-lg flex items-center justify-center text-zinc-500 hover:text-red-400 hover:bg-red-500/10 transition-colors"
                                    title="Remove Account"
                                  >
                                    <IconTrash size={16} />
                                  </button>
                                )}
                              </div>
                            </div>
                          );
                        })
                      )}
                    </div>
                  )}

                  {/* View 2: Add Account */}
                  {activeTab === "add" && (
                    <div className="space-y-4">
                      {/* Account Type Pills */}
                      <div className="grid grid-cols-2 gap-3">
                        <button
                          type="button"
                          onClick={() => setAddMode("microsoft")}
                          className={`p-3 rounded-xl border text-left transition-all ${
                            addMode === "microsoft"
                              ? "bg-white/[0.08] border-white/30 text-white"
                              : "bg-zinc-900/40 border-white/[0.06] text-zinc-400 hover:text-zinc-100"
                          }`}
                        >
                          <div className="font-semibold text-xs flex items-center gap-2">
                            <IconKey size={14} /> Microsoft Account
                          </div>
                          <div className="text-[11px] opacity-75 mt-0.5">
                            Official OAuth2 login for online servers
                          </div>
                        </button>

                        <button
                          type="button"
                          onClick={() => setAddMode("offline")}
                          className={`p-3 rounded-xl border text-left transition-all ${
                            addMode === "offline"
                              ? "bg-white/[0.08] border-white/30 text-white"
                              : "bg-zinc-900/40 border-white/[0.06] text-zinc-400 hover:text-zinc-100"
                          }`}
                        >
                          <div className="font-semibold text-xs flex items-center gap-2">
                            <IconUser size={14} /> Offline Player
                          </div>
                          <div className="text-[11px] opacity-75 mt-0.5">
                            Custom username with MD5 UUID v3
                          </div>
                        </button>
                      </div>

                      {/* Mode: Microsoft Login */}
                      {addMode === "microsoft" && (
                        <div className="space-y-4 p-4 rounded-xl bg-zinc-900/40 border border-white/[0.06]">
                          {!msDeviceCode ? (
                            <div className="text-center py-4 space-y-3">
                              <p className="text-xs text-zinc-200 max-w-sm mx-auto">
                                Sign in securely using Microsoft's official Device Code OAuth2.
                                No passwords are typed inside the launcher.
                              </p>
                              <GlassButton
                                variant="primary"
                                size="md"
                                onClick={handleStartMicrosoftLogin}
                              >
                                <IconKey size={16} />
                                <span>Start Microsoft Sign-in</span>
                              </GlassButton>
                            </div>
                          ) : (
                            <div className="space-y-4 text-center">
                              <div className="space-y-1">
                                <div className="text-xs text-zinc-400 uppercase tracking-wider font-semibold">
                                  Your Authorization Code
                                </div>
                                <div className="text-3xl font-black font-mono tracking-widest text-white bg-zinc-950/60 py-3 rounded-xl border border-white/20 shadow-[0_0_20px_rgba(255,255,255,0.15)]">
                                  {msDeviceCode.user_code}
                                </div>
                              </div>

                              <p className="text-xs text-zinc-200">
                                Visit{" "}
                                <span className="font-mono text-white font-semibold">
                                  {msDeviceCode.verification_uri}
                                </span>{" "}
                                and enter the code above to link your Minecraft profile.
                              </p>

                              <div className="flex flex-wrap items-center justify-center gap-3">
                                <GlassButton
                                  variant="primary"
                                  size="md"
                                  onClick={handleOpenMicrosoftLink}
                                >
                                  <span>Re-copy Code & Re-open Link</span>
                                </GlassButton>

                                {!isPolling && (
                                  <GlassButton
                                    variant="ghost"
                                    size="md"
                                    onClick={handleStartMicrosoftLogin}
                                  >
                                    <span>Try Again (New Code)</span>
                                  </GlassButton>
                                )}
                              </div>

                              <div className="inline-flex items-center gap-2 text-xs font-mono pt-1 max-w-md mx-auto text-left">
                                {isPolling ? (
                                  <>
                                    <span className="w-2 h-2 rounded-full bg-white animate-pulse shadow-[0_0_6px_rgba(255,255,255,0.7)] shrink-0" />
                                    <span className="text-white/80">{pollStatus || "Waiting for Microsoft approval on microsoft.com/link..."}</span>
                                  </>
                                ) : (
                                  <>
                                    <span className="w-2 h-2 rounded-full bg-red-500 shrink-0" />
                                    <span className="text-red-300/90">{pollStatus || "Authentication halted. Click 'Try Again' to restart."}</span>
                                  </>
                                )}
                              </div>
                            </div>
                          )}
                        </div>
                      )}

                      {/* Mode: Offline Login */}
                      {addMode === "offline" && (
                        <div className="space-y-4 p-4 rounded-xl bg-zinc-900/40 border border-white/[0.06]">
                          {/* Prominent Warning Banner */}
                          <div className="p-3.5 rounded-xl bg-amber-500/10 border border-amber-500/25 flex items-start gap-3">
                            <IconAlertCircle size={18} className="text-amber-400 shrink-0 mt-0.5" />
                            <div className="text-xs text-amber-200 leading-relaxed">
                              <span className="font-semibold block text-amber-300 mb-0.5">
                                Offline Mode Notice
                              </span>
                              Offline accounts cannot join official online-mode authenticated servers.
                              They are designed for single-player, LAN worlds, and offline-mode servers.
                            </div>
                          </div>

                          <div className="space-y-1.5">
                            <label className="text-xs font-semibold text-zinc-200 uppercase tracking-wide">
                              Player Username
                            </label>
                            <input
                              type="text"
                              value={offlineUsername}
                              onChange={(e) => setOfflineUsername(e.target.value)}
                              maxLength={16}
                              placeholder="e.g. Steve_Craft"
                              className="w-full px-3.5 py-2.5 rounded-xl bg-zinc-900/60 border border-white/10 text-sm text-zinc-100 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 transition-colors font-mono"
                            />
                          </div>

                          <div className="flex justify-end pt-2">
                            <GlassButton
                              variant="primary"
                              size="md"
                              onClick={handleAddOffline}
                              disabled={!offlineUsername.trim()}
                            >
                              <IconCheck size={16} />
                              <span>Create Offline Account</span>
                            </GlassButton>
                          </div>
                        </div>
                      )}
                    </div>
                  )}
                </>
              )}
            </GlassPanel>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
};
