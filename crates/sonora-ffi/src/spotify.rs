//! Spotify OAuth, spclient catalogue reads, and on-the-fly AES-128-CTR decrypting HTTP proxy.

use std::collections::{HashMap, HashSet};
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use aes::cipher::{KeyIvInit as _, StreamCipher as _, StreamCipherSeek as _};
use bytes::Bytes;
use ring::rand::{SecureRandom as _, SystemRandom};
use spotifyapis::Session;
use spotifyapis::access_point::{AudioKeyError, AudioKeys};
use spotifyapis::auth::{AuthError, OAuth};
use spotifyapis::proto::collection::PageRequest;
use spotifyapis::proto::extended_metadata::{
    Album as AlbumMsg, ExtensionKind, Image, Track as TrackMsg,
};
use spotifyapis::proto::list_read_service::{AttributeKind, ListProjection, ListQuery};
use spotifyapis::proto::searchview::{AlbumType as SearchAlbumType, SearchKind};
use tokio::io::{AsyncBufReadExt as _, AsyncReadExt as _, AsyncWriteExt as _, BufReader};
use tokio::net::{TcpListener, TcpStream};
use tokio::runtime::Runtime;
use tokio::sync::{RwLock, oneshot};

use crate::auth::{
    AuthActionResult, AuthStartChallenge, SPOTIFY_CLIENT_ID, StoredSession, save_session,
};
use crate::provider::{
    RemoteAlbum, RemoteArtist, RemotePlaylist, RemoteSearchResults, RemoteTrack, SonoraError,
    StreamInfo,
};

pub(crate) const REDIRECT_URI: &str = "http://127.0.0.1:8989/login";
pub(crate) const OAUTH_FILE: &str = "spotify_oauth.json";
const DEVICE_ID_FILE: &str = "spotify_device_id";
const SUCCESS_HTML: &str = r#"<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Sonora</title><style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#0e0e0f;color:#f5f5f5;font:15px/1.45 -apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif}.c{text-align:center;padding:32px 28px;border:1px solid #262629;border-radius:16px;background:#161618;max-width:300px}.i{width:48px;height:48px;margin:0 auto 14px;border-radius:50%;background:#1db954;color:#0e0e0f;display:grid;place-items:center;font-size:26px;font-weight:700}h1{margin:0 0 6px;font-size:18px;font-weight:600}p{margin:0;color:#9a9aa2;font-size:14px}</style></head><body><div class="c"><div class="i">&#10003;</div><h1>Spotify connected</h1><p>You can return to Sonora.</p></div></body></html>"#;
const REPLAYGAIN_LUFS: f32 = -18.0;
const IMAGE_CDN: &str = "https://image-cdn-fa.spotifycdn.com/image/";
const VORBIS_HEADER_LEN: u64 = 0xa7;
const VORBIS_GAIN_OFFSET: u64 = 144;
const MEDIA_COUNTER: [u8; 16] = [
    0x72, 0xe0, 0x67, 0xfb, 0xdd, 0xcb, 0xcf, 0x77, 0xeb, 0xe8, 0xbc, 0x64, 0x3f, 0x63, 0x0d, 0x93,
];
const MAX_CACHED_STREAMS: usize = 32;
const METADATA_BATCH: usize = 100;
const HEADER_READ_LIMIT: u64 = 16 * 1024;
const STREAM_CHUNK_SIZE: usize = 2 * 1024 * 1024;

type Cipher = ctr::Ctr128BE<aes::Aes128>;

#[derive(Clone)]
struct CachedAccount {
    data_dir: String,
    session: Arc<Session>,
    audio_keys: Arc<AudioKeys>,
}

enum LoginStatus {
    Pending,
    Ok,
    Err(String),
}

struct StreamEntry {
    account: CachedAccount,
    file_id: String,
    urls: Vec<String>,
    total_raw: u64,
    header_len: u64,
    key: [u8; 16],
    order: u64,
}

static RUNTIME: OnceLock<Result<Runtime, String>> = OnceLock::new();
static CACHED_ACCOUNT: OnceLock<Mutex<Option<CachedAccount>>> = OnceLock::new();
static LOGIN_STATUS: OnceLock<Mutex<Option<LoginStatus>>> = OnceLock::new();
static PROXY_PORT: OnceLock<tokio::sync::OnceCell<u16>> = OnceLock::new();
static STREAMS: OnceLock<RwLock<HashMap<String, Arc<StreamEntry>>>> = OnceLock::new();
static STREAM_SEQ: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(1);

fn rt() -> Result<&'static Runtime, SonoraError> {
    RUNTIME
        .get_or_init(|| {
            tokio::runtime::Builder::new_multi_thread()
                .worker_threads(2)
                .enable_all()
                .build()
                .map_err(|e| format!("cannot start Spotify runtime: {e}"))
        })
        .as_ref()
        .map_err(|e| SonoraError::Network { reason: e.clone() })
}

fn account_cache() -> &'static Mutex<Option<CachedAccount>> {
    CACHED_ACCOUNT.get_or_init(|| Mutex::new(None))
}

fn login_status() -> &'static Mutex<Option<LoginStatus>> {
    LOGIN_STATUS.get_or_init(|| Mutex::new(None))
}

fn streams_map() -> &'static RwLock<HashMap<String, Arc<StreamEntry>>> {
    STREAMS.get_or_init(|| RwLock::new(HashMap::new()))
}

fn oauth_path(data_dir: &str) -> PathBuf {
    Path::new(data_dir).join(OAUTH_FILE)
}

