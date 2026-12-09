(function () {
  var currentTab = "now";
  var deckIndex = 0;
  var lastState = {
    tabHint: "now",
    heroScore: 68,
    anchor12: "设定今日唯一12字动作",
    dayPhaseLabel: "P2 · 连续推进流",
    liveOnline: false,
    liveStateLabel: "伴航已离线 · 待唤回",
    liveYieldReason: "",
    liveTotalMin: 0,
    liveTimerText: "00:00",
    activeSliceTitle: "",
    activeSliceMin: 0,
    focusRemainingSec: 0,
    breakBankMin: 0,
    verificationsDone: 0,
    verificationsTarget: 3,
    strikesIn10m: 0,
    cooldownRemSec: 0,
    wartimeActive: false,
    strictLiveGuard: true,
    liveGraceSec: 5,
    enforceOverWeChat: true,
    enforceOverStudy: true,
    fastTestEnabled: false,
    a11yReady: false,
    shizukuReady: false,
    overlayReady: false,
    notifReady: false,
    shizukuKeepaliveOk: false,
    blacklistCount: 0,
    studyCount: 0,
    utilityCount: 0,
    extraSafeCount: 0,
    pendingTierCooldownSec: 0,
    pendingTierSummary: "",
    studyMin: 0,
    aiMin: 0,
    greyMin: 0,
    entMin: 0,
    obsidianStatus: "未绑定目录",
    harvest: {
      hasContent: false,
      hasOrder: false,
      charCount: 0,
      preview: "",
      orderSummary: "",
      capturedAtText: ""
    },
    fragments: [],
    auditLogs: []
  };

  function bridge() {
    return window.YumaoBridge || null;
  }

  function callNative(method, arg) {
    var b = bridge();
    if (!b || typeof b[method] !== "function") return;
    if (arg === undefined) {
      b[method]();
    } else {
      b[method](String(arg));
    }
  }

  function esc(str) {
    return String(str == null ? "" : str)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function fmtSec(sec) {
    var s = Math.max(0, Math.floor(sec || 0));
    var m = Math.floor(s / 60);
    var r = s % 60;
    return (m < 10 ? "0" + m : "" + m) + ":" + (r < 10 ? "0" + r : "" + r);
  }

  function closeSheet() {
    document.getElementById("sheet-backdrop").classList.add("hidden");
  }

  function openSheet(html) {
    document.getElementById("sheet-body").innerHTML = html;
    document.getElementById("sheet-backdrop").classList.remove("hidden");
  }

  function bindTabs() {
    var tabs = document.querySelectorAll(".dock-tab");
    tabs.forEach(function (btn) {
      btn.addEventListener("click", function () {
        var next = btn.getAttribute("data-tab") || "now";
        if (currentTab === next) return;
        currentTab = next;
        tabs.forEach(function (t) {
          t.classList.toggle("active", t.getAttribute("data-tab") === currentTab);
        });
        render();
        window.scrollTo(0, 0);
      });
    });

    document.getElementById("cmd-orb").addEventListener("click", function () {
      openCommandDrawer();
    });

    document.getElementById("sheet-backdrop").addEventListener("click", function (e) {
      if (e.target.id === "sheet-backdrop") closeSheet();
    });
  }

  function renderScoreRing(score) {
    var clamped = Math.max(0, Math.min(100, Number(score) || 0));
    var r = 16;
    var c = 2 * Math.PI * r;
    var offset = c * (1 - clamped / 100);
    var color = clamped >= 70 ? "#18794E" : clamped >= 40 ? "#2457D6" : "#D65A38";
    return (
      '<div class="score-ring">' +
      '<svg viewBox="0 0 40 40">' +
      '<circle cx="20" cy="20" r="' + r + '" fill="none" stroke="#E8EDF5" stroke-width="3.5"></circle>' +
      '<circle cx="20" cy="20" r="' + r + '" fill="none" stroke="' + color + '" stroke-width="3.5" stroke-linecap="round" stroke-dasharray="' + c.toFixed(1) + '" stroke-dashoffset="' + offset.toFixed(1) + '"></circle>' +
      "</svg>" +
      '<div class="score-num">' + clamped + "</div>" +
      "</div>"
    );
  }

  function renderNowTab(s) {
    var html = [];

    // 1. Fresh Gemini Harvest Preview Card (zero-blank confirmation right on return!)
    if (s.harvest && s.harvest.hasContent) {
      html.push('<section class="porcelain-card harvest-card">');
      html.push('<div class="row-between">');
      html.push('<span class="pill pill-sage"><span class="dot"></span>刚在 Gemini 抓到 ' + s.harvest.charCount + " 字</span>");
      html.push('<span class="pill pill-neutral">' + esc(s.harvest.capturedAtText || "无障碍直采") + "</span>");
      html.push("</div>");
      html.push('<div class="hero-title" style="font-size:16px;margin-top:8px;">' + (s.harvest.hasOrder ? "已识别【语锚调度】可执行指令" : "已捕获 Gemini 最新回复原文") + "</div>");
      html.push('<div class="harvest-preview">' + esc(s.harvest.hasOrder && s.harvest.orderSummary ? s.harvest.orderSummary : s.harvest.preview) + "</div>");
      html.push('<div class="chip-group" style="margin-top:12px;">');
      if (s.harvest.hasOrder) {
        html.push('<button type="button" class="btn btn-obsidian" data-act="applyHarvestOrder">一键采纳生效</button>');
      }
      html.push('<button type="button" class="btn btn-sage" data-act="promoteHarvestFocus">设为此刻12字焦点</button>');
      html.push('<button type="button" class="btn btn-sapphire" data-act="saveHarvestObsidian">存入档案 / Obsidian</button>');
      html.push('<button type="button" class="btn btn-porcelain" data-act="dismissHarvest">忽略</button>');
      html.push("</div>");
      html.push("</section>");
    }

    // 2. Hero Ticket Card (1:1 White Porcelain Ticket Structure)
    var deckTotal = 3;
    var idx = ((deckIndex % deckTotal) + deckTotal) % deckTotal;
    var statusPillClass = s.liveOnline ? "pill-sage" : "pill-vermilion";
    var statusText = s.liveOnline
      ? "Gemini Live 持续伴航维持中"
      : s.strictLiveGuard
        ? "Live 已离线 · " + s.liveGraceSec + "s 强弹门禁待命"
        : "Live 伴航待机中";

    var heroTitle = s.anchor12;
    var heroSub = s.dayPhaseLabel + " · 2:1 文字配额与 15m 切片联动";
    if (idx === 1) {
      heroTitle = "全屏硬核门禁 · 拒绝溜号";
      heroSub = "10m内关断 " + s.strikesIn10m + " 次 · 2次扣5m · 3次锁180s";
    } else if (idx === 2) {
      heroTitle = "深度倒序抓屏 · 双轨收割";
      heroSub = "支持多行 Markdown 自动落地 · 切回首页即刻显卡";
    }

    var waveActive = s.liveOnline ? "live" : "";
    var bigTimer = s.focusRemainingSec > 0 ? fmtSec(s.focusRemainingSec) : (s.liveTimerText || fmtSec((s.liveTotalMin || 0) * 60));
    var timerCaption = s.focusRemainingSec > 0
      ? "切片倒计时「" + esc(s.activeSliceTitle || s.anchor12) + "」"
      : "累计伴航 " + (s.liveTotalMin || 0) + " 分钟 · 关断超 " + s.liveGraceSec + "s 弹全屏门禁";

    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between">');
    html.push('<span class="pill ' + statusPillClass + '"><span class="dot"></span>' + esc(statusText) + "</span>");
    html.push('<div class="row-center">');
    html.push('<div class="deck-pager">');
    html.push('<button type="button" class="pager-btn" data-act="deckPrev">&lt;</button>');
    html.push("<span>" + (idx + 1) + "/" + deckTotal + "</span>");
    html.push('<button type="button" class="pager-btn" data-act="deckNext">&gt;</button>');
    html.push("</div>");
    html.push(renderScoreRing(s.heroScore));
    html.push("</div>");
    html.push("</div>");

    html.push('<h1 class="hero-title" data-act="editAnchor">' + esc(heroTitle) + "</h1>");
    html.push('<p class="hero-sub">' + esc(heroSub) + "</p>");

    html.push('<div class="well-box">');
    html.push('<div class="wave-bars ' + waveActive + '"><span></span><span></span><span></span><span></span><span></span></div>');
    html.push('<div class="well-text">');
    html.push('<div class="well-title">' + esc(s.liveOnline ? "硬件雷达在线 · Shizuku防杀保活" : "当前靶子 · " + s.anchor12) + '</div>');
    html.push('<div class="well-sub">' + esc(s.liveYieldReason || "切出不靠猜通知，3秒录音中断即重抓回") + "</div>");
    html.push("</div>");
    html.push('<button type="button" class="btn btn-porcelain" data-act="toggleStrictLive">' + (s.strictLiveGuard ? "铁律开" : "铁律关") + "</button>");
    html.push("</div>");

    html.push('<div class="ticket-perforation"><span class="ticket-notch-l"></span><span class="ticket-notch-r"></span></div>');

    html.push('<div class="timer-row">');
    html.push("<div>");
    html.push('<div class="big-timer">' + esc(bigTimer) + "</div>");
    html.push('<div class="timer-caption">' + timerCaption + "</div>");
    html.push("</div>");
    html.push('<div class="btn-row">');
    html.push('<button type="button" class="btn btn-porcelain" data-act="openVerify">硬验收</button>');
    html.push('<button type="button" class="btn btn-obsidian" data-act="launchLive">开启随行视窗</button>');
    html.push("</div>");
    html.push("</div>");

    html.push('<div class="caliper" aria-hidden="true">');
    for (var i = 0; i < 19; i++) {
      var cls = i === 4 ? "needle" : i % 3 === 0 ? "major" : "";
      html.push('<span class="' + cls + '"></span>');
    }
    html.push("</div>");
    html.push("</section>");

    // 3. Strictly Spaced 2x2 White Porcelain Bento Matrix (gap: 14px)
    html.push('<section class="bento">');

    // Tile 1: Break Bank (Sky Porcelain)
    var bankPct = Math.min(100, Math.round(((s.breakBankMin || 0) / 45) * 100));
    html.push('<article class="tile-card tile-sky" data-act="openBreakWithdraw">');
    html.push('<div class="row-between"><span class="tile-title">放风存款</span><span class="pill pill-sapphire">伴航换取</span></div>');
    html.push('<div><div class="tile-metric">' + (s.breakBankMin || 0) + '<small>m 可用</small></div><div class="tile-sub">Live ' + (s.liveTotalMin || 0) + "m · 10m内关断 " + s.strikesIn10m + " 次</div></div>");
    html.push('<div class="bar-track"><div class="bar-fill-cobalt" style="width:' + bankPct + '%"></div></div>');
    html.push("</article>");

    // Tile 2: 15m Hard Verification Slots
    var vDone = Math.min(3, s.verificationsDone || 0);
    html.push('<article class="tile-card" data-act="openVerify">');
    html.push('<div class="row-between"><span class="tile-title">15m 三槽验收</span><span class="pill pill-amber">待核销</span></div>');
    html.push('<div><div class="tile-metric">' + vDone + '<small>/3 槽就绪</small></div><div class="tile-sub">9m墙 · 截图/草稿直投 Gemini</div></div>');
    html.push('<div class="seg-bar">');
    for (var k = 0; k < 3; k++) {
      html.push('<span class="' + (k < vDone ? "done" : k === vDone ? "pending" : "") + '"></span>');
    }
    html.push("</div>");
    html.push("</article>");

    // Tile 3: Gemini Text Harvester & Fragment Inbox
    var fragCount = (s.fragments || []).length;
    html.push('<article class="tile-card" data-act="openHarvestModal">');
    html.push('<div class="row-between"><span class="tile-title">碎片与收割箱</span><span class="pill pill-neutral">A11y X光</span></div>');
    html.push('<div><div class="tile-metric">' + fragCount + '<small>条待打</small></div><div class="tile-sub">已抓 ' + (s.harvest ? s.harvest.charCount : 0) + " 字 · 点此投喂或收割</div></div>");
    html.push('<div class="tile-sub" style="color:#2457D6;font-weight:700;">发给 Gemini / 记1条碎碎念 →</div>');
    html.push("</article>");

    // Tile 4: Native Full-Screen Gate Drill
    html.push('<article class="tile-card">');
    html.push('<div class="row-between"><span class="tile-title">全屏门禁演练</span><span class="pill pill-neutral">Native</span></div>');
    html.push('<div class="micro-grid">');
    html.push('<button type="button" class="micro-chip warn" data-act="drillLiveGate">Live门禁</button>');
    html.push('<button type="button" class="micro-chip" data-act="drillVerify">15m验收页</button>');
    html.push('<button type="button" class="micro-chip" data-act="drillMorning">晨间点火</button>');
    html.push('<button type="button" class="micro-chip" data-act="openSelfCheck">系统体检</button>');
    html.push("</div>");
    html.push("</article>");

    html.push("</section>");
    return html.join("");
  }

  function renderArchiveTab(s) {
    var html = [];
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">今日客观四栏账本</span><span class="pill pill-sage">4:00 日界线</span></div>');
    html.push('<div class="metric-4" style="margin-top:14px;">');
    html.push('<div class="metric-cell"><strong>' + s.studyMin + 'm</strong><span>学习正事</span></div>');
    html.push('<div class="metric-cell"><strong>' + s.aiMin + 'm</strong><span>Gemini共脑</span></div>');
    html.push('<div class="metric-cell"><strong>' + s.greyMin + 'm</strong><span>灰区漏电</span></div>');
    html.push('<div class="metric-cell"><strong>' + s.entMin + 'm</strong><span>娱乐红区</span></div>');
    html.push("</div>");
    html.push('<div class="timeline-24" aria-hidden="true">');
    for (var h = 0; h < 24; h++) {
      var cls = "";
      if (h >= 8 && h <= 11) cls = s.studyMin > 0 ? "study" : "";
      else if (h >= 14 && h <= 17) cls = s.liveTotalMin > 0 ? "live" : "";
      else if (h >= 18 && h <= 20) cls = s.greyMin > 15 ? "grey" : "";
      else if (h >= 21 && s.entMin > 0) cls = "ent";
      html.push('<span class="' + cls + '"></span>');
    }
    html.push("</div>");
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn btn-obsidian" data-act="launchGeminiWithBrief">携带客观耗时进 Gemini</button>');
    html.push('<button type="button" class="btn btn-porcelain" data-act="harvestClipboardNow">抓屏/剪贴板收割</button>');
    html.push("</div>");
    html.push("</section>");

    // Obsidian Sync Card
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">Obsidian 双写归档与外脑加工</span><span class="pill pill-neutral">SAF 本地库</span></div>');
    html.push('<p class="hero-sub" style="margin-top:6px;">状态：' + esc(s.obsidianStatus) + "</p>");
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn btn-porcelain" data-act="bindObsidianFolder">绑定手机目录</button>');
    html.push('<button type="button" class="btn btn-sage" data-act="syncObsidianNow">立即写入 .md</button>');
    html.push('<button type="button" class="btn btn-obsidian" data-act="openToolHub">更多工具舱</button>');
    html.push("</div>");
    html.push("</section>");

    // Audit Log & Fragments
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">Gemini 调度与 Live 审计流水</span><span class="pill pill-sapphire">' + (s.auditLogs || []).length + " 条</span></div>");
    html.push('<div class="list-col" style="margin-top:12px;">');
    if (!s.auditLogs || s.auditLogs.length === 0) {
      html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">今日暂无调度记录</div><div class="list-item-sub">从 Gemini 切回语锚时将自动无障碍抓屏并落账。</div></div></div>');
    } else {
      s.auditLogs.forEach(function (it) {
        html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + esc(it.title) + '</div><div class="list-item-sub">' + esc(it.sub) + "</div></div></div>");
      });
    }
    html.push("</div>");
    html.push("</section>");

    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">杂乱碎碎念仓（可+1m奖励）</span><button type="button" class="btn btn-sapphire" data-act="openAddFragment">+ 记 1 条</button></div>');
    html.push('<div class="list-col" style="margin-top:12px;">');
    if (!s.fragments || s.fragments.length === 0) {
      html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">空空如也</div><div class="list-item-sub">脑子里有杂事或想法直接丢进来，不打断当前手头动作。</div></div></div>');
    } else {
      s.fragments.forEach(function (f) {
        html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + esc(f.title) + '</div><div class="list-item-sub">' + esc(f.content) + '</div></div><span class="pill pill-neutral">碎片</span></div>');
      });
    }
    html.push("</div>");
    html.push("</section>");
    return html.join("");
  }

  function renderShieldTab(s) {
    var html = [];

    // Card 1: Hard Live Enforcer Config
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">Gemini Live 铁律全屏守门</span><span class="pill ' + (s.strictLiveGuard ? "pill-sage" : "pill-neutral") + '">' + (s.strictLiveGuard ? "已启用" : "已停用") + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:6px;">把维持 Live 做成锁机：3s 录音中断探测，关断超宽限秒数全屏拉起门禁。</p>');
    html.push('<div class="list-col" style="margin-top:12px;">');
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">全局强守 Gemini Live</div><div class="list-item-sub">10m内关断 ' + s.strikesIn10m + " 次（2次扣5m · 3次锁180s）</div></div><button type=\"button\" class=\"btn " + (s.strictLiveGuard ? "btn-obsidian" : "btn-porcelain") + '" data-act="toggleStrictLive">' + (s.strictLiveGuard ? "开启中" : "已关闭") + "</button></div>");
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">离线宽限阈值：' + s.liveGraceSec + ' 秒</div><div class="list-item-sub">越短越难偷溜，推荐 5s</div></div><div class="btn-row"><button type="button" class="btn ' + (s.liveGraceSec === 5 ? "btn-obsidian" : "btn-porcelain") + '" data-act="setGrace5">5s</button><button type="button" class="btn ' + (s.liveGraceSec === 8 ? "btn-obsidian" : "btn-porcelain") + '" data-act="setGrace8">8s</button><button type="button" class="btn ' + (s.liveGraceSec === 15 ? "btn-obsidian" : "btn-porcelain") + '" data-act="setGrace15">15s</button></div></div>');
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">穿透微信强弹 Live 门禁</div><div class="list-item-sub">关掉 Live 溜进微信也照样全屏抓回</div></div><button type="button" class="btn ' + (s.enforceOverWeChat ? "btn-obsidian" : "btn-porcelain") + '" data-act="toggleEnforceWeChat">' + (s.enforceOverWeChat ? "穿透" : "豁免") + "</button></div>");
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">穿透学习 App 强弹 Live 门禁</div><div class="list-item-sub">仅看网课真播放媒体才让行，停播 30s 恢复</div></div><button type="button" class="btn ' + (s.enforceOverStudy ? "btn-obsidian" : "btn-porcelain") + '" data-act="toggleEnforceStudy">' + (s.enforceOverStudy ? "穿透" : "豁免") + "</button></div>");
    html.push("</div>");
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-sapphire btn-full" data-act="applyShizukuKeepalive">Shizuku 一键注入 Google / 语锚防杀 Doze 白名单</button></div>');
    html.push("</section>");

    // Card 2: Private Tier Pickers & System Immunity
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">私下分层名单与系统应用免疫</span><span class="pill pill-sage">弹窗已禁改名</span></div>');
    html.push('<p class="hero-sub" style="margin-top:6px;">系统组件默认免锁；这里可按「显示系统应用」把误锁项放回。专注期改名单需 15m 后生效。</p>');
    if (s.pendingTierCooldownSec > 0) {
      html.push('<p class="hero-sub" style="color:#D65A38;font-weight:700;margin-top:6px;">冷静期排队中（余 ' + fmtSec(s.pendingTierCooldownSec) + "）：" + esc(s.pendingTierSummary) + "</p>");
    }
    html.push('<div class="list-col" style="margin-top:12px;">');
    html.push('<div class="list-item" data-act="pickExtraSafe"><div class="list-item-main"><div class="list-item-title">第 0 层宪法永久免锁 (' + s.extraSafeCount + ' 款)</div><div class="list-item-sub">含「显示系统应用」开关，可救回任何系统组件</div></div><span class="pill pill-sage">配置</span></div>');
    html.push('<div class="list-item" data-act="pickStudyApps"><div class="list-item-main"><div class="list-item-title">一类学习 / 工作白名单 (' + s.studyCount + ' 款)</div><div class="list-item-sub">粉笔 / 网盘 / Obsidian / Boss直聘</div></div><span class="pill pill-sapphire">配置</span></div>');
    html.push('<div class="list-item" data-act="pickUtilityApps"><div class="list-item-main"><div class="list-item-title">二类生活刚需限时 (' + s.utilityCount + ' 款)</div><div class="list-item-sub">闲鱼 / 美团 / 淘宝，需 3~5m 止损契约</div></div><span class="pill pill-amber">配置</span></div>');
    html.push('<div class="list-item" data-act="pickBlacklistApps"><div class="list-item-main"><div class="list-item-title">三类纯娱乐红区黑名单 (' + s.blacklistCount + ' 款)</div><div class="list-item-sub">Shizuku pm suspend 物理灰显挂起</div></div><span class="pill pill-vermilion">配置</span></div>');
    html.push("</div>");
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn btn-vermilion" data-act="freezeNow">立刻灰显冻结黑名单</button>');
    html.push('<button type="button" class="btn btn-porcelain" data-act="unfreezeAll">紧急解冻恢复全部</button>');
    html.push("</div>");
    html.push("</section>");

    // Card 3: Core Permissions & Diagnostics
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">底层 4 大权限与自检雷达</span><button type="button" class="btn btn-obsidian" data-act="openSelfCheck">一键自检</button></div>');
    html.push('<div class="micro-grid" style="margin-top:12px;">');
    html.push('<button type="button" class="micro-chip" data-act="jumpA11y">无障碍：' + (s.a11yReady ? "在线" : "未开") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="jumpShizuku">Shizuku：' + (s.shizukuReady ? "已授权" : "离线") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="jumpOverlay">悬浮窗：' + (s.overlayReady ? "已开" : "未开") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="jumpNotif">通知监听：' + (s.notifReady ? "在线" : "未开") + "</button>");
    html.push("</div>");
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn ' + (s.wartimeActive ? "btn-vermilion" : "btn-porcelain") + '" data-act="toggleWartime">' + (s.wartimeActive ? "战时 2h 强锁已开启" : "开启战时 2h 强锁") + "</button>");
    html.push('<button type="button" class="btn ' + (s.fastTestEnabled ? "btn-amber" : "btn-porcelain") + '" data-act="toggleFastTest">' + (s.fastTestEnabled ? "1m 极速测试已开" : "开启 1m 极速测试") + "</button>");
    html.push("</div>");
    html.push("</section>");

    return html.join("");
  }

  function openCommandDrawer() {
    var html = [];
    html.push('<h2 class="sheet-title">⌘ 语锚全局调度台</h2>');
    html.push('<p class="sheet-sub">零 API 纯本地驱动 · 1 键切片 / 定向喂 Gemini / 全屏门禁演练</p>');
    html.push('<div class="chip-group" style="margin-bottom:14px;">');
    html.push('<button type="button" class="btn btn-obsidian" data-act="startSlice15">开一局 15m 切片</button>');
    html.push('<button type="button" class="btn btn-sapphire" data-act="startSlice25">开一局 25m 切片</button>');
    html.push('<button type="button" class="btn btn-sage" data-act="startSlice45">开一局 45m 切片</button>');
    html.push("</div>");
    html.push('<div class="list-col">');
    html.push('<div class="list-item" data-act="launchGeminiWithBrief"><div class="list-item-main"><div class="list-item-title">携带今日客观耗时进 Gemini</div><div class="list-item-sub">自动复制并预填，聊完切回即收割</div></div><span class="pill pill-obsidian">出发</span></div>');
    html.push('<div class="list-item" data-act="openVerify"><div class="list-item-main"><div class="list-item-title">打开 15m 硬件拍照/截图验收台</div><div class="list-item-sub">带一次性挑战码直投 Gemini 图文核销</div></div><span class="pill pill-sage">验收</span></div>');
    html.push('<div class="list-item" data-act="drillLiveGate"><div class="list-item-main"><div class="list-item-title">实测全屏 Live 强制门禁页</div><div class="list-item-sub">不可按返回键，重开 Live 后 1s 自动退出</div></div><span class="pill pill-vermilion">演练</span></div>');
    html.push('<div class="list-item" data-act="openToolHub"><div class="list-item-main"><div class="list-item-title">打开更多工具与全屏推演页</div><div class="list-item-sub">本地题库 / 万世铭星图 / 排雷雷达</div></div><span class="pill pill-neutral">进入</span></div>');
    html.push("</div>");
    openSheet(html.join(""));
  }

  function openHarvestModal() {
    var h = lastState.harvest || {};
    var html = [];
    html.push('<h2 class="sheet-title">Gemini 收割箱与碎片投喂</h2>');
    html.push('<p class="sheet-sub">刚才无障碍抓到 ' + (h.charCount || 0) + " 字 · 如自动切回漏抓，可点下方立即收割剪贴板</p>");
    if (h.preview) {
      html.push('<div class="harvest-preview" style="margin-bottom:12px;">' + esc(h.preview) + "</div>");
    }
    html.push('<div class="chip-group" style="margin-bottom:14px;">');
    html.push('<button type="button" class="btn btn-obsidian" data-act="harvestClipboardNow">立即抓屏/读剪贴板</button>');
    if (h.hasOrder) {
      html.push('<button type="button" class="btn btn-sage" data-act="applyHarvestOrder">应用指令</button>');
    }
    html.push('<button type="button" class="btn btn-sapphire" data-act="openAddFragment">+ 记 1 条碎碎念</button>');
    html.push("</div>");
    openSheet(html.join(""));
  }

  function openAddFragmentModal() {
    var html = [];
    html.push('<h2 class="sheet-title">记一条碎碎念（立刻入账 +1m）</h2>');
    html.push('<p class="sheet-sub">写完立刻继续眼前事，晚间统一归档进 Obsidian</p>');
    html.push('<input id="frag-input" class="field-input" placeholder="输入12~40字碎碎念或待办…" maxlength="120" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="frag-submit-btn">保存并入账 +1m</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("frag-submit-btn");
      var inp = document.getElementById("frag-input");
      if (btn && inp) {
        btn.addEventListener("click", function () {
          var v = inp.value.trim();
          if (!v) return;
          callNative("addFragment", v);
          closeSheet();
        });
        inp.focus();
      }
    }, 50);
  }

  function openEditAnchorModal() {
    var html = [];
    html.push('<h2 class="sheet-title">修订此刻唯一焦点（≤12字）</h2>');
    html.push('<p class="sheet-sub">保持简短具体动作，降低大脑切换阻力</p>');
    html.push('<input id="anchor-input" class="field-input" value="' + esc(lastState.anchor12 || "") + '" maxlength="20" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="anchor-submit-btn">钉住这个焦点</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("anchor-submit-btn");
      var inp = document.getElementById("anchor-input");
      if (btn && inp) {
        btn.addEventListener("click", function () {
          var v = inp.value.trim();
          if (!v) return;
          callNative("setAnchor12", v);
          closeSheet();
        });
        inp.focus();
      }
    }, 50);
  }

  function handleAction(act) {
    switch (act) {
      case "deckPrev":
        deckIndex = (deckIndex + 2) % 3;
        render();
        return;
      case "deckNext":
        deckIndex = (deckIndex + 1) % 3;
        render();
        return;
      case "openHarvestModal":
        openHarvestModal();
        return;
      case "openAddFragment":
        openAddFragmentModal();
        return;
      case "editAnchor":
        openEditAnchorModal();
        return;
      case "applyHarvestOrder":
      case "promoteHarvestFocus":
      case "saveHarvestObsidian":
      case "dismissHarvest":
      case "harvestClipboardNow":
      case "launchLive":
      case "launchGeminiWithBrief":
      case "openVerify":
      case "openBreakWithdraw":
      case "drillLiveGate":
      case "drillVerify":
      case "drillMorning":
      case "openSelfCheck":
      case "toggleStrictLive":
      case "toggleEnforceWeChat":
      case "toggleEnforceStudy":
      case "applyShizukuKeepalive":
      case "pickExtraSafe":
      case "pickStudyApps":
      case "pickUtilityApps":
      case "pickBlacklistApps":
      case "freezeNow":
      case "unfreezeAll":
      case "jumpA11y":
      case "jumpShizuku":
      case "jumpOverlay":
      case "jumpNotif":
      case "toggleWartime":
      case "toggleFastTest":
      case "bindObsidianFolder":
      case "syncObsidianNow":
      case "openToolHub":
        closeSheet();
        callNative("performAction", act);
        return;
      case "setGrace5":
        callNative("setLiveGraceSec", "5");
        return;
      case "setGrace8":
        callNative("setLiveGraceSec", "8");
        return;
      case "setGrace15":
        callNative("setLiveGraceSec", "15");
        return;
      case "startSlice15":
        closeSheet();
        callNative("startFocusSlice", "15");
        return;
      case "startSlice25":
        closeSheet();
        callNative("startFocusSlice", "25");
        return;
      case "startSlice45":
        closeSheet();
        callNative("startFocusSlice", "45");
        return;
    }
  }

  function render() {
    var root = document.getElementById("page-content");
    if (!root) return;
    try {
      if (currentTab === "archive") {
        root.innerHTML = renderArchiveTab(lastState);
      } else if (currentTab === "shield") {
        root.innerHTML = renderShieldTab(lastState);
      } else {
        root.innerHTML = renderNowTab(lastState);
      }
    } catch (err) {
      root.innerHTML =
        '<section class="porcelain-card"><div class="hero-title">界面渲染异常</div><p class="hero-sub">' +
        esc(err && err.message ? err.message : String(err)) +
        "</p></section>";
    }
  }

  document.addEventListener("click", function (e) {
    var el = e.target;
    while (el && el !== document.body) {
      var act = el.getAttribute && el.getAttribute("data-act");
      if (act) {
        handleAction(act);
        return;
      }
      el = el.parentElement;
    }
  });

  window.renderState = function (incoming) {
    try {
      var parsed = typeof incoming === "string" ? JSON.parse(incoming) : incoming;
      if (parsed && typeof parsed === "object") {
        lastState = parsed;
        render();
      }
    } catch (err) {
      // ignore malformed payload
    }
  };

  bindTabs();
  render();
  callNative("requestInitialState");
})();
