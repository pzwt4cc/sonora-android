use std::borrow::Cow;
use std::fs::File;
use std::io::{Read as _, Seek as _, SeekFrom, Write as _};
use std::ops::RangeInclusive;

use lofty::config::WriteOptions;
use lofty::file::{AudioFile as _, FileType, TaggedFileExt as _};
use lofty::prelude::{Accessor as _, ItemKey};
use lofty::probe::Probe;
use lofty::tag::items::Timestamp;
use lofty::tag::{ItemValue, Tag, TagItem};

use crate::SonoraError;

#[derive(Clone, Debug, Default, PartialEq, Eq, uniffi::Record)]
pub struct AudioTags {
    pub title: String,
    pub artists: Vec<String>,
    pub album: String,
    pub album_artists: Vec<String>,
    pub track_number: String,
    pub track_total: String,
    pub disc_number: String,
    pub disc_total: String,
    pub year: String,
    pub genre: String,
    pub composer: String,
    pub publisher: String,
    pub isrc: String,
    pub comment: String,
    pub lyrics: String,
}

#[derive(Clone, Debug, Default, PartialEq, Eq, uniffi::Record)]
pub struct AudioFileInfo {
    pub format: String,
    pub bitrate_kbps: Option<u32>,
    pub sample_rate_hz: Option<u32>,
    pub bit_depth: Option<u8>,
    pub channels: Option<u8>,
    pub duration_ms: u64,
    pub tags: AudioTags,
}

enum ArtistField {
    Track,
    Album,
}

#[cfg(unix)]
fn file_from_raw_fd(fd: i32) -> Result<File, SonoraError> {
    use std::os::unix::io::{FromRawFd, OwnedFd};
    if fd < 0 {
        return Err(SonoraError::Parse {
            reason: "invalid file descriptor".to_string(),
        });
    }
    let owned = unsafe { OwnedFd::from_raw_fd(fd) };
    Ok(File::from(owned))
}

#[cfg(not(unix))]
fn file_from_raw_fd(_fd: i32) -> Result<File, SonoraError> {
    Err(SonoraError::Parse {
        reason: "raw fd tags unsupported on this platform".to_string(),
    })
}

fn format_label(file_type: FileType) -> &'static str {
    match file_type {
        FileType::Aac => "AAC",
        FileType::Aiff => "AIFF",
        FileType::Ape => "APE",
        FileType::Flac => "FLAC",
        FileType::Mpeg => "MP3",
        FileType::Mp4 => "MP4 / M4A",
        FileType::Mpc => "MPC",
        FileType::Opus => "Opus",
        FileType::Vorbis => "Ogg Vorbis",
        FileType::Speex => "Speex",
        FileType::Wav => "WAV",
        FileType::WavPack => "WavPack",
        _ => "Audio",
    }
}

fn extract_tags(tag: Option<&Tag>) -> AudioTags {
    let Some(tag) = tag else {
        return AudioTags::default();
    };
    AudioTags {
        title: text(tag.title()),
        artists: one_or_many(tag, ArtistField::Track),
        album: text(tag.album()),
        album_artists: one_or_many(tag, ArtistField::Album),
        track_number: number(tag.track()),
        track_total: number(tag.track_total()),
        disc_number: number(tag.disk()),
        disc_total: number(tag.disk_total()),
        year: tag
            .date()
            .filter(|date| date.year > 0)
            .map(|date| date.to_string())
            .unwrap_or_default(),
        genre: text(tag.genre()),
        composer: held(tag, ItemKey::Composer),
        publisher: held(tag, ItemKey::Publisher),
        isrc: held(tag, ItemKey::Isrc),
        comment: text(tag.comment()),
        lyrics: held(tag, ItemKey::Lyrics),
    }
}

pub(crate) fn read_audio_tags_fd_impl(fd: i32) -> Result<AudioTags, SonoraError> {
    let mut file = file_from_raw_fd(fd)?;
    file.seek(SeekFrom::Start(0))
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot seek audio stream: {e}"),
        })?;
    let probe = Probe::new(&mut file)
        .guess_file_type()
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot inspect audio format: {e}"),
        })?;
    let tagged = probe.read().map_err(|e| SonoraError::Parse {
        reason: format!("cannot read audio tags: {e}"),
    })?;
    Ok(extract_tags(
        tagged.primary_tag().or_else(|| tagged.first_tag()),
    ))
}

