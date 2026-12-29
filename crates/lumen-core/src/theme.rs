use serde::{Deserialize, Serialize};

use crate::settings::{BackdropMode, MenuTextMode, ReaderSettings};

/// Computed Material Design 3 color tokens seeded from the configured primary color (#0B4674).
/// Each color is serialized as an ARGB hex string ("#AARRGGBB") so Compose can consume it directly.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ThemeTokens {
    pub is_dark: bool,
    pub seed_hex: String,
    pub primary: String,
    pub on_primary: String,
    pub primary_container: String,
    pub on_primary_container: String,
    pub secondary: String,
    pub on_secondary: String,
    pub secondary_container: String,
    pub on_secondary_container: String,
    pub tertiary: String,
    pub on_tertiary: String,
    pub tertiary_container: String,
    pub on_tertiary_container: String,
    pub background: String,
    pub on_background: String,
    pub surface: String,
    pub on_surface: String,
    pub surface_variant: String,
    pub on_surface_variant: String,
    pub surface_container_lowest: String,
    pub surface_container_low: String,
    pub surface_container: String,
    pub surface_container_high: String,
    pub surface_container_highest: String,
    pub outline: String,
    pub outline_variant: String,
    pub error: String,
    pub on_error: String,
    /// Reader-specific translucent & glass tokens
    pub reader_background: String,
    pub reader_text: String,
    pub reader_secondary_text: String,
    pub glass_surface: String,
    pub glass_surface_strong: String,
    pub glass_border: String,
    pub playback_highlight_bg: String,
    pub playback_highlight_border: String,
    pub ambient_top: String,
    pub ambient_bottom: String,
    pub use_wallpaper_backdrop: bool,
    pub contrast_ratio_on_primary: f32,
    /// Customizable reading-menu tokens
    pub menu_surface: String,
    pub menu_surface_strong: String,
    pub menu_text: String,
    pub menu_secondary_text: String,
    pub menu_border: String,
    pub menu_corner_radius_dp: f32,
    pub menu_compact_mode: bool,
    pub menu_is_dark: bool,
}

#[derive(Debug, Clone, Copy)]
struct Rgb {
    r: u8,
    g: u8,
    b: u8,
}

#[derive(Debug, Clone, Copy)]
struct Hsl {
    h: f32, // 0..360
    s: f32, // 0..1
}

impl Rgb {
    fn from_hex(hex: &str) -> Self {
        let s = hex.trim().trim_start_matches('#');
        if s.len() != 6 {
            return Self { r: 0x0B, g: 0x46, b: 0x74 };
        }
        let r = u8::from_str_radix(&s[0..2], 16).unwrap_or(0x0B);
        let g = u8::from_str_radix(&s[2..4], 16).unwrap_or(0x46);
        let b = u8::from_str_radix(&s[4..6], 16).unwrap_or(0x74);
        Self { r, g, b }
    }

    fn to_argb_hex(self, alpha: f32) -> String {
        let a = (alpha.clamp(0.0, 1.0) * 255.0).round() as u8;
        format!("#{:02X}{:02X}{:02X}{:02X}", a, self.r, self.g, self.b)
    }

    fn to_hex_opaque(self) -> String {
        self.to_argb_hex(1.0)
    }

    fn relative_luminance(self) -> f32 {
        fn channel(v: u8) -> f32 {
            let c = v as f32 / 255.0;
            if c <= 0.03928 {
                c / 12.92
            } else {
                ((c + 0.055) / 1.055).powf(2.4)
            }
        }
        0.2126 * channel(self.r) + 0.7152 * channel(self.g) + 0.0722 * channel(self.b)
    }

    fn contrast_ratio(self, other: Self) -> f32 {
        let l1 = self.relative_luminance();
        let l2 = other.relative_luminance();
        let (hi, lo) = if l1 > l2 { (l1, l2) } else { (l2, l1) };
        (hi + 0.05) / (lo + 0.05)
    }

