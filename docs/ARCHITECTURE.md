# Tài liệu Thiết kế Kiến trúc — LumiMascot (Trợ lý Linh vật AI Android)

Tài liệu này mô tả kiến trúc kỹ thuật cho **LumiMascot**: trợ lý ảo AI dạng linh vật sống động hiển thị nổi trên màn hình điện thoại Android, có khả năng tương tác, nhắc công việc, thực thi tác vụ hệ thống qua khung **Skill mở rộng**, và kết nối giữa các linh vật trong cùng một gia đình (ví dụ: máy Phụ huynh ↔ máy Con).

---

## 1. Sơ đồ Kiến trúc Tổng thể

Hệ thống được tách thành **4 lớp độc lập** trên thiết bị Android kết nối với **Family Sync Backend** để giao tiếp giữa các linh vật:

```mermaid
flowchart TD
    subgraph PhoneA["Điện thoại Android (Máy Phụ huynh / Cá nhân)"]
        UI["1. Mascot UI & Floating Overlay\n(WindowManager + Compose Canvas)"]
        Brain["2. AI Agent Brain\n(Intent Parser / LLM Tool Calling)"]
        Skills["3. Extensible Skill Registry\n(Reminder, Location, Battery, Family...)"]
        Bridge["4. Android Device Bridge\n(AlarmManager, Location, DevicePolicy)"]
        LocalDB[("Local Storage\n(DataStore / Room)")]

        UI <--> Brain
        Brain <--> Skills
        Skills <--> Bridge
        Skills <--> LocalDB
    end

    subgraph Cloud["Family Sync Cloud (Backend)"]
        Auth["Family Pairing & RBAC\n(Parent / Child Roles)"]
        Relay["Command Relay\n(WebSocket + FCM High-Priority Push)"]
        CloudDB[("Family DB\n(Families, Devices, Command Logs)")]

        Auth <--> Relay
        Relay <--> CloudDB
    end

    subgraph PhoneB["Điện thoại Android (Máy Con)"]
        MascotB["LumiMascot Client\n(Overlay + Skill Executor)"]
    end

    Skills <-->|"MascotCommand / Ack"| Relay
    Relay <-->|"FCM Wake-up + Command"| MascotB
```

### Vai trò từng lớp
1. **Mascot UI & Floating Overlay**: Dịch vụ chạy nền (`ForegroundService`) gắn trực tiếp một `ComposeView` vào `WindowManager` (`TYPE_APPLICATION_OVERLAY`), giúp linh vật đi lại, chớp mắt, đổi cảm xúc, kéo thả tự do và bật bong bóng chat nhanh trên mọi ứng dụng.
2. **AI Agent Brain**: Phân tích yêu cầu tự nhiên từ người dùng (hoặc kết nối LLM như Gemini Function Calling), ánh xạ sang đúng `MascotSkill` kèm tham số.
3. **Extensible Skill Registry**: Danh bạ các kỹ năng (Plugin). Mỗi tính năng mới trong tương lai chỉ cần triển khai interface `MascotSkill` và đăng ký vào `SkillRegistry`.
4. **Android Device Bridge**: Tầng giao tiếp trực tiếp với API hệ điều hành Android (báo thức, nhắc lịch, trạng thái pin, định vị, hoặc `DevicePolicyManager` nếu ở chế độ quản lý thiết bị con).

---

## 2. Giao thức Kết nối 2 Linh vật (Mascot-to-Mascot Protocol)

### 2.1. Luồng hoạt động — Ví dụ: Bố/Mẹ yêu cầu bật định vị trên máy Con

