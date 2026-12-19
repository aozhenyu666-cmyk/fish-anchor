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

  /* ==================== Cungen v0.8.6.1 Mode Bar, Water Calendar & Active Triage ==================== */
  var hubMode = 'calendar';
  var modeOrder = ['calendar', 'triage', 'workspace'];
  var calYear = new Date().getFullYear();
  var calMonth = new Date().getMonth() + 1;
  var calSelectedDay = '';

  function syncModeUI() {
    var idx = modeOrder.indexOf(hubMode);
    if (idx < 0) idx = 0;
    var thumb = document.getElementById('phModeThumb');
    if (thumb) {
      thumb.style.transform = 'translate3d(' + (idx * 100) + '%, 0, 0)';
    }
    var btns = document.querySelectorAll('#phModeBar .ph-mode-btn');
    for (var i = 0; i < btns.length; i++) {
      btns[i].classList.toggle('active', btns[i].getAttribute('data-mode') === hubMode);
    }
    var pCal = document.getElementById('phPaneCalendar');
    var pTri = document.getElementById('phPaneTriage');
    var pWs = document.getElementById('phPaneWorkspace');
    if (pCal) pCal.classList.toggle('hidden', hubMode !== 'calendar');
    if (pTri) pTri.classList.toggle('hidden', hubMode !== 'triage');
    if (pWs) pWs.classList.toggle('hidden', hubMode !== 'workspace');
    if (hubMode === 'calendar') {
      requestWaterResize();
      scheduleWaterFrame();
    } else {
      waterVisible = false;
    }
  }

  window.onSwitchHubMode = function (mode) {
    if (modeOrder.indexOf(mode) < 0) return;
    if (hubMode !== mode && navigator.vibrate) {
      try { navigator.vibrate(6); } catch (e) {}
    }
    hubMode = mode;
    syncModeUI();
  };

  function bindModeSlideGesture() {
    var bar = document.getElementById('phModeBar');
    if (!bar) return;
    var dragging = false;
    bar.addEventListener('pointerdown', function (e) {
      dragging = true;
      handleModePointer(e);
    });
    bar.addEventListener('pointermove', function (e) {
      if (!dragging) return;
      handleModePointer(e);
    });
    var endDrag = function () { dragging = false; };
    bar.addEventListener('pointerup', endDrag);
    bar.addEventListener('pointercancel', endDrag);
    function handleModePointer(e) {
      var rect = bar.getBoundingClientRect();
      if (!rect || rect.width <= 0) return;
      var rel = Math.max(0, Math.min(0.999, (e.clientX - rect.left) / rect.width));
      var target = modeOrder[Math.floor(rel * modeOrder.length)];
      if (target && target !== hubMode) window.onSwitchHubMode(target);
    }
  }

  function renderStubFanAndCalendar() {
    var cal = state.calendar;
    if (!cal) return;
    calYear = cal.year || calYear;
    calMonth = cal.month || calMonth;
    calSelectedDay = cal.selectedDayKey || cal.todayKey || calSelectedDay;

    var pct = Math.max(0, Math.min(100, cal.todayProgressPct || 0));
    var pctPill = document.getElementById('phFanPctPill');
    if (pctPill) pctPill.textContent = pct + '%';
    var needle = document.getElementById('phCrimsonNeedle');
    if (needle) needle.style.left = Math.max(2, Math.min(97, pct)) + '%';

    var fanRow = document.getElementById('phFanRow');
    if (fanRow && Array.isArray(cal.fanCards)) {
      fanRow.innerHTML = cal.fanCards.map(function (c) {
        return '<div class="ph-fan-card ' + escapeHtml(c.tone || 'ink') + '">' +
          '<span class="ym-stub-serial">' + escapeHtml(c.serial || '') + '</span>' +
          '<span class="ph-fan-kicker">' + escapeHtml(c.kicker || '') + '</span>' +
          '<div class="ph-fan-val ym-tabular">' + escapeHtml(c.value || '0') + '<small>' + escapeHtml(c.unit || '') + '</small></div>' +
          '<div class="ph-fan-meta">' + escapeHtml(c.sub || '') + '</div>' +
          '<span class="ym-stub-stamp ' + escapeHtml(c.tone || 'ink') + '" style="align-self:flex-start;font-size:9px;padding:1px 5px;">' + escapeHtml(c.stamp || '') + '</span>' +
        '</div>';
      }).join('');
    }

    var mLbl = document.getElementById('phCalMonthLabel');
    if (mLbl) mLbl.textContent = calMonth + '月';
    var yLbl = document.getElementById('phCalYearLabel');
    if (yLbl) yLbl.textContent = String(calYear);

    var hr = new Date().getHours();
    var skyPill = document.getElementById('phPoolSkyPill');
    if (skyPill) {
      skyPill.textContent = hr < 6 ? '静夜池光' : (hr < 11 ? '晨曦入池' : (hr < 17 ? '天光入池' : (hr < 20 ? '暮霞映水' : '夜色微澜')));
    }

    var grid = document.getElementById('phCalGrid');
    if (grid && Array.isArray(cal.cells)) {
      grid.innerHTML = cal.cells.map(function (cell) {
        var cls = 'ph-cal-cell' +
          (cell.inMonth ? '' : ' out') +
          (cell.intensityLevel > 0 ? (' lv' + cell.intensityLevel) : '') +
          (cell.isToday ? ' today' : '') +
          (cell.dayKey === calSelectedDay ? ' selected' : '');
        return '<button type="button" class="' + cls + '" data-day="' + escapeHtml(cell.dayKey) + '" onclick="onSelectCalendarDay(\'' + escapeHtml(cell.dayKey) + '\')">' +
          '<span class="ph-cal-num ym-tabular">' + cell.dayNum + '</span>' +
          '<span class="ph-cal-badge ym-tabular">' + escapeHtml(cell.badgeText || '') + '</span>' +
        '</button>';
      }).join('');
    }

    var ms = cal.monthSummary || {};
    var mTitle = document.getElementById('phMonthSumTitle');
    if (mTitle) mTitle.textContent = (ms.label || (calMonth + '月')) + '实干汇总';
    var mBadge = document.getElementById('phMonthActiveBadge');
    if (mBadge) mBadge.textContent = (ms.activeDays || 0) + ' 天活跃';
    var mGrid = document.getElementById('phMonthSummaryGrid');
    if (mGrid) {
      mGrid.innerHTML =
        '<div class="ph-month-cell"><strong class="ym-tabular">' + (ms.totalCoreMin || 0) + 'm</strong><span>实干累计</span></div>' +
        '<div class="ph-month-cell"><strong class="ym-tabular">' + (ms.totalVerifiedSlots || 0) + '</strong><span>硬验槽数</span></div>' +
        '<div class="ph-month-cell"><strong class="ym-tabular">' + (ms.totalGreyEntMin || 0) + 'm</strong><span>灰/娱时长</span></div>' +
        '<div class="ph-month-cell"><strong class="ym-tabular">' + (ms.breakBankMin || 0) + 'm</strong><span>金库余额</span></div>';
    }

    var upEl = document.getElementById('phUpcomingAgenda');
    if (upEl) {
      var upList = cal.upcomingAgenda || [];
      upEl.innerHTML = upList.length
        ? upList.map(function (it) {
            return '<div class="ph-upcoming-row">' +
              '<span class="ym-stub-stamp ' + (it.kind === 'deadline' ? 'terracotta' : 'sage') + '">' + escapeHtml(it.stamp || '待办') + '</span>' +
              '<div class="ph-upcoming-main">' +
                '<div class="ph-upcoming-title">' + escapeHtml(it.title || '') + '</div>' +
                '<div class="ph-upcoming-sub">' + escapeHtml((it.dueLabel || '') + ' · ' + (it.firstStep || '')) + '</div>' +
              '</div>' +
              '<span class="ym-stub-serial ym-tabular">' + (it.durationMin || 15) + 'm</span>' +
            '</div>';
          }).join('')
        : '<div class="ph-empty">暂无紧迫周期或死线，专注眼下首槽即可。</div>';
    }

    var dayTitle = document.getElementById('phSelectedDayTitle');
    if (dayTitle) {
      var isTd = calSelectedDay === cal.todayKey;
      dayTitle.textContent = (isTd ? '今日 ' : (calSelectedDay.slice(5) + ' ')) + '实干 ' + (cal.selectedDayCoreMin || 0) + 'm · ' + (cal.selectedDayVerifiedSlots || 0) + ' 验';
    }
    var stubEl = document.getElementById('phDayStubsList');
    if (stubEl) {
      var stubs = cal.selectedDayStubs || [];
      stubEl.innerHTML = stubs.length
        ? stubs.map(function (st) {
            return '<div class="ym-stub-card ph-stub-item">' +
              '<div class="ph-stub-top">' +
                '<span class="ym-stub-serial">' + escapeHtml((st.serialNo || '') + ' · ' + (st.timeLabel || '')) + '</span>' +
                '<span class="ym-stub-stamp ' + escapeHtml(st.accentTone || 'ink') + '">' + escapeHtml(st.stamp || '') + '</span>' +
              '</div>' +
              '<div class="ym-stub-tear"></div>' +
              '<div class="ph-stub-title">' + escapeHtml(st.title || '') + '</div>' +
              '<div class="ph-stub-detail">' + escapeHtml(st.detail || '') + '</div>' +
            '</div>';
          }).join('')
        : '<div class="ph-empty">这一天还没有留下存根记录。切到「工作舱」或点上方「交参谋分析」立刻开出第一张票据。</div>';
    }
  }

  window.onSelectCalendarDay = function (dayKey) {
    if (!dayKey) return;
    calSelectedDay = dayKey;
    if (navigator.vibrate) { try { navigator.vibrate(5); } catch (e) {} }
    if (bridge() && bridge().loadCalendarMonth) {
      try {
        var nextCal = JSON.parse(bridge().loadCalendarMonth(calYear, calMonth, dayKey));
        if (nextCal) {
          state.calendar = nextCal;
          renderStubFanAndCalendar();
        }
      } catch (e) {}
    } else {
      renderStubFanAndCalendar();
    }
  };

  window.onShiftCalendarMonth = function (delta) {
    var m = calMonth + (delta || 0);
    var y = calYear;
    if (m < 1) { m = 12; y -= 1; }
    if (m > 12) { m = 1; y += 1; }
    calYear = y;
    calMonth = m;
    var pickDay = y + '-' + String(m).padStart(2, '0') + '-01';
    if (bridge() && bridge().loadCalendarMonth) {
      try {
        var nextCal = JSON.parse(bridge().loadCalendarMonth(y, m, pickDay));
        if (nextCal) {
          state.calendar = nextCal;
          renderStubFanAndCalendar();
          addWaterRippleNorm(delta > 0 ? 0.8 : 0.2, 0.35, 1.3);
        }
      } catch (e) {}
    }
  };

  function renderContextTriage() {
    var tr = state.triage;
    if (!tr) return;
    var hl = document.getElementById('phTriageHeadline');
    if (hl) hl.textContent = tr.headline || '主动分诊已就绪';
    var conf = Math.max(0, Math.min(100, tr.confidenceScore || 0));
    var cPill = document.getElementById('phTriageConfPill');
    if (cPill) {
      cPill.textContent = conf + '%';
      cPill.className = 'ph-conf-pill ym-tabular' + (conf < 50 ? ' low' : '');
    }
    var cFill = document.getElementById('phTriageConfFill');
    if (cFill) cFill.style.width = conf + '%';
    var rs = document.getElementById('phTriageReason');
    if (rs) rs.textContent = tr.escalationReason || '';

    var factsEl = document.getElementById('phTriageFacts');
    if (factsEl) {
      factsEl.innerHTML = (tr.knownFacts || []).map(function (f) {
        return '<span class="ph-fact-chip">' + escapeHtml(f) + '</span>';
      }).join('');
    }
    var gapsWrap = document.getElementById('phTriageGapsWrap');
    var gapsEl = document.getElementById('phTriageGaps');
    var gaps = tr.missingGaps || [];
    if (gapsWrap) gapsWrap.classList.toggle('hidden', gaps.length === 0);
    if (gapsEl) {
      gapsEl.innerHTML = gaps.map(function (g) {
        return '<div class="ph-gap-item">缺：' + escapeHtml(g) + '</div>';
      }).join('');
    }

    var qEl = document.getElementById('phTriageQuestions');
    if (qEl) {
      var qs = tr.sharpQuestions || [];
      qEl.innerHTML = qs.length
        ? qs.map(function (q) {
            return '<div><div class="ph-probe-q">' + escapeHtml(q.prompt || '') + '</div><div class="ph-probe-opts">' +
              (q.options || []).map(function (opt) {
                return '<button type="button" class="ph-chip" data-note="' + escapeHtml(opt.injectNote || '') + '" onclick="onPickProbeOption(this.getAttribute(\'data-note\'))">' + escapeHtml(opt.label || '') + '</button>';
              }).join('') +
            '</div></div>';
          }).join('')
        : '<div class="ph-meta">当前上下文够清楚了，可直接点下方方案推进。</div>';
    }

    var pEl = document.getElementById('phTriageProposals');
    if (pEl) {
      pEl.innerHTML = (tr.proposals || []).map(function (p) {
        var hot = p.badge && (p.badge.indexOf('推荐') >= 0);
        return '<div class="ph-proposal-card' + (hot ? ' hot' : '') + '">' +
          '<div class="ph-item-top"><span class="ph-sender">' + escapeHtml(p.title || '') + '</span><span class="ph-badge">' + escapeHtml(p.badge || '') + '</span></div>' +
          '<div class="ph-body">' + escapeHtml(p.detail || '') + '</div>' +
          '<div class="ph-item-actions"><button type="button" class="ph-pill-btn accent" onclick="onTriageProposalAction(\'' + escapeHtml(p.actionCode || '') + '\')">立即执行</button></div>' +
        '</div>';
      }).join('');
    }

    var escCard = document.getElementById('phEscalateCard');
    var escBadge = document.getElementById('phEscalateBadge');
    if (escCard) escCard.classList.toggle('urgent', !!tr.shouldEscalateToGemini);
    if (escBadge) {
      escBadge.textContent = tr.shouldEscalateToGemini
        ? (tr.escalationMode === 'gemini_live_6d' ? '建议 Live 接管' : '建议交 Gemini')
        : '随时可升级';
    }
  }

  window.onPickProbeOption = function (injectNote) {
    var inp = document.getElementById('phTriageNoteInput');
    if (inp) inp.value = injectNote || '';
    window.onRefreshTriageWithNote();
  };

  window.onRefreshTriageWithNote = function () {
    var inp = document.getElementById('phTriageNoteInput');
    var note = inp ? String(inp.value || '').trim() : '';
    if (bridge() && bridge().loadContextTriage) {
      try {
        var next = JSON.parse(bridge().loadContextTriage(note));
        if (next) {
          state.triage = next;
          renderContextTriage();
          showToast('已按你的现场补充重新评估（置信度 ' + (next.confidenceScore || 0) + '%）');
        }
      } catch (e) {}
    }
  };

  window.onRequestAiTriage = function () {
    var btn = document.getElementById('phTriageAiBtn');
    var inp = document.getElementById('phTriageNoteInput');
    var note = inp ? String(inp.value || '').trim() : '';
    if (btn) btn.textContent = '正在结合实据与盲区推演…';
    if (bridge() && bridge().requestAiTriageAdvice) {
      bridge().requestAiTriageAdvice(note);
    }
  };

  window.onHubTriageAiResult = function (ok, text, shouldEscalate) {
    var btn = document.getElementById('phTriageAiBtn');
    if (btn) btn.textContent = '本地 AI 精炼建议';
    var box = document.getElementById('phTriageAiBox');
    if (box) {
      box.textContent = String(text || '');
      box.classList.remove('hidden');
    }
    if (shouldEscalate) {
      var escCard = document.getElementById('phEscalateCard');
      if (escCard) escCard.classList.add('urgent');
    }
  };

  window.onEscalateTriage = function (mode) {
    var inp = document.getElementById('phTriageNoteInput');
    var note = inp ? String(inp.value || '').trim() : '';
    if (bridge() && bridge().escalateTriageToGemini) {
      bridge().escalateTriageToGemini(mode || 'gemini_deep_chat', note);
    } else {
      showToast('请在 Android 实机交接 Gemini');
    }
  };

  window.onTriageProposalAction = function (code) {
    if (code === 'start_first_slice') {
      var first = (state.slices || [])[0];
      if (first) window.onStartSlice(first.id, first.title);
      else window.onStartContinuityBaton();
    } else if (code === 'open_intel') {
      window.onSwitchHubMode('workspace');
      window.onToggleHubDeck('intel');
    } else if (code === 'ai_sharpen') {
      window.onSwitchHubMode('workspace');
      window.onRequestAiSmartReplan();
    } else if (code === 'handoff_gemini_live') {
      window.onEscalateTriage('gemini_live_6d');
    } else {
      window.onEscalateTriage('gemini_deep_chat');
    }
  };

  /* ==================== Procedural Water Basin Canvas ("天光入池") ==================== */
  var waterCanvas = null;
  var waterCtx = null;
  var ripples = [];
  var waterRaf = 0;
  var waterVisible = true;
  var waterReduced = false;
  var lastScrubDay = '';

  function requestWaterResize() {
    if (!waterCanvas) return;
    var box = document.getElementById('phWaterPoolBox');
    if (!box) return;
    var dpr = Math.min(window.devicePixelRatio || 1, 2);
    var w = Math.max(100, box.clientWidth);
    var h = Math.max(160, box.clientHeight);
    waterCanvas.width = Math.round(w * dpr);
    waterCanvas.height = Math.round(h * dpr);
    if (waterCtx) waterCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  function addWaterRippleNorm(nx, ny, strength) {
    if (waterReduced) return;
    ripples.push({ nx: nx, ny: ny, r: 4, maxR: 130 * (strength || 1), alpha: 0.48 });
    if (ripples.length > 8) ripples.shift();
    scheduleWaterFrame();
  }

  function drawWaterPool(ts) {
    waterRaf = 0;
    if (!waterCtx || !waterCanvas || !waterVisible || document.hidden || hubMode !== 'calendar') return;
    var box = document.getElementById('phWaterPoolBox');
    if (!box) return;
    var w = box.clientWidth || 320;
    var h = box.clientHeight || 260;
    var hr = new Date().getHours();

    var grad = waterCtx.createLinearGradient(0, 0, 0, h);
    if (hr < 6 || hr >= 20) {
      grad.addColorStop(0, '#DCE6F2');
      grad.addColorStop(1, '#EBF0F5');
    } else if (hr >= 17) {
      grad.addColorStop(0, '#F7E7DA');
      grad.addColorStop(0.5, '#E9EFF5');
      grad.addColorStop(1, '#E5EEF4');
    } else {
      grad.addColorStop(0, '#D7E8F7');
      grad.addColorStop(0.55, '#ECF4FA');
      grad.addColorStop(1, '#E4EFF6');
    }
    waterCtx.clearRect(0, 0, w, h);
    waterCtx.fillStyle = grad;
    waterCtx.fillRect(0, 0, w, h);

    var t = (ts || 0) * 0.001;
    // Soft sun/sky caustic sheen
    waterCtx.save();
    waterCtx.globalAlpha = 0.24;
    var cx = w * (0.28 + 0.08 * Math.sin(t * 0.5));
    var cy = h * 0.16;
    var sun = waterCtx.createRadialGradient(cx, cy, 4, cx, cy, w * 0.55);
    sun.addColorStop(0, '#FFFFFF');
    sun.addColorStop(1, 'rgba(255,255,255,0)');
    waterCtx.fillStyle = sun;
    waterCtx.fillRect(0, 0, w, h);
    waterCtx.restore();

    for (var i = ripples.length - 1; i >= 0; i--) {
      var rp = ripples[i];
      rp.r += 2.6;
      rp.alpha *= 0.94;
      if (rp.alpha < 0.015 || rp.r > rp.maxR) {
        ripples.splice(i, 1);
        continue;
      }
      var rx = rp.nx * w;
      var ry = rp.ny * h;
      waterCtx.beginPath();
      waterCtx.arc(rx, ry, rp.r, 0, Math.PI * 2);
      waterCtx.strokeStyle = 'rgba(255,255,255,' + Math.min(0.85, rp.alpha * 1.4).toFixed(3) + ')';
      waterCtx.lineWidth = 2;
      waterCtx.stroke();

      waterCtx.beginPath();
      waterCtx.arc(rx, ry, Math.max(1, rp.r - 4), 0, Math.PI * 2);
      waterCtx.strokeStyle = 'rgba(56,120,175,' + (rp.alpha * 0.45).toFixed(3) + ')';
      waterCtx.lineWidth = 1.2;
      waterCtx.stroke();
    }

    if (ripples.length > 0 && !waterReduced) {
      waterRaf = requestAnimationFrame(drawWaterPool);
    }
  }

  function scheduleWaterFrame() {
    if (!waterRaf && waterVisible && !document.hidden && hubMode === 'calendar') {
      waterRaf = requestAnimationFrame(drawWaterPool);
    }
  }

  function initWaterCalendar() {
    waterCanvas = document.getElementById('phWaterCanvas');
    if (!waterCanvas) return;
    waterCtx = waterCanvas.getContext('2d');
    waterReduced = !!(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
    requestWaterResize();
    scheduleWaterFrame();

    var box = document.getElementById('phWaterPoolBox');
    if (box) {
      var scrubbing = false;
      var pressTimer = 0;
      box.addEventListener('pointerdown', function (e) {
        var rect = box.getBoundingClientRect();
        addWaterRippleNorm((e.clientX - rect.left) / Math.max(1, rect.width), (e.clientY - rect.top) / Math.max(1, rect.height), 1.0);
        pressTimer = setTimeout(function () { scrubbing = true; }, 190);
      });
      box.addEventListener('pointermove', function (e) {
        if (!scrubbing) return;
        var rect = box.getBoundingClientRect();
        addWaterRippleNorm((e.clientX - rect.left) / Math.max(1, rect.width), (e.clientY - rect.top) / Math.max(1, rect.height), 0.72);
        var el = document.elementFromPoint(e.clientX, e.clientY);
        var cell = el && el.closest ? el.closest('.ph-cal-cell') : null;
        var dKey = cell ? cell.getAttribute('data-day') : '';
        if (dKey && dKey !== lastScrubDay) {
          lastScrubDay = dKey;
          window.onSelectCalendarDay(dKey);
        }
      });
      var stopScrub = function () {
        if (pressTimer) clearTimeout(pressTimer);
        scrubbing = false;
        lastScrubDay = '';
      };
      box.addEventListener('pointerup', stopScrub);
      box.addEventListener('pointercancel', stopScrub);

      if (typeof IntersectionObserver !== 'undefined') {
        var io = new IntersectionObserver(function (entries) {
          waterVisible = !!(entries[0] && entries[0].isIntersecting);
          if (waterVisible) scheduleWaterFrame();
        }, { threshold: 0.05 });
        io.observe(box);
      }
    }
    document.addEventListener('visibilitychange', function () {
      if (!document.hidden && waterVisible) scheduleWaterFrame();
    });
    window.addEventListener('resize', function () {
      requestWaterResize();
      scheduleWaterFrame();
    });
  }

  var _origRender = render;
  render = function () {
    _origRender();
    renderStubFanAndCalendar();
    renderContextTriage();
  };

  bindModeSlideGesture();
  syncModeUI();
  initWaterCalendar();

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
