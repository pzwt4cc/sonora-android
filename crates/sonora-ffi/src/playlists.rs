use std::sync::atomic::{AtomicU64, Ordering};
use std::time::{SystemTime, UNIX_EPOCH};

use rusqlite::params;

#[derive(Clone, Debug, uniffi::Record)]
pub struct PlaylistRecord {
    pub id: String,
    pub name: String,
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
        out.push(PlaylistRecord {
            id,
            name,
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
        modified_at,
        track_ids: Vec::new(),
    })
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
    if track_id.trim().is_empty() {
        return false;
    }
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
    let next_pos: i64 = tx
        .query_row(
            "SELECT COALESCE(MAX(position) + 1, 0) FROM playlist_tracks WHERE playlist_id = ?1",
            params![playlist_id],
            |row| row.get(0),
        )
        .unwrap_or(0);
    let inserted = tx
        .execute(
            "INSERT OR IGNORE INTO playlist_tracks (playlist_id, track_id, position) VALUES (?1, ?2, ?3)",
            params![playlist_id, track_id, next_pos],
        )
        .unwrap_or(0);
    if inserted > 0 {
        let _ = tx.execute(
            "UPDATE playlists SET modified_at = ?1 WHERE id = ?2",
            params![now_epoch_secs(), playlist_id],
        );
    }
    tx.commit().is_ok() && inserted > 0
}

pub(crate) fn remove_track_from_playlist_impl(
    data_dir: &str,
    playlist_id: &str,
    track_id: &str,
) -> bool {
    let Ok(mut conn) = crate::open_database(data_dir) else {
        return false;
    };
    let Ok(tx) = conn.transaction() else {
        return false;
    };
    let deleted = tx
        .execute(
            "DELETE FROM playlist_tracks WHERE playlist_id = ?1 AND track_id = ?2",
            params![playlist_id, track_id],
        )
        .unwrap_or(0);
    if deleted > 0 {
        let _ = tx.execute(
            "UPDATE playlists SET modified_at = ?1 WHERE id = ?2",
            params![now_epoch_secs(), playlist_id],
        );
    }
    tx.commit().is_ok() && deleted > 0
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

        assert!(add_track_to_playlist_impl(&dir_str, &pl.id, "content://media/1"));
        assert!(!add_track_to_playlist_impl(&dir_str, &pl.id, "content://media/1"));
        assert!(add_track_to_playlist_impl(&dir_str, &pl.id, "content://media/2"));

        let list = get_playlists_impl(&dir_str);
        assert_eq!(list.len(), 1);
        assert_eq!(list[0].track_ids, vec!["content://media/1", "content://media/2"]);

        assert!(remove_track_from_playlist_impl(&dir_str, &pl.id, "content://media/1"));
        assert_eq!(get_playlists_impl(&dir_str)[0].track_ids, vec!["content://media/2"]);

        assert!(delete_playlist_impl(&dir_str, &pl.id));
        assert!(get_playlists_impl(&dir_str).is_empty());

        let _ = fs::remove_dir_all(&dir);
    }
}
