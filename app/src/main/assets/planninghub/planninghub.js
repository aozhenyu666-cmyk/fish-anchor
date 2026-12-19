(function () {
  var state = {
    bankMin: 0,
    hourlyEarned: 0,
    hourlyCap: 6,
    pingEnabled: true,
    notifListenerConnected: false,
    highItems: [],
    normalItems: [],
    noiseItems: [],
    unreadHighCount: 0,
    unreadNormalCount: 0,
    noiseCount: 0,
    vipKeywords: '',
    dailyKpi: { resumesSent: 0, resumesTarget: 5, studyMin: 0, studyTargetMin: 120, questionsSolved: 0, questionsTarget: 30, liveMin: 0, liveTargetMin: 60, scorePct: 0 },
    slices: [],
  };

  var activeTab = 'high';
  var fromIntelPrefill = false;
  var toastTimer = 0;

  function bridge() {
    return typeof window.PlanningHubBridge !== 'undefined' ? window.PlanningHubBridge : null;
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
    var el = document.getElementById('phToast');
    if (!el) return;
    el.textContent = msg;
    el.classList.remove('hidden');
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { el.classList.add('hidden'); }, 2600);
  }

  function render() {
    var bankPill = document.getElementById('phBankPill');
    if (bankPill) bankPill.textContent = '余额 ' + (state.bankMin || 0) + 'm';

    var dotsEl = document.getElementById('phHourDots');
    if (dotsEl) {
      var cap = state.hourlyCap || 6;
      var cnt = Math.max(0, Math.min(cap, state.hourlyEarned || 0));
      var html = '';
      for (var i = 0; i < cap; i++) {
        html += '<span class="ph-dot' + (i < cnt ? ' on' : '') + '"></span>';
      }
      dotsEl.innerHTML = html;
    }

    var metaEl = document.getElementById('phHourMeta');
    if (metaEl) metaEl.textContent = (state.hourlyEarned || 0) + '/' + (state.hourlyCap || 6) + 'm';
    var intelBadge = document.getElementById('phIntelDeckBadge');
    if (intelBadge) intelBadge.textContent = '高优 ' + (state.unreadHighCount || 0);
    var slotsBadge = document.getElementById('phSlotsDeckBadge');
    if (slotsBadge) slotsBadge.textContent = ((state.slices || []).length) + ' 槽';

    var toggleBtn = document.getElementById('phPingToggleBtn');
    if (toggleBtn) toggleBtn.textContent = state.pingEnabled !== false ? '10m呼叫:开' : '10m呼叫:停';

    var permBox = document.getElementById('phNotifPermBanner');
    if (permBox) permBox.classList.toggle('hidden', !!state.notifListenerConnected);

    var tHigh = document.getElementById('phTab_high');
    var tNorm = document.getElementById('phTab_normal');
    var tNoise = document.getElementById('phTab_noise');
    if (tHigh) {
      tHigh.classList.toggle('active', activeTab === 'high');
      tHigh.textContent = '高优直达 (' + (state.unreadHighCount || 0) + ')';
    }
    if (tNorm) {
      tNorm.classList.toggle('active', activeTab === 'normal');
      tNorm.textContent = '普通私聊 (' + (state.unreadNormalCount || 0) + ')';
    }
    if (tNoise) {
      tNoise.classList.toggle('active', activeTab === 'noise');
      tNoise.textContent = '已降噪 (' + (state.noiseCount || 0) + ')';
    }

    var vipEl = document.getElementById('phVipInput');
    if (vipEl && document.activeElement !== vipEl) {
      vipEl.value = state.vipKeywords || '';
    }

    renderIntelList();
    renderSliceList();
    renderDailyKpi();
    renderContinuityAndReadiness();
  }

  function renderContinuityAndReadiness() {
    var rd = state.readiness || {};
    var setLamp = function (id, ok, onLabel, offLabel) {
      var el = document.getElementById(id);
      if (!el) return;
      el.textContent = ok ? onLabel : offLabel;
      el.className = 'ph-rchip ' + (ok ? 'on' : 'off');
    };
    setLamp('phDotPc', !!rd.pcConfigured, 'PC · 已配', 'PC · 未连');
    setLamp('phDotAi', !!rd.aiKeyReady, 'AI · 通电', 'AI · 离线');
    setLamp('phDotAdmin', !!rd.antiUninstallArmed, '防删 · 武装', '防删 · 未开');
    setLamp('phDotLive', !!rd.liveGuardEnabled, 'Live · 守门', 'Live · 暂停');

    var ct = state.continuity || {};
    var badge = document.getElementById('phBatonBadge');
    if (badge) badge.textContent = ct.badgeText || '接续中';
    var hl = document.getElementById('phBatonHeadline');
    if (hl) hl.textContent = ct.headline || '自动接续昨日停点';
    var rs = document.getElementById('phBatonReason');
    if (rs) rs.textContent = ct.reasonLine || '';
    var btn = document.getElementById('phBatonBtn');
    if (btn) btn.textContent = '接棒直接开跑 ' + (ct.durationMin || 10) + 'm';
    var card = document.getElementById('phBatonCard');
    if (card) card.classList.toggle('stale', ct.state === 'stale');
  }

  window.onStartContinuityBaton = function () {
    if (bridge() && bridge().startContinuityBaton) {
      bridge().startContinuityBaton();
    } else {
      showToast('请在 Android 实机接棒开跑');
    }
  };

  function renderDailyKpi() {
    var k = state.dailyKpi || {};
    var rSent = k.resumesSent || 0;
    var rTgt = k.resumesTarget || 5;
    var sMin = k.studyMin || 0;
    var sTgt = k.studyTargetMin || 120;
    var qCnt = k.questionsSolved || 0;
    var qTgt = k.questionsTarget || 30;
    var lMin = k.liveMin || 0;
    var lTgt = k.liveTargetMin || 60;
    var pctEl = document.getElementById('phKpiPct');
    if (pctEl) pctEl.textContent = (k.scorePct || 0) + '%';
    var setText = function (id, txt) { var el = document.getElementById(id); if (el) el.textContent = txt; };
    var setBar = function (id, val, tgt) {
      var el = document.getElementById(id);
      if (el) el.style.width = Math.max(0, Math.min(100, Math.round(((val || 0) / Math.max(1, tgt || 1)) * 100))) + '%';
    };
    setText('phKpiResumes', rSent + ' / ' + rTgt + '份');
    setText('phKpiStudy', sMin + ' / ' + sTgt + 'm');
    setText('phKpiQuestions', qCnt + ' / ' + qTgt + '题');
    setText('phKpiLive', lMin + ' / ' + lTgt + 'm');
    setBar('phKpiResumesBar', rSent, rTgt);
    setBar('phKpiStudyBar', sMin, sTgt);
    setBar('phKpiQuestionsBar', qCnt, qTgt);
    setBar('phKpiLiveBar', lMin, lTgt);
  }

  function renderIntelList() {
    var box = document.getElementById('phIntelList');
    if (!box) return;
    var list = activeTab === 'high' ? (state.highItems || []) : (activeTab === 'normal' ? (state.normalItems || []) : (state.noiseItems || []));
    if (!list.length) {
      var emptyMsg = activeTab === 'high'
        ? '暂无高优未读消息（家人 / BOSS / 面试 / 社保急事会自动置顶到这）'
        : (activeTab === 'normal' ? '暂无普通私聊堆积' : '暂无已过滤的群聊或订阅号噪音');
      box.innerHTML = '<div class="ph-empty">' + escapeHtml(emptyMsg) + '</div>';
      return;
    }

    box.innerHTML = list.slice(0, 12).map(function (item) {
      var cls = 'ph-item-card' + (item.priority === 'high' ? ' high' : '') + (item.handled ? ' handled' : '');
      var cntBadge = item.count > 1 ? (' ×' + item.count) : '';
      return '<div class="' + cls + '">' +
        '<div class="ph-item-top">' +
        '  <span class="ph-sender">' + escapeHtml(item.sender) + cntBadge + '</span>' +
        '  <span class="ph-badge">' + escapeHtml(item.appLabel + ' · ' + item.matchReason) + '</span>' +
        '</div>' +
        '<div class="ph-body">' + escapeHtml(item.body) + '</div>' +
        '<div class="ph-item-actions">' +
        '  <button type="button" class="ph-pill-btn accent" onclick="onIntelAction(\'' + escapeHtml(item.id) + '\', \'to_slice\')">转 10m 切片</button>' +
        '  <button type="button" class="ph-pill-btn" onclick="onIntelAction(\'' + escapeHtml(item.id) + '\', \'mark_done\')">已处理(+1m素材)</button>' +
        '  <button type="button" class="ph-pill-btn" onclick="onIntelAction(\'' + escapeHtml(item.id) + '\', \'open_app\')">去回复</button>' +
        '</div>' +
      '</div>';
    }).join('');
  }

  function renderSliceList() {
    var box = document.getElementById('phSliceList');
    if (!box) return;
    var slices = state.slices || [];
    if (!slices.length) {
      box.innerHTML = '<div class="ph-empty">今天队列还是空的！上方快加 1 块 10m 动作，或把一条微信急事直接转成切片。</div>';
      return;
    }
    box.innerHTML = slices.slice(0, 3).map(function (sl, idx) {
      return '<div class="ph-item-card' + (idx === 0 ? ' high' : '') + '">' +
        '<div class="ph-item-top">' +
        '  <span class="ph-sender">' + (idx === 0 ? '▶ ' : '') + escapeHtml(sl.title) + '</span>' +
        '  <span class="ph-badge">' + (sl.durationMin || 10) + 'm</span>' +
        '</div>' +
        '<div class="ph-item-actions">' +
        '  <button type="button" class="ph-pill-btn accent" onclick="onStartSlice(\'' + escapeHtml(sl.id) + '\', \'' + escapeHtml(sl.title) + '\')">开跑 10m</button>' +
        (idx > 0 ? '  <button type="button" class="ph-pill-btn" onclick="onPromoteSlice(\'' + escapeHtml(sl.id) + '\')">置顶</button>' : '') +
        ((sl.durationMin || 10) > 10 ? '  <button type="button" class="ph-pill-btn" onclick="onShrinkSlice(\'' + escapeHtml(sl.id) + '\')">缩成 10m</button>' : '') +
        '</div>' +
      '</div>';
    }).join('');
  }

  function setFeedback(ok, msg) {
    var el = document.getElementById('phPingFeedback');
    if (!el) return;
    el.textContent = msg || '';
    el.className = 'ph-feedback ' + (ok ? 'ok' : 'err');
  }

  window.onHubStateLoaded = function (raw) {
    try {
      var parsed = typeof raw === 'string' ? JSON.parse(raw) : raw;
      if (parsed && typeof parsed === 'object') {
        state = Object.assign(state, parsed);
        render();
      }
    } catch (e) {}
  };

  window.onHubVoiceResult = function (field, text) {
    var clean = String(text || '').trim();
    if (!clean) return;
    if (field === 'ping') {
      var el = document.getElementById('phPingInput');
      if (el) el.value = clean;
      fromIntelPrefill = false;
    }
  };

  window.onPickPingPrefix = function (prefix) {
    var el = document.getElementById('phPingInput');
    if (!el) return;
    el.value = prefix;
    el.focus();
    fromIntelPrefill = false;
  };

  window.onVoicePing = function () {
    if (bridge() && bridge().startVoiceInput) bridge().startVoiceInput('ping');
  };

  window.onSubmitMicroPing = function () {
    var el = document.getElementById('phPingInput');
    var txt = el ? String(el.value || '').trim() : '';
    if (bridge() && bridge().submitMicroPing) {
      try {
        var res = JSON.parse(bridge().submitMicroPing(txt, fromIntelPrefill));
        setFeedback(!!(res && res.passed), (res && res.reason) || '提交异常');
        if (res && res.passed) {
          if (el) el.value = '';
          fromIntelPrefill = false;
          window.onHubStateLoaded(bridge().loadHubState());
        }
      } catch (e) {
        setFeedback(false, '验收异常，请重试');
      }
    }
  };

  window.onTogglePing10m = function () {
    if (bridge() && bridge().toggleMicroPing10m) {
      window.onHubStateLoaded(bridge().toggleMicroPing10m());
      showToast(state.pingEnabled ? '已开启 10m 呼叫（专注与 Live 期自动静音）' : '已暂停 10m 呼叫');
    }
  };

  window.onSwitchIntelTab = function (tab) {
    activeTab = tab;
    render();
  };

  window.onIntelAction = function (id, action) {
    if (!bridge() || !bridge().handleIntelItem) return;
    try {
      var res = JSON.parse(bridge().handleIntelItem(id, action));
      if (res && res.prefillPing) {
        var el = document.getElementById('phPingInput');
        if (el) el.value = res.prefillPing;
        fromIntelPrefill = true;
        showToast('已填入上方签收框，点「提交验收 · 领 +1m」即可入账');
      } else if (res && res.message) {
        showToast(res.message);
      }
      window.onHubStateLoaded(bridge().loadHubState());
    } catch (e) {}
  };

  window.onClearHandledIntel = function () {
    if (bridge() && bridge().clearHandledIntel) {
      window.onHubStateLoaded(bridge().clearHandledIntel());
      showToast('已清理已处理消息');
    }
  };

  window.onOpenNotifSettings = function () {
    if (bridge() && bridge().openNotifListenerSettings) bridge().openNotifListenerSettings();
  };

  window.onSaveFragment = function () {
    var el = document.getElementById('phFragmentInput');
    var txt = el ? String(el.value || '').trim() : '';
    if (txt.length < 3) {
      showToast('至少写 3 个字再记入急件');
      return;
    }
    if (bridge() && bridge().addQuickFragment) {
      window.onHubStateLoaded(bridge().addQuickFragment(txt));
      if (el) el.value = '';
      showToast('已解析日期并写入 72h 现实任务台');
    }
  };

  window.onSaveVip = function () {
    var el = document.getElementById('phVipInput');
    var txt = el ? String(el.value || '').trim() : '';
    if (bridge() && bridge().saveVipKeywords) {
      window.onHubStateLoaded(bridge().saveVipKeywords(txt));
      showToast('星标关键词已更新');
    }
  };

  window.onAddQuickSlice = function () {
    var el = document.getElementById('phNewSliceInput');
    var txt = el ? String(el.value || '').trim() : '';
    if (txt.length < 3) {
      showToast('至少写 3 个字的动作');
      return;
    }
    if (bridge() && bridge().addQuickSlice) {
      window.onHubStateLoaded(bridge().addQuickSlice(txt, 10));
      if (el) el.value = '';
      showToast('已加入统筹队列');
    }
  };

  window.onStartSlice = function (id, title) {
    if (bridge() && bridge().startSlice10m) bridge().startSlice10m(id, title);
  };

  window.onPromoteSlice = function (id) {
    if (bridge() && bridge().promoteSliceTop) {
      window.onHubStateLoaded(bridge().promoteSliceTop(id));
    }
  };

  window.onShrinkSlice = function (id) {
    if (bridge() && bridge().shrinkSlice10m) {
      window.onHubStateLoaded(bridge().shrinkSlice10m(id));
    }
  };

  window.onLaunchGeminiLiveBrief = function () {
    if (bridge() && bridge().launchGeminiLiveWithHubBrief) {
      bridge().launchGeminiLiveWithHubBrief();
    }
  };

  window.onLaunchLive6DScreenCoach = function () {
    if (bridge() && bridge().launchLive6DScreenCoach) {
      bridge().launchLive6DScreenCoach();
    } else {
      showToast('请在 Android 实机发送六维读屏教练设定');
    }
  };

  window.onCloseHub = function () {
    if (bridge() && bridge().closeHub) bridge().closeHub();
  };

  window.onHubLogKpi = function (kind, delta) {
    if (bridge() && bridge().logDailyKpi) {
      window.onHubStateLoaded(bridge().logDailyKpi(kind, delta || 1));
    }
  };

  window.onRequestAiSmartReplan = function () {
    var btn = document.getElementById('phAiReplanBtn');
    if (btn) btn.textContent = 'AI 正在结合知识库与指标重排…';
    if (bridge() && bridge().requestAiSmartReplan) {
      bridge().requestAiSmartReplan();
    }
  };

  window.onHubAiReplanResult = function (nextState, diagnosis) {
    var btn = document.getElementById('phAiReplanBtn');
    if (btn) btn.textContent = 'AI 结合知识库与指标重排前 3 槽';
    window.onHubStateLoaded(nextState);
    var banner = document.getElementById('phAiReplanBanner');
    if (banner && diagnosis) {
      banner.textContent = 'AI 诊断：' + diagnosis;
      banner.classList.remove('hidden');
    }
    showToast('已按知识库与指标重排前 3 槽');
  };

  window.onOpenHubOrbSheet = function () {
    var m = document.getElementById('phOrbModal');
    if (m) m.classList.remove('hidden');
  };
  window.closeHubOrb = function () {
    var m = document.getElementById('phOrbModal');
    if (m) m.classList.add('hidden');
  };
  window.onBackdropCloseHubOrb = function (e) {
    if (e && e.target && e.target.id === 'phOrbModal') window.closeHubOrb();
  };
  window.onOpenAiCoachFromHub = function (proactive, promptText) {
    if (bridge() && bridge().openAiCoachFromHub) {
      bridge().openAiCoachFromHub(!!proactive, promptText || '');
    }
  };

  var ppState = {
    beat: 'GOAL_ANCHOR',
    beatIndex: 1,
    question: '第 1/4 拍 · 这件事做到什么可见结果算完？截止哪天？',
    placeholder: '例：本周五前定稿 1 页简历并投出 10 家目标岗位',
    feedback: '一步一拍推进：每次只回答眼前这 1 问，也可直接点下方快捷选项。',
    quickChoices: [],
    readySummary: '',
  };

  function renderPingPong() {
    var stepsEl = document.getElementById('phPpSteps');
    var curIdx = ppState.beatIndex || 1;
    var ppBadge = document.getElementById('phPpDeckBadge');
    if (ppBadge) ppBadge.textContent = ppState.beat === 'READY' ? '已闭环' : (curIdx + '/4 拍');
    if (stepsEl) {
      var labels = ['1 定靶心', '2 揪卡点', '3 压首步', '4 防断线'];
      stepsEl.innerHTML = labels.map(function (lb, i) {
        var n = i + 1;
        var cls = 'ph-pp-step' + (n < curIdx ? ' done' : (n === curIdx ? ' active' : ''));
        return '<span class="' + cls + '">' + escapeHtml(lb) + '</span>';
      }).join('');
    }
    var qEl = document.getElementById('phPpQuestion');
    if (qEl) qEl.textContent = ppState.question || '';
    var nEl = document.getElementById('phPpNote');
    if (nEl) nEl.textContent = ppState.feedback || '';
    var inp = document.getElementById('phPpInput');
    if (inp) inp.placeholder = ppState.placeholder || '写一句话推进';

    var isReady = ppState.beat === 'READY';
    var choicesEl = document.getElementById('phPpChoices');
    if (choicesEl) {
      var list = ppState.quickChoices || [];
      choicesEl.innerHTML = (!isReady && list.length)
        ? list.map(function (ch) {
            return '<button type="button" class="ph-pp-chip" data-choice="' + escapeHtml(ch) + '" onclick="onPingPongPick(this.getAttribute(\'data-choice\'))">' + escapeHtml(ch) + '</button>';
          }).join('')
        : '';
    }
    var inRow = document.getElementById('phPpInputRow');
    if (inRow) inRow.classList.toggle('hidden', isReady);
    var sumBox = document.getElementById('phPpSummaryBox');
    if (sumBox) {
      sumBox.classList.toggle('hidden', !isReady);
      sumBox.textContent = isReady ? (ppState.readySummary || '') : '';
    }
    var cBtn = document.getElementById('phPpCommitBtn');
    var sBtn = document.getElementById('phPpStartBtn');
    if (cBtn) cBtn.classList.toggle('hidden', !isReady);
    if (sBtn) sBtn.classList.toggle('hidden', !isReady);
  }

  function applyPingPongJson(raw) {
    try {
      var parsed = typeof raw === 'string' ? JSON.parse(raw) : raw;
      if (parsed && typeof parsed === 'object') {
        ppState = Object.assign(ppState, parsed);
        renderPingPong();
      }
    } catch (e) {}
  }

  window.onPingPongPick = function (txt) {
    if (!txt) return;
    if (bridge() && bridge().pingPongSubmit) {
      applyPingPongJson(bridge().pingPongSubmit(txt));
    }
  };

  window.onPingPongSubmit = function () {
    var inp = document.getElementById('phPpInput');
    var txt = inp ? String(inp.value || '').trim() : '';
    if (bridge() && bridge().pingPongSubmit) {
      applyPingPongJson(bridge().pingPongSubmit(txt));
      if (inp && ppState.acceptedBeat !== false) inp.value = '';
    }
  };

  window.onPingPongBack = function () {
    if (bridge() && bridge().pingPongStepBack) applyPingPongJson(bridge().pingPongStepBack());
  };

  window.onPingPongReset = function () {
    if (bridge() && bridge().pingPongReset) applyPingPongJson(bridge().pingPongReset());
  };

  window.onPingPongCommit = function (startNow) {
    if (bridge() && bridge().pingPongCommitToSlice) {
      try {
        var res = JSON.parse(bridge().pingPongCommitToSlice(!!startNow));
        if (res && res.ok) {
          if (res.hubState) window.onHubStateLoaded(res.hubState);
          if (res.pingPong) applyPingPongJson(res.pingPong);
          showToast(res.message || '已写入今日首槽');
        } else {
          showToast((res && res.message) || '请先完成 4 拍推演');
        }
      } catch (e) {}
    }
  };

  window.onPingPongLive = function () {
    if (bridge() && bridge().pingPongLaunchLive) bridge().pingPongLaunchLive();
  };

  var allDecksExpanded = false;

  function syncHubDeckClasses() {
    var cards = document.querySelectorAll('.ph-deck-card');
    var allOpen = true;
    for (var i = 0; i < cards.length; i++) {
      var open = cards[i].classList.contains('expanded');
      if (!open) allOpen = false;
      var btn = cards[i].querySelector('.ph-deck-head');
      if (btn) btn.setAttribute('aria-expanded', open ? 'true' : 'false');
    }
    allDecksExpanded = allOpen;
    var toggleAll = document.getElementById('phExpandAllBtn');
    if (toggleAll) toggleAll.textContent = allOpen ? '折叠堆叠' : '展开全部';
  }

  window.onToggleHubDeck = function (key) {
    var cards = document.querySelectorAll('.ph-deck-card');
    for (var i = 0; i < cards.length; i++) {
      var k = cards[i].getAttribute('data-deck');
      if (k === key) {
        cards[i].classList.toggle('expanded');
      } else if (!allDecksExpanded) {
        cards[i].classList.remove('expanded');
      }
    }
    syncHubDeckClasses();
  };

  window.onToggleAllHubDecks = function () {
    var nextOpen = !allDecksExpanded;
    var cards = document.querySelectorAll('.ph-deck-card');
    for (var i = 0; i < cards.length; i++) {
      cards[i].classList.toggle('expanded', nextOpen);
    }
    syncHubDeckClasses();
  };

  if (bridge() && bridge().pingPongGetState) {
    applyPingPongJson(bridge().pingPongGetState());
  } else {
    renderPingPong();
  }

  if (bridge() && bridge().loadHubState) {
    try {
      window.onHubStateLoaded(bridge().loadHubState());
    } catch (e) {
      render();
    }
  } else {
    render();
  }
})();
