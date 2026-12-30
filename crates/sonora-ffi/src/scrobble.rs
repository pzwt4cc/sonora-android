use std::collections::VecDeque;
use std::sync::{Mutex, OnceLock};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use md5::{Digest as _, Md5};
use reqwest::StatusCode;
use reqwest::header::{AUTHORIZATION, USER_AGENT};
use rusqlite::params;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use crate::auth::{http_client, now_secs};

const SERVICES: [&str; 5] = ["lastfm", "librefm", "listenbrainz", "maloja", "tealfm"];
const ACCOUNT_KEY_PREFIX: &str = "scrobble_account:";

const MIN_LENGTH_SECS: u64 = 30;
const FULL_PLAY_SECS: u64 = 240;
const WHOLE_BELOW_SECS: u64 = 120;
const END_SLACK_SECS: u64 = 3;

const CALLBACK_URL: &str = "http://127.0.0.1:8990/scrobble";
const LIBREFM_ANON: &str = "sonora";
const LASTFM_ENDPOINT: &str = "https://ws.audioscrobbler.com/2.0/";
const LASTFM_AUTH: &str = "https://www.last.fm/api/auth/";
const LIBREFM_ENDPOINT: &str = "https://libre.fm/2.0/";
const LIBREFM_AUTH: &str = "https://libre.fm/api/auth/";

const LISTENBRAINZ_API: &str = "https://api.listenbrainz.org";
const MALOJA_API_PATH: &str = "/apis/mlj_1";

const TEAL_PLAY: &str = "fm.teal.feed.play";
const TEAL_STATUS: &str = "fm.teal.actor.status";
const TEAL_STATUS_KEY: &str = "self";
const TEAL_STATUS_FALLBACK_SECS: u64 = 600;
const TEAL_NAME_LIMIT: usize = 256;
const TEAL_PLC: &str = "https://plc.directory";
const TEAL_RESOLVER: &str = "https://public.api.bsky.app";
const TEAL_CLIENT: &str = concat!("org.sonorahq.sonora/", env!("CARGO_PKG_VERSION"));
const TID_ALPHABET: &[u8; 32] = b"234567abcdefghijklmnopqrstuvwxyz";

const MB_SEARCH: &str = "https://musicbrainz.org/ws/2/recording";
const MB_RELEASES: &str = "https://musicbrainz.org/ws/2/release";
const MB_AGENT: &str = concat!(
    "sonora/",
    env!("CARGO_PKG_VERSION"),
    " (https://github.com/sonorahq/sonora)"
);

static TEAL_TOKENS: OnceLock<Mutex<Option<TealTokens>>> = OnceLock::new();
static MB_LAST: OnceLock<Mutex<Option<Instant>>> = OnceLock::new();
type MbCache = Mutex<VecDeque<(MbKey, Option<MbIdentity>)>>;
static MB_CACHE: OnceLock<MbCache> = OnceLock::new();

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ScrobbleServiceStatus {
    pub id: String,
    pub linked: bool,
    pub enabled: bool,
    pub account_name: String,
    pub server: String,
    pub key: String,
    pub key_refused: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ScrobbleTrackInput {
    pub title: String,
    pub artist: String,
    pub album: Option<String>,
    pub duration_ms: u64,
    pub started_at_secs: i64,
    pub isrc: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ScrobbleActionResult {
    pub ok: bool,
    pub error: Option<String>,
    pub key_refused: bool,
}

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
struct StoredScrobbleAccount {
    key: String,
    secret: String,
    session: String,
    server: String,
    name: String,
    enabled: bool,
    key_refused: bool,
}

impl StoredScrobbleAccount {
    fn linked(&self) -> bool {
        !self.session.is_empty()
    }
}

#[derive(Clone, Debug, Serialize, Deserialize)]
struct PlayRecord {
    artist: String,
    title: String,
    #[serde(default)]
    album: Option<String>,
    duration_secs: u64,
    started_at_secs: i64,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    isrc: Option<String>,
}

impl PlayRecord {
    fn from_input(input: &ScrobbleTrackInput) -> Self {
        Self {
            artist: input.artist.trim().to_string(),
            title: input.title.trim().to_string(),
            album: input
                .album
                .as_deref()
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(str::to_string),
            duration_secs: input.duration_ms / 1000,
            started_at_secs: if input.started_at_secs > 0 {
                input.started_at_secs
            } else {
                now_secs()
            },
            isrc: input
                .isrc
                .as_deref()
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(str::to_string),
        }
    }

    fn release(&self) -> Option<&str> {
        self.album.as_deref().filter(|s| !s.is_empty())
    }

    fn seconds(&self) -> Option<u64> {
        (self.duration_secs > 0).then_some(self.duration_secs)
    }

    fn earned_base(&self, played_secs: u64) -> bool {
        self.duration_secs >= MIN_LENGTH_SECS
            && (played_secs >= FULL_PLAY_SECS
                || played_secs.saturating_mul(2) >= self.duration_secs)
    }

    fn earned_for(&self, service: &str, played_secs: u64) -> bool {
        if !self.earned_base(played_secs) {
            return false;
        }
        if service == "tealfm" {
            return self.duration_secs >= WHOLE_BELOW_SECS
                || played_secs.saturating_add(END_SLACK_SECS) >= self.duration_secs;
        }
        true
    }
}

enum SendError {
    KeyRefused(String),
    Rejected(String),
    Transient(String),
}

fn ok_action() -> ScrobbleActionResult {
    ScrobbleActionResult {
        ok: true,
        error: None,
        key_refused: false,
    }
}

fn err_action(msg: impl Into<String>, key_refused: bool) -> ScrobbleActionResult {
    ScrobbleActionResult {
        ok: false,
        error: Some(msg.into()),
        key_refused,
    }
}

fn account_key(service: &str) -> String {
    format!("{ACCOUNT_KEY_PREFIX}{service}")
}

fn load_account(data_dir: &str, service: &str) -> StoredScrobbleAccount {
    let Ok(conn) = crate::open_database(data_dir) else {
        return StoredScrobbleAccount::default();
    };
    let raw = crate::secret_store::read_secret_state(&conn, &account_key(service));
    raw.and_then(|json| serde_json::from_str(&json).ok())
        .unwrap_or_default()
}

fn save_account(
    data_dir: &str,
    service: &str,
    account: &StoredScrobbleAccount,
) -> Result<(), String> {
    let conn = crate::open_database(data_dir)?;
    let json = serde_json::to_string(account).map_err(|e| format!("serialize error: {e}"))?;
    crate::secret_store::write_secret_state(&conn, &account_key(service), &json)
}

fn delete_account(data_dir: &str, service: &str) -> bool {
    let Ok(conn) = crate::open_database(data_dir) else {
        return false;
    };
    let _ = conn.execute(
        "DELETE FROM scrobble_backlog WHERE service = ?1",
        params![service],
    );
    conn.execute(
        "DELETE FROM app_state WHERE key = ?1",
        params![account_key(service)],
    )
    .is_ok()
}

pub(crate) fn scrobble_list_services_impl(data_dir: &str) -> Vec<ScrobbleServiceStatus> {
    SERVICES
        .iter()
        .map(|&id| {
            let acc = load_account(data_dir, id);
            ScrobbleServiceStatus {
                id: id.to_string(),
                linked: acc.linked(),
                enabled: acc.linked() && acc.enabled,
                account_name: acc.name,
                server: acc.server,
                key: acc.key,
                key_refused: acc.key_refused,
            }
        })
        .collect()
}

pub(crate) fn scrobble_get_auth_url_impl(service: &str, api_key: &str) -> Option<String> {
    let (authorize, key) = match service {
        "lastfm" => {
            let trimmed = api_key.trim();
            if trimmed.is_empty() {
                return None;
            }
            (LASTFM_AUTH, trimmed)
        }
        "librefm" => (LIBREFM_AUTH, LIBREFM_ANON),
        _ => return None,
    };
    Some(format!(
        "{authorize}?api_key={}&cb={}",
        percent_encode_component(key),
        percent_encode_component(CALLBACK_URL)
    ))
}

pub(crate) fn scrobble_validate_lastfm_keys_impl(
    api_key: &str,
    api_secret: &str,
) -> ScrobbleActionResult {
    let key = api_key.trim();
    let secret = api_secret.trim();
    if key.is_empty() || secret.is_empty() {
        return err_action("API key and secret are required", false);
    }
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => return err_action(e, false),
    };
    let form = vec![
        ("method".to_string(), "auth.getToken".to_string()),
        ("api_key".to_string(), key.to_string()),
    ];
    match audioscrobbler_post(client, LASTFM_ENDPOINT, secret, form) {
        Ok(_) => ok_action(),
        Err(SendError::KeyRefused(msg)) => err_action(msg, true),
        Err(SendError::Rejected(msg)) => err_action(msg, false),
        Err(SendError::Transient(_)) => ok_action(),
    }
}

pub(crate) fn scrobble_complete_audioscrobbler_impl(
    data_dir: &str,
    service: &str,
    api_key: &str,
    api_secret: &str,
    token: &str,
) -> ScrobbleActionResult {
    let (endpoint, key, secret) = match service {
        "lastfm" => {
            let k = api_key.trim();
            let s = api_secret.trim();
            if k.is_empty() || s.is_empty() {
                return err_action("API key and secret are required", false);
            }
            (LASTFM_ENDPOINT, k.to_string(), s.to_string())
        }
        "librefm" => (
            LIBREFM_ENDPOINT,
            LIBREFM_ANON.to_string(),
            LIBREFM_ANON.to_string(),
        ),
        _ => return err_action("Unsupported AudioScrobbler service", false),
    };
    let tok = token.trim();
    if tok.is_empty() {
        return err_action("Missing approval token", false);
    }
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => return err_action(e, false),
    };
    let form = vec![
        ("method".to_string(), "auth.getSession".to_string()),
        ("api_key".to_string(), key.clone()),
        ("token".to_string(), tok.to_string()),
    ];
    let answer = match audioscrobbler_post(client, endpoint, &secret, form) {
        Ok(v) => v,
        Err(SendError::KeyRefused(msg)) => return err_action(msg, true),
        Err(SendError::Rejected(msg) | SendError::Transient(msg)) => return err_action(msg, false),
    };
    let Some(session_key) = answer
        .pointer("/session/key")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
    else {
        return err_action("Scrobble service returned no session key", false);
    };
    let name = answer
        .pointer("/session/name")
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    let acc = StoredScrobbleAccount {
        key,
        secret,
        session: session_key,
        server: String::new(),
        name,
        enabled: true,
        key_refused: false,
    };
    match save_account(data_dir, service, &acc) {
        Ok(()) => ok_action(),
        Err(e) => err_action(e, false),
    }
}

