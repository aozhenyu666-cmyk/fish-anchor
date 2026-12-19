/* V26.12.0 Unified Cungen-Inspired 4+1 Companion OS Shell (100% Offline, Zero Finance Wording) */
(function () {
  var state = {
    tab: 'today', // 'today' | 'calendar' | 'insights' | 'hub'
    selectedDayKey: '',
    monthKey: '',
    snap: null,
    chatMessages: [],
    stubIndex: 0,
    rippleRaf: 0,
    rippleRunning: false,
  };

  function br() {
    return typeof window.YumaoBridge !== 'undefined' ? window.YumaoBridge : null;
  }

  function esc(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function toast(msg, tone) {
    if (window.CompanionDS && window.CompanionDS.toast) {
      window.CompanionDS.toast(msg, tone || 'info');
      return;
    }
    var el = document.getElementById('cg-toast');
    if (!el) return;
    el.textContent = msg || '';
    el.classList.remove('hidden');
    clearTimeout(toast._t);
    toast._t = setTimeout(function () { el.classList.add('hidden'); }, 2400);
  }

  function pad2(n) { return n < 10 ? ('0' + n) : String(n); }

  function todayIso() {
    var d = new Date();
    return d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate());
  }

  function weekdayLabel(isoDate) {
    var parts = (isoDate || todayIso()).split('-');
    var d = new Date(parseInt(parts[0], 10), parseInt(parts[1], 10) - 1, parseInt(parts[2], 10));
    var names = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];
    return names[d.getDay()] + ' · ' + parseInt(parts[1], 10) + '月' + parseInt(parts[2], 10) + '日';
  }

  function shiftMonth(ym, delta) {
    var parts = ym.split('-');
    var y = parseInt(parts[0], 10);
    var m = parseInt(parts[1], 10) - 1 + delta;
    var d = new Date(y, m, 1);
    return d.getFullYear() + '-' + pad2(d.getMonth() + 1);
  }

  function loadSnapshot() {
    if (!state.selectedDayKey) state.selectedDayKey = todayIso();
    if (!state.monthKey) state.monthKey = state.selectedDayKey.slice(0, 7);
    var b = br();
    if (b && b.getCompanionOsSnapshotJson) {
      try {
        state.snap = JSON.parse(b.getCompanionOsSnapshotJson(state.selectedDayKey, state.monthKey));
        if (state.snap && state.snap.todayKey && !loadSnapshot._initedDay) {
          loadSnapshot._initedDay = true;
          state.selectedDayKey = state.snap.todayKey;
          state.monthKey = state.snap.monthKey || state.snap.todayKey.slice(0, 7);
        }
      } catch (e) {
        state.snap = state.snap || null;
      }
    }
    render();
  }

  // ==================== INLINE SVG ICONS (Monochrome Lucide-style, 100% offline) ====================
  var SVG = {
    ai: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="8" width="16" height="12" rx="4"></rect><line x1="12" y1="4" x2="12" y2="8"></line><circle cx="9" cy="14" r="1"></circle><circle cx="15" cy="14" r="1"></circle></svg>',
    plus: '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><line x1="12" y1="5" x2="12" y2="19"></line><line x1="5" y1="12" x2="19" y2="12"></line></svg>',
    shield: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3l7 3v5c0 5-3.2 8.5-7 10-3.8-1.5-7-5-7-10V6l7-3z"></path><polyline points="9 12 11 14 15 10"></polyline></svg>',
    spark: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3l2.2 5.8L20 11l-5.8 2.2L12 19l-2.2-5.8L4 11l5.8-2.2z"></path></svg>',
    inbox: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="22 12 16 12 14 15 10 15 8 12 2 12"></polyline><path d="M5.45 5.11L2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"></path></svg>',
    book: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"></path><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"></path></svg>',
    sliders: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><line x1="4" y1="21" x2="4" y2="14"></line><line x1="4" y1="10" x2="4" y2="3"></line><line x1="12" y1="21" x2="12" y2="12"></line><line x1="12" y1="8" x2="12" y2="3"></line><line x1="20" y1="21" x2="20" y2="16"></line><line x1="20" y1="12" x2="20" y2="3"></line></svg>',
    bolt: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"></polygon></svg>',
    cpu: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="4" width="16" height="16" rx="2"></rect><rect x="9" y="9" width="6" height="6"></rect></svg>',
    refresh: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8"></path><path d="M21 3v5h-5"></path><path d="M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16"></path></svg>',
    target: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="9"></circle><circle cx="12" cy="12" r="5"></circle><circle cx="12" cy="12" r="1.5"></circle></svg>',
    bell: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"></path><path d="M13.73 21a2 2 0 0 1-3.46 0"></path></svg>',
    check: '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"></polyline></svg>',
    file: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline></svg>',
  };

  function safeSnap() {
    return state.snap || {
      todayKey: todayIso(),
      selectedDayKey: state.selectedDayKey || todayIso(),
      monthKey: state.monthKey || todayIso().slice(0, 7),
      dayMode: { modeLabel: '工作日模式', windowLabel: '日间', minuteOfDay: new Date().getHours() * 60 + new Date().getMinutes(), isWeekend: false, isBusyWindow: false },
      policy: { version: 1, defaultBlockMin: 25, changeReason: '出厂默认', threeTier: { workdayEntDailyHardCapMin: 15, weekendEntDailyHardCapMin: 45, bufferSinglePassMin: 5 }, redemption: { busyCostMultiplier: 2, idleCostMultiplier: 1, busyGlobalCooldownMin: 25, idleGlobalCooldownMin: 12 } },
      policyHistory: [1],
      health: { a11yAlive: false, usageStatsOk: false, overlayOk: false, batteryIgnored: false, exactAlarmOk: false, shizukuOk: false, allCoreGreen: false },
      blocks: [],
      dayCounts: {},
      echoes: [],
      inputQueue: [],
      tuningLogs: [],
      incidentsCount: 0,
      recentIncidents: [],
      bankMin: 0,
      studyTodayMin: 0,
      entTodayMin: 0,
      entCapMin: 15,
      globalCooldownRemMin: 0,
      redeemQuote5: { allowed: false, costMin: 10, grantedMin: 5, rateLabel: '忙时 2:1', rejectReason: '尚未连接原生桥' },
      sceneTemplate: { kind: 'morning', title: '早间 90s 定锚', subtitle: '点击新建首个原子块', checklist: ['选定今日必成首块', '立刻拉起学习入口'], suggestedActionLabel: '开始', suggestedMinutes: 20 },
      weekBars: [],
      blacklistApps: [],
      apiConfigured: false,
      obsidianBound: false,
      obsidianIndexedCount: 0,
      doneTodayCount: 0,
      totalTodayCount: 0,
      verifiedUnitsToday: 0,
    };
  }

  // ==================== WATER RIPPLE CANVAS (Paused offscreen/hidden/reduced-motion) ====================
  function stopWaterRipple() {
    state.rippleRunning = false;
    if (state.rippleRaf) {
      cancelAnimationFrame(state.rippleRaf);
      state.rippleRaf = 0;
    }
  }

  function startWaterRipple() {
    stopWaterRipple();
    var canvas = document.getElementById('cg-water-canvas');
    if (!canvas || state.tab !== 'calendar') return;
    var reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    var ctx = canvas.getContext('2d');
    if (!ctx) return;
    var rect = canvas.getBoundingClientRect();
    var dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.max(200, Math.round(rect.width * dpr));
    canvas.height = Math.max(200, Math.round(rect.height * dpr));
    ctx.scale(dpr, dpr);
    var w = rect.width || 320;
    var h = rect.height || 260;

    function drawFrame(t) {
      ctx.clearRect(0, 0, w, h);
      var grad = ctx.createLinearGradient(0, 0, 0, h);
      grad.addColorStop(0, 'rgba(176, 212, 240, 0.55)');
      grad.addColorStop(1, 'rgba(218, 236, 250, 0.35)');
      ctx.fillStyle = grad;
      ctx.fillRect(0, 0, w, h);

      // Gentle caustic rings
      for (var i = 0; i < 4; i++) {
        var cx = w * (0.2 + i * 0.22) + Math.sin(t * 0.0007 + i * 1.9) * 20;
        var cy = h * (0.28 + (i % 2) * 0.38) + Math.cos(t * 0.0006 + i * 1.4) * 16;
        var rad = 34 + ((t * 0.025 + i * 28) % 68);
        var alpha = Math.max(0, 0.28 * (1 - rad / 102));
        ctx.beginPath();
        ctx.arc(cx, cy, rad, 0, Math.PI * 2);
        ctx.strokeStyle = 'rgba(255, 255, 255, ' + alpha.toFixed(3) + ')';
        ctx.lineWidth = 2.2;
        ctx.stroke();
      }
      // Subtle specular caustic mesh lines
      ctx.strokeStyle = 'rgba(255, 255, 255, 0.32)';
      ctx.lineWidth = 1.2;
      for (var r = 0; r < 5; r++) {
        ctx.beginPath();
        var baseY = (r + 0.5) * (h / 5);
        for (var x = 0; x <= w; x += 24) {
          var y = baseY + Math.sin(x * 0.024 + t * 0.0012 + r) * 8 + Math.cos(x * 0.015 - t * 0.0009 + r * 2) * 5;
          if (x === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
        }
        ctx.stroke();
      }
    }

    drawFrame(0);
    if (reduced || document.hidden) return;
    state.rippleRunning = true;
    function loop(ts) {
      if (!state.rippleRunning || document.hidden || state.tab !== 'calendar') {
        stopWaterRipple();
        return;
      }
      drawFrame(ts);
      state.rippleRaf = requestAnimationFrame(loop);
    }
    state.rippleRaf = requestAnimationFrame(loop);
  }

  // ==================== RENDER TAB 1: TODAY ====================
  function renderToday(s) {
    var curHour = Math.floor((s.dayMode.minuteOfDay || 540) / 60);
    var startHr = Math.max(0, Math.min(16, curHour - 4));
    var labels = [];
    for (var i = 0; i <= 7; i++) labels.push(String((startHr + i) % 24));
    var needlePct = (((s.dayMode.minuteOfDay || 540) / 60 - startHr) / 7) * 100;
    needlePct = Math.max(8, Math.min(92, needlePct));

    var stubItems = [];
    (s.blocks || []).forEach(function (b) {
      stubItems.push({ kind: 'block', id: b.id, title: b.title, meta: b.timeRange + ' · ' + b.statusLabel, val: b.expectedMin + 'm', hint: '点一下主动拉起或验收', targetPkg: b.targetPkg });
    });
    (s.echoes || []).slice(0, 2).forEach(function (e) {
      stubItems.push({ kind: 'echo', id: e.id, title: e.correctionRule, meta: '回响队列 · P' + e.priority, val: '待消化', hint: e.followUpQuestion || '点一下标记已消化' });
    });
    if (stubItems.length === 0) {
      stubItems.push({ kind: 'empty', title: '今天还没排定原子块', meta: weekdayLabel(s.todayKey), val: s.policy.defaultBlockMin + 'm', hint: '点一下，建第一个质询排期' });
    }
    var activeStub = stubItems[state.stubIndex % stubItems.length];

    var doneCnt = s.doneTodayCount || 0;
    var totalCnt = s.totalTodayCount || 0;
    var openCnt = Math.max(0, totalCnt - doneCnt);
    var maxBar = 1;
    (s.weekBars || []).forEach(function (w) { if (w.min > maxBar) maxBar = w.min; });
    var dayChars = ['一', '二', '三', '四', '五', '六', '日'];
    var barHtml = (s.weekBars || []).map(function (w, idx) {
      var pct = Math.max(6, Math.round((w.min / maxBar) * 100));
      var lbl = dayChars[idx] || '';
      return '<div class="cg-bar-col"><div class="cg-bar-track"><div class="cg-bar-fill" style="height:' + (w.min > 0 ? pct : 3) + '%;"></div></div><span class="cg-bar-day">' + lbl + '</span></div>';
    }).join('');

    var recentHtml = (s.blocks || []).slice(0, 4).map(function (b) {
      var chipCls = b.status === 'verified' ? 'green' : (b.status === 'missed' || b.status === 'rescheduled' ? 'amber' : '');
      return '<div class="cg-card" style="padding:12px 14px;" onclick="window.__cgOpenBlockSheet(\'' + esc(b.id) + '\')">' +
        '<div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">' +
        '<div style="min-width:0;"><div style="font-weight:800;font-size:15px;">' + esc(b.title) + '</div>' +
        '<div style="font-size:12px;color:#848A95;margin-top:2px;">' + esc(b.timeRange) + ' · 预期 ' + b.expectedMin + 'm' + (b.actualMin > 0 ? (' / 实际 ' + b.actualMin + 'm') : '') + '</div></div>' +
        '<span class="cg-chip ' + chipCls + '">' + esc(b.statusLabel) + '</span></div></div>';
    }).join('');

    return '' +
      '<section class="cg-hero-today">' +
        '<div class="cg-hero-row">' +
          '<div><h1 class="cg-hero-title">今天</h1><div class="cg-hero-sub">' + esc(weekdayLabel(s.todayKey)) + ' · ' + esc(s.dayMode.modeLabel) + '</div>' +
          '<button type="button" class="cg-live-pill" onclick="window.__cgLaunchLiveCoach()"><span class="cg-live-dot"></span><span>Live 读屏教练 · 点此唤起</span></button></div>' +
          '<div class="cg-hero-actions">' +
            '<button type="button" class="cg-glass-circle" aria-label="AI 参谋" onclick="window.__cgOpenAiDispatcher()">' + SVG.ai + '</button>' +
            '<button type="button" class="cg-glass-circle" aria-label="新建排期" onclick="window.__cgOpenNewBlockModal()">' + SVG.plus + '</button>' +
          '</div>' +
        '</div>' +
        '<div class="cg-stub-wrap">' +
          '<button type="button" class="cg-ticket-stub" onclick="window.__cgTapHeroStub()">' +
            '<div class="cg-stub-icon-box">' + (activeStub.kind === 'echo' ? SVG.bell : SVG.plus) + '</div>' +
            '<div class="cg-stub-title">' + esc(activeStub.title.slice(0, 28)) + '</div>' +
            '<div class="cg-stub-date">' + esc(activeStub.meta) + '</div>' +
            '<div class="cg-stub-tear"></div>' +
            '<div class="cg-stub-metric">' + esc(activeStub.val) + '</div>' +
            '<div class="cg-stub-hint">' + esc(activeStub.hint.slice(0, 28)) + (stubItems.length > 1 ? (' · 点换下一张 ' + ((state.stubIndex % stubItems.length) + 1) + '/' + stubItems.length) : '') + '</div>' +
          '</button>' +
        '</div>' +
        '<div class="cg-ruler-area">' +
          '<div class="cg-ruler-band ' + (s.dayMode.isBusyWindow ? 'busy' : 'idle') + '"></div>' +
          '<div class="cg-ruler-ticks"></div>' +
          '<div class="cg-crimson-needle" style="left:' + needlePct.toFixed(1) + '%;"></div>' +
          '<div class="cg-ruler-labels">' + labels.map(function (l) { return '<span>' + l + '</span>'; }).join('') + '</div>' +
        '</div>' +
      '</section>' +
      '<section class="cg-sheet-body">' +
        '<div class="cg-sheet-handle"></div>' +
        '<div class="cg-kpi-big-row"><div class="cg-kpi-big">' + (s.studyTodayMin || 0) + ' <small>分钟 · 今日专注</small></div><span class="cg-chip ' + (s.dayMode.isBusyWindow ? 'amber' : 'green') + '">' + esc(s.dayMode.windowLabel) + '</span></div>' +
        '<div class="cg-split-bar">' +
          '<div class="cg-split-left"><span class="cg-split-lbl">已验收</span><span class="cg-split-val">' + doneCnt + ' 块</span></div>' +
          '<div class="cg-split-right"><span class="cg-split-lbl">待推进</span><span class="cg-split-val">' + openCnt + ' 块</span></div>' +
        '</div>' +
        '<div class="cg-card cg-row-card" onclick="window.__cgOpenSceneTemplateModal()">' +
          '<span class="cg-icon-tile amber">' + SVG.spark + '</span>' +
          '<div style="flex:1;min-width:0;"><div style="font-weight:800;font-size:15px;">' + esc(s.sceneTemplate.title) + '</div><div style="font-size:12px;color:#848A95;margin-top:2px;">' + esc(s.sceneTemplate.subtitle) + '</div></div>' +
          '<span style="font-size:22px;color:#848A95;">+</span>' +
        '</div>' +
        '<div class="cg-bento-2">' +
          '<div class="cg-card">' +
            '<div style="display:flex;justify-content:space-between;font-size:13px;font-weight:700;"><span>本周</span><span>' + (s.weekBars || []).reduce(function (a, b) { return a + (b.min || 0); }, 0) + 'm</span></div>' +
            '<div class="cg-week-bars">' + barHtml + '</div>' +
          '</div>' +
          '<div class="cg-card" onclick="window.__cgOpenRedeemModal()">' +
            '<div style="display:flex;justify-content:space-between;align-items:center;"><span class="cg-chip ' + (s.health.allCoreGreen ? 'green' : 'amber') + '">' + (s.health.allCoreGreen ? '守卫正常' : '待自检') + '</span><span style="font-size:11.5px;color:#848A95;">' + (s.globalCooldownRemMin > 0 ? ('停滞' + s.globalCooldownRemMin + 'm') : '可兑换') + '</span></div>' +
            '<div style="font-size:12px;color:#848A95;margin-top:14px;">时间银行</div>' +
            '<div style="font-size:26px;font-weight:800;font-variant-numeric:tabular-nums;">' + (s.bankMin || 0) + '<small style="font-size:13px;font-weight:600;color:#848A95;"> m</small></div>' +
            '<div style="font-size:11.5px;color:#15803D;font-weight:700;margin-top:4px;">娱乐 ' + (s.entTodayMin || 0) + '/' + (s.entCapMin || 15) + 'm · 点此兑换</div>' +
          '</div>' +
        '</div>' +
        '<div class="cg-section-title"><span>最近时段票根</span><button type="button" class="cg-link-btn" style="font-size:13px;" onclick="window.__cgReplanToday()">动态重排</button></div>' +
        (recentHtml || '<div class="cg-card" style="text-align:center;color:#848A95;padding:24px 16px;" onclick="window.__cgOpenNewBlockModal()"><div style="font-weight:700;color:#17181C;margin-bottom:4px;">还没有时段票根</div><div>点这里或右上角 + 建第一个带质询的原子块</div></div>') +
        '<div class="cg-section-title"><span>核心调度入口</span></div>' +
        '<div class="cg-bento-2" style="margin-bottom:10px;">' +
          '<div class="cg-card cg-mini-entry" onclick="window.__cgOpenPlanningHub(\'all\')">' +
            '<span class="cds-icon-tile green">' + ((window.CompanionDS && window.CompanionDS.icons.grid) || SVG.cpu) + '</span>' +
            '<div style="font-weight:800;font-size:14.5px;margin-top:8px;">四大部门</div>' +
            '<div style="font-size:11.5px;color:#838B9A;margin-top:2px;">收集 / 谋划 / 规划 / 行为</div>' +
          '</div>' +
          '<div class="cg-card cg-mini-entry" onclick="window.__cgOpenVerification()">' +
            '<span class="cds-icon-tile amber">' + ((window.CompanionDS && window.CompanionDS.icons.camera) || SVG.check) + '</span>' +
            '<div style="font-weight:800;font-size:14.5px;margin-top:8px;">阶梯硬验收</div>' +
            '<div style="font-size:11.5px;color:#838B9A;margin-top:2px;">拍图或文本 · 2次可降级</div>' +
          '</div>' +
        '</div>' +
        '<div class="cg-card cg-row-card" onclick="window.__cgOpenSanctuary()">' +
          '<span class="cds-icon-tile blue">' + SVG.bolt + '</span>' +
          '<div style="flex:1;min-width:0;"><div style="font-weight:800;font-size:15px;">进入链式认知挑刺</div><div style="font-size:12px;color:#838B9A;">单拍聚焦 · 乱序选项 · 自动写入回响队列</div></div>' +
          '<span style="color:#838B9A;flex-shrink:0;">›</span>' +
        '</div>' +
      '</section>';
  }

  // ==================== RENDER TAB 2: CALENDAR (Water Ripple Pool) ====================
  function renderCalendar(s) {
    var parts = (s.monthKey || todayIso().slice(0, 7)).split('-');
    var y = parseInt(parts[0], 10);
    var m = parseInt(parts[1], 10);
    var firstDay = new Date(y, m - 1, 1);
    var startOffset = (firstDay.getDay() + 6) % 7; // Mon=0
    var daysInMonth = new Date(y, m, 0).getDate();
    var cells = [];
    for (var i = 0; i < startOffset; i++) cells.push('<div class="cg-cal-cell empty"></div>');
    for (var d = 1; d <= daysInMonth; d++) {
      var dk = y + '-' + pad2(m) + '-' + pad2(d);
      var sel = dk === state.selectedDayKey;
      var cnt = (s.dayCounts && s.dayCounts[dk]) || 0;
      cells.push('<button type="button" class="cg-cal-cell ' + (sel ? 'selected' : '') + '" onclick="window.__cgPickDay(\'' + dk + '\')">' + d + (cnt > 0 ? '<span class="cg-cal-dot"></span>' : '') + '</button>');
    }
    var blocksHtml = (s.blocks || []).map(function (b) {
      return '<div class="cg-card" style="padding:13px 15px;" onclick="window.__cgOpenBlockSheet(\'' + esc(b.id) + '\')">' +
        '<div style="display:flex;justify-content:space-between;align-items:center;">' +
        '<div><div style="font-weight:800;">' + esc(b.title) + '</div><div style="font-size:12px;color:#848A95;">' + esc(b.timeRange) + ' · ' + esc(b.projectTag) + ' · 预测' + b.expectedMin + 'm / 实际' + b.actualMin + 'm</div></div>' +
        '<span class="cg-chip ' + (b.status === 'verified' ? 'green' : '') + '">' + esc(b.statusLabel) + '</span></div></div>';
    }).join('');

    return '' +
      '<section class="cg-hero-cal">' +
        '<div class="cg-sunbeam"></div><div class="cg-cal-watermark">' + m + '</div>' +
        '<div class="cg-hero-row" style="position:relative;z-index:2;">' +
          '<div><h1 class="cg-hero-title">' + m + '月</h1><div class="cg-hero-sub">' + esc(s.dayMode.modeLabel) + ' · ' + Object.keys(s.dayCounts || {}).length + ' 天有记录</div></div>' +
          '<div class="cg-hero-actions">' +
            '<button type="button" class="cg-glass-circle" style="font-size:14px;font-weight:800;" onclick="window.__cgShiftMonth(-1)">‹</button>' +
            '<button type="button" class="cg-glass-circle" style="font-size:14px;font-weight:800;" onclick="window.__cgShiftMonth(1)">›</button>' +
            '<button type="button" class="cg-glass-circle" onclick="window.__cgOpenNewBlockModal()">' + SVG.plus + '</button>' +
          '</div>' +
        '</div>' +
        '<div class="cg-pool-card">' +
          '<canvas id="cg-water-canvas" class="cg-water-canvas"></canvas>' +
          '<div class="cg-cal-weekdays"><span>一</span><span>二</span><span>三</span><span>四</span><span>五</span><span>六</span><span>日</span></div>' +
          '<div class="cg-cal-grid">' + cells.join('') + '</div>' +
        '</div>' +
      '</section>' +
      '<section style="padding:16px;">' +
        '<div class="cg-section-title" style="margin-top:0;"><span>' + esc(weekdayLabel(state.selectedDayKey)) + '</span><button type="button" class="cg-link-btn" style="font-size:13px;" onclick="window.__cgOpenNewBlockModal()">+ 新建时段</button></div>' +
        (blocksHtml || '<div class="cg-card" style="text-align:center;color:#848A95;padding:22px;" onclick="window.__cgOpenNewBlockModal()">这天还没有排期 · <strong style="color:#2563EB;">+ 建一块</strong></div>') +
      '</section>';
  }

  // ==================== RENDER TAB 3: INSIGHTS (Prediction -> Verification Evolution) ====================
  function renderInsights(s) {
    var mNum = parseInt((s.monthKey || todayIso().slice(0, 7)).split('-')[1], 10);
    var totalBlocks = Object.keys(s.dayCounts || {}).reduce(function (a, k) { return a + (s.dayCounts[k] || 0); }, 0);
    var logsHtml = (s.tuningLogs || []).slice(0, 5).map(function (t) {
      return '<div class="cg-card" style="padding:12px 14px;">' +
        '<div style="display:flex;justify-content:space-between;align-items:center;"><span style="font-weight:800;font-size:13.5px;">' + esc(t.dayKey) + ' · ' + esc(t.domain) + '</span><span class="cg-chip ' + (t.applied ? 'green' : '') + '">v' + t.configVerBefore + '→v' + t.configVerAfter + '</span></div>' +
        '<div style="font-size:12px;color:#4E535D;margin-top:4px;">' + esc(t.deltaSummary) + '</div>' +
        '<div style="font-size:12px;color:#848A95;margin-top:3px;">' + esc(t.changeReason) + '</div></div>';
    }).join('');
    var cols6 = [];
    for (var i = 5; i >= 0; i--) {
      var ym = shiftMonth(s.monthKey || todayIso().slice(0, 7), -i);
      var lbl = parseInt(ym.split('-')[1], 10) + '月';
      var val = (i === 0) ? totalBlocks : 0;
      var hPct = val > 0 ? Math.min(100, Math.max(18, val * 12)) : 6;
      cols6.push('<div class="cg-bar-col"><div class="cg-bar-track" style="width:14px;"><div class="cg-bar-fill" style="height:' + hPct + '%;"></div></div><span class="cg-bar-day">' + lbl + '</span></div>');
    }

    return '' +
      '<section class="cg-hero-insights">' +
        '<div class="cg-month-nav"><button type="button" class="cg-link-btn" style="color:#17181C;font-size:22px;" onclick="window.__cgShiftMonth(-1)">‹</button><span>' + mNum + '月洞察</span><button type="button" class="cg-link-btn" style="color:#17181C;font-size:22px;" onclick="window.__cgShiftMonth(1)">›</button></div>' +
        '<div class="cg-card">' +
          '<div style="font-size:12.5px;color:#848A95;font-weight:600;">本月时段块数</div>' +
          '<div class="cg-kpi-big" style="margin:4px 0 14px;">' + totalBlocks + ' <small>块</small></div>' +
          '<div style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px;">' +
            '<div><div style="font-size:11.5px;color:#848A95;">今日已验</div><div style="font-size:17px;font-weight:800;">' + (s.doneTodayCount || 0) + '</div></div>' +
            '<div><div style="font-size:11.5px;color:#848A95;">未消化回响</div><div style="font-size:17px;font-weight:800;">' + ((s.echoes || []).length) + '</div></div>' +
            '<div><div style="font-size:11.5px;color:#848A95;">异常采集</div><div style="font-size:17px;font-weight:800;">' + (s.incidentsCount || 0) + '</div></div>' +
          '</div>' +
        '</div>' +
        '<div class="cg-card cg-row-card" onclick="window.__cgRunTuningNow()">' +
          '<span class="cg-icon-tile lavender">' + SVG.target + '</span>' +
          '<div style="flex:1;"><div style="font-weight:800;font-size:15px;">运行预测—验证自动调优</div><div style="font-size:12px;color:#848A95;">当前热配置 v' + s.policy.version + ' · 默认单块 ' + s.policy.defaultBlockMin + 'm</div></div>' +
          '<span style="color:#848A95;">›</span>' +
        '</div>' +
        '<div class="cg-card">' +
          '<div style="display:flex;justify-content:space-between;align-items:center;"><strong style="font-size:16px;">近 6 个月</strong><span style="font-size:11.5px;color:#848A95;">实际记录分布</span></div>' +
          '<div class="cg-6m-bars">' + cols6.join('') + '</div>' +
        '</div>' +
        '<div class="cg-section-title"><span>调优与回滚记录</span><button type="button" class="cg-link-btn" style="font-size:13px;" onclick="window.__cgRollbackPolicy()">一键回滚上一版</button></div>' +
        (logsHtml || '<div class="cg-card" style="color:#848A95;font-size:13.5px;">执行并结算至少 3 个时段块后，这里会生成基于真实偏差的参数调优记录。</div>') +
      '</section>';
  }

  // ==================== RENDER TAB 4: HUB (Grouped White Settings Cards) ====================
  function renderHub(s) {
    var h = s.health || {};
    var okCount = ['a11yAlive', 'usageStatsOk', 'overlayOk', 'batteryIgnored', 'exactAlarmOk'].filter(function (k) { return !!h[k]; }).length;
    return '' +
      '<section class="cg-hub-page">' +
        '<h1 class="cg-hub-title">中枢</h1>' +
        '<div class="cg-group-card">' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenDayModeModal()">' + SVG.sliders + '<div class="cg-setting-main"><div class="cg-setting-name">工作日 / 周末真相源</div><div class="cg-setting-desc">全应用唯一状态机，消除规则错位</div></div><span class="cg-setting-val">' + esc(s.dayMode.modeLabel) + ' ›</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenRedeemModal()">' + SVG.shield + '<div class="cg-setting-main"><div class="cg-setting-name">三档锁机与忙闲兑换</div><div class="cg-setting-desc">娱乐 ' + s.entTodayMin + '/' + s.entCapMin + 'm · 忙' + s.policy.redemption.busyCostMultiplier + ':1 / 闲' + s.policy.redemption.idleCostMultiplier + ':1</div></div><span class="cg-setting-val ok">v' + s.policy.version + ' ›</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgRollbackPolicy()">' + SVG.refresh + '<div class="cg-setting-main"><div class="cg-setting-name">热配置一键回滚</div><div class="cg-setting-desc">' + esc(s.policy.changeReason || '保存最近 20 个版本') + '</div></div><span class="cg-setting-val">回滚 ›</span></button>' +
        '</div>' +
        '<div class="cg-group-card">' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenInputQueueModal()">' + SVG.inbox + '<div class="cg-setting-main"><div class="cg-setting-name">统一输入队列</div><div class="cg-setting-desc">碎片/分享转结构化任务卡 · Gmail 默认关</div></div><span class="cg-setting-val">' + ((s.inputQueue || []).filter(function (x) { return x.status === 'pending'; }).length) + ' 待拆 ›</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenAiDispatcher()">' + SVG.spark + '<div class="cg-setting-main"><div class="cg-setting-name">AI 参谋与对话调度</div><div class="cg-setting-desc">直接复用现有 API 配置，返回可执行提案卡</div></div><span class="cg-setting-val ' + (s.apiConfigured ? 'ok' : 'warn') + '">' + (s.apiConfigured ? '已接入 ›' : '待配置 ›') + '</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgFixHealth(\'obsidian\')">' + SVG.book + '<div class="cg-setting-main"><div class="cg-setting-name">Obsidian 本地蒸馏与索引</div><div class="cg-setting-desc">已索引 ' + (s.obsidianIndexedCount || 0) + ' 篇笔记 · 自动归档</div></div><span class="cg-setting-val ' + (s.obsidianBound ? 'ok' : 'warn') + '">' + (s.obsidianBound ? '已授权 ›' : '去授权 ›') + '</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenBrainOsLegacy()">' + SVG.cpu + '<div class="cg-setting-main"><div class="cg-setting-name">@BrainOS 超级触发器</div><div class="cg-setting-desc">直调晨间点火 / 拍图回执 / 沙盘 / 晚间放风</div></div><span class="cg-setting-val">打开 ›</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenPlanningHub(\'all\')">' + ((window.CompanionDS && window.CompanionDS.icons.grid) || SVG.sliders) + '<div class="cg-setting-main"><div class="cg-setting-name">四大部门工作台</div><div class="cg-setting-desc">信息收集 / 谋划思考 / 统筹规划 / 行为管理</div></div><span class="cg-setting-val">进入 ›</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenMorningRitual()">' + ((window.CompanionDS && window.CompanionDS.icons.sun) || SVG.spark) + '<div class="cg-setting-main"><div class="cg-setting-name">晨间定锚</div><div class="cg-setting-desc">深呼吸 + 手写首步验收</div></div><span class="cg-setting-val">打开 ›</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenQuizStudio()">' + ((window.CompanionDS && window.CompanionDS.icons.pen) || SVG.book) + '<div class="cg-setting-main"><div class="cg-setting-name">题库工坊与六维图谱</div><div class="cg-setting-desc">管理离线题库与错因沉淀</div></div><span class="cg-setting-val">进入 ›</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenThinkingGraph()">' + ((window.CompanionDS && window.CompanionDS.icons.layers) || SVG.target) + '<div class="cg-setting-main"><div class="cg-setting-name">六维思维图谱</div><div class="cg-setting-desc">查看 M1–M6 推演路径与迁移规律</div></div><span class="cg-setting-val">查看 ›</span></button>' +
        '</div>' +
        '<div class="cg-group-card">' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenHealthModal()">' + SVG.check + '<div class="cg-setting-main"><div class="cg-setting-name">后台保活与 6 项权限自检</div><div class="cg-setting-desc">无障碍 / UsageStats / 悬浮窗 / 电池 / 闹钟 / Shizuku</div></div><span class="cg-setting-val ' + (okCount === 5 ? 'ok' : 'bad') + '">' + okCount + '/5 绿灯 ›</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgOpenToolHub()">' + SVG.sliders + '<div class="cg-setting-main"><div class="cg-setting-name">工具箱与高级配置</div><div class="cg-setting-desc">完整系统配置、API 与低频工具收纳</div></div><span class="cg-setting-val">打开 ›</span></button>' +
          '<button type="button" class="cg-setting-row" onclick="window.__cgExportBrief()">' + SVG.file + '<div class="cg-setting-main"><div class="cg-setting-name">导出自诊断简报</div><div class="cg-setting-desc">真实异常 ' + (s.incidentsCount || 0) + ' 条 → optimization_brief.md</div></div><span class="cg-setting-val">导出 ›</span></button>' +
        '</div>' +
      '</section>';
  }

  var _lastTab = '';
  function render() {
    var root = document.getElementById('cg-root');
    var main = document.getElementById('cg-main');
    if (!root || !main) return;
    var tabChanged = _lastTab && _lastTab !== state.tab;
    _lastTab = state.tab;
    root.setAttribute('data-tab', state.tab);
    var s = safeSnap();
    if (state.tab === 'today') main.innerHTML = renderToday(s);
    else if (state.tab === 'calendar') main.innerHTML = renderCalendar(s);
    else if (state.tab === 'insights') main.innerHTML = renderInsights(s);
    else main.innerHTML = renderHub(s);

    var dockEl = document.getElementById('cg-dock-pill');
    var tabs = document.querySelectorAll('.cg-dock-tab');
    var activeTabEl = null;
    for (var i = 0; i < tabs.length; i++) {
      var isAct = tabs[i].getAttribute('data-cg-tab') === state.tab;
      tabs[i].classList.toggle('active', isAct);
      if (isAct) activeTabEl = tabs[i];
    }
    if (window.CompanionDS) {
      if (dockEl && activeTabEl) {
        requestAnimationFrame(function () { window.CompanionDS.syncDockGlider(dockEl, activeTabEl); });
      }
      if (tabChanged) {
        window.CompanionDS.clearToast();
        window.CompanionDS.triggerBlurSwap(main);
      }
    }
    if (br() && br().syncStatusBarToneV2613) {
      if (state.tab === 'today') br().syncStatusBarToneV2613('#7E4D32', false);
      else if (state.tab === 'calendar') br().syncStatusBarToneV2613('#5B9BD5', false);
      else br().syncStatusBarToneV2613('#F5F6F8', true);
    }
    if (state.tab === 'calendar') {
      requestAnimationFrame(startWaterRipple);
    } else {
      stopWaterRipple();
    }
  }

  // ==================== MODAL HELPERS ====================
  function openModal(html) {
    var bd = document.getElementById('cg-modal-backdrop');
    var body = document.getElementById('cg-modal-body');
    if (!bd || !body) return;
    body.innerHTML = html;
    bd.classList.remove('hidden');
  }
  function closeModal() {
    var bd = document.getElementById('cg-modal-backdrop');
    if (bd) bd.classList.add('hidden');
  }

  window.__cgTapHeroStub = function () {
    var s = safeSnap();
    var hasItems = (s.blocks || []).length + (s.echoes || []).length;
    if (hasItems === 0) {
      window.__cgOpenNewBlockModal();
      return;
    }
    var list = (s.blocks || []).map(function (b) { return { kind: 'block', id: b.id }; })
      .concat((s.echoes || []).slice(0, 2).map(function (e) { return { kind: 'echo', id: e.id }; }));
    var cur = list[state.stubIndex % list.length];
    if (cur.kind === 'block') window.__cgOpenBlockSheet(cur.id);
    else {
      if (br() && br().digestEchoItemV2612) br().digestEchoItemV2612(cur.id);
      toast('已标记回响为消化完成');
      loadSnapshot();
    }
    state.stubIndex++;
  };

  window.__cgPickDay = function (dk) {
    state.selectedDayKey = dk;
    loadSnapshot();
  };

  window.__cgShiftMonth = function (delta) {
    state.monthKey = shiftMonth(state.monthKey || todayIso().slice(0, 7), delta);
    loadSnapshot();
  };

  // ==================== V26.13.0 Dynamic Color Jagged-Edge Composer ====================
  var _comp = { mode: 'block', cat: '省考刷题', dur: 25 };
  var COMP_CATS = [
    { label: '省考刷题', icon: 'pen', dur: 25 },
    { label: '资料分析', icon: 'target', dur: 20 },
    { label: '简历投递', icon: 'briefcase', dur: 15 },
    { label: '深度阅读', icon: 'book', dur: 30 },
    { label: '复盘蒸馏', icon: 'spark', dur: 10 },
  ];

  function renderComposer() {
    var ov = document.getElementById('cg-composer-overlay');
    if (!ov) return;
    var ic = (window.CompanionDS && window.CompanionDS.icons) || SVG;
    var modeCls = _comp.mode === 'verify' ? 'mode-verify' : (_comp.mode === 'inbox' ? 'mode-inbox' : 'mode-block');
    var curCat = COMP_CATS.filter(function (c) { return c.label === _comp.cat; })[0] || COMP_CATS[0];
    var bigText = _comp.mode === 'block' ? (_comp.dur + ' 分钟') : (_comp.mode === 'verify' ? '阶梯验收' : '碎片入队');
    var s = safeSnap();
    var nowMin = (s.dayMode && s.dayMode.minuteOfDay) || 540;
    var hh = Math.min(22, Math.floor(nowMin / 60));

    var catHtml = COMP_CATS.map(function (c) {
      var act = c.label === _comp.cat ? ('active ' + modeCls) : '';
      return '<button type="button" class="cds-cat-item ' + act + '" onclick="window.__cgCompPickCat(\'' + c.label + '\', ' + c.dur + ')">' +
        '<span class="cds-cat-sq">' + (ic[c.icon] || SVG.spark) + '</span><span>' + c.label + '</span></button>';
    }).join('');

    var bodyFields = '';
    if (_comp.mode === 'block') {
      bodyFields =
        '<div class="cds-cat-grid">' + catHtml + '</div>' +
        '<input id="cg-nb-title" class="cds-pill-input" placeholder="具体物理动作（如：' + esc(_comp.cat) + ' P14 前5题）" />' +
        '<div style="display:flex;gap:8px;">' +
          '<input id="cg-nb-hour" class="cds-pill-input" type="number" min="5" max="23" value="' + hh + '" placeholder="开始小时" />' +
          '<input id="cg-nb-min" class="cds-pill-input" type="number" min="10" max="60" value="' + _comp.dur + '" oninput="window.__cgCompUpdateDur(this.value)" placeholder="预计分钟" />' +
        '</div>' +
        '<input id="cg-nb-accept" class="cds-pill-input" placeholder="硬验收标准（如：完成5题并红笔订正）" />' +
        '<input id="cg-nb-risk" class="cds-pill-input" placeholder="最大打断风险（如：刷手机消息/犯困）" />' +
        '<div id="cg-nb-verdict" style="margin-bottom:10px;font-size:13px;color:#B45309;"></div>' +
        '<button type="button" class="cg-btn blue" style="width:100%;min-height:48px;" onclick="window.__cgSubmitNewBlock(false)">先过排期质询并保存</button>';
    } else if (_comp.mode === 'verify') {
      bodyFields =
        '<div class="cds-card" style="margin-bottom:14px;">' +
          '<div style="font-weight:800;font-size:16px;margin-bottom:6px;">阶梯式防破防硬验收</div>' +
          '<div style="font-size:13px;color:#4E5563;line-height:1.55;">支持拍图免回执或 1 句文本验收。第 1 次未过给出缺项与模板；连续未过 2 次自动解锁勾选 + 口述快通。</div>' +
        '</div>' +
        '<button type="button" class="cg-btn green" style="width:100%;min-height:48px;" onclick="window.__cgCloseComposer();window.__cgOpenVerification()">进入拍图 / 文本硬验收台</button>';
    } else {
      bodyFields =
        '<textarea id="cg-comp-iq-in" class="cds-pill-input" rows="4" style="resize:none;" placeholder="甩进一段想法、聊天记录或待办碎片，稍后由 AI 参谋一键拆成带验收标准的时段卡"></textarea>' +
        '<button type="button" class="cg-btn blue" style="width:100%;min-height:48px;" onclick="window.__cgCompSubmitInbox()">入统一输入队列</button>';
    }

    ov.innerHTML =
      '<div class="cds-composer-hero ' + modeCls + '">' +
        '<div class="cds-composer-hero-top">' +
          '<button type="button" class="cds-composer-close" aria-label="关闭" onclick="window.__cgCloseComposer()">' + (ic.close || '×') + '</button>' +
          '<div id="cg-comp-seg" class="cds-seg-track glass-dark" style="flex:1;">' +
            '<button type="button" class="cds-seg-btn ' + (_comp.mode === 'block' ? 'active' : '') + '" onclick="window.__cgCompSetMode(\'block\')">排期块</button>' +
            '<button type="button" class="cds-seg-btn ' + (_comp.mode === 'verify' ? 'active' : '') + '" onclick="window.__cgCompSetMode(\'verify\')">硬验收</button>' +
            '<button type="button" class="cds-seg-btn ' + (_comp.mode === 'inbox' ? 'active' : '') + '" onclick="window.__cgCompSetMode(\'inbox\')">碎片入队</button>' +
          '</div>' +
        '</div>' +
        '<div class="cds-composer-center">' +
          '<div class="cds-composer-badge">' + (ic[curCat.icon] || SVG.spark) + '</div>' +
          '<div class="cds-composer-label">' + esc(_comp.cat) + '</div>' +
          '<div id="cg-comp-metric" class="cds-composer-metric">' + esc(bigText) + '</div>' +
        '</div>' +
        '<div class="cds-jagged-edge"></div>' +
      '</div>' +
      '<div class="cds-composer-body">' + bodyFields + '</div>';

    var seg = document.getElementById('cg-comp-seg');
    var actBtn = seg ? seg.querySelector('.cds-seg-btn.active') : null;
    if (window.CompanionDS && seg && actBtn) {
      requestAnimationFrame(function () { window.CompanionDS.syncSegmented(seg, actBtn); });
    }
  }

  window.__cgOpenNewBlockModal = function (initialMode) {
    _comp.mode = initialMode || 'block';
    _comp.dur = (safeSnap().policy && safeSnap().policy.defaultBlockMin) || 25;
    var ov = document.getElementById('cg-composer-overlay');
    if (!ov) return;
    ov.classList.remove('hidden');
    renderComposer();
    requestAnimationFrame(function () { ov.classList.add('open'); });
    if (br() && br().syncStatusBarToneV2613) br().syncStatusBarToneV2613('#7E4D32', false);
  };
  window.__cgCloseComposer = function () {
    var ov = document.getElementById('cg-composer-overlay');
    if (ov) {
      ov.classList.remove('open');
      setTimeout(function () { ov.classList.add('hidden'); }, 220);
    }
    if (br() && br().syncStatusBarToneV2613) {
      if (state.tab === 'today') br().syncStatusBarToneV2613('#7E4D32', false);
      else if (state.tab === 'calendar') br().syncStatusBarToneV2613('#5B9BD5', false);
      else br().syncStatusBarToneV2613('#F5F6F8', true);
    }
  };
  window.__cgCompSetMode = function (mode) {
    _comp.mode = mode;
    renderComposer();
    if (br() && br().syncStatusBarToneV2613) {
      var bg = mode === 'verify' ? '#1E5A35' : (mode === 'inbox' ? '#25478A' : '#7E4D32');
      br().syncStatusBarToneV2613(bg, false);
    }
  };
  window.__cgCompPickCat = function (label, dur) {
    _comp.cat = label;
    _comp.dur = dur;
    renderComposer();
  };
  window.__cgCompUpdateDur = function (val) {
    var n = parseInt(val, 10);
    if (n > 0) {
      _comp.dur = n;
      var mEl = document.getElementById('cg-comp-metric');
      if (mEl) mEl.textContent = n + ' 分钟';
    }
  };
  window.__cgCompSubmitInbox = function () {
    var txt = ((document.getElementById('cg-comp-iq-in') || {}).value || '').trim();
    if (!txt) { toast('请先输入要入队的碎片内容', 'warn'); return; }
    if (br() && br().enqueueInputItemV2612) br().enqueueInputItemV2612('manual', txt);
    window.__cgCloseComposer();
    toast('已进入统一输入队列', 'ok');
    loadSnapshot();
  };

  window.__cgSubmitNewBlock = function (force) {
    var title = (document.getElementById('cg-nb-title') || {}).value || '';
    var hh = parseInt((document.getElementById('cg-nb-hour') || {}).value || '9', 10);
    var dur = parseInt((document.getElementById('cg-nb-min') || {}).value || '25', 10);
    var accept = (document.getElementById('cg-nb-accept') || {}).value || '';
    var risk = (document.getElementById('cg-nb-risk') || {}).value || '';
    var b = br();
    if (!b || !b.createScheduleBlockV2612) return;
    var res = JSON.parse(b.createScheduleBlockV2612(JSON.stringify({
      dayKey: state.selectedDayKey || todayIso(),
      startMin: hh * 60,
      expectedMin: dur,
      title: title,
      acceptanceCriteria: accept,
      assumedRisk: risk,
      forceConfirm: !!force,
    })));
    if (res.saved) {
      window.__cgCloseComposer();
      closeModal();
      toast('排期已落库并记入预测快照', 'ok');
      loadSnapshot();
    } else {
      var vBox = document.getElementById('cg-nb-verdict');
      if (vBox) {
        vBox.innerHTML = '<div class="cds-gentle-hint"><strong>先补这 1 项：</strong>' + esc((res.verdict && res.verdict.sharpQuestion) || '请补齐验收与风险') +
          '<div style="margin-top:8px;"><button type="button" class="cg-btn soft" style="width:100%;" onclick="window.__cgSubmitNewBlock(true)">我已确认，直接保存</button></div></div>';
      }
    }
  };

  window.__cgOpenBlockSheet = function (id) {
    var s = safeSnap();
    var blk = (s.blocks || []).filter(function (x) { return x.id === id; })[0];
    if (!blk) return;
    openModal(
      '<h2 style="margin:0 0 6px;font-size:19px;">' + esc(blk.title) + '</h2>' +
      '<div style="font-size:12.5px;color:#848A95;margin-bottom:10px;">' + esc(blk.timeRange) + ' · 预测 ' + blk.expectedMin + 'm · 验收：' + esc(blk.acceptanceCriteria || '未填') + '</div>' +
      '<input id="cg-blk-actual" class="cg-input" type="number" value="' + (blk.actualMin || blk.expectedMin) + '" placeholder="实际耗时（分钟）" />' +
      '<input id="cg-blk-note" class="cg-input" placeholder="实际结果 / 未完成偏离原因" />' +
      '<div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-bottom:8px;">' +
        '<button type="button" class="cg-btn blue" onclick="window.__cgLaunchBlock(\'' + esc(blk.id) + '\')">主动拉起开跑</button>' +
        '<button type="button" class="cg-btn green" onclick="window.__cgFinishBlock(\'' + esc(blk.id) + '\', \'verified\')">验收完成(+3m)</button>' +
      '</div>' +
      '<button type="button" class="cg-btn soft" style="width:100%;" onclick="window.__cgFinishBlock(\'' + esc(blk.id) + '\', \'missed\')">记为未完（写入回响并待重排）</button>'
    );
  };

  window.__cgLaunchBlock = function (id) {
    if (br() && br().launchStudyAppForBlockV2612) br().launchStudyAppForBlockV2612(id);
    closeModal();
  };
  window.__cgFinishBlock = function (id, status) {
    var actual = parseInt((document.getElementById('cg-blk-actual') || {}).value || '20', 10);
    var note = (document.getElementById('cg-blk-note') || {}).value || '';
    if (br() && br().setScheduleBlockStatusV2612) {
      br().setScheduleBlockStatusV2612(id, status, actual, status === 'verified' ? note : '', status === 'verified' ? '' : note);
    }
    closeModal();
    toast(status === 'verified' ? '已验收并自动蒸馏至 Obsidian' : '已记为未完并写入回响队列');
    loadSnapshot();
  };

  window.__cgReplanToday = function () {
    if (br() && br().replanTodayBlocksV2612) br().replanTodayBlocksV2612();
    toast('已按当前时刻动态重排剩余时段');
    loadSnapshot();
  };

  window.__cgOpenRedeemModal = function () {
    var s = safeSnap();
    var q = s.redeemQuote5 || {};
    var apps = (s.blacklistApps || []).map(function (a) {
      return '<button type="button" class="cg-btn soft" style="width:100%;margin-bottom:8px;text-align:left;" onclick="window.__cgDoRedeem(\'' + esc(a.pkg) + '\', \'' + esc(a.label) + '\', 5)">兑换 5m 并立即打开 ' + esc(a.label) + '（扣 ' + (q.costMin || 10) + 'm）</button>';
    }).join('');
    openModal(
      '<h2 style="margin:0 0 8px;font-size:19px;">忙闲动态兑换</h2>' +
      '<div class="cg-card" style="padding:12px;">' +
        '<div style="font-weight:800;">' + esc(q.rateLabel || '忙时 2:1 / 闲时 1:1') + '</div>' +
        '<div style="font-size:12.5px;color:#4E535D;margin-top:4px;">当前时间银行 <strong>' + (s.bankMin || 0) + 'm</strong> · 今日娱乐 ' + s.entTodayMin + '/' + s.entCapMin + 'm' + (s.globalCooldownRemMin > 0 ? (' · 全局停滞剩 ' + s.globalCooldownRemMin + 'm') : '') + '</div>' +
        (!q.allowed ? '<div style="font-size:12px;color:#E03E2D;margin-top:5px;">' + esc(q.rejectReason) + '</div>' : '') +
      '</div>' +
      (apps || '<div style="color:#848A95;font-size:13px;">黑名单暂无配置应用</div>')
    );
  };

  window.__cgDoRedeem = function (pkg, label, min) {
    if (br() && br().redeemRewardAppV2612) br().redeemRewardAppV2612(pkg, label, min);
    closeModal();
  };

  window.__cgOpenDayModeModal = function () {
    openModal(
      '<h2 style="margin:0 0 10px;font-size:19px;">工作日 / 周末唯一真相源</h2>' +
      '<div style="font-size:13px;color:#848A95;margin-bottom:12px;">切换后锁机上限、宵禁豁免、忙闲兑换倍率同步生效。</div>' +
      '<button type="button" class="cg-btn soft" style="width:100%;margin-bottom:8px;" onclick="window.__cgSetDayMode(\'auto_calendar\')">按日历自动判断</button>' +
      '<button type="button" class="cg-btn blue" style="width:100%;margin-bottom:8px;" onclick="window.__cgSetDayMode(\'force_workday\')">强制工作日（严格忙时倍率）</button>' +
      '<button type="button" class="cg-btn green" style="width:100%;" onclick="window.__cgSetDayMode(\'force_weekend\')">强制周末（闲时放松倍率）</button>'
    );
  };
  window.__cgSetDayMode = function (code) {
    if (br() && br().setDayModeOverrideV2612) br().setDayModeOverrideV2612(code);
    closeModal();
    loadSnapshot();
  };

  window.__cgOpenInputQueueModal = function () {
    var s = safeSnap();
    var items = (s.inputQueue || []).slice(0, 8).map(function (iq) {
      return '<div class="cg-card" style="padding:11px 13px;"><div style="font-size:13.5px;font-weight:700;">' + esc(iq.rawContent.slice(0, 80)) + '</div>' +
        '<div style="display:flex;justify-content:space-between;align-items:center;margin-top:6px;"><span class="cg-chip">' + esc(iq.sourceType) + ' · ' + esc(iq.status) + '</span>' +
        (iq.status === 'pending' ? '<button type="button" class="cg-btn blue" style="min-height:32px;padding:4px 10px;font-size:12px;" onclick="window.__cgTriageIq(\'' + esc(iq.id) + '\')">AI 拆任务卡</button>' : '') + '</div></div>';
    }).join('');
    openModal(
      '<h2 style="margin:0 0 8px;font-size:19px;">统一输入队列</h2>' +
      '<textarea id="cg-iq-in" class="cg-textarea" rows="3" placeholder="粘贴通知碎片/想法/聊天记录，一键拆成带验收标准的时段卡（Gmail 转发默认关闭）"></textarea>' +
      '<button type="button" class="cg-btn blue" style="width:100%;margin-bottom:12px;" onclick="window.__cgAddIq()">入队</button>' +
      (items || '<div style="color:#848A95;font-size:13px;">队列为空</div>')
    );
  };
  window.__cgAddIq = function () {
    var txt = (document.getElementById('cg-iq-in') || {}).value || '';
    if (br() && br().enqueueInputItemV2612) br().enqueueInputItemV2612('manual', txt);
    loadSnapshot();
    window.__cgOpenInputQueueModal();
  };
  window.__cgTriageIq = function (id) {
    if (br() && br().triageInputItemV2612) br().triageInputItemV2612(id);
    toast('正在调用 AI 结构化拆卡…');
  };

  window.__cgOpenSceneTemplateModal = function () {
    var s = safeSnap();
    var tpl = s.sceneTemplate || {};
    var checks = (tpl.checklist || []).map(function (c) { return '<li style="margin-bottom:6px;">' + esc(c) + '</li>'; }).join('');
    openModal(
      '<h2 style="margin:0 0 8px;font-size:19px;">' + esc(tpl.title) + '</h2>' +
      '<ul style="padding-left:18px;font-size:13.5px;color:#4E535D;margin-bottom:12px;">' + checks + '</ul>' +
      '<input id="cg-ref-delta" class="cg-input" placeholder="1 句偏离复盘：今天预测与实际差在哪？" />' +
      '<input id="cg-ref-tmr" class="cg-input" placeholder="明早第 1 个 10m 物理动作（自动灌入明日首屏）" />' +
      '<button type="button" class="cg-btn green" style="width:100%;" onclick="window.__cgSaveReflection()">提交并蒸馏进 Obsidian</button>'
    );
  };
  window.__cgSaveReflection = function () {
    var d = (document.getElementById('cg-ref-delta') || {}).value || '';
    var t = (document.getElementById('cg-ref-tmr') || {}).value || '';
    if (br() && br().distillTodayToObsidianV2612) {
      var res = JSON.parse(br().distillTodayToObsidianV2612(d, t));
      toast(res.msg || '已蒸馏归档');
    }
    closeModal();
    loadSnapshot();
  };

  window.__cgOpenHealthModal = function () {
    var h = safeSnap().health || {};
    function row(k, label, ok) {
      return '<button type="button" class="cg-setting-row" style="background:#FFF;border-radius:14px;margin-bottom:7px;padding:10px 14px;" onclick="window.__cgFixHealth(\'' + k + '\')">' +
        '<div class="cg-setting-main"><div class="cg-setting-name" style="font-size:14px;">' + label + '</div></div>' +
        '<span class="cg-setting-val ' + (ok ? 'ok' : 'bad') + '">' + (ok ? '绿灯' : '去修复 ›') + '</span></button>';
    }
    openModal(
      '<h2 style="margin:0 0 10px;font-size:19px;">后台保活与权限红绿灯</h2>' +
      row('a11y', '无障碍守卫（点击自愈/重绑）', !!h.a11yAlive) +
      row('usage', 'UsageStats 真实时长权限', !!h.usageStatsOk) +
      row('overlay', '悬浮窗强拦截权限', !!h.overlayOk) +
      row('battery', '忽略电池优化白名单', !!h.batteryIgnored) +
      row('alarm', '精确闹钟准点拉回权限', !!h.exactAlarmOk) +
      row('shizuku', 'Shizuku 冻结通道 (' + (h.shizukuCode || '') + ')', !!h.shizukuOk)
    );
  };
  window.__cgFixHealth = function (k) {
    if (br() && br().openHealthFixV2612) br().openHealthFixV2612(k);
  };

  window.__cgRunTuningNow = function () {
    if (br() && br().runDailyEvolutionTuningV2612) {
      var res = JSON.parse(br().runDailyEvolutionTuningV2612());
      toast(res.summary || '已完成偏差分析');
      loadSnapshot();
    }
  };
  window.__cgRollbackPolicy = function () {
    if (br() && br().rollbackHotPolicyV2612) br().rollbackHotPolicyV2612();
    loadSnapshot();
  };
  window.__cgExportBrief = function () {
    if (br() && br().exportOptimizationBriefV2612) br().exportOptimizationBriefV2612();
  };
  // ==================== REAL V26.13.0 DIRECT SUBPAGE & TRIGGER LAUNCHERS ====================
  window.__cgOpenSanctuary = function () {
    if (br() && br().openSanctuaryNow) br().openSanctuaryNow();
    else toast('请在真机环境中打开认知圣殿', 'warn');
  };
  window.__cgLaunchLiveCoach = function () {
    if (br() && br().launchGeminiLiveCoachV2613) br().launchGeminiLiveCoachV2613();
    else toast('已准备降维六维读屏教练', 'info');
  };
  window.__cgOpenPlanningHub = function (dept) {
    if (br() && br().openPlanningHubV2613) br().openPlanningHubV2613(dept || 'all');
    else toast('请在真机环境中打开四大部门', 'warn');
  };
  window.__cgOpenVerification = function () {
    if (br() && br().openVerificationV2613) br().openVerificationV2613();
    else toast('请在真机环境中打开阶梯硬验收', 'warn');
  };
  window.__cgOpenMorningRitual = function () {
    if (br() && br().openMorningRitualV2613) br().openMorningRitualV2613();
    else toast('请在真机环境中打开晨间定锚', 'warn');
  };
  window.__cgOpenAiCoachStudio = function () {
    if (br() && br().openAiCoachV2613) br().openAiCoachV2613();
    else toast('请在真机环境中打开 AI 参谋长', 'warn');
  };
  window.__cgOpenQuizStudio = function () {
    if (br() && br().openQuizStudioV2613) br().openQuizStudioV2613();
    else toast('请在真机环境中打开题库工坊', 'warn');
  };
  window.__cgOpenThinkingGraph = function () {
    if (br() && br().openThinkingGraphV2613) br().openThinkingGraphV2613('M1');
    else toast('请在真机环境中打开六维思维图谱', 'warn');
  };
  window.__cgOpenToolHub = function () {
    if (br() && br().openToolHubV2613) br().openToolHubV2613();
    else toast('请在真机环境中打开工具箱', 'warn');
  };
  window.__cgFireTrigger = function (code) {
    closeModal();
    if (br() && br().fireBrainOsTrigger) br().fireBrainOsTrigger(code);
    else toast('已触发 ' + code, 'info');
  };
  window.__cgOpenBrainOsLegacy = function () {
    var list = [];
    if (br() && br().listBrainOsTriggersV2613) {
      try { list = JSON.parse(br().listBrainOsTriggersV2613()); } catch (e) { list = []; }
    }
    if (!list.length) {
      list = [
        { code: 'morning_open', label: '晨间/换挡点火', desc: '拉取双端实测并直接下发前 2 块切片' },
        { code: 'remote_verify_photo', label: '拍图免回执硬验收', desc: '挂近 20m 书桌图，审完秒过 +4m' },
        { code: 'thinking_wargame', label: '深度谋划与沙盘推演', desc: '查旧账底数与卡脖子变量写入待审区' },
        { code: 'mistake_drill', label: '错题/薄弱点炼题灌库', desc: '推 3 道变式题到手机题库' },
        { code: 'four_dept_inbox', label: '四部门清淤入 Obsidian', desc: '碎碎念与 72h 急办压成物理首步' },
        { code: 'evening_verdict', label: '晚间对账与放风裁决', desc: '达标直批 45m 双端放风' },
      ];
    }
    var tones = ['blue', 'green', 'purple', 'amber', 'coral', 'slate'];
    var rows = list.slice(0, 10).map(function (t, i) {
      return '<button type="button" class="cg-setting-row" onclick="window.__cgFireTrigger(\'' + esc(t.code) + '\')">' +
        '<span class="cds-icon-tile ' + tones[i % tones.length] + '">' + SVG.cpu + '</span>' +
        '<div class="cg-setting-main"><div class="cg-setting-name">' + esc(t.label) + '</div><div class="cg-setting-desc">' + esc(t.desc) + '</div></div>' +
        '<span class="cg-setting-val">出发 ›</span></button>';
    }).join('');
    openModal(
      '<h2 style="margin:0 0 4px;font-size:19px;">@BrainOS 超级触发器</h2>' +
      '<div style="font-size:12.5px;color:#838B9A;margin-bottom:10px;">点任意条目直接装载上下文并联动 Gemini / PC MCP。</div>' +
      '<div class="cg-group-card" style="margin:0;">' + rows + '</div>'
    );
  };

  // ==================== SMART AI DISPATCHER MODAL ====================
  window.__cgOpenAiDispatcher = function () {
    var s = safeSnap();
    var msgsHtml = state.chatMessages.map(function (m) {
      var props = (m.proposals || []).map(function (p) {
        return '<button type="button" class="cg-btn blue" style="min-height:36px;padding:6px 11px;font-size:12.5px;margin:4px 4px 0 0;" onclick="window.__cgExecProp(\'' + esc(p.actionType) + '\', \'' + esc(JSON.stringify(p.payload || {})) + '\')">' + esc(p.label) + '</button>';
      }).join('');
      return '<div class="cg-card" style="padding:11px 13px;background:' + (m.role === 'user' ? '#EEF4FF' : '#FFFFFF') + ';">' +
        '<div style="font-size:13.5px;white-space:pre-wrap;">' + esc(m.text) + '</div>' +
        (props ? '<div style="margin-top:8px;">' + props + '</div>' : '') + '</div>';
    }).join('');
    openModal(
      '<h2 style="margin:0 0 4px;font-size:19px;">智能总调度参谋</h2>' +
      '<div style="font-size:12px;color:#848A95;margin-bottom:10px;">' + (s.apiConfigured ? '已复用你现有的 API 配置，自动带入时段/回响/笔记全上下文' : '暂未检测到 API Key，可先走本地上下文动作建议') + '</div>' +
      '<div id="cg-ai-list" style="max-height:44vh;overflow-y:auto;margin-bottom:10px;">' + (msgsHtml || '<div class="cg-card" style="color:#848A95;font-size:13px;">直接问：我下午老走神怎么重排？或：帮我把这段事拆成原子块。</div>') + '</div>' +
      '<div style="display:flex;gap:8px;"><input id="cg-ai-in" class="cg-input" style="margin:0;flex:1;" placeholder="说现状、卡点或让它重排..." />' +
      '<button type="button" class="cg-btn blue" onclick="window.__cgSendAi()">发送</button></div>'
    );
  };
  window.__cgSendAi = function () {
    var inp = document.getElementById('cg-ai-in');
    var txt = inp ? inp.value.trim() : '';
    if (!txt) return;
    state.chatMessages.push({ role: 'user', text: txt, proposals: [] });
    if (br() && br().askSmartDispatcherV2612) br().askSmartDispatcherV2612(txt);
    window.__cgOpenAiDispatcher();
  };
  window.onCompanionAiReply = function (res) {
    state.chatMessages.push({ role: 'assistant', text: (res && res.reply) || '', proposals: (res && res.proposals) || [] });
    window.__cgOpenAiDispatcher();
  };
  window.__cgExecProp = function (type, payloadStr) {
    if (br() && br().executeAiProposalV2612) br().executeAiProposalV2612(type, payloadStr);
    loadSnapshot();
  };

  // ==================== SEARCH & QUICK ACTIONS OVERLAY ====================
  function renderSearchContent(q) {
    var host = document.getElementById('cg-search-results');
    if (!host) return;
    var clean = (q || '').trim();
    if (!clean) {
      var ic = (window.CompanionDS && window.CompanionDS.icons) || SVG;
      host.innerHTML = '<div style="font-size:13px;color:#838B9A;font-weight:700;margin:4px 4px 10px;">快捷操作</div>' +
        '<div class="cg-group-card">' +
        quickRow('blue', ic.live || SVG.spark, '唤醒 Gemini Live 读屏教练', '自动装载降维六维提示词 + 当前主线', 'window.__cgCloseSearch();window.__cgLaunchLiveCoach()') +
        quickRow('purple', SVG.cpu, '@BrainOS 超级触发器', '1–10 号 PC MCP / 拍图回执 / 晨晚点火', 'window.__cgCloseSearch();window.__cgOpenBrainOsLegacy()') +
        quickRow('green', ic.grid || SVG.sliders, '打开四大部门工作台', '信息收集 / 谋划思考 / 统筹规划 / 行为管理', 'window.__cgCloseSearch();window.__cgOpenPlanningHub(\'all\')') +
        quickRow('amber', ic.camera || SVG.check, '发起本时段阶梯硬验收', '拍图或文本，连未过 2 次自动降级', 'window.__cgCloseSearch();window.__cgOpenVerification()') +
        quickRow('coral', SVG.plus, '新建质询排期 / 碎片入队', '变色锯齿票据页 · 先问验收再落库', 'window.__cgCloseSearch();window.__cgOpenNewBlockModal(\'block\')') +
        quickRow('blue', SVG.bolt, '进入链式认知挑刺', '单拍聚焦 · 乱序选项 · 写入回响队列', 'window.__cgCloseSearch();window.__cgOpenSanctuary()') +
        quickRow('slate', SVG.shield, '忙闲兑换临时放行', '忙 2:1 / 闲 1:1 + 全局停滞防叠兑', 'window.__cgCloseSearch();window.__cgOpenRedeemModal()') +
        quickRow('green', SVG.book, '早晚反思与 Obsidian 蒸馏', '写入回响队列并自动归档本地', 'window.__cgCloseSearch();window.__cgOpenSceneTemplateModal()') +
        quickRow('purple', SVG.ai, 'AI 参谋长对话', '打开独立对话工作台（带交互卡片）', 'window.__cgCloseSearch();window.__cgOpenAiCoachStudio()') +
        quickRow('slate', SVG.sliders, '中枢与权限红绿灯', '保活自检 / 热配置回滚 / 自诊断简报', 'window.__cgCloseSearch();window.__cgJumpTab(\'hub\')') +
        '</div>';
      return;
    }
    var b = br();
    var res = (b && b.searchGlobalKnowledgeV2612) ? JSON.parse(b.searchGlobalKnowledgeV2612(clean)) : { notes: [], blocks: [], echoes: [] };
    var html = '';
    if ((res.notes || []).length) {
      html += '<div class="cg-section-title">Obsidian 关联笔记</div>' + res.notes.map(function (n) {
        return '<div class="cg-card" style="padding:12px;"><strong>' + esc(n.title) + '</strong><div style="font-size:12px;color:#848A95;">' + esc(n.summarySnippet) + '</div></div>';
      }).join('');
    }
    if ((res.blocks || []).length) {
      html += '<div class="cg-section-title">时段记录</div>' + res.blocks.map(function (blk) {
        return '<div class="cg-card" style="padding:12px;"><strong>' + esc(blk.title) + '</strong><div style="font-size:12px;color:#848A95;">' + esc(blk.dayKey) + ' · ' + esc(blk.timeRange) + '</div></div>';
      }).join('');
    }
    if ((res.echoes || []).length) {
      html += '<div class="cg-section-title">回响修正</div>' + res.echoes.map(function (e) {
        return '<div class="cg-card" style="padding:12px;"><strong>' + esc(e.correctionRule) + '</strong></div>';
      }).join('');
    }
    host.innerHTML = html || '<div class="cg-card" style="color:#848A95;text-align:center;">未检索到匹配的历史记录</div>';
  }

  function quickRow(tone, icon, title, desc, fn) {
    return '<button type="button" class="cg-setting-row" onclick="' + fn + '">' +
      '<span class="cds-icon-tile ' + tone + '">' + icon + '</span>' +
      '<div class="cg-setting-main"><div class="cg-setting-name">' + title + '</div><div class="cg-setting-desc">' + desc + '</div></div></button>';
  }

  window.__cgJumpTab = function (tab) {
    state.tab = tab || 'today';
    loadSnapshot();
  };

  window.__cgCloseSearch = function () {
    var ov = document.getElementById('cg-search-overlay');
    if (ov) {
      ov.classList.remove('cds-anim-open');
      ov.classList.add('hidden');
    }
    if (br() && br().syncStatusBarToneV2613) {
      if (state.tab === 'today') br().syncStatusBarToneV2613('#7E4D32', false);
      else if (state.tab === 'calendar') br().syncStatusBarToneV2613('#5B9BD5', false);
      else br().syncStatusBarToneV2613('#F5F6F8', true);
    }
  };

  window.onCompanionRefreshNeeded = loadSnapshot;

  function init() {
    var tabs = document.querySelectorAll('.cg-dock-tab');
    for (var i = 0; i < tabs.length; i++) {
      tabs[i].addEventListener('click', function () {
        state.tab = this.getAttribute('data-cg-tab') || 'today';
        loadSnapshot();
      });
    }
    var fab = document.getElementById('cg-search-fab');
    if (fab) fab.addEventListener('click', function () {
      var ov = document.getElementById('cg-search-overlay');
      if (ov) {
        ov.classList.remove('hidden');
        ov.classList.remove('cds-anim-open');
        void ov.offsetWidth;
        ov.classList.add('cds-anim-open');
      }
      if (br() && br().syncStatusBarToneV2613) br().syncStatusBarToneV2613('#F5F6F8', true);
      var inp = document.getElementById('cg-search-input');
      if (inp) { inp.value = ''; }
      renderSearchContent('');
    });
    var cancelBtn = document.getElementById('cg-search-cancel');
    if (cancelBtn) cancelBtn.addEventListener('click', window.__cgCloseSearch);
    var sInp = document.getElementById('cg-search-input');
    if (sInp) sInp.addEventListener('input', function () { renderSearchContent(this.value); });
    var closeM = document.getElementById('cg-modal-close');
    if (closeM) closeM.addEventListener('click', closeModal);
    var bd = document.getElementById('cg-modal-backdrop');
    if (bd) bd.addEventListener('click', function (e) { if (e.target === bd) closeModal(); });
    document.addEventListener('visibilitychange', function () {
      if (document.hidden) stopWaterRipple();
      else if (state.tab === 'calendar') startWaterRipple();
    });
    loadSnapshot();
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
