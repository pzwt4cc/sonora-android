use std::collections::{HashMap, HashSet};
use std::sync::Mutex;
use std::time::Duration;

use reqwest::Method;
use rusqlite::{OptionalExtension as _, params};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use crate::auth::{StoredSession, http_client, load_session, now_secs, save_session};
use crate::provider::{
    RemoteAlbum, RemoteArtist, RemoteArtistDetail, RemoteGenre, RemoteGenreDetail,
    RemoteGenreSection, RemotePlaylist, RemoteSearchResults, RemoteTrack, SonoraError, StreamInfo,
};

const SC_API: &str = "https://api-v2.soundcloud.com";
const SC_WEB: &str = "https://soundcloud.com";
const SC_AGENT: &str = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15";
const SC_CLIENT_ID_KEY: &str = "soundcloud_client_id";
const SC_CLIENT_ID_TTL_SECS: i64 = 3 * 24 * 3600;
const SC_MAX_PAGES: usize = 15;
const SC_BATCH_SIZE: usize = 50;

static REFRESH_LOCK: Mutex<()> = Mutex::new(());

#[derive(Serialize, Deserialize)]
struct CachedClientId {
    id: String,
    read_at: i64,
}

pub(crate) fn extract_soundcloud_cookies(
    raw: &str,
) -> Result<(String, String, Option<String>), String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err("missing SoundCloud oauth_token".to_string());
    }
    let mut pairs: Vec<(String, String)> = Vec::new();
    let mut oauth_token: Option<String> = None;
    let mut datadome: Option<String> = None;

    if trimmed.contains('=') {
        for part in trimmed.split(';') {
            let part = part.trim();
            let Some((k, v)) = part.split_once('=') else {
                continue;
            };
            let key = k.trim();
            let val = v.trim();
            if key.is_empty() || val.is_empty() || key.contains(char::is_whitespace) {
                continue;
            }
            if key == "oauth_token" {
                oauth_token = Some(val.to_string());
            } else if key == "datadome" {
                datadome = Some(val.to_string());
            }
            if let Some(existing) = pairs.iter_mut().find(|(ek, _)| ek == key) {
                existing.1 = val.to_string();
            } else {
                pairs.push((key.to_string(), val.to_string()));
            }
        }
    } else if valid_bare_token(trimmed) {
        oauth_token = Some(trimmed.to_string());
        pairs.push(("oauth_token".to_string(), trimmed.to_string()));
    }

    let token = oauth_token.ok_or_else(|| "missing SoundCloud oauth_token cookie".to_string())?;
    if !valid_bare_token(&token) {
        return Err("invalid SoundCloud oauth_token".to_string());
    }
    let cookie_header = pairs
        .into_iter()
        .map(|(k, v)| format!("{k}={v}"))
        .collect::<Vec<_>>()
        .join("; ");
    Ok((cookie_header, token, datadome))
}

fn valid_bare_token(s: &str) -> bool {
    s.len() >= 20
        && s.bytes()
            .all(|b| b.is_ascii_alphanumeric() || matches!(b, b'-' | b'_' | b'.'))
}

fn merge_cookie_jar(jar: &str, set_cookies: &[String]) -> (String, Option<String>, Option<String>) {
    let mut pairs: Vec<(String, String)> = Vec::new();
    for part in jar.split(';') {
        let part = part.trim();
        if let Some((k, v)) = part.split_once('=') {
            let key = k.trim();
            let val = v.trim();
            if !key.is_empty() && !val.is_empty() {
                pairs.push((key.to_string(), val.to_string()));
            }
        }
    }
    let mut new_oauth: Option<String> = None;
    let mut new_datadome: Option<String> = None;
    for header in set_cookies {
        let first = header.split(';').next().unwrap_or("").trim();
        let Some((k, v)) = first.split_once('=') else {
            continue;
        };
        let key = k.trim();
        let val = v.trim();
        if key.is_empty() || val.is_empty() {
            continue;
        }
        if key == "oauth_token" {
            new_oauth = Some(val.to_string());
        } else if key == "datadome" {
            new_datadome = Some(val.to_string());
        }
        if let Some(existing) = pairs.iter_mut().find(|(ek, _)| ek == key) {
            existing.1 = val.to_string();
        } else {
            pairs.push((key.to_string(), val.to_string()));
        }
    }
    let merged = pairs
        .into_iter()
        .map(|(k, v)| format!("{k}={v}"))
        .collect::<Vec<_>>()
        .join("; ");
    (merged, new_oauth, new_datadome)
}

fn is_soundcloud_url(url: &str) -> bool {
    let Some(rest) = url.strip_prefix("https://") else {
        return false;
    };
    let host = rest.split(['/', '?', '#']).next().unwrap_or("");
    host == "soundcloud.com" || host.ends_with(".soundcloud.com")
}

fn extract_asset_urls(html: &str) -> Vec<String> {
    let mut urls = Vec::new();
    let needle = "https://a-v2.sndcdn.com/assets/";
    let mut rest = html;
    while let Some(pos) = rest.find(needle) {
        let start = &rest[pos..];
        let end = start
            .find(['"', '\'', '<', '>', ' ', '\n', '\r'])
            .unwrap_or(start.len());
        let candidate = &start[..end];
        if candidate.ends_with(".js") && !urls.iter().any(|u| u == candidate) {
            urls.push(candidate.to_string());
        }
        rest = &start[end..];
    }
    urls
}

fn scan_client_id(js: &str) -> Option<String> {
    let needles = ["client_id:\"", "client_id:'", "client_id=\""];
    for needle in needles {
        let mut rest = js;
        while let Some(pos) = rest.find(needle) {
            let after = &rest[pos + needle.len()..];
            if after.len() >= 32 {
                let candidate = &after[..32];
                let next_char = after.as_bytes().get(32).copied();
                if candidate.bytes().all(|b| b.is_ascii_alphanumeric())
                    && matches!(next_char, Some(b'"' | b'\'' | b'&' | b' ' | b',' | b'}'))
                {
                    return Some(candidate.to_string());
                }
            }
            rest = after;
        }
    }
    None
}

