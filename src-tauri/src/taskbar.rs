#[cfg(windows)]
mod imp {
    use std::ffi::c_void;
    use std::sync::atomic::{AtomicBool, AtomicU32, AtomicUsize, Ordering};
    use std::sync::OnceLock;

    use tauri::{AppHandle, Manager};
    use windows::core::w;
    use windows::Win32::Foundation::{HWND, LPARAM, LRESULT, WPARAM};
    use windows::Win32::Graphics::Gdi::{
        CreateBitmap, CreateDIBSection, DeleteObject, BITMAPINFO, BITMAPINFOHEADER, BI_RGB,
        DIB_RGB_COLORS, HBITMAP,
    };
    use windows::Win32::System::Com::{
        CoCreateInstance, CoInitializeEx, CLSCTX_INPROC_SERVER, COINIT_APARTMENTTHREADED,
    };
    use windows::Win32::UI::Shell::{
        DefSubclassProc, ITaskbarList3, RemoveWindowSubclass, SetWindowSubclass, TaskbarList,
        THBF_ENABLED, THBN_CLICKED, THB_FLAGS, THB_ICON, THB_TOOLTIP, THUMBBUTTON,
    };
    use windows::Win32::UI::WindowsAndMessaging::{
        CreateIconIndirect, RegisterWindowMessageW, HICON, ICONINFO, WM_COMMAND, WM_DESTROY,
    };

    use crate::audio::AudioCommand;
    use crate::AppState;

    const SUBCLASS_ID: usize = 0x4858_5649; // "HXVI"
    const BTN_PREV: u32 = 1001;
    const BTN_PLAY_PAUSE: u32 = 1002;
    const BTN_NEXT: u32 = 1003;

    static APP_HANDLE: OnceLock<AppHandle> = OnceLock::new();
    static MAIN_HWND: AtomicUsize = AtomicUsize::new(0);
    static TASKBAR_CREATED_MSG: AtomicU32 = AtomicU32::new(0);
    static BUTTONS_ADDED: AtomicBool = AtomicBool::new(false);
    static CURRENT_PLAYING: AtomicBool = AtomicBool::new(false);

    static ICON_PREV: AtomicUsize = AtomicUsize::new(0);
    static ICON_PLAY: AtomicUsize = AtomicUsize::new(0);
    static ICON_PAUSE: AtomicUsize = AtomicUsize::new(0);
    static ICON_NEXT: AtomicUsize = AtomicUsize::new(0);

    #[derive(Clone, Copy)]
    enum GlyphKind {
        Prev,
        Play,
        Pause,
        Next,
    }

    fn copy_tooltip(buf: &mut [u16; 260], text: &str) {
        buf.fill(0);
        for (i, ch) in text.encode_utf16().take(259).enumerate() {
            buf[i] = ch;
        }
    }

