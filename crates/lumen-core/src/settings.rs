use serde::{Deserialize, Serialize};

pub const DEFAULT_PRIMARY_COLOR: &str = "#0B4674";

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PageTurnMode {
    VerticalScroll,
    VerticalPaged,
    HorizontalPaged,
}

impl Default for PageTurnMode {
    fn default() -> Self {
        Self::VerticalPaged
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum FontFamily {
    Serif,
    SansSerif,
    Monospace,
    Humanist,
}

impl Default for FontFamily {
    fn default() -> Self {
        Self::Serif
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum TextAlignMode {
    Justify,
    Start,
    Center,
}

impl Default for TextAlignMode {
    fn default() -> Self {
        Self::Justify
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum BackdropMode {
    WallpaperTransparent,
    FrostedDark,
    FrostedLight,
    SepiaGlass,
    OledDark,
    CrispPaper,
}

impl Default for BackdropMode {
    fn default() -> Self {
        Self::FrostedDark
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum MenuTextMode {
    Auto,
    Light,
    Dark,
}

impl Default for MenuTextMode {
    fn default() -> Self {
        Self::Auto
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct ReaderSettings {
    /// Material Design 3 seed primary color (defaults to #0B4674).
    pub primary_color_hex: String,
    /// Alpha factor for floating toolbars, sheets, cards, and mini-player (0.25..=0.98).
    pub ui_transparency: f32,
    /// Alpha factor for the reader background surface (0.10..=1.0). Lower values reveal the wallpaper/backdrop.
    pub reader_bg_opacity: f32,
    /// Visual backdrop theme preset.
    pub backdrop_mode: BackdropMode,
    /// Enables frosted blur effects where Android supports them (API 31+).
    pub enable_blur: bool,
    /// Reading / page-turning method.
    pub page_turn_mode: PageTurnMode,
    /// Line-height multiplier (1.0..=2.6).
    pub line_spacing: f32,
    /// Space between paragraphs in dp (0.0..=36.0).
    pub paragraph_spacing_dp: f32,
    /// Left and right margins in dp (0.0..=56.0).
    pub margin_horizontal_dp: f32,
    /// Top and bottom margins in dp (0.0..=64.0).
    pub margin_vertical_dp: f32,
    /// Base font size in sp (12.0..=36.0).
    pub font_size_sp: f32,
    /// Font family selection.
    pub font_family: FontFamily,
    /// Font weight value (300..=700).
    pub font_weight: u16,
    /// Letter spacing in em (-0.04..=0.25).
    pub letter_spacing_em: f32,
    /// First-line paragraph indentation in dp (0.0..=36.0).
    pub paragraph_indent_dp: f32,
    /// Text alignment.
    pub text_align: TextAlignMode,
    /// Maximum text column width in dp on wide screens/tablets (420.0..=1100.0).
    pub max_content_width_dp: f32,
    /// Enable touch tap zones for turning pages / toggling chrome.
    pub tap_zones_enabled: bool,
    /// Allow hardware volume keys to turn pages.
    pub volume_keys_turn_pages: bool,
    /// Invert tap zones (e.g., for left-handed reading).
    pub invert_tap_zones: bool,
    /// Keep screen awake while reading or playing audio.
    pub keep_screen_on: bool,
    /// Custom screen brightness override (-1.0 uses system brightness; 0.05..=1.0 overrides).
    pub screen_brightness_override: f32,
    /// Show thin progress & page HUD in reader.
    pub show_progress_hud: bool,
    /// Show running chapter header at top.
    pub show_chapter_header: bool,
    /// Playback speed multiplier (0.5..=2.5).
    pub tts_speed: f32,
    /// TTS pitch multiplier (0.6..=1.5).
    pub tts_pitch: f32,
    /// Preferred Android TTS voice name (empty = system default).
    pub tts_voice_name: String,
    /// Automatically continue into the next chapter when playback reaches the end.
    pub playback_auto_advance: bool,
    /// Automatically scroll/turn pages to keep the active playback sentence visible.
    pub playback_auto_scroll: bool,
    /// Highlight opacity for the currently spoken sentence/clip (0.10..=0.60).
    pub playback_highlight_alpha: f32,
    /// Prefer EPUB 3 Media Overlays (embedded SMIL audio) when available.
    pub prefer_media_overlay: bool,
    /// Sleep timer in minutes (0 = off, -1 = end of chapter).
    pub sleep_timer_minutes: i32,
    /// Last applied preset name, for UI display.
    pub active_preset: String,
    /// Opacity for reading toolbars, floating bars, and modal sheets (0.30..=1.0).
    pub menu_bg_opacity: f32,
    /// Optional hex tint overriding reading menu backgrounds (empty = follow theme).
    pub menu_bg_tint_hex: String,
    /// Automatic contrast or forced Light / Dark text inside reading menus.
    pub menu_text_mode: MenuTextMode,
    /// Optional explicit hex override for reading menu text (empty = automatic / mode default).
    pub menu_text_color_hex: String,
    /// Corner radius in dp for floating menus and cards (8.0..=32.0).
    pub menu_corner_radius_dp: f32,
    /// Hairline glass border opacity on menus (0.0..=0.80).
    pub menu_border_opacity: f32,
    /// Compact padding inside reading bars and menus.
    pub menu_compact_mode: bool,
    /// Hide the bottom system gesture navigation bar for true full-screen reading.
    pub hide_navigation_bar: bool,
    /// Last viewed library filter ("all", "favorites", "unclassified", or "cat:<id>").
    pub last_library_filter: String,
}

impl Default for ReaderSettings {
    fn default() -> Self {
        Self {
            primary_color_hex: DEFAULT_PRIMARY_COLOR.to_string(),
            ui_transparency: 0.72,
            reader_bg_opacity: 0.78,
            backdrop_mode: BackdropMode::FrostedDark,
            enable_blur: true,
            page_turn_mode: PageTurnMode::VerticalPaged,
            line_spacing: 1.55,
            paragraph_spacing_dp: 12.0,
            margin_horizontal_dp: 22.0,
            margin_vertical_dp: 20.0,
            font_size_sp: 18.0,
            font_family: FontFamily::Serif,
            font_weight: 400,
            letter_spacing_em: 0.0,
            paragraph_indent_dp: 12.0,
            text_align: TextAlignMode::Justify,
            max_content_width_dp: 760.0,
            tap_zones_enabled: true,
            volume_keys_turn_pages: true,
            invert_tap_zones: false,
            keep_screen_on: true,
            screen_brightness_override: -1.0,
            show_progress_hud: true,
            show_chapter_header: true,
            tts_speed: 1.0,
            tts_pitch: 1.0,
            tts_voice_name: String::new(),
            playback_auto_advance: true,
            playback_auto_scroll: true,
            playback_highlight_alpha: 0.30,
            prefer_media_overlay: true,
            sleep_timer_minutes: 0,
            active_preset: "Frosted Ocean".to_string(),
            menu_bg_opacity: 0.86,
            menu_bg_tint_hex: String::new(),
            menu_text_mode: MenuTextMode::Auto,
            menu_text_color_hex: String::new(),
            menu_corner_radius_dp: 24.0,
            menu_border_opacity: 0.26,
            menu_compact_mode: false,
            hide_navigation_bar: false,
            last_library_filter: "all".to_string(),
        }
    }
}

impl ReaderSettings {
    pub fn clamp(&mut self) {
        if !is_valid_hex_color(&self.primary_color_hex) {
            self.primary_color_hex = DEFAULT_PRIMARY_COLOR.to_string();
        } else {
            self.primary_color_hex = normalize_hex_color(&self.primary_color_hex);
        }
        self.ui_transparency = self.ui_transparency.clamp(0.25, 0.98);
        self.reader_bg_opacity = self.reader_bg_opacity.clamp(0.10, 1.0);
        self.line_spacing = self.line_spacing.clamp(1.0, 2.6);
        self.paragraph_spacing_dp = self.paragraph_spacing_dp.clamp(0.0, 36.0);
        self.margin_horizontal_dp = self.margin_horizontal_dp.clamp(0.0, 56.0);
        self.margin_vertical_dp = self.margin_vertical_dp.clamp(0.0, 64.0);
        self.font_size_sp = self.font_size_sp.clamp(12.0, 36.0);
        self.font_weight = self.font_weight.clamp(300, 700);
        self.letter_spacing_em = self.letter_spacing_em.clamp(-0.04, 0.25);
        self.paragraph_indent_dp = self.paragraph_indent_dp.clamp(0.0, 36.0);
        self.max_content_width_dp = self.max_content_width_dp.clamp(420.0, 1100.0);
        if self.screen_brightness_override >= 0.0 {
            self.screen_brightness_override = self.screen_brightness_override.clamp(0.05, 1.0);
        } else {
            self.screen_brightness_override = -1.0;
        }
        self.tts_speed = self.tts_speed.clamp(0.5, 2.5);
        self.tts_pitch = self.tts_pitch.clamp(0.6, 1.5);
        self.playback_highlight_alpha = self.playback_highlight_alpha.clamp(0.10, 0.65);
        if self.sleep_timer_minutes < -1 {
            self.sleep_timer_minutes = 0;
        } else if self.sleep_timer_minutes > 180 {
            self.sleep_timer_minutes = 180;
        }
        self.menu_bg_opacity = self.menu_bg_opacity.clamp(0.30, 1.0);
        if !self.menu_bg_tint_hex.is_empty() && !is_valid_hex_color(&self.menu_bg_tint_hex) {
            self.menu_bg_tint_hex.clear();
        } else if !self.menu_bg_tint_hex.is_empty() {
            self.menu_bg_tint_hex = normalize_hex_color(&self.menu_bg_tint_hex);
        }
        if !self.menu_text_color_hex.is_empty() && !is_valid_hex_color(&self.menu_text_color_hex) {
            self.menu_text_color_hex.clear();
        } else if !self.menu_text_color_hex.is_empty() {
            self.menu_text_color_hex = normalize_hex_color(&self.menu_text_color_hex);
        }
        self.menu_corner_radius_dp = self.menu_corner_radius_dp.clamp(8.0, 32.0);
        self.menu_border_opacity = self.menu_border_opacity.clamp(0.0, 0.80);
        let trimmed_filter = self.last_library_filter.trim();
        if trimmed_filter.is_empty() {
            self.last_library_filter = "all".to_string();
        } else if trimmed_filter != self.last_library_filter {
            self.last_library_filter = trimmed_filter.to_string();
        }
    }

    pub fn apply_preset(&mut self, preset: &str) -> bool {
        match preset {
            "frosted_ocean" => {
                self.backdrop_mode = BackdropMode::FrostedDark;
                self.ui_transparency = 0.72;
                self.reader_bg_opacity = 0.78;
                self.enable_blur = true;
                self.active_preset = "Frosted Ocean".to_string();
                true
            }
            "wallpaper_glass" => {
                self.backdrop_mode = BackdropMode::WallpaperTransparent;
                self.ui_transparency = 0.56;
                self.reader_bg_opacity = 0.52;
                self.enable_blur = true;
                self.active_preset = "Wallpaper Glass".to_string();
                true
            }
            "daylight_glass" => {
                self.backdrop_mode = BackdropMode::FrostedLight;
                self.ui_transparency = 0.76;
                self.reader_bg_opacity = 0.84;
                self.enable_blur = true;
                self.active_preset = "Daylight Glass".to_string();
                true
            }
            "sepia_glass" => {
                self.backdrop_mode = BackdropMode::SepiaGlass;
                self.ui_transparency = 0.80;
                self.reader_bg_opacity = 0.86;
                self.enable_blur = true;
                self.active_preset = "Sepia Glass".to_string();
                true
            }
            "oled_focus" => {
                self.backdrop_mode = BackdropMode::OledDark;
                self.ui_transparency = 0.82;
                self.reader_bg_opacity = 0.96;
                self.enable_blur = false;
                self.active_preset = "OLED Focus".to_string();
                true
            }
            "crisp_paper" => {
                self.backdrop_mode = BackdropMode::CrispPaper;
                self.ui_transparency = 0.88;
                self.reader_bg_opacity = 0.98;
                self.enable_blur = false;
                self.active_preset = "Crisp Paper".to_string();
                true
            }
            _ => false,
        }
    }
}

pub fn is_valid_hex_color(value: &str) -> bool {
    let trimmed = value.trim().trim_start_matches('#');
    trimmed.len() == 6 && trimmed.chars().all(|c| c.is_ascii_hexdigit())
}

pub fn normalize_hex_color(value: &str) -> String {
    let trimmed = value.trim().trim_start_matches('#');
    format!("#{}", trimmed.to_ascii_uppercase())
}
