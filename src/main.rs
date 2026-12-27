#![cfg_attr(not(test), windows_subsystem = "windows")]

use std::collections::HashSet;
use std::env;
use std::fs;
use std::io::{self, Read, Write};
use std::net::{TcpListener, TcpStream};
use std::path::{Path, PathBuf};
use std::process::{Command, ExitCode};
use std::thread;
use std::time::{Duration, Instant};

// Embedded hardened 3-layer YouTube adblock + SponsorBlock + Anti-Pause + Floating UI script.
// Injected via Chrome DevTools Protocol (CDP) `Page.addScriptToEvaluateOnNewDocument`.
const CDP_ENGINE_JS: &str = include_str!("../extension/src/cdp_engine.js");

const BLOCKED_URL_PATTERNS: &[&str] = &[
    "*://*.doubleclick.net/*",
    "*://*.googlesyndication.com/*",
    "*://*.googleadservices.com/*",
    "*://*.youtube.com/pagead/*",
    "*://*.youtube.com/api/stats/ads*",
    "*://*.youtube.com/ptracking*",
    "*://*.youtube.com/get_midroll_info*",
    "*://*.youtube.com/youtubei/v1/player/ad_break*",
    "*://*.youtube.com/youtubei/v1/log_event*",
    "*://*.youtube.com/pcs/activeview*",
    "*://*.googlevideo.com/ptracking*",
    "*://*.googlevideo.com/initplayback*&oad=*",
    "*://*.googlevideo.com/videoplayback*&ctier=L*",
];

const DEFAULT_YT_URL: &str = "https://www.youtube.com/";

#[derive(Debug, PartialEq, Eq)]
struct LaunchConfig {
    url: String,
    has_explicit_url: bool,
    browser_override: Option<PathBuf>,
    check_only: bool,
    headless: bool,
}

fn parse_args<I: IntoIterator<Item = String>>(args: I) -> Result<LaunchConfig, String> {
    let mut cfg = LaunchConfig {
        url: DEFAULT_YT_URL.to_string(),
        has_explicit_url: false,
        browser_override: None,
        check_only: false,
        headless: false,
    };

    let mut iter = args.into_iter().skip(1);
    while let Some(arg) = iter.next() {
        match arg.as_str() {
            "--url" => {
                let val = iter
                    .next()
                    .ok_or_else(|| "Thiếu giá trị sau --url".to_string())?;
                validate_youtube_url(&val)?;
                cfg.url = val;
                cfg.has_explicit_url = true;
            }
            "--browser" => {
                let val = iter
                    .next()
                    .ok_or_else(|| "Thiếu đường dẫn sau --browser".to_string())?;
                cfg.browser_override = Some(PathBuf::from(val));
            }
            "--check" => cfg.check_only = true,
            "--headless" => cfg.headless = true,
            "--reset-ext" => {}
            other => {
                if other.starts_with("http://") || other.starts_with("https://") {
                    validate_youtube_url(other)?;
                    cfg.url = other.to_string();
                    cfg.has_explicit_url = true;
                } else {
                    return Err(format!("Tham số không hợp lệ: {}", other));
                }
            }
        }
    }
    Ok(cfg)
}

fn validate_youtube_url(url: &str) -> Result<(), String> {
    let lower = url.trim().to_ascii_lowercase();
    if !(lower.starts_with("https://www.youtube.com")
        || lower.starts_with("https://youtube.com")
        || lower.starts_with("https://m.youtube.com")
        || lower.starts_with("https://music.youtube.com")
        || lower.starts_with("https://youtu.be"))
    {
        return Err(format!(
            "URL phải thuộc miền YouTube (https://www.youtube.com/...), nhận được: {}",
            url
        ));
    }
    Ok(())
}

