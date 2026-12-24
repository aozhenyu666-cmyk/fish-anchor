package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio.BioContractFormat
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio.DialogueStackRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio.HippocampusEngramEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio.ObsidianWriteGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ObsidianSafSyncService
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Android persistence store for the 4 v28.2 core contract files:
 * 1. `ACTIVE_BOARD.md` (single auto-overwritten file, <= 25 lines)
 * 2. `PARKING_LOT.md` (F8 impulsive ideas, unbox after 21:30)
 * 3. `dialogue_stack.jsonl` (full stack with receipt pointer & progress lock)
 * 4. `cognitive_core.sqlite` (9 tables in CognitiveCoreDb)
 */
object BioContractStore {
    private const val DIR_NAME = "bio_contracts"
    private const val SKILLS_DIR_NAME = "bio_skills"
    const val ACTIVE_BOARD_FILE = "ACTIVE_BOARD.md"
    const val PARKING_LOT_FILE = "PARKING_LOT.md"
    const val DIALOGUE_STACK_FILE = "dialogue_stack.jsonl"

    private fun rootDir(ctx: Context): File =
        File((ctx.applicationContext ?: ctx).filesDir, DIR_NAME).apply { mkdirs() }

    private fun skillsDir(ctx: Context): File =
        File((ctx.applicationContext ?: ctx).filesDir, SKILLS_DIR_NAME).apply { mkdirs() }

    fun readActiveBoard(ctx: Context): String {
        val f = File(rootDir(ctx), ACTIVE_BOARD_FILE)
        return if (f.exists()) runCatching { f.readText(Charsets.UTF_8) }.getOrDefault("") else ""
    }

    fun overwriteActiveBoard(ctx: Context, markdown: String): Pair<Boolean, String> {
        val capped = BioContractFormat.enforceActiveBoardLineCap(markdown)
        if (HippocampusEngramEngine.containsSecret(capped)) {
            return false to "检测到敏感密钥片段，已拒绝覆写活战局"
        }
        val f = File(rootDir(ctx), ACTIVE_BOARD_FILE)
        runCatching { f.writeText(capped, Charsets.UTF_8) }.onFailure { return false to "写入失败：${it.message}" }
        // Optional safe mirror strictly inside 02_Staging_Review/ or Yumao_Inbox/
        if (ObsidianWriteGuard.isSafeWritePath("02_Staging_Review/$ACTIVE_BOARD_FILE")) {
            runCatching { ObsidianSafSyncService.writeContractFileInStaging(ctx, ACTIVE_BOARD_FILE, capped) }
        }
        return true to "已覆写 $ACTIVE_BOARD_FILE（${capped.lines().size} 行）"
    }

    fun appendParkingLot(ctx: Context, idea: String, nowMs: Long = System.currentTimeMillis()): String {
        val dt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(nowMs))
        val line = BioContractFormat.formatParkingLine(idea, dt)
        val f = File(rootDir(ctx), PARKING_LOT_FILE)
        runCatching { f.appendText("$line\n", Charsets.UTF_8) }
        return line
    }

    fun readParkingLot(ctx: Context): List<String> {
        val f = File(rootDir(ctx), PARKING_LOT_FILE)
        if (!f.exists()) return emptyList()
        return runCatching {
            f.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() }.takeLast(60)
        }.getOrDefault(emptyList())
    }

    fun clearParkingLot(ctx: Context) {
        val f = File(rootDir(ctx), PARKING_LOT_FILE)
        runCatching { if (f.exists()) f.writeText("", Charsets.UTF_8) }
    }

    fun appendDialogueStack(ctx: Context, record: DialogueStackRecord) {
        val f = File(rootDir(ctx), DIALOGUE_STACK_FILE)
        val line = BioContractFormat.encodeDialogueStackJsonLine(record)
        runCatching { f.appendText("$line\n", Charsets.UTF_8) }
    }

    fun readRecentDialogueStackRaw(ctx: Context, limit: Int = 24): List<String> {
        val f = File(rootDir(ctx), DIALOGUE_STACK_FILE)
        if (!f.exists()) return emptyList()
        return runCatching {
            f.readLines(Charsets.UTF_8).filter { it.isNotBlank() }.takeLast(limit)
        }.getOrDefault(emptyList())
    }

    fun saveCandidateSkillMd(ctx: Context, slug: String, skillMd: String): String {
        val safeName = slug.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "-").take(32).ifBlank { "auto-skill" }
        val target = File(File(skillsDir(ctx), safeName).apply { mkdirs() }, "SKILL.md")
        runCatching { target.writeText(skillMd, Charsets.UTF_8) }
        return target.absolutePath
    }

    fun listCandidateSkills(ctx: Context): List<String> =
        runCatching {
            skillsDir(ctx).listFiles()?.filter { it.isDirectory && File(it, "SKILL.md").exists() }?.map { it.name }.orEmpty()
        }.getOrDefault(emptyList())
}
