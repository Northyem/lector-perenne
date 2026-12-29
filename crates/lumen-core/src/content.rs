use quick_xml::events::{BytesStart, Event};
use quick_xml::Reader;
use serde::{Deserialize, Serialize};

use crate::epub::resolve_zip_path;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "snake_case")]
pub enum BlockKind {
    Heading { level: u8 },
    Paragraph,
    Blockquote,
    ListItem { ordered: bool, index: u32 },
    Preformatted,
    Image { src: String, alt: String },
    Rule,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct TextSpan {
    pub text: String,
    pub bold: bool,
    pub italic: bool,
    pub underline: bool,
    pub code: bool,
    pub superscript: bool,
    pub subscript: bool,
    pub href: Option<String>,
    pub element_id: Option<String>,
}

/// Sentence-level chunk within a block for synchronized TTS / playback highlighting.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct PlaybackSegment {
    pub segment_index: usize,
    pub block_index: usize,
    pub char_start: usize,
    pub char_end: usize,
    pub text: String,
    pub element_ids: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ContentBlock {
    pub index: usize,
    pub element_id: Option<String>,
    pub kind: BlockKind,
    pub spans: Vec<TextSpan>,
    pub plain_text: String,
    pub segments: Vec<PlaybackSegment>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ChapterContent {
    pub chapter_index: usize,
    pub title: String,
    pub path: String,
    pub blocks: Vec<ContentBlock>,
    pub word_count: usize,
    pub estimated_read_minutes: u32,
    pub has_media_overlays: bool,
}

#[derive(Debug, Clone, Default)]
struct StyleState {
    bold: bool,
    italic: bool,
    underline: bool,
    code: bool,
    superscript: bool,
    subscript: bool,
    href: Option<String>,
    element_id: Option<String>,
}

/// Parses an EPUB chapter XHTML document into structured blocks, styled spans,
/// and sentence-level playback segments.
pub fn parse_chapter_xhtml(
    xhtml: &str,
    chapter_path: &str,
    chapter_index: usize,
    chapter_title: &str,
    has_media_overlays: bool,
) -> ChapterContent {
    let mut reader = Reader::from_str(xhtml);
    reader.config_mut().trim_text(false);
    reader.config_mut().check_end_names = false;
    reader.config_mut().expand_empty_elements = true;

    let mut buf = Vec::new();
    let mut blocks: Vec<ContentBlock> = Vec::new();
    let mut skip_depth: usize = 0;
    let mut in_body = false;
    let mut saw_body_tag = false;
    let mut title_from_heading: Option<String> = None;

    let mut active_kind: Option<BlockKind> = None;
    let mut active_id: Option<String> = None;
    let mut active_spans: Vec<TextSpan> = Vec::new();
    let mut style_stack: Vec<StyleState> = vec![StyleState::default()];
    let mut list_stack: Vec<(bool, u32)> = Vec::new(); // (ordered, next_index)

    let flush_block = |blocks: &mut Vec<ContentBlock>,
                           kind: &mut Option<BlockKind>,
                           id: &mut Option<String>,
                           spans: &mut Vec<TextSpan>,
                           title_from_heading: &mut Option<String>| {
        if let Some(k) = kind.take() {
            let preserve_ws = matches!(k, BlockKind::Preformatted);
            let normalized = normalize_spans(spans, preserve_ws);
            let plain_text: String = normalized.iter().map(|s| s.text.as_str()).collect();
            let plain_trimmed = plain_text.trim().to_string();
            if !plain_trimmed.is_empty() {
                if let BlockKind::Heading { level } = k {
                    if level <= 2 && title_from_heading.is_none() {
                        *title_from_heading = Some(plain_trimmed.clone());
                    }
                }
                let block_idx = blocks.len();
                blocks.push(ContentBlock {
                    index: block_idx,
                    element_id: id.take(),
                    kind: k,
                    spans: normalized,
                    plain_text: plain_trimmed,
                    segments: Vec::new(),
                });
            } else {
                *id = None;
            }
            spans.clear();
        }
    };

    loop {
        match reader.read_event_into(&mut buf) {
            Ok(Event::Start(e)) => {
                let tag = local_name_lower(e.name().as_ref());
                if skip_depth > 0 {
                    if is_skippable_tag(&tag) {
                        skip_depth += 1;
                    }
                    buf.clear();
                    continue;
                }
                if is_skippable_tag(&tag) {
                    skip_depth = 1;
                    buf.clear();
                    continue;
                }
                if tag == "body" {
                    in_body = true;
                    saw_body_tag = true;
                    buf.clear();
                    continue;
                }
                if !in_body && saw_body_tag {
                    buf.clear();
                    continue;
                }

                let id_attr = attr_value(&e, b"id");
                match tag.as_str() {
                    "h1" | "h2" | "h3" | "h4" | "h5" | "h6" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        let level = tag.as_bytes()[1].saturating_sub(b'0').clamp(1, 6);
                        active_kind = Some(BlockKind::Heading { level });
                        active_id = id_attr.clone();
                        let mut st = style_stack.last().cloned().unwrap_or_default();
                        st.element_id = id_attr;
                        style_stack.push(st);
                    }
                    "p" | "figcaption" => {
                        if !matches!(active_kind, Some(BlockKind::Blockquote) | Some(BlockKind::ListItem { .. })) {
                            flush_block(
                                &mut blocks,
                                &mut active_kind,
                                &mut active_id,
                                &mut active_spans,
                                &mut title_from_heading,
                            );
                            active_kind = Some(BlockKind::Paragraph);
                            active_id = id_attr.clone();
                        } else if active_id.is_none() {
                            active_id = id_attr.clone();
                        }
                        let mut st = style_stack.last().cloned().unwrap_or_default();
                        if id_attr.is_some() {
                            st.element_id = id_attr;
                        }
                        style_stack.push(st);
                    }
                    "blockquote" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        active_kind = Some(BlockKind::Blockquote);
                        active_id = id_attr.clone();
                        let mut st = style_stack.last().cloned().unwrap_or_default();
                        st.element_id = id_attr;
                        style_stack.push(st);
                    }
                    "ul" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        list_stack.push((false, 1));
                    }
                    "ol" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        let start = attr_value(&e, b"start")
                            .and_then(|s| s.parse::<u32>().ok())
                            .unwrap_or(1);
                        list_stack.push((true, start));
                    }
                    "li" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        let (ordered, idx) = if let Some(top) = list_stack.last_mut() {
                            let cur = top.1;
                            top.1 = top.1.saturating_add(1);
                            (top.0, cur)
                        } else {
                            (false, 1)
                        };
                        active_kind = Some(BlockKind::ListItem { ordered, index: idx });
                        active_id = id_attr.clone();
                        let mut st = style_stack.last().cloned().unwrap_or_default();
                        st.element_id = id_attr;
                        style_stack.push(st);
                    }
                    "pre" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        active_kind = Some(BlockKind::Preformatted);
                        active_id = id_attr.clone();
                        let mut st = style_stack.last().cloned().unwrap_or_default();
                        st.code = true;
                        st.element_id = id_attr;
                        style_stack.push(st);
                    }
                    "div" | "section" | "article" => {
                        if active_kind.is_none() && id_attr.is_some() {
                            active_id = id_attr.clone();
                        }
                        let mut st = style_stack.last().cloned().unwrap_or_default();
                        if id_attr.is_some() {
                            st.element_id = id_attr;
                        }
                        style_stack.push(st);
                    }
                    "img" | "image" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        let raw_src = attr_value(&e, b"src")
                            .or_else(|| attr_value(&e, b"href"));
                        if let Some(src) = raw_src {
                            let resolved = resolve_zip_path(chapter_path, &src);
                            let alt = attr_value(&e, b"alt").unwrap_or_default();
                            blocks.push(ContentBlock {
                                index: blocks.len(),
                                element_id: id_attr,
                                kind: BlockKind::Image { src: resolved, alt },
                                spans: Vec::new(),
                                plain_text: String::new(),
                                segments: Vec::new(),
                            });
                        }
                    }
                    "hr" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        blocks.push(ContentBlock {
                            index: blocks.len(),
                            element_id: id_attr,
                            kind: BlockKind::Rule,
                            spans: Vec::new(),
                            plain_text: String::new(),
                            segments: Vec::new(),
                        });
                    }
                    "br" => {
                        if active_kind.is_some() {
                            let st = style_stack.last().cloned().unwrap_or_default();
                            active_spans.push(TextSpan {
                                text: "\n".to_string(),
                                bold: st.bold,
                                italic: st.italic,
                                underline: st.underline,
                                code: st.code,
                                superscript: st.superscript,
                                subscript: st.subscript,
                                href: st.href,
                                element_id: st.element_id,
                            });
                        }
                    }
                    "b" | "strong" => push_style(&mut style_stack, id_attr, |s| s.bold = true),
                    "i" | "em" | "cite" | "dfn" => {
                        push_style(&mut style_stack, id_attr, |s| s.italic = true)
                    }
                    "u" | "ins" => push_style(&mut style_stack, id_attr, |s| s.underline = true),
                    "code" | "kbd" | "samp" | "tt" => {
                        push_style(&mut style_stack, id_attr, |s| s.code = true)
                    }
                    "sup" => push_style(&mut style_stack, id_attr, |s| s.superscript = true),
                    "sub" => push_style(&mut style_stack, id_attr, |s| s.subscript = true),
                    "a" => {
                        let href = attr_value(&e, b"href");
                        push_style(&mut style_stack, id_attr, |s| s.href = href);
                    }
                    "span" | "small" | "mark" | "q" => {
                        push_style(&mut style_stack, id_attr, |_| {});
                    }
                    _ => {}
                }
            }
            Ok(Event::Text(t)) if skip_depth == 0 && (in_body || !saw_body_tag) => {
                let raw = String::from_utf8_lossy(t.as_ref());
                let decoded = decode_entities(&raw);
                if !decoded.trim().is_empty()
                    || (active_kind.is_some() && !decoded.is_empty())
                {
                    if active_kind.is_none() && !decoded.trim().is_empty() {
                        active_kind = Some(BlockKind::Paragraph);
                    }
                    if active_kind.is_some() {
                        let st = style_stack.last().cloned().unwrap_or_default();
                        active_spans.push(TextSpan {
                            text: decoded,
                            bold: st.bold,
                            italic: st.italic,
                            underline: st.underline,
                            code: st.code,
                            superscript: st.superscript,
                            subscript: st.subscript,
                            href: st.href,
                            element_id: st.element_id,
                        });
                    }
                }
            }
            Ok(Event::CData(c)) if skip_depth == 0 && (in_body || !saw_body_tag) => {
                let txt = String::from_utf8_lossy(c.as_ref()).into_owned();
                if !txt.is_empty() {
                    if active_kind.is_none() && !txt.trim().is_empty() {
                        active_kind = Some(BlockKind::Paragraph);
                    }
                    if active_kind.is_some() {
                        let st = style_stack.last().cloned().unwrap_or_default();
                        active_spans.push(TextSpan {
                            text: txt,
                            bold: st.bold,
                            italic: st.italic,
                            underline: st.underline,
                            code: st.code,
                            superscript: st.superscript,
                            subscript: st.subscript,
                            href: st.href,
                            element_id: st.element_id,
                        });
                    }
                }
            }
            Ok(Event::End(e)) => {
                let tag = local_name_lower(e.name().as_ref());
                if skip_depth > 0 {
                    if is_skippable_tag(&tag) {
                        skip_depth -= 1;
                    }
                    buf.clear();
                    continue;
                }
                match tag.as_str() {
                    "body" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        in_body = false;
                    }
                    "h1" | "h2" | "h3" | "h4" | "h5" | "h6" | "blockquote" | "li" | "pre" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        if style_stack.len() > 1 {
                            style_stack.pop();
                        }
                    }
                    "p" | "figcaption" => {
                        if matches!(active_kind, Some(BlockKind::Paragraph)) {
                            flush_block(
                                &mut blocks,
                                &mut active_kind,
                                &mut active_id,
                                &mut active_spans,
                                &mut title_from_heading,
                            );
                        } else if matches!(active_kind, Some(BlockKind::Blockquote)) {
                            let st = style_stack.last().cloned().unwrap_or_default();
                            active_spans.push(TextSpan {
                                text: "\n".to_string(),
                                bold: st.bold,
                                italic: st.italic,
                                underline: st.underline,
                                code: st.code,
                                superscript: st.superscript,
                                subscript: st.subscript,
                                href: st.href,
                                element_id: st.element_id,
                            });
                        }
                        if style_stack.len() > 1 {
                            style_stack.pop();
                        }
                    }
                    "ul" | "ol" => {
                        flush_block(
                            &mut blocks,
                            &mut active_kind,
                            &mut active_id,
                            &mut active_spans,
                            &mut title_from_heading,
                        );
                        list_stack.pop();
                    }
                    "div" | "section" | "article" => {
                        if matches!(active_kind, Some(BlockKind::Paragraph)) {
                            flush_block(
                                &mut blocks,
                                &mut active_kind,
                                &mut active_id,
                                &mut active_spans,
                                &mut title_from_heading,
                            );
                        }
                        if style_stack.len() > 1 {
                            style_stack.pop();
                        }
                    }
                    "b" | "strong" | "i" | "em" | "cite" | "dfn" | "u" | "ins" | "code"
                    | "kbd" | "samp" | "tt" | "sup" | "sub" | "a" | "span" | "small" | "mark"
                    | "q" => {
                        if style_stack.len() > 1 {
                            style_stack.pop();
                        }
                    }
                    _ => {}
                }
            }
            Ok(Event::Eof) => break,
            Err(_) => {
                // Tolerate mildly malformed HTML in older EPUBs rather than aborting chapter load.
                continue;
            }
            _ => {}
        }
        buf.clear();
    }

    flush_block(
        &mut blocks,
        &mut active_kind,
        &mut active_id,
        &mut active_spans,
        &mut title_from_heading,
    );

    // Build sentence-level playback segments across all text blocks.
    let mut global_seg_idx = 0usize;
    let mut word_count = 0usize;
    for block in &mut blocks {
        if block.plain_text.is_empty() {
            continue;
        }
        word_count += block.plain_text.split_whitespace().count();
        let sentences = split_sentences(&block.plain_text);
        let span_ranges = build_span_id_ranges(&block.spans);
        for (char_start, char_end, text) in sentences {
            let mut ids = Vec::new();
            if let Some(ref bid) = block.element_id {
                ids.push(bid.clone());
            }
            for (s, e, id) in &span_ranges {
                if *s < char_end && *e > char_start && !ids.contains(id) {
                    ids.push(id.clone());
                }
            }
            block.segments.push(PlaybackSegment {
                segment_index: global_seg_idx,
                block_index: block.index,
                char_start,
                char_end,
                text,
                element_ids: ids,
            });
            global_seg_idx += 1;
        }
    }

    let final_title = if chapter_title.starts_with("Chapter ") {
        title_from_heading.unwrap_or_else(|| chapter_title.to_string())
    } else {
        chapter_title.to_string()
    };

    let estimated_read_minutes = ((word_count as f32 / 220.0).ceil() as u32).max(1);

    ChapterContent {
        chapter_index,
        title: final_title,
        path: chapter_path.to_string(),
        blocks,
        word_count,
        estimated_read_minutes,
        has_media_overlays,
    }
}

