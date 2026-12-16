mod sqlite;

use rusqlite::Connection;
use std::{fs, sync::Mutex};
use tauri::{Manager, State};

#[tauri::command]
fn get_messages(db: State<'_, Mutex<Connection>>) -> Result<Vec<sqlite::StoredMessage>, String> {
    let conn = db.lock().map_err(|error| error.to_string())?;
    sqlite::get_all_messages(&conn).map_err(|error| error.to_string())
}

#[tauri::command]
fn save_message(
    sender: String,
    message: String,
    db: State<'_, Mutex<Connection>>,
) -> Result<sqlite::StoredMessage, String> {
    if sender.trim().is_empty() || message.trim().is_empty() {
        return Err("Sender and message must not be empty".to_owned());
    }

    let conn = db.lock().map_err(|error| error.to_string())?;
    sqlite::insert_message(&sender, &message, &conn).map_err(|error| error.to_string())
}

#[tauri::command]
fn delete_message(id: i64, db: State<'_, Mutex<Connection>>) -> Result<(), String> {
    let conn = db.lock().map_err(|error| error.to_string())?;
    sqlite::delete_message(&conn, id).map_err(|error| error.to_string())
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .setup(|app| {
            if cfg!(debug_assertions) {
                app.handle().plugin(
                    tauri_plugin_log::Builder::default()
                        .level(log::LevelFilter::Info)
                        .build(),
                )?;
            }
            let app_data_dir = app.path().app_data_dir()?;
            fs::create_dir_all(&app_data_dir)?;
            let conn = Connection::open(app_data_dir.join("messages.sqlite3"))?;
            sqlite::init_db(&conn)?;
            app.manage(Mutex::new(conn));
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![get_messages, save_message, delete_message])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
