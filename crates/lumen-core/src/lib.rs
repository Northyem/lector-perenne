pub mod comic;
pub mod content;
pub mod epub;
pub mod error;
pub mod keiyoushi;
pub mod library;
pub mod pdf;
pub mod playback;
pub mod search;
pub mod settings;
pub mod smil;
pub mod theme;
pub mod web;

use std::fs;
use std::path::{Path, PathBuf};

use serde::Serialize;

pub use comic::{ComicMetadata, inspect_cbr, inspect_cbz, read_cbr_entry, read_cbz_entry};
pub use content::{parse_chapter_xhtml, BlockKind, ChapterContent, ContentBlock, PlaybackSegment, TextSpan};
pub use epub::{BookMetadata, EpubArchive, SpineItem, TocItem};
pub use error::{LumenError, Result};
pub use keiyoushi::{
    decode_keiyoushi_catalog, ContentWarning, KeiyoushiCatalog, KeiyoushiCatalogSummary,
    KeiyoushiContact, KeiyoushiDecodeOutcome, KeiyoushiExtension, KeiyoushiResources,
    KeiyoushiSource,
};
pub use library::{BookCategory, BookFormat, Bookmark, LibraryBook, LibraryStore, ReadingPosition};
pub use playback::{build_playback_plan, ChapterPlaybackPlan, PlaybackCue, PlaybackMode};
pub use search::{search_epub, SearchResult};
pub use settings::{BackdropMode, FontFamily, MenuTextMode, PageTurnMode, ReaderSettings, TextAlignMode};
pub use smil::{parse_smil, parse_smil_clock_ms, MediaOverlayClip};
pub use theme::{generate_theme_tokens, ThemeTokens};
pub use web::{parse_web_repository_payload, rewrite_repo_fetch_url, WebRepoListing};

#[derive(Debug, Clone, Serialize)]
pub struct BookDetails {
    pub book: LibraryBook,
    pub toc: Vec<TocItem>,
    pub spine: Vec<SpineItem>,
}

/// Main stateful façade managing the personal EPUB library, cached open book,
/// reading settings, bookmarks, search, and playback cue plans.
pub struct LumenEngine {
    data_dir: PathBuf,
    books_dir: PathBuf,
    covers_dir: PathBuf,
    library_path: PathBuf,
    settings_path: PathBuf,
    library: LibraryStore,
    settings: ReaderSettings,
    active_book_id: Option<String>,
    active_archive: Option<EpubArchive>,
}

impl LumenEngine {
    pub fn init(data_dir: impl AsRef<Path>) -> Result<Self> {
        let data_dir = data_dir.as_ref().to_path_buf();
        let books_dir = data_dir.join("books");
        let covers_dir = data_dir.join("covers");
        fs::create_dir_all(&books_dir)?;
        fs::create_dir_all(&covers_dir)?;

        let library_path = data_dir.join("library.json");
        let settings_path = data_dir.join("settings.json");

        let library = LibraryStore::load(&library_path);
        let mut settings: ReaderSettings = if settings_path.exists() {
            fs::read_to_string(&settings_path)
                .ok()
                .and_then(|s| serde_json::from_str(&s).ok())
                .unwrap_or_default()
        } else {
            ReaderSettings::default()
        };
        settings.clamp();

        Ok(Self {
            data_dir,
            books_dir,
            covers_dir,
            library_path,
            settings_path,
            library,
            settings,
            active_book_id: None,
            active_archive: None,
        })
    }

    pub fn data_dir(&self) -> &Path {
        &self.data_dir
    }

    /// Imports an EPUB file by copying it into managed app storage and extracting metadata + cover.
    pub fn import_epub_file(&mut self, source_path: impl AsRef<Path>) -> Result<LibraryBook> {
        let source = source_path.as_ref();
        let bytes = fs::read(source)?;
        if bytes.is_empty() {
            return Err(LumenError::InvalidEpub("File is empty".to_string()));
        }
        self.import_epub_bytes(&bytes, source.file_name().and_then(|n| n.to_str()))
    }

