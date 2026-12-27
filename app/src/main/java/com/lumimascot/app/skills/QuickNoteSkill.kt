package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.data.LumiPreferences
import com.lumimascot.app.model.MascotMood

/**
 * Kỹ năng Bộ nhớ dài hạn / Ghi chú nhanh của Lumi.
 * Ví dụ: "Ghi chú mua sữa cho con", "Ghi nhớ mã cửa là 1234", "Xem ghi chú của tôi".
 */
class QuickNoteSkill(
    private val prefs: LumiPreferences
) : MascotSkill {

    override val id: String = "memory.note"
    override val displayName: String = "Sổ tay & Trí nhớ"
    override val description: String = "Lưu ghi chú dài hạn, xem lại các ghi chú đã lưu hoặc xóa ghi chú."
    override val keywords: List<String> = listOf("ghi chú", "ghi nhớ", "sổ tay", "xem ghi chú", "đã nhớ gì", "xóa ghi chú", "note")
    override val parameterSchema: Map<String, String> = mapOf(
        "action" to "'add' (thêm ghi chú), 'list' (xem danh sách ghi chú), hoặc 'clear' (xóa hết ghi chú)",
        "content" to "Nội dung cần ghi nhớ khi action là 'add'"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val text = rawInput.lowercase()
        val action = params["action"]?.lowercase()?.takeIf { it.isNotBlank() } ?: when {
            text.contains("xóa") || text.contains("clear") -> "clear"
            text.contains("xem") || text.contains("đọc") || text.contains("danh sách") || text.contains("đã nhớ") -> "list"
            else -> "add"
        }

        return when (action) {
            "clear" -> {
                prefs.clearNotes()
                SkillResult(true, "Mình đã dọn sạch sổ tay ghi chú giúp bạn rồi nhé!", MascotMood.IDLE)
            }
            "list" -> {
                val notes = prefs.getNotes()
                if (notes.isEmpty()) {
                    SkillResult(
                        true,
                        "Sổ tay của bạn hiện đang trống. Bạn thử nói \"Ghi chú mua trái cây\" để mình nhớ giúp nhé!",
                        MascotMood.IDLE
                    )
                } else {
                    val formatted = notes.take(6).mapIndexed { i, n -> "${i + 1}. $n" }.joinToString("\n")
                    SkillResult(
                        true,
                        "Đây là những điều mình đang ghi nhớ cho bạn:\n$formatted",
                        MascotMood.HAPPY
                    )
                }
            }
            else -> {
                val content = params["content"]?.takeIf { it.isNotBlank() }
                    ?: rawInput.replace(
                        Regex("""^(ghi chú|ghi nhớ|nhớ giúp tôi|nhớ giúp mình|lưu ghi chú|note)\s*""", RegexOption.IGNORE_CASE),
                        ""
                    ).trim()

                if (content.isBlank()) {
                    return SkillResult(
                        false,
                        "Bạn muốn mình ghi nhớ nội dung gì nào?",
                        MascotMood.IDLE
                    )
                }

                prefs.addNote(content)
                SkillResult(
                    true,
                    "Mình đã cất vào trí nhớ: \"$content\". Khi nào cần bạn cứ hỏi \"Xem ghi chú\" nhé!",
                    MascotMood.HAPPY,
                    metadata = mapOf("savedNote" to content)
                )
            }
        }
    }
}
