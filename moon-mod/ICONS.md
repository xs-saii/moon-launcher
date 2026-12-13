# Flux Mod — Icon Specification & Design Catalog

This document catalogues all pixel-art icons used within the Flux Mod in-game interface and main menu overhaul.

## Palette & Grid Constraints
- **Grid Resolution**: 16×16 px (HUD & Modules), 32×32 px (Kinetic Flux Brand Insignia).
- **Style Rules**: Hand-crafted pixel matrices generated directly by code. Zero AI generation, zero third-party icon packs, zero vanilla Minecraft texture re-use.
- **Color Palette**:
  - `CYAN_CORE`: `#38BDF8` (`rgba(56, 189, 248, 255)`) — Main Kinetic Flux accent.
  - `CYAN_GLOW`: `#7DD3FC` (`rgba(125, 211, 252, 255)`) — Specular highlight and active indicators.
  - `CYAN_DEEP`: `#0284C7` (`rgba(2, 132, 199, 255)`) — Shadows and secondary accents.
  - `SLATE_WHITE`: `#F8FAFC` (`rgba(248, 250, 252, 255)`) — High-contrast labels & keycaps.
  - `SLATE_MUTED`: `#94A3B8` (`rgba(148, 163, 184, 255)`) — Disabled / inactive states.
  - `SLATE_DARK`: `#0F172A` (`rgba(15, 23, 42, 255)`) — Pixel outlines and depth boundaries.
  - `TRANSPARENT`: `0x00000000` — Empty grid pixels.

## Icon Catalog

| File Name | Dimensions | Purpose & Description |
| :--- | :---: | :--- |
| `icon_fps.png` | 16×16 | Monitor display with real-time frame graph line pulsing across the screen. |
| `icon_cps.png` | 16×16 | Ergonomic mouse body with left-click trigger highlight and sonic click pulse waves. |
| `icon_keystrokes.png` | 16×16 | WASD physical key matrix with distinct key borders and cyan-glow forward key. |
| `icon_coords.png` | 16×16 | Precision navigation crosshairs with cardinal coordinate diamond marker. |
| `icon_freelook.png` | 16×16 | Cybernetic vision eye with orbital camera rotation path arcs. |
| `icon_zoom.png` | 16×16 | Optical magnifying lens with refractive glass gradient and angled handle. |
| `icon_movement.png` | 16×16 | Aerodynamic running shoe with kinetic velocity trailing lines. |
| `icon_ping.png` | 16×16 | Ascending 4-stage network telemetry signal bars. |
| `icon_armor.png` | 16×16 | Heraldic tactical shield featuring central durability gem. |
| `icon_screenshot.png` | 16×16 | Minimalist camera aperture chassis with optical shutter core and flash button. |
| `icon_hud_editor.png` | 16×16 | 4-directional spatial translation crosshair with magnetic snap arrowheads. |
| `icon_crosshair.png` | 16×16 | Tactical 4-axis target reticle with cyan sight arms and dark outline. |
| `icon_settings.png` | 16×16 | 8-toothed precision mechanical gear with glowing cyan drive axle. |
| `logo_flux_32.png` | 32×32 | Kinetic Flux geometric 'F' insignia featuring cyan chamfers and cybernetic glass styling. |

## Source & Generation
Generated deterministically via `com.fluxlauncher.mod.tools.GeneratePixelIcons` into `flux-mod/src/main/resources/assets/fluxmod/textures/gui/icons/`.
