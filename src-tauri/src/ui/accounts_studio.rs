use base64::Engine as _;
use egui::{
    Align, Color32, CornerRadius, FontId, Frame, Id, Margin, Pos2, Rect, RichText, Sense, Stroke,
    StrokeKind, Ui, Vec2,
};

use crate::auth::types::AccountType;
use super::state::{LauncherState, UiMsg};
use super::theme::{
    font_section, lerp_color, smooth_exp, BG_CARD, BG_CARD_ELEVATED, BG_HOVER, BORDER_DEFAULT,
    BORDER_HOVER, RADIUS_BUTTON, RADIUS_CARD, TEXT_MUTED, TEXT_PRIMARY, TEXT_SECONDARY,
};
use super::widgets::{
    draw_microsoft_logo, moon_secondary_button, moon_text_input, ToastKind,
};

#[derive(Clone, Debug)]
pub struct StudioState {
    pub yaw: f32,
    pub pitch: f32,
    pub zoom: f32,
    pub target_yaw: f32,
    pub target_pitch: f32,
    pub target_zoom: f32,
    pub last_acc_id: String,
    pub acc_switch_t: f32,
    pub last_mode: u8,
    pub mode_fade_t: f32,
    pub auto_spin: bool,
    pub slim_arms: bool,
    pub show_layers: bool,
    pub show_cape: bool,
    pub walk_anim: bool,
    pub mode: u8, // 0 = SKIN, 1 = CAPE, 2 = IMPORT
    pub head_color: Option<Color32>,
    pub torso_color: Option<Color32>,
    pub arms_color: Option<Color32>,
    pub legs_color: Option<Color32>,
    pub tint_strength: f32, // 0.0..=1.0 (1.0 = solid replace, <1.0 = tint over real skin)
    pub selected_part: u8,  // 0=Head, 1=Torso, 2=Arms, 3=Legs
    pub cape_preset: u8,    // 0..6
    pub cape_primary: Color32,
    pub cape_accent: Color32,
    pub cape_pattern: u8,   // 0=Gradient, 1=Solid, 2=Split, 3=Checker, 4=Border
    pub cape_emblem: u8,    // 0=Crescent, 1=Star, 2=Stripe, 3=None
    pub import_input: String,
    pub picker_tmp: Color32,
}

impl Default for StudioState {
    fn default() -> Self {
        Self {
            yaw: 0.42,
            pitch: 0.10,
            zoom: 1.0,
            target_yaw: 0.42,
            target_pitch: 0.10,
            target_zoom: 1.0,
            last_acc_id: String::new(),
            acc_switch_t: 1.0,
            last_mode: 0,
            mode_fade_t: 1.0,
            auto_spin: false,
            slim_arms: false,
            show_layers: true,
            show_cape: true,
            walk_anim: true,
            mode: 0,
            head_color: None,
            torso_color: None,
            arms_color: None,
            legs_color: None,
            tint_strength: 0.65,
            selected_part: 1,
            cape_preset: 0,
            cape_primary: Color32::from_rgb(18, 20, 28),
            cape_accent: Color32::from_rgb(240, 242, 246),
            cape_pattern: 0,
            cape_emblem: 0,
            import_input: String::new(),
            picker_tmp: Color32::from_rgb(240, 242, 246),
        }
    }
}

fn load_studio(ctx: &egui::Context) -> StudioState {
    ctx.data(|d| d.get_temp::<StudioState>(Id::new("moon_studio_state")).unwrap_or_default())
}

fn save_studio(ctx: &egui::Context, st: StudioState) {
    ctx.data_mut(|d| d.insert_temp(Id::new("moon_studio_state"), st));
}

#[derive(Clone, Copy)]
struct V3 {
    x: f32,
    y: f32,
    z: f32,
}

fn rot_v3(v: V3, yaw: f32, pitch: f32) -> V3 {
    let (sy, cy) = yaw.sin_cos();
    let x1 = v.x * cy + v.z * sy;
    let z1 = -v.x * sy + v.z * cy;
    let (sp, cp) = pitch.sin_cos();
    let y2 = v.y * cp - z1 * sp;
    let z2 = v.y * sp + z1 * cp;
    V3 { x: x1, y: y2, z: z2 }
}

fn project(v: V3, center: Pos2, scale: f32) -> (Pos2, f32) {
    let persp = 6.2 / (6.2 - v.z * 0.16).max(1.8);
    (Pos2::new(center.x + v.x * scale * persp, center.y - v.y * scale * persp), v.z)
}

fn shade(c: Color32, f: f32) -> Color32 {
    Color32::from_rgba_unmultiplied(
        ((c.r() as f32) * f).clamp(0.0, 255.0) as u8,
        ((c.g() as f32) * f).clamp(0.0, 255.0) as u8,
        ((c.b() as f32) * f).clamp(0.0, 255.0) as u8,
        c.a(),
    )
}

fn blend_col(base: Color32, ov: Color32, t: f32) -> Color32 {
    let t = t.clamp(0.0, 1.0);
    Color32::from_rgba_unmultiplied(
        (base.r() as f32 * (1.0 - t) + ov.r() as f32 * t).clamp(0.0, 255.0) as u8,
        (base.g() as f32 * (1.0 - t) + ov.g() as f32 * t).clamp(0.0, 255.0) as u8,
        (base.b() as f32 * (1.0 - t) + ov.b() as f32 * t).clamp(0.0, 255.0) as u8,
        base.a(),
    )
}

fn cross(a: V3, b: V3) -> V3 {
    V3 {
        x: a.y * b.z - a.z * b.y,
        y: a.z * b.x - a.x * b.z,
        z: a.x * b.y - a.y * b.x,
    }
}

fn sub(a: V3, b: V3) -> V3 {
    V3 { x: a.x - b.x, y: a.y - b.y, z: a.z - b.z }
}

fn lerp_v3(a: V3, b: V3, t: f32) -> V3 {
    V3 {
        x: a.x + (b.x - a.x) * t,
        y: a.y + (b.y - a.y) * t,
        z: a.z + (b.z - a.z) * t,
    }
}

struct TexturedFace {
    c00: V3,
    c10: V3,
    c11: V3,
    c01: V3,
    light: f32,
    depth: f32,
    w: usize,
    h: usize,
    pixels: Vec<Color32>,
}

fn sample_skin_px(
    skin: Option<&image::RgbaImage>,
    x: u32,
    y: u32,
    override_col: Option<Color32>,
    tint_strength: f32,
    fallback: Color32,
    is_overlay: bool,
) -> Color32 {
    let base = if let Some(img) = skin {
        let (sw, sh) = img.dimensions();
        if x < sw && y < sh {
            let p = img.get_pixel(x, y);
            if is_overlay && p[3] < 24 {
                return Color32::TRANSPARENT;
            }
            Color32::from_rgba_unmultiplied(p[0], p[1], p[2], p[3])
        } else if is_overlay {
            return Color32::TRANSPARENT;
        } else {
            fallback
        }
    } else if is_overlay {
        return Color32::TRANSPARENT;
    } else {
        fallback
    };

    if let Some(col) = override_col {
        if base.a() < 24 {
            return Color32::TRANSPARENT;
        }
        blend_col(base, col, tint_strength)
    } else {
        base
    }
}

