use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

use base64::Engine as _;
use base64::engine::general_purpose::STANDARD;
use blowfish::Blowfish;
use blowfish::cipher::{
    BlockModeDecrypt as _, InnerIvInit as _, KeyInit as _, block_padding::NoPadding,
};
use md5::{Digest as _, Md5};
use serde_json::{Value, json};
use sha1::Sha1;

use crate::auth::{
    PLEX_API, PLEX_PRODUCT, StoredSession, TIDAL_APP_CLIENT_ID, TIDAL_APP_CLIENT_SECRET,
    TIDAL_DEVICE_CLIENT_ID, TIDAL_DEVICE_CLIENT_SECRET, TIDAL_SCOPE, TIDAL_TOKEN_URL,
    YoutubeAccountOption, extract_youtube_cookies, http_client, jellyfin_auth_header, load_session,
    now_secs, plex_client_id, save_session,
};

const YT_ORIGIN: &str = "https://music.youtube.com";
const YT_WEB_ORIGIN: &str = "https://www.youtube.com";
const YT_BROWSE_URL: &str =
    "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false&alt=json";
const YT_NEXT_URL: &str = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false&alt=json";
const YT_SEARCH_URL: &str =
    "https://music.youtube.com/youtubei/v1/search?prettyPrint=false&alt=json";
const YT_ACCOUNT_MENU_URL: &str =
    "https://music.youtube.com/youtubei/v1/account/account_menu?prettyPrint=false&alt=json";
const YT_LIKE_URL: &str =
    "https://music.youtube.com/youtubei/v1/like/like?prettyPrint=false&alt=json";
const YT_REMOVELIKE_URL: &str =
    "https://music.youtube.com/youtubei/v1/like/removelike?prettyPrint=false&alt=json";
const YT_EDIT_PLAYLIST_URL: &str =
    "https://music.youtube.com/youtubei/v1/browse/edit_playlist?prettyPrint=false&alt=json";
const YT_CREATE_PLAYLIST_URL: &str =
    "https://music.youtube.com/youtubei/v1/playlist/create?prettyPrint=false&alt=json";
const YT_DELETE_PLAYLIST_URL: &str =
    "https://music.youtube.com/youtubei/v1/playlist/delete?prettyPrint=false&alt=json";
const TIDAL_API_V2: &str = "https://api.tidal.com/v2";
const YT_ACCOUNTS_LIST_URL: &str =
    "https://www.youtube.com/youtubei/v1/account/accounts_list?prettyPrint=false&alt=json";
const YT_CLIENT_VERSION: &str = "1.20260707.12.00";
const YT_WEB_VERSION: &str = "2.20260707.00.00";
const YT_SONGS_SEARCH_PARAMS: &str = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D";
const YT_ALBUMS_SEARCH_PARAMS: &str = "EgWKAQIYAQ%3D%3D";
const YT_ARTISTS_SEARCH_PARAMS: &str = "EgWKAQIgAQ%3D%3D";
const YT_PLAYLISTS_SEARCH_PARAMS: &str = "EgWKAQIoAQ%3D%3D";
const YT_CHROME_UA: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36";
const BROWSER_UA: &str = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15";

const APPLE_API: &str = "https://amp-api.music.apple.com/v1";
const DEEZER_PUBLIC_API: &str = "https://api.deezer.com";
const DEEZER_GW_URL: &str = "https://www.deezer.com/ajax/gw-light.php";
const DEEZER_MEDIA_URL: &str = "https://media.deezer.com/v1/get_url";
const DEEZER_WEB_PLAYER: &str = "https://www.deezer.com/en/channels/explore/";
const DEEZER_SECRET_MD5: &str = "7ebf40da848f4a0fb3cc56ddbe6c2d09";
const DEEZER_FALLBACK_SECRET: [u8; 16] = *b"g4el58wc0zvf9na1";
const DEEZER_IV: [u8; 8] = [0x00, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07];
const DEEZER_BLOCK: usize = 2048;
const DEEZER_STRIPE: u64 = 3;
const DEEZER_FORMATS: [&str; 4] = ["FLAC_24", "FLAC", "MP3_320", "MP3_128"];
const TIDAL_API: &str = "https://api.tidal.com/v1";

static APPLE_BEARER: OnceLock<Mutex<Option<String>>> = OnceLock::new();
static DEEZER_MASTER_SECRET: OnceLock<[u8; 16]> = OnceLock::new();

#[derive(Debug, Clone, uniffi::Error)]
pub enum SonoraError {
    NotSignedIn { provider: String },
    UnsupportedProvider { provider: String },
    Network { reason: String },
    AuthExpired { reason: String },
    Parse { reason: String },
}

impl std::fmt::Display for SonoraError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Self::NotSignedIn { provider } => write!(f, "not signed in to {provider}"),
            Self::UnsupportedProvider { provider } => write!(f, "unsupported provider: {provider}"),
            Self::Network { reason } => write!(f, "network error: {reason}"),
            Self::AuthExpired { reason } => write!(f, "session expired: {reason}"),
            Self::Parse { reason } => write!(f, "parse error: {reason}"),
        }
    }
}

impl std::error::Error for SonoraError {}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct RemoteTrack {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: u64,
    pub artwork_url: Option<String>,
    pub provider: String,
    pub explicit: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct RemotePlaylist {
    pub id: String,
    pub title: String,
    pub subtitle: String,
    pub track_count: u32,
    pub artwork_url: Option<String>,
    pub provider: String,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct RemoteAlbum {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub year: Option<u32>,
    pub artwork_url: Option<String>,
    pub provider: String,
    pub release_type: String,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct RemoteGenre {
    pub id: String,
    pub name: String,
    pub artwork_url: Option<String>,
    pub provider: String,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct RemoteGenreSection {
    pub title: String,
    pub tracks: Vec<RemoteTrack>,
    pub albums: Vec<RemoteAlbum>,
    pub playlists: Vec<RemotePlaylist>,
    pub artists: Vec<RemoteArtist>,
    pub genres: Vec<RemoteGenre>,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct RemoteGenreDetail {
    pub id: String,
    pub name: String,
    pub sections: Vec<RemoteGenreSection>,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct RadioStationRecord {
    pub id: String,
    pub name: String,
    pub stream_url: String,
    pub homepage_url: Option<String>,
    pub provider: String,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct SubsonicMusicFolder {
    pub id: String,
    pub name: String,
    pub supports_multi: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ServerSmartPlaylist {
    pub id: String,
    pub name: String,
    pub comment: String,
    pub public: bool,
    pub song_count: u32,
    pub rules_json: String,
    pub synced: bool,
    pub owned: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct RemoteArtist {
    pub id: String,
    pub name: String,
    pub subtitle: String,
    pub artwork_url: Option<String>,
    pub provider: String,
}

#[derive(Clone, Debug, Default, PartialEq, Eq, uniffi::Record)]
pub struct RemoteSearchResults {
    pub tracks: Vec<RemoteTrack>,
    pub albums: Vec<RemoteAlbum>,
    pub artists: Vec<RemoteArtist>,
    pub playlists: Vec<RemotePlaylist>,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct RemoteArtistDetail {
    pub artist: RemoteArtist,
    pub top_tracks: Vec<RemoteTrack>,
    pub albums: Vec<RemoteAlbum>,
    pub appears_on: Vec<RemoteAlbum>,
    pub biography: Option<String>,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct StreamInfo {
    pub url: String,
    pub headers: HashMap<String, String>,
    pub mime_type: Option<String>,
    pub loudness_lufs: Option<f32>,
    pub loudness_peak: Option<f32>,
}

fn json_f32(value: Option<&Value>) -> Option<f32> {
    let v = value?;
    v.as_f64()
        .map(|n| n as f32)
        .or_else(|| v.as_str().and_then(|s| s.trim().parse::<f32>().ok()))
        .filter(|n| n.is_finite())
}

pub(crate) fn fetch_provider_library_impl(
    data_dir: &str,
    provider: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Ok(Vec::new()),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => youtube_library(client, &cookies, authuser, page_id.as_deref()),
        ("spotify", StoredSession::Spotify { .. }) => crate::spotify::library(data_dir),
        ("apple", StoredSession::Apple { user_token }) => apple_library(client, &user_token),
        ("deezer", StoredSession::Deezer { arl }) => deezer_library(client, &arl),
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, uid, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_library(client, &token, &uid, &cc)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                music_folder_ids,
                ..
            },
        ) => subsonic_library(client, &server, &username, &token, &salt, &music_folder_ids),
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_library(data_dir)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_library(client, &server, &user_id, &token, &device_id),
        ("plex", StoredSession::Plex { token, .. }) => plex_library(client, data_dir, &token),
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn fetch_provider_playlists_impl(
    data_dir: &str,
    provider: &str,
) -> Result<Vec<RemotePlaylist>, SonoraError> {
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Ok(Vec::new()),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => youtube_playlists(client, &cookies, authuser, page_id.as_deref()),
        ("spotify", StoredSession::Spotify { .. }) => crate::spotify::playlists(data_dir),
        ("deezer", StoredSession::Deezer { arl }) => deezer_playlists(client, &arl),
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, uid, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_playlists(client, &token, &uid, &cc)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => subsonic_playlists(client, &server, &username, &token, &salt),
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_playlists(data_dir)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_playlists(client, &server, &user_id, &token, &device_id, None),
        ("plex", StoredSession::Plex { token, .. }) => plex_playlists(client, data_dir, &token),
        _ => Ok(Vec::new()),
    }
}

pub(crate) fn fetch_provider_playlist_tracks_impl(
    data_dir: &str,
    provider: &str,
    playlist_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => youtube_playlist_tracks(client, &cookies, authuser, page_id.as_deref(), playlist_id),
        ("spotify", StoredSession::Spotify { .. }) => {
            crate::spotify::playlist_tracks(data_dir, playlist_id)
        }
        ("deezer", StoredSession::Deezer { arl }) => {
            deezer_playlist_tracks(client, &arl, playlist_id)
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_playlist_tracks(client, &token, &cc, playlist_id)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => subsonic_playlist_tracks(client, &server, &username, &token, &salt, playlist_id),
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_playlist_tracks(data_dir, playlist_id)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_playlist_tracks(client, &server, &user_id, &token, &device_id, playlist_id),
        ("plex", StoredSession::Plex { token, .. }) => {
            plex_playlist_tracks(client, data_dir, &token, playlist_id)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn fetch_up_next_tracks_impl(
    data_dir: &str,
    provider: &str,
    track_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let tid = track_id.trim();
    if tid.is_empty() {
        return Ok(Vec::new());
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => youtube_next_station(client, &cookies, authuser, page_id.as_deref(), tid),
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_radio(client, &token, &cc, tid)
        }
        ("deezer", StoredSession::Deezer { arl }) => deezer_radio(client, &arl, tid),
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                music_folder_ids,
                ..
            },
        ) => subsonic_radio(
            client,
            &server,
            &username,
            &token,
            &salt,
            &music_folder_ids,
            tid,
        ),
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_radio(data_dir, tid)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_radio(client, &server, &user_id, &token, &device_id, tid),
        ("plex", StoredSession::Plex { token, .. }) => plex_radio(client, data_dir, &token, tid),
        _ => Ok(Vec::new()),
    }
}

fn clean_biography_text(raw: &str) -> Option<String> {
    let mut out = String::with_capacity(raw.len());
    let mut chars = raw.chars().peekable();
    while let Some(c) = chars.next() {
        if c == '[' {
            let mut tag = String::new();
            let mut closed = false;
            for next in chars.by_ref() {
                if next == ']' {
                    closed = true;
                    break;
                }
                tag.push(next);
            }
            if !closed {
                out.push('[');
                out.push_str(&tag);
            } else if !(tag.starts_with("wimpLink") || tag.starts_with("/wimpLink")) {
                out.push('[');
                out.push_str(&tag);
                out.push(']');
            }
        } else if c == '<' {
            for next in chars.by_ref() {
                if next == '>' {
                    break;
                }
            }
        } else {
            out.push(c);
        }
    }
    let normalized = out
        .replace("\r\n", "\n")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">");
    let trimmed = normalized
        .trim()
        .trim_end_matches("Read more on Last.fm.")
        .trim_end_matches("Read more on Last.fm")
        .trim();
    if trimmed.is_empty() {
        None
    } else {
        Some(trimmed.to_string())
    }
}

fn tidal_radio(
    client: &reqwest::blocking::Client,
    token: &str,
    country_code: &str,
    track_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let mut tracks: Vec<RemoteTrack> = tidal_get_json(
        client,
        token,
        &format!("/tracks/{track_id}/radio"),
        &[("countryCode", country_code), ("limit", "25")],
    )
    .ok()
    .map(|b| parse_tidal_tracks(b.get("items"), false))
    .unwrap_or_default()
    .into_iter()
    .filter(|t| t.id != track_id)
    .collect();
    if tracks.is_empty()
        && let Ok(mix_body) = tidal_get_json(
            client,
            token,
            &format!("/tracks/{track_id}/mix"),
            &[("countryCode", country_code)],
        )
        && let Some(mix_id) = mix_body.get("id").and_then(Value::as_str)
    {
        tracks = tidal_get_json(
            client,
            token,
            &format!("/mixes/{mix_id}/items"),
            &[("countryCode", country_code), ("limit", "25")],
        )
        .ok()
        .map(|b| parse_tidal_tracks(b.get("items"), true))
        .unwrap_or_default()
        .into_iter()
        .filter(|t| t.id != track_id)
        .collect();
    }
    Ok(tracks)
}

fn deezer_radio(
    client: &reqwest::blocking::Client,
    arl: &str,
    track_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let session = deezer_gw_session(client, arl)?;
    let body = deezer_gw_call(
        client,
        &session,
        "song.getSearchTrackMix",
        json!({ "SNG_ID": track_id, "start": 0, "nb": 25 }),
    )?;
    Ok(parse_deezer_gw_tracks(&body)
        .into_iter()
        .filter(|t| t.id != track_id)
        .collect())
}

fn subsonic_radio(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
    music_folder_ids: &[String],
    track_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let mut tracks: Vec<RemoteTrack> = subsonic_get_json(
        client,
        server,
        "getSimilarSongs2.view",
        username,
        token,
        salt,
        &[("id", track_id), ("count", "25")],
    )
    .ok()
    .map(|b| {
        parse_subsonic_songs(
            b.pointer("/subsonic-response/similarSongs2/song"),
            server,
            username,
            token,
            salt,
        )
    })
    .unwrap_or_default()
    .into_iter()
    .filter(|t| t.id != track_id)
    .collect();
    if tracks.is_empty() {
        let mut extra: Vec<(&str, &str)> = vec![("size", "20")];
        for fid in music_folder_ids {
            extra.push(("musicFolderId", fid.as_str()));
        }
        tracks = subsonic_get_json(
            client,
            server,
            "getRandomSongs.view",
            username,
            token,
            salt,
            &extra,
        )
        .ok()
        .map(|b| {
            parse_subsonic_songs(
                b.pointer("/subsonic-response/randomSongs/song"),
                server,
                username,
                token,
                salt,
            )
        })
        .unwrap_or_default()
        .into_iter()
        .filter(|t| t.id != track_id)
        .collect();
    }
    Ok(tracks)
}

fn jellyfin_radio(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    track_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let body = jellyfin_get_json(
        client,
        server,
        &format!("/Items/{track_id}/InstantMix"),
        token,
        device_id,
        &[
            ("UserId", user_id),
            ("Limit", "25"),
            (
                "Fields",
                "PrimaryImageAspectRatio,BasicSyncInfo,MediaSources",
            ),
        ],
    )?;
    Ok(parse_jellyfin_tracks(server, body.get("Items"))
        .into_iter()
        .filter(|t| t.id != track_id)
        .collect())
}

fn plex_radio(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
    track_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let (uri, srv_token, section_key) = plex_resolve_music_section(client, data_dir, token)?;
    let mut tracks: Vec<RemoteTrack> = plex_get_json(
        client,
        &uri,
        &srv_token,
        &format!("/library/metadata/{track_id}/nearest"),
        &[("limit", "25")],
    )
    .ok()
    .map(|b| parse_plex_tracks(&uri, &srv_token, &b))
    .unwrap_or_default()
    .into_iter()
    .filter(|t| t.id != track_id)
    .collect();
    if tracks.is_empty() {
        tracks = plex_get_json(
            client,
            &uri,
            &srv_token,
            &format!("/library/sections/{section_key}/all"),
            &[
                ("type", "10"),
                ("sort", "random"),
                ("X-Plex-Container-Size", "20"),
            ],
        )
        .ok()
        .map(|b| parse_plex_tracks(&uri, &srv_token, &b))
        .unwrap_or_default()
        .into_iter()
        .filter(|t| t.id != track_id)
        .collect();
    }
    Ok(tracks)
}

pub(crate) fn search_provider_tracks_impl(
    data_dir: &str,
    provider: &str,
    query: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    Ok(search_provider_impl(data_dir, provider, query)?.tracks)
}

pub(crate) fn search_provider_impl(
    data_dir: &str,
    provider: &str,
    query: &str,
) -> Result<RemoteSearchResults, SonoraError> {
    let trimmed = query.trim();
    if trimmed.is_empty() {
        return Ok(RemoteSearchResults::default());
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => youtube_search_all(client, &cookies, authuser, page_id.as_deref(), trimmed),
        ("spotify", StoredSession::Spotify { .. }) => crate::spotify::search_all(data_dir, trimmed),
        ("apple", StoredSession::Apple { user_token }) => Ok(RemoteSearchResults {
            tracks: apple_search(client, &user_token, trimmed)?,
            ..Default::default()
        }),
        ("deezer", StoredSession::Deezer { .. }) => deezer_search_all(client, trimmed),
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_search_all(client, &token, &cc, trimmed)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                music_folder_ids,
                ..
            },
        ) => subsonic_search_all(
            client,
            &server,
            &username,
            &token,
            &salt,
            &music_folder_ids,
            trimmed,
        ),
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_search_all(data_dir, trimmed)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_search_all(client, &server, &user_id, &token, &device_id, trimmed),
        ("plex", StoredSession::Plex { token, .. }) => {
            plex_search_all(client, data_dir, &token, trimmed)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn fetch_provider_album_tracks_impl(
    data_dir: &str,
    provider: &str,
    album_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let aid = album_id.trim();
    if aid.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty album id".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => youtube_album_tracks(client, &cookies, authuser, page_id.as_deref(), aid),
        ("spotify", StoredSession::Spotify { .. }) => crate::spotify::album_tracks(data_dir, aid),
        ("deezer", StoredSession::Deezer { .. }) => deezer_album_tracks(client, aid),
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_album_tracks(client, &token, &cc, aid)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => subsonic_album_tracks(client, &server, &username, &token, &salt, aid),
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_album_tracks(data_dir, aid)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_album_tracks(client, &server, &user_id, &token, &device_id, aid),
        ("plex", StoredSession::Plex { token, .. }) => {
            plex_album_tracks(client, data_dir, &token, aid)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn fetch_provider_artist_detail_impl(
    data_dir: &str,
    provider: &str,
    artist_id: &str,
) -> Result<RemoteArtistDetail, SonoraError> {
    let aid = artist_id.trim();
    if aid.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty artist id".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => youtube_artist_detail(client, &cookies, authuser, page_id.as_deref(), aid),
        ("deezer", StoredSession::Deezer { arl }) => deezer_artist_detail(client, &arl, aid),
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_artist_detail(client, &token, &cc, aid)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                music_folder_ids,
                ..
            },
        ) => subsonic_artist_detail(
            client,
            &server,
            &username,
            &token,
            &salt,
            &music_folder_ids,
            aid,
        ),
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_artist_detail(data_dir, aid)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_artist_detail(client, &server, &user_id, &token, &device_id, aid),
        ("plex", StoredSession::Plex { token, .. }) => {
            plex_artist_detail(client, data_dir, &token, aid)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn resolve_track_stream_impl(
    data_dir: &str,
    track_id: &str,
    provider: &str,
    stream_quality: &str,
    transcode_format: &str,
    transcode_bitrate: u32,
) -> Result<StreamInfo, SonoraError> {
    let tid = track_id.trim();
    if tid.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty track id".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => youtube_stream(
            client,
            &cookies,
            authuser,
            page_id.as_deref(),
            tid,
            stream_quality,
        ),
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_stream(client, &token, &cc, tid, stream_quality)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => subsonic_stream(
            &server,
            &username,
            &token,
            &salt,
            tid,
            transcode_format,
            transcode_bitrate,
        ),
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_stream(data_dir, tid, stream_quality)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_stream(
            &server,
            &user_id,
            &token,
            &device_id,
            tid,
            transcode_format,
            transcode_bitrate,
        ),
        ("deezer", StoredSession::Deezer { arl }) => {
            deezer_stream(client, &arl, tid, stream_quality)
        }
        ("plex", StoredSession::Plex { token, .. }) => plex_stream(client, data_dir, &token, tid),
        ("spotify", StoredSession::Spotify { .. }) => {
            crate::spotify::stream(data_dir, tid, stream_quality)
        }
        ("apple", _) => Err(SonoraError::UnsupportedProvider {
            provider: format!("{provider} uses encrypted/DRM streams not yet supported on Android"),
        }),
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn fetch_provider_favorite_ids_impl(
    data_dir: &str,
    provider: &str,
) -> Result<Vec<String>, SonoraError> {
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Ok(Vec::new()),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => Ok(
            youtube_liked_tracks(client, &cookies, authuser, page_id.as_deref())?
                .into_iter()
                .map(|t| t.id)
                .collect(),
        ),
        ("spotify", StoredSession::Spotify { .. }) => crate::spotify::favorite_ids(data_dir),
        ("deezer", StoredSession::Deezer { arl }) => Ok(deezer_favorite_ids(client, &arl)?),
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, uid, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            Ok(tidal_library(client, &token, &uid, &cc)?
                .into_iter()
                .map(|t| t.id)
                .collect())
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => subsonic_favorite_ids(client, &server, &username, &token, &salt),
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_favorite_ids(data_dir)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_favorite_ids(client, &server, &user_id, &token, &device_id),
        ("plex", StoredSession::Plex { token, .. }) => plex_favorite_ids(client, data_dir, &token),
        _ => Ok(Vec::new()),
    }
}

pub(crate) fn set_provider_track_favorite_impl(
    data_dir: &str,
    provider: &str,
    track_id: &str,
    liked: bool,
) -> Result<(), SonoraError> {
    let tid = track_id.trim();
    if tid.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty track id".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        }),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            let url = if liked {
                YT_LIKE_URL
            } else {
                YT_REMOVELIKE_URL
            };
            youtube_post(
                client,
                url,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({ "target": { "videoId": tid } }),
            )?;
            Ok(())
        }
        ("deezer", StoredSession::Deezer { arl }) => {
            let session = deezer_gw_session(client, &arl)?;
            let method = if liked {
                "favorite_song.add"
            } else {
                "favorite_song.remove"
            };
            deezer_gw_call(client, &session, method, json!({ "SNG_ID": tid }))?;
            Ok(())
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, uid, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_set_track_favorite(client, &token, &uid, &cc, tid, liked)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => {
            let endpoint = if liked { "star.view" } else { "unstar.view" };
            let body = subsonic_get_json(
                client,
                &server,
                endpoint,
                &username,
                &token,
                &salt,
                &[("id", tid)],
            )?;
            check_subsonic_response(&body)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_set_track_favorite(client, &server, &user_id, &token, &device_id, tid, liked),
        ("plex", StoredSession::Plex { token, .. }) => {
            plex_set_track_favorite(client, data_dir, &token, tid, liked)
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_set_track_favorite(data_dir, tid, liked)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

fn check_youtube_edit_playlist_status(body: &Value) -> Result<(), SonoraError> {
    match body.get("status").and_then(Value::as_str) {
        Some("STATUS_SUCCEEDED") => Ok(()),
        status => Err(SonoraError::Network {
            reason: format!(
                "YouTube Music refused playlist edit: {}",
                status.unwrap_or("unknown status")
            ),
        }),
    }
}

pub(crate) fn add_track_to_remote_playlist_impl(
    data_dir: &str,
    provider: &str,
    playlist_id: &str,
    track_id: &str,
) -> Result<(), SonoraError> {
    let pid = playlist_id.trim();
    let tid = track_id.trim();
    if pid.is_empty() || tid.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty playlist or track id".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        }),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            let clean_pid = pid.trim_start_matches("VL");
            let body = youtube_post(
                client,
                YT_EDIT_PLAYLIST_URL,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({
                    "playlistId": clean_pid,
                    "actions": [{
                        "action": "ACTION_ADD_VIDEO",
                        "addedVideoId": tid,
                        "dedupeOption": "DEDUPE_OPTION_SKIP",
                    }],
                }),
            )?;
            check_youtube_edit_playlist_status(&body)
        }
        ("deezer", StoredSession::Deezer { arl }) => {
            let gw = deezer_gw_session(client, &arl)?;
            deezer_gw_call(
                client,
                &gw,
                "playlist.addSongs",
                json!({ "playlist_id": pid, "songs": [[tid, 0]] }),
            )?;
            Ok(())
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, _) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_add_track_to_playlist(client, &token, pid, tid)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => {
            let body = subsonic_get_json(
                client,
                &server,
                "updatePlaylist.view",
                &username,
                &token,
                &salt,
                &[("playlistId", pid), ("songIdToAdd", tid)],
            )?;
            check_subsonic_response(&body)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => {
            jellyfin_add_track_to_playlist(client, &server, &user_id, &token, &device_id, pid, tid)
        }
        ("plex", StoredSession::Plex { token, .. }) => {
            plex_add_track_to_playlist(client, data_dir, &token, pid, tid)
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_add_track_to_playlist(data_dir, pid, tid)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

fn find_youtube_set_video_id(root: &Value, video_id: &str) -> Option<String> {
    let mut renderers = Vec::new();
    collect_objects_by_key(root, "musicResponsiveListItemRenderer", &mut renderers);
    for renderer in renderers {
        if renderer
            .pointer("/playlistItemData/videoId")
            .and_then(Value::as_str)
            != Some(video_id)
        {
            continue;
        }
        if let Some(id) = renderer
            .pointer("/playlistItemData/playlistSetVideoId")
            .and_then(Value::as_str)
            .filter(|s| !s.is_empty())
        {
            return Some(id.to_string());
        }
        let mut endpoints = Vec::new();
        collect_objects_by_key(renderer, "playlistEditEndpoint", &mut endpoints);
        for ep in endpoints {
            if let Some(actions) = ep.get("actions").and_then(Value::as_array) {
                for action in actions {
                    if action.get("action").and_then(Value::as_str) == Some("ACTION_REMOVE_VIDEO")
                        && action
                            .get("removedVideoId")
                            .and_then(Value::as_str)
                            .is_none_or(|id| id == video_id)
                        && let Some(set_id) = action
                            .get("setVideoId")
                            .and_then(Value::as_str)
                            .filter(|s| !s.is_empty())
                    {
                        return Some(set_id.to_string());
                    }
                }
            }
        }
    }
    None
}

fn youtube_find_playlist_set_video_id(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    playlist_id: &str,
    video_id: &str,
) -> Result<Option<String>, SonoraError> {
    let browse_id = if playlist_id.starts_with("VL")
        || playlist_id.starts_with("FE")
        || playlist_id.starts_with("MP")
    {
        playlist_id.to_string()
    } else {
        format!("VL{playlist_id}")
    };
    let mut body = youtube_post(
        client,
        YT_BROWSE_URL,
        cookies,
        authuser,
        page_id,
        json!({ "browseId": browse_id }),
    )?;
    for _ in 0..25 {
        if let Some(set_id) = find_youtube_set_video_id(&body, video_id) {
            return Ok(Some(set_id));
        }
        let Some(token) = find_youtube_continuation(&body) else {
            break;
        };
        body = youtube_post(
            client,
            YT_BROWSE_URL,
            cookies,
            authuser,
            page_id,
            json!({ "continuation": token }),
        )?;
    }
    Ok(None)
}

fn subsonic_matching_song_indices(entries: Option<&Value>, track_id: &str) -> Vec<usize> {
    entries
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .enumerate()
                .filter_map(|(idx, entry)| {
                    (json_id(entry.get("id")?).as_deref() == Some(track_id)).then_some(idx)
                })
                .collect()
        })
        .unwrap_or_default()
}

fn jellyfin_matching_entry_ids(items: Option<&Value>, track_id: &str) -> Vec<String> {
    items
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    if item.get("Id").and_then(Value::as_str) != Some(track_id) {
                        return None;
                    }
                    item.get("PlaylistItemId")
                        .or_else(|| item.get("Id"))
                        .and_then(Value::as_str)
                        .filter(|s| !s.is_empty())
                        .map(str::to_string)
                })
                .collect()
        })
        .unwrap_or_default()
}

fn plex_matching_playlist_item_ids(body: &Value, track_id: &str) -> Vec<String> {
    body.pointer("/MediaContainer/Metadata")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    if json_id(item.get("ratingKey")?).as_deref() != Some(track_id) {
                        return None;
                    }
                    json_id(item.get("playlistItemID")?)
                })
                .collect()
        })
        .unwrap_or_default()
}

pub(crate) fn remove_track_from_remote_playlist_impl(
    data_dir: &str,
    provider: &str,
    playlist_id: &str,
    track_id: &str,
) -> Result<(), SonoraError> {
    let pid = playlist_id.trim();
    let tid = track_id.trim();
    if pid.is_empty() || tid.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty playlist or track id".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        }),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            let clean_pid = pid.trim_start_matches("VL");
            let Some(set_video_id) = youtube_find_playlist_set_video_id(
                client,
                &cookies,
                authuser,
                page_id.as_deref(),
                clean_pid,
                tid,
            )?
            else {
                return Err(SonoraError::Network {
                    reason: "YouTube Music track not found in playlist (missing setVideoId)"
                        .to_string(),
                });
            };
            let body = youtube_post(
                client,
                YT_EDIT_PLAYLIST_URL,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({
                    "playlistId": clean_pid,
                    "actions": [{
                        "action": "ACTION_REMOVE_VIDEO",
                        "removedVideoId": tid,
                        "setVideoId": set_video_id,
                    }],
                }),
            )?;
            check_youtube_edit_playlist_status(&body)
        }
        ("deezer", StoredSession::Deezer { arl }) => {
            let gw = deezer_gw_session(client, &arl)?;
            deezer_gw_call(
                client,
                &gw,
                "playlist.deleteSongs",
                json!({ "playlist_id": pid, "songs": [[tid, 0]] }),
            )?;
            Ok(())
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_remove_track_from_playlist(client, &token, &cc, pid, tid)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => {
            let body = subsonic_get_json(
                client,
                &server,
                "getPlaylist.view",
                &username,
                &token,
                &salt,
                &[("id", pid)],
            )?;
            let indices = subsonic_matching_song_indices(
                body.pointer("/subsonic-response/playlist/entry"),
                tid,
            );
            if indices.is_empty() {
                return Ok(());
            }
            let idx_strings: Vec<String> = indices.into_iter().map(|i| i.to_string()).collect();
            let mut query: Vec<(&str, &str)> = Vec::with_capacity(1 + idx_strings.len());
            query.push(("playlistId", pid));
            for s in &idx_strings {
                query.push(("songIndexToRemove", s.as_str()));
            }
            let resp = subsonic_get_json(
                client,
                &server,
                "updatePlaylist.view",
                &username,
                &token,
                &salt,
                &query,
            )?;
            check_subsonic_response(&resp)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_remove_track_from_playlist(
            client, &server, &user_id, &token, &device_id, pid, tid,
        ),
        ("plex", StoredSession::Plex { token, .. }) => {
            plex_remove_track_from_playlist(client, data_dir, &token, pid, tid)
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_remove_track_from_playlist(data_dir, pid, tid)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn add_tracks_to_remote_playlist_impl(
    data_dir: &str,
    provider: &str,
    playlist_id: &str,
    track_ids: &[String],
) -> Result<(), SonoraError> {
    let pid = playlist_id.trim();
    let cleaned: Vec<String> = track_ids
        .iter()
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty())
        .collect();
    if pid.is_empty() || cleaned.is_empty() {
        return Ok(());
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        }),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            let clean_pid = pid.trim_start_matches("VL");
            let actions: Vec<Value> = cleaned
                .iter()
                .map(|tid| {
                    json!({
                        "action": "ACTION_ADD_VIDEO",
                        "addedVideoId": tid,
                        "dedupeOption": "DEDUPE_OPTION_SKIP",
                    })
                })
                .collect();
            let body = youtube_post(
                client,
                YT_EDIT_PLAYLIST_URL,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({ "playlistId": clean_pid, "actions": actions }),
            )?;
            check_youtube_edit_playlist_status(&body)
        }
        ("deezer", StoredSession::Deezer { arl }) => {
            let gw = deezer_gw_session(client, &arl)?;
            let songs: Vec<Value> = cleaned.iter().map(|tid| json!([tid, 0])).collect();
            deezer_gw_call(
                client,
                &gw,
                "playlist.addSongs",
                json!({ "playlist_id": pid, "songs": songs }),
            )?;
            Ok(())
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_add_tracks_to_playlist(data_dir, pid, &cleaned)
        }
        _ => {
            for tid in &cleaned {
                add_track_to_remote_playlist_impl(data_dir, provider, pid, tid)?;
            }
            Ok(())
        }
    }
}

pub(crate) fn create_remote_playlist_impl(
    data_dir: &str,
    provider: &str,
    title: &str,
) -> Result<String, SonoraError> {
    let name = title.trim();
    if name.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty playlist name".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        }),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            let body = youtube_post(
                client,
                YT_CREATE_PLAYLIST_URL,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({ "title": name, "privacyStatus": "PRIVATE" }),
            )?;
            body.get("playlistId")
                .and_then(Value::as_str)
                .map(str::to_string)
                .ok_or_else(|| SonoraError::Parse {
                    reason: "YouTube Music create playlist response missing playlistId".to_string(),
                })
        }
        ("deezer", StoredSession::Deezer { arl }) => {
            let gw = deezer_gw_session(client, &arl)?;
            let body = deezer_gw_call(
                client,
                &gw,
                "playlist.create",
                json!({ "title": name, "status": 0, "description": "", "songs": [] }),
            )?;
            body.get("results")
                .and_then(|r| json_id(r).or_else(|| r.get("PLAYLIST_ID").and_then(json_id)))
                .ok_or_else(|| SonoraError::Parse {
                    reason: "Deezer create playlist response missing id".to_string(),
                })
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, uid, _) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            let resp = client
                .post(format!("{TIDAL_API}/users/{uid}/playlists"))
                .bearer_auth(&token)
                .form(&[("title", name), ("description", "")])
                .send()
                .map_err(|e| SonoraError::Network {
                    reason: format!("TIDAL create playlist failed: {e}"),
                })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "TIDAL token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("TIDAL returned {status}"),
                });
            }
            let body: Value = resp.json().map_err(|e| SonoraError::Parse {
                reason: format!("TIDAL JSON error: {e}"),
            })?;
            body.get("uuid")
                .and_then(Value::as_str)
                .map(str::to_string)
                .ok_or_else(|| SonoraError::Parse {
                    reason: "TIDAL create playlist response missing uuid".to_string(),
                })
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => {
            let body = subsonic_get_json(
                client,
                &server,
                "createPlaylist.view",
                &username,
                &token,
                &salt,
                &[("name", name)],
            )?;
            check_subsonic_response(&body)?;
            body.pointer("/subsonic-response/playlist/id")
                .and_then(json_id)
                .ok_or_else(|| SonoraError::Parse {
                    reason: "Subsonic createPlaylist missing id".to_string(),
                })
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => {
            let auth_header = format!("{}, Token=\"{token}\"", jellyfin_auth_header(&device_id));
            let resp = client
                .post(format!("{server}/Playlists"))
                .header("Authorization", &auth_header)
                .header("X-Emby-Authorization", &auth_header)
                .json(&json!({
                    "Name": name,
                    "UserId": user_id,
                    "MediaType": "Audio",
                    "IsPublic": false,
                }))
                .send()
                .map_err(|e| SonoraError::Network {
                    reason: format!("Jellyfin create playlist failed: {e}"),
                })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "Jellyfin token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("Jellyfin returned {status}"),
                });
            }
            let body: Value = resp.json().map_err(|e| SonoraError::Parse {
                reason: format!("Jellyfin JSON error: {e}"),
            })?;
            body.get("Id")
                .and_then(Value::as_str)
                .map(str::to_string)
                .ok_or_else(|| SonoraError::Parse {
                    reason: "Jellyfin create playlist missing Id".to_string(),
                })
        }
        ("plex", StoredSession::Plex { token, .. }) => {
            let (uri, srv_token, section_key) =
                plex_resolve_music_section(client, data_dir, &token)?;
            let random = plex_get_json(
                client,
                &uri,
                &srv_token,
                &format!("/library/sections/{section_key}/all"),
                &[
                    ("type", "10"),
                    ("sort", "random"),
                    ("X-Plex-Container-Size", "1"),
                ],
            )?;
            let seed_id = random
                .pointer("/MediaContainer/Metadata/0/ratingKey")
                .and_then(json_id)
                .ok_or_else(|| SonoraError::Parse {
                    reason: "Plex library has no track to seed playlist".to_string(),
                })?;
            let server_id = plex_server_machine_id(client, &uri, &srv_token)?;
            let track_uri = format!(
                "server://{server_id}/com.plexapp.plugins.library/library/metadata/{seed_id}"
            );
            let resp = client
                .post(format!("{uri}/playlists"))
                .query(&[
                    ("type", "audio"),
                    ("title", name),
                    ("smart", "0"),
                    ("uri", track_uri.as_str()),
                ])
                .header("Accept", "application/json")
                .header("X-Plex-Token", &srv_token)
                .send()
                .map_err(|e| SonoraError::Network {
                    reason: format!("Plex create playlist failed: {e}"),
                })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "Plex token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("Plex returned {status}"),
                });
            }
            let created: Value = resp.json().map_err(|e| SonoraError::Parse {
                reason: format!("Plex JSON error: {e}"),
            })?;
            let id = created
                .pointer("/MediaContainer/Metadata/0/ratingKey")
                .and_then(json_id)
                .ok_or_else(|| SonoraError::Parse {
                    reason: "Plex create playlist missing ratingKey".to_string(),
                })?;
            // Empty the seeded track immediately.
            let _ = client
                .delete(format!("{uri}/playlists/{id}/items"))
                .header("Accept", "application/json")
                .header("X-Plex-Token", &srv_token)
                .send();
            Ok(id)
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_create_playlist(data_dir, name)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn rename_remote_playlist_impl(
    data_dir: &str,
    provider: &str,
    playlist_id: &str,
    title: &str,
) -> Result<(), SonoraError> {
    let pid = playlist_id.trim();
    let name = title.trim();
    if pid.is_empty() || name.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty playlist id or title".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        }),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            let body = youtube_post(
                client,
                YT_EDIT_PLAYLIST_URL,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({
                    "playlistId": pid.trim_start_matches("VL"),
                    "actions": [{
                        "action": "ACTION_SET_PLAYLIST_NAME",
                        "playlistName": name,
                    }],
                }),
            )?;
            check_youtube_edit_playlist_status(&body)
        }
        ("deezer", StoredSession::Deezer { arl }) => {
            let gw = deezer_gw_session(client, &arl)?;
            deezer_gw_call(
                client,
                &gw,
                "playlist.update",
                json!({ "playlist_id": pid, "title": name }),
            )?;
            Ok(())
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            let etag = tidal_playlist_etag(client, &token, pid)?;
            let meta = tidal_get_json(
                client,
                &token,
                &format!("/playlists/{pid}"),
                &[("countryCode", &cc)],
            )?;
            let description = meta
                .get("description")
                .and_then(Value::as_str)
                .unwrap_or("");
            let mut req = client
                .post(format!("{TIDAL_API}/playlists/{pid}"))
                .bearer_auth(&token)
                .form(&[("title", name), ("description", description)]);
            if let Some(etag) = etag {
                req = req.header("If-None-Match", etag);
            }
            let resp = req.send().map_err(|e| SonoraError::Network {
                reason: format!("TIDAL rename playlist failed: {e}"),
            })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "TIDAL token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("TIDAL returned {status}"),
                });
            }
            Ok(())
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => {
            let body = subsonic_get_json(
                client,
                &server,
                "updatePlaylist.view",
                &username,
                &token,
                &salt,
                &[("playlistId", pid), ("name", name)],
            )?;
            check_subsonic_response(&body)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                token,
                device_id,
                ..
            },
        ) => {
            let auth_header = format!("{}, Token=\"{token}\"", jellyfin_auth_header(&device_id));
            let resp = client
                .post(format!("{server}/Playlists/{pid}"))
                .header("Authorization", &auth_header)
                .header("X-Emby-Authorization", &auth_header)
                .json(&json!({ "Name": name }))
                .send()
                .map_err(|e| SonoraError::Network {
                    reason: format!("Jellyfin rename playlist failed: {e}"),
                })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "Jellyfin token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("Jellyfin returned {status}"),
                });
            }
            Ok(())
        }
        ("plex", StoredSession::Plex { token, .. }) => {
            let (uri, srv_token, _) = plex_resolve_music_section(client, data_dir, &token)?;
            let resp = client
                .put(format!("{uri}/playlists/{pid}"))
                .query(&[("title", name)])
                .header("Accept", "application/json")
                .header("X-Plex-Token", &srv_token)
                .send()
                .map_err(|e| SonoraError::Network {
                    reason: format!("Plex rename playlist failed: {e}"),
                })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "Plex token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("Plex returned {status}"),
                });
            }
            Ok(())
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_rename_playlist(data_dir, pid, name)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn delete_remote_playlist_impl(
    data_dir: &str,
    provider: &str,
    playlist_id: &str,
) -> Result<(), SonoraError> {
    let pid = playlist_id.trim();
    if pid.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty playlist id".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        }),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            youtube_post(
                client,
                YT_DELETE_PLAYLIST_URL,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({ "playlistId": pid.trim_start_matches("VL") }),
            )?;
            Ok(())
        }
        ("deezer", StoredSession::Deezer { arl }) => {
            let gw = deezer_gw_session(client, &arl)?;
            deezer_gw_call(
                client,
                &gw,
                "playlist.delete",
                json!({ "playlist_id": pid }),
            )?;
            Ok(())
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, _) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            let etag = tidal_playlist_etag(client, &token, pid)?;
            let mut req = client
                .delete(format!("{TIDAL_API}/playlists/{pid}"))
                .bearer_auth(&token);
            if let Some(etag) = etag {
                req = req.header("If-None-Match", etag);
            }
            let resp = req.send().map_err(|e| SonoraError::Network {
                reason: format!("TIDAL delete playlist failed: {e}"),
            })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "TIDAL token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("TIDAL returned {status}"),
                });
            }
            Ok(())
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => {
            let body = subsonic_get_json(
                client,
                &server,
                "deletePlaylist.view",
                &username,
                &token,
                &salt,
                &[("id", pid)],
            )?;
            check_subsonic_response(&body)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                token,
                device_id,
                ..
            },
        ) => {
            let auth_header = format!("{}, Token=\"{token}\"", jellyfin_auth_header(&device_id));
            let resp = client
                .delete(format!("{server}/Items/{pid}"))
                .header("Authorization", &auth_header)
                .header("X-Emby-Authorization", &auth_header)
                .send()
                .map_err(|e| SonoraError::Network {
                    reason: format!("Jellyfin delete playlist failed: {e}"),
                })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "Jellyfin token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("Jellyfin returned {status}"),
                });
            }
            Ok(())
        }
        ("plex", StoredSession::Plex { token, .. }) => {
            let (uri, srv_token, _) = plex_resolve_music_section(client, data_dir, &token)?;
            let resp = client
                .delete(format!("{uri}/playlists/{pid}"))
                .header("Accept", "application/json")
                .header("X-Plex-Token", &srv_token)
                .send()
                .map_err(|e| SonoraError::Network {
                    reason: format!("Plex delete playlist failed: {e}"),
                })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "Plex token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("Plex returned {status}"),
                });
            }
            Ok(())
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_delete_playlist(data_dir, pid)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn set_remote_playlist_public_impl(
    data_dir: &str,
    provider: &str,
    playlist_id: &str,
    public: bool,
) -> Result<(), SonoraError> {
    let pid = playlist_id.trim();
    if pid.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty playlist id".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        }),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            let privacy = if public { "PUBLIC" } else { "PRIVATE" };
            let body = youtube_post(
                client,
                YT_EDIT_PLAYLIST_URL,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({
                    "playlistId": pid.trim_start_matches("VL"),
                    "actions": [{
                        "action": "ACTION_SET_PLAYLIST_PRIVACY",
                        "playlistPrivacy": privacy,
                    }],
                }),
            )?;
            check_youtube_edit_playlist_status(&body)
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, _) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            let action = if public { "set-public" } else { "set-private" };
            let resp = client
                .put(format!("{TIDAL_API_V2}/playlists/{pid}/{action}"))
                .bearer_auth(&token)
                .send()
                .map_err(|e| SonoraError::Network {
                    reason: format!("TIDAL playlist visibility failed: {e}"),
                })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "TIDAL token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("TIDAL returned {status}"),
                });
            }
            Ok(())
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => {
            let body = subsonic_get_json(
                client,
                &server,
                "updatePlaylist.view",
                &username,
                &token,
                &salt,
                &[
                    ("playlistId", pid),
                    ("public", if public { "true" } else { "false" }),
                ],
            )?;
            check_subsonic_response(&body)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                token,
                device_id,
                ..
            },
        ) => {
            let auth_header = format!("{}, Token=\"{token}\"", jellyfin_auth_header(&device_id));
            let resp = client
                .post(format!("{server}/Playlists/{pid}"))
                .header("Authorization", &auth_header)
                .header("X-Emby-Authorization", &auth_header)
                .json(&json!({ "IsPublic": public }))
                .send()
                .map_err(|e| SonoraError::Network {
                    reason: format!("Jellyfin playlist visibility failed: {e}"),
                })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "Jellyfin token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("Jellyfin returned {status}"),
                });
            }
            Ok(())
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_set_playlist_public(data_dir, pid, public)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn fetch_remote_playlist_is_public_impl(
    data_dir: &str,
    provider: &str,
    playlist_id: &str,
) -> Option<bool> {
    let pid = playlist_id.trim();
    if pid.is_empty() {
        return None;
    }
    let session = load_session(data_dir, provider)?;
    let client = http_client().ok()?;
    match (provider, session) {
        (
            "youtube",
            StoredSession::Youtube {
                guest: false,
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            let browse_id = if pid.starts_with("VL") {
                pid.to_string()
            } else {
                format!("VL{pid}")
            };
            let body = youtube_post(
                client,
                YT_BROWSE_URL,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({ "browseId": browse_id }),
            )
            .ok()?;
            fn find_privacy(v: &Value) -> Option<bool> {
                match v {
                    Value::Object(map) => {
                        if let Some(s) = map.get("privacy").and_then(Value::as_str) {
                            return match s {
                                "PUBLIC" => Some(true),
                                "PRIVATE" | "UNLISTED" => Some(false),
                                _ => None,
                            };
                        }
                        map.values().find_map(find_privacy)
                    }
                    Value::Array(arr) => arr.iter().find_map(find_privacy),
                    _ => None,
                }
            }
            find_privacy(&body)
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )
            .ok()?;
            let body = tidal_get_json(
                client,
                &token,
                &format!("/playlists/{pid}"),
                &[("countryCode", &cc)],
            )
            .ok()?;
            body.get("publicPlaylist").and_then(Value::as_bool)
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => {
            let body = subsonic_get_json(
                client,
                &server,
                "getPlaylist.view",
                &username,
                &token,
                &salt,
                &[("id", pid)],
            )
            .ok()?;
            body.pointer("/subsonic-response/playlist/public")
                .and_then(Value::as_bool)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                token,
                device_id,
                ..
            },
        ) => {
            let body = jellyfin_get_json(
                client,
                &server,
                &format!("/Playlists/{pid}"),
                &token,
                &device_id,
                &[],
            )
            .ok()?;
            body.get("IsPublic").and_then(Value::as_bool)
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_playlist_is_public(data_dir, pid)
        }
        _ => None,
    }
}

