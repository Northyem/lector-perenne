use std::fs::File;
use std::io::Write;
use std::path::Path;

use lumen_core::{
    generate_theme_tokens, parse_chapter_xhtml, parse_smil, parse_smil_clock_ms,
    parse_web_repository_payload, rewrite_repo_fetch_url, BackdropMode, BlockKind, BookFormat,
    LumenEngine, PageTurnMode, PlaybackMode, ReaderSettings,
};
use zip::write::SimpleFileOptions;
use zip::{CompressionMethod, ZipWriter};

// Minimal 1x1 PNG used only inside unit tests.
const TINY_PNG: &[u8] = &[
    137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82, 0, 0, 0, 1, 0, 0, 0, 1, 8, 2, 0,
    0, 0, 144, 119, 83, 222, 0, 0, 0, 12, 73, 68, 65, 84, 8, 215, 99, 248, 207, 192, 0, 0, 3, 1,
    1, 0, 24, 221, 141, 176, 0, 0, 0, 0, 73, 69, 78, 68, 174, 66, 96, 130,
];

fn write_test_epub(path: &Path) {
    let file = File::create(path).unwrap();
    let mut zip = ZipWriter::new(file);
    let stored = SimpleFileOptions::default().compression_method(CompressionMethod::Stored);
    let deflated = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);

    zip.start_file("mimetype", stored).unwrap();
    zip.write_all(b"application/epub+zip").unwrap();

    zip.start_file("META-INF/container.xml", deflated).unwrap();
    zip.write_all(
        br#"<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>"#,
    )
    .unwrap();

    zip.start_file("OEBPS/content.opf", deflated).unwrap();
    zip.write_all(
        br#"<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="uid">urn:test:library-fixture</dc:identifier>
    <dc:title>Test Book</dc:title>
    <dc:creator>Test Author</dc:creator>
    <dc:language>es</dc:language>
    <meta name="cover" content="cover-image"/>
  </metadata>
  <manifest>
    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
    <item id="cover-image" href="cover.png" media-type="image/png" properties="cover-image"/>
    <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
    <item id="ch2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
    <item id="ch3" href="ch3.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="ch1"/>
    <itemref idref="ch2"/>
    <itemref idref="ch3"/>
  </spine>
</package>"#,
    )
    .unwrap();

    zip.start_file("OEBPS/nav.xhtml", deflated).unwrap();
    zip.write_all(
        r#"<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
<body><nav epub:type="toc"><ol>
  <li><a href="ch1.xhtml">Capítulo 1</a></li>
  <li><a href="ch2.xhtml">Capítulo 2</a></li>
  <li><a href="ch3.xhtml">Capítulo 3</a></li>
</ol></nav></body></html>"#
            .as_bytes(),
    )
    .unwrap();

    zip.start_file("OEBPS/cover.png", stored).unwrap();
    zip.write_all(TINY_PNG).unwrap();

    zip.start_file("OEBPS/ch1.xhtml", deflated).unwrap();
    zip.write_all(
        r#"<html xmlns="http://www.w3.org/1999/xhtml"><body>
<h1>Capítulo 1</h1>
<p>Primera oración de prueba. Segunda oración de prueba! Tercera oración?</p>
<p>Cuarto párrafo con más palabras para probar reproducción en voz alta.</p>
<p>Quinto párrafo de ejemplo para el planificador de lectura.</p>
</body></html>"#
            .as_bytes(),
    )
    .unwrap();

    zip.start_file("OEBPS/ch2.xhtml", deflated).unwrap();
    zip.write_all(
        r#"<html xmlns="http://www.w3.org/1999/xhtml"><body>
<h1>Capítulo 2</h1>
<ul><li>Elemento uno con búsqueda Vertical Paged.</li><li>Elemento dos.</li></ul>
</body></html>"#
            .as_bytes(),
    )
    .unwrap();

    zip.start_file("OEBPS/ch3.xhtml", deflated).unwrap();
    zip.write_all(
        r#"<html xmlns="http://www.w3.org/1999/xhtml"><body>
<h1>Capítulo 3</h1>
<p>Último capítulo de prueba para marcadores y progreso.</p>
</body></html>"#
            .as_bytes(),
    )
    .unwrap();

    zip.finish().unwrap();
}