pub(crate) fn soundcloud_client_id(data_dir: &str, fresh: bool) -> Result<String, String> {
    if let Ok(env_id) = std::env::var("SONORA_SOUNDCLOUD_CLIENT_ID") {
        let trimmed = env_id.trim();
        if trimmed.len() == 32 && trimmed.bytes().all(|b| b.is_ascii_alphanumeric()) {
            return Ok(trimmed.to_string());
        }
    }
    if !fresh && let Ok(conn) = crate::open_database(data_dir) {
        let cached: Option<String> = conn
            .query_row(
                "SELECT value FROM app_state WHERE key = ?1",
                params![SC_CLIENT_ID_KEY],
                |row| row.get(0),
            )
            .optional()
            .ok()
            .flatten();
        if let Some(raw) = cached
            && let Ok(entry) = serde_json::from_str::<CachedClientId>(&raw)
            && !entry.id.is_empty()
            && now_secs().saturating_sub(entry.read_at) < SC_CLIENT_ID_TTL_SECS
        {
            return Ok(entry.id);
        }
    }

    let client = http_client()?;
    let html = client
        .get(SC_WEB)
        .header("User-Agent", SC_AGENT)
        .header("Accept", "text/html,application/xhtml+xml")
        .send()
        .map_err(|e| format!("failed to load SoundCloud page: {e}"))?
        .text()
        .map_err(|e| format!("failed to read SoundCloud page: {e}"))?;

    let assets = extract_asset_urls(&html);
    for asset_url in assets.into_iter().rev().take(12) {
        let Ok(resp) = client.get(&asset_url).header("User-Agent", SC_AGENT).send() else {
            continue;
        };
        let Ok(js) = resp.text() else {
            continue;
        };
        if let Some(id) = scan_client_id(&js) {
            if let Ok(conn) = crate::open_database(data_dir) {
                let entry = CachedClientId {
                    id: id.clone(),
                    read_at: now_secs(),
                };
                if let Ok(json) = serde_json::to_string(&entry) {
                    let _ = conn.execute(
                        "INSERT INTO app_state (key, value) VALUES (?1, ?2)
                         ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                        params![SC_CLIENT_ID_KEY, json],
                    );
                }
            }
            return Ok(id);
        }
    }
    Err("could not extract SoundCloud client_id".to_string())
}

fn append_client_id(url: &str, client_id: &str) -> String {
    if url.contains("client_id=") {
        return url.to_string();
    }
    if url.contains('?') {
        format!("{url}&client_id={client_id}")
    } else {
        format!("{url}?client_id={client_id}")
    }
}

fn collect_set_cookies(headers: &reqwest::header::HeaderMap) -> Vec<String> {
    let mut out = Vec::new();
    for name in ["set-cookie", "x-set-cookie"] {
        for val in headers.get_all(name) {
            if let Ok(s) = val.to_str() {
                out.push(s.to_string());
            }
        }
    }
    out
}

pub(crate) fn fetch_soundcloud_me(
    data_dir: &str,
    cookies: &str,
    oauth_token: &str,
    datadome: Option<&str>,
) -> Result<(u64, String, Option<String>), String> {
    let client_id = soundcloud_client_id(data_dir, false)?;
    let client = http_client()?;
    let url = append_client_id(&format!("{SC_API}/me"), &client_id);
    let mut req = client
        .get(&url)
        .header("Accept", "application/json, text/javascript, */*; q=0.1")
        .header("Authorization", format!("OAuth {oauth_token}"))
        .header("Origin", SC_WEB)
        .header("Referer", format!("{SC_WEB}/"))
        .header("User-Agent", SC_AGENT)
        .header("sec-fetch-dest", "empty")
        .header("sec-fetch-mode", "cors")
        .header("sec-fetch-site", "same-site")
        .header("Cookie", cookies);
    if let Some(dd) = datadome.filter(|s| !s.is_empty()) {
        req = req.header("x-datadome-clientid", dd);
    }
    let resp = req
        .send()
        .map_err(|e| format!("SoundCloud /me failed: {e}"))?;
    if !resp.status().is_success() {
        return Err(format!("SoundCloud auth failed ({})", resp.status()));
    }
    let body: Value = resp
        .json()
        .map_err(|e| format!("invalid SoundCloud /me response: {e}"))?;
    let user_id = body
        .get("id")
        .and_then(Value::as_u64)
        .ok_or_else(|| "missing SoundCloud user id".to_string())?;
    let username = body
        .get("full_name")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .or_else(|| {
            body.get("username")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
        })
        .unwrap_or("SoundCloud")
        .to_string();
    let avatar_url = size_artwork(body.get("avatar_url").and_then(Value::as_str), "t300x300");
    Ok((user_id, username, avatar_url))
}

fn renew_soundcloud_session(
    data_dir: &str,
    cookies: &str,
    datadome: Option<&str>,
    user_id: u64,
    username: &str,
    avatar_url: Option<&str>,
) -> Result<(String, String, Option<String>), SonoraError> {
    let _guard = REFRESH_LOCK
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    let client = http_client().map_err(|e| SonoraError::Network { reason: e })?;
    let endpoints = [
        "https://soundcloud.com/n/api/refresh-token",
        "https://api-v2.soundcloud.com/-/refresh-token",
    ];
    for endpoint in endpoints {
        let mut req = client
            .post(endpoint)
            .header("Origin", SC_WEB)
            .header("Referer", format!("{SC_WEB}/"))
            .header("User-Agent", SC_AGENT)
            .header("Cookie", cookies);
        if let Some(dd) = datadome.filter(|s| !s.is_empty()) {
            req = req.header("x-datadome-clientid", dd);
        }
        let Ok(resp) = req.send() else {
            continue;
        };
        if !resp.status().is_success() {
            continue;
        }
        let set_cookies = collect_set_cookies(resp.headers());
        let (merged_cookies, maybe_oauth, maybe_dd) = merge_cookie_jar(cookies, &set_cookies);
        let body_oauth = resp.json::<Value>().ok().and_then(|v| {
            v.get("oauth_token")
                .or_else(|| v.get("access_token"))
                .and_then(Value::as_str)
                .map(str::to_string)
        });
        let Some(new_oauth) = maybe_oauth.or(body_oauth) else {
            continue;
        };
        let new_dd = maybe_dd.or_else(|| datadome.map(str::to_string));
        let updated = StoredSession::SoundCloud {
            cookies: merged_cookies.clone(),
            oauth_token: new_oauth.clone(),
            datadome: new_dd.clone(),
            user_id,
            username: username.to_string(),
            avatar_url: avatar_url.map(str::to_string),
        };
        let _ = save_session(data_dir, "soundcloud", updated);
        return Ok((merged_cookies, new_oauth, new_dd));
    }
    Err(SonoraError::AuthExpired {
        reason: "SoundCloud session expired".to_string(),
    })
}

struct SoundCloudSession {
    cookies: String,
    oauth_token: String,
    datadome: Option<String>,
    user_id: u64,
    username: String,
    avatar_url: Option<String>,
}