pub(crate) fn fetch_provider_favorite_albums_impl(
    data_dir: &str,
    provider: &str,
) -> Result<Vec<RemoteAlbum>, SonoraError> {
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Ok(Vec::new()),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            let mut body = youtube_post(
                client,
                YT_BROWSE_URL,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({ "browseId": "FEmusic_liked_albums" }),
            )?;
            let mut albums = Vec::new();
            let mut seen = std::collections::HashSet::new();
            let mut pages = 0usize;
            loop {
                for album in parse_youtube_albums(&body) {
                    if seen.insert(album.id.clone()) {
                        albums.push(album);
                    }
                }
                pages += 1;
                if pages >= 3 {
                    break;
                }
                let Some(token) = find_youtube_continuation(&body) else {
                    break;
                };
                body = youtube_post(
                    client,
                    YT_BROWSE_URL,
                    &cookies,
                    authuser,
                    page_id.as_deref(),
                    json!({ "continuation": token }),
                )?;
            }
            Ok(albums)
        }
        ("deezer", StoredSession::Deezer { arl }) => {
            let gw = deezer_gw_session(client, &arl)?;
            let body = deezer_gw_call(
                client,
                &gw,
                "deezer.pageProfile",
                json!({ "user_id": gw.user_id, "tab": "albums", "nb": 500 }),
            )?;
            let mut albums = Vec::new();
            if let Some(arr) = body
                .pointer("/results/TAB/albums/data")
                .and_then(Value::as_array)
            {
                for item in arr {
                    let Some(id) = item.get("ALB_ID").and_then(json_id) else {
                        continue;
                    };
                    let title = item
                        .get("ALB_TITLE")
                        .and_then(Value::as_str)
                        .unwrap_or("")
                        .trim()
                        .to_string();
                    if title.is_empty() {
                        continue;
                    }
                    let artist = item
                        .get("ART_NAME")
                        .and_then(Value::as_str)
                        .unwrap_or("")
                        .to_string();
                    let year = item
                        .get("DIGITAL_RELEASE_DATE")
                        .or_else(|| item.get("PHYSICAL_RELEASE_DATE"))
                        .and_then(Value::as_str)
                        .and_then(|d| d.get(..4))
                        .and_then(|y| y.parse::<u32>().ok());
                    let artwork_url = deezer_cover_url(
                        "cover",
                        item.get("ALB_PICTURE").and_then(Value::as_str),
                        500,
                    );
                    albums.push(RemoteAlbum {
                        id,
                        title,
                        artist,
                        year,
                        artwork_url,
                        provider: "deezer".to_string(),
                        release_type: "album".to_string(),
                    });
                }
            }
            Ok(albums)
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, uid, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            let body = tidal_get_json(
                client,
                &token,
                &format!("/users/{uid}/favorites/albums"),
                &[("countryCode", &cc), ("limit", "100")],
            )?;
            let raw_items: Vec<Value> = body
                .get("items")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .map(|row| row.get("item").cloned().unwrap_or_else(|| row.clone()))
                        .collect()
                })
                .unwrap_or_default();
            Ok(parse_tidal_albums(Some(&Value::Array(raw_items))))
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => {
            let body = subsonic_get_json(
                client,
                &server,
                "getStarred2.view",
                &username,
                &token,
                &salt,
                &[],
            )?;
            check_subsonic_response(&body)?;
            Ok(parse_subsonic_albums(
                body.pointer("/subsonic-response/starred2/album"),
                &server,
                &username,
                &token,
                &salt,
            ))
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => {
            let body = jellyfin_get_json(
                client,
                &server,
                &format!("/Users/{user_id}/Items"),
                &token,
                &device_id,
                &[
                    ("IncludeItemTypes", "MusicAlbum"),
                    ("Recursive", "true"),
                    ("IsFavorite", "true"),
                    ("Limit", "500"),
                ],
            )?;
            Ok(parse_jellyfin_albums(&server, body.get("Items")))
        }
        ("plex", StoredSession::Plex { token, .. }) => {
            let (uri, srv_token, section_key) =
                plex_resolve_music_section(client, data_dir, &token)?;
            let body = plex_get_json(
                client,
                &uri,
                &srv_token,
                &format!("/library/sections/{section_key}/all"),
                &[
                    ("type", "9"),
                    ("userRating", "10"),
                    ("X-Plex-Container-Size", "500"),
                ],
            )?;
            Ok(parse_plex_albums(&uri, &srv_token, &body))
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_favorite_albums(data_dir)
        }
        _ => Ok(Vec::new()),
    }
}

fn extract_yt_album_playlist_id(browse: &Value) -> Option<String> {
    fn pick_from(root: &Value) -> Option<String> {
        let mut candidates = Vec::new();
        for key in ["watchPlaylistEndpoint", "watchEndpoint"] {
            let mut objects = Vec::new();
            collect_objects_by_key(root, key, &mut objects);
            for obj in objects {
                if let Some(pid) = obj
                    .get("playlistId")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                {
                    candidates.push(pid.to_string());
                }
            }
        }
        candidates
            .iter()
            .find(|id| id.starts_with("OLAK5uy_"))
            .or_else(|| candidates.iter().find(|id| !id.starts_with("RDAMPL")))
            .or_else(|| candidates.first())
            .cloned()
    }
    // Search header before full browse tree because serde_json sorts keys and
    // secondaryContents (related albums) precedes tabs (the actual album header).
    let header = find_first_object(browse, "musicResponsiveHeaderRenderer")
        .or_else(|| find_first_object(browse, "musicDetailHeaderRenderer"));
    header.and_then(pick_from).or_else(|| pick_from(browse))
}

pub(crate) fn set_provider_album_favorite_impl(
    data_dir: &str,
    provider: &str,
    album_id: &str,
    liked: bool,
) -> Result<(), SonoraError> {
    let aid = album_id.trim();
    if aid.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty album id".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        ("youtube", StoredSession::Youtube { guest: true, .. }) => Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        }),
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                ..
            },
        ) => {
            let browse = youtube_post(
                client,
                YT_BROWSE_URL,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({ "browseId": aid }),
            )?;
            let playlist_id =
                extract_yt_album_playlist_id(&browse).ok_or_else(|| SonoraError::Parse {
                    reason: "YouTube Music album has no audio playlist id".to_string(),
                })?;
            let url = if liked {
                YT_LIKE_URL
            } else {
                YT_REMOVELIKE_URL
            };
            youtube_post(
                client,
                url,
                &cookies,
                authuser,
                page_id.as_deref(),
                json!({ "target": { "playlistId": playlist_id } }),
            )?;
            Ok(())
        }
        ("deezer", StoredSession::Deezer { arl }) => {
            let gw = deezer_gw_session(client, &arl)?;
            let method = if liked {
                "album.addFavorite"
            } else {
                "album.deleteFavorite"
            };
            deezer_gw_call(client, &gw, method, json!({ "ALB_ID": aid }))?;
            Ok(())
        }
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, uid, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            let resp = if liked {
                client
                    .post(format!("{TIDAL_API}/users/{uid}/favorites/albums"))
                    .query(&[("countryCode", cc.as_str())])
                    .bearer_auth(&token)
                    .form(&[("albumIds", aid)])
                    .send()
            } else {
                client
                    .delete(format!("{TIDAL_API}/users/{uid}/favorites/albums/{aid}"))
                    .query(&[("countryCode", cc.as_str())])
                    .bearer_auth(&token)
                    .send()
            }
            .map_err(|e| SonoraError::Network {
                reason: format!("TIDAL album favorite failed: {e}"),
            })?;
            let status = resp.status();
            if status.as_u16() == 401 {
                return Err(SonoraError::AuthExpired {
                    reason: "TIDAL token unauthorized".to_string(),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("TIDAL returned {status}"),
                });
            }
            Ok(())
        }
        (
            "subsonic",
            StoredSession::Subsonic {
                server,
                username,
                token,
                salt,
                ..
            },
        ) => {
            let endpoint = if liked { "star.view" } else { "unstar.view" };
            let body = subsonic_get_json(
                client,
                &server,
                endpoint,
                &username,
                &token,
                &salt,
                &[("albumId", aid)],
            )?;
            check_subsonic_response(&body)
        }
        (
            "jellyfin",
            StoredSession::Jellyfin {
                server,
                user_id,
                token,
                device_id,
                ..
            },
        ) => jellyfin_set_track_favorite(client, &server, &user_id, &token, &device_id, aid, liked),
        ("plex", StoredSession::Plex { token, .. }) => {
            plex_set_track_favorite(client, data_dir, &token, aid, liked)
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_set_album_favorite(data_dir, aid, liked)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn fetch_provider_share_url_impl(
    data_dir: &str,
    provider: &str,
    kind: &str,
    id: &str,
) -> Option<String> {
    if provider == "soundcloud" {
        return crate::soundcloud::soundcloud_permalink_url(data_dir, kind, id);
    }
    crate::links::provider_share_url_impl(provider, kind, id)
}

fn plex_server_machine_id(
    client: &reqwest::blocking::Client,
    uri: &str,
    srv_token: &str,
) -> Result<String, SonoraError> {
    let body = plex_get_json(client, uri, srv_token, "/", &[])?;
    body.pointer("/MediaContainer/machineIdentifier")
        .and_then(Value::as_str)
        .map(str::to_string)
        .ok_or_else(|| SonoraError::Parse {
            reason: "Plex server missing machineIdentifier".to_string(),
        })
}

// ---------- YouTube Music ----------

fn youtube_sapisid_hash_for_origin(cookies: &str, stamp: i64, origin: &str) -> Option<String> {
    let sapisid = cookies
        .split(';')
        .filter_map(|p| p.trim().split_once('='))
        .find_map(|(k, v)| {
            let k = k.trim();
            let v = v.trim();
            ((k == "SAPISID" || k == "__Secure-3PAPISID") && !v.is_empty()).then_some(v)
        })?;
    let digest = Sha1::digest(format!("{stamp} {sapisid} {origin}").as_bytes());
    let hex: String = digest.iter().map(|b| format!("{b:02x}")).collect();
    Some(format!("SAPISIDHASH {stamp}_{hex}"))
}

#[cfg_attr(not(test), allow(dead_code))]
fn youtube_sapisid_hash(cookies: &str, stamp: i64) -> Option<String> {
    youtube_sapisid_hash_for_origin(cookies, stamp, YT_ORIGIN)
}

fn yt_client_context(client_name: &str, client_version: &str, original_url: &str) -> Value {
    json!({
        "client": {
            "hl": "en",
            "gl": "US",
            "clientName": client_name,
            "clientVersion": client_version,
            "userAgent": YT_CHROME_UA,
            "utcOffsetMinutes": 0,
            "osName": "Windows",
            "osVersion": "10.0",
            "platform": "DESKTOP",
            "clientFormFactor": "UNKNOWN_FORM_FACTOR",
            "browserName": "Chrome",
            "browserVersion": "125.0.0.0",
            "originalUrl": original_url
        },
        "user": { "enableSafetyMode": false, "lockedSafetyMode": false },
        "request": { "useSsl": true, "internalExperimentFlags": [] }
    })
}

fn check_youtube_response_error(status_code: u16, value: &Value) -> Result<(), SonoraError> {
    if let Some(error) = value.get("error") {
        let code = error
            .get("code")
            .and_then(Value::as_u64)
            .unwrap_or(status_code as u64);
        let err_status = error.get("status").and_then(Value::as_str).unwrap_or("");
        let msg = error
            .get("message")
            .and_then(Value::as_str)
            .unwrap_or("unknown YouTube Music error");
        if status_code == 401
            || status_code == 403
            || code == 401
            || code == 403
            || err_status == "UNAUTHENTICATED"
            || err_status == "PERMISSION_DENIED"
        {
            return Err(SonoraError::AuthExpired {
                reason: format!("YouTube Music returned {code}: {msg}"),
            });
        }
        let reason = if code == 400 || err_status == "INVALID_ARGUMENT" {
            "YouTube Music rejected this request (HTTP 400)".to_string()
        } else {
            format!("YouTube Music returned HTTP {code}")
        };
        log::warn!("YouTube Music API error {code} ({err_status}): {msg}");
        return Err(SonoraError::Network { reason });
    }
    if status_code == 401 || status_code == 403 {
        return Err(SonoraError::AuthExpired {
            reason: format!("YouTube Music returned HTTP {status_code}"),
        });
    }
    if !(200..300).contains(&status_code) {
        return Err(SonoraError::Network {
            reason: format!("YouTube Music returned HTTP {status_code}"),
        });
    }
    Ok(())
}

struct YtPostSpec<'a> {
    origin: &'a str,
    client_id: &'a str,
    client_name: &'a str,
    client_version: &'a str,
}

const YT_REMIX_POST: YtPostSpec<'static> = YtPostSpec {
    origin: YT_ORIGIN,
    client_id: "67",
    client_name: "WEB_REMIX",
    client_version: YT_CLIENT_VERSION,
};

const YT_WEB_POST: YtPostSpec<'static> = YtPostSpec {
    origin: YT_WEB_ORIGIN,
    client_id: "1",
    client_name: "WEB",
    client_version: YT_WEB_VERSION,
};

fn youtube_post_with(
    client: &reqwest::blocking::Client,
    url: &str,
    spec: &YtPostSpec<'_>,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    mut payload: Value,
) -> Result<Value, SonoraError> {
    let is_guest = cookies.trim().is_empty();
    let auth = if is_guest {
        None
    } else {
        Some(
            youtube_sapisid_hash_for_origin(cookies, now_secs(), spec.origin).ok_or_else(|| {
                SonoraError::AuthExpired {
                    reason: "missing YouTube SAPISID cookie".to_string(),
                }
            })?,
        )
    };
    if let Some(obj) = payload.as_object_mut() {
        obj.entry("context".to_string()).or_insert_with(|| {
            yt_client_context(spec.client_name, spec.client_version, spec.origin)
        });
        if spec.origin == YT_ORIGIN {
            obj.entry("isAudioOnly".to_string()).or_insert(json!(true));
        }
    }
    let mut req = client
        .post(url)
        .header("Accept", "*/*")
        .header("Accept-Language", "*")
        .header("Content-Type", "application/json")
        .header("Origin", spec.origin)
        .header("Referer", format!("{}/", spec.origin))
        .header("X-Origin", spec.origin)
        .header("X-Youtube-Client-Name", spec.client_id)
        .header("X-Youtube-Client-Version", spec.client_version)
        .header("User-Agent", YT_CHROME_UA);
    if let Some(auth) = auth {
        req = req
            .header("Authorization", auth)
            .header("Cookie", cookies)
            .header("X-Goog-AuthUser", authuser.to_string());
        if let Some(page) = page_id.map(str::trim).filter(|s| !s.is_empty()) {
            req = req.header("X-Goog-PageId", page);
        }
    }
    let resp = req
        .json(&payload)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: if e.is_timeout() {
                "YouTube Music request timed out".to_string()
            } else if e.is_connect() {
                "Cannot reach YouTube Music".to_string()
            } else {
                "YouTube Music request failed".to_string()
            },
        })?;
    let status = resp.status();
    let bytes = resp.bytes().map_err(|e| SonoraError::Network {
        reason: if e.is_timeout() {
            "YouTube Music response timed out".to_string()
        } else {
            "YouTube Music response interrupted".to_string()
        },
    })?;
    let text_preview = String::from_utf8_lossy(&bytes[..bytes.len().min(512)]);
    if text_preview.contains("<title>Sorry...</title>") || text_preview.contains("/sorry/") {
        return Err(SonoraError::Network {
            reason: "YouTube blocked requests from this network".to_string(),
        });
    }
    let value: Value = match serde_json::from_slice(&bytes) {
        Ok(v) => v,
        Err(e) => {
            if status.as_u16() == 401 || status.as_u16() == 403 {
                return Err(SonoraError::AuthExpired {
                    reason: format!("YouTube Music returned {status}"),
                });
            }
            if !status.is_success() {
                return Err(SonoraError::Network {
                    reason: format!("YouTube Music returned {status}"),
                });
            }
            return Err(SonoraError::Parse {
                reason: format!("YouTube Music JSON error: {e}"),
            });
        }
    };
    check_youtube_response_error(status.as_u16(), &value)?;
    Ok(value)
}

fn youtube_post(
    client: &reqwest::blocking::Client,
    url: &str,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    payload: Value,
) -> Result<Value, SonoraError> {
    youtube_post_with(
        client,
        url,
        &YT_REMIX_POST,
        cookies,
        authuser,
        page_id,
        payload,
    )
}

fn find_first_object<'a>(value: &'a Value, key: &str) -> Option<&'a Value> {
    match value {
        Value::Object(map) => {
            if let Some(found) = map.get(key) {
                return Some(found);
            }
            for child in map.values() {
                if let Some(found) = find_first_object(child, key) {
                    return Some(found);
                }
            }
            None
        }
        Value::Array(items) => items.iter().find_map(|item| find_first_object(item, key)),
        _ => None,
    }
}

fn collect_objects_by_key<'a>(value: &'a Value, key: &str, out: &mut Vec<&'a Value>) {
    match value {
        Value::Object(map) => {
            if let Some(found) = map.get(key) {
                out.push(found);
            }
            for child in map.values() {
                collect_objects_by_key(child, key, out);
            }
        }
        Value::Array(items) => {
            for item in items {
                collect_objects_by_key(item, key, out);
            }
        }
        _ => {}
    }
}

fn youtube_account_avatar(node: &Value) -> Option<String> {
    for ptr in [
        "/accountPhoto/thumbnails",
        "/accountPhoto/thumbnail/thumbnails",
        "/thumbnail/thumbnails",
    ] {
        if let Some(url) = node
            .pointer(ptr)
            .and_then(Value::as_array)
            .and_then(|arr| arr.last())
            .and_then(|t| t.get("url"))
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            return Some(youtube_resized_cover(url, 256));
        }
    }
    None
}

fn parse_youtube_account_item(authuser: u32, item: &Value) -> Option<YoutubeAccountOption> {
    if item.get("isDisabled").and_then(Value::as_bool) == Some(true) {
        return None;
    }
    let detail = [
        item.pointer("/channelHandle/runs"),
        item.pointer("/email/runs"),
        item.pointer("/accountByline/runs"),
    ]
    .into_iter()
    .map(|runs| extract_runs_text(runs))
    .find(|s| !s.is_empty());
    let name_raw = extract_runs_text(item.pointer("/accountName/runs"));
    let name = if !name_raw.is_empty() {
        name_raw
    } else if let Some(d) = &detail {
        d.clone()
    } else {
        "YouTube Music".to_string()
    };
    let mut page_tokens = Vec::new();
    collect_objects_by_key(item, "pageIdToken", &mut page_tokens);
    let page_id = page_tokens
        .into_iter()
        .find_map(|tok| tok.get("pageId").and_then(Value::as_str))
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string);
    let avatar_url = youtube_account_avatar(item);
    Some(YoutubeAccountOption {
        authuser,
        page_id,
        name,
        detail,
        avatar_url,
    })
}

fn parse_youtube_accounts_list(authuser: u32, response: &Value) -> Vec<YoutubeAccountOption> {
    let mut items = Vec::new();
    collect_objects_by_key(response, "accountItem", &mut items);
    items
        .into_iter()
        .filter_map(|item| parse_youtube_account_item(authuser, item))
        .collect()
}

type YtAccountInfo = (String, Option<String>, Option<String>);

fn youtube_account_menu(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
) -> Result<Option<YtAccountInfo>, SonoraError> {
    let body = youtube_post(
        client,
        YT_ACCOUNT_MENU_URL,
        cookies,
        authuser,
        page_id,
        json!({}),
    )?;
    let Some(header) = find_first_object(&body, "activeAccountHeaderRenderer") else {
        return Ok(None);
    };
    let detail = [
        header.pointer("/channelHandle/runs"),
        header.pointer("/email/runs"),
        header.pointer("/accountByline/runs"),
    ]
    .into_iter()
    .map(|runs| extract_runs_text(runs))
    .find(|s| !s.is_empty());
    let name = extract_runs_text(header.pointer("/accountName/runs"));
    let resolved = if !name.is_empty() {
        name
    } else if let Some(d) = &detail {
        d.clone()
    } else {
        "YouTube Music".to_string()
    };
    let avatar_url = youtube_account_avatar(header);
    Ok(Some((resolved, detail, avatar_url)))
}

pub(crate) fn fetch_youtube_account_profile(
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
) -> Option<(String, Option<String>, Option<String>)> {
    let client = http_client().ok()?;
    youtube_account_menu(client, cookies, authuser, page_id)
        .ok()
        .flatten()
}

pub(crate) fn list_youtube_accounts_impl(
    raw_cookies: &str,
) -> Result<Vec<YoutubeAccountOption>, SonoraError> {
    let cookies = extract_youtube_cookies(raw_cookies)
        .map_err(|reason| SonoraError::AuthExpired { reason })?;
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    let mut found = Vec::new();
    let mut seen = std::collections::HashSet::new();
    let mut first_error: Option<SonoraError> = None;

    for index in 0..8usize {
        let resp = youtube_post_with(
            client,
            YT_ACCOUNTS_LIST_URL,
            &YT_WEB_POST,
            &cookies,
            index,
            None,
            json!({ "requestType": "ACCOUNTS_LIST_REQUEST_TYPE_ACCOUNT_SWITCHER" }),
        );
        let parsed = match resp {
            Ok(body) => parse_youtube_accounts_list(index as u32, &body),
            Err(err) => {
                if index == 0 {
                    first_error = Some(err);
                }
                break;
            }
        };
        let before = found.len();
        for opt in parsed {
            let dedup_key = (opt.page_id.clone(), opt.name.clone(), opt.detail.clone());
            if seen.insert(dedup_key) {
                found.push(opt);
            }
        }
        if found.len() == before {
            break;
        }
    }

    if found.is_empty() {
        match youtube_account_menu(client, &cookies, 0, None) {
            Ok(Some((name, detail, avatar_url))) => {
                found.push(YoutubeAccountOption {
                    authuser: 0,
                    page_id: None,
                    name,
                    detail,
                    avatar_url,
                });
            }
            Ok(None) => {
                if let Some(err) = first_error {
                    return Err(err);
                }
                return Err(SonoraError::AuthExpired {
                    reason: "YouTube Music cookies are not signed in".to_string(),
                });
            }
            Err(err) => return Err(first_error.unwrap_or(err)),
        }
    }

    Ok(found)
}

fn find_youtube_continuation(root: &Value) -> Option<String> {
    for key in [
        "musicPlaylistShelfRenderer",
        "musicShelfRenderer",
        "musicPlaylistShelfContinuation",
        "musicShelfContinuation",
        "gridRenderer",
        "gridContinuation",
    ] {
        let mut nodes = Vec::new();
        collect_objects_by_key(root, key, &mut nodes);
        for node in nodes {
            if let Some(token) = node
                .pointer("/continuations/0/nextContinuationData/continuation")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
            {
                return Some(token.to_string());
            }
            if let Some(contents) = node.get("contents").and_then(Value::as_array) {
                for item in contents {
                    if let Some(token) = item
                        .pointer("/continuationItemRenderer/continuationEndpoint/continuationCommand/token")
                        .and_then(Value::as_str)
                        .filter(|s| !s.is_empty())
                    {
                        return Some(token.to_string());
                    }
                }
            }
        }
    }
    let mut items = Vec::new();
    collect_objects_by_key(root, "continuationItemRenderer", &mut items);
    for item in items {
        if let Some(token) = item
            .pointer("/continuationEndpoint/continuationCommand/token")
            .and_then(Value::as_str)
            .filter(|s| !s.is_empty())
        {
            return Some(token.to_string());
        }
    }
    None
}

fn youtube_browse_tracks(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    browse_id: &str,
    max_pages: usize,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let mut body = youtube_post(
        client,
        YT_BROWSE_URL,
        cookies,
        authuser,
        page_id,
        json!({ "browseId": browse_id }),
    )?;
    let mut tracks = Vec::new();
    let mut seen = std::collections::HashSet::new();
    let mut pages = 0usize;
    loop {
        collect_youtube_renderers(&body, &mut tracks, &mut seen);
        pages += 1;
        if pages >= max_pages {
            break;
        }
        let Some(token) = find_youtube_continuation(&body) else {
            break;
        };
        body = youtube_post(
            client,
            YT_BROWSE_URL,
            cookies,
            authuser,
            page_id,
            json!({ "continuation": token }),
        )?;
    }
    Ok(tracks)
}

fn youtube_liked_tracks(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    youtube_browse_tracks(client, cookies, authuser, page_id, "VLLM", 10)
}

fn youtube_library(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    for (browse_id, max_pages) in [
        ("VLLM", 10usize),
        ("FEmusic_liked_videos", 5usize),
        ("FEmusic_library_landing", 2usize),
    ] {
        let tracks =
            youtube_browse_tracks(client, cookies, authuser, page_id, browse_id, max_pages)?;
        if !tracks.is_empty() {
            return Ok(tracks);
        }
    }
    // Verify the session is truly signed in before reporting an empty library.
    if youtube_account_menu(client, cookies, authuser, page_id)?.is_none() {
        return Err(SonoraError::AuthExpired {
            reason: "YouTube Music session is not signed in".to_string(),
        });
    }
    Ok(Vec::new())
}

fn youtube_playlists(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
) -> Result<Vec<RemotePlaylist>, SonoraError> {
    let mut body = youtube_post(
        client,
        YT_BROWSE_URL,
        cookies,
        authuser,
        page_id,
        json!({ "browseId": "FEmusic_liked_playlists" }),
    )?;
    let mut playlists = Vec::new();
    let mut seen = std::collections::HashSet::new();
    let mut pages = 0usize;
    loop {
        collect_youtube_playlists(&body, &mut playlists, &mut seen);
        pages += 1;
        if pages >= 3 {
            break;
        }
        let Some(token) = find_youtube_continuation(&body) else {
            break;
        };
        body = youtube_post(
            client,
            YT_BROWSE_URL,
            cookies,
            authuser,
            page_id,
            json!({ "continuation": token }),
        )?;
    }
    Ok(playlists)
}

fn youtube_playlist_tracks(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    playlist_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let trimmed = playlist_id.trim();
    if trimmed.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty playlist id".to_string(),
        });
    }
    let browse_id =
        if trimmed.starts_with("VL") || trimmed.starts_with("FE") || trimmed.starts_with("MP") {
            trimmed.to_string()
        } else {
            format!("VL{trimmed}")
        };
    youtube_browse_tracks(client, cookies, authuser, page_id, &browse_id, 10)
}