fn write_test_smil_epub(path: &Path) {
    let file = File::create(path).unwrap();
    let mut zip = ZipWriter::new(file);
    let stored = SimpleFileOptions::default().compression_method(CompressionMethod::Stored);
    let deflated = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);

    zip.start_file("mimetype", stored).unwrap();
    zip.write_all(b"application/epub+zip").unwrap();

    zip.start_file("META-INF/container.xml", deflated).unwrap();
    zip.write_all(
        br#"<?xml version="1.0"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="EPUB/package.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>"#,
    )
    .unwrap();

    zip.start_file("EPUB/package.opf", deflated).unwrap();
    zip.write_all(
        br#"<?xml version="1.0"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="id">urn:test:mo</dc:identifier>
    <dc:title>Audio Sync Book</dc:title>
    <dc:creator>Test Narrator</dc:creator>
    <dc:language>en</dc:language>
  </metadata>
  <manifest>
    <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
    <item id="ch1" href="text/ch1.xhtml" media-type="application/xhtml+xml" media-overlay="mo1"/>
    <item id="mo1" href="smil/ch1.smil" media-type="application/smil+xml"/>
    <item id="aud1" href="audio/ch1.wav" media-type="audio/wav"/>
  </manifest>
  <spine toc="ncx">
    <itemref idref="ch1"/>
  </spine>
</package>"#,
    )
    .unwrap();

    zip.start_file("EPUB/toc.ncx", deflated).unwrap();
    zip.write_all(
        br#"<?xml version="1.0"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
  <navMap>
    <navPoint id="n1" playOrder="1"><navLabel><text>Opening Track</text></navLabel><content src="text/ch1.xhtml"/></navPoint>
  </navMap>
</ncx>"#,
    )
    .unwrap();

    zip.start_file("EPUB/text/ch1.xhtml", deflated).unwrap();
    zip.write_all(
        br#"<?xml version="1.0"?>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>Ignored Title</title><script>var bad = 1;</script><style>body{color:red}</style></head>
<body>
  <h1 id="h1">Opening Track</h1>
  <p id="p1"><span id="s1">First spoken cue &mdash; clear and calm.</span> <span id="s2">Dr. Smith said it works well, e.g. at 1.5x speed!</span></p>
  <p id="p2"><img src="../images/missing.png" alt="Diagram"/>Caption here &rsquo;quoted&rsquo;.</p>
</body>
</html>"#,
    )
    .unwrap();

    zip.start_file("EPUB/smil/ch1.smil", deflated).unwrap();
    zip.write_all(
        br#"<?xml version="1.0"?>
<smil xmlns="http://www.w3.org/ns/SMIL" xmlns:epub="http://www.idpf.org/2007/ops" version="3.0">
  <body>
    <seq id="seq1" epub:textref="../text/ch1.xhtml">
      <par id="par1">
        <text src="../text/ch1.xhtml#s1"/>
        <audio src="../audio/ch1.wav" clipBegin="00:00:00.000" clipEnd="00:00:03.250"/>
      </par>
      <par id="par2">
        <text src="../text/ch1.xhtml#s2"/>
        <audio src="../audio/ch1.wav" clipBegin="3.25s" clipEnd="7500ms"/>
      </par>
    </seq>
  </body>
</smil>"#,
    )
    .unwrap();

    zip.start_file("EPUB/audio/ch1.wav", stored).unwrap();
    zip.write_all(b"RIFF\x24\x00\x00\x00WAVEfmt ").unwrap();

    zip.finish().unwrap();
}

