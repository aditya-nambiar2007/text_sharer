mod sqlite;

use rusqlite::Connection;
#[cfg(not(windows))]
use std::net::UdpSocket;
use std::{fs, net::IpAddr, sync::Mutex};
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

#[cfg(windows)]
#[tauri::command]
fn get_local_ipv4() -> Result<String, String> {
    let adapters = ipconfig::get_adapters().map_err(|error| error.to_string())?;
    adapters
        .iter()
        .filter(|adapter| {
            adapter.if_type() == ipconfig::IfType::Ieee80211
                && adapter.oper_status() == ipconfig::OperStatus::IfOperStatusUp
        })
        .flat_map(|adapter| adapter.ip_addresses())
        .find_map(|address| match address {
            IpAddr::V4(ip) if !ip.is_loopback() && !ip.is_unspecified() => Some(ip.to_string()),
            _ => None,
        })
        .ok_or_else(|| "No active wireless LAN IPv4 interface was found".to_owned())
}

#[cfg(not(windows))]
#[tauri::command]
fn get_local_ipv4() -> Result<String, String> {
    let socket = UdpSocket::bind("0.0.0.0:0").map_err(|error| error.to_string())?;
    // UDP connect selects the active IPv4 route without sending a packet.
    socket
        .connect("192.0.2.1:80")
        .map_err(|error| error.to_string())?;

    match socket.local_addr().map_err(|error| error.to_string())?.ip() {
        IpAddr::V4(ip) if !ip.is_loopback() && !ip.is_unspecified() => Ok(ip.to_string()),
        _ => Err("No active IPv4 network interface was found".to_owned()),
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_shell::init())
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
        .invoke_handler(tauri::generate_handler![
            get_messages,
            save_message,
            delete_message,
            get_local_ipv4
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
