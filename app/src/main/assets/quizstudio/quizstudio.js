(function () {
  var state = {
    busy: false,
    apiConfigured: false,
    apiModel: 'deepseek-chat',
    apiFallbackModel: '',
    totalAll: 0,
    totalMistakes: 0,
    bankFilter: '',
    mistakesOnly: false,
    searchQuery: '',
    pageIndex: 0,
    totalPages: 1,
    matchedTotal: 0,
    lastPhotoScanNote: '',
    fsrsTotal: 0,
    fsrsDue: 0,
    ifThenCount: 0,
    fsrsAssets: [],
    banks: [],
    rows: [],
  };
  var activeTab = 'import';

  function bridge() { return window.QuizStudioBridge || null; }

  function esc(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  window.onBack = function () {
    if (bridge() && bridge().goBack) bridge().goBack();
  };

  window.onStartDrill = function () {
    if (bridge() && bridge().startPracticeDrill) bridge().startPracticeDrill();
  };

  window.switchTab = function (tab) {
    activeTab = tab;
    ['import', 'mistakes', 'fsrs', 'banks'].forEach(function (t) {
      var cap = t.charAt(0).toUpperCase() + t.slice(1);
      var btn = document.getElementById('tabBtn' + cap);
      var pane = document.getElementById('pane' + cap);
      if (btn) btn.classList.toggle('active', t === tab);
      if (pane) pane.classList.toggle('hidden', t !== tab);
    });
  };

  window.captureMistakePhoto = function () {
    if (bridge() && bridge().captureMistakePhoto) bridge().captureMistakePhoto();
  };

  window.pickMistakePhoto = function () {
    if (bridge() && bridge().pickMistakePhoto) bridge().pickMistakePhoto();
  };

  window.syncPcQuizBank = function () {
    if (bridge() && bridge().syncPcQuizBank) bridge().syncPcQuizBank();
  };

  window.reviewFsrs = function (id, grade) {
    if (bridge() && bridge().reviewFsrsAsset) bridge().reviewFsrsAsset(id, grade);
  };

  window.pickDoc = function () {
    if (bridge() && bridge().pickDocumentFile) bridge().pickDocumentFile();
  };

  window.previewParse = function () {
    var b = (document.getElementById('bankNameIn').value || '').trim();
    var r = (document.getElementById('rawQuizIn').value || '').trim();
    if (bridge() && bridge().previewLocalParse) bridge().previewLocalParse(b, r);
  };

  window.commitImport = function () {
    var b = (document.getElementById('bankNameIn').value || '').trim();
    var r = (document.getElementById('rawQuizIn').value || '').trim();
    if (bridge() && bridge().commitLocalImport) bridge().commitLocalImport(b, r);
  };

  window.cleanViaApi = function () {
    var b = (document.getElementById('bankNameIn').value || '').trim();
    var r = (document.getElementById('rawQuizIn').value || '').trim();
    if (bridge() && bridge().importViaApiCleaning) bridge().importViaApiCleaning(b, r);
  };

  window.onFileLoaded = function (title, text) {
    var bn = document.getElementById('bankNameIn');
    var ta = document.getElementById('rawQuizIn');
    if (bn && title) bn.value = title;
    if (ta) ta.value = text || '';
    if (text) window.previewParse();
  };

  window.onParsePreview = function (res) {
    var box = document.getElementById('parsePreviewBox');
    if (!box || !res) return;
    box.classList.remove('hidden');
    var html = '<div><strong>试解析结果：识别 ' + Number(res.count || 0) + ' 题（跳过 ' + Number(res.skipped || 0) + ' 块）</strong></div>';
    html += '<div class="sub" style="margin-top:4px;">' + esc(res.diagnostic || '') + '</div>';
    if (Array.isArray(res.samples) && res.samples.length > 0) {
      res.samples.forEach(function (s, idx) {
        html += '<div style="margin-top:6px;padding-top:6px;border-top:1px dashed #C7D4EC;">' +
          '样例' + (idx + 1) + ' [' + Number(s.optCount || 0) + '选项 · 答案' + esc(s.answer) + ']：' + esc(s.stem) + '</div>';
      });
    }
    box.innerHTML = html;
  };

  function sendFilter(nextPage) {
    if (bridge() && bridge().setFilter) {
      bridge().setFilter(state.bankFilter, !!state.mistakesOnly, state.searchQuery, nextPage);
    }
  }

  window.applySearch = function () {
    var inp = document.getElementById('searchQIn');
    state.searchQuery = inp ? (inp.value || '').trim() : '';
    sendFilter(0);
  };

  window.toggleMistakesOnly = function () {
    state.mistakesOnly = !state.mistakesOnly;
    sendFilter(0);
  };

  window.onSelectBank = function () {
    var sel = document.getElementById('bankSelect');
    state.bankFilter = sel ? sel.value : '';
    sendFilter(0);
  };

  window.prevPage = function () {
    if (state.pageIndex > 0) sendFilter(state.pageIndex - 1);
  };

  window.nextPage = function () {
    if (state.pageIndex + 1 < state.totalPages) sendFilter(state.pageIndex + 1);
  };

  window.markMastered = function (id) {
    if (bridge() && bridge().markMastered) bridge().markMastered(id);
  };

  window.critiqueQ = function (id) {
    if (bridge() && bridge().critiqueInApiCoach) bridge().critiqueInApiCoach(id);
  };

  window.deleteQ = function (id) {
    if (bridge() && bridge().deleteQuestion) bridge().deleteQuestion(id);
  };

  window.openBankMistakes = function (name) {
    state.bankFilter = name;
    window.switchTab('mistakes');
    sendFilter(0);
  };

  window.deleteBank = function (name) {
    if (bridge() && bridge().deleteBank) bridge().deleteBank(name);
  };

  function render() {
    var sum = document.getElementById('summaryLine');
    if (sum) {
      var apiNote = state.apiConfigured
        ? ('主模型 ' + state.apiModel + (state.apiFallbackModel ? (' / 备 ' + state.apiFallbackModel) : ''))
        : 'API 未配置（可先本地无损导入）';
      var pcTotalTxt = state.pcQuizTotal ? (' · PC库 ' + Number(state.pcQuizTotal) + ' 题') : '';
      sum.textContent = '总题库 ' + Number(state.totalAll || 0) + ' 题' + pcTotalTxt + ' · 错题 ' + Number(state.totalMistakes || 0) + ' 题 · FSRS资产 ' + Number(state.fsrsTotal || 0) + ' (待考 ' + Number(state.fsrsDue || 0) + ') · ' + apiNote + (state.busy ? ' · 处理中...' : '');
    }

    var psBox = document.getElementById('photoScanBox');
    if (psBox) {
      if (state.lastPhotoScanNote) {
        psBox.classList.remove('hidden');
        psBox.textContent = state.lastPhotoScanNote;
      } else {
        psBox.classList.add('hidden');
      }
    }

    var fSum = document.getElementById('fsrsSummaryLine');
    if (fSum) {
      fSum.textContent = '共 ' + Number(state.fsrsTotal || 0) + ' 条认知资产 · 待复考 ' + Number(state.fsrsDue || 0) + ' 条 · IF-THEN 规则 ' + Number(state.ifThenCount || 0) + ' 条（自动供血圣殿、验收与耳机电台）';
    }
    var fBox = document.getElementById('fsrsListBox');
    if (fBox) {
      var assets = Array.isArray(state.fsrsAssets) ? state.fsrsAssets : [];
      if (!assets.length) {
        fBox.innerHTML = '<div class="sub">暂无 FSRS 资产：去完成 1 局思维健身房、过 1 轮 Stage 2 验收或拍照扫 1 道错题即自动生成！</div>';
      } else {
        fBox.innerHTML = assets.map(function (a) {
          return '<div class="q-item">' +
            '<div class="q-meta"><span>[' + esc(a.kindLabel) + ' · ' + esc(a.topic) + ']</span><span style="color:' + (a.dueNow ? '#D65A38' : '#0D8A6A') + ';">' + (a.dueNow ? '🔥 已到期' : ('稳固 ' + Number(a.stabilityHours || 2) + 'h')) + ' · ' + Number(a.reps || 0) + '轮</span></div>' +
            '<div class="q-stem">' + esc(a.promptStem) + '</div>' +
            (a.variantQuestion ? '<div class="sub" style="color:#2F5AF6;margin-top:4px;">变式反考：' + esc(a.variantQuestion) + '</div>' : '') +
            (a.ifThenRule ? '<div class="sub" style="margin-top:4px;font-weight:700;">' + esc(a.ifThenRule) + '</div>' : '') +
            '<div class="btn-row">' +
            '<button type="button" class="btn btn-warn" onclick="reviewFsrs(\'' + esc(a.id) + '\',\'again\')">忘了(2h后)</button>' +
            '<button type="button" class="btn btn-sage" onclick="reviewFsrs(\'' + esc(a.id) + '\',\'good\')">答对了(升阶)</button>' +
            '<button type="button" class="btn btn-blue" onclick="reviewFsrs(\'' + esc(a.id) + '\',\'easy\')">秒懂(跳档)</button>' +
            '</div></div>';
        }).join('');
      }
    }

    var mBtn = document.getElementById('btnOnlyMistakes');
    if (mBtn) {
      mBtn.className = 'btn ' + (state.mistakesOnly ? 'btn-warn' : 'btn-soft');
      mBtn.textContent = state.mistakesOnly ? '当前：仅看错题 ✓' : '全部题目（点此切仅看错题）';
    }

    var sel = document.getElementById('bankSelect');
    if (sel) {
      var opts = ['<option value="">全部题库</option>'];
      (state.banks || []).forEach(function (b) {
        var selected = b.bankName === state.bankFilter ? ' selected' : '';
        opts.push('<option value="' + esc(b.bankName) + '"' + selected + '>' + esc(b.bankName) + ' (' + Number(b.totalCount) + ')</option>');
      });
      sel.innerHTML = opts.join('');
    }

    var pl = document.getElementById('pageLabel');
    if (pl) {
      pl.textContent = '第 ' + (Number(state.pageIndex || 0) + 1) + '/' + Number(state.totalPages || 1) + ' 页 · 命中 ' + Number(state.matchedTotal || 0) + ' 题';
    }

    var qBox = document.getElementById('questionListBox');
    if (qBox) {
      var rows = Array.isArray(state.rows) ? state.rows : [];
      if (!rows.length) {
        qBox.innerHTML = '<div class="sub">当前筛选下暂无题目（可在左侧「导入与清洗」导入或取消错题过滤）。</div>';
      } else {
        qBox.innerHTML = rows.map(function (r) {
          var optHtml = (r.options || []).map(function (o, i) {
            return '<div>' + String.fromCharCode(65 + i) + '. ' + esc(o) + '</div>';
          }).join('');
          return '<div class="q-item">' +
            '<div class="q-meta"><span>[' + esc(r.bankName) + ' · ' + esc(r.topic) + ']</span><span style="color:' + (r.wrongCount > 0 ? '#D65A38' : '#0D8A6A') + ';">错 ' + Number(r.wrongCount) + ' 次 · 答案 ' + esc(r.answer) + '</span></div>' +
            '<div class="q-stem">' + esc(r.stem) + '</div>' +
            '<div class="q-opts">' + optHtml + '</div>' +
            (r.analysis ? '<div class="sub" style="margin-top:6px;">解析：' + esc(r.analysis) + '</div>' : '') +
            '<div class="btn-row">' +
            '<button type="button" class="btn btn-blue" onclick="critiqueQ(\'' + esc(r.id) + '\')">AI 错题追问</button>' +
            (r.wrongCount > 0 ? '<button type="button" class="btn btn-sage" onclick="markMastered(\'' + esc(r.id) + '\')">标已掌握</button>' : '') +
            '<button type="button" class="btn btn-warn" onclick="deleteQ(\'' + esc(r.id) + '\')">删除</button>' +
            '</div></div>';
        }).join('');
      }
    }

    var bBox = document.getElementById('bankListBox');
    if (bBox) {
      var banks = Array.isArray(state.banks) ? state.banks : [];
      if (!banks.length) {
        bBox.innerHTML = '<div class="sub">暂无题库。</div>';
      } else {
        bBox.innerHTML = banks.map(function (b) {
          return '<div class="q-item">' +
            '<div style="display:flex;justify-content:space-between;align-items:center;">' +
            '<div><strong>' + esc(b.bankName) + '</strong><div class="sub">共 ' + Number(b.totalCount) + ' 题 · 错题 ' + Number(b.mistakeCount) + ' 题</div></div>' +
            '<div class="btn-row" style="margin-top:0;">' +
            '<button type="button" class="btn btn-soft" onclick="openBankMistakes(\'' + esc(b.bankName) + '\')">查看</button>' +
            '<button type="button" class="btn btn-warn" onclick="deleteBank(\'' + esc(b.bankName) + '\')">清库</button>' +
            '</div></div></div>';
        }).join('');
      }
    }
  }

  window.renderQuizStudioState = function (next) {
    if (!next || typeof next !== 'object') return;
    Object.keys(next).forEach(function (k) { state[k] = next[k]; });
    if (state.mistakesOnly && activeTab === 'import') {
      window.switchTab('mistakes');
    }
    render();
  };

  render();
})();