fn push_style<F: FnOnce(&mut StyleState)>(
    stack: &mut Vec<StyleState>,
    element_id: Option<String>,
    mutate: F,
) {
    let mut st = stack.last().cloned().unwrap_or_default();
    mutate(&mut st);
    if element_id.is_some() {
        st.element_id = element_id;
    }
    stack.push(st);
}

fn normalize_spans(raw: &[TextSpan], preserve_ws: bool) -> Vec<TextSpan> {
    if preserve_ws {
        return raw.to_vec();
    }
    let mut out: Vec<TextSpan> = Vec::new();
    let mut prev_ended_ws = true;

    for span in raw {
        let mut cleaned = String::with_capacity(span.text.len());
        for ch in span.text.chars() {
            if ch == '\n' {
                if !cleaned.ends_with('\n') {
                    cleaned.push('\n');
                }
                prev_ended_ws = true;
            } else if ch.is_whitespace() || ch == '\u{00A0}' {
                if !prev_ended_ws {
                    cleaned.push(' ');
                    prev_ended_ws = true;
                }
            } else {
                cleaned.push(ch);
                prev_ended_ws = false;
            }
        }
        if cleaned.is_empty() {
            continue;
        }
        if let Some(last) = out.last_mut() {
            if last.bold == span.bold
                && last.italic == span.italic
                && last.underline == span.underline
                && last.code == span.code
                && last.superscript == span.superscript
                && last.subscript == span.subscript
                && last.href == span.href
                && last.element_id == span.element_id
            {
                last.text.push_str(&cleaned);
                continue;
            }
        }
        let mut cloned = span.clone();
        cloned.text = cleaned;
        out.push(cloned);
    }

    // Trim trailing spaces on the final span
    while let Some(last) = out.last_mut() {
        let trimmed = last.text.trim_end_matches([' ', '\n']).to_string();
        if trimmed.is_empty() {
            out.pop();
        } else {
            last.text = trimmed;
            break;
        }
    }
    out
}

