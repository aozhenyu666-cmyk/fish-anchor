package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM global fuzzy search engine indexing matters, fragments, chats, Obsidian notes,
 * core memory, offline quiz items, and collapsible settings entries.
 */
data class SearchDoc(
    val id: String,
    val category: String, // "MATTER" | "FRAGMENT" | "CHAT" | "NOTE" | "SETTING" | "QUIZ"
    val title: String,
    val snippet: String,
    val routeType: String, // "matter" | "chat" | "sheet" | "engine_fold" | "tab" | "quiz"
    val routeTarget: String,
)

data class SearchHit(
    val doc: SearchDoc,
    val score: Int,
    val matchedTerms: List<String>,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to doc.id,
        "category" to doc.category,
        "title" to doc.title,
        "snippet" to doc.snippet,
        "routeType" to doc.routeType,
        "routeTarget" to doc.routeTarget,
        "score" to score,
        "matchedTerms" to matchedTerms,
    )
}

object GlobalFuzzySearchEngine {
    val STATIC_SETTINGS_DOCS: List<SearchDoc> = listOf(
        SearchDoc("set_perms", "SETTING", "权限中心与无障碍守卫", "无障碍 通知 用量 悬浮窗 Shizuku 自启动 电池优化 防掉自愈 一键全开", "sheet", "sheetPerms"),
        SearchDoc("set_a11y_heal", "SETTING", "无障碍防掉自愈与软重启", "accessibility WRITE_SECURE_SETTINGS 离线软重启 掉线保护", "sheet", "sheetPerms"),
        SearchDoc("set_tamper", "SETTING", "防篡改与 3 分钟维护窗", "防止系统设置页强行停止 停用 卸载 保护无障碍", "sheet", "sheetPerms"),
        SearchDoc("set_meditate", "SETTING", "冥想入定与呼吸节律", "静心 4-7-8 盒式呼吸 颂钵声音 震动引导 专注前调整", "sheet", "sheetMeditate"),
        SearchDoc("set_core_mem", "SETTING", "核心记忆（30 行）", "个人规律 当前目标 避坑口诀 覆盖编辑", "sheet", "sheetCoreMemory"),
        SearchDoc("set_apps_white", "SETTING", "学习白名单", "Gemini Boss直聘 Obsidian 邮箱 浏览器 豁免工具", "apps", "STUDY"),
        SearchDoc("set_apps_grey", "SETTING", "滑坡灰区应用", "B站 知乎 小红书 贴吧 8秒呼吸门 调研放行", "apps", "HYBRID"),
        SearchDoc("set_apps_black", "SETTING", "纯娱乐黑名单", "冻结 暂停 兑换放行", "apps", "BLACK"),
        SearchDoc("set_ai_cfg", "SETTING", "AI 网关与模型链", "Agent2API BaseURL Key DeepSeek 主备切换 备用直连", "engine_fold", "ai"),
        SearchDoc("set_obsidian", "SETTING", "Obsidian 笔记库同步", "SAF 目录 重建索引 导出日报 PC Hub", "engine_fold", "ai"),
        SearchDoc("set_live_drop", "SETTING", "Live 掉线阈值与学习窗围栏", "15s 30s 家庭 Wi-Fi 共享屏 诊断 全时强制", "engine_fold", "guard"),
        SearchDoc("set_brick", "SETTING", "离屏变砖与白天随机静默", "防沉迷 手机扣放 灰度褪色 深夜护眠 23:30", "engine_fold", "guard"),
        SearchDoc("set_test", "SETTING", "验收测试台与自检", "模拟时间 60x 秒测 10项自检 单点点火 崩溃日志 版本回滚", "engine_fold", "system"),
        SearchDoc("set_calendar", "SETTING", "日历与今朝日记", "22:00 拍照打卡 热力卵石 月度统计", "sheet", "sheetCalendar"),
        SearchDoc("set_quiz", "SETTING", "6题快通与卡片抽背", "题库 行测 思维 人性局 复习", "quiz", "ALL"),
        SearchDoc("set_plan", "SETTING", "每日计划局", "弹性槽位 残血 常态 冲刺 放风票", "sheet", "sheetPlan"),
    )

    fun scoreMatch(query: String, title: String, snippet: String = ""): Pair<Int, List<String>> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return 0 to emptyList()
        val t = title.lowercase()
        val s = snippet.lowercase()
        val combined = "$t $s"
        val terms = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
        var score = 0
        val matched = ArrayList<String>()

        if (t == q) score += 140
        else if (t.startsWith(q)) score += 105
        else if (t.contains(q)) score += 85
        else if (s.contains(q)) score += 50

        if (terms.size > 1) {
            var allHit = true
            for (term in terms) {
                if (t.contains(term)) { score += 35; matched.add(term) }
                else if (s.contains(term)) { score += 18; matched.add(term) }
                else if (isSubsequence(term, t)) { score += 12; matched.add(term) }
                else allHit = false
            }
            if (allHit) score += 30
        } else if (score > 0) {
            matched.add(q)
        } else if (isSubsequence(q, t)) {
            score += 28
            matched.add(q)
        } else if (isSubsequence(q, combined)) {
            score += 14
            matched.add(q)
        }
        return score to matched.distinct()
    }

    fun search(query: String, docs: List<SearchDoc>, categoryFilter: String = "ALL", limit: Int = 30): List<SearchHit> {
        val cat = categoryFilter.uppercase().ifBlank { "ALL" }
        val pool = if (cat == "ALL") docs else docs.filter { it.category.equals(cat, true) }
        val q = query.trim()
        if (q.isEmpty()) {
            return pool.filter { it.category == "SETTING" || it.category == "MATTER" }
                .take(12)
                .map { SearchHit(it, 1, emptyList()) }
        }
        return pool.mapNotNull { doc ->
            val (sc, terms) = scoreMatch(q, doc.title, doc.snippet)
            if (sc <= 0) null else SearchHit(doc, sc, terms)
        }
            .sortedWith(compareByDescending<SearchHit> { it.score }.thenBy { it.doc.title.length })
            .take(limit.coerceIn(1, 60))
    }

    private fun isSubsequence(needle: String, haystack: String): Boolean {
        if (needle.length < 2) return false
        var j = 0
        for (c in haystack) {
            if (c == needle[j]) {
                j++
                if (j >= needle.length) return true
            }
        }
        return false
    }
}
