(function () {
  var step = 1;
  var ctx = {
    deadline: '08:30',
    breathCyclesRequired: 3,
    doneToday: false,
    tomorrowFirstStep: '',
    urgentTasks: [],
    openSlices: [],
  };

  var state = {
    sleepStatus: '0点前入睡',
    clarityScore: 3,
    avoidedTopic: '',
    trapCode: 'morning_scroll',
    verifyMode: 'handwriting_photo',
    deliverable: '',
    first10sAction: '',
    antiDriftRule: '',
    photoQualityPassed: false,
    photoQualityReason: '',
    photoSha256: '',
    photoDuplicate: false,
    photoLabel: '',
    breathCompletedSec: 0,
  };

  var verdictState = null;
  var errorText = '';
  var toastTimer = 0;

  // Breath timer state (4s inhale + 4s hold + 6s exhale = 14s per cycle)
  var breathRunning = false;
  var breathTimerId = 0;
  var breathElapsedSec = 0;
  var lastBreathCuePhase = '';

  var STEP_LABELS = [
    '',
    '第 1 / 4 步 · 呼吸与静心收拢',
    '第 2 / 4 步 · 元认知扫描与直面待办',
    '第 3 / 4 步 · 纸笔手写直拍 / 端内写定',
    '第 4 / 4 步 · 验收通过与立刻点火',
  ];

  var SLEEP_OPTIONS = ['23:30 前睡足', '00:00 前睡', '00:00 后晚睡发木', '半夜醒过一次'];
  var AVOID_PRESETS = [
    '投递 BOSS 简历 / 改项目数字',
    '啃硬骨头真题（资料/数量/申论）',
    '处理现实杂务 / 打关键电话',
    '先写第 1 行草稿不找 AI 闲聊',
  ];
  var TRAP_OPTIONS = [
    { code: 'morning_scroll', label: '一醒就顺手刷信息流 / 灰区杂项' },
    { code: 'gemini_text_drift', label: '和 Gemini 打字长聊代替真正动笔' },
    { code: 'perfection_delay', label: '总想列完美大计划，结果 1 题没做' },
    { code: 'sleep_debt', label: '脑子发木不敢碰难的，在桌前原地干耗' },
  ];

  function bridge() {
    return typeof window.MorningRitualBridge !== 'undefined' ? window.MorningRitualBridge : null;
  }

  function escapeHtml(s) {
    return String(s || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function showToast(msg) {
    var el = document.getElementById('mrToast');
    if (!el) return;
    el.textContent = msg;
    el.classList.remove('hidden');
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { el.classList.add('hidden'); }, 2600);
  }

  function stopBreathLoop() {
    breathRunning = false;
    if (breathTimerId) {
      clearInterval(breathTimerId);
      breathTimerId = 0;
    }
  }

  function breathStatusInfo() {
    var targetSec = Math.max(14, (ctx.breathCyclesRequired || 3) * 14);
    var cycleSec = breathElapsedSec % 14;
    var phaseKey = 'inhale';
    var phaseText = '慢吸气';
    var remainInPhase = 4 - cycleSec;
    if (cycleSec >= 4 && cycleSec < 8) {
      phaseKey = 'hold';
      phaseText = '静静屏息';
      remainInPhase = 8 - cycleSec;
    } else if (cycleSec >= 8) {
      phaseKey = 'exhale';
      phaseText = '缓慢呼尽';
      remainInPhase = 14 - cycleSec;
    }
    var doneCycles = Math.floor(breathElapsedSec / 14);
    return {
      targetSec: targetSec,
      doneCycles: doneCycles,
      phaseKey: phaseKey,
      phaseText: phaseText,
      remainInPhase: remainInPhase,
      completed: breathElapsedSec >= targetSec,
      escapeReady: breathElapsedSec >= 12,
    };
  }

  function updateBreathDomOnly() {
    var ring = document.getElementById('mrBreathRing');
    var phaseEl = document.getElementById('mrBreathPhase');
    var secEl = document.getElementById('mrBreathSec');
    var metaEl = document.getElementById('mrBreathMeta');
    var nextBtn = document.getElementById('mrBreathNextBtn');
    if (!ring || !phaseEl || !secEl) return;
    var info = breathStatusInfo();
    ring.className = 'mr-breath-ring ' + (breathRunning || breathElapsedSec > 0 ? info.phaseKey : '');
    if (info.completed) {
      phaseEl.textContent = '收拢完成';
      secEl.textContent = '注意力已回到眼前';
    } else if (!breathRunning && breathElapsedSec === 0) {
      phaseEl.textContent = '准备好了点下方开始';
      secEl.textContent = '4s 吸 · 4s 屏 · 6s 呼';
    } else {
      phaseEl.textContent = info.phaseText;
      secEl.textContent = info.remainInPhase + ' 秒';
    }
    if (metaEl) {
      metaEl.textContent = '已完成 ' + Math.min(info.doneCycles, ctx.breathCyclesRequired || 3) + ' / ' + (ctx.breathCyclesRequired || 3) + ' 轮呼吸（' + breathElapsedSec + 's / ' + info.targetSec + 's）';
    }
    if (nextBtn) {
      nextBtn.disabled = !info.escapeReady;
      nextBtn.textContent = info.completed
        ? '进入第 2 步 · 元认知扫描'
        : (info.escapeReady ? '已静心 12s+ · 进入第 2 步' : '请先静心呼吸满 12 秒 (' + breathElapsedSec + '/12s)');
    }
  }

  function render() {
    var fill = document.getElementById('mrProgressFill');
    var label = document.getElementById('mrStepLabel');
    var tag = document.getElementById('mrDeadlineTag');
    var stage = document.getElementById('mrStage');
    var dots = document.querySelectorAll('#mrStepDots .mr-step-dot');
    for (var di = 0; di < dots.length; di++) {
      var dotStep = di + 1;
      dots[di].className = 'mr-step-dot' + (dotStep < step ? ' done' : (dotStep === step ? ' active' : ''));
    }
    if (fill) fill.style.width = (step * 25) + '%';
    if (label) label.textContent = STEP_LABELS[step] || '';
    if (tag) tag.textContent = (ctx.deadline || '08:30') + ' 前';
    if (!stage) return;

    if (step === 1) {
      var info = breathStatusInfo();
      stage.innerHTML =
        '<div class="mr-kicker">STEP 01 · ATTENTION RE-AGGREGATION</div>' +
        '<h1 class="mr-title">先不做任何大决策，花 40 秒把飘散的注意力收拢回来</h1>' +
        '<p class="mr-sub">刚睡醒或刷完手机后，直接上大推理很容易发木。跟着节律做 3 轮深呼吸，把身体拉回眼前的桌子和纸笔。</p>' +
        '<div class="mr-breath-stage">' +
        '  <div id="mrBreathRing" class="mr-breath-ring"><div id="mrBreathPhase" class="mr-breath-phase">准备开始</div><div id="mrBreathSec" class="mr-breath-sec">4s 吸 · 4s 屏 · 6s 呼</div></div>' +
        '  <div id="mrBreathMeta" class="mr-step-meta">已完成 0 / ' + (ctx.breathCyclesRequired || 3) + ' 轮呼吸</div>' +
        '  <button type="button" class="mr-btn-dark" style="width:100%;" onclick="onToggleBreath()">' + (breathRunning ? '暂停计时' : (breathElapsedSec > 0 ? '继续呼吸节律' : '开始 3 轮定心呼吸')) + '</button>' +
        '</div>' +
        (ctx.doneToday ? '<div class="mr-ok-box">今日晨间元认知已核销过 1 次；你仍可随时重新呼吸收心或覆盖今日第 1 步。</div>' : '') +
        '<div class="mr-actions">' +
        '  <button id="mrBreathNextBtn" type="button" class="mr-btn-primary"' + (info.escapeReady ? '' : ' disabled') + ' onclick="onGoStep(2)">' +
        (info.completed ? '进入第 2 步 · 元认知扫描' : (info.escapeReady ? '已静心 12s+ · 进入第 2 步' : '请先静心呼吸满 12 秒 (' + breathElapsedSec + '/12s)')) +
        '  </button>' +
        '</div>';
      updateBreathDomOnly();
      return;
    }

    if (step === 2) {
      var pendingHtml = '';
      if (ctx.tomorrowFirstStep || (ctx.urgentTasks && ctx.urgentTasks.length) || (ctx.openSlices && ctx.openSlices.length)) {
        pendingHtml += '<div class="mr-context-box"><div class="mr-field-label">当前必须接触的现实信息（来自昨晚封账 / 队列）：</div>';
        if (ctx.tomorrowFirstStep) {
          pendingHtml += '<div class="mr-context-item">昨晚预设起手：' + escapeHtml(ctx.tomorrowFirstStep) + '</div>';
        }
        (ctx.urgentTasks || []).slice(0, 2).forEach(function (t) {
          pendingHtml += '<div class="mr-context-item">急件：' + escapeHtml(t) + '</div>';
        });
        (ctx.openSlices || []).slice(0, 2).forEach(function (s) {
          pendingHtml += '<div class="mr-context-item">待跑切片：' + escapeHtml(s) + '</div>';
        });
        pendingHtml += '</div>';
      } else {
        pendingHtml += '<div class="mr-context-box">昨晚未留预设切片，今天更需要亲手写出第 1 个具体实干动作。</div>';
      }

      stage.innerHTML =
        '<div class="mr-kicker">STEP 02 · METACOGNITIVE SCAN</div>' +
        '<h1 class="mr-title">直面今天真正在躲的事，不靠口号硬撑</h1>' +
        pendingHtml +
        '<div class="mr-field-label">昨晚入睡情况</div>' +
        '<div class="mr-tab-row">' +
        SLEEP_OPTIONS.map(function (op) {
          return '<button type="button" class="mr-pill' + (state.sleepStatus === op ? ' selected' : '') + '" onclick="onPickSleep(\'' + escapeHtml(op) + '\')">' + escapeHtml(op) + '</button>';
        }).join('') +
        '</div>' +
        '<div class="mr-field-label">此刻大脑清醒度（1 发木 — 5 清脆）</div>' +
        '<div class="mr-score-row">' +
        [1, 2, 3, 4, 5].map(function (n) {
          return '<button type="button" class="mr-pill' + (state.clarityScore === n ? ' selected' : '') + '" onclick="onPickClarity(' + n + ')">' + n + ' 分</button>';
        }).join('') +
        '</div>' +
        '<div class="mr-field-label">今天最想拖延/逃避的那件事（点选或手写）</div>' +
        '<div class="mr-chip-grid">' +
        AVOID_PRESETS.map(function (txt) {
          return '<button type="button" class="mr-option-btn' + (state.avoidedTopic === txt ? ' selected' : '') + '" onclick="onPickAvoid(\'' + escapeHtml(txt) + '\')">' + escapeHtml(txt) + '</button>';
        }).join('') +
        '</div>' +
        '<div class="mr-input-wrap">' +
        '  <input id="mrAvoidInput" class="mr-input" maxlength="60" oninput="onSyncField(\'avoidedTopic\', this.value)" value="' + escapeHtml(state.avoidedTopic) + '" placeholder="或者写一句此刻真正让你心虚不想碰的事" />' +
        '  <button type="button" class="mr-voice-btn" onclick="onVoiceField(\'avoidedTopic\')">语音说</button>' +
        '</div>' +
        '<div class="mr-field-label">最可能在哪一步翻车滑走</div>' +
        '<div class="mr-chip-grid">' +
        TRAP_OPTIONS.map(function (tr) {
          return '<button type="button" class="mr-option-btn' + (state.trapCode === tr.code ? ' selected' : '') + '" onclick="onPickTrap(\'' + tr.code + '\')">' + escapeHtml(tr.label) + '</button>';
        }).join('') +
        '</div>' +
        (errorText ? '<div class="mr-warn-box">' + escapeHtml(errorText) + '</div>' : '') +
        '<div class="mr-actions">' +
        '  <button type="button" class="mr-btn-ghost" onclick="onGoStep(1)">上一页</button>' +
        '  <button type="button" class="mr-btn-primary" onclick="onNextFromStep2()">下一步 · 纸笔 / 端内写定</button>' +
        '</div>';
      return;
    }

    if (step === 3) {
      var isPhoto = state.verifyMode === 'handwriting_photo';
      var photoBadge = '';
      if (state.photoSha256) {
        if (state.photoDuplicate) {
          photoBadge = '<div class="mr-warn-box">照片指纹重复：请现拍今天新的手写纸面，不要复用旧图。</div>';
        } else if (state.photoQualityPassed) {
          photoBadge = '<div class="mr-ok-box">手写纸面验真通过（' + escapeHtml(state.photoLabel || '笔迹清晰') + '）！补一句顶部行动锚点即可交卷。</div>';
        } else {
          photoBadge = '<div class="mr-warn-box">' + escapeHtml(state.photoQualityReason || '照片过暗或模糊，请对准手写文字重拍。') + '</div>';
        }
      }

      stage.innerHTML =
        '<div class="mr-kicker">STEP 03 · HANDWRITTEN OR TYPED COMMITMENT</div>' +
        '<h1 class="mr-title">在纸上写下今天第 1 块动作并直拍验真，或直接端内写死</h1>' +
        '<div class="mr-tab-row">' +
        '  <button type="button" class="mr-pill' + (isPhoto ? ' selected' : '') + '" onclick="onPickMode(\'handwriting_photo\')">纸笔手写直拍（推荐）</button>' +
        '  <button type="button" class="mr-pill' + (!isPhoto ? ' selected' : '') + '" onclick="onPickMode(\'typed_plan\')">端内结构化书写</button>' +
        '</div>' +
        (isPhoto
          ? '<p class="mr-sub">在手边纸张上亲手写 3 行：① 今日最先攻克的具体事项 ② 第一步 10 分钟从哪里开始 ③ 如果想逃跑就怎么做。写完后直接拍照。</p>' +
            '<div class="mr-actions">' +
            '  <button type="button" class="mr-btn-dark" onclick="onCapturePhoto()">现拍手写纸面</button>' +
            '  <button type="button" class="mr-btn-ghost" onclick="onPickPhoto()">从相册选取</button>' +
            '</div>' +
            photoBadge +
            '<div class="mr-field-label">一句话提取纸上的今日第 1 个实干动作（供桌面胶囊锁定）</div>' +
            '<div class="mr-input-wrap">' +
            '  <input id="mrDeliverableInput" class="mr-input" maxlength="60" oninput="onSyncField(\'deliverable\', this.value)" value="' + escapeHtml(state.deliverable) + '" placeholder="例：资料分析 P18 做完前 5 题 / BOSS 投出 2 个岗位" />' +
            '  <button type="button" class="mr-voice-btn" onclick="onVoiceField(\'deliverable\')">语音说</button>' +
            '</div>'
          : '<p class="mr-sub">手边没纸时，在这里把动作写死到“页码/数量/文件名”与“10 秒内手就能碰到的第一步”。</p>' +
            '<div class="mr-field-label">今日第 1 个可数交付物</div>' +
            '<div class="mr-input-wrap">' +
            '  <textarea id="mrDeliverableInput" class="mr-textarea" rows="2" maxlength="60" oninput="onSyncField(\'deliverable\', this.value)" placeholder="例：改完简历项目 1 并投递 2 家 / 做完 P14 前 5 题">' + escapeHtml(state.deliverable) + '</textarea>' +
            '  <button type="button" class="mr-voice-btn" onclick="onVoiceField(\'deliverable\')">语音说</button>' +
            '</div>' +
            '<div class="mr-field-label">10 秒内能做到的物理第一步</div>' +
            '<div class="mr-input-wrap">' +
            '  <input id="mrFirst10sInput" class="mr-input" maxlength="60" oninput="onSyncField(\'first10sAction\', this.value)" value="' + escapeHtml(state.first10sAction) + '" placeholder="例：手机侧放，翻开 P14 写第 1 行公式" />' +
            '  <button type="button" class="mr-voice-btn" onclick="onVoiceField(\'first10sAction\')">语音说</button>' +
            '</div>'
        ) +
        '<div class="mr-field-label">反漂移红线（可选，留空自动生成 IF-THEN）</div>' +
        '<input id="mrAntiDriftInput" class="mr-input" maxlength="70" oninput="onSyncField(\'antiDriftRule\', this.value)" value="' + escapeHtml(state.antiDriftRule) + '" placeholder="IF 想刷杂项 -> THEN 放下手机先做第 1 行" />' +
        (errorText ? '<div class="mr-warn-box">' + escapeHtml(errorText) + '</div>' : '') +
        '<div class="mr-actions">' +
        '  <button type="button" class="mr-btn-ghost" onclick="onGoStep(2)">上一页</button>' +
        '  <button type="button" class="mr-btn-primary" onclick="onSubmitRitual()">提交晨间验收 (+5m)</button>' +
        '</div>';
      return;
    }

    var v = verdictState || {};
    stage.innerHTML =
      '<div class="mr-kicker">STEP 04 · VERIFIED & LOCKED IN</div>' +
      '<h1 class="mr-title">晨间元认知已入库：今日首槽已锁定</h1>' +
      '<div class="mr-ok-box">' + escapeHtml(v.reason || '晨间验收已通过，已写入 Obsidian 记忆与今日首位切片。') + '</div>' +
      '<div class="mr-context-box">' +
      '  <div><strong>聚焦锚点：</strong>' + escapeHtml(v.anchor12 || state.deliverable) + '</div>' +
      '  <div><strong>首块切片：</strong>10 分钟最小起手哨（不靠意志力硬推）</div>' +
      '</div>' +
      '<div class="mr-actions" style="flex-direction:column;">' +
      '  <button type="button" class="mr-btn-primary" onclick="onStartFirstSlice()">立刻开跑第 1 个 10 分钟切片</button>' +
      '  <button type="button" class="mr-btn-dark" onclick="onLaunchLiveBrief()">带着晨间锚点简报唤起 Gemini Live</button>' +
      '  <button type="button" class="mr-btn-ghost" onclick="onCloseRitual()">返回时之轮圣殿</button>' +
      '</div>';
  }

  function syncInputs() {
    var av = document.getElementById('mrAvoidInput');
    if (av) state.avoidedTopic = String(av.value || '');
    var dv = document.getElementById('mrDeliverableInput');
    if (dv) state.deliverable = String(dv.value || '');
    var f10 = document.getElementById('mrFirst10sInput');
    if (f10) state.first10sAction = String(f10.value || '');
    var ad = document.getElementById('mrAntiDriftInput');
    if (ad) state.antiDriftRule = String(ad.value || '');
  }

  window.onMorningContextLoaded = function (jsonText) {
    try {
      var parsed = typeof jsonText === 'string' ? JSON.parse(jsonText) : jsonText;
      if (parsed && typeof parsed === 'object') {
        ctx = Object.assign(ctx, parsed);
        if (!state.deliverable && ctx.tomorrowFirstStep) {
          state.deliverable = String(ctx.tomorrowFirstStep);
        }
        render();
      }
    } catch (e) {}
  };

  window.onMorningPhotoAnalyzed = function (jsonText) {
    try {
      var res = typeof jsonText === 'string' ? JSON.parse(jsonText) : jsonText;
      if (!res) return;
      state.photoQualityPassed = !!res.usable;
      state.photoQualityReason = String(res.rejectReason || '');
      state.photoSha256 = String(res.sha256 || '');
      state.photoDuplicate = !!res.duplicate;
      state.photoLabel = String(res.qualityLabel || '');
      errorText = '';
      render();
    } catch (e) {}
  };

  window.onMorningVoiceResult = function (fieldId, text) {
    var val = String(text || '').trim();
    if (!val) return;
    if (fieldId === 'avoidedTopic' || fieldId === 'deliverable' || fieldId === 'first10sAction') {
      state[fieldId] = val;
      render();
    }
  };

  window.onToggleBreath = function () {
    if (breathRunning) {
      stopBreathLoop();
      render();
      return;
    }
    breathRunning = true;
    lastBreathCuePhase = '';
    if (!breathTimerId) {
      breathTimerId = setInterval(function () {
        if (!breathRunning) return;
        breathElapsedSec += 1;
        state.breathCompletedSec = breathElapsedSec;
        var info = breathStatusInfo();
        if (info.phaseKey !== lastBreathCuePhase) {
          lastBreathCuePhase = info.phaseKey;
          if (bridge() && bridge().vibrateBreathCue) {
            bridge().vibrateBreathCue(info.phaseKey);
          }
        }
        if (info.completed) {
          stopBreathLoop();
          if (bridge() && bridge().vibrateBreathCue) {
            bridge().vibrateBreathCue('done');
          }
          render();
          return;
        }
        updateBreathDomOnly();
      }, 1000);
    }
    render();
  };

  window.onGoStep = function (s) {
    syncInputs();
    if (s !== 1) stopBreathLoop();
    errorText = '';
    step = Math.max(1, Math.min(4, s));
    render();
  };

  window.onPickSleep = function (val) { state.sleepStatus = val; render(); };
  window.onPickClarity = function (val) { state.clarityScore = val; render(); };
  window.onPickAvoid = function (val) { state.avoidedTopic = val; errorText = ''; render(); };
  window.onPickTrap = function (val) { state.trapCode = val; render(); };
  window.onPickMode = function (mode) { syncInputs(); state.verifyMode = mode; errorText = ''; render(); };
  window.onSyncField = function (k, val) { state[k] = String(val || ''); };

  window.onNextFromStep2 = function () {
    syncInputs();
    if ((state.avoidedTopic || '').trim().length < 2) {
      errorText = '请至少选出或写出 1 件今天最容易躲避的事（不少于 2 字）。';
      render();
      return;
    }
    errorText = '';
    step = 3;
    render();
  };

  window.onCapturePhoto = function () {
    syncInputs();
    if (bridge() && bridge().captureHandwritingPhoto) bridge().captureHandwritingPhoto();
  };

  window.onPickPhoto = function () {
    syncInputs();
    if (bridge() && bridge().pickHandwritingPhoto) bridge().pickHandwritingPhoto();
  };

  window.onVoiceField = function (fieldId) {
    syncInputs();
    if (bridge() && bridge().startVoiceInput) bridge().startVoiceInput(fieldId);
  };

  window.onSubmitRitual = function () {
    syncInputs();
    if (bridge() && bridge().submitMorningRitual) {
      try {
        var raw = bridge().submitMorningRitual(JSON.stringify(state));
        var res = JSON.parse(raw);
        if (res && res.passed) {
          verdictState = res;
          errorText = '';
          step = 4;
          render();
          showToast('晨间验收通过 · +5m 存款已到账');
          return;
        }
        errorText = (res && res.reason) ? res.reason : '验收未通过，请补全信息后重试。';
        render();
      } catch (e) {
        errorText = '提交处理异常，请重试。';
        render();
      }
    }
  };

  window.onStartFirstSlice = function () {
    if (bridge() && bridge().startFirst10mSlice) {
      bridge().startFirst10mSlice((verdictState && verdictState.anchor12) || state.deliverable);
    }
  };

  window.onLaunchLiveBrief = function () {
    if (bridge() && bridge().launchGeminiLiveWithBrief) {
      bridge().launchGeminiLiveWithBrief((verdictState && verdictState.geminiLiveBrief) || state.deliverable);
    }
  };

  window.onCloseRitual = function () {
    stopBreathLoop();
    if (bridge() && bridge().closeRitual) bridge().closeRitual();
  };

  if (bridge() && bridge().loadInitialContext) {
    try {
      window.onMorningContextLoaded(bridge().loadInitialContext());
    } catch (e) {
      render();
    }
  } else {
    render();
  }
})();