fn build_span_id_ranges(spans: &[TextSpan]) -> Vec<(usize, usize, String)> {
    let mut ranges = Vec::new();
    let mut offset = 0usize;
    for span in spans {
        let len = span.text.chars().count();
        if let Some(ref id) = span.element_id {
            ranges.push((offset, offset + len, id.clone()));
        }
        offset += len;
    }
    ranges
}

/// Splits text into `(char_start, char_end, sentence_text)` tuples, respecting common abbreviations.
pub fn split_sentences(text: &str) -> Vec<(usize, usize, String)> {
    let chars: Vec<char> = text.chars().collect();
    if chars.is_empty() {
        return Vec::new();
    }

    let mut result = Vec::new();
    let mut start = 0usize;
    let mut i = 0usize;

    while i < chars.len() {
        let c = chars[i];
        let is_terminator = matches!(c, '.' | '!' | '?' | '…');
        if is_terminator {
            let mut end = i + 1;
            // Include closing quotes / brackets immediately following punctuation.
            while end < chars.len() && matches!(chars[end], '"' | '\'' | '”' | '’' | ')' | ']') {
                end += 1;
            }
            let at_end = end >= chars.len();
            let followed_by_space = end < chars.len() && chars[end].is_whitespace();
            let is_abbrev = c == '.' && looks_like_abbreviation(&chars, i);

            if (at_end || followed_by_space) && !is_abbrev {
                let slice: String = chars[start..end].iter().collect();
                let trimmed_left = slice.chars().take_while(|ch| ch.is_whitespace()).count();
                let trimmed_right = slice.chars().rev().take_while(|ch| ch.is_whitespace()).count();
                let seg_text = slice.trim().to_string();
                if !seg_text.is_empty() {
                    let cs = start + trimmed_left;
                    let ce = end.saturating_sub(trimmed_right);
                    result.push((cs, ce, seg_text));
                }
                start = end;
                while start < chars.len() && chars[start].is_whitespace() {
                    start += 1;
                }
                i = start;
                continue;
            }
        }
        i += 1;
    }

    if start < chars.len() {
        let slice: String = chars[start..].iter().collect();
        let trimmed_left = slice.chars().take_while(|ch| ch.is_whitespace()).count();
        let trimmed_right = slice.chars().rev().take_while(|ch| ch.is_whitespace()).count();
        let seg_text = slice.trim().to_string();
        if !seg_text.is_empty() {
            let cs = start + trimmed_left;
            let ce = chars.len().saturating_sub(trimmed_right);
            result.push((cs, ce, seg_text));
        }
    }

    result
}

