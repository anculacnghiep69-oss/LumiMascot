# LumiMascot — Trợ lý Linh vật AI Android & Mạng lưới Linh vật Gia đình

Ứng dụng Android (**Kotlin + Jetpack Compose**) kết hợp **Gemini API Function Calling** và **Family Sync Backend (Node.js REST + WebSocket)** giúp tạo trợ lý ảo AI dạng linh vật sống động, hiển thị nổi trên màn hình điện thoại (`Floating Overlay`) và giao tiếp giữa các máy trong gia đình (Phụ huynh ↔ Con).

## Cấu trúc dự án
- `app/` — Ứng dụng Android (Kotlin + Jetpack Compose + OkHttp)
  - `overlay/MascotOverlayService.kt` — Dịch vụ hiển thị linh vật nổi kéo thả trên mọi ứng dụng.
  - `brain/GeminiClient.kt` & `brain/MascotBrain.kt` — Bộ não AI tích hợp **Gemini Function Calling** tự động nhận diện và gọi đúng Skill (có dự phòng offline).
  - `skills/` — Khung Skill mở rộng: `ReminderSkill`, `DeviceStatusSkill`, `EnsureLocationSkill`, `FamilyPingSkill`.
  - `network/FamilyRelayClient.kt` — Client WebSocket kết nối 2 linh vật gia đình thời gian thực.
- `backend/` — Server đồng bộ gia đình Node.js 22 thuần (không cần `npm install`)
  - `src/server.js` & `src/ws.js` — REST Pairing (`POST /api/families`, `POST /api/families/join`), phân quyền `PARENT`/`CHILD`, WebSocket `/ws`, hàng đợi offline & hook FCM Push.
  - `test/relay.test.js` — Bộ test end-to-end kiểm thử kịch bản máy Phụ huynh ↔ máy Con.
- `docs/ARCHITECTURE.md` — Tài liệu thiết kế kiến trúc chi tiết (sơ đồ hệ thống, giao thức JSON, ma trận quyền Android, ER Diagram).

## 1. Chạy Family Sync Backend & Test
```bash
cd backend
npm test   # Chạy kiểm thử end-to-end 2 linh vật
npm start  # Khởi động server tại http://0.0.0.0:8080
```

## 2. Chạy App Android (`LumiMascot`)
1. Mở thư mục gốc `LumiMascot` trong **Android Studio** (JDK 17+, Android SDK 35).
2. Cài app lên điện thoại hoặc máy ảo Android (Android 8.0+ / API 26+).
3. Bấm **Thả ra màn hình** → cấp quyền *Hiển thị trên ứng dụng khác* (`SYSTEM_ALERT_WINDOW`).
4. Bấm **Cài đặt AI** để nhập **Gemini API Key** (tùy chọn) và thông tin **Family Relay URL / Family ID / Device ID** để kết nối 2 điện thoại thật với nhau.
