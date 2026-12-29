use std::sync::RwLock;
use std::sync::atomic::{AtomicBool, Ordering};

use base64::Engine as _;
use base64::engine::general_purpose::STANDARD as B64;
use ring::aead::{AES_256_GCM, Aad, LessSafeKey, NONCE_LEN, Nonce, UnboundKey};
use ring::rand::{SecureRandom as _, SystemRandom};
use rusqlite::{Connection, OptionalExtension as _, params};

const ENC_PREFIX: &str = "enc1:";

static STORAGE_KEY: RwLock<Option<[u8; 32]>> = RwLock::new(None);
static MIGRATED_ONCE: AtomicBool = AtomicBool::new(false);

pub(crate) fn set_key(key: &[u8]) -> bool {
    let Ok(arr): Result<[u8; 32], _> = key.try_into() else {
        return false;
    };
    let mut guard = STORAGE_KEY
        .write()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    *guard = Some(arr);
    true
}

fn current_key() -> Option<[u8; 32]> {
    *STORAGE_KEY
        .read()
        .unwrap_or_else(std::sync::PoisonError::into_inner)
}

fn seal_with_key(plaintext: &str, key: &[u8; 32]) -> Result<String, String> {
    let rng = SystemRandom::new();
    let mut nonce_bytes = [0u8; NONCE_LEN];
    rng.fill(&mut nonce_bytes)
        .map_err(|_| "failed to generate nonce".to_string())?;
    let unbound =
        UnboundKey::new(&AES_256_GCM, key).map_err(|_| "invalid encryption key".to_string())?;
    let aead = LessSafeKey::new(unbound);
    let mut in_out = plaintext.as_bytes().to_vec();
    aead.seal_in_place_append_tag(
        Nonce::assume_unique_for_key(nonce_bytes),
        Aad::empty(),
        &mut in_out,
    )
    .map_err(|_| "encryption failed".to_string())?;
    let mut combined = Vec::with_capacity(NONCE_LEN + in_out.len());
    combined.extend_from_slice(&nonce_bytes);
    combined.extend_from_slice(&in_out);
    Ok(format!("{ENC_PREFIX}{}", B64.encode(combined)))
}

fn open_with_key(stored: &str, key: Option<&[u8; 32]>) -> Option<(String, bool)> {
    if let Some(encoded) = stored.strip_prefix(ENC_PREFIX) {
        let key = key?;
        let mut raw = B64.decode(encoded).ok()?;
        if raw.len() < NONCE_LEN + AES_256_GCM.tag_len() {
            return None;
        }
        let nonce_bytes: [u8; NONCE_LEN] = raw[..NONCE_LEN].try_into().ok()?;
        let unbound = UnboundKey::new(&AES_256_GCM, key).ok()?;
        let aead = LessSafeKey::new(unbound);
        let plain = aead
            .open_in_place(
                Nonce::assume_unique_for_key(nonce_bytes),
                Aad::empty(),
                &mut raw[NONCE_LEN..],
            )
            .ok()?;
        let text = String::from_utf8(plain.to_vec()).ok()?;
        return Some((text, false));
    }
    Some((stored.to_string(), key.is_some()))
}

fn write_secret_with_key(
    conn: &Connection,
    state_key: &str,
    plaintext: &str,
    key: Option<&[u8; 32]>,
) -> Result<(), String> {
    let stored = match key {
        Some(k) => seal_with_key(plaintext, k)?,
        None => plaintext.to_string(),
    };
    conn.execute(
        "INSERT INTO app_state (key, value) VALUES (?1, ?2)
         ON CONFLICT(key) DO UPDATE SET value = excluded.value",
        params![state_key, stored],
    )
    .map_err(|e| format!("SQLite write error: {e}"))?;
    Ok(())
}

fn open_and_migrate_with_key(
    conn: &Connection,
    state_key: &str,
    raw: &str,
    key: Option<&[u8; 32]>,
) -> Option<String> {
    let (plaintext, needs_migration) = open_with_key(raw, key)?;
    if needs_migration && let Some(k) = key {
        if let Ok(sealed) = seal_with_key(&plaintext, k) {
            let _ = conn.execute(
                "INSERT INTO app_state (key, value) VALUES (?1, ?2)
                 ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                params![state_key, sealed],
            );
        }
    }
    Some(plaintext)
}

pub(crate) fn read_secret_state(conn: &Connection, state_key: &str) -> Option<String> {
    let raw: String = conn
        .query_row(
            "SELECT value FROM app_state WHERE key = ?1",
            params![state_key],
            |row| row.get(0),
        )
        .optional()
        .ok()
        .flatten()?;
    let key = current_key();
    open_and_migrate_with_key(conn, state_key, &raw, key.as_ref())
}

pub(crate) fn open_secret_row(conn: &Connection, state_key: &str, raw: &str) -> Option<String> {
    let key = current_key();
    open_and_migrate_with_key(conn, state_key, raw, key.as_ref())
}

pub(crate) fn write_secret_state(
    conn: &Connection,
    state_key: &str,
    plaintext: &str,
) -> Result<(), String> {
    let key = current_key();
    write_secret_with_key(conn, state_key, plaintext, key.as_ref())
}

pub(crate) fn seal_bytes(plaintext: &[u8]) -> Result<Vec<u8>, String> {
    let text = std::str::from_utf8(plaintext).map_err(|_| "invalid UTF-8 payload".to_string())?;
    let Some(key) = current_key() else {
        return Ok(plaintext.to_vec());
    };
    seal_with_key(text, &key).map(String::into_bytes)
}