fn candidate_browser_paths() -> Vec<PathBuf> {
    let mut paths = Vec::new();
    let local_app_data = env::var("LOCALAPPDATA").unwrap_or_default();

    let fixed = [
        r"C:\Program Files\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
        r"C:\Program Files\Microsoft\Edge\Application\msedge.exe",
        r"C:\Program Files\BraveSoftware\Brave-Browser\Application\brave.exe",
        r"C:\Program Files (x86)\BraveSoftware\Brave-Browser\Application\brave.exe",
    ];
    for p in fixed {
        paths.push(PathBuf::from(p));
    }

    if !local_app_data.is_empty() {
        paths.push(PathBuf::from(&local_app_data).join(r"Google\Chrome\Application\chrome.exe"));
        paths.push(PathBuf::from(&local_app_data).join(r"Microsoft\Edge\Application\msedge.exe"));
        paths.push(
            PathBuf::from(&local_app_data)
                .join(r"BraveSoftware\Brave-Browser\Application\brave.exe"),
        );
    }

    paths
}

fn find_browser(override_path: Option<&Path>) -> Option<PathBuf> {
    if let Some(p) = override_path {
        if p.is_file() {
            return Some(p.to_path_buf());
        }
        return None;
    }
    candidate_browser_paths().into_iter().find(|p| p.is_file())
}

fn pick_free_local_port() -> io::Result<u16> {
    let listener = TcpListener::bind("127.0.0.1:0")?;
    Ok(listener.local_addr()?.port())
}

fn resolve_app_root() -> io::Result<PathBuf> {
    let exe = env::current_exe()?;
    let dir = exe
        .parent()
        .map(Path::to_path_buf)
        .unwrap_or_else(|| PathBuf::from("."));
    Ok(dir)
}

// Launch directly with `--app=<youtube_url>` and strict low-RAM Chrome flags
// so YouTube stays inside 1 clean App window with minimal processes & bounded memory.
fn build_browser_args(url: &str, profile_dir: &Path, debug_port: u16, headless: bool) -> Vec<String> {
    let mut args = vec![
        format!("--app={}", url),
        format!("--user-data-dir={}", profile_dir.display()),
        format!("--remote-debugging-port={}", debug_port),
        "--no-first-run".to_string(),
        "--no-default-browser-check".to_string(),
        "--disable-extensions".to_string(),
        "--disable-background-networking".to_string(),
        "--disable-component-update".to_string(),
        "--disable-sync".to_string(),
        "--disable-background-timer-throttling".to_string(),
        "--disable-renderer-backgrounding".to_string(),
        "--disable-backgrounding-occluded-windows".to_string(),
        "--autoplay-policy=no-user-gesture-required".to_string(),
        "--renderer-process-limit=3".to_string(),
        "--disk-cache-size=52428800".to_string(),
        "--media-cache-size=52428800".to_string(),
        "--js-flags=--max-old-space-size=512".to_string(),
    ];
    if headless {
        args.push("--headless=new".to_string());
    }
    args
}