fn looks_like_abbreviation(chars: &[char], dot_index: usize) -> bool {
    if dot_index == 0 {
        return false;
    }
    // Check decimal number like 3.14
    if dot_index + 1 < chars.len() && chars[dot_index - 1].is_ascii_digit() && chars[dot_index + 1].is_ascii_digit() {
        return true;
    }
    // Extract word immediately before dot
    let mut j = dot_index;
    while j > 0 && (chars[j - 1].is_alphabetic() || chars[j - 1] == '.') {
        j -= 1;
    }
    let word: String = chars[j..dot_index].iter().collect();
    let lower = word.to_ascii_lowercase();
    if lower.len() == 1 && lower.chars().all(|c| c.is_ascii_alphabetic()) {
        return true; // Initial like "J."
    }
    matches!(
        lower.as_str(),
        "mr" | "mrs" | "ms" | "dr" | "prof" | "sr" | "jr" | "st" | "vs" | "etc" | "e.g" | "i.e"
            | "cf" | "fig" | "vol" | "no" | "ch" | "p" | "pp"
    )
}

pub fn decode_entities(input: &str) -> String {
    if !input.contains('&') {
        return input.to_string();
    }
    let mut out = String::with_capacity(input.len());
    let mut chars = input.char_indices().peekable();
    while let Some((idx, ch)) = chars.next() {
        if ch == '&' {
            if let Some(semi_rel) = input[idx + 1..].find(';') {
                if semi_rel <= 12 {
                    let entity = &input[idx + 1..idx + 1 + semi_rel];
                    let decoded = decode_single_entity(entity);
                    if !decoded.is_empty() {
                        out.push_str(&decoded);
                        while let Some(&(next_idx, _)) = chars.peek() {
                            if next_idx <= idx + 1 + semi_rel {
                                chars.next();
                            } else {
                                break;
                            }
                        }
                        continue;
                    }
                }
            }
        }
        out.push(ch);
    }
    out
}