pub(crate) fn read_audio_file_info_fd_impl(fd: i32) -> Result<AudioFileInfo, SonoraError> {
    let mut file = file_from_raw_fd(fd)?;
    file.seek(SeekFrom::Start(0))
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot seek audio stream: {e}"),
        })?;
    let probe = Probe::new(&mut file)
        .guess_file_type()
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot inspect audio format: {e}"),
        })?;
    let tagged = probe.read().map_err(|e| SonoraError::Parse {
        reason: format!("cannot read audio metadata: {e}"),
    })?;
    let props = tagged.properties();
    let tags = extract_tags(tagged.primary_tag().or_else(|| tagged.first_tag()));
    Ok(AudioFileInfo {
        format: format_label(tagged.file_type()).to_string(),
        bitrate_kbps: props
            .audio_bitrate()
            .or_else(|| props.overall_bitrate())
            .filter(|v| *v > 0),
        sample_rate_hz: props.sample_rate().filter(|v| *v > 0),
        bit_depth: props.bit_depth().filter(|v| *v > 0),
        channels: props.channels().filter(|v| *v > 0),
        duration_ms: props.duration().as_millis() as u64,
        tags,
    })
}

pub(crate) fn write_audio_tags_fd_impl(fd: i32, tags: AudioTags) -> Result<(), SonoraError> {
    let mut file = file_from_raw_fd(fd)?;
    file.seek(SeekFrom::Start(0))
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot seek audio stream: {e}"),
        })?;
    let probe = Probe::new(&mut file)
        .guess_file_type()
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot inspect audio format: {e}"),
        })?;
    let mut tagged = probe.read().map_err(|e| SonoraError::Parse {
        reason: format!("cannot read audio tags: {e}"),
    })?;
    if tagged.primary_tag().is_none() {
        let kind = tagged.primary_tag_type();
        tagged.insert_tag(Tag::new(kind));
    }
    let kinds: Vec<_> = tagged.tags().iter().map(Tag::tag_type).collect();
    if kinds.is_empty() {
        return Err(SonoraError::Parse {
            reason: "this file format does not support tags".to_string(),
        });
    }
    let prev_date = tagged
        .primary_tag()
        .or_else(|| tagged.first_tag())
        .and_then(|tag| tag.date())
        .filter(|date| date.year > 0)
        .map(|date| date.to_string())
        .unwrap_or_default();
    let date_changed = prev_date != tags.year;
    for kind in kinds {
        if let Some(tag) = tagged.tag_mut(kind) {
            apply_tags(tag, &tags, date_changed);
        }
    }
    let stacked = matches!(tagged.file_type(), FileType::Mpeg | FileType::Aac);
    let use_v23 = stacked && leads_with_id3v23(&mut file);
    file.seek(SeekFrom::Start(0))
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot rewind audio stream: {e}"),
        })?;
    let options = WriteOptions::default().use_id3v23(use_v23);
    tagged
        .save_to(&mut file, options)
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot save audio tags: {e}"),
        })?;
    if stacked {
        drop_stacked_id3v2(&mut file)?;
    }
    let _ = file.sync_all();
    Ok(())
}

fn apply_tags(tag: &mut Tag, tags: &AudioTags, date_changed: bool) {
    set(tag, ItemKey::TrackTitle, &tags.title);
    set_artists(tag, &tags.artists);
    set(tag, ItemKey::AlbumTitle, &tags.album);
    set_album_artists(tag, &tags.album_artists);
    set(tag, ItemKey::Genre, &tags.genre);
    set(tag, ItemKey::Composer, &tags.composer);
    set(tag, ItemKey::Publisher, &tags.publisher);
    set(tag, ItemKey::Isrc, &tags.isrc);
    set(tag, ItemKey::Comment, &tags.comment);
    set(tag, ItemKey::Lyrics, &tags.lyrics);
    counted(tag, ItemKey::TrackNumber, &tags.track_number);
    counted(tag, ItemKey::TrackTotal, &tags.track_total);
    counted(tag, ItemKey::DiscNumber, &tags.disc_number);
    counted(tag, ItemKey::DiscTotal, &tags.disc_total);
    if date_changed {
        set_date(tag, &tags.year);
    }
}

fn leads_with_id3v23(file: &mut File) -> bool {
    let mut header = [0u8; 4];
    file.seek(SeekFrom::Start(0)).is_ok()
        && file.read_exact(&mut header).is_ok()
        && header == *b"ID3\x03"
}