```mermaid
sequenceDiagram
    participant Parent as "Phụ huynh (Máy A)"
    participant MascotA as "Linh vật Máy A"
    participant Server as "Family Relay + FCM"
    participant MascotB as "Linh vật Máy B (Con)"
    participant OS_B as "Android OS (Máy B)"

    Parent->>MascotA: "Kiểm tra định vị máy bé Bo"
    MascotA->>Server: MascotCommand(type=ENSURE_LOCATION_ON, target=device_bo)
    Server->>Server: Xác thực FamilyId + Quyền PARENT -> CHILD
    Server->>MascotB: FCM High-Priority Push (đánh thức dịch vụ)
    MascotB->>OS_B: Kiểm tra LocationManager.isLocationEnabled

    alt Định vị đã bật
        MascotB->>OS_B: Lấy tọa độ hiện tại
        MascotB->>Server: MascotCommandAck(status=SUCCESS, lat, lng)
    else Định vị đang tắt — Chế độ Device Owner (Parental Control)
        MascotB->>OS_B: DevicePolicyManager.setLocationEnabled(true)
        MascotB->>OS_B: Lấy tọa độ hiện tại
        MascotB->>Server: MascotCommandAck(status=SUCCESS, autoEnabled=true, lat, lng)
    else Định vị đang tắt — Chế độ App Chuẩn (Standard Android)
        MascotB->>MascotB: Hiện linh vật + thông báo thân thiện
        MascotB->>OS_B: Mở hộp thoại bật GPS 1 chạm (LocationSettingsRequest)
        Note over MascotB,OS_B: Con chạm "Bật" (1 chạm)
        MascotB->>Server: MascotCommandAck(status=USER_PROMPTED / SUCCESS)
    end

    Server->>MascotA: Trả kết quả phản hồi
    MascotA->>Parent: Hiện bong bóng trạng thái & vị trí
```

### 2.2. Định dạng gói tin giao tiếp (JSON Schema)

**Lệnh gửi đi (`MascotCommand`)**:
```json
{
  "commandId": "cmd_9f8a7b6c",
  "familyId": "fam_nguyen_01",
  "fromDeviceId": "dev_parent_01",
  "toDeviceId": "dev_child_01",
  "senderRole": "PARENT",
  "skillId": "device.location.ensure_enabled",
  "payload": {
    "reason": "Mẹ muốn biết con đang ở đâu cho yên tâm nhé!",
    "returnCoordinates": true,
    "allowSilentIfManaged": true
  },
  "createdAtEpochMs": 1766742000000,
  "expiresAtEpochMs": 1766742300000
}
```

**Phản hồi (`MascotCommandAck`)**:
```json
{
  "commandId": "cmd_9f8a7b6c",
  "fromDeviceId": "dev_child_01",
  "status": "PROMPTED_ONE_TAP",
  "message": "Linh vật đã hiện hộp thoại bật định vị 1 chạm trên máy con.",
  "data": {
    "locationEnabled": false,
    "batteryPercent": 74
  },
  "respondedAtEpochMs": 1766742004200
}
```

> [!IMPORTANT]
> **Nguyên tắc An toàn & Minh bạch (Family Trust)**:
> - Hai máy chỉ kết nối được khi đã ghép đôi qua **Family Pairing Code / QR** do Phụ huynh tạo.
> - Mọi lệnh từ xa đều có `expiresAtEpochMs` (tránh lệnh cũ chạy trễ) và được ghi vào lịch sử kiểm toán (`command_logs`).
> - Trên Android chuẩn, ứng dụng **không** lách cơ chế bảo mật hệ điều hành; chỉ tự động bật công tắc GPS khi thiết bị con được cấu hình **Device Owner / Parental Control** hợp lệ.

---

## 3. Thiết kế Khung Skill Mở rộng (Extensible Skill System)

Để sau này bạn có thể thêm bất kỳ tác vụ nào mà không sửa kiến trúc lõi, mọi tính năng đều tuân theo một hợp đồng chung `MascotSkill`:

| Thành phần | Mô tả |
| :--- | :--- |
| `id` | Mã định danh duy nhất (VD: `reminder.create`, `device.battery`, `family.location.request`) |
| `displayName` | Tên hiển thị cho người dùng |
| `triggers` | Từ khóa / mô tả ngữ nghĩa để AI hoặc Rule Router nhận diện |
| `requiredPermissions` | Danh sách quyền Android cần kiểm tra trước khi chạy |
| `execute(context, params)` | Hàm thực thi bất đồng bộ (`suspend`), trả về `SkillResult` kèm biểu cảm linh vật (`MascotMood`) |

### Các Skill cài sẵn trong khung dự án khởi tạo:
1. **`reminder.create`**: Đặt lịch nhắc công việc (tích hợp `AlarmManager` + Notification).
2. **`device.status`**: Kiểm tra nhanh trạng thái pin, kết nối và tình trạng định vị (GPS) trên máy.
3. **`device.location.ensure`**: Kiểm tra GPS; nếu đang tắt, kích hoạt luồng bật định vị (Device Owner hoặc mở hộp thoại/cài đặt 1 chạm).
4. **`family.mascot.ping`**: Gửi lệnh mẫu từ Linh vật Máy Phụ huynh sang Linh vật Máy Con (kèm chế độ mô phỏng cục bộ để test ngay trên 1 máy).

