(function () {
  var step = 1;
  var draft = {
    deliverable: '',
    trapCode: 'morning_scroll',
    customTrap: '',
    first10sAction: '',
    sliceMinutes: 15,
    verifyMode: 'photo_desk',
  };
  var validationError = '';
  var toastTimer = 0;

  var STEP_META = [
    '',
    '第 1 / 4 页 · 定可验收成果',
    '第 2 / 4 页 · 提前堵死翻车点',
    '第 3 / 4 页 · 缩成 10 秒动作',
    '第 4 / 4 页 · 核对并立刻触发',
  ];

  var PRESET_DELIVERABLES = [
    '行测资料分析 P14 做完 5 题并核对错因',
    '修改简历项目经历第 1 段并投出 2 个岗位',
    '用真题卷复现 2 道混合增长率并拍草稿',
  ];

  var TRAP_OPTIONS = [
    { code: 'morning_scroll', label: '一拿手机就顺手切去刷杂项 / 看资讯' },
    { code: 'gemini_text_drift', label: '跟 Gemini 一直打字聊天拖着不肯动笔' },
    { code: 'hard_question_escape', label: '卡在 1 道难题超过 90 秒就开始烦躁走神' },
    { code: 'late_night_revenge', label: '越晚越焦虑想熬夜补计划结果全崩' },
    { code: 'custom', label: '我自己写 1 句真实容易翻车的瞬间' },
  ];

  var FIRST10S_PRESETS = [
    '把手机侧放，翻开桌上真题第 1 页写第 1 行式子',
    '直接打开简历文档只改第 1 句动词指标',
    '打开刷题页先冷静做完前 2 题找手感',
  ];

  function bridge() {
    return typeof window.PlanBuilderBridge !== 'undefined' ? window.PlanBuilderBridge : null;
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
    var t = document.getElementById('pbToast');
    if (!t) return;
    t.textContent = msg;
    t.classList.remove('hidden');
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { t.classList.add('hidden'); }, 2400);
  }

  function validateDeliverableJs(raw) {
    var clean = String(raw || '').trim().replace(/\s+/g, ' ');
    if (clean.length < 6) {
      return '太虚了（不足 6 字）：写明可数个数或可拍照物件，例如「资料分析 P14 做 5 题」。';
    }
    var vague = ['学习', '看书', '刷题', '加油', '努力', '复习', '写代码', '找工作', '完成任务', '准备考试'];
    var bare = clean.replace(/[，。！？、,.!?\s]/g, '');
    if (vague.indexOf(bare) >= 0) {
      return '只写「' + clean + '」没法验收！请补上具体页码、题数或要产出的物理成品。';
    }
    if (!/([0-9]|第|页|题|道|篇|段|份|个|行|页码|简历|岗位|错题|笔记|草稿|代码|接口|P\d)/.test(clean) && clean.length < 10) {
      return '请补 1 个数量、页码或物件名称（如 P14、5 题、1 份），方便后续核销。';
    }
    return '';
  }

  function localCompilePreview() {
    if (bridge() && bridge().compilePreview) {
      try {
        var parsed = JSON.parse(bridge().compilePreview(JSON.stringify(draft)));
        if (parsed && parsed.deliverable) return parsed;
      } catch (e) {}
    }
    var action = (draft.first10sAction || '').trim() || '坐在桌前翻开第 1 页写第 1 行式子';
    var ruleMap = {
      morning_scroll: 'IF 拿起手机想顺手点开杂项 -> THEN 立刻放下并做「' + action + '」',
      gemini_text_drift: 'IF 跟 Gemini 文字连聊超 4 分钟未动笔 -> THEN 切进 Live 或停 AI 实干 10 分钟',
      hard_question_escape: 'IF 卡同一难题超 90 秒 -> THEN 写下卡点名词后先做下 1 道基础题',
      late_night_revenge: 'IF 22:30 后还想补大计划 -> THEN 只定明早 10 秒第 1 步立刻休息',
      custom: 'IF ' + (draft.customTrap || '遇到阻力走神') + ' -> THEN 立刻做「' + action + '」',
    };
    var verifyLabel = draft.verifyMode === 'quiz_6' ? '连刷 6 题快通核销' : (draft.verifyMode === 'live_verbal' ? 'Gemini Live 口述反考' : '桌面直拍成品验真');
    return {
      deliverable: draft.deliverable,
      ifThenRule: ruleMap[draft.trapCode] || ruleMap.morning_scroll,
      verifyModeLabel: verifyLabel,
      slices: [
        { title: '起手：' + action.slice(0, 24), durationMin: 10 },
        { title: '主攻：' + draft.deliverable.slice(0, 24) + ' [' + verifyLabel + ']', durationMin: draft.sliceMinutes },
        { title: '复核：沉淀 1 条错点规律', durationMin: 10 },
      ],
      geminiTriggerBrief: '【语锚单步触发指令】交付靶心：「' + draft.deliverable + '」｜红线：' + (ruleMap[draft.trapCode] || ''),
    };
  }

  function render() {
    var fill = document.getElementById('pbProgressFill');
    var meta = document.getElementById('pbStepLabel');
    var stage = document.getElementById('pbCardStage');
    if (fill) fill.style.width = (step * 25) + '%';
    if (meta) meta.textContent = STEP_META[step] || '';
    if (!stage) return;

    if (step === 1) {
      stage.innerHTML =
        '<div class="pb-kicker">STEP 01 · CONCRETE DELIVERABLE</div>' +
        '<h1 class="pb-title">今天这一轮只赢 1 件事：做完什么能直接拍照或数个数？</h1>' +
        '<p class="pb-sub">拒绝「学习/刷题/准备面试」这种空词。直接点选下方模板，或语音/手写改成你眼前的真实材料。</p>' +
        '<div class="pb-chip-grid">' +
        PRESET_DELIVERABLES.map(function (txt) {
          return '<button type="button" class="pb-option-btn' + (draft.deliverable === txt ? ' selected' : '') + '" onclick="onPickPresetDeliverable(\'' + escapeHtml(txt) + '\')">' + escapeHtml(txt) + '</button>';
        }).join('') +
        '</div>' +
        '<div class="pb-input-wrap">' +
        '<textarea id="pbDeliverableIn" class="pb-textarea" rows="2" maxlength="60" oninput="onSyncDraftField(\'deliverable\', this.value)" placeholder="写明页码/题数/成果（例：资料分析 P14 前 5 题写出草稿）">' + escapeHtml(draft.deliverable) + '</textarea>' +
        '<button type="button" class="pb-voice-btn" onclick="onVoiceField(\'deliverable\')">语音说</button>' +
        '</div>' +
        (validationError ? '<div class="pb-warn-box">' + escapeHtml(validationError) + '</div>' : '') +
        '<div class="pb-actions"><button type="button" class="pb-btn-primary" onclick="onNextFromStep1()">下一步 · 预判翻车点</button></div>';
      return;
    }

    if (step === 2) {
      stage.innerHTML =
        '<div class="pb-kicker">STEP 02 · PRE-MORTEM TRAP</div>' +
        '<h1 class="pb-title">提前排雷：今天最可能在哪个瞬间顺手滑走？</h1>' +
        '<p class="pb-sub">不是靠「我要自律」，而是把最可能跑神的那 1 秒提前绑死成 IF-THEN 逃生口令。</p>' +
        '<div class="pb-chip-grid">' +
        TRAP_OPTIONS.map(function (op) {
          return '<button type="button" class="pb-option-btn' + (draft.trapCode === op.code ? ' selected' : '') + '" onclick="onPickTrap(\'' + op.code + '\')">' + escapeHtml(op.label) + '</button>';
        }).join('') +
        '</div>' +
        (draft.trapCode === 'custom'
          ? '<input id="pbCustomTrapIn" class="pb-input" maxlength="50" oninput="onSyncDraftField(\'customTrap\', this.value)" value="' + escapeHtml(draft.customTrap) + '" placeholder="写 1 句你最容易在哪卡住/想逃" />'
          : '') +
        '<div class="pb-actions">' +
        '<button type="button" class="pb-btn-ghost" onclick="onGoStep(1)">上一页</button>' +
        '<button type="button" class="pb-btn-primary" onclick="onNextFromStep2()">下一步 · 缩成 10 秒起步</button>' +
        '</div>';
      return;
    }

    if (step === 3) {
      stage.innerHTML =
        '<div class="pb-kicker">STEP 03 · 10-SECOND IGNITION</div>' +
        '<h1 class="pb-title">缩到 10 秒内手就能碰到的第 1 步，并定好验收口径</h1>' +
        '<p class="pb-sub">选一个最小物理动作 + 本轮单块时长 + 到点用什么硬证据核销。</p>' +
        '<div class="pb-chip-grid">' +
        FIRST10S_PRESETS.map(function (txt) {
          return '<button type="button" class="pb-option-btn' + (draft.first10sAction === txt ? ' selected' : '') + '" onclick="onPickFirst10s(\'' + escapeHtml(txt) + '\')">' + escapeHtml(txt) + '</button>';
        }).join('') +
        '</div>' +
        '<div class="pb-input-wrap">' +
        '<input id="pbFirst10sIn" class="pb-input" maxlength="60" oninput="onSyncDraftField(\'first10sAction\', this.value)" value="' + escapeHtml(draft.first10sAction) + '" placeholder="或手写第 10 秒动作（如：打开 P14 写第 1 行）" />' +
        '<button type="button" class="pb-voice-btn" onclick="onVoiceField(\'first10s\')">语音说</button>' +
        '</div>' +
        '<div class="pb-step-meta">主攻时长：</div>' +
        '<div class="pb-row-chips">' +
        [10, 15, 25].map(function (m) {
          return '<button type="button" class="pb-pill' + (draft.sliceMinutes === m ? ' selected' : '') + '" onclick="onPickMinutes(' + m + ')">' + m + ' 分钟</button>';
        }).join('') +
        '</div>' +
        '<div class="pb-step-meta">到点验收方式：</div>' +
        '<div class="pb-row-chips">' +
        [
          { code: 'photo_desk', label: '直拍桌面' },
          { code: 'quiz_6', label: '连刷 6 题' },
          { code: 'live_verbal', label: 'Live 反考' },
        ].map(function (v) {
          return '<button type="button" class="pb-pill' + (draft.verifyMode === v.code ? ' selected' : '') + '" onclick="onPickVerify(\'' + v.code + '\')">' + v.label + '</button>';
        }).join('') +
        '</div>' +
        '<div class="pb-actions">' +
        '<button type="button" class="pb-btn-ghost" onclick="onGoStep(2)">上一页</button>' +
        '<button type="button" class="pb-btn-primary" onclick="onNextFromStep3()">生成今日可执行计划</button>' +
        '</div>';
      return;
    }

    var preview = localCompilePreview();
    stage.innerHTML =
      '<div class="pb-kicker">STEP 04 · READY TO EXECUTE</div>' +
      '<h1 class="pb-title">计划已压实：3 块积木 + 1 条止损红线</h1>' +
      '<div class="pb-preview-box">' +
      '<div><strong>唯一交付物：</strong>' + escapeHtml(preview.deliverable) + '</div>' +
      '<div><strong>防翻车红线：</strong>' + escapeHtml(preview.ifThenRule) + '</div>' +
      (preview.slices || []).map(function (sl, i) {
        return '<div class="pb-preview-item"><strong>积木 ' + (i + 1) + '（' + sl.durationMin + 'm）：</strong>' + escapeHtml(sl.title) + '</div>';
      }).join('') +
      '</div>' +
      '<p class="pb-sub">可直接写入今天队列并立刻开启第 1 块 10 分钟起手哨；若需要外脑帮你拆第一题，也可以带着定死的触发指令一键进 Gemini。</p>' +
      '<div class="pb-actions" style="flex-direction:column;">' +
      '<button type="button" class="pb-btn-primary" onclick="onCommitAndStart()">写入计划 · 立刻开转第 1 块</button>' +
      '<button type="button" class="pb-btn-dark" onclick="onCommitAndGemini()">写入计划 · 直投 Gemini 发问触发</button>' +
      '<button type="button" class="pb-btn-ghost" onclick="onGoStep(3)">回上一步微调</button>' +
      '</div>';
  }

  function syncVisibleInputsToDraft() {
    var dEl = document.getElementById('pbDeliverableIn');
    if (dEl) draft.deliverable = String(dEl.value || '').trim();
    var cEl = document.getElementById('pbCustomTrapIn');
    if (cEl) draft.customTrap = String(cEl.value || '').trim();
    var fEl = document.getElementById('pbFirst10sIn');
    if (fEl) draft.first10sAction = String(fEl.value || '').trim();
  }
  window.onSyncDraftField = function (field, val) {
    if (field === 'deliverable' || field === 'customTrap' || field === 'first10sAction') {
      draft[field] = String(val || '');
    }
  };
  window.onCloseBuilder = function () {
    if (bridge() && bridge().closeBuilder) bridge().closeBuilder();
  };
  window.onGoStep = function (s) {
    syncVisibleInputsToDraft();
    validationError = '';
    step = Math.max(1, Math.min(4, s));
    render();
  };
  window.onPickPresetDeliverable = function (txt) {
    draft.deliverable = txt;
    validationError = '';
    var el = document.getElementById('pbDeliverableIn');
    if (el) el.value = txt;
    render();
  };
  window.onNextFromStep1 = function () {
    syncVisibleInputsToDraft();
    var err = validateDeliverableJs(draft.deliverable);
    if (err) {
      validationError = err;
      render();
      return;
    }
    validationError = '';
    step = 2;
    render();
  };
  window.onPickTrap = function (code) {
    syncVisibleInputsToDraft();
    draft.trapCode = code;
    render();
  };
  window.onNextFromStep2 = function () {
    syncVisibleInputsToDraft();
    step = 3;
    render();
  };
  window.onPickFirst10s = function (txt) {
    draft.first10sAction = txt;
    var el = document.getElementById('pbFirst10sIn');
    if (el) el.value = txt;
    render();
  };
  window.onPickMinutes = function (m) {
    var fEl = document.getElementById('pbFirst10sIn');
    if (fEl) draft.first10sAction = String(fEl.value || '').trim();
    draft.sliceMinutes = m;
    render();
  };
  window.onPickVerify = function (v) {
    var fEl = document.getElementById('pbFirst10sIn');
    if (fEl) draft.first10sAction = String(fEl.value || '').trim();
    draft.verifyMode = v;
    render();
  };
  window.onNextFromStep3 = function () {
    var fEl = document.getElementById('pbFirst10sIn');
    if (fEl) draft.first10sAction = String(fEl.value || '').trim();
    if (!draft.first10sAction) draft.first10sAction = FIRST10S_PRESETS[0];
    step = 4;
    render();
  };
  window.onVoiceField = function (field) {
    if (bridge() && bridge().startVoiceInput) bridge().startVoiceInput(field);
    else showToast('请在输入框直接用豆包语音输入');
  };
  window.onBuilderVoiceResult = function (field, spoken) {
    if (!spoken) return;
    if (field === 'deliverable') {
      draft.deliverable = spoken;
      validationError = '';
    } else if (field === 'first10s') {
      draft.first10sAction = spoken;
    }
    render();
  };
  window.onCommitAndStart = function () {
    if (bridge() && bridge().commitAndStartSlice) {
      bridge().commitAndStartSlice(JSON.stringify(draft));
    } else {
      showToast('计划已生成');
    }
  };
  window.onCommitAndGemini = function () {
    if (bridge() && bridge().commitAndLaunchGemini) {
      bridge().commitAndLaunchGemini(JSON.stringify(draft));
    } else {
      showToast('已备好 Gemini 触发简报');
    }
  };

  render();
})();