pub(crate) fn scrobble_connect_listenbrainz_impl(
    data_dir: &str,
    token: &str,
    server: &str,
) -> ScrobbleActionResult {
    let tok = token.trim();
    if tok.is_empty() {
        return err_action("User token is required", false);
    }
    let normalized = listenbrainz_base(server);
    let api = if normalized.is_empty() {
        LISTENBRAINZ_API
    } else {
        normalized.as_str()
    };
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => return err_action(e, false),
    };
    let resp = match client
        .get(format!("{api}/1/validate-token"))
        .header(AUTHORIZATION, format!("Token {tok}"))
        .send()
    {
        Ok(r) => r,
        Err(e) => return err_action(format!("Cannot reach ListenBrainz: {e}"), false),
    };
    let body: Value = match resp.json() {
        Ok(v) => v,
        Err(e) => return err_action(format!("Invalid ListenBrainz response: {e}"), false),
    };
    if !body.get("valid").and_then(Value::as_bool).unwrap_or(false) {
        let msg = body
            .get("message")
            .and_then(Value::as_str)
            .unwrap_or("Invalid token");
        return err_action(format!("ListenBrainz refused token: {msg}"), false);
    }
    let name = body
        .get("user_name")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
        .or_else(|| (!normalized.is_empty()).then(|| url_host(&normalized)))
        .unwrap_or_default();
    let acc = StoredScrobbleAccount {
        key: String::new(),
        secret: String::new(),
        session: tok.to_string(),
        server: normalized,
        name,
        enabled: true,
        key_refused: false,
    };
    match save_account(data_dir, "listenbrainz", &acc) {
        Ok(()) => ok_action(),
        Err(e) => err_action(e, false),
    }
}

pub(crate) fn scrobble_connect_maloja_impl(
    data_dir: &str,
    url: &str,
    api_key: &str,
) -> ScrobbleActionResult {
    let base = normalize_root(url);
    let key = api_key.trim();
    if base.is_empty() || key.is_empty() {
        return err_action("Server address and API key are required", false);
    }
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => return err_action(e, false),
    };
    let resp = match client
        .get(format!("{base}{MALOJA_API_PATH}/test"))
        .query(&[("key", key)])
        .send()
    {
        Ok(r) => r,
        Err(e) => return err_action(format!("Cannot reach Maloja server: {e}"), false),
    };
    if !resp.status().is_success() {
        return err_action(
            format!("Maloja server refused API key ({})", resp.status()),
            false,
        );
    }
    let server_name = client
        .get(format!("{base}{MALOJA_API_PATH}/serverinfo"))
        .send()
        .ok()
        .and_then(|r| r.json::<Value>().ok())
        .and_then(|v| {
            v.get("name")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(str::to_string)
        })
        .unwrap_or_else(|| url_host(&base));
    let acc = StoredScrobbleAccount {
        key: String::new(),
        secret: String::new(),
        session: key.to_string(),
        server: base,
        name: server_name,
        enabled: true,
        key_refused: false,
    };
    match save_account(data_dir, "maloja", &acc) {
        Ok(()) => ok_action(),
        Err(e) => err_action(e, false),
    }
}

