# LumiMascot Family Sync Backend

Server đồng bộ gia đình & chuyển tiếp lệnh giữa 2 linh vật (**REST + WebSocket + FCM Hook**), viết bằng Node.js 22 thuần (không cần cài thêm thư viện ngoài).

## Chạy server
```bash
npm start
# Mặc định lắng nghe tại http://0.0.0.0:8080
```

## Chạy kiểm thử tự động (End-to-End Test)
```bash
npm test
```

## API chính
- `GET /health` — Kiểm tra trạng thái server và số linh vật đang online.
- `POST /api/families` — Tạo nhóm gia đình mới, trả về `familyId` và `inviteCode`.
- `POST /api/families/join` — Ghép thiết bị vào gia đình (`role: "PARENT" | "CHILD"`).
- `POST /api/commands` — Gửi lệnh từ xa qua HTTP (tự động đưa vào hàng đợi & gọi FCM hook nếu máy con offline).
- `GET /api/families/:familyId/logs` — Xem danh sách thiết bị và nhật ký kiểm toán lệnh.
- `WS /ws?familyId=...&deviceId=...` — Kênh WebSocket hai chiều realtime giữa các linh vật.
