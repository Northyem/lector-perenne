use std::io::Read;

use flate2::read::GzDecoder;
use serde::{Deserialize, Serialize};

use crate::error::{LumenError, Result};
use crate::library::now_epoch;

/// Safety cap for decompressed protobuf payloads (32 MiB).
pub const MAX_DECOMPRESSED_PROTO_BYTES: usize = 32 * 1024 * 1024;
const MAX_PROTO_DEPTH: usize = 16;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ContentWarning {
    Unspecified,
    Safe,
    Mixed,
    Nsfw,
}

impl Default for ContentWarning {
    fn default() -> Self {
        Self::Unspecified
    }
}

impl ContentWarning {
    fn from_proto(val: u64) -> Self {
        match val {
            1 => Self::Safe,
            2 => Self::Mixed,
            3 => Self::Nsfw,
            _ => Self::Unspecified,
        }
    }
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct KeiyoushiContact {
    pub website: String,
    pub discord: Option<String>,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct KeiyoushiResources {
    pub apk_url: String,
    pub icon_url: String,
    pub jar_url: String,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct KeiyoushiSource {
    /// Stored as exact signed int64 decimal string so 64-bit IDs never lose precision.
    pub id: String,
    pub name: String,
    pub language: String,
    pub home_url: String,
    pub mirror_urls: Vec<String>,
    pub message: Option<String>,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct KeiyoushiExtension {
    pub name: String,
    pub package_name: String,
    pub resources: KeiyoushiResources,
    pub extension_lib: String,
    pub version_code: i64,
    pub version_name: String,
    pub content_warning: ContentWarning,
    pub sources: Vec<KeiyoushiSource>,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct KeiyoushiCatalog {
    pub source_url: String,
    pub fetch_url: String,
    pub fetched_at_epoch: u64,
    pub name: String,
    pub badge_label: String,
    pub signing_key: String,
    pub contact: KeiyoushiContact,
    pub icon_url: Option<String>,
    pub extensions: Vec<KeiyoushiExtension>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct KeiyoushiCatalogSummary {
    pub source_url: String,
    pub name: String,
    pub badge_label: String,
    pub signing_key: String,
    pub icon_url: Option<String>,
    pub extension_count: usize,
    pub source_count: usize,
    pub fetched_at_epoch: u64,
}

impl From<&KeiyoushiCatalog> for KeiyoushiCatalogSummary {
    fn from(cat: &KeiyoushiCatalog) -> Self {
        Self {
            source_url: cat.source_url.clone(),
            name: cat.name.clone(),
            badge_label: cat.badge_label.clone(),
            signing_key: cat.signing_key.clone(),
            icon_url: cat.icon_url.clone(),
            extension_count: cat.extensions.len(),
            source_count: cat.extensions.iter().map(|e| e.sources.len()).sum(),
            fetched_at_epoch: cat.fetched_at_epoch,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "status", rename_all = "snake_case")]
pub enum KeiyoushiDecodeOutcome {
    Ready {
        catalog: KeiyoushiCatalog,
    },
    NeedExtensionList {
        extension_list_url: String,
    },
}

/// Checks for the gzip magic header (`1f 8b`).
pub fn is_gzip(bytes: &[u8]) -> bool {
    bytes.len() >= 2 && bytes[0] == 0x1f && bytes[1] == 0x8b
}

/// Decompresses gzip payloads with a strict upper bound to prevent decompression bombs.
pub fn maybe_decompress_gzip(bytes: &[u8], max_bytes: usize) -> Result<Vec<u8>> {
    if !is_gzip(bytes) {
        if bytes.len() > max_bytes {
            return Err(LumenError::InvalidArgument(
                "El índice protobuf supera el límite de tamaño permitido".to_string(),
            ));
        }
        return Ok(bytes.to_vec());
    }
    let decoder = GzDecoder::new(bytes);
    let mut limited = decoder.take(max_bytes as u64 + 1);
    let mut out = Vec::new();
    limited.read_to_end(&mut out).map_err(|e| {
        LumenError::InvalidArgument(format!("No se pudo descomprimir gzip del índice: {e}"))
    })?;
    if out.len() > max_bytes {
        return Err(LumenError::InvalidArgument(
            "El índice descomprimido supera el límite de seguridad permitido".to_string(),
        ));
    }
    Ok(out)
}

/// Decodes a Keiyoushi/Mihon `Index` protobuf payload (raw or gzip-compressed),
/// optionally attaching a separately fetched `ExtensionList` payload.
pub fn decode_keiyoushi_catalog(
    source_url: &str,
    fetch_url: &str,
    index_bytes: &[u8],
    ext_list_bytes: Option<&[u8]>,
) -> Result<KeiyoushiDecodeOutcome> {
    let raw_index = maybe_decompress_gzip(index_bytes, MAX_DECOMPRESSED_PROTO_BYTES)?;
    let (mut catalog, ext_list_url) = parse_index_message(&raw_index)?;
    catalog.source_url = source_url.trim().to_string();
    catalog.fetch_url = fetch_url.trim().to_string();
    catalog.fetched_at_epoch = now_epoch();

    if let Some(list_bytes) = ext_list_bytes {
        let raw_list = maybe_decompress_gzip(list_bytes, MAX_DECOMPRESSED_PROTO_BYTES)?;
        catalog.extensions = parse_extension_list_message(&raw_list, 0)?;
    } else if let Some(url) = ext_list_url {
        if !url.trim().is_empty() && catalog.extensions.is_empty() {
            return Ok(KeiyoushiDecodeOutcome::NeedExtensionList {
                extension_list_url: url,
            });
        }
    }

    if catalog.extensions.is_empty() {
        return Err(LumenError::InvalidArgument(
            "El índice se decodificó sin extensiones válidas".to_string(),
        ));
    }

    if catalog.name.trim().is_empty() {
        catalog.name = "Catálogo de extensiones".to_string();
    }

    Ok(KeiyoushiDecodeOutcome::Ready { catalog })
}

struct ProtoReader<'a> {
    buf: &'a [u8],
    pos: usize,
}

impl<'a> ProtoReader<'a> {
    fn new(buf: &'a [u8]) -> Self {
        Self { buf, pos: 0 }
    }

    fn is_eof(&self) -> bool {
        self.pos >= self.buf.len()
    }

    fn read_varint(&mut self) -> Result<u64> {
        let mut result: u64 = 0;
        let mut shift = 0u32;
        for _ in 0..10 {
            if self.pos >= self.buf.len() {
                return Err(LumenError::InvalidArgument(
                    "Protobuf truncado al leer varint".to_string(),
                ));
            }
            let b = self.buf[self.pos];
            self.pos += 1;
            let low = (b & 0x7f) as u64;
            if shift == 63 && low > 1 {
                return Err(LumenError::InvalidArgument(
                    "Varint protobuf desbordado".to_string(),
                ));
            }
            result |= low << shift;
            if b & 0x80 == 0 {
                return Ok(result);
            }
            shift += 7;
        }
        Err(LumenError::InvalidArgument(
            "Varint protobuf demasiado largo".to_string(),
        ))
    }

    fn read_tag(&mut self) -> Result<(u32, u8)> {
        let tag = self.read_varint()?;
        let field_number = (tag >> 3) as u32;
        let wire_type = (tag & 0x07) as u8;
        if field_number == 0 {
            return Err(LumenError::InvalidArgument(
                "Número de campo protobuf inválido (0)".to_string(),
            ));
        }
        Ok((field_number, wire_type))
    }

    fn read_bytes(&mut self) -> Result<&'a [u8]> {
        let len = self.read_varint()? as usize;
        let end = self.pos.checked_add(len).ok_or_else(|| {
            LumenError::InvalidArgument("Longitud protobuf desbordada".to_string())
        })?;
        if end > self.buf.len() {
            return Err(LumenError::InvalidArgument(
                "Campo de bytes protobuf truncado".to_string(),
            ));
        }
        let slice = &self.buf[self.pos..end];
        self.pos = end;
        Ok(slice)
    }

    fn read_string(&mut self) -> Result<String> {
        let bytes = self.read_bytes()?;
        Ok(String::from_utf8_lossy(bytes).into_owned())
    }

    fn skip_field(&mut self, wire_type: u8) -> Result<()> {
        match wire_type {
            0 => {
                let _ = self.read_varint()?;
                Ok(())
            }
            1 => self.skip_fixed(8),
            2 => {
                let _ = self.read_bytes()?;
                Ok(())
            }
            5 => self.skip_fixed(4),
            other => Err(LumenError::InvalidArgument(format!(
                "Tipo de dato protobuf no compatible ({other})"
            ))),
        }
    }

    fn skip_fixed(&mut self, count: usize) -> Result<()> {
        let end = self.pos.checked_add(count).ok_or_else(|| {
            LumenError::InvalidArgument("Salto protobuf desbordado".to_string())
        })?;
        if end > self.buf.len() {
            return Err(LumenError::InvalidArgument(
                "Campo fijo protobuf truncado".to_string(),
            ));
        }
        self.pos = end;
        Ok(())
    }
}

fn check_depth(depth: usize) -> Result<()> {
    if depth > MAX_PROTO_DEPTH {
        return Err(LumenError::InvalidArgument(
            "Anidación protobuf excesiva".to_string(),
        ));
    }
    Ok(())
}

fn parse_index_message(bytes: &[u8]) -> Result<(KeiyoushiCatalog, Option<String>)> {
    let mut reader = ProtoReader::new(bytes);
    let mut catalog = KeiyoushiCatalog::default();
    let mut ext_list_url: Option<String> = None;

    while !reader.is_eof() {
        let (field, wire) = reader.read_tag()?;
        match (field, wire) {
            (1, 2) => catalog.name = reader.read_string()?,
            (2, 2) => catalog.badge_label = reader.read_string()?,
            (3, 2) => catalog.signing_key = reader.read_string()?,
            (4, 2) => catalog.contact = parse_contact_message(reader.read_bytes()?, 1)?,
            (5, 2) => catalog.icon_url = Some(reader.read_string()?),
            (101, 2) => {
                catalog.extensions = parse_extension_list_message(reader.read_bytes()?, 1)?;
                ext_list_url = None;
            }
            (102, 2) => {
                ext_list_url = Some(reader.read_string()?);
                catalog.extensions.clear();
            }
            _ => reader.skip_field(wire)?,
        }
    }

    Ok((catalog, ext_list_url))
}

fn parse_contact_message(bytes: &[u8], depth: usize) -> Result<KeiyoushiContact> {
    check_depth(depth)?;
    let mut reader = ProtoReader::new(bytes);
    let mut contact = KeiyoushiContact::default();
    while !reader.is_eof() {
        let (field, wire) = reader.read_tag()?;
        match (field, wire) {
            (1, 2) => contact.website = reader.read_string()?,
            (2, 2) => contact.discord = Some(reader.read_string()?),
            _ => reader.skip_field(wire)?,
        }
    }
    Ok(contact)
}

fn parse_extension_list_message(bytes: &[u8], depth: usize) -> Result<Vec<KeiyoushiExtension>> {
    check_depth(depth)?;
    let mut reader = ProtoReader::new(bytes);
    let mut extensions = Vec::new();
    while !reader.is_eof() {
        let (field, wire) = reader.read_tag()?;
        match (field, wire) {
            (1, 2) => {
                let ext_bytes = reader.read_bytes()?;
                extensions.push(parse_extension_message(ext_bytes, depth + 1)?);
            }
            _ => reader.skip_field(wire)?,
        }
    }
    Ok(extensions)
}

fn parse_extension_message(bytes: &[u8], depth: usize) -> Result<KeiyoushiExtension> {
    check_depth(depth)?;
    let mut reader = ProtoReader::new(bytes);
    let mut ext = KeiyoushiExtension::default();
    while !reader.is_eof() {
        let (field, wire) = reader.read_tag()?;
        match (field, wire) {
            (1, 2) => ext.name = reader.read_string()?,
            (2, 2) => ext.package_name = reader.read_string()?,
            (3, 2) => ext.resources = parse_resources_message(reader.read_bytes()?, depth + 1)?,
            (4, 2) => ext.extension_lib = reader.read_string()?,
            (5, 0) => ext.version_code = reader.read_varint()? as i64,
            (6, 2) => ext.version_name = reader.read_string()?,
            (7, 0) => ext.content_warning = ContentWarning::from_proto(reader.read_varint()?),
            (8, 2) => {
                let src_bytes = reader.read_bytes()?;
                ext.sources.push(parse_source_message(src_bytes, depth + 1)?);
            }
            _ => reader.skip_field(wire)?,
        }
    }
    Ok(ext)
}

fn parse_resources_message(bytes: &[u8], depth: usize) -> Result<KeiyoushiResources> {
    check_depth(depth)?;
    let mut reader = ProtoReader::new(bytes);
    let mut res = KeiyoushiResources::default();
    while !reader.is_eof() {
        let (field, wire) = reader.read_tag()?;
        match (field, wire) {
            (1, 2) => res.apk_url = reader.read_string()?,
            (2, 2) => res.icon_url = reader.read_string()?,
            (501, 2) => res.jar_url = reader.read_string()?,
            _ => reader.skip_field(wire)?,
        }
    }
    Ok(res)
}

fn parse_source_message(bytes: &[u8], depth: usize) -> Result<KeiyoushiSource> {
    check_depth(depth)?;
    let mut reader = ProtoReader::new(bytes);
    let mut src = KeiyoushiSource::default();
    while !reader.is_eof() {
        let (field, wire) = reader.read_tag()?;
        match (field, wire) {
            (1, 0) => {
                // Proto3 int64 uses two's complement varint encoding (not zigzag).
                let signed = reader.read_varint()? as i64;
                src.id = signed.to_string();
            }
            (2, 2) => src.name = reader.read_string()?,
            (3, 2) => src.language = reader.read_string()?,
            (4, 2) => src.home_url = reader.read_string()?,
            (5, 2) => src.mirror_urls.push(reader.read_string()?),
            (7, 2) => src.message = Some(reader.read_string()?),
            _ => reader.skip_field(wire)?,
        }
    }
    Ok(src)
}
