use egui::{Color32, CornerRadius, FontData, FontDefinitions, FontFamily, Stroke, Style, Visuals};

// Approved Moon Launcher Obsidian Winter Palette
pub const BG_DEEP: Color32 = Color32::from_rgb(6, 6, 8); // #060608
pub const BG_WINDOW: Color32 = Color32::from_rgb(9, 9, 12); // #09090c
pub const BG_SIDEBAR: Color32 = Color32::from_rgb(13, 13, 17); // #0d0d11
pub const BG_CARD: Color32 = Color32::from_rgb(18, 18, 22); // #121216
pub const BG_CARD_ELEVATED: Color32 = Color32::from_rgb(26, 26, 32); // #1a1a20
pub const BG_INPUT: Color32 = Color32::from_rgb(13, 13, 17); // #0d0d11
pub const BG_HOVER: Color32 = Color32::from_rgb(36, 36, 44); // #24242c
pub const BG_SELECTED: Color32 = Color32::from_rgb(44, 44, 54); // #2c2c36

pub const BORDER_DEFAULT: Color32 = Color32::from_rgba_premultiplied(22, 22, 22, 22); // ~9% white hairline
pub const BORDER_HOVER: Color32 = Color32::from_rgba_premultiplied(52, 52, 52, 52); // ~20% white
pub const BORDER_SELECTED: Color32 = Color32::from_rgba_premultiplied(20, 108, 69, 128); // emerald focus

// Centralized 4px/8px layout & sizing tokens
pub struct DesignTokens;

impl DesignTokens {
    pub const SPACE_XS: f32 = 4.0;
    pub const SPACE_SM: f32 = 8.0;
    pub const SPACE_MD: f32 = 12.0;
    pub const SPACE_LG: f32 = 16.0;
    pub const SPACE_XL: f32 = 24.0;

    pub const HEIGHT_SM: f32 = 32.0;
    pub const HEIGHT_MD: f32 = 36.0;
    pub const HEIGHT_LG: f32 = 44.0;

    pub const TITLEBAR_H: f32 = 44.0;
    pub const SIDEBAR_W: f32 = 60.0;
}

pub fn winter_effects_enabled(ctx: &egui::Context) -> bool {
    ctx.data(|d| d.get_temp::<bool>(egui::Id::new("moon_winter_effects")).unwrap_or(true))
}

pub fn set_winter_effects_enabled(ctx: &egui::Context, enabled: bool) {
    ctx.data_mut(|d| d.insert_temp(egui::Id::new("moon_winter_effects"), enabled));
}

pub const TEXT_PRIMARY: Color32 = Color32::from_rgb(255, 255, 255); // #ffffff
pub const TEXT_SECONDARY: Color32 = Color32::from_rgb(168, 171, 180); // #a8abb4
pub const TEXT_MUTED: Color32 = Color32::from_rgb(118, 122, 132); // #767a84

pub const ACCENT_WHITE: Color32 = Color32::from_rgb(255, 255, 255);
pub const ACCENT_SILVER: Color32 = Color32::from_rgb(220, 224, 232);
pub const ACCENT_GREEN: Color32 = Color32::from_rgb(39, 216, 138); // #27d88a emerald-mint
pub const ACCENT_GREEN_DARK: Color32 = Color32::from_rgb(16, 185, 129); // #10b981
pub const ACCENT_RED: Color32 = Color32::from_rgb(239, 68, 68);
pub const ACCENT_CRIMSON: Color32 = Color32::from_rgb(220, 38, 38);
pub const ACCENT_GOLD: Color32 = Color32::from_rgb(245, 198, 92);
pub const ACCENT_AMBER: Color32 = Color32::from_rgb(245, 178, 72);
pub const ACCENT_BLUE: Color32 = Color32::from_rgb(96, 165, 250);
pub const ACCENT_CYAN: Color32 = Color32::from_rgb(186, 224, 255);

pub const RADIUS_WINDOW: u8 = 12;
pub const RADIUS_CARD: u8 = 12;
pub const RADIUS_BUTTON: u8 = 8;
pub const RADIUS_PILL: u8 = 8;

pub fn font_hero(size: f32) -> egui::FontId {
    egui::FontId::new(size, FontFamily::Name("Display".into()))
}

