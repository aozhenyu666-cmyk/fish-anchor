# 语锚重构版（`v27.0.1`）全功能清点、错位体检与 Gemini 联合优化交接总档

> **适用范围**：本文件为**公开脱敏版**，可直接丢给手机端 / 网页端 Gemini（或其他评审 AI）做联合审阅与架构拍板。  
> **基准代码**：仓库 `fish-anchor` 分支 `refactor/companion-next-v27`（当前 `v27.0.1` / `f869676`），对照原基线 `main`（`v26.13.1` / `7d42826`）与 PC 端 `pc-hub/server.py`（`Agent2API` 反代中继）。  
> **定位一句话**：**不粉饰半成品。** 当前 `v27.0.1` 是一个干净能编译的 3-Tab 极简外壳，但**砍错了大动脉、听错了外部网关名**；这份清单把“现有什么 / 丢了什么 / 错了什么 / 待拍板什么”一次性摊平。

---

## 零、直接复制给 Gemini 的首条联合审阅 Prompt

```markdown
你现在担任我的「首席产品架构师 + Android 执行系统红队审稿人」。请完整阅读我提供的这份《语锚重构版 v27.0.1 全功能清点、错位体检与联合优化交接总档》，和我一起敲定下一版（v27.1）的精确施工方案。

【系统不可动摇的终局定位】
语锚不是被动待办清单，也不是纯聊天壳。它是一个「三位一体」的个人执行系统：
1. 手机守卫（防娱乐偷跑、系统级冻结、真实用时、无障碍自愈）
2. 主动调度器（后台多维并行衰减上浮 + 主动弹窗/全屏接管 + 杂事物理隔离）
3. 严肃验收器（防 3 分钟糊弄/偏题，同时遵守“最多打回 1~2 次必降档”防烦躁掀桌）

【我的真实使用约束（产品边界，勿说教）】
- 注意力容易在 10 分钟内跳频，启动阻力大；无外部主动推力时，待办和复盘会静默烂掉。
- 存在极窄安全带：门禁太软 3 分钟就会糊弄过去；门禁太死或连续打回太多次会烦躁掀桌卸载。
- 高危逃避模式：借“改造工具/调架构/和 AI 空聊”替代真实主线交付（曾出现单日聊 AI 200m+、真实学习 <10m）。
- AI 底座需求：我已在电脑端部署了 `Agent2API`（OpenAI 兼容的多模型反代聚合网关，端口 `:3065/v1`）。我希望手机端直接粘反代 URL + 网关 Key 就能用（带多模型故障自动切备），不要再强行搞一套莫名其妙的第三方碎片拉取器。

【绝对红线】
1. 严禁客套、廉价夸奖或讲正确废话。
2. 严禁提议重新做回 14 个碎 Activity + 8 套 WebView + 11 万行代码的老怪物。
3. 禁止本轮直接输出大段 Kotlin 业务代码；先帮我把「保留/补回/砍掉/修改」的架构与交互定死。

【请严格按这 6 块输出你的优化裁决】
1. 一刀见血判定：当前 v27.0.1 距离“能真机扛住 14 天不卸载且真能逼我干活”还差哪 3 个最致命零件？
2. 主动弹窗体系设计：`LiveEnforcerGateActivity`（Gemini Live 强制主动门禁 / 15m 空转破冰 / 无障碍掉线修复）如何回归，且不复发“5 秒断线锁死掀桌”与“幽灵通知误判”？
3. AI 反代极简接线方案：手机端直连 `Agent2API` 反代（粘贴 BaseURL + Key + 故障切备模型链）vs 同时保留 PC 中枢（同步 / 冷裁判 / SSE 推流）怎么选最小集？原 `AgentRApiClient` 去留？
4. 验收器防糊弄牙齿方案：如何在不回到“死板关键词猜谜 + 120s 超时卡死”的前提下，把防偏题冷裁判、6 题快通、FSRS 隔日抽查精准补回？
5. 页面拓扑终局图：严格锁定总 Activity ≤ 3、主底栏 = 3 Tab，列出每个页面/弹窗/抽屉的职责和唯一主按钮。
6. 可直接发给编程 AI 执行的《v27.1 精确施工清单》（分 P0/P1，每项注明改哪个模块、保留什么底线、如何真机验收）。
```

