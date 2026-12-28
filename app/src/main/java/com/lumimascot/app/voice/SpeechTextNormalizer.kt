package com.lumimascot.app.voice

/**
 * Bộ chuẩn hóa văn bản tiếng Việt chuyên dụng cho tổng hợp giọng nói (Write-for-Ears Normalizer):
 * - Loại bỏ toàn bộ Emoji, ký hiệu Markdown, URL, mã kỹ thuật khiến giọng đọc bị khựng hoặc đánh vần ngô nghê.
 * - Chuyển đổi định dạng giờ (14:30 -> 14 giờ 30 phút), ngày tháng (28/12/2026 -> ngày 28 tháng 12 năm 2026),
 *   danh sách đánh số (1. Việc A -> 1, Việc A) và dấu xuống dòng thành nhịp ngắt nghỉ tự nhiên.
 * - Tách câu thông minh theo cụm hơi thở để phát âm thanh cuốn chiếu (streaming pipeline) không bị trễ nhịp.
 */
object SpeechTextNormalizer {

    // Khớp mọi Emoji Unicode (surrogate pairs + dingbats + variation selectors)
    private val emojiRegex = Regex(
        """[\uD83C-\uDBFF\uDC00-\uDFFF]+|[\u2600-\u27BF]|[\uFE00-\uFE0F]|[\u200D]|[\u2300-\u23FF]|[\u2B50-\u2B55]"""
    )
    private val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val markdownCharsRegex = Regex("""[*_`#~><\[\]{}|\\]""")
    private val quotesRegex = Regex("""["“”‘’]""")
    private val numberedListRegex = Regex("""(?m)^\s*(\d+)\.\s+""")
    private val bulletLineRegex = Regex("""(?m)^\s*[•\-+]\s+""")
    private val clockTimeRegex = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val vnHourMinRegex = Regex("""\b([01]?\d|2[0-3])h([0-5]\d)\b""", RegexOption.IGNORE_CASE)
    private val vnHourOnlyRegex = Regex("""\b([01]?\d|2[0-3])h\b""", RegexOption.IGNORE_CASE)
    private val fullDateRegex = Regex("""\b(0?[1-9]|[12]\d|3[01])/(0?[1-9]|1[0-2])/(\d{4})\b""")
    private val multiSpaceRegex = Regex("""[ \t]{2,}""")