pub fn font_section(size: f32) -> egui::FontId {
    egui::FontId::new(size, FontFamily::Name("Bold".into()))
}

pub fn smooth_exp(current: f32, target: f32, dt: f32, speed: f32) -> f32 {
    if dt <= 0.0 {
        return current;
    }
    let alpha = 1.0 - (-speed * dt).exp();
    current + (target - current) * alpha
}

pub fn ease_out_cubic(t: f32) -> f32 {
    let c = t.clamp(0.0, 1.0);
    1.0 - (1.0 - c).powi(3)
}

pub fn ease_out_quint(t: f32) -> f32 {
    let c = t.clamp(0.0, 1.0);
    1.0 - (1.0 - c).powi(5)
}

pub fn lerp_color(a: Color32, b: Color32, t: f32) -> Color32 {
    let t = t.clamp(0.0, 1.0);
    Color32::from_rgba_unmultiplied(
        (a.r() as f32 + (b.r() as f32 - a.r() as f32) * t).round() as u8,
        (a.g() as f32 + (b.g() as f32 - a.g() as f32) * t).round() as u8,
        (a.b() as f32 + (b.b() as f32 - a.b() as f32) * t).round() as u8,
        (a.a() as f32 + (b.a() as f32 - a.a() as f32) * t).round() as u8,
    )
}

