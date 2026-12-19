(function () {
  var currentTab = "now";
  var activeSubpage = ""; // "" | "lego" | "horizon" | "horizon_year" | "horizon_month" | "horizon_week" | "horizon_day" | "departments" | "dispatcher" | "history"
  var homeMode = "exec"; // "exec" | "graph" | "plan"
  var modeJustSwitched = false;
  var horizonView = "week";
  var historyRange = "today";
  var historyCat = "all";
  var brickCatFilter = "all";
  var portalDurationMin = 15;
  var portalEnergySelected = 3;
  var portalQuizSolved = false;
  var portalDrawerOpen = false;
  var briefingPlaying = false;
  var portalWarmupChoice = -1;
  var portalWarmupResult = null;
  var cachedFetchedModels = [];
  var modelFilterText = "";
  var pendingRenderAfterInput = false;
  var lastRenderedDigest = "";
  var isCompilingDs = false;
  var frictionConfirmTimer = 0;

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
    liveGraceSec: 8,
    enforceOverWeChat: true,
    enforceOverStudy: true,
    fastTestEnabled: false,
    desktopReclaimEnabled: true,
    progressiveFrictionEnabled: true,
    frictionBaseTapCount: 4,
    sanctuaryLauncherEnabled: false,
    capsuleEnabled: false,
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
    blacklistApps: [],
    pendingTierCooldownSec: 0,
    pendingTierSummary: "",
    studyMin: 0,
    aiMin: 0,
    greyMin: 0,
    entMin: 0,
    obsidianStatus: "未绑定目录",
    activePassInfo: "",
    activeChallenge: null,
    liveTextQuota: { earnedMin: 3, usedMin: 0, remainingMin: 3, blocked: false },
    kinetics: {
      liveKeepaliveRemSec: 90,
      liveKeepaliveWarn: false,
      liveOfflineSec: 0,
      liveGraceSec: 8,
      quotaFluidPct: 0,
      latchTimeWallOk: true,
      latchFreshPicOk: false,
      latchDeepSeekReady: false,
      ribbonStudyPct: 0,
      ribbonAiPct: 0,
      ribbonGreyPct: 0,
      ribbonEntPct: 0,
    },
    hourly24h: [],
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
      matrixCells: [],
    },
    harvest: {
      hasContent: false,
      hasOrder: false,
      charCount: 0,
      preview: "",
      orderSummary: "",
      capturedAtText: "",
    },
    sanctuaryPortal: {
      card: {
        kind: "wheel_ignite",
        badge: "转动时之轮",
        colorHex: "#2F5AF6",
        title: "拨动时之轮 · 先转 10 分钟",
        subtitle: "不写长文，选定槽位直接起步。",
        primaryActionLabel: "转动开跑 10m",
        suggestedMinutes: 15,
        quizChoices: [],
        quizCorrectIndex: 0,
        quizExplain: "",
      },
      moduleKinds: [],
      weekOneThing: "",
      todayPlanNote: "",
      breakpoint10s: "",
      energyScore: 3,
      summaryLine: "",
      tomorrowFirst10s: "",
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
      recent28dSlots: [],
    },
    realTasks72h: [],
    pureFragments: [],
    foldedHistoryToday: [],
    foldedHistory7d: [],
  };

  function bridge() {
    return window.YumaoBridge || null;
  }

  function callNative(method) {
    var b = bridge();
    if (!b || typeof b[method] !== "function") return null;
    if (arguments.length <= 1 || arguments[1] === undefined) return b[method]();
    if (arguments.length === 2) return b[method](String(arguments[1]));
    if (arguments.length === 3) return b[method](arguments[1], arguments[2]);
    if (arguments.length === 4) return b[method](arguments[1], arguments[2], arguments[3]);
    return b[method](arguments[1], arguments[2], arguments[3], arguments[4]);
  }

  function esc(str) {
    return String(str == null ? "" : str)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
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
    if (frictionConfirmTimer) {
      clearInterval(frictionConfirmTimer);
      frictionConfirmTimer = 0;
    }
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
    function activateDockTab(next) {
      activeSubpage = "";
      syncDockVisibility();
      if (currentTab === next) {
        render();
        return;
      }
      currentTab = next;
      if (navigator.vibrate) { try { navigator.vibrate(6); } catch (e) {} }
      tabs.forEach(function (t) {
        t.classList.toggle("active", t.getAttribute("data-tab") === currentTab);
      });
      render();
      if (typeof window.scrollTo === "function") window.scrollTo(0, 0);
    }
    tabs.forEach(function (btn) {
      btn.addEventListener("click", function () {
        activateDockTab(btn.getAttribute("data-tab") || "now");
      });
    });

    // Cungen Liquid Glass press-and-slide tab switching gesture
    var dockPill = document.querySelector(".dock-pill");
    if (dockPill) {
      var dockDragging = false;
      var slideTo = function (evt) {
        var rect = dockPill.getBoundingClientRect();
        if (!rect || rect.width <= 0) return;
        var rel = Math.max(0, Math.min(0.999, (evt.clientX - rect.left) / rect.width));
        var idx = Math.floor(rel * tabs.length);
        var target = tabs[idx] ? (tabs[idx].getAttribute("data-tab") || "now") : "";
        if (target && target !== currentTab) activateDockTab(target);
      };
      dockPill.addEventListener("pointerdown", function (evt) {
        dockDragging = true;
        slideTo(evt);
      });
      dockPill.addEventListener("pointermove", function (evt) {
        if (!dockDragging) return;
        slideTo(evt);
      });
      var stopDock = function () { dockDragging = false; };
      dockPill.addEventListener("pointerup", stopDock);
      dockPill.addEventListener("pointercancel", stopDock);
    }

    var orb = document.getElementById("cmd-orb");
    if (orb) {
      orb.addEventListener("click", function () {
        openSubpage("dispatcher");
      });
    }

    var closeBtn = document.getElementById("sheet-close-btn");
    if (closeBtn) {
      closeBtn.addEventListener("click", function () { closeSheet(); });
    }

    var bd = document.getElementById("sheet-backdrop");
    if (bd) {
      bd.addEventListener("click", function (e) {
        if (e.target && e.target.id === "sheet-backdrop") closeSheet();
      });
    }
  }

  function renderHeroRingBadge(s) {
    var k = s.kinetics || {};
    var r = 16;
    var c = 2 * Math.PI * r;
    var labelNum;
    var ratio;
    var color;
    var warnPulse = false;

    if (s.liveOnline) {
      var rem = k.liveKeepaliveRemSec != null ? k.liveKeepaliveRemSec : 90;
      labelNum = rem + "s";
      ratio = Math.max(0.04, Math.min(1, rem / 90));
      warnPulse = rem <= 15 || !!k.liveKeepaliveWarn;
      color = warnPulse ? "#D98218" : "#0D8A6A";
    } else if (s.strictLiveGuard) {
      var grace = k.liveGraceSec || s.liveGraceSec || 8;
      var off = k.liveOfflineSec || 0;
      var left = Math.max(0, grace - off);
      labelNum = left + "s";
      ratio = Math.max(0.08, Math.min(1, left / Math.max(1, grace)));
      color = "#D65A38";
    } else {
      var clamped = Math.max(0, Math.min(100, Number(s.heroScore) || 0));
      labelNum = clamped;
      ratio = clamped / 100;
      color = clamped >= 70 ? "#18794E" : clamped >= 40 ? "#2457D6" : "#D65A38";
    }
    var offset = c * (1 - ratio);
    return (
      '<div id="hero-live-ring" class="score-ring ' + (warnPulse ? "pulse-warn-ring" : "") + '">' +
      '<svg viewBox="0 0 40 40">' +
      '<circle cx="20" cy="20" r="' + r + '" fill="none" stroke="#E8EDF5" stroke-width="3.5"></circle>' +
      '<circle id="hero-ring-arc" cx="20" cy="20" r="' + r + '" fill="none" stroke="' + color + '" stroke-width="3.5" stroke-linecap="round" stroke-dasharray="' + c.toFixed(1) + '" stroke-dashoffset="' + offset.toFixed(1) + '"></circle>' +
      "</svg>" +
      '<div id="hero-ring-num" class="score-num">' + esc(labelNum) + "</div>" +
      "</div>"
    );
  }

  function renderSubpageBar(title, pillText) {
    return (
      '<header class="subpage-bar">' +
      '<button type="button" class="btn btn-porcelain btn-sm" data-act="backFromSubpage">&lt; 返回</button>' +
      '<div class="subpage-title">' + esc(title) + "</div>" +
      '<span class="pill pill-sapphire">' + esc(pillText || "V18") + "</span>" +
      "</header>"
    );
  }

  function renderChronoCaliperHtml(s) {
    var k = s.kinetics || {};
    if (s.liveOnline) {
      var rem = k.liveKeepaliveRemSec != null ? k.liveKeepaliveRemSec : 90;
      var pct = Math.max(4, Math.min(100, Math.round((rem / 90) * 100)));
      var warnCls = (k.liveKeepaliveWarn || rem <= 15) ? "warn" : "";
      var txt = rem <= 15 ? ("静音倒数 " + rem + "s · 即将触发心跳") : ("90s 静音保活刻度 · 剩 " + rem + "s");
      return '<div class="chrono-caliper"><div class="row-between"><span id="chrono-text" style="font-size:10.5px;font-weight:700;color:' + (warnCls ? "#D98218" : "#0D8A6A") + ';">' + esc(txt) + '</span><span id="chrono-sec" style="font-size:10.5px;font-weight:700;color:#5A6478;">' + rem + 's/90s</span></div><div class="chrono-track"><div id="chrono-fill" class="chrono-fill ' + warnCls + '" style="width:' + pct + '%"></div></div></div>';
    }
    var grace = k.liveGraceSec || s.liveGraceSec || 8;
    var off = k.liveOfflineSec || 0;
    var remPull = Math.max(0, grace - off);
    var pullPct = Math.max(8, Math.min(100, Math.round((remPull / Math.max(1, grace)) * 100)));
    return '<div class="chrono-caliper"><div class="row-between"><span id="chrono-text" style="font-size:10.5px;font-weight:700;color:#D65A38;">离线 8s 警戒收紧环 · 宽限余 ' + remPull + 's</span><span id="chrono-sec" style="font-size:10.5px;font-weight:700;color:#5A6478;">' + (s.strictLiveGuard ? "门禁武装" : "自由") + '</span></div><div class="chrono-track"><div id="chrono-fill" class="chrono-fill pullback" style="width:' + pullPct + '%"></div></div></div>';
  }

  function renderTriLatchHtml(s) {
    var k = s.kinetics || {};
    var items = [
      { ok: !!k.latchTimeWallOk, txt: k.latchTimeWallOk ? "已开 9m墙" : "待等 9m墙" },
      { ok: !!k.latchFreshPicOk, txt: k.latchFreshPicOk ? "已备 20m图" : "待近 20m图" },
      { ok: !!k.latchDeepSeekReady, txt: k.latchDeepSeekReady ? "通电 DS审" : "离线 规则" },
    ];
    return '<div class="tri-latch">' + items.map(function (it) {
      return '<div class="latch-unit ' + (it.ok ? "cleared" : "") + '">' + esc(it.txt) + "</div>";
    }).join("") + "</div>";
  }

  function renderFluidTankHtml(s, vDone, vTarget) {
    var k = s.kinetics || {};
    var pb = s.pcBridge || {};
    var pct = k.quotaFluidPct != null ? k.quotaFluidPct : Math.min(100, Math.round(((vDone || 0) * 100) / Math.max(1, vTarget || 16)));
    var tq = s.liveTextQuota || {};
    var walletTag = pb.unifiedBankSynced ? " · 双端同库" : "";
    return '<div class="fluid-tank"><div class="fluid-fill" style="width:' + pct + '%"><div class="fluid-wave"></div></div><div class="fluid-label"><span>蓄能 ' + pct + '% · 文' + (tq.remainingMin || 0) + 'm' + walletTag + '</span><span>余' + (s.breakBankMin || 0) + 'm</span></div></div>';
  }

  function renderRealHourly24hHtml(s) {
    var hrs = Array.isArray(s.hourly24h) && s.hourly24h.length === 24 ? s.hourly24h : [];
    var k = s.kinetics || {};
    var pS = k.ribbonStudyPct || 0;
    var pA = k.ribbonAiPct || 0;
    var pG = k.ribbonGreyPct || 0;
    var pE = k.ribbonEntPct || 0;
    var nowHr = new Date().getHours();
    var maxH = 1;
    hrs.forEach(function (x) { if ((x.total || 0) > maxH) maxH = x.total; });

    var colsHtml = '<div class="ribbon-24h-cols">';
    for (var h = 0; h < 24; h++) {
      var item = hrs[h] || { study: 0, ai: 0, grey: 0, ent: 0, other: 0, total: 0 };
      var tot = item.total || 0;
      var curCls = h === nowHr ? " now-hr" : "";
      if (tot <= 0) {
        colsHtml += '<div class="hour-col' + curCls + '" title="' + h + 'h: 0m"></div>';
      } else {
        var hSt = Math.round(((item.study || 0) / Math.max(1, maxH)) * 100);
        var hAi = Math.round(((item.ai || 0) / Math.max(1, maxH)) * 100);
        var hGr = Math.round(((item.grey || 0) / Math.max(1, maxH)) * 100);
        var hEn = Math.round(((item.ent || 0) / Math.max(1, maxH)) * 100);
        var hOt = Math.round(((item.other || 0) / Math.max(1, maxH)) * 100);
        colsHtml += '<div class="hour-col' + curCls + '" title="' + h + 'h: ' + tot + 'm">';
        if (hOt > 0) colsHtml += '<div class="hour-seg-other" style="height:' + Math.max(6, hOt) + '%"></div>';
        if (hEn > 0) colsHtml += '<div class="hour-seg-ent" style="height:' + Math.max(10, hEn) + '%"></div>';
        if (hGr > 0) colsHtml += '<div class="hour-seg-grey" style="height:' + Math.max(8, hGr) + '%"></div>';
        if (hAi > 0) colsHtml += '<div class="hour-seg-ai" style="height:' + Math.max(10, hAi) + '%"></div>';
        if (hSt > 0) colsHtml += '<div class="hour-seg-study" style="height:' + Math.max(12, hSt) + '%"></div>';
        colsHtml += "</div>";
      }
    }
    colsHtml += "</div>";
    var axis = '<div class="hour-axis-labels"><span>00:00</span><span>06:00</span><span>12:00</span><span>18:00</span><span>24:00</span></div>';
    var hasProp = (pS + pA + pG + pE) > 0;
    var propBar = hasProp
      ? '<div class="ribbon-24h"><div class="ribbon-seg-study" style="width:' + pS + '%"></div><div class="ribbon-seg-ai" style="width:' + pA + '%"></div><div class="ribbon-seg-grey" style="width:' + pG + '%"></div><div class="ribbon-seg-ent" style="width:' + pE + '%"></div></div>'
      : '<div class="ribbon-24h"><div class="ribbon-seg-study" style="width:0%"></div></div>';
    return '<section class="porcelain-card" style="padding:12px 14px;cursor:pointer;" data-act="drillToday24h"><div class="row-between"><span class="tile-title" style="font-size:13px;">今日 24h 真实像素时间色带</span><span class="pill pill-sapphire" style="font-size:10px;">点开看今日明细 ›</span></div><p class="hero-sub" style="margin-top:3px;">学 ' + (s.studyMin || 0) + 'm · AI ' + (s.aiMin || 0) + 'm · 灰 ' + (s.greyMin || 0) + 'm · 娱 ' + (s.entMin || 0) + 'm</p>' + colsHtml + axis + propBar + '<div class="ribbon-legend"><span>蓝=专注 ' + pS + '%</span><span>绿=伴航 ' + pA + '%</span><span>金=灰区 ' + pG + '%</span><span>红=红区 ' + pE + '%</span></div></section>';
  }

  function renderNowTab(s) {
    var html = [];
    if (isCompilingDs) {
      html.push('<div class="compiler-pulse"><div class="compiler-pulse-bar"></div></div>');
    }

    var psV263 = s.personalStateV263 || {};
    var psState = psV263.state8 || {};
    var psRec = psV263.recommendation || {};
    var openSlices = (s.todaySlices || []).filter(function (sl) { return sl.status === "open"; });
    var nextSliceTitle = openSlices.length > 0 ? openSlices[0].title : "";
    var vg = s.vaultGate || {};
    var vDone = vg.verifiedSlotsToday || 0;
    var vTarget = vg.dailyTargetSlots || s.dailyTargetSlots || 16;
    var evo = s.evolutionSnapshot || {};
    var ncNow = s.nightCurfew || {};
    var pb = s.pcBridge || {};
    var eb = s.eveningBreak || {};
    var hwModel = s.horizonWeekModel || {};
    var recAct = psRec.primaryActionCode === "nightWindDown" ? "openLockTomorrowModal" : (psRec.primaryActionCode || "openQuizSprintVerify");

    // 1. Unified Hero Mode Card (replaces static < 3/3 > carousel + duplicate scheduler banner)
    var statusPillClass = s.liveOnline ? "pill-sage" : "pill-vermilion";
    var statusText = s.liveOnline
      ? "Gemini Live 伴航在线"
      : s.strictLiveGuard
        ? "Live 离线 · " + s.liveGraceSec + "s 门禁待命"
        : "Live 伴航待机";
    var waveActive = s.liveOnline ? "live" : "";
    var bigTimer = s.focusRemainingSec > 0 ? fmtSec(s.focusRemainingSec) : (s.liveTimerText || fmtSec((s.liveTotalMin || 0) * 60));
    var timerCaption = s.focusRemainingSec > 0
      ? "切片倒计时「" + esc(s.activeSliceTitle || s.anchor12) + "」"
      : nextSliceTitle
        ? "下一积木：" + esc(nextSliceTitle)
        : "累计伴航 " + (s.liveTotalMin || 0) + "m · 点底栏「圣殿」起手";

    html.push('<section class="porcelain-card v263-scheduler-card">');
    html.push('<div class="row-between">');
    html.push('<span class="pill ' + statusPillClass + '"><span class="dot"></span>' + esc(statusText) + "</span>");
    html.push('<div class="row-center"><span class="pill pill-neutral">' + esc((psRec.matchedMoveCode || "M1") + " " + (psRec.matchedMoveLabel || "精简") + " × " + (psRec.matchedSkillCode || "S4")) + "</span>" + renderHeroRingBadge(s) + "</div>");
    html.push("</div>");

    html.push('<div class="v264-mode-seg">');
    html.push('<button type="button" class="v264-mode-arrow" aria-label="上一页" data-act="cycleHomeMode" data-val="-1">◀</button>');
    [["exec", "专注执行"], ["graph", "六思考流"], ["plan", "规划追踪"]].forEach(function (pair) {
      html.push('<button type="button" class="v264-mode-tab ' + (homeMode === pair[0] ? "active" : "") + '" data-act="setHomeMode" data-val="' + pair[0] + '">' + pair[1] + "</button>");
    });
    html.push('<button type="button" class="v264-mode-arrow" aria-label="下一页" data-act="cycleHomeMode" data-val="1">▶</button>');
    html.push("</div>");

    var panelCls = modeJustSwitched ? "v264-mode-panel v264-mode-panel-anim" : "v264-mode-panel";
    modeJustSwitched = false;

    if (homeMode === "exec") {
      html.push('<div class="' + panelCls + '">');
      html.push('<h1 class="hero-title" data-act="editAnchor">' + esc(psRec.headline || s.anchor12) + "</h1>");
      html.push('<p class="hero-sub">停点：' + esc(psState.breakpoint10s || s.anchor12) + ' · <a href="#" data-act="editTrackBreakpointModal" style="color:#254EDB;font-weight:700;text-decoration:none;">改停点</a></p>');
      if (psRec.verifyExpectation) {
        html.push('<p class="hero-sub" style="margin-top:2px;color:#166534;font-weight:600;">验收口径：' + esc(psRec.verifyExpectation) + "</p>");
      }
      html.push('<div class="well-box">');
      html.push('<div class="wave-bars ' + waveActive + '"><span></span><span></span><span></span><span></span><span></span></div>');
      html.push('<div class="well-text">');
      html.push('<div class="well-title">' + esc(s.liveOnline ? "硬件雷达在线 · 防杀保活" : "当前靶子 · " + s.anchor12) + "</div>");
      html.push('<div class="well-sub">' + esc(s.liveYieldReason || (psState.activeTrack + " · 精力 " + (psState.energyScore || 3) + "/5")) + "</div>");
      html.push("</div>");
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="toggleStrictLive">' + (s.strictLiveGuard ? "铁律开" : "铁律关") + "</button>");
      html.push("</div>");
      html.push('<div class="ticket-perforation"><span class="ticket-notch-l"></span><span class="ticket-notch-r"></span></div>');
      html.push('<div class="timer-row">');
      html.push("<div>");
      html.push('<div id="hero-big-timer" class="big-timer">' + esc(bigTimer) + "</div>");
      html.push('<div class="timer-caption">' + timerCaption + "</div>");
      html.push("</div>");
      html.push('<div class="btn-row">');
      html.push('<button type="button" class="btn btn-obsidian" data-act="openThinkingGraph" data-val="M1">🚀 精简核销</button>');
      html.push('<button type="button" class="btn btn-porcelain" data-act="openQuizSprintVerify">⚡ 6题快通</button>');
      html.push("</div>");
      html.push("</div>");
      html.push(renderChronoCaliperHtml(s));
      html.push("</div>");
    } else if (homeMode === "graph") {
      var tgCnt = s.thinkingGraphCounts || {};
      var graphNodes = [
        ["M1", "精简", "10m 信息汇报", "pill-sapphire"],
        ["M2", "预判", "变量押注推演", "pill-sapphire"],
        ["M3", "联想", "关联旧经验", "pill-amber"],
        ["M4", "提问", "找缺失反例", "pill-obsidian"],
        ["M5", "建网", "挂入知识星图", "pill-sage"],
        ["M6", "回想", "闭卷抽背复现", "pill-vermilion"]
      ];
      html.push('<div class="' + panelCls + '">');
      html.push('<p class="hero-sub" style="margin:2px 0 8px;">点任意节点直接起跳联动：先做 <strong>M1 10m 精简汇报</strong>，再动态接力 M2–M6 推演。</p>');
      html.push('<div class="v265-graph-grid">');
      graphNodes.forEach(function (n) {
        var c = tgCnt[n[0]] || 0;
        html.push('<button type="button" class="v265-node-tile" data-act="openThinkingGraph" data-val="' + n[0] + '">');
        html.push('<div class="row-between"><span class="pill ' + n[3] + '">' + n[0] + ' · ' + n[1] + '</span><small style="font-weight:800;color:#166534;">今日 ' + c + ' 次</small></div>');
        html.push('<div class="tile-sub" style="margin-top:4px;text-align:left;">' + n[2] + "</div>");
        html.push("</button>");
      });
      html.push("</div>");
      html.push('<div class="chip-group" style="margin-top:10px;">');
      html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="openThinkingGraph" data-val="M1">🚀 开始一轮 M1→M? 联动 ›</button>');
      html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="openQuizSprintVerify">⚡ 6 题回想快通</button>');
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="toggleHeadsetCoach">' + (s.headsetCoachEnabled ? "🎧 耳机陪练已开" : "🎧 开耳机陪练") + "</button>");
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="testHeadsetCoachNow">🔊 试听追问</button>');
      html.push("</div>");
      html.push("</div>");
    } else {
      html.push('<div class="' + panelCls + '">');
      html.push('<div class="v263-state-grid" style="margin-top:2px;">');
      [
        ["长期主线", psState.activeTrack || "考编 / 求职"],
        ["阶段目标", psState.stageGoal || hwModel.focusOneThing || "稳步推进"],
        ["本周焦点", hwModel.focusOneThing || "设定本周唯一头等大事"],
        ["10s 停点", psState.breakpoint10s || s.anchor12]
      ].forEach(function (row) {
        html.push('<div class="v263-state-item"><small>' + esc(row[0]) + "</small><span>" + esc(row[1]) + "</span></div>");
      });
      html.push("</div>");
      if (openSlices.length > 0) {
        html.push('<div class="list-col" style="margin-top:8px;">');
        openSlices.slice(0, 3).forEach(function (sl) {
          html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + esc(sl.title) + '</div><div class="list-item-sub">' + sl.durationMin + 'm 切片</div></div><button type="button" class="btn btn-obsidian btn-sm" data-act="startSliceId" data-id="' + esc(sl.id) + '">开跑</button></div>');
        });
        html.push("</div>");
      } else {
        html.push('<p class="hero-sub" style="margin-top:8px;">今日待跑切片为空，可在下方「信息收集部」或「积木排班」直接加 1 块 10m 动作。</p>');
      }
      html.push('<div class="chip-group" style="margin-top:10px;">');
      html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="goHorizon">四层规划全景</button>');
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="goLego">积木排班 (' + openSlices.length + ")</button>");
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="editTrackBreakpointModal">改停点</button>');
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="openLockTomorrowModal">锁明早首步</button>');
      html.push("</div>");
      html.push("</div>");
    }
    html.push("</section>");

    // 2. Stacked Decks for Now Tab (Hero & urgent alerts remain pinned above)
    var nowAllOpen = nowDeckOpen.inbox && nowDeckOpen.sync && nowDeckOpen.tools && nowDeckOpen.timeline;
    html.push('<div class="ym-deck-toolbar"><span class="hero-sub">此刻堆叠舱 · 点任一层展开（节省首屏空间）</span><button type="button" class="btn btn-porcelain btn-sm" data-act="toggleAllNowDecks">' + (nowAllOpen ? "折叠堆叠" : "展开全部") + "</button></div>");
    html.push('<div class="ym-stack-deck">');

    // Deck: Inbox Quick Capture
    html.push('<div class="ym-deck-card' + (nowDeckOpen.inbox ? " expanded" : "") + '">');
    html.push('<button type="button" class="ym-deck-head" data-act="toggleNowDeck" data-val="inbox" aria-expanded="' + (nowDeckOpen.inbox ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">NOW 01 · 快捕</span><span class="ym-deck-title">信息收集部 · 10 秒快捕</span></div><div class="ym-deck-right"><span class="pill pill-neutral">念头不丢失</span><span class="ym-deck-chev">›</span></div></button>');
    html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');
    var prevInboxEl = document.getElementById("homeInboxInput");
    var prevInboxDraft = prevInboxEl ? String(prevInboxEl.value || "") : "";
    html.push('<section class="porcelain-card v264-inbox-card" style="padding:12px 14px;">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:13.5px;">信息收集部 · 10 秒快捕</span><span class="pill pill-neutral">念头不丢失</span></div>');
    html.push('<div class="v264-inbox-row">');
    html.push('<input id="homeInboxInput" class="field-input" style="margin:0;flex:1;" value="' + esc(prevInboxDraft) + '" placeholder="记下 1 句灵感、错因或待办..." />');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="homeInboxVoice">🎤 语音</button>');
    html.push("</div>");
    html.push('<div class="chip-group" style="margin-top:8px;">');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="homeInboxCapture" data-val="slice">+ 今日切片</button>');
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="homeInboxCapture" data-val="thought">+ 稍后思考</button>');
    html.push('<button type="button" class="btn btn-sage btn-sm" data-act="homeInboxCapture" data-val="obsidian">存 Obsidian 待审</button>');
    html.push("</div>");
    html.push("</section>");
    html.push("</div></div></div>");

    // 3. Conditional Compilation / Harvest / Overdue Alerts (shown ONLY when active)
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

    var tomorrowSet = !!((s.deepSeek && s.deepSeek.lastTomorrow10s) || (s.sanctuaryPortal && s.sanctuaryPortal.tomorrowFirst10s));
    if (s.pendingVerifyRequired) {
      html.push('<section class="porcelain-card" style="padding:11px 14px;background:#FFF3F2;border-color:rgba(200,62,55,0.4);">');
      html.push('<div class="row-between"><span class="tile-title" style="font-size:13.5px;color:#C83E37;">上一块切片到点待硬核销</span><button type="button" class="btn btn-vermilion btn-sm" data-act="openVerify">立即交图验收</button></div>');
      html.push("</section>");
    }
    if ((s.bjHour || 0) >= 21 && !tomorrowSet) {
      html.push('<section class="porcelain-card" style="padding:11px 14px;background:#F4F1FE;border-color:#DDD6FE;">');
      html.push('<div class="row-between"><span class="tile-title" style="font-size:13.5px;color:#4C1D95;">睡前锁明早第 1 步（破明日浑噩）</span><button type="button" class="btn btn-obsidian btn-sm" data-act="openLockTomorrowModal">10秒锁定</button></div>');
      html.push("</section>");
    }

    // 4. Unified Dual-End & Vault Status Deck + Tools + 24h Timeline Decks
    var lqPeek = s.liveTextQuota || {};
    html.push('<div class="ym-deck-card' + (nowDeckOpen.sync ? " expanded" : "") + '">');
    html.push('<button type="button" class="ym-deck-head" data-act="toggleNowDeck" data-val="sync" aria-expanded="' + (nowDeckOpen.sync ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">NOW 02 · 双端与金库</span><span class="ym-deck-title">双端协同 · 金库 · Live 配额</span></div><div class="ym-deck-right"><span class="pill ' + (evo.floorKept ? "pill-sage" : "pill-amber") + ' ym-tabular">余额 ' + (s.breakBankMin || 0) + 'm · Live 余 ' + (lqPeek.remainingMin != null ? lqPeek.remainingMin : 3) + 'm</span><span class="ym-deck-chev">›</span></div></button>');
    html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');
    html.push('<section class="porcelain-card" style="padding:12px 14px;">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:13.5px;">双端协同 · ' + (pb.deepTutorOnline ? "DeepTutor在线" : "PC按需直连") + '</span><span class="pill ' + (evo.floorKept ? "pill-sage" : "pill-amber") + '">' + (evo.floorKept ? "地板已亮 · 连" + (evo.streakDays || 0) + "天" : "地板待亮") + "</span></div>");
    var lq = s.liveTextQuota || {};
    var lqLive = lq.liveMin != null ? lq.liveMin : (s.liveTotalMin || 0);
    var lqRem = lq.remainingMin != null ? lq.remainingMin : 3;
    var lqEarned = lq.earnedMin != null ? lq.earnedMin : 3;
    var lqUsed = lq.usedMin != null ? lq.usedMin : 0;
    var lqRatio = lq.ratio || 5;
    html.push('<div class="v264-stat-strip">');
    html.push('<div class="v264-stat-cell" data-act="openBreakWithdrawSheet" style="cursor:pointer;"><small>放风金库</small><strong>' + (s.breakBankMin || 0) + "m · 兑券</strong></div>");
    html.push('<div class="v264-stat-cell" data-act="openGeminiLiveHome" style="cursor:pointer;"><small>Live→文字(' + lqRatio + ':1)</small><strong style="color:' + (lq.blocked ? "#C83E37" : "#166534") + ';">余 ' + lqRem + 'm (' + lqUsed + '/' + lqEarned + 'm)</strong></div>');
    html.push('<div class="v264-stat-cell"><small>PC 正事 / 千题</small><strong>' + (pb.pcWorkMin || 0) + "m · " + (pb.pcQuizTotal || 0) + "题</strong></div>");
    html.push("</div>");
    if (ncNow.stage && String(ncNow.stage).toLowerCase() !== "daytime") {
      html.push('<p class="hero-sub" style="color:#B45309;font-weight:700;margin-top:6px;">' + esc(ncNow.stageLabel || "夜间收敛中") + " · 收网 " + esc(ncNow.windDownTime || "22:30") + " / 护眠锁 " + esc(ncNow.hardLockTime || "23:30") + "</p>");
    }
    if (pb.syncedRestDayActive) {
      html.push('<p class="hero-sub" style="color:#254EDB;font-weight:700;margin-top:4px;">休整日模式生效中 · 仅观察用时不硬锁</p>');
    }
    html.push('<div class="chip-group" style="margin-top:10px;">');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="syncPcHubNow">同步电脑</button>');
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="openAiCoachStudio">AI 参谋</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="openPcBridgeModal">配中枢(4灯)</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="toggleHeadsetBriefing">' + (briefingPlaying ? "静音停止" : "耳机复盘") + "</button>");
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="openBrainOsTriggersSheet">@BrainOS</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="openSanctuaryNow">时之轮 · 主动防遗忘</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="openQuizStudio">题库工坊</button>');
    html.push("</div>");
    if (eb.canClaim) {
      html.push('<div style="margin-top:8px;"><button type="button" class="btn btn-sage btn-sm btn-full" data-act="claimEveningGuiltFreeBreak">🎉 领取今晚 ' + (eb.grantMinutes || 45) + "m 整块无罪放风（全解冻+停打断）</button></div>");
    }
    html.push("</section>");
    html.push("</div></div></div>");

    if (!s.simpleFlowMode) {
      var kin = s.kinetics || {};
      var latchCount = (kin.latchTimeWallOk ? 1 : 0) + (kin.latchFreshPicOk ? 1 : 0) + (kin.latchDeepSeekReady ? 1 : 0);
      html.push('<div class="ym-deck-card' + (nowDeckOpen.tools ? " expanded" : "") + '">');
      html.push('<button type="button" class="ym-deck-head" data-act="toggleNowDeck" data-val="tools" aria-expanded="' + (nowDeckOpen.tools ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">NOW 03 · 验收与浮层</span><span class="ym-deck-title">10m 三槽硬验收 & 4 原生浮层</span></div><div class="ym-deck-right"><span class="pill pill-amber ym-tabular">' + latchCount + '/3 槽</span><span class="ym-deck-chev">›</span></div></button>');
      html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');
      html.push('<section class="bento">');
      html.push('<article class="tile-card" data-act="openVerify"><div class="row-between"><span class="tile-title">10m 三槽硬验收</span><span class="pill pill-amber">物理锁扣</span></div><div><div class="tile-metric">' + latchCount + '<small>/3 槽就绪</small></div><div class="tile-sub">9m时间墙 · 20m图戳 · 语义审</div></div>' + renderTriLatchHtml(s) + "</article>");
      html.push('<article class="tile-card"><div class="row-between"><span class="tile-title">4 原生浮层直控</span><span class="pill pill-neutral">Native</span></div><div class="micro-grid"><button type="button" class="micro-chip" data-act="toggleCapsuleNow">随行胶囊</button><button type="button" class="micro-chip warn" data-act="drillCatchBackRing">8s抓回环</button><button type="button" class="micro-chip" data-act="drillFrictionGate">刚需连击</button><button type="button" class="micro-chip" style="color:#2F5AF6;" data-act="openSanctuaryNow">全屏圣殿</button></div></article>');
      html.push("</section>");
      html.push("</div></div></div>");
    }

    html.push('<div class="ym-deck-card' + (nowDeckOpen.timeline ? " expanded" : "") + '">');
    html.push('<button type="button" class="ym-deck-head" data-act="toggleNowDeck" data-val="timeline" aria-expanded="' + (nowDeckOpen.timeline ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">NOW 04 · 真实像素色带</span><span class="ym-deck-title">今日 24h 真实像素时间色带</span></div><div class="ym-deck-right"><span class="pill pill-sapphire ym-tabular">学 ' + (s.studyMin || 0) + 'm · 娱 ' + (s.entMin || 0) + 'm</span><span class="ym-deck-chev">›</span></div></button>');
    html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');
    html.push(renderRealHourly24hHtml(s));
    html.push("</div></div></div>");
    html.push("</div>");
    return html.join("");
  }

  // ==================== V22.2 Nav Tab 2: Zero-Jitter Grouped Porcelain Portal Hub ====================
  function renderPortalTab(s) {
    var html = [];
    var portal = s.sanctuaryPortal || {};
    var card = portal.card || {};
    var kinds = portal.moduleKinds || [
      { code: "wheel_ignite", label: "转动时之轮", group: "ignite" },
      { code: "cognitive_warmup", label: "思维热身推演", group: "mind" },
      { code: "lego_queue_edit", label: "积木排班直编", group: "plan" },
      { code: "horizon_edit", label: "周日规划直编", group: "plan" },
      { code: "verify_result_check", label: "验收结果与三锁", group: "audit" },
      { code: "four_bucket_result", label: "四栏实测结果", group: "audit" },
      { code: "day_journal_result", label: "复盘与精力打分", group: "audit" },
      { code: "gemini_harvest_exec", label: "外脑收割直执", group: "plan" },
      { code: "gemini_plan_cobuild", label: "强制共建计划", group: "plan" },
      { code: "spaced_recall_audit", label: "2h回马枪复核", group: "mind" },
      { code: "one_thought_harvest", label: "碎碎念与72h", group: "mind" },
      { code: "one_quiz_spark", label: "一题破冰", group: "mind" },
      { code: "gemini_live_bridge", label: "Live 伴航点火", group: "ignite" },
      { code: "low_resistance_reset", label: "10s 止损断点", group: "ignite" },
    ];

    // Header Card: Compact Focus Anchor + Headset Briefing + Duration Picker
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="pill pill-sapphire">圣殿中枢 · 主台稳态版</span><div class="btn-row"><button type="button" class="btn btn-porcelain btn-sm" data-act="toggleHeadsetBriefing">' + (briefingPlaying ? "静音停止" : "耳机复盘") + '</button><button type="button" class="btn btn-porcelain btn-sm" data-act="openSanctuaryNow">全屏圣殿</button></div></div>');
    html.push('<h1 class="hero-title" style="font-size:18px;margin-top:8px;">' + esc(s.anchor12) + "</h1>");
    html.push('<div class="chip-group" style="margin-top:10px;">');
    [10, 15, 20, 25].forEach(function (m) {
      var cls = portalDurationMin === m ? "btn-obsidian" : "btn-porcelain";
      html.push('<button type="button" class="btn btn-sm ' + cls + '" data-act="setPortalDuration" data-val="' + m + '">' + m + "m</button>");
    });
    html.push('<button type="button" class="btn btn-sapphire btn-sm" style="margin-left:auto;" data-act="shufflePortalCard">换一张</button>');
    html.push("</div>");
    html.push("</section>");

    // Spotlight Interactive Editable / Result Card (No auto-bouncing animation, Grouped 4-Tile Tool Drawer)
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="pill pill-obsidian">' + esc(card.badge || "随机任务") + '</span><div class="btn-row"><span style="font-size:11.5px;color:#5A6478;align-self:center;">今日 ' + (s.verificationsDone || 0) + "/" + (s.dailyTargetSlots || 16) + ' 槽</span><button type="button" class="btn btn-porcelain btn-sm" data-act="togglePortalDrawer">' + (portalDrawerOpen ? "收起工具 ▴" : "全部工具 ▾") + "</button></div></div>");

    if (portalDrawerOpen) {
      var groups = [
        { key: "ignite", label: "起手点火 · 回到桌面前" },
        { key: "mind", label: "思维热身 · 错题与念头" },
        { key: "plan", label: "规划排班 · 积木与外脑" },
        { key: "audit", label: "验收审计 · 账本与复盘" },
      ];
      html.push('<div class="tool-drawer-panel">');
      groups.forEach(function (g) {
        var items = kinds.filter(function (k) { return (k.group || "ignite") === g.key; });
        if (!items.length) return;
        html.push('<div><div class="tool-group-title">' + esc(g.label) + '</div><div class="tool-tile-grid">');
        items.forEach(function (mk) {
          html.push('<button type="button" class="tool-tile-btn' + (card.kind === mk.code ? " active" : "") + '" data-act="selectPortalCard" data-val="' + esc(mk.code) + '">' + esc(mk.label) + "</button>");
        });
        html.push("</div></div>");
      });
      html.push("</div>");
    }

    html.push('<div class="hero-title" style="font-size:17px;margin-top:8px;">' + esc(card.title || "") + "</div>");
    var cKind = card.kind || "wheel_ignite";
    if (cKind === "one_quiz_spark" || cKind === "cognitive_warmup") {
      html.push('<div class="quiz-stem-box" style="margin-top:8px;">' + esc(card.subtitle || "") + "</div>");
    } else {
      html.push('<p class="hero-sub" style="margin-bottom:10px;">' + esc(card.subtitle || "") + "</p>");
    }
    if (cKind === "lego_queue_edit") {
      var openSlices = (s.todaySlices || []).filter(function (sl) { return sl.status === "open"; });
      html.push('<div class="list-col">');
      if (openSlices.length === 0) {
        html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">今日待跑队列为空</div><div class="list-item-sub">从下方预制积木点一块立刻拼入</div></div></div>');
      } else {
        openSlices.slice(0, 4).forEach(function (sl) {
          html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + esc(sl.title) + '</div><div class="list-item-sub">' + sl.durationMin + 'm</div></div><div class="btn-row"><button type="button" class="btn btn-obsidian btn-sm" data-act="startSliceId" data-id="' + esc(sl.id) + '">开跑</button><button type="button" class="btn btn-amber btn-sm" data-act="downscaleSliceId" data-id="' + esc(sl.id) + '">降10m</button></div></div>');
        });
      }
      html.push("</div>");
      html.push('<div class="chip-group" style="margin-top:10px;">');
      (s.bricks || []).slice(0, 4).forEach(function (b) {
        html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="addBrick" data-id="' + esc(b.id) + '">+ ' + esc(b.title) + "</button>");
      });
      html.push("</div>");
    } else if (cKind === "horizon_edit") {
      html.push('<label class="field-label">本周唯一头等大事 (One Thing)</label>');
      html.push('<input id="pt-week-one" class="field-input" value="' + esc(portal.weekOneThing || "") + '" maxlength="50" placeholder="写一句本周最要紧的事" />');
      html.push('<label class="field-label">今日单句微排期</label>');
      html.push('<input id="pt-day-note" class="field-input" value="' + esc(portal.todayPlanNote || "") + '" maxlength="50" placeholder="如：资料分析 P14 做完前 5 题" />');
      html.push('<label class="field-label">10 秒物理断点</label>');
      html.push('<input id="pt-bp-10s" class="field-input" value="' + esc(portal.breakpoint10s || "") + '" maxlength="60" placeholder="精确到页码/集数" />');
      html.push('<div style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-full" data-act="savePortalHorizon">保存并钉住此刻焦点</button></div>');
    } else if (cKind === "verify_result_check") {
      html.push(renderTriLatchHtml(s));
      html.push('<div style="margin-top:10px;">' + renderFluidTankHtml(s, (s.vaultGate || {}).verifiedSlotsToday || 0, s.dailyTargetSlots || 16) + "</div>");
      html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" data-act="openVerify">打开 10m 三槽硬验收台</button></div>');
    } else if (cKind === "four_bucket_result") {
      html.push('<div class="metric-4">');
      html.push('<div class="metric-cell"><strong>' + s.studyMin + 'm</strong><span>学习正事</span></div>');
      html.push('<div class="metric-cell"><strong>' + s.aiMin + 'm</strong><span>Gemini共脑</span></div>');
      html.push('<div class="metric-cell"><strong>' + s.greyMin + 'm</strong><span>灰区漏电</span></div>');
      html.push('<div class="metric-cell"><strong>' + s.entMin + 'm</strong><span>娱乐红区</span></div>');
      html.push("</div>");
      html.push('<div class="chip-group" style="margin-top:12px;"><button type="button" class="btn btn-sapphire btn-sm" data-act="fireRouter" data-val="behavior_audit">发行为审计单给 Gemini</button><button type="button" class="btn btn-porcelain btn-sm" data-act="openBreakWithdrawSheet">查看金库</button></div>');
    } else if (cKind === "day_journal_result") {
      portalEnergySelected = portal.energyScore || portalEnergySelected || 3;
      html.push('<div class="mood-pills" id="pt-energy-row">');
      [1, 2, 3, 4, 5].forEach(function (sc) {
        html.push('<button type="button" class="mood-pill ' + (sc === portalEnergySelected ? "active" : "") + '" data-act="pickPortalEnergy" data-val="' + sc + '">' + sc + "分</button>");
      });
      html.push("</div>");
      html.push('<label class="field-label">一句话复盘今日得失</label>');
      html.push('<input id="pt-jr-sum" class="field-input" value="' + esc(portal.summaryLine || "") + '" maxlength="100" placeholder="今天推进了哪块、哪里容易打断" />');
      html.push('<label class="field-label">明早 10 秒第 1 步</label>');
      html.push('<input id="pt-jr-tom" class="field-input" value="' + esc(portal.tomorrowFirst10s || "") + '" maxlength="60" placeholder="坐桌前第 10 秒翻开哪页" />');
      html.push('<div style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-full" data-act="savePortalJournal">保存今日精力分与明早锚点</button></div>');
    } else if (cKind === "one_thought_harvest") {
      html.push('<div class="chip-group"><button type="button" class="btn btn-obsidian btn-sm" data-act="openAddFragment">+ 记 1 条碎碎念 (+1m)</button><button type="button" class="btn btn-porcelain btn-sm" data-act="openAddRealTaskModal">+ 记 72h 硬死线</button></div>');
      if ((s.realTasks72h || []).length > 0) {
        html.push('<div class="list-col" style="margin-top:10px;">');
        s.realTasks72h.slice(0, 3).forEach(function (rt) {
          html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">[' + esc(rt.dueLabel) + "] " + esc(rt.title) + '</div><div class="list-item-sub">' + esc(rt.firstStep) + '</div></div><button type="button" class="btn btn-sage btn-sm" data-act="completeRealTask" data-id="' + esc(rt.id) + '">销账</button></div>');
        });
        html.push("</div>");
      }
    } else if (cKind === "one_quiz_spark" && Array.isArray(card.quizChoices) && card.quizChoices.length > 0) {
      var letters = ["A", "B", "C", "D", "E", "F"];
      html.push('<div class="list-col">');
      card.quizChoices.forEach(function (ch, idx) {
        var letter = letters[idx] || String(idx + 1);
        html.push('<button type="button" class="btn btn-porcelain quiz-option-btn" data-act="answerPortalQuiz" data-val="' + idx + '"><span class="quiz-opt-badge">' + letter + '</span><span style="flex:1;">' + esc(ch) + "</span></button>");
      });
      html.push("</div>");
      html.push('<div id="pt-quiz-fb" class="quiz-stem-box" style="margin-top:8px;max-height:140px;font-size:12.5px;">点选上方完整选项后显示详细解析</div>');
    } else if (cKind === "cognitive_warmup") {
      var wChoices = Array.isArray(card.quizChoices) ? card.quizChoices : [];
      var wLetters = ["A", "B", "C", "D"];
      html.push('<div class="list-col">');
      wChoices.forEach(function (ch, idx) {
        var btnCls = "btn-porcelain";
        if (portalWarmupResult && portalWarmupResult.accepted) {
          if (idx === card.quizCorrectIndex) btnCls = "btn-sage";
          else if (idx === portalWarmupChoice) btnCls = "btn-vermilion";
        } else if (idx === portalWarmupChoice) {
          btnCls = "btn-sapphire";
        }
        html.push('<button type="button" class="btn ' + btnCls + ' quiz-option-btn" data-act="pickPortalWarmupChoice" data-val="' + idx + '"><span class="quiz-opt-badge">' + (wLetters[idx] || (idx + 1)) + '</span><span style="flex:1;">' + esc(ch) + "</span></button>");
      });
      html.push("</div>");
      html.push('<input id="pt-warmup-reason" class="field-input" style="margin-top:8px;" maxlength="120" placeholder="' + esc(card.quizPrompt || "写出1句因果依据（支持豆包语音，≥6字）") + '" />');
      if (portalWarmupResult && portalWarmupResult.accepted) {
        html.push('<div class="warmup-breakdown"><strong>' + esc(portalWarmupResult.feedbackHeadline || "") + "</strong><br/>" + esc(portalWarmupResult.breakdownText || "") + "</div>");
        if (portalWarmupResult.geminiFollowUpBrief) {
          html.push('<div style="margin-top:8px;"><button type="button" class="btn btn-sapphire btn-full" data-act="sendPortalWarmupGemini">发给 @BrainOS Gemini 乒乓追问 1 轮</button></div>');
        }
      }
      html.push('<div style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-full" data-act="submitPortalWarmup">提交推演看第一性拆解</button></div>');
    } else if (cKind === "gemini_plan_cobuild") {
      html.push('<div class="list-col">');
      (s.geminiSkills || []).forEach(function (sk) {
        html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">[' + esc(sk.badge || "") + "] " + esc(sk.title || "") + '</div><div class="list-item-sub">' + esc(sk.summary || "") + '</div></div><button type="button" class="btn btn-sapphire btn-sm" data-act="sendGeminiSkill" data-val="' + esc(sk.code) + '">注入Gemini</button></div>');
      });
      html.push("</div>");
      html.push('<div style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-full" data-act="quickBootstrap3Slices">1 秒先生成今日 3 块 10m 破冰计划并开跑</button></div>');
    } else if (cKind === "gemini_harvest_exec") {
      html.push('<div class="harvest-preview">' + esc((s.compiledHarvest && s.compiledHarvest.summary) || (s.harvest && s.harvest.preview) || "暂无待处理外脑内容") + "</div>");
      html.push('<div class="chip-group" style="margin-top:10px;">');
      if (s.compiledHarvest) html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="applyCompiledHarvest">采纳 DS 草案</button>');
      if (s.harvest && s.harvest.hasOrder) html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="applyHarvestOrder">采纳指令</button>');
      html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="openSmartImport">3秒编辑导入</button>');
      html.push("</div>");
    } else {
      html.push('<div class="chip-group"><button type="button" class="btn btn-obsidian" style="flex:1;" data-act="startPortalDuration">' + esc(card.primaryActionLabel || ("立刻开跑 " + portalDurationMin + "m")) + '</button><button type="button" class="btn btn-sapphire" data-act="launchLive">拉起 Live</button></div>');
    }
    html.push("</section>");

    // Quick Bottom Docked Link to Detailed Tools
    html.push('<section class="porcelain-card" style="padding:12px 14px;"><div class="micro-grid">');
    html.push('<button type="button" class="micro-chip" data-act="goLego">进积木排班全页</button>');
    html.push('<button type="button" class="micro-chip" data-act="goHorizon">进四层收敛全页</button>');
    html.push('<button type="button" class="micro-chip" data-act="goDepartments">进四大部门舱</button>');
    html.push('<button type="button" class="micro-chip" data-act="goDispatcher">进超级调度台</button>');
    html.push("</div></section>");
    return html.join("");
  }

  function renderArchiveTab(s) {
    var html = [];
    var archAllOpen = archiveDeckOpen.ledger && archiveDeckOpen.fragments && archiveDeckOpen.tracks && archiveDeckOpen.obsidian;
    var frags = s.pureFragments || [];
    var vt = s.verificationTracks || {};
    var vToday = s.verifiedToday || (vt.exec || 0);
    var vTarget = s.targetSlots || 8;
    var stubPct = Math.max(0, Math.min(100, Math.round(((s.studyMin || 0) / 120) * 100)));
    html.push('<section class="ym-stub-card" style="padding:13px 16px;margin-bottom:10px;">');
    html.push('<div class="row-between"><span class="ym-stub-serial">STUB · TODAY · 每日存根尺</span><span class="ym-stub-stamp ' + (vToday > 0 ? "sage" : "terracotta") + '">' + (vToday > 0 ? "已出票" : "待开票") + '</span></div>');
    html.push('<div class="ym-stub-tear"></div>');
    html.push('<div class="row-between" style="align-items:baseline;"><strong style="font-size:17px;" class="ym-tabular">实干 ' + (s.studyMin || 0) + 'm · 硬验 ' + vToday + '/' + vTarget + '</strong><span class="hero-sub ym-tabular">余额 ' + (s.bankMin || 0) + 'm</span></div>');
    html.push('<div class="ym-ruler-wrap" style="margin:8px 0 6px;"><div class="ym-ruler-ticks"></div><div class="ym-crimson-needle" style="left:' + Math.max(2, Math.min(97, stubPct)) + '%;"></div></div>');
    html.push('<div class="chip-group"><button type="button" class="btn btn-sapphire btn-sm" data-act="openAiCoachStudio">AI 参谋分诊</button><button type="button" class="btn btn-porcelain btn-sm" data-act="goDepartments">四大部门</button></div>');
    html.push('</section>');
    html.push('<div class="ym-deck-toolbar"><span class="hero-sub">档案堆叠舱 · 默认仅展今日总账</span><button type="button" class="btn btn-porcelain btn-sm" data-act="toggleAllArchiveDecks">' + (archAllOpen ? "折叠堆叠" : "展开全部") + "</button></div>");
    html.push('<div class="ym-stack-deck">');

    // Deck 1: 4-Bucket Summary + True 24h Hourly Pixels + 1-Tap Cleanup
    html.push('<div class="ym-deck-card' + (archiveDeckOpen.ledger ? " expanded" : "") + '">');
    html.push('<button type="button" class="ym-deck-head" data-act="toggleArchiveDeck" data-val="ledger" aria-expanded="' + (archiveDeckOpen.ledger ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">ARCHIVE 01 · 四栏总账</span><span class="ym-deck-title">今日净产出与四栏总账</span></div><div class="ym-deck-right"><span class="pill pill-sage ym-tabular">学 ' + (s.studyMin || 0) + 'm · 娱 ' + (s.entMin || 0) + 'm</span><span class="ym-deck-chev">›</span></div></button>');
    html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">今日净产出与四栏总账</span><span class="pill pill-sage">4:00 日界线</span></div>');
    html.push('<div class="metric-4" style="margin-top:14px;">');
    html.push('<div class="metric-cell"><strong>' + s.studyMin + 'm</strong><span>学习正事</span></div>');
    html.push('<div class="metric-cell"><strong>' + s.aiMin + 'm</strong><span>Gemini共脑</span></div>');
    html.push('<div class="metric-cell"><strong>' + s.greyMin + 'm</strong><span>灰区漏电</span></div>');
    html.push('<div class="metric-cell"><strong>' + s.entMin + 'm</strong><span>娱乐红区</span></div>');
    html.push("</div>");
    var hrs = Array.isArray(s.hourly24h) && s.hourly24h.length === 24 ? s.hourly24h : [];
    var maxH = 1;
    hrs.forEach(function (x) { if ((x.total || 0) > maxH) maxH = x.total; });
    html.push('<div class="ribbon-24h-cols" aria-hidden="true">');
    for (var h = 0; h < 24; h++) {
      var item = hrs[h] || { study: 0, grey: 0, other: 0, total: 0 };
      if ((item.total || 0) <= 0) {
        html.push('<div class="hour-col"></div>');
      } else {
        var hSt = Math.round(((item.study || 0) / Math.max(1, maxH)) * 100);
        var hGr = Math.round(((item.grey || 0) / Math.max(1, maxH)) * 100);
        var hOt = Math.round(((item.other || 0) / Math.max(1, maxH)) * 100);
        html.push('<div class="hour-col">' +
          (hOt > 0 ? '<div class="hour-seg-other" style="height:' + Math.max(10, hOt) + '%"></div>' : "") +
          (hGr > 0 ? '<div class="hour-seg-grey" style="height:' + Math.max(10, hGr) + '%"></div>' : "") +
          (hSt > 0 ? '<div class="hour-seg-study" style="height:' + Math.max(12, hSt) + '%"></div>' : "") +
          "</div>");
      }
    }
    html.push("</div>");
    html.push('<div class="hour-axis-labels"><span>00:00</span><span>06:00</span><span>12:00</span><span>18:00</span><span>24:00</span></div>');
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="goHistory">查看二级分类折叠历史账</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="runCleanupNow">清淤旧账</button>');
    html.push("</div>");
    html.push("</section>");
    html.push("</div></div></div>");

    // Deck 2: Pure User Fragments Only
    html.push('<div class="ym-deck-card' + (archiveDeckOpen.fragments ? " expanded" : "") + '">');
    html.push('<button type="button" class="ym-deck-head" data-act="toggleArchiveDeck" data-val="fragments" aria-expanded="' + (archiveDeckOpen.fragments ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">ARCHIVE 02 · 碎碎念</span><span class="ym-deck-title">纯净碎碎念仓</span></div><div class="ym-deck-right"><span class="pill pill-neutral ym-tabular">' + frags.length + ' 条</span><span class="ym-deck-chev">›</span></div></button>');
    html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');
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
    html.push("</div></div></div>");

    // Deck 3: 4-Track Verification Ledger
    html.push('<div class="ym-deck-card' + (archiveDeckOpen.tracks ? " expanded" : "") + '">');
    html.push('<button type="button" class="ym-deck-head" data-act="toggleArchiveDeck" data-val="tracks" aria-expanded="' + (archiveDeckOpen.tracks ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">ARCHIVE 03 · 四轨验收</span><span class="ym-deck-title">四轨独立验证账本</span></div><div class="ym-deck-right"><span class="pill pill-sapphire ym-tabular">执 ' + (vt.exec || 0) + ' · 迁 ' + (vt.transfer || 0) + '</span><span class="ym-deck-chev">›</span></div></button>');
    html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">四轨独立验证账本（防刷题伪通过）</span><span class="pill pill-sapphire">今日解耦</span></div>');
    html.push('<div class="v264-stat-strip" style="grid-template-columns:repeat(4,minmax(0,1fr));margin-top:8px;">');
    html.push('<div class="v264-stat-cell"><small>执行过关</small><strong>' + (vt.exec || 0) + '</strong></div>');
    html.push('<div class="v264-stat-cell"><small>辅助理解</small><strong>' + (vt.understand || 0) + '</strong></div>');
    html.push('<div class="v264-stat-cell"><small>独立闭卷</small><strong>' + (vt.independent || 0) + '</strong></div>');
    html.push('<div class="v264-stat-cell"><small>陌生迁移</small><strong>' + (vt.transfer || 0) + '</strong></div>');
    html.push("</div>");
    html.push("</section>");
    html.push("</div></div></div>");

    // Deck 4: Obsidian Double-Write & Deeper Hub
    html.push('<div class="ym-deck-card' + (archiveDeckOpen.obsidian ? " expanded" : "") + '">');
    html.push('<button type="button" class="ym-deck-head" data-act="toggleArchiveDeck" data-val="obsidian" aria-expanded="' + (archiveDeckOpen.obsidian ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">ARCHIVE 04 · 知识库双写</span><span class="ym-deck-title">Obsidian 四档双写同步</span></div><div class="ym-deck-right"><span class="pill pill-neutral">SAF 本地库</span><span class="ym-deck-chev">›</span></div></button>');
    html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');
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
    html.push("</div></div></div>");
    html.push("</div>");
    return html.join("");
  }

  function renderShieldTab(s) {
    var html = [];
    var sMode = s.sanctuaryMode || "trial_soft";
    var deskOn = s.desktopReclaimEnabled !== false;
    var fricOn = s.progressiveFrictionEnabled !== false;
    var baseTaps = s.frictionBaseTapCount || 4;
    var launcherOn = !!s.sanctuaryLauncherEnabled;
    var gov = s.schedulerGovernor || {};
    var lq = s.liveTextQuota || {};
    var anomalies = Array.isArray(s.runtimeAnomalies) ? s.runtimeAnomalies : [];
    var lqRatio = lq.ratio || 5;
    var lqGuardOn = lq.enabled !== false;
    var dkCore = !!shieldDeckOpen.core;
    var dkGates = !!shieldDeckOpen.gates;
    var dkArmor = !!shieldDeckOpen.armor;
    var dkAllOpen = dkCore && dkGates && dkArmor;
    var atHead = s.antiTamper || {};
    var stabHead = s.stability || {};
    var ncHead = s.nightCurfew || {};

    html.push('<div class="ym-deck-toolbar"><span class="hero-sub">防护堆叠舱 · 点任一层展开（节省 60% 滚屏）</span><button type="button" class="btn btn-porcelain btn-sm" data-act="toggleAllShieldDecks">' + (dkAllOpen ? "折叠堆叠" : "展开全部") + "</button></div>");
    html.push('<div class="ym-stack-deck">');

    // Deck 1: Core Dispatcher & Anomaly Radar
    html.push('<div class="ym-deck-card' + (dkCore ? " expanded" : "") + '">');
    html.push('<button type="button" class="ym-deck-head" data-act="toggleShieldDeck" data-val="core" aria-expanded="' + (dkCore ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">DECK 01 · 核心总闸</span><span class="ym-deck-title">全局调度总闸 & 异常雷达</span></div><div class="ym-deck-right"><span class="pill ' + (anomalies.length > 0 ? "pill-amber" : "pill-sage") + '">' + (anomalies.length > 0 ? (anomalies.length + " 异常") : "全绿") + '</span><span class="ym-deck-chev">›</span></div></button>');
    html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');

    // V26.9 Top Card: Global Dispatch Governor + Gemini Live/Text Quota + Runtime Anomaly Radar
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">全局调度总闸 & 异常雷达</span><span class="pill ' + (gov.mutedRemMin > 0 ? "pill-amber" : "pill-sage") + '">' + (gov.mutedRemMin > 0 ? ("静音余 " + gov.mutedRemMin + "m") : ("今日 " + (gov.todayCount || 0) + "/" + (gov.dailyCap || 6) + " 次")) + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:6px;">五大主动调度共享 25m 全局冷却与专注/Live 静默期' + (gov.cooldownRemMin > 0 ? (" · 冷却余 " + gov.cooldownRemMin + "m") : "") + (gov.lastSummary ? (" · 上次：" + esc(gov.lastSummary)) : "") + "。</p>");
    html.push('<div class="list-col" style="margin-top:10px;">');
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">Gemini Live 畅通 · 仅限纯打字配额 (' + lqRatio + ':1)</div><div class="list-item-sub">今日 Live ' + (lq.liveMin || 0) + 'm · 文字已用 ' + (lq.usedMin || 0) + '/' + (lq.earnedMin || 3) + 'm (余 ' + (lq.remainingMin || 0) + 'm)</div></div><div class="btn-row"><button type="button" class="btn btn-sm ' + (lqGuardOn ? "btn-obsidian" : "btn-porcelain") + '" data-act="toggleGeminiTextQuotaGuard">' + (lqGuardOn ? "守卫开" : "守卫关") + '</button><button type="button" class="btn btn-sm ' + (lqRatio === 10 ? "btn-sapphire" : "btn-porcelain") + '" data-act="setGeminiLiveRatio" data-val="10">10:1</button><button type="button" class="btn btn-sm ' + (lqRatio === 5 ? "btn-sapphire" : "btn-porcelain") + '" data-act="setGeminiLiveRatio" data-val="5">5:1</button><button type="button" class="btn btn-sm ' + (lqRatio === 3 ? "btn-sapphire" : "btn-porcelain") + '" data-act="setGeminiLiveRatio" data-val="3">3:1</button></div></div>');
    html.push("</div>");
    if (anomalies.length > 0) {
      html.push('<div class="v269-anomaly-row">');
      anomalies.forEach(function (an) {
        html.push('<div class="v269-anomaly-chip"><span>⚠️ ' + esc(an.label) + '</span><button type="button" class="btn btn-sm btn-porcelain" data-act="' + esc(an.act) + '">' + esc(an.btn || "处理") + "</button></div>");
      });
      html.push("</div>");
    } else {
      html.push('<p class="hero-sub" style="margin-top:8px;color:#166534;font-weight:700;">✓ 实机链路、相册权限、无障碍守卫当前无异常</p>');
    }
    html.push('<div class="chip-group" style="margin-top:10px;">');
    if (gov.mutedRemMin > 0) {
      html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="unmuteSchedulerNow">恢复全局调度</button>');
    } else {
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="muteScheduler2h">静音主动调度 2h</button>');
    }
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="openSelfCheckSheet">全链路自检 v26.9</button>');
    html.push("</div>");
    html.push("</section>");
    html.push("</div></div></div>");

    // Deck 2: Gates, Friction & Night Curfew
    html.push('<div class="ym-deck-card' + (dkGates ? " expanded" : "") + '">');
    html.push('<button type="button" class="ym-deck-head" data-act="toggleShieldDeck" data-val="gates" aria-expanded="' + (dkGates ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">DECK 02 · 弹窗与作息闸门</span><span class="ym-deck-title">桌面收拢 · 阻尼 · 夜间宵禁</span></div><div class="ym-deck-right"><span class="pill pill-sapphire">' + esc(ncHead.stageLabel || "白天自律") + '</span><span class="ym-deck-chev">›</span></div></button>');
    html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');

    // Card 0: V18 Unified Popup Engine + Desktop Reclaim + Progressive Multi-Tap Friction
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">统一弹窗引擎与桌面收拢</span><span class="pill pill-sapphire">' + esc(s.sanctuaryModeLabel || "柔和试做圣殿") + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:6px;">统一单脑裁决 U0-U7：专注期停留桌面满 2.5s 自动收拢回圣殿；二类/未归类应用开启连续多击+停顿阻尼，4次后直接回收。</p>');
    html.push('<div class="chip-group" style="margin-top:10px;">');
    [["off", "传统守卫"], ["trial_soft", "柔和试做圣殿"], ["strict_portal", "严格正向入口"]].forEach(function (pair) {
      var cls = sMode === pair[0] ? "btn-obsidian" : "btn-porcelain";
      html.push('<button type="button" class="btn btn-sm ' + cls + '" data-act="setSanctuaryMode" data-val="' + pair[0] + '">' + pair[1] + "</button>");
    });
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="openSanctuaryNow">进入全屏圣殿</button>');
    html.push("</div>");

    html.push('<div class="list-col" style="margin-top:12px;">');
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">专注期系统桌面自动收拢 (Desktop Reclaim)</div><div class="list-item-sub">切回桌面停留 2.5s 自动拉回时之轮，不再完整保留滑屏诱惑</div></div><button type="button" class="btn btn-sm ' + (deskOn ? "btn-obsidian" : "btn-porcelain") + '" data-act="toggleDesktopReclaim">' + (deskOn ? "开启中" : "已关闭") + "</button></div>");
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">点 App 连续渐进阻尼闸 · 基础 ' + baseTaps + ' 下</div><div class="list-item-sub">15m 内点开 1/2/3/4 次逐级延长呼吸停顿与确认步数，含 2 波回查</div></div><div class="btn-row"><button type="button" class="btn btn-sm ' + (fricOn ? "btn-obsidian" : "btn-porcelain") + '" data-act="toggleProgressiveFriction">' + (fricOn ? "开" : "关") + '</button><button type="button" class="btn btn-sm ' + (baseTaps === 3 ? "btn-sapphire" : "btn-porcelain") + '" data-act="setBaseTaps" data-val="3">3</button><button type="button" class="btn btn-sm ' + (baseTaps === 4 ? "btn-sapphire" : "btn-porcelain") + '" data-act="setBaseTaps" data-val="4">4</button><button type="button" class="btn btn-sm ' + (baseTaps === 6 ? "btn-sapphire" : "btn-porcelain") + '" data-act="setBaseTaps" data-val="6">6</button></div></div>');
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">系统专注桌面模式 (Focus Launcher)</div><div class="list-item-sub">将「时之轮圣殿」暴露为系统主屏幕候选，根治绕过弹窗回原生桌面</div></div><button type="button" class="btn btn-sm ' + (launcherOn ? "btn-obsidian" : "btn-porcelain") + '" data-act="toggleLauncherAlias">' + (launcherOn ? "已激活" : "去开启") + "</button></div>");
    html.push("</div>");

    html.push('<div class="micro-grid" style="margin-top:10px;">');
    html.push('<button type="button" class="micro-chip" data-act="drillFrictionGate">实测渐进连击阻尼</button>');
    html.push('<button type="button" class="micro-chip warn" data-act="drillCatchBackRing">实测 8s 抓回警戒</button>');
    html.push('<button type="button" class="micro-chip warn" data-act="drillIdleGate">实测空转破冰圣殿</button>');
    html.push('<button type="button" class="micro-chip" data-act="openSelfCheckSheet">全链路自检 v26.9</button>');
    html.push("</div>");
    if (s.usageStatsGranted === false || s.activeChallengeTainted) {
      html.push('<div class="chip-group" style="margin-top:10px;">');
      if (s.usageStatsGranted === false) {
        html.push('<button type="button" class="btn btn-vermilion btn-sm" data-act="jumpUsageAccess">未授时长权限 · 去开启</button>');
      }
      if (s.activeChallengeTainted) {
        html.push('<button type="button" class="btn btn-amber btn-sm" data-act="clearTaintedChallenge">挑战码污染' + (s.challengeOffenderPkg ? " (" + esc(s.challengeOffenderPkg) + ")" : "") + " · 重开干净10m</button>");
      }
      html.push("</div>");
    }
    html.push("</section>");

    // Card 0.1: V24 Night Curfew + Anti-Loop Budget
    var nc = s.nightCurfew || {};
    var bs = s.budgetSnapshot || {};
    html.push('<section class="porcelain-card">');
    var ncStageLow = String(nc.stage || "").toLowerCase();
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">夜间双段收敛与防刷题预算</span><span class="pill ' + (ncStageLow === "hard_curfew" ? "pill-vermilion" : (ncStageLow === "wind_down" ? "pill-amber" : "pill-sage")) + '">' + esc(nc.stageLabel || "白天自律") + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:6px;">' + esc(nc.windDownTime || "22:30") + ' 停刷题续命与暂停拦截 · ' + esc(nc.hardLockTime || "23:30") + '~' + esc(nc.wakeTime || "06:30") + ' 硬锁护眠（禁浏览器与未归类应用）。</p>');
    html.push('<div class="well-box" style="margin-top:8px;"><div class="well-text"><div class="well-title">今日暂停额度：' + (bs.trialPauseUsed || 0) + "/" + (bs.trialPauseMax || 2) + ' 次（每次答2题·限10m） · 刚需放行：' + (bs.tier2PassUsed || 0) + "/" + (bs.tier2PassMax || 4) + ' 次</div><div class="well-sub">深夜微信：' + (nc.lockWeChat ? "23:30 后限 5 分钟应急并收网" : "23:30 后放宽通信") + (nc.canModifyNow === false ? " · 21:00 后改规则需先开 15m 维护窗" : "") + "</div></div></div>");
    html.push('<div class="chip-group" style="margin-top:10px;">');
    html.push('<button type="button" class="btn btn-sm ' + (nc.hardLockTime === "22:30" ? "btn-obsidian" : "btn-porcelain") + '" data-act="setNightCurfewHardLockHour" data-val="22:30">22:30 护眠</button>');
    html.push('<button type="button" class="btn btn-sm ' + (!nc.hardLockTime || nc.hardLockTime === "23:30" ? "btn-obsidian" : "btn-porcelain") + '" data-act="setNightCurfewHardLockHour" data-val="23:30">23:30 护眠</button>');
    html.push('<button type="button" class="btn btn-sm ' + (nc.lockWeChat ? "btn-obsidian" : "btn-porcelain") + '" data-act="toggleNightWechatCurfew">深夜收网微信：' + (nc.lockWeChat ? "开" : "关") + "</button>");
    html.push('<button type="button" class="btn btn-sm ' + (s.proactiveRhythmEnabled !== false ? "btn-sapphire" : "btn-porcelain") + '" data-act="toggleProactiveRhythm">主动递题官：' + (s.proactiveRhythmEnabled !== false ? ("开(" + (s.todayProactiveRhythmCount || 0) + "/6)") : "关") + "</button>");
    html.push('<button type="button" class="btn btn-sm btn-porcelain" data-act="drillProactiveRhythm">实测主动递题</button>');
    html.push("</div>");
    html.push("</section>");
    html.push("</div></div></div>");

    // Deck 3: Armor, Anti-Uninstall, Telemetry, Live & Tiers
    html.push('<div class="ym-deck-card' + (dkArmor ? " expanded" : "") + '">');
    html.push('<button type="button" class="ym-deck-head" data-act="toggleShieldDeck" data-val="armor" aria-expanded="' + (dkArmor ? "true" : "false") + '"><div class="ym-deck-title-wrap"><span class="ym-deck-kicker">DECK 03 · 底层装甲与名单</span><span class="ym-deck-title">自启动 · 防卸载 · 伴航 · 四层名单</span></div><div class="ym-deck-right"><span class="pill ' + (atHead.deviceAdminActive ? "pill-sage" : "pill-amber") + '">' + (atHead.deviceAdminActive ? "防删武装" : "待武装") + " · " + (stabHead.readyCount || 0) + "/" + (stabHead.totalCount || 0) + '</span><span class="ym-deck-chev">›</span></div></button>');
    html.push('<div class="ym-deck-body"><div class="ym-deck-inner">');

    // Card 0.2: V22.1 Dual-Device Stability & Auto-Start Shield
    var stab = s.stability || {};
    var stabItems = Array.isArray(stab.items) ? stab.items : [];
    var stabReady = Number(stab.readyCount || 0);
    var stabTotal = Number(stab.totalCount || 6);
    var stabAllOk = stabTotal > 0 && stabReady >= stabTotal;
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">双端稳固与自启动护盾</span><span class="pill ' + (stabAllOk ? "pill-sage" : "pill-amber") + '">' + stabReady + "/" + stabTotal + " · " + esc(stab.statusLabel || "检测中") + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:6px;">防 OriginOS 后台查杀、支持划掉自复活与断网秒重连；建议 6 项全绿 · Job 看门狗：' + (s.persistedJobScheduled ? "已挂载 (15m持久化)" : "待挂载") + "。</p>");
    if (stabItems.length) {
      html.push('<div class="micro-grid" style="margin-top:10px;">');
      stabItems.forEach(function (it) {
        html.push('<div class="well-box" style="padding:8px 10px;"><div class="well-text"><div class="well-title" style="font-size:12.5px;">' + (it.ok ? "✓ " : "! ") + esc(it.label) + '</div><div class="well-sub" style="font-size:11px;">' + (it.ok ? "已稳固" : esc(it.fixHint)) + "</div></div></div>");
      });
      html.push("</div>");
    }
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="requestBatteryOptimizationWhitelist">忽略电池优化</button>');
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="openOemAutostartSettings">iQOO自启动/高耗电</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="openExactAlarmSettings">精确闹钟</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="grantA11ySelfHeal">全权防杀固化</button>');
    html.push("</div>");
    html.push("</section>");

    // Card 0.3: V23 Anti-Uninstall DeviceAdmin + 24-Char Maintenance Window Guard
    var at = s.antiTamper || {};
    var atActive = !!at.deviceAdminActive;
    var atMaintOn = !!at.maintenanceWindowActive;
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">防卸载守护与 24 位维护窗</span><span class="pill ' + (atMaintOn ? "pill-amber" : (atActive ? "pill-sage" : "pill-neutral")) + '">' + (atMaintOn ? ("维护窗剩 " + (at.maintenanceRemainingMin || 0) + "m") : (atActive ? "防卸载已激活" : "未开防卸载")) + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:6px;">主动倒逼防冲动毁系统：开启 DeviceAdmin 后系统设置无法直接卸载，退出严格守卫或撤回保护需手敲 24 位禁粘贴维护码，或等次日 04:00 解锁。</p>');
    if (at.challenge24) {
      html.push('<div class="well-box" style="margin-top:8px;user-select:none;-webkit-user-select:none;"><div class="well-text"><div class="well-title" style="font-family:monospace;letter-spacing:0.06em;">' + esc(at.challenge24) + '</div><div class="well-sub">核验码每轮刷新 · 禁止长按复制</div></div></div>');
    }
    html.push('<input id="maint-24-in" class="field-input" style="margin-top:8px;" type="text" maxlength="32" onpaste="return false;" placeholder="手敲上方 24 位核验码开启 15 分钟维护窗（禁粘贴）" />');
    html.push('<div class="chip-group" style="margin-top:10px;">');
    if (!atActive) {
      html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="enableDeviceAdminProtection">开启防卸载保护</button>');
    }
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="verifyMaintenanceWindow">验证开启 15m 维护窗</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="scheduleNextDayUnlock">' + (at.delayedUnlockScheduled ? "已约明早04:00解锁" : "约次日04:00自动解锁") + "</button>");
    if (atMaintOn && atActive) {
      html.push('<button type="button" class="btn btn-vermilion btn-sm" data-act="deactivateDeviceAdminNow">维护窗内停用防卸载</button>');
    }
    html.push("</div>");
    html.push("</section>");

    // Card 0.5: V18.1 7-Day Private GitHub Telemetry Blackbox
    var tel = s.telemetry || {};
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">7 天黑匣子遥测监控（GitHub 私有仓）</span><span class="pill ' + (tel.tokenConfigured ? "pill-sage" : "pill-amber") + '">' + (tel.tokenConfigured ? "私有仓直传中" : "仅本地采数") + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:6px;">全自动记录崩溃栈、无障碍断流、Shizuku 掉线、阻尼拦截与 11 模块点击分布；每 3h 及晚间静默归档，零手写体会。</p>');
    html.push('<div class="well-box" style="margin-top:10px;"><div class="well-text"><div class="well-title">今日采数 ' + (tel.todayEventsCount || 0) + ' 条 · 异常 ' + (tel.todayCrashesCount || 0) + ' 次</div><div class="well-sub">仓库：' + esc(tel.repo || "aozhenyu666-cmyk/fish-anchor-telemetry") + " · " + esc(tel.lastPushStatus || "本地持续记录中") + "</div></div></div>");
    html.push('<div class="chip-group" style="margin-top:12px;">');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="openTelemetrySheet">' + (tel.tokenConfigured ? ("修改私有仓 Token (" + esc(tel.tokenMask || "已设") + ")") : "配置私有仓 Token") + "</button>");
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="pushTelemetryNow">立刻上报测试</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="copyTodayTelemetryJson">复制今日 JSON</button>');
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

    // Card 2: Live Enforcer
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">伴航铁律与离网抓回</span><span class="pill ' + (s.strictLiveGuard ? "pill-sage" : "pill-neutral") + '">' + (s.strictLiveGuard ? "已启用" : "已停用") + "</span></div>");
    html.push('<div class="list-col" style="margin-top:12px;">');
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">全局强守 Gemini Live</div><div class="list-item-sub">10m内关断 ' + s.strikesIn10m + ' 次（2次扣5m · 3次锁180s）</div></div><button type="button" class="btn btn-sm ' + (s.strictLiveGuard ? "btn-obsidian" : "btn-porcelain") + '" data-act="toggleStrictLive">' + (s.strictLiveGuard ? "开启中" : "已关闭") + "</button></div>");
    html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">离线宽限阈值：' + s.liveGraceSec + ' 秒</div><div class="list-item-sub">穿透微信(' + (s.enforceOverWeChat ? "开" : "关") + ") · 穿透学习(" + (s.enforceOverStudy ? "开" : "关") + ')</div></div><div class="btn-row"><button type="button" class="btn btn-sm ' + (s.liveGraceSec === 5 ? "btn-obsidian" : "btn-porcelain") + '" data-act="setGrace5">5s</button><button type="button" class="btn btn-sm ' + (s.liveGraceSec === 8 ? "btn-obsidian" : "btn-porcelain") + '" data-act="setGrace8">8s</button><button type="button" class="btn btn-sm ' + (s.liveGraceSec === 15 ? "btn-obsidian" : "btn-porcelain") + '" data-act="setGrace15">15s</button></div></div>');
    html.push("</div>");
    html.push('<div class="micro-grid" style="margin-top:12px;">');
    html.push('<button type="button" class="micro-chip" data-act="toggleEnforceWeChat">穿透微信：' + (s.enforceOverWeChat ? "开" : "关") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="toggleEnforceStudy">穿透学习：' + (s.enforceOverStudy ? "开" : "关") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="toggleAcousticBridge">声学桥外放：' + (s.acousticBridgeEnabled !== false ? "开" : "关") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="toggleAcousticIndoorOnly">仅居家Wi-Fi外放：' + (s.acousticIndoorOnly !== false ? "开" : "关") + "</button>");
    html.push('<button type="button" class="micro-chip" data-act="openQuizStudio">题库与错题工坊 (' + (s.quizBankCount || 0) + "题)</button>");
    html.push('<button type="button" class="micro-chip" data-act="openApiMistakeCritique">API 错题深度追问</button>');
    html.push('<button type="button" class="micro-chip warn" data-act="drillAcousticBridge">实测声学喊Live</button>');
    html.push('<button type="button" class="micro-chip warn" data-act="drillLiveGate">演练Live门禁</button>');
    html.push('<button type="button" class="micro-chip" data-act="toggleCapsuleNow">边缘胶囊：' + (s.capsuleEnabled ? "开" : "关") + "</button>");
    html.push("</div>");
    html.push("</section>");

    // Card 3: Private Tiers + Permissions
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">私下四层名单与底层权限</span><button type="button" class="btn btn-obsidian btn-sm" data-act="openSelfCheckSheet">一键自检</button></div>');
    if (s.pendingTierCooldownSec > 0) {
      html.push('<p class="hero-sub" style="color:#D65A38;font-weight:700;margin-top:6px;">冷静期排队中（余 ' + fmtSec(s.pendingTierCooldownSec) + "）：" + esc(s.pendingTierSummary) + "</p>");
    }
    html.push('<div class="list-col" style="margin-top:12px;">');
    html.push('<div class="list-item" data-act="pickExtraSafe"><div class="list-item-main"><div class="list-item-title">第 0 层宪法永久免锁 (' + s.extraSafeCount + ' 款)</div><div class="list-item-sub">含「显示系统应用」开关，可救回任何系统组件</div></div><span class="pill pill-sage">配置</span></div>');
    html.push('<div class="list-item" data-act="pickStudyApps"><div class="list-item-main"><div class="list-item-title">一类学习 / 工作白名单 (' + s.studyCount + ' 款)</div><div class="list-item-sub">粉笔 / 网盘 / Obsidian / 招聘</div></div><span class="pill pill-sapphire">配置</span></div>');
    html.push('<div class="list-item" data-act="pickUtilityApps"><div class="list-item-main"><div class="list-item-title">二类生活刚需限时 (' + s.utilityCount + ' 款)</div><div class="list-item-sub">闲鱼 / 美团 / 淘宝 渐进多击契约</div></div><span class="pill pill-amber">配置</span></div>');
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

    html.push("</div></div></div>");
    html.push("</div>");
    return html.join("");
  }

  // ==================== Subpage 1: Lego Block Scheduler ====================
  function renderLegoSubpage(s) {
    var html = [];
    var vg = s.vaultGate || {};
    var targetSlots = vg.dailyTargetSlots || s.dailyTargetSlots || 16;
    var stepSlots = vg.slotsPerPass || s.slotsPerPass || 3;
    var verified = vg.verifiedSlotsToday || 0;
    var cells = vg.matrixCells || [];

    html.push(renderSubpageBar("积木排班工坊", verified + "/" + targetSlots + " 槽"));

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
        html.push('<div class="row-between"><div class="list-item-title">' + (sl.status === "done" ? "[完成] " : "") + esc(sl.title) + '</div><span class="pill pill-neutral">' + sl.durationMin + "m</span></div>");
        if (sl.status === "open") {
          html.push('<div class="chip-group" style="margin-top:6px;">');
          html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="startSliceId" data-id="' + esc(sl.id) + '">开跑</button>');
          html.push('<button type="button" class="btn btn-sage btn-sm" data-act="completeSliceId" data-id="' + esc(sl.id) + '">完工</button>');
          if (idx > 0) {
            html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="swapSliceUp" data-id="' + esc(sl.id) + '">先做</button>');
          }
          html.push('<button type="button" class="btn btn-amber btn-sm" data-act="downscaleSliceId" data-id="' + esc(sl.id) + '">降10m</button>');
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

  // ==================== Subpage 2: 4-Layer Progressive Convergence ====================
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

  function renderGitHubHeatmap12wHtml(cells) {
    if (!Array.isArray(cells) || cells.length === 0) return "";
    var weeksCount = Math.floor(cells.length / 7);
    var out = ['<div class="gh-grid-12w">'];
    for (var w = 0; w < weeksCount; w++) {
      out.push('<div class="gh-week-col">');
      for (var d = 0; d < 7; d++) {
        var c = cells[w * 7 + d] || {};
        var lvl = c.level || 0;
        out.push('<div class="gh-cell lvl-' + lvl + '" title="' + esc((c.day || "") + ": " + (c.slots || 0) + "槽") + '"></div>');
      }
      out.push("</div>");
    }
    out.push("</div>");
    out.push('<div class="hour-axis-labels"><span>12周前</span><span>8周前</span><span>4周前</span><span>本周</span></div>');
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
    html.push(renderSubpageBar("四层收敛规划 · " + (lvlLabelMap[lvl] || "周度"), "点哪层看哪层 · 屏蔽噪声"));

    html.push('<section class="porcelain-card" style="padding:11px 13px;">');
    html.push('<div class="horizon-breadcrumb">');
    [
      ["year", "年 " + (yearM.year || yrGoal.year || "2026")],
      ["month", "月 " + (monthM.monthKey || "").slice(-2)],
      ["week", "周 " + (weekM.weekKey || "")],
      ["day", "日 " + (dayM.dayKey || "").slice(-5)],
    ].forEach(function (pair, idx) {
      if (idx > 0) html.push('<span style="color:#9BA5B8;font-size:12px;">/</span>');
      var active = lvl === pair[0];
      html.push('<button type="button" class="crumb-pill ' + (active ? "active" : "") + '" data-act="setHorizonLevel" data-val="' + pair[0] + '">' + esc(pair[1]) + "</button>");
    });
    html.push("</div>");
    html.push("</section>");

    if (lvl === "year") {
      var ySlots = yearM.totalVerifiedSlots != null ? yearM.totalVerifiedSlots : (cal.yearDoneSlots || 0);
      var yTarget = yrGoal.annualTargetSlots || cal.annualTargetSlots || 1800;
      var yPct = yTarget > 0 ? Math.min(100, Math.round((ySlots * 100) / yTarget)) : 0;
      html.push('<section class="porcelain-card">');
      html.push('<div class="row-between"><span class="tile-title" style="font-size:16px;">' + esc(yrGoal.title) + '</span><button type="button" class="btn btn-porcelain btn-sm" data-act="editYearVisionModal">改年度目标</button></div>');
      html.push('<p class="hero-sub" style="margin-top:4px;">年度实做：' + ySlots + " / " + yTarget + " 槽（" + yPct + "%）· 活跃 " + (yearM.activeDays || 0) + " 天</p>");
      html.push('<div class="bar-track" style="margin-top:8px;"><div class="bar-fill-cobalt" style="width:' + yPct + '%"></div></div>');
      html.push(renderGitHubHeatmap12wHtml(cal.githubHeatmap12w || []));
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
      html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">Q1-Q4 季度锚点</span><button type="button" class="btn btn-obsidian btn-sm" data-act="openAddQuarterGoal">+ 季度目标</button></div>');
      if (!qGoals.length) {
        html.push('<p class="hero-sub" style="margin-top:8px;">当前零杂音视图：点击右上角添加本季度最核心 1-2 个硬结果。</p>');
      } else {
        html.push('<div class="quarter-grid">');
        qGoals.forEach(function (qg) {
          html.push('<div class="quarter-card" data-act="toggleQuarterGoal" data-id="' + esc(qg.id) + '">');
          html.push('<div class="row-between"><span class="quarter-badge">Q' + qg.quarter + '</span><span style="font-size:11px;font-weight:700;color:' + (qg.done ? "#0D8A6A" : "#6B7487") + ';">' + (qg.done ? "已达" : "推进中") + "</span></div>");
          html.push('<div style="margin-top:5px;font-size:13px;font-weight:700;' + (qg.done ? "text-decoration:line-through;opacity:0.65;" : "") + '">' + esc(qg.title) + "</div>");
          if (qg.metricNote) html.push('<div class="hero-sub" style="margin-top:2px;">' + esc(qg.metricNote) + "</div>");
          html.push("</div>");
        });
        html.push("</div>");
      }
      html.push("</section>");
      return html.join("");
    }

    if (lvl === "month") {
      html.push('<section class="porcelain-card">');
      html.push('<div class="row-between"><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftMonth" data-val="-1">&lt; 上月</button><span class="tile-title" style="font-size:16px;">' + esc(monthM.monthKey || "本月日历") + '</span><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftMonth" data-val="1">下月 &gt;</button></div>');
      html.push('<p class="hero-sub" style="margin-top:6px;text-align:center;">本月实做 ' + (monthM.monthTotalSlots || 0) + " 槽 · 活跃 " + (monthM.monthActiveDays || 0) + " 天（点任意日期直达当天复盘）</p>");
      html.push('<div class="cal-grid-7">');
      ["一", "二", "三", "四", "五", "六", "日"].forEach(function (wd) {
        html.push('<div class="cal-head-cell">' + wd + "</div>");
      });
      (monthM.cells || []).forEach(function (c) {
        var cls = "cal-cell" + (c.inCurrentMonth ? "" : " outside") + (c.isToday ? " today" : "") + (dayM.dayKey === c.dayKey ? " selected" : "");
        html.push('<div class="' + cls + '" data-act="drillDay" data-val="' + esc(c.dayKey) + '">');
        html.push('<span class="cal-num">' + c.dayOfMonth + "</span>");
        html.push('<span class="cal-dot">' + (c.verifiedSlots > 0 ? (c.verifiedSlots + "槽") : (c.hasPlanOrJournal ? "*" : "-")) + "</span>");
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

    if (lvl === "week") {
      html.push('<section class="porcelain-card">');
      html.push('<div class="row-between"><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftWeek" data-val="-1">&lt; 上周</button><span class="tile-title" style="font-size:15.5px;">' + esc(weekM.weekKey || "本周") + " · " + esc(weekM.rangeLabel || "") + '</span><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftWeek" data-val="1">下周 &gt;</button></div>');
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
        html.push('<div style="margin-top:6px;"><button type="button" class="btn btn-porcelain btn-sm" data-act="drillDay" data-val="' + esc(d.dayKey) + '">进当日轴</button></div>');
        html.push("</div>");
      });
      html.push("</div>");
      html.push('<div class="chip-group" style="margin-top:8px;"><button type="button" class="btn btn-obsidian btn-sm" data-act="openWeekMetaModal">设定/周复盘</button><button type="button" class="btn btn-sapphire btn-sm" data-act="runDsWeekPlan">DS 按7天实干铺排本周</button></div>');
      if (weekM.reviewWin || weekM.reviewBlocker) {
        html.push('<p class="hero-sub" style="margin-top:10px;">周赢面：' + esc(weekM.reviewWin || "-") + " ｜ 周堵点：" + esc(weekM.reviewBlocker || "-") + "</p>");
      }
      html.push("</section>");

      html.push('<section class="porcelain-card" style="padding:12px 14px;"><div class="row-between"><span class="tile-title" style="font-size:14.5px;">GitHub 式 12 周战力热力 × NextTodo 依赖链</span><button type="button" class="btn btn-sapphire btn-sm" data-act="openCreateTrackModal">+ 新建轨道</button></div>' + renderGitHubHeatmap12wHtml(cal.githubHeatmap12w || []) + "</section>");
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
            var stTag = m.status === "done" ? "[DONE]" : m.status === "ready" ? "[READY]" : "[WAIT]";
            html.push('<div class="dag-node ' + esc(m.status) + '"><div class="row-between"><span style="font-size:12.5px;font-weight:700;">' + esc(m.title) + '</span><span style="font-size:11px;font-weight:700;">' + m.completedSlots + "/" + m.targetSlots + "槽 " + stTag + '</span></div><div class="chip-group" style="margin-top:6px;"><button type="button" class="btn btn-porcelain btn-sm" data-act="advanceMilestoneSlot" data-id="' + esc(t.id) + '" data-val="' + esc(m.id) + '">+1槽</button><button type="button" class="btn btn-sapphire btn-sm" data-act="pushMilestoneToToday" data-val="' + esc(m.title) + '">推今日积木</button><button type="button" class="btn btn-porcelain btn-sm" data-act="editMilestoneModal" data-id="' + esc(t.id) + '" data-val="' + esc(m.id) + '">改</button><button type="button" class="btn btn-vermilion btn-sm" data-act="deleteMilestoneNode" data-id="' + esc(t.id) + '" data-val="' + esc(m.id) + '">删</button></div></div>');
          });
          html.push("</div>");
        }
        html.push('<div class="chip-group" style="margin-top:10px;">');
        html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="openAddMilestoneModal" data-id="' + esc(t.id) + '">+ 加子里程碑</button>');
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

    // LAYER 4: DAY
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftDay" data-val="-1">&lt; 前一天</button><span class="tile-title" style="font-size:16px;">' + esc(dayM.dayKey || "今日") + '</span><button type="button" class="btn btn-porcelain btn-sm" data-act="shiftDay" data-val="1">后一天 &gt;</button></div>');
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
    var topApps = Array.isArray(s.todayTopApps) ? s.todayTopApps : [];
    if (topApps.length > 0) {
      html.push('<section class="porcelain-card"><div class="row-between"><span class="tile-title" style="font-size:15.5px;">今日主要应用与做了什么</span><span class="pill pill-neutral">UsageStats 实测</span></div><div class="list-col" style="margin-top:10px;">');
      topApps.forEach(function (ap) {
        html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + esc(ap.label) + '</div><div class="list-item-sub">' + esc(ap.bucket || "") + '</div></div><span class="pill pill-neutral">' + (ap.min || 0) + 'm</span></div>');
      });
      html.push("</div></section>");
    }
    var doneSlicesToday = (s.todaySlices || []).filter(function (sl) { return sl.status === "done"; });
    var openSlicesToday = (s.todaySlices || []).filter(function (sl) { return sl.status !== "done"; });
    html.push('<section class="porcelain-card"><div class="row-between"><span class="tile-title" style="font-size:15.5px;">今日切片完成明细</span><button type="button" class="btn btn-porcelain btn-sm" data-act="goLego">管积木</button></div><div class="list-col" style="margin-top:10px;">');
    if (doneSlicesToday.length === 0 && openSlicesToday.length === 0) {
      html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">今日尚未排入任何积木</div><div class="list-item-sub">去圣殿或积木工坊一键拼入 10m 起手动作</div></div></div>');
    } else {
      doneSlicesToday.concat(openSlicesToday).slice(0, 8).forEach(function (sl) {
        html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + (sl.status === "done" ? "[已完成] " : "[待做] ") + esc(sl.title) + '</div></div><span class="pill ' + (sl.status === "done" ? "pill-sage" : "pill-amber") + '">' + (sl.durationMin || 15) + 'm</span></div>');
      });
    }
    html.push("</div></section>");
    html.push(renderRealHourly24hHtml(s));
    return html.join("");
  }

  // ==================== Subpage 3: Four Departments Workspace ====================
  function renderDepartmentsSubpage(s) {
    var html = [];
    html.push(renderSubpageBar("四大部门工作舱", "公司制闭环"));
    var openCount = (s.todaySlices || []).filter(function (sl) { return sl.status === "open"; }).length;
    var activeTracks = (s.horizonTracks || []).filter(function (t) { return t.active; });
    var realTasks = s.realTasks72h || [];
    var frags = s.pureFragments || [];

    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">1. 统筹规划部（每日接力编排）</span><span class="pill ' + (openCount < 2 ? "pill-amber" : "pill-sage") + '">待跑 ' + openCount + " 块</span></div>");
    html.push('<p class="hero-sub" style="margin-top:4px;">监督队列是否残缺（&lt;2块亮灯），用积木和 3 招微调防一天全崩。</p>');
    html.push('<div class="chip-group" style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-sm" data-act="goLego">进积木排班工坊</button><button type="button" class="btn btn-sapphire btn-sm" data-act="fireRouter" data-val="schedule">发统筹排班单 -&gt; Gemini</button></div>');
    html.push("</section>");

    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">2. 谋划长期部（WIP &lt;= 2 轨道）</span><span class="pill pill-sapphire">主攻 ' + activeTracks.length + " 轨</span></div>");
    html.push('<p class="hero-sub" style="margin-top:4px;">管理考试/项目长期总槽、10s断点与近 7 天真实槽速预报。</p>');
    html.push('<div class="chip-group" style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-sm" data-act="goHorizon">进四层收敛规划</button><button type="button" class="btn btn-sapphire btn-sm" data-act="fireRouter" data-val="campaign_hill">发山丘破盲区单 -&gt; Gemini</button></div>');
    html.push("</section>");

    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">3. 信息收集与 72h 排雷部</span><button type="button" class="btn btn-obsidian btn-sm" data-act="openAddRealTaskModal">+ 记72h雷区</button></div>');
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
    html.push('<div class="chip-group" style="margin-top:10px;"><button type="button" class="btn btn-sapphire btn-sm" data-act="fireRouter" data-val="inbox_clear">发信息清淤单 -&gt; Gemini</button><button type="button" class="btn btn-porcelain btn-sm" data-act="openAddFragment">+ 记1条碎碎念</button></div>');
    html.push("</section>");

    var ch = s.activeChallenge;
    html.push('<section class="porcelain-card">');
    html.push('<div class="row-between"><span class="tile-title" style="font-size:15.5px;">4. 行为审计与挑战码部</span><span class="pill ' + (ch && ch.tainted ? "pill-vermilion" : "pill-sage") + '">' + (ch ? esc(ch.code + (ch.tainted ? " 已污染" : " 干净")) : "未签发挑战码") + "</span></div>");
    html.push('<p class="hero-sub" style="margin-top:4px;">对照客观耗时抓出空聊与隐性漏电，一键双写 Obsidian 4 份主档案。</p>');
    html.push('<div class="chip-group" style="margin-top:10px;"><button type="button" class="btn btn-sapphire btn-sm" data-act="fireRouter" data-val="behavior_audit">发行为审计单 -&gt; Gemini</button><button type="button" class="btn btn-sage btn-sm" data-act="syncObsidianNow">同步 Obsidian 4档</button></div>');
    html.push("</section>");

    return html.join("");
  }

  // ==================== Subpage 4: Low-Frequency 4-Group Storage Drawer & @BrainOS Dispatcher ====================
  var BRAINOS_TRIGGERS = [
    ["morning_open", "1. 晨间/换挡点火", "注入双端用时+逾期账本，让 Gemini 直接调 brain_dispatch_phone 下发前2块切片", "ignite", "晨间点火"],
    ["remote_verify_photo", "2. 拍图免回执硬验收", "自动挂近20m书桌图+挑战码，让 Gemini 审完直调 brain_verdict_and_pass 秒过 +4m", "verify", "拍图验收"],
    ["thinking_wargame", "3. 深度谋划与沙盘推演", "先查旧账底数与卡脖子变量，结论调 brain_write_obsidian 写入待审区", "verify", "沙盘推演"],
    ["mistake_drill", "4. 错题/薄弱点炼题灌库", "出3道变式题+15m切片，调 brain_push_drills 秒推手机题库", "verify", "炼题灌库"],
    ["four_dept_inbox", "5. 四部门清淤入 Obsidian", "压碎碎念与72h急办为物理首步并写回四部门流水账", "audit", "四部清淤"],
    ["evening_verdict", "6. 晚间对账与放风裁决", "拉齐双端整天实测，达标直批 45m 双端无罪放风", "audit", "晚间裁决"],
    ["chief_of_staff_replan", "7. 参谋长管帐与灵活重排", "只做梳理拆解与 A/B 拍板回写切片，严禁代思考代做题", "ignite", "参谋重排"],
    ["weekly_flywheel_evolution", "8. 周度资产飞轮复盘迭代", "汇报思维阶梯/独立率/规避热区与 FSRS，由参谋长调整下周轨道", "ignite", "周度飞轮"],
    ["real_world_intel_scout", "9. 现实排雷一手情报侦察", "外包列出必查3硬参数 + 官方渠道 + 3句可照念核实话术", "audit", "现实排雷"],
    ["errand_grocery_checklist", "10. 60秒买菜/出门视觉清单", "按街区动线输出极简 3-6 样必买清单与预算，防下楼干逛", "audit", "买菜清单"],
  ];

  var brainosDeckFamily = "all";
  var brainosDeckCursor = -1;
  var brainosListExpanded = false;
  var shieldDeckOpen = { core: true, gates: false, armor: false };
  var nowDeckOpen = { inbox: false, sync: true, tools: false, timeline: false };
  var archiveDeckOpen = { ledger: true, fragments: false, tracks: false, obsidian: false };
  var radialActiveCode = "";
  var radialDragActive = false;
  var radialSuppressNextClick = false;

  function filteredBrainOsTriggers() {
    if (brainosDeckFamily === "all") return BRAINOS_TRIGGERS;
    var matched = BRAINOS_TRIGGERS.filter(function (it) { return it[3] === brainosDeckFamily; });
    return matched.length ? matched : BRAINOS_TRIGGERS;
  }

  function currentDeckIndex(list) {
    if (!list.length) return 0;
    if (brainosDeckCursor < 0) {
      var hr = new Date().getHours();
      var preferred = hr < 11 ? "morning_open" : (hr < 20 ? "remote_verify_photo" : "evening_verdict");
      var found = 0;
      for (var i = 0; i < list.length; i++) {
        if (list[i][0] === preferred) { found = i; break; }
      }
      brainosDeckCursor = found;
    }
    return ((brainosDeckCursor % list.length) + list.length) % list.length;
  }

  function renderBrainOsStackedDeckHtml() {
    var list = filteredBrainOsTriggers();
    var idx = currentDeckIndex(list);
    var front = list[idx];
    var html = [];
    html.push('<div class="brainos-filter-bar">');
    var filters = [
      ["all", "叠牌精简"],
      ["ignite", "点火"],
      ["verify", "验收"],
      ["audit", "清淤"],
    ];
    filters.forEach(function (f) {
      html.push('<button type="button" class="brainos-filter-pill ' + (brainosDeckFamily === f[0] ? "active" : "") + '" data-act="brainosFilter" data-val="' + f[0] + '">' + f[1] + "</button>");
    });
    html.push('<button type="button" class="brainos-filter-pill" data-act="brainosToggleList">' + (brainosListExpanded ? "收起列表" : "展开列表") + "</button>");
    html.push("</div>");

    if (!brainosListExpanded) {
      html.push('<div class="brainos-deck-stack">');
      html.push('<div class="brainos-deck-ghost-2"></div>');
      html.push('<div class="brainos-deck-ghost-1"></div>');
      html.push('<div class="brainos-deck-front">');
      html.push('<div class="row-between"><span class="pill pill-sapphire">当前推荐 · ' + (idx + 1) + "/" + list.length + '</span><div class="row-center"><button type="button" class="btn btn-porcelain btn-sm" data-act="brainosDeckPrev">◀</button><button type="button" class="btn btn-porcelain btn-sm" data-act="brainosDeckNext">换1张 ▶</button></div></div>');
      html.push('<div class="list-item-title" style="margin-top:8px;font-size:15px;">' + esc(front[1]) + "</div>");
      html.push('<div class="list-item-sub" style="margin-top:4px;">' + esc(front[2]) + "</div>");
      html.push('<div class="row-between" style="margin-top:10px;"><button type="button" class="btn btn-obsidian btn-sm" data-act="fireBrainOsTrigger" data-val="' + front[0] + '">立即注入 Gemini ›</button><span class="hero-sub">共 ' + BRAINOS_TRIGGERS.length + " 项收纳于叠牌中</span></div>");
      html.push("</div>");
      html.push("</div>");
      html.push('<button type="button" class="brainos-radial-handle" id="brainosRadialHandle" data-act="openBrainOsRadial"><span>◎ 按住滑选 / 点开圆环扇形展开</span><span class="pill pill-amber">10 项全弧线</span></button>');
    } else {
      html.push('<div class="list-col" style="margin-top:6px;">');
      list.forEach(function (item) {
        html.push('<div class="list-item" data-act="fireBrainOsTrigger" data-val="' + item[0] + '"><div class="list-item-main"><div class="list-item-title">' + item[1] + '</div><div class="list-item-sub">' + item[2] + '</div></div><span class="pill pill-obsidian">出发</span></div>');
      });
      html.push("</div>");
    }
    return html.join("");
  }

  function closeBrainOsRadialArc() {
    var ov = document.getElementById("brainosRadialOverlay");
    if (ov) {
      ov.classList.remove("open");
      setTimeout(function () {
        if (ov && ov.parentNode) ov.parentNode.removeChild(ov);
      }, 190);
    }
    radialActiveCode = "";
    radialDragActive = false;
  }

  function highlightClosestRadialNode(clientX, clientY) {
    var ov = document.getElementById("brainosRadialOverlay");
    if (!ov) return;
    var nodes = ov.querySelectorAll(".brainos-radial-node");
    var bestNode = null;
    var bestDist = 72;
    for (var i = 0; i < nodes.length; i++) {
      var n = nodes[i];
      n.classList.remove("magnetic");
      var r = n.getBoundingClientRect();
      var cx = r.left + r.width / 2;
      var cy = r.top + r.height / 2;
      var d = Math.hypot(clientX - cx, clientY - cy);
      if (d < bestDist) {
        bestDist = d;
        bestNode = n;
      }
    }
    var hubTitle = document.getElementById("brainosRadialHubTitle");
    var hubSub = document.getElementById("brainosRadialHubSub");
    if (bestNode) {
      var nextCode = bestNode.getAttribute("data-code") || "";
      if (nextCode && nextCode !== radialActiveCode) {
        try { if (navigator.vibrate) navigator.vibrate(10); } catch (_) {}
      }
      bestNode.classList.add("magnetic");
      radialActiveCode = nextCode;
      if (hubTitle) hubTitle.textContent = bestNode.getAttribute("data-title") || "";
      if (hubSub) hubSub.textContent = bestNode.getAttribute("data-desc") || "";
    } else {
      radialActiveCode = "";
      if (hubTitle) hubTitle.textContent = "滑向圆环节点松手直发";
      if (hubSub) hubSub.textContent = "或直接轻点任意弧线胶囊 · 轻点暗处关闭";
    }
  }

  function openBrainOsRadialArc() {
    closeBrainOsRadialArc();
    var ov = document.createElement("div");
    ov.id = "brainosRadialOverlay";
    ov.className = "brainos-radial-backdrop";

    var stage = document.createElement("div");
    stage.className = "brainos-radial-stage";

    var count = BRAINOS_TRIGGERS.length;
    var vw = typeof window !== "undefined" ? (window.innerWidth || 360) : 360;
    var radiusOuter = Math.min(136, Math.round(vw * 0.36));
    var radiusInner = Math.round(radiusOuter * 0.58);

    BRAINOS_TRIGGERS.forEach(function (item, i) {
      var isInner = i >= 6;
      var localIdx = isInner ? (i - 6) : i;
      var localCount = isInner ? (count - 6) : 6;
      var startDeg = isInner ? -145 : -168;
      var endDeg = isInner ? -35 : -12;
      var deg = localCount <= 1 ? -90 : (startDeg + ((endDeg - startDeg) * localIdx) / (localCount - 1));
      var rad = (deg * Math.PI) / 180;
      var r = isInner ? radiusInner : radiusOuter;
      var tx = Math.round(Math.cos(rad) * r);
      var ty = Math.round(Math.sin(rad) * r);

      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = "brainos-radial-node";
      btn.style.setProperty("--i", String(i));
      btn.style.setProperty("--tx", tx + "px");
      btn.style.setProperty("--ty", ty + "px");
      btn.setAttribute("data-code", item[0]);
      btn.setAttribute("data-title", item[1]);
      btn.setAttribute("data-desc", item[2]);
      btn.textContent = item[4] || item[1];
      btn.addEventListener("click", function (ev) {
        ev.stopPropagation();
        closeBrainOsRadialArc();
        closeSheet();
        callNative("fireBrainOsTrigger", item[0]);
      });
      stage.appendChild(btn);
    });

    var hub = document.createElement("div");
    hub.className = "brainos-radial-hub";
    hub.innerHTML =
      '<div id="brainosRadialHubTitle" class="brainos-radial-hub-title">滑向圆环节点松手直发</div>' +
      '<div id="brainosRadialHubSub" class="brainos-radial-hub-sub">或直接轻点任意弧线胶囊 · 轻点暗处关闭</div>';
    stage.appendChild(hub);
    ov.appendChild(stage);
    document.body.appendChild(ov);

    ov.addEventListener("click", function (ev) {
      if (ev.target === ov) closeBrainOsRadialArc();
    });
    ov.addEventListener("touchmove", function (ev) {
      if (!ev.touches || !ev.touches.length) return;
      radialDragActive = true;
      ev.preventDefault();
      highlightClosestRadialNode(ev.touches[0].clientX, ev.touches[0].clientY);
    }, { passive: false });
    ov.addEventListener("touchend", function () {
      if (radialDragActive && radialActiveCode) {
        var picked = radialActiveCode;
        closeBrainOsRadialArc();
        closeSheet();
        callNative("fireBrainOsTrigger", picked);
      }
      radialDragActive = false;
    });

    setTimeout(function () { ov.classList.add("open"); }, 16);
  }

  if (typeof document !== "undefined" && document.addEventListener) {
    var radialHandleTimer = 0;
    var radialHandleStartX = 0;
    var radialHandleStartY = 0;
    document.addEventListener("touchstart", function (ev) {
      var t = ev.target && ev.target.closest ? ev.target.closest("#brainosRadialHandle") : null;
      if (!t || !ev.touches || !ev.touches.length) return;
      radialHandleStartX = ev.touches[0].clientX;
      radialHandleStartY = ev.touches[0].clientY;
      if (radialHandleTimer) clearTimeout(radialHandleTimer);
      radialHandleTimer = setTimeout(function () {
        radialDragActive = true;
        radialSuppressNextClick = true;
        openBrainOsRadialArc();
      }, 180);
    }, { passive: true });
    document.addEventListener("touchmove", function (ev) {
      var ov = document.getElementById("brainosRadialOverlay");
      if (!ov && radialHandleTimer && ev.touches && ev.touches.length) {
        var dx = ev.touches[0].clientX - radialHandleStartX;
        var dy = ev.touches[0].clientY - radialHandleStartY;
        if (Math.hypot(dx, dy) > 12) {
          clearTimeout(radialHandleTimer);
          radialHandleTimer = 0;
          radialDragActive = true;
          radialSuppressNextClick = true;
          openBrainOsRadialArc();
        }
      } else if (ov && radialDragActive && ev.touches && ev.touches.length) {
        ev.preventDefault();
        highlightClosestRadialNode(ev.touches[0].clientX, ev.touches[0].clientY);
      }
    }, { passive: false });
    document.addEventListener("touchend", function () {
      if (radialHandleTimer) {
        clearTimeout(radialHandleTimer);
        radialHandleTimer = 0;
      }
      if (radialDragActive && radialActiveCode) {
        var picked = radialActiveCode;
        closeBrainOsRadialArc();
        closeSheet();
        callNative("fireBrainOsTrigger", picked);
      }
      radialDragActive = false;
    });
  }

  function openBrainOsTriggersSheet() {
    var html = [];
    html.push('<h2 class="sheet-title">@BrainOS 叠牌与圆环触发器</h2>');
    html.push('<p class="sheet-sub">已收拢为3层叠牌，点击下方圆环弧线手柄或滑动手指即可在 10 项间快速展开选取。</p>');
    html.push(renderBrainOsStackedDeckHtml());
    html.push('<div class="chip-group" style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-sm" data-act="openSmartImport">3秒智能导入回复</button><button type="button" class="btn btn-porcelain btn-sm" data-act="goDispatcher">进低频收纳盒 ›</button></div>');
    openSheet(html.join(""));
  }

  function renderDispatcherSubpage(s) {
    var html = [];
    html.push(renderSubpageBar("低频收纳盒 & @BrainOS 调度总台", "4组分类收纳"));

    // Group 1 (Default open): @BrainOS Super Triggers (Stacked Overlapping Deck + Radial Arc)
    html.push('<details class="fold-day" open>');
    html.push('<summary><span>1. @BrainOS 6 大超级触发器（含 V23 参谋扩展）</span><span class="pill pill-sapphire">闭环核心</span></summary>');
    html.push('<div style="margin-top:10px;">');
    html.push('<div class="row-between" style="margin-bottom:8px;"><span class="hero-sub" style="margin:0;">自带双端实测+90s免误拦；叠牌收纳防满屏挤压。</span><button type="button" class="btn btn-sapphire btn-sm" data-act="openSmartImport">3秒导入</button></div>');
    html.push(renderBrainOsStackedDeckHtml());
    html.push("</div>");
    html.push("</details>");

    // Group 2: Long-term Planning, Lego & Quick Focus Switch
    html.push('<details class="fold-day">');
    html.push('<summary><span>2. 长期规划、积木与快速开机总闸</span><span class="pill pill-neutral">' + (s.activePassInfo ? "放风生效中" : "切片/四层") + "</span></summary>");
    html.push('<div style="margin-top:10px;">');
    if (s.activePassInfo) {
      html.push('<div class="row-between" style="margin-bottom:8px;"><span class="hero-sub" style="color:#D65A38;margin:0;">生效中：' + esc(s.activePassInfo) + '</span><button type="button" class="btn btn-vermilion btn-sm" data-act="revokeActivePassNow">吊销放风</button></div>');
    }
    html.push('<div class="chip-group">');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="startSlice10">10m 破冰</button>');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="startSlice15">15m 标准</button>');
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="startSlice25">25m 深潜</button>');
    html.push('<button type="button" class="btn btn-sage btn-sm" data-act="startSlice45">45m 大块</button>');
    html.push("</div>");
    html.push('<div class="micro-grid" style="margin-top:10px;">');
    html.push('<button type="button" class="micro-chip" data-act="goLego">积木工坊</button>');
    html.push('<button type="button" class="micro-chip" data-act="goHorizon">年-月-周-日四层</button>');
    html.push('<button type="button" class="micro-chip" data-act="openBreakWithdrawSheet">验收金库提现</button>');
    html.push('<button type="button" class="micro-chip" data-act="openSanctuaryNow">全屏时之轮圣殿</button>');
    html.push("</div>");
    html.push("</div>");
    html.push("</details>");

    // Group 3: 4 Departments, Obsidian & Folded History
    html.push('<details class="fold-day">');
    html.push('<summary><span>3. 四大部门、Obsidian 与历史账</span><span class="pill pill-sage">双端档案</span></summary>');
    html.push('<div class="micro-grid" style="margin-top:10px;">');
    html.push('<button type="button" class="micro-chip" data-act="goDepartments">四大部门工作台</button>');
    html.push('<button type="button" class="micro-chip" data-act="goHistory">分类按日折叠账</button>');
    html.push('<button type="button" class="micro-chip" data-act="openPcDashboardNow">打开 PC 驾驶舱</button>');
    html.push('<button type="button" class="micro-chip" data-act="openDeepTutorNow">打开 DeepTutor</button>');
    html.push('<button type="button" class="micro-chip" data-act="syncObsidianNow">导出本地 Obsidian</button>');
    html.push('<button type="button" class="micro-chip" data-act="bindObsidianFolder">绑定 Obsidian 目录</button>');
    html.push("</div>");
    html.push("</details>");

    // Group 4: DeepSeek/API, Native Overlay Drills & Self-Check
    var ds = s.deepSeek || {};
    var dsPillTxt = ds.circuitOpenRemSec > 0
      ? ("熔断余" + ds.circuitOpenRemSec + "s")
      : (ds.configured ? (ds.model || "deepseek-chat") : "未填 Key");
    html.push('<details class="fold-day">');
    html.push('<summary><span>4. DeepSeek 引擎、实景演练与防线自检</span><span class="pill pill-neutral">' + esc(dsPillTxt) + "</span></summary>");
    html.push('<div style="margin-top:10px;">');
    html.push('<p class="hero-sub" style="margin:0 0 8px;">' + (ds.configured ? ("今日 " + (ds.callsToday || 0) + "/" + (ds.dailyCap || 80) + " 次 · 约 " + esc(ds.estCostText || "¥0.000") + " · 上次 " + (ds.lastLatencyMs || 0) + "ms") : "可配置 DeepSeek 或本机 Agent2API 中继 Key，开启免口令编译与图审（无放水权）") + "</p>");
    html.push('<div class="chip-group">');
    html.push('<button type="button" class="btn btn-obsidian btn-sm" data-act="openDeepSeekConfigModal">' + (ds.configured ? "修改 DS 配置" : "填入 DeepSeek Key") + '</button>');
    html.push('<button type="button" class="btn btn-sapphire btn-sm" data-act="testDeepSeekNow">测活延迟</button>');
    html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="openSelfCheck">一键自检中心</button>');
    html.push("</div>");
    html.push('<div class="micro-grid" style="margin-top:10px;">');
    html.push('<button type="button" class="micro-chip" data-act="toggleCapsuleNow">随行悬浮胶囊</button>');
    html.push('<button type="button" class="micro-chip warn" data-act="drillCatchBackRing">8s抓回环演练</button>');
    html.push('<button type="button" class="micro-chip" data-act="drillFrictionGate">刚需连击演练</button>');
    html.push('<button type="button" class="micro-chip" data-act="openToolHub">更多系统与题库</button>');
    html.push("</div>");
    html.push('<p class="hero-sub" style="margin-top:10px;">离线 5 大定向模板（无脑@BrainOS离线备选）：</p>');
    html.push('<div class="chip-group" style="margin-top:6px;">');
    [["schedule", "排班单"], ["verify_15m", "15m图审"], ["campaign_hill", "砍范围"], ["inbox_clear", "清淤72h"], ["behavior_audit", "4栏审计"]].forEach(function (pair) {
      html.push('<button type="button" class="btn btn-porcelain btn-sm" data-act="fireRouter" data-val="' + pair[0] + '">' + pair[1] + "</button>");
    });
    html.push("</div>");
    html.push("</div>");
    html.push("</details>");

    return html.join("");
  }

  // ==================== Subpage 5: Folded Daily History ====================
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

  // ==================== V18 WebView Spring Sheets ====================
  function openVaultWithdrawSheet(s) {
    var vg = s.vaultGate || {};
    var eb = s.eveningBreak || {};
    var tq = s.liveTextQuota || {};
    var bl = s.blacklistApps || [];
    var html = [];
    html.push('<h2 class="sheet-title">阶梯验收金库 · ' + esc(vg.statusBadge || "验收锁") + "</h2>");
    html.push('<p class="sheet-sub">已验 ' + (vg.verifiedSlotsToday || 0) + "/" + (vg.dailyTargetSlots || 16) + " 槽（每" + (vg.slotsPerPass || 3) + "槽解 1 券）｜存款余 " + (s.breakBankMin || 0) + "m</p>");
    html.push('<div class="well-box" style="margin-top:8px;"><div class="well-text"><div class="well-title">🌙 晚间整块 45m 无罪放风窗 · ' + esc(eb.badge || "待达标") + '</div><div class="well-sub">' + esc(eb.reason || "白天专注积累保底槽数，晚间一键整块无罪痛快玩。") + "</div></div></div>");
    if (eb.canClaim) {
      html.push('<div style="margin-top:8px;"><button type="button" class="btn btn-sage btn-full" id="vw-claim-evening">领取今晚 ' + (eb.grantMinutes || 45) + "m 整块无罪放风（全解冻+停打断）</button></div>");
    }
    html.push(renderFluidTankHtml(s, vg.verifiedSlotsToday || 0, vg.dailyTargetSlots || 16));
    html.push('<div class="well-box" style="margin-top:10px;"><div class="well-text"><div class="well-title">2:1 伴航换文字额度</div><div class="well-sub">今日已获 ' + (tq.earnedMin || 0) + "m · 已用 " + (tq.usedMin || 0) + "m · 剩余 " + (tq.remainingMin || 0) + "m</div></div></div>");
    if (!vg.canWithdraw) {
      html.push('<p class="hero-sub" style="margin-top:10px;">' + esc(vg.reason || "再交满 3 槽硬验收后解锁放风券。") + "</p>");
      html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="vw-go-verify">立刻去交 10m 硬验收</button></div>');
    } else if (bl.length === 0) {
      html.push('<p class="hero-sub" style="margin-top:10px;">黑名单为空，无需单独解冻放行。</p>');
    } else {
      html.push('<div class="list-col" style="margin-top:10px;">');
      var spend = (vg.remainingPasses > 0) ? Math.max(10, Math.min(15, s.breakBankMin || 0)) : Math.min(10, Math.max(0, s.breakBankMin || 0));
      bl.slice(0, 8).forEach(function (app) {
        html.push('<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + esc(app.label) + '</div><div class="list-item-sub">单次支取 ' + spend + 'm · 到点自动收回</div></div><button type="button" class="btn btn-obsidian btn-sm vw-app-btn" data-pkg="' + esc(app.pkg) + '">支取放行</button></div>');
      });
      html.push("</div>");
    }
    openSheet(html.join(""));
    setTimeout(function () {
      var ev = document.getElementById("vw-claim-evening");
      if (ev) ev.addEventListener("click", function () { closeSheet(); callNative("performAction", "claimEveningGuiltFreeBreak"); });
      var vb = document.getElementById("vw-go-verify");
      if (vb) vb.addEventListener("click", function () { closeSheet(); callNative("performAction", "openVerify"); });
      document.querySelectorAll(".vw-app-btn").forEach(function (btn) {
        btn.addEventListener("click", function () {
          var pkg = btn.getAttribute("data-pkg") || "";
          closeSheet();
          callNative("withdrawBreakForApp", pkg);
        });
      });
    }, 40);
  }

  function render4LightsBoxHtml(diag) {
    if (!diag) {
      return '<div class="v24-4lights-grid" id="pc-4lights-grid">' +
        '<div class="v24-light-pill"><div class="v24-light-title">1. PC /health</div><div class="v24-light-sub">点下方按钮实测</div></div>' +
        '<div class="v24-light-pill"><div class="v24-light-title">2. Token (/api/sync)</div><div class="v24-light-sub">待验签</div></div>' +
        '<div class="v24-light-pill"><div class="v24-light-title">3. SSE 实时流</div><div class="v24-light-sub">待检测</div></div>' +
        '<div class="v24-light-pill"><div class="v24-light-title">4. AI 通道 (/api/ai)</div><div class="v24-light-sub">待检测</div></div>' +
        '</div>';
    }
    return '<div class="v24-4lights-grid" id="pc-4lights-grid">' +
      '<div class="v24-light-pill ' + (diag.bridgeOk ? "ok" : "fail") + '"><div class="v24-light-title">1. PC /health ' + (diag.bridgeOk ? "● 通" : "✕ 断") + '</div><div class="v24-light-sub">' + esc(diag.bridgeNote || "") + '</div></div>' +
      '<div class="v24-light-pill ' + (diag.authOk ? "ok" : "fail") + '"><div class="v24-light-title">2. Token ' + (diag.authOk ? "● 通过" : "✕ 未过") + '</div><div class="v24-light-sub">' + esc(diag.authNote || "") + '</div></div>' +
      '<div class="v24-light-pill ' + (diag.sseOk ? "ok" : "fail") + '"><div class="v24-light-title">3. SSE ' + (diag.sseOk ? "● 在线" : "● 重连") + '</div><div class="v24-light-sub">' + esc(diag.sseNote || "") + '</div></div>' +
      '<div class="v24-light-pill ' + (diag.aiRelayOk ? "ok" : "fail") + '"><div class="v24-light-title">4. AI /api/ai ' + (diag.aiRelayOk ? "● 通" : "✕ 断") + '</div><div class="v24-light-sub">' + esc(diag.aiRelayNote || "") + '</div></div>' +
      '</div>';
  }

  window.onPcDiagnosticsResult = function (rawJson) {
    try {
      var diag = typeof rawJson === "string" ? JSON.parse(rawJson) : rawJson;
      var box = document.getElementById("pc-4lights-wrap");
      if (box) box.innerHTML = render4LightsBoxHtml(diag);
    } catch (e) {}
  };

  function openPcBridgeModal() {
    var pb = (lastState && lastState.pcBridge) || {};
    var html = [];
    html.push('<h2 class="sheet-title">配置全端中枢 · BrainOS + DeepTutor</h2>');
    html.push('<p class="sheet-sub">3 步连电脑（零 VPN 直连推荐）：<br/>1) 保持电脑 Tailscale Funnel 开启；域名默认 <strong>laptop-hanac4q6.tailc51dda.ts.net</strong> 端口 <strong>443</strong>（局域网/Tailnet VPN 可填 100.77.226.124:8765）；<br/>2) 在电脑 BrainOS 驾驶舱复制配对链接或 D:\\code\\brain-mcp\\secret.key，再点下方「一键识别」或粘贴 Token；<br/>3) 点「4 灯全链路诊断」4 格全绿即完成。</p>');
    html.push('<div id="pc-4lights-wrap">' + render4LightsBoxHtml(null) + '</div>');
    html.push('<div class="btn-row" style="margin-bottom:10px;"><button type="button" class="btn btn-obsidian" id="pc-4light-btn">🔍 4灯全链路诊断</button><button type="button" class="btn btn-sapphire" id="pc-clip-pair-btn">⚡ 粘贴/自动探测配对</button></div>');
    html.push('<label class="field-label">电脑 Funnel 域名 或 Tailscale IP</label>');
    html.push('<input id="pc-host-in" class="field-input" value="' + esc(pb.host || "laptop-hanac4q6.tailc51dda.ts.net") + '" placeholder="laptop-hanac4q6.tailc51dda.ts.net 或 100.77.226.124" />');
    html.push('<label class="field-label">同步端口（Funnel 公网走 443，私网直连走 8765）</label>');
    html.push('<input id="pc-port-in" type="number" class="field-input" value="' + esc(pb.bridgePort || 443) + '" />');
    html.push('<label class="field-label">X-Yumao-Token（D:\\code\\brain-mcp\\secret.key' + (pb.tokenSet ? " · 已存密钥留空不改" : " · 必填") + '）</label>');
    html.push('<input id="pc-tok-in" type="text" autocomplete="off" class="field-input" placeholder="支持粘贴裸 Token、yumao://pair 链接或驾驶舱三元组" />');
    html.push('<div style="margin-top:10px;"><label style="font-size:12.5px;font-weight:700;display:flex;align-items:center;gap:6px;"><input id="pc-auto-in" type="checkbox" ' + (pb.autoSync !== false ? "checked" : "") + ' /> 开启 2 分钟静默双向同步（自动接收 Gemini 切片/放风/题库）</label></div>');
    html.push('<div class="btn-row" style="margin-top:14px;"><button type="button" class="btn btn-obsidian" id="pc-save-btn">保存并立即同步</button><button type="button" class="btn btn-sapphire" id="pc-open-dash">打开 PC 驾驶舱</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var dl = document.getElementById("pc-4light-btn");
      if (dl) dl.addEventListener("click", function () { callNative("runPc4LightDiagnostics"); });
      var cp = document.getElementById("pc-clip-pair-btn");
      if (cp) cp.addEventListener("click", function () { closeSheet(); callNative("pasteAndPairPcFromClipboard"); });
      var sv = document.getElementById("pc-save-btn");
      if (sv) {
        sv.addEventListener("click", function () {
          var h = (document.getElementById("pc-host-in").value || "").trim();
          var p = parseInt(document.getElementById("pc-port-in").value || "443", 10) || 443;
          var t = (document.getElementById("pc-tok-in").value || "").trim();
          var a = !!(document.getElementById("pc-auto-in").checked);
          closeSheet();
          callNative("savePcFunnelQuickConfig", h, p, t, a);
        });
      }
      var od = document.getElementById("pc-open-dash");
      if (od) od.addEventListener("click", function () { closeSheet(); callNative("performAction", "openPcDashboardNow"); });
    }, 40);
  }

  function openSelfCheckSheet() {
    var html = [];
    html.push('<h2 class="sheet-title">语锚 v21.1 · 全链路真机自检仪</h2>');
    html.push('<p class="sheet-sub" id="sc-summary">正在异步探查底层硬件信号与权限状态...</p>');
    html.push('<div id="sc-list" class="list-col"><div class="list-item"><div class="list-item-main"><div class="list-item-title">探针运行中</div><div class="list-item-sub">预计耗时 &lt; 1 秒</div></div></div></div>');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="sc-copy-btn">复制完整诊断报告 (.md)</button></div>');
    openSheet(html.join(""));
    callNative("runSelfCheckJsonAsync");
  }

  window.onSelfCheckResult = function (rawJson) {
    try {
      var rep = typeof rawJson === "string" ? JSON.parse(rawJson) : rawJson;
      if (!rep || !isSheetOpen()) return;
      var sumEl = document.getElementById("sc-summary");
      var listEl = document.getElementById("sc-list");
      if (sumEl) {
        sumEl.textContent = "PASS " + rep.passCount + " · WARN " + rep.warnCount + " · FAIL " + rep.failCount + " (" + rep.versionName + ")";
      }
      if (listEl && Array.isArray(rep.items)) {
        listEl.innerHTML = rep.items.map(function (it) {
          var cls = it.severity === "PASS" ? "pill-sage" : (it.severity === "WARN" ? "pill-amber" : "pill-vermilion");
          return '<div class="list-item"><div class="list-item-main"><div class="list-item-title">' + esc(it.title) + '</div><div class="list-item-sub">' + esc(it.summary) + (it.fixHint ? " | 建议：" + esc(it.fixHint) : "") + '</div></div><span class="pill ' + cls + '">' + esc(it.severity) + "</span></div>";
        }).join("");
      }
      var copyBtn = document.getElementById("sc-copy-btn");
      if (copyBtn) {
        copyBtn.onclick = function () { callNative("copyTextToClipboard", rep.markdownReport || ""); };
      }
    } catch (e) {}
  };

  function openTelemetrySheet() {
    var tel = lastState.telemetry || {};
    var html = [];
    html.push('<h2 class="sheet-title">GitHub 私有仓遥测黑匣子</h2>');
    html.push('<p class="sheet-sub">仅填入绑定「fish-anchor-telemetry」单仓的 Fine-grained Token（权限只开 Contents: Read &amp; write）。</p>');
    html.push('<div class="list-col">');
    html.push('<label style="font-size:12px;color:#556072;font-weight:700;">私有仓库 (用户名/仓库名)</label>');
    html.push('<input id="tel-repo" class="porcelain-input" value="' + esc(tel.repo || "aozhenyu666-cmyk/fish-anchor-telemetry") + '" placeholder="aozhenyu666-cmyk/fish-anchor-telemetry" />');
    html.push('<label style="font-size:12px;color:#556072;font-weight:700;">GitHub Fine-grained PAT (' + (tel.tokenConfigured ? ("已存 " + esc(tel.tokenMask || "****")) : "未配置") + ')</label>');
    html.push('<input id="tel-pat" type="password" class="porcelain-input" placeholder="' + (tel.tokenConfigured ? "留空则保留当前 Token" : "粘贴 github_pat_... 或 ghp_...") + '" />');
    html.push('<label class="row-between" style="font-size:13px;font-weight:600;padding:4px 0;"><span>开启每 3 小时及夜间自动上报</span><input id="tel-auto" type="checkbox" ' + (tel.enabled !== false ? "checked" : "") + ' /></label>');
    html.push("</div>");
    html.push('<div class="chip-group" style="margin-top:14px;">');
    html.push('<button type="button" class="btn btn-obsidian" style="flex:1;" id="tel-save-btn">保存并固化</button>');
    html.push('<button type="button" class="btn btn-sapphire" id="tel-test-btn">保存并测传</button>');
    html.push("</div>");
    openSheet(html.join(""));
    setTimeout(function () {
      var saveBtn = document.getElementById("tel-save-btn");
      var testBtn = document.getElementById("tel-test-btn");
      var readAndSave = function (andPush) {
        var r = (document.getElementById("tel-repo").value || "").trim();
        var t = (document.getElementById("tel-pat").value || "").trim();
        var a = !!document.getElementById("tel-auto").checked;
        callNative("saveTelemetryConfig", r, t, a);
        closeSheet();
        if (andPush) {
          setTimeout(function () { callNative("pushTelemetryNow"); }, 350);
        }
      };
      if (saveBtn) saveBtn.onclick = function () { readAndSave(false); };
      if (testBtn) testBtn.onclick = function () { readAndSave(true); };
    }, 30);
  }

  function openToggleResistanceSheet(actionTitle, nativeMethod, arg) {
    if (frictionConfirmTimer) {
      clearInterval(frictionConfirmTimer);
      frictionConfirmTimer = 0;
    }
    var taps = 0;
    var ready = false;
    var lastMs = 0;
    var html = [];
    html.push('<h2 class="sheet-title">防冲动高阻尼确认 · ' + esc(actionTitle) + "</h2>");
    html.push('<p class="sheet-sub" id="fr-hint">当前处于防守窗口：请先呼吸停顿 4 秒，再按步点击 4 次确认生效。</p>');
    html.push('<div class="tri-latch" id="fr-bars" style="grid-template-columns:repeat(4,1fr);">' +
      '<div class="latch-unit">1</div><div class="latch-unit">2</div><div class="latch-unit">3</div><div class="latch-unit">4</div></div>');
    html.push('<div class="chip-group" style="margin-top:14px;"><button type="button" class="btn btn-obsidian" style="flex:1;" id="fr-keep">保留防线（关闭）</button><button type="button" class="btn btn-porcelain" id="fr-tap">停顿中 (4s)...</button></div>');
    openSheet(html.join(""));

    setTimeout(function () {
      var tapBtn = document.getElementById("fr-tap");
      var keepBtn = document.getElementById("fr-keep");
      var bars = document.getElementById("fr-bars");
      var rem = 4;
      frictionConfirmTimer = setInterval(function () {
        rem -= 1;
        if (rem <= 0) {
          clearInterval(frictionConfirmTimer);
          frictionConfirmTimer = 0;
          ready = true;
          if (tapBtn) tapBtn.textContent = "继续确认 (" + taps + "/4)";
        } else if (tapBtn) {
          tapBtn.textContent = "停顿中 (" + rem + "s)...";
        }
      }, 1000);
      if (keepBtn) keepBtn.addEventListener("click", function () { closeSheet(); });
      if (tapBtn) {
        tapBtn.addEventListener("click", function () {
          if (!ready) return;
          var nowMs = Date.now();
          if (nowMs - lastMs < 400) return;
          lastMs = nowMs;
          taps += 1;
          if (bars) {
            var ch = bars.children[taps - 1];
            if (ch) ch.classList.add("cleared");
          }
          if (taps < 4) {
            tapBtn.textContent = "继续确认 (" + taps + "/4)";
          } else {
            closeSheet();
            callNative(nativeMethod, arg);
          }
        });
      }
    }, 40);
  }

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
      rawPreview: "",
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
    if (d.rawPreview) html.push('<div class="harvest-preview" style="margin-bottom:8px;">' + esc(d.rawPreview) + "</div>");
    html.push('<label class="field-label">12 字核心焦点</label>');
    html.push('<input id="si-focus" class="field-input" value="' + esc(d.focusAnchor12 || "") + '" placeholder="如：资料分析P14前5题" maxlength="20" />');
    html.push('<label class="field-label">模式与切片拉回分钟</label>');
    html.push('<div class="row-center"><input id="si-mode" class="field-input" style="flex:1;" value="' + esc(d.mode || "专注") + '" maxlength="12" /><input id="si-min" type="number" class="field-input" style="width:92px;" value="' + (d.pullbackMin || 15) + '" min="5" max="60" /></div>');
    html.push('<label class="field-label">放行应用（纯纸笔可留空）与验收追问</label>');
    html.push('<input id="si-allow" class="field-input" value="' + esc(d.allowAppQuery || "") + '" placeholder="留空表示纯纸笔/不额外放行" maxlength="32" />');
    html.push('<input id="si-verify" class="field-input" style="margin-top:8px;" value="' + esc(d.verifyQuestion || "") + '" placeholder="结束后交哪句话或哪张图..." maxlength="120" />');
    html.push('<input id="si-code" type="hidden" value="' + esc(d.challengeCode || "") + '" />');
    html.push('<div class="chip-group" style="margin-top:14px;"><button type="button" class="btn btn-obsidian" id="si-save-start" style="flex:1;">采纳并立刻开跑</button><button type="button" class="btn btn-porcelain" id="si-save-only">仅保存生效</button></div>');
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
          startNow: startNow,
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
    html.push('<input id="frag-input" class="field-input" placeholder="输入实质想法或待处理念头..." maxlength="120" />');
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
    html.push('<h2 class="sheet-title">修订此刻唯一焦点（&lt;=12字）</h2>');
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
    html.push('<input id="urg-title" class="field-input" placeholder="急事内容（>=4字，如：联系社区确认医保）" maxlength="36" />');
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
            lastBreakpoint10s: (document.getElementById("nt-bp").value || "").trim(),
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
            bottleneckNote: (document.getElementById("bp-note").value || "").trim(),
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
            annualTargetSlots: parseInt(document.getElementById("yv-slots").value, 10) || 1800,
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
            firstStep: (document.getElementById("rt-step").value || "").trim(),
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
            metricNote: (document.getElementById("qg-metric").value || "").trim(),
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
            reviewBlocker: (document.getElementById("wm-blk").value || "").trim(),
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
            dayNote: (document.getElementById("wd-note").value || "").trim(),
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openDayJournalModal() {
    var s = lastState || {};
    var dm = s.horizonDayModel || {};
    var feed = Array.isArray(s.todayVerifiedFeed) ? s.todayVerifiedFeed : [];
    var frags = Array.isArray(s.pureFragments) ? s.pureFragments : [];
    var selectedScore = dm.energyScore || 3;
    var html = [];
    html.push('<h2 class="sheet-title">当日复盘日记 (' + esc(dm.dayKey || "") + ")</h2>");
    html.push('<div class="well-box" style="margin-top:8px;margin-bottom:10px;"><div class="well-text">');
    html.push('<div class="well-title">今日客观时间线 · 学 ' + (s.studyMin || 0) + 'm · AI ' + (s.aiMin || 0) + 'm · 灰 ' + (s.greyMin || 0) + 'm · 娱 ' + (s.entMin || 0) + "m</div>");
    if (feed.length === 0 && frags.length === 0) {
      html.push('<div class="well-sub">今日尚无硬验收提交与纯净碎碎念，先完成 1 槽专注后再来收口。</div>');
    } else {
      feed.slice(0, 6).forEach(function (item) {
        html.push('<div class="well-sub" style="margin-top:3px;">[' + esc(item.time || "--:--") + " · " + (item.mins || 15) + "m硬验] " + esc(item.note || "已提交证明") + "</div>");
      });
      frags.slice(0, 4).forEach(function (fg) {
        html.push('<div class="well-sub" style="margin-top:3px;">[碎碎念] ' + esc(fg.title || fg.content || "") + "</div>");
      });
    }
    html.push("</div></div>");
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
            summaryLine: (document.getElementById("dj-sum").value || "").trim(),
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function renderCockpitModelsHtml() {
    var list = cachedFetchedModels && cachedFetchedModels.length ? cachedFetchedModels : ((lastState.deepSeek && lastState.deepSeek.cachedModels) || []);
    if (!Array.isArray(list) || list.length === 0) {
      return '<div class="sub" style="margin-top:6px;">点上方「拉取服务端 /models」或「一键接电脑 Agent2API」，即可点选模型免手输。</div>';
    }
    var q = (modelFilterText || "").toLowerCase();
    var filtered = q ? list.filter(function (m) { return String(m).toLowerCase().indexOf(q) >= 0; }) : list;
    var out = ['<div class="model-chip-list">'];
    filtered.slice(0, 30).forEach(function (m) {
      var safeM = esc(m);
      out.push('<div class="model-chip-row"><span style="flex:1;overflow:hidden;text-overflow:ellipsis;">' + safeM + '</span><button type="button" class="btn btn-porcelain btn-sm" data-pick-primary="' + safeM + '">设主</button><button type="button" class="btn btn-porcelain btn-sm" data-pick-fallback="' + safeM + '">设备</button></div>');
    });
    out.push("</div>");
    return out.join("");
  }

  window.onCockpitModelsFetched = function (list, note, ok) {
    if (Array.isArray(list) && list.length > 0) cachedFetchedModels = list;
    var wrap = document.getElementById("ds-models-wrap");
    if (wrap) {
      wrap.innerHTML = renderCockpitModelsHtml();
      bindCockpitModelButtons(wrap);
    }
    var msgEl = document.getElementById("ds-models-status");
    if (msgEl && note) msgEl.textContent = note;
  };

  function bindCockpitModelButtons(container) {
    if (!container) return;
    container.querySelectorAll("[data-pick-primary]").forEach(function (b) {
      b.addEventListener("click", function () {
        var m = b.getAttribute("data-pick-primary") || "";
        var el = document.getElementById("ds-model");
        if (el) el.value = m;
      });
    });
    container.querySelectorAll("[data-pick-fallback]").forEach(function (b) {
      b.addEventListener("click", function () {
        var m = b.getAttribute("data-pick-fallback") || "";
        var el = document.getElementById("ds-fallback-model");
        if (el) el.value = m;
      });
    });
  }

  function openDeepSeekConfigModal() {
    var ds = lastState.deepSeek || {};
    var vis = ds.visionEnabled !== false;
    if (!cachedFetchedModels.length && Array.isArray(ds.cachedModels)) cachedFetchedModels = ds.cachedModels.slice();
    var html = [];
    html.push('<h2 class="sheet-title">配置 API 参谋与 /models 发现</h2>');
    html.push('<p class="sheet-sub">推荐直接接入电脑 Agent2API 网关（55 模型免翻墙），或点下方自动拉取模型名单点选。</p>');
    html.push('<button type="button" class="btn btn-sapphire btn-full" id="ds-relay-btn" style="margin-bottom:10px;">⚡ 一键接入电脑 Agent2API（自动拉 55+ 模型）</button>');
    html.push('<label class="field-label">API Base URL</label>');
    html.push('<input id="ds-url" class="field-input" value="' + esc(ds.baseUrl || "https://api.deepseek.com/v1") + '" />');
    html.push('<label class="field-label">API Key / X-Yumao-Token（留空不改动现有密钥）</label>');
    html.push('<input id="ds-key" type="password" class="field-input" placeholder="' + (ds.configured ? "已保存密钥（如需更换请粘贴新 Key）" : "粘贴你的 API Key") + '" />');
    html.push('<label class="field-label">前台主力模型</label>');
    html.push('<input id="ds-model" class="field-input" value="' + esc(ds.model || "deepseek-chat") + '" />');
    html.push('<label class="field-label">自动备切模型（主模型崩时秒切）</label>');
    html.push('<input id="ds-fallback-model" class="field-input" value="' + esc(ds.fallbackModel || "") + '" placeholder="如 DeepSeek-V4-Pro / gemini-3.1-flash-lite" />');
    html.push('<div class="btn-row" style="margin-top:8px;"><button type="button" class="btn btn-porcelain btn-sm" id="ds-fetch-models-btn">拉取可用 /models</button><button type="button" class="btn btn-porcelain btn-sm" id="ds-open-studio-btn">进 RikkaHub 工作室</button></div>');
    html.push('<input id="ds-model-filter" class="field-input" style="margin-top:8px;" value="' + esc(modelFilterText) + '" placeholder="筛选模型（如 gemini / deepseek / flash）" />');
    html.push('<div id="ds-models-status" class="sub" style="margin-top:4px;">' + esc(ds.lastProbeNote || "") + "</div>");
    html.push('<div id="ds-models-wrap">' + renderCockpitModelsHtml() + "</div>");
    html.push('<div style="margin-top:10px;"><label style="font-size:12.5px;font-weight:700;display:flex;align-items:center;gap:6px;"><input id="ds-vision" type="checkbox" ' + (vis ? "checked" : "") + ' /> 开启 10m 截图图像理解 (image_url，失败自动退纯文本)</label></div>');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="ds-save-btn">保存并重置熔断</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var wrap = document.getElementById("ds-models-wrap");
      bindCockpitModelButtons(wrap);
      var rb = document.getElementById("ds-relay-btn");
      if (rb) rb.addEventListener("click", function () {
        var st = document.getElementById("ds-models-status");
        if (st) st.textContent = "正在直连电脑 Agent2API 并拉取模型列表…";
        callNative("applyPcAgent2ApiRelayFromCockpit");
      });
      var fbBtn = document.getElementById("ds-fetch-models-btn");
      if (fbBtn) fbBtn.addEventListener("click", function () {
        var u = (document.getElementById("ds-url").value || "").trim();
        var k = (document.getElementById("ds-key").value || "").trim();
        var st = document.getElementById("ds-models-status");
        if (st) st.textContent = "正在请求 /models …";
        callNative("fetchCockpitApiModels", u, k);
      });
      var stBtn = document.getElementById("ds-open-studio-btn");
      if (stBtn) stBtn.addEventListener("click", function () { closeSheet(); callNative("performAction", "openAiCoachStudio"); });
      var flt = document.getElementById("ds-model-filter");
      if (flt) flt.addEventListener("input", function () {
        modelFilterText = flt.value || "";
        var w = document.getElementById("ds-models-wrap");
        if (w) { w.innerHTML = renderCockpitModelsHtml(); bindCockpitModelButtons(w); }
      });
      var btn = document.getElementById("ds-save-btn");
      if (btn) {
        btn.addEventListener("click", function () {
          callNative("saveDeepSeekConfig", JSON.stringify({
            baseUrl: (document.getElementById("ds-url").value || "").trim(),
            apiKey: (document.getElementById("ds-key").value || "").trim(),
            model: (document.getElementById("ds-model").value || "").trim(),
            fallbackModel: (document.getElementById("ds-fallback-model").value || "").trim(),
            visionEnabled: !!(document.getElementById("ds-vision").checked),
          }));
          closeSheet();
        });
      }
    }, 40);
  }

  function openLockTomorrowModal() {
    var cur = (lastState.deepSeek && lastState.deepSeek.lastTomorrow10s) || "";
    var html = [];
    html.push('<h2 class="sheet-title">睡前锁明早第 1 步（破早起浑噩）</h2>');
    html.push('<p class="sheet-sub">写精确到页码/文件/题型的 10 秒物理动作，明早一起床直接坐桌前动手。</p>');
    html.push('<input id="tm-step-in" class="field-input" value="' + esc(cur) + '" maxlength="60" placeholder="例：坐桌前翻开资料分析P18做第1-5题" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="tm-save-btn">锁定明早第 1 步</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var btn = document.getElementById("tm-save-btn");
      if (btn) btn.addEventListener("click", function () {
        var v = (document.getElementById("tm-step-in").value || "").trim();
        closeSheet();
        callNative("saveTomorrowFirst10sQuick", v);
      });
    }, 40);
  }

  function openAddMilestoneModal(trackId) {
    var html = [];
    html.push('<h2 class="sheet-title">新增轨道子里程碑</h2>');
    html.push('<label class="field-label">里程碑名称</label>');
    html.push('<input id="ms-add-title" class="field-input" maxlength="40" placeholder="例：④ 资料分析限时套卷 10 套" />');
    html.push('<label class="field-label">预计所需 10m 槽位</label>');
    html.push('<input id="ms-add-slots" type="number" class="field-input" value="20" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="ms-add-save">添加到依赖链</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var b = document.getElementById("ms-add-save");
      if (b) b.addEventListener("click", function () {
        var t = (document.getElementById("ms-add-title").value || "").trim();
        var s = parseInt(document.getElementById("ms-add-slots").value || "20", 10) || 20;
        closeSheet();
        callNative("addHorizonMilestone", trackId, t, s);
      });
    }, 40);
  }

  function openEditMilestoneModal(trackId, milestoneId) {
    var tracks = lastState.horizonTracks || [];
    var tr = tracks.filter(function (x) { return x.id === trackId; })[0] || {};
    var ms = (tr.milestones || []).filter(function (m) { return m.id === milestoneId; })[0] || {};
    var html = [];
    html.push('<h2 class="sheet-title">修改子里程碑</h2>');
    html.push('<label class="field-label">节点名称</label>');
    html.push('<input id="ms-ed-title" class="field-input" value="' + esc(ms.title || "") + '" maxlength="40" />');
    html.push('<label class="field-label">目标槽位数</label>');
    html.push('<input id="ms-ed-slots" type="number" class="field-input" value="' + (ms.targetSlots || 20) + '" />');
    html.push('<div style="margin-top:12px;"><button type="button" class="btn btn-obsidian btn-full" id="ms-ed-save">保存修改</button></div>');
    openSheet(html.join(""));
    setTimeout(function () {
      var b = document.getElementById("ms-ed-save");
      if (b) b.addEventListener("click", function () {
        var t = (document.getElementById("ms-ed-title").value || "").trim();
        var s = parseInt(document.getElementById("ms-ed-slots").value || "20", 10) || 20;
        closeSheet();
        callNative("updateHorizonMilestoneJson", JSON.stringify({ trackId: trackId, milestoneId: milestoneId, newTitle: t, targetSlots: s, deltaDone: 0 }));
      });
    }, 40);
  }

  function handleAction(el) {
    var act = el.getAttribute("data-act");
    var val = el.getAttribute("data-val") || "";
    var id = el.getAttribute("data-id") || "";
    switch (act) {
      case "openBreakWithdrawSheet":
        openVaultWithdrawSheet(lastState);
        return;
      case "openSelfCheckSheet":
        openSelfCheckSheet();
        return;
      case "openTelemetrySheet":
        openTelemetrySheet();
        return;
      case "pushTelemetryNow":
        callNative("pushTelemetryNow");
        return;
      case "copyTodayTelemetryJson":
        callNative("copyTodayTelemetryJson");
        return;
      case "toggleAcousticBridge":
        callNative("setAcousticBridgeEnabled", lastState.acousticBridgeEnabled === false ? "true" : "false");
        return;
      case "drillAcousticBridge":
        callNative("drillAcousticBridge");
        return;
      case "sendGeminiSkill":
        callNative("sendGeminiSkill", val);
        return;
      case "quickBootstrap3Slices":
        callNative("quickBootstrap3Slices");
        return;
      case "toggleDesktopReclaim":
        if (lastState.desktopReclaimEnabled !== false) {
          openToggleResistanceSheet("关闭桌面自动收拢", "setDesktopReclaimEnabled", "false");
        } else {
          callNative("setDesktopReclaimEnabled", "true");
        }
        return;
      case "toggleProgressiveFriction":
        callNative("setProgressiveFrictionEnabled", lastState.progressiveFrictionEnabled === false ? "true" : "false");
        return;
      case "setBaseTaps":
        callNative("setFrictionBaseTapCount", val);
        return;
      case "toggleLauncherAlias":
        callNative("toggleSanctuaryLauncherAlias");
        return;
      case "shufflePortalCard":
        portalQuizSolved = false;
        portalWarmupChoice = -1;
        portalWarmupResult = null;
        callNative("shufflePortalCard");
        return;
      case "selectPortalCard":
        portalQuizSolved = false;
        portalDrawerOpen = false;
        callNative("selectPortalCard", val);
        return;
      case "togglePortalDrawer":
        portalDrawerOpen = !portalDrawerOpen;
        render();
        return;
      case "toggleHeadsetBriefing":
        if (briefingPlaying) {
          briefingPlaying = false;
          callNative("stopHeadsetBriefingNow");
        } else {
          briefingPlaying = true;
          callNative("playHeadsetBriefingNow");
        }
        render();
        return;
      case "openLockTomorrowModal":
        openLockTomorrowModal();
        return;
      case "pickPortalWarmupChoice":
        portalWarmupChoice = parseInt(val, 10) || 0;
        render();
        return;
      case "submitPortalWarmup":
        var wReasonEl = document.getElementById("pt-warmup-reason");
        callNative("submitCognitiveWarmup", portalWarmupChoice, wReasonEl ? String(wReasonEl.value || "").trim() : "");
        return;
      case "sendPortalWarmupGemini":
        if (portalWarmupResult && portalWarmupResult.geminiFollowUpBrief) {
          callNative("sendWarmupToGemini", portalWarmupResult.geminiFollowUpBrief);
        }
        return;
      case "openAddMilestoneModal":
        openAddMilestoneModal(id);
        return;
      case "editMilestoneModal":
        openEditMilestoneModal(id, val);
        return;
      case "advanceMilestoneSlot":
        callNative("updateHorizonMilestoneJson", JSON.stringify({ trackId: id, milestoneId: val, deltaDone: 1 }));
        return;
      case "deleteMilestoneNode":
        callNative("deleteHorizonMilestone", id, val);
        return;
      case "pushMilestoneToToday":
        callNative("pushMilestoneToTodaySlice", val);
        return;
      case "setPortalDuration":
        portalDurationMin = parseInt(val, 10) || 15;
        render();
        return;
      case "startPortalDuration":
        callNative("startFocusSlice", String(portalDurationMin));
        return;
      case "savePortalHorizon":
        callNative("savePortalHorizonEdit", JSON.stringify({
          weekOneThing: (document.getElementById("pt-week-one").value || "").trim(),
          todayPlanNote: (document.getElementById("pt-day-note").value || "").trim(),
          breakpoint10s: (document.getElementById("pt-bp-10s").value || "").trim(),
        }));
        return;
      case "pickPortalEnergy":
        portalEnergySelected = parseInt(val, 10) || 3;
        var er = document.getElementById("pt-energy-row");
        if (er) er.querySelectorAll(".mood-pill").forEach(function (mp, i) { mp.classList.toggle("active", (i + 1) === portalEnergySelected); });
        return;
      case "savePortalJournal":
        callNative("savePortalJournal", JSON.stringify({
          energyScore: portalEnergySelected,
          summaryLine: (document.getElementById("pt-jr-sum").value || "").trim(),
          tomorrowFirst10s: (document.getElementById("pt-jr-tom").value || "").trim(),
        }));
        return;
      case "answerPortalQuiz":
        var pCard = (lastState.sanctuaryPortal && lastState.sanctuaryPortal.card) || {};
        var pickedIdx = parseInt(val, 10) || 0;
        var ok = pickedIdx === (pCard.quizCorrectIndex || 0);
        portalQuizSolved = ok;
        var fb = document.getElementById("pt-quiz-fb");
        if (fb) fb.textContent = ok ? "答对了（+1m），现在可直接开启专注！" : ("解析：" + (pCard.quizExplain || "再看一眼题目选项"));
        callNative("answerPortalQuiz", ok ? "true" : "false");
        return;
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
      case "openThinkingGymDirect":
        callNative("openSanctuaryCard", "cognitive_warmup");
        return;
      case "enableDeviceAdminProtection":
        callNative("enableDeviceAdminProtection");
        return;
      case "verifyMaintenanceWindow":
        var m24El = document.getElementById("maint-24-in");
        callNative("verifyMaintenanceChallengeAndOpenWindow", m24El ? String(m24El.value || "").trim() : "");
        return;
      case "scheduleNextDayUnlock":
        callNative("scheduleNextDayMaintenanceUnlock");
        return;
      case "deactivateDeviceAdminNow":
        callNative("deactivateDeviceAdminNow");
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
      case "drillToday24h":
        callNative("selectHorizonScope", JSON.stringify({ shiftDay: 0 }));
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
      case "setHomeMode":
        homeMode = val === "graph" || val === "plan" ? val : "exec";
        modeJustSwitched = true;
        render();
        return;
      case "openThinkingGraph":
        callNative("openThinkingGraphFlow", val || "M1");
        return;
      case "toggleHeadsetCoach":
        callNative("toggleHeadsetCoach");
        return;
      case "testHeadsetCoachNow":
        callNative("testHeadsetCoachNow");
        return;
      case "homeInboxVoice":
        callNative("startHomeInboxVoice");
        return;
      case "homeInboxCapture":
        var inboxEl = document.getElementById("homeInboxInput");
        var inboxTxt = inboxEl ? String(inboxEl.value || "").trim() : "";
        if (!inboxTxt) {
          toast("请先输入或点🎤说出 1 句话");
          return;
        }
        if (inboxEl) inboxEl.value = "";
        callNative("captureHomeInboxItem", inboxTxt, val || "thought");
        return;
      case "cycleHomeMode":
        var modes = ["exec", "graph", "plan"];
        var curM = modes.indexOf(homeMode);
        if (curM < 0) curM = 0;
        var deltaM = parseInt(val || "1", 10) || 1;
        homeMode = modes[(curM + deltaM + modes.length) % modes.length];
        modeJustSwitched = true;
        render();
        return;
      case "toggleGeminiTextQuotaGuard":
        callNative("toggleGeminiTextQuotaGuard");
        return;
      case "setGeminiLiveRatio":
        callNative("setGeminiLiveToTextRatio", parseInt(val || "5", 10) || 5);
        return;
      case "muteScheduler2h":
        callNative("muteScheduler2h");
        return;
      case "unmuteSchedulerNow":
        callNative("unmuteSchedulerNow");
        return;
      case "requestMediaPerm":
        callNative("requestMediaReadPermissionNow");
        return;
      case "openGeminiLiveHome":
        callNative("openGeminiLiveFromHome");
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
      case "openPcBridgeModal":
        openPcBridgeModal();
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
      case "openBrainOsTriggersSheet":
        openBrainOsTriggersSheet();
        return;
      case "openBrainOsRadial":
        if (radialSuppressNextClick) {
          radialSuppressNextClick = false;
          return;
        }
        openBrainOsRadialArc();
        return;
      case "brainosFilter":
        brainosDeckFamily = val || "all";
        brainosDeckCursor = 0;
        if (document.getElementById("sheet-mask") && !document.getElementById("sheet-mask").classList.contains("hidden")) {
          openBrainOsTriggersSheet();
        } else {
          render();
        }
        return;
      case "brainosDeckPrev":
        brainosDeckCursor = currentDeckIndex(filteredBrainOsTriggers()) - 1;
        if (document.getElementById("sheet-mask") && !document.getElementById("sheet-mask").classList.contains("hidden")) {
          openBrainOsTriggersSheet();
        } else {
          render();
        }
        return;
      case "brainosDeckNext":
        brainosDeckCursor = currentDeckIndex(filteredBrainOsTriggers()) + 1;
        if (document.getElementById("sheet-mask") && !document.getElementById("sheet-mask").classList.contains("hidden")) {
          openBrainOsTriggersSheet();
        } else {
          render();
        }
        return;
      case "brainosToggleList":
        brainosListExpanded = !brainosListExpanded;
        if (document.getElementById("sheet-mask") && !document.getElementById("sheet-mask").classList.contains("hidden")) {
          openBrainOsTriggersSheet();
        } else {
          render();
        }
        return;
      case "toggleShieldDeck":
        if (val && Object.prototype.hasOwnProperty.call(shieldDeckOpen, val)) {
          shieldDeckOpen[val] = !shieldDeckOpen[val];
          try { if (navigator.vibrate) navigator.vibrate(10); } catch (e) {}
          render();
        }
        return;
      case "toggleAllShieldDecks": {
        var nextAll = !(shieldDeckOpen.core && shieldDeckOpen.gates && shieldDeckOpen.armor);
        shieldDeckOpen.core = nextAll;
        shieldDeckOpen.gates = nextAll;
        shieldDeckOpen.armor = nextAll;
        try { if (navigator.vibrate) navigator.vibrate(12); } catch (e) {}
        render();
        return;
      }
      case "toggleNowDeck":
        if (val && Object.prototype.hasOwnProperty.call(nowDeckOpen, val)) {
          nowDeckOpen[val] = !nowDeckOpen[val];
          try { if (navigator.vibrate) navigator.vibrate(10); } catch (e) {}
          render();
        }
        return;
      case "toggleAllNowDecks": {
        var nextNowAll = !(nowDeckOpen.inbox && nowDeckOpen.sync && nowDeckOpen.tools && nowDeckOpen.timeline);
        nowDeckOpen.inbox = nextNowAll;
        nowDeckOpen.sync = nextNowAll;
        nowDeckOpen.tools = nextNowAll;
        nowDeckOpen.timeline = nextNowAll;
        try { if (navigator.vibrate) navigator.vibrate(12); } catch (e) {}
        render();
        return;
      }
      case "toggleArchiveDeck":
        if (val && Object.prototype.hasOwnProperty.call(archiveDeckOpen, val)) {
          archiveDeckOpen[val] = !archiveDeckOpen[val];
          try { if (navigator.vibrate) navigator.vibrate(10); } catch (e) {}
          render();
        }
        return;
      case "toggleAllArchiveDecks": {
        var nextArchAll = !(archiveDeckOpen.ledger && archiveDeckOpen.fragments && archiveDeckOpen.tracks && archiveDeckOpen.obsidian);
        archiveDeckOpen.ledger = nextArchAll;
        archiveDeckOpen.fragments = nextArchAll;
        archiveDeckOpen.tracks = nextArchAll;
        archiveDeckOpen.obsidian = nextArchAll;
        try { if (navigator.vibrate) navigator.vibrate(12); } catch (e) {}
        render();
        return;
      }
      case "fireBrainOsTrigger":
        closeBrainOsRadialArc();
        closeSheet();
        callNative("fireBrainOsTrigger", val || "morning_open");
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
      case "drillFrictionGate":
      case "drillCatchBackRing":
      case "toggleCapsuleNow":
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
      case "toggleAcousticIndoorOnly":
      case "importQuizDoc":
      case "openQuizStudio":
      case "openQuizSprintVerify":
      case "drillProactiveRhythm":
      case "openAiCoachStudio":
      case "openApiMistakeCritique":
      case "clearTaintedChallenge":
      case "jumpUsageAccess":
      case "openDeepTutorNow":
      case "openPcDashboardNow":
      case "toggleSimpleFlowMode":
      case "claimEveningGuiltFreeBreak":
      case "requestBatteryOptimizationWhitelist":
      case "openOemAutostartSettings":
      case "openExactAlarmSettings":
        closeSheet();
        callNative("performAction", act);
        return;
      case "runPc4LightDiagnostics":
        callNative("runPc4LightDiagnostics");
        return;
      case "setNightCurfewHardLockHour":
        var hp = String(val || "23:30").split(":");
        callNative("setNightCurfewHardLockHour", hp[0] || "23", hp[1] || "30");
        return;
      case "toggleNightWechatCurfew":
        callNative("toggleNightWechatCurfew");
        return;
      case "toggleProactiveRhythm":
        callNative("toggleProactiveRhythm");
        return;
      case "syncPcHubNow":
        closeSheet();
        if (!lastState || !lastState.pcBridge || !lastState.pcBridge.host || !lastState.pcBridge.tokenSet) {
          openPcBridgeModal();
        } else {
          callNative("performAction", act);
        }
        return;
    }
  }

  function stepLocalKinetics1s() {
    var s = lastState;
    if (!s || activeSubpage || currentTab !== "now") return;
    if (s.focusRemainingSec > 0) {
      s.focusRemainingSec -= 1;
      var bigTimerEl = document.getElementById("hero-big-timer");
      if (bigTimerEl) bigTimerEl.textContent = fmtSec(s.focusRemainingSec);
    }
    var k = s.kinetics || (s.kinetics = {});
    if (s.liveOnline) {
      var rem = k.liveKeepaliveRemSec != null ? k.liveKeepaliveRemSec : 90;
      rem = rem <= 1 ? 90 : rem - 1;
      k.liveKeepaliveRemSec = rem;
      k.liveKeepaliveWarn = rem <= 15;
      var rNum = document.getElementById("hero-ring-num");
      var rArc = document.getElementById("hero-ring-arc");
      var rBox = document.getElementById("hero-live-ring");
      if (rNum) rNum.textContent = rem + "s";
      if (rArc) {
        var c = 2 * Math.PI * 16;
        rArc.setAttribute("stroke-dashoffset", (c * (1 - Math.max(0.04, rem / 90))).toFixed(1));
        rArc.setAttribute("stroke", rem <= 15 ? "#D98218" : "#0D8A6A");
      }
      if (rBox) rBox.classList.toggle("pulse-warn-ring", rem <= 15);
      var ct = document.getElementById("chrono-text");
      var cs = document.getElementById("chrono-sec");
      var cf = document.getElementById("chrono-fill");
      if (ct) {
        ct.textContent = rem <= 15 ? ("静音倒数 " + rem + "s · 即将触发心跳") : ("90s 静音保活刻度 · 剩 " + rem + "s");
        ct.style.color = rem <= 15 ? "#D98218" : "#0D8A6A";
      }
      if (cs) cs.textContent = rem + "s/90s";
      if (cf) {
        cf.style.width = Math.max(4, Math.min(100, Math.round((rem / 90) * 100))) + "%";
        cf.classList.toggle("warn", rem <= 15);
      }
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
      } else if (currentTab === "portal") {
        root.innerHTML = renderPortalTab(lastState);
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

  window.onCockpitWarmupResult = function (res) {
    portalWarmupResult = res;
    render();
  };

  window.onHomeInboxVoiceText = function (spokenText) {
    var el = document.getElementById("homeInboxInput");
    if (!el) return;
    var cur = String(el.value || "").trim();
    el.value = cur ? (cur + "，" + spokenText) : String(spokenText || "");
    toast("语音已填入，点下方按钮分流");
  };

  function buildStructuralDigest(obj) {
    try {
      var skipKeys = {
        focusRemainingSec: 1, heroScore: 1, liveTimerText: 1, liveTotalMin: 1,
        cooldownRemSec: 1, pendingTierCooldownSec: 1, telemetry: 1, hourly24h: 1,
        sanctuaryPortal: 1, antiTamper: 1, todayTopApps: 1, liveTextQuota: 1,
        studyMin: 1, aiMin: 1, greyMin: 1, entMin: 1, liveYieldReason: 1
      };
      var clone = {};
      Object.keys(obj).forEach(function (k) {
        if (skipKeys[k]) return;
        if (k === "kinetics" && obj.kinetics && typeof obj.kinetics === "object") {
          clone.kinetics = {
            latchTimeWallOk: obj.kinetics.latchTimeWallOk,
            latchFreshPicOk: obj.kinetics.latchFreshPicOk,
            latchDeepSeekReady: obj.kinetics.latchDeepSeekReady,
          };
          return;
        }
        clone[k] = obj[k];
      });
      return JSON.stringify(clone);
    } catch (e) {
      return "";
    }
  }

  window.renderState = function (incoming) {
    try {
      var parsed = typeof incoming === "string" ? JSON.parse(incoming) : incoming;
      if (parsed && typeof parsed === "object") {
        isCompilingDs = false;
        var activeEl = document.activeElement;
        var isTyping = activeEl && (activeEl.tagName === "INPUT" || activeEl.tagName === "TEXTAREA" || activeEl.tagName === "SELECT");
        var structDigest = buildStructuralDigest(parsed) || (typeof incoming === "string" ? incoming : JSON.stringify(parsed));
        lastState = parsed;
        if (isTyping || isSheetOpen()) {
          pendingRenderAfterInput = true;
          return;
        }
        if (structDigest === lastRenderedDigest) {
          stepLocalKinetics1s();
          return;
        }
        lastRenderedDigest = structDigest;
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

  window.__setUiRoute = function (tab, subpage, hView) {
    if (tab) currentTab = tab;
    if (subpage !== undefined) activeSubpage = subpage;
    if (hView) horizonView = hView;
    render();
  };

  function bindHeroModeSwipe() {
    var host = document.getElementById("page-content");
    if (!host) return;
    var sx = 0;
    var sy = 0;
    var onHero = false;
    host.addEventListener("touchstart", function (e) {
      var target = e.target;
      onHero = !!(target && target.closest && target.closest(".v263-scheduler-card") && !target.closest("input, textarea, select, .chrono-caliper-track"));
      if (onHero && e.touches && e.touches.length === 1) {
        sx = e.touches[0].clientX;
        sy = e.touches[0].clientY;
      }
    }, { passive: true });
    host.addEventListener("touchend", function (e) {
      if (!onHero || !e.changedTouches || e.changedTouches.length !== 1) return;
      var dx = e.changedTouches[0].clientX - sx;
      var dy = e.changedTouches[0].clientY - sy;
      if (Math.abs(dx) >= 56 && Math.abs(dx) > Math.abs(dy) * 1.45) {
        var modes = ["exec", "graph", "plan"];
        var idx = modes.indexOf(homeMode);
        if (idx < 0) idx = 0;
        var delta = dx < 0 ? 1 : -1;
        homeMode = modes[(idx + delta + modes.length) % modes.length];
        modeJustSwitched = true;
        render();
      }
    }, { passive: true });
  }

  bindHeroModeSwipe();
  bindTabs();
  render();
  setInterval(stepLocalKinetics1s, 1000);
  callNative("requestInitialState");
})();