#[test]
fn epub_library_lifecycle() {
    let dir = tempfile::tempdir().unwrap();
    let test_file = dir.path().join("book.epub");
    write_test_epub(&test_file);

    let mut engine = LumenEngine::init(dir.path().join("data")).unwrap();
    assert!(engine.list_books().is_empty());

    let book = engine.import_epub_file(&test_file).unwrap();
    assert_eq!(book.title, "Test Book");
    assert_eq!(book.author, "Test Author");
    assert_eq!(book.chapter_count, 3);
    assert!(!book.has_media_overlays);

    // Cover PNG should be extracted and valid PNG magic bytes
    let cover_path = book.cover_file_path.as_ref().expect("cover should exist");
    let cover_bytes = std::fs::read(cover_path).unwrap();
    assert_eq!(&cover_bytes[0..8], &[137, 80, 78, 71, 13, 10, 26, 10]);

    // Importing identical bytes should deduplicate
    let book2 = engine.import_epub_file(&test_file).unwrap();
    assert_eq!(book.id, book2.id);
    assert_eq!(engine.list_books().len(), 1);

    let details = engine.open_book(&book.id).unwrap();
    assert_eq!(details.toc.len(), 3);
    assert_eq!(details.toc[0].title, "Capítulo 1");

    let ch2 = engine.get_chapter(&book.id, 1).unwrap();
    assert!(ch2.blocks.iter().any(|b| matches!(b.kind, BlockKind::ListItem { .. })));

    // Search across chapters
    let hits = engine.search_book(&book.id, "Vertical Paged", 10).unwrap();
    assert!(!hits.is_empty());
    assert_eq!(hits[0].chapter_index, 1);

    // Bookmarks & reading progress persistence
    let pos = engine.update_progress(&book.id, 1, 0, 0, 1, 0.5).unwrap();
    assert!((pos.overall_progress - 0.5).abs() < 0.01);

    let bm = engine
        .add_bookmark(
            &book.id,
            2,
            "Capítulo 3".into(),
            1,
            "marcadores y progreso".into(),
            "Nota".into(),
        )
        .unwrap();

    // Reload engine from disk
    let mut reloaded = LumenEngine::init(dir.path().join("data")).unwrap();
    let books = reloaded.list_books();
    assert_eq!(books.len(), 1);
    assert_eq!(books[0].position.chapter_index, 1);
    assert_eq!(books[0].bookmarks.len(), 1);
    assert_eq!(books[0].bookmarks[0].id, bm.id);

    // Playback plan in TTS mode
    let plan = reloaded.get_playback_plan(&book.id, 0, true).unwrap();
    assert_eq!(plan.mode, PlaybackMode::TtsReadAloud);
    assert!(plan.cues.len() >= 5);

    reloaded.delete_bookmark(&book.id, &bm.id).unwrap();
    assert_eq!(reloaded.list_books()[0].bookmarks.len(), 0);

    reloaded.delete_book(&book.id).unwrap();
    assert!(reloaded.list_books().is_empty());
}

#[test]
fn smil_media_overlay_and_ncx_parsing() {
    let dir = tempfile::tempdir().unwrap();
    let epub_path = dir.path().join("mo.epub");
    write_test_smil_epub(&epub_path);

    let mut engine = LumenEngine::init(dir.path().join("data")).unwrap();
    let book = engine.import_epub_file(&epub_path).unwrap();
    assert_eq!(book.title, "Audio Sync Book");
    assert!(book.has_media_overlays);

    let details = engine.open_book(&book.id).unwrap();
    assert_eq!(details.toc[0].title, "Opening Track");

    let ch = engine.get_chapter(&book.id, 0).unwrap();
    assert!(!ch.blocks.iter().any(|b| b.plain_text.contains("var bad")));
    assert!(!ch.blocks.iter().any(|b| b.plain_text.contains("color:red")));
    assert!(ch.blocks.iter().any(|b| b.plain_text.contains('—')));
    assert!(ch.blocks.iter().any(|b| b.plain_text.contains('’')));

    let plan = engine.get_playback_plan(&book.id, 0, true).unwrap();
    assert_eq!(plan.mode, PlaybackMode::MediaOverlay);
    assert_eq!(plan.cues.len(), 2);
    assert_eq!(plan.cues[0].element_id.as_deref(), Some("s1"));
    assert_eq!(plan.cues[0].clip_begin_ms, 0);
    assert_eq!(plan.cues[0].clip_end_ms, Some(3250));
    assert_eq!(plan.cues[0].audio_path.as_deref(), Some("EPUB/audio/ch1.wav"));
    assert_eq!(plan.cues[1].clip_begin_ms, 3250);
    assert_eq!(plan.cues[1].clip_end_ms, Some(7500));

    let cached_audio = engine
        .extract_resource_to_cache(&book.id, "EPUB/audio/ch1.wav")
        .unwrap();
    assert!(std::fs::read(cached_audio).unwrap().starts_with(b"RIFF"));

    let tts_plan = engine.get_playback_plan(&book.id, 0, false).unwrap();
    assert_eq!(tts_plan.mode, PlaybackMode::TtsReadAloud);
}

