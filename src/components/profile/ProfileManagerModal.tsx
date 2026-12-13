import React, { useState } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { GlassPanel } from "../common/GlassPanel";
import { GlassButton } from "../common/GlassButton";
import {
  IconClose,
  IconFolder,
  IconTrash,
  IconEdit,
  IconExport,
  IconAlertTriangle,
} from "../icons";
import { useProfileStore, ProfileMetadata } from "../../stores/useProfileStore";
import { ThemeId } from "../../stores/useThemeStore";

interface ProfileManagerModalProps {
  isOpen: boolean;
  onClose: () => void;
  onProfileSwitched: () => void;
}

export const ProfileManagerModal: React.FC<ProfileManagerModalProps> = ({
  isOpen,
  onClose,
  onProfileSwitched,
}) => {
  const {
    profiles,
    activeProfileId,
    isLoading,
    error,
    switchProfile,
    createProfile,
    renameProfile,
    deleteProfile,
    exportProfile,
    importProfile,
  } = useProfileStore();

  const [activeTab, setActiveTab] = useState<"list" | "create" | "import">("list");

  // Create Profile state
  const [newProfileName, setNewProfileName] = useState("");
  const [selectedTheme, setSelectedTheme] = useState<ThemeId>("flux");
  const [isCreating, setIsCreating] = useState(false);

  // Rename Profile state
  const [editingProfileId, setEditingProfileId] = useState<string | null>(null);
  const [editName, setEditName] = useState("");

  // Delete Profile confirmation state
  const [deletingProfile, setDeletingProfile] = useState<ProfileMetadata | null>(null);

  // Export Profile state
  const [exportingProfile, setExportingProfile] = useState<ProfileMetadata | null>(null);
  const [exportPath, setExportPath] = useState("");
  const [exportStatus, setExportStatus] = useState<string | null>(null);

  // Import Profile state
  const [importPathInput, setImportPathInput] = useState("");
  const [importStatus, setImportStatus] = useState<string | null>(null);
  const [isImporting, setIsImporting] = useState(false);

  if (!isOpen) return null;

  const handleSwitch = async (profileId: string) => {
    if (profileId === activeProfileId) return;
    try {
      await switchProfile(profileId);
      onProfileSwitched();
    } catch (err) {
      console.error("Failed to switch profile:", err);
    }
  };

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newProfileName.trim()) return;
    setIsCreating(true);
    try {
      const created = await createProfile(newProfileName.trim(), selectedTheme);
      setNewProfileName("");
      setActiveTab("list");
      await switchProfile(created.id);
      onProfileSwitched();
    } catch (err) {
      console.error("Failed to create profile:", err);
    } finally {
      setIsCreating(false);
    }
  };

  const handleStartRename = (profile: ProfileMetadata) => {
    setEditingProfileId(profile.id);
    setEditName(profile.name);
  };

  const handleSaveRename = async (profileId: string) => {
    if (!editName.trim()) return;
    try {
      await renameProfile(profileId, editName.trim());
      setEditingProfileId(null);
    } catch (err) {
      console.error("Failed to rename profile:", err);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deletingProfile) return;
    try {
      await deleteProfile(deletingProfile.id);
      setDeletingProfile(null);
      onProfileSwitched();
    } catch (err) {
      console.error("Failed to delete profile:", err);
    }
  };

  const handleStartExport = (profile: ProfileMetadata) => {
    setExportingProfile(profile);
    const sanitized = profile.name.toLowerCase().replace(/[^a-z0-9_-]/g, "_");
    setExportPath(`C:\\Users\\Public\\${sanitized}.fluxprofile`);
    setExportStatus(null);
  };

  const handleExecuteExport = async () => {
    if (!exportingProfile || !exportPath.trim()) return;
    try {
      const res = await exportProfile(exportingProfile.id, exportPath.trim());
      setExportStatus(res);
    } catch (err) {
      setExportStatus(`Export failed: ${String(err)}`);
    }
  };

  const handleExecuteImport = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!importPathInput.trim()) return;
    setIsImporting(true);
    setImportStatus(null);
    try {
      const imported = await importProfile(importPathInput.trim());
      setImportStatus(`Successfully imported "${imported.name}"!`);
      setImportPathInput("");
      await switchProfile(imported.id);
      onProfileSwitched();
      setActiveTab("list");
    } catch (err) {
      setImportStatus(`Import failed: ${String(err)}`);
    } finally {
      setIsImporting(false);
    }
  };

  return (
    <AnimatePresence>
      <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/75 backdrop-blur-md select-none">
        <motion.div
          initial={{ opacity: 0, scale: 0.95, y: 16 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          exit={{ opacity: 0, scale: 0.95, y: 16 }}
          transition={{ type: "spring", stiffness: 350, damping: 28 }}
          className="w-full max-w-2xl flex flex-col"
        >
          <GlassPanel className="flex-1 flex flex-col p-6 border border-[var(--glass-border)] bg-zinc-950/95 backdrop-blur-2xl shadow-2xl rounded-xl overflow-hidden min-h-[500px] max-h-[85vh]">
            {/* Header */}
            <div className="flex items-center justify-between border-b border-[var(--glass-border)] pb-4 shrink-0">
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-xl bg-white/[0.08] border border-white/20 flex items-center justify-center text-white">
                  <IconFolder size={20} />
                </div>
                <div>
                  <h2 className="text-base font-bold text-zinc-100 flex items-center gap-2">
                    <span>Local Profile Manager</span>
                    <span className="text-[10px] font-mono px-2 py-0.5 rounded-full bg-white/[0.04] text-zinc-400 border border-[var(--glass-border)]">
                      {profiles.length} Profiles
                    </span>
                  </h2>
                  <p className="text-xs text-zinc-400">
                    Switch setups instantly. Each profile manages its own instances, configs, and theme.
                  </p>
                </div>
              </div>

              <div className="flex items-center gap-2">
                <div className="flex items-center gap-1 bg-white/[0.03] p-1 rounded-xl border border-[var(--glass-border)]">
                  <button
                    type="button"
                    onClick={() => setActiveTab("list")}
                    className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                      activeTab === "list"
                        ? "bg-white/[0.12] text-white border border-white/25 shadow-sm"
                        : "text-zinc-400 hover:text-zinc-200"
                    }`}
                  >
                    Profiles
                  </button>
                  <button
                    type="button"
                    onClick={() => setActiveTab("create")}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-all ${
                      activeTab === "create"
                        ? "bg-white/[0.12] text-white border border-white/25 shadow-sm"
                        : "text-zinc-400 hover:text-zinc-200"
                    }`}
                    title="Create New Profile"
                  >
                    +
                  </button>
                  <button
                    type="button"
                    onClick={() => setActiveTab("import")}
                    className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                      activeTab === "import"
                        ? "bg-white/[0.12] text-white border border-white/25 shadow-sm"
                        : "text-zinc-400 hover:text-zinc-200"
                    }`}
                  >
                    Import
                  </button>
                </div>

                <button
                  type="button"
                  onClick={onClose}
                  className="w-8 h-8 rounded-lg flex items-center justify-center text-zinc-400 hover:text-white hover:bg-white/10 transition-colors ml-1"
                >
                  <IconClose size={18} />
                </button>
              </div>
            </div>

            {error && (
              <div className="mt-4 p-3 rounded-xl bg-red-500/15 border border-red-500/30 text-xs text-red-300 flex items-center gap-2">
                <IconAlertTriangle size={15} className="shrink-0 text-red-400" />
                <span>{error}</span>
              </div>
            )}

            {/* Modal Body */}
            <div className="flex-1 mt-4 overflow-hidden flex flex-col min-h-0">
              {activeTab === "list" && (
                <div className="flex-1 overflow-y-auto space-y-3 pr-1 [scrollbar-gutter:stable]">
                  {profiles.map((prof) => {
                    const isActive = prof.id === activeProfileId;
                    const isEditing = editingProfileId === prof.id;

                    return (
                      <div
                        key={prof.id}
                        className={`p-4 rounded-xl border transition-all flex flex-col sm:flex-row sm:items-center justify-between gap-3 ${
                          isActive
                            ? "bg-zinc-900/80 border-[var(--glass-border)] shadow-[0_0_20px_rgba(255,255,255,0.06)] ring-1 ring-white/20"
                            : "bg-zinc-900/30 border-transparent hover:border-[var(--glass-border)] hover:bg-zinc-900/50"
                        }`}
                      >
                        <div className="flex items-center gap-3.5 overflow-hidden">
                          <div
                            className={`w-9 h-9 rounded-xl flex items-center justify-center shrink-0 border ${
                              isActive
                                ? "bg-white/[0.08] border-white/20 text-white"
                                : "bg-white/[0.04] border-white/[0.08] text-zinc-400"
                            }`}
                          >
                            <IconFolder size={18} />
                          </div>

                          <div className="overflow-hidden">
                            {isEditing ? (
                              <div className="flex items-center gap-2">
                                <input
                                  type="text"
                                  value={editName}
                                  onChange={(e) => setEditName(e.target.value)}
                                  className="px-2 py-0.5 text-xs bg-zinc-900 border border-white/20 rounded text-zinc-100 focus:outline-none"
                                  autoFocus
                                  onKeyDown={(e) => {
                                    if (e.key === "Enter") handleSaveRename(prof.id);
                                    if (e.key === "Escape") setEditingProfileId(null);
                                  }}
                                />
                                <button
                                  type="button"
                                  onClick={() => handleSaveRename(prof.id)}
                                  className="text-[11px] text-white hover:underline font-semibold"
                                >
                                  Save
                                </button>
                                <button
                                  type="button"
                                  onClick={() => setEditingProfileId(null)}
                                  className="text-[11px] text-zinc-400 hover:text-white"
                                >
                                  Cancel
                                </button>
                              </div>
                            ) : (
                              <div className="flex items-center gap-2">
                                <h3 className="text-sm font-bold text-zinc-100 truncate">
                                  {prof.name}
                                </h3>
                                {isActive && (
                                  <span className="flex items-center gap-1.5 px-2 py-0.5 rounded-full text-[10px] font-mono bg-emerald-500/15 text-emerald-400 border border-emerald-500/30">
                                    <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse" />
                                    Active
                                  </span>
                                )}
                              </div>
                            )}

                            <div className="flex items-center gap-2 text-[11px] text-zinc-400 mt-1 font-mono">
                              <span>{prof.instance_count} instances</span>
                              <span>•</span>
                              <span className="flex items-center gap-1">
                                <span
                                  className={`w-2 h-2 rounded-full ${
                                    prof.theme === "flux"
                                      ? "bg-white"
                                      : prof.theme === "rose"
                                      ? "bg-rose-500"
                                      : "bg-zinc-300"
                                  }`}
                                />
                                <span className="capitalize">{prof.theme} Theme</span>
                              </span>
                            </div>
                          </div>
                        </div>

                        {/* Action buttons */}
                        <div className="flex items-center gap-2 shrink-0 self-end sm:self-center">
                          {!isActive && (
                            <GlassButton
                              size="sm"
                              variant="primary"
                              disabled={isLoading}
                              onClick={() => handleSwitch(prof.id)}
                            >
                              <span>Switch</span>
                            </GlassButton>
                          )}

                          <button
                            type="button"
                            onClick={() => handleStartRename(prof)}
                            className="p-1.5 rounded-lg text-zinc-400 hover:text-zinc-200 hover:bg-white/[0.06] transition-colors"
                            title="Rename Profile"
                          >
                            <IconEdit size={15} />
                          </button>

                          <button
                            type="button"
                            onClick={() => handleStartExport(prof)}
                            className="p-1.5 rounded-lg text-zinc-400 hover:text-zinc-200 hover:bg-white/[0.06] transition-colors"
                            title="Export Profile (.fluxprofile)"
                          >
                            <IconExport size={15} />
                          </button>

                          {profiles.length > 1 && (
                            <button
                              type="button"
                              onClick={() => setDeletingProfile(prof)}
                              className="p-1.5 rounded-lg text-zinc-400 hover:text-red-400 hover:bg-red-500/10 transition-colors"
                              title="Delete Profile"
                            >
                              <IconTrash size={15} />
                            </button>
                          )}
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}

              {activeTab === "create" && (
                <form onSubmit={handleCreate} className="space-y-4 max-w-lg mx-auto py-4">
                  <div>
                    <label className="block text-xs font-semibold text-zinc-300 mb-1.5">
                      Profile Name
                    </label>
                    <input
                      type="text"
                      placeholder="e.g. Competitive PvP, Modded Survival, Creative..."
                      value={newProfileName}
                      onChange={(e) => setNewProfileName(e.target.value)}
                      className="w-full px-3.5 py-2.5 rounded-xl bg-zinc-900 border border-white/10 text-zinc-100 placeholder-zinc-500 text-sm focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20"
                      autoFocus
                    />
                  </div>

                  <div>
                    <label className="block text-xs font-semibold text-zinc-300 mb-2">
                      Profile Theme
                    </label>
                    <div className="grid grid-cols-3 gap-3">
                      {(
                        [
                          { id: "flux", name: "Flux", desc: "Cyan / Indigo", border: "border-white/30", preview: "from-cyan-400 to-indigo-500" },
                          { id: "black", name: "Black", desc: "Near-Monochrome", border: "border-zinc-300/40", preview: "from-zinc-200 to-zinc-400" },
                          { id: "rose", name: "Rose", desc: "Ruby Crimson", border: "border-rose-400/40", preview: "from-rose-400 to-red-600" },
                        ] as const
                      ).map((thm) => (
                        <button
                          key={thm.id}
                          type="button"
                          onClick={() => setSelectedTheme(thm.id)}
                          className={`p-3 rounded-xl border text-left transition-all ${
                            selectedTheme === thm.id
                              ? `bg-white/[0.08] ${thm.border} shadow-sm ring-1 ring-white/20`
                              : "bg-zinc-900/50 border-white/[0.06] hover:border-white/10"
                          }`}
                        >
                          <div className={`w-full h-2 rounded-full bg-gradient-to-r ${thm.preview} mb-2`} />
                          <div className="text-xs font-bold text-zinc-200">{thm.name}</div>
                          <div className="text-[10px] text-zinc-400">{thm.desc}</div>
                        </button>
                      ))}
                    </div>
                  </div>

                  <div className="p-3 rounded-xl bg-white/[0.03] border border-white/[0.06] text-xs text-zinc-400 space-y-1">
                    <p className="font-semibold text-zinc-300">Shared Storage Isolation</p>
                    <p>
                      This profile will have its own instances and settings. Downloaded mods, assets, and Java runtimes remain shared globally in cache so nothing is duplicated.
                    </p>
                  </div>

                  <div className="flex items-center justify-end gap-3 pt-2">
                    <GlassButton
                      type="button"
                      variant="ghost"
                      size="md"
                      onClick={() => setActiveTab("list")}
                    >
                      <span>Cancel</span>
                    </GlassButton>
                    <GlassButton
                      type="submit"
                      variant="primary"
                      size="md"
                      disabled={!newProfileName.trim() || isCreating}
                    >
                      <span>{isCreating ? "Creating..." : "Create Profile"}</span>
                    </GlassButton>
                  </div>
                </form>
              )}

              {activeTab === "import" && (
                <form onSubmit={handleExecuteImport} className="space-y-4 max-w-lg mx-auto py-4">
                  <div>
                    <label className="block text-xs font-semibold text-zinc-300 mb-1.5">
                      Profile Archive Path (.fluxprofile)
                    </label>
                    <input
                      type="text"
                      placeholder="e.g. C:\Users\YourName\Desktop\MyProfile.fluxprofile"
                      value={importPathInput}
                      onChange={(e) => setImportPathInput(e.target.value)}
                      className="w-full px-3.5 py-2.5 rounded-xl bg-zinc-900 border border-white/10 text-zinc-100 placeholder-zinc-500 text-sm focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 font-mono"
                      autoFocus
                    />
                  </div>

                  {importStatus && (
                    <div
                      className={`p-3 rounded-xl text-xs font-mono ${
                        importStatus.includes("Successfully")
                          ? "bg-emerald-500/15 border border-emerald-500/30 text-emerald-300"
                          : "bg-red-500/15 border border-red-500/30 text-red-300"
                      }`}
                    >
                      {importStatus}
                    </div>
                  )}

                  <div className="p-3 rounded-xl bg-white/[0.03] border border-white/[0.06] text-xs text-zinc-400 space-y-1">
                    <p className="font-semibold text-zinc-300">Seamless Import</p>
                    <p>
                      Unpacks the profile bundle into a new local profile directory with its instances and configs intact.
                    </p>
                  </div>

                  <div className="flex items-center justify-end gap-3 pt-2">
                    <GlassButton
                      type="button"
                      variant="ghost"
                      size="md"
                      onClick={() => setActiveTab("list")}
                    >
                      <span>Cancel</span>
                    </GlassButton>
                    <GlassButton
                      type="submit"
                      variant="primary"
                      size="md"
                      disabled={!importPathInput.trim() || isImporting}
                    >
                      <span>{isImporting ? "Importing..." : "Import Profile"}</span>
                    </GlassButton>
                  </div>
                </form>
              )}
            </div>
          </GlassPanel>
        </motion.div>
      </div>

      {/* Delete Confirmation Modal */}
      {deletingProfile && (
        <div className="fixed inset-0 z-60 flex items-center justify-center p-4 bg-black/80 backdrop-blur-sm select-none">
          <motion.div
            initial={{ opacity: 0, scale: 0.95 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 0.95 }}
            className="w-full max-w-md bg-zinc-950 border border-red-500/30 rounded-xl p-6 shadow-2xl space-y-4"
          >
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-xl bg-red-500/20 border border-red-500/30 flex items-center justify-center text-red-400">
                <IconAlertTriangle size={20} />
              </div>
              <div>
                <h3 className="text-base font-bold text-zinc-100">
                  Delete "{deletingProfile.name}"?
                </h3>
                <p className="text-xs text-zinc-400">This action cannot be undone.</p>
              </div>
            </div>

            <div className="p-3.5 rounded-xl bg-red-500/10 border border-red-500/25 text-xs text-red-300 space-y-1.5 leading-relaxed">
              <p className="font-semibold">Cache Preservation Guarantee:</p>
              <p>
                Deleting this profile removes its instance references and profile settings. It will{" "}
                <strong>NEVER</strong> delete your downloaded mod files, assets, or runtimes in the shared cache.
              </p>
            </div>

            <div className="flex items-center justify-end gap-3 pt-2">
              <GlassButton variant="ghost" size="md" onClick={() => setDeletingProfile(null)}>
                <span>Cancel</span>
              </GlassButton>
              <GlassButton variant="danger" size="md" onClick={handleConfirmDelete}>
                <IconTrash size={15} />
                <span>Delete Profile</span>
              </GlassButton>
            </div>
          </motion.div>
        </div>
      )}

      {/* Export Dialog */}
      {exportingProfile && (
        <div className="fixed inset-0 z-60 flex items-center justify-center p-4 bg-black/80 backdrop-blur-sm select-none">
          <motion.div
            initial={{ opacity: 0, scale: 0.95 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 0.95 }}
            className="w-full max-w-md bg-zinc-950 border border-white/10 rounded-xl p-6 shadow-2xl space-y-4"
          >
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-xl bg-white/[0.08] border border-white/20 flex items-center justify-center text-white">
                <IconExport size={20} />
              </div>
              <div>
                <h3 className="text-base font-bold text-zinc-100">
                  Export "{exportingProfile.name}"
                </h3>
                <p className="text-xs text-zinc-400">
                  Bundles instances, configs, and theme into a single file.
                </p>
              </div>
            </div>

            <div>
              <label className="block text-xs font-semibold text-zinc-300 mb-1.5">
                Export Destination (.fluxprofile)
              </label>
              <input
                type="text"
                value={exportPath}
                onChange={(e) => setExportPath(e.target.value)}
                className="w-full px-3 py-2 rounded-xl bg-zinc-900 border border-white/10 text-zinc-100 text-xs font-mono focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20"
              />
            </div>

            {exportStatus && (
              <div
                className={`p-3 rounded-xl text-xs font-mono ${
                  exportStatus.includes("successfully")
                    ? "bg-emerald-500/15 border border-emerald-500/30 text-emerald-300"
                    : "bg-red-500/15 border border-red-500/30 text-red-300"
                }`}
              >
                {exportStatus}
              </div>
            )}

            <div className="flex items-center justify-end gap-3 pt-2">
              <GlassButton variant="ghost" size="md" onClick={() => setExportingProfile(null)}>
                <span>Close</span>
              </GlassButton>
              <GlassButton variant="primary" size="md" onClick={handleExecuteExport}>
                <IconExport size={15} />
                <span>Export Now</span>
              </GlassButton>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
};
