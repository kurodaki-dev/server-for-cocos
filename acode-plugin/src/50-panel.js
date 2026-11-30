  // ================================================================ OUTPUT PANEL
  const Panel = {
    el: null, body: {}, tab: 'output', problems: [], projectRoot: null, markedFiles: new Set(),

    mount() {
      if (this.el) return;
      const tabs = ['output', 'problems', 'build'].map((t) =>
        $('button', { className: 'ccx-tab', 'data-tab': t, onclick: () => this.show(t) },
          t === 'output' ? 'Output' : t === 'problems' ? 'Problems' : 'Build',
          t === 'problems' ? $('span', { className: 'ccx-badge', id: 'ccx-problem-count' }) : null));
      this.el = $('div', { className: 'ccx-panel ccx-hidden' },
        $('div', { className: 'ccx-panel-head' },
          $('div', { className: 'ccx-tabs' }, tabs),
          $('div', { className: 'ccx-panel-actions' },
            $('button', { className: 'ccx-icon-btn', title: 'Clear', onclick: () => this.clear() }, '⌫'),
            $('button', { className: 'ccx-icon-btn', title: 'Bigger', onclick: () => this.el.classList.toggle('ccx-tall') }, '⇕'),
            $('button', { className: 'ccx-icon-btn', title: 'Close', onclick: () => this.hide() }, '✕'))),
        this.body.output = $('div', { className: 'ccx-panel-body ccx-mono' }),
        this.body.problems = $('div', { className: 'ccx-panel-body' }),
        this.body.build = $('div', { className: 'ccx-panel-body ccx-mono' }));
      document.body.append(this.el);
      this.show('output', false);
    },

    unmount() { if (this.el) this.el.remove(); this.el = null; this.clearMarkers(); },

    open(tab) { this.mount(); this.el.classList.remove('ccx-hidden'); if (tab) this.show(tab); },
    hide() { if (this.el) this.el.classList.add('ccx-hidden'); },
    toggle() { this.mount(); this.el.classList.toggle('ccx-hidden'); },

    show(tab, reveal = true) {
      this.mount();
      this.tab = tab;
      this.el.querySelectorAll('.ccx-tab').forEach((b) => b.classList.toggle('active', b.dataset.tab === tab));
      Object.entries(this.body).forEach(([k, el]) => { el.style.display = k === tab ? '' : 'none'; });
      if (reveal) this.el.classList.remove('ccx-hidden');
    },

    clear() { const b = this.body[this.tab]; if (b) b.innerHTML = ''; if (this.tab === 'problems') this.setProblems([], null); },

    write(tab, text, cls) {
      this.mount();
      const box = this.body[tab];
      const line = $('div', { className: cls ? 'ccx-line ' + cls : 'ccx-line' }, text);
      box.append(line);
      while (box.childNodes.length > 3000) box.removeChild(box.firstChild);
      box.scrollTop = box.scrollHeight;
      return line;
    },

    writeBlock(tab, text, cls) {
      String(text || '').replace(/\r/g, '').split('\n').forEach((l) => this.write(tab, l, cls));
    },

    // --------------------------------------------------- problems
    setProblems(list, root) {
      this.mount();
      this.problems = list || [];
      this.projectRoot = root;
      const count = this.problems.filter((p) => p.severity !== 'warning').length;
      const badge = this.el.querySelector('#ccx-problem-count');
      badge.textContent = this.problems.length ? String(this.problems.length) : '';
      badge.classList.toggle('ccx-badge-err', count > 0);
      const box = this.body.problems;
      box.innerHTML = '';
      if (!this.problems.length) box.append($('div', { className: 'ccx-empty' }, 'No problems 🎉'));
      this.problems.forEach((p) => {
        box.append($('div', { className: `ccx-problem ccx-${p.severity === 'warning' ? 'warn' : 'err'}`, onclick: () => this.goTo(p) },
          $('span', { className: 'ccx-problem-sev' }, p.severity === 'warning' ? '⚠' : '✖'),
          $('span', { className: 'ccx-problem-msg' }, p.message),
          p.file ? $('span', { className: 'ccx-problem-loc' }, `${p.file}:${p.line}${p.column ? ':' + p.column : ''}`) : null));
      });
      this.applyMarkers();
    },

    async goTo(p) {
      if (!p.file) return;
      try {
        let uri = null;
        const open = (editorManager.files || []).find((f) => f.uri && (f.uri.endsWith('/' + p.file) || f.name === p.file.split('/').pop()));
        if (open) { editorManager.switchFile(open.id); }
        else {
          uri = this.projectRoot ? Fs.join(this.projectRoot, p.file) : null;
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
