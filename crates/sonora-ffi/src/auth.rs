use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, OnceLock};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use rusqlite::{OptionalExtension as _, params};
use serde::{Deserialize, Serialize};
use serde_json::Value;

const SESSION_KEY_PREFIX: &str = "provider_session:";
const ACCOUNTS_KEY_PREFIX: &str = "provider_accounts:";
const PLEX_CLIENT_ID_KEY: &str = "plex_client_id";

const YOUTUBE_PROOF: &[&str] = &["SAPISID", "__Secure-3PAPISID"];
const APPLE_PROOF: &str = "media-user-token";

pub(crate) const SPOTIFY_CLIENT_ID: &str = "65b708073fc0480ea92a077233ca87bd";
pub(crate) const SPOTIFY_TOKEN_URL: &str = "https://accounts.spotify.com/api/token";

const TIDAL_DEVICE_URL: &str = "https://auth.tidal.com/v1/oauth2/device_authorization";
pub(crate) const TIDAL_TOKEN_URL: &str = "https://auth.tidal.com/v1/oauth2/token";
pub(crate) const TIDAL_DEVICE_CLIENT_ID: &str = "fX2JxdmntZWK0ixT";
pub(crate) const TIDAL_DEVICE_CLIENT_SECRET: &str = "1Nn9AfDAjxrgJFJbKNWLeAyKGVGmINuXPPLHVXAvxAg=";
pub(crate) const TIDAL_APP_CLIENT_ID: &str = "6BDSRdpK9hqEBTgU";
pub(crate) const TIDAL_APP_CLIENT_SECRET: &str = "xeuPmY7nbpZ9IIbLAcQ93shka1VNheUAqN6IcszjTG8=";
pub(crate) const TIDAL_SCOPE: &str = "r_usr w_usr w_sub";

pub(crate) const PLEX_API: &str = "https://plex.tv/api/v2";
const PLEX_AUTH_URL: &str = "https://app.plex.tv/auth";
pub(crate) const PLEX_PRODUCT: &str = "Sonora";

const JELLYFIN_CLIENT: &str = "Sonora";

