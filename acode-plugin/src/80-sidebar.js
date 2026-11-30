  // ================================================================ SIDEBAR
  const Sidebar = {
    root: null, timer: null,

    install(iconUrl) {
      try { acode.addIcon(ICON_CLASS, iconUrl); } catch (_) {}
      const apps = req('sidebarApps');
      if (!apps) return;
      apps.add(ICON_CLASS, PLUGIN_ID, 'Cocos2d-x', (el) => { this.root = el; this.render(); }, false, () => this.refresh());
      this.unsub = [bus.on('server', () => this.render()), bus.on('status', () => this.render()), bus.on('job', () => this.renderJob())];
    },

    uninstall() {
      try { const apps = req('sidebarApps'); if (apps) apps.remove(PLUGIN_ID); } catch (_) {}
      (this.unsub || []).forEach((u) => u());
      clearInterval(this.timer);
    },

    async refresh() {
      try { await Server.status(); } catch (_) { this.render(); }
      clearInterval(this.timer);
      this.timer = setInterval(() => {
        if (!this.root || !this.root.isConnected) return clearInterval(this.timer);
        Server.status().catch(() => {});
      }, 5000);
    },

    btn(label, icon, fn, cls) {
      return $('button', { className: 'ccx-side-btn' + (cls ? ' ' + cls : ''), onclick: () => Promise.resolve(fn()).catch((e) => toast(e.message)) },
        $('span', { className: 'ccx-side-ico' }, icon), label);
    },

    render() {
      if (!this.root) return;
      const s = Server.info;
      const online = Server.online && s;
      const tc = (s && s.toolchain) || {};
      this.root.innerHTML = '';
      this.root.classList.add('ccx-side');
      this.root.append(
        $('div', { className: 'ccx-side-head' },
          $('div', { className: 'ccx-side-title' }, 'Cocos2d-x Studio'),
          $('div', { className: 'ccx-side-sub' }, `v${VERSION} · engine 4.0`)),
        $('div', { className: 'ccx-card' },
          $('div', { className: 'ccx-row' },
            $('span', { className: 'ccx-dot ' + (online ? (tc.state === 'ready' ? 'ok' : 'warn') : 'bad') }),
            $('span', {}, online
              ? (tc.state === 'ready' ? 'Build server ready' : tc.state === 'installing' ? `Preparing compiler ${Math.round((tc.progress || 0) * 100)}%` : 'Compiler not installed yet')
              : 'Build server offline')),
          online ? $('div', { className: 'ccx-muted' }, `Server for Cocos ${s.version} · ${s.engine || ''}`) : null,
          online ? null : $('div', { className: 'ccx-row-btns' },
            this.btn('Start server', '⏻', () => Commands.startServer()),
            this.btn('Get the app', '⬇', () => openExternal(SERVER_RELEASES)))),
        $('div', { className: 'ccx-group-title' }, 'Build'),
        this.btn('Build & Install APK', '▶', () => Builder.buildProject(), 'primary'),
        this.btn('Run C++ file', '⚡', () => Builder.runActive(false)),
        this.btn('Run with input…', '⌨', () => Builder.runActive(true)),
        this.jobBox = $('div', { className: 'ccx-job' }),
        $('div', { className: 'ccx-group-title' }, 'Project'),
        this.btn('New project', '✚', () => Commands.newProject()),
        this.btn('New class', '◇', () => Commands.newClass()),
        this.btn('Insert snippet', '❮❯', () => Commands.insertSnippet()),
        this.btn('Project settings', '⚙', () => Commands.projectSettings()),
        $('div', { className: 'ccx-group-title' }, 'Tools'),
        this.btn('Output panel', '▤', () => Panel.toggle()),
        this.btn('Build history', '⟲', () => Builder.history()),
        this.btn('Documentation', '?', () => Docs.open()),
        this.btn('Open Server for Cocos', '⌂', () => Commands.openServerApp()));
      this.renderJob();
    },

    renderJob() {
      if (!this.jobBox) return;
      const j = Builder.current;
      this.jobBox.innerHTML = '';
      if (!j) return;
      const pct = Math.round((j.progress || 0) * 100);
      this.jobBox.append(
        $('div', { className: 'ccx-card' },
          $('div', { className: 'ccx-row' }, $('b', {}, j.appName), $('span', { className: `ccx-pill ${j.state}` }, j.state)),
          $('div', { className: 'ccx-muted' }, j.stage || ''),
          j.finished ? null : $('div', { className: 'ccx-progress' }, $('div', { style: { width: pct + '%' } })),
          $('div', { className: 'ccx-row-btns' },
            j.finished ? null : this.btn('Cancel', '■', () => Builder.cancel()),
            j.apkReady ? this.btn('Install', '⬇', () => Builder.install(j), 'primary') : null,
            j.apkReady ? this.btn('Launch', '▶', () => Builder.launch(j)) : null,
            this.btn('Log', '▤', () => Panel.open('build')))));
    },
  };