#[test]
fn smil_clock_and_sentence_splitter_edge_cases() {
    assert_eq!(parse_smil_clock_ms("00:01:23.450"), Some(83450));
    assert_eq!(parse_smil_clock_ms("02:15.5"), Some(135500));
    assert_eq!(parse_smil_clock_ms("4.2s"), Some(4200));
    assert_eq!(parse_smil_clock_ms("750ms"), Some(750));
    assert_eq!(parse_smil_clock_ms("1.5min"), Some(90000));
    assert_eq!(parse_smil_clock_ms("1h"), Some(3_600_000));
    assert_eq!(parse_smil_clock_ms("12.5"), Some(12500));

    let clips = parse_smil(
        r#"<smil><body><seq><par id="a"><text src="ch1.xhtml#p1"/><audio src="a.mp3" clipBegin="1s" clipEnd="3s"/></par></seq></body></smil>"#,
        "OEBPS/smil/ch1.smil",
    )
    .unwrap();
    assert_eq!(clips.len(), 1);
    assert_eq!(clips[0].text_path, "OEBPS/smil/ch1.xhtml");
    assert_eq!(clips[0].fragment_id.as_deref(), Some("p1"));

    let ch = parse_chapter_xhtml(
        r#"<html><body><p>Dr. Elena waited near Pier 3.14 for Mr. Hayes. Then she smiled!</p></body></html>"#,
        "ch.xhtml",
        0,
        "Chapter 1",
        false,
    );
    assert_eq!(ch.blocks[0].segments.len(), 2);
}

#[test]
fn settings_clamp_and_md3_theme_tokens_use_0b4674() {
    let mut s = ReaderSettings {
        line_spacing: 9.0,
        margin_horizontal_dp: -10.0,
        ui_transparency: 0.01,
        reader_bg_opacity: 5.0,
        page_turn_mode: PageTurnMode::VerticalPaged,
        backdrop_mode: BackdropMode::FrostedLight,
        ..Default::default()
    };
    s.clamp();
    assert!((s.line_spacing - 2.6).abs() < 0.001);
    assert!((s.margin_horizontal_dp - 0.0).abs() < 0.001);
    assert!((s.ui_transparency - 0.25).abs() < 0.001);
    assert!((s.reader_bg_opacity - 1.0).abs() < 0.001);

    let light = generate_theme_tokens(&s);
    assert!(!light.is_dark);
    assert_eq!(light.seed_hex, "#FF0B4674");
    assert_eq!(light.primary, "#FF0B4674");
    assert!(light.contrast_ratio_on_primary >= 4.5);

    s.backdrop_mode = BackdropMode::WallpaperTransparent;
    s.reader_bg_opacity = 0.5;
    s.ui_transparency = 0.6;
    let glass = generate_theme_tokens(&s);
    assert!(glass.is_dark);
    assert!(glass.use_wallpaper_backdrop);
    assert_eq!(glass.primary_container, "#FF0B4674");
    assert!(glass.contrast_ratio_on_primary >= 4.5);
    assert!(glass.reader_background.starts_with("#80"));
    assert!(glass.glass_surface.starts_with("#99"));
}

#[test]
fn favorites_and_custom_categories_persistence() {
    let dir = tempfile::tempdir().unwrap();
    let test_file = dir.path().join("book.epub");
    write_test_epub(&test_file);

    let mut engine = LumenEngine::init(dir.path().join("data")).unwrap();
    let book = engine.import_epub_file(&test_file).unwrap();
    assert!(!book.is_favorite);
    assert!(book.category_ids.is_empty());

    assert!(engine.toggle_favorite(&book.id).unwrap());
    assert!(engine.list_books()[0].is_favorite);
    assert!(!engine.toggle_favorite(&book.id).unwrap());
    assert!(engine.toggle_favorite(&book.id).unwrap());

    let c1 = engine.create_category("Ficción".into(), "#0B4674".into()).unwrap();
    let c2 = engine.create_category("Ensayo".into(), "#2D6A4F".into()).unwrap();
    assert!(engine.create_category("ficción".into(), "#0B4674".into()).is_err());

    let c2_renamed = engine
        .rename_category(&c2.id, "Ciencia y Ensayo".into(), "#1D5B79".into())
        .unwrap();
    assert_eq!(c2_renamed.name, "Ciencia y Ensayo");

    let assigned = engine
        .set_book_categories(&book.id, vec![c1.id.clone(), c2.id.clone(), "missing".into(), c1.id.clone()])
        .unwrap();
    assert_eq!(assigned, vec![c1.id.clone(), c2.id.clone()]);

    let mut reloaded = LumenEngine::init(dir.path().join("data")).unwrap();
    assert_eq!(reloaded.list_categories().len(), 2);
    assert!(reloaded.list_books()[0].is_favorite);
    assert_eq!(reloaded.list_books()[0].category_ids, vec![c1.id.clone(), c2.id.clone()]);

    reloaded.delete_category(&c1.id).unwrap();
    assert_eq!(reloaded.list_categories().len(), 1);
    assert_eq!(reloaded.list_books()[0].category_ids, vec![c2.id.clone()]);
}

