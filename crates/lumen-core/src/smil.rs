use quick_xml::events::{BytesStart, Event};
use quick_xml::Reader;
use serde::{Deserialize, Serialize};

use crate::error::{LumenError, Result};

/// A single synchronized `<par>` clip in an EPUB 3 Media Overlay (.smil) document.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct MediaOverlayClip {
    pub id: String,
    pub text_path: String,
    pub fragment_id: Option<String>,
    pub audio_path: String,
    pub clip_begin_ms: u64,
    pub clip_end_ms: Option<u64>,
}

/// Parses an EPUB 3 SMIL Media Overlay file into ordered clips, resolving paths relative
/// to `smil_path` inside the EPUB archive.
pub fn parse_smil(smil_xml: &str, smil_path: &str) -> Result<Vec<MediaOverlayClip>> {
    let mut reader = Reader::from_str(smil_xml);
    reader.config_mut().trim_text(true);

    let mut buf = Vec::new();
    let mut clips = Vec::new();

    let mut in_par = false;
    let mut current_id = String::new();
    let mut current_text: Option<(String, Option<String>)> = None;
    let mut current_audio: Option<(String, u64, Option<u64>)> = None;
    let mut seq_index: usize = 0;

    loop {
        match reader.read_event_into(&mut buf) {
            Ok(Event::Start(e)) => {
                let qname = e.name();
                let local = local_name(qname.as_ref());
                match local {
                    b"par" => {
                        in_par = true;
                        current_id = attr_value(&e, b"id")
                            .unwrap_or_else(|| format!("par-{}", seq_index));
                        seq_index += 1;
                        current_text = None;
                        current_audio = None;
                    }
                    b"text" if in_par => {
                        if let Some(src) = attr_value(&e, b"src") {
                            current_text = Some(resolve_text_ref(smil_path, &src));
                        }
                    }
                    b"audio" if in_par => {
                        current_audio = parse_audio_attrs(smil_path, &e);
                    }
                    _ => {}
                }
            }
            Ok(Event::Empty(e)) => {
                let qname = e.name();
                let local = local_name(qname.as_ref());
                match local {
                    b"text" if in_par => {
                        if let Some(src) = attr_value(&e, b"src") {
                            current_text = Some(resolve_text_ref(smil_path, &src));
                        }
                    }
                    b"audio" if in_par => {
                        current_audio = parse_audio_attrs(smil_path, &e);
                    }
                    _ => {}
                }
            }
            Ok(Event::End(e)) => {
                if local_name(e.name().as_ref()) == b"par" && in_par {
                    if let (Some((text_path, fragment_id)), Some((audio_path, begin, end))) =
                        (current_text.take(), current_audio.take())
                    {
                        clips.push(MediaOverlayClip {
                            id: current_id.clone(),
                            text_path,
                            fragment_id,
                            audio_path,
                            clip_begin_ms: begin,
                            clip_end_ms: end,
                        });
                    }
                    in_par = false;
                }
            }
            Ok(Event::Eof) => break,
            Err(err) => {
                return Err(LumenError::Xml(format!(
                    "SMIL parse error in {smil_path}: {err}"
                )))
            }
            _ => {}
        }
        buf.clear();
    }

    Ok(clips)
}

fn parse_audio_attrs(smil_path: &str, e: &BytesStart<'_>) -> Option<(String, u64, Option<u64>)> {
    let src = attr_value(e, b"src")?;
    let resolved_audio = crate::epub::resolve_zip_path(smil_path, &src);
    let begin_ms = attr_value(e, b"clipBegin")
        .or_else(|| attr_value(e, b"clip-begin"))
        .and_then(|v| parse_smil_clock_ms(&v))
        .unwrap_or(0);
    let end_ms = attr_value(e, b"clipEnd")
        .or_else(|| attr_value(e, b"clip-end"))
        .and_then(|v| parse_smil_clock_ms(&v));
    Some((resolved_audio, begin_ms, end_ms))
}

fn resolve_text_ref(smil_path: &str, src: &str) -> (String, Option<String>) {
    if let Some((path, frag)) = src.split_once('#') {
        let resolved = crate::epub::resolve_zip_path(smil_path, path);
        let frag_opt = if frag.is_empty() {
            None
        } else {
            Some(crate::epub::percent_decode(frag))
        };
        (resolved, frag_opt)
    } else {
        (crate::epub::resolve_zip_path(smil_path, src), None)
    }
}

/// Parses SMIL clock values:
/// - Full clock: `HH:MM:SS(.fff)`
/// - Partial clock: `MM:SS(.fff)`
/// - Timecount: `12.5s`, `500ms`, `2.5min`, `1h`
/// - Plain seconds: `4.25`
pub fn parse_smil_clock_ms(input: &str) -> Option<u64> {
    let s = input.trim();
    if s.is_empty() {
        return None;
    }

    if s.contains(':') {
        let parts: Vec<&str> = s.split(':').collect();
        match parts.len() {
            3 => {
                let h: f64 = parts[0].trim().parse().ok()?;
                let m: f64 = parts[1].trim().parse().ok()?;
                let sec: f64 = parts[2].trim().parse().ok()?;
                Some(((h * 3600.0 + m * 60.0 + sec) * 1000.0).round().max(0.0) as u64)
            }
            2 => {
                let m: f64 = parts[0].trim().parse().ok()?;
                let sec: f64 = parts[1].trim().parse().ok()?;
                Some(((m * 60.0 + sec) * 1000.0).round().max(0.0) as u64)
            }
            _ => None,
        }
    } else if let Some(v) = s.strip_suffix("ms") {
        let num: f64 = v.trim().parse().ok()?;
        Some(num.round().max(0.0) as u64)
    } else if let Some(v) = s.strip_suffix("min") {
        let num: f64 = v.trim().parse().ok()?;
        Some((num * 60_000.0).round().max(0.0) as u64)
    } else if let Some(v) = s.strip_suffix('h') {
        let num: f64 = v.trim().parse().ok()?;
        Some((num * 3_600_000.0).round().max(0.0) as u64)
    } else if let Some(v) = s.strip_suffix('s') {
        let num: f64 = v.trim().parse().ok()?;
        Some((num * 1000.0).round().max(0.0) as u64)
    } else {
        let num: f64 = s.parse().ok()?;
        Some((num * 1000.0).round().max(0.0) as u64)
    }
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
