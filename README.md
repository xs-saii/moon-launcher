# Moon Launcher

**Current Release:** `v3.1.0`

A fast, lightweight Minecraft desktop launcher built with Tauri, React, and Rust.

---

## What Happened in `v3.1.0`

- **Multi-Version Support:** Full companion support across `1.21.11`, `26.1`, `26.1.1`, `26.1.2`, `26.2`, `26.3`, and `26.4`.
- **Launcher Redesign:** Animated campfire hero stage with live player skin preview, cleaner navigation, and streamlined instance management.
- **Moon Coins & 3D Accessories:** Playtime rewards and wearable 3D cosmetics with live previews.
- **In-Game Vector HUD & Crosshair:** Hardware-accelerated vector UI, live crosshair preview, F5 third-person crosshair support, smooth HUD, and custom loading screen.
- **Compatibility & Fixes:** Smarter optimization mod installation, accurate crash reporting, and skin/cape sync fixes.

---

## What Is Going to Happen (Roadmap)

- **Open Source Transition:** Preparing the public launcher repository while keeping backend/private services separate.
- **More 3D Cosmetics:** Additional animated accessories and community-requested models.
- **Expanded Version Support:** Ongoing updates for upcoming Minecraft releases and smoother auto-updates.

---

## Repository Structure

| Path | Description |
| :--- | :--- |
| `src/` | Tauri React + TypeScript launcher frontend |
| `src-tauri/` | Rust backend and Minecraft launch pipeline |
| `moon-mod/` | Fabric companion mod (`1.21.11`) |

---

## License

Copyright (c) 2026 Moon Launcher Team. All Rights Reserved.  
See [LICENSE](LICENSE) for full terms — personal viewing/compiling only; redistribution, rebranding, derivative launchers/clients, and commercial use are strictly prohibited.