#[allow(clippy::too_many_arguments)]
fn push_uv_box(
    faces: &mut Vec<TexturedFace>,
    min: V3,
    max: V3,
    yaw: f32,
    pitch: f32,
    skin: Option<&image::RgbaImage>,
    uv_origin: (u32, u32),
    tex_dim: (u32, u32, u32),
    override_col: Option<Color32>,
    tint_strength: f32,
    fallback: Color32,
    is_overlay: bool,
    pivot_y_rot: Option<(V3, f32)>,
    mirror_x: bool,
) {
    let apply_xform = |v: V3| -> V3 {
        let p = if let Some((piv, ang)) = pivot_y_rot {
            let (s, c) = ang.sin_cos();
            let dy = v.y - piv.y;
            let dz = v.z - piv.z;
            V3 { x: v.x, y: piv.y + dy * c - dz * s, z: piv.z + dy * s + dz * c }
        } else {
            v
        };
        rot_v3(p, yaw, pitch)
    };

    let (u, v) = uv_origin;
    let (bw, bh, bd) = tex_dim;

    let p000 = apply_xform(V3 { x: min.x, y: min.y, z: min.z });
    let p100 = apply_xform(V3 { x: max.x, y: min.y, z: min.z });
    let p110 = apply_xform(V3 { x: max.x, y: max.y, z: min.z });
    let p010 = apply_xform(V3 { x: min.x, y: max.y, z: min.z });
    let p001 = apply_xform(V3 { x: min.x, y: min.y, z: max.z });
    let p101 = apply_xform(V3 { x: max.x, y: min.y, z: max.z });
    let p111 = apply_xform(V3 { x: max.x, y: max.y, z: max.z });
    let p011 = apply_xform(V3 { x: min.x, y: max.y, z: max.z });

    let defs: [(V3, V3, V3, V3, u32, u32, u32, u32, f32, bool); 6] = [
        (p011, p111, p101, p001, u + bd, v + bd, bw, bh, 1.00, mirror_x),
        (p110, p010, p000, p100, u + bd + bw + bd, v + bd, bw, bh, 0.78, mirror_x),
        (p111, p110, p100, p101, u + bd + bw, v + bd, bd, bh, 0.88, mirror_x),
        (p010, p011, p001, p000, u, v + bd, bd, bh, 0.74, mirror_x),
        (p010, p110, p111, p011, u + bd, v, bw, bd, 1.06, mirror_x),
        (p001, p101, p100, p000, u + bd + bw, v, bw, bd, 0.60, mirror_x),
    ];

    for (c00, c10, c11, c01, ux, uy, fw, fh, light, flip_u) in defs {
        let n = cross(sub(c10, c00), sub(c01, c00));
        if n.z > 0.0 {
            continue;
        }
        let mut pixels = Vec::with_capacity((fw * fh) as usize);
        let mut any_opaque = false;
        for py in 0..fh {
            for px in 0..fw {
                let sx = if flip_u { ux + fw - 1 - px } else { ux + px };
                let sy = uy + py;
                let col = sample_skin_px(skin, sx, sy, override_col, tint_strength, fallback, is_overlay);
                if col.a() >= 24 {
                    any_opaque = true;
                }
                pixels.push(col);
            }
        }
        if !any_opaque {
            continue;
        }
        let depth = (c00.z + c10.z + c11.z + c01.z) * 0.25 + if is_overlay { 0.008 } else { 0.0 };
        faces.push(TexturedFace { c00, c10, c11, c01, light, depth, w: fw as usize, h: fh as usize, pixels });
    }
}

fn build_cape_pixels(primary: Color32, accent: Color32, pattern: u8, emblem: u8) -> (usize, usize, Vec<Color32>) {
    let (w, h) = (10usize, 16usize);
    let mut px = vec![primary; w * h];
    for y in 0..h {
        for x in 0..w {
            let edge = x == 0 || x == w - 1 || y == 0 || y == h - 1;
            let mut c = match pattern {
                0 => shade(primary, 1.0 - (y as f32 / h as f32) * 0.22), // Gradient
                1 => primary,                                             // Solid
                2 => if x < w / 2 { primary } else { blend_col(primary, accent, 0.28) }, // Split
                3 => if (x + y) % 2 == 0 { primary } else { shade(primary, 0.72) }, // Checker
                _ => if edge { accent } else { primary },                 // Border
            };
            if pattern != 4 && edge {
                c = shade(c, 0.80);
            }
            match emblem {
                0 => {
                    let dx = x as f32 - 4.6;
                    let dy = y as f32 - 7.4;
                    let d1 = (dx * dx + dy * dy).sqrt();
                    let d2 = ((dx - 1.35) * (dx - 1.35) + (dy + 0.55) * (dy + 0.55)).sqrt();
                    if d1 < 3.05 && d2 > 2.25 {
                        c = accent;
                    }
                }
                1 => {
                    let dx = (x as i32 - 4).abs() + (y as i32 - 7).abs();
                    if dx <= 2 || (x == 4 && (4..=10).contains(&y)) || (y == 7 && (2..=7).contains(&x)) {
                        c = accent;
                    }
                }
                2 => {
                    if x == 4 || x == 5 {
                        c = accent;
                    } else if y == 14 {
                        c = shade(accent, 0.78);
                    }
                }
                _ => {}
            }
            px[y * w + x] = c;
        }
    }
    (w, h, px)
}

fn push_cape(
    faces: &mut Vec<TexturedFace>,
    yaw: f32,
    pitch: f32,
    wave_ang: f32,
    primary: Color32,
    accent: Color32,
    pattern: u8,
    emblem: u8,
) {
    let pivot = V3 { x: 0.0, y: 11.4, z: -2.75 };
    let (s, c) = wave_ang.sin_cos();
    let xf = |v: V3| -> V3 {
        let dy = v.y - pivot.y;
        let dz = v.z - pivot.z;
        rot_v3(V3 { x: v.x, y: pivot.y + dy * c - dz * s, z: pivot.z + dy * s + dz * c }, yaw, pitch)
    };
    let (min_x, max_x) = (-5.0, 5.0);
    let (min_y, max_y) = (-4.6, 11.4);
    let (min_z, max_z) = (-3.75, -2.75);

    let p000 = xf(V3 { x: min_x, y: min_y, z: min_z });
    let p100 = xf(V3 { x: max_x, y: min_y, z: min_z });
    let p110 = xf(V3 { x: max_x, y: max_y, z: min_z });
    let p010 = xf(V3 { x: min_x, y: max_y, z: min_z });
    let p001 = xf(V3 { x: min_x, y: min_y, z: max_z });
    let p101 = xf(V3 { x: max_x, y: min_y, z: max_z });
    let p111 = xf(V3 { x: max_x, y: max_y, z: max_z });
    let p011 = xf(V3 { x: min_x, y: max_y, z: max_z });

    let (cw, ch, cape_px) = build_cape_pixels(primary, accent, pattern, emblem);
    let inner_px = vec![shade(primary, 0.70); cw * ch];
    let edge_px = vec![shade(primary, 0.65); 16];

    for (c00, c10, c11, c01, w, h, pixels, light) in [
        (p110, p010, p000, p100, cw, ch, cape_px, 0.96_f32),
        (p011, p111, p101, p001, cw, ch, inner_px, 0.72),
        (p111, p110, p100, p101, 1, 16, edge_px.clone(), 0.68),
        (p010, p011, p001, p000, 1, 16, edge_px, 0.62),
    ] {
        let n = cross(sub(c10, c00), sub(c01, c00));
        if n.z > 0.0 {
            continue;
        }
        let depth = (c00.z + c10.z + c11.z + c01.z) * 0.25;
        faces.push(TexturedFace { c00, c10, c11, c01, light, depth, w, h, pixels });
    }
}

fn draw_textured_face(p: &egui::Painter, f: &TexturedFace, center: Pos2, scale: f32) {
    let mut mesh = egui::Mesh::default();
    let w = f.w;
    let h = f.h;
    for py in 0..h {
        let v0 = py as f32 / h as f32;
        let v1 = (py + 1) as f32 / h as f32;
        let row_t0 = lerp_v3(f.c00, f.c01, v0);
        let row_t1 = lerp_v3(f.c10, f.c11, v0);
        let row_b0 = lerp_v3(f.c00, f.c01, v1);
        let row_b1 = lerp_v3(f.c10, f.c11, v1);

        for px in 0..w {
            let col = f.pixels[py * w + px];
            if col.a() < 24 {
                continue;
            }
            let shaded = shade(col, f.light);
            let u0 = px as f32 / w as f32;
            let u1 = (px + 1) as f32 / w as f32;
            let a = project(lerp_v3(row_t0, row_t1, u0), center, scale).0;
            let b = project(lerp_v3(row_t0, row_t1, u1), center, scale).0;
            let c = project(lerp_v3(row_b0, row_b1, u1), center, scale).0;
            let d = project(lerp_v3(row_b0, row_b1, u0), center, scale).0;
            let base = mesh.vertices.len() as u32;
            mesh.colored_vertex(a, shaded);
            mesh.colored_vertex(b, shaded);
            mesh.colored_vertex(c, shaded);
            mesh.colored_vertex(d, shaded);
            mesh.add_triangle(base, base + 1, base + 2);
            mesh.add_triangle(base, base + 2, base + 3);
        }
    }
    if !mesh.indices.is_empty() {
        p.add(egui::Shape::mesh(mesh));
    }
}

