package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/** Counts sustained self-directed work, not correctness, mastery, verification or minutes earned. */
data class ThinkingPractice(
    val capacity: Int = 2,
    val lastDay: String = "",
    val lastTopic: String = "",
    val strained: Int = 0,
) {
    fun limit(lowEnergy: Boolean, recovery: Boolean, night: Boolean, lockHits: Int, task: Boolean): Int =
        when {
            recovery || lowEnergy || night -> 1
            task || lockHits >= 2 -> 2
            else -> capacity
        }

    // Two distinct practice days and topics at the current length. No gains for replay, hints or speed alone.
    fun observe(day: String, topicKey: String, trained: Boolean, overloaded: Boolean): ThinkingPractice {
        if (overloaded) {
            if (strained == 0) return copy(strained = 1)
            return ThinkingPractice(capacity = (capacity - 2).coerceAtLeast(2))
        }
        if (!trained || day.isBlank() || topicKey.isBlank()) return this
        if (lastDay >= day) return copy(strained = 0)
        if (lastTopic.isEmpty()) return copy(lastDay = day, lastTopic = topicKey, strained = 0)
        if (lastTopic == topicKey) return copy(strained = 0)
        return ThinkingPractice(capacity = (capacity + 2).coerceAtMost(6), lastDay = day)
    }

    fun encode() = AnchorJson.encode(mapOf("cap" to capacity, "day" to lastDay, "topic" to lastTopic, "strain" to strained))

    companion object {
        fun decode(raw: String): ThinkingPractice = runCatching {
            val row = AnchorJson.parse(raw) as Map<*, *>
            val cap = (row["cap"] as Number).toInt()
            val strain = (row["strain"] as Number).toInt()
            require(cap in listOf(2, 4, 6) && strain in 0..1)
            ThinkingPractice(cap, row["day"] as String, row["topic"] as String, strain)
        }.getOrDefault(ThinkingPractice())

        fun key(vararg parts: String): String {
            val bytes = AnchorJson.encode(parts.toList()).toByteArray(Charsets.UTF_8)
            return java.security.MessageDigest.getInstance("SHA-256").digest(bytes).take(16)
                .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        }

        // Preserve decimals, signs and arithmetic. Changing a number can change the whole prediction.
        private fun content(s: String) = s.filterIndexed { i, c ->
            val numeric = c in ".," && s.getOrNull(i-1)?.isDigit() == true && s.getOrNull(i+1)?.isDigit() == true
            numeric || !(c.isWhitespace() || c in "，。！？、；：“”‘’（）,.!?;:\"'()")
        }

        fun topicKey(topic: String) = key(content(topic))

        fun duplicate(text: String, previous: List<String>): Boolean {
            val fresh = content(text)
            return fresh.isBlank() || previous.any { content(it) == fresh }
        }

        fun standaloneAllowed(taskScope: String, role: String, assisted: Boolean) =
            taskScope.isEmpty() && role != "ask" && !assisted

        fun canReturn(originalScope: String, currentScope: String, tainted: Boolean, committed: Boolean) =
            !committed && !tainted && originalScope.isNotBlank() && originalScope == currentScope

        fun transferCard(topic: String, question: String, response: String, now: Long): FsrsCognitiveAsset =
            FsrsCognitiveAsset(
                id = "transfer_" + key(content(topic), content(question)), kind = MemoryAssetKind.THINKING_IF_THEN,
                topic = topic.take(32), promptStem = question.take(120),
                variantQuestion = "上次你问「" + question.take(64) + "」。换一个没练过的例子，原来的判断在哪个条件下会失效？",
                expectedAnswer = "上次的暂答（待核实）：" + response.take(65),
                ifThenRule = "先独立举新例，再核对原始材料和适用条件。不要把暂答当标准答案。",
                stabilityHours = 24.0, nextDueWallMs = now + 24 * UnifiedFsrsMemoryEngine.HOUR_MS,
                createdAtWallMs = now,
            )
    }
}

/** Exists only for one uninterrupted rally. A checkpoint is voluntary, never a penalty. */
class ThinkingRally {
    var count = 0
        private set
    private var asked = false
    private var answered = false
    private var steady = true
    private val moves = mutableSetOf<String>()

    data class Outcome(val position: Int, val keepGoing: Boolean, val progress: ThinkingPractice)

    fun record(
        pace: ThinkingPractice, limit: Int, day: String, topicKey: String, move: String,
        role: String, fresh: Boolean, helped: Boolean, seconds: Int, hasNext: Boolean,
    ): Outcome {
        count++
        val slow = seconds > 120
        steady = steady && !helped && fresh && seconds in 3..120
        if (role == "ask") asked = true
        if (role == "reply" && asked) answered = true
        moves.add(move)
        val keep = count < limit && hasNext && fresh && !helped && !slow
        val trained = !keep && limit == pace.capacity && steady && asked && answered && count == pace.capacity &&
            moves.size >= pace.capacity - 1
        val after = if (keep) pace else pace.observe(day, topicKey, trained, limit >= pace.capacity && (slow || helped))
        return Outcome(count, keep, after)
    }
}