static SEQ: AtomicU64 = AtomicU64::new(1);
static HTTP_CLIENT: OnceLock<Option<reqwest::blocking::Client>> = OnceLock::new();

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ProviderSessionSummary {
    pub provider: String,
    pub account_label: Option<String>,
    pub account_detail: Option<String>,
    pub avatar_url: Option<String>,
    pub is_guest: bool,
    pub updated_at: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ProviderAccountSummary {
    pub account_id: String,
    pub provider: String,
    pub account_label: Option<String>,
    pub account_detail: Option<String>,
    pub avatar_url: Option<String>,
    pub is_active: bool,
    pub updated_at: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct AuthStartChallenge {
    pub ok: bool,
    pub auth_url: String,
    pub code: String,
    pub poll_id: String,
    pub interval_secs: u64,
    pub error: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct AuthActionResult {
    pub ok: bool,
    pub pending: bool,
    pub account_label: Option<String>,
    pub error: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct YoutubeAccountOption {
    pub authuser: u32,
    pub page_id: Option<String>,
    pub name: String,
    pub detail: Option<String>,
    pub avatar_url: Option<String>,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(tag = "kind", rename_all = "lowercase")]
pub(crate) enum StoredSession {
    Youtube {
        cookies: String,
        #[serde(default)]
        authuser: usize,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        page_id: Option<String>,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        account_name: Option<String>,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        account_detail: Option<String>,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        avatar_url: Option<String>,
        #[serde(default, skip_serializing_if = "std::ops::Not::not")]
        guest: bool,
    },
    Apple {
        user_token: String,
    },
    Deezer {
        arl: String,
    },
    Spotify {
        access_token: String,
        refresh_token: String,
        expires_at: u64,
    },
    Tidal {
        access_token: String,
        refresh_token: String,
        expires_at: u64,
        user_id: String,
        country_code: String,
        lane: String,
    },
    Plex {
        token: String,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        username: Option<String>,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        account_detail: Option<String>,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        avatar_url: Option<String>,
    },
    Jellyfin {
        server: String,
        user_id: String,
        username: String,
        token: String,
        device_id: String,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        avatar_url: Option<String>,
    },
    Subsonic {
        server: String,
        username: String,
        token: String,
        salt: String,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        password: Option<String>,
        #[serde(default, skip_serializing_if = "Vec::is_empty")]
        music_folder_ids: Vec<String>,
    },
    SoundCloud {
        cookies: String,
        oauth_token: String,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        datadome: Option<String>,
        user_id: u64,
        username: String,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        avatar_url: Option<String>,
    },
}

#[derive(Clone, Debug, Serialize, Deserialize)]
struct SavedAccountRecord {
    id: String,
    updated_at: i64,
    session: StoredSession,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
struct StoredRecord {
    updated_at: i64,
    session: StoredSession,
}

impl StoredSession {
    pub(crate) fn account_id(&self) -> String {
        match self {
            Self::Youtube {
                authuser,
                page_id,
                account_detail,
                account_name,
                guest,
                ..
            } => {
                if *guest {
                    return "youtube:guest".to_string();
                }
                let tag = page_id
                    .as_deref()
                    .or(account_detail.as_deref())
                    .or(account_name.as_deref())
                    .unwrap_or("default");
                format!("youtube:{authuser}:{tag}")
            }
            Self::Apple { user_token } => {
                let prefix: String = user_token.chars().take(12).collect();
                format!("apple:{prefix}")
            }
            Self::Deezer { arl } => {
                let prefix: String = arl.chars().take(12).collect();
                format!("deezer:{prefix}")
            }
            Self::Spotify { refresh_token, .. } => {
                let prefix: String = refresh_token.chars().take(12).collect();
                format!("spotify:{prefix}")
            }
            Self::Tidal { user_id, .. } => format!("tidal:{user_id}"),
            Self::Plex {
                username, token, ..
            } => {
                let tag = username
                    .as_deref()
                    .filter(|s| !s.is_empty())
                    .map(str::to_string)
                    .unwrap_or_else(|| token.chars().take(12).collect());
                format!("plex:{tag}")
            }
            Self::Jellyfin {
                server, user_id, ..
            } => format!("jellyfin:{server}|{user_id}"),
            Self::Subsonic {
                server, username, ..
            } => format!("subsonic:{server}|{username}"),
            Self::SoundCloud { user_id, .. } => format!("soundcloud:{user_id}"),
        }
    }

    fn account_label(&self) -> Option<String> {
        match self {
            Self::Youtube {
                account_name,
                guest,
                ..
            } => account_name
                .clone()
                .filter(|s| !s.is_empty())
                .or_else(|| (*guest).then(|| "Guest".to_string())),
            Self::Plex { username, .. } => username.clone().filter(|s| !s.is_empty()),
            Self::Jellyfin { username, .. } => (!username.is_empty()).then(|| username.clone()),
            Self::Subsonic { username, .. } => (!username.is_empty()).then(|| username.clone()),
            Self::SoundCloud { username, .. } => (!username.is_empty()).then(|| username.clone()),
            Self::Tidal { user_id, .. } => (!user_id.is_empty()).then(|| format!("TIDAL #{user_id}")),
            _ => None,
        }
    }

    fn account_detail(&self) -> Option<String> {
        match self {
            Self::Youtube { account_detail, .. } => account_detail.clone().filter(|s| !s.is_empty()),
            Self::Plex { account_detail, .. } => account_detail.clone().filter(|s| !s.is_empty()),
            Self::Jellyfin { server, .. } => (!server.is_empty()).then(|| server.clone()),
            Self::Subsonic { server, .. } => (!server.is_empty()).then(|| server.clone()),
            Self::Tidal { country_code, .. } => (!country_code.is_empty()).then(|| country_code.clone()),
            _ => None,
        }
    }

    fn avatar_url(&self) -> Option<String> {
        match self {
            Self::Youtube { avatar_url, .. } => avatar_url.clone().filter(|s| !s.is_empty()),
            Self::Plex { avatar_url, .. } => avatar_url.clone().filter(|s| !s.is_empty()),
            Self::Jellyfin { avatar_url, .. } => avatar_url.clone().filter(|s| !s.is_empty()),
            Self::SoundCloud { avatar_url, .. } => avatar_url.clone().filter(|s| !s.is_empty()),
            _ => None,
        }
    }

    fn summary(&self, provider: &str, updated_at: i64) -> ProviderSessionSummary {
        ProviderSessionSummary {
            provider: provider.to_string(),
            account_label: self.account_label(),
            account_detail: self.account_detail(),
            avatar_url: self.avatar_url(),
            is_guest: matches!(self, Self::Youtube { guest: true, .. }),
            updated_at,
        }
    }
}

fn ok_result(account_label: Option<String>) -> AuthActionResult {
    AuthActionResult {
        ok: true,
        pending: false,
        account_label,
        error: None,
    }
}

fn pending_result() -> AuthActionResult {
    AuthActionResult {
        ok: false,
        pending: true,
        account_label: None,
        error: None,
    }
}

fn err_result(msg: impl Into<String>) -> AuthActionResult {
    AuthActionResult {
        ok: false,
        pending: false,
        account_label: None,
        error: Some(msg.into()),
    }
}

pub(crate) fn now_secs() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

fn random_hex_128() -> String {
    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(0);
    let seq = SEQ.fetch_add(1, Ordering::Relaxed) as u128;
    let hi = (nanos as u64)
        .wrapping_mul(0x9E37_79B9_7F4A_7C15)
        .rotate_left(17)
        ^ (seq as u64).wrapping_mul(0xBF58_476D_1CE4_E5B9);
    let lo = ((nanos >> 64) as u64)
        .wrapping_add(seq as u64)
        .wrapping_mul(0x94D0_49BB_1331_11EB)
        .rotate_right(13);
    format!("{hi:016x}{lo:016x}")
}

pub(crate) fn http_client() -> Result<&'static reqwest::blocking::Client, String> {
    HTTP_CLIENT
        .get_or_init(|| {
            let _ = rustls::crypto::ring::default_provider().install_default();
            let mut roots = rustls::RootCertStore::empty();
            roots.extend(webpki_roots::TLS_SERVER_ROOTS.iter().cloned());
            let mut tls = rustls::ClientConfig::builder_with_provider(Arc::new(
                rustls::crypto::ring::default_provider(),
            ))
            .with_safe_default_protocol_versions()
            .ok()?
            .with_root_certificates(roots)
            .with_no_client_auth();
            tls.alpn_protocols = vec![b"h2".to_vec(), b"http/1.1".to_vec()];

            reqwest::blocking::Client::builder()
                .use_preconfigured_tls(tls)
                .connect_timeout(Duration::from_secs(6))
                .timeout(Duration::from_secs(20))
                .build()
                .ok()
        })
        .as_ref()
        .ok_or_else(|| "cannot build HTTP client".to_string())
}

fn session_key(provider: &str) -> String {
    format!("{SESSION_KEY_PREFIX}{provider}")
}

fn accounts_key(provider: &str) -> String {
    format!("{ACCOUNTS_KEY_PREFIX}{provider}")
}

fn load_saved_accounts(conn: &rusqlite::Connection, provider: &str) -> Vec<SavedAccountRecord> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM app_state WHERE key = ?1",
            params![accounts_key(provider)],
            |row| row.get(0),
        )
        .optional()
        .ok()
        .flatten();
    raw.and_then(|j| serde_json::from_str::<Vec<SavedAccountRecord>>(&j).ok())
        .unwrap_or_default()
}

fn store_saved_accounts(
    conn: &rusqlite::Connection,
    provider: &str,
    accounts: &[SavedAccountRecord],
) -> Result<(), String> {
    if accounts.is_empty() {
        let _ = conn.execute(
            "DELETE FROM app_state WHERE key = ?1",
            params![accounts_key(provider)],
        );
        return Ok(());
    }
    let json = serde_json::to_string(accounts).map_err(|e| format!("serialize error: {e}"))?;
    conn.execute(
        "INSERT INTO app_state (key, value) VALUES (?1, ?2)
         ON CONFLICT(key) DO UPDATE SET value = excluded.value",
        params![accounts_key(provider), json],
    )
    .map_err(|e| format!("SQLite write error: {e}"))?;
    Ok(())
}

pub(crate) fn save_session(data_dir: &str, provider: &str, session: StoredSession) -> Result<(), String> {
    let conn = crate::open_database(data_dir)?;
    let ts = now_secs();
    let acc_id = session.account_id();
    let mut accounts = load_saved_accounts(&conn, provider);
    if accounts.is_empty()
        && let Ok(Some(prev_json)) = conn
            .query_row(
                "SELECT value FROM app_state WHERE key = ?1",
                params![session_key(provider)],
                |row| row.get::<_, String>(0),
            )
            .optional()
        && let Ok(prev_rec) = serde_json::from_str::<StoredRecord>(&prev_json)
    {
        let prev_id = prev_rec.session.account_id();
        if prev_id != acc_id {
            accounts.push(SavedAccountRecord {
                id: prev_id,
                updated_at: prev_rec.updated_at,
                session: prev_rec.session,
            });
        }
    }
    if let Some(existing) = accounts.iter_mut().find(|a| a.id == acc_id) {
        existing.updated_at = ts;
        existing.session = session.clone();
    } else {
        accounts.push(SavedAccountRecord {
            id: acc_id,
            updated_at: ts,
            session: session.clone(),
        });
    }
    store_saved_accounts(&conn, provider, &accounts)?;

    let record = StoredRecord {
        updated_at: ts,
        session,
    };
    let json = serde_json::to_string(&record).map_err(|e| format!("serialize error: {e}"))?;
    conn.execute(
        "INSERT INTO app_state (key, value) VALUES (?1, ?2)
         ON CONFLICT(key) DO UPDATE SET value = excluded.value",
        params![session_key(provider), json],
    )
    .map_err(|e| format!("SQLite write error: {e}"))?;
    Ok(())
}

pub(crate) fn get_signed_in_providers_impl(data_dir: &str) -> Vec<ProviderSessionSummary> {
    let Ok(conn) = crate::open_database(data_dir) else {
        return Vec::new();
    };
    let Ok(mut stmt) =
        conn.prepare("SELECT key, value FROM app_state WHERE key LIKE ?1 ORDER BY key ASC")
    else {
        return Vec::new();
    };
    let pattern = format!("{SESSION_KEY_PREFIX}%");
    let Ok(rows) = stmt.query_map(params![pattern], |row| {
        Ok((row.get::<_, String>(0)?, row.get::<_, String>(1)?))
    }) else {
        return Vec::new();
    };
    let mut out = Vec::new();
    for row in rows.flatten() {
        let (key, val) = row;
        let Some(provider) = key.strip_prefix(SESSION_KEY_PREFIX) else {
            continue;
        };
        let Ok(record) = serde_json::from_str::<StoredRecord>(&val) else {
            continue;
        };
        out.push(record.session.summary(provider, record.updated_at));
    }
    out
}


pub(crate) fn load_session(data_dir: &str, provider: &str) -> Option<StoredSession> {
    let conn = crate::open_database(data_dir).ok()?;
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM app_state WHERE key = ?1",
            params![session_key(provider)],
            |row| row.get(0),
        )
        .optional()
        .ok()
        .flatten();
    raw.and_then(|json| serde_json::from_str::<StoredRecord>(&json).ok())
        .map(|rec| rec.session)
}

pub(crate) fn has_provider_session_impl(data_dir: &str, provider: &str) -> bool {
    let Ok(conn) = crate::open_database(data_dir) else {
        return false;
    };
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM app_state WHERE key = ?1",
            params![session_key(provider)],
            |row| row.get(0),
        )
        .optional()
        .ok()
        .flatten();
    raw.and_then(|json| serde_json::from_str::<StoredRecord>(&json).ok())
        .is_some()
}