fn device_id(data_dir: &str) -> Result<String, String> {
    let path = Path::new(data_dir).join(DEVICE_ID_FILE);
    if let Ok(existing) = std::fs::read_to_string(&path) {
        let trimmed = existing.trim();
        if trimmed.len() == 40 && trimmed.bytes().all(|b| b.is_ascii_hexdigit()) {
            return Ok(trimmed.to_ascii_lowercase());
        }
    }
    let mut bytes = [0u8; 20];
    SystemRandom::new()
        .fill(&mut bytes)
        .map_err(|_| "cannot generate Spotify device id".to_string())?;
    let mut id = String::with_capacity(40);
    append_hex(&mut id, &bytes);
    if let Some(parent) = path.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    let _ = std::fs::write(&path, &id);
    Ok(id)
}

fn append_hex(out: &mut String, bytes: &[u8]) {
    use std::fmt::Write as _;
    for b in bytes {
        let _ = write!(out, "{b:02x}");
    }
}

fn random_token() -> String {
    let mut bytes = [0u8; 16];
    let _ = SystemRandom::new().fill(&mut bytes);
    let mut out = String::with_capacity(32);
    append_hex(&mut out, &bytes);
    out
}

fn clear_cached_account() {
    if let Ok(mut guard) = account_cache().lock() {
        *guard = None;
    }
}

fn map_err(err: anyhow::Error) -> SonoraError {
    if let Some(auth) = err.downcast_ref::<AuthError>() {
        return match auth {
            AuthError::Credentials | AuthError::Refused => SonoraError::AuthExpired {
                reason: auth.to_string(),
            },
            AuthError::Cancelled | AuthError::Network => SonoraError::Network {
                reason: auth.to_string(),
            },
        };
    }
    if let Some(key_err) = err.downcast_ref::<AudioKeyError>() {
        return match key_err {
            AudioKeyError::Premium => SonoraError::Network {
                reason: "Spotify Premium is required for streaming".to_string(),
            },
            AudioKeyError::Denied => SonoraError::Network {
                reason: "Spotify temporarily denied the audio key".to_string(),
            },
            _ => SonoraError::AuthExpired {
                reason: format!("Spotify audio key error: {key_err:?}"),
            },
        };
    }
    if let Some(status) = spotifyapis::http_status(&err)
        && matches!(status.as_u16(), 401 | 403)
    {
        return SonoraError::AuthExpired {
            reason: format!("Spotify rejected request ({status})"),
        };
    }
    SonoraError::Network {
        reason: format!("{err:#}"),
    }
}

fn load_account(data_dir: &str) -> Result<CachedAccount, SonoraError> {
    if let Ok(guard) = account_cache().lock()
        && let Some(cached) = guard.as_ref()
        && cached.data_dir == data_dir
        && cached.session.has_current_grant()
    {
        return Ok(cached.clone());
    }
    let path = oauth_path(data_dir);
    let oauth = OAuth::restore(path, SPOTIFY_CLIENT_ID)
        .map_err(map_err)?
        .ok_or_else(|| SonoraError::AuthExpired {
            reason: "Spotify sign-in required".to_string(),
        })?;
    let dev = device_id(data_dir).map_err(|reason| SonoraError::Parse { reason })?;
    let session = Arc::new(Session::new(oauth));
    let audio_keys = Arc::new(AudioKeys::new(session.clone(), dev));
    let account = CachedAccount {
        data_dir: data_dir.to_string(),
        session,
        audio_keys,
    };
    if let Ok(mut guard) = account_cache().lock() {
        *guard = Some(account.clone());
    }
    Ok(account)
}

// ---------- OAuth ----------

pub(crate) fn start_oauth(data_dir: &str) -> AuthStartChallenge {
    let runtime = match rt() {
        Ok(r) => r,
        Err(e) => {
            return AuthStartChallenge {
                ok: false,
                auth_url: String::new(),
                code: String::new(),
                poll_id: String::new(),
                interval_secs: 1,
                error: Some(e.to_string()),
            };
        }
    };

    let path = oauth_path(data_dir);
    OAuth::cancel_login(&path);
    spotifyapis::auth::release(REDIRECT_URI);

    if let Ok(mut guard) = login_status().lock() {
        *guard = Some(LoginStatus::Pending);
    }

    let (url_tx, url_rx) = oneshot::channel::<Result<String, String>>();
    let url_tx = Arc::new(Mutex::new(Some(url_tx)));
    let dir = data_dir.to_string();

    runtime.spawn(async move {
        let tx_for_cb = url_tx.clone();
        let res = OAuth::login(
            path,
            SPOTIFY_CLIENT_ID,
            REDIRECT_URI,
            SUCCESS_HTML,
            move |url| {
                if let Ok(mut slot) = tx_for_cb.lock()
                    && let Some(tx) = slot.take()
                {
                    let _ = tx.send(Ok(url.to_string()));
                }
            },
        )
        .await;

        match res {
            Ok(oauth) => {
                if let Ok(dev) = device_id(&dir) {
                    let session = Arc::new(Session::new(oauth));
                    let audio_keys = Arc::new(AudioKeys::new(session.clone(), dev));
                    if let Ok(mut guard) = account_cache().lock() {
                        *guard = Some(CachedAccount {
                            data_dir: dir.clone(),
                            session,
                            audio_keys,
                        });
                    }
                }
                let marker = StoredSession::Spotify {
                    access_token: String::new(),
                    refresh_token: "oauth".to_string(),
                    expires_at: 0,
                };
                let outcome = match save_session(&dir, "spotify", marker) {
                    Ok(()) => LoginStatus::Ok,
                    Err(e) => LoginStatus::Err(e),
                };
                if let Ok(mut guard) = login_status().lock() {
                    *guard = Some(outcome);
                }
            }
            Err(e) => {
                let msg = format!("{e:#}");
                if let Ok(mut slot) = url_tx.lock()
                    && let Some(tx) = slot.take()
                {
                    let _ = tx.send(Err(msg.clone()));
                }
                if let Ok(mut guard) = login_status().lock() {
                    *guard = Some(LoginStatus::Err(msg));
                }
            }
        }
    });

    match runtime.block_on(async { tokio::time::timeout(Duration::from_secs(5), url_rx).await }) {
        Ok(Ok(Ok(verification_uri))) => AuthStartChallenge {
            ok: true,
            auth_url: verification_uri,
            code: String::new(),
            poll_id: "spotify".to_string(),
            interval_secs: 1,
            error: None,
        },
        Ok(Ok(Err(err))) => AuthStartChallenge {
            ok: false,
            auth_url: String::new(),
            code: String::new(),
            poll_id: String::new(),
            interval_secs: 1,
            error: Some(err),
        },
        _ => {
            cancel_oauth(data_dir);
            AuthStartChallenge {
                ok: false,
                auth_url: String::new(),
                code: String::new(),
                poll_id: String::new(),
                interval_secs: 1,
                error: Some("Timed out starting Spotify sign-in listener".to_string()),
            }
        }
    }
}