fn collect_youtube_playlists(
    value: &Value,
    out: &mut Vec<RemotePlaylist>,
    seen: &mut std::collections::HashSet<String>,
) {
    match value {
        Value::Object(map) => {
            if let Some(renderer) = map.get("musicTwoRowItemRenderer")
                && let Some(playlist) = parse_yt_two_row_playlist(renderer)
                && seen.insert(playlist.id.clone())
            {
                out.push(playlist);
            } else if let Some(renderer) = map.get("musicResponsiveListItemRenderer")
                && let Some(playlist) = parse_yt_responsive_playlist(renderer)
                && seen.insert(playlist.id.clone())
            {
                out.push(playlist);
            }
            for child in map.values() {
                collect_youtube_playlists(child, out, seen);
            }
        }
        Value::Array(items) => {
            for item in items {
                collect_youtube_playlists(item, out, seen);
            }
        }
        _ => {}
    }
}

fn is_youtube_playlist_browse_id(browse_id: &str) -> bool {
    !browse_id.is_empty() && browse_id != "SE" && browse_id != "VLSE"
}

fn parse_playlist_track_count(subtitle: &str) -> u32 {
    for part in subtitle.split(['•', '·']) {
        let lower = part.to_lowercase();
        let has_track_word = lower.contains("song")
            || lower.contains("track")
            || lower.contains("трек")
            || lower.contains("пес")
            || lower.contains("video")
            || lower.contains("видео");
        if has_track_word
            && let Some(num) = part
                .split_whitespace()
                .find_map(|tok| tok.replace([',', '.'], "").parse::<u32>().ok())
        {
            return num;
        }
    }
    0
}

fn parse_yt_two_row_playlist(r: &Value) -> Option<RemotePlaylist> {
    let browse_id = r
        .pointer("/navigationEndpoint/browseEndpoint/browseId")
        .and_then(Value::as_str)
        .map(str::trim)?;
    if !is_youtube_playlist_browse_id(browse_id) {
        return None;
    }
    let page_type = r
        .pointer("/navigationEndpoint/browseEndpoint/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
        .and_then(Value::as_str);
    if let Some(pt) = page_type
        && pt != "MUSIC_PAGE_TYPE_PLAYLIST"
    {
        return None;
    }
    if page_type.is_none() && !browse_id.starts_with("VL") && browse_id != "FEmusic_liked_videos" {
        return None;
    }
    let title = extract_runs_text(r.pointer("/title/runs"));
    if title.is_empty() {
        return None;
    }
    let subtitle = extract_runs_text(r.pointer("/subtitle/runs"));
    let track_count = parse_playlist_track_count(&subtitle);
    let artwork_url = youtube_last_thumbnail(
        r,
        "/thumbnailRenderer/musicThumbnailRenderer/thumbnail/thumbnails",
    );
    Some(RemotePlaylist {
        id: browse_id.to_string(),
        title,
        subtitle,
        track_count,
        artwork_url,
        provider: "youtube".to_string(),
    })
}

fn parse_youtube_playlists(root: &Value) -> Vec<RemotePlaylist> {
    let mut out = Vec::new();
    let mut seen = std::collections::HashSet::new();
    collect_youtube_playlists(root, &mut out, &mut seen);
    out
}

fn parse_yt_responsive_playlist(r: &Value) -> Option<RemotePlaylist> {
    let endpoint = r.pointer("/navigationEndpoint/browseEndpoint").or_else(|| {
        r.pointer("/flexColumns/0/musicResponsiveListItemFlexColumnRenderer/text/runs/0/navigationEndpoint/browseEndpoint")
    })?;
    let browse_id = endpoint
        .get("browseId")
        .and_then(Value::as_str)
        .map(str::trim)?;
    if !is_youtube_playlist_browse_id(browse_id) {
        return None;
    }
    let page_type = endpoint
        .pointer("/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
        .and_then(Value::as_str);
    if let Some(pt) = page_type
        && pt != "MUSIC_PAGE_TYPE_PLAYLIST"
    {
        return None;
    }
    if page_type.is_none() && !browse_id.starts_with("VL") {
        return None;
    }
    let flex = r.get("flexColumns").and_then(Value::as_array)?;
    let title = extract_runs_text(
        flex.first()?
            .pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs"),
    );
    if title.is_empty() {
        return None;
    }
    let subtitle = extract_runs_text(
        flex.get(1)
            .and_then(|c| c.pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs")),
    );
    let track_count = parse_playlist_track_count(&subtitle);
    let artwork_url =
        youtube_last_thumbnail(r, "/thumbnail/musicThumbnailRenderer/thumbnail/thumbnails");
    Some(RemotePlaylist {
        id: browse_id.to_string(),
        title,
        subtitle,
        track_count,
        artwork_url,
        provider: "youtube".to_string(),
    })
}

fn youtube_next_station(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    video_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let body = youtube_post(
        client,
        YT_NEXT_URL,
        cookies,
        authuser,
        page_id,
        json!({
            "videoId": video_id,
            "playlistId": format!("RDAMVM{video_id}"),
            "enablePersistentPlaylistPanel": true,
            "tunerSettingValue": "AUTOMIX_SETTING_NORMAL",
        }),
    )?;
    Ok(parse_youtube_panel_tracks(&body, Some(video_id)))
}

fn parse_youtube_panel_tracks(root: &Value, exclude_video_id: Option<&str>) -> Vec<RemoteTrack> {
    let mut renderers = Vec::new();
    collect_objects_by_key(root, "playlistPanelVideoRenderer", &mut renderers);
    let mut out = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for renderer in renderers {
        if let Some(track) = parse_yt_panel_track(renderer) {
            if exclude_video_id.is_some_and(|ex| ex == track.id) {
                continue;
            }
            if seen.insert(track.id.clone()) {
                out.push(track);
            }
        }
    }
    out
}

fn yt_has_explicit_badge(r: &Value) -> bool {
    ["badges", "subtitleBadges"].iter().any(|key| {
        r.get(*key).and_then(Value::as_array).is_some_and(|arr| {
            arr.iter().any(|badge| {
                badge
                    .pointer("/musicInlineBadgeRenderer/icon/iconType")
                    .and_then(Value::as_str)
                    == Some("MUSIC_EXPLICIT_BADGE")
            })
        })
    })
}

fn deezer_is_explicit(item: &Value) -> bool {
    ["explicit_lyrics", "EXPLICIT_LYRICS"]
        .iter()
        .any(|key| match item.get(*key) {
            Some(Value::Bool(b)) => *b,
            Some(Value::Number(n)) => n.as_i64().is_some_and(|v| v > 0),
            Some(Value::String(s)) => {
                matches!(s.trim().to_ascii_lowercase().as_str(), "1" | "true")
            }
            _ => false,
        })
}

fn parse_yt_panel_track(r: &Value) -> Option<RemoteTrack> {
    let video_id = r
        .get("videoId")
        .and_then(Value::as_str)
        .or_else(|| {
            r.pointer("/navigationEndpoint/watchEndpoint/videoId")
                .and_then(Value::as_str)
        })?
        .trim()
        .to_string();
    if video_id.is_empty() {
        return None;
    }
    let title = extract_runs_text(r.pointer("/title/runs"));
    if title.is_empty() {
        return None;
    }
    let byline = extract_runs_text(
        r.pointer("/shortBylineText/runs")
            .or_else(|| r.pointer("/longBylineText/runs")),
    );
    let parts: Vec<&str> = byline
        .split(['•', '·'])
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .collect();
    let artist = parts
        .first()
        .copied()
        .unwrap_or("YouTube Music")
        .to_string();
    let album = parts
        .get(1)
        .copied()
        .filter(|s| parse_duration_label_ms(s).is_none() && !s.chars().all(|c| c.is_ascii_digit()))
        .unwrap_or("")
        .to_string();
    let length_label = extract_runs_text(r.pointer("/lengthText/runs"));
    let duration_ms = parse_duration_label_ms(&length_label).unwrap_or(0);
    let artwork_url = youtube_last_thumbnail(r, "/thumbnail/thumbnails");
    Some(RemoteTrack {
        id: video_id,
        title,
        artist,
        album,
        duration_ms,
        artwork_url,
        provider: "youtube".to_string(),
        explicit: yt_has_explicit_badge(r),
    })
}

fn merge_parallel_search(
    tracks_res: Result<Vec<RemoteTrack>, SonoraError>,
    albums_res: Result<Vec<RemoteAlbum>, SonoraError>,
    artists_res: Result<Vec<RemoteArtist>, SonoraError>,
    playlists_res: Result<Vec<RemotePlaylist>, SonoraError>,
) -> Result<RemoteSearchResults, SonoraError> {
    for err in [
        tracks_res.as_ref().err(),
        albums_res.as_ref().err(),
        artists_res.as_ref().err(),
        playlists_res.as_ref().err(),
    ]
    .into_iter()
    .flatten()
    {
        if matches!(err, SonoraError::AuthExpired { .. }) {
            return Err(err.clone());
        }
    }
    if let (Err(err), Err(_), Err(_), Err(_)) =
        (&tracks_res, &albums_res, &artists_res, &playlists_res)
    {
        return Err(err.clone());
    }
    Ok(RemoteSearchResults {
        tracks: tracks_res.unwrap_or_default(),
        albums: albums_res.unwrap_or_default(),
        artists: artists_res.unwrap_or_default(),
        playlists: playlists_res.unwrap_or_default(),
    })
}

fn youtube_search_all(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    query: &str,
) -> Result<RemoteSearchResults, SonoraError> {
    let (tracks_res, albums_res, artists_res, playlists_res) = std::thread::scope(|s| {
        let t_h = s.spawn(|| {
            youtube_post(
                client,
                YT_SEARCH_URL,
                cookies,
                authuser,
                page_id,
                json!({ "query": query, "params": YT_SONGS_SEARCH_PARAMS }),
            )
            .map(|body| parse_youtube_tracks(&body))
        });
        let al_h = s.spawn(|| {
            youtube_post(
                client,
                YT_SEARCH_URL,
                cookies,
                authuser,
                page_id,
                json!({ "query": query, "params": YT_ALBUMS_SEARCH_PARAMS }),
            )
            .map(|body| parse_youtube_albums(&body))
        });
        let ar_h = s.spawn(|| {
            youtube_post(
                client,
                YT_SEARCH_URL,
                cookies,
                authuser,
                page_id,
                json!({ "query": query, "params": YT_ARTISTS_SEARCH_PARAMS }),
            )
            .map(|body| parse_youtube_artists(&body))
        });
        let pl_h = s.spawn(|| {
            youtube_post(
                client,
                YT_SEARCH_URL,
                cookies,
                authuser,
                page_id,
                json!({ "query": query, "params": YT_PLAYLISTS_SEARCH_PARAMS }),
            )
            .map(|body| parse_youtube_playlists(&body))
        });
        (
            t_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
            al_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
            ar_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
            pl_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
        )
    });

    merge_parallel_search(tracks_res, albums_res, artists_res, playlists_res)
}

const YT_COVER_LARGE_EDGE: u32 = 1200;

fn youtube_resized_cover(url: &str, edge: u32) -> String {
    let Some((base, options)) = url.rsplit_once('=') else {
        return url.to_owned();
    };
    if !base.contains(".googleusercontent.com/") {
        return url.to_owned();
    }
    let size = |prefix: char| {
        options
            .split('-')
            .find_map(|option| option.strip_prefix(prefix)?.parse::<u32>().ok())
    };
    let (Some(width), Some(height)) = (size('w'), size('h')) else {
        return url.to_owned();
    };
    let longer = width.max(height);
    if longer == 0 || longer >= edge {
        return url.to_owned();
    }
    let scale = |side: u32| u64::from(side) * u64::from(edge) / u64::from(longer);
    let numeric = |option: &str, prefix: char| {
        option
            .strip_prefix(prefix)
            .is_some_and(|value| value.parse::<u32>().is_ok())
    };
    let options = options
        .split('-')
        .map(|option| {
            if numeric(option, 'w') {
                format!("w{}", scale(width))
            } else if numeric(option, 'h') {
                format!("h{}", scale(height))
            } else {
                option.to_owned()
            }
        })
        .collect::<Vec<_>>()
        .join("-");
    format!("{base}={options}")
}

fn youtube_last_thumbnail(node: &Value, pointer: &str) -> Option<String> {
    node.pointer(pointer)
        .and_then(Value::as_array)
        .and_then(|arr| arr.last())
        .and_then(|t| t.get("url"))
        .and_then(Value::as_str)
        .map(|url| youtube_resized_cover(url, YT_COVER_LARGE_EDGE))
}

fn parse_yt_album_meta(
    runs: Option<&Value>,
    default_artist: Option<&str>,
) -> (String, Option<u32>) {
    let Some(arr) = runs.and_then(Value::as_array) else {
        return (default_artist.unwrap_or("").to_string(), None);
    };
    let linked_artists: Vec<&str> = arr
        .iter()
        .filter_map(|run| {
            let id = run
                .pointer("/navigationEndpoint/browseEndpoint/browseId")
                .and_then(Value::as_str)?;
            if id.starts_with("UC") {
                run.get("text").and_then(Value::as_str)
            } else {
                None
            }
        })
        .collect();

    let joined: String = arr
        .iter()
        .filter_map(|r| r.get("text").and_then(Value::as_str))
        .collect();
    let mut year = None;
    let mut fallback_parts = Vec::new();
    for seg in joined
        .split(['•', '·'])
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        if seg.len() == 4
            && seg.chars().all(|c| c.is_ascii_digit())
            && let Ok(y) = seg.parse::<u32>()
            && (1900..=2100).contains(&y)
        {
            year = year.or(Some(y));
            continue;
        }
        if matches!(
            seg.to_lowercase().as_str(),
            "album" | "single" | "ep" | "compilation"
        ) {
            continue;
        }
        fallback_parts.push(seg);
    }

    let artist = if !linked_artists.is_empty() {
        linked_artists.join(", ")
    } else if !fallback_parts.is_empty() {
        fallback_parts.join(", ")
    } else {
        default_artist.unwrap_or("").to_string()
    };
    (artist, year)
}

fn parse_yt_responsive_album(r: &Value) -> Option<RemoteAlbum> {
    let browse_id = r
        .pointer("/navigationEndpoint/browseEndpoint/browseId")
        .and_then(Value::as_str)
        .map(str::trim)?;
    let page_type = r
        .pointer("/navigationEndpoint/browseEndpoint/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
        .and_then(Value::as_str);
    if page_type != Some("MUSIC_PAGE_TYPE_ALBUM") && !browse_id.starts_with("MPR") {
        return None;
    }
    let flex = r.get("flexColumns").and_then(Value::as_array)?;
    let title = extract_runs_text(
        flex.first()?
            .pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs"),
    );
    if title.is_empty() {
        return None;
    }
    let runs = flex
        .get(1)
        .and_then(|c| c.pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs"));
    let (artist, year) = parse_yt_album_meta(runs, None);
    let release_type = yt_release_type_from_runs(runs);
    let artwork_url =
        youtube_last_thumbnail(r, "/thumbnail/musicThumbnailRenderer/thumbnail/thumbnails");
    Some(RemoteAlbum {
        id: browse_id.to_string(),
        title,
        artist,
        year,
        artwork_url,
        provider: "youtube".to_string(),
        release_type,
    })
}

fn parse_yt_two_row_album(r: &Value, default_artist: Option<&str>) -> Option<RemoteAlbum> {
    let browse_id = r
        .pointer("/navigationEndpoint/browseEndpoint/browseId")
        .and_then(Value::as_str)
        .map(str::trim)?;
    if !browse_id.starts_with("MPR") && !browse_id.starts_with("FEmusic_library") {
        return None;
    }
    let title = extract_runs_text(r.pointer("/title/runs"));
    if title.is_empty() {
        return None;
    }
    let sub_runs = r.pointer("/subtitle/runs");
    let (artist, year) = parse_yt_album_meta(sub_runs, default_artist);
    let release_type = yt_release_type_from_runs(sub_runs);
    let artwork_url = youtube_last_thumbnail(
        r,
        "/thumbnailRenderer/musicThumbnailRenderer/thumbnail/thumbnails",
    );
    Some(RemoteAlbum {
        id: browse_id.to_string(),
        title,
        artist,
        year,
        artwork_url,
        provider: "youtube".to_string(),
        release_type,
    })
}

fn collect_youtube_albums(
    value: &Value,
    default_artist: Option<&str>,
    out: &mut Vec<RemoteAlbum>,
    seen: &mut std::collections::HashSet<String>,
) {
    match value {
        Value::Object(map) => {
            if let Some(renderer) = map.get("musicResponsiveListItemRenderer")
                && let Some(album) = parse_yt_responsive_album(renderer)
                && seen.insert(album.id.clone())
            {
                out.push(album);
            } else if let Some(renderer) = map.get("musicTwoRowItemRenderer")
                && let Some(album) = parse_yt_two_row_album(renderer, default_artist)
                && seen.insert(album.id.clone())
            {
                out.push(album);
            }
            for child in map.values() {
                collect_youtube_albums(child, default_artist, out, seen);
            }
        }
        Value::Array(items) => {
            for item in items {
                collect_youtube_albums(item, default_artist, out, seen);
            }
        }
        _ => {}
    }
}

fn parse_youtube_albums(root: &Value) -> Vec<RemoteAlbum> {
    let mut out = Vec::new();
    let mut seen = std::collections::HashSet::new();
    collect_youtube_albums(root, None, &mut out, &mut seen);
    out
}

fn parse_yt_responsive_artist(r: &Value) -> Option<RemoteArtist> {
    let browse_id = r
        .pointer("/navigationEndpoint/browseEndpoint/browseId")
        .and_then(Value::as_str)
        .or_else(|| {
            r.pointer("/flexColumns/0/musicResponsiveListItemFlexColumnRenderer/text/runs/0/navigationEndpoint/browseEndpoint/browseId")
                .and_then(Value::as_str)
        })?
        .trim();
    if !browse_id.starts_with("UC") {
        return None;
    }
    let flex = r.get("flexColumns").and_then(Value::as_array)?;
    let name = extract_runs_text(
        flex.first()?
            .pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs"),
    );
    if name.is_empty() {
        return None;
    }
    let raw_sub = extract_runs_text(
        flex.get(1)
            .and_then(|c| c.pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs")),
    );
    let mut parts: Vec<&str> = raw_sub
        .split(['•', '·'])
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .collect();
    if parts.len() >= 2 && parts[0].eq_ignore_ascii_case("artist") {
        parts.remove(0);
    }
    let subtitle = parts.join(" · ");
    let artwork_url =
        youtube_last_thumbnail(r, "/thumbnail/musicThumbnailRenderer/thumbnail/thumbnails");
    Some(RemoteArtist {
        id: browse_id.to_string(),
        name,
        subtitle,
        artwork_url,
        provider: "youtube".to_string(),
    })
}

fn parse_youtube_artists(root: &Value) -> Vec<RemoteArtist> {
    let mut renderers = Vec::new();
    collect_objects_by_key(root, "musicResponsiveListItemRenderer", &mut renderers);
    let mut out = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for r in renderers {
        if let Some(artist) = parse_yt_responsive_artist(r)
            && seen.insert(artist.id.clone())
        {
            out.push(artist);
        }
    }
    out
}

fn youtube_album_tracks(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    album_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let body = youtube_post(
        client,
        YT_BROWSE_URL,
        cookies,
        authuser,
        page_id,
        json!({ "browseId": album_id }),
    )?;
    let header = find_first_object(&body, "musicResponsiveHeaderRenderer")
        .or_else(|| find_first_object(&body, "musicDetailHeaderRenderer"));
    let header_title = header
        .map(|h| extract_runs_text(h.pointer("/title/runs")))
        .unwrap_or_default();
    let header_artist = header
        .map(|h| {
            let strap = extract_runs_text(h.pointer("/straplineTextOne/runs"));
            if !strap.is_empty() {
                strap
            } else {
                parse_yt_album_meta(h.pointer("/subtitle/runs"), None).0
            }
        })
        .unwrap_or_default();
    let header_art = header.and_then(|h| {
        youtube_last_thumbnail(h, "/thumbnail/musicThumbnailRenderer/thumbnail/thumbnails").or_else(
            || {
                youtube_last_thumbnail(
                    h,
                    "/thumbnail/croppedSquareThumbnailRenderer/thumbnail/thumbnails",
                )
            },
        )
    });

    let mut tracks = parse_youtube_tracks(&body);
    for track in &mut tracks {
        if (track.artist.is_empty() || track.artist == "YouTube Music") && !header_artist.is_empty()
        {
            track.artist = header_artist.clone();
        }
        if track.album.is_empty() && !header_title.is_empty() {
            track.album = header_title.clone();
        }
        if track.artwork_url.is_none() {
            track.artwork_url = header_art.clone();
        }
    }
    Ok(tracks)
}

fn youtube_artist_detail(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    artist_id: &str,
) -> Result<RemoteArtistDetail, SonoraError> {
    let body = youtube_post(
        client,
        YT_BROWSE_URL,
        cookies,
        authuser,
        page_id,
        json!({ "browseId": artist_id }),
    )?;
    let header = find_first_object(&body, "musicImmersiveHeaderRenderer")
        .or_else(|| find_first_object(&body, "musicVisualHeaderRenderer"))
        .or_else(|| find_first_object(&body, "musicHeaderRenderer"));
    let name = header
        .map(|h| extract_runs_text(h.pointer("/title/runs")))
        .filter(|s| !s.is_empty())
        .unwrap_or_else(|| "Artist".to_string());
    let subtitle = header
        .map(|h| {
            extract_runs_text(
                h.pointer("/subscriptionButton/subscribeButtonRenderer/subscriberCountText/runs"),
            )
        })
        .unwrap_or_default();
    let artwork_url = header.and_then(|h| {
        youtube_last_thumbnail(h, "/thumbnail/musicThumbnailRenderer/thumbnail/thumbnails")
    });
    let biography = header
        .map(|h| extract_runs_text(h.pointer("/description/runs")))
        .and_then(|s| clean_biography_text(&s));

    let mut top_tracks = Vec::new();
    let mut seen_tracks = std::collections::HashSet::new();
    let mut shelves = Vec::new();
    collect_objects_by_key(&body, "musicShelfRenderer", &mut shelves);
    for shelf in shelves {
        collect_youtube_renderers(shelf, &mut top_tracks, &mut seen_tracks);
    }
    if top_tracks.is_empty() {
        collect_youtube_renderers(&body, &mut top_tracks, &mut seen_tracks);
    }
    for track in &mut top_tracks {
        if track.artist.is_empty() || track.artist == "YouTube Music" {
            track.artist = name.clone();
        }
    }

    let mut albums = Vec::new();
    let mut seen_albums = std::collections::HashSet::new();
    let mut carousels = Vec::new();
    collect_objects_by_key(&body, "musicCarouselShelfRenderer", &mut carousels);
    for carousel in carousels {
        let shelf_title = extract_runs_text(
            carousel.pointer("/header/musicCarouselShelfBasicHeaderRenderer/title/runs"),
        )
        .to_ascii_lowercase();
        let before = albums.len();
        collect_youtube_albums(carousel, Some(&name), &mut albums, &mut seen_albums);
        if shelf_title.contains("single") || shelf_title.contains("ep") {
            for alb in &mut albums[before..] {
                if alb.release_type == "album" {
                    alb.release_type = "single".to_string();
                }
            }
        }
    }

    Ok(RemoteArtistDetail {
        artist: RemoteArtist {
            id: artist_id.to_string(),
            name,
            subtitle,
            artwork_url,
            provider: "youtube".to_string(),
        },
        top_tracks,
        albums,
        appears_on: Vec::new(),
        biography,
    })
}

fn parse_youtube_tracks(root: &Value) -> Vec<RemoteTrack> {
    let mut out = Vec::new();
    let mut seen = std::collections::HashSet::new();
    collect_youtube_renderers(root, &mut out, &mut seen);
    out
}

fn collect_youtube_renderers(
    value: &Value,
    out: &mut Vec<RemoteTrack>,
    seen: &mut std::collections::HashSet<String>,
) {
    match value {
        Value::Object(map) => {
            if let Some(renderer) = map.get("musicResponsiveListItemRenderer")
                && let Some(track) = parse_yt_renderer(renderer)
                && seen.insert(track.id.clone())
            {
                out.push(track);
            } else if let Some(renderer) = map.get("musicTwoRowItemRenderer")
                && let Some(track) = parse_yt_two_row_track(renderer)
                && seen.insert(track.id.clone())
            {
                out.push(track);
            }
            for child in map.values() {
                collect_youtube_renderers(child, out, seen);
            }
        }
        Value::Array(items) => {
            for item in items {
                collect_youtube_renderers(item, out, seen);
            }
        }
        _ => {}
    }
}

fn parse_yt_two_row_track(r: &Value) -> Option<RemoteTrack> {
    let video_id = r
        .pointer("/navigationEndpoint/watchEndpoint/videoId")
        .and_then(Value::as_str)
        .or_else(|| {
            r.pointer("/thumbnailOverlay/musicItemThumbnailOverlayRenderer/content/musicPlayButtonRenderer/playNavigationEndpoint/watchEndpoint/videoId")
                .and_then(Value::as_str)
        })?
        .to_string();
    if video_id.is_empty() {
        return None;
    }
    let title = extract_runs_text(r.pointer("/title/runs"));
    if title.is_empty() {
        return None;
    }
    let subtitle = extract_runs_text(r.pointer("/subtitle/runs"));
    let mut parts = subtitle
        .split(['•', '·'])
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .collect::<Vec<_>>();
    if parts.len() >= 2
        && matches!(
            parts[0].to_lowercase().as_str(),
            "song" | "video" | "трек" | "видео"
        )
    {
        parts.remove(0);
    }
    let artist = parts
        .first()
        .copied()
        .unwrap_or("YouTube Music")
        .to_string();
    let album = parts.get(1).copied().unwrap_or("").to_string();
    let artwork_url = youtube_last_thumbnail(
        r,
        "/thumbnailRenderer/musicThumbnailRenderer/thumbnail/thumbnails",
    );
    Some(RemoteTrack {
        id: video_id,
        title,
        artist,
        album,
        duration_ms: 0,
        artwork_url,
        provider: "youtube".to_string(),
        explicit: yt_has_explicit_badge(r),
    })
}

fn parse_yt_renderer(r: &Value) -> Option<RemoteTrack> {
    let video_id = r
        .pointer("/playlistItemData/videoId")
        .and_then(Value::as_str)
        .or_else(|| {
            r.pointer("/overlay/musicItemThumbnailOverlayRenderer/content/musicPlayButtonRenderer/playNavigationEndpoint/watchEndpoint/videoId")
                .and_then(Value::as_str)
        })
        .or_else(|| {
            r.pointer("/flexColumns/0/musicResponsiveListItemFlexColumnRenderer/text/runs/0/navigationEndpoint/watchEndpoint/videoId")
                .and_then(Value::as_str)
        })
        .or_else(|| {
            r.pointer("/navigationEndpoint/watchEndpoint/videoId")
                .and_then(Value::as_str)
        })?
        .to_string();
    if video_id.is_empty() {
        return None;
    }

    let flex = r.get("flexColumns").and_then(Value::as_array)?;
    let title = extract_runs_text(
        flex.first()?
            .pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs"),
    );
    if title.is_empty() {
        return None;
    }

    let mut artist = String::new();
    let mut album = String::new();
    let mut duration_ms = 0u64;

    if let Some(runs) = flex
        .get(1)
        .and_then(|c| c.pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs"))
        .and_then(Value::as_array)
    {
        let mut segments: Vec<String> = Vec::new();
        let mut current = String::new();
        for run in runs {
            let text = run.get("text").and_then(Value::as_str).unwrap_or("");
            if text.trim() == "•" || text.trim() == "·" {
                if !current.trim().is_empty() {
                    segments.push(current.trim().to_string());
                    current.clear();
                }
            } else {
                current.push_str(text);
            }
        }
        if !current.trim().is_empty() {
            segments.push(current.trim().to_string());
        }
        // Drop leading type label ("Song", "Video") if present.
        if segments.len() >= 2
            && matches!(
                segments[0].to_lowercase().as_str(),
                "song" | "video" | "трек" | "видео"
            )
        {
            segments.remove(0);
        }
        for seg in segments {
            if duration_ms == 0
                && let Some(ms) = parse_duration_label_ms(&seg)
            {
                duration_ms = ms;
                continue;
            }
            if seg.ends_with("plays") || seg.ends_with("views") {
                continue;
            }
            if artist.is_empty() {
                artist = seg;
            } else if album.is_empty() {
                album = seg;
            }
        }
    }

    if duration_ms == 0
        && let Some(fixed) = r.get("fixedColumns").and_then(Value::as_array)
    {
        for col in fixed {
            let label = extract_runs_text(
                col.pointer("/musicResponsiveListItemFixedColumnRenderer/text/runs"),
            );
            if let Some(ms) = parse_duration_label_ms(&label) {
                duration_ms = ms;
                break;
            }
        }
    }

    let artwork_url =
        youtube_last_thumbnail(r, "/thumbnail/musicThumbnailRenderer/thumbnail/thumbnails");

    Some(RemoteTrack {
        id: video_id,
        title,
        artist: if artist.is_empty() {
            "YouTube Music".to_string()
        } else {
            artist
        },
        album,
        duration_ms,
        artwork_url,
        provider: "youtube".to_string(),
        explicit: yt_has_explicit_badge(r),
    })
}

fn extract_runs_text(runs: Option<&Value>) -> String {
    runs.and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|r| r.get("text").and_then(Value::as_str))
                .collect::<String>()
                .trim()
                .to_string()
        })
        .unwrap_or_default()
}

fn parse_duration_label_ms(raw: &str) -> Option<u64> {
    let trimmed = raw.trim();
    if !trimmed.contains(':') {
        return None;
    }
    let parts: Vec<u64> = trimmed
        .split(':')
        .map(|p| p.trim().parse::<u64>().ok())
        .collect::<Option<Vec<_>>>()?;
    let secs = match parts.as_slice() {
        [m, s] if *s < 60 => m * 60 + s,
        [h, m, s] if *m < 60 && *s < 60 => h * 3600 + m * 60 + s,
        _ => return None,
    };
    Some(secs * 1000)
}

// ---------- Spotify ----------

#[cfg(test)]
fn parse_spotify_items(body: &Value, wrapped_saved: bool) -> Vec<RemoteTrack> {
    let items = if wrapped_saved {
        body.get("items").and_then(Value::as_array)
    } else {
        body.pointer("/tracks/items").and_then(Value::as_array)
    };
    let Some(items) = items else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|entry| {
            let track = if wrapped_saved {
                entry.get("track")?
            } else {
                entry
            };
            let id = track.get("id").and_then(Value::as_str)?.to_string();
            let title = track.get("name").and_then(Value::as_str)?.to_string();
            let artist = track
                .get("artists")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(|a| a.get("name").and_then(Value::as_str))
                        .collect::<Vec<_>>()
                        .join(", ")
                })
                .unwrap_or_default();
            let album = track
                .pointer("/album/name")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let duration_ms = track
                .get("duration_ms")
                .and_then(Value::as_u64)
                .unwrap_or(0);
            let artwork_url = track
                .pointer("/album/images/0/url")
                .and_then(Value::as_str)
                .map(str::to_string);
            let explicit = track
                .get("explicit")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            Some(RemoteTrack {
                id,
                title,
                artist,
                album,
                duration_ms,
                artwork_url,
                provider: "spotify".to_string(),
                explicit,
            })
        })
        .collect()
}

// ---------- Apple Music ----------

fn apple_bearer(client: &reqwest::blocking::Client) -> Result<String, SonoraError> {
    let cell = APPLE_BEARER.get_or_init(|| Mutex::new(None));
    if let Some(cached) = cell
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner)
        .clone()
    {
        return Ok(cached);
    }
    let html = client
        .get("https://music.apple.com/")
        .header("User-Agent", BROWSER_UA)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("cannot reach music.apple.com: {e}"),
        })?
        .text()
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot read music.apple.com: {e}"),
        })?;
    let token = if let Some(jwt) = find_jwt(&html) {
        jwt.to_string()
    } else {
        let bundle = find_apple_bundle(&html).ok_or_else(|| SonoraError::Parse {
            reason: "music.apple.com script bundle not found".to_string(),
        })?;
        let script = client
            .get(format!("https://music.apple.com{bundle}"))
            .header("User-Agent", BROWSER_UA)
            .send()
            .map_err(|e| SonoraError::Network {
                reason: format!("cannot fetch Apple Music bundle: {e}"),
            })?
            .text()
            .map_err(|e| SonoraError::Parse {
                reason: format!("cannot read Apple Music bundle: {e}"),
            })?;
        find_jwt(&script)
            .ok_or_else(|| SonoraError::Parse {
                reason: "Apple Music bearer token not found".to_string(),
            })?
            .to_string()
    };
    *cell
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner) = Some(token.clone());
    Ok(token)
}

fn find_apple_bundle(html: &str) -> Option<&str> {
    let at = html.find("/assets/index~")?;
    let rest = &html[at..];
    let end = rest.find(".js")? + 3;
    let path = rest.get(..end)?;
    (!path["/assets/".len()..].contains('/')).then_some(path)
}

fn find_jwt(body: &str) -> Option<&str> {
    let mut from = 0usize;
    while let Some(at) = body[from..].find("eyJ") {
        let start = from + at;
        let len = body[start..]
            .chars()
            .take_while(|c| c.is_ascii_alphanumeric() || matches!(c, '-' | '_' | '.'))
            .count();
        let token = &body[start..start + len];
        if token.matches('.').count() == 2 && token.len() >= 100 {
            return Some(token);
        }
        from = start + 3;
    }
    None
}

fn apple_get(
    client: &reqwest::blocking::Client,
    user_token: &str,
    path: &str,
    query: &[(&str, &str)],
) -> Result<Value, SonoraError> {
    let bearer = apple_bearer(client)?;
    let resp = client
        .get(format!("{APPLE_API}{path}"))
        .query(query)
        .bearer_auth(&bearer)
        .header("Music-User-Token", user_token)
        .header("Origin", "https://music.apple.com")
        .header("Referer", "https://music.apple.com/")
        .header("User-Agent", BROWSER_UA)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Apple Music request failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 || status.as_u16() == 403 {
        if let Some(cell) = APPLE_BEARER.get() {
            *cell
                .lock()
                .unwrap_or_else(std::sync::PoisonError::into_inner) = None;
        }
        return Err(SonoraError::AuthExpired {
            reason: format!("Apple Music returned {status}"),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("Apple Music returned {status}"),
        });
    }
    resp.json::<Value>().map_err(|e| SonoraError::Parse {
        reason: format!("Apple Music JSON error: {e}"),
    })
}

fn apple_library(
    client: &reqwest::blocking::Client,
    user_token: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let body = apple_get(client, user_token, "/me/library/songs", &[("limit", "100")])?;
    Ok(parse_apple_songs(body.get("data")))
}

fn apple_search(
    client: &reqwest::blocking::Client,
    user_token: &str,
    query: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let storefront = apple_get(client, user_token, "/me/storefront", &[])
        .ok()
        .and_then(|v| {
            v.pointer("/data/0/id")
                .and_then(Value::as_str)
                .map(str::to_string)
        })
        .unwrap_or_else(|| "us".to_string());
    let body = apple_get(
        client,
        user_token,
        &format!("/catalog/{storefront}/search"),
        &[("term", query), ("types", "songs"), ("limit", "25")],
    )?;
    Ok(parse_apple_songs(body.pointer("/results/songs/data")))
}

fn parse_apple_songs(data: Option<&Value>) -> Vec<RemoteTrack> {
    let Some(items) = data.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = item.get("id").and_then(Value::as_str)?.to_string();
            let attrs = item.get("attributes")?;
            let title = attrs.get("name").and_then(Value::as_str)?.to_string();
            let artist = attrs
                .get("artistName")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let album = attrs
                .get("albumName")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let duration_ms = attrs
                .get("durationInMillis")
                .and_then(Value::as_u64)
                .unwrap_or(0);
            let artwork_url = attrs
                .pointer("/artwork/url")
                .and_then(Value::as_str)
                .map(|tpl| tpl.replace("{w}", "300").replace("{h}", "300"));
            let explicit = attrs
                .get("contentRating")
                .and_then(Value::as_str)
                .is_some_and(|v| v.eq_ignore_ascii_case("explicit"));
            Some(RemoteTrack {
                id,
                title,
                artist,
                album,
                duration_ms,
                artwork_url,
                provider: "apple".to_string(),
                explicit,
            })
        })
        .collect()
}

// ---------- Deezer ----------

struct DeezerGwSession {
    user_id: u64,
    api_token: String,
    license_token: String,
    cookie_header: String,
    plan_idx: usize,
    loved_tracks_id: String,
}

fn deezer_unescape(text: &str) -> String {
    if !text.contains('&') {
        return text.to_string();
    }
    text.replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
}

fn deezer_merge_cookies(existing: &str, headers: &reqwest::header::HeaderMap) -> String {
    let mut pairs: std::collections::BTreeMap<String, String> = existing
        .split(';')
        .filter_map(|p| p.trim().split_once('='))
        .map(|(k, v)| (k.trim().to_string(), v.trim().to_string()))
        .collect();
    for header in headers.get_all(reqwest::header::SET_COOKIE) {
        let Ok(raw) = header.to_str() else {
            continue;
        };
        let mut parts = raw.split(';');
        let Some((k, v)) = parts.next().and_then(|p| p.split_once('=')) else {
            continue;
        };
        let k = k.trim();
        let v = v.trim();
        if v.is_empty() || v == "deleted" {
            continue;
        }
        pairs.insert(k.to_string(), v.to_string());
    }
    pairs
        .into_iter()
        .map(|(k, v)| format!("{k}={v}"))
        .collect::<Vec<_>>()
        .join("; ")
}