pub(crate) fn delete_provider_session_impl(data_dir: &str, provider: &str) -> bool {
    if provider == "spotify" {
        crate::spotify::forget_session(data_dir);
    }
    let Ok(conn) = crate::open_database(data_dir) else {
        return false;
    };
    let _ = conn.execute(
        "DELETE FROM app_state WHERE key = ?1",
        params![accounts_key(provider)],
    );
    conn.execute(
        "DELETE FROM app_state WHERE key = ?1",
        params![session_key(provider)],
    )
    .is_ok()
}

pub(crate) fn list_provider_accounts_impl(
    data_dir: &str,
    provider: &str,
) -> Vec<ProviderAccountSummary> {
    let Ok(conn) = crate::open_database(data_dir) else {
        return Vec::new();
    };
    let active_rec: Option<StoredRecord> = conn
        .query_row(
            "SELECT value FROM app_state WHERE key = ?1",
            params![session_key(provider)],
            |row| row.get::<_, String>(0),
        )
        .optional()
        .ok()
        .flatten()
        .and_then(|j| serde_json::from_str::<StoredRecord>(&j).ok());
    let active_id = active_rec.as_ref().map(|r| r.session.account_id());
    let mut accounts = load_saved_accounts(&conn, provider);
    if accounts.is_empty()
        && let Some(rec) = active_rec
    {
        accounts.push(SavedAccountRecord {
            id: rec.session.account_id(),
            updated_at: rec.updated_at,
            session: rec.session,
        });
        let _ = store_saved_accounts(&conn, provider, &accounts);
    }
    accounts
        .into_iter()
        .map(|rec| ProviderAccountSummary {
            is_active: active_id.as_deref() == Some(rec.id.as_str()),
            account_id: rec.id,
            provider: provider.to_string(),
            account_label: rec.session.account_label(),
            account_detail: rec.session.account_detail(),
            avatar_url: rec.session.avatar_url(),
            updated_at: rec.updated_at,
        })
        .collect()
}

pub(crate) fn switch_provider_account_impl(
    data_dir: &str,
    provider: &str,
    account_id: &str,
) -> bool {
    let Ok(conn) = crate::open_database(data_dir) else {
        return false;
    };
    let accounts = load_saved_accounts(&conn, provider);
    let Some(found) = accounts.into_iter().find(|a| a.id == account_id) else {
        return false;
    };
    let record = StoredRecord {
        updated_at: now_secs(),
        session: found.session,
    };
    let Ok(json) = serde_json::to_string(&record) else {
        return false;
    };
    conn.execute(
        "INSERT INTO app_state (key, value) VALUES (?1, ?2)
         ON CONFLICT(key) DO UPDATE SET value = excluded.value",
        params![session_key(provider), json],
    )
    .is_ok()
}

pub(crate) fn remove_provider_account_impl(
    data_dir: &str,
    provider: &str,
    account_id: &str,
) -> bool {
    let Ok(conn) = crate::open_database(data_dir) else {
        return false;
    };
    let active_id = load_session(data_dir, provider).map(|s| s.account_id());
    let mut accounts = load_saved_accounts(&conn, provider);
    let before = accounts.len();
    accounts.retain(|a| a.id != account_id);
    if accounts.len() == before && active_id.as_deref() != Some(account_id) {
        return false;
    }
    if store_saved_accounts(&conn, provider, &accounts).is_err() {
        return false;
    }
    if active_id.as_deref() == Some(account_id) {
        if let Some(next) = accounts.first() {
            let record = StoredRecord {
                updated_at: now_secs(),
                session: next.session.clone(),
            };
            if let Ok(json) = serde_json::to_string(&record) {
                let _ = conn.execute(
                    "INSERT INTO app_state (key, value) VALUES (?1, ?2)
                     ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                    params![session_key(provider), json],
                );
            }
        } else {
            let _ = conn.execute(
                "DELETE FROM app_state WHERE key = ?1",
                params![session_key(provider)],
            );
        }
    }
    true
}

pub(crate) fn get_subsonic_music_folders_impl(data_dir: &str) -> Vec<String> {
    match load_session(data_dir, "subsonic") {
        Some(StoredSession::Subsonic {
            music_folder_ids, ..
        }) => music_folder_ids,
        _ => Vec::new(),
    }
}