pub(crate) fn scrobble_connect_tealfm_impl(
    data_dir: &str,
    identifier: &str,
    app_password: &str,
) -> ScrobbleActionResult {
    let handle = identifier.trim().trim_start_matches('@');
    let password = app_password.trim();
    if handle.is_empty() || password.is_empty() {
        return err_action("Handle and app password are required", false);
    }
    let client = match http_client() {
        Ok(c) => c,
        Err(e) => return err_action(e, false),
    };
    let did = match tealfm_resolve_did(client, handle) {
        Ok(d) => d,
        Err(e) => return err_action(e, false),
    };
    let pds = match tealfm_resolve_pds(client, &did) {
        Ok(p) => p,
        Err(e) => return err_action(e, false),
    };
    let created = match tealfm_create_session(client, &pds, &did, password) {
        Ok(c) => c,
        Err(e) => return err_action(e, false),
    };
    if created.did != did {
        return err_action(
            format!("ATProto server signed in {} instead of {did}", created.did),
            false,
        );
    }
    let name = created.handle.clone();
    tealfm_store_tokens(TealTokens::from_created(created));
    let acc = StoredScrobbleAccount {
        key: did,
        secret: String::new(),
        session: password.to_string(),
        server: pds,
        name,
        enabled: true,
        key_refused: false,
    };
    match save_account(data_dir, "tealfm", &acc) {
        Ok(()) => ok_action(),
        Err(e) => err_action(e, false),
    }
}

pub(crate) fn scrobble_set_enabled_impl(data_dir: &str, service: &str, enabled: bool) -> bool {
    let mut acc = load_account(data_dir, service);
    if !acc.linked() {
        return false;
    }
    acc.enabled = enabled;
    if enabled {
        acc.key_refused = false;
    }
    save_account(data_dir, service, &acc).is_ok()
}

pub(crate) fn scrobble_disconnect_impl(data_dir: &str, service: &str) -> bool {
    if service == "tealfm"
        && let Ok(mut guard) = TEAL_TOKENS.get_or_init(|| Mutex::new(None)).lock()
    {
        *guard = None;
    }
    delete_account(data_dir, service)
}

pub(crate) fn scrobble_now_playing_impl(
    data_dir: &str,
    track: &ScrobbleTrackInput,
    position_ms: u64,
) {
    let play = PlayRecord::from_input(track);
    if play.title.is_empty() || play.artist.is_empty() {
        return;
    }
    let Ok(client) = http_client() else {
        return;
    };
    for &service in &SERVICES {
        let acc = load_account(data_dir, service);
        if !acc.linked() || !acc.enabled || acc.key_refused {
            continue;
        }
        let res = match service {
            "lastfm" => audioscrobbler_now_playing(client, LASTFM_ENDPOINT, &acc, &play),
            "librefm" => audioscrobbler_now_playing(client, LIBREFM_ENDPOINT, &acc, &play),
            "listenbrainz" => listenbrainz_now_playing(client, &acc, &play),
            "tealfm" => tealfm_now_playing(client, &acc, &play, Duration::from_millis(position_ms)),
            _ => Ok(()),
        };
        if let Err(SendError::KeyRefused(_)) = res {
            let mut updated = acc;
            updated.key_refused = true;
            let _ = save_account(data_dir, service, &updated);
        }
    }
}

pub(crate) fn scrobble_stopped_impl(data_dir: &str) {
    let acc = load_account(data_dir, "tealfm");
    if !acc.linked() || !acc.enabled {
        return;
    }
    let Ok(client) = http_client() else {
        return;
    };
    let _ = tealfm_stopped(client, &acc);
}

pub(crate) fn scrobble_submit_play_impl(
    data_dir: &str,
    track: &ScrobbleTrackInput,
    played_ms: u64,
) -> u32 {
    let play = PlayRecord::from_input(track);
    let played_secs = played_ms / 1000;
    if !play.title.is_empty()
        && !play.artist.is_empty()
        && let Ok(conn) = crate::open_database(data_dir)
        && let Ok(json) = serde_json::to_string(&play)
    {
        for &service in &SERVICES {
            let acc = load_account(data_dir, service);
            if acc.linked() && acc.enabled && play.earned_for(service, played_secs) {
                let _ = conn.execute(
                    "INSERT INTO scrobble_backlog (service, play) VALUES (?1, ?2)",
                    params![service, json],
                );
            }
        }
    }
    scrobble_flush_backlog_impl(data_dir)
}

pub(crate) fn scrobble_flush_backlog_impl(data_dir: &str) -> u32 {
    let Ok(conn) = crate::open_database(data_dir) else {
        return 0;
    };
    let Ok(client) = http_client() else {
        return count_backlog(&conn);
    };
    for &service in &SERVICES {
        let mut acc = load_account(data_dir, service);
        if !acc.linked() || !acc.enabled || acc.key_refused {
            continue;
        }
        let rows = load_service_backlog(&conn, service);
        if rows.is_empty() {
            continue;
        }
        let batch_size = match service {
            "lastfm" | "listenbrainz" => 50,
            _ => 1,
        };
        for chunk in rows.chunks(batch_size) {
            let mut valid_ids = Vec::with_capacity(chunk.len());
            let mut valid_plays = Vec::with_capacity(chunk.len());
            let mut corrupt_ids = Vec::new();
            for (id, raw) in chunk {
                match serde_json::from_str::<PlayRecord>(raw) {
                    Ok(p) => {
                        valid_ids.push(*id);
                        valid_plays.push(p);
                    }
                    Err(_) => corrupt_ids.push(*id),
                }
            }
            delete_backlog_ids(&conn, &corrupt_ids);
            if valid_plays.is_empty() {
                continue;
            }
            let result = match service {
                "lastfm" => {
                    audioscrobbler_scrobble(client, LASTFM_ENDPOINT, &acc, &valid_plays, true)
                }
                "librefm" => {
                    audioscrobbler_scrobble(client, LIBREFM_ENDPOINT, &acc, &valid_plays, false)
                }
                "listenbrainz" => listenbrainz_scrobble(client, &acc, &valid_plays),
                "maloja" => maloja_scrobble(client, &acc, &valid_plays[0]),
                "tealfm" => tealfm_scrobble(client, &acc, &valid_plays[0]),
                _ => Ok(()),
            };
            match result {
                Ok(()) => delete_backlog_ids(&conn, &valid_ids),
                Err(SendError::Rejected(_)) => delete_backlog_ids(&conn, &valid_ids),
                Err(SendError::KeyRefused(_)) => {
                    acc.key_refused = true;
                    let _ = save_account(data_dir, service, &acc);
                    break;
                }
                Err(SendError::Transient(_)) => break,
            }
        }
    }
    count_backlog(&conn)
}

fn load_service_backlog(conn: &rusqlite::Connection, service: &str) -> Vec<(i64, String)> {
    let Ok(mut stmt) =
        conn.prepare("SELECT id, play FROM scrobble_backlog WHERE service = ?1 ORDER BY id ASC")
    else {
        return Vec::new();
    };
    let Ok(rows) = stmt.query_map(params![service], |row| Ok((row.get(0)?, row.get(1)?))) else {
        return Vec::new();
    };
    rows.flatten().collect()
}

fn delete_backlog_ids(conn: &rusqlite::Connection, ids: &[i64]) {
    for &id in ids {
        let _ = conn.execute("DELETE FROM scrobble_backlog WHERE id = ?1", params![id]);
    }
}

fn count_backlog(conn: &rusqlite::Connection) -> u32 {
    conn.query_row("SELECT COUNT(*) FROM scrobble_backlog", [], |row| {
        row.get::<_, i64>(0)
    })
    .map(|n| n.max(0) as u32)
    .unwrap_or(0)
}