fn deezer_plan_idx(options: Option<&Value>) -> usize {
    let Some(opts) = options else {
        return 0;
    };
    let covers = |keys: [&str; 2]| {
        let flags: Vec<bool> = keys
            .iter()
            .filter_map(|key| opts.get(key))
            .filter_map(|v| v.as_bool().or_else(|| v.as_u64().map(|n| n != 0)))
            .collect();
        flags.is_empty() || flags.contains(&true)
    };
    match (
        covers(["web_lossless", "mobile_lossless"]),
        covers(["web_hq", "mobile_hq"]),
    ) {
        (true, _) => 0,
        (false, true) => 2,
        (false, false) => 3,
    }
}

fn deezer_gw_session(
    client: &reqwest::blocking::Client,
    arl: &str,
) -> Result<DeezerGwSession, SonoraError> {
    let mut cookies = format!("arl={arl}");
    if let Ok(ping_resp) = client
        .post(DEEZER_GW_URL)
        .query(&[
            ("method", "deezer.ping"),
            ("input", "3"),
            ("api_version", "1.0"),
            ("api_token", ""),
        ])
        .header("Cookie", &cookies)
        .header("User-Agent", BROWSER_UA)
        .header("Content-Type", "text/plain;charset=UTF-8")
        .body("{}")
        .send()
    {
        cookies = deezer_merge_cookies(&cookies, ping_resp.headers());
        if let Ok(ping_body) = ping_resp.json::<Value>()
            && let Some(sid) = ping_body
                .pointer("/results/SESSION")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
        {
            cookies = format!("{cookies}; sid={sid}");
        }
    }
    let init_resp = client
        .post(DEEZER_GW_URL)
        .query(&[
            ("method", "deezer.getUserData"),
            ("input", "3"),
            ("api_version", "1.0"),
            ("api_token", ""),
        ])
        .header("Cookie", &cookies)
        .header("User-Agent", BROWSER_UA)
        .header("Content-Type", "text/plain;charset=UTF-8")
        .body("{}")
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Deezer init failed: {e}"),
        })?;
    cookies = deezer_merge_cookies(&cookies, init_resp.headers());
    let init_body: Value = init_resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("Deezer init JSON error: {e}"),
    })?;
    let user_id = init_body
        .pointer("/results/USER/USER_ID")
        .and_then(|v| v.as_u64().or_else(|| v.as_str()?.parse().ok()))
        .filter(|&id| id > 0)
        .ok_or_else(|| SonoraError::AuthExpired {
            reason: "Deezer session is no longer signed in".to_string(),
        })?;
    let api_token = init_body
        .pointer("/results/checkForm")
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    let license_token = init_body
        .pointer("/results/USER/OPTIONS/license_token")
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    let plan_idx = deezer_plan_idx(init_body.pointer("/results/USER/OPTIONS"));
    let loved_tracks_id = init_body
        .pointer("/results/USER/LOVEDTRACKS_ID")
        .and_then(json_id)
        .unwrap_or_default();
    Ok(DeezerGwSession {
        user_id,
        api_token,
        license_token,
        cookie_header: cookies,
        plan_idx,
        loved_tracks_id,
    })
}

fn deezer_gw_call(
    client: &reqwest::blocking::Client,
    session: &DeezerGwSession,
    method: &str,
    payload: Value,
) -> Result<Value, SonoraError> {
    let resp = client
        .post(DEEZER_GW_URL)
        .query(&[
            ("method", method),
            ("input", "3"),
            ("api_version", "1.0"),
            ("api_token", session.api_token.as_str()),
        ])
        .header("Cookie", &session.cookie_header)
        .header("User-Agent", BROWSER_UA)
        .header("Content-Type", "text/plain;charset=UTF-8")
        .body(payload.to_string())
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Deezer {method} failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 || status.as_u16() == 403 {
        return Err(SonoraError::AuthExpired {
            reason: format!("Deezer returned {status}"),
        });
    }
    let body: Value = resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("Deezer {method} JSON error: {e}"),
    })?;
    if let Some(error) = body.get("error") {
        let non_empty = match error {
            Value::Object(map) => !map.is_empty(),
            Value::Array(arr) => !arr.is_empty(),
            _ => false,
        };
        if non_empty {
            return Err(SonoraError::Network {
                reason: format!("Deezer {method} refused: {error}"),
            });
        }
    }
    Ok(body)
}

fn deezer_public_get(
    client: &reqwest::blocking::Client,
    url: &str,
    query: &[(&str, &str)],
) -> Result<Value, SonoraError> {
    let resp = client
        .get(url)
        .query(query)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Deezer request failed: {e}"),
        })?;
    let status = resp.status();
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("Deezer returned {status}"),
        });
    }
    let body: Value = resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("Deezer JSON error: {e}"),
    })?;
    if let Some(error) = body.get("error").filter(|v| v.is_object()) {
        let msg = error
            .get("message")
            .and_then(Value::as_str)
            .unwrap_or("Deezer API error");
        return Err(SonoraError::Network {
            reason: msg.to_string(),
        });
    }
    Ok(body)
}

fn deezer_cover_url(kind: &str, md5: Option<&str>, size: u32) -> Option<String> {
    let md5 = md5?.trim();
    if md5.is_empty()
        || !md5
            .split('-')
            .all(|part| !part.is_empty() && part.bytes().all(|b| b.is_ascii_hexdigit()))
    {
        return None;
    }
    Some(format!(
        "https://cdn-images.dzcdn.net/images/{kind}/{md5}/{size}x{size}-000000-80-0-0.jpg"
    ))
}

fn deezer_loved_tracks(
    client: &reqwest::blocking::Client,
    session: &DeezerGwSession,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let mut tracks = Vec::new();
    let mut start = 0usize;
    loop {
        let (method, payload) = if session.loved_tracks_id.is_empty() {
            (
                "favorite_song.getList",
                json!({ "user_id": session.user_id, "start": start, "nb": 500 }),
            )
        } else {
            (
                "playlist.getSongs",
                json!({ "playlist_id": session.loved_tracks_id, "start": start, "nb": 500 }),
            )
        };
        let fav_body = deezer_gw_call(client, session, method, payload)?;
        let listed = fav_body
            .pointer("/results/data")
            .and_then(Value::as_array)
            .map_or(0, Vec::len);
        let total = fav_body
            .pointer("/results/total")
            .and_then(|v| v.as_u64().or_else(|| v.as_str()?.parse().ok()))
            .unwrap_or(0) as usize;
        tracks.extend(parse_deezer_gw_tracks(&fav_body));
        start += listed;
        if listed == 0 || (total > 0 && start >= total) || start >= 2000 {
            break;
        }
    }
    Ok(tracks)
}

fn deezer_favorite_ids(
    client: &reqwest::blocking::Client,
    arl: &str,
) -> Result<Vec<String>, SonoraError> {
    let session = deezer_gw_session(client, arl)?;
    Ok(deezer_loved_tracks(client, &session)?
        .into_iter()
        .map(|t| t.id)
        .collect())
}

fn deezer_library(
    client: &reqwest::blocking::Client,
    arl: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let session = deezer_gw_session(client, arl)?;
    let tracks = deezer_loved_tracks(client, &session)?;
    if !tracks.is_empty() {
        return Ok(tracks);
    }
    let pub_body = deezer_public_get(
        client,
        &format!("{DEEZER_PUBLIC_API}/user/{}/tracks", session.user_id),
        &[("limit", "200")],
    )?;
    Ok(parse_deezer_public_tracks(&pub_body))
}

fn deezer_playlists(
    client: &reqwest::blocking::Client,
    arl: &str,
) -> Result<Vec<RemotePlaylist>, SonoraError> {
    let session = deezer_gw_session(client, arl)?;
    let body = deezer_gw_call(
        client,
        &session,
        "deezer.pageProfile",
        json!({ "user_id": session.user_id.to_string(), "tab": "playlists", "nb": 500 }),
    )?;
    let items = body
        .pointer("/results/TAB/playlists/data")
        .and_then(Value::as_array)
        .map(Vec::as_slice)
        .unwrap_or(&[]);
    Ok(items.iter().filter_map(parse_deezer_gw_playlist).collect())
}

fn deezer_playlist_tracks(
    client: &reqwest::blocking::Client,
    arl: &str,
    playlist_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let session = deezer_gw_session(client, arl)?;
    if let Some(smart_id) = playlist_id.strip_prefix("smarttracklist:") {
        let body = deezer_gw_call(
            client,
            &session,
            "deezer.pageSmartTracklist",
            json!({ "SMARTTRACKLIST_ID": smart_id, "start": 0, "nb": 500 }),
        )?;
        let items = body
            .pointer("/results/SONGS/data")
            .and_then(Value::as_array)
            .map(Vec::as_slice)
            .unwrap_or(&[]);
        return Ok(items.iter().filter_map(parse_deezer_gw_track).collect());
    }
    if let Some(config) = playlist_id.strip_prefix("flow:") {
        let mut seen = std::collections::HashSet::new();
        let mut tracks = Vec::new();
        let payload = json!({ "user_id": session.user_id.to_string(), "config_id": config });
        for _ in 0..3 {
            if let Ok(body) =
                deezer_gw_call(client, &session, "radio.getUserRadio", payload.clone())
            {
                for track in parse_deezer_gw_tracks(&body) {
                    if seen.insert(track.id.clone()) {
                        tracks.push(track);
                    }
                }
            }
        }
        return Ok(tracks);
    }
    let body = deezer_gw_call(
        client,
        &session,
        "deezer.pagePlaylist",
        json!({
            "playlist_id": playlist_id,
            "start": 0,
            "nb": 1000,
            "lang": "en",
            "tab": 0,
            "tags": true,
            "header": true,
        }),
    )?;
    let items = body
        .pointer("/results/SONGS/data")
        .and_then(Value::as_array)
        .map(Vec::as_slice)
        .unwrap_or(&[]);
    Ok(items.iter().filter_map(parse_deezer_gw_track).collect())
}

fn deezer_album_tracks(
    client: &reqwest::blocking::Client,
    album_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let album_body = deezer_public_get(
        client,
        &format!("{DEEZER_PUBLIC_API}/album/{album_id}"),
        &[],
    )?;
    let album_title = album_body
        .get("title")
        .and_then(Value::as_str)
        .map(deezer_unescape)
        .unwrap_or_default();
    let album_cover = album_body
        .get("cover_big")
        .or_else(|| album_body.get("cover_medium"))
        .or_else(|| album_body.get("cover"))
        .and_then(Value::as_str)
        .map(str::to_string)
        .or_else(|| {
            deezer_cover_url(
                "cover",
                album_body.get("md5_image").and_then(Value::as_str),
                300,
            )
        });

    let tracks_body = deezer_public_get(
        client,
        &format!("{DEEZER_PUBLIC_API}/album/{album_id}/tracks"),
        &[("limit", "500")],
    )
    .ok();
    let mut tracks = tracks_body
        .as_ref()
        .map(parse_deezer_public_tracks)
        .unwrap_or_default();
    if tracks.is_empty()
        && let Some(embedded) = album_body.get("tracks")
    {
        tracks = parse_deezer_public_tracks(embedded);
    }
    for t in &mut tracks {
        if t.album.is_empty() {
            t.album.clone_from(&album_title);
        }
        if t.artwork_url.is_none() {
            t.artwork_url.clone_from(&album_cover);
        }
    }
    Ok(tracks)
}

fn deezer_artist_detail(
    client: &reqwest::blocking::Client,
    arl: &str,
    artist_id: &str,
) -> Result<RemoteArtistDetail, SonoraError> {
    let (info_res, top_res, albums_res, appears_res) = std::thread::scope(|s| {
        let info_h = s.spawn(|| {
            deezer_public_get(
                client,
                &format!("{DEEZER_PUBLIC_API}/artist/{artist_id}"),
                &[],
            )
        });
        let top_h = s.spawn(|| {
            deezer_public_get(
                client,
                &format!("{DEEZER_PUBLIC_API}/artist/{artist_id}/top"),
                &[("limit", "25")],
            )
        });
        let alb_h = s.spawn(|| {
            deezer_public_get(
                client,
                &format!("{DEEZER_PUBLIC_API}/artist/{artist_id}/albums"),
                &[("limit", "100")],
            )
        });
        let app_h = s.spawn(|| {
            let session = deezer_gw_session(client, arl)?;
            deezer_gw_call(
                client,
                &session,
                "album.getDiscography",
                json!({
                    "art_id": artist_id,
                    "discography_mode": "all",
                    "filter_role_id": [5],
                    "nb": 100,
                    "nb_songs": 0,
                    "start": 0,
                }),
            )
        });
        (info_h.join(), top_h.join(), alb_h.join(), app_h.join())
    });
    let info = info_res.map_err(|_| SonoraError::Network {
        reason: "Deezer artist detail panicked".to_string(),
    })??;
    let artist_name = info
        .get("name")
        .and_then(Value::as_str)
        .map(deezer_unescape)
        .unwrap_or_else(|| "Artist".to_string());
    let artwork_url = info
        .get("picture_xl")
        .or_else(|| info.get("picture_big"))
        .or_else(|| info.get("picture_medium"))
        .and_then(Value::as_str)
        .map(str::to_string);
    let artist = RemoteArtist {
        id: artist_id.to_string(),
        name: artist_name.clone(),
        subtitle: String::new(),
        artwork_url,
        provider: "deezer".to_string(),
    };
    let top_tracks = top_res
        .ok()
        .and_then(Result::ok)
        .map(|v| parse_deezer_public_tracks(&v))
        .unwrap_or_default();
    let albums = albums_res
        .ok()
        .and_then(Result::ok)
        .map(|v| parse_deezer_public_albums(&v, &artist_name))
        .unwrap_or_default();
    let appears_on = appears_res
        .ok()
        .and_then(Result::ok)
        .map(|v| parse_deezer_gw_appears_on(&v))
        .unwrap_or_default();
    Ok(RemoteArtistDetail {
        artist,
        top_tracks,
        albums,
        appears_on,
        biography: None,
    })
}

fn deezer_search_all(
    client: &reqwest::blocking::Client,
    query: &str,
) -> Result<RemoteSearchResults, SonoraError> {
    let (tracks_res, albums_res, artists_res, playlists_res) = std::thread::scope(|s| {
        let t_h = s.spawn(|| deezer_search(client, query));
        let al_h = s.spawn(|| {
            deezer_public_get(
                client,
                &format!("{DEEZER_PUBLIC_API}/search/album"),
                &[("q", query), ("limit", "30")],
            )
            .map(|v| parse_deezer_public_albums(&v, ""))
        });
        let ar_h = s.spawn(|| {
            deezer_public_get(
                client,
                &format!("{DEEZER_PUBLIC_API}/search/artist"),
                &[("q", query), ("limit", "30")],
            )
            .map(|v| parse_deezer_public_artists(&v))
        });
        let pl_h = s.spawn(|| {
            deezer_public_get(
                client,
                &format!("{DEEZER_PUBLIC_API}/search/playlist"),
                &[("q", query), ("limit", "30")],
            )
            .map(|v| parse_deezer_public_playlists(&v))
        });
        (
            t_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "panic".into(),
                })
            }),
            al_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "panic".into(),
                })
            }),
            ar_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "panic".into(),
                })
            }),
            pl_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "panic".into(),
                })
            }),
        )
    });
    merge_parallel_search(tracks_res, albums_res, artists_res, playlists_res)
}

fn deezer_search(
    client: &reqwest::blocking::Client,
    query: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let body = deezer_public_get(
        client,
        &format!("{DEEZER_PUBLIC_API}/search"),
        &[("q", query), ("limit", "50")],
    )?;
    Ok(parse_deezer_public_tracks(&body))
}

fn deezer_find_bundle(html: &str) -> Option<String> {
    let mut rest = html;
    while let Some(at) = rest.find("app-web") {
        let head = &rest[..at];
        let Some(from) = head.rfind("https://") else {
            rest = &rest[at + 7..];
            continue;
        };
        let tail = &rest[from..];
        let Some(end) = tail.find('"') else {
            rest = &rest[at + 7..];
            continue;
        };
        let url = &tail[..end];
        if url.ends_with(".js") {
            return Some(url.to_owned());
        }
        rest = &rest[at + 7..];
    }
    None
}

fn deezer_parse_half(candidate: &str, terminator: &str) -> Option<[u8; 8]> {
    let end = candidate.find(terminator)? + terminator.len();
    if end > 8 * "0xNN%2C".len() {
        return None;
    }
    let mut bytes = Vec::with_capacity(8);
    for part in candidate[..end].split("%2C") {
        let hex = part.strip_prefix("0x")?;
        bytes.push(u8::from_str_radix(hex, 16).ok()?);
    }
    bytes.reverse();
    <[u8; 8]>::try_from(bytes.as_slice()).ok()
}

fn deezer_find_half(source: &str, first: u8, last: u8) -> Option<[u8; 8]> {
    let needle = format!("0x{first:02x}%2C");
    let terminator = format!("0x{last:02x}");
    let mut rest = source;
    while let Some(at) = rest.find(&needle) {
        let candidate = &rest[at..];
        let bytes = deezer_parse_half(candidate, &terminator);
        rest = &rest[at + needle.len()..];
        if let Some(bytes) = bytes {
            return Some(bytes);
        }
    }
    None
}

fn deezer_fetch_master_secret(client: &reqwest::blocking::Client) -> Option<[u8; 16]> {
    let html = client
        .get(DEEZER_WEB_PLAYER)
        .header("User-Agent", BROWSER_UA)
        .send()
        .ok()?
        .error_for_status()
        .ok()?
        .text()
        .ok()?;
    let bundle = deezer_find_bundle(&html)?;
    let source = client
        .get(bundle)
        .header("User-Agent", BROWSER_UA)
        .send()
        .ok()?
        .error_for_status()
        .ok()?
        .text()
        .ok()?;
    let first = deezer_find_half(&source, 0x61, 0x67)?;
    let second = deezer_find_half(&source, 0x31, 0x34)?;
    let mut secret = [0u8; 16];
    for i in 0..8 {
        secret[i * 2] = first[i];
        secret[i * 2 + 1] = second[i];
    }
    let hash: String = Md5::digest(secret)
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect();
    (hash == DEEZER_SECRET_MD5).then_some(secret)
}

fn deezer_master_secret(client: &reqwest::blocking::Client) -> [u8; 16] {
    *DEEZER_MASTER_SECRET
        .get_or_init(|| deezer_fetch_master_secret(client).unwrap_or(DEEZER_FALLBACK_SECRET))
}

fn deezer_track_key(effective_id: &str, secret: &[u8; 16]) -> [u8; 16] {
    let hash: String = Md5::digest(effective_id.as_bytes())
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect();
    let hash = hash.as_bytes();
    let mut key = [0u8; 16];
    for i in 0..16 {
        key[i] = hash[i] ^ hash[i + 16] ^ secret[i];
    }
    key
}

fn deezer_quality_idx(quality: &str) -> usize {
    match quality.trim().to_ascii_lowercase().as_str() {
        "hi-res" | "hires" => 0,
        "lossless" | "flac" => 1,
        "high" | "320" => 2,
        "normal" | "low" | "128" => 3,
        _ => 1,
    }
}

fn deezer_stream(
    client: &reqwest::blocking::Client,
    arl: &str,
    track_id: &str,
    stream_quality: &str,
) -> Result<StreamInfo, SonoraError> {
    let session = deezer_gw_session(client, arl)?;
    let data_body = deezer_gw_call(
        client,
        &session,
        "song.getData",
        json!({ "SNG_ID": track_id }),
    )?;
    let results = &data_body["results"];
    let song = match results.get("FALLBACK").filter(|v| !v.is_null()) {
        Some(fb) => fb,
        None => results,
    };
    let effective_id = song
        .get("SNG_ID")
        .and_then(json_id)
        .ok_or_else(|| SonoraError::Parse {
            reason: format!("Deezer track {track_id} missing id"),
        })?;
    let token = song
        .get("TRACK_TOKEN")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| SonoraError::Parse {
            reason: format!("Deezer track {track_id} is not playable"),
        })?;
    let loudness_lufs = json_f32(song.get("GAIN")).filter(|g| (-70.0..0.0).contains(g));

    let formats: &[&str] = if effective_id.starts_with('-') {
        &["MP3_MISC"]
    } else {
        let start = deezer_quality_idx(stream_quality)
            .max(session.plan_idx)
            .min(3);
        &DEEZER_FORMATS[start..]
    };

    let mut last_err = "no playable Deezer stream format".to_string();
    for &format in formats {
        let payload = json!({
            "license_token": session.license_token,
            "media": [{ "type": "FULL", "formats": [{ "cipher": "BF_CBC_STRIPE", "format": format }] }],
            "track_tokens": [token],
        });
        let resp = match client
            .post(DEEZER_MEDIA_URL)
            .header("User-Agent", BROWSER_UA)
            .json(&payload)
            .send()
        {
            Ok(r) => r,
            Err(e) => {
                last_err = format!("Deezer media API failed: {e}");
                continue;
            }
        };
        let body: Value = match resp.json() {
            Ok(v) => v,
            Err(e) => {
                last_err = format!("Deezer media JSON error: {e}");
                continue;
            }
        };
        let entry = &body["data"][0];
        if entry
            .get("errors")
            .and_then(Value::as_array)
            .is_some_and(|e| !e.is_empty())
        {
            last_err = format!("Deezer format {format} refused");
            continue;
        }
        if let Some(url) = entry
            .pointer("/media/0/sources/0/url")
            .and_then(Value::as_str)
            .filter(|s| !s.is_empty())
        {
            let secret = deezer_master_secret(client);
            let key = deezer_track_key(&effective_id, &secret);
            let key_hex: String = key.iter().map(|b| format!("{b:02x}")).collect();
            let mut headers = HashMap::new();
            headers.insert("X-Sonora-Deezer-Key".to_string(), key_hex);
            let mime_type = if format.starts_with("FLAC") {
                Some("audio/flac".to_string())
            } else {
                Some("audio/mpeg".to_string())
            };
            return Ok(StreamInfo {
                url: url.to_string(),
                headers,
                mime_type,
                loudness_lufs,
                loudness_peak: None,
            });
        }
    }
    Err(SonoraError::Parse { reason: last_err })
}

pub(crate) fn deezer_decrypt_stripes_impl(
    key_hex: &str,
    start_block: u64,
    mut data: Vec<u8>,
) -> Vec<u8> {
    static CACHED_BF: OnceLock<Mutex<Option<(String, Blowfish)>>> = OnceLock::new();
    let trimmed = key_hex.trim();
    if trimmed.len() != 32 {
        return data;
    }
    let cache = CACHED_BF.get_or_init(|| Mutex::new(None));
    let bf = {
        let cached = cache.lock().ok().and_then(|g| {
            g.as_ref()
                .filter(|(k, _)| k == trimmed)
                .map(|(_, bf)| bf.clone())
        });
        if let Some(bf) = cached {
            bf
        } else {
            let mut key = [0u8; 16];
            for (idx, slot) in key.iter_mut().enumerate() {
                let Some(hex_byte) = trimmed.get(idx * 2..idx * 2 + 2) else {
                    return data;
                };
                let Ok(byte) = u8::from_str_radix(hex_byte, 16) else {
                    return data;
                };
                *slot = byte;
            }
            let Ok(bf) = Blowfish::new_from_slice(&key) else {
                return data;
            };
            if let Ok(mut guard) = cache.lock() {
                *guard = Some((trimmed.to_string(), bf.clone()));
            }
            bf
        }
    };
    for (idx, block) in data.chunks_mut(DEEZER_BLOCK).enumerate() {
        if block.len() == DEEZER_BLOCK && (start_block + idx as u64).is_multiple_of(DEEZER_STRIPE) {
            let dec = cbc::Decryptor::<Blowfish>::inner_iv_init(bf.clone(), &DEEZER_IV.into());
            let _ = dec.decrypt_padded::<NoPadding>(block);
        }
    }
    data
}

fn deezer_track_artists(item: &Value) -> String {
    if let Some(listed) = ["ARTISTS", "contributors"]
        .iter()
        .find_map(|key| item.get(key).and_then(Value::as_array))
    {
        let names: Vec<String> = listed
            .iter()
            .filter_map(|artist| {
                artist
                    .get("ART_NAME")
                    .or_else(|| artist.get("name"))
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .map(deezer_unescape)
            })
            .collect();
        if !names.is_empty() {
            return names.join(", ");
        }
    }
    if let Some(list) = item
        .get("SNG_CONTRIBUTORS")
        .and_then(|c| c.get("main_artist").or_else(|| c.get("mainartist")))
        .and_then(Value::as_array)
    {
        let names: Vec<String> = list
            .iter()
            .filter_map(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(deezer_unescape)
            .collect();
        if !names.is_empty() {
            return names.join(", ");
        }
    }
    item.get("ART_NAME")
        .and_then(Value::as_str)
        .or_else(|| item.pointer("/artist/name").and_then(Value::as_str))
        .map(deezer_unescape)
        .unwrap_or_default()
}

fn parse_deezer_gw_appears_on(body: &Value) -> Vec<RemoteAlbum> {
    let Some(items) = body.pointer("/results/data").and_then(Value::as_array) else {
        return Vec::new();
    };
    let mut seen = std::collections::HashSet::new();
    items
        .iter()
        .filter_map(|item| {
            let id = item
                .get("ALB_ID")
                .or_else(|| item.get("id"))
                .and_then(json_id)?;
            let title = item
                .get("ALB_TITLE")
                .or_else(|| item.get("title"))
                .and_then(Value::as_str)
                .map(deezer_unescape)?;
            let artist = deezer_track_artists(item);
            let year = item
                .get("PHYSICAL_RELEASE_DATE")
                .or_else(|| item.get("DIGITAL_RELEASE_DATE"))
                .or_else(|| item.get("release_date"))
                .and_then(Value::as_str)
                .and_then(|s| s.split('-').next()?.parse::<u32>().ok());
            let artwork_url = item
                .get("cover_big")
                .or_else(|| item.get("cover_medium"))
                .or_else(|| item.get("cover"))
                .and_then(Value::as_str)
                .map(str::to_string)
                .or_else(|| {
                    deezer_cover_url(
                        "cover",
                        item.get("ALB_PICTURE")
                            .or_else(|| item.get("md5_image"))
                            .and_then(Value::as_str),
                        300,
                    )
                });
            if !seen.insert((title.to_lowercase(), artist.to_lowercase())) {
                return None;
            }
            let release_type =
                deezer_release_type(item.get("TYPE").or_else(|| item.get("record_type")));
            Some(RemoteAlbum {
                id,
                title,
                artist,
                year,
                artwork_url,
                provider: "deezer".to_string(),
                release_type,
            })
        })
        .collect()
}

fn parse_deezer_gw_track(item: &Value) -> Option<RemoteTrack> {
    let id = json_id(item.get("SNG_ID")?)?;
    let base_title = item
        .get("SNG_TITLE")
        .and_then(Value::as_str)
        .map(deezer_unescape)?;
    let version = item
        .get("VERSION")
        .and_then(Value::as_str)
        .map(|s| deezer_unescape(s.trim()))
        .filter(|s| !s.is_empty());
    let title = match version {
        Some(v) if !base_title.contains(&v) => format!("{base_title} {v}"),
        _ => base_title,
    };
    let artist = deezer_track_artists(item);
    let album = item
        .get("ALB_TITLE")
        .and_then(Value::as_str)
        .map(deezer_unescape)
        .unwrap_or_default();
    let duration_secs = item
        .get("DURATION")
        .and_then(|v| v.as_u64().or_else(|| v.as_str()?.parse().ok()))
        .unwrap_or(0);
    let artwork_url = deezer_cover_url(
        "cover",
        item.get("ALB_PICTURE").and_then(Value::as_str),
        300,
    );
    Some(RemoteTrack {
        id,
        title,
        artist,
        album,
        duration_ms: duration_secs * 1000,
        artwork_url,
        provider: "deezer".to_string(),
        explicit: deezer_is_explicit(item),
    })
}

fn parse_deezer_gw_tracks(body: &Value) -> Vec<RemoteTrack> {
    let Some(items) = body.pointer("/results/data").and_then(Value::as_array) else {
        return Vec::new();
    };
    items.iter().filter_map(parse_deezer_gw_track).collect()
}

fn parse_deezer_gw_playlist(item: &Value) -> Option<RemotePlaylist> {
    let id = item
        .get("PLAYLIST_ID")
        .or_else(|| item.get("id"))
        .and_then(json_id)?;
    let title = item
        .get("TITLE")
        .or_else(|| item.get("title"))
        .and_then(Value::as_str)
        .map(deezer_unescape)?;
    let subtitle = item
        .get("PARENT_USERNAME")
        .or_else(|| item.get("CREATOR_NAME"))
        .and_then(Value::as_str)
        .map(deezer_unescape)
        .unwrap_or_default();
    let track_count = item
        .get("NB_SONG")
        .or_else(|| item.get("nb_tracks"))
        .and_then(|v| v.as_u64().or_else(|| v.as_str()?.parse().ok()))
        .unwrap_or(0) as u32;
    let kind = item
        .get("PICTURE_TYPE")
        .and_then(Value::as_str)
        .unwrap_or("playlist");
    let artwork_url = deezer_cover_url(
        kind,
        item.get("PLAYLIST_PICTURE")
            .or_else(|| item.get("picture"))
            .and_then(Value::as_str),
        300,
    );
    Some(RemotePlaylist {
        id,
        title,
        subtitle,
        track_count,
        artwork_url,
        provider: "deezer".to_string(),
    })
}

fn parse_deezer_public_tracks(body: &Value) -> Vec<RemoteTrack> {
    let Some(items) = body.get("data").and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("id")?)?;
            let title = item
                .get("title")
                .and_then(Value::as_str)
                .map(deezer_unescape)?;
            let artist = deezer_track_artists(item);
            let album = item
                .pointer("/album/title")
                .and_then(Value::as_str)
                .map(deezer_unescape)
                .unwrap_or_default();
            let duration_secs = item.get("duration").and_then(Value::as_u64).unwrap_or(0);
            let artwork_url = item
                .pointer("/album/cover_medium")
                .or_else(|| item.pointer("/album/cover"))
                .and_then(Value::as_str)
                .map(str::to_string);
            Some(RemoteTrack {
                id,
                title,
                artist,
                album,
                duration_ms: duration_secs * 1000,
                artwork_url,
                provider: "deezer".to_string(),
                explicit: deezer_is_explicit(item),
            })
        })
        .collect()
}

fn parse_deezer_public_albums(body: &Value, fallback_artist: &str) -> Vec<RemoteAlbum> {
    let Some(items) = body.get("data").and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("id")?)?;
            let title = item
                .get("title")
                .and_then(Value::as_str)
                .map(deezer_unescape)?;
            let artist = item
                .pointer("/artist/name")
                .and_then(Value::as_str)
                .map(deezer_unescape)
                .filter(|s| !s.is_empty())
                .unwrap_or_else(|| fallback_artist.to_string());
            let year = item
                .get("release_date")
                .and_then(Value::as_str)
                .and_then(|s| s.split('-').next()?.parse::<u32>().ok());
            let artwork_url = item
                .get("cover_big")
                .or_else(|| item.get("cover_medium"))
                .or_else(|| item.get("cover"))
                .and_then(Value::as_str)
                .map(str::to_string);
            let release_type = deezer_release_type(item.get("record_type"));
            Some(RemoteAlbum {
                id,
                title,
                artist,
                year,
                artwork_url,
                provider: "deezer".to_string(),
                release_type,
            })
        })
        .collect()
}

fn parse_deezer_public_artists(body: &Value) -> Vec<RemoteArtist> {
    let Some(items) = body.get("data").and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("id")?)?;
            let name = item
                .get("name")
                .and_then(Value::as_str)
                .map(deezer_unescape)?;
            let artwork_url = item
                .get("picture_big")
                .or_else(|| item.get("picture_medium"))
                .or_else(|| item.get("picture"))
                .and_then(Value::as_str)
                .map(str::to_string);
            Some(RemoteArtist {
                id,
                name,
                subtitle: String::new(),
                artwork_url,
                provider: "deezer".to_string(),
            })
        })
        .collect()
}

fn parse_deezer_public_playlists(body: &Value) -> Vec<RemotePlaylist> {
    let Some(items) = body.get("data").and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("id")?)?;
            let title = item
                .get("title")
                .and_then(Value::as_str)
                .map(deezer_unescape)?;
            let subtitle = item
                .pointer("/user/name")
                .or_else(|| item.pointer("/creator/name"))
                .and_then(Value::as_str)
                .map(deezer_unescape)
                .unwrap_or_default();
            let track_count = item.get("nb_tracks").and_then(Value::as_u64).unwrap_or(0) as u32;
            let artwork_url = item
                .get("picture_medium")
                .or_else(|| item.get("picture_big"))
                .or_else(|| item.get("picture"))
                .and_then(Value::as_str)
                .map(str::to_string);
            Some(RemotePlaylist {
                id,
                title,
                subtitle,
                track_count,
                artwork_url,
                provider: "deezer".to_string(),
            })
        })
        .collect()
}

// ---------- TIDAL ----------

#[allow(clippy::too_many_arguments)]
fn tidal_valid_token(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    access_token: String,
    refresh_token: String,
    expires_at: u64,
    user_id: String,
    country_code: String,
    lane: String,
) -> Result<(String, String, String), SonoraError> {
    let now = now_secs().max(0) as u64;
    if now + 120 < expires_at && !access_token.is_empty() {
        return Ok((access_token, user_id, country_code));
    }
    let (cid, csec) = if lane == "app" {
        (TIDAL_APP_CLIENT_ID, TIDAL_APP_CLIENT_SECRET)
    } else {
        (TIDAL_DEVICE_CLIENT_ID, TIDAL_DEVICE_CLIENT_SECRET)
    };
    let resp = client
        .post(TIDAL_TOKEN_URL)
        .form(&[
            ("client_id", cid),
            ("client_secret", csec),
            ("refresh_token", refresh_token.as_str()),
            ("grant_type", "refresh_token"),
            ("scope", TIDAL_SCOPE),
        ])
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("TIDAL token refresh failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(SonoraError::AuthExpired {
            reason: format!("TIDAL refresh rejected ({})", resp.status()),
        });
    }
    let body: Value = resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("TIDAL refresh JSON error: {e}"),
    })?;
    let new_access = body
        .get("access_token")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| SonoraError::AuthExpired {
            reason: "TIDAL refresh missing access_token".to_string(),
        })?
        .to_string();
    let new_refresh = body
        .get("refresh_token")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
        .unwrap_or(refresh_token);
    let expires_in = body
        .get("expires_in")
        .and_then(Value::as_u64)
        .unwrap_or(3600);
    let _ = save_session(
        data_dir,
        "tidal",
        StoredSession::Tidal {
            access_token: new_access.clone(),
            refresh_token: new_refresh,
            expires_at: now.saturating_add(expires_in),
            user_id: user_id.clone(),
            country_code: country_code.clone(),
            lane,
        },
    );
    Ok((new_access, user_id, country_code))
}

fn tidal_library(
    client: &reqwest::blocking::Client,
    token: &str,
    user_id: &str,
    country_code: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let resp = client
        .get(format!("{TIDAL_API}/users/{user_id}/favorites/tracks"))
        .query(&[
            ("countryCode", country_code),
            ("limit", "100"),
            ("order", "DATE"),
            ("orderDirection", "DESC"),
        ])
        .bearer_auth(token)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("TIDAL favorites failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "TIDAL token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("TIDAL returned {status}"),
        });
    }
    let body: Value = resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("TIDAL favorites JSON error: {e}"),
    })?;
    Ok(parse_tidal_tracks(body.get("items"), true))
}

fn tidal_set_track_favorite(
    client: &reqwest::blocking::Client,
    token: &str,
    user_id: &str,
    country_code: &str,
    track_id: &str,
    liked: bool,
) -> Result<(), SonoraError> {
    let resp = if liked {
        client
            .post(format!("{TIDAL_API}/users/{user_id}/favorites/tracks"))
            .query(&[("countryCode", country_code)])
            .bearer_auth(token)
            .form(&[("trackIds", track_id)])
            .send()
    } else {
        client
            .delete(format!(
                "{TIDAL_API}/users/{user_id}/favorites/tracks/{track_id}"
            ))
            .query(&[("countryCode", country_code)])
            .bearer_auth(token)
            .send()
    }
    .map_err(|e| SonoraError::Network {
        reason: format!("TIDAL favorite request failed: {e}"),
    })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "TIDAL token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("TIDAL returned {status}"),
        });
    }
    Ok(())
}

fn tidal_add_track_to_playlist(
    client: &reqwest::blocking::Client,
    token: &str,
    playlist_id: &str,
    track_id: &str,
) -> Result<(), SonoraError> {
    let head_resp = client
        .get(format!("{TIDAL_API}/playlists/{playlist_id}"))
        .bearer_auth(token)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("TIDAL playlist read failed: {e}"),
        })?;
    if head_resp.status().as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "TIDAL token unauthorized".to_string(),
        });
    }
    let etag = head_resp
        .headers()
        .get(reqwest::header::ETAG)
        .and_then(|v| v.to_str().ok())
        .map(str::to_string);
    let mut req = client
        .post(format!("{TIDAL_API}/playlists/{playlist_id}/items"))
        .bearer_auth(token)
        .form(&[
            ("trackIds", track_id),
            ("onDupes", "ADD"),
            ("onArtifactNotFound", "SKIP"),
        ]);
    if let Some(etag) = etag {
        req = req.header("If-None-Match", etag);
    }
    let resp = req.send().map_err(|e| SonoraError::Network {
        reason: format!("TIDAL playlist add failed: {e}"),
    })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "TIDAL token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("TIDAL returned {status}"),
        });
    }
    Ok(())
}