pub(crate) fn set_subsonic_music_folders_impl(data_dir: &str, folder_ids: Vec<String>) -> bool {
    let Some(StoredSession::Subsonic {
        server,
        username,
        token,
        salt,
        password,
        ..
    }) = load_session(data_dir, "subsonic")
    else {
        return false;
    };
    let cleaned: Vec<String> = folder_ids
        .into_iter()
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty())
        .collect();
    save_session(
        data_dir,
        "subsonic",
        StoredSession::Subsonic {
            server,
            username,
            token,
            salt,
            password,
            music_folder_ids: cleaned,
        },
    )
    .is_ok()
}

/// Mirrors `crates/youtube/src/auth.rs`: normalizes a `Cookie` header to `name=value` pairs
/// joined by `; ` and rejects headers without non-empty `SAPISID` or `__Secure-3PAPISID`.
pub(crate) fn extract_youtube_cookies(input: &str) -> Result<String, String> {
    let pairs: Vec<&str> = input
        .split(';')
        .map(str::trim)
        .filter(|pair| pair.contains('=') && !pair.contains(char::is_whitespace))
        .collect();
    let signed_in = pairs
        .iter()
        .filter_map(|pair| pair.split_once('='))
        .any(|(name, value)| !value.is_empty() && YOUTUBE_PROOF.contains(&name));
    if !signed_in {
        return Err("missing SAPISID or __Secure-3PAPISID cookie".to_string());
    }
    Ok(pairs.join("; "))
}

/// Mirrors `crates/apple/src/auth.rs`: extracts ONLY the `media-user-token` cookie value.
fn extract_apple_user_token(input: &str) -> Result<String, String> {
    let input = input.trim();
    if input.contains(';') {
        let found = input
            .split(';')
            .map(str::trim)
            .filter_map(|pair| pair.split_once('='))
            .map(|(name, value)| (name.trim(), value.trim()))
            .find(|(name, _)| *name == APPLE_PROOF)
            .map(|(_, value)| value);
        return match found {
            Some(token) if !token.is_empty() => Ok(token.to_string()),
            _ => Err("missing media-user-token cookie".to_string()),
        };
    }
    let token = match input.split_once('=') {
        Some((name, value)) if name.trim() == APPLE_PROOF => value.trim(),
        _ => input,
    };
    if token.is_empty() {
        return Err("empty media-user-token".to_string());
    }
    Ok(token.to_string())
}

/// Mirrors `crates/deezer/src/auth.rs`: extracts ONLY the `arl` hex cookie (>= 32 chars).
fn extract_deezer_arl(input: &str) -> Result<String, String> {
    let valid = |v: &str| v.len() >= 32 && v.bytes().all(|b| b.is_ascii_hexdigit());
    let trimmed = input.trim();
    for pair in trimmed.split(';') {
        let pair = pair.trim();
        if let Some((name, value)) = pair.split_once('=')
            && name.trim() == "arl"
        {
            let value = value.trim();
            if valid(value) {
                return Ok(value.to_string());
            }
            return Err("invalid deezer arl cookie".to_string());
        }
    }
    if valid(trimmed) {
        return Ok(trimmed.to_string());
    }
    Err("missing deezer arl cookie".to_string())
}

pub(crate) fn save_cookie_provider_session_impl(
    data_dir: &str,
    provider: &str,
    raw_cookies: &str,
) -> AuthActionResult {
    let session = match provider {
        "youtube" => return save_youtube_session_impl(data_dir, raw_cookies, 0, None, None, None, None),
        "apple" => match extract_apple_user_token(raw_cookies) {
            Ok(user_token) => StoredSession::Apple { user_token },
            Err(e) => return err_result(e),
        },
        "deezer" => match extract_deezer_arl(raw_cookies) {
            Ok(arl) => StoredSession::Deezer { arl },
            Err(e) => return err_result(e),
        },
        "soundcloud" => {
            let (cookies, oauth_token, datadome) =
                match crate::soundcloud::extract_soundcloud_cookies(raw_cookies) {
                    Ok(v) => v,
                    Err(e) => return err_result(e),
                };
            let (user_id, username, avatar_url) = match crate::soundcloud::fetch_soundcloud_me(
                data_dir,
                &cookies,
                &oauth_token,
                datadome.as_deref(),
            ) {
                Ok(v) => v,
                Err(e) => return err_result(e),
            };
            StoredSession::SoundCloud {
                cookies,
                oauth_token,
                datadome,
                user_id,
                username,
                avatar_url,
            }
        }
        _ => return err_result(format!("unsupported cookie provider: {provider}")),
    };
    let label = session.account_label();
    match save_session(data_dir, provider, session) {
        Ok(()) => ok_result(label),
        Err(e) => err_result(e),
    }
}

pub(crate) fn save_youtube_session_impl(
    data_dir: &str,
    raw_cookies: &str,
    authuser: u32,
    page_id: Option<String>,
    account_name: Option<String>,
    account_detail: Option<String>,
    avatar_url: Option<String>,
) -> AuthActionResult {
    let cookies = match extract_youtube_cookies(raw_cookies) {
        Ok(c) => c,
        Err(e) => return err_result(e),
    };
    let clean_page_id = page_id
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());
    let mut clean_name = account_name
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());
    let mut clean_detail = account_detail
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());
    let mut clean_avatar = avatar_url
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());
    if (clean_name.is_none() || clean_detail.is_none() || clean_avatar.is_none())
        && let Some((fetched_name, fetched_detail, fetched_avatar)) =
            crate::provider::fetch_youtube_account_profile(
                &cookies,
                authuser as usize,
                clean_page_id.as_deref(),
            )
    {
        if clean_name.is_none() {
            clean_name = Some(fetched_name);
        }
        if clean_detail.is_none() {
            clean_detail = fetched_detail;
        }
        if clean_avatar.is_none() {
            clean_avatar = fetched_avatar;
        }
    }
    let session = StoredSession::Youtube {
        cookies,
        authuser: authuser as usize,
        page_id: clean_page_id,
        account_name: clean_name,
        account_detail: clean_detail,
        avatar_url: clean_avatar,
        guest: false,
    };
    let label = session.account_label();
    match save_session(data_dir, "youtube", session) {
        Ok(()) => ok_result(label),
        Err(e) => err_result(e),
    }
}

pub(crate) fn save_youtube_guest_session_impl(data_dir: &str) -> AuthActionResult {
    let session = StoredSession::Youtube {
        cookies: String::new(),
        authuser: 0,
        page_id: None,
        account_name: Some("Guest".to_string()),
        account_detail: None,
        avatar_url: None,
        guest: true,
    };
    let label = session.account_label();
    match save_session(data_dir, "youtube", session) {
        Ok(()) => ok_result(label),
        Err(e) => err_result(e),
    }
}

