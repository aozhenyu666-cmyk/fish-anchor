(function () {
  var state = {
    focusAnchor12: '先翻开手头第 1 页做 10 分钟',
    sanctuaryMode: 'trial_soft',
    sanctuaryModeLabel: '柔和试做',
    mandatoryTakeover: false,
    takeoverReason: '',
    blockedPkg: '',
    liveConnected: false,
    liveLabel: '伴航离线 · 点此拉起',
    microBlockRemainingSec: 0,
    selectedMinutes: 10,
    todayCompletedSlices: 0,
    dailyTargetSlots: 20,
    breakBankMin: 0,
    card: {
      kind: 'wheel_ignite',
      badge: '转动时之轮',
      colorHex: '#254EDB',
      title: '拨动时之轮 · 先转 10 分钟',
      subtitle: '不列大计划、不写长文字，拨转圆环即刻开始。',
      primaryActionLabel: '转动开跑 10m',
      suggestedMinutes: 10,
      quizChoices: [],
      quizCorrectIndex: 0,
      quizExplain: '',
    },
    safeApps: [],
    quickBricks: [],
    openSlices: [],
    horizonEdit: { weekOneThing: '', todayPlanNote: '', breakpoint10s: '' },
    latches: { timeWallOk: true, freshPicOk: false, deepSeekReady: false },
    fourBuckets: { studyMin: 0, aiMin: 0, greyMin: 0, entMin: 0 },
    realTasks: [],
    journal: { energyScore: 3, summaryLine: '', tomorrowFirst10s: '' },
    pendingHarvest: { hasAny: false, hasCompiled: false, summary: '' },
    moduleKinds: [
      { code: 'wheel_ignite', label: '转动时之轮', group: 'ignite' },
      { code: 'cognitive_warmup', label: '六维 Skill 训练', group: 'mind' },
      { code: 'lego_queue_edit', label: '积木排班直编', group: 'plan' },
      { code: 'horizon_edit', label: '周日规划直编', group: 'plan' },
      { code: 'verify_result_check', label: '验收结果与三锁', group: 'audit' },
      { code: 'four_bucket_result', label: '四栏实测结果', group: 'audit' },
      { code: 'day_journal_result', label: '复盘与精力打分', group: 'audit' },
      { code: 'gemini_harvest_exec', label: '外脑收割直执', group: 'plan' },
      { code: 'gemini_plan_cobuild', label: '强制共建计划', group: 'plan' },
      { code: 'spaced_recall_audit', label: '2h回马枪复核', group: 'mind' },
      { code: 'one_thought_harvest', label: '碎碎念与72h', group: 'mind' },
      { code: 'one_quiz_spark', label: '一题破冰', group: 'mind' },
      { code: 'gemini_live_bridge', label: 'Live 伴航点火', group: 'ignite' },
      { code: 'low_resistance_reset', label: '10s 止损断点', group: 'ignite' },
      { code: 'ai_landing_valve', label: 'AI 20m落地压缩', group: 'audit' },
    ],
    energyBand: { code: 'mid', label: '中电 4-6', recommendedSliceMin: 15, scaledTargetSlots: 20, hint: '中电稳推：15m 标准切片' },
    l0Recovery: { active: false, remainingSec: 0, reason: '', canActivate: false },
    pinnedBreakpoint: { line: '先翻开手头第 1 页做 1 题', exactLocation: '', next10sAction: '' },
    evolutionSnapshot: {
      floorKept: false,
      floorHeadline: '',
      streakDays: 0,
      thinkingTierCode: 'L0_SCAFFOLD',
      tierLabel: 'L0 脚手架入门',
      independentPassRatePct: 0,
      ifThenRuleCount: 0,
      fsrsMasteredCount: 0,
      dueReviewCount: 0,
      flexRemainingToday: 2,
      consecutiveZeroFloorDays: 0,
      softwareCeilingAlert: false,
    },
    chiefOfStaff: { triggered: false, kind: 'none', targetTrackTitle: '', headline: '' },
    aiValve: { due: false, streakMin: 0, reason: '', freeExtensionAvailable: true, extensionsUsedToday: 0 },
    thinkingGym: null,
    activeSliceProofSpec: '',
    nightCurfew: { stage: 'daytime', stageLabel: '白天推进期', isNightHardCurfew: false, windDownTime: '22:30', hardLockTime: '23:30', wakeTime: '06:30', geminiCapMin: 25 },
    trialPauseStatus: { allowed: true, reason: '', usedToday: 0, maxPerDay: 2, requiredQuizCount: 2, durationMin: 10 },
    tier2Budget: { usedToday: 0, maxPerDay: 4 },
    skillMastery: [
      { code: 'S1', shortLabel: '基准率与反事实', independent: 0 },
      { code: 'S2', shortLabel: '高成本信号', independent: 0 },
      { code: 'S3', shortLabel: '最小采数', independent: 0 },
      { code: 'S4', shortLabel: '第一性拆解', independent: 0 },
      { code: 'S5', shortLabel: '72h排雷', independent: 0 },
      { code: 'S6', shortLabel: '沉没清零', independent: 0 },
    ],
  };

  var displayMinutes = 10;
  var lastSnappedMin = 10;
  var userPickedMinutes = 0;
  var wheelDragStartX = 0;
  var wheelDragStartY = 0;
  var wheelDragMoved = false;
  var negotiatingStartMs = 0;
  var animRaf = 0;
  var draggingWheel = false;
  var quizSolved = false;
  var selectedEnergy = 3;
  var pendingSwitchAction = null;
  var toastTimer = 0;
  var toolDrawerOpen = false;
  var activeToolGroup = 'ignite';
  var flexDrawerOpen = false;
  var wheelUserExpandedOverride = false;
  var briefingPlaying = false;
  var warmupChosenIdx = -1;
  var warmupLastResult = null;
  var thinkingPasteFlag = false;
  var forceShowThinkingTyping = false;
  var lastThinkingVerdict = null;
  var lastDrillIdRendered = '';
  var pingPongBeat = 1;
  var pingPongChoiceWrongNote = '';
  var bpEditorOpen = false;
  var lastRenderedCardSig = '';
  var lastAppsSig = '';
  var lastDrawerSig = '';
  var activeSanctuaryPage = 0;
  var lastAutoCardKind = '';
  var pageJustChanged = false;

  // V24 Hardened 2-Question Anti-Bypass Pause state
  var pauseModalOpen = false;
  var lastPauseQuizStem = '';
  var pauseSolvedCount = 0;
  var pauseRequiredCount = 2;
  var pauseQuestionShownMs = 0;
  var pauseCalmTimer = 0;
  var pauseReady = true;
  var pauseTaps = 0;
  var pauseLastTapMs = 0;

  function bridge() {
    return typeof window.SanctuaryBridge !== 'undefined' ? window.SanctuaryBridge : null;
  }

  function showToast(msg, tone) {
    if (window.CompanionDS && window.CompanionDS.toast) {
      window.CompanionDS.toast(msg, tone || 'info');
      return;
    }
    var bar = document.getElementById('toastBar');
    if (!bar) return;
    bar.textContent = msg;
    bar.classList.remove('hidden');
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(function () {
      bar.classList.add('hidden');
    }, 2200);
  }
  window.__sanctuaryBanner = function (msg, tone) { showToast(msg, tone || 'info'); };
  window.__toggleSanMetaPopover = function (force) {
    var pop = document.getElementById('sanMetaPopover');
    if (!pop) return;
    var nextOpen = typeof force === 'boolean' ? force : pop.classList.contains('hidden');
    pop.classList.toggle('hidden', !nextOpen);
  };

  function escapeHtml(s) {
    return String(s || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function minutesFromPointer(clientX, clientY) {
    var canvas = document.getElementById('wheelCanvas');
    if (!canvas) return state.selectedMinutes;
    var rect = canvas.getBoundingClientRect();
    var cx = rect.left + rect.width / 2;
    var cy = rect.top + rect.height / 2;
    var angle = Math.atan2(clientY - cy, clientX - cx) + Math.PI / 2;
    if (angle < 0) angle += Math.PI * 2;
    var ratio = angle / (Math.PI * 2);
    var mins = Math.round((10 + ratio * 20) / 5) * 5;
    if (mins < 10) mins = 10;
    if (mins > 30) mins = 30;
    return mins;
  }

  function drawWheelCanvas() {
    var canvas = document.getElementById('wheelCanvas');
    if (!canvas) return false;
    var ctx = canvas.getContext('2d');
    if (!ctx) return false;

    var dpr = typeof window.devicePixelRatio === 'number' ? Math.min(window.devicePixelRatio, 2.5) : 1;
    var cssSize = 216;
    var targetPx = Math.round(cssSize * dpr);
    if (canvas.width !== targetPx || canvas.height !== targetPx) {
      canvas.width = targetPx;
      canvas.height = targetPx;
    }

    ctx.save();
    ctx.scale(dpr, dpr);
    var cx = cssSize / 2;
    var cy = cssSize / 2;
    var r = 84;
    ctx.clearRect(0, 0, cssSize, cssSize);

    // Soft radial recessed ivory dial face
    var faceGrad = ctx.createRadialGradient(cx, cy - 18, 12, cx, cy, r - 6);
    faceGrad.addColorStop(0, 'rgba(255, 255, 255, 0.92)');
    faceGrad.addColorStop(1, 'rgba(235, 229, 217, 0.45)');
    ctx.beginPath();
    ctx.arc(cx, cy, r - 7, 0, Math.PI * 2);
    ctx.fillStyle = faceGrad;
    ctx.fill();

    // Subtle sage breathing halo when Gemini Live is online
    if (state.liveConnected) {
      var reduceMotion = false;
      try {
        reduceMotion = !!(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
      } catch (e) {}
      var pulse = reduceMotion ? 0.28 : (0.18 + 0.14 * Math.sin(Date.now() / 680));
      ctx.beginPath();
      ctx.arc(cx, cy, r + 18, 0, Math.PI * 2);
      ctx.strokeStyle = 'rgba(31, 107, 72, ' + pulse.toFixed(3) + ')';
      ctx.lineWidth = 3;
      ctx.stroke();
    }

    // Outer calibrated watch rim
    ctx.beginPath();
    ctx.arc(cx, cy, r + 14, 0, Math.PI * 2);
    ctx.strokeStyle = 'rgba(28, 25, 23, 0.08)';
    ctx.lineWidth = 1.5;
    ctx.stroke();

    // 60 precision watchmaker tick marks (every 5th bolded)
    for (var i = 0; i < 60; i++) {
      var ta = -Math.PI / 2 + (i / 60) * Math.PI * 2;
      var isMajor = i % 5 === 0;
      var innerR = isMajor ? r - 16 : r - 10;
      var outerR = r - 6;
      ctx.beginPath();
      ctx.moveTo(cx + Math.cos(ta) * innerR, cy + Math.sin(ta) * innerR);
      ctx.lineTo(cx + Math.cos(ta) * outerR, cy + Math.sin(ta) * outerR);
      ctx.strokeStyle = isMajor ? '#78716C' : '#DDD6C8';
      ctx.lineWidth = isMajor ? 1.7 : 0.9;
      ctx.stroke();
    }

    // Track base circle
    ctx.beginPath();
    ctx.arc(cx, cy, r, 0, Math.PI * 2);
    ctx.strokeStyle = '#E6E0D4';
    ctx.lineWidth = 12;
    ctx.stroke();

    // Smooth angular damping
    var delta = state.selectedMinutes - displayMinutes;
    displayMinutes += delta * 0.28;
    var needsMoreFrames = Math.abs(delta) >= 0.05;
    if (!needsMoreFrames) displayMinutes = state.selectedMinutes;

    // Counsel pressure ring
    if (negotiatingStartMs > 0) {
      var elMs = Math.max(0, Date.now() - negotiatingStartMs);
      var remRatio = Math.max(0, 1 - elMs / 6500);
      ctx.beginPath();
      ctx.arc(cx, cy, r + 14, -Math.PI / 2, -Math.PI / 2 + remRatio * Math.PI * 2);
      ctx.strokeStyle = '#254EDB';
      ctx.lineWidth = 2.5;
      ctx.stroke();
      needsMoreFrames = true;
    }

    var frac = state.microBlockRemainingSec > 0
      ? Math.min(1, Math.max(0.05, state.microBlockRemainingSec / (Math.max(10, state.selectedMinutes) * 60)))
      : Math.min(1, Math.max(0.12, displayMinutes / 30));
    var startA = -Math.PI / 2;
    var endA = startA + frac * Math.PI * 2;
    var arcColor = state.mandatoryTakeover ? '#B91C1C' : ((state.card && state.card.colorHex) || '#254EDB');
    ctx.beginPath();
    ctx.arc(cx, cy, r, startA, endA);
    ctx.lineCap = 'round';
    ctx.strokeStyle = arcColor;
    ctx.lineWidth = 12;
    ctx.stroke();

    var kx = cx + Math.cos(endA) * r;
    var ky = cy + Math.sin(endA) * r;
    ctx.beginPath();
    ctx.arc(kx, ky, 8.5, 0, Math.PI * 2);
    ctx.fillStyle = '#FCFBF8';
    ctx.fill();
    ctx.lineWidth = 2.8;
    ctx.strokeStyle = arcColor;
    ctx.stroke();
    // Specular highlight bead on arc endpoint
    ctx.beginPath();
    ctx.arc(kx - 2, ky - 2, 2.2, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(255, 255, 255, 0.92)';
    ctx.fill();

    if (state.liveConnected) {
      var rmCheck = false;
      try { rmCheck = !!(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches); } catch (e) {}
      if (!rmCheck) needsMoreFrames = true;
    }

    ctx.restore();
    return needsMoreFrames;
  }

  function scheduleDraw() {
    if (animRaf) return;
    if (typeof window.requestAnimationFrame !== 'function') {
      drawWheelCanvas();
      return;
    }
    var step = function () {
      animRaf = 0;
      if (drawWheelCanvas()) {
        animRaf = window.requestAnimationFrame(step);
      }
    };
    animRaf = window.requestAnimationFrame(step);
  }

  function renderToolDrawer(activeKind) {
    var panel = document.getElementById('toolDrawerPanel');
    var btn = document.getElementById('toolsDrawerBtn');
    if (btn) btn.textContent = toolDrawerOpen ? '收起工具 ▴' : '全部工具 ▾';
    if (!panel) return;
    if (!toolDrawerOpen) {
      panel.classList.add('hidden');
      return;
    }
    panel.classList.remove('hidden');
    var sig = activeKind + '|' + activeToolGroup + '|' + (state.moduleKinds || []).length;
    if (sig === lastDrawerSig && panel.innerHTML) return;
    lastDrawerSig = sig;
    var groups = [
      { key: 'ignite', shortLabel: '起手点火', label: '起手点火 · 回到桌面前' },
      { key: 'mind', shortLabel: '思维Skill', label: '思维 Skill · S1~S6 练习' },
      { key: 'plan', shortLabel: '规划排班', label: '规划排班 · 积木与外脑' },
      { key: 'audit', shortLabel: '验收审计', label: '验收审计 · 账本与复盘' },
    ];
    var list = state.moduleKinds || [];
    var parts = ['<div class="tool-drawer-tabs">'];
    groups.forEach(function (g) {
      parts.push('<button type="button" class="tool-tab-pill' + (g.key === activeToolGroup ? ' active' : '') + '" onclick="onPickToolTab(\'' + g.key + '\')">' + escapeHtml(g.shortLabel) + '</button>');
    });
    parts.push('</div>');
    var curGroup = groups.filter(function (g) { return g.key === activeToolGroup; })[0] || groups[0];
    var items = list.filter(function (m) { return (m.group || 'ignite') === curGroup.key; });
    parts.push('<div><div class="tool-group-title">' + escapeHtml(curGroup.label) + '</div><div class="tool-tile-grid">');
    items.forEach(function (mk) {
      parts.push('<button type="button" class="tool-tile-btn' + (mk.code === activeKind ? ' active' : '') + '" onclick="onPickDrawerCard(\'' + escapeHtml(mk.code) + '\')">' + escapeHtml(mk.label) + '</button>');
    });
    parts.push('</div></div>');
    panel.innerHTML = parts.join('');
  }

  window.onPickToolTab = function (grp) {
    activeToolGroup = grp || 'ignite';
    lastDrawerSig = '';
    renderToolDrawer((state.card && state.card.kind) || '');
  };

  window.onToggleToolDrawer = function () {
    toolDrawerOpen = !toolDrawerOpen;
    lastDrawerSig = '';
    renderToolDrawer((state.card && state.card.kind) || '');
  };

  window.onPickDrawerCard = function (code) {
    toolDrawerOpen = false;
    wheelUserExpandedOverride = false;
    lastDrawerSig = '';
    activeSanctuaryPage = 1;
    pageJustChanged = true;
    renderToolDrawer(code);
    if (bridge() && bridge().selectCardKind) {
      bridge().selectCardKind(code);
    } else {
      state.card.kind = code;
      renderDom();
    }
  };

  window.onReturnToWheelCard = function () {
    wheelUserExpandedOverride = true;
    if (bridge() && bridge().selectCardKind) {
      bridge().selectCardKind('wheel_ignite');
    } else {
      state.card.kind = 'wheel_ignite';
      renderDom();
    }
  };

  window.onToggleFlexPanel = function () {
    flexDrawerOpen = !flexDrawerOpen;
    var panel = document.getElementById('flexDrawerPanel');
    if (panel) panel.classList.toggle('hidden', !flexDrawerOpen);
  };

  window.onQuickLateralPivot = function (targetCode) {
    flexDrawerOpen = false;
    var panel = document.getElementById('flexDrawerPanel');
    if (panel) panel.classList.add('hidden');
    if (bridge() && bridge().applyFlexLateralPivot) {
      bridge().applyFlexLateralPivot(targetCode || 'thinking_gym');
    }
  };

  function renderPriorityBanner() {
    var banner = document.getElementById('priorityBanner');
    var tag = document.getElementById('priorityTag');
    var subBadge = document.getElementById('prioritySubBadge');
    var titleEl = document.getElementById('priorityTitle');
    var guideEl = document.getElementById('priorityGuide');
    var actEl = document.getElementById('priorityActions');
    if (!banner || !tag || !titleEl || !guideEl || !actEl) return;

    var nc = state.nightCurfew || {};
    var isHardCurfew = !!(nc.isNightHardCurfew) || String(nc.stage || '').toLowerCase() === 'hard_curfew';
    var evo = state.evolutionSnapshot || {};
    var chief = state.chiefOfStaff || {};
    var kpiCard = document.getElementById('dailyKpiBentoCard');
    var kpiData = state.dailyKpi || {};
    if (kpiCard) {
      var isPage0 = (activeSanctuaryPage === 0) && !isHardCurfew;
      kpiCard.classList.toggle('hidden', !isPage0);
      if (isPage0) {
        var rSent = kpiData.resumesSent || 0;
        var rTgt = kpiData.resumesTarget || 5;
        var sMin = kpiData.studyMin || 0;
        var sTgt = kpiData.studyTargetMin || 120;
        var qCnt = kpiData.questionsSolved || 0;
        var qTgt = kpiData.questionsTarget || 30;
        var lMin = kpiData.liveMin || 0;
        var lTgt = kpiData.liveTargetMin || 60;
        var pctEl = document.getElementById('kpiOverallPctPill');
        if (pctEl) pctEl.textContent = (kpiData.scorePct || 0) + '% 达成';
        var rVal = document.getElementById('kpiResumesVal');
        if (rVal) rVal.innerHTML = rSent + ' <small>/' + rTgt + '份</small>';
        var sVal = document.getElementById('kpiStudyVal');
        if (sVal) sVal.innerHTML = sMin + ' <small>/' + sTgt + 'm</small>';
        var qVal = document.getElementById('kpiQuestionsVal');
        if (qVal) qVal.innerHTML = qCnt + ' <small>/' + qTgt + '题</small>';
        var lVal = document.getElementById('kpiLiveVal');
        if (lVal) lVal.innerHTML = lMin + ' <small>/' + lTgt + 'm</small>';
        var setW = function (id, val, tgt) {
          var bar = document.getElementById(id);
          if (bar) bar.style.width = Math.max(0, Math.min(100, Math.round(((val || 0) / Math.max(1, tgt || 1)) * 100))) + '%';
        };
        setW('kpiResumesBar', rSent, rTgt);
        setW('kpiStudyBar', sMin, sTgt);
        setW('kpiQuestionsBar', qCnt, qTgt);
        setW('kpiLiveBar', lMin, lTgt);
      }
    }

    var t2 = state.tier2Budget || {};

    banner.className = 'priority-banner';

    // 1. Strict or Soft Sanctuary Takeover (single explicit instruction!)
    if (state.mandatoryTakeover || state.blockedPkg) {
      banner.classList.remove('hidden');
      tag.textContent = state.sanctuaryMode === 'strict_portal' ? '严格收敛门禁' : '圣殿接管引导';
      if (subBadge) subBadge.textContent = state.blockedPkg ? ('拦截：' + state.blockedPkg) : (state.sanctuaryModeLabel || '');
      titleEl.textContent = state.takeoverReason || '已进入严格收敛：当前应用已被锁定在桌外';
      guideEl.textContent = '下一步只需二选一：1) 转动下方圆盘开始 10m 学习并进验收台；或 2) 点 1 题「思维 Skill 训练」过关放行。不要连续点击外部应用。';
      actEl.innerHTML =
        '<button id="takeoverQuickBtn" type="button" class="mini-pill-btn primary" onclick="onQuickReleaseTakeover()">立即转动 10m 开跑</button>' +
        '<button type="button" class="mini-pill-btn" onclick="onOpenQuizSprintVerify(6)">⚡ 刷6题直接核销</button>' +
        '<button type="button" class="mini-pill-btn" onclick="onPickDrawerCard(\'cognitive_warmup\')">做 1 题思维 Skill</button>' +
        '<button type="button" class="mini-pill-btn" onclick="onQuickPlanCobuildFromTakeover()">共建 3 块计划</button>';
      return;
    }

    // 2. Tainted challenge warning
    if (state.activeChallengeTainted) {
      banner.classList.remove('hidden');
      banner.classList.add('warn');
      tag.textContent = '专注计时污染';
      if (subBadge) subBadge.textContent = state.challengeOffenderPkg || '';
      titleEl.textContent = '本段专注期间检测到切出：' + (state.challengeOffenderPkg || '非白名单应用');
      guideEl.textContent = '清零并重开一段干净的 10 分钟专注即可恢复验收资格。';
      actEl.innerHTML = '<button type="button" class="mini-pill-btn primary" onclick="onClearTaintedChallenge()">清理污染并重开 10m</button>';
      return;
    }

    // 3. Stall protection
    var tier = state.stallTier || 0;
    if (tier >= 1 && (state.microBlockRemainingSec || 0) <= 0) {
      banner.classList.remove('hidden');
      banner.classList.add('warn');
      tag.textContent = tier >= 3 ? '僵持超 120s' : (tier === 2 ? '静止满 60s' : '静止满 30s');
      if (subBadge) subBadge.textContent = state.headsetConnected ? '耳机播报已就绪' : '物理破冰';
      titleEl.textContent = tier >= 3 ? '僵持过久（已轻罚 -2m 放风余额）' : '停在原地超过 30 秒，别靠空想启动';
      guideEl.textContent = '先做 1 步超小动作：点下方绿色「缩半破冰」，或直接转 10 分钟翻开手头第 1 页。';
      actEl.innerHTML =
        '<button type="button" class="mini-pill-btn primary" onclick="onApplyFlexDownscale()">缩半到 10m 起手</button>' +
        '<button type="button" class="mini-pill-btn" onclick="onPickDrawerCard(\'cognitive_warmup\')">先做 S1~S6 练习</button>';
      return;
    }

    // 4. UsageStats permission missing
    if (state.usageStatsGranted === false) {
      banner.classList.remove('hidden');
      banner.classList.add('info');
      tag.textContent = '缺少底数统计权限';
      if (subBadge) subBadge.textContent = 'UsageStats';
      titleEl.textContent = '尚未授予「使用情况访问权限」，四栏实测暂时盲飞';
      guideEl.textContent = '授权后才能准确统计学习、Gemini 与娱乐时长，触发精准防漏电保护。';
      actEl.innerHTML = '<button type="button" class="mini-pill-btn primary" onclick="onOpenUsageAccess()">一键去授权</button>';
      return;
    }

    // 5. Night Wind-Down (22:30 ~ 23:29)
    if (String(nc.stage || '').toLowerCase() === 'wind_down') {
      banner.classList.remove('hidden');
      banner.classList.add('warn');
      tag.textContent = (nc.windDownTime || '22:30') + ' 睡前收网 · 限额保护';
      if (subBadge) subBadge.textContent = (nc.hardLockTime || '23:30') + ' 自动硬锁护眠';
      titleEl.textContent = '夜间禁止连续刷题续命与暂停拦截，准备收尾明日第 1 步';
      guideEl.textContent = '晚间收网生效中（' + (nc.windDownTime || '22:30') + ' 起停刷题续命，' + (nc.hardLockTime || '23:30') + ' 进入护眠硬锁）· 今日刚需配额已用 ' + (t2.usedToday || 0) + '/' + (t2.maxPerDay || 4);
      actEl.innerHTML = '<button type="button" class="mini-pill-btn primary" onclick="onPickDrawerCard(\'day_journal_result\')">写明早 10s 第 1 步</button>';
      return;
    }

    // 5.5 Anti-bypass shield stale-off & half-armed Shizuku proactive reminder
    var ssBanner = state.systemSafety || {};
    if (ssBanner.antiBypassAllArmed === false) {
      banner.classList.remove('hidden');
      banner.classList.add('warn');
      tag.textContent = ssBanner.halfArmedShizukuOffline ? 'Shizuku 离线半武装' : '防绕过防线未全开';
      if (subBadge) subBadge.textContent = (ssBanner.antiBypassOffMin > 0 ? ('已缺 ' + ssBanner.antiBypassOffMin + 'm') : '点击补齐');
      titleEl.textContent = ssBanner.halfArmedShizukuOffline
        ? 'Shizuku 服务已掉线，娱乐黑名单当前未实际冻结'
        : ('当前缺少：' + (ssBanner.antiBypassMissing || '防卸载 / Shizuku 冻结'));
      guideEl.textContent = ssBanner.shizukuOnline === false
        ? '先点一键开启防绕过双锁，或直接打开 Shizuku 激活一次服务即可恢复硬冻结。'
        : '点一下立刻同时开启「防卸载保护 + Shizuku 娱乐硬冻结」，堵住绕过漏洞。';
      actEl.innerHTML =
        '<button type="button" class="mini-pill-btn primary" onclick="onArmAllAntiBypassShieldsNow()">🛡️ 一键开启防绕过双锁</button>' +
        (ssBanner.shizukuOnline === false ? '<button type="button" class="mini-pill-btn" onclick="onOpenShizukuAppNow()">打开 Shizuku 激活</button>' : '<button type="button" class="mini-pill-btn" onclick="onRefreshDailyAutostartNow()">刷新自启动</button>');
      return;
    }

    // 5.8 Morning Metacognition & Handwriting Ritual prompt (06:30~10:30)
    if (ssBanner.morningRitualDueNow === true && !ssBanner.morningRitualDoneToday) {
      banner.classList.remove('hidden');
      banner.classList.add('info');
      tag.textContent = ssBanner.morningRitualOverdue ? '晨间元认知已过截点' : ('晨间定锚 · ' + (ssBanner.morningRitualDeadline || '08:30') + ' 前');
      if (subBadge) subBadge.textContent = '+5m 存款';
      titleEl.textContent = ssBanner.morningRitualHeadline || '先做 3 轮呼吸收拢，再用纸笔或端内写定今日第 1 步';
      guideEl.textContent = '不跟文字模型长聊耗电，花 3 分钟用呼吸和纸笔手写直拍把自己拉回桌前实干。';
      actEl.innerHTML = '<button type="button" class="mini-pill-btn primary" onclick="onOpenMorningRitual()">开始 3 分钟晨间元认知</button>';
      return;
    }

    // 6. Chief of Staff Replan
    if (chief.triggered) {
      banner.classList.remove('hidden');
      banner.classList.add('info');
      tag.textContent = '参谋长主动重排';
      if (subBadge) subBadge.textContent = chief.targetTrackTitle || '';
      titleEl.textContent = chief.headline || '长期轨道已漂移，建议一键均摊 7 天配额';
      guideEl.textContent = '把未完成工作量平滑压缩到本周可承受的日常切片。';
      actEl.innerHTML = '<button type="button" class="mini-pill-btn primary" onclick="onFireChiefOfStaffReplan()">一键重排本周轨道</button>';
      return;
    }

    // 7. Software ceiling alert
    if (evo.softwareCeilingAlert) {
      banner.classList.remove('hidden');
      banner.classList.add('warn');
      tag.textContent = '2 日地板归零提醒';
      if (subBadge) subBadge.textContent = '物理优先';
      titleEl.textContent = '连续两日正事地板未亮 · 别盯屏幕找安全感';
      guideEl.textContent = '先合盖在桌上翻开纸面资料完成 1 个 10m 切片并拍照验收。';
      actEl.innerHTML = '<button type="button" class="mini-pill-btn primary" onclick="onQuickReleaseTakeover()">立即开转 10m</button>';
      return;
    }

    banner.classList.add('hidden');
  }

  function renderSkillPills(activeSkillCode) {
    var list = Array.isArray(state.skillMastery) && state.skillMastery.length > 0
      ? state.skillMastery
      : [
          { code: 'S1', shortLabel: '基准', independent: 0 },
          { code: 'S2', shortLabel: '信号', independent: 0 },
          { code: 'S3', shortLabel: '采数', independent: 0 },
          { code: 'S4', shortLabel: '拆解', independent: 0 },
          { code: 'S5', shortLabel: '排雷', independent: 0 },
          { code: 'S6', shortLabel: '清零', independent: 0 },
        ];
    return '<div class="v24-skill-row">' + list.map(function (sk) {
      var active = sk.code === activeSkillCode;
      var mastery = sk.independent != null ? sk.independent : (sk.solvedCount || 0);
      var lbl = sk.shortLabel || sk.shortTitle || '';
      var cls = 'v24-skill-dot' + (active ? ' active' : (mastery >= 2 ? ' mastered' : ''));
      return '<div class="' + cls + '">' + escapeHtml(sk.code) + '<br/>' + escapeHtml(lbl.slice(0, 2)) + ' ' + mastery + '</div>';
    }).join('') + '</div>';
  }

  function renderModuleCustomBody(card) {
    var box = document.getElementById('moduleCustomBody');
    if (!box) return;
    var active = document.activeElement;
    if (active && box.contains(active)) return;

    var kind = (card && card.kind) || '';
    if (kind === 'lego_queue_edit') {
      box.classList.remove('hidden');
      var parts = [];
      (state.openSlices || []).slice(0, 4).forEach(function (sl) {
        parts.push(
          '<div class="mini-row-card" style="flex-direction:column;align-items:stretch;gap:6px;">' +
          '<div class="mini-row-title">' + escapeHtml(sl.title) + ' (' + sl.durationMin + 'm)</div>' +
          '<input id="sliceProof_' + escapeHtml(sl.id) + '" class="thought-input" value="' + escapeHtml(state.activeSliceProofSpec || '') + '" placeholder="起手验收靶(>=6字，如：拍P14前5题草稿)" maxlength="50" />' +
          '<div class="mini-row-actions">' +
          '<button type="button" class="mini-pill-btn primary" onclick="onStartSliceWithProof(\'' + escapeHtml(sl.id) + '\')">定靶开跑</button>' +
          '<button type="button" class="mini-pill-btn" onclick="onQuickDownscaleSlice(\'' + escapeHtml(sl.id) + '\')">降10m</button>' +
          '</div></div>'
        );
      });
      if ((state.quickBricks || []).length > 0) {
        parts.push('<div style="display:flex;flex-wrap:wrap;gap:6px;">');
        state.quickBricks.slice(0, 4).forEach(function (bk) {
          parts.push('<button type="button" class="mini-pill-btn" onclick="onQuickAddBrick(\'' + escapeHtml(bk.id) + '\')">+ ' + escapeHtml(bk.title) + '</button>');
        });
        parts.push('</div>');
      }
      parts.push('<button type="button" class="mini-pill-btn primary" style="padding:9px 12px;margin-top:6px;width:100%;" onclick="onOpenStepPlanBuilder()">改用一页一步互动建计划（4 步成型）</button>');
      box.innerHTML = parts.join('');
      return;
    }

    if (kind === 'horizon_edit') {
      box.classList.remove('hidden');
      var he = state.horizonEdit || {};
      box.innerHTML =
        '<input id="sanHzWeekOne" class="thought-input" value="' + escapeHtml(he.weekOneThing || '') + '" placeholder="本周唯一头等大事 (One Thing)" maxlength="50" />' +
        '<input id="sanHzDayNote" class="thought-input" value="' + escapeHtml(he.todayPlanNote || '') + '" placeholder="今日单句微排期（如：做完资料 P14 前 5 题）" maxlength="50" />' +
        '<input id="sanHzBp" class="thought-input" value="' + escapeHtml(he.breakpoint10s || '') + '" placeholder="精确到页码的 10 秒断点" maxlength="60" />' +
        '<button type="button" class="mini-pill-btn primary" style="padding:9px 12px;" onclick="onSaveHorizonQuick()">直接保存周/日/断点</button>' +
        '<button type="button" class="mini-pill-btn" style="padding:9px 12px;" onclick="onOpenStepPlanBuilder()">一页一步互动建计划（4 步成型）</button>';
      return;
    }

    if (kind === 'verify_result_check') {
      box.classList.remove('hidden');
      var lt = state.latches || {};
      box.innerHTML =
        '<div class="latch-grid-3">' +
        '<div class="latch-chip ' + (lt.timeWallOk ? 'ok' : '') + '">' + (lt.timeWallOk ? '已开 · 9m墙' : '待等 · 9m墙') + '</div>' +
        '<div class="latch-chip ' + (lt.freshPicOk ? 'ok' : '') + '">' + (lt.freshPicOk ? '已备 · 20m图' : '待拍 · 20m图') + '</div>' +
        '<div class="latch-chip ' + (lt.deepSeekReady ? 'ok' : '') + '">' + (lt.deepSeekReady ? '就绪 · DS审图' : '离线 · 规则审') + '</div>' +
        '</div>';
      return;
    }

    if (kind === 'four_bucket_result') {
      box.classList.remove('hidden');
      var fb = state.fourBuckets || {};
      box.innerHTML =
        '<div class="bucket-grid-4">' +
        '<div class="bucket-cell"><strong>' + (fb.studyMin || 0) + 'm</strong><span>学习正事</span></div>' +
        '<div class="bucket-cell"><strong>' + (fb.aiMin || 0) + 'm</strong><span>Gemini共脑</span></div>' +
        '<div class="bucket-cell"><strong>' + (fb.greyMin || 0) + 'm</strong><span>灰区漏电</span></div>' +
        '<div class="bucket-cell"><strong>' + (fb.entMin || 0) + 'm</strong><span>娱乐红区</span></div>' +
        '</div>';
      return;
    }

    if (kind === 'day_journal_result') {
      box.classList.remove('hidden');
      var j = state.journal || {};
      selectedEnergy = j.energyScore || selectedEnergy || 3;
      var btns = [1, 2, 3, 4, 5].map(function (sc) {
        return '<button type="button" class="energy-btn ' + (sc === selectedEnergy ? 'active' : '') + '" onclick="onPickEnergy(' + sc + ')">' + sc + '分</button>';
      }).join('');
      box.innerHTML =
        '<div class="energy-row">' + btns + '</div>' +
        '<input id="sanJrSummary" class="thought-input" value="' + escapeHtml(j.summaryLine || '') + '" placeholder="一句话记录今日得失" maxlength="100" />' +
        '<input id="sanJrTomorrow" class="thought-input" value="' + escapeHtml(j.tomorrowFirst10s || '') + '" placeholder="明早 10 秒物理起手第 1 步" maxlength="60" />' +
        '<button type="button" class="mini-pill-btn primary" style="padding:9px 12px;" onclick="onSaveJournalQuick()">保存今日精力与复盘</button>';
      return;
    }

    if (kind === 'one_thought_harvest' && Array.isArray(state.realTasks) && state.realTasks.length > 0) {
      box.classList.remove('hidden');
      box.innerHTML = state.realTasks.slice(0, 3).map(function (rt) {
        return '<div class="mini-row-card" style="flex-direction:column;align-items:stretch;gap:6px;">' +
          '<div class="mini-row-title">[' + escapeHtml(rt.dueLabel) + '] ' + escapeHtml(rt.title) + '</div>' +
          '<div class="v23-voice-row">' +
          '<input id="realEvIn_' + escapeHtml(rt.id) + '" class="thought-input" style="flex:1;" placeholder="一手核实结果(电话/官网/单据/日期>=6字)" maxlength="90" />' +
          '<button type="button" class="mini-pill-btn primary" onclick="onCompleteRealTaskQuick(\'' + escapeHtml(rt.id) + '\')">核实销账</button>' +
          '</div></div>';
      }).join('');
      return;
    }

    if (kind === 'ai_landing_valve') {
      box.classList.remove('hidden');
      var av = state.aiValve || {};
      var q = av.liveTextQuota || {};
      var ratio = q.ratio || 5;
      var earnedM = q.earnedTextMin != null ? q.earnedTextMin : 3;
      var usedM = q.usedTextMin != null ? q.usedTextMin : 0;
      var remM = q.remainingTextMin != null ? q.remainingTextMin : Math.max(0, earnedM - usedM);
      var liveM = q.liveMin != null ? q.liveMin : 0;
      var draftSec = av.draftStreakSec != null ? av.draftStreakSec : 0;
      var draftMinLabel = Math.floor(draftSec / 60) + 'm' + (draftSec % 60 < 10 ? '0' : '') + (draftSec % 60) + 's';
      var draftHeadline = av.draftHeadline || ('本轮文字备稿 ' + draftMinLabel + ' / 4m');
      var pct = earnedM > 0 ? Math.min(100, Math.round((usedM / earnedM) * 100)) : 100;
      var avParts = [
        '<div class="quota-gauge-box">' +
        '<div style="display:flex;justify-content:space-between;font-size:12px;font-weight:700;">' +
        '<span>文字备稿 → Live 交棒阀 (' + draftMinLabel + ' / 4m)</span>' +
        '<span style="color:' + (remM <= 0 || av.draftBatonDue ? '#B91C1C' : '#166534') + ';">日余 ' + remM + 'm (' + ratio + ':1)</span>' +
        '</div>' +
        '<div class="quota-meter-track"><div class="quota-meter-fill ' + (pct >= 90 || av.draftBatonDue ? 'danger' : '') + '" style="width:' + pct + '%;"></div></div>' +
        '</div>',
        '<div class="v23-bp-alert"><strong>' + escapeHtml(draftHeadline) + '</strong> · 文字模型负责梳理指令（4m 窗），到位后接棒进 <strong>Gemini Live 实时语音过招</strong>（Live 在线自动清零）</div>',
      ];
      if (av.lastContextSnippet) {
        avParts.push('<div class="quota-snippet-box"><strong>刚才停点摘要：</strong>' + escapeHtml(av.lastContextSnippet) + '</div>');
      }
      avParts.push(
        '<div class="v23-voice-row">' +
        '<input id="aiValveInput" class="thought-input" style="flex:1;" type="text" maxlength="120" onpaste="window.onThinkingPasteAttempt(event); return false;" placeholder="压缩为 1 句 IF-THEN 或动作「翻开P14做5题」" />' +
        '<button type="button" class="mini-pill-btn" onclick="onStartVoiceFor(\'aiValveInput\')">🎤 语音</button>' +
        '</div>' +
        '<div class="v23-voice-row" style="margin-top:6px;">' +
        '<button type="button" class="mini-pill-btn primary" style="flex:1;" onclick="onTapLivePill()">一键接棒进 Gemini Live 开口过招</button>' +
        (av.freeExtensionAvailable !== false ? '<button type="button" class="mini-pill-btn" onclick="onExtendAiValve15m()">申请 +1m 应急延续（今日限 1 次）</button>' : '') +
        '</div>',
      );
      box.innerHTML = avParts.join('');
      return;
    }

    if (kind === 'gemini_plan_cobuild') {
      box.classList.remove('hidden');
      var skills = Array.isArray(state.geminiSkills) ? state.geminiSkills : [
        { code: 'plan_cobuild', title: '共建今日 3 块 10m 计划', badge: '计划护航' },
        { code: 'strict_verifier', title: '严苛冷面验收裁判', badge: '严苛验收' },
        { code: 'anti_stall_coach', title: '发呆破冰 10 秒起手', badge: '破冰起手' },
        { code: 'social_risk_radar', title: '72h 社会事务排雷', badge: '现实排雷' },
      ];
      box.innerHTML = '<button type="button" class="mini-pill-btn primary" style="padding:9px 12px;width:100%;margin-bottom:6px;" onclick="onOpenStepPlanBuilder()">先用一页一步互动建好今日 3 块计划</button>' +
        skills.map(function (sk) {
          return '<div class="mini-row-card"><div class="mini-row-title">[' + escapeHtml(sk.badge || '') + '] ' + escapeHtml(sk.title || '') + '</div>' +
            '<button type="button" class="mini-pill-btn primary" onclick="onSendGeminiSkill(\'' + escapeHtml(sk.code) + '\')">注入Gemini</button></div>';
        }).join('');
      return;
    }

    if (kind === 'cognitive_warmup') {
      box.classList.remove('hidden');
      var tg = state.thinkingGym;
      if (tg && tg.drill) {
        var d = tg.drill;
        if (d.id && d.id !== lastDrillIdRendered) {
          lastDrillIdRendered = d.id;
          pingPongBeat = 1;
          pingPongChoiceWrongNote = '';
          warmupChosenIdx = -1;
          lastThinkingVerdict = null;
        }
        var bp = tg.backpressure || {};
        var skillCode = tg.activeSkillCode || 'S1';
        var moveCode = tg.activeMoveCode || 'M1';
        var moveLabel = tg.activeMoveLabel || '精简';
        var movePrompt = tg.activeMovePrompt || tg.activeSkillRule || '';
        var tv = lastThinkingVerdict || tg.lastVerdict;
        if (tg.scaffoldMode || tg.awaitingFreshVariant) {
          pingPongBeat = 2;
        } else if (tv && tv.headline && tv.category === 'INDEPENDENT_PASS') {
          pingPongBeat = 3;
        }

        var micSvg = (window.CompanionDS && window.CompanionDS.icons && window.CompanionDS.icons.mic) || '';
        var headsetSvg = (window.CompanionDS && window.CompanionDS.icons && window.CompanionDS.icons.headphones) || '';
        var volSvg = (window.CompanionDS && window.CompanionDS.icons && window.CompanionDS.icons.volume) || '';
        var metaTextEl = document.getElementById('sanMetaPillText');
        if (metaTextEl) metaTextEl.textContent = skillCode + ' · 规则与工具';
        var metaHost = document.getElementById('sanMetaStatsHost');
        if (metaHost) {
          metaHost.innerHTML = renderSkillPills(skillCode) +
            '<div class="san-meta-sub">' +
              '<span class="v263-combo-badge">' + escapeHtml(moveCode + ' ' + moveLabel + ' × ' + skillCode + ' ' + (tg.activeSkillLabel || skillCode)) + '</span>' +
              '<div class="headset-coach-bar">' +
                '<button type="button" class="mini-pill-btn ' + (state.headsetCoachEnabled ? 'primary' : '') + '" onclick="onToggleHeadsetCoach()">' + headsetSvg + ' ' + (state.headsetCoachEnabled ? '耳机领航:开' : '耳机领航') + '</button>' +
                '<button type="button" class="mini-pill-btn" onclick="onSpeakCurrentPrompt()">' + volSvg + ' 读题</button>' +
                '<button type="button" class="mini-pill-btn primary" onclick="window.__toggleSanMetaPopover(false); onOpenThinkingGraphFlow(\'' + escapeHtml(moveCode) + '\')">六维图谱</button>' +
              '</div>' +
            '</div>';
        }

        var h = [];
        h.push(
          '<div class="san-thin-progress v263-beat-row" role="progressbar" aria-valuenow="' + pingPongBeat + '" aria-valuemin="1" aria-valuemax="3">' +
            '<button type="button" class="san-prog-seg ' + (pingPongBeat >= 1 ? 'on' : '') + '" onclick="onJumpPingPongBeat(1)"><span>1 抓核心</span></button>' +
            '<button type="button" class="san-prog-seg ' + (pingPongBeat >= 2 ? 'on' : '') + '" onclick="onJumpPingPongBeat(2)"><span>2 1句反推</span></button>' +
            '<button type="button" class="san-prog-seg ' + (pingPongBeat >= 3 || (tv && tv.headline) ? 'on' : '') + '"><span>3 1句落袋</span></button>' +
          '</div>'
        );

        if (bp.stageLevel >= 1 && bp.statusBanner) {
          h.push('<div class="cds-gentle-hint" style="margin-bottom:8px;">' + escapeHtml(bp.statusBanner) + '</div>');
        }

        if (pingPongBeat === 1) {
          h.push('<div class="pingpong-beat-stage">');
          if (movePrompt) {
            h.push('<div class="san-move-caption">' + escapeHtml(movePrompt) + '</div>');
          }
          h.push('<div class="v263-reading-box"><strong>材料：</strong>' + escapeHtml(d.shortMaterial || '') + '<br/><strong>第 1 拍 · 核心判断：</strong>' + escapeHtml(d.step1FactPrompt || '') + '</div>');
          if (pingPongChoiceWrongNote) {
            h.push('<div class="cds-gentle-hint" style="margin-bottom:8px;">' + escapeHtml(pingPongChoiceWrongNote) + '</div>');
          }
          (d.step2Choices || []).forEach(function (ch, idx) {
            var corrIdx = typeof d.step2CorrectIndex === 'number' ? d.step2CorrectIndex : -1;
            var cls = 'quiz-choice';
            if (idx === warmupChosenIdx) {
              cls += (corrIdx < 0 || idx === corrIdx) ? ' correct' : ' wrong';
            }
            h.push('<button type="button" class="' + cls + '" onclick="onPickWarmupChoice(' + idx + ')">' + String.fromCharCode(65 + idx) + '. ' + escapeHtml(ch) + '</button>');
          });
          h.push('<div class="san-beat-footer-row">');
          h.push('<button type="button" class="mini-pill-btn san-ghost-btn" onclick="onShuffleSpotlight()">换一题</button>');
          h.push('<button type="button" class="mini-pill-btn primary san-next-btn" onclick="onAdvanceBeat2()">' + (warmupChosenIdx >= 0 ? '进第 2 拍挑刺 ›' : '进入第 2 拍 ›') + '</button>');
          h.push('</div>');
          h.push('</div>');
        } else if (pingPongBeat === 2) {
          h.push('<div class="pingpong-beat-stage">');
          if (tg.awaitingFreshVariant) {
            h.push('<div class="pingpong-recap-pill"><span>已看懂提示，请独立过这道同技能新题</span></div>');
          } else {
            var pickedText = (d.step2Choices && warmupChosenIdx >= 0 && d.step2Choices[warmupChosenIdx]) ? d.step2Choices[warmupChosenIdx] : '已跳过第 1 拍';
            h.push('<button type="button" class="pingpong-recap-pill" onclick="onJumpPingPongBeat(1)"><span class="san-recap-txt">第 1 拍：' + escapeHtml(pickedText) + '</span><span class="san-recap-link">回看 ›</span></button>');
          }
          if (tg.counterfactual && tg.counterfactual.followUpQuestion) {
            h.push('<div class="cds-gentle-hint" style="margin-bottom:8px;"><strong>' + escapeHtml(tg.counterfactual.variableShiftTag || '反条件挑刺') + '：</strong>' + escapeHtml(tg.counterfactual.flawDiagnosis || '') + '<br/>' + escapeHtml(tg.counterfactual.followUpQuestion) + '</div>');
          }
          if (tg.scaffoldMode && Array.isArray(d.scaffoldStepBChoices) && d.scaffoldStepBChoices.length > 0) {
            h.push('<div class="cds-gentle-hint" style="margin-bottom:8px;"><strong>思路扶梯（+0m）：</strong>' + escapeHtml(d.scaffoldStepAHint || '') + '</div>');
            d.scaffoldStepBChoices.forEach(function (sc, sIdx) {
              h.push('<button type="button" class="quiz-choice" onclick="onCompleteScaffoldChoice(' + sIdx + ')">思路 ' + String.fromCharCode(65 + sIdx) + '：' + escapeHtml(sc) + '</button>');
            });
          } else {
            h.push('<div class="v263-reading-box"><strong>第 2 拍 · 1 句反推：</strong>' + escapeHtml(d.step3WhatIfPrompt || '') + '</div>');
            if (bp.collapseTypingToBinaryVoice && !forceShowThinkingTyping) {
              h.push(
                '<div class="v23-voice-row">' +
                '<button type="button" class="mini-pill-btn primary san-voice-cta" onclick="onStartVoiceFor(\'warmupWhatIfIn\')">' + micSvg + ' 语音直答这一拍</button>' +
                '<button type="button" class="mini-pill-btn san-ghost-btn" onclick="onRevealThinkingTyping()">打字</button>' +
                '</div>' +
                '<input id="warmupWhatIfIn" class="thought-input hidden" type="text" maxlength="160" onpaste="window.onThinkingPasteAttempt(event); return false;" />'
              );
            } else {
              h.push(
                '<div class="v23-voice-row">' +
                '<input id="warmupWhatIfIn" class="thought-input san-input-grow" type="text" maxlength="160" onpaste="window.onThinkingPasteAttempt(event); return false;" placeholder="写 1 句大白话后果（至少 6 字）" />' +
                '<button type="button" class="mini-pill-btn san-mic-btn" aria-label="语音输入" onclick="onStartVoiceFor(\'warmupWhatIfIn\')">' + micSvg + ' 语音</button>' +
                '</div>'
              );
            }
            h.push(
              '<details class="v263-rule-fold"><summary>改写「下次先做什么」（可选）</summary>' +
              '<div class="v23-voice-row" style="margin-top:6px;">' +
              '<input id="warmupIfThenIn" class="thought-input san-input-grow" type="text" maxlength="140" onpaste="window.onThinkingPasteAttempt(event); return false;" placeholder="留空采用：' + escapeHtml((d.defaultIfThenRule || '').slice(0, 24)) + '" />' +
              '<button type="button" class="mini-pill-btn san-mic-btn" onclick="onStartVoiceFor(\'warmupIfThenIn\')">' + micSvg + ' 语音</button>' +
              '</div></details>'
            );
            if (tv && tv.headline && tv.category !== 'INDEPENDENT_PASS') {
              h.push('<div class="cds-gentle-hint" style="margin-top:8px;"><strong>' + escapeHtml(tv.headline) + '：</strong>' + escapeHtml(tv.detailFeedback || '') + '</div>');
            }
            if (bp.showGeminiLiveRescueBtn) {
              h.push('<button type="button" class="mini-pill-btn san-live-rescue" onclick="onTapLivePill()">90s 卡壳 · 唤起 Gemini Live 带练本题</button>');
            }
          }
          h.push('</div>');
        } else {
          h.push('<div class="pingpong-beat-stage">');
          h.push(
            '<div class="warmup-breakdown"><strong>' + escapeHtml((tv && tv.headline) || '✓ 本轮 3 拍落袋') + '</strong> · ' +
            escapeHtml((tv && tv.timingLabel) || ((tg.elapsedSec || 0) + 's')) + '<br/>' +
            escapeHtml((tv && tv.detailFeedback) || '独立推理链过关，已记入思维成长档案。') + '<br/>' +
            '<strong>下次遇到同类情况，我先做：</strong>' + escapeHtml((tv && tv.extractedIfThenRule) || d.defaultIfThenRule || '') +
            '</div>'
          );
          h.push('<button type="button" class="mini-pill-btn primary" onclick="onShuffleSpotlight()">再来 1 轮新的乒乓训练 ›</button>');
          h.push('</div>');
        }
        box.innerHTML = h.join('');
        return;
      }
      var choices = Array.isArray(card.quizChoices) ? card.quizChoices : [];
      var hFallback = [];
      choices.forEach(function (ch, idx) {
        var cls = 'quiz-choice';
        if (warmupLastResult && warmupLastResult.accepted) {
          if (idx === card.quizCorrectIndex) cls += ' correct';
          else if (idx === warmupChosenIdx) cls += ' wrong';
        } else if (idx === warmupChosenIdx) {
          cls += ' correct';
        }
        hFallback.push('<button type="button" class="' + cls + '" onclick="onPickWarmupChoice(' + idx + ')">' + String.fromCharCode(65 + idx) + '. ' + escapeHtml(ch) + '</button>');
      });
      hFallback.push('<input id="warmupReasonIn" class="thought-input" type="text" maxlength="120" placeholder="' + escapeHtml(card.quizPrompt || '写1句因果依据（>=6字）') + '" />');
      if (warmupLastResult && warmupLastResult.accepted) {
        hFallback.push('<div class="warmup-breakdown"><strong>' + escapeHtml(warmupLastResult.feedbackHeadline || '') + '</strong><br/>' + escapeHtml(warmupLastResult.breakdownText || '') + '</div>');
        if (warmupLastResult.geminiFollowUpBrief) {
          hFallback.push('<button type="button" class="mini-pill-btn primary" style="padding:9px 12px;" onclick="onSendWarmupGemini()">发给 @BrainOS Gemini 乒乓追问 1 轮</button>');
        }
      }
      box.innerHTML = hFallback.join('');
      return;
    }

    box.classList.add('hidden');
    box.innerHTML = '';
  }

  function renderDom() {
    var activeInput = document.activeElement;
    var typingInInput = activeInput && (
      activeInput.id === 'thoughtInput' ||
      activeInput.id === 'negotiateInput' ||
      activeInput.id === 'bpLocIn' ||
      activeInput.id === 'bpActIn' ||
      activeInput.id === 'curfewTomorrowIn' ||
      activeInput.id === 'warmupWhatIfIn' ||
      activeInput.id === 'warmupIfThenIn'
    );

    var nc = state.nightCurfew || {};
    var stageLow = String(nc.stage || '').toLowerCase();
    var isHardCurfew = !!(nc.isNightHardCurfew) || stageLow === 'hard_curfew';
    var isWindDown = stageLow === 'wind_down';
    if (document.body && document.body.classList) {
      document.body.classList.toggle('curfew-dark', isHardCurfew);
    }

    var curfewCard = document.getElementById('curfewSleepCard');
    var pagerBar = document.getElementById('sanctuaryPagerBar');
    var wheelStageSec = document.getElementById('wheelStageSection');
    var spotlightSec = document.getElementById('spotlightCard');
    var safeDockSec = document.getElementById('safeDockCard');
    if (curfewCard) curfewCard.classList.toggle('hidden', !isHardCurfew);
    if (pagerBar) pagerBar.classList.toggle('hidden', isHardCurfew);

    var cardKindNow = (state.card && state.card.kind) || 'wheel_ignite';
    var autoInteractionKinds = [
      'ai_landing_valve',
      'cognitive_warmup',
      'one_quiz_spark',
      'spaced_recall_audit',
      'verify_result_check',
      'day_journal_result',
      'one_thought_harvest',
      'gemini_plan_cobuild',
      'gemini_harvest_exec',
    ];
    if (cardKindNow !== lastAutoCardKind) {
      lastAutoCardKind = cardKindNow;
      if (autoInteractionKinds.indexOf(cardKindNow) >= 0) {
        activeSanctuaryPage = 1;
      }
    }

    var pageTabs = document.querySelectorAll('.sanctuary-page-tab');
    var activeTabEl = null;
    for (var pti = 0; pti < pageTabs.length; pti++) {
      var pIdx = parseInt(pageTabs[pti].getAttribute('data-page') || '0', 10);
      var isAct = pIdx === activeSanctuaryPage;
      pageTabs[pti].classList.toggle('active', isAct);
      if (isAct) activeTabEl = pageTabs[pti];
    }
    if (window.CompanionDS && pagerBar && activeTabEl) {
      requestAnimationFrame(function () { window.CompanionDS.syncSegmented(pagerBar, activeTabEl); });
    }
    if (pageJustChanged) {
      if (window.CompanionDS && window.CompanionDS.clearToast) window.CompanionDS.clearToast();
      var popEl = document.getElementById('sanMetaPopover');
      if (popEl) popEl.classList.add('hidden');
    }

    if (wheelStageSec) {
      wheelStageSec.classList.toggle('hidden', isHardCurfew || activeSanctuaryPage !== 0);
      if (pageJustChanged && activeSanctuaryPage === 0 && !isHardCurfew && window.CompanionDS) window.CompanionDS.triggerBlurSwap(wheelStageSec);
    }
    if (spotlightSec) {
      spotlightSec.classList.toggle('hidden', isHardCurfew || activeSanctuaryPage !== 1);
      if (pageJustChanged && activeSanctuaryPage === 1 && !isHardCurfew && window.CompanionDS) window.CompanionDS.triggerBlurSwap(spotlightSec);
    }
    if (safeDockSec) {
      safeDockSec.classList.toggle('hidden', isHardCurfew || activeSanctuaryPage !== 2);
      if (pageJustChanged && activeSanctuaryPage === 2 && !isHardCurfew && window.CompanionDS) window.CompanionDS.triggerBlurSwap(safeDockSec);
    }
    pageJustChanged = false;

    var curfewDesc = document.getElementById('curfewDesc');
    if (curfewDesc && isHardCurfew) {
      var hStr = nc.hardLockTime || '23:30';
      var wStr = nc.wakeTime || '06:30';
      curfewDesc.textContent = '已进入 ' + hStr + '~' + wStr + ' 深夜护眠硬锁：浏览器、刷题续命与未归类应用均已锁定，仅保留电话/闹钟/输入法，护眠关屏。';
    }

    var evo = state.evolutionSnapshot || {};
    var eb = state.energyBand || {};
    var bandPills = document.querySelectorAll('.energy-band-pill');
    for (var bpi = 0; bpi < bandPills.length; bpi++) {
      var bCode = bandPills[bpi].getAttribute('data-band');
      bandPills[bpi].classList.toggle('active', bCode === (eb.code || 'mid'));
    }

    var l0 = state.l0Recovery || {};
    var l0Btn = document.getElementById('l0RecoveryBtn');
    if (l0Btn) {
      if (l0.active) {
        var rmm = Math.floor((l0.remainingSec || 0) / 60);
        var rss = (l0.remainingSec || 0) % 60;
        l0Btn.textContent = '恢复 ' + rmm + ':' + (rss < 10 ? '0' + rss : rss);
        l0Btn.style.borderColor = '#166534';
        l0Btn.style.color = '#166534';
      } else {
        l0Btn.textContent = 'L0 恢复10m';
        l0Btn.style.borderColor = '';
        l0Btn.style.color = '';
      }
    }

    var bpSnap = state.pinnedBreakpoint || {};
    var bpLineEl = document.getElementById('pinnedBreakpointLine');
    if (bpLineEl && !typingInInput) {
      bpLineEl.textContent = '停点：' + (bpSnap.line || '先翻开手头第 1 页做 1 题');
    }
    var ps8 = state.personalState8 || {};
    var psStrip = document.getElementById('v263StateStrip');
    if (psStrip && ps8.activeTrack) {
      psStrip.textContent = (ps8.activeTrack || '主线') + ' · 精力 ' + (ps8.energyScore || 3) + '/5 · 薄弱 ' + (ps8.recentWeakness || '待评估') + ' · ' + (ps8.nextRecall || '待安排');
    }

    var baton = state.continuityBaton || null;
    var cadence = state.adaptiveCadence || null;
    var cpBar = document.getElementById('continuityPulseBar');
    var cpText = document.getElementById('continuityPulsePill');
    var cpApply = document.getElementById('continuityApplyBtn');
    var cpBreak = document.getElementById('continuityBreakBtn');
    var showPulse = !!(cadence && (cadence.tier === 'friction_choice' || (baton && baton.state === 'stale')));
    if (cpBar) cpBar.classList.toggle('hidden', !showPulse);
    if (showPulse) {
      if (cpText) {
        cpText.textContent = (cadence && cadence.tier === 'friction_choice')
          ? (cadence.badgeText || '防僵死二选一')
          : ((baton && baton.headline) || '10m 最小重启');
      }
      if (cpApply) {
        cpApply.textContent = '调至 ' + ((baton && baton.durationMin) || (cadence && cadence.suggestedMinutes) || 10) + 'm';
      }
      if (cpBreak) {
        cpBreak.classList.toggle('hidden', !(cadence && cadence.offerLegitBreakValve));
      }
    }

    var flexToggleBtn = document.getElementById('flexDrawerToggleBtn');
    var flexRem = evo.flexRemainingToday != null ? evo.flexRemainingToday : 2;
    if (flexToggleBtn) {
      flexToggleBtn.textContent = '缩半 / 换正事 (' + flexRem + '/2)';
    }
    var flexDownBtn = document.getElementById('flexDownscaleBtn');
    if (flexDownBtn) {
      flexDownBtn.textContent = '缩半破冰 (减时长不降真 · 余' + flexRem + ')';
    }

    var liveDot = document.getElementById('liveDot');
    var liveTxt = document.getElementById('livePillText');
    if (liveDot) liveDot.classList.toggle('online', !!state.liveConnected);
    if (liveTxt) liveTxt.textContent = state.liveLabel || (state.liveConnected ? 'Live 在线' : '伴航离线');

    var modeBadge = document.getElementById('modeBadge');
    if (modeBadge) {
      modeBadge.textContent = isHardCurfew ? '深夜硬锁' : (isWindDown ? ((nc.windDownTime || '22:30') + '收网') : (state.sanctuaryModeLabel || '柔和试做'));
    }

    var returnBtn = document.getElementById('returnCockpitBtn');
    if (returnBtn) returnBtn.classList.toggle('hidden', !!state.mandatoryTakeover);

    var pauseBtn = document.getElementById('trialPauseBtn');
    if (pauseBtn) {
      var tp = state.trialPauseStatus || {};
      if (state.mandatoryTakeover || state.sanctuaryMode === 'strict_portal') {
        pauseBtn.textContent = '严格收敛模式禁止暂停拦截';
      } else if (!tp.allowed) {
        pauseBtn.textContent = '暂停拦截受限：' + (tp.reason || '夜间或冷却期');
      } else {
        pauseBtn.textContent = '应急暂停生活工具 (10m · 答2题 · 余' + Math.max(0, (tp.maxPerDay || 2) - (tp.usedToday || 0)) + '/2)';
      }
    }

    var ss = state.systemSafety || {};
    var vMini = document.getElementById('verifAbilityMiniLine');
    if (vMini && ss.verificationStatsSummary) {
      vMini.textContent = '30天验收画像 · ' + ss.verificationStatsSummary;
    }
    var mtSum = document.getElementById('missionTunnelSummary');
    var activeTunnel = ss.missionChannelCode || 'open_study';
    if (mtSum) {
      mtSum.textContent = (activeTunnel === 'open_study')
        ? 'MISSION TUNNEL · 任务定向专道（当前：默认全学习白名单）'
        : ('MISSION TUNNEL · 已锁定「' + (ss.missionChannelLabel || activeTunnel) + '」' + (ss.missionRemainingMin ? ('余 ' + ss.missionRemainingMin + 'm') : ''));
    }
    ['open_study', 'job_hunt', 'exam_drill', 'deep_review'].forEach(function (code) {
      var btn = document.getElementById('tunnel_' + code);
      if (btn) btn.classList.toggle('active', activeTunnel === code);
    });
    var pProBtn = document.getElementById('persistentProactiveBtn');
    if (pProBtn) {
      var pOn = ss.persistentProactiveEnabled !== false;
      var pCnt = ss.proactiveTodayCount || 0;
      var uStk = ss.unansweredStreak || 0;
      pProBtn.textContent = pOn
        ? ('非休息时段永不冷却（持续主动）：开启中 · 今日已唤 ' + pCnt + ' 次 · 无上限(15m间隔)')
        : ('非休息时段永不冷却：已关闭（当前连略' + uStk + ' · 点此开启）');
    }
    var adminBtn = document.getElementById('deactivateAdminBtn');
    if (adminBtn) {
      adminBtn.textContent = ss.deviceAdminActive
        ? '一键解除防卸载（设备管理器激活中 -> 点此立刻停用）'
        : '防卸载已解除（设备管理器已停用 · 可随时正常卸载）';
    }
    var exemptBtn = document.getElementById('systemToolsExemptBtn');
    if (exemptBtn) {
      exemptBtn.textContent = (ss.systemToolsExempt !== false)
        ? '系统工具全免检模式：开启中（相机/扫码/设置零拦截）'
        : '系统工具全免检模式：已关闭（点此开启）';
    }
    var antiBtn = document.getElementById('antiUninstallToggleBtn');
    if (antiBtn) {
      antiBtn.textContent = ss.antiUninstallEnabled
        ? '防卸载保护开关：已开启（点此关闭）'
        : '防卸载保护开关：已关闭（可随时自由卸载）';
    }
    var armBtn = document.getElementById('armAllAntiBypassBtn');
    if (armBtn) {
      armBtn.textContent = ss.antiBypassAllArmed
        ? '🛡️ 防绕过双锁：已全副武装（防卸载 + Shizuku冻结）'
        : ('🛡️ 一键开启防绕过双锁（缺：' + (ss.antiBypassMissing || '防卸载/冻结') + '）');
    }
    var abPill = document.getElementById('antiBypassStatusPill');
    if (abPill) {
      if (ss.antiBypassAllArmed) {
        abPill.className = 'sheet-status-pill';
        abPill.textContent = '已全副武装';
      } else if (ss.halfArmedShizukuOffline) {
        abPill.className = 'sheet-status-pill warn';
        abPill.textContent = 'Shizuku 离线';
      } else {
        abPill.className = 'sheet-status-pill danger';
        abPill.textContent = '待武装';
      }
    }
    var shzBtn = document.getElementById('shizukuFreezeToggleBtn');
    if (shzBtn) {
      shzBtn.classList.toggle('active', !!ss.shizukuFreezeEnabled);
      shzBtn.textContent = ss.shizukuFreezeEnabled
        ? (ss.shizukuOnline === false ? 'Shizuku冻结:待唤醒' : 'Shizuku冻结:运行中')
        : 'Shizuku冻结:已关闭';
    }
    var camBtn = document.getElementById('strictVisionCameraBtn');
    if (camBtn) {
      camBtn.classList.toggle('primary-tint', !!ss.strictVisionCameraEnabled);
      camBtn.textContent = ss.strictVisionCameraEnabled
        ? ('📷 严格视觉 Live（摄像头必开）：开启中' + (state.liveConnected && ss.cameraOrScreenActive === false ? ' · 画面未开!' : ''))
        : '📷 严格视觉 Live（摄像头必开）：已关闭（点击开启）';
    }
    var relaxBtn = document.getElementById('emergencyRelaxBtn');
    if (relaxBtn) {
      var rMax = ss.emergencyRelaxMax || 2;
      var rRem = Math.max(0, rMax - (ss.emergencyRelaxUsedToday || 0));
      relaxBtn.textContent = '应急 1 分钟放松（仅静默弹窗 · 不解冻黑名单 · 今日余 ' + rRem + '/' + rMax + '）';
    }
    var phBtn = document.getElementById('openPlanningHubBtn');
    if (phBtn) {
      var hCnt = ss.unreadHighIntelCount || 0;
      phBtn.textContent = '📋 打开《统筹与情报清爽台》' + (hCnt > 0 ? ('（' + hCnt + ' 条高优消息待处理）') : '（微信聚合 + 10m呼叫攒 +1m）');
    }
    var mpBtn = document.getElementById('microPingToggleBtn');
    if (mpBtn) {
      var mpOn = ss.microPing10mEnabled !== false;
      var mpHr = ss.microPingHourlyCount || 0;
      mpBtn.textContent = mpOn
        ? ('💬 每 10m 主动呼叫攒时长：开启中（本小时 ' + mpHr + '/6m · 专注/Live静音）')
        : '💬 每 10m 主动呼叫攒时长：已关闭（点此开启）';
    }
    var mrSum = document.getElementById('morningRitualSummary');
    if (mrSum) {
      mrSum.textContent = 'MORNING RITUAL · 晨间元认知（' + (ss.morningRitualDeadline || '08:30') + ' 前 · ' + (ss.morningRitualDoneToday ? '今日已核销' : '待完成') + '）';
    }
    var mrBtn = document.getElementById('openMorningRitualBtn');
    if (mrBtn) {
      mrBtn.textContent = ss.morningRitualDoneToday
        ? '今日晨间元认知已完成（可重入复盘 / 改第 1 步）'
        : '打开晨间呼吸 + 纸笔手写计划验收 (+5m)';
    }
    [480, 510, 540].forEach(function (mVal) {
      var pill = document.getElementById('mrDeadline_' + mVal);
      if (pill) pill.classList.toggle('active', (ss.morningRitualDeadlineMin || 510) === mVal);
    });
    var scSum = document.getElementById('sleepCurfewSummary');
    if (scSum) {
      var hlTxt = nc.hardLockTime || '23:30';
      var wkTxt = nc.exemptFriSatNights !== false ? '周五/六晚豁免 · 周日晚起照常锁' : '每晚全部执行';
      scSum.textContent = 'SLEEP CURFEW · ' + hlTxt + ' 硬睡（' + wkTxt + (nc.isWeekendNightExemptNow ? ' · 今晚豁免中' : '') + '）';
    }
    var c2330 = document.getElementById('curfew_2330');
    var c2355 = document.getElementById('curfew_2355');
    var cWk = document.getElementById('curfew_friSat');
    if (c2330) c2330.classList.toggle('active', (nc.hardLockMinuteOfDay || 1410) <= 1415);
    if (c2355) c2355.classList.toggle('active', (nc.hardLockMinuteOfDay || 1410) > 1415);
    if (cWk) {
      var wkOn = nc.exemptFriSatNights !== false;
      cWk.classList.toggle('active', wkOn);
      cWk.textContent = wkOn ? '周五六晚豁免:开' : '周五六晚豁免:关';
    }
    var dAutoBtn = document.getElementById('dailyAutostartRefreshBtn');
    if (dAutoBtn) {
      dAutoBtn.textContent = ss.dailyAutostartRefreshedToday
        ? ('今日自启动与守护已刷新 · 点此再次强制重刷')
        : '立即刷新每日自启动与后台保活（今日未刷）';
    }

    renderPriorityBanner();

    var anchorEl = document.getElementById('focusAnchorLabel');
    if (anchorEl) anchorEl.textContent = state.focusAnchor12 || '此刻焦点';

    var card = state.card || {};
    var collapseWheelForDeepMode = (card.kind === 'cognitive_warmup' || card.kind === 'ai_landing_valve') && !wheelUserExpandedOverride;
    var wheelExpandedBody = document.getElementById('wheelExpandedBody');
    var collapseWheelBtn = document.getElementById('collapseWheelBtn');
    if (wheelExpandedBody) wheelExpandedBody.classList.toggle('hidden', collapseWheelForDeepMode);
    if (collapseWheelBtn) collapseWheelBtn.classList.toggle('hidden', !collapseWheelForDeepMode);

    var modeTag = document.getElementById('wheelModeTag');
    var digitsEl = document.getElementById('wheelDigits');
    var subHintEl = document.getElementById('wheelSubHint');
    if (state.microBlockRemainingSec > 0) {
      var mm = Math.floor(state.microBlockRemainingSec / 60);
      var ss = state.microBlockRemainingSec % 60;
      if (modeTag) modeTag.textContent = '专注计时运转中';
      if (digitsEl) digitsEl.innerHTML = (mm < 10 ? '0' + mm : mm) + ':' + (ss < 10 ? '0' + ss : ss);
      if (subHintEl) subHintEl.textContent = '点圆心直进硬验收台';
    } else {
      if (modeTag) modeTag.textContent = state.mandatoryTakeover ? '点此立即开跑解锁' : '点此直接开转';
      if (digitsEl) digitsEl.innerHTML = state.selectedMinutes + '<span class="unit">m</span>';
      if (subHintEl) subHintEl.textContent = '点圆心立即开跑 ' + state.selectedMinutes + ' 分钟';
      var tkQuick = document.getElementById('takeoverQuickBtn');
      if (tkQuick) tkQuick.textContent = '立即转动 ' + state.selectedMinutes + 'm 开跑';
    }

    var presets = document.querySelectorAll('.preset-chip');
    for (var i = 0; i < presets.length; i++) {
      var p = presets[i];
      var m = parseInt(p.getAttribute('data-min') || '0', 10);
      p.classList.toggle('active', m === state.selectedMinutes);
    }

    var curKindForCta = (card && card.kind) || 'wheel_ignite';
    var ctaSyncEl = document.getElementById('primaryActionBtn');
    if (ctaSyncEl && state.microBlockRemainingSec <= 0 &&
        (curKindForCta === 'wheel_ignite' || curKindForCta === 'low_resistance_reset')) {
      ctaSyncEl.textContent = '转动开跑 ' + state.selectedMinutes + 'm';
    }

    renderToolDrawer(card.kind || '');

    var tgSigObj = state.thinkingGym || {};
    var bpUi = tgSigObj.backpressure || {};
    var cardSig = [
      card.kind || '',
      card.title || '',
      card.subtitle || '',
      (card.quizChoices || []).join('|'),
      (state.openSlices || []).map(function (x) { return x.id + ':' + x.title; }).join(','),
      (state.realTasks || []).length,
      JSON.stringify(state.latches || {}),
      JSON.stringify(state.fourBuckets || {}),
      (state.horizonEdit && state.horizonEdit.weekOneThing) || '',
      (state.journal && state.journal.summaryLine) || '',
      (state.pendingHarvest && state.pendingHarvest.summary) || '',
      (tgSigObj.drill && tgSigObj.drill.id) || '',
      (tgSigObj.activeSkillCode || ''),
      String(!!tgSigObj.scaffoldMode) + ':' + String(!!tgSigObj.awaitingFreshVariant),
      String(bpUi.stageLevel || 0) + ':' + String(!!bpUi.collapseTypingToBinaryVoice) + ':' + String(!!bpUi.showGeminiLiveRescueBtn),
      String(forceShowThinkingTyping),
      String(pingPongBeat),
      pingPongChoiceWrongNote || '',
      String(warmupChosenIdx),
      (tgSigObj.counterfactual && tgSigObj.counterfactual.followUpQuestion) || '',
      (lastThinkingVerdict && lastThinkingVerdict.headline) || '',
      String((state.aiValve && state.aiValve.due) || false) + ':' + String((state.aiValve && state.aiValve.streakMin) || 0),
    ].join('::');

    if (cardSig !== lastRenderedCardSig) {
      lastRenderedCardSig = cardSig;
      var badgeEl = document.getElementById('cardBadge');
      var titleEl = document.getElementById('cardTitle');
      var subEl = document.getElementById('cardSubtitle');
      var btnEl = document.getElementById('primaryActionBtn');
      if (badgeEl) {
        badgeEl.textContent = card.badge || '转动时之轮';
        badgeEl.style.background = card.colorHex || '#254EDB';
      }
      if (titleEl) titleEl.textContent = card.title || '';
      if (subEl) {
        subEl.textContent = card.subtitle || '';
        subEl.classList.toggle('quiz-scroll', card.kind === 'one_quiz_spark' || card.kind === 'spaced_recall_audit' || card.kind === 'cognitive_warmup');
      }
      if (btnEl) btnEl.textContent = card.primaryActionLabel || ('转动开跑 ' + state.selectedMinutes + 'm');

      var quizBox = document.getElementById('quizBox');
      if (quizBox) {
        var isQuizCard = card.kind === 'one_quiz_spark' || card.kind === 'spaced_recall_audit';
        if (isQuizCard && Array.isArray(card.quizChoices) && card.quizChoices.length > 0) {
          quizBox.classList.remove('hidden');
          quizBox.innerHTML = '';
          card.quizChoices.forEach(function (choice, idx) {
            var b = document.createElement('button');
            b.type = 'button';
            b.className = 'quiz-choice';
            b.textContent = String.fromCharCode(65 + idx) + '. ' + choice;
            b.onclick = function () {
              var ok = idx === card.quizCorrectIndex;
              b.className = 'quiz-choice ' + (ok ? 'correct' : 'wrong');
              if (card.kind === 'spaced_recall_audit') {
                if (bridge() && bridge().recordSpacedRecallAnswer) {
                  bridge().recordSpacedRecallAnswer(state.dueSpacedRecallId || '', ok);
                }
                showToast(ok ? '2h 回马枪复核过关！+2m 余额' : (card.quizExplain ? '已记错待复考 · ' + card.quizExplain : '未答出：30 分钟后再次复核'));
                if (ok) quizSolved = true;
              } else {
                if (ok) {
                  quizSolved = true;
                  showToast('答对了！点下方按钮直接开转 ' + state.selectedMinutes + 'm');
                } else {
                  showToast(card.quizExplain ? '解析：' + card.quizExplain : '再仔细看下题干选项');
                }
                if (bridge() && bridge().recordQuizAnswer) bridge().recordQuizAnswer(ok);
              }
            };
            quizBox.appendChild(b);
          });
        } else {
          quizBox.classList.add('hidden');
        }
      }

      var thoughtBox = document.getElementById('thoughtBox');
      if (thoughtBox && !typingInInput) {
        thoughtBox.classList.toggle('hidden', card.kind !== 'one_thought_harvest');
      }

      renderModuleCustomBody(card);
    }

    var bankStat = document.getElementById('bankStatText');
    if (bankStat) {
      bankStat.textContent = (evo.floorKept ? '地板已亮' : '地板待亮') + ' · 连' + (evo.streakDays || 0) + '天 · ' + (state.todayCompletedSlices || 0) + '/' + (state.dailyTargetSlots || 20) + ' 槽';
    }

    var kpiCard = document.getElementById('dailyKpiBentoCard');
    var kpiData = state.dailyKpi || {};
    if (kpiCard) {
      var isPage0 = (activeSanctuaryPage === 0) && !isHardCurfew;
      kpiCard.classList.toggle('hidden', !isPage0);
      if (isPage0) {
        var rSent = kpiData.resumesSent || 0;
        var rTgt = kpiData.resumesTarget || 5;
        var sMin = kpiData.studyMin || 0;
        var sTgt = kpiData.studyTargetMin || 120;
        var qCnt = kpiData.questionsSolved || 0;
        var qTgt = kpiData.questionsTarget || 30;
        var lMin = kpiData.liveMin || 0;
        var lTgt = kpiData.liveTargetMin || 60;
        var pctEl = document.getElementById('kpiOverallPctPill');
        if (pctEl) pctEl.textContent = (kpiData.scorePct || 0) + '% 达成';
        var rVal = document.getElementById('kpiResumesVal');
        if (rVal) rVal.innerHTML = rSent + ' <small>/' + rTgt + '份</small>';
        var sVal = document.getElementById('kpiStudyVal');
        if (sVal) sVal.innerHTML = sMin + ' <small>/' + sTgt + 'm</small>';
        var qVal = document.getElementById('kpiQuestionsVal');
        if (qVal) qVal.innerHTML = qCnt + ' <small>/' + qTgt + '题</small>';
        var lVal = document.getElementById('kpiLiveVal');
        if (lVal) lVal.innerHTML = lMin + ' <small>/' + lTgt + 'm</small>';
        var setW = function (id, val, tgt) {
          var bar = document.getElementById(id);
          if (bar) bar.style.width = Math.max(0, Math.min(100, Math.round(((val || 0) / Math.max(1, tgt || 1)) * 100))) + '%';
        };
        setW('kpiResumesBar', rSent, rTgt);
        setW('kpiStudyBar', sMin, sTgt);
        setW('kpiQuestionsBar', qCnt, qTgt);
        setW('kpiLiveBar', lMin, lTgt);
      }
    }

    var t2 = state.tier2Budget || {};
    var quietFooter = document.getElementById('quietFooterLine');
    if (quietFooter) {
      quietFooter.textContent = '思维独立 ' + (evo.independentPassRatePct || 0) + '% · 行动规则 ' + (evo.ifThenRuleCount || 0) + ' 条 · 刚需放行 ' + (t2.usedToday || 0) + '/' + (t2.maxPerDay || 4) + ' · 放风 ' + (state.breakBankMin || 0) + 'm';
    }

    var appsSig = (state.safeApps || []).map(function (x) { return (x.pkg || '') + ':' + (x.label || ''); }).join('|');
    if (appsSig !== lastAppsSig) {
      lastAppsSig = appsSig;
      var grid = document.getElementById('safeAppGrid');
      if (grid) {
        grid.innerHTML = '';
        (state.safeApps || []).forEach(function (item) {
          var tile = document.createElement('button');
          tile.type = 'button';
          tile.className = 'app-tile';
          tile.innerHTML = '<span class="app-tile-name">' + escapeHtml(item.label) + '</span><span class="app-tile-tag">' + escapeHtml(item.tag || '直通') + '</span>';
          tile.onclick = function () {
            if (bridge() && bridge().launchSafeApp) bridge().launchSafeApp(item.pkg || '');
          };
          grid.appendChild(tile);
        });
      }
    }

    scheduleDraw();
  }

  window.onOpenMoreSheet = function () {
    var modal = document.getElementById('moreSheetModal');
    if (modal) modal.classList.remove('hidden');
  };
  window.closeMoreSheet = function () {
    var modal = document.getElementById('moreSheetModal');
    if (modal) modal.classList.add('hidden');
  };
  window.onBackdropCloseMore = function (ev) {
    if (ev && ev.target && ev.target.id === 'moreSheetModal') window.closeMoreSheet();
  };

  window.onLogDailyKpi = function (kind, delta) {
    if (bridge() && bridge().logDailyKpiFromSanctuary) {
      bridge().logDailyKpiFromSanctuary(kind, delta || 1);
    }
  };

  var orbHoldTimer = 0;
  var orbRadialOpen = false;
  var orbRadialPicked = '';
  var orbStartX = 0;
  var orbStartY = 0;
  var orbSuppressNextClick = false;

  var ORB_ARC_SATELLITES = [
    { id: 'ai_interrogate', label: 'AI质询', deg: -175, radius: 112 },
    { id: 'live', label: 'Live伴航', deg: -152, radius: 122 },
    { id: 'planning_hub', label: '统筹情报', deg: -129, radius: 126 },
    { id: 'scouting', label: '脉冲侦察', deg: -106, radius: 122 },
    { id: 'pc_sync', label: '同步电脑', deg: -84, radius: 112 },
  ];

  function triggerOrbSatellite(satId) {
    if (satId === 'ai_interrogate') {
      window.onLaunchAiCoachFromOrb(true, '');
    } else if (satId === 'live') {
      if (typeof window.onTapLivePill === 'function') window.onTapLivePill();
    } else if (satId === 'planning_hub') {
      window.onOpenPlanningHub();
    } else if (satId === 'scouting') {
      if (bridge() && bridge().openScoutingPulseSheet) bridge().openScoutingPulseSheet();
      else showToast('请在 Android 实机打开脉冲侦察通行证');
    } else if (satId === 'pc_sync') {
      if (typeof window.onSyncPcHubNow === 'function') window.onSyncPcHubNow();
    }
  }

  window.onOpenQuickPlayPassSheet = function () {
    if (bridge() && bridge().openQuickPlayPassSheet) bridge().openQuickPlayPassSheet();
    else showToast('请在 Android 实机领取 10m 正当放风短票');
  };

  window.onApplyContinuityBaton = function () {
    var b = state.continuityBaton || {};
    var c = state.adaptiveCadence || {};
    var mins = Number(b.durationMin || c.suggestedMinutes || 10);
    if (mins < 10) mins = 10;
    if (mins > 25) mins = 25;
    if (typeof window.selectWheelMinutes === 'function') window.selectWheelMinutes(mins, true);
    var anchorEl = document.getElementById('focusAnchorLabel');
    if (anchorEl && b.batonTitle) anchorEl.textContent = b.batonTitle;
    showToast('已把表盘调到 ' + mins + 'm 接续棒，点圆心开跑');
  };

  window.onToggleSheetGroup = function (sgId) {
    var groups = document.querySelectorAll('.sheet-acc');
    for (var i = 0; i < groups.length; i++) {
      if (groups[i].getAttribute('data-sg') === sgId) {
        groups[i].classList.toggle('expanded');
      } else {
        groups[i].classList.remove('expanded');
      }
    }
    try { if (navigator.vibrate) navigator.vibrate(10); } catch (e) {}
  };

  function closeOrbRadialArc() {
    var arc = document.getElementById('orbRadialArc');
    if (arc) {
      arc.classList.add('hidden');
      arc.innerHTML = '';
    }
    orbRadialOpen = false;
    orbRadialPicked = '';
  }

  function highlightOrbSatellite(cx, cy) {
    var arc = document.getElementById('orbRadialArc');
    if (!arc) return;
    var nodes = arc.querySelectorAll('.orb-sat-node');
    var best = null;
    var bestDist = 66;
    for (var i = 0; i < nodes.length; i++) {
      var n = nodes[i];
      n.classList.remove('magnetic');
      var r = n.getBoundingClientRect();
      var d = Math.hypot(cx - (r.left + r.width / 2), cy - (r.top + r.height / 2));
      if (d < bestDist) {
        bestDist = d;
        best = n;
      }
    }
    var hintEl = document.getElementById('orbRadialHint');
    if (best) {
      var nextId = best.getAttribute('data-sat') || '';
      if (nextId && nextId !== orbRadialPicked) {
        try { if (navigator.vibrate) navigator.vibrate(10); } catch (_) {}
      }
      best.classList.add('magnetic');
      orbRadialPicked = nextId;
      if (hintEl) hintEl.textContent = '松手直达 · ' + (best.textContent || '');
    } else {
      orbRadialPicked = '';
      if (hintEl) hintEl.textContent = '滑向卫星松手直达 · 轻点空白收起';
    }
  }

  function openOrbRadialArc() {
    var arc = document.getElementById('orbRadialArc');
    if (!arc) return;
    arc.innerHTML = '';
    var hint = document.createElement('div');
    hint.id = 'orbRadialHint';
    hint.className = 'orb-radial-hint';
    hint.textContent = '滑向卫星松手直达 · 轻点空白收起';
    arc.appendChild(hint);
    ORB_ARC_SATELLITES.forEach(function (sat, i) {
      var rad = (sat.deg * Math.PI) / 180;
      var ox = Math.round(Math.cos(rad) * sat.radius);
      var oy = Math.round(Math.sin(rad) * sat.radius);
      var b = document.createElement('button');
      b.type = 'button';
      b.className = 'orb-sat-node';
      b.style.setProperty('--i', String(i));
      b.style.setProperty('--ox', ox + 'px');
      b.style.setProperty('--oy', oy + 'px');
      b.setAttribute('data-sat', sat.id);
      b.textContent = sat.label;
      b.addEventListener('click', function (ev) {
        ev.stopPropagation();
        closeOrbRadialArc();
        triggerOrbSatellite(sat.id);
      });
      arc.appendChild(b);
    });
    arc.classList.remove('hidden');
    orbRadialOpen = true;
    orbSuppressNextClick = true;
  }

  if (typeof document !== 'undefined') {
    var orbBtnEl = document.getElementById('commandOrbBtn');
    var orbArcEl = document.getElementById('orbRadialArc');
    if (orbArcEl) {
      orbArcEl.addEventListener('click', function (ev) {
        if (ev.target === orbArcEl) closeOrbRadialArc();
      });
    }
    if (orbBtnEl) {
      orbBtnEl.addEventListener('touchstart', function (ev) {
        if (!ev.touches || !ev.touches.length) return;
        orbStartX = ev.touches[0].clientX;
        orbStartY = ev.touches[0].clientY;
        orbSuppressNextClick = false;
        if (orbHoldTimer) clearTimeout(orbHoldTimer);
        orbHoldTimer = setTimeout(function () {
          openOrbRadialArc();
        }, 220);
      }, { passive: true });
      orbBtnEl.addEventListener('touchmove', function (ev) {
        if (!ev.touches || !ev.touches.length) return;
        var tx = ev.touches[0].clientX;
        var ty = ev.touches[0].clientY;
        if (!orbRadialOpen && Math.hypot(tx - orbStartX, ty - orbStartY) > 14) {
          if (orbHoldTimer) clearTimeout(orbHoldTimer);
          openOrbRadialArc();
        }
        if (orbRadialOpen) {
          ev.preventDefault();
          highlightOrbSatellite(tx, ty);
        }
      }, { passive: false });
      orbBtnEl.addEventListener('touchend', function () {
        if (orbHoldTimer) clearTimeout(orbHoldTimer);
        if (orbRadialOpen && orbRadialPicked) {
          var picked = orbRadialPicked;
          closeOrbRadialArc();
          triggerOrbSatellite(picked);
        }
      });
    }
  }

  window.onOpenCommandOrb = function () {
    if (orbSuppressNextClick) {
      orbSuppressNextClick = false;
      return;
    }
    var modal = document.getElementById('commandOrbModal');
    if (modal) modal.classList.remove('hidden');
  };
  window.closeCommandOrb = function () {
    var modal = document.getElementById('commandOrbModal');
    if (modal) modal.classList.add('hidden');
  };
  window.onBackdropCloseCommandOrb = function (ev) {
    if (ev && ev.target && ev.target.id === 'commandOrbModal') window.closeCommandOrb();
  };
  window.onLaunchAiCoachFromOrb = function (proactive, promptText) {
    if (bridge() && bridge().openAiCoachStudio) {
      bridge().openAiCoachStudio(!!proactive, promptText || '');
    }
  };
  window.onSendQuickToCoachFromOrb = function () {
    var inp = document.getElementById('orbQuickPromptIn');
    var txt = inp ? String(inp.value || '').trim() : '';
    if (!txt) {
      showToast('写 1 句想问参谋或当前卡住的事');
      return;
    }
    if (inp) inp.value = '';
    window.closeCommandOrb();
    window.onLaunchAiCoachFromOrb(false, txt);
  };

  window.onSaveTomorrowFromCurfew = function () {
    var inp = document.getElementById('curfewTomorrowIn');
    var text = inp ? String(inp.value || '').trim() : '';
    if (text.length < 3) {
      showToast('先写一句明早坐在桌前的第 1 步物理动作');
      return;
    }
    if (bridge() && bridge().saveTomorrowFromCurfew) {
      bridge().saveTomorrowFromCurfew(text);
    }
    showToast('已钉死明早第 1 步，晚安好梦');
  };

  window.onSendGeminiSkill = function (code) {
    if (bridge() && bridge().sendGeminiSkill) bridge().sendGeminiSkill(code);
  };
  window.onQuickAddBrick = function (brickId) {
    if (bridge() && bridge().notifyUserInteraction) bridge().notifyUserInteraction();
    if (bridge() && bridge().quickAddBrick) bridge().quickAddBrick(brickId);
  };
  if (typeof document !== 'undefined' && document.addEventListener) {
    document.addEventListener('touchstart', function () {
      if (bridge() && bridge().notifyUserInteraction) bridge().notifyUserInteraction();
    });
    document.addEventListener('click', function () {
      if (bridge() && bridge().notifyUserInteraction) bridge().notifyUserInteraction();
    });
  }

  function openSwitchConfirm(actionObj) {
    pendingSwitchAction = actionObj;
    var modal = document.getElementById('switchConfirmModal');
    var hintEl = document.getElementById('switchConfirmHint');
    var enqBtn = document.getElementById('switchConfirmEnqueueBtn');
    if (hintEl) {
      var mm = Math.floor((state.microBlockRemainingSec || 0) / 60);
      var ss = (state.microBlockRemainingSec || 0) % 60;
      hintEl.textContent = '当前正在运转「' + (state.focusAnchor12 || '专注切片') + '」（余 ' + mm + '分' + ss + '秒），确认切换或排到下一块？';
    }
    if (enqBtn) enqBtn.classList.toggle('hidden', !(actionObj && actionObj.type === 'slice'));
    if (modal) modal.classList.remove('hidden');
  }
  window.closeSwitchConfirm = function () {
    pendingSwitchAction = null;
    var modal = document.getElementById('switchConfirmModal');
    if (modal) modal.classList.add('hidden');
  };
  window.confirmSwitchEnqueue = function () {
    var act = pendingSwitchAction;
    window.closeSwitchConfirm();
    if (act && act.type === 'slice' && bridge() && bridge().enqueueSliceNext) {
      bridge().enqueueSliceNext(act.sliceId);
    }
  };
  window.confirmSwitchOverwrite = function () {
    var act = pendingSwitchAction;
    window.closeSwitchConfirm();
    if (!act || !bridge()) return;
    if (act.type === 'slice' && bridge().quickStartSlice) {
      bridge().quickStartSlice(act.sliceId);
    } else if (act.type === 'card' && bridge().executeSpotlightAction) {
      bridge().executeSpotlightAction(act.kind, act.minutes, act.noteText);
    }
  };

  window.onTapWheelCenter = function () {
    if (state.microBlockRemainingSec > 0) {
      if (bridge() && bridge().openVerifyScreen) bridge().openVerifyScreen();
      return;
    }
    var mins = state.selectedMinutes || 10;
    if (bridge() && bridge().quickReleaseTakeover) {
      bridge().quickReleaseTakeover(mins);
    } else if (bridge() && bridge().executeSpotlightAction) {
      bridge().executeSpotlightAction('wheel_ignite', mins, '');
    }
  };
  window.onQuickReleaseTakeover = function () {
    var mins = state.selectedMinutes || 10;
    if (bridge() && bridge().quickReleaseTakeover) {
      bridge().quickReleaseTakeover(mins);
    } else if (bridge() && bridge().executeSpotlightAction) {
      bridge().executeSpotlightAction('wheel_ignite', mins, '');
    }
  };
  window.onOpenQuizStudioFromSanctuary = function () {
    if (bridge() && bridge().openQuizStudioFromSanctuary) bridge().openQuizStudioFromSanctuary();
    else window.onPickDrawerCard('one_quiz_spark');
  };
  window.onOpenQuizSprintVerify = function (cnt) {
    var target = parseInt(cnt || '6', 10) || 6;
    if (bridge() && bridge().openQuizSprintVerify) bridge().openQuizSprintVerify(target);
    else window.onPickDrawerCard('one_quiz_spark');
  };
  window.onOpenStepPlanBuilder = function () {
    if (bridge() && bridge().openStepPlanBuilder) bridge().openStepPlanBuilder();
    else window.onPickDrawerCard('horizon_edit');
  };
  window.onOpenPlanningHub = function () {
    if (bridge() && bridge().openPlanningIntelHub) bridge().openPlanningIntelHub();
  };
  window.onToggleMicroPing10m = function () {
    if (bridge() && bridge().toggleMicroPing10m) bridge().toggleMicroPing10m();
  };
  window.onPauseAllGuard30m = function () {
    if (bridge() && bridge().pauseAllGuardFor30m) bridge().pauseAllGuardFor30m();
  };
  window.onDeactivateDeviceAdminNow = function () {
    if (bridge() && bridge().deactivateDeviceAdminNow) bridge().deactivateDeviceAdminNow();
  };
  window.onEmergencyUnfreezeAllNow = function () {
    if (bridge() && bridge().emergencyUnfreezeAllNow) bridge().emergencyUnfreezeAllNow();
  };
  window.onToggleSystemToolsExempt = function () {
    if (bridge() && bridge().toggleSystemToolsExempt) bridge().toggleSystemToolsExempt();
  };
  window.onSetMissionTunnel = function (code, mins) {
    if (bridge() && bridge().openMissionTunnelPreset) {
      bridge().openMissionTunnelPreset(code, mins || 25);
    }
  };
  window.onTogglePersistentProactive = function () {
    if (bridge() && bridge().togglePersistentProactive) bridge().togglePersistentProactive();
  };
  window.onReviveBackgroundMonitorsNow = function () {
    if (bridge() && bridge().reviveBackgroundMonitorsNow) bridge().reviveBackgroundMonitorsNow();
  };
  window.onResetProactiveStreakNow = function () {
    if (bridge() && bridge().resetProactiveStreakAndWakeNow) bridge().resetProactiveStreakAndWakeNow();
  };
  window.onToggleAntiUninstallGuard = function () {
    if (bridge() && bridge().toggleAntiUninstallGuard) bridge().toggleAntiUninstallGuard();
  };
  window.onArmAllAntiBypassShieldsNow = function () {
    if (bridge() && bridge().armAllAntiBypassShieldsNow) bridge().armAllAntiBypassShieldsNow();
  };
  window.onToggleShizukuFreezeGuard = function () {
    if (bridge() && bridge().toggleShizukuFreezeGuard) bridge().toggleShizukuFreezeGuard();
  };
  window.onOpenMorningRitual = function () {
    if (bridge() && bridge().openMorningMetacognitionRitual) bridge().openMorningMetacognitionRitual();
  };
  window.onSetMorningDeadline = function (minOfDay) {
    if (bridge() && bridge().setMorningRitualDeadline) bridge().setMorningRitualDeadline(minOfDay);
  };
  window.onSetSleepCurfew = function (hardLockMin, exemptOpt) {
    var nc = state.nightCurfew || {};
    var ex = exemptOpt === null || exemptOpt === undefined ? (nc.exemptFriSatNights !== false) : !!exemptOpt;
    if (bridge() && bridge().setSleepCurfewPreset) bridge().setSleepCurfewPreset(hardLockMin, ex);
  };
  window.onToggleWeekendExempt = function () {
    var nc = state.nightCurfew || {};
    var hl = nc.hardLockMinuteOfDay || 1410;
    var nextEx = !(nc.exemptFriSatNights !== false);
    if (bridge() && bridge().setSleepCurfewPreset) bridge().setSleepCurfewPreset(hl, nextEx);
  };
  window.onRefreshDailyAutostartNow = function () {
    if (bridge() && bridge().refreshDailyAutostartNow) bridge().refreshDailyAutostartNow();
  };
  window.onOpenOemAutostartSettings = function () {
    if (bridge() && bridge().openOemAutostartSettings) bridge().openOemAutostartSettings();
  };
  window.onToggleStrictVisionCamera = function () {
    if (bridge() && bridge().toggleStrictVisionCameraMode) bridge().toggleStrictVisionCameraMode();
  };
  window.onOpenShizukuAppNow = function () {
    if (bridge() && bridge().openShizukuAppNow) bridge().openShizukuAppNow();
  };
  window.onQuickPlanCobuildFromTakeover = function () {
    if (bridge() && bridge().executeSpotlightAction) {
      bridge().executeSpotlightAction('gemini_plan_cobuild', state.selectedMinutes || 15, '');
    }
  };
  window.onQuickStartSlice = function (sliceId) {
    if (state.microBlockRemainingSec > 0) {
      openSwitchConfirm({ type: 'slice', sliceId: sliceId });
      return;
    }
    if (bridge() && bridge().quickStartSlice) bridge().quickStartSlice(sliceId);
  };
  window.onQuickDownscaleSlice = function (sliceId) {
    if (bridge() && bridge().quickDownscaleSlice) bridge().quickDownscaleSlice(sliceId);
  };
  window.onStartSliceWithProof = function (sliceId) {
    var el = document.getElementById('sliceProof_' + sliceId);
    var spec = el ? String(el.value || '').trim() : '';
    if (bridge() && bridge().validateAndStartSliceWithProof) {
      bridge().validateAndStartSliceWithProof(sliceId, spec);
    } else if (bridge() && bridge().quickStartSlice) {
      bridge().quickStartSlice(sliceId);
    }
  };
  window.onCompleteRealTaskQuick = function (taskId) {
    var evEl = document.getElementById('realEvIn_' + taskId);
    var evText = evEl ? String(evEl.value || '').trim() : '';
    if (bridge() && bridge().completeRealTaskWithEvidence) {
      bridge().completeRealTaskWithEvidence(taskId, evText);
    } else if (bridge() && bridge().completeRealTaskQuick) {
      bridge().completeRealTaskQuick(taskId);
    }
  };
  window.onSetEnergyBand = function (code) {
    userPickedMinutes = 0;
    if (bridge() && bridge().setEnergyBand) bridge().setEnergyBand(code);
  };
  window.onActivateL0Recovery = function () {
    userPickedMinutes = 0;
    if (bridge() && bridge().activateL0Recovery) bridge().activateL0Recovery();
  };
  window.onToggleBreakpointEdit = function () {
    bpEditorOpen = !bpEditorOpen;
    var row = document.getElementById('bpEditorRow');
    if (row) row.classList.toggle('hidden', !bpEditorOpen);
  };
  window.onSavePinnedBreakpoint = function () {
    var locEl = document.getElementById('bpLocIn');
    var actEl = document.getElementById('bpActIn');
    var loc = locEl ? String(locEl.value || '').trim() : '';
    var act = actEl ? String(actEl.value || '').trim() : '';
    if (bridge() && bridge().savePinnedBreakpoint) bridge().savePinnedBreakpoint(loc, act);
    bpEditorOpen = false;
    var row = document.getElementById('bpEditorRow');
    if (row) row.classList.add('hidden');
  };
  window.onApplyFlexDownscale = function () {
    userPickedMinutes = 0;
    if (bridge() && bridge().applyFlexDownscale) bridge().applyFlexDownscale();
  };
  window.onApplyFlexLateralPivot = function (explicitTarget) {
    var sel = document.getElementById('flexPivotSelect');
    var targetCode = explicitTarget ? String(explicitTarget) : (sel ? String(sel.value || 'thinking_gym') : 'thinking_gym');
    if (bridge() && bridge().applyFlexLateralPivot) bridge().applyFlexLateralPivot(targetCode);
  };
  window.onFireChiefOfStaffReplan = function () {
    if (bridge() && bridge().fireChiefOfStaffReplan) bridge().fireChiefOfStaffReplan();
  };
  window.onThinkingPasteAttempt = function (ev) {
    thinkingPasteFlag = true;
    if (ev && ev.preventDefault) ev.preventDefault();
    if (bridge() && bridge().markThinkingPasteDetected) bridge().markThinkingPasteDetected();
    showToast('禁止粘贴！请用自己的话写出思考');
    return false;
  };
  window.onStartVoiceFor = function (fieldId) {
    if (bridge() && bridge().startSanctuaryVoiceInput) bridge().startSanctuaryVoiceInput(fieldId);
  };
  window.onSanctuaryVoiceText = function (fieldId, spokenText) {
    var el = document.getElementById(fieldId);
    if (!el) return;
    el.classList.remove('hidden');
    var cur = String(el.value || '').trim();
    el.value = cur ? (cur + '，' + spokenText) : spokenText;
    showToast('语音已填入：' + spokenText.slice(0, 18));
  };
  window.onRevealThinkingTyping = function () {
    forceShowThinkingTyping = true;
    lastRenderedCardSig = '';
    renderDom();
  };
  window.onCompleteScaffoldChoice = function (idx) {
    if (bridge() && bridge().completeScaffoldAndLoadVariant) {
      bridge().completeScaffoldAndLoadVariant(idx);
    }
  };
  window.onThinkingDrillVerdict = function (v) {
    lastThinkingVerdict = v;
    if (v && v.headline) showToast(v.headline);
    if (v && v.category === 'INDEPENDENT_PASS') {
      warmupChosenIdx = -1;
      forceShowThinkingTyping = false;
      thinkingPasteFlag = false;
    }
    lastRenderedCardSig = '';
    renderDom();
  };
  window.onExtendAiValve15m = function () {
    if (bridge() && bridge().extendAiValve15m) bridge().extendAiValve15m();
  };
  window.onPickEnergy = function (sc) {
    selectedEnergy = sc;
    var row = document.querySelectorAll('.energy-btn');
    for (var i = 0; i < row.length; i++) {
      row[i].classList.toggle('active', (i + 1) === sc);
    }
  };
  window.onSaveHorizonQuick = function () {
    var wEl = document.getElementById('sanHzWeekOne');
    var dEl = document.getElementById('sanHzDayNote');
    var bEl = document.getElementById('sanHzBp');
    var payload = {
      weekOneThing: wEl ? String(wEl.value || '').trim() : '',
      todayPlanNote: dEl ? String(dEl.value || '').trim() : '',
      breakpoint10s: bEl ? String(bEl.value || '').trim() : '',
    };
    if (bridge() && bridge().saveHorizonQuickEdit) {
      bridge().saveHorizonQuickEdit(JSON.stringify(payload));
    }
  };
  window.onSaveJournalQuick = function () {
    var sEl = document.getElementById('sanJrSummary');
    var tEl = document.getElementById('sanJrTomorrow');
    if (bridge() && bridge().saveDayJournalQuick) {
      bridge().saveDayJournalQuick(
        selectedEnergy || 3,
        sEl ? String(sEl.value || '').trim() : '',
        tEl ? String(tEl.value || '').trim() : '',
      );
    }
  };

  window.selectWheelMinutes = function (mins, fromUser, silentToast) {
    var next = Math.max(5, Math.min(30, parseInt(mins, 10) || 10));
    if (next !== lastSnappedMin) {
      lastSnappedMin = next;
      if (bridge() && bridge().hapticTick) bridge().hapticTick();
    }
    if (fromUser !== false) {
      userPickedMinutes = next;
    }
    state.selectedMinutes = next;
    renderDom();
    if (fromUser !== false && !silentToast && state.microBlockRemainingSec <= 0) {
      showToast('已选定 ' + next + ' 分钟 · 点圆心开跑');
    }
  };

  window.onNegotiateIcebreaker = function () {
    var inp = document.getElementById('negotiateInput');
    var txt = inp ? String(inp.value || '').trim() : '';
    if (txt.length < 2) {
      showToast('先说一句现在哪里卡住了（如：太累不想翻书）');
      return;
    }
    negotiatingStartMs = Date.now();
    scheduleDraw();
    var bar = document.getElementById('compilerPulseBar');
    if (bar) bar.classList.remove('hidden');
    if (bridge() && bridge().negotiateIcebreaker) {
      bridge().negotiateIcebreaker(txt);
    }
  };

  window.onNegotiateResult = function (res) {
    negotiatingStartMs = 0;
    var bar = document.getElementById('compilerPulseBar');
    if (bar) bar.classList.add('hidden');
    var inp = document.getElementById('negotiateInput');
    if (inp) inp.value = '';
    if (!res || typeof res !== 'object') return;
    var nextMin = Math.max(10, Math.min(25, parseInt(res.minutes || '10', 10)));
    userPickedMinutes = 0;
    state.focusAnchor12 = res.anchor12 || state.focusAnchor12;
    state.selectedMinutes = nextMin;
    state.card = {
      kind: 'wheel_ignite',
      badge: res.action === 'reject' ? '宪法驳回重申' : 'DS 降阶方案',
      colorHex: res.action === 'reject' ? '#B91C1C' : '#166534',
      title: res.anchor12 || '先转 10 分钟物理起手',
      subtitle: res.reason || '已切到最低阻力微步',
      primaryActionLabel: '按降阶开转 ' + nextMin + 'm',
      suggestedMinutes: nextMin,
    };
    renderDom();
    showToast(res.reason || '已生成降阶方案');
  };

  window.onToggleHeadsetBriefing = function () {
    var btn = document.getElementById('headsetBriefBtn');
    if (briefingPlaying) {
      briefingPlaying = false;
      if (btn) btn.textContent = '耳机复盘简报（自动播报今日错题与行动规则）';
      if (bridge() && bridge().stopHeadsetBriefing) bridge().stopHeadsetBriefing();
    } else {
      briefingPlaying = true;
      if (btn) btn.textContent = '静音停止耳机复盘';
      if (bridge() && bridge().playHeadsetBriefing) bridge().playHeadsetBriefing();
    }
  };

  window.onOpenThinkingGraphFlow = function (moveCode) {
    if (bridge() && bridge().openThinkingGraphFlow) bridge().openThinkingGraphFlow(moveCode || 'M1');
  };

  window.onToggleHeadsetCoach = function () {
    if (bridge() && bridge().toggleHeadsetCoach) {
      state.headsetCoachEnabled = !!bridge().toggleHeadsetCoach();
      lastRenderedCardSig = '';
      renderDom();
    }
  };

  window.onSpeakCurrentPrompt = function () {
    var tg = state.thinkingGym;
    var d = tg && tg.drill;
    if (!d) return;
    var msg = pingPongBeat === 1
      ? ('第1拍：' + (d.shortMaterial || '') + ' 问题：' + (d.step1FactPrompt || ''))
      : ('第2拍，请用1句大白话回答：' + (d.step3WhatIfPrompt || ''));
    if (bridge() && bridge().speakHeadsetPrompt) bridge().speakHeadsetPrompt(msg);
  };

  window.onJumpPingPongBeat = function (beat) {
    if (beat === 1 || (beat === 2 && (warmupChosenIdx >= 0 || lastThinkingVerdict))) {
      pingPongBeat = beat;
      lastRenderedCardSig = '';
      renderDom();
    }
  };

  window.onAdvanceBeat2 = function () {
    pingPongBeat = 2;
    pingPongChoiceWrongNote = '';
    lastRenderedCardSig = '';
    renderDom();
  };

  window.onCounterfactualReady = function (cf) {
    if (!cf) return;
    if (state.thinkingGym) state.thinkingGym.counterfactual = cf;
    lastRenderedCardSig = '';
    renderDom();
  };

  window.onPickWarmupChoice = function (idx) {
    warmupChosenIdx = idx;
    var tg = state.thinkingGym;
    var d = tg && tg.drill;
    if (d && typeof d.step2CorrectIndex === 'number' && d.step2CorrectIndex >= 0) {
      var pickedStr = (d.step2Choices && d.step2Choices[idx]) ? d.step2Choices[idx] : '';
      if (idx === d.step2CorrectIndex) {
        pingPongChoiceWrongNote = '';
        pingPongBeat = 2;
        if (bridge() && bridge().requestCounterfactualFollowUp) {
          bridge().requestCounterfactualFollowUp(idx, '');
        }
        if (state.headsetCoachEnabled && bridge() && bridge().speakHeadsetPrompt) {
          bridge().speakHeadsetPrompt('抓准了！进入第2拍变条件挑刺：' + (d.step3WhatIfPrompt || ''));
        }
      } else {
        pingPongChoiceWrongNote = '挑刺：你刚选了「' + pickedStr.slice(0, 20) + '」，更像表层噪声而非题干硬约束。可再选一次或直接点「带着判断进第 2 拍挑刺」纠正。';
        if (bridge() && bridge().requestCounterfactualFollowUp) {
          bridge().requestCounterfactualFollowUp(idx, '');
        }
        if (bridge() && bridge().hapticTick) bridge().hapticTick();
      }
    }
    lastRenderedCardSig = '';
    renderDom();
  };

  window.onWarmupResult = function (res) {
    warmupLastResult = res;
    if (res && !res.accepted) showToast(res.feedbackHeadline || '请补全推演依据');
    else if (res && res.accepted) showToast(res.feedbackHeadline || '热身推演过关');
    lastRenderedCardSig = '';
    renderDom();
  };

  window.onSendWarmupGemini = function () {
    if (warmupLastResult && warmupLastResult.geminiFollowUpBrief && bridge() && bridge().sendWarmupToGemini) {
      bridge().sendWarmupToGemini(warmupLastResult.geminiFollowUpBrief);
    }
  };

  window.onShuffleSpotlight = function () {
    quizSolved = false;
    warmupChosenIdx = -1;
    warmupLastResult = null;
    lastThinkingVerdict = null;
    pingPongBeat = 1;
    pingPongChoiceWrongNote = '';
    lastDrillIdRendered = '';
    thinkingPasteFlag = false;
    forceShowThinkingTyping = false;
    lastRenderedCardSig = '';
    if (bridge() && bridge().shuffleCard) bridge().shuffleCard();
  };

  window.onPrimaryCardAction = function () {
    var kind = (state.card && state.card.kind) || 'wheel_ignite';
    if (kind === 'ai_landing_valve') {
      var avEl = document.getElementById('aiValveInput');
      var avText = avEl ? String(avEl.value || '').trim() : '';
      if (bridge() && bridge().submitAiLandingCompression) bridge().submitAiLandingCompression(avText);
      return;
    }
    if (kind === 'cognitive_warmup') {
      if (state.thinkingGym && state.thinkingGym.drill) {
        if (state.thinkingGym.scaffoldMode) {
          showToast('请先点选上方思路扶梯完成补底');
          return;
        }
        if (pingPongBeat === 1) {
          pingPongBeat = 2;
          lastRenderedCardSig = '';
          renderDom();
          showToast('已切换到第 2 拍，请写或语音回答 1 句');
          return;
        }
        var wfEl = document.getElementById('warmupWhatIfIn');
        var itEl = document.getElementById('warmupIfThenIn');
        var wfText = wfEl ? String(wfEl.value || '').trim() : '';
        var itText = itEl ? String(itEl.value || '').trim() : '';
        if (bridge() && bridge().submitThinkingDrill) {
          bridge().submitThinkingDrill(warmupChosenIdx, wfText, itText, !!thinkingPasteFlag);
        }
        return;
      }
      var wIn = document.getElementById('warmupReasonIn');
      var rText = wIn ? String(wIn.value || '').trim() : '';
      if (bridge() && bridge().submitWarmupCase) bridge().submitWarmupCase(warmupChosenIdx, rText);
      return;
    }
    var thoughtInput = document.getElementById('thoughtInput');
    var noteText = thoughtInput ? String(thoughtInput.value || '').trim() : '';
    if (kind === 'one_thought_harvest' && noteText.length < 4) {
      showToast('先敲至少 4 个字倒空脑中杂念');
      return;
    }
    if ((kind === 'one_quiz_spark' || kind === 'spaced_recall_audit') && !quizSolved) {
      showToast('先点一个选项热身激活大脑');
      return;
    }
    var startsNewTimer = kind === 'wheel_ignite' || kind === 'next_slice_execute' || kind === 'low_resistance_reset' || kind === 'gemini_plan_cobuild';
    if (startsNewTimer && state.microBlockRemainingSec > 0) {
      openSwitchConfirm({ type: 'card', kind: kind, minutes: state.selectedMinutes, noteText: noteText });
      if (thoughtInput) thoughtInput.value = '';
      return;
    }
    if (bridge() && bridge().executeSpotlightAction) {
      bridge().executeSpotlightAction(kind, state.selectedMinutes, noteText);
    }
    if (thoughtInput) thoughtInput.value = '';
  };

  window.onTapLivePill = function () {
    if (bridge() && bridge().openGeminiLive) bridge().openGeminiLive();
  };

  window.onSyncPcHubNow = function () {
    if (bridge() && bridge().syncPcHubNow) bridge().syncPcHubNow();
  };
  window.onOpenUsageAccess = function () {
    if (bridge() && bridge().openUsageAccess) bridge().openUsageAccess();
  };
  window.onClearTaintedChallenge = function () {
    if (bridge() && bridge().clearTaintedChallenge) bridge().clearTaintedChallenge();
  };

  function renderPausePills() {
    var pillsEl = document.getElementById('pauseProgressPills');
    if (!pillsEl) return;
    var items = [];
    for (var i = 0; i < pauseRequiredCount; i++) {
      items.push('<span class="v24-pause-pill ' + (i < pauseSolvedCount ? 'done' : '') + '">第 ' + (i + 1) + ' 题 ' + (i < pauseSolvedCount ? '✓' : '待答') + '</span>');
    }
    pillsEl.innerHTML = items.join('');
  }

  function renderPauseQuestionDom() {
    var qContainer = document.getElementById('pauseQuizContainer');
    var hintEl = document.getElementById('pauseFrictionHint');
    if (!qContainer) return;

    var tp = state.trialPauseStatus || {};
    if (tp.allowed === false) {
      if (hintEl) hintEl.textContent = '当前禁止暂停拦截：' + (tp.reason || '严格收敛或夜间收网窗口不可暂停');
      qContainer.innerHTML = '<div class="v23-bp-alert">防绕过锁定生效中。请在圣殿内开始 10m 学习切片或完成 S1~S6 练习。</div>';
      renderPausePills();
      return;
    }

    var pq = state.pauseQuiz;
    renderPausePills();

    if (pq && pq.stem && Array.isArray(pq.options) && pq.options.length >= 2) {
      lastPauseQuizStem = pq.stem;
      pauseQuestionShownMs = Date.now();
      var elapsedCheck = function () {
        return Date.now() - pauseQuestionShownMs;
      };
      if (pauseCalmTimer) clearInterval(pauseCalmTimer);
      pauseCalmTimer = setInterval(function () {
        var rem = Math.ceil((4000 - elapsedCheck()) / 1000);
        if (hintEl) {
          if (rem > 0) {
            hintEl.textContent = '冷静读题 ' + rem + ' 秒后才允许作答（已完成 ' + pauseSolvedCount + '/' + pauseRequiredCount + ' 题）';
          } else {
            hintEl.textContent = '请作答第 ' + (pauseSolvedCount + 1) + '/' + pauseRequiredCount + ' 题（答错立即换新题；核心娱乐黑名单仍保持锁定）';
            clearInterval(pauseCalmTimer);
            pauseCalmTimer = 0;
          }
        }
      }, 450);
      if (hintEl) hintEl.textContent = '冷静读题 4 秒后才允许作答（已完成 ' + pauseSolvedCount + '/' + pauseRequiredCount + ' 题）';

      qContainer.innerHTML = '';
      var stemP = document.createElement('div');
      stemP.className = 'quiz-scroll';
      stemP.style.marginBottom = '8px';
      stemP.textContent = pq.stem;
      qContainer.appendChild(stemP);
      pq.options.forEach(function (opt, idx) {
        var b = document.createElement('button');
        b.type = 'button';
        b.className = 'quiz-choice';
        b.textContent = String.fromCharCode(65 + idx) + '. ' + opt;
        b.onclick = function () {
          if (elapsedCheck() < 4000) {
            showToast('先认真读题满 4 秒，禁止盲点乱猜');
            return;
          }
          var ok = idx === (pq.correctIndex || 0);
          b.className = 'quiz-choice ' + (ok ? 'correct' : 'wrong');
          var disableChoices = function () {
            var btns = qContainer.querySelectorAll('.quiz-choice');
            for (var k = 0; k < btns.length; k++) btns[k].disabled = true;
          };
          if (ok) {
            pauseSolvedCount += 1;
            renderPausePills();
            if (pauseSolvedCount >= pauseRequiredCount) {
              window.closePauseFriction();
              if (bridge() && bridge().confirmTrialPauseAfterQuiz) bridge().confirmTrialPauseAfterQuiz();
              else if (bridge() && bridge().pauseTrialFor15m) bridge().pauseTrialFor15m();
            } else {
              disableChoices();
              if (hintEl) hintEl.textContent = '第 1 题正确！正在更换第 2 题...';
              showToast('第 1 题正确！正在拉取第 2 题...');
              if (bridge() && bridge().nextPauseQuizQuestion) bridge().nextPauseQuizQuestion();
            }
          } else {
            disableChoices();
            if (hintEl) hintEl.textContent = '答错了！防盲猜已立刻更换新题...';
            showToast('答错了！防盲猜正在更换新题');
            if (bridge() && bridge().nextPauseQuizQuestion) bridge().nextPauseQuizQuestion();
          }
        };
        qContainer.appendChild(b);
      });
      return;
    }

    // Fallback when quiz bank is empty (e.g. fresh install or headless smoke)
    pauseReady = true;
    pauseTaps = 0;
    pauseLastTapMs = 0;
    if (hintEl) hintEl.textContent = '题库暂无足够真题：请连续冷静确认 5 次才可暂停 10 分钟。';
    qContainer.innerHTML = '<button id="pauseConfirmTapBtn" type="button" class="mini-pill-btn primary" style="width:100%;padding:11px;" onclick="advancePauseFriction()">冷静确认暂停 (0/5)</button>';
  }

  window.onTapTrialPause = function () {
    var modal = document.getElementById('pauseFrictionModal');
    if (!modal) return;
    if (pauseCalmTimer) {
      clearInterval(pauseCalmTimer);
      pauseCalmTimer = 0;
    }
    pauseModalOpen = true;
    lastPauseQuizStem = '';
    pauseSolvedCount = 0;
    pauseRequiredCount = (state.trialPauseStatus && (state.trialPauseStatus.requiredQuizCount || state.trialPauseStatus.requiredCorrectCount)) || 2;
    modal.classList.remove('hidden');
    renderPauseQuestionDom();
  };

  window.closePauseFriction = function () {
    pauseModalOpen = false;
    lastPauseQuizStem = '';
    if (pauseCalmTimer) {
      clearInterval(pauseCalmTimer);
      pauseCalmTimer = 0;
    }
    var modal = document.getElementById('pauseFrictionModal');
    if (modal) modal.classList.add('hidden');
  };

  window.advancePauseFriction = function () {
    var tp = state.trialPauseStatus || {};
    if (tp.allowed === false) {
      showToast(tp.reason || '当前禁止暂停拦截');
      return;
    }
    var now = Date.now();
    if (pauseLastTapMs > 0 && now - pauseLastTapMs < 400) {
      showToast('放慢节奏看清每步确认');
      return;
    }
    pauseLastTapMs = now;
    pauseTaps += 1;
    if (bridge() && bridge().hapticTick) bridge().hapticTick();
    if (pauseTaps >= 5) {
      window.closePauseFriction();
      if (bridge() && bridge().confirmTrialPauseAfterQuiz) bridge().confirmTrialPauseAfterQuiz();
      else if (bridge() && bridge().pauseTrialFor15m) bridge().pauseTrialFor15m();
      return;
    }
    var btn = document.getElementById('pauseConfirmTapBtn');
    if (btn) btn.textContent = '冷静确认暂停 (' + pauseTaps + '/5)';
  };

  window.onReturnCockpit = function () {
    if (bridge() && bridge().returnToCockpit) bridge().returnToCockpit();
  };

  window.renderSanctuaryState = function (next) {
    if (!next || typeof next !== 'object') return;
    Object.keys(next).forEach(function (k) {
      state[k] = next[k];
    });
    if (state.microBlockRemainingSec > 0) {
      userPickedMinutes = 0;
    } else if (userPickedMinutes > 0) {
      state.selectedMinutes = userPickedMinutes;
    } else if (next.card && next.card.suggestedMinutes) {
      state.selectedMinutes = next.card.suggestedMinutes;
    }
    renderDom();
    if (pauseModalOpen && state.pauseQuiz && state.pauseQuiz.stem && state.pauseQuiz.stem !== lastPauseQuizStem) {
      renderPauseQuestionDom();
    }
  };

  function bindCanvasDrag() {
    var canvas = document.getElementById('wheelCanvas');
    if (!canvas) return;
    canvas.addEventListener('pointerdown', function (e) {
      if (state.microBlockRemainingSec > 0) return;
      var rect = canvas.getBoundingClientRect();
      var cx = rect.left + rect.width / 2;
      var cy = rect.top + rect.height / 2;
      var dist = Math.hypot(e.clientX - cx, e.clientY - cy);
      if (dist < rect.width * 0.27 || dist > rect.width * 0.52) return;
      draggingWheel = true;
      wheelDragStartX = e.clientX;
      wheelDragStartY = e.clientY;
      wheelDragMoved = false;
    });
    window.addEventListener('pointermove', function (e) {
      if (!draggingWheel) return;
      if (!wheelDragMoved && Math.hypot(e.clientX - wheelDragStartX, e.clientY - wheelDragStartY) < 14) {
        return;
      }
      wheelDragMoved = true;
      window.selectWheelMinutes(minutesFromPointer(e.clientX, e.clientY), true, true);
    });
    function finishWheelDrag() {
      if (draggingWheel && wheelDragMoved && state.microBlockRemainingSec <= 0) {
        showToast('已拨到 ' + state.selectedMinutes + ' 分钟 · 点圆心立刻开跑');
      }
      draggingWheel = false;
      wheelDragMoved = false;
    }
    window.addEventListener('pointerup', finishWheelDrag);
    window.addEventListener('pointercancel', finishWheelDrag);
  }

  window.__sanctuarySmoke = function () {
    var kinds = state.moduleKinds.map(function (m) { return m.code; });
    kinds.forEach(function (k, idx) {
      window.renderSanctuaryState({
        focusAnchor12: '烟雾校验第' + (idx + 1) + '步',
        mandatoryTakeover: idx === 5,
        takeoverReason: idx === 5 ? 'S2 接管未核销' : '',
        liveConnected: idx % 2 === 0,
        card: {
          kind: k,
          badge: k,
          colorHex: '#254EDB',
          title: '卡 ' + k,
          subtitle: '副标题 ' + k,
          primaryActionLabel: '开跑 10m',
          suggestedMinutes: 10 + (idx % 3) * 5,
          quizChoices: k === 'one_quiz_spark' ? ['选A', '选B'] : [],
          quizCorrectIndex: 0,
        },
        openSlices: [{ id: 's1', title: '测试积木1', durationMin: 15 }],
        quickBricks: [{ id: 'b1', title: '行测5题', slotsCount: 1 }],
        safeApps: [
          { pkg: 'com.google.android.apps.bard', label: 'Gemini', tag: '外脑' },
          { pkg: 'fish.anchor', label: '主控制台', tag: '驾驶舱' },
        ],
      });
    });
    window.onQuickReleaseTakeover();
    window.onTapWheelCenter();
    window.closeSwitchConfirm();
    window.onTapTrialPause();
    pauseReady = true;
    for (var t = 0; t < 5; t++) {
      pauseLastTapMs = 0;
      window.advancePauseFriction();
    }
    window.onNegotiateResult({
      action: 'downscale',
      anchor12: '翻开P14做1题',
      minutes: 10,
      reason: 'DS测试降阶通过',
    });
    return {
      ok: true,
      moduleCount: kinds.length,
      selectedMinutes: state.selectedMinutes,
      renderedApps: document.getElementById('safeAppGrid').children.length,
    };
  };

  window.onSwitchSanctuaryPage = function (idx) {
    var next = Math.max(0, Math.min(2, parseInt(idx, 10) || 0));
    if (next === activeSanctuaryPage) return;
    activeSanctuaryPage = next;
    pageJustChanged = true;
    if (bridge() && bridge().hapticTick) bridge().hapticTick();
    renderDom();
  };

  window.onStepSanctuaryPage = function (delta) {
    var next = (activeSanctuaryPage + delta + 3) % 3;
    window.onSwitchSanctuaryPage(next);
  };

  window.onCycleSpotlight = function (delta) {
    var list = Array.isArray(state.moduleKinds) ? state.moduleKinds : [];
    if (list.length > 0 && delta < 0) {
      var cur = (state.card && state.card.kind) || '';
      var curIdx = -1;
      for (var i = 0; i < list.length; i++) {
        if (list[i].code === cur) { curIdx = i; break; }
      }
      var prevIdx = curIdx >= 0 ? (curIdx - 1 + list.length) % list.length : 0;
      window.onPickDrawerCard(list[prevIdx].code);
      return;
    }
    window.onShuffleSpotlight();
  };

  function bindSanctuarySwipe() {
    var shell = document.querySelector('.sanctuary-shell');
    if (!shell) return;
    var startX = 0;
    var startY = 0;
    var ignoreSwipe = false;
    shell.addEventListener('touchstart', function (e) {
      var t = e.target;
      ignoreSwipe = draggingWheel || !!(t && (t.id === 'wheelCanvas' || (t.closest && t.closest('#wheelCanvas, input, textarea, select'))));
      if (!ignoreSwipe && e.touches && e.touches.length === 1) {
        startX = e.touches[0].clientX;
        startY = e.touches[0].clientY;
      }
    }, { passive: true });
    shell.addEventListener('touchend', function (e) {
      if (ignoreSwipe || draggingWheel) return;
      if (!e.changedTouches || e.changedTouches.length !== 1) return;
      var dx = e.changedTouches[0].clientX - startX;
      var dy = e.changedTouches[0].clientY - startY;
      if (Math.abs(dx) >= 56 && Math.abs(dx) > Math.abs(dy) * 1.45) {
        window.onStepSanctuaryPage(dx < 0 ? 1 : -1);
      }
    }, { passive: true });
  }

  bindSanctuarySwipe();
  bindCanvasDrag();
  renderDom();
})();