---

## 一、实话实说：当前 `v27.0.1` 为什么只是半成品（三大错位诊断 `[代码实证]`）

当前 `refactor/companion-next-v27` 把原仓 `v26.13.1`（`158` 个 Kotlin 文件 + `31` 个前端资产 = **`110,248` 行**）压缩到了 `34` 个 Kotlin 文件（`7,972` 行）+ `4` 个前端资产（`1,443` 行）= **`9,415` 行**（`-91.5%`），并修复了启动 `insetsController` 闪退。**但代码跑通了，灵魂砍没了**：

1. **定位错位：从「手机守卫 × 主动调度器 × 严肃验收器」退化成了被动待办壳**
   - `v27.0.1` 的核心逻辑只在**你主动打开 App 时**才显现（3-Tab 里看衰减分、点按钮开计时、发一句话聊乒乓）。
   - 对“想不起来就不开 App、一卡壳就跳走刷手机”的真实场景，它**失去了主动敲门、锁屏接管、破冰拉回、强督促 Gemini Live 在线**的核心能力。
2. **听错网关：把电脑端 `Agent2API` 反代网关误听成了「`Agent R API` 碎片轮询器」**
   - `[代码实证]` 在原 `pc-hub/server.py` 与 `TailscaleBridgeProtocol.kt` 中，真正的架构是：电脑端常驻 **`Agent2API`（`:3065/v1`）多模型反代聚合网关**（聚合同族/跨厂商 50+ 激活模型），由 PC 中枢 `:8765` 的 `/api/ai/chat/completions` 与 `/api/ai/models` 提供统一反代与**故障自动切备**。
   - `v27.0.1` 却照着语音转写错字新写了一个 `AgentRApiClient.kt`（去轮询 `/api/v1/fragments` 拉文字碎片），同时把 **`TailscaleBridgeClient`、`TailscaleBridgeProtocol`、`AutoProvisionEngine`、`/api/ai` 熔断切备、SSE `/api/stream` 秒推、`/api/verify/rubric-judge` 冷裁判** 全删了。
3. **减法砍到大动脉：核心主动弹窗、硬件真值、严肃验收三件套全缺位**
   - 被砍掉的不是废代码，而是原 `main` 最关键的 4 根柱子：
     - **`LiveEnforcerGateActivity.kt`**（4 模式全屏强制主动门禁）；
     - **`AnchorLiveSignalSensor.kt` + `GeminiLiveProbe.kt`**（Shizuku 内核 + 麦克风/投屏/相机硬件交叉判真，防幽灵通知假在线）；
     - **`FocusSanctuaryActivity.kt` + `ProactivePopupActivity.kt` + `GlobalDispatchGovernorEngine.kt`**（主动接管圣殿页 + 防冲突弹窗总闸）；
     - **`VerificationSubmitActivity.kt` + `Stage2RubricProtocol.kt` + `QuizSprintVerificationEngine.kt`**（防偏题冷裁判 + 四轨分离验收 + 6 题快通 + FSRS 隔日抽查）。

---

## 二、电脑端 `Agent2API` 反代架构真相与极简接线对照 `[代码实证]`

原设计里电脑端本来就有一套跑通的反代与中枢（见 `pc-hub/server.py` 与 `main:core/TailscaleBridgeProtocol.kt`）：

