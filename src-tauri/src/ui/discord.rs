use std::path::PathBuf;
use std::sync::{mpsc, OnceLock};
use std::time::{SystemTime, UNIX_EPOCH};

use discord_rich_presence::{activity, DiscordIpc, DiscordIpcClient};
use serde::{Deserialize, Serialize};

/// Set your Discord Application Client ID from https://discord.com/developers/applications
/// (or pass via the MOON_DISCORD_CLIENT_ID environment variable).
const DEFAULT_CLIENT_ID: &str = "1563834173268033597";

#[derive(Clone, Debug, PartialEq, Eq)]
enum RpcCmd {
    Idle,
    Playing {
        version: String,
        loader: String,
    },
    GameLive {
        details: String,
        state: String,
    },
}

#[derive(Debug, Clone, Serialize)]
struct DiscordNotifyPayload {
    id: u64,
    title: String,
    detail: String,
    unread: u32,
    ts: u64,
}

#[derive(Debug, Clone, Deserialize)]
struct GameRpcPayload {
    state: Option<String>,
    detail: Option<String>,
    dimension: Option<String>,
    version: Option<String>,
    ts: Option<u64>,
}

static RPC_TX: OnceLock<mpsc::Sender<RpcCmd>> = OnceLock::new();
static WATCHER_STARTED: OnceLock<()> = OnceLock::new();

fn client_id() -> Option<String> {
    if let Ok(env_id) = std::env::var("MOON_DISCORD_CLIENT_ID") {
        let trimmed = env_id.trim().to_string();
        if !trimmed.is_empty() {
            return Some(trimmed);
        }
    }
    let def = DEFAULT_CLIENT_ID.trim();
    if !def.is_empty() {
        Some(def.to_string())
    } else {
        None
    }
}

fn now_secs() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

fn now_millis() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as u64)
        .unwrap_or(0)
}

fn moon_file(name: &str) -> PathBuf {
    crate::paths::FluxPaths::root().join(name)
}

fn write_discord_notify(unread: u32, title: &str) {
    let detail = strip_discord_prefix_suffix(title);
    let ts = now_millis();
    let payload = DiscordNotifyPayload {
        id: ts,
        title: format!("Discord ({})", unread),
        detail,
        unread,
        ts,
    };
    let path = moon_file("discord_notify.json");
    if let Some(parent) = path.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    let tmp = path.with_extension("json.tmp");
    if let Ok(json) = serde_json::to_string(&payload) {
        if std::fs::write(&tmp, json).is_ok() {
            let _ = std::fs::rename(&tmp, &path);
        }
    }
}

fn strip_discord_prefix_suffix(title: &str) -> String {
    let mut s = title.trim();
    if s.starts_with('(') {
        if let Some(end) = s.find(')') {
            s = s[end + 1..].trim();
        }
    }
    if let Some(stripped) = s.strip_suffix(" - Discord") {
        s = stripped.trim();
    }
    if s.chars().count() > 30 {
        let truncated: String = s.chars().take(27).collect();
        format!("{}...", truncated)
    } else {
        s.to_string()
    }
}

fn parse_unread_count(title: &str) -> Option<u32> {
    let t = title.trim();
    if !t.starts_with('(') {
        return None;
    }
    let close = t.find(')')?;
    t[1..close].trim().parse::<u32>().ok()
}

#[cfg(windows)]
mod win_discord {
    use std::ffi::{c_void, OsString};
    use std::os::windows::ffi::OsStringExt;

    type Hwnd = *mut c_void;
    type Bool = i32;
    type Lparam = isize;
    type WndEnumProc = Option<unsafe extern "system" fn(Hwnd, Lparam) -> Bool>;

    extern "system" {
        fn EnumWindows(lp_enum_func: WndEnumProc, l_param: Lparam) -> Bool;
        fn GetWindowTextW(h_wnd: Hwnd, lp_string: *mut u16, n_max_count: i32) -> i32;
        fn GetWindowTextLengthW(h_wnd: Hwnd) -> i32;
        fn IsWindowVisible(h_wnd: Hwnd) -> Bool;
    }

    unsafe extern "system" fn enum_cb(hwnd: Hwnd, lparam: Lparam) -> Bool {
        if IsWindowVisible(hwnd) == 0 {
            return 1;
        }
        let len = GetWindowTextLengthW(hwnd);
        if len <= 0 || len > 512 {
            return 1;
        }
        let mut buf = vec![0u16; (len as usize) + 1];
        let copied = GetWindowTextW(hwnd, buf.as_mut_ptr(), len + 1);
        if copied <= 0 {
            return 1;
        }
        let title = OsString::from_wide(&buf[..copied as usize])
            .to_string_lossy()
            .to_string();
        if title == "Discord" || title.ends_with(" - Discord") {
            let out = &mut *(lparam as *mut Option<String>);
            *out = Some(title);
            return 0;
        }
        1
    }

    pub fn find_discord_title() -> Option<String> {
        let mut found: Option<String> = None;
        unsafe {
            EnumWindows(Some(enum_cb), (&mut found as *mut Option<String>) as Lparam);
        }
        found
    }
}

#[cfg(not(windows))]
mod win_discord {
    pub fn find_discord_title() -> Option<String> {
        None
    }
}

