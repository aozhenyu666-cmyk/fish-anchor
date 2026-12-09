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
  };

  var wheelPhase = 0;
  var displayMinutes = 10;
  var lastSnappedMin = 10;
  var negotiatingStartMs = 0;
  var wheelRaf = 0;
  var draggingWheel = false;
  var quizSolved = false;
  var toastTimer = 0;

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
    if (!canvas) return;
    var ctx = canvas.getContext('2d');
    if (!ctx) return;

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

    // Outer ambient Halo ring
    ctx.beginPath();
    ctx.arc(cx, cy, r + 15, 0, Math.PI * 2);
    ctx.strokeStyle = 'rgba(47, 90, 246, 0.08)';
    ctx.lineWidth = 2;
    ctx.stroke();

    // Orbiting spark dot on outer bezel
    var orbX = cx + Math.cos(wheelPhase) * (r + 15);
    var orbY = cy + Math.sin(wheelPhase) * (r + 15);
    ctx.beginPath();
    ctx.arc(orbX, orbY, 3.8, 0, Math.PI * 2);
    ctx.fillStyle = state.mandatoryTakeover ? '#C83E37' : '#2F5AF6';
    ctx.fill();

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

    // Damped angular interpolation toward real selectedMinutes or countdown
    displayMinutes += (state.selectedMinutes - displayMinutes) * 0.26;
    if (Math.abs(state.selectedMinutes - displayMinutes) < 0.05) displayMinutes = state.selectedMinutes;

    // 6.0s DeepSeek Counsel Pressure Ring (strictly real elapsed timeout meter, zero decorative stars)
    if (negotiatingStartMs > 0) {
      var elMs = Math.max(0, Date.now() - negotiatingStartMs);
      var remRatio = Math.max(0, 1 - elMs / 6500);
      ctx.beginPath();
      ctx.arc(cx, cy, r + 15, -Math.PI / 2, -Math.PI / 2 + remRatio * Math.PI * 2);
      ctx.strokeStyle = '#2F5AF6';
      ctx.lineWidth = 3;
      ctx.stroke();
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
  }

  function animateWheel() {
    wheelPhase += state.microBlockRemainingSec > 0 ? 0.032 : 0.014;
    if (wheelPhase > Math.PI * 2) wheelPhase -= Math.PI * 2;
    drawWheelCanvas();
    if (typeof window.requestAnimationFrame === 'function') {
      wheelRaf = window.requestAnimationFrame(animateWheel);
    }
  }

  function renderDom() {
    var activeInput = document.activeElement;
    var typingInThought = activeInput && (activeInput.id === 'thoughtInput' || activeInput.id === 'negotiateInput');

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

    var banner = document.getElementById('takeoverBanner');
    var reasonEl = document.getElementById('takeoverReason');
    if (banner && reasonEl) {
      if (state.mandatoryTakeover || state.blockedPkg) {
        banner.classList.remove('hidden');
        reasonEl.textContent = state.takeoverReason || ('已拦截越界尝试，请从时之轮正向起手。');
      } else {
        banner.classList.add('hidden');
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
      if (modeTag) modeTag.textContent = '专注目运转中';
      if (digitsEl) digitsEl.innerHTML = (mm < 10 ? '0' + mm : mm) + ':' + (ss < 10 ? '0' + ss : ss);
      if (subHintEl) subHintEl.textContent = '专注窗已锁定 · 按节奏稳步推进';
    } else {
      if (modeTag) modeTag.textContent = state.mandatoryTakeover ? '点转即核销' : '拨转定槽';
      if (digitsEl) digitsEl.innerHTML = state.selectedMinutes + '<span class="unit">m</span>';
      if (subHintEl) subHintEl.textContent = '指尖顺时针拨环 · 低阻起手';
    }

    var presets = document.querySelectorAll('.preset-chip');
    for (var i = 0; i < presets.length; i++) {
      var p = presets[i];
      var m = parseInt(p.getAttribute('data-min') || '0', 10);
      if (m === state.selectedMinutes) p.classList.add('active');
      else p.classList.remove('active');
    }

    var card = state.card || {};
    var badgeEl = document.getElementById('cardBadge');
    var titleEl = document.getElementById('cardTitle');
    var subEl = document.getElementById('cardSubtitle');
    var btnEl = document.getElementById('primaryActionBtn');
    if (badgeEl) {
      badgeEl.textContent = card.badge || '随机聚焦';
      badgeEl.style.background = card.colorHex || '#2F5AF6';
    }
    if (titleEl) titleEl.textContent = card.title || '';
    if (subEl) subEl.textContent = card.subtitle || '';
    if (btnEl) btnEl.textContent = card.primaryActionLabel || ('转动开跑 ' + state.selectedMinutes + 'm');

    var quizBox = document.getElementById('quizBox');
    if (quizBox) {
      if (card.kind === 'one_quiz_spark' && Array.isArray(card.quizChoices) && card.quizChoices.length > 0) {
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
            if (ok) {
              quizSolved = true;
              showToast('答对了！点下方按钮直接开转 ' + state.selectedMinutes + 'm');
            } else {
              showToast(card.quizExplain ? '解析：' + card.quizExplain : '再看一眼题目选项~');
            }
            if (bridge() && bridge().recordQuizAnswer) {
              bridge().recordQuizAnswer(ok);
            }
          };
          quizBox.appendChild(b);
        });
      } else {
        quizBox.classList.add('hidden');
      }
    }

    var thoughtBox = document.getElementById('thoughtBox');
    if (thoughtBox && !typingInThought) {
      if (card.kind === 'one_thought_harvest') thoughtBox.classList.remove('hidden');
      else thoughtBox.classList.add('hidden');
    }

    var bankStat = document.getElementById('bankStatText');
    if (bankStat) {
      bankStat.textContent = '放风 ' + (state.breakBankMin || 0) + 'm · 今日 ' + (state.todayCompletedSlices || 0) + '/' + (state.dailyTargetSlots || 25) + ' 槽';
    }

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

    drawWheelCanvas();
  }

  function escapeHtml(s) {
    return String(s || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;');
  }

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

  window.onShuffleSpotlight = function () {
    quizSolved = false;
    if (bridge() && bridge().shuffleCard) {
      bridge().shuffleCard();
    }
  };

  window.onPrimaryCardAction = function () {
    var kind = (state.card && state.card.kind) || 'wheel_ignite';
    var thoughtInput = document.getElementById('thoughtInput');
    var noteText = thoughtInput ? String(thoughtInput.value || '').trim() : '';
    if (kind === 'one_thought_harvest' && noteText.length < 4) {
      showToast('先敲至少 4 个字倒空脑中杂念');
      return;
    }
    if (kind === 'one_quiz_spark' && !quizSolved) {
      showToast('先点一个选项热身激活大脑');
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

  window.onTapTrialPause = function () {
    if (bridge() && bridge().pauseTrialFor15m) bridge().pauseTrialFor15m();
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
    var kinds = ['wheel_ignite', 'one_quiz_spark', 'gemini_live_bridge', 'one_thought_harvest', 'next_slice_execute', 'low_resistance_reset'];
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
        safeApps: [
          { pkg: 'com.google.android.apps.bard', label: 'Gemini', tag: '外脑' },
          { pkg: 'fish.anchor', label: '主控制台', tag: '驾驶舱' },
        ],
      });
    });
    window.onNegotiateResult({
      action: 'downscale',
      anchor12: '翻开P14做1题',
      minutes: 10,
      reason: 'DS测试降阶通过',
    });
    return {
      ok: true,
      selectedMinutes: state.selectedMinutes,
      renderedApps: document.getElementById('safeAppGrid').children.length,
    };
  };

  bindCanvasDrag();
  renderDom();
  animateWheel();
})();
