(function () {
  var state = {
    topMode: 'spar', // 'spar' (zero-lag 3-beat street-smart sparring) | 'self' (M1 -> M6 distill)
    trackTitle: '当前主线',
    targetAnchor: '先完成 1 组 10m 动作并汇报',
    headsetCoachEnabled: false,
    countsToday: { M1: 0, M2: 0, M3: 0, M4: 0, M5: 0, M6: 0 },
    initialMove: 'M1',
    totalCases: 162,
    domainFilter: '全部',
    sparringRoundsToday: 0,
    sparringCase: null,
    sparringBeat: 1, // 1 = Beat 1 scene, 2 = Beat 2 reactive pushback, 3 = Beat 3 X-ray reveal
    beat1Pick: -1,
    beat2Pick: -1,
    sparringOutcome: null,
    sparAiFollowUp: '',
    // Self M1->M6 distill state
    stage: 1,
    step1Text: '',
    activeMove: 'M2',
    pickedChoice: '',
    step2Text: '',
    newStarNodeName: '',
    recallRevealed: false,
    loadingStep2: false,
    step2Spec: null,
    settledResult: null,
    step2Attempts: 0,
    scaffoldSpec: null,
    pingPongBubble: '',
  };

  var MOVES = [
    { code: 'M1', label: '精简' },
    { code: 'M2', label: '预判' },
    { code: 'M3', label: '联想' },
    { code: 'M4', label: '提问' },
    { code: 'M5', label: '建网' },
    { code: 'M6', label: '回想' },
  ];

  var DOMAINS = ['全部', '规则人性局', '职场求职', '消费防坑', '游戏竞技', '人际边界', '生活反直觉', '公考实战'];

  function bridge() {
    return typeof window.ThinkingFlowBridge !== 'undefined' ? window.ThinkingFlowBridge : null;
  }

  function esc(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function showToast(msg) {
    var b = document.getElementById('toastBar');
    if (!b) return;
    b.textContent = msg || '';
    b.classList.remove('hidden');
    setTimeout(function () { b.classList.add('hidden'); }, 2600);
  }

  function renderHeaderControls() {
    var sBtn = document.getElementById('modeBtnSpar');
    var mBtn = document.getElementById('modeBtnSelf');
    if (sBtn) sBtn.classList.toggle('active', state.topMode === 'spar');
    if (mBtn) mBtn.classList.toggle('active', state.topMode === 'self');

    var rail = document.getElementById('graphRail');
    if (rail) {
      var activeCode = state.topMode === 'spar'
        ? (state.sparringCase && state.sparringCase.moveCode ? state.sparringCase.moveCode : 'M2')
        : (state.stage === 1 ? 'M1' : state.activeMove);
      rail.innerHTML = MOVES.map(function (m) {
        var cls = 'node-pill';
        if (state.topMode === 'spar') {
          if (m.code === activeCode) cls += ' active';
        } else {
          if (state.stage === 1 && m.code === 'M1') cls += ' active';
          else if (state.stage >= 2 && m.code === 'M1') cls += ' done';
          else if (state.stage === 2 && m.code === state.activeMove) cls += ' active';
          else if (state.stage === 3 && (m.code === 'M1' || m.code === state.activeMove)) cls += ' done';
        }
        var cnt = (state.countsToday && state.countsToday[m.code]) || 0;
        return '<button type="button" class="' + cls + '" onclick="onTapRailNode(\'' + m.code + '\')">' +
          '<small>' + m.code + (cnt > 0 ? (' · ' + cnt) : '') + '</small>' +
          '<strong>' + m.label + '</strong></button>';
      }).join('');
    }
    var hBtn = document.getElementById('headsetToggleBtn');
    if (hBtn) {
      hBtn.classList.toggle('active', !!state.headsetCoachEnabled);
      hBtn.textContent = state.headsetCoachEnabled ? '🎧开' : '🎧';
    }
  }

  function renderSparringMode(host) {
    var c = state.sparringCase;
    var domainHtml = DOMAINS.map(function (d) {
      var lbl = d === '全部' ? ('全部(' + (state.totalCases || 162) + ')') : d;
      return '<button type="button" class="domain-chip ' + (state.domainFilter === d ? 'active' : '') + '" onclick="onSelectDomain(\'' + esc(d) + '\')">' + esc(lbl) + '</button>';
    }).join('');

    var modStreak = (state.sparringRoundsToday || 0) % 3;
    var streakText = '本组 ' + modStreak + '/3 局 · 满3局自动核销1槽 (今日累计 ' + (state.sparringRoundsToday || 0) + ' 局)';

    if (!c) {
      host.innerHTML =
        '<div class="domain-strip">' + domainHtml + '</div>' +
        '<section class="stage-card">' +
        '<div class="badge-row"><span class="pill blue">实战教练局</span><span class="pill green">' + esc(streakText) + '</span></div>' +
        '<p class="stage-sub">正在从 162 题生活博弈与认知素材库抽题…</p>' +
        '<button type="button" class="btn primary" onclick="onRequestNextCase()">立刻发一局</button>' +
        '</section>';
      return;
    }

    var badgeRow =
      '<div class="badge-row">' +
      '<span class="pill blue">' + esc(c.domain) + ' · ' + esc(c.moveCode) + '</span>' +
      '<span class="pill green">' + esc(streakText) + '</span>' +
      '</div>';

    if (state.sparringBeat === 1) {
      var b1Opts = (c.beat1Options || []).map(function (opt, idx) {
        var letter = ['A', 'B', 'C'][idx] || String(idx + 1);
        return '<button type="button" class="spar-opt" onclick="onPickBeat1(' + idx + ')">' + letter + '. ' + esc(opt) + '</button>';
      }).join('');

      host.innerHTML =
        '<div class="domain-strip">' + domainHtml + '</div>' +
        '<section class="stage-card">' +
        badgeRow +
        '<div class="scene-box">' + esc(c.scene) + '</div>' +
        '<h2 class="stage-title">' + esc(c.beat1Question) + '</h2>' +
        '<div class="choice-col">' + b1Opts + '</div>' +
        '<div class="row-btns">' +
        '<button type="button" class="btn" onclick="onRequestNextCase()">换一局 ›</button>' +
        '<button type="button" class="btn blue" style="flex:1;" onclick="onSwitchTopMode(\'self\')">📝 改拆我刚做的事</button>' +
        '</div>' +
        '</section>';
      return;
    }

    if (state.sparringBeat === 2) {
      var b1Ok = state.beat1Pick === c.beat1CorrectIndex;
      var bubbleCls = b1Ok ? 'coach-bubble right' : 'coach-bubble wrong';
      var bubbleText = b1Ok ? c.coachPushbackOnRight : c.coachPushbackOnWrong;
      var b2Opts = (c.beat2Options || []).map(function (opt, idx) {
        var letter = ['A', 'B', 'C'][idx] || String(idx + 1);
        return '<button type="button" class="spar-opt" onclick="onPickBeat2(' + idx + ')">' + letter + '. ' + esc(opt) + '</button>';
      }).join('');

      host.innerHTML =
        '<div class="domain-strip">' + domainHtml + '</div>' +
        '<section class="stage-card">' +
        badgeRow +
        '<div class="locked-summary"><span>你选了：' + esc((c.beat1Options && c.beat1Options[state.beat1Pick]) || '') + '</span></div>' +
        '<div class="' + bubbleCls + '">' + esc(bubbleText) + '</div>' +
        '<div class="badge-row"><span class="pill amber">' + esc(c.beat2MoveLabel || (c.moveCode + ' 变量推演')) + '</span></div>' +
        '<h2 class="stage-title">' + esc(c.beat2Question) + '</h2>' +
        '<div class="choice-col">' + b2Opts + '</div>' +
        '</section>';
      return;
    }

    // Beat 3: X-Ray Reveal & Action Cue
    var out = state.sparringOutcome || {};
    var scoreTone = (out.score === 2) ? 'green' : ((out.score === 1) ? 'blue' : 'amber');
    var b2CorrectText = (c.beat2Options && c.beat2Options[c.beat2CorrectIndex]) || '';
    var aiExtraHtml = state.sparAiFollowUp
      ? '<div class="pingpong-bubble"><strong>🎾 AI 延伸 1 问：</strong>' + esc(state.sparAiFollowUp) + '</div>'
      : '';
    var nextLabel = (state.sparringRoundsToday > 0 && state.sparringRoundsToday % 3 === 0)
      ? '✓ 已凑满 3 局记入验收！再来下一局 ›'
      : '继续下一局 (再练 ' + (3 - ((state.sparringRoundsToday || 0) % 3)) + ' 局自动核销 1 槽) ›';

    host.innerHTML =
      '<div class="domain-strip">' + domainHtml + '</div>' +
      '<section class="stage-card">' +
      '<div class="badge-row"><span class="pill ' + scoreTone + '">' + esc(out.coachVerdictTitle || '本局复盘') + '</span><span class="pill green">' + esc(streakText) + '</span></div>' +
      '<p class="stage-sub">' + esc(out.coachFeedbackLine || '') + '</p>' +
      '<div class="xray-card"><strong>🔍 底层算账（第2拍正解：' + esc(b2CorrectText.slice(0, 42)) + '）：</strong><br/>' + esc(c.xrayMechanism) + '</div>' +
      '<div class="action-cue-box">⚡ <strong>下回第 1 反应：</strong>' + esc(c.actionCue) + '</div>' +
      aiExtraHtml +
      '<div class="row-btns">' +
      '<button type="button" class="btn" onclick="onAskAiOnSparring()">🎾 让 AI 再追问1拍</button>' +
      '<button type="button" class="btn green" onclick="onRequestNextCase()">' + esc(nextLabel) + '</button>' +
      '</div>' +
      '</section>';
  }

  function renderSelfDistillMode(host) {
    if (state.stage === 1) {
      host.innerHTML =
        '<section class="stage-card">' +
        '<div class="badge-row"><span class="pill blue">第 1 步 · M1 精简汇报</span><span class="pill">' + esc(state.trackTitle) + '</span></div>' +
        '<h2 class="stage-title">用自己的话压出 1 句核心收获 + 卡点</h2>' +
        '<p class="stage-sub">当前靶子：' + esc(state.targetAnchor) + '。支持豆包语音直接输入或粘贴，点下方抓手词不会重刷丢失光标：</p>' +
        '<div class="anchor-chips">' +
        '<button type="button" class="anchor-chip" onclick="onInsertRope(\'前因A：\')">+ 前因A：</button>' +
        '<button type="button" class="anchor-chip" onclick="onInsertRope(\'卡在B：\')">+ 卡在B：</button>' +
        '<button type="button" class="anchor-chip" onclick="onInsertRope(\'改变量后：\')">+ 改变量后：</button>' +
        '</div>' +
        '<textarea id="step1Input" class="input-box" rows="3" placeholder="例：刚才看了资料分析比重差，关键要看部分增速 a 是否大于整体增速 b，还卡在基期分母易看串…">' + esc(state.step1Text) + '</textarea>' +
        '<div class="row-btns">' +
        '<button type="button" class="btn blue" onclick="onVoiceFor(\'step1\')">🎤 语音口述</button>' +
        '<button type="button" class="btn primary" onclick="onSubmitStep1()">提交精简 → 进入下一步 ›</button>' +
        '</div>' +
        '<div style="border-top:1px dashed var(--line);padding-top:10px;display:flex;justify-content:space-between;align-items:center;gap:8px;">' +
        '<span class="stage-sub" style="font-size:12px;">只想直接刷题闭卷抽背？</span>' +
        '<button type="button" class="btn" style="padding:7px 11px;font-size:12px;" onclick="onOpenQuizSprint()">⚡ 连刷 6 题快通 (=M6回想)</button>' +
        '</div>' +
        '</section>';
      return;
    }

    if (state.stage === 2) {
      var spec = state.step2Spec || {};
      var srcBadge = spec.aiGenerated ? '✨ AI 主动抛球' : '🧠 知识图谱引擎';
      var toneMap = { M2: 'blue', M3: 'amber', M4: 'plum', M5: 'green', M6: 'terracotta' };
      var pillTone = toneMap[state.activeMove] || 'blue';
      var switcherHtml = ['M2', 'M3', 'M4', 'M5', 'M6'].map(function (c) {
        var lbl = { M2: 'M2 预判', M3: 'M3 联想', M4: 'M4 提问', M5: 'M5 建网', M6: 'M6 回想' }[c];
        return '<button type="button" class="switch-chip ' + (state.activeMove === c ? 'active' : '') + '" onclick="onSwitchStep2Move(\'' + c + '\')">' + lbl + '</button>';
      }).join('');

      var refHtml = '';
      if (spec.referenceCardTitle || spec.referenceCardBody) {
        var maskCls = (spec.isRecallMasked && !state.recallRevealed) ? 'ref-box masked' : 'ref-box';
        refHtml =
          '<div id="recallRefBox" class="' + maskCls + '">' +
          '<div style="display:flex;justify-content:space-between;align-items:center;gap:6px;margin-bottom:4px;">' +
          '<strong>' + esc(spec.referenceCardTitle || '关联底账') + '</strong>' +
          (spec.isRecallMasked ? '<button type="button" id="revealBtn" class="switch-chip" style="padding:3px 9px;font-size:11px;" onclick="onToggleRevealRecall()">' + (state.recallRevealed ? '重新盖住' : '👁 揭晓对照') + '</button>' : '') +
          '</div>' +
          '<div class="ref-body">' + esc(spec.referenceCardBody || '') + '</div>' +
          '</div>';
      }

      var choicesHtml = (spec.choices || []).map(function (ch, idx) {
        var picked = state.pickedChoice === ch;
        return '<button type="button" class="choice-btn ' + (picked ? 'picked' : '') + '" data-choice-idx="' + idx + '" onclick="onPickChoice(\'' + esc(ch).replace(/'/g, "\\'") + '\', this)">' + (picked ? '✓ ' : '') + esc(ch) + '</button>';
      }).join('');

      var scaffoldHtml = '';
      if (state.scaffoldSpec && state.scaffoldSpec.scaffoldDowngraded) {
        var sBtns = (state.scaffoldSpec.scaffoldOptions || []).map(function (opt) {
          var pickedS = state.pickedChoice === opt;
          var shortOpt = opt.replace(/^台阶:/, '');
          return '<button type="button" class="choice-btn ' + (pickedS ? 'picked' : '') + '" onclick="onPickScaffoldOption(\'' + esc(opt).replace(/'/g, "\\'") + '\')">' + (pickedS ? '✓ ' : '👉 ') + esc(shortOpt) + '</button>';
        }).join('');
        scaffoldHtml =
          '<div class="scaffold-box">' +
          '<div class="scaffold-head">🛟 ' + esc(state.scaffoldSpec.scaffoldPrompt || '已连卡 2 次，自动降档给台阶：点 1 项直接过关') + '</div>' +
          sBtns +
          '</div>';
      }

      var pingPongHtml = state.pingPongBubble
        ? '<div class="pingpong-bubble"><strong>🎾 教练追问：</strong>' + esc(state.pingPongBubble) + '</div>'
        : '';

      var m5Extra = state.activeMove === 'M5'
        ? '<input id="starNodeInput" class="input-box" style="padding:9px 11px;font-size:13px;" value="' + esc(state.newStarNodeName) + '" placeholder="可选：新建或指定星图节点名（如：资料分析比重陷阱）" />'
        : '';

      host.innerHTML =
        '<section class="stage-card">' +
        '<div class="locked-summary" onclick="onBackToStep1()"><span>✓ M1 精简：' + esc((state.step1Text || '').slice(0, 26)) + '</span><span>改写 ›</span></div>' +
        '<div class="move-switcher">' + switcherHtml + '</div>' +
        '<div class="badge-row"><span class="pill ' + pillTone + '">' + esc(spec.sotaTag || (state.activeMove + ' 联动思考')) + '</span><span class="pill amber">' + srcBadge + '</span></div>' +
        (state.loadingStep2
          ? '<p class="stage-sub">正在联动历史记忆 / AI 教练生成本拍追问…</p>'
          : '<h2 class="stage-title">' + esc(spec.prompt || '') + '</h2>' +
            '<p class="stage-sub">' + esc(spec.hint || '') + '</p>' +
            refHtml +
            (choicesHtml ? '<div class="choice-col" id="selfChoiceCol">' + choicesHtml + '</div>' : '') +
            scaffoldHtml +
            pingPongHtml +
            m5Extra +
            '<textarea id="step2Input" class="input-box" rows="2" placeholder="用 1 句大白话作答（≥6字，支持语音直接口述）">' + esc(state.step2Text) + '</textarea>' +
            '<div class="row-btns">' +
            '<button type="button" class="btn blue" onclick="onVoiceFor(\'step2\')">🎤 语音</button>' +
            '<button type="button" class="btn" onclick="onRequestPingPong()">🎾 再追问1拍</button>' +
            '<button type="button" class="btn green" onclick="onSubmitStep2()">过关核销 ✓</button>' +
            '</div>') +
        '</section>';
      return;
    }

    var res = state.settledResult || {};
    host.innerHTML =
      '<section class="stage-card">' +
      '<div class="badge-row"><span class="pill green">✓ 本轮联动验收已核销落袋</span><span class="pill blue">M1 → ' + esc(state.activeMove) + '</span></div>' +
      '<h2 class="stage-title">' + esc(res.headline || '思考图谱 +1 槽 · 已同步记忆与星图') + '</h2>' +
      '<div class="ref-box"><strong>本次沉淀动作：</strong><br/>' + esc(res.takeawayRule || '') + '</div>' +
      '<p class="stage-sub">' + esc(res.bankNote || '已记入今日验收槽与 FSRS 未来回想队列，并尝试推送电脑端 Obsidian 待审区。') + '</p>' +
      '<div class="row-btns">' +
      '<button type="button" class="btn blue" onclick="onContinueAnotherMove()">继续加练 1 拍 ›</button>' +
      '<button type="button" class="btn primary" onclick="onGoBack()">完成返回主页</button>' +
      '</div>' +
      '</section>';
  }

  function renderStage() {
    renderHeaderControls();
    var host = document.getElementById('stageHost');
    if (!host) return;
    if (state.topMode === 'spar') {
      renderSparringMode(host);
    } else {
      renderSelfDistillMode(host);
    }
  }

  window.onSwitchTopMode = function (mode) {
    state.topMode = mode === 'self' ? 'self' : 'spar';
    renderStage();
    if (state.topMode === 'spar' && !state.sparringCase) {
      window.onRequestNextCase();
    }
  };

  window.onSelectDomain = function (dom) {
    state.domainFilter = dom || '全部';
    window.onRequestNextCase();
  };

  window.onRequestNextCase = function (moveOverride) {
    state.sparringBeat = 1;
    state.beat1Pick = -1;
    state.beat2Pick = -1;
    state.sparringOutcome = null;
    state.sparAiFollowUp = '';
    if (bridge() && bridge().loadNextSparringCase) {
      bridge().loadNextSparringCase(state.domainFilter || '全部', moveOverride || '');
    }
  };

  window.onSparringCaseLoaded = function (caseObj) {
    if (!caseObj || !caseObj.id) return;
    state.sparringCase = caseObj;
    state.sparringBeat = 1;
    state.beat1Pick = -1;
    state.beat2Pick = -1;
    state.sparringOutcome = null;
    state.sparAiFollowUp = '';
    renderStage();
  };

  window.onPickBeat1 = function (idx) {
    state.beat1Pick = idx;
    state.sparringBeat = 2;
    renderStage();
  };

  window.onPickBeat2 = function (idx) {
    state.beat2Pick = idx;
    if (!state.sparringCase) return;
    if (bridge() && bridge().recordSparringOutcome) {
      bridge().recordSparringOutcome(state.sparringCase.id, state.beat1Pick, idx);
    }
  };

  window.onSparringOutcomeRecorded = function (res) {
    state.sparringOutcome = res || null;
    if (res && typeof res.sparringRoundsToday === 'number') {
      state.sparringRoundsToday = res.sparringRoundsToday;
    } else {
      state.sparringRoundsToday = (state.sparringRoundsToday || 0) + 1;
    }
    if (res && res.countsToday) state.countsToday = res.countsToday;
    if (res && res.creditedSlotToast) showToast(res.creditedSlotToast);
    state.sparringBeat = 3;
    renderStage();
  };

  window.onAskAiOnSparring = function () {
    var c = state.sparringCase;
    if (!c) return;
    if (bridge() && bridge().requestPingPongFollowUp) {
      showToast('正在向 AI 教练讨教延伸 1 问…');
      bridge().requestPingPongFollowUp(c.moveCode || 'M2', c.scene, c.actionCue || '');
    }
  };

  window.onGoBack = function () {
    if (bridge() && bridge().goBack) bridge().goBack();
  };

  window.onOpenQuizSprint = function () {
    if (bridge() && bridge().openQuizSprint) bridge().openQuizSprint();
  };

  window.onToggleHeadset = function () {
    if (bridge() && bridge().toggleHeadsetCoach) {
      state.headsetCoachEnabled = !!bridge().toggleHeadsetCoach();
      renderHeaderControls();
    }
  };

  window.onSpeakStep = function () {
    var txt = '';
    if (state.topMode === 'spar' && state.sparringCase) {
      txt = state.sparringBeat === 1
        ? (state.sparringCase.scene + '。' + state.sparringCase.beat1Question)
        : (state.sparringBeat === 2 ? state.sparringCase.beat2Question : state.sparringCase.actionCue);
    } else {
      txt = state.stage === 1
        ? ('第1步精简汇报，针对' + state.targetAnchor + '，用自己的话讲1句核心结论和卡点。')
        : (state.step2Spec && state.step2Spec.prompt ? state.step2Spec.prompt : '');
    }
    if (txt && bridge() && bridge().speakPrompt) bridge().speakPrompt(txt);
  };

  window.onVoiceFor = function (target) {
    if (bridge() && bridge().startVoiceInput) bridge().startVoiceInput(target);
  };

  window.onThinkingFlowVoiceText = function (target, spoken) {
    if (target === 'step1') {
      var el1 = document.getElementById('step1Input');
      state.step1Text = (el1 && el1.value.trim() ? el1.value.trim() + '，' : '') + spoken;
      if (el1) el1.value = state.step1Text;
    } else {
      var el2 = document.getElementById('step2Input');
      state.step2Text = (el2 && el2.value.trim() ? el2.value.trim() + '，' : '') + spoken;
      if (el2) el2.value = state.step2Text;
    }
    showToast('已填入语音内容');
  };

  window.onTapRailNode = function (code) {
    if (state.topMode === 'spar') {
      window.onRequestNextCase(code);
      return;
    }
    if (code === 'M1') {
      state.stage = 1;
      renderStage();
      return;
    }
    if (!state.step1Text || state.step1Text.length < 8) {
      showToast('先写 1 句 M1 精简汇报，再点亮 ' + code);
      return;
    }
    window.onSwitchStep2Move(code);
  };

  window.onBackToStep1 = function () {
    state.stage = 1;
    renderStage();
  };

  window.onInsertRope = function (prefix) {
    var el1 = document.getElementById('step1Input');
    var cur = el1 ? String(el1.value || '') : (state.step1Text || '');
    var sep = cur.trim().length > 0 ? '\n' : '';
    state.step1Text = cur + sep + prefix;
    if (el1) {
      el1.value = state.step1Text;
      el1.focus();
    }
  };

  window.onSubmitStep1 = function () {
    var el = document.getElementById('step1Input');
    var txt = el ? String(el.value || '').trim() : state.step1Text;
    state.step1Text = txt;
    if (bridge() && bridge().submitStep1Distill) {
      bridge().submitStep1Distill(txt, state.initialMove || '');
    }
  };

  window.onStep1Accepted = function (recommendedMove, cleanText) {
    state.step1Text = cleanText;
    state.activeMove = recommendedMove || 'M2';
    state.pickedChoice = '';
    state.step2Text = '';
    state.step2Attempts = 0;
    state.scaffoldSpec = null;
    state.pingPongBubble = '';
    state.recallRevealed = false;
    state.loadingStep2 = true;
    state.stage = 2;
    renderStage();
    if (bridge() && bridge().requestStep2ForMove) {
      bridge().requestStep2ForMove(state.activeMove, state.step1Text);
    }
  };

  window.onStep1Rejected = function (reason) {
    showToast(reason || '再补充几个具体字');
  };

  window.onSwitchStep2Move = function (code) {
    state.activeMove = code;
    state.pickedChoice = '';
    state.step2Text = '';
    state.step2Attempts = 0;
    state.scaffoldSpec = null;
    state.pingPongBubble = '';
    state.recallRevealed = false;
    state.loadingStep2 = true;
    state.stage = 2;
    renderStage();
    if (bridge() && bridge().requestStep2ForMove) {
      bridge().requestStep2ForMove(code, state.step1Text);
    }
  };

  window.onStep2SpecLoaded = function (specObj) {
    state.loadingStep2 = false;
    state.step2Spec = specObj || null;
    if (specObj && specObj.moveCode) state.activeMove = specObj.moveCode;
    renderStage();
  };

  // In-place DOM class update prevents tearing down <textarea> IME InputConnection while typing!
  window.onPickChoice = function (ch, btnEl) {
    state.pickedChoice = ch;
    var col = document.getElementById('selfChoiceCol');
    if (col) {
      var btns = col.querySelectorAll('.choice-btn');
      var specChoices = (state.step2Spec && state.step2Spec.choices) || [];
      for (var i = 0; i < btns.length; i++) {
        var rawTxt = specChoices[i] || btns[i].textContent.replace(/^✓\s*/, '');
        var isPicked = rawTxt === ch || btns[i] === btnEl;
        btns[i].classList.toggle('picked', isPicked);
        btns[i].textContent = (isPicked ? '✓ ' : '') + rawTxt;
      }
    }
  };

  window.onToggleRevealRecall = function () {
    state.recallRevealed = !state.recallRevealed;
    var box = document.getElementById('recallRefBox');
    var btn = document.getElementById('revealBtn');
    if (box) box.classList.toggle('masked', !state.recallRevealed);
    if (btn) btn.textContent = state.recallRevealed ? '重新盖住' : '👁 揭晓对照';
  };

  window.onSubmitStep2 = function () {
    var el = document.getElementById('step2Input');
    var sn = document.getElementById('starNodeInput');
    state.step2Text = el ? String(el.value || '').trim() : state.step2Text;
    state.newStarNodeName = sn ? String(sn.value || '').trim() : state.newStarNodeName;
    if (bridge() && bridge().submitStep2AndSettle) {
      bridge().submitStep2AndSettle(
        state.activeMove,
        state.step1Text,
        state.step2Text,
        state.pickedChoice,
        state.newStarNodeName,
        state.step2Attempts || 0
      );
    }
  };

  window.onPickScaffoldOption = function (opt) {
    state.pickedChoice = opt;
    if (bridge() && bridge().submitStep2AndSettle) {
      bridge().submitStep2AndSettle(
        state.activeMove,
        state.step1Text,
        state.step2Text || '',
        opt,
        state.newStarNodeName || '',
        state.step2Attempts || 0
      );
    }
  };

  window.onRequestPingPong = function () {
    var el = document.getElementById('step2Input');
    state.step2Text = el ? String(el.value || '').trim() : state.step2Text;
    if (bridge() && bridge().requestPingPongFollowUp) {
      showToast('正在请求教练再追问 1 拍…');
      bridge().requestPingPongFollowUp(state.activeMove, state.step1Text, state.step2Text);
    }
  };

  window.onThinkingPingPongReply = function (msg) {
    if (state.topMode === 'spar') {
      state.sparAiFollowUp = String(msg || '');
    } else {
      state.pingPongBubble = String(msg || '');
    }
    renderStage();
  };

  window.onStep2Verdict = function (res) {
    if (!res) return;
    if (!res.accepted) {
      state.step2Attempts = (state.step2Attempts || 0) + 1;
      if (res.scaffoldDowngraded) {
        state.scaffoldSpec = res;
        renderStage();
      }
      showToast(res.reason || '再写 1 句具体推理');
      return;
    }
    state.step2Attempts = 0;
    state.scaffoldSpec = null;
    state.settledResult = res;
    if (res.countsToday) state.countsToday = res.countsToday;
    state.stage = 3;
    renderStage();
  };

  window.onContinueAnotherMove = function () {
    var order = ['M2', 'M3', 'M4', 'M5', 'M6'];
    var idx = order.indexOf(state.activeMove);
    var nextCode = order[(idx + 1) % order.length];
    window.onSwitchStep2Move(nextCode);
  };

  window.renderThinkingFlowInit = function (initObj) {
    if (!initObj || typeof initObj !== 'object') return;
    Object.keys(initObj).forEach(function (k) { state[k] = initObj[k]; });
    renderStage();
  };

  renderStage();
})();