fn tidal_playlist_etag(
    client: &reqwest::blocking::Client,
    token: &str,
    playlist_id: &str,
) -> Result<Option<String>, SonoraError> {
    let head_resp = client
        .get(format!("{TIDAL_API}/playlists/{playlist_id}"))
        .bearer_auth(token)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("TIDAL playlist read failed: {e}"),
        })?;
    if head_resp.status().as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "TIDAL token unauthorized".to_string(),
        });
    }
    Ok(head_resp
        .headers()
        .get(reqwest::header::ETAG)
        .and_then(|v| v.to_str().ok())
        .map(str::to_string))
}

fn tidal_remove_track_from_playlist(
    client: &reqwest::blocking::Client,
    token: &str,
    country_code: &str,
    playlist_id: &str,
    track_id: &str,
) -> Result<(), SonoraError> {
    let mut matching_indices = Vec::new();
    let mut offset = 0usize;
    loop {
        let offset_str = offset.to_string();
        let body = tidal_get_json(
            client,
            token,
            &format!("/playlists/{playlist_id}/items"),
            &[
                ("countryCode", country_code),
                ("limit", "100"),
                ("offset", &offset_str),
            ],
        )?;
        let Some(items) = body.get("items").and_then(Value::as_array) else {
            break;
        };
        if items.is_empty() {
            break;
        }
        for (idx, item) in items.iter().enumerate() {
            let id = item
                .get("item")
                .and_then(|inner| inner.get("id"))
                .or_else(|| item.get("id"))
                .and_then(json_id);
            if id.as_deref() == Some(track_id) {
                matching_indices.push(offset + idx);
            }
        }
        offset += items.len();
        let total = body
            .get("totalNumberOfItems")
            .and_then(Value::as_u64)
            .map(|n| n as usize);
        if total.is_some_and(|t| offset >= t) || items.len() < 100 {
            break;
        }
    }
    // Remove highest index first so earlier positions stay valid.
    matching_indices.sort_unstable_by(|a, b| b.cmp(a));
    for idx in matching_indices {
        let etag = tidal_playlist_etag(client, token, playlist_id)?;
        let mut req = client
            .delete(format!("{TIDAL_API}/playlists/{playlist_id}/items/{idx}"))
            .bearer_auth(token);
        if let Some(etag) = etag {
            req = req.header("If-None-Match", etag);
        }
        let resp = req.send().map_err(|e| SonoraError::Network {
            reason: format!("TIDAL playlist remove failed: {e}"),
        })?;
        let status = resp.status();
        if status.as_u16() == 401 {
            return Err(SonoraError::AuthExpired {
                reason: "TIDAL token unauthorized".to_string(),
            });
        }
        if !status.is_success() {
            return Err(SonoraError::Network {
                reason: format!("TIDAL returned {status}"),
            });
        }
    }
    Ok(())
}

fn tidal_get_json(
    client: &reqwest::blocking::Client,
    token: &str,
    path: &str,
    query: &[(&str, &str)],
) -> Result<Value, SonoraError> {
    let resp = client
        .get(format!("{TIDAL_API}{path}"))
        .query(query)
        .bearer_auth(token)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("TIDAL request failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "TIDAL token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("TIDAL returned {status}"),
        });
    }
    resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("TIDAL JSON error: {e}"),
    })
}

fn tidal_image_url(uuid: Option<&str>) -> Option<String> {
    uuid.map(str::trim).filter(|s| !s.is_empty()).map(|u| {
        format!(
            "https://resources.tidal.com/images/{}/320x320.jpg",
            u.replace('-', "/")
        )
    })
}

fn tidal_artists_name(obj: &Value) -> String {
    obj.get("artists")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|a| a.get("name").and_then(Value::as_str))
                .collect::<Vec<_>>()
                .join(", ")
        })
        .filter(|s| !s.is_empty())
        .or_else(|| {
            obj.pointer("/artist/name")
                .and_then(Value::as_str)
                .map(str::to_string)
        })
        .unwrap_or_default()
}

fn tidal_search_all(
    client: &reqwest::blocking::Client,
    token: &str,
    country_code: &str,
    query: &str,
) -> Result<RemoteSearchResults, SonoraError> {
    let body = tidal_get_json(
        client,
        token,
        "/search",
        &[
            ("query", query),
            ("types", "TRACKS,ALBUMS,ARTISTS,PLAYLISTS"),
            ("limit", "30"),
            ("countryCode", country_code),
        ],
    )?;
    Ok(RemoteSearchResults {
        tracks: parse_tidal_tracks(body.pointer("/tracks/items"), false),
        albums: parse_tidal_albums(body.pointer("/albums/items")),
        artists: parse_tidal_artists(body.pointer("/artists/items")),
        playlists: parse_tidal_playlists(body.pointer("/playlists/items"), false),
    })
}

fn parse_tidal_playlists(items: Option<&Value>, wrapped: bool) -> Vec<RemotePlaylist> {
    let Some(items) = items.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|entry| {
            let pl = if wrapped {
                entry
                    .get("playlist")
                    .or_else(|| entry.get("item"))
                    .unwrap_or(entry)
            } else {
                entry
            };
            let id = pl.get("uuid").and_then(Value::as_str)?.trim().to_string();
            if id.is_empty() {
                return None;
            }
            let title = pl.get("title").and_then(Value::as_str)?.to_string();
            let creator = pl
                .pointer("/creator/name")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .unwrap_or("TIDAL")
                .to_string();
            let track_count = pl
                .get("numberOfTracks")
                .and_then(Value::as_u64)
                .and_then(|c| u32::try_from(c).ok())
                .unwrap_or(0);
            let artwork_url = tidal_image_url(
                pl.get("squareImage")
                    .or_else(|| pl.get("image"))
                    .and_then(Value::as_str),
            );
            Some(RemotePlaylist {
                id,
                title,
                subtitle: creator,
                track_count,
                artwork_url,
                provider: "tidal".to_string(),
            })
        })
        .collect()
}

fn tidal_playlists(
    client: &reqwest::blocking::Client,
    token: &str,
    user_id: &str,
    country_code: &str,
) -> Result<Vec<RemotePlaylist>, SonoraError> {
    let body = tidal_get_json(
        client,
        token,
        &format!("/users/{user_id}/favorites/playlists"),
        &[("countryCode", country_code), ("limit", "50")],
    )?;
    Ok(parse_tidal_playlists(body.get("items"), true))
}

fn tidal_playlist_tracks(
    client: &reqwest::blocking::Client,
    token: &str,
    country_code: &str,
    playlist_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let body = tidal_get_json(
        client,
        token,
        &format!("/playlists/{playlist_id}/items"),
        &[("countryCode", country_code), ("limit", "100")],
    )?;
    Ok(parse_tidal_tracks(body.get("items"), true))
}

fn parse_tidal_albums(items: Option<&Value>) -> Vec<RemoteAlbum> {
    let Some(items) = items.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|album| {
            let id = json_id(album.get("id")?)?;
            let title = album.get("title").and_then(Value::as_str)?.to_string();
            let artist = tidal_artists_name(album);
            let year = album
                .get("releaseDate")
                .and_then(Value::as_str)
                .and_then(|d| d.get(..4))
                .and_then(|y| y.parse::<u32>().ok());
            let artwork_url = tidal_image_url(album.get("cover").and_then(Value::as_str));
            let release_type = match album.get("type").and_then(Value::as_str) {
                Some("SINGLE") => "single",
                Some("EP") => "ep",
                Some("COMPILATION") => "compilation",
                _ => "album",
            }
            .to_string();
            Some(RemoteAlbum {
                id,
                title,
                artist,
                year,
                artwork_url,
                provider: "tidal".to_string(),
                release_type,
            })
        })
        .collect()
}

fn parse_tidal_artists(items: Option<&Value>) -> Vec<RemoteArtist> {
    let Some(items) = items.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|artist| {
            let id = json_id(artist.get("id")?)?;
            let name = artist.get("name").and_then(Value::as_str)?.to_string();
            let artwork_url = tidal_image_url(artist.get("picture").and_then(Value::as_str));
            Some(RemoteArtist {
                id,
                name,
                subtitle: String::new(),
                artwork_url,
                provider: "tidal".to_string(),
            })
        })
        .collect()
}

fn tidal_album_tracks(
    client: &reqwest::blocking::Client,
    token: &str,
    country_code: &str,
    album_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let body = tidal_get_json(
        client,
        token,
        &format!("/albums/{album_id}/tracks"),
        &[("countryCode", country_code), ("limit", "100")],
    )?;
    Ok(parse_tidal_tracks(body.get("items"), false))
}

fn tidal_artist_detail(
    client: &reqwest::blocking::Client,
    token: &str,
    country_code: &str,
    artist_id: &str,
) -> Result<RemoteArtistDetail, SonoraError> {
    let (info_res, top_res, albums_res, bio_res) = std::thread::scope(|s| {
        let i_h = s.spawn(|| {
            tidal_get_json(
                client,
                token,
                &format!("/artists/{artist_id}"),
                &[("countryCode", country_code)],
            )
        });
        let t_h = s.spawn(|| {
            tidal_get_json(
                client,
                token,
                &format!("/artists/{artist_id}/toptracks"),
                &[("countryCode", country_code), ("limit", "25")],
            )
        });
        let a_h = s.spawn(|| {
            tidal_get_json(
                client,
                token,
                &format!("/artists/{artist_id}/albums"),
                &[("countryCode", country_code), ("limit", "50")],
            )
        });
        let b_h = s.spawn(|| {
            tidal_get_json(
                client,
                token,
                &format!("/artists/{artist_id}/bio"),
                &[("countryCode", country_code)],
            )
        });
        (
            i_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "artist worker panicked".to_string(),
                })
            }),
            t_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "artist worker panicked".to_string(),
                })
            }),
            a_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "artist worker panicked".to_string(),
                })
            }),
            b_h.join().ok().and_then(Result::ok),
        )
    });

    let info = info_res?;
    let name = info
        .get("name")
        .and_then(Value::as_str)
        .unwrap_or("Artist")
        .to_string();
    let artwork_url = tidal_image_url(info.get("picture").and_then(Value::as_str));
    let top_tracks = top_res
        .map(|b| parse_tidal_tracks(b.get("items"), false))
        .unwrap_or_default();
    let mut albums = albums_res
        .map(|b| parse_tidal_albums(b.get("items")))
        .unwrap_or_default();
    if let Ok(singles_body) = tidal_get_json(
        client,
        token,
        &format!("/artists/{artist_id}/albums"),
        &[
            ("countryCode", country_code),
            ("filter", "EPSANDSINGLES"),
            ("limit", "50"),
        ],
    ) {
        let mut seen: std::collections::HashSet<String> =
            albums.iter().map(|a| a.id.clone()).collect();
        for mut item in parse_tidal_albums(singles_body.get("items")) {
            if item.release_type == "album" {
                item.release_type = "single".to_string();
            }
            if seen.insert(item.id.clone()) {
                albums.push(item);
            }
        }
    }
    let biography = bio_res.and_then(|b| {
        b.get("text")
            .and_then(Value::as_str)
            .and_then(clean_biography_text)
    });
    Ok(RemoteArtistDetail {
        artist: RemoteArtist {
            id: artist_id.to_string(),
            name,
            subtitle: String::new(),
            artwork_url,
            provider: "tidal".to_string(),
        },
        top_tracks,
        albums,
        appears_on: Vec::new(),
        biography,
    })
}

fn parse_tidal_tracks(items: Option<&Value>, wrapped: bool) -> Vec<RemoteTrack> {
    let Some(items) = items.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|entry| {
            let track = if wrapped { entry.get("item")? } else { entry };
            let id = json_id(track.get("id")?)?;
            let title = track.get("title").and_then(Value::as_str)?.to_string();
            let artist = track
                .get("artists")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(|a| a.get("name").and_then(Value::as_str))
                        .collect::<Vec<_>>()
                        .join(", ")
                })
                .filter(|s| !s.is_empty())
                .or_else(|| {
                    track
                        .pointer("/artist/name")
                        .and_then(Value::as_str)
                        .map(str::to_string)
                })
                .unwrap_or_default();
            let album = track
                .pointer("/album/title")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let duration_secs = track.get("duration").and_then(Value::as_u64).unwrap_or(0);
            let artwork_url = track
                .pointer("/album/cover")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .map(|uuid| {
                    format!(
                        "https://resources.tidal.com/images/{}/320x320.jpg",
                        uuid.replace('-', "/")
                    )
                });
            let explicit = track
                .get("explicit")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            Some(RemoteTrack {
                id,
                title,
                artist,
                album,
                duration_ms: duration_secs * 1000,
                artwork_url,
                provider: "tidal".to_string(),
                explicit,
            })
        })
        .collect()
}

// ---------- Subsonic ----------

fn subsonic_library(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
    music_folder_ids: &[String],
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let mut extra: Vec<(&str, &str)> = Vec::new();
    for fid in music_folder_ids {
        extra.push(("musicFolderId", fid.as_str()));
    }
    let body = subsonic_get_json(
        client,
        server,
        "getStarred2.view",
        username,
        token,
        salt,
        &extra,
    )?;
    let starred = parse_subsonic_songs(
        body.pointer("/subsonic-response/starred2/song"),
        server,
        username,
        token,
        salt,
    );
    if !starred.is_empty() {
        return Ok(starred);
    }
    Ok(subsonic_search_all(client, server, username, token, salt, music_folder_ids, "")?.tracks)
}

fn check_subsonic_response(body: &Value) -> Result<(), SonoraError> {
    if body
        .pointer("/subsonic-response/status")
        .and_then(Value::as_str)
        == Some("failed")
    {
        let reason = body
            .pointer("/subsonic-response/error/message")
            .and_then(Value::as_str)
            .unwrap_or("Subsonic request failed")
            .to_string();
        return Err(SonoraError::Network { reason });
    }
    Ok(())
}

fn subsonic_favorite_ids(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
) -> Result<Vec<String>, SonoraError> {
    let body = subsonic_get_json(
        client,
        server,
        "getStarred2.view",
        username,
        token,
        salt,
        &[],
    )?;
    check_subsonic_response(&body)?;
    Ok(parse_subsonic_songs(
        body.pointer("/subsonic-response/starred2/song"),
        server,
        username,
        token,
        salt,
    )
    .into_iter()
    .map(|t| t.id)
    .collect())
}

pub(crate) fn subsonic_get_json(
    client: &reqwest::blocking::Client,
    server: &str,
    endpoint: &str,
    username: &str,
    token: &str,
    salt: &str,
    extra: &[(&str, &str)],
) -> Result<Value, SonoraError> {
    let mut params = vec![
        ("u", username),
        ("t", token),
        ("s", salt),
        ("v", "1.16.1"),
        ("c", "sonora"),
        ("f", "json"),
    ];
    params.extend_from_slice(extra);
    client
        .get(format!("{server}/rest/{endpoint}"))
        .query(&params)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Subsonic {endpoint} failed: {e}"),
        })?
        .json()
        .map_err(|e| SonoraError::Parse {
            reason: format!("Subsonic {endpoint} JSON error: {e}"),
        })
}

fn subsonic_cover_url(
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
    cover: Option<&str>,
) -> Option<String> {
    cover
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(|c| {
            format!(
                "{server}/rest/getCoverArt.view?id={c}&size=300&u={username}&t={token}&s={salt}&v=1.16.1&c=sonora"
            )
        })
}

fn parse_subsonic_playlists(
    playlists: Option<&Value>,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
) -> Vec<RemotePlaylist> {
    let Some(items) = playlists.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("id")?)?;
            let title = item.get("name").and_then(Value::as_str)?.to_string();
            let subtitle = item
                .get("owner")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let track_count = item
                .get("songCount")
                .and_then(Value::as_u64)
                .and_then(|c| u32::try_from(c).ok())
                .unwrap_or(0);
            let artwork_url = subsonic_cover_url(
                server,
                username,
                token,
                salt,
                item.get("coverArt").and_then(Value::as_str),
            );
            Some(RemotePlaylist {
                id,
                title,
                subtitle,
                track_count,
                artwork_url,
                provider: "subsonic".to_string(),
            })
        })
        .collect()
}

fn subsonic_playlists(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
) -> Result<Vec<RemotePlaylist>, SonoraError> {
    let body = subsonic_get_json(
        client,
        server,
        "getPlaylists.view",
        username,
        token,
        salt,
        &[],
    )?;
    Ok(parse_subsonic_playlists(
        body.pointer("/subsonic-response/playlists/playlist"),
        server,
        username,
        token,
        salt,
    ))
}

fn subsonic_playlist_tracks(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
    playlist_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let body = subsonic_get_json(
        client,
        server,
        "getPlaylist.view",
        username,
        token,
        salt,
        &[("id", playlist_id)],
    )?;
    Ok(parse_subsonic_songs(
        body.pointer("/subsonic-response/playlist/entry"),
        server,
        username,
        token,
        salt,
    ))
}

fn subsonic_search_all(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
    music_folder_ids: &[String],
    query: &str,
) -> Result<RemoteSearchResults, SonoraError> {
    let (search_res, playlists_res) = std::thread::scope(|s| {
        let s_h = s.spawn(|| {
            let mut extra: Vec<(&str, &str)> = vec![
                ("query", query),
                ("songCount", "50"),
                ("artistCount", "30"),
                ("albumCount", "30"),
            ];
            for fid in music_folder_ids {
                extra.push(("musicFolderId", fid.as_str()));
            }
            subsonic_get_json(
                client,
                server,
                "search3.view",
                username,
                token,
                salt,
                &extra,
            )
        });
        let p_h = s.spawn(|| subsonic_playlists(client, server, username, token, salt));
        (
            s_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
            p_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
        )
    });
    let body = search_res?;
    let q_lower = query.to_lowercase();
    let playlists = playlists_res
        .unwrap_or_default()
        .into_iter()
        .filter(|p| {
            p.title.to_lowercase().contains(&q_lower)
                || p.subtitle.to_lowercase().contains(&q_lower)
        })
        .collect();
    Ok(RemoteSearchResults {
        tracks: parse_subsonic_songs(
            body.pointer("/subsonic-response/searchResult3/song"),
            server,
            username,
            token,
            salt,
        ),
        albums: parse_subsonic_albums(
            body.pointer("/subsonic-response/searchResult3/album"),
            server,
            username,
            token,
            salt,
        ),
        artists: parse_subsonic_artists(
            body.pointer("/subsonic-response/searchResult3/artist"),
            server,
            username,
            token,
            salt,
        ),
        playlists,
    })
}

fn parse_subsonic_albums(
    albums: Option<&Value>,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
) -> Vec<RemoteAlbum> {
    let Some(items) = albums.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("id")?)?;
            let title = item
                .get("name")
                .or_else(|| item.get("title"))
                .and_then(Value::as_str)?
                .to_string();
            let artist = item
                .get("artist")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let year = item
                .get("year")
                .and_then(Value::as_u64)
                .and_then(|y| u32::try_from(y).ok());
            let artwork_url = subsonic_cover_url(
                server,
                username,
                token,
                salt,
                item.get("coverArt").and_then(Value::as_str),
            );
            let release_type = subsonic_release_type(item);
            Some(RemoteAlbum {
                id,
                title,
                artist,
                year,
                artwork_url,
                provider: "subsonic".to_string(),
                release_type,
            })
        })
        .collect()
}

fn parse_subsonic_artists(
    artists: Option<&Value>,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
) -> Vec<RemoteArtist> {
    let Some(items) = artists.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("id")?)?;
            let name = item.get("name").and_then(Value::as_str)?.to_string();
            let artwork_url = subsonic_cover_url(
                server,
                username,
                token,
                salt,
                item.get("coverArt").and_then(Value::as_str),
            )
            .or_else(|| {
                item.get("artistImageUrl")
                    .and_then(Value::as_str)
                    .filter(|s| !s.is_empty())
                    .map(str::to_string)
            });
            Some(RemoteArtist {
                id,
                name,
                subtitle: String::new(),
                artwork_url,
                provider: "subsonic".to_string(),
            })
        })
        .collect()
}

fn subsonic_album_tracks(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
    album_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let body = subsonic_get_json(
        client,
        server,
        "getAlbum.view",
        username,
        token,
        salt,
        &[("id", album_id)],
    )?;
    Ok(parse_subsonic_songs(
        body.pointer("/subsonic-response/album/song"),
        server,
        username,
        token,
        salt,
    ))
}

fn subsonic_artist_detail(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
    music_folder_ids: &[String],
    artist_id: &str,
) -> Result<RemoteArtistDetail, SonoraError> {
    let body = subsonic_get_json(
        client,
        server,
        "getArtist.view",
        username,
        token,
        salt,
        &[("id", artist_id)],
    )?;
    let artist_node = body.pointer("/subsonic-response/artist");
    let name = artist_node
        .and_then(|a| a.get("name"))
        .and_then(Value::as_str)
        .unwrap_or("Artist")
        .to_string();
    let artwork_url = artist_node.and_then(|a| {
        subsonic_cover_url(
            server,
            username,
            token,
            salt,
            a.get("coverArt").and_then(Value::as_str),
        )
        .or_else(|| {
            a.get("artistImageUrl")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .map(str::to_string)
        })
    });
    let albums = parse_subsonic_albums(
        artist_node.and_then(|a| a.get("album")),
        server,
        username,
        token,
        salt,
    );
    let mut top_tracks = subsonic_get_json(
        client,
        server,
        "getTopSongs.view",
        username,
        token,
        salt,
        &[("artist", &name), ("count", "20")],
    )
    .ok()
    .map(|b| {
        parse_subsonic_songs(
            b.pointer("/subsonic-response/topSongs/song"),
            server,
            username,
            token,
            salt,
        )
    })
    .unwrap_or_default();
    if top_tracks.is_empty() && !name.is_empty() {
        top_tracks = subsonic_search_all(
            client,
            server,
            username,
            token,
            salt,
            music_folder_ids,
            &name,
        )
        .map(|r| r.tracks)
        .unwrap_or_default();
    }
    let biography = subsonic_get_json(
        client,
        server,
        "getArtistInfo2.view",
        username,
        token,
        salt,
        &[("id", artist_id), ("count", "0")],
    )
    .ok()
    .and_then(|b| {
        b.pointer("/subsonic-response/artistInfo2/biography")
            .and_then(Value::as_str)
            .and_then(clean_biography_text)
    });
    Ok(RemoteArtistDetail {
        artist: RemoteArtist {
            id: artist_id.to_string(),
            name,
            subtitle: String::new(),
            artwork_url,
            provider: "subsonic".to_string(),
        },
        top_tracks,
        albums,
        appears_on: Vec::new(),
        biography,
    })
}

fn parse_subsonic_songs(
    songs: Option<&Value>,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
) -> Vec<RemoteTrack> {
    let Some(items) = songs.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("id")?)?;
            let title = item.get("title").and_then(Value::as_str)?.to_string();
            let artist = item
                .get("artist")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let album = item
                .get("album")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let duration_secs = item.get("duration").and_then(Value::as_u64).unwrap_or(0);
            let artwork_url = item
                .get("coverArt")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .map(|cover| {
                    format!(
                        "{server}/rest/getCoverArt.view?id={cover}&size=300&u={username}&t={token}&s={salt}&v=1.16.1&c=sonora"
                    )
                });
            let explicit = item
                .get("explicitStatus")
                .and_then(Value::as_str)
                .is_some_and(|v| v.eq_ignore_ascii_case("explicit"));
            Some(RemoteTrack {
                id,
                title,
                artist,
                album,
                duration_ms: duration_secs * 1000,
                artwork_url,
                provider: "subsonic".to_string(),
                explicit,
            })
        })
        .collect()
}

// ---------- Jellyfin ----------

pub(crate) fn jellyfin_get_json(
    client: &reqwest::blocking::Client,
    server: &str,
    path: &str,
    token: &str,
    device_id: &str,
    params: &[(&str, &str)],
) -> Result<Value, SonoraError> {
    let auth_header = format!("{}, Token=\"{token}\"", jellyfin_auth_header(device_id));
    let resp = client
        .get(format!("{server}{path}"))
        .query(params)
        .header("Authorization", &auth_header)
        .header("X-Emby-Authorization", &auth_header)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Jellyfin request failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "Jellyfin token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("Jellyfin returned {status}"),
        });
    }
    resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("Jellyfin JSON error: {e}"),
    })
}

fn parse_jellyfin_tracks(server: &str, items: Option<&Value>) -> Vec<RemoteTrack> {
    let Some(items) = items.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = item.get("Id").and_then(Value::as_str)?.to_string();
            let title = item.get("Name").and_then(Value::as_str)?.to_string();
            let artist = item
                .get("Artists")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(Value::as_str)
                        .collect::<Vec<_>>()
                        .join(", ")
                })
                .filter(|s| !s.is_empty())
                .or_else(|| {
                    item.get("AlbumArtist")
                        .and_then(Value::as_str)
                        .map(str::to_string)
                })
                .unwrap_or_default();
            let album = item
                .get("Album")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let duration_ms = item
                .get("RunTimeTicks")
                .and_then(Value::as_u64)
                .map(|ticks| ticks / 10_000)
                .unwrap_or(0);
            let art_id = item
                .get("AlbumId")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .unwrap_or(id.as_str());
            let artwork_url = Some(format!(
                "{server}/Items/{art_id}/Images/Primary?maxWidth=300"
            ));
            Some(RemoteTrack {
                id,
                title,
                artist,
                album,
                duration_ms,
                artwork_url,
                provider: "jellyfin".to_string(),
                explicit: false,
            })
        })
        .collect()
}

fn parse_jellyfin_albums(server: &str, items: Option<&Value>) -> Vec<RemoteAlbum> {
    let Some(items) = items.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = item.get("Id").and_then(Value::as_str)?.to_string();
            let title = item.get("Name").and_then(Value::as_str)?.to_string();
            let artist = item
                .get("AlbumArtist")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .map(str::to_string)
                .or_else(|| {
                    item.get("Artists").and_then(Value::as_array).map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .collect::<Vec<_>>()
                            .join(", ")
                    })
                })
                .unwrap_or_default();
            let year = item
                .get("ProductionYear")
                .and_then(Value::as_u64)
                .and_then(|y| u32::try_from(y).ok());
            let artwork_url = Some(format!("{server}/Items/{id}/Images/Primary?maxWidth=300"));
            let release_type =
                if item.get("IsCompilation").and_then(Value::as_bool) == Some(true) {
                    "compilation"
                } else {
                    "album"
                }
                .to_string();
            Some(RemoteAlbum {
                id,
                title,
                artist,
                year,
                artwork_url,
                provider: "jellyfin".to_string(),
                release_type,
            })
        })
        .collect()
}

fn parse_jellyfin_artists(server: &str, items: Option<&Value>) -> Vec<RemoteArtist> {
    let Some(items) = items.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = item.get("Id").and_then(Value::as_str)?.to_string();
            let name = item.get("Name").and_then(Value::as_str)?.to_string();
            let artwork_url = Some(format!("{server}/Items/{id}/Images/Primary?maxWidth=300"));
            Some(RemoteArtist {
                id,
                name,
                subtitle: String::new(),
                artwork_url,
                provider: "jellyfin".to_string(),
            })
        })
        .collect()
}

fn jellyfin_set_track_favorite(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    track_id: &str,
    liked: bool,
) -> Result<(), SonoraError> {
    let auth_header = format!("{}, Token=\"{token}\"", jellyfin_auth_header(device_id));
    let url = format!("{server}/UserFavoriteItems/{track_id}");
    let builder = if liked {
        client.post(url)
    } else {
        client.delete(url)
    };
    let resp = builder
        .query(&[("userId", user_id)])
        .header("Authorization", &auth_header)
        .header("X-Emby-Authorization", &auth_header)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Jellyfin favorite request failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "Jellyfin token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("Jellyfin returned {status}"),
        });
    }
    Ok(())
}

fn jellyfin_add_track_to_playlist(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    playlist_id: &str,
    track_id: &str,
) -> Result<(), SonoraError> {
    let auth_header = format!("{}, Token=\"{token}\"", jellyfin_auth_header(device_id));
    let resp = client
        .post(format!("{server}/Playlists/{playlist_id}/Items"))
        .query(&[("userId", user_id), ("ids", track_id)])
        .header("Authorization", &auth_header)
        .header("X-Emby-Authorization", &auth_header)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Jellyfin playlist add failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "Jellyfin token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("Jellyfin returned {status}"),
        });
    }
    Ok(())
}

fn jellyfin_remove_track_from_playlist(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    playlist_id: &str,
    track_id: &str,
) -> Result<(), SonoraError> {
    let body = jellyfin_get_json(
        client,
        server,
        &format!("/Playlists/{playlist_id}/Items"),
        token,
        device_id,
        &[("UserId", user_id), ("Limit", "500")],
    )?;
    let entry_ids = jellyfin_matching_entry_ids(body.get("Items"), track_id);
    if entry_ids.is_empty() {
        return Ok(());
    }
    let auth_header = format!("{}, Token=\"{token}\"", jellyfin_auth_header(device_id));
    let joined = entry_ids.join(",");
    let resp = client
        .delete(format!("{server}/Playlists/{playlist_id}/Items"))
        .query(&[("entryIds", joined.as_str())])
        .header("Authorization", &auth_header)
        .header("X-Emby-Authorization", &auth_header)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Jellyfin playlist remove failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "Jellyfin token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("Jellyfin returned {status}"),
        });
    }
    Ok(())
}

fn jellyfin_favorite_ids(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
) -> Result<Vec<String>, SonoraError> {
    let body = jellyfin_get_json(
        client,
        server,
        &format!("/Users/{user_id}/Items"),
        token,
        device_id,
        &[
            ("IncludeItemTypes", "Audio"),
            ("Recursive", "true"),
            ("IsFavorite", "true"),
            ("Limit", "500"),
        ],
    )?;
    Ok(parse_jellyfin_tracks(server, body.get("Items"))
        .into_iter()
        .map(|t| t.id)
        .collect())
}

fn jellyfin_query(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    extra: &[(&str, &str)],
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let mut params = vec![
        ("IncludeItemTypes", "Audio"),
        ("Recursive", "true"),
        ("Limit", "100"),
    ];
    params.extend_from_slice(extra);
    let body = jellyfin_get_json(
        client,
        server,
        &format!("/Users/{user_id}/Items"),
        token,
        device_id,
        &params,
    )?;
    Ok(parse_jellyfin_tracks(server, body.get("Items")))
}

fn jellyfin_library(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let favs = jellyfin_query(
        client,
        server,
        user_id,
        token,
        device_id,
        &[
            ("IsFavorite", "true"),
            ("SortBy", "DateCreated"),
            ("SortOrder", "Descending"),
        ],
    )?;
    if !favs.is_empty() {
        return Ok(favs);
    }
    jellyfin_query(
        client,
        server,
        user_id,
        token,
        device_id,
        &[("SortBy", "SortName"), ("SortOrder", "Ascending")],
    )
}

fn parse_jellyfin_playlists(server: &str, items: Option<&Value>) -> Vec<RemotePlaylist> {
    let Some(items) = items.and_then(Value::as_array) else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = item.get("Id").and_then(Value::as_str)?.to_string();
            let title = item.get("Name").and_then(Value::as_str)?.to_string();
            let track_count = item
                .get("ChildCount")
                .and_then(Value::as_u64)
                .and_then(|c| u32::try_from(c).ok())
                .unwrap_or(0);
            let artwork_url = Some(format!("{server}/Items/{id}/Images/Primary?maxWidth=300"));
            Some(RemotePlaylist {
                id,
                title,
                subtitle: String::new(),
                track_count,
                artwork_url,
                provider: "jellyfin".to_string(),
            })
        })
        .collect()
}

fn jellyfin_playlists(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    query: Option<&str>,
) -> Result<Vec<RemotePlaylist>, SonoraError> {
    let mut params = vec![
        ("IncludeItemTypes", "Playlist"),
        ("Recursive", "true"),
        ("Limit", "50"),
    ];
    if let Some(q) = query {
        params.push(("SearchTerm", q));
    }
    let body = jellyfin_get_json(
        client,
        server,
        &format!("/Users/{user_id}/Items"),
        token,
        device_id,
        &params,
    )?;
    Ok(parse_jellyfin_playlists(server, body.get("Items")))
}

fn jellyfin_playlist_tracks(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    playlist_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let body = jellyfin_get_json(
        client,
        server,
        &format!("/Playlists/{playlist_id}/Items"),
        token,
        device_id,
        &[("UserId", user_id), ("Limit", "200")],
    )?;
    Ok(parse_jellyfin_tracks(server, body.get("Items")))
}

fn jellyfin_search_all(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    query: &str,
) -> Result<RemoteSearchResults, SonoraError> {
    let (tracks_res, albums_res, artists_res, playlists_res) = std::thread::scope(|s| {
        let t_h = s.spawn(|| {
            jellyfin_query(
                client,
                server,
                user_id,
                token,
                device_id,
                &[("SearchTerm", query)],
            )
        });
        let al_h = s.spawn(|| {
            jellyfin_get_json(
                client,
                server,
                &format!("/Users/{user_id}/Items"),
                token,
                device_id,
                &[
                    ("IncludeItemTypes", "MusicAlbum"),
                    ("Recursive", "true"),
                    ("Limit", "30"),
                    ("SearchTerm", query),
                ],
            )
            .map(|b| parse_jellyfin_albums(server, b.get("Items")))
        });
        let ar_h = s.spawn(|| {
            jellyfin_get_json(
                client,
                server,
                "/Artists",
                token,
                device_id,
                &[("UserId", user_id), ("searchTerm", query), ("Limit", "30")],
            )
            .map(|b| parse_jellyfin_artists(server, b.get("Items")))
        });
        let pl_h =
            s.spawn(|| jellyfin_playlists(client, server, user_id, token, device_id, Some(query)));
        (
            t_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
            al_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
            ar_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
            pl_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
        )
    });

    merge_parallel_search(tracks_res, albums_res, artists_res, playlists_res)
}

fn jellyfin_album_tracks(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    album_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    jellyfin_query(
        client,
        server,
        user_id,
        token,
        device_id,
        &[
            ("ParentId", album_id),
            ("SortBy", "ParentIndexNumber,IndexNumber,SortName"),
            ("SortOrder", "Ascending"),
            ("Limit", "200"),
        ],
    )
}

fn jellyfin_artist_detail(
    client: &reqwest::blocking::Client,
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    artist_id: &str,
) -> Result<RemoteArtistDetail, SonoraError> {
    let (info_res, top_res, albums_res) = std::thread::scope(|s| {
        let i_h = s.spawn(|| {
            jellyfin_get_json(
                client,
                server,
                &format!("/Users/{user_id}/Items/{artist_id}"),
                token,
                device_id,
                &[],
            )
        });
        let t_h = s.spawn(|| {
            jellyfin_query(
                client,
                server,
                user_id,
                token,
                device_id,
                &[
                    ("ArtistIds", artist_id),
                    ("SortBy", "PlayCount,CommunityRating,SortName"),
                    ("SortOrder", "Descending"),
                    ("Limit", "20"),
                ],
            )
        });
        let a_h = s.spawn(|| {
            jellyfin_get_json(
                client,
                server,
                &format!("/Users/{user_id}/Items"),
                token,
                device_id,
                &[
                    ("IncludeItemTypes", "MusicAlbum"),
                    ("Recursive", "true"),
                    ("AlbumArtistIds", artist_id),
                    ("SortBy", "ProductionYear,PremiereDate,SortName"),
                    ("SortOrder", "Descending"),
                    ("Limit", "50"),
                ],
            )
            .map(|b| parse_jellyfin_albums(server, b.get("Items")))
        });
        (
            i_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "artist worker panicked".to_string(),
                })
            }),
            t_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "artist worker panicked".to_string(),
                })
            }),
            a_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "artist worker panicked".to_string(),
                })
            }),
        )
    });

    let info = info_res?;
    let name = info
        .get("Name")
        .and_then(Value::as_str)
        .unwrap_or("Artist")
        .to_string();
    let biography = info
        .get("Overview")
        .and_then(Value::as_str)
        .and_then(clean_biography_text);
    Ok(RemoteArtistDetail {
        artist: RemoteArtist {
            id: artist_id.to_string(),
            name,
            subtitle: String::new(),
            artwork_url: Some(format!(
                "{server}/Items/{artist_id}/Images/Primary?maxWidth=300"
            )),
            provider: "jellyfin".to_string(),
        },
        top_tracks: top_res.unwrap_or_default(),
        albums: albums_res.unwrap_or_default(),
        appears_on: Vec::new(),
        biography,
    })
}

// ---------- Plex ----------

