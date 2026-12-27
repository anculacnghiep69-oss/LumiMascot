# LumiMascot v0.2.0 — Trợ lý Linh vật AI Giọng nói & Đa tác vụ trên Android

Ứng dụng Android (**Kotlin + Jetpack Compose**) kết hợp **Giao tiếp giọng nói 2 chiều tiếng Việt (STT/TTS)**, **Linh vật nổi tự sinh hoạt trên màn hình**, **10 kỹ năng tác vụ điện thoại**, **Gemini Function Calling** kèm trí nhớ dài hạn, và **Mạng lưới Linh vật Gia đình (Bố/Mẹ ↔ Con)**.

## Điểm mới ở phiên bản v0.2.0
- **Giao tiếp giọng nói 2 chiều tiếng Việt (`VoiceManager`)**:
  - Nghe câu lệnh tự nhiên qua micro (`SpeechRecognizer`, hỗ trợ hiển thị lời nói trực tiếp theo thời gian thực).
  - Trả lời bằng giọng nói tiếng Việt (`TextToSpeech`) có cao độ & tốc độ thay đổi theo tâm trạng linh vật, kèm hoạt ảnh miệng mấp máy và vòng sóng âm phát sáng.
- **Linh vật sống động thực sự (`MascotOverlayService` + `MascotStateBus`)**:
  - Tự sinh hoạt (ngáp ngủ khi lâu không chạm, vui vẻ khi vuốt ve + tăng điểm thân thiết ❤️).
  - Thanh công cụ nổi ngay dưới chân linh vật trên mọi ứng dụng: **🎙️ Nói**, **🔦 Bật/tắt đèn pin ngay**, **💙 Vuốt ve**, **🏠 Mở App**.
  - Hiển thị đồng hồ đếm ngược **Pomodoro 🔥** trực tiếp trên đầu linh vật.
- **10 Kỹ năng thực chiến (`SkillRegistry`)**:
  1. `FlashlightSkill` — Bật/tắt đèn pin điện thoại.
  2. `AppLauncherSkill` — Mở nhanh YouTube, Zalo, Maps, Camera, Cài đặt hoặc app bất kỳ.
  3. `VolumeControlSkill` — Tăng/giảm/tắt tiếng âm lượng loa.
  4. `FocusTimerSkill` — Đồng hồ tập trung Pomodoro đồng bộ trên linh vật nổi.
  5. `WebSearchSkill` — Tìm kiếm Google, YouTube hoặc chỉ đường Google Maps.
  6. `QuickNoteSkill` — Sổ tay ghi chú & trí nhớ dài hạn (tự động nạp vào ngữ cảnh Gemini AI).
  7. `ReminderSkill` — Đặt lịch nhắc công việc bằng `AlarmManager`.
  8. `DeviceStatusSkill` — Kiểm tra pin và trạng thái định vị GPS.
  9. `EnsureLocationSkill` — Hỗ trợ bật định vị 1 chạm hoặc tự động (Device Owner).
  10. `FamilyPingSkill` — Kết nối linh vật máy Bố/Mẹ ↔ máy Con (hỗ trợ tạo & ghép đôi bằng **Mã mời 6 ký tự** ngay trong app).

## Tải file APK tự động build
Vào tab **Actions** trên GitHub → chọn bản build xanh mới nhất → kéo xuống mục **Artifacts** → tải **`LumiMascot-APK`**.
