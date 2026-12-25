//! Beam input helper for Windows.
//!
//! Electron can't stop a mouse click from reaching other apps, so this small program does it:
//! while the reaction wheel is held open it keeps the click, the scrolling and the movement to
//! itself. The cursor stays where it was, so nothing jumps around in the picture viewers see.
//!
//! It only ever looks at the mouse, and only while Beam asks it to. There is no keyboard hook:
//! it can check whether one given shortcut key is still held, nothing more.
//!
//! Commands come in on stdin, events go out on stdout as one JSON object per line. When stdin
//! closes (Beam quit or crashed) it exits, and Windows removes the hook.
#![windows_subsystem = "windows"]
#![allow(non_snake_case, non_camel_case_types, clippy::upper_case_acronyms)]

use std::ffi::c_void;
use std::io::{BufRead, Write};
use std::sync::atomic::{AtomicBool, AtomicI32, AtomicIsize, AtomicU32, AtomicU64, Ordering::SeqCst};
use std::sync::mpsc::{channel, Sender};
use std::sync::OnceLock;
use std::time::{Duration, Instant};

type HWND = isize;
#[repr(C)] #[derive(Clone, Copy, Default)] struct POINT { x: i32, y: i32 }
#[repr(C)] #[derive(Clone, Copy, Default, PartialEq)] struct RECT { l: i32, t: i32, r: i32, b: i32 }
#[repr(C)] struct MSLLHOOKSTRUCT { pt: POINT, data: u32, flags: u32, time: u32, extra: usize }
#[repr(C)] struct MSG { hwnd: HWND, msg: u32, w: usize, l: isize, time: u32, pt: POINT, private: u32 }
#[repr(C)] #[derive(Clone, Copy)] struct MOUSEINPUT { dx: i32, dy: i32, data: u32, flags: u32, time: u32, extra: usize }
#[repr(C)] #[derive(Clone, Copy)] struct KEYBDINPUT { vk: u16, scan: u16, flags: u32, time: u32, extra: usize }
#[repr(C)] #[derive(Clone, Copy)] union INPUTU { mi: MOUSEINPUT, ki: KEYBDINPUT }
#[repr(C)] #[derive(Clone, Copy)] struct INPUT { kind: u32, u: INPUTU }
#[repr(C)] struct LASTINPUTINFO { size: u32, time: u32 }

#[link(name = "user32")]
extern "system" {
    fn SetWindowsHookExW(id: i32, f: unsafe extern "system" fn(i32, usize, isize) -> isize, m: isize, thread: u32) -> isize;
    fn CallNextHookEx(h: isize, code: i32, w: usize, l: isize) -> isize;
    fn GetMessageW(m: *mut MSG, h: HWND, a: u32, b: u32) -> i32;
    fn GetAsyncKeyState(vk: i32) -> i16;
    fn GetCursorPos(p: *mut POINT) -> i32;
    fn SendInput(n: u32, i: *const INPUT, size: i32) -> u32;
    fn SetProcessDpiAwarenessContext(v: isize) -> i32;
    fn GetWindowThreadProcessId(h: HWND, pid: *mut u32) -> u32;
    fn IsIconic(h: HWND) -> i32;
    fn IsWindow(h: HWND) -> i32;
    fn GetForegroundWindow() -> HWND;
    fn SetForegroundWindow(h: HWND) -> i32;
    fn BringWindowToTop(h: HWND) -> i32;
    fn AttachThreadInput(a: u32, b: u32, on: i32) -> i32;
    fn GetWindowRect(h: HWND, r: *mut RECT) -> i32;
    fn GetLastInputInfo(i: *mut LASTINPUTINFO) -> i32;
}
#[link(name = "kernel32")]
extern "system" {
    fn GetModuleHandleW(n: *const u16) -> isize;
    fn GetCurrentThread() -> isize;
    fn GetCurrentThreadId() -> u32;
    fn SetThreadPriority(h: isize, p: i32) -> i32;
    fn GetTickCount() -> u32;
}
#[link(name = "dwmapi")]
extern "system" { fn DwmGetWindowAttribute(h: HWND, a: u32, p: *mut c_void, n: u32) -> i32; }

const MARK: usize = 0xBEA0; // stamped on input we send ourselves, so we never react to it
const VK_MASK: u16 = 0xE8; // a key no keyboard has
const MOVE: u32 = 0x200;
const WHEEL: u32 = 0x20A;
const HWHEEL: u32 = 0x20E;

