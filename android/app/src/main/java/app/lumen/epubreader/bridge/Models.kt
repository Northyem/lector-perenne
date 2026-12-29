package app.lumen.epubreader.bridge

import org.json.JSONArray
import org.json.JSONObject

data class ReadingPosition(
    val chapterIndex: Int = 0,
    val blockIndex: Int = 0,
    val segmentIndex: Int = 0,
    val pageIndex: Int = 0,
    val scrollFraction: Float = 0f,
    val overallProgress: Float = 0f,
    val updatedAtEpoch: Long = 0L,
) {
    companion object {
        fun fromJson(obj: JSONObject?): ReadingPosition {
            if (obj == null) return ReadingPosition()
            return ReadingPosition(
                chapterIndex = obj.optInt("chapter_index", 0),
                blockIndex = obj.optInt("block_index", 0),
                segmentIndex = obj.optInt("segment_index", 0),
                pageIndex = obj.optInt("page_index", 0),
                scrollFraction = obj.optDouble("scroll_fraction", 0.0).toFloat(),
                overallProgress = obj.optDouble("overall_progress", 0.0).toFloat(),
                updatedAtEpoch = obj.optLong("updated_at_epoch", 0L),
            )
        }
    }
}

data class Bookmark(
    val id: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val blockIndex: Int,
    val excerpt: String,
    val note: String,
    val createdAtEpoch: Long,
) {
    companion object {
        fun fromJson(obj: JSONObject): Bookmark = Bookmark(
            id = obj.optString("id"),
            chapterIndex = obj.optInt("chapter_index", 0),
            chapterTitle = obj.optString("chapter_title"),
            blockIndex = obj.optInt("block_index", 0),
            excerpt = obj.optString("excerpt"),
            note = obj.optString("note"),
            createdAtEpoch = obj.optLong("created_at_epoch", 0L),
        )
    }
}

data class BookCategory(
    val id: String,
    val name: String,
    val colorHex: String = "#0B4674",
    val createdAtEpoch: Long = 0L,
) {
    companion object {
        fun fromJson(obj: JSONObject): BookCategory = BookCategory(
            id = obj.optString("id"),
            name = obj.optString("name"),
            colorHex = obj.optString("color_hex", "#0B4674"),
            createdAtEpoch = obj.optLong("created_at_epoch", 0L),
        )
    }
}

enum class BookFormat(val wire: String, val badge: String) {
    EPUB("epub", "EPUB"),
    PDF("pdf", "PDF"),
    CBZ("cbz", "CBZ"),
    CBR("cbr", "CBR"),
    WEB_GALLERY("web_gallery", "WEB");

    companion object {
        fun fromWire(value: String): BookFormat =
            entries.firstOrNull { it.wire == value } ?: EPUB
    }
}

data class LibraryBook(
    val id: String,
    val title: String,
    val author: String,
    val language: String,
    val publisher: String?,
    val description: String?,
    val chapterCount: Int,
    val hasMediaOverlays: Boolean,
    val epubFilePath: String,
    val coverFilePath: String?,
    val fileSizeBytes: Long,
    val addedAtEpoch: Long,
    val lastOpenedEpoch: Long,
    val position: ReadingPosition,
    val bookmarks: List<Bookmark>,
    val isFavorite: Boolean = false,
    val categoryIds: List<String> = emptyList(),
    val format: BookFormat = BookFormat.EPUB,
    val sourceUrl: String? = null,
    val pageUrls: List<String> = emptyList(),
) {
    companion object {
        fun fromJson(obj: JSONObject): LibraryBook = LibraryBook(
            id = obj.optString("id"),
            title = obj.optString("title", "Sin título"),
            author = obj.optString("author", "Autor desconocido"),
            language = obj.optString("language", "es"),
            publisher = obj.optNullableString("publisher"),
            description = obj.optNullableString("description"),
            chapterCount = obj.optInt("chapter_count", 1),
            hasMediaOverlays = obj.optBoolean("has_media_overlays", false),
            epubFilePath = obj.optString("epub_file_path"),
            coverFilePath = obj.optNullableString("cover_file_path"),
            fileSizeBytes = obj.optLong("file_size_bytes", 0L),
            addedAtEpoch = obj.optLong("added_at_epoch", 0L),
            lastOpenedEpoch = obj.optLong("last_opened_epoch", 0L),
            position = ReadingPosition.fromJson(obj.optJSONObject("position")),
            bookmarks = obj.optJSONArray("bookmarks").toList { Bookmark.fromJson(it) },
            isFavorite = obj.optBoolean("is_favorite", false),
            categoryIds = obj.optJSONArray("category_ids").toStringList(),
            format = BookFormat.fromWire(obj.optString("format", "epub")),
            sourceUrl = obj.optNullableString("source_url"),
            pageUrls = obj.optJSONArray("page_urls").toStringList(),
        )
    }
}