```text
[电脑端 · 已存在]
  Agent2API (:3065/v1) ─── 聚合 50+ 模型（OpenAI 兼容 /models & /chat/completions）
          │
          ├── 方案 1（极简直连反代 · 零 PC 中枢耦合）
          │     手机端只需粘贴：反代 BaseURL（如 https://<your-agent2api-proxy>/v1）+ Gateway Key
          │     └─► 手机直打 /models 与 /chat/completions，自带有序备选模型数组做故障自动切备
          │
          └── 方案 2（连回现有 PC 中枢 :8765，可通过 Tailscale / 反向代理暴露）
                ├── GET  /api/ai/models                 -> 列出 Agent2API 激活模型
                ├── POST /api/ai/chat/completions       -> 带熔断切备的模型中继（主模型超时/报错自动切备）
                ├── POST /api/verify/rubric-judge       -> PC 语义冷裁判（3.95s 超时自动降级，防偏题/糊弄）
                ├── POST /api/sync                      -> 双向同步银行余额 / 实测用时 / 主线状态
                ├── GET  /api/stream                    -> SSE 实时秒推（PC 新指令 1s 内到达手机）
                └── GET  /api/vault/brief               -> 回读知识库活跃战役与交接卡
```

**当前 `v27.0.1` 的缺口**：
- 只有单条 `DeepSeekPingPongEngine.kt`（单一 BaseURL + 单一模型名，**无多模型熔断切备链、无 401/网关缺 Key 友好提示、无 `8s` 短超时防卡死保护、无冷裁判接口**；实际 `readTimeout = 20_000ms`）。
- 误造了 `AgentRApiClient.kt`（轮询 `/api/v1/fragments`），如果用户以后不需要第三方新闻/邮件碎片拉取，它纯属冗余；若需要保留 Gmail/外部碎片投递，应明确降为可折叠可选开关，**不得占主位、不得取代 `Agent2API` 反代入口**。

---

## 三、全量功能清点与对比总账（`v26.13.1 main` vs `v27.0.1`）

### 域 A · 主动门禁与强制弹窗（语锚的“主动灵魂”）

| 编号 | 功能模块 | 原 `v26.13.1 (main)` 状态 | 当前 `v27.0.1` 现状 | 缺失 / 风险诊断 | 建议（待联合拍板） |
| :--- | :--- | :--- | :--- | :--- | :--- |
| A-01 | **Gemini Live 强制主动门禁** (`LiveEnforcerGateActivity`) | 4 模式全屏亮屏/锁屏上浮拦截：`MODE_LIVE_REQUIRED`（Live 恢复 1s 内自动消门）/ `MODE_HARD_BLOCK` / `MODE_A11Y_REPAIR_REQUIRED` / `MODE_IDLE_ICEBREAKER` | **已整页删除**。仅剩 `AnchorGuardianService` 30s 顶部非阻塞条 + 90s 软跳回 `P04` | **致命缺失**：切出工作任务后没有真正意义上的强制主动弹窗与 10s 断点破冰 | **必补回**（重绘为清冷瓷白 `DESIGN.md` 样式，保留“禁 5s 误杀 + 温和缓冲窗 + 恢复秒消”） |
| A-02 | **Live 硬件交叉真值判据** (`AnchorLiveSignalSensor` + `GeminiLiveProbe`) | Shizuku 内核采集 + 麦克风/虚拟屏/相机交叉仲裁，拦截“状态栏幽灵残留通知”假在线 | **已删除**。仅读 `AnchorLiveNotifListener` 通知文本，未接入 `LiveTruthArbiter` 仲裁器 | `LiveSignalParsers.kt` 虽保留了纯解析器，但无硬件采样喂入 → 通知残留会误判在线 | **必补回轻量版**（直接喂现有 `ShizukuLiveDumpParser` + `LiveTruthArbiter`） |
| A-03 | **主动接管圣殿页** (`FocusSanctuaryActivity`) | 专注时段主动全屏接管：10m 热身圆环 + 6 题快通 + 思维 Skill + 4×2 白名单网格 | **已删除**。只剩被动打开的 `P04` 倒计时页（无白名单快捷跳、无过关菜单） | 少了“一打开就被接管进入 1 个具体动作”的物理抓手 | **并入 `P04` / 门禁统一视图**（保留 10m 环 + `其他过关方式` 抽屉 + 4×2 白名单，不新建 8 套 WebView） |
| A-04 | **主动问责弹窗 + 防冲突总闸** (`ProactivePopupActivity` + `GlobalDispatchGovernorEngine`) | 6 种视觉原型主动弹窗 + 统一限频总闸协调 5 套后台触发源（含静音窗/连 ignor 退让） | **已删除**。无主动问责弹窗，无全局调度总闸（仅 1 条每日清淤闹钟） | 易回归“要么彻底装死不弹，要么乱弹打扰”两极 | **精简补回**（1 套极简弹窗模板 + 1 个轻量节流总闸） |
| A-05 | **无障碍掉线修复门** (`MODE_A11Y_REPAIR_REQUIRED`) | OriginOS 杀掉无障碍时弹修复门，重绑后自动消失 + `A11ySelfHealer` | 仅留 `A11ySelfHealer`（靠 Shizuku 尝试自愈），**无前台修复提示门** | Shizuku 离线时用户根本不知道守卫已瞎 | **并入 A-01 门禁模式之一** |