#[test]
fn menu_customization_and_contrast_tokens() {
    let mut s = ReaderSettings::default();
    assert!(!s.hide_navigation_bar);
    assert!(s.keep_screen_on);

    // Dark theme default must yield light readable menu text
    let dark_tokens = generate_theme_tokens(&s);
    assert!(dark_tokens.menu_is_dark);
    assert_eq!(dark_tokens.menu_text, "#FFF0F5FA");
    assert_eq!(dark_tokens.on_surface, "#FFF0F5FA");

    // Light theme with dark custom tint (#0B4674) must auto-switch to light menu text
    s.backdrop_mode = BackdropMode::CrispPaper;
    s.menu_bg_tint_hex = "#0B4674".into();
    let tinted = generate_theme_tokens(&s);
    assert!(tinted.menu_is_dark);
    assert_eq!(tinted.menu_text, "#FFF0F5FA");

    // Dark theme with white custom tint must auto-switch to dark menu text
    s.backdrop_mode = BackdropMode::OledDark;
    s.menu_bg_tint_hex = "#FFFFFF".into();
    s.menu_bg_opacity = 5.0;
    s.menu_corner_radius_dp = 100.0;
    s.menu_border_opacity = -1.0;
    s.clamp();
    assert!((s.menu_bg_opacity - 1.0).abs() < 0.001);
    assert!((s.menu_corner_radius_dp - 32.0).abs() < 0.001);
    assert!((s.menu_border_opacity - 0.0).abs() < 0.001);
    let light_menu = generate_theme_tokens(&s);
    assert!(!light_menu.menu_is_dark);
    assert_eq!(light_menu.menu_text, "#FF0E1D2B");

    // Explicit menu text override
    s.menu_text_color_hex = "#D7E8F8".into();
    s.clamp();
    let custom_text = generate_theme_tokens(&s);
    assert_eq!(custom_text.menu_text, "#FFD7E8F8");
}

#[test]
fn cbz_and_pdf_import_lifecycle() {
    let dir = tempfile::tempdir().unwrap();
    let mut engine = LumenEngine::init(dir.path().join("data")).unwrap();

    // Build a CBZ archive with ComicInfo.xml and unsorted pages (page_10 before page_2)
    let cbz_path = dir.path().join("mi_comic.cbz");
    {
        let f = File::create(&cbz_path).unwrap();
        let mut zip = ZipWriter::new(f);
        let stored = SimpleFileOptions::default().compression_method(CompressionMethod::Stored);
        zip.start_file("ComicInfo.xml", stored).unwrap();
        zip.write_all(
            r#"<ComicInfo><Title>Aventuras Marinas</Title><Writer>Elena Sol</Writer><LanguageISO>es</LanguageISO></ComicInfo>"#
                .as_bytes(),
        )
        .unwrap();
        zip.start_file("page_10.png", stored).unwrap();
        zip.write_all(TINY_PNG).unwrap();
        zip.start_file("page_2.png", stored).unwrap();
        zip.write_all(TINY_PNG).unwrap();
        zip.start_file("page_1.png", stored).unwrap();
        zip.write_all(TINY_PNG).unwrap();
        zip.finish().unwrap();
    }

    let cbz_bytes = std::fs::read(&cbz_path).unwrap();
    let comic = engine.import_epub_bytes(&cbz_bytes, Some("mi_comic.cbz")).unwrap();
    assert_eq!(comic.format, BookFormat::Cbz);
    assert_eq!(comic.title, "Aventuras Marinas");
    assert_eq!(comic.author, "Elena Sol");
    assert_eq!(comic.chapter_count, 3);
    assert!(comic.cover_file_path.is_some());

    let comic_details = engine.open_book(&comic.id).unwrap();
    assert_eq!(comic_details.toc.len(), 3);
    assert_eq!(comic_details.toc[0].title, "Página 1");
    let page_bytes = engine.read_comic_page_bytes(&comic.id, 1).unwrap();
    assert!(page_bytes.starts_with(&[137, 80, 78, 71]));

    // Minimal valid-header PDF
    let pdf_bytes = b"%PDF-1.4\n1 0 obj << /Title (Guia de Prueba) /Count 5 >> endobj\n%%EOF";
    let pdf_book = engine.import_epub_bytes(pdf_bytes, Some("guia.pdf")).unwrap();
    assert_eq!(pdf_book.format, BookFormat::Pdf);
    assert_eq!(pdf_book.title, "Guia de Prueba");
    assert_eq!(pdf_book.chapter_count, 5);

    let updated = engine
        .update_book_external_meta(&pdf_book.id, 12, None)
        .unwrap();
    assert_eq!(updated.chapter_count, 12);
    let pdf_details = engine.open_book(&pdf_book.id).unwrap();
    assert_eq!(pdf_details.toc.len(), 12);
}