    fn to_hsl(self) -> Hsl {
        let r = self.r as f32 / 255.0;
        let g = self.g as f32 / 255.0;
        let b = self.b as f32 / 255.0;
        let max = r.max(g).max(b);
        let min = r.min(g).min(b);
        let delta = max - min;
        let l = (max + min) / 2.0;

        let s = if delta == 0.0 {
            0.0
        } else {
            delta / (1.0 - (2.0 * l - 1.0).abs())
        };

        let h = if delta == 0.0 {
            0.0
        } else if (max - r).abs() < f32::EPSILON {
            60.0 * (((g - b) / delta).rem_euclid(6.0))
        } else if (max - g).abs() < f32::EPSILON {
            60.0 * (((b - r) / delta) + 2.0)
        } else {
            60.0 * (((r - g) / delta) + 4.0)
        };

        Hsl { h, s }
    }

    fn from_hsl(h: f32, s: f32, l: f32) -> Self {
        let h = h.rem_euclid(360.0);
        let s = s.clamp(0.0, 1.0);
        let l = l.clamp(0.0, 1.0);
        let c = (1.0 - (2.0 * l - 1.0).abs()) * s;
        let x = c * (1.0 - (((h / 60.0).rem_euclid(2.0)) - 1.0).abs());
        let m = l - c / 2.0;

        let (r1, g1, b1) = match h {
            h if h < 60.0 => (c, x, 0.0),
            h if h < 120.0 => (x, c, 0.0),
            h if h < 180.0 => (0.0, c, x),
            h if h < 240.0 => (0.0, x, c),
            h if h < 300.0 => (x, 0.0, c),
            _ => (c, 0.0, x),
        };

        Self {
            r: ((r1 + m) * 255.0).round().clamp(0.0, 255.0) as u8,
            g: ((g1 + m) * 255.0).round().clamp(0.0, 255.0) as u8,
            b: ((b1 + m) * 255.0).round().clamp(0.0, 255.0) as u8,
        }
    }

    fn tone(hue: f32, sat: f32, lightness: f32) -> Self {
        Self::from_hsl(hue, sat, lightness)
    }
}

