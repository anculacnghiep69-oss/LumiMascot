package com.lumimascot.app.brain

/**
 * Sổ đăng ký tập trung mọi Skill của linh vật.
 * Hỗ trợ tìm kiếm theo ID (cho LLM Tool Calling / lệnh từ xa)
 * và chấm điểm từ khóa thông minh (ưu tiên cụm từ khóa dài & cụ thể nhất).
 */
class SkillRegistry {
    private val skills = linkedMapOf<String, MascotSkill>()

    fun register(skill: MascotSkill) {
        skills[skill.id] = skill
    }

    fun getById(skillId: String): MascotSkill? = skills[skillId]

    fun listAll(): List<MascotSkill> = skills.values.toList()

    fun matchByText(input: String): MascotSkill? {
        val normalized = input.lowercase().trim()
        var bestSkill: MascotSkill? = null
        var bestScore = 0

        for (skill in skills.values) {
            val longestMatch = skill.keywords
                .filter { kw -> normalized.contains(kw.lowercase()) }
                .maxOfOrNull { it.length } ?: 0
            if (longestMatch > bestScore) {
                bestScore = longestMatch
                bestSkill = skill
            }
        }
        return bestSkill
    }
}
