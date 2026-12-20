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

  let state = {
    tab: "p01",
    durationMin: 15,
    postureIdx: 0,
    openMatterId: "",
    activeMatterId: "",
    detailMatterId: "",
    bossQuestion: "",
    dropThresh: 15,
    calYearMonth: "",
    quizTrack: "ALL",
    appsOnlyTier: true,
    lastPlanSlices: [],
    appsCache: [],
    appsFilterTier: "ALL",
    quizDeck: [],
    quizIdx: 0,
    quizSolved: 0,
    quizWrong: 0,
    quizWrongStems: [],
    data: null,
  };

  let toastTimer = null;
  let flipTimer = null;

  const $ = (id) => document.getElementById(id);
  const esc = (s) => String(s || "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c]));

  function haptic(kind) {
    try { B && B.haptic && B.haptic(kind); } catch (_) {}
  }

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
    if (!document.querySelector(".sheet-backdrop.open")) {
      $("appRoot").classList.remove("is-sheet-open");
    }
  }

  function switchTab(tab) {
    state.tab = tab;
    document.querySelectorAll(".tab-pane").forEach((p) => p.classList.remove("active"));
    const target = tab === "p02" ? "tabP02" : tab === "p03" ? "tabP03" : "tabP01";
    $(target).classList.add("active");
    document.querySelectorAll(".dock-tab").forEach((b) => b.classList.toggle("active", b.dataset.tab === tab));
    haptic("tick");
  }

  function buildDialTicks() {
    const svg = $("dialTicksSvg");
    if (!svg) return;
    let out = "";
    for (let i = 0; i < 60; i++) {
      const ang = (i * 6 - 90) * Math.PI / 180;
      const major = i % 5 === 0;
      const r1 = major ? 80 : 85;
      const r2 = 94;
      const x1 = 100 + Math.cos(ang) * r1;
      const y1 = 100 + Math.sin(ang) * r1;
      const x2 = 100 + Math.cos(ang) * r2;
      const y2 = 100 + Math.sin(ang) * r2;
      out += `<line x1="${x1.toFixed(1)}" y1="${y1.toFixed(1)}" x2="${x2.toFixed(1)}" y2="${y2.toFixed(1)}" stroke="${major ? "rgba(20,23,31,0.34)" : "rgba(20,23,31,0.14)"}" stroke-width="${major ? 2.4 : 1.4}" stroke-linecap="round"/>`;
    }
    svg.innerHTML = out;
  }

  function buildScrubber() {
    const track = $("scrubberTrack");
    track.innerHTML = SCRUB_VALUES.map((v) =>
      `<div class="tick-item ${MAJOR_TICKS.has(v) ? "major" : ""} ${v === state.durationMin ? "selected" : ""}" data-min="${v}">
        <div class="tick-bar"></div>
        <span class="tick-label">${MAJOR_TICKS.has(v) ? v : ""}</span>
      </div>`
    ).join("");
    let lastSnapped = state.durationMin;
    track.addEventListener("scroll", () => {
      const idx = Math.max(0, Math.min(SCRUB_VALUES.length - 1, Math.round(track.scrollLeft / TICK_W)));
      const val = SCRUB_VALUES[idx];
      if (val !== lastSnapped) {
        lastSnapped = val;
        setDuration(val, false);
        haptic("tick");
      }
    }, { passive: true });
    track.addEventListener("click", (e) => {
      const item = e.target.closest(".tick-item");
      if (!item) return;
      const m = Number(item.dataset.min || 15);
      setDuration(m, true);
      haptic("tick");
    });

    // Direct circular rotary drag on P01 Glass Dial (V4.1 §7.1)
    const dial = $("p01Dial");
    if (dial) {
      let dragging = false;
      let lastAngle = 0;
      let accum = 0;
      const angleAt = (ev) => {
        const r = dial.getBoundingClientRect();
        return Math.atan2(ev.clientY - (r.top + r.height / 2), ev.clientX - (r.left + r.width / 2)) * 180 / Math.PI;
      };
      dial.addEventListener("pointerdown", (ev) => {
        dragging = true;
        lastAngle = angleAt(ev);
        accum = 0;
        dial.setPointerCapture && dial.setPointerCapture(ev.pointerId);
      });
      dial.addEventListener("pointermove", (ev) => {
        if (!dragging) return;
        let delta = angleAt(ev) - lastAngle;
        if (delta > 180) delta -= 360;
        if (delta < -180) delta += 360;
        lastAngle = angleAt(ev);
        accum += delta;
        if (Math.abs(accum) >= 18) {
          const step = accum > 0 ? 1 : -1;
          accum = 0;
          const idx = SCRUB_VALUES.indexOf(state.durationMin);
          const nextIdx = Math.max(0, Math.min(SCRUB_VALUES.length - 1, (idx < 0 ? 9 : idx) + step));
          if (SCRUB_VALUES[nextIdx] !== state.durationMin) {
            setDuration(SCRUB_VALUES[nextIdx], true);
            haptic("tick");
          }
        }
      });
      const endDrag = () => { dragging = false; };
      dial.addEventListener("pointerup", endDrag);
      dial.addEventListener("pointercancel", endDrag);
    }
    setDuration(state.durationMin, true, true);
  }

  function setDuration(min, scrollTrack, instant) {
    state.durationMin = min;
    const dm = $("dialMinutes");
    if (dm.textContent !== String(min)) {
      dm.textContent = String(min);
      dm.classList.remove("odometer-bump");
      void dm.offsetWidth;
      dm.classList.add("odometer-bump");
    }
    $("wheelCoreMin").textContent = `${min}m`;
    const ticksSvg = $("dialTicksSvg");
    const idx = SCRUB_VALUES.indexOf(min);
    if (ticksSvg) {
      const deg = ((idx >= 0 ? idx : 9) * -12);
      ticksSvg.style.transform = `rotate(${deg}deg)`;
    }
    document.querySelectorAll("#scrubberTrack .tick-item").forEach((el) => {
      el.classList.toggle("selected", Number(el.dataset.min) === min);
    });
    if (scrollTrack && idx >= 0) {
      $("scrubberTrack").scrollTo({ left: idx * TICK_W, behavior: instant ? "auto" : "smooth" });
    }
  }

  function renderOrbitalPositions(open) {
    const nodes = document.querySelectorAll("#orbitStage .orbit-node");
    const r = 106;
    nodes.forEach((n, i) => {
      const ang = (-90 + i * 60) * Math.PI / 180;
      const x = Math.cos(ang) * r;
      const y = Math.sin(ang) * r;
      if (open) {
        setTimeout(() => {
          n.style.transform = `translate(${x.toFixed(1)}px, ${y.toFixed(1)}px) scale(1)`;
        }, i * 30);
      } else {
        n.style.transform = "translate(0, 0) scale(0.3)";
      }
    });
  }

  function openWheel() {
    $("sheetWheel").classList.add("open");
    renderOrbitalPositions(true);
    haptic("tap");
  }

  function closeWheel() {
    renderOrbitalPositions(false);
    $("sheetWheel").classList.remove("open");
  }

  function renderState(d) {
    if (!d) return;
    state.data = d;

    // P01
    $("liveDot").className = `status-dot ${d.liveOnline ? "" : d.liveGhostSuspected ? "warn" : "off"}`;
    $("diaryDot").classList.toggle("hidden", !d.diaryPendingNow);
    const rec = d.recommendation || {};
    const topMain = (d.mainlines || [])[0] || null;
    state.activeMatterId = rec.matterId || (topMain && topMain.id) || "";
    $("p01Title").textContent = (rec.title || (topMain && topMain.title) || "找工作").slice(0, 10);
    $("p01Bookmark").textContent = ((topMain && topMain.nextStep) || rec.subtitle || "推进 1 步").slice(0, 18);
    const hook = $("homeHookBanner");
    if (d.homeHookActive && d.outdoorBookmark) {
      hook.textContent = `回屋起手：${d.outdoorBookmark}`;
      hook.classList.remove("hidden");
    } else {
      hook.classList.add("hidden");
    }

    // P04 Focus Flip Clock
    const slot = d.activeSlot || {};
    const running = slot.status === "RUNNING" || slot.status === "VERIFYING";
    $("focusOverlay").classList.toggle("open", running);
    $("dockWrap").classList.toggle("hidden-focus", running);
    if (running) {
      $("islandLabel").textContent = (slot.title || "专注中").slice(0, 12);
      $("islandDot").classList.toggle("live", !!d.liveOnline);
      startFlipTicker(slot);
    } else {
      clearInterval(flipTimer);
    }

    // P02 Origami Mainlines
    const list = d.mainlines || [];
    $("p02Watermark").textContent = String(list.length).padStart(2, "0");
    $("mainlineList").innerHTML = list.map((m) => {
      const pct = Math.min(100, Math.round((Number(m.decayScore || 0))));
      const circ = 94.2;
      const dash = (circ * (1 - pct / 100)).toFixed(1);
      const color = pct >= 50 ? "#B36645" : pct >= 25 ? "#2563EB" : "#2D9C76";
      const metric = m.status === "BLOCKED" ? "卡壳" : m.idleDays >= 1 ? `${Math.round(m.idleDays)}天` : `${Math.round(m.progressSlots || 0)}组`;
      const isOpen = state.openMatterId === m.id;
      const latest = m.latestFragment ? m.latestFragment.summary : "";
      return `
        <div class="origami-item ${isOpen ? "open" : ""}" data-mid="${esc(m.id)}">
          <button class="origami-head" data-act="fold">
            <svg class="ring-svg" viewBox="0 0 38 38">
              <circle cx="19" cy="19" r="15" fill="none" stroke="#EAE5DF" stroke-width="4"/>
              <circle cx="19" cy="19" r="15" fill="none" stroke="${color}" stroke-width="4" stroke-dasharray="${circ}" stroke-dashoffset="${dash}" stroke-linecap="round" transform="rotate(-90 19 19)"/>
            </svg>
            <span class="origami-title">${esc(m.title)}</span>
            <span class="origami-metric ${pct >= 50 ? "hot" : ""}">${esc(metric)}</span>
          </button>
          <div class="origami-fold">
            <div class="origami-crease">
              <div class="origami-next">${esc(m.nextStep || m.stage || "待定首步")}${latest ? ` · ${esc(latest.slice(0, 26))}` : ""}</div>
              <div class="origami-actions">
                <button class="mini-pill dark" data-act="run">开跑</button>
                <button class="mini-pill" data-act="chat">对话</button>
                <button class="mini-pill" data-act="scout">侦察</button>
                <button class="mini-pill" data-act="detail">详情</button>
              </div>
            </div>
          </div>
        </div>`;
    }).join("") || `<div class="origami-item"><div class="origami-head"><span class="origami-title" style="color:var(--ink-3);">点右上 + 建立主线</span></div></div>`;

    // Usage capsule bar
    const u = d.usage || {};
    const total = Number(u.studyMin || 0) + Number(u.metaToolMin || 0) + Number(u.aiMin || 0) + Number(u.entertainmentMin || 0);
    $("usageTotalMin").textContent = `${total}m`;
    const avoidPct = Number(u.avoidancePct || 0);
    $("usageAvoidPct").textContent = `${avoidPct}%`;
    $("usageAvoidPct").classList.toggle("warn", avoidPct >= 30);
    const segs = [
      { v: Number(u.studyMin || 0), c: "#16A37A", lbl: "正事" },
      { v: Number(u.metaToolMin || 0), c: "#0EA5A8", lbl: "工具" },
      { v: Number(u.aiMin || 0), c: "#5B4FCF", lbl: "AI" },
      { v: Number(u.entertainmentMin || 0), c: "#E04F33", lbl: "娱乐" },
    ];
    $("usageCapsuleBar").innerHTML = total > 0
      ? segs.filter((s) => s.v > 0).map((s) => `<div class="cap-seg" style="flex:${s.v};background:${s.c};"></div>`).join("")
      : `<div class="cap-seg" style="flex:1;background:#EAE5DF;"></div>`;

    $("usageDetailDrawer").innerHTML = segs.map((s) => `<div class="ledger-row"><span>${s.lbl}</span><span class="tabular">${s.v}m</span></div>`).join("")
      + ((u.topApps || []).slice(0, 8).map((a) => `<div class="ledger-row" style="font-size:13px;color:var(--ink-2);"><span>${esc(a.label || a.pkg)}</span><span class="tabular">${a.minutes || a.foregroundMin || 0}m</span></div>`).join(""));

    const chores = d.chores || [];
    const ach = d.achievements || [];
    $("btnToggleChores").textContent = `杂事 · ${chores.length}`;
    $("btnToggleAchieve").textContent = `实绩 · ${ach.length}`;
    $("choreListMini").innerHTML = chores.slice(0, 5).map((c) => `<div class="ledger-row"><span>${esc(c.title)}</span><button class="mini-pill" data-done-chore="${esc(c.id)}">清</button></div>`).join("");
    $("achieveDrawer").innerHTML = ach.map((a) => `<div class="ledger-row"><span>${esc(a.summary)}</span></div>`).join("") || `<div class="ledger-row" style="color:var(--ink-3);">暂无实绩</div>`;

    // P03 Guard
    const bal = Number(d.breakBankMin || 0);
    const maxB = Number(d.breakBankMaxMin || 120);
    $("bankVal").textContent = String(bal);
    $("bankMax").textContent = `/${maxB}`;
    $("bankFill").style.width = `${Math.max(4, Math.min(100, Math.round(bal * 100 / maxB)))}%`;
    const dmo = d.dayModeOverride || "auto_calendar";
    $("btnDayModeChip").textContent = dmo === "force_workday" ? "强·工作" : dmo === "force_weekend" ? "强·周末" : ((d.dayModeLabel || "工作日").includes("周末") ? "周末" : "工作日");

    const modIdx = d.timeModality === "FRAGMENT" ? 1 : d.timeModality === "LEISURE" ? 2 : 0;
    $("segThumb").style.transform = `translateX(${modIdx * 100}%)`;
    document.querySelectorAll(".seg-btn[data-mode]").forEach((b) => b.classList.toggle("active", b.dataset.mode === d.timeModality));

    const g = d.guard || {};
    $("toggleFreeze").classList.toggle("on", !!g.shizukuFreezeEnabled);
    $("freezeSubStatus").textContent = g.actualSuspendedCount > 0 ? `已冻 ${g.actualSuspendedCount}` : (d.health && d.health.shizuku ? "待冻" : "伴侣");
    $("studyCountLbl").textContent = String(g.studyCount != null ? g.studyCount : 0);
    $("greyCountLbl").textContent = String(g.greyCount != null ? g.greyCount : 0);
    $("blackCountLbl").textContent = String(g.blackCount != null ? g.blackCount : 0);
    const a2s = g.agent2ChannelStatus;
    $("engineStatusLbl").textContent = a2s === "ok" ? "正常 ›" : a2s === "blocked_400" ? "熔断 ›" : a2s === "offline" ? "离线 ›" : "待测 ›";
    $("engineStatusLbl").classList.toggle("ok", a2s === "ok");

    // Engine Drawer hydration
    if (g.agent2Api) {
      if (!$("cfgA2Url").matches(":focus")) $("cfgA2Url").value = g.agent2Api.baseUrl || "";
      if (!$("cfgA2Model").matches(":focus")) $("cfgA2Model").value = g.agent2Api.activeModel || "";
      if (!$("cfgA2Chain").matches(":focus")) $("cfgA2Chain").value = (g.agent2Api.modelsChain || []).join(",");
      if (!$("cfgPcUrl").matches(":focus")) $("cfgPcUrl").value = g.agent2Api.pcHubBaseUrl || "";
      if (!$("cfgDeepTutor").matches(":focus")) $("cfgDeepTutor").value = g.agent2Api.deepTutorUrl || "";
      $("togglePcSync").classList.toggle("on", !!g.agent2Api.pcSyncEnabled);
      $("togglePcBrief").classList.toggle("on", !!g.agent2Api.pcVaultBriefEnabled);
    }
    $("cfgA2Status").textContent = g.agent2LastMsg || "未测通";
    $("toggleBackupApi").classList.toggle("on", !!(g.backupApi && g.backupApi.enabled));
    if (g.backupApi) {
      if (!$("cfgBkUrl").matches(":focus")) $("cfgBkUrl").value = g.backupApi.baseUrl || "";
      if (!$("cfgBkModel").matches(":focus")) $("cfgBkModel").value = g.backupApi.model || "";
    }
    $("cfgObsStatus").textContent = `${g.obsidianBound ? `已绑 · ${g.obsidianCount || 0} 篇` : "未绑 SAF"} · ${g.obsidianStatus || ""}`;
    state.dropThresh = Number(g.liveDropThresholdSec || 15);
    $("btnDrop15").style.background = state.dropThresh === 15 ? "var(--ink-1)" : "";
    $("btnDrop15").style.color = state.dropThresh === 15 ? "#FFF" : "";
    $("btnDrop30").style.background = state.dropThresh === 30 ? "var(--ink-1)" : "";
    $("btnDrop30").style.color = state.dropThresh === 30 ? "#FFF" : "";
    if (!$("cfgWifiSsid").matches(":focus")) $("cfgWifiSsid").value = g.homeWifiSsid || "";
    $("toggleNightCurfew").classList.toggle("on", g.nightCurfewEnabled !== false);
    $("toggleAllDayLive").classList.toggle("on", g.allDayStudyLiveEnforce !== false);
    $("toggleGrayscale").classList.toggle("on", g.grayscaleDetoxEnabled !== false);
    $("toggleBrick").classList.toggle("on", g.offscreenBrickEnabled !== false);
    $("toggleDaytimeQuiet").classList.toggle("on", g.daytimeRandomQuietEnabled !== false);
    if (!$("cfgBrickThresh").matches(":focus")) $("cfgBrickThresh").value = String(g.brickThresholdMin || 45);
    if (!$("cfgBrickDur").matches(":focus")) $("cfgBrickDur").value = String(g.brickDurationMin || 12);
    $("toggleDeviceAdmin").classList.toggle("on", !!g.deviceAdminActive);
    const tm = d.testMode || {};
    $("toggleTestMode").classList.toggle("on", !!tm.enabled);
    $("testModePanel").classList.toggle("hidden", !tm.enabled);
    document.querySelectorAll("[data-tm-dm]").forEach((b) => b.classList.toggle("dark", b.dataset.tmDm === dmo));
    document.querySelectorAll("[data-tm-speed]").forEach((b) => b.classList.toggle("dark", Number(b.dataset.tmSpeed) === Number(tm.speedMultiplier || 1)));

    const q = d.liveQuota || {};
    $("liveQuotaLbl").textContent = `今日 Live ${Math.round((q.todayLiveSec || 0) / 60)}m / 文字 ${Math.round((q.todayGeminiTextUsedSec || 0) / 60)}m · 余文字 ${Math.round((q.remainingTextSec || 0) / 60)}m`;

    const h = d.health || {};
    const perms = [["a11y", "无障碍", h.a11y], ["notif", "通知", h.notif], ["usage", "用量", h.usage], ["overlay", "悬浮窗", h.overlay], ["shizuku", "Shizuku", h.shizuku]];
    $("permGrid").innerHTML = perms.map(([k, lbl, ok]) => `<button class="mini-pill" data-perm="${k}" style="background:${ok ? "#E2F0EA" : "#F6E6DB"};color:${ok ? "#1D5C35" : "#9A4F2F"};">${lbl}</button>`).join("");

    $("policyVersionsList").innerHTML = (g.policyVersions || []).slice(0, 8).map((v) => {
      const ver = typeof v === "object" ? v.version : v;
      return `<button class="mini-pill" data-rb="${ver}">v${ver}</button>`;
    }).join("");

    $("diaryStatusLbl").textContent = d.diaryDoneToday ? "已打卡" : d.diaryPendingNow ? "待打卡" : "22:00前";
    $("diaryStatusLbl").style.color = d.diaryDoneToday ? "var(--mint)" : "var(--coral)";

    renderChatDrawer(d);
  }

  function startFlipTicker(slot) {
    clearInterval(flipTimer);
    const update = () => {
      const remSec = Math.max(0, Math.floor(((Number(slot.endsMs || 0)) - Date.now()) / 1000));
      const m = Math.floor(remSec / 60);
      const s = remSec % 60;
      $("flipMin").textContent = String(m).padStart(2, "0");
      $("flipSec").textContent = String(s).padStart(2, "0");
    };
    update();
    flipTimer = setInterval(update, 1000);
  }

  function renderChatDrawer(d) {
    const mChips = `<button class="mini-pill ${!state.activeMatterId ? "dark" : ""}" data-chat-mid="">通用</button>`
      + (d.mainlines || []).map((m) => `<button class="mini-pill ${state.activeMatterId === m.id ? "dark" : ""}" data-chat-mid="${esc(m.id)}">${esc(m.title)}</button>`).join("");
    $("chatMatterChips").innerHTML = mChips;
    $("chatSessionCollapse").innerHTML = (d.chatSessions || []).slice(0, 6).map((s) =>
      `<button class="mini-pill" data-sid="${esc(s.sessionId)}">${esc((s.sessionTitle || "对话").slice(0, 8))}</button>`
    ).join("");
    $("chatMsgList").innerHTML = (d.sessionMessages || []).map((m) => {
      if (m.role === "user") return `<div class="bubble-user">${esc(m.content)}</div>`;
      return `<div class="bubble-ai">${esc(m.content)}<div style="margin-top:8px;"><button class="mini-pill dark" data-relay="1">传给此刻 · 10m</button></div></div>`;
    }).join("") || `<div style="text-align:center;color:var(--ink-3);font-size:13px;font-weight:700;padding:24px;">按事务隔离，新建不带旧全历史</div>`;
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
      const raw = B ? B.getCalendarMonthJson(ym) : "{}";
      const cal = JSON.parse(raw || "{}");
      const outYm = cal.yearMonth || ym;
      const yNum = Number(outYm.slice(0, 4));
      const mNum = Number(outYm.slice(5, 7));
      const realMin = Number(cal.totalRealMinutes != null ? cal.totalRealMinutes : 0);
      $("calMonthTitle").textContent = `${yNum}年${mNum}月`;
      $("calMonthHours").textContent = realMin >= 60 ? `${Math.floor(realMin / 60)}h ${realMin % 60}m` : `${realMin}m`;
      $("calStreakPill").textContent = `连胜 ${cal.streakDays || 0}天`;
      $("calQualPill").textContent = `达标 ${cal.qualifiedDays || 0}日`;
      const empties = Array(cal.firstDowOffset || 0).fill(`<div class="pebble empty"></div>`).join("");
      const cells = (cal.days || []).map((day) => {
        const cls = ["pebble", day.level > 0 ? `lv${day.level}` : "", day.isToday ? "today" : "", day.hasDiary ? "diary" : ""].filter(Boolean).join(" ");
        return `<button class="${cls}" data-dk="${esc(day.dayKey)}" aria-label="${esc(day.dayKey)}">${day.day}</button>`;
      }).join("");
      $("pebbleGrid").innerHTML = empties + cells;
    } catch (_) {}
  }

  function showDayDetail(dayKey) {
    try {
      const detail = JSON.parse((B && B.getDayDetailJson(dayKey)) || "{}");
      $("dayDetailBox").classList.remove("hidden");
      $("dayDetailTitle").textContent = `${dayKey} 档案${detail.syncState === "SYNCED" ? " · 已同步" : ""}`;
      if (detail.diaryThumb) {
        $("dayDetailImg").src = detail.diaryThumb;
        $("dayDetailImg").classList.remove("hidden");
      } else {
        $("dayDetailImg").classList.add("hidden");
      }
      $("dayDetailText").textContent = detail.hasDiary ? detail.diaryText : "当日无独立日记";
      $("dayDetailItems").innerHTML = (detail.items || []).slice(0, 8).map((it) => `<div class="ledger-row"><span>${esc(it.summary)}</span></div>`).join("");
    } catch (_) {}
  }

  function triggerStartClick() {
    const mid = state.activeMatterId || "";
    const dur = state.durationMin;
    try {
      const raw = B ? B.checkThreeBallBrake(mid, dur) : '{"required":false}';
      const info = JSON.parse(raw || "{}");
      if (info.required && info.card) {
        $("brakeDiceCode").textContent = info.card.diceCode || "M4";
        $("brakeDiceName").textContent = `${info.card.diceCode || "M4"} · ${info.card.diceName || "提问"}`;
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
    const posture = POSTURES[state.postureIdx].code;
    const tier = dur >= 10 ? "FULL_10M" : "MICRO_3M";
    closeSheet("sheetBrake");
    if (B) B.startSliceWithPosture(m.id || "", m.title || "找工作", dur, posture, tier, m.boundPkg || "");
    haptic("stamp");
  }

  function openAppsSheet(filterTier) {
    state.appsFilterTier = filterTier;
    state.appsOnlyTier = true;
    $("appsSheetTitle").textContent = filterTier === "STUDY" ? "学习白名单" : filterTier === "HYBRID" ? "滑坡灰区" : filterTier === "BLACK" ? "纯娱乐黑名单" : "应用分级";
    $("btnAppsFilterOnly").classList.add("dark");
    $("btnAppsFilterAll").classList.remove("dark");
    try {
      state.appsCache = JSON.parse((B && B.listInstalledAppsJson()) || "[]");
    } catch (_) { state.appsCache = []; }
    renderAppsList("");
    openSheet("sheetApps");
  }

  function renderAppsList(q) {
    const kw = (q || "").trim().toLowerCase();
    const list = state.appsCache.filter((a) => {
      const matchTier = !state.appsOnlyTier || state.appsFilterTier === "ALL" || a.tier === state.appsFilterTier;
      const matchKw = !kw || a.label.toLowerCase().includes(kw) || a.pkg.toLowerCase().includes(kw);
      return matchTier && matchKw;
    });
    $("appsList").innerHTML = list.map((a) =>
      `<div class="ledger-row">
        <span>${esc(a.label)}</span>
        <div style="display:flex;gap:4px;">
          <button class="mini-pill ${a.tier === "STUDY" ? "dark" : ""}" data-app-pkg="${esc(a.pkg)}" data-set-tier="STUDY">白</button>
          <button class="mini-pill ${a.tier === "HYBRID" ? "dark" : ""}" data-app-pkg="${esc(a.pkg)}" data-set-tier="HYBRID">灰</button>
          <button class="mini-pill ${a.tier === "BLACK" ? "dark" : ""}" data-app-pkg="${esc(a.pkg)}" data-set-tier="BLACK">黑</button>
        </div>
      </div>`
    ).join("") || `<div style="padding:18px;text-align:center;color:var(--ink-3);font-weight:700;">该档位暂无应用，切「全部应用」添加</div>`;
  }

  function openRedeemSheet() {
    const d = state.data || {};
    const rate = (d.guard && d.guard.busyRate) || 2.5;
    $("redeemRateHint").textContent = `${d.dayModeLabel || ""} · 余额 ${d.breakBankMin || 0}/${d.breakBankMaxMin || 120} · 学习段 ${rate}:1 / 放松 1:1`;
    let items = [];
    try { items = JSON.parse((B && B.listRedeemableAppsJson()) || "[]"); } catch (_) {}
    $("redeemAppsList").innerHTML = items.map((a) =>
      `<div class="ledger-row">
        <span>${esc(a.label)} <em style="font-style:normal;font-size:11px;color:var(--ink-3);">${a.tier === "HYBRID" ? "灰区" : "娱乐"}</em></span>
        <div style="display:flex;gap:6px;">
          <button class="mini-pill" data-rd-pkg="${esc(a.pkg)}" data-rd-min="5">5m</button>
          <button class="mini-pill dark" data-rd-pkg="${esc(a.pkg)}" data-rd-min="10">10m</button>
        </div>
      </div>`
    ).join("") || `<div style="padding:18px;text-align:center;color:var(--ink-3);font-weight:700;">暂无已安装的黑名单或灰区 App</div>`;
    openSheet("sheetRedeem");
  }

  function renderQuizCard() {
    const box = $("quizBody");
    const rb = $("quizResultBanner");
    if (rb && state.quizIdx < state.quizDeck.length) rb.classList.add("hidden");
    if (!state.quizDeck.length) {
      box.innerHTML = `<div style="padding:18px 0;text-align:center;color:var(--ink-3);font-weight:700;">暂无题目，点下方拉取或 AI 生成</div>`;
      return;
    }
    if (state.quizIdx >= state.quizDeck.length) {
      if (B) B.settleQuizSprint(state.quizSolved, state.quizWrong, JSON.stringify(state.quizWrongStems), state.quizTrack);
      box.innerHTML = `<div class="stack-card" style="text-align:center;"><div style="font-size:28px;font-weight:900;">${state.quizSolved}/${state.quizDeck.length}</div><button class="btn-pill-full" id="btnRestartQuiz" style="margin-top:12px;">再来一组</button></div>`;
      return;
    }
    const q = state.quizDeck[state.quizIdx];
    box.innerHTML = `<div class="stack-card"><div style="font-size:12px;font-weight:800;color:var(--ink-3);margin-bottom:6px;">${state.quizIdx + 1}/${state.quizDeck.length} · ${esc(q.track || "")}</div><div style="font-size:15px;font-weight:800;line-height:1.45;margin-bottom:12px;">${esc(q.stem)}</div>`
      + (q.options || []).map((opt, idx) => `<button class="btn-pill-full ghost" data-qopt="${idx}" style="margin-top:8px;height:auto;min-height:44px;padding:10px 14px;text-align:left;font-size:14px;">${esc(opt)}</button>`).join("")
      + `<div id="quizExplainBox" class="hidden" style="margin-top:10px;padding:10px;border-radius:12px;background:#F3EFEA;font-size:13px;font-weight:700;line-height:1.45;"></div>`
      + `<button class="btn-pill-full hidden" id="btnQuizNext" style="margin-top:10px;height:44px;font-size:14px;">下一题</button></div>`;
  }

  function renderFsrsCard() {
    let list = [];
    try { list = JSON.parse((B && B.getDueFsrsJson()) || "[]"); } catch (_) {}
    if (!list.length) {
      $("fsrsBody").innerHTML = `<div style="padding:20px 0;text-align:center;color:var(--ink-3);font-weight:700;">今日无到期错因追杀</div>`;
      return;
    }
    const card = list[0];
    $("fsrsBody").innerHTML = `<div class="stack-card"><div style="font-size:17px;font-weight:800;line-height:1.45;margin-bottom:14px;">${esc(card.summary)}</div><div style="display:flex;gap:8px;"><button class="mini-pill" data-fsrs-id="${esc(card.id)}" data-fsrs-r="FORGOT" style="flex:1;background:#FAD4C8;">忘了</button><button class="mini-pill" data-fsrs-id="${esc(card.id)}" data-fsrs-r="GOOD" style="flex:1;background:#E2F0EA;">记住</button><button class="mini-pill dark" data-fsrs-id="${esc(card.id)}" data-fsrs-r="EASY" style="flex:1;">秒懂</button></div></div>`;
  }

  function bindEvents() {
    document.querySelectorAll(".dock-tab").forEach((b) => b.addEventListener("click", () => switchTab(b.dataset.tab)));
    document.querySelectorAll("[data-close]").forEach((b) => b.addEventListener("click", () => closeSheet(b.dataset.close)));
    document.querySelectorAll(".sheet-backdrop").forEach((bg) => bg.addEventListener("click", (e) => { if (e.target === bg) closeSheet(bg.id); }));

    $("btnOpenWheel").addEventListener("click", openWheel);
    $("btnCloseWheel").addEventListener("click", closeWheel);
    $("sheetWheel").addEventListener("click", (e) => { if (e.target.id === "sheetWheel") closeWheel(); });

    document.querySelectorAll("#orbitStage .orbit-node").forEach((n) => {
      n.addEventListener("click", () => {
        const act = n.dataset.act;
        closeWheel();
        if (act === "quiz") { openSheet("sheetP07"); switchP07Tab("quiz"); loadQuiz(); }
        else if (act === "fsrs") { openSheet("sheetP07"); switchP07Tab("fsrs"); renderFsrsCard(); }
        else if (act === "warmup") { openSheet("sheetWarmup"); if (B) B.getWarmupCase(state.activeMatterId || ""); }
        else if (act === "plan") { openSheet("sheetPlan"); }
        else if (act === "chat") { openSheet("sheetChat"); }
        else if (act === "live") { if (B) B.launchLiveWithModality("IGNITE"); }
      });
    });

    $("btnOpenCalendar").addEventListener("click", () => openCalendar());
    $("btnCalPrev").addEventListener("click", () => openCalendar(shiftMonth(state.calYearMonth || "2026-12", -1)));
    $("btnCalNext").addEventListener("click", () => openCalendar(shiftMonth(state.calYearMonth || "2026-12", 1)));
    $("btnQuickLive").addEventListener("click", () => { if (B) B.launchLiveWithModality("DESK_PEN"); haptic("tap"); });
    $("btnCyclePosture").addEventListener("click", () => {
      state.postureIdx = (state.postureIdx + 1) % POSTURES.length;
      $("btnCyclePosture").textContent = POSTURES[state.postureIdx].label;
      haptic("tick");
    });
    $("btnStartSlice").addEventListener("click", triggerStartClick);
    $("btnConfirmBrakeStart").addEventListener("click", () => {
      const ans = ($("inputBrakeAnswer").value || "").trim();
      const nonWs = ans.replace(/\s+/g, "").length;
      if (nonWs < 4) {
        $("inputBrakeAnswer").focus();
        return toast("先写至少 4 个实质字锁定契约，禁止空字跳过");
      }
      if (state.activeMatterId && B) {
        B.addFragmentNote(state.activeMatterId, `契约：${ans}`);
      }
      commitStartSlice(state.durationMin);
    });
    $("brakeQuickReplies").addEventListener("click", (e) => {
      const b = e.target.closest("[data-qrep]");
      if (b) $("inputBrakeAnswer").value = b.dataset.qrep;
    });
    $("brakeClarityRow").addEventListener("click", (e) => {
      const b = e.target.closest("[data-clarity]");
      if (!b) return;
      const idx = Number(b.dataset.clarity);
      closeSheet("sheetBrake");
      if (idx === 2) { if (B) B.launchLiveWithModality("STUCK_UNBLOCK"); }
      else commitStartSlice(idx === 1 ? 3 : 5);
    });

    // P02
    $("btnAddMatter").addEventListener("click", () => {
      const sel = $("inputMatterBoundPkg");
      let apps = [];
      try { apps = JSON.parse((B && B.listInstalledAppsJson()) || "[]"); } catch (_) {}
      sel.innerHTML = `<option value="">不绑定目标 App（静默单应用用）</option>` + apps.slice(0, 60).map((a) => `<option value="${esc(a.pkg)}">${esc(a.label)}</option>`).join("");
      openSheet("sheetForm");
    });
    $("btnSaveMatter").addEventListener("click", () => {
      const title = $("inputMatterTitle").value.trim();
      if (!title) return toast("请输入主线名");
      if (B) {
        const res = JSON.parse(B.saveMatter(JSON.stringify({
          lane: "MAINLINE",
          title,
          stage: $("inputMatterStage").value.trim(),
          nextStep: $("inputMatterNext").value.trim(),
          boundPkg: $("inputMatterBoundPkg").value || "",
        })));
        if (!res.ok) return toast(res.message);
      }
      $("inputMatterTitle").value = ""; $("inputMatterStage").value = ""; $("inputMatterNext").value = "";
      closeSheet("sheetForm");
    });
    $("mainlineList").addEventListener("click", (e) => {
      const item = e.target.closest(".origami-item");
      const btn = e.target.closest("[data-act]");
      if (!item || !btn) return;
      const mid = item.dataset.mid;
      const act = btn.dataset.act;
      if (act === "fold") { state.openMatterId = state.openMatterId === mid ? "" : mid; renderState(state.data); haptic("tick"); }
      else if (act === "run") { state.activeMatterId = mid; triggerStartClick(); }
      else if (act === "chat") { state.activeMatterId = mid; if (B) B.createChatSession(mid, ""); openSheet("sheetChat"); }
      else if (act === "scout") { if (B) B.runMatterScout(mid); toast("已生成 3 个待核问题"); }
      else if (act === "detail") { openMatterDetail(mid); }
    });
    $("btnToggleUsageDetail").addEventListener("click", () => $("usageDetailDrawer").classList.toggle("hidden"));
    $("btnToggleChores").addEventListener("click", () => { $("choreDrawer").classList.toggle("hidden"); $("achieveDrawer").classList.add("hidden"); });
    $("btnToggleAchieve").addEventListener("click", () => { $("achieveDrawer").classList.toggle("hidden"); $("choreDrawer").classList.add("hidden"); });
    $("btnQuickChoreAdd").addEventListener("click", () => {
      const t = $("inputQuickChore").value.trim();
      if (t && B) B.quickAddChore(t);
      $("inputQuickChore").value = "";
    });
    $("choreListMini").addEventListener("click", (e) => {
      const id = e.target.dataset.doneChore;
      if (id && B) B.completeMatter(id);
    });
    $("btnOpenP06").addEventListener("click", () => {
      const chores = (state.data && state.data.chores) || [];
      $("p06List").innerHTML = chores.map((c) => `<div class="ledger-row"><span>${esc(c.title)}</span><button class="mini-pill dark" data-p06-done="${esc(c.id)}">清空</button></div>`).join("") || `<div style="padding:18px;text-align:center;color:var(--ink-3);">已清空</div>`;
      openSheet("sheetP06");
    });
    $("p06List").addEventListener("click", (e) => {
      const id = e.target.dataset.p06Done;
      if (id && B) { B.completeMatter(id); e.target.closest(".ledger-row").remove(); }
    });

    // P03
    document.querySelectorAll(".seg-btn[data-mode]").forEach((b) => b.addEventListener("click", () => {
      if (B) B.setTimeModality(b.dataset.mode);
      haptic("tap");
    }));
    $("toggleFreeze").addEventListener("click", () => {
      const on = !$("toggleFreeze").classList.contains("on");
      if (B) B.toggleFreeze(on);
      haptic("tap");
    });
    $("btnDayModeChip").addEventListener("click", () => {
      const cur = (state.data && state.data.dayModeOverride) || "auto_calendar";
      const next = cur === "auto_calendar" ? "force_workday" : cur === "force_workday" ? "force_weekend" : "auto_calendar";
      if (B) B.setDayModeOverride(next);
      haptic("tap");
    });
    $("btnQuickRedeem").addEventListener("click", openRedeemSheet);
    $("redeemAppsList").addEventListener("click", (e) => {
      const btn = e.target.closest("[data-rd-pkg]");
      if (!btn || !B) return;
      B.redeemAppPass(btn.dataset.rdPkg, Number(btn.dataset.rdMin || 5));
      closeSheet("sheetRedeem");
    });
    $("btnOpenWhiteApps").addEventListener("click", () => openAppsSheet("STUDY"));
    $("btnOpenGreyApps").addEventListener("click", () => openAppsSheet("HYBRID"));
    $("btnOpenBlackApps").addEventListener("click", () => openAppsSheet("BLACK"));
    $("btnAppsFilterOnly").addEventListener("click", () => { state.appsOnlyTier = true; $("btnAppsFilterOnly").classList.add("dark"); $("btnAppsFilterAll").classList.remove("dark"); renderAppsList($("inputAppSearch").value); });
    $("btnAppsFilterAll").addEventListener("click", () => { state.appsOnlyTier = false; $("btnAppsFilterAll").classList.add("dark"); $("btnAppsFilterOnly").classList.remove("dark"); renderAppsList($("inputAppSearch").value); });
    $("btnOpenEngine").addEventListener("click", () => openSheet("sheetEngine"));

    // P04 Focus
    $("btnOpenBoundApp").addEventListener("click", () => { if (B) B.openBoundApp(""); });
    $("btnMicroSave").addEventListener("click", () => {
      $("inputMicroBookmark").value = "";
      openSheet("sheetMicroSave");
    });
    $("btnConfirmMicroSave").addEventListener("click", () => {
      const bm = ($("inputMicroBookmark").value || "").trim();
      if (bm.length < 3) return toast("至少写 3 个字");
      if (B) B.saveMicro3mBookmark(bm);
      closeSheet("sheetMicroSave");
    });
    $("btnOpenVerifyFromP04").addEventListener("click", () => { openSheet("sheetP07"); switchP07Tab("boss"); });
    $("btnAbortSlice").addEventListener("click", () => { if (B) B.abortSlice("用户中断"); });

    // Calendar & Diary
    $("pebbleGrid").addEventListener("click", (e) => {
      const dk = e.target.dataset.dk;
      if (dk) showDayDetail(dk);
    });
    $("btnDiaryCam").addEventListener("click", () => { if (B) B.pickDiaryPhoto(true); });
    $("btnDiaryPick").addEventListener("click", () => { if (B) B.pickDiaryPhoto(false); });
    $("btnSubmitDiary").addEventListener("click", () => { if (B) B.submitDailyDiary($("inputDiaryText").value); haptic("stamp"); });

    // P07 Boss Ticket
    document.querySelectorAll("[data-vtab]").forEach((b) => b.addEventListener("click", () => {
      switchP07Tab(b.dataset.vtab);
      if (b.dataset.vtab === "quiz") loadQuiz();
      if (b.dataset.vtab === "fsrs") renderFsrsCard();
    }));
    $("btnPickShot").addEventListener("click", () => { if (B) B.pickScreenshot(); });
    $("btnHarvestLive").addEventListener("click", () => {
      if (!B) return;
      const t = B.harvestGeminiReply();
      if (t) $("inputVerifyReport").value = t.slice(-600);
      else toast("未抓到 Live 文本，请复制最后回复粘贴");
    });
    $("btnAskBoss").addEventListener("click", () => {
      const r = $("inputVerifyReport").value.trim();
      if (r.length < 4) return toast("先写交付汇报再请 Boss 追问");
      if (B) B.requestBossFollowUp(r);
      toast("Boss 正在审阅...");
    });
    $("btnStampVerdict").addEventListener("click", () => {
      $("p07StampSeal").classList.remove("hit");
      void $("p07StampSeal").offsetWidth;
      $("p07StampSeal").classList.add("hit");
      haptic("stamp");
      if (B) B.submitBossDefenseVerdict($("inputVerifyReport").value, state.bossQuestion, $("inputBossDefense").value, $("inputEndBookmark").value);
    });
    $("quizTrackPills").addEventListener("click", (e) => {
      const b = e.target.closest("[data-qtrack]");
      if (!b) return;
      state.quizTrack = b.dataset.qtrack;
      document.querySelectorAll("[data-qtrack]").forEach((x) => x.classList.toggle("dark", x.dataset.qtrack === state.quizTrack));
      loadQuiz();
    });
    $("quizBody").addEventListener("click", (e) => {
      if (e.target.id === "btnRestartQuiz") return loadQuiz();
      if (e.target.id === "btnQuizNext") { state.quizIdx++; return renderQuizCard(); }
      const idx = e.target.dataset.qopt;
      if (idx === undefined) return;
      const expBox = $("quizExplainBox");
      if (expBox && !expBox.classList.contains("hidden")) return;
      const q = state.quizDeck[state.quizIdx];
      const ok = Number(idx) === Number(q.answerIdx);
      if (ok) state.quizSolved++;
      else { state.quizWrong++; state.quizWrongStems.push(q.stem); }
      if (expBox) {
        expBox.textContent = `${ok ? "答对！" : `正确答案：${String.fromCharCode(65 + Number(q.answerIdx))}`} ${q.explanation || ""}`.trim();
        expBox.classList.remove("hidden");
        $("btnQuizNext").classList.remove("hidden");
      } else {
        state.quizIdx++;
        renderQuizCard();
      }
      haptic("tick");
    });
    $("btnSyncPcQuiz").addEventListener("click", () => { if (B) B.syncPcQuizBank(); });
    $("btnGenAiQuiz").addEventListener("click", () => { if (B) B.generateAiQuiz("求职与行测"); });
    $("fsrsBody").addEventListener("click", (e) => {
      const id = e.target.dataset.fsrsId;
      if (!id || !B) return;
      B.rateFsrsCard(id, e.target.dataset.fsrsR);
      renderFsrsCard();
    });

    // Plan
    $("btnRunPlan").addEventListener("click", () => {
      if (B) B.runDailyPlanRound($("inputPlanReply").value);
      $("planDraftBox").textContent = "参谋推演中...";
    });

    // Chat
    $("btnNewBlankChat").addEventListener("click", () => { if (B) B.createChatSession("", "空白对话"); });
    $("chatMatterChips").addEventListener("click", (e) => {
      const b = e.target.closest("[data-chat-mid]");
      if (!b) return;
      state.activeMatterId = b.dataset.chatMid;
      if (B) B.createChatSession(state.activeMatterId, "");
    });
    $("chatSessionCollapse").addEventListener("click", (e) => {
      const b = e.target.closest("[data-sid]");
      if (b && B) B.switchChatSession(b.dataset.sid);
    });
    $("btnSendChat").addEventListener("click", () => {
      const msg = $("inputChatMsg").value.trim();
      if (!msg || !B) return;
      const sid = (state.data && state.data.activeSessionId) || "default";
      B.sendPartitionedChat(sid, state.activeMatterId || "", msg);
      $("inputChatMsg").value = "";
    });
    $("chatMsgList").addEventListener("click", (e) => {
      if (e.target.dataset.relay) { closeSheet("sheetChat"); setDuration(10, true); switchTab("p01"); haptic("tap"); }
    });

    // Engine drawer
    $("btnSaveA2").addEventListener("click", () => {
      if (!B) return;
      B.saveAgent2ApiConfig(JSON.stringify({
        baseUrl: $("cfgA2Url").value,
        apiKey: $("cfgA2Key").value || "***KEEP***",
        activeModel: $("cfgA2Model").value,
        modelsChainCsv: $("cfgA2Chain").value,
        backupEnabled: $("toggleBackupApi").classList.contains("on"),
        backupBaseUrl: $("cfgBkUrl").value,
        backupModel: $("cfgBkModel").value,
        backupApiKey: $("cfgBkKey").value || "***KEEP***",
        pcHubBaseUrl: $("cfgPcUrl").value,
        pcHubToken: $("cfgPcToken").value || "***KEEP***",
        pcSyncEnabled: $("togglePcSync").classList.contains("on"),
        pcVaultBriefEnabled: $("togglePcBrief").classList.contains("on"),
        deepTutorUrl: $("cfgDeepTutor").value,
      }));
    });
    $("btnTestA2").addEventListener("click", () => { if (B) B.testAgent2ApiModels($("cfgA2Url").value, $("cfgA2Key").value || "***KEEP***"); });
    $("toggleBackupApi").addEventListener("click", () => $("toggleBackupApi").classList.toggle("on"));
    $("togglePcSync").addEventListener("click", () => $("togglePcSync").classList.toggle("on"));
    $("togglePcBrief").addEventListener("click", () => $("togglePcBrief").classList.toggle("on"));
    $("btnBindObs").addEventListener("click", () => { if (B) B.pickObsidianFolder(); });
    $("btnReindexObs").addEventListener("click", () => { if (B) B.reindexObsidian(); });
    $("btnExportReport").addEventListener("click", () => { if (B) B.exportTodayReportToObsidian(); });
    $("btnSyncPcWallet").addEventListener("click", () => { if (B) B.syncPcWalletNow(); });
    $("btnOpenDeepTutor").addEventListener("click", () => { if (B) B.openDeepTutor5g(); });
    $("btnProbeGemini").addEventListener("click", () => { if (B) B.runGeminiProbe(); });
    $("btnShareScreen").addEventListener("click", () => { if (B) B.triggerScreenShareNow(); });
    $("btnDrop15").addEventListener("click", () => { state.dropThresh = 15; toast("切至 15s（点保存生效）"); });
    $("btnDrop30").addEventListener("click", () => { state.dropThresh = 30; toast("切至 30s（点保存生效）"); });
    $("toggleNightCurfew").addEventListener("click", () => $("toggleNightCurfew").classList.toggle("on"));
    $("toggleAllDayLive").addEventListener("click", () => $("toggleAllDayLive").classList.toggle("on"));
    $("toggleGrayscale").addEventListener("click", () => $("toggleGrayscale").classList.toggle("on"));
    $("toggleBrick").addEventListener("click", () => $("toggleBrick").classList.toggle("on"));
    $("toggleDaytimeQuiet").addEventListener("click", () => $("toggleDaytimeQuiet").classList.toggle("on"));
    $("btnSaveGuardOpts").addEventListener("click", () => {
      if (B && B.saveGuardOptionsV2) {
        B.saveGuardOptionsV2(
          state.dropThresh,
          $("cfgWifiSsid").value,
          $("toggleNightCurfew").classList.contains("on"),
          $("toggleAllDayLive").classList.contains("on"),
          $("toggleGrayscale").classList.contains("on"),
          $("toggleBrick").classList.contains("on"),
          Number($("cfgBrickThresh").value || 45),
          Number($("cfgBrickDur").value || 12),
          $("toggleDaytimeQuiet").classList.contains("on"),
        );
      } else if (B) {
        B.saveGuardOptions(state.dropThresh, $("cfgWifiSsid").value, $("toggleNightCurfew").classList.contains("on"));
      }
    });
    $("btnTriggerBrickNow").addEventListener("click", () => { if (B) B.triggerOffscreenBrickNow(Number($("cfgBrickDur").value || 10)); });
    $("toggleTestMode").addEventListener("click", () => {
      const on = !$("toggleTestMode").classList.contains("on");
      $("toggleTestMode").classList.toggle("on", on);
      $("testModePanel").classList.toggle("hidden", !on);
      if (B) B.setTestModeConfig(on, on ? ((state.data && state.data.testMode && state.data.testMode.speedMultiplier) || 1) : 1, "");
    });
    $("testModePanel").addEventListener("click", (e) => {
      const dm = e.target.closest("[data-tm-dm]");
      if (dm && B) return B.setDayModeOverride(dm.dataset.tmDm);
      const sp = e.target.closest("[data-tm-speed]");
      if (sp && B) return B.setTestModeConfig(true, Number(sp.dataset.tmSpeed), "");
      const pr = e.target.closest("[data-tm-preset]");
      if (pr && B) return B.setTestModeConfig(true, ((state.data && state.data.testMode && state.data.testMode.speedMultiplier) || 1), pr.dataset.tmPreset);
      const ig = e.target.closest("[data-ignite]");
      if (ig && B) return B.testIgniteAction(ig.dataset.ignite);
    });
    $("btnRunTenCheck").addEventListener("click", () => {
      if (!B) return;
      try {
        const list = JSON.parse(B.runTenPointSelfCheckJson() || "[]");
        $("tenCheckList").innerHTML = list.map((it) =>
          `<div class="check-row"><span><i class="check-dot ${it.ok ? "" : "fail"}"></i>${esc(it.name)}</span><span style="color:var(--ink-3);font-size:12px;">${esc(it.detail)}</span></div>`
        ).join("");
      } catch (_) {}
    });
    $("permGrid").addEventListener("click", (e) => {
      const k = e.target.dataset.perm;
      if (k && B) B.openPermissionSetting(k);
    });
    $("toggleDeviceAdmin").addEventListener("click", () => {
      const on = !$("toggleDeviceAdmin").classList.contains("on");
      if (B) B.toggleDeviceAdmin(on);
    });
    $("btnCopyCrash").addEventListener("click", () => { if (B) B.copyLastCrash(); });
    $("btnClearCrash").addEventListener("click", () => { if (B) B.clearLastCrash(); toast("已清空崩溃日志"); });
    $("policyVersionsList").addEventListener("click", (e) => {
      const rb = e.target.dataset.rb;
      if (rb && B) B.rollbackPolicyVersion(Number(rb));
    });

    // Apps tier drawer
    $("inputAppSearch").addEventListener("input", (e) => renderAppsList(e.target.value));
    $("appsList").addEventListener("click", (e) => {
      const pkg = e.target.dataset.appPkg;
      const tier = e.target.dataset.setTier;
      if (!pkg) return;
      const hit = state.appsCache.find((a) => a.pkg === pkg);
      if (hit) hit.tier = hit.tier === tier ? "NONE" : tier;
      renderAppsList($("inputAppSearch").value);
    });
    $("btnSaveApps").addEventListener("click", () => {
      const blk = state.appsCache.filter((a) => a.tier === "BLACK").map((a) => a.pkg);
      const hyb = state.appsCache.filter((a) => a.tier === "HYBRID").map((a) => a.pkg);
      const stu = state.appsCache.filter((a) => a.tier === "STUDY").map((a) => a.pkg);
      if (B) B.saveAppTiers(JSON.stringify(blk), JSON.stringify(hyb), JSON.stringify(stu));
      closeSheet("sheetApps");
    });

    // P05 Detail
    $("btnP05Run15").addEventListener("click", () => {
      if (!state.detailMatterId) return;
      state.activeMatterId = state.detailMatterId;
      closeSheet("sheetP05");
      setDuration(15, true);
      triggerStartClick();
    });
    $("btnP05ExportGemini").addEventListener("click", () => {
      if (state.detailMatterId && B) B.exportMatterToGemini(state.detailMatterId);
    });
    $("p05Timeline").addEventListener("click", (e) => {
      const del = e.target.closest("[data-del-frag]");
      if (!del || !B) return;
      B.deleteFragment(del.dataset.delFrag);
      openMatterDetail(state.detailMatterId);
    });
    $("btnAddFrag").addEventListener("click", () => {
      const s = $("inputFragNote").value.trim();
      if (s && B) { B.addFragmentNote(state.detailMatterId, s); $("inputFragNote").value = ""; openMatterDetail(state.detailMatterId); }
    });
    $("btnCompleteMatter").addEventListener("click", () => {
      if (state.detailMatterId && B) { B.completeMatter(state.detailMatterId); closeSheet("sheetP05"); }
    });
  }

  function switchP07Tab(vt) {
    const idx = vt === "quiz" ? 1 : vt === "fsrs" ? 2 : 0;
    $("p07SegThumb").style.transform = `translateX(${idx * 100}%)`;
    document.querySelectorAll("[data-vtab]").forEach((b) => {
      const active = b.dataset.vtab === vt;
      b.style.color = active ? "var(--ink-1)" : "rgba(255,255,255,.9)";
    });
    $("vtabBoss").classList.toggle("hidden", vt !== "boss");
    $("vtabQuiz").classList.toggle("hidden", vt !== "quiz");
    $("vtabFsrs").classList.toggle("hidden", vt !== "fsrs");
  }

  function loadQuiz() {
    try {
      const raw = B && B.getQuizDeckByTrackJson ? B.getQuizDeckByTrackJson(state.quizTrack) : (B && B.getQuizDeckJson());
      state.quizDeck = JSON.parse(raw || "[]");
    } catch (_) { state.quizDeck = []; }
    state.quizIdx = 0; state.quizSolved = 0; state.quizWrong = 0; state.quizWrongStems = [];
    renderQuizCard();
  }

  function openMatterDetail(mid) {
    state.detailMatterId = mid;
    const m = ((state.data && state.data.mainlines) || []).find((x) => x.id === mid);
    $("p05Title").textContent = (m && m.title) || "主线详情";
    try {
      const det = JSON.parse((B && B.getMatterDetailJson(mid)) || "{}");
      $("p05Timeline").innerHTML = (det.fragments || []).map((f) =>
        `<div class="ledger-row" style="gap:8px;"><span style="flex:1;">${esc(f.summary)}</span><button class="mini-pill" data-del-frag="${esc(f.id)}">删</button></div>`
      ).join("") || `<div style="padding:14px;color:var(--ink-3);">暂无挂载线索</div>`;
    } catch (_) {}
    openSheet("sheetP05");
  }

  window.__onNextAsync = function (ev, payload) {
    if (ev === "refresh") return renderState(payload);
    if (ev === "toast") return toast(payload && payload.message);
    if (ev === "navigate") {
      const tab = payload && payload.tab;
      if (tab === "calendar") return openCalendar();
      if (tab === "p04") return $("focusOverlay").classList.add("open");
      if (tab === "p06") return $("btnOpenP06").click();
      return switchTab(tab || "p01");
    }
    if (ev === "screenshot") {
      if (payload && payload.ok && payload.thumb) {
        $("p07ShotImg").src = payload.thumb;
        $("p07ShotImg").classList.remove("hidden");
      }
      toast(payload && payload.reason);
    }
    if (ev === "diaryPhoto") {
      if (payload && payload.ok && payload.thumb) {
        $("diaryPreviewImg").src = payload.thumb;
        $("diaryPreviewImg").classList.remove("hidden");
        toast("独立新图就绪");
      } else {
        toast((payload && payload.reason) || "请换一张独立新图");
      }
    }
    if (ev === "diaryResult") {
      toast(payload && payload.message);
      if (payload && payload.ok) {
        $("inputDiaryText").value = "";
        $("diaryPreviewImg").classList.add("hidden");
        openCalendar();
      }
    }
    if (ev === "bossChallenge") {
      state.bossQuestion = (payload && payload.question) || "";
      $("bossChallengeText").textContent = state.bossQuestion;
      $("bossChallengeBox").classList.remove("hidden");
    }
    if (ev === "verdictResult") {
      const v = payload || {};
      const box = $("verdictBanner");
      box.classList.remove("hidden");
      box.textContent = v.tier === "PASS" ? `合格 +${v.bankDeltaMin} 积分 · ${v.rule || ""}` : v.tier === "CONVERGE" ? `收敛返工 5m · ${v.gap || ""}` : `${v.tier} · ${v.tip || ""}`;
      if (v.tier === "PASS") {
        $("bossChallengeBox").classList.add("hidden");
        $("inputBossDefense").value = "";
      }
    }
    if (ev === "planRoundResult") {
      $("planDraftBox").textContent = (payload && payload.reply) || "";
      state.lastPlanSlices = (payload && payload.slices) || [];
      const rows = state.lastPlanSlices.map((s) => `<div class="ledger-row"><span>${esc(s.title)} · ${esc(s.next_step)}</span><span class="tabular">${s.duration_min || 15}m</span></div>`).join("");
      $("planSlicesBox").innerHTML = rows + (state.lastPlanSlices.length ? `<button class="btn-pill-full" id="btnAdoptPlanSlices" style="margin-top:10px;">采纳写入主线</button>` : "");
      const adoptBtn = $("btnAdoptPlanSlices");
      if (adoptBtn) adoptBtn.addEventListener("click", () => {
        if (B) B.importPlanJson(JSON.stringify(state.lastPlanSlices));
        closeSheet("sheetPlan");
      });
    }
    if (ev === "a2ModelsResult") {
      toast((payload && payload.message) || "测通完成");
      if (payload && payload.models && payload.models.length) {
        $("cfgA2Chain").value = payload.models.slice(0, 6).join(",");
      }
    }
    if (ev === "geminiProbe") toast((payload && payload.summary) || "诊断完成");
    if (ev === "quizDeck") {
      state.quizDeck = Array.isArray(payload) ? payload : [];
      state.quizIdx = 0; state.quizSolved = 0; state.quizWrong = 0; state.quizWrongStems = [];
      renderQuizCard();
    }
    if (ev === "quizResult") {
      const rb = $("quizResultBanner");
      if (rb) {
        rb.textContent = (payload && payload.summary) || "结算完成";
        rb.classList.remove("hidden");
      }
      toast((payload && payload.summary) || "快通结算完成");
    }
    if (ev === "chatSwitched") {
      if (payload && payload.matterId !== undefined) state.activeMatterId = payload.matterId || "";
      toast("已切换独立会话");
    }
    if (ev === "scoutResult") {
      if (payload && payload.matterId && state.detailMatterId === payload.matterId) {
        openMatterDetail(payload.matterId);
      }
    }
    if (ev === "warmupCase") {
      const w = payload || {};
      $("warmupBody").innerHTML = `<div style="font-size:18px;font-weight:900;margin-bottom:12px;">${esc(w.prompt)}</div><button class="btn-pill-full ghost" style="margin-bottom:8px;" onclick="this.textContent='✓ ${esc(w.nudge)}'">A · ${esc(w.optionA)}</button><button class="btn-pill-full ghost" onclick="this.textContent='→ ${esc(w.nudge)}'">B · ${esc(w.optionB)}</button>`;
    }
  };

  buildDialTicks();
  buildScrubber();
  bindEvents();
  try {
    const initial = B ? JSON.parse(B.getStateJson() || "{}") : null;
    if (initial && initial.nowMs) renderState(initial);
  } catch (_) {}
})();
