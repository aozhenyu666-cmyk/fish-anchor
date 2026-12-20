(function () {
  var state = null;
  var activeTab = 'p01';
  var activeMatterId = null;
  var toastTimer = null;
  var ringTimer = null;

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

  function switchTab(id) {
    activeTab = id;
    document.querySelectorAll('.screen').forEach(function (s) {
      s.classList.toggle('active', s.id === id);
    });
    var isFocus = id === 'p04';
    document.getElementById('dock').classList.toggle('hidden', isFocus);
    document.getElementById('floatingInput').classList.toggle('hidden', id !== 'p01');
    document.querySelectorAll('.dock-tab').forEach(function (t) {
      t.classList.toggle('active', t.getAttribute('data-tab') === id);
    });
  }

  function openSheet(id) { document.getElementById(id).classList.add('open'); }
  function closeSheet(id) { document.getElementById(id).classList.remove('open'); }

  function renderAll(s) {
    if (!s) return;
    state = s;
    renderNow(s);
    renderMatters(s);
    renderGuard(s);
    renderFocus(s);
  }

  function renderNow(s) {
    document.getElementById('nowModeLabel').textContent = s.timeModalityLabel || '工作模态';
    document.getElementById('bankBadge').textContent = '银行 ' + (s.breakBankMin || 0) + 'm';
    var liveDot = document.getElementById('liveDot');
    liveDot.className = 'dot ' + (s.liveOnline ? 'dot-green' : 'dot-muted');
    document.getElementById('livePillText').textContent = s.liveOnline ? 'Live 在线' : '唤起 Live';

    var rec = s.recommendation || {};
    var dotCls = rec.decayScore >= 50 ? 'dot-terra' : (rec.decayScore >= 25 ? 'dot-blue' : 'dot-green');
    document.getElementById('recDot').className = 'dot ' + dotCls;
    document.getElementById('recEyebrow').textContent =
      rec.kind === 'REST_SILENT' ? '纯娱乐放风' :
      rec.kind === 'CHORE_BATCH' ? '固定清淤槽' :
      rec.kind === 'ECHO_FLAW' ? '碎片复测' :
      rec.decayScore ? ('主线浮顶 · 衰减 ' + rec.decayScore) : '准备推进';
    document.getElementById('recDur').textContent = (rec.durationMin || 0) > 0 ? (rec.durationMin + ' min') : '自由';
    document.getElementById('recTitle').textContent = rec.title || '先建立 1 条主线事务';
    document.getElementById('recSub').textContent = rec.subtitle || '';
    var btnTxt = rec.kind === 'REST_SILENT' ? '已彻底解冻' :
      rec.kind === 'CHORE_BATCH' ? '开启 15m 杂事清淤' :
      ('开始 ' + (rec.durationMin || 15) + 'm 专注切片');
    document.getElementById('btnStartFocusText').textContent = btnTxt;

    var slot = s.activeSlot || {};
    if (slot.status === 'RUNNING' && slot.endsMs > Date.now() && activeTab === 'p01') {
      document.getElementById('btnStartFocusText').textContent = '回到进行中切片';
    }

    var feed = document.getElementById('pingpongFeed');
    var list = s.pingpong || [];
    if (!list.length) {
      feed.innerHTML = '<div class="ai-bubble"><div class="body-text">发一句话同步进展，或点上方直接切入当前浮顶主线。</div></div>';
    } else {
      feed.innerHTML = list.map(function (row) {
        if (row.role === 'user') {
          return '<div class="user-bubble">' + esc(row.content) + '</div>';
        }
        var cards = [];
        try { cards = JSON.parse(row.actionCardsJson || '[]'); } catch (e) { cards = []; }
        var actionsHtml = cards.map(function (c, i) {
          var cls = i === 0 ? 'btn-secondary blue' : 'btn-secondary';
          return '<button class="' + cls + '" data-ac=\'' + esc(JSON.stringify(c)) + '\'>' + esc(c.label || c.slot) + '</button>';
        }).join('');
        return '<div class="ai-bubble"><div class="body-text">' + esc(row.content) + '</div>' +
          (actionsHtml ? '<div class="ai-actions">' + actionsHtml + '</div>' : '') + '</div>';
      }).join('');
      feed.querySelectorAll('[data-ac]').forEach(function (btn) {
        btn.addEventListener('click', function () {
          try { handleActionCard(JSON.parse(btn.getAttribute('data-ac'))); } catch (e) {}
        });
      });
    }
  }

  function handleActionCard(c) {
    if (!c) return;
    if (c.action === 'START_SLICE') {
      var b = bridge();
      if (b) b.startSlice(c.matter_id || '', c.label || '专注切片', c.duration_min || 10, 'MAINLINE_SLICE', c.bound_pkg || '', c.verify_hint || '');
      switchTab('p04');
    } else if (c.action === 'OPEN_LIVE') {
      if (bridge()) bridge().launchLive();
    } else if (c.action === 'OPEN_CHORE_BATCH') {
      switchTab('p02');
      renderChoreBatch();
      openSheet('sheetP06');
    } else if (c.action === 'IMPORT_PLAN') {
      openImportForm();
    }
  }

  function renderMatters(s) {
    var mls = s.mainlines || [];
    document.getElementById('mainlineLabel').textContent = '主线并行 · ' + mls.length + ' / 3';
    var syncTxt = (s.guard && s.guard.externalIngest && s.guard.externalIngest.lastSyncStatus) || '同步';
    document.getElementById('syncPillText').textContent = syncTxt.indexOf('HTTP') === 0 ? '同步 · ' + syncTxt.split('·')[0].trim() : '同步';

    var mlEl = document.getElementById('mainlineList');
    if (!mls.length) {
      mlEl.innerHTML = '<div class="card card-compact"><div class="meta">暂无主线事务。点击右上角「新增主线」建立第 1 条核心大事件。</div></div>';
    } else {
      mlEl.innerHTML = mls.map(function (m) {
        var tone = m.decayTone || 'green';
        var dotCls = tone === 'terra' ? 'dot-terra' : (tone === 'blue' ? 'dot-blue' : 'dot-green');
        var barColor = tone === 'terra' ? 'var(--ym-accent-terra)' : (tone === 'blue' ? 'var(--ym-accent-blue)' : 'var(--ym-accent-green)');
        var pct = Math.min(100, Math.max(8, (m.progressSlots || 0) * 20));
        var frag = m.latestFragment;
        var fragHtml = frag
          ? '<div class="frag-pill"><span class="frag-tag ' + (frag.source === 'echo_flaw' ? 'terra' : '') + '">' +
            (frag.source === 'agent_r_api' ? '情报' : frag.source === 'echo_flaw' ? '盲区' : frag.source === 'notif' ? '通知' : '线索') +
            '</span><span class="frag-text">' + esc(frag.summary) + '</span></div>'
          : '';
        var subMeta = (m.stage ? esc(m.stage) + ' · ' : '') +
          (m.category === 'TOOL_MOD' ? ('工具配额 ' + (s.toolModSharePct || 0) + '%/15% · ') : '') +
          '衰减 ' + m.decayScore;
        return '<div class="card card-compact" data-mid="' + esc(m.id) + '">' +
          '<div class="eyebrow" style="margin-bottom:4px;">' +
          '<span style="display:inline-flex;align-items:center;gap:6px;color:var(--ym-ink-1);font-size:15px;font-weight:700;">' +
          '<span class="dot ' + dotCls + '"></span>' + esc(m.title) + '</span>' +
          '<span>' + (m.idleDays || 0) + '天前</span></div>' +
          '<div class="meta">' + subMeta + '</div>' +
          '<div class="progress-track"><div class="progress-fill" style="width:' + pct + '%;background:' + barColor + ';"></div></div>' +
          fragHtml + '</div>';
      }).join('');
      mlEl.querySelectorAll('[data-mid]').forEach(function (el) {
        el.addEventListener('click', function () { openMatterDetail(el.getAttribute('data-mid')); });
      });
    }

    var inboxCard = document.getElementById('inboxCard');
    inboxCard.style.display = (s.inboxCount || 0) > 0 ? 'block' : 'none';
    document.getElementById('inboxCountText').textContent = (s.inboxCount || 0) + ' 条';

    var chores = s.chores || [];
    document.getElementById('choreCountLabel').textContent = chores.length + ' 件待清淤 · 工作时段静默隔离';
    document.getElementById('choreList').innerHTML = chores.map(function (c) {
      return '<div class="chore-item"><span>' + esc(c.title) + '</span>' +
        '<button class="btn-secondary" style="min-height:32px;padding:0 10px;font-size:12px;" data-cdone="' + esc(c.id) + '">完成</button></div>';
    }).join('');
    document.getElementById('choreList').querySelectorAll('[data-cdone]').forEach(function (btn) {
      btn.addEventListener('click', function () { if (bridge()) bridge().completeMatter(btn.getAttribute('data-cdone')); });
    });

    var u = s.usage || {};
    var tot = Math.max(0, u.totalMin || 0);
    document.getElementById('usageTotalLabel').textContent = tot + ' min';
    var bar = document.getElementById('usageBar');
    if (tot <= 0) {
      bar.innerHTML = '';
    } else {
      bar.innerHTML =
        '<div class="usage-seg" style="width:' + ((u.studyMin || 0) / tot * 100) + '%;background:var(--ym-accent-green);"></div>' +
        '<div class="usage-seg" style="width:' + ((u.commMin || 0) / tot * 100) + '%;background:var(--ym-accent-blue);"></div>' +
        '<div class="usage-seg" style="width:' + ((u.hybridMin || 0) / tot * 100) + '%;background:var(--ym-accent-terra);"></div>' +
        '<div class="usage-seg" style="width:' + ((u.entMin || 0) / tot * 100) + '%;background:#64748B;"></div>';
    }
    document.getElementById('usageLegend').innerHTML =
      '<div class="legend-item"><span class="dot dot-green"></span>学习 ' + (u.studyMin || 0) + 'm</div>' +
      '<div class="legend-item"><span class="dot dot-blue"></span>通讯 ' + (u.commMin || 0) + 'm</div>' +
      '<div class="legend-item"><span class="dot dot-terra"></span>混合 ' + (u.hybridMin || 0) + 'm</div>' +
      '<div class="legend-item"><span class="dot dot-muted"></span>娱乐 ' + (u.entMin || 0) + 'm</div>';
  }

  function renderGuard(s) {
    document.getElementById('dayModeText').textContent = s.dayModeLabel || '工作日模式';
    document.querySelectorAll('#modeSeg .seg-btn').forEach(function (btn) {
      btn.classList.toggle('active', btn.getAttribute('data-mode') === s.timeModality);
    });
    var g = s.guard || {};
    document.getElementById('freezeSubText').textContent = g.freezeStatus || ('保护 ' + (g.freezeTargetCount || 0) + ' 个纯娱乐');
    var fv = document.getElementById('freezeValText');
    fv.textContent = g.shizukuFreezeEnabled ? '已开启' : '伴侣态';
    fv.className = 'row-val' + (g.shizukuFreezeEnabled ? ' on' : '');

    document.getElementById('hybridValText').textContent = '剩 ' + Math.max(0, (g.bufferCap || 4) - (g.bufferUsed || 0)) + '/' + (g.bufferCap || 4);
    document.getElementById('guardBankText').textContent = (s.breakBankMin || 0) + ' min';
    document.getElementById('choreSlotText').textContent = g.choreSlotTime || '17:30';
    document.getElementById('choreTimeInput').value = g.choreSlotTime || '17:30';

    var ing = g.externalIngest || {};
    document.getElementById('agentRSubText').textContent = ing.lastSyncStatus || '未同步';
    var arState = document.getElementById('agentRStateText');
    arState.textContent = ing.enabled ? '已启用' : '手动/配置';
    arState.className = 'row-val' + (ing.enabled ? ' on' : '');
    if (!document.getElementById('arBaseUrl').dataset.dirty) {
      document.getElementById('arBaseUrl').value = ing.baseUrl || '';
      document.getElementById('arEndpoint').value = ing.syncEndpoint || '/api/v1/fragments';
      document.getElementById('arMethod').value = ing.httpMethod || 'GET';
      document.getElementById('arAuthType').value = ing.authType || 'BEARER';
      document.getElementById('arHeaders').value = ing.customHeadersJson || '{}';
      document.getElementById('arPoll').value = ing.pollIntervalMin != null ? ing.pollIntervalMin : 30;
      document.getElementById('arRate').value = ing.rateLimitPerHour != null ? ing.rateLimitPerHour : 30;
      document.getElementById('arEnabled').checked = !!ing.enabled;
      if (g.hasAgentRKey) document.getElementById('arApiKey').value = '***KEEP***';
    }

    var gm = document.getElementById('gmailValText');
    gm.textContent = g.gmailForwardingEnabled ? '已开启' : '已关闭';
    gm.className = 'row-val' + (g.gmailForwardingEnabled ? ' on' : '');

    document.getElementById('dsSubText').textContent = g.deepSeekModel || 'deepseek-chat';
    var dsState = document.getElementById('dsStateText');
    dsState.textContent = g.hasDeepSeekKey ? '已配置' : '未填 Key';
    dsState.className = 'row-val' + (g.hasDeepSeekKey ? ' on' : '');
    if (!document.getElementById('dsBaseUrl').dataset.dirty) {
      document.getElementById('dsBaseUrl').value = g.deepSeekBaseUrl || 'https://api.deepseek.com/v1';
      document.getElementById('dsModel').value = g.deepSeekModel || 'deepseek-chat';
      if (g.hasDeepSeekKey) document.getElementById('dsApiKey').value = '***KEEP***';
    }

    var h = s.health || {};
    var items = [
      ['a11y', '无障碍服务', h.a11y],
      ['notif', '通知监听', h.notif],
      ['usage', '使用统计', h.usage],
      ['overlay', '悬浮提醒', h.overlay],
      ['shizuku', 'Shizuku ' + (h.shizuku ? '在线' : '伴侣态'), h.shizuku]
    ];
    var hg = document.getElementById('healthGrid');
    hg.innerHTML = items.map(function (it) {
      return '<span class="health-item" data-perm="' + it[0] + '"><span class="dot ' + (it[2] ? 'dot-green' : 'dot-muted') + '"></span>' + esc(it[1]) + '</span>';
    }).join('');
    hg.querySelectorAll('[data-perm]').forEach(function (el) {
      el.addEventListener('click', function () {
        if (bridge()) bridge().openPermissionSetting(el.getAttribute('data-perm'));
      });
    });

    var crashCard = document.getElementById('crashCard');
    var crashText = (s.lastCrash || '').trim();
    if (crashCard) {
      crashCard.style.display = crashText ? 'block' : 'none';
      if (crashText) {
        document.getElementById('crashLogText').textContent = crashText.slice(0, 1200);
      }
    }
  }

  function renderFocus(s) {
    var slot = s.activeSlot || {};
    document.getElementById('focusSlotTitle').textContent = slot.title || '专注切片';
    document.getElementById('focusLiveDot').className = 'dot ' + (s.liveOnline ? 'dot-green' : 'dot-muted');
    clearInterval(ringTimer);
    function tick() {
      var ends = slot.endsMs || 0;
      var total = Math.max(1, (slot.durationMin || 15) * 60);
      var rem = ends > 0 ? Math.max(0, Math.round((ends - Date.now()) / 1000)) : total;
      var mm = String(Math.floor(rem / 60)).padStart(2, '0');
      var ss = String(rem % 60).padStart(2, '0');
      document.getElementById('focusClock').textContent = mm + ':' + ss;
      var ratio = Math.min(1, Math.max(0, (total - rem) / total));
      document.getElementById('ringArc').setAttribute('stroke-dashoffset', String(Math.round(691 * ratio)));
    }
    tick();
    if (slot.status === 'RUNNING') ringTimer = setInterval(tick, 1000);
  }

  function openMatterDetail(mid) {
    activeMatterId = mid;
    var isInbox = mid === 'INBOX';
    var m = !isInbox && state && (state.mainlines || []).filter(function (x) { return x.id === mid; })[0];
    document.getElementById('p05Title').textContent = isInbox ? '待归类碎片（INBOX）' : (m ? m.title : '事务脉络');
    document.getElementById('p05Meta').textContent = isInbox ? '可一键挂载至对应主线' : (m ? ('下一步：' + (m.nextStep || m.stage || '待填写') + ' · 衰减 ' + m.decayScore) : '');
    document.getElementById('p05Actions').style.display = isInbox ? 'none' : 'flex';

    var raw = bridge() ? bridge().getMatterFragmentsJson(mid) : '[]';
    var frags = [];
    try { frags = JSON.parse(raw); } catch (e) {}
    var tl = document.getElementById('p05Timeline');
    if (!frags.length) {
      tl.innerHTML = '<div class="meta" style="padding:12px 0;">暂无挂载碎片</div>';
    } else {
      var mls = (state && state.mainlines) || [];
      tl.innerHTML = frags.map(function (f) {
        var reassign = (isInbox && mls.length)
          ? '<div class="ai-actions" style="margin-top:8px;">' + mls.map(function (ml) {
              return '<button class="btn-secondary" style="min-height:30px;padding:0 10px;font-size:11px;" data-ra="' + esc(f.id) + '" data-to="' + esc(ml.id) + '">挂到 ' + esc(ml.title.slice(0, 6)) + '</button>';
            }).join('') + '</div>'
          : '';
        return '<div class="tl-item ' + (f.source === 'echo_flaw' ? 'terra' : '') + '">' +
          '<div class="eyebrow" style="margin-bottom:3px;"><span>' + esc(f.source) + '</span>' +
          (f.isResolved ? '<span>已解决</span>' : '<span data-res="' + esc(f.id) + '" style="color:var(--ym-accent-blue);">标已解决</span>') +
          '</div><div class="body-text" style="font-size:13px;">' + esc(f.summary) + '</div>' + reassign + '</div>';
      }).join('');
      tl.querySelectorAll('[data-res]').forEach(function (el) {
        el.addEventListener('click', function () {
          if (bridge()) bridge().resolveFragment(el.getAttribute('data-res'));
          openMatterDetail(mid);
        });
      });
      tl.querySelectorAll('[data-ra]').forEach(function (el) {
        el.addEventListener('click', function () {
          if (bridge()) bridge().reassignFragment(el.getAttribute('data-ra'), el.getAttribute('data-to'));
          openMatterDetail(mid);
        });
      });
    }
    openSheet('sheetP05');
  }

  function renderChoreBatch() {
    var chores = (state && state.chores) || [];
    var total = chores.length;
    document.getElementById('choreProgressText').textContent = total ? ('剩 ' + total + ' 件') : '已清空';
    document.getElementById('choreProgressBar').style.width = total ? '35%' : '100%';
    document.getElementById('currentChoreTitle').textContent = total ? chores[0].title : '杂事池已全部清空';
    document.getElementById('btnCompleteChore').textContent = total ? '办完，下一件' : '完成收起';
  }

  function openImportForm() {
    document.getElementById('formTitle').textContent = '导入外部计划';
    document.getElementById('newMatterFields').style.display = 'none';
    document.getElementById('importPlanFields').style.display = 'block';
    openSheet('sheetForm');
  }

  function bindEvents() {
    document.querySelectorAll('.dock-tab').forEach(function (b) {
      b.addEventListener('click', function () { switchTab(b.getAttribute('data-tab')); });
    });
    document.querySelectorAll('[data-close]').forEach(function (b) {
      b.addEventListener('click', function () { closeSheet(b.getAttribute('data-close')); });
    });
    document.getElementById('btnLiveTop').addEventListener('click', function () { if (bridge()) bridge().launchLive(); });
    document.getElementById('btnLiveBriefInFocus').addEventListener('click', function () { if (bridge()) bridge().launchLive(); });
    document.getElementById('btnFocusLivePill').addEventListener('click', function () { if (bridge()) bridge().launchLive(); });

    document.getElementById('btnStartFocus').addEventListener('click', function () {
      var rec = (state && state.recommendation) || {};
      if (rec.kind === 'REST_SILENT') { showToast('纯娱乐时段已解冻'); return; }
      if (rec.kind === 'CHORE_BATCH') { switchTab('p02'); renderChoreBatch(); openSheet('sheetP06'); return; }
      if (bridge()) bridge().startSlice(rec.matterId || '', rec.title || '专注切片', rec.durationMin || 15, 'MAINLINE_SLICE', rec.boundPkg || '', rec.verifyHint || '');
      switchTab('p04');
    });
    document.getElementById('btnExitFocus').addEventListener('click', function () { switchTab('p01'); });
    document.getElementById('btnOpenVerifyDirect').addEventListener('click', function () { openSheet('sheetP07'); });
    document.getElementById('btnFinishSlice').addEventListener('click', function () { openSheet('sheetP07'); });

    document.getElementById('btnSendPingpong').addEventListener('click', function () {
      var el = document.getElementById('pingpongInput');
      var txt = el.value.trim();
      if (!txt) return;
      el.value = '';
      if (bridge()) bridge().sendPingPong(txt);
    });

    document.getElementById('btnSyncAgentR').addEventListener('click', function () {
      showToast('正在同步 Agent R API...');
      if (bridge()) bridge().syncAgentRNow();
    });
    document.getElementById('btnSyncAgentRForm').addEventListener('click', function () {
      showToast('正在发出真实 HTTP 同步...');
      if (bridge()) bridge().syncAgentRNow();
    });

    document.getElementById('btnNewMainline').addEventListener('click', function () {
      document.getElementById('formTitle').textContent = '新增主线事务';
      document.getElementById('newMatterFields').style.display = 'block';
      document.getElementById('importPlanFields').style.display = 'none';
      openSheet('sheetForm');
    });
    document.getElementById('btnSaveMatter').addEventListener('click', function () {
      var payload = {
        lane: 'MAINLINE',
        title: document.getElementById('fmTitle').value,
        stage: document.getElementById('fmStage').value,
        nextStep: document.getElementById('fmNext').value,
        category: document.getElementById('fmCat').value,
        weeklyQuotaPct: Number(document.getElementById('fmQuota').value || 0),
        dueInHours: document.getElementById('fmDueH').value ? Number(document.getElementById('fmDueH').value) : 0
      };
      if (bridge()) {
        var res = JSON.parse(bridge().saveMatter(JSON.stringify(payload)));
        if (!res.ok) showToast(res.message || '保存失败');
        else { closeSheet('sheetForm'); document.getElementById('fmTitle').value = ''; }
      }
    });
    document.getElementById('btnDoImport').addEventListener('click', function () {
      var raw = document.getElementById('importJsonArea').value;
      if (bridge()) bridge().importPlanJson(raw);
      closeSheet('sheetForm');
    });

    document.getElementById('inboxCard').addEventListener('click', function () { openMatterDetail('INBOX'); });
    document.getElementById('choreToggle').addEventListener('click', function () { document.getElementById('choreList').classList.toggle('open'); });
    document.getElementById('btnChoreAction').addEventListener('click', function () {
      var el = document.getElementById('choreInput');
      if (!el.value.trim()) return;
      if (bridge()) bridge().quickAddChore(el.value.trim());
      el.value = '';
    });
    document.getElementById('btnOpenChoreBatch').addEventListener('click', function () { renderChoreBatch(); openSheet('sheetP06'); });
    document.getElementById('btnCompleteChore').addEventListener('click', function () {
      var chores = (state && state.chores) || [];
      if (!chores.length) { closeSheet('sheetP06'); return; }
      if (bridge()) bridge().completeMatter(chores[0].id);
      setTimeout(renderChoreBatch, 180);
    });

    document.getElementById('btnP05StartSlice').addEventListener('click', function () {
      var m = state && (state.mainlines || []).filter(function (x) { return x.id === activeMatterId; })[0];
      if (!m) return;
      closeSheet('sheetP05');
      if (bridge()) bridge().startSlice(m.id, m.title, 15, 'MAINLINE_SLICE', m.boundPkg || '', '');
      switchTab('p04');
    });
    document.getElementById('btnP05Done').addEventListener('click', function () {
      if (activeMatterId && bridge()) bridge().completeMatter(activeMatterId);
      closeSheet('sheetP05');
    });
    document.getElementById('btnAddFrag').addEventListener('click', function () {
      var el = document.getElementById('fragInput');
      if (!el.value.trim() || !activeMatterId) return;
      if (bridge()) bridge().addFragmentNote(activeMatterId, el.value.trim());
      el.value = '';
      setTimeout(function () { openMatterDetail(activeMatterId); }, 150);
    });

    document.getElementById('btnPickShot').addEventListener('click', function () { if (bridge()) bridge().pickScreenshot(); });
    document.getElementById('btnGrabLiveReply').addEventListener('click', function () {
      if (!bridge()) return;
      var txt = bridge().harvestGeminiReply();
      if (txt) { document.getElementById('verdictInput').value = txt; showToast('已填入最新 Live 回执'); }
      else showToast('暂未抓到 Gemini 回执');
    });
    document.getElementById('btnSubmitVerdict').addEventListener('click', function () {
      var txt = document.getElementById('verdictInput').value;
      if (bridge()) bridge().submitVerdict(txt);
    });

    document.querySelectorAll('#modeSeg .seg-btn').forEach(function (btn) {
      btn.addEventListener('click', function () { if (bridge()) bridge().setTimeModality(btn.getAttribute('data-mode')); });
    });
    document.getElementById('rowToggleFreeze').addEventListener('click', function () {
      var next = !(state && state.guard && state.guard.shizukuFreezeEnabled);
      if (bridge()) bridge().toggleFreeze(next);
    });
    document.getElementById('rowRedeemHybrid').addEventListener('click', function () {
      if (bridge()) bridge().redeemHybridPass(5);
    });
    document.getElementById('rowToggleChoreSlot').addEventListener('click', function () {
      document.getElementById('choreSlotDrawer').classList.toggle('open');
    });
    document.getElementById('btnSaveChoreTime').addEventListener('click', function () {
      if (bridge()) bridge().saveChoreSlotTime(document.getElementById('choreTimeInput').value.trim());
    });
    document.getElementById('rowToggleAgentR').addEventListener('click', function () {
      document.getElementById('agentRDrawer').classList.toggle('open');
    });
    document.getElementById('rowToggleDeepSeek').addEventListener('click', function () {
      document.getElementById('dsDrawer').classList.toggle('open');
    });
    document.getElementById('rowToggleGmail').addEventListener('click', function () {
      var next = !(state && state.guard && state.guard.gmailForwardingEnabled);
      if (bridge()) bridge().toggleGmailForwarding(next);
    });
    var btnClearCrash = document.getElementById('btnClearCrash');
    if (btnClearCrash) {
      btnClearCrash.addEventListener('click', function () {
        if (bridge()) bridge().clearLastCrash();
      });
    }

    ['arBaseUrl', 'arEndpoint', 'dsBaseUrl', 'dsApiKey', 'dsModel'].forEach(function (id) {
      document.getElementById(id).addEventListener('input', function () { this.dataset.dirty = '1'; });
    });

    document.getElementById('btnSaveAgentR').addEventListener('click', function () {
      var payload = {
        enabled: document.getElementById('arEnabled').checked,
        baseUrl: document.getElementById('arBaseUrl').value.trim(),
        syncEndpoint: document.getElementById('arEndpoint').value.trim(),
        httpMethod: document.getElementById('arMethod').value,
        authType: document.getElementById('arAuthType').value,
        apiKey: document.getElementById('arApiKey').value.trim(),
        customHeadersJson: document.getElementById('arHeaders').value.trim() || '{}',
        pollIntervalMin: Number(document.getElementById('arPoll').value || 0),
        rateLimitPerHour: Number(document.getElementById('arRate').value || 30)
      };
      document.getElementById('arBaseUrl').dataset.dirty = '';
      if (bridge()) bridge().saveAgentRConfig(JSON.stringify(payload));
    });

    document.getElementById('btnSaveDS').addEventListener('click', function () {
      document.getElementById('dsBaseUrl').dataset.dirty = '';
      if (bridge()) bridge().saveDeepSeekConfig(
        document.getElementById('dsBaseUrl').value.trim(),
        document.getElementById('dsApiKey').value.trim(),
        document.getElementById('dsModel').value.trim()
      );
    });
    document.getElementById('btnFetchModels').addEventListener('click', function () {
      document.getElementById('dsModelsOut').textContent = '拉取中...';
      if (bridge()) bridge().fetchDeepSeekModels(
        document.getElementById('dsBaseUrl').value.trim(),
        document.getElementById('dsApiKey').value.trim()
      );
    });
  }

  window.__onNextAsync = function (event, payload) {
    if (event === 'refresh') renderAll(payload);
    else if (event === 'toast') showToast(payload && payload.message);
    else if (event === 'navigate' && payload && payload.tab) {
      if (payload.tab === 'p06') { switchTab('p02'); renderChoreBatch(); openSheet('sheetP06'); }
      else switchTab(payload.tab);
      if (payload.softRecover) showToast('Live 断线超 90s，已温和切回恢复页');
    } else if (event === 'screenshot') {
      document.getElementById('shotStatusText').textContent = payload.ok ? ('已附：' + payload.name) : (payload.reason || '未通过');
      showToast(payload.reason || (payload.ok ? '截图通过新鲜度检查' : '截图未通过'));
    } else if (event === 'modelsResult') {
      document.getElementById('dsModelsOut').textContent = payload.ok
        ? ('可用模型：' + (payload.models || []).slice(0, 8).join(', '))
        : ('拉取失败：' + (payload.models || []).join(', '));
    } else if (event === 'verdictResult') {
      var box = document.getElementById('verdictBox');
      var t = document.getElementById('verdictTitle');
      var d = document.getElementById('verdictDesc');
      box.className = 'verdict-box open';
      if (payload.tier === 'PASS') {
        box.classList.add('verdict-pass');
        t.textContent = 'PASS · 记 1 组并入账 +' + (payload.bankDeltaMin || 4) + 'm';
        d.textContent = '口诀：' + (payload.rule || '') + (payload.nextStep ? (' ｜ 下一步：' + payload.nextStep) : '');
      } else if (payload.tier === 'CONVERGE') {
        box.classList.add('verdict-converge');
        t.textContent = 'CONVERGE · 记 0.5 缓冲 (+' + (payload.bankDeltaMin || 2) + 'm)';
        d.textContent = (payload.autoEscalatedFromRetry ? '连续第 2 次自动降档防死循环：' : '盲区：') + (payload.gap || '') + ' ｜ 5m 修补：' + (payload.fix5m || '');
      } else {
        box.classList.add('verdict-retry');
        t.textContent = 'RETRY (1/1) · 温和补交';
        d.textContent = payload.tip || '请补充具体推进痕迹；再卡住自动转 5m 修补。';
      }
    }
  };

  bindEvents();
  if (bridge()) {
    try { renderAll(JSON.parse(bridge().getStateJson())); } catch (e) {}
  }
})();