#[test]
fn web_repository_rewrite_and_parsing() {
    assert_eq!(
        rewrite_repo_fetch_url("https://github.com/octocat/gallery"),
        "https://api.github.com/repos/octocat/gallery/contents"
    );
    assert_eq!(
        rewrite_repo_fetch_url("https://github.com/octocat/gallery/tree/main/imgs"),
        "https://api.github.com/repos/octocat/gallery/contents/imgs?ref=main"
    );

    // GitHub Contents JSON
    let gh_json = r#"[
        {"name": "page_10.jpg", "type": "file", "download_url": "https://raw.githubusercontent.com/u/r/main/page_10.jpg"},
        {"name": "page_2.jpg", "type": "file", "download_url": "https://raw.githubusercontent.com/u/r/main/page_2.jpg"},
        {"name": "README.md", "type": "file", "download_url": "https://raw.githubusercontent.com/u/r/main/README.md"},
        {"name": "book.pdf", "type": "file", "download_url": "https://raw.githubusercontent.com/u/r/main/book.pdf"}
    ]"#;
    let parsed_gh = parse_web_repository_payload(
        "https://github.com/u/r",
        "https://api.github.com/repos/u/r/contents",
        gh_json,
        "application/json",
    );
    assert_eq!(parsed_gh.image_urls.len(), 2);
    assert!(parsed_gh.image_urls[0].ends_with("page_2.jpg"));
    assert!(parsed_gh.image_urls[1].ends_with("page_10.jpg"));
    assert_eq!(parsed_gh.document_urls.len(), 1);
    assert!(parsed_gh.document_urls[0].ends_with("book.pdf"));

    // HTML gallery with relative image paths and favicon ignored
    let html = r#"<html><head><title>Mi Galería</title><link rel="icon" href="/favicon.ico"/></head>
    <body>
      <img src="img/10.png" alt="10"/>
      <img src="img/2.png" alt="2"/>
      <a href="img/1.jpg">Page 1</a>
      <img src="data:image/png;base64,AAAA"/>
    </body></html>"#;
    let parsed_html = parse_web_repository_payload(
        "https://example.com/album/index.html",
        "https://example.com/album/index.html",
        html,
        "text/html",
    );
    assert_eq!(parsed_html.title, "Mi Galería");
    assert_eq!(parsed_html.image_urls.len(), 3);
    assert_eq!(parsed_html.image_urls[0], "https://example.com/album/img/1.jpg");
    assert_eq!(parsed_html.image_urls[1], "https://example.com/album/img/2.png");
    assert_eq!(parsed_html.image_urls[2], "https://example.com/album/img/10.png");

    // Direct image URL
    let parsed_img = parse_web_repository_payload(
        "https://example.com/posters/ocean.webp",
        "https://example.com/posters/ocean.webp",
        "",
        "image/webp",
    );
    assert_eq!(parsed_img.image_urls, vec!["https://example.com/posters/ocean.webp"]);

    // Import web gallery into engine
    let dir = tempfile::tempdir().unwrap();
    let mut engine = LumenEngine::init(dir.path().join("data")).unwrap();
    let (book, listing) = engine
        .import_web_gallery(
            "https://github.com/u/r",
            "https://api.github.com/repos/u/r/contents",
            gh_json,
            "application/json",
            None,
        )
        .unwrap();
    assert_eq!(book.format, BookFormat::WebGallery);
    assert_eq!(book.chapter_count, 2);
    assert_eq!(book.page_urls.len(), 2);
    assert_eq!(listing.document_urls.len(), 1);
}

