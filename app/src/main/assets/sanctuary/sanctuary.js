(function () {
  var state = {
    focusAnchor12: '先翻开手头第 1 页做 10 分钟',
    sanctuaryMode: 'trial_soft',
    sanctuaryModeLabel: '柔和试做',
    mandatoryTakeover: false,
    takeoverReason: '',
    blockedPkg: '',
    liveConnected: false,
    liveLabel: 'Live 未连接 · 点此拉起',
    microBlockRemainingSec: 0,
    selectedMinutes: 10,
    todayCompletedSlices: 0,
    dailyTargetSlots: 25,
    breakBankMin: 0,
    card: {
      kind: 'wheel_ignite',
      badge: '转动时之轮',
      colorHex: '#2F5AF6',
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
      { code: 'cognitive_warmup', label: '思维热身推演', group: 'mind' },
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
    evolutionSnapshot: { floorKept: false, floorHeadline: '', streakDays: 0, thinkingTierCode: 'L0_SCAFFOLD', tierLabel: 'L0 脚手架入门', independentPassRatePct: 0, ifThenRuleCount: 0, fsrsMasteredCount: 0, dueReviewCount: 0, flexRemainingToday: 2, consecutiveZeroFloorDays: 0, softwareCeilingAlert: false },
    chiefOfStaff: { triggered: false, kind: 'none', targetTrackTitle: '', headline: '' },
    aiValve: { due: false, streakMin: 0, reason: '', freeExtensionAvailable: true, extensionsUsedToday: 0 },
    thinkingGym: null,
    activeSliceProofSpec: '',
  };

  var displayMinutes = 10;
  var lastSnappedMin = 10;
  var negotiatingStartMs = 0;
  var animRaf = 0;
  var draggingWheel = false;
  var quizSolved = false;
  var selectedEnergy = 3;
  var pendingSwitchAction = null;
  var toastTimer = 0;
  var toolDrawerOpen = false;
  var briefingPlaying = false;
  var warmupChosenIdx = -1;
  var warmupLastResult = null;
  var thinkingPasteFlag = false;
  var forceShowThinkingTyping = false;
  var lastThinkingVerdict = null;
  var bpEditorOpen = false;
  var lastRenderedCardSig = '';
  var lastAppsSig = '';
  var lastDrawerSig = '';

  // Pause 5-tap progressive resistance state
  var pauseTimer = 0;
  var pauseReady = false;
  var pauseTaps = 0;
  var pauseLastTapMs = 0;
  var pausePrompts = [
    '第 1 步：确认并非因为一时卡壳想逃避',
    '第 2 步：确定不用「参谋降阶 10m」直接开转？',
    '第 3 步：确认白名单里没有可替代的工具吗',
    '第 4 步：暂停期满 15 分钟将自动恢复圣殿接管',
    '第 5 步：最后确认暂停柔和试做 15 分钟',
  ];

  function bridge() {
    return typeof window.SanctuaryBridge !== 'undefined' ? window.SanctuaryBridge : null;
  }

  function showToast(msg) {
    var bar = document.getElementById('toastBar');
    if (!bar) return;
    bar.textContent = msg;
    bar.classList.remove('hidden');
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(function () {
      bar.classList.add('hidden');
    }, 2200);
  }

  function escapeHtml(s) {
    return String(s || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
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
    var mins = Math.round((5 + ratio * 25) / 5) * 5;
    if (mins < 5) mins = 5;
    if (mins > 30) mins = 30;
    return mins;
  }

  function drawWheelCanvas() {
    var canvas = document.getElementById('wheelCanvas');
    if (!canvas) return false;
    var ctx = canvas.getContext('2d');
    if (!ctx) return false;

    var dpr = typeof window.devicePixelRatio === 'number' ? Math.min(window.devicePixelRatio, 2.5) : 1;
    var cssSize = 248;
    var targetPx = Math.round(cssSize * dpr);
    if (canvas.width !== targetPx || canvas.height !== targetPx) {
      canvas.width = targetPx;
      canvas.height = targetPx;
    }

    ctx.save();
    ctx.scale(dpr, dpr);
    var cx = cssSize / 2;
    var cy = cssSize / 2;
    var r = 98;
    ctx.clearRect(0, 0, cssSize, cssSize);

    // Outer static structural dial rim (zero fake orbiting star dot)
    ctx.beginPath();
    ctx.arc(cx, cy, r + 15, 0, Math.PI * 2);
    ctx.strokeStyle = 'rgba(47, 90, 246, 0.09)';
    ctx.lineWidth = 2;
    ctx.stroke();

    // 30 discrete watchmaker tick marks
    for (var i = 0; i < 30; i++) {
      var ta = -Math.PI / 2 + (i / 30) * Math.PI * 2;
      var innerR = i % 5 === 0 ? r - 18 : r - 12;
      var outerR = r - 7;
      ctx.beginPath();
      ctx.moveTo(cx + Math.cos(ta) * innerR, cy + Math.sin(ta) * innerR);
      ctx.lineTo(cx + Math.cos(ta) * outerR, cy + Math.sin(ta) * outerR);
      ctx.strokeStyle = i % 5 === 0 ? '#9AA5B8' : '#D5DCE8';
      ctx.lineWidth = i % 5 === 0 ? 1.8 : 1.1;
      ctx.stroke();
    }

    // Track base circle
    ctx.beginPath();
    ctx.arc(cx, cy, r, 0, Math.PI * 2);
    ctx.strokeStyle = '#E6EBF3';
    ctx.lineWidth = 14;
    ctx.stroke();

    // Damped angular interpolation toward real selectedMinutes
    var delta = state.selectedMinutes - displayMinutes;
    displayMinutes += delta * 0.26;
    var needsMoreFrames = Math.abs(delta) >= 0.05;
    if (!needsMoreFrames) displayMinutes = state.selectedMinutes;

    // 6.5s DeepSeek Counsel Pressure Ring (strictly real elapsed timeout meter)
    if (negotiatingStartMs > 0) {
      var elMs = Math.max(0, Date.now() - negotiatingStartMs);
      var remRatio = Math.max(0, 1 - elMs / 6500);
      ctx.beginPath();
      ctx.arc(cx, cy, r + 15, -Math.PI / 2, -Math.PI / 2 + remRatio * Math.PI * 2);
      ctx.strokeStyle = '#2F5AF6';
      ctx.lineWidth = 3;
      ctx.stroke();
      needsMoreFrames = true;
    }

    // Active sweep arc (running countdown or damped ratchet crown minutes)
    var frac = state.microBlockRemainingSec > 0
      ? Math.min(1, Math.max(0.05, state.microBlockRemainingSec / (Math.max(10, state.selectedMinutes) * 60)))
      : Math.min(1, Math.max(0.12, displayMinutes / 30));
    var startA = -Math.PI / 2;
    var endA = startA + frac * Math.PI * 2;
    ctx.beginPath();
    ctx.arc(cx, cy, r, startA, endA);
    ctx.lineCap = 'round';
    ctx.strokeStyle = state.mandatoryTakeover ? '#C83E37' : (state.card && state.card.colorHex) || '#2F5AF6';
    ctx.lineWidth = 14;
    ctx.stroke();

    // Thumb knob at arc end
    var kx = cx + Math.cos(endA) * r;
    var ky = cy + Math.sin(endA) * r;
    ctx.beginPath();
    ctx.arc(kx, ky, 9, 0, Math.PI * 2);
    ctx.fillStyle = '#FFFFFF';
    ctx.fill();
    ctx.lineWidth = 3;
    ctx.strokeStyle = state.mandatoryTakeover ? '#C83E37' : '#2F5AF6';
    ctx.stroke();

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
    var sig = activeKind + '|' + (state.moduleKinds || []).length;
    if (sig === lastDrawerSig && panel.innerHTML) return;
    lastDrawerSig = sig;
    var groups = [
      { key: 'ignite', label: '起手点火 · 回到桌面前' },
      { key: 'mind', label: '思维热身 · 错题与念头' },
      { key: 'plan', label: '规划排班 · 积木与外脑' },
      { key: 'audit', label: '验收审计 · 账本与复盘' },
    ];
    var list = state.moduleKinds || [];
    var parts = [];
    groups.forEach(function (g) {
      var items = list.filter(function (m) { return (m.group || 'ignite') === g.key; });
      if (!items.length) return;
      parts.push('<div><div class="tool-group-title">' + escapeHtml(g.label) + '</div><div class="tool-tile-grid">');
      items.forEach(function (mk) {
        parts.push('<button type="button" class="tool-tile-btn' + (mk.code === activeKind ? ' active' : '') + '" onclick="onPickDrawerCard(\'' + escapeHtml(mk.code) + '\')">' + escapeHtml(mk.label) + '</button>');
      });
      parts.push('</div></div>');
    });
    panel.innerHTML = parts.join('');
  }

  window.onToggleToolDrawer = function () {
    toolDrawerOpen = !toolDrawerOpen;
    lastDrawerSig = '';
    renderToolDrawer((state.card && state.card.kind) || '');
  };

  window.onPickDrawerCard = function (code) {
    toolDrawerOpen = false;
    lastDrawerSig = '';
    renderToolDrawer(code);
    if (bridge() && bridge().selectCardKind) {
      bridge().selectCardKind(code);
    } else {
      state.card.kind = code;
      renderDom();
    }
  };

  function renderModuleCustomBody(card) {
    var box = document.getElementById('moduleCustomBody');
    if (!box) return;
    var active = document.activeElement;
    if (active && box.contains(active)) return; // Protect active typing focus!

    var kind = (card && card.kind) || '';
    if (kind === 'lego_queue_edit') {
      box.classList.remove('hidden');
      var parts = [];
      (state.openSlices || []).slice(0, 4).forEach(function (sl) {
        parts.push(
          '<div class="mini-row-card" style="flex-direction:column;align-items:stretch;gap:6px;">' +
          '<div class="mini-row-title">' + escapeHtml(sl.title) + ' (' + sl.durationMin + 'm)</div>' +
          '<input id="sliceProof_' + escapeHtml(sl.id) + '" class="thought-input" value="' + escapeHtml(state.activeSliceProofSpec || '') + '" placeholder="起手验收靶(≥6字，如：拍P14前5题草稿)" maxlength="50" />' +
          '<div class="mini-row-actions">' +
          '<button type="button" class="mini-pill-btn primary" onclick="onStartSliceWithProof(\'' + escapeHtml(sl.id) + '\')">定靶开跑</button>' +
          '<button type="button" class="mini-pill-btn" onclick="onQuickDownscaleSlice(\'' + escapeHtml(sl.id) + '\')">降10m</button>' +
          '</div></div>'
        );
      });
      if ((state.quickBricks || []).length > 0) {
        parts.push('<div class="chip-row" style="display:flex;flex-wrap:wrap;gap:6px;">');
        state.quickBricks.slice(0, 4).forEach(function (bk) {
          parts.push('<button type="button" class="mini-pill-btn" onclick="onQuickAddBrick(\'' + escapeHtml(bk.id) + '\')">+ ' + escapeHtml(bk.title) + '</button>');
        });
        parts.push('</div>');
      }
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
        '<button type="button" class="mini-pill-btn primary" style="padding:9px 12px;" onclick="onSaveHorizonQuick()">直接保存周/日/断点</button>';
      return;
    }

    if (kind === 'verify_result_check') {
      box.classList.remove('hidden');
      var lt = state.latches || {};
      box.innerHTML =
        '<div class="latch-grid-3">' +
        '<div class="latch-chip ' + (lt.timeWallOk ? 'ok' : '') + '">' + (lt.timeWallOk ? '已开 · 9m墙' : '待等 · 9m墙') + '</div>' +
        '<div class="latch-chip ' + (lt.freshPicOk ? 'ok' : '') + '">' + (lt.freshPicOk ? '已备 · 20m图' : '待拍 · 20m图') + '</div>' +
        '<div class="latch-chip ' + (lt.deepSeekReady ? 'ok' : '') + '">' + (lt.deepSeekReady ? '就绪 · DS多模态' : '离线 · 规则审') + '</div>' +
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
          '<input id="realEvIn_' + escapeHtml(rt.id) + '" class="thought-input" style="flex:1;" placeholder="一手核实结果(电话/官网/单据/日期≥6字)" maxlength="90" />' +
          '<button type="button" class="mini-pill-btn primary" onclick="onCompleteRealTaskQuick(\'' + escapeHtml(rt.id) + '\')">核实销账</button>' +
          '</div></div>';
      }).join('');
      return;
    }

    if (kind === 'ai_landing_valve') {
      box.classList.remove('hidden');
      var av = state.aiValve || {};
      var avParts = [
        '<div class="v23-bp-alert">已连续在 AI/Gemini 共脑 <strong>' + (av.streakMin || 0) + ' 分钟</strong>（零实操核销）</div>',
        '<div class="v23-voice-row">' +
        '<input id="aiValveInput" class="thought-input" style="flex:1;" type="text" maxlength="120" onpaste="window.onThinkingPasteAttempt(event); return false;" placeholder="压出1条 IF-THEN 规律，或具体动作「翻开P14做5题」" />' +
        '<button type="button" class="mini-pill-btn" onclick="onStartVoiceFor(\'aiValveInput\')">语音</button>' +
        '</div>',
      ];
      if (av.freeExtensionAvailable !== false) {
        avParts.push('<button type="button" class="mini-pill-btn" onclick="onExtendAiValve15m()">申请 +15m 深度共脑（今日限 1 次）</button>');
      }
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
      box.innerHTML = skills.map(function (sk) {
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
        var bp = tg.backpressure || {};
        var h = [];
        h.push('<div class="v23-gym-meta"><span>' + escapeHtml(tg.tierLabel || 'L0') + ' · ' + escapeHtml(d.domain || '') + ' · ' + escapeHtml(d.dimension || '') + '</span><span>' + (tg.elapsedSec || 0) + 's / ' + (tg.minSec || 5) + '-' + (tg.maxSec || 180) + 's</span></div>');
        if (bp.stageLevel >= 1 && bp.statusBanner) {
          h.push('<div class="v23-bp-alert">' + escapeHtml(bp.statusBanner) + '</div>');
        }
        if (tg.awaitingFreshVariant) {
          h.push('<div class="v23-bp-alert" style="background:#EEF2FF;border-color:#C7D2FE;color:#3730A3;">补底重测：脚手架已通（+0m），请独立做完这道同原理新变式</div>');
        }
        h.push('<div class="v23-gym-material"><strong>材料：</strong>' + escapeHtml(d.shortMaterial || '') + '<br/><strong>第1步·先抽事实：</strong>' + escapeHtml(d.step1FactPrompt || '') + '</div>');
        (d.step2Choices || []).forEach(function (ch, idx) {
          var cls = 'quiz-choice' + (idx === warmupChosenIdx ? ' correct' : '');
          h.push('<button type="button" class="' + cls + '" onclick="onPickWarmupChoice(' + idx + ')">' + String.fromCharCode(65 + idx) + '. ' + escapeHtml(ch) + '</button>');
        });
        h.push('<div style="font-size:12px;font-weight:700;color:#111622;margin-top:4px;">第3步·变更要素推演：' + escapeHtml(d.step3WhatIfPrompt || '') + '</div>');
        if (bp.collapseTypingToBinaryVoice && !forceShowThinkingTyping) {
          h.push(
            '<div class="v23-voice-row">' +
            '<button type="button" class="mini-pill-btn primary" style="flex:1;padding:10px;" onclick="onStartVoiceFor(\'warmupWhatIfIn\')">45s 零打字救场 · 点此口述 1 句因果</button>' +
            '<button type="button" class="mini-pill-btn" onclick="onRevealThinkingTyping()">仍要打字</button>' +
            '</div>' +
            '<input id="warmupWhatIfIn" class="thought-input hidden" type="text" maxlength="160" onpaste="window.onThinkingPasteAttempt(event); return false;" />'
          );
        } else {
          h.push(
            '<div class="v23-voice-row">' +
            '<input id="warmupWhatIfIn" class="thought-input" style="flex:1;" type="text" maxlength="160" onpaste="window.onThinkingPasteAttempt(event); return false;" placeholder="写「如果条件变了会怎样」(禁止粘贴，≥6字)" />' +
            '<button type="button" class="mini-pill-btn" onclick="onStartVoiceFor(\'warmupWhatIfIn\')">语音</button>' +
            '</div>'
          );
        }
        h.push(
          '<div class="v23-voice-row">' +
          '<input id="warmupIfThenIn" class="thought-input" style="flex:1;" type="text" maxlength="140" onpaste="window.onThinkingPasteAttempt(event); return false;" placeholder="第4步 IF-THEN 规律（留空按默认：' + escapeHtml((d.defaultIfThenRule || '').slice(0, 32)) + '）" />' +
          '<button type="button" class="mini-pill-btn" onclick="onStartVoiceFor(\'warmupIfThenIn\')">语音</button>' +
          '</div>'
        );
        if (bp.showGeminiLiveRescueBtn) {
          h.push('<button type="button" class="mini-pill-btn" style="background:#FEE2E2;border-color:#FCA5A5;color:#991B1B;padding:9px 12px;" onclick="onTapLivePill()">90s 卡死救场 · 一键拉 Gemini Live 带练本题</button>');
        }
        if (tg.scaffoldMode && Array.isArray(d.scaffoldStepBChoices) && d.scaffoldStepBChoices.length > 0) {
          h.push('<div class="v23-scaffold-box"><div style="font-size:12px;font-weight:800;color:#065F46;">双步脚手架补底（+0m · 通关后给新变式）：' + escapeHtml(d.scaffoldStepAHint || '') + '</div>');
          d.scaffoldStepBChoices.forEach(function (sc, sIdx) {
            h.push('<button type="button" class="quiz-choice" onclick="onCompleteScaffoldChoice(' + sIdx + ')">脚手架选 ' + String.fromCharCode(65 + sIdx) + '：' + escapeHtml(sc) + '</button>');
          });
          h.push('</div>');
        }
        var tv = lastThinkingVerdict || tg.lastVerdict;
        if (tv && tv.headline) {
          h.push('<div class="warmup-breakdown"><strong>' + escapeHtml(tv.headline) + '</strong> · ' + escapeHtml(tv.timingLabel || '') + '<br/>' + escapeHtml(tv.detailFeedback || '') + '<br/>规律沉淀：' + escapeHtml(tv.extractedIfThenRule || '') + '</div>');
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
      hFallback.push('<input id="warmupReasonIn" class="thought-input" type="text" maxlength="120" placeholder="' + escapeHtml(card.quizPrompt || '写1句因果依据（支持豆包语音，≥6字）') + '" />');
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
      activeInput.id === 'bpActIn'
    );

    var evo = state.evolutionSnapshot || {};
    var evoFloorEl = document.getElementById('evoFloorBadge');
    var evoTierEl = document.getElementById('evoTierBadge');
    var evoAssetEl = document.getElementById('evoAssetBadge');
    var evoFlexEl = document.getElementById('evoFlexBadge');
    var ceilingEl = document.getElementById('softwareCeilingBanner');
    if (evoFloorEl) {
      evoFloorEl.textContent = (evo.floorKept ? '地板已亮' : '地板待亮') + ' · 连' + (evo.streakDays || 0) + '天';
      evoFloorEl.classList.toggle('kept', !!evo.floorKept);
    }
    if (evoTierEl) evoTierEl.textContent = (evo.tierLabel || 'L0') + ' · 独立 ' + (evo.independentPassRatePct || 0) + '%';
    if (evoAssetEl) evoAssetEl.textContent = 'IF-THEN ' + (evo.ifThenRuleCount || 0) + ' · FSRS ' + (evo.fsrsMasteredCount || 0) + '/' + (evo.dueReviewCount || 0) + '待';
    if (evoFlexEl) evoFlexEl.textContent = '泄压余 ' + (evo.flexRemainingToday != null ? evo.flexRemainingToday : 2) + '/2';
    if (ceilingEl) ceilingEl.classList.toggle('hidden', !evo.softwareCeilingAlert);

    var chief = state.chiefOfStaff || {};
    var chiefBanner = document.getElementById('chiefOfStaffBanner');
    var chiefReason = document.getElementById('chiefOfStaffReason');
    if (chiefBanner) chiefBanner.classList.toggle('hidden', !chief.triggered);
    if (chiefReason && chief.headline) chiefReason.textContent = chief.headline;

    var eb = state.energyBand || {};
    var bandPills = document.querySelectorAll('.energy-band-pill');
    for (var bpi = 0; bpi < bandPills.length; bpi++) {
      var bCode = bandPills[bpi].getAttribute('data-band');
      bandPills[bpi].classList.toggle('active', bCode === (eb.code || 'mid'));
    }
    var energyHintEl = document.getElementById('energyHintText');
    if (energyHintEl && eb.hint) energyHintEl.textContent = eb.hint + ' · 今日适应靶 ' + (eb.scaledTargetSlots || state.dailyTargetSlots || 20) + ' 槽';

    var l0 = state.l0Recovery || {};
    var l0Btn = document.getElementById('l0RecoveryBtn');
    if (l0Btn) {
      if (l0.active) {
        var rmm = Math.floor((l0.remainingSec || 0) / 60);
        var rss = (l0.remainingSec || 0) % 60;
        l0Btn.textContent = '恢复期 ' + rmm + ':' + (rss < 10 ? '0' + rss : rss);
        l0Btn.style.borderColor = '#10B981';
        l0Btn.style.color = '#065F46';
      } else {
        l0Btn.textContent = 'L0 恢复10m';
        l0Btn.style.borderColor = '';
        l0Btn.style.color = '';
      }
    }

    var bpSnap = state.pinnedBreakpoint || {};
    var bpLineEl = document.getElementById('pinnedBreakpointLine');
    if (bpLineEl && !typingInInput) {
      bpLineEl.textContent = '断点：' + (bpSnap.line || '先翻开手头第 1 页做 1 题');
    }

    var flexDownBtn = document.getElementById('flexDownscaleBtn');
    if (flexDownBtn) {
      flexDownBtn.textContent = '缩半破冰 (余' + (evo.flexRemainingToday != null ? evo.flexRemainingToday : 2) + ')';
    }

    var liveDot = document.getElementById('liveDot');
    var liveTxt = document.getElementById('livePillText');
    if (liveDot) {
      if (state.liveConnected) liveDot.classList.add('online');
      else liveDot.classList.remove('online');
    }
    if (liveTxt) liveTxt.textContent = state.liveLabel || (state.liveConnected ? 'Gemini Live 在线' : '点此拉起 Live');

    var modeBadge = document.getElementById('modeBadge');
    if (modeBadge) modeBadge.textContent = state.sanctuaryModeLabel || '柔和试做';

    var pauseBtn = document.getElementById('trialPauseBtn');
    if (pauseBtn) {
      if (state.mandatoryTakeover) pauseBtn.classList.add('hidden');
      else pauseBtn.classList.remove('hidden');
    }

    var returnBtn = document.getElementById('returnCockpitBtn');
    if (returnBtn) {
      if (state.mandatoryTakeover) returnBtn.classList.add('hidden');
      else returnBtn.classList.remove('hidden');
    }

    var banner = document.getElementById('takeoverBanner');
    var reasonEl = document.getElementById('takeoverReason');
    if (banner && reasonEl) {
      if (state.mandatoryTakeover || state.blockedPkg) {
        banner.classList.remove('hidden');
        reasonEl.textContent = (state.takeoverReason || '已拦截越界尝试') + ' · 未完成前屏蔽「进主台 / 多击暂停」，任选下方 1 项即放行。';
      } else {
        banner.classList.add('hidden');
      }
    }

    var usageBanner = document.getElementById('usagePermBanner');
    if (usageBanner) {
      if (state.usageStatsGranted === false) usageBanner.classList.remove('hidden');
      else usageBanner.classList.add('hidden');
    }

    var taintBanner = document.getElementById('taintBanner');
    var taintReasonEl = document.getElementById('taintBannerReason');
    if (taintBanner) {
      if (state.activeChallengeTainted) {
        taintBanner.classList.remove('hidden');
        if (taintReasonEl) {
          taintReasonEl.textContent = '污染源：' + (state.challengeOffenderPkg || '非白名单应用') + '。点右侧按钮立刻清理并重开干净 10m。';
        }
      } else {
        taintBanner.classList.add('hidden');
      }
    }

    var stallBanner = document.getElementById('stallBanner');
    var stallTitle = document.getElementById('stallTitle');
    var stallReason = document.getElementById('stallReason');
    if (stallBanner && stallTitle && stallReason) {
      var tier = state.stallTier || 0;
      if (tier >= 1 && state.microBlockRemainingSec <= 0) {
        stallBanner.classList.remove('hidden');
        if (tier >= 3) {
          stallTitle.textContent = '僵持超 120 秒 · 声震扣款 -2m 并锁热身卡';
          stallReason.textContent = '先选 1 题思维热身或 1 块具体积木，不要原地干瞪眼！';
        } else if (tier === 2) {
          stallTitle.textContent = '静止满 60 秒 · 强震+语音点名干预';
          stallReason.textContent = state.headsetConnected ? '已通过耳机语音呼唤你破冰。' : '若 Gemini Live 在线且未插耳机，语锚已语音播报拉回。';
        } else {
          stallTitle.textContent = '静止满 30 秒 · 轻震破呆提醒';
          stallReason.textContent = '别泛想大计划：直接选下面 1 块 10 分钟微动作开转。';
        }
      } else {
        stallBanner.classList.add('hidden');
      }
    }
    var anchorEl = document.getElementById('focusAnchorLabel');
    if (anchorEl) anchorEl.textContent = state.focusAnchor12 || '此刻焦点';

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
      if (modeTag) modeTag.textContent = state.mandatoryTakeover ? '点此解除接管' : '点此直接开转';
      if (digitsEl) digitsEl.innerHTML = state.selectedMinutes + '<span class="unit">m</span>';
      if (subHintEl) subHintEl.textContent = '点圆心开跑 · 拨外环调时';
    }

    var presets = document.querySelectorAll('.preset-chip');
    for (var i = 0; i < presets.length; i++) {
      var p = presets[i];
      var m = parseInt(p.getAttribute('data-min') || '0', 10);
      if (m === state.selectedMinutes) p.classList.add('active');
      else p.classList.remove('active');
    }

    var card = state.card || {};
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
      String(!!tgSigObj.scaffoldMode) + ':' + String(!!tgSigObj.awaitingFreshVariant),
      String(bpUi.stageLevel || 0) + ':' + String(!!bpUi.collapseTypingToBinaryVoice) + ':' + String(!!bpUi.showGeminiLiveRescueBtn),
      String(forceShowThinkingTyping),
      String(warmupChosenIdx),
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
        badgeEl.textContent = card.badge || '随机聚焦';
        badgeEl.style.background = card.colorHex || '#2F5AF6';
      }
      if (titleEl) titleEl.textContent = card.title || '';
      if (subEl) {
        subEl.textContent = card.subtitle || '';
        if (card.kind === 'one_quiz_spark' || card.kind === 'spaced_recall_audit' || card.kind === 'cognitive_warmup') {
          subEl.classList.add('quiz-scroll');
        } else {
          subEl.classList.remove('quiz-scroll');
        }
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
                if (ok) {
                  quizSolved = true;
                  showToast('2h 回马枪复核过关！+2m 余额');
                } else {
                  showToast(card.quizExplain ? '已记错待复考 · ' + card.quizExplain : '未答出：30 分钟后再次复核');
                }
              } else {
                if (ok) {
                  quizSolved = true;
                  showToast('答对了！点下方按钮直接开转 ' + state.selectedMinutes + 'm');
                } else {
                  showToast(card.quizExplain ? '解析：' + card.quizExplain : '再看一眼题目选项~');
                }
                if (bridge() && bridge().recordQuizAnswer) {
                  bridge().recordQuizAnswer(ok);
                }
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
        if (card.kind === 'one_thought_harvest') thoughtBox.classList.remove('hidden');
        else thoughtBox.classList.add('hidden');
      }

      renderModuleCustomBody(card);
    }

    var bankStat = document.getElementById('bankStatText');
    if (bankStat) {
      bankStat.textContent = '放风 ' + (state.breakBankMin || 0) + 'm · 今日 ' + (state.todayCompletedSlices || 0) + '/' + (state.dailyTargetSlots || 25) + ' 槽';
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
      hintEl.textContent = '当前正在运转「' + (state.focusAnchor12 || '专注切片') + '」（余 ' + mm + '分' + ss + '秒），确认直接切换还是先排入下一块？';
    }
    if (enqBtn) {
      if (actionObj && actionObj.type === 'slice') enqBtn.classList.remove('hidden');
      else enqBtn.classList.add('hidden');
    }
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
    if (bridge() && bridge().openQuizStudioFromSanctuary) {
      bridge().openQuizStudioFromSanctuary();
    } else {
      window.selectModuleKind('one_quiz_spark');
    }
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
    if (bridge() && bridge().setEnergyBand) bridge().setEnergyBand(code);
  };
  window.onActivateL0Recovery = function () {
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
    if (bridge() && bridge().applyFlexDownscale) bridge().applyFlexDownscale();
  };
  window.onApplyFlexLateralPivot = function () {
    var sel = document.getElementById('flexPivotSelect');
    var targetCode = sel ? String(sel.value || 'thinking_gym') : 'thinking_gym';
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
    showToast('语音识别已填入：' + spokenText.slice(0, 18));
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

  window.selectWheelMinutes = function (mins) {
    var next = Math.max(5, Math.min(30, parseInt(mins, 10) || 10));
    if (next !== lastSnappedMin) {
      lastSnappedMin = next;
      if (bridge() && bridge().hapticTick) bridge().hapticTick();
    }
    state.selectedMinutes = next;
    renderDom();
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
    state.focusAnchor12 = res.anchor12 || state.focusAnchor12;
    state.selectedMinutes = nextMin;
    state.card = {
      kind: 'wheel_ignite',
      badge: res.action === 'reject' ? '宪法驳回重申' : 'DS 降阶方案',
      colorHex: res.action === 'reject' ? '#C83E37' : '#0D8A6A',
      title: res.anchor12 || '先转 10 分钟物理起手',
      subtitle: res.reason || '已切到最低阻力微步',
      primaryActionLabel: '按降阶开转 ' + nextMin + 'm',
      suggestedMinutes: nextMin,
    };
    var sc = document.getElementById('spotlightCard');
    if (sc && sc.classList) {
      sc.classList.remove('spring-unfold');
      sc.classList.add('spring-unfold');
    }
    renderDom();
    showToast(res.reason || '已生成降阶方案');
  };

  window.onToggleHeadsetBriefing = function () {
    var btn = document.getElementById('headsetBriefBtn');
    if (briefingPlaying) {
      briefingPlaying = false;
      if (btn) btn.textContent = '耳机复盘';
      if (bridge() && bridge().stopHeadsetBriefing) bridge().stopHeadsetBriefing();
    } else {
      briefingPlaying = true;
      if (btn) btn.textContent = '静音停止';
      if (bridge() && bridge().playHeadsetBriefing) bridge().playHeadsetBriefing();
    }
  };

  window.onPickWarmupChoice = function (idx) {
    warmupChosenIdx = idx;
    lastRenderedCardSig = '';
    renderDom();
  };

  window.onWarmupResult = function (res) {
    warmupLastResult = res;
    if (res && !res.accepted) {
      showToast(res.feedbackHeadline || '请补全推演依据');
    } else if (res && res.accepted) {
      showToast(res.feedbackHeadline || '热身推演过关');
    }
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
    thinkingPasteFlag = false;
    forceShowThinkingTyping = false;
    lastRenderedCardSig = '';
    if (bridge() && bridge().shuffleCard) {
      bridge().shuffleCard();
    }
  };

  window.onPrimaryCardAction = function () {
    var kind = (state.card && state.card.kind) || 'wheel_ignite';
    if (kind === 'ai_landing_valve') {
      var avEl = document.getElementById('aiValveInput');
      var avText = avEl ? String(avEl.value || '').trim() : '';
      if (bridge() && bridge().submitAiLandingCompression) {
        bridge().submitAiLandingCompression(avText);
      }
      return;
    }
    if (kind === 'cognitive_warmup') {
      if (state.thinkingGym && state.thinkingGym.drill) {
        if (state.thinkingGym.scaffoldMode) {
          showToast('请先完成上方绿色双步脚手架补底（+0m）');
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
      if (bridge() && bridge().submitWarmupCase) {
        bridge().submitWarmupCase(warmupChosenIdx, rText);
      }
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

  function renderPauseFrictionUi() {
    var stepsRow = document.getElementById('pauseStepsRow');
    var hintEl = document.getElementById('pauseFrictionHint');
    var btnEl = document.getElementById('pauseConfirmTapBtn');
    if (stepsRow) {
      var h = [];
      for (var i = 0; i < 5; i++) {
        h.push('<div class="pause-step-bar ' + (i < pauseTaps ? 'done' : '') + '"></div>');
      }
      stepsRow.innerHTML = h.join('');
    }
    if (hintEl && pauseReady) {
      hintEl.textContent = pausePrompts[pauseTaps] || pausePrompts[0];
    }
    if (btnEl && pauseReady) {
      btnEl.textContent = '继续确认暂停 (' + pauseTaps + '/5)';
    }
  }

  window.onSyncPcHubNow = function () {
    if (bridge() && bridge().syncPcHubNow) bridge().syncPcHubNow();
  };
  window.onOpenUsageAccess = function () {
    if (bridge() && bridge().openUsageAccess) bridge().openUsageAccess();
  };
  window.onClearTaintedChallenge = function () {
    if (bridge() && bridge().clearTaintedChallenge) bridge().clearTaintedChallenge();
  };

  window.onTapTrialPause = function () {
    var modal = document.getElementById('pauseFrictionModal');
    if (!modal) return;
    if (pauseTimer) clearInterval(pauseTimer);
    modal.classList.remove('hidden');
    var qContainer = document.getElementById('pauseQuizContainer');
    var stepsRow = document.getElementById('pauseStepsRow');
    var btnEl = document.getElementById('pauseConfirmTapBtn');
    var hintEl = document.getElementById('pauseFrictionHint');
    var pq = state.pauseQuiz;
    if (pq && pq.stem && Array.isArray(pq.options) && pq.options.length >= 2 && qContainer) {
      if (stepsRow) stepsRow.classList.add('hidden');
      if (btnEl) btnEl.classList.add('hidden');
      if (hintEl) hintEl.textContent = '回答对这道题库真题即可立刻暂停 15 分钟：';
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
          var ok = idx === (pq.correctIndex || 0);
          b.className = 'quiz-choice ' + (ok ? 'correct' : 'wrong');
          if (ok) {
            window.closePauseFriction();
            if (bridge() && bridge().requestTrialPauseConfirmed) bridge().requestTrialPauseConfirmed();
            else if (bridge() && bridge().pauseTrialFor15m) bridge().pauseTrialFor15m();
          } else {
            showToast('答错了！再仔细看下题干或点「留在时之轮」');
          }
        };
        qContainer.appendChild(b);
      });
      return;
    }

    if (qContainer) qContainer.innerHTML = '';
    if (stepsRow) stepsRow.classList.remove('hidden');
    if (btnEl) btnEl.classList.remove('hidden');
    pauseReady = true;
    pauseTaps = 0;
    pauseLastTapMs = 0;
    if (hintEl) hintEl.textContent = '暂无题库题目：请连续清醒确认 5 步暂停。';
    renderPauseFrictionUi();
  };

  window.closePauseFriction = function () {
    if (pauseTimer) {
      clearInterval(pauseTimer);
      pauseTimer = 0;
    }
    var modal = document.getElementById('pauseFrictionModal');
    if (modal) modal.classList.add('hidden');
  };

  window.advancePauseFriction = function () {
    if (!pauseReady) {
      showToast('先等呼吸停顿结束再开始点击');
      return;
    }
    var now = Date.now();
    if (now - pauseLastTapMs < 400) {
      showToast('放慢节奏看清每步确认');
      return;
    }
    pauseLastTapMs = now;
    pauseTaps += 1;
    if (bridge() && bridge().hapticTick) bridge().hapticTick();
    if (pauseTaps >= 5) {
      window.closePauseFriction();
      if (bridge() && bridge().requestTrialPauseConfirmed) bridge().requestTrialPauseConfirmed();
      else if (bridge() && bridge().pauseTrialFor15m) bridge().pauseTrialFor15m();
      return;
    }
    renderPauseFrictionUi();
  };

  window.onReturnCockpit = function () {
    if (bridge() && bridge().returnToCockpit) bridge().returnToCockpit();
  };

  window.renderSanctuaryState = function (next) {
    if (!next || typeof next !== 'object') return;
    Object.keys(next).forEach(function (k) {
      state[k] = next[k];
    });
    if (next.card && next.card.suggestedMinutes && state.microBlockRemainingSec <= 0) {
      state.selectedMinutes = next.card.suggestedMinutes;
    }
    renderDom();
  };

  // Setup wheel touch drag
  function bindCanvasDrag() {
    var canvas = document.getElementById('wheelCanvas');
    if (!canvas) return;
    canvas.addEventListener('pointerdown', function (e) {
      draggingWheel = true;
      window.selectWheelMinutes(minutesFromPointer(e.clientX, e.clientY));
    });
    window.addEventListener('pointermove', function (e) {
      if (!draggingWheel) return;
      window.selectWheelMinutes(minutesFromPointer(e.clientX, e.clientY));
    });
    window.addEventListener('pointerup', function () {
      draggingWheel = false;
    });
  }

  // Headless verification hook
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
          colorHex: '#2F5AF6',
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

  bindCanvasDrag();
  renderDom();
})();