fn draw_3d_player_preview(
    ui: &mut Ui,
    st: &mut StudioState,
    rect: Rect,
    skin: Option<&image::RgbaImage>,
    account_name: Option<&str>,
) {
    let resp = ui.allocate_rect(rect, Sense::drag());
    let dt = ui.input(|i| i.unstable_dt).min(0.05);
    let t = ui.input(|i| i.time) as f32;

    if resp.dragged() {
        let d = resp.drag_delta();
        st.target_yaw += d.x * 0.015;
        st.target_pitch = (st.target_pitch + d.y * 0.010).clamp(-0.62, 0.62);
        st.auto_spin = false;
    }
    if resp.hovered() {
        let scroll = ui.input(|i| i.smooth_scroll_delta.y);
        if scroll.abs() > 0.1 {
            st.target_zoom = (st.target_zoom + scroll * 0.0022).clamp(0.72, 1.42);
        }
    }
    if st.auto_spin {
        st.target_yaw += dt * 0.72;
    }

    // Smooth damped camera easing (60/120/144Hz frame-rate independent)
    st.yaw = smooth_exp(st.yaw, st.target_yaw, dt, 10.5);
    st.pitch = smooth_exp(st.pitch, st.target_pitch, dt, 10.5);
    st.zoom = smooth_exp(st.zoom, st.target_zoom, dt, 10.0);
    st.acc_switch_t = (st.acc_switch_t + dt * 3.0).min(1.0);
    let sw_ease = super::theme::ease_out_quint(st.acc_switch_t);
    let pop_scale = 0.89 + 0.11 * sw_ease;

    let p = ui.painter_at(rect);

    p.rect_filled(rect, CornerRadius::same(12), Color32::from_rgb(10, 11, 14));
    p.rect_stroke(
        rect,
        CornerRadius::same(12),
        Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 24)),
        StrokeKind::Inside,
    );

    // Exact symmetric bounding-box centering:
    // Character spans y = -12.2 (feet) to y = +20.45 (hat top) -> height = 32.65, midpoint = +4.12
    let base_scale = (rect.height() * 0.64) / 32.65;
    let scale = (base_scale * st.zoom * pop_scale).clamp(2.8, 9.5);
    let center = Pos2::new(rect.center().x, rect.center().y + 4.12 * scale);

    super::widgets::draw_radial_glow(
        &p,
        Pos2::new(center.x, center.y + scale * 3.0),
        scale * 24.0,
        Color32::from_rgba_unmultiplied(255, 255, 255, 14),
    );

    // Pedestal ellipse directly underneath feet (y = -12.2)
    let ped_y = center.y + 12.2 * scale;
    let segs = 40;
    let mut ring = Vec::with_capacity(segs + 1);
    for i in 0..=segs {
        let a = (i as f32 / segs as f32) * std::f32::consts::TAU;
        ring.push(Pos2::new(center.x + a.cos() * scale * 10.2, ped_y + a.sin() * scale * 2.3));
    }
    p.add(egui::Shape::convex_polygon(ring.clone(), Color32::from_rgb(18, 20, 25), Stroke::NONE));
    p.add(egui::Shape::line(ring, Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 95))));

    let is_64 = skin.map(|s| s.height() >= 64).unwrap_or(true);
    let arm_w = if st.slim_arms { 3.0 } else { 4.0 };
    let arm_tex_w = if st.slim_arms { 3 } else { 4 };
    let swing = if st.walk_anim { (t * 2.2).sin() * 0.09 } else { 0.0 };
    let breath = if st.walk_anim { (t * 1.9).sin() * 0.14 } else { 0.0 };
    let wave_ang = 0.22 + (t * 2.6).sin() * 0.08;
    let ts = st.tint_strength;

    let mut faces: Vec<TexturedFace> = Vec::with_capacity(72);

    let head_fb = Color32::from_rgb(206, 158, 126);
    push_uv_box(&mut faces, V3 { x: -4.0, y: 12.0 + breath, z: -4.0 }, V3 { x: 4.0, y: 20.0 + breath, z: 4.0 }, st.yaw, st.pitch, skin, (0, 0), (8, 8, 8), st.head_color, ts, head_fb, false, None, false);
    if st.show_layers {
        push_uv_box(&mut faces, V3 { x: -4.30, y: 11.70 + breath, z: -4.30 }, V3 { x: 4.30, y: 20.30 + breath, z: 4.30 }, st.yaw, st.pitch, skin, (32, 0), (8, 8, 8), st.head_color, ts, head_fb, true, None, false);
    }

    let torso_fb = Color32::from_rgb(28, 34, 48);
    push_uv_box(&mut faces, V3 { x: -4.0, y: 0.0, z: -2.0 }, V3 { x: 4.0, y: 12.0, z: 2.0 }, st.yaw, st.pitch, skin, (16, 16), (8, 12, 4), st.torso_color, ts, torso_fb, false, None, false);
    if st.show_layers && is_64 {
        push_uv_box(&mut faces, V3 { x: -4.20, y: -0.20, z: -2.20 }, V3 { x: 4.20, y: 12.20, z: 2.20 }, st.yaw, st.pitch, skin, (16, 32), (8, 12, 4), st.torso_color, ts, torso_fb, true, None, false);
    }

    let arm_fb = Color32::from_rgb(184, 214, 238);
    let r_piv = V3 { x: -4.0 - arm_w * 0.5, y: 10.0, z: 0.0 };
    push_uv_box(&mut faces, V3 { x: -4.0 - arm_w, y: 0.0, z: -2.0 }, V3 { x: -4.0, y: 12.0, z: 2.0 }, st.yaw, st.pitch, skin, (40, 16), (arm_tex_w, 12, 4), st.arms_color, ts, arm_fb, false, Some((r_piv, swing)), false);
    if st.show_layers && is_64 {
        push_uv_box(&mut faces, V3 { x: -4.10 - arm_w, y: -0.10, z: -2.10 }, V3 { x: -3.90, y: 12.10, z: 2.10 }, st.yaw, st.pitch, skin, (40, 32), (arm_tex_w, 12, 4), st.arms_color, ts, arm_fb, true, Some((r_piv, swing)), false);
    }

    let l_piv = V3 { x: 4.0 + arm_w * 0.5, y: 10.0, z: 0.0 };
    let l_uv = if is_64 { (32, 48) } else { (40, 16) };
    push_uv_box(&mut faces, V3 { x: 4.0, y: 0.0, z: -2.0 }, V3 { x: 4.0 + arm_w, y: 12.0, z: 2.0 }, st.yaw, st.pitch, skin, l_uv, (arm_tex_w, 12, 4), st.arms_color, ts, arm_fb, false, Some((l_piv, -swing)), !is_64);
    if st.show_layers && is_64 {
        push_uv_box(&mut faces, V3 { x: 3.90, y: -0.10, z: -2.10 }, V3 { x: 4.10 + arm_w, y: 12.10, z: 2.10 }, st.yaw, st.pitch, skin, (48, 48), (arm_tex_w, 12, 4), st.arms_color, ts, arm_fb, true, Some((l_piv, -swing)), false);
    }

    let leg_fb = Color32::from_rgb(20, 24, 34);
    let leg_r_piv = V3 { x: -2.0, y: 0.0, z: 0.0 };
    push_uv_box(&mut faces, V3 { x: -4.0, y: -12.0, z: -2.0 }, V3 { x: 0.0, y: 0.0, z: 2.0 }, st.yaw, st.pitch, skin, (0, 16), (4, 12, 4), st.legs_color, ts, leg_fb, false, Some((leg_r_piv, -swing * 0.7)), false);
    if st.show_layers && is_64 {
        push_uv_box(&mut faces, V3 { x: -4.18, y: -12.18, z: -2.18 }, V3 { x: 0.18, y: 0.18, z: 2.18 }, st.yaw, st.pitch, skin, (0, 32), (4, 12, 4), st.legs_color, ts, leg_fb, true, Some((leg_r_piv, -swing * 0.7)), false);
    }

    let leg_l_piv = V3 { x: 2.0, y: 0.0, z: 0.0 };
    let ll_uv = if is_64 { (16, 48) } else { (0, 16) };
    push_uv_box(&mut faces, V3 { x: 0.0, y: -12.0, z: -2.0 }, V3 { x: 4.0, y: 0.0, z: 2.0 }, st.yaw, st.pitch, skin, ll_uv, (4, 12, 4), st.legs_color, ts, leg_fb, false, Some((leg_l_piv, swing * 0.7)), !is_64);
    if st.show_layers && is_64 {
        push_uv_box(&mut faces, V3 { x: -0.18, y: -12.18, z: -2.18 }, V3 { x: 4.18, y: 0.18, z: 2.18 }, st.yaw, st.pitch, skin, (0, 48), (4, 12, 4), st.legs_color, ts, leg_fb, true, Some((leg_l_piv, swing * 0.7)), false);
    }

    if st.show_cape {
        push_cape(&mut faces, st.yaw, st.pitch, wave_ang, st.cape_primary, st.cape_accent, st.cape_pattern, st.cape_emblem);
    }

    faces.sort_by(|a, b| a.depth.partial_cmp(&b.depth).unwrap_or(std::cmp::Ordering::Equal));
    for f in &faces {
        draw_textured_face(&p, f, center, scale);
    }

    if let Some(name) = account_name {
        let lbl_r = Rect::from_min_size(Pos2::new(rect.left() + 12.0, rect.top() + 12.0), Vec2::new(140.0, 22.0));
        p.rect_filled(lbl_r, CornerRadius::same(6), Color32::from_rgba_unmultiplied(16, 18, 22, 220));
        p.rect_stroke(lbl_r, CornerRadius::same(6), Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 28)), StrokeKind::Inside);
        p.circle_filled(Pos2::new(lbl_r.left() + 10.0, lbl_r.center().y), 3.0, Color32::WHITE);
        p.text(
            Pos2::new(lbl_r.left() + 20.0, lbl_r.center().y),
            egui::Align2::LEFT_CENTER,
            name,
            FontId::new(10.5, egui::FontFamily::Name("SemiBold".into())),
            TEXT_PRIMARY,
        );
    }

    let badge_r = Rect::from_min_size(Pos2::new(rect.right() - 146.0, rect.top() + 12.0), Vec2::new(134.0, 22.0));
    p.rect_filled(badge_r, CornerRadius::same(6), Color32::from_rgba_unmultiplied(16, 18, 22, 220));
    p.rect_stroke(badge_r, CornerRadius::same(6), Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 28)), StrokeKind::Inside);
    p.text(
        badge_r.center(),
        egui::Align2::CENTER_CENTER,
        "DRAG  \u{00B7}  SCROLL ZOOM",
        FontId::new(9.5, egui::FontFamily::Name("SemiBold".into())),
        TEXT_SECONDARY,
    );

    let cam_moving = (st.yaw - st.target_yaw).abs() > 0.002
        || (st.pitch - st.target_pitch).abs() > 0.002
        || (st.zoom - st.target_zoom).abs() > 0.002
        || st.acc_switch_t < 0.999
        || st.auto_spin;
    if cam_moving {
        ui.ctx().request_repaint();
    } else {
        let focused = ui.ctx().input(|i| i.viewport().focused.unwrap_or(true));
        ui.ctx().request_repaint_after(std::time::Duration::from_millis(if focused { 33 } else { 250 }));
    }
}

