use std::sync::atomic::{AtomicU64, Ordering};
use std::time::{SystemTime, UNIX_EPOCH};

use rusqlite::params;

const DESC_KEY_PREFIX: &str = "playlist_desc:";

#[derive(Clone, Debug, uniffi::Record)]
pub struct PlaylistRecord {
    pub id: String,
    pub name: String,
    pub description: String,
    pub cover_path: Option<String>,
    pub modified_at: i64,
    pub track_ids: Vec<String>,
}

static NEXT_SEQ: AtomicU64 = AtomicU64::new(1);

fn now_epoch_secs() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

fn next_playlist_id() -> String {
    let millis = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis())
        .unwrap_or(0);
    let seq = NEXT_SEQ.fetch_add(1, Ordering::Relaxed);
    format!("pl-{millis}-{seq}")
}

fn desc_key(playlist_id: &str) -> String {
    format!("{DESC_KEY_PREFIX}{playlist_id}")
}

pub(crate) fn get_playlists_impl(data_dir: &str) -> Vec<PlaylistRecord> {
    let Ok(conn) = crate::open_database(data_dir) else {
        return Vec::new();
    };
    let Ok(mut stmt) = conn.prepare(
        "SELECT id, name, modified_at FROM playlists ORDER BY modified_at DESC, name COLLATE NOCASE ASC",
    ) else {
        return Vec::new();
    };
    let Ok(mut track_stmt) = conn.prepare(
        "SELECT track_id FROM playlist_tracks WHERE playlist_id = ?1 ORDER BY position ASC",
    ) else {
        return Vec::new();
    };
    let Ok(mut cover_stmt) =
        conn.prepare("SELECT path FROM playlist_covers WHERE playlist_id = ?1")
    else {
        return Vec::new();
    };
    let Ok(mut desc_stmt) = conn.prepare("SELECT value FROM app_state WHERE key = ?1") else {
        return Vec::new();
    };

    let rows = stmt.query_map([], |row| {
        Ok((
            row.get::<_, String>(0)?,
            row.get::<_, String>(1)?,
            row.get::<_, i64>(2)?,
        ))
    });
    let Ok(rows) = rows else {
        return Vec::new();
    };

    let mut out = Vec::new();
    for row in rows.flatten() {
        let (id, name, modified_at) = row;
        let track_ids = track_stmt
            .query_map(params![&id], |r| r.get::<_, String>(0))
            .map(|iter| iter.flatten().collect())
            .unwrap_or_default();
        let cover_path = cover_stmt
            .query_row(params![&id], |r| r.get::<_, String>(0))
            .ok()
            .filter(|p| !p.trim().is_empty());
        let description = desc_stmt
            .query_row(params![desc_key(&id)], |r| r.get::<_, String>(0))
            .ok()
            .unwrap_or_default();
        out.push(PlaylistRecord {
            id,
            name,
            description,
            cover_path,
            modified_at,
            track_ids,
        });
    }
    out
}

pub(crate) fn create_playlist_impl(data_dir: &str, name: &str) -> Option<PlaylistRecord> {
    let trimmed = name.trim();
    if trimmed.is_empty() {
        return None;
    }
    let conn = crate::open_database(data_dir).ok()?;
    let id = next_playlist_id();
    let modified_at = now_epoch_secs();
    conn.execute(
        "INSERT INTO playlists (id, name, modified_at) VALUES (?1, ?2, ?3)",
        params![&id, trimmed, modified_at],
    )
    .ok()?;
    Some(PlaylistRecord {
        id,
        name: trimmed.to_string(),
        description: String::new(),
        cover_path: None,
        modified_at,
        track_ids: Vec::new(),
    })
}

pub(crate) fn update_playlist_details_impl(
    data_dir: &str,
    playlist_id: &str,
    name: &str,
    description: &str,
) -> bool {
    let trimmed_name = name.trim();
    if trimmed_name.is_empty() {
        return false;
    }
    let Ok(mut conn) = crate::open_database(data_dir) else {
        return false;
    };
    let Ok(tx) = conn.transaction() else {
        return false;
    };
    let updated = tx
        .execute(
            "UPDATE playlists SET name = ?1, modified_at = ?2 WHERE id = ?3",
            params![trimmed_name, now_epoch_secs(), playlist_id],
        )
        .unwrap_or(0);
    if updated == 0 {
        return false;
    }
    let trimmed_desc = description.trim();
    let key = desc_key(playlist_id);
    if trimmed_desc.is_empty() {
        let _ = tx.execute("DELETE FROM app_state WHERE key = ?1", params![&key]);
    } else {
        let _ = tx.execute(
            "INSERT INTO app_state (key, value) VALUES (?1, ?2) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
            params![&key, trimmed_desc],
        );
    }
    tx.commit().is_ok()
}