    /// Imports raw document bytes (EPUB, PDF, CBZ, or CBR) using magic bytes and filename extension.
    pub fn import_epub_bytes(&mut self, bytes: &[u8], hint_name: Option<&str>) -> Result<LibraryBook> {
        let lower_hint = hint_name.unwrap_or("").to_ascii_lowercase();
        let format = if pdf::is_pdf_bytes(bytes) || lower_hint.ends_with(".pdf") {
            BookFormat::Pdf
        } else if comic::is_rar_archive(bytes) || lower_hint.ends_with(".cbr") {
            BookFormat::Cbr
        } else if lower_hint.ends_with(".cbz") {
            BookFormat::Cbz
        } else if comic::is_zip_archive(bytes) {
            BookFormat::Epub
        } else {
            return Err(LumenError::InvalidEpub(
                "Formato no compatible. Usa archivos EPUB, PDF, CBZ o CBR.".to_string(),
            ));
        };

        let book_id = library::fnv1a_hex(bytes);
        if let Some(existing) = self.library.find(&book_id).cloned() {
            if existing.format == BookFormat::WebGallery
                || Path::new(&existing.epub_file_path).exists()
            {
                if let Some(b) = self.library.find_mut(&book_id) {
                    b.last_opened_epoch = library::now_epoch();
                }
                self.library.sort_recent();
                self.library.save(&self.library_path)?;
                return Ok(self.library.find(&book_id).cloned().unwrap());
            }
        }

        let now = library::now_epoch();
        let book = match format {
            BookFormat::Pdf => {
                if !pdf::is_pdf_bytes(bytes) {
                    return Err(LumenError::InvalidEpub(
                        "El archivo no es un PDF válido".to_string(),
                    ));
                }
                let dest_pdf = self.books_dir.join(format!("{book_id}.pdf"));
                fs::write(&dest_pdf, bytes)?;
                let meta = pdf::extract_pdf_basic_meta(bytes, hint_name);
                LibraryBook {
                    id: book_id,
                    title: meta.title,
                    author: "Documento PDF".to_string(),
                    language: "es".to_string(),
                    publisher: None,
                    description: None,
                    chapter_count: meta.page_count_hint,
                    has_media_overlays: false,
                    epub_file_path: dest_pdf.to_string_lossy().into_owned(),
                    cover_file_path: None,
                    file_size_bytes: bytes.len() as u64,
                    added_at_epoch: now,
                    last_opened_epoch: now,
                    position: ReadingPosition::default(),
                    bookmarks: Vec::new(),
                    is_favorite: false,
                    category_ids: Vec::new(),
                    format: BookFormat::Pdf,
                    source_url: None,
                    page_urls: Vec::new(),
                }
            }
            BookFormat::Cbz | BookFormat::Cbr => {
                let ext = if format == BookFormat::Cbr { "cbr" } else { "cbz" };
                let dest_comic = self.books_dir.join(format!("{book_id}.{ext}"));
                fs::write(&dest_comic, bytes)?;

                let parsed = if format == BookFormat::Cbr {
                    comic::inspect_cbr(&dest_comic)
                } else {
                    comic::inspect_cbz(&dest_comic)
                };
                let (pages, meta) = match parsed {
                    Ok(p) => p,
                    Err(err) => {
                        let _ = fs::remove_file(&dest_comic);
                        return Err(err);
                    }
                };

                let cover_file_path = pages.first().and_then(|first_page| {
                    let cover_bytes = if format == BookFormat::Cbr {
                        comic::read_cbr_entry(&dest_comic, first_page).ok()?
                    } else {
                        comic::read_cbz_entry(&dest_comic, first_page).ok()?
                    };
                    let img_ext = Path::new(first_page)
                        .extension()
                        .and_then(|e| e.to_str())
                        .unwrap_or("jpg");
                    let out_path = self.covers_dir.join(format!("{book_id}.{img_ext}"));
                    fs::write(&out_path, cover_bytes).ok()?;
                    Some(out_path.to_string_lossy().into_owned())
                });

                let fallback_label = if format == BookFormat::Cbr { "Cómic CBR" } else { "Cómic CBZ" };
                LibraryBook {
                    id: book_id,
                    title: meta
                        .title
                        .unwrap_or_else(|| comic::clean_filename_title(hint_name, fallback_label)),
                    author: meta.author.unwrap_or_else(|| fallback_label.to_string()),
                    language: meta.language.unwrap_or_else(|| "es".to_string()),
                    publisher: meta.publisher,
                    description: meta.description,
                    chapter_count: pages.len().max(1),
                    has_media_overlays: false,
                    epub_file_path: dest_comic.to_string_lossy().into_owned(),
                    cover_file_path,
                    file_size_bytes: bytes.len() as u64,
                    added_at_epoch: now,
                    last_opened_epoch: now,
                    position: ReadingPosition::default(),
                    bookmarks: Vec::new(),
                    is_favorite: false,
                    category_ids: Vec::new(),
                    format,
                    source_url: None,
                    page_urls: pages,
                }
            }
            BookFormat::Epub | BookFormat::WebGallery => {
                let dest_epub = self.books_dir.join(format!("{book_id}.epub"));
                fs::write(&dest_epub, bytes)?;

                let mut archive = match EpubArchive::open(&dest_epub) {
                    Ok(a) => a,
                    Err(err) => {
                        // Gracefully treat non-OPF ZIP files containing images as CBZ comics!
                        if let Ok((pages, meta)) = comic::inspect_cbz(&dest_epub) {
                            let dest_cbz = self.books_dir.join(format!("{book_id}.cbz"));
                            let _ = fs::rename(&dest_epub, &dest_cbz);
                            let cover_file_path = pages.first().and_then(|first_page| {
                                let cover_bytes = comic::read_cbz_entry(&dest_cbz, first_page).ok()?;
                                let img_ext = Path::new(first_page)
                                    .extension()
                                    .and_then(|e| e.to_str())
                                    .unwrap_or("jpg");
                                let out_path = self.covers_dir.join(format!("{book_id}.{img_ext}"));
                                fs::write(&out_path, cover_bytes).ok()?;
                                Some(out_path.to_string_lossy().into_owned())
                            });
                            let book = LibraryBook {
                                id: book_id,
                                title: meta
                                    .title
                                    .unwrap_or_else(|| comic::clean_filename_title(hint_name, "Cómic CBZ")),
                                author: meta.author.unwrap_or_else(|| "Cómic CBZ".to_string()),
                                language: meta.language.unwrap_or_else(|| "es".to_string()),
                                publisher: meta.publisher,
                                description: meta.description,
                                chapter_count: pages.len().max(1),
                                has_media_overlays: false,
                                epub_file_path: dest_cbz.to_string_lossy().into_owned(),
                                cover_file_path,
                                file_size_bytes: bytes.len() as u64,
                                added_at_epoch: now,
                                last_opened_epoch: now,
                                position: ReadingPosition::default(),
                                bookmarks: Vec::new(),
                                is_favorite: false,
                                category_ids: Vec::new(),
                                format: BookFormat::Cbz,
                                source_url: None,
                                page_urls: pages,
                            };
                            self.library.upsert(book.clone());
                            self.library.save(&self.library_path)?;
                            return Ok(book);
                        }
                        let _ = fs::remove_file(&dest_epub);
                        return Err(err);
                    }
                };

                let meta = archive.parsed.metadata.clone();
                let cover_file_path = archive.read_cover_bytes().and_then(|(cover_bytes, mime)| {
                    let ext = library::mime_to_extension(&mime);
                    let out_path = self.covers_dir.join(format!("{book_id}.{ext}"));
                    fs::write(&out_path, cover_bytes).ok()?;
                    Some(out_path.to_string_lossy().into_owned())
                });

                LibraryBook {
                    id: book_id,
                    title: meta.title,
                    author: meta.author,
                    language: meta.language,
                    publisher: meta.publisher,
                    description: meta.description,
                    chapter_count: meta.chapter_count,
                    has_media_overlays: meta.has_media_overlays,
                    epub_file_path: dest_epub.to_string_lossy().into_owned(),
                    cover_file_path,
                    file_size_bytes: bytes.len() as u64,
                    added_at_epoch: now,
                    last_opened_epoch: now,
                    position: ReadingPosition::default(),
                    bookmarks: Vec::new(),
                    is_favorite: false,
                    category_ids: Vec::new(),
                    format: BookFormat::Epub,
                    source_url: None,
                    page_urls: Vec::new(),
                }
            }
        };

        self.library.upsert(book.clone());
        self.library.save(&self.library_path)?;
        Ok(book)
    }