### 域 B · 手机底层守卫与三档锁

| 编号 | 功能模块 | 原 `v26.13.1 (main)` 状态 | 当前 `v27.0.1` 现状 | 缺失 / 风险诊断 | 建议（待联合拍板） |
| :--- | :--- | :--- | :--- | :--- | :--- |
| B-01 | **宪法豁免 + Shizuku 冻结** (`ProtectedAppPolicy` + `EntertainmentFreezeController`) | 动态输入法、相机/扫码/2FA 永久免疫；仅对纯娱乐执行 `pm suspend --user 0` | **已完整移植**（含 `sanitizeTier3OnlyFreezeTargets`） | 无明显回退；真机 Shizuku 权限仍待实测 | **保留** |
| B-02 | **三档锁 + 单一工作日真相源** (`ThreeTierLockEngine` + `DayModeTruthEngine` + `RewardRedemptionEngine`) | 绝对白名单 / 限额缓冲 / 娱乐黑名单 + 10m 碎切防绕过 + 忙闲动态兑换倍率与防连兑冷却 | **已完整移植** + 接入 `BlockGateActivity` | **缺失 UI 管理页**：`P03` 不能勾选编辑黑名单/缓冲/白名单 App（只能看数量） | **补轻量 App 分档选择器**（弹窗勾选即可，不再做独立 Activity） |
| B-03 | **真实前台用时双源统计** (`A11yUsageStopwatch` + `UsageStatsCollector`) | 无障碍秒表 + 系统 `UsageStatsManager` 取每包最大值（防 OriginOS 归零） | **已完整移植** | **缺失工具分类纠偏**：`P02` 仅 4 色汇总条，未展开 Top 8 明细与 `meta_tool` / `ai_chat` 单独桶（防把“改工具/聊 AI”算成正事） | **补 Top 8 展开 + 拆 `造工具/AI` 桶** |
| B-04 | **夜间双阶段宵禁** (`NightCurfewAndBudgetEngine`) | 22:30 过渡锁 / 23:30 硬锁 + 周五/六夜豁免 | **已删除执行器**（`DayModeTruthConfig` 里有字段，但无闹钟与门禁拦截执行） | 深夜意志力归零时没有软件第一道刹车 | **补回闹钟触发 + 接 A-01 门禁** |
| B-05 | **时间银行统一规则与防白送** | 曾因多套上限（120/180/360）+ 白送 60m 底薪导致稀缺性失效 | `NextPrefs` 单一 `breakBankMin`（默认 12m，上限 180m），仅 `PASS`/`CONVERGE` 入账 | 仍需确认上限统一为 `120m`、初始值与 PC 端是否同步 | **统一锁 `120m` 单钱包** |

### 域 C · 多维事务调度器（`v27` 新核心资产）

