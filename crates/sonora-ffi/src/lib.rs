mod lyrics;

use std::path::PathBuf;
use std::sync::OnceLock;

pub use lyrics::{LyricsData, LyricsLine};

uniffi::setup_scaffolding!();

static DATA_DIR: OnceLock<PathBuf> = OnceLock::new();

#[uniffi::export]
pub fn core_version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

#[uniffi::export]
pub fn check_storage(data_dir: String) -> String {
    let dir = PathBuf::from(data_dir);
    let _ = DATA_DIR.set(dir.clone());
    let path = dir.join("state.sqlite");
    let db = storage::Database::at(path);
    match db.open() {
        Ok(conn) => {
            let info: Result<(String, i64), _> = conn.query_row(
                "SELECT sqlite_version(), (SELECT COUNT(*) FROM sqlite_master WHERE type = 'table')",
                [],
                |row| Ok((row.get(0)?, row.get(1)?)),
            );
            match info {
                Ok((sqlite_ver, tables)) => format!("SQLite {sqlite_ver} OK ({tables} tables)"),
                Err(err) => format!("Storage query error: {err}"),
            }
        }
        Err(err) => format!("Storage open error: {err:#}"),
    }
}

#[uniffi::export]
pub fn fetch_lyrics(
    title: String,
    artist: String,
    album: Option<String>,
    duration_secs: u64,
) -> Option<LyricsData> {
    let cache_dir = DATA_DIR.get().map(PathBuf::as_path);
    lyrics::fetch_lyrics_with_cache(cache_dir, title, artist, album, duration_secs)
}