pub(crate) fn refresh_provider_profile_impl(
    data_dir: &str,
    provider: &str,
) -> Option<ProviderSessionSummary> {
    let session = load_session(data_dir, provider)?;
    match session {
        StoredSession::Youtube {
            cookies,
            authuser,
            page_id,
            account_name,
            account_detail,
            avatar_url,
            guest,
        } => {
            if guest || (account_name.is_some() && account_detail.is_some() && avatar_url.is_some()) {
                return Some(
                    StoredSession::Youtube {
                        cookies,
                        authuser,
                        page_id,
                        account_name,
                        account_detail,
                        avatar_url,
                        guest,
                    }
                    .summary(provider, now_secs()),
                );
            }
            let (fetched_name, fetched_detail, fetched_avatar) =
                crate::provider::fetch_youtube_account_profile(
                    &cookies,
                    authuser,
                    page_id.as_deref(),
                )?;
            let updated = StoredSession::Youtube {
                cookies,
                authuser,
                page_id,
                account_name: account_name.or(Some(fetched_name)),
                account_detail: account_detail.or(fetched_detail),
                avatar_url: avatar_url.or(fetched_avatar),
                guest: false,
            };
            let _ = save_session(data_dir, provider, updated.clone());
            Some(updated.summary(provider, now_secs()))
        }
        other => Some(other.summary(provider, now_secs())),
    }
}

pub(crate) fn exchange_spotify_oauth_code_impl(
    data_dir: &str,
    code: &str,
    redirect_uri: &str,
    code_verifier: &str,
) -> AuthActionResult {
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => return err_result(e),
    };
    let resp = match client
        .post(SPOTIFY_TOKEN_URL)
        .form(&[
            ("grant_type", "authorization_code"),
            ("client_id", SPOTIFY_CLIENT_ID),
            ("redirect_uri", redirect_uri),
            ("code", code),
            ("code_verifier", code_verifier),
        ])
        .send()
    {
        Ok(r) => r,
        Err(e) => return err_result(format!("cannot reach Spotify Accounts: {e}")),
    };
    if !resp.status().is_success() {
        return err_result(format!(
            "Spotify rejected token exchange ({})",
            resp.status()
        ));
    }
    let body: Value = match resp.json() {
        Ok(v) => v,
        Err(e) => return err_result(format!("invalid Spotify token response: {e}")),
    };
    let Some(access_token) = body
        .get("access_token")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
    else {
        return err_result("Spotify answer had no access_token");
    };
    let Some(refresh_token) = body
        .get("refresh_token")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
    else {
        return err_result("Spotify answer had no refresh_token");
    };
    let expires_in = body
        .get("expires_in")
        .and_then(Value::as_u64)
        .unwrap_or(3600);
    let expires_at = (now_secs().max(0) as u64).saturating_add(expires_in);
    let session = StoredSession::Spotify {
        access_token,
        refresh_token,
        expires_at,
    };
    match save_session(data_dir, "spotify", session) {
        Ok(()) => ok_result(None),
        Err(e) => err_result(e),
    }
}

pub(crate) fn start_tidal_device_auth_impl() -> AuthStartChallenge {
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => {
            return AuthStartChallenge {
                ok: false,
                auth_url: String::new(),
                code: String::new(),
                poll_id: String::new(),
                interval_secs: 5,
                error: Some(e),
            };
        }
    };
    let resp = match client
        .post(TIDAL_DEVICE_URL)
        .form(&[
            ("client_id", TIDAL_DEVICE_CLIENT_ID),
            ("scope", TIDAL_SCOPE),
        ])
        .send()
    {
        Ok(r) => r,
        Err(e) => {
            return AuthStartChallenge {
                ok: false,
                auth_url: String::new(),
                code: String::new(),
                poll_id: String::new(),
                interval_secs: 5,
                error: Some(format!("cannot reach TIDAL: {e}")),
            };
        }
    };
    if !resp.status().is_success() {
        return AuthStartChallenge {
            ok: false,
            auth_url: String::new(),
            code: String::new(),
            poll_id: String::new(),
            interval_secs: 5,
            error: Some(format!("TIDAL refused device sign-in ({})", resp.status())),
        };
    }
    let body: Value = match resp.json() {
        Ok(v) => v,
        Err(e) => {
            return AuthStartChallenge {
                ok: false,
                auth_url: String::new(),
                code: String::new(),
                poll_id: String::new(),
                interval_secs: 5,
                error: Some(format!("invalid TIDAL device response: {e}")),
            };
        }
    };
    let device_code = body
        .get("deviceCode")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let user_code = body
        .get("userCode")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let raw_url = body
        .get("verificationUriComplete")
        .and_then(Value::as_str)
        .map(str::to_string)
        .unwrap_or_else(|| format!("link.tidal.com/{user_code}"));
    let auth_url = if raw_url.starts_with("http") {
        raw_url
    } else {
        format!("https://{raw_url}")
    };
    let interval_secs = body
        .get("interval")
        .and_then(Value::as_u64)
        .unwrap_or(5)
        .max(1);
    if device_code.is_empty() || user_code.is_empty() {
        return AuthStartChallenge {
            ok: false,
            auth_url: String::new(),
            code: String::new(),
            poll_id: String::new(),
            interval_secs: 5,
            error: Some("incomplete TIDAL device challenge".to_string()),
        };
    }
    AuthStartChallenge {
        ok: true,
        auth_url,
        code: user_code,
        poll_id: device_code,
        interval_secs,
        error: None,
    }
}