pub(crate) fn poll_oauth(_data_dir: &str) -> AuthActionResult {
    let guard = match login_status().lock() {
        Ok(g) => g,
        Err(_) => {
            return AuthActionResult {
                ok: false,
                pending: false,
                account_label: None,
                error: Some("Spotify login state poisoned".to_string()),
            };
        }
    };
    match guard.as_ref() {
        Some(LoginStatus::Pending) => AuthActionResult {
            ok: false,
            pending: true,
            account_label: None,
            error: None,
        },
        Some(LoginStatus::Ok) => AuthActionResult {
            ok: true,
            pending: false,
            account_label: None,
            error: None,
        },
        Some(LoginStatus::Err(err)) => AuthActionResult {
            ok: false,
            pending: false,
            account_label: None,
            error: Some(err.clone()),
        },
        None => AuthActionResult {
            ok: false,
            pending: false,
            account_label: None,
            error: Some("Spotify sign-in not started".to_string()),
        },
    }
}

pub(crate) fn cancel_oauth(data_dir: &str) {
    OAuth::cancel_login(&oauth_path(data_dir));
    spotifyapis::auth::release(REDIRECT_URI);
    if let Ok(mut guard) = login_status().lock() {
        *guard = None;
    }
}

pub(crate) fn forget_session(data_dir: &str) {
    cancel_oauth(data_dir);
    OAuth::forget(&oauth_path(data_dir));
    clear_cached_account();
}

// ---------- Helpers ----------

fn image_url(file_id: &[u8]) -> Option<String> {
    if file_id.is_empty() {
        return None;
    }
    let mut url = String::with_capacity(IMAGE_CDN.len() + file_id.len() * 2);
    url.push_str(IMAGE_CDN);
    append_hex(&mut url, file_id);
    Some(url)
}

fn best_image(images: &[Image]) -> Option<String> {
    images
        .iter()
        .max_by_key(|img| img.width.unwrap_or(0))
        .and_then(|img| img.file_id.as_deref())
        .and_then(image_url)
}

fn playlist_image(address: &str) -> Option<String> {
    if let Some(ids) = address.strip_prefix("spotify:mosaic:") {
        let mut parts = ids.split(':');
        let imgs = [parts.next()?, parts.next()?, parts.next()?, parts.next()?];
        if parts.next().is_some()
            || !imgs
                .iter()
                .all(|id| id.len() == 40 && id.bytes().all(|b| b.is_ascii_hexdigit()))
        {
            return None;
        }
        return Some(format!(
            "https://mosaic.scdn.co/640/{}{}{}{}",
            imgs[0], imgs[1], imgs[2], imgs[3]
        ));
    }
    if let Some(id) = address.strip_prefix("spotify:image:") {
        return (id.len() == 40 && id.bytes().all(|b| b.is_ascii_hexdigit()))
            .then(|| format!("{IMAGE_CDN}{id}"));
    }
    (address.starts_with("https://") || address.starts_with("http://")).then(|| address.to_string())
}

fn track_to_remote(track: TrackMsg) -> Option<RemoteTrack> {
    let gid = track.gid?;
    let id = spotifyapis::id::base62(&gid)?;
    let title = track.name.unwrap_or_default();
    let artist = track
        .artist
        .iter()
        .filter_map(|a| a.name.as_deref())
        .collect::<Vec<_>>()
        .join(", ");
    let (album_name, artwork_url) = match track.album {
        Some(album) => {
            let art = album
                .cover_group
                .as_ref()
                .and_then(|g| best_image(&g.image))
                .or_else(|| best_image(&album.cover));
            (album.name.unwrap_or_default(), art)
        }
        None => (String::new(), None),
    };
    let duration_ms = track.duration_ms.unwrap_or(0).max(0) as u64;
    let explicit = track.explicit.unwrap_or(false);
    Some(RemoteTrack {
        id,
        title,
        artist,
        album: album_name,
        duration_ms,
        artwork_url,
        provider: "spotify".to_string(),
        explicit,
    })
}