data class WebGalleryImportResult(
    val book: LibraryBook,
    val documentUrls: List<String>,
)

data class TocItem(
    val title: String,
    val href: String,
    val fragment: String?,
    val chapterIndex: Int?,
    val level: Int,
) {
    companion object {
        fun fromJson(obj: JSONObject): TocItem = TocItem(
            title = obj.optString("title"),
            href = obj.optString("href"),
            fragment = obj.optNullableString("fragment"),
            chapterIndex = if (obj.isNull("chapter_index")) null else obj.optInt("chapter_index"),
            level = obj.optInt("level", 0),
        )
    }
}

data class SpineItem(
    val index: Int,
    val id: String,
    val path: String,
    val mediaType: String,
    val title: String,
    val linear: Boolean,
    val mediaOverlayPath: String?,
) {
    companion object {
        fun fromJson(obj: JSONObject): SpineItem = SpineItem(
            index = obj.optInt("index", 0),
            id = obj.optString("id"),
            path = obj.optString("path"),
            mediaType = obj.optString("media_type"),
            title = obj.optString("title"),
            linear = obj.optBoolean("linear", true),
            mediaOverlayPath = obj.optNullableString("media_overlay_path"),
        )
    }
}

data class BookDetails(
    val book: LibraryBook,
    val toc: List<TocItem>,
    val spine: List<SpineItem>,
) {
    companion object {
        fun fromJson(obj: JSONObject): BookDetails = BookDetails(
            book = LibraryBook.fromJson(obj.getJSONObject("book")),
            toc = obj.optJSONArray("toc").toList { TocItem.fromJson(it) },
            spine = obj.optJSONArray("spine").toList { SpineItem.fromJson(it) },
        )
    }
}

sealed class BlockKind {
    data class Heading(val level: Int) : BlockKind()
    data object Paragraph : BlockKind()
    data object Blockquote : BlockKind()
    data class ListItem(val ordered: Boolean, val index: Int) : BlockKind()
    data object Preformatted : BlockKind()
    data class Image(val src: String, val alt: String) : BlockKind()
    data object Rule : BlockKind()

    companion object {
        fun fromJson(obj: JSONObject): BlockKind = when (obj.optString("type")) {
            "heading" -> Heading(obj.optInt("level", 1))
            "blockquote" -> Blockquote
            "list_item" -> ListItem(obj.optBoolean("ordered", false), obj.optInt("index", 1))
            "preformatted" -> Preformatted
            "image" -> Image(obj.optString("src"), obj.optString("alt"))
            "rule" -> Rule
            else -> Paragraph
        }
    }
}

data class TextSpan(
    val text: String,
    val bold: Boolean,
    val italic: Boolean,
    val underline: Boolean,
    val code: Boolean,
    val superscript: Boolean,
    val subscript: Boolean,
    val href: String?,
    val elementId: String?,
) {
    companion object {
        fun fromJson(obj: JSONObject): TextSpan = TextSpan(
            text = obj.optString("text"),
            bold = obj.optBoolean("bold", false),
            italic = obj.optBoolean("italic", false),
            underline = obj.optBoolean("underline", false),
            code = obj.optBoolean("code", false),
            superscript = obj.optBoolean("superscript", false),
            subscript = obj.optBoolean("subscript", false),
            href = obj.optNullableString("href"),
            elementId = obj.optNullableString("element_id"),
        )
    }
}

data class PlaybackSegment(
    val segmentIndex: Int,
    val blockIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val text: String,
) {
    companion object {
        fun fromJson(obj: JSONObject): PlaybackSegment = PlaybackSegment(
            segmentIndex = obj.optInt("segment_index", 0),
            blockIndex = obj.optInt("block_index", 0),
            charStart = obj.optInt("char_start", 0),
            charEnd = obj.optInt("char_end", 0),
            text = obj.optString("text"),
        )
    }
}

data class ContentBlock(
    val index: Int,
    val elementId: String?,
    val kind: BlockKind,
    val spans: List<TextSpan>,
    val plainText: String,
    val segments: List<PlaybackSegment>,
) {
    companion object {
        fun fromJson(obj: JSONObject): ContentBlock = ContentBlock(
            index = obj.optInt("index", 0),
            elementId = obj.optNullableString("element_id"),
            kind = BlockKind.fromJson(obj.getJSONObject("kind")),
            spans = obj.optJSONArray("spans").toList { TextSpan.fromJson(it) },
            plainText = obj.optString("plain_text"),
            segments = obj.optJSONArray("segments").toList { PlaybackSegment.fromJson(it) },
        )
    }
}

