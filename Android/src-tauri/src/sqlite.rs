use rusqlite::{params, Connection, Result};
use serde::Serialize;

#[derive(Serialize)]
pub struct StoredMessage {
    pub id: i64,
    pub sender: String,
    pub message: String,
    pub sent_at: String,
}

pub fn init_db(conn: &Connection) -> Result<()> {
    conn.execute(
        "CREATE TABLE IF NOT EXISTS messages (
            id INTEGER PRIMARY KEY,
            sender TEXT NOT NULL,
            message TEXT NOT NULL,
            sent_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now'))
        )",
        [],
    )?;
    Ok(())
}

pub fn insert_message(sender: &str, message: &str, conn: &Connection) -> Result<StoredMessage> {
    conn.execute(
        "INSERT INTO messages (sender, message) VALUES (?1, ?2)",
        params![sender, message],
    )?;

    conn.query_row(
        "SELECT id, sender, message, sent_at FROM messages WHERE id = ?1",
        [conn.last_insert_rowid()],
        |row| {
            Ok(StoredMessage {
                id: row.get(0)?,
                sender: row.get(1)?,
                message: row.get(2)?,
                sent_at: row.get(3)?,
            })
        },
    )
}

pub fn get_all_messages(conn: &Connection) -> Result<Vec<StoredMessage>> {
    let mut statement =
        conn.prepare("SELECT id, sender, message, sent_at FROM messages ORDER BY id ASC")?;
    let rows = statement.query_map([], |row| {
        Ok(StoredMessage {
            id: row.get(0)?,
            sender: row.get(1)?,
            message: row.get(2)?,
            sent_at: row.get(3)?,
        })
    })?;

    rows.collect()
}

pub fn delete_message(conn: &Connection, id: i64) -> Result<()> {
    conn.execute("DELETE FROM messages WHERE id = ?1", [id])?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::{get_all_messages, init_db, insert_message};
    use rusqlite::Connection;

    #[test]
    fn stores_and_loads_messages_in_order() {
        let conn = Connection::open_in_memory().expect("open in-memory database");
        init_db(&conn).expect("initialize schema");

        insert_message("Ada", "First message", &conn).expect("insert first message");
        insert_message("Lin", "Second message", &conn).expect("insert second message");

        let messages = get_all_messages(&conn).expect("load messages");
        assert_eq!(messages.len(), 2);
        assert_eq!(messages[0].sender, "Ada");
        assert_eq!(messages[0].message, "First message");
        assert_eq!(messages[1].sender, "Lin");
        assert_eq!(messages[1].message, "Second message");
        assert!(!messages[0].sent_at.is_empty());
    }
}