async fn fetch_tracks_by_uris(
    session: &Session,
    uris: &[String],
) -> Result<Vec<RemoteTrack>, SonoraError> {
    if uris.is_empty() {
        return Ok(Vec::new());
    }
    let mut by_uri: HashMap<String, RemoteTrack> = HashMap::new();
    for chunk in uris.chunks(METADATA_BATCH) {
        let queries: Vec<(&str, ExtensionKind)> = chunk
            .iter()
            .map(|u| (u.as_str(), ExtensionKind::TrackV4))
            .collect();
        let data = session
            .api_extended_metadata(queries)
            .await
            .map_err(map_err)?;
        for (key, payload) in data {
            if let Ok(msg) = payload.decode::<TrackMsg>()
                && let Some(rt) = track_to_remote(msg)
            {
                by_uri.insert(key.1, rt);
            }
        }
    }
    Ok(uris.iter().filter_map(|u| by_uri.remove(u)).collect())
}

// ---------- Thin extension trait to call Session::extended_metadata cleanly ----------

trait SessionExt {
    async fn api_extended_metadata<'a>(
        &self,
        queries: impl IntoIterator<Item = (&'a str, ExtensionKind)>,
    ) -> anyhow::Result<
        HashMap<
            spotifyapis::proto::extended_metadata::MetadataKey,
            spotifyapis::proto::extended_metadata::MetadataPayload,
        >,
    >;
}

impl SessionExt for Session {
    async fn api_extended_metadata<'a>(
        &self,
        queries: impl IntoIterator<Item = (&'a str, ExtensionKind)>,
    ) -> anyhow::Result<
        HashMap<
            spotifyapis::proto::extended_metadata::MetadataKey,
            spotifyapis::proto::extended_metadata::MetadataPayload,
        >,
    > {
        self.extended_metadata(queries).await
    }
}

async fn fetch_saved_track_uris(
    session: &Session,
    limit: usize,
) -> Result<Vec<String>, SonoraError> {
    let mut found = Vec::new();
    let mut req = PageRequest {
        username: session.username().to_string(),
        set: "collection".to_string(),
        token: String::new(),
        limit: 2000,
    };
    loop {
        let page = session.collection_page(&req).await.map_err(map_err)?;
        for item in page.items {
            if !item.is_removed && item.uri.starts_with("spotify:track:") {
                found.push(item.uri);
                if found.len() >= limit {
                    return Ok(found);
                }
            }
        }
        if page.next.is_empty() {
            break;
        }
        req.token = page.next;
    }
    Ok(found)
}

// ---------- Catalogue APIs ----------

pub(crate) fn library(data_dir: &str) -> Result<Vec<RemoteTrack>, SonoraError> {
    let account = load_account(data_dir)?;
    rt()?.block_on(async move {
        let uris = fetch_saved_track_uris(&account.session, 200).await?;
        fetch_tracks_by_uris(&account.session, &uris).await
    })
}

pub(crate) fn favorite_ids(data_dir: &str) -> Result<Vec<String>, SonoraError> {
    let account = load_account(data_dir)?;
    rt()?.block_on(async move {
        let uris = fetch_saved_track_uris(&account.session, 10_000).await?;
        Ok(uris
            .into_iter()
            .filter_map(|u| u.strip_prefix("spotify:track:").map(str::to_string))
            .collect())
    })
}

pub(crate) fn playlists(data_dir: &str) -> Result<Vec<RemotePlaylist>, SonoraError> {
    let account = load_account(data_dir)?;
    rt()?.block_on(async move {
        let username = account.session.username().to_string();
        let summary_fields = &[
            AttributeKind::Name,
            AttributeKind::OwnerUsername,
            AttributeKind::ApproximateLength,
            AttributeKind::PictureFileId,
            AttributeKind::PictureSizes,
        ];
        let projection = ListProjection {
            items: &[AttributeKind::Uri],
            referenced: summary_fields,
            ..Default::default()
        };
        let mut out = Vec::new();
        let mut seen = HashSet::new();
        let mut offset = 0i32;
        loop {
            let query = ListQuery {
                uri: format!("spotify:user:{username}:rootlist"),
                page: Some(100),
                offset,
            };
            let (mut page, _) = account
                .session
                .get_list(&query, projection)
                .await
                .map_err(map_err)?;
            let count = page.items.len() as i32;
            for entry in page.items.into_iter().filter_map(|i| i.attributes) {
                let Some(id) = entry.uri.strip_prefix("spotify:playlist:") else {
                    continue;
                };
                if !seen.insert(id.to_string()) {
                    continue;
                }
                let attrs = page
                    .meta_items
                    .remove(&entry.uri)
                    .and_then(|i| i.attributes)
                    .unwrap_or_default();
                let cover = attrs
                    .picture_sizes
                    .iter()
                    .flat_map(|s| &s.picture_size)
                    .max_by_key(|s| match s.target_name.as_str() {
                        "xlarge" => 4,
                        "large" => 3,
                        "default" => 2,
                        "small" => 1,
                        _ => 0,
                    })
                    .map(|s| s.url.clone())
                    .filter(|u| !u.is_empty())
                    .or_else(|| {
                        (!attrs.picture_file_id.is_empty())
                            .then(|| image_url(&attrs.picture_file_id))
                            .flatten()
                    });
                out.push(RemotePlaylist {
                    id: id.to_string(),
                    title: if attrs.name.is_empty() {
                        "Playlist".to_string()
                    } else {
                        attrs.name
                    },
                    subtitle: attrs.owner_username,
                    track_count: attrs.approximate_length.unwrap_or(0).max(0) as u32,
                    artwork_url: cover,
                    provider: "spotify".to_string(),
                });
            }
            if count < 100 {
                break;
            }
            offset += count;
        }
        Ok(out)
    })
}