data class ChapterContent(
    val chapterIndex: Int,
    val title: String,
    val path: String,
    val blocks: List<ContentBlock>,
    val wordCount: Int,
    val estimatedReadMinutes: Int,
    val hasMediaOverlays: Boolean,
) {
    companion object {
        fun fromJson(obj: JSONObject): ChapterContent = ChapterContent(
            chapterIndex = obj.optInt("chapter_index", 0),
            title = obj.optString("title"),
            path = obj.optString("path"),
            blocks = obj.optJSONArray("blocks").toList { ContentBlock.fromJson(it) },
            wordCount = obj.optInt("word_count", 0),
            estimatedReadMinutes = obj.optInt("estimated_read_minutes", 1),
            hasMediaOverlays = obj.optBoolean("has_media_overlays", false),
        )
    }
}

enum class PlaybackMode(val wire: String, val label: String) {
    MEDIA_OVERLAY("media_overlay", "Audio integrado"),
    TTS_READ_ALOUD("tts_read_aloud", "Lectura en voz alta");

    companion object {
        fun fromWire(value: String): PlaybackMode =
            entries.firstOrNull { it.wire == value } ?: TTS_READ_ALOUD
    }
}

data class PlaybackCue(
    val cueIndex: Int,
    val chapterIndex: Int,
    val blockIndex: Int,
    val segmentIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val elementId: String?,
    val text: String,
    val audioPath: String?,
    val clipBeginMs: Long,
    val clipEndMs: Long?,
    val estimatedDurationMs: Long,
) {
    companion object {
        fun fromJson(obj: JSONObject): PlaybackCue = PlaybackCue(
            cueIndex = obj.optInt("cue_index", 0),
            chapterIndex = obj.optInt("chapter_index", 0),
            blockIndex = obj.optInt("block_index", 0),
            segmentIndex = obj.optInt("segment_index", 0),
            charStart = obj.optInt("char_start", 0),
            charEnd = obj.optInt("char_end", 0),
            elementId = obj.optNullableString("element_id"),
            text = obj.optString("text"),
            audioPath = obj.optNullableString("audio_path"),
            clipBeginMs = obj.optLong("clip_begin_ms", 0L),
            clipEndMs = if (obj.isNull("clip_end_ms")) null else obj.optLong("clip_end_ms"),
            estimatedDurationMs = obj.optLong("estimated_duration_ms", 1000L),
        )
    }
}

data class ChapterPlaybackPlan(
    val chapterIndex: Int,
    val chapterTitle: String,
    val mode: PlaybackMode,
    val cues: List<PlaybackCue>,
    val totalEstimatedMs: Long,
    val hasMediaOverlays: Boolean,
) {
    companion object {
        fun fromJson(obj: JSONObject): ChapterPlaybackPlan = ChapterPlaybackPlan(
            chapterIndex = obj.optInt("chapter_index", 0),
            chapterTitle = obj.optString("chapter_title"),
            mode = PlaybackMode.fromWire(obj.optString("mode")),
            cues = obj.optJSONArray("cues").toList { PlaybackCue.fromJson(it) },
            totalEstimatedMs = obj.optLong("total_estimated_ms", 0L),
            hasMediaOverlays = obj.optBoolean("has_media_overlays", false),
        )
    }
}

data class SearchResult(
    val chapterIndex: Int,
    val chapterTitle: String,
    val blockIndex: Int,
    val snippet: String,
    val matchStart: Int,
    val matchEnd: Int,
) {
    companion object {
        fun fromJson(obj: JSONObject): SearchResult = SearchResult(
            chapterIndex = obj.optInt("chapter_index", 0),
            chapterTitle = obj.optString("chapter_title"),
            blockIndex = obj.optInt("block_index", 0),
            snippet = obj.optString("snippet"),
            matchStart = obj.optInt("match_start_in_snippet", 0),
            matchEnd = obj.optInt("match_end_in_snippet", 0),
        )
    }
}

enum class PageTurnMode(val wire: String, val label: String) {
    VERTICAL_PAGED("vertical_paged", "Vertical paginado"),
    VERTICAL_SCROLL("vertical_scroll", "Scroll vertical"),
    HORIZONTAL_PAGED("horizontal_paged", "Horizontal (izq. a der.)"),
    HORIZONTAL_RTL("horizontal_rtl", "Horizontal (der. a izq.)");