/// Buttons: 1 left, 2 right, 3 middle, 4 back, 5 forward
fn button(msg: u32, data: u32) -> Option<(u32, bool)> {
    let x = if (data >> 16) == 1 { 4 } else { 5 };
    Some(match msg { 0x201 => (1, true), 0x202 => (1, false), 0x204 => (2, true), 0x205 => (2, false), 0x207 => (3, true), 0x208 => (3, false), 0x20B => (x, true), 0x20C => (x, false), _ => return None })
}

enum Ev { Line(String), Moved, Mask, Click(u32) }
static OUT: OnceLock<Sender<Ev>> = OnceLock::new();
fn send(e: Ev) { if let Some(o) = OUT.get() { let _ = o.send(e); } }
fn say(s: String) { send(Ev::Line(s)); }

static ON: AtomicBool = AtomicBool::new(false);
static WHEEL_AT: AtomicU32 = AtomicU32::new(0); // button | mods << 8
static CHAT_AT: AtomicU32 = AtomicU32::new(0);
static HELD: AtomicU32 = AtomicU32::new(0); // the button holding the wheel open
static EAT_UP: AtomicU32 = AtomicU32::new(0); // bit per button whose release we still have to swallow
static OX: AtomicI32 = AtomicI32::new(0); // where the cursor stands still
static OY: AtomicI32 = AtomicI32::new(0);
static DX: AtomicI32 = AtomicI32::new(0); // how far the hand has moved since
static DY: AtomicI32 = AtomicI32::new(0);
static MOVED: AtomicBool = AtomicBool::new(false);
static SINCE: AtomicU64 = AtomicU64::new(0);
static WATCH: AtomicIsize = AtomicIsize::new(0);
static T0: OnceLock<Instant> = OnceLock::new();
fn ms() -> u64 { T0.get_or_init(Instant::now).elapsed().as_millis() as u64 }

fn down(vk: i32) -> bool { unsafe { GetAsyncKeyState(vk) < 0 } }
/// 1 Ctrl, 2 Shift, 4 Alt, 8 Windows
fn mods() -> u32 { down(0x11) as u32 | (down(0x10) as u32) << 1 | (down(0x12) as u32) << 2 | ((down(0x5B) || down(0x5C)) as u32) << 3 }
fn is(at: u32, b: u32) -> bool { at != 0 && at & 0xFF == b && at >> 8 == mods() }