pub(crate) fn playlist_tracks(
    data_dir: &str,
    playlist_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let account = load_account(data_dir)?;
    let playlist_id = playlist_id.to_string();
    rt()?.block_on(async move {
        let projection = ListProjection {
            items: &[AttributeKind::Uri],
            ..Default::default()
        };
        let mut uris = Vec::new();
        let mut offset = 0i32;
        loop {
            let query = ListQuery {
                uri: format!("spotify:playlist:{playlist_id}"),
                page: Some(200),
                offset,
            };
            let (page, _) = account
                .session
                .get_list(&query, projection)
                .await
                .map_err(map_err)?;
            let count = page.items.len() as i32;
            for entry in page.items.into_iter().filter_map(|i| i.attributes) {
                if entry.uri.starts_with("spotify:track:") {
                    uris.push(entry.uri);
                }
            }
            if count < 200 || uris.len() >= 1000 {
                break;
            }
            offset += count;
        }
        fetch_tracks_by_uris(&account.session, &uris).await
    })
}

pub(crate) fn album_tracks(
    data_dir: &str,
    album_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let account = load_account(data_dir)?;
    let uri = format!("spotify:album:{album_id}");
    rt()?.block_on(async move {
        let mut data = account
            .session
            .extended_metadata([(uri.as_str(), ExtensionKind::AlbumV4)])
            .await
            .map_err(map_err)?;
        let Some(payload) = data.remove(&(ExtensionKind::AlbumV4, uri.clone())) else {
            return Ok(Vec::new());
        };
        let album = payload
            .decode::<AlbumMsg>()
            .map_err(|e| SonoraError::Parse {
                reason: format!("invalid Spotify album: {e}"),
            })?;
        let uris: Vec<String> = album
            .disc
            .into_iter()
            .flat_map(|d| d.track)
            .filter_map(|t| spotifyapis::id::base62(t.gid()))
            .map(|id| format!("spotify:track:{id}"))
            .collect();
        fetch_tracks_by_uris(&account.session, &uris).await
    })
}

pub(crate) fn search_all(data_dir: &str, query: &str) -> Result<RemoteSearchResults, SonoraError> {
    let term = query.trim().to_string();
    if term.is_empty() {
        return Ok(RemoteSearchResults {
            tracks: Vec::new(),
            albums: Vec::new(),
            artists: Vec::new(),
            playlists: Vec::new(),
        });
    }
    let account = load_account(data_dir)?;
    rt()?.block_on(async move {
        let (tr_res, al_res, ar_res, pl_res) = tokio::join!(
            account.session.search(&term, SearchKind::Track, 20),
            account.session.search(&term, SearchKind::Album, 20),
            account.session.search(&term, SearchKind::Artist, 20),
            account.session.search(&term, SearchKind::Playlist, 20),
        );
        let track_uris: Vec<String> = tr_res
            .map_err(map_err)?
            .hits
            .into_iter()
            .filter(|h| h.uri.starts_with("spotify:track:"))
            .map(|h| h.uri)
            .collect();
        let tracks = fetch_tracks_by_uris(&account.session, &track_uris).await?;

        let albums = al_res
            .map(|resp| {
                resp.hits
                    .into_iter()
                    .filter_map(|hit| {
                        let a = hit.album?;
                        let release_type = match a.r#type() {
                            SearchAlbumType::Single => "Single",
                            SearchAlbumType::Compilation => "Compilation",
                            SearchAlbumType::Ep => "EP",
                            SearchAlbumType::Audiobook | SearchAlbumType::Podcast => return None,
                            _ => "Album",
                        };
                        let id = hit.uri.strip_prefix("spotify:album:")?.to_string();
                        Some(RemoteAlbum {
                            id,
                            title: hit.name,
                            artist: a.artist_names,
                            year: (a.release_year > 0).then_some(a.release_year as u32),
                            artwork_url: playlist_image(&hit.image_uri),
                            provider: "spotify".to_string(),
                            release_type: release_type.to_string(),
                        })
                    })
                    .collect()
            })
            .unwrap_or_default();

        let artists = ar_res
            .map(|resp| {
                resp.hits
                    .into_iter()
                    .filter_map(|hit| {
                        let id = hit.uri.strip_prefix("spotify:artist:")?.to_string();
                        Some(RemoteArtist {
                            id,
                            name: hit.name,
                            subtitle: String::new(),
                            artwork_url: playlist_image(&hit.image_uri),
                            provider: "spotify".to_string(),
                        })
                    })
                    .collect()
            })
            .unwrap_or_default();

        let playlists = pl_res
            .map(|resp| {
                resp.hits
                    .into_iter()
                    .filter_map(|hit| {
                        let p = hit.playlist?;
                        let id = hit.uri.strip_prefix("spotify:playlist:")?.to_string();
                        Some(RemotePlaylist {
                            id,
                            title: hit.name,
                            subtitle: p.owner_name,
                            track_count: p.number_of_tracks.max(0) as u32,
                            artwork_url: playlist_image(&hit.image_uri),
                            provider: "spotify".to_string(),
                        })
                    })
                    .collect()
            })
            .unwrap_or_default();

        Ok(RemoteSearchResults {
            tracks,
            albums,
            artists,
            playlists,
        })
    })
}

// ---------- Streaming & Local AES-128-CTR Proxy ----------

fn pick_vorbis(track: &TrackMsg, quality: &str) -> Option<(i32, [u8; 20])> {
    let choices: [i32; 3] = match quality.trim().to_ascii_lowercase().as_str() {
        "low" => [0, 1, 2],
        "normal" | "standard" => [1, 0, 2],
        _ => [2, 1, 0],
    };
    choices.into_iter().find_map(|fmt| {
        track.file.iter().find_map(|f| {
            if f.format == Some(fmt) {
                let bytes = <[u8; 20]>::try_from(f.file_id.as_deref()?).ok()?;
                Some((fmt, bytes))
            } else {
                None
            }
        })
    })
}