    fun toSpokenVietnamese(raw: String, maxChars: Int = 460): String {
        if (raw.isBlank()) return ""

        var text = raw
            // 1. Thay URL & thuật ngữ giao diện sang lời nói tự nhiên
            .replace(Regex("""https?://aistudio\.google\.com/\S*""", RegexOption.IGNORE_CASE), "trang Google AI Studio")
            .replace(Regex("""aistudio\.google\.com/\S*""", RegexOption.IGNORE_CASE), "trang Google AI Studio")
            .replace(urlRegex, "")
            .replace(Regex("""AIzaSy\S*"""), "mã khóa A P I")
            .replace("TỰ ĐỘNG COPY", "tự động sao chép", ignoreCase = true)
            .replace("Clipboard", "bộ nhớ tạm", ignoreCase = true)
            .replace("Zalo/Gmail", "Zalo hoặc Gmail", ignoreCase = true)
            .replace("Bố/Mẹ", "Bố Mẹ", ignoreCase = true)
            .replace("Email/Zalo", "Email hoặc Zalo", ignoreCase = true)
            .replace("To-do", "công việc", ignoreCase = true)
            .replace(Regex("""\bv\d+\.\d+(\.\d+)?(-[a-z]+)?\b""", RegexOption.IGNORE_CASE), "")

        // 2. Xóa sạch Emoji, ký hiệu trang trí & Markdown
        text = emojiRegex.replace(text, " ")
        text = markdownCharsRegex.replace(text, " ")
        text = quotesRegex.replace(text, " ")

        // 3. Chuyển danh sách đánh số "1. Việc A" -> "1, Việc A" để TTS không ngắt câu cụt sau chữ "Một."
        text = numberedListRegex.replace(text) { m -> "${m.groupValues[1]}, " }
        text = bulletLineRegex.replace(text, "")

        // 4. Chuẩn hóa ngày giờ tiếng Việt để đọc trôi chảy không vấp dấu hai chấm / gạch chéo
        text = fullDateRegex.replace(text) { m ->
            val d = m.groupValues[1].trimStart('0').ifEmpty { "0" }
            val mo = m.groupValues[2].trimStart('0').ifEmpty { "0" }
            val y = m.groupValues[3]
            "ngày $d tháng $mo năm $y"
        }
        text = clockTimeRegex.replace(text) { m ->
            val h = m.groupValues[1].trimStart('0').ifEmpty { "0" }
            val min = m.groupValues[2]
            if (min == "00") "$h giờ" else "$h giờ ${min.trimStart('0')} phút"
        }
        text = vnHourMinRegex.replace(text) { m ->
            val h = m.groupValues[1].trimStart('0').ifEmpty { "0" }
            val min = m.groupValues[2]
            if (min == "00") "$h giờ" else "$h giờ ${min.trimStart('0')} phút"
        }
        text = vnHourOnlyRegex.replace(text) { m ->
            val h = m.groupValues[1].trimStart('0').ifEmpty { "0" }
            "$h giờ"
        }

        // 5. Chuyển ngoặc đơn thành nhịp phẩy mềm mại & xuống dòng thành dấu chấm câu có nhịp thở
        text = text.replace("(", ", ").replace(")", ", ")
        text = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(". ") { line ->
                val cleanedLine = line.trimEnd()
                if (cleanedLine.endsWith(".") || cleanedLine.endsWith("!") || cleanedLine.endsWith("?") || cleanedLine.endsWith(":")) {
                    cleanedLine
                } else {
                    cleanedLine
                }
            }

        // 6. Làm sạch dấu câu trùng lặp
        text = text
            .replace(Regex("""\s*:\s*\."""), ".")
            .replace(Regex("""[,;]\s*\."""), ".")
            .replace(Regex("""\.{2,}"""), ".")
            .replace(Regex("""\s+([.,!?;:])"""), "$1")
            .replace(Regex("""([.,!?;:])([^\s\d])"""), "$1 $2")
            .replace(multiSpaceRegex, " ")
            .trim()

        // 7. Với văn bản quá dài (như bản thảo email dài hoặc tài liệu OCR), đọc phần mở đầu + tóm tắt vừa đủ
        if (text.length > maxChars) {
            val cut = text.substring(0, maxChars)
            val boundary = maxOf(cut.lastIndexOf(". "), cut.lastIndexOf("! "), cut.lastIndexOf("? "))
            text = if (boundary >= 80) {
                cut.substring(0, boundary + 1) + " Nội dung chi tiết đã hiển thị trên màn hình."
            } else {
                cut.trimEnd() + ". Nội dung chi tiết đã hiển thị trên màn hình."
            }
        }

        return text
    }

    /**
     * Tách lời nói thành từng câu vừa vặn (40 - 170 ký tự) để câu đầu tiên được phát ngay lập tức
     * trong khi các câu tiếp theo được tải ngầm song song (zero-gap sentence pipelining).
     */
    fun splitIntoSmoothSentences(spokenText: String): List<String> {
        val clean = spokenText.trim()
        if (clean.isEmpty()) return emptyList()

        val rawParts = clean.split(Regex("""(?<=[.!?])\s+"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (rawParts.size <= 1 && clean.length <= 180) {
            return listOf(clean)
        }

        val merged = mutableListOf<String>()
        var buffer = ""

        for (part in rawParts) {
            // Nếu 1 câu quá dài (> 185 ký tự), tách mềm ở dấu phẩy hoặc chấm phẩy ở giữa câu
            val subParts = if (part.length > 185) splitLongClause(part) else listOf(part)
            for (sub in subParts) {
                if (buffer.isEmpty()) {
                    buffer = sub
                } else if (buffer.length < 38 || (buffer.length + sub.length + 1 <= 125 && merged.isNotEmpty())) {
                    buffer = "$buffer $sub"
                } else {
                    merged.add(buffer)
                    buffer = sub
                }
            }
        }
        if (buffer.isNotEmpty()) {
            merged.add(buffer)
        }
        return merged
    }

    private fun splitLongClause(sentence: String): List<String> {
        val clauses = sentence.split(Regex("""(?<=[,;:])\s+"""))
        if (clauses.size <= 1) return listOf(sentence)
        val out = mutableListOf<String>()
        var current = ""
        for (c in clauses) {
            if (current.isEmpty()) {
                current = c
            } else if (current.length + c.length + 1 <= 150) {
                current = "$current $c"
            } else {
                out.add(current)
                current = c
            }
        }
        if (current.isNotEmpty()) out.add(current)
        return out
    }
}
