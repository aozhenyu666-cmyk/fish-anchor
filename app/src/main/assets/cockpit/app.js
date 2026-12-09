(function () {
  var currentTab = "now";
  var activeSubpage = ""; // "" | "lego" | "horizon" | "departments" | "dispatcher" | "history"
  var deckIndex = 0;
  var horizonView = "tracks"; // "year" | "tracks" | "heatmap"
  var historyRange = "today"; // "today" | "7d"
  var historyCat = "all"; // "all" | "slice" | "gemini" | "audit"
  var brickCatFilter = "all";

  var lastState = {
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
    dailyTargetSlots: 16,
    slotsPerPass: 3,
    verificationsDone: 0,
    strikesIn10m: 0,
    cooldownRemSec: 0,
    wartimeActive: false,
    strictLiveGuard: true,
    liveGraceSec: 5,
    enforceOverWeChat: true,
    enforceOverStudy: true,
    fastTestEnabled: false,
    a11yReady: false,
    a11yServiceAlive: false,
    a11yOfflinePermReady: false,
    a11yHealStatus: "待检查",
    usageAccessReady: false,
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
    activePassInfo: "",
    activeChallenge: null,
    vaultGate: {
      verifiedSlotsToday: 0,
      dailyTargetSlots: 16,
      slotsPerPass: 3,
      withdrawsUsedToday: 0,
      remainingPasses: 0,
      slotsUntilNextPass: 3,
      fullDayMet: false,
      canWithdraw: false,
      statusBadge: "差 3 槽解锁",
      reason: "每满 3 槽硬验收解锁 1 次放风提现",
      matrixCells: []
    },
    harvest: {
      hasContent: false,
      hasOrder: false,
      charCount: 0,
      preview: "",
      orderSummary: "",
      capturedAtText: ""
    },
    todaySlices: [],
    bricks: [],
    yearVisions: [],
    horizonTracks: [],
    horizonCalendar: {
      year: "2026",
      yearDoneSlots: 0,
      annualTargetSlots: 1800,
      yearProgressPct: 0,
      monthlySlots: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
      recent28dCells: [],
      recent28dSlots: []
    },
    realTasks72h: [],
    pureFragments: [],
    foldedHistoryToday: [],
    foldedHistory7d: []
  };

  function bridge() {
    return window.YumaoBridge || null;
  }

  function callNative(method, arg) {
    var b = bridge();
    if (!b || typeof b[method] !== "function") return null;
    if (arg === undefined) return b[method]();
    return b[method](String(arg));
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

  function isSheetOpen() {
    var el = document.getElementById("sheet-backdrop");
    return el && !el.classList.contains("hidden");
  }

  function closeSheet() {
    var el = document.getElementById("sheet-backdrop");
    if (el) el.classList.add("hidden");
  }

  function openSheet(html) {
    document.getElementById("sheet-body").innerHTML = html;
    document.getElementById("sheet-backdrop").classList.remove("hidden");
  }

  function openSubpage(name) {
    closeSheet();
    activeSubpage = name || "";
    syncDockVisibility();
    render();
    if (typeof window.scrollTo === "function") window.scrollTo(0, 0);
  }

  function syncDockVisibility() {
    var dock = document.querySelector(".floating-dock-wrap");
    if (dock) {
      dock.style.display = activeSubpage ? "none" : "flex";
    }
  }

  function bindTabs() {
    var tabs = document.querySelectorAll(".dock-tab");
    tabs.forEach(function (btn) {
      btn.addEventListener("click", function () {
        var next = btn.getAttribute("data-tab") || "now";
        activeSubpage = "";
        syncDockVisibility();
        if (currentTab === next) {
          render();
          return;
        }
        currentTab = next;
        tabs.forEach(function (t) {
          t.classList.toggle("active", t.getAttribute("data-tab") === currentTab);
        });
        render();
        if (typeof window.scrollTo === "function") window.scrollTo(0, 0);
      });
    });

    var orb = document.getElementById("cmd-orb");
    if (orb) {
      orb.addEventListener("click", function () {
        openSubpage("dispatcher");
      });
    }

    var bd = document.getElementById("sheet-backdrop");
    if (bd) {
      bd.addEventListener("click", function (e) {
        if (e.target && e.target.id === "sheet-backdrop") closeSheet();
      });
    }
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

  function renderSubpageBar(title, pillText) {
    return (
      '<header class="subpage-bar">' +
      '<button type="button" class="btn btn-porcelain btn-sm" data-act="backFromSubpage">‹ 返回</button>' +
      '<div class="subpage-title">' + esc(title) + "</div>" +
      '<span class="pill pill-sapphire">' + esc(pillText || "V15") + "</span>" +
      "</header>"
    );
  }

  function renderNowTab(s) {
    var html = [];

    // 1. Gemini Harvest Preview Card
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
        html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="applyHarvestOrder">一键采纳生效</button>');
      }
      html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="openSmartImport">3秒编辑导入</button>');
      html.push('<button type="button" class="btn btn-sage btn-sm" data-act="saveHarvestObsidian">存 Obsidian</button>');
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="dismissHarvest">忽略</button>');
      html.push("</div>");
      html.push("</section>");
    }

    // 2. Hero Ticket Card
    var deckTotal = 3;
    var idx = ((deckIndex % deckTotal) + deckTotal) % deckTotal;
    var openSlices = (s.todaySlices || []).filter(function (sl) { return sl.status === "open"; });
    var nextSliceTitle = openSlices.length > 0 ? openSlices[0].title : "";

    var statusPillClass = s.liveOnline ? "pill-sage" : "pill-vermilion";
    var statusText = s.liveOnline
      ? "Gemini Live 持续伴航维持中"
      : s.strictLiveGuard
        ? "Live 已离线 · " + s.liveGraceSec + "s 强弹门禁待命"
        : "Live 伴航待机中";

    var heroTitle = s.anchor12;
    var heroSub = s.dayPhaseLabel + " · 今日弹性目标 " + (s.dailyTargetSlots || 16) + " 槽（每" + (s.slotsPerPass || 3) + "槽解锁提现）";
    if (idx === 1) {
      heroTitle = "全屏硬核门禁 · 拒绝溜号";
      heroSub = "10m内关断 " + s.strikesIn10m + " 次 · 2次扣5m · 3次锁180s";
    } else if (idx === 2) {
      heroTitle = "空格/竖线双收割 · 3秒导入";
      heroSub = "彻底修复空格漏抓与模板反噬 · 无障碍离线自愈就绪";
    }

    var waveActive = s.liveOnline ? "live" : "";
    var bigTimer = s.focusRemainingSec > 0 ? fmtSec(s.focusRemainingSec) : (s.liveTimerText || fmtSec((s.liveTotalMin || 0) * 60));
    var timerCaption = s.focusRemainingSec > 0
      ? "切片倒计时「" + esc(s.activeSliceTitle || s.anchor12) + "」"
      : nextSliceTitle
        ? "下一积木：" + esc(nextSliceTitle)
        : "累计伴航 " + (s.liveTotalMin || 0) + "m · 点右下角 ⌘ 开超级调度";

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
    html.push('<div class="well-title">' + esc(s.liveOnline ? "硬件雷达在线 · Shizuku防杀保活" : "当前靶子 · " + s.anchor12) + "</div>");
    html.push('<div class="well-sub">' + esc(s.liveYieldReason || "切出不靠猜通知，3秒录音中断即重抓回") + "</div>");
    html.push("</div>");
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="toggleStrictLive">' + (s.strictLiveGuard ? "铁律开" : "铁律关") + "</button>");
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
    var vg = s.vaultGate || {};
    var vDone = vg.verifiedSlotsToday || 0;
    var vTarget = vg.dailyTargetSlots || s.dailyTargetSlots || 16;
    var matrixPreview = (vg.matrixCells || []).slice(0, 15);
    var activeTracks = (s.horizonTracks || []).filter(function (t) { return t.active; });
    var primaryTrack = activeTracks[0] || (s.horizonTracks || [])[0] || null;

    html.push('<section class="bento">');

    // Tile 1: Flexible 15-25 Slot Vault Lock
    html.push('<article class="tile-card tile-sky" data-act="openBreakWithdraw">');
    html.push('<div class="row-between"><span class="tile-title">验收金库</span><span class="pill ' + (vg.canWithdraw ? "pill-sage" : "pill-sapphire") + '">' + esc(vg.statusBadge || "验收锁") + "</span></div>");
    html.push('<div><div class="tile-metric">' + vDone + "<small>/" + vTarget + " 槽</small></div><div class=\"tile-sub\">存款 " + (s.breakBankMin || 0) + "m · 每" + (vg.slotsPerPass || 3) + "槽解1券</div></div>");
    html.push('<div class="slot-matrix-mini">');
    for (var mi = 0; mi < 15; mi++) {
      var filled = mi < matrixPreview.length ? matrixPreview[mi] : (mi < vDone);
      html.push('<span class="' + (filled ? "done" : "") + '"></span>');
    }
    html.push("</div>");
    html.push("</article>");

    // Tile 2: Lego Block Scheduler Workshop (Subpage)
    html.push('<article class="tile-card" data-act="goLego">');
    html.push('<div class="row-between"><span class="tile-title">积木排班</span><span class="pill pill-amber">15-25槽</span></div>');
    html.push('<div><div class="tile-metric">' + openSlices.length + '<small>块待跑</small></div><div class="tile-sub">' + esc(nextSliceTitle ? "下步：" + nextSliceTitle : "点此拼入15m预制积木") + "</div></div>");
    html.push('<div class="tile-sub" style="color:#2457D6;font-weight:700;">拼积木 / 咨询调槽 →</div>');
    html.push("</article>");

    // Tile 3: Year-Month-NextTodo Long Horizon Track (Subpage)
    var pName = primaryTrack ? primaryTrack.title : "行测+申论+求职总轨";
    var pBadge = primaryTrack && primaryTrack.forecast ? primaryTrack.forecast.statusLabel : "实证追踪";
    var pPct = primaryTrack ? primaryTrack.progressPct : 0;
    var readyTitle = primaryTrack && primaryTrack.readyMilestoneTitle ? primaryTrack.readyMilestoneTitle : "点进查看 NextTodo 节点";
    html.push('<article class="tile-card" data-act="goHorizon">');
    html.push('<div class="row-between"><span class="tile-title">长期推进轨</span><span class="pill pill-sage">' + esc(pBadge) + "</span></div>");
    html.push('<div><div class="tile-metric">' + pPct + '<small>%</small></div><div class="tile-sub">' + esc(pName) + " · " + esc(readyTitle) + "</div></div>");
    html.push('<div class="tile-sub" style="color:#2457D6;font-weight:700;">年-月热力图与断点 →</div>');
    html.push("</article>");

    // Tile 4: Four Departments + 3s Smart Import
    var r72Count = (s.realTasks72h || []).length;
    var fragCount = (s.pureFragments || []).length;
    html.push('<article class="tile-card">');
    html.push('<div class="row-between"><span class="tile-title">四部与导入</span><span class="pill pill-neutral">72h=' + r72Count + "</span></div>");
    html.push('<div class="micro-grid">');
    html.push('<button type="button" class="micro-chip" data-act="goDepartments">四大部门</button>');
    html.push('<button type="button" class="micro-chip" data-act="openSmartImport">3秒导入</button>');
    html.push('<button type="button" class="micro-chip" data-act="openAddFragment">+碎碎念(' + fragCount + ")</button>");
    html.push('<button type="button" class="micro-chip warn" data-act="drillIdleGate">破冰演练</button>');
    html.push("</div>");
    html.push("</article>");

    html.push("</section>");
    return html.join("");
  }

  function renderArchiveTab(s) {
    var html = [];
    // Card 1: 4-Bucket Summary & 1-Tap Cleanup (Strictly <= 1.5 screens!)
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">今日净产出与四栏总账</span><span class="pill pill-sage">4:00 日界线</span></div>');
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
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="goHistory">查看二级分类折叠历史账 →</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="runCleanupNow">清淤旧账</button>');
    html.push("</div>");
    html.push("</section>");

    // Card 2: Pure User Fragments Only (Top 3 preview, zero system penalty clutter)
    var frags = s.pureFragments || [];
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">纯净碎碎念仓（可+1m · 共' + frags.length + '条）</span><button type="button" class="btn btn-sapphire btn-sm" data-act="openAddFragment">+ 记 1 条</button></div>');
    html.push('<div class="list-col" style="margin-top:10px;">');
    if (frags.length === 0) {
      html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">脑海清澈</div><div class="list-item-sub">系统惩戒记录已隔离，这里只保留你亲手记下的想法。</div></div></div>');
    } else {
      frags.slice(0, 3).forEach(function (f) {
        html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + esc(f.title) + '</div><div class="list-item-sub">' + esc(f.content) + '</div></div><span class="pill pill-neutral">想法</span></div>');
      });
    }
    html.push("</div>");
    html.push("</section>");

    // Card 3: Obsidian Double-Write & Deeper Hub
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">Obsidian 四档双写同步</span><span class="pill pill-neutral">SAF 本地库</span></div>');
    html.push('<p class="hero-sub" style="margin-top:6px;">状态：' + esc(s.obsidianStatus) + "</p>");
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="bindObsidianFolder">绑定手机目录</button>');
    html.push('<button type="button" class="btn btn-sage btn-sm" data-act="syncObsidianNow">同步 4 主档 .md</button>');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="goDepartments">进入四大部门</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="openToolHub">更多工具</button>');
    html.push("</div>");
    html.push("</section>");
    return html.join("");
  }

  function renderShieldTab(s) {
    var html = [];

    // Card 1: iQOO 12 Offline Self-Heal & UsageStats Fallback
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">iQOO 12 无障碍离线自愈</span><span class="pill ' + (s.a11yServiceAlive ? "pill-sage" : "pill-vermilion") + '">' + (s.a11yServiceAlive ? "内核在线" : "已掉线待救") + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:6px;">脱离 Wi-Fi / 无线调试一键软重启无障碍；掉线期间自动切换 UsageStats 兜底门禁防偷溜。</p>');
    html.push('<div class="well-box" style="margin-top:10px;">');
    html.push('<div class="well-text"><div class="well-title">离线自愈权：' + (s.a11yOfflinePermReady ? "已永久固化 (WRITE_SECURE_SETTINGS)" : "未固化（需连1次Shizuku授予）") + '</div><div class="well-sub">' + esc(s.a11yHealStatus) + "</div></div>");
    html.push("</div>");
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="restartA11yNow">一键软重启无障碍</button>');
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="grantA11ySelfHeal">固化永久离线自愈权</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="applyShizukuKeepalive">注入Doze防杀</button>');
    html.push("</div>");
    html.push("</section>");

    // Card 2: Live Enforcer + Idle Icebreaker Drills
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">伴航铁律与发呆破冰门禁</span><span class="pill ' + (s.strictLiveGuard ? "pill-sage" : "pill-neutral") + '">' + (s.strictLiveGuard ? "已启用" : "已停用") + "</span></div>");
    html.push('<div class="list-col" style="margin-top:12px;">');
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">全局强守 Gemini Live</div><div class="list-item-sub">10m内关断 ' + s.strikesIn10m + ' 次（2次扣5m · 3次锁180s）</div></div><button type="button" class="btn btn-sm ' + (s.strictLiveGuard ? "btn-obsidian" : "btn-porcelain") + '" data-act="toggleStrictLive">' + (s.strictLiveGuard ? "开启中" : "已关闭") + "</button></div>");
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">离线宽限阈值：' + s.liveGraceSec + ' 秒</div><div class="list-item-sub">穿透微信(' + (s.enforceOverWeChat ? "开" : "关") + ") · 穿透学习(" + (s.enforceOverStudy ? "开" : "关") + ')</div></div><div class="btn-row"><button type="button" class="btn btn-sm ' + (s.liveGraceSec === 5 ? "btn-obsidian" : "btn-porcelain") + '" data-act="setGrace5">5s</button><button type="button" class="btn btn-sm ' + (s.liveGraceSec === 8 ? "btn-obsidian" : "btn-porcelain") + '" data-act="setGrace8">8s</button><button type="button" class="btn btn-sm ' + (s.liveGraceSec === 15 ? "btn-obsidian" : "btn-porcelain") + '" data-act="setGrace15">15s</button></div></div>');
    html.push("</div>");
    html.push('<div class="micro-grid" style="margin-top:12px;">');
    html.push('<button type="button" class="micro-chip" data-act="toggleEnforceWeChat">穿透微信：' + (s.enforceOverWeChat ? "开" : "关") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="toggleEnforceStudy">穿透学习：' + (s.enforceOverStudy ? "开" : "关") + "</button>");
    html.push('<button type="button" class="micro-chip warn" data-act="drillLiveGate">演练Live门禁</button>');
    html.push('<button type="button" class="micro-chip warn" data-act="drillIdleGate">演练破冰门禁</button>');
    html.push("</div>");
    html.push("</section>");

    // Card 3: Private Tiers + Permissions
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">私下四层名单与底层权限</span><button type="button" class="btn btn-obsidian btn-sm" data-act="openSelfCheck">一键自检</button></div>');
    if (s.pendingTierCooldownSec > 0) {
      html.push('<p class="hero-sub" style="color:#D65A38;font-weight:700;margin-top:6px;">冷静期排队中（余 ' + fmtSec(s.pendingTierCooldownSec) + "）：" + esc(s.pendingTierSummary) + "</p>");
    }
    html.push('<div class="list-col" style="margin-top:12px;">');
    html.push('<div class="list-item" data-act="pickExtraSafe"><div class="list-item-main"><div class="list-item-title">第 0 层宪法永久免锁 (' + s.extraSafeCount + ' 款)</div><div class="list-item-sub">含「显示系统应用」开关，可救回任何系统组件</div></div><span class="pill pill-sage">配置</span></div>');
    html.push('<div class="list-item" data-act="pickStudyApps"><div class="list-item-main"><div class="list-item-title">一类学习 / 工作白名单 (' + s.studyCount + ' 款)</div><div class="list-item-sub">粉笔 / 网盘 / Obsidian / 招聘</div></div><span class="pill pill-sapphire">配置</span></div>');
    html.push('<div class="list-item" data-act="pickUtilityApps"><div class="list-item-main"><div class="list-item-title">二类生活刚需限时 (' + s.utilityCount + ' 款)</div><div class="list-item-sub">闲鱼 / 美团 / 淘宝 3~5m 契约</div></div><span class="pill pill-amber">配置</span></div>');
    html.push('<div class="list-item" data-act="pickBlacklistApps"><div class="list-item-main"><div class="list-item-title">三类纯娱乐红区黑名单 (' + s.blacklistCount + ' 款)</div><div class="list-item-sub">Shizuku pm suspend 物理灰显</div></div><span class="pill pill-vermilion">配置</span></div>');
    html.push("</div>");
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn btn-vermilion btn-sm" data-act="freezeNow">立刻灰显冻结</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="unfreezeAll">紧急解冻</button>');
    html.push('<button type="button" class="btn btn-sm ' + (s.wartimeActive ? "btn-vermilion" : "btn-porcelain") + '" data-act="toggleWartime">' + (s.wartimeActive ? "战时强锁:开" : "战时2h强锁") + "</button>");
    html.push('<button type="button" class="btn btn-sm ' + (s.fastTestEnabled ? "btn-amber" : "btn-porcelain") + '" data-act="toggleFastTest">' + (s.fastTestEnabled ? "1m快测:开" : "1m快测") + "</button>");
    html.push("</div>");
    html.push('<div class="micro-grid" style="margin-top:10px;">');
    html.push('<button type="button" class="micro-chip" data-act="jumpA11y">无障碍：' + (s.a11yReady ? "在线" : "未开") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="jumpShizuku">Shizuku：' + (s.shizukuReady ? "已授权" : "离线") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="jumpOverlay">悬浮窗：' + (s.overlayReady ? "已开" : "未开") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="jumpNotif">通知监听：' + (s.notifReady ? "在线" : "未开") + "</button>");
    html.push("</div>");
    html.push("</section>");

    return html.join("");
  }

  // ==================== V15 Subpage 1: Lego Block Scheduler & Flexible 15-25 Matrix ====================
  function renderLegoSubpage(s) {
    var html = [];
    var vg = s.vaultGate || {};
    var targetSlots = vg.dailyTargetSlots || s.dailyTargetSlots || 16;
    var stepSlots = vg.slotsPerPass || s.slotsPerPass || 3;
    var verified = vg.verifiedSlotsToday || 0;
    var cells = vg.matrixCells || [];

    html.push(renderSubpageBar("积木排班工坊", verified + "/" + targetSlots + " 槽"));

    // Card 1: Flexible 15-25 Slot Target & 5-column Matrix
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">弹性槽位目标（' + targetSlots + "槽 = " + ((targetSlots * 15) / 60).toFixed(1) + 'h）</span><button type="button" class="btn btn-sapphire btn-sm" data-act="consultSlotsGemini">咨询 Gemini 调槽</button></div>');
    html.push('<p class="hero-sub" style="margin-top:4px;">' + esc(vg.reason || "意志低时设 12-15 槽保起步，状态好调到 20-25 槽") + "</p>");

    html.push('<div class="chip-group" style="margin-top:10px;">');
    [12, 15, 18, 20, 25].forEach(function (t) {
      var cls = targetSlots === t ? "btn-obsidian" : "btn-porcelain";
      html.push('<button type="button" class="btn btn-sm ' + cls + '" data-act="setSlotTarget" data-val="' + t + '">' + t + "槽</button>");
    });
    html.push('<span style="font-size:11.5px;color:#556072;align-self:center;margin-left:4px;">解锁步长:</span>');
    [2, 3, 4].forEach(function (st) {
      var cls = stepSlots === st ? "btn-sage" : "btn-porcelain";
      html.push('<button type="button" class="btn btn-sm ' + cls + '" data-act="setSlotStep" data-val="' + st + '">每' + st + "槽</button>");
    });
    html.push("</div>");

    html.push('<div class="slot-matrix-5" style="margin-top:12px;">');
    for (var i = 0; i < targetSlots; i++) {
      var isDone = i < cells.length ? cells[i] : (i < verified);
      html.push('<div class="slot-cell ' + (isDone ? "done" : "") + '">' + (i + 1) + "</div>");
    }
    html.push("</div>");
    html.push("</section>");

    // Card 2: Today Queue + Bounded Negotiation + Bujo Migration
    var slices = s.todaySlices || [];
    var openSlices = slices.filter(function (sl) { return sl.status === "open"; });
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">今日接力队列（待跑 ' + openSlices.length + ' 块）</span><span class="pill ' + (openSlices.length < 2 ? "pill-amber" : "pill-sage") + '">' + (openSlices.length < 2 ? "待补积木" : "队列饱满") + "</span></div>");
    html.push('<div class="list-col" style="margin-top:10px;">');
    if (slices.length === 0) {
      html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">今日尚未排积木</div><div class="list-item-sub">从下方点 1 块低阻积木立刻拼入，10 秒开机！</div></div></div>');
    } else {
      slices.slice(0, 12).forEach(function (sl, idx) {
        var doneCls = sl.status === "done" ? "opacity:0.55;" : "";
        html.push('<div class="list-item" style="flex-direction:column;align-items:stretch;' + doneCls + '">');
        html.push('<div class="row-between"><div class="list-item-title">' + (sl.status === "done" ? "✓ " : "") + esc(sl.title) + '</div><span class="pill pill-neutral">' + sl.durationMin + "m</span></div>");
        if (sl.status === "open") {
          html.push('<div class="chip-group" style="margin-top:6px;">');
          html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="startSliceId" data-id="' + esc(sl.id) + '">▶ 开跑</button>');
          html.push('<button type="button" class="btn btn-sage btn-sm" data-act="completeSliceId" data-id="' + esc(sl.id) + '">✓ 完工</button>');
          if (idx > 0) {
            html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="swapSliceUp" data-id="' + esc(sl.id) + '">↑ 先做</button>');
          }
          html.push('<button type="button" class="btn btn-amber btn-sm" data-act="downscaleSliceId" data-id="' + esc(sl.id) + '">↓ 降10m</button>');
          html.push('<button type="button" class="btn btn-vermilion btn-sm" data-act="urgentSubSliceModal" data-id="' + esc(sl.id) + '">急事替换</button>');
          html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="deleteSliceId" data-id="' + esc(sl.id) + '">删</button>');
          html.push("</div>");
        }
        html.push("</div>");
      });
    }
    html.push("</div>");
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="migrateDownscale">全部降为10m微步</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="migrateKeepTop2">精简仅留前2块</button>');
    html.push("</div>");
    html.push("</section>");

    // Card 3: Prebuilt 10 Action Bricks + Custom Brick Creator
    var bricks = s.bricks || [];
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">预制动作积木库（点击咔哒拼入）</span><button type="button" class="btn btn-sapphire btn-sm" data-act="openCreateBrickModal">+ 自建积木</button></div>');
    html.push('<div class="chip-group" style="margin-top:10px;">');
    [["all", "全部"], ["icebreaker", "破冰"], ["drill", "行测/申论"], ["course", "网课"], ["career_life", "求职/排雷"], ["custom", "自建"]].forEach(function (pair) {
      var cls = brickCatFilter === pair[0] ? "btn-obsidian" : "btn-porcelain";
      html.push('<button type="button" class="btn btn-sm ' + cls + '" data-act="setBrickCat" data-val="' + pair[0] + '">' + pair[1] + "</button>");
    });
    html.push("</div>");
    html.push('<div class="list-col" style="margin-top:10px;">');
    bricks.filter(function (b) { return brickCatFilter === "all" || b.categoryCode === brickCatFilter; }).forEach(function (b) {
      html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">[' + esc(b.categoryLabel) + "] " + esc(b.title) + '</div><div class="list-item-sub">' + b.slotsCount + "槽(" + b.totalMinutes + "m) · 交付：" + esc(b.proofHint) + '</div></div><button type="button" class="btn btn-sage btn-sm" data-act="addBrick" data-id="' + esc(b.id) + '">+ 拼入</button></div>');
    });
    html.push("</div>");
    html.push("</section>");

    return html.join("");
  }

  // ==================== V15 Subpage 2: Multi-Horizon Year -> Month -> NextTodo DAG -> Day ====================
  function renderHorizonSubpage(s) {
    var html = [];
    var cal = s.horizonCalendar || {};
    var tracks = s.horizonTracks || [];
    var visions = s.yearVisions || [];
    var yrGoal = visions[0] || { id: "yr_2026_core", year: "2026", title: "2026 考公上岸 + 软工春招突围", annualTargetSlots: 1800 };

    html.push(renderSubpageBar("年-月-日长期推进轨", "NextTodo 依赖链"));

    // View Switcher Pills
    html.push('<section class="porcelain-card" style="padding:12px 14px;">');
    html.push('<div class="chip-group">');
    [["tracks", "月度战役 & NextTodo链"], ["year", "年度总览 & 12月实干"], ["heatmap", "28天实证热力图"]].forEach(function (pair) {
      var cls = horizonView === pair[0] ? "btn-obsidian" : "btn-porcelain";
      html.push('<button type="button" class="btn btn-sm ' + cls + '" data-act="setHorizonView" data-val="' + pair[0] + '">' + pair[1] + "</button>");
    });
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="openCreateTrackModal">+ 新建轨道</button>');
    html.push("</div>");
    html.push("</section>");

    if (horizonView === "year") {
      html.push('<section class="porcelain-card">');
      html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">' + esc(yrGoal.title) + '</span><button type="button" class="btn btn-porcelain btn-sm" data-act="editYearVisionModal">调整年度目标</button></div>');
      html.push('<p class="hero-sub" style="margin-top:4px;">年度实证总槽：' + (cal.yearDoneSlots || 0) + " / " + (cal.annualTargetSlots || 1800) + " 槽（" + (cal.yearProgressPct || 0) + "%）· 可按月度起伏弹性回调</p>");
      html.push('<div class="bar-track" style="margin-top:10px;"><div class="bar-fill-cobalt" style="width:' + Math.min(100, cal.yearProgressPct || 0) + '%"></div></div>');
      var months = cal.monthlySlots || [];
      var maxM = 1;
      months.forEach(function (v) { if (v > maxM) maxM = v; });
      html.push('<div class="month-bars">');
      for (var m = 0; m < 12; m++) {
        var mv = months[m] || 0;
        var hPct = mv > 0 ? Math.max(14, Math.round((mv / maxM) * 100)) : 8;
        html.push('<div class="month-col"><div class="month-bar ' + (mv > 0 ? "active" : "") + '" style="height:' + hPct + '%"></div><span class="month-lbl">' + (m + 1) + "</span></div>");
      }
      html.push("</div>");
      html.push("</section>");
    }

    if (horizonView === "heatmap") {
      html.push('<section class="porcelain-card">');
      html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">近 28 天实证核销热力图</span><span class="pill pill-sage">实做才点亮</span></div>');
      html.push('<p class="hero-sub" style="margin-top:4px;">浅灰=0槽 · 浅蓝=1-3槽 · 中蓝=4-8槽 · 深蓝=9-14槽 · 翠绿=15+槽</p>');
      var cells = cal.recent28dCells || [];
      var cnts = cal.recent28dSlots || [];
      html.push('<div class="heatmap-7">');
      for (var hi = 0; hi < cells.length; hi++) {
        var cObj = cells[hi] || {};
        var lvl = cObj.level != null ? cObj.level : 0;
        var cNum = cnts[hi] != null ? cnts[hi] : 0;
        var daySuffix = (cObj.day || "").slice(-2);
        html.push('<div class="heat-cell lvl-' + lvl + '">' + (cNum > 0 ? cNum : daySuffix) + "</div>");
      }
      html.push("</div>");
      html.push("</section>");
    }

    // Monthly Campaign Tracks + NextTodo Sequential DAG + 7d Empirical Forecast
    tracks.forEach(function (t) {
      var fc = t.forecast || {};
      var badgeCls = fc.statusCode === "on_track" || fc.statusCode === "done"
        ? "pill-sage"
        : fc.statusCode === "slight_lag" ? "pill-amber" : "pill-vermilion";
      html.push('<section class="porcelain-card" style="' + (t.active ? "" : "opacity:0.68;") + '">');
      html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">' + (t.active ? "" : "[已暂挂] ") + esc(t.title) + '</span><span class="pill ' + badgeCls + '">' + esc(fc.statusLabel || "推进中") + "</span></div>");
      html.push('<p class="hero-sub" style="margin-top:4px;">进度 ' + t.completedSlots + "/" + t.totalTargetSlots + " 槽 (" + t.progressPct + "%) · 死线 " + esc(t.deadlineDate) + " · " + esc(t.hillZoneLabel || "") + "</p>");
      html.push('<p class="hero-sub" style="margin-top:3px;">' + esc(fc.summaryLine || "") + "</p>");
      html.push('<div class="bar-track" style="margin-top:8px;"><div class="bar-fill-cobalt" style="width:' + Math.min(100, t.progressPct || 0) + '%"></div></div>');

      // 10s Breakpoint Box
      html.push('<div class="well-box" style="margin-top:10px;">');
      html.push('<div class="well-text"><div class="well-title">10秒断点续接：' + esc(t.lastBreakpoint10s || "点右侧锚定页码/进度") + '</div><div class="well-sub">卡点：' + esc(t.bottleneckNote || "暂无") + '</div></div>');
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="editTrackBreakpointModal" data-id="' + esc(t.id) + '">改断点</button>');
      html.push("</div>");

      // NextTodo Dependency DAG Milestones (only surfaces READY node cleanly)
      if (t.milestones && t.milestones.length > 0) {
        html.push('<div class="dag-rail">');
        t.milestones.forEach(function (m) {
          var stTag = m.status === "done" ? "✓ DONE" : m.status === "ready" ? "▶ READY 当前步" : "🔒 WAITING 待解锁";
          html.push('<div class="dag-node ' + esc(m.status) + '"><div class="row-between"><span style="font-size:12.5px;font-weight:700;">' + esc(m.title) + '</span><span style="font-size:11px;font-weight:700;">' + m.completedSlots + "/" + m.targetSlots + "槽 · " + stTag + "</span></div></div>");
        });
        html.push("</div>");
      }

      // Flexible Adjustments + 3-Key Catch-up Controls
      html.push('<div class="chip-group" style="margin-top:12px;">');
      html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="advanceTrackSlot" data-id="' + esc(t.id) + '">+1 槽</button>');
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="shiftTrackDeadline7" data-id="' + esc(t.id) + '">死线+7天</button>');
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="trimTrackTarget10" data-id="' + esc(t.id) + '">总槽-10</button>');
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="toggleTrackActive" data-id="' + esc(t.id) + '">' + (t.active ? "暂挂" : "恢复") + "</button>");
      html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="catchUpGemini" data-id="' + esc(t.id) + '">咨询Gemini砍枝节</button>');
      html.push('<button type="button" class="btn btn-sage btn-sm" data-act="catchUpSpread" data-id="' + esc(t.id) + '">均摊7天补积木</button>');
      html.push("</div>");
      html.push("</section>");
    });

    return html.join("");
  }

  // ==================== V15 Subpage 3: Four Departments Workspace ====================
  function renderDepartmentsSubpage(s) {
    var html = [];
    html.push(renderSubpageBar("四大部门工作舱", "公司制闭环"));
    var openCount = (s.todaySlices || []).filter(function (sl) { return sl.status === "open"; }).length;
    var activeTracks = (s.horizonTracks || []).filter(function (t) { return t.active; });
    var realTasks = s.realTasks72h || [];
    var frags = s.pureFragments || [];

    // Dept 1
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">① 统筹规划部（每日接力编排）</span><span class="pill ' + (openCount < 2 ? "pill-amber" : "pill-sage") + '">待跑 ' + openCount + " 块</span></div>");
    html.push('<p class="hero-sub" style="margin-top:4px;">监督队列是否残缺（&lt;2块亮灯），用积木和 3 招微调防“一天全崩”。</p>');
    html.push('<div class="chip-group" style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-sm" data-act="goLego">进积木排班工坊</button><button type="button" class="btn btn-sapphire btn-sm" data-act="fireRouter" data-val="schedule">发统筹排班单 → Gemini</button></div>');
    html.push("</section>");

    // Dept 2
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">② 谋划长期部（WIP &amp; NextTodo）</span><span class="pill pill-sapphire">激活 ' + activeTracks.length + " 轨</span></div>");
    html.push('<p class="hero-sub" style="margin-top:4px;">紧盯山丘破盲区、近7天真实槽速与10秒断点，弹性调松死线与目标。</p>');
    html.push('<div class="chip-group" style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-sm" data-act="goHorizon">进长期推进轨</button><button type="button" class="btn btn-sapphire btn-sm" data-act="fireRouter" data-val="campaign_hill">发山丘破盲区单 → Gemini</button></div>');
    html.push("</section>");

    // Dept 3
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">③ 信息收集与 72h 排雷部</span><button type="button" class="btn btn-obsidian btn-sm" data-act="openAddRealTaskModal">+ 记72h雷区</button></div>');
    html.push('<p class="hero-sub" style="margin-top:4px;">碎碎念 ' + frags.length + ' 条（实质思考 +1m）｜挂起现实硬死线 ' + realTasks.length + " 项</p>");
    html.push('<div class="list-col" style="margin-top:10px;">');
    if (realTasks.length === 0) {
      html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">未来 72h 暂无未结现实雷区</div><div class="list-item-sub">考务公告、春招投递或家人就医缴费可随时挂入。</div></div></div>');
    } else {
      realTasks.forEach(function (rt) {
        html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">[' + esc(rt.dueLabel) + "] " + esc(rt.title) + '</div><div class="list-item-sub">2m起手：' + esc(rt.firstStep) + '</div></div><button type="button" class="btn btn-sage btn-sm" data-act="completeRealTask" data-id="' + esc(rt.id) + '">销账</button></div>');
      });
    }
    html.push("</div>");
    html.push('<div class="chip-group" style="margin-top:10px;"><button type="button" class="btn btn-sapphire btn-sm" data-act="fireRouter" data-val="inbox_clear">发信息清淤单 → Gemini</button><button type="button" class="btn btn-porcelain btn-sm" data-act="openAddFragment">+ 记1条碎碎念</button></div>');
    html.push("</section>");

    // Dept 4
    var ch = s.activeChallenge;
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">④ 行为审计与挑战码部</span><span class="pill ' + (ch && ch.tainted ? "pill-vermilion" : "pill-sage") + '">' + (ch ? esc(ch.code + (ch.tainted ? " 已污染" : " 干净")) : "未签发挑战码") + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:4px;">对照客观耗时抓出空聊与隐性漏电，一键双写 Obsidian 4 份主档案。</p>');
    html.push('<div class="chip-group" style="margin-top:10px;"><button type="button" class="btn btn-sapphire btn-sm" data-act="fireRouter" data-val="behavior_audit">发行为审计单 → Gemini</button><button type="button" class="btn btn-sage btn-sm" data-act="syncObsidianNow">同步 Obsidian 4档</button></div>');
    html.push("</section>");

    return html.join("");
  }

  // ==================== V15 Subpage 4: Super Dispatcher & Gemini 5 Routers ====================
  function renderDispatcherSubpage(s) {
    var html = [];
    html.push(renderSubpageBar("⌘ 超级调度台 & Gemini 触发器", "零API直联"));

    // Quick Timer & Pass Revocation
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">快速开机与总闸</span>' + (s.activePassInfo ? '<button type="button" class="btn btn-vermilion btn-sm" data-act="revokeActivePassNow">吊销放风</button>' : '<span class="pill pill-neutral">当前无临时放风</span>') + "</div>");
    if (s.activePassInfo) {
      html.push('<p class="hero-sub" style="color:#D65A38;margin-top:4px;">生效中通行证：' + esc(s.activePassInfo) + "</p>");
    }
    html.push('<div class="chip-group" style="margin-top:10px;">');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="startSlice10">10m 破冰</button>');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="startSlice15">15m 标准</button>');
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="startSlice25">25m 深潜</button>');
    html.push('<button type="button" class="btn btn-sage btn-sm" data-act="startSlice45">45m 大块</button>');
    html.push("</div>");
    html.push("</section>");

    // Gemini 5 Targeted Context Routers
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">Gemini 5 大定向触发器</span><button type="button" class="btn btn-sapphire btn-sm" data-act="openSmartImport">3秒智能导入</button></div>');
    html.push('<p class="hero-sub" style="margin-top:4px;">每次自带紧凑现场快照并开 90s 免误拦窗；聊完切回自动抓取。</p>');
    html.push('<div class="list-col" style="margin-top:10px;">');
    [
      ["schedule", "① 统筹排班单", "带当前积木缺口与四栏耗时定 2-3h 接力"],
      ["verify_15m", "② 15m 带挑战码图审验收单", "自动挂最近20m截图 + K-XXXX 防伪挑战码"],
      ["campaign_hill", "③ 长期山丘破盲区砍范围单", "带 10s 断点与近7天真实槽速做减法"],
      ["inbox_clear", "④ 碎碎念清淤与 72h 排雷单", "归并杂念到长期轨并吐出 2m 排雷首步"],
      ["behavior_audit", "⑤ 4栏实测与空聊审计单", "对比 AI 与净产出，裁决是否收紧或调松槽数"]
    ].forEach(function (item) {
      html.push('<div class="list-item" data-act="fireRouter" data-val="' + item[0] + '"><div class="list-item-main"><div class="list-item-title">' + item[1] + '</div><div class="list-item-sub">' + item[2] + '</div></div><span class="pill pill-obsidian">出发</span></div>');
    });
    html.push("</div>");
    html.push("</section>");

    // Subpage & Modal Shortcuts
    html.push('<section class="porcelain-card">');
    html.push('<div class="micro-grid">');
    html.push('<button type="button" class="micro-chip" data-act="goLego">积木工坊</button>');
    html.push('<button type="button" class="micro-chip" data-act="goHorizon">长期推进轨</button>');
    html.push('<button type="button" class="micro-chip" data-act="goDepartments">四大部门</button>');
    html.push('<button type="button" class="micro-chip" data-act="goHistory">分类折叠历史</button>');
    html.push("</div>");
    html.push("</section>");

    return html.join("");
  }

  // ==================== V15 Subpage 5: Categorized Daily Folded Chinese History ====================
  function renderHistorySubpage(s) {
    var html = [];
    html.push(renderSubpageBar("分类按日折叠历史账", "中文业务标签"));

    html.push('<section class="porcelain-card" style="padding:12px 14px;">');
    html.push('<div class="row-between">');
    html.push('<div class="chip-group">');
    [["today", "今日"], ["7d", "近7天"]].forEach(function (pair) {
      html.push('<button type="button" class="btn btn-sm ' + (historyRange === pair[0] ? "btn-obsidian" : "btn-porcelain") + '" data-act="setHistRange" data-val="' + pair[0] + '">' + pair[1] + "</button>");
    });
    html.push("</div>");
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="runCleanupNow">清除&gt;30天冷账</button>');
    html.push("</div>");
    html.push('<div class="chip-group" style="margin-top:8px;">');
    [["all", "全部"], ["slice", "学习切片"], ["gemini", "Gemini调度"], ["audit", "违约审计"]].forEach(function (pair) {
      html.push('<button type="button" class="btn btn-sm ' + (historyCat === pair[0] ? "btn-sapphire" : "btn-porcelain") + '" data-act="setHistCat" data-val="' + pair[0] + '">' + pair[1] + "</button>");
    });
    html.push("</div>");
    html.push("</section>");

    var rawDays = historyRange === "today" ? (s.foldedHistoryToday || []) : (s.foldedHistory7d || []);
    var renderedGroups = 0;
    rawDays.forEach(function (dayGroup, idx) {
      var filtered = (dayGroup.items || []).filter(function (it) {
        return historyCat === "all" || it.categoryCode === historyCat;
      });
      if (filtered.length === 0) return;
      renderedGroups++;
      html.push('<details class="fold-day" ' + (idx === 0 ? "open" : "") + ">");
      html.push("<summary><span>" + esc(dayGroup.day) + '</span><span class="pill pill-neutral">' + esc(dayGroup.summaryHeader) + "</span></summary>");
      html.push('<div class="list-col" style="margin-top:10px;">');
      filtered.forEach(function (it) {
        var bCls = "pill-" + (it.badgeTone || "neutral");
        html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + esc(it.timeHhmm) + " · " + esc(it.title) + '</div><div class="list-item-sub">' + esc(it.detail) + '</div></div><span class="pill ' + bCls + '">' + esc(it.badgeLabel) + "</span></div>");
      });
      html.push("</div>");
      html.push("</details>");
    });
    if (renderedGroups === 0) {
      html.push('<section class="porcelain-card"><p class="hero-sub">当前筛选条件下暂无流水记录。</p></section>');
    }
    return html.join("");
  }

  // ==================== Modals / Bottom Sheets ====================
  function openSmartImportModal() {
    var rawJson = callNative("getSmartImportDraftJson");
    var d = {
      mode: "专注",
      focusAnchor12: "",
      pullbackMin: 15,
      allowAppQuery: "",
      allowMinutes: 0,
      verifyQuestion: "",
      challengeCode: "",
      sourceKind: "empty",
      rawPreview: ""
    };
    if (rawJson) {
      try {
        var parsed = JSON.parse(rawJson);
        if (parsed && typeof parsed === "object") d = parsed;
      } catch (e) {}
    }
    var html = [];
    html.push('<h2 class="sheet-title">3 秒智能导入 Gemini 指令</h2>');
    html.push('<p class="sheet-sub">已自动兼容空格/竖线/自然回复；微调两字即可生效并可直接开跑 15m。</p>');
    if (d.rawPreview) {
      html.push('<div class="harvest-preview" style="margin-bottom:8px;">' + esc(d.rawPreview) + "</div>");
    }
    html.push('<label class="field-label">12 字核心焦点</label>');
    html.push('<input id="si-focus" class="field-input" value="' + esc(d.focusAnchor12 || "") + '" placeholder="如：资料分析P14前5题" maxlength="20" />');
    html.push('<label class="field-label">模式与切片拉回分钟</label>');
    html.push('<div class="row-center">');
    html.push('<input id="si-mode" class="field-input" style="flex:1;" value="' + esc(d.mode || "专注") + '" maxlength="12" />');
    html.push('<input id="si-min" type="number" class="field-input" style="width:92px;" value="' + (d.pullbackMin || 15) + '" min="5" max="60" />');
    html.push("</div>");
    html.push('<label class="field-label">放行应用（纯纸笔可留空）与验收追问</label>');
    html.push('<input id="si-allow" class="field-input" value="' + esc(d.allowAppQuery || "") + '" placeholder="留空表示纯纸笔/不额外放行" maxlength="32" />');
    html.push('<input id="si-verify" class="field-input" style="margin-top:8px;" value="' + esc(d.verifyQuestion || "") + '" placeholder="结束后交哪句话或哪张图…" maxlength="120" />');
    html.push('<input id="si-code" type="hidden" value="' + esc(d.challengeCode || "") + '" />');
    html.push('<div class="chip-group" style="margin-top:14px;">');
    html.push('<button type="button" class="btn btn-obsidian" id="si-save-start" style="flex:1;">采纳并立刻开跑</button>');
    html.push('<button type="button" class="btn btn-porcelain" id="si-save-only">仅保存生效</button>');
    html.push("</div>");
    openSheet(html.join(""));
    setTimeout(function () {
      function submitImport(startNow) {
        var payload = {
          focusAnchor12: (document.getElementById("si-focus").value || "").trim(),
          mode: (document.getElementById("si-mode").value || "专注").trim(),
          pullbackMin: parseInt(document.getElementById("si-min").value, 10) || 15,
          allowAppQuery: (document.getElementById("si-allow").value || "").trim(),
          verifyQuestion: (document.getElementById("si-verify").value || "").trim(),
          challengeCode: (document.getElementById("si-code").value || "").trim(),
          startNow: startNow
        };
        callNative("applySmartImportJson", JSON.stringify(payload));
        closeSheet();
      }
      var b1 = document.getElementById("si-save-start");
      var b2 = document.getElementById("si-save-only");
      if (b1) b1.addEventListener("click", function () { submitImport(true); });
      if (b2) b2.addEventListener("click", function () { submitImport(false); });
    }, 40);
  }

  function openAddFragmentModal() {
    var html = [];
    html.push('<h2 class="sheet-title">记一条纯净碎碎念（立刻入账 +1m）</h2>');
    html.push('<p class="sheet-sub">写完立刻回归手头切片，系统罚扣已与这里物理隔离</p>');
    html.push('<input id="frag-input" class="field-input" placeholder="输入实质想法或待处理念头…" maxlength="120" />');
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
    }, 40);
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
    }, 40);
  }

  function openUrgentSubModal(sliceId) {
    var html = [];
    html.push('<h2 class="sheet-title">突发急事合法替换</h2>');
    html.push('<p class="sheet-sub">必须写清具体事务与时限（完成后强制交回执，防娱乐借口放水）</p>');
    html.push('<input id="urg-title" class="field-input" placeholder="急事内容（≥4字，如：联系社区确认医保）" maxlength="36" />');
    html.push('<input id="urg-dl" class="field-input" style="margin-top:8px;" placeholder="时限（如：16:30前）" maxlength="16" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-vermilion btn-full" id="urg-submit">确认替换当前切片</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("urg-submit");
      if (btn) {
        btn.addEventListener("click", function () {
          var t = (document.getElementById("urg-title").value || "").trim();
          var dl = (document.getElementById("urg-dl").value || "").trim();
          callNative("negotiateQueue", JSON.stringify({ op: "substitute", targetSliceId: sliceId, urgentTitle: t, urgentDeadline: dl }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openCreateBrickModal() {
    var html = [];
    html.push('<h2 class="sheet-title">自建高频动作积木</h2>');
    html.push('<p class="sheet-sub">存进你的积木库，今后 1 键点击拼入今日队列</p>');
    html.push('<input id="cb-title" class="field-input" placeholder="积木名称（如：刷公基错题20道）" maxlength="36" />');
    html.push('<label class="field-label">槽数（每槽 15m）与交付物</label>');
    html.push('<select id="cb-slots" class="field-select"><option value="1">1 槽 (15m)</option><option value="2">2 槽 (30m)</option><option value="3">3 槽 (45m)</option></select>');
    html.push('<input id="cb-proof" class="field-input" style="margin-top:8px;" placeholder="交账证明（如：错题本拍照）" maxlength="40" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="cb-submit">保存积木</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("cb-submit");
      if (btn) {
        btn.addEventListener("click", function () {
          var title = (document.getElementById("cb-title").value || "").trim();
          var slots = parseInt(document.getElementById("cb-slots").value, 10) || 1;
          var proof = (document.getElementById("cb-proof").value || "").trim();
          if (!title) return;
          callNative("createCustomBrick", JSON.stringify({ title: title, slotsCount: slots, proofHint: proof }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openCreateTrackModal() {
    var html = [];
    html.push('<h2 class="sheet-title">新建长期推进轨道</h2>');
    html.push('<p class="sheet-sub">按 15m 槽位估算总投入，日后可随时弹性增减槽数或延后死线</p>');
    html.push('<input id="nt-title" class="field-input" placeholder="轨道名称（如：图形推理专项突破）" maxlength="40" />');
    html.push('<label class="field-label">目标槽数与截止日期</label>');
    html.push('<div class="row-center"><input id="nt-slots" type="number" class="field-input" value="30" min="4" max="500" /><input id="nt-dl" class="field-input" value="2026-12-31" placeholder="yyyy-MM-dd" /></div>');
    html.push('<input id="nt-bp" class="field-input" style="margin-top:8px;" placeholder="第1步 10秒断点（如：第1讲第3页）" maxlength="60" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="nt-submit">创建轨道</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("nt-submit");
      if (btn) {
        btn.addEventListener("click", function () {
          var title = (document.getElementById("nt-title").value || "").trim();
          if (!title) return;
          callNative("createHorizonTrack", JSON.stringify({
            title: title,
            totalTargetSlots: parseInt(document.getElementById("nt-slots").value, 10) || 30,
            deadlineDate: (document.getElementById("nt-dl").value || "2026-12-31").trim(),
            lastBreakpoint10s: (document.getElementById("nt-bp").value || "").trim()
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openEditBreakpointModal(trackId) {
    var t = (lastState.horizonTracks || []).filter(function (x) { return x.id === trackId; })[0];
    if (!t) return;
    var html = [];
    html.push('<h2 class="sheet-title">更新 10 秒断点与盲区</h2>');
    html.push('<p class="sheet-sub">写到精确页码/集数，下次零阻力接起</p>');
    html.push('<label class="field-label">上次 10 秒断点</label>');
    html.push('<input id="bp-text" class="field-input" value="' + esc(t.lastBreakpoint10s || "") + '" maxlength="100" />');
    html.push('<label class="field-label">当前核心卡点盲区</label>');
    html.push('<input id="bp-note" class="field-input" value="' + esc(t.bottleneckNote || "") + '" maxlength="100" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="bp-submit">保存断点</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("bp-submit");
      if (btn) {
        btn.addEventListener("click", function () {
          callNative("updateHorizonTrack", JSON.stringify({
            trackId: trackId,
            lastBreakpoint10s: (document.getElementById("bp-text").value || "").trim(),
            bottleneckNote: (document.getElementById("bp-note").value || "").trim()
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openEditYearVisionModal() {
    var g = (lastState.yearVisions || [])[0] || { id: "yr_2026_core", title: "2026 考公上岸 + 软工春招突围", annualTargetSlots: 1800 };
    var html = [];
    html.push('<h2 class="sheet-title">弹性修订年度北极星目标</h2>');
    html.push('<input id="yv-title" class="field-input" value="' + esc(g.title) + '" maxlength="50" />');
    html.push('<label class="field-label">年度目标总槽数（1槽=15m）</label>');
    html.push('<input id="yv-slots" type="number" class="field-input" value="' + (g.annualTargetSlots || 1800) + '" min="100" max="6000" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="yv-submit">保存年度目标</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("yv-submit");
      if (btn) {
        btn.addEventListener("click", function () {
          callNative("updateYearVision", JSON.stringify({
            id: g.id,
            title: (document.getElementById("yv-title").value || "").trim(),
            annualTargetSlots: parseInt(document.getElementById("yv-slots").value, 10) || 1800
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openAddRealTaskModal() {
    var html = [];
    html.push('<h2 class="sheet-title">登记 72h 现实硬死线</h2>');
    html.push('<p class="sheet-sub">家事就医、考务报名或求职面试，禁止口头挂空</p>');
    html.push('<input id="rt-raw" class="field-input" placeholder="如：周四下午3点核对省考职位并带资料" maxlength="80" />');
    html.push('<input id="rt-step" class="field-input" style="margin-top:8px;" placeholder="2分钟物理起手（可选）" maxlength="60" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="rt-submit">写入 72h 排雷雷达</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("rt-submit");
      if (btn) {
        btn.addEventListener("click", function () {
          var raw = (document.getElementById("rt-raw").value || "").trim();
          if (!raw) return;
          callNative("addRealTask72h", JSON.stringify({
            rawInput: raw,
            firstStep: (document.getElementById("rt-step").value || "").trim()
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function handleAction(el) {
    var act = el.getAttribute("data-act");
    var val = el.getAttribute("data-val") || "";
    var id = el.getAttribute("data-id") || "";
    switch (act) {
      case "backFromSubpage":
        openSubpage("");
        return;
      case "goLego":
        openSubpage("lego");
        return;
      case "goHorizon":
        openSubpage("horizon");
        return;
      case "goDepartments":
        openSubpage("departments");
        return;
      case "goDispatcher":
        openSubpage("dispatcher");
        return;
      case "goHistory":
        openSubpage("history");
        return;
      case "deckPrev":
        deckIndex = (deckIndex + 2) % 3;
        render();
        return;
      case "deckNext":
        deckIndex = (deckIndex + 1) % 3;
        render();
        return;
      case "setHorizonView":
        horizonView = val || "tracks";
        render();
        return;
      case "setHistRange":
        historyRange = val || "today";
        render();
        return;
      case "setHistCat":
        historyCat = val || "all";
        render();
        return;
      case "setBrickCat":
        brickCatFilter = val || "all";
        render();
        return;
      case "openSmartImport":
        openSmartImportModal();
        return;
      case "openAddFragment":
        openAddFragmentModal();
        return;
      case "editAnchor":
        openEditAnchorModal();
        return;
      case "openCreateBrickModal":
        openCreateBrickModal();
        return;
      case "openCreateTrackModal":
        openCreateTrackModal();
        return;
      case "editTrackBreakpointModal":
        openEditBreakpointModal(id);
        return;
      case "editYearVisionModal":
        openEditYearVisionModal();
        return;
      case "openAddRealTaskModal":
        openAddRealTaskModal();
        return;
      case "urgentSubSliceModal":
        openUrgentSubModal(id);
        return;
      case "setSlotTarget":
        callNative("setDailyTargetSlots", val);
        return;
      case "setSlotStep":
        callNative("setSlotsPerPass", val);
        return;
      case "addBrick":
        callNative("addBrickToQueue", id);
        return;
      case "startSliceId":
        callNative("startQueueSlice", id);
        return;
      case "completeSliceId":
        callNative("completeQueueSlice", id);
        return;
      case "deleteSliceId":
        callNative("deleteQueueSlice", id);
        return;
      case "swapSliceUp":
        callNative("negotiateQueue", JSON.stringify({ op: "swap_up", targetSliceId: id }));
        return;
      case "downscaleSliceId":
        callNative("negotiateQueue", JSON.stringify({ op: "downscale", targetSliceId: id }));
        return;
      case "migrateDownscale":
        callNative("migrateSlices", "downscale");
        return;
      case "migrateKeepTop2":
        callNative("migrateSlices", "drop_done_keep_top2");
        return;
      case "advanceTrackSlot":
        callNative("updateHorizonTrack", JSON.stringify({ trackId: id, deltaDoneSlots: 1 }));
        return;
      case "shiftTrackDeadline7":
        callNative("updateHorizonTrack", JSON.stringify({ trackId: id, shiftDeadlineDays: 7 }));
        return;
      case "trimTrackTarget10":
        callNative("updateHorizonTrack", JSON.stringify({ trackId: id, deltaTargetSlots: -10 }));
        return;
      case "toggleTrackActive":
        callNative("updateHorizonTrack", JSON.stringify({ trackId: id, toggleActive: true }));
        return;
      case "catchUpGemini":
        callNative("applyHorizonCatchUp", JSON.stringify({ trackId: id, strategy: "trim_gemini" }));
        return;
      case "catchUpSpread":
        callNative("applyHorizonCatchUp", JSON.stringify({ trackId: id, strategy: "spread_7d" }));
        return;
      case "fireRouter":
        callNative("fireGeminiRouter", val);
        return;
      case "completeRealTask":
        callNative("completeRealTask72h", id);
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
      case "startSlice10":
        callNative("startFocusSlice", "10");
        return;
      case "startSlice15":
        callNative("startFocusSlice", "15");
        return;
      case "startSlice25":
        callNative("startFocusSlice", "25");
        return;
      case "startSlice45":
        callNative("startFocusSlice", "45");
        return;
      case "consultSlotsGemini":
      case "runCleanupNow":
      case "grantA11ySelfHeal":
      case "restartA11yNow":
      case "revokeActivePassNow":
      case "drillIdleGate":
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
    }
  }

  function render() {
    var root = document.getElementById("page-content");
    if (!root) return;
    try {
      syncDockVisibility();
      if (activeSubpage === "lego") {
        root.innerHTML = renderLegoSubpage(lastState);
      } else if (activeSubpage === "horizon") {
        root.innerHTML = renderHorizonSubpage(lastState);
      } else if (activeSubpage === "departments") {
        root.innerHTML = renderDepartmentsSubpage(lastState);
      } else if (activeSubpage === "dispatcher") {
        root.innerHTML = renderDispatcherSubpage(lastState);
      } else if (activeSubpage === "history") {
        root.innerHTML = renderHistorySubpage(lastState);
      } else if (currentTab === "archive") {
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
        handleAction(el);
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

  window.handleAndroidBack = function () {
    if (isSheetOpen()) {
      closeSheet();
      return "handled";
    }
    if (activeSubpage) {
      openSubpage("");
      return "handled";
    }
    return "";
  };

  // Expose helper for headless verification
  window.__setUiRoute = function (tab, subpage, hView) {
    if (tab) currentTab = tab;
    if (subpage !== undefined) activeSubpage = subpage;
    if (hView) horizonView = hView;
    render();
  };

  bindTabs();
  render();
  callNative("requestInitialState");
})();