    /// Parses a fetched web repository response (HTML gallery, GitHub repo JSON, JSON feed, RSS/OPDS, or direct image)
    /// and saves it as a first-class WebGallery item inside the personal library.
    pub fn import_web_gallery(
        &mut self,
        source_url: &str,
        fetch_url: &str,
        body: &str,
        content_type: &str,
        title_override: Option<&str>,
    ) -> Result<(LibraryBook, WebRepoListing)> {
        let listing = web::parse_web_repository_payload(source_url, fetch_url, body, content_type);
        if listing.image_urls.is_empty() && listing.document_urls.is_empty() {
            return Err(LumenError::InvalidEpub(
                "No se encontraron imágenes ni libros compatibles en ese enlace".to_string(),
            ));
        }
        let book_id = library::fnv1a_hex(listing.source_url.as_bytes());
        let now = library::now_epoch();
        let chosen_title = title_override
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_string)
            .unwrap_or_else(|| listing.title.clone());

        let total_pages = listing.image_urls.len().max(1);
        let description = if listing.document_urls.is_empty() {
            Some(format!(
                "Repositorio web con {} {}",
                listing.image_urls.len(),
                if listing.image_urls.len() == 1 { "imagen" } else { "imágenes" }
            ))
        } else {
            Some(format!(
                "Repositorio web: {} imágenes y {} documentos",
                listing.image_urls.len(),
                listing.document_urls.len()
            ))
        };