pub(crate) fn plex_resolve_music_section(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    account_token: &str,
) -> Result<(String, String, String), SonoraError> {
    let client_id = plex_client_id(data_dir).map_err(|reason| SonoraError::Network { reason })?;
    let resources: Value = client
        .get(format!("{PLEX_API}/resources"))
        .query(&[("includeHttps", "1"), ("includeRelay", "1")])
        .header("Accept", "application/json")
        .header("X-Plex-Client-Identifier", &client_id)
        .header("X-Plex-Product", PLEX_PRODUCT)
        .header("X-Plex-Token", account_token)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("plex.tv resources failed: {e}"),
        })?
        .json()
        .map_err(|e| SonoraError::Parse {
            reason: format!("plex.tv resources JSON error: {e}"),
        })?;
    let servers = resources.as_array().ok_or_else(|| SonoraError::Parse {
        reason: "plex.tv returned no servers".to_string(),
    })?;
    for srv in servers {
        let provides = srv.get("provides").and_then(Value::as_str).unwrap_or("");
        if !provides.contains("server") {
            continue;
        }
        let srv_token = srv
            .get("accessToken")
            .and_then(Value::as_str)
            .filter(|s| !s.is_empty())
            .unwrap_or(account_token);
        let Some(conns) = srv.get("connections").and_then(Value::as_array) else {
            continue;
        };
        for conn in conns {
            let Some(uri) = conn.get("uri").and_then(Value::as_str) else {
                continue;
            };
            let uri = uri.trim_end_matches('/');
            let Ok(resp) = client
                .get(format!("{uri}/library/sections"))
                .header("Accept", "application/json")
                .header("X-Plex-Client-Identifier", &client_id)
                .header("X-Plex-Token", srv_token)
                .send()
            else {
                continue;
            };
            if !resp.status().is_success() {
                continue;
            }
            let Ok(body) = resp.json::<Value>() else {
                continue;
            };
            if let Some(section_key) = body
                .pointer("/MediaContainer/Directory")
                .and_then(Value::as_array)
                .and_then(|dirs| {
                    dirs.iter()
                        .find(|d| d.get("type").and_then(Value::as_str) == Some("artist"))
                })
                .and_then(|d| d.get("key").and_then(Value::as_str))
            {
                return Ok((
                    uri.to_string(),
                    srv_token.to_string(),
                    section_key.to_string(),
                ));
            }
        }
    }
    Err(SonoraError::Network {
        reason: "no reachable Plex music library found".to_string(),
    })
}

pub(crate) fn plex_get_json(
    client: &reqwest::blocking::Client,
    uri: &str,
    srv_token: &str,
    path: &str,
    params: &[(&str, &str)],
) -> Result<Value, SonoraError> {
    let resp = client
        .get(format!("{uri}{path}"))
        .query(params)
        .header("Accept", "application/json")
        .header("X-Plex-Token", srv_token)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Plex request failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "Plex token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("Plex returned {status}"),
        });
    }
    resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("Plex JSON error: {e}"),
    })
}

fn parse_plex_tracks(uri: &str, srv_token: &str, body: &Value) -> Vec<RemoteTrack> {
    let Some(items) = body
        .pointer("/MediaContainer/Metadata")
        .and_then(Value::as_array)
    else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("ratingKey")?)?;
            let title = item.get("title").and_then(Value::as_str)?.to_string();
            let artist = item
                .get("originalTitle")
                .or_else(|| item.get("grandparentTitle"))
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let album = item
                .get("parentTitle")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let duration_ms = item.get("duration").and_then(Value::as_u64).unwrap_or(0);
            let artwork_url = item
                .get("thumb")
                .or_else(|| item.get("parentThumb"))
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .map(|thumb| format!("{uri}{thumb}?X-Plex-Token={srv_token}"));
            Some(RemoteTrack {
                id,
                title,
                artist,
                album,
                duration_ms,
                artwork_url,
                provider: "plex".to_string(),
                explicit: false,
            })
        })
        .collect()
}

fn parse_plex_albums(uri: &str, srv_token: &str, body: &Value) -> Vec<RemoteAlbum> {
    let Some(items) = body
        .pointer("/MediaContainer/Metadata")
        .and_then(Value::as_array)
    else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("ratingKey")?)?;
            let title = item.get("title").and_then(Value::as_str)?.to_string();
            let artist = item
                .get("parentTitle")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let year = item
                .get("year")
                .and_then(Value::as_u64)
                .and_then(|y| u32::try_from(y).ok());
            let artwork_url = item
                .get("thumb")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .map(|thumb| format!("{uri}{thumb}?X-Plex-Token={srv_token}"));
            Some(RemoteAlbum {
                id,
                title,
                artist,
                year,
                artwork_url,
                provider: "plex".to_string(),
                release_type: "album".to_string(),
            })
        })
        .collect()
}

fn parse_plex_artists(uri: &str, srv_token: &str, body: &Value) -> Vec<RemoteArtist> {
    let Some(items) = body
        .pointer("/MediaContainer/Metadata")
        .and_then(Value::as_array)
    else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("ratingKey")?)?;
            let name = item.get("title").and_then(Value::as_str)?.to_string();
            let artwork_url = item
                .get("thumb")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .map(|thumb| format!("{uri}{thumb}?X-Plex-Token={srv_token}"));
            Some(RemoteArtist {
                id,
                name,
                subtitle: String::new(),
                artwork_url,
                provider: "plex".to_string(),
            })
        })
        .collect()
}

fn plex_rating_value(liked: bool) -> &'static str {
    if liked { "10" } else { "-1" }
}

fn plex_set_track_favorite(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
    track_id: &str,
    liked: bool,
) -> Result<(), SonoraError> {
    let (uri, srv_token, _) = plex_resolve_music_section(client, data_dir, token)?;
    let resp = client
        .put(format!("{uri}/:/rate"))
        .query(&[
            ("key", track_id),
            ("identifier", "com.plexapp.plugins.library"),
            ("rating", plex_rating_value(liked)),
        ])
        .header("Accept", "application/json")
        .header("X-Plex-Token", &srv_token)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Plex favorite request failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "Plex token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("Plex returned {status}"),
        });
    }
    Ok(())
}

fn plex_add_track_to_playlist(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
    playlist_id: &str,
    track_id: &str,
) -> Result<(), SonoraError> {
    let (uri, srv_token, _) = plex_resolve_music_section(client, data_dir, token)?;
    let id_body = plex_get_json(client, &uri, &srv_token, "/identity", &[])?;
    let server_id = id_body
        .pointer("/MediaContainer/machineIdentifier")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| SonoraError::Parse {
            reason: "Plex server id missing".to_string(),
        })?;
    let item_uri =
        format!("server://{server_id}/com.plexapp.plugins.library/library/metadata/{track_id}");
    let resp = client
        .put(format!("{uri}/playlists/{playlist_id}/items"))
        .query(&[("uri", item_uri.as_str())])
        .header("Accept", "application/json")
        .header("X-Plex-Token", &srv_token)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Plex playlist add failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "Plex token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("Plex returned {status}"),
        });
    }
    Ok(())
}

fn plex_remove_track_from_playlist(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
    playlist_id: &str,
    track_id: &str,
) -> Result<(), SonoraError> {
    let (uri, srv_token, _) = plex_resolve_music_section(client, data_dir, token)?;
    let body = plex_get_json(
        client,
        &uri,
        &srv_token,
        &format!("/playlists/{playlist_id}/items"),
        &[],
    )?;
    let item_ids = plex_matching_playlist_item_ids(&body, track_id);
    for item_id in item_ids {
        let resp = client
            .delete(format!("{uri}/playlists/{playlist_id}/items/{item_id}"))
            .header("Accept", "application/json")
            .header("X-Plex-Token", &srv_token)
            .send()
            .map_err(|e| SonoraError::Network {
                reason: format!("Plex playlist remove failed: {e}"),
            })?;
        let status = resp.status();
        if status.as_u16() == 401 {
            return Err(SonoraError::AuthExpired {
                reason: "Plex token unauthorized".to_string(),
            });
        }
        if !status.is_success() {
            return Err(SonoraError::Network {
                reason: format!("Plex returned {status}"),
            });
        }
    }
    Ok(())
}

fn plex_favorite_ids(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
) -> Result<Vec<String>, SonoraError> {
    let (uri, srv_token, section_key) = plex_resolve_music_section(client, data_dir, token)?;
    let body = plex_get_json(
        client,
        &uri,
        &srv_token,
        &format!("/library/sections/{section_key}/all"),
        &[
            ("type", "10"),
            ("userRating", "10"),
            ("X-Plex-Container-Size", "500"),
        ],
    )?;
    Ok(parse_plex_tracks(&uri, &srv_token, &body)
        .into_iter()
        .map(|t| t.id)
        .collect())
}

fn plex_library(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let (uri, srv_token, section_key) = plex_resolve_music_section(client, data_dir, token)?;
    let body = plex_get_json(
        client,
        &uri,
        &srv_token,
        &format!("/library/sections/{section_key}/all"),
        &[("type", "10"), ("X-Plex-Container-Size", "100")],
    )?;
    Ok(parse_plex_tracks(&uri, &srv_token, &body))
}

fn parse_plex_playlists(uri: &str, srv_token: &str, body: &Value) -> Vec<RemotePlaylist> {
    let Some(items) = body
        .pointer("/MediaContainer/Metadata")
        .and_then(Value::as_array)
    else {
        return Vec::new();
    };
    items
        .iter()
        .filter_map(|item| {
            let id = json_id(item.get("ratingKey")?)?;
            let title = item.get("title").and_then(Value::as_str)?.to_string();
            let track_count = item
                .get("leafCount")
                .and_then(Value::as_u64)
                .and_then(|c| u32::try_from(c).ok())
                .unwrap_or(0);
            let artwork_url = item
                .get("composite")
                .or_else(|| item.get("thumb"))
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .map(|thumb| format!("{uri}{thumb}?X-Plex-Token={srv_token}"));
            Some(RemotePlaylist {
                id,
                title,
                subtitle: String::new(),
                track_count,
                artwork_url,
                provider: "plex".to_string(),
            })
        })
        .collect()
}

fn plex_playlists(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
) -> Result<Vec<RemotePlaylist>, SonoraError> {
    let (uri, srv_token, _) = plex_resolve_music_section(client, data_dir, token)?;
    let body = plex_get_json(
        client,
        &uri,
        &srv_token,
        "/playlists",
        &[("playlistType", "audio")],
    )?;
    Ok(parse_plex_playlists(&uri, &srv_token, &body))
}

fn plex_playlist_tracks(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
    playlist_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let (uri, srv_token, _) = plex_resolve_music_section(client, data_dir, token)?;
    let body = plex_get_json(
        client,
        &uri,
        &srv_token,
        &format!("/playlists/{playlist_id}/items"),
        &[],
    )?;
    Ok(parse_plex_tracks(&uri, &srv_token, &body))
}

fn plex_search_all(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
    query: &str,
) -> Result<RemoteSearchResults, SonoraError> {
    let (uri, srv_token, section_key) = plex_resolve_music_section(client, data_dir, token)?;
    let path = format!("/library/sections/{section_key}/search");
    let q_lower = query.to_lowercase();
    let (tracks_res, albums_res, artists_res, playlists_res) = std::thread::scope(|s| {
        let t_h = s.spawn(|| {
            plex_get_json(
                client,
                &uri,
                &srv_token,
                &path,
                &[
                    ("type", "10"),
                    ("query", query),
                    ("X-Plex-Container-Size", "50"),
                ],
            )
            .map(|b| parse_plex_tracks(&uri, &srv_token, &b))
        });
        let al_h = s.spawn(|| {
            plex_get_json(
                client,
                &uri,
                &srv_token,
                &path,
                &[
                    ("type", "9"),
                    ("query", query),
                    ("X-Plex-Container-Size", "30"),
                ],
            )
            .map(|b| parse_plex_albums(&uri, &srv_token, &b))
        });
        let ar_h = s.spawn(|| {
            plex_get_json(
                client,
                &uri,
                &srv_token,
                &path,
                &[
                    ("type", "8"),
                    ("query", query),
                    ("X-Plex-Container-Size", "30"),
                ],
            )
            .map(|b| parse_plex_artists(&uri, &srv_token, &b))
        });
        let pl_h = s.spawn(|| {
            plex_get_json(
                client,
                &uri,
                &srv_token,
                "/playlists",
                &[("playlistType", "audio")],
            )
            .map(|b| {
                parse_plex_playlists(&uri, &srv_token, &b)
                    .into_iter()
                    .filter(|p| p.title.to_lowercase().contains(&q_lower))
                    .collect()
            })
        });
        (
            t_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
            al_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
            ar_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
            pl_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "search worker panicked".to_string(),
                })
            }),
        )
    });

    merge_parallel_search(tracks_res, albums_res, artists_res, playlists_res)
}

fn plex_album_tracks(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
    album_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let (uri, srv_token, _) = plex_resolve_music_section(client, data_dir, token)?;
    let body = plex_get_json(
        client,
        &uri,
        &srv_token,
        &format!("/library/metadata/{album_id}/children"),
        &[],
    )?;
    Ok(parse_plex_tracks(&uri, &srv_token, &body))
}

fn plex_artist_detail(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    token: &str,
    artist_id: &str,
) -> Result<RemoteArtistDetail, SonoraError> {
    let (uri, srv_token, section_key) = plex_resolve_music_section(client, data_dir, token)?;
    let (info_res, top_res, albums_res) = std::thread::scope(|s| {
        let i_h = s.spawn(|| {
            plex_get_json(
                client,
                &uri,
                &srv_token,
                &format!("/library/metadata/{artist_id}"),
                &[],
            )
        });
        let t_h = s.spawn(|| {
            plex_get_json(
                client,
                &uri,
                &srv_token,
                &format!("/library/sections/{section_key}/all"),
                &[
                    ("type", "10"),
                    ("artist.id", artist_id),
                    ("sort", "viewCount:desc"),
                    ("X-Plex-Container-Size", "20"),
                ],
            )
            .map(|b| parse_plex_tracks(&uri, &srv_token, &b))
        });
        let a_h = s.spawn(|| {
            plex_get_json(
                client,
                &uri,
                &srv_token,
                &format!("/library/metadata/{artist_id}/children"),
                &[],
            )
            .map(|b| parse_plex_albums(&uri, &srv_token, &b))
        });
        (
            i_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "artist worker panicked".to_string(),
                })
            }),
            t_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "artist worker panicked".to_string(),
                })
            }),
            a_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "artist worker panicked".to_string(),
                })
            }),
        )
    });

    let info_body = info_res?;
    let artist = parse_plex_artists(&uri, &srv_token, &info_body)
        .into_iter()
        .next()
        .unwrap_or_else(|| RemoteArtist {
            id: artist_id.to_string(),
            name: "Artist".to_string(),
            subtitle: String::new(),
            artwork_url: None,
            provider: "plex".to_string(),
        });

    let biography = info_body
        .pointer("/MediaContainer/Metadata/0/summary")
        .and_then(Value::as_str)
        .and_then(clean_biography_text);

    Ok(RemoteArtistDetail {
        artist,
        top_tracks: top_res.unwrap_or_default(),
        albums: albums_res.unwrap_or_default(),
        appears_on: Vec::new(),
        biography,
    })
}

fn json_id(v: &Value) -> Option<String> {
    v.as_str()
        .map(str::to_string)
        .or_else(|| v.as_u64().map(|n| n.to_string()))
        .or_else(|| v.as_i64().map(|n| n.to_string()))
}

struct YtPlayerClient<'a> {
    client_name: &'a str,
    client_version: &'a str,
    client_id: &'a str,
    user_agent: &'a str,
    extra: &'a [(&'a str, &'a str)],
}

const YT_VISIONOS_CLIENT: YtPlayerClient<'static> = YtPlayerClient {
    client_name: "VISIONOS",
    client_version: "1.02",
    client_id: "101",
    user_agent: "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
    extra: &[
        ("deviceMake", "Apple"),
        ("deviceModel", "RealityDevice17,1"),
        ("osName", "visionOS"),
        ("osVersion", "26.5.23O471"),
    ],
};

const YT_IOS_PRODUCER_CLIENT: YtPlayerClient<'static> = YtPlayerClient {
    client_name: "IOS_PRODUCER",
    client_version: "0.147.945",
    client_id: "92",
    user_agent: "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
    extra: &[
        ("deviceMake", "Apple"),
        ("deviceModel", "iPhone16,2"),
        ("osName", "iPhone"),
        ("osVersion", "18.3.2.22D82"),
    ],
};

const YT_IOS_CLIENT: YtPlayerClient<'static> = YtPlayerClient {
    client_name: "IOS",
    client_version: "20.10.4",
    client_id: "5",
    user_agent: "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
    extra: &[
        ("deviceMake", "Apple"),
        ("deviceModel", "iPhone16,2"),
        ("osName", "iOS"),
        ("osVersion", "18.3.2.22D82"),
    ],
};

fn youtube_player_request(
    client: &reqwest::blocking::Client,
    spec: &YtPlayerClient<'_>,
    video_id: &str,
    visitor_data: Option<&str>,
    cookies: Option<&str>,
    authuser: usize,
    page_id: Option<&str>,
) -> Result<Value, SonoraError> {
    const YT_WEB_ORIGIN: &str = "https://www.youtube.com";
    let mut client_obj = json!({
        "hl": "en",
        "gl": "US",
        "clientName": spec.client_name,
        "clientVersion": spec.client_version,
        "userAgent": spec.user_agent,
        "utcOffsetMinutes": 0,
    });
    if let Some(v) = visitor_data.filter(|v| !v.is_empty()) {
        client_obj["visitorData"] = Value::String(v.to_string());
    }
    if let Some(target) = client_obj.as_object_mut() {
        for (k, v) in spec.extra {
            target.insert((*k).to_string(), Value::String((*v).to_string()));
        }
    }
    let mut payload = json!({
        "context": {
            "client": client_obj,
            "user": { "enableSafetyMode": false, "lockedSafetyMode": false },
            "request": { "useSsl": true, "internalExperimentFlags": [] },
        },
        "videoId": video_id,
        "contentCheckOk": true,
        "racyCheckOk": true,
    });
    if cookies.is_none() {
        payload["playbackContext"] = json!({
            "contentPlaybackContext": { "html5Preference": "HTML5_PREF_WANTS" }
        });
    }
    let mut req = client
        .post("https://www.youtube.com/youtubei/v1/player?prettyPrint=false&alt=json")
        .header("Accept", "*/*")
        .header("Accept-Language", "*")
        .header("Content-Type", "application/json")
        .header("Origin", YT_WEB_ORIGIN)
        .header("User-Agent", spec.user_agent)
        .header("X-Youtube-Client-Name", spec.client_id)
        .header("X-Youtube-Client-Version", spec.client_version)
        .json(&payload);
    if let Some(v) = visitor_data.filter(|v| !v.is_empty()) {
        req = req.header("X-Goog-Visitor-Id", v);
    }
    if let Some(ck) = cookies.filter(|c| !c.is_empty())
        && let Some(sapisid) = ck
            .split(';')
            .filter_map(|p| p.trim().split_once('='))
            .find_map(|(k, v)| {
                let k = k.trim();
                let v = v.trim();
                ((k == "SAPISID" || k == "__Secure-3PAPISID") && !v.is_empty()).then_some(v)
            })
    {
        let stamp = now_secs();
        let digest = Sha1::digest(format!("{stamp} {sapisid} {YT_WEB_ORIGIN}").as_bytes());
        let hex: String = digest.iter().map(|b| format!("{b:02x}")).collect();
        req = req
            .header("Cookie", ck)
            .header("Authorization", format!("SAPISIDHASH {stamp}_{hex}"))
            .header("X-Origin", YT_WEB_ORIGIN)
            .header("X-Goog-AuthUser", authuser.to_string());
        if let Some(page) = page_id.map(str::trim).filter(|s| !s.is_empty()) {
            req = req.header("X-Goog-PageId", page);
        }
    }
    let resp = req.send().map_err(|e| SonoraError::Network {
        reason: format!("YouTube player request failed: {e}"),
    })?;
    let status = resp.status();
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("YouTube player returned {status}"),
        });
    }
    resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("YouTube player JSON error: {e}"),
    })
}

fn youtube_quality_ceiling(quality: &str) -> Option<u64> {
    match quality.trim().to_ascii_lowercase().as_str() {
        "normal" => Some(160_000),
        "low" => Some(64_000),
        _ => None,
    }
}

fn select_youtube_direct_audio(
    player: &Value,
    user_agent: &str,
    ceiling_bps: Option<u64>,
) -> Result<StreamInfo, SonoraError> {
    let status = player
        .pointer("/playabilityStatus/status")
        .and_then(Value::as_str)
        .unwrap_or("UNKNOWN");
    if status != "OK" {
        let reason = player
            .pointer("/playabilityStatus/reason")
            .and_then(Value::as_str)
            .unwrap_or(status);
        return Err(SonoraError::Parse {
            reason: format!("YouTube track unavailable: {reason}"),
        });
    }
    let formats = player
        .pointer("/streamingData/adaptiveFormats")
        .and_then(Value::as_array)
        .or_else(|| {
            player
                .pointer("/streamingData/formats")
                .and_then(Value::as_array)
        })
        .ok_or_else(|| SonoraError::Parse {
            reason: "YouTube player response contains no formats".to_string(),
        })?;
    struct YtFormatCandidate {
        is_aac: bool,
        bitrate: u64,
        url: String,
        mime_type: Option<String>,
        loudness_db: Option<f32>,
    }

    let mut within_cap: Option<YtFormatCandidate> = None;
    let mut lowest_any: Option<YtFormatCandidate> = None;
    for fmt in formats {
        let Some(mime) = fmt.get("mimeType").and_then(Value::as_str) else {
            continue;
        };
        if !mime.starts_with("audio/") {
            continue;
        }
        let Some(url) = fmt.get("url").and_then(Value::as_str) else {
            continue;
        };
        if url.is_empty() {
            continue;
        }
        let is_aac = mime.contains("mp4a");
        let bitrate = fmt.get("bitrate").and_then(Value::as_u64).unwrap_or(0);
        let base_mime = mime.split(';').next().map(|s| s.trim().to_string());
        let fmt_loudness = json_f32(fmt.get("loudnessDb"));
        let fits = ceiling_bps.is_none_or(|cap| bitrate <= cap);
        if fits
            && within_cap.as_ref().is_none_or(|best| {
                (is_aac && !best.is_aac) || (is_aac == best.is_aac && bitrate > best.bitrate)
            })
        {
            within_cap = Some(YtFormatCandidate {
                is_aac,
                bitrate,
                url: url.to_string(),
                mime_type: base_mime.clone(),
                loudness_db: fmt_loudness,
            });
        }
        if lowest_any.as_ref().is_none_or(|low| {
            bitrate < low.bitrate || (bitrate == low.bitrate && is_aac && !low.is_aac)
        }) {
            lowest_any = Some(YtFormatCandidate {
                is_aac,
                bitrate,
                url: url.to_string(),
                mime_type: base_mime,
                loudness_db: fmt_loudness,
            });
        }
    }
    let YtFormatCandidate {
        url,
        mime_type,
        loudness_db: fmt_loudness,
        ..
    } = within_cap
        .or(lowest_any)
        .ok_or_else(|| SonoraError::Parse {
            reason: "YouTube returned no direct audio stream URL".to_string(),
        })?;
    let loudness_lufs = fmt_loudness
        .or_else(|| json_f32(player.pointer("/playerConfig/audioConfig/loudnessDb")))
        .map(|db| -14.0 + db);
    let mut headers = HashMap::new();
    headers.insert("User-Agent".to_string(), user_agent.to_string());
    headers.insert("Origin".to_string(), "https://www.youtube.com".to_string());
    headers.insert(
        "Referer".to_string(),
        "https://www.youtube.com/".to_string(),
    );
    Ok(StreamInfo {
        url,
        headers,
        mime_type,
        loudness_lufs,
        loudness_peak: None,
    })
}

fn youtube_url_serves(client: &reqwest::blocking::Client, info: &StreamInfo) -> bool {
    let mut req = client.get(&info.url).header("Range", "bytes=0-0");
    for (k, v) in &info.headers {
        req = req.header(k, v);
    }
    matches!(req.send(), Ok(resp) if resp.status().is_success())
}

fn youtube_guest_stream(
    client: &reqwest::blocking::Client,
    spec: &YtPlayerClient<'_>,
    video_id: &str,
    authuser: usize,
    page_id: Option<&str>,
    ceiling_bps: Option<u64>,
) -> Option<StreamInfo> {
    let mut body =
        youtube_player_request(client, spec, video_id, None, None, authuser, page_id).ok()?;
    if body
        .pointer("/playabilityStatus/status")
        .and_then(Value::as_str)
        == Some("LOGIN_REQUIRED")
        && let Some(visitor) = body
            .pointer("/responseContext/visitorData")
            .and_then(Value::as_str)
            .map(str::to_string)
        && let Ok(retried) = youtube_player_request(
            client,
            spec,
            video_id,
            Some(&visitor),
            None,
            authuser,
            page_id,
        )
    {
        body = retried;
    }
    let info = select_youtube_direct_audio(&body, spec.user_agent, ceiling_bps).ok()?;
    youtube_url_serves(client, &info).then_some(info)
}

fn youtube_stream(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    video_id: &str,
    stream_quality: &str,
) -> Result<StreamInfo, SonoraError> {
    let ceiling_bps = youtube_quality_ceiling(stream_quality);
    for guest in [&YT_VISIONOS_CLIENT, &YT_IOS_PRODUCER_CLIENT] {
        if let Some(info) =
            youtube_guest_stream(client, guest, video_id, authuser, page_id, ceiling_bps)
        {
            return Ok(info);
        }
    }

    if cookies.trim().is_empty() {
        return Err(SonoraError::Network {
            reason: "YouTube Music guest playback unavailable for this track".to_string(),
        });
    }
    let ios_body = youtube_player_request(
        client,
        &YT_IOS_CLIENT,
        video_id,
        None,
        Some(cookies),
        authuser,
        page_id,
    )?;
    select_youtube_direct_audio(&ios_body, YT_IOS_CLIENT.user_agent, ceiling_bps)
}

fn youtube_cpn_nonce() -> String {
    const ALPHABET: &[u8] = b"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_";
    let mut state = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_nanos() as u64)
        .unwrap_or(0x9e37_79b9_7f4a_7c15)
        ^ (std::process::id() as u64).rotate_left(17);
    if state == 0 {
        state = 0x517c_c1b7_2722_0a95;
    }
    let mut out = String::with_capacity(16);
    for _ in 0..16 {
        state ^= state << 13;
        state ^= state >> 7;
        state ^= state << 17;
        out.push(char::from(ALPHABET[(state as usize) & 63]));
    }
    out
}

fn youtube_playback_ping_url(response: &Value, cpn: &str) -> Option<String> {
    let base = response
        .pointer("/playbackTracking/videostatsPlaybackUrl/baseUrl")
        .and_then(Value::as_str)?;
    let mut url = reqwest::Url::parse(base).ok()?;
    url.set_host(Some("music.youtube.com")).ok()?;
    url.query_pairs_mut()
        .append_pair("ver", "2")
        .append_pair("c", "WEB_REMIX")
        .append_pair("cpn", cpn);
    Some(url.into())
}

pub(crate) fn report_youtube_play_impl(data_dir: &str, video_id: &str) {
    let vid = video_id.trim();
    if vid.is_empty() {
        return;
    }
    let Some(StoredSession::Youtube {
        cookies,
        authuser,
        page_id,
        guest: false,
        ..
    }) = load_session(data_dir, "youtube")
    else {
        return;
    };
    let Some(auth) = youtube_sapisid_hash_for_origin(&cookies, now_secs(), YT_ORIGIN) else {
        return;
    };
    let Ok(client) = http_client() else {
        return;
    };
    let cpn = youtube_cpn_nonce();
    let payload = json!({
        "videoId": vid,
        "cpn": cpn,
        "contentCheckOk": true,
        "racyCheckOk": true,
    });
    let Ok(response) = youtube_post(
        client,
        "https://music.youtube.com/youtubei/v1/player?prettyPrint=false&alt=json",
        &cookies,
        authuser,
        page_id.as_deref(),
        payload,
    ) else {
        return;
    };
    let Some(ping_url) = youtube_playback_ping_url(&response, &cpn) else {
        return;
    };
    let mut req = client
        .get(&ping_url)
        .header("Origin", YT_ORIGIN)
        .header("X-Origin", YT_ORIGIN)
        .header("Referer", format!("{YT_ORIGIN}/"))
        .header("User-Agent", YT_CHROME_UA)
        .header("X-Youtube-Client-Name", "67")
        .header("X-Youtube-Client-Version", YT_CLIENT_VERSION)
        .header("Cookie", cookies)
        .header("Authorization", auth)
        .header("X-Goog-AuthUser", authuser.to_string());
    if let Some(page) = page_id.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
        req = req.header("X-Goog-PageId", page);
    }
    let _ = req.send();
}

fn decode_tidal_manifest_url(
    mime: &str,
    encoded: &str,
) -> Result<(String, Option<String>), SonoraError> {
    let raw = STANDARD
        .decode(encoded.trim())
        .map_err(|e| SonoraError::Parse {
            reason: format!("TIDAL manifest base64 error: {e}"),
        })?;
    if mime == "application/vnd.tidal.bts" {
        let body: Value = serde_json::from_slice(&raw).map_err(|e| SonoraError::Parse {
            reason: format!("TIDAL BTS JSON error: {e}"),
        })?;
        let enc = body
            .get("encryptionType")
            .and_then(Value::as_str)
            .unwrap_or("");
        if !enc.is_empty() && enc != "NONE" {
            return Err(SonoraError::Parse {
                reason: format!("TIDAL track encrypted ({enc})"),
            });
        }
        let url = body
            .get("urls")
            .and_then(Value::as_array)
            .and_then(|arr| arr.first())
            .and_then(Value::as_str)
            .ok_or_else(|| SonoraError::Parse {
                reason: "TIDAL manifest returned no URL".to_string(),
            })?;
        let codecs = body
            .get("codecs")
            .and_then(Value::as_str)
            .unwrap_or_default();
        let mime_type = match codecs {
            "flac" => Some("audio/flac".to_string()),
            c if c.starts_with("mp4a") => Some("audio/mp4".to_string()),
            _ => None,
        };
        return Ok((url.to_string(), mime_type));
    }
    Err(SonoraError::Parse {
        reason: format!("unsupported TIDAL manifest type: {mime}"),
    })
}

fn tidal_quality_cascade(stream_quality: &str) -> &'static [&'static str] {
    match stream_quality.trim().to_ascii_lowercase().as_str() {
        "lossless" => &["LOSSLESS", "HIGH", "LOW"],
        "high" | "normal" => &["HIGH", "LOW"],
        "low" => &["LOW"],
        _ => &["HI_RES_LOSSLESS", "LOSSLESS", "HIGH", "LOW"],
    }
}

fn tidal_stream(
    client: &reqwest::blocking::Client,
    token: &str,
    country_code: &str,
    track_id: &str,
    stream_quality: &str,
) -> Result<StreamInfo, SonoraError> {
    let mut last_err = SonoraError::Parse {
        reason: "no TIDAL quality available".to_string(),
    };
    for &quality in tidal_quality_cascade(stream_quality) {
        let resp = client
            .get(format!(
                "{TIDAL_API}/tracks/{track_id}/playbackinfopostpaywall"
            ))
            .query(&[
                ("countryCode", country_code),
                ("audioquality", quality),
                ("playbackmode", "STREAM"),
                ("assetpresentation", "FULL"),
            ])
            .bearer_auth(token)
            .send()
            .map_err(|e| SonoraError::Network {
                reason: format!("TIDAL playback request failed: {e}"),
            })?;
        let status = resp.status();
        if status.as_u16() == 401 {
            return Err(SonoraError::AuthExpired {
                reason: "TIDAL token unauthorized".to_string(),
            });
        }
        if !status.is_success() {
            last_err = SonoraError::Network {
                reason: format!("TIDAL playback returned {status}"),
            };
            continue;
        }
        let body: Value = resp.json().map_err(|e| SonoraError::Parse {
            reason: format!("TIDAL playback JSON error: {e}"),
        })?;
        if body.get("assetPresentation").and_then(Value::as_str) == Some("PREVIEW") {
            last_err = SonoraError::Parse {
                reason: "TIDAL account only allows preview".to_string(),
            };
            continue;
        }
        let mime = body
            .get("manifestMimeType")
            .and_then(Value::as_str)
            .unwrap_or_default();
        let encoded = body
            .get("manifest")
            .and_then(Value::as_str)
            .ok_or_else(|| SonoraError::Parse {
                reason: "TIDAL sent no manifest".to_string(),
            })?;
        let (loudness_lufs, loudness_peak) = match json_f32(body.get("trackReplayGain"))
            .or_else(|| json_f32(body.get("albumReplayGain")))
        {
            Some(gain) => (
                Some(-18.0 - gain),
                json_f32(body.get("trackPeak"))
                    .or_else(|| json_f32(body.get("albumPeak")))
                    .filter(|p| *p > 0.0),
            ),
            None => (None, None),
        };
        match decode_tidal_manifest_url(mime, encoded) {
            Ok((url, mime_type)) => {
                return Ok(StreamInfo {
                    url,
                    headers: HashMap::new(),
                    mime_type,
                    loudness_lufs,
                    loudness_peak,
                });
            }
            Err(err) => last_err = err,
        }
    }
    Err(last_err)
}

fn normalize_transcode_codec(format: &str) -> Option<(&'static str, &'static str, &'static str)> {
    match format.trim().to_ascii_lowercase().as_str() {
        "mp3" => Some(("mp3", "mp3", "audio/mpeg")),
        "opus" => Some(("ogg", "opus", "audio/ogg")),
        "aac" => Some(("aac", "aac", "audio/aac")),
        _ => None,
    }
}

fn subsonic_stream(
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
    track_id: &str,
    transcode_format: &str,
    transcode_bitrate: u32,
) -> Result<StreamInfo, SonoraError> {
    let base = format!("{}/rest/stream.view", server.trim_end_matches('/'));
    let mut params: Vec<(&str, String)> = vec![
        ("id", track_id.to_string()),
        ("u", username.to_string()),
        ("t", token.to_string()),
        ("s", salt.to_string()),
        ("v", "1.16.1".to_string()),
        ("c", "sonora".to_string()),
        ("f", "json".to_string()),
    ];
    let codec = normalize_transcode_codec(transcode_format);
    if let Some((_, name, _)) = codec {
        params.push(("format", name.to_string()));
    }
    if transcode_bitrate > 0 {
        params.push(("maxBitRate", transcode_bitrate.to_string()));
    }
    let url = reqwest::Url::parse_with_params(&base, &params).map_err(|e| SonoraError::Parse {
        reason: format!("invalid Subsonic stream URL: {e}"),
    })?;
    Ok(StreamInfo {
        url: url.to_string(),
        headers: HashMap::new(),
        mime_type: codec.map(|(_, _, mime)| mime.to_string()),
        loudness_lufs: None,
        loudness_peak: None,
    })
}

fn jellyfin_stream(
    server: &str,
    user_id: &str,
    token: &str,
    device_id: &str,
    track_id: &str,
    transcode_format: &str,
    transcode_bitrate: u32,
) -> Result<StreamInfo, SonoraError> {
    let base_server = server.trim_end_matches('/');
    let codec = normalize_transcode_codec(transcode_format);
    let bits = (transcode_bitrate > 0).then_some(u64::from(transcode_bitrate) * 1000);
    let build_audio_url = |tail: &str| -> Result<reqwest::Url, SonoraError> {
        let mut u = reqwest::Url::parse(base_server).map_err(|e| SonoraError::Parse {
            reason: format!("invalid Jellyfin server URL: {e}"),
        })?;
        u.path_segments_mut()
            .map_err(|_| SonoraError::Parse {
                reason: "invalid Jellyfin base URL".to_string(),
            })?
            .pop_if_empty()
            .push("Audio")
            .push(track_id)
            .push(tail);
        Ok(u)
    };
    let (url, mime_type) = match (codec, bits) {
        (None, None) => {
            let mut u = build_audio_url("stream")?;
            u.set_query(Some("static=true"));
            (u, None)
        }
        (Some((ext, name, mime)), bits_opt) => {
            let mut u = build_audio_url(&format!("stream.{ext}"))?;
            {
                let mut pairs = u.query_pairs_mut();
                pairs.append_pair("audioCodec", name);
                if let Some(b) = bits_opt {
                    pairs.append_pair("audioBitRate", &b.to_string());
                }
            }
            (u, Some(mime.to_string()))
        }
        (None, Some(b)) => {
            let mut u = build_audio_url("universal")?;
            u.query_pairs_mut()
                .append_pair("userId", user_id)
                .append_pair("container", "flac,mp3,ogg,opus,m4a,mp4,aac,wav")
                .append_pair("maxStreamingBitrate", &b.to_string())
                .append_pair("transcodingContainer", "ogg")
                .append_pair("audioCodec", "opus")
                .append_pair("transcodingProtocol", "http");
            (u, None)
        }
    };
    let auth_header = format!("{}, Token=\"{token}\"", jellyfin_auth_header(device_id));
    let mut headers = HashMap::new();
    headers.insert("Authorization".to_string(), auth_header.clone());
    headers.insert("X-Emby-Authorization".to_string(), auth_header);
    Ok(StreamInfo {
        url: url.to_string(),
        headers,
        mime_type,
        loudness_lufs: None,
        loudness_peak: None,
    })
}