fn load_sc_session(data_dir: &str) -> Result<SoundCloudSession, SonoraError> {
    match load_session(data_dir, "soundcloud") {
        Some(StoredSession::SoundCloud {
            cookies,
            oauth_token,
            datadome,
            user_id,
            username,
            avatar_url,
        }) => Ok(SoundCloudSession {
            cookies,
            oauth_token,
            datadome,
            user_id,
            username,
            avatar_url,
        }),
        _ => Err(SonoraError::NotSignedIn {
            provider: "soundcloud".to_string(),
        }),
    }
}

fn soundcloud_call_json(
    data_dir: &str,
    method: Method,
    url: &str,
    body_json: Option<&Value>,
) -> Result<Value, SonoraError> {
    if !is_soundcloud_url(url) {
        return Err(SonoraError::Network {
            reason: "disallowed SoundCloud URL".to_string(),
        });
    }
    let SoundCloudSession {
        mut cookies,
        mut oauth_token,
        mut datadome,
        user_id,
        username,
        avatar_url,
    } = load_sc_session(data_dir)?;
    let mut client_id =
        soundcloud_client_id(data_dir, false).map_err(|e| SonoraError::Network { reason: e })?;
    let client = http_client().map_err(|e| SonoraError::Network { reason: e })?;

    let mut refreshed_token = false;
    let mut refreshed_client_id = false;
    let mut retried_429 = false;

    loop {
        let full_url = append_client_id(url, &client_id);
        let mut req = client
            .request(method.clone(), &full_url)
            .header("Accept", "application/json, text/javascript, */*; q=0.1")
            .header("Authorization", format!("OAuth {oauth_token}"))
            .header("Origin", SC_WEB)
            .header("Referer", format!("{SC_WEB}/"))
            .header("User-Agent", SC_AGENT)
            .header("sec-fetch-dest", "empty")
            .header("sec-fetch-mode", "cors")
            .header("sec-fetch-site", "same-site")
            .header("Cookie", &cookies);
        if let Some(dd) = datadome.as_deref().filter(|s| !s.is_empty()) {
            req = req.header("x-datadome-clientid", dd);
        }
        if let Some(payload) = body_json {
            req = req.json(payload);
        }
        let resp = req.send().map_err(|e| SonoraError::Network {
            reason: e.to_string(),
        })?;
        let status = resp.status();
        let is_datadome_block = status.as_u16() == 403 && resp.headers().contains_key("x-datadome");
        if !is_datadome_block {
            let set_cookies = collect_set_cookies(resp.headers());
            if !set_cookies.is_empty() {
                let (merged, maybe_oauth, maybe_dd) = merge_cookie_jar(&cookies, &set_cookies);
                let changed = merged != cookies || maybe_oauth.is_some() || maybe_dd.is_some();
                cookies = merged;
                if let Some(tok) = maybe_oauth {
                    oauth_token = tok;
                }
                if let Some(dd) = maybe_dd {
                    datadome = Some(dd);
                }
                if changed {
                    let _ = save_session(
                        data_dir,
                        "soundcloud",
                        StoredSession::SoundCloud {
                            cookies: cookies.clone(),
                            oauth_token: oauth_token.clone(),
                            datadome: datadome.clone(),
                            user_id,
                            username: username.clone(),
                            avatar_url: avatar_url.clone(),
                        },
                    );
                }
            }
        }
        if status.as_u16() == 401 {
            if !refreshed_token {
                refreshed_token = true;
                if let Ok((new_c, new_t, new_dd)) = renew_soundcloud_session(
                    data_dir,
                    &cookies,
                    datadome.as_deref(),
                    user_id,
                    &username,
                    avatar_url.as_deref(),
                ) {
                    cookies = new_c;
                    oauth_token = new_t;
                    datadome = new_dd;
                    continue;
                }
            }
            if !refreshed_client_id {
                refreshed_client_id = true;
                if let Ok(fresh_id) = soundcloud_client_id(data_dir, true) {
                    client_id = fresh_id;
                    continue;
                }
            }
            return Err(SonoraError::AuthExpired {
                reason: "SoundCloud authentication expired".to_string(),
            });
        }
        if status.as_u16() == 429 && !retried_429 {
            retried_429 = true;
            let wait = resp
                .headers()
                .get("retry-after")
                .and_then(|v| v.to_str().ok())
                .and_then(|s| s.parse::<u64>().ok())
                .unwrap_or(2)
                .min(10);
            std::thread::sleep(Duration::from_secs(wait));
            continue;
        }
        if is_datadome_block {
            return Err(SonoraError::Network {
                reason: "SoundCloud anti-bot challenge required; please sign in again".to_string(),
            });
        }
        if !status.is_success() {
            return Err(SonoraError::Network {
                reason: format!("SoundCloud API error ({status})"),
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

fn size_artwork(url: Option<&str>, size: &str) -> Option<String> {
    let raw = url?.trim();
    if raw.is_empty() || raw.contains("default_avatar") {
        return None;
    }
    let clean = raw.replace("http://", "https://");
    for token in [
        "-large.",
        "-t500x500.",
        "-t300x300.",
        "-t200x200.",
        "-t120x120.",
        "-badge.",
        "-small.",
        "-tiny.",
    ] {
        if let Some(pos) = clean.rfind(token) {
            let ext = &clean[pos + token.len()..];
            return Some(format!("{}-{size}.{ext}", &clean[..pos]));
        }
    }
    Some(clean)
}

fn is_playable_track(item: &Value) -> bool {
    if item.get("streamable").and_then(Value::as_bool) == Some(false) {
        return false;
    }
    if let Some(policy) = item.get("policy").and_then(Value::as_str)
        && matches!(policy, "BLOCK" | "SNIP")
    {
        return false;
    }
    true
}

fn parse_sc_track(item: &Value) -> Option<RemoteTrack> {
    if !is_playable_track(item) {
        return None;
    }
    let id = item.get("id").and_then(Value::as_u64)?.to_string();
    let title = item
        .get("title")
        .and_then(Value::as_str)?
        .trim()
        .to_string();
    if title.is_empty() {
        return None;
    }
    let artist = item
        .get("publisher_metadata")
        .and_then(|pm| pm.get("artist"))
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .or_else(|| {
            item.get("user")
                .and_then(|u| u.get("username"))
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
        })
        .unwrap_or("SoundCloud")
        .to_string();
    let album = item
        .get("publisher_metadata")
        .and_then(|pm| pm.get("album_title"))
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("")
        .to_string();
    let duration_ms = item
        .get("full_duration")
        .or_else(|| item.get("duration"))
        .and_then(Value::as_u64)
        .unwrap_or(0);
    let artwork_url = size_artwork(item.get("artwork_url").and_then(Value::as_str), "t500x500")
        .or_else(|| {
            size_artwork(
                item.get("user")
                    .and_then(|u| u.get("avatar_url"))
                    .and_then(Value::as_str),
                "t500x500",
            )
        });
    let explicit = item
        .pointer("/publisher_metadata/explicit")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    Some(RemoteTrack {
        id,
        title,
        artist,
        album,
        duration_ms,
        artwork_url,
        provider: "soundcloud".to_string(),
        explicit,
    })
}

fn sc_release_type(set: &Value) -> String {
    match set
        .get("set_type")
        .and_then(Value::as_str)
        .map(str::to_ascii_lowercase)
        .as_deref()
    {
        Some("ep") => "ep".to_string(),
        Some("single") => "single".to_string(),
        Some("compilation") => "compilation".to_string(),
        _ => "album".to_string(),
    }
}

fn parse_sc_year(val: &Value) -> Option<u32> {
    val.get("release_date")
        .or_else(|| val.get("display_date"))
        .or_else(|| val.get("created_at"))
        .and_then(Value::as_str)
        .and_then(|s| s.get(..4))
        .and_then(|y| y.parse::<u32>().ok())
}

fn parse_sc_playlist(item: &Value) -> Option<RemotePlaylist> {
    let id = item
        .get("urn")
        .and_then(Value::as_str)
        .filter(|u| u.starts_with("soundcloud:system-playlists:"))
        .map(str::to_string)
        .or_else(|| {
            item.get("id")
                .and_then(Value::as_u64)
                .map(|n| n.to_string())
        })
        .or_else(|| item.get("id").and_then(Value::as_str).map(str::to_string))?;
    let title = item
        .get("title")
        .and_then(Value::as_str)?
        .trim()
        .to_string();
    if title.is_empty() {
        return None;
    }
    let subtitle = item
        .get("user")
        .and_then(|u| u.get("username"))
        .and_then(Value::as_str)
        .or_else(|| item.get("short_description").and_then(Value::as_str))
        .unwrap_or("")
        .to_string();
    let track_count = item
        .get("track_count")
        .and_then(Value::as_u64)
        .and_then(|n| u32::try_from(n).ok())
        .unwrap_or_else(|| {
            item.get("tracks")
                .and_then(Value::as_array)
                .map(|a| a.len() as u32)
                .unwrap_or(0)
        });
    let artwork_url = size_artwork(item.get("artwork_url").and_then(Value::as_str), "t500x500")
        .or_else(|| {
            item.get("tracks")
                .and_then(Value::as_array)
                .and_then(|arr| arr.first())
                .and_then(|t| {
                    size_artwork(t.get("artwork_url").and_then(Value::as_str), "t500x500")
                })
        })
        .or_else(|| {
            size_artwork(
                item.get("user")
                    .and_then(|u| u.get("avatar_url"))
                    .and_then(Value::as_str),
                "t500x500",
            )
        });
    Some(RemotePlaylist {
        id,
        title,
        subtitle,
        track_count,
        artwork_url,
        provider: "soundcloud".to_string(),
    })
}

fn parse_sc_album(item: &Value) -> Option<RemoteAlbum> {
    let id = item.get("id").and_then(Value::as_u64)?.to_string();
    let title = item
        .get("title")
        .and_then(Value::as_str)?
        .trim()
        .to_string();
    if title.is_empty() {
        return None;
    }
    let artist = item
        .get("user")
        .and_then(|u| u.get("username"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    let artwork_url = size_artwork(item.get("artwork_url").and_then(Value::as_str), "t500x500")
        .or_else(|| {
            item.get("tracks")
                .and_then(Value::as_array)
                .and_then(|arr| arr.first())
                .and_then(|t| {
                    size_artwork(t.get("artwork_url").and_then(Value::as_str), "t500x500")
                })
        });
    Some(RemoteAlbum {
        id,
        title,
        artist,
        year: parse_sc_year(item),
        artwork_url,
        provider: "soundcloud".to_string(),
        release_type: sc_release_type(item),
    })
}

fn parse_sc_artist(item: &Value) -> Option<RemoteArtist> {
    let id = item.get("id").and_then(Value::as_u64)?.to_string();
    let name = item
        .get("username")
        .or_else(|| item.get("full_name"))
        .and_then(Value::as_str)?
        .trim()
        .to_string();
    if name.is_empty() {
        return None;
    }
    let followers = item
        .get("followers_count")
        .and_then(Value::as_u64)
        .unwrap_or(0);
    let subtitle = if followers > 0 {
        format!("{followers} followers")
    } else {
        String::new()
    };
    let artwork_url = size_artwork(item.get("avatar_url").and_then(Value::as_str), "t500x500");
    Some(RemoteArtist {
        id,
        name,
        subtitle,
        artwork_url,
        provider: "soundcloud".to_string(),
    })
}

fn paginate_collection(
    data_dir: &str,
    initial_url: &str,
    max_pages: usize,
) -> Result<Vec<Value>, SonoraError> {
    let mut items = Vec::new();
    let mut next_url = Some(initial_url.to_string());
    let mut pages = 0usize;
    while let Some(url) = next_url.take() {
        if pages >= max_pages || !is_soundcloud_url(&url) {
            break;
        }
        pages += 1;
        let body = soundcloud_call_json(data_dir, Method::GET, &url, None)?;
        if let Some(arr) = body.get("collection").and_then(Value::as_array) {
            items.extend(arr.iter().cloned());
        } else if let Some(arr) = body.as_array() {
            items.extend(arr.iter().cloned());
        }
        next_url = body
            .get("next_href")
            .and_then(Value::as_str)
            .filter(|s| !s.is_empty() && is_soundcloud_url(s))
            .map(str::to_string);
    }
    Ok(items)
}

fn hydrate_tracks(data_dir: &str, raw_tracks: &[Value]) -> Result<Vec<RemoteTrack>, SonoraError> {
    let mut stub_ids: Vec<u64> = Vec::new();
    for item in raw_tracks {
        if item.get("title").is_none()
            && let Some(id) = item.get("id").and_then(Value::as_u64)
        {
            stub_ids.push(id);
        }
    }
    let mut hydrated: HashMap<u64, Value> = HashMap::new();
    for chunk in stub_ids.chunks(SC_BATCH_SIZE) {
        let ids_str = chunk
            .iter()
            .map(u64::to_string)
            .collect::<Vec<_>>()
            .join(",");
        let url = format!("{SC_API}/tracks?ids={ids_str}");
        if let Ok(body) = soundcloud_call_json(data_dir, Method::GET, &url, None)
            && let Some(arr) = body.as_array()
        {
            for t in arr {
                if let Some(id) = t.get("id").and_then(Value::as_u64) {
                    hydrated.insert(id, t.clone());
                }
            }
        }
    }
    let mut out = Vec::with_capacity(raw_tracks.len());
    for item in raw_tracks {
        let resolved = if item.get("title").is_none() {
            item.get("id")
                .and_then(Value::as_u64)
                .and_then(|id| hydrated.get(&id))
                .unwrap_or(item)
        } else {
            item
        };
        if let Some(track) = parse_sc_track(resolved) {
            out.push(track);
        }
    }
    Ok(out)
}

pub(crate) fn soundcloud_library(data_dir: &str) -> Result<Vec<RemoteTrack>, SonoraError> {
    let user_id = load_sc_session(data_dir)?.user_id;
    let url = format!("{SC_API}/users/{user_id}/track_likes?limit=200&linked_partitioning=1");
    let rows = paginate_collection(data_dir, &url, SC_MAX_PAGES)?;
    let mut out = Vec::new();
    let mut seen = HashSet::new();
    for row in rows {
        let track_val = row.get("track").unwrap_or(&row);
        if let Some(track) = parse_sc_track(track_val)
            && seen.insert(track.id.clone())
        {
            out.push(track);
        }
    }
    Ok(out)
}

pub(crate) fn soundcloud_favorite_ids(data_dir: &str) -> Result<Vec<String>, SonoraError> {
    Ok(soundcloud_library(data_dir)?
        .into_iter()
        .map(|t| t.id)
        .collect())
}

pub(crate) fn soundcloud_playlists(data_dir: &str) -> Result<Vec<RemotePlaylist>, SonoraError> {
    let user_id = load_sc_session(data_dir)?.user_id;
    let own_url = format!(
        "{SC_API}/users/{user_id}/playlists_without_albums?limit=200&linked_partitioning=1"
    );
    let lib_url = format!("{SC_API}/me/library/all?limit=200&linked_partitioning=1");
    let own_rows = paginate_collection(data_dir, &own_url, 5).unwrap_or_default();
    let lib_rows = paginate_collection(data_dir, &lib_url, 5).unwrap_or_default();

    let mut out = Vec::new();
    let mut seen = HashSet::new();
    for row in own_rows {
        if let Some(pl) = parse_sc_playlist(&row)
            && seen.insert(pl.id.clone())
        {
            out.push(pl);
        }
    }
    for row in lib_rows {
        let kind = row.get("type").and_then(Value::as_str).unwrap_or("");
        if kind == "playlist-like" {
            if let Some(pl_val) = row.get("playlist")
                && pl_val.get("is_album").and_then(Value::as_bool) != Some(true)
                && let Some(pl) = parse_sc_playlist(pl_val)
                && seen.insert(pl.id.clone())
            {
                out.push(pl);
            }
        } else if kind == "system-playlist-like"
            && let Some(pl_val) = row.get("system_playlist")
            && let Some(pl) = parse_sc_playlist(pl_val)
            && seen.insert(pl.id.clone())
        {
            out.push(pl);
        }
    }
    Ok(out)
}

pub(crate) fn soundcloud_playlist_tracks(
    data_dir: &str,
    playlist_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let url = if playlist_id.starts_with("soundcloud:system-playlists:") {
        format!("{SC_API}/system-playlists/{playlist_id}")
    } else {
        format!("{SC_API}/playlists/{playlist_id}")
    };
    let body = soundcloud_call_json(data_dir, Method::GET, &url, None)?;
    let raw_tracks = body
        .get("tracks")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    hydrate_tracks(data_dir, &raw_tracks)
}

pub(crate) fn soundcloud_album_tracks(
    data_dir: &str,
    album_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    if let Some(track_id) = album_id.strip_prefix("track:") {
        let url = format!("{SC_API}/tracks/{track_id}");
        let body = soundcloud_call_json(data_dir, Method::GET, &url, None)?;
        return Ok(parse_sc_track(&body).into_iter().collect());
    }
    soundcloud_playlist_tracks(data_dir, album_id)
}

pub(crate) fn soundcloud_artist_detail(
    data_dir: &str,
    artist_id: &str,
) -> Result<RemoteArtistDetail, SonoraError> {
    let user_url = format!("{SC_API}/users/{artist_id}");
    let top_url = format!("{SC_API}/users/{artist_id}/toptracks?limit=15&linked_partitioning=1");
    let albums_url = format!("{SC_API}/users/{artist_id}/albums?limit=50&linked_partitioning=1");
    let tracks_url = format!("{SC_API}/users/{artist_id}/tracks?limit=50&linked_partitioning=1");

    let user_body = soundcloud_call_json(data_dir, Method::GET, &user_url, None)?;
    let artist = parse_sc_artist(&user_body).ok_or_else(|| SonoraError::Parse {
        reason: "invalid SoundCloud artist".to_string(),
    })?;
    let biography = user_body
        .get("description")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string);

    let top_rows = paginate_collection(data_dir, &top_url, 1).unwrap_or_default();
    let mut top_tracks: Vec<RemoteTrack> = top_rows.iter().filter_map(parse_sc_track).collect();

    let album_rows = paginate_collection(data_dir, &albums_url, 2).unwrap_or_default();
    let mut albums = Vec::new();
    let mut album_track_ids = HashSet::new();
    let mut album_titles = HashSet::new();
    for row in &album_rows {
        if let Some(alb) = parse_sc_album(row) {
            album_titles.insert(alb.title.to_ascii_lowercase());
            albums.push(alb);
        }
        if let Some(arr) = row.get("tracks").and_then(Value::as_array) {
            for t in arr {
                if let Some(id) = t.get("id").and_then(Value::as_u64) {
                    album_track_ids.insert(id.to_string());
                }
            }
        }
    }

    let user_tracks_rows = paginate_collection(data_dir, &tracks_url, 1).unwrap_or_default();
    if top_tracks.is_empty() {
        top_tracks = user_tracks_rows
            .iter()
            .filter_map(parse_sc_track)
            .take(10)
            .collect();
    }
    for row in &user_tracks_rows {
        let Some(track) = parse_sc_track(row) else {
            continue;
        };
        if album_track_ids.contains(&track.id)
            || (!track.album.is_empty() && album_titles.contains(&track.album.to_ascii_lowercase()))
            || album_titles.contains(&track.title.to_ascii_lowercase())
        {
            continue;
        }
        albums.push(RemoteAlbum {
            id: format!("track:{}", track.id),
            title: track.title,
            artist: track.artist,
            year: parse_sc_year(row),
            artwork_url: track.artwork_url,
            provider: "soundcloud".to_string(),
            release_type: "single".to_string(),
        });
    }

    Ok(RemoteArtistDetail {
        artist,
        top_tracks,
        albums,
        appears_on: Vec::new(),
        biography,
    })
}

pub(crate) fn soundcloud_search_all(
    data_dir: &str,
    query: &str,
) -> Result<RemoteSearchResults, SonoraError> {
    let encoded = url_encode(query);
    let tracks_url = format!("{SC_API}/search/tracks?q={encoded}&limit=40&linked_partitioning=1");
    let albums_url = format!("{SC_API}/search/albums?q={encoded}&limit=20&linked_partitioning=1");
    let playlists_url = format!(
        "{SC_API}/search/playlists_without_albums?q={encoded}&limit=20&linked_partitioning=1"
    );
    let artists_url = format!("{SC_API}/search/users?q={encoded}&limit=20&linked_partitioning=1");

    std::thread::scope(|s| {
        let t_h = s.spawn(|| paginate_collection(data_dir, &tracks_url, 1));
        let a_h = s.spawn(|| paginate_collection(data_dir, &albums_url, 1));
        let p_h = s.spawn(|| paginate_collection(data_dir, &playlists_url, 1));
        let u_h = s.spawn(|| paginate_collection(data_dir, &artists_url, 1));

        let tracks_rows = t_h.join().unwrap_or_else(|_| Ok(Vec::new()))?;
        let albums_rows = a_h.join().ok().and_then(Result::ok).unwrap_or_default();
        let playlists_rows = p_h.join().ok().and_then(Result::ok).unwrap_or_default();
        let artists_rows = u_h.join().ok().and_then(Result::ok).unwrap_or_default();

        Ok(RemoteSearchResults {
            tracks: tracks_rows.iter().filter_map(parse_sc_track).collect(),
            albums: albums_rows.iter().filter_map(parse_sc_album).collect(),
            artists: artists_rows.iter().filter_map(parse_sc_artist).collect(),
            playlists: playlists_rows
                .iter()
                .filter_map(parse_sc_playlist)
                .collect(),
        })
    })
}

pub(crate) fn soundcloud_radio(
    data_dir: &str,
    track_id: &str,
) -> Result<Vec<RemoteTrack>, SonoraError> {
    let url = format!("{SC_API}/tracks/{track_id}/related?limit=50&linked_partitioning=1");
    let rows = paginate_collection(data_dir, &url, 1)?;
    Ok(rows.iter().filter_map(parse_sc_track).collect())
}

#[derive(Clone, Debug)]
pub(crate) struct ScTranscodingChoice {
    pub(crate) url: String,
    pub(crate) protocol: String,
    pub(crate) mime_type: String,
    pub(crate) bitrate_kbps: u32,
}

fn parse_preset_kbps(preset: &str, mime: &str) -> u32 {
    if let Some(pos) = preset.rfind('_') {
        let tail = preset[pos + 1..].trim_end_matches('k');
        if let Ok(n) = tail.parse::<u32>() {
            return n;
        }
    }
    if mime.contains("mpeg") { 128 } else { 160 }
}

pub(crate) fn pick_soundcloud_transcoding(
    transcodings: &[Value],
    stream_quality: &str,
) -> Option<ScTranscodingChoice> {
    let budget: u32 = match stream_quality.to_ascii_lowercase().as_str() {
        "low" => 96,
        "normal" | "medium" | "standard" => 160,
        _ => 256,
    };
    let mut candidates: Vec<ScTranscodingChoice> = Vec::new();
    for item in transcodings {
        if item.get("snipped").and_then(Value::as_bool) == Some(true) {
            continue;
        }
        let Some(url) = item.get("url").and_then(Value::as_str) else {
            continue;
        };
        let protocol = item
            .get("format")
            .and_then(|f| f.get("protocol"))
            .and_then(Value::as_str)
            .unwrap_or("");
        if protocol != "hls" && protocol != "progressive" {
            continue;
        }
        let raw_mime = item
            .get("format")
            .and_then(|f| f.get("mime_type"))
            .and_then(Value::as_str)
            .unwrap_or("");
        let base_mime = raw_mime.split(';').next().unwrap_or("").trim();
        if base_mime != "audio/mp4" && base_mime != "audio/mpeg" {
            continue;
        }
        let preset = item.get("preset").and_then(Value::as_str).unwrap_or("");
        let bitrate_kbps = parse_preset_kbps(preset, base_mime);
        candidates.push(ScTranscodingChoice {
            url: url.to_string(),
            protocol: protocol.to_string(),
            mime_type: base_mime.to_string(),
            bitrate_kbps,
        });
    }
    candidates.sort_by_key(|c| {
        let is_hls = c.protocol == "hls";
        let is_aac = c.mime_type == "audio/mp4";
        let fits = c.bitrate_kbps <= budget;
        let diff = c.bitrate_kbps.abs_diff(budget);
        (!is_hls, !is_aac, !fits, diff)
    });
    candidates.into_iter().next()
}

pub(crate) fn soundcloud_stream(
    data_dir: &str,
    track_id: &str,
    stream_quality: &str,
) -> Result<StreamInfo, SonoraError> {
    let track_url = format!("{SC_API}/tracks/{track_id}");
    let body = soundcloud_call_json(data_dir, Method::GET, &track_url, None)?;
    if !is_playable_track(&body) {
        return Err(SonoraError::Network {
            reason: "SoundCloud track is not streamable".to_string(),
        });
    }
    let transcodings = body
        .get("media")
        .and_then(|m| m.get("transcodings"))
        .and_then(Value::as_array)
        .ok_or_else(|| SonoraError::Parse {
            reason: "no SoundCloud transcodings available".to_string(),
        })?;
    let choice = pick_soundcloud_transcoding(transcodings, stream_quality).ok_or_else(|| {
        SonoraError::Network {
            reason: "no playable clear SoundCloud stream found".to_string(),
        }
    })?;
    let resolve_url = if let Some(auth) = body
        .get("track_authorization")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
    {
        if choice.url.contains('?') {
            format!("{}&track_authorization={}", choice.url, url_encode(auth))
        } else {
            format!("{}?track_authorization={}", choice.url, url_encode(auth))
        }
    } else {
        choice.url.clone()
    };
    let resolved = soundcloud_call_json(data_dir, Method::GET, &resolve_url, None)?;
    let stream_url = resolved
        .get("url")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| SonoraError::Parse {
            reason: "missing resolved SoundCloud stream URL".to_string(),
        })?
        .to_string();
    let mime_type = if choice.protocol == "hls" || stream_url.contains(".m3u8") {
        Some("application/vnd.apple.mpegurl".to_string())
    } else {
        Some(choice.mime_type)
    };
    let mut headers = HashMap::new();
    headers.insert("User-Agent".to_string(), SC_AGENT.to_string());
    headers.insert("Origin".to_string(), SC_WEB.to_string());
    headers.insert("Referer".to_string(), format!("{SC_WEB}/"));
    Ok(StreamInfo {
        url: stream_url,
        headers,
        mime_type,
        loudness_lufs: None,
        loudness_peak: None,
    })
}

pub(crate) fn soundcloud_set_track_favorite(
    data_dir: &str,
    track_id: &str,
    favorite: bool,
) -> Result<(), SonoraError> {
    let user_id = load_sc_session(data_dir)?.user_id;
    let url = format!("{SC_API}/users/{user_id}/track_likes/{track_id}");
    let method = if favorite {
        Method::PUT
    } else {
        Method::DELETE
    };
    soundcloud_call_json(data_dir, method, &url, None)?;
    Ok(())
}

pub(crate) fn soundcloud_add_track_to_playlist(
    data_dir: &str,
    playlist_id: &str,
    track_id: &str,
) -> Result<(), SonoraError> {
    let target_id: u64 = track_id.parse().map_err(|_| SonoraError::Parse {
        reason: "invalid SoundCloud track id".to_string(),
    })?;
    let url = format!("{SC_API}/playlists/{playlist_id}");
    let existing = soundcloud_call_json(data_dir, Method::GET, &url, None)?;
    let mut track_ids: Vec<u64> = existing
        .get("tracks")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|t| t.get("id").and_then(Value::as_u64))
                .collect()
        })
        .unwrap_or_default();
    if !track_ids.contains(&target_id) {
        track_ids.push(target_id);
    }
    let payload = json!({ "playlist": { "tracks": track_ids } });
    soundcloud_call_json(data_dir, Method::PUT, &url, Some(&payload))?;
    Ok(())
}

pub(crate) fn soundcloud_remove_track_from_playlist(
    data_dir: &str,
    playlist_id: &str,
    track_id: &str,
) -> Result<(), SonoraError> {
    let target_id: u64 = track_id.parse().map_err(|_| SonoraError::Parse {
        reason: "invalid SoundCloud track id".to_string(),
    })?;
    let url = format!("{SC_API}/playlists/{playlist_id}");
    let existing = soundcloud_call_json(data_dir, Method::GET, &url, None)?;
    let mut track_ids: Vec<u64> = existing
        .get("tracks")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|t| t.get("id").and_then(Value::as_u64))
                .collect()
        })
        .unwrap_or_default();
    let prev_len = track_ids.len();
    track_ids.retain(|id| *id != target_id);
    if track_ids.len() == prev_len {
        return Ok(());
    }
    let payload = json!({ "playlist": { "tracks": track_ids } });
    soundcloud_call_json(data_dir, Method::PUT, &url, Some(&payload))?;
    Ok(())
}