    companion object {
        fun fromWire(value: String): PageTurnMode =
            entries.firstOrNull { it.wire == value } ?: VERTICAL_SCROLL
    }
}

enum class ReaderFontFamily(val wire: String, val label: String) {
    SERIF("serif", "Serif"),
    SANS_SERIF("sans_serif", "Sans"),
    HUMANIST("humanist", "Humanista"),
    MONOSPACE("monospace", "Mono");

    companion object {
        fun fromWire(value: String): ReaderFontFamily =
            entries.firstOrNull { it.wire == value } ?: SERIF
    }
}

enum class TextAlignMode(val wire: String, val label: String) {
    JUSTIFY("justify", "Justificado"),
    START("start", "Izquierda"),
    CENTER("center", "Centro");

    companion object {
        fun fromWire(value: String): TextAlignMode =
            entries.firstOrNull { it.wire == value } ?: JUSTIFY
    }
}

enum class BackdropMode(val wire: String, val label: String) {
    WALLPAPER_TRANSPARENT("wallpaper_transparent", "Fondo transparente"),
    FROSTED_DARK("frosted_dark", "Oscuro esmerilado"),
    FROSTED_LIGHT("frosted_light", "Claro esmerilado"),
    SEPIA_GLASS("sepia_glass", "Sepia cristal"),
    OLED_DARK("oled_dark", "OLED enfocado"),
    CRISP_PAPER("crisp_paper", "Papel nítido");

    companion object {
        fun fromWire(value: String): BackdropMode =
            entries.firstOrNull { it.wire == value } ?: FROSTED_DARK
    }
}

enum class MenuTextMode(val wire: String, val label: String) {
    AUTO("auto", "Auto"),
    LIGHT("light", "Claro"),
    DARK("dark", "Oscuro");

    companion object {
        fun fromWire(value: String): MenuTextMode =
            entries.firstOrNull { it.wire == value } ?: AUTO
    }
}

