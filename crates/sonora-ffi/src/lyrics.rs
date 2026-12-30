use std::collections::HashSet;
use std::fs::File;
use std::io::{BufReader, Read as _, Seek as _, SeekFrom};
use std::ops::Range;
use std::path::Path;
use std::path::PathBuf;
use std::sync::{Mutex, OnceLock};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use base64::Engine as _;
use base64::engine::general_purpose::STANDARD;
use lofty::file::{AudioFile as _, TaggedFileExt as _};
use lofty::id3::v2::{Frame, SyncTextContentType, SynchronizedTextFrame, TimestampFormat};
use lofty::mpeg::MpegFile;
use lofty::probe::Probe;
use lofty::tag::ItemKey;
use roxmltree::{Document, Node};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use storage::Cache;

use crate::auth::{
    StoredSession, http_client as shared_http_client, jellyfin_auth_header, load_session,
};
use crate::provider::{
    jellyfin_get_json, plex_get_json, plex_resolve_music_section, subsonic_get_json,
};
use crate::romanize;

const LYRICS_CACHE_VERSION: u32 = 6;
const LYRICS_CACHE_LIMIT: usize = 250;

const LRCLIB_GET_URL: &str = "https://lrclib.net/api/get";
const LRCLIB_SEARCH_URL: &str = "https://lrclib.net/api/search";

const LRCRED_NAME: &str = "Apple Music";
const LRCRED_SEARCH_URL: &str = "https://lrc.red/api/v1";
const LRCRED_TRUST: u32 = 180;
const LRCRED_CREDIT_NAME: &str = "lrc.red";
const LRCRED_CREDIT_URL: &str = "https://lrc.red";
const UNISON_NAME: &str = "Unison";
const UNISON_URL: &str = "https://unison.betterlyrics.org/lyrics";
const UNISON_SITE: &str = "https://unison.betterlyrics.org";
const UNISON_TRUST: u32 = 120;
const LRCRED_AGENT: &str = concat!(
    "sonora/",
    env!("CARGO_PKG_VERSION"),
    " (https://github.com/sonorahq/sonora; team@sonorahq.org)"
);

const KUGOU_SEARCH: &str = "https://mobiles.kugou.com/api/v3/search/song";
const KUGOU_CANDIDATES: &str = "https://lyrics.kugou.com/search";
const KUGOU_DOWNLOAD: &str = "https://lyrics.kugou.com/download";
const KUGOU_SONGS: usize = 4;
const KUGOU_PAGE: usize = 20;
const KUGOU_SHEETS: usize = 2;
const KUGOU_CIPHER: [u8; 16] = [
    0x40, 0x47, 0x61, 0x77, 0x5e, 0x32, 0x74, 0x47, 0x51, 0x36, 0x31, 0x2d, 0xce, 0xd2, 0x6e, 0x69,
];

const NETEASE_SEARCH: &str = "https://music.163.com/api/search/get";
const NETEASE_LYRIC: &str = "https://music.163.com/api/song/lyric/v1";
const NETEASE_CANDIDATES: usize = 3;

const GENIUS_NAME: &str = "Genius";
const GENIUS_SEARCH: &str = "https://genius.com/api/search/song";
const GENIUS_SITE: &str = "https://genius.com";
const GENIUS_CANDIDATES: usize = 3;
const GENIUS_PAGE_SIZE: &str = "8";
const GENIUS_TIMEOUT: std::time::Duration = std::time::Duration::from_secs(15);
const GENIUS_PAYLOAD: &str = "JSON.parse('";
const GENIUS_BODY: &str = "class=\"rg_embed_body\"";
const GENIUS_REFERENCE_REACH: usize = 32;

const YT_SEARCH_URL: &str =
    "https://music.youtube.com/youtubei/v1/search?prettyPrint=false&alt=json";
const YT_NEXT_URL: &str = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false&alt=json";
const YT_BROWSE_URL: &str =
    "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false&alt=json";
const YT_SONGS_PARAMS: &str = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D";
const YT_CLIENT_VERSION: &str = "1.20260707.12.00";
const YT_ORIGIN: &str = "https://music.youtube.com";
const YT_CHROME_UA: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36";

const USER_AGENT: &str = concat!(
    "sonora/",
    env!("CARGO_PKG_VERSION"),
    " (https://github.com/sonorahq/sonora)"
);

const LOCAL_TRUST: u32 = 100;
const CATALOG_TRUST: u32 = 25;

const CLOSE_ENOUGH: u64 = 3;
const WAY_OFF: u64 = 10;
const SCORE_TITLE: u32 = 40;
const SCORE_ARTIST: u32 = 30;
const SCORE_ALBUM: u32 = 15;
const SCORE_SYNCED: u32 = 200;
const SCORE_WORDED: u32 = 400;
const SCORE_DRIFTED: u32 = 50;
const SCORE_TRUNCATED: u32 = 500;
const SYNCED_GRADE: u8 = 2;
const WORDED_GRADE: u8 = 3;
const VARIATION_SELECTORS: [char; 2] = ['\u{fe0e}', '\u{fe0f}'];

const DEFAULT_PROVIDERS: &[&str] = &[
    "Local",
    "Subsonic",
    "Jellyfin",
    "Plex",
    "Unison",
    "Apple Music",
    "YouTube Music",
    "LrcLib",
    "Kugou",
    "NetEase",
    "Genius",
];

#[derive(uniffi::Record, Serialize, Deserialize, Clone, Debug, PartialEq, Eq)]
pub struct LyricsWord {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
}

#[derive(uniffi::Record, Serialize, Deserialize, Clone, Debug, PartialEq, Eq)]
pub struct LyricsLane {
    pub time_ms: u64,
    pub end_ms: Option<u64>,
    pub text: String,
    pub romanized: Option<String>,
    pub writing_system: Option<String>,
    pub words: Vec<LyricsWord>,
}

#[derive(uniffi::Record, Serialize, Deserialize, Clone, Debug, PartialEq, Eq)]
pub struct LyricsLine {
    pub time_ms: u64,
    pub end_ms: Option<u64>,
    pub text: String,
    pub romanized: Option<String>,
    pub writing_system: Option<String>,
    pub words: Vec<LyricsWord>,
    pub voice_counter: bool,
    pub secondary_lines: Vec<LyricsLane>,
}

#[derive(uniffi::Record, Serialize, Deserialize, Clone, Debug, PartialEq, Eq)]
pub struct LyricsData {
    pub lines: Vec<LyricsLine>,
    pub is_synced: bool,
    pub is_instrumental: bool,
    pub source: String,
    pub credit_name: Option<String>,
    pub credit_url: Option<String>,
}

#[derive(uniffi::Record, Clone, Debug)]
pub struct LyricsQueryRequest {
    pub title: String,
    pub artist: String,
    pub album: Option<String>,
    pub duration_secs: u64,
    pub track_id: Option<String>,
    pub track_provider: Option<String>,
    pub local_fd: Option<i32>,
    pub lookup_local: bool,
    pub word_synced_first: bool,
    pub provider_priority: Vec<String>,
    pub enabled_providers: Vec<String>,
}

#[derive(Clone, Debug)]
struct Hit {
    source: &'static str,
    trust: u32,
    lines: Vec<LyricsLine>,
    is_synced: bool,
    instrumental: bool,
    title: String,
    artist: String,
    album: Option<String>,
    duration_secs: Option<u64>,
    credit_name: Option<String>,
    credit_url: Option<String>,
}

impl Hit {
    fn is_worded(&self) -> bool {
        self.is_synced && self.lines.iter().any(|l| !l.words.is_empty())
    }

    fn is_empty(&self) -> bool {
        self.lines.is_empty()
    }

    fn span_secs(&self) -> Option<f64> {
        if !self.is_synced {
            return None;
        }
        let max_ms = self
            .lines
            .iter()
            .filter_map(|l| {
                let word_end = l.words.last().map(|w| w.end_ms);
                l.end_ms.or(word_end).or(Some(l.time_ms))
            })
            .max()?;
        Some(max_ms as f64 / 1000.0)
    }

    fn into_data(mut self) -> LyricsData {
        let already_romanized = self.lines.iter().any(|l| {
            l.romanized.is_some() || l.secondary_lines.iter().any(|s| s.romanized.is_some())
        });
        if !already_romanized {
            romanize::apply(&mut self.lines);
        }
        let (credit_name, credit_url) = if self.credit_name.is_some() || self.credit_url.is_some() {
            (self.credit_name, self.credit_url)
        } else if self.source == LRCRED_NAME {
            (
                Some(LRCRED_CREDIT_NAME.to_owned()),
                Some(LRCRED_CREDIT_URL.to_owned()),
            )
        } else if self.source == UNISON_NAME {
            (Some(UNISON_NAME.to_owned()), Some(UNISON_SITE.to_owned()))
        } else {
            (None, None)
        };
        LyricsData {
            lines: self.lines,
            is_synced: self.is_synced,
            is_instrumental: self.instrumental,
            source: self.source.to_owned(),
            credit_name,
            credit_url,
        }
    }
}

struct Query<'a> {
    title: &'a str,
    artist: &'a str,
    album: Option<&'a str>,
    duration_secs: u64,
    track_id: Option<&'a str>,
    track_provider: Option<&'a str>,
    data_dir: Option<&'a str>,
}

static LYRICS_CACHE: OnceLock<Mutex<Option<(PathBuf, Cache)>>> = OnceLock::new();

fn open_lyrics_cache(dir: &Path) -> Cache {
    let path = dir.join("cache.sqlite");
    let cell = LYRICS_CACHE.get_or_init(|| Mutex::new(None));
    let mut guard = cell
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    match guard.as_ref() {
        Some((cached_path, cached)) if *cached_path == path => cached.clone(),
        _ => {
            let created = Cache::at(path.clone());
            *guard = Some((path, created.clone()));
            created
        }
    }
}

fn http_client() -> Option<&'static reqwest::blocking::Client> {
    shared_http_client().ok()
}

pub fn fetch_lyrics_with_options(
    cache_dir: Option<&Path>,
    request: LyricsQueryRequest,
) -> Option<LyricsData> {
    let local_file = take_local_file(request.local_fd);

    let title = request.title.trim();
    if title.is_empty() {
        return None;
    }
    let artist = normalize_artist(request.artist.trim());
    let album = request
        .album
        .as_deref()
        .map(str::trim)
        .filter(|value| !value.is_empty());

    let enabled: HashSet<&str> = if request.enabled_providers.is_empty() {
        DEFAULT_PROVIDERS.iter().copied().collect()
    } else {
        request
            .enabled_providers
            .iter()
            .map(String::as_str)
            .collect()
    };

    let priority: Vec<String> = if request.provider_priority.is_empty() {
        DEFAULT_PROVIDERS.iter().map(|s| (*s).to_owned()).collect()
    } else {
        request.provider_priority.clone()
    };

    let data_dir_str = cache_dir.map(|p| p.to_string_lossy().into_owned());
    let query = Query {
        title,
        artist,
        album,
        duration_secs: request.duration_secs,
        track_id: request
            .track_id
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty()),
        track_provider: request
            .track_provider
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty()),
        data_dir: data_dir_str.as_deref(),
    };

    let mut local_hits = Vec::new();
    let is_local_track =
        query.track_provider.is_none_or(|p| p == "offline") && local_file.is_some();
    if is_local_track && !request.lookup_local && !enabled.contains("Local") {
        return None;
    }
    if enabled.contains("Local")
        && let Some(file) = local_file
        && let Some(hit) = read_local_fd(file, &query)
    {
        local_hits.push(hit);
    }
    if is_local_track && !request.lookup_local {
        let ranked = rank_hits(&query, local_hits, &priority, request.word_synced_first);
        return ranked.into_iter().next().map(Hit::into_data);
    }

    let allow_online = !is_local_track || request.lookup_local;
    let online_providers: Vec<&'static str> = if allow_online {
        DEFAULT_PROVIDERS
            .iter()
            .copied()
            .filter(|p| *p != "Local" && enabled.contains(p))
            .collect()
    } else {
        Vec::new()
    };

    if online_providers.is_empty() {
        let ranked = rank_hits(&query, local_hits, &priority, request.word_synced_first);
        return ranked.into_iter().next().map(Hit::into_data);
    }

    if let Some(best_local) = local_hits.first()
        && local_wins(&priority, best_local, &query, request.word_synced_first)
    {
        return Some(best_local.clone().into_data());
    }

    let key = cache_key(
        &query,
        &priority,
        &online_providers,
        request.word_synced_first,
    );
    let cache = cache_dir.map(open_lyrics_cache);

    let cached_online = if let Some(cache) = &cache
        && let Ok(Some(json)) = cache.lyrics(&key, LYRICS_CACHE_VERSION)
        && let Ok(cached) = serde_json::from_str::<LyricsData>(&json)
        && (!cached.lines.is_empty() || cached.is_instrumental)
    {
        Some(cached)
    } else {
        None
    };

    if let Some(cached) = cached_online {
        if local_hits.is_empty() {
            return Some(cached);
        }
        let mut combined = local_hits;
        combined.push(hit_from_cached(cached, &query));
        let ranked = rank_hits(&query, combined, &priority, request.word_synced_first);
        return ranked.into_iter().next().map(Hit::into_data);
    }

    let online_hits = fetch_online_parallel(&query, &online_providers);
    let best_online_data = if online_hits_instrumental(&query, &online_hits, &priority) {
        Some(LyricsData {
            lines: Vec::new(),
            is_synced: false,
            is_instrumental: true,
            source: String::new(),
            credit_name: None,
            credit_url: None,
        })
    } else {
        rank_hits(&query, online_hits, &priority, request.word_synced_first)
            .into_iter()
            .next()
            .map(Hit::into_data)
    };

    if let Some(ref online_data) = best_online_data
        && let Some(cache) = &cache
        && let Ok(json) = serde_json::to_string(online_data)
    {
        let now = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_secs() as i64)
            .unwrap_or(0);
        let _ = cache.keep_lyrics(LYRICS_CACHE_VERSION, [(key, now, json)], LYRICS_CACHE_LIMIT);
    }

    if local_hits.is_empty() {
        return best_online_data;
    }

    let mut combined = local_hits;
    if let Some(online) = best_online_data {
        combined.push(hit_from_cached(online, &query));
    }
    let ranked = rank_hits(&query, combined, &priority, request.word_synced_first);
    ranked.into_iter().next().map(Hit::into_data)
}

#[cfg(unix)]
fn take_local_file(fd: Option<i32>) -> Option<File> {
    use std::os::fd::{FromRawFd, OwnedFd};

    let fd = fd.filter(|&v| v >= 0)?;
    Some(File::from(unsafe { OwnedFd::from_raw_fd(fd) }))
}

#[cfg(not(unix))]
fn take_local_file(_fd: Option<i32>) -> Option<File> {
    None
}

fn local_wins(priority: &[String], local: &Hit, query: &Query<'_>, worded_first: bool) -> bool {
    let pos = priority
        .iter()
        .position(|p| p == "Local")
        .unwrap_or(priority.len());
    pos == 0 && !local.is_empty() && best_kind(query, local, worded_first)
}

fn hit_from_cached(data: LyricsData, query: &Query<'_>) -> Hit {
    let source = DEFAULT_PROVIDERS
        .iter()
        .copied()
        .find(|p| *p == data.source)
        .unwrap_or("LrcLib");
    Hit {
        source,
        trust: match source {
            "Apple Music" => LRCRED_TRUST,
            "Unison" => UNISON_TRUST,
            "Subsonic" | "Jellyfin" | "Plex" | "Local" => LOCAL_TRUST,
            "YouTube Music" => CATALOG_TRUST,
            _ => 0,
        },
        lines: data.lines,
        is_synced: data.is_synced,
        instrumental: data.is_instrumental,
        title: query.title.to_owned(),
        artist: query.artist.to_owned(),
        album: query.album.map(str::to_owned),
        duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
        credit_name: data.credit_name,
        credit_url: data.credit_url,
    }
}

fn normalize_artist(artist: &str) -> &str {
    if artist.eq_ignore_ascii_case("unknown artist") || artist == "<unknown>" {
        ""
    } else {
        artist
    }
}

fn cache_key(
    query: &Query<'_>,
    priority: &[String],
    online_providers: &[&str],
    word_synced_first: bool,
) -> String {
    format!(
        "lyrics:v2|{}|{}|{}|{}|{}|{}|{}|{}",
        query.track_provider.unwrap_or(""),
        query.track_id.unwrap_or(""),
        query.title.to_lowercase(),
        query.artist.to_lowercase(),
        query.duration_secs,
        u8::from(word_synced_first),
        priority.join(","),
        online_providers.join(","),
    )
}

fn fetch_online_parallel(query: &Query<'_>, providers: &[&'static str]) -> Vec<Hit> {
    std::thread::scope(|s| {
        let handles: Vec<_> = providers
            .iter()
            .map(|&name| s.spawn(move || fetch_provider(name, query)))
            .collect();
        let mut all = Vec::new();
        for handle in handles {
            if let Ok(mut hits) = handle.join() {
                all.append(&mut hits);
            }
        }
        all
    })
}