pub(crate) fn soundcloud_add_tracks_to_playlist(
    data_dir: &str,
    playlist_id: &str,
    track_ids: &[String],
) -> Result<(), SonoraError> {
    if track_ids.is_empty() {
        return Ok(());
    }
    let url = format!("{SC_API}/playlists/{playlist_id}");
    let existing = soundcloud_call_json(data_dir, Method::GET, &url, None)?;
    let mut ids: Vec<u64> = existing
        .get("tracks")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|t| t.get("id").and_then(Value::as_u64))
                .collect()
        })
        .unwrap_or_default();
    for raw in track_ids {
        if let Ok(num) = raw.trim().parse::<u64>()
            && !ids.contains(&num)
        {
            ids.push(num);
        }
    }
    let payload = json!({ "playlist": { "tracks": ids } });
    soundcloud_call_json(data_dir, Method::PUT, &url, Some(&payload))?;
    Ok(())
}

pub(crate) fn soundcloud_create_playlist(
    data_dir: &str,
    title: &str,
) -> Result<String, SonoraError> {
    let url = format!("{SC_API}/playlists");
    let payload = json!({ "playlist": { "title": title, "sharing": "private" } });
    let body = soundcloud_call_json(data_dir, Method::POST, &url, Some(&payload))?;
    body.get("id")
        .and_then(|v| {
            v.as_u64()
                .map(|n| n.to_string())
                .or_else(|| v.as_str().map(str::to_string))
        })
        .ok_or_else(|| SonoraError::Parse {
            reason: "SoundCloud create playlist response missing id".to_string(),
        })
}

