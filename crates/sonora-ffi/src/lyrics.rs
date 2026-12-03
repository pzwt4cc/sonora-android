use std::path::Path;
use std::sync::{Arc, OnceLock};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};
use storage::Cache;

const LYRICS_CACHE_VERSION: u32 = 1;
const LYRICS_CACHE_LIMIT: usize = 250;
const LRCLIB_GET_URL: &str = "https://lrclib.net/api/get";
const LRCLIB_SEARCH_URL: &str = "https://lrclib.net/api/search";
const USER_AGENT: &str = concat!(
    "sonora/",
    env!("CARGO_PKG_VERSION"),
    " (https://github.com/sonorahq/sonora)"
);

#[derive(uniffi::Record, Serialize, Deserialize, Clone, Debug, PartialEq, Eq)]
pub struct LyricsLine {
    pub time_ms: u64,
    pub text: String,
}

#[derive(uniffi::Record, Serialize, Deserialize, Clone, Debug, PartialEq, Eq)]
pub struct LyricsData {
    pub lines: Vec<LyricsLine>,
    pub is_synced: bool,
}

#[derive(Deserialize)]
struct LrcLibItem {
    #[serde(rename = "albumName")]
    album_name: Option<String>,
    duration: Option<f64>,
    #[serde(rename = "plainLyrics")]
    plain_lyrics: Option<String>,
    #[serde(rename = "syncedLyrics")]
    synced_lyrics: Option<String>,
    #[serde(default)]
    instrumental: bool,
}

static HTTP_CLIENT: OnceLock<Option<reqwest::blocking::Client>> = OnceLock::new();

fn http_client() -> Option<&'static reqwest::blocking::Client> {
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
                .timeout(Duration::from_secs(12))
                .build()
                .ok()
        })
        .as_ref()
}

pub fn fetch_lyrics_with_cache(
    cache_dir: Option<&Path>,
    title: String,
    artist: String,
    album: Option<String>,
    duration_secs: u64,
) -> Option<LyricsData> {
    let title = title.trim();
    if title.is_empty() {
        return None;
    }
    let artist = normalize_artist(artist.trim());
    let album = album
        .as_deref()
        .map(str::trim)
        .filter(|value| !value.is_empty());

    let key = cache_key(title, artist, duration_secs);
    let cache = cache_dir.map(|dir| Cache::at(dir.join("cache.sqlite")));

    if let Some(cache) = &cache
        && let Ok(Some(json)) = cache.lyrics(&key, LYRICS_CACHE_VERSION)
        && let Ok(cached) = serde_json::from_str::<LyricsData>(&json)
        && !cached.lines.is_empty()
    {
        return Some(cached);
    }

    let fetched = query_lrclib(title, artist, album, duration_secs)?;

    if let Some(cache) = &cache
        && let Ok(json) = serde_json::to_string(&fetched)
    {
        let now = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_secs() as i64)
            .unwrap_or(0);
        let _ = cache.keep_lyrics(LYRICS_CACHE_VERSION, [(key, now, json)], LYRICS_CACHE_LIMIT);
    }

    Some(fetched)
}

fn normalize_artist(artist: &str) -> &str {
    if artist.eq_ignore_ascii_case("unknown artist") || artist == "<unknown>" {
        ""
    } else {
        artist
    }
}

fn cache_key(title: &str, artist: &str, duration_secs: u64) -> String {
    format!(
        "lrclib:v1|{}|{}|{}",
        title.to_lowercase(),
        artist.to_lowercase(),
        duration_secs
    )
}

fn query_lrclib(
    title: &str,
    artist: &str,
    album: Option<&str>,
    duration_secs: u64,
) -> Option<LyricsData> {
    let client = http_client()?;

    if !artist.is_empty() && duration_secs > 0 {
        let mut params = vec![
            ("track_name", title.to_owned()),
            ("artist_name", artist.to_owned()),
            ("duration", duration_secs.to_string()),
        ];
        if let Some(album) = album {
            params.push(("album_name", album.to_owned()));
        }
        if let Ok(resp) = client
            .get(LRCLIB_GET_URL)
            .query(&params)
            .header("User-Agent", USER_AGENT)
            .send()
            && resp.status().is_success()
            && let Ok(item) = resp.json::<LrcLibItem>()
            && let Some(data) = parse_item(&item)
        {
            return Some(data);
        }
    }

    let mut params = vec![("track_name", title.to_owned())];
    if !artist.is_empty() {
        params.push(("artist_name", artist.to_owned()));
    }

    let resp = client
        .get(LRCLIB_SEARCH_URL)
        .query(&params)
        .header("User-Agent", USER_AGENT)
        .send()
        .ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let items: Vec<LrcLibItem> = resp.json().ok()?;
    pick_best_item(items, album, duration_secs)
}

fn pick_best_item(
    items: Vec<LrcLibItem>,
    album: Option<&str>,
    duration_secs: u64,
) -> Option<LyricsData> {
    let mut best: Option<(i32, LyricsData)> = None;

    for item in items {
        let Some(data) = parse_item(&item) else {
            continue;
        };

        let mut score: i32 = if data.is_synced { 1000 } else { 100 };

        if duration_secs > 0
            && let Some(item_duration) = item.duration
            && item_duration.is_finite()
        {
            let diff = (item_duration - duration_secs as f64).abs();
            if diff <= 3.0 {
                score += 400;
            } else if diff <= 10.0 {
                score += 200;
            } else if diff <= 20.0 {
                score += 50;
            } else {
                score -= (diff.min(200.0) as i32) * 5;
            }
        }

        if let (Some(wanted_album), Some(found_album)) = (album, item.album_name.as_deref())
            && found_album.eq_ignore_ascii_case(wanted_album)
        {
            score += 80;
        }

        let replace = match &best {
            Some((best_score, _)) => score > *best_score,
            None => true,
        };
        if replace {
            best = Some((score, data));
        }
    }

    best.map(|(_, data)| data)
}

