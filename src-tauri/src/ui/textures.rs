use std::collections::{HashMap, HashSet};
use std::sync::mpsc;

use egui::{ColorImage, Context, TextureFilter, TextureHandle, TextureOptions};

static APP_ICON_BYTES: &[u8] = include_bytes!("../../icons/icon.png");
static MOON_LOGO_BYTES: &[u8] = include_bytes!("../../assets/moon_logo_ui.png");
static MOON_PART_OUTER_BYTES: &[u8] = include_bytes!("../../assets/moon_part_outer.png");
static MOON_PART_INNER_BYTES: &[u8] = include_bytes!("../../assets/moon_part_inner.png");
static MOON_PART_STAR_BYTES: &[u8] = include_bytes!("../../assets/moon_part_star.png");

static NAV_HOME_BYTES: &[u8] = include_bytes!("../../assets/icons/nav_home.png");
static NAV_INSTANCES_BYTES: &[u8] = include_bytes!("../../assets/icons/nav_instances.png");
static NAV_MODRINTH_BYTES: &[u8] = include_bytes!("../../assets/icons/nav_modrinth.png");
static NAV_DOWNLOADS_BYTES: &[u8] = include_bytes!("../../assets/icons/nav_downloads.png");
static NAV_CONSOLE_BYTES: &[u8] = include_bytes!("../../assets/icons/nav_console.png");
static NAV_JAVA_BYTES: &[u8] = include_bytes!("../../assets/icons/nav_java.png");
static NAV_SETTINGS_BYTES: &[u8] = include_bytes!("../../assets/icons/nav_settings.png");
static NAV_BELL_BYTES: &[u8] = include_bytes!("../../assets/icons/nav_bell.png");

static ICO_PLAY_BYTES: &[u8] = include_bytes!("../../assets/icons/ico_play.png");
static ICO_USER_BYTES: &[u8] = include_bytes!("../../assets/icons/ico_user.png");
static ICO_REFRESH_BYTES: &[u8] = include_bytes!("../../assets/icons/ico_refresh.png");
static ICO_PACKAGE_BYTES: &[u8] = include_bytes!("../../assets/icons/ico_package.png");
static ICO_STAR_BYTES: &[u8] = include_bytes!("../../assets/icons/ico_star.png");
static ICO_SEARCH_BYTES: &[u8] = include_bytes!("../../assets/icons/ico_search.png");
static ICO_CHECK_BYTES: &[u8] = include_bytes!("../../assets/icons/ico_check.png");
static ICO_FOLDER_BYTES: &[u8] = include_bytes!("../../assets/icons/ico_folder.png");

static HERO_WINTER_BYTES: &[u8] = include_bytes!("../../assets/hero_winter_taiga.jpg");
static TILE_CAMPFIRE_BYTES: &[u8] = include_bytes!("../../assets/tile_campfire.jpg");
static HERO_OBSIDIAN_BYTES: &[u8] = include_bytes!("../../assets/hero_obsidian.jpg");
static BIOME_FJORD_BYTES: &[u8] = include_bytes!("../../assets/biome_fjord.jpg");
static BIOME_SANCTUARY_BYTES: &[u8] = include_bytes!("../../assets/biome_sanctuary.jpg");
static SPOTLIGHT_COSMETICS_BYTES: &[u8] = include_bytes!("../../assets/spotlight_cosmetics.jpg");
static SPOTLIGHT_HUD_BYTES: &[u8] = include_bytes!("../../assets/spotlight_hud.jpg");
static WORLD_PEAKS_BYTES: &[u8] = include_bytes!("../../assets/world_peaks.jpg");

#[derive(Clone, Copy)]
pub struct IconTexIds {
    pub nav_home: Option<egui::TextureId>,
    pub nav_instances: Option<egui::TextureId>,
    pub nav_modrinth: Option<egui::TextureId>,
    pub nav_downloads: Option<egui::TextureId>,
    pub nav_console: Option<egui::TextureId>,
    pub nav_java: Option<egui::TextureId>,
    pub nav_settings: Option<egui::TextureId>,
    pub nav_bell: Option<egui::TextureId>,
    pub ico_play: Option<egui::TextureId>,
    pub ico_user: Option<egui::TextureId>,
    pub ico_refresh: Option<egui::TextureId>,
    pub ico_package: Option<egui::TextureId>,
    pub ico_star: Option<egui::TextureId>,
    pub ico_search: Option<egui::TextureId>,
    pub ico_check: Option<egui::TextureId>,
    pub ico_folder: Option<egui::TextureId>,
}