data class ReaderSettings(
    val primaryColorHex: String = "#0B4674",
    val uiTransparency: Float = 0.72f,
    val readerBgOpacity: Float = 0.78f,
    val backdropMode: BackdropMode = BackdropMode.FROSTED_DARK,
    val enableBlur: Boolean = true,
    val pageTurnMode: PageTurnMode = PageTurnMode.VERTICAL_PAGED,
    val lineSpacing: Float = 1.55f,
    val paragraphSpacingDp: Float = 12f,
    val marginHorizontalDp: Float = 22f,
    val marginVerticalDp: Float = 20f,
    val fontSizeSp: Float = 18f,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.SERIF,
    val fontWeight: Int = 400,
    val letterSpacingEm: Float = 0f,
    val paragraphIndentDp: Float = 12f,
    val textAlign: TextAlignMode = TextAlignMode.JUSTIFY,
    val maxContentWidthDp: Float = 760f,
    val tapZonesEnabled: Boolean = true,
    val volumeKeysTurnPages: Boolean = true,
    val invertTapZones: Boolean = false,
    val keepScreenOn: Boolean = true,
    val screenBrightnessOverride: Float = -1f,
    val showProgressHud: Boolean = true,
    val showChapterHeader: Boolean = true,
    val ttsSpeed: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsVoiceName: String = "",
    val playbackAutoAdvance: Boolean = true,
    val playbackAutoScroll: Boolean = true,
    val playbackHighlightAlpha: Float = 0.30f,
    val preferMediaOverlay: Boolean = true,
    val sleepTimerMinutes: Int = 0,
    val activePreset: String = "Frosted Ocean",
    val menuBgOpacity: Float = 0.86f,
    val menuBgTintHex: String = "",
    val menuTextMode: MenuTextMode = MenuTextMode.AUTO,
    val menuTextColorHex: String = "",
    val menuCornerRadiusDp: Float = 24f,
    val menuBorderOpacity: Float = 0.26f,
    val menuCompactMode: Boolean = false,
    val hideNavigationBar: Boolean = false,
    val lastLibraryFilter: String = "all",
) {
    fun toJson(): String = JSONObject().apply {
        put("primary_color_hex", primaryColorHex)
        put("ui_transparency", uiTransparency.toDouble())
        put("reader_bg_opacity", readerBgOpacity.toDouble())
        put("backdrop_mode", backdropMode.wire)
        put("enable_blur", enableBlur)
        val wirePageMode = if (pageTurnMode == PageTurnMode.HORIZONTAL_RTL) {
            PageTurnMode.HORIZONTAL_PAGED.wire
        } else {
            pageTurnMode.wire
        }
        put("page_turn_mode", wirePageMode)
        put("line_spacing", lineSpacing.toDouble())
        put("paragraph_spacing_dp", paragraphSpacingDp.toDouble())
        put("margin_horizontal_dp", marginHorizontalDp.toDouble())
        put("margin_vertical_dp", marginVerticalDp.toDouble())
        put("font_size_sp", fontSizeSp.toDouble())
        put("font_family", fontFamily.wire)
        put("font_weight", fontWeight)
        put("letter_spacing_em", letterSpacingEm.toDouble())
        put("paragraph_indent_dp", paragraphIndentDp.toDouble())
        put("text_align", textAlign.wire)
        put("max_content_width_dp", maxContentWidthDp.toDouble())
        put("tap_zones_enabled", tapZonesEnabled)
        put("volume_keys_turn_pages", volumeKeysTurnPages)
        put("invert_tap_zones", invertTapZones)
        put("keep_screen_on", keepScreenOn)
        put("screen_brightness_override", screenBrightnessOverride.toDouble())
        put("show_progress_hud", showProgressHud)
        put("show_chapter_header", showChapterHeader)
        put("tts_speed", ttsSpeed.toDouble())
        put("tts_pitch", ttsPitch.toDouble())
        put("tts_voice_name", ttsVoiceName)
        put("playback_auto_advance", playbackAutoAdvance)
        put("playback_auto_scroll", playbackAutoScroll)
        put("playback_highlight_alpha", playbackHighlightAlpha.toDouble())
        put("prefer_media_overlay", preferMediaOverlay)
        put("sleep_timer_minutes", sleepTimerMinutes)
        put("active_preset", activePreset)
        put("menu_bg_opacity", menuBgOpacity.toDouble())
        put("menu_bg_tint_hex", menuBgTintHex)
        put("menu_text_mode", menuTextMode.wire)
        put("menu_text_color_hex", menuTextColorHex)
        put("menu_corner_radius_dp", menuCornerRadiusDp.toDouble())
        put("menu_border_opacity", menuBorderOpacity.toDouble())
        put("menu_compact_mode", menuCompactMode)
        put("hide_navigation_bar", hideNavigationBar)
        put("last_library_filter", lastLibraryFilter)
    }.toString()

    companion object {
        fun fromJson(obj: JSONObject): ReaderSettings = ReaderSettings(
            primaryColorHex = obj.optString("primary_color_hex", "#0B4674"),
            uiTransparency = obj.optDouble("ui_transparency", 0.72).toFloat(),
            readerBgOpacity = obj.optDouble("reader_bg_opacity", 0.78).toFloat(),
            backdropMode = BackdropMode.fromWire(obj.optString("backdrop_mode")),
            enableBlur = obj.optBoolean("enable_blur", true),
            pageTurnMode = PageTurnMode.fromWire(obj.optString("page_turn_mode")),
            lineSpacing = obj.optDouble("line_spacing", 1.55).toFloat(),
            paragraphSpacingDp = obj.optDouble("paragraph_spacing_dp", 12.0).toFloat(),
            marginHorizontalDp = obj.optDouble("margin_horizontal_dp", 22.0).toFloat(),
            marginVerticalDp = obj.optDouble("margin_vertical_dp", 20.0).toFloat(),
            fontSizeSp = obj.optDouble("font_size_sp", 18.0).toFloat(),
            fontFamily = ReaderFontFamily.fromWire(obj.optString("font_family")),
            fontWeight = obj.optInt("font_weight", 400),
            letterSpacingEm = obj.optDouble("letter_spacing_em", 0.0).toFloat(),
            paragraphIndentDp = obj.optDouble("paragraph_indent_dp", 12.0).toFloat(),
            textAlign = TextAlignMode.fromWire(obj.optString("text_align")),
            maxContentWidthDp = obj.optDouble("max_content_width_dp", 760.0).toFloat(),
            tapZonesEnabled = obj.optBoolean("tap_zones_enabled", true),
            volumeKeysTurnPages = obj.optBoolean("volume_keys_turn_pages", true),
            invertTapZones = obj.optBoolean("invert_tap_zones", false),
            keepScreenOn = obj.optBoolean("keep_screen_on", true),
            screenBrightnessOverride = obj.optDouble("screen_brightness_override", -1.0).toFloat(),
            showProgressHud = obj.optBoolean("show_progress_hud", true),
            showChapterHeader = obj.optBoolean("show_chapter_header", true),
            ttsSpeed = obj.optDouble("tts_speed", 1.0).toFloat(),
            ttsPitch = obj.optDouble("tts_pitch", 1.0).toFloat(),
            ttsVoiceName = obj.optString("tts_voice_name", ""),
            playbackAutoAdvance = obj.optBoolean("playback_auto_advance", true),
            playbackAutoScroll = obj.optBoolean("playback_auto_scroll", true),
            playbackHighlightAlpha = obj.optDouble("playback_highlight_alpha", 0.30).toFloat(),
            preferMediaOverlay = obj.optBoolean("prefer_media_overlay", true),
            sleepTimerMinutes = obj.optInt("sleep_timer_minutes", 0),
            activePreset = obj.optString("active_preset", "Frosted Ocean"),
            menuBgOpacity = obj.optDouble("menu_bg_opacity", 0.86).toFloat(),
            menuBgTintHex = obj.optString("menu_bg_tint_hex", ""),
            menuTextMode = MenuTextMode.fromWire(obj.optString("menu_text_mode")),
            menuTextColorHex = obj.optString("menu_text_color_hex", ""),
            menuCornerRadiusDp = obj.optDouble("menu_corner_radius_dp", 24.0).toFloat(),
            menuBorderOpacity = obj.optDouble("menu_border_opacity", 0.26).toFloat(),
            menuCompactMode = obj.optBoolean("menu_compact_mode", false),
            hideNavigationBar = obj.optBoolean("hide_navigation_bar", false),
            lastLibraryFilter = obj.optString("last_library_filter", "all").ifBlank { "all" },
        )
    }
}