| 编号 | 功能模块 | 原 `v26.13.1 (main)` 状态 | 当前 `v27.0.1` 现状 | 缺失 / 风险诊断 | 建议（待联合拍板） |
| :--- | :--- | :--- | :--- | :--- | :--- |
| C-01 | **4 表 SQLite 单一数据脊柱** (`NextDb.kt`) | 26 张割裂旧表 | **已落地**：`matters`（Trigger 死锁 `MAINLINE ≤ 3`、CHECK 锁 `TOOL_MOD ≤ 15%`）、`matter_fragments`、`active_slot`、`pingpong_threads` | **优势资产**，结构干净且 WAL/FK 正常；但未与旧版 FSRS 复测字段打通 | **核心保留**（按需补轻量 `next_review_ms` 复测字段） |
| C-02 | **5 因子停滞衰减自动上浮** (`MatterSchedulerEngine.kt`) | 无此引擎（靠多套互相冲突的仲裁器） | **已落地**：`S_idle(40) + U_due(35) + Q_lag(15) + B_intel(10) - P_tool_cap(30)` | **未接入主动弹窗/门禁**！现在只在打开 App 时静默排个序，衰减爆表不会主动敲门 | **接进 A-01 主动门禁与 15m 空转破冰** |
| C-03 | **主线/杂事物理分轨 + 15m 清淤槽** | 无独立杂事隔离池 | **已落地**：工作时段静默收进 `CHORE` 池，每日定时闹钟推 `P06` 逐件清淤 | 需真机验清淤闹钟与通知点击直跳 `P06` | **保留** |
| C-04 | **碎片挂载脉络** (`matter_fragments` + 分享接收) | 散落在全局收件箱/日志表 | **已落地**：系统 `ACTION_SEND` + 监控通知（微信/QQ/Gmail/Boss）落 `INBOX`，`P05` 可时间线查看/改挂 | 归类依赖单模型 Key，且没接 `Agent2API` 切备链；未按“P3 冰柜”保持克制 | **保留基础挂载，不扩建重管道** |

### 域 D · 验收器与防糊弄/防掀桌闭环

| 编号 | 功能模块 | 原 `v26.13.1 (main)` 状态 | 当前 `v27.0.1` 现状 | 缺失 / 风险诊断 | 建议（待联合拍板） |
| :--- | :--- | :--- | :--- | :--- | :--- |
| D-01 | **截图物理取证** (`HardVerificationEngine` + `ScreenshotHandoffHelper`) | 20m 新图新鲜期 + SHA-256 去重 + 64 位 aHash 汉明距 ≥ 5 + 9m 冷却墙 | **核心已保留**，但 `enforceCooldownWall` 在 `MainActivity.kt` 中默认未开启 `true` | 防重交可用，但 `9m` 间隔墙未启用可能允许连续刷交 | **补齐开关/默认策略确认** |
| D-02 | **三档收敛判决与防死锁** (`ConvergentVerdictEngine`) | `StructuredDebateJudgeEngine` 四槽 + 2 轮降档（仅护 1 个页） | **已落地**：`PASS` / `CONVERGE` / `RETRY`，数据库硬约束 `retry_count BETWEEN 0 AND 1` | 优点是绝不无限死循环；缺点是**无 Key 时本地兜底过于宽松（写满 12 字就 `PASS`，易被糊弄！）** | **保留 ≤1 次打回铁律，补强语义裁判防偏题** |
| D-03 | **防偏题语义冷裁判** (`Stage2RubricProtocol` + PC `/api/verify/rubric-judge`) | 三级瀑布：`PC 冷裁判(3.95s) → 手机直连 API(8.5s) → 本机兜底`（专拦“标题做题、内容写装软件”） | **已删除**。无 `8s` 短超时保护（当前 `readTimeout=20s`），无 `quote` 归一化，无偏题拦截 | 正是之前实盘 `id=2` 暴露的真漏洞 | **必须补回轻量版**（直连 `Agent2API` 短超时 `8s` + 专拦偏题） |
| D-04 | **四轨分离验收 & 6 题快通** (`QuizSprintVerificationEngine`) | 物理拆开执行/理解/独立/迁移；6 题对 ≥2/3 核销执行切片但不消 FSRS 盲区 | **已整块删除**（同时砍掉了 821KB 离线静态题库） | 失去“不想拍截图/写文字时的零摩擦客观快通”，只剩自由文本交卷 | **请 Gemini 与用户拍板**：是保持“极简截图+口述+Live”，还是补一个轻量外部题源/6 题快通？ |
| D-05 | **FSRS 隔日闭卷抽查** (`UnifiedFsrsMemoryEngine`) | 错因与盲区进入 FSRS 队列，隔天换变式复测 | **仅存 `echo_flaw` 文本条**（只在碎片模态推最新 1 条，无遗忘曲线间隔排期） | 无法验证“昨天学会今天合书还会不会” | **按需加极简 3 字段间隔复测**（`due_ms`/`interval_d`/`reps`） |

