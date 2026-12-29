use serde::{Deserialize, Serialize};

use crate::comic::natural_cmp;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct WebRepoListing {
    pub title: String,
    pub author: String,
    pub source_url: String,
    pub fetch_url: String,
    pub image_urls: Vec<String>,
    pub document_urls: Vec<String>,
}

/// Rewrites recognized web repository links (such as GitHub repo/tree URLs) into
/// a machine-readable API URL that lists all files inside.
pub fn rewrite_repo_fetch_url(raw_url: &str) -> String {
    let trimmed = raw_url.trim().trim_end_matches('/');
    let without_scheme = trimmed
        .strip_prefix("https://")
        .or_else(|| trimmed.strip_prefix("http://"));

    if let Some(rest) = without_scheme {
        if let Some(gh_path) = rest.strip_prefix("github.com/") {
            let parts: Vec<&str> = gh_path.split('/').filter(|p| !p.is_empty()).collect();
            if parts.len() == 2 {
                return format!("https://api.github.com/repos/{}/{}/contents", parts[0], parts[1]);
            }
            if parts.len() >= 4 && parts[2] == "tree" {
                let branch = parts[3];
                let subpath = if parts.len() > 4 {
                    format!("/{}", parts[4..].join("/"))
                } else {
                    String::new()
                };
                return format!(
                    "https://api.github.com/repos/{}/{}/contents{subpath}?ref={branch}",
                    parts[0], parts[1]
                );
            }
        }
    }

    trimmed.to_string()
}

/// Parses a fetched web repository response (GitHub Contents JSON, generic JSON feed,
/// RSS/Atom/OPDS XML, HTML gallery/autoindex, or direct image URL) into naturally sorted image URLs.
pub fn parse_web_repository_payload(
    source_url: &str,
    fetch_url: &str,
    body: &str,
    content_type: &str,
) -> WebRepoListing {
    let source = source_url.trim();
    let lower_ct = content_type.to_ascii_lowercase();
    let lower_src = source.to_ascii_lowercase();

    // Direct image link
    if lower_ct.starts_with("image/") || has_image_extension(&lower_src) {
        let name = url_filename_stem(source).unwrap_or_else(|| "Imagen web".to_string());
        return WebRepoListing {
            title: name,
            author: url_host(source),
            source_url: source.to_string(),
            fetch_url: fetch_url.to_string(),
            image_urls: vec![source.to_string()],
            document_urls: Vec::new(),
        };
    }

    let trimmed = body.trim();
    let mut images = Vec::new();
    let mut docs = Vec::new();
    let mut title = None;

    if lower_ct.contains("json") || trimmed.starts_with('[') || trimmed.starts_with('{') {
        if let Ok(val) = serde_json::from_str::<serde_json::Value>(trimmed) {
            extract_from_json(&val, source, &mut images, &mut docs, &mut title);
        }
    } else if lower_ct.contains("xml")
        || lower_ct.contains("rss")
        || lower_ct.contains("atom")
        || trimmed.starts_with("<?xml")
        || trimmed.contains("<feed")
        || trimmed.contains("<rss")
    {
        extract_from_xml(trimmed, source, &mut images, &mut docs, &mut title);
    } else {
        extract_from_html(trimmed, source, &mut images, &mut docs, &mut title);
    }

    // Deduplicate while preserving order, then naturally sort if multiple items look numbered.
    dedup_in_place(&mut images);
    dedup_in_place(&mut docs);
    if images.len() > 1 {
        images.sort_by(|a, b| natural_cmp(url_tail(a), url_tail(b)));
    }

    let final_title = title
        .filter(|t| !t.trim().is_empty())
        .or_else(|| url_filename_stem(source))
        .unwrap_or_else(|| format!("Galería · {}", url_host(source)));

    WebRepoListing {
        title: final_title,
        author: url_host(source),
        source_url: source.to_string(),
        fetch_url: fetch_url.to_string(),
        image_urls: images,
        document_urls: docs,
    }
}