pub(crate) fn soundcloud_rename_playlist(
    data_dir: &str,
    playlist_id: &str,
    title: &str,
) -> Result<(), SonoraError> {
    let url = format!("{SC_API}/playlists/{playlist_id}");
    let payload = json!({ "playlist": { "title": title } });
    soundcloud_call_json(data_dir, Method::PUT, &url, Some(&payload))?;
    Ok(())
}

pub(crate) fn soundcloud_delete_playlist(
    data_dir: &str,
    playlist_id: &str,
) -> Result<(), SonoraError> {
    let url = format!("{SC_API}/playlists/{playlist_id}");
    soundcloud_call_json(data_dir, Method::DELETE, &url, None)?;
    Ok(())
}

pub(crate) fn soundcloud_set_playlist_public(
    data_dir: &str,
    playlist_id: &str,
    public: bool,
) -> Result<(), SonoraError> {
    let url = format!("{SC_API}/playlists/{playlist_id}");
    let sharing = if public { "public" } else { "private" };
    let payload = json!({ "playlist": { "sharing": sharing } });
    soundcloud_call_json(data_dir, Method::PUT, &url, Some(&payload))?;
    Ok(())
}

pub(crate) fn soundcloud_playlist_is_public(data_dir: &str, playlist_id: &str) -> Option<bool> {
    let url = format!("{SC_API}/playlists/{playlist_id}");
    let body = soundcloud_call_json(data_dir, Method::GET, &url, None).ok()?;
    body.get("sharing")
        .and_then(Value::as_str)
        .map(|s| s == "public")
}

