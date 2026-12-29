use std::fs;
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};

use crate::error::{LumenError, Result};

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ReadingPosition {
    pub chapter_index: usize,
    pub block_index: usize,
    pub segment_index: usize,
    pub page_index: usize,
    pub scroll_fraction: f32,
    pub overall_progress: f32,
    pub updated_at_epoch: u64,
}

impl Default for ReadingPosition {
    fn default() -> Self {
        Self {
            chapter_index: 0,
            block_index: 0,
            segment_index: 0,
            page_index: 0,
            scroll_fraction: 0.0,
            overall_progress: 0.0,
            updated_at_epoch: now_epoch(),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Bookmark {
    pub id: String,
    pub chapter_index: usize,
    pub chapter_title: String,
    pub block_index: usize,
    pub excerpt: String,
    pub note: String,
    pub created_at_epoch: u64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct BookCategory {
    pub id: String,
    pub name: String,
    #[serde(default = "default_category_color")]
    pub color_hex: String,
    #[serde(default)]
    pub created_at_epoch: u64,
}

fn default_category_color() -> String {
    "#0B4674".to_string()
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum BookFormat {
    Epub,
    Pdf,
    Cbz,
    Cbr,
    WebGallery,
}

impl Default for BookFormat {
    fn default() -> Self {
        Self::Epub
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LibraryBook {
    pub id: String,
    pub title: String,
    pub author: String,
    pub language: String,
    pub publisher: Option<String>,
    pub description: Option<String>,
    pub chapter_count: usize,
    pub has_media_overlays: bool,
    pub epub_file_path: String,
    pub cover_file_path: Option<String>,
    pub file_size_bytes: u64,
    pub added_at_epoch: u64,
    pub last_opened_epoch: u64,
    pub position: ReadingPosition,
    pub bookmarks: Vec<Bookmark>,
    #[serde(default)]
    pub is_favorite: bool,
    #[serde(default)]
    pub category_ids: Vec<String>,
    #[serde(default)]
    pub format: BookFormat,
    #[serde(default)]
    pub source_url: Option<String>,
    #[serde(default)]
    pub page_urls: Vec<String>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct LibraryStore {
    pub books: Vec<LibraryBook>,
    #[serde(default)]
    pub categories: Vec<BookCategory>,
}

impl LibraryStore {
    pub fn load(path: &Path) -> Self {
        if !path.exists() {
            return Self::default();
        }
        match fs::read_to_string(path) {
            Ok(raw) => serde_json::from_str(&raw).unwrap_or_default(),
            Err(_) => Self::default(),
        }
    }

    pub fn save(&self, path: &Path) -> Result<()> {
        if let Some(parent) = path.parent() {
            fs::create_dir_all(parent)?;
        }
        let json = serde_json::to_string_pretty(self)?;
        let tmp = temp_sibling(path);
        fs::write(&tmp, json)?;
        fs::rename(&tmp, path)?;
        Ok(())
    }

    pub fn find(&self, book_id: &str) -> Option<&LibraryBook> {
        self.books.iter().find(|b| b.id == book_id)
    }

    pub fn find_mut(&mut self, book_id: &str) -> Option<&mut LibraryBook> {
        self.books.iter_mut().find(|b| b.id == book_id)
    }

    pub fn upsert(&mut self, book: LibraryBook) {
        if let Some(existing) = self.books.iter_mut().find(|b| b.id == book.id) {
            existing.last_opened_epoch = now_epoch();
            return;
        }
        self.books.push(book);
        self.sort_recent();
    }

    pub fn remove(&mut self, book_id: &str) -> Result<LibraryBook> {
        let pos = self
            .books
            .iter()
            .position(|b| b.id == book_id)
            .ok_or_else(|| LumenError::BookNotFound(book_id.to_string()))?;
        Ok(self.books.remove(pos))
    }

    pub fn sort_recent(&mut self) {
        self.books.sort_by(|a, b| {
            b.last_opened_epoch
                .cmp(&a.last_opened_epoch)
                .then_with(|| b.added_at_epoch.cmp(&a.added_at_epoch))
        });
    }
}

pub fn atomic_write_json<T: Serialize>(path: &Path, value: &T) -> Result<()> {
    if let Some(parent) = path.parent() {
        fs::create_dir_all(parent)?;
    }
    let json = serde_json::to_string_pretty(value)?;
    let tmp = temp_sibling(path);
    fs::write(&tmp, json)?;
    fs::rename(&tmp, path)?;
    Ok(())
}

fn temp_sibling(path: &Path) -> PathBuf {
    let file_name = path
        .file_name()
        .map(|s| s.to_string_lossy().into_owned())
        .unwrap_or_else(|| "data.json".to_string());
    path.with_file_name(format!(".{file_name}.tmp"))
}

pub fn now_epoch() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0)
}

/// Deterministic 64-bit FNV-1a hex ID for deduplicating imported EPUBs & naming bookmarks.
pub fn fnv1a_hex(data: &[u8]) -> String {
    let mut hash: u64 = 0xcbf29ce484222325;
    for &b in data {
        hash ^= b as u64;
        hash = hash.wrapping_mul(0x100000001b3);
    }
    format!("{hash:016x}")
}

pub fn mime_to_extension(media_type: &str) -> &'static str {
    let lower = media_type.to_ascii_lowercase();
    if lower.contains("png") {
        "png"
    } else if lower.contains("jpeg") || lower.contains("jpg") {
        "jpg"
    } else if lower.contains("webp") {
        "webp"
    } else if lower.contains("gif") {
        "gif"
    } else if lower.contains("svg") {
        "svg"
    } else {
        "img"
    }
}