#[test]
fn category_reorder_and_last_filter_setting_persistence() {
    let dir = tempfile::tempdir().unwrap();
    let mut engine = LumenEngine::init(dir.path().join("data")).unwrap();

    let c1 = engine.create_category("Manga".into(), "#0B4674".into()).unwrap();
    let c2 = engine.create_category("Novelas".into(), "#2D6A4F".into()).unwrap();
    let c3 = engine.create_category("Cómics".into(), "#8C2F39".into()).unwrap();

    let reordered = engine
        .reorder_categories(vec![c3.id.clone(), c1.id.clone(), c2.id.clone()])
        .unwrap();
    assert_eq!(
        reordered.iter().map(|c| c.id.as_str()).collect::<Vec<_>>(),
        vec![c3.id.as_str(), c1.id.as_str(), c2.id.as_str()]
    );

    let mut s = engine.get_settings().clone();
    s.last_library_filter = format!("cat:{}", c3.id);
    engine.save_settings(s).unwrap();

    let reloaded = LumenEngine::init(dir.path().join("data")).unwrap();
    assert_eq!(
        reloaded.list_categories().iter().map(|c| c.id.as_str()).collect::<Vec<_>>(),
        vec![c3.id.as_str(), c1.id.as_str(), c2.id.as_str()]
    );
    assert_eq!(reloaded.get_settings().last_library_filter, format!("cat:{}", c3.id));
}

fn pb_varint(buf: &mut Vec<u8>, mut value: u64) {
    loop {
        if value < 0x80 {
            buf.push(value as u8);
            break;
        }
        buf.push(((value as u8) & 0x7f) | 0x80);
        value >>= 7;
    }
}

fn pb_string(buf: &mut Vec<u8>, field: u32, s: &str) {
    pb_varint(buf, ((field as u64) << 3) | 2);
    pb_varint(buf, s.len() as u64);
    buf.extend_from_slice(s.as_bytes());
}

fn pb_bytes(buf: &mut Vec<u8>, field: u32, payload: &[u8]) {
    pb_varint(buf, ((field as u64) << 3) | 2);
    pb_varint(buf, payload.len() as u64);
    buf.extend_from_slice(payload);
}

fn pb_int64(buf: &mut Vec<u8>, field: u32, value: i64) {
    pb_varint(buf, ((field as u64) << 3) | 0);
    pb_varint(buf, value as u64);
}

fn gzip_bytes(raw: &[u8]) -> Vec<u8> {
    let mut enc = flate2::write::GzEncoder::new(Vec::new(), flate2::Compression::default());
    enc.write_all(raw).unwrap();
    enc.finish().unwrap()
}

