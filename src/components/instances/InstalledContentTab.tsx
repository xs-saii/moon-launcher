import React, { useState, useEffect } from "react";
import { motion, AnimatePresence } from "framer-motion";
import {
  useModrinthStore,
  InstalledItem,
} from "../../stores/useModrinthStore";
import {
  IconSearch,
  IconTrash,
  IconPackage,
} from "../icons/NavIcons";
import { toast } from "../../stores/useToastStore";
import { SmartModPorterModal } from "./SmartModPorterModal";

interface InstalledContentTabProps {
  instanceId: string;
}

export const InstalledContentTab: React.FC<InstalledContentTabProps> = ({
  instanceId,
}) => {
  const {
    installedItems,
    fetchInstalledItems,
    toggleInstalledItem,
    removeInstalledItem,
  } = useModrinthStore();

  const [activeCategory, setActiveCategory] = useState<"all" | "mods" | "resourcepacks" | "shaderpacks" | "datapacks">("all");
  const [filterText, setFilterText] = useState("");
  const [instances, setInstances] = useState<any[]>([]);
  const [isPorterOpen, setIsPorterOpen] = useState(false);

  useEffect(() => {
    fetchInstalledItems(instanceId);
    (async () => {
      try {
        const { invoke } = await import("@tauri-apps/api/core");
        const list = await invoke<any[]>("list_instances");
        setInstances(list || []);
      } catch {
        // ignore
      }
    })();
  }, [instanceId]);

  const items = installedItems[instanceId] || [];

  const filteredItems = items.filter((item) => {
    // Hide Flux internal companion mods (fluxmod.jar, caxton.jar) from the user-facing mods manager
    const lowerFile = item.filename.toLowerCase();
    const lowerName = item.display_name.toLowerCase();
    if (lowerFile.includes("moonmod") || lowerName.includes("moonmod") || lowerFile.includes("fluxmod") || lowerName.includes("fluxmod") || lowerFile.includes("caxton") || lowerName.includes("caxton")) {
      return false;
    }

    const matchesCategory =
      activeCategory === "all" || item.category === activeCategory;
    const matchesSearch =
      lowerName.includes(filterText.toLowerCase()) ||
      lowerFile.includes(filterText.toLowerCase());
    return matchesCategory && matchesSearch;
  });

  const formatFileSize = (bytes: number) => {
    if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
    return `${Math.round(bytes / 1024)} KB`;
  };

  const handleToggle = async (item: InstalledItem) => {
    try {
      await toggleInstalledItem(
        instanceId,
        item.category,
        item.filename,
        !item.enabled
      );
      toast.success(`${item.display_name} ${item.enabled ? "disabled" : "enabled"}`);
    } catch (e) {
      toast.error(`Failed to toggle: ${e}`);
    }
  };

  const handleDelete = async (item: InstalledItem) => {
    try {
      await removeInstalledItem(instanceId, item.category, item.filename);
      toast.info(`Removed ${item.display_name}`);
    } catch (e) {
      toast.error(`Failed to remove: ${e}`);
    }
  };

  return (
    <div className="space-y-4">
      {/* Category selector & Search bar & Smart Porter */}
      <div className="flex flex-col sm:flex-row items-center justify-between gap-3">
        <div className="flex items-center gap-1.5 p-1 rounded-lg bg-zinc-900/80 border border-white/10 text-xs">
          {(["all", "mods", "resourcepacks", "shaderpacks", "datapacks"] as const).map(
            (cat) => {
              const labelMap: Record<string, string> = {
                all: "All Content",
                mods: "Mods",
                resourcepacks: "Resource Packs",
                shaderpacks: "Shader Packs",
                datapacks: "Data Packs",
              };
              const isActive = activeCategory === cat;
              return (
                <button
                  key={cat}
                  type="button"
                  onClick={() => setActiveCategory(cat)}
                  className={`relative px-3 py-1 rounded-lg font-semibold transition-colors active:scale-[0.98] cursor-pointer ${
                    isActive
                      ? "text-white"
                      : "text-zinc-400 hover:text-white"
                  }`}
                >
                  {isActive && (
                    <motion.div
                      layoutId="installedCategoryPill"
                      transition={{ type: "spring", stiffness: 460, damping: 34 }}
                      className="absolute inset-0 rounded-lg bg-white/[0.12] border border-white/25 shadow-sm"
                    />
                  )}
                  <span className="relative z-10">{labelMap[cat] || cat}</span>
                </button>
              );
            }
          )}
        </div>

        <div className="flex items-center gap-2 w-full sm:w-auto">
          <button
            type="button"
            onClick={async () => {
              try {
                const { invoke } = await import("@tauri-apps/api/core");
                await invoke("open_instance_folder", { id: instanceId });
              } catch (e) {
                toast.error(`Could not open folder: ${e}`);
              }
            }}
            className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold bg-white/5 text-zinc-300 border border-white/10 hover:bg-white/10 transition-all cursor-pointer shrink-0 whitespace-nowrap"
            title="Open instance folder in Windows Explorer to add or view mods"
          >
            <span>Open Folder</span>
          </button>

          <button
            type="button"
            onClick={() => setIsPorterOpen(true)}
            className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium tracking-wide bg-white hover:bg-zinc-200 text-zinc-950 active:scale-[0.98] transition-all shadow-sm cursor-pointer shrink-0 whitespace-nowrap"
            title="Scan mods from another launcher or instance and port matching 1.21.11 builds"
          >
            <svg width="13" height="13" viewBox="0 0 24 24" fill="currentColor" className="text-zinc-950 shrink-0">
              <path d="M13 2L3 14h9l-1 8 10-12h-9l1-8z" />
            </svg>
            <span>Port Existing Mods</span>
          </button>

          <div className="relative w-full sm:w-56">
            <IconSearch
              size={14}
              className="absolute left-3 top-1/2 -translate-y-1/2 text-zinc-500"
            />
            <input
              type="text"
              value={filterText}
              onChange={(e) => setFilterText(e.target.value)}
              placeholder="Filter installed content..."
              className="w-full pl-8 pr-3 py-1.5 rounded-lg bg-zinc-900/80 border border-white/10 text-xs text-zinc-200 placeholder-zinc-500 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 transition-colors"
            />
          </div>
        </div>
      </div>

      {/* Installed list */}
      <div className="space-y-2 max-h-[45vh] overflow-y-auto custom-scrollbar">
        {filteredItems.length === 0 ? (
          <div className="py-12 flex flex-col items-center justify-center text-center">
            <IconPackage size={32} className="text-zinc-600 mb-2" />
            <p className="text-xs text-zinc-400">
              No content installed in this category yet.
            </p>
            <p className="text-[11px] text-zinc-500 mt-0.5">
              Use the "Mods & Packs" tab to download mods, or click "Open Folder" to add .jar files manually!
            </p>
          </div>
        ) : (
          <AnimatePresence initial={false}>
            {filteredItems.map((item) => (
              <motion.div
                key={item.id}
                layout
                initial={{ opacity: 0, y: 6 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, scale: 0.97 }}
                transition={{ duration: 0.16, ease: "easeOut" }}
                className={`p-3.5 rounded-xl border flex items-center justify-between gap-4 transition-colors duration-150 ${
                  item.enabled
                    ? "bg-zinc-900/80 border-white/[0.06] hover:border-white/20"
                    : "bg-zinc-950/40 border-white/[0.03] opacity-60"
                }`}
              >
              <div className="flex items-center gap-3 min-w-0">
                <div
                  className={`w-9 h-9 rounded-lg flex items-center justify-center font-bold text-sm shrink-0 border ${
                    item.source === "modrinth"
                      ? "bg-emerald-500/10 border-emerald-500/20 text-emerald-400"
                      : "bg-zinc-800 border-white/10 text-zinc-400"
                  }`}
                >
                  {item.display_name.charAt(0).toUpperCase()}
                </div>

                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="font-bold text-xs text-zinc-200 truncate">
                      {item.display_name}
                    </span>
                    <span
                      className={`px-1.5 py-0.2 rounded text-[9px] font-semibold uppercase ${
                        item.source === "modrinth"
                          ? "bg-emerald-500/15 text-emerald-400 border border-emerald-500/30"
                          : "bg-white/[0.05] text-zinc-400 border border-white/10"
                      }`}
                    >
                      {item.source}
                    </span>
                    <span className="text-[10px] text-zinc-500 capitalize">
                      {item.category}
                    </span>
                  </div>

                  <div className="flex items-center gap-2 text-[10px] text-zinc-500 font-mono mt-0.5 truncate">
                    <span>{item.filename}</span>
                    <span>•</span>
                    <span>{formatFileSize(item.file_size)}</span>
                  </div>
                </div>
              </div>

              {/* Actions: Toggle Enable/Disable + Delete */}
              <div className="flex items-center gap-2 shrink-0">
                <button
                  type="button"
                  onClick={() => handleToggle(item)}
                  className={`px-3 py-1 rounded-lg text-xs font-semibold transition-all active:scale-[0.96] border ${
                    item.enabled
                      ? "bg-emerald-500/15 text-emerald-300 border-emerald-500/30 hover:bg-emerald-500/25"
                      : "bg-white/[0.05] text-zinc-400 border-white/10 hover:bg-white/10 hover:text-zinc-200"
                  }`}
                >
                  {item.enabled ? "Enabled" : "Disabled"}
                </button>

                <button
                  type="button"
                  onClick={() => handleDelete(item)}
                  className="p-1.5 rounded-lg text-zinc-500 hover:text-red-400 hover:bg-red-500/10 active:scale-95 transition-all cursor-pointer"
                  title="Remove item"
                >
                  <IconTrash size={14} />
                </button>
              </div>
              </motion.div>
            ))}
          </AnimatePresence>
        )}
      </div>

      {/* Smart Mod Porter Modal */}
      <SmartModPorterModal
        isOpen={isPorterOpen}
        onClose={() => setIsPorterOpen(false)}
        targetInstance={
          instances.find((i) => i.id === instanceId) || {
            id: instanceId,
            name: "Current Instance",
            version: "1.21.11",
            loader: "fabric",
          }
        }
        allInstances={instances}
        onSuccess={() => fetchInstalledItems(instanceId)}
      />
    </div>
  );
};
