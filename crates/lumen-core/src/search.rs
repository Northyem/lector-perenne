use serde::{Deserialize, Serialize};

use crate::content::parse_chapter_xhtml;
use crate::epub::EpubArchive;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SearchResult {
    pub chapter_index: usize,
    pub chapter_title: String,
    pub block_index: usize,
    pub snippet: String,
    pub match_start_in_snippet: usize,
    pub match_end_in_snippet: usize,
}

/// Full-text case-insensitive search across all chapters in the EPUB archive.
pub fn search_epub(epub: &mut EpubArchive, query: &str, max_results: usize) -> Vec<SearchResult> {
    let trimmed = query.trim();
    if trimmed.is_empty() || max_results == 0 {
        return Vec::new();
    }
    let query_lower = trimmed.to_lowercase();
    let query_char_len = query_lower.chars().count();
    let mut results = Vec::new();

    let chapter_count = epub.parsed.spine.len();
    for ch_idx in 0..chapter_count {
        if results.len() >= max_results {
            break;
        }
        let spine_item = epub.parsed.spine[ch_idx].clone();
        let Ok(xhtml) = epub.read_text(&spine_item.path) else {
            continue;
        };
        let parsed = parse_chapter_xhtml(
            &xhtml,
            &spine_item.path,
            ch_idx,
            &spine_item.title,
            spine_item.media_overlay_path.is_some(),
        );

        for block in &parsed.blocks {
            if block.plain_text.is_empty() {
                continue;
            }
            let lower = block.plain_text.to_lowercase();
            if let Some(byte_pos) = lower.find(&query_lower) {
                let char_pos = lower[..byte_pos].chars().count();
                let chars: Vec<char> = block.plain_text.chars().collect();
                let win_start = char_pos.saturating_sub(42);
                let win_end = (char_pos + query_char_len + 58).min(chars.len());
                let mut snippet = String::new();
                if win_start > 0 {
                    snippet.push('…');
                }
                let prefix_len = snippet.chars().count();
                snippet.extend(&chars[win_start..win_end]);
                if win_end < chars.len() {
                    snippet.push('…');
                }
                let match_start = prefix_len + (char_pos - win_start);
                let match_end = match_start + query_char_len;
                results.push(SearchResult {
                    chapter_index: ch_idx,
                    chapter_title: parsed.title.clone(),
                    block_index: block.index,
                    snippet,
                    match_start_in_snippet: match_start,
                    match_end_in_snippet: match_end,
                });
                if results.len() >= max_results {
                    break;
                }
            }
        }
    }

    results
}