    /// Generates a crisp 24x24 white RGBA HICON in memory for Windows taskbar hover buttons.
    fn create_transport_icon(kind: GlyphKind) -> Option<HICON> {
        const SIZE: i32 = 24;
        let mut pixels = vec![0u8; (SIZE * SIZE * 4) as usize];

        fn set_px(pixels: &mut [u8], x: i32, y: i32, alpha: u8) {
            if x < 0 || y < 0 || x >= SIZE || y >= SIZE {
                return;
            }
            // Top-down DIB (negative biHeight) in premultiplied BGRA
            let idx = ((y * SIZE + x) * 4) as usize;
            pixels[idx] = alpha;     // B
            pixels[idx + 1] = alpha; // G
            pixels[idx + 2] = alpha; // R
            pixels[idx + 3] = alpha; // A
        }

        fn fill_rect(pixels: &mut [u8], x0: i32, y0: i32, x1: i32, y1: i32) {
            for y in y0..y1 {
                for x in x0..x1 {
                    set_px(pixels, x, y, 255);
                }
            }
        }

        match kind {
            GlyphKind::Play => {
                // Crisp right-pointing triangle centered in 24x24
                for y in 4..20 {
                    let dy = (y as f32 - 11.5).abs();
                    let span = (12.0 * (1.0 - dy / 8.0)).round() as i32;
                    for x in 7..(7 + span.max(0)) {
                        set_px(&mut pixels, x, y, 255);
                    }
                }
            }
            GlyphKind::Pause => {
                fill_rect(&mut pixels, 6, 5, 10, 19);
                fill_rect(&mut pixels, 14, 5, 18, 19);
            }
            GlyphKind::Prev => {
                // Left vertical bar + left-pointing triangle
                fill_rect(&mut pixels, 5, 6, 8, 18);
                for y in 6..18 {
                    let dy = (y as f32 - 11.5).abs();
                    let span = (9.5 * (1.0 - dy / 6.2)).round() as i32;
                    let x_start = (18 - span.max(0)).max(9);
                    for x in x_start..19 {
                        set_px(&mut pixels, x, y, 255);
                    }
                }
            }
            GlyphKind::Next => {
                // Right-pointing triangle + right vertical bar
                for y in 6..18 {
                    let dy = (y as f32 - 11.5).abs();
                    let span = (9.5 * (1.0 - dy / 6.2)).round() as i32;
                    let x_end = (5 + span.max(0)).min(15);
                    for x in 5..x_end {
                        set_px(&mut pixels, x, y, 255);
                    }
                }
                fill_rect(&mut pixels, 16, 6, 19, 18);
            }
        }

        unsafe {
            let bmi = BITMAPINFO {
                bmiHeader: BITMAPINFOHEADER {
                    biSize: std::mem::size_of::<BITMAPINFOHEADER>() as u32,
                    biWidth: SIZE,
                    biHeight: -SIZE, // top-down DIB
                    biPlanes: 1,
                    biBitCount: 32,
                    biCompression: BI_RGB.0,
                    ..Default::default()
                },
                ..Default::default()
            };

            let mut bits: *mut c_void = std::ptr::null_mut();
            let color_bmp: HBITMAP =
                CreateDIBSection(None, &bmi, DIB_RGB_COLORS, &mut bits, None, 0).ok()?;
            if bits.is_null() {
                let _ = DeleteObject(color_bmp.into());
                return None;
            }
            std::ptr::copy_nonoverlapping(pixels.as_ptr(), bits as *mut u8, pixels.len());

            let mask_bmp: HBITMAP = CreateBitmap(SIZE, SIZE, 1, 1, None);
            let info = ICONINFO {
                fIcon: true.into(),
                xHotspot: 0,
                yHotspot: 0,
                hbmMask: mask_bmp,
                hbmColor: color_bmp,
            };
            let icon = CreateIconIndirect(&info).ok();
            let _ = DeleteObject(color_bmp.into());
            let _ = DeleteObject(mask_bmp.into());
            icon
        }
    }

    fn ensure_icons() {
        if ICON_PREV.load(Ordering::Acquire) != 0 {
            return;
        }
        if let Some(h) = create_transport_icon(GlyphKind::Prev) {
            ICON_PREV.store(h.0 as usize, Ordering::Release);
        }
        if let Some(h) = create_transport_icon(GlyphKind::Play) {
            ICON_PLAY.store(h.0 as usize, Ordering::Release);
        }
        if let Some(h) = create_transport_icon(GlyphKind::Pause) {
            ICON_PAUSE.store(h.0 as usize, Ordering::Release);
        }
        if let Some(h) = create_transport_icon(GlyphKind::Next) {
            ICON_NEXT.store(h.0 as usize, Ordering::Release);
        }
    }

    fn load_icon(slot: &AtomicUsize) -> HICON {
        HICON(slot.load(Ordering::Acquire) as *mut c_void)
    }

    fn make_buttons(is_playing: bool) -> [THUMBBUTTON; 3] {
        ensure_icons();

        let mut prev = THUMBBUTTON {
            dwMask: THB_ICON | THB_TOOLTIP | THB_FLAGS,
            iId: BTN_PREV,
            hIcon: load_icon(&ICON_PREV),
            dwFlags: THBF_ENABLED,
            ..Default::default()
        };
        copy_tooltip(&mut prev.szTip, "Previous");

        let mut play_pause = THUMBBUTTON {
            dwMask: THB_ICON | THB_TOOLTIP | THB_FLAGS,
            iId: BTN_PLAY_PAUSE,
            hIcon: if is_playing {
                load_icon(&ICON_PAUSE)
            } else {
                load_icon(&ICON_PLAY)
            },
            dwFlags: THBF_ENABLED,
            ..Default::default()
        };
        copy_tooltip(
            &mut play_pause.szTip,
            if is_playing { "Pause" } else { "Play" },
        );

        let mut next = THUMBBUTTON {
            dwMask: THB_ICON | THB_TOOLTIP | THB_FLAGS,
            iId: BTN_NEXT,
            hIcon: load_icon(&ICON_NEXT),
            dwFlags: THBF_ENABLED,
            ..Default::default()
        };
        copy_tooltip(&mut next.szTip, "Next");

        [prev, play_pause, next]
    }

