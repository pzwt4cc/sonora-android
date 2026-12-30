mod auth;
mod eq_ffi;
#[path = "../../sound/src/equalizer/mod.rs"]
#[allow(dead_code)]
mod equalizer;
mod links;
mod lyrics;
mod playlists;
mod provider;
mod romanize;
mod scrobble;
mod secret_store;
mod soundcloud;
#[path = "../../sound/src/spectrum/mod.rs"]
#[allow(dead_code, unused_imports)]
mod spectrum;
mod sponsorblock;
mod spotify;
mod tags;

use std::path::PathBuf;
use std::sync::{Mutex, OnceLock};

pub use auth::{
    AuthActionResult, AuthStartChallenge, ProviderAccountSummary, ProviderSessionSummary,
    YoutubeAccountOption,
};
pub use eq_ffi::{
    EqAnalyzerLevel, EqDeviceRuleItem, EqFilterRecord, EqGraphNode, EqImportResult, EqLoudnessInfo,
    EqMeterSnapshot, EqPresetItem, EqProfileItem, EqResponsePoint, EqSpectrumFrame,
    EqStateSnapshot,
};
pub use links::{ParsedMediaLink, ProviderLinkEntry, ResolvedUniversalLink};
pub use lyrics::{LyricsData, LyricsLane, LyricsLine, LyricsQueryRequest, LyricsWord};
pub use playlists::PlaylistRecord;
pub use provider::{
    RadioStationRecord, RemoteAlbum, RemoteArtist, RemoteArtistDetail, RemoteGenre,
    RemoteGenreDetail, RemoteGenreSection, RemotePlaylist, RemoteSearchResults, RemoteTrack,
    ServerSmartPlaylist, SonoraError, StreamInfo, SubsonicMusicFolder,
};
pub use scrobble::{ScrobbleActionResult, ScrobbleServiceStatus, ScrobbleTrackInput};
pub use sponsorblock::SponsorBlockSegment;
pub use tags::{AudioFileInfo, AudioTags};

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
    let conn = db.open().map_err(|err| format!("{err:#}"))?;
    secret_store::migrate_plaintext_secrets_once(&conn, &[dir.join(spotify::OAUTH_FILE)]);
    Ok(conn)
}

#[uniffi::export]
pub fn core_version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

