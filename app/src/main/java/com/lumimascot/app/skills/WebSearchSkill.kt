package com.lumimascot.app.skills

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood

/**
 * Kỹ năng tìm kiếm nhanh trên Google, YouTube hoặc chỉ đường Google Maps.
 * Ví dụ: "Tìm quán phở gần đây", "Chỉ đường đến sân bay Tân Sơn Nhất", "Tìm YouTube nhạc không lời".
 */
class WebSearchSkill : MascotSkill {

    override val id: String = "device.web.search"
    override val displayName: String = "Tìm kiếm & Bản đồ"
    override val description: String = "Tìm kiếm thông tin trên Google, tìm video YouTube, hoặc mở chỉ đường trên Google Maps."
    override val keywords: List<String> = listOf("tìm kiếm", "tìm trên", "google", "chỉ đường", "đường đến", "gần đây", "nghe nhạc")
    override val parameterSchema: Map<String, String> = mapOf(
        "query" to "Từ khóa hoặc địa điểm cần tìm",
        "target" to "Nền tảng đích: 'google', 'youtube', hoặc 'maps'"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val rawLower = rawInput.lowercase()
        val target = params["target"]?.lowercase()?.takeIf { it.isNotBlank() } ?: when {
            rawLower.contains("chỉ đường") || rawLower.contains("đường đến") || rawLower.contains("gần đây") || rawLower.contains("bản đồ") -> "maps"
            rawLower.contains("youtube") || rawLower.contains("nghe nhạc") || rawLower.contains("video") -> "youtube"
            else -> "google"
        }

        val query = params["query"]?.takeIf { it.isNotBlank() }
            ?: rawInput.replace(
                Regex("""^(tìm kiếm|tìm trên google|tìm trên youtube|tìm youtube|tìm|chỉ đường đến|chỉ đường|đường đến|nghe nhạc)\s*""", RegexOption.IGNORE_CASE),
                ""
            ).trim().ifBlank { rawInput }

        val encoded = Uri.encode(query)
        val uri = when (target) {
            "maps" -> Uri.parse("geo:0,0?q=$encoded")
            "youtube" -> Uri.parse("https://www.youtube.com/results?search_query=$encoded")
            else -> Uri.parse("https://www.google.com/search?q=$encoded")
        }

        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            val label = when (target) {
                "maps" -> "Google Maps"
                "youtube" -> "YouTube"
                else -> "Google"
            }
            SkillResult(
                success = true,
                replyText = "Mình đang mở $label để tìm \"$query\" cho bạn đây!",
                mood = MascotMood.HAPPY,
                metadata = mapOf("target" to target, "query" to query)
            )
        }.getOrElse {
            SkillResult(
                success = false,
                replyText = "Không mở được trình duyệt hoặc bản đồ trên thiết bị này.",
                mood = MascotMood.ALERT
            )
        }
    }
}