fn fetch_provider(name: &'static str, query: &Query<'_>) -> Vec<Hit> {
    match name {
        "Subsonic" => fetch_subsonic(query),
        "Jellyfin" => fetch_jellyfin(query),
        "Plex" => fetch_plex(query),
        "YouTube Music" => fetch_youtube(query),
        "Apple Music" => fetch_lrcred(query),
        "Unison" => fetch_unison(query),
        "LrcLib" => fetch_lrclib(query),
        "Kugou" => fetch_kugou(query),
        "NetEase" => fetch_netease(query),
        "Genius" => fetch_genius(query),
        _ => Vec::new(),
    }
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct UnisonFound {
    data: Option<UnisonAnswer>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct UnisonAnswer {
    video_id: Option<String>,
    song: Option<String>,
    artist: Option<String>,
    album: Option<String>,
    lyrics: Option<String>,
    format: Option<String>,
    submitter: Option<UnisonSubmitter>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct UnisonSubmitter {
    display_name: Option<String>,
}

fn fetch_unison(query: &Query<'_>) -> Vec<Hit> {
    let Some(client) = http_client() else {
        return Vec::new();
    };
    let mut named: Vec<(&str, String)> = vec![
        ("song", query.title.to_owned()),
        ("artist", query.artist.to_owned()),
    ];
    if query.duration_secs > 0 {
        named.push(("duration", query.duration_secs.to_string()));
    }
    let provider_id_param: Option<(&str, String)> = match (query.track_provider, query.track_id) {
        (Some("youtube"), Some(id)) if !id.is_empty() => Some(("v", id.to_owned())),
        (Some("spotify"), Some(id)) if !id.is_empty() => Some(("spotify", id.to_owned())),
        (Some("apple"), Some(id)) if !id.is_empty() => Some(("apple_music", id.to_owned())),
        (Some("tidal"), Some(id)) if !id.is_empty() => Some(("tidal", id.to_owned())),
        _ => None,
    };

    let mut params = named.clone();
    let used_youtube_v = matches!(provider_id_param, Some(("v", _)));
    if let Some((k, v)) = provider_id_param {
        params.push((k, v));
    }

    let answer = match request_unison(client, &params) {
        UnisonStatus::Found(a) => Some(a),
        UnisonStatus::Pending => match request_unison(client, &named) {
            UnisonStatus::Found(a) => Some(a),
            _ => None,
        },
        UnisonStatus::Missing if used_youtube_v => match request_unison(client, &named) {
            UnisonStatus::Found(a) => Some(a),
            _ => None,
        },
        _ => None,
    };

    answer
        .and_then(|ans| parse_unison_answer(ans, query))
        .into_iter()
        .collect()
}

enum UnisonStatus {
    Found(UnisonAnswer),
    Missing,
    Pending,
    Error,
}

fn request_unison(client: &reqwest::blocking::Client, params: &[(&str, String)]) -> UnisonStatus {
    let Ok(resp) = client
        .get(UNISON_URL)
        .header("User-Agent", LRCRED_AGENT)
        .timeout(Duration::from_secs(10))
        .query(params)
        .send()
    else {
        return UnisonStatus::Error;
    };
    match resp.status().as_u16() {
        404 => UnisonStatus::Missing,
        503 => UnisonStatus::Pending,
        200..=299 => resp
            .json::<UnisonFound>()
            .ok()
            .and_then(|f| f.data)
            .map_or(UnisonStatus::Missing, UnisonStatus::Found),
        _ => UnisonStatus::Error,
    }
}

fn parse_unison_answer(ans: UnisonAnswer, query: &Query<'_>) -> Option<Hit> {
    let raw = ans.lyrics.as_deref()?.trim();
    if raw.is_empty() {
        return None;
    }
    let fmt = ans
        .format
        .as_deref()
        .unwrap_or("")
        .trim()
        .to_ascii_lowercase();
    let trimmed = raw.trim_start_matches('\u{feff}').trim_start();
    let looks_like_ttml = trimmed.starts_with("<tt") || trimmed.starts_with("<?xml");
    let (lines, is_synced, instrumental) = match fmt.as_str() {
        "ttml" => parse_ttml(trimmed)?,
        "lrc" => {
            let lrc = parse_lrc(raw);
            if !lrc.is_empty() {
                (lrc, true, false)
            } else if looks_like_ttml {
                parse_ttml(trimmed)?
            } else {
                (parse_plain(raw), false, only_instrumental(raw))
            }
        }
        _ if looks_like_ttml => parse_ttml(trimmed)?,
        _ => (parse_plain(raw), false, only_instrumental(raw)),
    };
    if lines.is_empty() && !instrumental {
        return None;
    }
    let video_id = ans
        .video_id
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty());
    let credit_url = Some(match video_id {
        Some(vid) => format!("{UNISON_SITE}/song/{vid}"),
        None => UNISON_SITE.to_owned(),
    });
    let submitter = ans
        .submitter
        .and_then(|s| s.display_name)
        .map(|s| s.trim().to_owned())
        .filter(|s| !s.is_empty());
    let credit_name = Some(match submitter {
        Some(name) => format!("{UNISON_NAME} · {name}"),
        None => UNISON_NAME.to_owned(),
    });
    Some(Hit {
        source: UNISON_NAME,
        trust: UNISON_TRUST,
        lines,
        is_synced,
        instrumental,
        title: ans
            .song
            .filter(|s| !s.trim().is_empty())
            .unwrap_or_else(|| query.title.to_owned()),
        artist: ans
            .artist
            .filter(|s| !s.trim().is_empty())
            .unwrap_or_else(|| query.artist.to_owned()),
        album: ans
            .album
            .filter(|s| !s.trim().is_empty())
            .or_else(|| query.album.map(str::to_owned)),
        duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
        credit_name,
        credit_url,
    })
}

fn read_local_fd(mut file: File, query: &Query<'_>) -> Option<Hit> {
    let _ = file.seek(SeekFrom::Start(0));
    let mut reader = BufReader::new(file);
    let mut probe = Probe::new(&mut reader).guess_file_type().ok()?;
    let file_type = probe.file_type();
    if file_type == Some(lofty::file::FileType::Mpeg) {
        let mut inner = probe.into_inner();
        let _ = inner.seek(SeekFrom::Start(0));
        if let Ok(mpeg) = MpegFile::read_from(&mut inner, lofty::config::ParseOptions::new())
            && let Some(id3v2) = mpeg.id3v2()
        {
            let frame = id3v2
                .into_iter()
                .filter_map(|frame| {
                    let Frame::Binary(binary) = frame else {
                        return None;
                    };
                    if frame.id().as_str() != "SYLT" {
                        return None;
                    }
                    SynchronizedTextFrame::parse(&binary.data, frame.flags()).ok()
                })
                .filter(|synced| synced.timestamp_format == TimestampFormat::MS)
                .filter(|synced| {
                    matches!(
                        synced.content_type,
                        SyncTextContentType::Lyrics | SyncTextContentType::Other
                    )
                })
                .min_by_key(|synced| synced.content_type != SyncTextContentType::Lyrics);
            if let Some(frame) = frame {
                let mut lines = sylt_lines(frame.content);
                normalize(&mut lines);
                if !lines.is_empty() {
                    return Some(local_hit(query, lines, true, false));
                }
            }
        }
        let _ = inner.seek(SeekFrom::Start(0));
        probe = Probe::new(inner).guess_file_type().ok()?;
    }

    let tagged = probe
        .options(
            lofty::config::ParseOptions::new()
                .read_properties(false)
                .read_cover_art(false),
        )
        .read()
        .ok()?;
    let raw = tagged
        .primary_tag()
        .and_then(|t| t.get_string(ItemKey::Lyrics))
        .or_else(|| {
            tagged
                .tags()
                .iter()
                .find_map(|t| t.get_string(ItemKey::Lyrics))
        })?
        .trim();
    if raw.is_empty() {
        return None;
    }

    let trimmed = raw.trim_start_matches('\u{feff}').trim_start();
    if trimmed.starts_with("<tt") || trimmed.starts_with("<?xml") {
        if let Some((lines, is_synced, instrumental)) = parse_ttml(trimmed) {
            return Some(local_hit(query, lines, is_synced, instrumental));
        }
        return None;
    }

    let lines = parse_lrc(raw);
    if !lines.is_empty() {
        let quiet = is_instrumental(&lines);
        return Some(local_hit(
            query,
            if quiet { Vec::new() } else { lines },
            !quiet,
            quiet,
        ));
    }

    if only_instrumental(raw) {
        return Some(local_hit(query, Vec::new(), false, true));
    }
    let plain = parse_plain(raw);
    if plain.is_empty() {
        return None;
    }
    Some(local_hit(query, plain, false, false))
}

fn local_hit(
    query: &Query<'_>,
    lines: Vec<LyricsLine>,
    is_synced: bool,
    instrumental: bool,
) -> Hit {
    Hit {
        source: "Local",
        trust: LOCAL_TRUST,
        lines,
        is_synced,
        instrumental,
        title: query.title.to_owned(),
        artist: query.artist.to_owned(),
        album: query.album.map(str::to_owned),
        duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
        credit_name: None,
        credit_url: None,
    }
}

fn sylt_lines(content: Vec<(u32, String)>) -> Vec<LyricsLine> {
    const BREAKS: &[char] = &['\r', '\n'];
    let worded = content
        .iter()
        .any(|(_, text)| text.starts_with(BREAKS) || text.ends_with(BREAKS));
    if !worded {
        return content
            .into_iter()
            .filter_map(|(start, text)| {
                let text = text.trim().to_owned();
                if text.is_empty() {
                    return None;
                }
                Some(LyricsLine {
                    time_ms: u64::from(start),
                    end_ms: None,
                    text,
                    romanized: None,
                    writing_system: None,
                    words: Vec::new(),
                    voice_counter: false,
                    secondary_lines: Vec::new(),
                })
            })
            .collect();
    }

    let mut groups: Vec<Vec<LyricsWord>> = Vec::new();
    let mut open = false;
    for (start, text) in content {
        let start_ms = u64::from(start);
        if let Some(prev) = groups.iter_mut().rev().find_map(|words| words.last_mut()) {
            prev.end_ms = start_ms.max(prev.start_ms);
        }
        if !open || text.starts_with(BREAKS) {
            groups.push(Vec::new());
        }
        open = !text.ends_with(BREAKS);
        let cleaned = text.trim_matches(BREAKS);
        if cleaned.is_empty() {
            continue;
        }
        if let Some(last) = groups.last_mut() {
            last.push(LyricsWord {
                start_ms,
                end_ms: start_ms,
                text: cleaned.to_owned(),
            });
        }
    }
    groups
        .into_iter()
        .filter_map(|words| {
            let start = words.first()?.start_ms;
            let text: String = words.iter().map(|w| w.text.as_str()).collect();
            let text = text.trim().to_owned();
            if text.is_empty() {
                return None;
            }
            Some(LyricsLine {
                time_ms: start,
                end_ms: None,
                text,
                romanized: None,
                writing_system: None,
                words,
                voice_counter: false,
                secondary_lines: Vec::new(),
            })
        })
        .collect()
}

fn fetch_subsonic(query: &Query<'_>) -> Vec<Hit> {
    if query.track_provider != Some("subsonic") {
        return Vec::new();
    }
    let Some(track_id) = query.track_id else {
        return Vec::new();
    };
    let Some(data_dir) = query.data_dir else {
        return Vec::new();
    };
    let Some(StoredSession::Subsonic {
        server,
        username,
        token,
        salt,
        ..
    }) = load_session(data_dir, "subsonic")
    else {
        return Vec::new();
    };
    let Some(client) = http_client() else {
        return Vec::new();
    };

    if let Ok(body) = subsonic_get_json(
        client,
        &server,
        "getLyricsBySongId.view",
        &username,
        &token,
        &salt,
        &[("id", track_id), ("structured", "true")],
    ) && let Some(entries) = body
        .pointer("/subsonic-response/lyricsList/structuredLyrics")
        .and_then(Value::as_array)
    {
        let hits: Vec<Hit> = entries
            .iter()
            .filter(|entry| {
                matches!(
                    entry.get("kind").and_then(Value::as_str),
                    None | Some("main")
                )
            })
            .filter_map(|entry| parse_subsonic_structured(entry, query))
            .collect();
        if !hits.is_empty() {
            return hits;
        }
    }

    if let Ok(body) = subsonic_get_json(
        client,
        &server,
        "getLyrics.view",
        &username,
        &token,
        &salt,
        &[("artist", query.artist), ("title", query.title)],
    ) && let Some(text) = body
        .pointer("/subsonic-response/lyrics/value")
        .and_then(Value::as_str)
    {
        let trimmed = text.trim_start_matches('\u{feff}');
        let lines = parse_lrc(trimmed);
        if !lines.is_empty() {
            return vec![Hit {
                source: "Subsonic",
                trust: LOCAL_TRUST,
                lines,
                is_synced: true,
                instrumental: false,
                title: query.title.to_owned(),
                artist: query.artist.to_owned(),
                album: query.album.map(str::to_owned),
                duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
                credit_name: None,
                credit_url: None,
            }];
        }
        let plain = parse_plain(trimmed);
        if !plain.is_empty() {
            return vec![Hit {
                source: "Subsonic",
                trust: LOCAL_TRUST,
                lines: plain,
                is_synced: false,
                instrumental: false,
                title: query.title.to_owned(),
                artist: query.artist.to_owned(),
                album: query.album.map(str::to_owned),
                duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
                credit_name: None,
                credit_url: None,
            }];
        }
    }
    Vec::new()
}

fn parse_subsonic_structured(entry: &Value, query: &Query<'_>) -> Option<Hit> {
    let synced = entry
        .get("synced")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let offset = entry.get("offset").and_then(Value::as_f64).unwrap_or(0.0);
    let raw_lines = entry.get("line").and_then(Value::as_array)?;
    let shift_ms = |ms: f64| -> u64 { ((ms - offset).max(0.0)).round() as u64 };

    if synced {
        let mut lines = Vec::new();
        let cue_lines = entry.get("cueLine").and_then(Value::as_array);
        let agents = entry.get("agents").and_then(Value::as_array);
        let main_agent_id = agents
            .into_iter()
            .flatten()
            .find(|a| a.get("role").and_then(Value::as_str) == Some("main"))
            .and_then(|a| a.get("id").and_then(Value::as_str));

        if let Some(cue_lines) = cue_lines.filter(|c| !c.is_empty()) {
            let mut groups: Vec<Vec<&Value>> = vec![Vec::new(); raw_lines.len()];
            for cl in cue_lines {
                if let Some(idx) = cl
                    .get("index")
                    .and_then(Value::as_u64)
                    .and_then(|v| usize::try_from(v).ok())
                    && let Some(group) = groups.get_mut(idx)
                {
                    group.push(cl);
                }
            }
            if let Some(main_id) = main_agent_id {
                for group in &mut groups {
                    if group.len() > 1
                        && let Some(pos) = group.iter().position(|cl| {
                            cl.get("agentId").and_then(Value::as_str) == Some(main_id)
                        })
                    {
                        group.swap(0, pos);
                    }
                }
            }

            for (idx, line) in raw_lines.iter().enumerate() {
                let Some(start) = line.get("start").and_then(Value::as_f64) else {
                    continue;
                };
                let start_ms = shift_ms(start);
                let fallback_text = line
                    .get("value")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
                let Some(group) = groups.get(idx).filter(|g| !g.is_empty()) else {
                    lines.push(LyricsLine {
                        time_ms: start_ms,
                        end_ms: None,
                        text: fallback_text.to_owned(),
                        romanized: None,
                        writing_system: None,
                        words: Vec::new(),
                        voice_counter: false,
                        secondary_lines: Vec::new(),
                    });
                    continue;
                };
                let text = group[0]
                    .get("value")
                    .and_then(Value::as_str)
                    .unwrap_or(fallback_text)
                    .trim()
                    .to_owned();
                let end_ms = group[0].get("end").and_then(Value::as_f64).map(shift_ms);
                let voice_counter = group[0]
                    .get("agentId")
                    .and_then(Value::as_str)
                    .and_then(|id| {
                        agents
                            .into_iter()
                            .flatten()
                            .find(|a| a.get("id").and_then(Value::as_str) == Some(id))
                    })
                    .and_then(|a| a.get("role").and_then(Value::as_str))
                    == Some("voice");
                let words = parse_subsonic_cues(group[0].get("cue"), &shift_ms);
                let secondary_lines: Vec<LyricsLane> = group[1..]
                    .iter()
                    .filter_map(|&cl| {
                        let cwords = parse_subsonic_cues(cl.get("cue"), &shift_ms);
                        let lane_start = cwords
                            .first()
                            .map(|w| w.start_ms)
                            .or_else(|| cl.get("start").and_then(Value::as_f64).map(shift_ms))?;
                        let lane_end = cl
                            .get("end")
                            .and_then(Value::as_f64)
                            .map(shift_ms)
                            .or_else(|| cwords.last().map(|w| w.end_ms));
                        Some(LyricsLane {
                            time_ms: lane_start,
                            end_ms: lane_end,
                            text: cl
                                .get("value")
                                .and_then(Value::as_str)
                                .unwrap_or("")
                                .trim()
                                .to_owned(),
                            romanized: None,
                            writing_system: None,
                            words: cwords,
                        })
                    })
                    .collect();
                lines.push(LyricsLine {
                    time_ms: start_ms,
                    end_ms,
                    text,
                    romanized: None,
                    writing_system: None,
                    words,
                    voice_counter,
                    secondary_lines,
                });
            }
        }
        if lines.is_empty() {
            lines = raw_lines
                .iter()
                .filter_map(|line| {
                    let start = line.get("start").and_then(Value::as_f64)?;
                    let text = line.get("value").and_then(Value::as_str)?.trim().to_owned();
                    Some(LyricsLine {
                        time_ms: shift_ms(start),
                        end_ms: None,
                        text,
                        romanized: None,
                        writing_system: None,
                        words: Vec::new(),
                        voice_counter: false,
                        secondary_lines: Vec::new(),
                    })
                })
                .collect();
        }
        normalize(&mut lines);
        if !lines.is_empty() {
            return Some(Hit {
                source: "Subsonic",
                trust: LOCAL_TRUST,
                lines,
                is_synced: true,
                instrumental: false,
                title: query.title.to_owned(),
                artist: query.artist.to_owned(),
                album: query.album.map(str::to_owned),
                duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
                credit_name: None,
                credit_url: None,
            });
        }
    }

    let plain_text = raw_lines
        .iter()
        .filter_map(|l| l.get("value").and_then(Value::as_str))
        .collect::<Vec<_>>()
        .join("\n");
    let plain = parse_plain(&plain_text);
    if plain.is_empty() {
        return None;
    }
    Some(Hit {
        source: "Subsonic",
        trust: LOCAL_TRUST,
        lines: plain,
        is_synced: false,
        instrumental: false,
        title: query.title.to_owned(),
        artist: query.artist.to_owned(),
        album: query.album.map(str::to_owned),
        duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
        credit_name: None,
        credit_url: None,
    })
}

fn parse_subsonic_cues(cues: Option<&Value>, shift_ms: &dyn Fn(f64) -> u64) -> Vec<LyricsWord> {
    let Some(arr) = cues.and_then(Value::as_array) else {
        return Vec::new();
    };
    arr.iter()
        .filter_map(|cue| {
            let start = cue.get("start").and_then(Value::as_f64)?;
            let end = cue.get("end").and_then(Value::as_f64)?;
            let text = cue.get("value").and_then(Value::as_str)?.to_owned();
            Some(LyricsWord {
                start_ms: shift_ms(start),
                end_ms: shift_ms(end),
                text,
            })
        })
        .collect()
}

fn fetch_jellyfin(query: &Query<'_>) -> Vec<Hit> {
    if query.track_provider != Some("jellyfin") {
        return Vec::new();
    }
    let Some(track_id) = query.track_id else {
        return Vec::new();
    };
    let Some(data_dir) = query.data_dir else {
        return Vec::new();
    };
    let Some(StoredSession::Jellyfin {
        server,
        token,
        device_id,
        ..
    }) = load_session(data_dir, "jellyfin")
    else {
        return Vec::new();
    };
    let Some(client) = http_client() else {
        return Vec::new();
    };
    let Ok(body) = jellyfin_get_json(
        client,
        &server,
        &format!("/Audio/{track_id}/Lyrics"),
        &token,
        &device_id,
        &[],
    ) else {
        return Vec::new();
    };
    let _ = jellyfin_auth_header(&device_id);
    let Some(raw_lines) = body.get("Lyrics").and_then(Value::as_array) else {
        return Vec::new();
    };
    let offset = body
        .pointer("/Metadata/Offset")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let ticks_to_ms = |ticks: u64| ticks.saturating_add_signed(-offset) / 10_000;

    let all_timed = !raw_lines.is_empty()
        && raw_lines
            .iter()
            .all(|l| l.get("Start").and_then(Value::as_u64).is_some());

    if all_timed {
        let mut lines: Vec<LyricsLine> = raw_lines
            .iter()
            .filter_map(|line| {
                let start = line.get("Start").and_then(Value::as_u64)?;
                let text = line.get("Text").and_then(Value::as_str).unwrap_or("");
                let units: Vec<u16> = text.encode_utf16().collect();
                let words: Vec<LyricsWord> = line
                    .get("Cues")
                    .and_then(Value::as_array)
                    .into_iter()
                    .flatten()
                    .filter_map(|cue| {
                        let pos = cue.get("Position").and_then(Value::as_u64)? as usize;
                        let end_pos = cue.get("EndPosition").and_then(Value::as_u64)? as usize;
                        let w_start = cue.get("Start").and_then(Value::as_u64)?;
                        let w_end = cue.get("End").and_then(Value::as_u64).unwrap_or(w_start);
                        let slice = units.get(pos..end_pos.min(units.len()))?;
                        Some(LyricsWord {
                            start_ms: ticks_to_ms(w_start),
                            end_ms: ticks_to_ms(w_end),
                            text: String::from_utf16_lossy(slice),
                        })
                    })
                    .collect();
                Some(LyricsLine {
                    time_ms: ticks_to_ms(start),
                    end_ms: None,
                    text: text.trim().to_owned(),
                    romanized: None,
                    writing_system: None,
                    words,
                    voice_counter: false,
                    secondary_lines: Vec::new(),
                })
            })
            .collect();
        normalize(&mut lines);
        if !lines.is_empty() {
            return vec![Hit {
                source: "Jellyfin",
                trust: LOCAL_TRUST,
                lines,
                is_synced: true,
                instrumental: false,
                title: query.title.to_owned(),
                artist: query.artist.to_owned(),
                album: query.album.map(str::to_owned),
                duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
                credit_name: None,
                credit_url: None,
            }];
        }
    }

    let plain_text = raw_lines
        .iter()
        .filter_map(|l| l.get("Text").and_then(Value::as_str))
        .collect::<Vec<_>>()
        .join("\n");
    let plain = parse_plain(&plain_text);
    if plain.is_empty() {
        return Vec::new();
    }
    vec![Hit {
        source: "Jellyfin",
        trust: LOCAL_TRUST,
        lines: plain,
        is_synced: false,
        instrumental: false,
        title: query.title.to_owned(),
        artist: query.artist.to_owned(),
        album: query.album.map(str::to_owned),
        duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
        credit_name: None,
        credit_url: None,
    }]
}

fn fetch_plex(query: &Query<'_>) -> Vec<Hit> {
    if query.track_provider != Some("plex") {
        return Vec::new();
    }
    let Some(track_id) = query.track_id else {
        return Vec::new();
    };
    let Some(data_dir) = query.data_dir else {
        return Vec::new();
    };
    let Some(StoredSession::Plex { token, .. }) = load_session(data_dir, "plex") else {
        return Vec::new();
    };
    let Some(client) = http_client() else {
        return Vec::new();
    };
    let Ok((uri, srv_token, _)) = plex_resolve_music_section(client, data_dir, &token) else {
        return Vec::new();
    };
    let Ok(meta) = plex_get_json(
        client,
        &uri,
        &srv_token,
        &format!("/library/metadata/{}", url_component(track_id)),
        &[],
    ) else {
        return Vec::new();
    };
    let stream_id = meta
        .pointer("/MediaContainer/Metadata/0/Media")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
        .flat_map(|m| {
            m.get("Part")
                .and_then(Value::as_array)
                .into_iter()
                .flatten()
        })
        .flat_map(|p| {
            p.get("Stream")
                .and_then(Value::as_array)
                .into_iter()
                .flatten()
        })
        .find(|s| s.get("streamType").and_then(Value::as_u64) == Some(4))
        .and_then(|s| {
            s.get("id").and_then(Value::as_u64).or_else(|| {
                s.get("id")
                    .and_then(Value::as_str)
                    .and_then(|v| v.parse().ok())
            })
        });
    let Some(stream_id) = stream_id else {
        return Vec::new();
    };
    let Ok(resp) = client
        .get(format!("{uri}/library/streams/{stream_id}"))
        .header("X-Plex-Token", &srv_token)
        .send()
    else {
        return Vec::new();
    };
    if !resp.status().is_success() {
        return Vec::new();
    }
    let Ok(raw) = resp.text() else {
        return Vec::new();
    };
    let text = raw.trim_start_matches('\u{feff}');
    let lines = parse_lrc(text);
    if !lines.is_empty() {
        return vec![Hit {
            source: "Plex",
            trust: LOCAL_TRUST,
            lines,
            is_synced: true,
            instrumental: false,
            title: query.title.to_owned(),
            artist: query.artist.to_owned(),
            album: query.album.map(str::to_owned),
            duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
            credit_name: None,
            credit_url: None,
        }];
    }
    let plain = parse_plain(text);
    if plain.is_empty() {
        return Vec::new();
    }
    vec![Hit {
        source: "Plex",
        trust: LOCAL_TRUST,
        lines: plain,
        is_synced: false,
        instrumental: false,
        title: query.title.to_owned(),
        artist: query.artist.to_owned(),
        album: query.album.map(str::to_owned),
        duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
        credit_name: None,
        credit_url: None,
    }]
}

fn fetch_youtube(query: &Query<'_>) -> Vec<Hit> {
    let Some(client) = http_client() else {
        return Vec::new();
    };
    if query.track_provider == Some("youtube")
        && let Some(id) = query.track_id
        && let Some(lines) = youtube_sheet(client, id)
    {
        return vec![Hit {
            source: "YouTube Music",
            trust: CATALOG_TRUST,
            lines,
            is_synced: false,
            instrumental: false,
            title: query.title.to_owned(),
            artist: query.artist.to_owned(),
            album: query.album.map(str::to_owned),
            duration_secs: (query.duration_secs > 0).then_some(query.duration_secs),
            credit_name: None,
            credit_url: None,
        }];
    }

    let wanted = if query.artist.is_empty() {
        query.title.to_owned()
    } else {
        format!("{} {}", query.title, query.artist)
    };
    let Ok(resp) = client
        .post(YT_SEARCH_URL)
        .header("Origin", YT_ORIGIN)
        .header("Referer", format!("{YT_ORIGIN}/"))
        .header("User-Agent", YT_CHROME_UA)
        .json(&json!({
            "context": {
                "client": {
                    "clientName": "WEB_REMIX",
                    "clientVersion": YT_CLIENT_VERSION,
                    "hl": "en",
                    "gl": "US"
                }
            },
            "query": wanted,
            "params": YT_SONGS_PARAMS
        }))
        .send()
    else {
        return Vec::new();
    };
    if !resp.status().is_success() {
        return Vec::new();
    }
    let Ok(body) = resp.json::<Value>() else {
        return Vec::new();
    };
    let mut renderers = Vec::new();
    collect_values(&body, "musicResponsiveListItemRenderer", &mut renderers);
    let mut candidates = Vec::new();
    for r in renderers {
        if let Some(cand) = parse_yt_search_candidate(r) {
            let probe = Hit {
                source: "YouTube Music",
                trust: CATALOG_TRUST,
                lines: Vec::new(),
                is_synced: false,
                instrumental: false,
                title: cand.1.clone(),
                artist: cand.2.clone(),
                album: cand.3.clone(),
                duration_secs: cand.4,
                credit_name: None,
                credit_url: None,
            };
            if matched(query, &probe) {
                let sc = score_hit(query, &probe);
                candidates.push((cand.0, probe, sc));
            }
        }
    }
    candidates.sort_by_key(|c| std::cmp::Reverse(c.2));
    candidates.truncate(3);

    let mut hits = Vec::new();
    for (video_id, mut hit, _) in candidates {
        if query.track_provider == Some("youtube") && query.track_id == Some(video_id.as_str()) {
            continue;
        }
        if let Some(lines) = youtube_sheet(client, &video_id) {
            hit.lines = lines;
            hits.push(hit);
        }
    }
    hits
}

fn youtube_sheet(client: &reqwest::blocking::Client, video_id: &str) -> Option<Vec<LyricsLine>> {
    let next: Value = client
        .post(YT_NEXT_URL)
        .header("Origin", YT_ORIGIN)
        .header("Referer", format!("{YT_ORIGIN}/"))
        .header("User-Agent", YT_CHROME_UA)
        .json(&json!({
            "context": {
                "client": {
                    "clientName": "WEB_REMIX",
                    "clientVersion": YT_CLIENT_VERSION,
                    "hl": "en",
                    "gl": "US"
                }
            },
            "videoId": video_id,
            "playlistId": format!("RDAMVM{video_id}"),
            "enablePersistentPlaylistPanel": true
        }))
        .send()
        .ok()?
        .json()
        .ok()?;
    let mut endpoints = Vec::new();
    collect_values(&next, "browseEndpoint", &mut endpoints);
    let browse_id = endpoints.into_iter().find_map(|ep| {
        let kind = ep
            .pointer(
                "/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType",
            )
            .and_then(Value::as_str);
        let id = ep.get("browseId").and_then(Value::as_str)?;
        (kind == Some("MUSIC_PAGE_TYPE_TRACK_LYRICS") || id.starts_with("MPLYt")).then_some(id)
    })?;

    let browse: Value = client
        .post(YT_BROWSE_URL)
        .header("Origin", YT_ORIGIN)
        .header("Referer", format!("{YT_ORIGIN}/"))
        .header("User-Agent", YT_CHROME_UA)
        .json(&json!({
            "context": {
                "client": {
                    "clientName": "WEB_REMIX",
                    "clientVersion": YT_CLIENT_VERSION,
                    "hl": "en",
                    "gl": "US"
                }
            },
            "browseId": browse_id
        }))
        .send()
        .ok()?
        .json()
        .ok()?;
    let mut shelves = Vec::new();
    collect_values(&browse, "musicDescriptionShelfRenderer", &mut shelves);
    let text = shelves.into_iter().find_map(|shelf| {
        let runs = shelf.pointer("/description/runs")?.as_array()?;
        let joined: String = runs
            .iter()
            .filter_map(|r| r.get("text").and_then(Value::as_str))
            .collect();
        (!joined.trim().is_empty()).then_some(joined)
    })?;
    let lines = parse_plain(&text);
    (!lines.is_empty()).then_some(lines)
}

fn collect_values<'a>(val: &'a Value, key: &str, out: &mut Vec<&'a Value>) {
    match val {
        Value::Object(map) => {
            for (k, v) in map {
                if k == key {
                    out.push(v);
                }
                collect_values(v, key, out);
            }
        }
        Value::Array(arr) => {
            for v in arr {
                collect_values(v, key, out);
            }
        }
        _ => {}
    }
}

type YtSearchCandidate = (String, String, String, Option<String>, Option<u64>);

fn parse_yt_search_candidate(r: &Value) -> Option<YtSearchCandidate> {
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
        })?
        .to_owned();
    let flex = r.get("flexColumns").and_then(Value::as_array)?;
    let title: String = flex
        .first()?
        .pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs")
        .and_then(Value::as_array)?
        .iter()
        .filter_map(|run| run.get("text").and_then(Value::as_str))
        .collect();
    let title = title.trim().to_owned();
    if title.is_empty() {
        return None;
    }

    let mut artist = String::new();
    let mut album: Option<String> = None;
    let mut duration_secs: Option<u64> = None;

    if let Some(runs) = flex
        .get(1)
        .and_then(|c| c.pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs"))
        .and_then(Value::as_array)
    {
        let mut segments = Vec::new();
        let mut cur = String::new();
        for run in runs {
            let t = run.get("text").and_then(Value::as_str).unwrap_or("");
            if matches!(t.trim(), "•" | "·") {
                if !cur.trim().is_empty() {
                    segments.push(cur.trim().to_owned());
                    cur.clear();
                }
            } else {
                cur.push_str(t);
            }
        }
        if !cur.trim().is_empty() {
            segments.push(cur.trim().to_owned());
        }
        if segments.len() >= 2 && matches!(segments[0].to_lowercase().as_str(), "song" | "video") {
            segments.remove(0);
        }
        for seg in segments {
            if duration_secs.is_none()
                && let Some(secs) = parse_mm_ss(&seg)
            {
                duration_secs = Some(secs);
                continue;
            }
            if seg.ends_with("plays") || seg.ends_with("views") {
                continue;
            }
            if artist.is_empty() {
                artist = seg;
            } else if album.is_none() {
                album = Some(seg);
            }
        }
    }

    Some((video_id, title, artist, album, duration_secs))
}

