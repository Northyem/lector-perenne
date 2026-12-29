use std::collections::HashMap;
use std::fs::File;
use std::io::{BufReader, Read};
use std::path::Path;

use quick_xml::events::{BytesStart, Event};
use quick_xml::Reader;
use serde::{Deserialize, Serialize};
use zip::ZipArchive;

use crate::error::{LumenError, Result};
use crate::smil::{parse_smil, MediaOverlayClip};

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct BookMetadata {
    pub title: String,
    pub author: String,
    pub language: String,
    pub publisher: Option<String>,
    pub description: Option<String>,
    pub identifier: Option<String>,
    pub published_date: Option<String>,
    pub cover_path: Option<String>,
    pub cover_media_type: Option<String>,
    pub chapter_count: usize,
    pub has_media_overlays: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct TocItem {
    pub title: String,
    pub href: String,
    pub fragment: Option<String>,
    pub chapter_index: Option<usize>,
    pub level: u8,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SpineItem {
    pub index: usize,
    pub id: String,
    pub path: String,
    pub media_type: String,
    pub title: String,
    pub linear: bool,
    pub media_overlay_path: Option<String>,
}

#[derive(Debug, Clone)]
pub struct ManifestItem {
    pub id: String,
    pub path: String,
    pub media_type: String,
    pub properties: String,
    pub media_overlay_id: Option<String>,
}

#[derive(Debug, Clone)]
pub struct ParsedEpub {
    pub metadata: BookMetadata,
    pub opf_path: String,
    pub manifest: HashMap<String, ManifestItem>,
    pub spine: Vec<SpineItem>,
    pub toc: Vec<TocItem>,
    pub path_to_spine: HashMap<String, usize>,
}

pub struct EpubArchive {
    archive: ZipArchive<BufReader<File>>,
    entry_map: HashMap<String, String>,
    pub parsed: ParsedEpub,
}

impl EpubArchive {
    pub fn open(path: &Path) -> Result<Self> {
        let file = File::open(path)?;
        let mut archive = ZipArchive::new(BufReader::new(file))?;
        let mut entry_map = HashMap::new();
        for i in 0..archive.len() {
            if let Ok(entry) = archive.by_index(i) {
                let raw = entry.name().to_string();
                let norm = normalize_zip_key(&raw);
                entry_map.insert(norm, raw);
            }
        }

        let container_xml = read_entry_text(&mut archive, &entry_map, "META-INF/container.xml")?;
        let opf_path = parse_container_opf_path(&container_xml)?;
        let opf_xml = read_entry_text(&mut archive, &entry_map, &opf_path)?;

        let (mut metadata, manifest, raw_spine, ncx_id) = parse_opf(&opf_xml, &opf_path)?;

        // Resolve TOC from EPUB 3 nav document first, falling back to EPUB 2 NCX.
        let mut toc = Vec::new();
        if let Some(nav_item) = manifest
            .values()
            .find(|m| m.properties.split_whitespace().any(|p| p == "nav"))
        {
            if let Ok(nav_xml) = read_entry_text(&mut archive, &entry_map, &nav_item.path) {
                toc = parse_epub3_nav(&nav_xml, &nav_item.path);
            }
        }
        if toc.is_empty() {
            let ncx_item = ncx_id
                .as_deref()
                .and_then(|id| manifest.get(id))
                .or_else(|| {
                    manifest
                        .values()
                        .find(|m| m.media_type.eq_ignore_ascii_case("application/x-dtbncx+xml"))
                });
            if let Some(ncx) = ncx_item {
                if let Ok(ncx_xml) = read_entry_text(&mut archive, &entry_map, &ncx.path) {
                    toc = parse_ncx(&ncx_xml, &ncx.path);
                }
            }
        }

        let mut path_to_spine = HashMap::new();
        for (idx, item) in raw_spine.iter().enumerate() {
            path_to_spine.insert(normalize_zip_key(&item.path), idx);
        }

        let mut title_by_spine: HashMap<usize, String> = HashMap::new();
        for t in &mut toc {
            let key = normalize_zip_key(&t.href);
            if let Some(&idx) = path_to_spine.get(&key) {
                t.chapter_index = Some(idx);
                title_by_spine.entry(idx).or_insert_with(|| t.title.clone());
            }
        }

        let mut spine = raw_spine;
        let mut has_media_overlays = false;
        for item in &mut spine {
            if let Some(title) = title_by_spine.get(&item.index) {
                item.title = title.clone();
            } else {
                item.title = format!("Chapter {}", item.index + 1);
            }
            if item.media_overlay_path.is_some() {
                has_media_overlays = true;
            }
        }

        // If TOC is empty, synthesize TOC entries directly from spine.
        if toc.is_empty() {
            for item in &spine {
                toc.push(TocItem {
                    title: item.title.clone(),
                    href: item.path.clone(),
                    fragment: None,
                    chapter_index: Some(item.index),
                    level: 0,
                });
            }
        }

        metadata.chapter_count = spine.len();
        metadata.has_media_overlays = has_media_overlays;

        Ok(Self {
            archive,
            entry_map,
            parsed: ParsedEpub {
                metadata,
                opf_path,
                manifest,
                spine,
                toc,
                path_to_spine,
            },
        })
    }

    pub fn read_text(&mut self, path: &str) -> Result<String> {
        read_entry_text(&mut self.archive, &self.entry_map, path)
    }

    pub fn read_bytes(&mut self, path: &str) -> Result<Vec<u8>> {
        read_entry_bytes(&mut self.archive, &self.entry_map, path)
    }

    pub fn read_chapter_html(&mut self, chapter_index: usize) -> Result<String> {
        let path = self
            .parsed
            .spine
            .get(chapter_index)
            .ok_or(LumenError::ChapterOutOfRange(chapter_index))?
            .path
            .clone();
        self.read_text(&path)
    }

    pub fn read_chapter_smil(&mut self, chapter_index: usize) -> Result<Vec<MediaOverlayClip>> {
        let smil_path = match self
            .parsed
            .spine
            .get(chapter_index)
            .ok_or(LumenError::ChapterOutOfRange(chapter_index))?
            .media_overlay_path
            .clone()
        {
            Some(p) => p,
            None => return Ok(Vec::new()),
        };
        let xml = self.read_text(&smil_path)?;
        parse_smil(&xml, &smil_path)
    }

    pub fn read_cover_bytes(&mut self) -> Option<(Vec<u8>, String)> {
        let cover_path = self.parsed.metadata.cover_path.clone()?;
        let media_type = self
            .parsed
            .metadata
            .cover_media_type
            .clone()
            .unwrap_or_else(|| guess_mime_type(&cover_path).to_string());
        let bytes = self.read_bytes(&cover_path).ok()?;
        Some((bytes, media_type))
    }

    pub fn has_resource(&self, path: &str) -> bool {
        self.entry_map.contains_key(&normalize_zip_key(path))
    }
}

fn read_entry_bytes(
    archive: &mut ZipArchive<BufReader<File>>,
    entry_map: &HashMap<String, String>,
    path: &str,
) -> Result<Vec<u8>> {
    let key = normalize_zip_key(path);
    let actual_name = entry_map
        .get(&key)
        .ok_or_else(|| LumenError::ResourceNotFound(path.to_string()))?;
    let mut entry = archive.by_name(actual_name)?;
    let mut buf = Vec::with_capacity(entry.size().min(16 * 1024 * 1024) as usize);
    entry.read_to_end(&mut buf)?;
    Ok(buf)
}

fn read_entry_text(
    archive: &mut ZipArchive<BufReader<File>>,
    entry_map: &HashMap<String, String>,
    path: &str,
) -> Result<String> {
    let bytes = read_entry_bytes(archive, entry_map, path)?;
    Ok(String::from_utf8_lossy(&bytes).into_owned())
}

fn parse_container_opf_path(xml: &str) -> Result<String> {
    let mut reader = Reader::from_str(xml);
    reader.config_mut().trim_text(true);
    let mut buf = Vec::new();
    loop {
        match reader.read_event_into(&mut buf) {
            Ok(Event::Empty(e)) | Ok(Event::Start(e)) => {
                if local_name(e.name().as_ref()) == b"rootfile" {
                    if let Some(full_path) = attr_value(&e, b"full-path") {
                        return Ok(normalize_path_segments(&percent_decode(&full_path)));
                    }
                }
            }
            Ok(Event::Eof) => break,
            Err(err) => return Err(LumenError::Xml(format!("container.xml error: {err}"))),
            _ => {}
        }
        buf.clear();
    }
    Err(LumenError::InvalidEpub(
        "Missing rootfile full-path in META-INF/container.xml".to_string(),
    ))
}

type OpfParseResult = (
    BookMetadata,
    HashMap<String, ManifestItem>,
    Vec<SpineItem>,
    Option<String>,
);

fn parse_opf(xml: &str, opf_path: &str) -> Result<OpfParseResult> {
    let mut reader = Reader::from_str(xml);
    reader.config_mut().trim_text(true);

    let mut buf = Vec::new();
    let mut section = OpfSection::None;
    let mut current_meta_tag: Option<String> = None;
    let mut current_text = String::new();

    let mut title = String::new();
    let mut authors: Vec<String> = Vec::new();
    let mut language = String::new();
    let mut publisher: Option<String> = None;
    let mut description: Option<String> = None;
    let mut identifier: Option<String> = None;
    let mut published_date: Option<String> = None;
    let mut cover_meta_id: Option<String> = None;

    let mut manifest: HashMap<String, ManifestItem> = HashMap::new();
    let mut spine_refs: Vec<(String, bool)> = Vec::new();
    let mut ncx_id: Option<String> = None;

    loop {
        match reader.read_event_into(&mut buf) {
            Ok(Event::Start(e)) => {
                let qname = e.name();
                let name = local_name(qname.as_ref());
                match name {
                    b"metadata" => section = OpfSection::Metadata,
                    b"manifest" => section = OpfSection::Manifest,
                    b"spine" => {
                        section = OpfSection::Spine;
                        ncx_id = attr_value(&e, b"toc");
                    }
                    b"item" if section == OpfSection::Manifest => {
                        insert_manifest_item(&mut manifest, opf_path, &e);
                    }
                    b"itemref" if section == OpfSection::Spine => {
                        if let Some(idref) = attr_value(&e, b"idref") {
                            let linear = attr_value(&e, b"linear")
                                .map(|v| !v.eq_ignore_ascii_case("no"))
                                .unwrap_or(true);
                            spine_refs.push((idref, linear));
                        }
                    }
                    _ if section == OpfSection::Metadata => {
                        let tag = String::from_utf8_lossy(name).to_ascii_lowercase();
                        if tag == "meta" {
                            if attr_value(&e, b"name").as_deref() == Some("cover") {
                                cover_meta_id = attr_value(&e, b"content");
                            }
                        } else {
                            current_meta_tag = Some(tag);
                            current_text.clear();
                        }
                    }
                    _ => {}
                }
            }
            Ok(Event::Empty(e)) => {
                let qname = e.name();
                let name = local_name(qname.as_ref());
                match name {
                    b"item" if section == OpfSection::Manifest => {
                        insert_manifest_item(&mut manifest, opf_path, &e);
                    }
                    b"itemref" if section == OpfSection::Spine => {
                        if let Some(idref) = attr_value(&e, b"idref") {
                            let linear = attr_value(&e, b"linear")
                                .map(|v| !v.eq_ignore_ascii_case("no"))
                                .unwrap_or(true);
                            spine_refs.push((idref, linear));
                        }
                    }
                    b"meta" if section == OpfSection::Metadata => {
                        if attr_value(&e, b"name")
                            .map(|n| n.eq_ignore_ascii_case("cover"))
                            .unwrap_or(false)
                        {
                            cover_meta_id = attr_value(&e, b"content");
                        }
                    }
                    _ => {}
                }
            }
            Ok(Event::Text(t)) if section == OpfSection::Metadata && current_meta_tag.is_some() => {
                if let Ok(decoded) = t.unescape() {
                    current_text.push_str(&decoded);
                }
            }
            Ok(Event::CData(c)) if section == OpfSection::Metadata && current_meta_tag.is_some() => {
                current_text.push_str(&String::from_utf8_lossy(c.as_ref()));
            }
            Ok(Event::End(e)) => {
                let qname = e.name();
                let name = local_name(qname.as_ref());
                match name {
                    b"metadata" | b"manifest" | b"spine" => {
                        section = OpfSection::None;
                        current_meta_tag = None;
                    }
                    _ if section == OpfSection::Metadata => {
                        if let Some(tag) = current_meta_tag.take() {
                            let val = current_text.trim().to_string();
                            if !val.is_empty() {
                                match tag.as_str() {
                                    "title" if title.is_empty() => title = val,
                                    "creator" => authors.push(val),
                                    "language" if language.is_empty() => language = val,
                                    "publisher" if publisher.is_none() => publisher = Some(val),
                                    "description" if description.is_none() => description = Some(val),
                                    "identifier" if identifier.is_none() => identifier = Some(val),
                                    "date" if published_date.is_none() => published_date = Some(val),
                                    _ => {}
                                }
                            }
                            current_text.clear();
                        }
                    }
                    _ => {}
                }
            }
            Ok(Event::Eof) => break,
            Err(err) => return Err(LumenError::Xml(format!("OPF parse error: {err}"))),
            _ => {}
        }
        buf.clear();
    }

    // Cover resolution: EPUB 3 properties="cover-image" first, then EPUB 2 <meta name="cover">
    let cover_item = manifest
        .values()
        .find(|m| m.properties.split_whitespace().any(|p| p == "cover-image"))
        .or_else(|| cover_meta_id.as_deref().and_then(|id| manifest.get(id)))
        .or_else(|| {
            manifest.values().find(|m| {
                m.id.to_ascii_lowercase().contains("cover")
                    && m.media_type.starts_with("image/")
            })
        });

    let metadata = BookMetadata {
        title: if title.is_empty() {
            "Untitled Book".to_string()
        } else {
            title
        },
        author: if authors.is_empty() {
            "Unknown Author".to_string()
        } else {
            authors.join(", ")
        },
        language: if language.is_empty() {
            "en".to_string()
        } else {
            language
        },
        publisher,
        description,
        identifier,
        published_date,
        cover_path: cover_item.map(|c| c.path.clone()),
        cover_media_type: cover_item.map(|c| c.media_type.clone()),
        chapter_count: 0,
        has_media_overlays: false,
    };

    let mut spine = Vec::new();
    for (idref, linear) in spine_refs {
        if let Some(item) = manifest.get(&idref) {
            let mo_path = item
                .media_overlay_id
                .as_deref()
                .and_then(|id| manifest.get(id))
                .map(|m| m.path.clone());
            spine.push(SpineItem {
                index: spine.len(),
                id: item.id.clone(),
                path: item.path.clone(),
                media_type: item.media_type.clone(),
                title: String::new(),
                linear,
                media_overlay_path: mo_path,
            });
        }
    }

    if spine.is_empty() {
        return Err(LumenError::InvalidEpub("OPF spine has no readable chapters".to_string()));
    }

    Ok((metadata, manifest, spine, ncx_id))
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum OpfSection {
    None,
    Metadata,
    Manifest,
    Spine,
}

fn insert_manifest_item(
    manifest: &mut HashMap<String, ManifestItem>,
    opf_path: &str,
    e: &BytesStart<'_>,
) {
    let Some(id) = attr_value(e, b"id") else {
        return;
    };
    let Some(href) = attr_value(e, b"href") else {
        return;
    };
    let media_type = attr_value(e, b"media-type").unwrap_or_default();
    let properties = attr_value(e, b"properties").unwrap_or_default();
    let media_overlay_id = attr_value(e, b"media-overlay");
    let path = resolve_zip_path(opf_path, &href);

    manifest.insert(
        id.clone(),
        ManifestItem {
            id,
            path,
            media_type,
            properties,
            media_overlay_id,
        },
    );
}

fn parse_epub3_nav(xml: &str, nav_path: &str) -> Vec<TocItem> {
    let mut reader = Reader::from_str(xml);
    reader.config_mut().trim_text(true);

    let mut buf = Vec::new();
    let mut toc = Vec::new();
    let mut in_toc_nav = false;
    let mut nav_depth: usize = 0;
    let mut ol_depth: usize = 0;
    let mut current_href: Option<String> = None;
    let mut current_label = String::new();

    loop {
        match reader.read_event_into(&mut buf) {
            Ok(Event::Start(e)) => {
                let qname = e.name();
                let name = local_name(qname.as_ref());
                if name == b"nav" {
                    let is_toc = e.attributes().flatten().any(|a| {
                        local_name(a.key.as_ref()) == b"type"
                            && a.unescape_value()
                                .map(|v| v.split_whitespace().any(|tok| tok == "toc"))
                                .unwrap_or(false)
                    });
                    if in_toc_nav {
                        nav_depth += 1;
                    } else if is_toc {
                        in_toc_nav = true;
                        nav_depth = 1;
                    }
                } else if in_toc_nav {
                    match name {
                        b"ol" => ol_depth += 1,
                        b"a" => {
                            current_href = attr_value(&e, b"href");
                            current_label.clear();
                        }
                        _ => {}
                    }
                }
            }
            Ok(Event::Text(t)) if in_toc_nav && current_href.is_some() => {
                if let Ok(decoded) = t.unescape() {
                    if !current_label.is_empty() {
                        current_label.push(' ');
                    }
                    current_label.push_str(decoded.trim());
                }
            }
            Ok(Event::End(e)) => {
                let qname = e.name();
                let name = local_name(qname.as_ref());
                if in_toc_nav {
                    match name {
                        b"nav" => {
                            nav_depth = nav_depth.saturating_sub(1);
                            if nav_depth == 0 {
                                in_toc_nav = false;
                            }
                        }
                        b"ol" => ol_depth = ol_depth.saturating_sub(1),
                        b"a" => {
                            if let Some(raw_href) = current_href.take() {
                                let (href, fragment) = split_href_fragment(nav_path, &raw_href);
                                let title = collapse_whitespace(&current_label);
                                if !title.is_empty() {
                                    toc.push(TocItem {
                                        title,
                                        href,
                                        fragment,
                                        chapter_index: None,
                                        level: ol_depth.saturating_sub(1).min(6) as u8,
                                    });
                                }
                                current_label.clear();
                            }
                        }
                        _ => {}
                    }
                }
            }
            Ok(Event::Eof) | Err(_) => break,
            _ => {}
        }
        buf.clear();
    }

    toc
}

fn parse_ncx(xml: &str, ncx_path: &str) -> Vec<TocItem> {
    let mut reader = Reader::from_str(xml);
    reader.config_mut().trim_text(true);

    let mut buf = Vec::new();
    let mut toc = Vec::new();
    let mut nav_depth: u8 = 0;
    let mut in_nav_label = false;
    let mut in_text = false;
    let mut stack: Vec<(String, Option<String>, u8)> = Vec::new();
    let mut label_buf = String::new();

    loop {
        match reader.read_event_into(&mut buf) {
            Ok(Event::Start(e)) => match local_name(e.name().as_ref()) {
                b"navPoint" => {
                    stack.push((String::new(), None, nav_depth));
                    nav_depth = nav_depth.saturating_add(1);
                }
                b"navLabel" => {
                    in_nav_label = true;
                    label_buf.clear();
                }
                b"text" if in_nav_label => in_text = true,
                b"content" => {
                    if let (Some(src), Some(top)) = (attr_value(&e, b"src"), stack.last_mut()) {
                        top.1 = Some(src);
                    }
                }
                _ => {}
            },
            Ok(Event::Empty(e)) => {
                if local_name(e.name().as_ref()) == b"content" {
                    if let (Some(src), Some(top)) = (attr_value(&e, b"src"), stack.last_mut()) {
                        top.1 = Some(src);
                    }
                }
            }
            Ok(Event::Text(t)) if in_text => {
                if let Ok(decoded) = t.unescape() {
                    label_buf.push_str(&decoded);
                }
            }
            Ok(Event::End(e)) => match local_name(e.name().as_ref()) {
                b"text" if in_text => {
                    in_text = false;
                    if let Some(top) = stack.last_mut() {
                        if top.0.is_empty() {
                            top.0 = collapse_whitespace(&label_buf);
                        }
                    }
                }
                b"navLabel" => in_nav_label = false,
                b"navPoint" => {
                    nav_depth = nav_depth.saturating_sub(1);
                    if let Some((title, Some(raw_src), level)) = stack.pop() {
                        let (href, fragment) = split_href_fragment(ncx_path, &raw_src);
                        if !title.is_empty() {
                            toc.push(TocItem {
                                title,
                                href,
                                fragment,
                                chapter_index: None,
                                level: level.min(6),
                            });
                        }
                    }
                }
                _ => {}
            },
            Ok(Event::Eof) | Err(_) => break,
            _ => {}
        }
        buf.clear();
    }

    toc
}

fn split_href_fragment(base_path: &str, raw_href: &str) -> (String, Option<String>) {
    if let Some((p, f)) = raw_href.split_once('#') {
        let resolved = if p.is_empty() {
            normalize_path_segments(base_path)
        } else {
            resolve_zip_path(base_path, p)
        };
        let frag = if f.is_empty() {
            None
        } else {
            Some(percent_decode(f))
        };
        (resolved, frag)
    } else {
        (resolve_zip_path(base_path, raw_href), None)
    }
}

/// Resolves a relative href against a ZIP entry path (e.g. `OEBPS/Text/ch1.xhtml` + `../Images/a.jpg`).
pub fn resolve_zip_path(base_file_path: &str, href: &str) -> String {
    let decoded = percent_decode(href);
    let clean = decoded.split('#').next().unwrap_or("").split('?').next().unwrap_or("");
    if clean.starts_with('/') {
        return normalize_path_segments(clean);
    }
    let dir = match base_file_path.rfind('/') {
        Some(idx) => &base_file_path[..idx],
        None => "",
    };
    let joined = if dir.is_empty() {
        clean.to_string()
    } else {
        format!("{dir}/{clean}")
    };
    normalize_path_segments(&joined)
}

pub fn normalize_path_segments(path: &str) -> String {
    let replaced = path.replace('\\', "/");
    let mut parts: Vec<&str> = Vec::new();
    for seg in replaced.split('/') {
        match seg {
            "" | "." => {}
            ".." => {
                parts.pop();
            }
            other => parts.push(other),
        }
    }
    parts.join("/")
}

pub fn normalize_zip_key(path: &str) -> String {
    normalize_path_segments(&percent_decode(path)).to_ascii_lowercase()
}

pub fn percent_decode(input: &str) -> String {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' && i + 2 < bytes.len() {
            if let (Some(hi), Some(lo)) = (hex_val(bytes[i + 1]), hex_val(bytes[i + 2])) {
                out.push((hi << 4) | lo);
                i += 3;
                continue;
            }
        }
        out.push(bytes[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

fn hex_val(b: u8) -> Option<u8> {
    match b {
        b'0'..=b'9' => Some(b - b'0'),
        b'a'..=b'f' => Some(b - b'a' + 10),
        b'A'..=b'F' => Some(b - b'A' + 10),
        _ => None,
    }
}

pub fn guess_mime_type(path: &str) -> &'static str {
    let lower = path.to_ascii_lowercase();
    if lower.ends_with(".jpg") || lower.ends_with(".jpeg") {
        "image/jpeg"
    } else if lower.ends_with(".png") {
        "image/png"
    } else if lower.ends_with(".webp") {
        "image/webp"
    } else if lower.ends_with(".gif") {
        "image/gif"
    } else if lower.ends_with(".svg") {
        "image/svg+xml"
    } else if lower.ends_with(".mp3") {
        "audio/mpeg"
    } else if lower.ends_with(".m4a") || lower.ends_with(".mp4") {
        "audio/mp4"
    } else if lower.ends_with(".ogg") || lower.ends_with(".oga") {
        "audio/ogg"
    } else if lower.ends_with(".wav") {
        "audio/wav"
    } else if lower.ends_with(".smil") {
        "application/smil+xml"
    } else {
        "application/octet-stream"
    }
}

fn collapse_whitespace(s: &str) -> String {
    s.split_whitespace().collect::<Vec<_>>().join(" ")
}

fn local_name(name: &[u8]) -> &[u8] {
    match name.iter().position(|&b| b == b':') {
        Some(pos) => &name[pos + 1..],
        None => name,
    }
}

fn attr_value(e: &BytesStart<'_>, target: &[u8]) -> Option<String> {
    for attr in e.attributes().flatten() {
        let key = local_name(attr.key.as_ref());
        if key.eq_ignore_ascii_case(target) {
            return attr.unescape_value().ok().map(|v| v.into_owned());
        }
    }
    None
}