enum class ContentWarning(val wire: String, val label: String) {
    UNSPECIFIED("unspecified", "Sin especificar"),
    SAFE("safe", "Segura"),
    MIXED("mixed", "Mixta"),
    NSFW("nsfw", "NSFW");

    companion object {
        fun fromWire(value: String): ContentWarning =
            entries.firstOrNull { it.wire == value } ?: UNSPECIFIED
    }
}

data class KeiyoushiContact(
    val website: String = "",
    val discord: String? = null,
) {
    companion object {
        fun fromJson(obj: JSONObject?): KeiyoushiContact = if (obj == null) {
            KeiyoushiContact()
        } else {
            KeiyoushiContact(
                website = obj.optString("website", ""),
                discord = obj.optNullableString("discord"),
            )
        }
    }
}

data class KeiyoushiResources(
    val apkUrl: String = "",
    val iconUrl: String = "",
    val jarUrl: String = "",
) {
    companion object {
        fun fromJson(obj: JSONObject?): KeiyoushiResources = if (obj == null) {
            KeiyoushiResources()
        } else {
            KeiyoushiResources(
                apkUrl = obj.optString("apk_url", ""),
                iconUrl = obj.optString("icon_url", ""),
                jarUrl = obj.optString("jar_url", ""),
            )
        }
    }
}

data class KeiyoushiSource(
    // Preserved as exact decimal string so signed int64 IDs > 2^53 never lose precision.
    val id: String,
    val name: String,
    val language: String,
    val homeUrl: String,
    val mirrorUrls: List<String>,
    val message: String?,
) {
    companion object {
        fun fromJson(obj: JSONObject): KeiyoushiSource = KeiyoushiSource(
            id = obj.optString("id", "0"),
            name = obj.optString("name", ""),
            language = obj.optString("language", ""),
            homeUrl = obj.optString("home_url", ""),
            mirrorUrls = obj.optJSONArray("mirror_urls").toStringList(),
            message = obj.optNullableString("message"),
        )
    }
}

data class KeiyoushiExtension(
    val name: String,
    val packageName: String,
    val resources: KeiyoushiResources,
    val extensionLib: String,
    val versionCode: Long,
    val versionName: String,
    val contentWarning: ContentWarning,
    val sources: List<KeiyoushiSource>,
) {
    companion object {
        fun fromJson(obj: JSONObject): KeiyoushiExtension = KeiyoushiExtension(
            name = obj.optString("name", ""),
            packageName = obj.optString("package_name", ""),
            resources = KeiyoushiResources.fromJson(obj.optJSONObject("resources")),
            extensionLib = obj.optString("extension_lib", ""),
            versionCode = obj.optLong("version_code", 0L),
            versionName = obj.optString("version_name", ""),
            contentWarning = ContentWarning.fromWire(obj.optString("content_warning")),
            sources = obj.optJSONArray("sources").toList { KeiyoushiSource.fromJson(it) },
        )
    }
}