pub(crate) fn set_playlist_cover_impl(
    data_dir: &str,
    playlist_id: &str,
    cover_path: Option<&str>,
) -> bool {
    let Ok(mut conn) = crate::open_database(data_dir) else {
        return false;
    };
    let Ok(tx) = conn.transaction() else {
        return false;
    };
    let exists: bool = tx
        .query_row(
            "SELECT EXISTS(SELECT 1 FROM playlists WHERE id = ?1)",
            params![playlist_id],
            |row| row.get(0),
        )
        .unwrap_or(false);
    if !exists {
        return false;
    }
    match cover_path.map(str::trim).filter(|p| !p.is_empty()) {
        Some(path) => {
            if tx
                .execute(
                    "INSERT INTO playlist_covers (playlist_id, path) VALUES (?1, ?2) ON CONFLICT(playlist_id) DO UPDATE SET path = excluded.path",
                    params![playlist_id, path],
                )
                .is_err()
            {
                return false;
            }
        }
        None => {
            if tx
                .execute(
                    "DELETE FROM playlist_covers WHERE playlist_id = ?1",
                    params![playlist_id],
                )
                .is_err()
            {
                return false;
            }
        }
    }
    let _ = tx.execute(
        "UPDATE playlists SET modified_at = ?1 WHERE id = ?2",
        params![now_epoch_secs(), playlist_id],
    );
    tx.commit().is_ok()
}

pub(crate) fn delete_playlist_impl(data_dir: &str, playlist_id: &str) -> bool {
    let Ok(mut conn) = crate::open_database(data_dir) else {
        return false;
    };
    let Ok(tx) = conn.transaction() else {
        return false;
    };
    if tx
        .execute(
            "DELETE FROM playlist_tracks WHERE playlist_id = ?1",
            params![playlist_id],
        )
        .is_err()
    {
        return false;
    }
    let _ = tx.execute(
        "DELETE FROM playlist_covers WHERE playlist_id = ?1",
        params![playlist_id],
    );
    let _ = tx.execute(
        "DELETE FROM app_state WHERE key = ?1",
        params![desc_key(playlist_id)],
    );
    let deleted = tx
        .execute("DELETE FROM playlists WHERE id = ?1", params![playlist_id])
        .unwrap_or(0);
    tx.commit().is_ok() && deleted > 0
}

pub(crate) fn add_track_to_playlist_impl(
    data_dir: &str,
    playlist_id: &str,
    track_id: &str,
) -> bool {
    add_tracks_to_playlist_impl(data_dir, playlist_id, &[track_id.to_string()]) > 0
}

pub(crate) fn add_tracks_to_playlist_impl(
    data_dir: &str,
    playlist_id: &str,
    track_ids: &[String],
) -> u32 {
    if track_ids.is_empty() {
        return 0;
    }
    let Ok(mut conn) = crate::open_database(data_dir) else {
        return 0;
    };
    let Ok(tx) = conn.transaction() else {
        return 0;
    };
    let exists: bool = tx
        .query_row(
            "SELECT EXISTS(SELECT 1 FROM playlists WHERE id = ?1)",
            params![playlist_id],
            |row| row.get(0),
        )
        .unwrap_or(false);
    if !exists {
        return 0;
    }
    let mut next_pos: i64 = tx
        .query_row(
            "SELECT COALESCE(MAX(position) + 1, 0) FROM playlist_tracks WHERE playlist_id = ?1",
            params![playlist_id],
            |row| row.get(0),
        )
        .unwrap_or(0);
    let mut added = 0u32;
    for raw in track_ids {
        let tid = raw.trim();
        if tid.is_empty() {
            continue;
        }
        let inserted = tx
            .execute(
                "INSERT OR IGNORE INTO playlist_tracks (playlist_id, track_id, position) VALUES (?1, ?2, ?3)",
                params![playlist_id, tid, next_pos],
            )
            .unwrap_or(0);
        if inserted > 0 {
            next_pos += 1;
            added += 1;
        }
    }
    if added > 0 {
        let _ = tx.execute(
            "UPDATE playlists SET modified_at = ?1 WHERE id = ?2",
            params![now_epoch_secs(), playlist_id],
        );
    }
    if tx.commit().is_ok() { added } else { 0 }
}