fn extract_from_json(
    val: &serde_json::Value,
    base_url: &str,
    images: &mut Vec<String>,
    docs: &mut Vec<String>,
    title: &mut Option<String>,
) {
    match val {
        serde_json::Value::String(s) => {
            classify_url(resolve_url(base_url, s), images, docs);
        }
        serde_json::Value::Array(arr) => {
            for item in arr {
                extract_from_json(item, base_url, images, docs, title);
            }
        }
        serde_json::Value::Object(map) => {
            if title.is_none() {
                if let Some(t) = map.get("title").and_then(|v| v.as_str()) {
                    if !t.trim().is_empty() {
                        *title = Some(t.trim().to_string());
                    }
                }
            }
            // GitHub Contents API objects carry `download_url` + `name`
            if let Some(dl) = map.get("download_url").and_then(|v| v.as_str()) {
                classify_url(dl.to_string(), images, docs);
                return;
            }
            for key in ["url", "src", "image", "href"] {
                if let Some(u) = map.get(key).and_then(|v| v.as_str()) {
                    classify_url(resolve_url(base_url, u), images, docs);
                }
            }
            for key in ["images", "pages", "items", "entries", "files"] {
                if let Some(child) = map.get(key) {
                    extract_from_json(child, base_url, images, docs, title);
                }
            }
        }
        _ => {}
    }
}

fn extract_from_xml(
    xml: &str,
    base_url: &str,
    images: &mut Vec<String>,
    docs: &mut Vec<String>,
    title: &mut Option<String>,
) {
    *title = extract_tag_text(xml, "title");
    for attr in ["url=\"", "href=\"", "url='", "href='"] {
        let quote = if attr.ends_with('"') { '"' } else { '\'' };
        let mut cursor = 0;
        while let Some(rel) = xml[cursor..].find(attr) {
            let start = cursor + rel + attr.len();
            if let Some(end_rel) = xml[start..].find(quote) {
                let raw = xml[start..start + end_rel].trim().replace("&amp;", "&");
                classify_url(resolve_url(base_url, &raw), images, docs);
                cursor = start + end_rel + 1;
            } else {
                break;
            }
        }
    }
}

fn extract_from_html(
    html: &str,
    base_url: &str,
    images: &mut Vec<String>,
    docs: &mut Vec<String>,
    title: &mut Option<String>,
) {
    *title = extract_tag_text(html, "title");
    let lower = html.to_ascii_lowercase();

    for pattern in ["src=\"", "src='", "data-src=\"", "data-src='", "href=\"", "href='"] {
        let quote = if pattern.ends_with('"') { '"' } else { '\'' };
        let mut cursor = 0usize;
        while let Some(rel) = lower[cursor..].find(pattern) {
            let start = cursor + rel + pattern.len();
            if let Some(end_rel) = html[start..].find(quote) {
                let raw = html[start..start + end_rel].trim().replace("&amp;", "&");
                cursor = start + end_rel + 1;
                if raw.is_empty()
                    || raw.starts_with("data:")
                    || raw.starts_with("javascript:")
                    || raw.starts_with('#')
                {
                    continue;
                }
                // Skip obvious tiny UI icon assets when scraping general web pages
                let lower_raw = raw.to_ascii_lowercase();
                if lower_raw.contains("favicon") || lower_raw.ends_with(".svg") {
                    continue;
                }
                let resolved = resolve_url(base_url, &raw);
                classify_url(resolved, images, docs);
            } else {
                break;
            }
        }
    }
}

fn classify_url(url: String, images: &mut Vec<String>, docs: &mut Vec<String>) {
    let lower = url.to_ascii_lowercase();
    if !(lower.starts_with("https://") || lower.starts_with("http://")) {
        return;
    }
    if has_image_extension(&lower) {
        images.push(url);
    } else if has_document_extension(&lower) {
        docs.push(url);
    }
}

