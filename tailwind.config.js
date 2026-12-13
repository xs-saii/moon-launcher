/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      fontFamily: {
        sans: ['"Inter Variable"', '"Inter"', '"Segoe UI"', 'system-ui', 'sans-serif'],
        mono: ['"JetBrains Mono"', '"Cascadia Code"', 'Consolas', 'monospace'],
      },
      colors: {
        flux: {
          bg: "var(--color-bg)",
          elevated: "var(--color-bg-elevated)",
          card: "var(--glass-bg)",
          cardHover: "var(--glass-bg-hover)",
          border: "var(--glass-border)",
          borderHover: "var(--glass-border-highlight)",
          accent: "var(--color-accent-mid)",
          accentStart: "var(--color-accent-start)",
          accentMid: "var(--color-accent-mid)",
          accentEnd: "var(--color-accent-end)",
          accentGlow: "var(--color-accent-glow)",
          accentBorder: "var(--color-accent-border)",
          textPrimary: "var(--color-text-primary)",
          textSecondary: "var(--color-text-secondary)",
          textMuted: "var(--color-text-muted)",
          textDim: "var(--color-text-dim)",
          statusSuccess: "var(--color-status-success)",
          statusWarning: "var(--color-status-warning)",
          statusDanger: "var(--color-status-danger)",
          // Static color values retained for explicit use cases
          cyan: "#FFFFFF",
          sky: "#F4F4F5",
          indigo: "#E4E4E7",
          violet: "#D4D4D8",
        },
      },
      backgroundImage: {
        "flux-gradient": "var(--accent-gradient)",
        "flux-gradient-hover": "var(--accent-gradient-hover)",
      },
      backdropBlur: {
        xs: "2px",
        glass: "16px",
        "glass-heavy": "24px",
      },
      boxShadow: {
        glass: "0 8px 32px 0 rgba(0, 0, 0, 0.37)",
        "glass-glow": "0 0 24px -4px var(--color-accent-glow)",
      },
    },
  },
  plugins: [],
};
