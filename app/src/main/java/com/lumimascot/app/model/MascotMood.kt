package com.lumimascot.app.model

/**
 * Các trạng thái cảm xúc & hành vi của linh vật Lumi.
 * Dùng để đồng bộ biểu cảm giữa màn hình chính và Floating Overlay.
 */
enum class MascotMood(val labelVi: String) {
    IDLE("Thư giãn"),
    HAPPY("Vui vẻ"),
    LISTENING("Đang nghe"),
    WORKING("Đang xử lý"),
    SLEEPY("Buồn ngủ"),
    ALERT("Chú ý / Nhắc nhở")
}