fn read_live_game_rpc() -> Option<RpcCmd> {
    let path = moon_file("game_rpc.json");
    let raw = std::fs::read_to_string(path).ok()?;
    let payload: GameRpcPayload = serde_json::from_str(&raw).ok()?;
    let ts = payload.ts?;
    if now_millis().saturating_sub(ts) > 15_000 {
        return None;
    }
    let version = payload.version.unwrap_or_else(|| "1.21.11".to_string());
    let detail_raw = payload.detail.unwrap_or_default();
    let dim = payload.dimension.unwrap_or_default();
    let (details, state) = match payload.state.as_deref() {
        Some("PLAYING_MP") => {
            let server = if detail_raw.is_empty() { "Multiplayer" } else { detail_raw.as_str() };
            (format!("Playing on {}", server), format!("Minecraft {} · Moon Client", version))
        }
        Some("PLAYING_SP") => {
            let sub = if dim.is_empty() {
                format!("Minecraft {} · Moon Client", version)
            } else {
                format!("Minecraft {} · {}", version, dim)
            };
            ("In Singleplayer".to_string(), sub)
        }
        _ => ("In Main Menu".to_string(), format!("Minecraft {} · Moon Client", version)),
    };
    Some(RpcCmd::GameLive { details, state })
}

fn apply_cmd(client: &mut DiscordIpcClient, cmd: &RpcCmd, session_start: i64) -> Result<(), Box<dyn std::error::Error>> {
    let ts = activity::Timestamps::new().start(session_start);
    let assets = activity::Assets::new()
        .large_image("moon_logo")
        .large_text("Moon Launcher · Winter Edition");
    let buttons = vec![activity::Button::new("Join Discord", "https://discord.gg/uuM3wkPrfS")];
    let state_line;
    let act = match cmd {
        RpcCmd::Idle => activity::Activity::new()
            .details("In Moon Launcher")
            .state(concat!("Winter Edition v", env!("CARGO_PKG_VERSION")))
            .timestamps(ts)
            .assets(assets)
            .buttons(buttons),
        RpcCmd::Playing { version, loader } => {
            state_line = format!("Minecraft {} · {}", version, loader);
            activity::Activity::new()
                .details("Enjoying Moon Client")
                .state(&state_line)
                .timestamps(ts)
                .assets(assets)
                .buttons(buttons)
        }
        RpcCmd::GameLive { details, state } => activity::Activity::new()
            .details(details)
            .state(state)
            .timestamps(ts)
            .assets(assets)
            .buttons(buttons),
    };
    client.set_activity(act)?;
    Ok(())
}

fn start_watchers() {
    WATCHER_STARTED.get_or_init(|| {
        std::thread::Builder::new()
            .name("moon-discord-watch".to_string())
            .spawn(|| {
                let mut last_unread: Option<u32> = None;
                let mut last_live_rpc: Option<RpcCmd> = None;
                let mut tick = 0u32;
                loop {
                    if let Some(title) = win_discord::find_discord_title() {
                        let unread = parse_unread_count(&title).unwrap_or(0);
                        match last_unread {
                            Some(prev) if unread > prev => {
                                write_discord_notify(unread, &title);
                            }
                            None if unread > 0 => {
                                // Emit initial unread snapshot on first detect so game can pick it up
                                write_discord_notify(unread, &title);
                            }
                            _ => {}
                        }
                        last_unread = Some(unread);
                    }

                    // Every ~3s sync live in-game Rich Presence from game_rpc.json
                    if tick % 2 == 0 {
                        let live = read_live_game_rpc();
                        if live != last_live_rpc {
                            if let Some(ref cmd) = live {
                                if let Some(tx) = RPC_TX.get() {
                                    let _ = tx.send(cmd.clone());
                                }
                            } else if last_live_rpc.is_some() {
                                set_idle();
                            }
                            last_live_rpc = live;
                        }
                    }

                    tick = tick.wrapping_add(1);
                    std::thread::sleep(std::time::Duration::from_millis(1500));
                }
            })
            .ok();
    });
}

pub fn init() {
    let Some(app_id) = client_id() else {
        return;
    };
    let tx = RPC_TX.get_or_init(|| {
        let (tx, rx) = mpsc::channel::<RpcCmd>();
        let session_start = now_secs();
        std::thread::spawn(move || {
            let mut client: Option<DiscordIpcClient> = None;
            let mut last_cmd = RpcCmd::Idle;
            loop {
                if client.is_none() {
                    let mut c = DiscordIpcClient::new(&app_id);
                    if c.connect().is_ok() {
                        let _ = apply_cmd(&mut c, &last_cmd, session_start);
                        client = Some(c);
                    }
                }
                match rx.recv_timeout(std::time::Duration::from_secs(10)) {
                    Ok(cmd) => {
                        if cmd == last_cmd {
                            continue;
                        }
                        last_cmd = cmd;
                        if let Some(c) = client.as_mut() {
                            if apply_cmd(c, &last_cmd, session_start).is_err() {
                                let _ = c.close();
                                client = None;
                            }
                        }
                    }
                    Err(mpsc::RecvTimeoutError::Timeout) => {}
                    Err(mpsc::RecvTimeoutError::Disconnected) => break,
                }
            }
        });
        tx
    });
    let _ = tx.send(RpcCmd::Idle);
    start_watchers();
}

pub fn set_idle() {
    if let Some(tx) = RPC_TX.get() {
        let _ = tx.send(RpcCmd::Idle);
    }
}

pub fn set_playing(_name: impl Into<String>, version: impl Into<String>, loader: impl Into<String>) {
    if let Some(tx) = RPC_TX.get() {
        let _ = tx.send(RpcCmd::Playing {
            version: version.into(),
            loader: loader.into(),
        });
    }
}