// ---------------------------------------------------------------------------
// Minimal Pure-Rust JSON Escaping + CDP Target Discovery + RFC 6455 WebSocket
// ---------------------------------------------------------------------------
fn json_escape(s: &str) -> String {
    let mut out = String::with_capacity(s.len() + 16);
    out.push('"');
    for ch in s.chars() {
        match ch {
            '"' => out.push_str(r#"\""#),
            '\\' => out.push_str(r#"\\"#),
            '\n' => out.push_str(r#"\n"#),
            '\r' => out.push_str(r#"\r"#),
            '\t' => out.push_str(r#"\t"#),
            c if (c as u32) < 0x20 => {
                out.push_str(&format!(r#"\u{:04x}"#, c as u32));
            }
            c => out.push(c),
        }
    }
    out.push('"');
    out
}

#[derive(Debug, Clone, PartialEq, Eq)]
struct CdpTarget {
    id: String,
    target_type: String,
    url: String,
    ws_path: String,
}

fn extract_json_string_field(block: &str, key: &str) -> Option<String> {
    let needle = format!(r#""{}""#, key);
    let idx = block.find(&needle)?;
    let rest = &block[idx + needle.len()..];
    let colon = rest.find(':')?;
    let after_colon = rest[colon + 1..].trim_start();
    if !after_colon.starts_with('"') {
        return None;
    }
    let mut chars = after_colon[1..].chars();
    let mut val = String::new();
    while let Some(c) = chars.next() {
        if c == '\\' {
            if let Some(esc) = chars.next() {
                match esc {
                    '"' => val.push('"'),
                    '\\' => val.push('\\'),
                    '/' => val.push('/'),
                    'n' => val.push('\n'),
                    'r' => val.push('\r'),
                    't' => val.push('\t'),
                    other => val.push(other),
                }
            }
        } else if c == '"' {
            return Some(val);
        } else {
            val.push(c);
        }
    }
    None
}

fn parse_cdp_targets(json_body: &str) -> Vec<CdpTarget> {
    let mut out = Vec::new();
    for chunk in json_body.split('{').skip(1) {
        let block = chunk.split('}').next().unwrap_or("");
        let target_type = match extract_json_string_field(block, "type") {
            Some(t) => t,
            None => continue,
        };
        if target_type != "page" {
            continue;
        }
        let id = match extract_json_string_field(block, "id") {
            Some(v) => v,
            None => continue,
        };
        let ws_url = match extract_json_string_field(block, "webSocketDebuggerUrl") {
            Some(v) => v,
            None => continue,
        };
        let url = extract_json_string_field(block, "url").unwrap_or_default();
        if let Some(pos) = ws_url.find("/devtools/") {
            out.push(CdpTarget {
                id,
                target_type,
                url,
                ws_path: ws_url[pos..].to_string(),
            });
        }
    }
    out
}

fn http_get_local(port: u16, path: &str) -> io::Result<String> {
    let mut stream = TcpStream::connect(("127.0.0.1", port))?;
    stream.set_read_timeout(Some(Duration::from_secs(2)))?;
    stream.set_write_timeout(Some(Duration::from_secs(2)))?;
    let req = format!(
        "GET {} HTTP/1.1\r\nHost: 127.0.0.1:{}\r\nConnection: close\r\n\r\n",
        path, port
    );
    stream.write_all(req.as_bytes())?;
    let mut buf = String::new();
    let _ = stream.read_to_string(&mut buf);
    if let Some(idx) = buf.find("\r\n\r\n") {
        Ok(buf[idx + 4..].to_string())
    } else {
        Ok(buf)
    }
}

fn build_ws_text_frame(payload: &str) -> Vec<u8> {
    let bytes = payload.as_bytes();
    let len = bytes.len();
    let mut frame = Vec::with_capacity(len + 14);
    frame.push(0x81); // FIN + Text opcode
    if len <= 125 {
        frame.push(0x80 | (len as u8));
    } else if len <= 65535 {
        frame.push(0x80 | 126);
        frame.extend_from_slice(&(len as u16).to_be_bytes());
    } else {
        frame.push(0x80 | 127);
        frame.extend_from_slice(&(len as u64).to_be_bytes());
    }
    let mask = [0x37u8, 0xFAu8, 0x21u8, 0x3Du8];
    frame.extend_from_slice(&mask);
    for (i, b) in bytes.iter().enumerate() {
        frame.push(b ^ mask[i % 4]);
    }
    frame
}

struct CdpSession {
    stream: TcpStream,
    next_id: u32,
}

impl CdpSession {
    fn connect(port: u16, ws_path: &str) -> io::Result<Self> {
        let mut stream = TcpStream::connect(("127.0.0.1", port))?;
        stream.set_read_timeout(Some(Duration::from_millis(600)))?;
        stream.set_write_timeout(Some(Duration::from_secs(3)))?;
        let req = format!(
            "GET {} HTTP/1.1\r\n\
             Host: 127.0.0.1:{}\r\n\
             Upgrade: websocket\r\n\
             Connection: Upgrade\r\n\
             Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n\
             Sec-WebSocket-Version: 13\r\n\r\n",
            ws_path, port
        );
        stream.write_all(req.as_bytes())?;

        let mut header = Vec::new();
        let mut byte = [0u8; 1];
        while header.len() < 4096 {
            stream.read_exact(&mut byte)?;
            header.push(byte[0]);
            if header.ends_with(b"\r\n\r\n") {
                break;
            }
        }
        let hdr_str = String::from_utf8_lossy(&header);
        if !hdr_str.contains("101") {
            return Err(io::Error::new(
                io::ErrorKind::ConnectionRefused,
                format!(
                    "WebSocket handshake failed: {}",
                    hdr_str.lines().next().unwrap_or("")
                ),
            ));
        }
        let _ = stream.set_nonblocking(true);
        Ok(Self { stream, next_id: 1 })
    }

    fn send_cmd(&mut self, method: &str, params_json: &str) -> io::Result<u32> {
        let id = self.next_id;
        self.next_id += 1;
        let msg = format!(
            r#"{{"id":{},"method":{},"params":{}}}"#,
            id,
            json_escape(method),
            params_json
        );
        let frame = build_ws_text_frame(&msg);
        let _ = self.stream.set_nonblocking(false);
        let res = self.stream.write_all(&frame).and_then(|_| self.stream.flush());
        let _ = self.stream.set_nonblocking(true);
        res?;
        Ok(id)
    }

    // Drains incoming CDP events non-blockingly so TCP buffers never fill up over long sessions.
    fn drain_nonblocking(&mut self) -> bool {
        let mut tmp = [0u8; 8192];
        loop {
            match self.stream.read(&mut tmp) {
                Ok(0) => return false, // peer closed
                Ok(_) => continue,
                Err(ref e) if e.kind() == io::ErrorKind::WouldBlock => return true,
                Err(_) => return false,
            }
        }
    }
}

fn attach_adblock_to_target(
    port: u16,
    target: &CdpTarget,
    reload_if_youtube: bool,
) -> io::Result<CdpSession> {
    let mut sess = CdpSession::connect(port, &target.ws_path)?;

    // Layer 1: Native Chrome Network URL Blocker with ZERO RAM response buffering!
    // CRITICAL: Setting maxTotalBufferSize/maxResourceBufferSize/maxPostDataSize = 0
    // prevents Chrome DevTools from caching 1080p/4K video chunks in RAM (fixes OOM/RAM leak).
    sess.send_cmd(
        "Network.enable",
        r#"{"maxTotalBufferSize":0,"maxResourceBufferSize":0,"maxPostDataSize":0}"#,
    )?;
    let urls_json: Vec<String> = BLOCKED_URL_PATTERNS.iter().map(|u| json_escape(u)).collect();
    sess.send_cmd(
        "Network.setBlockedURLs",
        &format!(r#"{{"urls":[{}]}}"#, urls_json.join(",")),
    )?;

    // Layer 2 & 3: Inject Hardened Pruner + Cosmetic CSS + SSAI Skipper + SponsorBlock on every new doc
    sess.send_cmd("Page.enable", "{}")?;
    sess.send_cmd(
        "Page.addScriptToEvaluateOnNewDocument",
        &format!(r#"{{"source":{}}}"#, json_escape(CDP_ENGINE_JS)),
    )?;

    if reload_if_youtube && target.url.contains("youtube.com") {
        // Reload once right after attaching so byte-0 `ytInitialPlayerResponse` is pruned cleanly!
        sess.send_cmd("Page.reload", r#"{"ignoreCache":false}"#)?;
    } else if target.url.contains("youtube.com") {
        sess.send_cmd(
            "Runtime.evaluate",
            &format!(r#"{{"expression":{}}}"#, json_escape(CDP_ENGINE_JS)),
        )?;
    }

    let _ = sess.drain_nonblocking();
    Ok(sess)
}

fn try_reuse_existing_instance(profile_dir: &Path, cfg: &LaunchConfig) -> bool {
    let port_file = profile_dir.join("cdp.port");
    let raw = match fs::read_to_string(&port_file) {
        Ok(s) => s,
        Err(_) => return false,
    };
    let port: u16 = match raw.trim().parse() {
        Ok(p) if p > 0 => p,
        _ => return false,
    };
    let body = match http_get_local(port, "/json") {
        Ok(b) => b,
        Err(_) => {
            let _ = fs::remove_file(&port_file);
            return false;
        }
    };
    let targets = parse_cdp_targets(&body);
    let first = match targets.first() {
        Some(t) => t,
        None => return false,
    };
    if let Ok(mut sess) = CdpSession::connect(port, &first.ws_path) {
        let _ = sess.send_cmd("Page.bringToFront", "{}");
        if cfg.has_explicit_url {
            let _ = sess.send_cmd(
                "Page.navigate",
                &format!(r#"{{"url":{}}}"#, json_escape(&cfg.url)),
            );
        }
        let _ = sess.drain_nonblocking();
        return true;
    }
    false
}

fn write_log(app_root: &Path, msg: &str) {
    let log_path = app_root.join("yt-clean.log");
    let _ = fs::write(log_path, format!("{}\n", msg));
}

fn run() -> Result<(), String> {
    let cfg = parse_args(env::args())?;
    let app_root =
        resolve_app_root().map_err(|e| format!("Không xác định được thư mục chạy: {}", e))?;
    let profile_dir = app_root.join("profile");

    fs::create_dir_all(&profile_dir)
        .map_err(|e| format!("Không thể tạo thư mục profile tại {}: {}", profile_dir.display(), e))?;

    let browser = find_browser(cfg.browser_override.as_deref()).ok_or_else(|| {
        "Không tìm thấy trình duyệt Chrome / Edge / Brave trên máy. Hãy cài Chrome hoặc Edge hoặc truyền --browser <path>.".to_string()
    })?;

    if cfg.check_only {
        let summary = format!(
            "OK | mode=native-rust-cdp | browser={} | profile={} | blocked_rules={} | url={}",
            browser.display(),
            profile_dir.display(),
            BLOCKED_URL_PATTERNS.len(),
            cfg.url
        );
        write_log(&app_root, &summary);
        return Ok(());
    }

    // Single-Instance Guard: if YT Clean Pro is already open, focus it instead of opening a duplicate window!
    if !cfg.headless && try_reuse_existing_instance(&profile_dir, &cfg) {
        write_log(
            &app_root,
            &format!("REUSED_EXISTING | url={}", cfg.url),
        );
        return Ok(());
    }

    let debug_port = pick_free_local_port()
        .map_err(|e| format!("Không mở được cổng localhost cho CDP: {}", e))?;

    let args = build_browser_args(&cfg.url, &profile_dir, debug_port, cfg.headless);
    let mut child = Command::new(&browser)
        .args(&args)
        .spawn()
        .map_err(|e| format!("Không thể khởi chạy trình duyệt {}: {}", browser.display(), e))?;

    let port_file = profile_dir.join("cdp.port");
    if !cfg.headless {
        let _ = fs::write(&port_file, debug_port.to_string());
    }

    // Wait up to 12 seconds for Chrome CDP endpoint and attach to the initial YouTube App window
    let start = Instant::now();
    let mut attached_ids: HashSet<String> = HashSet::new();
    let mut active_sessions: Vec<CdpSession> = Vec::new();
    let mut initial_attached = false;

    while start.elapsed() < Duration::from_secs(12) {
        if let Ok(body) = http_get_local(debug_port, "/json") {
            let targets = parse_cdp_targets(&body);
            if let Some(first) = targets.first() {
                if let Ok(sess) = attach_adblock_to_target(debug_port, first, true) {
                    attached_ids.insert(first.id.clone());
                    active_sessions.push(sess);
                    initial_attached = true;
                    break;
                }
            }
        }
        thread::sleep(Duration::from_millis(100));
    }

    let summary = format!(
        "RUNNING | mode=native-rust-cdp | port={} | browser={} | attached={} | url={}",
        debug_port,
        browser.display(),
        initial_attached,
        cfg.url
    );
    write_log(&app_root, &summary);

    // Keep CDP sessions alive, drain incoming events non-blockingly, prune closed target IDs,
    // and poll lightly every 2000ms for near-0% idle CPU.
    let mut consecutive_failures = 0u32;
    loop {
        thread::sleep(Duration::from_millis(2000));
        active_sessions.retain_mut(|s| s.drain_nonblocking());

        match http_get_local(debug_port, "/json") {
            Ok(body) => {
                consecutive_failures = 0;
                let live_targets = parse_cdp_targets(&body);
                let live_id_set: HashSet<String> =
                    live_targets.iter().map(|t| t.id.clone()).collect();
                attached_ids.retain(|id| live_id_set.contains(id));

                for target in live_targets {
                    if !attached_ids.contains(&target.id) {
                        if let Ok(sess) = attach_adblock_to_target(debug_port, &target, false) {
                            attached_ids.insert(target.id.clone());
                            active_sessions.push(sess);
                        }
                    }
                }
            }
            Err(_) => {
                consecutive_failures += 1;
                let child_done = child.try_wait().map(|s| s.is_some()).unwrap_or(true);
                if child_done && consecutive_failures >= 3 {
                    break;
                }
            }
        }
    }

    if !cfg.headless {
        let _ = fs::remove_file(&port_file);
    }
    drop(active_sessions);
    Ok(())
}

fn main() -> ExitCode {
    match run() {
        Ok(()) => ExitCode::SUCCESS,
        Err(err) => {
            if let Ok(root) = resolve_app_root() {
                write_log(&root, &format!("ERROR: {}", err));
            }
            eprintln!("[YT Clean Pro] {}", err);
            ExitCode::FAILURE
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn validates_youtube_urls_only() {
        assert!(validate_youtube_url("https://www.youtube.com/").is_ok());
        assert!(validate_youtube_url("https://www.youtube.com/watch?v=dQw4w9WgXcQ").is_ok());
        assert!(validate_youtube_url("https://music.youtube.com/").is_ok());
        assert!(validate_youtube_url("https://youtu.be/abc123").is_ok());
        assert!(validate_youtube_url("https://evil.example.com/").is_err());
        assert!(validate_youtube_url("javascript:alert(1)").is_err());
    }

    #[test]
    fn parses_cli_flags_cleanly() {
        let cfg = parse_args(vec![
            "yt-clean-pro.exe".into(),
            "--url".into(),
            "https://music.youtube.com/".into(),
            "--check".into(),
        ])
        .unwrap();
        assert_eq!(cfg.url, "https://music.youtube.com/");
        assert!(cfg.has_explicit_url);
        assert!(cfg.check_only);
    }

    #[test]
    fn builds_cdp_app_mode_with_real_youtube_origin() {
        let args = build_browser_args(
            "https://www.youtube.com/",
            Path::new(r"D:\BP\yt-clean-rust\profile"),
            9222,
            false,
        );
        assert!(args.iter().any(|a| a == "--app=https://www.youtube.com/"));
        assert!(!args.iter().any(|a| a == "--app=about:blank"));
        assert!(args.iter().any(|a| a == "--remote-debugging-port=9222"));
        assert!(args.iter().any(|a| a == "--renderer-process-limit=3"));
        assert!(args.iter().any(|a| a == "--autoplay-policy=no-user-gesture-required"));
        assert!(args.iter().any(|a| a == "--disable-background-timer-throttling"));
        assert!(args.iter().any(|a| a == "--disable-extensions"));
    }

    #[test]
    fn escapes_json_strings_accurately() {
        assert_eq!(json_escape("a\"b\\c\nd"), "\"a\\\"b\\\\c\\nd\"");
    }

    #[test]
    fn parses_chrome_cdp_json_targets() {
        let sample = r#"[
          {"id":"AAA","type":"page","url":"https://www.youtube.com/","webSocketDebuggerUrl":"ws://127.0.0.1:9222/devtools/page/AAA"},
          {"id":"BBB","type":"service_worker","url":"https://www.youtube.com/sw.js","webSocketDebuggerUrl":"ws://127.0.0.1:9222/devtools/page/BBB"}
        ]"#;
        let targets = parse_cdp_targets(sample);
        assert_eq!(targets.len(), 1);
        assert_eq!(targets[0].id, "AAA");
        assert_eq!(targets[0].ws_path, "/devtools/page/AAA");
    }

    #[test]
    fn encodes_masked_rfc6455_text_frame() {
        let frame = build_ws_text_frame("hi");
        assert_eq!(frame[0], 0x81);
        assert_eq!(frame[1], 0x82);
        assert_eq!(frame.len(), 2 + 4 + 2);
    }
}