        if let Some(existing) = self.library.find_mut(&book_id) {
            existing.title = chosen_title;
            existing.page_urls = listing.image_urls.clone();
            existing.chapter_count = total_pages;
            existing.description = description;
            existing.last_opened_epoch = now;
            let updated = existing.clone();
            self.library.sort_recent();
            self.library.save(&self.library_path)?;
            return Ok((updated, listing));
        }

        let book = LibraryBook {
            id: book_id,
            title: chosen_title,
            author: listing.author.clone(),
            language: "es".to_string(),
            publisher: Some("Repositorio Web".to_string()),
            description,
            chapter_count: total_pages,
            has_media_overlays: false,
            epub_file_path: String::new(),
            cover_file_path: None,
            file_size_bytes: 0,
            added_at_epoch: now,
            last_opened_epoch: now,
            position: ReadingPosition::default(),
            bookmarks: Vec::new(),
            is_favorite: false,
            category_ids: Vec::new(),
            format: BookFormat::WebGallery,
            source_url: Some(listing.source_url.clone()),
            page_urls: listing.image_urls.clone(),
        };

        self.library.upsert(book.clone());
        self.library.save(&self.library_path)?;
        Ok((book, listing))
    }

    pub fn update_book_external_meta(
        &mut self,
        book_id: &str,
        page_count: usize,
        cover_file_path: Option<String>,
    ) -> Result<LibraryBook> {
        let book = self
            .library
            .find_mut(book_id)
            .ok_or_else(|| LumenError::BookNotFound(book_id.to_string()))?;
        if page_count > 0 {
            book.chapter_count = page_count;
        }
        if let Some(cp) = cover_file_path.filter(|s| !s.is_empty()) {
            book.cover_file_path = Some(cp);
        }
        let updated = book.clone();
        self.library.save(&self.library_path)?;
        Ok(updated)
    }

    /// Reads an extracted image page directly from a CBZ or CBR comic archive.
    pub fn read_comic_page_bytes(&self, book_id: &str, page_index: usize) -> Result<Vec<u8>> {
        let book = self
            .library
            .find(book_id)
            .ok_or_else(|| LumenError::BookNotFound(book_id.to_string()))?;
        let entry_name = book
            .page_urls
            .get(page_index)
            .ok_or(LumenError::ChapterOutOfRange(page_index))?;
        let path = Path::new(&book.epub_file_path);
        match book.format {
            BookFormat::Cbz => comic::read_cbz_entry(path, entry_name),
            BookFormat::Cbr => comic::read_cbr_entry(path, entry_name),
            _ => Err(LumenError::InvalidArgument(
                "Este libro no es un cómic CBZ/CBR".to_string(),
            )),
        }
    }

    pub fn list_books(&self) -> Vec<LibraryBook> {
        self.library.books.clone()
    }

    pub fn delete_book(&mut self, book_id: &str) -> Result<()> {
        let removed = self.library.remove(book_id)?;
        if self.active_book_id.as_deref() == Some(book_id) {
            self.active_book_id = None;
            self.active_archive = None;
        }
        if !removed.epub_file_path.is_empty() {
            let _ = fs::remove_file(&removed.epub_file_path);
        }
        if let Some(cover) = removed.cover_file_path {
            let _ = fs::remove_file(cover);
        }
        let web_cache = self.data_dir.join("web_cache").join(book_id);
        let _ = fs::remove_dir_all(web_cache);
        self.library.save(&self.library_path)?;
        Ok(())
    }

    pub fn open_book(&mut self, book_id: &str) -> Result<BookDetails> {
        let book = self
            .library
            .find(book_id)
            .cloned()
            .ok_or_else(|| LumenError::BookNotFound(book_id.to_string()))?;

        let (toc, spine) = if book.format == BookFormat::Epub {
            let archive = EpubArchive::open(Path::new(&book.epub_file_path))?;
            let t = archive.parsed.toc.clone();
            let s = archive.parsed.spine.clone();
            self.active_book_id = Some(book_id.to_string());
            self.active_archive = Some(archive);
            (t, s)
        } else {
            self.active_book_id = None;
            self.active_archive = None;
            let count = book.chapter_count.max(1);
            let t: Vec<TocItem> = (0..count)
                .map(|i| TocItem {
                    title: format!("Página {}", i + 1),
                    href: String::new(),
                    fragment: None,
                    chapter_index: Some(i),
                    level: 0,
                })
                .collect();
            (t, Vec::new())
        };

        if let Some(b) = self.library.find_mut(book_id) {
            b.last_opened_epoch = library::now_epoch();
        }
        self.library.sort_recent();
        self.library.save(&self.library_path)?;

        let updated_book = self.library.find(book_id).cloned().unwrap_or(book);
        Ok(BookDetails {
            book: updated_book,
            toc,
            spine,
        })
    }

    pub fn get_chapter(&mut self, book_id: &str, chapter_index: usize) -> Result<ChapterContent> {
        self.ensure_book_open(book_id)?;
        let archive = self.active_archive.as_mut().unwrap();
        let spine_item = archive
            .parsed
            .spine
            .get(chapter_index)
            .ok_or(LumenError::ChapterOutOfRange(chapter_index))?
            .clone();
        let xhtml = archive.read_text(&spine_item.path)?;
        Ok(parse_chapter_xhtml(
            &xhtml,
            &spine_item.path,
            chapter_index,
            &spine_item.title,
            spine_item.media_overlay_path.is_some(),
        ))
    }

    pub fn get_playback_plan(
        &mut self,
        book_id: &str,
        chapter_index: usize,
        prefer_media_overlay: bool,
    ) -> Result<ChapterPlaybackPlan> {
        self.ensure_book_open(book_id)?;
        let archive = self.active_archive.as_mut().unwrap();
        let spine_item = archive
            .parsed
            .spine
            .get(chapter_index)
            .ok_or(LumenError::ChapterOutOfRange(chapter_index))?
            .clone();
        let xhtml = archive.read_text(&spine_item.path)?;
        let smil_clips = if spine_item.media_overlay_path.is_some() {
            archive.read_chapter_smil(chapter_index).unwrap_or_default()
        } else {
            Vec::new()
        };
        let chapter = parse_chapter_xhtml(
            &xhtml,
            &spine_item.path,
            chapter_index,
            &spine_item.title,
            !smil_clips.is_empty(),
        );
        Ok(build_playback_plan(&chapter, &smil_clips, prefer_media_overlay))
    }

    pub fn read_resource_bytes(&mut self, book_id: &str, resource_path: &str) -> Result<Vec<u8>> {
        self.ensure_book_open(book_id)?;
        let archive = self.active_archive.as_mut().unwrap();
        archive.read_bytes(resource_path)
    }

    pub fn extract_resource_to_cache(
        &mut self,
        book_id: &str,
        resource_path: &str,
    ) -> Result<String> {
        let bytes = self.read_resource_bytes(book_id, resource_path)?;
        let cache_dir = self.data_dir.join("cache").join(book_id);
        fs::create_dir_all(&cache_dir)?;
        let ext = Path::new(resource_path)
            .extension()
            .and_then(|e| e.to_str())
            .unwrap_or("bin");
        let name = format!("{}.{ext}", library::fnv1a_hex(resource_path.as_bytes()));
        let out_path = cache_dir.join(name);
        fs::write(&out_path, bytes)?;
        Ok(out_path.to_string_lossy().into_owned())
    }

    pub fn search_book(
        &mut self,
        book_id: &str,
        query: &str,
        max_results: usize,
    ) -> Result<Vec<SearchResult>> {
        self.ensure_book_open(book_id)?;
        let archive = self.active_archive.as_mut().unwrap();
        Ok(search_epub(archive, query, max_results))
    }

    pub fn update_progress(
        &mut self,
        book_id: &str,
        chapter_index: usize,
        block_index: usize,
        segment_index: usize,
        page_index: usize,
        scroll_fraction: f32,
    ) -> Result<ReadingPosition> {
        let book = self
            .library
            .find_mut(book_id)
            .ok_or_else(|| LumenError::BookNotFound(book_id.to_string()))?;
        let total = book.chapter_count.max(1) as f32;
        let ch_clamped = chapter_index.min(book.chapter_count.saturating_sub(1));
        let frac = scroll_fraction.clamp(0.0, 1.0);
        let overall = ((ch_clamped as f32 + frac) / total).clamp(0.0, 1.0);
        let pos = ReadingPosition {
            chapter_index: ch_clamped,
            block_index,
            segment_index,
            page_index,
            scroll_fraction: frac,
            overall_progress: overall,
            updated_at_epoch: library::now_epoch(),
        };
        book.position = pos.clone();
        book.last_opened_epoch = pos.updated_at_epoch;
        self.library.save(&self.library_path)?;
        Ok(pos)
    }

    pub fn add_bookmark(
        &mut self,
        book_id: &str,
        chapter_index: usize,
        chapter_title: String,
        block_index: usize,
        excerpt: String,
        note: String,
    ) -> Result<Bookmark> {
        let book = self
            .library
            .find_mut(book_id)
            .ok_or_else(|| LumenError::BookNotFound(book_id.to_string()))?;
        let now = library::now_epoch();
        let seed = format!("{book_id}:{chapter_index}:{block_index}:{now}:{}", book.bookmarks.len());
        let bm = Bookmark {
            id: library::fnv1a_hex(seed.as_bytes()),
            chapter_index,
            chapter_title,
            block_index,
            excerpt,
            note,
            created_at_epoch: now,
        };
        book.bookmarks.insert(0, bm.clone());
        self.library.save(&self.library_path)?;
        Ok(bm)
    }

    pub fn delete_bookmark(&mut self, book_id: &str, bookmark_id: &str) -> Result<()> {
        let book = self
            .library
            .find_mut(book_id)
            .ok_or_else(|| LumenError::BookNotFound(book_id.to_string()))?;
        book.bookmarks.retain(|b| b.id != bookmark_id);
        self.library.save(&self.library_path)?;
        Ok(())
    }

    pub fn toggle_favorite(&mut self, book_id: &str) -> Result<bool> {
        let book = self
            .library
            .find_mut(book_id)
            .ok_or_else(|| LumenError::BookNotFound(book_id.to_string()))?;
        book.is_favorite = !book.is_favorite;
        let next = book.is_favorite;
        self.library.save(&self.library_path)?;
        Ok(next)
    }

    pub fn list_categories(&self) -> Vec<BookCategory> {
        self.library.categories.clone()
    }

    pub fn create_category(&mut self, name: String, color_hex: String) -> Result<BookCategory> {
        let trimmed = name.trim();
        if trimmed.is_empty() {
            return Err(LumenError::InvalidArgument(
                "El nombre de la clasificación no puede estar vacío".to_string(),
            ));
        }
        if self
            .library
            .categories
            .iter()
            .any(|c| c.name.eq_ignore_ascii_case(trimmed))
        {
            return Err(LumenError::InvalidArgument(
                "Ya existe una clasificación con ese nombre".to_string(),
            ));
        }
        let color = if settings::is_valid_hex_color(&color_hex) {
            settings::normalize_hex_color(&color_hex)
        } else {
            settings::DEFAULT_PRIMARY_COLOR.to_string()
        };
        let now = library::now_epoch();
        let seed = format!("{trimmed}:{now}:{}", self.library.categories.len());
        let cat = BookCategory {
            id: library::fnv1a_hex(seed.as_bytes()),
            name: trimmed.to_string(),
            color_hex: color,
            created_at_epoch: now,
        };
        self.library.categories.push(cat.clone());
        self.library.save(&self.library_path)?;
        Ok(cat)
    }

    pub fn rename_category(
        &mut self,
        category_id: &str,
        new_name: String,
        new_color_hex: String,
    ) -> Result<BookCategory> {
        let trimmed = new_name.trim();
        if trimmed.is_empty() {
            return Err(LumenError::InvalidArgument(
                "El nombre de la clasificación no puede estar vacío".to_string(),
            ));
        }
        if self
            .library
            .categories
            .iter()
            .any(|c| c.id != category_id && c.name.eq_ignore_ascii_case(trimmed))
        {
            return Err(LumenError::InvalidArgument(
                "Ya existe otra clasificación con ese nombre".to_string(),
            ));
        }
        let color = if settings::is_valid_hex_color(&new_color_hex) {
            settings::normalize_hex_color(&new_color_hex)
        } else {
            settings::DEFAULT_PRIMARY_COLOR.to_string()
        };
        let cat = self
            .library
            .categories
            .iter_mut()
            .find(|c| c.id == category_id)
            .ok_or_else(|| LumenError::InvalidArgument("Clasificación no encontrada".to_string()))?;
        cat.name = trimmed.to_string();
        cat.color_hex = color;
        let updated = cat.clone();
        self.library.save(&self.library_path)?;
        Ok(updated)
    }

    pub fn delete_category(&mut self, category_id: &str) -> Result<()> {
        let before = self.library.categories.len();
        self.library.categories.retain(|c| c.id != category_id);
        if self.library.categories.len() == before {
            return Err(LumenError::InvalidArgument(
                "Clasificación no encontrada".to_string(),
            ));
        }
        for book in &mut self.library.books {
            book.category_ids.retain(|id| id != category_id);
        }
        self.library.save(&self.library_path)?;
        Ok(())
    }

    pub fn set_book_categories(
        &mut self,
        book_id: &str,
        category_ids: Vec<String>,
    ) -> Result<Vec<String>> {
        let valid_ids: std::collections::HashSet<&str> = self
            .library
            .categories
            .iter()
            .map(|c| c.id.as_str())
            .collect();
        let mut deduped = Vec::new();
        for id in category_ids {
            if valid_ids.contains(id.as_str()) && !deduped.contains(&id) {
                deduped.push(id);
            }
        }
        let book = self
            .library
            .find_mut(book_id)
            .ok_or_else(|| LumenError::BookNotFound(book_id.to_string()))?;
        book.category_ids = deduped.clone();
        self.library.save(&self.library_path)?;
        Ok(deduped)
    }

    /// Persists a custom display ordering for categories. Any valid existing category not listed
    /// keeps its relative order at the end.
    pub fn reorder_categories(&mut self, ordered_ids: Vec<String>) -> Result<Vec<BookCategory>> {
        let mut by_id: std::collections::HashMap<String, BookCategory> = self
            .library
            .categories
            .drain(..)
            .map(|c| (c.id.clone(), c))
            .collect();
        let mut reordered = Vec::with_capacity(by_id.len());
        for id in ordered_ids {
            if let Some(cat) = by_id.remove(&id) {
                reordered.push(cat);
            }
        }
        // Preserve any remaining categories that weren't in ordered_ids in deterministic order.
        let mut remaining: Vec<BookCategory> = by_id.into_values().collect();
        remaining.sort_by_key(|c| c.created_at_epoch);
        reordered.extend(remaining);
        self.library.categories = reordered.clone();
        self.library.save(&self.library_path)?;
        Ok(reordered)
    }

    /// Decodes a Keiyoushi/Mihon `index.pb` (raw or gzip) and atomically caches the full catalog.
    /// If decoding fails or returns zero extensions, any previous local cache is preserved intact.
    pub fn import_keiyoushi_catalog(
        &self,
        source_url: &str,
        fetch_url: &str,
        index_bytes: &[u8],
        ext_list_bytes: Option<&[u8]>,
    ) -> Result<KeiyoushiDecodeOutcome> {
        let outcome =
            keiyoushi::decode_keiyoushi_catalog(source_url, fetch_url, index_bytes, ext_list_bytes)?;
        if let KeiyoushiDecodeOutcome::Ready { ref catalog } = outcome {
            let cache_path = self.keiyoushi_cache_path(&catalog.source_url);
            library::atomic_write_json(&cache_path, catalog)?;
        }
        Ok(outcome)
    }

    pub fn list_keiyoushi_catalogs(&self) -> Vec<KeiyoushiCatalogSummary> {
        let dir = self.data_dir.join("keiyoushi_cache");
        let Ok(entries) = fs::read_dir(dir) else {
            return Vec::new();
        };
        let mut summaries = Vec::new();
        for entry in entries.flatten() {
            let path = entry.path();
            if path.extension().and_then(|e| e.to_str()) != Some("json") {
                continue;
            }
            if let Ok(raw) = fs::read_to_string(&path) {
                if let Ok(cat) = serde_json::from_str::<KeiyoushiCatalog>(&raw) {
                    summaries.push(KeiyoushiCatalogSummary::from(&cat));
                }
            }
        }
        summaries.sort_by(|a, b| b.fetched_at_epoch.cmp(&a.fetched_at_epoch));
        summaries
    }

    pub fn load_keiyoushi_catalog(&self, source_url: &str) -> Result<KeiyoushiCatalog> {
        let path = self.keiyoushi_cache_path(source_url.trim());
        let raw = fs::read_to_string(&path).map_err(|_| {
            LumenError::InvalidArgument("No hay caché local guardado para este catálogo".to_string())
        })?;
        serde_json::from_str::<KeiyoushiCatalog>(&raw).map_err(|e| {
            LumenError::InvalidArgument(format!("Caché de catálogo dañado: {e}"))
        })
    }

    pub fn delete_keiyoushi_catalog(&self, source_url: &str) -> Result<()> {
        let path = self.keiyoushi_cache_path(source_url.trim());
        if path.exists() {
            fs::remove_file(&path)?;
        }
        Ok(())
    }

    fn keiyoushi_cache_path(&self, source_url: &str) -> PathBuf {
        let key = library::fnv1a_hex(source_url.trim().as_bytes());
        self.data_dir.join("keiyoushi_cache").join(format!("{key}.json"))
    }

    pub fn get_settings(&self) -> &ReaderSettings {
        &self.settings
    }

    pub fn save_settings(&mut self, mut next: ReaderSettings) -> Result<ReaderSettings> {
        next.clamp();
        library::atomic_write_json(&self.settings_path, &next)?;
        self.settings = next.clone();
        Ok(next)
    }

    pub fn apply_preset(&mut self, preset: &str) -> Result<ReaderSettings> {
        let mut next = self.settings.clone();
        if !next.apply_preset(preset) {
            return Err(LumenError::InvalidArgument(format!("Unknown preset: {preset}")));
        }
        self.save_settings(next)
    }

    pub fn get_theme_tokens(&self) -> ThemeTokens {
        generate_theme_tokens(&self.settings)
    }

    fn ensure_book_open(&mut self, book_id: &str) -> Result<()> {
        if self.active_book_id.as_deref() == Some(book_id) && self.active_archive.is_some() {
            return Ok(());
        }
        let _ = self.open_book(book_id)?;
        Ok(())
    }
}