fn open(b: u32, p: POINT) {
    HELD.store(b, SeqCst);
    DX.store(0, SeqCst); DY.store(0, SeqCst);
    OX.store(p.x, SeqCst); OY.store(p.y, SeqCst);
    SINCE.store(ms(), SeqCst);
    say(format!(r#"{{"e":"wheel","s":"open","x":{},"y":{}}}"#, p.x, p.y));
}
fn moved(dx: i32, dy: i32) {
    DX.fetch_add(dx, SeqCst); DY.fetch_add(dy, SeqCst);
    if !MOVED.swap(true, SeqCst) { send(Ev::Moved); }
}

// Runs for every mouse event on the PC while it's on, so it only touches a few numbers.
// Anything slower happens on the writer thread.
unsafe extern "system" fn hook(code: i32, w: usize, l: isize) -> isize {
    if code < 0 { return CallNextHookEx(0, code, w, l); }
    let m = &*(l as *const MSLLHOOKSTRUCT);
    if m.extra == MARK { return CallNextHookEx(0, code, w, l); }
    let msg = w as u32;
    let held = HELD.load(SeqCst);
    if let Some((b, is_down)) = button(msg, m.data) {
        let bit = 1 << b;
        if !is_down && EAT_UP.fetch_and(!bit, SeqCst) & bit != 0 {
            if held == b {
                HELD.store(0, SeqCst);
                let far = DX.load(SeqCst).abs() + DY.load(SeqCst).abs() > 8;
                let quick = !far && ms() - SINCE.load(SeqCst) < 220 && WHEEL_AT.load(SeqCst) >> 8 == 0;
                say(format!(r#"{{"e":"wheel","s":"{}"}}"#, if quick { "cancel" } else { "close" }));
                if quick { send(Ev::Click(b)); } // a normal click on a button that also opens the wheel
            }
            return 1;
        }
        if is_down {
            if held != 0 {
                EAT_UP.fetch_or(bit, SeqCst);
                if b == 1 { say(r#"{"e":"wheel","s":"fire"}"#.into()); }
                return 1;
            }
            if ON.load(SeqCst) {
                let wheel = WHEEL_AT.load(SeqCst);
                if is(wheel, b) {
                    EAT_UP.fetch_or(bit, SeqCst);
                    let mut p = m.pt;
                    GetCursorPos(&mut p);
                    open(b, p);
                    if wheel >> 8 & 0b1100 != 0 { send(Ev::Mask); }
                    return 1;
                }
                if is(CHAT_AT.load(SeqCst), b) {
                    EAT_UP.fetch_or(bit, SeqCst);
                    if CHAT_AT.load(SeqCst) >> 8 & 0b1100 != 0 { send(Ev::Mask); }
                    say(r#"{"e":"chat"}"#.into());
                    return 1;
                }
            }
        }
    } else if held != 0 {
        if msg == MOVE { moved(m.pt.x - OX.load(SeqCst), m.pt.y - OY.load(SeqCst)); return 1; }
        if msg == WHEEL || msg == HWHEEL {
            say(format!(r#"{{"e":"wheel","s":"page","d":{}}}"#, if (m.data >> 16) as i16 > 0 { -1 } else { 1 }));
            return 1;
        }
    }
    CallNextHookEx(0, code, w, l)
}

fn key(vk: u16, up: bool) -> INPUT { INPUT { kind: 1, u: INPUTU { ki: KEYBDINPUT { vk, scan: 0, flags: if up { 2 } else { 0 }, time: 0, extra: MARK } } } }
fn mouse(flags: u32, data: u32) -> INPUT { INPUT { kind: 0, u: INPUTU { mi: MOUSEINPUT { dx: 0, dy: 0, data, flags, time: 0, extra: MARK } } } }
fn inject(i: &[INPUT]) { unsafe { SendInput(i.len() as u32, i.as_ptr(), std::mem::size_of::<INPUT>() as i32); } }
/// Letting go of Alt on its own opens an app's menu bar. A key in between stops that.
fn mask() { inject(&[key(VK_MASK, false), key(VK_MASK, true)]); }
fn click(b: u32) {
    let (d, u, x) = match b { 1 => (2, 4, 0), 2 => (8, 16, 0), 3 => (0x20, 0x40, 0), 4 => (0x80, 0x100, 1), _ => (0x80, 0x100, 2) };
    inject(&[mouse(d, x), mouse(u, x)]);
}

fn rect(h: HWND) -> Option<(RECT, bool)> {
    unsafe {
        if IsWindow(h) == 0 { return None; }
        let mut r = RECT::default();
        // The visible frame, without the invisible border Windows adds for resizing
        if DwmGetWindowAttribute(h, 9, &mut r as *mut _ as *mut c_void, 16) != 0 { GetWindowRect(h, &mut r); }
        Some((r, IsIconic(h) != 0))
    }
}
fn focus(h: HWND) {
    unsafe {
        let (fg, me) = (GetForegroundWindow(), GetCurrentThreadId());
        if fg == h || IsWindow(h) == 0 { return; }
        let mut how = 1;
        mask(); // Windows lets the app that was last "used" move the focus
        SetForegroundWindow(h);
        if GetForegroundWindow() != h {
            how = 2;
            let other = GetWindowThreadProcessId(fg, std::ptr::null_mut());
            AttachThreadInput(me, other, 1);
            BringWindowToTop(h);
            SetForegroundWindow(h);
            AttachThreadInput(me, other, 0);
        }
        say(format!(r#"{{"e":"focused","hwnd":{h},"from":{fg},"how":{how},"ok":{}}}"#, GetForegroundWindow() == h));
    }
}

fn command(line: &str) {
    let mut a = line.split_whitespace();
    let cmd = a.next().unwrap_or("");
    let n: Vec<i64> = a.clone().filter_map(|x| x.parse().ok()).collect();
    let g = |i: usize| n.get(i).copied().unwrap_or(0);
    match cmd {
        "on" => ON.store(true, SeqCst),
        "off" => {
            ON.store(false, SeqCst);
            if HELD.swap(0, SeqCst) != 0 { say(r#"{"e":"wheel","s":"cancel"}"#.into()); }
        }
        "wheel" => WHEEL_AT.store(g(0) as u32 | (g(1) as u32) << 8, SeqCst),
        "chat" => CHAT_AT.store(g(0) as u32 | (g(1) as u32) << 8, SeqCst),
        "mask" => mask(),
        // Tells when one shortcut key is let go (for push to talk)
        "release" => {
            let (vk, id) = (g(0) as i32, g(1));
            std::thread::spawn(move || {
                let t = Instant::now();
                while down(vk) && t.elapsed() < Duration::from_secs(600) { std::thread::sleep(Duration::from_millis(12)); }
                say(format!(r#"{{"e":"release","id":{id}}}"#));
            });
        }
        "watch" => WATCH.store(g(0) as isize, SeqCst),
        "pid" => {
            let mut pid = 0;
            unsafe { GetWindowThreadProcessId(g(0) as isize, &mut pid); }
            say(format!(r#"{{"e":"pid","hwnd":{},"pid":{pid}}}"#, g(0)));
        }
        "fg" => say(format!(r#"{{"e":"fg","hwnd":{}}}"#, unsafe { GetForegroundWindow() })),
        "focus" => focus(g(0) as isize),
        "idle" => {
            let mut i = LASTINPUTINFO { size: 8, time: 0 };
            let ms = unsafe { GetLastInputInfo(&mut i); GetTickCount().wrapping_sub(i.time) };
            say(format!(r#"{{"e":"idle","ms":{ms}}}"#));
        }
        // Pretend input, for tests: goes through the same path without touching the real mouse
        "sim" => match line.split_whitespace().nth(1).unwrap_or("") {
            "open" => open(2, POINT { x: g(0) as i32, y: g(1) as i32 }),
            "move" => moved(g(0) as i32, g(1) as i32),
            "close" => { HELD.store(0, SeqCst); say(r#"{"e":"wheel","s":"close"}"#.into()); }
            "fire" => say(r#"{"e":"wheel","s":"fire"}"#.into()),
            "page" => say(format!(r#"{{"e":"wheel","s":"page","d":{}}}"#, g(0))),
            _ => {}
        },
        _ => {}
    }
}

fn main() {
    ms();
    unsafe { SetProcessDpiAwarenessContext(-4); }
    let (tx, rx) = channel();
    let _ = OUT.set(tx);

    // Writer: the only thread that may ever wait on Beam
    std::thread::spawn(move || {
        let mut out = std::io::stdout();
        for e in rx {
            let line = match e {
                Ev::Line(s) => s,
                Ev::Moved => {
                    MOVED.store(false, SeqCst);
                    format!(r#"{{"e":"wheel","s":"move","x":{},"y":{}}}"#, DX.load(SeqCst), DY.load(SeqCst))
                }
                Ev::Mask => { mask(); continue; }
                Ev::Click(b) => { click(b); continue; }
            };
            let is_move = line.contains(r#""move""#);
            if out.write_all(line.as_bytes()).and_then(|_| out.write_all(b"\n")).and_then(|_| out.flush()).is_err() { std::process::exit(0); }
            if is_move { std::thread::sleep(Duration::from_millis(5)); } // about 200 updates a second is plenty
        }
    });

    // The mouse hook needs a thread of its own that's always ready to answer
    std::thread::spawn(|| unsafe {
        SetThreadPriority(GetCurrentThread(), 15);
        let h = SetWindowsHookExW(14, hook, GetModuleHandleW(std::ptr::null()), 0);
        say(format!(r#"{{"e":"ready","ok":{}}}"#, h != 0));
        let mut m: MSG = std::mem::zeroed();
        while GetMessageW(&mut m, 0, 0, 0) > 0 {}
    });

    // Where a shared window is, so drawings land in the right spot
    std::thread::spawn(|| {
        let mut last = (0, RECT::default(), false);
        loop {
            std::thread::sleep(Duration::from_millis(if WATCH.load(SeqCst) == 0 { 200 } else { 60 }));
            let h = WATCH.load(SeqCst);
            if h == 0 { last.0 = 0; continue; }
            let Some((r, min)) = rect(h) else { continue };
            if last != (h, r, min) {
                last = (h, r, min);
                say(format!(r#"{{"e":"rect","hwnd":{h},"x":{},"y":{},"w":{},"h":{},"min":{min}}}"#, r.l, r.t, r.r - r.l, r.b - r.t));
            }
        }
    });

    for line in std::io::stdin().lock().lines() {
        match line { Ok(l) => command(l.trim()), Err(_) => break }
    }
    std::process::exit(0);
}
