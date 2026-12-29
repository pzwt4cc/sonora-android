use std::time::Duration;

use reqwest::Url;
use serde_json::Value;

use crate::SonoraError;

const SONO_RS_PAGE: &str = "https://sono.rs";
const SONO_RS_API: &str = "https://api.sono.rs";
const SONO_RS_TIMEOUT: Duration = Duration::from_secs(15);

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ParsedMediaLink {
    pub provider: String,
    pub kind: String,
    pub id: String,
    pub original_url: String,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ProviderLinkEntry {
    pub provider: String,
    pub id: String,
    pub url: String,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ResolvedUniversalLink {
    pub page_url: String,
    pub kind: String,
    pub title: String,
    pub artist: String,
    pub provider_links: Vec<ProviderLinkEntry>,
}

fn normalized_host(url: &Url) -> Option<&str> {
    let host = url.host_str()?;
    Some(
        host.strip_prefix("www.")
            .or_else(|| host.strip_prefix("m."))
            .unwrap_or(host),
    )
}

fn segments(url: &Url) -> Vec<&str> {
    url.path_segments()
        .map(|parts| parts.filter(|p| !p.is_empty()).collect())
        .unwrap_or_default()
}

fn query_param(url: &Url, key: &str) -> Option<String> {
    url.query_pairs()
        .find(|(k, v)| k == key && !v.is_empty())
        .map(|(_, v)| v.into_owned())
}

fn percent_encode_component(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len());
    for byte in raw.bytes() {
        if byte.is_ascii_alphanumeric() || matches!(byte, b'-' | b'_' | b'.' | b'~') {
            out.push(byte as char);
        } else {
            out.push_str(&format!("%{byte:02X}"));
        }
    }
    out
}

pub(crate) fn provider_share_url_impl(provider: &str, kind: &str, id: &str) -> Option<String> {
    let id = id.trim();
    if id.is_empty() {
        return None;
    }
    let encoded = percent_encode_component(id);
    match provider {
        "youtube" => {
            if id == "VLLM" || id == "LM" || id == "FEmusic_liked_videos" {
                return None;
            }
            let url = match kind {
                "track" => format!("https://music.youtube.com/watch?v={encoded}"),
                "album" => format!("https://music.youtube.com/browse/{encoded}"),
                "artist" => format!("https://music.youtube.com/channel/{encoded}"),
                "playlist" => format!(
                    "https://music.youtube.com/playlist?list={}",
                    percent_encode_component(id.trim_start_matches("VL"))
                ),
                _ => return None,
            };
            Some(url)
        }
        "deezer" => {
            if !id.bytes().all(|b| b.is_ascii_digit()) {
                return None;
            }
            let seg = match kind {
                "track" | "album" | "artist" | "playlist" => kind,
                _ => return None,
            };
            Some(format!("https://www.deezer.com/{seg}/{encoded}"))
        }
        "tidal" => {
            if let Some(mix) = id.strip_prefix("mix:") {
                return Some(format!(
                    "https://tidal.com/browse/mix/{}",
                    percent_encode_component(mix)
                ));
            }
            let seg = match kind {
                "track" | "album" | "artist" | "playlist" => kind,
                _ => return None,
            };
            Some(format!("https://tidal.com/browse/{seg}/{encoded}"))
        }
        _ => None,
    }
}

pub(crate) fn parse_media_link_impl(raw: &str) -> Option<ParsedMediaLink> {
    let trimmed = raw.trim();
    let url = Url::parse(trimmed).ok()?;

    // Unwrap sonora://open?url=... links first.
    if url.scheme() == "sonora" {
        if url.host_str() == Some("open")
            && let Some(inner) = query_param(&url, "url")
        {
            return parse_media_link_impl(&inner);
        }
        return None;
    }

    let host = normalized_host(&url)?;
    let segs = segments(&url);

    // Universal sono.rs links: https://sono.rs/{t|album|artist}/{id}
    if matches!(url.scheme(), "https" | "http") && host == "sono.rs" {
        return match segs.as_slice() {
            ["t", id, ..] => Some(ParsedMediaLink {
                provider: "sonora".to_string(),
                kind: "track".to_string(),
                id: (*id).to_string(),
                original_url: trimmed.to_string(),
            }),
            ["album", id, ..] => Some(ParsedMediaLink {
                provider: "sonora".to_string(),
                kind: "album".to_string(),
                id: (*id).to_string(),
                original_url: trimmed.to_string(),
            }),
            ["artist", id, ..] => Some(ParsedMediaLink {
                provider: "sonora".to_string(),
                kind: "artist".to_string(),
                id: (*id).to_string(),
                original_url: trimmed.to_string(),
            }),
            _ => None,
        };
    }

    // YouTube / YouTube Music
    if matches!(url.scheme(), "https" | "http")
        && matches!(host, "music.youtube.com" | "youtube.com" | "youtu.be")
    {
        if host == "youtu.be" {
            let id = segs.first()?;
            return Some(ParsedMediaLink {
                provider: "youtube".to_string(),
                kind: "track".to_string(),
                id: (*id).to_string(),
                original_url: trimmed.to_string(),
            });
        }
        return match segs.as_slice() {
            ["watch", ..] => query_param(&url, "v").map(|id| ParsedMediaLink {
                provider: "youtube".to_string(),
                kind: "track".to_string(),
                id,
                original_url: trimmed.to_string(),
            }),
            ["playlist", ..] => query_param(&url, "list").map(|id| ParsedMediaLink {
                provider: "youtube".to_string(),
                kind: "playlist".to_string(),
                id,
                original_url: trimmed.to_string(),
            }),
            ["channel", id, ..] => Some(ParsedMediaLink {
                provider: "youtube".to_string(),
                kind: "artist".to_string(),
                id: (*id).to_string(),
                original_url: trimmed.to_string(),
            }),
            ["browse", id, ..] => {
                if let Some(pl) = id.strip_prefix("VL") {
                    Some(ParsedMediaLink {
                        provider: "youtube".to_string(),
                        kind: "playlist".to_string(),
                        id: pl.to_string(),
                        original_url: trimmed.to_string(),
                    })
                } else if id.starts_with("MPREb_") {
                    Some(ParsedMediaLink {
                        provider: "youtube".to_string(),
                        kind: "album".to_string(),
                        id: (*id).to_string(),
                        original_url: trimmed.to_string(),
                    })
                } else if id.starts_with("UC") {
                    Some(ParsedMediaLink {
                        provider: "youtube".to_string(),
                        kind: "artist".to_string(),
                        id: (*id).to_string(),
                        original_url: trimmed.to_string(),
                    })
                } else {
                    None
                }
            }
            _ => None,
        };
    }

    // Deezer
    if matches!(url.scheme(), "https" | "http" | "deezer") {
        if matches!(
            host,
            "link.deezer.com" | "deezer.page.link" | "dzr.page.link"
        ) {
            return Some(ParsedMediaLink {
                provider: "deezer".to_string(),
                kind: "short".to_string(),
                id: String::new(),
                original_url: trimmed.to_string(),
            });
        }
        let mut dz_segs = segs.clone();
        if url.scheme() == "deezer" && host != "deezer.com" {
            dz_segs.insert(0, host);
        }
        if (host == "deezer.com" || url.scheme() == "deezer")
            && let Some(at) = dz_segs
                .iter()
                .position(|p| matches!(*p, "track" | "album" | "artist" | "playlist"))
            && let Some(id) = dz_segs.get(at + 1)
            && !id.is_empty()
            && id.bytes().all(|b| b.is_ascii_digit())
        {
            return Some(ParsedMediaLink {
                provider: "deezer".to_string(),
                kind: dz_segs[at].to_string(),
                id: (*id).to_string(),
                original_url: trimmed.to_string(),
            });
        }
    }

    // Tidal
    if matches!(url.scheme(), "https" | "http" | "tidal") {
        let mut td_segs = segs.clone();
        if url.scheme() == "tidal" {
            if let Some(h) = url.host_str() {
                td_segs.insert(0, h);
            }
        } else if !matches!(host, "tidal.com" | "listen.tidal.com") {
            td_segs.clear();
        }
        if let Some(at) = td_segs
            .iter()
            .position(|p| matches!(*p, "track" | "album" | "artist" | "playlist" | "mix"))
            && let Some(id) = td_segs.get(at + 1)
            && !id.is_empty()
        {
            let (kind, normalized_id) = if td_segs[at] == "mix" {
                ("playlist", format!("mix:{id}"))
            } else {
                (td_segs[at], (*id).to_string())
            };
            return Some(ParsedMediaLink {
                provider: "tidal".to_string(),
                kind: kind.to_string(),
                id: normalized_id,
                original_url: trimmed.to_string(),
            });
        }
    }

    // SoundCloud short links
    if matches!(url.scheme(), "https" | "http") && host == "on.soundcloud.com" {
        return Some(ParsedMediaLink {
            provider: "soundcloud".to_string(),
            kind: "short".to_string(),
            id: String::new(),
            original_url: trimmed.to_string(),
        });
    }

    // SoundCloud canonical links
    if matches!(url.scheme(), "https" | "http") && host == "soundcloud.com" && !segs.is_empty() {
        let kind = match segs.as_slice() {
            [_user, "sets", _slug, ..] => "playlist",
            [_user] => "artist",
            [_user, _slug, ..] => "track",
            _ => return None,
        };
        return Some(ParsedMediaLink {
            provider: "soundcloud".to_string(),
            kind: kind.to_string(),
            id: trimmed.to_string(),
            original_url: trimmed.to_string(),
        });
    }

    None
}

fn link_http_client() -> Result<&'static reqwest::blocking::Client, SonoraError> {
    static CLIENT: std::sync::OnceLock<Result<reqwest::blocking::Client, String>> =
        std::sync::OnceLock::new();
    CLIENT
        .get_or_init(|| {
            reqwest::blocking::Client::builder()
                .timeout(SONO_RS_TIMEOUT)
                .redirect(reqwest::redirect::Policy::custom(|attempt| {
                    if attempt.previous().len() >= 10 || attempt.url().scheme() != "https" {
                        attempt.stop()
                    } else {
                        attempt.follow()
                    }
                }))
                .build()
                .map_err(|e| format!("link client error: {e}"))
        })
        .as_ref()
        .map_err(|reason| SonoraError::Network {
            reason: reason.clone(),
        })
}

