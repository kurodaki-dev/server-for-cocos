  // ================================================================ OUTPUT PANEL
  // Server log lines start with a level tag: [step] [ok] [err] [warn] [out]
  const LEVELS = {
    step: { cls: 'ccx-step', icon: 'arrow_forward' },
    ok: { cls: 'ccx-ok', icon: 'check_circle' },
    err: { cls: 'ccx-err', icon: 'error' },
    warn: { cls: 'ccx-warn', icon: 'warning' },
    info: { cls: 'ccx-dim', icon: 'info' },
    out: { cls: 'ccx-out', icon: null },
  };

  function classifyLine(raw) {
    const m = /^(?:\[[0-9:]+\]\s*)?\[(step|ok|err|warn|info|out)\]\s?(.*)$/.exec(raw);
    if (m) return { level: m[1], text: (raw.match(/^\[[0-9:]+\]/) || [''])[0] + ' ' + m[2] };
    if (/(fatal error|error):|undefined (reference|symbol)/.test(raw)) return { level: 'err', text: raw };
    if (/warning:/.test(raw)) return { level: 'warn', text: raw };
    return { level: 'out', text: raw };
  }

  const Panel = {
    el: null, body: {}, tab: 'output', problems: [], filter: 'all', projectRoot: null, markedFiles: new Set(),

    mount() {
      if (this.el) return;
      const tab = (id, label, ic) => $('button', { className: 'ccx-tab', 'data-tab': id, onclick: () => this.show(id) },
        icon(ic), $('span', {}, label), id === 'problems' ? $('span', { className: 'ccx-badge', id: 'ccx-problem-count' }) : null);
      const action = (title, ic, fn) => $('button', { className: 'ccx-icon-btn', title, 'aria-label': title, onclick: fn }, icon(ic));
      this.handle = $('div', { className: 'ccx-resize', title: 'Drag to resize' });
      this.progress = $('div', { className: 'ccx-panel-progress' }, $('div'));
      this.el = $('div', { className: 'ccx-panel ccx-hidden' },
        this.handle,
        $('div', { className: 'ccx-panel-head' },
          $('div', { className: 'ccx-tabs' }, tab('output', 'Output', 'terminal'), tab('problems', 'Problems', 'bug_report'), tab('build', 'Build', 'build')),
          $('div', { className: 'ccx-panel-actions' },
            action('Copy', 'content_copy', () => this.copy()),
            action('Clear', 'clear_all', () => this.clear()),
            action('Maximize', 'open_in_full', () => this.el.classList.toggle('ccx-tall')),
            action('Close', 'close', () => this.hide()))),
        this.progress,
        this.filterBar = $('div', { className: 'ccx-filter' },
          ['all', 'error', 'warning'].map((f) => $('button', { 'data-f': f, onclick: () => { this.filter = f; this.renderProblems(); } },
            icon(f === 'all' ? 'filter_list' : f === 'error' ? 'error' : 'warning'), f === 'all' ? 'All' : f === 'error' ? 'Errors' : 'Warnings'))),
        this.body.output = $('div', { className: 'ccx-panel-body ccx-mono' }),
        this.body.problems = $('div', { className: 'ccx-panel-body' }),
        this.body.build = $('div', { className: 'ccx-panel-body ccx-mono' }));
      document.body.append(this.el);
      this.enableResize();
      this.show('output', false);
      this.setProgress(null);
    },

    enableResize() {
      let startY = 0, startH = 0;
      const move = (e) => {
        const y = (e.touches ? e.touches[0] : e).clientY;
        const h = Math.min(window.innerHeight * 0.9, Math.max(120, startH + (startY - y)));
        this.el.style.height = h + 'px';
      };
      const up = () => { document.removeEventListener('touchmove', move); document.removeEventListener('mousemove', move); };
      const down = (e) => {
        startY = (e.touches ? e.touches[0] : e).clientY; startH = this.el.getBoundingClientRect().height;
        this.el.classList.remove('ccx-tall');
        document.addEventListener('touchmove', move, { passive: true }); document.addEventListener('mousemove', move);
        document.addEventListener('touchend', up, { once: true }); document.addEventListener('mouseup', up, { once: true });
      };
      this.handle.addEventListener('touchstart', down, { passive: true });
      this.handle.addEventListener('mousedown', down);
    },

    unmount() { if (this.el) this.el.remove(); this.el = null; this.body = {}; this.clearMarkers(); },
    open(tab) { this.mount(); this.el.classList.remove('ccx-hidden'); if (tab) this.show(tab); },
    hide() { if (this.el) this.el.classList.add('ccx-hidden'); },
    toggle() { this.mount(); this.el.classList.toggle('ccx-hidden'); },

    show(tab, reveal = true) {
      this.mount();
      this.tab = tab;
      this.el.querySelectorAll('.ccx-tab').forEach((b) => b.classList.toggle('active', b.dataset.tab === tab));
      Object.entries(this.body).forEach(([k, el]) => { el.style.display = k === tab ? '' : 'none'; });
      this.filterBar.style.display = tab === 'problems' ? '' : 'none';
      if (reveal) this.el.classList.remove('ccx-hidden');
    },

    /** progress: null hides the bar, otherwise 0..1 */
    setProgress(p) {
      if (!this.progress) return;
      this.progress.style.visibility = p == null ? 'hidden' : 'visible';
      this.progress.firstChild.style.width = Math.round((p || 0) * 100) + '%';
    },

    clear() {
      const b = this.body[this.tab];
      if (b) b.innerHTML = '';
      if (this.tab === 'problems') this.setProblems([], null);
    },

    async copy() {
      const b = this.body[this.tab];
      const text = b ? b.innerText : '';
      try { await navigator.clipboard.writeText(text); toast('Copied'); } catch (_) {
        try { const c = req('clipboard') || (window.cordova && cordova.plugins && cordova.plugins.clipboard); c.copy(text); toast('Copied'); } catch (__) { toast('Copy not available'); }
      }
    },

    /** Writes a line; level = step | ok | err | warn | info | out */
    write(tab, text, level) {
      this.mount();
      const box = this.body[tab];
      const lv = LEVELS[level] || LEVELS.out;
      const line = $('div', { className: 'ccx-line ' + lv.cls }, lv.icon ? icon(lv.icon) : null, $('span', {}, text));
      box.append(line);
      while (box.childNodes.length > 3000) box.removeChild(box.firstChild);
      box.scrollTop = box.scrollHeight;
      return line;
    },

    writeBlock(tab, text, level) {
      String(text || '').replace(/\r/g, '').replace(/\n$/, '').split('\n').forEach((l) => this.write(tab, l, level));
    },

    /** Writes a server log line, choosing the style from its level tag. */
    writeLog(tab, raw) {
      const c = classifyLine(raw);
      this.write(tab, c.text.trim(), c.level);
    },

    // --------------------------------------------------- problems
    setProblems(list, root) {
      this.mount();
      this.problems = list || [];
      this.projectRoot = root;
      const errors = this.problems.filter((p) => p.severity !== 'warning').length;
      const badge = this.el.querySelector('#ccx-problem-count');
      badge.textContent = this.problems.length ? String(this.problems.length) : '';
      badge.classList.toggle('ccx-badge-err', errors > 0);
      this.renderProblems();
      this.applyMarkers();
    },

    renderProblems() {
      const box = this.body.problems;
      if (!box) return;
      this.filterBar.querySelectorAll('button').forEach((b) => b.classList.toggle('active', b.dataset.f === this.filter));
      box.innerHTML = '';
      const list = this.problems.filter((p) => this.filter === 'all' || (this.filter === 'warning') === (p.severity === 'warning'));
      if (!list.length) {
        box.append($('div', { className: 'ccx-empty' }, icon('check_circle', 'ccx-ok'), $('span', {}, this.problems.length ? 'Nothing for this filter' : 'No problems')));
        return;
      }
      list.forEach((p) => {
        const warn = p.severity === 'warning';
        box.append($('div', { className: `ccx-problem ${warn ? 'ccx-warn' : 'ccx-err'}`, onclick: () => this.goTo(p) },
          icon(warn ? 'warning' : 'error'),
          $('span', { className: 'ccx-problem-msg' }, p.message),
          p.file ? $('span', { className: 'ccx-problem-loc' }, `${p.file}:${p.line}${p.column ? ':' + p.column : ''}`) : null));
      });
    },

    async goTo(p) {
      if (!p.file) return;
      try {
        const open = (editorManager.files || []).find((f) => f.uri && (f.uri.endsWith('/' + p.file) || f.name === p.file.split('/').pop()));
        if (open) editorManager.switchFile(open.id);
        else {
          const uri = this.projectRoot ? Fs.join(this.projectRoot, p.file) : null;
          if (!uri || !(await Fs.exists(uri))) return toast('File not found: ' + p.file);
          const EditorFile = req('editorFile');
          if (EditorFile) new EditorFile(p.file.split('/').pop(), { uri, render: true });
          else if (acode.newEditorFile) acode.newEditorFile(p.file.split('/').pop(), { uri, render: true });
          await sleep(400);
        }
        const ed = editorManager.editor;
        ed.gotoLine(Math.max(1, p.line || 1), Math.max(0, (p.column || 1) - 1), true);
        ed.focus();
        this.applyMarkers();
      } catch (e) { toast('Cannot open ' + p.file + ': ' + e.message); }
    },

    applyMarkers() {
      if (!Settings.get('showMarkers')) return this.clearMarkers();
      const byName = {};
      this.problems.filter((p) => p.file).forEach((p) => { (byName[p.file] = byName[p.file] || []).push(p); });
      (editorManager.files || []).forEach((f) => {
        if (!f.session || !f.uri) return;
        const key = Object.keys(byName).find((k) => f.uri.endsWith('/' + k) || f.uri.endsWith(k));
        if (key) {
          f.session.setAnnotations(byName[key].map((p) => ({
            row: Math.max(0, p.line - 1), column: Math.max(0, p.column - 1), text: p.message, type: p.severity === 'warning' ? 'warning' : 'error',
          })));
          this.markedFiles.add(f);
        } else if (this.markedFiles.has(f)) {
          f.session.clearAnnotations(); this.markedFiles.delete(f);
        }
      });
    },

    clearMarkers() {
      this.markedFiles.forEach((f) => { try { f.session.clearAnnotations(); } catch (_) {} });
      this.markedFiles.clear();
    },
  };

  /** Parses clang output (same format as the server) for the Run command. */
  function parseCompilerOutput(text, mainName) {
    const out = [];
    const re = /^(.*?\.(?:cpp|cc|cxx|c|h|hpp|hh|inl)):(\d+):(?:(\d+):)?\s*(fatal error|error|warning):\s*(.*)$/;
    String(text || '').split('\n').forEach((line) => {
      const m = re.exec(line.trim());
      if (m) out.push({ file: m[1].replace(/^.*\//, '') || mainName, line: +m[2], column: +(m[3] || 1), severity: m[4] === 'warning' ? 'warning' : 'error', message: m[5] });
    });
    return out;
  }