pub(crate) fn poll_tidal_device_auth_impl(data_dir: &str, device_code: &str) -> AuthActionResult {
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => return err_result(e),
    };
    let resp = match client
        .post(TIDAL_TOKEN_URL)
        .form(&[
            ("client_id", TIDAL_DEVICE_CLIENT_ID),
            ("client_secret", TIDAL_DEVICE_CLIENT_SECRET),
            ("device_code", device_code),
            ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
            ("scope", TIDAL_SCOPE),
        ])
        .send()
    {
        Ok(r) => r,
        Err(_) => return pending_result(),
    };
    if resp.status().is_success() {
        let body: Value = match resp.json() {
            Ok(v) => v,
            Err(e) => return err_result(format!("cannot read TIDAL token: {e}")),
        };
        let mut access_token = body
            .get("access_token")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        let mut refresh_token = body
            .get("refresh_token")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        let mut expires_in = body
            .get("expires_in")
            .and_then(Value::as_u64)
            .unwrap_or(3600);
        let user_id = body
            .get("user")
            .and_then(|u| u.get("userId"))
            .and_then(Value::as_u64)
            .or_else(|| body.get("user_id").and_then(Value::as_u64))
            .map(|id| id.to_string())
            .unwrap_or_default();
        let country_code = body
            .get("user")
            .and_then(|u| u.get("countryCode"))
            .and_then(Value::as_str)
            .unwrap_or("US")
            .to_string();
        if access_token.is_empty() || refresh_token.is_empty() {
            return err_result("TIDAL token response missing tokens");
        }
        // Mirror Sonora crates/tidal/src/auth.rs: try upgrading refresh token to app client for FLAC.
        let mut lane = "device".to_string();
        if let Ok(upgrade_resp) = client
            .post(TIDAL_TOKEN_URL)
            .form(&[
                ("client_id", TIDAL_APP_CLIENT_ID),
                ("client_secret", TIDAL_APP_CLIENT_SECRET),
                ("refresh_token", refresh_token.as_str()),
                ("grant_type", "refresh_token"),
                ("scope", TIDAL_SCOPE),
            ])
            .send()
            && upgrade_resp.status().is_success()
            && let Ok(upgraded) = upgrade_resp.json::<Value>()
            && let Some(new_access) = upgraded.get("access_token").and_then(Value::as_str)
            && !new_access.is_empty()
        {
            access_token = new_access.to_string();
            if let Some(new_refresh) = upgraded.get("refresh_token").and_then(Value::as_str)
                && !new_refresh.is_empty()
            {
                refresh_token = new_refresh.to_string();
            }
            if let Some(exp) = upgraded.get("expires_in").and_then(Value::as_u64) {
                expires_in = exp;
            }
            lane = "app".to_string();
        }
        let expires_at = (now_secs().max(0) as u64).saturating_add(expires_in);
        let session = StoredSession::Tidal {
            access_token,
            refresh_token,
            expires_at,
            user_id,
            country_code,
            lane,
        };
        return match save_session(data_dir, "tidal", session) {
            Ok(()) => ok_result(None),
            Err(e) => err_result(e),
        };
    }
    let body: Value = resp.json().unwrap_or(Value::Null);
    let err = body.get("error").and_then(Value::as_str).unwrap_or("");
    match err {
        "authorization_pending" | "slow_down" | "" => pending_result(),
        "expired_token" | "access_denied" => err_result(format!("TIDAL authorization {err}")),
        other => err_result(format!("TIDAL sign-in refused: {other}")),
    }
}

pub(crate) fn plex_client_id(data_dir: &str) -> Result<String, String> {
    let conn = crate::open_database(data_dir)?;
    if let Ok(Some(existing)) = conn
        .query_row(
            "SELECT value FROM app_state WHERE key = ?1",
            params![PLEX_CLIENT_ID_KEY],
            |row| row.get::<_, String>(0),
        )
        .optional()
        && !existing.trim().is_empty()
    {
        return Ok(existing);
    }
    let created = random_hex_128();
    conn.execute(
        "INSERT INTO app_state (key, value) VALUES (?1, ?2)
         ON CONFLICT(key) DO UPDATE SET value = excluded.value",
        params![PLEX_CLIENT_ID_KEY, &created],
    )
    .map_err(|e| format!("cannot store plex client_id: {e}"))?;
    Ok(created)
}

pub(crate) fn start_plex_pin_auth_impl(data_dir: &str) -> AuthStartChallenge {
    let client_id = match plex_client_id(data_dir) {
        Ok(id) => id,
        Err(e) => {
            return AuthStartChallenge {
                ok: false,
                auth_url: String::new(),
                code: String::new(),
                poll_id: String::new(),
                interval_secs: 2,
                error: Some(e),
            };
        }
    };
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => {
            return AuthStartChallenge {
                ok: false,
                auth_url: String::new(),
                code: String::new(),
                poll_id: String::new(),
                interval_secs: 2,
                error: Some(e),
            };
        }
    };
    let resp = match client
        .post(format!("{PLEX_API}/pins"))
        .header("Accept", "application/json")
        .header("X-Plex-Client-Identifier", &client_id)
        .header("X-Plex-Product", PLEX_PRODUCT)
        .header("X-Plex-Version", env!("CARGO_PKG_VERSION"))
        .header("X-Plex-Platform", "Android")
        .header("X-Plex-Device", PLEX_PRODUCT)
        .header("X-Plex-Device-Name", "Sonora Android")
        .form(&[("strong", "true")])
        .send()
    {
        Ok(r) => r,
        Err(e) => {
            return AuthStartChallenge {
                ok: false,
                auth_url: String::new(),
                code: String::new(),
                poll_id: String::new(),
                interval_secs: 2,
                error: Some(format!("cannot reach plex.tv: {e}")),
            };
        }
    };
    if !resp.status().is_success() {
        return AuthStartChallenge {
            ok: false,
            auth_url: String::new(),
            code: String::new(),
            poll_id: String::new(),
            interval_secs: 2,
            error: Some(format!("plex.tv refused pin ({})", resp.status())),
        };
    }
    let body: Value = match resp.json() {
        Ok(v) => v,
        Err(e) => {
            return AuthStartChallenge {
                ok: false,
                auth_url: String::new(),
                code: String::new(),
                poll_id: String::new(),
                interval_secs: 2,
                error: Some(format!("invalid plex.tv pin response: {e}")),
            };
        }
    };
    let pin_id = body
        .get("id")
        .and_then(Value::as_u64)
        .map(|id| id.to_string())
        .unwrap_or_default();
    let code = body
        .get("code")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    if pin_id.is_empty() || code.is_empty() {
        return AuthStartChallenge {
            ok: false,
            auth_url: String::new(),
            code: String::new(),
            poll_id: String::new(),
            interval_secs: 2,
            error: Some("incomplete plex.tv pin response".to_string()),
        };
    }
    let auth_url = format!(
        "{PLEX_AUTH_URL}#?clientID={client_id}&code={code}&context%5Bdevice%5D%5Bproduct%5D={PLEX_PRODUCT}"
    );
    AuthStartChallenge {
        ok: true,
        auth_url,
        code,
        poll_id: pin_id,
        interval_secs: 2,
        error: None,
    }
}

pub(crate) fn poll_plex_pin_auth_impl(
    data_dir: &str,
    pin_id: &str,
    code: &str,
) -> AuthActionResult {
    let client_id = match plex_client_id(data_dir) {
        Ok(id) => id,
        Err(e) => return err_result(e),
    };
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => return err_result(e),
    };
    let resp = match client
        .get(format!("{PLEX_API}/pins/{pin_id}"))
        .header("Accept", "application/json")
        .header("X-Plex-Client-Identifier", &client_id)
        .header("X-Plex-Product", PLEX_PRODUCT)
        .header("X-Plex-Version", env!("CARGO_PKG_VERSION"))
        .header("X-Plex-Platform", "Android")
        .query(&[("code", code)])
        .send()
    {
        Ok(r) => r,
        Err(_) => return pending_result(),
    };
    if !resp.status().is_success() {
        return pending_result();
    }
    let body: Value = match resp.json() {
        Ok(v) => v,
        Err(_) => return pending_result(),
    };
    let Some(token) = body
        .get("authToken")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
    else {
        return pending_result();
    };
    let plex_user = client
        .get(format!("{PLEX_API}/user"))
        .header("Accept", "application/json")
        .header("X-Plex-Client-Identifier", &client_id)
        .header("X-Plex-Token", &token)
        .send()
        .ok()
        .and_then(|r| r.json::<Value>().ok());
    let username = plex_user.as_ref().and_then(|u| {
        u.get("username")
            .or_else(|| u.get("title"))
            .and_then(Value::as_str)
            .map(str::to_string)
    });
    let account_detail = plex_user.as_ref().and_then(|u| {
        u.get("email")
            .and_then(Value::as_str)
            .filter(|s| !s.is_empty())
            .map(str::to_string)
    });
    let avatar_url = plex_user.as_ref().and_then(|u| {
        u.get("thumb")
            .and_then(Value::as_str)
            .filter(|s| !s.is_empty())
            .map(str::to_string)
    });
    let session = StoredSession::Plex {
        token,
        username,
        account_detail,
        avatar_url,
    };
    let label = session.account_label();
    match save_session(data_dir, "plex", session) {
        Ok(()) => ok_result(label),
        Err(e) => err_result(e),
    }
}