impl IconTexIds {
    pub fn get(ctx: &Context) -> Option<Self> {
        ctx.data(|d| d.get_temp::<Self>(egui::Id::new("moon_icon_ids")))
    }
}

pub struct TextureCache {
    pub moon_logo: Option<TextureHandle>,
    pub moon_part_outer: Option<TextureHandle>,
    pub moon_part_inner: Option<TextureHandle>,
    pub moon_part_star: Option<TextureHandle>,
    pub nav_home: Option<TextureHandle>,
    pub nav_instances: Option<TextureHandle>,
    pub nav_modrinth: Option<TextureHandle>,
    pub nav_downloads: Option<TextureHandle>,
    pub nav_console: Option<TextureHandle>,
    pub nav_java: Option<TextureHandle>,
    pub nav_settings: Option<TextureHandle>,
    pub nav_bell: Option<TextureHandle>,
    pub ico_play: Option<TextureHandle>,
    pub ico_user: Option<TextureHandle>,
    pub ico_refresh: Option<TextureHandle>,
    pub ico_package: Option<TextureHandle>,
    pub ico_star: Option<TextureHandle>,
    pub ico_search: Option<TextureHandle>,
    pub ico_check: Option<TextureHandle>,
    pub ico_folder: Option<TextureHandle>,
    pub hero_art: Option<TextureHandle>,
    pub tile_campfire: Option<TextureHandle>,
    pub hero_obsidian: Option<TextureHandle>,
    pub biome_fjord: Option<TextureHandle>,
    pub biome_sanctuary: Option<TextureHandle>,
    pub spotlight_cosmetics: Option<TextureHandle>,
    pub spotlight_hud: Option<TextureHandle>,
    pub world_peaks: Option<TextureHandle>,
    remote_textures: HashMap<String, TextureHandle>,
    skin_rgba_cache: HashMap<String, image::RgbaImage>,
    skin_head_cache: HashMap<String, TextureHandle>,
    in_flight: HashSet<String>,
    failed: HashSet<String>,
    tx: mpsc::Sender<(String, Result<ColorImage, String>)>,
    rx: mpsc::Receiver<(String, Result<ColorImage, String>)>,
    skin_tx: mpsc::Sender<(String, Result<image::RgbaImage, String>)>,
    skin_rx: mpsc::Receiver<(String, Result<image::RgbaImage, String>)>,
}

fn sharp_texture_options() -> TextureOptions {
    TextureOptions::LINEAR.with_mipmap_mode(Some(TextureFilter::Linear))
}

fn sharp_icon_options() -> TextureOptions {
    TextureOptions::LINEAR.with_mipmap_mode(Some(TextureFilter::Linear))
}

fn load_static_png(ctx: &Context, name: &str, bytes: &[u8]) -> Option<TextureHandle> {
    decode_image(bytes)
        .ok()
        .map(|img| ctx.load_texture(name, img, sharp_icon_options()))
}

