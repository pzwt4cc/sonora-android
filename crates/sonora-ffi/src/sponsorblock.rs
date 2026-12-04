use std::sync::{Mutex, OnceLock};
use std::time::{Duration, Instant};

use serde::Deserialize;
use sha2::{Digest as _, Sha256};

use crate::auth::http_client;

const ENDPOINT: &str = "https://sponsor.ajay.app/api/skipSegments";
const TIMEOUT: Duration = Duration::from_secs(5);
const CATEGORIES: [&str; 3] = ["music_offtopic", "sponsor", "selfpromo"];
const DURATION_TOLERANCE: Duration = Duration::from_secs(2);
const CACHE_TTL: Duration = Duration::from_secs(15 * 60);
const CACHE_CAPACITY: usize = 32;

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct SponsorBlockSegment {
    pub start_ms: u64,
    pub end_ms: u64,
    pub video_duration_ms: u64,
}

#[derive(Deserialize)]
struct ApiVideo {
    #[serde(rename = "videoID")]
    id: String,
    segments: Vec<ApiSegment>,
}

#[derive(Deserialize)]
struct ApiSegment {
    segment: [f64; 2],
    category: String,
    #[serde(rename = "actionType")]
    action: String,
    #[serde(default, rename = "videoDuration")]
    video_duration: f64,
}

struct CacheEntry {
    video_id: String,
    fetched_at: Instant,
    segments: Vec<SponsorBlockSegment>,
}

static CACHE: OnceLock<Mutex<Vec<CacheEntry>>> = OnceLock::new();

fn cache_cell() -> &'static Mutex<Vec<CacheEntry>> {
    CACHE.get_or_init(|| Mutex::new(Vec::new()))
}

fn sha256_prefix(video_id: &str) -> String {
    let hash = Sha256::digest(video_id.as_bytes());
    format!("{:02x}{:02x}", hash[0], hash[1])
}

fn normalize_segments(found: Vec<ApiSegment>) -> Vec<SponsorBlockSegment> {
    let mut segments: Vec<SponsorBlockSegment> = found
        .into_iter()
        .filter_map(|item| {
            if !CATEGORIES.contains(&item.category.as_str()) || item.action != "skip" {
                return None;
            }
            let start = Duration::try_from_secs_f64(item.segment[0]).ok()?;
            let end = Duration::try_from_secs_f64(item.segment[1]).ok()?;
            let video_duration = Duration::try_from_secs_f64(item.video_duration).ok()?;
            if end <= start
                || video_duration.is_zero()
                || end > video_duration.saturating_add(DURATION_TOLERANCE)
            {
                return None;
            }
            Some(SponsorBlockSegment {
                start_ms: start.as_millis() as u64,
                end_ms: end.as_millis() as u64,
                video_duration_ms: video_duration.as_millis() as u64,
            })
        })
        .collect();
    segments.sort_by_key(|seg| seg.start_ms);
    segments
}

pub(crate) fn fetch_sponsorblock_segments_impl(video_id: &str) -> Vec<SponsorBlockSegment> {
    let vid = video_id.trim();
    if vid.is_empty() {
        return Vec::new();
    }
    let now = Instant::now();
    {
        let mut cache = cache_cell()
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        cache.retain(|entry| now.duration_since(entry.fetched_at) < CACHE_TTL);
        if let Some(hit) = cache.iter().find(|entry| entry.video_id == vid) {
            return hit.segments.clone();
        }
    }

    let Ok(client) = http_client() else {
        return Vec::new();
    };
    let Ok(categories_json) = serde_json::to_string(&CATEGORIES) else {
        return Vec::new();
    };
    let prefix = sha256_prefix(vid);
    let response = match client
        .get(format!("{ENDPOINT}/{prefix}"))
        .query(&[
            ("categories", categories_json.as_str()),
            ("actionTypes", "[\"skip\"]"),
        ])
        .timeout(TIMEOUT)
        .send()
    {
        Ok(resp) => resp,
        Err(_) => return Vec::new(),
    };

    let segments = if response.status() == reqwest::StatusCode::NOT_FOUND {
        Vec::new()
    } else {
        if !response.status().is_success() {
            return Vec::new();
        }
        let Ok(videos) = response.json::<Vec<ApiVideo>>() else {
            return Vec::new();
        };
        videos
            .into_iter()
            .find(|v| v.id == vid)
            .map(|v| normalize_segments(v.segments))
            .unwrap_or_default()
    };

    let mut cache = cache_cell()
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    cache.retain(|entry| entry.video_id != vid && now.duration_since(entry.fetched_at) < CACHE_TTL);
    if cache.len() >= CACHE_CAPACITY {
        cache.remove(0);
    }
    cache.push(CacheEntry {
        video_id: vid.to_string(),
        fetched_at: Instant::now(),
        segments: segments.clone(),
    });
    segments
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn prefix_is_four_lowercase_hex_chars() {
        let prefix = sha256_prefix("dQw4w9WgXcQ");
        assert_eq!(prefix.len(), 4);
        assert!(
            prefix
                .chars()
                .all(|c| c.is_ascii_hexdigit() && !c.is_ascii_uppercase())
        );
    }

    #[test]
    fn normalize_filters_invalid_and_sorts() {
        let input = vec![
            ApiSegment {
                segment: [60.0, 75.5],
                category: "sponsor".to_string(),
                action: "skip".to_string(),
                video_duration: 180.0,
            },
            ApiSegment {
                segment: [10.0, 20.0],
                category: "music_offtopic".to_string(),
                action: "skip".to_string(),
                video_duration: 180.0,
            },
            ApiSegment {
                segment: [30.0, 40.0],
                category: "intro".to_string(),
                action: "skip".to_string(),
                video_duration: 180.0,
            },
            ApiSegment {
                segment: [45.0, 50.0],
                category: "selfpromo".to_string(),
                action: "mute".to_string(),
                video_duration: 180.0,
            },
            ApiSegment {
                segment: [50.0, 40.0],
                category: "sponsor".to_string(),
                action: "skip".to_string(),
                video_duration: 180.0,
            },
            ApiSegment {
                segment: [10.0, 20.0],
                category: "sponsor".to_string(),
                action: "skip".to_string(),
                video_duration: 0.0,
            },
            ApiSegment {
                segment: [170.0, 185.0],
                category: "sponsor".to_string(),
                action: "skip".to_string(),
                video_duration: 180.0,
            },
        ];
        let out = normalize_segments(input);
        assert_eq!(
            out,
            vec![
                SponsorBlockSegment {
                    start_ms: 10_000,
                    end_ms: 20_000,
                    video_duration_ms: 180_000,
                },
                SponsorBlockSegment {
                    start_ms: 60_000,
                    end_ms: 75_500,
                    video_duration_ms: 180_000,
                },
            ]
        );
    }
}