pub(crate) fn normalize_server_url(raw: &str) -> Result<String, String> {
    let trimmed = raw.trim().trim_end_matches('/');
    if trimmed.is_empty() {
        return Err("server URL is empty".to_string());
    }
    if trimmed.contains("://") {
        Ok(trimmed.to_string())
    } else {
        Ok(format!("http://{trimmed}"))
    }
}

pub(crate) fn jellyfin_auth_header(device_id: &str) -> String {
    format!(
        "MediaBrowser Client=\"{JELLYFIN_CLIENT}\", Device=\"Sonora%20Android\", DeviceId=\"{device_id}\", Version=\"{}\"",
        env!("CARGO_PKG_VERSION")
    )
}

pub(crate) fn sign_in_jellyfin_impl(
    data_dir: &str,
    server_raw: &str,
    username: &str,
    password: &str,
) -> AuthActionResult {
    let server = match normalize_server_url(server_raw) {
        Ok(s) => s,
        Err(e) => return err_result(e),
    };
    let user_trimmed = username.trim();
    if user_trimmed.is_empty() {
        return err_result("username is empty");
    }
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => return err_result(e),
    };
    let device_id = format!("sonora-{}", &random_hex_128()[..16]);
    let payload = serde_json::json!({
        "Username": user_trimmed,
        "Pw": password,
    });
    let resp = match client
        .post(format!("{server}/Users/AuthenticateByName"))
        .header("Authorization", jellyfin_auth_header(&device_id))
        .header("X-Emby-Authorization", jellyfin_auth_header(&device_id))
        .json(&payload)
        .send()
    {
        Ok(r) => r,
        Err(e) => return err_result(format!("cannot reach Jellyfin server: {e}")),
    };
    if !resp.status().is_success() {
        return err_result(format!("Jellyfin rejected credentials ({})", resp.status()));
    }
    let body: Value = match resp.json() {
        Ok(v) => v,
        Err(e) => return err_result(format!("invalid Jellyfin response: {e}")),
    };
    let Some(token) = body
        .get("AccessToken")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
    else {
        return err_result("Jellyfin response missing AccessToken");
    };
    let user_id = body
        .get("User")
        .and_then(|u| u.get("Id"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let resolved_user = body
        .get("User")
        .and_then(|u| u.get("Name"))
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .unwrap_or(user_trimmed)
        .to_string();
    if user_id.is_empty() {
        return err_result("Jellyfin response missing User Id");
    }
    let avatar_url = body
        .get("User")
        .and_then(|u| u.get("PrimaryImageTag"))
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(|tag| format!("{server}/Users/{user_id}/Images/Primary?tag={tag}&quality=90"));
    let session = StoredSession::Jellyfin {
        server,
        user_id,
        username: resolved_user,
        token,
        device_id,
        avatar_url,
    };
    let label = session.account_label();
    match save_session(data_dir, "jellyfin", session) {
        Ok(()) => ok_result(label),
        Err(e) => err_result(e),
    }
}

pub(crate) fn sign_in_subsonic_impl(
    data_dir: &str,
    server_raw: &str,
    username: &str,
    token: &str,
    salt: &str,
    password: &str,
) -> AuthActionResult {
    let server = match normalize_server_url(server_raw) {
        Ok(s) => s,
        Err(e) => return err_result(e),
    };
    let user_trimmed = username.trim();
    if user_trimmed.is_empty() {
        return err_result("username is empty");
    }
    if token.is_empty() || salt.is_empty() {
        return err_result("empty Subsonic token or salt");
    }
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => return err_result(e),
    };
    let resp = match client
        .get(format!("{server}/rest/ping.view"))
        .query(&[
            ("u", user_trimmed),
            ("t", token),
            ("s", salt),
            ("v", "1.16.1"),
            ("c", "sonora"),
            ("f", "json"),
        ])
        .send()
    {
        Ok(r) => r,
        Err(e) => return err_result(format!("cannot reach Subsonic server: {e}")),
    };
    if !resp.status().is_success() {
        return err_result(format!("Subsonic ping failed ({})", resp.status()));
    }
    let body: Value = match resp.json() {
        Ok(v) => v,
        Err(e) => return err_result(format!("invalid Subsonic response: {e}")),
    };
    let status = body
        .get("subsonic-response")
        .and_then(|r| r.get("status"))
        .and_then(Value::as_str)
        .unwrap_or("");
    if status != "ok" {
        let msg = body
            .get("subsonic-response")
            .and_then(|r| r.get("error"))
            .and_then(|e| e.get("message"))
            .and_then(Value::as_str)
            .unwrap_or("authentication failed");
        return err_result(msg.to_string());
    }
    let preserved_folders = match load_session(data_dir, "subsonic") {
        Some(StoredSession::Subsonic {
            server: prev_s,
            username: prev_u,
            music_folder_ids,
            ..
        }) if prev_s == server && prev_u == user_trimmed => music_folder_ids,
        _ => Vec::new(),
    };
    let clean_pass = (!password.is_empty()).then(|| password.to_string());
    let session = StoredSession::Subsonic {
        server,
        username: user_trimmed.to_string(),
        token: token.to_string(),
        salt: salt.to_string(),
        password: clean_pass,
        music_folder_ids: preserved_folders,
    };
    let label = session.account_label();
    match save_session(data_dir, "subsonic", session) {
        Ok(()) => ok_result(label),
        Err(e) => err_result(e),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;

    #[test]
    fn youtube_cookie_extraction_and_validation() {
        let ok = extract_youtube_cookies("VISITOR=1;  SAPISID=abc123; PREF=f1 ").unwrap();
        assert_eq!(ok, "VISITOR=1; SAPISID=abc123; PREF=f1");
        assert!(extract_youtube_cookies("__Secure-3PAPISID=tok").is_ok());
        assert!(extract_youtube_cookies("VISITOR=1; SAPISID=").is_err());
        assert!(extract_youtube_cookies("VISITOR=1; PREF=f1").is_err());
    }

    #[test]
    fn apple_extracts_only_media_user_token() {
        let tok = extract_apple_user_token("geo=US; media-user-token=Token+/==; foo=bar").unwrap();
        assert_eq!(tok, "Token+/==");
        assert!(extract_apple_user_token("geo=US; media-user-token=   ").is_err());
    }

    #[test]
    fn deezer_extracts_only_valid_arl() {
        let valid_arl = "0123456789abcdef0123456789abcdef";
        let extracted =
            extract_deezer_arl(&format!("dzr_uniq_id=1; arl={valid_arl}; sid=2")).unwrap();
        assert_eq!(extracted, valid_arl);
        assert!(extract_deezer_arl("arl=short").is_err());
        assert!(extract_deezer_arl("sid=123").is_err());
    }

    #[test]
    fn sqlite_session_roundtrip_stores_minimal_payload() {
        let dir = std::env::temp_dir().join(format!("sonora_ffi_auth_test_{}", random_hex_128()));
        let dir_str = dir.to_string_lossy().to_string();

        let res = save_cookie_provider_session_impl(
            &dir_str,
            "apple",
            "geo=US; media-user-token=SecretToken123; tracker=dropme",
        );
        assert!(res.ok);
        assert!(has_provider_session_impl(&dir_str, "apple"));

        let list = get_signed_in_providers_impl(&dir_str);
        assert_eq!(list.len(), 1);
        assert_eq!(list[0].provider, "apple");

        // Verify raw SQLite value contains ONLY media-user-token and not extra cookies.
        let conn = crate::open_database(&dir_str).unwrap();
        let stored: String = conn
            .query_row(
                "SELECT value FROM app_state WHERE key = 'provider_session:apple'",
                [],
                |row| row.get(0),
            )
            .unwrap();
        assert!(stored.contains("SecretToken123"));
        assert!(!stored.contains("tracker"));
        assert!(!stored.contains("geo=US"));

        assert!(delete_provider_session_impl(&dir_str, "apple"));
        assert!(!has_provider_session_impl(&dir_str, "apple"));
        assert!(get_signed_in_providers_impl(&dir_str).is_empty());

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn server_url_normalization() {
        assert_eq!(
            normalize_server_url(" music.local:4533/ ").unwrap(),
            "http://music.local:4533"
        );
        assert_eq!(
            normalize_server_url("https://jf.example.org/").unwrap(),
            "https://jf.example.org"
        );
        assert!(normalize_server_url("   ").is_err());
    }

    #[test]
    fn legacy_youtube_session_deserializes_and_new_fields_roundtrip() {
        let legacy_json = r#"{"updated_at":1,"session":{"kind":"youtube","cookies":"SAPISID=abc","authuser":0,"account_name":"MyChannel"}}"#;
        let parsed: StoredRecord = serde_json::from_str(legacy_json).unwrap();
        let summary = parsed.session.summary("youtube", parsed.updated_at);
        assert_eq!(summary.account_label.as_deref(), Some("MyChannel"));
        assert_eq!(summary.account_detail, None);
        assert_eq!(summary.avatar_url, None);

        let dir = std::env::temp_dir().join(format!("sonora_ffi_yt_meta_{}", random_hex_128()));
        let dir_str = dir.to_string_lossy().to_string();
        let res = save_youtube_session_impl(
            &dir_str,
            "SAPISID=abc",
            0,
            None,
            Some("MyChannel".to_string()),
            Some("@mychannel".to_string()),
            Some("https://yt3.ggpht.com/a.jpg".to_string()),
        );
        assert!(res.ok);
        let list = get_signed_in_providers_impl(&dir_str);
        assert_eq!(list.len(), 1);
        assert_eq!(list[0].account_label.as_deref(), Some("MyChannel"));
        assert_eq!(list[0].account_detail.as_deref(), Some("@mychannel"));
        assert_eq!(list[0].avatar_url.as_deref(), Some("https://yt3.ggpht.com/a.jpg"));
        assert!(!list[0].is_guest);

        let guest_res = save_youtube_guest_session_impl(&dir_str);
        assert!(guest_res.ok);
        let guest_list = get_signed_in_providers_impl(&dir_str);
        assert_eq!(guest_list.len(), 1);
        assert!(guest_list[0].is_guest);
        assert_eq!(guest_list[0].account_label.as_deref(), Some("Guest"));
        assert_eq!(load_session(&dir_str, "youtube").unwrap().account_id(), "youtube:guest");
        assert!(refresh_provider_profile_impl(&dir_str, "youtube").unwrap().is_guest);
        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn multi_account_save_switch_and_remove() {
        let dir = std::env::temp_dir().join(format!("sonora_ffi_multi_{}", random_hex_128()));
        let dir_str = dir.to_string_lossy().to_string();

        save_session(
            &dir_str,
            "subsonic",
            StoredSession::Subsonic {
                server: "https://one.example".to_string(),
                username: "alice".to_string(),
                token: "tok1".to_string(),
                salt: "s1".to_string(),
                password: Some("pw1".to_string()),
                music_folder_ids: vec!["1".to_string()],
            },
        )
        .unwrap();
        save_session(
            &dir_str,
            "subsonic",
            StoredSession::Subsonic {
                server: "https://two.example".to_string(),
                username: "bob".to_string(),
                token: "tok2".to_string(),
                salt: "s2".to_string(),
                password: None,
                music_folder_ids: Vec::new(),
            },
        )
        .unwrap();

        let accounts = list_provider_accounts_impl(&dir_str, "subsonic");
        assert_eq!(accounts.len(), 2);
        let alice = accounts.iter().find(|a| a.account_label.as_deref() == Some("alice")).unwrap();
        let bob = accounts.iter().find(|a| a.account_label.as_deref() == Some("bob")).unwrap();
        assert!(!alice.is_active);
        assert!(bob.is_active);

        assert!(switch_provider_account_impl(&dir_str, "subsonic", &alice.account_id));
        assert_eq!(get_subsonic_music_folders_impl(&dir_str), vec!["1".to_string()]);
        assert!(set_subsonic_music_folders_impl(&dir_str, vec!["2".to_string(), "3".to_string()]));
        assert_eq!(get_subsonic_music_folders_impl(&dir_str), vec!["2".to_string(), "3".to_string()]);

        assert!(remove_provider_account_impl(&dir_str, "subsonic", &alice.account_id));
        let remaining = list_provider_accounts_impl(&dir_str, "subsonic");
        assert_eq!(remaining.len(), 1);
        assert!(remaining[0].is_active);
        assert_eq!(remaining[0].account_label.as_deref(), Some("bob"));

        let _ = fs::remove_dir_all(&dir);
    }
}
