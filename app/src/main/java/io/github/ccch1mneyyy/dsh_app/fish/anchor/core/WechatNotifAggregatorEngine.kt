package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM WeChat / BOSS Zhipin / SMS Notification Aggregation & Noise Filtering Engine:
 * Classifies incoming notifications into:
 * - HIGH: Family/key people, BOSS Zhipin / HR / interviews, medical / social-security / urgent deadlines, or custom VIP keywords (including @me inside groups).
 * - NORMAL: Ordinary 1-on-1 private chats & File Transfer Helper.
 * - NOISE: Official accounts, subscriptions, payment bots, marketing, and noisy group chatter.
 */
enum class IntelPriority(val code: String, val label: String) {
    HIGH("high", "高优直达"),
    NORMAL("normal", "普通私聊"),
    NOISE("noise", "自动降噪"),
    ;

    companion object {
        fun fromCode(raw: String?): IntelPriority =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
    }
}

data class AggregatedNotifItem(
    val id: String,
    val pkg: String,
    val appLabel: String,
    val sender: String,
    val body: String,
    val priority: IntelPriority,
    val matchReason: String,
    val receivedWallMs: Long,
    val count: Int = 1,
    val handled: Boolean = false,
)

data class AggregatedInboxSummary(
    val highItems: List<AggregatedNotifItem>,
    val normalItems: List<AggregatedNotifItem>,
    val noiseItems: List<AggregatedNotifItem>,
    val unreadHighCount: Int,
    val unreadNormalCount: Int,
    val noiseCount: Int,
)

object WechatNotifAggregatorEngine {
    const val MAX_INBOX_ITEMS = 40
    private const val MERGE_WINDOW_MS = 2 * 3_600_000L

    val MONITORED_PACKAGES = setOf(
        "com.tencent.mm",
        "com.hpbr.bosszhipin",
        "com.android.mms",
        "com.google.android.apps.messaging",
        "com.alibaba.android.rimet",
    )

    private val STUB_BODIES = setOf(
        "微信正在运行",
        "正在接收",
        "正在登录",
        "微信已登录",
        "正在连接",
    )

    private val FAMILY_KEYWORDS = listOf(
        "妈", "老妈", "母亲", "爸", "老爸", "父亲", "家人", "哥", "姐", "弟", "妹",
        "爷爷", "奶奶", "外公", "外婆", "老师", "导师", "班主任", "房东",
    )

    private val JOB_KEYWORDS = listOf(
        "hr", "面试", "offer", "简历", "笔试", "复试", "终面", "初试", "入职",
        "约面", "岗位", "招聘", "内推", "猎头", "boss", "智联", "录用",
    )

    private val URGENT_KEYWORDS = listOf(
        "社保", "医保", "医院", "复诊", "挂号", "体检", "缴费", "欠费", "截止",
        "今天", "明天", "之前", "急", "紧急", "电话", "回电", "转账", "签字",
        "@我", "[有人@我]", "验证码", "挂号成功",
    )

    private val NOISE_SENDERS_OR_PREFIXES = listOf(
        "订阅号", "服务通知", "微信支付", "微信团队", "腾讯新闻", "公众号",
        "微信运动", "微信游戏", "腾讯广告", "营销", "促销", "抽奖", "优惠券",
        "直播", "打卡提醒", "会员", "快递驿站广告", "活动推送",
    )

    private val GROUP_SENDER_HINT_RE = Regex("(?:群|交流|闲聊|拼车|外卖|通知群|\\(\\d+\\)|（\\d+）)")
    private val GROUP_MSG_BODY_RE = Regex("^(\\[\\d+条\\]\\s*)?[^:：\\n]{1,16}[:：].+")

    fun resolveAppLabel(pkg: String): String = when (pkg.trim()) {
        "com.tencent.mm" -> "微信"
        "com.hpbr.bosszhipin" -> "BOSS直聘"
        "com.alibaba.android.rimet" -> "钉钉"
        "com.android.mms", "com.google.android.apps.messaging" -> "短信"
        else -> pkg.substringAfterLast('.')
    }

