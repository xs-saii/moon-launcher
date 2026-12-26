pub mod accounts_studio;
pub mod discord;
pub mod textures;
pub mod theme;

pub mod widgets {
    use egui::{
        Align, Color32, CornerRadius, FontId, Frame, Id, Margin, Pos2, Rect, Response, RichText,
        Sense, Stroke, StrokeKind, Ui, Vec2,
    };

    use super::textures::TextureCache;
    use super::theme::{
        lerp_color, smooth_exp, ACCENT_BLUE, ACCENT_CRIMSON,
        ACCENT_GREEN, ACCENT_RED, ACCENT_WHITE, BG_CARD, BG_CARD_ELEVATED, BG_DEEP, BG_HOVER,
        BG_INPUT, BG_SELECTED, BG_SIDEBAR, BG_WINDOW, BORDER_DEFAULT, BORDER_HOVER, BORDER_SELECTED,
        RADIUS_BUTTON, RADIUS_CARD, TEXT_MUTED, TEXT_PRIMARY, TEXT_SECONDARY,
    };

    #[derive(Debug, Clone, Copy, PartialEq, Eq)]
    pub enum ToastKind {
        Info,
        Success,
        Warning,
        Error,
    }

    #[derive(Debug, Clone)]
    pub struct Toast {
        pub id: u64,
        pub message: String,
        pub kind: ToastKind,
        pub created_at: f64,
        pub duration: f64,
    }

    /// Liquid Glass bevel inspired by rust-glass: directional specular top rim,
    /// subtle cool right-edge refraction glint, and soft outer grounding shadow.
    pub fn draw_liquid_glass_bevel(
        painter: &egui::Painter,
        rect: Rect,
        radius: u8,
        hover_t: f32,
    ) {
        // Crisp rounded glass rim (no top specular/cyan bar)
        let rim = lerp_color(
            Color32::from_rgba_unmultiplied(255, 255, 255, 22),
            Color32::from_rgba_unmultiplied(255, 255, 255, 62),
            hover_t,
        );
        painter.rect_stroke(
            rect,
            CornerRadius::same(radius),
            Stroke::new(1.25_f32, rim),
            StrokeKind::Inside,
        );
    }

    pub fn moon_card(
        ui: &mut Ui,
        id_salt: impl std::hash::Hash,
        add_contents: impl FnOnce(&mut Ui),
    ) -> Response {
        let mut frame = Frame::new()
            .fill(Color32::from_rgba_unmultiplied(18, 19, 25, 238))
            .stroke(Stroke::NONE)
            .corner_radius(CornerRadius::same(RADIUS_CARD))
            .shadow(egui::Shadow {
                offset: [0, 6],
                blur: 18,
                spread: 0,
                color: Color32::from_rgba_unmultiplied(0, 0, 0, 120),
            })
            .inner_margin(Margin::same(16))
            .begin(ui);
        add_contents(&mut frame.content_ui);
        let resp = frame.end(ui);
        let t = super::theme::ease_out_quint(
            ui.ctx()
                .animate_bool_with_time(Id::new(id_salt).with("card_hover"), resp.hovered(), 0.16),
        );
        draw_liquid_glass_bevel(ui.painter(), resp.rect, RADIUS_CARD, t);
        resp
    }

    pub fn moon_primary_button(ui: &mut Ui, label: &str, min_size: Vec2) -> Response {
        let (rect, resp) = ui.allocate_exact_size(min_size, Sense::click());
        if ui.is_rect_visible(rect) {
            let hover_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("h"), resp.hovered(), 0.14);
            let press_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("p"), resp.is_pointer_button_down_on(), 0.08);
            let draw_rect = rect
                .translate(Vec2::new(0.0, -1.0 * hover_t + 1.0 * press_t))
                .scale_from_center(1.0 - press_t * 0.016);
            let bg = lerp_color(Color32::from_rgb(244, 244, 246), Color32::WHITE, hover_t);
            ui.painter().rect_filled(
                draw_rect.translate(Vec2::new(0.0, 1.0)),
                CornerRadius::same(RADIUS_BUTTON),
                Color32::from_rgba_unmultiplied(0, 0, 0, (24.0 + hover_t * 18.0) as u8),
            );
            ui.painter()
                .rect_filled(draw_rect, CornerRadius::same(RADIUS_BUTTON), bg);
            ui.painter().text(
                draw_rect.center(),
                egui::Align2::CENTER_CENTER,
                label,
                FontId::new(13.5, egui::FontFamily::Name("Bold".into())),
                Color32::from_rgb(10, 10, 12),
            );
        }
        resp.on_hover_cursor(egui::CursorIcon::PointingHand)
    }

    pub fn moon_launch_button(
        ui: &mut Ui,
        label: &str,
        is_running: bool,
        min_size: Vec2,
    ) -> Response {
        let (rect, resp) = ui.allocate_exact_size(min_size, Sense::click());
        if ui.is_rect_visible(rect) {
            let t = ui.input(|i| i.time) as f32;
            let hover_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("h"), resp.hovered(), 0.14);
            let press_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("p"), resp.is_pointer_button_down_on(), 0.08);
            let draw_rect = rect
                .translate(Vec2::new(0.0, -2.0 * hover_t + 1.2 * press_t))
                .scale_from_center(1.0 - press_t * 0.022);
            let base = if is_running { BG_CARD_ELEVATED } else { Color32::from_rgb(242, 242, 242) };
            let hov = if is_running { BG_HOVER } else { Color32::WHITE };
            let bg = lerp_color(base, hov, hover_t);
            let fg = if is_running { TEXT_PRIMARY } else { Color32::BLACK };
            let shadow_alpha = if is_running {
                (hover_t * 28.0) as u8
            } else {
                (22.0 + hover_t * 16.0) as u8
            };
            ui.painter().rect_filled(
                draw_rect.translate(Vec2::new(0.0, 1.0)),
                CornerRadius::same(RADIUS_BUTTON),
                Color32::from_rgba_unmultiplied(0, 0, 0, shadow_alpha.saturating_add(24)),
            );
            ui.painter()
                .rect_filled(draw_rect, CornerRadius::same(RADIUS_BUTTON), bg);

            // Animated satin shimmer sweep strictly inset from rounded corners (never bleeds outside)
            if !is_running {
                let cycle = (t * 0.42) % 1.0;
                let corner_pad = RADIUS_BUTTON as f32 + 2.0;
                let inner_clip = Rect::from_min_max(
                    Pos2::new(draw_rect.left() + corner_pad, draw_rect.top()),
                    Pos2::new(draw_rect.right() - corner_pad, draw_rect.bottom()),
                );
                if cycle < 0.45 && inner_clip.width() > 8.0 {
                    let sweep = (cycle / 0.45) * 1.4 - 0.2;
                    let sx = inner_clip.left() + inner_clip.width() * sweep;
                    let sw = 28.0_f32.min(inner_clip.width() * 0.45);
                    let edge_fade = (sweep.min(1.0 - sweep) * 4.5).clamp(0.0, 1.0);
                    let p_clip = ui.painter_at(inner_clip);
                    let mut m = egui::Mesh::default();
                    let a_mid = (edge_fade * (46.0 + hover_t * 36.0)) as u8;
                    let c0 = Color32::from_rgba_unmultiplied(255, 255, 255, 0);
                    let c1 = Color32::from_rgba_unmultiplied(255, 255, 255, a_mid);
                    let skew = 14.0_f32;
                    let v = 0u32;
                    m.colored_vertex(Pos2::new(sx - sw, inner_clip.top()), c0);
                    m.colored_vertex(Pos2::new(sx, inner_clip.top()), c1);
                    m.colored_vertex(Pos2::new(sx + sw, inner_clip.top()), c0);
                    m.colored_vertex(Pos2::new(sx - sw - skew, inner_clip.bottom()), c0);
                    m.colored_vertex(Pos2::new(sx - skew, inner_clip.bottom()), c1);
                    m.colored_vertex(Pos2::new(sx + sw - skew, inner_clip.bottom()), c0);
                    m.add_triangle(v, v + 1, v + 4);
                    m.add_triangle(v, v + 4, v + 3);
                    m.add_triangle(v + 1, v + 2, v + 5);
                    m.add_triangle(v + 1, v + 5, v + 4);
                    p_clip.add(egui::Shape::mesh(m));
                }
            }

            if is_running {
                ui.painter().rect_stroke(
                    draw_rect,
                    CornerRadius::same(RADIUS_BUTTON),
                    Stroke::new(1.0_f32, BORDER_SELECTED),
                    StrokeKind::Inside,
                );
            }
            let cx = draw_rect.center().x - (label.len() as f32 * 3.6 + 10.0).min(draw_rect.width() * 0.36);
            let cy = draw_rect.center().y;
            if is_running {
                ui.painter().rect_filled(
                    Rect::from_center_size(Pos2::new(cx + 2.0, cy), Vec2::splat(9.0)),
                    CornerRadius::same(2),
                    ACCENT_RED,
                );
            } else {
                draw_play_icon(ui.painter(), Pos2::new(cx + 2.0, cy), 12.0, fg);
            }
            ui.painter().text(
                Pos2::new(draw_rect.center().x + 9.0, cy),
                egui::Align2::CENTER_CENTER,
                label,
                FontId::new(15.0, egui::FontFamily::Name("Bold".into())),
                fg,
            );
        }
        resp.on_hover_cursor(egui::CursorIcon::PointingHand)
    }

    pub fn moon_colored_button(
        ui: &mut Ui,
        label: &str,
        base_color: Color32,
        text_color: Color32,
        min_size: Vec2,
        font_size: f32,
    ) -> Response {
        let (rect, resp) = ui.allocate_exact_size(min_size, Sense::click());
        if ui.is_rect_visible(rect) {
            let hover_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("h"), resp.hovered(), 0.14);
            let press_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("p"), resp.is_pointer_button_down_on(), 0.08);
            let draw_rect = rect
                .translate(Vec2::new(0.0, -1.0 * hover_t + 0.8 * press_t))
                .scale_from_center(1.0 - press_t * 0.016);
            let bright = Color32::from_rgb(
                base_color.r().saturating_add(18),
                base_color.g().saturating_add(18),
                base_color.b().saturating_add(18),
            );
            let bg = lerp_color(base_color, bright, hover_t);
            ui.painter()
                .rect_filled(draw_rect, CornerRadius::same(RADIUS_BUTTON), bg);
            let luminance = base_color.r() as u16 + base_color.g() as u16 + base_color.b() as u16;
            if luminance < 220 {
                ui.painter().rect_stroke(
                    draw_rect,
                    CornerRadius::same(RADIUS_BUTTON),
                    Stroke::new(1.75_f32, lerp_color(BORDER_HOVER, BORDER_SELECTED, hover_t)),
                    StrokeKind::Inside,
                );
            }
            ui.painter().text(
                draw_rect.center(),
                egui::Align2::CENTER_CENTER,
                label,
                FontId::new(font_size, egui::FontFamily::Name("Bold".into())),
                text_color,
            );
        }
        resp.on_hover_cursor(egui::CursorIcon::PointingHand)
    }

    pub fn moon_secondary_button(ui: &mut Ui, label: &str, min_size: Vec2) -> Response {
        let (rect, resp) = ui.allocate_exact_size(min_size, Sense::click());
        if ui.is_rect_visible(rect) {
            let hover_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("h"), resp.hovered(), 0.14);
            let press_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("p"), resp.is_pointer_button_down_on(), 0.08);
            let draw_rect = rect
                .translate(Vec2::new(0.0, -1.0 * hover_t + 0.8 * press_t))
                .scale_from_center(1.0 - press_t * 0.014);
            let bg = lerp_color(Color32::from_rgba_unmultiplied(20, 22, 28, 225), Color32::from_rgba_unmultiplied(32, 35, 44, 240), hover_t);
            let border = Color32::from_rgba_unmultiplied(255, 255, 255, (28.0 + hover_t * 36.0) as u8);
            ui.painter()
                .rect_filled(draw_rect, CornerRadius::same(RADIUS_BUTTON), bg);
            ui.painter().rect_stroke(
                draw_rect,
                CornerRadius::same(RADIUS_BUTTON),
                Stroke::new(1.0_f32, border),
                StrokeKind::Inside,
            );
            ui.painter().text(
                draw_rect.center(),
                egui::Align2::CENTER_CENTER,
                label,
                FontId::new(13.0, egui::FontFamily::Name("SemiBold".into())),
                TEXT_PRIMARY,
            );
        }
        resp.on_hover_cursor(egui::CursorIcon::PointingHand)
    }

    pub fn moon_text_input(
        ui: &mut Ui,
        text: &mut String,
        hint: &str,
        width: f32,
        height: f32,
    ) -> Response {
        let pad_v = ((height - 18.0) * 0.5).max(5.0).round() as i8;
        let frame_resp = Frame::new()
            .fill(BG_INPUT)
            .stroke(Stroke::new(1.75_f32, BORDER_HOVER))
            .corner_radius(CornerRadius::same(RADIUS_BUTTON))
            .inner_margin(Margin::symmetric(12, pad_v))
            .show(ui, |ui| {
                ui.add(
                    egui::TextEdit::singleline(text)
                        .frame(false)
                        .hint_text(hint)
                        .font(FontId::new(13.0, egui::FontFamily::Name("Medium".into())))
                        .desired_width((width - 24.0).max(60.0)),
                )
            });
        frame_resp.inner
    }

    pub fn moon_icon_button(ui: &mut Ui, _fallback_glyph: &str, min_size: Vec2) -> Response {
        let (rect, resp) = ui.allocate_exact_size(min_size, Sense::click());
        if ui.is_rect_visible(rect) {
            let hover_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("h"), resp.hovered(), 0.14);
            let press_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("p"), resp.is_pointer_button_down_on(), 0.08);
            let draw_rect = rect
                .translate(Vec2::new(0.0, -1.0 * hover_t + 0.8 * press_t))
                .scale_from_center(1.0 - press_t * 0.015);
            let bg = lerp_color(BG_CARD_ELEVATED, BG_HOVER, hover_t);
            let border = lerp_color(BORDER_DEFAULT, BORDER_HOVER, hover_t);
            ui.painter()
                .rect_filled(draw_rect, CornerRadius::same(RADIUS_BUTTON), bg);
            ui.painter().rect_stroke(
                draw_rect,
                CornerRadius::same(RADIUS_BUTTON),
                Stroke::new(1.0_f32, border),
                StrokeKind::Inside,
            );
            let tint = lerp_color(TEXT_SECONDARY, TEXT_PRIMARY, hover_t);
            let sz = (min_size.y * 0.44).clamp(14.0, 19.0);
            draw_gear_icon(ui.painter(), draw_rect.center(), sz, tint);
        }
        resp.on_hover_cursor(egui::CursorIcon::PointingHand)
    }

    pub fn moon_dropdown(
        ui: &mut Ui,
        id_salt: impl std::hash::Hash,
        selected_label: &str,
        width: f32,
        height: f32,
        items: &[(String, String)],
    ) -> Option<String> {
        moon_dropdown_searchable(ui, id_salt, selected_label, width, height, items, false, "")
    }

    pub fn moon_dropdown_searchable(
        ui: &mut Ui,
        id_salt: impl std::hash::Hash,
        selected_label: &str,
        width: f32,
        height: f32,
        items: &[(String, String)],
        searchable: bool,
        search_hint: &str,
    ) -> Option<String> {
        let dd_id = ui.id().with("mdd").with(id_salt);
        let state_key = Id::new("moon_open_dropdown");
        let open_id: Option<Id> = ui.ctx().data_mut(|d| d.get_temp(state_key));
        let is_open = open_id == Some(dd_id);

        let (rect, resp) = ui.allocate_exact_size(Vec2::new(width, height), Sense::click());
        if resp.clicked() {
            ui.ctx().data_mut(|d| {
                if is_open {
                    d.remove::<Id>(state_key);
                } else {
                    d.insert_temp(state_key, dd_id);
                }
            });
        }
        if ui.is_rect_visible(rect) {
            let hover_t = ui
                .ctx()
                .animate_bool_with_time(dd_id.with("h"), resp.hovered() || is_open, 0.13);
            let bg = lerp_color(BG_CARD_ELEVATED, BG_HOVER, hover_t);
            let border = if is_open {
                BORDER_SELECTED
            } else {
                lerp_color(BORDER_DEFAULT, BORDER_HOVER, hover_t)
            };
            ui.painter()
                .rect_filled(rect, CornerRadius::same(RADIUS_BUTTON), bg);
            ui.painter().rect_stroke(
                rect,
                CornerRadius::same(RADIUS_BUTTON),
                Stroke::new(1.0_f32, border),
                StrokeKind::Inside,
            );
            let text_clip = Rect::from_min_max(
                Pos2::new(rect.left() + 12.0, rect.top()),
                Pos2::new(rect.right() - 28.0, rect.bottom()),
            );
            ui.painter().with_clip_rect(text_clip).text(
                Pos2::new(rect.left() + 12.0, rect.center().y),
                egui::Align2::LEFT_CENTER,
                selected_label,
                FontId::new(12.5, egui::FontFamily::Name("Medium".into())),
                TEXT_PRIMARY,
            );
            // Crisp custom painted chevron (no system font glyph issues)
            let chev_c = Pos2::new(rect.right() - 15.0, rect.center().y);
            let chev_col = lerp_color(TEXT_SECONDARY, TEXT_PRIMARY, hover_t);
            let dir = if is_open { -1.0_f32 } else { 1.0_f32 };
            let pts = vec![
                chev_c + Vec2::new(-3.8, -1.8 * dir),
                chev_c + Vec2::new(0.0, 2.0 * dir),
                chev_c + Vec2::new(3.8, -1.8 * dir),
            ];
            ui.painter().add(egui::Shape::line(pts, Stroke::new(1.4_f32, chev_col)));
        }
        let resp = resp.on_hover_cursor(egui::CursorIcon::PointingHand);

        let open_t = ui.ctx().animate_bool_with_time(dd_id.with("pop"), is_open, 0.18);
        let pop_ease = super::theme::ease_out_quint(open_t);
        if (is_open && open_t < 0.999) || (!is_open && open_t > 0.001) {
            ui.ctx().request_repaint();
        }
        let mut chosen: Option<String> = None;
        if is_open || open_t > 0.02 {
            let screen = ui.ctx().screen_rect();
            let row_font = FontId::new(12.5, egui::FontFamily::Name("SemiBold".into()));
            let max_lbl_w = ui.fonts(|f| {
                items
                    .iter()
                    .map(|(_, lbl)| f.layout_no_wrap(lbl.clone(), row_font.clone(), TEXT_PRIMARY).size().x)
                    .fold(0.0_f32, f32::max)
            });
            let min_pop_w = width.max(204.0);
            let max_pop_w = (screen.width() - 28.0).max(min_pop_w);
            let pop_w = (max_lbl_w + 52.0).clamp(min_pop_w, max_pop_w);
            let pop_x = rect.left().min(screen.right() - pop_w - 12.0).max(12.0);
            let approx_h = (items.len().min(7) as f32 * 32.0 + if searchable { 44.0 } else { 12.0 }).clamp(56.0, 286.0);
            let space_below = (screen.bottom() - rect.bottom() - 14.0).max(0.0);
            let pop_y = if space_below >= 110.0 || rect.top() < space_below {
                rect.bottom() + 6.0
            } else {
                (rect.top() - approx_h - 6.0).max(8.0)
            };

            let area_resp = egui::Area::new(dd_id.with("area"))
                .order(egui::Order::Tooltip)
                .fixed_pos(Pos2::new(pop_x, pop_y - (1.0 - pop_ease) * 8.0))
                .show(ui.ctx(), |ui| {
                    Frame::new()
                        .fill(Color32::from_rgba_unmultiplied(
                            18,
                            20,
                            26,
                            (open_t * 228.0) as u8,
                        ))
                        .stroke(Stroke::new(
                            1.0_f32,
                            Color32::from_rgba_unmultiplied(255, 255, 255, (open_t * 48.0) as u8),
                        ))
                        .shadow(egui::Shadow {
                            offset: [0, 12],
                            blur: 28,
                            spread: 0,
                            color: Color32::from_rgba_unmultiplied(0, 0, 0, (open_t * 175.0) as u8),
                        })
                        .corner_radius(CornerRadius::same(10))
                        .inner_margin(Margin::same(6))
                        .show(ui, |ui| {
                            ui.set_width(pop_w - 12.0);
                            let mut filter = String::new();
                            if searchable {
                                let q_id = dd_id.with("search_q");
                                filter = ui.ctx().data_mut(|d| d.get_temp::<String>(q_id).unwrap_or_default());
                                Frame::new()
                                    .fill(BG_INPUT)
                                    .stroke(Stroke::new(1.0_f32, BORDER_DEFAULT))
                                    .corner_radius(CornerRadius::same(6))
                                    .inner_margin(Margin::symmetric(8, 4))
                                    .show(ui, |ui| {
                                        ui.add(
                                            egui::TextEdit::singleline(&mut filter)
                                                .frame(false)
                                                .hint_text(search_hint)
                                                .desired_width(pop_w - 34.0),
                                        );
                                    });
                                ui.ctx().data_mut(|d| d.insert_temp(q_id, filter.clone()));
                                ui.add_space(4.0);
                            }
                            let fl = filter.trim().to_lowercase();
                            egui::ScrollArea::vertical()
                                .id_salt(dd_id.with("scroll"))
                                .max_height(228.0)
                                .show(ui, |ui| {
                                    ui.set_width(ui.available_width());
                                    for (val, lbl) in items {
                                        if !fl.is_empty() && !lbl.to_lowercase().contains(&fl) && !val.to_lowercase().contains(&fl) {
                                            continue;
                                        }
                                        let is_sel = lbl == selected_label || val == selected_label;
                                        let (row_r, row_resp) = ui.allocate_exact_size(
                                            Vec2::new(ui.available_width(), 30.0),
                                            Sense::click(),
                                        );
                                        let row_hov = ui.ctx().animate_bool_with_time(
                                            dd_id.with("row").with(val),
                                            row_resp.hovered(),
                                            0.11,
                                        );
                                        let row_bg = if is_sel {
                                            BG_SELECTED
                                        } else if row_hov > 0.01 {
                                            Color32::from_rgba_unmultiplied(
                                                BG_HOVER.r(),
                                                BG_HOVER.g(),
                                                BG_HOVER.b(),
                                                (row_hov * 230.0) as u8,
                                            )
                                        } else {
                                            Color32::TRANSPARENT
                                        };
                                        if row_bg.a() > 0 {
                                            ui.painter().rect_filled(row_r, CornerRadius::same(6), row_bg);
                                        }
                                        let txt_col = if is_sel || row_resp.hovered() {
                                            TEXT_PRIMARY
                                        } else {
                                            TEXT_SECONDARY
                                        };
                                        let clip_r = Rect::from_min_max(
                                            Pos2::new(row_r.left() + 8.0, row_r.top()),
                                            Pos2::new(row_r.right() - 24.0, row_r.bottom()),
                                        );
                                        ui.painter().with_clip_rect(clip_r).text(
                                            Pos2::new(row_r.left() + 10.0, row_r.center().y),
                                            egui::Align2::LEFT_CENTER,
                                            lbl,
                                            FontId::new(12.5, egui::FontFamily::Name(if is_sel { "SemiBold" } else { "Medium" }.into())),
                                            txt_col,
                                        );
                                        if is_sel {
                                            ui.painter().circle_filled(
                                                Pos2::new(row_r.right() - 12.0, row_r.center().y),
                                                3.0,
                                                ACCENT_WHITE,
                                            );
                                        }
                                        if row_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                            chosen = Some(val.clone());
                                            ui.ctx().data_mut(|d| d.remove::<Id>(state_key));
                                        }
                                    }
                                });
                        });
                });

            if is_open {
                let clicked_outside = ui.input(|i| i.pointer.any_pressed())
                    && !resp.hovered()
                    && !ui.input(|i| i.pointer.latest_pos().map_or(false, |p| area_resp.response.rect.contains(p)));
                let esc = ui.input(|i| i.key_pressed(egui::Key::Escape));
                if clicked_outside || esc {
                    ui.ctx().data_mut(|d| d.remove::<Id>(state_key));
                }
            }
        }
        chosen
    }

    pub fn moon_danger_button(ui: &mut Ui, label: &str, min_size: Vec2) -> Response {
        let (rect, resp) = ui.allocate_exact_size(min_size, Sense::click());
        if ui.is_rect_visible(rect) {
            let hover_t = ui.ctx().animate_bool_responsive(resp.id.with("h"), resp.hovered());
            let press_t = ui.ctx().animate_bool_with_time(resp.id.with("p"), resp.is_pointer_button_down_on(), 0.08);
            let draw_rect = rect.scale_from_center(1.0 - press_t * 0.014);
            let bg = super::theme::lerp_color(
                Color32::from_rgb(22, 22, 27),
                Color32::from_rgb(44, 20, 24),
                hover_t,
            );
            let border = super::theme::lerp_color(
                BORDER_DEFAULT,
                Color32::from_rgba_unmultiplied(244, 96, 108, 150),
                0.35 + hover_t * 0.65,
            );
            ui.painter()
                .rect_filled(draw_rect, CornerRadius::same(RADIUS_BUTTON), bg);
            ui.painter().rect_stroke(
                draw_rect,
                CornerRadius::same(RADIUS_BUTTON),
                Stroke::new(1.5_f32, border),
                StrokeKind::Inside,
            );
            ui.painter().text(
                draw_rect.center(),
                egui::Align2::CENTER_CENTER,
                label,
                FontId::new(13.0, egui::FontFamily::Name("SemiBold".into())),
                Color32::from_rgb(255, 104, 118),
            );
        }
        resp.on_hover_cursor(egui::CursorIcon::PointingHand)
    }

    pub fn moon_toggle(ui: &mut Ui, checked: &mut bool) -> Response {
        let desired_size = Vec2::new(42.0, 22.0);
        let (rect, mut resp) = ui.allocate_exact_size(desired_size, Sense::click());
        if resp.clicked() {
            *checked = !*checked;
            resp.mark_changed();
        }
        if ui.is_rect_visible(rect) {
            let t = ui.ctx().animate_bool_responsive(resp.id, *checked);
            let bg = super::theme::lerp_color(BG_INPUT, ACCENT_WHITE, t);
            let radius = rect.height() * 0.5;
            ui.painter()
                .rect_filled(rect, CornerRadius::same(radius as u8), bg);
            let knob_x = egui::lerp((rect.left() + radius)..=(rect.right() - radius), t);
            let knob_color = super::theme::lerp_color(TEXT_SECONDARY, BG_DEEP, t);
            ui.painter()
                .circle_filled(Pos2::new(knob_x, rect.center().y), radius - 3.5, knob_color);
        }
        resp.on_hover_cursor(egui::CursorIcon::PointingHand)
    }

    pub fn moon_badge(ui: &mut Ui, text: &str, dot_color: Color32) {
        let bg = Color32::from_rgb(24, 24, 30);
        let border = Color32::from_rgba_unmultiplied(255, 255, 255, 36);
        ui.horizontal(|ui| {
            Frame::new()
                .fill(bg)
                .stroke(Stroke::new(1.5_f32, border))
                .corner_radius(CornerRadius::same(7))
                .inner_margin(Margin::symmetric(8, 3))
                .show(ui, |ui| {
                    ui.horizontal(|ui| {
                        ui.spacing_mut().item_spacing.x = 5.0;
                        let (dr, _) = ui.allocate_exact_size(Vec2::splat(6.0), Sense::hover());
                        ui.painter().circle_filled(dr.center(), 2.8, dot_color);
                        ui.label(RichText::new(text).size(11.0).color(TEXT_PRIMARY).strong());
                    });
                });
        });
    }

    pub fn draw_microsoft_logo(painter: &egui::Painter, center: Pos2, size: f32) {
        let gap = (size * 0.10).max(1.0);
        let sq = (size - gap) * 0.5;
        let top_left = center - Vec2::splat(size * 0.5);
        painter.rect_filled(
            Rect::from_min_size(top_left, Vec2::splat(sq)),
            CornerRadius::same(1),
            Color32::from_rgb(242, 80, 34),
        );
        painter.rect_filled(
            Rect::from_min_size(top_left + Vec2::new(sq + gap, 0.0), Vec2::splat(sq)),
            CornerRadius::same(1),
            Color32::from_rgb(127, 186, 0),
        );
        painter.rect_filled(
            Rect::from_min_size(top_left + Vec2::new(0.0, sq + gap), Vec2::splat(sq)),
            CornerRadius::same(1),
            Color32::from_rgb(0, 164, 239),
        );
        painter.rect_filled(
            Rect::from_min_size(top_left + Vec2::new(sq + gap, sq + gap), Vec2::splat(sq)),
            CornerRadius::same(1),
            Color32::from_rgb(255, 185, 0),
        );
    }

    pub fn moon_progress_bar(ui: &mut Ui, fraction: f32, height: f32, color: Color32) {
        let desired_size = Vec2::new(ui.available_width(), height);
        let (rect, _) = ui.allocate_exact_size(desired_size, Sense::hover());
        if ui.is_rect_visible(rect) {
            let clamped = fraction.clamp(0.0, 1.0);
            let anim_id = ui.id().with("prog_bar");
            let prev: f32 = ui.ctx().data_mut(|d| d.get_temp(anim_id).unwrap_or(clamped));
            let dt = ui.ctx().input(|i| i.unstable_dt).min(0.05);
            let cur = smooth_exp(prev, clamped, dt, 12.0);
            if (cur - clamped).abs() > 0.002 {
                ui.ctx().request_repaint();
            }
            ui.ctx().data_mut(|d| d.insert_temp(anim_id, cur));

            let r = CornerRadius::same((height * 0.5) as u8);
            ui.painter().rect_filled(rect, r, BG_INPUT);
            if cur > 0.005 {
                let fill_rect = Rect::from_min_size(rect.min, Vec2::new(rect.width() * cur, height));
                ui.painter().rect_filled(fill_rect, r, color);
            }
        }
    }

    pub fn moon_modal(
        ctx: &egui::Context,
        id_str: &str,
        max_width: f32,
        title: &str,
        open: &mut bool,
        add_contents: impl FnOnce(&mut Ui, &mut bool),
    ) {
        if !*open {
            return;
        }
        let screen = ctx.screen_rect();
        let open_t = ctx.animate_bool_with_time(Id::new(id_str).with("modal_anim"), *open, 0.26);
        let ease_t = super::theme::ease_out_quint(open_t);
        if open_t < 0.999 {
            ctx.request_repaint();
        }

        egui::Area::new(Id::new(id_str).with("backdrop"))
            .order(egui::Order::Middle)
            .fixed_pos(screen.min)
            .show(ctx, |ui| {
                let (_, resp) = ui.allocate_exact_size(screen.size(), Sense::click());
                ui.painter().rect_filled(
                    screen,
                    CornerRadius::ZERO,
                    Color32::from_rgba_unmultiplied(0, 0, 0, (226.0 * ease_t) as u8),
                );
                if resp.clicked() {
                    *open = false;
                }
            });

        let modal_w = max_width.min(screen.width() - 48.0);
        let slide_y = (1.0 - ease_t) * 20.0;
        egui::Window::new(id_str)
            .title_bar(false)
            .resizable(false)
            .collapsible(false)
            .anchor(egui::Align2::CENTER_CENTER, Vec2::new(0.0, slide_y))
            .min_width(modal_w)
            .max_width(modal_w)
            .max_height(screen.height() - 48.0)
            .order(egui::Order::Foreground)
            .frame(
                Frame::new()
                    .fill(Color32::from_rgba_unmultiplied(12, 13, 18, 240))
                    .stroke(Stroke::new(1.25_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 34)))
                    .shadow(egui::Shadow {
                        offset: [0, 20],
                        blur: 48,
                        spread: 0,
                        color: Color32::from_rgba_unmultiplied(0, 0, 0, 230),
                    })
                    .corner_radius(CornerRadius::same(16))
                    .inner_margin(Margin::same(24)),
            )
            .show(ctx, |ui| {
                ui.horizontal(|ui| {
                    ui.label(
                        RichText::new(title.to_uppercase())
                            .font(super::theme::font_section(19.0))
                            .strong()
                            .color(TEXT_PRIMARY),
                    );
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        if moon_win_btn(ui, 2).clicked() {
                            *open = false;
                        }
                    });
                });
                ui.add_space(10.0);
                let sep_r = ui.available_rect_before_wrap();
                let sep_y = sep_r.top();
                ui.painter().line_segment(
                    [egui::pos2(sep_r.left(), sep_y), egui::pos2(sep_r.right(), sep_y)],
                    Stroke::new(1.0_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 20)),
                );
                ui.painter().line_segment(
                    [egui::pos2(sep_r.left(), sep_y), egui::pos2(sep_r.left() + 64.0, sep_y)],
                    Stroke::new(2.0_f32, Color32::from_rgba_unmultiplied(39, 216, 138, 190)),
                );
                ui.add_space(14.0);
                add_contents(ui, open);
            });
    }

    pub fn draw_toasts(ctx: &egui::Context, toasts: &mut Vec<Toast>) {
        let now = ctx.input(|i| i.time);
        toasts.retain(|t| now - t.created_at < t.duration);
        if toasts.is_empty() {
            return;
        }
        ctx.request_repaint();

        let visible_start = toasts.len().saturating_sub(2);
        egui::Area::new(Id::new("moon_toasts_overlay"))
            .order(egui::Order::Tooltip)
            .anchor(egui::Align2::RIGHT_BOTTOM, Vec2::new(-18.0, -18.0))
            .show(ctx, |ui| {
                ui.with_layout(egui::Layout::bottom_up(Align::Max), |ui| {
                    ui.spacing_mut().item_spacing.y = 6.0;
                    for toast in toasts[visible_start..].iter().rev() {
                        let age = now - toast.created_at;
                        let enter = (age / 0.18).clamp(0.0, 1.0) as f32;
                        let leave = ((toast.duration - age) / 0.22).clamp(0.0, 1.0) as f32;
                        let vis = enter.min(leave);
                        let alpha = (vis * 255.0) as u8;

                        let (accent, border_col) = match toast.kind {
                            ToastKind::Success => (
                                Color32::from_rgba_unmultiplied(245, 246, 248, alpha),
                                Color32::from_rgba_unmultiplied(255, 255, 255, (vis * 58.0) as u8),
                            ),
                            ToastKind::Warning => (
                                Color32::from_rgba_unmultiplied(245, 198, 92, alpha),
                                Color32::from_rgba_unmultiplied(245, 198, 92, (vis * 85.0) as u8),
                            ),
                            ToastKind::Error => (
                                Color32::from_rgba_unmultiplied(248, 113, 113, alpha),
                                Color32::from_rgba_unmultiplied(248, 113, 113, (vis * 95.0) as u8),
                            ),
                            ToastKind::Info => (
                                Color32::from_rgba_unmultiplied(186, 194, 208, alpha),
                                Color32::from_rgba_unmultiplied(255, 255, 255, (vis * 42.0) as u8),
                            ),
                        };

                        Frame::new()
                            .fill(Color32::from_rgba_unmultiplied(14, 15, 20, (vis * 246.0) as u8))
                            .stroke(Stroke::new(1.5_f32, border_col))
                            .shadow(egui::Shadow {
                                offset: [0, 8],
                                blur: 20,
                                spread: 0,
                                color: Color32::from_rgba_unmultiplied(0, 0, 0, (vis * 185.0) as u8),
                            })
                            .corner_radius(CornerRadius::same(10))
                            .inner_margin(Margin::symmetric(13, 8))
                            .show(ui, |ui| {
                                ui.horizontal(|ui| {
                                    ui.spacing_mut().item_spacing.x = 8.0;
                                    let (ir, _) = ui.allocate_exact_size(Vec2::splat(14.0), Sense::hover());
                                    let c = ir.center();
                                    match toast.kind {
                                        ToastKind::Success => {
                                            ui.painter().circle_stroke(c, 6.2, Stroke::new(1.4_f32, accent));
                                            ui.painter().add(egui::Shape::line(
                                                vec![
                                                    Pos2::new(c.x - 2.8, c.y + 0.1),
                                                    Pos2::new(c.x - 0.7, c.y + 2.3),
                                                    Pos2::new(c.x + 3.0, c.y - 2.0),
                                                ],
                                                Stroke::new(1.5_f32, accent),
                                            ));
                                        }
                                        ToastKind::Error => {
                                            ui.painter().circle_stroke(c, 6.2, Stroke::new(1.4_f32, accent));
                                            ui.painter().line_segment([Pos2::new(c.x - 2.4, c.y - 2.4), Pos2::new(c.x + 2.4, c.y + 2.4)], Stroke::new(1.5_f32, accent));
                                            ui.painter().line_segment([Pos2::new(c.x + 2.4, c.y - 2.4), Pos2::new(c.x - 2.4, c.y + 2.4)], Stroke::new(1.5_f32, accent));
                                        }
                                        ToastKind::Warning => {
                                            ui.painter().circle_filled(c, 3.2, accent);
                                        }
                                        ToastKind::Info => {
                                            ui.painter().circle_filled(c, 2.8, accent);
                                        }
                                    }
                                    ui.label(
                                        RichText::new(&toast.message)
                                            .font(FontId::new(12.0, egui::FontFamily::Name("SemiBold".into())))
                                            .color(Color32::from_rgba_unmultiplied(245, 246, 248, alpha)),
                                    );
                                });
                            });
                    }
                });
            });
    }

    pub fn draw_cover_image(
        painter: &egui::Painter,
        rect: Rect,
        tex: &egui::TextureHandle,
        rounding: u8,
        parallax: Vec2,
        tint: Color32,
    ) {
        draw_cover_image_zoomed(painter, rect, tex, rounding, parallax, 1.0, tint);
    }

    pub fn draw_rounded_texture(
        painter: &egui::Painter,
        rect: Rect,
        tex: &egui::TextureHandle,
        rounding: u8,
        tint: Color32,
    ) {
        let r = (rounding as f32).min(rect.width() * 0.5).min(rect.height() * 0.5);
        if r <= 0.5 {
            painter.image(tex.id(), rect, Rect::from_min_max(Pos2::ZERO, Pos2::new(1.0, 1.0)), tint);
            return;
        }
        let uv_for = |p: Pos2| -> Pos2 {
            Pos2::new(
                ((p.x - rect.left()) / rect.width()).clamp(0.0, 1.0),
                ((p.y - rect.top()) / rect.height()).clamp(0.0, 1.0),
            )
        };
        let mut mesh = egui::Mesh::with_texture(tex.id());
        let push_v = |m: &mut egui::Mesh, p: Pos2| -> u32 {
            let idx = m.vertices.len() as u32;
            m.vertices.push(egui::epaint::Vertex { pos: p, uv: uv_for(p), color: tint });
            idx
        };
        let xl = rect.left() + r;
        let xr = rect.right() - r;
        let yt = rect.top() + r;
        let yb = rect.bottom() - r;

        // Core cross rects + center rect
        let c_tl = push_v(&mut mesh, Pos2::new(xl, yt));
        let c_tr = push_v(&mut mesh, Pos2::new(xr, yt));
        let c_br = push_v(&mut mesh, Pos2::new(xr, yb));
        let c_bl = push_v(&mut mesh, Pos2::new(xl, yb));
        mesh.add_triangle(c_tl, c_tr, c_br);
        mesh.add_triangle(c_tl, c_br, c_bl);

        let top_l = push_v(&mut mesh, Pos2::new(xl, rect.top()));
        let top_r = push_v(&mut mesh, Pos2::new(xr, rect.top()));
        mesh.add_triangle(top_l, top_r, c_tr);
        mesh.add_triangle(top_l, c_tr, c_tl);

        let bot_l = push_v(&mut mesh, Pos2::new(xl, rect.bottom()));
        let bot_r = push_v(&mut mesh, Pos2::new(xr, rect.bottom()));
        mesh.add_triangle(c_bl, c_br, bot_r);
        mesh.add_triangle(c_bl, bot_r, bot_l);

        let lft_t = push_v(&mut mesh, Pos2::new(rect.left(), yt));
        let lft_b = push_v(&mut mesh, Pos2::new(rect.left(), yb));
        mesh.add_triangle(lft_t, c_tl, c_bl);
        mesh.add_triangle(lft_t, c_bl, lft_b);

        let rgt_t = push_v(&mut mesh, Pos2::new(rect.right(), yt));
        let rgt_b = push_v(&mut mesh, Pos2::new(rect.right(), yb));
        mesh.add_triangle(c_tr, rgt_t, rgt_b);
        mesh.add_triangle(c_tr, rgt_b, c_br);

        // 4 smooth rounded corner fans (8 segments each)
        let steps = 8u32;
        for (center, start_ang, pivot) in [
            (Pos2::new(xl, yt), std::f32::consts::PI, c_tl),
            (Pos2::new(xr, yt), -std::f32::consts::FRAC_PI_2, c_tr),
            (Pos2::new(xr, yb), 0.0_f32, c_br),
            (Pos2::new(xl, yb), std::f32::consts::FRAC_PI_2, c_bl),
        ] {
            let mut prev = push_v(&mut mesh, Pos2::new(center.x + start_ang.cos() * r, center.y + start_ang.sin() * r));
            for s in 1..=steps {
                let ang = start_ang + (s as f32 / steps as f32) * std::f32::consts::FRAC_PI_2;
                let cur = push_v(&mut mesh, Pos2::new(center.x + ang.cos() * r, center.y + ang.sin() * r));
                mesh.add_triangle(pivot, prev, cur);
                prev = cur;
            }
        }
        painter.add(egui::Shape::mesh(mesh));
    }

    pub fn draw_rotated_texture(
        painter: &egui::Painter,
        center: Pos2,
        size: Vec2,
        angle_rad: f32,
        tex: &egui::TextureHandle,
        tint: Color32,
    ) {
        let hw = size.x * 0.5;
        let hh = size.y * 0.5;
        let (sin_a, cos_a) = angle_rad.sin_cos();
        let rot = |dx: f32, dy: f32| -> Pos2 {
            Pos2::new(center.x + dx * cos_a - dy * sin_a, center.y + dx * sin_a + dy * cos_a)
        };
        let mut mesh = egui::Mesh::with_texture(tex.id());
        let coords = [
            (rot(-hw, -hh), Pos2::new(0.0, 0.0)),
            (rot(hw, -hh), Pos2::new(1.0, 0.0)),
            (rot(hw, hh), Pos2::new(1.0, 1.0)),
            (rot(-hw, hh), Pos2::new(0.0, 1.0)),
        ];
        for (pos, uv) in coords {
            mesh.vertices.push(egui::epaint::Vertex { pos, uv, color: tint });
        }
        mesh.add_triangle(0, 1, 2);
        mesh.add_triangle(0, 2, 3);
        painter.add(egui::Shape::mesh(mesh));
    }

    pub fn draw_cover_image_zoomed(
        painter: &egui::Painter,
        rect: Rect,
        tex: &egui::TextureHandle,
        rounding: u8,
        parallax: Vec2,
        zoom: f32,
        tint: Color32,
    ) {
        let img_size = tex.size_vec2();
        if img_size.x <= 0.0 || img_size.y <= 0.0 || rect.width() <= 0.0 || rect.height() <= 0.0 {
            return;
        }
        let target_aspect = rect.width() / rect.height();
        let img_aspect = img_size.x / img_size.y;
        let z = zoom.max(1.0);
        let (u_span, v_span) = if img_aspect > target_aspect {
            ((target_aspect / img_aspect).clamp(0.1, 1.0) / z, 1.0 / z)
        } else {
            (1.0 / z, (img_aspect / target_aspect).clamp(0.1, 1.0) / z)
        };
        let u0 = ((1.0 - u_span) * 0.5 + parallax.x).clamp(0.0, 1.0 - u_span);
        let v0 = ((1.0 - v_span) * 0.5 + parallax.y).clamp(0.0, 1.0 - v_span);
        let uv = Rect::from_min_max(Pos2::new(u0, v0), Pos2::new(u0 + u_span, v0 + v_span));

        let mut mesh = egui::Mesh::with_texture(tex.id());
        let r = (rounding as f32).min(rect.width() * 0.45).min(rect.height() * 0.45);
        if r <= 0.5 {
            mesh.add_rect_with_uv(rect, uv, tint);
        } else {
            let uv_x = |x: f32| uv.left() + ((x - rect.left()) / rect.width()) * uv.width();
            let uv_y = |y: f32| uv.top() + ((y - rect.top()) / rect.height()) * uv.height();
            let push_v = |m: &mut egui::Mesh, pos: Pos2| {
                let i = m.vertices.len() as u32;
                m.vertices.push(egui::epaint::Vertex {
                    pos,
                    uv: Pos2::new(uv_x(pos.x), uv_y(pos.y)),
                    color: tint,
                });
                i
            };
            // Lower body rectangle [top + r .. bottom]
            let y_split = rect.top() + r;
            let bl = push_v(&mut mesh, Pos2::new(rect.left(), rect.bottom()));
            let br = push_v(&mut mesh, Pos2::new(rect.right(), rect.bottom()));
            let mr = push_v(&mut mesh, Pos2::new(rect.right(), y_split));
            let ml = push_v(&mut mesh, Pos2::new(rect.left(), y_split));
            mesh.add_triangle(bl, br, mr);
            mesh.add_triangle(bl, mr, ml);

            // Top center rectangle [left + r .. right - r, top .. top + r]
            let tl_in = push_v(&mut mesh, Pos2::new(rect.left() + r, y_split));
            let tr_in = push_v(&mut mesh, Pos2::new(rect.right() - r, y_split));
            let top_r = push_v(&mut mesh, Pos2::new(rect.right() - r, rect.top()));
            let top_l = push_v(&mut mesh, Pos2::new(rect.left() + r, rect.top()));
            mesh.add_triangle(tl_in, tr_in, top_r);
            mesh.add_triangle(tl_in, top_r, top_l);

            // Rounded top-left & top-right fans
            let steps = 8u32;
            for (cx, start_ang, pivot) in [
                (rect.left() + r, std::f32::consts::PI, tl_in),
                (rect.right() - r, -std::f32::consts::FRAC_PI_2, tr_in),
            ] {
                let mut prev = push_v(
                    &mut mesh,
                    Pos2::new(cx + start_ang.cos() * r, y_split + start_ang.sin() * r),
                );
                for s in 1..=steps {
                    let ang = start_ang + (s as f32 / steps as f32) * std::f32::consts::FRAC_PI_2;
                    let cur = push_v(&mut mesh, Pos2::new(cx + ang.cos() * r, y_split + ang.sin() * r));
                    mesh.add_triangle(pivot, prev, cur);
                    prev = cur;
                }
            }
        }
        painter.add(egui::Shape::mesh(mesh));
    }

    pub fn draw_masked_featured_artwork(
        ui: &Ui,
        rect: Rect,
        tex: Option<&egui::TextureHandle>,
        prev_tex: Option<&egui::TextureHandle>,
        crossfade_t: f32,
        parallax: Vec2,
        base_fill: Color32,
    ) {
        let p = ui.painter_at(rect);
        let breathe = 1.0_f32;
        let drift = Vec2::ZERO;
        let art_rect = rect;

        if let Some(prev) = prev_tex {
            if crossfade_t < 0.99 {
                let a = ((1.0 - crossfade_t) * 255.0).round() as u8;
                draw_cover_image_zoomed(
                    &p,
                    art_rect,
                    prev,
                    RADIUS_CARD,
                    parallax + drift,
                    breathe + 0.02,
                    Color32::from_rgba_unmultiplied(245, 248, 255, a),
                );
            }
        }
        if let Some(tex_h) = tex {
            let fade = ui.ctx().animate_bool_with_time(Id::new("hero_art_fade"), true, 0.32);
            let a = (fade * crossfade_t.clamp(0.0, 1.0) * 255.0).round() as u8;
            draw_cover_image_zoomed(
                &p,
                art_rect,
                tex_h,
                RADIUS_CARD,
                parallax + drift,
                breathe,
                Color32::from_rgba_unmultiplied(248, 250, 255, a),
            );
        }

        // Full-bleed Hero artwork with gentle top & bottom vignette so scenery stays bright and crisp
        let mut scrim = egui::Mesh::default();
        let top_c = Color32::from_rgba_unmultiplied(base_fill.r(), base_fill.g(), base_fill.b(), 88);
        let mid_c = Color32::from_rgba_unmultiplied(base_fill.r(), base_fill.g(), base_fill.b(), 14);
        let bot_c = Color32::from_rgba_unmultiplied(base_fill.r(), base_fill.g(), base_fill.b(), 218);
        let y0 = art_rect.top();
        let y1 = art_rect.top() + art_rect.height() * 0.34;
        let y2 = art_rect.bottom();
        scrim.colored_vertex(Pos2::new(art_rect.left(), y0), top_c);
        scrim.colored_vertex(Pos2::new(art_rect.right(), y0), top_c);
        scrim.colored_vertex(Pos2::new(art_rect.left(), y1), mid_c);
        scrim.colored_vertex(Pos2::new(art_rect.right(), y1), mid_c);
        scrim.colored_vertex(Pos2::new(art_rect.left(), y2), bot_c);
        scrim.colored_vertex(Pos2::new(art_rect.right(), y2), bot_c);
        scrim.add_triangle(0, 1, 3);
        scrim.add_triangle(0, 3, 2);
        scrim.add_triangle(2, 3, 5);
        scrim.add_triangle(2, 5, 4);
        p.add(egui::Shape::mesh(scrim));
    }

    pub fn draw_radial_glow(painter: &egui::Painter, center: Pos2, radius: f32, color: Color32) {
        if color.a() == 0 {
            return;
        }
        let segs = 16u32;
        let mut mesh = egui::Mesh::default();
        mesh.colored_vertex(center, color);
        let edge = Color32::from_rgba_unmultiplied(color.r(), color.g(), color.b(), 0);
        for s in 0..=segs {
            let ang = (s as f32 / segs as f32) * std::f32::consts::TAU;
            mesh.colored_vertex(center + Vec2::new(ang.cos(), ang.sin()) * radius, edge);
        }
        for s in 1..=segs {
            mesh.add_triangle(0, s, s + 1);
        }
        painter.add(egui::Shape::mesh(mesh));
    }

    pub fn draw_santa_hat_vector(painter: &egui::Painter, base_center: Pos2, scale: f32) {
        let s = scale / 20.0;
        let red_main = Color32::from_rgb(218, 52, 66);
        let red_fold = Color32::from_rgb(168, 34, 48);
        let white_trim = Color32::from_rgb(246, 248, 252);

        // Smooth vector red cap with drooping tip to the right
        let cap = vec![
            base_center + Vec2::new(-7.5 * s, 1.5 * s),
            base_center + Vec2::new(-4.5 * s, -5.5 * s),
            base_center + Vec2::new(0.5 * s, -8.5 * s),
            base_center + Vec2::new(5.5 * s, -5.8 * s),
            base_center + Vec2::new(8.2 * s, -1.5 * s),
            base_center + Vec2::new(5.5 * s, 1.5 * s),
        ];
        painter.add(egui::Shape::convex_polygon(cap, red_main, Stroke::NONE));

        let fold = vec![
            base_center + Vec2::new(1.5 * s, -6.2 * s),
            base_center + Vec2::new(6.8 * s, -3.5 * s),
            base_center + Vec2::new(8.5 * s, -0.5 * s),
            base_center + Vec2::new(5.2 * s, 0.2 * s),
        ];
        painter.add(egui::Shape::convex_polygon(fold, red_fold, Stroke::NONE));

        // Fluffy pom-pom & clean fur brim
        painter.circle_filled(base_center + Vec2::new(8.8 * s, -0.6 * s), 2.6 * s, white_trim);
        painter.rect_filled(
            Rect::from_center_size(base_center + Vec2::new(-1.0 * s, 2.2 * s), Vec2::new(14.5 * s, 4.0 * s)),
            CornerRadius::same((2.0 * s).round().max(1.0) as u8),
            white_trim,
        );
    }

    fn paint_icon_tex(painter: &egui::Painter, tex_id: Option<egui::TextureId>, center: Pos2, size: f32, color: Color32) {
        if let Some(id) = tex_id {
            let sz = size.round().max(1.0);
            let min = Pos2::new((center.x - sz * 0.5).round(), (center.y - sz * 0.5).round());
            let r = Rect::from_min_size(min, Vec2::splat(sz));
            painter.image(id, r, Rect::from_min_max(Pos2::ZERO, Pos2::new(1.0, 1.0)), color);
        }
    }

    pub fn draw_play_icon(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.ico_play);
        paint_icon_tex(painter, id, center, size * 1.15, color);
    }

    pub fn draw_gear_icon(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.nav_settings);
        paint_icon_tex(painter, id, center, size * 1.12, color);
    }

    pub fn draw_modrinth_emblem(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.nav_modrinth);
        paint_icon_tex(painter, id, center, size * 1.12, color);
    }

    pub fn draw_bell_icon(painter: &egui::Painter, center: Pos2, color: Color32, has_badge: bool) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.nav_bell);
        paint_icon_tex(painter, id, center, 17.5, color);
        if has_badge {
            painter.circle_filled(center + Vec2::new(5.5, -5.0), 2.8, ACCENT_CRIMSON);
        }
    }

    pub fn draw_user_icon(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.ico_user);
        paint_icon_tex(painter, id, center, size * 1.15, color);
    }

    pub fn draw_refresh_icon(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.ico_refresh);
        paint_icon_tex(painter, id, center, size * 1.15, color);
    }

    pub fn draw_java_mini_icon(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.nav_java);
        paint_icon_tex(painter, id, center, size * 1.2, color);
    }

    pub fn draw_package_icon(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.ico_package);
        paint_icon_tex(painter, id, center, size * 1.15, color);
    }

    pub fn draw_download_mini_icon(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.nav_downloads);
        paint_icon_tex(painter, id, center, size * 1.18, color);
    }

    pub fn draw_star_icon(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.ico_star);
        paint_icon_tex(painter, id, center, size * 1.18, color);
    }

    pub fn draw_search_icon(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.ico_search);
        paint_icon_tex(painter, id, center, size * 1.15, color);
    }

    pub fn draw_check_icon(painter: &egui::Painter, center: Pos2, size: f32, color: Color32) {
        let id = super::textures::IconTexIds::get(painter.ctx()).and_then(|i| i.ico_check);
        paint_icon_tex(painter, id, center, size * 1.15, color);
    }

    pub fn moon_icon_secondary_button(
        ui: &mut Ui,
        label: &str,
        min_size: Vec2,
        draw_icon: impl FnOnce(&egui::Painter, Pos2, f32, Color32),
    ) -> Response {
        let (rect, resp) = ui.allocate_exact_size(min_size, Sense::click());
        if ui.is_rect_visible(rect) {
            let hov_t = ui.ctx().animate_bool_with_time(resp.id.with("h"), resp.hovered(), 0.12);
            let press_t = ui.ctx().animate_bool_with_time(resp.id.with("p"), resp.is_pointer_button_down_on(), 0.08);
            let r = rect
                .translate(Vec2::new(0.0, -1.0 * hov_t + 0.8 * press_t))
                .scale_from_center(1.0 - press_t * 0.02);
            let bg = lerp_color(BG_CARD_ELEVATED, BG_HOVER, hov_t);
            let border = lerp_color(BORDER_DEFAULT, BORDER_HOVER, hov_t);
            let fg = lerp_color(TEXT_SECONDARY, TEXT_PRIMARY, 0.55 + hov_t * 0.45);
            ui.painter().rect_filled(r, CornerRadius::same(RADIUS_BUTTON), bg);
            ui.painter().rect_stroke(r, CornerRadius::same(RADIUS_BUTTON), Stroke::new(1.0_f32, border), StrokeKind::Inside);

            let font = FontId::new(12.0, egui::FontFamily::Name("SemiBold".into()));
            let galley = ui.painter().layout_no_wrap(label.to_string(), font, fg);
            let icon_sz = 13.0_f32;
            let gap = 6.0_f32;
            let total_w = icon_sz + gap + galley.size().x;
            let start_x = r.center().x - total_w * 0.5;
            draw_icon(ui.painter(), Pos2::new(start_x + icon_sz * 0.5, r.center().y), icon_sz, fg);
            ui.painter().galley(
                Pos2::new(start_x + icon_sz + gap, r.center().y - galley.size().y * 0.5),
                galley,
                fg,
            );
        }
        resp.on_hover_cursor(egui::CursorIcon::PointingHand)
    }

    pub fn draw_snow_cap(_painter: &egui::Painter, _rect: Rect, _seed: usize) {
        return;
    }

    #[allow(dead_code)]
    fn draw_snow_cap_disabled(painter: &egui::Painter, rect: Rect, seed: usize) {
        let w = rect.width();
        if w < 64.0 {
            return;
        }
        let pad = 12.0_f32;
        let left = rect.left() + pad;
        let right = rect.right() - pad;
        let span = right - left;
        let segs = ((span / 8.0).ceil() as usize).clamp(16, 72);
        let base_y = rect.top();
        let phase = seed as f32 * 1.91;

        let mut shade_mesh = egui::Mesh::default();
        let mut snow_mesh = egui::Mesh::default();
        for i in 0..=segs {
            let f = i as f32 / segs as f32;
            let x = left + span * f;
            let env = (f * std::f32::consts::PI).sin().powf(0.55);
            let lump = ((f * 9.5 + phase).sin() * 0.5 + 0.5) * 3.6
                + ((f * 19.0 + phase * 1.6).cos() * 0.5 + 0.5) * 1.4;
            let h_top = env * (2.2 + lump * 0.45);
            let h_bot = env * (1.8 + lump * 0.72);
            let alpha_top = (env * 238.0).clamp(0.0, 238.0) as u8;
            let alpha_bot = (env * 208.0).clamp(0.0, 208.0) as u8;
            let alpha_sh = (env * 90.0).clamp(0.0, 90.0) as u8;

            shade_mesh.colored_vertex(
                Pos2::new(x, base_y + 0.5),
                Color32::from_rgba_unmultiplied(186, 214, 248, alpha_sh),
            );
            shade_mesh.colored_vertex(
                Pos2::new(x, base_y + h_bot + 3.2),
                Color32::from_rgba_unmultiplied(186, 214, 248, 0),
            );
            snow_mesh.colored_vertex(
                Pos2::new(x, base_y - h_top),
                Color32::from_rgba_unmultiplied(248, 251, 255, alpha_top),
            );
            snow_mesh.colored_vertex(
                Pos2::new(x, base_y + h_bot),
                Color32::from_rgba_unmultiplied(216, 232, 250, alpha_bot),
            );
        }
        for i in 0..segs as u32 {
            let v = i * 2;
            shade_mesh.add_triangle(v, v + 2, v + 3);
            shade_mesh.add_triangle(v, v + 3, v + 1);
            snow_mesh.add_triangle(v, v + 2, v + 3);
            snow_mesh.add_triangle(v, v + 3, v + 1);
        }
        painter.add(egui::Shape::mesh(shade_mesh));
        painter.add(egui::Shape::mesh(snow_mesh));
    }

    pub fn draw_emerald_cyan_pill(
        painter: &egui::Painter,
        rect: Rect,
        radius: u8,
        hover_t: f32,
    ) {
        // Subtle dark grounding contact shadow
        painter.rect_filled(
            rect.translate(Vec2::new(0.0, 2.0)).expand(0.5),
            CornerRadius::same(radius.saturating_add(1)),
            Color32::from_rgba_unmultiplied(0, 0, 0, (115.0 + hover_t * 35.0) as u8),
        );
        // Ultra-subtle ambient white hover halo
        if hover_t > 0.02 {
            painter.rect_filled(
                rect.expand(1.5 + hover_t * 1.5),
                CornerRadius::same(radius.saturating_add(2)),
                Color32::from_rgba_unmultiplied(255, 255, 255, (hover_t * 24.0) as u8),
            );
        }
        // Clean solid pearl-white surface (no inner clipped mesh / zero corner artifacts)
        let fill = lerp_color(
            Color32::from_rgb(238, 240, 244),
            Color32::from_rgb(255, 255, 255),
            hover_t,
        );
        painter.rect_filled(rect, CornerRadius::same(radius), fill);
        painter.rect_stroke(
            rect,
            CornerRadius::same(radius),
            Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, (215.0 + hover_t * 40.0) as u8)),
            StrokeKind::Inside,
        );
    }

    pub fn draw_ambient_canvas(ui: &Ui, rect: Rect, _textures: &TextureCache, active_tab: NavTab) {
        let p_bg = ui.painter_at(rect);
        let p_fg = ui.ctx().layer_painter(egui::LayerId::new(
            egui::Order::Foreground,
            Id::new("moon_snow_overlay"),
        )).with_clip_rect(rect);
        let t = ui.input(|i| i.time) as f32;
        let mouse_pos = ui.input(|i| i.pointer.hover_pos());

        // Atmospheric emerald/cyan corner ambient glow + wireframe hexagons across all tabs
        let c_bl = Color32::from_rgba_unmultiplied(16, 185, 129, 36);
        let c_tr = Color32::from_rgba_unmultiplied(6, 182, 212, 28);
        draw_radial_glow(&p_bg, rect.left_bottom() + Vec2::new(60.0, -30.0), 420.0, c_bl);
        draw_radial_glow(&p_bg, rect.right_top() + Vec2::new(-50.0, 40.0), 390.0, c_tr);

        let shape_col = Color32::from_rgba_unmultiplied(27, 217, 106, 26);
        for (center, rad, rot_spd) in [
            (rect.left_bottom() + Vec2::new(110.0, -70.0), 120.0_f32, 0.06_f32),
            (rect.left_bottom() + Vec2::new(40.0, -25.0), 72.0, -0.09),
            (rect.right_top() + Vec2::new(-110.0, 80.0), 115.0, -0.05),
            (rect.right_top() + Vec2::new(-45.0, 45.0), 68.0, 0.08),
        ] {
            let mut pts = Vec::with_capacity(7);
            let rot = t * rot_spd;
            for k in 0..=6 {
                let ang = rot + k as f32 * (std::f32::consts::TAU / 6.0);
                pts.push(center + Vec2::new(ang.cos(), ang.sin()) * rad);
            }
            p_bg.add(egui::Shape::line(pts, Stroke::new(1.25_f32, shape_col)));
        }

        // Smooth continuous 60fps winter animation while focused; idle cleanly in background
        let win_focused = ui.ctx().input(|i| i.focused);
        let repaint_ms = if win_focused { 16 } else { 500 };
        ui.ctx().request_repaint_after(std::time::Duration::from_millis(repaint_ms));

        // Interactive foreground snowfall (drifts OVER cards & gently parts around mouse cursor)
        let snow_count = if active_tab == NavTab::Home { 56 } else { 44 };
        let snow_alpha_scale = if active_tab == NavTab::Home { 0.92 } else { 0.72 };
        for i in 0..snow_count {
            let fi = i as f32;
            let layer = i % 3;
            let fall_speed = match layer {
                0 => 0.020 + (i % 4) as f32 * 0.004,
                1 => 0.032 + (i % 4) as f32 * 0.005,
                _ => 0.048 + (i % 3) as f32 * 0.008,
            };
            let phase = (t * fall_speed + fi * 0.137) % 1.0;
            let mut px = rect.left()
                + ((fi * 0.371 + (i % 7) as f32 * 0.05) % 1.0) * rect.width()
                + (t * (0.48 + layer as f32 * 0.22) + fi * 1.4).sin() * (9.0 + layer as f32 * 5.5);
            let mut py = rect.top() + phase * rect.height();

            // Mouse particle repulsion / breeze swirl
            if let Some(mp) = mouse_pos {
                let dx = px - mp.x;
                let dy = py - mp.y;
                let dist_sq = dx * dx + dy * dy;
                let repel_r = 115.0_f32;
                if dist_sq > 1.0 && dist_sq < repel_r * repel_r {
                    let dist = dist_sq.sqrt();
                    let force = (1.0 - dist / repel_r).powf(1.6) * (36.0 + layer as f32 * 14.0);
                    px += (dx / dist) * force;
                    py += (dy / dist) * force * 0.65;
                }
            }

            let env = (phase * std::f32::consts::PI).sin().clamp(0.0, 1.0) * snow_alpha_scale;
            let center = Pos2::new(px, py);
            if i % 9 == 0 {
                // Crisp feathered crystal snowflake
                let rad = 5.4 + (i % 3) as f32 * 1.3;
                let a = (env * 76.0) as u8;
                let stroke = Stroke::new(1.0_f32, Color32::from_rgba_unmultiplied(234, 244, 255, a));
                let rot = t * 0.22 + fi * 0.7;
                for k in 0..6 {
                    let ang = rot + k as f32 * (std::f32::consts::PI / 3.0);
                    let dir = Vec2::new(ang.cos(), ang.sin());
                    let tip = center + dir * rad;
                    p_fg.line_segment([center, tip], stroke);
                    let barb_base = center + dir * (rad * 0.58);
                    let bl = Vec2::new((ang + 0.65).cos(), (ang + 0.65).sin()) * (rad * 0.34);
                    let br = Vec2::new((ang - 0.65).cos(), (ang - 0.65).sin()) * (rad * 0.34);
                    p_fg.line_segment([barb_base, barb_base + bl], stroke);
                    p_fg.line_segment([barb_base, barb_base + br], stroke);
                }
            } else {
                let r = match layer {
                    0 => 0.95,
                    1 => 1.45,
                    _ => 2.1,
                };
                let core_a = (env * (58.0 + layer as f32 * 36.0)) as u8;
                let halo_a = (env * 22.0) as u8;
                if layer >= 1 {
                    draw_radial_glow(
                        &p_fg,
                        center,
                        r * 2.4,
                        Color32::from_rgba_unmultiplied(220, 236, 255, halo_a),
                    );
                }
                p_fg.circle_filled(
                    center,
                    r,
                    Color32::from_rgba_unmultiplied(244, 249, 255, core_a),
                );
            }
        }

        // Uniform synchronized horizontal Christmas light row along top edge
        let bulb_cols = [
            Color32::from_rgb(255, 198, 84),  // warm amber
            Color32::from_rgb(244, 72, 88),   // holiday red
            Color32::from_rgb(98, 198, 255),  // ice blue
            Color32::from_rgb(52, 224, 148),  // emerald
        ];
        let bulb_spacing = 52.0_f32;
        let start_x = rect.left() + 26.0;
        let end_x = rect.right() - 22.0;
        let count = ((end_x - start_x) / bulb_spacing).floor().max(1.0) as usize;
        let actual_step = (end_x - start_x) / count as f32;
        let wire_y = rect.top() + 3.0;

        // Clean uniform horizontal wire with subtle gentle sag between each evenly-spaced bulb
        let mut wire_pts = Vec::with_capacity(count * 2 + 1);
        for k in 0..=count {
            let x = start_x + k as f32 * actual_step;
            wire_pts.push(Pos2::new(x, wire_y));
            if k < count {
                let mid_x = x + actual_step * 0.5;
                wire_pts.push(Pos2::new(mid_x, wire_y + 4.2));
            }
        }
        p_fg.add(egui::Shape::line(
            wire_pts,
            Stroke::new(1.3_f32, Color32::from_rgba_unmultiplied(58, 62, 74, 225)),
        ));

        // Synchronized 2-phase odd/even holiday twinkle + subtle global breathing wave
        let sync_phase = (t * 2.1).sin() * 0.5 + 0.5;
        for k in 0..=count {
            let x = start_x + k as f32 * actual_step;
            let col = bulb_cols[k % bulb_cols.len()];
            let is_even = k % 2 == 0;
            let intensity = if is_even {
                0.28 + sync_phase * 0.72
            } else {
                0.28 + (1.0 - sync_phase) * 0.72
            };
            let glow_a = (16.0 + intensity * 72.0) as u8;
            let bulb_a = (165.0 + intensity * 90.0) as u8;
            let socket_pos = Pos2::new(x, wire_y + 1.0);
            let bulb_pos = Pos2::new(x, wire_y + 5.2);

            p_fg.rect_filled(
                Rect::from_center_size(socket_pos, Vec2::new(3.8, 2.8)),
                CornerRadius::same(1),
                Color32::from_rgb(70, 74, 86),
            );
            draw_radial_glow(
                &p_fg,
                bulb_pos,
                12.0 + intensity * 9.0,
                Color32::from_rgba_unmultiplied(col.r(), col.g(), col.b(), glow_a),
            );
            p_fg.circle_filled(
                bulb_pos,
                2.8 + intensity * 0.45,
                Color32::from_rgba_unmultiplied(col.r(), col.g(), col.b(), bulb_a),
            );
            if intensity > 0.45 {
                p_fg.circle_filled(
                    bulb_pos + Vec2::new(-0.6, -0.7),
                    1.1,
                    Color32::from_rgba_unmultiplied(255, 255, 255, ((intensity - 0.45) * 280.0) as u8),
                );
            }
        }
    }

    pub fn draw_live_dot(ui: &mut Ui, color: Color32) {
        let (r, _) = ui.allocate_exact_size(Vec2::splat(12.0), Sense::hover());
        let t = ui.input(|i| i.time) as f32;
        let pulse = (t * 0.9) % 1.0;
        let ring_r = 3.2 + pulse * 6.0;
        let ring_a = ((1.0 - pulse).powf(1.5) * 165.0) as u8;
        ui.painter().circle_stroke(
            r.center(),
            ring_r,
            Stroke::new(1.3_f32, Color32::from_rgba_unmultiplied(color.r(), color.g(), color.b(), ring_a)),
        );
        ui.painter().circle_filled(r.center(), 3.2, color);
    }

    pub fn draw_card_shadow(painter: &egui::Painter, rect: Rect, lift_t: f32, rounding: u8, accent: Color32) {
        if lift_t <= 0.01 {
            return;
        }
        let dy = 5.0 + lift_t * 7.0;
        let expand = lift_t * 3.0;
        painter.rect_filled(
            rect.translate(Vec2::new(0.0, dy)).expand(expand + 3.0),
            CornerRadius::same(rounding + 4),
            Color32::from_rgba_unmultiplied(2, 4, 8, (lift_t * 135.0) as u8),
        );
        painter.rect_filled(
            rect.translate(Vec2::new(0.0, dy * 0.55)).expand(expand),
            CornerRadius::same(rounding + 2),
            Color32::from_rgba_unmultiplied(accent.r(), accent.g(), accent.b(), (lift_t * 26.0) as u8),
        );
    }

    pub fn skeleton_rect(ui: &mut Ui, size: Vec2, rounding: u8) {
        let (rect, _) = ui.allocate_exact_size(size, Sense::hover());
        if ui.is_rect_visible(rect) {
            let t = ui.input(|i| i.time) as f32;
            let wave = (t * 2.4).sin() * 0.5 + 0.5;
            let c = super::theme::lerp_color(Color32::from_rgb(18, 20, 26), Color32::from_rgb(28, 31, 40), wave);
            ui.painter().rect_filled(rect, CornerRadius::same(rounding), c);
            let focused = ui.ctx().input(|i| i.viewport().focused.unwrap_or(true));
            ui.ctx().request_repaint_after(std::time::Duration::from_millis(if focused { 33 } else { 250 }));
        }
    }

    #[derive(Debug, Clone, Copy, PartialEq, Eq)]
    pub enum NavTab {
        Home,
        Instances,
        Modrinth,
        Accounts,
        Console,
        Downloads,
        Java,
        Settings,
    }

    impl NavTab {
        pub const ALL: [NavTab; 8] = [
            NavTab::Home,
            NavTab::Instances,
            NavTab::Modrinth,
            NavTab::Accounts,
            NavTab::Downloads,
            NavTab::Console,
            NavTab::Java,
            NavTab::Settings,
        ];

        pub fn label(&self) -> &'static str {
            match self {
                NavTab::Home => "Home",
                NavTab::Instances => "Instances",
                NavTab::Modrinth => "Modrinth",
                NavTab::Accounts => "Accounts",
                NavTab::Downloads => "Downloads",
                NavTab::Console => "Console",
                NavTab::Java => "Java",
                NavTab::Settings => "Settings",
            }
        }
    }

    fn draw_nav_icon_vector(
        painter: &egui::Painter,
        center: Pos2,
        size: f32,
        tab: NavTab,
        tint: Color32,
    ) {
        let Some(ids) = super::textures::IconTexIds::get(painter.ctx()) else {
            return;
        };
        let tex_id = match tab {
            NavTab::Home => ids.nav_home,
            NavTab::Instances => ids.nav_instances,
            NavTab::Modrinth => ids.nav_modrinth,
            NavTab::Accounts => ids.ico_user,
            NavTab::Downloads => ids.nav_downloads,
            NavTab::Console => ids.nav_console,
            NavTab::Java => ids.nav_java,
            NavTab::Settings => ids.nav_settings,
        };
        if let Some(id) = tex_id {
            let sz = size.round().max(1.0);
            let min = Pos2::new((center.x - sz * 0.5).round(), (center.y - sz * 0.5).round());
            let r = Rect::from_min_size(min, Vec2::splat(sz));
            painter.image(id, r, Rect::from_min_max(Pos2::ZERO, Pos2::new(1.0, 1.0)), tint);
        }
    }

    pub fn draw_sidebar(
        ui: &mut Ui,
        active_tab: &mut NavTab,
        textures: &TextureCache,
        active_downloads: usize,
        running_instances: usize,
    ) {
        let panel_rect = ui.available_rect_before_wrap();
        let top_group = [NavTab::Home, NavTab::Instances, NavTab::Modrinth, NavTab::Accounts];
        let item_size = Vec2::new(48.0, 44.0);
        let item_gap = 8.0;
        let center_x = panel_rect.center().x;

        // Top Moon emblem on a premium shadowed obsidian badge (crisp mipmapped logo, zero jagged edges)
        let mut y = panel_rect.top() + 8.0;
        let badge_center = Pos2::new(center_x.round(), (y + 22.0).round());
        let badge_rect = Rect::from_center_size(badge_center, Vec2::splat(44.0));
        // Soft ambient radial depth glow behind logo badge
        draw_radial_glow(
            ui.painter(),
            badge_center,
            34.0,
            Color32::from_rgba_unmultiplied(210, 220, 240, 20),
        );
        // Layered soft drop shadow
        ui.painter().rect_filled(
            badge_rect.translate(Vec2::new(0.0, 4.0)).expand(2.0),
            CornerRadius::same(14),
            Color32::from_rgba_unmultiplied(0, 0, 0, 115),
        );
        ui.painter().rect_filled(
            badge_rect.translate(Vec2::new(0.0, 2.0)),
            CornerRadius::same(12),
            Color32::from_rgba_unmultiplied(0, 0, 0, 145),
        );
        // Solid obsidian badge with subtle top sheen & crisp 1.5px rim
        ui.painter().rect_filled(badge_rect, CornerRadius::same(12), Color32::from_rgb(16, 17, 22));
        ui.painter().line_segment(
            [
                Pos2::new(badge_rect.left() + 8.0, badge_rect.top() + 1.5),
                Pos2::new(badge_rect.right() - 8.0, badge_rect.top() + 1.5),
            ],
            Stroke::new(1.0_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 42)),
        );
        ui.painter().rect_stroke(
            badge_rect,
            CornerRadius::same(12),
            Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 38)),
            StrokeKind::Inside,
        );
        let logo_rect = Rect::from_center_size(badge_center, Vec2::splat(34.0));
        if let Some(logo) = textures.moon_logo.as_ref() {
            // Subtle contact shadow under the emblem itself
            ui.painter().image(
                logo.id(),
                logo_rect.translate(Vec2::new(0.0, 1.5)),
                Rect::from_min_max(Pos2::ZERO, Pos2::new(1.0, 1.0)),
                Color32::from_rgba_unmultiplied(0, 0, 0, 155),
            );
            ui.painter().image(
                logo.id(),
                logo_rect,
                Rect::from_min_max(Pos2::ZERO, Pos2::new(1.0, 1.0)),
                Color32::WHITE,
            );
        }
        if super::theme::winter_effects_enabled(ui.ctx()) {
            draw_santa_hat_vector(
                ui.painter(),
                Pos2::new(logo_rect.center().x + 2.0, logo_rect.top() + 4.0),
                20.0,
            );
        }
        y += 60.0;

        let mut positions: Vec<(NavTab, Rect)> = Vec::with_capacity(4);
        for tab in top_group {
            positions.push((tab, Rect::from_center_size(Pos2::new(center_x, y + item_size.y * 0.5), item_size)));
            y += item_size.y + item_gap;
        }
        let settings_y = (panel_rect.bottom() - item_size.y - 10.0).max(y + 12.0);
        positions.push((
            NavTab::Settings,
            Rect::from_center_size(Pos2::new(center_x, settings_y + item_size.y * 0.5), item_size),
        ));

        let sidebar_active = match *active_tab {
            NavTab::Downloads | NavTab::Console | NavTab::Java => NavTab::Settings,
            other => other,
        };
        let target_rect = positions
            .iter()
            .find(|(t, _)| *t == sidebar_active)
            .map(|(_, r)| *r)
            .unwrap_or(positions[0].1);
        let anim_id = Id::new("sidebar_active_y");
        let prev_y: f32 = ui.ctx().data_mut(|d| d.get_temp(anim_id).unwrap_or(target_rect.top()));
        let dt = ui.ctx().input(|i| i.unstable_dt).min(0.1);
        let cur_y = smooth_exp(prev_y, target_rect.top(), dt, 20.0);
        if (cur_y - target_rect.top()).abs() > 0.2 {
            ui.ctx().request_repaint();
        }
        ui.ctx().data_mut(|d| d.insert_temp(anim_id, cur_y));

        let pill_rect = Rect::from_min_size(Pos2::new(target_rect.left(), cur_y), item_size);
        ui.painter().rect_filled(
            pill_rect.translate(Vec2::new(0.0, 2.0)),
            CornerRadius::same(10),
            Color32::from_rgba_unmultiplied(0, 0, 0, 120),
        );
        ui.painter().rect_filled(pill_rect, CornerRadius::same(10), Color32::from_rgb(34, 36, 46));
        draw_liquid_glass_bevel(ui.painter(), pill_rect, 10, 0.75);
        ui.painter().rect_filled(
            Rect::from_min_size(Pos2::new(panel_rect.left() + 1.0, cur_y + 11.0), Vec2::new(3.0, item_size.y - 22.0)),
            CornerRadius::same(2),
            ACCENT_WHITE,
        );

        for (tab, rect) in positions {
            let is_active = sidebar_active == tab;
            let resp = ui.interact(rect, Id::new("nav_item").with(tab.label()), Sense::click());
            if resp.clicked() {
                *active_tab = tab;
            }
            let hover_t = ui
                .ctx()
                .animate_bool_with_time(resp.id.with("h"), resp.hovered() && !is_active, 0.13);
            if !is_active {
                // Dark frosted-glass capsule (avoids sRGB low-alpha white gamma brightening)
                let glass_bg = lerp_color(
                    Color32::from_rgb(17, 18, 23),
                    Color32::from_rgb(28, 31, 40),
                    hover_t,
                );
                let glass_rim = lerp_color(
                    Color32::from_rgb(30, 32, 40),
                    Color32::from_rgb(56, 62, 76),
                    hover_t,
                );
                ui.painter().rect_filled(rect, CornerRadius::same(10), glass_bg);
                ui.painter().rect_stroke(rect, CornerRadius::same(10), Stroke::new(1.0_f32, glass_rim), StrokeKind::Inside);
            }
            let fg = if is_active || resp.hovered() {
                TEXT_PRIMARY
            } else {
                TEXT_SECONDARY
            };
            let icon_sz = if is_active { 24.0 } else { 22.0 };
            draw_nav_icon_vector(ui.painter(), rect.center(), icon_sz, tab, fg);

            let dot_col = match tab {
                NavTab::Settings if active_downloads > 0 => Some(ACCENT_BLUE),
                NavTab::Settings if running_instances > 0 => Some(ACCENT_GREEN),
                _ => None,
            };
            if let Some(col) = dot_col {
                ui.painter()
                    .circle_filled(Pos2::new(rect.right() - 7.0, rect.top() + 8.0), 3.0, col);
            }

            if hover_t > 0.08 && !is_active && resp.hovered() {
                let tip_alpha = (hover_t * 255.0) as u8;
                let slide_x = (1.0 - hover_t) * 5.0;
                let tip_x = rect.right() + 12.0 - slide_x;
                let tip_y = rect.center().y - 12.0;
                let tip_pos = Pos2::new(tip_x, tip_y);
                let fill_col = Color32::from_rgba_unmultiplied(12, 12, 16, tip_alpha);
                let stroke_col = Color32::from_rgba_unmultiplied(255, 255, 255, (hover_t * 44.0) as u8);
                egui::Area::new(Id::new("nav_tip").with(tab.label()))
                    .order(egui::Order::Tooltip)
                    .fixed_pos(tip_pos)
                    .show(ui.ctx(), |ui| {
                        let resp_tip = Frame::new()
                            .fill(fill_col)
                            .stroke(Stroke::new(1.0_f32, stroke_col))
                            .shadow(egui::Shadow {
                                offset: [0, 6],
                                blur: 18,
                                spread: 0,
                                color: Color32::from_rgba_unmultiplied(0, 0, 0, (hover_t * 225.0) as u8),
                            })
                            .corner_radius(CornerRadius::same(7))
                            .inner_margin(Margin::symmetric(10, 4))
                            .show(ui, |ui| {
                                ui.label(
                                    RichText::new(tab.label())
                                        .font(FontId::new(11.5, egui::FontFamily::Name("SemiBold".into())))
                                        .color(Color32::from_rgba_unmultiplied(250, 250, 252, tip_alpha)),
                                );
                            })
                            .response;
                        let r = resp_tip.rect;
                        let cy = r.center().y;
                        let caret = vec![
                            Pos2::new(r.left() - 4.5, cy),
                            Pos2::new(r.left() + 0.5, cy - 4.5),
                            Pos2::new(r.left() + 0.5, cy + 4.5),
                        ];
                        ui.painter().add(egui::Shape::convex_polygon(caret, fill_col, Stroke::NONE));
                        ui.painter().line_segment(
                            [Pos2::new(r.left() - 4.5, cy), Pos2::new(r.left() + 0.5, cy - 4.5)],
                            Stroke::new(1.0_f32, stroke_col),
                        );
                        ui.painter().line_segment(
                            [Pos2::new(r.left() - 4.5, cy), Pos2::new(r.left() + 0.5, cy + 4.5)],
                            Stroke::new(1.0_f32, stroke_col),
                        );
                    });
            }
            resp.on_hover_cursor(egui::CursorIcon::PointingHand);
        }
    }

    fn moon_win_btn(ui: &mut Ui, kind: u8) -> Response {
        let (rect, resp) = ui.allocate_exact_size(Vec2::new(32.0, 26.0), Sense::click());
        if ui.is_rect_visible(rect) {
            let t = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.12);
            let hover_bg = if kind == 2 {
                Color32::from_rgba_unmultiplied(229, 72, 77, 210)
            } else {
                BG_HOVER
            };
            let bg = lerp_color(Color32::TRANSPARENT, hover_bg, t);
            let fg = if kind == 2 && resp.hovered() { Color32::WHITE } else { TEXT_SECONDARY };
            ui.painter().rect_filled(rect, CornerRadius::same(6), bg);
            let c = rect.center();
            let s = Stroke::new(1.35_f32, fg);
            match kind {
                0 => {
                    ui.painter().line_segment([c + egui::vec2(-4.5, 0.0), c + egui::vec2(4.5, 0.0)], s);
                }
                1 => {
                    ui.painter().rect_stroke(Rect::from_center_size(c, Vec2::splat(8.5)), CornerRadius::same(1), s, StrokeKind::Middle);
                }
                _ => {
                    ui.painter().line_segment([c + egui::vec2(-4.0, -4.0), c + egui::vec2(4.0, 4.0)], s);
                    ui.painter().line_segment([c + egui::vec2(4.0, -4.0), c + egui::vec2(-4.0, 4.0)], s);
                }
            }
        }
        resp.on_hover_cursor(egui::CursorIcon::PointingHand)
    }

    pub struct TitlebarInfo<'a> {
        pub moon_logo: Option<&'a egui::TextureHandle>,
        pub account_avatar: Option<&'a egui::TextureHandle>,
        pub profile_name: &'a str,
        pub account_name: Option<&'a str>,
        pub active_downloads: usize,
        pub update_ver: Option<&'a str>,
        pub notifications_count: usize,
        pub quick_instances: &'a [(String, String, usize)],
        pub selected_instance_id: Option<&'a str>,
        pub textures: Option<&'a TextureCache>,
    }

    pub fn draw_titlebar(
        ui: &mut Ui,
        info: TitlebarInfo<'_>,
        _open_profiles: &mut bool,
        open_accounts: &mut bool,
        open_updater: &mut bool,
        open_downloads: &mut bool,
        open_notifications: &mut bool,
        quick_selected: &mut Option<String>,
    ) {
        let bar_rect = Rect::from_min_size(ui.cursor().min, Vec2::new(ui.available_width(), 48.0));
        ui.allocate_rect(bar_rect, Sense::hover());
        ui.painter().rect_filled(bar_rect, CornerRadius::ZERO, BG_SIDEBAR);
        let drag_rect = Rect::from_min_max(bar_rect.min, Pos2::new(bar_rect.right() - 120.0, bar_rect.bottom()));
        let drag_resp = ui.interact(drag_rect, Id::new("titlebar_drag"), Sense::click_and_drag());
        if drag_resp.drag_started_by(egui::PointerButton::Primary) {
            ui.ctx().send_viewport_cmd(egui::ViewportCommand::StartDrag);
        }
        if drag_resp.double_clicked() {
            let is_max = ui.input(|i| i.viewport().maximized.unwrap_or(false));
            ui.ctx().send_viewport_cmd(egui::ViewportCommand::Maximized(!is_max));
        }
        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(bar_rect.shrink2(Vec2::new(16.0, 0.0))), |ui| {
            ui.horizontal_centered(|ui| {
                ui.add_space(4.0);
                ui.label(
                    RichText::new("MOON LAUNCHER")
                        .font(FontId::new(14.5, egui::FontFamily::Name("DisplayMed".into())))
                        .color(TEXT_PRIMARY),
                );
                ui.add_space(6.0);
                ui.label(
                    RichText::new(concat!("v", env!("CARGO_PKG_VERSION")))
                        .size(12.0)
                        .color(TEXT_MUTED),
                );
                ui.add_space(8.0);
                let (pill_r, _) = ui.allocate_exact_size(Vec2::new(102.0, 22.0), Sense::hover());
                ui.painter().rect_filled(
                    pill_r,
                    CornerRadius::same(6),
                    Color32::from_rgb(24, 24, 30),
                );
                ui.painter().rect_stroke(
                    pill_r,
                    CornerRadius::same(6),
                    Stroke::new(1.5_f32, BORDER_HOVER),
                    StrokeKind::Inside,
                );
                ui.painter().text(
                    pill_r.center(),
                    egui::Align2::CENTER_CENTER,
                    "WINTER EDITION",
                    FontId::new(10.5, egui::FontFamily::Name("SemiBold".into())),
                    TEXT_PRIMARY,
                );
                if let Some(ver) = info.update_ver {
                    ui.add_space(8.0);
                    if moon_colored_button(
                        ui,
                        &format!("Update v{}", ver),
                        ACCENT_BLUE,
                        BG_WINDOW,
                        Vec2::new(88.0, 22.0),
                        11.0,
                    )
                    .clicked()
                    {
                        *open_updater = true;
                    }
                }
                if !info.quick_instances.is_empty() && bar_rect.width() >= 900.0 {
                    let qp_count = info.quick_instances.len().min(4);
                    let chip_w = 80.0_f32;
                    let strip_w = 88.0 + qp_count as f32 * (chip_w + 6.0);
                    let strip_rect = Rect::from_center_size(
                        Pos2::new(bar_rect.center().x + 12.0, bar_rect.center().y),
                        Vec2::new(strip_w, 30.0),
                    );
                    if strip_rect.left() > bar_rect.left() + 260.0 && strip_rect.right() < bar_rect.right() - 250.0 {
                        ui.painter().rect_filled(strip_rect, CornerRadius::same(8), BG_CARD);
                        ui.painter().rect_stroke(strip_rect, CornerRadius::same(8), Stroke::new(1.0_f32, BORDER_DEFAULT), StrokeKind::Inside);
                        ui.painter().text(
                            Pos2::new(strip_rect.left() + 12.0, strip_rect.center().y),
                            egui::Align2::LEFT_CENTER,
                            "QUICK PLAY",
                            FontId::new(10.0, egui::FontFamily::Name("Bold".into())),
                            TEXT_MUTED,
                        );
                        let mut cx = strip_rect.left() + 82.0;
                        for (inst_id, ver_lbl, idx) in info.quick_instances.iter().take(qp_count) {
                            let chip_r = Rect::from_min_size(Pos2::new(cx, strip_rect.top() + 3.0), Vec2::new(chip_w, 24.0));
                            let cresp = ui.interact(chip_r, Id::new("qp_chip").with(inst_id), Sense::click());
                            let is_cur = info.selected_instance_id == Some(inst_id.as_str());
                            let chov = ui.ctx().animate_bool_with_time(cresp.id.with("h"), cresp.hovered(), 0.11);
                            let cbg = if is_cur {
                                BG_SELECTED
                            } else {
                                lerp_color(Color32::TRANSPARENT, BG_HOVER, chov)
                            };
                            if cbg.a() > 0 {
                                ui.painter().rect_filled(chip_r, CornerRadius::same(6), cbg);
                            }
                            if is_cur {
                                ui.painter().rect_stroke(chip_r, CornerRadius::same(6), Stroke::new(1.0_f32, BORDER_HOVER), StrokeKind::Inside);
                            }
                            let thumb_r = Rect::from_min_size(Pos2::new(chip_r.left() + 4.0, chip_r.top() + 3.0), Vec2::splat(18.0));
                            if let Some(tex) = info.textures.and_then(|t| t.artwork_for_instance(*idx)) {
                                draw_rounded_texture(ui.painter(), thumb_r, tex, 4, Color32::WHITE);
                            } else {
                                ui.painter().rect_filled(thumb_r, CornerRadius::same(4), BG_HOVER);
                            }
                            ui.painter().text(
                                Pos2::new(thumb_r.right() + 5.0, chip_r.center().y),
                                egui::Align2::LEFT_CENTER,
                                ver_lbl,
                                FontId::new(11.0, egui::FontFamily::Name("SemiBold".into())),
                                if is_cur || cresp.hovered() { TEXT_PRIMARY } else { TEXT_SECONDARY },
                            );
                            if cresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                *quick_selected = Some(inst_id.clone());
                            }
                            cx += chip_w + 6.0;
                        }
                    }
                }
                ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                    if moon_win_btn(ui, 2).clicked() {
                        ui.ctx().send_viewport_cmd(egui::ViewportCommand::Close);
                    }
                    let is_max = ui.input(|i| i.viewport().maximized.unwrap_or(false));
                    if moon_win_btn(ui, 1).clicked() {
                        ui.ctx().send_viewport_cmd(egui::ViewportCommand::Maximized(!is_max));
                    }
                    if moon_win_btn(ui, 0).clicked() {
                        ui.ctx().send_viewport_cmd(egui::ViewportCommand::Minimized(true));
                    }
                    ui.add_space(6.0);

                    let (bell_rect, bell_resp) = ui.allocate_exact_size(Vec2::new(28.0, 26.0), Sense::click());
                    let bell_t = ui.ctx().animate_bool_with_time(bell_resp.id, bell_resp.hovered() || *open_notifications, 0.12);
                    if bell_t > 0.01 {
                        ui.painter().rect_filled(bell_rect, CornerRadius::same(6), BG_HOVER);
                    }
                    draw_bell_icon(
                        ui.painter(),
                        bell_rect.center(),
                        if *open_notifications || bell_resp.hovered() { TEXT_PRIMARY } else { TEXT_SECONDARY },
                        info.notifications_count > 0 || info.update_ver.is_some(),
                    );
                    if bell_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                        *open_notifications = !*open_notifications;
                    }

                    ui.add_space(4.0);

                    let acc_text = info.account_name.unwrap_or("Sign In");
                    let acc_resp = Frame::new()
                        .fill(BG_CARD_ELEVATED)
                        .stroke(Stroke::new(1.0_f32, BORDER_DEFAULT))
                        .corner_radius(CornerRadius::same(8))
                        .inner_margin(Margin::symmetric(10, 4))
                        .show(ui, |ui| {
                            ui.horizontal(|ui| {
                                if let Some(av) = info.account_avatar {
                                    ui.add(egui::Image::new(av).fit_to_exact_size(Vec2::splat(20.0)).corner_radius(4.0));
                                } else {
                                    let (r, _) = ui.allocate_exact_size(Vec2::splat(8.0), Sense::hover());
                                    let col = if info.account_name.is_some() { ACCENT_GREEN } else { TEXT_MUTED };
                                    ui.painter().circle_filled(r.center(), 3.5, col);
                                }
                                ui.label(
                                    RichText::new(acc_text)
                                        .font(FontId::new(13.0, egui::FontFamily::Name("SemiBold".into())))
                                        .color(TEXT_PRIMARY),
                                );
                            });
                        })
                        .response
                        .interact(Sense::click())
                        .on_hover_cursor(egui::CursorIcon::PointingHand);
                    if acc_resp.clicked() {
                        *open_accounts = true;
                    }

                    if info.active_downloads > 0 {
                        ui.add_space(4.0);
                        let dl_text = format!("{} syncing", info.active_downloads);
                        if moon_colored_button(
                            ui,
                            &dl_text,
                            BG_CARD_ELEVATED,
                            ACCENT_BLUE,
                            Vec2::new(72.0, 24.0),
                            11.5,
                        )
                        .clicked()
                        {
                            *open_downloads = true;
                        }
                    }
                });
            });
        });
    }
}

pub mod state {
    use std::collections::{HashMap, HashSet};
    use std::sync::Arc;
    use tokio::sync::mpsc;

    use crate::auth::types::{Account, DeviceCodeResponse};
    use crate::downloader::engine::DownloadProgress;
    use crate::events::{EventBus, LauncherEvent};
    use crate::instance::content::InstalledItem;
    use crate::instance::mod_porter::PortScanResult;
    use crate::instance::InstanceConfig;
    use crate::java::detector::JavaRuntime;
    use crate::launch::crash::CrashReportInfo;
    use crate::launch::types::{GameExitEvent, GameLogEvent, LaunchProgressEvent};
    use crate::profile::ProfileRegistryResponse;
    use crate::provider::types::{
        DependencyResolutionResult, ProjectDetails, ProjectType, ProjectVersion, SearchResult,
        SortOrder,
    };
    use crate::settings::LauncherSettings;
    use crate::updater::{UpdateInfo, UpdateProgress};
    use crate::version::MojangManifest;

    use super::textures::TextureCache;
    use super::widgets::{NavTab, Toast, ToastKind};

    #[derive(Debug, Clone)]
    pub struct DownloadItem {
        pub id: String,
        pub filename: String,
        pub downloaded_bytes: u64,
        pub total_bytes: u64,
        pub status: String,
    }

    pub enum UiMsg {
        InstancesLoaded(Result<Vec<InstanceConfig>, String>),
        AccountsLoaded { accounts: Vec<Account>, active: Option<Account> },
        SettingsLoaded(Result<LauncherSettings, String>),
        ProfilesLoaded(Result<ProfileRegistryResponse, String>),
        JavaLoaded(Vec<JavaRuntime>),
        ManifestLoaded(Result<MojangManifest, String>),
        SystemInfoLoaded(Result<serde_json::Value, String>),
        OnlineCountLoaded(Option<u32>),
        UpdateChecked(Result<UpdateInfo, String>),
        UpdateInstallFinished(Result<(), String>),
        InstanceCreated(Result<InstanceConfig, String>),
        InstanceFilesDownloaded(String, Result<(), String>),
        InstanceConfigSaved(Result<(), String>),
        InstanceDeleted(String, Result<(), String>),
        LaunchFinished(String, Result<u32, String>),
        ContentLoaded(String, Result<Vec<InstalledItem>, String>),
        SnapshotsLoaded(String, Result<Vec<String>, String>),
        PortScanned(Result<PortScanResult, String>),
        PortInstalled(Result<usize, String>),
        ModrinthSearched(Result<SearchResult, String>),
        ModrinthProjectLoaded(Result<ProjectDetails, String>),
        ModrinthVersionsLoaded(Result<Vec<ProjectVersion>, String>),
        ModrinthDepsResolved(Result<DependencyResolutionResult, String>),
        ModrinthInstalled(Result<(), String>),
        ModpackInstalled(Result<InstanceConfig, String>),
        MsLoginStarted(Result<DeviceCodeResponse, String>),
        MsLoginPolled(Result<Account, String>),
        AccountActionDone(Result<Account, String>),
        AccountRemoved(Result<(), String>),
        JavaInstalled(Result<JavaRuntime, String>),
        CrashReportsLoaded(String, Result<Vec<CrashReportInfo>, String>),
        CrashReportRead(String, Result<String, String>),
        LatestLogLoaded(String, Result<Vec<String>, String>),
        ProfileActionDone(Result<String, String>),
        BusEvent(LauncherEvent),
        Toast(ToastKind, String),
    }

    pub struct LauncherState {
        pub rt: Arc<tokio::runtime::Runtime>,
        pub event_bus: EventBus,
        pub tx: mpsc::UnboundedSender<UiMsg>,
        pub rx: mpsc::UnboundedReceiver<UiMsg>,
        pub textures: TextureCache,
        pub active_tab: NavTab,
        pub last_tab: NavTab,
        pub tab_fade_start: f64,
        pub prev_featured_art_idx: Option<usize>,
        pub cur_featured_art_idx: usize,
        pub featured_crossfade_t: f32,
        pub spotlight_idx: usize,
        pub spotlight_timer: f32,
        pub splash_start: Option<f64>,
        pub toasts: Vec<Toast>,
        pub next_toast_id: u64,
        pub instances: Vec<InstanceConfig>,
        pub selected_instance_id: Option<String>,
        pub config_instance_id: Option<String>,
        pub config_tab: usize,
        pub accounts: Vec<Account>,
        pub active_account: Option<Account>,
        pub settings: LauncherSettings,
        pub profiles: Option<ProfileRegistryResponse>,
        pub java_runtimes: Vec<JavaRuntime>,
        pub manifest: Option<MojangManifest>,
        pub system_info: Option<serde_json::Value>,
        pub online_count: Option<u32>,
        pub update_info: Option<UpdateInfo>,
        pub update_progress: Option<UpdateProgress>,
        pub updating_now: bool,
        pub running_instances: HashSet<String>,
        pub launch_progress: HashMap<String, LaunchProgressEvent>,
        pub game_logs: HashMap<String, Vec<String>>,
        pub downloads: HashMap<String, DownloadItem>,
        pub modal_create_instance: bool,
        pub modal_accounts: bool,
        pub modal_profiles: bool,
        pub modal_updater: bool,
        pub modal_mod_porter: bool,
        pub modal_project_details: bool,
        pub modal_deps: bool,
        pub modal_crash_report: bool,
        pub modal_notifications: bool,
        pub new_inst_name: String,
        pub new_inst_version: String,
        pub new_inst_loader: String,
        pub new_inst_show_snapshots: bool,
        pub creating_instance: bool,
        pub edit_cfg: Option<InstanceConfig>,
        pub content_items: Vec<InstalledItem>,
        pub content_category_filter: String,
        pub content_search: String,
        pub snapshots: Vec<String>,
        pub loading_content: bool,
        pub porter_source_id: String,
        pub porter_scan: Option<PortScanResult>,
        pub porter_scanning: bool,
        pub porter_installing: bool,
        pub porter_selected: HashSet<String>,
        pub mr_query: String,
        pub mr_type: ProjectType,
        pub mr_sub_tab: usize,
        pub mr_sort: SortOrder,
        pub mr_loader: String,
        pub mr_game_version: String,
        pub mr_installed_filter: String,
        pub mr_installed_search: String,
        pub mr_results: Option<SearchResult>,
        pub mr_loading: bool,
        pub mr_offset: u32,
        pub mr_selected_project: Option<ProjectDetails>,
        pub mr_project_versions: Vec<ProjectVersion>,
        pub mr_deps_result: Option<DependencyResolutionResult>,
        pub mr_installing: bool,
        pub offline_username: String,
        pub skin_fetch_username: String,
        pub ms_device_code: Option<DeviceCodeResponse>,
        pub ms_polling: bool,
        pub new_profile_name: String,
        pub console_instance_id: Option<String>,
        pub console_auto_scroll: bool,
        pub console_filter: String,
        pub crash_reports: Vec<CrashReportInfo>,
        pub active_crash_title: String,
        pub active_crash_body: String,
    }

    impl LauncherState {
        pub fn new(ctx: &egui::Context) -> Self {
            let rt = Arc::new(
                tokio::runtime::Builder::new_multi_thread()
                    .enable_all()
                    .build()
                    .expect("Failed to create tokio runtime"),
            );
            let event_bus = EventBus::new();
            let (tx, rx) = mpsc::unbounded_channel();
            let mut sub = event_bus.subscribe();
            let tx_bus = tx.clone();
            let ctx_bus = ctx.clone();
            rt.spawn(async move {
                while let Ok(ev) = sub.recv().await {
                    let _ = tx_bus.send(UiMsg::BusEvent(ev));
                    ctx_bus.request_repaint();
                }
            });

            let mut state = Self {
                rt, event_bus, tx, rx,
                textures: TextureCache::new(ctx),
                active_tab: NavTab::Home,
                last_tab: NavTab::Home,
                tab_fade_start: 0.0,
                prev_featured_art_idx: None,
                cur_featured_art_idx: 0,
                featured_crossfade_t: 1.0,
                spotlight_idx: 0,
                spotlight_timer: 0.0,
                splash_start: None,
                toasts: Vec::new(),
                next_toast_id: 1,
                instances: Vec::new(),
                selected_instance_id: None,
                config_instance_id: None,
                config_tab: 0,
                accounts: Vec::new(),
                active_account: None,
                settings: LauncherSettings::default(),
                profiles: None,
                java_runtimes: Vec::new(),
                manifest: None,
                system_info: None,
                online_count: None,
                update_info: None,
                update_progress: None,
                updating_now: false,
                running_instances: HashSet::new(),
                launch_progress: HashMap::new(),
                game_logs: HashMap::new(),
                downloads: HashMap::new(),
                modal_create_instance: false,
                modal_accounts: false,
                modal_profiles: false,
                modal_updater: false,
                modal_mod_porter: false,
                modal_project_details: false,
                modal_deps: false,
                modal_crash_report: false,
                modal_notifications: false,
                new_inst_name: "Moon Survival".to_string(),
                new_inst_version: "1.21.11".to_string(),
                new_inst_loader: "fabric".to_string(),
                new_inst_show_snapshots: false,
                creating_instance: false,
                edit_cfg: None,
                content_items: Vec::new(),
                content_category_filter: "all".to_string(),
                content_search: String::new(),
                snapshots: Vec::new(),
                loading_content: false,
                porter_source_id: String::new(),
                porter_scan: None,
                porter_scanning: false,
                porter_installing: false,
                porter_selected: HashSet::new(),
                mr_query: String::new(),
                mr_type: ProjectType::Mod,
                mr_sub_tab: 0,
                mr_sort: SortOrder::Downloads,
                mr_loader: "fabric".to_string(),
                mr_game_version: String::new(),
                mr_installed_filter: "all".to_string(),
                mr_installed_search: String::new(),
                mr_results: None,
                mr_loading: false,
                mr_offset: 0,
                mr_selected_project: None,
                mr_project_versions: Vec::new(),
                mr_deps_result: None,
                mr_installing: false,
                offline_username: String::new(),
                skin_fetch_username: String::new(),
                ms_device_code: None,
                ms_polling: false,
                new_profile_name: String::new(),
                console_instance_id: None,
                console_auto_scroll: true,
                console_filter: String::new(),
                crash_reports: Vec::new(),
                active_crash_title: String::new(),
                active_crash_body: String::new(),
            };
            state.refresh_all(ctx);
            state
        }

        pub fn push_toast(&mut self, ctx: &egui::Context, kind: ToastKind, msg: impl Into<String>) {
            let now = ctx.input(|i| i.time);
            let message = msg.into();
            // Deduplicate identical messages or rapid account-switch "Updated ..." toasts
            if message.starts_with("Updated ") {
                self.toasts.retain(|t| !t.message.starts_with("Updated "));
            } else {
                self.toasts.retain(|t| t.message != message);
            }
            if self.toasts.len() >= 3 {
                let excess = self.toasts.len() - 2;
                self.toasts.drain(0..excess);
            }
            let id = self.next_toast_id;
            self.next_toast_id += 1;
            let duration = match kind {
                ToastKind::Error => 4.2,
                ToastKind::Warning => 3.5,
                _ => 2.6,
            };
            self.toasts.push(Toast { id, message, kind, created_at: now, duration });
            ctx.request_repaint();
        }

        pub fn spawn<F>(&self, ctx: &egui::Context, fut: F)
        where
            F: std::future::Future<Output = ()> + Send + 'static,
        {
            let ctx_c = ctx.clone();
            self.rt.spawn(async move {
                fut.await;
                ctx_c.request_repaint();
            });
        }

        pub fn refresh_all(&mut self, ctx: &egui::Context) {
            self.load_instances(ctx);
            self.load_accounts(ctx);
            self.load_settings(ctx);
            self.load_profiles(ctx);
            self.load_java(ctx);
            self.load_manifest(ctx);
            self.load_system_info(ctx);
            self.check_updates(ctx);
            self.fetch_online_count(ctx);
            self.search_modrinth(ctx);
        }

        pub fn load_instances(&self, ctx: &egui::Context) {
            let tx = self.tx.clone();
            self.spawn(ctx, async move {
                let res = tokio::task::spawn_blocking(crate::instance::list_instances).await.unwrap_or_else(|e| Err(e.to_string()));
                let _ = tx.send(UiMsg::InstancesLoaded(res));
            });
        }

        pub fn load_accounts(&self, ctx: &egui::Context) {
            let tx = self.tx.clone();
            self.spawn(ctx, async move {
                let (accounts, active) = tokio::task::spawn_blocking(|| (crate::auth::auth_list_accounts(), crate::auth::auth_get_active_account())).await.unwrap_or_default();
                let _ = tx.send(UiMsg::AccountsLoaded { accounts, active });
            });
        }

        pub fn load_settings(&self, ctx: &egui::Context) {
            let tx = self.tx.clone();
            self.spawn(ctx, async move {
                let res = tokio::task::spawn_blocking(crate::settings::get_launcher_settings).await.unwrap_or_else(|e| Err(e.to_string()));
                let _ = tx.send(UiMsg::SettingsLoaded(res));
            });
        }

        pub fn load_profiles(&self, ctx: &egui::Context) {
            let tx = self.tx.clone();
            self.spawn(ctx, async move {
                let res = tokio::task::spawn_blocking(crate::profile::list_profiles).await.unwrap_or_else(|e| Err(e.to_string()));
                let _ = tx.send(UiMsg::ProfilesLoaded(res));
            });
        }

        pub fn load_java(&self, ctx: &egui::Context) {
            let tx = self.tx.clone();
            self.spawn(ctx, async move {
                let runtimes = tokio::task::spawn_blocking(crate::java::detect_java_runtimes).await.unwrap_or_default();
                let _ = tx.send(UiMsg::JavaLoaded(runtimes));
            });
        }

        pub fn load_manifest(&self, ctx: &egui::Context) {
            let tx = self.tx.clone();
            self.spawn(ctx, async move {
                let _ = tx.send(UiMsg::ManifestLoaded(crate::version::fetch_version_manifest().await));
            });
        }

        pub fn load_system_info(&self, ctx: &egui::Context) {
            let tx = self.tx.clone();
            self.spawn(ctx, async move {
                let res = tokio::task::spawn_blocking(crate::get_system_info).await.unwrap_or_else(|e| Err(e.to_string()));
                let _ = tx.send(UiMsg::SystemInfoLoaded(res));
            });
        }

        pub fn check_updates(&self, ctx: &egui::Context) {
            let tx = self.tx.clone();
            self.spawn(ctx, async move {
                let _ = tx.send(UiMsg::UpdateChecked(crate::updater::check_for_launcher_updates().await));
            });
        }

        pub fn fetch_online_count(&self, ctx: &egui::Context) {
            let tx = self.tx.clone();
            self.spawn(ctx, async move {
                let client = reqwest::Client::builder().timeout(std::time::Duration::from_secs(5)).build();
                let count = if let Ok(c) = client {
                    let url = option_env!("MOON_RELAY_URL")
                        .unwrap_or("https://gwkxxfovoudlfryovxxt.supabase.co/functions/v1/moon-api")
                        .trim_end_matches('/');
                    match c.get(format!("{}/api/presence/count", url)).send().await {
                        Ok(r) if r.status().is_success() => r.json::<serde_json::Value>().await.ok().and_then(|v| {
                            v["onlineCount"].as_u64()
                                .or_else(|| v["online"].as_u64())
                                .or_else(|| v["count"].as_u64())
                        }).map(|n| n as u32),
                        _ => None,
                    }
                } else { None };
                let _ = tx.send(UiMsg::OnlineCountLoaded(count));
            });
        }

        pub fn search_modrinth(&mut self, ctx: &egui::Context) {
            self.mr_loading = true;
            let tx = self.tx.clone();
            let query = if self.mr_query.trim().is_empty() { None } else { Some(self.mr_query.trim().to_string()) };
            let pt = Some(self.mr_type.clone());
            let gv = if self.mr_game_version.trim().is_empty() { None } else { Some(self.mr_game_version.trim().to_string()) };
            let loader = if self.mr_loader == "all" || self.mr_loader.is_empty() { None } else { Some(self.mr_loader.clone()) };
            let sort = Some(self.mr_sort.clone());
            let offset = Some(self.mr_offset);
            self.spawn(ctx, async move {
                let res = crate::provider::modrinth_search(crate::provider::types::SearchQuery {
                    query, project_type: pt, game_version: gv, loader, categories: None, sort, limit: Some(20), offset,
                }).await;
                let _ = tx.send(UiMsg::ModrinthSearched(res));
            });
        }

        pub fn launch_selected(&mut self, ctx: &egui::Context, id: String) {
            if self.running_instances.contains(&id) { return; }
            self.running_instances.insert(id.clone());
            if let Some(inst) = self.instances.iter().find(|i| i.id == id) {
                super::discord::set_playing(&inst.name, &inst.version, &inst.loader);
            }
            self.launch_progress.insert(id.clone(), LaunchProgressEvent {
                instance_id: id.clone(), step: "prepare".to_string(), message: "Preparing launch...".to_string(), progress: Some(0.05),
            });
            let bus = self.event_bus.clone();
            let tx = self.tx.clone();
            let id_c = id.clone();
            self.spawn(ctx, async move {
                let res = crate::launch::launch_instance(bus, id_c.clone()).await;
                let _ = tx.send(UiMsg::LaunchFinished(id_c, res));
            });
        }

        pub fn select_instance(&mut self, ctx: &egui::Context, id: String, refresh_modrinth: bool) {
            let changed = self.selected_instance_id.as_deref() != Some(id.as_str());
            if let Some(inst) = self.instances.iter().find(|i| i.id == id).cloned() {
                self.selected_instance_id = Some(id.clone());
                self.mr_game_version = inst.version.clone();
                if self.mr_sub_tab < 2 {
                    self.mr_loader = inst.loader.clone();
                }
                if changed {
                    self.content_items.clear();
                    self.snapshots.clear();
                    self.mr_offset = 0;
                    self.load_instance_content(ctx, id);
                    if refresh_modrinth {
                        self.search_modrinth(ctx);
                    }
                }
            }
        }

        pub fn load_instance_content(&mut self, ctx: &egui::Context, id: String) {
            self.loading_content = true;
            let tx = self.tx.clone();
            let id1 = id.clone();
            let id2 = id.clone();
            self.spawn(ctx, async move {
                let res = tokio::task::spawn_blocking(move || crate::instance::content_list_installed(id1)).await.unwrap_or_else(|e| Err(e.to_string()));
                let _ = tx.send(UiMsg::ContentLoaded(id.clone(), res));
                let snaps = tokio::task::spawn_blocking(move || crate::instance::content_list_snapshots(id2)).await.unwrap_or_else(|e| Err(e.to_string()));
                let _ = tx.send(UiMsg::SnapshotsLoaded(id, snaps));
            });
        }

        fn handle_bus_event(&mut self, ctx: &egui::Context, ev: LauncherEvent) {
            match ev.name.as_str() {
                "launch-progress" => {
                    if let Ok(lp) = serde_json::from_value::<LaunchProgressEvent>(ev.payload) {
                        self.launch_progress.insert(lp.instance_id.clone(), lp);
                    }
                }
                "game-log" => {
                    if let Ok(gl) = serde_json::from_value::<GameLogEvent>(ev.payload) {
                        let buf = self.game_logs.entry(gl.instance_id).or_default();
                        buf.push(gl.line);
                        if buf.len() > 2500 { let excess = buf.len() - 2500; buf.drain(0..excess); }
                    }
                }
                "game-exit" => {
                    if let Ok(ge) = serde_json::from_value::<GameExitEvent>(ev.payload) {
                        self.running_instances.remove(&ge.instance_id);
                        self.launch_progress.remove(&ge.instance_id);
                        if self.running_instances.is_empty() {
                            super::discord::set_idle();
                            ctx.send_viewport_cmd(egui::ViewportCommand::Visible(true));
                            ctx.send_viewport_cmd(egui::ViewportCommand::Focus);
                        }
                        if ge.exit_code != 0 {
                            self.push_toast(ctx, ToastKind::Warning, format!("Game exited with code {}. Check Console.", ge.exit_code));
                        }
                    }
                }
                "download://progress" => {
                    if let Ok(dp) = serde_json::from_value::<DownloadProgress>(ev.payload) {
                        self.downloads.insert(dp.current_file.clone(), DownloadItem {
                            id: dp.current_file.clone(), filename: dp.current_file, downloaded_bytes: dp.downloaded_bytes, total_bytes: dp.total_bytes, status: dp.status,
                        });
                    }
                }
                "update-download-progress" => {
                    if let Ok(up) = serde_json::from_value::<UpdateProgress>(ev.payload) {
                        self.update_progress = Some(up);
                    }
                }
                "launcher-window-minimize" => ctx.send_viewport_cmd(egui::ViewportCommand::Minimized(true)),
                "launcher-window-restore" => {
                    ctx.send_viewport_cmd(egui::ViewportCommand::Visible(true));
                    ctx.send_viewport_cmd(egui::ViewportCommand::Minimized(false));
                    ctx.send_viewport_cmd(egui::ViewportCommand::WindowLevel(egui::WindowLevel::AlwaysOnTop));
                    ctx.send_viewport_cmd(egui::ViewportCommand::Focus);
                    ctx.send_viewport_cmd(egui::ViewportCommand::WindowLevel(egui::WindowLevel::Normal));
                }
                _ => {}
            }
        }

        pub fn poll_async(&mut self, ctx: &egui::Context) {
            self.textures.poll(ctx);
            while let Ok(msg) = self.rx.try_recv() {
                match msg {
                    UiMsg::InstancesLoaded(res) => match res {
                        Ok(list) => {
                            for inst in &list {
                                if crate::launch::is_instance_running(inst.id.clone()) {
                                    self.running_instances.insert(inst.id.clone());
                                }
                            }
                            self.instances = list;
                            if self.selected_instance_id.is_none() || !self.instances.iter().any(|i| Some(&i.id) == self.selected_instance_id.as_ref()) {
                                self.selected_instance_id = self.instances.first().map(|i| i.id.clone());
                            }
                            if let Some(sid) = self.selected_instance_id.clone() {
                                if let Some(inst) = self.instances.iter().find(|i| i.id == sid) {
                                    if self.mr_game_version.is_empty() {
                                        self.mr_game_version = inst.version.clone();
                                    }
                                    if self.mr_loader.is_empty() {
                                        self.mr_loader = inst.loader.clone();
                                    }
                                }
                                self.load_instance_content(ctx, sid);
                            }
                            if self.console_instance_id.is_none() {
                                self.console_instance_id = self.selected_instance_id.clone();
                            }
                        }
                        Err(e) => self.push_toast(ctx, ToastKind::Error, e),
                    },
                    UiMsg::AccountsLoaded { accounts, active } => {
                        self.accounts = accounts;
                        self.active_account = active;
                    }
                    UiMsg::SettingsLoaded(Ok(s)) => self.settings = s,
                    UiMsg::SettingsLoaded(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::ProfilesLoaded(Ok(p)) => self.profiles = Some(p),
                    UiMsg::ProfilesLoaded(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::JavaLoaded(r) => self.java_runtimes = r,
                    UiMsg::ManifestLoaded(Ok(m)) => {
                        if self.new_inst_version.is_empty() { self.new_inst_version = m.latest.release.clone(); }
                        self.manifest = Some(m);
                    }
                    UiMsg::ManifestLoaded(Err(_)) => {}
                    UiMsg::SystemInfoLoaded(Ok(info)) => self.system_info = Some(info),
                    UiMsg::SystemInfoLoaded(Err(_)) => {}
                    UiMsg::OnlineCountLoaded(c) => self.online_count = c,
                    UiMsg::UpdateChecked(Ok(info)) => {
                        if info.available { self.push_toast(ctx, ToastKind::Info, format!("Update v{} is available!", info.latest_version)); }
                        self.update_info = Some(info);
                    }
                    UiMsg::UpdateChecked(Err(_)) => {}
                    UiMsg::UpdateInstallFinished(res) => {
                        self.updating_now = false;
                        match res {
                            Ok(()) => self.push_toast(ctx, ToastKind::Success, "Installer launched."),
                            Err(e) => self.push_toast(ctx, ToastKind::Error, e),
                        }
                    }
                    UiMsg::InstanceCreated(res) => {
                        self.creating_instance = false;
                        match res {
                            Ok(inst) => {
                                let id = inst.id.clone();
                                self.selected_instance_id = Some(id.clone());
                                self.modal_create_instance = false;
                                self.push_toast(ctx, ToastKind::Success, format!("Created '{}' - downloading files...", inst.name));
                                self.load_instances(ctx);
                                let bus = self.event_bus.clone();
                                let tx = self.tx.clone();
                                self.spawn(ctx, async move {
                                    let d = crate::instance::download_instance_files(bus, id.clone()).await;
                                    let _ = tx.send(UiMsg::InstanceFilesDownloaded(id, d));
                                });
                            }
                            Err(e) => self.push_toast(ctx, ToastKind::Error, e),
                        }
                    }
                    UiMsg::InstanceFilesDownloaded(_, Ok(())) => self.push_toast(ctx, ToastKind::Success, "Instance files ready!"),
                    UiMsg::InstanceFilesDownloaded(_, Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::InstanceConfigSaved(Ok(())) => { self.push_toast(ctx, ToastKind::Success, "Instance settings saved."); self.load_instances(ctx); }
                    UiMsg::InstanceConfigSaved(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::InstanceDeleted(id, Ok(())) => {
                        if self.config_instance_id.as_deref() == Some(id.as_str()) {
                            self.config_instance_id = None;
                            self.edit_cfg = None;
                        }
                        self.push_toast(ctx, ToastKind::Success, "Instance deleted.");
                        self.load_instances(ctx);
                    }
                    UiMsg::InstanceDeleted(_, Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::LaunchFinished(id, Ok(pid)) => {
                        self.launch_progress.remove(&id);
                        self.push_toast(ctx, ToastKind::Success, format!("Minecraft launched (PID {})", pid));
                        ctx.send_viewport_cmd(egui::ViewportCommand::Visible(false));
                    }
                    UiMsg::LaunchFinished(id, Err(e)) => {
                        self.running_instances.remove(&id);
                        self.launch_progress.remove(&id);
                        self.push_toast(ctx, ToastKind::Error, format!("Launch failed: {}", e));
                    }
                    UiMsg::ContentLoaded(id, res) => {
                        let matches_active = self.selected_instance_id.as_deref() == Some(id.as_str())
                            || self.config_instance_id.as_deref() == Some(id.as_str());
                        if matches_active {
                            self.loading_content = false;
                            match res {
                                Ok(items) => self.content_items = items,
                                Err(e) => self.push_toast(ctx, ToastKind::Error, e),
                            }
                        }
                    }
                    UiMsg::SnapshotsLoaded(id, Ok(s)) => {
                        if self.selected_instance_id.as_deref() == Some(id.as_str())
                            || self.config_instance_id.as_deref() == Some(id.as_str())
                        {
                            self.snapshots = s;
                        }
                    }
                    UiMsg::SnapshotsLoaded(_, Err(_)) => {}
                    UiMsg::PortScanned(res) => {
                        self.porter_scanning = false;
                        match res {
                            Ok(scan) => {
                                self.porter_selected = scan.mods.iter().filter(|m| m.status == "ready").map(|m| m.source_filename.clone()).collect();
                                self.porter_scan = Some(scan);
                            }
                            Err(e) => self.push_toast(ctx, ToastKind::Error, e),
                        }
                    }
                    UiMsg::PortInstalled(res) => {
                        self.porter_installing = false;
                        match res {
                            Ok(c) => {
                                self.modal_mod_porter = false;
                                self.push_toast(ctx, ToastKind::Success, format!("Ported {} mods!", c));
                                if let Some(id) = self.config_instance_id.clone() { self.load_instance_content(ctx, id); }
                            }
                            Err(e) => self.push_toast(ctx, ToastKind::Error, e),
                        }
                    }
                    UiMsg::ModrinthSearched(res) => {
                        self.mr_loading = false;
                        match res { Ok(r) => self.mr_results = Some(r), Err(e) => self.push_toast(ctx, ToastKind::Error, e) }
                    }
                    UiMsg::ModrinthProjectLoaded(Ok(p)) => { self.mr_selected_project = Some(p); self.modal_project_details = true; }
                    UiMsg::ModrinthProjectLoaded(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::ModrinthVersionsLoaded(Ok(v)) => self.mr_project_versions = v,
                    UiMsg::ModrinthVersionsLoaded(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::ModrinthDepsResolved(Ok(d)) => { self.mr_deps_result = Some(d); self.modal_deps = true; }
                    UiMsg::ModrinthDepsResolved(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::ModrinthInstalled(res) => {
                        self.mr_installing = false;
                        self.modal_deps = false;
                        match res {
                            Ok(()) => {
                                self.push_toast(ctx, ToastKind::Success, "Installed successfully!");
                                let target = self.config_instance_id.clone().or_else(|| self.selected_instance_id.clone());
                                if let Some(id) = target {
                                    self.load_instance_content(ctx, id);
                                }
                            }
                            Err(e) => self.push_toast(ctx, ToastKind::Error, e),
                        }
                    }
                    UiMsg::ModpackInstalled(res) => {
                        self.mr_installing = false;
                        match res {
                            Ok(inst) => {
                                self.modal_project_details = false;
                                self.push_toast(ctx, ToastKind::Success, format!("Modpack '{}' installed!", inst.name));
                                self.load_instances(ctx);
                            }
                            Err(e) => self.push_toast(ctx, ToastKind::Error, e),
                        }
                    }
                    UiMsg::MsLoginStarted(Ok(dc)) => {
                        let code = dc.device_code.clone();
                        self.ms_device_code = Some(dc);
                        self.ms_polling = true;
                        let tx = self.tx.clone();
                        self.spawn(ctx, async move {
                            let _ = tx.send(UiMsg::MsLoginPolled(crate::auth::auth_poll_microsoft_login(code).await));
                        });
                    }
                    UiMsg::MsLoginStarted(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::MsLoginPolled(res) => {
                        self.ms_polling = false;
                        match res {
                            Ok(acc) => {
                                self.ms_device_code = None;
                                self.push_toast(ctx, ToastKind::Success, format!("Signed in as {}", acc.username));
                                self.load_accounts(ctx);
                            }
                            Err(e) => self.push_toast(ctx, ToastKind::Error, e),
                        }
                    }
                    UiMsg::AccountActionDone(Ok(acc)) => { self.push_toast(ctx, ToastKind::Success, format!("Updated {}", acc.username)); self.load_accounts(ctx); }
                    UiMsg::AccountActionDone(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::AccountRemoved(Ok(())) => { self.push_toast(ctx, ToastKind::Info, "Account removed."); self.load_accounts(ctx); }
                    UiMsg::AccountRemoved(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::JavaInstalled(Ok(jr)) => { self.push_toast(ctx, ToastKind::Success, format!("Installed Java {}!", jr.major_version)); self.load_java(ctx); }
                    UiMsg::JavaInstalled(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::CrashReportsLoaded(_, Ok(l)) => self.crash_reports = l,
                    UiMsg::CrashReportsLoaded(_, Err(_)) => {}
                    UiMsg::CrashReportRead(title, Ok(body)) => { self.active_crash_title = title; self.active_crash_body = body; self.modal_crash_report = true; }
                    UiMsg::CrashReportRead(_, Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::LatestLogLoaded(id, Ok(lines)) => { self.game_logs.insert(id, lines); }
                    UiMsg::LatestLogLoaded(_, Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::ProfileActionDone(Ok(m)) => { self.push_toast(ctx, ToastKind::Success, m); self.refresh_all(ctx); }
                    UiMsg::ProfileActionDone(Err(e)) => self.push_toast(ctx, ToastKind::Error, e),
                    UiMsg::Toast(k, m) => self.push_toast(ctx, k, m),
                    UiMsg::BusEvent(ev) => self.handle_bus_event(ctx, ev),
                }
            }
        }
    }
}

pub mod views_home {
    use egui::{
        Align, Color32, CornerRadius, FontId, Frame, Id, Margin, Pos2, Rect, RichText, Sense,
        Stroke, StrokeKind, Ui, Vec2,
    };

    use super::state::LauncherState;
    use super::theme::{
        ease_out_cubic, font_hero, font_section, lerp_color, smooth_exp, ACCENT_BLUE,
        ACCENT_CRIMSON, ACCENT_GOLD, ACCENT_GREEN, ACCENT_GREEN_DARK, ACCENT_SILVER, ACCENT_WHITE,
        BG_CARD, BG_CARD_ELEVATED, BG_HOVER, BG_SELECTED, BORDER_DEFAULT, BORDER_HOVER,
        BORDER_SELECTED, RADIUS_BUTTON, RADIUS_CARD, TEXT_MUTED, TEXT_PRIMARY, TEXT_SECONDARY,
    };
    use super::widgets::{
        draw_card_shadow, draw_cover_image_zoomed, draw_live_dot, draw_masked_featured_artwork,
        moon_colored_button, moon_launch_button, moon_primary_button, moon_progress_bar,
        moon_secondary_button, NavTab, ToastKind,
    };

    fn update_featured_artwork_state(ui: &Ui, state: &mut LauncherState, selected_id: Option<&str>) {
        let target_idx = selected_id
            .and_then(|sid| state.instances.iter().position(|i| i.id == sid))
            .unwrap_or(0);
        if target_idx != state.cur_featured_art_idx {
            state.prev_featured_art_idx = Some(state.cur_featured_art_idx);
            state.cur_featured_art_idx = target_idx;
            state.featured_crossfade_t = 0.0;
        }
        if state.featured_crossfade_t < 0.999 {
            let dt = ui.ctx().input(|i| i.unstable_dt).min(0.05);
            state.featured_crossfade_t = smooth_exp(state.featured_crossfade_t, 1.0, dt, 10.0);
            ui.ctx().request_repaint();
        } else {
            state.featured_crossfade_t = 1.0;
        }
    }

    pub fn draw_home(ui: &mut Ui, state: &mut LauncherState) {
        let ctx = ui.ctx().clone();
        let avail_h = ui.available_height();
        let hero_height = (avail_h * 0.43).clamp(258.0, 336.0);

        egui::ScrollArea::vertical()
            .auto_shrink([false, false])
            .show(ui, |ui| {
                let selected_inst = state
                    .instances
                    .iter()
                    .find(|i| Some(&i.id) == state.selected_instance_id.as_ref())
                    .cloned();
                update_featured_artwork_state(ui, state, selected_inst.as_ref().map(|i| i.id.as_str()));

                let (hero_rect, _) = ui.allocate_exact_size(
                    Vec2::new(ui.available_width(), hero_height),
                    Sense::hover(),
                );
                let parallax = Vec2::ZERO;

                let hero_bg = BG_CARD;
                draw_card_shadow(ui.painter(), hero_rect, 0.35, RADIUS_CARD, ACCENT_WHITE);
                ui.painter().rect_filled(hero_rect, CornerRadius::same(RADIUS_CARD), hero_bg);

                let cur_tex = state
                    .textures
                    .artwork_for_instance(state.cur_featured_art_idx)
                    .or(state.textures.hero_art.as_ref());
                let prev_tex = state
                    .prev_featured_art_idx
                    .and_then(|idx| state.textures.artwork_for_instance(idx));
                draw_masked_featured_artwork(
                    ui,
                    hero_rect,
                    cur_tex,
                    prev_tex,
                    state.featured_crossfade_t,
                    parallax,
                    hero_bg,
                );
                super::widgets::draw_liquid_glass_bevel(ui.painter(), hero_rect, RADIUS_CARD, 0.35);
                super::widgets::draw_snow_cap(ui.painter(), hero_rect, 0);

                // Subtle centered Lunar-inspired split Launch CTA floating over full-bleed artwork
                if let Some(inst) = selected_inst {
                    let is_running = state.running_instances.contains(&inst.id);
                    let prog = state.launch_progress.get(&inst.id).cloned();

                    let btn_w = 296.0_f32.min(hero_rect.width() - 48.0);
                    let btn_h = 66.0_f32;
                    let chev_w = 46.0_f32;
                    let split_rect = Rect::from_center_size(
                        Pos2::new(hero_rect.center().x, hero_rect.bottom() - btn_h * 0.5 - 32.0),
                        Vec2::new(btn_w, btn_h),
                    );
                    let main_rect = Rect::from_min_max(split_rect.min, Pos2::new(split_rect.right() - chev_w, split_rect.bottom()));
                    let chev_rect = Rect::from_min_max(Pos2::new(main_rect.right(), split_rect.top()), split_rect.max);

                    let main_resp = ui.interact(main_rect, Id::new("hero_launch_main"), Sense::click());
                    let chev_resp = ui.interact(chev_rect, Id::new("hero_launch_chev"), Sense::click());
                    let hov_t = ui.ctx().animate_bool_with_time(Id::new("hero_split_h"), main_resp.hovered() || chev_resp.hovered(), 0.14);
                    let press_t = ui.ctx().animate_bool_with_time(Id::new("hero_split_p"), main_resp.is_pointer_button_down_on(), 0.08);
                    let draw_split = split_rect
                        .translate(Vec2::new(0.0, -2.0 * hov_t + 1.2 * press_t))
                        .scale_from_center(1.0 - press_t * 0.018);

                    let base_col = if is_running { ACCENT_CRIMSON } else { ACCENT_GREEN_DARK };
                    let hov_col = if is_running { Color32::from_rgb(239, 68, 68) } else { ACCENT_GREEN };
                    let fill_col = lerp_color(base_col, hov_col, hov_t);

                    // Subtle tight ambient drop shadow under emerald CTA
                    let glow_col = if is_running { ACCENT_CRIMSON } else { ACCENT_GREEN };
                    ui.painter().rect_filled(
                        draw_split.translate(Vec2::new(0.0, 4.0)),
                        CornerRadius::same(12),
                        Color32::from_rgba_unmultiplied(glow_col.r(), glow_col.g(), glow_col.b(), (38.0 + hov_t * 32.0) as u8),
                    );
                    ui.painter().rect_filled(draw_split, CornerRadius::same(12), fill_col);

                    // Animated diagonal satin shimmer sweep strictly inset inside rounded corners
                    if !is_running {
                        let t_s = ui.input(|i| i.time) as f32;
                        let cycle = (t_s * 0.38) % 1.0;
                        let corner_pad = 14.0_f32;
                        let inner_clip = Rect::from_min_max(
                            Pos2::new(draw_split.left() + corner_pad, draw_split.top()),
                            Pos2::new(draw_split.right() - corner_pad, draw_split.bottom()),
                        );
                        if cycle < 0.45 && inner_clip.width() > 24.0 {
                            let sweep = (cycle / 0.45) * 1.4 - 0.2;
                            let sx = inner_clip.left() + inner_clip.width() * sweep;
                            let sw = 44.0_f32.min(inner_clip.width() * 0.35);
                            let edge_fade = (sweep.min(1.0 - sweep) * 4.5).clamp(0.0, 1.0);
                            let a_mid = (edge_fade * (52.0 + hov_t * 36.0)) as u8;
                            let p_sh = ui.painter_at(inner_clip);
                            let mut m = egui::Mesh::default();
                            let c0 = Color32::from_rgba_unmultiplied(255, 255, 255, 0);
                            let c1 = Color32::from_rgba_unmultiplied(255, 255, 255, a_mid);
                            let skew = 22.0_f32;
                            m.colored_vertex(Pos2::new(sx - sw, inner_clip.top()), c0);
                            m.colored_vertex(Pos2::new(sx, inner_clip.top()), c1);
                            m.colored_vertex(Pos2::new(sx + sw, inner_clip.top()), c0);
                            m.colored_vertex(Pos2::new(sx - sw - skew, inner_clip.bottom()), c0);
                            m.colored_vertex(Pos2::new(sx - skew, inner_clip.bottom()), c1);
                            m.colored_vertex(Pos2::new(sx + sw - skew, inner_clip.bottom()), c0);
                            m.add_triangle(0, 1, 4);
                            m.add_triangle(0, 4, 3);
                            m.add_triangle(1, 2, 5);
                            m.add_triangle(1, 5, 4);
                            p_sh.add(egui::Shape::mesh(m));
                        }
                        ui.ctx().request_repaint();
                    }

                    // Divider between Launch text and dropdown chevron
                    let div_x = draw_split.right() - chev_w;
                    ui.painter().line_segment(
                        [Pos2::new(div_x, draw_split.top() + 14.0), Pos2::new(div_x, draw_split.bottom() - 14.0)],
                        Stroke::new(1.25_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 70)),
                    );

                    let main_cx = (draw_split.left() + div_x) * 0.5;
                    let title_txt = if is_running {
                        "STOP SESSION".to_string()
                    } else {
                        format!("LAUNCH {}", inst.version)
                    };
                    ui.painter().text(
                        Pos2::new(main_cx, draw_split.center().y - 8.0),
                        egui::Align2::CENTER_CENTER,
                        &title_txt,
                        FontId::new(21.0, egui::FontFamily::Name("Display".into())),
                        Color32::WHITE,
                    );
                    let sub_txt = if is_running {
                        "\u{25CF}  game running"
                    } else if let Some(ref lp) = prog {
                        lp.message.as_str()
                    } else {
                        "\u{25CF}  ready to launch"
                    };
                    ui.painter().text(
                        Pos2::new(main_cx, draw_split.center().y + 15.0),
                        egui::Align2::CENTER_CENTER,
                        sub_txt,
                        FontId::new(11.5, egui::FontFamily::Name("Medium".into())),
                        Color32::from_rgba_unmultiplied(255, 255, 255, 222),
                    );

                    // Dropdown chevron (v)
                    let cc = Pos2::new((div_x + draw_split.right()) * 0.5, draw_split.center().y);
                    ui.painter().add(egui::Shape::line(
                        vec![cc + Vec2::new(-5.5, -2.5), cc + Vec2::new(0.0, 3.5), cc + Vec2::new(5.5, -2.5)],
                        Stroke::new(2.0_f32, Color32::WHITE),
                    ));

                    if main_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                        if is_running {
                            let id = inst.id.clone();
                            let _ = crate::launch::kill_instance(id.clone());
                            state.running_instances.remove(&id);
                            state.launch_progress.remove(&id);
                            state.push_toast(&ctx, ToastKind::Info, "Game terminated.");
                        } else if state.active_account.is_none() {
                            state.active_tab = NavTab::Accounts;
                            state.push_toast(&ctx, ToastKind::Warning, "Please sign in first.");
                        } else {
                            let rocket_now = ui.input(|i| i.time);
                            ui.ctx().data_mut(|d| d.insert_temp(Id::new("hero_rocket_t0"), rocket_now));
                            state.launch_selected(&ctx, inst.id.clone());
                        }
                    }

                    // Rocket launch flight animation when clicking LAUNCH
                    let r_start: Option<f64> = ui.ctx().data_mut(|d| d.get_temp(Id::new("hero_rocket_t0")));
                    if let Some(t0) = r_start {
                        let age = (ui.input(|i| i.time) - t0) as f32;
                        if age >= 0.0 && age < 1.6 {
                            let p = (age / 1.6).clamp(0.0, 1.0);
                            let ease_y = p * p * (1.2 + 0.8 * p);
                            let rx = split_rect.center().x + (age * 28.0).sin() * (1.5 * (1.0 - p));
                            let ry = split_rect.top() + 18.0 - ease_y * (hero_rect.height() + 90.0);
                            let alpha = ((1.0 - (p - 0.65).max(0.0) / 0.35) * 255.0).clamp(0.0, 255.0) as u8;
                            let p_rk = ui.painter_at(hero_rect);
                            // Smoke puffs trail
                            for k in 0..8 {
                                let kf = k as f32;
                                let py_s = ry + 26.0 + kf * 13.0;
                                if py_s > hero_rect.top() && py_s < hero_rect.bottom() {
                                    let sa = ((1.0 - kf / 8.0) * 120.0 * (alpha as f32 / 255.0)) as u8;
                                    let sx_j = ((age * 9.0 + kf * 2.1).sin()) * (3.5 + kf * 1.1);
                                    p_rk.circle_filled(
                                        Pos2::new(rx + sx_j, py_s),
                                        4.0 + kf * 1.5,
                                        Color32::from_rgba_unmultiplied(235, 242, 255, sa),
                                    );
                                }
                            }
                            let c = Pos2::new(rx, ry);
                            // Flickering flame exhaust
                            let fl = 14.0 + (age * 45.0).sin() * 5.0;
                            p_rk.add(egui::Shape::convex_polygon(
                                vec![c + Vec2::new(-6.0, 14.0), c + Vec2::new(6.0, 14.0), c + Vec2::new(0.0, 14.0 + fl)],
                                Color32::from_rgba_unmultiplied(255, 168, 48, alpha),
                                Stroke::NONE,
                            ));
                            p_rk.add(egui::Shape::convex_polygon(
                                vec![c + Vec2::new(-3.2, 14.0), c + Vec2::new(3.2, 14.0), c + Vec2::new(0.0, 14.0 + fl * 0.6)],
                                Color32::from_rgba_unmultiplied(255, 246, 196, alpha),
                                Stroke::NONE,
                            ));
                            // Swept fins
                            let fin_c = Color32::from_rgba_unmultiplied(239, 68, 68, alpha);
                            p_rk.add(egui::Shape::convex_polygon(
                                vec![c + Vec2::new(-8.0, 4.0), c + Vec2::new(-16.0, 15.0), c + Vec2::new(-7.0, 14.0)],
                                fin_c,
                                Stroke::NONE,
                            ));
                            p_rk.add(egui::Shape::convex_polygon(
                                vec![c + Vec2::new(8.0, 4.0), c + Vec2::new(16.0, 15.0), c + Vec2::new(7.0, 14.0)],
                                fin_c,
                                Stroke::NONE,
                            ));
                            // White fuselage + nose cone
                            let hull = Color32::from_rgba_unmultiplied(248, 250, 255, alpha);
                            p_rk.rect_filled(Rect::from_center_size(c + Vec2::new(0.0, 2.0), Vec2::new(16.0, 24.0)), CornerRadius::same(5), hull);
                            p_rk.add(egui::Shape::convex_polygon(
                                vec![c + Vec2::new(-8.0, -8.0), c + Vec2::new(8.0, -8.0), c + Vec2::new(0.0, -24.0)],
                                hull,
                                Stroke::NONE,
                            ));
                            // Cyan porthole window
                            p_rk.circle_filled(c + Vec2::new(0.0, -1.0), 4.2, Color32::from_rgba_unmultiplied(16, 185, 129, alpha));
                            p_rk.circle_filled(c + Vec2::new(0.0, -1.0), 2.8, Color32::from_rgba_unmultiplied(56, 224, 248, alpha));
                            ui.ctx().request_repaint();
                        } else {
                            ui.ctx().data_mut(|d| d.remove::<f64>(Id::new("hero_rocket_t0")));
                        }
                    }

                    // Instance switcher popup anchored below chevron
                    let dd_key = Id::new("hero_split_dd_open");
                    let is_dd_open: bool = ui.ctx().data_mut(|d| d.get_temp(dd_key).unwrap_or(false));
                    if chev_resp.clone().on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                        ui.ctx().data_mut(|d| d.insert_temp(dd_key, !is_dd_open));
                    }
                    if is_dd_open && !state.instances.is_empty() {
                        let menu_pos = Pos2::new(split_rect.left(), split_rect.bottom() + 6.0);
                        let area = egui::Area::new(Id::new("hero_split_dd_area"))
                            .order(egui::Order::Tooltip)
                            .fixed_pos(menu_pos)
                            .show(&ctx, |ui| {
                                Frame::new()
                                    .fill(BG_CARD_ELEVATED)
                                    .stroke(Stroke::new(1.5_f32, BORDER_HOVER))
                                    .shadow(egui::Shadow {
                                        offset: [0, 12],
                                        blur: 28,
                                        spread: 0,
                                        color: Color32::from_rgba_unmultiplied(0, 0, 0, 210),
                                    })
                                    .corner_radius(CornerRadius::same(10))
                                    .inner_margin(Margin::same(6))
                                    .show(ui, |ui| {
                                        ui.set_width(btn_w - 12.0);
                                        for item in state.instances.clone() {
                                            let is_cur = item.id == inst.id;
                                            let (rr, rresp) = ui.allocate_exact_size(Vec2::new(btn_w - 12.0, 32.0), Sense::click());
                                            if rresp.hovered() || is_cur {
                                                ui.painter().rect_filled(rr, CornerRadius::same(6), if is_cur { BG_SELECTED } else { BG_HOVER });
                                            }
                                            ui.painter().text(
                                                Pos2::new(rr.left() + 10.0, rr.center().y),
                                                egui::Align2::LEFT_CENTER,
                                                &item.name,
                                                FontId::new(12.5, egui::FontFamily::Name("SemiBold".into())),
                                                TEXT_PRIMARY,
                                            );
                                            if is_cur {
                                                ui.painter().circle_filled(Pos2::new(rr.right() - 12.0, rr.center().y), 3.0, ACCENT_GREEN);
                                            }
                                            if rresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                                state.select_instance(&ctx, item.id, state.mr_results.is_some());
                                                ui.ctx().data_mut(|d| d.insert_temp(dd_key, false));
                                            }
                                        }
                                    });
                            });
                        if ui.input(|i| i.pointer.any_pressed())
                            && !chev_resp.hovered()
                            && !ui.input(|i| i.pointer.latest_pos().map_or(false, |p| area.response.rect.contains(p)))
                        {
                            ui.ctx().data_mut(|d| d.insert_temp(dd_key, false));
                        }
                    }

                    if let Some(lp) = prog {
                        let bar_outer = Rect::from_center_size(
                            Pos2::new(split_rect.center().x, (split_rect.bottom() + 14.0).min(hero_rect.bottom() - 10.0)),
                            Vec2::new(btn_w, 12.0),
                        );
                        ui.painter().rect_filled(
                            bar_outer,
                            CornerRadius::same(6),
                            Color32::from_rgba_unmultiplied(12, 14, 18, 215),
                        );
                        ui.painter().rect_stroke(
                            bar_outer,
                            CornerRadius::same(6),
                            Stroke::new(1.0_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 32)),
                            StrokeKind::Inside,
                        );
                        let inner_bar = bar_outer.shrink2(Vec2::new(4.0, 3.5));
                        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(inner_bar), |ui| {
                            moon_progress_bar(ui, lp.progress.unwrap_or(0.35), inner_bar.height(), ACCENT_GREEN);
                        });
                    }
                } else {
                    let empty_r = Rect::from_center_size(hero_rect.center(), Vec2::new(360.0, 120.0));
                    ui.allocate_new_ui(egui::UiBuilder::new().max_rect(empty_r), |ui| {
                        ui.vertical_centered(|ui| {
                            ui.label(RichText::new("Moon Launcher").font(font_hero(34.0)).color(TEXT_PRIMARY));
                            ui.add_space(10.0);
                            if moon_primary_button(ui, "+ Create Instance", Vec2::new(182.0, 42.0)).clicked() {
                                state.modal_create_instance = true;
                            }
                        });
                    });
                }
                ui.advance_cursor_after_rect(hero_rect);

                ui.add_space(14.0);
                // Clean 2-column content grid matching approved concept:
                // Left (~69%): YOUR LIBRARY instance tiles | Right (~31%): CLIENT STATUS + SPOTLIGHT
                let total_w = ui.available_width();
                if total_w >= 900.0 {
                    let right_w = 312.0_f32;
                    let left_w = (total_w - right_w - 14.0).max(520.0);
                    let grid_h = 312.0_f32;
                    let grid_rect = Rect::from_min_size(ui.cursor().min, Vec2::new(total_w, grid_h));
                    let left_rect = Rect::from_min_size(grid_rect.min, Vec2::new(left_w, grid_h));
                    let right_rect = Rect::from_min_size(
                        Pos2::new(left_rect.right() + 14.0, grid_rect.top()),
                        Vec2::new(right_w, grid_h),
                    );
                    ui.allocate_new_ui(egui::UiBuilder::new().max_rect(left_rect), |ui| {
                        ui.set_width(left_w);
                        draw_library_section(ui, state, &ctx);
                    });
                    ui.allocate_new_ui(egui::UiBuilder::new().max_rect(right_rect), |ui| {
                        ui.set_width(right_w);
                        ui.vertical(|ui| {
                            draw_client_status_card(ui, state, &ctx, right_w, 152.0);
                            ui.add_space(12.0);
                            draw_spotlight_card(ui, state, right_w, 146.0);
                        });
                    });
                    ui.advance_cursor_after_rect(grid_rect);
                } else {
                    draw_library_section(ui, state, &ctx);
                    ui.add_space(12.0);
                    draw_home_spotlight_and_overview(ui, state, &ctx);
                }
                ui.add_space(10.0);
            });
    }

    fn draw_home_spotlight_and_overview(ui: &mut Ui, state: &mut LauncherState, ctx: &egui::Context) {
        let dt = ui.input(|i| i.unstable_dt).min(0.05);
        state.spotlight_timer += dt;
        if state.spotlight_timer >= 6.0 {
            state.spotlight_timer = 0.0;
            state.spotlight_idx = (state.spotlight_idx + 1) % 3;
        }
        let focused = ui.ctx().input(|i| i.viewport().focused.unwrap_or(true));
        ui.ctx().request_repaint_after(std::time::Duration::from_millis(if focused { 33 } else { 500 }));

        let total_w = ui.available_width();
        let panel_h = 166.0;
        if total_w >= 860.0 {
            let left_w = ((total_w - 14.0) * 0.60).max(340.0);
            let right_w = (total_w - left_w - 14.0).max(240.0);
            ui.horizontal_top(|ui| {
                ui.allocate_ui(Vec2::new(left_w, panel_h), |ui| {
                    draw_spotlight_card(ui, state, left_w, panel_h);
                });
                ui.add_space(14.0);
                ui.allocate_ui(Vec2::new(right_w, panel_h), |ui| {
                    draw_client_status_card(ui, state, ctx, right_w, panel_h);
                });
            });
        } else {
            draw_spotlight_card(ui, state, total_w, panel_h);
            ui.add_space(12.0);
            draw_client_status_card(ui, state, ctx, total_w, panel_h);
        }
    }

    fn draw_spotlight_card(ui: &mut Ui, state: &mut LauncherState, card_w: f32, panel_h: f32) {
        let (spot_rect, _) = ui.allocate_exact_size(Vec2::new(card_w, panel_h), Sense::hover());
        let spot_hov = ui
            .ctx()
            .animate_bool_with_time(Id::new("spot_hov"), ui.rect_contains_pointer(spot_rect), 0.15);
        let spot_fill = lerp_color(BG_CARD, BG_CARD_ELEVATED, spot_hov * 0.65);
        let spot_border = lerp_color(BORDER_DEFAULT, BORDER_HOVER, spot_hov);
        ui.painter().rect_filled(spot_rect, CornerRadius::same(RADIUS_CARD), spot_fill);

        let (tag, title, desc, btn_lbl, art_tex) = match state.spotlight_idx % 3 {
            0 => (
                "MOON CLIENT  \u{00B7}  COSMETICS",
                "Live Wings, Cloaks & Badges",
                "Instant Moon cosmetics synchronization across every supported release.",
                "Manage Skins",
                state.textures.hero_obsidian.as_ref().or(state.textures.world_peaks.as_ref()),
            ),
            1 => (
                "IN-GAME EXPERIENCE  \u{00B7}  HUD & AUDIO",
                "Modular HUD & Radio Engine",
                "Built-in keystrokes, performance telemetry, and background music controls.",
                "Browse Mods",
                state.textures.spotlight_hud.as_ref().or(state.textures.biome_sanctuary.as_ref()),
            ),
            _ => (
                "WINTER EDITION  \u{00B7}  OPTIMIZED",
                "Smooth Frame Pacing & Culling",
                "Engineered Fabric optimization stack with one-click Modrinth syncing.",
                "Explore Catalog",
                state.textures.world_peaks.as_ref().or(state.textures.biome_fjord.as_ref()),
            ),
        };

        if let Some(tex) = art_tex {
            let art_r = Rect::from_min_max(
                Pos2::new(spot_rect.left() + spot_rect.width() * 0.36, spot_rect.top()),
                spot_rect.right_bottom(),
            );
            let p_art = ui.painter_at(spot_rect);
            let drift_x = (state.spotlight_timer * 0.35).sin() * 0.015;
            draw_cover_image_zoomed(
                &p_art,
                art_r,
                tex,
                RADIUS_CARD,
                Vec2::new(drift_x, 0.0),
                1.04 + spot_hov * 0.04,
                Color32::from_rgba_unmultiplied(235, 240, 248, 225),
            );
            let mut fade = egui::Mesh::default();
            let x0 = art_r.left();
            let x1 = art_r.left() + art_r.width() * 0.56;
            let x2 = art_r.right();
            let t_c = Color32::from_rgba_unmultiplied(spot_fill.r(), spot_fill.g(), spot_fill.b(), 20);
            let m_c = Color32::from_rgba_unmultiplied(spot_fill.r(), spot_fill.g(), spot_fill.b(), 110);
            fade.colored_vertex(Pos2::new(x0, art_r.top()), spot_fill);
            fade.colored_vertex(Pos2::new(x1, art_r.top()), m_c);
            fade.colored_vertex(Pos2::new(x2, art_r.top()), t_c);
            fade.colored_vertex(Pos2::new(x0, art_r.bottom()), spot_fill);
            fade.colored_vertex(Pos2::new(x1, art_r.bottom()), m_c);
            fade.colored_vertex(Pos2::new(x2, art_r.bottom()), t_c);
            fade.add_triangle(0, 1, 4);
            fade.add_triangle(0, 4, 3);
            fade.add_triangle(1, 2, 5);
            fade.add_triangle(1, 5, 4);
            p_art.add(egui::Shape::mesh(fade));
        }

        let inner_top = Rect::from_min_max(
            spot_rect.min + Vec2::new(18.0, 12.0),
            Pos2::new(spot_rect.right() - 18.0, spot_rect.bottom() - 48.0),
        );
        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(inner_top), |ui| {
            ui.set_clip_rect(ui.clip_rect().intersect(inner_top));
            ui.vertical(|ui| {
                ui.horizontal(|ui| {
                    ui.label(
                        RichText::new(tag)
                            .font(FontId::new(10.5, egui::FontFamily::Name("SemiBold".into())))
                            .color(ACCENT_GOLD),
                    );
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        for idx in (0..3).rev() {
                            let active = state.spotlight_idx % 3 == idx;
                            let pill_w = if active { 22.0 } else { 8.0 };
                            let (pr, presp) = ui.allocate_exact_size(Vec2::new(pill_w, 7.0), Sense::click());
                            let col = if active { ACCENT_WHITE } else { Color32::from_rgba_unmultiplied(255, 255, 255, 58) };
                            ui.painter().rect_filled(pr, CornerRadius::same(4), col);
                            if presp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                state.spotlight_idx = idx;
                                state.spotlight_timer = 0.0;
                            }
                        }
                    });
                });
                ui.add_space(6.0);
                ui.add(egui::Label::new(RichText::new(title).font(font_section(18.5)).color(TEXT_PRIMARY)).truncate());
                ui.add_space(4.0);
                ui.allocate_ui(Vec2::new((inner_top.width() * 0.62).max(200.0), 36.0), |ui| {
                    ui.add(
                        egui::Label::new(
                            RichText::new(desc)
                                .font(FontId::new(12.5, egui::FontFamily::Name("Medium".into())))
                                .color(TEXT_SECONDARY),
                        )
                        .wrap(),
                    );
                });
            });
        });

        let btn_area = Rect::from_min_size(
            Pos2::new(spot_rect.left() + 18.0, spot_rect.bottom() - 42.0),
            Vec2::new(164.0, 30.0),
        );
        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(btn_area), |ui| {
            let slide = state.spotlight_idx % 3;
            let clicked = match slide {
                0 => super::widgets::moon_icon_secondary_button(ui, btn_lbl, Vec2::new(138.0, 30.0), super::widgets::draw_user_icon).clicked(),
                1 => super::widgets::moon_icon_secondary_button(ui, btn_lbl, Vec2::new(134.0, 30.0), super::widgets::draw_package_icon).clicked(),
                _ => super::widgets::moon_icon_secondary_button(ui, btn_lbl, Vec2::new(146.0, 30.0), super::widgets::draw_modrinth_emblem).clicked(),
            };
            if clicked {
                match slide {
                    0 => state.active_tab = NavTab::Accounts,
                    _ => state.active_tab = NavTab::Modrinth,
                }
            }
        });

        let bar_frac = (state.spotlight_timer / 6.0).clamp(0.0, 1.0);
        ui.painter().rect_filled(
            Rect::from_min_size(
                Pos2::new(spot_rect.left() + 18.0, spot_rect.bottom() - 4.0),
                Vec2::new((spot_rect.width() - 36.0) * bar_frac, 2.0),
            ),
            CornerRadius::same(1),
            Color32::from_rgba_unmultiplied(232, 184, 87, 165),
        );
        ui.painter().rect_stroke(
            spot_rect,
            CornerRadius::same(RADIUS_CARD),
            Stroke::new(1.0_f32, spot_border),
            StrokeKind::Inside,
        );
        super::widgets::draw_snow_cap(ui.painter(), spot_rect, 7);
        ui.advance_cursor_after_rect(spot_rect);
    }

    fn draw_client_status_card(
        ui: &mut Ui,
        state: &mut LauncherState,
        ctx: &egui::Context,
        card_w: f32,
        panel_h: f32,
    ) {
        let (ov_rect, _) = ui.allocate_exact_size(Vec2::new(card_w, panel_h), Sense::hover());
        let ov_hov = super::theme::ease_out_quint(
            ui.ctx()
                .animate_bool_with_time(Id::new("ov_hov"), ui.rect_contains_pointer(ov_rect), 0.14),
        );
        let ov_fill = lerp_color(BG_CARD, BG_CARD_ELEVATED, ov_hov * 0.65);
        ui.painter().rect_filled(ov_rect, CornerRadius::same(RADIUS_CARD), ov_fill);
        super::widgets::draw_liquid_glass_bevel(ui.painter(), ov_rect, RADIUS_CARD, ov_hov);
        super::widgets::draw_snow_cap(ui.painter(), ov_rect, 11);

        let inner_top = Rect::from_min_max(
            ov_rect.min + Vec2::new(18.0, 11.0),
            Pos2::new(ov_rect.right() - 18.0, ov_rect.bottom() - 38.0),
        );
        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(inner_top), |ui| {
            ui.set_clip_rect(ui.clip_rect().intersect(inner_top));
            ui.vertical(|ui| {
                ui.horizontal(|ui| {
                    ui.label(
                        RichText::new("CLIENT STATUS  \u{00B7}  V3.2.1")
                            .font(FontId::new(10.5, egui::FontFamily::Name("SemiBold".into())))
                            .color(TEXT_MUTED),
                    );
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        if super::widgets::moon_icon_secondary_button(
                            ui,
                            "Switch Account",
                            Vec2::new(132.0, 26.0),
                            super::widgets::draw_user_icon,
                        ).clicked() {
                            state.active_tab = NavTab::Accounts;
                        }
                    });
                });
                ui.add_space(2.0);
                let acc_name = state
                    .active_account
                    .as_ref()
                    .map(|a| a.username.as_str())
                    .unwrap_or("Not signed in");
                let java_lbl = state
                    .java_runtimes
                    .first()
                    .map(|j| format!("Java {}", j.major_version))
                    .unwrap_or_else(|| "Auto Java".to_string());
                let active_dl = state.downloads.values().filter(|d| d.status != "completed").count();
                let dl_lbl = if active_dl > 0 {
                    format!("{} syncing", active_dl)
                } else {
                    "Idle".to_string()
                };

                ui.horizontal(|ui| {
                    super::widgets::draw_live_dot(
                        ui,
                        if state.active_account.is_some() { ACCENT_GREEN } else { ACCENT_CRIMSON },
                    );
                    ui.add(egui::Label::new(RichText::new(acc_name).font(font_section(16.5)).color(TEXT_PRIMARY)).truncate());
                });
                ui.add_space(3.0);
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 5.0;
                    let (jr, _) = ui.allocate_exact_size(Vec2::splat(13.0), Sense::hover());
                    super::widgets::draw_java_mini_icon(ui.painter(), jr.center(), 13.0, TEXT_SECONDARY);
                    ui.label(
                        RichText::new(&java_lbl)
                            .font(FontId::new(12.0, egui::FontFamily::Name("Medium".into())))
                            .color(TEXT_SECONDARY),
                    );
                    ui.label(RichText::new("\u{00B7}").size(12.0).color(TEXT_MUTED));
                    let (pr, _) = ui.allocate_exact_size(Vec2::splat(13.0), Sense::hover());
                    super::widgets::draw_package_icon(ui.painter(), pr.center(), 13.0, TEXT_SECONDARY);
                    ui.label(
                        RichText::new(format!("{} mods", state.content_items.len()))
                            .font(FontId::new(12.0, egui::FontFamily::Name("Medium".into())))
                            .color(TEXT_SECONDARY),
                    );
                    ui.label(RichText::new("\u{00B7}").size(12.0).color(TEXT_MUTED));
                    let (dr, _) = ui.allocate_exact_size(Vec2::splat(13.0), Sense::hover());
                    super::widgets::draw_download_mini_icon(
                        ui.painter(),
                        dr.center(),
                        13.0,
                        if active_dl > 0 { ACCENT_GREEN } else { TEXT_SECONDARY },
                    );
                    ui.label(
                        RichText::new(format!("Downloads: {}", dl_lbl))
                            .font(FontId::new(12.0, egui::FontFamily::Name("Medium".into())))
                            .color(if active_dl > 0 { ACCENT_GREEN } else { TEXT_SECONDARY }),
                    );
                });
            });
        });

        let btn_area = Rect::from_min_size(
            Pos2::new(ov_rect.left() + 18.0, ov_rect.bottom() - 36.0),
            Vec2::new(ov_rect.width() - 36.0, 28.0),
        );
        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(btn_area), |ui| {
            ui.horizontal(|ui| {
                if super::widgets::moon_icon_secondary_button(
                    ui,
                    "Check Updates",
                    Vec2::new(132.0, 28.0),
                    super::widgets::draw_refresh_icon,
                ).clicked() {
                    state.check_updates(ctx);
                }
                ui.add_space(6.0);
                if super::widgets::moon_icon_secondary_button(
                    ui,
                    "Java Setup",
                    Vec2::new(108.0, 28.0),
                    super::widgets::draw_java_mini_icon,
                ).clicked() {
                    state.active_tab = NavTab::Java;
                }
            });
        });
        ui.advance_cursor_after_rect(ov_rect);
    }

    fn draw_library_section(ui: &mut Ui, state: &mut LauncherState, ctx: &egui::Context) {
        ui.horizontal(|ui| {
            ui.label(RichText::new("YOUR LIBRARY").font(font_section(19.5)).color(TEXT_PRIMARY));
            ui.add_space(10.0);
            if !state.instances.is_empty() {
                ui.label(
                    RichText::new(format!("{} instances", state.instances.len()))
                        .font(FontId::new(12.5, egui::FontFamily::Name("Medium".into())))
                        .color(TEXT_MUTED),
                );
            }
            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                if moon_secondary_button(ui, "+ New Instance", Vec2::new(132.0, 34.0)).clicked() {
                    state.modal_create_instance = true;
                }
                if state.instances.len() > 3 {
                    ui.add_space(6.0);
                    if moon_secondary_button(ui, "View All", Vec2::new(86.0, 34.0)).clicked() {
                        state.active_tab = NavTab::Instances;
                    }
                }
            });
        });
        ui.add_space(10.0);

        let mut sorted = state.instances.clone();
        sorted.sort_by(|a, b| b.last_played.unwrap_or(0).cmp(&a.last_played.unwrap_or(0)));

        if sorted.is_empty() {
            Frame::new()
                .fill(BG_CARD)
                .stroke(Stroke::new(1.0_f32, BORDER_DEFAULT))
                .corner_radius(CornerRadius::same(RADIUS_CARD))
                .inner_margin(Margin::same(20))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.label(
                        RichText::new("No instances yet. Create your first Minecraft installation above.")
                            .size(13.0)
                            .color(TEXT_SECONDARY),
                    );
                });
            return;
        }

        let max_cards = if ui.available_width() >= 1040.0 { 4 } else { 3 };
        let count = sorted.len().min(max_cards).max(1);
        ui.columns(count, |cols| {
            for (idx, inst) in sorted.iter().take(count).enumerate() {
                let col = &mut cols[idx];
                draw_instance_card(col, state, ctx, inst, idx, false);
            }
        });
    }

    pub fn draw_instance_card(
        ui: &mut Ui,
        state: &mut LauncherState,
        ctx: &egui::Context,
        inst: &crate::instance::InstanceConfig,
        idx: usize,
        show_folder: bool,
    ) {
        let is_selected = state.selected_instance_id.as_ref() == Some(&inst.id);
        let is_running = state.running_instances.contains(&inst.id);
        let tile_id = Id::new("inst_card").with(&inst.id).with(show_folder);
        let slot_w = ui.available_width();
        let slot_h = 186.0;
        let (slot_rect, _) = ui.allocate_exact_size(Vec2::new(slot_w, slot_h), Sense::hover());

        let ptr_pos = ui.input(|i| i.pointer.hover_pos());
        let is_hovered = ptr_pos.map_or(false, |p| slot_rect.contains(p));
        let hover_t = ui.ctx().animate_bool_with_time(tile_id.with("hov"), is_hovered, 0.16);
        let lift_y = -5.0 * ease_out_cubic(hover_t);
        let card_rect = slot_rect.translate(Vec2::new(0.0, lift_y));

        let fill = lerp_color(BG_CARD, BG_CARD_ELEVATED, hover_t * 0.72 + if is_selected { 0.18 } else { 0.0 });
        let border_col = if is_selected {
            lerp_color(BORDER_HOVER, BORDER_SELECTED, 0.65 + hover_t * 0.35)
        } else {
            lerp_color(BORDER_DEFAULT, BORDER_HOVER, hover_t)
        };

        draw_card_shadow(
            ui.painter(),
            card_rect,
            hover_t.max(if is_selected { 0.18 } else { 0.0 }),
            RADIUS_CARD,
            ACCENT_SILVER,
        );

        ui.painter().rect_filled(card_rect, CornerRadius::same(RADIUS_CARD), fill);

        let thumb_h = 114.0;
        let thumb_rect = Rect::from_min_size(card_rect.min, Vec2::new(card_rect.width(), thumb_h));
        let launch_size = if is_running {
            Vec2::new(76.0, 30.0)
        } else if is_selected {
            Vec2::new(98.0, 30.0)
        } else {
            Vec2::new(88.0, 30.0)
        };
        let float_btn_rect = Rect::from_min_size(
            Pos2::new(thumb_rect.right() - launch_size.x - 10.0, thumb_rect.top() + 10.0),
            launch_size,
        );
        let thumb_resp = ui.interact(thumb_rect, tile_id.with("thumb"), Sense::click());
        let pointer_on_launch = ptr_pos.map_or(false, |p| float_btn_rect.contains(p));
        if thumb_resp.clicked() && !pointer_on_launch {
            state.select_instance(ctx, inst.id.clone(), state.mr_results.is_some());
        }
        {
            let p = ui.painter_at(thumb_rect);
            let tint = lerp_color(Color32::from_rgb(240, 244, 250), Color32::WHITE, hover_t);
            if let Some(tex) = state.textures.artwork_for_instance(idx) {
                draw_cover_image_zoomed(&p, thumb_rect, tex, RADIUS_CARD, Vec2::ZERO, 1.0 + hover_t * 0.065, tint);
            } else {
                p.rect_filled(thumb_rect, CornerRadius::ZERO, BG_CARD_ELEVATED);
            }
            // Clean edge melt only on bottom 34px so top scenery stays sharp and vivid
            let mut fade = egui::Mesh::default();
            let top_c = Color32::from_rgba_unmultiplied(fill.r(), fill.g(), fill.b(), 0);
            let mid_c = Color32::from_rgba_unmultiplied(fill.r(), fill.g(), fill.b(), 140);
            let mid_y = thumb_rect.bottom() - 32.0;
            let top_fade_y = thumb_rect.bottom() - 56.0;
            let v = fade.vertices.len() as u32;
            fade.colored_vertex(Pos2::new(thumb_rect.left(), top_fade_y), top_c);
            fade.colored_vertex(Pos2::new(thumb_rect.right(), top_fade_y), top_c);
            fade.colored_vertex(Pos2::new(thumb_rect.left(), mid_y), mid_c);
            fade.colored_vertex(Pos2::new(thumb_rect.right(), mid_y), mid_c);
            fade.colored_vertex(Pos2::new(thumb_rect.left(), thumb_rect.bottom()), fill);
            fade.colored_vertex(Pos2::new(thumb_rect.right(), thumb_rect.bottom()), fill);
            fade.add_triangle(v, v + 1, v + 3);
            fade.add_triangle(v, v + 3, v + 2);
            fade.add_triangle(v + 2, v + 3, v + 5);
            fade.add_triangle(v + 2, v + 5, v + 4);
            p.add(egui::Shape::mesh(fade));
        }

        // Floating Launch / Stop CTA on top-right corner of card artwork
        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(float_btn_rect), |ui| {
            if is_running {
                if moon_colored_button(
                    ui,
                    "Stop",
                    Color32::from_rgba_unmultiplied(14, 18, 28, 232),
                    ACCENT_CRIMSON,
                    launch_size,
                    12.5,
                )
                .clicked()
                {
                    let _ = crate::launch::kill_instance(inst.id.clone());
                    state.running_instances.remove(&inst.id);
                }
            } else if is_selected {
                if moon_launch_button(ui, "Launch", false, launch_size).clicked() {
                    state.select_instance(ctx, inst.id.clone(), state.mr_results.is_some());
                    state.launch_selected(ctx, inst.id.clone());
                }
            } else {
                let (br, bresp) = ui.allocate_exact_size(launch_size, Sense::click());
                let bhov = ui.ctx().animate_bool_with_time(tile_id.with("fl_h"), bresp.hovered(), 0.12);
                let bg = lerp_color(
                    Color32::from_rgba_unmultiplied(8, 8, 8, 218),
                    Color32::WHITE,
                    bhov,
                );
                let fg = lerp_color(Color32::WHITE, Color32::BLACK, bhov);
                let stroke_c = lerp_color(
                    Color32::from_rgba_unmultiplied(255, 255, 255, 72),
                    Color32::WHITE,
                    bhov,
                );
                ui.painter().rect_filled(br, CornerRadius::same(RADIUS_BUTTON), bg);
                ui.painter().rect_stroke(br, CornerRadius::same(RADIUS_BUTTON), Stroke::new(1.5_f32, stroke_c), StrokeKind::Inside);
                let cx = br.center().x - 24.0;
                let cy = br.center().y;
                super::widgets::draw_play_icon(ui.painter(), Pos2::new(cx + 1.0, cy), 11.0, fg);
                ui.painter().text(
                    Pos2::new(br.center().x + 8.0, cy),
                    egui::Align2::CENTER_CENTER,
                    "Launch",
                    FontId::new(12.5, egui::FontFamily::Name("Bold".into())),
                    fg,
                );
                if bresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    state.select_instance(ctx, inst.id.clone(), state.mr_results.is_some());
                    state.launch_selected(ctx, inst.id.clone());
                }
            }
        });

        // Clean card body (fixed title + ••• row, crisp metadata line below)
        let body_rect = Rect::from_min_max(
            Pos2::new(card_rect.left() + 14.0, card_rect.top() + thumb_h + 8.0),
            Pos2::new(card_rect.right() - 14.0, card_rect.bottom() - 10.0),
        );
        let title_row = Rect::from_min_size(body_rect.min, Vec2::new(body_rect.width(), 28.0));
        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(title_row), |ui| {
            ui.horizontal(|ui| {
                if is_running {
                    draw_live_dot(ui, ACCENT_GREEN);
                    ui.add_space(2.0);
                }
                ui.add(
                    egui::Label::new(
                        RichText::new(&inst.name)
                            .font(font_section(15.5))
                            .color(TEXT_PRIMARY),
                    )
                    .truncate(),
                );
                ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                    let menu_key = Id::new("card_dot_menu");
                    let open_card: Option<Id> = ui.ctx().data_mut(|d| d.get_temp(menu_key));
                    let dot_id = tile_id.with("dots");
                    let is_menu_open = open_card == Some(dot_id);
                    let dot_resp = moon_secondary_button(ui, "\u{2022}\u{2022}\u{2022}", Vec2::new(34.0, 26.0));
                    if dot_resp.clicked() {
                        ui.ctx().data_mut(|d| {
                            if is_menu_open {
                                d.remove::<Id>(menu_key);
                            } else {
                                d.insert_temp(menu_key, dot_id);
                            }
                        });
                    }
                    if is_menu_open {
                        let menu_pos = Pos2::new(
                            (dot_resp.rect.right() - 156.0).max(12.0),
                            (dot_resp.rect.bottom() + 4.0).min(ctx.screen_rect().bottom() - 120.0),
                        );
                        let area = egui::Area::new(dot_id.with("pop"))
                            .order(egui::Order::Tooltip)
                            .fixed_pos(menu_pos)
                            .show(ctx, |ui| {
                                Frame::new()
                                    .fill(BG_CARD_ELEVATED)
                                    .stroke(Stroke::new(1.0_f32, BORDER_HOVER))
                                    .shadow(egui::Shadow {
                                        offset: [0, 8],
                                        blur: 18,
                                        spread: 0,
                                        color: Color32::from_rgba_unmultiplied(0, 0, 0, 145),
                                    })
                                    .corner_radius(CornerRadius::same(RADIUS_BUTTON))
                                    .inner_margin(Margin::same(5))
                                    .show(ui, |ui| {
                                        ui.set_width(146.0);
                                        for (action_idx, lbl) in [
                                            (0, "Select on Home"),
                                            (1, "Configure"),
                                            (2, "Open Folder"),
                                        ] {
                                            let (rr, resp) = ui.allocate_exact_size(Vec2::new(146.0, 28.0), Sense::click());
                                            if resp.hovered() {
                                                ui.painter().rect_filled(rr, CornerRadius::same(6), BG_HOVER);
                                            }
                                            ui.painter().text(
                                                Pos2::new(rr.left() + 10.0, rr.center().y),
                                                egui::Align2::LEFT_CENTER,
                                                lbl,
                                                FontId::new(12.5, egui::FontFamily::Name("Medium".into())),
                                                if resp.hovered() { TEXT_PRIMARY } else { TEXT_SECONDARY },
                                            );
                                            if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                                match action_idx {
                                                    0 => state.select_instance(ctx, inst.id.clone(), state.mr_results.is_some()),
                                                    1 => {
                                                        state.config_instance_id = Some(inst.id.clone());
                                                        state.edit_cfg = Some(inst.clone());
                                                        state.config_tab = 0;
                                                        state.load_instance_content(ctx, inst.id.clone());
                                                        state.active_tab = NavTab::Instances;
                                                    }
                                                    _ => {
                                                        let _ = crate::instance::open_instance_folder(inst.id.clone());
                                                    }
                                                }
                                                ui.ctx().data_mut(|d| d.remove::<Id>(menu_key));
                                            }
                                        }
                                    });
                            });
                        if ui.input(|i| i.pointer.any_pressed())
                            && !dot_resp.hovered()
                            && !ui.input(|i| i.pointer.latest_pos().map_or(false, |p| area.response.rect.contains(p)))
                        {
                            ui.ctx().data_mut(|d| d.remove::<Id>(menu_key));
                        }
                    }
                });
            });
        });

        let loader_lbl = match inst.loader.to_lowercase().as_str() {
            "fabric" => "Fabric",
            "vanilla" => "Vanilla",
            _ => &inst.loader,
        };
        let status_str = if is_running {
            "Active"
        } else if inst.last_played.is_some() {
            "Synced"
        } else {
            "Ready"
        };
        ui.painter().text(
            Pos2::new(body_rect.left(), title_row.bottom() + 9.0),
            egui::Align2::LEFT_CENTER,
            format!(
                "{}  \u{00B7}  {}  \u{00B7}  {:.1} GB  \u{00B7}  {}",
                inst.version,
                loader_lbl,
                inst.max_ram_mb as f32 / 1024.0,
                status_str
            ),
            FontId::new(12.0, egui::FontFamily::Name("Medium".into())),
            if is_running { ACCENT_GREEN } else { TEXT_SECONDARY },
        );

        // Animated diagonal shine sweep on selected or hovered instance card (inset from rounded corners)
        if is_selected || hover_t > 0.05 {
            let t_s = ui.input(|i| i.time) as f32;
            let phase = (t_s * 0.28 + idx as f32 * 0.23) % 1.0;
            let pad = RADIUS_CARD as f32 + 2.0;
            let inner = Rect::from_min_max(
                Pos2::new(card_rect.left() + pad, card_rect.top()),
                Pos2::new(card_rect.right() - pad, card_rect.bottom()),
            );
            if phase < 0.42 && inner.width() > 24.0 {
                let sweep = (phase / 0.42) * 1.4 - 0.2;
                let sx = inner.left() + inner.width() * sweep;
                let sw = 54.0_f32.min(inner.width() * 0.35);
                let edge = (sweep.min(1.0 - sweep) * 4.0).clamp(0.0, 1.0);
                let peak = (edge * (if is_selected { 22.0 } else { 14.0 } + hover_t * 18.0)) as u8;
                let p_sh = ui.painter_at(inner);
                let mut m = egui::Mesh::default();
                let c0 = Color32::from_rgba_unmultiplied(255, 255, 255, 0);
                let c1 = Color32::from_rgba_unmultiplied(255, 255, 255, peak);
                let skew = 34.0_f32;
                m.colored_vertex(Pos2::new(sx - sw, inner.top()), c0);
                m.colored_vertex(Pos2::new(sx, inner.top()), c1);
                m.colored_vertex(Pos2::new(sx + sw, inner.top()), c0);
                m.colored_vertex(Pos2::new(sx - sw - skew, inner.bottom()), c0);
                m.colored_vertex(Pos2::new(sx - skew, inner.bottom()), c1);
                m.colored_vertex(Pos2::new(sx + sw - skew, inner.bottom()), c0);
                m.add_triangle(0, 1, 4);
                m.add_triangle(0, 4, 3);
                m.add_triangle(1, 2, 5);
                m.add_triangle(1, 5, 4);
                p_sh.add(egui::Shape::mesh(m));
            }
            if is_selected || hover_t > 0.1 {
                ui.ctx().request_repaint();
            }
        }

        // Subtle crisp card rim (no flat line slicing artwork) + settled winter snow cap
        ui.painter().rect_stroke(
            card_rect,
            CornerRadius::same(RADIUS_CARD),
            Stroke::new(if is_selected { 1.6_f32 } else { 1.25_f32 }, border_col),
            StrokeKind::Inside,
        );
        super::widgets::draw_snow_cap(ui.painter(), card_rect, idx + 1);

        thumb_resp.context_menu(|ui| {
            if ui.button("Select on Home").clicked() {
                state.select_instance(ctx, inst.id.clone(), state.mr_results.is_some());
                ui.close_menu();
            }
            if ui.button("Configure").clicked() {
                state.config_instance_id = Some(inst.id.clone());
                state.edit_cfg = Some(inst.clone());
                state.load_instance_content(ctx, inst.id.clone());
                state.active_tab = NavTab::Instances;
                ui.close_menu();
            }
            if ui.button("Open Folder").clicked() {
                let _ = crate::instance::open_instance_folder(inst.id.clone());
                ui.close_menu();
            }
        });
    }

    pub fn draw_notifications_popover(ctx: &egui::Context, state: &mut LauncherState) {
        if !state.modal_notifications {
            return;
        }
        let screen = ctx.screen_rect();
        let pop_w = 320.0;
        let pop_pos = Pos2::new(screen.right() - pop_w - 16.0, 52.0);
        egui::Area::new(Id::new("notifications_popover"))
            .order(egui::Order::Foreground)
            .fixed_pos(pop_pos)
            .show(ctx, |ui| {
                Frame::new()
                    .fill(BG_CARD_ELEVATED)
                    .stroke(Stroke::new(1.0_f32, BORDER_HOVER))
                    .corner_radius(CornerRadius::same(10))
                    .inner_margin(Margin::same(16))
                    .show(ui, |ui| {
                        ui.set_width(pop_w - 32.0);
                        ui.horizontal(|ui| {
                            ui.label(
                                RichText::new("Notifications")
                                    .font(FontId::new(14.0, egui::FontFamily::Name("SemiBold".into())))
                                    .color(TEXT_PRIMARY),
                            );
                            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                                if ui.small_button("Close").clicked() {
                                    state.modal_notifications = false;
                                }
                            });
                        });
                        ui.add_space(10.0);
                        if let Some(up) = &state.update_info {
                            if up.available {
                                Frame::new()
                                    .fill(BG_CARD)
                                    .corner_radius(CornerRadius::same(6))
                                    .inner_margin(Margin::same(10))
                                    .show(ui, |ui| {
                                        ui.set_width(ui.available_width());
                                        ui.label(
                                            RichText::new(format!("Update v{} available", up.latest_version))
                                                .size(12.5)
                                                .color(ACCENT_BLUE),
                                        );
                                        ui.add_space(4.0);
                                        if moon_secondary_button(ui, "View Release", Vec2::new(100.0, 26.0)).clicked() {
                                            state.modal_notifications = false;
                                            state.modal_updater = true;
                                        }
                                    });
                                ui.add_space(8.0);
                            }
                        }
                        if state.toasts.is_empty() {
                            ui.label(RichText::new("All systems nominal.").size(12.5).color(TEXT_SECONDARY));
                        } else {
                            for t in state.toasts.iter().rev().take(4) {
                                ui.label(RichText::new(&t.message).size(12.0).color(TEXT_SECONDARY));
                                ui.add_space(6.0);
                            }
                        }
                    });
            });
    }
}

pub mod views_instances {
    use egui::{Align, Color32, CornerRadius, FontId, Id, RichText, Sense, Stroke, StrokeKind, Ui, Vec2};

    use super::state::{LauncherState, UiMsg};
    use super::theme::{ACCENT_BLUE, TEXT_MUTED, TEXT_PRIMARY, TEXT_SECONDARY};
    use super::widgets::{
        moon_badge, moon_card, moon_danger_button, moon_modal, moon_primary_button,
        moon_secondary_button, moon_text_input, moon_toggle, NavTab, ToastKind,
    };

    pub fn draw_instances(ui: &mut Ui, state: &mut LauncherState) {
        if let Some(cfg_id) = state.config_instance_id.clone() {
            draw_instance_config(ui, state, &cfg_id);
            return;
        }
        let ctx = ui.ctx().clone();
        ui.horizontal(|ui| {
            ui.label(RichText::new("INSTANCES").font(super::theme::font_section(22.0)).color(TEXT_PRIMARY));
            ui.add_space(10.0);
            ui.label(
                RichText::new(format!("{} configured", state.instances.len()))
                    .size(13.0)
                    .color(TEXT_MUTED),
            );
            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                if moon_primary_button(ui, "+ New Instance", Vec2::new(150.0, 38.0)).clicked() {
                    state.modal_create_instance = true;
                }
                if moon_secondary_button(ui, "Import .mrpack", Vec2::new(138.0, 38.0)).clicked() {
                    if let Some(path) = rfd::FileDialog::new().add_filter("Modrinth Modpack", &["mrpack"]).pick_file() {
                        let p = path.to_string_lossy().to_string();
                        state.mr_installing = true;
                        let bus = state.event_bus.clone();
                        let tx = state.tx.clone();
                        state.push_toast(&ctx, ToastKind::Info, "Importing .mrpack modpack...");
                        state.spawn(&ctx, async move {
                            let _ = tx.send(UiMsg::ModpackInstalled(crate::provider::modrinth_import_mrpack(bus, p, None).await));
                        });
                    }
                }
            });
        });
        ui.add_space(16.0);

        egui::ScrollArea::vertical().show(ui, |ui| {
            if state.instances.is_empty() {
                moon_card(ui, "empty_inst_list", |ui| {
                    ui.label(RichText::new("No instances created yet.").size(15.0).color(TEXT_SECONDARY));
                });
                return;
            }
            let list = state.instances.clone();
            let cols_n = if ui.available_width() >= 960.0 { 3 } else { 2 };
            ui.columns(cols_n, |cols| {
                for (idx, inst) in list.iter().enumerate() {
                    let col = &mut cols[idx % cols_n];
                    super::views_home::draw_instance_card(col, state, &ctx, inst, idx, true);
                    col.add_space(18.0);
                }
            });
            ui.add_space(14.0);
            let add_w = (ui.available_width() - 16.0 * (cols_n as f32 - 1.0)) / cols_n as f32;
            let (add_r, add_resp) = ui.allocate_exact_size(Vec2::new(add_w.max(220.0), 96.0), egui::Sense::click());
            let ah = ui.ctx().animate_bool_with_time(egui::Id::new("inst_grid_add_h"), add_resp.hovered(), 0.14);
            ui.painter().rect_filled(
                add_r,
                egui::CornerRadius::same(12),
                super::theme::lerp_color(egui::Color32::from_rgba_unmultiplied(16, 18, 24, 140), egui::Color32::from_rgba_unmultiplied(24, 28, 38, 190), ah),
            );
            ui.painter().rect_stroke(
                add_r,
                egui::CornerRadius::same(12),
                egui::Stroke::new(
                    1.6_f32,
                    super::theme::lerp_color(egui::Color32::from_rgb(48, 54, 66), egui::Color32::from_rgb(132, 232, 200), ah),
                ),
                egui::StrokeKind::Inside,
            );
            let cx = add_r.center();
            let plus_col = super::theme::lerp_color(TEXT_MUTED, TEXT_PRIMARY, ah);
            ui.painter().line_segment([egui::pos2(cx.x - 8.0, cx.y - 10.0), egui::pos2(cx.x + 8.0, cx.y - 10.0)], egui::Stroke::new(2.0_f32, plus_col));
            ui.painter().line_segment([egui::pos2(cx.x, cx.y - 18.0), egui::pos2(cx.x, cx.y - 2.0)], egui::Stroke::new(2.0_f32, plus_col));
            ui.painter().text(
                egui::pos2(cx.x, cx.y + 14.0),
                egui::Align2::CENTER_CENTER,
                "New Instance",
                egui::FontId::new(12.5, egui::FontFamily::Name("SemiBold".into())),
                plus_col,
            );
            if add_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                state.modal_create_instance = true;
            }

            if let Some((sel_idx, sel)) = state
                .selected_instance_id
                .as_ref()
                .and_then(|sid| list.iter().enumerate().find(|(_, i)| &i.id == sid))
            {
                ui.add_space(12.0);
                let is_running = state.running_instances.contains(&sel.id);
                let insp_w = ui.available_width();
                let insp_h = 162.0;
                let (insp_rect, _) = ui.allocate_exact_size(Vec2::new(insp_w, insp_h), egui::Sense::hover());
                ui.painter().rect_filled(insp_rect, egui::CornerRadius::same(super::theme::RADIUS_CARD), super::theme::BG_CARD);
                if let Some(tex) = state.textures.artwork_for_instance(sel_idx) {
                    let art_r = egui::Rect::from_min_max(
                        egui::pos2(insp_rect.left() + insp_rect.width() * 0.45, insp_rect.top()),
                        insp_rect.right_bottom(),
                    );
                    let p_art = ui.painter_at(insp_rect);
                    super::widgets::draw_cover_image_zoomed(
                        &p_art,
                        art_r,
                        tex,
                        super::theme::RADIUS_CARD,
                        Vec2::ZERO,
                        1.05,
                        egui::Color32::from_rgba_unmultiplied(235, 240, 248, 200),
                    );
                    let mut fade = egui::Mesh::default();
                    let bg = super::theme::BG_CARD;
                    let mid = egui::Color32::from_rgba_unmultiplied(bg.r(), bg.g(), bg.b(), 100);
                    let end = egui::Color32::from_rgba_unmultiplied(bg.r(), bg.g(), bg.b(), 20);
                    let x0 = art_r.left();
                    let x1 = art_r.left() + art_r.width() * 0.5;
                    let x2 = art_r.right();
                    fade.colored_vertex(egui::pos2(x0, art_r.top()), bg);
                    fade.colored_vertex(egui::pos2(x1, art_r.top()), mid);
                    fade.colored_vertex(egui::pos2(x2, art_r.top()), end);
                    fade.colored_vertex(egui::pos2(x0, art_r.bottom()), bg);
                    fade.colored_vertex(egui::pos2(x1, art_r.bottom()), mid);
                    fade.colored_vertex(egui::pos2(x2, art_r.bottom()), end);
                    fade.add_triangle(0, 1, 4);
                    fade.add_triangle(0, 4, 3);
                    fade.add_triangle(1, 2, 5);
                    fade.add_triangle(1, 5, 4);
                    p_art.add(egui::Shape::mesh(fade));
                }
                super::widgets::draw_liquid_glass_bevel(
                    ui.painter(),
                    insp_rect,
                    super::theme::RADIUS_CARD,
                    0.25,
                );
                let body = insp_rect.shrink2(Vec2::new(20.0, 16.0));
                ui.allocate_new_ui(egui::UiBuilder::new().max_rect(body), |ui| {
                    ui.vertical(|ui| {
                        ui.label(
                            RichText::new("SELECTED INSTANCE INSPECTOR")
                                .font(egui::FontId::new(10.5, egui::FontFamily::Name("SemiBold".into())))
                                .color(super::theme::ACCENT_GREEN),
                        );
                        ui.add_space(6.0);
                        ui.label(
                            RichText::new(&sel.name)
                                .font(super::theme::font_section(20.0))
                                .color(TEXT_PRIMARY),
                        );
                        ui.add_space(4.0);
                        let moon_mod_lbl = if sel.enable_flux_mod.unwrap_or(true) {
                            "Moon Client Companion Enabled"
                        } else {
                            "Companion Disabled"
                        };
                        let loader_lbl = match sel.loader.to_lowercase().as_str() {
                            "fabric" => "Fabric",
                            "vanilla" => "Vanilla",
                            _ => &sel.loader,
                        };
                        ui.add(
                            egui::Label::new(
                                RichText::new(format!(
                                    "{}  \u{00B7}  {}  \u{00B7}  {:.1} GB Max RAM  \u{00B7}  {}  \u{00B7}  {} installed items",
                                    sel.version,
                                    loader_lbl,
                                    sel.max_ram_mb as f32 / 1024.0,
                                    moon_mod_lbl,
                                    state.content_items.len()
                                ))
                                .size(13.0)
                                .color(TEXT_SECONDARY),
                            )
                            .truncate(),
                        );
                        ui.add_space(12.0);
                        ui.horizontal_wrapped(|ui| {
                            if super::widgets::moon_launch_button(
                                ui,
                                if is_running { "Stop" } else { "Launch" },
                                is_running,
                                Vec2::new(124.0, 36.0),
                            )
                            .clicked()
                            {
                                if is_running {
                                    let _ = crate::launch::kill_instance(sel.id.clone());
                                    state.running_instances.remove(&sel.id);
                                } else {
                                    state.launch_selected(&ctx, sel.id.clone());
                                }
                            }
                            ui.add_space(8.0);
                            if moon_secondary_button(ui, "Configure Settings", Vec2::new(146.0, 36.0)).clicked() {
                                state.config_instance_id = Some(sel.id.clone());
                                state.edit_cfg = Some(sel.clone());
                                state.config_tab = 0;
                                state.load_instance_content(&ctx, sel.id.clone());
                            }
                            ui.add_space(8.0);
                            if moon_secondary_button(ui, "Mods & Content", Vec2::new(134.0, 36.0)).clicked() {
                                state.config_instance_id = Some(sel.id.clone());
                                state.edit_cfg = Some(sel.clone());
                                state.config_tab = 1;
                                state.load_instance_content(&ctx, sel.id.clone());
                            }
                            ui.add_space(8.0);
                            if moon_secondary_button(ui, "Open Folder", Vec2::new(112.0, 36.0)).clicked() {
                                let _ = crate::instance::open_instance_folder(sel.id.clone());
                            }
                        });
                    });
                });
            }
        });
    }

    fn draw_instance_config(ui: &mut Ui, state: &mut LauncherState, cfg_id: &str) {
        let ctx = ui.ctx().clone();
        ui.horizontal(|ui| {
            if moon_secondary_button(ui, "\u{2190} Back", Vec2::new(82.0, 34.0)).clicked() {
                state.config_instance_id = None;
                state.edit_cfg = None;
                return;
            }
            ui.add_space(8.0);
            if let Some(cfg) = &state.edit_cfg {
                ui.label(RichText::new(&cfg.name).size(22.0).strong().color(TEXT_PRIMARY));
                moon_badge(ui, &format!("{} \u{2022} {}", cfg.version, cfg.loader), ACCENT_BLUE);
                let is_running = state.running_instances.contains(&cfg.id);
                let inst_id = cfg.id.clone();
                ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    if is_running {
                        if moon_danger_button(ui, "Stop", Vec2::new(84.0, 34.0)).clicked() {
                            let _ = crate::launch::kill_instance(inst_id.clone());
                            state.running_instances.remove(&inst_id);
                        }
                    } else if moon_primary_button(ui, "Launch", Vec2::new(98.0, 34.0)).clicked() {
                        state.select_instance(&ctx, inst_id.clone(), state.mr_results.is_some());
                        state.launch_selected(&ctx, inst_id.clone());
                    }
                    if moon_secondary_button(ui, "Open Folder", Vec2::new(112.0, 34.0)).clicked() {
                        let _ = crate::instance::open_instance_folder(inst_id);
                    }
                });
            }
        });
        ui.add_space(12.0);
        // Compact 4-card Instance Overview Strip
        if let Some(cfg) = &state.edit_cfg {
            let total_w = ui.available_width();
            let gap = 10.0_f32;
            let cw = ((total_w - gap * 3.0) / 4.0).max(120.0);
            let installed_n = state.content_items.len();
            let loader_cap = if cfg.loader.eq_ignore_ascii_case("fabric") { "Fabric" } else if cfg.loader.eq_ignore_ascii_case("vanilla") { "Vanilla" } else { cfg.loader.as_str() };
            let mem_lbl = format!("{:.1} GB", cfg.max_ram_mb as f32 / 1024.0);
            let items = [
                ("MINECRAFT", cfg.version.as_str(), TEXT_PRIMARY),
                ("LOADER", loader_cap, Color32::from_rgb(132, 232, 200)),
                ("MEMORY", mem_lbl.as_str(), TEXT_PRIMARY),
                ("CONTENT", "", ACCENT_BLUE),
            ];
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = gap;
                for (i, (k, v, vc)) in items.iter().enumerate() {
                    let val_str = if i == 3 { format!("{} installed", installed_n) } else { (*v).to_string() };
                    let (r, _) = ui.allocate_exact_size(Vec2::new(cw, 58.0), Sense::hover());
                    ui.painter().rect_filled(r, CornerRadius::same(10), Color32::from_rgb(15, 17, 22));
                    ui.painter().rect_stroke(r, CornerRadius::same(10), Stroke::new(1.25_f32, Color32::from_rgb(36, 40, 50)), StrokeKind::Inside);
                    ui.painter().text(
                        egui::Pos2::new(r.left() + 14.0, r.top() + 19.0),
                        egui::Align2::LEFT_CENTER,
                        *k,
                        FontId::new(9.5, egui::FontFamily::Name("SemiBold".into())),
                        Color32::from_rgb(138, 146, 160),
                    );
                    ui.painter().text(
                        egui::Pos2::new(r.left() + 14.0, r.top() + 39.0),
                        egui::Align2::LEFT_CENTER,
                        val_str,
                        FontId::new(14.0, egui::FontFamily::Name("Bold".into())),
                        if i == 1 { Color32::from_rgb(27, 217, 106) } else { *vc },
                    );
                }
            });
            ui.add_space(12.0);
        }
        // Modrinth-style clean dark pill tabs with emerald active indicator
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 6.0;
            for (idx, label) in ["Settings", "Installed Content", "Snapshots"].iter().enumerate() {
                let active = state.config_tab == idx;
                let (tr, tresp) = ui.allocate_exact_size(Vec2::new(if idx == 1 { 148.0 } else { 112.0 }, 34.0), Sense::click());
                let hov = tresp.hovered();
                ui.painter().rect_filled(
                    tr,
                    CornerRadius::same(8),
                    if active {
                        Color32::from_rgba_unmultiplied(27, 217, 106, 26)
                    } else if hov {
                        Color32::from_rgb(24, 28, 36)
                    } else {
                        Color32::from_rgb(15, 17, 22)
                    },
                );
                ui.painter().rect_stroke(
                    tr,
                    CornerRadius::same(8),
                    Stroke::new(
                        1.25_f32,
                        if active {
                            Color32::from_rgb(27, 217, 106)
                        } else if hov {
                            Color32::from_rgb(56, 64, 78)
                        } else {
                            Color32::from_rgb(36, 40, 50)
                        },
                    ),
                    StrokeKind::Inside,
                );
                ui.painter().text(
                    tr.center(),
                    egui::Align2::CENTER_CENTER,
                    *label,
                    FontId::new(12.5, egui::FontFamily::Name("SemiBold".into())),
                    if active { Color32::from_rgb(110, 242, 162) } else { TEXT_SECONDARY },
                );
                if tresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    state.config_tab = idx;
                }
            }
            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                if moon_secondary_button(ui, "Smart Mod Porter", Vec2::new(150.0, 34.0)).clicked() {
                    state.porter_scan = None;
                    state.porter_source_id = state.instances.iter().find(|i| i.id != cfg_id).map(|i| i.id.clone()).unwrap_or_default();
                    state.modal_mod_porter = true;
                }
            });
        });
        ui.add_space(14.0);
        egui::ScrollArea::vertical().show(ui, |ui| match state.config_tab {
            0 => draw_cfg_settings_tab(ui, state, &ctx),
            1 => draw_cfg_content_tab(ui, state, cfg_id, &ctx),
            _ => draw_cfg_snapshots_tab(ui, state, cfg_id, &ctx),
        });
    }

    fn draw_cfg_settings_tab(ui: &mut Ui, state: &mut LauncherState, ctx: &egui::Context) {
        if let Some(mut cfg) = state.edit_cfg.clone() {
            moon_card(ui, "inst_settings_card", |ui| {
                let full_w = ui.available_width();
                ui.set_width(full_w);

                // Section: General
                ui.label(
                    RichText::new("GENERAL")
                        .font(FontId::new(11.0, egui::FontFamily::Name("SemiBold".into())))
                        .color(super::theme::ACCENT_GREEN),
                );
                ui.add_space(6.0);
                ui.label(RichText::new("INSTANCE NAME").font(FontId::new(10.5, egui::FontFamily::Name("SemiBold".into()))).color(TEXT_MUTED));
                ui.add_space(4.0);
                moon_text_input(ui, &mut cfg.name, "Instance name...", full_w.min(520.0), 38.0);
                ui.add_space(16.0);

                // Section: Memory
                ui.label(
                    RichText::new("MEMORY ALLOCATION")
                        .font(FontId::new(11.0, egui::FontFamily::Name("SemiBold".into())))
                        .color(super::theme::ACCENT_GREEN),
                );
                ui.add_space(6.0);
                ui.horizontal(|ui| {
                    ui.label(
                        RichText::new(format!("{:.1} GB", cfg.max_ram_mb as f32 / 1024.0))
                            .font(FontId::new(15.0, egui::FontFamily::Name("Bold".into())))
                            .color(TEXT_PRIMARY),
                    );
                    ui.label(RichText::new(format!("({} MB)", cfg.max_ram_mb)).size(12.0).color(TEXT_MUTED));
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        ui.spacing_mut().item_spacing.x = 6.0;
                        for (mb, lbl) in [(16384u32, "16G"), (12288, "12G"), (8192, "8G"), (6144, "6G"), (4096, "4G"), (2048, "2G")] {
                            let active = cfg.max_ram_mb == mb;
                            let (pr, presp) = ui.allocate_exact_size(Vec2::new(40.0, 24.0), Sense::click());
                            ui.painter().rect_filled(
                                pr,
                                CornerRadius::same(6),
                                if active { Color32::from_rgba_unmultiplied(27, 217, 106, 36) } else { Color32::from_rgb(18, 21, 28) },
                            );
                            ui.painter().rect_stroke(
                                pr,
                                CornerRadius::same(6),
                                Stroke::new(1.2_f32, if active { Color32::from_rgb(27, 217, 106) } else { Color32::from_rgb(42, 48, 60) }),
                                StrokeKind::Inside,
                            );
                            ui.painter().text(
                                pr.center(),
                                egui::Align2::CENTER_CENTER,
                                lbl,
                                FontId::new(10.5, egui::FontFamily::Name("SemiBold".into())),
                                if active { Color32::from_rgb(110, 242, 162) } else { TEXT_SECONDARY },
                            );
                            if presp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                cfg.max_ram_mb = mb;
                            }
                        }
                    });
                });
                ui.add_space(6.0);
                ui.add(egui::Slider::new(&mut cfg.max_ram_mb, 1024..=16384).step_by(512.0));
                cfg.min_ram_mb = cfg.min_ram_mb.min(cfg.max_ram_mb);
                ui.add_space(16.0);

                // Section: JVM Arguments + Quick Presets
                let mut flags = cfg.jvm_flags.clone().unwrap_or_default();
                ui.horizontal(|ui| {
                    ui.label(
                        RichText::new("ADVANCED JVM ARGUMENTS")
                            .font(FontId::new(11.0, egui::FontFamily::Name("SemiBold".into())))
                            .color(super::theme::ACCENT_GREEN),
                    );
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        ui.spacing_mut().item_spacing.x = 6.0;
                        for (lbl, preset) in [
                            ("Clear", ""),
                            ("Ultra FPS", "-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=25 -XX:G1HeapRegionSize=32M"),
                            ("Low Latency", "-XX:+UseG1GC -XX:MaxGCPauseMillis=15 -XX:+ParallelRefProcEnabled"),
                            ("Balanced", "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=50"),
                        ] {
                            let is_cur = flags.trim() == preset;
                            let (pr, presp) = ui.allocate_exact_size(Vec2::new(if lbl.len() > 8 { 86.0 } else if lbl.len() > 6 { 72.0 } else { 52.0 }, 22.0), Sense::click());
                            ui.painter().rect_filled(pr, CornerRadius::same(6), if is_cur { Color32::from_rgb(38, 43, 54) } else { Color32::from_rgb(20, 23, 30) });
                            ui.painter().rect_stroke(pr, CornerRadius::same(6), Stroke::new(1.1_f32, if is_cur { Color32::from_rgb(110, 231, 183) } else { Color32::from_rgb(48, 54, 66) }), StrokeKind::Inside);
                            ui.painter().text(pr.center(), egui::Align2::CENTER_CENTER, lbl, FontId::new(10.0, egui::FontFamily::Name("SemiBold".into())), if is_cur { Color32::from_rgb(110, 231, 183) } else { TEXT_SECONDARY });
                            if presp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                flags = preset.to_string();
                            }
                        }
                    });
                });
                ui.add_space(6.0);
                moon_text_input(ui, &mut flags, "Optional custom flags (leave empty for tuned defaults)...", full_w.min(680.0), 38.0);
                cfg.jvm_flags = if flags.trim().is_empty() { None } else { Some(flags) };
                ui.add_space(16.0);

                // Section: Companion Mod
                let mut moon_mod = cfg.enable_flux_mod.unwrap_or(true);
                egui::Frame::new()
                    .fill(Color32::from_rgba_unmultiplied(18, 21, 28, 190))
                    .stroke(Stroke::new(1.0_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 22)))
                    .corner_radius(CornerRadius::same(10))
                    .inner_margin(egui::Margin::symmetric(14, 10))
                    .show(ui, |ui| {
                        ui.set_width(full_w - 28.0);
                        ui.horizontal(|ui| {
                            ui.vertical(|ui| {
                                ui.label(RichText::new("Moon Client Companion Mod & Live Sync").size(13.5).strong().color(TEXT_PRIMARY));
                                ui.label(RichText::new("Injects Moon HUD, cosmetics, capes, and performance fixes automatically.").size(11.5).color(TEXT_MUTED));
                            });
                            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                                moon_toggle(ui, &mut moon_mod);
                            });
                        });
                    });
                cfg.enable_flux_mod = Some(moon_mod);
                ui.add_space(18.0);

                // Actions
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 10.0;
                    if moon_primary_button(ui, "SAVE SETTINGS", Vec2::new(150.0, 38.0)).clicked() {
                        let tx = state.tx.clone();
                        let c = cfg.clone();
                        state.spawn(ctx, async move {
                            let res = tokio::task::spawn_blocking(move || crate::instance::update_instance_config(c)).await.unwrap_or_else(|e| Err(e.to_string()));
                            let _ = tx.send(UiMsg::InstanceConfigSaved(res));
                        });
                    }
                    if moon_secondary_button(ui, "REPAIR FILES", Vec2::new(132.0, 38.0)).clicked() {
                        let bus = state.event_bus.clone();
                        let tx = state.tx.clone();
                        let id = cfg.id.clone();
                        state.push_toast(ctx, ToastKind::Info, "Verifying instance files...");
                        state.spawn(ctx, async move {
                            let _ = tx.send(UiMsg::InstanceFilesDownloaded(id.clone(), crate::instance::download_instance_files(bus, id).await));
                        });
                    }
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        if moon_danger_button(ui, "DELETE INSTANCE", Vec2::new(146.0, 38.0)).clicked() {
                            let id = cfg.id.clone();
                            let tx = state.tx.clone();
                            state.spawn(ctx, async move {
                                let r = tokio::task::spawn_blocking(move || crate::instance::delete_instance(id.clone()).map(|_| id)).await.unwrap_or_else(|e| Err(e.to_string()));
                                match r {
                                    Ok(id) => { let _ = tx.send(UiMsg::InstanceDeleted(id, Ok(()))); }
                                    Err(e) => { let _ = tx.send(UiMsg::InstanceDeleted(String::new(), Err(e))); }
                                }
                            });
                        }
                    });
                });
            });
            state.edit_cfg = Some(cfg);
        }
    }

    fn draw_cfg_content_tab(ui: &mut Ui, state: &mut LauncherState, cfg_id: &str, ctx: &egui::Context) {
        ui.horizontal_wrapped(|ui| {
            for (cat, lbl) in [
                ("all", "All"),
                ("mods", "Mods"),
                ("resourcepacks", "Resource Packs"),
                ("shaderpacks", "Shaders"),
                ("datapacks", "Data Packs"),
            ] {
                let w = (lbl.len() as f32 * 7.4 + 22.0).max(58.0);
                let resp = if state.content_category_filter == cat {
                    moon_primary_button(ui, lbl, Vec2::new(w, 32.0))
                } else {
                    moon_secondary_button(ui, lbl, Vec2::new(w, 32.0))
                };
                if resp.clicked() {
                    state.content_category_filter = cat.to_string();
                }
            }
            moon_text_input(ui, &mut state.content_search, "Filter installed...", 200.0, 32.0);
            if moon_secondary_button(ui, "+ Browse Modrinth", Vec2::new(150.0, 32.0)).clicked() {
                if let Some(cfg) = &state.edit_cfg {
                    state.mr_game_version = cfg.version.clone();
                    state.mr_loader = cfg.loader.clone();
                }
                state.active_tab = NavTab::Modrinth;
                state.search_modrinth(ctx);
            }
        });
        ui.add_space(10.0);
        let q = state.content_search.to_lowercase();
        let cat_f = state.content_category_filter.clone();
        let items: Vec<_> = state.content_items.iter().filter(|it| (cat_f == "all" || it.category == cat_f) && (q.is_empty() || it.display_name.to_lowercase().contains(&q))).cloned().collect();
        if items.is_empty() {
            moon_card(ui, "no_content_card", |ui| { ui.label(RichText::new("No matching installed items.").color(TEXT_SECONDARY)); });
        } else {
            for item in items {
                moon_card(ui, ("citem", &item.id), |ui| {
                    ui.horizontal(|ui| {
                        ui.spacing_mut().item_spacing.x = 12.0;
                        let (ir, _) = ui.allocate_exact_size(Vec2::splat(38.0), Sense::hover());
                        ui.painter().rect_filled(ir, CornerRadius::same(9), super::theme::BG_INPUT);
                        if let Some(tex) = item.icon_url.as_ref().and_then(|url| state.textures.get_or_fetch(url)) {
                            super::widgets::draw_rounded_texture(ui.painter(), ir, tex, 9, Color32::WHITE);
                        } else {
                            let ch = item.display_name.chars().next().unwrap_or('M').to_uppercase().to_string();
                            ui.painter().text(ir.center(), egui::Align2::CENTER_CENTER, ch, FontId::new(15.0, egui::FontFamily::Name("Bold".into())), TEXT_SECONDARY);
                        }
                        ui.painter().rect_stroke(ir, CornerRadius::same(9), Stroke::new(1.0_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 26)), StrokeKind::Inside);
                        ui.vertical(|ui| {
                            ui.spacing_mut().item_spacing.y = 4.0;
                            ui.with_layout(egui::Layout::left_to_right(Align::Center), |ui| {
                                ui.spacing_mut().item_spacing.x = 8.0;
                                ui.label(RichText::new(&item.display_name).size(14.0).strong().color(TEXT_PRIMARY));
                                if let Some(v) = &item.version_number {
                                    moon_badge(ui, v, super::theme::ACCENT_GOLD);
                                }
                                moon_badge(ui, &item.category, ACCENT_BLUE);
                            });
                            let sz_kb = item.file_size as f32 / 1024.0;
                            let sz_str = if sz_kb >= 1024.0 {
                                format!("{:.1} MB", sz_kb / 1024.0)
                            } else {
                                format!("{:.0} KB", sz_kb)
                            };
                            ui.label(RichText::new(format!("{} \u{00B7} {}", item.filename, sz_str)).size(11.5).color(TEXT_MUTED));
                        });
                        ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                            ui.spacing_mut().item_spacing.x = 12.0;
                            if moon_danger_button(ui, "Remove", Vec2::new(78.0, 30.0)).clicked() {
                                let _ = crate::instance::content_remove_item(cfg_id.to_string(), item.category.clone(), item.filename.clone());
                                state.load_instance_content(ctx, cfg_id.to_string());
                            }
                            let mut enabled = item.enabled;
                            if moon_toggle(ui, &mut enabled).changed() {
                                let _ = crate::instance::content_toggle_item(cfg_id.to_string(), item.category.clone(), item.filename.clone(), enabled);
                                state.load_instance_content(ctx, cfg_id.to_string());
                            }
                        });
                    });
                });
                ui.add_space(6.0);
            }
        }
    }

    fn draw_cfg_snapshots_tab(ui: &mut Ui, state: &mut LauncherState, cfg_id: &str, ctx: &egui::Context) {
        if moon_primary_button(ui, "+ Create Snapshot", Vec2::new(155.0, 34.0)).clicked() {
            match crate::instance::content_create_snapshot(cfg_id.to_string()) {
                Ok(name) => {
                    state.push_toast(ctx, ToastKind::Success, format!("Snapshot '{}' created.", name));
                    state.load_instance_content(ctx, cfg_id.to_string());
                }
                Err(e) => state.push_toast(ctx, ToastKind::Error, e),
            }
        }
        ui.add_space(10.0);
        for snap in state.snapshots.clone() {
            moon_card(ui, ("snap", &snap), |ui| {
                ui.horizontal(|ui| {
                    ui.label(RichText::new(&snap).size(14.5).color(TEXT_PRIMARY));
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        if moon_secondary_button(ui, "Rollback", Vec2::new(90.0, 30.0)).clicked() {
                            match crate::instance::content_rollback_snapshot(cfg_id.to_string(), snap.clone()) {
                                Ok(()) => {
                                    state.push_toast(ctx, ToastKind::Success, "Rolled back snapshot!");
                                    state.load_instance_content(ctx, cfg_id.to_string());
                                }
                                Err(e) => state.push_toast(ctx, ToastKind::Error, e),
                            }
                        }
                    });
                });
            });
            ui.add_space(6.0);
        }
    }

    pub fn draw_create_instance_modal(ctx: &egui::Context, state: &mut LauncherState) {
        let mut open = state.modal_create_instance;
        let filter_id = Id::new("ni_ver_filter_tab");
        let search_id = Id::new("ni_ver_search_txt");
        let mut filter_tab: u8 = ctx.data(|d| d.get_temp(filter_id)).unwrap_or(0); // 0=Release, 1=Snapshot, 2=All
        let mut ver_search: String = ctx.data(|d| d.get_temp(search_id)).unwrap_or_default();

        moon_modal(ctx, "modal_create_inst", 560.0, "Create New Instance", &mut open, |ui, open| {
            let full_w = ui.available_width();
            ui.label(
                RichText::new("Choose your Minecraft version and mod loader.")
                    .size(12.5)
                    .color(TEXT_MUTED),
            );
            ui.add_space(16.0);

            ui.label(
                RichText::new("INSTANCE NAME")
                    .font(FontId::new(10.5, egui::FontFamily::Name("SemiBold".into())))
                    .color(TEXT_SECONDARY),
            );
            ui.add_space(6.0);
            moon_text_input(ui, &mut state.new_inst_name, "Minecraft 1.21.11 (Fabric)", full_w, 38.0);
            ui.add_space(16.0);

            ui.label(
                RichText::new("MOD LOADER")
                    .font(FontId::new(10.5, egui::FontFamily::Name("SemiBold".into())))
                    .color(TEXT_SECONDARY),
            );
            ui.add_space(6.0);
            let seg_w = (full_w - 10.0) * 0.5;
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 10.0;
                for (val, lbl, sub, rec) in [
                    ("fabric", "Fabric Loader", "Fast and lightweight with full mod support", true),
                    ("vanilla", "Vanilla", "Clean official Minecraft release", false),
                ] {
                    let active = state.new_inst_loader == val;
                    let (r, resp) = ui.allocate_exact_size(Vec2::new(seg_w, 56.0), Sense::click());
                    let h = ui.ctx().animate_bool_with_time(Id::new("ni_ldr").with(val), resp.hovered() || active, 0.13);
                    ui.painter().rect_filled(
                        r,
                        CornerRadius::same(10),
                        if active {
                            Color32::from_rgb(24, 28, 36)
                        } else {
                            super::theme::lerp_color(Color32::from_rgb(16, 18, 23), Color32::from_rgb(22, 25, 32), h)
                        },
                    );
                    ui.painter().rect_stroke(
                        r,
                        CornerRadius::same(10),
                        Stroke::new(
                            if active { 1.3_f32 } else { 1.0_f32 },
                            if active { Color32::from_rgb(165, 178, 198) } else { Color32::from_rgb(42, 46, 56) },
                        ),
                        StrokeKind::Inside,
                    );
                    ui.painter().text(
                        egui::pos2(r.left() + 14.0, r.center().y - 9.0),
                        egui::Align2::LEFT_CENTER,
                        lbl,
                        FontId::new(13.0, egui::FontFamily::Name("SemiBold".into())),
                        if active { TEXT_PRIMARY } else { TEXT_SECONDARY },
                    );
                    if rec {
                        let b_rect = egui::Rect::from_min_size(egui::pos2(r.left() + 108.0, r.center().y - 17.5), Vec2::new(82.0, 17.0));
                        ui.painter().rect_filled(b_rect, CornerRadius::same(4), Color32::from_rgb(46, 52, 64));
                        ui.painter().rect_stroke(b_rect, CornerRadius::same(4), Stroke::new(1.0_f32, Color32::from_rgb(76, 84, 100)), StrokeKind::Inside);
                        ui.painter().text(
                            b_rect.center(),
                            egui::Align2::CENTER_CENTER,
                            "RECOMMENDED",
                            FontId::new(8.5, egui::FontFamily::Name("SemiBold".into())),
                            Color32::from_rgb(225, 232, 242),
                        );
                    }
                    ui.painter().text(
                        egui::pos2(r.left() + 14.0, r.center().y + 11.0),
                        egui::Align2::LEFT_CENTER,
                        sub,
                        FontId::new(10.5, egui::FontFamily::Proportional),
                        TEXT_MUTED,
                    );
                    if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                        state.new_inst_loader = val.to_string();
                    }
                }
            });

            ui.add_space(16.0);
            ui.horizontal(|ui| {
                ui.label(
                    RichText::new("MINECRAFT VERSION")
                        .font(FontId::new(10.5, egui::FontFamily::Name("SemiBold".into())))
                        .color(TEXT_SECONDARY),
                );
                ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                    ui.spacing_mut().item_spacing.x = 4.0;
                    for (idx, lbl) in [(2u8, "All"), (1u8, "Snapshot"), (0u8, "Release")] {
                        let active = filter_tab == idx;
                        let (r, resp) = ui.allocate_exact_size(Vec2::new(62.0, 24.0), Sense::click());
                        if active {
                            ui.painter().rect_filled(r, CornerRadius::same(6), Color32::from_rgb(38, 43, 54));
                            ui.painter().rect_stroke(r, CornerRadius::same(6), Stroke::new(1.0_f32, Color32::from_rgb(76, 84, 100)), StrokeKind::Inside);
                        } else if resp.hovered() {
                            ui.painter().rect_filled(r, CornerRadius::same(6), Color32::from_rgb(26, 29, 36));
                        }
                        ui.painter().text(
                            r.center(),
                            egui::Align2::CENTER_CENTER,
                            lbl,
                            FontId::new(11.0, egui::FontFamily::Name("SemiBold".into())),
                            if active { TEXT_PRIMARY } else { TEXT_MUTED },
                        );
                        if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                            filter_tab = idx;
                            state.new_inst_show_snapshots = idx != 0;
                        }
                    }
                });
            });
            ui.add_space(6.0);
            moon_text_input(ui, &mut ver_search, "Search version (e.g. 1.21.11, 1.21, 1.20)...", full_w, 34.0);
            ui.add_space(8.0);

            // Scrollable Version List
            let q = ver_search.trim().to_ascii_lowercase();
            let list_frame = egui::Frame::new()
                .fill(Color32::from_rgb(12, 14, 19))
                .stroke(Stroke::new(1.0_f32, Color32::from_rgb(38, 42, 52)))
                .corner_radius(CornerRadius::same(10))
                .inner_margin(egui::Margin::same(6));
            list_frame.show(ui, |ui| {
                ui.set_width(full_w - 12.0);
                egui::ScrollArea::vertical()
                    .id_salt("ni_ver_scroll")
                    .max_height(152.0)
                    .auto_shrink([false, true])
                    .show(ui, |ui| {
                        if let Some(m) = &state.manifest {
                            let latest_rel = m.latest.release.as_str();
                            let mut count = 0usize;
                            for v in m.versions.iter() {
                                let type_ok = match filter_tab {
                                    0 => v.version_type == "release",
                                    1 => v.version_type == "snapshot",
                                    _ => true,
                                };
                                if !type_ok { continue; }
                                if !q.is_empty() && !v.id.to_ascii_lowercase().contains(&q) { continue; }
                                let is_sel = state.new_inst_version == v.id;
                                let is_latest = v.id == latest_rel;
                                let is_moon = matches!(
                                    v.id.as_str(),
                                    "1.21.11" | "26.1" | "26.1.1" | "26.1.2" | "26.2" | "26.3" | "26.4"
                                );
                                let (r, resp) = ui.allocate_exact_size(Vec2::new(ui.available_width(), 34.0), Sense::click());
                                if is_sel {
                                    ui.painter().rect_filled(r, CornerRadius::same(7), Color32::from_rgb(28, 32, 42));
                                    ui.painter().rect_stroke(r, CornerRadius::same(7), Stroke::new(1.0_f32, Color32::from_rgb(138, 152, 174)), StrokeKind::Inside);
                                } else if resp.hovered() {
                                    ui.painter().rect_filled(r, CornerRadius::same(7), Color32::from_rgb(20, 23, 30));
                                }
                                let tx = r.left() + 12.0;
                                ui.painter().text(
                                    egui::pos2(tx, r.center().y),
                                    egui::Align2::LEFT_CENTER,
                                    &v.id,
                                    FontId::new(12.5, egui::FontFamily::Name("SemiBold".into())),
                                    if is_sel { TEXT_PRIMARY } else { TEXT_SECONDARY },
                                );
                                let mut badge_x = tx + (v.id.len() as f32 * 7.6).max(40.0) + 12.0;
                                if is_latest {
                                    let br = egui::Rect::from_min_size(egui::pos2(badge_x, r.center().y - 9.0), Vec2::new(44.0, 18.0));
                                    ui.painter().rect_filled(br, CornerRadius::same(4), Color32::from_rgba_unmultiplied(16, 185, 129, 34));
                                    ui.painter().rect_stroke(br, CornerRadius::same(4), Stroke::new(1.0_f32, Color32::from_rgba_unmultiplied(16, 185, 129, 100)), StrokeKind::Inside);
                                    ui.painter().text(br.center(), egui::Align2::CENTER_CENTER, "Latest", FontId::new(9.5, egui::FontFamily::Name("SemiBold".into())), Color32::from_rgb(52, 211, 153));
                                    badge_x += 50.0;
                                }
                                if is_moon {
                                    let br = egui::Rect::from_min_size(egui::pos2(badge_x, r.center().y - 9.0), Vec2::new(78.0, 18.0));
                                    ui.painter().rect_filled(br, CornerRadius::same(4), Color32::from_rgb(36, 40, 50));
                                    ui.painter().rect_stroke(br, CornerRadius::same(4), Stroke::new(1.0_f32, Color32::from_rgb(70, 76, 92)), StrokeKind::Inside);
                                    ui.painter().text(br.center(), egui::Align2::CENTER_CENTER, "Moon Flagship", FontId::new(9.5, egui::FontFamily::Name("SemiBold".into())), Color32::from_rgb(220, 226, 236));
                                }
                                let date_str = if v.release_time.len() >= 10 { &v.release_time[..10] } else { "" };
                                if !date_str.is_empty() {
                                    ui.painter().text(
                                        egui::pos2(r.right() - 12.0, r.center().y),
                                        egui::Align2::RIGHT_CENTER,
                                        date_str,
                                        FontId::new(10.5, egui::FontFamily::Proportional),
                                        TEXT_MUTED,
                                    );
                                }
                                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                    state.new_inst_version = v.id.clone();
                                    let ldr_name = if state.new_inst_loader == "fabric" { "Fabric" } else { "Vanilla" };
                                    if state.new_inst_name.trim().is_empty() || state.new_inst_name.starts_with("Minecraft ") {
                                        state.new_inst_name = format!("Minecraft {} ({})", v.id, ldr_name);
                                    }
                                }
                                count += 1;
                                if count >= 150 { break; }
                            }
                            if count == 0 {
                                ui.add_space(16.0);
                                ui.vertical_centered(|ui| {
                                    ui.label(RichText::new("No matching versions found.").size(12.0).color(TEXT_MUTED));
                                });
                                ui.add_space(16.0);
                            }
                        } else {
                            ui.add_space(12.0);
                            moon_text_input(ui, &mut state.new_inst_version, "1.21.11", ui.available_width(), 34.0);
                        }
                    });
            });

            ui.add_space(12.0);
            // Status / Compatibility Banner
            let moon_built_in = state.new_inst_loader == "fabric" && matches!(
                state.new_inst_version.as_str(),
                "1.21.11" | "26.1" | "26.1.1" | "26.1.2" | "26.2" | "26.3" | "26.4"
            );
            let banner_fill = if moon_built_in {
                Color32::from_rgba_unmultiplied(16, 185, 129, 20)
            } else {
                Color32::from_rgba_unmultiplied(245, 158, 11, 20)
            };
            let banner_stroke = if moon_built_in {
                Color32::from_rgba_unmultiplied(16, 185, 129, 80)
            } else {
                Color32::from_rgba_unmultiplied(245, 158, 11, 80)
            };
            let banner_text = if moon_built_in {
                format!("Moon Client companion mod is built-in for {} (Fabric).", state.new_inst_version)
            } else {
                "Moon Client features target 26.1–26.4 and 1.21.11. Other versions run standard Fabric.".to_string()
            };
            egui::Frame::new()
                .fill(banner_fill)
                .stroke(Stroke::new(1.0_f32, banner_stroke))
                .corner_radius(CornerRadius::same(8))
                .inner_margin(egui::Margin::symmetric(12, 10))
                .show(ui, |ui| {
                    ui.set_width(full_w - 24.0);
                    ui.horizontal(|ui| {
                        ui.label(
                            RichText::new(banner_text)
                                .size(11.0)
                                .color(if moon_built_in { Color32::from_rgb(110, 231, 183) } else { Color32::from_rgb(252, 211, 77) }),
                        );
                        ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                            let tag = if moon_built_in { "MOON BUILT-IN" } else { "STANDARD" };
                            let br = ui.allocate_exact_size(Vec2::new(if moon_built_in { 84.0 } else { 64.0 }, 19.0), Sense::hover()).0;
                            ui.painter().rect_filled(br, CornerRadius::same(4), Color32::from_rgba_unmultiplied(0, 0, 0, 60));
                            ui.painter().rect_stroke(br, CornerRadius::same(4), Stroke::new(1.0_f32, banner_stroke), StrokeKind::Inside);
                            ui.painter().text(br.center(), egui::Align2::CENTER_CENTER, tag, FontId::new(9.0, egui::FontFamily::Name("SemiBold".into())), Color32::from_rgb(220, 226, 234));
                        });
                    });
                });

            ui.add_space(16.0);
            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                if state.creating_instance {
                    ui.spinner();
                    ui.label(RichText::new("Creating...").color(TEXT_SECONDARY));
                } else {
                    if moon_primary_button(ui, "Create & Download", Vec2::new(166.0, 38.0)).clicked() {
                        state.creating_instance = true;
                        let bus = state.event_bus.clone();
                        let tx = state.tx.clone();
                        let (name, ver, loader) = (state.new_inst_name.clone(), state.new_inst_version.clone(), state.new_inst_loader.clone());
                        state.spawn(ctx, async move {
                            let _ = tx.send(UiMsg::InstanceCreated(crate::instance::create_instance(bus, name, ver, loader).await));
                        });
                    }
                }
                ui.add_space(10.0);
                let cancel_resp = ui.add(
                    egui::Button::new(RichText::new("Cancel").size(12.5).color(TEXT_SECONDARY))
                        .fill(Color32::TRANSPARENT)
                        .stroke(Stroke::NONE),
                );
                if cancel_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    *open = false;
                }
            });
        });

        ctx.data_mut(|d| {
            d.insert_temp(filter_id, filter_tab);
            d.insert_temp(search_id, ver_search);
        });
        state.modal_create_instance = open;
    }

    pub fn draw_mod_porter_modal(ctx: &egui::Context, state: &mut LauncherState) {
        let mut open = state.modal_mod_porter;
        let target_id = state.config_instance_id.clone().unwrap_or_default();
        moon_modal(ctx, "modal_mod_porter", 620.0, "Smart Mod Porter", &mut open, |ui, _| {
            ui.label(RichText::new("Scan mods from an existing instance and install matching versions.").color(TEXT_SECONDARY));
            ui.add_space(10.0);
            ui.horizontal(|ui| {
                ui.label("Source:");
                let src_label = state.instances.iter().find(|i| i.id == state.porter_source_id).map(|i| i.name.clone()).unwrap_or_else(|| "Select instance...".to_string());
                let src_items: Vec<(String, String)> = state
                    .instances
                    .iter()
                    .filter(|i| i.id != target_id)
                    .map(|i| (i.id.clone(), format!("{} ({})", i.name, i.version)))
                    .collect();
                if let Some(chosen) = super::widgets::moon_dropdown(ui, "porter_src_dd", &src_label, 240.0, 32.0, &src_items) {
                    state.porter_source_id = chosen;
                }
                if !state.porter_scanning && !state.porter_source_id.is_empty() && moon_primary_button(ui, "Scan Mods", Vec2::new(110.0, 32.0)).clicked() {
                    state.porter_scanning = true;
                    let (src, dst, tx) = (state.porter_source_id.clone(), target_id.clone(), state.tx.clone());
                    state.spawn(ctx, async move {
                        let _ = tx.send(UiMsg::PortScanned(crate::instance::port_scan_mods(None, Some(src), dst).await));
                    });
                }
            });
            if state.porter_scanning {
                ui.add_space(8.0);
                ui.horizontal(|ui| { ui.spinner(); ui.label("Scanning Modrinth..."); });
            }
            if let Some(scan) = &state.porter_scan {
                ui.add_space(8.0);
                ui.label(RichText::new(format!("Scanned {}  \u{2022}  Ready: {}  \u{2022}  Unavailable: {}", scan.total_scanned, scan.ready_count, scan.unavailable_count)).size(12.5).color(TEXT_SECONDARY));
                ui.add_space(6.0);
                egui::ScrollArea::vertical().min_scrolled_height(142.0).max_height(250.0).show(ui, |ui| {
                    for m in &scan.mods {
                        ui.horizontal(|ui| {
                            if m.status == "ready" {
                                let mut sel = state.porter_selected.contains(&m.source_filename);
                                if ui.checkbox(&mut sel, "").changed() {
                                    if sel { state.porter_selected.insert(m.source_filename.clone()); } else { state.porter_selected.remove(&m.source_filename); }
                                }
                            }
                            ui.label(RichText::new(&m.display_name).color(TEXT_PRIMARY));
                            ui.label(RichText::new(format!("({})", m.status_reason)).size(12.0).color(TEXT_MUTED));
                        });
                    }
                });
                ui.add_space(10.0);
                if !state.porter_installing && moon_primary_button(ui, &format!("Install Selected ({})", state.porter_selected.len()), Vec2::new(190.0, 36.0)).clicked() {
                    let targets: Vec<_> = scan.mods.iter().filter(|m| m.status == "ready" && state.porter_selected.contains(&m.source_filename)).filter_map(|m| {
                        Some(crate::instance::PortInstallTarget {
                            project_id: m.project_id.clone()?, project_name: m.display_name.clone(),
                            version_id: m.target_version_id.clone()?, version_number: m.target_version_number.clone()?,
                            download_url: m.target_download_url.clone()?, filename: m.target_filename.clone()?,
                            sha1: None, icon_url: m.icon_url.clone(),
                        })
                    }).collect();
                    state.porter_installing = true;
                    let (bus, tx, dst) = (state.event_bus.clone(), state.tx.clone(), target_id.clone());
                    state.spawn(ctx, async move {
                        let _ = tx.send(UiMsg::PortInstalled(crate::instance::port_install_mods(dst, targets, bus).await));
                    });
                }
            }
        });
        state.modal_mod_porter = open;
    }
}

pub mod views_modrinth {
    use egui::{Align, Color32, CornerRadius, FontId, Frame, Id, Margin, Pos2, Rect, RichText, Sense, Stroke, StrokeKind, Ui, Vec2};
    use crate::instance::ContentMeta;
    use crate::provider::types::{ProjectType, SortOrder};
    use super::state::{LauncherState, UiMsg};
    use super::theme::{
        font_section, lerp_color, ACCENT_BLUE, ACCENT_GREEN,
        ACCENT_WHITE, BG_CARD_ELEVATED, BG_INPUT, BG_WINDOW,
        BORDER_DEFAULT, BORDER_HOVER, RADIUS_BUTTON, RADIUS_CARD, TEXT_MUTED, TEXT_PRIMARY,
        TEXT_SECONDARY,
    };
    use super::widgets::{
        draw_rounded_texture, moon_badge, moon_card, moon_danger_button,
        moon_dropdown, moon_dropdown_searchable, moon_modal, moon_primary_button,
        moon_secondary_button, moon_toggle, ToastKind,
    };

    fn format_compact(n: u64) -> String {
        if n >= 1_000_000 {
            format!("{:.1}M", n as f64 / 1_000_000.0)
        } else if n >= 1_000 {
            format!("{:.1}K", n as f64 / 1_000.0)
        } else {
            n.to_string()
        }
    }

    pub fn draw_modrinth(ui: &mut Ui, state: &mut LauncherState) {
        let ctx = ui.ctx().clone();
        if state.mr_results.is_none() && !state.mr_loading && state.mr_sub_tab < 4 {
            state.search_modrinth(&ctx);
        }

        // 1. Header Row (Original Modrinth brand logo + subtitle + Target Instance dropdown + .mrpack import)
        ui.horizontal(|ui| {
            let (mr_logo_r, _) = ui.allocate_exact_size(Vec2::splat(36.0), Sense::hover());
            let c = mr_logo_r.center();
            let p_mr = ui.painter();
            p_mr.circle_filled(c, 16.5, Color32::from_rgb(27, 217, 106));
            // Iconic Modrinth inner labyrinth/wrench cutout mark
            let ink = Color32::from_rgb(9, 14, 11);
            let sw = Stroke::new(2.5_f32, ink);
            p_mr.circle_stroke(c, 9.2, sw);
            p_mr.line_segment([c + Vec2::new(-5.2, -5.2), c + Vec2::new(5.2, 5.2)], sw);
            p_mr.line_segment([c + Vec2::new(0.0, -9.2), c + Vec2::new(0.0, -2.5)], Stroke::new(2.3_f32, ink));
            p_mr.line_segment([c + Vec2::new(2.5, 0.0), c + Vec2::new(9.2, 0.0)], Stroke::new(2.3_f32, ink));
            p_mr.circle_filled(c + Vec2::new(0.5, 0.5), 2.8, ink);
            // Cut opening on upper-right rim matching Modrinth glyph
            p_mr.line_segment([c + Vec2::new(6.8, -6.8), c + Vec2::new(11.8, -11.8)], Stroke::new(3.2_f32, Color32::from_rgb(27, 217, 106)));
            ui.add_space(6.0);
            ui.vertical(|ui| {
                ui.label(RichText::new("MODRINTH").font(font_section(20.0)).color(TEXT_PRIMARY));
                ui.label(RichText::new("Browse verified mods, modpacks, resource packs & shaders").size(12.0).color(TEXT_SECONDARY));
            });

            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                if moon_secondary_button(ui, "Import .mrpack", Vec2::new(124.0, 34.0)).clicked() {
                    if let Some(path) = rfd::FileDialog::new().add_filter("Modrinth Modpack", &["mrpack"]).pick_file() {
                        let p = path.to_string_lossy().to_string();
                        state.mr_installing = true;
                        let (bus, tx) = (state.event_bus.clone(), state.tx.clone());
                        state.spawn(&ctx, async move {
                            let _ = tx.send(UiMsg::ModpackInstalled(crate::provider::modrinth_import_mrpack(bus, p, None).await));
                        });
                    }
                }
                ui.add_space(8.0);
                let inst_items: Vec<(String, String)> = state
                    .instances
                    .iter()
                    .map(|i| {
                        let lbl = if i.name.contains(&i.version) {
                            i.name.clone()
                        } else {
                            format!("{} ({})", i.name, i.version)
                        };
                        (i.id.clone(), lbl)
                    })
                    .collect();
                let target_lbl = state
                    .instances
                    .iter()
                    .find(|i| Some(&i.id) == state.selected_instance_id.as_ref())
                    .map(|i| i.name.clone())
                    .unwrap_or_else(|| "No instance".to_string());
                if !inst_items.is_empty() {
                    if let Some(chosen_id) = moon_dropdown(ui, "mr_hdr_inst", &target_lbl, 212.0, 34.0, &inst_items) {
                        state.select_instance(&ctx, chosen_id, true);
                    }
                    ui.label(RichText::new("Target:").size(12.0).color(TEXT_MUTED));
                }
            });
        });
        ui.add_space(14.0);

        // 2. Category Tabs Bar (clean icon-led pills matching previous launcher) + Result Counter
        let installed_count = state.content_items.len();
        let tab_defs: [(usize, &str, Option<ProjectType>); 5] = [
            (0, "Mods", Some(ProjectType::Mod)),
            (1, "Modpacks", Some(ProjectType::Modpack)),
            (2, "Resource Packs", Some(ProjectType::ResourcePack)),
            (3, "Shader Packs", Some(ProjectType::Shader)),
            (4, "Installed", None),
        ];

        let draw_cat_icon = |p: &egui::Painter, idx: usize, c: Pos2, col: Color32| {
            let st = Stroke::new(1.5_f32, col);
            match idx {
                0 => {
                    // Lightning bolt (Mods)
                    p.add(egui::Shape::line(
                        vec![
                            Pos2::new(c.x + 1.0, c.y - 6.5),
                            Pos2::new(c.x - 4.5, c.y + 0.5),
                            Pos2::new(c.x + 0.2, c.y + 0.5),
                            Pos2::new(c.x - 1.2, c.y + 6.5),
                            Pos2::new(c.x + 4.5, c.y - 0.8),
                            Pos2::new(c.x - 0.2, c.y - 0.8),
                            Pos2::new(c.x + 1.0, c.y - 6.5),
                        ],
                        st,
                    ));
                }
                1 => {
                    // Isometric cube (Modpacks)
                    let top = Pos2::new(c.x, c.y - 6.0);
                    let tr = Pos2::new(c.x + 5.6, c.y - 2.8);
                    let br = Pos2::new(c.x + 5.6, c.y + 3.0);
                    let bot = Pos2::new(c.x, c.y + 6.2);
                    let bl = Pos2::new(c.x - 5.6, c.y + 3.0);
                    let tl = Pos2::new(c.x - 5.6, c.y - 2.8);
                    let mid = Pos2::new(c.x, c.y + 0.2);
                    p.add(egui::Shape::closed_line(vec![top, tr, br, bot, bl, tl], st));
                    p.line_segment([tl, mid], st);
                    p.line_segment([tr, mid], st);
                    p.line_segment([mid, bot], st);
                }
                2 => {
                    // Palette (Resource Packs)
                    p.circle_stroke(c, 5.8, st);
                    p.circle_filled(Pos2::new(c.x - 2.2, c.y - 2.0), 1.0, col);
                    p.circle_filled(Pos2::new(c.x + 1.8, c.y - 2.4), 1.0, col);
                    p.circle_filled(Pos2::new(c.x - 2.6, c.y + 1.8), 1.0, col);
                    p.circle_filled(Pos2::new(c.x + 1.8, c.y + 2.0), 1.4, col);
                }
                3 => {
                    // Sparkles (Shader Packs)
                    p.add(egui::Shape::closed_line(
                        vec![
                            Pos2::new(c.x - 1.2, c.y - 6.0),
                            Pos2::new(c.x + 0.4, c.y - 1.6),
                            Pos2::new(c.x + 4.8, c.y),
                            Pos2::new(c.x + 0.4, c.y + 1.6),
                            Pos2::new(c.x - 1.2, c.y + 6.0),
                            Pos2::new(c.x - 2.8, c.y + 1.6),
                            Pos2::new(c.x - 7.0, c.y),
                            Pos2::new(c.x - 2.8, c.y - 1.6),
                        ],
                        st,
                    ));
                    p.line_segment([Pos2::new(c.x + 4.5, c.y - 6.2), Pos2::new(c.x + 4.5, c.y - 2.8)], Stroke::new(1.3_f32, col));
                    p.line_segment([Pos2::new(c.x + 2.8, c.y - 4.5), Pos2::new(c.x + 6.2, c.y - 4.5)], Stroke::new(1.3_f32, col));
                }
                _ => {
                    // Package box (Installed)
                    let top = Pos2::new(c.x, c.y - 6.0);
                    let tr = Pos2::new(c.x + 5.6, c.y - 2.8);
                    let br = Pos2::new(c.x + 5.6, c.y + 3.0);
                    let bot = Pos2::new(c.x, c.y + 6.2);
                    let bl = Pos2::new(c.x - 5.6, c.y + 3.0);
                    let tl = Pos2::new(c.x - 5.6, c.y - 2.8);
                    let mid = Pos2::new(c.x, c.y + 0.2);
                    p.add(egui::Shape::closed_line(vec![top, tr, br, bot, bl, tl], st));
                    p.line_segment([tl, mid], st);
                    p.line_segment([tr, mid], st);
                    p.line_segment([mid, bot], st);
                    p.line_segment([Pos2::new(c.x - 2.8, c.y - 4.4), Pos2::new(c.x + 2.8, c.y - 1.2)], Stroke::new(1.2_f32, col));
                }
            }
        };

        ui.horizontal(|ui| {
            let mut tab_rects: Vec<(usize, Rect, &str, &Option<ProjectType>)> = Vec::with_capacity(tab_defs.len());
            ui.spacing_mut().item_spacing.x = 8.0;
            for (idx, lbl, pt_opt) in &tab_defs {
                let badge_extra = if *idx == 4 { 34.0 } else { 0.0 };
                let est_w = lbl.len() as f32 * 7.6 + 46.0 + badge_extra;
                let (r, _) = ui.allocate_exact_size(Vec2::new(est_w, 34.0), Sense::hover());
                tab_rects.push((*idx, r, *lbl, pt_opt));
            }

            // Smooth sliding dark elevated pill matching previous launcher
            if let Some((_, active_r, _, _)) = tab_rects.iter().find(|(idx, _, _, _)| *idx == state.mr_sub_tab) {
                let dt = ui.ctx().input(|i| i.unstable_dt).min(0.05);
                let lx_id = Id::new("mr_pill_x");
                let w_id = Id::new("mr_pill_w");
                let prev_x: f32 = ui.ctx().data(|d| d.get_temp(lx_id).unwrap_or(active_r.left()));
                let prev_w: f32 = ui.ctx().data(|d| d.get_temp(w_id).unwrap_or(active_r.width()));
                let cur_x = super::theme::smooth_exp(prev_x, active_r.left(), dt, 18.0);
                let cur_w = super::theme::smooth_exp(prev_w, active_r.width(), dt, 18.0);
                if (cur_x - active_r.left()).abs() > 0.3 || (cur_w - active_r.width()).abs() > 0.3 {
                    ui.ctx().request_repaint();
                }
                ui.ctx().data_mut(|d| {
                    d.insert_temp(lx_id, cur_x);
                    d.insert_temp(w_id, cur_w);
                });
                let pill_r = Rect::from_min_size(
                    Pos2::new(cur_x, active_r.top()),
                    Vec2::new(cur_w, active_r.height()),
                );
                ui.painter().rect_filled(pill_r, CornerRadius::same(9), Color32::from_rgb(30, 32, 40));
                ui.painter().rect_stroke(
                    pill_r,
                    CornerRadius::same(9),
                    Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 58)),
                    StrokeKind::Inside,
                );
            }

            for (idx, r, lbl, pt_opt) in tab_rects {
                let active = state.mr_sub_tab == idx;
                let resp = ui.interact(r, Id::new("mr_tab").with(idx), Sense::click());
                let hov_t = ui.ctx().animate_bool_with_time(Id::new("mr_tab_h").with(idx), resp.hovered() && !active, 0.13);
                if !active && hov_t > 0.01 {
                    ui.painter().rect_filled(
                        r,
                        CornerRadius::same(9),
                        Color32::from_rgba_unmultiplied(255, 255, 255, (hov_t * 14.0) as u8),
                    );
                }
                let col = if active {
                    Color32::WHITE
                } else {
                    super::theme::lerp_color(Color32::from_rgb(152, 158, 170), Color32::WHITE, hov_t)
                };
                let icon_c = Pos2::new(r.left() + 18.0, r.center().y);
                draw_cat_icon(ui.painter(), idx, icon_c, col);
                ui.painter().text(
                    Pos2::new(r.left() + 33.0, r.center().y),
                    egui::Align2::LEFT_CENTER,
                    lbl,
                    FontId::new(13.5, egui::FontFamily::Name("SemiBold".into())),
                    col,
                );
                if idx == 4 {
                    let badge_r = Rect::from_center_size(
                        Pos2::new(r.right() - 20.0, r.center().y),
                        Vec2::new(26.0, 20.0),
                    );
                    ui.painter().rect_filled(badge_r, CornerRadius::same(10), Color32::from_rgb(24, 26, 33));
                    ui.painter().rect_stroke(
                        badge_r,
                        CornerRadius::same(10),
                        Stroke::new(1.0_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 28)),
                        StrokeKind::Inside,
                    );
                    ui.painter().text(
                        badge_r.center(),
                        egui::Align2::CENTER_CENTER,
                        installed_count.to_string(),
                        FontId::new(11.0, egui::FontFamily::Name("SemiBold".into())),
                        Color32::from_rgb(176, 182, 194),
                    );
                }
                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() && state.mr_sub_tab != idx {
                    state.mr_sub_tab = idx;
                    if let Some(pt) = pt_opt {
                        state.mr_type = pt.clone();
                        if idx >= 2 {
                            state.mr_loader = "all".to_string();
                        } else if let Some(inst) = state.instances.iter().find(|i| Some(&i.id) == state.selected_instance_id.as_ref()) {
                            state.mr_loader = inst.loader.clone();
                        }
                        state.mr_offset = 0;
                        state.search_modrinth(&ctx);
                    }
                }
            }

            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                if state.mr_sub_tab < 4 {
                    if let Some(res) = &state.mr_results {
                        ui.label(
                            RichText::new(format!("{} results", format_compact(res.total_hits)))
                                .size(12.0)
                                .color(TEXT_MUTED),
                        );
                    }
                }
            });
        });
        ui.add_space(12.0);

        if state.mr_sub_tab == 4 {
            draw_modrinth_installed_tab(ui, state, &ctx);
            return;
        }

        // 3. Filter Toolbar (Search bar + Searchable MC Version + Loader + Sort)
        let target_ver = state
            .instances
            .iter()
            .find(|i| Some(&i.id) == state.selected_instance_id.as_ref())
            .map(|i| i.version.clone());

        ui.horizontal_wrapped(|ui| {
            let mut enter = false;
            Frame::new()
                .fill(Color32::from_rgb(13, 14, 18))
                .stroke(Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 36)))
                .corner_radius(CornerRadius::same(10))
                .inner_margin(Margin::symmetric(12, 8))
                .show(ui, |ui| {
                    ui.horizontal(|ui| {
                        let (sr, _) = ui.allocate_exact_size(Vec2::splat(16.0), Sense::hover());
                        super::widgets::draw_search_icon(ui.painter(), sr.center(), 16.0, Color32::from_rgb(168, 174, 186));
                        ui.add_space(4.0);
                        let te = ui.add(
                            egui::TextEdit::singleline(&mut state.mr_query)
                                .frame(false)
                                .font(FontId::new(13.5, egui::FontFamily::Name("Medium".into())))
                                .hint_text("Search mods, modpacks, shaders...")
                                .desired_width(268.0),
                        );
                        enter = te.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter));
                    });
                });

            let (sr_r, sr_resp) = ui.allocate_exact_size(Vec2::new(108.0, 38.0), Sense::click());
            let sh = ui.ctx().animate_bool_with_time(Id::new("mr_search_h"), sr_resp.hovered(), 0.13);
            let sp = ui.ctx().animate_bool_with_time(Id::new("mr_search_p"), sr_resp.is_pointer_button_down_on(), 0.08);
            let draw_sr = sr_r
                .translate(Vec2::new(0.0, -1.2 * sh + 1.0 * sp))
                .scale_from_center(1.0 - sp * 0.025);
            super::widgets::draw_emerald_cyan_pill(ui.painter(), draw_sr, 10, sh);
            ui.painter().text(
                draw_sr.center(),
                egui::Align2::CENTER_CENTER,
                "SEARCH",
                FontId::new(13.5, egui::FontFamily::Name("SemiBold".into())),
                Color32::from_rgb(10, 11, 14),
            );
            if enter || sr_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                state.mr_offset = 0;
                state.search_modrinth(&ctx);
            }

            // Searchable MC Version dropdown
            let mut ver_items: Vec<(String, String)> = vec![("".to_string(), "All Versions".to_string())];
            if let Some(ref tv) = target_ver {
                ver_items.push((tv.clone(), format!("\u{2605} {} (Target)", tv)));
            }
            if let Some(m) = &state.manifest {
                for v in m.versions.iter().filter(|v| v.version_type == "release").take(45) {
                    if target_ver.as_deref() != Some(v.id.as_str()) {
                        ver_items.push((v.id.clone(), v.id.clone()));
                    }
                }
            }
            let ver_lbl = if state.mr_game_version.trim().is_empty() {
                "All Versions".to_string()
            } else {
                format!("MC {}", state.mr_game_version)
            };
            if let Some(chosen_ver) = moon_dropdown_searchable(
                ui,
                "mr_ver_dd",
                &ver_lbl,
                148.0,
                32.0,
                &ver_items,
                true,
                "Search MC version...",
            ) {
                state.mr_game_version = chosen_ver;
                state.mr_offset = 0;
                state.search_modrinth(&ctx);
            }

            // Loader selector (Universal pill on Resource Packs & Shaders)
            if state.mr_sub_tab < 2 {
                let loader_items = vec![
                    ("all".to_string(), "All Loaders".to_string()),
                    ("fabric".to_string(), "Fabric".to_string()),
                    ("forge".to_string(), "Forge".to_string()),
                    ("neoforge".to_string(), "NeoForge".to_string()),
                    ("quilt".to_string(), "Quilt".to_string()),
                ];
                let ldr_lbl = match state.mr_loader.as_str() {
                    "fabric" => "Fabric",
                    "forge" => "Forge",
                    "neoforge" => "NeoForge",
                    "quilt" => "Quilt",
                    _ => "All Loaders",
                };
                if let Some(chosen_ldr) = moon_dropdown(ui, "mr_ldr_dd", ldr_lbl, 128.0, 32.0, &loader_items) {
                    state.mr_loader = chosen_ldr;
                    state.mr_offset = 0;
                    state.search_modrinth(&ctx);
                }
            } else {
                Frame::new()
                    .fill(BG_CARD_ELEVATED)
                    .stroke(Stroke::new(1.0_f32, BORDER_DEFAULT))
                    .corner_radius(CornerRadius::same(RADIUS_BUTTON))
                    .inner_margin(Margin::symmetric(12, 7))
                    .show(ui, |ui| {
                        ui.label(RichText::new("Universal").size(12.0).color(TEXT_SECONDARY));
                    });
            }

            // Sort dropdown
            let sort_items = vec![
                ("downloads".to_string(), "Most Downloaded".to_string()),
                ("relevance".to_string(), "Relevance".to_string()),
                ("follows".to_string(), "Popularity".to_string()),
                ("updated".to_string(), "Recently Updated".to_string()),
                ("newest".to_string(), "Newest".to_string()),
            ];
            let sort_lbl = match state.mr_sort {
                SortOrder::Downloads => "Most Downloaded",
                SortOrder::Relevance => "Relevance",
                SortOrder::Follows => "Popularity",
                SortOrder::Updated => "Recently Updated",
                SortOrder::Newest => "Newest",
            };
            if let Some(chosen_sort) = moon_dropdown(ui, "mr_sort_dd", sort_lbl, 152.0, 32.0, &sort_items) {
                state.mr_sort = match chosen_sort.as_str() {
                    "relevance" => SortOrder::Relevance,
                    "follows" => SortOrder::Follows,
                    "updated" => SortOrder::Updated,
                    "newest" => SortOrder::Newest,
                    _ => SortOrder::Downloads,
                };
                state.mr_offset = 0;
                state.search_modrinth(&ctx);
            }
        });
        ui.add_space(14.0);

        // 4. Skeleton Loading State (3-column skeleton grid)
        if state.mr_loading {
            let cols_n = if ui.available_width() >= 900.0 { 3 } else { 2 };
            for _row in 0..2 {
                ui.columns(cols_n, |cols| {
                    for c in cols.iter_mut() {
                        super::widgets::skeleton_rect(c, Vec2::new(c.available_width(), 156.0), RADIUS_CARD);
                    }
                });
                ui.add_space(12.0);
            }
            return;
        }

        // 5. 3-Column Modrinth Grid Cards
        egui::ScrollArea::vertical().show(ui, |ui| {
            let Some(res) = state.mr_results.clone() else {
                return;
            };
            if res.hits.is_empty() {
                moon_card(ui, "mr_empty", |ui| {
                    ui.label(RichText::new("No matching projects found on Modrinth.").color(TEXT_SECONDARY));
                });
                return;
            }
            let installed_pids: std::collections::HashSet<String> = state
                .content_items
                .iter()
                .filter_map(|it| it.project_id.clone())
                .collect();
            let cols_n = if ui.available_width() >= 900.0 { 3 } else { 2 };

            for chunk in res.hits.chunks(cols_n) {
                ui.columns(cols_n, |cols| {
                    for (ci, hit) in chunk.iter().enumerate() {
                        let col = &mut cols[ci];
                        draw_modrinth_grid_card(col, state, &ctx, hit, installed_pids.contains(&hit.project_id));
                    }
                });
                ui.add_space(12.0);
            }

            ui.add_space(4.0);
            ui.horizontal(|ui| {
                if state.mr_offset >= 20 && moon_secondary_button(ui, "\u{2190} Previous", Vec2::new(104.0, 32.0)).clicked() {
                    state.mr_offset -= 20;
                    state.search_modrinth(&ctx);
                }
                let page_num = state.mr_offset / 20 + 1;
                let total_pages = ((res.total_hits + 19) / 20).max(1);
                ui.label(RichText::new(format!("Page {} of {}", page_num, total_pages)).size(12.0).color(TEXT_MUTED));
                if (state.mr_offset as u64 + 20) < res.total_hits && moon_secondary_button(ui, "Next \u{2192}", Vec2::new(100.0, 32.0)).clicked() {
                    state.mr_offset += 20;
                    state.search_modrinth(&ctx);
                }
            });
            ui.add_space(12.0);
        });
    }

    fn draw_modrinth_grid_card(
        ui: &mut Ui,
        state: &mut LauncherState,
        ctx: &egui::Context,
        hit: &crate::provider::types::SearchResultHit,
        is_installed: bool,
    ) {
        let card_id = Id::new("mr_grid_card").with(&hit.project_id);
        let slot_w = ui.available_width();
        let slot_h = 158.0;
        let (slot_rect, _) = ui.allocate_exact_size(Vec2::new(slot_w, slot_h), Sense::hover());

        let ptr = ui.input(|i| i.pointer.hover_pos());
        let is_hovered = ptr.map_or(false, |p| slot_rect.contains(p));
        let hov_t = super::theme::ease_out_quint(
            ui.ctx().animate_bool_with_time(card_id.with("h"), is_hovered, 0.14),
        );
        let card_rect = slot_rect.translate(Vec2::new(0.0, -2.5 * hov_t));

        let bg = lerp_color(
            Color32::from_rgba_unmultiplied(18, 20, 25, 212),
            Color32::from_rgba_unmultiplied(28, 32, 40, 232),
            hov_t,
        );
        let border = if is_installed {
            lerp_color(Color32::from_rgba_unmultiplied(27, 217, 106, 95), Color32::from_rgba_unmultiplied(34, 211, 238, 175), hov_t)
        } else {
            lerp_color(Color32::from_rgba_unmultiplied(255, 255, 255, 22), Color32::from_rgba_unmultiplied(27, 217, 106, 125), hov_t)
        };
        if hov_t > 0.02 {
            ui.painter().rect_filled(
                card_rect.expand(1.5),
                CornerRadius::same(RADIUS_CARD + 1),
                Color32::from_rgba_unmultiplied(27, 217, 106, (hov_t * 20.0) as u8),
            );
        }

        if is_installed {
            // Paint full rounded emerald backing and overlay card fill shifted right by 3.5px
            // so the green accent hugs the exact curved left corners top-to-bottom with zero box edges.
            ui.painter().rect_filled(card_rect, CornerRadius::same(RADIUS_CARD), Color32::from_rgb(27, 217, 106));
            let inner_card = Rect::from_min_max(
                Pos2::new(card_rect.left() + 3.5, card_rect.top()),
                card_rect.max,
            );
            ui.painter().rect_filled(inner_card, CornerRadius::same(RADIUS_CARD), bg);
        } else {
            ui.painter().rect_filled(card_rect, CornerRadius::same(RADIUS_CARD), bg);
        }
        // Lively diagonal satin shine sweep (gentle continuous sweep on installed cards, bright on hover)
        if is_installed || hov_t > 0.05 {
            let t_s = ui.input(|i| i.time) as f32;
            let seed_off = (hit.project_id.bytes().fold(0u32, |acc, b| acc.wrapping_add(b as u32)) % 17) as f32 * 0.07;
            let phase = (t_s * 0.34 + seed_off) % 1.0;
            let inner = Rect::from_min_max(
                Pos2::new(card_rect.left() + RADIUS_CARD as f32 + 2.0, card_rect.top()),
                Pos2::new(card_rect.right() - RADIUS_CARD as f32 - 2.0, card_rect.bottom()),
            );
            if phase < 0.45 && inner.width() > 20.0 {
                let sweep = (phase / 0.45) * 1.4 - 0.2;
                let sx = inner.left() + inner.width() * sweep;
                let sw = 48.0_f32;
                let edge = (sweep.min(1.0 - sweep) * 4.0).clamp(0.0, 1.0);
                let peak = (edge * (if is_installed { 14.0 } else { 0.0 } + hov_t * 24.0)) as u8;
                let p_sh = ui.painter_at(inner);
                let mut m = egui::Mesh::default();
                let c0 = Color32::from_rgba_unmultiplied(255, 255, 255, 0);
                let c1 = Color32::from_rgba_unmultiplied(255, 255, 255, peak);
                let skew = 28.0_f32;
                m.colored_vertex(Pos2::new(sx - sw, inner.top()), c0);
                m.colored_vertex(Pos2::new(sx, inner.top()), c1);
                m.colored_vertex(Pos2::new(sx + sw, inner.top()), c0);
                m.colored_vertex(Pos2::new(sx - sw - skew, inner.bottom()), c0);
                m.colored_vertex(Pos2::new(sx - skew, inner.bottom()), c1);
                m.colored_vertex(Pos2::new(sx + sw - skew, inner.bottom()), c0);
                m.add_triangle(0, 1, 4);
                m.add_triangle(0, 4, 3);
                m.add_triangle(1, 2, 5);
                m.add_triangle(1, 5, 4);
                p_sh.add(egui::Shape::mesh(m));
            }
            if is_installed {
                ui.ctx().request_repaint();
            }
        }
        ui.painter().rect_stroke(card_rect, CornerRadius::same(RADIUS_CARD), Stroke::new(1.5_f32, border), StrokeKind::Inside);

        let body = card_rect.shrink(14.0);
        let mut open_details = false;
        let mut trigger_quick = false;

        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(body), |ui| {
            ui.vertical(|ui| {
                // Header row: 44x44 Icon | Title + Author | Quick Action Button
                ui.horizontal(|ui| {
                    let (icon_r, _) = ui.allocate_exact_size(Vec2::splat(42.0), Sense::hover());
                    ui.painter().rect_filled(icon_r, CornerRadius::same(10), BG_INPUT);
                    if let Some(tex) = hit.icon_url.as_ref().and_then(|url| state.textures.get_or_fetch(url)) {
                        draw_rounded_texture(ui.painter(), icon_r, tex, 10, Color32::WHITE);
                    } else {
                        let initial = hit.title.chars().next().unwrap_or('M').to_uppercase().to_string();
                        ui.painter().text(icon_r.center(), egui::Align2::CENTER_CENTER, initial, FontId::new(16.0, egui::FontFamily::Name("SemiBold".into())), TEXT_SECONDARY);
                    }
                    ui.painter().rect_stroke(icon_r, CornerRadius::same(10), Stroke::new(1.0_f32, BORDER_DEFAULT), StrokeKind::Inside);

                    let meta_w = (body.width() - 42.0 - 38.0 - 16.0).max(80.0);
                    ui.allocate_ui(Vec2::new(meta_w, 42.0), |ui| {
                        ui.vertical(|ui| {
                            ui.horizontal(|ui| {
                                ui.add(
                                    egui::Label::new(
                                        RichText::new(&hit.title)
                                            .font(FontId::new(14.0, egui::FontFamily::Name("SemiBold".into())))
                                            .color(TEXT_PRIMARY),
                                    )
                                    .truncate(),
                                );
                            });
                            ui.add_space(2.0);
                            let yr = hit.date_modified.get(..4).unwrap_or("");
                            let sub = if is_installed {
                                format!("by {} \u{00B7} Installed", hit.author)
                            } else if !yr.is_empty() {
                                format!("by {} \u{00B7} {}", hit.author, yr)
                            } else {
                                format!("by {}", hit.author)
                            };
                            ui.add(
                                egui::Label::new(
                                    RichText::new(sub)
                                        .size(11.5)
                                        .color(if is_installed { ACCENT_GREEN } else { TEXT_MUTED }),
                                )
                                .truncate(),
                            );
                        });
                    });

                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        let btn_bg = if is_installed {
                            Color32::from_rgb(16, 185, 129)
                        } else if is_hovered {
                            ACCENT_WHITE
                        } else {
                            BG_CARD_ELEVATED
                        };
                        let btn_fg = if is_installed {
                            Color32::WHITE
                        } else if is_hovered {
                            BG_WINDOW
                        } else {
                            TEXT_PRIMARY
                        };
                        let (btn_r, btn_resp) = ui.allocate_exact_size(Vec2::splat(30.0), Sense::click());
                        let bh = ui.ctx().animate_bool_with_time(card_id.with("qb_h"), btn_resp.hovered(), 0.13);
                        let bp = ui.ctx().animate_bool_with_time(card_id.with("qb_p"), btn_resp.is_pointer_button_down_on(), 0.08);
                        let draw_br = btn_r
                            .translate(Vec2::new(0.0, -1.0 * bh + 0.8 * bp))
                            .scale_from_center(1.0 + bh * 0.06 - bp * 0.06);
                        ui.painter().rect_filled(draw_br, CornerRadius::same(RADIUS_BUTTON), btn_bg);
                        if !is_installed && !is_hovered {
                            ui.painter().rect_stroke(draw_br, CornerRadius::same(RADIUS_BUTTON), Stroke::new(1.25_f32, BORDER_HOVER), StrokeKind::Inside);
                        }
                        if is_installed {
                            super::widgets::draw_check_icon(ui.painter(), draw_br.center(), 14.0, btn_fg);
                        } else {
                            super::widgets::draw_download_mini_icon(ui.painter(), draw_br.center(), 14.0, btn_fg);
                        }
                        if btn_resp
                            .on_hover_cursor(egui::CursorIcon::PointingHand)
                            .on_hover_text(if is_installed { "Installed — click for versions" } else { "Quick install" })
                            .clicked()
                        {
                            trigger_quick = true;
                        }
                    });
                });

                ui.add_space(10.0);

                // Middle description (word-safe 2-line preview so 3rd line never clips half-cut)
                let desc_text = if hit.description.chars().count() > 86 {
                    let cut: String = hit.description.chars().take(86).collect();
                    let trimmed = cut.rfind(' ').map(|i| &cut[..i]).unwrap_or(&cut);
                    format!("{}...", trimmed.trim_end_matches(&[' ', ',', '.', ';'][..]))
                } else {
                    hit.description.clone()
                };
                let desc_r = Rect::from_min_size(ui.cursor().min, Vec2::new(body.width(), 36.0));
                ui.allocate_new_ui(egui::UiBuilder::new().max_rect(desc_r), |ui| {
                    ui.set_clip_rect(ui.clip_rect().intersect(desc_r));
                    ui.add(
                        egui::Label::new(
                            RichText::new(desc_text)
                                .size(11.5)
                                .color(TEXT_SECONDARY),
                        )
                        .wrap(),
                    );
                });
                ui.advance_cursor_after_rect(desc_r);
                ui.add_space(8.0);

                // Bottom footer: vector downloads + stars + max 2 compact categories
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 4.0;
                    let (dl_r, _) = ui.allocate_exact_size(Vec2::splat(12.0), Sense::hover());
                    super::widgets::draw_download_mini_icon(ui.painter(), dl_r.center(), 12.0, TEXT_SECONDARY);
                    ui.label(
                        RichText::new(format_compact(hit.downloads))
                            .size(11.0)
                            .color(TEXT_SECONDARY),
                    );
                    ui.add_space(3.0);
                    ui.label(RichText::new("\u{00B7}").size(11.0).color(TEXT_MUTED));
                    ui.add_space(3.0);
                    let (st_r, _) = ui.allocate_exact_size(Vec2::splat(12.0), Sense::hover());
                    super::widgets::draw_star_icon(ui.painter(), st_r.center(), 12.0, TEXT_MUTED);
                    ui.label(
                        RichText::new(format_compact(hit.follows))
                            .size(11.0)
                            .color(TEXT_MUTED),
                    );
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        for cat in hit.categories.iter().take(2) {
                            Frame::new()
                                .fill(BG_CARD_ELEVATED)
                                .stroke(Stroke::new(1.0_f32, BORDER_DEFAULT))
                                .corner_radius(CornerRadius::same(5))
                                .inner_margin(Margin::symmetric(7, 2))
                                .show(ui, |ui| {
                                    ui.label(RichText::new(cat).size(10.0).color(TEXT_SECONDARY));
                                });
                        }
                    });
                });
            });
        });

        let click_r = Rect::from_min_max(card_rect.min, Pos2::new(card_rect.right() - 44.0, card_rect.bottom()));
        if ui.interact(click_r, card_id.with("click"), Sense::click()).on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
            open_details = true;
        }

        if open_details || trigger_quick {
            let pid = hit.project_id.clone();
            let tx = state.tx.clone();
            let loaders = if state.mr_loader.is_empty() || state.mr_loader == "all" {
                None
            } else {
                Some(vec![state.mr_loader.clone()])
            };
            let gv = if state.mr_game_version.trim().is_empty() {
                None
            } else {
                Some(vec![state.mr_game_version.trim().to_string()])
            };
            state.spawn(ctx, async move {
                let _ = tx.send(UiMsg::ModrinthProjectLoaded(crate::provider::modrinth_get_project(pid.clone()).await));
                let _ = tx.send(UiMsg::ModrinthVersionsLoaded(crate::provider::modrinth_list_versions(pid, loaders, gv, None).await));
            });
        }
    }

    fn draw_modrinth_installed_tab(ui: &mut Ui, state: &mut LauncherState, ctx: &egui::Context) {
        let Some(inst_id) = state.selected_instance_id.clone() else {
            moon_card(ui, "mr_inst_none", |ui| {
                ui.label(RichText::new("Select a target instance above to view its installed content.").color(TEXT_SECONDARY));
            });
            return;
        };

        ui.horizontal_wrapped(|ui| {
            for (val, lbl) in [
                ("all", "All"),
                ("mods", "Mods"),
                ("resourcepacks", "Resource Packs"),
                ("shaderpacks", "Shaders"),
                ("datapacks", "Data Packs"),
            ] {
                let active = state.mr_installed_filter == val;
                let w = (lbl.len() as f32 * 7.4 + 22.0).max(58.0);
                let resp = if active {
                    moon_primary_button(ui, lbl, Vec2::new(w, 30.0))
                } else {
                    moon_secondary_button(ui, lbl, Vec2::new(w, 30.0))
                };
                if resp.clicked() {
                    state.mr_installed_filter = val.to_string();
                }
            }
            ui.add_space(6.0);
            Frame::new()
                .fill(BG_INPUT)
                .stroke(Stroke::new(1.0_f32, BORDER_DEFAULT))
                .corner_radius(CornerRadius::same(RADIUS_BUTTON))
                .inner_margin(Margin::symmetric(10, 5))
                .show(ui, |ui| {
                    ui.add(
                        egui::TextEdit::singleline(&mut state.mr_installed_search)
                            .frame(false)
                            .hint_text("Filter installed items...")
                            .desired_width(210.0),
                    );
                });
        });
        ui.add_space(12.0);

        let q = state.mr_installed_search.trim().to_lowercase();
        let filtered: Vec<_> = state
            .content_items
            .iter()
            .filter(|it| state.mr_installed_filter == "all" || it.category == state.mr_installed_filter)
            .filter(|it| q.is_empty() || it.display_name.to_lowercase().contains(&q) || it.filename.to_lowercase().contains(&q))
            .cloned()
            .collect();

        if filtered.is_empty() {
            moon_card(ui, "mr_inst_empty", |ui| {
                ui.label(RichText::new("No matching installed items in this category.").color(TEXT_SECONDARY));
            });
            return;
        }

        egui::ScrollArea::vertical().show(ui, |ui| {
            for item in filtered {
                moon_card(ui, ("mr_inst_row", &item.id), |ui| {
                    ui.horizontal(|ui| {
                        ui.spacing_mut().item_spacing.x = 12.0;
                        let (ir, _) = ui.allocate_exact_size(Vec2::splat(40.0), Sense::hover());
                        ui.painter().rect_filled(ir, CornerRadius::same(9), super::theme::BG_INPUT);
                        if let Some(tex) = item.icon_url.as_ref().and_then(|url| state.textures.get_or_fetch(url)) {
                            super::widgets::draw_rounded_texture(ui.painter(), ir, tex, 9, Color32::WHITE);
                        } else {
                            let ch = item.display_name.chars().next().unwrap_or('M').to_uppercase().to_string();
                            ui.painter().text(ir.center(), egui::Align2::CENTER_CENTER, ch, FontId::new(16.0, egui::FontFamily::Name("Bold".into())), TEXT_SECONDARY);
                        }
                        ui.painter().rect_stroke(ir, CornerRadius::same(9), Stroke::new(1.0_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 26)), StrokeKind::Inside);
                        ui.vertical(|ui| {
                            ui.spacing_mut().item_spacing.y = 4.0;
                            ui.with_layout(egui::Layout::left_to_right(Align::Center), |ui| {
                                ui.spacing_mut().item_spacing.x = 8.0;
                                ui.label(RichText::new(&item.display_name).size(14.0).strong().color(TEXT_PRIMARY));
                                if let Some(v) = &item.version_number {
                                    moon_badge(ui, v, super::theme::ACCENT_GOLD);
                                }
                                moon_badge(ui, &item.category, ACCENT_BLUE);
                            });
                            let sz_kb = item.file_size as f32 / 1024.0;
                            let sz_str = if sz_kb >= 1024.0 {
                                format!("{:.1} MB", sz_kb / 1024.0)
                            } else {
                                format!("{:.0} KB", sz_kb)
                            };
                            ui.label(RichText::new(format!("{} \u{00B7} {}", item.filename, sz_str)).size(11.5).color(TEXT_MUTED));
                        });
                        ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                            ui.spacing_mut().item_spacing.x = 12.0;
                            if moon_danger_button(ui, "Remove", Vec2::new(78.0, 30.0)).clicked() {
                                let _ = crate::instance::content_remove_item(inst_id.clone(), item.category.clone(), item.filename.clone());
                                state.load_instance_content(ctx, inst_id.clone());
                            }
                            let mut en = item.enabled;
                            if moon_toggle(ui, &mut en).changed() {
                                let _ = crate::instance::content_toggle_item(inst_id.clone(), item.category.clone(), item.filename.clone(), en);
                                state.load_instance_content(ctx, inst_id.clone());
                            }
                        });
                    });
                });
                ui.add_space(6.0);
            }
            ui.add_space(10.0);
        });
    }

    pub fn draw_project_details_modal(ctx: &egui::Context, state: &mut LauncherState) {
        let mut open = state.modal_project_details;
        let proj = state.mr_selected_project.clone();
        let title = proj.as_ref().map(|p| p.title.clone()).unwrap_or_else(|| "Project".to_string());
        moon_modal(ctx, "modal_mr_proj", 640.0, &title, &mut open, |ui, _| {
            if let Some(p) = &proj {
                ui.label(RichText::new(&p.description).color(TEXT_SECONDARY));
                ui.add_space(10.0);
                ui.horizontal(|ui| {
                    ui.label("Target Instance:");
                    let sel_name = state.instances.iter().find(|i| Some(&i.id) == state.selected_instance_id.as_ref()).map(|i| {
                        if i.name.contains(&i.version) { i.name.clone() } else { format!("{} ({})", i.name, i.version) }
                    }).unwrap_or_else(|| "None".to_string());
                    let items: Vec<(String, String)> = state
                        .instances
                        .iter()
                        .map(|inst| {
                            let lbl = if inst.name.contains(&inst.version) {
                                inst.name.clone()
                            } else {
                                format!("{} ({})", inst.name, inst.version)
                            };
                            (inst.id.clone(), lbl)
                        })
                        .collect();
                    if let Some(chosen) = moon_dropdown(ui, "mr_target_inst_dd", &sel_name, 260.0, 32.0, &items) {
                        state.select_instance(ctx, chosen, true);
                    }
                });
                ui.add_space(10.0);
                let versions_snap: Vec<_> = state.mr_project_versions.iter().take(15).cloned().collect();
                egui::ScrollArea::vertical().max_height(280.0).show(ui, |ui| {
                    for ver in versions_snap {
                        moon_card(ui, ("mr_ver", &ver.id), |ui| {
                            ui.horizontal(|ui| {
                                ui.vertical(|ui| {
                                    ui.label(RichText::new(&ver.name).size(14.0).strong().color(TEXT_PRIMARY));
                                    ui.label(RichText::new(format!("{} \u{2022} {} \u{2022} {}", ver.version_number, ver.version_type, ver.game_versions.join(", "))).size(12.0).color(TEXT_MUTED));
                                });
                                ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                                    if moon_primary_button(ui, "Install", Vec2::new(86.0, 30.0)).clicked() {
                                        if p.project_type == "modpack" {
                                            if let Some(f) = ver.files.first() {
                                                state.mr_installing = true;
                                                let (bus, tx, url, name) = (state.event_bus.clone(), state.tx.clone(), f.url.clone(), Some(p.title.clone()));
                                                state.spawn(ctx, async move {
                                                    let _ = tx.send(UiMsg::ModpackInstalled(crate::provider::modrinth_install_modpack(bus, url, name).await));
                                                });
                                            }
                                        } else if let Some(inst) = state.instances.iter().find(|i| Some(&i.id) == state.selected_instance_id.as_ref()).cloned() {
                                            let (vid, tx) = (ver.id.clone(), state.tx.clone());
                                            state.spawn(ctx, async move {
                                                let _ = tx.send(UiMsg::ModrinthDepsResolved(crate::provider::modrinth_resolve_dependencies(vid, inst.version, inst.loader).await));
                                            });
                                        } else {
                                            state.push_toast(ctx, ToastKind::Warning, "Create or select an instance first.");
                                        }
                                    }
                                });
                            });
                        });
                        ui.add_space(6.0);
                    }
                });
            }
        });
        state.modal_project_details = open;
    }

    pub fn draw_deps_modal(ctx: &egui::Context, state: &mut LauncherState) {
        let mut open = state.modal_deps;
        let deps = state.mr_deps_result.clone();
        moon_modal(ctx, "modal_mr_deps", 520.0, "Confirm Installation & Dependencies", &mut open, |ui, open| {
            if let Some(d) = &deps {
                ui.label(RichText::new(format!("Installing {} ({})", d.root_project_name, d.root_version.version_number)).size(15.0).strong().color(TEXT_PRIMARY));
                if !d.required.is_empty() {
                    ui.add_space(8.0);
                    ui.label(RichText::new("Required Dependencies:").color(TEXT_SECONDARY));
                    for req in &d.required { ui.label(format!("\u{2022} {} ({})", req.project_name, req.version_number)); }
                }
                ui.add_space(14.0);
                if !state.mr_installing && moon_primary_button(ui, "Install All", Vec2::new(140.0, 36.0)).clicked() {
                    if let (Some(inst_id), Some(proj)) = (state.selected_instance_id.clone(), state.mr_selected_project.clone()) {
                        state.mr_installing = true;
                        let cat = match proj.project_type.as_str() {
                            "resourcepack" => "resourcepacks", "shader" => "shaderpacks", "datapack" => "datapacks", _ => "mods",
                        }.to_string();
                        let (d_c, bus, tx) = (d.clone(), state.event_bus.clone(), state.tx.clone());
                        state.spawn(ctx, async move {
                            let mut err: Option<String> = None;
                            if let Some(f) = d_c.root_version.files.iter().find(|f| f.primary).or_else(|| d_c.root_version.files.first()) {
                                let meta = ContentMeta {
                                    project_id: Some(proj.id.clone()), project_name: Some(proj.title.clone()),
                                    version_id: Some(d_c.root_version.id.clone()), version_number: Some(d_c.root_version.version_number.clone()),
                                    icon_url: proj.icon_url.clone(), source: "modrinth".to_string(),
                                    sha1: f.hashes.get("sha1").cloned(), sha512: f.hashes.get("sha512").cloned(), installed_at: 0,
                                };
                                if let Err(e) = crate::instance::content_install_item(bus.clone(), inst_id.clone(), cat, f.url.clone(), f.filename.clone(), f.hashes.get("sha1").cloned(), f.hashes.get("sha512").cloned(), Some(meta)).await {
                                    err = Some(e);
                                }
                            }
                            if err.is_none() {
                                for req in d_c.required {
                                    let meta = ContentMeta {
                                        project_id: Some(req.project_id), project_name: Some(req.project_name),
                                        version_id: Some(req.version_id), version_number: Some(req.version_number),
                                        icon_url: None, source: "modrinth".to_string(), sha1: req.sha1.clone(), sha512: req.sha512.clone(), installed_at: 0,
                                    };
                                    if let Err(e) = crate::instance::content_install_item(bus.clone(), inst_id.clone(), "mods".to_string(), req.download_url, req.file_name, req.sha1, req.sha512, Some(meta)).await {
                                        err = Some(e); break;
                                    }
                                }
                            }
                            let _ = tx.send(UiMsg::ModrinthInstalled(match err { Some(e) => Err(e), None => Ok(()) }));
                        });
                    }
                }
                if moon_secondary_button(ui, "Cancel", Vec2::new(90.0, 36.0)).clicked() { *open = false; }
            }
        });
        state.modal_deps = open;
    }
}

pub mod views_accounts {
    use egui::{Align, Color32, CornerRadius, FontId, Id, Pos2, RichText, Sense, Stroke, StrokeKind, Vec2};
    use crate::auth::types::AccountType;
    use super::state::{LauncherState, UiMsg};
    use super::theme::{ACCENT_BLUE, ACCENT_GOLD, ACCENT_GREEN, TEXT_MUTED, TEXT_PRIMARY, TEXT_SECONDARY};
    use super::widgets::{
        moon_badge, moon_danger_button, moon_modal,
        moon_primary_button, moon_secondary_button, moon_text_input,
    };

    pub fn draw_accounts_modal(ctx: &egui::Context, state: &mut LauncherState) {
        let mut open = state.modal_accounts;
        let tab_id = Id::new("acc_mgr_tab");
        let add_mode_id = Id::new("acc_mgr_add_mode");
        let mut tab: u8 = ctx.data(|d| d.get_temp(tab_id)).unwrap_or(0); // 0=Linked Accounts, 1=+ Add Account
        let mut add_mode: u8 = ctx.data(|d| d.get_temp(add_mode_id)).unwrap_or(0); // 0=Microsoft, 1=Offline

        moon_modal(ctx, "modal_accounts", 560.0, "Account Manager", &mut open, |ui, _| {
            let full_w = ui.available_width();
            ui.label(
                RichText::new("Manage Microsoft and offline player profiles.")
                    .size(12.0)
                    .color(TEXT_MUTED),
            );
            ui.add_space(12.0);

            // Segmented Tabs: Linked Accounts (N) | + Add Account
            let seg_frame = egui::Frame::new()
                .fill(Color32::from_rgb(12, 14, 19))
                .stroke(Stroke::new(1.25_f32, Color32::from_rgb(38, 42, 52)))
                .corner_radius(CornerRadius::same(10))
                .inner_margin(egui::Margin::same(4));
            seg_frame.show(ui, |ui| {
                ui.set_width(full_w - 8.0);
                let tw = (full_w - 14.0) * 0.5;
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 6.0;
                    for (idx, lbl) in [
                        (0u8, format!("Linked Accounts ({})", state.accounts.len())),
                        (1u8, "+ Add Account".to_string()),
                    ] {
                        let active = tab == idx;
                        let (r, resp) = ui.allocate_exact_size(Vec2::new(tw, 34.0), Sense::click());
                        if active {
                            ui.painter().rect_filled(r, CornerRadius::same(7), Color32::from_rgb(28, 32, 42));
                            ui.painter().rect_stroke(r, CornerRadius::same(7), Stroke::new(1.25_f32, Color32::from_rgb(76, 84, 102)), StrokeKind::Inside);
                        } else if resp.hovered() {
                            ui.painter().rect_filled(r, CornerRadius::same(7), Color32::from_rgb(20, 23, 30));
                        }
                        ui.painter().text(
                            r.center(),
                            egui::Align2::CENTER_CENTER,
                            lbl,
                            FontId::new(12.5, egui::FontFamily::Name("SemiBold".into())),
                            if active { TEXT_PRIMARY } else { TEXT_MUTED },
                        );
                        if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                            tab = idx;
                        }
                    }
                });
            });
            ui.add_space(14.0);

            if tab == 0 {
                // Linked Accounts Tab (matches reference screenshot 7)
                egui::ScrollArea::vertical().min_scrolled_height(180.0).max_height(310.0).show(ui, |ui| {
                    if state.accounts.is_empty() {
                        egui::Frame::new()
                            .fill(Color32::from_rgb(16, 18, 24))
                            .stroke(Stroke::new(1.25_f32, Color32::from_rgb(40, 44, 54)))
                            .corner_radius(CornerRadius::same(10))
                            .inner_margin(egui::Margin::symmetric(16, 26))
                            .show(ui, |ui| {
                                ui.set_width(ui.available_width());
                                ui.vertical_centered(|ui| {
                                    ui.label(RichText::new("No accounts linked yet.").size(13.0).color(TEXT_SECONDARY));
                                });
                            });
                    }
                    for acc in state.accounts.clone() {
                        egui::Frame::new()
                            .fill(Color32::from_rgb(18, 20, 26))
                            .stroke(Stroke::new(
                                if acc.is_active { 1.4_f32 } else { 1.25_f32 },
                                if acc.is_active { Color32::from_rgb(92, 102, 122) } else { Color32::from_rgb(40, 44, 54) },
                            ))
                            .corner_radius(CornerRadius::same(10))
                            .inner_margin(egui::Margin::symmetric(12, 10))
                            .show(ui, |ui| {
                                ui.set_width(ui.available_width());
                                ui.horizontal(|ui| {
                                    let head_url = format!("https://mc-heads.net/avatar/{}/48", acc.username);
                                    if let Some(tex) = state.textures.get_or_fetch(&head_url) {
                                        ui.add(egui::Image::new(tex).fit_to_exact_size(Vec2::splat(38.0)).corner_radius(7.0));
                                    }
                                    ui.add_space(4.0);
                                    ui.vertical(|ui| {
                                        ui.horizontal(|ui| {
                                            ui.label(
                                                RichText::new(&acc.username)
                                                    .font(FontId::new(14.0, egui::FontFamily::Name("Bold".into())))
                                                    .color(TEXT_PRIMARY),
                                            );
                                            if acc.is_active {
                                                moon_badge(ui, "Active", ACCENT_GREEN);
                                            }
                                        });
                                        ui.horizontal(|ui| {
                                            moon_badge(
                                                ui,
                                                if acc.account_type == AccountType::Microsoft { "Microsoft" } else { "Offline" },
                                                if acc.account_type == AccountType::Microsoft { ACCENT_BLUE } else { ACCENT_GOLD },
                                            );
                                            ui.label(RichText::new(&acc.id).size(10.5).color(TEXT_MUTED));
                                        });
                                    });
                                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                                        if moon_danger_button(ui, "Remove", Vec2::new(70.0, 30.0)).clicked() {
                                            let (id, tx) = (acc.id.clone(), state.tx.clone());
                                            state.spawn(ctx, async move {
                                                let res = tokio::task::spawn_blocking(move || crate::auth::auth_remove_account(id))
                                                    .await
                                                    .unwrap_or_else(|e| Err(e.to_string()));
                                                let _ = tx.send(UiMsg::AccountRemoved(res));
                                            });
                                        }
                                        if acc.account_type == AccountType::Offline {
                                            if moon_secondary_button(ui, "Skin", Vec2::new(56.0, 30.0)).clicked() {
                                                if let Some(p) = rfd::FileDialog::new().add_filter("PNG Skin", &["png"]).pick_file() {
                                                    let (id, path, tx) = (acc.id.clone(), p.to_string_lossy().to_string(), state.tx.clone());
                                                    state.spawn(ctx, async move {
                                                        let res = tokio::task::spawn_blocking(move || crate::auth::auth_set_offline_skin(id, path, None))
                                                            .await
                                                            .unwrap_or_else(|e| Err(e.to_string()));
                                                        let _ = tx.send(UiMsg::AccountActionDone(res));
                                                    });
                                                }
                                            }
                                        }
                                        if !acc.is_active && moon_primary_button(ui, "Use", Vec2::new(54.0, 30.0)).clicked() {
                                            let (id, tx) = (acc.id.clone(), state.tx.clone());
                                            state.spawn(ctx, async move {
                                                let res = tokio::task::spawn_blocking(move || crate::auth::auth_set_active_account(id))
                                                    .await
                                                    .unwrap_or_else(|e| Err(e.to_string()));
                                                let _ = tx.send(UiMsg::AccountActionDone(res));
                                            });
                                        }
                                    });
                                });
                            });
                        ui.add_space(8.0);
                    }
                });
            } else {
                // + Add Account Tab (matches reference screenshot 8)
                let card_w = (full_w - 10.0) * 0.5;
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 10.0;
                    for (idx, title, sub) in [
                        (0u8, "Microsoft Account", "Official OAuth2 login for online servers"),
                        (1u8, "Offline Player", "Custom username with MD5 UUID v3"),
                    ] {
                        let active = add_mode == idx;
                        let (r, resp) = ui.allocate_exact_size(Vec2::new(card_w, 56.0), Sense::click());
                        ui.painter().rect_filled(
                            r,
                            CornerRadius::same(10),
                            if active { Color32::from_rgb(24, 28, 36) } else { Color32::from_rgb(16, 18, 24) },
                        );
                        ui.painter().rect_stroke(
                            r,
                            CornerRadius::same(10),
                            Stroke::new(
                                if active { 1.4_f32 } else { 1.25_f32 },
                                if active { Color32::from_rgb(148, 160, 180) } else { Color32::from_rgb(40, 44, 54) },
                            ),
                            StrokeKind::Inside,
                        );
                        ui.painter().text(
                            Pos2::new(r.left() + 14.0, r.center().y - 9.0),
                            egui::Align2::LEFT_CENTER,
                            title,
                            FontId::new(13.0, egui::FontFamily::Name("SemiBold".into())),
                            if active { TEXT_PRIMARY } else { TEXT_SECONDARY },
                        );
                        ui.painter().text(
                            Pos2::new(r.left() + 14.0, r.center().y + 10.0),
                            egui::Align2::LEFT_CENTER,
                            sub,
                            FontId::new(10.5, egui::FontFamily::Proportional),
                            TEXT_MUTED,
                        );
                        if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                            add_mode = idx;
                        }
                    }
                });
                ui.add_space(12.0);
                egui::Frame::new()
                    .fill(Color32::from_rgb(16, 18, 24))
                    .stroke(Stroke::new(1.25_f32, Color32::from_rgb(40, 44, 54)))
                    .corner_radius(CornerRadius::same(10))
                    .inner_margin(egui::Margin::symmetric(20, 22))
                    .show(ui, |ui| {
                        ui.set_width(full_w - 40.0);
                        if add_mode == 0 {
                            ui.vertical_centered(|ui| {
                                ui.label(
                                    RichText::new("Sign in securely using Microsoft's official Device Code OAuth2. No passwords are typed inside the launcher.")
                                        .size(12.0)
                                        .color(TEXT_SECONDARY),
                                );
                                ui.add_space(14.0);
                                if let Some(dc) = &state.ms_device_code {
                                    ui.label(RichText::new(format!("Enter code {} at {}", dc.user_code, dc.verification_uri)).strong().color(ACCENT_GREEN));
                                    ui.add_space(10.0);
                                    ui.horizontal(|ui| {
                                        if moon_secondary_button(ui, "Copy Code", Vec2::new(104.0, 32.0)).clicked() {
                                            ctx.copy_text(dc.user_code.clone());
                                        }
                                        if moon_secondary_button(ui, "Open Browser", Vec2::new(124.0, 32.0)).clicked() {
                                            let _ = open::that(&dc.verification_uri);
                                        }
                                        ui.spinner();
                                    });
                                } else {
                                    let (btn_r, btn_resp) = ui.allocate_exact_size(Vec2::new(212.0, 38.0), Sense::click());
                                    let h = ui.ctx().animate_bool_with_time(btn_resp.id.with("h"), btn_resp.hovered(), 0.12);
                                    let bg = super::theme::lerp_color(Color32::from_rgb(244, 244, 246), Color32::WHITE, h);
                                    ui.painter().rect_filled(btn_r, CornerRadius::same(8), bg);
                                    super::widgets::draw_microsoft_logo(
                                        ui.painter(),
                                        Pos2::new(btn_r.left() + 24.0, btn_r.center().y),
                                        14.0,
                                    );
                                    ui.painter().text(
                                        Pos2::new(btn_r.center().x + 10.0, btn_r.center().y),
                                        egui::Align2::CENTER_CENTER,
                                        "Start Microsoft Sign-in",
                                        FontId::new(13.0, egui::FontFamily::Name("Bold".into())),
                                        Color32::from_rgb(10, 10, 12),
                                    );
                                    if btn_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                        let tx = state.tx.clone();
                                        state.spawn(ctx, async move {
                                            let _ = tx.send(UiMsg::MsLoginStarted(crate::auth::auth_start_microsoft_login().await));
                                        });
                                    }
                                }
                            });
                        } else {
                            ui.label(RichText::new("OFFLINE USERNAME").font(FontId::new(10.5, egui::FontFamily::Name("SemiBold".into()))).color(TEXT_SECONDARY));
                            ui.add_space(6.0);
                            ui.horizontal(|ui| {
                                moon_text_input(ui, &mut state.offline_username, "Enter username...", full_w - 170.0, 36.0);
                                if moon_primary_button(ui, "Add Offline", Vec2::new(124.0, 36.0)).clicked()
                                    && !state.offline_username.trim().is_empty()
                                {
                                    let name = state.offline_username.trim().to_string();
                                    state.offline_username.clear();
                                    let tx = state.tx.clone();
                                    state.spawn(ctx, async move {
                                        let res = tokio::task::spawn_blocking(move || crate::auth::auth_add_offline_account(name))
                                            .await
                                            .unwrap_or_else(|e| Err(e.to_string()));
                                        let _ = tx.send(UiMsg::AccountActionDone(res));
                                    });
                                }
                            });
                        }
                    });
            }
        });

        ctx.data_mut(|d| {
            d.insert_temp(tab_id, tab);
            d.insert_temp(add_mode_id, add_mode);
        });
        state.modal_accounts = open;
    }
}

pub mod views_tools {
    use egui::{Align, FontId, RichText, Ui, Vec2};
    use super::state::{LauncherState, UiMsg};
    use super::theme::{ACCENT_AMBER, ACCENT_BLUE, ACCENT_GREEN, ACCENT_RED, BG_WINDOW, TEXT_MUTED, TEXT_PRIMARY, TEXT_SECONDARY};
    use super::widgets::{
        moon_badge, moon_card, moon_danger_button, moon_modal, moon_primary_button,
        moon_progress_bar, moon_secondary_button, moon_text_input, ToastKind,
    };

    pub fn draw_console(ui: &mut Ui, state: &mut LauncherState) {
        let ctx = ui.ctx().clone();
        ui.horizontal(|ui| {
            ui.label(RichText::new("Console").font(super::theme::font_section(22.0)).color(TEXT_PRIMARY));
            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                if let Some(id) = state.console_instance_id.clone() {
                    if moon_secondary_button(ui, "Copy Log", Vec2::new(92.0, 32.0)).clicked() {
                        let text = state.game_logs.get(&id).map(|l| l.join("\n")).unwrap_or_default();
                        ctx.copy_text(text);
                        state.push_toast(&ctx, ToastKind::Info, "Console log copied.");
                    }
                    if moon_secondary_button(ui, "Load latest.log", Vec2::new(124.0, 32.0)).clicked() {
                        let (tx, id_c, id_r) = (state.tx.clone(), id.clone(), id.clone());
                        state.spawn(&ctx, async move {
                            let r = tokio::task::spawn_blocking(move || crate::launch::launch_get_latest_log(id_c)).await.unwrap_or_else(|e| Err(e.to_string()));
                            let _ = tx.send(UiMsg::LatestLogLoaded(id_r, r));
                        });
                    }
                    if moon_secondary_button(ui, "Crash Reports", Vec2::new(120.0, 32.0)).clicked() {
                        let (tx, id_c, id_r) = (state.tx.clone(), id.clone(), id.clone());
                        state.spawn(&ctx, async move {
                            let r = tokio::task::spawn_blocking(move || crate::launch::launch_list_crash_reports(id_c)).await.unwrap_or_else(|e| Err(e.to_string()));
                            let _ = tx.send(UiMsg::CrashReportsLoaded(id_r, r));
                        });
                    }
                }
            });
        });
        ui.add_space(10.0);
        ui.horizontal(|ui| {
            let con_label = state.instances.iter().find(|i| Some(&i.id) == state.console_instance_id.as_ref()).map(|i| i.name.clone()).unwrap_or_else(|| "Select instance...".to_string());
            let con_items: Vec<(String, String)> = state
                .instances
                .iter()
                .map(|i| (i.id.clone(), format!("{} ({})", i.name, i.version)))
                .collect();
            if let Some(chosen) = super::widgets::moon_dropdown(ui, "console_inst_dd", &con_label, 210.0, 34.0, &con_items) {
                state.console_instance_id = Some(chosen);
            }
            moon_text_input(ui, &mut state.console_filter, "Filter logs...", 220.0, 34.0);
            ui.checkbox(&mut state.console_auto_scroll, "Auto-scroll");
        });
        ui.add_space(8.0);
        if !state.crash_reports.is_empty() {
            moon_card(ui, "crash_list_card", |ui| {
                ui.label(RichText::new("Detected Crash Reports").size(14.0).strong().color(ACCENT_RED));
                for cr in state.crash_reports.clone() {
                    ui.horizontal(|ui| {
                        ui.label(format!("{} - {}", cr.formatted_time, cr.title));
                        if moon_secondary_button(ui, "Inspect", Vec2::new(80.0, 26.0)).clicked() {
                            if let Some(id) = state.console_instance_id.clone() {
                                let (tx, fname, title) = (state.tx.clone(), cr.filename.clone(), cr.title.clone());
                                state.spawn(&ctx, async move {
                                    let r = tokio::task::spawn_blocking(move || crate::launch::launch_read_crash_report(id, fname)).await.unwrap_or_else(|e| Err(e.to_string()));
                                    let _ = tx.send(UiMsg::CrashReportRead(title, r));
                                });
                            }
                        }
                    });
                }
            });
            ui.add_space(8.0);
        }
        egui::Frame::new()
            .fill(BG_WINDOW)
            .stroke(egui::Stroke::new(1.0_f32, super::theme::BORDER_DEFAULT))
            .corner_radius(egui::CornerRadius::same(8))
            .inner_margin(egui::Margin::same(14))
            .show(ui, |ui| {
                let lines = state.console_instance_id.as_ref().and_then(|id| state.game_logs.get(id)).cloned().unwrap_or_default();
                let f = state.console_filter.to_lowercase();
                egui::ScrollArea::vertical().stick_to_bottom(state.console_auto_scroll).max_height((ui.available_height() - 16.0).max(160.0)).show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    if lines.is_empty() {
                        ui.label(RichText::new("No logs loaded for this instance.").font(FontId::monospace(12.0)).color(TEXT_MUTED));
                    }
                    for line in lines.iter().filter(|l| f.is_empty() || l.to_lowercase().contains(&f)) {
                        let col = if line.contains("ERROR") || line.contains("Exception") { ACCENT_RED } else if line.contains("WARN") { ACCENT_AMBER } else { TEXT_SECONDARY };
                        ui.label(RichText::new(line).font(FontId::monospace(12.0)).color(col));
                    }
                });
            });
    }

    pub fn draw_crash_report_modal(ctx: &egui::Context, state: &mut LauncherState) {
        let mut open = state.modal_crash_report;
        let title = state.active_crash_title.clone();
        moon_modal(ctx, "modal_crash_rep", 720.0, &title, &mut open, |ui, _| {
            egui::ScrollArea::vertical().max_height(420.0).show(ui, |ui| {
                ui.label(RichText::new(&state.active_crash_body).font(FontId::monospace(11.5)).color(TEXT_SECONDARY));
            });
        });
        state.modal_crash_report = open;
    }

    pub fn draw_downloads(ui: &mut Ui, state: &mut LauncherState) {
        let total = state.downloads.len();
        let active = state.downloads.values().filter(|d| d.status != "completed").count();
        ui.horizontal(|ui| {
            ui.vertical(|ui| {
                ui.label(RichText::new("Download Center").font(super::theme::font_section(22.0)).color(TEXT_PRIMARY));
                ui.label(RichText::new("Real-time tracking for mod packages, client versions, and runtime files.").size(12.5).color(TEXT_MUTED));
            });
            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                if total > 0 && moon_secondary_button(ui, "Clear History", Vec2::new(118.0, 34.0)).clicked() {
                    state.downloads.retain(|_, d| d.status != "completed");
                }
            });
        });
        ui.add_space(12.0);
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            for (lbl, cnt, is_on) in [("All Downloads", total, true), ("Active", active, false)] {
                let (r, _) = ui.allocate_exact_size(Vec2::new(if is_on { 132.0 } else { 88.0 }, 30.0), egui::Sense::hover());
                ui.painter().rect_filled(r, egui::CornerRadius::same(8), if is_on { egui::Color32::from_rgb(28, 32, 42) } else { egui::Color32::from_rgb(16, 18, 24) });
                ui.painter().rect_stroke(r, egui::CornerRadius::same(8), egui::Stroke::new(1.5_f32, if is_on { egui::Color32::from_rgb(80, 90, 110) } else { egui::Color32::from_rgb(38, 42, 52) }), egui::StrokeKind::Inside);
                ui.painter().text(
                    egui::pos2(r.left() + 12.0, r.center().y),
                    egui::Align2::LEFT_CENTER,
                    format!("{}  {}", lbl, cnt),
                    egui::FontId::new(11.5, egui::FontFamily::Name("SemiBold".into())),
                    if is_on { TEXT_PRIMARY } else { TEXT_SECONDARY },
                );
            }
        });
        ui.add_space(14.0);
        egui::ScrollArea::vertical().show(ui, |ui| {
            if state.downloads.is_empty() {
                egui::Frame::new()
                    .fill(super::theme::BG_CARD)
                    .stroke(egui::Stroke::new(1.5_f32, super::theme::BORDER_DEFAULT))
                    .corner_radius(egui::CornerRadius::same(12))
                    .inner_margin(egui::Margin::symmetric(24, 34))
                    .show(ui, |ui| {
                        ui.set_width(ui.available_width());
                        ui.vertical_centered(|ui| {
                            ui.label(RichText::new("No active or recent downloads").font(super::theme::font_section(15.0)).color(TEXT_PRIMARY));
                            ui.add_space(4.0);
                            ui.label(RichText::new("Mods, resource packs, shaders, and client updates will appear here.").size(12.0).color(TEXT_MUTED));
                        });
                    });
                return;
            }
            for dl in state.downloads.values() {
                moon_card(ui, ("dl_item", &dl.id), |ui| {
                    ui.horizontal(|ui| {
                        ui.label(RichText::new(&dl.filename).strong().color(TEXT_PRIMARY));
                        ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                            let is_done = dl.status == "completed";
                            let pct = if dl.total_bytes > 0 {
                                format!("{:.1} / {:.1} MB", dl.downloaded_bytes as f32 / 1_048_576.0, dl.total_bytes as f32 / 1_048_576.0)
                            } else if is_done {
                                "Completed".to_string()
                            } else {
                                dl.status.clone()
                            };
                            ui.label(RichText::new(pct).size(12.0).color(if is_done { ACCENT_GREEN } else { TEXT_SECONDARY }));
                        });
                    });
                    ui.add_space(8.0);
                    let frac = if dl.total_bytes > 0 { dl.downloaded_bytes as f32 / dl.total_bytes as f32 } else { 0.0 };
                    moon_progress_bar(ui, frac, 4.0, ACCENT_BLUE);
                });
                ui.add_space(8.0);
            }
        });
    }

    pub fn draw_java(ui: &mut Ui, state: &mut LauncherState) {
        let ctx = ui.ctx().clone();
        ui.horizontal_wrapped(|ui| {
            ui.label(RichText::new("Java Runtime Manager").font(super::theme::font_section(22.0)).color(TEXT_PRIMARY));
            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                ui.horizontal_wrapped(|ui| {
                    if moon_secondary_button(ui, "Rescan", Vec2::new(88.0, 34.0)).clicked() { state.load_java(&ctx); }
                    for ver in [21u32, 17, 8] {
                        if moon_primary_button(ui, &format!("Install Java {}", ver), Vec2::new(124.0, 34.0)).clicked() {
                            let (bus, tx) = (state.event_bus.clone(), state.tx.clone());
                            state.push_toast(&ctx, ToastKind::Info, format!("Downloading Adoptium Java {}...", ver));
                            state.spawn(&ctx, async move {
                                let _ = tx.send(UiMsg::JavaInstalled(crate::java::install_adoptium_java(bus, ver).await));
                            });
                        }
                    }
                });
            });
        });
        ui.add_space(12.0);
        egui::ScrollArea::vertical().show(ui, |ui| {
            for jr in &state.java_runtimes {
                moon_card(ui, ("jr", &jr.path), |ui| {
                    ui.horizontal(|ui| {
                        ui.label(RichText::new(format!("Java {} - {}", jr.major_version, jr.name)).size(15.0).strong().color(TEXT_PRIMARY));
                        if jr.is_managed { moon_badge(ui, "MANAGED", ACCENT_GREEN); }
                    });
                    ui.label(RichText::new(jr.path.to_string_lossy()).size(12.0).color(TEXT_MUTED));
                });
                ui.add_space(8.0);
            }
        });
    }

    pub fn draw_settings(ui: &mut Ui, state: &mut LauncherState) {
        let ctx = ui.ctx().clone();
        ui.label(RichText::new("Launcher Settings").font(super::theme::font_section(22.0)).color(TEXT_PRIMARY));
        ui.add_space(16.0);
        egui::ScrollArea::vertical().show(ui, |ui| {
            let inner_row = |ui: &mut Ui, title: &str, desc: &str, right: Box<dyn FnOnce(&mut Ui)>| {
                egui::Frame::new()
                    .fill(egui::Color32::from_rgb(18, 20, 26))
                    .stroke(egui::Stroke::new(1.25_f32, egui::Color32::from_rgb(40, 44, 54)))
                    .corner_radius(egui::CornerRadius::same(10))
                    .inner_margin(egui::Margin::symmetric(16, 14))
                    .show(ui, |ui| {
                        ui.set_width(ui.available_width());
                        ui.horizontal(|ui| {
                            ui.vertical(|ui| {
                                ui.label(RichText::new(title).size(13.5).strong().color(TEXT_PRIMARY));
                                ui.label(RichText::new(desc).size(11.5).color(TEXT_MUTED));
                            });
                            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                                right(ui);
                            });
                        });
                    });
            };

            // Card 1: Launcher Configuration
            egui::Frame::new()
                .fill(super::theme::BG_CARD)
                .stroke(egui::Stroke::new(1.5_f32, super::theme::BORDER_DEFAULT))
                .corner_radius(egui::CornerRadius::same(12))
                .inner_margin(egui::Margin::same(18))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.label(RichText::new("Launcher Configuration").size(15.0).strong().color(TEXT_PRIMARY));
                    ui.label(RichText::new("Core storage and memory settings for Minecraft instances.").size(12.0).color(TEXT_MUTED));
                    ui.add_space(12.0);
                    inner_row(
                        ui,
                        "Data Storage Folder",
                        "Instances, downloaded assets, and mod configurations",
                        Box::new(|ui| {
                            if moon_secondary_button(ui, "Open Folder", Vec2::new(112.0, 32.0)).clicked() {
                                let _ = crate::instance::open_data_folder();
                            }
                        }),
                    );
                    ui.add_space(8.0);
                    inner_row(
                        ui,
                        "Default Instance Memory (RAM)",
                        "Java heap allocated to new instances (can be customized per instance in Configure).",
                        Box::new(|ui| {
                            let ram_key = egui::Id::new("settings_default_ram_gb");
                            let mut cur_gb: u32 = ui.ctx().data(|d| d.get_temp(ram_key)).unwrap_or_else(|| {
                                crate::settings::get_launcher_settings()
                                    .map(|s| (s.default_ram_mb / 1024).clamp(2, 16))
                                    .unwrap_or(4)
                            });
                            ui.spacing_mut().item_spacing.x = 4.0;
                            for gb in [16u32, 12, 8, 6, 4, 2] {
                                let active = cur_gb == gb;
                                let (r, resp) = ui.allocate_exact_size(Vec2::new(38.0, 28.0), egui::Sense::click());
                                let hov = resp.hovered();
                                ui.painter().rect_filled(
                                    r,
                                    egui::CornerRadius::same(7),
                                    if active {
                                        egui::Color32::from_rgba_unmultiplied(16, 185, 129, 36)
                                    } else if hov {
                                        egui::Color32::from_rgb(34, 38, 48)
                                    } else {
                                        egui::Color32::from_rgb(24, 27, 34)
                                    },
                                );
                                ui.painter().rect_stroke(
                                    r,
                                    egui::CornerRadius::same(7),
                                    egui::Stroke::new(
                                        1.25_f32,
                                        if active {
                                            egui::Color32::from_rgb(52, 211, 153)
                                        } else {
                                            egui::Color32::from_rgb(52, 58, 72)
                                        },
                                    ),
                                    egui::StrokeKind::Inside,
                                );
                                ui.painter().text(
                                    r.center(),
                                    egui::Align2::CENTER_CENTER,
                                    format!("{}G", gb),
                                    egui::FontId::new(11.0, egui::FontFamily::Name("SemiBold".into())),
                                    if active { egui::Color32::from_rgb(110, 231, 183) } else { TEXT_SECONDARY },
                                );
                                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                    cur_gb = gb;
                                    ui.ctx().data_mut(|d| d.insert_temp(ram_key, gb));
                                    let _ = crate::settings::set_default_ram_mb(gb * 1024);
                                }
                            }
                        }),
                    );
                    ui.add_space(8.0);
                    inner_row(
                        ui,
                        "Java Runtime Manager",
                        "Java 21, 17, and 8 are automatically downloaded and managed per instance.",
                        Box::new(|ui| {
                            if moon_secondary_button(ui, "Automatic  →", Vec2::new(108.0, 28.0)).clicked() {
                                state.active_tab = super::widgets::NavTab::Java;
                            }
                        }),
                    );
                });

            ui.add_space(14.0);

            // Card 2: Application Updates
            egui::Frame::new()
                .fill(super::theme::BG_CARD)
                .stroke(egui::Stroke::new(1.5_f32, super::theme::BORDER_DEFAULT))
                .corner_radius(egui::CornerRadius::same(12))
                .inner_margin(egui::Margin::symmetric(18, 16))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.horizontal(|ui| {
                        let (icon_r, _) = ui.allocate_exact_size(Vec2::splat(38.0), egui::Sense::hover());
                        ui.painter().rect_filled(icon_r, egui::CornerRadius::same(10), egui::Color32::from_rgb(22, 25, 32));
                        ui.painter().rect_stroke(icon_r, egui::CornerRadius::same(10), egui::Stroke::new(1.4_f32, egui::Color32::from_rgb(52, 58, 72)), egui::StrokeKind::Inside);
                        ui.painter().circle_filled(icon_r.center(), 8.0, TEXT_PRIMARY);
                        ui.painter().circle_filled(egui::pos2(icon_r.center().x + 3.0, icon_r.center().y - 1.5), 6.2, egui::Color32::from_rgb(22, 25, 32));
                        ui.add_space(10.0);
                        ui.vertical(|ui| {
                            ui.horizontal(|ui| {
                                ui.label(RichText::new("Application Updates").size(14.0).strong().color(TEXT_PRIMARY));
                                moon_badge(ui, "Auto-Update", super::theme::TEXT_SECONDARY);
                            });
                            ui.label(RichText::new(concat!("Current Version: ", env!("CARGO_PKG_VERSION"))).size(12.0).color(TEXT_MUTED));
                        });
                        ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                            if moon_secondary_button(ui, "Check for Updates", Vec2::new(146.0, 34.0)).clicked() {
                                state.check_updates(&ctx);
                            }
                        });
                    });
                });

            ui.add_space(14.0);

            // Card 3: Appearance & Cache
            egui::Frame::new()
                .fill(super::theme::BG_CARD)
                .stroke(egui::Stroke::new(1.5_f32, super::theme::BORDER_DEFAULT))
                .corner_radius(egui::CornerRadius::same(12))
                .inner_margin(egui::Margin::same(18))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.horizontal(|ui| {
                        ui.vertical(|ui| {
                            ui.label(RichText::new("Winter Edition Effects").size(13.5).strong().color(TEXT_PRIMARY));
                            ui.label(RichText::new("Toggle snowfall, Christmas lights, and logo Santa hat").size(11.5).color(TEXT_MUTED));
                        });
                        ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                            let mut winter_on = super::theme::winter_effects_enabled(&ctx);
                            if super::widgets::moon_toggle(ui, &mut winter_on).changed() {
                                super::theme::set_winter_effects_enabled(&ctx, winter_on);
                            }
                        });
                    });
                    ui.add_space(12.0);
                    ui.separator();
                    ui.add_space(10.0);
                    ui.horizontal(|ui| {
                        ui.vertical(|ui| {
                            ui.label(RichText::new("Global Storage Directory").size(13.5).strong().color(TEXT_PRIMARY));
                            ui.label(RichText::new("~/.moonlauncher/cache/").size(11.5).color(TEXT_MUTED));
                        });
                        ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                            moon_badge(ui, "Active", ACCENT_GREEN);
                        });
                    });
                });
        });
    }

    pub fn draw_profiles_modal(ctx: &egui::Context, state: &mut LauncherState) {
        let mut open = state.modal_profiles;
        moon_modal(ctx, "modal_profiles", 540.0, "Launcher Profiles", &mut open, |ui, _| {
            ui.horizontal(|ui| {
                moon_text_input(ui, &mut state.new_profile_name, "New profile name...", 290.0, 34.0);
                if moon_primary_button(ui, "Create", Vec2::new(92.0, 34.0)).clicked() && !state.new_profile_name.trim().is_empty() {
                    let n = state.new_profile_name.trim().to_string();
                    state.new_profile_name.clear();
                    let tx = state.tx.clone();
                    state.spawn(ctx, async move {
                        let res = tokio::task::spawn_blocking(move || crate::profile::create_profile(n, None).map(|p| format!("Created profile '{}'", p.name))).await.unwrap_or_else(|e| Err(e.to_string()));
                        let _ = tx.send(UiMsg::ProfileActionDone(res));
                    });
                }
                if moon_secondary_button(ui, "Import", Vec2::new(88.0, 34.0)).clicked() {
                    if let Some(p) = rfd::FileDialog::new().add_filter("Profile", &["json", "zip"]).pick_file() {
                        let (path, tx) = (p.to_string_lossy().to_string(), state.tx.clone());
                        state.spawn(ctx, async move {
                            let res = tokio::task::spawn_blocking(move || crate::profile::import_profile(path).map(|p| format!("Imported profile '{}'", p.name))).await.unwrap_or_else(|e| Err(e.to_string()));
                            let _ = tx.send(UiMsg::ProfileActionDone(res));
                        });
                    }
                }
            });
            ui.add_space(12.0);
            if let Some(reg) = state.profiles.clone() {
                for p in reg.profiles {
                    let is_active = p.id == reg.active_profile_id;
                    moon_card(ui, ("prof", &p.id), |ui| {
                        ui.horizontal(|ui| {
                            ui.label(RichText::new(&p.name).strong().color(TEXT_PRIMARY));
                            if is_active { moon_badge(ui, "ACTIVE", ACCENT_GREEN); }
                            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                                if !is_active && moon_danger_button(ui, "Delete", Vec2::new(70.0, 26.0)).clicked() {
                                    let (id, tx) = (p.id.clone(), state.tx.clone());
                                    state.spawn(ctx, async move {
                                        let res = tokio::task::spawn_blocking(move || crate::profile::delete_profile(id).map(|_| "Profile deleted".to_string())).await.unwrap_or_else(|e| Err(e.to_string()));
                                        let _ = tx.send(UiMsg::ProfileActionDone(res));
                                    });
                                }
                                if !is_active && moon_secondary_button(ui, "Switch", Vec2::new(74.0, 26.0)).clicked() {
                                    let (id, tx) = (p.id.clone(), state.tx.clone());
                                    state.spawn(ctx, async move {
                                        let res = tokio::task::spawn_blocking(move || crate::profile::switch_profile(id).map(|p| format!("Switched to '{}'", p.name))).await.unwrap_or_else(|e| Err(e.to_string()));
                                        let _ = tx.send(UiMsg::ProfileActionDone(res));
                                    });
                                }
                            });
                        });
                    });
                    ui.add_space(6.0);
                }
            }
        });
        state.modal_profiles = open;
    }

    pub fn draw_updater_modal(ctx: &egui::Context, state: &mut LauncherState) {
        let mut open = state.modal_updater;
        moon_modal(ctx, "modal_updater", 480.0, "Moon Launcher Update", &mut open, |ui, open| {
            if let Some(info) = state.update_info.clone() {
                ui.label(RichText::new(format!("Update v{} is ready (current v{})", info.latest_version, info.current_version)).size(15.0).strong().color(TEXT_PRIMARY));
                ui.add_space(8.0);
                ui.label(RichText::new(&info.release_notes).color(TEXT_SECONDARY));
                ui.add_space(12.0);
                if let Some(up) = &state.update_progress {
                    moon_progress_bar(ui, (up.percent / 100.0) as f32, 8.0, ACCENT_GREEN);
                    ui.add_space(4.0);
                    let dl_mb = up.downloaded_bytes as f64 / (1024.0 * 1024.0);
                    let total_mb = up.total_bytes as f64 / (1024.0 * 1024.0);
                    let label = if up.total_bytes > 0 {
                        format!("{:.1} MB / {:.1} MB ({:.0}%)", dl_mb, total_mb, up.percent.clamp(0.0, 100.0))
                    } else {
                        format!("{:.1} MB downloaded", dl_mb)
                    };
                    ui.label(RichText::new(label).size(12.0).color(TEXT_SECONDARY));
                    ui.add_space(6.0);
                }
                ui.horizontal(|ui| {
                    if !state.updating_now {
                        if let Some(url) = info.download_url.clone() {
                            if moon_primary_button(ui, "Download & Install", Vec2::new(165.0, 36.0)).clicked() {
                                state.updating_now = true;
                                let (bus, tx) = (state.event_bus.clone(), state.tx.clone());
                                state.spawn(ctx, async move {
                                    let _ = tx.send(UiMsg::UpdateInstallFinished(crate::updater::download_and_install_nsis_update(bus, url, false).await));
                                });
                            }
                        }
                    } else { ui.spinner(); ui.label("Downloading update..."); }
                    if moon_secondary_button(ui, "Later", Vec2::new(80.0, 36.0)).clicked() { *open = false; }
                });
            }
        });
        state.modal_updater = open;
    }
}

pub struct MoonApp {
    pub state: state::LauncherState,
}

impl MoonApp {
    pub fn new(cc: &eframe::CreationContext<'_>) -> Self {
        theme::apply_moon_theme(&cc.egui_ctx);
        cc.egui_ctx.set_zoom_factor(1.0);
        cc.egui_ctx.tessellation_options_mut(|o| {
            o.feathering = true;
            o.feathering_size_in_pixels = 1.25;
            o.round_rects_to_pixels = true;
            o.bezier_tolerance = 0.05;
        });
        discord::init();
        egui_extras::install_image_loaders(&cc.egui_ctx);
        Self { state: state::LauncherState::new(&cc.egui_ctx) }
    }
}

impl eframe::App for MoonApp {
    fn clear_color(&self, _visuals: &egui::Visuals) -> [f32; 4] {
        [6.0 / 255.0, 7.0 / 255.0, 10.0 / 255.0, 1.0]
    }

    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        self.state.poll_async(ctx);
        let minimized = ctx.input(|i| i.viewport().minimized.unwrap_or(false));
        if minimized {
            ctx.request_repaint_after(std::time::Duration::from_millis(500));
            return;
        }
        let now = ctx.input(|i| i.time);
        let splash_start = *self.state.splash_start.get_or_insert(now);
        let splash_age = now - splash_start;

        let active_profile_name = self.state.profiles.as_ref().and_then(|r| r.profiles.iter().find(|p| p.id == r.active_profile_id).map(|p| p.name.as_str())).unwrap_or("Default").to_string();
        let active_account_name = self.state.active_account.as_ref().map(|a| a.username.clone());
        let update_ver = self.state.update_info.as_ref().filter(|u| u.available).map(|u| u.latest_version.clone());
        let mut open_downloads = false;
        let active_dl_count = self.state.downloads.values().filter(|d| d.status != "completed").count();

        let active_acc_clone = self.state.active_account.clone();
        let account_avatar = active_acc_clone
            .as_ref()
            .and_then(|acc| self.state.textures.account_head_texture(acc).cloned());

        let mut open_accounts = false;
        let quick_instances: Vec<(String, String, usize)> = self
            .state
            .instances
            .iter()
            .take(4)
            .enumerate()
            .map(|(i, inst)| (inst.id.clone(), inst.version.clone(), i))
            .collect();
        let mut quick_selected: Option<String> = None;

        egui::TopBottomPanel::top("moon_titlebar")
            .exact_height(48.0)
            .frame(egui::Frame::new().fill(theme::BG_SIDEBAR))
            .show(ctx, |ui| {
                widgets::draw_titlebar(
                    ui,
                    widgets::TitlebarInfo {
                        moon_logo: self.state.textures.moon_logo.as_ref(),
                        account_avatar: account_avatar.as_ref(),
                        profile_name: &active_profile_name,
                        account_name: active_account_name.as_deref(),
                        active_downloads: active_dl_count,
                        update_ver: update_ver.as_deref(),
                        notifications_count: self.state.toasts.len(),
                        quick_instances: &quick_instances,
                        selected_instance_id: self.state.selected_instance_id.as_deref(),
                        textures: Some(&self.state.textures),
                    },
                    &mut self.state.modal_profiles,
                    &mut open_accounts,
                    &mut self.state.modal_updater,
                    &mut open_downloads,
                    &mut self.state.modal_notifications,
                    &mut quick_selected,
                );
            });
        if open_accounts {
            self.state.active_tab = widgets::NavTab::Accounts;
        }
        if let Some(qid) = quick_selected {
            self.state.select_instance(ctx, qid, self.state.mr_results.is_some());
            self.state.active_tab = widgets::NavTab::Home;
        }
        if open_downloads {
            self.state.active_tab = widgets::NavTab::Downloads;
        }

        if self.state.active_tab != self.state.last_tab {
            self.state.last_tab = self.state.active_tab;
            self.state.tab_fade_start = now;
        }
        let page_t = ((now - self.state.tab_fade_start) / 0.24).clamp(0.0, 1.0) as f32;
        if page_t < 1.0 {
            ctx.request_repaint();
        }

        egui::SidePanel::left("moon_sidebar")
            .exact_width(72.0)
            .resizable(false)
            .frame(
                egui::Frame::new()
                    .fill(theme::BG_SIDEBAR)
                    .inner_margin(egui::Margin::symmetric(6, 10)),
            )
            .show(ctx, |ui| {
                let r = ui.max_rect();
                ui.painter().line_segment(
                    [egui::pos2(r.right(), r.top() - 10.0), egui::pos2(r.right(), r.bottom() + 10.0)],
                    egui::Stroke::new(1.0_f32, theme::BORDER_DEFAULT),
                );
                widgets::draw_sidebar(
                    ui,
                    &mut self.state.active_tab,
                    &self.state.textures,
                    active_dl_count,
                    self.state.running_instances.len(),
                );
            });

        egui::CentralPanel::default()
            .frame(egui::Frame::new().fill(theme::BG_WINDOW).inner_margin(egui::Margin::symmetric(28, 14)))
            .show(ctx, |ui| {
                widgets::draw_ambient_canvas(
                    ui,
                    ui.max_rect().expand2(egui::vec2(28.0, 14.0)),
                    &self.state.textures,
                    self.state.active_tab,
                );
                let ease_page = theme::ease_out_cubic(page_t);
                let in_tools = matches!(
                    self.state.active_tab,
                    widgets::NavTab::Settings | widgets::NavTab::Downloads | widgets::NavTab::Console | widgets::NavTab::Java
                );
                if in_tools {
                    egui::Frame::new()
                        .fill(theme::BG_CARD)
                        .stroke(egui::Stroke::new(1.0_f32, theme::BORDER_DEFAULT))
                        .corner_radius(egui::CornerRadius::same(10))
                        .inner_margin(egui::Margin::same(4))
                        .show(ui, |ui| {
                            ui.horizontal(|ui| {
                                ui.spacing_mut().item_spacing.x = 4.0;
                                for (t_nav, lbl) in [
                                    (widgets::NavTab::Settings, "GENERAL"),
                                    (widgets::NavTab::Downloads, "DOWNLOADS"),
                                    (widgets::NavTab::Console, "CONSOLE"),
                                    (widgets::NavTab::Java, "JAVA"),
                                ] {
                                    let active = self.state.active_tab == t_nav;
                                    let (r, resp) = ui.allocate_exact_size(egui::vec2(104.0, 28.0), egui::Sense::click());
                                    let h = ui.ctx().animate_bool_with_time(egui::Id::new("cfg_sub").with(lbl), resp.hovered() || active, 0.13);
                                    if active {
                                        widgets::draw_emerald_cyan_pill(ui.painter(), r, 7, h * 0.45);
                                    } else if h > 0.01 {
                                        ui.painter().rect_filled(r, egui::CornerRadius::same(7), egui::Color32::from_rgb(32, 34, 42));
                                    }
                                    ui.painter().text(
                                        r.center(),
                                        egui::Align2::CENTER_CENTER,
                                        lbl,
                                        egui::FontId::new(12.0, egui::FontFamily::Name("SemiBold".into())),
                                        if active { egui::Color32::from_rgb(10, 11, 14) } else { theme::TEXT_SECONDARY },
                                    );
                                    if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                        self.state.active_tab = t_nav;
                                    }
                                }
                            });
                        });
                    ui.add_space(14.0);
                }
                match self.state.active_tab {
                    widgets::NavTab::Home => views_home::draw_home(ui, &mut self.state),
                    widgets::NavTab::Instances => views_instances::draw_instances(ui, &mut self.state),
                    widgets::NavTab::Modrinth => views_modrinth::draw_modrinth(ui, &mut self.state),
                    widgets::NavTab::Accounts => accounts_studio::draw_accounts_tab(ui, &mut self.state),
                    widgets::NavTab::Console => views_tools::draw_console(ui, &mut self.state),
                    widgets::NavTab::Downloads => views_tools::draw_downloads(ui, &mut self.state),
                    widgets::NavTab::Java => views_tools::draw_java(ui, &mut self.state),
                    widgets::NavTab::Settings => views_tools::draw_settings(ui, &mut self.state),
                }
                if page_t < 0.99 {
                    let veil = ((1.0 - ease_page) * 96.0) as u8;
                    let cr = ui.max_rect();
                    ui.painter().rect_filled(
                        cr,
                        egui::CornerRadius::ZERO,
                        egui::Color32::from_rgba_unmultiplied(9, 9, 12, veil),
                    );
                }
            });

        views_home::draw_notifications_popover(ctx, &mut self.state);

        views_instances::draw_create_instance_modal(ctx, &mut self.state);
        views_instances::draw_mod_porter_modal(ctx, &mut self.state);
        views_modrinth::draw_project_details_modal(ctx, &mut self.state);
        views_modrinth::draw_deps_modal(ctx, &mut self.state);
        views_accounts::draw_accounts_modal(ctx, &mut self.state);
        views_tools::draw_profiles_modal(ctx, &mut self.state);
        views_tools::draw_updater_modal(ctx, &mut self.state);
        views_tools::draw_crash_report_modal(ctx, &mut self.state);
        widgets::draw_toasts(ctx, &mut self.state.toasts);

        if false && splash_age < 1.55 {
            // Smooth 75+ FPS monitor/frame-paced intro animation (~12ms ceiling, full vsync on >=75Hz displays)
            ctx.request_repaint_after(std::time::Duration::from_millis(12));
            let age = splash_age as f32;
            let exit_t = ((age - 1.18) / 0.37).clamp(0.0, 1.0);
            let master_alpha = 1.0 - exit_t * exit_t * (3.0 - 2.0 * exit_t);

            let ease_quint = |t: f32| -> f32 {
                let c = t.clamp(0.0, 1.0);
                1.0 - (1.0 - c).powi(5)
            };
            let ease_back = |t: f32| -> f32 {
                let c = t.clamp(0.0, 1.0);
                let c1 = 1.70158_f32;
                let c3 = c1 + 1.0;
                1.0 + c3 * (c - 1.0).powi(3) + c1 * (c - 1.0).powi(2)
            };

            let screen = ctx.screen_rect();
            let center = screen.center() - egui::vec2(0.0, 16.0);
            let mark_size = egui::vec2(96.0, 96.0);

            egui::Area::new(egui::Id::new("moon_splash"))
                .order(egui::Order::Tooltip)
                .fixed_pos(screen.min)
                .show(ctx, |ui| {
                    ui.allocate_exact_size(screen.size(), egui::Sense::hover());
                    ui.painter().rect_filled(
                        screen,
                        egui::CornerRadius::ZERO,
                        egui::Color32::from_rgba_unmultiplied(0, 0, 0, (master_alpha * 255.0) as u8),
                    );

                    // Subtle lock-in lunar aura once the 3 pieces unite (~0.52s+)
                    let lock_t = ((age - 0.52) / 0.35).clamp(0.0, 1.0);
                    if lock_t > 0.01 {
                        let aura_a = (lock_t * (1.0 - exit_t) * 26.0) as u8;
                        widgets::draw_radial_glow(
                            ui.painter(),
                            center,
                            78.0 + lock_t * 28.0,
                            egui::Color32::from_rgba_unmultiplied(210, 224, 248, aura_a),
                        );
                    }

                    // Part 1: Outer sweeping crescent arrives from top-right
                    let t1 = (age / 0.68).clamp(0.0, 1.0);
                    let e1 = ease_quint(t1);
                    if let Some(tex) = self.state.textures.moon_part_outer.as_ref() {
                        let pos = center + egui::vec2((1.0 - e1) * 56.0, (1.0 - e1) * -26.0);
                        let ang = (1.0 - e1) * -0.44;
                        let a = (t1.min(1.0) * master_alpha * 255.0).round() as u8;
                        widgets::draw_rotated_texture(
                            ui.painter(),
                            pos,
                            mark_size * (0.86 + 0.14 * e1),
                            ang,
                            tex,
                            egui::Color32::from_rgba_unmultiplied(255, 255, 255, a),
                        );
                    }

                    // Part 2: Inner crescent arrives from bottom-left
                    let t2 = ((age - 0.10) / 0.64).clamp(0.0, 1.0);
                    let e2 = ease_quint(t2);
                    if let Some(tex) = self.state.textures.moon_part_inner.as_ref() {
                        let pos = center + egui::vec2((1.0 - e2) * -52.0, (1.0 - e2) * 22.0);
                        let ang = (1.0 - e2) * 0.36;
                        let a = ((t2 * 1.4).clamp(0.0, 1.0) * master_alpha * 255.0).round() as u8;
                        widgets::draw_rotated_texture(
                            ui.painter(),
                            pos,
                            mark_size * (0.84 + 0.16 * e2),
                            ang,
                            tex,
                            egui::Color32::from_rgba_unmultiplied(255, 255, 255, a),
                        );
                    }

                    // Part 3: Center North Star snaps cleanly into core
                    let t3 = ((age - 0.24) / 0.56).clamp(0.0, 1.0);
                    let e3 = ease_back(t3);
                    if let Some(tex) = self.state.textures.moon_part_star.as_ref() {
                        let star_scale = (0.18 + 0.82 * e3).max(0.05);
                        let ang = (1.0 - t3) * 0.62;
                        let a = ((t3 * 1.6).clamp(0.0, 1.0) * master_alpha * 255.0).round() as u8;
                        widgets::draw_rotated_texture(
                            ui.painter(),
                            center,
                            mark_size * star_scale,
                            ang,
                            tex,
                            egui::Color32::from_rgba_unmultiplied(255, 255, 255, a),
                        );
                    }

                    // Wordmark fade-in after parts converge
                    let txt_t = ease_quint(((age - 0.42) / 0.45).clamp(0.0, 1.0));
                    if txt_t > 0.01 {
                        let ta = (txt_t * master_alpha * 255.0).round() as u8;
                        let ty = center.y + 68.0 + (1.0 - txt_t) * 8.0;
                        ui.painter().text(
                            egui::pos2(center.x, ty),
                            egui::Align2::CENTER_CENTER,
                            "MOON LAUNCHER",
                            theme::font_hero(20.0),
                            egui::Color32::from_rgba_unmultiplied(250, 250, 252, ta),
                        );
                    }
                });
        }
    }
}

pub fn run() {
    let mut viewport = egui::ViewportBuilder::default()
        .with_title("Moon Launcher")
        .with_inner_size([1240.0, 780.0])
        .with_min_inner_size([960.0, 600.0])
        .with_decorations(false)
        .with_resizable(true);
    if let Some(icon) = textures::load_window_icon() {
        viewport = viewport.with_icon(std::sync::Arc::new(icon));
    }
    let options = eframe::NativeOptions {
        viewport: viewport.clone(),
        multisampling: 0,
        dithering: false,
        depth_buffer: 24,
        stencil_buffer: 8,
        hardware_acceleration: eframe::HardwareAcceleration::Preferred,
        ..Default::default()
    };
    if let Err(err) = eframe::run_native("Moon Launcher", options, Box::new(|cc| Ok(Box::new(MoonApp::new(cc))))) {
        let log_path = crate::paths::FluxPaths::root().join("crash.log");
        let _ = std::fs::write(&log_path, format!("eframe Required GL failed: {:?}\nRetrying with defaults...\n", err));
        let fallback_options = eframe::NativeOptions {
            viewport,
            ..Default::default()
        };
        if let Err(err2) = eframe::run_native("Moon Launcher", fallback_options, Box::new(|cc| Ok(Box::new(MoonApp::new(cc))))) {
            let _ = std::fs::write(&log_path, format!("eframe failed: {:?}\nfallback failed: {:?}\n", err, err2));
        }
    }
}