pub(crate) fn follow_short_link_impl(short_url: &str) -> Option<ParsedMediaLink> {
    let parsed = Url::parse(short_url.trim()).ok()?;
    if parsed.scheme() != "https" {
        return None;
    }
    let client = link_http_client().ok()?;
    let resp = client.get(parsed).send().ok()?;
    let final_url = resp.url().as_str().to_string();
    let link = parse_media_link_impl(&final_url)?;
    (link.kind != "short").then_some(link)
}

pub(crate) fn resolve_universal_link_impl(
    kind: &str,
    title: &str,
    artist: &str,
    provider_url: Option<&str>,
) -> Result<String, SonoraError> {
    let route = match kind {
        "track" => "t",
        "album" => "album",
        "artist" => "artist",
        _ => {
            return Err(SonoraError::Parse {
                reason: format!("unsupported universal link kind: {kind}"),
            });
        }
    };
    let client = link_http_client()?;
    let fetch_page = |query: &[(&str, &str)]| -> Result<String, SonoraError> {
        let resp = client
            .get(format!("{SONO_RS_API}/{route}"))
            .query(query)
            .send()
            .map_err(|e| SonoraError::Network {
                reason: format!("sono.rs lookup failed: {e}"),
            })?;
        if !resp.status().is_success() {
            return Err(SonoraError::Network {
                reason: format!("sono.rs returned {}", resp.status()),
            });
        }
        let body: Value = resp.json().map_err(|e| SonoraError::Parse {
            reason: format!("sono.rs JSON error: {e}"),
        })?;
        body.get("page")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| s.starts_with(SONO_RS_PAGE))
            .map(str::to_string)
            .ok_or_else(|| SonoraError::Parse {
                reason: "sono.rs response missing page url".to_string(),
            })
    };

    let clean_title = title.trim();
    let clean_artist = artist.trim();
    let mut meta_query: Vec<(&str, &str)> = Vec::new();
    if !clean_title.is_empty() {
        match kind {
            "track" | "album" => {
                meta_query.push(("title", clean_title));
                if !clean_artist.is_empty() {
                    meta_query.push(("artist", clean_artist));
                }
            }
            "artist" => {
                meta_query.push(("name", clean_title));
            }
            _ => {}
        }
    }

    if let Some(url) = provider_url.map(str::trim).filter(|u| !u.is_empty()) {
        match fetch_page(&[("url", url)]) {
            Ok(page) => return Ok(page),
            Err(_) if !meta_query.is_empty() => return fetch_page(&meta_query),
            Err(err) => return Err(err),
        }
    }
    fetch_page(&meta_query)
}