    fun classifyNotification(
        pkg: String,
        rawTitle: String?,
        rawText: String?,
        nowWallMs: Long,
        customVipKeywords: Collection<String> = emptyList(),
    ): AggregatedNotifItem? {
        val cleanPkg = pkg.trim()
        if (cleanPkg !in MONITORED_PACKAGES) return null
        val sender = (rawTitle ?: "").trim().replace('\n', ' ')
        val body = (rawText ?: "").trim().replace('\n', ' ')
        if (sender.isEmpty() && body.isEmpty()) return null
        if (body in STUB_BODIES || (body == "新消息" && sender.isEmpty()) || (sender == "微信" && body == "正在运行")) {
            return null
        }

        val combined = "$sender $body"
        val combinedLow = combined.lowercase()
        val vipHits = customVipKeywords.map { it.trim() }.filter { it.isNotEmpty() }

        val (priority, reason) = when {
            cleanPkg == "com.hpbr.bosszhipin" ->
                IntelPriority.HIGH to "BOSS求职"
            vipHits.any { combinedLow.contains(it.lowercase()) } ->
                IntelPriority.HIGH to "星标关注"
            URGENT_KEYWORDS.any { combinedLow.contains(it.lowercase()) } ->
                IntelPriority.HIGH to "急事/死线"
            JOB_KEYWORDS.any { combinedLow.contains(it.lowercase()) } ->
                IntelPriority.HIGH to "求职/面试"
            FAMILY_KEYWORDS.any { sender.contains(it, ignoreCase = true) } ->
                IntelPriority.HIGH to "家人/关键人"
            NOISE_SENDERS_OR_PREFIXES.any { combined.contains(it, ignoreCase = true) } ->
                IntelPriority.NOISE to "订阅/服务号降噪"
            sender != "文件传输助手" &&
                (GROUP_SENDER_HINT_RE.containsMatchIn(sender) || GROUP_MSG_BODY_RE.containsMatchIn(body)) ->
                IntelPriority.NOISE to "普通群聊降噪"
            else ->
                IntelPriority.NORMAL to "普通私聊"
        }

        val resolvedSender = sender.ifBlank { resolveAppLabel(cleanPkg) }.take(36)
        val resolvedBody = body.ifBlank { sender }.take(120)
        val id = "${cleanPkg.hashCode().toString(36)}_${resolvedSender.hashCode().toString(36)}_${nowWallMs.toString(36)}"
        return AggregatedNotifItem(
            id = id,
            pkg = cleanPkg,
            appLabel = resolveAppLabel(cleanPkg),
            sender = resolvedSender,
            body = resolvedBody,
            priority = priority,
            matchReason = reason,
            receivedWallMs = nowWallMs,
            count = 1,
            handled = false,
        )
    }

    fun mergeIncoming(
        existing: List<AggregatedNotifItem>,
        incoming: AggregatedNotifItem,
        maxItems: Int = MAX_INBOX_ITEMS,
    ): List<AggregatedNotifItem> {
        val list = existing.toMutableList()
        val matchIdx = list.indexOfFirst { old ->
            old.pkg == incoming.pkg &&
                old.sender.equals(incoming.sender, ignoreCase = true) &&
                (incoming.receivedWallMs - old.receivedWallMs) <= MERGE_WINDOW_MS
        }
        if (matchIdx >= 0) {
            val prev = list[matchIdx]
            val mergedPriority = if (prev.priority == IntelPriority.HIGH || incoming.priority == IntelPriority.HIGH) {
                IntelPriority.HIGH
            } else {
                incoming.priority
            }
            val mergedReason = if (incoming.priority == IntelPriority.HIGH) incoming.matchReason else prev.matchReason
            list[matchIdx] = incoming.copy(
                id = prev.id,
                priority = mergedPriority,
                matchReason = mergedReason,
                count = (prev.count + 1).coerceAtMost(99),
                handled = false,
            )
        } else {
            list.add(0, incoming)
        }
        return list
            .sortedWith(
                compareBy<AggregatedNotifItem>(
                    { it.handled },
                    {
                        when (it.priority) {
                            IntelPriority.HIGH -> 0
                            IntelPriority.NORMAL -> 1
                            IntelPriority.NOISE -> 2
                        }
                    },
                    { -it.receivedWallMs },
                ),
            )
            .take(maxItems.coerceIn(10, 80))
    }

    fun summarize(items: List<AggregatedNotifItem>): AggregatedInboxSummary {
        val high = items.filter { it.priority == IntelPriority.HIGH }
        val normal = items.filter { it.priority == IntelPriority.NORMAL }
        val noise = items.filter { it.priority == IntelPriority.NOISE }
        return AggregatedInboxSummary(
            highItems = high,
            normalItems = normal,
            noiseItems = noise,
            unreadHighCount = high.count { !it.handled },
            unreadNormalCount = normal.count { !it.handled },
            noiseCount = noise.size,
        )
    }

    fun encodeList(items: List<AggregatedNotifItem>): String =
        AnchorJson.encode(
            items.map { item ->
                linkedMapOf<String, Any?>(
                    "id" to item.id,
                    "pkg" to item.pkg,
                    "appLabel" to item.appLabel,
                    "sender" to item.sender,
                    "body" to item.body,
                    "priority" to item.priority.code,
                    "matchReason" to item.matchReason,
                    "receivedWallMs" to item.receivedWallMs,
                    "count" to item.count,
                    "handled" to item.handled,
                )
            },
        )

    fun decodeList(json: String?): List<AggregatedNotifItem> {
        if (json.isNullOrBlank()) return emptyList()
        val parsed = runCatching { AnchorJson.parse(json) as? List<*> }.getOrNull() ?: return emptyList()
        return parsed.mapNotNull { raw ->
            val m = raw as? Map<*, *> ?: return@mapNotNull null
            val id = (m["id"] as? String).orEmpty().trim()
            val pkg = (m["pkg"] as? String).orEmpty().trim()
            if (id.isEmpty() || pkg.isEmpty()) return@mapNotNull null
            AggregatedNotifItem(
                id = id,
                pkg = pkg,
                appLabel = (m["appLabel"] as? String).orEmpty().ifBlank { resolveAppLabel(pkg) },
                sender = (m["sender"] as? String).orEmpty(),
                body = (m["body"] as? String).orEmpty(),
                priority = IntelPriority.fromCode(m["priority"] as? String),
                matchReason = (m["matchReason"] as? String).orEmpty(),
                receivedWallMs = (m["receivedWallMs"] as? Number)?.toLong() ?: 0L,
                count = ((m["count"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                handled = (m["handled"] as? Boolean) == true,
            )
        }
    }
}
