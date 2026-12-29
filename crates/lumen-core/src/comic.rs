use std::cmp::Ordering;
use std::fs::File;
use std::io::{BufReader, Read};
use std::path::Path;

use quick_xml::events::Event;
use quick_xml::Reader;
use serde::{Deserialize, Serialize};
use zip::ZipArchive;

use crate::error::{LumenError, Result};

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct ComicMetadata {
    pub title: Option<String>,
    pub author: Option<String>,
    pub publisher: Option<String>,
    pub description: Option<String>,
    pub language: Option<String>,
}

/// Checks whether the raw bytes start with ZIP magic (`PK`).
pub fn is_zip_archive(bytes: &[u8]) -> bool {
    bytes.len() >= 4 && &bytes[0..2] == b"PK"
}

/// Checks whether the raw bytes start with RAR4/RAR5 magic (`Rar!\x1a\x07`).
pub fn is_rar_archive(bytes: &[u8]) -> bool {
    bytes.len() >= 7 && &bytes[0..6] == b"Rar!\x1a\x07"
}

pub fn is_image_entry_name(name: &str) -> bool {
    let norm = name.replace('\\', "/");
    if norm.ends_with('/') {
        return false;
    }
    let lower = norm.to_ascii_lowercase();
    if lower.contains("__macosx/") {
        return false;
    }
    let base = lower.rsplit('/').next().unwrap_or(&lower);
    if base.starts_with('.') {
        return false;
    }
    lower.ends_with(".jpg")
        || lower.ends_with(".jpeg")
        || lower.ends_with(".png")
        || lower.ends_with(".webp")
        || lower.ends_with(".gif")
        || lower.ends_with(".bmp")
        || lower.ends_with(".avif")
}

/// Natural alphanumeric comparator so `page_2.jpg` sorts before `page_10.jpg`.
pub fn natural_cmp(a: &str, b: &str) -> Ordering {
    let ab = a.to_ascii_lowercase();
    let bb = b.to_ascii_lowercase();
    let mut ai = ab.chars().peekable();
    let mut bi = bb.chars().peekable();

    loop {
        match (ai.peek(), bi.peek()) {
            (None, None) => return Ordering::Equal,
            (None, Some(_)) => return Ordering::Less,
            (Some(_), None) => return Ordering::Greater,
            (Some(&ac), Some(&bc)) if ac.is_ascii_digit() && bc.is_ascii_digit() => {
                let mut anum = String::new();
                while let Some(&c) = ai.peek() {
                    if c.is_ascii_digit() {
                        anum.push(c);
                        ai.next();
                    } else {
                        break;
                    }
                }
                let mut bnum = String::new();
                while let Some(&c) = bi.peek() {
                    if c.is_ascii_digit() {
                        bnum.push(c);
                        bi.next();
                    } else {
                        break;
                    }
                }
                let a_trim = anum.trim_start_matches('0');
                let b_trim = bnum.trim_start_matches('0');
                match a_trim.len().cmp(&b_trim.len()) {
                    Ordering::Equal => match a_trim.cmp(b_trim) {
                        Ordering::Equal => match anum.len().cmp(&bnum.len()) {
                            Ordering::Equal => continue,
                            other => return other,
                        },
                        other => return other,
                    },
                    other => return other,
                }
            }
            (Some(&ac), Some(&bc)) => match ac.cmp(&bc) {
                Ordering::Equal => {
                    ai.next();
                    bi.next();
                }
                other => return other,
            },
        }
    }
}

pub fn clean_filename_title(hint_name: Option<&str>, fallback: &str) -> String {
    let Some(name) = hint_name else {
        return fallback.to_string();
    };
    let stem = Path::new(name)
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or(fallback)
        .trim();
    if stem.is_empty() {
        return fallback.to_string();
    }
    let cleaned = stem.replace('_', " ").replace('.', " ");
    let collapsed = cleaned.split_whitespace().collect::<Vec<_>>().join(" ");
    if collapsed.is_empty() {
        fallback.to_string()
    } else {
        collapsed
    }
}

pub fn parse_comic_info_xml(xml: &str) -> ComicMetadata {
    let mut reader = Reader::from_str(xml);
    reader.config_mut().trim_text(true);
    let mut buf = Vec::new();
    let mut meta = ComicMetadata::default();
    let mut current_tag: Option<String> = None;
    let mut current_text = String::new();
    let mut series: Option<String> = None;

    loop {
        match reader.read_event_into(&mut buf) {
            Ok(Event::Start(e)) => {
                let q = e.name();
                let tag = String::from_utf8_lossy(q.as_ref()).to_ascii_lowercase();
                current_tag = Some(tag);
                current_text.clear();
            }
            Ok(Event::Text(t)) if current_tag.is_some() => {
                if let Ok(decoded) = t.unescape() {
                    current_text.push_str(&decoded);
                }
            }
            Ok(Event::End(_)) => {
                if let Some(tag) = current_tag.take() {
                    let val = current_text.trim().to_string();
                    if !val.is_empty() {
                        match tag.as_str() {
                            "title" if meta.title.is_none() => meta.title = Some(val),
                            "series" if series.is_none() => series = Some(val),
                            "writer" if meta.author.is_none() => meta.author = Some(val),
                            "penciller" if meta.author.is_none() => meta.author = Some(val),
                            "publisher" if meta.publisher.is_none() => meta.publisher = Some(val),
                            "summary" if meta.description.is_none() => meta.description = Some(val),
                            "languageiso" if meta.language.is_none() => meta.language = Some(val),
                            _ => {}
                        }
                    }
                    current_text.clear();
                }
            }
            Ok(Event::Eof) | Err(_) => break,
            _ => {}
        }
        buf.clear();
    }

    if meta.title.is_none() {
        meta.title = series;
    }
    meta
}