#[uniffi::export]
pub fn set_storage_encryption_key(key: Vec<u8>) -> bool {
    let ok = secret_store::set_key(&key);
    if ok {
        spotifyapis::auth::set_storage_codec(secret_store::seal_bytes, secret_store::open_bytes);
    }
    ok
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
pub fn fetch_lyrics(data_dir: String, request: LyricsQueryRequest) -> Option<LyricsData> {
    let resolved = if !data_dir.is_empty() {
        Some(PathBuf::from(data_dir))
    } else {
        DATA_DIR.get().cloned()
    };
    lyrics::fetch_lyrics_with_options(resolved.as_deref(), request)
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
pub fn update_playlist_details(
    data_dir: String,
    playlist_id: String,
    name: String,
    description: String,
) -> bool {
    playlists::update_playlist_details_impl(&data_dir, &playlist_id, &name, &description)
}

#[uniffi::export]
pub fn set_playlist_cover(
    data_dir: String,
    playlist_id: String,
    cover_path: Option<String>,
) -> bool {
    playlists::set_playlist_cover_impl(&data_dir, &playlist_id, cover_path.as_deref())
}

#[uniffi::export]
pub fn add_tracks_to_playlist(
    data_dir: String,
    playlist_id: String,
    track_ids: Vec<String>,
) -> u32 {
    playlists::add_tracks_to_playlist_impl(&data_dir, &playlist_id, &track_ids)
}

#[uniffi::export]
pub fn remove_tracks_from_playlist(
    data_dir: String,
    playlist_id: String,
    track_ids: Vec<String>,
) -> u32 {
    playlists::remove_tracks_from_playlist_impl(&data_dir, &playlist_id, &track_ids)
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
    account_detail: Option<String>,
    avatar_url: Option<String>,
) -> AuthActionResult {
    auth::save_youtube_session_impl(
        &data_dir,
        &raw_cookies,
        authuser,
        page_id,
        account_name,
        account_detail,
        avatar_url,
    )
}

#[uniffi::export]
pub fn save_youtube_guest_session(data_dir: String) -> AuthActionResult {
    auth::save_youtube_guest_session_impl(&data_dir)
}

#[uniffi::export]
pub fn refresh_provider_profile(
    data_dir: String,
    provider: String,
) -> Option<ProviderSessionSummary> {
    auth::refresh_provider_profile_impl(&data_dir, &provider)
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
pub fn start_spotify_oauth(data_dir: String) -> AuthStartChallenge {
    spotify::start_oauth(&data_dir)
}

#[uniffi::export]
pub fn poll_spotify_oauth(data_dir: String) -> AuthActionResult {
    spotify::poll_oauth(&data_dir)
}

#[uniffi::export]
pub fn cancel_spotify_oauth(data_dir: String) {
    spotify::cancel_oauth(&data_dir);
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
    password: String,
) -> AuthActionResult {
    auth::sign_in_subsonic_impl(&data_dir, &server, &username, &token, &salt, &password)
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
pub fn resolve_track_stream(
    track_id: String,
    provider: String,
    stream_quality: String,
    transcode_format: String,
    transcode_bitrate: u32,
) -> Result<StreamInfo, SonoraError> {
    let Some(dir) = DATA_DIR.get() else {
        return Err(SonoraError::NotSignedIn { provider });
    };
    let dir_str = dir.to_string_lossy();
    provider::resolve_track_stream_impl(
        &dir_str,
        &track_id,
        &provider,
        &stream_quality,
        &transcode_format,
        transcode_bitrate,
    )
}

#[uniffi::export]
pub fn deezer_decrypt_stripes(key_hex: String, start_block: u64, data: Vec<u8>) -> Vec<u8> {
    provider::deezer_decrypt_stripes_impl(&key_hex, start_block, data)
}

#[uniffi::export]
pub fn read_audio_tags_fd(fd: i32) -> Result<AudioTags, SonoraError> {
    tags::read_audio_tags_fd_impl(fd)
}

#[uniffi::export]
pub fn write_audio_tags_fd(fd: i32, tags: AudioTags) -> Result<(), SonoraError> {
    tags::write_audio_tags_fd_impl(fd, tags)
}

#[uniffi::export]
pub fn read_audio_file_info_fd(fd: i32) -> Result<AudioFileInfo, SonoraError> {
    tags::read_audio_file_info_fd_impl(fd)
}

#[uniffi::export]
pub fn scrobble_list_services(data_dir: String) -> Vec<ScrobbleServiceStatus> {
    scrobble::scrobble_list_services_impl(&data_dir)
}

#[uniffi::export]
pub fn scrobble_get_auth_url(service: String, api_key: String) -> Option<String> {
    scrobble::scrobble_get_auth_url_impl(&service, &api_key)
}

#[uniffi::export]
pub fn scrobble_validate_lastfm_keys(api_key: String, api_secret: String) -> ScrobbleActionResult {
    scrobble::scrobble_validate_lastfm_keys_impl(&api_key, &api_secret)
}

#[uniffi::export]
pub fn scrobble_complete_audioscrobbler(
    data_dir: String,
    service: String,
    api_key: String,
    api_secret: String,
    token: String,
) -> ScrobbleActionResult {
    scrobble::scrobble_complete_audioscrobbler_impl(
        &data_dir,
        &service,
        &api_key,
        &api_secret,
        &token,
    )
}

#[uniffi::export]
pub fn scrobble_connect_listenbrainz(
    data_dir: String,
    token: String,
    server: String,
) -> ScrobbleActionResult {
    scrobble::scrobble_connect_listenbrainz_impl(&data_dir, &token, &server)
}

#[uniffi::export]
pub fn scrobble_connect_maloja(
    data_dir: String,
    url: String,
    api_key: String,
) -> ScrobbleActionResult {
    scrobble::scrobble_connect_maloja_impl(&data_dir, &url, &api_key)
}

#[uniffi::export]
pub fn scrobble_connect_tealfm(
    data_dir: String,
    identifier: String,
    app_password: String,
) -> ScrobbleActionResult {
    scrobble::scrobble_connect_tealfm_impl(&data_dir, &identifier, &app_password)
}

#[uniffi::export]
pub fn scrobble_set_enabled(data_dir: String, service: String, enabled: bool) -> bool {
    scrobble::scrobble_set_enabled_impl(&data_dir, &service, enabled)
}

#[uniffi::export]
pub fn scrobble_disconnect(data_dir: String, service: String) -> bool {
    scrobble::scrobble_disconnect_impl(&data_dir, &service)
}

#[uniffi::export]
pub fn scrobble_now_playing(data_dir: String, track: ScrobbleTrackInput, position_ms: u64) {
    scrobble::scrobble_now_playing_impl(&data_dir, &track, position_ms);
}

#[uniffi::export]
pub fn scrobble_stopped(data_dir: String) {
    scrobble::scrobble_stopped_impl(&data_dir);
}

#[uniffi::export]
pub fn scrobble_submit_play(data_dir: String, track: ScrobbleTrackInput, played_ms: u64) -> u32 {
    scrobble::scrobble_submit_play_impl(&data_dir, &track, played_ms)
}

#[uniffi::export]
pub fn scrobble_flush_backlog(data_dir: String) -> u32 {
    scrobble::scrobble_flush_backlog_impl(&data_dir)
}

#[uniffi::export]
pub fn fetch_sponsorblock_segments(video_id: String) -> Vec<SponsorBlockSegment> {
    sponsorblock::fetch_sponsorblock_segments_impl(&video_id)
}

#[uniffi::export]
pub fn eq_get_state(data_dir: String) -> EqStateSnapshot {
    eq_ffi::eq_get_state_impl(&data_dir)
}

#[uniffi::export]
pub fn eq_get_presets() -> Vec<EqPresetItem> {
    eq_ffi::eq_get_presets_impl()
}

#[uniffi::export]
pub fn eq_set_enabled(data_dir: String, enabled: bool) -> EqStateSnapshot {
    eq_ffi::eq_set_enabled_impl(&data_dir, enabled)
}

#[uniffi::export]
pub fn eq_set_advanced(data_dir: String, advanced: bool) -> EqStateSnapshot {
    eq_ffi::eq_set_advanced_impl(&data_dir, advanced)
}

#[uniffi::export]
pub fn eq_set_tone(
    data_dir: String,
    bass: f64,
    treble: f64,
    glide: bool,
    persist: bool,
) -> EqStateSnapshot {
    eq_ffi::eq_set_tone_impl(&data_dir, bass, treble, glide, persist)
}

#[uniffi::export]
pub fn eq_select_preset(data_dir: String, preset_id: String) -> EqStateSnapshot {
    eq_ffi::eq_select_preset_impl(&data_dir, &preset_id)
}

#[uniffi::export]
pub fn eq_select_profile(data_dir: String, index: u32) -> EqStateSnapshot {
    eq_ffi::eq_select_profile_impl(&data_dir, index)
}

#[uniffi::export]
pub fn eq_save_profile_as(data_dir: String, name: String) -> EqStateSnapshot {
    eq_ffi::eq_save_profile_as_impl(&data_dir, &name)
}

#[uniffi::export]
pub fn eq_rename_profile(data_dir: String, index: u32, name: String) -> EqStateSnapshot {
    eq_ffi::eq_rename_profile_impl(&data_dir, index, &name)
}

#[uniffi::export]
pub fn eq_delete_profile(data_dir: String, index: u32) -> EqStateSnapshot {
    eq_ffi::eq_delete_profile_impl(&data_dir, index)
}

#[uniffi::export]
pub fn eq_set_limiter(data_dir: String, enabled: bool) -> EqStateSnapshot {
    eq_ffi::eq_set_limiter_impl(&data_dir, enabled)
}

#[uniffi::export]
pub fn eq_set_preamp(
    data_dir: String,
    auto: bool,
    manual_db: f64,
) -> Result<EqStateSnapshot, SonoraError> {
    eq_ffi::eq_set_preamp_impl(&data_dir, auto, manual_db)
}

#[uniffi::export]
pub fn eq_add_filter(
    data_dir: String,
    kind_id: String,
    frequency: f64,
    gain: f64,
    width_value: f64,
    is_octaves: bool,
) -> Result<EqStateSnapshot, SonoraError> {
    eq_ffi::eq_add_filter_impl(
        &data_dir,
        &kind_id,
        frequency,
        gain,
        width_value,
        is_octaves,
    )
}

#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn eq_update_filter(
    data_dir: String,
    index: u32,
    kind_id: String,
    frequency: f64,
    gain: f64,
    width_value: f64,
    is_octaves: bool,
    enabled: bool,
    glide: bool,
    persist: bool,
    record_history: bool,
) -> Result<EqStateSnapshot, SonoraError> {
    eq_ffi::eq_update_filter_impl(
        &data_dir,
        index,
        &kind_id,
        frequency,
        gain,
        width_value,
        is_octaves,
        enabled,
        glide,
        persist,
        record_history,
    )
}

#[uniffi::export]
pub fn eq_move_graph_node(
    data_dir: String,
    index: u32,
    frequency_hz: f64,
    target_db: f64,
    span: f32,
    record_history: bool,
    persist: bool,
) -> Result<EqStateSnapshot, SonoraError> {
    eq_ffi::eq_move_graph_node_impl(
        &data_dir,
        index,
        frequency_hz,
        target_db,
        span,
        record_history,
        persist,
    )
}

#[uniffi::export]
pub fn eq_remove_filter(data_dir: String, index: u32) -> EqStateSnapshot {
    eq_ffi::eq_remove_filter_impl(&data_dir, index)
}

#[uniffi::export]
pub fn eq_undo(data_dir: String) -> EqStateSnapshot {
    eq_ffi::eq_undo_impl(&data_dir)
}

#[uniffi::export]
pub fn eq_redo(data_dir: String) -> EqStateSnapshot {
    eq_ffi::eq_redo_impl(&data_dir)
}

#[uniffi::export]
pub fn eq_import_apo(
    data_dir: String,
    name: String,
    text: String,
) -> Result<EqImportResult, SonoraError> {
    eq_ffi::eq_import_apo_impl(&data_dir, &name, &text)
}

#[uniffi::export]
pub fn eq_export_apo(data_dir: String) -> String {
    eq_ffi::eq_export_apo_impl(&data_dir)
}

#[uniffi::export]
pub fn eq_lower_preamp(data_dir: String) -> EqStateSnapshot {
    eq_ffi::eq_lower_preamp_impl(&data_dir)
}

#[uniffi::export]
pub fn eq_poll_meter(data_dir: String) -> EqMeterSnapshot {
    eq_ffi::eq_poll_meter_impl(&data_dir)
}

#[uniffi::export]
pub fn eq_reset_meter(data_dir: String) {
    eq_ffi::eq_reset_meter_impl(&data_dir);
}

#[uniffi::export]
pub fn eq_set_analyzer_watching(data_dir: String, watching: bool) {
    eq_ffi::eq_set_analyzer_watching_impl(&data_dir, watching);
}

#[uniffi::export]
pub fn eq_get_analyzer_levels(data_dir: String) -> Vec<EqAnalyzerLevel> {
    eq_ffi::eq_get_analyzer_levels_impl(&data_dir)
}

#[uniffi::export]
pub fn eq_set_spectrum_listening(data_dir: String, listening: bool) {
    eq_ffi::eq_set_spectrum_listening_impl(&data_dir, listening);
}

#[uniffi::export]
pub fn eq_get_spectrum_bands(data_dir: String) -> EqSpectrumFrame {
    eq_ffi::eq_get_spectrum_bands_impl(&data_dir)
}

#[uniffi::export]
pub fn eq_set_spectrum_volume(data_dir: String, gain: f32) {
    eq_ffi::eq_set_spectrum_volume_impl(&data_dir, gain);
}

#[uniffi::export]
pub fn eq_set_normalisation(data_dir: String, enabled: bool) -> EqStateSnapshot {
    eq_ffi::eq_set_normalisation_impl(&data_dir, enabled)
}

#[uniffi::export]
pub fn eq_set_track_loudness(data_dir: String, lufs: Option<f32>, peak: Option<f32>) {
    eq_ffi::eq_set_track_loudness_impl(&data_dir, lufs, peak);
}

#[uniffi::export]
pub fn eq_read_fd_loudness(fd: i32) -> Option<EqLoudnessInfo> {
    eq_ffi::eq_read_fd_loudness_impl(fd)
}

#[uniffi::export]
pub fn eq_set_device_rule(
    data_dir: String,
    device_id: Option<String>,
    device_name: String,
    sound_preset_id: Option<String>,
    sound_profile_name: Option<String>,
) -> EqStateSnapshot {
    eq_ffi::eq_set_device_rule_impl(
        &data_dir,
        device_id,
        &device_name,
        sound_preset_id,
        sound_profile_name,
    )
}

#[uniffi::export]
pub fn eq_remove_device_rule(data_dir: String, device_id: Option<String>) -> EqStateSnapshot {
    eq_ffi::eq_remove_device_rule_impl(&data_dir, device_id)
}

#[uniffi::export]
pub fn eq_on_output_device_changed(data_dir: String, device_id: String) -> Option<EqStateSnapshot> {
    eq_ffi::eq_on_output_device_changed_impl(&data_dir, &device_id)
}

#[uniffi::export]
pub fn eq_audio_configure(data_dir: String, sample_rate: u32, channels: u32) {
    eq_ffi::eq_audio_configure_impl(&data_dir, sample_rate, channels);
}

#[uniffi::export]
pub fn eq_audio_is_passthrough() -> bool {
    eq_ffi::eq_audio_is_passthrough_impl()
}

#[uniffi::export]
pub fn eq_audio_reset() {
    eq_ffi::eq_audio_reset_impl();
}

#[uniffi::export]
pub fn eq_audio_process_pcm_ptr(ptr: u64, byte_len: u32, encoding: u32, channels: u32) {
    eq_ffi::eq_audio_process_pcm_ptr_impl(ptr, byte_len, encoding, channels);
}

#[uniffi::export]
pub fn report_youtube_play(data_dir: String, video_id: String) {
    provider::report_youtube_play_impl(&data_dir, &video_id);
}

#[uniffi::export]
pub fn fetch_provider_favorite_ids(
    data_dir: String,
    provider: String,
) -> Result<Vec<String>, SonoraError> {
    provider::fetch_provider_favorite_ids_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn set_provider_track_favorite(
    data_dir: String,
    provider: String,
    track_id: String,
    liked: bool,
) -> Result<(), SonoraError> {
    provider::set_provider_track_favorite_impl(&data_dir, &provider, &track_id, liked)
}

#[uniffi::export]
pub fn add_track_to_remote_playlist(
    data_dir: String,
    provider: String,
    playlist_id: String,
    track_id: String,
) -> Result<(), SonoraError> {
    provider::add_track_to_remote_playlist_impl(&data_dir, &provider, &playlist_id, &track_id)
}

#[uniffi::export]
pub fn remove_track_from_remote_playlist(
    data_dir: String,
    provider: String,
    playlist_id: String,
    track_id: String,
) -> Result<(), SonoraError> {
    provider::remove_track_from_remote_playlist_impl(&data_dir, &provider, &playlist_id, &track_id)
}

#[uniffi::export]
pub fn add_tracks_to_remote_playlist(
    data_dir: String,
    provider: String,
    playlist_id: String,
    track_ids: Vec<String>,
) -> Result<(), SonoraError> {
    provider::add_tracks_to_remote_playlist_impl(&data_dir, &provider, &playlist_id, &track_ids)
}

#[uniffi::export]
pub fn create_remote_playlist(
    data_dir: String,
    provider: String,
    title: String,
) -> Result<String, SonoraError> {
    provider::create_remote_playlist_impl(&data_dir, &provider, &title)
}

#[uniffi::export]
pub fn rename_remote_playlist(
    data_dir: String,
    provider: String,
    playlist_id: String,
    title: String,
) -> Result<(), SonoraError> {
    provider::rename_remote_playlist_impl(&data_dir, &provider, &playlist_id, &title)
}

#[uniffi::export]
pub fn delete_remote_playlist(
    data_dir: String,
    provider: String,
    playlist_id: String,
) -> Result<(), SonoraError> {
    provider::delete_remote_playlist_impl(&data_dir, &provider, &playlist_id)
}

#[uniffi::export]
pub fn set_remote_playlist_public(
    data_dir: String,
    provider: String,
    playlist_id: String,
    public: bool,
) -> Result<(), SonoraError> {
    provider::set_remote_playlist_public_impl(&data_dir, &provider, &playlist_id, public)
}

#[uniffi::export]
pub fn fetch_remote_playlist_is_public(
    data_dir: String,
    provider: String,
    playlist_id: String,
) -> Option<bool> {
    provider::fetch_remote_playlist_is_public_impl(&data_dir, &provider, &playlist_id)
}

#[uniffi::export]
pub fn fetch_provider_favorite_albums(
    data_dir: String,
    provider: String,
) -> Result<Vec<RemoteAlbum>, SonoraError> {
    provider::fetch_provider_favorite_albums_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn set_provider_album_favorite(
    data_dir: String,
    provider: String,
    album_id: String,
    liked: bool,
) -> Result<(), SonoraError> {
    provider::set_provider_album_favorite_impl(&data_dir, &provider, &album_id, liked)
}

#[uniffi::export]
pub fn fetch_provider_share_url(
    data_dir: String,
    provider: String,
    kind: String,
    id: String,
) -> Option<String> {
    provider::fetch_provider_share_url_impl(&data_dir, &provider, &kind, &id)
}

#[uniffi::export]
pub fn parse_media_link(url: String) -> Option<ParsedMediaLink> {
    links::parse_media_link_impl(&url)
}

#[uniffi::export]
pub fn follow_short_link(url: String) -> Option<ParsedMediaLink> {
    links::follow_short_link_impl(&url)
}

#[uniffi::export]
pub fn resolve_universal_link(
    kind: String,
    title: String,
    artist: String,
    provider_url: Option<String>,
) -> Result<String, SonoraError> {
    links::resolve_universal_link_impl(&kind, &title, &artist, provider_url.as_deref())
}

#[uniffi::export]
pub fn resolve_sono_rs_link(sono_url: String) -> Result<ResolvedUniversalLink, SonoraError> {
    links::resolve_sono_rs_link_impl(&sono_url)
}

#[uniffi::export]
pub fn list_provider_accounts(data_dir: String, provider: String) -> Vec<ProviderAccountSummary> {
    auth::list_provider_accounts_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn switch_provider_account(data_dir: String, provider: String, account_id: String) -> bool {
    auth::switch_provider_account_impl(&data_dir, &provider, &account_id)
}

#[uniffi::export]
pub fn remove_provider_account(data_dir: String, provider: String, account_id: String) -> bool {
    auth::remove_provider_account_impl(&data_dir, &provider, &account_id)
}

#[uniffi::export]
pub fn get_subsonic_music_folders(data_dir: String) -> Vec<String> {
    auth::get_subsonic_music_folders_impl(&data_dir)
}

#[uniffi::export]
pub fn set_subsonic_music_folders(data_dir: String, folder_ids: Vec<String>) -> bool {
    auth::set_subsonic_music_folders_impl(&data_dir, folder_ids)
}

#[uniffi::export]
pub fn fetch_subsonic_music_folders(
    data_dir: String,
) -> Result<Vec<SubsonicMusicFolder>, SonoraError> {
    provider::fetch_subsonic_music_folders_impl(&data_dir)
}

#[uniffi::export]
pub fn fetch_provider_genres(
    data_dir: String,
    provider: String,
) -> Result<Vec<RemoteGenre>, SonoraError> {
    provider::fetch_provider_genres_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn fetch_provider_genre_detail(
    data_dir: String,
    provider: String,
    genre_id: String,
) -> Result<RemoteGenreDetail, SonoraError> {
    provider::fetch_provider_genre_detail_impl(&data_dir, &provider, &genre_id)
}

#[uniffi::export]
pub fn fetch_provider_home(
    data_dir: String,
    provider: String,
) -> Result<Vec<RemoteGenreSection>, SonoraError> {
    provider::fetch_provider_home_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn fetch_radio_stations(
    data_dir: String,
    provider: String,
) -> Result<Vec<RadioStationRecord>, SonoraError> {
    provider::fetch_radio_stations_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn create_radio_station(
    data_dir: String,
    provider: String,
    name: String,
    stream_url: String,
    homepage_url: Option<String>,
) -> Result<(), SonoraError> {
    provider::create_radio_station_impl(
        &data_dir,
        &provider,
        &name,
        &stream_url,
        homepage_url.as_deref(),
    )
}

#[uniffi::export]
pub fn update_radio_station(
    data_dir: String,
    provider: String,
    id: String,
    name: String,
    stream_url: String,
    homepage_url: Option<String>,
) -> Result<(), SonoraError> {
    provider::update_radio_station_impl(
        &data_dir,
        &provider,
        &id,
        &name,
        &stream_url,
        homepage_url.as_deref(),
    )
}

#[uniffi::export]
pub fn delete_radio_station(
    data_dir: String,
    provider: String,
    id: String,
) -> Result<(), SonoraError> {
    provider::delete_radio_station_impl(&data_dir, &provider, &id)
}

#[uniffi::export]
pub fn fetch_server_smart_playlists(
    data_dir: String,
    provider: String,
) -> Result<Vec<ServerSmartPlaylist>, SonoraError> {
    provider::fetch_server_smart_playlists_impl(&data_dir, &provider)
}

#[uniffi::export]
pub fn save_server_smart_playlist(
    data_dir: String,
    provider: String,
    id: Option<String>,
    name: String,
    comment: String,
    public: bool,
    rules_json: String,
) -> Result<ServerSmartPlaylist, SonoraError> {
    provider::save_server_smart_playlist_impl(
        &data_dir,
        &provider,
        id.as_deref(),
        &name,
        &comment,
        public,
        &rules_json,
    )
}

#[uniffi::export]
pub fn delete_server_smart_playlist(
    data_dir: String,
    provider: String,
    id: String,
) -> Result<(), SonoraError> {
    provider::delete_server_smart_playlist_impl(&data_dir, &provider, &id)
}