async fn resolve_playable(
    session: &Session,
    track_id: &str,
    quality: &str,
) -> Result<([u8; 16], i32, [u8; 20]), SonoraError> {
    let requested = format!("spotify:track:{track_id}");
    let mut data = session
        .extended_metadata([(requested.as_str(), ExtensionKind::TrackV4)])
        .await
        .map_err(map_err)?;
    let track = data
        .remove(&(ExtensionKind::TrackV4, requested))
        .ok_or_else(|| SonoraError::Parse {
            reason: "Spotify omitted track metadata".to_string(),
        })?
        .decode::<TrackMsg>()
        .map_err(|e| SonoraError::Parse {
            reason: format!("invalid Spotify track metadata: {e}"),
        })?;

    let (playable_gid, fmt, file_id) = if let Some((fmt, file)) = pick_vorbis(&track, quality) {
        (track.gid, fmt, file)
    } else {
        let alts: Vec<String> = track
            .alternative
            .iter()
            .filter_map(|t| spotifyapis::id::base62(t.gid()))
            .map(|id| format!("spotify:track:{id}"))
            .collect();
        if alts.is_empty() {
            return Err(SonoraError::Parse {
                reason: "Spotify has no playable Vorbis file for this track".to_string(),
            });
        }
        let queries: Vec<(&str, ExtensionKind)> = alts
            .iter()
            .map(|u| (u.as_str(), ExtensionKind::TrackV4))
            .collect();
        let alt_data = session.extended_metadata(queries).await.map_err(map_err)?;
        alts.into_iter()
            .find_map(|uri| {
                let msg = alt_data
                    .get(&(ExtensionKind::TrackV4, uri))?
                    .decode::<TrackMsg>()
                    .ok()?;
                let (fmt, file) = pick_vorbis(&msg, quality)?;
                Some((msg.gid, fmt, file))
            })
            .ok_or_else(|| SonoraError::Parse {
                reason: "Spotify has no playable Vorbis alternative for this track".to_string(),
            })?
    };

    let track_gid =
        <[u8; 16]>::try_from(playable_gid.as_deref().unwrap_or_default()).map_err(|_| {
            SonoraError::Parse {
                reason: "invalid Spotify track gid".to_string(),
            }
        })?;
    Ok((track_gid, fmt, file_id))
}

fn parse_content_range_total(header_val: Option<&str>) -> Option<u64> {
    let s = header_val?;
    let (_, total) = s.rsplit_once('/')?;
    total.trim().parse::<u64>().ok()
}

async fn probe_cdn(urls: &[String]) -> Result<(String, u64, Option<Bytes>), SonoraError> {
    let client = spotifyapis::media_client().map_err(map_err)?;
    let mut last_err = "no Spotify CDN URL".to_string();
    for url in urls {
        // Ask for the first 160 bytes so we get Content-Range total and ReplayGain in one round trip.
        let mut resp = match client
            .get(url)
            .header(reqwest::header::RANGE, "bytes=0-159")
            .send()
            .await
        {
            Ok(r) => r,
            Err(e) => {
                last_err = e.to_string();
                continue;
            }
        };
        if !resp.status().is_success() && resp.status() != reqwest::StatusCode::PARTIAL_CONTENT {
            last_err = format!("CDN status {}", resp.status());
            continue;
        }
        let total = if resp.status() == reqwest::StatusCode::PARTIAL_CONTENT {
            parse_content_range_total(
                resp.headers()
                    .get(reqwest::header::CONTENT_RANGE)
                    .and_then(|v| v.to_str().ok()),
            )
        } else {
            resp.content_length()
        };
        let Some(total) = total.filter(|&n| n > VORBIS_HEADER_LEN) else {
            last_err = "CDN response missing total length".to_string();
            continue;
        };
        // Cap reads at 160 bytes in case a CDN ignores Range and replies 200 OK.
        let mut head_buf = Vec::with_capacity(160);
        while head_buf.len() < 160 {
            match resp.chunk().await {
                Ok(Some(chunk)) => {
                    let take = (160 - head_buf.len()).min(chunk.len());
                    head_buf.extend_from_slice(&chunk[..take]);
                }
                _ => break,
            }
        }
        let head = (!head_buf.is_empty()).then(|| Bytes::from(head_buf));
        return Ok((url.clone(), total, head));
    }
    Err(SonoraError::Network { reason: last_err })
}

fn extract_vorbis_loudness(head: Option<&Bytes>, key: &[u8; 16]) -> (Option<f32>, Option<f32>) {
    let Some(bytes) = head else {
        return (None, None);
    };
    let start = VORBIS_GAIN_OFFSET as usize;
    let end = start + 8;
    if bytes.len() < end {
        return (None, None);
    }
    let mut buf = [0u8; 8];
    buf.copy_from_slice(&bytes[start..end]);
    let mut cipher = Cipher::new(key.into(), &MEDIA_COUNTER.into());
    cipher.seek(VORBIS_GAIN_OFFSET);
    cipher.apply_keystream(&mut buf);
    let gain = f32::from_le_bytes([buf[0], buf[1], buf[2], buf[3]]);
    let peak = f32::from_le_bytes([buf[4], buf[5], buf[6], buf[7]]);
    // Spotify stores ReplayGain track gain relative to REPLAYGAIN_LUFS (-18.0), matching sonora-core.
    let lufs = gain
        .is_finite()
        .then_some(REPLAYGAIN_LUFS - gain)
        .filter(|g| (-70.0..0.0).contains(g));
    let peak = (peak.is_finite() && peak > 0.0).then_some(peak);
    (lufs, peak)
}

