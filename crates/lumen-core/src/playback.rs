use serde::{Deserialize, Serialize};

use crate::content::ChapterContent;
use crate::smil::MediaOverlayClip;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PlaybackMode {
    MediaOverlay,
    TtsReadAloud,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct PlaybackCue {
    pub cue_index: usize,
    pub chapter_index: usize,
    pub block_index: usize,
    pub segment_index: usize,
    pub char_start: usize,
    pub char_end: usize,
    pub element_id: Option<String>,
    pub text: String,
    /// Present when mode == MediaOverlay
    pub audio_path: Option<String>,
    pub clip_begin_ms: u64,
    pub clip_end_ms: Option<u64>,
    /// Estimated speech/audio duration at 1.0x speed
    pub estimated_duration_ms: u64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ChapterPlaybackPlan {
    pub chapter_index: usize,
    pub chapter_title: String,
    pub mode: PlaybackMode,
    pub cues: Vec<PlaybackCue>,
    pub total_estimated_ms: u64,
    pub has_media_overlays: bool,
}

/// Builds a unified playback plan for a chapter.
/// If the chapter has EPUB 3 Media Overlays (`.smil`) and `prefer_media_overlay` is true,
/// SMIL clips are aligned to the matching chapter block/element IDs. Otherwise, sentence-level
/// Text-to-Speech cues are produced.
pub fn build_playback_plan(
    chapter: &ChapterContent,
    smil_clips: &[MediaOverlayClip],
    prefer_media_overlay: bool,
) -> ChapterPlaybackPlan {
    let has_overlays = !smil_clips.is_empty();

    if prefer_media_overlay && has_overlays {
        let mut cues = Vec::with_capacity(smil_clips.len());
        let mut total_ms = 0u64;

        for (i, clip) in smil_clips.iter().enumerate() {
            let (block_idx, seg_idx, char_start, char_end, text) =
                match_clip_to_chapter(chapter, clip);
            let dur = match clip.clip_end_ms {
                Some(end) if end > clip.clip_begin_ms => end - clip.clip_begin_ms,
                _ => estimate_tts_duration_ms(&text),
            };
            total_ms += dur;
            cues.push(PlaybackCue {
                cue_index: i,
                chapter_index: chapter.chapter_index,
                block_index: block_idx,
                segment_index: seg_idx,
                char_start,
                char_end,
                element_id: clip.fragment_id.clone(),
                text,
                audio_path: Some(clip.audio_path.clone()),
                clip_begin_ms: clip.clip_begin_ms,
                clip_end_ms: clip.clip_end_ms,
                estimated_duration_ms: dur,
            });
        }

        return ChapterPlaybackPlan {
            chapter_index: chapter.chapter_index,
            chapter_title: chapter.title.clone(),
            mode: PlaybackMode::MediaOverlay,
            cues,
            total_estimated_ms: total_ms,
            has_media_overlays: true,
        };
    }

    let mut cues = Vec::new();
    let mut total_ms = 0u64;

    for block in &chapter.blocks {
        for seg in &block.segments {
            let dur = estimate_tts_duration_ms(&seg.text);
            total_ms += dur;
            cues.push(PlaybackCue {
                cue_index: cues.len(),
                chapter_index: chapter.chapter_index,
                block_index: block.index,
                segment_index: seg.segment_index,
                char_start: seg.char_start,
                char_end: seg.char_end,
                element_id: seg.element_ids.first().cloned().or_else(|| block.element_id.clone()),
                text: seg.text.clone(),
                audio_path: None,
                clip_begin_ms: 0,
                clip_end_ms: None,
                estimated_duration_ms: dur,
            });
        }
    }

    ChapterPlaybackPlan {
        chapter_index: chapter.chapter_index,
        chapter_title: chapter.title.clone(),
        mode: PlaybackMode::TtsReadAloud,
        cues,
        total_estimated_ms: total_ms,
        has_media_overlays: has_overlays,
    }
}

fn match_clip_to_chapter(
    chapter: &ChapterContent,
    clip: &MediaOverlayClip,
) -> (usize, usize, usize, usize, String) {
    if let Some(ref frag) = clip.fragment_id {
        for block in &chapter.blocks {
            // Match sentence segment element_id first for exact span highlighting.
            for seg in &block.segments {
                if seg.element_ids.iter().any(|id| id == frag) {
                    return (
                        block.index,
                        seg.segment_index,
                        seg.char_start,
                        seg.char_end,
                        seg.text.clone(),
                    );
                }
            }
            if block.element_id.as_deref() == Some(frag.as_str()) {
                let first_seg = block.segments.first().map(|s| s.segment_index).unwrap_or(0);
                let len = block.plain_text.chars().count();
                return (block.index, first_seg, 0, len, block.plain_text.clone());
            }
        }
    }

    (0, 0, 0, 0, format!("Audio segment {}", clip.id))
}

/// Estimates TTS speaking duration in milliseconds at 1.0x speed (~155 WPM).
pub fn estimate_tts_duration_ms(text: &str) -> u64 {
    let words = text.split_whitespace().count() as u64;
    if words == 0 {
        return 800;
    }
    ((words * 60_000) / 155).max(700)
}