fn audioscrobbler_now_playing(
    client: &reqwest::blocking::Client,
    endpoint: &str,
    acc: &StoredScrobbleAccount,
    play: &PlayRecord,
) -> Result<(), SendError> {
    let mut form = vec![
        ("method".to_string(), "track.updateNowPlaying".to_string()),
        ("artist".to_string(), play.artist.clone()),
        ("track".to_string(), play.title.clone()),
        ("api_key".to_string(), acc.key.clone()),
        ("sk".to_string(), acc.session.clone()),
    ];
    if let Some(seconds) = play.seconds() {
        form.push(("duration".to_string(), seconds.to_string()));
    }
    if let Some(album) = play.release() {
        form.push(("album".to_string(), album.to_string()));
    }
    audioscrobbler_post(client, endpoint, &acc.secret, form).map(|_| ())
}

fn audioscrobbler_scrobble(
    client: &reqwest::blocking::Client,
    endpoint: &str,
    acc: &StoredScrobbleAccount,
    plays: &[PlayRecord],
    indexed: bool,
) -> Result<(), SendError> {
    let mut form = vec![
        ("method".to_string(), "track.scrobble".to_string()),
        ("api_key".to_string(), acc.key.clone()),
        ("sk".to_string(), acc.session.clone()),
    ];
    for (index, play) in plays.iter().enumerate() {
        let key = |name: &str| {
            if indexed {
                format!("{name}[{index}]")
            } else {
                name.to_string()
            }
        };
        form.push((key("artist"), play.artist.clone()));
        form.push((key("track"), play.title.clone()));
        form.push((key("timestamp"), play.started_at_secs.to_string()));
        if let Some(seconds) = play.seconds() {
            form.push((key("duration"), seconds.to_string()));
        }
        if let Some(album) = play.release() {
            form.push((key("album"), album.to_string()));
        }
    }
    audioscrobbler_post(client, endpoint, &acc.secret, form).map(|_| ())
}

fn audioscrobbler_post(
    client: &reqwest::blocking::Client,
    endpoint: &str,
    secret: &str,
    mut form: Vec<(String, String)>,
) -> Result<Value, SendError> {
    form.sort_by(|a, b| a.0.cmp(&b.0));
    form.push(("api_sig".to_string(), audioscrobbler_sig(&form, secret)));
    form.push(("format".to_string(), "json".to_string()));

    let resp = client
        .post(endpoint)
        .form(&form)
        .send()
        .map_err(|e| SendError::Transient(format!("Network error: {e}")))?;
    let body: Value = resp
        .json()
        .map_err(|e| SendError::Transient(format!("Invalid response: {e}")))?;
    if let Some(code) = body.get("error").and_then(Value::as_u64) {
        let msg = body
            .get("message")
            .and_then(Value::as_str)
            .unwrap_or("Scrobble request refused");
        if matches!(code, 10 | 26) {
            return Err(SendError::KeyRefused(format!("({code}) {msg}")));
        }
        if matches!(code, 6 | 7) {
            return Err(SendError::Rejected(format!("({code}) {msg}")));
        }
        return Err(SendError::Transient(format!("({code}) {msg}")));
    }
    Ok(body)
}

fn audioscrobbler_sig(form: &[(String, String)], secret: &str) -> String {
    let mut base = String::new();
    for (name, value) in form {
        base.push_str(name);
        base.push_str(value);
    }
    base.push_str(secret);
    Md5::digest(base.as_bytes())
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect()
}

fn listenbrainz_base(url: &str) -> String {
    let url = normalize_root(url);
    match url.strip_suffix("/1") {
        Some(rest) => rest.trim_end_matches('/').to_string(),
        None => url,
    }
}

fn listenbrainz_api(acc: &StoredScrobbleAccount) -> &str {
    if acc.server.is_empty() {
        LISTENBRAINZ_API
    } else {
        acc.server.trim_end_matches('/')
    }
}

const LB_LOOKUP_BUDGET: Duration = Duration::from_secs(10);

fn listenbrainz_now_playing(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
    play: &PlayRecord,
) -> Result<(), SendError> {
    let identity = mb_identify(client, play);
    let payload = json!([listenbrainz_entry(play, false, identity.as_ref())]);
    listenbrainz_submit(client, acc, "playing_now", payload)
}

fn listenbrainz_scrobble(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
    plays: &[PlayRecord],
) -> Result<(), SendError> {
    let deadline = Instant::now() + LB_LOOKUP_BUDGET;
    let kind = if plays.len() == 1 { "single" } else { "import" };
    let payload: Vec<Value> = plays
        .iter()
        .map(|p| {
            let identity = if Instant::now() < deadline {
                mb_identify(client, p)
            } else {
                mb_known(p)
            };
            listenbrainz_entry(p, true, identity.as_ref())
        })
        .collect();
    listenbrainz_submit(client, acc, kind, Value::Array(payload))
}

fn listenbrainz_entry(play: &PlayRecord, timed: bool, identity: Option<&MbIdentity>) -> Value {
    let version = env!("CARGO_PKG_VERSION");
    let mut info = json!({
        "media_player": "Sonora",
        "media_player_version": version,
        "submission_client": "Sonora",
        "submission_client_version": version,
    });
    if play.duration_secs > 0 {
        info["duration_ms"] = json!(play.duration_secs.saturating_mul(1000));
    }
    if let Some(isrc) = identity
        .and_then(|id| id.isrc.as_deref())
        .or_else(|| play.isrc.as_deref().filter(|s| !s.is_empty()))
    {
        info["isrc"] = json!(isrc);
    }
    if let Some(id) = identity {
        info["recording_mbid"] = json!(id.recording);
        if let Some(rel) = id.release.as_deref() {
            info["release_mbid"] = json!(rel);
        }
        if let Some(artist) = id.artist.as_deref() {
            info["artist_mbids"] = json!([artist]);
        }
    }
    let mut metadata = json!({
        "artist_name": play.artist,
        "track_name": play.title,
        "additional_info": info,
    });
    if let Some(album) = play.release() {
        metadata["release_name"] = json!(album);
    }
    let mut item = json!({ "track_metadata": metadata });
    if timed {
        item["listened_at"] = json!(play.started_at_secs);
    }
    item
}

fn listenbrainz_submit(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
    kind: &str,
    payload: Value,
) -> Result<(), SendError> {
    let resp = client
        .post(format!("{}/1/submit-listens", listenbrainz_api(acc)))
        .header(AUTHORIZATION, format!("Token {}", acc.session))
        .json(&json!({
            "listen_type": kind,
            "payload": payload,
        }))
        .send()
        .map_err(|e| SendError::Transient(format!("Cannot reach ListenBrainz: {e}")))?;
    let status = resp.status();
    if status.is_success() {
        return Ok(());
    }
    let body = resp.text().unwrap_or_default();
    if status == StatusCode::BAD_REQUEST {
        return Err(SendError::Rejected(format!("{status}: {body}")));
    }
    Err(SendError::Transient(format!("{status}: {body}")))
}

