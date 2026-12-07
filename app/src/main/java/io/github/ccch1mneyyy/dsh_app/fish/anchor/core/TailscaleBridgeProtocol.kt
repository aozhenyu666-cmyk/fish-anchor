package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class TailscaleBridgeConfig(
    val host: String,
    val deepTutorApiPort: Int = 8001,
    val deepTutorWebPort: Int = 3782,
    val obsidianBridgePort: Int = 8765,
    val authToken: String = "",
    val autoSyncEnabled: Boolean = false,
)

data class InboundSyncPayload(
    val queuedPushes: List<QueuedAiPush>,
    val quizItems: List<OfflineSeedBank.SeedQuestion>,
    val serverMessage: String,
)

/**
 * Pure JVM-testable Tailscale cross-device protocol for linking Android 语锚 to PC DeepTutor & Obsidian Vault:
 * - Normalizes Tailscale / LAN hostnames & validates CGNAT 100.64.0.0/10 / MagicDNS `*.ts.net`.
 * - Generates Obsidian YAML-frontmatter Markdown safely targeting `01_Inbox_Raw/Yumao_Sync_<day>.md`.
 * - Parses inbound PC push cards + DeepTutor quiz items returned from `/api/sync`.
 */
object TailscaleBridgeProtocol {
    private val VALID_HOST_RE = Regex("^[a-zA-Z0-9.-]{2,120}$")
    private val IPV4_RE = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    fun normalizeHost(raw: String): String {
        var s = raw.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore('/')
            .substringBefore(':')
            .trim()
        if (s.isEmpty() || !VALID_HOST_RE.matches(s)) return ""
        return s
    }

    fun isLikelyTailscaleIp(host: String): Boolean {
        val clean = normalizeHost(host)
        if (clean.isEmpty()) return false
        if (clean.endsWith(".ts.net", ignoreCase = true)) return true
        val m = IPV4_RE.matchEntire(clean) ?: return false
        val o1 = m.groupValues[1].toIntOrNull() ?: return false
        val o2 = m.groupValues[2].toIntOrNull() ?: return false
        return o1 == 100 && o2 in 64..127
    }

    fun deepTutorApiHealthUrl(cfg: TailscaleBridgeConfig): String {
        val h = normalizeHost(cfg.host)
        return if (h.isEmpty()) "" else "http://$h:${cfg.deepTutorApiPort.coerceIn(1, 65535)}/docs"
    }

    fun deepTutorWebUrl(cfg: TailscaleBridgeConfig): String {
        val h = normalizeHost(cfg.host)
        return if (h.isEmpty()) "" else "http://$h:${cfg.deepTutorWebPort.coerceIn(1, 65535)}/"
    }

    fun obsidianHealthUrl(cfg: TailscaleBridgeConfig): String {
        val h = normalizeHost(cfg.host)
        return if (h.isEmpty()) "" else "http://$h:${cfg.obsidianBridgePort.coerceIn(1, 65535)}/health"
    }

    fun obsidianSyncUrl(cfg: TailscaleBridgeConfig): String {
        val h = normalizeHost(cfg.host)
        return if (h.isEmpty()) "" else "http://$h:${cfg.obsidianBridgePort.coerceIn(1, 65535)}/api/sync"
    }

    fun buildObsidianDailyNoteMarkdown(
        day: String,
        campaignName: String,
        task3d: String,
        usageLine: String,
        breakBankMin: Int,
        openRealTasks: List<String>,
        recentMemories: List<String>,
        updatedIso: String,
        dispatchSummaryLine: String = "",
    ): String {
        val safeCamp = campaignName.replace("\"", "'")
        val realBlock = if (openRealTasks.isEmpty()) "- 无积压现实待办" else openRealTasks.joinToString("\n") { "- [ ] $it" }
        val memBlock = if (recentMemories.isEmpty()) "- 暂无新增记忆碎片" else recentMemories.joinToString("\n") { "- $it" }
        val dispatchRow = if (dispatchSummaryLine.isNotBlank()) "\n- **调度与锁机统计**：$dispatchSummaryLine" else ""
        return """
---
title: "语锚每日同步 $day"
category: inbox_sync
status: raw_mobile_sync
created: "$day"
updated: "$updatedIso"
tags: [yumao, mobile-sync, tailscale]
sources: [fish-anchor-android]
summary: "$safeCamp | $usageLine | 放风存款 ${breakBankMin}m"
---

# 语锚移动端同步日志 · $day

- **主战役**：$campaignName
- **当前 3 日死任务**：${task3d.ifBlank { "待定" }}
- **今日 4 栏实测用时**：$usageLine
- **放风存款余额**：${breakBankMin}m$dispatchRow

## 未结现实事务
$realBlock

## 今日卡片验收与碎片沉淀
$memBlock
        """.trim() + "\n"
    }

