import React from "react";
import { motion, AnimatePresence, useReducedMotion } from "framer-motion";
import { useToastStore, ToastItem } from "../../stores/useToastStore";
import { IconCheck, IconAlertCircle, IconInfo, IconClose } from "../icons";

export const ToastContainer: React.FC = () => {
  const { toasts, removeToast } = useToastStore();
  const reduceMotion = useReducedMotion();

  const getToastIcon = (type: ToastItem["type"]) => {
    switch (type) {
      case "success":
        return <IconCheck size={18} className="text-emerald-400 shrink-0" />;
      case "error":
        return <IconAlertCircle size={18} className="text-red-400 shrink-0" />;
      case "warning":
        return <IconAlertCircle size={18} className="text-amber-400 shrink-0" />;
      default:
        return <IconInfo size={18} className="text-[var(--color-accent-mid)] shrink-0" />;
    }
  };

  const getBorderColor = (type: ToastItem["type"]) => {
    switch (type) {
      case "success":
        return "border-emerald-500/30 bg-emerald-500/5";
      case "error":
        return "border-red-500/30 bg-red-500/5";
      case "warning":
        return "border-amber-500/30 bg-amber-500/5";
      default:
        return "border-[var(--color-accent-mid)]/30 bg-[var(--color-accent-mid)]/5";
    }
  };

  return (
    <div
      className="fixed bottom-6 right-6 z-50 flex flex-col gap-2.5 max-w-md pointer-events-none"
      aria-live="polite"
      aria-relevant="additions"
    >
      <AnimatePresence>
        {toasts.map((t) => (
          <motion.div
            key={t.id}
            initial={{ opacity: 0, y: reduceMotion ? 0 : 12 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: reduceMotion ? 0 : 6, transition: { duration: 0.14 } }}
            transition={
              reduceMotion
                ? { duration: 0.01 }
                : { type: "spring", stiffness: 420, damping: 32, mass: 0.7 }
            }
            className={`pointer-events-auto flex items-start gap-3 p-3.5 rounded-xl border backdrop-blur-2xl shadow-2xl bg-zinc-950/90 text-zinc-100 ${getBorderColor(
              t.type
            )}`}
          >
            <div className="mt-0.5">{getToastIcon(t.type)}</div>
            <div className="flex-1 text-xs leading-relaxed font-medium text-zinc-200">
              {t.message}
            </div>
            <button
              onClick={() => removeToast(t.id)}
              type="button"
              aria-label="Dismiss notification"
              className="text-zinc-400 hover:text-white focus-visible:text-white transition-colors p-0.5 -mr-1 -mt-0.5 rounded focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/50"
            >
              <IconClose size={14} />
            </button>
          </motion.div>
        ))}
      </AnimatePresence>
    </div>
  );
};
