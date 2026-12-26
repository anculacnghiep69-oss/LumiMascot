package com.lumimascot.app.brain

/**
 * Sổ đăng ký tập trung mọi Skill của linh vật.
 * Hỗ trợ tìm kiếm theo ID (cho LLM Tool Calling / lệnh từ xa) hoặc theo từ khóa cục bộ.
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
        return skills.values.firstOrNull { skill ->
            skill.keywords.any { kw -> normalized.contains(kw.lowercase()) }
        }
    }
}