pub(crate) fn resolve_sono_rs_link_impl(
    sono_url: &str,
) -> Result<ResolvedUniversalLink, SonoraError> {
    let parsed = parse_media_link_impl(sono_url).ok_or_else(|| SonoraError::Parse {
        reason: "invalid sono.rs link".to_string(),
    })?;
    if parsed.provider != "sonora" {
        return Err(SonoraError::Parse {
            reason: "not a sono.rs link".to_string(),
        });
    }
    let route = match parsed.kind.as_str() {
        "track" => "t",
        "album" => "album",
        "artist" => "artist",
        _ => {
            return Err(SonoraError::Parse {
                reason: format!("unsupported sono.rs kind: {}", parsed.kind),
            });
        }
    };
    let client = link_http_client()?;
    let resp = client
        .get(format!(
            "{SONO_RS_API}/{route}/{}",
            percent_encode_component(&parsed.id)
        ))
        .send()
        .map_err(|e| SonoraError::Network {
            reason: format!("sono.rs resolve failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(SonoraError::Network {
            reason: format!("sono.rs returned {}", resp.status()),
        });
    }
    let body: Value = resp.json().map_err(|e| SonoraError::Parse {
        reason: format!("sono.rs JSON error: {e}"),
    })?;
    let page_url = body
        .get("page")
        .and_then(Value::as_str)
        .map(str::to_string)
        .unwrap_or_else(|| parsed.original_url.clone());
    let title = body
        .get("title")
        .or_else(|| body.get("name"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    let artist = body
        .get("artists")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .collect::<Vec<_>>()
                .join(", ")
        })
        .or_else(|| {
            body.get("artist")
                .and_then(Value::as_str)
                .map(str::to_string)
        })
        .unwrap_or_default();
    let mut provider_links = Vec::new();
    if let Some(links_obj) = body.get("links").and_then(Value::as_object) {
        for (prov, entry) in links_obj {
            let url = entry
                .get("url")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .unwrap_or("");
            let id = entry
                .get("id")
                .and_then(|v| {
                    v.as_str()
                        .map(str::to_string)
                        .or_else(|| v.as_u64().map(|n| n.to_string()))
                })
                .unwrap_or_default();
            if !url.is_empty() || !id.is_empty() {
                provider_links.push(ProviderLinkEntry {
                    provider: prov.clone(),
                    id,
                    url: url.to_string(),
                });
            }
        }
    }
    Ok(ResolvedUniversalLink {
        page_url,
        kind: parsed.kind,
        title,
        artist,
        provider_links,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn generates_desktop_matching_share_urls() {
        assert_eq!(
            provider_share_url_impl("youtube", "track", "lyO-Sveg6a8").as_deref(),
            Some("https://music.youtube.com/watch?v=lyO-Sveg6a8")
        );
        assert_eq!(
            provider_share_url_impl("youtube", "playlist", "VLPL123").as_deref(),
            Some("https://music.youtube.com/playlist?list=PL123")
        );
        assert_eq!(
            provider_share_url_impl("youtube", "album", "MPREb_abc").as_deref(),
            Some("https://music.youtube.com/browse/MPREb_abc")
        );
        assert_eq!(provider_share_url_impl("youtube", "playlist", "VLLM"), None);
        assert_eq!(
            provider_share_url_impl("deezer", "track", "70322141").as_deref(),
            Some("https://www.deezer.com/track/70322141")
        );
        assert_eq!(
            provider_share_url_impl("tidal", "track", "22248428").as_deref(),
            Some("https://tidal.com/browse/track/22248428")
        );
        assert_eq!(
            provider_share_url_impl("tidal", "playlist", "mix:abc123").as_deref(),
            Some("https://tidal.com/browse/mix/abc123")
        );
    }

    #[test]
    fn parses_provider_and_sonora_links() {
        assert_eq!(
            parse_media_link_impl("https://music.youtube.com/watch?v=lyO-Sveg6a8"),
            Some(ParsedMediaLink {
                provider: "youtube".to_string(),
                kind: "track".to_string(),
                id: "lyO-Sveg6a8".to_string(),
                original_url: "https://music.youtube.com/watch?v=lyO-Sveg6a8".to_string(),
            })
        );
        assert_eq!(
            parse_media_link_impl("https://youtu.be/abc123"),
            Some(ParsedMediaLink {
                provider: "youtube".to_string(),
                kind: "track".to_string(),
                id: "abc123".to_string(),
                original_url: "https://youtu.be/abc123".to_string(),
            })
        );
        assert_eq!(
            parse_media_link_impl("https://music.youtube.com/browse/VLPL456"),
            Some(ParsedMediaLink {
                provider: "youtube".to_string(),
                kind: "playlist".to_string(),
                id: "PL456".to_string(),
                original_url: "https://music.youtube.com/browse/VLPL456".to_string(),
            })
        );
        assert_eq!(
            parse_media_link_impl("https://music.youtube.com/browse/MPREb_xyz"),
            Some(ParsedMediaLink {
                provider: "youtube".to_string(),
                kind: "album".to_string(),
                id: "MPREb_xyz".to_string(),
                original_url: "https://music.youtube.com/browse/MPREb_xyz".to_string(),
            })
        );
        assert_eq!(
            parse_media_link_impl("https://www.deezer.com/ru/album/12345"),
            Some(ParsedMediaLink {
                provider: "deezer".to_string(),
                kind: "album".to_string(),
                id: "12345".to_string(),
                original_url: "https://www.deezer.com/ru/album/12345".to_string(),
            })
        );
        assert_eq!(
            parse_media_link_impl("https://tidal.com/browse/mix/xyz"),
            Some(ParsedMediaLink {
                provider: "tidal".to_string(),
                kind: "playlist".to_string(),
                id: "mix:xyz".to_string(),
                original_url: "https://tidal.com/browse/mix/xyz".to_string(),
            })
        );
        assert_eq!(
            parse_media_link_impl("https://sono.rs/t/GBCEL1300372"),
            Some(ParsedMediaLink {
                provider: "sonora".to_string(),
                kind: "track".to_string(),
                id: "GBCEL1300372".to_string(),
                original_url: "https://sono.rs/t/GBCEL1300372".to_string(),
            })
        );
        assert_eq!(
            parse_media_link_impl(
                "sonora://open?url=https%3A%2F%2Fmusic.youtube.com%2Fwatch%3Fv%3Dxyz"
            )
            .map(|l| (l.provider, l.kind, l.id)),
            Some((
                "youtube".to_string(),
                "track".to_string(),
                "xyz".to_string()
            ))
        );
    }
}