pub(crate) fn soundcloud_favorite_albums(data_dir: &str) -> Result<Vec<RemoteAlbum>, SonoraError> {
    let lib_url = format!("{SC_API}/me/library/all?limit=200&linked_partitioning=1");
    let rows = paginate_collection(data_dir, &lib_url, 5).unwrap_or_default();
    let mut albums = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for row in rows {
        if row.get("type").and_then(Value::as_str) == Some("playlist-like")
            && let Some(pl) = row.get("playlist")
            && pl.get("is_album").and_then(Value::as_bool) == Some(true)
            && let Some(album) = parse_sc_album(pl)
            && seen.insert(album.id.clone())
        {
            albums.push(album);
        }
    }
    Ok(albums)
}

pub(crate) fn soundcloud_set_album_favorite(
    data_dir: &str,
    album_id: &str,
    liked: bool,
) -> Result<(), SonoraError> {
    let user_id = load_sc_session(data_dir)?.user_id;
    let url = format!("{SC_API}/users/{user_id}/playlist_likes/{album_id}");
    let method = if liked {
        Method::PUT
    } else {
        Method::DELETE
    };
    soundcloud_call_json(data_dir, method, &url, None)?;
    Ok(())
}

pub(crate) fn soundcloud_permalink_url(
    data_dir: &str,
    kind: &str,
    id: &str,
) -> Option<String> {
    let path = match kind {
        "track" => format!("tracks/{id}"),
        "album" | "playlist" => format!("playlists/{id}"),
        "artist" => format!("users/{id}"),
        _ => return None,
    };
    let url = format!("{SC_API}/{path}");
    let body = soundcloud_call_json(data_dir, Method::GET, &url, None).ok()?;
    body.get("permalink_url")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| s.starts_with("https://"))
        .map(str::to_string)
}

