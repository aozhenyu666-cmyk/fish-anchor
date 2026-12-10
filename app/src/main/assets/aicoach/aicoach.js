(function () {
  var state = {
    configured: false,
    baseUrl: '',
    model: 'deepseek-chat',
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
  };

  var personas = [
    { code: 'verifier', label: '冷峻验收裁判', prefix: '[角色:严苛验收裁判] ' },
    { code: 'planner', label: '计划破冰参谋', prefix: '[角色:低阻破冰参谋] ' },
    { code: 'scout', label: '72h排雷侦察员', prefix: '[角色:现实排雷侦察] ' },
  ];
  var personaIdx = 0;
  var attachments = { ledger: false, image: false, deadlines: false };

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
    setTimeout(function () { t.classList.add('hidden'); }, 2400);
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

    var stream = document.getElementById('chatStream');
    if (!stream) return;
    var msgs = Array.isArray(state.messages) ? state.messages : [];
    if (msgs.length === 0) {
      stream.innerHTML =
        '<div class="msg-card assistant">' +
        '<div class="msg-meta"><span>RikkaHub 风格 · 本地参谋工作室</span><span>就绪</span></div>' +
        '<div class="msg-body">可直接切换模型与人格预设，支持 <code>Markdown</code>、公式排版、思考链折叠与一键挂载 24h 用时/最新拍照，每条回复都能直接切成今日 10m 积木或写入 Obsidian。</div>' +
        '</div>';
      return;
    }

    var parts = [];
    msgs.forEach(function (m, idx) {
      var isUser = m.role === 'user';
      parts.push('<div class="msg-card ' + (isUser ? 'user' : 'assistant') + '">');
      parts.push('<div class="msg-meta"><span>' + esc(isUser ? '我' : (m.moodTag || '语锚主脑')) + '</span><span>' + esc(m.timeText || '') + '</span></div>');
      parts.push('<div class="msg-body">' + (isUser ? esc(m.content || '').replace(/\n/g, '<br/>') : renderRichMarkdown(m.content || '')) + '</div>');
      if (!isUser && Array.isArray(m.toolBadges) && m.toolBadges.length > 0) {
        parts.push('<div class="tool-badges">' + esc(m.toolBadges.join(' · ')) + '</div>');
      }
      if (!isUser && (m.content || '').length >= 16) {
        parts.push('<div class="msg-actions">');
        parts.push('<button type="button" class="act-mini primary" onclick="msgToSlices(' + idx + ')">+ 切入今日 10m 队列</button>');
        parts.push('<button type="button" class="act-mini" onclick="msgToDeadline(' + idx + ')">+ 挂 72h 死线</button>');
        parts.push('<button type="button" class="act-mini" onclick="msgToObsidian(' + idx + ')">+ 存 Obsidian</button>');
        parts.push('<button type="button" class="act-mini" onclick="copyMsg(' + idx + ')">复制</button>');
        parts.push('</div>');
      }
      parts.push('</div>');
    });
    stream.innerHTML = parts.join('');
    stream.scrollTop = stream.scrollHeight;
  }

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

  window.sendQuick = function (prompt) {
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
  window.copyMsg = function (idx) {
    var m = state.messages[idx];
    if (m && bridge() && bridge().copyText) {
      bridge().copyText(m.content || '');
    }
  };

  window.closeSheet = function () {
    var bd = document.getElementById('sheetBackdrop');
    if (bd) bd.classList.add('hidden');
  };
  window.onBackdropClick = function (e) {
    if (e && e.target && e.target.id === 'sheetBackdrop') window.closeSheet();
  };

  window.openApiDrawer = function () {
    var titleEl = document.getElementById('sheetTitle');
    var bodyEl = document.getElementById('sheetBody');
    var bd = document.getElementById('sheetBackdrop');
    if (!bd || !bodyEl) return;
    if (titleEl) titleEl.textContent = 'RikkaHub 多提供商 API 工作室';

    var presetsHtml = (state.presets || []).map(function (p, i) {
      return '<button type="button" class="q-chip" onclick="applyPreset(' + i + ')">' + esc(p.name) + '</button>';
    }).join('');
    var modelsList = (state.fetchedModels && state.fetchedModels.length > 0)
      ? state.fetchedModels
      : ['deepseek-chat', 'deepseek-reasoner', 'gemini-2.5-flash', 'gpt-4o-mini'];
    var modelChips = modelsList.slice(0, 12).map(function (m) {
      return '<button type="button" class="q-chip" onclick="pickModel(\'' + esc(m) + '\')">' + esc(m) + '</button>';
    }).join('');

    bodyEl.innerHTML =
      '<p style="font-size:12px;color:#525E72;margin-top:0;">探活状态：<strong>' + esc(state.probeNote || '未测试') + '</strong></p>' +
      '<div class="preset-strip">' + presetsHtml + '</div>' +
      '<label class="field-label">Base URL</label>' +
      '<input id="apiBaseIn" class="field-input" value="' + esc(state.baseUrl || '') + '" placeholder="OpenAI 兼容接口地址" />' +
      '<label class="field-label">API Key (' + (state.configured ? ('已存 ' + esc(state.keyMask || '****')) : '未配置') + ')</label>' +
      '<input id="apiKeyIn" type="password" class="field-input" placeholder="粘贴 sk-... (留空保留当前 Key)" />' +
      '<label class="field-label">模型名称</label>' +
      '<input id="apiModelIn" class="field-input" value="' + esc(state.model || 'deepseek-chat') + '" />' +
      '<div class="preset-strip" style="margin-top:8px;">' + modelChips + '</div>' +
      '<button type="button" class="btn-block blue" onclick="fetchModelsNow()">拉取服务端可用 /models 列表</button>' +
      '<button type="button" class="btn-block dark" onclick="saveAndTestApi()">保存配置并实测连通 + 延迟</button>' +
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
      '<div style="font-size:12.5px;font-weight:800;color:#111622;margin-bottom:6px;">模型参数设置 (RikkaHub 同款微调)</div>' +
      '<label class="field-label">Temperature 温度 (0.0 – 1.5)</label>' +
      '<input id="paramTempIn" type="number" step="0.05" min="0" max="1.5" class="field-input" value="' + esc(state.temperature != null ? state.temperature : 0.65) + '" />' +
      '<label class="field-label">上下文窗口条数 (4 – 32)</label>' +
      '<input id="paramCtxIn" type="number" step="1" min="4" max="32" class="field-input" value="' + esc(state.maxContextMsgs != null ? state.maxContextMsgs : 12) + '" />' +
      '<button type="button" class="btn-block dark" onclick="saveModelParamsNow()">保存模型参数</button>';
    bd.classList.remove('hidden');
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

  window.renderStudioState = function (next) {
    if (!next || typeof next !== 'object') return;
    Object.keys(next).forEach(function (k) { state[k] = next[k]; });
    render();
  };

  window.onModelsFetched = function (list) {
    if (Array.isArray(list) && list.length > 0) {
      state.fetchedModels = list;
      showToast('已拉取 ' + list.length + ' 个可用模型');
      if (!document.getElementById('sheetBackdrop').classList.contains('hidden')) {
        window.openApiDrawer();
      }
    }
  };

  render();
})();