fn export_skin_png_bytes(st: &StudioState, base_skin: Option<&image::RgbaImage>) -> Result<Vec<u8>, String> {
    let mut img = if let Some(b) = base_skin {
        let mut out = image::RgbaImage::from_pixel(64, 64, image::Rgba([0, 0, 0, 0]));
        for y in 0..b.height().min(64) {
            for x in 0..b.width().min(64) {
                out.put_pixel(x, y, *b.get_pixel(x, y));
            }
        }
        out
    } else {
        image::RgbaImage::from_pixel(64, 64, image::Rgba([0, 0, 0, 0]))
    };

    let apply_rect = |img: &mut image::RgbaImage, x0: u32, y0: u32, w: u32, h: u32, c: Color32, strength: f32| {
        for y in y0..(y0 + h).min(64) {
            for x in x0..(x0 + w).min(64) {
                let p = *img.get_pixel(x, y);
                if p[3] < 24 && base_skin.is_some() {
                    continue;
                }
                let base_c = if p[3] >= 24 { Color32::from_rgba_unmultiplied(p[0], p[1], p[2], 255) } else { c };
                let out_c = blend_col(base_c, c, strength);
                img.put_pixel(x, y, image::Rgba([out_c.r(), out_c.g(), out_c.b(), 255]));
            }
        }
    };
    let s = st.tint_strength;
    if let Some(c) = st.head_color {
        apply_rect(&mut img, 0, 0, 32, 16, c, s);
    } else if base_skin.is_none() {
        apply_rect(&mut img, 0, 0, 32, 16, Color32::from_rgb(206, 158, 126), 1.0);
    }
    if let Some(c) = st.torso_color {
        apply_rect(&mut img, 16, 16, 24, 16, c, s);
    } else if base_skin.is_none() {
        apply_rect(&mut img, 16, 16, 24, 16, Color32::from_rgb(28, 34, 48), 1.0);
    }
    if let Some(c) = st.arms_color {
        apply_rect(&mut img, 40, 16, 16, 16, c, s);
        apply_rect(&mut img, 32, 48, 16, 16, c, s);
    } else if base_skin.is_none() {
        apply_rect(&mut img, 40, 16, 16, 16, Color32::from_rgb(184, 214, 238), 1.0);
        apply_rect(&mut img, 32, 48, 16, 16, Color32::from_rgb(184, 214, 238), 1.0);
    }
    if let Some(c) = st.legs_color {
        apply_rect(&mut img, 0, 16, 16, 16, c, s);
        apply_rect(&mut img, 16, 48, 16, 16, c, s);
    } else if base_skin.is_none() {
        apply_rect(&mut img, 0, 16, 16, 16, Color32::from_rgb(20, 24, 34), 1.0);
        apply_rect(&mut img, 16, 48, 16, 16, Color32::from_rgb(20, 24, 34), 1.0);
    }

    let mut buf = std::io::Cursor::new(Vec::new());
    image::DynamicImage::ImageRgba8(img)
        .write_to(&mut buf, image::ImageFormat::Png)
        .map_err(|e| e.to_string())?;
    Ok(buf.into_inner())
}

fn to_data_uri(png_bytes: &[u8]) -> String {
    format!("data:image/png;base64,{}", base64::engine::general_purpose::STANDARD.encode(png_bytes))
}

fn parse_namemc_or_username(raw: &str) -> SkinImportTarget {
    let s = raw.trim();
    if let Some(pos) = s.find("namemc.com/skin/") {
        let rest = &s[pos + "namemc.com/skin/".len()..];
        let hash = rest.split(['/', '?', '#']).next().unwrap_or("").trim();
        if !hash.is_empty() {
            return SkinImportTarget::DirectUrl(format!("https://s.namemc.com/i/{}.png", hash));
        }
    }
    if let Some(pos) = s.find("namemc.com/profile/") {
        let rest = &s[pos + "namemc.com/profile/".len()..];
        let name = rest.split(['/', '?', '#']).next().unwrap_or("").trim();
        if !name.is_empty() {
            return SkinImportTarget::Username(name.to_string());
        }
    }
    if s.starts_with("http://") || s.starts_with("https://") {
        return SkinImportTarget::DirectUrl(s.to_string());
    }
    SkinImportTarget::Username(s.to_string())
}

enum SkinImportTarget {
    Username(String),
    DirectUrl(String),
}

fn run_skin_import(state: &mut LauncherState, ctx: &egui::Context, acc_id: String, raw_input: String) {
    let variant = None;
    let tx = state.tx.clone();
    match parse_namemc_or_username(&raw_input) {
        SkinImportTarget::Username(name) => {
            state.spawn(ctx, async move {
                let res = crate::auth::auth_fetch_skin_by_username(acc_id, name).await;
                let _ = tx.send(UiMsg::AccountActionDone(res));
            });
        }
        SkinImportTarget::DirectUrl(url) => {
            state.spawn(ctx, async move {
                let res = async {
                    let client = reqwest::Client::builder()
                        .timeout(std::time::Duration::from_secs(12))
                        .user_agent("MoonLauncher/3.2.0")
                        .build()
                        .map_err(|e| e.to_string())?;
                    let resp = client.get(&url).send().await.map_err(|e| e.to_string())?;
                    if !resp.status().is_success() {
                        return Err(format!("Could not fetch skin (HTTP {}). Try the player username instead.", resp.status()));
                    }
                    let bytes = resp.bytes().await.map_err(|e| e.to_string())?;
                    let img = image::load_from_memory(&bytes)
                        .map_err(|_| "Response was not a valid PNG skin (NameMC may block direct links). Try entering a Minecraft username or uploading the PNG.".to_string())?;
                    if img.width() != 64 || (img.height() != 64 && img.height() != 32) {
                        return Err(format!("Invalid skin size {}x{} (expected 64x64 or 64x32).", img.width(), img.height()));
                    }
                    let data_uri = to_data_uri(&bytes);
                    tokio::task::spawn_blocking(move || crate::auth::auth_set_offline_skin(acc_id, data_uri, variant))
                        .await
                        .unwrap_or_else(|e| Err(e.to_string()))
                }.await;
                let _ = tx.send(UiMsg::AccountActionDone(res));
            });
        }
    }
}