fn maloja_scrobble(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
    play: &PlayRecord,
) -> Result<(), SendError> {
    let mut body = json!({
        "key": acc.session,
        "artists": [play.artist],
        "title": play.title,
        "time": play.started_at_secs,
    });
    if let Some(album) = play.release() {
        body["album"] = json!(album);
    }
    if let Some(secs) = play.seconds() {
        body["length"] = json!(secs);
    }
    let resp = client
        .post(format!("{}{MALOJA_API_PATH}/newscrobble", acc.server))
        .json(&body)
        .send()
        .map_err(|e| SendError::Transient(format!("Cannot reach Maloja: {e}")))?;
    let status = resp.status();
    let answer: Value = resp
        .json()
        .map_err(|e| SendError::Transient(format!("Invalid Maloja response ({status}): {e}")))?;
    let ok = answer
        .get("status")
        .and_then(Value::as_str)
        .is_some_and(|s| s == "success" || s == "ok");
    if ok {
        return Ok(());
    }
    let reason = answer
        .pointer("/error/desc")
        .and_then(Value::as_str)
        .unwrap_or("Maloja refused scrobble");
    if status.is_client_error()
        && status != StatusCode::UNAUTHORIZED
        && status != StatusCode::FORBIDDEN
        && status != StatusCode::REQUEST_TIMEOUT
        && status != StatusCode::TOO_MANY_REQUESTS
    {
        return Err(SendError::Rejected(format!("{status}: {reason}")));
    }
    Err(SendError::Transient(format!("{status}: {reason}")))
}