fn drop_stacked_id3v2(file: &mut File) -> Result<(), SonoraError> {
    file.seek(SeekFrom::Start(0))
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot seek after save: {e}"),
        })?;
    let mut bytes = Vec::new();
    file.read_to_end(&mut bytes)
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot verify saved tags: {e}"),
        })?;
    let Some(first) = id3v2_len(&bytes) else {
        return Ok(());
    };
    let mut end = first;
    while let Some(len) = bytes.get(end..).and_then(id3v2_len) {
        end += len;
    }
    if end == first {
        return Ok(());
    }
    let mut kept = Vec::with_capacity(bytes.len() - (end - first));
    kept.extend_from_slice(&bytes[..first]);
    kept.extend_from_slice(&bytes[end..]);
    file.seek(SeekFrom::Start(0))
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot rewind after cleanup: {e}"),
        })?;
    file.write_all(&kept).map_err(|e| SonoraError::Parse {
        reason: format!("cannot write cleaned tags: {e}"),
    })?;
    file.set_len(kept.len() as u64)
        .map_err(|e| SonoraError::Parse {
            reason: format!("cannot truncate cleaned file: {e}"),
        })?;
    Ok(())
}

fn id3v2_len(bytes: &[u8]) -> Option<usize> {
    let header = bytes.get(..10)?;
    if &header[..3] != b"ID3" || header[6..].iter().any(|byte| *byte >= 0x80) {
        return None;
    }
    let size = header[6..]
        .iter()
        .fold(0usize, |size, byte| (size << 7) | usize::from(*byte));
    let footer = if header[5] & 0x10 != 0 { 10 } else { 0 };
    Some(10 + size + footer).filter(|len| *len <= bytes.len())
}

fn set_date(tag: &mut Tag, value: &str) {
    let wanted = match value.trim().is_empty() {
        true => None,
        false => match parse_date(value) {
            Some(date) => Some(date),
            None => return,
        },
    };
    if wanted == tag.date().filter(|date| date.year > 0) {
        return;
    }
    match wanted {
        Some(date) => tag.set_date(date),
        None => tag.remove_date(),
    }
}

fn parse_date(value: &str) -> Option<Timestamp> {
    let value = value.trim();
    let date = value.parse::<Timestamp>().ok()?;
    let fits = |field: Option<u8>, range: RangeInclusive<u8>| {
        field.is_none_or(|field| range.contains(&field))
    };
    (date.year > 0
        && date.to_string() == value
        && fits(date.month, 1..=12)
        && fits(date.day, 1..=31)
        && fits(date.hour, 0..=23)
        && fits(date.minute, 0..=59)
        && fits(date.second, 0..=59))
    .then_some(date)
}

fn text(value: Option<Cow<'_, str>>) -> String {
    value
        .map(|value| value.trim().to_owned())
        .unwrap_or_default()
}

fn held(tag: &Tag, key: ItemKey) -> String {
    tag.get_string(key).map(str::to_owned).unwrap_or_default()
}

fn number(value: Option<u32>) -> String {
    value
        .filter(|value| *value > 0)
        .map(|value| value.to_string())
        .unwrap_or_default()
}

fn clean_multiple<'a>(values: impl Iterator<Item = &'a str>) -> Vec<String> {
    values
        .filter_map(|value| {
            let trimmed = value.trim();
            (!trimmed.is_empty()).then(|| trimmed.to_owned())
        })
        .collect()
}

fn one_or_many(tag: &Tag, field: ArtistField) -> Vec<String> {
    let (plural, single) = match field {
        ArtistField::Track => (ItemKey::TrackArtists, ItemKey::TrackArtist),
        ArtistField::Album => (ItemKey::AlbumArtists, ItemKey::AlbumArtist),
    };
    let names = clean_multiple(tag.get_strings(plural));
    if names.is_empty() {
        clean_multiple(tag.get_strings(single))
    } else {
        names
    }
}

fn set(tag: &mut Tag, key: ItemKey, value: &str) {
    let value = value.trim();
    if tag.get_string(key).map(str::trim) == Some(value) {
        return;
    }
    if value.is_empty() {
        tag.remove_key(key);
    } else {
        tag.insert_text(key, value.to_owned());
    }
}

fn set_artists(tag: &mut Tag, artists: &[String]) {
    if one_or_many(tag, ArtistField::Track) != cleaned_names(artists) {
        set_names(tag, [ItemKey::TrackArtist, ItemKey::TrackArtists], artists);
    }
}