    fn apply_taskbar_buttons(hwnd: HWND, force_add: bool) {
        unsafe {
            let _ = CoInitializeEx(None, COINIT_APARTMENTTHREADED);
            let Ok(taskbar) = CoCreateInstance::<_, ITaskbarList3>(
                &TaskbarList,
                None,
                CLSCTX_INPROC_SERVER,
            ) else {
                return;
            };
            if taskbar.HrInit().is_err() {
                return;
            }
            let buttons = make_buttons(CURRENT_PLAYING.load(Ordering::Acquire));
            if force_add || !BUTTONS_ADDED.load(Ordering::Acquire) {
                if taskbar.ThumbBarAddButtons(hwnd, &buttons).is_ok() {
                    BUTTONS_ADDED.store(true, Ordering::Release);
                } else {
                    let _ = taskbar.ThumbBarUpdateButtons(hwnd, &buttons);
                }
            } else {
                let _ = taskbar.ThumbBarUpdateButtons(hwnd, &buttons);
            }
        }
    }

    unsafe extern "system" fn subclass_proc(
        hwnd: HWND,
        msg: u32,
        wparam: WPARAM,
        lparam: LPARAM,
        _uid_subclass: usize,
        _dw_ref_data: usize,
    ) -> LRESULT {
        let created_msg = TASKBAR_CREATED_MSG.load(Ordering::Acquire);
        if created_msg != 0 && msg == created_msg {
            BUTTONS_ADDED.store(false, Ordering::Release);
            apply_taskbar_buttons(hwnd, true);
        } else if msg == WM_COMMAND {
            let hiword = ((wparam.0 >> 16) & 0xFFFF) as u32;
            let loword = (wparam.0 & 0xFFFF) as u32;
            if hiword == THBN_CLICKED {
                if let Some(app) = APP_HANDLE.get() {
                    if let Some(state) = app.try_state::<AppState>() {
                        match loword {
                            BTN_PREV => {
                                let _ = state.audio.send(AudioCommand::Previous);
                            }
                            BTN_PLAY_PAUSE => {
                                let _ = state.audio.send(AudioCommand::PlayPause);
                            }
                            BTN_NEXT => {
                                let _ = state.audio.send(AudioCommand::Next);
                            }
                            _ => {}
                        }
                    }
                }
                return LRESULT(0);
            }
        } else if msg == WM_DESTROY {
            let _ = RemoveWindowSubclass(hwnd, Some(subclass_proc), SUBCLASS_ID);
        }

        DefSubclassProc(hwnd, msg, wparam, lparam)
    }

    pub fn init(app: &AppHandle) {
        let _ = APP_HANDLE.set(app.clone());
        let Some(window) = app.get_webview_window("main") else {
            return;
        };
        let Ok(raw_hwnd) = window.hwnd() else {
            return;
        };
        let hwnd_usize = raw_hwnd.0 as usize;
        MAIN_HWND.store(hwnd_usize, Ordering::Release);

        let app_clone = app.clone();
        let _ = app_clone.run_on_main_thread(move || unsafe {
            let hwnd = HWND(hwnd_usize as *mut c_void);
            let msg = RegisterWindowMessageW(w!("TaskbarButtonCreated"));
            TASKBAR_CREATED_MSG.store(msg, Ordering::Release);
            let _ = SetWindowSubclass(hwnd, Some(subclass_proc), SUBCLASS_ID, 0);
            apply_taskbar_buttons(hwnd, true);
        });
    }

    pub fn update_play_state(app: &AppHandle, is_playing: bool) {
        CURRENT_PLAYING.store(is_playing, Ordering::Release);
        let hwnd_usize = MAIN_HWND.load(Ordering::Acquire);
        if hwnd_usize == 0 {
            return;
        }
        let _ = app.run_on_main_thread(move || {
            let hwnd = HWND(hwnd_usize as *mut c_void);
            apply_taskbar_buttons(hwnd, false);
        });
    }
}

#[cfg(windows)]
pub use imp::{init, update_play_state};

#[cfg(not(windows))]
pub fn init(_app: &tauri::AppHandle) {}

#[cfg(not(windows))]
pub fn update_play_state(_app: &tauri::AppHandle, _is_playing: bool) {}