fn plex_stream(
    client: &reqwest::blocking::Client,
    data_dir: &str,
    account_token: &str,
    track_id: &str,
) -> Result<StreamInfo, SonoraError> {
    let (uri, srv_token, _) = plex_resolve_music_section(client, data_dir, account_token)?;
    let resp = client
        .get(format!("{uri}/library/metadata/{track_id}"))
        .header("Accept", "application/json")
        .header("X-Plex-Token", &srv_token)
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Plex metadata failed: {e}"),
        })?;
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(SonoraError::AuthExpired {
            reason: "Plex token unauthorized".to_string(),
        });
    }
    if !status.is_success() {
        return Err(SonoraError::Network {
            reason: format!("Plex metadata returned {status}"),
        });
    }
    let body: Value = resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("Plex metadata JSON error: {e}"),
    })?;
    let part_key = body
        .pointer("/MediaContainer/Metadata/0/Media/0/Part/0/key")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| SonoraError::Parse {
            reason: "Plex track has no playable file part".to_string(),
        })?;
    let url = if part_key.starts_with("http://") || part_key.starts_with("https://") {
        part_key.to_string()
    } else {
        format!("{}{part_key}", uri.trim_end_matches('/'))
    };
    let mut headers = HashMap::new();
    headers.insert("X-Plex-Token".to_string(), srv_token);
    let (loudness_lufs, loudness_peak) = body
        .pointer("/MediaContainer/Metadata/0/Media/0/Part/0/Stream")
        .and_then(Value::as_array)
        .and_then(|streams| {
            streams
                .iter()
                .find(|s| {
                    s.get("streamType").and_then(Value::as_u64) == Some(2)
                        || s.get("streamType").and_then(Value::as_str) == Some("2")
                })
                .or_else(|| streams.first())
        })
        .map_or((None, None), |stream| {
            if let Some(lufs) = json_f32(stream.get("loudness")) {
                let peak = json_f32(stream.get("peak")).filter(|p| *p > 0.0);
                (Some(lufs), peak)
            } else if let Some(gain) =
                json_f32(stream.get("gain")).or_else(|| json_f32(stream.get("albumGain")))
            {
                let peak = json_f32(stream.get("peak"))
                    .or_else(|| json_f32(stream.get("albumPeak")))
                    .filter(|p| *p > 0.0);
                (Some(-18.0 - gain), peak)
            } else {
                (None, None)
            }
        });
    Ok(StreamInfo {
        url,
        headers,
        mime_type: None,
        loudness_lufs,
        loudness_peak,
    })
}

fn yt_release_type_from_runs(runs: Option<&Value>) -> String {
    let text = extract_runs_text(runs).to_ascii_lowercase();
    if text.starts_with("single") || text.contains("• single") {
        "single".to_string()
    } else if text.starts_with("ep") || text.contains("• ep") {
        "ep".to_string()
    } else {
        "album".to_string()
    }
}

fn deezer_release_type(val: Option<&Value>) -> String {
    match val
        .and_then(Value::as_str)
        .map(str::to_ascii_lowercase)
        .as_deref()
    {
        Some("single") => "single".to_string(),
        Some("ep") => "ep".to_string(),
        Some("compile") | Some("compilation") => "compilation".to_string(),
        _ => "album".to_string(),
    }
}

fn subsonic_release_type(item: &Value) -> String {
    let mut tokens: Vec<String> = Vec::new();
    if let Some(arr) = item.get("releaseTypes").and_then(Value::as_array) {
        for v in arr {
            if let Some(s) = v.as_str() {
                for part in s.split([';', '/', ',', '\0']) {
                    let t = part.trim().to_ascii_lowercase();
                    if !t.is_empty() {
                        tokens.push(t);
                    }
                }
            }
        }
    }
    if tokens.iter().any(|t| t == "ep") {
        return "ep".to_string();
    }
    if tokens.iter().any(|t| t == "single") {
        return "single".to_string();
    }
    if tokens.iter().any(|t| t == "compilation")
        || item.get("isCompilation").and_then(Value::as_bool) == Some(true)
    {
        return "compilation".to_string();
    }
    "album".to_string()
}

pub(crate) fn fetch_provider_genres_impl(
    data_dir: &str,
    provider: &str,
) -> Result<Vec<RemoteGenre>, SonoraError> {
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_genres(client, &token, &cc)
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_genres(data_dir)
        }
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                guest,
                ..
            },
        ) => {
            let c = if guest { "" } else { cookies.as_str() };
            youtube_genres(client, c, authuser, page_id.as_deref())
        }
        _ => Ok(Vec::new()),
    }
}

pub(crate) fn fetch_provider_genre_detail_impl(
    data_dir: &str,
    provider: &str,
    genre_id: &str,
) -> Result<RemoteGenreDetail, SonoraError> {
    let gid = genre_id.trim();
    if gid.is_empty() {
        return Err(SonoraError::Parse {
            reason: "empty genre id".to_string(),
        });
    }
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        (
            "tidal",
            StoredSession::Tidal {
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            },
        ) => {
            let (token, _, cc) = tidal_valid_token(
                client,
                data_dir,
                access_token,
                refresh_token,
                expires_at,
                user_id,
                country_code,
                lane,
            )?;
            tidal_genre_detail(client, &token, &cc, gid)
        }
        ("soundcloud", StoredSession::SoundCloud { .. }) => {
            crate::soundcloud::soundcloud_genre_detail(data_dir, gid)
        }
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                guest,
                ..
            },
        ) => {
            let c = if guest { "" } else { cookies.as_str() };
            youtube_genre_detail(client, c, authuser, page_id.as_deref(), gid)
        }
        _ => Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        }),
    }
}

pub(crate) fn fetch_provider_home_impl(
    data_dir: &str,
    provider: &str,
) -> Result<Vec<RemoteGenreSection>, SonoraError> {
    let Some(session) = load_session(data_dir, provider) else {
        return Err(SonoraError::NotSignedIn {
            provider: provider.to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    match (provider, session) {
        (
            "youtube",
            StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                guest,
                ..
            },
        ) => {
            let c = if guest { "" } else { cookies.as_str() };
            youtube_home(client, c, authuser, page_id.as_deref())
        }
        _ => Ok(Vec::new()),
    }
}

fn youtube_genres(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
) -> Result<Vec<RemoteGenre>, SonoraError> {
    let body = youtube_post(
        client,
        YT_BROWSE_URL,
        cookies,
        authuser,
        page_id,
        json!({ "browseId": "FEmusic_moods_and_genres" }),
    )?;
    Ok(parse_yt_genres(&body))
}

fn youtube_genre_detail(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
    params: &str,
) -> Result<RemoteGenreDetail, SonoraError> {
    let body = youtube_post(
        client,
        YT_BROWSE_URL,
        cookies,
        authuser,
        page_id,
        json!({
            "browseId": "FEmusic_moods_and_genres_category",
            "params": params,
        }),
    )?;
    let name = extract_runs_text(body.pointer("/header/musicHeaderRenderer/title/runs"));
    let sections = parse_yt_shelves(&body, None);
    Ok(RemoteGenreDetail {
        id: params.to_string(),
        name,
        sections,
    })
}

fn youtube_home(
    client: &reqwest::blocking::Client,
    cookies: &str,
    authuser: usize,
    page_id: Option<&str>,
) -> Result<Vec<RemoteGenreSection>, SonoraError> {
    let mut body = youtube_post(
        client,
        YT_BROWSE_URL,
        cookies,
        authuser,
        page_id,
        json!({ "browseId": "FEmusic_home" }),
    )?;
    let mut sections = Vec::new();
    let mut seen_titles = std::collections::HashSet::new();
    let mut append_unique = |batch: Vec<RemoteGenreSection>| {
        for sec in batch {
            let key = sec.title.trim().to_lowercase();
            if !key.is_empty() && !seen_titles.insert(key) {
                continue;
            }
            sections.push(sec);
        }
    };
    append_unique(parse_yt_shelves(&body, Some("Music videos for you")));
    for _ in 0..2 {
        let Some(token) = youtube_next_continuation(&body) else {
            break;
        };
        match youtube_post(
            client,
            YT_BROWSE_URL,
            cookies,
            authuser,
            page_id,
            json!({ "continuation": token }),
        ) {
            Ok(next) => {
                append_unique(parse_yt_shelves(&next, Some("Music videos for you")));
                body = next;
            }
            Err(_) => break,
        }
    }
    Ok(sections)
}

fn youtube_next_continuation(root: &Value) -> Option<String> {
    let mut nodes = Vec::new();
    collect_objects_by_key(root, "nextContinuationData", &mut nodes);
    nodes.into_iter().find_map(|n| {
        n.get("continuation")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_string)
    })
}

fn parse_yt_genres(root: &Value) -> Vec<RemoteGenre> {
    let mut buttons = Vec::new();
    collect_objects_by_key(root, "musicNavigationButtonRenderer", &mut buttons);
    let mut out = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for btn in buttons {
        let Some(id) = btn
            .pointer("/clickCommand/browseEndpoint/params")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        else {
            continue;
        };
        let name = extract_runs_text(btn.pointer("/buttonText/runs"));
        if name.is_empty() || !seen.insert(id.to_string()) {
            continue;
        }
        out.push(RemoteGenre {
            id: id.to_string(),
            name,
            artwork_url: None,
            provider: "youtube".to_string(),
        });
    }
    out
}

fn parse_yt_two_row_artist(r: &Value) -> Option<RemoteArtist> {
    let page_type = r
        .pointer("/navigationEndpoint/browseEndpoint/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
        .and_then(Value::as_str);
    if page_type != Some("MUSIC_PAGE_TYPE_ARTIST") {
        return None;
    }
    let id = r
        .pointer("/navigationEndpoint/browseEndpoint/browseId")
        .and_then(Value::as_str)
        .map(str::trim)?;
    if !id.starts_with("UC") {
        return None;
    }
    let name = extract_runs_text(r.pointer("/title/runs"));
    if name.is_empty() {
        return None;
    }
    let subtitle = extract_runs_text(r.pointer("/subtitle/runs"));
    let artwork_url = youtube_last_thumbnail(
        r,
        "/thumbnailRenderer/musicThumbnailRenderer/thumbnail/thumbnails",
    );
    Some(RemoteArtist {
        id: id.to_string(),
        name,
        subtitle,
        artwork_url,
        provider: "youtube".to_string(),
    })
}

fn parse_yt_shelf_section(shelf: &Value) -> Option<RemoteGenreSection> {
    let title = extract_runs_text(
        shelf.pointer("/header/musicCarouselShelfBasicHeaderRenderer/title/runs"),
    );
    let contents = shelf.get("contents").and_then(Value::as_array)?;
    let mut tracks = Vec::new();
    let mut albums = Vec::new();
    let mut playlists = Vec::new();
    let mut artists = Vec::new();
    let mut seen_tracks = std::collections::HashSet::new();
    let mut seen_albums = std::collections::HashSet::new();
    let mut seen_playlists = std::collections::HashSet::new();
    let mut seen_artists = std::collections::HashSet::new();

    for node in contents {
        if let Some(r) = node.get("musicTwoRowItemRenderer") {
            let page_type = r
                .pointer("/navigationEndpoint/browseEndpoint/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
                .and_then(Value::as_str);
            if let Some(pl) = parse_yt_two_row_playlist(r) {
                if seen_playlists.insert(pl.id.clone()) {
                    playlists.push(pl);
                }
            } else if let Some(al) = parse_yt_two_row_album(r, None) {
                if seen_albums.insert(al.id.clone()) {
                    albums.push(al);
                }
            } else if let Some(ar) = parse_yt_two_row_artist(r) {
                if seen_artists.insert(ar.id.clone()) {
                    artists.push(ar);
                }
            } else if !matches!(
                page_type,
                Some(
                    "MUSIC_PAGE_TYPE_ALBUM" | "MUSIC_PAGE_TYPE_PLAYLIST" | "MUSIC_PAGE_TYPE_ARTIST"
                )
            ) && let Some(tr) = parse_yt_two_row_track(r)
                && seen_tracks.insert(tr.id.clone())
            {
                tracks.push(tr);
            }
        } else if let Some(r) = node.get("musicResponsiveListItemRenderer")
            && let Some(tr) = parse_yt_renderer(r)
            && seen_tracks.insert(tr.id.clone())
        {
            tracks.push(tr);
        }
    }

    if tracks.is_empty() && albums.is_empty() && playlists.is_empty() && artists.is_empty() {
        return None;
    }
    Some(RemoteGenreSection {
        title,
        tracks,
        albums,
        playlists,
        artists,
        genres: Vec::new(),
    })
}

fn parse_yt_shelves(root: &Value, skip_title: Option<&str>) -> Vec<RemoteGenreSection> {
    let mut raw = Vec::new();
    collect_objects_by_key(root, "musicCarouselShelfRenderer", &mut raw);
    raw.into_iter()
        .filter_map(parse_yt_shelf_section)
        .filter(|sec| skip_title.is_none_or(|skip| sec.title != skip))
        .collect()
}

fn tidal_genre_image_url(uuid: Option<&str>) -> Option<String> {
    let raw = uuid?.trim();
    if raw.is_empty() {
        return None;
    }
    Some(format!(
        "https://resources.tidal.com/images/{}/640x426.jpg",
        raw.replace('-', "/")
    ))
}

fn merge_tidal_genres(primary: Vec<RemoteGenre>, explore: Vec<RemoteGenre>) -> Vec<RemoteGenre> {
    let mut out = Vec::new();
    let mut seen_ids = std::collections::HashSet::new();
    let mut seen_names = std::collections::HashSet::new();
    let mut seen_paths = std::collections::HashSet::new();

    for g in primary {
        if seen_ids.insert(g.id.clone()) {
            seen_names.insert(g.name.to_ascii_lowercase());
            seen_paths.insert(g.id.to_ascii_lowercase());
            out.push(g);
        }
    }
    for g in explore {
        let folded_name = g.name.to_ascii_lowercase();
        let folded_path =
            g.id.to_ascii_lowercase()
                .trim_start_matches("pages/")
                .trim_start_matches("genre_")
                .to_string();
        if seen_names.contains(&folded_name) || seen_paths.contains(&folded_path) {
            continue;
        }
        if seen_ids.insert(g.id.clone()) {
            seen_names.insert(folded_name);
            seen_paths.insert(folded_path);
            out.push(g);
        }
    }
    out
}

fn tidal_genres(
    client: &reqwest::blocking::Client,
    token: &str,
    country_code: &str,
) -> Result<Vec<RemoteGenre>, SonoraError> {
    let (genres_res, explore_res) = std::thread::scope(|s| {
        let g_h =
            s.spawn(|| tidal_get_json(client, token, "/genres", &[("countryCode", country_code)]));
        let e_h = s.spawn(|| {
            tidal_get_json(
                client,
                token,
                "/pages/explore",
                &[("countryCode", country_code), ("deviceType", "BROWSER")],
            )
        });
        (
            g_h.join().unwrap_or_else(|_| {
                Err(SonoraError::Network {
                    reason: "tidal genres worker panicked".to_string(),
                })
            }),
            e_h.join().ok().and_then(Result::ok),
        )
    });

    let primary: Vec<RemoteGenre> = genres_res?
        .as_array()
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    let id = item.get("path").and_then(Value::as_str)?.trim().to_string();
                    let name = item.get("name").and_then(Value::as_str)?.trim().to_string();
                    if id.is_empty() || name.is_empty() {
                        return None;
                    }
                    let artwork_url =
                        tidal_genre_image_url(item.get("image").and_then(Value::as_str));
                    Some(RemoteGenre {
                        id,
                        name,
                        artwork_url,
                        provider: "tidal".to_string(),
                    })
                })
                .collect()
        })
        .unwrap_or_default();

    let mut explore = Vec::new();
    if let Some(body) = explore_res
        && let Some(rows) = body.get("rows").and_then(Value::as_array)
    {
        for row in rows {
            let Some(modules) = row.get("modules").and_then(Value::as_array) else {
                continue;
            };
            for module in modules {
                let Some(items) = module.pointer("/pagedList/items").and_then(Value::as_array)
                else {
                    continue;
                };
                for item in items {
                    let Some(api_path) = item
                        .get("apiPath")
                        .and_then(Value::as_str)
                        .map(|s| s.trim().trim_start_matches('/'))
                        .filter(|s| s.starts_with("pages/"))
                    else {
                        continue;
                    };
                    let Some(title) = item
                        .get("title")
                        .and_then(Value::as_str)
                        .map(str::trim)
                        .filter(|s| !s.is_empty())
                    else {
                        continue;
                    };
                    explore.push(RemoteGenre {
                        id: api_path.to_string(),
                        name: title.to_string(),
                        artwork_url: None,
                        provider: "tidal".to_string(),
                    });
                }
            }
        }
    }

    Ok(merge_tidal_genres(primary, explore))
}

fn tidal_genre_detail(
    client: &reqwest::blocking::Client,
    token: &str,
    country_code: &str,
    genre_id: &str,
) -> Result<RemoteGenreDetail, SonoraError> {
    if genre_id.starts_with("pages/") {
        if genre_id.split('/').any(|seg| seg == "..") {
            return Err(SonoraError::Parse {
                reason: "invalid TIDAL page path".to_string(),
            });
        }
        let body = tidal_get_json(
            client,
            token,
            &format!("/{genre_id}"),
            &[("countryCode", country_code), ("deviceType", "BROWSER")],
        )?;
        let page_title = body
            .get("title")
            .and_then(Value::as_str)
            .unwrap_or("Explore")
            .to_string();
        let mut sections = Vec::new();
        if let Some(rows) = body.get("rows").and_then(Value::as_array) {
            for row in rows {
                let Some(modules) = row.get("modules").and_then(Value::as_array) else {
                    continue;
                };
                for module in modules {
                    let mtype = module.get("type").and_then(Value::as_str).unwrap_or("");
                    let title = module
                        .get("title")
                        .and_then(Value::as_str)
                        .map(str::trim)
                        .filter(|s| !s.is_empty())
                        .unwrap_or(&page_title)
                        .to_string();
                    let items_val = module.pointer("/pagedList/items");
                    let Some(items) = items_val.and_then(Value::as_array) else {
                        continue;
                    };
                    let mut genres = Vec::new();
                    for item in items {
                        if let Some(api_path) = item
                            .get("apiPath")
                            .and_then(Value::as_str)
                            .map(|s| s.trim().trim_start_matches('/'))
                            .filter(|s| s.starts_with("pages/"))
                            && let Some(gtitle) = item
                                .get("title")
                                .and_then(Value::as_str)
                                .map(str::trim)
                                .filter(|s| !s.is_empty())
                        {
                            genres.push(RemoteGenre {
                                id: api_path.to_string(),
                                name: gtitle.to_string(),
                                artwork_url: None,
                                provider: "tidal".to_string(),
                            });
                        }
                    }
                    if !genres.is_empty() {
                        sections.push(RemoteGenreSection {
                            title,
                            tracks: Vec::new(),
                            albums: Vec::new(),
                            playlists: Vec::new(),
                            artists: Vec::new(),
                            genres,
                        });
                        continue;
                    }
                    let mut sec = RemoteGenreSection {
                        title,
                        tracks: Vec::new(),
                        albums: Vec::new(),
                        playlists: Vec::new(),
                        artists: Vec::new(),
                        genres: Vec::new(),
                    };
                    match mtype {
                        "TRACK_LIST" => sec.tracks = parse_tidal_tracks(items_val, false),
                        "ALBUM_LIST" => sec.albums = parse_tidal_albums(items_val),
                        "PLAYLIST_LIST" => sec.playlists = parse_tidal_playlists(items_val, false),
                        "ARTIST_LIST" => sec.artists = parse_tidal_artists(items_val),
                        _ => {}
                    }
                    if !sec.tracks.is_empty()
                        || !sec.albums.is_empty()
                        || !sec.playlists.is_empty()
                        || !sec.artists.is_empty()
                    {
                        sections.push(sec);
                    }
                }
            }
        }
        return Ok(RemoteGenreDetail {
            id: genre_id.to_string(),
            name: page_title,
            sections,
        });
    }

    let (meta_res, pl_res, alb_res, tr_res) = std::thread::scope(|s| {
        let m_h = s.spawn(|| {
            tidal_get_json(
                client,
                token,
                &format!("/genres/{genre_id}"),
                &[("countryCode", country_code)],
            )
            .ok()
        });
        let p_h = s.spawn(|| {
            tidal_get_json(
                client,
                token,
                &format!("/genres/{genre_id}/playlists"),
                &[("countryCode", country_code), ("limit", "50")],
            )
            .ok()
        });
        let a_h = s.spawn(|| {
            tidal_get_json(
                client,
                token,
                &format!("/genres/{genre_id}/albums"),
                &[("countryCode", country_code), ("limit", "50")],
            )
            .ok()
        });
        let t_h = s.spawn(|| {
            tidal_get_json(
                client,
                token,
                &format!("/genres/{genre_id}/tracks"),
                &[("countryCode", country_code), ("limit", "50")],
            )
            .ok()
        });
        (
            m_h.join().ok().flatten(),
            p_h.join().ok().flatten(),
            a_h.join().ok().flatten(),
            t_h.join().ok().flatten(),
        )
    });

    let name = meta_res
        .as_ref()
        .and_then(|b| b.get("name"))
        .and_then(Value::as_str)
        .unwrap_or(genre_id)
        .to_string();
    let mut sections = Vec::new();
    if let Some(body) = pl_res {
        let playlists = parse_tidal_playlists(body.get("items"), false);
        if !playlists.is_empty() {
            sections.push(RemoteGenreSection {
                title: "Playlists".to_string(),
                tracks: Vec::new(),
                albums: Vec::new(),
                playlists,
                artists: Vec::new(),
                genres: Vec::new(),
            });
        }
    }
    if let Some(body) = alb_res {
        let mut seen = std::collections::HashSet::new();
        let albums: Vec<RemoteAlbum> = parse_tidal_albums(body.get("items"))
            .into_iter()
            .filter(|a| seen.insert(a.id.clone()))
            .collect();
        if !albums.is_empty() {
            sections.push(RemoteGenreSection {
                title: "Albums".to_string(),
                tracks: Vec::new(),
                albums,
                playlists: Vec::new(),
                artists: Vec::new(),
                genres: Vec::new(),
            });
        }
    }
    if let Some(body) = tr_res {
        let tracks = parse_tidal_tracks(body.get("items"), false);
        if !tracks.is_empty() {
            sections.push(RemoteGenreSection {
                title: "Tracks".to_string(),
                tracks,
                albums: Vec::new(),
                playlists: Vec::new(),
                artists: Vec::new(),
                genres: Vec::new(),
            });
        }
    }

    Ok(RemoteGenreDetail {
        id: genre_id.to_string(),
        name,
        sections,
    })
}

fn parse_navidrome_version(raw: &str) -> Option<(u32, u32)> {
    let mut parts = raw.trim().split('.');
    let major = parts.next()?.parse::<u32>().ok()?;
    let minor_str: String = parts
        .next()?
        .chars()
        .take_while(|c| c.is_ascii_digit())
        .collect();
    let minor = minor_str.parse::<u32>().ok()?;
    Some((major, minor))
}

fn navidrome_ping_version(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    token: &str,
    salt: &str,
) -> Option<(u32, u32)> {
    let body = subsonic_get_json(client, server, "ping.view", username, token, salt, &[]).ok()?;
    let resp = body.get("subsonic-response")?;
    let server_type = resp.get("type").and_then(Value::as_str).unwrap_or("");
    if !server_type.eq_ignore_ascii_case("navidrome") {
        return None;
    }
    let ver = resp.get("serverVersion").and_then(Value::as_str)?;
    parse_navidrome_version(ver)
}

pub(crate) fn fetch_subsonic_music_folders_impl(
    data_dir: &str,
) -> Result<Vec<SubsonicMusicFolder>, SonoraError> {
    let Some(StoredSession::Subsonic {
        server,
        username,
        token,
        salt,
        ..
    }) = load_session(data_dir, "subsonic")
    else {
        return Err(SonoraError::NotSignedIn {
            provider: "subsonic".to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    let supports_multi = navidrome_ping_version(client, &server, &username, &token, &salt)
        .is_some_and(|v| v >= (0, 58));
    let body = subsonic_get_json(
        client,
        &server,
        "getMusicFolders.view",
        &username,
        &token,
        &salt,
        &[],
    )?;
    check_subsonic_response(&body)?;
    let mut out: Vec<SubsonicMusicFolder> = body
        .pointer("/subsonic-response/musicFolders/musicFolder")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    let id = json_id(item.get("id")?)?;
                    let name = item
                        .get("name")
                        .and_then(Value::as_str)
                        .map(str::trim)
                        .filter(|s| !s.is_empty())
                        .unwrap_or(&id)
                        .to_string();
                    Some(SubsonicMusicFolder {
                        id,
                        name,
                        supports_multi,
                    })
                })
                .collect()
        })
        .unwrap_or_default();
    out.sort_by_key(|a| a.name.to_lowercase());
    Ok(out)
}

pub(crate) fn fetch_radio_stations_impl(
    data_dir: &str,
    provider: &str,
) -> Result<Vec<RadioStationRecord>, SonoraError> {
    if provider != "subsonic" {
        return Ok(Vec::new());
    }
    let Some(StoredSession::Subsonic {
        server,
        username,
        token,
        salt,
        ..
    }) = load_session(data_dir, "subsonic")
    else {
        return Ok(Vec::new());
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    let body = subsonic_get_json(
        client,
        &server,
        "getInternetRadioStations.view",
        &username,
        &token,
        &salt,
        &[],
    )?;
    check_subsonic_response(&body)?;
    let stations = body
        .pointer("/subsonic-response/internetRadioStations/internetRadioStation")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    let id = json_id(item.get("id")?)?;
                    let name = item.get("name").and_then(Value::as_str)?.trim().to_string();
                    let stream_url = item
                        .get("streamUrl")
                        .and_then(Value::as_str)?
                        .trim()
                        .to_string();
                    if name.is_empty() || stream_url.is_empty() {
                        return None;
                    }
                    let homepage_url = item
                        .get("homePageUrl")
                        .and_then(Value::as_str)
                        .map(str::trim)
                        .filter(|s| !s.is_empty())
                        .map(str::to_string);
                    Some(RadioStationRecord {
                        id,
                        name,
                        stream_url,
                        homepage_url,
                        provider: "subsonic".to_string(),
                    })
                })
                .collect()
        })
        .unwrap_or_default();
    Ok(stations)
}

pub(crate) fn create_radio_station_impl(
    data_dir: &str,
    provider: &str,
    name: &str,
    stream_url: &str,
    homepage_url: Option<&str>,
) -> Result<(), SonoraError> {
    if provider != "subsonic" {
        return Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        });
    }
    let Some(StoredSession::Subsonic {
        server,
        username,
        token,
        salt,
        ..
    }) = load_session(data_dir, "subsonic")
    else {
        return Err(SonoraError::NotSignedIn {
            provider: "subsonic".to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    let mut extra: Vec<(&str, &str)> =
        vec![("name", name.trim()), ("streamUrl", stream_url.trim())];
    if let Some(hp) = homepage_url.map(str::trim).filter(|s| !s.is_empty()) {
        extra.push(("homepageUrl", hp));
    }
    let body = subsonic_get_json(
        client,
        &server,
        "createInternetRadioStation.view",
        &username,
        &token,
        &salt,
        &extra,
    )?;
    check_subsonic_response(&body)
}

pub(crate) fn update_radio_station_impl(
    data_dir: &str,
    provider: &str,
    id: &str,
    name: &str,
    stream_url: &str,
    homepage_url: Option<&str>,
) -> Result<(), SonoraError> {
    if provider != "subsonic" {
        return Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        });
    }
    let Some(StoredSession::Subsonic {
        server,
        username,
        token,
        salt,
        ..
    }) = load_session(data_dir, "subsonic")
    else {
        return Err(SonoraError::NotSignedIn {
            provider: "subsonic".to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    let mut extra: Vec<(&str, &str)> = vec![
        ("id", id.trim()),
        ("name", name.trim()),
        ("streamUrl", stream_url.trim()),
    ];
    if let Some(hp) = homepage_url.map(str::trim).filter(|s| !s.is_empty()) {
        extra.push(("homepageUrl", hp));
    }
    let body = subsonic_get_json(
        client,
        &server,
        "updateInternetRadioStation.view",
        &username,
        &token,
        &salt,
        &extra,
    )?;
    check_subsonic_response(&body)
}

pub(crate) fn delete_radio_station_impl(
    data_dir: &str,
    provider: &str,
    id: &str,
) -> Result<(), SonoraError> {
    if provider != "subsonic" {
        return Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        });
    }
    let Some(StoredSession::Subsonic {
        server,
        username,
        token,
        salt,
        ..
    }) = load_session(data_dir, "subsonic")
    else {
        return Err(SonoraError::NotSignedIn {
            provider: "subsonic".to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    let body = subsonic_get_json(
        client,
        &server,
        "deleteInternetRadioStation.view",
        &username,
        &token,
        &salt,
        &[("id", id.trim())],
    )?;
    check_subsonic_response(&body)
}

static NAVIDROME_JWT_CACHE: OnceLock<Mutex<HashMap<String, String>>> = OnceLock::new();

fn navidrome_jwt(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    password: &str,
    force_fresh: bool,
) -> Result<String, SonoraError> {
    let key = format!("{server}|{username}");
    let cache = NAVIDROME_JWT_CACHE.get_or_init(|| Mutex::new(HashMap::new()));
    if !force_fresh
        && let Some(tok) = cache
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner)
            .get(&key)
            .cloned()
    {
        return Ok(tok);
    }
    let resp = client
        .post(format!("{server}/auth/login"))
        .json(&json!({ "username": username, "password": password }))
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("Navidrome login failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(SonoraError::AuthExpired {
            reason: format!("Navidrome login rejected ({})", resp.status()),
        });
    }
    let body: Value = resp.json().map_err(|e| SonoraError::Parse {
        reason: e.to_string(),
    })?;
    let token = body
        .get("token")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| SonoraError::Parse {
            reason: "missing Navidrome JWT token".to_string(),
        })?
        .to_string();
    cache
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner)
        .insert(key, token.clone());
    Ok(token)
}

fn navidrome_request(
    client: &reqwest::blocking::Client,
    server: &str,
    username: &str,
    password: &str,
    method: reqwest::Method,
    path: &str,
    body_json: Option<&Value>,
) -> Result<Value, SonoraError> {
    let mut retried = false;
    loop {
        let jwt = navidrome_jwt(client, server, username, password, retried)?;
        let mut req = client
            .request(method.clone(), format!("{server}{path}"))
            .header("X-ND-Authorization", format!("Bearer {jwt}"));
        if let Some(payload) = body_json {
            req = req.json(payload);
        }
        let resp = req.send().map_err(|e| SonoraError::Network {
            reason: e.to_string(),
        })?;
        if resp.status().as_u16() == 401 && !retried {
            retried = true;
            continue;
        }
        if !resp.status().is_success() {
            return Err(SonoraError::Network {
                reason: format!("Navidrome API error ({})", resp.status()),
            });
        }
        let text = resp.text().map_err(|e| SonoraError::Parse {
            reason: e.to_string(),
        })?;
        if text.trim().is_empty() {
            return Ok(Value::Null);
        }
        return serde_json::from_str(&text).map_err(|e| SonoraError::Parse {
            reason: e.to_string(),
        });
    }
}

fn parse_navidrome_smart_playlist(item: &Value, username: &str) -> Option<ServerSmartPlaylist> {
    let rules = item.get("rules")?;
    if rules.is_null() {
        return None;
    }
    let id = json_id(item.get("id")?)?;
    let name = item.get("name").and_then(Value::as_str)?.trim().to_string();
    if name.is_empty() {
        return None;
    }
    let comment = item
        .get("comment")
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    let public = item.get("public").and_then(Value::as_bool).unwrap_or(false);
    let song_count = item
        .get("songCount")
        .and_then(Value::as_u64)
        .and_then(|c| u32::try_from(c).ok())
        .unwrap_or(0);
    let synced = item.get("sync").and_then(Value::as_bool).unwrap_or(false)
        && item
            .get("path")
            .and_then(Value::as_str)
            .is_some_and(|p| !p.trim().is_empty());
    let owned = item
        .get("ownerName")
        .and_then(Value::as_str)
        .is_none_or(|owner| owner.eq_ignore_ascii_case(username));
    let rules_json = serde_json::to_string(rules).ok()?;
    Some(ServerSmartPlaylist {
        id,
        name,
        comment,
        public,
        song_count,
        rules_json,
        synced,
        owned,
    })
}

