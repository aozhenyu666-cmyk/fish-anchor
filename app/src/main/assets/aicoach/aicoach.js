(function () {
  var state = {
    configured: false,
    baseUrl: '',
    model: 'deepseek-chat',
    fallbackModel: '',
    keyMask: '',
    temperature: 0.65,
    maxContextMsgs: 12,
    probeOk: false,
    probeNote: '未实测',
    sending: false,
    presets: [],
    fetchedModels: [],
    skills: [],
    messages: [],
    freshImageAvailable: false,
    dailyKpi: { resumesSent: 0, resumesTarget: 5, studyMin: 0, studyTargetMin: 120, questionsSolved: 0, questionsTarget: 30, liveMin: 0, liveTargetMin: 60 },
    vaultSyncedCount: 0,
    unreadHighIntelCount: 0,
  };

  var personas = [
    { code: 'pingpong', label: '六牌单发乒乓教练', prefix: '[角色:六牌单发乒乓教练-仅围绕1精简/2预判/3联想/4提问/5体系/6回想每次只出1张牌，先戳1个漏洞再抛下一球，不超60字] ' },
    { code: 'vault_interrogator', label: '知识库质询主脑', prefix: '[角色:一对一知识库质询主脑-先查我的今日指标与Obsidian旧账，抽1个尖锐问题逼我实答并配interactive widgets] ' },
    { code: 'verifier', label: '冷峻验收裁判', prefix: '[角色:严苛验收裁判] ' },
    { code: 'planner', label: '计划破冰参谋', prefix: '[角色:低阻破冰参谋] ' },
    { code: 'scout', label: '72h排雷侦察员', prefix: '[角色:现实排雷侦察] ' },
  ];
  var personaIdx = 0;
  var attachments = { ledger: false, image: false, deadlines: false };
  var trayOpen = false;

  var toastTimer = 0;

  function bridge() { return window.AiStudioBridge || null; }

  function esc(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function showToast(msg) {
    var t = document.getElementById('toastBar');
    if (!t) return;
    t.textContent = msg || '';
    t.classList.remove('hidden');
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { t.classList.add('hidden'); }, 2400);
  }

  function renderRichMarkdown(raw) {
    var src = String(raw || '');
    var thinkBlocks = [];
    src = src.replace(/<think>([\s\S]*?)<\/think>/gi, function (_, inner) {
      var idx = thinkBlocks.length;
      thinkBlocks.push(inner.trim());
      return '@@THINK_' + idx + '@@';
    });

    var codeBlocks = [];
    src = src.replace(/```([a-zA-Z0-9_-]*)\n?([\s\S]*?)```/g, function (_, lang, code) {
      var idx = codeBlocks.length;
      codeBlocks.push({ lang: lang || '', code: code || '' });
      return '@@CODE_' + idx + '@@';
    });

    var html = esc(src);
    html = html.replace(/\$\$([\s\S]*?)\$\$/g, function (_, f) {
      return '<div class="math-pill" style="display:block;margin:6px 0;">' + f.trim() + '</div>';
    });
    html = html.replace(/\$([^$\n]+)\$/g, '<span class="math-pill">$1</span>');
    html = html.replace(/`([^`\n]+)`/g, '<code>$1</code>');
    html = html.replace(/^### (.+)$/gm, '<strong>$1</strong>');
    html = html.replace(/^## (.+)$/gm, '<strong style="font-size:15px;">$1</strong>');
    html = html.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
    html = html.replace(/\n/g, '<br/>');

    html = html.replace(/@@CODE_(\d+)@@/g, function (_, i) {
      var item = codeBlocks[parseInt(i, 10)] || { code: '' };
      return '<pre><code>' + esc(item.code) + '</code></pre>';
    });
    html = html.replace(/@@THINK_(\d+)@@/g, function (_, i) {
      var body = thinkBlocks[parseInt(i, 10)] || '';
      return '<details class="think-box"><summary>深度思考过程（点击展开）</summary><div style="margin-top:6px;white-space:pre-wrap;">' + esc(body) + '</div></details>';
    });
    return html;
  }

  function render() {
    var dot = document.getElementById('apiDot');
    var pLbl = document.getElementById('personaLabel');
    var mTag = document.getElementById('modelTag');
    var sendBtn = document.getElementById('sendBtn');

    if (dot) {
      dot.className = 'status-dot ' + (state.configured ? (state.probeOk ? 'ok' : '') : 'err');
    }
    if (pLbl) pLbl.textContent = personas[personaIdx].label;
    if (mTag) mTag.textContent = state.configured ? (state.model || '已配') : '未填Key';
    if (sendBtn) sendBtn.textContent = state.sending ? '响应中' : '发送';

    var attL = document.getElementById('attLedgerBtn');
    var attI = document.getElementById('attImageBtn');
    var attD = document.getElementById('attDeadlineBtn');
    if (attL) attL.classList.toggle('active', attachments.ledger);
    if (attI) {
      attI.classList.toggle('active', attachments.image);
      attI.textContent = state.freshImageAvailable ? '+ 挂最新书桌/题图(有图)' : '+ 挂最新书桌/题图';
    }
    if (attD) attD.classList.toggle('active', attachments.deadlines);
    var activeCnt = (attachments.ledger ? 1 : 0) + (attachments.image ? 1 : 0) + (attachments.deadlines ? 1 : 0);
    var tBtn = document.getElementById('trayToggleBtn');
    if (tBtn) {
      tBtn.classList.toggle('active', trayOpen || activeCnt > 0);
      tBtn.textContent = activeCnt > 0 ? ('+' + activeCnt) : (trayOpen ? '收起' : '+ 工具');
    }
    var tray = document.getElementById('composerTray');
    if (tray) tray.classList.toggle('hidden', !trayOpen);

    renderKpiHeader();
    renderTriageBanner();

    var stream = document.getElementById('chatStream');
    if (!stream) return;
    var msgs = Array.isArray(state.messages) ? state.messages : [];
    if (msgs.length === 0) {
      stream.innerHTML =
        '<div class="msg-card assistant">' +
        '<div class="msg-meta"><span>语锚内置 AI 参谋工作室</span><span>就绪</span></div>' +
        '<div class="msg-body"><strong class="serif-head" style="display:block;font-size:16px;margin-bottom:6px;">知识库质询 × 交互方框调度台</strong>点击顶部「主动质询」或下方卡片，参谋会自动翻出你的 Obsidian 旧账、未读微信/BOSS 急事和今日投递/学习短板，用可点击方框一对一逼你推进。</div>' +
        '<div class="coss-widget-stack"><div class="coss-widget-frame"><div class="coss-widget-card vault">' +
        '<div class="w-head"><span class="w-title">先做第 1 次真实校准</span><span class="w-badge vermilion">1对1开场</span></div>' +
        '<div class="w-sub">不想写长文？直接点下方按钮让参谋发起知识库质询或打开统筹台。</div>' +
        '<div class="w-actions-row">' +
        '<button type="button" class="w-btn-ink" onclick="onTriggerProactiveInterrogate()">发起知识库质询</button>' +
        '<button type="button" class="w-btn-ghost" onclick="openPlanningHubFromCoach()">打开统筹情报台</button>' +
        '</div></div></div></div>' +
        '</div>';
      return;
    }

    var parts = [];
    msgs.forEach(function (m, idx) {
      var isUser = m.role === 'user';
      var rawContent = m.content || '';
      var userDisplay = isUser ? rawContent.replace(/^\[角色:[^\]]+\]\s*/, '') : rawContent;
      var isAuth401 = !isUser && (/401|model_api_key_required|model_api_key_invalid|拒绝了当前 Key|认证失败/i.test(rawContent));
      parts.push('<div class="msg-card ' + (isUser ? 'user' : 'assistant') + '">');
      parts.push('<div class="msg-meta"><span>' + esc(isUser ? '我' : (m.moodTag || '语锚主脑')) + '</span><span>' + esc(m.timeText || '') + '</span></div>');
      parts.push('<div class="msg-body">' + (isUser ? esc(userDisplay).replace(/\n/g, '<br/>') : renderRichMarkdown(rawContent)) + '</div>');
      if (!isUser && Array.isArray(m.widgets) && m.widgets.length > 0) {
        parts.push(renderMessageWidgets(m.widgets, idx));
      }
      if (isAuth401) {
        parts.push('<div class="auth-fix-box">');
        parts.push('<div><strong>401 鉴权排查：</strong>当前走电脑 Agent2API 中枢时，电脑尚未填网关 Key；或者当前第三方 API Key 无效。点下面任一按钮立刻修通：</div>');
        parts.push('<div class="auth-fix-actions">');
        parts.push('<button type="button" class="act-mini primary" onclick="openApiConfigInMode(\'direct\')">切到直连 DeepSeek / 第三方 API</button>');
        parts.push('<button type="button" class="act-mini" onclick="openApiConfigInMode(\'pc_relay\')">补填电脑 Agent2API 网关 Key</button>');
        parts.push('</div></div>');
      }
      if (!isUser && Array.isArray(m.toolBadges) && m.toolBadges.length > 0) {
        parts.push('<div class="tool-badges">' + esc(m.toolBadges.join(' · ')) + '</div>');
      }
      if (!isUser && !isAuth401 && rawContent.length >= 16) {
        parts.push('<div class="msg-actions">');
        parts.push('<button type="button" class="act-mini primary" onclick="msgToSlices(' + idx + ')">+ 切入今日 10m 队列</button>');
        parts.push('<button type="button" class="act-mini" onclick="msgToMistake(' + idx + ')">+ 存错题卡</button>');
        parts.push('<button type="button" class="act-mini" onclick="msgToDeadline(' + idx + ')">+ 挂 72h 死线</button>');
        parts.push('<button type="button" class="act-mini" onclick="msgToObsidian(' + idx + ')">+ 存 Obsidian</button>');
        parts.push('<button type="button" class="act-mini" onclick="copyMsgAsMdCard(' + idx + ')">复制 MD 卡片</button>');
        parts.push('<button type="button" class="act-mini" onclick="copyMsg(' + idx + ')">复制</button>');
        parts.push('</div>');
      }
      parts.push('</div>');
    });
    stream.innerHTML = parts.join('');
    stream.scrollTop = stream.scrollHeight;
  }

  function renderKpiHeader() {
    var box = document.getElementById('coachKpiStrip');
    if (!box) return;
    var k = state.dailyKpi || {};
    var rSent = k.resumesSent || 0;
    var rTgt = k.resumesTarget || 5;
    var sMin = k.studyMin || 0;
    var sTgt = k.studyTargetMin || 120;
    var qCnt = k.questionsSolved || 0;
    var qTgt = k.questionsTarget || 30;
    var lMin = k.liveMin || 0;
    box.innerHTML =
      '<span class="kpi-mini-pill' + (rSent === 0 ? ' warn' : '') + '">投递 <strong>' + rSent + '/' + rTgt + '</strong></span>' +
      '<span class="kpi-mini-pill">学习 <strong>' + sMin + '/' + sTgt + 'm</strong></span>' +
      '<span class="kpi-mini-pill">刷题 <strong>' + qCnt + '/' + qTgt + '</strong></span>' +
      '<span class="kpi-mini-pill">Live <strong>' + lMin + 'm</strong></span>' +
      (state.unreadHighIntelCount > 0 ? '<span class="kpi-mini-pill warn">高优 <strong>' + state.unreadHighIntelCount + '条</strong></span>' : '');
  }

  function pct(val, target) {
    if (!target || target <= 0) return 0;
    return Math.max(0, Math.min(100, Math.round((val / target) * 100)));
  }

  function renderMessageWidgets(widgets, msgIdx) {
    var html = '<div class="coss-widget-stack">';
    widgets.forEach(function (w, wIdx) {
      var kind = String(w.kind || '');
      if (kind === 'kpi_tracker') {
        var kj = (w.kpiJson && Object.keys(w.kpiJson).length > 0) ? w.kpiJson : (state.dailyKpi || {});
        var rSent = kj.resumesSent != null ? kj.resumesSent : (state.dailyKpi.resumesSent || 0);
        var rTgt = kj.resumesTarget || 5;
        var sMin = kj.studyMin != null ? kj.studyMin : (state.dailyKpi.studyMin || 0);
        var sTgt = kj.studyTargetMin || 120;
        var qCnt = kj.questionsSolved != null ? kj.questionsSolved : (state.dailyKpi.questionsSolved || 0);
        var qTgt = kj.questionsTarget || 30;
        var lMin = kj.liveMin != null ? kj.liveMin : (state.dailyKpi.liveMin || 0);
        var lTgt = kj.liveTargetMin || 60;
        html += '<div class="coss-widget-frame"><div class="coss-widget-card">' +
          '<div class="w-head"><span class="w-title">' + esc(w.title || '今日硬指标方框') + '</span><span class="w-badge">' + esc(w.badge || '实时记账') + '</span></div>' +
          (w.subtitle ? '<div class="w-sub">' + esc(w.subtitle) + '</div>' : '') +
          '<div class="w-kpi-grid">' +
          '<div class="w-kpi-tile"><span class="w-kpi-label">今日投递简历</span><span class="w-kpi-val">' + rSent + ' / ' + rTgt + '</span><div class="w-kpi-bar"><div class="w-kpi-fill ' + (rSent === 0 ? 'vermilion' : 'sage') + '" style="width:' + pct(rSent, rTgt) + '%"></div></div></div>' +
          '<div class="w-kpi-tile"><span class="w-kpi-label">今日学习时长</span><span class="w-kpi-val">' + sMin + ' / ' + sTgt + 'm</span><div class="w-kpi-bar"><div class="w-kpi-fill" style="width:' + pct(sMin, sTgt) + '%"></div></div></div>' +
          '<div class="w-kpi-tile"><span class="w-kpi-label">今日刷题数</span><span class="w-kpi-val">' + qCnt + ' / ' + qTgt + '</span><div class="w-kpi-bar"><div class="w-kpi-fill" style="width:' + pct(qCnt, qTgt) + '%"></div></div></div>' +
          '<div class="w-kpi-tile"><span class="w-kpi-label">Live 伴航时长</span><span class="w-kpi-val">' + lMin + ' / ' + lTgt + 'm</span><div class="w-kpi-bar"><div class="w-kpi-fill sage" style="width:' + pct(lMin, lTgt) + '%"></div></div></div>' +
          '</div>' +
          '<div class="w-actions-row">' +
          '<button type="button" class="w-btn-ink" onclick="logKpiQuick(\'resumes\', 1, \'方框+1投递\')">+1 投递</button>' +
          '<button type="button" class="w-btn-ghost" onclick="logKpiQuick(\'study_min\', 15, \'纸面学习+15m\')">+15m 学习</button>' +
          '<button type="button" class="w-btn-ghost" onclick="logKpiQuick(\'questions\', 5, \'刷题+5题\')">+5 题</button>' +
          '</div></div></div>';
      } else if (kind === 'vault_interrogation') {
        var inpId = 'vwIn_' + msgIdx + '_' + wIdx;
        var optsHtml = '';
        if (Array.isArray(w.options) && w.options.length > 0) {
          optsHtml = '<div class="w-actions-row">' + w.options.map(function (opt) {
            return '<button type="button" class="w-btn-ghost" onclick="sendQuick(' + JSON.stringify(String(opt)) + ')">' + esc(opt) + '</button>';
          }).join('') + '</div>';
        }
        html += '<div class="coss-widget-frame"><div class="coss-widget-card vault">' +
          '<div class="w-head"><span class="w-title">' + esc(w.title || '知识库质询') + '</span><span class="w-badge vermilion">' + esc(w.badge || '必答方框') + '</span></div>' +
          (w.source ? '<div class="w-source">依据：' + esc(w.source) + '</div>' : '') +
          (w.subtitle ? '<div class="w-sub">' + esc(w.subtitle) + '</div>' : '') +
          '<div class="w-question">' + esc(w.prompt || '') + '</div>' +
          '<div class="w-answer-row">' +
          '<input id="' + inpId + '" class="w-input" maxlength="100" placeholder="写明页码 / 公司名 / 下一步时间点…" />' +
          '<button type="button" class="w-btn-ink" onclick="submitVaultWidget(' + JSON.stringify(String(w.id || '')) + ',' + JSON.stringify(String(w.source || '')) + ',' + JSON.stringify(String(w.prompt || '')) + ',\'' + inpId + '\')">提交 (+1m)</button>' +
          '</div>' + optsHtml +
          '</div></div>';
      } else if (kind === 'action_slice') {
        html += '<div class="coss-widget-frame"><div class="coss-widget-card slice">' +
          '<div class="w-head"><span class="w-title">' + esc(w.title || '10m 执行切片') + '</span><span class="w-badge sage">' + esc(w.badge || ((w.durationMin || 10) + 'm')) + '</span></div>' +
          '<div class="w-sub">' + esc(w.sliceTitle || w.subtitle || '') + '</div>' +
          '<div class="w-actions-row">' +
          '<button type="button" class="w-btn-ink" onclick="execWidgetSlice(' + JSON.stringify(String(w.sliceTitle || w.title || '')) + ',' + (w.durationMin || 10) + ',' + JSON.stringify(String(w.channelCode || 'open_study')) + ',true)">立即锁机开跑 ' + (w.durationMin || 10) + 'm</button>' +
          '<button type="button" class="w-btn-ghost" onclick="execWidgetSlice(' + JSON.stringify(String(w.sliceTitle || w.title || '')) + ',' + (w.durationMin || 10) + ',' + JSON.stringify(String(w.channelCode || 'open_study')) + ',false)">锁定到第 1 槽</button>' +
          '</div></div></div>';
      } else if (kind === 'choice_gate') {
        html += '<div class="coss-widget-frame"><div class="coss-widget-card">' +
          '<div class="w-head"><span class="w-title">' + esc(w.title || '快速拍板') + '</span><span class="w-badge">' + esc(w.badge || '点选即发') + '</span></div>' +
          (w.prompt || w.subtitle ? '<div class="w-sub">' + esc(w.prompt || w.subtitle) + '</div>' : '') +
          '<div class="w-choice-col">' + (w.options || []).map(function (opt) {
            return '<button type="button" class="w-choice-btn" onclick="sendQuick(' + JSON.stringify(String(opt)) + ')">' + esc(opt) + '</button>';
          }).join('') + '</div></div></div>';
      } else if (kind === 'intel_triage') {
        html += '<div class="coss-widget-frame"><div class="coss-widget-card intel">' +
          '<div class="w-head"><span class="w-title">' + esc(w.title || '高优微信/BOSS情报') + '</span><span class="w-badge vermilion">' + esc(w.badge || '高优直达') + '</span></div>' +
          '<div class="w-sub">' + esc(w.subtitle || '') + '</div>' +
          '<div class="w-actions-row">' +
          '<button type="button" class="w-btn-ink" onclick="handleWidgetIntel(' + JSON.stringify(String(w.itemId || '')) + ',\'to_slice\')">转 10m 切片</button>' +
          '<button type="button" class="w-btn-ghost" onclick="handleWidgetIntel(' + JSON.stringify(String(w.itemId || '')) + ',\'mark_done\')">已回复标已办</button>' +
          '</div></div></div>';
      } else if (kind === 'live_handoff') {
        html += '<div class="coss-widget-frame"><div class="coss-widget-card">' +
          '<div class="w-head"><span class="w-title">' + esc(w.title || '转 Gemini Live 语音共驾') + '</span><span class="w-badge sage">' + esc(w.badge || '防文字内耗') + '</span></div>' +
          (w.subtitle ? '<div class="w-sub">' + esc(w.subtitle) + '</div>' : '') +
          '<div class="w-actions-row">' +
          '<button type="button" class="w-btn-ink" onclick="onJumpExternalGemini()">带着上下文转入 Gemini Live</button>' +
          '</div></div></div>';
      }
    });
    html += '</div>';
    return html;
  }

  window.onTriggerProactiveInterrogate = function () {
    if (bridge() && bridge().triggerProactiveInterrogation) {
      showToast('正在翻查知识库与今日指标…');
      bridge().triggerProactiveInterrogation('');
    }
  };

  window.logKpiQuick = function (kind, delta, note) {
    if (bridge() && bridge().logDailyKpiFromCoach) {
      bridge().logDailyKpiFromCoach(kind, delta, note || '');
    }
  };

  window.submitVaultWidget = function (cardId, source, question, inputId) {
    var inp = document.getElementById(inputId);
    var ans = inp ? String(inp.value || '').trim() : '';
    if (!ans) {
      showToast('请先写出带数字/页码/公司名的实答');
      return;
    }
    if (bridge() && bridge().submitVaultAnswerFromWidget) {
      bridge().submitVaultAnswerFromWidget(cardId, source, question, ans);
    }
  };

  window.execWidgetSlice = function (title, dur, chCode, startNow) {
    if (bridge() && bridge().executeWidgetSliceAction) {
      bridge().executeWidgetSliceAction(title, dur, chCode, !!startNow);
    }
  };

  window.handleWidgetIntel = function (itemId, action) {
    if (bridge() && bridge().handleIntelFromWidget) {
      bridge().handleIntelFromWidget(itemId, action);
    }
  };

  window.openPlanningHubFromCoach = function () {
    trayOpen = false;
    if (bridge() && bridge().openPlanningHubFromCoach) {
      bridge().openPlanningHubFromCoach();
    }
  };

  window.onBack = function () {
    if (bridge() && bridge().goBack) bridge().goBack();
  };

  window.cyclePersona = function () {
    personaIdx = (personaIdx + 1) % personas.length;
    showToast('已切换视角：' + personas[personaIdx].label);
    render();
  };

  window.toggleAttach = function (key) {
    attachments[key] = !attachments[key];
    render();
  };

  window.toggleComposerTray = function () {
    trayOpen = !trayOpen;
    render();
  };

  window.onVoiceInputClick = function () {
    if (bridge() && bridge().startVoiceInput) {
      bridge().startVoiceInput();
    } else {
      showToast('请直接使用系统输入法语音转写');
    }
  };

  window.onAiStudioVoiceText = function (spoken) {
    var inp = document.getElementById('msgInput');
    if (inp && spoken) {
      inp.value = (inp.value ? inp.value + '，' : '') + spoken;
      inp.focus();
    }
  };

  window.sendQuick = function (prompt) {
    trayOpen = false;
    var inp = document.getElementById('msgInput');
    if (inp) inp.value = prompt;
    window.onSend();
  };

  window.onSend = function () {
    if (state.sending) {
      showToast('上一条请求仍在响应中...');
      return;
    }
    var inp = document.getElementById('msgInput');
    var raw = inp ? String(inp.value || '').trim() : '';
    if (!raw) return;
    if (inp) inp.value = '';
    var pfx = personas[personaIdx].prefix;
    if (bridge() && bridge().sendStudioMessage) {
      bridge().sendStudioMessage(
        pfx + raw,
        !!attachments.ledger,
        !!attachments.image,
        !!attachments.deadlines
      );
    }
    attachments.image = false;
    render();
  };

  window.onActivateMissionTunnelFromAi = function (code, mins) {
    trayOpen = false;
    render();
    if (bridge() && bridge().activateMissionTunnelFromAi) {
      bridge().activateMissionTunnelFromAi(code, mins || 25);
    }
  };

  window.startSixCardPingPongRound = function () {
    personaIdx = 0;
    trayOpen = false;
    attachments.deadlines = true;
    window.sendQuick('针对我当前最紧迫的一条现实目标，立刻用「六牌单发乒乓」出第 1 张牌（先抽 1精简 或 4提问，只问 1 句，不超过 50 字），等我回答后再戳漏洞并抛下一牌。');
  };

  window.openApiConfigInMode = function (mode) {
    window.openApiDrawer();
    window.switchApiModeTab(mode === 'pc_relay' ? 'pc_relay' : 'direct');
  };

  window.onJumpExternalGemini = function () {
    if (bridge() && bridge().jumpExternalGemini) bridge().jumpExternalGemini();
  };

  window.msgToSlices = function (idx) {
    var m = state.messages[idx];
    if (m && bridge() && bridge().convertMessageToSlices) {
      bridge().convertMessageToSlices(m.content || '');
    }
  };
  window.msgToDeadline = function (idx) {
    var m = state.messages[idx];
    if (m && bridge() && bridge().saveMessageAsRealTask) {
      bridge().saveMessageAsRealTask(m.content || '');
    }
  };
  window.msgToObsidian = function (idx) {
    var m = state.messages[idx];
    if (m && bridge() && bridge().saveMessageToObsidian) {
      bridge().saveMessageToObsidian(m.content || '');
    }
  };
  window.msgToMistake = function (idx) {
    var m = state.messages[idx];
    if (m && bridge() && bridge().saveMessageAsMistakeCard) {
      bridge().saveMessageAsMistakeCard(m.content || '');
    }
  };
  window.copyMsg = function (idx) {
    var m = state.messages[idx];
    if (m && bridge() && bridge().copyText) {
      bridge().copyText(m.content || '');
    }
  };

  window.copyMsgAsMdCard = function (idx) {
    var m = state.messages[idx];
    if (!m) return;
    if (bridge() && bridge().copyMarkdownCard) {
      bridge().copyMarkdownCard(m.content || '');
    } else if (bridge() && bridge().copyText) {
      bridge().copyText(m.content || '');
    }
  };

  window.onLaunchLive6DScreenCoach = function () {
    trayOpen = false;
    if (bridge() && bridge().launchLive6DScreenCoachFromCoach) {
      bridge().launchLive6DScreenCoachFromCoach();
    } else {
      showToast('请在 Android 实机发送六维读屏教练设定');
    }
  };

  window.closeSheet = function () {
    var bd = document.getElementById('sheetBackdrop');
    if (bd) bd.classList.add('hidden');
  };
  window.onBackdropClick = function (e) {
    if (e && e.target && e.target.id === 'sheetBackdrop') window.closeSheet();
  };

  var modelFilterQuery = '';
  var modelPageIndex = 0;
  var MODEL_PAGE_SIZE = 12;

  function getFilteredModels() {
    var src = (state.fetchedModels && state.fetchedModels.length > 0)
      ? state.fetchedModels
      : ['deepseek-chat', 'deepseek-reasoner', 'gemini-2.5-flash', 'gpt-4o-mini'];
    var q = (modelFilterQuery || '').trim().toLowerCase();
    if (!q) return src;
    return src.filter(function (m) { return String(m).toLowerCase().indexOf(q) >= 0; });
  }

  function renderModelPickerBody() {
    var box = document.getElementById('modelPickerList');
    var pageInfo = document.getElementById('modelPageInfo');
    if (!box) return;
    var list = getFilteredModels();
    var totalPages = Math.max(1, Math.ceil(list.length / MODEL_PAGE_SIZE));
    if (modelPageIndex >= totalPages) modelPageIndex = totalPages - 1;
    if (modelPageIndex < 0) modelPageIndex = 0;
    var slice = list.slice(modelPageIndex * MODEL_PAGE_SIZE, (modelPageIndex + 1) * MODEL_PAGE_SIZE);
    if (pageInfo) {
      pageInfo.textContent = '第 ' + (modelPageIndex + 1) + '/' + totalPages + ' 页 · 共 ' + list.length + ' 个模型';
    }
    if (!slice.length) {
      box.innerHTML = '<div style="font-size:12px;color:#525E72;padding:6px 0;">未匹配到模型，请清空搜索词或重新拉取 /models</div>';
      return;
    }
    box.innerHTML = slice.map(function (m) {
      var safeM = esc(m);
      return '<div style="display:flex;align-items:center;justify-content:space-between;gap:6px;padding:6px 8px;border:1px solid #E5EAF2;border-radius:10px;background:#F8FAFC;margin-bottom:6px;">' +
        '<span style="font-size:12px;font-weight:700;color:#111622;word-break:break-all;flex:1;">' + safeM + '</span>' +
        '<button type="button" class="q-chip" onclick="pickModel(\'' + safeM + '\')">设为主</button>' +
        '<button type="button" class="q-chip" onclick="pickFallbackModel(\'' + safeM + '\')">设为备</button>' +
        '</div>';
    }).join('');
  }

  window.onModelSearchInput = function (val) {
    modelFilterQuery = val || '';
    modelPageIndex = 0;
    renderModelPickerBody();
  };
  window.prevModelPage = function () {
    if (modelPageIndex > 0) { modelPageIndex -= 1; renderModelPickerBody(); }
  };
  window.nextModelPage = function () {
    var totalPages = Math.max(1, Math.ceil(getFilteredModels().length / MODEL_PAGE_SIZE));
    if (modelPageIndex + 1 < totalPages) { modelPageIndex += 1; renderModelPickerBody(); }
  };
  window.pickFallbackModel = function (mName) {
    var fb = document.getElementById('apiFallbackIn');
    if (fb) fb.value = mName;
    if (bridge() && bridge().saveFallbackModel) bridge().saveFallbackModel(mName);
  };

  var apiTabMode = 'direct'; // 'direct' | 'pc_relay'

  window.switchApiModeTab = function (tab) {
    apiTabMode = tab === 'pc_relay' ? 'pc_relay' : 'direct';
    var tDirect = document.getElementById('tabDirectBtn');
    var tPc = document.getElementById('tabPcBtn');
    var pDirect = document.getElementById('panelDirectApi');
    var pPc = document.getElementById('panelPcRelay');
    if (tDirect) tDirect.classList.toggle('active', apiTabMode === 'direct');
    if (tPc) tPc.classList.toggle('active', apiTabMode === 'pc_relay');
    if (pDirect) pDirect.style.display = apiTabMode === 'direct' ? 'block' : 'none';
    if (pPc) pPc.style.display = apiTabMode === 'pc_relay' ? 'block' : 'none';
    if (apiTabMode === 'direct') {
      var b = document.getElementById('apiBaseIn');
      if (b && (!b.value || b.value.indexOf('/api/ai') >= 0)) {
        b.value = 'https://api.deepseek.com/v1';
        var m = document.getElementById('apiModelIn');
        if (m && (!m.value || m.value === 'gemini-3-flash')) m.value = 'deepseek-chat';
      }
    } else {
      var b2 = document.getElementById('apiBaseIn');
      if (b2 && state.pcHost) {
        b2.value = state.isPcRelay && state.baseUrl ? state.baseUrl : ('https://' + state.pcHost + '/api/ai');
      }
    }
  };

  window.savePcGatewayKeyNow = function () {
    var k = (document.getElementById('pcGwKeyIn') && document.getElementById('pcGwKeyIn').value || '').trim();
    if (bridge() && bridge().savePcAgent2ApiGatewayKey) {
      bridge().savePcAgent2ApiGatewayKey(k);
    }
  };

  window.openApiDrawer = function () {
    var titleEl = document.getElementById('sheetTitle');
    var bodyEl = document.getElementById('sheetBody');
    var bd = document.getElementById('sheetBackdrop');
    if (!bd || !bodyEl) return;
    if (titleEl) titleEl.textContent = '语锚 AI 模型与反代配置';
    apiTabMode = state.isPcRelay ? 'pc_relay' : 'direct';

    var presetsHtml = (state.presets || []).map(function (p, i) {
      return '<button type="button" class="q-chip" onclick="applyPreset(' + i + ')">' + esc(p.name) + '</button>';
    }).join('');

    bodyEl.innerHTML =
      '<p style="font-size:12px;color:#525E72;margin-top:0;">探活状态：<strong>' + esc(state.probeNote || '未测试') + '</strong></p>' +
      '<div class="api-mode-tabs">' +
      '<button type="button" id="tabDirectBtn" class="api-mode-tab ' + (apiTabMode === 'direct' ? 'active' : '') + '" onclick="switchApiModeTab(\'direct\')">直连第三方 API</button>' +
      '<button type="button" id="tabPcBtn" class="api-mode-tab ' + (apiTabMode === 'pc_relay' ? 'active' : '') + '" onclick="switchApiModeTab(\'pc_relay\')">电脑 Agent2API 中枢</button>' +
      '</div>' +
      '<div id="panelPcRelay" style="display:' + (apiTabMode === 'pc_relay' ? 'block' : 'none') + ';margin-bottom:10px;padding:10px;border:1px solid #C7D7FE;background:#F4F7FF;border-radius:12px;">' +
      '<div style="font-size:12px;color:#1E3A8A;line-height:1.5;margin-bottom:8px;">如报 <code>HTTP 401 model_api_key_required</code>，请在电脑 Agent2API「网关 Key」页新建一把 Key 粘到下方，点一次即可写入电脑并打通：</div>' +
      '<label class="field-label" style="margin-top:2px;">电脑 Agent2API 网关 Key</label>' +
      '<input id="pcGwKeyIn" type="password" class="field-input" placeholder="粘贴电脑 Agent2API 生成的网关 Key" />' +
      '<div style="display:flex;gap:6px;margin-top:8px;">' +
      '<button type="button" class="btn-block blue" style="flex:1;margin:0;" onclick="savePcGatewayKeyNow()">写入网关 Key 并测活</button>' +
      '<button type="button" class="q-chip" style="padding:10px 12px;" onclick="applyPcAgent2ApiRelayNow()">直接连 :3065</button>' +
      '</div>' +
      '</div>' +
      '<div id="panelDirectApi" style="display:' + (apiTabMode === 'direct' ? 'block' : 'none') + ';">' +
      '<div class="preset-strip">' + presetsHtml + '</div>' +
      '<label class="field-label">Base URL（点上方预设会自动填入，避免误连电脑中枢）</label>' +
      '<input id="apiBaseIn" class="field-input" value="' + esc(state.isPcRelay ? 'https://api.deepseek.com/v1' : (state.baseUrl || '')) + '" placeholder="例如 https://api.deepseek.com/v1" />' +
      '<label class="field-label">API Key (' + (!state.isPcRelay && state.configured ? ('已存 ' + esc(state.keyMask || '****')) : '未填或填新 Key') + ')</label>' +
      '<input id="apiKeyIn" type="password" class="field-input" placeholder="粘贴服务商 sk-...（切换直连时请填对应 Key）" />' +
      '</div>' +
      '<label class="field-label">主模型名称</label>' +
      '<input id="apiModelIn" class="field-input" value="' + esc(state.model || 'deepseek-chat') + '" />' +
      '<label class="field-label">备用模型（主模型崩溃/超时自动切换）</label>' +
      '<input id="apiFallbackIn" class="field-input" value="' + esc(state.fallbackModel || '') + '" placeholder="选填：如 gpt-4o-mini / gemini-2.5-flash" />' +
      '<button type="button" class="btn-block blue" style="margin-top:8px;" onclick="fetchModelsNow()">拉取服务端可用 /models 列表</button>' +
      '<label class="field-label" style="margin-top:10px;">模型检索与分页选择</label>' +
      '<input id="modelSearchIn" class="field-input" value="' + esc(modelFilterQuery) + '" placeholder="输入关键词过滤（如 gemini / deepseek / flash）" oninput="onModelSearchInput(this.value)" />' +
      '<div style="display:flex;align-items:center;justify-content:space-between;margin:8px 0 6px;">' +
      '<button type="button" class="q-chip" onclick="prevModelPage()">上一页</button>' +
      '<span id="modelPageInfo" style="font-size:11.5px;color:#525E72;font-weight:700;"></span>' +
      '<button type="button" class="q-chip" onclick="nextModelPage()">下一页</button>' +
      '</div>' +
      '<div id="modelPickerList" style="max-height:220px;overflow-y:auto;"></div>' +
      '<button type="button" class="btn-block dark" onclick="saveAndTestApi()">保存主/备配置并实测连通 + 延迟</button>' +
      '<button type="button" class="btn-block" style="margin-top:8px;background:#EEF4FF;color:#2F5AF6;" onclick="openQuizStudioFromAi()">进入独立题库与错题工坊 ›</button>' +
      '<hr style="border:none;border-top:1px dashed #D7DFE9;margin:14px 0 10px;" />' +
      '<div style="font-size:12.5px;font-weight:800;color:#111622;margin-bottom:6px;">视觉专审通道（选填 · 专用于验收台真看草稿图）</div>' +
      '<div class="preset-strip">' +
      '<button type="button" class="q-chip" onclick="applyVisionPreset(\'https://open.bigmodel.cn/api/paas/v4\',\'glm-4v-flash\')">智谱 GLM-4V-Flash</button>' +
      '<button type="button" class="q-chip" onclick="applyVisionPreset(\'https://dashscope.aliyuncs.com/compatible-mode/v1\',\'qwen-vl-plus\')">通义 Qwen-VL</button>' +
      '<button type="button" class="q-chip" onclick="applyVisionPreset(\'https://openrouter.ai/api/v1\',\'google/gemini-2.0-flash-001\')">OpenRouter Gemini</button>' +
      '</div>' +
      '<label class="field-label">视觉 Base URL</label>' +
      '<input id="visBaseIn" class="field-input" value="' + esc(state.visionBaseUrl || '') + '" placeholder="留空则共用主接口" />' +
      '<label class="field-label">视觉 API Key (' + (state.visionKeyMask ? ('已存 ' + esc(state.visionKeyMask)) : '留空共用主Key') + ')</label>' +
      '<input id="visKeyIn" type="password" class="field-input" placeholder="独立视觉 Key（可留空）" />' +
      '<label class="field-label">视觉模型名</label>' +
      '<input id="visModelIn" class="field-input" value="' + esc(state.visionModel || '') + '" placeholder="如 glm-4v-flash / qwen-vl-plus" />' +
      '<button type="button" class="btn-block blue" onclick="saveVisionConfig()">保存视觉专审通道</button>' +
      '<hr style="border:none;border-top:1px dashed #D7DFE9;margin:14px 0 10px;" />' +
      '<div style="font-size:12.5px;font-weight:800;color:#111622;margin-bottom:6px;">模型参数微调</div>' +
      '<label class="field-label">Temperature 温度 (0.0 – 1.5)</label>' +
      '<input id="paramTempIn" type="number" step="0.05" min="0" max="1.5" class="field-input" value="' + esc(state.temperature != null ? state.temperature : 0.65) + '" />' +
      '<label class="field-label">上下文窗口条数 (4 – 32)</label>' +
      '<input id="paramCtxIn" type="number" step="1" min="4" max="32" class="field-input" value="' + esc(state.maxContextMsgs != null ? state.maxContextMsgs : 12) + '" />' +
      '<button type="button" class="btn-block dark" onclick="saveModelParamsNow()">保存模型参数</button>';
    bd.classList.remove('hidden');
    renderModelPickerBody();
  };

  window.openQuizStudioFromAi = function () {
    window.closeSheet();
    if (bridge() && bridge().openQuizStudioPage) bridge().openQuizStudioPage();
  };

  window.applyPcAgent2ApiRelayNow = function () {
    if (bridge() && bridge().applyPcAgent2ApiRelayPreset) {
      showToast('正在一键接入电脑 Agent2API 熔断网关...');
      bridge().applyPcAgent2ApiRelayPreset();
    }
  };

  window.saveModelParamsNow = function () {
    var t = (document.getElementById('paramTempIn').value || '0.65').trim();
    var c = parseInt(document.getElementById('paramCtxIn').value || '12', 10) || 12;
    if (bridge() && bridge().saveModelParams) {
      bridge().saveModelParams(t, c);
      window.closeSheet();
    }
  };

  window.applyVisionPreset = function (url, model) {
    var b = document.getElementById('visBaseIn');
    var m = document.getElementById('visModelIn');
    if (b) b.value = url;
    if (m) m.value = model;
  };

  window.saveVisionConfig = function () {
    var b = (document.getElementById('visBaseIn').value || '').trim();
    var k = (document.getElementById('visKeyIn').value || '').trim();
    var m = (document.getElementById('visModelIn').value || '').trim();
    if (bridge() && bridge().saveVisionConfig) {
      bridge().saveVisionConfig(b, k, m);
      window.closeSheet();
    }
  };

  window.applyPreset = function (idx) {
    var p = (state.presets || [])[idx];
    if (!p) return;
    var b = document.getElementById('apiBaseIn');
    var m = document.getElementById('apiModelIn');
    if (b) b.value = p.baseUrl || '';
    if (m) m.value = p.defaultModel || '';
  };

  window.pickModel = function (mName) {
    var m = document.getElementById('apiModelIn');
    if (m) m.value = mName;
  };

  window.fetchModelsNow = function () {
    var b = (document.getElementById('apiBaseIn').value || '').trim();
    var k = (document.getElementById('apiKeyIn').value || '').trim();
    if (bridge() && bridge().fetchModelsNow) {
      showToast('正在请求 /models ...');
      bridge().fetchModelsNow(b, k);
    }
  };

  window.saveAndTestApi = function () {
    var b = (document.getElementById('apiBaseIn').value || '').trim();
    var k = (document.getElementById('apiKeyIn').value || '').trim();
    var m = (document.getElementById('apiModelIn').value || '').trim();
    var fb = (document.getElementById('apiFallbackIn') && document.getElementById('apiFallbackIn').value || '').trim();
    if (bridge() && bridge().saveFallbackModel) {
      bridge().saveFallbackModel(fb);
    }
    if (bridge() && bridge().saveAndTestApi) {
      bridge().saveAndTestApi(b, k, m);
      window.closeSheet();
    }
  };

  window.onInjectSkillSheet = function () {
    var titleEl = document.getElementById('sheetTitle');
    var bodyEl = document.getElementById('sheetBody');
    var bd = document.getElementById('sheetBackdrop');
    if (!bd || !bodyEl) return;
    if (titleEl) titleEl.textContent = '注入 Gemini Skill 固件';
    var skills = state.skills || [];
    bodyEl.innerHTML = skills.map(function (sk) {
      return '<div class="msg-card assistant" style="margin-bottom:8px;">' +
        '<div style="font-weight:800;font-size:13.5px;">[' + esc(sk.badge) + '] ' + esc(sk.title) + '</div>' +
        '<div style="font-size:12px;color:#525E72;margin:4px 0 8px;">' + esc(sk.summary) + '</div>' +
        '<button type="button" class="act-mini primary" onclick="triggerSkill(\'' + esc(sk.code) + '\')">直接塞给 Gemini / 填入对话框</button>' +
        '</div>';
    }).join('');
    bd.classList.remove('hidden');
  };

  window.triggerSkill = function (code) {
    window.closeSheet();
    if (bridge() && bridge().launchSkillExternal) bridge().launchSkillExternal(code);
  };

  function renderTriageBanner() {
    var box = document.getElementById('triageBanner');
    if (!box) return;
    var tr = state.triage;
    if (!tr || typeof tr !== 'object') {
      box.classList.add('hidden');
      return;
    }
    var conf = Math.max(0, Math.min(100, tr.confidenceScore || 0));
    var gap = (Array.isArray(tr.missingGaps) && tr.missingGaps[0]) ? tr.missingGaps[0] : '';
    var hot = !!tr.shouldEscalateToGemini;
    var escMode = tr.escalationMode || 'gemini_deep_chat';
    var qOpt = (tr.sharpQuestions && tr.sharpQuestions[0] && tr.sharpQuestions[0].options && tr.sharpQuestions[0].options[0]) || null;
    box.className = 'triage-banner' + (hot ? ' urgent' : '');
    box.innerHTML =
      '<div class="triage-banner-row">' +
        '<span class="triage-conf-tag ym-tabular">分诊 ' + conf + '%</span>' +
        '<span class="triage-banner-txt">' + esc(gap ? ('盲区：' + gap) : (tr.escalationReason || '上下文清晰')) + '</span>' +
      '</div>' +
      '<div class="triage-banner-acts">' +
        (qOpt ? '<button type="button" class="triage-chip" data-note="' + esc(qOpt.injectNote || '') + '" onclick="onQuickTriageProbe(this.getAttribute(\'data-note\'))">补：' + esc(qOpt.label || '') + '</button>' : '') +
        '<button type="button" class="triage-chip' + (hot ? ' escalate' : '') + '" onclick="onEscalateCoachToGemini(\'' + esc(escMode) + '\')">' + (escMode === 'gemini_live_6d' ? '交 Gemini Live 接管' : '交由 Gemini 接管') + '</button>' +
      '</div>';
  }

  window.onQuickTriageProbe = function (note) {
    var inp = document.getElementById('msgInput');
    if (inp) {
      inp.value = note || '';
      inp.focus();
    }
  };

  window.onEscalateCoachToGemini = function (mode) {
    var inp = document.getElementById('msgInput');
    var note = inp ? String(inp.value || '').trim() : '';
    if (bridge() && bridge().escalateDossierToGemini) {
      bridge().escalateDossierToGemini(mode || 'gemini_deep_chat', note);
    } else {
      showToast('请在 Android 实机一键交接 Gemini');
    }
  };

  window.renderStudioState = function (next) {
    if (!next || typeof next !== 'object') return;
    Object.keys(next).forEach(function (k) { state[k] = next[k]; });
    render();
  };

  window.onModelsFetched = function (list) {
    if (Array.isArray(list) && list.length > 0) {
      state.fetchedModels = list;
      modelPageIndex = 0;
      showToast('已拉取 ' + list.length + ' 个可用模型');
      if (!document.getElementById('sheetBackdrop').classList.contains('hidden')) {
        renderModelPickerBody();
      }
    }
  };

  render();
})();