async fn ensure_proxy_port() -> Result<u16, SonoraError> {
    let cell = PROXY_PORT.get_or_init(tokio::sync::OnceCell::new);
    cell.get_or_try_init(|| async {
        let listener =
            TcpListener::bind("127.0.0.1:0")
                .await
                .map_err(|e| SonoraError::Network {
                    reason: format!("cannot bind Spotify stream proxy: {e}"),
                })?;
        let port = listener
            .local_addr()
            .map_err(|e| SonoraError::Network {
                reason: format!("cannot read Spotify proxy port: {e}"),
            })?
            .port();
        tokio::spawn(async move {
            loop {
                match listener.accept().await {
                    Ok((socket, _)) => {
                        tokio::spawn(async move {
                            let _ = handle_proxy_conn(socket).await;
                        });
                    }
                    Err(err) => {
                        log::warn!("spotify proxy accept error: {err}");
                        tokio::time::sleep(Duration::from_millis(50)).await;
                    }
                }
            }
        });
        Ok(port)
    })
    .await
    .copied()
}

pub(crate) fn stream(
    data_dir: &str,
    track_id: &str,
    quality: &str,
) -> Result<StreamInfo, SonoraError> {
    let account = load_account(data_dir)?;
    let track_id = track_id.to_string();
    let quality = quality.to_string();
    rt()?.block_on(async move {
        let (track_gid, format, file_bytes) =
            resolve_playable(&account.session, &track_id, &quality).await?;
        let mut file_id = String::with_capacity(40);
        append_hex(&mut file_id, &file_bytes);

        let (key_res, urls_res) = tokio::join!(
            account.audio_keys.get(track_gid, file_bytes),
            account.session.audio_urls(&file_id),
        );
        let key = key_res.map_err(map_err)?;
        let urls = urls_res.map_err(map_err)?;
        if urls.is_empty() {
            return Err(SonoraError::Network {
                reason: "Spotify returned no CDN URLs".to_string(),
            });
        }
        let (working_url, total_raw, head) = probe_cdn(&urls).await?;
        let mut ordered_urls = Vec::with_capacity(urls.len());
        ordered_urls.push(working_url.clone());
        ordered_urls.extend(urls.into_iter().filter(|u| u != &working_url));
        let header_len = if matches!(format, 0..=2) {
            VORBIS_HEADER_LEN
        } else {
            0
        };
        let (loudness_lufs, loudness_peak) = if header_len > 0 {
            extract_vorbis_loudness(head.as_ref(), &key)
        } else {
            (None, None)
        };

        let port = ensure_proxy_port().await?;
        let token = random_token();
        let order = STREAM_SEQ.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
        let entry = Arc::new(StreamEntry {
            account,
            file_id,
            urls: ordered_urls,
            total_raw,
            header_len,
            key,
            order,
        });
        {
            let mut map = streams_map().write().await;
            map.insert(token.clone(), entry);
            if map.len() > MAX_CACHED_STREAMS {
                if let Some(oldest_key) = map
                    .iter()
                    .min_by_key(|(_, v)| v.order)
                    .map(|(k, _)| k.clone())
                {
                    map.remove(&oldest_key);
                }
            }
        }

        let _ = SystemTime::now().duration_since(UNIX_EPOCH);
        Ok(StreamInfo {
            url: format!("http://127.0.0.1:{port}/spotify/{token}"),
            headers: HashMap::new(),
            mime_type: Some("audio/ogg".to_string()),
            loudness_lufs,
            loudness_peak,
        })
    })
}

fn parse_range(header: Option<&str>, total: u64) -> Option<(u64, u64, bool)> {
    if total == 0 {
        return None;
    }
    let Some(raw) = header else {
        return Some((0, total - 1, false));
    };
    let spec = raw.trim().strip_prefix("bytes=")?;
    let (start_s, end_s) = spec.split_once('-')?;
    let (start, end) = if start_s.is_empty() {
        let suffix = end_s.trim().parse::<u64>().ok()?;
        if suffix == 0 {
            return None;
        }
        (total.saturating_sub(suffix), total - 1)
    } else {
        let s = start_s.trim().parse::<u64>().ok()?;
        let e = if end_s.trim().is_empty() {
            total - 1
        } else {
            end_s.trim().parse::<u64>().ok()?.min(total - 1)
        };
        (s, e)
    };
    if start >= total || start > end {
        return None;
    }
    Some((start, end, true))
}

async fn open_cdn_range(
    entry: &StreamEntry,
    raw_start: u64,
    raw_end: u64,
) -> anyhow::Result<reqwest::Response> {
    let client = spotifyapis::media_client()?;
    let range_hdr = format!("bytes={raw_start}-{raw_end}");
    for attempt in 0..2 {
        let urls = if attempt == 0 {
            entry.urls.clone()
        } else {
            entry.account.session.audio_urls(&entry.file_id).await?
        };
        for url in &urls {
            let Ok(resp) = client
                .get(url)
                .header(reqwest::header::RANGE, &range_hdr)
                .send()
                .await
            else {
                continue;
            };
            if resp.status() == reqwest::StatusCode::PARTIAL_CONTENT || resp.status().is_success() {
                return Ok(resp);
            }
        }
    }
    anyhow::bail!("failed to fetch Spotify audio range {raw_start}-{raw_end}")
}

