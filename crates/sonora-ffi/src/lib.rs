mod auth;
mod lyrics;
mod playlists;
mod provider;

use std::path::PathBuf;
use std::sync::{Mutex, OnceLock};

pub use auth::{
    AuthActionResult, AuthStartChallenge, ProviderSessionSummary, YoutubeAccountOption,
};
pub use lyrics::{LyricsData, LyricsLine};
pub use playlists::PlaylistRecord;
pub use provider::{
    RemoteAlbum, RemoteArtist, RemoteArtistDetail, RemotePlaylist, RemoteSearchResults,
    RemoteTrack, SonoraError, StreamInfo,
};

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

#[uniffi::export]
pub fn get_signed_in_providers(data_dir: String) -> Vec<ProviderSessionSummary> {
    auth::get_signed_in_providers_impl(&data_dir)
}

#[uniffi::export]
pub fn has_provider_session(data_dir: String, provider: String) -> bool {
    auth::has_provider_session_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn delete_provider_session(data_dir: String, provider: String) -> bool {
    auth::delete_provider_session_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn save_cookie_provider_session(
    data_dir: String,
    provider: String,
    raw_cookies: String,
) -> AuthActionResult {
    auth::save_cookie_provider_session_impl(&data_dir, &provider, &raw_cookies)
}

#[uniffi::export]
pub fn list_youtube_accounts(
    raw_cookies: String,
) -> Result<Vec<YoutubeAccountOption>, SonoraError> {
    provider::list_youtube_accounts_impl(&raw_cookies)
}

#[uniffi::export]
pub fn save_youtube_session(
    data_dir: String,
    raw_cookies: String,
    authuser: u32,
    page_id: Option<String>,
    account_name: Option<String>,
) -> AuthActionResult {
    auth::save_youtube_session_impl(&data_dir, &raw_cookies, authuser, page_id, account_name)
}

#[uniffi::export]
pub fn exchange_spotify_oauth_code(
    data_dir: String,
    code: String,
    redirect_uri: String,
    code_verifier: String,
) -> AuthActionResult {
    auth::exchange_spotify_oauth_code_impl(&data_dir, &code, &redirect_uri, &code_verifier)
}

#[uniffi::export]
pub fn start_tidal_device_auth() -> AuthStartChallenge {
    auth::start_tidal_device_auth_impl()
}

#[uniffi::export]
pub fn poll_tidal_device_auth(data_dir: String, device_code: String) -> AuthActionResult {
    auth::poll_tidal_device_auth_impl(&data_dir, &device_code)
}

#[uniffi::export]
pub fn start_plex_pin_auth(data_dir: String) -> AuthStartChallenge {
    auth::start_plex_pin_auth_impl(&data_dir)
}

#[uniffi::export]
pub fn poll_plex_pin_auth(data_dir: String, pin_id: String, code: String) -> AuthActionResult {
    auth::poll_plex_pin_auth_impl(&data_dir, &pin_id, &code)
}

#[uniffi::export]
pub fn sign_in_jellyfin(
    data_dir: String,
    server: String,
    username: String,
    password: String,
) -> AuthActionResult {
    auth::sign_in_jellyfin_impl(&data_dir, &server, &username, &password)
}

#[uniffi::export]
pub fn sign_in_subsonic(
    data_dir: String,
    server: String,
    username: String,
    token: String,
    salt: String,
) -> AuthActionResult {
    auth::sign_in_subsonic_impl(&data_dir, &server, &username, &token, &salt)
}

#[uniffi::export]
pub fn fetch_provider_library(
    data_dir: String,
    provider: String,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    provider::fetch_provider_library_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn fetch_provider_playlists(
    data_dir: String,
    provider: String,
) -> Result<Vec<RemotePlaylist>, SonoraError> {
    provider::fetch_provider_playlists_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn fetch_provider_playlist_tracks(
    data_dir: String,
    provider: String,
    playlist_id: String,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    provider::fetch_provider_playlist_tracks_impl(&data_dir, &provider, &playlist_id)
}

#[uniffi::export]
pub fn fetch_up_next_tracks(
    data_dir: String,
    provider: String,
    track_id: String,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    provider::fetch_up_next_tracks_impl(&data_dir, &provider, &track_id)
}

#[uniffi::export]
pub fn search_provider_tracks(
    data_dir: String,
    provider: String,
    query: String,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    provider::search_provider_tracks_impl(&data_dir, &provider, &query)
}

#[uniffi::export]
pub fn search_provider(
    data_dir: String,
    provider: String,
    query: String,
) -> Result<RemoteSearchResults, SonoraError> {
    provider::search_provider_impl(&data_dir, &provider, &query)
}

#[uniffi::export]
pub fn fetch_provider_album_tracks(
    data_dir: String,
    provider: String,
    album_id: String,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    provider::fetch_provider_album_tracks_impl(&data_dir, &provider, &album_id)
}

#[uniffi::export]
pub fn fetch_provider_artist_detail(
    data_dir: String,
    provider: String,
    artist_id: String,
) -> Result<RemoteArtistDetail, SonoraError> {
    provider::fetch_provider_artist_detail_impl(&data_dir, &provider, &artist_id)
}

#[uniffi::export]
pub fn resolve_track_stream(track_id: String, provider: String) -> Result<StreamInfo, SonoraError> {
    let Some(dir) = DATA_DIR.get() else {
        return Err(SonoraError::NotSignedIn { provider });
    };
    let dir_str = dir.to_string_lossy();
    provider::resolve_track_stream_impl(&dir_str, &track_id, &provider)
}