pub fn generate_theme_tokens(settings: &ReaderSettings) -> ThemeTokens {
    let seed = Rgb::from_hex(&settings.primary_color_hex);
    let hsl = seed.to_hsl();
    let h = hsl.h;
    let s = hsl.s.max(0.45).min(0.88);
    let sec_h = (h + 6.0).rem_euclid(360.0);
    let ter_h = (h + 44.0).rem_euclid(360.0);

    let ui_a = settings.ui_transparency.clamp(0.25, 0.98);
    let reader_a = settings.reader_bg_opacity.clamp(0.10, 1.0);
    let hl_a = settings.playback_highlight_alpha.clamp(0.10, 0.65);

    let white = Rgb { r: 255, g: 255, b: 255 };
    let is_dark = matches!(
        settings.backdrop_mode,
        BackdropMode::FrostedDark | BackdropMode::OledDark | BackdropMode::WallpaperTransparent
    );
    let use_wallpaper = matches!(settings.backdrop_mode, BackdropMode::WallpaperTransparent);

    let compute_menu_tokens = |default_surf: Rgb, default_border_rgb: Rgb| {
        let menu_base = if settings.menu_bg_tint_hex.is_empty() {
            default_surf
        } else {
            Rgb::from_hex(&settings.menu_bg_tint_hex)
        };
        let menu_a = settings.menu_bg_opacity.clamp(0.30, 1.0);
        let menu_strong_a = (menu_a + 0.10).min(0.98);
        let border_a = settings.menu_border_opacity.clamp(0.0, 0.80);
        let menu_lum = menu_base.relative_luminance();
        let menu_is_dark = menu_lum < 0.42;

        let (text_rgb, sec_rgb) = if !settings.menu_text_color_hex.is_empty() {
            let custom = Rgb::from_hex(&settings.menu_text_color_hex);
            (custom, custom)
        } else {
            match settings.menu_text_mode {
                MenuTextMode::Light => (
                    Rgb { r: 0xF2, g: 0xF6, b: 0xFA },
                    Rgb { r: 0xC1, g: 0xD2, b: 0xE3 },
                ),
                MenuTextMode::Dark => (
                    Rgb { r: 0x0E, g: 0x1D, b: 0x2B },
                    Rgb { r: 0x3D, g: 0x53, b: 0x69 },
                ),
                MenuTextMode::Auto => {
                    if menu_is_dark {
                        (
                            Rgb { r: 0xF0, g: 0xF5, b: 0xFA },
                            Rgb { r: 0xBD, g: 0xD0, b: 0xE2 },
                        )
                    } else {
                        (
                            Rgb { r: 0x0E, g: 0x1D, b: 0x2B },
                            Rgb { r: 0x3D, g: 0x53, b: 0x69 },
                        )
                    }
                }
            }
        };

        let border_rgb = if menu_is_dark { white } else { default_border_rgb };
        let sec_hex = if !settings.menu_text_color_hex.is_empty() {
            sec_rgb.to_argb_hex(0.76)
        } else {
            sec_rgb.to_hex_opaque()
        };

        (
            menu_base.to_argb_hex(menu_a),
            menu_base.to_argb_hex(menu_strong_a),
            text_rgb.to_hex_opaque(),
            sec_hex,
            border_rgb.to_argb_hex(border_a),
            menu_is_dark,
        )
    };

    if is_dark {
        let primary = Rgb::tone(h, (s * 0.88).min(0.82), 0.75);
        let on_primary = Rgb::tone(h, s, 0.14);
        // Preserve exact seed (#0B4674) as primary container in dark theme!
        let primary_container = seed;
        let on_primary_container = Rgb::tone(h, 0.72, 0.92);

        let secondary = Rgb::tone(sec_h, 0.34, 0.76);
        let on_secondary = Rgb::tone(sec_h, 0.32, 0.16);
        let secondary_container = Rgb::tone(sec_h, 0.38, 0.25);
        let on_secondary_container = Rgb::tone(sec_h, 0.42, 0.89);

        let tertiary = Rgb::tone(ter_h, 0.44, 0.78);
        let on_tertiary = Rgb::tone(ter_h, 0.45, 0.16);
        let tertiary_container = Rgb::tone(ter_h, 0.42, 0.27);
        let on_tertiary_container = Rgb::tone(ter_h, 0.50, 0.90);

        let (bg_base, reader_base, surf_base, ambient_top, ambient_bottom) =
            match settings.backdrop_mode {
                BackdropMode::OledDark => (
                    Rgb { r: 0x04, g: 0x07, b: 0x0B },
                    Rgb { r: 0x00, g: 0x00, b: 0x00 },
                    Rgb { r: 0x0B, g: 0x13, b: 0x1C },
                    Rgb { r: 0x07, g: 0x16, b: 0x26 }.to_argb_hex(0.95),
                    Rgb { r: 0x00, g: 0x00, b: 0x00 }.to_argb_hex(1.0),
                ),
                BackdropMode::WallpaperTransparent => (
                    Rgb::tone(h, 0.58, 0.08),
                    Rgb::tone(h, 0.55, 0.07),
                    Rgb::tone(h, 0.56, 0.13),
                    seed.to_argb_hex(0.28),
                    Rgb::tone(h, 0.65, 0.05).to_argb_hex(0.40),
                ),
                _ => (
                    Rgb::tone(h, 0.48, 0.08),
                    Rgb::tone(h, 0.44, 0.09),
                    Rgb::tone(h, 0.45, 0.14),
                    seed.to_argb_hex(0.55),
                    Rgb::tone(h, 0.52, 0.05).to_argb_hex(0.96),
                ),
            };

        let (menu_surface, menu_surface_strong, menu_text, menu_secondary_text, menu_border, menu_is_dark) =
            compute_menu_tokens(surf_base, seed);

        let on_surface = Rgb { r: 0xEE, g: 0xF4, b: 0xFA };
        let on_surface_variant = Rgb { r: 0xBD, g: 0xD0, b: 0xE2 };
        let reader_text = Rgb { r: 0xEE, g: 0xF3, b: 0xF8 };
        let glass_surface = surf_base.to_argb_hex(ui_a);
        let glass_surface_strong = surf_base.to_argb_hex((ui_a + 0.16).min(0.96));

        let contrast_ratio_on_primary = primary.contrast_ratio(on_primary);

        ThemeTokens {
            is_dark: true,
            seed_hex: seed.to_hex_opaque(),
            primary: primary.to_hex_opaque(),
            on_primary: on_primary.to_hex_opaque(),
            primary_container: primary_container.to_hex_opaque(),
            on_primary_container: on_primary_container.to_hex_opaque(),
            secondary: secondary.to_hex_opaque(),
            on_secondary: on_secondary.to_hex_opaque(),
            secondary_container: secondary_container.to_hex_opaque(),
            on_secondary_container: on_secondary_container.to_hex_opaque(),
            tertiary: tertiary.to_hex_opaque(),
            on_tertiary: on_tertiary.to_hex_opaque(),
            tertiary_container: tertiary_container.to_hex_opaque(),
            on_tertiary_container: on_tertiary_container.to_hex_opaque(),
            background: bg_base.to_argb_hex(if use_wallpaper { 0.0 } else { 1.0 }),
            on_background: on_surface.to_hex_opaque(),
            surface: surf_base.to_argb_hex(ui_a),
            on_surface: menu_text.clone(),
            surface_variant: Rgb::tone(h, 0.34, 0.20).to_argb_hex(ui_a),
            on_surface_variant: menu_secondary_text.clone(),
            surface_container_lowest: Rgb::tone(h, 0.48, 0.06).to_argb_hex(ui_a),
            surface_container_low: Rgb::tone(h, 0.44, 0.11).to_argb_hex(ui_a),
            surface_container: Rgb::tone(h, 0.42, 0.14).to_argb_hex(ui_a),
            surface_container_high: Rgb::tone(h, 0.40, 0.18).to_argb_hex((ui_a + 0.08).min(0.96)),
            surface_container_highest: Rgb::tone(h, 0.38, 0.22).to_argb_hex((ui_a + 0.14).min(0.98)),
            outline: Rgb::tone(h, 0.28, 0.56).to_hex_opaque(),
            outline_variant: Rgb::tone(h, 0.32, 0.30).to_argb_hex(0.55),
            error: "#FFB4AB".to_string(),
            on_error: "#690005".to_string(),
            reader_background: reader_base.to_argb_hex(reader_a),
            reader_text: reader_text.to_hex_opaque(),
            reader_secondary_text: on_surface_variant.to_hex_opaque(),
            glass_surface,
            glass_surface_strong,
            glass_border: menu_border.clone(),
            playback_highlight_bg: Rgb::tone(h, 0.78, 0.56).to_argb_hex(hl_a),
            playback_highlight_border: primary.to_argb_hex(0.75),
            ambient_top,
            ambient_bottom,
            use_wallpaper_backdrop: use_wallpaper,
            contrast_ratio_on_primary,
            menu_surface,
            menu_surface_strong,
            menu_text,
            menu_secondary_text,
            menu_border,
            menu_corner_radius_dp: settings.menu_corner_radius_dp.clamp(8.0, 32.0),
            menu_compact_mode: settings.menu_compact_mode,
            menu_is_dark,
        }
    } else {
        // Light themes preserve the exact user-specified #0B4674 as primary!
        let primary = seed;
        let on_primary = if seed.contrast_ratio(white) >= 4.5 {
            white
        } else {
            Rgb { r: 0x05, g: 0x16, b: 0x24 }
        };
        let primary_container = Rgb::tone(h, 0.62, 0.89);
        let on_primary_container = Rgb::tone(h, 0.82, 0.16);

        let secondary = Rgb::tone(sec_h, 0.32, 0.38);
        let on_secondary = white;
        let secondary_container = Rgb::tone(sec_h, 0.38, 0.88);
        let on_secondary_container = Rgb::tone(sec_h, 0.42, 0.16);

        let tertiary = Rgb::tone(ter_h, 0.40, 0.38);
        let on_tertiary = white;
        let tertiary_container = Rgb::tone(ter_h, 0.45, 0.89);
        let on_tertiary_container = Rgb::tone(ter_h, 0.48, 0.16);

        let (bg_base, reader_base, surf_base, text_main, text_muted, ambient_top, ambient_bottom) =
            match settings.backdrop_mode {
                BackdropMode::SepiaGlass => (
                    Rgb { r: 0xF5, g: 0xEC, b: 0xDC },
                    Rgb { r: 0xF7, g: 0xEF, b: 0xDF },
                    Rgb { r: 0xFA, g: 0xF3, b: 0xE6 },
                    Rgb { r: 0x2B, g: 0x22, b: 0x19 },
                    Rgb { r: 0x5C, g: 0x4E, b: 0x3E },
                    seed.to_argb_hex(0.16),
                    Rgb { r: 0xF2, g: 0xE5, b: 0xCE }.to_argb_hex(0.95),
                ),
                BackdropMode::CrispPaper => (
                    Rgb { r: 0xF8, g: 0xFA, b: 0xFD },
                    Rgb { r: 0xFC, g: 0xFD, b: 0xFF },
                    Rgb { r: 0xFF, g: 0xFF, b: 0xFF },
                    Rgb { r: 0x11, g: 0x1C, b: 0x26 },
                    Rgb { r: 0x44, g: 0x55, b: 0x66 },
                    seed.to_argb_hex(0.10),
                    Rgb { r: 0xF2, g: 0xF6, b: 0xFB }.to_argb_hex(0.98),
                ),
                _ => (
                    Rgb { r: 0xEC, g: 0xF3, b: 0xFA },
                    Rgb { r: 0xF4, g: 0xF8, b: 0xFC },
                    Rgb { r: 0xFF, g: 0xFF, b: 0xFF },
                    Rgb { r: 0x0E, g: 0x1D, b: 0x2B },
                    Rgb { r: 0x3D, g: 0x53, b: 0x69 },
                    seed.to_argb_hex(0.24),
                    Rgb { r: 0xDC, g: 0xE8, b: 0xF5 }.to_argb_hex(0.92),
                ),
            };

        let (menu_surface, menu_surface_strong, menu_text, menu_secondary_text, menu_border, menu_is_dark) =
            compute_menu_tokens(surf_base, seed);

        let contrast_ratio_on_primary = primary.contrast_ratio(on_primary);

        ThemeTokens {
            is_dark: false,
            seed_hex: seed.to_hex_opaque(),
            primary: primary.to_hex_opaque(),
            on_primary: on_primary.to_hex_opaque(),
            primary_container: primary_container.to_hex_opaque(),
            on_primary_container: on_primary_container.to_hex_opaque(),
            secondary: secondary.to_hex_opaque(),
            on_secondary: on_secondary.to_hex_opaque(),
            secondary_container: secondary_container.to_hex_opaque(),
            on_secondary_container: on_secondary_container.to_hex_opaque(),
            tertiary: tertiary.to_hex_opaque(),
            on_tertiary: on_tertiary.to_hex_opaque(),
            tertiary_container: tertiary_container.to_hex_opaque(),
            on_tertiary_container: on_tertiary_container.to_hex_opaque(),
            background: bg_base.to_hex_opaque(),
            on_background: text_main.to_hex_opaque(),
            surface: surf_base.to_argb_hex(ui_a),
            on_surface: menu_text.clone(),
            surface_variant: Rgb::tone(h, 0.28, 0.90).to_argb_hex(ui_a),
            on_surface_variant: menu_secondary_text.clone(),
            surface_container_lowest: white.to_argb_hex(ui_a),
            surface_container_low: surf_base.to_argb_hex(ui_a),
            surface_container: Rgb::tone(h, 0.28, 0.93).to_argb_hex(ui_a),
            surface_container_high: Rgb::tone(h, 0.28, 0.90).to_argb_hex((ui_a + 0.08).min(0.98)),
            surface_container_highest: Rgb::tone(h, 0.26, 0.87).to_argb_hex((ui_a + 0.14).min(0.98)),
            outline: Rgb::tone(h, 0.22, 0.48).to_hex_opaque(),
            outline_variant: Rgb::tone(h, 0.24, 0.78).to_argb_hex(0.75),
            error: "#BA1A1A".to_string(),
            on_error: "#FFFFFF".to_string(),
            reader_background: reader_base.to_argb_hex(reader_a),
            reader_text: text_main.to_hex_opaque(),
            reader_secondary_text: text_muted.to_hex_opaque(),
            glass_surface: surf_base.to_argb_hex(ui_a),
            glass_surface_strong: surf_base.to_argb_hex((ui_a + 0.14).min(0.97)),
            glass_border: menu_border.clone(),
            playback_highlight_bg: seed.to_argb_hex((hl_a * 0.65).max(0.12)),
            playback_highlight_border: seed.to_argb_hex(0.72),
            ambient_top,
            ambient_bottom,
            use_wallpaper_backdrop: false,
            contrast_ratio_on_primary,
            menu_surface,
            menu_surface_strong,
            menu_text,
            menu_secondary_text,
            menu_border,
            menu_corner_radius_dp: settings.menu_corner_radius_dp.clamp(8.0, 32.0),
            menu_compact_mode: settings.menu_compact_mode,
            menu_is_dark,
        }
    }
}
