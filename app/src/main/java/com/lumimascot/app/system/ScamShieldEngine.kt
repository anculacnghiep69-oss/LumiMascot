package com.lumimascot.app.system

/**
 * Khiên Chống Lừa Đảo Thời Gian Thực (Vietnamese Anti-Scam Shield).
 * Tự động chấm điểm rủi ro (0-100) cho tin nhắn Zalo, SMS, Messenger, Email đến
 * để bảo vệ sếp và người thân (bố mẹ, con cái) khỏi các kịch bản lừa đảo phổ biến tại Việt Nam.
 */
data class ScamAssessment(
    val score: Int,
    val isDangerous: Boolean,
    val reasons: List<String>
)

object ScamShieldEngine {

    private val highRiskPatterns: List<Pair<Regex, Pair<Int, String>>> = listOf(
        Regex("""(mã\s*otp|cung\s*cấp\s*otp|đọc\s*otp|gửi\s*mã\s*xác\s*nhận)""", RegexOption.IGNORE_CASE) to (45 to "Yêu cầu cung cấp mã OTP"),
        Regex("""(công\s*an|viện\s*kiểm\s*sát|tòa\s*án|cục\s*thuế|vneid|điện\s*lực|cấp\s*điện)""", RegexOption.IGNORE_CASE) to (35 to "Giả mạo cơ quan chức năng / VNeID / Điện lực"),
        Regex("""(khóa\s*tài\s*khoản|đóng\s*băng|xác\s*minh\s*khẩn|xác\s*thực\s*sinh\s*trắc)""", RegexOption.IGNORE_CASE) to (35 to "Đe dọa khóa tài khoản / ép xác minh gấp"),
        Regex("""(việc\s*nhẹ\s*lương\s*cao|cộng\s*tác\s*viên\s*online|tuyển\s*ctv|hoa\s*hồng\s*cao|nhiệm\s*vụ\s*nhận\s*tiền)""", RegexOption.IGNORE_CASE) to (45 to "Dụ dỗ việc nhẹ lương cao / nhiệm vụ nhận hoa hồng"),
        Regex("""(trúng\s*thưởng|nhận\s*quà\s*miễn\s*phí|trúng\s*xe|tri\s*ân\s*khách\s*hàng)""", RegexOption.IGNORE_CASE) to (30 to "Chiêu trò trúng thưởng / quà tặng miễn phí"),
        Regex("""(chuyển\s*khoản\s*gấp|chuyển\s*tiền\s*ngay|vay\s*tiền\s*nhanh|nợ\s*xấu)""", RegexOption.IGNORE_CASE) to (30 to "Thúc giục chuyển khoản gấp"),
        Regex("""(tải\s*app|cài\s*đặt\s*file\s*apk|\.apk|bit\.ly|tinyurl|bom\.so|rutgon)""", RegexOption.IGNORE_CASE) to (40 to "Chứa link rút gọn lạ hoặc dụ tải file APK ngoài")
    )

    fun analyze(text: String): ScamAssessment {
        if (text.isBlank()) return ScamAssessment(0, false, emptyList())
        var score = 0
        val matchedReasons = mutableListOf<String>()

        for ((regex, weightAndReason) in highRiskPatterns) {
            if (regex.containsMatchIn(text)) {
                score += weightAndReason.first
                matchedReasons.add(weightAndReason.second)
            }
        }

        // Phát hiện thêm đường link đáng ngờ kết hợp từ khóa tiền/tài khoản
        val hasUrl = Regex("""https?://\S+""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        if (hasUrl && matchedReasons.isNotEmpty()) {
            score += 20
            matchedReasons.add("Kèm đường link lạ cần tránh bấm vào")
        }

        val finalScore = score.coerceAtMost(100)
        return ScamAssessment(
            score = finalScore,
            isDangerous = finalScore >= 60,
            reasons = matchedReasons
        )
    }
}