impl TextureCache {
    pub fn new(ctx: &Context) -> Self {
        let (tx, rx) = mpsc::channel();
        let (skin_tx, skin_rx) = mpsc::channel();
        let moon_logo = load_static_png(ctx, "moon_logo", MOON_LOGO_BYTES);
        let moon_part_outer = load_static_png(ctx, "moon_part_outer", MOON_PART_OUTER_BYTES);
        let moon_part_inner = load_static_png(ctx, "moon_part_inner", MOON_PART_INNER_BYTES);
        let moon_part_star = load_static_png(ctx, "moon_part_star", MOON_PART_STAR_BYTES);
        let nav_home = load_static_png(ctx, "nav_home", NAV_HOME_BYTES);
        let nav_instances = load_static_png(ctx, "nav_instances", NAV_INSTANCES_BYTES);
        let nav_modrinth = load_static_png(ctx, "nav_modrinth", NAV_MODRINTH_BYTES);
        let nav_downloads = load_static_png(ctx, "nav_downloads", NAV_DOWNLOADS_BYTES);
        let nav_console = load_static_png(ctx, "nav_console", NAV_CONSOLE_BYTES);
        let nav_java = load_static_png(ctx, "nav_java", NAV_JAVA_BYTES);
        let nav_settings = load_static_png(ctx, "nav_settings", NAV_SETTINGS_BYTES);
        let nav_bell = load_static_png(ctx, "nav_bell", NAV_BELL_BYTES);
        let ico_play = load_static_png(ctx, "ico_play", ICO_PLAY_BYTES);
        let ico_user = load_static_png(ctx, "ico_user", ICO_USER_BYTES);
        let ico_refresh = load_static_png(ctx, "ico_refresh", ICO_REFRESH_BYTES);
        let ico_package = load_static_png(ctx, "ico_package", ICO_PACKAGE_BYTES);
        let ico_star = load_static_png(ctx, "ico_star", ICO_STAR_BYTES);
        let ico_search = load_static_png(ctx, "ico_search", ICO_SEARCH_BYTES);
        let ico_check = load_static_png(ctx, "ico_check", ICO_CHECK_BYTES);
        let ico_folder = load_static_png(ctx, "ico_folder", ICO_FOLDER_BYTES);
        ctx.data_mut(|d| {
            d.insert_temp(
                egui::Id::new("moon_icon_ids"),
                IconTexIds {
                    nav_home: nav_home.as_ref().map(|t| t.id()),
                    nav_instances: nav_instances.as_ref().map(|t| t.id()),
                    nav_modrinth: nav_modrinth.as_ref().map(|t| t.id()),
                    nav_downloads: nav_downloads.as_ref().map(|t| t.id()),
                    nav_console: nav_console.as_ref().map(|t| t.id()),
                    nav_java: nav_java.as_ref().map(|t| t.id()),
                    nav_settings: nav_settings.as_ref().map(|t| t.id()),
                    nav_bell: nav_bell.as_ref().map(|t| t.id()),
                    ico_play: ico_play.as_ref().map(|t| t.id()),
                    ico_user: ico_user.as_ref().map(|t| t.id()),
                    ico_refresh: ico_refresh.as_ref().map(|t| t.id()),
                    ico_package: ico_package.as_ref().map(|t| t.id()),
                    ico_star: ico_star.as_ref().map(|t| t.id()),
                    ico_search: ico_search.as_ref().map(|t| t.id()),
                    ico_check: ico_check.as_ref().map(|t| t.id()),
                    ico_folder: ico_folder.as_ref().map(|t| t.id()),
                },
            );
        });

        let tx_art = tx.clone();
        let ctx_art = ctx.clone();
        std::thread::spawn(move || {
            for (key, bytes) in [
                ("__art_hero", HERO_WINTER_BYTES),
                ("__art_campfire", TILE_CAMPFIRE_BYTES),
                ("__art_obsidian", HERO_OBSIDIAN_BYTES),
                ("__art_fjord", BIOME_FJORD_BYTES),
                ("__art_sanctuary", BIOME_SANCTUARY_BYTES),
                ("__art_peaks", WORLD_PEAKS_BYTES),
                ("__art_cosmetics", SPOTLIGHT_COSMETICS_BYTES),
                ("__art_hud", SPOTLIGHT_HUD_BYTES),
            ] {
                if let Ok(img) = decode_image(bytes) {
                    let _ = tx_art.send((key.to_string(), Ok(img)));
                    ctx_art.request_repaint();
                }
            }
        });
        Self {
            moon_logo,
            moon_part_outer,
            moon_part_inner,
            moon_part_star,
            nav_home,
            nav_instances,
            nav_modrinth,
            nav_downloads,
            nav_console,
            nav_java,
            nav_settings,
            nav_bell,
            ico_play,
            ico_user,
            ico_refresh,
            ico_package,
            ico_star,
            ico_search,
            ico_check,
            ico_folder,
            hero_art: None,
            tile_campfire: None,
            hero_obsidian: None,
            biome_fjord: None,
            biome_sanctuary: None,
            spotlight_cosmetics: None,
            spotlight_hud: None,
            world_peaks: None,
            remote_textures: HashMap::new(),
            skin_rgba_cache: HashMap::new(),
            skin_head_cache: HashMap::new(),
            in_flight: HashSet::new(),
            failed: HashSet::new(),
            tx,
            rx,
            skin_tx,
            skin_rx,
        }
    }

