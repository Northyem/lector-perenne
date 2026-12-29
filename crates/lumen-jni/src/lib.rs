use std::sync::{Mutex, OnceLock};

use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jboolean, jfloat, jint, jbyteArray, jstring};
use jni::JNIEnv;
use lumen_core::{LumenEngine, ReaderSettings};
use serde::Serialize;

static ENGINE: OnceLock<Mutex<Option<LumenEngine>>> = OnceLock::new();

fn engine_slot() -> &'static Mutex<Option<LumenEngine>> {
    ENGINE.get_or_init(|| Mutex::new(None))
}

#[derive(Serialize)]
struct ApiResponse<T: Serialize> {
    ok: bool,
    data: Option<T>,
    error: Option<String>,
}

fn ok_json<T: Serialize>(data: T) -> String {
    serde_json::to_string(&ApiResponse {
        ok: true,
        data: Some(data),
        error: None,
    })
    .unwrap_or_else(|e| err_json(&e.to_string()))
}

fn err_json(msg: &str) -> String {
    serde_json::to_string(&ApiResponse::<()> {
        ok: false,
        data: None,
        error: Some(msg.to_string()),
    })
    .unwrap_or_else(|_| r#"{"ok":false,"error":"serialization error"}"#.to_string())
}

fn to_jstring(env: &mut JNIEnv, value: String) -> jstring {
    env.new_string(value)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn get_string(env: &mut JNIEnv, input: &JString) -> Result<String, String> {
    env.get_string(input)
        .map(|s| s.into())
        .map_err(|e| format!("JNI string error: {e}"))
}

fn with_engine<F, T>(f: F) -> String
where
    F: FnOnce(&mut LumenEngine) -> lumen_core::Result<T>,
    T: Serialize,
{
    let mut guard = match engine_slot().lock() {
        Ok(g) => g,
        Err(_) => return err_json("Engine lock poisoned"),
    };
    let Some(engine) = guard.as_mut() else {
        return err_json("Engine not initialized");
    };
    match f(engine) {
        Ok(val) => ok_json(val),
        Err(err) => err_json(&err.to_string()),
    }
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeInit(
    mut env: JNIEnv,
    _class: JClass,
    data_dir: JString,
) -> jstring {
    let dir = match get_string(&mut env, &data_dir) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };

    match LumenEngine::init(&dir) {
        Ok(eng) => {
            let count = eng.list_books().len();
            if let Ok(mut guard) = engine_slot().lock() {
                *guard = Some(eng);
                to_jstring(&mut env, ok_json(count))
            } else {
                to_jstring(&mut env, err_json("Failed to acquire engine lock"))
            }
        }
        Err(e) => to_jstring(&mut env, err_json(&e.to_string())),
    }
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeListBooks(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = with_engine(|eng| Ok(eng.list_books()));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeImportEpubBytes(
    mut env: JNIEnv,
    _class: JClass,
    bytes: JByteArray,
    hint_name: JString,
) -> jstring {
    let hint = get_string(&mut env, &hint_name).ok();
    let raw = match env.convert_byte_array(&bytes) {
        Ok(b) => b,
        Err(e) => return to_jstring(&mut env, err_json(&format!("Byte array error: {e}"))),
    };
    let json = with_engine(|eng| eng.import_epub_bytes(&raw, hint.as_deref()));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeDeleteBook(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let json = with_engine(|eng| {
        eng.delete_book(&id)?;
        Ok(true)
    });
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeOpenBook(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let json = with_engine(|eng| eng.open_book(&id));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeGetChapter(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    chapter_index: jint,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let idx = chapter_index.max(0) as usize;
    let json = with_engine(|eng| eng.get_chapter(&id, idx));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeGetPlaybackPlan(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    chapter_index: jint,
    prefer_media_overlay: jboolean,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let idx = chapter_index.max(0) as usize;
    let prefer = prefer_media_overlay != 0;
    let json = with_engine(|eng| eng.get_playback_plan(&id, idx, prefer));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeReadResourceBytes(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    resource_path: JString,
) -> jbyteArray {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(_) => return std::ptr::null_mut(),
    };
    let path = match get_string(&mut env, &resource_path) {
        Ok(s) => s,
        Err(_) => return std::ptr::null_mut(),
    };

    let bytes = {
        let Ok(mut guard) = engine_slot().lock() else {
            return std::ptr::null_mut();
        };
        let Some(eng) = guard.as_mut() else {
            return std::ptr::null_mut();
        };
        eng.read_resource_bytes(&id, &path).ok()
    };

    match bytes {
        Some(data) => env
            .byte_array_from_slice(&data)
            .map(|arr| arr.into_raw())
            .unwrap_or(std::ptr::null_mut()),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeExtractResourceToCache(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    resource_path: JString,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let path = match get_string(&mut env, &resource_path) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let json = with_engine(|eng| eng.extract_resource_to_cache(&id, &path));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeSearchBook(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    query: JString,
    max_results: jint,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let q = match get_string(&mut env, &query) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let limit = max_results.clamp(1, 200) as usize;
    let json = with_engine(|eng| eng.search_book(&id, &q, limit));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeUpdateProgress(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    chapter_index: jint,
    block_index: jint,
    segment_index: jint,
    page_index: jint,
    scroll_fraction: jfloat,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let json = with_engine(|eng| {
        eng.update_progress(
            &id,
            chapter_index.max(0) as usize,
            block_index.max(0) as usize,
            segment_index.max(0) as usize,
            page_index.max(0) as usize,
            scroll_fraction,
        )
    });
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeAddBookmark(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    chapter_index: jint,
    chapter_title: JString,
    block_index: jint,
    excerpt: JString,
    note: JString,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let title = get_string(&mut env, &chapter_title).unwrap_or_default();
    let ex = get_string(&mut env, &excerpt).unwrap_or_default();
    let nt = get_string(&mut env, &note).unwrap_or_default();
    let json = with_engine(|eng| {
        eng.add_bookmark(
            &id,
            chapter_index.max(0) as usize,
            title,
            block_index.max(0) as usize,
            ex,
            nt,
        )
    });
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeDeleteBookmark(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    bookmark_id: JString,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let bm = match get_string(&mut env, &bookmark_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let json = with_engine(|eng| {
        eng.delete_bookmark(&id, &bm)?;
        Ok(true)
    });
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeGetSettings(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = with_engine(|eng| Ok(eng.get_settings().clone()));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeSaveSettings(
    mut env: JNIEnv,
    _class: JClass,
    settings_json: JString,
) -> jstring {
    let raw = match get_string(&mut env, &settings_json) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let parsed: ReaderSettings = match serde_json::from_str(&raw) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&format!("Invalid settings JSON: {e}"))),
    };
    let json = with_engine(|eng| eng.save_settings(parsed));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeApplyPreset(
    mut env: JNIEnv,
    _class: JClass,
    preset: JString,
) -> jstring {
    let name = match get_string(&mut env, &preset) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let json = with_engine(|eng| eng.apply_preset(&name));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeGetThemeTokens(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = with_engine(|eng| Ok(eng.get_theme_tokens()));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeToggleFavorite(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let json = with_engine(|eng| eng.toggle_favorite(&id));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeListCategories(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = with_engine(|eng| Ok(eng.list_categories()));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeCreateCategory(
    mut env: JNIEnv,
    _class: JClass,
    name: JString,
    color_hex: JString,
) -> jstring {
    let cat_name = match get_string(&mut env, &name) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let color = get_string(&mut env, &color_hex).unwrap_or_else(|_| "#0B4674".to_string());
    let json = with_engine(|eng| eng.create_category(cat_name, color));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeRenameCategory(
    mut env: JNIEnv,
    _class: JClass,
    category_id: JString,
    new_name: JString,
    new_color_hex: JString,
) -> jstring {
    let id = match get_string(&mut env, &category_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let name = match get_string(&mut env, &new_name) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let color = get_string(&mut env, &new_color_hex).unwrap_or_else(|_| "#0B4674".to_string());
    let json = with_engine(|eng| eng.rename_category(&id, name, color));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeDeleteCategory(
    mut env: JNIEnv,
    _class: JClass,
    category_id: JString,
) -> jstring {
    let id = match get_string(&mut env, &category_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let json = with_engine(|eng| {
        eng.delete_category(&id)?;
        Ok(true)
    });
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeSetBookCategories(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    category_ids_json: JString,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let raw_ids = match get_string(&mut env, &category_ids_json) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let ids: Vec<String> = match serde_json::from_str(&raw_ids) {
        Ok(v) => v,
        Err(e) => return to_jstring(&mut env, err_json(&format!("JSON de categorías inválido: {e}"))),
    };
    let json = with_engine(|eng| eng.set_book_categories(&id, ids));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeReadComicPageBytes(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    page_index: jint,
) -> jbyteArray {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(_) => return std::ptr::null_mut(),
    };
    let idx = page_index.max(0) as usize;
    let bytes = {
        let Ok(guard) = engine_slot().lock() else {
            return std::ptr::null_mut();
        };
        let Some(eng) = guard.as_ref() else {
            return std::ptr::null_mut();
        };
        eng.read_comic_page_bytes(&id, idx).ok()
    };

    match bytes {
        Some(data) => env
            .byte_array_from_slice(&data)
            .map(|arr| arr.into_raw())
            .unwrap_or(std::ptr::null_mut()),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeRewriteRepoFetchUrl(
    mut env: JNIEnv,
    _class: JClass,
    raw_url: JString,
) -> jstring {
    let url = match get_string(&mut env, &raw_url) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let rewritten = lumen_core::rewrite_repo_fetch_url(&url);
    to_jstring(&mut env, ok_json(rewritten))
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeImportWebGallery(
    mut env: JNIEnv,
    _class: JClass,
    source_url: JString,
    fetch_url: JString,
    body: JString,
    content_type: JString,
    title_override: JString,
) -> jstring {
    let src = match get_string(&mut env, &source_url) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let f_url = get_string(&mut env, &fetch_url).unwrap_or_else(|_| src.clone());
    let payload = match get_string(&mut env, &body) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let ct = get_string(&mut env, &content_type).unwrap_or_default();
    let title = get_string(&mut env, &title_override).ok();
    let json = with_engine(|eng| {
        let (book, listing) = eng.import_web_gallery(&src, &f_url, &payload, &ct, title.as_deref())?;
        Ok(serde_json::json!({
            "book": book,
            "document_urls": listing.document_urls,
        }))
    });
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeUpdateBookExternalMeta(
    mut env: JNIEnv,
    _class: JClass,
    book_id: JString,
    page_count: jint,
    cover_file_path: JString,
) -> jstring {
    let id = match get_string(&mut env, &book_id) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let cover = get_string(&mut env, &cover_file_path).ok();
    let json = with_engine(|eng| eng.update_book_external_meta(&id, page_count.max(0) as usize, cover));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeReorderCategories(
    mut env: JNIEnv,
    _class: JClass,
    category_ids_json: JString,
) -> jstring {
    let raw_ids = match get_string(&mut env, &category_ids_json) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let ids: Vec<String> = match serde_json::from_str(&raw_ids) {
        Ok(v) => v,
        Err(e) => return to_jstring(&mut env, err_json(&format!("JSON de orden inválido: {e}"))),
    };
    let json = with_engine(|eng| eng.reorder_categories(ids));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeImportKeiyoushiBytes(
    mut env: JNIEnv,
    _class: JClass,
    source_url: JString,
    fetch_url: JString,
    index_bytes: jni::objects::JByteArray,
    ext_list_bytes: jni::objects::JByteArray,
) -> jstring {
    let src = match get_string(&mut env, &source_url) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let f_url = get_string(&mut env, &fetch_url).unwrap_or_else(|_| src.clone());
    let raw_index = match env.convert_byte_array(&index_bytes) {
        Ok(b) => b,
        Err(e) => return to_jstring(&mut env, err_json(&format!("Error al leer índice binario: {e}"))),
    };
    let raw_ext_list = if ext_list_bytes.is_null() {
        None
    } else {
        match env.convert_byte_array(&ext_list_bytes) {
            Ok(b) if !b.is_empty() => Some(b),
            Ok(_) => None,
            Err(e) => {
                return to_jstring(&mut env, err_json(&format!("Error al leer lista de extensiones: {e}")))
            }
        }
    };
    let json = with_engine(|eng| {
        eng.import_keiyoushi_catalog(&src, &f_url, &raw_index, raw_ext_list.as_deref())
    });
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeListKeiyoushiCatalogs(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = with_engine(|eng| Ok(eng.list_keiyoushi_catalogs()));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeLoadKeiyoushiCatalog(
    mut env: JNIEnv,
    _class: JClass,
    source_url: JString,
) -> jstring {
    let src = match get_string(&mut env, &source_url) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let json = with_engine(|eng| eng.load_keiyoushi_catalog(&src));
    to_jstring(&mut env, json)
}

#[no_mangle]
pub extern "system" fn Java_app_lumen_epubreader_bridge_LumenBridge_nativeDeleteKeiyoushiCatalog(
    mut env: JNIEnv,
    _class: JClass,
    source_url: JString,
) -> jstring {
    let src = match get_string(&mut env, &source_url) {
        Ok(s) => s,
        Err(e) => return to_jstring(&mut env, err_json(&e)),
    };
    let json = with_engine(|eng| {
        eng.delete_keiyoushi_catalog(&src)?;
        Ok(true)
    });
    to_jstring(&mut env, json)
}