pub(crate) fn soundcloud_genres(data_dir: &str) -> Result<Vec<RemoteGenre>, SonoraError> {
    let url = format!("{SC_API}/mixed-selections?limit=20");
    let body = soundcloud_call_json(data_dir, Method::GET, &url, None)?;
    let Some(selections) = body.get("collection").and_then(Value::as_array) else {
        return Ok(Vec::new());
    };
    let mut out = Vec::new();
    let mut seen = HashSet::new();
    for sel in selections {
        let urn = sel.get("urn").and_then(Value::as_str).unwrap_or("");
        if !urn.starts_with("soundcloud:selections:trending-by-genre") {
            continue;
        }
        let Some(items) = sel
            .get("items")
            .and_then(|i| i.get("collection"))
            .and_then(Value::as_array)
        else {
            continue;
        };
        for item in items {
            let Some(id) = item
                .get("urn")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
            else {
                continue;
            };
            let Some(name) = item
                .get("title")
                .or_else(|| item.get("short_title"))
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
            else {
                continue;
            };
            if !seen.insert(id.to_string()) {
                continue;
            }
            let artwork_url =
                size_artwork(item.get("artwork_url").and_then(Value::as_str), "t500x500");
            out.push(RemoteGenre {
                id: id.to_string(),
                name: name.to_string(),
                artwork_url,
                provider: "soundcloud".to_string(),
            });
        }
    }
    Ok(out)
}