### 域 E · 外部 AI 反代网关与 Gemini Live 联通

| 编号 | 功能模块 | 原 `v26.13.1 (main)` 状态 | 当前 `v27.0.1` 现状 | 缺失 / 风险诊断 | 建议（待联合拍板） |
| :--- | :--- | :--- | :--- | :--- | :--- |
| E-01 | **PC `Agent2API` 多模型反代网关** (`:3065/v1` / `/api/ai/*`) | PC 中枢代理 `Agent2API` + 主备模型链自动熔断切换 + `/api/ai/models` 列表拉取 + 401/缺 Key 友好提示 | **已丢失！** 只剩单模型 `DeepSeekPingPongEngine`（无切备数组、无 `Agent2API` 预设与一键填入体验） | **本次最大需求误读**！用户要的就是粘贴电脑 `Agent2API` 反代地址 + Key 直接开用 | **P0 必重构**：升级为 `Agent2ApiClient`（单 BaseURL + Key + 有序 fallback 模型链 + `8s` 短超时 + 复用 `ApiProviderPresets`） |
| E-02 | **PC 中枢双向同步与 SSE 秒推** (`TailscaleBridgeClient` / `/api/sync` / `/api/stream` / `/api/vault/brief`) | 手机↔PC 银行/用时/指令双向同步、SSE 1s 推流、Obsidian 战役回读 | **已整块删除** | 若仍需电脑端联动/知识库回读/冷裁判，目前完全断连 | **请拍板**：仅要 `Agent2API` 反代，还是恢复轻量 PC 中枢 3 接口（`/api/sync` + `/api/ai` + `/api/verify/rubric-judge`）？ |
| E-03 | **Gemini Live 满弹药直拉与回执抓取** (`AnchorA11yService`) | 无屏直拉 `VisualInterpreterShortcutActivity` + 通知栏「共享屏幕」直触 + `ACTION_SET_TEXT` 填简报 + 退出自底向上抓回复 | **已精简移植**（保留核心链路，去掉了 80s 假保活 TTS） | 缺 `LiveTruthArbiter` 硬件判真（见 A-02）；缺多模态切模断点保持（点火/陪练/深聊/观察/收尾） | **保留并接入 A-01 / A-02** |
| E-04 | **误建的 `AgentRApiClient.kt`（`/api/v1/fragments` 轮询）** | 原代码不存在；仅存在预留的 `gmailForwardingEnabled = false` 开关 | 已按真实 HTTP 写出（支持自定义 URL/Headers/Method/Auth/轮询/限频，且解除了硬编码禁用） | **概念混淆**：把用户的 `Agent2API` 反代听成了 `Agent R API` 碎片拉取 | **请拍板**：保留为折叠可选「外部 Webhook/邮件源」，还是直接删除瘦身？ |

### 域 F · 页面拓扑与视觉系统（`DESIGN.md`）

| 编号 | 功能模块 | 原 `v26.13.1 (main)` 状态 | 当前 `v27.0.1` 现状 | 缺失 / 风险诊断 | 建议（待联合拍板） |
| :--- | :--- | :--- | :--- | :--- | :--- |
| F-01 | **Activity 与 WebView 总量** | 14 Activity + 1 Alias + 8 套独立 WebView（总 11 万行，双壳 `!important` 打架） | **2 Activity + 1 套 WebView（3 Tab + 4 抽屉，共 7 视图，9.4k 行）** | 轻盈干净，**绝不能退回 8 套 WebView**；唯一欠缺是「主动门禁/接管页」的原生承载体 | **严控 ≤ 3 Activity**：`MainActivity`（3 Tab）+ `EnforcerGateActivity`（合并主动 Live 门禁 + 黑名单阻断 + 15m 破冰 + 无障碍修复） |
| F-02 | **视觉美学与 Liquid Glass** (`DESIGN.md`) | 米色 `#F4F1EA` 与 `!important` 补丁混杂，多屏色系漂移 | **已对齐**：`#F5F6F8` 瓷白底、无框 `22px` 纯白卡、1.8px 离线 SVG、零 `!important`、零 Emoji、零悬浮球、顶部安全区 Toast | 缺 `P03` 的 App 分档列表弹窗与 `P02` 的用时 Top 8 展开；缺 `v27.0.1` 崩溃自显已补 | **死守 `DESIGN.md` 不退化** |