#[derive(Clone)]
struct TealTokens {
    did: String,
    access: String,
    refresh: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct TealCreated {
    did: String,
    handle: String,
    access_jwt: String,
    refresh_jwt: String,
}

impl TealTokens {
    fn from_created(created: TealCreated) -> Self {
        Self {
            did: created.did,
            access: created.access_jwt,
            refresh: created.refresh_jwt,
        }
    }
}

fn tealfm_cached_tokens(did: &str) -> Option<TealTokens> {
    let guard = TEAL_TOKENS.get_or_init(|| Mutex::new(None)).lock().ok()?;
    guard.as_ref().filter(|t| t.did == did).cloned()
}

fn tealfm_store_tokens(tokens: TealTokens) {
    if let Ok(mut guard) = TEAL_TOKENS.get_or_init(|| Mutex::new(None)).lock() {
        *guard = Some(tokens);
    }
}

fn tealfm_resolve_did(
    client: &reqwest::blocking::Client,
    identifier: &str,
) -> Result<String, String> {
    if identifier.starts_with("did:") {
        return Ok(identifier.to_string());
    }
    let handle = identifier.to_lowercase();
    if let Ok(resp) = client
        .get(format!("https://{handle}/.well-known/atproto-did"))
        .timeout(Duration::from_secs(5))
        .send()
        && resp.status().is_success()
        && let Ok(text) = resp.text()
    {
        let did = text.trim();
        if did.starts_with("did:") && !did.contains(char::is_whitespace) {
            return Ok(did.to_string());
        }
    }
    let resp = client
        .get(format!(
            "{TEAL_RESOLVER}/xrpc/com.atproto.identity.resolveHandle"
        ))
        .query(&[("handle", handle.as_str())])
        .send()
        .map_err(|e| format!("Cannot resolve handle: {e}"))?;
    if !resp.status().is_success() {
        return Err(format!(
            "Cannot resolve handle {handle} ({})",
            resp.status()
        ));
    }
    let body: Value = resp
        .json()
        .map_err(|e| format!("Invalid handle response: {e}"))?;
    body.get("did")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
        .ok_or_else(|| format!("No DID returned for {handle}"))
}

fn tealfm_resolve_pds(client: &reqwest::blocking::Client, did: &str) -> Result<String, String> {
    let url = if did.starts_with("did:plc:") {
        format!("{TEAL_PLC}/{did}")
    } else if let Some(host) = did.strip_prefix("did:web:") {
        format!("https://{}/.well-known/did.json", host.replace("%3A", ":"))
    } else {
        return Err(format!("Unsupported DID method: {did}"));
    };
    let resp = client
        .get(url)
        .send()
        .map_err(|e| format!("Cannot fetch DID document: {e}"))?;
    if !resp.status().is_success() {
        return Err(format!("DID directory refused lookup ({})", resp.status()));
    }
    let doc: Value = resp
        .json()
        .map_err(|e| format!("Invalid DID document: {e}"))?;
    let endpoint = doc
        .get("service")
        .and_then(Value::as_array)
        .and_then(|services| {
            services.iter().find(|s| {
                s.get("id")
                    .and_then(Value::as_str)
                    .is_some_and(|id| id.ends_with("#atproto_pds"))
                    && s.get("type").and_then(Value::as_str) == Some("AtprotoPersonalDataServer")
            })
        })
        .and_then(|s| s.get("serviceEndpoint"))
        .and_then(Value::as_str)
        .map(|s| s.trim_end_matches('/').to_string())
        .ok_or_else(|| format!("DID {did} names no PDS endpoint"))?;
    if !endpoint.starts_with("https://") {
        return Err("PDS endpoint must use HTTPS".to_string());
    }
    Ok(endpoint)
}

fn tealfm_create_session(
    client: &reqwest::blocking::Client,
    pds: &str,
    did: &str,
    password: &str,
) -> Result<TealCreated, String> {
    let resp = client
        .post(format!("{pds}/xrpc/com.atproto.server.createSession"))
        .json(&json!({ "identifier": did, "password": password }))
        .send()
        .map_err(|e| format!("Cannot reach ATProto PDS: {e}"))?;
    let status = resp.status();
    if !status.is_success() {
        let refusal: Value = resp.json().unwrap_or(Value::Null);
        let msg = refusal
            .get("message")
            .and_then(Value::as_str)
            .unwrap_or("Sign-in refused");
        return Err(format!("ATProto sign-in failed ({status}): {msg}"));
    }
    resp.json::<TealCreated>()
        .map_err(|e| format!("Invalid ATProto session response: {e}"))
}

fn tealfm_tokens(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
) -> Result<TealTokens, SendError> {
    if !acc.server.starts_with("https://") {
        return Err(SendError::Rejected("ATProto PDS is not HTTPS".to_string()));
    }
    if let Some(tokens) = tealfm_cached_tokens(&acc.key) {
        return Ok(tokens);
    }
    let created = tealfm_create_session(client, &acc.server, &acc.key, &acc.session)
        .map_err(SendError::Transient)?;
    let tokens = TealTokens::from_created(created);
    tealfm_store_tokens(tokens.clone());
    Ok(tokens)
}

fn tealfm_renew(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
    stale: &TealTokens,
) -> Result<TealTokens, SendError> {
    let refreshed = client
        .post(format!(
            "{}/xrpc/com.atproto.server.refreshSession",
            acc.server
        ))
        .bearer_auth(&stale.refresh)
        .send()
        .ok()
        .filter(|r| r.status().is_success())
        .and_then(|r| r.json::<TealCreated>().ok())
        .map(TealTokens::from_created);
    if let Some(tokens) = refreshed {
        tealfm_store_tokens(tokens.clone());
        return Ok(tokens);
    }
    let created = tealfm_create_session(client, &acc.server, &acc.key, &acc.session)
        .map_err(SendError::Transient)?;
    let tokens = TealTokens::from_created(created);
    tealfm_store_tokens(tokens.clone());
    Ok(tokens)
}

fn tealfm_write(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
    method: &str,
    body: &Value,
) -> Result<(), SendError> {
    let tokens = tealfm_tokens(client, acc)?;
    match tealfm_post(client, acc, method, &tokens.access, body)? {
        true => Ok(()),
        false => {
            let fresh = tealfm_renew(client, acc, &tokens)?;
            match tealfm_post(client, acc, method, &fresh.access, body)? {
                true => Ok(()),
                false => Err(SendError::Transient(format!(
                    "ATProto refused fresh session for {method}"
                ))),
            }
        }
    }
}

fn tealfm_post(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
    method: &str,
    access: &str,
    body: &Value,
) -> Result<bool, SendError> {
    let resp = client
        .post(format!("{}/xrpc/{method}", acc.server))
        .bearer_auth(access)
        .json(body)
        .send()
        .map_err(|e| SendError::Transient(format!("ATProto error: {e}")))?;
    let status = resp.status();
    if status.is_success() {
        return Ok(true);
    }
    let refusal: Value = resp.json().unwrap_or(Value::Null);
    let err_code = refusal.get("error").and_then(Value::as_str).unwrap_or("");
    if status == StatusCode::UNAUTHORIZED || matches!(err_code, "ExpiredToken" | "InvalidToken") {
        return Ok(false);
    }
    let msg = refusal.get("message").and_then(Value::as_str).unwrap_or("");
    if status == StatusCode::BAD_REQUEST {
        return Err(SendError::Rejected(format!(
            "{method} ({status}): {err_code} {msg}"
        )));
    }
    Err(SendError::Transient(format!(
        "{method} ({status}): {err_code} {msg}"
    )))
}

fn tealfm_now_playing(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
    play: &PlayRecord,
    position: Duration,
) -> Result<(), SendError> {
    let now = SystemTime::now();
    let lasts = if play.duration_secs == 0 {
        Duration::from_secs(TEAL_STATUS_FALLBACK_SECS)
    } else {
        Duration::from_secs(play.duration_secs).saturating_sub(position)
    };
    let identity = mb_identify(client, play);
    let item = tealfm_view(play, None, identity.as_ref());
    let record = json!({
        "$type": TEAL_STATUS,
        "time": format_iso8601(now),
        "expiry": format_iso8601(now + lasts),
        "item": item,
    });
    tealfm_write(
        client,
        acc,
        "com.atproto.repo.putRecord",
        &json!({
            "repo": acc.key,
            "collection": TEAL_STATUS,
            "rkey": TEAL_STATUS_KEY,
            "record": record,
        }),
    )
}

fn tealfm_stopped(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
) -> Result<(), SendError> {
    tealfm_write(
        client,
        acc,
        "com.atproto.repo.deleteRecord",
        &json!({
            "repo": acc.key,
            "collection": TEAL_STATUS,
            "rkey": TEAL_STATUS_KEY,
        }),
    )
}

fn tealfm_scrobble(
    client: &reqwest::blocking::Client,
    acc: &StoredScrobbleAccount,
    play: &PlayRecord,
) -> Result<(), SendError> {
    let identity = mb_identify(client, play);
    let at = UNIX_EPOCH + Duration::from_secs(play.started_at_secs.max(0) as u64);
    let mut record = tealfm_view(play, Some(format_iso8601(at)), identity.as_ref());
    record["$type"] = json!(TEAL_PLAY);
    let rkey = tealfm_tid(at);
    tealfm_write(
        client,
        acc,
        "com.atproto.repo.putRecord",
        &json!({
            "repo": acc.key,
            "collection": TEAL_PLAY,
            "rkey": rkey,
            "record": record,
        }),
    )
}

fn tealfm_view(
    play: &PlayRecord,
    played_time: Option<String>,
    identity: Option<&MbIdentity>,
) -> Value {
    let agent = format!("{TEAL_CLIENT} ({})", std::env::consts::OS);
    let mut artist_obj = json!({
        "artistName": clip_utf8(&play.artist, TEAL_NAME_LIMIT),
    });
    if let Some(mb_artist) = identity.and_then(|id| id.artist.as_deref()) {
        artist_obj["artistMbId"] = json!(format!("mbid:{mb_artist}"));
    }
    let mut view = json!({
        "trackName": clip_utf8(&play.title, TEAL_NAME_LIMIT),
        "artists": [artist_obj],
        "submissionClientAgent": agent,
    });
    if let Some(album) = play.release() {
        view["releaseName"] = json!(clip_utf8(album, TEAL_NAME_LIMIT));
    }
    if let Some(seconds) = play.seconds() {
        view["duration"] = json!(seconds);
    }
    if let Some(isrc) = identity
        .and_then(|id| id.isrc.as_deref())
        .or(play.isrc.as_deref())
    {
        view["isrc"] = json!(isrc);
    }
    if let Some(id) = identity {
        view["recordingMbId"] = json!(format!("mbid:{}", id.recording));
        if let Some(release) = &id.release {
            view["releaseMbId"] = json!(format!("mbid:{release}"));
        }
    }
    if let Some(played) = played_time {
        view["playedTime"] = json!(played);
    }
    view
}

#[derive(Clone, PartialEq, Eq)]
struct MbKey {
    artist: String,
    title: String,
    album: Option<String>,
    isrc: Option<String>,
    seconds: u64,
}

#[derive(Clone)]
struct MbIdentity {
    recording: String,
    release: Option<String>,
    artist: Option<String>,
    isrc: Option<String>,
}

fn mb_known(play: &PlayRecord) -> Option<MbIdentity> {
    let key = MbKey {
        artist: play.artist.clone(),
        title: play.title.clone(),
        album: play.album.clone(),
        isrc: play.isrc.clone(),
        seconds: play.duration_secs,
    };
    if let Ok(cache) = MB_CACHE.get_or_init(|| Mutex::new(VecDeque::new())).lock()
        && let Some((_, known)) = cache.iter().find(|(k, _)| k == &key)
    {
        return known.clone();
    }
    None
}

fn mb_identify(client: &reqwest::blocking::Client, play: &PlayRecord) -> Option<MbIdentity> {
    let key = MbKey {
        artist: play.artist.clone(),
        title: play.title.clone(),
        album: play.album.clone(),
        isrc: play.isrc.clone(),
        seconds: play.duration_secs,
    };
    if let Ok(cache) = MB_CACHE.get_or_init(|| Mutex::new(VecDeque::new())).lock()
        && let Some((_, known)) = cache.iter().find(|(k, _)| k == &key)
    {
        return known.clone();
    }
    let found = mb_lookup(client, play).ok().flatten();
    if let Ok(mut cache) = MB_CACHE.get_or_init(|| Mutex::new(VecDeque::new())).lock() {
        cache.retain(|(k, _)| k != &key);
        if cache.len() >= 32 {
            cache.pop_front();
        }
        cache.push_back((key, found.clone()));
    }
    found
}

fn mb_lookup(
    client: &reqwest::blocking::Client,
    play: &PlayRecord,
) -> Result<Option<MbIdentity>, String> {
    let titles = mb_titles(&play.title);
    if let Some(isrc) = play.isrc.as_deref().filter(|s| !s.is_empty()) {
        let recs = mb_recordings(client, &format!("isrc:\"{}\"", mb_quoted(isrc)))?;
        let chosen = recs
            .iter()
            .find(|r| {
                r.get("title")
                    .and_then(Value::as_str)
                    .is_some_and(|t| titles.contains(&mb_fold(t)))
            })
            .or_else(|| recs.first());
        if let Some(rec) = chosen {
            return Ok(mb_identity(client, rec, play));
        }
    }
    if titles.is_empty() {
        return Ok(None);
    }
    let terms = titles
        .iter()
        .map(|t| format!("recording:\"{}\"", mb_quoted(t)))
        .collect::<Vec<_>>()
        .join(" OR ");
    let query = format!("({terms}) AND artist:\"{}\"", mb_quoted(&play.artist));
    let recs = mb_recordings(client, &query)?;
    let chosen = mb_pick_recording(&recs, play, &titles);
    Ok(chosen.and_then(|rec| mb_identity(client, rec, play)))
}

fn mb_recordings(client: &reqwest::blocking::Client, query: &str) -> Result<Vec<Value>, String> {
    let body = mb_ask(
        client,
        MB_SEARCH,
        &[("query", query), ("fmt", "json"), ("limit", "10")],
    )?;
    Ok(body
        .get("recordings")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default())
}

fn mb_ask(
    client: &reqwest::blocking::Client,
    url: &str,
    query: &[(&str, &str)],
) -> Result<Value, String> {
    for attempt in 0..3 {
        if attempt > 0 {
            std::thread::sleep(Duration::from_secs(1));
        }
        mb_wait_turn();
        let resp = client
            .get(url)
            .header(USER_AGENT, MB_AGENT)
            .query(query)
            .timeout(Duration::from_secs(10))
            .send()
            .map_err(|e| format!("MusicBrainz error: {e}"))?;
        if resp.status() == StatusCode::SERVICE_UNAVAILABLE {
            continue;
        }
        if !resp.status().is_success() {
            return Err(format!("MusicBrainz returned {}", resp.status()));
        }
        return resp
            .json::<Value>()
            .map_err(|e| format!("Invalid MusicBrainz JSON: {e}"));
    }
    Err("MusicBrainz busy".to_string())
}

fn mb_wait_turn() {
    let cell = MB_LAST.get_or_init(|| Mutex::new(None));
    let mut last = cell
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    if let Some(sent) = *last {
        let due = sent + Duration::from_secs(1);
        let now = Instant::now();
        if due > now {
            std::thread::sleep(due - now);
        }
    }
    *last = Some(Instant::now());
}

fn mb_pick_recording<'a>(
    recs: &'a [Value],
    play: &PlayRecord,
    titles: &[String],
) -> Option<&'a Value> {
    // `titles` is ordered best-first so e.g. `Song - Live` beats studio `Song`.
    titles
        .iter()
        .find_map(|title| recs.iter().find(|rec| mb_matches(rec, play, title)))
}