    pub fn poll(&mut self, ctx: &Context) {
        while let Ok((url, res)) = self.rx.try_recv() {
            self.in_flight.remove(&url);
            match res {
                Ok(img) => {
                    let handle = ctx.load_texture(&url, img, sharp_texture_options());
                    match url.as_str() {
                        "__art_hero" => self.hero_art = Some(handle),
                        "__art_campfire" => self.tile_campfire = Some(handle),
                        "__art_obsidian" => self.hero_obsidian = Some(handle),
                        "__art_fjord" => self.biome_fjord = Some(handle),
                        "__art_sanctuary" => self.biome_sanctuary = Some(handle),
                        "__art_cosmetics" => self.spotlight_cosmetics = Some(handle),
                        "__art_hud" => self.spotlight_hud = Some(handle),
                        "__art_peaks" => self.world_peaks = Some(handle),
                        _ => {
                            self.remote_textures.insert(url, handle);
                        }
                    }
                    ctx.request_repaint();
                }
                Err(_) => {
                    self.failed.insert(url);
                }
            }
        }
        while let Ok((key, res)) = self.skin_rx.try_recv() {
            self.in_flight.remove(&key);
            match res {
                Ok(rgba) => {
                    let head_img = extract_head_color_image(&rgba);
                    let handle = ctx.load_texture(
                        format!("skin_head_{}", key),
                        head_img,
                        TextureOptions::NEAREST,
                    );
                    self.skin_head_cache.insert(key.clone(), handle);
                    self.skin_rgba_cache.insert(key, rgba);
                    ctx.request_repaint();
                }
                Err(_) => {
                    self.failed.insert(key);
                }
            }
        }
    }

    pub fn invalidate_account_skin(&mut self, account_id: &str) {
        let prefix = format!("__skin_acc:{}", account_id);
        self.skin_rgba_cache.retain(|k, _| !k.starts_with(&prefix));
        self.skin_head_cache.retain(|k, _| !k.starts_with(&prefix));
        self.in_flight.retain(|k| !k.starts_with(&prefix));
        self.failed.retain(|k| !k.starts_with(&prefix));
    }

    pub fn ensure_account_skin(&mut self, acc: &crate::auth::types::Account) -> String {
        let skin_sig = acc.skin_url.as_deref().unwrap_or("");
        let key = format!("__skin_acc:{}:{}", acc.id, skin_sig.len());
        if self.skin_rgba_cache.contains_key(&key)
            || self.in_flight.contains(&key)
            || self.failed.contains(&key)
        {
            return key;
        }
        self.in_flight.insert(key.clone());
        let tx = self.skin_tx.clone();
        let key_owned = key.clone();
        let acc_id = acc.id.clone();
        let skin_url = acc.skin_url.clone();
        let username = acc.username.clone();
        std::thread::spawn(move || {
            let res = load_account_skin_blocking(&acc_id, skin_url.as_deref(), &username);
            let _ = tx.send((key_owned, res));
        });
        key
    }

    pub fn account_skin_rgba(&mut self, acc: &crate::auth::types::Account) -> Option<&image::RgbaImage> {
        let key = self.ensure_account_skin(acc);
        self.skin_rgba_cache.get(&key)
    }

    pub fn account_head_texture(&mut self, acc: &crate::auth::types::Account) -> Option<&TextureHandle> {
        let key = self.ensure_account_skin(acc);
        self.skin_head_cache.get(&key)
    }

    pub fn get_or_fetch(&mut self, url: &str) -> Option<&TextureHandle> {
        if url.is_empty() || self.failed.contains(url) {
            return None;
        }
        if let Some(tex) = self.remote_textures.get(url) {
            return Some(tex);
        }
        if !self.in_flight.contains(url) {
            self.in_flight.insert(url.to_string());
            let tx = self.tx.clone();
            let url_owned = url.to_string();
            std::thread::spawn(move || {
                let res = fetch_image_blocking(&url_owned);
                let _ = tx.send((url_owned, res));
            });
        }
        None
    }

    pub fn artwork_for_instance(&self, index: usize) -> Option<&TextureHandle> {
        let slots = [
            self.tile_campfire.as_ref(),
            self.biome_sanctuary.as_ref(),
            self.biome_fjord.as_ref(),
            self.world_peaks.as_ref(),
            self.hero_obsidian.as_ref(),
            self.hero_art.as_ref(),
        ];
        slots[index % slots.len()]
            .or(self.tile_campfire.as_ref())
            .or(self.hero_art.as_ref())
            .or(self.biome_fjord.as_ref())
    }
}

pub fn load_window_icon() -> Option<egui::IconData> {
    let img = image::load_from_memory(APP_ICON_BYTES).ok()?.into_rgba8();
    let (width, height) = img.dimensions();
    Some(egui::IconData {
        rgba: img.into_raw(),
        width,
        height,
    })
}