pub fn decode_single_entity(entity: &str) -> String {
    if let Some(hex) = entity.strip_prefix("#x").or_else(|| entity.strip_prefix("#X")) {
        return u32::from_str_radix(hex, 16)
            .ok()
            .and_then(char::from_u32)
            .map(|c| c.to_string())
            .unwrap_or_default();
    }
    if let Some(dec) = entity.strip_prefix('#') {
        return dec
            .parse::<u32>()
            .ok()
            .and_then(char::from_u32)
            .map(|c| c.to_string())
            .unwrap_or_default();
    }
    match entity {
        "amp" => "&",
        "lt" => "<",
        "gt" => ">",
        "quot" => "\"",
        "apos" => "'",
        "nbsp" => " ",
        "mdash" => "—",
        "ndash" => "–",
        "hellip" => "…",
        "lsquo" => "‘",
        "rsquo" => "’",
        "ldquo" => "“",
        "rdquo" => "”",
        "copy" => "©",
        "reg" => "®",
        "trade" => "™",
        "middot" => "·",
        "bull" => "•",
        "deg" => "°",
        "times" => "×",
        "divide" => "÷",
        "laquo" => "«",
        "raquo" => "»",
        "eacute" => "é",
        "aacute" => "á",
        "iacute" => "í",
        "oacute" => "ó",
        "uacute" => "ú",
        "ntilde" => "ñ",
        "Eacute" => "É",
        "Aacute" => "Á",
        "Iacute" => "Í",
        "Oacute" => "Ó",
        "Uacute" => "Ú",
        "Ntilde" => "Ñ",
        _ => "",
    }
    .to_string()
}

fn is_skippable_tag(tag: &str) -> bool {
    matches!(tag, "head" | "script" | "style" | "noscript" | "title")
}

fn local_name_lower(name: &[u8]) -> String {
    let local = match name.iter().position(|&b| b == b':') {
        Some(pos) => &name[pos + 1..],
        None => name,
    };
    String::from_utf8_lossy(local).to_ascii_lowercase()
}

fn attr_value(e: &BytesStart<'_>, target: &[u8]) -> Option<String> {
    for attr in e.attributes().flatten() {
        let local = match attr.key.as_ref().iter().position(|&b| b == b':') {
            Some(pos) => &attr.key.as_ref()[pos + 1..],
            None => attr.key.as_ref(),
        };
        if local.eq_ignore_ascii_case(target) {
            return attr.unescape_value().ok().map(|v| v.into_owned());
        }
    }
    None
}