fn mb_matches(rec: &Value, play: &PlayRecord, title: &str) -> bool {
    let artist = mb_fold(&play.artist);
    let credited = rec
        .get("artist-credit")
        .and_then(Value::as_array)
        .is_some_and(|list| {
            list.iter().any(|c| {
                let n = c.get("name").and_then(Value::as_str).unwrap_or("");
                let an = c
                    .pointer("/artist/name")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                mb_fold(n) == artist || mb_fold(an) == artist
            })
        });
    let length_ok = match (
        rec.get("length").and_then(Value::as_u64),
        play.duration_secs,
    ) {
        (Some(ms), secs) if secs > 0 => {
            Duration::from_millis(ms).abs_diff(Duration::from_secs(secs)) <= Duration::from_secs(10)
        }
        _ => true,
    };
    let title_ok = rec
        .get("title")
        .and_then(Value::as_str)
        .is_some_and(|t| mb_fold(t) == title);
    credited && length_ok && title_ok
}

fn mb_identity(
    client: &reqwest::blocking::Client,
    rec: &Value,
    play: &PlayRecord,
) -> Option<MbIdentity> {
    let rec_id = rec.get("id").and_then(Value::as_str)?.to_string();
    let artist_folded = mb_fold(&play.artist);
    let artist_id = rec
        .get("artist-credit")
        .and_then(Value::as_array)
        .and_then(|list| {
            list.iter().find(|c| {
                let n = c.get("name").and_then(Value::as_str).unwrap_or("");
                let an = c
                    .pointer("/artist/name")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                mb_fold(n) == artist_folded || mb_fold(an) == artist_folded
            })
        })
        .and_then(|c| c.pointer("/artist/id").and_then(Value::as_str))
        .map(str::to_string);
    let listed = mb_ask(
        client,
        MB_RELEASES,
        &[("recording", &rec_id), ("fmt", "json"), ("limit", "50")],
    )
    .ok()
    .and_then(|v| v.get("releases").and_then(Value::as_array).cloned())
    .unwrap_or_default();
    let fallback = rec
        .get("releases")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let pool = if listed.is_empty() {
        &fallback
    } else {
        &listed
    };
    let release = mb_best_release(pool, play);
    let isrc = play.isrc.clone().or_else(|| {
        rec.get("isrcs")
            .and_then(Value::as_array)
            .and_then(|a| a.first())
            .and_then(Value::as_str)
            .map(str::to_string)
    });
    Some(MbIdentity {
        recording: rec_id,
        release,
        artist: artist_id,
        isrc,
    })
}

fn mb_best_release(releases: &[Value], play: &PlayRecord) -> Option<String> {
    let album = play.release().map(mb_fold);
    releases
        .iter()
        .rev()
        .max_by_key(|r| {
            let status = r.get("status").and_then(Value::as_str);
            let title = r.get("title").and_then(Value::as_str).unwrap_or("");
            let front = r
                .pointer("/cover-art-archive/front")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            (
                status != Some("Pseudo-Release"),
                album.as_deref() == Some(mb_fold(title).as_str()),
                front,
                status == Some("Official"),
            )
        })
        .and_then(|r| r.get("id").and_then(Value::as_str))
        .map(str::to_string)
}

fn mb_titles(title: &str) -> Vec<String> {
    let bare = mb_unfeatured(title);
    let mut out = vec![mb_fold(title), mb_fold(&bare)];
    if let Some((before, _)) = bare.split_once(" - ") {
        out.push(mb_fold(before));
    }
    out.retain(|s| !s.is_empty());
    out.dedup();
    out
}

fn mb_unfeatured(title: &str) -> String {
    let mut kept = String::with_capacity(title.len());
    let mut rest = title;
    while let Some(open) = rest.find(['(', '[']) {
        let close = if rest.as_bytes()[open] == b'(' {
            ')'
        } else {
            ']'
        };
        let Some(len) = rest[open..].find(close) else {
            break;
        };
        let inside = rest[open + 1..open + len].trim_start().to_lowercase();
        let feat = ["feat.", "feat ", "featuring ", "ft.", "ft ", "with "]
            .iter()
            .any(|w| inside.starts_with(w));
        kept.push_str(&rest[..open]);
        if !feat {
            kept.push_str(&rest[open..=open + len]);
        }
        rest = &rest[open + len + 1..];
    }
    kept.push_str(rest);
    kept
}

fn mb_fold(text: &str) -> String {
    let plain = text
        .replace(['’', '‘', 'ʼ', '＇'], "'")
        .replace(['“', '”'], "\"")
        .replace(['‐', '‑', '–', '—'], "-")
        .replace('…', "...");
    plain
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .to_lowercase()
}

