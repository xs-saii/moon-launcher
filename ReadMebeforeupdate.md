# Moon Launcher — Update & Release Guide (v3.2.1)

Quick checklist before shipping any Moon Launcher update:

## 1. Required Compile-Time Environment Variables
Always compile `moon-launcher.exe` with these set so the in-app auto-updater connects to the Cloudflare update gateway:

```powershell
$env:MOON_UPDATE_URL = "https://flux-launcher-update-worker.xsoptimize-vin.workers.dev"
$env:MOON_UPDATE_TOKEN = "flux_sec_8f93a102c7e849204"
cargo build --release --manifest-path "src-tauri\Cargo.toml"
```

Verify the compiled binary contains the worker URL:
```powershell
[System.Text.Encoding]::ASCII.GetString([System.IO.File]::ReadAllBytes("src-tauri\target\release\moon-launcher.exe")).Contains("flux-launcher-update-worker")
```

> Note: Cosmetics, skins, capes, playtime leaderboard, and World Host Session IDs always talk to Supabase `moon-api` (`https://gwkxxfovoudlfryovxxt.supabase.co/functions/v1/moon-api`), independent of `MOON_UPDATE_URL`.

## 2. Version Bump Locations
1. `package.json`
2. `src-tauri/Cargo.toml`
3. `src-tauri/tauri.conf.json`
4. `src-tauri/src/ui/mod.rs`
5. `installer-tauri/Cargo.toml`, `installer-tauri/tauri.conf.json`, `installer-tauri/src/main.rs`, `installer-tauri/ui/index.html`
6. `installer-stub/Cargo.toml`, `installer-stub/src/main.rs`
7. `cloudflare-update-worker/version.json`
8. `website/src/components/*` (keep major updates in `ChangelogSection.tsx`)

## 3. Rebuild Companion Mod + Installer
1. Build `moon-mod`:
   ```powershell
   cd moon-mod; .\gradlew.bat build -x test; cd ..
   ```
   Copy `moon-mod\build\libs\fluxmod-1.0.0.jar` to:
   - `src-tauri\resources\fluxmod.jar`
   - `cloudflare-update-worker\fluxmod.jar`
   - `cloudflare-update-worker\release-assets\fluxmod.jar`
2. Update `cloudflare-update-worker\version.json` with new `version`, `mod_sha256`, `mods`, `installer_url`, `download_url`, and `published_at`.
3. Zip `src-tauri\target\release\moon-launcher.exe` into `cloudflare-update-worker\flux-launcher.zip` and copy/chunk to `cloudflare-update-worker\release-assets\`.
4. Build `installer-tauri` (or `installer-stub`) producing `Moon-Launcher-Setup.exe`.

## 4. Deploy & Publish
1. Deploy Cloudflare update worker:
   ```powershell
   cd cloudflare-update-worker; npx wrangler deploy; cd ..
   ```
   And upload `version.json` + `fluxmod.jar` + `flux-launcher.zip` to KV if served from KV fallback.
2. Build & deploy website:
   ```powershell
   cd website; cmd /c "npm run build"; npx wrangler deploy; cd ..
   ```
3. Publish GitHub Release `vX.Y.Z` with `Moon-Launcher-Setup.exe`:
   ```powershell
   gh release create vX.Y.Z Moon-Launcher-Setup.exe --title "Moon Launcher vX.Y.Z" --notes "..."
   ```
