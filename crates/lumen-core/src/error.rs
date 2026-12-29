use thiserror::Error;

#[derive(Debug, Error)]
pub enum LumenError {
    #[error("I/O error: {0}")]
    Io(#[from] std::io::Error),

    #[error("ZIP archive error: {0}")]
    Zip(#[from] zip::result::ZipError),

    #[error("XML parsing error: {0}")]
    Xml(String),

    #[error("JSON serialization error: {0}")]
    Json(#[from] serde_json::Error),

    #[error("Invalid EPUB structure: {0}")]
    InvalidEpub(String),

    #[error("Resource not found in EPUB: {0}")]
    ResourceNotFound(String),

    #[error("Book not found in library: {0}")]
    BookNotFound(String),

    #[error("Chapter index out of range: {0}")]
    ChapterOutOfRange(usize),

    #[error("Invalid argument: {0}")]
    InvalidArgument(String),
}

pub type Result<T> = std::result::Result<T, LumenError>;