fn draw_bw_button(ui: &mut Ui, id: Id, label: &str, size: Vec2, primary: bool) -> bool {
    let (r, resp) = ui.allocate_exact_size(size, Sense::click());
    let h = ui.ctx().animate_bool_with_time(id, resp.hovered(), 0.12);
    let (bg, fg, rim) = if primary {
        (
            lerp_color(Color32::from_rgb(238, 240, 244), Color32::WHITE, h),
            Color32::from_rgb(10, 11, 14),
            lerp_color(Color32::from_rgb(255, 255, 255), Color32::WHITE, h),
        )
    } else {
        (
            lerp_color(Color32::from_rgb(18, 20, 24), Color32::from_rgb(30, 32, 38), h),
            lerp_color(Color32::from_rgb(198, 202, 210), Color32::WHITE, h),
            lerp_color(Color32::from_rgba_unmultiplied(255, 255, 255, 38), Color32::from_rgba_unmultiplied(255, 255, 255, 90), h),
        )
    };
    ui.painter().rect_filled(r, CornerRadius::same(RADIUS_BUTTON), bg);
    ui.painter().rect_stroke(r, CornerRadius::same(RADIUS_BUTTON), Stroke::new(1.5_f32, rim), StrokeKind::Inside);
    ui.painter().text(
        r.center(),
        egui::Align2::CENTER_CENTER,
        label,
        FontId::new(11.0, egui::FontFamily::Name("SemiBold".into())),
        fg,
    );
    resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked()
}

fn draw_pill_tag(ui: &mut Ui, text: &str, bg: Color32, fg: Color32, dot: Option<Color32>) {
    Frame::new()
        .fill(bg)
        .corner_radius(CornerRadius::same(5))
        .inner_margin(Margin::symmetric(7, 2))
        .show(ui, |ui| {
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 5.0;
                if let Some(dc) = dot {
                    let (dr, _) = ui.allocate_exact_size(Vec2::splat(6.0), Sense::hover());
                    ui.painter().circle_filled(dr.center(), 2.8, dc);
                }
                ui.label(
                    RichText::new(text)
                        .font(FontId::new(10.0, egui::FontFamily::Name("SemiBold".into())))
                        .color(fg),
                );
            });
        });
}

fn draw_stage_chip(ui: &mut Ui, label: &str, active: bool, w: f32) -> bool {
    let (r, resp) = ui.allocate_exact_size(Vec2::new(w, 24.0), Sense::click());
    let h = ui.ctx().animate_bool_with_time(resp.id.with("sc"), resp.hovered(), 0.12);
    let bg = if active {
        Color32::from_rgb(242, 244, 247)
    } else {
        lerp_color(Color32::from_rgb(18, 20, 25), Color32::from_rgb(30, 33, 40), h)
    };
    let rim = if active {
        Color32::WHITE
    } else {
        lerp_color(Color32::from_rgba_unmultiplied(255, 255, 255, 28), Color32::from_rgba_unmultiplied(255, 255, 255, 80), h)
    };
    ui.painter().rect_filled(r, CornerRadius::same(6), bg);
    ui.painter().rect_stroke(r, CornerRadius::same(6), Stroke::new(1.5_f32, rim), StrokeKind::Inside);
    ui.painter().text(
        r.center(),
        egui::Align2::CENTER_CENTER,
        label,
        FontId::new(9.5, egui::FontFamily::Name("SemiBold".into())),
        if active { Color32::from_rgb(10, 11, 14) } else { TEXT_SECONDARY },
    );
    resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked()
}

