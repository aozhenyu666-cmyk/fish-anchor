# 语锚·静默 (FishAnchor)

纯 Kotlin 极简原生独立端（`io.github.ccch1mneyyy.dsh_app.fish.anchor`，无 Flutter / 无 Node.js / 无 PRoot），把手机收轻为 **底网变砖锁状态机 + Gemini 双模态引导 + 剪贴板防重放验收器 + 本地账本**。

## 核心特性

- **彻底变砖模式 (`pureBrickMode`)**：支持关闭一切娱乐与旁路出口（可选连电话/短信/桌面也一并锁死），仅保留角落 **长按 15 秒** 高摩擦应急出口（自动记入不可删减审计账本）。
- **3 分钟强制静默原地翻转 (`SILENCE_3M` → `FLIP_CHOICE`)**：定时节点（默认 `08:30` / `21:30`）、白昼随机抽查（`45–110 分钟`）、或连续撞锁 3 次触发黑屏静默，倒计时结束原地翻转至唯一决策页（无跳过/关闭键）。
- **Gemini 文字/交图 ↔ Live 盯梢双模态**：
  - **文字/交图 (`GEMINI_TEXT_PASS`)**：限时 10 分钟，自动写入带一次性 4 位验证码的 `【DFY_BRIEF】`，并动态联动放行 vivo/Android 相机、相册、截屏与代理；
  - **Live 盯梢 (`GEMINI_LIVE_WATCH`)**：移植完整多路信号融合（Shizuku / FGS / 流量 / 通知 / 无障碍）、95s 静默心跳、耳机掉麦召回、侧边提词胶囊；Live 结束自动给 3 分钟文字收口窗。
- **防作弊双向剪贴板协议 (`【DFY_PASS】`)**：宽容正则抽取、2 槽一次性 Nonce 防重放、**35 秒内 Gemini 前台来源校验**（拒收备忘录手打假回执）、单次与每日奖励上限截断；连续 2 次空手而归触发 20 分钟 Gemini 冷却。
- **离线保底任务 (`FALLBACK_TASK`)**：内置 18 道行测种子题（答对 10 题过关）或 15 分钟纯砖专注计时。
- **Claude 编辑部厚实风格 UI**：暖羊皮纸 `#FAF9F5` / 暖黑曜石 `#141413` 配色 + 700/680/540 加粗字重体系。

## 本地编译与单测

> 若 Windows 用户目录含非 ASCII 字符，请将 `GRADLE_USER_HOME` 指向纯 ASCII 路径（例如 `D:\code\.gradle`）。

```powershell
$env:GRADLE_USER_HOME = "D:\code\.gradle"
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease --no-daemon --console=plain
```