#[test]
fn keiyoushi_proto3_gzip_decoder_and_cache_safety() {
    use lumen_core::{ContentWarning, KeiyoushiDecodeOutcome};

    let big_pos_id: i64 = 8_392_019_485_736_281_921; // > 2^53
    let big_neg_id: i64 = -7_394_857_392_847_563_829; // negative int64

    let mut src1 = Vec::new();
    pb_int64(&mut src1, 1, big_pos_id);
    pb_string(&mut src1, 2, "Fuente ES");
    pb_string(&mut src1, 3, "es");
    pb_string(&mut src1, 4, "https://example.org/es");
    pb_string(&mut src1, 5, "https://mirror.example.org/es");
    pb_string(&mut src1, 7, "Nota de prueba");
    // Unknown wire-type 5 (fixed32) field 999 to verify unknown fields are skipped cleanly
    pb_varint(&mut src1, (999u64 << 3) | 5);
    src1.extend_from_slice(&[1, 2, 3, 4]);

    let mut src2 = Vec::new();
    pb_int64(&mut src2, 1, big_neg_id);
    pb_string(&mut src2, 2, "Source EN");
    pb_string(&mut src2, 3, "en");
    pb_string(&mut src2, 4, "https://example.org/en");

    let mut res = Vec::new();
    pb_string(&mut res, 1, "https://cdn.example.org/ext.apk");
    pb_string(&mut res, 2, "https://cdn.example.org/ext.png");
    pb_string(&mut res, 501, "https://cdn.example.org/ext.jar"); // field 501 divergence

    let mut ext = Vec::new();
    pb_string(&mut ext, 1, "Ejemplo Reader");
    pb_string(&mut ext, 2, "eu.ejemplo.ext");
    pb_bytes(&mut ext, 3, &res);
    pb_string(&mut ext, 4, "1.6");
    pb_int64(&mut ext, 5, 1042);
    pb_string(&mut ext, 6, "1.4.2");
    pb_int64(&mut ext, 7, 1); // CONTENT_WARNING_SAFE
    pb_bytes(&mut ext, 8, &src1);
    pb_bytes(&mut ext, 8, &src2);

    let mut ext_list = Vec::new();
    pb_bytes(&mut ext_list, 1, &ext);

    let mut contact = Vec::new();
    pb_string(&mut contact, 1, "https://keiyoushi.example");
    pb_string(&mut contact, 2, "https://discord.example/invite");

    // 1. Inline extensionList (field 101) inside gzipped Index
    let mut index_inline = Vec::new();
    pb_string(&mut index_inline, 1, "Catálogo Test");
    pb_string(&mut index_inline, 2, "TEST");
    pb_string(&mut index_inline, 3, "ABCDEF0123456789");
    pb_bytes(&mut index_inline, 4, &contact);
    pb_string(&mut index_inline, 5, "https://cdn.example.org/repo.png");
    pb_bytes(&mut index_inline, 101, &ext_list);

    let gz_inline = gzip_bytes(&index_inline);
    assert_eq!(&gz_inline[0..2], &[0x1f, 0x8b]);

    let dir = tempfile::tempdir().unwrap();
    let engine = LumenEngine::init(dir.path().join("data")).unwrap();
    let url = "https://example.org/repo/index.pb";

    let outcome = engine
        .import_keiyoushi_catalog(url, url, &gz_inline, None)
        .unwrap();
    let KeiyoushiDecodeOutcome::Ready { catalog } = outcome else {
        panic!("Expected Ready catalog");
    };
    assert_eq!(catalog.name, "Catálogo Test");
    assert_eq!(catalog.badge_label, "TEST");
    assert_eq!(catalog.signing_key, "ABCDEF0123456789");
    assert_eq!(catalog.icon_url.as_deref(), Some("https://cdn.example.org/repo.png"));
    assert_eq!(catalog.contact.website, "https://keiyoushi.example");
    assert_eq!(catalog.extensions.len(), 1);
    let e = &catalog.extensions[0];
    assert_eq!(e.version_code, 1042);
    assert_eq!(e.extension_lib, "1.6");
    assert_eq!(e.content_warning, ContentWarning::Safe);
    assert_eq!(e.resources.jar_url, "https://cdn.example.org/ext.jar");
    assert_eq!(e.sources.len(), 2);
    assert_eq!(e.sources[0].id, big_pos_id.to_string());
    assert_eq!(e.sources[1].id, big_neg_id.to_string());
    assert_eq!(e.sources[0].mirror_urls, vec!["https://mirror.example.org/es"]);
    assert_eq!(e.sources[0].message.as_deref(), Some("Nota de prueba"));

    // 2. Corrupt update MUST fail and preserve the previous local cache
    assert!(engine
        .import_keiyoushi_catalog(url, url, b"\x1f\x8bnot-valid-gzip", None)
        .is_err());
    let cached = engine.load_keiyoushi_catalog(url).unwrap();
    assert_eq!(cached.extensions.len(), 1);
    assert_eq!(cached.extensions[0].sources[0].id, big_pos_id.to_string());

    // 3. External extensionListUrl (field 102) triggers NeedExtensionList then succeeds when attached
    let mut index_remote = Vec::new();
    pb_string(&mut index_remote, 1, "Catálogo Remoto");
    pb_string(&mut index_remote, 102, "https://example.org/repo/extensions.pb");

    let need = engine
        .import_keiyoushi_catalog(
            "https://example.org/remote/index.pb",
            "https://example.org/remote/index.pb",
            &gzip_bytes(&index_remote),
            None,
        )
        .unwrap();
    assert_eq!(
        need,
        KeiyoushiDecodeOutcome::NeedExtensionList {
            extension_list_url: "https://example.org/repo/extensions.pb".to_string()
        }
    );

    let ready_remote = engine
        .import_keiyoushi_catalog(
            "https://example.org/remote/index.pb",
            "https://example.org/remote/index.pb",
            &gzip_bytes(&index_remote),
            Some(&gzip_bytes(&ext_list)),
        )
        .unwrap();
    let KeiyoushiDecodeOutcome::Ready { catalog: remote_cat } = ready_remote else {
        panic!("Expected Ready remote catalog");
    };
    assert_eq!(remote_cat.extensions.len(), 1);
    assert_eq!(engine.list_keiyoushi_catalogs().len(), 2);
}
