# YT Clean Pro (Rust Desktop YouTube Ad-Free Engine)

Ứng dụng Desktop Windows gọn nhẹ viết bằng **Rust thuần `std` (0 crate ngoài)** giúp xem YouTube & YouTube Music không quảng cáo trên Chrome / Edge / Brave mà vẫn **đăng nhập tài khoản Google 100% chính chủ**.

## Tính năng chính
- **Kiến trúc Native Rust CDP:** Kết nối trực tiếp Chrome DevTools Protocol qua localhost WebSocket — hoạt động ổn định trên Chrome 137–158+, Edge, Brave mà không phụ thuộc `--load-extension`.
- **Chặn quảng cáo 3 lớp:**
  1. Tầng mạng gốc (`Network.setBlockedURLs` — 12 nhóm URL quảng cáo & telemetry).
  2. Lọc JSON tại `Page.addScriptToEvaluateOnNewDocument` (`adPlacements`, `playerAds`, `adSlots`, `enforcementMessageViewModel`, quảng cáo trang chủ `ytInitialData`).
  3. Ẩn banner DOM + Smart Fallback Skipper + **SponsorBlock** + **Chống tự dừng nhạc** + **Tùy chọn ẩn Shorts** + nút nổi điều khiển `YT Clean`.
- **Single-Instance & Profile tách biệt:** Lưu phiên đăng nhập Google riêng trong `profile/`, không mở cửa sổ trùng lặp.

## Tự build từ mã nguồn
```bash
cargo test
node tests/test_extension.mjs
cargo build --release
```
File chạy nằm tại `target/release/yt-clean-pro.exe`.
