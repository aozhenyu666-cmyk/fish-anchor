(function () {
  var currentTab = "now";
  var activeSubpage = ""; // "" | "lego" | "horizon" | "horizon_year" | "horizon_month" | "horizon_week" | "horizon_day" | "departments" | "dispatcher" | "history"
  var deckIndex = 0;
  var horizonView = "week"; // "year" | "month" | "week" | "day" | "tracks" | "heatmap"
  var historyRange = "today"; // "today" | "7d"
  var historyCat = "all"; // "all" | "slice" | "gemini" | "audit"
  var brickCatFilter = "all";
  var pendingRenderAfterInput = false;
  var lastRenderedDigest = "";
  var isCompilingDs = false;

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
    if (pendingRenderAfterInput) {
      pendingRenderAfterInput = false;
      lastRenderedDigest = "";
      render();
    }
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

  function renderChronoCaliperHtml(s) {
    var k = s.kinetics || {};
    if (s.liveOnline) {
      var rem = k.liveKeepaliveRemSec != null ? k.liveKeepaliveRemSec : 90;
      var pct = Math.max(4, Math.min(100, Math.round((rem / 90) * 100)));
      var warnCls = (k.liveKeepaliveWarn || rem <= 15) ? "warn" : "";
      var txt = rem <= 15 ? ("静音倒数 " + rem + "s · 即将触发心跳提醒") : ("90s 静音保活刻度 · 剩 " + rem + "s");
      return '<div class="chrono-caliper"><div class="row-between"><span style="font-size:10.5px;font-weight:700;color:' + (warnCls ? "#D98218" : "#0D8A6A") + ';">' + esc(txt) + '</span><span style="font-size:10.5px;font-weight:700;color:#5A6478;">' + rem + 's/90s</span></div><div class="chrono-track"><div class="chrono-fill ' + warnCls + '" style="width:' + pct + '%"></div></div></div>';
    }
    var grace = k.liveGraceSec || s.liveGraceSec || 8;
    var off = k.liveOfflineSec || 0;
    var pullPct = Math.max(8, Math.min(100, Math.round(((grace - off) / Math.max(1, grace)) * 100)));
    return '<div class="chrono-caliper"><div class="row-between"><span style="font-size:10.5px;font-weight:700;color:#D65A38;">离线抓回警戒 · 宽限 ' + grace + 's</span><span style="font-size:10.5px;font-weight:700;color:#5A6478;">' + (s.strictLiveGuard ? "门禁武装" : "自由") + '</span></div><div class="chrono-track"><div class="chrono-fill pullback" style="width:' + pullPct + '%"></div></div></div>';
  }

  function renderTriLatchHtml(s) {
    var k = s.kinetics || {};
    var items = [
      { ok: !!k.latchTimeWallOk, txt: k.latchTimeWallOk ? "✓ 9m时间墙" : "□ 9m时间墙" },
      { ok: !!k.latchFreshPicOk, txt: k.latchFreshPicOk ? "✓ 20m图戳" : "□ 待近20m图" },
      { ok: !!k.latchDeepSeekReady, txt: k.latchDeepSeekReady ? "✓ DS多模态" : "□ DS离线兜底" }
    ];
    return '<div class="tri-latch">' + items.map(function (it) {
      return '<div class="latch-unit ' + (it.ok ? "cleared" : "") + '">' + esc(it.txt) + "</div>";
    }).join("") + "</div>";
  }

  function renderFluidTankHtml(s, vDone, vTarget) {
    var k = s.kinetics || {};
    var pct = k.quotaFluidPct != null ? k.quotaFluidPct : Math.min(100, Math.round(((vDone || 0) * 100) / Math.max(1, vTarget || 16)));
    return '<div class="fluid-tank"><div class="fluid-fill" style="width:' + pct + '%"></div><div class="fluid-label"><span>蓄能液面 ' + pct + '%</span><span>' + (s.breakBankMin || 0) + 'm</span></div></div>';
  }

  function renderRibbon24hHtml(s) {
    var k = s.kinetics || {};
    var pS = k.ribbonStudyPct || 0;
    var pA = k.ribbonAiPct || 0;
    var pG = k.ribbonGreyPct || 0;
    var pE = k.ribbonEntPct || 0;
    var hasAny = (pS + pA + pG + pE) > 0;
    var bar = hasAny
      ? '<div class="ribbon-24h"><div class="ribbon-seg-study" style="width:' + pS + '%"></div><div class="ribbon-seg-ai" style="width:' + pA + '%"></div><div class="ribbon-seg-grey" style="width:' + pG + '%"></div><div class="ribbon-seg-ent" style="width:' + pE + '%"></div></div>'
      : '<div class="ribbon-24h"><div class="ribbon-seg-study" style="width:0%"></div></div>';
    return '<section class="porcelain-card" style="padding:11px 14px;"><div class="row-between"><span class="tile-title" style="font-size:13px;">今日 24h 真实像素时间色带</span><span style="font-size:10.5px;color:#5A6478;">学 ' + (s.studyMin || 0) + 'm · AI ' + (s.aiMin || 0) + 'm · 娱 ' + (s.entMin || 0) + 'm</span></div>' + bar + '<div class="ribbon-legend"><span>蓝=专注 ' + pS + '%</span><span>绿=伴航 ' + pA + '%</span><span>金=灰区 ' + pG + '%</span><span>红=红区 ' + pE + '%</span></div></section>';
  }

  function renderNowTab(s) {
    var html = [];
    if (isCompilingDs) {
      html.push('<div class="compiler-pulse"><div class="compiler-pulse-bar"></div></div>');
    }

    // 0. V17 DeepSeek Spring-Unfold Compiled Harvest Card
    if (s.compiledHarvest) {
      var ch = s.compiledHarvest;
      html.push('<section class="porcelain-card spring-unfold" style="border:1px solid rgba(47,90,246,0.32);">');
      html.push('<div class="row-between"><span class="pill pill-sapphire">DS 参谋编译草案</span><span class="pill pill-neutral">' + (ch.slices ? ch.slices.length : 0) + " 块积木</span></div>");
      html.push('<div class="hero-title" style="font-size:15.5px;margin-top:7px;">' + esc(ch.summary || "外脑对话已结构化就绪") + "</div>");
      if (ch.weekOneThing) html.push('<p class="hero-sub">周头等大事：' + esc(ch.weekOneThing) + "</p>");
      if (ch.deadline72h) html.push('<p class="hero-sub" style="color:#D65A38;">72h硬死线：' + esc(ch.deadline72h) + "</p>");
      if (ch.slices && ch.slices.length) {
        html.push('<div class="list-col" style="margin-top:8px;">');
        ch.slices.forEach(function (sl) {
          html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + esc(sl.title) + '</div><div class="list-item-sub">' + sl.durationMin + "m · " + esc(sl.proofSpec) + "</div></div></div>");
        });
        html.push("</div>");
      }
      html.push('<div class="chip-group" style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-sm" data-act="applyCompiledHarvest">一键全部生效入库</button><button type="button" class="btn btn-porcelain btn-sm" data-act="dismissCompiledHarvest">忽略</button></div>');
      html.push("</section>");
    }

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
      html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="compileHarvestDs">DS 免口令编译</button>');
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

    html.push(renderTriLatchHtml(s));
    html.push(renderChronoCaliperHtml(s));
    html.push("</section>");

    // 3. Strictly Spaced 2x2 White Porcelain Bento Matrix (gap: 14px)
    var vg = s.vaultGate || {};
    var vDone = vg.verifiedSlotsToday || 0;
    var vTarget = vg.dailyTargetSlots || s.dailyTargetSlots || 16;
    var activeTracks = (s.horizonTracks || []).filter(function (t) { return t.active; });
    var primaryTrack = activeTracks[0] || (s.horizonTracks || [])[0] || null;

    html.push('<section class="bento">');

    // Tile 1: Flexible 15-25 Slot Vault Lock + Fluid Quota Tank
    html.push('<article class="tile-card tile-sky" data-act="openBreakWithdraw">');
    html.push('<div class="row-between"><span class="tile-title">验收金库</span><span class="pill ' + (vg.canWithdraw ? "pill-sage" : "pill-sapphire") + '">' + esc(vg.statusBadge || "验收锁") + "</span></div>");
    html.push('<div><div class="tile-metric">' + vDone + "<small>/" + vTarget + " 槽</small></div><div class=\"tile-sub\">每" + (vg.slotsPerPass || 3) + "槽解1券 · 余额可兑</div></div>");
    html.push(renderFluidTankHtml(s, vDone, vTarget));
    html.push("</article>");

    // Tile 2: Lego Block Scheduler Workshop (Subpage)
    html.push('<article class="tile-card" data-act="goLego">');
    html.push('<div class="row-between"><span class="tile-title">积木排班</span><span class="pill pill-amber">15-25槽</span></div>');
    html.push('<div><div class="tile-metric">' + openSlices.length + '<small>块待跑</small></div><div class="tile-sub">' + esc(nextSliceTitle ? "下步：" + nextSliceTitle : "点此拼入15m预制积木") + "</div></div>");
    html.push('<div class="tile-sub" style="color:#2457D6;font-weight:700;">拼积木 / 咨询调槽 →</div>');
    html.push("</article>");

    // Tile 3: 4-Layer Progressive Convergence Horizon (Year -> Month -> Week -> Day)
    var pName = primaryTrack ? primaryTrack.title : "行测+申论+求职总轨";
    var hwModel = s.horizonWeekModel || {};
    var hwLabel = hwModel.weekKey ? (hwModel.weekKey + " · " + (hwModel.totalVerifiedSlots || 0) + "槽") : "本周推进";
    var pPct = primaryTrack ? primaryTrack.progressPct : 0;
    html.push('<article class="tile-card" data-act="goHorizon">');
    html.push('<div class="row-between"><span class="tile-title">四层收敛规划</span><span class="pill pill-sage">' + esc(hwLabel) + "</span></div>");
    html.push('<div><div class="tile-metric">' + pPct + '<small>%</small></div><div class="tile-sub">' + esc(hwModel.focusOneThing || pName) + "</div></div>");
    html.push('<div class="tile-sub" style="color:#2457D6;font-weight:700;">年 › 月 › 周 › 日 逐级收敛 →</div>');
    html.push("</article>");

    // Tile 4: Four Departments + 3s Smart Import + Sanctuary Wheel Entry
    var r72Count = (s.realTasks72h || []).length;
    var fragCount = (s.pureFragments || []).length;
    html.push('<article class="tile-card">');
    html.push('<div class="row-between"><span class="tile-title">四部与时之轮</span><span class="pill pill-neutral">72h=' + r72Count + "</span></div>");
    html.push('<div class="micro-grid">');
    html.push('<button type="button" class="micro-chip" data-act="goDepartments">四大部门</button>');
    html.push('<button type="button" class="micro-chip" data-act="openSmartImport">3秒导入</button>');
    html.push('<button type="button" class="micro-chip" data-act="openAddFragment">+碎碎念(' + fragCount + ")</button>");
    html.push('<button type="button" class="micro-chip" style="color:#2F5AF6;" data-act="openSanctuaryNow">时之轮圣殿</button>');
    html.push("</div>");
    html.push("</article>");

    html.push("</section>");
    html.push(renderRibbon24hHtml(s));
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

    // Card 0: Wheel of Time Sanctuary Positive Entry Mode (V16)
    var sMode = s.sanctuaryMode || "trial_soft";
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">时之轮 · 正向锁机入口圣殿</span><span class="pill pill-sapphire">' + esc(s.sanctuaryModeLabel || "柔和试做圣殿") + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:6px;">以「只能进时之轮 + 白名单入口」取代传统硬弹窗，柔和试做版防死锁且支持 S1-S3 防划走兜底。</p>');
    html.push('<div class="chip-group" style="margin-top:10px;">');
    [["off", "传统守卫"], ["trial_soft", "柔和试做圣殿"], ["strict_portal", "严格正向入口"]].forEach(function (pair) {
      var cls = sMode === pair[0] ? "btn-obsidian" : "btn-porcelain";
      html.push('<button type="button" class="btn btn-sm ' + cls + '" data-act="setSanctuaryMode" data-val="' + pair[0] + '">' + pair[1] + "</button>");
    });
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="openSanctuaryNow">进入时之轮</button>');
    html.push("</div>");
    html.push("</section>");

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

  // ==================== V16 Subpage 2: 4-Layer Progressive Convergence (Year -> Month -> Week -> Day) ====================
  function renderHorizonSvgBars(values, labels, accentHex) {
    if (!values || !values.length) return "";
    var maxV = 1;
    values.forEach(function (v) { if ((v || 0) > maxV) maxV = v; });
    var w = 320;
    var h = 92;
    var barAreaH = 66;
    var step = w / values.length;
    var bw = Math.max(8, Math.floor(step * 0.56));
    var out = ['<div class="svg-chart-wrap"><svg viewBox="0 0 ' + w + " " + h + '" width="100%" height="92" preserveAspectRatio="none">'];
    for (var i = 0; i < values.length; i++) {
      var v = values[i] || 0;
      var bh = v > 0 ? Math.max(8, Math.round((v / maxV) * barAreaH)) : 4;
      var x = Math.round(i * step + (step - bw) / 2);
      var y = barAreaH - bh + 4;
      var fill = v > 0 ? (accentHex || "#2F5AF6") : "#DCE4F0";
      out.push('<rect x="' + x + '" y="' + y + '" width="' + bw + '" height="' + bh + '" rx="4" fill="' + fill + '"></rect>');
      out.push('<text x="' + (x + bw / 2) + '" y="' + (h - 4) + '" text-anchor="middle" font-size="9.5" fill="#6B7487">' + esc(labels[i] || "") + "</text>");
    }
    out.push("</svg></div>");
    return out.join("");
  }

  function renderHorizonSubpage(s, forcedLevel) {
    var html = [];
    var cal = s.horizonCalendar || {};
    var tracks = s.horizonTracks || [];
    var visions = s.yearVisions || [];
    var yrGoal = visions[0] || { id: "yr_2026_core", year: "2026", title: "2026 考公上岸 + 软工春招突围", annualTargetSlots: 1800 };

    var yearM = s.horizonYearModel || {};
    var monthM = s.horizonMonthModel || {};
    var weekM = s.horizonWeekModel || {};
    var dayM = s.horizonDayModel || {};

    var lvl = forcedLevel || horizonView || "week";
    if (lvl === "tracks") lvl = "week";
    if (lvl === "heatmap") lvl = "month";

    var lvlLabelMap = { year: "年度宏观与季度", month: "月度日历与热力", week: "周度七天计划", day: "今日复盘与时间轴" };
    html.push(renderSubpageBar("四层收敛规划 · " + (lvlLabelMap[lvl] || "周度"), "点哪层看哪层 · 屏蔽其余噪声"));

    // Breadcrumb Progressive Convergence Bar
    html.push('<section class="porcelain-card" style="padding:11px 13px;">');
    html.push('<div class="horizon-breadcrumb">');
    [
      ["year", "年 " + (yearM.year || yrGoal.year || "2026")],
      ["month", "月 " + (monthM.monthKey || "").slice(-2)],
      ["week", "周 " + (weekM.weekKey || "")],
      ["day", "日 " + (dayM.dayKey || "").slice(-5)],
    ].forEach(function (pair, idx) {
      if (idx > 0) html.push('<span style="color:#9BA5B8;font-size:12px;">›</span>');
      var active = lvl === pair[0];
      html.push('<button type="button" class="crumb-pill ' + (active ? "active" : "") + '" data-act="setHorizonLevel" data-val="' + pair[0] + '">' + esc(pair[1]) + "</button>");
    });
    html.push("</div>");
    html.push("</section>");

    // LAYER 1: YEAR (Macro goals + Q1-Q4 + 12m SVG chart, hides day/week noise)
    if (lvl === "year") {
      var ySlots = yearM.totalVerifiedSlots != null ? yearM.totalVerifiedSlots : (cal.yearDoneSlots || 0);
      var yTarget = yrGoal.annualTargetSlots || cal.annualTargetSlots || 1800;
      var yPct = yTarget > 0 ? Math.min(100, Math.round((ySlots * 100) / yTarget)) : 0;
      html.push('<section class="porcelain-card">');
      html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">' + esc(yrGoal.title) + '</span><button type="button" class="btn btn-porcelain btn-sm" data-act="editYearVisionModal">改年度目标</button></div>');
      html.push('<p class="hero-sub" style="margin-top:4px;">年度实做：' + ySlots + " / " + yTarget + " 槽（" + yPct + "%）· 活跃 " + (yearM.activeDays || 0) + " 天（点击下方月份柱或进入月历收敛查看）</p>");
      html.push('<div class="bar-track" style="margin-top:8px;"><div class="bar-fill-cobalt" style="width:' + yPct + '%"></div></div>');
      var mList = yearM.months || [];
      var mVals = mList.length ? mList.map(function (x) { return x.verifiedSlots || 0; }) : (cal.monthlySlots || []);
      var mLbls = ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12"];
      html.push(renderHorizonSvgBars(mVals, mLbls, "#2F5AF6"));
      html.push('<div class="chip-group" style="margin-top:10px;">');
      mList.forEach(function (x) {
        if (x.verifiedSlots > 0 || (monthM.monthKey && x.monthKey === monthM.monthKey)) {
          html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="drillMonth" data-val="' + esc(x.monthKey) + '">' + x.monthNumber + "月 (" + x.verifiedSlots + ")</button>");
        }
      });
      html.push("</div>");
      html.push("</section>");

      var qGoals = yearM.quarterGoals || [];
      html.push('<section class="porcelain-card">');
      html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">Q1–Q4 季度锚点</span><button type="button" class="btn btn-obsidian btn-sm" data-act="openAddQuarterGoal">+ 季度目标</button></div>');
      if (!qGoals.length) {
        html.push('<p class="hero-sub" style="margin-top:8px;">当前零杂音视图：点击右上角添加本季度最核心 1-2 个硬结果。</p>');
      } else {
        html.push('<div class="quarter-grid">');
        qGoals.forEach(function (qg) {
          html.push('<div class="quarter-card" data-act="toggleQuarterGoal" data-id="' + esc(qg.id) + '">');
          html.push('<div class="row-between"><span class="quarter-badge">Q' + qg.quarter + '</span><span style="font-size:11px;font-weight:700;color:' + (qg.done ? "#0D8A6A" : "#6B7487") + ';">' + (qg.done ? "✓ 已达" : "推进中") + "</span></div>");
          html.push('<div style="margin-top:5px;font-size:13px;font-weight:700;' + (qg.done ? "text-decoration:line-through;opacity:0.65;" : "") + '">' + esc(qg.title) + "</div>");
          if (qg.metricNote) html.push('<div class="hero-sub" style="margin-top:2px;">' + esc(qg.metricNote) + "</div>");
          html.push("</div>");
        });
        html.push("</div>");
      }
      html.push("</section>");
      return html.join("");
    }

    // LAYER 2: MONTH (Real 7-col Calendar Grid + Week jump bands, hides year & hourly details)
    if (lvl === "month") {
      html.push('<section class="porcelain-card">');
      html.push('<div class="row-between"><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftMonth" data-val="-1">‹ 上月</button><span class="tile-title" style="font-size:16px;">' + esc(monthM.monthKey || "本月日历") + '</span><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftMonth" data-val="1">下月 ›</button></div>');
      html.push('<p class="hero-sub" style="margin-top:6px;text-align:center;">本月实做 ' + (monthM.monthTotalSlots || 0) + " 槽 · 活跃 " + (monthM.monthActiveDays || 0) + " 天（点任意日期直达当天复盘）</p>");
      html.push('<div class="cal-grid-7">');
      ["一", "二", "三", "四", "五", "六", "日"].forEach(function (wd) {
        html.push('<div class="cal-head-cell">' + wd + "</div>");
      });
      (monthM.cells || []).forEach(function (c) {
        var cls = "cal-cell" + (c.inCurrentMonth ? "" : " outside") + (c.isToday ? " today" : "") + (dayM.dayKey === c.dayKey ? " selected" : "");
        html.push('<div class="' + cls + '" data-act="drillDay" data-val="' + esc(c.dayKey) + '">');
        html.push('<span class="cal-num">' + c.dayOfMonth + "</span>");
        html.push('<span class="cal-dot">' + (c.verifiedSlots > 0 ? (c.verifiedSlots + "槽") : (c.hasPlanOrJournal ? "•" : "·")) + "</span>");
        html.push("</div>");
      });
      html.push("</div>");
      html.push("</section>");

      html.push('<section class="porcelain-card">');
      html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">本月周次切换</span><span class="pill pill-sapphire">点击进入周计划</span></div>');
      html.push('<div class="list-col" style="margin-top:10px;">');
      (monthM.weekBands || []).forEach(function (wb) {
        html.push('<div class="list-item" data-act="drillWeek" data-val="' + esc(wb.weekKey) + '"><div class="list-item-main"><div class="list-item-title">' + esc(wb.label) + '</div><div class="list-item-sub">' + esc(wb.focusOneThing || "点进设定本周头等大事") + '</div></div><span class="pill pill-sage">' + wb.verifiedSlots + "槽</span></div>");
      });
      html.push("</div>");
      html.push("</section>");
      return html.join("");
    }

    // LAYER 3: WEEK (WeekToDo-style 7-day planner + One Thing + SVG 7-day bars + Active NextTodo Tracks)
    if (lvl === "week") {
      html.push('<section class="porcelain-card">');
      html.push('<div class="row-between"><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftWeek" data-val="-1">‹ 上周</button><span class="tile-title" style="font-size:15.5px;">' + esc(weekM.weekKey || "本周") + " · " + esc(weekM.rangeLabel || "") + '</span><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftWeek" data-val="1">下周 ›</button></div>');
      html.push('<div class="well-box" style="margin-top:10px;">');
      html.push('<div class="well-text"><div class="well-title">本周唯一头等大事 (One Thing)</div><div class="well-sub">' + esc(weekM.focusOneThing || "尚未锚定：只定 1 件非做不可的赢面") + "</div></div>");
      html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="openWeekMetaModal">设定/周复盘</button>');
      html.push("</div>");
      var wDays = weekM.days || [];
      html.push(renderHorizonSvgBars(
        wDays.map(function (d) { return d.verifiedSlots || 0; }),
        wDays.map(function (d) { return d.dayOfWeekShort || ""; }),
        "#0D8A6A"
      ));
      html.push('<div class="week-cols">');
      wDays.forEach(function (d) {
        html.push('<div class="week-col-card ' + (d.isToday ? "today" : "") + '" data-act="editWeekDayNote" data-val="' + esc(d.dayKey) + '">');
        html.push('<div class="row-between"><strong style="font-size:12.5px;">' + esc(d.dayOfWeekShort) + " · " + d.dayOfMonth + '日</strong><span class="pill ' + (d.verifiedSlots > 0 ? "pill-sage" : "pill-neutral") + '">' + d.verifiedSlots + "槽</span></div>");
        html.push('<div class="hero-sub" style="margin-top:5px;">' + esc(d.planNote || "点写今日 1 句微排期") + "</div>");
        html.push('<div style="margin-top:6px;"><button type="button" class="btn btn-porcelain btn-sm" data-act="drillDay" data-val="' + esc(d.dayKey) + '">进当日轴 ›</button></div>');
        html.push("</div>");
      });
      html.push("</div>");
      html.push('<div class="chip-group" style="margin-top:8px;"><button type="button" class="btn btn-obsidian btn-sm" data-act="openWeekMetaModal">设定/周复盘</button><button type="button" class="btn btn-sapphire btn-sm" data-act="runDsWeekPlan">DS 按7天实干铺排本周</button></div>');
      if (weekM.reviewWin || weekM.reviewBlocker) {
        html.push('<p class="hero-sub" style="margin-top:10px;">周赢面：' + esc(weekM.reviewWin || "-") + " ｜ 周堵点：" + esc(weekM.reviewBlocker || "-") + "</p>");
      }
      html.push("</section>");

      html.push('<section class="porcelain-card" style="padding:12px 14px;"><div class="row-between"><span class="tile-title" style="font-size:14.5px;">月度战役 · NextTodo 依赖链</span><button type="button" class="btn btn-sapphire btn-sm" data-act="openCreateTrackModal">+ 新建轨道</button></div></section>');
      tracks.forEach(function (t) {
        var fc = t.forecast || {};
        var badgeCls = fc.statusCode === "on_track" || fc.statusCode === "done"
          ? "pill-sage"
          : fc.statusCode === "slight_lag" ? "pill-amber" : "pill-vermilion";
        html.push('<section class="porcelain-card" style="' + (t.active ? "" : "opacity:0.68;") + '">');
        html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">' + (t.active ? "" : "[已暂挂] ") + esc(t.title) + '</span><span class="pill ' + badgeCls + '">' + esc(fc.statusLabel || "推进中") + "</span></div>");
        html.push('<p class="hero-sub" style="margin-top:4px;">进度 ' + t.completedSlots + "/" + t.totalTargetSlots + " 槽 (" + t.progressPct + "%) · 死线 " + esc(t.deadlineDate) + "</p>");
        html.push('<div class="bar-track" style="margin-top:8px;"><div class="bar-fill-cobalt" style="width:' + Math.min(100, t.progressPct || 0) + '%"></div></div>');
        html.push('<div class="well-box" style="margin-top:10px;"><div class="well-text"><div class="well-title">10秒断点：' + esc(t.lastBreakpoint10s || "点右侧锚定进度") + '</div><div class="well-sub">卡点：' + esc(t.bottleneckNote || "暂无") + '</div></div><button type="button" class="btn btn-porcelain btn-sm" data-act="editTrackBreakpointModal" data-id="' + esc(t.id) + '">改断点</button></div>');
        if (t.milestones && t.milestones.length > 0) {
          html.push('<div class="dag-rail">');
          t.milestones.forEach(function (m) {
            var stTag = m.status === "done" ? "✓ DONE" : m.status === "ready" ? "▶ READY 当前步" : "🔒 WAITING 待解锁";
            html.push('<div class="dag-node ' + esc(m.status) + '"><div class="row-between"><span style="font-size:12.5px;font-weight:700;">' + esc(m.title) + '</span><span style="font-size:11px;font-weight:700;">' + m.completedSlots + "/" + m.targetSlots + "槽 · " + stTag + "</span></div></div>");
          });
          html.push("</div>");
        }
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

    // LAYER 4: DAY (ActivityWatch 24h bar + Today slots + Daily Journal & Energy 1-5)
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftDay" data-val="-1">‹ 前一天</button><span class="tile-title" style="font-size:16px;">' + esc(dayM.dayKey || "今日") + '</span><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftDay" data-val="1">后一天 ›</button></div>');
    html.push('<div class="metric-4" style="margin-top:12px;">');
    html.push('<div class="metric-cell"><strong>' + (dayM.verifiedSlots || 0) + '</strong><span>实做槽</span></div>');
    html.push('<div class="metric-cell"><strong>' + (dayM.studyMin || 0) + 'm</strong><span>学习正事</span></div>');
    html.push('<div class="metric-cell"><strong>' + (dayM.aiMin || 0) + 'm</strong><span>Gemini</span></div>');
    html.push('<div class="metric-cell"><strong>' + (dayM.entMin || 0) + 'm</strong><span>娱乐红区</span></div>');
    html.push("</div>");
    html.push(renderHorizonSvgBars(
      [dayM.studyMin || 0, dayM.aiMin || 0, dayM.greyMin || 0, dayM.entMin || 0],
      ["学习", "Gemini", "灰区", "娱乐"],
      "#2F5AF6"
    ));
    html.push("</section>");

    var dsInfo = s.deepSeek || {};
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">当日聚焦与精力复盘日记</span><div class="chip-group"><button type="button" class="btn btn-sapphire btn-sm" data-act="runDsDayDigest">DS 归纳今日&amp;明早</button><button type="button" class="btn btn-obsidian btn-sm" data-act="openDayJournalModal">写复盘</button></div></div>');
    html.push('<p class="hero-sub" style="margin-top:6px;">专注焦点：' + esc(dayM.focusLine || dsInfo.lastTomorrow10s || "尚未填写") + "</p>");
    html.push('<p class="hero-sub" style="margin-top:4px;">精力打分：' + (dayM.energyScore || 3) + "/5 ｜ 摘要：" + esc(dayM.summaryLine || dsInfo.lastDayDigest || "点击右上角 10 秒记完今日得失") + "</p>");
    html.push("</section>");
    html.push(renderRibbon24hHtml(s));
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
    html.push(renderSubpageBar("⌘ 超级调度台 & DeepSeek 引擎", "多模态参谋 + 本地纪委"));

    // DeepSeek Official API Engine Status & Zero-Friction Setup Card
    var ds = s.deepSeek || {};
    var dsPillCls = ds.circuitOpenRemSec > 0 ? "pill-vermilion" : (ds.configured ? "pill-sage" : "pill-amber");
    var dsPillTxt = ds.circuitOpenRemSec > 0
      ? ("熔断余" + ds.circuitOpenRemSec + "s")
      : (ds.configured ? (ds.model || "deepseek-chat") : "未填 Key (离线中)");
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">DeepSeek 官方参谋引擎</span><span class="pill ' + dsPillCls + '">' + esc(dsPillTxt) + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:5px;">' + (ds.configured ? ("今日 " + (ds.callsToday || 0) + "/" + (ds.dailyCap || 80) + " 次 · 约 " + esc(ds.estCostText || "¥0.000") + " · 上次 " + (ds.lastLatencyMs || 0) + "ms · 图像理解=" + (ds.visionEnabled ? "开" : "关")) : "填入 DeepSeek 官方 Key 即可开启 1 句话破冰降阶、免口令编译、多模态图审与周基准率铺排（无放水权）") + "</p>");
    html.push('<div class="chip-group" style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-sm" data-act="openDeepSeekConfigModal">' + (ds.configured ? "修改 DS 配置" : "填入 DeepSeek Key") + '</button><button type="button" class="btn btn-sapphire btn-sm" data-act="testDeepSeekNow">测活延迟</button></div>');
    html.push("</section>");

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

  function openAddQuarterGoalModal() {
    var html = [];
    html.push('<h2 class="sheet-title">新增季度目标 (Q1-Q4)</h2>');
    html.push('<select id="qg-q" class="field-select"><option value="1">Q1 第一季度</option><option value="2">Q2 第二季度</option><option value="3">Q3 第三季度</option><option value="4" selected>Q4 第四季度</option></select>');
    html.push('<input id="qg-title" class="field-input" style="margin-top:8px;" placeholder="例：行测套卷稳定 72+ / 春招拿到 2 个面试" maxlength="40" />');
    html.push('<input id="qg-metric" class="field-input" style="margin-top:8px;" placeholder="硬验收标准（可选）" maxlength="40" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="qg-submit">保存季度目标</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("qg-submit");
      if (btn) {
        btn.addEventListener("click", function () {
          var title = (document.getElementById("qg-title").value || "").trim();
          if (!title) return;
          callNative("updateQuarterGoal", JSON.stringify({
            op: "add",
            quarter: parseInt(document.getElementById("qg-q").value, 10) || 4,
            title: title,
            metricNote: (document.getElementById("qg-metric").value || "").trim()
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openWeekMetaModal() {
    var wm = lastState.horizonWeekModel || {};
    var html = [];
    html.push('<h2 class="sheet-title">本周头等大事与复盘 (' + esc(wm.weekKey || "") + ")</h2>");
    html.push('<label class="field-label">本周唯一头等大事 (One Thing)</label>');
    html.push('<input id="wm-one" class="field-input" value="' + esc(wm.focusOneThing || "") + '" maxlength="50" />');
    html.push('<label class="field-label">本周最高赢面</label>');
    html.push('<input id="wm-win" class="field-input" value="' + esc(wm.reviewWin || "") + '" maxlength="60" />');
    html.push('<label class="field-label">本周核心堵点/改法</label>');
    html.push('<input id="wm-blk" class="field-input" value="' + esc(wm.reviewBlocker || "") + '" maxlength="60" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="wm-submit">保存本周设定</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("wm-submit");
      if (btn) {
        btn.addEventListener("click", function () {
          callNative("updateWeekPlan", JSON.stringify({
            weekKey: wm.weekKey || "",
            focusOneThing: (document.getElementById("wm-one").value || "").trim(),
            reviewWin: (document.getElementById("wm-win").value || "").trim(),
            reviewBlocker: (document.getElementById("wm-blk").value || "").trim()
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openWeekDayNoteModal(dayKey) {
    var wm = lastState.horizonWeekModel || {};
    var existing = "";
    (wm.days || []).forEach(function (d) { if (d.dayKey === dayKey) existing = d.planNote || ""; });
    var html = [];
    html.push('<h2 class="sheet-title">设定 ' + esc(dayKey) + " 单句微排期</h2>");
    html.push('<input id="wd-note" class="field-input" value="' + esc(existing) + '" placeholder="只写1句：今天最要紧做完哪一块" maxlength="50" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="wd-submit">保存到周计划</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("wd-submit");
      if (btn) {
        btn.addEventListener("click", function () {
          callNative("updateWeekPlan", JSON.stringify({
            weekKey: wm.weekKey || "",
            dayKey: dayKey,
            dayNote: (document.getElementById("wd-note").value || "").trim()
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openDayJournalModal() {
    var dm = lastState.horizonDayModel || {};
    var selectedScore = dm.energyScore || 3;
    var html = [];
    html.push('<h2 class="sheet-title">当日复盘日记 (' + esc(dm.dayKey || "") + ")</h2>");
    html.push('<label class="field-label">今日核心聚焦</label>');
    html.push('<input id="dj-focus" class="field-input" value="' + esc(dm.focusLine || "") + '" maxlength="50" />');
    html.push('<label class="field-label">精力状态 (1-5)</label>');
    html.push('<div class="mood-pills" id="dj-mood-row">');
    [1, 2, 3, 4, 5].forEach(function (sc) {
      html.push('<button type="button" class="mood-pill ' + (sc === selectedScore ? "active" : "") + '" data-score="' + sc + '">' + sc + "分</button>");
    });
    html.push("</div>");
    html.push('<label class="field-label">一句话复盘得失</label>');
    html.push('<textarea id="dj-sum" class="field-textarea" rows="3" maxlength="140">' + esc(dm.summaryLine || "") + "</textarea>");
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="dj-submit">保存今日日记</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var row = document.getElementById("dj-mood-row");
      if (row) {
        row.querySelectorAll(".mood-pill").forEach(function (mp) {
          mp.addEventListener("click", function () {
            selectedScore = parseInt(mp.getAttribute("data-score"), 10) || 3;
            row.querySelectorAll(".mood-pill").forEach(function (x) {
              x.classList.toggle("active", x === mp);
            });
          });
        });
      }
      var btn = document.getElementById("dj-submit");
      if (btn) {
        btn.addEventListener("click", function () {
          callNative("saveDayJournal", JSON.stringify({
            dayKey: dm.dayKey || "",
            focusLine: (document.getElementById("dj-focus").value || "").trim(),
            energyScore: selectedScore,
            summaryLine: (document.getElementById("dj-sum").value || "").trim()
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openDeepSeekConfigModal() {
    var ds = lastState.deepSeek || {};
    var vis = ds.visionEnabled !== false;
    var html = [];
    html.push('<h2 class="sheet-title">配置 DeepSeek 官方参谋引擎</h2>');
    html.push('<p class="sheet-sub">宪法红线锁定：API 仅做降阶/编译/多模态审查，永无删黑名单与批放风权</p>');
    html.push('<label class="field-label">API Base URL</label>');
    html.push('<input id="ds-url" class="field-input" value="' + esc(ds.baseUrl || "https://api.deepseek.com/v1") + '" />');
    html.push('<label class="field-label">DeepSeek API Key（sk-... 留空不改动现有Key）</label>');
    html.push('<input id="ds-key" type="password" class="field-input" placeholder="' + (ds.configured ? "已保存密钥（如需更换请粘贴新 sk-...）" : "粘贴你的 sk-... Key") + '" />');
    html.push('<label class="field-label">前台主力模型</label>');
    html.push('<input id="ds-model" class="field-input" value="' + esc(ds.model || "deepseek-chat") + '" />');
    html.push('<div style="margin-top:10px;"><label style="font-size:12.5px;font-weight:700;display:flex;align-items:center;gap:6px;"><input id="ds-vision" type="checkbox" ' + (vis ? "checked" : "") + ' /> 开启 15m 截图图像理解 (image_url，失败自动退纯文本)</label></div>');
    html.push('<div style="margin-top:14px;"><button type="button" class="btn btn-obsidian btn-full" id="ds-save-btn">保存并重置熔断</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("ds-save-btn");
      if (btn) {
        btn.addEventListener("click", function () {
          callNative("saveDeepSeekConfig", JSON.stringify({
            baseUrl: (document.getElementById("ds-url").value || "").trim(),
            apiKey: (document.getElementById("ds-key").value || "").trim(),
            model: (document.getElementById("ds-model").value || "").trim(),
            visionEnabled: !!(document.getElementById("ds-vision").checked)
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
      case "openDeepSeekConfigModal":
        openDeepSeekConfigModal();
        return;
      case "testDeepSeekNow":
        callNative("testDeepSeekNow");
        return;
      case "compileHarvestDs":
        isCompilingDs = true;
        render();
        callNative("compileHarvestWithDeepSeek", (lastState.harvest && lastState.harvest.preview) || "");
        return;
      case "applyCompiledHarvest":
        callNative("applyCompiledHarvest");
        return;
      case "dismissCompiledHarvest":
        callNative("dismissCompiledHarvest");
        return;
      case "runDsWeekPlan":
        callNative("runDeepSeekHorizonDigest", "week_autofill");
        return;
      case "runDsDayDigest":
        callNative("runDeepSeekHorizonDigest", "day_digest");
        return;
      case "openSanctuaryNow":
        callNative("openSanctuaryNow");
        return;
      case "setSanctuaryMode":
        callNative("setSanctuaryMode", val);
        return;
      case "setHorizonLevel":
        horizonView = val || "week";
        render();
        return;
      case "shiftMonth":
        callNative("selectHorizonScope", JSON.stringify({ shiftMonth: parseInt(val, 10) || 0 }));
        return;
      case "shiftWeek":
        callNative("selectHorizonScope", JSON.stringify({ shiftWeek: parseInt(val, 10) || 0 }));
        return;
      case "shiftDay":
        callNative("selectHorizonScope", JSON.stringify({ shiftDay: parseInt(val, 10) || 0 }));
        return;
      case "drillMonth":
        callNative("selectHorizonScope", JSON.stringify({ monthKey: val }));
        horizonView = "month";
        activeSubpage = "horizon";
        render();
        return;
      case "drillWeek":
        callNative("selectHorizonScope", JSON.stringify({ weekKey: val }));
        horizonView = "week";
        activeSubpage = "horizon";
        render();
        return;
      case "drillDay":
        callNative("selectHorizonScope", JSON.stringify({ dayKey: val }));
        horizonView = "day";
        activeSubpage = "horizon";
        render();
        return;
      case "openAddQuarterGoal":
        openAddQuarterGoalModal();
        return;
      case "toggleQuarterGoal":
        callNative("updateQuarterGoal", JSON.stringify({ op: "toggle", id: id }));
        return;
      case "openWeekMetaModal":
        openWeekMetaModal();
        return;
      case "editWeekDayNote":
        openWeekDayNoteModal(val);
        return;
      case "openDayJournalModal":
        openDayJournalModal();
        return;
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
      } else if (activeSubpage === "horizon_year") {
        root.innerHTML = renderHorizonSubpage(lastState, "year");
      } else if (activeSubpage === "horizon_month") {
        root.innerHTML = renderHorizonSubpage(lastState, "month");
      } else if (activeSubpage === "horizon_week") {
        root.innerHTML = renderHorizonSubpage(lastState, "week");
      } else if (activeSubpage === "horizon_day") {
        root.innerHTML = renderHorizonSubpage(lastState, "day");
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
        isCompilingDs = false;
        var activeEl = document.activeElement;
        var isTyping = activeEl && (activeEl.tagName === "INPUT" || activeEl.tagName === "TEXTAREA" || activeEl.tagName === "SELECT");
        var rawDigest = typeof incoming === "string" ? incoming : JSON.stringify(parsed);
        lastState = parsed;
        if (isTyping || isSheetOpen()) {
          pendingRenderAfterInput = true;
          return;
        }
        if (rawDigest === lastRenderedDigest) {
          return;
        }
        lastRenderedDigest = rawDigest;
        render();
      }
    } catch (err) {
      // ignore malformed payload
    }
  };

  document.addEventListener("focusout", function () {
    if (pendingRenderAfterInput && !isSheetOpen()) {
      setTimeout(function () {
        var el = document.activeElement;
        var stillTyping = el && (el.tagName === "INPUT" || el.tagName === "TEXTAREA" || el.tagName === "SELECT");
        if (!stillTyping && !isSheetOpen() && pendingRenderAfterInput) {
          pendingRenderAfterInput = false;
          lastRenderedDigest = "";
          render();
        }
      }, 120);
    }
  });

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
