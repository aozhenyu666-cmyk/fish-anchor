(function () {
  var state = null;
  var activeTab = 'p01';
  var activeMatterId = null;
  var selectedDur = 15;
  var selectedPosture = 'LIVE_DESK';
  var chatMatterFilter = '';
  var toastTimer = null;
  var ringTimer = null;
  var wheelIsStack = false;
  var appsCache = [];
  var quizState = { items: [], idx: 0, solved: 0, wrong: 0, wrongStems: [], answered: false };
  var fsrsState = { items: [], idx: 0, revealed: false };

  var HIDDEN_HINTS_KEY = 'ym_hidden_hints_v1';
  function loadHiddenHints() {
    try { return JSON.parse(localStorage.getItem(HIDDEN_HINTS_KEY) || '{}') || {}; } catch (e) { return {}; }
  }
  function saveHiddenHints(map) {
    try { localStorage.setItem(HIDDEN_HINTS_KEY, JSON.stringify(map)); } catch (e) {}
  }

  function bridge() { return window.NextBridge || null; }

  function showToast(msg) {
    var el = document.getElementById('toast');
    if (!el || !msg) return;
    el.textContent = msg;
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { el.classList.remove('show'); }, 2400);
  }

  function esc(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }

  function byId(id) { return document.getElementById(id); }

  function switchTab(id) {
    activeTab = id;
    document.querySelectorAll('.screen').forEach(function (s) {
      s.classList.toggle('active', s.id === id);
    });
    byId('dock').classList.toggle('hidden', id === 'p04');
    document.querySelectorAll('.dock-tab').forEach(function (t) {
      t.classList.toggle('active', t.getAttribute('data-tab') === id);
    });
  }

  function openSheet(id) { byId(id).classList.add('open'); }
  function closeSheet(id) { byId(id).classList.remove('open'); }

  function applyHintsVisibility() {
    var root = byId('appRoot');
    var ultra = !!(state && state.ultraCleanHints);
    root.classList.toggle('ultra-clean', ultra);
    var hidden = loadHiddenHints();
    var anyHidden = false;
    document.querySelectorAll('.hint-line[data-hint]').forEach(function (el) {
      var key = el.getAttribute('data-hint');
      var isH = !!hidden[key];
      el.classList.toggle('hint-hidden', isH);
      if (isH) anyHidden = true;
    });
    byId('hintRestoreBar').style.display = (!ultra && anyHidden) ? 'block' : 'none';
  }

  // ── N03 Liquid Glass Radial Wheel / Stacked Deck ───────────────────────────
  var WHEEL_ITEMS = [
    { id: 'quiz', label: '6 题快通', icon: '<path d="M9 11l3 3L22 4"/><path d="M21 12v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11"/>' },
    { id: 'fsrs', label: 'FSRS 抽背', icon: '<rect x="3" y="4" width="18" height="14" rx="2"/><line x1="7" y1="9" x2="17" y2="9"/><line x1="7" y1="13" x2="13" y2="13"/>' },
    { id: 'warmup', label: '2m 破冰', icon: '<path d="M13 2L3 14h9l-1 8 10-12h-9l1-8z"/>' },
    { id: 'scout', label: '3 问侦察', icon: '<circle cx="11" cy="11" r="7"/><line x1="21" y1="21" x2="16.65" y2="16.65"/>' },
    { id: 'live', label: '5 模态 Live', icon: '<path d="M12 1a3 3 0 0 0-3 3v8a3 3 0 0 0 6 0V4a3 3 0 0 0-3-3z"/><path d="M19 10v2a7 7 0 0 1-14 0v-2"/>' },
    { id: 'dt', label: 'DeepTutor', icon: '<path d="M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z"/><path d="M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z"/>' },
    { id: 'import', label: '导入计划', icon: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/>' },
    { id: 'export', label: '导出日报', icon: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/>' }
  ];

  function buildWheelDom() {
    var ring = byId('wheelRing');
    var stack = byId('wheelStack');
    var r = 112;
    var nodesHtml = WHEEL_ITEMS.map(function (it, idx) {
      var ang = (-90 + idx * 45) * Math.PI / 180;
      var x = Math.round(Math.cos(ang) * r);
      var y = Math.round(Math.sin(ang) * r);
      return '<button class="wheel-node" data-wheel="' + it.id + '" style="transform:translate(' + x + 'px,' + y + 'px);">' +
        '<svg class="ico" viewBox="0 0 24 24">' + it.icon + '</svg>' +
        '<span>' + esc(it.label) + '</span></button>';
    }).join('');
    ring.innerHTML = nodesHtml +
      '<button class="wheel-center" id="wheelCenterClose" aria-label="关闭"><svg class="ico" viewBox="0 0 24 24"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg></button>';
    stack.innerHTML = WHEEL_ITEMS.map(function (it) {
      return '<button class="stack-item" data-wheel="' + it.id + '">' +
        '<svg class="ico" viewBox="0 0 24 24">' + it.icon + '</svg><span>' + esc(it.label) + '</span></button>';
    }).join('');
    ring.querySelectorAll('[data-wheel]').forEach(function (btn) {
      btn.addEventListener('click', function () { handleWheelAction(btn.getAttribute('data-wheel')); });
    });
    stack.querySelectorAll('[data-wheel]').forEach(function (btn) {
      btn.addEventListener('click', function () { handleWheelAction(btn.getAttribute('data-wheel')); });
    });
    byId('wheelCenterClose').addEventListener('click', function () { closeSheet('sheetWheel'); });
  }

  function handleWheelAction(id) {
    closeSheet('sheetWheel');
    if (id === 'quiz') openQuizSheet();
    else if (id === 'fsrs') openFsrsSheet();
    else if (id === 'warmup') openWarmupSheet('');
    else if (id === 'scout') runScoutOnTop();
    else if (id === 'live') openSheet('sheetLiveModes');
    else if (id === 'dt') { if (bridge()) bridge().openDeepTutor5g(); }
    else if (id === 'import') openImportForm();
    else if (id === 'export') { if (bridge()) bridge().exportTodayReportToObsidian(); }
  }

  // ── Renderers ──────────────────────────────────────────────────────────────
  function renderAll(s) {
    if (!s) return;
    state = s;
    renderNow(s);
    renderMatters(s);
    renderGuard(s);
    renderFocus(s);
    renderChatDrawer(s);
    applyHintsVisibility();
  }

  function renderNow(s) {
    byId('topMetaChip').textContent = (s.breakBankMin || 0) + 'm · ' + (s.todayDoneCount || 0) + '组';
    byId('nowModeLabel').textContent = (s.timeModalityLabel || '工作模态') + (s.dueFsrsCount ? (' · 到期 ' + s.dueFsrsCount) : '');
    var liveDot = byId('liveDot');
    liveDot.className = 'dot ' + (s.liveOnline ? 'dot-green' : (s.liveGhostSuspected ? 'dot-amber' : 'dot-muted'));
    byId('livePillText').textContent = s.liveOnline ? '在线' : (s.liveGhostSuspected ? '假在线' : 'Live');

    var hookCard = byId('homeHookCard');
    if (s.homeHookActive) {
      hookCard.style.display = 'block';
      byId('homeHookText').textContent = s.outdoorBookmark || '已回屋，前 15 分钟收紧娱乐入口，先落桌面开干。';
    } else {
      hookCard.style.display = 'none';
    }

    var rec = s.recommendation || {};
    var dotCls = rec.decayScore >= 50 ? 'dot-terra' : (rec.decayScore >= 25 ? 'dot-blue' : 'dot-green');
    byId('recDot').className = 'dot ' + dotCls;
    byId('recEyebrow').textContent =
      rec.kind === 'REST_SILENT' ? '纯娱乐放风' :
      rec.kind === 'CHORE_BATCH' ? '固定清淤槽' :
      rec.kind === 'ECHO_FLAW' ? '到期盲区复测' :
      rec.decayScore ? ('主线浮顶 · 衰减 ' + Math.round(rec.decayScore)) : '准备推进';
    byId('recTitle').textContent = rec.title || '先建立 1 条主线事务';
    byId('recSub').textContent = rec.subtitle || '前往「事务」添加核心大事件（最多 3 条）';

    var notePill = byId('topNotePill');
    if (s.topNoteTitle) {
      notePill.style.display = 'flex';
      byId('topNoteText').textContent = s.topNoteTitle;
    } else notePill.style.display = 'none';

    var fsrsPill = byId('topFsrsPill');
    if (s.topFsrsHint) {
      fsrsPill.style.display = 'flex';
      byId('topFsrsText').textContent = s.topFsrsHint;
    } else fsrsPill.style.display = 'none';

    var slot = s.activeSlot || {};
    var running = slot.status === 'RUNNING' && slot.endsMs > Date.now();
    byId('btnStartFocusText').textContent = running
      ? '回到进行中切片'
      : rec.kind === 'REST_SILENT' ? '已彻底解冻'
      : rec.kind === 'CHORE_BATCH' ? '开启 15m 清淤槽'
      : ('开始这一组 · ' + selectedDur + 'm');

    var thresh = (s.guard && s.guard.liveDropThresholdSec) || 15;
    byId('postureTipText').textContent = '掉线或切出 ' + thresh + 's 强弹回';
    document.querySelectorAll('#durPills .dur-pill').forEach(function (b) {
      b.classList.toggle('active', Number(b.getAttribute('data-dur')) === selectedDur);
    });
    document.querySelectorAll('#postureGrid .posture-card').forEach(function (b) {
      b.classList.toggle('active', b.getAttribute('data-posture') === selectedPosture);
    });
  }

  function renderMatters(s) {
    var mls = s.mainlines || [];
    byId('mainlineLabel').textContent = '主线并行 · ' + mls.length + ' / 3';
    var mlEl = byId('mainlineList');
    if (!mls.length) {
      mlEl.innerHTML = '<div class="card card-compact"><div class="meta">暂无主线事务。点击右上角「新增主线」建立第 1 条核心大事件。</div></div>';
    } else {
      mlEl.innerHTML = mls.map(function (m) {
        var tone = m.decayTone || 'green';
        var dotCls = tone === 'terra' ? 'dot-terra' : (tone === 'blue' ? 'dot-blue' : 'dot-green');
        var barColor = tone === 'terra' ? 'var(--ym-accent-terra)' : (tone === 'blue' ? 'var(--ym-accent-blue)' : 'var(--ym-accent-green)');
        var pct = Math.min(100, Math.max(8, (m.progressSlots || 0) * 20));
        var statusBadge = m.status === 'BLOCKED'
          ? '<span class="badge badge-terra">BLOCKED</span>'
          : (m.failStreak > 0 ? '<span class="badge badge-amber">卡顿 ' + m.failStreak + '</span>' : '');
        var frag = m.latestFragment;
        var fragHtml = frag
          ? '<div class="frag-pill"><span class="frag-tag ' + (frag.source === 'echo_flaw' || frag.source === 'quiz_wrong' ? 'terra' : (frag.source === 'slot_receipt' ? 'green' : '')) + '">' +
            (frag.source === 'echo_flaw' ? '盲区' : frag.source === 'quiz_wrong' ? '错题' : frag.source === 'slot_receipt' ? '实绩' : '线索') +
            '</span><span class="frag-text">' + esc(frag.summary) + '</span></div>'
          : '';
        return '<div class="card card-compact">' +
          '<div class="eyebrow" style="margin-bottom:4px;">' +
          '<span style="display:inline-flex;align-items:center;gap:6px;color:var(--ym-ink-1);font-size:15px;font-weight:700;">' +
          '<span class="dot ' + dotCls + '"></span>' + esc(m.title) + ' ' + statusBadge + '</span>' +
          '<span>' + (m.idleDays || 0) + '天前</span></div>' +
          '<div class="meta">' + esc(m.nextStep || m.stage || '待填写下一棒书签') +
          (m.category === 'TOOL_MOD' ? (' · 工具 ' + (s.toolModSharePct || 0) + '%/15%') : '') +
          ' · 衰减 ' + Math.round(m.decayScore || 0) + '</div>' +
          '<div class="progress-track"><div class="progress-fill" style="width:' + pct + '%;background:' + barColor + ';"></div></div>' +
          fragHtml +
          '<div class="row-inline" style="margin-top:10px;">' +
          '<button class="btn-secondary" style="flex:1;min-height:34px;" data-mchat="' + esc(m.id) + '">对话</button>' +
          '<button class="btn-secondary blue" style="flex:1;min-height:34px;" data-mslice="' + esc(m.id) + '">切片</button>' +
          '<button class="btn-secondary" style="flex:1;min-height:34px;" data-mid="' + esc(m.id) + '">详情</button>' +
          '</div></div>';
      }).join('');
      mlEl.querySelectorAll('[data-mid]').forEach(function (el) {
        el.addEventListener('click', function () { openMatterDetail(el.getAttribute('data-mid')); });
      });
      mlEl.querySelectorAll('[data-mchat]').forEach(function (el) {
        el.addEventListener('click', function () { openChatForMatter(el.getAttribute('data-mchat')); });
      });
      mlEl.querySelectorAll('[data-mslice]').forEach(function (el) {
        el.addEventListener('click', function () {
          var mid = el.getAttribute('data-mslice');
          var m = (state.mainlines || []).filter(function (x) { return x.id === mid; })[0];
          if (m && bridge()) {
            bridge().startSliceWithPosture(m.id, m.title, selectedDur, selectedPosture, selectedDur >= 10 ? 'FULL_10M' : 'MICRO_3M', m.boundPkg || '');
            switchTab('p04');
          }
        });
      });
    }

    var inboxCard = byId('inboxCard');
    inboxCard.style.display = (s.inboxCount || 0) > 0 ? 'block' : 'none';
    byId('inboxCountText').textContent = (s.inboxCount || 0) + ' 条';

    var chores = s.chores || [];
    byId('choreCountLabel').textContent = chores.length + ' 件待清淤 · 工作时段静默隔离';
    byId('choreList').innerHTML = chores.map(function (c) {
      return '<div class="chore-item"><span>' + esc(c.title) + '</span>' +
        '<button class="btn-secondary" style="min-height:30px;padding:0 10px;font-size:11px;" data-cdone="' + esc(c.id) + '">完成</button></div>';
    }).join('');
    byId('choreList').querySelectorAll('[data-cdone]').forEach(function (btn) {
      btn.addEventListener('click', function () { if (bridge()) bridge().completeMatter(btn.getAttribute('data-cdone')); });
    });

    // Today's Achievement Ledger
    var achs = s.achievements || [];
    byId('achievementCountLabel').textContent = achs.length + ' 笔';
    var achCard = byId('achievementCard');
    if (!achs.length) {
      achCard.innerHTML = '<div class="meta">今日暂无实绩，完成 3m 书签存盘或 10m 整块 PASS 后会记在这里。</div>';
    } else {
      achCard.innerHTML = achs.map(function (a) {
        var sum = String(a.summary || '');
        var isFull = sum.indexOf('[FULL_10M PASS]') >= 0;
        var isMicro = sum.indexOf('[MICRO_3M]') >= 0;
        var isQuiz = sum.indexOf('[6题快通]') >= 0;
        var badge = isFull ? '<span class="badge badge-green">FULL PASS</span>'
          : isMicro ? '<span class="badge badge-blue">MICRO 3M</span>'
          : isQuiz ? '<span class="badge badge-green">6题快通</span>'
          : '<span class="badge badge-muted">实绩</span>';
        return '<div class="ledger-item"><span style="flex:1;min-width:0;">' + esc(sum.replace(/^\[[^\]]+\]\s*/, '')) + '</span>' + badge + '</div>';
      }).join('');
    }

    // Split Usage Card
    var u = s.usage || {};
    var tot = Math.max(0, u.totalMin || 0);
    byId('usageTotalLabel').textContent = tot + ' min';
    var av = Number(u.avoidancePct || 0);
    var avEl = byId('avoidanceBadge');
    avEl.textContent = '回避 ' + av + '%';
    avEl.className = 'badge ' + (av > 30 ? 'badge-terra' : 'badge-muted');

    var bar = byId('usageBar');
    if (tot <= 0) {
      bar.innerHTML = '';
    } else {
      bar.innerHTML =
        '<div class="usage-seg" style="width:' + ((u.studyMin || 0) / tot * 100) + '%;background:var(--ym-accent-green);"></div>' +
        '<div class="usage-seg" style="width:' + ((u.metaToolMin || 0) / tot * 100) + '%;background:#0D9488;"></div>' +
        '<div class="usage-seg" style="width:' + ((u.aiChatMin || 0) / tot * 100) + '%;background:#6366F1;"></div>' +
        '<div class="usage-seg" style="width:' + ((u.commMin || 0) / tot * 100) + '%;background:var(--ym-accent-blue);"></div>' +
        '<div class="usage-seg" style="width:' + ((u.hybridMin || 0) / tot * 100) + '%;background:var(--ym-accent-terra);"></div>' +
        '<div class="usage-seg" style="width:' + ((u.entMin || 0) / tot * 100) + '%;background:#64748B;"></div>';
    }
    byId('usageLegend').innerHTML =
      '<div class="legend-item"><span class="dot dot-green"></span>学习 ' + (u.studyMin || 0) + 'm</div>' +
      '<div class="legend-item"><span class="dot" style="background:#0D9488;"></span>元工具 ' + (u.metaToolMin || 0) + 'm</div>' +
      '<div class="legend-item"><span class="dot" style="background:#6366F1;"></span>AI对话 ' + (u.aiChatMin || 0) + 'm</div>' +
      '<div class="legend-item"><span class="dot dot-blue"></span>通讯 ' + (u.commMin || 0) + 'm</div>' +
      '<div class="legend-item"><span class="dot dot-terra"></span>混合 ' + (u.hybridMin || 0) + 'm</div>' +
      '<div class="legend-item"><span class="dot dot-muted"></span>娱乐 ' + (u.entMin || 0) + 'm</div>';

    var tops = u.topApps || [];
    byId('topAppsList').innerHTML = tops.length
      ? tops.map(function (ap) {
          return '<div class="app-usage-row"><span style="flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">' +
            esc(ap.label || ap.pkg) + '</span><span class="badge badge-muted">' + esc(ap.tag || '应用') +
            '</span><strong style="font-size:12px;">' + (ap.minutes || 0) + 'm</strong></div>';
        }).join('')
      : '<div class="meta">暂无今日 App 前台时长（请确认「使用统计」权限已开）</div>';
  }

  function renderGuard(s) {
    byId('dayModeText').textContent = s.dayModeLabel || '工作日模式';
    document.querySelectorAll('#modeSeg .seg-btn').forEach(function (btn) {
      btn.classList.toggle('active', btn.getAttribute('data-mode') === s.timeModality);
    });
    var g = s.guard || {};
    byId('freezeSubText').textContent = g.freezeStatus || ('保护 ' + (g.freezeTargetCount || 0) + ' 个纯娱乐');
    var fv = byId('freezeValText');
    fv.textContent = g.shizukuFreezeEnabled ? '已开启' : '伴侣态';
    fv.className = 'row-val' + (g.shizukuFreezeEnabled ? ' on' : '');

    byId('hybridValText').textContent = '剩 ' + Math.max(0, (g.bufferCap || 4) - (g.bufferUsed || 0)) + '/' + (g.bufferCap || 4);
    byId('guardBankText').textContent = (s.breakBankMin || 0) + ' / ' + (s.breakBankMaxMin || 120) + 'm';
    byId('choreSlotText').textContent = g.choreSlotTime || '17:30';
    byId('choreTimeInput').value = g.choreSlotTime || '17:30';

    var a2 = g.agent2Api || {};
    var bk = g.backupApi || {};
    var ch = g.agent2ChannelStatus || 'unknown';
    byId('a2StatusDot').className = 'dot ' + (ch === 'ok' ? 'dot-green' : (ch === 'blocked_400' || ch === 'auth_err' ? 'dot-amber' : (ch === 'degraded' ? 'dot-blue' : 'dot-muted')));
    byId('a2SubText').textContent = g.agent2LastMsg || (a2.baseUrl ? a2.activeModel : '未配置反代地址');
    var a2St = byId('a2StateText');
    a2St.textContent = ch === 'ok' ? '正常' : ch === 'blocked_400' ? '已熔断' : ch === 'auth_err' ? '鉴权错' : '配置';
    a2St.className = 'row-val' + (ch === 'ok' ? ' on' : (ch === 'blocked_400' || ch === 'auth_err' ? ' warn' : ''));

    if (!byId('a2BaseUrl').dataset.dirty) {
      byId('a2BaseUrl').value = a2.baseUrl || '';
      byId('a2ActiveModel').value = a2.activeModel || 'gemini-3-flash';
      byId('a2ModelsChain').value = (a2.modelsChain || []).join(',');
      if (g.hasAgent2Key) byId('a2ApiKey').value = '***KEEP***';
      byId('bkEnabled').checked = !!bk.enabled;
      byId('bkBaseUrl').value = bk.baseUrl || 'https://api.deepseek.com/v1';
      byId('bkModel').value = bk.model || 'deepseek-chat';
      if (g.hasBackupKey) byId('bkApiKey').value = '***KEEP***';
      byId('pcHubBaseUrl').value = a2.pcHubBaseUrl || '';
      if (g.hasPcToken) byId('pcHubToken').value = '***KEEP***';
      byId('deepTutorUrl').value = a2.deepTutorUrl || '';
      byId('pcBriefEnabled').checked = !!a2.pcVaultBriefEnabled;
      byId('pcSyncEnabled').checked = !!a2.pcSyncEnabled;
    }

    byId('obsSubText').textContent = g.obsidianBound
      ? ('已索引 ' + (g.obsidianCount || 0) + ' 篇 · ' + (g.obsidianStatus || '待回写'))
      : '未绑定目录（读写仅限 Yumao_Inbox/）';
    var obsSt = byId('obsStateText');
    obsSt.textContent = g.obsidianBound ? '已绑定' : '绑定';
    obsSt.className = 'row-val' + (g.obsidianBound ? ' on' : '');

    byId('liveDropValText').textContent = (g.liveDropThresholdSec || 15) + 's';
    var cv = byId('curfewValText');
    cv.textContent = g.nightCurfewEnabled ? '开启' : '关闭';
    cv.className = 'row-val' + (g.nightCurfewEnabled ? ' on' : '');
    byId('wifiSubText').textContent = g.homeWifiSsid ? ('已绑定：' + g.homeWifiSsid) : '未指定 SSID（仅手动触发）';
    if (!byId('homeWifiInput').dataset.dirty) byId('homeWifiInput').value = g.homeWifiSsid || '';

    var uc = byId('ultraCleanValText');
    uc.textContent = s.ultraCleanHints ? '开启' : '关闭';
    uc.className = 'row-val' + (s.ultraCleanHints ? ' on' : '');

    byId('policyVerSub').textContent = '当前 v' + (g.policyVersion || 1) + '（保留 ' + ((g.policyVersions || []).length) + ' 版）';
    var pSel = byId('policySelect');
    var vers = g.policyVersions || [];
    pSel.innerHTML = vers.length
      ? vers.map(function (v) { return '<option value="' + esc(v) + '">版本 v' + esc(v) + '</option>'; }).join('')
      : '<option value="' + esc(g.policyVersion || 1) + '">当前 v' + esc(g.policyVersion || 1) + '</option>';

    var h = s.health || {};
    var items = [
      ['a11y', '无障碍服务', h.a11y],
      ['notif', '通知监听', h.notif],
      ['usage', '使用统计', h.usage],
      ['overlay', '悬浮提醒', h.overlay],
      ['shizuku', 'Shizuku ' + (h.shizuku ? '在线' : '伴侣态'), h.shizuku],
      ['battery', '电池白名单', h.battery]
    ];
    var hg = byId('healthGrid');
    hg.innerHTML = items.map(function (it) {
      return '<span class="health-item" data-perm="' + it[0] + '"><span class="dot ' + (it[2] ? 'dot-green' : 'dot-muted') + '"></span>' + esc(it[1]) + '</span>';
    }).join('');
    hg.querySelectorAll('[data-perm]').forEach(function (el) {
      el.addEventListener('click', function () {
        if (bridge()) bridge().openPermissionSetting(el.getAttribute('data-perm'));
      });
    });

    var crashCard = byId('crashCard');
    var crashText = (s.lastCrash || '').trim();
    crashCard.style.display = crashText ? 'block' : 'none';
    if (crashText) byId('crashLogText').textContent = crashText.slice(0, 1200);
  }

  function renderFocus(s) {
    var slot = s.activeSlot || {};
    var pLabel = slot.postureMode === 'OUTDOOR_VOICE' ? '户外纯语音'
      : slot.postureMode === 'SILENT_SINGLE_APP' ? '静默单应用'
      : slot.postureMode === 'CHORE_BATCH' ? '杂事清淤'
      : '纸笔 Live 镜头';
    byId('focusPostureBadge').textContent = pLabel;
    byId('focusSlotTitle').textContent = slot.title || '专注切片';
    byId('focusLiveDot').className = 'dot ' + (s.liveOnline ? 'dot-green' : 'dot-muted');
    byId('btnToggleMicroBox').textContent = slot.postureMode === 'OUTDOOR_VOICE' ? '存路书签回屋' : '满 3m 存书签';
    clearInterval(ringTimer);
    function tick() {
      var ends = slot.endsMs || 0;
      var total = Math.max(1, (slot.durationMin || 15) * 60);
      var rem = ends > 0 ? Math.max(0, Math.round((ends - Date.now()) / 1000)) : total;
      var mm = String(Math.floor(rem / 60)).padStart(2, '0');
      var ss = String(rem % 60).padStart(2, '0');
      byId('focusClock').textContent = mm + ':' + ss;
      var ratio = Math.min(1, Math.max(0, (total - rem) / total));
      byId('ringArc').setAttribute('stroke-dashoffset', String(Math.round(672 * ratio)));
    }
    tick();
    if (slot.status === 'RUNNING') ringTimer = setInterval(tick, 1000);
  }

  // ── Partitioned Chat Drawer ────────────────────────────────────────────────
  function renderChatDrawer(s) {
    var mls = s.mainlines || [];
    var chips = '<button class="chip ' + (chatMatterFilter === '' ? 'active' : '') + '" data-cm="">全部/通用</button>' +
      mls.map(function (m) {
        return '<button class="chip ' + (chatMatterFilter === m.id ? 'active' : '') + '" data-cm="' + esc(m.id) + '">' + esc(m.title.slice(0, 8)) + '</button>';
      }).join('');
    var chipBox = byId('chatMatterChips');
    chipBox.innerHTML = chips;
    chipBox.querySelectorAll('[data-cm]').forEach(function (b) {
      b.addEventListener('click', function () {
        chatMatterFilter = b.getAttribute('data-cm');
        if (bridge()) bridge().createChatSession(chatMatterFilter, chatMatterFilter ? '主线推进' : '通用对话');
      });
    });

    var sessions = s.chatSessions || [];
    var oldPanel = byId('oldChatsPanel');
    oldPanel.innerHTML = sessions.length
      ? sessions.map(function (cs) {
          var isCur = cs.sessionId === s.activeSessionId;
          return '<div class="ledger-item" style="cursor:pointer;" data-sws="' + esc(cs.sessionId) + '">' +
            '<span style="flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">' +
            (isCur ? '[当前] ' : (cs.isCollapsed ? '[折叠] ' : '')) + esc(cs.sessionTitle || cs.sessionId) + '</span>' +
            '<span class="meta">' + (cs.messageCount || 0) + '条</span></div>';
        }).join('')
      : '<div class="meta">暂无历史会话</div>';
    oldPanel.querySelectorAll('[data-sws]').forEach(function (el) {
      el.addEventListener('click', function () {
        oldPanel.style.display = 'none';
        if (bridge()) bridge().switchChatSession(el.getAttribute('data-sws'));
      });
    });

    var msgs = s.sessionMessages || [];
    var box = byId('chatMessagesBox');
    if (!msgs.length) {
      box.innerHTML = '<div class="ai-bubble"><div class="body-text">本会话仅携带自身上下文（不拼旧对话全历史）。发一句话同步进展或提问。</div></div>';
    } else {
      box.innerHTML = msgs.map(function (row) {
        if (row.role === 'user') return '<div class="user-bubble">' + esc(row.content) + '</div>';
        return '<div class="ai-bubble"><div class="body-text">' + esc(row.content) + '</div>' +
          '<div class="ai-actions">' +
          '<button class="btn-secondary" style="min-height:30px;padding:0 10px;" data-note="' + esc(row.content) + '">沉淀进笔记</button>' +
          '<button class="btn-secondary blue" style="min-height:30px;padding:0 10px;" data-toslice="' + esc(row.content.slice(0, 28)) + '">转 10m 切片</button>' +
          '</div></div>';
      }).join('');
      box.querySelectorAll('[data-note]').forEach(function (b) {
        b.addEventListener('click', function () {
          if (bridge()) bridge().saveNoteToObsidian('对话摘录', b.getAttribute('data-note'), chatMatterFilter);
        });
      });
      box.querySelectorAll('[data-toslice]').forEach(function (b) {
        b.addEventListener('click', function () {
          closeSheet('sheetChat');
          if (bridge()) bridge().startSliceWithPosture(chatMatterFilter, b.getAttribute('data-toslice') || '对话转切片', 10, selectedPosture, 'FULL_10M', '');
          switchTab('p04');
        });
      });
      box.scrollTop = box.scrollHeight;
    }
  }

  function openChatForMatter(mid) {
    chatMatterFilter = mid || '';
    if (bridge()) bridge().createChatSession(chatMatterFilter, mid ? '主线推进' : '通用对话');
    openSheet('sheetChat');
  }

  // ── Matter Detail (P05) ────────────────────────────────────────────────────
  function openMatterDetail(mid) {
    activeMatterId = mid;
    var isInbox = mid === 'INBOX';
    var m = !isInbox && state && (state.mainlines || []).filter(function (x) { return x.id === mid; })[0];
    byId('p05Title').textContent = isInbox ? '待归类碎片（INBOX）' : (m ? m.title : '事务脉络');
    byId('p05Meta').textContent = isInbox ? '可一键挂载至对应主线' : (m ? ('停手书签：' + (m.nextStep || m.stage || '待填写') + ' · 衰减 ' + Math.round(m.decayScore || 0)) : '');
    byId('p05Actions').style.display = isInbox ? 'none' : 'flex';

    var detail = {};
    try { detail = JSON.parse(bridge() ? bridge().getMatterDetailJson(mid) : '{}'); } catch (e) {}
    var bms = detail.bookmarks || [];
    byId('p05Bookmarks').innerHTML = bms.length
      ? bms.map(function (b) { return '<div class="ledger-item"><span style="flex:1;">' + esc(b.summary) + '</span></div>'; }).join('')
      : '暂无书签记录';

    var frags = detail.fragments || [];
    var tl = byId('p05Timeline');
    if (!frags.length) {
      tl.innerHTML = '<div class="meta" style="padding:10px 0;">暂无挂载碎片</div>';
    } else {
      var mls = (state && state.mainlines) || [];
      tl.innerHTML = frags.map(function (f) {
        var reassign = (isInbox && mls.length)
          ? '<div class="ai-actions">' + mls.map(function (ml) {
              return '<button class="btn-secondary" style="min-height:28px;padding:0 9px;font-size:11px;" data-ra="' + esc(f.id) + '" data-to="' + esc(ml.id) + '">挂到 ' + esc(ml.title.slice(0, 6)) + '</button>';
            }).join('') + '</div>'
          : '';
        var cls = (f.source === 'echo_flaw' || f.source === 'quiz_wrong') ? 'terra' : (f.source === 'slot_receipt' ? 'green' : '');
        return '<div class="tl-item ' + cls + '">' +
          '<div class="eyebrow" style="margin-bottom:3px;"><span>' + esc(f.source) + '</span>' +
          (f.isResolved ? '<span>已解决</span>' : '<span data-res="' + esc(f.id) + '" style="color:var(--ym-accent-blue);cursor:pointer;">标已解决</span>') +
          '</div><div class="body-text" style="font-size:13px;">' + esc(f.summary) + '</div>' + reassign + '</div>';
      }).join('');
      tl.querySelectorAll('[data-res]').forEach(function (el) {
        el.addEventListener('click', function () {
          if (bridge()) bridge().resolveFragment(el.getAttribute('data-res'));
          setTimeout(function () { openMatterDetail(mid); }, 120);
        });
      });
      tl.querySelectorAll('[data-ra]').forEach(function (el) {
        el.addEventListener('click', function () {
          if (bridge()) bridge().reassignFragment(el.getAttribute('data-ra'), el.getAttribute('data-to'));
          setTimeout(function () { openMatterDetail(mid); }, 120);
        });
      });
    }
    openSheet('sheetP05');
  }

  function renderChoreBatch() {
    var chores = (state && state.chores) || [];
    var total = chores.length;
    byId('choreProgressText').textContent = total ? ('剩 ' + total + ' 件') : '已清空';
    byId('choreProgressBar').style.width = total ? '35%' : '100%';
    byId('currentChoreTitle').textContent = total ? chores[0].title : '杂事池已全部清空';
    byId('btnCompleteChore').textContent = total ? '办完，下一件' : '完成收起';
  }

  // ── N01 Quiz Sprint ────────────────────────────────────────────────────────
  function openQuizSheet() {
    var list = [];
    try { list = JSON.parse(bridge() ? bridge().getQuizDeckJson() : '[]'); } catch (e) {}
    quizState = { items: list, idx: 0, solved: 0, wrong: 0, wrongStems: [], answered: false };
    renderQuizStep();
    openSheet('sheetQuiz');
  }

  function renderQuizStep() {
    var body = byId('quizBody');
    var items = quizState.items || [];
    if (!items.length) {
      body.innerHTML = '<div class="meta">题库为空，点击右上角「PC 真题」或「AI 出题」。</div>';
      return;
    }
    if (quizState.idx >= items.length) {
      body.innerHTML = '<div class="card card-compact"><div class="card-h3">正在结算本轮 6 题快通...</div></div>';
      if (bridge()) bridge().settleQuizSprint(quizState.solved, quizState.wrong, JSON.stringify(quizState.wrongStems), '6题快通');
      return;
    }
    var q = items[quizState.idx];
    var opts = (q.options || []).map(function (op, i) {
      return '<button class="quiz-opt" data-qopt="' + i + '">' + String.fromCharCode(65 + i) + '. ' + esc(op) + '</button>';
    }).join('');
    body.innerHTML = '<div class="eyebrow"><span>' + esc(q.track || '快通') + '</span><span>' + (quizState.idx + 1) + ' / ' + items.length + '</span></div>' +
      '<div class="card card-compact"><div class="body-text" style="color:var(--ym-ink-1);font-weight:600;">' + esc(q.stem) + '</div></div>' +
      opts + '<div class="meta" id="quizExp" style="display:none;margin:8px 2px;"></div>' +
      '<button class="btn-primary" id="btnQuizNext" style="display:none;margin-top:8px;">下一题</button>';
    body.querySelectorAll('[data-qopt]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        if (quizState.answered) return;
        quizState.answered = true;
        var chosen = Number(btn.getAttribute('data-qopt'));
        var ans = Number(q.answerIdx || 0);
        if (chosen === ans) { quizState.solved++; btn.classList.add('correct'); }
        else {
          quizState.wrong++;
          quizState.wrongStems.push(q.stem);
          btn.classList.add('wrong');
          var rightBtn = body.querySelector('[data-qopt="' + ans + '"]');
          if (rightBtn) rightBtn.classList.add('correct');
        }
        var exp = byId('quizExp');
        exp.textContent = q.explanation ? ('解析：' + q.explanation) : '';
        exp.style.display = q.explanation ? 'block' : 'none';
        byId('btnQuizNext').style.display = 'inline-flex';
      });
    });
    byId('btnQuizNext').addEventListener('click', function () {
      quizState.idx++;
      quizState.answered = false;
      renderQuizStep();
    });
  }

  // ── N05 FSRS Flashcards ────────────────────────────────────────────────────
  function openFsrsSheet() {
    var list = [];
    try { list = JSON.parse(bridge() ? bridge().getDueFsrsJson() : '[]'); } catch (e) {}
    fsrsState = { items: list, idx: 0, revealed: false };
    renderFsrsCard();
    openSheet('sheetFsrs');
  }

  function renderFsrsCard() {
    var body = byId('fsrsBody');
    var list = fsrsState.items || [];
    if (fsrsState.idx >= list.length) {
      body.innerHTML = '<div class="card card-compact" style="text-align:center;"><div class="card-h3">到期错因与口诀已清空</div><div class="meta" style="margin-top:6px;">下次到期日自动上浮</div></div>';
      return;
    }
    var f = list[fsrsState.idx];
    body.innerHTML = '<div class="eyebrow"><span>' + esc(f.source) + '</span><span>' + (fsrsState.idx + 1) + ' / ' + list.length + ' · 间隔 ' + (f.intervalDays || 1) + '天</span></div>' +
      '<div class="card" style="padding:22px 18px;"><div class="body-text" style="color:var(--ym-ink-1);font-weight:600;">' + esc(f.summary) + '</div>' +
      (fsrsState.revealed && f.rawContent ? ('<div class="meta" style="margin-top:12px;padding-top:10px;border-top:1px solid rgba(20,23,31,0.06);">' + esc(f.rawContent) + '</div>') : '') + '</div>' +
      (!fsrsState.revealed
        ? '<button class="btn-primary" id="btnRevealFsrs">展开提示 / 解析</button>'
        : '<div class="row-inline">' +
          '<button class="btn-secondary terra" style="flex:1;" data-rate="FORGOT">忘了</button>' +
          '<button class="btn-secondary" style="flex:1;" data-rate="HARD">困难</button>' +
          '<button class="btn-secondary blue" style="flex:1;" data-rate="GOOD">记得</button>' +
          '<button class="btn-secondary green" style="flex:1;" data-rate="EASY">简单</button></div>');
    var rev = byId('btnRevealFsrs');
    if (rev) rev.addEventListener('click', function () { fsrsState.revealed = true; renderFsrsCard(); });
    body.querySelectorAll('[data-rate]').forEach(function (b) {
      b.addEventListener('click', function () {
        if (bridge()) bridge().rateFsrsCard(f.id, b.getAttribute('data-rate'));
        fsrsState.idx++;
        fsrsState.revealed = false;
        renderFsrsCard();
      });
    });
  }

  // ── N07 Warmup & N06 Scout ─────────────────────────────────────────────────
  function openWarmupSheet(mid) {
    byId('warmupBody').innerHTML = '<div class="meta">正在生成 90s 因果破冰题...</div>';
    openSheet('sheetWarmup');
    if (bridge()) bridge().getWarmupCase(mid || '');
  }

  function runScoutOnTop() {
    var top = state && state.mainlines && state.mainlines[0];
    if (!top) { showToast('请先在「事务」建立 1 条主线'); return; }
    byId('scoutBody').innerHTML = '<div class="meta">正在拆解「' + esc(top.title) + '」...</div>';
    openSheet('sheetScout');
    if (bridge()) bridge().runMatterScout(top.id);
  }

  // ── App 3-Tier Drawer ──────────────────────────────────────────────────────
  function openAppsSheet() {
    try { appsCache = JSON.parse(bridge() ? bridge().listInstalledAppsJson() : '[]'); } catch (e) { appsCache = []; }
    byId('appSearchInput').value = '';
    renderAppsTierList('');
    openSheet('sheetApps');
  }

  function renderAppsTierList(query) {
    var q = (query || '').trim().toLowerCase();
    var filtered = appsCache.filter(function (a) {
      return !q || (a.label || '').toLowerCase().indexOf(q) >= 0 || (a.pkg || '').toLowerCase().indexOf(q) >= 0;
    });
    byId('appsTierList').innerHTML = filtered.map(function (a) {
      return '<div class="app-tier-row"><div style="flex:1;min-width:0;"><div style="font-size:13px;font-weight:600;color:var(--ym-ink-1);">' + esc(a.label) +
        '</div><div class="meta" style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">' + esc(a.pkg) + '</div></div>' +
        '<select class="select-field" style="width:98px;height:34px;font-size:12px;" data-apkg="' + esc(a.pkg) + '">' +
        '<option value="NONE"' + (a.tier === 'NONE' ? ' selected' : '') + '>默认</option>' +
        '<option value="STUDY"' + (a.tier === 'STUDY' ? ' selected' : '') + '>学习</option>' +
        '<option value="HYBRID"' + (a.tier === 'HYBRID' ? ' selected' : '') + '>混合</option>' +
        '<option value="BLACK"' + (a.tier === 'BLACK' ? ' selected' : '') + '>娱乐</option></select></div>';
    }).join('');
    byId('appsTierList').querySelectorAll('[data-apkg]').forEach(function (sel) {
      sel.addEventListener('change', function () {
        var pkg = sel.getAttribute('data-apkg');
        appsCache.forEach(function (it) { if (it.pkg === pkg) it.tier = sel.value; });
      });
    });
  }

  function openImportForm() {
    byId('formTitle').textContent = '导入外部计划';
    byId('newMatterFields').style.display = 'none';
    byId('importPlanFields').style.display = 'block';
    openSheet('sheetForm');
  }

  function bindEvents() {
    buildWheelDom();
    document.querySelectorAll('.dock-tab').forEach(function (b) {
      b.addEventListener('click', function () { switchTab(b.getAttribute('data-tab')); });
    });
    document.querySelectorAll('[data-close]').forEach(function (b) {
      b.addEventListener('click', function () { closeSheet(b.getAttribute('data-close')); });
    });

    // Tap-to-hide micro-hints
    document.querySelectorAll('.hint-line[data-hint]').forEach(function (el) {
      el.addEventListener('click', function (ev) {
        ev.stopPropagation();
        var map = loadHiddenHints();
        map[el.getAttribute('data-hint')] = true;
        saveHiddenHints(map);
        applyHintsVisibility();
        showToast('已隐藏该提示');
      });
    });
    byId('btnRestoreHints').addEventListener('click', function () {
      saveHiddenHints({});
      applyHintsVisibility();
      showToast('已恢复全部单条提示');
    });

    // Wheel controls
    byId('btnOpenWheel').addEventListener('click', function () { openSheet('sheetWheel'); });
    byId('btnCloseWheel').addEventListener('click', function () { closeSheet('sheetWheel'); });
    byId('btnToggleWheelView').addEventListener('click', function () {
      wheelIsStack = !wheelIsStack;
      byId('wheelRing').classList.toggle('hidden', wheelIsStack);
      byId('wheelStack').classList.toggle('open', wheelIsStack);
      byId('btnToggleWheelView').textContent = wheelIsStack ? '切换轮盘视图' : '切换堆叠列表';
    });

    // Topbar P01 actions
    byId('btnOpenChat').addEventListener('click', function () { openSheet('sheetChat'); });
    byId('btnLiveTop').addEventListener('click', function () { openSheet('sheetLiveModes'); });
    byId('btnFocusLivePill').addEventListener('click', function () { openSheet('sheetLiveModes'); });
    document.querySelectorAll('[data-livemode]').forEach(function (row) {
      row.addEventListener('click', function () {
        closeSheet('sheetLiveModes');
        if (bridge()) bridge().launchLiveWithModality(row.getAttribute('data-livemode'));
      });
    });

    // P01 duration & posture & start
    document.querySelectorAll('#durPills .dur-pill').forEach(function (b) {
      b.addEventListener('click', function () {
        selectedDur = Number(b.getAttribute('data-dur') || 15);
        renderNow(state || {});
      });
    });
    document.querySelectorAll('#postureGrid .posture-card').forEach(function (b) {
      b.addEventListener('click', function () {
        selectedPosture = b.getAttribute('data-posture') || 'LIVE_DESK';
        renderNow(state || {});
      });
    });
    byId('btnStartFocus').addEventListener('click', function () {
      var slot = (state && state.activeSlot) || {};
      if (slot.status === 'RUNNING' && slot.endsMs > Date.now()) { switchTab('p04'); return; }
      var rec = (state && state.recommendation) || {};
      if (rec.kind === 'REST_SILENT') { showToast('纯娱乐时段已解冻'); return; }
      if (rec.kind === 'CHORE_BATCH') { switchTab('p02'); renderChoreBatch(); openSheet('sheetP06'); return; }
      var tier = selectedDur >= 10 ? 'FULL_10M' : 'MICRO_3M';
      if (bridge()) bridge().startSliceWithPosture(rec.matterId || '', rec.title || '专注切片', selectedDur, selectedPosture, tier, rec.boundPkg || '');
      switchTab('p04');
    });
    byId('btnStartFromHook').addEventListener('click', function () {
      var bm = (state && state.outdoorBookmark) || '接上户外书签开干';
      if (bridge()) bridge().startSliceWithPosture('', bm.slice(0, 24), 10, 'LIVE_DESK', 'FULL_10M', '');
      switchTab('p04');
    });
    byId('btnStartWarmup').addEventListener('click', function () {
      var rec = (state && state.recommendation) || {};
      openWarmupSheet(rec.matterId || '');
    });

    // P04 Focus running controls
    byId('btnExitFocus').addEventListener('click', function () { switchTab('p01'); });
    byId('btnOpenBoundApp').addEventListener('click', function () {
      if (bridge()) bridge().openBoundApp('');
    });
    byId('btnToggleMicroBox').addEventListener('click', function () {
      var box = byId('microSaveBox');
      box.style.display = box.style.display === 'none' ? 'block' : 'none';
    });
    byId('btnConfirmMicroSave').addEventListener('click', function () {
      var bm = byId('microBookmarkInput').value.trim();
      var slot = (state && state.activeSlot) || {};
      if (slot.postureMode === 'OUTDOOR_VOICE') {
        if (bridge()) bridge().finishOutdoorWithBookmark(bm);
        byId('microSaveBox').style.display = 'none';
        switchTab('p01');
      } else {
        if (bridge()) bridge().saveMicro3mBookmark(bm);
        byId('microBookmarkInput').value = '';
        byId('microSaveBox').style.display = 'none';
      }
    });
    byId('btnFinishSlice').addEventListener('click', function () { openSheet('sheetP07'); });
    byId('btnToggleAbortBox').addEventListener('click', function () {
      var box = byId('abortReasonBox');
      box.style.display = box.style.display === 'none' ? 'block' : 'none';
    });
    document.querySelectorAll('[data-abort]').forEach(function (b) {
      b.addEventListener('click', function () {
        if (bridge()) bridge().abortSlice(b.getAttribute('data-abort'));
        byId('abortReasonBox').style.display = 'none';
        switchTab('p01');
      });
    });

    // Partitioned Chat Drawer
    byId('btnNewBlankChat').addEventListener('click', function () {
      chatMatterFilter = '';
      if (bridge()) bridge().createChatSession('', '空白对话');
    });
    byId('btnToggleOldChats').addEventListener('click', function () {
      var p = byId('oldChatsPanel');
      p.style.display = p.style.display === 'none' ? 'block' : 'none';
    });
    byId('btnSendChat').addEventListener('click', function () {
      var el = byId('chatInput');
      var txt = el.value.trim();
      if (!txt || !bridge()) return;
      el.value = '';
      var sid = (state && state.activeSessionId) || 'default';
      bridge().sendPartitionedChat(sid, chatMatterFilter, txt);
    });

    // P02 Matters & Usage
    byId('btnNewMainline').addEventListener('click', function () {
      byId('formTitle').textContent = '新增主线事务';
      byId('newMatterFields').style.display = 'block';
      byId('importPlanFields').style.display = 'none';
      openSheet('sheetForm');
    });
    byId('btnSaveMatter').addEventListener('click', function () {
      var payload = {
        lane: 'MAINLINE',
        title: byId('fmTitle').value,
        stage: byId('fmStage').value,
        nextStep: byId('fmNext').value,
        category: byId('fmCat').value,
        weeklyQuotaPct: Number(byId('fmQuota').value || 0),
        dueInHours: byId('fmDueH').value ? Number(byId('fmDueH').value) : 0
      };
      if (bridge()) {
        var res = JSON.parse(bridge().saveMatter(JSON.stringify(payload)));
        if (!res.ok) showToast(res.message || '保存失败');
        else { closeSheet('sheetForm'); byId('fmTitle').value = ''; }
      }
    });
    byId('btnDoImport').addEventListener('click', function () {
      if (bridge()) bridge().importPlanJson(byId('importJsonArea').value);
      closeSheet('sheetForm');
    });
    byId('inboxCard').addEventListener('click', function () { openMatterDetail('INBOX'); });
    byId('choreToggle').addEventListener('click', function () { byId('choreList').classList.toggle('open'); });
    byId('btnChoreAction').addEventListener('click', function () {
      var el = byId('choreInput');
      if (!el.value.trim() || !bridge()) return;
      bridge().quickAddChore(el.value.trim());
      el.value = '';
    });
    byId('btnOpenChoreBatch').addEventListener('click', function () { renderChoreBatch(); openSheet('sheetP06'); });
    byId('btnCompleteChore').addEventListener('click', function () {
      var chores = (state && state.chores) || [];
      if (!chores.length) { closeSheet('sheetP06'); return; }
      if (bridge()) bridge().completeMatter(chores[0].id);
      setTimeout(renderChoreBatch, 180);
    });
    byId('btnToggleTopApps').addEventListener('click', function () {
      var box = byId('topAppsList');
      var open = box.style.display === 'none';
      box.style.display = open ? 'block' : 'none';
      byId('btnToggleTopApps').textContent = open ? '收起 Top 8 明细' : '展开 Top 8 App 分钟数明细';
    });

    // P05 Detail actions
    byId('btnP05StartSlice').addEventListener('click', function () {
      var m = state && (state.mainlines || []).filter(function (x) { return x.id === activeMatterId; })[0];
      if (!m) return;
      closeSheet('sheetP05');
      if (bridge()) bridge().startSliceWithPosture(m.id, m.title, selectedDur, selectedPosture, selectedDur >= 10 ? 'FULL_10M' : 'MICRO_3M', m.boundPkg || '');
      switchTab('p04');
    });
    byId('btnP05Chat').addEventListener('click', function () {
      closeSheet('sheetP05');
      openChatForMatter(activeMatterId);
    });
    byId('btnP05Scout').addEventListener('click', function () {
      if (!activeMatterId || activeMatterId === 'INBOX') return;
      closeSheet('sheetP05');
      byId('scoutBody').innerHTML = '<div class="meta">正在生成 3 问侦察...</div>';
      openSheet('sheetScout');
      if (bridge()) bridge().runMatterScout(activeMatterId);
    });
    byId('btnP05Done').addEventListener('click', function () {
      if (activeMatterId && bridge()) bridge().completeMatter(activeMatterId);
      closeSheet('sheetP05');
    });
    byId('btnAddFrag').addEventListener('click', function () {
      var el = byId('fragInput');
      if (!el.value.trim() || !activeMatterId || !bridge()) return;
      bridge().addFragmentNote(activeMatterId, el.value.trim());
      el.value = '';
      setTimeout(function () { openMatterDetail(activeMatterId); }, 150);
    });

    // P07 Verify
    byId('btnPickShot').addEventListener('click', function () { if (bridge()) bridge().pickScreenshot(); });
    byId('btnGrabLiveReply').addEventListener('click', function () {
      if (!bridge()) return;
      var txt = bridge().harvestGeminiReply();
      if (txt) { byId('verdictInput').value = txt; showToast('已抓回 Live 对话原文'); }
      else showToast('未抓到全文，请长按复制 Gemini 最后回复粘贴');
    });
    byId('btnCaptureScreen').addEventListener('click', function () {
      if (!bridge()) return;
      var txt = bridge().captureScreenText();
      if (txt) { byId('verdictInput').value = txt.slice(0, 600); showToast('已读取当前屏文本'); }
      else showToast('当前屏无可读取文本');
    });
    byId('btnSubmitVerdict').addEventListener('click', function () {
      if (!bridge()) return;
      bridge().submitFullVerdict(byId('verdictInput').value, byId('verdictBookmark').value);
    });

    // Quiz actions
    byId('btnSyncPcQuiz').addEventListener('click', function () { showToast('正在同步 PC 真题...'); if (bridge()) bridge().syncPcQuizBank(); });
    byId('btnGenAiQuiz').addEventListener('click', function () { showToast('正在用 Agent2API 生成 6 题...'); if (bridge()) bridge().generateAiQuiz('公考与软工'); });

    // P03 Guard
    document.querySelectorAll('#modeSeg .seg-btn').forEach(function (btn) {
      btn.addEventListener('click', function () { if (bridge()) bridge().setTimeModality(btn.getAttribute('data-mode')); });
    });
    byId('rowToggleFreeze').addEventListener('click', function () {
      var next = !(state && state.guard && state.guard.shizukuFreezeEnabled);
      if (bridge()) bridge().toggleFreeze(next);
    });
    byId('rowOpenApps').addEventListener('click', openAppsSheet);
    byId('appSearchInput').addEventListener('input', function () { renderAppsTierList(this.value); });
    byId('btnSaveAppTiers').addEventListener('click', function () {
      var blk = [], hyb = [], stu = [];
      appsCache.forEach(function (a) {
        if (a.tier === 'BLACK') blk.push(a.pkg);
        else if (a.tier === 'HYBRID') hyb.push(a.pkg);
        else if (a.tier === 'STUDY') stu.push(a.pkg);
      });
      if (bridge()) bridge().saveAppTiers(JSON.stringify(blk), JSON.stringify(hyb), JSON.stringify(stu));
      closeSheet('sheetApps');
    });
    byId('rowRedeemHybrid').addEventListener('click', function () { if (bridge()) bridge().redeemHybridPass(5); });
    byId('rowToggleChoreSlot').addEventListener('click', function () { byId('choreSlotDrawer').classList.toggle('open'); });
    byId('btnSaveChoreTime').addEventListener('click', function () { if (bridge()) bridge().saveChoreSlotTime(byId('choreTimeInput').value.trim()); });
    byId('rowToggleA2').addEventListener('click', function () { byId('a2Drawer').classList.toggle('open'); });
    byId('rowToggleObsidian').addEventListener('click', function () { byId('obsDrawer').classList.toggle('open'); });
    byId('rowToggleWifi').addEventListener('click', function () { byId('wifiDrawer').classList.toggle('open'); });
    byId('rowTogglePolicy').addEventListener('click', function () { byId('policyDrawer').classList.toggle('open'); });

    ['a2BaseUrl', 'a2ApiKey', 'a2ActiveModel', 'a2ModelsChain', 'bkBaseUrl', 'bkApiKey', 'bkModel', 'pcHubBaseUrl', 'deepTutorUrl', 'homeWifiInput'].forEach(function (id) {
      byId(id).addEventListener('input', function () { this.dataset.dirty = '1'; });
    });

    byId('btnSaveA2').addEventListener('click', function () {
      var payload = {
        baseUrl: byId('a2BaseUrl').value.trim(),
        apiKey: byId('a2ApiKey').value.trim(),
        activeModel: byId('a2ActiveModel').value.trim(),
        modelsChainCsv: byId('a2ModelsChain').value.trim(),
        backupEnabled: byId('bkEnabled').checked,
        backupBaseUrl: byId('bkBaseUrl').value.trim(),
        backupApiKey: byId('bkApiKey').value.trim(),
        backupModel: byId('bkModel').value.trim(),
        pcHubBaseUrl: byId('pcHubBaseUrl').value.trim(),
        pcHubToken: byId('pcHubToken').value.trim(),
        deepTutorUrl: byId('deepTutorUrl').value.trim(),
        pcVaultBriefEnabled: byId('pcBriefEnabled').checked,
        pcSyncEnabled: byId('pcSyncEnabled').checked
      };
      byId('a2BaseUrl').dataset.dirty = '';
      if (bridge()) bridge().saveAgent2ApiConfig(JSON.stringify(payload));
    });
    byId('btnTestA2').addEventListener('click', function () {
      byId('a2ModelsOut').textContent = '测通拉取中...';
      if (bridge()) bridge().testAgent2ApiModels(byId('a2BaseUrl').value.trim(), byId('a2ApiKey').value.trim());
    });
    byId('btnSyncPcWallet').addEventListener('click', function () { if (bridge()) bridge().syncPcWalletNow(); });
    byId('btnOpenDTInGuard').addEventListener('click', function () { if (bridge()) bridge().openDeepTutor5g(); });

    byId('btnPickObs').addEventListener('click', function () { if (bridge()) bridge().pickObsidianFolder(); });
    byId('btnReindexObs').addEventListener('click', function () { if (bridge()) bridge().reindexObsidian(); });
    byId('btnExportObsReport').addEventListener('click', function () { if (bridge()) bridge().exportTodayReportToObsidian(); });

    byId('rowToggleLiveDrop').addEventListener('click', function () {
      var g = (state && state.guard) || {};
      var next = (g.liveDropThresholdSec || 15) === 15 ? 30 : 15;
      if (bridge()) bridge().saveGuardOptions(next, g.homeWifiSsid || '', g.nightCurfewEnabled !== false);
    });
    byId('rowToggleCurfew').addEventListener('click', function () {
      var g = (state && state.guard) || {};
      if (bridge()) bridge().saveGuardOptions(g.liveDropThresholdSec || 15, g.homeWifiSsid || '', !g.nightCurfewEnabled);
    });
    byId('btnSaveWifi').addEventListener('click', function () {
      var g = (state && state.guard) || {};
      byId('homeWifiInput').dataset.dirty = '';
      if (bridge()) bridge().saveGuardOptions(g.liveDropThresholdSec || 15, byId('homeWifiInput').value.trim(), g.nightCurfewEnabled !== false);
    });
    byId('rowToggleUltraClean').addEventListener('click', function () {
      var next = !(state && state.ultraCleanHints);
      if (bridge()) bridge().setUltraCleanHints(next);
    });
    byId('btnRollbackPolicy').addEventListener('click', function () {
      var ver = Number(byId('policySelect').value || 1);
      if (bridge()) bridge().rollbackPolicyVersion(ver);
    });

    byId('btnCopyCrash').addEventListener('click', function () { if (bridge()) bridge().copyLastCrash(); });
    byId('btnClearCrash').addEventListener('click', function () { if (bridge()) bridge().clearLastCrash(); });
  }

  // ── Async Bridge Handler ───────────────────────────────────────────────────
  window.__onNextAsync = function (event, payload) {
    if (event === 'refresh') renderAll(payload);
    else if (event === 'toast') showToast(payload && payload.message);
    else if (event === 'navigate' && payload && payload.tab) {
      if (payload.tab === 'p06') { switchTab('p02'); renderChoreBatch(); openSheet('sheetP06'); }
      else switchTab(payload.tab);
    } else if (event === 'screenshot') {
      byId('shotStatusText').textContent = payload.ok ? ('已附：' + payload.name) : (payload.reason || '未通过');
      showToast(payload.reason || (payload.ok ? '截图通过新鲜度检查' : '截图未通过'));
    } else if (event === 'chatSwitched') {
      openSheet('sheetChat');
    } else if (event === 'a2ModelsResult') {
      byId('a2ModelsOut').textContent = payload.message || '';
      var chips = byId('a2ModelsChips');
      var list = payload.models || [];
      chips.innerHTML = list.slice(0, 12).map(function (m) {
        return '<button class="chip" data-pickm="' + esc(m) + '">' + esc(m) + '</button>';
      }).join('');
      chips.querySelectorAll('[data-pickm]').forEach(function (b) {
        b.addEventListener('click', function () {
          var m = b.getAttribute('data-pickm');
          byId('a2ActiveModel').value = m;
          byId('a2ActiveModel').dataset.dirty = '1';
          var cur = byId('a2ModelsChain').value.split(',').map(function (s) { return s.trim(); }).filter(Boolean);
          if (cur.indexOf(m) < 0) cur.unshift(m);
          byId('a2ModelsChain').value = cur.slice(0, 8).join(',');
          showToast('已选为主模型：' + m);
        });
      });
    } else if (event === 'quizDeck') {
      quizState = { items: payload || [], idx: 0, solved: 0, wrong: 0, wrongStems: [], answered: false };
      renderQuizStep();
    } else if (event === 'quizResult') {
      byId('quizBody').innerHTML =
        '<div class="verdict-box open ' + (payload.passed ? 'verdict-pass' : 'verdict-retry') + '">' +
        '<div style="font-size:15px;font-weight:700;">' + (payload.passed ? '快通达标' : '未达标') + ' · ' + (payload.accuracyPct || 0) + '%</div>' +
        '<div style="font-size:12px;margin-top:4px;">' + esc(payload.summary || '') + '</div></div>' +
        '<button class="btn-primary" style="margin-top:12px;" id="btnQuizRestart">再来一轮</button>';
      byId('btnQuizRestart').addEventListener('click', openQuizSheet);
    } else if (event === 'scoutResult') {
      var qs = (payload && payload.questions) || [];
      byId('scoutBody').innerHTML = qs.map(function (q, i) {
        return '<div class="card card-compact"><div class="eyebrow"><span>问题 ' + (i + 1) + '</span><span class="badge badge-blue">已入碎片</span></div>' +
          '<div class="body-text" style="color:var(--ym-ink-1);">' + esc(q) + '</div></div>';
      }).join('');
    } else if (event === 'warmupCase') {
      var w = payload || {};
      byId('warmupBody').innerHTML =
        '<div class="card card-compact"><div class="body-text" style="color:var(--ym-ink-1);font-weight:600;">' + esc(w.prompt || '') + '</div></div>' +
        '<button class="quiz-opt" data-wopt="A">A. ' + esc(w.optionA || '') + '</button>' +
        '<button class="quiz-opt" data-wopt="B">B. ' + esc(w.optionB || '') + '</button>' +
        '<div class="meta" id="warmupNudge" style="display:none;margin:8px 2px;"></div>' +
        '<button class="btn-primary" id="btnWarmupGo" style="display:none;margin-top:8px;">就做这 2 分钟破冰</button>';
      byId('warmupBody').querySelectorAll('[data-wopt]').forEach(function (btn) {
        btn.addEventListener('click', function () {
          var ok = btn.getAttribute('data-wopt') === (w.answer || 'A');
          btn.classList.add(ok ? 'correct' : 'wrong');
          var nd = byId('warmupNudge');
          nd.textContent = w.nudge || '';
          nd.style.display = 'block';
          byId('btnWarmupGo').style.display = 'inline-flex';
        });
      });
      byId('btnWarmupGo').addEventListener('click', function () {
        closeSheet('sheetWarmup');
        var rec = (state && state.recommendation) || {};
        if (bridge()) bridge().startSliceWithPosture(rec.matterId || '', '2m 破冰启动', 2, selectedPosture, 'MICRO_3M', rec.boundPkg || '');
        switchTab('p04');
      });
    } else if (event === 'verdictResult') {
      var box = byId('verdictBox');
      var t = byId('verdictTitle');
      var d = byId('verdictDesc');
      box.className = 'verdict-box open';
      if (payload.tier === 'PASS') {
        box.classList.add('verdict-pass');
        t.textContent = 'PASS · 记 1 组并入账 +' + (payload.bankDeltaMin || 0) + 'm';
        d.textContent = '口诀：' + (payload.rule || '') + (payload.nextStep ? (' ｜ 下一步：' + payload.nextStep) : '');
      } else if (payload.tier === 'CONVERGE') {
        box.classList.add('verdict-converge');
        t.textContent = 'CONVERGE · 5m 单点修补 (0m 银行)';
        d.textContent = (payload.autoEscalatedFromRetry ? '连续第 2 次自动降档防死循环：' : '盲区：') + (payload.gap || '') + ' ｜ 修补：' + (payload.fix5m || '');
      } else if (payload.tier === 'CHAT_ONLY') {
        box.classList.add('verdict-converge');
        t.textContent = 'CHAT_ONLY · 仅讨论未实操 (0m 银行)';
        d.textContent = (payload.tip || '') + ' ｜ 立刻做：' + (payload.nextStep || '');
      } else {
        box.classList.add('verdict-retry');
        t.textContent = 'RETRY (1/1) · 温和补交';
        d.textContent = payload.tip || '请补充具体推进痕迹与下一棒书签；再卡住自动转 5m 修补。';
      }
    }
  };

  bindEvents();
  if (bridge()) {
    try { renderAll(JSON.parse(bridge().getStateJson())); } catch (e) {}
  }
})();