---

## 4. Ma trận Quyền Android (Permissions Matrix)

| Quyền Android | Mục đích | Cách xin quyền | Ghi chú quan trọng |
| :--- | :--- | :--- | :--- |
| `SYSTEM_ALERT_WINDOW` | Hiển thị linh vật nổi đè lên mọi màn hình | Mở `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` | Bắt buộc để linh vật "sinh hoạt" ngoài app |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE` | Giữ linh vật sống ổn định khi thoát app | Khai báo trong Manifest + hiện thông báo gọn trên thanh trạng thái | Yêu cầu bắt buộc từ Android 14+ |
| `POST_NOTIFICATIONS` | Hiển thị thông báo nhắc việc & cảnh báo từ linh vật gia đình | Xin quyền runtime (Android 13+) | Cần thiết cho tính năng trợ lý |
| `SCHEDULE_EXACT_ALARM` | Nhắc công việc đúng giờ | Khai báo Manifest / xin quyền Alarms & Reminders | Đảm bảo nhắc việc không bị trễ do Doze Mode |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Đọc vị trí khi định vị đang bật | Xin quyền runtime | Có thể bổ sung `ACCESS_BACKGROUND_LOCATION` ở Giai đoạn 3 |
| `INTERNET` | Kết nối AI API & Family Sync Server | Quyền thường (tự cấp) | Dùng cho Gemini API và WebSocket/FCM |
| `BIND_DEVICE_ADMIN` *(Tùy chọn - Giai đoạn 3)* | Bật/tắt GPS tự động trên máy con ở chế độ quản lý phụ huynh | Thiết lập qua Device Owner (ADB / QR Provisioning) | Chỉ dành cho máy con được phụ huynh cấu hình từ đầu |

---

## 5. Thiết kế Cơ sở Dữ liệu (ER Diagram)

```mermaid
erDiagram
    FAMILY ||--o{ DEVICE : "contains"
    DEVICE ||--o{ MASCOT_COMMAND : "sends_or_receives"
    DEVICE ||--o{ REMINDER : "schedules"
    DEVICE ||--|| MASCOT_PROFILE : "hosts"

    FAMILY {
        string family_id PK
        string name
        string invite_code
        long created_at
    }

    DEVICE {
        string device_id PK
        string family_id FK
        string display_name
        string role "PARENT | CHILD"
        string fcm_token
        boolean is_managed_owner
        long last_seen_at
    }

    MASCOT_PROFILE {
        string mascot_id PK
        string device_id FK
        string name
        string mood "HAPPY | SLEEPY | WORKING | ALERT"
        int energy_level
        string personality_prompt
    }

    REMINDER {
        string reminder_id PK
        string device_id FK
        string title
        long trigger_at_ms
        boolean completed
    }

    MASCOT_COMMAND {
        string command_id PK
        string family_id FK
        string from_device_id FK
        string to_device_id FK
        string skill_id
        string payload_json
        string status "PENDING | DELIVERED | SUCCESS | FAILED"
        long created_at
    }
```

---

## 6. Lộ trình Triển khai Tiếp theo

- **Giai đoạn 1 (Đã khởi tạo trong dự án `LumiMascot`)**:
  - Ứng dụng Android Kotlin + Jetpack Compose hoàn chỉnh.
  - Dịch vụ Floating Overlay (`MascotOverlayService`) cho phép kéo thả linh vật, chớp mắt/đổi tâm trạng, chạm để mở bảng tương tác nhanh.
  - Khung `SkillRegistry` + `MascotBrain` với 4 skill nền tảng (Nhắc việc, Trạng thái máy, Bật định vị, Kết nối linh vật gia đình).
- **Giai đoạn 2**:
  - Gắn API LLM thật (Gemini Function Calling) + nhận diện giọng nói (Android `SpeechRecognizer` & `TextToSpeech`).
  - Lưu trữ bền vững với Room Database + WorkManager/AlarmManager.
- **Giai đoạn 3**:
  - Dựng Backend đồng bộ gia đình (Firebase Firestore + Cloud Functions + FCM) để 2 điện thoại thật nói chuyện với nhau qua mạng di động.