---

## 四、当前 `v27.0.1` 已落地文件全景（共 `34` 个 `.kt` + `4` 个前端资产，`9,415` 行）

供 Gemini 快速掌握“目前手里已经焊好且编译通过的零件有哪些”：

- **应用入口（1）**：`YumaoApplication.kt`（87L，含 `last_crash.txt` 崩溃黑匣子）
- **`core/` 纯 JVM 引擎（10）**：
  - `ProtectedAppPolicy.kt`（444L，宪法豁免 + `pm suspend` 命令生成）
  - `LiveSignalParsers.kt`（420L，Shizuku dump/通知信号解析 + `LiveTruthArbiter` — **尚未被服务层实时喂入**）
  - `ThreeTierLockEngine.kt`（413L，工作日真相源 + 三档锁 + 10m 防碎切 + 动态兑换倍率）
  - `UsageModels.kt`（409L，用时分桶聚合）
  - `RuntimePolicyModels.kt`（384L，热配置模型，已解除硬编码禁用）
  - `MatterSchedulerEngine.kt`（210L，5 因子衰减上浮 + 3 模态推荐）
  - `AnchorJson.kt`（203L，纯 Kotlin JSON 编解码）
  - `ConvergentVerdictEngine.kt`（202L，三档判决 + `retry<=1` 强制降档）
  - `ApiProviderPresets.kt`（163L，OpenAI 兼容预设与 `/models` 解析 — **可复用给 `Agent2API`**）
  - `HardVerificationEngine.kt`（100L，20m 新鲜期 + SHA-256 + 64 位 aHash）
- **`data/` 持久化（3）**：`NextDb.kt`（564L，4 表 SQLite + WAL + 触发器）、`NextPrefs.kt`（261L）、`RuntimePolicyStore.kt`（141L，带 20 版快照回滚）
- **`service/` & `overlay/`（18）**：`DeepSeekPingPongEngine.kt`（462L，需升级为 `Agent2API` 反代切备引擎）、`AnchorA11yService.kt`（370L）、`AgentRApiClient.kt`（269L，**错位新建模块**）、`A11yUsageStopwatch.kt`（253L）、`AnchorLiveNotifListener.kt`（215L）、`RefreezeAlarmReceiver.kt`（206L）、`ShizukuProbeClient.kt`（196L）、`MicroBlockService.kt`（185L）、`AnchorGuardianService.kt`（184L）、`UsageStatsCollector.kt`（144L）、`EntertainmentFreezeController.kt`（133L）、`LiveSoftKeepaliveBanner.kt`（128L）、`YumaoShizukuUserService.kt`（91L）、`ScreenshotHandoffHelper.kt`（80L）、`ServiceRevivalCoordinator.kt`（45L）、`YumaoKeepAliveJobService.kt`（36L）、`A11ySelfHealer.kt`（18L）、`YumaoDeviceAdminReceiver.kt`（17L）
- **`ui/`（2）**：`MainActivity.kt`（748L，单 WebView 宿主，含 `NextJsBridge` 与 `insetsController` 安全修复）、`BlockGateActivity.kt`（191L，被动黑名单拦截页）
- **`assets/next/`（4）**：`app.js`（568L）、`components.css`（439L）、`index.html`（406L）、`tokens.css`（30L）

---

## 五、请「用户 × Gemini」联合裁决的 6 大核心命题