fn parse_mm_ss(raw: &str) -> Option<u64> {
    let trimmed = raw.trim();
    if !trimmed.contains(':') {
        return None;
    }
    let parts: Vec<u64> = trimmed
        .split(':')
        .map(|p| p.trim().parse::<u64>().ok())
        .collect::<Option<Vec<_>>>()?;
    match parts.as_slice() {
        [m, s] if *s < 60 => Some(m * 60 + s),
        [h, m, s] if *m < 60 && *s < 60 => Some(h * 3600 + m * 60 + s),
        _ => None,
    }
}

#[derive(Deserialize)]
struct LrcRedFound {
    #[serde(default)]
    results: Vec<LrcRedMatch>,
}

#[derive(Deserialize)]
struct LrcRedMatch {
    #[serde(default)]
    track_name: String,
    #[serde(default)]
    artist_name: String,
    #[serde(default)]
    album_name: String,
    #[serde(default)]
    duration: u64,
    #[serde(default)]
    timing_type: String,
    #[serde(rename = "lyricsUrl")]
    lyrics_url: Option<String>,
}

fn fetch_lrcred(query: &Query<'_>) -> Vec<Hit> {
    if query.artist.is_empty() {
        return Vec::new();
    }
    let Some(client) = http_client() else {
        return Vec::new();
    };
    let mut tried: Vec<String> = Vec::new();
    let scopes: &[Option<&str>] = if query.album.is_some() {
        &[query.album, None]
    } else {
        &[None]
    };
    for &album in scopes {
        let mut found = query_lrcred_endpoint(client, query, album);
        found.sort_by_key(|m| m.timing_type != "word" && m.timing_type != "syllable");
        for best in &found {
            let Some(url) = best.lyrics_url.as_deref() else {
                continue;
            };
            if !url.starts_with("https://") || tried.iter().any(|u| u == url) {
                continue;
            }
            tried.push(url.to_owned());
            let Ok(resp) = client.get(url).header("User-Agent", LRCRED_AGENT).send() else {
                continue;
            };
            if !resp.status().is_success() {
                continue;
            }
            let Ok(xml) = resp.text() else {
                continue;
            };
            // Skip sheets lrc.red copied from Kugou so they are not ranked as Apple Music.
            if ttml_origin(&xml).as_deref() == Some("kugou") {
                log::debug!("lyrics: skipping lrc.red kugou copy {url}");
                continue;
            }
            let Some((lines, is_synced, instrumental)) = parse_ttml(&xml) else {
                continue;
            };
            return vec![Hit {
                source: LRCRED_NAME,
                trust: LRCRED_TRUST,
                lines,
                is_synced,
                instrumental,
                title: best.track_name.clone(),
                artist: best.artist_name.clone(),
                album: (!best.album_name.is_empty()).then(|| best.album_name.clone()),
                duration_secs: (best.duration > 0).then_some(best.duration),
                credit_name: None,
                credit_url: None,
            }];
        }
    }
    Vec::new()
}

fn ttml_origin(xml: &str) -> Option<String> {
    const ORIGIN: &str = "https://lrc.red/ns/src";
    let doc = roxmltree::Document::parse(xml).ok()?;
    doc.root_element()
        .attribute((ORIGIN, "src"))
        .map(str::to_owned)
}

fn query_lrcred_endpoint(
    client: &reqwest::blocking::Client,
    query: &Query<'_>,
    album: Option<&str>,
) -> Vec<LrcRedMatch> {
    let dur = query.duration_secs.to_string();
    let mut params = vec![("track", query.title), ("artist", query.artist)];
    if let Some(album) = album {
        params.push(("album", album));
    }
    if query.duration_secs > 0 {
        params.push(("duration", dur.as_str()));
    }
    let Ok(resp) = client
        .get(LRCRED_SEARCH_URL)
        .query(&params)
        .header("User-Agent", LRCRED_AGENT)
        .send()
    else {
        return Vec::new();
    };
    if !resp.status().is_success() {
        return Vec::new();
    }
    resp.json::<LrcRedFound>()
        .map(|f| {
            f.results
                .into_iter()
                .filter(|m| {
                    let dur = (m.duration > 0).then_some(m.duration);
                    matched_meta(query, &m.track_name, &m.artist_name, dur)
                })
                .collect()
        })
        .unwrap_or_default()
}

#[derive(Deserialize)]
struct LrcLibItem {
    #[serde(rename = "trackName")]
    track_name: Option<String>,
    #[serde(rename = "artistName")]
    artist_name: Option<String>,
    #[serde(rename = "albumName")]
    album_name: Option<String>,
    duration: Option<f64>,
    #[serde(rename = "plainLyrics")]
    plain_lyrics: Option<String>,
    #[serde(rename = "syncedLyrics")]
    synced_lyrics: Option<String>,
    #[serde(default)]
    instrumental: bool,
    lyricsfile: Option<String>,
}

#[derive(Deserialize)]
struct GeniusSearchAnswer {
    response: Option<GeniusSearchResult>,
}

#[derive(Deserialize)]
struct GeniusSearchResult {
    #[serde(default)]
    sections: Vec<GeniusSection>,
}

#[derive(Deserialize)]
struct GeniusSection {
    #[serde(default)]
    hits: Vec<GeniusHitItem>,
}

#[derive(Deserialize)]
struct GeniusHitItem {
    #[serde(default, rename = "type")]
    kind: String,
    result: Option<GeniusSong>,
}

#[derive(Deserialize)]
struct GeniusSong {
    #[serde(default)]
    id: u64,
    #[serde(default)]
    title: String,
    #[serde(default)]
    primary_artist_names: String,
    #[serde(default)]
    artist_names: String,
    #[serde(default)]
    path: String,
    #[serde(default)]
    instrumental: bool,
}

impl GeniusSong {
    fn artist(&self) -> &str {
        if self.primary_artist_names.is_empty() {
            &self.artist_names
        } else {
            &self.primary_artist_names
        }
    }

    fn matches(&self, query: &Query<'_>) -> bool {
        self.path.starts_with('/')
            && !self.path.starts_with("//")
            && matched_meta(query, &self.title, self.artist(), None)
    }
}