fn mb_quoted(text: &str) -> String {
    text.replace('\\', "\\\\").replace('"', "\\\"")
}

fn clip_utf8(text: &str, max_bytes: usize) -> &str {
    if text.len() <= max_bytes {
        return text;
    }
    let end = (0..=max_bytes)
        .rev()
        .find(|&idx| text.is_char_boundary(idx))
        .unwrap_or(0);
    &text[..end]
}

fn tealfm_tid(at: SystemTime) -> String {
    let since = at.duration_since(UNIX_EPOCH).unwrap_or_default();
    let micros = u64::try_from(since.as_micros()).unwrap_or(u64::MAX) & ((1 << 53) - 1);
    let mut value = (micros << 10) | u64::from(since.subsec_nanos() % 1000);
    let mut key = [TID_ALPHABET[0]; 13];
    for slot in key.iter_mut().rev() {
        *slot = TID_ALPHABET[(value & 31) as usize];
        value >>= 5;
    }
    key.iter().map(|&b| char::from(b)).collect()
}

fn format_iso8601(time: SystemTime) -> String {
    let since = time.duration_since(UNIX_EPOCH).unwrap_or_default();
    let total_secs = since.as_secs() as i64;
    let millis = since.subsec_millis();
    let days = total_secs.div_euclid(86_400);
    let secs_of_day = total_secs.rem_euclid(86_400);
    let hour = secs_of_day / 3600;
    let min = (secs_of_day % 3600) / 60;
    let sec = secs_of_day % 60;
    let (year, month, day) = civil_from_days(days);
    format!("{year:04}-{month:02}-{day:02}T{hour:02}:{min:02}:{sec:02}.{millis:03}Z")
}

fn civil_from_days(days: i64) -> (i64, u32, u32) {
    let z = days + 719_468;
    let era = if z >= 0 { z } else { z - 146_096 } / 146_097;
    let doe = (z - era * 146_097) as u64;
    let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146_096) / 365;
    let y = yoe as i64 + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = doy - (153 * mp + 2) / 5 + 1;
    let m = if mp < 10 { mp + 3 } else { mp - 9 };
    let year = if m <= 2 { y + 1 } else { y };
    (year, m as u32, d as u32)
}

fn normalize_root(url: &str) -> String {
    let url = url.trim().trim_end_matches('/');
    if url.is_empty() || url.contains("://") {
        url.to_string()
    } else {
        format!("https://{url}")
    }
}

fn url_host(url: &str) -> String {
    url.split_once("://")
        .map(|(_, rest)| rest)
        .unwrap_or(url)
        .split('/')
        .next()
        .unwrap_or(url)
        .to_string()
}

fn percent_encode_component(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    for byte in input.bytes() {
        match byte {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                out.push(byte as char);
            }
            _ => out.push_str(&format!("%{byte:02X}")),
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn play_threshold_follows_scrobble_rules() {
        let short = PlayRecord {
            artist: "A".to_string(),
            title: "T".to_string(),
            album: None,
            duration_secs: 29,
            started_at_secs: 100,
            isrc: None,
        };
        assert!(!short.earned_for("lastfm", 29));

        let mid = PlayRecord {
            artist: "A".to_string(),
            title: "T".to_string(),
            album: None,
            duration_secs: 100,
            started_at_secs: 100,
            isrc: None,
        };
        assert!(!mid.earned_for("lastfm", 49));
        assert!(mid.earned_for("lastfm", 50));
        assert!(!mid.earned_for("tealfm", 60));
        assert!(mid.earned_for("tealfm", 97));

        let long = PlayRecord {
            artist: "A".to_string(),
            title: "T".to_string(),
            album: None,
            duration_secs: 600,
            started_at_secs: 100,
            isrc: None,
        };
        assert!(!long.earned_for("lastfm", 239));
        assert!(long.earned_for("lastfm", 240));
        assert!(long.earned_for("tealfm", 240));
    }

    #[test]
    fn audioscrobbler_signature_matches_md5() {
        let mut form = vec![
            ("method".to_string(), "auth.getSession".to_string()),
            ("api_key".to_string(), "key".to_string()),
            ("token".to_string(), "tok".to_string()),
        ];
        form.sort_by(|a, b| a.0.cmp(&b.0));
        assert_eq!(audioscrobbler_sig(&form, "sec").len(), 32);
    }

    #[test]
    fn iso8601_formats_epoch_and_modern_date() {
        assert_eq!(format_iso8601(UNIX_EPOCH), "1970-01-01T00:00:00.000Z");
        let ts = UNIX_EPOCH + Duration::from_millis(1_700_000_000_123);
        assert_eq!(format_iso8601(ts), "2023-11-14T22:13:20.123Z");
    }

    #[test]
    fn tid_is_13_chars_base32_sortable() {
        let t1 = tealfm_tid(UNIX_EPOCH + Duration::from_secs(1_000_000));
        let t2 = tealfm_tid(UNIX_EPOCH + Duration::from_secs(1_000_001));
        assert_eq!(t1.len(), 13);
        assert!(t2 > t1);
    }

    #[test]
    fn backlog_stores_and_clears_per_service() {
        let dir = std::env::temp_dir().join(format!(
            "sonora_scrobble_test_{}",
            SystemTime::now()
                .duration_since(UNIX_EPOCH)
                .unwrap()
                .as_nanos()
        ));
        std::fs::create_dir_all(&dir).unwrap();
        let data_dir = dir.to_string_lossy().to_string();

        let acc = StoredScrobbleAccount {
            key: String::new(),
            secret: String::new(),
            session: "tok".to_string(),
            server: "http://127.0.0.1:9".to_string(),
            name: "test".to_string(),
            enabled: true,
            key_refused: false,
        };
        save_account(&data_dir, "maloja", &acc).unwrap();
        let track = ScrobbleTrackInput {
            title: "Song".to_string(),
            artist: "Artist".to_string(),
            album: Some("Album".to_string()),
            duration_ms: 180_000,
            started_at_secs: 1_700_000_000,
            isrc: None,
        };
        let queued = scrobble_submit_play_impl(&data_dir, &track, 100_000);
        assert_eq!(queued, 1);
        assert!(scrobble_disconnect_impl(&data_dir, "maloja"));
        let list = scrobble_list_services_impl(&data_dir);
        assert!(!list.iter().find(|s| s.id == "maloja").unwrap().linked);
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn mb_pick_recording_prefers_exact_title_over_stripped() {
        let play = PlayRecord {
            title: "Song - Live".to_string(),
            artist: "Artist".to_string(),
            album: None,
            duration_secs: 200,
            started_at_secs: 0,
            isrc: None,
        };
        let recs = vec![
            json!({"id": "studio", "title": "Song", "length": 200_000, "artist-credit": [{"name": "Artist"}]}),
            json!({"id": "live", "title": "Song - Live", "length": 200_000, "artist-credit": [{"name": "Artist"}]}),
        ];
        let titles = mb_titles(&play.title);
        let picked = mb_pick_recording(&recs, &play, &titles).unwrap();
        assert_eq!(picked.get("id").and_then(Value::as_str), Some("live"));
    }
}