pub(crate) fn open_bytes(stored: &[u8]) -> Result<Vec<u8>, String> {
    let text = std::str::from_utf8(stored).map_err(|_| "invalid UTF-8 payload".to_string())?;
    let key = current_key();
    let (plain, _) = open_with_key(text, key.as_ref())
        .ok_or_else(|| "cannot decrypt secret payload".to_string())?;
    Ok(plain.into_bytes())
}

fn migrate_plaintext_file_with_key(path: &std::path::Path, key: &[u8; 32]) {
    let Ok(raw) = std::fs::read_to_string(path) else {
        return;
    };
    if raw.starts_with(ENC_PREFIX) {
        return;
    }
    let Ok(sealed) = seal_with_key(&raw, key) else {
        return;
    };
    let Some(parent) = path.parent() else {
        return;
    };
    let _ = std::fs::create_dir_all(parent);
    let tmp = path.with_extension("json.tmp");
    let mut opts = std::fs::OpenOptions::new();
    opts.write(true).create(true).truncate(true);
    #[cfg(unix)]
    {
        use std::os::unix::fs::OpenOptionsExt as _;
        opts.mode(0o600);
    }
    if let Ok(mut file) = opts.open(&tmp) {
        use std::io::Write as _;
        if file.write_all(sealed.as_bytes()).is_ok() && file.sync_all().is_ok() {
            let _ = std::fs::rename(&tmp, path);
        } else {
            let _ = std::fs::remove_file(&tmp);
        }
    }
}

pub(crate) fn migrate_plaintext_secrets_once(
    conn: &Connection,
    extra_secret_files: &[std::path::PathBuf],
) {
    let Some(key) = current_key() else {
        return;
    };
    if MIGRATED_ONCE.swap(true, Ordering::AcqRel) {
        return;
    }
    let Ok(mut stmt) = conn.prepare(
        "SELECT key, value FROM app_state
         WHERE key LIKE 'provider_session:%'
            OR key LIKE 'provider_accounts:%'
            OR key LIKE 'scrobble_account:%'",
    ) else {
        return;
    };
    let rows: Vec<(String, String)> = match stmt.query_map([], |row| {
        Ok((row.get::<_, String>(0)?, row.get::<_, String>(1)?))
    }) {
        Ok(iter) => iter.flatten().collect(),
        Err(_) => return,
    };
    drop(stmt);
    for (k, v) in rows {
        if !v.starts_with(ENC_PREFIX) {
            let _ = open_and_migrate_with_key(conn, &k, &v, Some(&key));
        }
    }
    for path in extra_secret_files {
        migrate_plaintext_file_with_key(path, &key);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn seal_and_open_roundtrip_and_rejects_wrong_key() {
        let key = [0x42u8; 32];
        let wrong_key = [0x24u8; 32];
        let payload = r#"{"token":"super-secret-value"}"#;

        let sealed = seal_with_key(payload, &key).unwrap();
        assert!(sealed.starts_with(ENC_PREFIX));
        assert!(!sealed.contains("super-secret-value"));

        let (plain, needs_migration) = open_with_key(&sealed, Some(&key)).unwrap();
        assert_eq!(plain, payload);
        assert!(!needs_migration);

        assert!(open_with_key(&sealed, Some(&wrong_key)).is_none());
        assert!(open_with_key(&sealed, None).is_none());
    }

    #[test]
    fn legacy_plaintext_migrates_in_place_on_read() {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute(
            "CREATE TABLE app_state (key TEXT PRIMARY KEY, value TEXT NOT NULL)",
            [],
        )
        .unwrap();
        let legacy = r#"{"updated_at":1,"session":{"kind":"apple","user_token":"LegacyTok"}}"#;
        conn.execute(
            "INSERT INTO app_state (key, value) VALUES (?1, ?2)",
            params!["provider_session:apple", legacy],
        )
        .unwrap();

        let key = [0x99u8; 32];
        let read =
            open_and_migrate_with_key(&conn, "provider_session:apple", legacy, Some(&key)).unwrap();
        assert_eq!(read, legacy);

        let raw_after: String = conn
            .query_row(
                "SELECT value FROM app_state WHERE key = 'provider_session:apple'",
                [],
                |row| row.get(0),
            )
            .unwrap();
        assert!(raw_after.starts_with(ENC_PREFIX));
        assert!(!raw_after.contains("LegacyTok"));

        let read_again =
            open_and_migrate_with_key(&conn, "provider_session:apple", &raw_after, Some(&key))
                .unwrap();
        assert_eq!(read_again, legacy);
    }

    #[test]
    fn plaintext_secret_file_migrates_and_bytes_roundtrip() {
        let dir = std::env::temp_dir().join(format!(
            "sonora_secret_file_test_{}",
            std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .unwrap()
                .as_nanos()
        ));
        std::fs::create_dir_all(&dir).unwrap();
        let path = dir.join("spotify_oauth.json");
        let legacy = r#"{"refresh_token":"super-secret-oauth"}"#;
        std::fs::write(&path, legacy).unwrap();

        let key = [0x55u8; 32];
        let wrong_key = [0x11u8; 32];
        migrate_plaintext_file_with_key(&path, &key);

        let on_disk = std::fs::read_to_string(&path).unwrap();
        assert!(on_disk.starts_with(ENC_PREFIX));
        assert!(!on_disk.contains("super-secret-oauth"));

        let (plain, needs_migration) = open_with_key(&on_disk, Some(&key)).unwrap();
        assert_eq!(plain, legacy);
        assert!(!needs_migration);
        assert!(open_with_key(&on_disk, Some(&wrong_key)).is_none());
        assert!(open_with_key(&on_disk, None).is_none());

        let _ = std::fs::remove_dir_all(&dir);
    }
}
