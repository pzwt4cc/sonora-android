use std::path::PathBuf;

uniffi::setup_scaffolding!();

#[uniffi::export]
pub fn core_version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

#[uniffi::export]
pub fn check_storage(data_dir: String) -> String {
    let path = PathBuf::from(data_dir).join("state.sqlite");
    let db = storage::Database::at(path);
    match db.open() {
        Ok(conn) => {
            let info: Result<(String, i64), _> = conn.query_row(
                "SELECT sqlite_version(), (SELECT COUNT(*) FROM sqlite_master WHERE type = 'table')",
                [],
                |row| Ok((row.get(0)?, row.get(1)?)),
            );
            match info {
                Ok((sqlite_ver, tables)) => format!("SQLite {sqlite_ver} OK ({tables} tables)"),
                Err(err) => format!("Storage query error: {err}"),
            }
        }
        Err(err) => format!("Storage open error: {err:#}"),
    }
}