async fn handle_proxy_conn(socket: TcpStream) -> anyhow::Result<()> {
    let (reader, mut writer) = socket.into_split();
    let mut reader = BufReader::new(reader);
    let mut request_line = String::new();
    if (&mut reader)
        .take(HEADER_READ_LIMIT)
        .read_line(&mut request_line)
        .await?
        == 0
    {
        return Ok(());
    }
    let mut parts = request_line.split_whitespace();
    let method = parts.next().unwrap_or("");
    let path = parts.next().unwrap_or("");

    let mut range_header: Option<String> = None;
    loop {
        let mut line = String::new();
        let n = (&mut reader)
            .take(HEADER_READ_LIMIT)
            .read_line(&mut line)
            .await?;
        if n == 0 || line == "\r\n" || line == "\n" {
            break;
        }
        if let Some((k, v)) = line.split_once(':')
            && k.trim().eq_ignore_ascii_case("range")
        {
            range_header = Some(v.trim().to_string());
        }
    }

    if !matches!(method, "GET" | "HEAD") {
        let _ = writer
            .write_all(b"HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
            .await;
        return Ok(());
    }
    let Some(token) = path.strip_prefix("/spotify/") else {
        let _ = writer
            .write_all(b"HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
            .await;
        return Ok(());
    };
    let token = token.split('?').next().unwrap_or(token);
    let entry = { streams_map().read().await.get(token).cloned() };
    let Some(entry) = entry else {
        let _ = writer
            .write_all(b"HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
            .await;
        return Ok(());
    };

    let logical_total = entry.total_raw.saturating_sub(entry.header_len);
    let Some((start, end, is_partial)) = parse_range(range_header.as_deref(), logical_total) else {
        let resp = format!(
            "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */{logical_total}\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        );
        let _ = writer.write_all(resp.as_bytes()).await;
        return Ok(());
    };

    let content_len = end - start + 1;
    let headers = if is_partial {
        format!(
            "HTTP/1.1 206 Partial Content\r\nContent-Type: audio/ogg\r\nAccept-Ranges: bytes\r\nContent-Range: bytes {start}-{end}/{logical_total}\r\nContent-Length: {content_len}\r\nConnection: close\r\n\r\n"
        )
    } else {
        format!(
            "HTTP/1.1 200 OK\r\nContent-Type: audio/ogg\r\nAccept-Ranges: bytes\r\nContent-Length: {content_len}\r\nConnection: close\r\n\r\n"
        )
    };
    writer.write_all(headers.as_bytes()).await?;
    if method == "HEAD" {
        writer.flush().await?;
        return Ok(());
    }

    // Stream in bounded CDN range requests so seeks and long tracks stay snappy and resilient.
    let mut cursor = start;
    while cursor <= end {
        let chunk_end = (cursor + STREAM_CHUNK_SIZE as u64 - 1).min(end);
        let raw_start = cursor + entry.header_len;
        let raw_end = chunk_end + entry.header_len;
        let mut resp = open_cdn_range(&entry, raw_start, raw_end).await?;
        let mut cipher = Cipher::new(&entry.key.into(), &MEDIA_COUNTER.into());
        cipher.seek(raw_start);
        let mut skipped = 0u64;
        let expected_skip = if resp.status() == reqwest::StatusCode::OK {
            raw_start
        } else {
            0
        };
        // If the CDN ignored Range (200 OK), stream the rest in one pass instead of re-fetching from 0.
        let mut remaining = if resp.status() == reqwest::StatusCode::OK {
            end - cursor + 1
        } else {
            chunk_end - cursor + 1
        };
        while remaining > 0 {
            let Some(chunk) = resp.chunk().await? else {
                break;
            };
            let mut slice = chunk.as_ref();
            if skipped < expected_skip {
                let drop_n = ((expected_skip - skipped) as usize).min(slice.len());
                skipped += drop_n as u64;
                slice = &slice[drop_n..];
                if slice.is_empty() {
                    continue;
                }
            }
            let take = (remaining as usize).min(slice.len());
            let mut buf = slice[..take].to_vec();
            cipher.apply_keystream(&mut buf);
            writer.write_all(&buf).await?;
            remaining -= take as u64;
            cursor += take as u64;
        }
        if remaining > 0 {
            anyhow::bail!("unexpected EOF from Spotify CDN");
        }
    }
    writer.flush().await?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parse_range_handles_standard_cases() {
        assert_eq!(parse_range(None, 100), Some((0, 99, false)));
        assert_eq!(parse_range(Some("bytes=0-9"), 100), Some((0, 9, true)));
        assert_eq!(parse_range(Some("bytes=50-"), 100), Some((50, 99, true)));
        assert_eq!(parse_range(Some("bytes=-10"), 100), Some((90, 99, true)));
        assert_eq!(parse_range(Some("bytes=100-"), 100), None);
        assert_eq!(parse_range(Some("bytes=20-10"), 100), None);
    }

    #[test]
    fn extract_vorbis_loudness_decrypts_gain_and_peak() {
        let key = [0x42u8; 16];
        let mut raw = vec![0u8; 160];
        let gain_db: f32 = -6.5;
        let peak_val: f32 = 0.92;
        let mut plain = [0u8; 8];
        plain[..4].copy_from_slice(&gain_db.to_le_bytes());
        plain[4..].copy_from_slice(&peak_val.to_le_bytes());
        let mut cipher = Cipher::new(&key.into(), &MEDIA_COUNTER.into());
        cipher.seek(VORBIS_GAIN_OFFSET);
        cipher.apply_keystream(&mut plain);
        raw[144..152].copy_from_slice(&plain);
        let head = Bytes::from(raw);
        let (lufs, peak) = extract_vorbis_loudness(Some(&head), &key);
        assert!((lufs.unwrap() - (-11.5)).abs() < 0.01);
        assert!((peak.unwrap() - 0.92).abs() < 0.01);
    }
}