pub(crate) fn fetch_server_smart_playlists_impl(
    data_dir: &str,
    provider: &str,
) -> Result<Vec<ServerSmartPlaylist>, SonoraError> {
    if provider != "subsonic" {
        return Ok(Vec::new());
    }
    let Some(StoredSession::Subsonic {
        server,
        username,
        token,
        salt,
        password,
        ..
    }) = load_session(data_dir, "subsonic")
    else {
        return Ok(Vec::new());
    };
    let Some(password) = password.filter(|p| !p.is_empty()) else {
        return Ok(Vec::new());
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    let Some(ver) = navidrome_ping_version(client, &server, &username, &token, &salt) else {
        return Ok(Vec::new());
    };
    if ver < (0, 64) {
        return Ok(Vec::new());
    }
    let body = navidrome_request(
        client,
        &server,
        &username,
        &password,
        reqwest::Method::GET,
        "/api/playlist?_start=0&_end=200",
        None,
    )?;
    let items = body.as_array().cloned().unwrap_or_default();
    Ok(items
        .iter()
        .filter_map(|item| parse_navidrome_smart_playlist(item, &username))
        .collect())
}

pub(crate) fn save_server_smart_playlist_impl(
    data_dir: &str,
    provider: &str,
    id: Option<&str>,
    name: &str,
    comment: &str,
    public: bool,
    rules_json: &str,
) -> Result<ServerSmartPlaylist, SonoraError> {
    if provider != "subsonic" {
        return Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        });
    }
    let Some(StoredSession::Subsonic {
        server,
        username,
        token,
        salt,
        password,
        ..
    }) = load_session(data_dir, "subsonic")
    else {
        return Err(SonoraError::NotSignedIn {
            provider: "subsonic".to_string(),
        });
    };
    let Some(password) = password.filter(|p| !p.is_empty()) else {
        return Err(SonoraError::AuthExpired {
            reason: "re-sign into Navidrome to manage server smart playlists".to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    let Some(ver) = navidrome_ping_version(client, &server, &username, &token, &salt) else {
        return Err(SonoraError::UnsupportedProvider {
            provider: "server smart playlists require Navidrome 0.64+".to_string(),
        });
    };
    if ver < (0, 64) {
        return Err(SonoraError::UnsupportedProvider {
            provider: "server smart playlists require Navidrome 0.64+".to_string(),
        });
    }
    let rules_val: Value = serde_json::from_str(rules_json).map_err(|e| SonoraError::Parse {
        reason: e.to_string(),
    })?;
    let payload = json!({
        "name": name.trim(),
        "comment": comment.trim(),
        "public": public,
        "rules": rules_val,
    });
    let resp = if let Some(existing_id) = id.map(str::trim).filter(|s| !s.is_empty()) {
        navidrome_request(
            client,
            &server,
            &username,
            &password,
            reqwest::Method::PUT,
            &format!("/api/playlist/{existing_id}"),
            Some(&payload),
        )?
    } else {
        navidrome_request(
            client,
            &server,
            &username,
            &password,
            reqwest::Method::POST,
            "/api/playlist",
            Some(&payload),
        )?
    };
    parse_navidrome_smart_playlist(&resp, &username).ok_or_else(|| SonoraError::Parse {
        reason: "unexpected Navidrome smart playlist response".to_string(),
    })
}

pub(crate) fn delete_server_smart_playlist_impl(
    data_dir: &str,
    provider: &str,
    id: &str,
) -> Result<(), SonoraError> {
    if provider != "subsonic" {
        return Err(SonoraError::UnsupportedProvider {
            provider: provider.to_string(),
        });
    }
    let Some(StoredSession::Subsonic {
        server,
        username,
        password,
        ..
    }) = load_session(data_dir, "subsonic")
    else {
        return Err(SonoraError::NotSignedIn {
            provider: "subsonic".to_string(),
        });
    };
    let Some(password) = password.filter(|p| !p.is_empty()) else {
        return Err(SonoraError::AuthExpired {
            reason: "re-sign into Navidrome to delete server smart playlists".to_string(),
        });
    };
    let client = http_client().map_err(|reason| SonoraError::Network { reason })?;
    navidrome_request(
        client,
        &server,
        &username,
        &password,
        reqwest::Method::DELETE,
        &format!("/api/playlist/{}", id.trim()),
        None,
    )?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn finds_youtube_set_video_id_from_item_data_and_menu() {
        let direct = json!({
            "contents": [{
                "musicResponsiveListItemRenderer": {
                    "playlistItemData": {
                        "videoId": "vid1",
                        "playlistSetVideoId": "set1"
                    }
                }
            }]
        });
        assert_eq!(
            find_youtube_set_video_id(&direct, "vid1").as_deref(),
            Some("set1")
        );
        assert_eq!(find_youtube_set_video_id(&direct, "other"), None);

        let fallback = json!({
            "contents": [{
                "musicResponsiveListItemRenderer": {
                    "playlistItemData": { "videoId": "vid2" },
                    "menu": {
                        "menuRenderer": {
                            "items": [{
                                "menuServiceItemRenderer": {
                                    "serviceEndpoint": {
                                        "playlistEditEndpoint": {
                                            "actions": [{
                                                "action": "ACTION_REMOVE_VIDEO",
                                                "removedVideoId": "vid2",
                                                "setVideoId": "set2"
                                            }]
                                        }
                                    }
                                }
                            }]
                        }
                    }
                }
            }]
        });
        assert_eq!(
            find_youtube_set_video_id(&fallback, "vid2").as_deref(),
            Some("set2")
        );
    }

    #[test]
    fn matches_playlist_removal_ids_for_self_hosted_providers() {
        let subsonic = json!([
            { "id": "a" },
            { "id": 42 },
            { "id": "42" }
        ]);
        assert_eq!(
            subsonic_matching_song_indices(Some(&subsonic), "42"),
            vec![1, 2]
        );
        assert!(subsonic_matching_song_indices(Some(&subsonic), "missing").is_empty());

        let jellyfin = json!([
            { "Id": "t1", "PlaylistItemId": "entry-1" },
            { "Id": "t2" },
            { "Id": "t1", "PlaylistItemId": "entry-2" }
        ]);
        assert_eq!(
            jellyfin_matching_entry_ids(Some(&jellyfin), "t1"),
            vec!["entry-1", "entry-2"]
        );
        assert_eq!(
            jellyfin_matching_entry_ids(Some(&jellyfin), "t2"),
            vec!["t2"]
        );

        let plex = json!({
            "MediaContainer": {
                "Metadata": [
                    { "ratingKey": 100, "playlistItemID": 7 },
                    { "ratingKey": "200", "playlistItemID": "8" }
                ]
            }
        });
        assert_eq!(plex_matching_playlist_item_ids(&plex, "100"), vec!["7"]);
        assert_eq!(plex_matching_playlist_item_ids(&plex, "200"), vec!["8"]);
        assert!(plex_matching_playlist_item_ids(&plex, "999").is_empty());
    }

    #[test]
    fn youtube_sapisidhash_is_deterministic() {
        let header = youtube_sapisid_hash("PREF=1; SAPISID=abc/def; SID=2", 1_700_000_000).unwrap();
        assert!(header.starts_with("SAPISIDHASH 1700000000_"));
        assert_eq!(header.len(), "SAPISIDHASH 1700000000_".len() + 40);
        assert!(youtube_sapisid_hash("PREF=1", 1_700_000_000).is_none());
    }

    #[test]
    fn parses_youtube_innertube_renderer() {
        let sample = json!({
            "contents": [{
                "musicResponsiveListItemRenderer": {
                    "playlistItemData": { "videoId": "dQw4w9WgXcQ" },
                    "thumbnail": {
                        "musicThumbnailRenderer": {
                            "thumbnail": {
                                "thumbnails": [{ "url": "https://lh3.googleusercontent.com/art" }]
                            }
                        }
                    },
                    "flexColumns": [
                        {
                            "musicResponsiveListItemFlexColumnRenderer": {
                                "text": { "runs": [{ "text": "Never Gonna Give You Up" }] }
                            }
                        },
                        {
                            "musicResponsiveListItemFlexColumnRenderer": {
                                "text": {
                                    "runs": [
                                        { "text": "Song" },
                                        { "text": " • " },
                                        { "text": "Rick Astley" },
                                        { "text": " • " },
                                        { "text": "Whenever You Need Somebody" },
                                        { "text": " • " },
                                        { "text": "3:33" }
                                    ]
                                }
                            }
                        }
                    ]
                }
            }]
        });
        let tracks = parse_youtube_tracks(&sample);
        assert_eq!(tracks.len(), 1);
        assert_eq!(tracks[0].id, "dQw4w9WgXcQ");
        assert_eq!(tracks[0].title, "Never Gonna Give You Up");
        assert_eq!(tracks[0].artist, "Rick Astley");
        assert_eq!(tracks[0].album, "Whenever You Need Somebody");
        assert_eq!(tracks[0].duration_ms, 213_000);
        assert_eq!(
            tracks[0].artwork_url.as_deref(),
            Some("https://lh3.googleusercontent.com/art")
        );
        assert_eq!(
            youtube_resized_cover(
                "https://lh3.googleusercontent.com/abc=w120-h120-l90-rj",
                1200,
            ),
            "https://lh3.googleusercontent.com/abc=w1200-h1200-l90-rj",
        );
    }

    #[test]
    fn parses_spotify_and_deezer_payloads() {
        let sp = json!({
            "tracks": {
                "items": [{
                    "id": "sp1",
                    "name": "Track A",
                    "duration_ms": 185000,
                    "artists": [{ "name": "Artist 1" }, { "name": "Artist 2" }],
                    "album": { "name": "Album X", "images": [{ "url": "https://img/sp" }] }
                }]
            }
        });
        let sp_tracks = parse_spotify_items(&sp, false);
        assert_eq!(sp_tracks.len(), 1);
        assert_eq!(sp_tracks[0].artist, "Artist 1, Artist 2");
        assert_eq!(sp_tracks[0].duration_ms, 185_000);

        let dz = json!({
            "data": [{
                "id": 99,
                "title": "Track B",
                "duration": 200,
                "artist": { "name": "Daft Punk" },
                "album": { "title": "Discovery", "cover_medium": "https://img/dz" }
            }]
        });
        let dz_tracks = parse_deezer_public_tracks(&dz);
        assert_eq!(dz_tracks.len(), 1);
        assert_eq!(dz_tracks[0].id, "99");
        assert_eq!(dz_tracks[0].duration_ms, 200_000);

        let dz_gw = json!({
            "results": {
                "data": [
                    {
                        "SNG_ID": "101",
                        "SNG_TITLE": "Collab",
                        "DURATION": "180",
                        "ART_NAME": "Primary",
                        "ARTISTS": [
                            { "ART_ID": "1", "ART_NAME": "Artist A" },
                            { "ART_ID": "2", "ART_NAME": "Artist B" }
                        ],
                        "ALB_TITLE": "Split"
                    },
                    {
                        "SNG_ID": "102",
                        "SNG_TITLE": "Contrib",
                        "DURATION": 210,
                        "ART_NAME": "Fallback",
                        "SNG_CONTRIBUTORS": {
                            "main_artist": ["First", "Second"]
                        },
                        "ALB_TITLE": "LP"
                    }
                ]
            }
        });
        let gw_tracks = parse_deezer_gw_tracks(&dz_gw);
        assert_eq!(gw_tracks.len(), 2);
        assert_eq!(gw_tracks[0].artist, "Artist A, Artist B");
        assert_eq!(gw_tracks[1].artist, "First, Second");

        let dz_pub_multi = json!({
            "data": [{
                "id": 103,
                "title": "Feat Track",
                "duration": 150,
                "artist": { "name": "Solo" },
                "contributors": [
                    { "id": 1, "name": "Main" },
                    { "id": 2, "name": "Guest" }
                ],
                "album": { "title": "Single" }
            }]
        });
        let pub_multi = parse_deezer_public_tracks(&dz_pub_multi);
        assert_eq!(pub_multi[0].artist, "Main, Guest");

        let dz_appears = json!({
            "results": {
                "data": [
                    {
                        "ALB_ID": "201",
                        "ALB_TITLE": "Shared EP",
                        "ARTISTS": [{ "ART_NAME": "Host" }, { "ART_NAME": "Guest" }],
                        "PHYSICAL_RELEASE_DATE": "2024-05-01",
                        "ALB_PICTURE": "abcd1234"
                    },
                    {
                        "ALB_ID": "202",
                        "ALB_TITLE": "Shared EP",
                        "ARTISTS": [{ "ART_NAME": "Host" }, { "ART_NAME": "Guest" }],
                        "PHYSICAL_RELEASE_DATE": "2024-05-01"
                    }
                ]
            }
        });
        let appears = parse_deezer_gw_appears_on(&dz_appears);
        assert_eq!(appears.len(), 1);
        assert_eq!(appears[0].id, "201");
        assert_eq!(appears[0].artist, "Host, Guest");
        assert_eq!(appears[0].year, Some(2024));
    }

    #[test]
    fn returns_not_signed_in_without_session() {
        let dir = std::env::temp_dir().join("sonora_ffi_provider_missing_session_test");
        let dir_str = dir.to_string_lossy().to_string();
        let err = fetch_provider_library_impl(&dir_str, "youtube").unwrap_err();
        assert!(matches!(err, SonoraError::NotSignedIn { .. }));
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn resolves_youtube_and_tidal_and_subsonic_streams() {
        let player = json!({
            "playabilityStatus": { "status": "OK" },
            "streamingData": {
                "adaptiveFormats": [
                    {
                        "mimeType": "audio/webm; codecs=\"opus\"",
                        "bitrate": 160000,
                        "url": "https://cdn.example/opus"
                    },
                    {
                        "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                        "bitrate": 128000,
                        "url": "https://cdn.example/aac"
                    }
                ]
            }
        });
        let yt = select_youtube_direct_audio(&player, "VisionUA", None).unwrap();
        assert_eq!(yt.url, "https://cdn.example/aac");
        assert_eq!(yt.mime_type.as_deref(), Some("audio/mp4"));
        assert_eq!(
            yt.headers.get("User-Agent").map(String::as_str),
            Some("VisionUA")
        );
        assert_eq!(
            yt.headers.get("Referer").map(String::as_str),
            Some("https://www.youtube.com/")
        );

        let bts = STANDARD.encode(r#"{"codecs":"flac","encryptionType":"NONE","urls":["https://tidal.example/track.flac"]}"#);
        let (tidal_url, tidal_mime) =
            decode_tidal_manifest_url("application/vnd.tidal.bts", &bts).unwrap();
        assert_eq!(tidal_url, "https://tidal.example/track.flac");
        assert_eq!(tidal_mime.as_deref(), Some("audio/flac"));

        let sub = subsonic_stream(
            "https://music.example.com/",
            "alice",
            "tok",
            "s1",
            "tr 9",
            "",
            0,
        )
        .unwrap();
        assert!(
            sub.url
                .starts_with("https://music.example.com/rest/stream.view?")
        );
        assert!(sub.url.contains("id=tr+9") || sub.url.contains("id=tr%209"));
        assert!(sub.url.contains("u=alice"));

        let jf = jellyfin_stream(
            "https://jf.example.com/",
            "user1",
            "jftok",
            "dev1",
            "item42",
            "",
            0,
        )
        .unwrap();
        assert_eq!(
            jf.url,
            "https://jf.example.com/Audio/item42/stream?static=true"
        );
        assert!(jf.headers["Authorization"].contains("Token=\"jftok\""));
    }

    #[test]
    fn parses_youtube_account_items_and_errors() {
        let switcher = json!({
            "actions": [{
                "accountItemSectionRenderer": {
                    "contents": [
                        {
                            "accountItem": {
                                "accountName": { "runs": [{ "text": "Personal" }] },
                                "email": { "runs": [{ "text": "user@example.com" }] },
                                "isDisabled": false
                            }
                        },
                        {
                            "accountItem": {
                                "accountName": { "runs": [{ "text": "Brand Music" }] },
                                "channelHandle": { "runs": [{ "text": "@brandmusic" }] },
                                "accountPhoto": { "thumbnails": [{ "url": "https://yt3.ggpht.com/avatar=s88-c-k" }] },
                                "serviceEndpoint": {
                                    "selectActiveIdentityEndpoint": {
                                        "supportedTokens": [
                                            { "pageIdToken": { "pageId": "104799887766" } }
                                        ]
                                    }
                                }
                            }
                        },
                        {
                            "accountItem": {
                                "accountName": { "runs": [{ "text": "Disabled" }] },
                                "isDisabled": true
                            }
                        }
                    ]
                }
            }]
        });
        let accounts = parse_youtube_accounts_list(0, &switcher);
        assert_eq!(accounts.len(), 2);
        assert_eq!(accounts[0].name, "Personal");
        assert_eq!(accounts[0].page_id, None);
        assert_eq!(accounts[1].name, "Brand Music");
        assert_eq!(accounts[1].detail.as_deref(), Some("@brandmusic"));
        assert_eq!(accounts[1].page_id.as_deref(), Some("104799887766"));
        assert_eq!(
            accounts[1].avatar_url.as_deref(),
            Some("https://yt3.ggpht.com/avatar=s88-c-k")
        );

        let err = check_youtube_response_error(
            200,
            &json!({ "error": { "code": 401, "status": "UNAUTHENTICATED", "message": "Request is missing required authentication credential." } }),
        )
        .unwrap_err();
        assert!(matches!(err, SonoraError::AuthExpired { .. }));
    }

    #[test]
    fn parses_youtube_two_row_track_only_when_watchable() {
        let landing = json!({
            "contents": [
                {
                    "musicTwoRowItemRenderer": {
                        "title": { "runs": [{ "text": "Saved Song" }] },
                        "subtitle": { "runs": [{ "text": "Song" }, { "text": " • " }, { "text": "Artist Z" }] },
                        "navigationEndpoint": { "watchEndpoint": { "videoId": "vid123" } },
                        "thumbnailRenderer": {
                            "musicThumbnailRenderer": {
                                "thumbnail": { "thumbnails": [{ "url": "https://img/yt" }] }
                            }
                        }
                    }
                },
                {
                    "musicTwoRowItemRenderer": {
                        "title": { "runs": [{ "text": "Some Album" }] },
                        "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_abc" } }
                    }
                }
            ]
        });
        let tracks = parse_youtube_tracks(&landing);
        assert_eq!(tracks.len(), 1);
        assert_eq!(tracks[0].id, "vid123");
        assert_eq!(tracks[0].artist, "Artist Z");
    }

    #[test]
    fn parses_youtube_liked_playlists_and_skips_episodes() {
        let sample = json!({
            "contents": [
                {
                    "musicTwoRowItemRenderer": {
                        "title": { "runs": [{ "text": "Your Likes" }] },
                        "subtitle": { "runs": [{ "text": "Auto playlist" }] },
                        "navigationEndpoint": {
                            "browseEndpoint": {
                                "browseId": "VLLM",
                                "browseEndpointContextSupportedConfigs": {
                                    "browseEndpointContextMusicConfig": {
                                        "pageType": "MUSIC_PAGE_TYPE_PLAYLIST"
                                    }
                                }
                            }
                        }
                    }
                },
                {
                    "musicTwoRowItemRenderer": {
                        "title": { "runs": [{ "text": "Night Drive" }] },
                        "subtitle": { "runs": [{ "text": "Alice" }, { "text": " • " }, { "text": "24 songs" }] },
                        "navigationEndpoint": {
                            "browseEndpoint": {
                                "browseId": "VLPL12345",
                                "browseEndpointContextSupportedConfigs": {
                                    "browseEndpointContextMusicConfig": {
                                        "pageType": "MUSIC_PAGE_TYPE_PLAYLIST"
                                    }
                                }
                            }
                        },
                        "thumbnailRenderer": {
                            "musicThumbnailRenderer": {
                                "thumbnail": { "thumbnails": [{ "url": "https://img/pl" }] }
                            }
                        }
                    }
                },
                {
                    "musicTwoRowItemRenderer": {
                        "title": { "runs": [{ "text": "Saved Episodes" }] },
                        "subtitle": { "runs": [{ "text": "Auto playlist" }] },
                        "navigationEndpoint": {
                            "browseEndpoint": {
                                "browseId": "VLSE",
                                "browseEndpointContextSupportedConfigs": {
                                    "browseEndpointContextMusicConfig": {
                                        "pageType": "MUSIC_PAGE_TYPE_PLAYLIST"
                                    }
                                }
                            }
                        }
                    }
                }
            ]
        });
        let mut playlists = Vec::new();
        let mut seen = std::collections::HashSet::new();
        collect_youtube_playlists(&sample, &mut playlists, &mut seen);
        assert_eq!(playlists.len(), 2);
        assert_eq!(playlists[0].id, "VLLM");
        assert_eq!(playlists[0].track_count, 0);
        assert_eq!(playlists[1].id, "VLPL12345");
        assert_eq!(playlists[1].title, "Night Drive");
        assert_eq!(playlists[1].track_count, 24);
        assert_eq!(playlists[1].artwork_url.as_deref(), Some("https://img/pl"));
    }

    #[test]
    fn parses_youtube_next_station_panel_tracks() {
        let sample = json!({
            "contents": {
                "singleColumnMusicWatchNextResultsRenderer": {
                    "tabbedRenderer": {
                        "watchNextTabbedResultsRenderer": {
                            "tabs": [{
                                "tabRenderer": {
                                    "content": {
                                        "musicQueueRenderer": {
                                            "content": {
                                                "playlistPanelRenderer": {
                                                    "contents": [
                                                        {
                                                            "playlistPanelVideoRenderer": {
                                                                "videoId": "seed1",
                                                                "title": { "runs": [{ "text": "Seed Song" }] },
                                                                "shortBylineText": { "runs": [{ "text": "Seed Artist" }] },
                                                                "lengthText": { "runs": [{ "text": "3:10" }] }
                                                            }
                                                        },
                                                        {
                                                            "playlistPanelVideoRenderer": {
                                                                "videoId": "mix2",
                                                                "title": { "runs": [{ "text": "Up Next Track" }] },
                                                                "longBylineText": { "runs": [{ "text": "Artist A" }, { "text": " • " }, { "text": "Album B" }, { "text": " • " }, { "text": "2024" }] },
                                                                "lengthText": { "runs": [{ "text": "4:05" }] },
                                                                "thumbnail": { "thumbnails": [{ "url": "https://img/mix2" }] }
                                                            }
                                                        }
                                                    ]
                                                }
                                            }
                                        }
                                    }
                                }
                            }]
                        }
                    }
                }
            }
        });
        let tracks = parse_youtube_panel_tracks(&sample, Some("seed1"));
        assert_eq!(tracks.len(), 1);
        assert_eq!(tracks[0].id, "mix2");
        assert_eq!(tracks[0].title, "Up Next Track");
        assert_eq!(tracks[0].artist, "Artist A");
        assert_eq!(tracks[0].album, "Album B");
        assert_eq!(tracks[0].duration_ms, 245_000);
        assert_eq!(tracks[0].artwork_url.as_deref(), Some("https://img/mix2"));
    }

    #[test]
    fn parses_youtube_albums_and_artists() {
        let albums_payload = json!({
            "contents": [{
                "musicResponsiveListItemRenderer": {
                    "navigationEndpoint": {
                        "browseEndpoint": {
                            "browseId": "MPREb_123",
                            "browseEndpointContextSupportedConfigs": {
                                "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ALBUM" }
                            }
                        }
                    },
                    "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{ "url": "https://img/alb" }] } } },
                    "flexColumns": [
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Discovery" }] } } },
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                            { "text": "Album" }, { "text": " • " },
                            { "text": "Daft Punk", "navigationEndpoint": { "browseEndpoint": { "browseId": "UCdaft" } } },
                            { "text": " • " }, { "text": "2001" }
                        ] } } }
                    ]
                }
            }]
        });
        let albums = parse_youtube_albums(&albums_payload);
        assert_eq!(albums.len(), 1);
        assert_eq!(albums[0].id, "MPREb_123");
        assert_eq!(albums[0].title, "Discovery");
        assert_eq!(albums[0].artist, "Daft Punk");
        assert_eq!(albums[0].year, Some(2001));
        assert_eq!(albums[0].artwork_url.as_deref(), Some("https://img/alb"));

        let artists_payload = json!({
            "contents": [{
                "musicResponsiveListItemRenderer": {
                    "navigationEndpoint": { "browseEndpoint": { "browseId": "UCartist1" } },
                    "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{ "url": "https://img/art" }] } } },
                    "flexColumns": [
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Daft Punk" }] } } },
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Artist • 15M monthly listeners" }] } } }
                    ]
                }
            }]
        });
        let artists = parse_youtube_artists(&artists_payload);
        assert_eq!(artists.len(), 1);
        assert_eq!(artists[0].id, "UCartist1");
        assert_eq!(artists[0].name, "Daft Punk");
        assert_eq!(artists[0].subtitle, "15M monthly listeners");
        assert_eq!(artists[0].artwork_url.as_deref(), Some("https://img/art"));
    }

    #[test]
    fn parses_tidal_and_subsonic_albums_and_artists() {
        let tidal_al = json!([{
            "id": 77,
            "title": "Random Access Memories",
            "releaseDate": "2013-05-17",
            "artists": [{ "name": "Daft Punk" }],
            "cover": "aaaa-bbbb-cccc"
        }]);
        let albums = parse_tidal_albums(Some(&tidal_al));
        assert_eq!(albums.len(), 1);
        assert_eq!(albums[0].year, Some(2013));
        assert_eq!(
            albums[0].artwork_url.as_deref(),
            Some("https://resources.tidal.com/images/aaaa/bbbb/cccc/320x320.jpg")
        );

        let sub_ar = json!([{ "id": "ar9", "name": "Boards of Canada", "coverArt": "c9" }]);
        let artists = parse_subsonic_artists(Some(&sub_ar), "https://sub.example", "u", "t", "s");
        assert_eq!(artists.len(), 1);
        assert_eq!(artists[0].name, "Boards of Canada");
        assert!(artists[0].artwork_url.as_deref().unwrap().contains("id=c9"));
    }

    #[test]
    fn parses_search_playlists_across_providers() {
        let yt_pl = json!({
            "contents": [{
                "musicResponsiveListItemRenderer": {
                    "navigationEndpoint": {
                        "browseEndpoint": {
                            "browseId": "VLPLsearch1",
                            "browseEndpointContextSupportedConfigs": {
                                "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_PLAYLIST" }
                            }
                        }
                    },
                    "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{ "url": "https://img/ytpl" }] } } },
                    "flexColumns": [
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Synthwave Mix" }] } } },
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Playlist • DJ • 42 songs" }] } } }
                    ]
                }
            }]
        });
        let yt_parsed = parse_youtube_playlists(&yt_pl);
        assert_eq!(yt_parsed.len(), 1);
        assert_eq!(yt_parsed[0].id, "VLPLsearch1");
        assert_eq!(yt_parsed[0].title, "Synthwave Mix");
        assert_eq!(yt_parsed[0].track_count, 42);
        assert_eq!(
            yt_parsed[0].artwork_url.as_deref(),
            Some("https://img/ytpl")
        );

        let tidal_pl = json!([{
            "uuid": "pl-uuid-1",
            "title": "Late Night",
            "creator": { "name": "Alex" },
            "numberOfTracks": 18,
            "squareImage": "1111-2222"
        }]);
        let td = parse_tidal_playlists(Some(&tidal_pl), false);
        assert_eq!(td.len(), 1);
        assert_eq!(td[0].id, "pl-uuid-1");
        assert_eq!(td[0].subtitle, "Alex");
        assert_eq!(td[0].track_count, 18);

        let sub_pl = json!([{ "id": "p1", "name": "Roadtrip", "owner": "bob", "songCount": 12, "coverArt": "cp1" }]);
        let sub = parse_subsonic_playlists(Some(&sub_pl), "https://s.ex", "u", "t", "s");
        assert_eq!(sub.len(), 1);
        assert_eq!(sub[0].track_count, 12);

        let jf_pl = json!([{ "Id": "jf1", "Name": "Chill", "ChildCount": 9 }]);
        let jf = parse_jellyfin_playlists("https://jf.ex", Some(&jf_pl));
        assert_eq!(jf.len(), 1);
        assert_eq!(jf[0].track_count, 9);

        let plex_pl = json!({
            "MediaContainer": {
                "Metadata": [{ "ratingKey": "99", "title": "Focus", "leafCount": 33, "composite": "/pl/99/thumb" }]
            }
        });
        let plex = parse_plex_playlists("https://plex.ex", "tok", &plex_pl);
        assert_eq!(plex.len(), 1);
        assert_eq!(plex[0].id, "99");
        assert_eq!(plex[0].track_count, 33);
        assert_eq!(
            plex[0].artwork_url.as_deref(),
            Some("https://plex.ex/pl/99/thumb?X-Plex-Token=tok")
        );

        let merged =
            merge_parallel_search(Ok(vec![]), Ok(vec![]), Ok(vec![]), Ok(yt_parsed)).unwrap();
        assert_eq!(merged.playlists.len(), 1);
    }

    #[test]
    fn youtube_quality_selects_within_ceiling_and_falls_back_to_lowest() {
        let player = json!({
            "playabilityStatus": { "status": "OK" },
            "streamingData": {
                "adaptiveFormats": [
                    { "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 256000, "url": "https://yt/256" },
                    { "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 131000, "url": "https://yt/131" },
                    { "mimeType": "audio/mp4; codecs=\"mp4a.40.5\"", "bitrate": 49000, "url": "https://yt/49" }
                ]
            }
        });
        assert_eq!(
            select_youtube_direct_audio(&player, "ua", None)
                .unwrap()
                .url,
            "https://yt/256"
        );
        assert_eq!(
            select_youtube_direct_audio(&player, "ua", youtube_quality_ceiling("normal"))
                .unwrap()
                .url,
            "https://yt/131"
        );
        assert_eq!(
            select_youtube_direct_audio(&player, "ua", youtube_quality_ceiling("low"))
                .unwrap()
                .url,
            "https://yt/49"
        );
        let high_only = json!({
            "playabilityStatus": { "status": "OK" },
            "streamingData": {
                "adaptiveFormats": [
                    { "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 256000, "url": "https://yt/256" },
                    { "mimeType": "audio/webm; codecs=\"opus\"", "bitrate": 128000, "url": "https://yt/128" }
                ]
            }
        });
        assert_eq!(
            select_youtube_direct_audio(&high_only, "ua", youtube_quality_ceiling("low"))
                .unwrap()
                .url,
            "https://yt/128"
        );
    }

    #[test]
    fn tidal_cascade_and_transcode_urls_match_desktop() {
        assert_eq!(tidal_quality_cascade("hi-res")[0], "HI_RES_LOSSLESS");
        assert_eq!(
            tidal_quality_cascade("lossless"),
            &["LOSSLESS", "HIGH", "LOW"]
        );
        assert_eq!(tidal_quality_cascade("normal"), &["HIGH", "LOW"]);
        assert_eq!(tidal_quality_cascade("low"), &["LOW"]);

        let sub = subsonic_stream("https://sub.ex", "u", "t", "s", "99", "opus", 160).unwrap();
        assert!(sub.url.contains("format=opus"));
        assert!(sub.url.contains("maxBitRate=160"));
        assert_eq!(sub.mime_type.as_deref(), Some("audio/ogg"));

        let jf_static = jellyfin_stream("https://jf.ex", "u1", "tk", "dev", "tr1", "", 0).unwrap();
        assert_eq!(jf_static.url, "https://jf.ex/Audio/tr1/stream?static=true");

        let jf_fmt =
            jellyfin_stream("https://jf.ex", "u1", "tk", "dev", "tr1", "mp3", 320).unwrap();
        assert_eq!(
            jf_fmt.url,
            "https://jf.ex/Audio/tr1/stream.mp3?audioCodec=mp3&audioBitRate=320000"
        );

        let jf_cap = jellyfin_stream("https://jf.ex", "u1", "tk", "dev", "tr1", "", 192).unwrap();
        assert!(jf_cap.url.starts_with("https://jf.ex/Audio/tr1/universal?"));
        assert!(jf_cap.url.contains("userId=u1"));
        assert!(jf_cap.url.contains("maxStreamingBitrate=192000"));
    }

    #[test]
    fn deezer_stripe_decryption_restores_plaintext_blocks() {
        use blowfish::cipher::BlockModeEncrypt as _;

        let secret = *b"0123456789abcdef";
        let key = deezer_track_key("3135556", &secret);
        let key_hex: String = key.iter().map(|b| format!("{b:02x}")).collect();
        let plain: Vec<u8> = (0..(5 * DEEZER_BLOCK + 123))
            .map(|i| ((i * 29 + i / DEEZER_BLOCK * 13) & 0xff) as u8)
            .collect();

        let bf = Blowfish::new_from_slice(&key).unwrap();
        let mut encrypted = plain.clone();
        for (idx, chunk) in encrypted.chunks_mut(DEEZER_BLOCK).enumerate() {
            if idx % 3 == 0 && chunk.len() == DEEZER_BLOCK {
                cbc::Encryptor::<Blowfish>::inner_iv_init(bf.clone(), &DEEZER_IV.into())
                    .encrypt_padded::<NoPadding>(chunk, DEEZER_BLOCK)
                    .unwrap();
            }
        }
        assert_ne!(encrypted, plain);

        let full = deezer_decrypt_stripes_impl(&key_hex, 0, encrypted.clone());
        assert_eq!(full, plain);

        let offset_block = 3usize;
        let aligned = offset_block * DEEZER_BLOCK;
        let partial = deezer_decrypt_stripes_impl(
            &key_hex,
            offset_block as u64,
            encrypted[aligned..].to_vec(),
        );
        assert_eq!(partial, plain[aligned..]);
    }

    #[test]
    fn youtube_playback_ping_rewrites_host_and_appends_nonce() {
        let response = json!({
            "playbackTracking": {
                "videostatsPlaybackUrl": {
                    "baseUrl": "https://s.youtube.com/api/stats/playback?cl=1&docid=abc&ei=x"
                }
            }
        });
        let ping = youtube_playback_ping_url(&response, "nonce123").unwrap();
        assert_eq!(
            ping,
            "https://music.youtube.com/api/stats/playback?cl=1&docid=abc&ei=x&ver=2&c=WEB_REMIX&cpn=nonce123"
        );
        assert!(youtube_playback_ping_url(&json!({}), "nonce123").is_none());
        let cpn = youtube_cpn_nonce();
        assert_eq!(cpn.len(), 16);
    }

    #[test]
    fn favorite_helpers_validate_subsonic_status_and_plex_rating() {
        assert!(
            check_subsonic_response(&json!({
                "subsonic-response": { "status": "ok" }
            }))
            .is_ok()
        );
        let err = check_subsonic_response(&json!({
            "subsonic-response": { "status": "failed", "error": { "message": "not found" } }
        }))
        .unwrap_err();
        assert!(err.to_string().contains("not found"));
        assert_eq!(plex_rating_value(true), "10");
        assert_eq!(plex_rating_value(false), "-1");
    }

    #[test]
    fn youtube_continuation_extracts_append_continuation_items_token() {
        let payload = json!({
            "onResponseReceivedActions": [{
                "appendContinuationItemsAction": {
                    "continuationItems": [{
                        "continuationItemRenderer": {
                            "continuationEndpoint": {
                                "continuationCommand": {
                                    "token": "4qmFsgI_test_token"
                                }
                            }
                        }
                    }]
                }
            }]
        });
        assert_eq!(
            find_youtube_continuation(&payload).as_deref(),
            Some("4qmFsgI_test_token")
        );
        assert!(
            check_youtube_edit_playlist_status(&json!({ "status": "STATUS_SUCCEEDED" })).is_ok()
        );
        assert!(check_youtube_edit_playlist_status(&json!({ "status": "STATUS_FAILED" })).is_err());
    }

    #[test]
    fn clean_biography_strips_wimplink_html_and_lastfm_footer() {
        let tidal = "Formed by [wimpLink artistId=\"1\"]Alice[/wimpLink] &amp; Bob.";
        assert_eq!(
            clean_biography_text(tidal).as_deref(),
            Some("Formed by Alice & Bob.")
        );
        let subsonic =
            "Indie band from Oslo. <a href=\"https://last.fm\">Read more on Last.fm</a>.";
        assert_eq!(
            clean_biography_text(subsonic).as_deref(),
            Some("Indie band from Oslo.")
        );
        assert!(clean_biography_text("   ").is_none());
    }

    #[test]
    fn tidal_genre_merge_deduplicates_explore_against_primary() {
        let primary = vec![RemoteGenre {
            id: "pop".to_string(),
            name: "Pop".to_string(),
            artwork_url: None,
            provider: "tidal".to_string(),
        }];
        let explore = vec![
            RemoteGenre {
                id: "pages/genre_pop".to_string(),
                name: "Pop".to_string(),
                artwork_url: None,
                provider: "tidal".to_string(),
            },
            RemoteGenre {
                id: "pages/mood_chill".to_string(),
                name: "Chill".to_string(),
                artwork_url: None,
                provider: "tidal".to_string(),
            },
        ];
        let merged = merge_tidal_genres(primary, explore);
        assert_eq!(merged.len(), 2);
        assert_eq!(merged[0].id, "pop");
        assert_eq!(merged[1].id, "pages/mood_chill");
    }

    #[test]
    fn release_type_and_navidrome_version_parsing() {
        assert_eq!(
            subsonic_release_type(&json!({ "releaseTypes": ["album; ep"] })),
            "ep"
        );
        assert_eq!(
            subsonic_release_type(&json!({ "releaseTypes": ["single"] })),
            "single"
        );
        assert_eq!(
            subsonic_release_type(&json!({ "isCompilation": true })),
            "compilation"
        );
        assert_eq!(parse_navidrome_version("0.64.2-beta"), Some((0, 64)));
        assert_eq!(parse_navidrome_version("0.58.0"), Some((0, 58)));
    }

    #[test]
    fn youtube_genres_and_shelves_parse_without_duplicates() {
        let genres_json = json!({
            "contents": [{
                "gridRenderer": {
                    "items": [
                        {
                            "musicNavigationButtonRenderer": {
                                "buttonText": { "runs": [{ "text": "Rock" }] },
                                "clickCommand": { "browseEndpoint": { "params": "ggMPOg1uX1lZ" } }
                            }
                        },
                        {
                            "musicNavigationButtonRenderer": {
                                "buttonText": { "runs": [{ "text": "Rock dup" }] },
                                "clickCommand": { "browseEndpoint": { "params": "ggMPOg1uX1lZ" } }
                            }
                        }
                    ]
                }
            }]
        });
        let genres = parse_yt_genres(&genres_json);
        assert_eq!(genres.len(), 1);
        assert_eq!(genres[0].id, "ggMPOg1uX1lZ");
        assert_eq!(genres[0].name, "Rock");

        let home_json = json!({
            "contents": [
                {
                    "musicCarouselShelfRenderer": {
                        "header": { "musicCarouselShelfBasicHeaderRenderer": { "title": { "runs": [{ "text": "Music videos for you" }] } } },
                        "contents": [{
                            "musicTwoRowItemRenderer": {
                                "title": { "runs": [{ "text": "Video" }] },
                                "subtitle": { "runs": [{ "text": "Artist" }] },
                                "navigationEndpoint": { "watchEndpoint": { "videoId": "vid1" } }
                            }
                        }]
                    }
                },
                {
                    "musicCarouselShelfRenderer": {
                        "header": { "musicCarouselShelfBasicHeaderRenderer": { "title": { "runs": [{ "text": "Mixed shelf" }] } } },
                        "contents": [
                            {
                                "musicTwoRowItemRenderer": {
                                    "title": { "runs": [{ "text": "Chill Mix" }] },
                                    "subtitle": { "runs": [{ "text": "Playlist • 20 songs" }] },
                                    "navigationEndpoint": {
                                        "browseEndpoint": {
                                            "browseId": "VLPL123",
                                            "browseEndpointContextSupportedConfigs": {
                                                "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_PLAYLIST" }
                                            }
                                        }
                                    },
                                    "thumbnailOverlay": {
                                        "musicItemThumbnailOverlayRenderer": {
                                            "content": { "musicPlayButtonRenderer": { "playNavigationEndpoint": { "watchEndpoint": { "videoId": "should_not_dup" } } } }
                                        }
                                    }
                                }
                            },
                            {
                                "musicTwoRowItemRenderer": {
                                    "title": { "runs": [{ "text": "Track A" }] },
                                    "subtitle": { "runs": [{ "text": "Song • Band" }] },
                                    "navigationEndpoint": { "watchEndpoint": { "videoId": "t1" } }
                                }
                            },
                            {
                                "musicTwoRowItemRenderer": {
                                    "title": { "runs": [{ "text": "Artist X" }] },
                                    "subtitle": { "runs": [{ "text": "1M subscribers" }] },
                                    "navigationEndpoint": {
                                        "browseEndpoint": {
                                            "browseId": "UC12345",
                                            "browseEndpointContextSupportedConfigs": {
                                                "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ARTIST" }
                                            }
                                        }
                                    }
                                }
                            }
                        ]
                    }
                }
            ]
        });
        let shelves = parse_yt_shelves(&home_json, Some("Music videos for you"));
        assert_eq!(shelves.len(), 1);
        assert_eq!(shelves[0].title, "Mixed shelf");
        assert_eq!(shelves[0].playlists.len(), 1);
        assert_eq!(shelves[0].tracks.len(), 1);
        assert_eq!(shelves[0].artists.len(), 1);
    }

    #[test]
    fn youtube_error_response_formats_400_cleanly() {
        let err = check_youtube_response_error(
            400,
            &json!({ "error": { "code": 400, "status": "INVALID_ARGUMENT", "message": "https://music.youtube.com/secret" } }),
        )
        .unwrap_err();
        let msg = err.to_string();
        assert!(msg.contains("400"));
        assert!(!msg.contains("https://"));
    }
    #[test]
    fn yt_album_playlist_id_prefers_header_over_secondary_contents() {
        let browse = json!({
            "contents": {
                "twoColumnBrowseResultsRenderer": {
                    "secondaryContents": {
                        "musicTwoRowItemRenderer": {
                            "navigationEndpoint": {
                                "watchPlaylistEndpoint": { "playlistId": "OLAK5uy_WRONG_CAROUSEL" }
                            }
                        }
                    },
                    "tabs": [{
                        "musicResponsiveHeaderRenderer": {
                            "buttons": [
                                {
                                    "musicPlayButtonRenderer": {
                                        "playNavigationEndpoint": {
                                            "watchPlaylistEndpoint": { "playlistId": "OLAK5uy_RIGHT_ALBUM" }
                                        }
                                    }
                                }
                            ]
                        }
                    }]
                }
            }
        });
        assert_eq!(
            extract_yt_album_playlist_id(&browse).as_deref(),
            Some("OLAK5uy_RIGHT_ALBUM")
        );
    }

    #[test]
    fn yt_two_row_album_accepts_private_library_prefix() {
        let renderer = json!({
            "navigationEndpoint": {
                "browseEndpoint": { "browseId": "FEmusic_library_privately_owned_release_detail_abc" }
            },
            "title": { "runs": [{ "text": "My Album" }] },
            "subtitle": { "runs": [{ "text": "Artist" }] }
        });
        let parsed = parse_yt_two_row_album(&renderer, None).expect("album parsed");
        assert_eq!(parsed.title, "My Album");
    }
}