pub fn apply_moon_theme(ctx: &egui::Context) {
    let mut fonts = FontDefinitions::default();
    fonts.font_data.insert(
        "pjs_medium".to_owned(),
        FontData::from_static(include_bytes!("../../assets/fonts/PlusJakartaSans-Medium.ttf")).into(),
    );
    fonts.font_data.insert(
        "pjs_semibold".to_owned(),
        FontData::from_static(include_bytes!("../../assets/fonts/PlusJakartaSans-SemiBold.ttf"))
            .into(),
    );
    fonts.font_data.insert(
        "pjs_bold".to_owned(),
        FontData::from_static(include_bytes!("../../assets/fonts/PlusJakartaSans-Bold.ttf")).into(),
    );
    fonts.font_data.insert(
        "outfit_semibold".to_owned(),
        FontData::from_static(include_bytes!("../../assets/fonts/Outfit-SemiBold.ttf")).into(),
    );
    fonts.font_data.insert(
        "outfit_bold".to_owned(),
        FontData::from_static(include_bytes!("../../assets/fonts/Outfit-Bold.ttf")).into(),
    );
    fonts.font_data.insert(
        "outfit_extrabold".to_owned(),
        FontData::from_static(include_bytes!("../../assets/fonts/Outfit-ExtraBold.ttf")).into(),
    );
    fonts.font_data.insert(
        "jb_mono".to_owned(),
        FontData::from_static(include_bytes!("../../assets/fonts/JetBrainsMono-Medium.ttf")).into(),
    );

    if let Some(vec) = fonts.families.get_mut(&FontFamily::Proportional) {
        vec.insert(0, "pjs_medium".to_owned());
        vec.insert(1, "pjs_semibold".to_owned());
    }
    if let Some(vec) = fonts.families.get_mut(&FontFamily::Monospace) {
        vec.insert(0, "jb_mono".to_owned());
    }
    fonts.families.insert(
        FontFamily::Name("Medium".into()),
        vec!["pjs_medium".to_owned()],
    );
    fonts.families.insert(
        FontFamily::Name("SemiBold".into()),
        vec!["pjs_medium".to_owned(), "pjs_semibold".to_owned()],
    );
    fonts.families.insert(
        FontFamily::Name("Bold".into()),
        vec!["outfit_semibold".to_owned(), "pjs_medium".to_owned()],
    );
    fonts.families.insert(
        FontFamily::Name("DisplayMed".into()),
        vec!["outfit_semibold".to_owned(), "pjs_medium".to_owned()],
    );
    fonts.families.insert(
        FontFamily::Name("Display".into()),
        vec!["outfit_semibold".to_owned(), "pjs_medium".to_owned()],
    );
    ctx.set_fonts(fonts);

    let mut style = Style::default();
    style.text_styles.insert(
        egui::TextStyle::Small,
        egui::FontId::new(12.0, FontFamily::Name("Medium".into())),
    );
    style.text_styles.insert(
        egui::TextStyle::Body,
        egui::FontId::new(14.0, FontFamily::Name("Medium".into())),
    );
    style.text_styles.insert(
        egui::TextStyle::Button,
        egui::FontId::new(14.0, FontFamily::Name("SemiBold".into())),
    );
    style.text_styles.insert(
        egui::TextStyle::Heading,
        egui::FontId::new(24.0, FontFamily::Name("Bold".into())),
    );
    style.text_styles.insert(
        egui::TextStyle::Monospace,
        egui::FontId::new(12.5, FontFamily::Monospace),
    );
    style.visuals = Visuals::dark();
    style.visuals.dark_mode = true;
    style.visuals.panel_fill = Color32::TRANSPARENT;
    style.visuals.window_fill = BG_CARD;
    style.visuals.window_stroke = Stroke::new(1.0_f32, BORDER_DEFAULT);
    style.visuals.window_corner_radius = CornerRadius::same(RADIUS_CARD);
    style.visuals.extreme_bg_color = BG_INPUT;
    style.visuals.faint_bg_color = BG_CARD;
    style.visuals.widgets.noninteractive.bg_fill = BG_CARD;
    style.visuals.widgets.noninteractive.fg_stroke = Stroke::new(1.0_f32, TEXT_PRIMARY);
    style.visuals.widgets.noninteractive.bg_stroke = Stroke::new(1.0_f32, BORDER_DEFAULT);
    style.visuals.widgets.noninteractive.corner_radius = CornerRadius::same(RADIUS_BUTTON);

    style.visuals.widgets.inactive.bg_fill = BG_CARD_ELEVATED;
    style.visuals.widgets.inactive.fg_stroke = Stroke::new(1.0_f32, TEXT_PRIMARY);
    style.visuals.widgets.inactive.bg_stroke = Stroke::new(1.0_f32, BORDER_DEFAULT);
    style.visuals.widgets.inactive.corner_radius = CornerRadius::same(RADIUS_BUTTON);

    style.visuals.widgets.hovered.bg_fill = BG_HOVER;
    style.visuals.widgets.hovered.fg_stroke = Stroke::new(1.0_f32, ACCENT_WHITE);
    style.visuals.widgets.hovered.bg_stroke = Stroke::new(1.0_f32, BORDER_HOVER);
    style.visuals.widgets.hovered.corner_radius = CornerRadius::same(RADIUS_BUTTON);

    style.visuals.widgets.active.bg_fill = BG_SELECTED;
    style.visuals.widgets.active.fg_stroke = Stroke::new(1.0_f32, ACCENT_WHITE);
    style.visuals.widgets.active.bg_stroke = Stroke::new(1.0_f32, BORDER_SELECTED);
    style.visuals.widgets.active.corner_radius = CornerRadius::same(RADIUS_BUTTON);

    style.visuals.selection.bg_fill = Color32::from_rgba_unmultiplied(245, 246, 248, 32);
    style.visuals.selection.stroke = Stroke::new(1.0_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 65));
    style.spacing.item_spacing = egui::vec2(8.0, 8.0);
    style.spacing.button_padding = egui::vec2(14.0, 8.0);
    style.animation_time = 0.14;

    // Custom sleek floating pill scrollbar
    let mut scroll = egui::style::ScrollStyle::floating();
    scroll.floating = true;
    scroll.bar_width = 6.0;
    scroll.floating_width = 3.5;
    scroll.floating_allocated_width = 0.0;
    scroll.handle_min_length = 28.0;
    scroll.bar_inner_margin = 4.0;
    scroll.bar_outer_margin = 2.0;
    scroll.dormant_background_opacity = 0.0;
    scroll.active_background_opacity = 0.0;
    scroll.interact_background_opacity = 0.0;
    scroll.dormant_handle_opacity = 0.28;
    scroll.active_handle_opacity = 0.58;
    scroll.interact_handle_opacity = 0.90;
    style.spacing.scroll = scroll;
    style.visuals.widgets.inactive.weak_bg_fill = Color32::from_rgba_unmultiplied(255, 255, 255, 48);
    ctx.set_style(style);
    ctx.tessellation_options_mut(|opts| {
        opts.feathering = true;
        opts.feathering_size_in_pixels = 1.0;
        opts.bezier_tolerance = 0.05;
        opts.round_rects_to_pixels = true;
        opts.round_text_to_pixels = true;
    });
}
