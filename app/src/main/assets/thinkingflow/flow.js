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
    firstRecallDraft: null,
    loadingStep2: false,
    step2Spec: null,
    settledResult: null,
    step2Attempts: 0,
    scaffoldSpec: null,
    pingPongBubble: '',
    sheetOpen: false,
    resumeTopic: '',
    probeId: 0,
    probeDraft: '',
    probeMode: '',
    firstBeat: null,
    liveOpening: false,
    transitionDir: 'next',
  };

  var MOVES = [
    { code: 'M1', label: '精简' },
    { code: 'M2', label: '预判' },
    { code: 'M3', label: '联想' },
    { code: 'M4', label: '提问' },
    { code: 'M5', label: '建网' },
    { code: 'M6', label: '回想' },
  ];

  var MOVE_NAMES = {
    M1: 'M1 精简',
    M2: 'M2 预判',
    M3: 'M3 联想',
    M4: 'M4 提问',
    M5: 'M5 建网',
    M6: 'M6 回想',
  };

  var DOMAINS = ['全部', '规则人性局', '职场求职', '消费防坑', '游戏竞技', '人际边界', '生活反直觉', '公考实战'];

  // Crisp monochrome Lucide-style inline SVGs (no external URLs)
  var ICONS = {
    target: '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1.5"/></svg>',
    mic: '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3Z"/><path d="M19 10v2a7 7 0 0 1-14 0v-2"/><line x1="12" x2="12" y1="19" y2="22"/></svg>',
    arrowRight: '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12h14"/><path d="m12 5 7 7-7 7"/></svg>',
    refresh: '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8"/><path d="M21 3v5h-5"/><path d="M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16"/><path d="M8 16H3v5"/></svg>',
    eye: '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2 12s3-7 10-7 10 7 10 7-3 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>',
    check: '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M20 6 9 17l-5-5"/></svg>',
    chat: '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z"/></svg>',
    bolt: '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M13 2 3 14h9l-1 8 10-12h-9l1-8z"/></svg>',
    headset: '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 14h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a9 9 0 0 1 18 0v7a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3"/></svg>',
    lifebuoy: '<svg class="ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="10"/><circle cx="12" cy="12" r="4"/><path d="m4.93 4.93 4.24 4.24"/><path d="m14.83 14.83 4.24 4.24"/><path d="m14.83 9.17 4.24-4.24"/><path d="m4.93 19.07 4.24-4.24"/></svg>',
  };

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
    if (!b || !b.classList) return;
    b.textContent = msg || '';
    b.classList.remove('hidden');
    setTimeout(function () {
      if (b.classList) b.classList.add('hidden');
    }, 2600);
  }

  function updateProgressHeader() {
    var fill = document.getElementById('stepProgressFill');
    var meta = document.getElementById('stepMetaLabel');
    var pct = '33%';
    var label = '01 / 03 · 盯住现场';

    if (state.topMode === 'spar') {
      var c = state.sparringCase;
      var moveCode = (c && c.moveCode) ? c.moveCode : 'M2';
      var dom = (c && c.domain) ? c.domain : (state.domainFilter || '实战');
      if (state.sparringBeat === 1) {
        pct = '33%';
        label = '01 / 03 · ' + dom + ' · ' + (MOVE_NAMES[moveCode] || moveCode);
      } else if (state.sparringBeat === 2) {
        pct = '66%';
        label = '02 / 03 · 教练接球追问';
      } else {
        pct = '100%';
        label = '03 / 03 · 底层算账 · 本组 ' + ((state.sparringRoundsToday || 0) % 3) + '/3';
      }
    } else {
      if (state.stage === 1) {
        pct = '33%';
        label = '01 / 03 · 钉死下一步 · ' + (state.trackTitle || '当前主线');
      } else if (state.stage === 2) {
        var step = state.step2Spec || {};
      var pos = step.position || (state.firstBeat ? (state.firstBeat.result.position || 1) + 1 : 1);
      var cap = step.limit || (state.firstBeat && state.firstBeat.result.limit) || 2;
      pct = Math.min(95, Math.round(33 + 62 * pos / cap)) + '%';
      label = '第 ' + pos + ' / ' + cap + ' 拍 · ' + (step.role === 'ask' ? '我来提问' : step.role === 'reply' ? '我先试答' : MOVE_NAMES[state.activeMove] || state.activeMove);
      } else {
        pct = '100%';
        label = '已保存 · 可以停在这里';
      }
    }

    if (fill && fill.style) fill.style.width = pct;
    if (meta) meta.textContent = label;
  }

  function renderHeaderControls() {
    updateProgressHeader();

    var sBtn = document.getElementById('modeBtnSpar');
    var mBtn = document.getElementById('modeBtnSelf');
    if (sBtn && sBtn.classList) sBtn.classList.toggle('active', state.topMode === 'spar');
    if (mBtn && mBtn.classList) mBtn.classList.toggle('active', state.topMode === 'self');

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

    var domSec = document.getElementById('sheetDomainSection');
    if (domSec && domSec.classList) {
      domSec.classList.toggle('hidden', state.topMode !== 'spar');
    }

    var domStrip = document.getElementById('sheetDomainStrip');
    if (domStrip) {
      domStrip.innerHTML = DOMAINS.map(function (d) {
        var lbl = d === '全部' ? ('全部(' + (state.totalCases || 162) + ')') : d;
        return '<button type="button" class="domain-chip ' + (state.domainFilter === d ? 'active' : '') + '" onclick="onSelectDomain(\'' + esc(d) + '\')">' + esc(lbl) + '</button>';
      }).join('');
    }

    var hBtn = document.getElementById('headsetToggleBtn');
    if (hBtn) {
      if (hBtn.classList) hBtn.classList.toggle('active', !!state.headsetCoachEnabled);
      hBtn.innerHTML = ICONS.headset + (state.headsetCoachEnabled ? '<span>开</span>' : '');
    }

    var backdrop = document.getElementById('deckSheetBackdrop');
    var sheet = document.getElementById('deckSheet');
    if (backdrop && backdrop.classList) backdrop.classList.toggle('hidden', !state.sheetOpen);
    if (sheet && sheet.classList) sheet.classList.toggle('hidden', !state.sheetOpen);
  }

  function cardAnimClass() {
    return state.transitionDir === 'prev' ? 'anim-prev' : 'anim-next';
  }

  function renderSparringMode(host) {
    var c = state.sparringCase;
    var anim = cardAnimClass();
    var modStreak = (state.sparringRoundsToday || 0) % 3;
    var streakText = '本组 ' + modStreak + '/3 局 · 练习不核销 (累计 ' + (state.sparringRoundsToday || 0) + ' 局)';

    if (!c) {
      host.innerHTML =
        '<section class="stage-card ' + anim + '">' +
        '<div class="badge-row"><span class="pill blue">实战教练卡</span><span class="pill green">' + esc(streakText) + '</span></div>' +
        '<h2 class="stage-title">正在抽取 1 张现场博弈卡…</h2>' +
        '<p class="stage-sub">从 162 题生活博弈与认知素材库中抽题，一页只练 1 拍。</p>' +
        '<button type="button" class="btn primary" onclick="onRequestNextCase()">立刻发一张卡 ' + ICONS.arrowRight + '</button>' +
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
        '<section class="stage-card ' + anim + '">' +
        '<div class="mini-mission-strip">' +
        '<span>' + ICONS.target + ' 眼前主线：' + esc(state.targetAnchor) + '</span>' +
        '<button type="button" class="mini-link-btn" onclick="onSwitchTopMode(\'self\')">推进计划 ' + ICONS.arrowRight + '</button>' +
        '</div>' +
        badgeRow +
        '<div class="scene-box">' + esc(c.scene) + '</div>' +
        '<h2 class="stage-title">' + esc(c.beat1Question) + '</h2>' +
        '<div class="choice-col">' + b1Opts + '</div>' +
        '<div class="row-btns">' +
        '<button type="button" class="btn" onclick="onRequestNextCase()">' + ICONS.refresh + ' 换一卡</button>' +
        '<button type="button" class="btn blue" style="flex:1;" onclick="onToggleDeckSheet(true)">切换维度 / 领域</button>' +
        '</div>' +
        '</section>';
      return;
    }

    if (state.sparringBeat === 2) {
      var b1Ok = state.beat1Pick === c.beat1CorrectIndex;
      var bubbleCls = b1Ok ? 'coach-bubble coach-slide-up right' : 'coach-bubble coach-slide-up wrong';
      var bubbleText = b1Ok ? c.coachPushbackOnRight : c.coachPushbackOnWrong;
      var b2Opts = (c.beat2Options || []).map(function (opt, idx) {
        var letter = ['A', 'B', 'C'][idx] || String(idx + 1);
        return '<button type="button" class="spar-opt" onclick="onPickBeat2(' + idx + ')">' + letter + '. ' + esc(opt) + '</button>';
      }).join('');

      host.innerHTML =
        '<section class="stage-card ' + anim + '">' +
        badgeRow +
        '<div class="locked-summary"><span>你刚选：' + esc((c.beat1Options && c.beat1Options[state.beat1Pick]) || '') + '</span></div>' +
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
      ? '<div class="pingpong-bubble coach-slide-up"><strong>AI 延伸 1 问：</strong>' + esc(state.sparAiFollowUp) + '</div>'
      : '';
    var nextLabel = (state.sparringRoundsToday > 0 && state.sparringRoundsToday % 3 === 0)
      ? '已练 3 局 · 翻到下一卡'
      : '翻到下一卡（差 ' + (3 - ((state.sparringRoundsToday || 0) % 3)) + ' 局）';

    host.innerHTML =
      '<section class="stage-card ' + anim + '">' +
      '<div class="badge-row"><span class="pill ' + scoreTone + '">' + esc(out.coachVerdictTitle || '本局复盘') + '</span><span class="pill green">' + esc(streakText) + '</span></div>' +
      '<p class="stage-sub">' + esc(out.coachFeedbackLine || '') + '</p>' +
      '<div class="xray-card"><strong>底层算账（第 2 拍正解：' + esc(b2CorrectText.slice(0, 42)) + '）：</strong><br/>' + esc(c.xrayMechanism) + '</div>' +
      '<div class="action-cue-box"><strong>下回第 1 反应：</strong>' + esc(c.actionCue) + '</div>' +
      aiExtraHtml +
      '<div class="row-btns">' +
      '<button type="button" class="btn" onclick="onAskAiOnSparring()">' + ICONS.chat + ' 让 AI 追问 1 拍</button>' +
      '<button type="button" class="btn green" onclick="onRequestNextCase()">' + esc(nextLabel) + ' ' + ICONS.arrowRight + '</button>' +
      '</div>' +
      '</section>';
  }

  function renderSelfDistillMode(host) {
    var anim = cardAnimClass();

    if (state.stage === 1) {
      host.innerHTML =
        '<section class="stage-card ' + anim + '">' +
        '<div class="plan-anchor-card"' + (state.resumeTopic ? ' role="button" tabindex="0" onclick="onResumeTrail()" onkeydown="activateCard(event,this)"' : '') + '>' +
        '<div class="plan-anchor-head"><span>ACTIVE PLAN TARGET · 眼前靶心</span><span>' + esc(state.trackTitle) + '</span></div>' +
        '<div class="plan-anchor-body">' + esc(state.targetAnchor) + (state.resumeTopic ? ' · 点此续上「' + esc(state.resumeTopic.slice(0,24)) + '」' : '') + '</div>' +
        '</div>' +
        '<div class="badge-row"><span class="pill blue">第 1 步 · M1 精简定锚</span><button type="button" class="mini-link-btn" onclick="onSwitchTopMode(\'spar\')">切去热身对练 ' + ICONS.arrowRight + '</button></div>' +
        '<h2 class="stage-title">你实际看到的哪一点最值得往下想？</h2>' +
        '<div class="anchor-chips">' +
        '<button type="button" class="anchor-chip" onclick="onInsertRope(\'我看到的是\')">+ 我看到的</button>' +
        '<button type="button" class="anchor-chip" onclick="onInsertRope(\'我猜\')">+ 我的推断</button>' +
        '<button type="button" class="anchor-chip" onclick="onInsertRope(\'还不知道\')">+ 尚不确定</button>' +
        '</div>' +
        '<textarea id="step1Input" class="input-box" rows="3" placeholder="例：刚才看资料分析比重差，关键要看部分增速 a 是否大于整体增速 b，卡在基期分母容易看串…">' + esc(state.step1Text) + '</textarea>' +
        '<div class="row-btns">' +
        '<button type="button" class="btn blue" onclick="onVoiceFor(\'step1\')">' + ICONS.mic + ' 语音口述</button>' +
        '<button type="button" class="btn primary" onclick="onSubmitStep1()">接下一问 ' + ICONS.arrowRight + '</button>' +
        '</div>' +
        '<div class="footer-quiet-row">' +
        '<span class="stage-sub" style="font-size:12.5px;">只想直接闭卷刷题抽背？</span>' +
        '<button type="button" class="btn" style="min-height:38px;padding:6px 11px;font-size:12.5px;" onclick="onOpenQuizSprint()">' + ICONS.bolt + ' 连刷 6 题快通 (=M6)</button>' +
        '</div>' +
        '</section>';
      return;
    }

    if (state.stage === 2) {
      var spec = state.step2Spec || {};
      var srcBadge = state.firstBeat
        ? '<button type="button" class="pill pill-action amber" onclick="onEndRally()">先停在上一拍</button>'
        : '<span class="pill amber">只答一句</span>';
      var toneMap = { M2: 'blue', M3: 'amber', M4: 'plum', M5: 'green', M6: 'terracotta' };
      var pillTone = toneMap[state.activeMove] || 'blue';

      var refHtml = '';
      if (spec.referenceCardTitle || spec.referenceCardBody) {
        var maskCls = (spec.isRecallMasked && !state.recallRevealed) ? 'ref-box masked' : 'ref-box';
        refHtml =
          '<div id="recallRefBox" class="' + maskCls + '">' +
          '<div style="display:flex;justify-content:space-between;align-items:center;gap:6px;margin-bottom:4px;">' +
          '<strong>' + esc(spec.referenceCardTitle || '关联底账') + '</strong>' +
          (spec.isRecallMasked ? '<button type="button" id="revealBtn" class="switch-chip" onclick="onToggleRevealRecall()">' + ICONS.eye + ' <span>' + (state.recallRevealed ? '重新盖住' : '揭晓对照') + '</span></button>' : '') +
          '</div>' +
          '<div class="ref-body">' + esc(spec.isRecallMasked && !state.recallRevealed ? '先说出自己的版本' : spec.referenceCardBody || '') + '</div>' +
          '</div>';
      }

      var choicesHtml = (spec.choices || []).map(function (ch, idx) {
        var picked = state.pickedChoice === ch;
        return '<button type="button" class="choice-btn ' + (picked ? 'picked' : '') + '" data-choice-idx="' + idx + '" onclick="onChooseIndex(' + idx + ',this)">' + (picked ? '✓ ' : '') + esc(ch) + '</button>';
      }).join('');

      var scaffoldHtml = '';
      if (state.scaffoldSpec && state.scaffoldSpec.scaffoldDowngraded) {
        var sBtns = (state.scaffoldSpec.scaffoldOptions || []).map(function (opt, idx) {
          var pickedS = state.pickedChoice === opt;
          var shortOpt = opt.replace(/^台阶:/, '');
          return '<button type="button" class="choice-btn ' + (pickedS ? 'picked' : '') + '" onclick="onScaffoldIndex(' + idx + ')">' + (pickedS ? '✓ ' : '→ ') + esc(shortOpt) + '</button>';
        }).join('');
        scaffoldHtml =
          '<div class="scaffold-box coach-slide-up">' +
          '<div class="scaffold-head">' + ICONS.lifebuoy + ' <span>' + esc(state.scaffoldSpec.scaffoldPrompt || '已连卡 2 次，自动降档给台阶：点 1 项记入练习') + '</span></div>' +
          sBtns +
          '</div>';
      }

      var m5Extra = state.activeMove === 'M5'
        ? '<input id="starNodeInput" class="input-box" style="padding:9px 11px;font-size:13.5px;" value="' + esc(state.newStarNodeName) + '" placeholder="可选：新建或指定星图节点名（如：资料分析比重陷阱）" />'
        : '';

      host.innerHTML =
        '<section class="stage-card ' + anim + '">' +
        '<div class="locked-summary" onclick="onBackToStep1()"><span>卡 1：' + (spec.isRecallMasked ? '先回想，后对照' : esc((state.step1Text || '').slice(0, 26))) + '</span><span>改写 ›</span></div>' +
        '<div class="badge-row">' +
        '<button type="button" class="pill pill-action ' + pillTone + '" onclick="onToggleDeckSheet(true)">' + esc(MOVE_NAMES[state.activeMove] || state.activeMove) + ' · 换动作 ▾</button>' +
        srcBadge +
        '</div>' +
        (state.loadingStep2
          ? '<p class="stage-sub">正在联动历史断点与教练上下文，生成本拍单问…</p>'
          : '<h2 class="stage-title">' + esc(state.pingPongBubble || spec.prompt || '') + '</h2>' +
            (spec.isRecallMasked ? refHtml : '') +
            scaffoldHtml +
            '<details' + (state.pickedChoice || state.newStarNodeName ? ' open' : '') + '>' +
            '<summary class="stage-sub" onclick="onHintOpen(this)">' + (state.activeMove === 'M5' ? '选知识节点 / 看提示' : '卡住了，看提示') + '</summary>' +
            (state.pingPongBubble ? '<p class="stage-sub">上一问 · ' + esc(spec.prompt || '') + '</p>' : '') +
            '<p class="stage-sub">' + esc(spec.hint || '') + '</p>' +
            (spec.isRecallMasked ? '' : refHtml) +
            (choicesHtml ? '<div class="choice-col" id="selfChoiceCol">' + choicesHtml + '</div>' : '') +
            m5Extra + '</details>' +
            '<textarea id="step2Input" class="input-box" rows="2" placeholder="' + (spec.role === 'ask' ? '你来问，可直接口述，不用替自己解答' : spec.role === 'reply' ? '先试答一句，没把握就说缺哪条证据' : '用 1 句大白话作答（≥6字，支持语音直接口述）') + '">' + esc(state.step2Text) + '</textarea>' +
            '<div class="row-btns">' +
            '<button type="button" class="btn blue" onclick="onVoiceFor(\'step2\')">' + ICONS.mic + ' 语音</button>' +
            '<button type="button" class="btn" onclick="onRequestPingPong()">' + ICONS.chat + ' 追问</button>' +
            '<button type="button" class="btn green" onclick="onSubmitStep2()">' + ICONS.check + (spec.position && spec.position >= spec.limit ? ' 收这一拍' : ' 提交这一拍') + '</button>' +
            '</div>') +
        '</section>';
      return;
    }

    var res = state.settledResult || {};
    host.innerHTML =
      '<section class="stage-card ' + anim + '">' +
      '<div class="badge-row"><span class="pill green">本轮联动已记录</span><span class="pill blue">M1 → ' + esc(state.activeMove) + '</span></div>' +
      '<h2 class="stage-title">' + esc(res.headline || '思考图谱 · 已记录') + '</h2>' +
      '<div class="ref-box" role="button" tabindex="0" onclick="onCopyTrail()" onkeydown="activateCard(event,this)"><strong>点此复制本题给 Gemini</strong><br/>' + esc(res.takeawayRule || '') + '<br/>' + esc(res.nextQuestion || '') + '</div>' +
      '<p class="stage-sub">' + esc(res.bankNote || '已存本机复测。') + '</p>' +
      '<button type="button" class="btn green" onclick="onOpenTrailLive()">带题去 Gemini · 发送后尝试转 Live</button>' +
      '<div class="row-btns">' +
      '<button type="button" class="btn blue" onclick="onContinueAnotherMove()">' + (res.nextMove ? (res.role === 'ask' && res.nextMove === 'M4' ? '继续 · 我先试答' : '继续 · ' + (MOVE_NAMES[res.nextMove] || res.nextMove)) : "开始新问题") + ' ' + ICONS.arrowRight + '</button>' +
      '<button type="button" class="btn primary" onclick="onGoBack()">' + ICONS.check + ' ' + esc(state.returnLabel || '回主页去执行') + '</button>' +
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

  window.onToggleDeckSheet = function (forceOpen) {
    state.sheetOpen = typeof forceOpen === 'boolean' ? forceOpen : !state.sheetOpen;
    renderHeaderControls();
  };

  window.onSwitchTopMode = function (mode, closeSheet) {
    rememberDraft();
    state.probeId++;
    state.topMode = mode === 'self' ? 'self' : 'spar';
    state.transitionDir = 'next';
    if (closeSheet) state.sheetOpen = false;
    renderStage();
    if (state.topMode === 'spar' && !state.sparringCase) {
      window.onRequestNextCase();
    }
  };

  window.onSelectDomain = function (dom) {
    state.domainFilter = dom || '全部';
    state.sheetOpen = false;
    window.onRequestNextCase();
  };

  window.onRequestNextCase = function (moveOverride) {
    state.probeId++;
    state.transitionDir = 'next';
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
    state.transitionDir = 'next';
    state.sparringCase = caseObj;
    state.sparringBeat = 1;
    state.beat1Pick = -1;
    state.beat2Pick = -1;
    state.sparringOutcome = null;
    state.sparAiFollowUp = '';
    renderStage();
  };

  window.onPickBeat1 = function (idx) {
    state.transitionDir = 'next';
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
    state.transitionDir = 'next';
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
      state.probeMode = 'spar';
      bridge().requestPingPongFollowUp(c.moveCode || 'M2', c.scene, c.actionCue || '', ++state.probeId, false);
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
      txt = state.stage === 3 ? (state.settledResult.nextQuestion || '') : state.stage === 1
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
    state.sheetOpen = false;
    rememberDraft();
    if (state.topMode === 'spar') {
      window.onRequestNextCase(code);
      return;
    }
    if (code === 'M1') {
      state.transitionDir = 'prev';
      state.stage = 1;
      renderStage();
      return;
    }
    if (state.stage === 1 || !state.step1Text || state.step1Text.length < 8) {
      state.initialMove = code;
      if ((state.step1Text || '').trim().length >= 8) { window.onSubmitStep1(); return; }
      showToast('先写 1 句 M1 精简汇报，再点亮 ' + code);
      renderHeaderControls();
      return;
    }
    window.onSwitchStep2Move(code);
  };

  window.onBackToStep1 = function () {
    state.transitionDir = 'prev';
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
      if (el1.focus) el1.focus();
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
    state.firstBeat = null;
    state.probeId++;
    state.newStarNodeName = '';
    state.transitionDir = 'next';
    state.step1Text = cleanText;
    state.firstRecallDraft = null;
    state.activeMove = recommendedMove || 'M2';
    state.step2Spec = null;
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

  window.onHintOpen = function (summary) {
    if (summary.parentNode.open || state.activeMove === 'M5') return;
    if (bridge() && bridge().noteHelp) bridge().noteHelp(state.activeMove, state.step1Text);
  };

  window.onSwitchStep2Move = function (code) {
    state.probeId++;
    state.newStarNodeName = '';
    state.step2Spec = null;
    state.transitionDir = 'next';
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
    if (!specObj || specObj.moveCode !== state.activeMove || state.stage !== 2 ||
        (specObj.topic && specObj.topic !== state.step1Text)) return;
    state.loadingStep2 = false;
    state.step2Spec = specObj || null;
    if (specObj && specObj.moveCode) state.activeMove = specObj.moveCode;
    renderStage();
  };

  // In-place DOM class update prevents tearing down <textarea> IME InputConnection while typing!
  window.onChooseIndex = function (idx, el) {
    var ch = state.step2Spec && state.step2Spec.choices[idx];
    if (ch) window.onPickChoice(ch, el);
  };

  window.onScaffoldIndex = function (idx) {
    var opt = state.scaffoldSpec && state.scaffoldSpec.scaffoldOptions[idx];
    if (opt) window.onPickScaffoldOption(opt);
  };

  window.onPickChoice = function (ch, btnEl) {
    state.pickedChoice = ch;
    var col = document.getElementById('selfChoiceCol');
    if (col && col.querySelectorAll) {
      var btns = col.querySelectorAll('.choice-btn');
      var specChoices = (state.step2Spec && state.step2Spec.choices) || [];
      for (var i = 0; i < btns.length; i++) {
        var rawTxt = specChoices[i] || btns[i].textContent.replace(/^✓\s*/, '');
        var isPicked = rawTxt === ch || btns[i] === btnEl;
        if (btns[i].classList) btns[i].classList.toggle('picked', isPicked);
        btns[i].textContent = (isPicked ? '✓ ' : '') + rawTxt;
      }
    }
  };

  window.onToggleRevealRecall = function () {
    // Re-masking or switching tabs must not turn a revision into a blind recall.
    if (state.firstRecallDraft === null) {
      var draft = document.getElementById('step2Input');
      state.firstRecallDraft = String(draft ? draft.value : state.step2Text || '').trim();
    }
    state.recallRevealed = !state.recallRevealed;
    var box = document.getElementById('recallRefBox');
    var btn = document.getElementById('revealBtn');
    if (box) {
      box.classList.toggle('masked', !state.recallRevealed);
      var body = box.querySelector('.ref-body');
      if (body) body.textContent = state.recallRevealed ? (state.step2Spec.referenceCardBody || '') : '先说出自己的版本';
    }
    if (btn) btn.textContent = state.recallRevealed ? '重新盖住' : '揭晓对照';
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
        state.step2Attempts || 0,
        state.activeMove === 'M6' && state.firstRecallDraft !== null && state.firstRecallDraft !== state.step2Text
      );
    }
  };

  window.onPickScaffoldOption = function (opt) {
    rememberDraft();
    state.pickedChoice = opt;
    if (bridge() && bridge().submitStep2AndSettle) {
      bridge().submitStep2AndSettle(
        state.activeMove,
        state.step1Text,
        state.step2Text || '',
        opt,
        state.newStarNodeName || '',
        state.step2Attempts || 0,
        true
      );
    }
  };

  window.onRequestPingPong = function () {
    var el = document.getElementById('step2Input');
    state.step2Text = el ? String(el.value || '').trim() : state.step2Text;
    if (bridge() && bridge().requestPingPongFollowUp) {
      showToast('正在请求教练再追问 1 拍…');
      state.probeDraft = state.step2Text;
      state.probeMode = 'self';
      bridge().requestPingPongFollowUp(state.activeMove, state.step1Text, state.step2Text, ++state.probeId, true);
    }
  };

  function rememberDraft() {
    var first = document.getElementById('step1Input');
    var second = document.getElementById('step2Input');
    var node = document.getElementById('starNodeInput');
    if (first) state.step1Text = first.value;
    if (second) state.step2Text = second.value;
    if (node) state.newStarNodeName = node.value;
  }

  window.onThinkingPingPongReply = function (msg, id) {
    if (id !== state.probeId || state.probeMode !== state.topMode) return;
    if (state.topMode === 'self') {
      if (state.stage !== 2) return;
      rememberDraft();
      if (state.step2Text.trim() !== state.probeDraft) return;
    }
    if (state.headsetCoachEnabled && bridge() && bridge().speakPrompt) bridge().speakPrompt(msg);
    if (state.topMode === 'spar') {
      state.sparAiFollowUp = String(msg || '');
    } else {
      state.pingPongBubble = String(msg || '');
      if (bridge() && bridge().acceptFollowUp) {
        bridge().acceptFollowUp(state.activeMove, state.step1Text, state.pingPongBubble);
      }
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
    state.transitionDir = 'next';
    state.step2Attempts = 0;
    state.scaffoldSpec = null;
    state.probeId++;
    state.resumeTopic = res.topic || state.step1Text;
    if (res.countsToday) state.countsToday = res.countsToday;
    var previous = state.firstBeat && state.firstBeat.result;
    // Keep awards and transfer reminders once. The request to answer expires on the reply.
    var notes = previous && previous.notes ? previous.notes.slice() : [];
    if (previous && previous.role === 'ask' && res.role === 'reply' && previous.addedNote) notes.pop();
    res.addedNote = !!res.bankNote && notes.indexOf(res.bankNote) === -1;
    if (res.addedNote) notes.push(res.bankNote);
    res.notes = notes;
    res.bankNote = notes.join(' ');
    var position = res.position || (previous ? 2 : 1);
    var limit = res.limit || 2;
    var inOrder = previous ? position === (previous.position || 1) + 1 : position === 1;
    if (res.bounce === true && res.nextMove && inOrder && position < limit && limit <= 6 &&
        state.topMode === 'self' && state.stage === 2) {
      state.firstBeat = {move:state.activeMove, result:res};
      window.onSwitchStep2Move(res.nextMove);
      return;
    }
    state.firstBeat = null;
    state.settledResult = res;
    state.stage = 3;
    renderStage();
  };

  window.activateCard = function (event, el) {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      el.click();
    }
  };

  window.onEndRally = function () {
    if (!state.firstBeat) return;
    rememberDraft();
    if (state.step2Text.trim() || state.newStarNodeName.trim()) {
      showToast('还有未提交的内容，先收这一拍或清空草稿。');
      return;
    }
    state.probeId++;
    if (bridge() && bridge().stopRally) bridge().stopRally();
    state.settledResult = state.firstBeat.result;
    state.activeMove = state.firstBeat.move;
    state.firstBeat = null;
    state.stage = 3;
    renderStage();
  };

  window.onOpenTrailLive = function () {
    if (state.stage !== 3 || state.liveOpening || !bridge() || !bridge().openTrailLive) return;
    state.liveOpening = true;
    bridge().openTrailLive(state.step1Text);
    setTimeout(function () { state.liveOpening = false; }, 1600);
  };

  window.onCopyTrail = function () {
    if (bridge() && bridge().copyThinkingTrail) bridge().copyThinkingTrail(state.step1Text);
  };

  window.onResumeTrail = function () {
    var input = document.getElementById('step1Input');
    if (input && input.value.trim() && input.value.trim() !== state.resumeTopic) {
      showToast('先保存或清空正在写的新问题，再接回上次记录。');
      return;
    }
    if (bridge() && bridge().resumeThinkingTrail) bridge().resumeThinkingTrail();
  };

  window.onTrailRestored = function (res) {
    if (!res || !res.topic) return;
    state.probeId++;
    state.firstRecallDraft = null;
    state.topMode = 'self';
    state.firstBeat = null;
    state.step1Text = res.topic;
    state.activeMove = res.move;
    state.settledResult = res;
    state.stage = 3;
    renderStage();
  };

  window.onContinueAnotherMove = function () {
    var next = state.settledResult && state.settledResult.nextMove;
    if (next) return window.onSwitchStep2Move(next);
    state.step1Text = '';
    state.initialMove = 'M1';
    state.stage = 1;
    renderStage();
  };

  window.renderThinkingFlowInit = function (initObj) {
    if (!initObj || typeof initObj !== 'object') return;
    Object.keys(initObj).forEach(function (k) { state[k] = initObj[k]; });
    renderStage();
  };

  renderStage();
})();
