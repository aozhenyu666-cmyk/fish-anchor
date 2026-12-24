package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

/**
 * System 6 · Client Tool Policy & Confirmer (modeled on `stixez/droid-mcp`).
 * Separates READ_ONLY sensors, HIGH_RISK external actions (require explicit approval),
 * and FORBIDDEN hard-locked actions (never allowed for any model).
 */
enum class ToolRiskLevel { READ_ONLY, HIGH_RISK, FORBIDDEN }

enum class ToolConfirmStatus { APPROVED, REJECTED, TOOL_CALL_NOT_ANSWERED }

data class ToolPolicyDecision(
    val toolName: String,
    val risk: ToolRiskLevel,
    val autoAllowed: Boolean,
    val requiresConfirm: Boolean,
    val reason: String,
)

object ClientToolPolicyAndConfirmer {
    private val READ_ONLY_TOOLS = setOf(
        "phone_get_usage",
        "phone_get_notifications",
        "phone_device_state",
        "obsidian_search",
    )

    private val HIGH_RISK_TOOLS = setOf(
        "phone_set_lock_policy",
        "phone_share_external",
        "obsidian_write_staging",
    )

    private val FORBIDDEN_TOOLS = setOf(
        "write_thinking_models",
        "bypass_hard_curfew",
        "delete_vault_file",
    )

    fun evaluate(toolName: String, targetPath: String = ""): ToolPolicyDecision {
        val norm = toolName.trim().lowercase()
        if (norm in FORBIDDEN_TOOLS || targetPath.contains("03_Thinking_Models", ignoreCase = true)) {
            return ToolPolicyDecision(norm, ToolRiskLevel.FORBIDDEN, autoAllowed = false, requiresConfirm = false, reason = "宪法级硬禁止工具/路径")
        }
        if (norm in READ_ONLY_TOOLS) {
            return ToolPolicyDecision(norm, ToolRiskLevel.READ_ONLY, autoAllowed = true, requiresConfirm = false, reason = "只读感官工具默认放行")
        }
        if (norm in HIGH_RISK_TOOLS) {
            return ToolPolicyDecision(norm, ToolRiskLevel.HIGH_RISK, autoAllowed = false, requiresConfirm = true, reason = "高危外部动作须经用户确认")
        }
        return ToolPolicyDecision(norm, ToolRiskLevel.HIGH_RISK, autoAllowed = false, requiresConfirm = true, reason = "未知工具默认升级为人工确认")
    }

    /** Resolve confirmation state including explicit timeout (`TOOL_CALL_NOT_ANSWERED`). */
    fun resolveConfirmation(userDecision: Boolean?, timedOut: Boolean): ToolConfirmStatus = when {
        timedOut || userDecision == null -> ToolConfirmStatus.TOOL_CALL_NOT_ANSWERED
        userDecision -> ToolConfirmStatus.APPROVED
        else -> ToolConfirmStatus.REJECTED
    }

    /** Can execute only when policy auto-allows OR confirmation is explicitly APPROVED. */
    fun canExecute(policy: ToolPolicyDecision, confirmStatus: ToolConfirmStatus?): Boolean {
        if (policy.risk == ToolRiskLevel.FORBIDDEN) return false
        if (policy.autoAllowed) return true
        return confirmStatus == ToolConfirmStatus.APPROVED
    }
}
