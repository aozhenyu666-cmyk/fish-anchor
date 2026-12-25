(function () {
  "use strict";

  const B = window.NextBridge || null;
  const POSTURES = [
    { code: "LIVE_DESK", label: "纸笔Live ▾" },
    { code: "OUTDOOR_VOICE", label: "户外语音 ▾" },
    { code: "SILENT_SINGLE_APP", label: "静默单应用 ▾" },
  ];
  const SCRUB_VALUES = [3, 4, 5, 6, 8, 9, 10, 12, 14, 15, 18, 20, 25, 30, 35, 40, 45];
  const MAJOR_TICKS = new Set([3, 10, 15, 20, 30, 45]);
  const TICK_W = 30;
  const MED_PRESETS = {
    box: { name: "盒式专注", phases: [["吸气", 4, 1.18], ["屏息", 4, 1.18], ["呼气", 4, 0.72], ["停顿", 4, 0.72]] },
    steady: { name: "深稳节律", phases: [["吸气", 5, 1.2], ["呼气", 5, 0.72]] },
    calm: { name: "放空 4-7-8", phases: [["吸气", 4, 1.18], ["屏息", 7, 1.18], ["呼气", 8, 0.7]] },
    silent: { name: "静音数息", phases: [["静观呼吸", 6, 1.06], ["自然呼出", 6, 0.76]] },
  };
  const CAT_LABEL = { MATTER: "事务", FRAGMENT: "碎片", CHAT: "对话", NOTE: "笔记", SETTING: "设置", QUIZ: "题库" };

  let state = {
    tab: "p01",
    durationMin: 15,
    postureIdx: 0,
    activeMatterId: "",
    detailMatterId: "",
    bossQuestion: "",
    dropThresh: 15,
    calYearMonth: "",
    quizTrack: "ALL",
    appsOnlyTier: true,
    appsCache: [],
    appsFilterTier: "ALL",
    quizDeck: [],
    quizIdx: 0,
    quizSolved: 0,
    quizWrong: 0,
    quizWrongStems: [],
    searchCat: "ALL",
    medPreset: "box",
    medDurationSec: 120,
    medSound: true,
    medHaptic: true,
    medRunning: false,
    expandedAchIds: new Set(),
    data: null,
  };

  let toastTimer = null;
  let flipTimer = null;
  let searchTimer = null;
  let medRaf = null;
  let medStartAt = 0;
  let medLastPhaseKey = "";
  let quizNextTimer = null;
  let lastPlanBlocks = [];
  let chatPendingTimer = null;
  let planPendingTimer = null;

  const $ = (id) => document.getElementById(id);
  const esc = (s) => String(s || "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c]));

  function haptic(kind) { try { B && B.haptic && B.haptic(kind); } catch (_) {} }
  function toast(msg) {
    if (!msg) return;
    const el = $("toast");
    el.textContent = msg;
    el.classList.add("show");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove("show"), 2600);
  }

  function openSheet(id) {
    document.querySelectorAll(".sheet-backdrop.open").forEach((s) => s.classList.remove("open"));
    const el = $(id);
    if (!el) return;
    el.classList.add("open");
    $("appRoot").classList.add("is-sheet-open");
    haptic("tap");
  }
  function closeSheet(id) {
    const el = id ? $(id) : null;
    if (el) el.classList.remove("open");
    else document.querySelectorAll(".sheet-backdrop.open").forEach((s) => s.classList.remove("open"));
    if (!document.querySelector(".sheet-backdrop.open")) $("appRoot").classList.remove("is-sheet-open");
  }

  function switchTab(tab) {
    state.tab = tab;
    document.querySelectorAll(".tab-pane").forEach((p) => p.classList.remove("active"));
    const targetId = tab === "p02" ? "tabP02" : tab === "p03" ? "tabP03" : tab === "chat" ? "tabP04Chat" : "tabP01";
    const el = $(targetId);
    if (el) el.classList.add("active");
    document.querySelectorAll(".dock-tab").forEach((b) => b.classList.toggle("active", b.dataset.tab === tab));
    if (tab === "chat") {
      checkClipboardMagnet();
      const s = $("bioChatStream");
      if (s) setTimeout(() => { s.scrollTop = s.scrollHeight; }, 40);
    }
    haptic("tick");
  }

  function openEngineAtFold(foldId) {
    ["foldAi", "foldGuard", "foldSys"].forEach((id) => {
      const el = $(id);
      if (el) el.classList.toggle("open", id === foldId);
    });
    openSheet("sheetEngine");
  }

  function buildScrubber() {
    const track = $("scrubberTrack");
    if (!track) return;
    track.innerHTML = SCRUB_VALUES.map((v) =>
      `<div class="tick-item ${MAJOR_TICKS.has(v) ? "major" : ""} ${v === state.durationMin ? "selected" : ""}" data-min="${v}"><div class="tick-bar"></div><span class="tick-label">${MAJOR_TICKS.has(v) ? v : ""}</span></div>`
    ).join("");
    let last = state.durationMin;
    track.addEventListener("scroll", () => {
      const idx = Math.max(0, Math.min(SCRUB_VALUES.length - 1, Math.round(track.scrollLeft / TICK_W)));
      if (SCRUB_VALUES[idx] !== last) { last = SCRUB_VALUES[idx]; setDuration(last, false); haptic("tick"); }
    }, { passive: true });
    track.addEventListener("click", (e) => {
      const item = e.target.closest(".tick-item");
      if (item) { setDuration(Number(item.dataset.min || 15), true); haptic("tick"); }
    });
    setDuration(state.durationMin, true, true);
  }

  function setDuration(min, scrollTrack, instant) {
    state.durationMin = min;
    $("dialMinutes").textContent = String(min);
    $("btnStartSlice").textContent = `开跑 ${min}m`;
    $("wheelCoreMin").textContent = `${min}m`;
    const idx = SCRUB_VALUES.indexOf(min);
    document.querySelectorAll("#scrubberTrack .tick-item").forEach((el) => el.classList.toggle("selected", Number(el.dataset.min) === min));
    if (scrollTrack && idx >= 0 && $("scrubberTrack")) {
      $("scrubberTrack").scrollTo({ left: idx * TICK_W, behavior: instant ? "auto" : "smooth" });
    }
  }

  function renderOrbitalPositions(open) {
    const nodes = document.querySelectorAll("#orbitStage .orbit-node");
    const step = nodes.length > 0 ? 360 / nodes.length : 90;
    nodes.forEach((n, i) => {
      const ang = (-90 + i * step) * Math.PI / 180;
      const x = Math.cos(ang) * 96;
      const y = Math.sin(ang) * 96;
      if (open) setTimeout(() => { n.style.transform = `translate(${x.toFixed(1)}px, ${y.toFixed(1)}px) scale(1)`; }, i * 28);
      else n.style.transform = "translate(0, 0) scale(0.3)";
    });
  }
  function openWheel() { $("sheetWheel").classList.add("open"); renderOrbitalPositions(true); haptic("tap"); }
  function closeWheel() { renderOrbitalPositions(false); $("sheetWheel").classList.remove("open"); }

  function renderState(d) {
    if (!d) return;
    state.data = d;
    renderBioSurface(d);
    const h = d.health || {};
    const g = d.guard || {};
    const jq = d.journeyQuota || { completedSlots: d.todayDoneCount || 0, targetSlots: 6, tierLabel: "常态", slotsPerPass: 3, unlockedPasses: 0, slotsUntilNextPass: 3 };
    const batt = d.battery || { pct: 100, isCharging: false, lowRestActive: false };

    // Tab 1: Journey Canopy
    $("liveDot").className = `status-dot ${d.liveOnline ? "" : d.liveGhostSuspected ? "warn" : "off"}`;
    $("diaryDot").classList.toggle("hidden", !d.diaryPendingNow);
    $("btnCycleSlotTier").textContent = `${jq.tierLabel} · ${jq.completedSlots}/${jq.targetSlots} 槽`;
    const beads = [];
    const totalBeads = Math.min(8, jq.targetSlots || 6);
    for (let i = 1; i <= totalBeads; i++) {
      const isTicket = (i % (jq.slotsPerPass || 2) === 0);
      beads.push(`<span class="slot-bead ${i <= jq.completedSlots ? "done" : isTicket ? "ticket" : ""}"></span>`);
    }
    $("pebbleSlotsRow").innerHTML = beads.join("");

    // Vitality glass micro-pills & L0 guilt-free recovery strip + calm ticket subtitle
    const vit = d.vitality || { mentalEnergy: 90, bodyVitality: 90, bandLabel: "冲刺", defaultSliceMin: 25, l0Active: false, l0RemainingSec: 0 };
    if ($("mentalFill")) { $("mentalFill").style.width = `${vit.mentalEnergy || 0}%`; $("mentalVal").textContent = String(vit.mentalEnergy || 0); }
    if ($("bodyFill")) { $("bodyFill").style.width = `${vit.bodyVitality || 0}%`; $("bodyVal").textContent = String(vit.bodyVitality || 0); }
    if ($("l0RecoveryStrip")) {
      $("l0RecoveryStrip").classList.toggle("hidden", !vit.l0Active);
      if (vit.l0Active) $("l0RecoveryText").textContent = `L0 无罪恢复中 · 剩 ${Math.ceil((vit.l0RemainingSec || 0) / 60)}m · 免扣银行静音催促`;
    }
    const eb = d.entBudget || { bankMin: d.breakBankMin || 20, bankMax: 240, singleGateMaxMin: 15, usedTodayMin: 0, dailyCapMin: 180, windowCapMin: 15, windowCapRemainMin: 15, highDopamineUsedMin: 0, highDopamineCapMin: 90, rateLabel: "学习时段 1.5:1" };
    if ($("rewardTicketSub")) $("rewardTicketSub").textContent = `银行 ${eb.bankMin}/${eb.bankMax}m · 本时段剩 ${eb.windowCapRemainMin !== undefined ? eb.windowCapRemainMin : eb.dailyCapMin}m · 今日 ${eb.usedTodayMin}/${eb.dailyCapMin}m`;
    if ($("guardGateBadge")) $("guardGateBadge").textContent = `闸门 ≤${eb.singleGateMaxMin}m`;
    if ($("guardHdBadge")) $("guardHdBadge").textContent = `短视频 ${eb.highDopamineUsedMin}/${eb.highDopamineCapMin}m`;
    const pkList = d.parkingLot || [];
    if ($("bigFishChatBadge")) {
      $("bigFishChatBadge").textContent = pkList.length > 0 ? `暂存 ${pkList.length} 条` : "";
      $("bigFishChatBadge").classList.toggle("hidden", pkList.length === 0);
      $("bigFishChatBadge").classList.toggle("hot", pkList.length > 0);
    }

    // Conditional calm strips
    const missing = Number(h.missingCount || 0);
    $("permAlertStrip").classList.toggle("hidden", missing <= 0);
    if (missing > 0) $("permAlertText").textContent = `${!(h.a11y && h.a11yAlive) ? "无障碍未开启 · " : ""}还有 ${missing} 项守卫权限待配置`;

    $("batteryRestStrip").classList.toggle("hidden", !batt.lowRestActive);
    if (batt.lowRestActive) $("batteryRestText").textContent = `电量 ${batt.pct}% · 先留书签进离屏充电槽`;
    $("chatBatteryBanner").classList.toggle("hidden", !batt.lowRestActive);
    if (batt.lowRestActive) $("chatBatteryText").textContent = `电量 ${batt.pct}% · 建议先收口进 20m 离屏充电`;

    const gh = d.pendingGeminiHarvest;
    $("geminiHarvestStrip").classList.toggle("hidden", !(gh && gh.summary));
    if (gh && gh.summary) $("geminiHarvestText").textContent = `Gemini 新结论：${gh.summary}`;

    const hook = $("homeHookBanner");
    if (d.homeHookActive && d.outdoorBookmark) { hook.textContent = `回屋起手：${d.outdoorBookmark}`; hook.classList.remove("hidden"); }
    else hook.classList.add("hidden");

    // Completed expandable footprints ("点开方块看当时干了什么")
    const mainlines = d.mainlines || [];
    const ach = d.achievements || [];
    $("journeyDoneList").innerHTML = ach.slice(0, 8).map((a, idx) => buildFootprintCardHtml(a, idx, mainlines)).join("");

    // Current Hero Stop Card
    const rec = d.recommendation || {};
    const topMain = mainlines.find((m) => m.id === rec.matterId) || mainlines[0] || null;
    state.activeMatterId = (topMain && topMain.id) || rec.matterId || "";
    const readyStep = (topMain && topMain.readyStep) ? topMain.readyStep.title : ((topMain && topMain.nextStep) || rec.title || "新建第 1 条主线");
    $("p01SlotBadge").textContent = `此刻停靠 · 第 ${(jq.completedSlots || 0) + 1} 槽`;
    $("p01Title").textContent = readyStep;
    $("p01Bookmark").textContent = topMain ? `${topMain.title}${topMain.stage ? ` · ${topMain.stage}` : ""}` : "点底部「事务」新建主线";
    $("btnStartSlice").textContent = `开跑 ${state.durationMin}m`;

    // Reward ticket & waiting collapse
    $("rewardTicketText").textContent = jq.unlockedPasses > 0 && jq.slotsUntilNextPass === 0
      ? "放风票已解锁 · 点此兑换 15m"
      : `再完 ${jq.slotsUntilNextPass} 槽 · 解锁 15m 放风票`;
    const waitSteps = (topMain && Array.isArray(topMain.ladder)) ? topMain.ladder.filter((s) => s.state === "waiting") : [];
    $("btnToggleWaiting").textContent = `前方待启程 · 还有 ${waitSteps.length} 步 ›`;
    $("journeyWaitingList").innerHTML = waitSteps.map((s) => `<div class="footprint-row" style="opacity:.7;"><span style="font-size:13px;font-weight:800;">${esc(s.title)}</span></div>`).join("") || `<div style="font-size:12px;color:var(--ink-3);padding:4px 8px;">暂无待解锁步骤</div>`;

    // Focus flip overlay
    const slot = d.activeSlot || {};
    const running = slot.status === "RUNNING" || slot.status === "VERIFYING";
    $("focusOverlay").classList.toggle("open", running);
    $("dockWrap").classList.toggle("hidden-focus", running);
    if (running) { $("islandLabel").textContent = (slot.title || "专注中").slice(0, 12); $("islandDot").classList.toggle("live", !!d.liveOnline); startFlipTicker(slot); }
    else clearInterval(flipTimer);

    // Tab 2: Mainline Briefing + Step Ladder
    $("mainlineList").innerHTML = mainlines.map((m) => {
      const dos = m.dossier || {};
      const goalTxt = dos.goal || "";
      const redTxt = dos.redline || "";
      const steps = Array.isArray(m.ladder) ? m.ladder : [];
      const briefHtml = (goalTxt || redTxt)
        ? `<div class="brief-sticky" data-detail-mid="${esc(m.id)}"><div class="brief-sticky-head"><span>预设简报</span><span>编辑 ›</span></div>${goalTxt ? `<div class="brief-sticky-line">目标：${esc(goalTxt)}</div>` : ""}${redTxt ? `<div class="brief-sticky-line">红线：${esc(redTxt)}</div>` : ""}</div>`
        : "";
      const stepRows = steps.map((s, idx) => {
        if (s.state === "done") return `<div class="step-row"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#2D9C76" stroke-width="2.6" stroke-linecap="round"><polyline points="20 6 9 17 4 12"/></svg><span style="font-size:13px;font-weight:800;color:var(--ink-3);">${idx + 1}. ${esc(s.title)}</span></div>`;
        if (s.state === "ready") return `<div class="step-row ready"><div style="flex:1;min-width:0;"><div style="font-size:15px;font-weight:900;color:var(--ink-1);margin-bottom:8px;">${idx + 1}. ${esc(s.title)}</div><div style="display:flex;flex-wrap:wrap;gap:6px;"><button class="mini-pill dark" data-mrun="${esc(m.id)}">开跑</button><button class="mini-pill" data-mgem="${esc(m.id)}">带简报进 Gemini</button><button class="mini-pill" data-mchat="${esc(m.id)}">对话</button><button class="mini-pill" data-mdet="${esc(m.id)}">详情</button></div></div><img class="step-stamp" src="img/stamp_note.webp" alt=""/></div>`;
        return `<div class="step-row waiting"><span style="flex:1;font-size:13px;font-weight:700;">${idx + 1}. ${esc(s.title)}</span><span style="font-size:11px;font-weight:800;color:var(--ink-3);">待解锁</span></div>`;
      }).join("");
      return `<div style="margin:0 16px 14px;">${briefHtml}<div style="display:flex;align-items:center;justify-content:space-between;padding:0 4px 4px;"><span style="font-size:18px;font-weight:900;">${esc(m.title)}</span><button class="mini-pill" data-madv="${esc(m.id)}">完成当前步</button></div><div class="step-chain">${stepRows || `<div class="step-row ready"><button class="mini-pill dark" data-mdet="${esc(m.id)}">添加步骤链</button></div>`}</div></div>`;
    }).join("") || `<div style="margin:0 16px;padding:18px;border-radius:20px;background:#FFF;text-align:center;color:var(--ink-3);font-weight:800;">点右上 + 建立第 1 条主线</div>`;

    // Usage & Chores (fixed v28.4 keys matching UsageStatsCollector.resolveSplitUsageMap)
    const u = d.usage || {};
    const studyMin = Number(u.studyMin || 0);
    const metaMin = Number(u.metaToolMin || 0);
    const aiMin = Number(u.aiChatMin ?? u.aiMin ?? 0);
    const commMin = Number(u.commMin || 0);
    const hybMin = Number(u.hybridMin || 0);
    const entMin = Number(u.entMin ?? u.entertainmentMin ?? 0);
    const total = Number(u.totalMin ?? (studyMin + metaMin + aiMin + commMin + hybMin + entMin));
    $("usageTotalMin").textContent = `${total}m`;
    const focusPct = Math.max(0, Math.min(100, Number(u.focusPct ?? (total > 0 ? Math.round(studyMin * 100 / total) : 0))));
    const avoidPct = Math.max(0, Math.min(100, Number(u.avoidancePct || 0)));
    $("usageAvoidPct").textContent = total > 0 ? `专注 ${focusPct}% · 避险 ${avoidPct}%` : "今日稳步推进";
    $("usageAvoidPct").classList.toggle("warn", avoidPct >= 45);
    if ($("v10CapillaryFill")) $("v10CapillaryFill").style.width = total > 0 ? `${Math.max(6, focusPct)}%` : "0%";
    const segs = [
      { v: studyMin, c: "#16A37A", lbl: "正事" },
      { v: metaMin, c: "#0EA5A8", lbl: "工具" },
      { v: aiMin, c: "#5B4FCF", lbl: "AI" },
      { v: commMin + hybMin, c: "#D99B38", lbl: "沟通/灰区" },
      { v: entMin, c: "#E04F33", lbl: "娱乐" },
    ];
    $("usageCapsuleBar").innerHTML = total > 0 ? segs.filter((s) => s.v > 0).map((s) => `<div class="cap-seg" style="flex:${s.v};background:${s.c};"></div>`).join("") : `<div class="cap-seg" style="flex:1;background:#EAE5DF;"></div>`;
    $("usageDetailDrawer").innerHTML = segs.map((s) => `<div class="ledger-row"><span>${s.lbl}</span><span class="tabular">${s.v}m</span></div>`).join("") + ((u.topApps || []).slice(0, 8).map((a) => `<div class="ledger-row" style="font-size:13px;color:var(--ink-2);"><span>${esc(a.label || a.pkg)}</span><span class="tabular">${a.min ?? a.minutes ?? a.foregroundMin ?? 0}m</span></div>`).join(""));
    const chores = d.chores || [];
    $("btnToggleChores").textContent = `杂事 · ${chores.length}`;
    $("btnToggleAchieve").textContent = `实绩 · ${ach.length}`;
    $("choreListMini").innerHTML = chores.slice(0, 5).map((c) => `<div class="ledger-row"><span>${esc(c.title)}</span><button class="mini-pill" data-done-chore="${esc(c.id)}">清</button></div>`).join("");
    $("achieveDrawer").innerHTML = ach.map((a, idx) => buildAchDrawerRowHtml(a, idx, mainlines)).join("") || `<div class="ledger-row" style="color:var(--ink-3);">暂无实绩</div>`;
    if ($("v10StampLedger")) {
      $("v10StampLedger").innerHTML = ach.length
        ? ach.map((a, idx) => buildAchDrawerRowHtml(a, idx, mainlines)).join("")
        : `<div class="v8-proc-meta" style="padding:8px 0;">今日尚未盖章，拿到真实回执或完成专注切片后自动归档。</div>`;
    }

    // Tab 3: Guard + Hub Drawer 6 lights
    const bal = Number(d.breakBankMin || 0);
    const maxB = Number(d.breakBankMaxMin || 240);
    $("bankVal").textContent = String(bal);
    $("bankMax").textContent = `/${maxB}`;
    $("bankFill").style.width = bal <= 0 ? "0%" : `${Math.max(4, Math.min(100, Math.round(bal * 100 / maxB)))}%`;
    $("btnDayModeChip").textContent = d.isWeekend ? "周末放松" : eb.isRelaxed ? "闲时放松" : "学习时段";

    const setLt = (id, ok, warn) => { if ($(id)) $(id).className = `light-dot ${ok ? "ok" : warn ? "warn" : "bad"}`; };
    setLt("ltA11y", h.a11y && h.a11yAlive, h.a11y && !h.a11yAlive);
    setLt("ltNotif", h.notif, false);
    setLt("ltUsage", h.usage, false);
    setLt("ltOverlay", h.overlay, false);
    setLt("ltShizuku", h.shizuku, true);
    setLt("ltBattery", h.battery, false);
    // Mirror onto V9-92 Global Compass Hub Drawer
    setLt("hltA11y", h.a11y && h.a11yAlive, h.a11y && !h.a11yAlive);
    setLt("hltNotif", h.notif, false);
    setLt("hltUsage", h.usage, false);
    setLt("hltOverlay", h.overlay, false);
    setLt("hltShizuku", h.shizuku, true);
    setLt("hltBattery", h.battery, false);
    if ($("hubGuardStatusText")) {
      $("hubGuardStatusText").textContent = missing <= 0 ? "● 全绿运行" : `● 需检查 ${missing} 项`;
      $("hubGuardStatusText").style.color = missing <= 0 ? "#1D7A46" : "#B45309";
    }

    $("kcFreeze").classList.toggle("on", !!g.shizukuFreezeEnabled);
    $("kcBreath8s").classList.toggle("on", g.breathingGateEnabled !== false);
    $("kcTamper").classList.toggle("on", g.settingsAntiTamperEnabled !== false);
    $("kcBrick").classList.toggle("on", g.offscreenBrickEnabled !== false);

    const modIdx = d.timeModality === "FRAGMENT" ? 1 : 0;
    $("segThumb").style.transform = `translateX(${modIdx * 100}%)`;
    document.querySelectorAll(".seg-btn[data-mode]").forEach((b) => b.classList.toggle("active", b.dataset.mode === (d.timeModality === "FRAGMENT" ? "FRAGMENT" : "WORK")));

    const cm = d.coreMemory || { human: [], goal: [], patterns: [], totalLines: 0 };
    $("coreMemHeadTitle").textContent = `核心记忆 · ${cm.totalLines || 0}/30 行`;
    $("memHumanPreview").textContent = (cm.human || [])[0] || "点击补充个人规律";
    $("memGoalPreview").textContent = (cm.goal || [])[0] || "点击补充当前目标";
    $("memPatternPreview").textContent = (cm.patterns || [])[0] || "点击补充有效口诀";

    $("toggleFreeze").classList.toggle("on", !!g.shizukuFreezeEnabled);
    $("freezeSubStatus").textContent = g.actualSuspendedCount > 0 ? `已冻 ${g.actualSuspendedCount}` : (h.shizuku ? "待冻" : "伴侣");
    $("studyCountLbl").textContent = String(g.studyCount || 0);
    $("greyCountLbl").textContent = String(g.greyCount || 0);
    $("blackCountLbl").textContent = String(g.blackCount || 0);
    const a2s = g.agent2ChannelStatus;
    $("engineStatusLbl").textContent = a2s === "ok" ? "正常 ›" : a2s === "blocked_400" ? "熔断 ›" : a2s === "offline" ? "离线 ›" : "待测 ›";

    // Meditation prefs hydration
    state.medSound = g.meditationSound !== false;
    state.medHaptic = g.meditationHaptic !== false;
    $("btnMedSound").textContent = `钵声：${state.medSound ? "开" : "关"}`;
    $("btnMedSound").classList.toggle("dark", state.medSound);
    $("btnMedHaptic").textContent = `震动：${state.medHaptic ? "开" : "关"}`;
    $("btnMedHaptic").classList.toggle("dark", state.medHaptic);
    if ($("btnMedVoice")) {
      const vOn = d.voiceSpeakerEnabled !== false;
      $("btnMedVoice").textContent = `人声：${vOn ? "开" : "关"}`;
      $("btnMedVoice").classList.toggle("dark", vOn);
    }

    // Permissions Center & last 5 auto-heal logs
    renderPermsCenter(h, d.healLogs || []);

    // Engine hydration (v28.3 multi-model role routing)
    if (g.agent2Api) {
      if (!$("cfgA2Url").matches(":focus")) $("cfgA2Url").value = g.agent2Api.baseUrl || "";
      if (!$("cfgA2Model").matches(":focus")) $("cfgA2Model").value = g.agent2Api.activeModel || "glm-5.4";
      if ($("cfgA2Sys2Model") && !$("cfgA2Sys2Model").matches(":focus")) $("cfgA2Sys2Model").value = g.agent2Api.system2Model || "glm-5.3";
      if ($("cfgA2DocModel") && !$("cfgA2DocModel").matches(":focus")) $("cfgA2DocModel").value = g.agent2Api.docModel || g.agent2Api.activeModel || "glm-5.4";
      if (!$("cfgA2Chain").matches(":focus")) $("cfgA2Chain").value = (g.agent2Api.modelsChain || []).join(",");
      if (!$("cfgPcUrl").matches(":focus")) $("cfgPcUrl").value = g.agent2Api.pcHubBaseUrl || "";
      if (!$("cfgDeepTutor").matches(":focus")) $("cfgDeepTutor").value = g.agent2Api.deepTutorUrl || "";
      $("togglePcSync").classList.toggle("on", !!g.agent2Api.pcSyncEnabled);
      $("togglePcBrief").classList.toggle("on", !!g.agent2Api.pcVaultBriefEnabled);
      updateChatRolePill();
      if (!fetchedModelsCache.length && Array.isArray(g.agent2Api.modelsChain) && g.agent2Api.modelsChain.length) {
        renderModelPickerChips(g.agent2Api.modelsChain, {});
      }
    }
    $("cfgA2Status").textContent = g.agent2LastMsg || "未测通";
    $("toggleBackupApi").classList.toggle("on", !!(g.backupApi && g.backupApi.enabled));
    if (g.backupApi) {
      if (!$("cfgBkUrl").matches(":focus")) $("cfgBkUrl").value = g.backupApi.baseUrl || "";
      if (!$("cfgBkModel").matches(":focus")) $("cfgBkModel").value = g.backupApi.model || "";
    }
    if ($("v10ObsStatusMini")) {
      $("v10ObsStatusMini").textContent = g.obsidianBound ? `已绑 · ${g.obsidianCount || 0} 篇` : "点击配置或重建索引";
    }
    $("cfgObsStatus").textContent = `${g.obsidianBound ? `已绑 · ${g.obsidianCount || 0} 篇` : "未绑目录"} · ${g.obsidianStatus || ""}`;
    state.dropThresh = Number(g.liveDropThresholdSec || 15);
    $("btnDrop15").style.background = state.dropThresh === 15 ? "var(--ink-1)" : "";
    $("btnDrop15").style.color = state.dropThresh === 15 ? "#FFF" : "";
    $("btnDrop30").style.background = state.dropThresh === 30 ? "var(--ink-1)" : "";
    $("btnDrop30").style.color = state.dropThresh === 30 ? "#FFF" : "";
    if (!$("cfgWifiSsid").matches(":focus")) $("cfgWifiSsid").value = g.homeWifiSsid || "";
    $("toggleNightCurfew").classList.toggle("on", g.nightCurfewEnabled !== false);
    $("toggleAllDayLive").classList.toggle("on", g.allDayStudyLiveEnforce !== false);
    $("toggleGrayscale").classList.toggle("on", g.grayscaleDetoxEnabled === true);
    $("toggleBrick").classList.toggle("on", g.offscreenBrickEnabled !== false);
    $("toggleDaytimeQuiet").classList.toggle("on", g.daytimeRandomQuietEnabled !== false);
    if (!$("cfgBrickThresh").matches(":focus")) $("cfgBrickThresh").value = String(g.brickThresholdMin || 45);
    if (!$("cfgBrickDur").matches(":focus")) $("cfgBrickDur").value = String(g.brickDurationMin || 12);
    $("toggleDeviceAdmin").classList.toggle("on", !!g.deviceAdminActive);
    const tm = d.testMode || {};
    $("toggleTestMode").classList.toggle("on", !!tm.enabled);
    $("testModePanel").classList.toggle("hidden", !tm.enabled);
    const dmo = d.dayModeOverride || "auto_calendar";
    document.querySelectorAll("[data-tm-dm]").forEach((b) => b.classList.toggle("dark", b.dataset.tmDm === dmo));
    document.querySelectorAll("[data-tm-speed]").forEach((b) => b.classList.toggle("dark", Number(b.dataset.tmSpeed) === Number(tm.speedMultiplier || 1)));

    const q = d.liveQuota || {};
    $("liveQuotaLbl").textContent = `今日语音 ${Math.round((q.todayLiveSec || 0) / 60)}m / 文字 ${Math.round((q.todayGeminiTextUsedSec || 0) / 60)}m`;
    const perms = [["a11y", "无障碍", h.a11y && h.a11yAlive], ["notif", "通知", h.notif], ["usage", "用量", h.usage], ["overlay", "悬浮", h.overlay], ["shizuku", "Shizuku", h.shizuku], ["battery", "保活", h.battery]];
    $("permGrid").innerHTML = perms.map(([k, lbl, ok]) => `<button class="mini-pill" data-perm="${k}" style="background:${ok ? "#E2F0EA" : "#F6E6DB"};color:${ok ? "#1D5C35" : "#9A4F2F"};">${lbl}</button>`).join("");
    $("policyVersionsList").innerHTML = (g.policyVersions || []).slice(0, 8).map((v) => { const ver = typeof v === "object" ? v.version : v; return `<button class="mini-pill" data-rb="${ver}">v${ver}</button>`; }).join("");
    $("diaryStatusLbl").textContent = d.diaryDoneToday ? "已打卡" : d.diaryPendingNow ? "待打卡" : "22:00前";
    renderChatDrawer(d);
    renderHomeFishZone(d);
  }

  function renderPermsCenter(h, healLogs) {
    const logs = Array.isArray(healLogs) ? healLogs : [];
    if ($("healLogsToggleLbl")) $("healLogsToggleLbl").textContent = `最近自愈记录 (${Math.min(5, logs.length)})`;
    if ($("a11yHealLogsList")) {
      $("a11yHealLogsList").innerHTML = logs.length
        ? logs.slice(0, 5).map((l) => {
          const dt = new Date(Number(l.ts || 0));
          const ts = isNaN(dt.getTime()) ? "--:--" : `${String(dt.getHours()).padStart(2, "0")}:${String(dt.getMinutes()).padStart(2, "0")}`;
          const dotColor = l.ok ? "#10B981" : "#E04F33";
          return `<div class="heal-timeline-row"><span style="display:flex;align-items:center;gap:6px;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;"><i class="heal-timeline-dot" style="background:${dotColor};"></i>${ts} · ${esc(l.detail || l.source || "auto")}</span><strong style="color:${dotColor};flex-shrink:0;">${l.ok ? "成" : "败"}</strong></div>`;
        }).join("")
        : "暂无自愈记录";
    }
    const rows = [
      { k: "a11y", name: "无障碍服务", ok: h.a11y && h.a11yAlive, warn: h.a11y && !h.a11yAlive, desc: h.a11y && !h.a11yAlive ? "开关已开但内核未绑定，点下方软重启" : "前后台拦截、防篡改与读屏的核心" },
      { k: "notif", name: "通知读取权", ok: h.notif, desc: "读取语音通话状态并在专注期间静音非急通知" },
      { k: "usage", name: "使用情况访问", ok: h.usage, desc: "精确统计各应用今日真实分钟数" },
      { k: "overlay", name: "悬浮窗显示", ok: h.overlay, desc: "离线倒数提醒与低打扰浮条" },
      { k: "battery", name: "忽略电池优化", ok: h.battery, desc: "防止后台守护被系统清理" },
      { k: "shizuku", name: "Shizuku 高权限", ok: h.shizuku, warn: true, desc: "一键冻结娱乐应用与固化离线自愈权" },
      { k: "a11y", name: "离线自愈权限", ok: h.secureWrite, warn: true, desc: "断网也能自动软重启无障碍服务" },
      { k: "admin", name: "防卸载保护", ok: h.deviceAdmin, warn: true, desc: "防止冲动误删应用绕过守卫" },
    ];
    $("permCenterList").innerHTML = rows.map((r) => {
      const cls = r.ok ? "ok" : r.warn ? "warn" : "bad";
      const badge = r.ok ? "已开" : "去开";
      return `<div class="perm-card"><div class="perm-info"><div class="perm-name"><span class="light-dot ${cls}" style="width:10px;height:10px;"></span><span>${r.name}</span></div><div class="perm-desc">${r.desc}</div></div><button class="mini-pill ${r.ok ? "" : "dark"}" data-perm="${r.k}">${badge}</button></div>`;
    }).join("");
    $("toggleA11yGuard").classList.toggle("on", h.a11yGuardEnabled !== false);
    $("toggleAntiTamper").classList.toggle("on", h.antiTamperEnabled !== false);
    const maint = Number(h.maintenanceRemainingSec || 0);
    const gState = h.guardianAlive ? "守护：在线" : "守护：待唤醒";
    const gExtra = h.lastFgsError ? ` · 异常:${h.lastFgsError}` : (h.lastGuardianReviveReason ? ` · ${h.lastGuardianReviveReason}` : "");
    $("a11yHealStatusLbl").textContent = `${gState}${gExtra} · ` + (maint > 0 ? `维护窗剩余 ${maint}s · ` : "") + (h.lastA11yHealStatus || "待检测");
  }

  function startFlipTicker(slot) {
    clearInterval(flipTimer);
    const update = () => {
      const remSec = Math.max(0, Math.floor(((Number(slot.endsMs || 0)) - Date.now()) / 1000));
      $("flipMin").textContent = String(Math.floor(remSec / 60)).padStart(2, "0");
      $("flipSec").textContent = String(remSec % 60).padStart(2, "0");
    };
    update();
    flipTimer = setInterval(update, 1000);
  }

  function parseAchMeta(a, mainlines) {
    const sum = String((a && a.summary) || "");
    const raw = String((a && a.rawContent) || "");
    const cleanTitle = sum.replace(/^\[[^\]]+\]\s*/, "").trim() || sum || "完成记录";
    const ms = Number((a && a.createdMs) || 0);
    const dt = ms > 0 ? new Date(ms) : null;
    const timeStr = (dt && !isNaN(dt.getTime())) ? `${String(dt.getHours()).padStart(2, "0")}:${String(dt.getMinutes()).padStart(2, "0")}` : "";
    const durMatch = raw.match(/DURATION_MIN:(\d+)/i);
    const durMin = durMatch ? Number(durMatch[1]) : 0;
    const bankMatch = raw.match(/BANK:([+-]?\d+m?)/i);
    const bankStr = bankMatch ? bankMatch[1] : "";
    let kindLabel = "实绩记录";
    if (/FULL_10M|FULL_15M|FULL_/i.test(sum)) kindLabel = "整块交付";
    else if (/MICRO_3M/i.test(sum)) kindLabel = "3m 书签";
    else if (/CONVERGE_5M/i.test(sum)) kindLabel = "5m 修补";
    else if (/AUTO_CAPTURE/i.test(sum) || a.source === "auto_capture") kindLabel = "求职抓账";
    else if (/\[汇报\]/.test(sum) || a.source === "micro_ping") kindLabel = "及时汇报";
    else if (/MEDITATION/i.test(sum)) kindLabel = "沉浸静心";
    else if (/OFFSCREEN_BRICK/i.test(sum)) kindLabel = "离屏静默";
    else if (/6题快通/.test(sum)) kindLabel = "6题快通";
    const mObj = (mainlines || []).find((m) => m.id && m.id === a.matterId);
    const cleanedLines = raw.split(/\r?\n/).map((l) => l.trim()).filter((l) => l && !/^DURATION_MIN:\d+$/i.test(l) && !/^BANK:[+-]?\d+m?$/i.test(l));
    const detailText = cleanedLines.join("\n") || "已完成并归档；当时记录内容见上方标题。";
    return { cleanTitle, timeStr, durMin, bankStr, kindLabel, matterTitle: mObj ? mObj.title : "", detailText, rawSum: sum };
  }
  function achKeyOf(a, idx) {
    return String((a && a.id) || `ach_${idx}_${(a && a.createdMs) || 0}_${String((a && a.summary) || "").slice(0, 12)}`);
  }
  function buildAchDetailInner(meta) {
    const pills = [
      `<span class="footprint-pill">${esc(meta.kindLabel)}</span>`,
      meta.durMin > 0 ? `<span class="footprint-pill">${meta.durMin}m</span>` : "",
      meta.bankStr ? `<span class="footprint-pill mint">${esc(meta.bankStr)}</span>` : "",
      meta.matterTitle ? `<span class="footprint-pill">${esc(meta.matterTitle)}</span>` : "",
    ].filter(Boolean).join("");
    return `<div class="footprint-meta-pills">${pills}</div><div class="footprint-body-text">${esc(meta.detailText)}</div>`;
  }
  function buildFootprintCardHtml(a, idx, mainlines) {
    const key = achKeyOf(a, idx);
    const isOpen = state.expandedAchIds.has(key);
    const meta = parseAchMeta(a, mainlines);
    const subParts = [`槽 ${idx + 1}`, meta.timeStr, meta.durMin > 0 ? `${meta.durMin}m` : ""].filter(Boolean).join(" · ");
    return `<div class="journey-node"><div class="footprint-card ${isOpen ? "open" : ""}" data-ach-key="${esc(key)}"><button class="footprint-head" type="button" data-toggle-ach="${esc(key)}"><img class="footprint-thumb" src="img/stamp_note.webp" alt=""/><div class="footprint-meta"><div class="footprint-sub">${esc(subParts)}</div><div class="footprint-title">${esc(meta.cleanTitle)}</div></div><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#2D9C76" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg><span class="footprint-chevron">›</span></button><div class="footprint-detail">${buildAchDetailInner(meta)}</div></div></div>`;
  }
  function buildAchDrawerRowHtml(a, idx, mainlines) {
    const key = `drw_${achKeyOf(a, idx)}`;
    const isOpen = state.expandedAchIds.has(key);
    const meta = parseAchMeta(a, mainlines);
    return `<div class="ach-exp-row ${isOpen ? "open" : ""}" data-ach-key="${esc(key)}"><button class="ach-exp-head" type="button" data-toggle-ach="${esc(key)}"><span style="flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${meta.timeStr ? `${meta.timeStr} · ` : ""}${esc(meta.cleanTitle)}</span><span class="footprint-chevron">›</span></button><div class="footprint-detail">${buildAchDetailInner(meta)}</div></div>`;
  }
  function toggleAchCard(container, key) {
    if (!key) return;
    if (state.expandedAchIds.has(key)) state.expandedAchIds.delete(key);
    else state.expandedAchIds.add(key);
    const el = container.querySelector(`[data-ach-key="${key.replace(/"/g, '\\"')}"]`);
    if (el) el.classList.toggle("open", state.expandedAchIds.has(key));
    haptic("tick");
  }
  function buildActionCardsHtml(cardsJson) {
    try {
      const cards = JSON.parse(cardsJson || "[]");
      if (Array.isArray(cards) && cards.length) {
        return `<div style="display:flex;flex-wrap:wrap;gap:6px;margin-top:8px;">` + cards.slice(0, 3).map((c, ci) => {
          const rawVal = (c.value !== undefined && c.value !== null)
            ? (typeof c.value === "object" ? JSON.stringify(c.value) : String(c.value))
            : String(c.duration_min || 10);
          return `<button class="mini-pill ${ci === 0 ? "dark" : ""}" data-card-type="${esc(c.action || "START_SLICE")}" data-card-val="${esc(rawVal)}" data-card-mid="${esc(c.matter_id || "")}">${esc(c.label || "执行")}</button>`;
        }).join("") + `</div>`;
      }
    } catch (_) {}
    return "";
  }
  function renderHomeFishZone(d) {
    const btn = $("btnSendHomeFish");
    if (btn) { btn.disabled = false; btn.textContent = "发送"; }
    const box = $("homeFishPreview");
    if (!box) return;
    const recent = (d.sessionMessages || []).slice(-2);
    if (!recent.length) {
      box.innerHTML = `<div class="chat-cues-row"><button class="mini-pill" data-home-cue="我刚想改工具">我刚想改工具</button><button class="mini-pill" data-home-cue="外出 40 分钟免看屏">外出 40m 免看屏</button><button class="mini-pill" data-home-cue="帮我排今天 3 块">排今天 3 块</button></div>`;
      return;
    }
    box.innerHTML = recent.map((m) => m.role === "user"
      ? `<div class="bubble-user">${esc(m.content)}</div>`
      : `<div class="bubble-ai">${esc(m.content)}${buildActionCardsHtml(m.actionCardsJson)}</div>`
    ).join("");
    box.scrollTop = box.scrollHeight;
  }
  function sendHomeFishMessage(rawText) {
    const t = String(rawText || "").trim();
    if (!t) return;
    const box = $("homeFishPreview");
    if (box) {
      const cues = box.querySelector(".chat-cues-row");
      if (cues) cues.remove();
      box.insertAdjacentHTML("beforeend", `<div class="bubble-user">${esc(t)}</div><div class="bubble-ai thinking">大肥鱼思考中...</div>`);
      box.scrollTop = box.scrollHeight;
    }
    const btn = $("btnSendHomeFish");
    if (btn) { btn.disabled = true; btn.textContent = "发送中"; }
    clearTimeout(chatPendingTimer);
    chatPendingTimer = setTimeout(() => { resetChatSendBtn(); if (btn) { btn.disabled = false; btn.textContent = "发送"; } }, 12000);
    if ($("inputHomeFishMsg")) $("inputHomeFishMsg").value = "";
    if (B && B.sendPartitionedChat) B.sendPartitionedChat((state.data && state.data.activeSessionId) || "", state.activeMatterId, t);
  }

  function openPlanSheet(autoRun) {
    openSheet("sheetPlan");
    if (autoRun && !lastPlanBlocks.length && B && B.runDailyPlanRound) triggerDailyPlanRound("");
  }
  function triggerDailyPlanRound(userText) {
    const btn = $("btnRunPlan");
    if ($("planDraftBox")) $("planDraftBox").textContent = userText ? "大肥鱼正在重排弹性方块..." : "大肥鱼正在按当前脑力排块...";
    if (btn) { btn.disabled = true; btn.textContent = "排块中"; }
    clearTimeout(planPendingTimer);
    planPendingTimer = setTimeout(() => { if (btn) { btn.disabled = false; btn.textContent = "生成"; } }, 12000);
    if (B && B.runDailyPlanRound) B.runDailyPlanRound(userText || "");
  }
  function resetChatSendBtn() {
    clearTimeout(chatPendingTimer);
    const btn = $("btnSendChat");
    if (btn) { btn.disabled = false; btn.textContent = "发送"; }
  }
  function sendChatMessageText(rawText) {
    const t = String(rawText || "").trim();
    if (!t) return;
    const list = $("chatMsgList");
    if (list) {
      const empty = list.querySelector(".chat-empty-wrap");
      if (empty) empty.remove();
      list.insertAdjacentHTML("beforeend", `<div class="bubble-user">${esc(t)}</div><div class="bubble-ai thinking">大肥鱼思考中...</div>`);
      list.scrollTop = list.scrollHeight;
    }
    const btn = $("btnSendChat");
    if (btn) { btn.disabled = true; btn.textContent = "发送中"; }
    clearTimeout(chatPendingTimer);
    chatPendingTimer = setTimeout(resetChatSendBtn, 12000);
    $("inputChatMsg").value = "";
    if (B && B.sendPartitionedChat) B.sendPartitionedChat((state.data && state.data.activeSessionId) || "", state.activeMatterId, t);
  }

  function renderChatDrawer(d) {
    resetChatSendBtn();
    const pk = d.parkingLot || [];
    if ($("parkingLotBar")) {
      $("parkingLotBar").classList.toggle("hidden", pk.length === 0);
      $("parkingLotBar").innerHTML = pk.length ? `<div style="font-size:11.5px;font-weight:900;color:#9A4F2F;">21:30 冲动暂存箱（${pk.length} 条）</div>` + pk.slice(0, 5).map((p) => `<div class="parking-lot-row"><span style="flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${esc(p.summary)}</span><button class="mini-pill" style="height:26px;padding:0 8px;font-size:11px;" data-pk-id="${esc(p.id)}" data-pk-act="keep">转记忆</button><button class="mini-pill" style="height:26px;padding:0 8px;font-size:11px;" data-pk-id="${esc(p.id)}" data-pk-act="discard">作废</button></div>`).join("") : "";
    }
    $("chatMatterChips").innerHTML = `<button class="mini-pill ${!state.activeMatterId ? "dark" : ""}" data-chat-mid="">通用</button>`
      + (d.mainlines || []).map((m) => `<button class="mini-pill ${state.activeMatterId === m.id ? "dark" : ""}" data-chat-mid="${esc(m.id)}">${esc(m.title)}</button>`).join("");
    const otherSessions = (d.chatSessions || []).filter((s) => s.sessionId && s.sessionId !== d.activeSessionId).slice(0, 6);
    const collapseEl = $("chatSessionCollapse");
    collapseEl.classList.toggle("hidden", otherSessions.length === 0);
    collapseEl.innerHTML = otherSessions.map((s) => `<button class="mini-pill" data-sid="${esc(s.sessionId)}">${esc((s.sessionTitle || "对话").slice(0, 8))}</button>`).join("");
    const list = $("chatMsgList");
    list.innerHTML = (d.sessionMessages || []).map((m) => {
      if (m.role === "user") return `<div class="bubble-user">${esc(m.content)}</div>`;
      return `<div class="bubble-ai">${esc(m.content)}${buildActionCardsHtml(m.actionCardsJson)}</div>`;
    }).join("") || `<div class="chat-empty-wrap">按事务隔离，新建不带旧历史<div class="chat-cues-row"><button class="mini-pill" data-chat-cue="我刚想改工具">我刚想改工具</button><button class="mini-pill" data-chat-cue="外出 40 分钟免看屏">外出 40m 免看屏</button><button class="mini-pill" data-chat-cue="帮我排今天 3 块">排今天 3 块</button></div></div>`;
    if ($("sheetChat") && $("sheetChat").classList.contains("open") && (d.sessionMessages || []).length) list.scrollTop = list.scrollHeight;
  }

  // Meditation engine (60fps smooth ring + Kotlin synthesized singing bowl + haptics)
  function fmtMmSs(sec) {
    const s = Math.max(0, Math.ceil(sec));
    return `${String(Math.floor(s / 60)).padStart(2, "0")}:${String(s % 60).padStart(2, "0")}`;
  }
  function syncMedPrimaryLabel() {
    const btn = $("btnMedPrimaryAction");
    if (!btn) return;
    if (state.medRunning) btn.textContent = "结束练习";
    else btn.textContent = state.medMode === "free" ? "开始自由练习" : "开始沉浸静心";
  }
  function stopMeditation(completed) {
    cancelAnimationFrame(medRaf);
    state.medRunning = false;
    syncMedPrimaryLabel();
    try { B && B.setKeepScreenOn && B.setKeepScreenOn(false); } catch (_) {}
    if (completed) {
      $("breathPhaseLbl").textContent = "状态已就位";
      $("breathClockLbl").textContent = "00:00";
      $("breathHalo").style.transform = "scale(1.0)";
      $("btnMedDoneRun15").classList.remove("hidden");
      try { B && B.playMeditationCue && B.playMeditationCue("finish", state.medSound, state.medHaptic); } catch (_) {}
      try { B && B.recordMeditationDone && B.recordMeditationDone(state.medDurationSec, MED_PRESETS[state.medPreset].name); } catch (_) {}
    }
  }
  function startMeditation() {
    state.medRunning = true;
    medStartAt = performance.now();
    medLastPhaseKey = "";
    syncMedPrimaryLabel();
    $("btnMedDoneRun15").classList.add("hidden");
    try { B && B.setKeepScreenOn && B.setKeepScreenOn(true); } catch (_) {}
    try { B && B.playMeditationCue && B.playMeditationCue("start", state.medSound, state.medHaptic); } catch (_) {}
    const preset = MED_PRESETS[state.medPreset] || MED_PRESETS.box;
    const cycleSec = preset.phases.reduce((sum, p) => sum + p[1], 0);
    const totalCirc = 678.6;
    const tick = (now) => {
      if (!state.medRunning) return;
      const elapsed = (now - medStartAt) / 1000;
      const rem = state.medDurationSec - elapsed;
      if (rem <= 0) { stopMeditation(true); return; }
      $("breathClockLbl").textContent = fmtMmSs(rem);
      $("breathProgressArc").setAttribute("stroke-dashoffset", (totalCirc * (1 - elapsed / state.medDurationSec)).toFixed(1));
      let t = elapsed % cycleSec;
      let chosen = preset.phases[0];
      for (const p of preset.phases) { if (t < p[1]) { chosen = p; break; } t -= p[1]; }
      const phaseKey = `${Math.floor(elapsed / cycleSec)}_${chosen[0]}`;
      if (phaseKey !== medLastPhaseKey) {
        medLastPhaseKey = phaseKey;
        $("breathPhaseLbl").textContent = chosen[0];
        $("breathHalo").style.transform = `scale(${chosen[2]})`;
        const cueKind = chosen[0].includes("吸") ? "inhale" : chosen[0].includes("呼") ? "exhale" : "hold";
        try { B && B.playMeditationCue && B.playMeditationCue(cueKind, state.medSound, state.medHaptic); } catch (_) {}
      }
      medRaf = requestAnimationFrame(tick);
    };
    medRaf = requestAnimationFrame(tick);
  }

  // Global Fuzzy Search
  function highlightTerms(text, terms) {
    let out = esc(text);
    (terms || []).filter((t) => t && t.length >= 1).slice(0, 4).forEach((t) => {
      const re = new RegExp(`(${esc(t).replace(/[.*+?^${}()|[\]\\]/g, "\\$&")})`, "ig");
      out = out.replace(re, `<mark class="search-mark">$1</mark>`);
    });
    return out;
  }
  function runFuzzySearch() {
    const q = ($("inputGlobalSearch").value || "").trim();
    try {
      const raw = B ? B.globalFuzzySearchJson(q, state.searchCat) : "[]";
      const hits = JSON.parse(raw || "[]");
      $("searchResultsList").innerHTML = hits.map((h) =>
        `<button class="search-hit" data-rt="${esc(h.routeType)}" data-rtg="${esc(h.routeTarget)}"><div class="search-hit-head"><strong style="font-size:14px;">${highlightTerms(h.title, h.matchedTerms)}</strong><span class="search-cat">${CAT_LABEL[h.category] || h.category}</span></div><div style="font-size:12px;color:var(--ink-3);font-weight:700;">${highlightTerms(String(h.snippet || "").slice(0, 68), h.matchedTerms)}</div></button>`
      ).join("") || `<div style="text-align:center;color:var(--ink-3);padding:28px;font-weight:800;">未找到匹配内容</div>`;
    } catch (_) {}
  }

  function shiftMonth(ym, delta) {
    const [y, m] = ym.split("-").map(Number);
    const d = new Date(y, m - 1 + delta, 1);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
  }
  function openCalendar(ymOverride) {
    openSheet("sheetCalendar");
    const ym = ymOverride || state.calYearMonth || (state.data && state.data.todayKey ? state.data.todayKey.slice(0, 7) : "2026-12");
    state.calYearMonth = ym;
    try {
      const cal = JSON.parse((B && B.getCalendarMonthJson(ym)) || "{}");
      const outYm = cal.yearMonth || ym;
      $("calMonthTitle").textContent = `${Number(outYm.slice(0, 4))}年${Number(outYm.slice(5, 7))}月`;
      const realMin = Number(cal.totalRealMinutes || 0);
      $("calMonthHours").textContent = realMin >= 60 ? `${Math.floor(realMin / 60)}h ${realMin % 60}m` : `${realMin}m`;
      $("calStreakPill").textContent = `连胜 ${cal.streakDays || 0}天`;
      $("calQualPill").textContent = `达标 ${cal.qualifiedDays || 0}日`;
      const empties = Array(cal.firstDowOffset || 0).fill(`<div class="pebble empty"></div>`).join("");
      const cells = (cal.days || []).map((day) => `<button class="${["pebble", day.level > 0 ? `lv${day.level}` : "", day.isToday ? "today" : "", day.hasDiary ? "diary" : ""].filter(Boolean).join(" ")}" data-dk="${esc(day.dayKey)}">${day.day}</button>`).join("");
      $("pebbleGrid").innerHTML = empties + cells;
    } catch (_) {}
  }
  function showDayDetail(dayKey) {
    try {
      const detail = JSON.parse((B && B.getDayDetailJson(dayKey)) || "{}");
      $("dayDetailBox").classList.remove("hidden");
      $("dayDetailTitle").textContent = `${dayKey} 档案${detail.syncState === "SYNCED" ? " · 已同步" : ""}`;
      if (detail.diaryThumb) { $("dayDetailImg").src = detail.diaryThumb; $("dayDetailImg").classList.remove("hidden"); } else $("dayDetailImg").classList.add("hidden");
      $("dayDetailText").textContent = detail.hasDiary ? detail.diaryText : "当日无独立日记";
      const mainlines = (state.data && state.data.mainlines) || [];
      $("dayDetailItems").innerHTML = (detail.items || []).slice(0, 12).map((it, idx) => buildAchDrawerRowHtml(it, idx, mainlines)).join("");
    } catch (_) {}
  }

  function triggerStartClick() {
    const mid = state.activeMatterId || "";
    const dur = state.durationMin;
    try {
      const info = JSON.parse((B && B.checkThreeBallBrake(mid, dur)) || '{"required":false}');
      if (info.required && info.card) {
        $("brakeDiceCode").textContent = info.card.diceCode || "M4";
        $("brakeDiceName").textContent = "起手三问 · 锁定实物";
        $("brakeQuestion").textContent = info.card.question || "";
        $("inputBrakeAnswer").value = "";
        $("brakeQuickReplies").innerHTML = (info.card.quickReplies || []).map((q) => `<button class="mini-pill" data-qrep="${esc(q)}">${esc(q.slice(0, 16))}</button>`).join("");
        $("brakeClarityRow").innerHTML = (info.card.clarityOptions || []).map((c, idx) => `<button class="mini-pill" data-clarity="${idx}">${esc(c)}</button>`).join("");
        openSheet("sheetBrake");
        return;
      }
    } catch (_) {}
    commitStartSlice(dur);
  }
  function commitStartSlice(durOverride) {
    const dur = durOverride || state.durationMin;
    const d = state.data || {};
    const m = (d.mainlines || []).find((x) => x.id === state.activeMatterId) || (d.mainlines || [])[0] || {};
    closeSheet("sheetBrake");
    if (B) B.startSliceWithPosture(m.id || "", m.title || "找工作", dur, POSTURES[state.postureIdx].code, dur >= 10 ? "FULL_10M" : "MICRO_3M", m.boundPkg || "");
    haptic("stamp");
  }

  function openAppsSheet(filterTier) {
    state.appsFilterTier = filterTier || "NONE";
    state.appsOnlyTier = true;
    $("appsSheetTitle").textContent = filterTier === "STUDY" ? "学习白名单" : filterTier === "HYBRID" ? "滑坡灰区" : filterTier === "BLACK" ? "娱乐黑名单" : "应用分级";
    openSheet("sheetApps");
    try { state.appsCache = JSON.parse((B && B.listInstalledAppsJson()) || "[]"); } catch (_) { state.appsCache = []; }
    updateAppsFilterTabCounts();
    renderAppsList($("inputAppSearch").value || "");
  }
  function updateAppsFilterTabCounts() {
    const un = state.appsCache.filter((a) => a.tier === "NONE").length;
    if ($("tabAppsUnclassified")) $("tabAppsUnclassified").textContent = `未分类(${un})`;
    document.querySelectorAll("#appsFilterTabs [data-atab]").forEach((b) => b.classList.toggle("active", b.dataset.atab === state.appsFilterTier));
  }
  function renderAppsList(q) {
    const kw = (q || "").trim().toLowerCase();
    const rows = state.appsCache.filter((a) => {
      const hitKw = !kw || a.label.toLowerCase().includes(kw) || a.pkg.toLowerCase().includes(kw);
      if (kw) return hitKw;
      return state.appsFilterTier === "ALL" || a.tier === state.appsFilterTier;
    });
    const meta = $("appsSearchMeta");
    if (meta) {
      meta.innerHTML = kw
        ? `<span>跨全部分类匹配 ${rows.length} 项</span><button class="mini-pill" id="btnClearAppSearch" style="height:24px;padding:0 10px;font-size:11px;">清除</button>`
        : `<span>当前栏共 ${rows.length} 项 · 未分类默认落灰区</span>`;
    }
    $("appsList").innerHTML = rows.map((a) => `<div class="ledger-row" style="gap:8px;"><span style="flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${esc(a.label)}</span><div style="display:flex;gap:4px;">${[["STUDY", "白"], ["GENTLE", "免"], ["HYBRID", "灰"], ["BLACK", "黑"]].map(([t, l]) => `<button class="mini-pill ${a.tier === t ? "dark" : ""}" data-app-pkg="${esc(a.pkg)}" data-app-tier="${t}">${l}</button>`).join("")}</div></div>`).join("") || `<div style="text-align:center;padding:24px;color:var(--ink-3);font-weight:700;">本栏暂无应用，切换顶部筛选或直接搜索</div>`;
  }

  function openMatterDetail(mid) {
    state.detailMatterId = mid;
    const m = ((state.data && state.data.mainlines) || []).find((x) => x.id === mid) || {};
    $("p05Title").textContent = m.title || "主线详情";
    const dos = m.dossier || {};
    $("inputP05Goal").value = dos.goal || "";
    $("inputP05Redline").value = dos.redline || "";
    $("inputP05Steps").value = (m.ladder || []).map((s) => s.title).join("\n");
    openSheet("sheetP05");
    try {
      const det = JSON.parse((B && B.getMatterDetailJson(mid)) || "{}");
      $("p05Timeline").innerHTML = (det.fragments || []).map((f) => `<div class="ledger-row" style="gap:8px;"><span style="flex:1;font-size:13px;">${esc(f.summary)}</span><button class="mini-pill" data-del-frag="${esc(f.id)}">删</button></div>`).join("") || `<div class="ledger-row" style="color:var(--ink-3);">暂无线索</div>`;
    } catch (_) {}
  }

  function loadQuiz(track) {
    try {
      const t = track || state.quizTrack || "ALL";
      state.quizTrack = t;
      document.querySelectorAll("#quizTrackPills [data-qtrack]").forEach((b) => b.classList.toggle("dark", b.dataset.qtrack === t));
      state.quizDeck = JSON.parse((B && B.getQuizDeckByTrackJson ? B.getQuizDeckByTrackJson(t) : (B ? B.getQuizDeckJson() : "[]")) || "[]");
      state.quizIdx = 0; state.quizSolved = 0; state.quizWrong = 0; state.quizWrongStems = [];
      $("quizResultBanner").classList.add("hidden");
      renderQuizCard();
    } catch (_) {}
  }
  function renderQuizCard() {
    const q = state.quizDeck[state.quizIdx];
    const ex = $("quizExplain"); if (ex) { ex.textContent = ""; ex.classList.add("hidden"); }
    if (!q) { $("quizBody").innerHTML = `<div style="text-align:center;padding:24px;color:var(--ink-3);font-weight:700;">本组已完成</div>`; return; }
    const opts = Array.isArray(q.options) ? q.options : [];
    $("quizBody").innerHTML = `<div style="font-size:12px;font-weight:800;color:var(--ink-3);margin-bottom:4px;">${state.quizIdx + 1}/${Math.min(6, state.quizDeck.length)} · ${esc(q.topic || "")}</div><div style="font-size:16px;font-weight:900;line-height:1.45;margin-bottom:10px;">${esc(q.stem)}</div><div style="display:flex;flex-direction:column;gap:8px;">${opts.map((o, idx) => `<button class="btn-pill-soft" style="text-align:left;" data-qidx="${idx}">${esc(o)}</button>`).join("")}</div>`;
  }
  function renderFsrs() {
    try {
      const list = JSON.parse((B && B.getDueFsrsJson()) || "[]");
      $("fsrsBody").innerHTML = list.map((f) => `<div class="stack-card" style="margin-bottom:10px;"><div style="font-size:16px;font-weight:900;margin-bottom:10px;">${esc(f.summary)}</div><div style="display:flex;gap:6px;">${[["again", "重来"], ["hard", "困难"], ["good", "掌握"], ["easy", "秒答"]].map(([r, l]) => `<button class="mini-pill ${r === "good" ? "dark" : ""}" data-fsrs-id="${esc(f.id)}" data-fsrs-r="${r}" style="flex:1;">${l}</button>`).join("")}</div></div>`).join("") || `<div style="text-align:center;padding:28px;color:var(--ink-3);font-weight:700;">今日无到期卡片</div>`;
    } catch (_) {}
  }

  function openRedeemSheet() {
    openSheet("sheetRedeem");
    const d = state.data || {};
    const eb = d.entBudget || { bankMin: d.breakBankMin || 0, bankMax: 240, singleGateMaxMin: 15, isRelaxed: false, rateLabel: "学习时段 1.5:1", usedTodayMin: 0, dailyCapMin: 180, highDopamineUsedMin: 0, highDopamineCapMin: 90 };
    if ($("redeemBankTitle")) $("redeemBankTitle").textContent = `时间银行 ${eb.bankMin}/${eb.bankMax}m`;
    if ($("redeemRatePill")) $("redeemRatePill").textContent = eb.rateLabel;
    if ($("resWinVal")) $("resWinVal").textContent = `${eb.usedTodayMin || 0} / ${eb.windowCapMin !== undefined ? eb.windowCapMin : eb.dailyCapMin}m`;
    if ($("resWinFill")) $("resWinFill").style.width = `${Math.min(100, Math.round((eb.usedTodayMin || 0) * 100 / Math.max(1, eb.windowCapMin !== undefined ? eb.windowCapMin : 15)))}%`;
    if ($("resTotalVal")) $("resTotalVal").textContent = `${eb.usedTodayMin} / ${eb.dailyCapMin}m`;
    if ($("resTotalFill")) $("resTotalFill").style.width = `${Math.min(100, Math.round((eb.usedTodayMin || 0) * 100 / Math.max(1, eb.dailyCapMin || 180)))}%`;
    if ($("resHdVal")) $("resHdVal").textContent = `${eb.highDopamineUsedMin || 0} / ${eb.highDopamineCapMin || 90}m`;
    if ($("resHdFill")) $("resHdFill").style.width = `${Math.min(100, Math.round((eb.highDopamineUsedMin || 0) * 100 / Math.max(1, eb.highDopamineCapMin || 90)))}%`;
    $("redeemRateHint").textContent = `当前单次闸门 ≤${eb.singleGateMaxMin}m · 选择要临时放行的单个应用`;
    const o1 = eb.isRelaxed ? 15 : 5, o2 = eb.isRelaxed ? 35 : 15;
    try {
      const list = JSON.parse((B && B.listRedeemableAppsJson()) || "[]");
      $("redeemAppsList").innerHTML = list.map((a) => {
        const a1 = a.highDopamine ? 5 : o1, a2 = a.highDopamine ? 15 : o2;
        const tag = a.highDopamine ? `<span class="hd-tag">短视频</span>` : "";
        return `<div class="ledger-row" style="gap:8px;"><span style="display:flex;align-items:center;gap:6px;flex:1;min-width:0;"><span style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${esc(a.label)}</span>${tag}</span><button class="mini-pill dark" data-redeem-pkg="${esc(a.pkg)}" data-redeem-min="${a1}">${a1}m</button><button class="mini-pill" data-redeem-pkg="${esc(a.pkg)}" data-redeem-min="${a2}">${a2}m</button></div>`;
      }).join("") || `<div style="text-align:center;padding:24px;color:var(--ink-3);font-weight:700;">暂无可兑换应用</div>`;
    } catch (_) {}
  }

  function switchP07Tab(vt) {
    const idx = vt === "quiz" ? 1 : vt === "fsrs" ? 2 : 0;
    $("p07SegThumb").style.transform = `translateX(${idx * 100}%)`;
    document.querySelectorAll("[data-vtab]").forEach((b) => { b.classList.toggle("active", b.dataset.vtab === vt); b.style.color = b.dataset.vtab === vt ? "var(--ink-1)" : "rgba(255,255,255,.9)"; });
    $("vtabBoss").classList.toggle("hidden", vt !== "boss");
    $("vtabQuiz").classList.toggle("hidden", vt !== "quiz");
    $("vtabFsrs").classList.toggle("hidden", vt !== "fsrs");
    if (vt === "quiz") loadQuiz();
    if (vt === "fsrs") renderFsrs();
  }

  function bindEvents() {
    document.querySelectorAll(".dock-tab").forEach((b) => b.addEventListener("click", () => switchTab(b.dataset.tab)));
    document.querySelectorAll("[data-close]").forEach((b) => b.addEventListener("click", () => closeSheet(b.dataset.close)));
    document.querySelectorAll(".sheet-backdrop").forEach((s) => s.addEventListener("click", (e) => {
      if (e.target === s) { if (s.id === "sheetMeditate") stopMeditation(false); closeSheet(s.id); }
    }));

    // Collapsible accordions
    document.querySelectorAll("[data-acc]").forEach((btn) => btn.addEventListener("click", () => {
      const target = $(btn.dataset.acc);
      if (!target) return;
      const inEngine = target.closest("#sheetEngine");
      if (inEngine) {
        const wasOpen = target.classList.contains("open");
        inEngine.querySelectorAll(".acc-item").forEach((el) => el.classList.remove("open"));
        if (!wasOpen) target.classList.add("open");
      } else {
        target.classList.toggle("open");
      }
      haptic("tick");
    }));

    // Tab 1 actions
    $("btnCycleSlotTier").addEventListener("click", () => {
      const cur = Number((state.data && state.data.journeyQuota && state.data.journeyQuota.targetSlots) || 6);
      const next = cur <= 3 ? 6 : cur <= 6 ? 8 : 3;
      B && B.setDailySlotTarget && B.setDailySlotTarget(next);
    });
    document.addEventListener("click", (e) => {
      const dis = e.target.closest('[data-dismissible="1"]');
      if (dis) { dis.classList.add("hidden"); haptic("tick"); }
    });
    if ($("btnL0StatusDone")) $("btnL0StatusDone").addEventListener("click", () => {
      const rem = Math.max(1, Math.ceil(((state.data && state.data.vitality && state.data.vitality.l0RemainingSec) || 0) / 60));
      toast(`L0 无罪恢复中 · 剩 ${rem} 分钟，到期自动回暖`);
    });
    if ($("btnVitalMental")) $("btnVitalMental").addEventListener("click", () => {
      const vit = (state.data && state.data.vitality) || {};
      const recMin = Number(vit.defaultSliceMin || 15);
      setDuration(recMin, true);
      toast(`脑力 ${vit.mentalEnergy || 90} · 已同步 ${vit.bandLabel || "常态"} ${recMin}m 切片`);
    });
    if ($("btnVitalBody")) $("btnVitalBody").addEventListener("click", () => {
      const vit = (state.data && state.data.vitality) || {};
      toast(`活力 ${vit.bodyVitality || 90} · 连续亮屏 35m 自动护眼静心`);
    });
    ["btnOpenSearch", "btnOpenSearchP02", "btnOpenSearchP03"].forEach((id) => $(id).addEventListener("click", () => {
      openSheet("sheetSearch");
      setTimeout(() => { $("inputGlobalSearch").focus(); runFuzzySearch(); }, 80);
    }));
    $("btnOpenMeditate").addEventListener("click", () => { $("breathClockLbl").textContent = fmtMmSs(state.medDurationSec); openSheet("sheetMeditate"); });
    $("btnMeditateInline").addEventListener("click", () => { state.medDurationSec = 120; $("breathClockLbl").textContent = "02:00"; openSheet("sheetMeditate"); });
    $("btnOpenCalendar").addEventListener("click", () => openCalendar());
    $("btnQuickLive").addEventListener("click", () => B && B.launchLiveWithModality("DESK_PEN"));
    $("btnGoPermsFromHome").addEventListener("click", () => openSheet("sheetPerms"));
    $("btnStartChargeRest").addEventListener("click", () => B && B.triggerOffscreenBrickNow(20));
    $("btnHarvestStep").addEventListener("click", () => B && B.applyGeminiHarvest("step"));
    $("btnHarvestFrag").addEventListener("click", () => B && B.applyGeminiHarvest("memory"));
    $("btnHarvestDismiss").addEventListener("click", () => B && B.applyGeminiHarvest("dismiss"));
    if ($("btnOpenBigFishChat")) $("btnOpenBigFishChat").addEventListener("click", () => openSheet("sheetChat"));
    if ($("btnSendHomeFish")) $("btnSendHomeFish").addEventListener("click", () => sendHomeFishMessage($("inputHomeFishMsg").value));
    if ($("inputHomeFishMsg")) $("inputHomeFishMsg").addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); sendHomeFishMessage($("inputHomeFishMsg").value); } });
    if ($("homeFishPreview")) $("homeFishPreview").addEventListener("click", (e) => {
      const cue = e.target.closest("[data-home-cue]");
      if (cue) { sendHomeFishMessage(cue.dataset.homeCue); return; }
      const b = e.target.closest("[data-card-type]");
      if (b && B && B.executeChatActionCard) B.executeChatActionCard(b.dataset.cardType, String(b.dataset.cardVal || ""), b.dataset.cardMid || "");
    });
    if ($("journeyDoneList")) $("journeyDoneList").addEventListener("click", (e) => {
      const b = e.target.closest("[data-toggle-ach]");
      if (b) toggleAchCard($("journeyDoneList"), b.dataset.toggleAch);
    });
    if ($("achieveDrawer")) $("achieveDrawer").addEventListener("click", (e) => {
      const b = e.target.closest("[data-toggle-ach]");
      if (b) toggleAchCard($("achieveDrawer"), b.dataset.toggleAch);
    });
    if ($("dayDetailItems")) $("dayDetailItems").addEventListener("click", (e) => {
      const b = e.target.closest("[data-toggle-ach]");
      if (b) toggleAchCard($("dayDetailItems"), b.dataset.toggleAch);
    });
    if ($("btnOpenPlanFromP02")) $("btnOpenPlanFromP02").addEventListener("click", () => openPlanSheet(true));
    if ($("parkingLotBar")) $("parkingLotBar").addEventListener("click", (e) => { const b = e.target.closest("[data-pk-id]"); if (b && B && B.resolveParkingLotItem) B.resolveParkingLotItem(b.dataset.pkId, b.dataset.pkAct); });
    if ($("planSlicesBox")) $("planSlicesBox").addEventListener("click", (e) => {
      const b = e.target.closest("[data-pb-act]"); if (!b) return;
      const blk = lastPlanBlocks[Number(b.dataset.pbIdx || 0)]; if (!blk) return;
      const act = b.dataset.pbAct;
      if (act === "add" && B && B.applyPlanBlocksToMainline) B.applyPlanBlocksToMainline(JSON.stringify([blk]), false);
      else if (act === "run") { closeSheet("sheetPlan"); if (B) B.startSliceWithPosture(state.activeMatterId || "", blk.title || "找工作", Number(blk.duration_min || blk.durationMin || 15), blk.posture || "LIVE_DESK", Number(blk.duration_min || 15) >= 10 ? "FULL_10M" : "MICRO_3M", ""); }
      else if (act === "gemini" && B && B.launchBlockIntoGemini) B.launchBlockIntoGemini(blk.title || "", blk.next_step || blk.nextStep || "");
    });
    if ($("btnApplyAllPlanBlocks")) $("btnApplyAllPlanBlocks").addEventListener("click", () => {
      if (lastPlanBlocks.length && B && B.applyPlanBlocksToMainline) { B.applyPlanBlocksToMainline(JSON.stringify(lastPlanBlocks), false); closeSheet("sheetPlan"); }
    });
    $("btnToggleDialDrawer").addEventListener("click", () => { $("dialDrawerWrap").classList.toggle("hidden"); haptic("tick"); });
    $("btnCyclePosture").addEventListener("click", () => { state.postureIdx = (state.postureIdx + 1) % POSTURES.length; $("btnCyclePosture").textContent = POSTURES[state.postureIdx].label; haptic("tick"); });
    $("btnStartSlice").addEventListener("click", triggerStartClick);
    $("btnToggleStuck").addEventListener("click", () => { $("stuckMorphRow").classList.toggle("hidden"); haptic("tick"); });
    $("stuckMorphRow").addEventListener("click", (e) => {
      const b = e.target.closest("[data-morph]");
      if (b) B && B.morphStuckAction && B.morphStuckAction(state.activeMatterId, b.dataset.morph);
    });
    $("btnRewardTicket").addEventListener("click", openRedeemSheet);
    $("btnToggleWaiting").addEventListener("click", () => $("journeyWaitingList").classList.toggle("hidden"));

    // Orbital wheel
    $("btnOpenWheel").addEventListener("click", openWheel);
    $("btnCloseWheel").addEventListener("click", closeWheel);
    $("sheetWheel").addEventListener("click", (e) => {
      if (e.target === $("sheetWheel")) { closeWheel(); return; }
      const n = e.target.closest(".orbit-node");
      if (!n) return;
      closeWheel();
      const act = n.dataset.act;
      if (act === "quiz") { openSheet("sheetP07"); switchP07Tab("quiz"); }
      else if (act === "fsrs") { openSheet("sheetP07"); switchP07Tab("fsrs"); }
      else if (act === "meditate") { $("breathClockLbl").textContent = fmtMmSs(state.medDurationSec); openSheet("sheetMeditate"); }
      else if (act === "plan") openPlanSheet(true);
      else if (act === "chat") openSheet("sheetChat");
      else if (act === "live") B && B.launchLiveWithModality("DESK_PEN");
    });

    // Focus overlay
    $("btnMicroSave").addEventListener("click", () => openSheet("sheetMicroSave"));
    $("btnConfirmMicroSave").addEventListener("click", () => {
      const bm = ($("inputMicroBookmark").value || "").trim();
      if (bm.length < 3) { toast("停手书签至少 3 个字"); return; }
      B && B.saveMicro3mBookmark(bm);
      $("inputMicroBookmark").value = "";
      closeSheet("sheetMicroSave");
    });
    $("btnOpenBoundApp").addEventListener("click", () => B && B.openBoundApp(""));
    $("btnOpenVerifyFromP04").addEventListener("click", () => { openSheet("sheetP07"); switchP07Tab("boss"); });
    $("btnAbortSlice").addEventListener("click", () => B && B.abortSlice("用户主动退出"));

    // Tab 2: Mainline actions
    $("btnAddMatter").addEventListener("click", () => {
      try {
        const apps = JSON.parse((B && B.listInstalledAppsJson()) || "[]");
        $("inputMatterBoundPkg").innerHTML = `<option value="">不绑定目标 App</option>` + apps.map((a) => `<option value="${esc(a.pkg)}">${esc(a.label)}</option>`).join("");
      } catch (_) {}
      openSheet("sheetForm");
    });
    $("btnSaveMatter").addEventListener("click", () => {
      const title = $("inputMatterTitle").value.trim();
      if (!title) { toast("请输入主线名"); return; }
      const res = JSON.parse((B && B.saveMatter(JSON.stringify({ lane: "MAINLINE", title, stage: $("inputMatterStage").value.trim(), nextStep: $("inputMatterNext").value.trim(), boundPkg: $("inputMatterBoundPkg").value }))) || "{}");
      if (!res.ok) toast(res.message || "最多 3 条主线");
      else { closeSheet("sheetForm"); $("inputMatterTitle").value = ""; $("inputMatterStage").value = ""; $("inputMatterNext").value = ""; }
    });
    $("mainlineList").addEventListener("click", (e) => {
      const run = e.target.closest("[data-mrun]"); if (run) { state.activeMatterId = run.dataset.mrun; triggerStartClick(); return; }
      const gem = e.target.closest("[data-mgem]"); if (gem) { B && B.exportMatterToGemini(gem.dataset.mgem); return; }
      const chat = e.target.closest("[data-mchat]"); if (chat) { state.activeMatterId = chat.dataset.mchat; openSheet("sheetChat"); return; }
      const adv = e.target.closest("[data-madv]"); if (adv) { B && B.advanceMatterReadyStep(adv.dataset.madv); return; }
      const det = e.target.closest("[data-mdet],[data-detail-mid]"); if (det) openMatterDetail(det.dataset.mdet || det.dataset.detailMid);
    });
    $("btnToggleUsageDetail").addEventListener("click", () => $("usageDetailDrawer").classList.toggle("hidden"));
    $("btnToggleChores").addEventListener("click", () => { $("choreDrawer").classList.toggle("hidden"); $("achieveDrawer").classList.add("hidden"); });
    $("btnToggleAchieve").addEventListener("click", () => { $("achieveDrawer").classList.toggle("hidden"); $("choreDrawer").classList.add("hidden"); });
    $("btnQuickChoreAdd").addEventListener("click", () => { const v = $("inputQuickChore").value.trim(); if (!v) return; B && B.quickAddChore(v); $("inputQuickChore").value = ""; });
    $("inputQuickChore").addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); $("btnQuickChoreAdd").click(); } });
    $("choreListMini").addEventListener("click", (e) => { const b = e.target.closest("[data-done-chore]"); if (b) B && B.completeMatter(b.dataset.doneChore); });
    $("btnOpenP06").addEventListener("click", () => {
      $("p06List").innerHTML = ((state.data && state.data.chores) || []).map((c) => `<div class="ledger-row"><span>${esc(c.title)}</span><button class="mini-pill dark" data-p06-done="${esc(c.id)}">清空</button></div>`).join("") || `<div style="text-align:center;color:var(--ink-3);padding:20px;">杂事已清空</div>`;
      openSheet("sheetP06");
    });
    $("p06List").addEventListener("click", (e) => { const b = e.target.closest("[data-p06-done]"); if (b) { B && B.completeMatter(b.dataset.p06Done); b.closest(".ledger-row").remove(); } });

    // Tab 3: Guard
    $("btnOpenPermsBar").addEventListener("click", () => openSheet("sheetPerms"));
    $("btnOpenPermsFromEngine").addEventListener("click", () => openSheet("sheetPerms"));
    $("btnOpenEngineAi").addEventListener("click", () => openEngineAtFold("foldAi"));
    $("btnOpenEngineGuard").addEventListener("click", () => openEngineAtFold("foldGuard"));
    $("btnOpenEngineSys").addEventListener("click", () => openEngineAtFold("foldSys"));
    $("btnDayModeChip").addEventListener("click", () => {
      const cur = (state.data && state.data.dayModeOverride) || "auto_calendar";
      const next = cur === "auto_calendar" ? "force_workday" : cur === "force_workday" ? "force_weekend" : "auto_calendar";
      B && B.setDayModeOverride(next);
    });
    $("btnQuickRedeem").addEventListener("click", openRedeemSheet);
    $("redeemAppsList").addEventListener("click", (e) => { const b = e.target.closest("[data-redeem-pkg]"); if (b) { B && B.redeemAppPass(b.dataset.redeemPkg, Number(b.dataset.redeemMin || 5)); closeSheet("sheetRedeem"); } });
    document.querySelectorAll(".seg-btn[data-mode]").forEach((b) => b.addEventListener("click", () => B && B.setTimeModality(b.dataset.mode)));
    [["kcFreeze", "freeze"], ["kcBreath8s", "breath8s"], ["kcTamper", "antitamper"], ["kcBrick", "brick"]].forEach(([id, key]) => {
      $(id).addEventListener("click", () => { const on = !$(id).classList.contains("on"); B && B.toggleQuickKeycap(key, on); haptic("tap"); });
    });
    $("toggleFreeze").addEventListener("click", () => B && B.toggleFreeze(!$("toggleFreeze").classList.contains("on")));
    $("btnOpenWhiteApps").addEventListener("click", () => openAppsSheet("STUDY"));
    $("btnOpenGreyApps").addEventListener("click", () => openAppsSheet("HYBRID"));
    $("btnOpenBlackApps").addEventListener("click", () => openAppsSheet("BLACK"));
    $("btnOpenCoreMemory").addEventListener("click", () => {
      const cm = (state.data && state.data.coreMemory) || { human: [], goal: [], patterns: [], totalLines: 0 };
      $("inputMemHuman").value = (cm.human || []).join("\n");
      $("inputMemGoal").value = (cm.goal || []).join("\n");
      $("inputMemPatterns").value = (cm.patterns || []).join("\n");
      $("coreMemCountBadge").textContent = `${cm.totalLines || 0}/30 行`;
      openSheet("sheetCoreMemory");
    });
    $("btnSaveCoreMemory").addEventListener("click", () => {
      B && B.saveCoreMemoryBlock($("inputMemHuman").value, $("inputMemGoal").value, $("inputMemPatterns").value);
      closeSheet("sheetCoreMemory");
    });

    // Permissions center actions
    $("btnShizukuGrantAll").addEventListener("click", () => { toast("正在通过 Shizuku 执行提权与开启..."); B && B.grantAllPermissionsViaShizuku(); });
    $("btnSoftRestartA11y").addEventListener("click", () => { toast("正在软重启无障碍..."); B && B.softRestartA11yNow(); });
    $("btnMaintWin3m").addEventListener("click", () => B && B.openMaintenanceWindow3m());
    $("toggleA11yGuard").addEventListener("click", () => B && B.setA11yGuardEnabled(!$("toggleA11yGuard").classList.contains("on")));
    $("toggleAntiTamper").addEventListener("click", () => B && B.setSettingsAntiTamper(!$("toggleAntiTamper").classList.contains("on")));
    $("permCenterList").addEventListener("click", (e) => { const b = e.target.closest("[data-perm]"); if (b) B && B.openPermissionSetting(b.dataset.perm); });
    $("permGrid").addEventListener("click", (e) => { const b = e.target.closest("[data-perm]"); if (b) B && B.openPermissionSetting(b.dataset.perm); });

    // Meditation events
    $("btnCloseMeditate").addEventListener("click", () => { stopMeditation(false); closeSheet("sheetMeditate"); });
    $("medPresetPills").addEventListener("click", (e) => {
      const b = e.target.closest("[data-mp]"); if (!b) return;
      state.medPreset = b.dataset.mp;
      document.querySelectorAll("#medPresetPills [data-mp]").forEach((x) => x.classList.toggle("dark", x.dataset.mp === state.medPreset));
    });
    $("medDurPills").addEventListener("click", (e) => {
      const b = e.target.closest("[data-md]"); if (!b) return;
      state.medDurationSec = Number(b.dataset.md || 120);
      $("breathClockLbl").textContent = fmtMmSs(state.medDurationSec);
      document.querySelectorAll("#medDurPills [data-md]").forEach((x) => x.classList.toggle("dark", Number(x.dataset.md) === state.medDurationSec));
    });
    $("btnMedSound").addEventListener("click", () => {
      state.medSound = !state.medSound;
      $("btnMedSound").textContent = `钵声：${state.medSound ? "开" : "关"}`;
      $("btnMedSound").classList.toggle("dark", state.medSound);
      B && B.setMeditationPrefs(state.medSound, state.medHaptic);
    });
    $("btnMedHaptic").addEventListener("click", () => {
      state.medHaptic = !state.medHaptic;
      $("btnMedHaptic").textContent = `震动：${state.medHaptic ? "开" : "关"}`;
      $("btnMedHaptic").classList.toggle("dark", state.medHaptic);
      B && B.setMeditationPrefs(state.medSound, state.medHaptic);
    });
    state.medMode = state.medMode || "forced";
    if ($("medModeSeg")) $("medModeSeg").addEventListener("click", (e) => {
      const b = e.target.closest("[data-mmode]"); if (!b) return;
      state.medMode = b.dataset.mmode;
      document.querySelectorAll("#medModeSeg [data-mmode]").forEach((x) => x.classList.toggle("active", x.dataset.mmode === state.medMode));
      syncMedPrimaryLabel();
    });
    if ($("btnMedPrimaryAction")) $("btnMedPrimaryAction").addEventListener("click", () => {
      if (state.medRunning) { stopMeditation(false); return; }
      if (state.medMode === "free") startMeditation();
      else { stopMeditation(false); closeSheet("sheetMeditate"); B && B.launchNativeForcedMeditation && B.launchNativeForcedMeditation(Math.max(60, state.medDurationSec || 90)); }
    });
    if ($("btnMedVoice")) $("btnMedVoice").addEventListener("click", () => { const cur = !(state.data && state.data.voiceSpeakerEnabled === false); B && B.setVoiceSpeakerEnabled && B.setVoiceSpeakerEnabled(!cur); });
    if ($("btnChainNextBlock")) $("btnChainNextBlock").addEventListener("click", () => { closeSheet("sheetP07"); commitStartSlice(state.durationMin >= 15 ? state.durationMin : 15); });
    if ($("btnEnterL0Recovery")) $("btnEnterL0Recovery").addEventListener("click", () => { closeSheet("sheetP07"); B && B.activateL0Recovery10m && B.activateL0Recovery10m(); });
    $("btnMedDoneRun15").addEventListener("click", () => { stopMeditation(false); closeSheet("sheetMeditate"); commitStartSlice(15); });

    // Search events
    $("inputGlobalSearch").addEventListener("input", () => { clearTimeout(searchTimer); searchTimer = setTimeout(runFuzzySearch, 110); });
    $("searchCatPills").addEventListener("click", (e) => {
      const b = e.target.closest("[data-scat]"); if (!b) return;
      state.searchCat = b.dataset.scat;
      document.querySelectorAll("#searchCatPills [data-scat]").forEach((x) => x.classList.toggle("dark", x.dataset.scat === state.searchCat));
      runFuzzySearch();
    });
    $("searchResultsList").addEventListener("click", (e) => {
      const hit = e.target.closest(".search-hit"); if (!hit) return;
      const rt = hit.dataset.rt, tg = hit.dataset.rtg;
      closeSheet("sheetSearch");
      if (rt === "matter") { switchTab("p02"); openMatterDetail(tg); }
      else if (rt === "chat") { openSheet("sheetChat"); B && B.switchChatSession(tg); }
      else if (rt === "sheet") { if (tg === "sheetCalendar") openCalendar(); else openSheet(tg); }
      else if (rt === "engine_fold") openEngineAtFold(tg === "ai" ? "foldAi" : tg === "guard" ? "foldGuard" : "foldSys");
      else if (rt === "apps") openAppsSheet(tg);
      else if (rt === "quiz") { openSheet("sheetP07"); switchP07Tab("quiz"); }
      else if (rt === "tab") switchTab(tg || "p01");
    });

    // Calendar & Diary
    $("btnCalPrev").addEventListener("click", () => openCalendar(shiftMonth(state.calYearMonth || "2026-12", -1)));
    $("btnCalNext").addEventListener("click", () => openCalendar(shiftMonth(state.calYearMonth || "2026-12", 1)));
    $("pebbleGrid").addEventListener("click", (e) => { const b = e.target.closest("[data-dk]"); if (b) showDayDetail(b.dataset.dk); });
    $("btnDiaryCam").addEventListener("click", () => B && B.pickDiaryPhoto(true));
    $("btnDiaryPick").addEventListener("click", () => B && B.pickDiaryPhoto(false));
    $("btnSubmitDiary").addEventListener("click", () => B && B.submitDailyDiary($("inputDiaryText").value));

    // Brake, Plan, Chat, P07, P05, Engine
    $("brakeQuickReplies").addEventListener("click", (e) => { const b = e.target.closest("[data-qrep]"); if (b) $("inputBrakeAnswer").value = b.dataset.qrep; });
    $("brakeClarityRow").addEventListener("click", (e) => { const b = e.target.closest("[data-clarity]"); if (b) $("inputBrakeAnswer").value = b.textContent; });
    $("btnConfirmBrakeStart").addEventListener("click", () => {
      const nonWs = ($("inputBrakeAnswer").value || "").replace(/\s+/g, "").length;
      if (nonWs < 4) { toast("请先写清对象与实物（至少 4 字）"); return; }
      commitStartSlice(state.durationMin);
    });
    $("btnRunPlan").addEventListener("click", () => { const v = $("inputPlanReply").value.trim(); $("inputPlanReply").value = ""; triggerDailyPlanRound(v); });
    $("inputPlanReply").addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); $("btnRunPlan").click(); } });
    $("inputBrakeAnswer").addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); $("btnConfirmBrakeStart").click(); } });

    $("btnNewBlankChat").addEventListener("click", () => { state.activeMatterId = ""; B && B.createChatSession("", "新对话"); });
    $("chatMatterChips").addEventListener("click", (e) => { const b = e.target.closest("[data-chat-mid]"); if (b) { state.activeMatterId = b.dataset.chatMid; B && B.createChatSession(state.activeMatterId, b.textContent); } });
    $("chatSessionCollapse").addEventListener("click", (e) => { const b = e.target.closest("[data-sid]"); if (b) B && B.switchChatSession(b.dataset.sid); });
    $("btnSendChat").addEventListener("click", () => sendChatMessageText($("inputChatMsg").value));
    $("inputChatMsg").addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); sendChatMessageText($("inputChatMsg").value); } });
    $("chatMsgList").addEventListener("click", (e) => {
      const cue = e.target.closest("[data-chat-cue]");
      if (cue) { sendChatMessageText(cue.dataset.chatCue); return; }
      const b = e.target.closest("[data-card-type]");
      if (!b) return;
      const act = b.dataset.cardType;
      B && B.executeChatActionCard(act, String(b.dataset.cardVal || ""), b.dataset.cardMid || "");
      if (act === "START_SLICE" || act === "OPEN_LIVE" || act === "ENTER_OUTDOOR_PAUSE" || act === "RETURN_MAINLINE") closeSheet("sheetChat");
    });

    document.querySelectorAll("[data-vtab]").forEach((b) => b.addEventListener("click", () => switchP07Tab(b.dataset.vtab)));
    $("btnPickShot").addEventListener("click", () => B && B.pickScreenshot());
    $("btnHarvestLive").addEventListener("click", () => { if (B) $("inputVerifyReport").value = (B.harvestGeminiReply() || "").slice(0, 600); });
    $("btnAskBoss").addEventListener("click", () => B && B.requestBossFollowUp($("inputVerifyReport").value));
    $("btnStampVerdict").addEventListener("click", () => {
      if (state.bossQuestion) B && B.submitBossDefenseVerdict($("inputVerifyReport").value, state.bossQuestion, $("inputBossDefense").value, $("inputEndBookmark").value);
      else B && B.submitFullVerdict($("inputVerifyReport").value, $("inputEndBookmark").value);
    });
    $("quizTrackPills").addEventListener("click", (e) => { const b = e.target.closest("[data-qtrack]"); if (b) loadQuiz(b.dataset.qtrack); });
    $("quizBody").addEventListener("click", (e) => {
      const b = e.target.closest("[data-qidx]"); if (!b || b.dataset.locked) return;
      const q = state.quizDeck[state.quizIdx]; if (!q) return;
      const pick = Number(b.dataset.qidx); const ok = pick === Number(q.answerIdx || 0);
      if (ok) state.quizSolved++; else { state.quizWrong++; state.quizWrongStems.push(q.stem); }
      const ex = $("quizExplain"); if (ex && q.explanation) { ex.textContent = (ok ? "回答正确 · " : "正确答案不同 · ") + q.explanation; ex.classList.remove("hidden"); }
      b.dataset.locked = "1";
      const advanceQuiz = () => {
        clearTimeout(quizNextTimer); quizNextTimer = null;
        state.quizIdx++;
        if (state.quizIdx >= Math.min(6, state.quizDeck.length)) B && B.settleQuizSprint(state.quizSolved, state.quizWrong, JSON.stringify(state.quizWrongStems), q.topic || "快通");
        else renderQuizCard();
      };
      if (ex) ex.onclick = advanceQuiz;
      clearTimeout(quizNextTimer);
      quizNextTimer = setTimeout(advanceQuiz, ok ? 450 : 2400);
    });
    $("btnSyncPcQuiz").addEventListener("click", () => B && B.syncPcQuizBank());
    $("btnGenAiQuiz").addEventListener("click", () => B && B.generateAiQuiz("找工作与思维"));
    $("fsrsBody").addEventListener("click", (e) => { const b = e.target.closest("[data-fsrs-id]"); if (b) { B && B.rateFsrsCard(b.dataset.fsrsId, b.dataset.fsrsR); setTimeout(renderFsrs, 120); } });

    $("btnCompleteMatter").addEventListener("click", () => { B && B.completeMatter(state.detailMatterId); closeSheet("sheetP05"); });
    $("btnP05Run15").addEventListener("click", () => { state.activeMatterId = state.detailMatterId; closeSheet("sheetP05"); commitStartSlice(15); });
    $("btnP05ExportGemini").addEventListener("click", () => B && B.exportMatterToGemini(state.detailMatterId));
    $("btnSaveP05Brief").addEventListener("click", () => {
      const dos = JSON.stringify({ goal: $("inputP05Goal").value.trim(), redline: $("inputP05Redline").value.trim() });
      const steps = $("inputP05Steps").value.split("\n").map((s) => s.trim()).filter(Boolean).map((t, i) => ({ id: `s_${i + 1}`, title: t, state: i === 0 ? "ready" : "waiting" }));
      B && B.saveMatterDossierAndLadder(state.detailMatterId, dos, JSON.stringify(steps));
    });
    $("btnAddFrag").addEventListener("click", () => { const v = $("inputFragNote").value.trim(); if (!v) return; B && B.addFragmentNote(state.detailMatterId, v); $("inputFragNote").value = ""; setTimeout(() => openMatterDetail(state.detailMatterId), 150); });
    $("p05Timeline").addEventListener("click", (e) => { const b = e.target.closest("[data-del-frag]"); if (b) { B && B.deleteFragment(b.dataset.delFrag); setTimeout(() => openMatterDetail(state.detailMatterId), 150); } });

    $("appsFilterTabs").addEventListener("click", (e) => {
      const b = e.target.closest("[data-atab]"); if (!b) return;
      state.appsFilterTier = b.dataset.atab;
      updateAppsFilterTabCounts();
      renderAppsList($("inputAppSearch").value);
    });
    $("inputAppSearch").addEventListener("input", (e) => renderAppsList(e.target.value));
    if ($("appsSearchMeta")) $("appsSearchMeta").addEventListener("click", (e) => { if (e.target.closest("#btnClearAppSearch")) { $("inputAppSearch").value = ""; renderAppsList(""); } });
    $("appsList").addEventListener("click", (e) => { const b = e.target.closest("[data-app-pkg]"); if (b) { const t = state.appsCache.find((x) => x.pkg === b.dataset.appPkg); if (t) { t.tier = b.dataset.appTier; updateAppsFilterTabCounts(); renderAppsList($("inputAppSearch").value); } } });
    $("btnSaveApps").addEventListener("click", () => {
      const blk = JSON.stringify(state.appsCache.filter((a) => a.tier === "BLACK").map((a) => a.pkg));
      const hyb = JSON.stringify(state.appsCache.filter((a) => a.tier === "HYBRID").map((a) => a.pkg));
      const stu = JSON.stringify(state.appsCache.filter((a) => a.tier === "STUDY").map((a) => a.pkg));
      const gen = JSON.stringify(state.appsCache.filter((a) => a.tier === "GENTLE").map((a) => a.pkg));
      if (B && B.saveAppTiersV2) B.saveAppTiersV2(blk, hyb, stu, gen);
      else B && B.saveAppTiers(blk, hyb, stu);
      closeSheet("sheetApps");
    });

    // Engine controls (v28.3 multi-role model picker & live health probe)
    $("btnTestA2").addEventListener("click", () => B && B.testAgent2ApiModels($("cfgA2Url").value, $("cfgA2Key").value || "***KEEP***"));
    if ($("btnProbeA2")) $("btnProbeA2").addEventListener("click", () => {
      const csv = fetchedModelsCache.length ? fetchedModelsCache.slice(0, 20).join(",") : ($("cfgA2Chain").value || "glm-5.4,glm-5.3,glm-5.2");
      $("cfgA2Status").textContent = "正在并发探测全部网关模型活性…";
      if (B && B.probeAgent2ApiModels) B.probeAgent2ApiModels(csv);
    });
    $("btnSaveA2").addEventListener("click", () => B && B.saveAgent2ApiConfig(JSON.stringify({
      baseUrl: $("cfgA2Url").value, apiKey: $("cfgA2Key").value || "***KEEP***",
      activeModel: $("cfgA2Model").value,
      system2Model: $("cfgA2Sys2Model") ? $("cfgA2Sys2Model").value : "glm-5.3",
      docModel: $("cfgA2DocModel") ? $("cfgA2DocModel").value : "glm-5.4",
      modelsChainCsv: $("cfgA2Chain").value,
      backupEnabled: $("toggleBackupApi").classList.contains("on"), backupBaseUrl: $("cfgBkUrl").value, backupModel: $("cfgBkModel").value, backupApiKey: $("cfgBkKey").value || "***KEEP***",
      pcHubBaseUrl: $("cfgPcUrl").value, pcHubToken: $("cfgPcToken").value || "***KEEP***", pcSyncEnabled: $("togglePcSync").classList.contains("on"), pcVaultBriefEnabled: $("togglePcBrief").classList.contains("on"), deepTutorUrl: $("cfgDeepTutor").value,
    })));
    $("toggleBackupApi").addEventListener("click", () => $("toggleBackupApi").classList.toggle("on"));
    $("togglePcSync").addEventListener("click", () => $("togglePcSync").classList.toggle("on"));
    $("togglePcBrief").addEventListener("click", () => $("togglePcBrief").classList.toggle("on"));
    $("btnBindObs").addEventListener("click", () => B && B.pickObsidianFolder());
    $("btnReindexObs").addEventListener("click", () => B && B.reindexObsidian());
    $("btnExportReport").addEventListener("click", () => B && B.exportTodayReportToObsidian());
    $("btnSyncPcWallet").addEventListener("click", () => B && B.syncPcWalletNow());
    $("btnOpenDeepTutor").addEventListener("click", () => B && B.openDeepTutor5g());
    $("btnProbeGemini").addEventListener("click", () => B && B.runGeminiProbe());
    $("btnShareScreen").addEventListener("click", () => B && B.triggerScreenShareNow());
    $("btnDrop15").addEventListener("click", () => { state.dropThresh = 15; renderState(state.data); });
    $("btnDrop30").addEventListener("click", () => { state.dropThresh = 30; renderState(state.data); });
    ["toggleAllDayLive", "toggleGrayscale", "toggleBrick", "toggleDaytimeQuiet", "toggleNightCurfew"].forEach((id) => $(id).addEventListener("click", () => $(id).classList.toggle("on")));
    $("btnSaveGuardOpts").addEventListener("click", () => B && B.saveGuardOptionsV2(state.dropThresh, $("cfgWifiSsid").value, $("toggleNightCurfew").classList.contains("on"), $("toggleAllDayLive").classList.contains("on"), $("toggleGrayscale").classList.contains("on"), $("toggleBrick").classList.contains("on"), Number($("cfgBrickThresh").value || 45), Number($("cfgBrickDur").value || 12), $("toggleDaytimeQuiet").classList.contains("on")));
    $("btnTriggerBrickNow").addEventListener("click", () => B && B.triggerOffscreenBrickNow(Number($("cfgBrickDur").value || 12)));
    $("toggleDeviceAdmin").addEventListener("click", () => B && B.toggleDeviceAdmin(!$("toggleDeviceAdmin").classList.contains("on")));
    $("btnCopyCrash").addEventListener("click", () => B && B.copyLastCrash());
    $("btnClearCrash").addEventListener("click", () => B && B.clearLastCrash());
    $("policyVersionsList").addEventListener("click", (e) => { const b = e.target.closest("[data-rb]"); if (b) B && B.rollbackPolicyVersion(Number(b.dataset.rb)); });
    $("toggleTestMode").addEventListener("click", () => B && B.setTestModeConfig(!$("toggleTestMode").classList.contains("on"), 1, ""));
    document.querySelectorAll("[data-tm-dm]").forEach((b) => b.addEventListener("click", () => B && B.setDayModeOverride(b.dataset.tmDm)));
    document.querySelectorAll("[data-tm-speed]").forEach((b) => b.addEventListener("click", () => B && B.setTestModeConfig(true, Number(b.dataset.tmSpeed), "")));
    document.querySelectorAll("[data-tm-preset]").forEach((b) => b.addEventListener("click", () => B && B.setTestModeConfig(true, Number((state.data && state.data.testMode && state.data.testMode.speedMultiplier) || 1), b.dataset.tmPreset)));
    document.querySelectorAll("[data-ignite]").forEach((b) => b.addEventListener("click", () => B && B.testIgniteAction(b.dataset.ignite)));
    bindBioEvents();
    $("btnRunTenCheck").addEventListener("click", () => {
      try {
        const list = JSON.parse((B && B.runTenPointSelfCheckJson()) || "[]");
        $("tenCheckList").innerHTML = list.map((it) => `<div class="ledger-row" style="font-size:12px;"><span>${esc(it.name)}</span><span style="color:${it.ok ? "var(--emerald)" : "var(--coral)"};">${esc(it.detail)}</span></div>`).join("");
      } catch (_) {}
    });
  }

  // Native async callback handler
  window.__onNextAsync = function (event, payload) {
    if (event === "refresh") renderState(payload);
    else if (event === "toast") toast(payload && payload.message);
    else if (event === "navigate") {
      const t = payload && payload.tab;
      if (t === "calendar") openCalendar();
      else if (t === "perms") openSheet("sheetPerms");
      else if (t === "plan") openPlanSheet(true);
      else if (t === "chat") openSheet("sheetChat");
      else if (t === "p04") { closeSheet(); $("focusOverlay").classList.add("open"); }
      else if (t) { closeSheet(); switchTab(t); }
    } else if (event === "screenshot") {
      if (payload && payload.ok) { $("p07ShotImg").src = payload.thumb || ""; $("p07ShotImg").classList.remove("hidden"); toast("证据图已通过检查"); }
      else toast((payload && payload.reason) || "图片未通过");
    } else if (event === "diaryPhoto") {
      if (payload && payload.ok) { $("diaryPreviewImg").src = payload.thumb || ""; $("diaryPreviewImg").classList.remove("hidden"); }
      else toast((payload && payload.reason) || "请选独立新图");
    } else if (event === "diaryResult") {
      toast(payload && payload.message);
      if (payload && payload.ok) { $("inputDiaryText").value = ""; $("diaryPreviewImg").classList.add("hidden"); }
    } else if (event === "bossChallenge") {
      state.bossQuestion = (payload && payload.question) || "";
      $("bossChallengeText").textContent = state.bossQuestion;
      $("bossChallengeBox").classList.remove("hidden");
    } else if (event === "verdictResult") {
      const vb = $("verdictBanner");
      vb.classList.remove("hidden");
      vb.textContent = payload.tier === "PASS" ? `已盖章通过（+${payload.bankDeltaMin || 0} 积分）· ${payload.rule || ""}` : (payload.tip || payload.gap || "请补充实质推进痕迹");
      const fa = $("verdictFollowActions");
      if (fa) {
        fa.classList.toggle("hidden", payload.tier !== "PASS");
        if ($("btnEnterL0Recovery")) $("btnEnterL0Recovery").classList.toggle("hidden", !payload.l0Eligible);
      }
      if (payload.tier === "PASS") { state.bossQuestion = ""; $("bossChallengeBox").classList.add("hidden"); haptic("stamp"); }
    } else if (event === "a2ModelsResult") {
      $("cfgA2Status").textContent = (payload && payload.message) || "";
      if (payload && Array.isArray(payload.models) && payload.models.length) {
        fetchedModelsCache = payload.models.slice(0, 20);
        renderModelPickerChips(fetchedModelsCache, {});
      }
    } else if (event === "a2ProbeResult") {
      const map = {};
      ((payload && payload.items) || []).forEach((it) => { map[it.model] = it; });
      const aliveNames = ((payload && payload.items) || []).filter((it) => it.status === "ALIVE").map((it) => it.model);
      if (aliveNames.length) $("cfgA2Chain").value = aliveNames.slice(0, 4).join(",");
      renderModelPickerChips(fetchedModelsCache.length ? fetchedModelsCache : Object.keys(map), map);
      $("cfgA2Status").textContent = `探测完成：${aliveNames.length} 个可用（点击芯片填入选中角色）`;
    } else if (event === "geminiProbe") {
      toast((payload && payload.summary) || "诊断完成");
    } else if (event === "planRoundResult") {
      clearTimeout(planPendingTimer);
      if ($("btnRunPlan")) { $("btnRunPlan").disabled = false; $("btnRunPlan").textContent = "生成"; }
      $("planDraftBox").textContent = (payload && (payload.reply || payload.draft)) || "";
      const blks = (payload && (payload.blocks || payload.slices)) || [];
      lastPlanBlocks = Array.isArray(blks) ? blks : [];
      if ($("btnApplyAllPlanBlocks")) $("btnApplyAllPlanBlocks").classList.toggle("hidden", lastPlanBlocks.length === 0);
      $("planSlicesBox").innerHTML = lastPlanBlocks.map((s, idx) => {
        const title = s.title || s;
        const step = s.next_step || s.nextStep || "";
        const dur = Number(s.duration_min || s.durationMin || 15);
        return `<div class="plan-block-card"><div class="plan-block-head"><span class="plan-block-title">${esc(title)}</span><span class="plan-block-dur">${dur}m</span></div>${step ? `<div class="plan-block-step">${esc(step)}</div>` : ""}<div class="plan-block-actions"><button class="mini-pill" data-pb-idx="${idx}" data-pb-act="add">+ 写入步骤</button><button class="mini-pill dark" data-pb-idx="${idx}" data-pb-act="run">立刻开跑</button><button class="mini-pill" data-pb-idx="${idx}" data-pb-act="gemini">交棒 Gemini</button></div></div>`;
      }).join("");
    } else if (event === "quizDeck") {
      state.quizDeck = Array.isArray(payload) ? payload : []; state.quizIdx = 0; state.quizSolved = 0; state.quizWrong = 0; state.quizWrongStems = []; renderQuizCard();
    } else if (event === "quizResult") {
      const b = $("quizResultBanner"); b.textContent = (payload && payload.summary) || "已完成"; b.classList.remove("hidden"); toast(b.textContent);
    } else if (event === "chatSwitched") {
      if (payload && payload.matterId !== undefined) state.activeMatterId = payload.matterId;
      toast(`已切到新对话：${(payload && payload.title) || "通用"}`);
    } else if (event === "scoutResult") {
      toast(`侦察新增 ${(payload && payload.added) || 0} 条线索`);
    } else if (event === "bioReply") {
      handleBioStaggeredReply(payload);
    }
  };

  // === v28.3 Bio-Mimetic Living UI + 4-Tab Orchestrator + Optical Sliding Touchpoints ===
  const bioXrayMap = new Map();
  let bioBoardCollapsed = false;
  let lastBioXray = null;
  let activeModalityCode = "SCHEDULE_CMD";
  let chatForceSystem2 = false;
  let fetchedModelsCache = [];
  let lastModelRoleInputId = "cfgA2Model";
  let lastSeenClipText = "";
  let clipHideTimer = null;
  let activeDraftOrigin = "自由补充";

  function parseBoardSection(md, heading) {
    const lines = String(md || "").split(/\r?\n/);
    const idx = lines.findIndex((l) => l.includes(heading));
    if (idx < 0) return "";
    const next = lines.slice(idx + 1).find((l) => l.trim().startsWith("- ") || (l.trim() && !l.trim().startsWith("#")));
    return next ? next.replace(/^-\s*/, "").trim() : "";
  }

  function openV8Orbit() {
    if ($("sheetV8Orbit")) {
      $("sheetV8Orbit").classList.add("open");
      haptic("tap");
    }
  }
  function closeV8Orbit() {
    if ($("sheetV8Orbit")) $("sheetV8Orbit").classList.remove("open");
  }

  function updateChatRolePill() {
    const btn = $("btnChatRoleToggle");
    if (!btn) return;
    const a2 = (state.data && state.data.guard && state.data.guard.agent2Api) || {};
    const mName = chatForceSystem2 ? (a2.system2Model || "glm-5.3") : (a2.activeModel || "glm-5.4");
    btn.textContent = `${chatForceSystem2 ? "深脑" : "快脑"} · ${mName}`;
    btn.classList.toggle("dark", chatForceSystem2);
    // Keep Braun x TE vernier slider synchronized
    const engIdx = chatForceSystem2 ? 1 : 0;
    if ($("v10VernierThumb")) $("v10VernierThumb").style.transform = `translate3d(${engIdx * 100}%, 0, 0)`;
    document.querySelectorAll("#v10EngineSlider .v10-vernier-opt").forEach((o) => {
      const target = chatForceSystem2 ? "deep" : "fast";
      o.classList.toggle("active", o.dataset.eng === target);
    });
  }

  function renderModelPickerChips(models, probeMap) {
    const box = $("cfgA2ModelChips");
    const dl = $("a2FetchedModels");
    if (dl) dl.innerHTML = models.map((m) => `<option value="${esc(m)}"></option>`).join("");
    if (!box) return;
    box.innerHTML = models.slice(0, 20).map((m) => {
      const p = probeMap && probeMap[m];
      const cls = p ? (p.status === "ALIVE" ? "alive" : "dead") : "";
      const tag = p ? (p.status === "ALIVE" ? ` ✓${Math.round(p.latencyMs / 100) / 10}s` : ` ✕`) : "";
      return `<button class="v8-model-chip ${cls}" data-pick-model="${esc(m)}">${esc(m)}${tag}</button>`;
    }).join("");
    box.querySelectorAll("[data-pick-model]").forEach((b) => {
      b.addEventListener("click", () => {
        const target = $(lastModelRoleInputId) || $("cfgA2Model");
        if (target) {
          target.value = b.dataset.pickModel;
          toast(`已填入 ${lastModelRoleInputId === "cfgA2Sys2Model" ? "深度统筹" : lastModelRoleInputId === "cfgA2DocModel" ? "文档/摘要" : "日常快脑"}：${b.dataset.pickModel}`);
          haptic("tick");
        }
      });
    });
  }

  function checkClipboardMagnet() {
    if (!B || !B.readClipboardText) return;
    try {
      const txt = String(B.readClipboardText() || "").trim();
      const mag = $("v8ClipMagnet");
      if (!mag || txt.length < 5 || txt === lastSeenClipText) return;
      lastSeenClipText = txt;
      $("v8ClipMagnetText").textContent = `剪贴板：${txt.slice(0, 32)}`;
      mag.dataset.clip = txt;
      mag.classList.remove("hidden");
      clearTimeout(clipHideTimer);
      clipHideTimer = setTimeout(() => mag.classList.add("hidden"), 30000);
    } catch (_) {}
  }

  function sendBioMessage(text, receiptPtr) {
    const clean = String(text || "").trim();
    if (!clean) return;
    if ($("v8ClipMagnet")) $("v8ClipMagnet").classList.add("hidden");
    const stream = $("bioChatStream");
    if (stream) {
      stream.querySelectorAll('[data-optimistic="1"]').forEach((n) => n.remove());
      const row = document.createElement("div");
      row.className = "v8-bubble-row user";
      row.dataset.optimistic = "1";
      const div = document.createElement("div");
      div.className = "bio-bubble user";
      div.textContent = clean;
      row.appendChild(div);
      stream.appendChild(row);
      const oldThinking = $("bioThinkingRow");
      if (oldThinking) oldThinking.remove();
      const tRow = document.createElement("div");
      tRow.className = "v8-bubble-row assistant";
      tRow.id = "bioThinkingRow";
      const tDiv = document.createElement("div");
      tDiv.className = "bio-bubble assistant thinking";
      tDiv.textContent = chatForceSystem2 ? "正在深脑推演…" : "正在思考…";
      tRow.appendChild(tDiv);
      stream.appendChild(tRow);
      stream.scrollTop = stream.scrollHeight;
    }
    if (B && B.bioSendTurnV2) B.bioSendTurnV2(clean, receiptPtr || "", activeModalityCode, chatForceSystem2, "");
    else if (B && B.bioSendTurn) B.bioSendTurn(clean, receiptPtr || "", "");
  }

  function renderBioSurface(d) {
    const bio = (d && d.bio) || {};
    const boardMd = bio.activeBoard || "";
    const pre = $("bioBoardPre");
    if (pre) {
      pre.textContent = boardMd || "暂无活战局，发一句话或点「整理」生成";
      pre.classList.toggle("collapsed", bioBoardCollapsed);
    }
    const pkList = bio.parkingLot || [];
    if ($("bioParkingCount")) $("bioParkingCount").textContent = String(pkList.length);

    const procs = Array.isArray(bio.processes) ? bio.processes : [];
    const runningProc = procs.find((p) => p.state === "RUNNING") || procs[0] || null;
    const anchorLine = (runningProc && runningProc.title) || parseBoardSection(boardMd, "唯一破局锚点") || (d && d.mainlines && d.mainlines[0] && (d.mainlines[0].nextStep || d.mainlines[0].title)) || "先理清当前唯一破局点";
    const anchorProof = (runningProc && (runningProc.exitProofSpec || runningProc.stateLabel)) || "拿 1 条可验证的外部回执";
    const factLine = parseBoardSection(boardMd, "已查黑盒底牌") || "暂未拉回新底牌，可交棒 Gemini 深挖";
    if ($("v8AnchorTitle")) $("v8AnchorTitle").textContent = anchorLine;
    if ($("v8AnchorProof")) $("v8AnchorProof").textContent = anchorProof;
    if ($("v8BentoAnchor")) $("v8BentoAnchor").textContent = anchorLine;
    if ($("v8BentoFact")) $("v8BentoFact").textContent = factLine;

    const topMatter = (d && Array.isArray(d.mainlines) && d.mainlines[0]) || null;
    if ($("v8BentoCase")) $("v8BentoCase").textContent = (runningProc && runningProc.title) || (topMatter && topMatter.title) || "暂无悬案";
    if ($("v8BentoAge")) {
      const days = topMatter ? Math.max(0, Math.round(Number(topMatter.idleDays || 0))) : 0;
      $("v8BentoAge").textContent = days > 0 ? `${days}天` : "今日";
    }

    const tom = bio.tom || {};
    const moodWord = bio.limbicWords && bio.limbicWords !== "平稳"
      ? bio.limbicWords
      : (Number(tom.energyLevel || 72) < 40 ? "精力偏低 · 宜轻推" : "平稳 · 可轻推");
    if ($("v8BentoMood")) $("v8BentoMood").textContent = moodWord;
    if ($("v8CoreStateLabel")) {
      $("v8CoreStateLabel").textContent = d && d.liveOnline ? "Live · 同频中" : (Number(tom.energyLevel || 72) < 40 ? "低耗 · 轻守候" : "在线 · 轻思考");
    }

    if ($("v8BentoParkingRow")) {
      const chips = pkList.map((item) => `<button class="v8-parking-chip" data-pk-open="1">${esc(String(item).replace(/^\[[^\]]+\]\s*/, "").slice(0, 14))}</button>`).join("");
      $("v8BentoParkingRow").innerHTML = chips + `<button class="v8-parking-chip v10-stitched-add" data-pk-open="1">+ 夹 1 张</button>`;
      $("v8BentoParkingRow").querySelectorAll("[data-pk-open]").forEach((b) => {
        b.addEventListener("click", () => {
          renderBioParking(bio);
          openSheet("sheetBioParking");
        });
      });
    }

    // V10-101 Notched Boarding-Pass Ticket Board + v28.5 Tactical Briefing & Case Dossier chips
    const tb = bio.tacticalBriefing || null;
    if ($("v10BriefingHeadline") && tb) {
      $("v10BriefingHeadline").textContent = tb.headline || "今日排兵就绪";
    }
    if ($("v10BriefingBody") && tb) {
      const blocks = [];
      if (tb.dailyCapacityNote) blocks.push(`<div class="v10-briefing-row" style="color:var(--ink-3);font-weight:700;">${esc(tb.dailyCapacityNote)}</div>`);
      (tb.overdueFollowUps || []).forEach((it) => blocks.push(`<div class="v10-briefing-row" style="color:#9A4F2F;"><strong>催办</strong> · ${esc(it.title)} — ${esc(it.reason)}</div>`));
      (tb.nowExecutable || []).forEach((it) => blocks.push(`<div class="v10-briefing-row" style="color:#1D5C35;"><strong>主攻</strong> · ${esc(it.title)} — ${esc(it.reason)}</div>`));
      (tb.deferredWithReasons || []).slice(0, 4).forEach((it) => blocks.push(`<div class="v10-briefing-row" style="color:var(--ink-2);"><strong>顺延</strong> · ${esc(it.title)} — ${esc(it.reason)}</div>`));
      (tb.missingInfoAlerts || []).slice(0, 2).forEach((it) => blocks.push(`<div class="v10-briefing-row" style="color:#8A5311;"><strong>待补</strong> · ${esc(it.title)} — ${esc(it.reason)}</div>`));
      $("v10BriefingBody").innerHTML = blocks.join("") || `<div class="v10-briefing-row">暂无活跃事项</div>`;
    }

    if ($("v10TicketBoard")) {
      const procById = new Map(procs.map((p) => [p.id, p]));
      $("v10TicketBoard").innerHTML = procs.length ? procs.map((p, idx) => {
        const depNode = p.dependsOnId ? procById.get(p.dependsOnId) : null;
        const depBlocked = depNode && depNode.state !== "DONE";
        const depHtml = depBlocked ? `<div class="v10-ticket-dep-tag">前置未完 · 需先完成「${esc(depNode.title)}」</div>` : "";
        const dos = p.dossier || {};
        const knownN = (dos.knownFacts || []).length;
        const unkN = (dos.openUnknowns || []).length;
        const chips = [];
        if (p.windowRule && p.windowRule !== "ANYTIME") chips.push(`<span class="v10-meta-chip">${esc(p.windowLabel || p.windowRule)}</span>`);
        if (p.contextTag && p.contextTag !== "ANY") chips.push(`<span class="v10-meta-chip">${esc(p.contextLabel || p.contextTag)}</span>`);
        if (p.waitingFor) chips.push(`<span class="v10-meta-chip wait">等${esc(p.waitingFor)}</span>`);
        if (knownN > 0 || unkN > 0) chips.push(`<span class="v10-meta-chip dos">事实${knownN} · 黑盒${unkN}</span>`);
        const metaRow = chips.length ? `<div class="v10-ticket-meta-chips">${chips.join("")}</div>` : "";
        const noStr = `NO.${String(idx + 1).padStart(2, "0")}`;
        return `
          <div class="v10-ticket-card">
            <div class="v10-ticket-top">
              <span class="v10-ticket-no" data-tk-act="DOSSIER" data-tk-id="${esc(p.id)}" style="cursor:pointer;">${noStr} · ${esc(p.title)}</span>
              <button class="v10-ticket-done-link" data-tk-act="RECEIPT" data-tk-title="${esc(p.title)}">完成当前步 ›</button>
            </div>
            <div class="v10-ticket-step" data-tk-act="DOSSIER" data-tk-id="${esc(p.id)}" style="cursor:pointer;">${esc(p.exitProofSpec || p.title)}</div>
            ${metaRow}
            ${depHtml}
            <div class="v10-ticket-divider"></div>
            <div class="v10-ticket-actions">
              <button class="v10-btn-run" data-tk-act="RUN" data-tk-id="${esc(p.id)}" data-tk-title="${esc(p.title)}" data-tk-blocked="${depBlocked ? "1" : "0"}"><i></i>${p.state === "RUNNING" ? "推进中 ›" : "开跑 15m ›"}</button>
              <button class="v10-btn-ghost" data-tk-act="DOSSIER" data-tk-id="${esc(p.id)}">卷宗</button>
              <button class="v10-btn-ghost" data-tk-act="GEMINI" data-tk-id="${esc(p.id)}" data-tk-title="${esc(p.title)}">Gemini</button>
            </div>
          </div>`;
      }).join("") : "";
      $("v10TicketBoard").querySelectorAll("[data-tk-act]").forEach((btn) => {
        btn.addEventListener("click", () => {
          const act = btn.dataset.tkAct;
          if (act === "RUN") {
            if (btn.dataset.tkBlocked === "1") { toast("前置依赖尚未核销完成，先完成前置步骤"); return; }
            if (B && B.bioUpdateProcessState) B.bioUpdateProcessState(btn.dataset.tkId, "RUNNING", "");
            haptic("tap");
          } else if (act === "DOSSIER") {
            openCaseDossier(btn.dataset.tkId);
          } else if (act === "GEMINI") {
            if (B && B.bioHandoffGeminiWithMode) B.bioHandoffGeminiWithMode(`针对「${btn.dataset.tkTitle}」找出最关键的现实盲区与核验原话`, btn.dataset.tkId, "SCOUT_BLACKBOX");
            else if (B && B.bioHandoffGeminiTicket) B.bioHandoffGeminiTicket(`针对「${btn.dataset.tkTitle}」找出最关键的现实盲区与核验原话`, btn.dataset.tkId);
          } else if (act === "RECEIPT") {
            if ($("inputReceiptMatter")) $("inputReceiptMatter").value = btn.dataset.tkTitle || "";
            openSheet("sheetBioReceipt");
          }
        });
      });
    }
    if ($("sheetCaseDossier") && $("sheetCaseDossier").classList.contains("open") && activeDossierProcId) {
      renderCaseDossier(activeDossierProcId);
    }

    // P0-3 / v28.5 Pending Gemini Return Confirmation Banner w/ Reality Audit
    const gpCard = $("v10GeminiPendingCard");
    const gp = bio.pendingGeminiReturn;
    if (gpCard && gp && (gp.conclusion || gp.ticketId)) {
      gpCard.classList.remove("hidden");
      if ($("v10GpTicket")) $("v10GpTicket").textContent = gp.ticketId ? `#${gp.ticketId}` : "";
      if ($("v10GpBody")) {
        const procPart = gp.matchedProcessTitle ? `（关联：${gp.matchedProcessTitle}）` : "";
        const factsPart = Array.isArray(gp.facts) && gp.facts.length ? `\n新事实：${gp.facts.slice(0, 2).join("；")}` : "";
        const risksPart = Array.isArray(gp.risks) && gp.risks.length ? `\n风险：${gp.risks.slice(0, 2).join("；")}` : "";
        $("v10GpBody").textContent = `${gp.conclusion || ""}${procPart}${factsPart}${risksPart}${gp.proofNeeded ? `\n需核验：${gp.proofNeeded}` : ""}`;
      }
      if ($("v10GpAuditBox")) {
        if (gp.critiqueSummary) {
          $("v10GpAuditBox").textContent = gp.critiqueSummary;
          $("v10GpAuditBox").classList.remove("hidden");
        } else {
          $("v10GpAuditBox").classList.add("hidden");
        }
      }
    } else if (gpCard) {
      gpCard.classList.add("hidden");
    }

    // Star Beads (记忆星盘)
    if ($("v10StarBeadRow")) {
      const scenes = Array.isArray(bio.scenes) ? bio.scenes.slice(0, 6) : [];
      $("v10StarBeadRow").innerHTML = scenes.map((sc) =>
        `<button class="v10-star-bead ${sc.pinned ? "pinned" : ""}" data-bead-id="${esc(sc.id)}" data-bead-pin="${sc.pinned ? "1" : "0"}">${sc.pinned ? "★ " : "· "}${esc(sc.topic || String(sc.summary || "").slice(0, 8))}</button>`
      ).join("") || `<span class="v8-proc-meta">对话或确认回执后自动凝结星珠</span>`;
      $("v10StarBeadRow").querySelectorAll("[data-bead-id]").forEach((b) => {
        b.addEventListener("click", () => {
          if (B && B.bioPinScene) B.bioPinScene(b.dataset.beadId, b.dataset.beadPin !== "1");
          haptic("tick");
        });
      });
    }

    // Braun Organ Deck DMN switch sync + Sleep Audit History
    const dmnPlug = (Array.isArray(bio.plugins) ? bio.plugins : []).find((x) => x.id === "dmn_wander");
    if ($("toggleBraunDmn") && dmnPlug) $("toggleBraunDmn").classList.toggle("on", !!dmnPlug.enabled);
    if ($("v10DmnStateLbl") && dmnPlug) $("v10DmnStateLbl").textContent = dmnPlug.enabled ? "后台静默巡检" : "已静音暂停";
    if ($("v10SleepDmnRate")) $("v10SleepDmnRate").textContent = `DMN 静默撤回率：${bio.silentReclaimRate ?? 100}% · ${bio.lastAutoReconcileSummary || "暂无自动重排"}`;
    if ($("btnUndoAutoReconcile")) {
      const canUndo = !!bio.hasUndoReconcile;
      $("btnUndoAutoReconcile").disabled = !canUndo;
      $("btnUndoAutoReconcile").style.opacity = canUndo ? "1" : "0.42";
    }
    if ($("v10ReconcileAuditList")) {
      const hist = Array.isArray(bio.autoReconcileHistory) ? bio.autoReconcileHistory : [];
      $("v10ReconcileAuditList").innerHTML = hist.length
        ? hist.map((line) => `<div class="v8-proc-row"><div class="v8-proc-meta" style="color:var(--ink-2);">${esc(line)}</div></div>`).join("")
        : `<div class="v8-proc-meta">暂无自动重排记录；偏离或手动校准后自动写入审计轨。</div>`;
    }

    // Tab 2 Layer 1: Process Board (<=5) + FadeMem strip
    const ep = bio.energyPlan || { budget: 4, used: 0 };
    const fs = bio.fadeStats || { hotCount: 0, coldCount: 0, pinnedCount: 0 };
    if ($("v8ProcCount")) $("v8ProcCount").textContent = `${procs.length}/5`;
    if ($("v8EnergyMeta")) $("v8EnergyMeta").textContent = `电量 ${ep.used || 0}/${ep.budget || 4}`;
    if ($("v8FadeStrip")) $("v8FadeStrip").textContent = `FadeMem · 热印迹 ${fs.hotCount || 0} · 冷归档 ${fs.coldCount || 0} · 钉死 ${fs.pinnedCount || 0}`;
    if ($("v8ProcessList")) {
      $("v8ProcessList").innerHTML = procs.length ? procs.map((p) => `
        <div class="v8-proc-row">
          <div class="v8-proc-top">
            <span class="v8-proc-name">${esc(p.title)}</span>
            <span class="v8-state-chip ${esc(p.state)}">${esc(p.stateLabel || p.state)}</span>
          </div>
          <div class="v8-proc-meta">⚡${p.energyCost || 2} · 退出凭据：${esc(p.exitProofSpec || "待定")}${p.geminiTicketId ? ` · #${esc(p.geminiTicketId)}` : ""}${Number(p.deferCount || 0) >= 2 ? ` · 拖延${p.deferCount}次` : ""}</div>
          <div class="v8-proc-actions">
            ${p.state !== "RUNNING" ? `<button class="mini-pill" data-p-act="RUNNING" data-p-id="${esc(p.id)}">推进</button>` : ""}
            <button class="mini-pill" data-p-act="GEMINI" data-p-id="${esc(p.id)}" data-p-title="${esc(p.title)}">交Gemini</button>
            <button class="mini-pill dark" data-p-act="RECEIPT" data-p-title="${esc(p.title)}">核销</button>
            ${Number(p.deferCount || 0) >= 2 ? `<button class="mini-pill" data-p-act="ABANDON" data-p-id="${esc(p.id)}">放弃</button>` : ""}
          </div>
        </div>
      `).join("") : `<div style="font-size:12px;color:var(--ink-3);">暂无活跃进程，点右上角「+ 进程」新增</div>`;
      $("v8ProcessList").querySelectorAll("[data-p-act]").forEach((b) => {
        b.addEventListener("click", () => {
          const act = b.dataset.pAct;
          if (act === "RUNNING" && B && B.bioUpdateProcessState) B.bioUpdateProcessState(b.dataset.pId, "RUNNING", "");
          else if (act === "ABANDON" && B && B.bioUpdateProcessState) B.bioUpdateProcessState(b.dataset.pId, "ABANDONED", "");
          else if (act === "GEMINI" && B && B.bioHandoffGeminiTicket) B.bioHandoffGeminiTicket(`针对「${b.dataset.pTitle}」找出最关键的现实盲区与核验原话`, b.dataset.pId);
          else if (act === "RECEIPT") {
            $("inputReceiptMatter").value = b.dataset.pTitle || "";
            openSheet("sheetBioReceipt");
          }
        });
      });
    }

    // Tab 2 Layer 2: 5D Evidence-Gated Thinking Traits
    const traits = Array.isArray(bio.traits) ? bio.traits : [];
    if ($("v8TraitsList")) {
      $("v8TraitsList").innerHTML = traits.length ? traits.map((t) => `
        <div class="v8-trait-row">
          <div class="v8-trait-head">
            <span class="v8-trait-dim">${esc(t.dimension)} · ${t.promoted ? "已晋升" : `观察中 ${t.evidenceCount}/2`}</span>
            <button class="mini-pill" data-rej-trait="${esc(t.dimension)}">不认(墓碑)</button>
          </div>
          <div class="v8-trait-sum">${esc(t.summary || "等待更多真实对话实证")}</div>
          <div class="v8-trait-quotes">${(t.evidenceQuotes || []).map((q) => `“${esc(q)}”`).join(" / ")}</div>
        </div>
      `).join("") : `<div style="font-size:12px;color:var(--ink-3);">暂无特质观察。对话满 2 条独立实证后自动晋升。</div>`;
      $("v8TraitsList").querySelectorAll("[data-rej-trait]").forEach((b) => {
        b.addEventListener("click", () => B && B.bioRejectTraitDimension && B.bioRejectTraitDimension(b.dataset.rejTrait));
      });
    }

    // Tab 2 Layer 3: L0 / L1 / L2 Background Plugin Bus
    const plugins = Array.isArray(bio.plugins) ? bio.plugins : [];
    if ($("v8PluginsList")) {
      $("v8PluginsList").innerHTML = plugins.map((pl) => `
        <div class="v8-plugin-row">
          <div class="v8-plugin-info">
            <span class="v8-layer-tag">${esc(pl.layer)}</span>
            <span>${esc(pl.name)}</span>
            <span style="font-size:11px;color:var(--ink-3);">24h:${pl.count24h ?? 0}</span>
          </div>
          <button class="switch ${pl.enabled ? "on" : ""}" data-pl-id="${esc(pl.id)}" aria-label="${esc(pl.name)}"><div class="switch-knob"></div></button>
        </div>
      `).join("");
      $("v8PluginsList").querySelectorAll("[data-pl-id]").forEach((b) => {
        b.addEventListener("click", () => {
          const next = !b.classList.contains("on");
          b.classList.toggle("on", next);
          if (B && B.bioSetPluginToggle) B.bioSetPluginToggle(b.dataset.plId, next);
        });
      });
    }

    // 83: Proactive frosted DMN card
    const dmnStrip = $("bioDmnStrip");
    const dmn = bio.pendingDmn;
    if (dmnStrip && dmn && dmn.hypothesis) {
      dmnStrip.classList.remove("hidden");
      if ($("bioDmnTopic")) $("bioDmnTopic").textContent = `顺手一问 · ${dmn.topic || "线索"}`;
      $("bioDmnText").textContent = dmn.hypothesis;
      $("btnBioDmnSnooze").dataset.topic = dmn.topic || "";
    } else if (dmnStrip) {
      dmnStrip.classList.add("hidden");
    }

    // Tab 3: Multi-bubble living stream w/ floating X光 pill + Dispatch confirm + Origami annotate
    const stream = $("bioChatStream");
    if (stream) {
      const msgs = (d && d.sessionMessages) || [];
      bioXrayMap.clear();
      const tail = msgs.slice(-16);
      if (!tail.length) {
        stream.innerHTML = `<div class="v8-bubble-row assistant"><div class="bio-bubble assistant">我在。把此刻乱糟糟的事直接甩过来，点上方模态切换「统筹排兵 / 航道验收 / 拆雾侦察 / 熟人减压」。</div></div>`;
      } else {
        stream.innerHTML = tail.map((m) => {
          const isUser = m.role === "user";
          let xray = null;
          if (!isUser && m.actionCardsJson && m.actionCardsJson.startsWith("{")) {
            try { xray = JSON.parse(m.actionCardsJson); } catch (_) {}
          }
          if (xray) { bioXrayMap.set(m.id, xray); lastBioXray = xray; }
          const parts = isUser ? [m.content] : String(m.content || "").split(/\n+/).filter(Boolean);
          if (!isUser && parts.length) activeDraftOrigin = parts[parts.length - 1].slice(0, 42);
          const bubbleHtml = parts.map((p, idx) => {
            if (isUser) return `<div class="v8-bubble-row user"><div class="bio-bubble user">${esc(p)}</div></div>`;
            const pill = xray && idx === parts.length - 1 ? `<button class="v8-xray-pill" data-xray-id="${esc(m.id)}">X光</button>` : "";
            return `<div class="v8-bubble-row assistant"><div class="bio-bubble assistant" data-origami-quote="${esc(p)}">${esc(p)}</div>${pill}</div>`;
          }).join("");
          const pending = (xray && Array.isArray(xray.pendingActions)) ? xray.pendingActions : [];
          const actsHtml = pending.map((a, aIdx) => `
            <div class="v8-dispatch-strip">
              <div class="v8-dispatch-title">建议动作 · ${esc(a.title || a.type)}</div>
              <div class="v8-dispatch-reason">${esc(a.value || "")}${a.reason ? ` ｜ ${esc(a.reason)}` : ""}</div>
              <div class="v8-dispatch-btns">
                <button class="mini-pill dark" data-disp-ok="1" data-disp-mid="${esc(m.id)}" data-disp-idx="${aIdx}">执行</button>
                <button class="mini-pill" data-disp-ok="0" data-disp-mid="${esc(m.id)}" data-disp-idx="${aIdx}">驳回</button>
              </div>
            </div>
          `).join("");
          return bubbleHtml + actsHtml;
        }).join("");
        stream.querySelectorAll("[data-xray-id]").forEach((el) => {
          el.addEventListener("click", (e) => {
            e.stopPropagation();
            const x = bioXrayMap.get(el.dataset.xrayId);
            if (x) openBioXray(x);
          });
        });
        stream.querySelectorAll("[data-origami-quote]").forEach((el) => {
          el.addEventListener("click", () => toggleOrigamiAnnotate(el, el.dataset.origamiQuote));
        });
        stream.querySelectorAll("[data-disp-mid]").forEach((btn) => {
          btn.addEventListener("click", () => {
            const x = bioXrayMap.get(btn.dataset.dispMid);
            const act = x && x.pendingActions && x.pendingActions[Number(btn.dataset.dispIdx)];
            if (act && B && B.bioApplyDispatchAction) {
              B.bioApplyDispatchAction(JSON.stringify(act), btn.dataset.dispOk === "1");
              btn.closest(".v8-dispatch-strip")?.remove();
            }
          });
        });
      }
    }

    if ($("sheetBioHippo") && $("sheetBioHippo").classList.contains("open")) renderBioHippocampus(bio);
    if ($("sheetBioParking") && $("sheetBioParking").classList.contains("open")) renderBioParking(bio);
  }

  /** Plate 87: Origami Split-to-Annotate directly beneath tapped AI bubble */
  function toggleOrigamiAnnotate(bubbleEl, quote) {
    const parent = bubbleEl.closest(".v8-bubble-row");
    if (!parent) return;
    const existing = parent.nextElementSibling;
    if (existing && existing.classList.contains("v8-origami-card")) {
      existing.remove();
      return;
    }
    document.querySelectorAll(".v8-origami-card").forEach((c) => c.remove());
    const card = document.createElement("div");
    card.className = "v8-origami-card";
    let tone = "追问黑盒";
    card.innerHTML = `
      <div class="v8-origami-quote">针对：「${esc(quote.slice(0, 46))}」</div>
      <div class="v8-origami-tones">
        <button class="mini-pill dark" data-ot="追问黑盒">追问黑盒</button>
        <button class="mini-pill" data-ot="温和试探">温和试探</button>
        <button class="mini-pill" data-ot="直接亮底牌">直接亮底牌</button>
      </div>
      <input class="field-input" placeholder="直呼输入法补充一句你的顾虑…" style="margin-bottom:8px;" />
      <div style="display:flex;justify-content:flex-end;gap:8px;">
        <button class="btn-pill-quiet">收起</button>
        <button class="btn-pill-dark" style="height:36px;padding:0 16px;font-size:13px;">发出去</button>
      </div>
    `;
    card.querySelectorAll("[data-ot]").forEach((t) => {
      t.addEventListener("click", () => {
        tone = t.dataset.ot;
        card.querySelectorAll("[data-ot]").forEach((o) => o.classList.toggle("dark", o === t));
        haptic("tick");
      });
    });
    card.querySelector(".btn-pill-quiet").addEventListener("click", () => card.remove());
    card.querySelector(".btn-pill-dark").addEventListener("click", () => {
      const extra = card.querySelector("input").value.trim();
      card.remove();
      sendBioMessage(`关于「${quote.slice(0, 36)}」（${tone}）：${extra || "展开最关键的漏洞和现实问话"}`, "");
    });
    parent.after(card);
    card.querySelector("input").focus();
    haptic("tap");
  }

  function handleBioStaggeredReply(payload) {
    const oldThinking = $("bioThinkingRow");
    if (oldThinking) oldThinking.remove();
    if (!payload || !payload.ok) {
      toast((payload && payload.reason) || "回复失败");
      return;
    }
    const stream = $("bioChatStream");
    const bubbles = Array.isArray(payload.bubbles) ? payload.bubbles : [payload.content || ""];
    if (!stream || !bubbles.length) return;
    activeDraftOrigin = String(bubbles[bubbles.length - 1] || "").slice(0, 42) || "自由补充";
    if (payload.messageId && payload.xray) { bioXrayMap.set(payload.messageId, payload.xray); lastBioXray = payload.xray; }
    const appendPendingActions = () => {
      const pending = Array.isArray(payload.pendingActions) ? payload.pendingActions : [];
      if (!pending.length) return;
      pending.forEach((a) => {
        const strip = document.createElement("div");
        strip.className = "v8-dispatch-strip";
        strip.innerHTML = `<div class="v8-dispatch-title">建议动作 · ${esc(a.title || a.type)}</div><div class="v8-dispatch-reason">${esc(a.value || "")}${a.reason ? ` ｜ ${esc(a.reason)}` : ""}</div><div class="v8-dispatch-btns"><button class="mini-pill dark" data-ok="1">执行</button><button class="mini-pill" data-ok="0">驳回</button></div>`;
        strip.querySelectorAll("button").forEach((b) => {
          b.addEventListener("click", () => {
            if (B && B.bioApplyDispatchAction) B.bioApplyDispatchAction(JSON.stringify(a), b.dataset.ok === "1");
            strip.remove();
          });
        });
        stream.appendChild(strip);
      });
      stream.scrollTop = stream.scrollHeight;
    };
    const appendBubble = (text, showPill) => {
      const row = document.createElement("div");
      row.className = "v8-bubble-row assistant";
      const div = document.createElement("div");
      div.className = "bio-bubble assistant";
      div.textContent = text;
      div.addEventListener("click", () => toggleOrigamiAnnotate(div, text));
      row.appendChild(div);
      if (showPill && payload.xray) {
        const pill = document.createElement("button");
        pill.className = "v8-xray-pill";
        pill.textContent = "X光";
        pill.addEventListener("click", (e) => { e.stopPropagation(); openBioXray(payload.xray); });
        row.appendChild(pill);
      }
      stream.appendChild(row);
      stream.scrollTop = stream.scrollHeight;
    };
    appendBubble(bubbles[0], bubbles.length === 1);
    if (bubbles.length > 1) {
      setTimeout(() => { appendBubble(bubbles.slice(1).join(" "), true); appendPendingActions(); }, 850);
    } else {
      appendPendingActions();
    }
  }

  function openBioXray(x) {
    const tom = x.tom || {};
    const ammo = x.fourSourceAmmo || {};
    const edges = Array.isArray(x.extractedEdges) ? x.extractedEdges : [];
    const fixed = Array.isArray(x.accFixed) ? x.accFixed : [];
    const autoEx = Array.isArray(x.autoExecuted) ? x.autoExecuted : [];
    const errLine = x.errorTrace ? `<div class="bio-xray-block" style="background:#FBEAE6;color:#9A2C1B;"><strong>异常链路追踪（未静默吞错）</strong>${esc(x.errorTrace)}</div>` : "";
    $("bioXrayBody").innerHTML = [
      errLine,
      `<div class="bio-xray-block"><strong>1. LLM 原生内心推理 · ${esc(x.modelUsed || "unknown")}</strong>状态：${x.parsedFromJson ? "真JSON结构化" : x.errorTrace ? "真实报错暴露" : "宽容降级"} ｜ 模态：${esc(x.modality || "")} ｜ 重试：${x.retryCount || 0}次<br/>${esc(x.innerOs || "（无推理返回）")}</div>`,
      `<div class="bio-xray-block"><strong>2. 四源热点实时弹药</strong>用量：${esc(ammo.usage || "无")}<br/>笔记：${esc(ammo.obsidian || "未绑定")}<br/>进程/双时态：${esc(ammo.processAndEdges || "无")}<br/>特质/闪回：${esc(ammo.traitsAndFar || "无")}</div>`,
      `<div class="bio-xray-block"><strong>3. 思维特质与双时态更新</strong>特质信号：${esc(x.traitSignal || "本轮无")}<br/>边更新：${edges.length ? edges.map((i) => esc(i)).join("；") : "无"}<br/>ToM：电量 ${esc(tom.energy ?? "-")} ｜ 防御 ${esc(tom.defensiveness ?? "-")} ｜ 连续附和 ${esc(tom.agreementStreak ?? 0)}</div>`,
      `<div class="bio-xray-block"><strong>4. 调度动作回执与 ACC 审计</strong>自动执行：${autoEx.length ? autoEx.map((i) => esc(i)).join("；") : "无"}<br/>熔断：${x.accBreaker ? "已触发" : "未触发"} ｜ 修正：${esc(fixed.join(", ") || "无")}<br/>现实回执：${x.receiptPtr ? esc(x.receiptPtr) : "无（progress=0）"}</div>`,
    ].filter(Boolean).join("");
    openSheet("sheetBioXray");
  }

  // === 3-Tier GPU Optical Lens Scrub Engine (Plates 85 / 88 / 89 / 90) ===
  const OPTICAL_SIGMA = 68;
  function gaussWeight(dist) {
    return Math.exp(-(dist * dist) / (2 * OPTICAL_SIGMA * OPTICAL_SIGMA));
  }

  function openOpticalAsk(origin, title, items) {
    $("optAskOrigin").textContent = origin || "起因 · 顺手一问";
    $("optAskTitle").textContent = title || "此刻最想先碰哪一步？";
    const evBox = $("optAskEvidence");
    if (evBox) {
      const bio = (state.data && state.data.bio) || {};
      const evs = [];
      const factLine = parseBoardSection(bio.activeBoard || "", "已查黑盒底牌");
      if (factLine) evs.push(`① ${factLine.slice(0, 18)}`);
      const topP = Array.isArray(bio.processes) && bio.processes[0];
      if (topP && topP.exitProofSpec) evs.push(`② ${String(topP.exitProofSpec).slice(0, 18)}`);
      evBox.innerHTML = evs.map((s) => `<span class="v8-opt-evidence-chip">${esc(s)}</span>`).join("");
    }
    const list = (items && items.length ? items : ["先看 3 个坑", "拟 1 句问话", "交棒 Gemini", "先放着"]).slice(0, 5);
    const track = $("optHLensTrack");
    track.innerHTML = list.map((txt, i) => `<button class="v8-hlens-item" data-oi="${i}">${esc(txt)}</button>`).join("");
    let activeIdx = Math.min(1, list.length - 1);
    const itemW = 126;
    const applyLayout = (offsetPx) => {
      const center = (list.length - 1) * itemW / 2;
      const tx = center - offsetPx;
      track.style.transform = `translate3d(${tx}px, 0, 0)`;
      let best = 0; let bestDist = 1e9;
      track.querySelectorAll(".v8-hlens-item").forEach((el, i) => {
        const d = Math.abs(i * itemW - offsetPx);
        if (d < bestDist) { bestDist = d; best = i; }
        const g = gaussWeight(d);
        el.style.transform = `scale(${0.86 + g * 0.28})`;
        el.style.opacity = String(0.45 + g * 0.55);
      });
      if (best !== activeIdx) { activeIdx = best; haptic("tick"); }
      $("optAskPreview").textContent = `当前指令 · ${list[activeIdx]}`;
    };
    let curOff = activeIdx * itemW;
    applyLayout(curOff);
    let dragging = false; let startX = 0; let startOff = curOff;
    const wrap = $("optHLensWrap");
    wrap.onpointerdown = (e) => { dragging = true; startX = e.clientX; startOff = curOff; wrap.setPointerCapture(e.pointerId); };
    wrap.onpointermove = (e) => {
      if (!dragging) return;
      curOff = Math.max(0, Math.min((list.length - 1) * itemW, startOff - (e.clientX - startX)));
      applyLayout(curOff);
    };
    wrap.onpointerup = () => {
      dragging = false;
      curOff = Math.round(curOff / itemW) * itemW;
      applyLayout(curOff);
    };
    wrap.onpointercancel = () => { dragging = false; };
    track.querySelectorAll(".v8-hlens-item").forEach((el) => {
      el.addEventListener("click", () => { curOff = Number(el.dataset.oi) * itemW; applyLayout(curOff); });
    });
    const slotMoves = ["先看这 3 个坑", "拟 1 句问话", "直接找反证", "先理依赖链"];
    const slotPaces = ["今晚再问", "立刻核查", "明天上午", "先放 1 天"];
    let slotMoveIdx = 0; let slotPaceIdx = 0;
    if ($("btnOptSlotMove")) {
      $("btnOptSlotMove").textContent = `${slotMoves[0]} ▾`;
      $("btnOptSlotMove").onclick = () => {
        slotMoveIdx = (slotMoveIdx + 1) % slotMoves.length;
        $("btnOptSlotMove").textContent = `${slotMoves[slotMoveIdx]} ▾`;
        haptic("tick");
      };
    }
    if ($("btnOptSlotPace")) {
      $("btnOptSlotPace").textContent = `${slotPaces[0]} ▾`;
      $("btnOptSlotPace").onclick = () => {
        slotPaceIdx = (slotPaceIdx + 1) % slotPaces.length;
        $("btnOptSlotPace").textContent = `${slotPaces[slotPaceIdx]} ▾`;
        haptic("tick");
      };
    }
    $("btnOptAskSend").onclick = () => {
      const extra = $("inputOptAsk").value.trim();
      const slotPrefix = $("btnOptSlotMove") ? `（${slotMoves[slotMoveIdx]} · ${slotPaces[slotPaceIdx]}）` : "";
      closeSheet("sheetOpticalAsk");
      switchTab("chat");
      sendBioMessage(`${list[activeIdx]}${slotPrefix}${extra ? "：" + extra : ""}`, "");
      $("inputOptAsk").value = "";
    };
    openSheet("sheetOpticalAsk");
  }

  function openOpticalArc() {
    const bio = (state.data && state.data.bio) || {};
    const procTitles = (bio.processes || []).map((p) => p.title);
    const items = [...new Set([...procTitles, "拟 1 句问 HR", "看 3 个坑", "查外部口径", "交棒 Gemini", "记入灵感泊位", "复盘拖延", "回执销账"])].slice(0, 12);
    const box = $("optArcItems");
    box.innerHTML = items.map((t, i) => `<div class="v8-arc-item" data-ai="${i}">${esc(t.slice(0, 10))}</div>`).join("");
    let activeIdx = Math.floor(items.length / 2);
    const applyArc = (focusFloat) => {
      const nodes = box.querySelectorAll(".v8-arc-item");
      nodes.forEach((el, i) => {
        const diff = i - focusFloat;
        const y = 136 + diff * 36;
        const x = -Math.max(0, 1 - Math.abs(diff) * 0.25) * 26;
        const g = gaussWeight(Math.abs(diff) * 44);
        el.style.transform = `translate3d(${x}px, ${y}px, 0) scale(${0.82 + g * 0.28})`;
        el.style.opacity = Math.abs(diff) > 3.6 ? "0" : String(0.35 + g * 0.65);
        el.classList.toggle("focused", i === Math.round(focusFloat));
      });
      const idx = Math.max(0, Math.min(items.length - 1, Math.round(focusFloat)));
      if (idx !== activeIdx) { activeIdx = idx; haptic("tick"); }
      $("optArcFocusLabel").textContent = `聚焦 · ${items[activeIdx]}`;
    };
    let curF = activeIdx;
    applyArc(curF);
    const rail = $("optArcRail");
    let down = false; let sy = 0; let sf = curF;
    rail.onpointerdown = (e) => { down = true; sy = e.clientY; sf = curF; rail.setPointerCapture(e.pointerId); };
    rail.onpointermove = (e) => {
      if (!down) return;
      curF = Math.max(0, Math.min(items.length - 1, sf - (e.clientY - sy) / 36));
      applyArc(curF);
    };
    rail.onpointerup = () => { down = false; curF = Math.round(curF); applyArc(curF); };
    rail.onpointercancel = () => { down = false; };
    $("btnOptArcSend").onclick = () => {
      const extra = $("inputOptArc").value.trim();
      closeSheet("sheetOpticalArc");
      switchTab("chat");
      sendBioMessage(`${items[activeIdx]}${extra ? "：" + extra : ""}`, "");
      $("inputOptArc").value = "";
    };
    openSheet("sheetOpticalArc");
  }

  function openOpticalField() {
    const bio = (state.data && state.data.bio) || {};
    const procTitles = (bio.processes || []).slice(0, 3).map((p) => ({ label: p.title.slice(0, 6), act: "chat", prompt: `聚焦推进「${p.title}」，给我唯一物理下一步` }));
    const preset = [
      ...procTitles,
      { label: "查外部口径", act: "chat", prompt: "帮我拆解当前最模糊的外部政策/合同黑盒" },
      { label: "问话原话", act: "chat", prompt: "拟 1 句温和但能问出真话的核验原话" },
      { label: "航道验收", act: "mod", code: "VERIFY_COMPASS" },
      { label: "统筹排兵", act: "mod", code: "SCHEDULE_CMD" },
      { label: "灵感泊位", act: "sheet", id: "sheetBioParking" },
      { label: "全脑X光", act: "xray" },
      { label: "Gemini", act: "gemini" },
      { label: "回执销账", act: "sheet", id: "sheetBioReceipt" },
      { label: "轻休模式", act: "sheet", id: "sheetMeditate" },
      { label: "弧轨速选", act: "arc" },
    ].slice(0, 12);
    const grid = $("optFieldGrid");
    grid.innerHTML = preset.map((it, i) => `<div class="v8-field-node" data-fi="${i}">${esc(it.label)}</div>`).join("");
    const surface = $("optFieldSurface");
    const lens = $("optFieldLens");
    let hitIdx = -1;
    const updateLens = (cx, cy) => {
      const sr = surface.getBoundingClientRect();
      lens.style.opacity = "1";
      lens.style.transform = `translate3d(${cx - sr.left}px, ${cy - sr.top}px, 0)`;
      let best = -1; let bestD = 1e9;
      grid.querySelectorAll(".v8-field-node").forEach((el, i) => {
        const r = el.getBoundingClientRect();
        const d = Math.hypot(cx - (r.left + r.width / 2), cy - (r.top + r.height / 2));
        if (d < bestD) { bestD = d; best = i; }
        const g = gaussWeight(d);
        el.style.transform = `scale(${0.92 + g * 0.34})`;
        el.style.opacity = String(0.45 + g * 0.55);
      });
      if (best !== hitIdx && bestD < 92) {
        hitIdx = best;
        haptic("tick");
        $("optFieldPreview").textContent = `松手直达 · ${preset[hitIdx].label}`;
      }
    };
    const triggerNode = (idx) => {
      $("sheetOpticalField").classList.remove("open");
      if (idx < 0 || !preset[idx]) return;
      const item = preset[idx];
      if (item.act === "chat") { switchTab("chat"); sendBioMessage(item.prompt, ""); }
      else if (item.act === "mod") { activeModalityCode = item.code; switchTab("chat"); toast(`已切换模态：${item.label}`); }
      else if (item.act === "sheet") openSheet(item.id);
      else if (item.act === "xray") { if (lastBioXray) openBioXray(lastBioXray); else toast("先发 1 句对话即可看 X 光"); }
      else if (item.act === "gemini") B && B.bioHandoffGeminiTicket && B.bioHandoffGeminiTicket("", "");
      else if (item.act === "arc") openOpticalArc();
    };
    surface.onpointerdown = (e) => { updateLens(e.clientX, e.clientY); surface.setPointerCapture(e.pointerId); };
    surface.onpointermove = (e) => { if (e.buttons || e.pointerType === "touch") updateLens(e.clientX, e.clientY); };
    surface.onpointerup = () => { lens.style.opacity = "0"; if (hitIdx >= 0) triggerNode(hitIdx); hitIdx = -1; };
    surface.onpointercancel = () => { lens.style.opacity = "0"; hitIdx = -1; };
    $("sheetOpticalField").classList.add("open");
    haptic("tap");
  }

  function renderBioHippocampus(bio) {
    const fs = bio.fadeStats || {};
    $("bioHippoSummary").textContent = `数据库表：${bio.sqliteTableCount || 11} 张 ｜ 热/冷印迹：${fs.hotCount ?? 0}/${fs.coldCount ?? 0} ｜ DMN 静默撤回：${bio.silentReclaimRate ?? 100}% ｜ 底色：${bio.limbicWords || "平稳"}`;
    const scenes = bio.scenes || [];
    $("bioHippoScenes").innerHTML = `<div class="engine-group-title">场景印迹 MemScene（* 置顶 / ^N 命中）</div>` +
      (scenes.length ? scenes.map((s) => `<div class="bio-hippo-row"><span>${s.pinned ? "*" : "^" + s.hitCount} ${esc(s.topic)}：${esc(s.summary)}</span><button class="mini-pill" data-pin-id="${esc(s.id)}" data-pin-next="${s.pinned ? "0" : "1"}">${s.pinned ? "取消*" : "钉死*"}</button></div>`).join("") : `<div style="font-size:12px;color:var(--ink-3);">暂无巩固印迹</div>`);
    $("bioHippoScenes").querySelectorAll("[data-pin-id]").forEach((b) => {
      b.addEventListener("click", () => B && B.bioPinScene && B.bioPinScene(b.dataset.pinId, b.dataset.pinNext === "1"));
    });
    const contra = bio.contradictions || [];
    $("bioHippoContradictions").innerHTML = `<div class="engine-group-title">双时态失效边 / 翻供审计</div>` +
      (contra.length ? contra.map((c) => `<div class="bio-hippo-row"><span>${esc(c.subject)}${esc(c.predicate)}：旧「${esc(c.oldVal)}」已标失效</span></div>`).join("") : `<div style="font-size:12px;color:var(--ink-3);">暂无口径翻供记录</div>`);
    const tbs = bio.tombstones || [];
    $("bioHippoTombstones").innerHTML = `<div class="engine-group-title">墓碑防复学</div>` +
      (tbs.length ? tbs.map((t) => `<div class="bio-hippo-row"><span>✕ ${esc(t.pattern)}</span><span style="color:var(--ink-3);">${esc(t.reason || "")}</span></div>`).join("") : `<div style="font-size:12px;color:var(--ink-3);">暂无墓碑</div>`);
  }

  let activeDossierProcId = "";

  function renderCaseDossier(procId) {
    const bio = (state.data && state.data.bio) || {};
    const proc = (bio.processes || []).find((p) => p.id === procId);
    if (!proc) return;
    activeDossierProcId = procId;
    if ($("dossierTitle")) $("dossierTitle").textContent = proc.title || "事务卷宗";
    const meta = [];
    meta.push(`<span class="v10-meta-chip">${esc(proc.windowLabel || "随时")}</span>`);
    meta.push(`<span class="v10-meta-chip">${esc(proc.contextLabel || "任意场景")}</span>`);
    if (proc.waitingFor) meta.push(`<span class="v10-meta-chip wait">等${esc(proc.waitingFor)}回复</span>`);
    if ($("dossierMetaRow")) $("dossierMetaRow").innerHTML = meta.join("");
    const dos = proc.dossier || {};
    const sec = (title, arr, emptyTxt) =>
      `<div class="v10-dossier-sec"><div class="v10-dossier-sec-title">${title}</div>${(Array.isArray(arr) && arr.length) ? arr.map((x) => `<div class="v10-dossier-line">· ${esc(x)}</div>`).join("") : `<div class="v10-dossier-line" style="color:var(--ink-3);">${emptyTxt}</div>`}</div>`;
    if ($("dossierBody")) {
      $("dossierBody").innerHTML = [
        sec("已知硬事实", dos.knownFacts, "暂无线索，可在上方补录"),
        sec("待破黑盒", dos.openUnknowns, "暂无未查明项"),
        sec("已排除死路（不重复踩坑）", dos.failedPaths, "暂无"),
        sec("待验关口 / 下一步", dos.nextCheckpoints, proc.exitProofSpec || "拿到 1 条可验证回执"),
      ].join("");
    }
  }

  function openCaseDossier(procId) {
    renderCaseDossier(procId);
    openSheet("sheetCaseDossier");
  }

  function renderBioParking(bio) {
    const list = bio.parkingLot || [];
    $("bioParkingHint").textContent = bio.parkingOpen ? "已过 21:30，现在可以开箱审视" : "21:30 前保持静默收容，避免打断主线";
    $("bioParkingItems").innerHTML = list.length ? list.map((l) => `<div class="bio-hippo-row"><span>${esc(l)}</span></div>`).join("") : `<div style="font-size:12px;color:var(--ink-3);">停车场是空的</div>`;
  }

  function bindBioEvents() {
    // 81: Living Orb & 3 Satellites & Anchor Card
    if ($("btnV8CoreOrb")) $("btnV8CoreOrb").addEventListener("click", openV8Orbit);
    if ($("btnV8OrbitFromP02")) $("btnV8OrbitFromP02").addEventListener("click", openV8Orbit);
    if ($("btnV8SatBoard")) $("btnV8SatBoard").addEventListener("click", () => {
      switchTab("p02");
      if ($("btnV8ModeFree")) $("btnV8ModeFree").click();
    });
    if ($("btnV8SatGemini")) $("btnV8SatGemini").addEventListener("click", () => {
      const q = ($("inputBioMsg") && $("inputBioMsg").value.trim()) || "";
      if (B && B.bioHandoffGemini) B.bioHandoffGemini(q);
    });
    if ($("btnV8SatParking")) $("btnV8SatParking").addEventListener("click", () => {
      renderBioParking((state.data && state.data.bio) || {});
      openSheet("sheetBioParking");
    });
    if ($("v8AnchorCard")) $("v8AnchorCard").addEventListener("click", () => {
      $("bioBoardCard").classList.toggle("hidden");
      haptic("tick");
    });

    // 82: Full-Screen Orbital Brain Hub
    if ($("btnV8OrbitClose")) $("btnV8OrbitClose").addEventListener("click", closeV8Orbit);
    if ($("btnV8OrbitRest")) $("btnV8OrbitRest").addEventListener("click", () => {
      closeV8Orbit();
      openSheet("sheetMeditate");
    });
    document.querySelectorAll("[data-v8-orbit]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const act = btn.dataset.v8Orbit;
        closeV8Orbit();
        if (act === "board") {
          switchTab("p02");
          if ($("btnV8ModeFree")) $("btnV8ModeFree").click();
        }
        else if (act === "live") B && B.bioHandoffGemini && B.bioHandoffGemini("");
        else if (act === "deep") B && B.bioHandoffGemini && B.bioHandoffGemini("请针对当前核心锚点深度核查外部政策/合同细节与隐蔽坑点");
        else if (act === "xray") {
          if (lastBioXray) openBioXray(lastBioXray);
          else toast("先发 1 句对话即可查看思维透视");
        } else if (act === "parking") {
          renderBioParking((state.data && state.data.bio) || {});
          openSheet("sheetBioParking");
        } else if (act === "hippo") {
          renderBioHippocampus((state.data && state.data.bio) || {});
          openSheet("sheetBioHippo");
        }
      });
    });

    // 83: DMN Frosted Proactive Card Actions (btnBioDmnPeek upgraded below to Optical Ask)
    if ($("btnBioDmnChat")) $("btnBioDmnChat").addEventListener("click", () => {
      const txt = ($("bioDmnText") && $("bioDmnText").textContent) || "";
      switchTab("chat");
      if (typeof window.__v10SwitchBrainSub === "function") window.__v10SwitchBrainSub("chat");
      if ($("inputBioMsg")) { $("inputBioMsg").value = txt ? `关于刚才那句「${txt.slice(0, 18)}」，咱们细聊下` : ""; $("inputBioMsg").focus(); }
    });
    if ($("btnBioDmnSnooze")) $("btnBioDmnSnooze").addEventListener("click", () => {
      const topic = $("btnBioDmnSnooze").dataset.topic || "";
      if (topic && B && B.bioSnoozeDmn) B.bioSnoozeDmn(topic);
      else $("bioDmnStrip").classList.add("hidden");
    });

    // V10-101/102 Matters Editorial Parallax Horizon Rail (主线 ｜ 全景 ｜ 印章)
    const switchMattersSubView = (mode) => {
      const isMain = mode === "main";
      const isBento = mode === "bento";
      const isStamp = mode === "stamp";
      if ($("btnV8ModeDeep")) $("btnV8ModeDeep").classList.toggle("active", isMain);
      if ($("btnV8ModeFree")) $("btnV8ModeFree").classList.toggle("active", isBento);
      if ($("btnMattersStampTab")) $("btnMattersStampTab").classList.toggle("active", isStamp);
      if ($("v8DeepView")) $("v8DeepView").classList.toggle("hidden", !isMain);
      if ($("v8BentoView")) $("v8BentoView").classList.toggle("hidden", !isBento);
      if ($("v10StampView")) $("v10StampView").classList.toggle("hidden", !isStamp);
      if ($("v10MattersCanopy")) {
        const shift = isStamp ? "-16%" : isBento ? "-8%" : "0%";
        $("v10MattersCanopy").style.transform = `translate3d(${shift}, 0, 0)`;
      }
      haptic("tick");
    };
    if ($("btnV8ModeDeep")) $("btnV8ModeDeep").addEventListener("click", () => switchMattersSubView("main"));
    if ($("btnV8ModeFree")) $("btnV8ModeFree").addEventListener("click", () => switchMattersSubView("bento"));
    if ($("btnMattersStampTab")) $("btnMattersStampTab").addEventListener("click", () => switchMattersSubView("stamp"));
    if ($("btnV8BentoReceipt")) $("btnV8BentoReceipt").addEventListener("click", () => openSheet("sheetBioReceipt"));
    if ($("btnV10StampReceipt")) $("btnV10StampReceipt").addEventListener("click", () => openSheet("sheetBioReceipt"));
    if ($("btnStampOpenReceipt")) $("btnStampOpenReceipt").addEventListener("click", () => openSheet("sheetBioReceipt"));
    if ($("btnV10CompassGemini")) $("btnV10CompassGemini").addEventListener("click", () => B && B.bioHandoffGeminiTicket && B.bioHandoffGeminiTicket("", ""));
    if ($("btnV10TapCase")) $("btnV10TapCase").addEventListener("click", () => switchMattersSubView("main"));
    if ($("btnV10TapMood")) $("btnV10TapMood").addEventListener("click", () => { switchTab("chat"); switchBrainSubView("star"); });

    // V9-92 Global Compass Hub Drawer (right bottom ◎ button)
    if ($("btnOpenHubDrawer")) $("btnOpenHubDrawer").addEventListener("click", () => openSheet("sheetHubDrawer"));
    if ($("btnHubOpenSearch")) $("btnHubOpenSearch").addEventListener("click", () => {
      closeSheet("sheetHubDrawer");
      openSheet("sheetSearch");
      setTimeout(() => { $("inputGlobalSearch").focus(); runFuzzySearch(); }, 80);
    });
    if ($("btnHubOpenFullGuard")) $("btnHubOpenFullGuard").addEventListener("click", () => {
      closeSheet("sheetHubDrawer");
      switchTab("p03");
    });
    if ($("btnHubRestoreColor")) $("btnHubRestoreColor").addEventListener("click", () => B && B.bioRestoreColorNow && B.bioRestoreColorNow());
    if ($("btnHubBypass30m")) $("btnHubBypass30m").addEventListener("click", () => B && B.bioGrantCurfewBypass30m && B.bioGrantCurfewBypass30m());
    if ($("btnHubAiConfig")) $("btnHubAiConfig").addEventListener("click", () => {
      closeSheet("sheetHubDrawer");
      openEngineAtFold("foldAi");
    });
    if ($("btnHubQuickGemini")) $("btnHubQuickGemini").addEventListener("click", () => {
      closeSheet("sheetHubDrawer");
      B && B.bioHandoffGeminiTicket && B.bioHandoffGeminiTicket("", "");
    });
    if ($("btnHubQuickIdea")) $("btnHubQuickIdea").addEventListener("click", () => {
      closeSheet("sheetHubDrawer");
      renderBioParking((state.data && state.data.bio) || {});
      openSheet("sheetBioParking");
    });
    if ($("btnHubQuickMeditate")) $("btnHubQuickMeditate").addEventListener("click", () => {
      closeSheet("sheetHubDrawer");
      $("breathClockLbl").textContent = fmtMmSs(state.medDurationSec);
      openSheet("sheetMeditate");
    });
    if ($("btnHubQuickField")) $("btnHubQuickField").addEventListener("click", () => {
      closeSheet("sheetHubDrawer");
      openOpticalField();
    });

    // P0-3 / v28.5 Inbound Gemini Pending Confirmation Actions
    if ($("btnGpApplyTrimmed")) $("btnGpApplyTrimmed").addEventListener("click", () => B && B.bioConfirmGeminiReturn && B.bioConfirmGeminiReturn("apply_trimmed"));
    if ($("btnGpApply")) $("btnGpApply").addEventListener("click", () => B && B.bioConfirmGeminiReturn && B.bioConfirmGeminiReturn("apply"));
    if ($("btnGpSaveOnly")) $("btnGpSaveOnly").addEventListener("click", () => B && B.bioConfirmGeminiReturn && B.bioConfirmGeminiReturn("save_only"));
    if ($("btnGpIgnore")) $("btnGpIgnore").addEventListener("click", () => B && B.bioConfirmGeminiReturn && B.bioConfirmGeminiReturn("ignore"));

    // v28.5 Tactical Briefing collapse toggle & Case Dossier / Inbox bindings
    if ($("btnToggleBriefing")) $("btnToggleBriefing").addEventListener("click", () => {
      const card = $("v10BriefingCard");
      const body = $("v10BriefingBody");
      if (!card || !body) return;
      const opening = body.classList.contains("hidden");
      body.classList.toggle("hidden", !opening);
      card.classList.toggle("open", opening);
      haptic("tick");
    });
    if ($("btnInboxSubmitClue")) $("btnInboxSubmitClue").addEventListener("click", () => {
      const val = ($("inputInboxClue") && $("inputInboxClue").value.trim()) || "";
      if (!val) { toast("先输入 1 条线索或对方回复"); return; }
      $("inputInboxClue").value = "";
      if (B && B.bioIngestClue) B.bioIngestClue(val, "");
    });
    if ($("btnDossierAddClue")) $("btnDossierAddClue").addEventListener("click", () => {
      const val = ($("inputDossierClue") && $("inputDossierClue").value.trim()) || "";
      if (!val) { toast("先写 1 条新事实或未知点"); return; }
      $("inputDossierClue").value = "";
      if (B && B.bioIngestClue) B.bioIngestClue(val, activeDossierProcId);
    });
    if ($("btnDossierDistill")) $("btnDossierDistill").addEventListener("click", () => {
      if (!activeDossierProcId) return;
      toast("正在用文档模型蒸馏卷宗…");
      if (B && B.bioDistillDossier) B.bioDistillDossier(activeDossierProcId);
    });
    document.querySelectorAll("#sheetCaseDossier [data-gm-mode]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const mode = btn.dataset.gmMode || "SCOUT_BLACKBOX";
        closeSheet("sheetCaseDossier");
        if (B && B.bioHandoffGeminiWithMode) B.bioHandoffGeminiWithMode("", activeDossierProcId, mode);
      });
    });

    // Sleep tab & Braun Organ Deck actions
    if ($("btnBrainTopOrbit")) $("btnBrainTopOrbit").addEventListener("click", openV8Orbit);
    if ($("btnBrainCoreMemory")) $("btnBrainCoreMemory").addEventListener("click", () => {
      if ($("btnOpenCoreMemory")) $("btnOpenCoreMemory").click();
    });
    if ($("btnSleepConsolidateTab")) $("btnSleepConsolidateTab").addEventListener("click", () => B && B.bioRunSleepConsolidation && B.bioRunSleepConsolidation());
    if ($("btnUndoAutoReconcile")) $("btnUndoAutoReconcile").addEventListener("click", () => B && B.bioUndoLastReconcile && B.bioUndoLastReconcile());
    if ($("toggleBraunDmn")) $("toggleBraunDmn").addEventListener("click", () => {
      const next = !$("toggleBraunDmn").classList.contains("on");
      $("toggleBraunDmn").classList.toggle("on", next);
      if (B && B.bioSetPluginToggle) B.bioSetPluginToggle("dmn_wander", next);
    });
    if ($("btnBraunGeminiBridge")) $("btnBraunGeminiBridge").addEventListener("click", () => B && B.bioHandoffGeminiTicket && B.bioHandoffGeminiTicket("", ""));
    if ($("btnBraunObsidian")) $("btnBraunObsidian").addEventListener("click", () => openEngineAtFold("foldAi"));
    if ($("btnOpenAiGatewayFromBrain")) $("btnOpenAiGatewayFromBrain").addEventListener("click", () => openEngineAtFold("foldAi"));
    document.querySelectorAll("#v10EngineSlider .v10-vernier-opt").forEach((opt) => {
      opt.addEventListener("click", () => {
        const eng = opt.dataset.eng;
        if (eng === "gemini") {
          B && B.bioHandoffGeminiTicket && B.bioHandoffGeminiTicket("", "");
          return;
        }
        chatForceSystem2 = (eng === "deep");
        updateChatRolePill();
        haptic("tick");
      });
    });

    // Existing bio contract bindings
    if ($("btnToggleBioBoard")) $("btnToggleBioBoard").addEventListener("click", () => {
      bioBoardCollapsed = !bioBoardCollapsed;
      $("bioBoardPre").classList.toggle("collapsed", bioBoardCollapsed);
    });
    if ($("btnBioSleepNow")) $("btnBioSleepNow").addEventListener("click", () => B && B.bioRunSleepConsolidation && B.bioRunSleepConsolidation());
    if ($("btnBioHippoSleep")) $("btnBioHippoSleep").addEventListener("click", () => B && B.bioRunSleepConsolidation && B.bioRunSleepConsolidation());
    if ($("btnOpenBioHippo")) $("btnOpenBioHippo").addEventListener("click", () => {
      renderBioHippocampus((state.data && state.data.bio) || {});
      openSheet("sheetBioHippo");
    });
    if ($("btnBioReceiptOpen")) $("btnBioReceiptOpen").addEventListener("click", () => openSheet("sheetBioReceipt"));
    if ($("btnBioReceiptSubmit")) $("btnBioReceiptSubmit").addEventListener("click", () => {
      const m = $("inputReceiptMatter").value.trim();
      const s = $("inputReceiptSummary").value.trim();
      if (B && B.bioSubmitReceipt) B.bioSubmitReceipt(m, s);
      $("inputReceiptSummary").value = "";
      closeSheet("sheetBioReceipt");
    });
    if ($("btnBioReceiptToggle")) $("btnBioReceiptToggle").addEventListener("click", () => {
      $("bioReceiptRow").classList.toggle("hidden");
    });
    if ($("btnBioSend")) $("btnBioSend").addEventListener("click", () => {
      const text = $("inputBioMsg").value.trim();
      if (!text) return;
      const rc = ($("inputBioReceiptPtr") && $("inputBioReceiptPtr").value.trim()) || "";
      $("inputBioMsg").value = "";
      if ($("inputBioReceiptPtr")) $("inputBioReceiptPtr").value = "";
      if ($("bioReceiptRow")) $("bioReceiptRow").classList.add("hidden");
      if ($("btnExpandDraft")) $("btnExpandDraft").classList.add("hidden");
      sendBioMessage(text, rc);
    });
    // Home quick actions & DMN Optical Focus
    if ($("btnHomeGoChat")) $("btnHomeGoChat").addEventListener("click", () => { switchTab("chat"); switchBrainSubView("chat"); });
    if ($("btnHomeOpenReceipt")) $("btnHomeOpenReceipt").addEventListener("click", () => openSheet("sheetBioReceipt"));
    if ($("btnHomeSendGemini")) $("btnHomeSendGemini").addEventListener("click", () => B && B.bioHandoffGeminiTicket && B.bioHandoffGeminiTicket("", ""));
    if ($("btnBioDmnPeek")) $("btnBioDmnPeek").addEventListener("click", () => {
      const topic = ($("bioDmnTopic") && $("bioDmnTopic").textContent) || "顺手一问";
      const txt = ($("bioDmnText") && $("bioDmnText").textContent) || "此刻最想先碰哪一步？";
      openOpticalAsk(topic, txt, ["先看 3 个坑", "拟 1 句问话", "交棒 Gemini", "今晚再碰", "先放着"]);
    });
    // Brain 4-chapter Editorial Horizon Rail (对话 ｜ 记忆星盘 ｜ 器官仪 ｜ 睡眠志)
    const switchBrainSubView = (mode) => {
      const m = (mode === "hub") ? "organs" : (mode || "chat");
      if ($("btnBrainSubChat")) $("btnBrainSubChat").classList.toggle("active", m === "chat");
      if ($("btnBrainSubStar")) $("btnBrainSubStar").classList.toggle("active", m === "star");
      if ($("btnBrainSubHub")) $("btnBrainSubHub").classList.toggle("active", m === "organs");
      if ($("btnBrainSubSleep")) $("btnBrainSubSleep").classList.toggle("active", m === "sleep");
      if ($("brainChatSubView")) $("brainChatSubView").classList.toggle("hidden", m !== "chat");
      if ($("brainStarSubView")) $("brainStarSubView").classList.toggle("hidden", m !== "star");
      if ($("brainHubSubView")) $("brainHubSubView").classList.toggle("hidden", m !== "organs");
      if ($("brainSleepSubView")) $("brainSleepSubView").classList.toggle("hidden", m !== "sleep");
      haptic("tick");
    };
    window.__v10SwitchBrainSub = switchBrainSubView;
    if ($("btnBrainSubChat")) $("btnBrainSubChat").addEventListener("click", () => switchBrainSubView("chat"));
    if ($("btnBrainSubStar")) $("btnBrainSubStar").addEventListener("click", () => switchBrainSubView("star"));
    if ($("btnBrainSubHub")) $("btnBrainSubHub").addEventListener("click", () => switchBrainSubView("organs"));
    if ($("btnBrainSubSleep")) $("btnBrainSubSleep").addEventListener("click", () => switchBrainSubView("sleep"));
    // Track last focused model role input & explicit role target pills for chip quick-fill
    const syncRolePills = (targetId) => {
      lastModelRoleInputId = targetId;
      document.querySelectorAll("#cfgA2RoleTargetBar [data-role-target]").forEach((b) => {
        b.classList.toggle("dark", b.dataset.roleTarget === targetId);
      });
    };
    ["cfgA2Model", "cfgA2Sys2Model", "cfgA2DocModel"].forEach((id) => {
      if ($(id)) $(id).addEventListener("focus", () => syncRolePills(id));
    });
    document.querySelectorAll("#cfgA2RoleTargetBar [data-role-target]").forEach((b) => {
      b.addEventListener("click", () => { syncRolePills(b.dataset.roleTarget); haptic("tick"); });
    });
    if ($("btnTriggerReconcile")) $("btnTriggerReconcile").addEventListener("click", () => {
      if (B && B.bioTriggerReconcile) B.bioTriggerReconcile();
    });
    document.addEventListener("visibilitychange", () => {
      if (!document.hidden && state.tab === "chat") checkClipboardMagnet();
    });
    window.addEventListener("focus", () => {
      if (state.tab === "chat") checkClipboardMagnet();
    });
    // Chat topbar bare-text modality pills + fast/deep toggle + optical field
    document.querySelectorAll("#chatModalityPills [data-modality]").forEach((btn) => {
      btn.addEventListener("click", () => {
        activeModalityCode = btn.dataset.modality;
        document.querySelectorAll("#chatModalityPills [data-modality]").forEach((o) => o.classList.toggle("active", o === btn));
        haptic("tick");
      });
    });
    if ($("btnChatRoleToggle")) $("btnChatRoleToggle").addEventListener("click", () => {
      chatForceSystem2 = !chatForceSystem2;
      updateChatRolePill();
      haptic("tick");
    });
    if ($("btnOpenOpticalField")) $("btnOpenOpticalField").addEventListener("click", openOpticalField);
    if ($("btnCloseOpticalField")) $("btnCloseOpticalField").addEventListener("click", () => $("sheetOpticalField").classList.remove("open"));
    if ($("btnOpenOpticalArcFromP02")) $("btnOpenOpticalArcFromP02").addEventListener("click", openOpticalArc);
    // Clipboard magnet & paste helpers
    if ($("btnClipMagnetUse")) $("btnClipMagnetUse").addEventListener("click", () => {
      const clip = $("v8ClipMagnet").dataset.clip || "";
      if (clip && $("inputBioMsg")) { $("inputBioMsg").value = clip; $("inputBioMsg").focus(); }
      $("v8ClipMagnet").classList.add("hidden");
    });
    if ($("btnClipMagnetHide")) $("btnClipMagnetHide").addEventListener("click", () => $("v8ClipMagnet").classList.add("hidden"));
    const pasteInto = (elId) => {
      const clip = (B && B.readClipboardText && B.readClipboardText()) || "";
      if (clip && $(elId)) { $(elId).value = ($(elId).value ? $(elId).value + "\n" : "") + clip; toast("已贴入剪贴板内容"); }
      else toast("剪贴板暂无内容");
    };
    if ($("btnOptAskPaste")) $("btnOptAskPaste").addEventListener("click", () => pasteInto("inputOptAsk"));
    if ($("btnOptArcPaste")) $("btnOptArcPaste").addEventListener("click", () => pasteInto("inputOptArc"));
    // Plate 86: Elastic Draft Elevation (>45 chars -> clean manuscript sheet)
    const openManuscript = () => {
      $("msOriginRef").textContent = `回原问：${activeDraftOrigin}`;
      $("inputManuscript").value = $("inputBioMsg").value || "";
      $("msCharCount").textContent = `${$("inputManuscript").value.length} 字`;
      openSheet("sheetDraftManuscript");
    };
    if ($("inputBioMsg")) $("inputBioMsg").addEventListener("input", () => {
      const len = $("inputBioMsg").value.length;
      if ($("btnExpandDraft")) $("btnExpandDraft").classList.toggle("hidden", len < 20);
      if (len > 45 && !$("sheetDraftManuscript").classList.contains("open")) openManuscript();
    });
    if ($("btnExpandDraft")) $("btnExpandDraft").addEventListener("click", openManuscript);
    if ($("inputManuscript")) $("inputManuscript").addEventListener("input", () => {
      $("msCharCount").textContent = `${$("inputManuscript").value.length} 字`;
    });
    if ($("btnMsAutoPara")) $("btnMsAutoPara").addEventListener("click", () => {
      const raw = $("inputManuscript").value.trim();
      if (!raw) { toast("先写一段话再自动理段"); return; }
      const formatted = raw.replace(/([。？！?!])\s*/g, "$1\n\n").replace(/\n{3,}/g, "\n\n").trim();
      if (formatted === raw) {
        toast("当前文本已是清晰段落，无需拆分");
      } else {
        $("inputManuscript").value = formatted;
        $("msCharCount").textContent = `${formatted.length} 字`;
        toast("已按句末标点整理段落");
      }
      haptic("tick");
    });
    if ($("btnMsSend")) $("btnMsSend").addEventListener("click", () => {
      const txt = $("inputManuscript").value.trim();
      if (!txt) return;
      $("inputManuscript").value = "";
      $("inputBioMsg").value = "";
      if ($("btnExpandDraft")) $("btnExpandDraft").classList.add("hidden");
      closeSheet("sheetDraftManuscript");
      sendBioMessage(txt, ($("inputBioReceiptPtr") && $("inputBioReceiptPtr").value.trim()) || "");
    });
    // Add Process Sheet
    if ($("btnOpenAddProcess")) $("btnOpenAddProcess").addEventListener("click", () => {
      const sel = $("selectProcDep");
      const procs = (state.data && state.data.bio && state.data.bio.processes) || [];
      if (sel) sel.innerHTML = `<option value="">无前置依赖</option>` + procs.map((p) => `<option value="${esc(p.id)}">依赖：${esc(p.title)}</option>`).join("");
      openSheet("sheetAddProcess");
    });
    if ($("btnConfirmAddProcess")) $("btnConfirmAddProcess").addEventListener("click", () => {
      const title = $("inputProcTitle").value.trim();
      if (!title) { toast("请输入进程标题"); return; }
      const payload = {
        id: "", title, state: "READY",
        dependsOnId: $("selectProcDep").value || "",
        energyCost: Number($("selectProcEnergy").value || 2),
        exitProofSpec: $("inputProcProof").value.trim(),
        windowRule: ($("selectProcWindow") && $("selectProcWindow").value) || "ANYTIME",
        contextTag: ($("selectProcContext") && $("selectProcContext").value) || "ANY",
        waitingFor: ($("inputProcWaiting") && $("inputProcWaiting").value.trim()) || "",
      };
      if (B && B.bioUpsertProcess) B.bioUpsertProcess(JSON.stringify(payload));
      $("inputProcTitle").value = "";
      $("inputProcProof").value = "";
      if ($("inputProcWaiting")) $("inputProcWaiting").value = "";
      closeSheet("sheetAddProcess");
    });
    if ($("btnBioGeminiShare")) $("btnBioGeminiShare").addEventListener("click", () => {
      const q = ($("inputBioMsg") && $("inputBioMsg").value.trim()) || "";
      if (B && B.bioHandoffGemini) B.bioHandoffGemini(q);
    });
    if ($("btnBioParkingOpen")) $("btnBioParkingOpen").addEventListener("click", () => {
      renderBioParking((state.data && state.data.bio) || {});
      openSheet("sheetBioParking");
    });
    if ($("btnBioParkingClear")) $("btnBioParkingClear").addEventListener("click", () => {
      if (B && B.bioClearParkingLot) B.bioClearParkingLot();
      closeSheet("sheetBioParking");
    });
    if ($("btnBioAddTombstone")) $("btnBioAddTombstone").addEventListener("click", () => {
      const p = $("inputBioTombstone").value.trim();
      if (!p) return;
      $("inputBioTombstone").value = "";
      if (B && B.bioAddTombstone) B.bioAddTombstone(p, "用户主动否决");
    });
  }

  buildScrubber();
  bindEvents();
  try {
    if (B && B.getStateJson) renderState(JSON.parse(B.getStateJson() || "{}"));
  } catch (_) {}
})();