pub(crate) fn remove_track_from_playlist_impl(
    data_dir: &str,
    playlist_id: &str,
    track_id: &str,
) -> bool {
    remove_tracks_from_playlist_impl(data_dir, playlist_id, &[track_id.to_string()]) > 0
}

pub(crate) fn remove_tracks_from_playlist_impl(
    data_dir: &str,
    playlist_id: &str,
    track_ids: &[String],
) -> u32 {
    if track_ids.is_empty() {
        return 0;
    }
    let Ok(mut conn) = crate::open_database(data_dir) else {
        return 0;
    };
    let Ok(tx) = conn.transaction() else {
        return 0;
    };
    let mut removed = 0u32;
    for tid in track_ids {
        let deleted = tx
            .execute(
                "DELETE FROM playlist_tracks WHERE playlist_id = ?1 AND track_id = ?2",
                params![playlist_id, tid],
            )
            .unwrap_or(0);
        removed += deleted as u32;
    }
    if removed > 0 {
        let _ = tx.execute(
            "UPDATE playlists SET modified_at = ?1 WHERE id = ?2",
            params![now_epoch_secs(), playlist_id],
        );
    }
    if tx.commit().is_ok() { removed } else { 0 }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;

    #[test]
    fn playlist_crud_roundtrip() {
        let dir = std::env::temp_dir().join(format!("sonora_ffi_pl_test_{}", next_playlist_id()));
        let dir_str = dir.to_string_lossy().to_string();

        assert!(create_playlist_impl(&dir_str, "   ").is_none());
        let pl = create_playlist_impl(&dir_str, " Late Night ").expect("create playlist");
        assert_eq!(pl.name, "Late Night");
        assert!(pl.description.is_empty());
        assert!(pl.cover_path.is_none());

        assert!(update_playlist_details_impl(
            &dir_str,
            &pl.id,
            "Midnight Drive",
            "Synthwave & chill"
        ));
        assert!(set_playlist_cover_impl(
            &dir_str,
            &pl.id,
            Some("/tmp/cover.jpg")
        ));

        assert!(add_track_to_playlist_impl(
            &dir_str,
            &pl.id,
            "content://media/1"
        ));
        assert!(!add_track_to_playlist_impl(
            &dir_str,
            &pl.id,
            "content://media/1"
        ));
        assert_eq!(
            add_tracks_to_playlist_impl(
                &dir_str,
                &pl.id,
                &[
                    "content://media/1".to_string(),
                    "content://media/2".to_string(),
                    "content://media/3".to_string(),
                ]
            ),
            2
        );

        let list = get_playlists_impl(&dir_str);
        assert_eq!(list.len(), 1);
        assert_eq!(list[0].name, "Midnight Drive");
        assert_eq!(list[0].description, "Synthwave & chill");
        assert_eq!(list[0].cover_path.as_deref(), Some("/tmp/cover.jpg"));
        assert_eq!(
            list[0].track_ids,
            vec![
                "content://media/1",
                "content://media/2",
                "content://media/3"
            ]
        );

        assert!(set_playlist_cover_impl(&dir_str, &pl.id, None));
        assert!(get_playlists_impl(&dir_str)[0].cover_path.is_none());

        assert_eq!(
            remove_tracks_from_playlist_impl(
                &dir_str,
                &pl.id,
                &[
                    "content://media/1".to_string(),
                    "content://media/3".to_string()
                ]
            ),
            2
        );
        assert_eq!(
            get_playlists_impl(&dir_str)[0].track_ids,
            vec!["content://media/2"]
        );

        assert!(delete_playlist_impl(&dir_str, &pl.id));
        assert!(get_playlists_impl(&dir_str).is_empty());

        let _ = fs::remove_dir_all(&dir);
    }
}
