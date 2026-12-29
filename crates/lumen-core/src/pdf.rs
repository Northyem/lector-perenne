use crate::comic::clean_filename_title;

/// Checks whether raw bytes begin with `%PDF-`.
pub fn is_pdf_bytes(bytes: &[u8]) -> bool {
    bytes.len() >= 5 && &bytes[0..5] == b"%PDF-"
}

#[derive(Debug, Clone, Default)]
pub struct PdfBasicMeta {
    pub title: String,
    pub page_count_hint: usize,
}

/// Performs a lightweight pure-Rust scan for PDF `/Title (...)` and `/Count N`.
/// Exact page count and page-0 cover rendering are refined on Android via `PdfRenderer`.
pub fn extract_pdf_basic_meta(bytes: &[u8], hint_name: Option<&str>) -> PdfBasicMeta {
    let text = String::from_utf8_lossy(&bytes[..bytes.len().min(256 * 1024)]);
    let title = extract_pdf_string_field(&text, "/Title")
        .filter(|s| !s.is_empty())
        .unwrap_or_else(|| clean_filename_title(hint_name, "Documento PDF"));
    let page_count_hint = extract_pdf_count_hint(&text).max(1);
    PdfBasicMeta {
        title,
        page_count_hint,
    }
}

fn extract_pdf_string_field(haystack: &str, key: &str) -> Option<String> {
    let pos = haystack.find(key)?;
    let rest = haystack[pos + key.len()..].trim_start();
    if let Some(after_paren) = rest.strip_prefix('(') {
        let mut out = String::new();
        let mut escaped = false;
        for ch in after_paren.chars() {
            if escaped {
                out.push(ch);
                escaped = false;
            } else if ch == '\\' {
                escaped = true;
            } else if ch == ')' {
                break;
            } else {
                out.push(ch);
            }
        }
        let trimmed = out.trim().to_string();
        if trimmed.is_empty() || trimmed.starts_with('\u{feff}') {
            None
        } else {
            Some(trimmed)
        }
    } else {
        None
    }
}

fn extract_pdf_count_hint(haystack: &str) -> usize {
    let mut best = 1usize;
    let mut start = 0usize;
    while let Some(rel) = haystack[start..].find("/Count") {
        let after = haystack[start + rel + 6..].trim_start();
        let digits: String = after.chars().take_while(|c| c.is_ascii_digit()).collect();
        if let Ok(n) = digits.parse::<usize>() {
            if n > best && n < 20_000 {
                best = n;
            }
        }
        start += rel + 6;
    }
    best
}
