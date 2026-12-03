mod lyrics;
mod playlists;

use std::path::PathBuf;
use std::sync::{Mutex, OnceLock};

pub use lyrics::{LyricsData, LyricsLine};
pub use playlists::PlaylistRecord;

uniffi::setup_scaffolding!();

static DATA_DIR: OnceLock<PathBuf> = OnceLock::new();
static DATABASE: OnceLock<Mutex<Option<(PathBuf, storage::Database)>>> = OnceLock::new();

pub(crate) fn open_database(data_dir: &str) -> Result<rusqlite::Connection, String> {
    let dir = PathBuf::from(data_dir);
    let _ = DATA_DIR.set(dir.clone());
    let path = dir.join("state.sqlite");
    let cell = DATABASE.get_or_init(|| Mutex::new(None));
    let db = {
        let mut guard = cell
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        match guard.as_ref() {
            Some((cached_path, cached_db)) if *cached_path == path => cached_db.clone(),
            _ => {
                let created = storage::Database::at(path.clone());
                *guard = Some((path, created.clone()));
                created
            }
        }
    };
    db.open().map_err(|err| format!("{err:#}"))
}

#[uniffi::export]
pub fn core_version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

#[uniffi::export]
pub fn check_storage(data_dir: String) -> String {
    match open_database(&data_dir) {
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
        Err(err) => format!("Storage open error: {err}"),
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

#[uniffi::export]
pub fn get_playlists(data_dir: String) -> Vec<PlaylistRecord> {
    playlists::get_playlists_impl(&data_dir)
}

#[uniffi::export]
pub fn create_playlist(data_dir: String, name: String) -> Option<PlaylistRecord> {
    playlists::create_playlist_impl(&data_dir, &name)
}

#[uniffi::export]
pub fn delete_playlist(data_dir: String, playlist_id: String) -> bool {
    playlists::delete_playlist_impl(&data_dir, &playlist_id)
}

#[uniffi::export]
pub fn add_track_to_playlist(data_dir: String, playlist_id: String, track_id: String) -> bool {
    playlists::add_track_to_playlist_impl(&data_dir, &playlist_id, &track_id)
}

#[uniffi::export]
pub fn remove_track_from_playlist(data_dir: String, playlist_id: String, track_id: String) -> bool {
    playlists::remove_track_from_playlist_impl(&data_dir, &playlist_id, &track_id)
}