    fun parseInboundSyncResponse(
        rawJson: String,
        nowWallMs: Long = System.currentTimeMillis(),
    ): InboundSyncPayload {
        val root = runCatching { AnchorJson.parse(rawJson) as? Map<*, *> }.getOrNull()
            ?: return InboundSyncPayload(emptyList(), emptyList(), "响应格式非 JSON")
        val serverMsg = (root["message"] as? String).orEmpty().ifBlank { "同步成功" }
        val pushes = ArrayList<QueuedAiPush>()
        (root["pending_pushes"] as? List<*>)?.forEachIndexed { idx, item ->
            val m = item as? Map<*, *> ?: return@forEachIndexed
            val title = (m["title"] as? String).orEmpty().trim()
            val body = (m["body"] as? String).orEmpty().trim()
            if (title.isNotEmpty() || body.isNotEmpty()) {
                pushes.add(
                    QueuedAiPush(
                        id = "pc_${nowWallMs.toString(36)}_$idx",
                        targetShell = GeminiBridgeParser.normalizeShell(m["shell"] as? String),
                        title = title.ifBlank { "电脑端协同追问" },
                        body = body.ifBlank { title },
                        createdWallMs = nowWallMs,
                        expiresWallMs = nowWallMs + 24 * 3600_000L,
                    ),
                )
            }
        }
        val quizzes = ArrayList<OfflineSeedBank.SeedQuestion>()
        (root["quiz_items"] as? List<*>)?.forEachIndexed { idx, item ->
            val m = item as? Map<*, *> ?: return@forEachIndexed
            val stem = (m["stem"] as? String).orEmpty().trim()
            val answer = (m["answer"] as? String).orEmpty().trim()
            val opts = (m["options"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            if (stem.isNotEmpty() && answer.isNotEmpty() && opts.size >= 2) {
                quizzes.add(
                    OfflineSeedBank.SeedQuestion(
                        id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: "pc_quiz_${nowWallMs}_$idx",
                        topic = (m["topic"] as? String).orEmpty().ifBlank { "DeepTutor 同步题" },
                        stem = stem,
                        options = opts,
                        answer = answer.take(1).uppercase(),
                        analysis = (m["analysis"] as? String).orEmpty().ifBlank { "来自电脑端题库联动" },
                    ),
                )
            }
        }
        return InboundSyncPayload(
            queuedPushes = pushes.take(GeminiBridgeParser.MAX_QUEUED_PUSHES),
            quizItems = quizzes.take(20),
            serverMessage = serverMsg,
        )
    }

    fun generatePcBridgePythonScript(): String = """
#!/usr/bin/env python3
\"\"\"
语锚 (Fish Anchor) <-> Obsidian Vault / DeepTutor 零依赖跨端桥接服务
启动方式：python yumao_pc_bridge.py --vault "C:\\Users\\你的用户名\\Documents\\antigravity\\mysterious-galileo" --port 8765
配合 Tailscale 使用：手机端填写电脑的 Tailscale IP (100.x.y.z) 即可在 4G/Wi-Fi 下双向自动同步！
\"\"\"
import argparse, json, os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

def make_handler(vault_dir, token):
    inbox_dir = os.path.join(vault_dir, "01_Inbox_Raw")
    outbound_file = os.path.join(vault_dir, "02_Staging_Review", "yumao_outbound_pushes.json")
    os.makedirs(inbox_dir, exist_ok=True)

    class Handler(BaseHTTPRequestHandler):
        def _send(self, code, obj):
            body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def do_GET(self):
            if self.path.startswith("/health"):
                self._send(200, {"ok": True, "vault": vault_dir})
            else:
                self._send(404, {"ok": False, "error": "not found"})

        def do_POST(self):
            if self.path != "/api/sync":
                return self._send(404, {"ok": False, "error": "not found"})
            if token and self.headers.get("X-Yumao-Token", "") != token:
                return self._send(403, {"ok": False, "error": "invalid token"})
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(length).decode("utf-8", errors="replace")
            data = json.loads(raw or "{}")
            name = os.path.basename(data.get("filename") or f"Yumao_Sync_{data.get('day', 'today')}.md")
            target = os.path.join(inbox_dir, name)
            with open(target, "w", encoding="utf-8") as f:
                f.write(data.get("markdown", ""))
            outbound = {}
            if os.path.exists(outbound_file):
                try:
                    with open(outbound_file, "r", encoding="utf-8") as f:
                        outbound = json.load(f)
                    os.remove(outbound_file)
                except Exception:
                    outbound = {}
            self._send(200, {
                "ok": True,
                "message": f"已写入 {name}",
                "pending_pushes": outbound.get("pending_pushes", []),
                "quiz_items": outbound.get("quiz_items", []),
            })

    return Handler

if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--vault", required=True, help="Obsidian Vault 根目录路径")
    p.add_argument("--port", type=int, default=8765)
    p.add_argument("--token", default="")
    args = p.parse_args()
    srv = ThreadingHTTPServer(("0.0.0.0", args.port), make_handler(args.vault, args.token))
    print(f"Yumao PC Bridge listening on 0.0.0.0:{args.port} -> {args.vault}/01_Inbox_Raw")
    srv.serve_forever()
    """.trim()
}