fn set_album_artists(tag: &mut Tag, artists: &[String]) {
    if one_or_many(tag, ArtistField::Album) != cleaned_names(artists) {
        set_names(tag, [ItemKey::AlbumArtist, ItemKey::AlbumArtists], artists);
    }
}

fn set_names(tag: &mut Tag, keys: [ItemKey; 2], artists: &[String]) {
    for key in keys {
        tag.remove_key(key);
    }
    for name in cleaned_names(artists) {
        for key in keys {
            tag.push(TagItem::new(key, ItemValue::Text(name.clone())));
        }
    }
}

fn cleaned_names(artists: &[String]) -> Vec<String> {
    artists
        .iter()
        .map(|name| name.trim().to_owned())
        .filter(|name| !name.is_empty())
        .collect()
}

fn counted(tag: &mut Tag, key: ItemKey, value: &str) {
    match value.trim().parse::<u32>().ok().filter(|value| *value > 0) {
        Some(value) => set(tag, key, &value.to_string()),
        None => set(tag, key, ""),
    }
}

#[cfg(test)]
mod tests {
    use std::fs::OpenOptions;
    use std::os::unix::io::IntoRawFd as _;
    use std::time::{SystemTime, UNIX_EPOCH};

    use super::*;

    fn write_test_flac(path: &std::path::Path, comments: &[&str]) {
        let mut info = vec![0x10, 0x00, 0x10, 0x00, 0, 0, 0, 0, 0, 0];
        let packed: u64 = (44_100 << 44) | (1 << 41) | (15 << 36);
        info.extend_from_slice(&packed.to_be_bytes());
        info.extend_from_slice(&[0; 16]);

        let vendor = b"sonora";
        let mut block = Vec::new();
        block.extend_from_slice(&(vendor.len() as u32).to_le_bytes());
        block.extend_from_slice(vendor);
        block.extend_from_slice(&(comments.len() as u32).to_le_bytes());
        for comment in comments {
            block.extend_from_slice(&(comment.len() as u32).to_le_bytes());
            block.extend_from_slice(comment.as_bytes());
        }

        let mut bytes = b"fLaC".to_vec();
        bytes.push(0x00);
        bytes.extend_from_slice(&(info.len() as u32).to_be_bytes()[1..]);
        bytes.extend_from_slice(&info);
        bytes.push(0x84);
        bytes.extend_from_slice(&(block.len() as u32).to_be_bytes()[1..]);
        bytes.extend_from_slice(&block);
        std::fs::write(path, bytes).unwrap();
    }

    #[test]
    fn reads_and_writes_audio_tags_over_raw_fd() {
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let path = std::env::temp_dir().join(format!("sonora_tag_fd_test_{nanos}.flac"));
        write_test_flac(
            &path,
            &["TITLE=Old Title", "ARTIST=Old Artist", "DATE=2020-01-02"],
        );

        let ro_fd = File::open(&path).unwrap().into_raw_fd();
        let mut tags = read_audio_tags_fd_impl(ro_fd).unwrap();
        assert_eq!(tags.title, "Old Title");
        assert_eq!(tags.artists, vec!["Old Artist"]);
        assert_eq!(tags.year, "2020-01-02");

        let info_fd = File::open(&path).unwrap().into_raw_fd();
        let info = read_audio_file_info_fd_impl(info_fd).unwrap();
        assert_eq!(info.format, "FLAC");
        assert_eq!(info.sample_rate_hz, Some(44_100));
        assert_eq!(info.bit_depth, Some(16));
        assert_eq!(info.channels, Some(2));
        assert_eq!(info.tags.title, "Old Title");

        tags.title = "New Title".to_string();
        tags.artists = vec!["Artist A".to_string(), "Artist B".to_string()];
        tags.album = "New Album".to_string();
        tags.genre = "Electronic".to_string();
        let rw_fd = OpenOptions::new()
            .read(true)
            .write(true)
            .open(&path)
            .unwrap()
            .into_raw_fd();
        write_audio_tags_fd_impl(rw_fd, tags).unwrap();

        let ro_fd2 = File::open(&path).unwrap().into_raw_fd();
        let reread = read_audio_tags_fd_impl(ro_fd2).unwrap();
        assert_eq!(reread.title, "New Title");
        assert_eq!(reread.artists, vec!["Artist A", "Artist B"]);
        assert_eq!(reread.album, "New Album");
        assert_eq!(reread.genre, "Electronic");
        assert_eq!(reread.year, "2020-01-02");

        let _ = std::fs::remove_file(&path);
    }
}
