import React, { useState } from "react";
import {
  DependencyResolutionResult,
} from "../../stores/useModrinthStore";
import {
  IconDownload,
  IconPackage,
} from "../icons/NavIcons";

interface DependencyResolutionModalProps {
  resolution: DependencyResolutionResult;
  isInstalling: boolean;
  onCancel: () => void;
  onConfirm: (selectedOptionalIds: string[]) => void;
}

export const DependencyResolutionModal: React.FC<DependencyResolutionModalProps> = ({
  resolution,
  isInstalling,
  onCancel,
  onConfirm,
}) => {
  // Pre-select all optional dependencies by default, but let user toggle them
  const [selectedOptional, setSelectedOptional] = useState<string[]>(
    resolution.optional.map((item) => item.version_id)
  );

  const toggleOptional = (id: string) => {
    setSelectedOptional((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  };

  const formatFileSize = (bytes: number) => {
    if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
    return `${Math.round(bytes / 1024)} KB`;
  };

  // Calculate dynamic download size including selected optional dependencies
  const optionalBytes = resolution.optional
    .filter((o) => selectedOptional.includes(o.version_id))
    .reduce((sum, item) => sum + item.file_size, 0);

  const totalBytes = resolution.total_download_size + optionalBytes;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-6 bg-black/80 backdrop-blur-md animate-fade-in">
      <div className="relative w-full max-w-xl flex flex-col rounded-3xl bg-zinc-950/95 border border-white/10 shadow-2xl overflow-hidden text-zinc-100">
        {/* Header */}
        <div className="px-6 pt-6 pb-4 border-b border-white/[0.06] bg-zinc-900/50">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-white/[0.08] border border-white/20 flex items-center justify-center text-white">
              <IconPackage size={20} />
            </div>
            <div>
              <h2 className="text-base font-bold text-zinc-100 tracking-tight">
                Install {resolution.root_project_name}
              </h2>
              <p className="text-xs text-zinc-400">
                Version {resolution.root_version.version_number} • Review dependencies before installing
              </p>
            </div>
          </div>
        </div>

        {/* Content list */}
        <div className="p-6 space-y-4 max-h-[60vh] overflow-y-auto custom-scrollbar">
          {/* Conflicts notice if any */}
          {resolution.conflicts.length > 0 && (
            <div className="p-3.5 rounded-2xl bg-red-500/10 border border-red-500/25 text-red-300 text-xs space-y-1">
              <div className="font-bold flex items-center gap-1.5">
                <span>⚠️ Incompatibility or Conflict Detected:</span>
              </div>
              {resolution.conflicts.map((c, idx) => (
                <div key={idx} className="text-[11px] text-red-400/90 pl-4 list-disc">
                  • {c}
                </div>
              ))}
            </div>
          )}

          {/* Required Dependencies */}
          <div>
            <div className="flex items-center justify-between text-xs font-semibold text-zinc-300 mb-2">
              <div className="flex items-center gap-1.5">
                <span className="w-2 h-2 rounded-full bg-emerald-400" />
                <span>Required Dependencies ({resolution.required.length})</span>
              </div>
              <span className="text-[10px] text-emerald-400 uppercase font-mono">
                Auto-installed
              </span>
            </div>

            {resolution.required.length === 0 ? (
              <div className="p-3 rounded-xl bg-white/[0.02] border border-white/[0.05] text-xs text-zinc-500 italic">
                No external dependencies required.
              </div>
            ) : (
              <div className="space-y-1.5">
                {resolution.required.map((item) => (
                  <div
                    key={item.version_id}
                    className="p-3 rounded-xl bg-zinc-900/80 border border-white/[0.06] flex items-center justify-between text-xs"
                  >
                    <div>
                      <div className="font-semibold text-zinc-200">{item.project_name}</div>
                      <div className="text-[10px] text-zinc-400 font-mono mt-0.5">
                        {item.file_name}
                      </div>
                    </div>
                    <span className="text-zinc-400 text-xs font-mono">
                      {formatFileSize(item.file_size)}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Optional Dependencies */}
          {resolution.optional.length > 0 && (
            <div>
              <div className="flex items-center justify-between text-xs font-semibold text-zinc-300 mb-2">
                <div className="flex items-center gap-1.5">
                  <span className="w-2 h-2 rounded-full bg-white shadow-[0_0_6px_rgba(255,255,255,0.7)]" />
                  <span>Optional Add-ons ({resolution.optional.length})</span>
                </div>
                <span className="text-[10px] text-zinc-300 font-medium">Select to include</span>
              </div>

              <div className="space-y-1.5">
                {resolution.optional.map((item) => {
                  const isChecked = selectedOptional.includes(item.version_id);
                  return (
                    <label
                      key={item.version_id}
                      className={`p-3 rounded-xl border flex items-center justify-between text-xs cursor-pointer transition-all ${
                        isChecked
                          ? "bg-white/[0.08] border-white/25"
                          : "bg-zinc-900/40 border-white/[0.06] opacity-70 hover:opacity-100"
                      }`}
                    >
                      <div className="flex items-center gap-3">
                        <input
                          type="checkbox"
                          checked={isChecked}
                          onChange={() => toggleOptional(item.version_id)}
                          className="rounded bg-zinc-900 border-white/20 accent-white focus:ring-0"
                        />
                        <div>
                          <div className="font-semibold text-zinc-200">{item.project_name}</div>
                          <div className="text-[10px] text-zinc-400 font-mono mt-0.5">
                            {item.file_name}
                          </div>
                        </div>
                      </div>
                      <span className="text-zinc-400 text-xs font-mono">
                        {formatFileSize(item.file_size)}
                      </span>
                    </label>
                  );
                })}
              </div>
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="px-6 py-4 border-t border-white/[0.06] bg-zinc-900/50 flex items-center justify-between">
          <div className="text-xs text-zinc-400">
            Total download: <span className="font-bold text-zinc-200">{formatFileSize(totalBytes)}</span>
          </div>

          <div className="flex items-center gap-2">
            <button
              onClick={onCancel}
              disabled={isInstalling}
              className="px-4 py-2 rounded-xl bg-white/[0.06] hover:bg-white/[0.12] text-zinc-300 font-semibold text-xs transition-colors"
            >
              Cancel
            </button>
            <button
              onClick={() => onConfirm(selectedOptional)}
              disabled={isInstalling}
              className="flex items-center gap-2 px-5 py-2 rounded-xl bg-gradient-to-r from-emerald-500 to-teal-500 hover:from-emerald-400 hover:to-teal-400 text-zinc-950 font-bold text-xs shadow-lg shadow-emerald-500/20 transition-all disabled:opacity-50"
            >
              {isInstalling ? (
                <>
                  <div className="w-3.5 h-3.5 rounded-full border-2 border-zinc-950 border-t-transparent animate-spin" />
                  <span>Installing...</span>
                </>
              ) : (
                <>
                  <IconDownload size={14} />
                  <span>Install Content</span>
                </>
              )}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