data class KeiyoushiCatalog(
    val sourceUrl: String,
    val fetchUrl: String,
    val fetchedAtEpoch: Long,
    val name: String,
    val badgeLabel: String,
    val signingKey: String,
    val contact: KeiyoushiContact,
    val iconUrl: String?,
    val extensions: List<KeiyoushiExtension>,
) {
    companion object {
        fun fromJson(obj: JSONObject): KeiyoushiCatalog = KeiyoushiCatalog(
            sourceUrl = obj.optString("source_url", ""),
            fetchUrl = obj.optString("fetch_url", ""),
            fetchedAtEpoch = obj.optLong("fetched_at_epoch", 0L),
            name = obj.optString("name", "Catálogo"),
            badgeLabel = obj.optString("badge_label", ""),
            signingKey = obj.optString("signing_key", ""),
            contact = KeiyoushiContact.fromJson(obj.optJSONObject("contact")),
            iconUrl = obj.optNullableString("icon_url"),
            extensions = obj.optJSONArray("extensions").toList { KeiyoushiExtension.fromJson(it) },
        )
    }
}

data class KeiyoushiCatalogSummary(
    val sourceUrl: String,
    val name: String,
    val badgeLabel: String,
    val signingKey: String,
    val iconUrl: String?,
    val extensionCount: Int,
    val sourceCount: Int,
    val fetchedAtEpoch: Long,
) {
    companion object {
        fun fromJson(obj: JSONObject): KeiyoushiCatalogSummary = KeiyoushiCatalogSummary(
            sourceUrl = obj.optString("source_url", ""),
            name = obj.optString("name", "Catálogo"),
            badgeLabel = obj.optString("badge_label", ""),
            signingKey = obj.optString("signing_key", ""),
            iconUrl = obj.optNullableString("icon_url"),
            extensionCount = obj.optInt("extension_count", 0),
            sourceCount = obj.optInt("source_count", 0),
            fetchedAtEpoch = obj.optLong("fetched_at_epoch", 0L),
        )
    }
}

sealed class KeiyoushiDecodeOutcome {
    data class Ready(val catalog: KeiyoushiCatalog) : KeiyoushiDecodeOutcome()
    data class NeedExtensionList(val extensionListUrl: String) : KeiyoushiDecodeOutcome()
}