pub fn draw_accounts_tab(ui: &mut Ui, state: &mut LauncherState) {
    let ctx = ui.ctx().clone();
    let is_onboarding = state.accounts.is_empty();
    let mut st = load_studio(&ctx);

    let total_w = ui.available_width();
    let col_gap = 18.0_f32;
    let left_w = ((total_w - col_gap) * 0.44).max(320.0);
    let right_w = (total_w - col_gap - left_w).max(370.0);
    let avail_h = (ui.available_height() - 10.0).max(460.0);

    let start = ui.cursor().min;
    let left_rect = Rect::from_min_size(start, Vec2::new(left_w, avail_h));
    let right_rect = Rect::from_min_size(Pos2::new(left_rect.right() + col_gap, start.y), Vec2::new(right_w, avail_h));

    let active_acc_opt = state.active_account.clone();
    let active_skin_rgba = active_acc_opt
        .as_ref()
        .and_then(|acc| state.textures.account_skin_rgba(acc).cloned());

    // LEFT COLUMN: Accounts setup & whole-card clickable switcher (sleek Black & White)
    ui.allocate_new_ui(egui::UiBuilder::new().max_rect(left_rect), |ui| {
        ui.set_width(left_w);
        ui.label(
            RichText::new(if is_onboarding { "WELCOME  \u{00B7}  SET UP ACCOUNT" } else { "ACCOUNTS" })
                .font(font_section(20.0))
                .color(TEXT_PRIMARY),
        );
        if is_onboarding {
            ui.add_space(2.0);
            ui.label(
                RichText::new("Sign in with Microsoft or create a cracked/offline profile to get started.")
                    .size(12.0)
                    .color(TEXT_SECONDARY),
            );
        }
        ui.add_space(12.0);

        let (ms_r, ms_resp) = ui.allocate_exact_size(Vec2::new(left_w, 40.0), Sense::click());
        let mh = ui.ctx().animate_bool_with_time(Id::new("acc_ms_tab_h"), ms_resp.hovered(), 0.13);
        let ms_bg = lerp_color(Color32::from_rgb(18, 20, 25), Color32::from_rgb(30, 33, 40), mh);
        ui.painter().rect_filled(ms_r, CornerRadius::same(10), ms_bg);
        ui.painter().rect_stroke(ms_r, CornerRadius::same(10), Stroke::new(1.5_f32, lerp_color(BORDER_DEFAULT, BORDER_HOVER, mh)), StrokeKind::Inside);
        draw_microsoft_logo(ui.painter(), Pos2::new(ms_r.center().x - 96.0, ms_r.center().y), 15.0);
        ui.painter().text(
            Pos2::new(ms_r.center().x + 8.0, ms_r.center().y),
            egui::Align2::CENTER_CENTER,
            "SIGN IN WITH MICROSOFT",
            FontId::new(12.0, egui::FontFamily::Name("SemiBold".into())),
            TEXT_PRIMARY,
        );
        if state.ms_device_code.is_none() && ms_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
            let tx = state.tx.clone();
            state.spawn(&ctx, async move {
                let _ = tx.send(UiMsg::MsLoginStarted(crate::auth::auth_start_microsoft_login().await));
            });
        }
        if let Some(dc) = &state.ms_device_code {
            ui.add_space(8.0);
            Frame::new()
                .fill(BG_CARD)
                .stroke(Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 70)))
                .corner_radius(CornerRadius::same(10))
                .inner_margin(Margin::same(12))
                .show(ui, |ui| {
                    ui.label(RichText::new(format!("Enter code {} at {}", dc.user_code, dc.verification_uri)).color(Color32::WHITE));
                    ui.add_space(6.0);
                    ui.horizontal(|ui| {
                        if moon_secondary_button(ui, "Copy Code", Vec2::new(96.0, 28.0)).clicked() {
                            ctx.copy_text(dc.user_code.clone());
                        }
                        if moon_secondary_button(ui, "Open Browser", Vec2::new(112.0, 28.0)).clicked() {
                            let _ = open::that(&dc.verification_uri);
                        }
                        ui.spinner();
                    });
                });
        }

        ui.add_space(10.0);
        ui.label(
            RichText::new("OR ADD CRACKED / OFFLINE")
                .font(FontId::new(10.0, egui::FontFamily::Name("SemiBold".into())))
                .color(TEXT_MUTED),
        );
        ui.add_space(5.0);

        ui.horizontal(|ui| {
            let input_w = (left_w - 130.0).max(160.0);
            moon_text_input(ui, &mut state.offline_username, "Cracked / Offline username...", input_w, 36.0);
            if draw_bw_button(ui, Id::new("acc_add_bw"), "ADD ACCOUNT", Vec2::new(122.0, 36.0), true)
                && !state.offline_username.trim().is_empty()
            {
                let name = state.offline_username.trim().to_string();
                state.offline_username.clear();
                let tx = state.tx.clone();
                state.spawn(&ctx, async move {
                    let res = tokio::task::spawn_blocking(move || crate::auth::auth_add_offline_account(name))
                        .await
                        .unwrap_or_else(|e| Err(e.to_string()));
                    let _ = tx.send(UiMsg::AccountActionDone(res));
                });
            }
        });

        ui.add_space(12.0);
        let list_h = (avail_h - 225.0).max(160.0);
        egui::ScrollArea::vertical().id_salt("acc_tab_list").max_height(list_h).show(ui, |ui| {
            for acc in state.accounts.clone() {
                let is_ms = acc.account_type == AccountType::Microsoft;
                let card_w = ui.available_width();
                let card_h = 66.0;
                let (card_rect, card_resp) = ui.allocate_exact_size(Vec2::new(card_w, card_h), Sense::click());
                let hov_raw = ui.ctx().animate_bool_with_time(
                    Id::new("acc_card_hov").with(&acc.id),
                    card_resp.hovered(),
                    0.18,
                );
                let act_raw = ui.ctx().animate_bool_with_time(
                    Id::new("acc_card_act").with(&acc.id),
                    acc.is_active,
                    0.26,
                );
                let hov = super::theme::ease_out_quint(hov_raw);
                let act_t = super::theme::ease_out_quint(act_raw);

                // Subtle smooth hover lift
                let draw_rect = card_rect.translate(Vec2::new(0.0, -1.5 * hov));

                // High-craft monochrome black & white finish with animated active transitions
                let base_bg = lerp_color(Color32::from_rgb(13, 14, 17), Color32::from_rgb(20, 22, 28), hov);
                let card_bg = lerp_color(base_bg, Color32::from_rgb(22, 24, 30), act_t);
                let base_border = lerp_color(
                    Color32::from_rgba_unmultiplied(255, 255, 255, 24),
                    Color32::from_rgba_unmultiplied(255, 255, 255, 84),
                    hov,
                );
                let card_border = lerp_color(
                    base_border,
                    Color32::from_rgba_unmultiplied(255, 255, 255, 142),
                    act_t,
                );

                ui.painter().rect_filled(draw_rect, CornerRadius::same(11), card_bg);
                // Smooth animated left active indicator bar
                if act_t > 0.02 {
                    let bar_h = 26.0 * act_t;
                    let bar_r = Rect::from_center_size(
                        Pos2::new(draw_rect.left() + 2.5, draw_rect.center().y),
                        Vec2::new(3.0, bar_h),
                    );
                    ui.painter().rect_filled(
                        bar_r,
                        CornerRadius::same(2),
                        Color32::from_rgba_unmultiplied(255, 255, 255, (act_t * 245.0) as u8),
                    );
                }
                ui.painter().rect_stroke(draw_rect, CornerRadius::same(11), Stroke::new(1.5_f32, card_border), StrokeKind::Inside);

                let mut remove_clicked = false;
                let inner = draw_rect.shrink2(Vec2::new(12.0, 10.0));
                ui.allocate_new_ui(egui::UiBuilder::new().max_rect(inner), |ui| {
                    ui.horizontal_centered(|ui| {
                        let head_tex = state.textures.account_head_texture(&acc).cloned();
                        let (hr, _) = ui.allocate_exact_size(Vec2::splat(42.0), Sense::hover());
                        if let Some(tex) = head_tex {
                            ui.painter().image(
                                tex.id(),
                                hr,
                                Rect::from_min_max(Pos2::ZERO, Pos2::new(1.0, 1.0)),
                                Color32::WHITE,
                            );
                        } else {
                            ui.painter().rect_filled(hr, CornerRadius::same(7), Color32::from_rgb(24, 26, 32));
                            ui.painter().text(
                                hr.center(),
                                egui::Align2::CENTER_CENTER,
                                acc.username.chars().next().unwrap_or('?').to_ascii_uppercase().to_string(),
                                FontId::new(16.0, egui::FontFamily::Name("SemiBold".into())),
                                TEXT_SECONDARY,
                            );
                        }
                        ui.painter().rect_stroke(
                            hr,
                            CornerRadius::same(7),
                            Stroke::new(1.25_f32, Color32::from_rgba_unmultiplied(255, 255, 255, if acc.is_active { 70 } else { 32 })),
                            StrokeKind::Inside,
                        );

                        ui.add_space(6.0);
                        ui.vertical(|ui| {
                            ui.spacing_mut().item_spacing.y = 4.0;
                            ui.horizontal(|ui| {
                                ui.label(
                                    RichText::new(&acc.username)
                                        .font(FontId::new(14.0, egui::FontFamily::Name("SemiBold".into())))
                                        .color(TEXT_PRIMARY),
                                );
                                if acc.is_active {
                                    draw_pill_tag(
                                        ui,
                                        "ACTIVE",
                                        Color32::from_rgba_unmultiplied(255, 255, 255, 22),
                                        Color32::from_rgb(248, 249, 252),
                                        Some(Color32::WHITE),
                                    );
                                }
                            });
                            if is_ms {
                                draw_pill_tag(
                                    ui,
                                    "Microsoft",
                                    Color32::from_rgb(24, 26, 32),
                                    Color32::from_rgb(220, 224, 232),
                                    None,
                                );
                            } else {
                                draw_pill_tag(
                                    ui,
                                    "Offline",
                                    Color32::from_rgb(20, 22, 27),
                                    Color32::from_rgb(162, 168, 180),
                                    None,
                                );
                            }
                        });

                        ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                            let (rr, rresp) = ui.allocate_exact_size(Vec2::new(66.0, 28.0), Sense::click());
                            let rh = ui.ctx().animate_bool_with_time(Id::new("acc_rm_h").with(&acc.id), rresp.hovered(), 0.12);
                            let rm_bg = lerp_color(Color32::from_rgb(18, 20, 24), Color32::from_rgb(76, 22, 30), rh);
                            let rm_rim = lerp_color(Color32::from_rgba_unmultiplied(255, 255, 255, 38), Color32::from_rgba_unmultiplied(248, 113, 113, 150), rh);
                            let rm_fg = lerp_color(Color32::from_rgb(176, 182, 194), Color32::from_rgb(252, 165, 165), rh);
                            ui.painter().rect_filled(rr, CornerRadius::same(7), rm_bg);
                            ui.painter().rect_stroke(rr, CornerRadius::same(7), Stroke::new(1.5_f32, rm_rim), StrokeKind::Inside);
                            ui.painter().text(rr.center(), egui::Align2::CENTER_CENTER, "Remove", FontId::new(11.0, egui::FontFamily::Name("SemiBold".into())), rm_fg);
                            if rresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                remove_clicked = true;
                            }

                            if !acc.is_active {
                                let (ur, uresp) = ui.allocate_exact_size(Vec2::new(56.0, 28.0), Sense::click());
                                let uh = ui.ctx().animate_bool_with_time(Id::new("acc_use_h").with(&acc.id), uresp.hovered() || card_resp.hovered(), 0.12);
                                let use_bg = lerp_color(Color32::from_rgb(236, 238, 242), Color32::WHITE, uh);
                                ui.painter().rect_filled(ur, CornerRadius::same(7), use_bg);
                                ui.painter().rect_stroke(ur, CornerRadius::same(7), Stroke::new(1.5_f32, Color32::WHITE), StrokeKind::Inside);
                                ui.painter().text(ur.center(), egui::Align2::CENTER_CENTER, "Use", FontId::new(11.5, egui::FontFamily::Name("SemiBold".into())), Color32::from_rgb(10, 11, 14));
                                if uresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() && !acc.is_active {
                                    let (id, tx) = (acc.id.clone(), state.tx.clone());
                                    state.spawn(&ctx, async move {
                                        let res = tokio::task::spawn_blocking(move || crate::auth::auth_set_active_account(id))
                                            .await
                                            .unwrap_or_else(|e| Err(e.to_string()));
                                        let _ = tx.send(UiMsg::AccountActionDone(res));
                                    });
                                }
                            }
                        });
                    });
                });

                if remove_clicked {
                    let (id, tx) = (acc.id.clone(), state.tx.clone());
                    state.spawn(&ctx, async move {
                        let res = tokio::task::spawn_blocking(move || crate::auth::auth_remove_account(id))
                            .await
                            .unwrap_or_else(|e| Err(e.to_string()));
                        let _ = tx.send(UiMsg::AccountRemoved(res));
                    });
                } else if card_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() && !acc.is_active {
                    // Whole card clickable to select/activate account!
                    let (id, tx) = (acc.id.clone(), state.tx.clone());
                    state.spawn(&ctx, async move {
                        let res = tokio::task::spawn_blocking(move || crate::auth::auth_set_active_account(id))
                            .await
                            .unwrap_or_else(|e| Err(e.to_string()));
                        let _ = tx.send(UiMsg::AccountActionDone(res));
                    });
                }
                ui.add_space(8.0);
            }
        });

        if let Some(active) = active_acc_opt.clone() {
            ui.add_space(4.0);
            ui.label(
                RichText::new("NAMEMC / MOJANG SKIN SYNC")
                    .font(FontId::new(10.0, egui::FontFamily::Name("SemiBold".into())))
                    .color(TEXT_MUTED),
            );
            ui.add_space(4.0);
            ui.horizontal(|ui| {
                let iw = (left_w - 114.0).max(140.0);
                moon_text_input(ui, &mut state.skin_fetch_username, "Username or NameMC URL...", iw, 34.0);
                if draw_bw_button(ui, Id::new("acc_sync_bw"), "APPLY SKIN", Vec2::new(106.0, 34.0), true)
                    && !state.skin_fetch_username.trim().is_empty()
                {
                    let inp = state.skin_fetch_username.trim().to_string();
                    state.textures.invalidate_account_skin(&active.id);
                    run_skin_import(state, &ctx, active.id.clone(), inp);
                    state.push_toast(&ctx, ToastKind::Info, "Fetching skin...");
                }
            });
        }
    });

    // RIGHT COLUMN: Highly customizable 3D Skin & Cape Studio
    ui.allocate_new_ui(egui::UiBuilder::new().max_rect(right_rect), |ui| {
        ui.set_width(right_w);
        Frame::new()
            .fill(BG_CARD)
            .stroke(Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 26)))
            .corner_radius(CornerRadius::same(RADIUS_CARD))
            .inner_margin(Margin::same(16))
            .show(ui, |ui| {
                ui.set_width(right_w - 32.0);
                ui.horizontal(|ui| {
                    ui.label(RichText::new("3D SKIN & CAPE STUDIO").font(font_section(15.5)).color(TEXT_PRIMARY));
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        if draw_stage_chip(ui, if st.show_cape { "CAPE ON" } else { "CAPE OFF" }, st.show_cape, 66.0) {
                            st.show_cape = !st.show_cape;
                        }
                        if draw_stage_chip(ui, if st.show_layers { "LAYERS" } else { "BASE" }, st.show_layers, 58.0) {
                            st.show_layers = !st.show_layers;
                        }
                        if draw_stage_chip(ui, if st.slim_arms { "SLIM" } else { "CLASSIC" }, st.slim_arms, 58.0) {
                            st.slim_arms = !st.slim_arms;
                        }
                    });
                });
                ui.add_space(8.0);

                let preview_h = (avail_h - 280.0).clamp(210.0, 310.0);
                // Trigger smooth 3D character spin-in pop when switching active accounts
                let cur_acc_id = active_acc_opt.as_ref().map(|a| a.id.as_str()).unwrap_or("");
                if cur_acc_id != st.last_acc_id {
                    st.last_acc_id = cur_acc_id.to_string();
                    st.acc_switch_t = 0.0;
                    st.yaw = st.target_yaw - 0.85;
                }
                let (pr, _) = ui.allocate_exact_size(Vec2::new(right_w - 32.0, preview_h), Sense::hover());
                draw_3d_player_preview(
                    ui,
                    &mut st,
                    pr,
                    active_skin_rgba.as_ref(),
                    active_acc_opt.as_ref().map(|a| a.username.as_str()),
                );

                // Camera quick bar (smooth damped easing targets)
                ui.add_space(6.0);
                ui.horizontal(|ui| {
                    if draw_stage_chip(ui, "FRONT", (st.target_yaw % std::f32::consts::TAU).abs() < 0.25, 52.0) {
                        st.target_yaw = 0.0;
                        st.target_pitch = 0.06;
                        st.auto_spin = false;
                    }
                    if draw_stage_chip(ui, "BACK", (st.target_yaw - std::f32::consts::PI).abs() < 0.25, 48.0) {
                        st.target_yaw = std::f32::consts::PI;
                        st.target_pitch = 0.06;
                        st.auto_spin = false;
                    }
                    if draw_stage_chip(ui, if st.auto_spin { "SPIN ON" } else { "SPIN" }, st.auto_spin, 58.0) {
                        st.auto_spin = !st.auto_spin;
                    }
                    if draw_stage_chip(ui, if st.walk_anim { "IDLE ON" } else { "STATIC" }, st.walk_anim, 58.0) {
                        st.walk_anim = !st.walk_anim;
                    }
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        if draw_stage_chip(ui, "RESET VIEW", false, 76.0) {
                            st.target_yaw = 0.42;
                            st.target_pitch = 0.10;
                            st.target_zoom = 1.0;
                            st.auto_spin = false;
                        }
                    });
                });

                ui.add_space(10.0);

                // SKIN | CAPE | NAMEMC / IMPORT tabs (smooth fade transition)
                ui.horizontal(|ui| {
                    for (m, lbl) in [(0u8, "SKIN"), (1u8, "CAPE"), (2u8, "NAMEMC / IMPORT")] {
                        let w = if m == 2 { 126.0 } else { 78.0 };
                        if draw_stage_chip(ui, lbl, st.mode == m, w) {
                            st.mode = m;
                        }
                    }
                });
                if st.mode != st.last_mode {
                    st.last_mode = st.mode;
                    st.mode_fade_t = 0.0;
                }
                let dt_m = ui.input(|i| i.unstable_dt).min(0.05);
                st.mode_fade_t = (st.mode_fade_t + dt_m * 4.5).min(1.0);
                ui.add_space(8.0);

                match st.mode {
                    0 => {
                        ui.horizontal(|ui| {
                            for (p_idx, lbl) in [(0u8, "HEAD"), (1, "TORSO"), (2, "ARMS"), (3, "LEGS")] {
                                let active = st.selected_part == p_idx;
                                let (r, resp) = ui.allocate_exact_size(Vec2::new(56.0, 23.0), Sense::click());
                                ui.painter().rect_filled(r, CornerRadius::same(5), if active { BG_HOVER } else { Color32::TRANSPARENT });
                                ui.painter().text(r.center(), egui::Align2::CENTER_CENTER, lbl, FontId::new(10.0, egui::FontFamily::Name("SemiBold".into())), if active { TEXT_PRIMARY } else { TEXT_MUTED });
                                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                    st.selected_part = p_idx;
                                }
                            }
                            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                                if draw_stage_chip(ui, "RESET ALL", false, 72.0) {
                                    st.head_color = None;
                                    st.torso_color = None;
                                    st.arms_color = None;
                                    st.legs_color = None;
                                }
                                if draw_stage_chip(ui, "RANDOM", false, 60.0) {
                                    let t = ui.input(|i| i.time);
                                    let seed = (t * 1000.0) as u32;
                                    let col_at = |k: u32| Color32::from_rgb(
                                        (((seed.wrapping_mul(37 + k)) % 200) + 35) as u8,
                                        (((seed.wrapping_mul(73 + k * 3)) % 200) + 35) as u8,
                                        (((seed.wrapping_mul(113 + k * 7)) % 200) + 35) as u8,
                                    );
                                    st.torso_color = Some(col_at(1));
                                    st.arms_color = Some(col_at(2));
                                    st.legs_color = Some(col_at(3));
                                }
                            });
                        });
                        ui.add_space(6.0);
                        ui.horizontal_wrapped(|ui| {
                            // Full custom RGB color picker for the selected part
                            let cur = match st.selected_part {
                                0 => st.head_color,
                                1 => st.torso_color,
                                2 => st.arms_color,
                                _ => st.legs_color,
                            };
                            let mut edit_col = cur.unwrap_or(st.picker_tmp);
                            if ui.color_edit_button_srgba(&mut edit_col).changed() {
                                st.picker_tmp = edit_col;
                                match st.selected_part {
                                    0 => st.head_color = Some(edit_col),
                                    1 => st.torso_color = Some(edit_col),
                                    2 => st.arms_color = Some(edit_col),
                                    _ => st.legs_color = Some(edit_col),
                                }
                            }
                            for col in [
                                Color32::from_rgb(206, 158, 126),
                                Color32::from_rgb(138, 92, 62),
                                Color32::from_rgb(18, 20, 26),
                                Color32::from_rgb(242, 244, 248),
                                Color32::from_rgb(16, 185, 129),
                                Color32::from_rgb(56, 189, 248),
                                Color32::from_rgb(99, 102, 241),
                                Color32::from_rgb(190, 62, 82),
                                Color32::from_rgb(217, 155, 42),
                            ] {
                                let (sr, sresp) = ui.allocate_exact_size(Vec2::splat(22.0), Sense::click());
                                ui.painter().rect_filled(sr, CornerRadius::same(6), col);
                                ui.painter().rect_stroke(sr, CornerRadius::same(6), Stroke::new(1.5_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 50)), StrokeKind::Inside);
                                if sresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                    st.picker_tmp = col;
                                    match st.selected_part {
                                        0 => st.head_color = Some(col),
                                        1 => st.torso_color = Some(col),
                                        2 => st.arms_color = Some(col),
                                        _ => st.legs_color = Some(col),
                                    }
                                }
                            }
                        });
                        ui.add_space(6.0);
                        ui.horizontal(|ui| {
                            ui.label(RichText::new("BLEND").font(FontId::new(9.5, egui::FontFamily::Name("SemiBold".into()))).color(TEXT_MUTED));
                            ui.add(egui::Slider::new(&mut st.tint_strength, 0.15..=1.0).show_value(false));
                            ui.label(RichText::new(format!("{}%", (st.tint_strength * 100.0) as u32)).size(10.5).color(TEXT_SECONDARY));
                            if draw_stage_chip(ui, "CLEAR PART", false, 78.0) {
                                match st.selected_part {
                                    0 => st.head_color = None,
                                    1 => st.torso_color = None,
                                    2 => st.arms_color = None,
                                    _ => st.legs_color = None,
                                }
                            }
                        });
                    }
                    1 => {
                        ui.horizontal_wrapped(|ui| {
                            for (idx, lbl, c1, c2) in [
                                (0u8, "Obsidian", Color32::from_rgb(18, 20, 28), Color32::from_rgb(240, 242, 246)),
                                (1, "Frost", Color32::from_rgb(38, 66, 108), Color32::from_rgb(224, 242, 254)),
                                (2, "Emerald", Color32::from_rgb(12, 54, 46), Color32::from_rgb(52, 211, 153)),
                                (3, "Crimson", Color32::from_rgb(72, 18, 28), Color32::from_rgb(248, 113, 113)),
                                (4, "Starlight", Color32::from_rgb(30, 27, 75), Color32::from_rgb(165, 180, 252)),
                                (5, "Pearl", Color32::from_rgb(220, 224, 232), Color32::from_rgb(15, 18, 26)),
                            ] {
                                let active = st.cape_preset == idx;
                                let (r, resp) = ui.allocate_exact_size(Vec2::new(72.0, 24.0), Sense::click());
                                ui.painter().rect_filled(r, CornerRadius::same(6), if active { BG_HOVER } else { BG_CARD_ELEVATED });
                                ui.painter().rect_stroke(r, CornerRadius::same(6), Stroke::new(1.5_f32, if active { c2 } else { BORDER_DEFAULT }), StrokeKind::Inside);
                                ui.painter().text(r.center(), egui::Align2::CENTER_CENTER, lbl, FontId::new(10.0, egui::FontFamily::Name("SemiBold".into())), if active { TEXT_PRIMARY } else { TEXT_SECONDARY });
                                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                    st.cape_preset = idx;
                                    st.cape_primary = c1;
                                    st.cape_accent = c2;
                                    st.show_cape = true;
                                    st.target_yaw = std::f32::consts::PI - 0.35;
                                }
                            }
                        });
                        ui.add_space(6.0);
                        ui.horizontal(|ui| {
                            ui.label(RichText::new("BASE").font(FontId::new(9.5, egui::FontFamily::Name("SemiBold".into()))).color(TEXT_MUTED));
                            ui.color_edit_button_srgba(&mut st.cape_primary);
                            ui.add_space(8.0);
                            ui.label(RichText::new("ACCENT").font(FontId::new(9.5, egui::FontFamily::Name("SemiBold".into()))).color(TEXT_MUTED));
                            ui.color_edit_button_srgba(&mut st.cape_accent);
                        });
                        ui.add_space(5.0);
                        ui.horizontal_wrapped(|ui| {
                            for (p_idx, p_lbl) in [(0u8, "GRADIENT"), (1, "SOLID"), (2, "SPLIT"), (3, "CHECKER"), (4, "BORDER")] {
                                if draw_stage_chip(ui, p_lbl, st.cape_pattern == p_idx, 66.0) {
                                    st.cape_pattern = p_idx;
                                    st.target_yaw = std::f32::consts::PI - 0.35;
                                }
                            }
                        });
                        ui.add_space(4.0);
                        ui.horizontal(|ui| {
                            for (e_idx, e_lbl) in [(0u8, "CRESCENT"), (1, "STAR"), (2, "STRIPE"), (3, "NONE")] {
                                if draw_stage_chip(ui, e_lbl, st.cape_emblem == e_idx, 68.0) {
                                    st.cape_emblem = e_idx;
                                    st.target_yaw = std::f32::consts::PI - 0.35;
                                }
                            }
                        });
                    }
                    _ => {
                        ui.label(
                            RichText::new("Paste a NameMC URL, Minecraft username, or direct 64x64 PNG link:")
                                .size(11.0)
                                .color(TEXT_SECONDARY),
                        );
                        ui.add_space(6.0);
                        ui.horizontal(|ui| {
                            let iw = (right_w - 156.0).max(160.0);
                            moon_text_input(ui, &mut st.import_input, "https://namemc.com/profile/Notch or username", iw, 34.0);
                            if draw_bw_button(ui, Id::new("st_imp_bw"), "IMPORT SKIN", Vec2::new(112.0, 34.0), true)
                                && !st.import_input.trim().is_empty()
                            {
                                if let Some(active) = active_acc_opt.clone() {
                                    if active.account_type == AccountType::Offline {
                                        let inp = st.import_input.trim().to_string();
                                        state.textures.invalidate_account_skin(&active.id);
                                        run_skin_import(state, &ctx, active.id.clone(), inp);
                                        state.push_toast(&ctx, ToastKind::Info, "Importing skin...");
                                    } else {
                                        state.push_toast(&ctx, ToastKind::Info, "Skin import applies to Offline accounts (Microsoft syncs from Mojang).");
                                    }
                                }
                            }
                        });
                    }
                }

                ui.add_space(10.0);
                ui.horizontal(|ui| {
                    if draw_bw_button(ui, Id::new("st_upl_bw"), "UPLOAD PNG", Vec2::new(106.0, 32.0), false) {
                        if let Some(active) = active_acc_opt.clone() {
                            if active.account_type == AccountType::Offline {
                                if let Some(p) = rfd::FileDialog::new().add_filter("PNG Skin", &["png"]).pick_file() {
                                    match std::fs::read(&p) {
                                        Ok(bytes) => {
                                            let data_uri = to_data_uri(&bytes);
                                            let (id, tx) = (active.id.clone(), state.tx.clone());
                                            state.textures.invalidate_account_skin(&id);
                                            state.spawn(&ctx, async move {
                                                let res = tokio::task::spawn_blocking(move || crate::auth::auth_set_offline_skin(id, data_uri, None))
                                                    .await
                                                    .unwrap_or_else(|e| Err(e.to_string()));
                                                let _ = tx.send(UiMsg::AccountActionDone(res));
                                            });
                                        }
                                        Err(e) => state.push_toast(&ctx, ToastKind::Error, e.to_string()),
                                    }
                                }
                            } else {
                                state.push_toast(&ctx, ToastKind::Info, "Custom PNG skins apply to Offline accounts.");
                            }
                        }
                    }
                    ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                        if draw_bw_button(ui, Id::new("st_save_bw"), "EXPORT & APPLY", Vec2::new(124.0, 32.0), true) {
                            match export_skin_png_bytes(&st, active_skin_rgba.as_ref()) {
                                Ok(png_bytes) => {
                                    if let Some(path) = rfd::FileDialog::new().set_file_name("moon_skin.png").add_filter("PNG", &["png"]).save_file() {
                                        if let Err(e) = std::fs::write(&path, &png_bytes) {
                                            state.push_toast(&ctx, ToastKind::Error, e.to_string());
                                        } else {
                                            if let Some(active) = active_acc_opt.clone() {
                                                if active.account_type == AccountType::Offline {
                                                    let data_uri = to_data_uri(&png_bytes);
                                                    let (id, tx) = (active.id.clone(), state.tx.clone());
                                                    state.textures.invalidate_account_skin(&id);
                                                    state.spawn(&ctx, async move {
                                                        let res = tokio::task::spawn_blocking(move || crate::auth::auth_set_offline_skin(id, data_uri, None))
                                                            .await
                                                            .unwrap_or_else(|e| Err(e.to_string()));
                                                        let _ = tx.send(UiMsg::AccountActionDone(res));
                                                    });
                                                }
                                            }
                                            state.push_toast(&ctx, ToastKind::Success, "Skin PNG exported & applied!");
                                        }
                                    }
                                }
                                Err(e) => state.push_toast(&ctx, ToastKind::Error, e),
                            }
                        }
                    });
                });
            });
    });

    ui.advance_cursor_after_rect(Rect::from_min_max(left_rect.min, right_rect.max));
    save_studio(&ctx, st);
}