pub(crate) fn soundcloud_genre_detail(
    data_dir: &str,
    genre_id: &str,
) -> Result<RemoteGenreDetail, SonoraError> {
    let url = format!("{SC_API}/system-playlists/{genre_id}");
    let body = soundcloud_call_json(data_dir, Method::GET, &url, None)?;
    let name = body
        .get("title")
        .or_else(|| body.get("short_title"))
        .and_then(Value::as_str)
        .unwrap_or("Genre")
        .to_string();
    let raw_tracks = body
        .get("tracks")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let tracks = hydrate_tracks(data_dir, &raw_tracks)?;
    let mut sections = Vec::new();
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
    if !genre_id.ends_with(":all-genres") {
        let search_url = format!(
            "{SC_API}/search/playlists_without_albums?q=*&filter.genre_or_tag={}&limit=20&linked_partitioning=1",
            url_encode(&name)
        );
        if let Ok(rows) = paginate_collection(data_dir, &search_url, 1) {
            let playlists: Vec<RemotePlaylist> =
                rows.iter().filter_map(parse_sc_playlist).collect();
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
    }
    Ok(RemoteGenreDetail {
        id: genre_id.to_string(),
        name,
        sections,
    })
}

fn url_encode(input: &str) -> String {
    let mut out = String::with_capacity(input.len() * 3);
    for b in input.bytes() {
        if b.is_ascii_alphanumeric() || matches!(b, b'-' | b'_' | b'.' | b'~') {
            out.push(b as char);
        } else {
            out.push_str(&format!("%{b:02X}"));
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn soundcloud_cookie_and_bare_token_extraction() {
        let tok = "2-298421-123456789-abcdef0123456789";
        let (cookies, oauth, dd) =
            extract_soundcloud_cookies(&format!("sc_a=1; oauth_token={tok}; datadome=dd123"))
                .unwrap();
        assert_eq!(oauth, tok);
        assert_eq!(dd.as_deref(), Some("dd123"));
        assert!(cookies.contains("oauth_token="));

        let (_, bare_oauth, bare_dd) = extract_soundcloud_cookies(tok).unwrap();
        assert_eq!(bare_oauth, tok);
        assert_eq!(bare_dd, None);

        assert!(extract_soundcloud_cookies("short").is_err());
        assert!(extract_soundcloud_cookies("foo=bar").is_err());
    }

    #[test]
    fn soundcloud_transcoding_selection_prefers_clear_hls_aac_within_budget() {
        let transcodings = vec![
            json!({
                "url": "https://api-v2.soundcloud.com/media/snipped",
                "snipped": true,
                "preset": "aac_256k",
                "format": { "protocol": "hls", "mime_type": "audio/mp4; codecs=\"mp4a.40.2\"" }
            }),
            json!({
                "url": "https://api-v2.soundcloud.com/media/drm",
                "snipped": false,
                "preset": "aac_256k",
                "format": { "protocol": "ctr-encrypted-hls", "mime_type": "audio/mp4" }
            }),
            json!({
                "url": "https://api-v2.soundcloud.com/media/mp3",
                "snipped": false,
                "preset": "mp3_1_0",
                "format": { "protocol": "hls", "mime_type": "audio/mpeg" }
            }),
            json!({
                "url": "https://api-v2.soundcloud.com/media/aac160",
                "snipped": false,
                "preset": "aac_160k",
                "format": { "protocol": "hls", "mime_type": "audio/mp4; codecs=\"mp4a.40.2\"" }
            }),
        ];
        let picked = pick_soundcloud_transcoding(&transcodings, "high").unwrap();
        assert_eq!(picked.url, "https://api-v2.soundcloud.com/media/aac160");
        assert_eq!(picked.protocol, "hls");
        assert_eq!(picked.bitrate_kbps, 160);
    }

    #[test]
    fn soundcloud_client_id_scanner_extracts_32_char_id() {
        let js = r#"foo=1,client_id:"AbCdEf0123456789AbCdEf0123456789",bar=2"#;
        assert_eq!(
            scan_client_id(js).as_deref(),
            Some("AbCdEf0123456789AbCdEf0123456789")
        );
    }
}