fn fetch_genius(query: &Query<'_>) -> Vec<Hit> {
    let Some(client) = http_client() else {
        return Vec::new();
    };
    let wanted = format!("{} {}", query.title, query.artist);
    let Ok(resp) = client
        .get(GENIUS_SEARCH)
        .query(&[("q", wanted.as_str()), ("per_page", GENIUS_PAGE_SIZE)])
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/json")
        .timeout(GENIUS_TIMEOUT)
        .send()
    else {
        return Vec::new();
    };
    if !resp.status().is_success() {
        return Vec::new();
    }
    let Ok(answer) = resp.json::<GeniusSearchAnswer>() else {
        return Vec::new();
    };
    let songs = answer
        .response
        .map(|r| r.sections)
        .unwrap_or_default()
        .into_iter()
        .flat_map(|s| s.hits)
        .filter(|h| h.kind == "song")
        .filter_map(|h| h.result);

    let mut picked: Vec<GeniusSong> = Vec::new();
    for song in songs.filter(|s| s.matches(query)) {
        if picked.len() >= GENIUS_CANDIDATES || picked.iter().any(|o| o.path == song.path) {
            continue;
        }
        picked.push(song);
    }

    let mut hits = Vec::new();
    for song in picked {
        if song.instrumental {
            if let Some(hit) = genius_hit(&song, None) {
                hits.push(hit);
            }
            continue;
        }
        if song.id == 0 {
            continue;
        }
        let url = format!("{GENIUS_SITE}/songs/{}/embed.js", song.id);
        let Ok(resp) = client
            .get(&url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/javascript")
            .timeout(GENIUS_TIMEOUT)
            .send()
        else {
            continue;
        };
        if !resp.status().is_success() {
            continue;
        }
        let Ok(script) = resp.text() else {
            continue;
        };
        if let Some(body) = genius_embed_lyrics(&script)
            && let Some(hit) = genius_hit(&song, Some(&body))
        {
            hits.push(hit);
        }
    }
    hits
}

fn genius_hit(song: &GeniusSong, text: Option<&str>) -> Option<Hit> {
    let labelled = text.is_some_and(only_instrumental);
    let quiet = song.instrumental || labelled;
    let lines = if quiet {
        Vec::new()
    } else {
        parse_plain(text?)
    };
    if lines.is_empty() && !quiet {
        return None;
    }
    Some(Hit {
        source: GENIUS_NAME,
        trust: 0,
        lines,
        is_synced: false,
        instrumental: quiet,
        title: song.title.clone(),
        artist: song.artist().to_owned(),
        album: None,
        duration_secs: None,
        credit_name: Some(GENIUS_NAME.to_owned()),
        credit_url: Some(format!("{GENIUS_SITE}{}", song.path)),
    })
}

fn genius_embed_lyrics(script: &str) -> Option<String> {
    let markup = genius_embed_markup(script)?;
    let text = genius_html_text(genius_embed_body(&markup)?);
    (!text.is_empty()).then_some(text)
}

fn genius_embed_markup(script: &str) -> Option<String> {
    let start = script.find(GENIUS_PAYLOAD)? + GENIUS_PAYLOAD.len();
    let mut json = String::new();
    let mut chars = script[start..].chars();
    loop {
        match chars.next()? {
            '\'' => break,
            '\\' => json.push(match chars.next()? {
                'n' => '\n',
                'r' => '\r',
                't' => '\t',
                'b' => '\u{8}',
                'f' => '\u{c}',
                'v' => '\u{b}',
                '0' => '\0',
                'x' => genius_hex_char(&mut chars, 2)?,
                'u' => genius_hex_char(&mut chars, 4)?,
                other => other,
            }),
            letter => json.push(letter),
        }
    }
    serde_json::from_str(&json).ok()
}

fn genius_embed_body(markup: &str) -> Option<&str> {
    let class = markup.find(GENIUS_BODY)?;
    let start = class + markup[class..].find('>')? + 1;
    let mut depth = 1;
    let mut at = start;
    while let Some(offset) = markup[at..].find('<') {
        let lt = at + offset;
        let tag = &markup[lt + 1..];
        if tag.starts_with("/div") {
            depth -= 1;
            if depth == 0 {
                return Some(&markup[start..lt]);
            }
        } else if tag.starts_with("div") {
            depth += 1;
        }
        at = lt + 1;
    }
    None
}

fn genius_html_text(body: &str) -> String {
    let mut flat = String::with_capacity(body.len());
    let mut rest = body;
    while let Some(lt) = rest.find('<') {
        genius_append_words(&mut flat, &rest[..lt]);
        let Some(gt) = rest[lt..].find('>') else {
            break;
        };
        let tag = rest[lt + 1..lt + gt].trim_start();
        let closing = tag.starts_with('/');
        let name = tag
            .trim_start_matches('/')
            .split(|c: char| c.is_ascii_whitespace() || c == '/')
            .next()
            .unwrap_or_default();
        match (closing, name.to_ascii_lowercase().as_str()) {
            (false, "br") => flat.push('\n'),
            (true, "p") => flat.push_str("\n\n"),
            _ => {}
        }
        rest = &rest[lt + gt + 1..];
    }
    genius_append_words(&mut flat, rest);

    let mut sheet = String::with_capacity(flat.len());
    let mut blank = true;
    for line in flat.lines().map(str::trim) {
        if line.is_empty() {
            blank = true;
            continue;
        }
        if !sheet.is_empty() {
            sheet.push_str(if blank { "\n\n" } else { "\n" });
        }
        sheet.push_str(line);
        blank = false;
    }
    sheet
}

fn genius_append_words(out: &mut String, raw: &str) {
    let mut space = false;
    let mut run = String::with_capacity(raw.len());
    for letter in raw.chars() {
        if letter.is_ascii_whitespace() {
            space = true;
        } else {
            if space {
                run.push(' ');
                space = false;
            }
            run.push(letter);
        }
    }
    if space {
        run.push(' ');
    }
    out.push_str(&genius_decode_entities(&run));
}

fn genius_hex_char(chars: &mut std::str::Chars<'_>, digits: usize) -> Option<char> {
    let code: String = chars.take(digits).collect();
    char::from_u32(u32::from_str_radix(&code, 16).ok()?)
}

fn genius_decode_entities(text: &str) -> String {
    if !text.contains('&') {
        return text.to_owned();
    }
    let mut out = String::with_capacity(text.len());
    let mut rest = text;
    while let Some(pos) = rest.find('&') {
        out.push_str(&rest[..pos]);
        let after = &rest[pos + 1..];
        let end = after
            .as_bytes()
            .iter()
            .take(GENIUS_REFERENCE_REACH)
            .position(|b| *b == b';');
        let Some(end) = end else {
            out.push('&');
            rest = after;
            continue;
        };
        match genius_decode_reference(&after[..end]) {
            Some(ch) => {
                out.push(ch);
                rest = &after[end + 1..];
            }
            None => {
                out.push('&');
                rest = after;
            }
        }
    }
    out.push_str(rest);
    out
}

fn genius_decode_reference(entity: &str) -> Option<char> {
    if let Some(number) = entity.strip_prefix('#') {
        let code = match number.strip_prefix(['x', 'X']) {
            Some(hex) => u32::from_str_radix(hex, 16).ok(),
            None => number.parse::<u32>().ok(),
        }?;
        return char::from_u32(code);
    }
    Some(match entity {
        "amp" => '&',
        "lt" => '<',
        "gt" => '>',
        "quot" => '"',
        "apos" => '\'',
        "nbsp" => '\u{a0}',
        "ndash" => '\u{2013}',
        "mdash" => '\u{2014}',
        "hellip" => '\u{2026}',
        "lsquo" => '\u{2018}',
        "rsquo" => '\u{2019}',
        "ldquo" => '\u{201c}',
        "rdquo" => '\u{201d}',
        _ => return None,
    })
}

fn fetch_lrclib(query: &Query<'_>) -> Vec<Hit> {
    let Some(client) = http_client() else {
        return Vec::new();
    };

    if !query.artist.is_empty() && query.duration_secs > 0 {
        let mut params = vec![
            ("track_name", query.title.to_owned()),
            ("artist_name", query.artist.to_owned()),
            ("duration", query.duration_secs.to_string()),
        ];
        if let Some(album) = query.album {
            params.push(("album_name", album.to_owned()));
        }
        if let Ok(resp) = client
            .get(LRCLIB_GET_URL)
            .query(&params)
            .header("User-Agent", USER_AGENT)
            .send()
            && resp.status().is_success()
            && let Ok(item) = resp.json::<LrcLibItem>()
            && let Some(hit) = parse_lrclib_item(item, query)
        {
            return vec![hit];
        }
    }

    let mut params = vec![("track_name", query.title.to_owned())];
    if !query.artist.is_empty() {
        params.push(("artist_name", query.artist.to_owned()));
    }
    let Ok(resp) = client
        .get(LRCLIB_SEARCH_URL)
        .query(&params)
        .header("User-Agent", USER_AGENT)
        .send()
    else {
        return Vec::new();
    };
    if !resp.status().is_success() {
        return Vec::new();
    }
    let Ok(items) = resp.json::<Vec<LrcLibItem>>() else {
        return Vec::new();
    };
    items
        .into_iter()
        .filter(|item| {
            let dur = item
                .duration
                .filter(|d| d.is_finite() && *d > 0.0)
                .map(|d| d.round() as u64);
            matched_meta(
                query,
                item.track_name.as_deref().unwrap_or(query.title),
                item.artist_name.as_deref().unwrap_or(query.artist),
                dur,
            )
        })
        .filter_map(|item| parse_lrclib_item(item, query))
        .collect()
}

fn parse_lrclib_lyricsfile(text: &str) -> Option<Vec<LyricsLine>> {
    const MAX_BYTES: usize = 512 * 1024;
    if text.len() > MAX_BYTES {
        return None;
    }

    #[derive(Default)]
    struct RawWord {
        text: Option<String>,
        start_ms: Option<u64>,
        end_ms: Option<u64>,
    }

    #[derive(Default)]
    struct RawLine {
        text: Option<String>,
        start_ms: Option<u64>,
        end_ms: Option<u64>,
        words: Vec<RawWord>,
    }

    fn flush_word(line: &mut RawLine, word: &mut Option<RawWord>) {
        if let Some(w) = word.take() {
            line.words.push(w);
        }
    }

    fn flush_line(out: &mut Vec<RawLine>, line: &mut Option<RawLine>, word: &mut Option<RawWord>) {
        if let Some(mut l) = line.take() {
            flush_word(&mut l, word);
            out.push(l);
        }
    }

    fn yaml_scalar(raw: &str) -> Option<String> {
        let s = raw.trim();
        if s.is_empty() || s == "null" || s == "~" {
            return None;
        }
        if let Some(inner) = s.strip_prefix('\'').and_then(|v| v.strip_suffix('\'')) {
            return Some(inner.replace("''", "'"));
        }
        if s.starts_with('"') && s.ends_with('"') && s.len() >= 2 {
            if let Ok(decoded) = serde_json::from_str::<String>(s) {
                return Some(decoded);
            }
            return Some(s[1..s.len() - 1].to_owned());
        }
        Some(s.to_owned())
    }

    fn yaml_u64(raw: &str) -> Option<u64> {
        let s = raw.trim();
        if s.is_empty() || s == "null" || s == "~" {
            return None;
        }
        s.parse::<u64>().ok()
    }

    fn set_line_field(line: &mut RawLine, key: &str, val: &str, in_words: &mut bool) {
        match key {
            "text" => {
                *in_words = false;
                line.text = yaml_scalar(val);
            }
            "start_ms" => {
                *in_words = false;
                line.start_ms = yaml_u64(val);
            }
            "end_ms" => {
                *in_words = false;
                line.end_ms = yaml_u64(val);
            }
            "words" => {
                *in_words = true;
            }
            _ => {
                *in_words = false;
            }
        }
    }

    fn set_word_field(word: &mut RawWord, key: &str, val: &str) {
        match key {
            "text" => word.text = yaml_scalar(val),
            "start_ms" => word.start_ms = yaml_u64(val),
            "end_ms" => word.end_ms = yaml_u64(val),
            _ => {}
        }
    }

    let mut raw_lines = Vec::new();
    let mut cur_line: Option<RawLine> = None;
    let mut cur_word: Option<RawWord> = None;
    let mut in_lines = false;
    let mut in_words = false;
    let mut line_indent: Option<usize> = None;
    let mut word_indent: Option<usize> = None;

    for raw in text.lines() {
        let trimmed = raw.trim_end_matches('\r');
        let content = trimmed.trim_start_matches(' ');
        if content.is_empty() || content.starts_with('#') {
            continue;
        }
        let indent = trimmed.len() - content.len();
        if !in_lines {
            if indent == 0 && content == "lines:" {
                in_lines = true;
            }
            continue;
        }
        if indent == 0 && !content.starts_with("- ") {
            break;
        }
        if let Some(after_dash) = content.strip_prefix("- ") {
            let is_line_item = line_indent.is_none_or(|li| indent <= li);
            if is_line_item && (!in_words || line_indent.is_some_and(|li| indent == li)) {
                flush_line(&mut raw_lines, &mut cur_line, &mut cur_word);
                line_indent = Some(indent);
                word_indent = None;
                in_words = false;
                let mut l = RawLine::default();
                if let Some((k, v)) = after_dash.split_once(':') {
                    set_line_field(&mut l, k.trim(), v, &mut in_words);
                }
                cur_line = Some(l);
            } else if in_words && let Some(line) = cur_line.as_mut() {
                flush_word(line, &mut cur_word);
                word_indent.get_or_insert(indent);
                let mut w = RawWord::default();
                if let Some((k, v)) = after_dash.split_once(':') {
                    set_word_field(&mut w, k.trim(), v);
                }
                cur_word = Some(w);
            }
            continue;
        }
        let Some((k, v)) = content.split_once(':') else {
            continue;
        };
        let key = k.trim();
        if in_words
            && let Some(wi) = word_indent
            && indent > wi
            && let Some(w) = cur_word.as_mut()
        {
            set_word_field(w, key, v);
        } else if let Some(line) = cur_line.as_mut() {
            flush_word(line, &mut cur_word);
            set_line_field(line, key, v, &mut in_words);
            if in_words {
                word_indent = None;
            }
        }
    }
    flush_line(&mut raw_lines, &mut cur_line, &mut cur_word);

    let mut lines: Vec<LyricsLine> = raw_lines
        .into_iter()
        .filter_map(|line| {
            let start_ms = line.start_ms?;
            let text = line.text?;
            let words: Vec<LyricsWord> = line
                .words
                .into_iter()
                .filter_map(|w| {
                    let ws = w.start_ms?;
                    let wt = w.text?;
                    Some(LyricsWord {
                        start_ms: ws,
                        end_ms: w.end_ms.unwrap_or(ws).max(ws),
                        text: wt,
                    })
                })
                .collect();
            Some(LyricsLine {
                time_ms: start_ms,
                end_ms: line.end_ms,
                text,
                romanized: None,
                writing_system: None,
                words,
                voice_counter: false,
                secondary_lines: Vec::new(),
            })
        })
        .collect();
    normalize(&mut lines);
    (!lines.is_empty()).then_some(lines)
}

fn lrclib_agrees(filed: &[LyricsLine], synced: &[LyricsLine]) -> bool {
    const DRIFT_MS: u128 = 1000;
    const SHARED: usize = 3;
    let fold = |s: &str| -> String {
        s.chars()
            .filter(|c| c.is_alphanumeric())
            .flat_map(char::to_lowercase)
            .collect()
    };
    let mut sung: std::collections::HashMap<String, Vec<u64>> = std::collections::HashMap::new();
    for line in synced {
        sung.entry(fold(&line.text)).or_default().push(line.time_ms);
    }
    sung.remove("");
    let mut gaps: Vec<i128> = filed
        .iter()
        .filter_map(|line| {
            let starts = sung.get(&fold(&line.text))?;
            let next = starts.partition_point(|start| *start < line.time_ms);
            starts[next.saturating_sub(1)..]
                .iter()
                .take(2)
                .map(|start| line.time_ms as i128 - *start as i128)
                .min_by_key(|gap| gap.unsigned_abs())
        })
        .collect();
    if gaps.len() < SHARED {
        return true;
    }
    gaps.sort_unstable();
    gaps[gaps.len() / 2].unsigned_abs() <= DRIFT_MS
}

fn parse_lrclib_item(item: LrcLibItem, query: &Query<'_>) -> Option<Hit> {
    let item_title = item.track_name.unwrap_or_else(|| query.title.to_owned());
    let item_artist = item.artist_name.unwrap_or_else(|| query.artist.to_owned());
    let item_dur = item
        .duration
        .filter(|d| d.is_finite() && *d > 0.0)
        .map(|d| d.round() as u64);

    if item.instrumental {
        return Some(Hit {
            source: "LrcLib",
            trust: 0,
            lines: Vec::new(),
            is_synced: false,
            instrumental: true,
            title: item_title,
            artist: item_artist,
            album: item.album_name,
            duration_secs: item_dur,
            credit_name: None,
            credit_url: None,
        });
    }
    let synced = item
        .synced_lyrics
        .as_deref()
        .map(parse_lrc)
        .filter(|lines| !lines.is_empty());
    let sheet = item
        .lyricsfile
        .as_deref()
        .and_then(parse_lrclib_lyricsfile)
        .filter(|filed| synced.as_deref().is_none_or(|s| lrclib_agrees(filed, s)))
        .or(synced);
    if let Some(lines) = sheet {
        let quiet = is_instrumental(&lines);
        return Some(Hit {
            source: "LrcLib",
            trust: 0,
            lines: if quiet { Vec::new() } else { lines },
            is_synced: !quiet,
            instrumental: quiet,
            title: item_title,
            artist: item_artist,
            album: item.album_name,
            duration_secs: item_dur,
            credit_name: None,
            credit_url: None,
        });
    }
    if let Some(plain) = item.plain_lyrics.as_deref() {
        if only_instrumental(plain) {
            return Some(Hit {
                source: "LrcLib",
                trust: 0,
                lines: Vec::new(),
                is_synced: false,
                instrumental: true,
                title: item_title,
                artist: item_artist,
                album: item.album_name,
                duration_secs: item_dur,
                credit_name: None,
                credit_url: None,
            });
        }
        let lines = parse_plain(plain);
        if !lines.is_empty() {
            return Some(Hit {
                source: "LrcLib",
                trust: 0,
                lines,
                is_synced: false,
                instrumental: false,
                title: item_title,
                artist: item_artist,
                album: item.album_name,
                duration_secs: item_dur,
                credit_name: None,
                credit_url: None,
            });
        }
    }
    None
}

#[derive(Deserialize)]
struct KugouSearchAnswer {
    data: Option<KugouSearchData>,
}

#[derive(Deserialize)]
struct KugouSearchData {
    #[serde(default)]
    info: Vec<KugouSong>,
}

#[derive(Clone, Deserialize)]
struct KugouSong {
    hash: String,
    #[serde(default)]
    duration: u64,
    #[serde(default, rename = "songname")]
    name: String,
    #[serde(default, rename = "singername")]
    singer: String,
    #[serde(default, rename = "album_name")]
    album: String,
}

#[derive(Deserialize)]
struct KugouCandidateAnswer {
    #[serde(default)]
    candidates: Vec<KugouCandidate>,
}

#[derive(Clone, Deserialize)]
struct KugouCandidate {
    id: String,
    accesskey: String,
    #[serde(default)]
    krctype: u8,
}

#[derive(Deserialize)]
struct KugouDownload {
    content: Option<String>,
}

fn fetch_kugou(query: &Query<'_>) -> Vec<Hit> {
    let Some(client) = http_client() else {
        return Vec::new();
    };
    let wanted = if query.artist.is_empty() {
        query.title.to_owned()
    } else {
        format!("{} {}", query.artist, query.title)
    };
    let keyword = url_component(&wanted);
    let Ok(resp) = client
        .get(format!(
            "{KUGOU_SEARCH}?format=json&keyword={keyword}&page=1&pagesize={KUGOU_PAGE}&showtype=1"
        ))
        .header("User-Agent", USER_AGENT)
        .send()
    else {
        return Vec::new();
    };
    if !resp.status().is_success() {
        return Vec::new();
    }
    let Ok(answer) = resp.json::<KugouSearchAnswer>() else {
        return Vec::new();
    };
    let mut songs = answer.data.map(|d| d.info).unwrap_or_default();
    songs.sort_by_key(|s| s.duration.abs_diff(query.duration_secs));
    songs.truncate(KUGOU_SONGS);

    std::thread::scope(|s| {
        let handles: Vec<_> = songs
            .into_iter()
            .filter(|song| {
                matched_meta(
                    query,
                    &song.name,
                    &song.singer,
                    (song.duration > 0).then_some(song.duration),
                )
            })
            .map(|song| {
                s.spawn(move || {
                    let dur_ms = (song.duration * 1000).to_string();
                    let resp = client
                        .get(KUGOU_CANDIDATES)
                        .query(&[
                            ("ver", "1"),
                            ("man", "yes"),
                            ("client", "mobi"),
                            ("hash", song.hash.as_str()),
                            ("duration", dur_ms.as_str()),
                        ])
                        .header("User-Agent", USER_AGENT)
                        .send()
                        .ok()?;
                    if !resp.status().is_success() {
                        return None;
                    }
                    let mut cands = resp.json::<KugouCandidateAnswer>().ok()?.candidates;
                    cands.sort_by_key(|c| u8::from(c.krctype != 2));
                    cands.truncate(KUGOU_SHEETS);

                    let mut out = Vec::new();
                    for cand in cands {
                        let Ok(dl) = client
                            .get(KUGOU_DOWNLOAD)
                            .query(&[
                                ("ver", "1"),
                                ("client", "pc"),
                                ("id", cand.id.as_str()),
                                ("accesskey", cand.accesskey.as_str()),
                                ("fmt", "krc"),
                                ("charset", "utf8"),
                            ])
                            .header("User-Agent", USER_AGENT)
                            .send()
                        else {
                            continue;
                        };
                        if !dl.status().is_success() {
                            continue;
                        }
                        let Ok(body) = dl.json::<KugouDownload>() else {
                            continue;
                        };
                        let Some(content) = body.content.filter(|c| !c.is_empty()) else {
                            continue;
                        };
                        let Ok(krc) = decode_krc(&content) else {
                            continue;
                        };
                        if let Some(hit) = parse_kugou_hit(&song, &krc, query.title) {
                            out.push(hit);
                        }
                    }
                    Some(out)
                })
            })
            .collect();
        let mut all = Vec::new();
        for h in handles {
            if let Ok(Some(mut hits)) = h.join() {
                all.append(&mut hits);
            }
        }
        all
    })
}

fn decode_krc(content: &str) -> Result<String, ()> {
    let packed = STANDARD.decode(content).map_err(|_| ())?;
    let body = packed.get(4..).ok_or(())?;
    let unmasked: Vec<u8> = body
        .iter()
        .enumerate()
        .map(|(idx, byte)| byte ^ KUGOU_CIPHER[idx % KUGOU_CIPHER.len()])
        .collect();
    let mut text = String::new();
    flate2::read::ZlibDecoder::new(unmasked.as_slice())
        .read_to_string(&mut text)
        .map_err(|_| ())?;
    Ok(text)
}

fn parse_kugou_hit(song: &KugouSong, krc: &str, query_title: &str) -> Option<Hit> {
    let mut lines = parse_krc(krc);
    let artists: Vec<String> = song
        .singer
        .split(['、', ',', '&'])
        .map(str::trim)
        .filter(|a| !a.is_empty())
        .map(str::to_owned)
        .collect();
    if !headed(&mut lines, query_title, &artists) {
        return None;
    }
    let quiet = is_instrumental(&lines);
    normalize(&mut lines);
    if lines.is_empty() && !quiet {
        return None;
    }
    Some(Hit {
        source: "Kugou",
        trust: 0,
        lines: if quiet { Vec::new() } else { lines },
        is_synced: !quiet,
        instrumental: quiet,
        title: song.name.clone(),
        artist: song.singer.clone(),
        album: (!song.album.is_empty()).then(|| song.album.clone()),
        duration_secs: (song.duration > 0).then_some(song.duration),
        credit_name: None,
        credit_url: None,
    })
}

fn parse_krc(krc: &str) -> Vec<LyricsLine> {
    krc.lines().filter_map(read_krc_line).collect()
}

fn read_krc_line(line: &str) -> Option<LyricsLine> {
    let (header, rest) = line.strip_prefix('[')?.split_once(']')?;
    let (start_ms, span_ms) = pair_of(header)?;
    let mut words = Vec::new();
    let mut text = String::new();
    let mut rest = rest;
    while let Some(open) = rest.find('<') {
        let tail = &rest[open + 1..];
        let Some(shut) = tail.find('>') else {
            break;
        };
        if !text.is_empty() || open > 0 {
            text.push_str(&rest[..open]);
        }
        let stamp = krc_stamp(&tail[..shut]);
        rest = &tail[shut + 1..];
        let spoken = rest.find('<').map(|next| &rest[..next]).unwrap_or(rest);
        if let Some((at, len)) = stamp {
            words.push(LyricsWord {
                start_ms: start_ms + at,
                end_ms: start_ms + at + len,
                text: spoken.to_owned(),
            });
        }
        text.push_str(spoken);
        rest = &rest[spoken.len()..];
    }
    text.push_str(rest);
    let text = text.trim().to_owned();
    if text.is_empty() {
        return None;
    }
    Some(LyricsLine {
        time_ms: start_ms,
        end_ms: Some(start_ms + span_ms),
        text,
        romanized: None,
        writing_system: None,
        words,
        voice_counter: false,
        secondary_lines: Vec::new(),
    })
}

fn krc_stamp(stamp: &str) -> Option<(u64, u64)> {
    let mut parts = stamp.split(',');
    let at: u64 = parts.next()?.trim().parse().ok()?;
    let len: u64 = parts.next()?.trim().parse().ok()?;
    Some((at, len))
}

#[derive(Deserialize)]
struct NetEaseSearchAnswer {
    result: Option<NetEaseSearchResult>,
}

#[derive(Deserialize)]
struct NetEaseSearchResult {
    #[serde(default)]
    songs: Vec<NetEaseSong>,
}

#[derive(Deserialize)]
struct NetEaseSong {
    id: u64,
    name: String,
    #[serde(default)]
    duration: u64,
    #[serde(default)]
    artists: Vec<NetEaseNamed>,
    album: Option<NetEaseNamed>,
}

#[derive(Deserialize)]
struct NetEaseNamed {
    name: Option<String>,
}

#[derive(Deserialize)]
struct NetEaseSheet {
    lrc: Option<NetEaseVerse>,
    yrc: Option<NetEaseVerse>,
    #[serde(default, rename = "pureMusic")]
    pure_music: bool,
}

#[derive(Deserialize)]
struct NetEaseVerse {
    lyric: Option<String>,
}

fn fetch_netease(query: &Query<'_>) -> Vec<Hit> {
    let Some(client) = http_client() else {
        return Vec::new();
    };
    let wanted = if query.artist.is_empty() {
        query.title.to_owned()
    } else {
        format!("{} {}", query.title, query.artist)
    };
    let Ok(resp) = client
        .get(NETEASE_SEARCH)
        .query(&[("s", wanted.as_str()), ("type", "1"), ("limit", "5")])
        .header("User-Agent", USER_AGENT)
        .header("Referer", "https://music.163.com")
        .send()
    else {
        return Vec::new();
    };
    if !resp.status().is_success() {
        return Vec::new();
    }
    let Ok(answer) = resp.json::<NetEaseSearchAnswer>() else {
        return Vec::new();
    };
    let mut songs = answer.result.map(|r| r.songs).unwrap_or_default();
    songs.sort_by_key(|s| (s.duration / 1000).abs_diff(query.duration_secs));
    songs.truncate(NETEASE_CANDIDATES);

    std::thread::scope(|s| {
        #[allow(clippy::needless_collect)]
        let handles: Vec<_> = songs
            .into_iter()
            .filter(|song| {
                let artist = song
                    .artists
                    .iter()
                    .filter_map(|a| a.name.as_deref())
                    .collect::<Vec<_>>()
                    .join(", ");
                matched_meta(
                    query,
                    &song.name,
                    &artist,
                    (song.duration > 0).then_some(song.duration / 1000),
                )
            })
            .map(|song| {
                s.spawn(move || {
                    let id_str = song.id.to_string();
                    let resp = client
                        .get(NETEASE_LYRIC)
                        .query(&[("id", id_str.as_str()), ("cp", "false")])
                        .query(&[
                            ("lv", "0"),
                            ("tv", "0"),
                            ("rv", "0"),
                            ("kv", "0"),
                            ("yv", "0"),
                            ("ytv", "0"),
                            ("yrv", "0"),
                        ])
                        .header("User-Agent", USER_AGENT)
                        .header("Referer", "https://music.163.com")
                        .send()
                        .ok()?;
                    if !resp.status().is_success() {
                        return None;
                    }
                    let sheet = resp.json::<NetEaseSheet>().ok()?;
                    parse_netease_hit(&song, &sheet)
                })
            })
            .collect();
        handles
            .into_iter()
            .filter_map(|h| h.join().ok().flatten())
            .collect()
    })
}

fn parse_netease_hit(song: &NetEaseSong, sheet: &NetEaseSheet) -> Option<Hit> {
    let lyric_text = |verse: &Option<NetEaseVerse>| {
        verse
            .as_ref()
            .and_then(|v| v.lyric.clone())
            .filter(|t| !t.trim().is_empty())
    };
    let parsed_lines = lyric_text(&sheet.yrc)
        .map(|yrc| parse_yrc(&yrc))
        .filter(|lines| !lines.is_empty())
        .or_else(|| {
            lyric_text(&sheet.lrc)
                .map(|lrc| parse_lrc(&lrc))
                .filter(|lines| !lines.is_empty())
        });
    let mut quiet = sheet.pure_music;
    let (lines, is_synced) = match (parsed_lines, quiet) {
        (_, true) => (Vec::new(), false),
        (Some(mut lines), false) => {
            let artists: Vec<String> = song.artists.iter().filter_map(|a| a.name.clone()).collect();
            if !headed(&mut lines, &song.name, &artists) {
                return None;
            }
            if is_instrumental(&lines) {
                quiet = true;
                (Vec::new(), false)
            } else if lines.is_empty() {
                return None;
            } else {
                (lines, true)
            }
        }
        (None, false) => return None,
    };

    Some(Hit {
        source: "NetEase",
        trust: 0,
        lines,
        is_synced,
        instrumental: quiet,
        title: song.name.clone(),
        artist: song
            .artists
            .iter()
            .filter_map(|a| a.name.clone())
            .collect::<Vec<_>>()
            .join(", "),
        album: song.album.as_ref().and_then(|a| a.name.clone()),
        duration_secs: (song.duration > 0).then(|| (song.duration + 500) / 1000),
        credit_name: None,
        credit_url: None,
    })
}

fn parse_yrc(yrc: &str) -> Vec<LyricsLine> {
    let mut lines: Vec<LyricsLine> = yrc.lines().filter_map(read_yrc_line).collect();
    normalize(&mut lines);
    lines
}

fn read_yrc_line(line: &str) -> Option<LyricsLine> {
    let (header, rest) = line.strip_prefix('[')?.split_once(']')?;
    let (start_ms, span_ms) = pair_of(header)?;
    let mut words = Vec::new();
    let mut text = String::new();
    let mut rest = rest;
    while let Some(open) = rest.find('(') {
        let tail = &rest[open + 1..];
        let Some(shut) = tail.find(')') else {
            break;
        };
        match yrc_stamp(&tail[..shut]) {
            Some((at, len)) => {
                grow_yrc(&mut words, &mut text, &rest[..open]);
                rest = &tail[shut + 1..];
                let spoken = rest.find('(').map(|n| &rest[..n]).unwrap_or(rest);
                words.push(LyricsWord {
                    start_ms: at,
                    end_ms: at + len,
                    text: spoken.to_owned(),
                });
                text.push_str(spoken);
                rest = &rest[spoken.len()..];
            }
            None => {
                grow_yrc(&mut words, &mut text, &rest[..open + shut + 2]);
                rest = &tail[shut + 1..];
            }
        }
    }
    grow_yrc(&mut words, &mut text, rest);
    let text = text.trim().to_owned();
    if text.is_empty() {
        return None;
    }
    Some(LyricsLine {
        time_ms: start_ms,
        end_ms: Some(start_ms + span_ms),
        text,
        romanized: None,
        writing_system: None,
        words,
        voice_counter: false,
        secondary_lines: Vec::new(),
    })
}

fn grow_yrc(words: &mut [LyricsWord], text: &mut String, tail: &str) {
    if tail.is_empty() {
        return;
    }
    text.push_str(tail);
    if let Some(last) = words.last_mut() {
        last.text.push_str(tail);
    }
}

fn pair_of(header: &str) -> Option<(u64, u64)> {
    let (start, span) = header.split_once(',')?;
    Some((start.trim().parse().ok()?, span.trim().parse().ok()?))
}

fn yrc_stamp(stamp: &str) -> Option<(u64, u64)> {
    let mut parts = stamp.split(',');
    let start: u64 = parts.next()?.trim().parse().ok()?;
    let span: u64 = parts.next()?.trim().parse().ok()?;
    parts.next()?;
    Some((start, span))
}

fn parse_ttml(xml: &str) -> Option<(Vec<LyricsLine>, bool, bool)> {
    const META: &str = "http://www.w3.org/ns/ttml#metadata";
    const XML: &str = "http://www.w3.org/XML/1998/namespace";
    const BACKGROUND: &str = "x-bg";
    const ASIDES: [&str; 2] = ["x-translation", "x-roman"];

    fn named(node: Node<'_, '_>, name: &str) -> bool {
        node.is_element() && node.tag_name().name() == name
    }

    fn role<'a>(node: Node<'a, 'a>) -> Option<&'a str> {
        node.attribute((META, "role"))
    }

    fn ttml_stamp(node: Node<'_, '_>, name: &str) -> Option<u64> {
        let stamp = node.attribute(name)?.trim().trim_end_matches('s');
        let mut secs = 0f64;
        for part in stamp.split(':') {
            secs = secs * 60.0 + part.parse::<f64>().ok()?;
        }
        if !secs.is_finite() {
            return None;
        }
        Some((secs.max(0.0) * 1000.0).round() as u64)
    }

    fn joined_words(words: &mut [LyricsWord]) -> String {
        if let Some(first) = words.first_mut() {
            first.text = first.text.trim_start().to_owned();
        }
        if let Some(last) = words.last_mut() {
            let kept = last.text.trim_end().len();
            last.text.truncate(kept);
        }
        words.iter().map(|w| w.text.as_str()).collect()
    }

    fn parse_word(span: Node<'_, '_>) -> Option<LyricsWord> {
        let start_ms = ttml_stamp(span, "begin")?;
        let end_ms = ttml_stamp(span, "end").unwrap_or(start_ms).max(start_ms);
        let text: String = span
            .children()
            .filter(Node::is_text)
            .filter_map(|n| n.text())
            .collect();
        Some(LyricsWord {
            start_ms,
            end_ms,
            text,
        })
    }

    fn parse_lane(span: Node<'_, '_>) -> Option<LyricsLane> {
        let (mut words, _) = parse_sung(span);
        let text = joined_words(&mut words);
        if text.is_empty() {
            return None;
        }
        let time_ms = ttml_stamp(span, "begin").or_else(|| words.first().map(|w| w.start_ms))?;
        let end_ms = ttml_stamp(span, "end").or_else(|| words.last().map(|w| w.end_ms));
        Some(LyricsLane {
            time_ms,
            end_ms,
            text,
            romanized: None,
            writing_system: None,
            words,
        })
    }

    fn parse_sung(parent: Node<'_, '_>) -> (Vec<LyricsWord>, Vec<LyricsLane>) {
        let mut words: Vec<LyricsWord> = Vec::new();
        let mut lanes = Vec::new();
        for child in parent.children() {
            if child.is_text() {
                if let Some(word) = words.last_mut() {
                    word.text.push_str(child.text().unwrap_or_default());
                }
                continue;
            }
            if !child.is_element() {
                continue;
            }
            match role(child) {
                Some(BACKGROUND) => lanes.extend(parse_lane(child)),
                Some(r) if ASIDES.contains(&r) => {}
                _ if child.has_attribute("begin") => {
                    let Some(word) = parse_word(child) else {
                        continue;
                    };
                    match (word.text.trim().is_empty(), words.last_mut()) {
                        (false, _) => words.push(word),
                        (true, Some(previous)) => previous.text.push_str(&word.text),
                        (true, None) => {}
                    }
                }
                _ => {
                    let (inner, mut nested) = parse_sung(child);
                    words.extend(inner);
                    lanes.append(&mut nested);
                }
            }
        }
        (words, lanes)
    }

    fn aside(node: Node<'_, '_>) -> bool {
        node.ancestors()
            .filter_map(role)
            .any(|r| r == BACKGROUND || ASIDES.contains(&r))
    }

    fn parse_spoken(paragraph: Node<'_, '_>) -> String {
        paragraph
            .descendants()
            .filter(Node::is_text)
            .filter(|n| !aside(*n))
            .filter_map(|n| n.text())
            .collect::<String>()
            .split_whitespace()
            .collect::<Vec<_>>()
            .join(" ")
    }

    let document = Document::parse(xml).ok()?;
    let mut singers = std::collections::HashMap::new();
    for node in document.descendants().filter(|n| named(*n, "agent")) {
        if let Some(id) = node.attribute((XML, "id")) {
            singers.insert(id, node.attribute("type") == Some("person"));
        }
    }
    let lead = document
        .descendants()
        .filter(|n| named(*n, "p"))
        .filter_map(|p| p.attribute((META, "agent")))
        .find(|a| singers.get(*a).copied().unwrap_or(false));

    let mut lines: Vec<LyricsLine> = document
        .descendants()
        .filter(|n| named(*n, "p"))
        .filter_map(|p| {
            let (mut words, secondary_lines) = parse_sung(p);
            let text = if words.is_empty() {
                parse_spoken(p)
            } else {
                joined_words(&mut words)
            };
            if text.is_empty() && secondary_lines.is_empty() {
                return None;
            }
            let time_ms = ttml_stamp(p, "begin")
                .or_else(|| words.first().map(|w| w.start_ms))
                .or_else(|| secondary_lines.first().map(|l| l.time_ms))
                .unwrap_or(0);
            let end_ms = ttml_stamp(p, "end")
                .or_else(|| words.last().map(|w| w.end_ms))
                .map(|e| e.max(time_ms));
            let agent = p.attribute((META, "agent"));
            let voice_counter =
                agent.is_some_and(|a| singers.get(a).copied().unwrap_or(false) && Some(a) != lead);
            Some(LyricsLine {
                time_ms,
                end_ms,
                text,
                romanized: None,
                writing_system: None,
                words,
                voice_counter,
                secondary_lines,
            })
        })
        .collect();

    if lines.is_empty() {
        return None;
    }

    let timed = lines
        .iter()
        .any(|l| l.end_ms.is_some() || !l.words.is_empty());
    if timed {
        let quiet = is_instrumental(&lines);
        normalize(&mut lines);
        if lines.is_empty() && !quiet {
            return None;
        }
        Some((if quiet { Vec::new() } else { lines }, !quiet, quiet))
    } else {
        let joined = lines
            .iter()
            .map(|l| l.text.as_str())
            .collect::<Vec<_>>()
            .join("\n");
        if only_instrumental(&joined) {
            return Some((Vec::new(), false, true));
        }
        let plain = parse_plain(&joined);
        if plain.is_empty() {
            return None;
        }
        Some((plain, false, false))
    }
}

fn rank_hits(
    query: &Query<'_>,
    hits: Vec<Hit>,
    priority: &[String],
    worded_first: bool,
) -> Vec<Hit> {
    let position = |source: &str| {
        priority
            .iter()
            .position(|name| name == source)
            .unwrap_or(priority.len())
    };
    let mut scored: Vec<(u8, usize, i64, Hit)> = hits
        .into_iter()
        .filter(|hit| eligible(query, hit))
        .map(|hit| {
            (
                grade(query, &hit, worded_first),
                position(hit.source),
                score_hit(query, &hit),
                hit,
            )
        })
        .collect();
    scored.sort_by(|(lg, lp, ls, l), (rg, rp, rs, r)| {
        rg.cmp(lg)
            .then_with(|| lp.cmp(rp))
            .then_with(|| rs.cmp(ls))
            .then_with(|| l.source.cmp(r.source))
            .then_with(|| l.title.cmp(&r.title))
    });

    let mut seen = HashSet::new();
    scored
        .into_iter()
        .map(|(_, _, _, hit)| hit)
        .filter(|hit| seen.insert(fingerprint(hit)))
        .collect()
}

fn online_hits_instrumental(query: &Query<'_>, hits: &[Hit], priority: &[String]) -> bool {
    let position = |source: &str| {
        priority
            .iter()
            .position(|p| p == source)
            .unwrap_or(priority.len())
    };
    let Some(inst_pos) = hits
        .iter()
        .filter(|h| matched(query, h) && h.instrumental)
        .map(|h| position(h.source))
        .min()
    else {
        return false;
    };
    let best_lyric = hits
        .iter()
        .filter(|h| matched(query, h) && !h.is_empty())
        .map(|h| position(h.source))
        .min();
    best_lyric.is_none_or(|lyric_pos| inst_pos < lyric_pos)
}

fn eligible(query: &Query<'_>, hit: &Hit) -> bool {
    matched(query, hit) && !hit.is_empty() && !low_quality(&hit.lines, hit.is_synced)
}

fn matched_meta(query: &Query<'_>, title: &str, artist: &str, duration_secs: Option<u64>) -> bool {
    if !alike(title, query.title)
        || (!query.artist.is_empty() && !artists_alike(artist, query.artist))
    {
        return false;
    }
    duration_secs
        .is_none_or(|d| query.duration_secs == 0 || d.abs_diff(query.duration_secs) <= WAY_OFF)
}

fn matched(query: &Query<'_>, hit: &Hit) -> bool {
    matched_meta(query, &hit.title, &hit.artist, hit.duration_secs)
}

fn score_hit(query: &Query<'_>, hit: &Hit) -> i64 {
    let mut score = i64::from(hit.trust);
    if let Some(d) = hit.duration_secs
        && query.duration_secs > 0
    {
        let drift = d.abs_diff(query.duration_secs);
        if drift <= CLOSE_ENOUGH {
            score += i64::from(100 - (drift as u32) * 10);
        } else if drift > WAY_OFF {
            score -= i64::from(SCORE_DRIFTED);
        }
    }
    if alike(&hit.title, query.title) {
        score += i64::from(SCORE_TITLE);
    }
    if !query.artist.is_empty() && artists_alike(&hit.artist, query.artist) {
        score += i64::from(SCORE_ARTIST);
    }
    if let (Some(wanted), Some(found)) = (query.album, hit.album.as_deref())
        && alike(found, wanted)
    {
        score += i64::from(SCORE_ALBUM);
    }
    if hit.is_synced {
        score += i64::from(SCORE_SYNCED);
    }
    if hit.is_worded() {
        score += i64::from(SCORE_WORDED);
    }
    if truncated(hit, query.duration_secs) {
        score -= i64::from(SCORE_TRUNCATED);
    }
    score
}

fn best_kind(query: &Query<'_>, hit: &Hit, worded_first: bool) -> bool {
    let target = if worded_first {
        WORDED_GRADE
    } else {
        SYNCED_GRADE
    };
    grade(query, hit, worded_first) == target
}

fn grade(query: &Query<'_>, hit: &Hit, worded_first: bool) -> u8 {
    if truncated(hit, query.duration_secs) {
        return 0;
    }
    match (hit.is_synced, worded_first && hit.is_worded()) {
        (_, true) => WORDED_GRADE,
        (true, false) => SYNCED_GRADE,
        (false, false) => 1,
    }
}

fn truncated(hit: &Hit, duration_secs: u64) -> bool {
    if duration_secs == 0 {
        return false;
    }
    let Some(span) = hit.span_secs() else {
        return false;
    };
    span < duration_secs as f64 * 0.6
}

fn low_quality(lines: &[LyricsLine], is_synced: bool) -> bool {
    if !is_synced {
        return false;
    }
    let texts = lines.iter().flat_map(|line| {
        std::iter::once(line.text.as_str())
            .chain(line.secondary_lines.iter().map(|s| s.text.as_str()))
    });
    let (total, noisy) = texts.fold((0usize, 0usize), |(t, n), text| {
        (t + 1, n + usize::from(stretched_shout(text)))
    });
    noisy >= 3 && noisy.saturating_mul(6) >= total
}

fn stretched_shout(text: &str) -> bool {
    let mut upper = false;
    let mut lower = false;
    let mut prev = None;
    let mut run = 0usize;
    let mut longest = 0usize;
    for ch in text.chars().filter(|c| c.is_alphabetic()) {
        upper |= ch.is_uppercase();
        lower |= ch.is_lowercase();
        let folded = ch.to_lowercase().next().unwrap_or(ch);
        if prev == Some(folded) {
            run += 1;
        } else {
            prev = Some(folded);
            run = 1;
        }
        longest = longest.max(run);
    }
    upper && !lower && longest >= 3
}

fn fingerprint(hit: &Hit) -> String {
    let mut print = String::with_capacity(256);
    if hit.is_synced {
        print.push_str(if hit.is_worded() {
            "synced:true:"
        } else {
            "synced:false:"
        });
    } else {
        print.push_str("plain:");
    }
    for line in &hit.lines {
        for ch in line
            .text
            .chars()
            .chain(line.secondary_lines.iter().flat_map(|s| s.text.chars()))
            .filter(|c| c.is_alphanumeric())
            .flat_map(char::to_lowercase)
        {
            print.push(ch);
        }
    }
    print
}

fn alike(left: &str, right: &str) -> bool {
    let (left, right) = (undecorated(left), undecorated(right));
    if left.is_empty() || right.is_empty() {
        return false;
    }
    if left == right {
        return true;
    }
    let (short, long) = if left.len() <= right.len() {
        (&left, &right)
    } else {
        (&right, &left)
    };
    long.contains(short.as_str()) && short.len() * 2 >= long.len()
}

fn artist_names(s: &str) -> impl Iterator<Item = &str> {
    s.split([',', '&', ';'])
        .map(str::trim)
        .filter(|a| !a.is_empty())
}

fn artists_alike(left: &str, right: &str) -> bool {
    alike(left, right) || artist_names(left).any(|l| artist_names(right).any(|r| alike(l, r)))
}

fn undecorated(text: &str) -> String {
    let text = text.split(" - ").next().unwrap_or(text);
    let mut depth = 0usize;
    let nested: Vec<(usize, char)> = text
        .chars()
        .filter_map(|letter| match letter {
            '(' | '[' => {
                depth += 1;
                None
            }
            ')' | ']' => {
                depth = depth.saturating_sub(1);
                None
            }
            _ => Some((depth, letter)),
        })
        .collect();
    let shallowest = nested
        .iter()
        .filter(|(_, letter)| !letter.is_whitespace() && !VARIATION_SELECTORS.contains(letter))
        .map(|&(depth, _)| depth)
        .min()
        .unwrap_or(0);
    let bare: Vec<char> = nested
        .into_iter()
        .filter(|&(depth, _)| depth == shallowest)
        .map(|(_, letter)| letter)
        .collect();
    let letters: String = bare
        .iter()
        .filter(|c| c.is_alphanumeric())
        .flat_map(|c| c.to_lowercase())
        .collect();
    if !letters.is_empty() {
        return letters;
    }
    bare.into_iter()
        .filter(|s| !s.is_whitespace() && !VARIATION_SELECTORS.contains(s))
        .collect()
}

const SHEET_LABELS: &[&str] = &[
    "artist:",
    "title:",
    "album:",
    "song:",
    "by:",
    "lyrics:",
    "written by",
    "composed by",
    "arranged by",
    "produced by",
    "lyrics by",
    "music by",
    "mixed by",
    "mastered by",
    "recorded by",
    "engineered by",
    "vocals by",
    "composer",
    "lyricist",
    "arranger",
    "producer",
    "作词",
    "作曲",
    "编曲",
    "作詞",
    "編曲",
    "制作",
    "監製",
    "监制",
    "混音",
    "母带",
    "和声",
];
const SHEET_QUIET: &[&str] = &[
    "instrumental",
    "this song is instrumental",
    "纯音乐",
    "此歌曲为没有填词的纯音乐",
];
const SHEET_TAGS: &[&str] = &[
    "version",
    "edition",
    "edit",
    "edited",
    "explicit",
    "clean",
    "radio",
    "remaster",
    "remastered",
    "remix",
    "mix",
    "demo",
    "live",
    "acoustic",
    "deluxe",
    "bonus",
    "single",
    "album",
    "original",
    "mono",
    "stereo",
    "karaoke",
    "cover",
];
const SHEET_STRONG: &[&str] = &[
    "version",
    "edition",
    "edit",
    "edited",
    "explicit",
    "remaster",
    "remastered",
    "remix",
    "demo",
    "deluxe",
    "bonus",
    "mono",
    "stereo",
    "karaoke",
];
const SHEET_RIGHTS: &[&str] = &[
    "all rights reserved",
    "used by permission",
    "administered by",
    "published by",
    "publishing",
    "copyright",
    "\u{a9}",
    "\u{2117}",
];

fn is_quiet_line(text: &str) -> bool {
    let text = text.trim().to_lowercase();
    text.is_empty() || SHEET_QUIET.iter().any(|mark| text.contains(mark))
}

fn is_instrumental(lines: &[LyricsLine]) -> bool {
    !lines.is_empty() && lines.iter().all(|line| is_quiet_line(&line.text))
}

fn headed(lines: &mut Vec<LyricsLine>, title: &str, artists: &[String]) -> bool {
    for _ in 0..16 {
        let Some(first) = lines.first().map(|l| l.text.clone()) else {
            return true;
        };
        if labelled(&first) || tagged(&first) || credited(&first) {
            lines.remove(0);
            continue;
        }
        if !named(&first, title, artists) {
            let heads = lines.get(1).is_some_and(|next| {
                let t = &next.text;
                labelled(t) || tagged(t) || credited(t) || named(t, title, artists)
            });
            if only_titled(&first, title) && heads {
                lines.remove(0);
                continue;
            }
            return true;
        }
        let claimed = first
            .split(['-', '–', '—'])
            .map(str::trim)
            .filter(|part| !part.is_empty() && !artists.iter().any(|a| loosely(part, a)))
            .max_by_key(|part| part.len());
        if let Some(claimed) = claimed
            && !related(claimed, title)
        {
            return false;
        }
        lines.remove(0);
    }
    true
}

fn named(line: &str, title: &str, artists: &[String]) -> bool {
    artists
        .iter()
        .any(|a| loosely(line, a) && (a.chars().count() > 3 || loosely(line, title)))
}

fn only_titled(text: &str, title: &str) -> bool {
    let title = undecorated(title);
    !title.is_empty() && undecorated(text) == title
}

fn credited(text: &str) -> bool {
    let lowered = text.to_lowercase();
    let attributed = {
        let bytes = lowered.as_bytes();
        lowered
            .match_indices("by")
            .filter(|(at, _)| *at == 0 || !bytes[at - 1].is_ascii_alphanumeric())
            .any(|(at, word)| {
                lowered[at + word.len()..]
                    .trim_start_matches(' ')
                    .starts_with([':', '\u{ff1a}'])
            })
    };
    let latin_labelled = text
        .split('\u{ff1a}')
        .next()
        .filter(|label| *label != text)
        .is_some_and(|label| {
            label.chars().count() <= 48
                && label.chars().any(char::is_alphanumeric)
                && !label.chars().any(|c| {
                    matches!(
                        c,
                        '\u{3040}'..='\u{30ff}'
                            | '\u{3400}'..='\u{4dbf}'
                            | '\u{4e00}'..='\u{9fff}'
                            | '\u{ac00}'..='\u{d7af}'
                    )
                })
        });
    SHEET_RIGHTS.iter().any(|m| lowered.contains(m)) || attributed || latin_labelled
}

fn tagged(text: &str) -> bool {
    let words: Vec<String> = text
        .split(|c: char| !c.is_alphanumeric())
        .filter(|w| !w.is_empty())
        .map(str::to_lowercase)
        .collect();
    !words.is_empty()
        && words.len() <= 4
        && words.iter().all(|w| SHEET_TAGS.contains(&w.as_str()))
        && words.iter().any(|w| SHEET_STRONG.contains(&w.as_str()))
}

fn related(claimed: &str, name: &str) -> bool {
    let words = |text: &str| {
        text.split(|c: char| !c.is_alphanumeric())
            .map(str::to_lowercase)
            .filter(|w| w.chars().count() >= 4)
            .collect::<Vec<_>>()
    };
    let (left, right) = (words(claimed), words(name));
    if left.is_empty() || right.is_empty() {
        return true;
    }
    left.iter().any(|l| {
        right
            .iter()
            .any(|r| l.starts_with(r.as_str()) || r.starts_with(l.as_str()))
    })
}

fn labelled(text: &str) -> bool {
    let t = text.trim().to_ascii_lowercase();
    SHEET_LABELS.iter().any(|l| t.starts_with(l))
}

fn loosely(haystack: &str, needle: &str) -> bool {
    let plain = |text: &str| {
        text.chars()
            .filter(|c| c.is_alphanumeric())
            .flat_map(char::to_lowercase)
            .collect::<String>()
    };
    let n = plain(needle);
    !n.is_empty() && plain(haystack).contains(&n)
}

const SECTIONS: &[&str] = &[
    "intro",
    "verse",
    "pre-chorus",
    "chorus",
    "refrain",
    "hook",
    "bridge",
    "breakdown",
    "solo",
    "instrumental",
    "outro",
];

const HOMOGLYPHS: &[(char, char)] = &[
    ('а', 'a'),
    ('в', 'b'),
    ('е', 'e'),
    ('к', 'k'),
    ('м', 'm'),
    ('н', 'h'),
    ('о', 'o'),
    ('р', 'p'),
    ('с', 'c'),
    ('т', 't'),
    ('у', 'y'),
    ('х', 'x'),
    ('і', 'i'),
    ('ј', 'j'),
    ('ѕ', 's'),
    ('ԁ', 'd'),
    ('А', 'A'),
    ('В', 'B'),
    ('Е', 'E'),
    ('К', 'K'),
    ('М', 'M'),
    ('Н', 'H'),
    ('О', 'O'),
    ('Р', 'P'),
    ('С', 'C'),
    ('Т', 'T'),
    ('У', 'Y'),
    ('Х', 'X'),
    ('І', 'I'),
    ('Ј', 'J'),
    ('Ѕ', 'S'),
    ('Α', 'A'),
    ('Β', 'B'),
    ('Ε', 'E'),
    ('Ζ', 'Z'),
    ('Η', 'H'),
    ('Ι', 'I'),
    ('Κ', 'K'),
    ('Μ', 'M'),
    ('Ν', 'N'),
    ('Ο', 'O'),
    ('Ρ', 'P'),
    ('Τ', 'T'),
    ('Υ', 'Y'),
    ('Χ', 'X'),
    ('ο', 'o'),
    ('ρ', 'p'),
    ('τ', 't'),
    ('ι', 'i'),
];

const WIDE_MARKS: &[(char, char)] = &[
    ('\u{ff07}', '\''),
    ('\u{02bc}', '\''),
    ('\u{2032}', '\''),
    ('\u{00b4}', '\''),
    ('`', '\''),
];

pub fn parse_lrc(lrc: &str) -> Vec<LyricsLine> {
    let mut offset_ms = 0i64;
    let mut lines: Vec<LyricsLine> = Vec::new();
    for raw in lrc.lines() {
        let trimmed = raw.trim();
        if trimmed.is_empty() {
            continue;
        }
        if let Some(ms) = parse_offset_tag(trimmed) {
            offset_ms += ms;
            continue;
        }
        if is_header_tag(trimmed) {
            continue;
        }
        if let Some(lane) = parse_bg_line(trimmed) {
            if let Some(prev) = lines.last_mut() {
                prev.secondary_lines.push(lane);
            }
            continue;
        }
        lines.extend(read_lrc_line(trimmed));
    }
    if offset_ms != 0 {
        apply_shift(&mut lines, -offset_ms);
    }
    normalize(&mut lines);
    lines
}

fn parse_plain(plain: &str) -> Vec<LyricsLine> {
    let lines: Vec<LyricsLine> = plain
        .lines()
        .map(str::trim)
        .filter(|line| !line.is_empty() && !is_header_tag(line))
        .map(|line| LyricsLine {
            time_ms: 0,
            end_ms: None,
            text: line.to_owned(),
            romanized: None,
            writing_system: None,
            words: Vec::new(),
            voice_counter: false,
            secondary_lines: Vec::new(),
        })
        .collect();
    if is_instrumental(&lines) {
        return Vec::new();
    }
    lines
}

fn only_instrumental(text: &str) -> bool {
    let mut non_empty = false;
    for line in text.lines() {
        let trimmed = line.trim();
        if trimmed.is_empty() || is_header_tag(trimmed) {
            continue;
        }
        non_empty = true;
        if !is_quiet_line(trimmed.trim_matches(['[', ']', '(', ')'])) {
            return false;
        }
    }
    non_empty
}

fn apply_shift(lines: &mut [LyricsLine], delta_ms: i64) {
    let shift = |t: u64| {
        if delta_ms >= 0 {
            t.saturating_add(delta_ms as u64)
        } else {
            t.saturating_sub(delta_ms.unsigned_abs())
        }
    };
    for line in lines {
        line.time_ms = shift(line.time_ms);
        line.end_ms = line.end_ms.map(shift);
        for word in &mut line.words {
            word.start_ms = shift(word.start_ms);
            word.end_ms = shift(word.end_ms);
        }
        for lane in &mut line.secondary_lines {
            lane.time_ms = shift(lane.time_ms);
            lane.end_ms = lane.end_ms.map(shift);
            for word in &mut lane.words {
                word.start_ms = shift(word.start_ms);
                word.end_ms = shift(word.end_ms);
            }
        }
    }
}

fn normalize(lines: &mut Vec<LyricsLine>) {
    lines.sort_by_key(|l| l.time_ms);
    close_lines(lines);
    lines.retain(|l| !structural(&l.text) || !l.secondary_lines.is_empty());
    if lines.iter().any(|l| !l.words.is_empty()) {
        for line in lines.iter_mut() {
            separate_background(line);
        }
    }

    let mut normalized: Vec<LyricsLine> = Vec::with_capacity(lines.len());
    let mut leading = Vec::new();
    for mut line in lines.drain(..) {
        if line.text.trim().is_empty() {
            if line.secondary_lines.is_empty() {
                continue;
            }
            match normalized.last_mut() {
                Some(prev) => prev.secondary_lines.append(&mut line.secondary_lines),
                None => leading.append(&mut line.secondary_lines),
            }
            continue;
        }
        if !leading.is_empty() {
            line.secondary_lines.append(&mut leading);
        }
        normalized.push(line);
    }

    demark(&mut normalized);
    collapse(&mut normalized);
    unspoof(&mut normalized);
    unwiden(&mut normalized);
    bracket(&mut normalized);
    recapitalize(&mut normalized);
    *lines = normalized;
}

fn close_lines(lines: &mut [LyricsLine]) {
    for i in 0..lines.len().saturating_sub(1) {
        let next = lines[i + 1].time_ms;
        if lines[i].end_ms.is_none() {
            lines[i].end_ms = Some(next);
        }
    }
    for line in lines.iter_mut() {
        let Some(end) = line.end_ms else { continue };
        if let Some(last) = line.words.last_mut()
            && last.end_ms <= last.start_ms
        {
            last.end_ms = end.max(last.start_ms);
        }
    }
}

fn structural(text: &str) -> bool {
    let text = text.trim();
    if text.is_empty() || !text.chars().any(char::is_alphanumeric) {
        return true;
    }
    let wrapped = (text.starts_with('[') && text.ends_with(']'))
        || (text.starts_with('-') && text.ends_with('-'));
    let label =
        text.trim_matches(|c: char| c.is_whitespace() || matches!(c, '[' | ']' | '-' | '—'));
    wrapped && SECTIONS.iter().any(|s| label.eq_ignore_ascii_case(s))
}

struct Parenthetical {
    outer: Range<usize>,
    inner: Range<usize>,
}

fn separate_background(line: &mut LyricsLine) {
    let spans = parenthetical_spans(&line.text);
    if spans.is_empty() {
        return;
    }
    let original = line.text.clone();
    let placements = place_words(&original, &line.words);
    let mut lanes = Vec::with_capacity(spans.len());

    for span in &spans {
        let text = original[span.inner.clone()].trim().to_owned();
        if text.is_empty() {
            continue;
        }
        let words: Vec<LyricsWord> = placements
            .as_ref()
            .map(|placed| {
                folded(line.words.iter().zip(placed).filter_map(|(w, p)| {
                    let start = p.start.max(span.inner.start);
                    let end = p.end.min(span.inner.end);
                    let part = (start < end).then(|| original[start..end].to_owned())?;
                    Some(LyricsWord {
                        start_ms: w.start_ms,
                        end_ms: w.end_ms,
                        text: part,
                    })
                }))
            })
            .unwrap_or_default();
        let time_ms = words.first().map(|w| w.start_ms).unwrap_or(line.time_ms);
        let end_ms = words.last().map(|w| w.end_ms).or(line.end_ms);
        lanes.push(LyricsLane {
            time_ms,
            end_ms,
            text,
            romanized: None,
            writing_system: None,
            words,
        });
    }
    if lanes.is_empty() {
        return;
    }
    if let Some(placed) = placements {
        line.words = folded(line.words.drain(..).zip(placed).map(|(mut w, p)| {
            w.text = word_without_spans(&original, &p, &spans);
            w
        }));
    }
    line.text = without_spans(&original, &spans);
    line.secondary_lines.extend(lanes);
}

fn folded(words: impl Iterator<Item = LyricsWord>) -> Vec<LyricsWord> {
    let mut kept: Vec<LyricsWord> = Vec::new();
    for word in words {
        match (word.text.trim().is_empty(), kept.last_mut()) {
            (false, _) => kept.push(word),
            (true, Some(previous)) => previous.text.push_str(&word.text),
            (true, None) => {}
        }
    }
    kept
}

fn parenthetical_spans(text: &str) -> Vec<Parenthetical> {
    let mut spans = Vec::new();
    let mut opened = None;
    let mut depth = 0usize;
    for (i, ch) in text.char_indices() {
        match ch {
            '(' | '（' => {
                if depth == 0 {
                    opened = Some((i, i + ch.len_utf8()));
                }
                depth += 1;
            }
            ')' | '）' if depth > 0 => {
                depth -= 1;
                if depth == 0
                    && let Some((outer, inner)) = opened.take()
                {
                    spans.push(Parenthetical {
                        outer: outer..i + ch.len_utf8(),
                        inner: inner..i,
                    });
                }
            }
            _ => {}
        }
    }
    spans
}

fn place_words(text: &str, words: &[LyricsWord]) -> Option<Vec<Range<usize>>> {
    if words.is_empty() {
        return None;
    }
    let mut placed = Vec::with_capacity(words.len());
    let mut cursor = 0;
    for w in words {
        let rem = text.get(cursor..)?;
        let rel = rem.find(&w.text)?;
        let start = cursor + rel;
        let end = start + w.text.len();
        placed.push(start..end);
        cursor = end;
    }
    Some(placed)
}

fn without_spans(text: &str, spans: &[Parenthetical]) -> String {
    let mut primary = String::new();
    let mut cursor = 0;
    for span in spans {
        primary.push_str(&text[cursor..span.outer.start]);
        cursor = span.outer.end;
    }
    primary.push_str(&text[cursor..]);
    primary.split_whitespace().collect::<Vec<_>>().join(" ")
}

fn word_without_spans(text: &str, placed: &Range<usize>, spans: &[Parenthetical]) -> String {
    let mut primary = String::new();
    let mut cursor = placed.start;
    for span in spans
        .iter()
        .filter(|s| s.outer.start < placed.end && s.outer.end > placed.start)
    {
        let end = span.outer.start.min(placed.end);
        if cursor < end {
            primary.push_str(&text[cursor..end]);
        }
        cursor = cursor.max(span.outer.end.min(placed.end));
    }
    if cursor < placed.end {
        primary.push_str(&text[cursor..placed.end]);
    }
    primary
}

fn bracket(lines: &mut [LyricsLine]) {
    for lane in lines.iter_mut().flat_map(|l| l.secondary_lines.iter_mut()) {
        if lane.text.trim().is_empty() || lane.text.contains(['(', ')']) {
            continue;
        }
        if !lane.words.iter().any(|w| !w.text.trim().is_empty()) {
            lane.text = format!("({})", lane.text.trim());
            continue;
        }
        if let Some(first) = lane.words.iter_mut().find(|w| !w.text.trim().is_empty()) {
            first.text = format!("({}", first.text.trim_start());
        }
        if let Some(last) = lane
            .words
            .iter_mut()
            .rev()
            .find(|w| !w.text.trim().is_empty())
        {
            last.text = format!("{})", last.text.trim_end());
        }
        lane.text = format!("({})", lane.text.trim());
    }
}

fn unwiden(lines: &mut [LyricsLine]) {
    for line in lines {
        narrow_item(&mut line.words, &mut line.text);
        for lane in &mut line.secondary_lines {
            narrow_item(&mut lane.words, &mut lane.text);
        }
    }
}

fn narrow_item(words: &mut [LyricsWord], text: &mut String) {
    let wide = |s: &str| {
        s.chars()
            .any(|c| WIDE_MARKS.iter().any(|(from, _)| *from == c))
    };
    let narrowed = |s: &str| -> String {
        s.chars()
            .map(|c| {
                WIDE_MARKS
                    .iter()
                    .find(|(from, _)| *from == c)
                    .map_or(c, |(_, to)| *to)
            })
            .collect()
    };
    for w in words.iter_mut().filter(|w| wide(&w.text)) {
        w.text = narrowed(&w.text);
    }
    if wide(text) {
        *text = narrowed(text);
    }
}

fn recapitalize(lines: &mut [LyricsLine]) {
    let (upper, lower) = lines
        .iter()
        .filter_map(|l| l.text.chars().find(|c| c.is_alphanumeric()))
        .filter(|c| c.is_alphabetic())
        .fold((0usize, 0usize), |(u, l), ch| {
            if ch.is_uppercase() {
                (u + 1, l)
            } else if ch.is_lowercase() {
                (u, l + 1)
            } else {
                (u, l)
            }
        });
    if !(upper > 0 && upper >= lower) {
        return;
    }
    for line in lines {
        cap_item(&mut line.words, &mut line.text);
        for lane in &mut line.secondary_lines {
            cap_item(&mut lane.words, &mut lane.text);
        }
    }
}

fn cap_item(words: &mut [LyricsWord], text: &mut String) {
    if let Some(w) = words
        .iter_mut()
        .find(|w| w.text.chars().any(char::is_alphanumeric))
        && let Some(up) = uppercased(&w.text)
    {
        w.text = up;
    }
    if let Some(up) = uppercased(text) {
        *text = up;
    }
}

fn uppercased(text: &str) -> Option<String> {
    let (at, ch) = text
        .char_indices()
        .find(|(_, c)| c.is_alphanumeric())
        .filter(|(_, c)| c.is_lowercase())?;
    Some(format!(
        "{}{}{}",
        &text[..at],
        ch.to_uppercase(),
        &text[at + ch.len_utf8()..]
    ))
}

fn demark(lines: &mut [LyricsLine]) {
    for line in lines {
        unmark(&mut line.words, &mut line.text);
        for lane in &mut line.secondary_lines {
            unmark(&mut lane.words, &mut lane.text);
        }
    }
}

fn unmark(words: &mut Vec<LyricsWord>, text: &mut String) {
    let marked = if words.is_empty() {
        text.contains('<')
    } else {
        words.iter().any(|w| w.text.contains('<'))
    };
    if !marked {
        return;
    }
    let whole: String = if words.is_empty() {
        text.clone()
    } else {
        words.iter().map(|w| w.text.as_str()).collect()
    };
    let mut marks = Vec::new();
    let mut opened = None;
    for (i, ch) in whole.char_indices() {
        match ch {
            '<' => opened = Some(i),
            '>' => {
                if let Some(start) = opened.take() {
                    let inner = &whole[start + 1..i];
                    if !inner.is_empty()
                        && inner
                            .trim_start_matches(['+', '-'])
                            .chars()
                            .all(|c| c.is_ascii_digit())
                    {
                        marks.push(start..i + 1);
                    }
                }
            }
            _ => {}
        }
    }
    if marks.is_empty() {
        return;
    }
    let outside = |s: &str, base: usize| -> String {
        s.char_indices()
            .filter(|(i, _)| !marks.iter().any(|m| m.contains(&(base + i))))
            .map(|(_, c)| c)
            .collect()
    };
    if words.is_empty() {
        *text = outside(text, 0);
    } else {
        let mut cursor = 0;
        for w in words.iter_mut() {
            let at = cursor;
            cursor += w.text.len();
            w.text = outside(&w.text, at);
        }
        words.retain(|w| !w.text.is_empty());
        *text = words.iter().map(|w| w.text.as_str()).collect();
    }
}

fn collapse(lines: &mut [LyricsLine]) {
    for line in lines {
        tighten(&mut line.words, &mut line.text);
        for lane in &mut line.secondary_lines {
            tighten(&mut lane.words, &mut lane.text);
        }
    }
}

fn tighten(words: &mut [LyricsWord], text: &mut String) {
    let spaced = words.iter().any(|w| w.text.contains(char::is_whitespace));
    if !words.is_empty() && spaced {
        let mut trailing = true;
        for i in 0..words.len() {
            let mut tidied = if settled(&words[i].text) {
                std::mem::take(&mut words[i].text)
            } else {
                unspace_punctuation(&squeezed(&words[i].text))
            };
            if trailing && tidied.starts_with(' ') {
                tidied.remove(0);
            }
            if closes(&tidied)
                && let Some(prev) = words[..i].iter_mut().rev().find(|w| !w.text.is_empty())
            {
                let kept = prev.text.trim_end().len();
                prev.text.truncate(kept);
            }
            trailing = tidied.ends_with(' ');
            words[i].text = tidied;
        }
        if let Some(last) = words.last_mut()
            && last.text.ends_with(' ')
        {
            last.text.pop();
        }
        *text = words.iter().map(|w| w.text.as_str()).collect();
    } else if !(settled(text) && text.trim().len() == text.len()) {
        *text = unspace_punctuation(&squeezed(text)).trim().to_owned();
    }
}

fn settled(text: &str) -> bool {
    let mut spaced = false;
    for (at, ch) in text.char_indices() {
        let space = ch.is_whitespace();
        if (space && (ch != ' ' || spaced)) || (spaced && closes(&text[at..])) {
            return false;
        }
        spaced = space;
    }
    true
}

fn unspace_punctuation(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    let mut spacing = String::new();
    for (at, ch) in text.char_indices() {
        if ch.is_whitespace() {
            spacing.push(ch);
            continue;
        }
        if !closes(&text[at..]) {
            out.push_str(&spacing);
        }
        spacing.clear();
        out.push(ch);
    }
    out.push_str(&spacing);
    out
}

fn closes(text: &str) -> bool {
    let mut chars = text.chars();
    let Some(first) = chars.next() else {
        return false;
    };
    matches!(
        first,
        ')' | ']' | '}' | ',' | '.' | '!' | '?' | ';' | ':' | '%'
    ) && !(first == '.' && chars.next().is_some_and(|n| n.is_ascii_digit()))
}

fn squeezed(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    let mut spacing = false;
    for ch in text.chars() {
        if ch.is_whitespace() {
            spacing = true;
        } else {
            if spacing {
                out.push(' ');
                spacing = false;
            }
            out.push(ch);
        }
    }
    if spacing {
        out.push(' ');
    }
    out
}

fn unspoof(lines: &mut [LyricsLine]) {
    let spoofed = |text: &str| {
        let mut latin = false;
        let mut masked = false;
        for ch in text.chars().filter(|c| c.is_alphabetic()) {
            if ch.is_ascii_alphabetic() {
                latin = true;
            } else if HOMOGLYPHS.iter().any(|(from, _)| *from == ch) {
                masked = true;
            } else {
                return false;
            }
        }
        latin && masked
    };
    let latinize = |text: &str| -> String {
        text.chars()
            .map(|c| {
                HOMOGLYPHS
                    .iter()
                    .find(|(from, _)| *from == c)
                    .map_or(c, |(_, to)| *to)
            })
            .collect()
    };
    for line in lines {
        if spoofed(&line.text) {
            line.text = latinize(&line.text);
            for w in &mut line.words {
                w.text = latinize(&w.text);
            }
        }
        for lane in &mut line.secondary_lines {
            if spoofed(&lane.text) {
                lane.text = latinize(&lane.text);
            }
        }
    }
}

fn parse_offset_tag(line: &str) -> Option<i64> {
    let rest = line.strip_prefix('[')?;
    let (tag, tail) = rest.split_once(']')?;
    if !tail.trim().is_empty() {
        return None;
    }
    let (name, value) = tag.split_once(':')?;
    if !name.trim().eq_ignore_ascii_case("offset") {
        return None;
    }
    value.trim().parse().ok()
}

fn is_header_tag(line: &str) -> bool {
    const HEADERS: &[&str] = &[
        "ar", "al", "ti", "au", "lr", "by", "re", "ve", "la", "id", "#", "tool", "length", "offset",
    ];
    let Some(inner) = line.strip_prefix('[').and_then(|s| s.strip_suffix(']')) else {
        return false;
    };
    let Some((name, _)) = inner.split_once(':') else {
        return false;
    };
    let name = name.trim();
    HEADERS.iter().any(|k| name.eq_ignore_ascii_case(k))
}

fn parse_bg_line(line: &str) -> Option<LyricsLane> {
    let body = line.strip_prefix("[bg:")?.strip_suffix(']')?;
    let (text, words) = spoken_lrc(body);
    if text.trim().is_empty() || words.is_empty() {
        return None;
    }
    Some(LyricsLane {
        time_ms: words.first()?.start_ms,
        end_ms: words.last().map(|w| w.end_ms),
        text,
        romanized: None,
        writing_system: None,
        words,
    })
}

fn read_lrc_line(line: &str) -> Vec<LyricsLine> {
    let mut rest = line.trim();
    let mut stamps = Vec::new();
    while let Some(body) = rest.strip_prefix('[') {
        let Some((stamp, tail)) = body.split_once(']') else {
            break;
        };
        let Some(ms) = parse_stamp_ms(stamp) else {
            break;
        };
        stamps.push(ms);
        rest = tail.trim_start();
    }
    if stamps.is_empty() {
        return Vec::new();
    }

    let (rest, voice_counter) = sung_by(rest);
    let (rest, closed) = closed_at(rest);
    let (mut text, mut words) = spoken_lrc(rest);
    let last = stamps.len().saturating_sub(1);
    stamps
        .into_iter()
        .enumerate()
        .map(|(i, time_ms)| {
            let (line_text, line_words) = if i == last {
                (std::mem::take(&mut text), std::mem::take(&mut words))
            } else {
                (text.clone(), words.clone())
            };
            LyricsLine {
                time_ms,
                end_ms: closed.filter(|end| *end > time_ms),
                text: line_text,
                romanized: None,
                writing_system: None,
                words: shifted_words(line_words, time_ms),
                voice_counter,
                secondary_lines: Vec::new(),
            }
        })
        .collect()
}

fn sung_by(rest: &str) -> (&str, bool) {
    let Some((tag, text)) = rest.split_once(':') else {
        return (rest, false);
    };
    let Some(num) = tag.strip_prefix(['v', 'V']) else {
        return (rest, false);
    };
    if num.is_empty() || !num.bytes().all(|b| b.is_ascii_digit()) {
        return (rest, false);
    }
    (text.trim_start(), !matches!(num, "1" | "1000"))
}

fn closed_at(rest: &str) -> (&str, Option<u64>) {
    let trimmed = rest.trim_end();
    let Some(body) = trimmed.strip_suffix(']') else {
        return (rest, None);
    };
    let Some((text, stamp)) = body.rsplit_once('[') else {
        return (rest, None);
    };
    let Some(ms) = parse_stamp_ms(stamp) else {
        return (rest, None);
    };
    let text = text.trim_end();
    if text.is_empty() {
        return (rest, None);
    }
    (text, Some(ms))
}

fn shifted_words(mut words: Vec<LyricsWord>, start_ms: u64) -> Vec<LyricsWord> {
    let Some(first) = words.first() else {
        return words;
    };
    let Some(drift) = start_ms.checked_sub(first.start_ms) else {
        return words;
    };
    if drift == 0 {
        return words;
    }
    for w in &mut words {
        w.start_ms = w.start_ms.saturating_add(drift);
        w.end_ms = w.end_ms.saturating_add(drift);
    }
    words
}

fn spoken_lrc(body: &str) -> (String, Vec<LyricsWord>) {
    struct Seg {
        at: Option<u64>,
        text: String,
    }

    let mut segments = vec![Seg {
        at: None,
        text: String::new(),
    }];
    let mut rest = body;
    while let Some(open) = rest.find('<') {
        let tail = &rest[open + 1..];
        let Some(shut) = tail.find('>') else {
            break;
        };
        if let Some(at) = parse_stamp_ms(&tail[..shut]) {
            if let Some(last) = segments.last_mut() {
                last.text.push_str(&rest[..open]);
            }
            segments.push(Seg {
                at: Some(at),
                text: String::new(),
            });
        } else if let Some(last) = segments.last_mut() {
            last.text.push_str(&rest[..open + shut + 2]);
        }
        rest = &tail[shut + 1..];
    }
    if let Some(last) = segments.last_mut() {
        last.text.push_str(rest);
    }

    if segments.len() == 1 {
        return (segments[0].text.trim().to_owned(), Vec::new());
    }

    let whole: String = segments.iter().map(|s| s.text.as_str()).collect();
    let timed: Vec<&Seg> = segments.iter().filter(|s| s.at.is_some()).collect();
    if timed.is_empty() {
        return (whole.trim().to_owned(), Vec::new());
    }

    let mut words: Vec<LyricsWord> = Vec::new();
    for (i, seg) in timed.iter().enumerate() {
        let Some(start_ms) = seg.at else { continue };
        if seg.text.is_empty() {
            if let Some(last) = words.last_mut() {
                last.end_ms = start_ms.max(last.start_ms);
            }
            continue;
        }
        let end_ms = timed
            .get(i + 1)
            .and_then(|next| next.at)
            .filter(|next| *next > start_ms)
            .unwrap_or(start_ms);
        words.push(LyricsWord {
            start_ms,
            end_ms,
            text: seg.text.clone(),
        });
    }

    (whole.trim_end().to_owned(), words)
}

fn parse_stamp_ms(stamp: &str) -> Option<u64> {
    let stamp = stamp.trim().replace(',', ".");
    let mut parts = stamp.split(':');
    let first = parts.next()?;
    let second = parts.next()?;

    let total_secs = match parts.next() {
        Some(third) => {
            if parts.next().is_some() {
                return None;
            }
            if third.contains('.') {
                let hours: u64 = first.parse().ok()?;
                let mins: u64 = second.parse().ok()?;
                let secs: f64 = third.parse().ok()?;
                hours as f64 * 3600.0 + mins as f64 * 60.0 + secs
            } else {
                let mins: u64 = first.parse().ok()?;
                let secs: u64 = second.parse().ok()?;
                if third.is_empty() || !third.bytes().all(|b| b.is_ascii_digit()) {
                    return None;
                }
                let frac: f64 = format!("0.{third}").parse().ok()?;
                mins as f64 * 60.0 + secs as f64 + frac
            }
        }
        None => {
            let mins: u64 = first.parse().ok()?;
            let secs: f64 = second.parse().ok()?;
            mins as f64 * 60.0 + secs
        }
    };

    if !total_secs.is_finite() || total_secs < 0.0 {
        return None;
    }
    Some((total_secs * 1000.0).round() as u64)
}

fn url_component(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    for byte in input.as_bytes() {
        if byte.is_ascii_alphanumeric() || matches!(byte, b'-' | b'_' | b'.' | b'~') {
            out.push(char::from(*byte));
        } else {
            out.push_str(&format!("%{byte:02X}"));
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_word_timed_lrc_and_background_lanes() {
        let lrc = "\
[ar: Test Artist]
[ti: Song]
[offset: 500]
[00:10.00][00:40.50] <00:10.00>Hello <00:10.40>world<00:11.00>
[00:15.25] v2:Counter (echo)
[bg: <00:15.40>yeah]
";
        let lines = parse_lrc(lrc);
        assert_eq!(lines.len(), 3);
        assert_eq!(lines[0].time_ms, 9_500);
        assert_eq!(lines[0].text, "Hello world");
        assert_eq!(lines[0].words.len(), 2);
        assert_eq!(lines[0].words[0].start_ms, 9_500);
        assert_eq!(lines[0].words[0].end_ms, 9_900);
        assert_eq!(lines[0].words[1].end_ms, 10_500);
        assert!(lines[1].voice_counter);
        assert_eq!(lines[1].secondary_lines.len(), 2);
        assert_eq!(lines[2].time_ms, 40_000);
        assert_eq!(lines[2].words[0].start_ms, 40_000);
    }

    #[test]
    fn parses_ttml_with_words_background_and_agents() {
        let ttml = r#"<?xml version="1.0" encoding="utf-8"?>
<tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
  <head>
    <metadata>
      <ttm:agent type="person" xml:id="v1"/>
      <ttm:agent type="person" xml:id="v2"/>
    </metadata>
  </head>
  <body>
    <div>
      <p begin="1.000s" end="3.000s" ttm:agent="v1"><span begin="1.000s" end="1.500s">Hello </span><span begin="1.500s" end="2.500s">world</span><span ttm:role="x-bg" begin="2.000s" end="3.000s"><span begin="2.000s" end="3.000s">echo</span></span></p>
      <p begin="4.000s" end="5.000s" ttm:agent="v2">Reply</p>
    </div>
  </body>
</tt>"#;
        let (lines, is_synced, instrumental) = parse_ttml(ttml).unwrap();
        assert!(is_synced);
        assert!(!instrumental);
        assert_eq!(lines.len(), 2);
        assert_eq!(lines[0].text, "Hello world");
        assert_eq!(lines[0].words.len(), 2);
        assert_eq!(lines[0].secondary_lines.len(), 1);
        assert_eq!(lines[0].secondary_lines[0].text, "(Echo)");
        assert!(!lines[0].voice_counter);
        assert!(lines[1].voice_counter);
    }

    #[test]
    fn parses_krc_and_yrc_word_timings() {
        let krc = "[1000,2000]<0,500,0>Hi <500,500,0>there\n";
        let k_lines = parse_krc(krc);
        assert_eq!(k_lines.len(), 1);
        assert_eq!(k_lines[0].words.len(), 2);
        assert_eq!(k_lines[0].words[0].start_ms, 1000);
        assert_eq!(k_lines[0].words[0].end_ms, 1500);

        let yrc = "{\"t\":0,\"c\":[{\"tx\":\"credits\"}]}\n[27360,1290](27360,240,0)I've (27600,90,0)been (27690,360,0)tryna (28050,600,0)call\n";
        let y_lines = parse_yrc(yrc);
        assert_eq!(y_lines.len(), 1);
        assert_eq!(y_lines[0].text, "I've been tryna call");
        assert_eq!(y_lines[0].words.len(), 4);
    }

    #[test]
    fn ranks_by_worded_first_and_provider_priority() {
        let query = Query {
            title: "Jaded",
            artist: "Spiritbox",
            album: None,
            duration_secs: 263,
            track_id: None,
            track_provider: None,
            data_dir: None,
        };
        let synced = Hit {
            source: "LrcLib",
            trust: 0,
            lines: vec![LyricsLine {
                time_ms: 0,
                end_ms: Some(260_000),
                text: "Synced line".to_owned(),
                romanized: None,
                writing_system: None,
                words: Vec::new(),
                voice_counter: false,
                secondary_lines: Vec::new(),
            }],
            is_synced: true,
            instrumental: false,
            title: "Jaded".to_owned(),
            artist: "Spiritbox".to_owned(),
            album: None,
            duration_secs: Some(263),
            credit_name: None,
            credit_url: None,
        };
        let worded = Hit {
            source: "Kugou",
            trust: 0,
            lines: vec![LyricsLine {
                time_ms: 0,
                end_ms: Some(260_000),
                text: "Worded line".to_owned(),
                romanized: None,
                writing_system: None,
                words: vec![LyricsWord {
                    start_ms: 0,
                    end_ms: 500,
                    text: "Worded".to_owned(),
                }],
                voice_counter: false,
                secondary_lines: Vec::new(),
            }],
            is_synced: true,
            instrumental: false,
            title: "Jaded".to_owned(),
            artist: "Spiritbox".to_owned(),
            album: None,
            duration_secs: Some(263),
            credit_name: None,
            credit_url: None,
        };
        let priority = vec!["LrcLib".to_owned(), "Kugou".to_owned()];

        let by_prio = rank_hits(
            &query,
            vec![worded.clone(), synced.clone()],
            &priority,
            false,
        );
        assert_eq!(by_prio[0].source, "LrcLib");

        let by_worded = rank_hits(&query, vec![synced, worded], &priority, true);
        assert_eq!(by_worded[0].source, "Kugou");
    }

    #[test]
    fn romanizes_only_when_converting_winning_hit_and_prefilters_meta() {
        let query = Query {
            title: "Yoru ni Kakeru",
            artist: "YOASOBI",
            album: None,
            duration_secs: 260,
            track_id: None,
            track_provider: None,
            data_dir: None,
        };
        assert!(matched_meta(&query, "Yoru ni Kakeru", "YOASOBI", Some(261)));
        assert!(!matched_meta(&query, "Other Song", "YOASOBI", Some(261)));
        assert!(!matched_meta(
            &query,
            "Yoru ni Kakeru",
            "YOASOBI",
            Some(120)
        ));

        let lines = parse_plain("こんにちは世界");
        assert_eq!(lines[0].romanized, None);
        let hit = Hit {
            source: "LrcLib",
            trust: 0,
            lines,
            is_synced: false,
            instrumental: false,
            title: "Yoru ni Kakeru".to_owned(),
            artist: "YOASOBI".to_owned(),
            album: None,
            duration_secs: Some(260),
            credit_name: None,
            credit_url: None,
        };
        let data = hit.into_data();
        assert_eq!(data.lines[0].romanized.as_deref(), Some("konnichiwa sekai"));
    }

    #[test]
    fn title_wholly_in_brackets_matches_itself() {
        for (title, found, matches) in [
            ("(Interlude)", "[Interlude]", true),
            ("(Interlude)", "(Outro)", false),
            ("((Interlude)\u{fe0f})", "Interlude", true),
            ("(Interlude (Acoustic))", "Interlude (Acoustic)", true),
            ("(Interlude - Acoustic)", "Interlude - Acoustic", true),
            (
                "(Interlude (Acoustic))",
                "(Interlude (Acoustic)) - Single",
                true,
            ),
        ] {
            assert_eq!(alike(title, found), matches, "{title} against {found}");
        }
    }

    #[test]
    fn subsonic_cues_and_background_vocals_keep_word_spaces() {
        let cues = serde_json::json!([
            {"start": 100.0, "end": 300.0, "value": "oh "},
            {"start": 300.0, "end": 600.0, "value": "yeah"},
        ]);
        let parsed = parse_subsonic_cues(Some(&cues), &|ms| ms as u64);
        assert_eq!(parsed[0].text, "oh ");
        assert_eq!(parsed[1].text, "yeah");

        let mut lines = vec![LyricsLine {
            time_ms: 0,
            end_ms: Some(1500),
            text: "Hello (oh yeah) world".to_owned(),
            romanized: None,
            writing_system: None,
            words: vec![
                LyricsWord {
                    start_ms: 0,
                    end_ms: 300,
                    text: "Hello".to_owned(),
                },
                LyricsWord {
                    start_ms: 300,
                    end_ms: 350,
                    text: " ".to_owned(),
                },
                LyricsWord {
                    start_ms: 350,
                    end_ms: 900,
                    text: "(oh yeah)".to_owned(),
                },
                LyricsWord {
                    start_ms: 900,
                    end_ms: 950,
                    text: " ".to_owned(),
                },
                LyricsWord {
                    start_ms: 950,
                    end_ms: 1500,
                    text: "world".to_owned(),
                },
            ],
            voice_counter: false,
            secondary_lines: vec![LyricsLane {
                time_ms: 350,
                end_ms: Some(900),
                text: "oh yeah".to_owned(),
                romanized: None,
                writing_system: None,
                words: vec![
                    LyricsWord {
                        start_ms: 350,
                        end_ms: 600,
                        text: "oh".to_owned(),
                    },
                    LyricsWord {
                        start_ms: 600,
                        end_ms: 900,
                        text: "yeah".to_owned(),
                    },
                ],
            }],
        }];
        normalize(&mut lines);
        assert_eq!(lines[0].text, "Hello world");
        assert_eq!(lines[0].words.len(), 2);
        assert_eq!(lines[0].words[0].text, "Hello ");
        assert_eq!(lines[0].words[1].text, "world");
        assert_eq!(lines[0].secondary_lines[0].text, "(Oh yeah)");
        assert_eq!(lines[0].secondary_lines[0].words[0].text, "(Oh");
        assert_eq!(lines[0].secondary_lines[0].words[1].text, "yeah)");
        assert_eq!(lines[0].secondary_lines[1].text, "(Oh yeah)");
    }

    #[test]
    fn unison_answer_parses_lrc_with_attribution_and_preserves_instrumental_gap() {
        let query = Query {
            title: "Explorer",
            artist: "Justice",
            album: None,
            duration_secs: 240,
            track_id: Some("Ugr4KKK_SqY"),
            track_provider: Some("youtube"),
            data_dir: None,
        };
        let found: UnisonFound = serde_json::from_str(
            r#"{
                "success": true,
                "data": {
                    "videoId": "Ugr4KKK_SqY",
                    "song": "Explorer",
                    "artist": "Justice",
                    "lyrics": "[00:10.00]First line\n[00:14.00]\n[00:25.00]After break",
                    "format": "lrc",
                    "submitter": { "displayName": "omnyx" }
                }
            }"#,
        )
        .unwrap();
        let hit = parse_unison_answer(found.data.unwrap(), &query).unwrap();
        assert_eq!(hit.source, UNISON_NAME);
        assert!(hit.is_synced);
        assert_eq!(hit.lines.len(), 2);
        assert_eq!(hit.lines[0].end_ms, Some(14_000));
        assert_eq!(hit.lines[1].time_ms, 25_000);
        let data = hit.into_data();
        assert_eq!(data.credit_name.as_deref(), Some("Unison · omnyx"));
        assert_eq!(
            data.credit_url.as_deref(),
            Some("https://unison.betterlyrics.org/song/Ugr4KKK_SqY")
        );
    }

    #[test]
    fn instrumental_respects_provider_priority_and_netease_headers() {
        let query = Query {
            title: "Sweden",
            artist: "C418",
            album: None,
            duration_secs: 215,
            track_id: None,
            track_provider: None,
            data_dir: None,
        };
        let inst = Hit {
            source: "LrcLib",
            trust: 0,
            lines: Vec::new(),
            is_synced: false,
            instrumental: true,
            title: "Sweden".to_owned(),
            artist: "C418".to_owned(),
            album: None,
            duration_secs: Some(215),
            credit_name: None,
            credit_url: None,
        };
        let prose = Hit {
            source: "Kugou",
            trust: 0,
            lines: vec![LyricsLine {
                time_ms: 5000,
                end_ms: None,
                text: "寂静的夜晚".to_owned(),
                romanized: None,
                writing_system: None,
                words: Vec::new(),
                voice_counter: false,
                secondary_lines: Vec::new(),
            }],
            is_synced: true,
            instrumental: false,
            title: "Sweden".to_owned(),
            artist: "C418".to_owned(),
            album: None,
            duration_secs: Some(215),
            credit_name: None,
            credit_url: None,
        };
        let priority = vec!["LrcLib".to_owned(), "Kugou".to_owned()];
        assert!(online_hits_instrumental(
            &query,
            &[inst.clone(), prose.clone()],
            &priority
        ));
        let reversed = vec!["Kugou".to_owned(), "LrcLib".to_owned()];
        assert!(!online_hits_instrumental(&query, &[inst, prose], &reversed));

        let song = NetEaseSong {
            id: 1,
            name: "Sweden".to_owned(),
            artists: vec![NetEaseNamed {
                name: Some("C418".to_owned()),
            }],
            album: None,
            duration: 215_000,
        };
        let sheet = NetEaseSheet {
            pure_music: false,
            lrc: Some(NetEaseVerse {
                lyric: Some("[00:00.00]作词 : 无\n[00:05.00]纯音乐，请欣赏".to_owned()),
            }),
            yrc: None,
        };
        let hit = parse_netease_hit(&song, &sheet).unwrap();
        assert!(hit.instrumental);
        assert!(hit.lines.is_empty());

        let empty_ttml = UnisonAnswer {
            video_id: Some("lXoVugTertI".to_owned()),
            song: Some("Subwoofer Lullaby".to_owned()),
            artist: Some("C418".to_owned()),
            album: None,
            lyrics: Some(
                r#"<?xml version="1.0" encoding="UTF-8"?><tt xmlns="http://www.w3.org/ns/ttml"><head><metadata/></head><body dur="00:00.000"></body></tt>"#.to_owned(),
            ),
            format: Some("ttml".to_owned()),
            submitter: None,
        };
        assert!(parse_unison_answer(empty_ttml, &query).is_none());
        assert!(only_instrumental("This song is instrumental"));
        assert!(only_instrumental("[ar:C418]\n纯音乐，请欣赏"));
        assert!(!only_instrumental("Hello world\nThis song is instrumental"));
    }

    #[test]
    fn genius_embed_parses_plain_lyrics_and_entities() {
        let script = r#"if (document.getElementById('rg_embed_link_1063')) {
  document.write(JSON.parse('\"\\n  <div class=\\\"rg_embed music\\\" id=\\\"rg_embed_1063\\\">\\n    <div class=\\\"rg_embed_header\\\">Header<\/div>\\n    <div class=\\\"rg_embed_body\\\">\\n  <p><a href=\\\"https://genius.com/1\\\">[Intro]<\/a><br>\\nIs this the real life?<br>\\nDon\'t stop &amp; I&#39;m having   a <i>good<\/i> time<br>\\n<br>\\n[Outro]<br>\\nAny way the wind blows<\/p>\\n<\/div>\\n    <div class=\\\"rg_embed_footer\\\">Footer<\/div>\\n  <\/div>\"'))
}"#;
        assert_eq!(
            genius_embed_lyrics(script).as_deref(),
            Some(
                "[Intro]\nIs this the real life?\nDon't stop & I'm having a good time\n\n[Outro]\nAny way the wind blows"
            )
        );
        assert_eq!(
            genius_decode_entities("caf&#233; &#0000065; &#x1F600; &bogus; &amp"),
            "café A 😀 &bogus; &amp"
        );
        let song = GeniusSong {
            id: 1063,
            title: "Bohemian Rhapsody".to_owned(),
            primary_artist_names: "Queen".to_owned(),
            artist_names: "Queen".to_owned(),
            path: "/Queen-bohemian-rhapsody-lyrics".to_owned(),
            instrumental: false,
        };
        let q = Query {
            title: "Bohemian Rhapsody",
            artist: "Queen",
            album: None,
            duration_secs: 0,
            track_id: None,
            track_provider: None,
            data_dir: None,
        };
        assert!(song.matches(&q));
        let evil = GeniusSong {
            path: "https://evil.example/x".to_owned(),
            ..GeniusSong {
                id: 1,
                title: "Bohemian Rhapsody".to_owned(),
                primary_artist_names: "Queen".to_owned(),
                artist_names: "Queen".to_owned(),
                path: String::new(),
                instrumental: false,
            }
        };
        assert!(!evil.matches(&q));
        let hit = genius_hit(&song, Some("Is this the real life?")).unwrap();
        assert!(!hit.is_synced);
        assert_eq!(hit.credit_name.as_deref(), Some("Genius"));
        assert_eq!(
            hit.credit_url.as_deref(),
            Some("https://genius.com/Queen-bohemian-rhapsody-lyrics")
        );
    }

    #[test]
    fn ttml_origin_reads_lrcred_src() {
        let copied = r#"<tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrcsrc="https://lrc.red/ns/src" lrcsrc:src="kugou"><body><p begin="0.1" end="0.5">la</p></body></tt>"#;
        let plain = r#"<tt xmlns="http://www.w3.org/ns/ttml"><body><p begin="0.1" end="0.5">la</p></body></tt>"#;
        assert_eq!(ttml_origin(copied).as_deref(), Some("kugou"));
        assert_eq!(ttml_origin(plain), None);
    }

    #[test]
    fn lrclib_lyricsfile_parses_words_and_checks_drift() {
        let yaml = r#"version: '1.0'
metadata:
  title: Пластинки
lines:
- text: 'Ещё один холодный день'
  start_ms: 22120
  end_ms: 24318
  words:
  - text: 'Ещё '
    start_ms: 22120
  - text: 'один '
    start_ms: 22715
    end_ms: 23100
  - text: 'холодный '
    start_ms: 23152
  - text: день
    start_ms: 24036
- text: Туман как в фильме "Сайлент Хилл"
  start_ms: 36470
  words:
  - text: 'Туман '
    start_ms: 36470
  - text: 'как '
    start_ms: 37094
  - text: 'в '
    start_ms: 37300
  - text: 'фильме '
    start_ms: 37500
  - text: '"Сайлент '
    start_ms: 37900
  - text: 'Хилл"'
    start_ms: 38400
- text: It's a test's line
  start_ms: 40000
  words:
  - text: 'It''s '
    start_ms: 40000
  - text: 'a '
    start_ms: 40200
  - text: 'test''s '
    start_ms: 40400
  - text: line
    start_ms: 40700
other:
  ignored: true
"#;
        let parsed = parse_lrclib_lyricsfile(yaml).expect("lyricsfile should parse");
        assert_eq!(parsed.len(), 3);
        assert_eq!(parsed[0].words.len(), 4);
        assert_eq!(parsed[0].words[0].text, "Ещё ");
        assert_eq!(parsed[0].words[0].end_ms, 22120);
        assert_eq!(parsed[0].words[1].end_ms, 23100);
        assert_eq!(parsed[0].end_ms, Some(24318));
        assert_eq!(parsed[1].text, r#"Туман как в фильме "Сайлент Хилл""#);
        assert_eq!(parsed[2].words[0].text, "It's ");

        let synced_ok = parse_lrc(
            "[00:22.20]Ещё один холодный день\n[00:36.50]Туман как в фильме Сайлент Хилл\n[00:40.10]It's a test's line",
        );
        assert!(lrclib_agrees(&parsed, &synced_ok));

        let synced_drifted = parse_lrc(
            "[00:25.20]Ещё один холодный день\n[00:39.50]Туман как в фильме Сайлент Хилл\n[00:43.10]It's a test's line",
        );
        assert!(!lrclib_agrees(&parsed, &synced_drifted));

        let q = Query {
            title: "Пластинки",
            artist: "Дурной Вкус",
            album: None,
            duration_secs: 185,
            track_id: None,
            track_provider: None,
            data_dir: None,
        };
        let drifted_hit = parse_lrclib_item(
            LrcLibItem {
                track_name: Some("Пластинки".to_owned()),
                artist_name: Some("Дурной Вкус".to_owned()),
                album_name: None,
                duration: Some(185.0),
                plain_lyrics: None,
                synced_lyrics: Some("[00:25.20]Ещё один холодный день\n[00:39.50]Туман как в фильме Сайлент Хилл\n[00:43.10]It's a test's line".to_owned()),
                instrumental: false,
                lyricsfile: Some(yaml.to_owned()),
            },
            &q,
        )
        .expect("should fall back to synced LRC");
        assert!(drifted_hit.lines.iter().all(|l| l.words.is_empty()));
    }
}