fn decode_image(bytes: &[u8]) -> Result<ColorImage, String> {
    let img = image::load_from_memory(bytes).map_err(|e| e.to_string())?;
    let size = [img.width() as usize, img.height() as usize];
    let rgba = img.to_rgba8();
    Ok(ColorImage::from_rgba_unmultiplied(size, rgba.as_raw()))
}

pub fn extract_head_color_image(skin: &image::RgbaImage) -> ColorImage {
    let (sw, sh) = skin.dimensions();
    let scale = 8usize;
    let out_dim = 8 * scale;
    let mut pixels = vec![0u8; out_dim * out_dim * 4];
    for y in 0..8u32 {
        for x in 0..8u32 {
            let mut base = if 8 + x < sw && 8 + y < sh {
                *skin.get_pixel(8 + x, 8 + y)
            } else {
                image::Rgba([206, 158, 126, 255])
            };
            if 40 + x < sw && 8 + y < sh {
                let hat = *skin.get_pixel(40 + x, 8 + y);
                let a = hat[3] as f32 / 255.0;
                if a > 0.01 {
                    for c in 0..3 {
                        base[c] = (hat[c] as f32 * a + base[c] as f32 * (1.0 - a))
                            .clamp(0.0, 255.0) as u8;
                    }
                    base[3] = 255;
                }
            }
            base[3] = 255;
            for dy in 0..scale {
                for dx in 0..scale {
                    let ox = x as usize * scale + dx;
                    let oy = y as usize * scale + dy;
                    let idx = (oy * out_dim + ox) * 4;
                    pixels[idx..idx + 4].copy_from_slice(&base.0);
                }
            }
        }
    }
    ColorImage::from_rgba_unmultiplied([out_dim, out_dim], &pixels)
}

fn load_account_skin_blocking(
    account_id: &str,
    skin_url: Option<&str>,
    username: &str,
) -> Result<image::RgbaImage, String> {
    // 1. Local saved skin file (.fluxlauncher/skins/<account_id>.png)
    let local_path = crate::FluxPaths::skins().join(format!("{}.png", account_id));
    if local_path.is_file() {
        if let Ok(bytes) = std::fs::read(&local_path) {
            if let Ok(img) = image::load_from_memory(&bytes) {
                return Ok(img.to_rgba8());
            }
        }
    }

    // 2. Account skin_url (data URI or HTTP(S))
    if let Some(url) = skin_url {
        if let Some(comma) = url.find(',') {
            if url.starts_with("data:image") {
                use base64::Engine as _;
                if let Ok(bytes) = base64::engine::general_purpose::STANDARD.decode(&url[comma + 1..]) {
                    if let Ok(img) = image::load_from_memory(&bytes) {
                        return Ok(img.to_rgba8());
                    }
                }
            }
        } else if url.starts_with("http://") || url.starts_with("https://") {
            if let Ok(bytes) = fetch_bytes_blocking(url) {
                if let Ok(img) = image::load_from_memory(&bytes) {
                    return Ok(img.to_rgba8());
                }
            }
        }
    }

    // 3. Fallback: fetch real player skin from Mojang/mc-heads by username
    let fallback_url = format!("https://mc-heads.net/skin/{}", username);
    if let Ok(bytes) = fetch_bytes_blocking(&fallback_url) {
        if let Ok(img) = image::load_from_memory(&bytes) {
            return Ok(img.to_rgba8());
        }
    }

    Err("No skin available".to_string())
}

fn fetch_bytes_blocking(url: &str) -> Result<Vec<u8>, String> {
    let rt = tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()
        .map_err(|e| e.to_string())?;
    rt.block_on(async {
        let client = reqwest::Client::builder()
            .timeout(std::time::Duration::from_secs(8))
            .build()
            .map_err(|e| e.to_string())?;
        let resp = client
            .get(url)
            .header("User-Agent", "MoonLauncher/3.2.0")
            .send()
            .await
            .map_err(|e| e.to_string())?;
        if !resp.status().is_success() {
            return Err(format!("HTTP {}", resp.status()));
        }
        Ok(resp.bytes().await.map_err(|e| e.to_string())?.to_vec())
    })
}

fn fetch_image_blocking(url: &str) -> Result<ColorImage, String> {
    let bytes = fetch_bytes_blocking(url)?;
    decode_image(&bytes)
}