/// Lists sorted image page names and optional ComicInfo metadata inside a CBZ (ZIP) archive.
pub fn inspect_cbz(path: &Path) -> Result<(Vec<String>, ComicMetadata)> {
    let file = File::open(path)?;
    let mut zip = ZipArchive::new(BufReader::new(file))?;
    let mut pages = Vec::new();
    let mut comic_info_name: Option<String> = None;

    for i in 0..zip.len() {
        if let Ok(entry) = zip.by_index(i) {
            let name = entry.name().to_string();
            if is_image_entry_name(&name) {
                pages.push(name);
            } else if name
                .replace('\\', "/")
                .to_ascii_lowercase()
                .ends_with("comicinfo.xml")
            {
                comic_info_name = Some(name);
            }
        }
    }

    pages.sort_by(|a, b| natural_cmp(a, b));
    if pages.is_empty() {
        return Err(LumenError::InvalidEpub(
            "El archivo CBZ no contiene imágenes compatibles".to_string(),
        ));
    }

    let meta = if let Some(info_name) = comic_info_name {
        zip.by_name(&info_name)
            .ok()
            .and_then(|mut entry| {
                let mut xml = String::new();
                entry.read_to_string(&mut xml).ok()?;
                Some(parse_comic_info_xml(&xml))
            })
            .unwrap_or_default()
    } else {
        ComicMetadata::default()
    };

    Ok((pages, meta))
}

pub fn read_cbz_entry(path: &Path, entry_name: &str) -> Result<Vec<u8>> {
    let file = File::open(path)?;
    let mut zip = ZipArchive::new(BufReader::new(file))?;
    let mut entry = zip
        .by_name(entry_name)
        .map_err(|_| LumenError::ResourceNotFound(entry_name.to_string()))?;
    let mut buf = Vec::with_capacity(entry.size().min(32 * 1024 * 1024) as usize);
    entry.read_to_end(&mut buf)?;
    Ok(buf)
}

/// Lists sorted image page names and optional ComicInfo metadata inside a CBR (RAR4/RAR5 or ZIP-backed) archive.
pub fn inspect_cbr(path: &Path) -> Result<(Vec<String>, ComicMetadata)> {
    let header = read_magic(path);
    if is_zip_archive(&header) {
        return inspect_cbz(path);
    }
    if !is_rar_archive(&header) {
        return Err(LumenError::InvalidEpub(
            "El archivo CBR no es un archivo RAR ni ZIP válido".to_string(),
        ));
    }

    let archive = unrar::Archive::new(path)
        .open_for_listing()
        .map_err(|e| LumenError::InvalidEpub(format!("No se pudo leer el archivo CBR: {e}")))?;

    let mut pages = Vec::new();
    let mut comic_info_name: Option<String> = None;

    for item in archive {
        let entry = item
            .map_err(|e| LumenError::InvalidEpub(format!("Entrada CBR inválida: {e}")))?;
        if entry.is_file() {
            let name = entry.filename.to_string_lossy().into_owned();
            if is_image_entry_name(&name) {
                pages.push(name);
            } else if name
                .replace('\\', "/")
                .to_ascii_lowercase()
                .ends_with("comicinfo.xml")
            {
                comic_info_name = Some(name);
            }
        }
    }

    pages.sort_by(|a, b| natural_cmp(a, b));
    if pages.is_empty() {
        return Err(LumenError::InvalidEpub(
            "El archivo CBR no contiene imágenes compatibles".to_string(),
        ));
    }

    let meta = if let Some(info_name) = comic_info_name {
        read_cbr_entry(path, &info_name)
            .ok()
            .map(|b| parse_comic_info_xml(&String::from_utf8_lossy(&b)))
            .unwrap_or_default()
    } else {
        ComicMetadata::default()
    };

    Ok((pages, meta))
}

pub fn read_cbr_entry(path: &Path, entry_name: &str) -> Result<Vec<u8>> {
    let header = read_magic(path);
    if is_zip_archive(&header) {
        return read_cbz_entry(path, entry_name);
    }

    let target_norm = entry_name.replace('\\', "/");
    let mut archive = unrar::Archive::new(path)
        .open_for_processing()
        .map_err(|e| LumenError::InvalidEpub(format!("No se pudo abrir el archivo CBR: {e}")))?;

    while let Some(header) = archive
        .read_header()
        .map_err(|e| LumenError::InvalidEpub(format!("Error leyendo cabecera CBR: {e}")))?
    {
        let current_name = header.entry().filename.to_string_lossy().replace('\\', "/");
        if current_name == target_norm {
            let (data, _) = header
                .read()
                .map_err(|e| LumenError::InvalidEpub(format!("Error extrayendo página CBR: {e}")))?;
            return Ok(data);
        }
        archive = header
            .skip()
            .map_err(|e| LumenError::InvalidEpub(format!("Error avanzando archivo CBR: {e}")))?;
    }

    Err(LumenError::ResourceNotFound(entry_name.to_string()))
}

fn read_magic(path: &Path) -> Vec<u8> {
    let mut buf = [0u8; 8];
    let Ok(mut f) = File::open(path) else {
        return Vec::new();
    };
    let n = f.read(&mut buf).unwrap_or(0);
    buf[..n].to_vec()
}