fn parse_item(item: &LrcLibItem) -> Option<LyricsData> {
    if item.instrumental {
        return None;
    }
    if let Some(synced) = item.synced_lyrics.as_deref() {
        let lines = parse_lrc(synced);
        if !lines.is_empty() {
            return Some(LyricsData {
                lines,
                is_synced: true,
            });
        }
    }
    if let Some(plain) = item.plain_lyrics.as_deref() {
        let lines = parse_plain(plain);
        if !lines.is_empty() {
            return Some(LyricsData {
                lines,
                is_synced: false,
            });
        }
    }
    None
}

pub fn parse_lrc(lrc: &str) -> Vec<LyricsLine> {
    let mut offset_ms = 0i64;
    let mut lines = Vec::new();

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

        let mut rest = trimmed;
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
            continue;
        }

        let cleaned = clean_inline_tags(rest);
        let text = cleaned.trim();
        if text.is_empty() {
            continue;
        }

        for ms in stamps {
            lines.push(LyricsLine {
                time_ms: ms,
                text: text.to_owned(),
            });
        }
    }

    if offset_ms != 0 {
        for line in &mut lines {
            if offset_ms > 0 {
                line.time_ms = line.time_ms.saturating_sub(offset_ms as u64);
            } else {
                line.time_ms = line.time_ms.saturating_add(offset_ms.unsigned_abs());
            }
        }
    }

    lines.sort_by_key(|line| line.time_ms);
    lines
}

fn parse_plain(plain: &str) -> Vec<LyricsLine> {
    let lines: Vec<LyricsLine> = plain
        .lines()
        .map(str::trim)
        .filter(|line| !line.is_empty() && !is_header_tag(line))
        .map(|line| LyricsLine {
            time_ms: 0,
            text: line.to_owned(),
        })
        .collect();
    if lines.len() == 1
        && lines[0]
            .text
            .trim_matches(['[', ']', '(', ')'])
            .trim()
            .eq_ignore_ascii_case("instrumental")
    {
        return Vec::new();
    }
    lines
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
        "ar", "al", "ti", "au", "lr", "by", "re", "ve", "la", "id", "#", "tool", "length",
        "offset",
    ];
    let Some(inner) = line.strip_prefix('[').and_then(|s| s.strip_suffix(']')) else {
        return false;
    };
    let Some((name, _)) = inner.split_once(':') else {
        return false;
    };
    let name = name.trim();
    HEADERS.iter().any(|known| name.eq_ignore_ascii_case(known))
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

/// Strips inline word-timing tags such as `<00:12.34>` and speaker prefixes such as `v1:`.
fn clean_inline_tags(mut rest: &str) -> String {
    if let Some((prefix, tail)) = rest.split_once(':')
        && let Some(num) = prefix.strip_prefix(['v', 'V'])
        && !num.is_empty()
        && num.bytes().all(|b| b.is_ascii_digit())
    {
        rest = tail.trim_start();
    }

    let mut out = String::with_capacity(rest.len());
    while let Some(open) = rest.find('<') {
        out.push_str(&rest[..open]);
        let after_open = &rest[open + 1..];
        let Some(close) = after_open.find('>') else {
            out.push_str(&rest[open..]);
            rest = "";
            break;
        };
        let inside = &after_open[..close];
        if parse_stamp_ms(inside).is_none() {
            out.push_str(&rest[open..open + 1 + close + 1]);
        }
        rest = &after_open[close + 1..];
    }
    out.push_str(rest);
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_multi_stamp_and_word_tags() {
        let lrc = "\
[ar: Test Artist]
[ti: Song]
[offset: 500]
[00:10.00][00:40.50] <00:10.00>Hello <00:10.40>world
[00:15.25] Second line
[bad] ignored
";
        let lines = parse_lrc(lrc);
        assert_eq!(
            lines,
            vec![
                LyricsLine {
                    time_ms: 9_500,
                    text: "Hello world".to_owned(),
                },
                LyricsLine {
                    time_ms: 14_750,
                    text: "Second line".to_owned(),
                },
                LyricsLine {
                    time_ms: 40_000,
                    text: "Hello world".to_owned(),
                },
            ]
        );
    }

    #[test]
    fn parses_colon_fraction_stamps() {
        assert_eq!(parse_stamp_ms("01:02.50"), Some(62_500));
        assert_eq!(parse_stamp_ms("00:01:50"), Some(1_500));
        assert_eq!(parse_stamp_ms("00:01:050"), Some(1_050));
        assert_eq!(parse_stamp_ms("00:09"), Some(9_000));
    }

    #[test]
    fn prefers_synced_with_closest_duration() {
        let items = vec![
            LrcLibItem {
                album_name: Some("Album".to_owned()),
                duration: Some(120.0),
                plain_lyrics: Some("plain".to_owned()),
                synced_lyrics: Some("[00:01.00] Wrong duration".to_owned()),
                instrumental: false,
            },
            LrcLibItem {
                album_name: Some("Album".to_owned()),
                duration: Some(201.0),
                plain_lyrics: None,
                synced_lyrics: Some("[00:02.00] Exact match".to_owned()),
                instrumental: false,
            },
        ];
        let best = pick_best_item(items, Some("Album"), 200).unwrap();
        assert!(best.is_synced);
        assert_eq!(best.lines[0].text, "Exact match");
    }
}