1. **主动门禁（`LiveEnforcerGateActivity`）怎么回来才既狠又不掀桌？**
   - 例如：什么条件才弹全屏锁屏门禁（工作时段开黑名单？切片中 Live 掉线超 `60s` / `90s`？主线衰减 ≥ 60 且静止超 15m？夜间 23:30 宵禁？A11y 掉线？）？
   - 取消门禁的“唯一出口”是什么（重连 Live 秒消 / 点 10m 微起手 / 消耗时间银行）？
2. **「圣殿主动接管页」还要不要独立保留，还是直接跟 `EnforcerGateActivity` / `P04` 合一？**
   - 底线建议：总原生 Activity ≤ `2~3` 个（绝不重回 `14` 个）；把 `Live` 强制门禁 + 黑名单阻断 + 15m 破冰 + A11y 修复全收进 **1 个多模式原生门禁页**。
3. **`Agent2API` 反代接线怎么定最小集？**
   - **选项 A（纯反代极简）**：手机只填 1 组 `Agent2API BaseURL + Key + 主备模型链`（如 `gemini-3-flash → deepseek-v4.1-flash → glm-5.3-flash`），完全不依赖 PC 中枢 `:8765`。
   - **选项 B（反代 + PC 轻量中枢 3 接口）**：保留直连 `Agent2API` 入口，同时可选接回 PC 中枢 `/api/sync`（银行/用时同步）、`/api/verify/rubric-judge`（冷裁判）与 `/api/stream`（SSE 秒推）。
   - 同时拍板：**`AgentRApiClient.kt`（碎片轮询器）是删掉，还是留作折叠可选通道？**
4. **验收器防糊弄的最小牙齿是什么？**
   - 是否把“无 Key 时写 12 字就 `PASS`”收紧为：在线走 `Agent2API` **8s 短超时防偏题冷裁判**（查“目标标题 vs 汇报内容”是否偷换）；离线只允许「新鲜截图」或「具体数字/步骤痕迹」过关；同时死守 `retry_count <= 1` 防死循环？
   - **6 题快通**和**FSRS 隔日抽查**本期要不要补？如果补，题源放哪里（不塞回 821KB 死 JSON）？
5. **如何把 `v27` 最大的优点（停滞衰减 + 杂事隔离）真正咬合进“主动弹窗”？**
   - 建议路径：工作时段手机闲置/解锁且有主线 `decay_score >= 50` 时，不弹琐碎杂事，**直接把衰减最高的 1 条主线 + 最新 1 条线索塞进主动破冰门禁和 Live 满弹药简报里**。
6. **总代码体量与停火线怎么锁？**
   - 建议硬顶：`v27.1` Kotlin 总行数控制在 `≤ 13,000` 行（仅原版 ~1/8），`Activity ≤ 3`，`WebView 套数 = 1`，**做完立刻上真机锁代码 14 天采数，严禁边用边大改**。

---

## 六、审阅后回传施工指令模板（和 Gemini 聊完直接填好发我）

```markdown
【v27.1 拍板施工单】
1. 主动门禁回归范围：勾选 [ ] Live掉线强制门(阈值__s)  [ ] 黑名单全屏阻断  [ ] 15m空转破冰  [ ] 夜间宵禁  [ ] A11y掉线修复门
2. 硬件真值仲裁： [ ] 接入 ShizukuLiveDumpParser + LiveTruthArbiter 防幽灵通知
3. AI 反代方案： [ ] 仅直连 Agent2API 反代（多模型熔断切备链） / [ ] 同时接回 PC 中枢(:8765) sync+rubric+SSE
4. 误建的 AgentRApiClient： [ ] 保留为折叠可选开关 / [ ] 直接删除
5. 验收器强化： [ ] 8s短超时防偏题冷裁判  [ ] 启用9m冷却墙  [ ] 极简3字段FSRS复测  [ ] 6题快通（题源：__）
6. 补回的小UI缺口： [ ] P03 App三档勾选选择器  [ ] P02 Top8用时+拆造工具/AI桶  [ ] 圣殿4x2白名单格并入P04/门禁
7. 时间银行上限统一为：____m（初始 ____m）
8. 其它必须删/加/改的唯一事项：____
```