pub fn has_image_extension(lower_url: &str) -> bool {
    let path = strip_query_and_fragment(lower_url);
    path.ends_with(".jpg")
        || path.ends_with(".jpeg")
        || path.ends_with(".png")
        || path.ends_with(".webp")
        || path.ends_with(".gif")
        || path.ends_with(".bmp")
        || path.ends_with(".avif")
}

pub fn has_document_extension(lower_url: &str) -> bool {
    let path = strip_query_and_fragment(lower_url);
    path.ends_with(".epub") || path.ends_with(".pdf") || path.ends_with(".cbz") || path.ends_with(".cbr")
}

fn strip_query_and_fragment(url: &str) -> &str {
    url.split('?').next().unwrap_or(url).split('#').next().unwrap_or(url)
}

pub fn resolve_url(base_url: &str, raw_href: &str) -> String {
    let href = raw_href.trim();
    if href.starts_with("https://") || href.starts_with("http://") {
        return href.to_string();
    }
    if href.starts_with("//") {
        let scheme = if base_url.starts_with("http://") {
            "http:"
        } else {
            "https:"
        };
        return format!("{scheme}{href}");
    }

    let (origin, base_path) = split_origin_and_path(base_url);
    if href.starts_with('/') {
        return format!("{origin}{href}");
    }

    let dir = match base_path.rfind('/') {
        Some(idx) => &base_path[..=idx],
        None => "/",
    };
    let joined = format!("{dir}{href}");
    let normalized = normalize_url_path(&joined);
    format!("{origin}{normalized}")
}

fn split_origin_and_path(url: &str) -> (&str, &str) {
    let scheme_end = url.find("://").map(|i| i + 3).unwrap_or(0);
    match url[scheme_end..].find('/') {
        Some(rel) => (&url[..scheme_end + rel], &url[scheme_end + rel..]),
        None => (url, "/"),
    }
}

fn normalize_url_path(path: &str) -> String {
    let (p, suffix) = match path.find(['?', '#']) {
        Some(idx) => (&path[..idx], &path[idx..]),
        None => (path, ""),
    };
    let mut parts = Vec::new();
    for seg in p.split('/') {
        match seg {
            "" | "." => {}
            ".." => {
                parts.pop();
            }
            other => parts.push(other),
        }
    }
    format!("/{}{suffix}", parts.join("/"))
}

fn extract_tag_text(markup: &str, tag: &str) -> Option<String> {
    let lower = markup.to_ascii_lowercase();
    let open = format!("<{tag}");
    let close = format!("</{tag}>");
    let pos = lower.find(&open)?;
    let gt = lower[pos..].find('>')?;
    let start = pos + gt + 1;
    let end_rel = lower[start..].find(&close)?;
    let text = markup[start..start + end_rel]
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&#39;", "'")
        .replace("&quot;", "\"");
    let collapsed = text.split_whitespace().collect::<Vec<_>>().join(" ");
    if collapsed.is_empty() {
        None
    } else {
        Some(collapsed)
    }
}

fn url_host(url: &str) -> String {
    let scheme_end = url.find("://").map(|i| i + 3).unwrap_or(0);
    let rest = &url[scheme_end..];
    rest.split('/').next().unwrap_or("web").to_string()
}

fn url_tail(url: &str) -> &str {
    strip_query_and_fragment(url).rsplit('/').next().unwrap_or(url)
}

fn url_filename_stem(url: &str) -> Option<String> {
    let tail = url_tail(url).trim();
    if tail.is_empty() {
        return None;
    }
    let decoded = crate::epub::percent_decode(tail);
    let stem = match decoded.rfind('.') {
        Some(idx) if idx > 0 => &decoded[..idx],
        _ => &decoded,
    };
    let clean = stem.replace(['_', '-'], " ");
    let collapsed = clean.split_whitespace().collect::<Vec<_>>().join(" ");
    if collapsed.is_empty() {
        None
    } else {
        Some(collapsed)
    }
}

fn dedup_in_place(items: &mut Vec<String>) {
    let mut seen = std::collections::HashSet::new();
    items.retain(|item| seen.insert(item.clone()));
}