data class ThemeTokens(
    val isDark: Boolean = true,
    val seedHex: String = "#FF0B4674",
    val primary: String = "#FF8BC2EE",
    val onPrimary: String = "#FF072B47",
    val primaryContainer: String = "#FF0B4674",
    val onPrimaryContainer: String = "#FFD4EAFC",
    val secondary: String = "#FFA9C8DE",
    val onSecondary: String = "#FF162C3C",
    val secondaryContainer: String = "#FF274458",
    val onSecondaryContainer: String = "#FFD5E7F3",
    val tertiary: String = "#FFB7C2EB",
    val onTertiary: String = "#FF192441",
    val tertiaryContainer: String = "#FF2F3E64",
    val onTertiaryContainer: String = "#FFDCE2F7",
    val background: String = "#FF0A141D",
    val onBackground: String = "#FFF0F5FA",
    val surface: String = "#B8142433",
    val onSurface: String = "#FFF0F5FA",
    val surfaceVariant: String = "#B8223546",
    val onSurfaceVariant: String = "#FFBDD0E2",
    val surfaceContainerLowest: String = "#B80A141D",
    val surfaceContainerLow: String = "#B8111F2C",
    val surfaceContainer: String = "#B8142433",
    val surfaceContainerHigh: String = "#CC1B2E40",
    val surfaceContainerHighest: String = "#DB22384C",
    val outline: String = "#FF6F8CA6",
    val outlineVariant: String = "#8C334D65",
    val error: String = "#FFFFB4AB",
    val onError: String = "#FF690005",
    val readerBackground: String = "#C70D1924",
    val readerText: String = "#FFEEF3F8",
    val readerSecondaryText: String = "#FFBDD0E2",
    val glassSurface: String = "#B8142433",
    val glassSurfaceStrong: String = "#E0142433",
    val glassBorder: String = "#42FFFFFF",
    val playbackHighlightBg: String = "#4D3D99D6",
    val playbackHighlightBorder: String = "#BF8BC2EE",
    val ambientTop: String = "#8C0B4674",
    val ambientBottom: String = "#F5060D14",
    val useWallpaperBackdrop: Boolean = false,
    val menuSurface: String = "#DB142433",
    val menuSurfaceStrong: String = "#F5142433",
    val menuText: String = "#FFF0F5FA",
    val menuSecondaryText: String = "#FFBDD0E2",
    val menuBorder: String = "#42FFFFFF",
    val menuCornerRadiusDp: Float = 24f,
    val menuCompactMode: Boolean = false,
    val menuIsDark: Boolean = true,
) {
    companion object {
        fun fromJson(obj: JSONObject): ThemeTokens = ThemeTokens(
            isDark = obj.optBoolean("is_dark", true),
            seedHex = obj.optString("seed_hex", "#FF0B4674"),
            primary = obj.optString("primary", "#FF8BC2EE"),
            onPrimary = obj.optString("on_primary", "#FF072B47"),
            primaryContainer = obj.optString("primary_container", "#FF0B4674"),
            onPrimaryContainer = obj.optString("on_primary_container", "#FFD4EAFC"),
            secondary = obj.optString("secondary", "#FFA9C8DE"),
            onSecondary = obj.optString("on_secondary", "#FF162C3C"),
            secondaryContainer = obj.optString("secondary_container", "#FF274458"),
            onSecondaryContainer = obj.optString("on_secondary_container", "#FFD5E7F3"),
            tertiary = obj.optString("tertiary", "#FFB7C2EB"),
            onTertiary = obj.optString("on_tertiary", "#FF192441"),
            tertiaryContainer = obj.optString("tertiary_container", "#FF2F3E64"),
            onTertiaryContainer = obj.optString("on_tertiary_container", "#FFDCE2F7"),
            background = obj.optString("background", "#FF0A141D"),
            onBackground = obj.optString("on_background", "#FFF0F5FA"),
            surface = obj.optString("surface", "#B8142433"),
            onSurface = obj.optString("on_surface", "#FFF0F5FA"),
            surfaceVariant = obj.optString("surface_variant", "#B8223546"),
            onSurfaceVariant = obj.optString("on_surface_variant", "#FFBDD0E2"),
            surfaceContainerLowest = obj.optString("surface_container_lowest", "#B80A141D"),
            surfaceContainerLow = obj.optString("surface_container_low", "#B8111F2C"),
            surfaceContainer = obj.optString("surface_container", "#B8142433"),
            surfaceContainerHigh = obj.optString("surface_container_high", "#CC1B2E40"),
            surfaceContainerHighest = obj.optString("surface_container_highest", "#DB22384C"),
            outline = obj.optString("outline", "#FF6F8CA6"),
            outlineVariant = obj.optString("outline_variant", "#8C334D65"),
            error = obj.optString("error", "#FFFFB4AB"),
            onError = obj.optString("on_error", "#FF690005"),
            readerBackground = obj.optString("reader_background", "#C70D1924"),
            readerText = obj.optString("reader_text", "#FFEEF3F8"),
            readerSecondaryText = obj.optString("reader_secondary_text", "#FFBDD0E2"),
            glassSurface = obj.optString("glass_surface", "#B8142433"),
            glassSurfaceStrong = obj.optString("glass_surface_strong", "#E0142433"),
            glassBorder = obj.optString("glass_border", "#42FFFFFF"),
            playbackHighlightBg = obj.optString("playback_highlight_bg", "#4D3D99D6"),
            playbackHighlightBorder = obj.optString("playback_highlight_border", "#BF8BC2EE"),
            ambientTop = obj.optString("ambient_top", "#8C0B4674"),
            ambientBottom = obj.optString("ambient_bottom", "#F5060D14"),
            useWallpaperBackdrop = obj.optBoolean("use_wallpaper_backdrop", false),
            menuSurface = obj.optString("menu_surface", "#DB142433"),
            menuSurfaceStrong = obj.optString("menu_surface_strong", "#F5142433"),
            menuText = obj.optString("menu_text", "#FFF0F5FA"),
            menuSecondaryText = obj.optString("menu_secondary_text", "#FFBDD0E2"),
            menuBorder = obj.optString("menu_border", "#42FFFFFF"),
            menuCornerRadiusDp = obj.optDouble("menu_corner_radius_dp", 24.0).toFloat(),
            menuCompactMode = obj.optBoolean("menu_compact_mode", false),
            menuIsDark = obj.optBoolean("menu_is_dark", true),
        )
    }
}

private fun JSONObject.optNullableString(key: String): String? =
    if (isNull(key) || !has(key)) null else optString(key).takeIf { it.isNotEmpty() }

private fun <T> JSONArray?.toList(mapper: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    return buildList(length()) {
        for (i in 0 until length()) {
            optJSONObject(i)?.let { add(mapper(it)) }
        }
    }
}

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return buildList(length()) {
        for (i in 0 until length()) {
            val s = optString(i)
            if (s.isNotEmpty()) add(s)
        }
    }
}
