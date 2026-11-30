  // ================================================================ SIDEBAR
  const Sidebar = {
    root: null, timer: null, project: null, recent: [],

    install(iconUrl) {
      this.iconUrl = iconUrl || ICON_DATA_URL;
      try { acode.addIcon(ICON_CLASS, this.iconUrl); } catch (_) {}
      const apps = req('sidebarApps');
      if (!apps) return;
      apps.add(ICON_CLASS, PLUGIN_ID, 'Cocos2d-x', (el) => { this.root = el; this.render(); }, false, () => this.refresh());
      this.unsub = [
        bus.on('server', () => this.render()),
        bus.on('status', () => this.renderStatus()),
        bus.on('job', (j) => { this.renderJob(); if (j && j.finished) this.loadRecent(); }),
        bus.on('settings', () => this.render()),
      ];
    },

    uninstall() {
      try { const apps = req('sidebarApps'); if (apps) apps.remove(PLUGIN_ID); } catch (_) {}
      (this.unsub || []).forEach((u) => u());
      clearInterval(this.timer);
    },

    async refresh() {
      try { await Server.status(); } catch (_) { /* offline */ }
      try { this.project = await Project.find(); } catch (_) { this.project = null; }
      await this.loadRecent();
      this.render();
      clearInterval(this.timer);
      this.timer = setInterval(() => {
        if (!this.root || !this.root.isConnected) return clearInterval(this.timer);
        Server.status().catch(() => {});
      }, 5000);
    },

    async loadRecent() {
      if (!Server.online) return;
      try { this.recent = (await Server.jobs()).jobs.slice(0, 4); this.renderRecent(); } catch (_) {}
    },

    btn(label, ic, fn, cls) {
      return $('button', { className: 'ccx-side-btn' + (cls ? ' ' + cls : ''), onclick: () => Promise.resolve(fn()).catch((e) => toast(e.message)) },
        icon(ic), $('span', {}, label));
    },

    render() {
      if (!this.root) return;
      this.root.innerHTML = '';
      this.root.classList.add('ccx-side');
      const type = Settings.get('buildType');
      this.root.append(
        $('div', { className: 'ccx-side-head' },
          $('img', { className: 'ccx-side-logo', src: this.iconUrl || ICON_DATA_URL, alt: '' }),
          $('div', {}, $('div', { className: 'ccx-side-title' }, 'Cocos2d-x Studio'), $('div', { className: 'ccx-side-sub' }, `v${VERSION} · Cocos2d-x 4.0`))),
        this.statusBox = $('div'),
        this.projectBox = $('div'),
        $('div', { className: 'ccx-group-title' }, 'Build'),
        this.btn('Build & install APK', 'play_arrow', () => Builder.buildProject(), 'primary'),
        $('div', { className: 'ccx-seg' },
          ['release', 'debug'].map((t) => $('button', { className: t === type ? 'active' : '', onclick: () => Settings.set('buildType', t) }, t))),
        this.btn('Run C++ file', 'bolt', () => Builder.runActive(false)),
        this.btn('Run with input', 'keyboard', () => Builder.runActive(true)),
        this.jobBox = $('div'),
        $('div', { className: 'ccx-group-title' }, 'Project'),
        this.btn('New project', 'create_new_folder', () => Commands.newProject()),
        this.btn('New class', 'data_object', () => Commands.newClass()),
        this.btn('Add image or sound', 'add_photo_alternate', () => Commands.addAsset()),
        this.btn('Insert snippet', 'code', () => Commands.insertSnippet()),
        this.btn('Project settings', 'tune', () => Commands.projectSettings()),
        $('div', { className: 'ccx-group-title' }, 'Recent builds'),
        this.recentBox = $('div'),
        $('div', { className: 'ccx-group-title' }, 'Tools'),
        this.btn('Output panel', 'terminal', () => Panel.toggle()),
        this.btn('Build history', 'history', () => Builder.history()),
        this.btn('Documentation', 'menu_book', () => Docs.open()),
        this.btn('Open Server for Cocos', 'open_in_new', () => Commands.openServerApp()));
      this.renderStatus();
      this.renderProject();
      this.renderJob();
      this.renderRecent();
    },

    renderStatus() {
      if (!this.statusBox) return;
      const s = Server.info;
      const online = Server.online && s;
      const tc = (s && s.toolchain) || {};
      const ready = online && tc.state === 'ready';
      const text = !online ? 'Build server offline'
        : ready ? 'Ready to build'
          : tc.state === 'installing' ? `Preparing compiler ${Math.round((tc.progress || 0) * 100)}%`
            : tc.state === 'unsupported' ? 'This device is not ARM64' : 'Compiler not installed yet';
      this.statusBox.innerHTML = '';
      this.statusBox.append($('div', { className: 'ccx-card' },
        $('div', { className: 'ccx-row' },
          icon(ready ? 'check_circle' : online ? 'progress_activity' : 'cancel', ready ? 'ccx-ok' : online ? 'ccx-warn' : 'ccx-err'),
          $('span', { className: 'ccx-grow' }, text)),
        online ? $('div', { className: 'ccx-muted' }, `Server for Cocos ${s.version} · on-device clang`) : null,
        online && tc.state === 'installing' ? $('div', { className: 'ccx-progress' }, $('div', { style: { width: Math.round((tc.progress || 0) * 100) + '%' } })) : null,
        online ? null : $('div', { className: 'ccx-row-btns' },
          this.btn('Start', 'power_settings_new', () => Commands.startServer()),
          this.btn('Get the app', 'download', () => openExternal(SERVER_APK)))));
    },

    renderProject() {
      if (!this.projectBox) return;
      this.projectBox.innerHTML = '';
      const p = this.project;
      if (!p) return;
      const c = p.config;
      this.projectBox.append($('div', { className: 'ccx-card' },
        $('div', { className: 'ccx-row' }, icon('folder_open'), $('b', { className: 'ccx-grow' }, p.name)),
        $('div', { className: 'ccx-muted' }, `${c.package || '?'} · v${c.versionName || '1.0'} (${c.versionCode || 1}) · ${c.orientation || 'landscape'}`)));
    },

    renderJob() {
      if (!this.jobBox) return;
      const j = Builder.current;
      this.jobBox.innerHTML = '';
      if (!j || (j.finished && j.state !== 'success' && j.state !== 'failed')) return;
      const pct = Math.round((j.progress || 0) * 100);
      const ic = j.state === 'success' ? 'check_circle' : j.state === 'failed' ? 'error' : 'progress_activity';
      this.jobBox.append(
        $('div', { className: 'ccx-card' },
          $('div', { className: 'ccx-row' }, icon(ic, j.state === 'success' ? 'ccx-ok' : j.state === 'failed' ? 'ccx-err' : 'ccx-spin'),
            $('b', { className: 'ccx-grow' }, j.appName), $('span', { className: `ccx-pill ${j.state}` }, j.state)),
          $('div', { className: 'ccx-muted' }, j.error || j.stage || ''),
          j.finished ? null : $('div', { className: 'ccx-progress' }, $('div', { style: { width: pct + '%' } })),
          $('div', { className: 'ccx-row-btns' },
            j.finished ? null : this.btn('Cancel', 'stop', () => Builder.cancel()),
            j.apkReady ? this.btn('Install', 'download', () => Builder.install(j), 'primary') : null,
            j.apkReady ? this.btn('Launch', 'rocket_launch', () => Builder.launch(j)) : null,
            j.state === 'failed' ? this.btn('Problems', 'bug_report', () => Panel.open('problems')) : null,
            this.btn('Log', 'terminal', () => Panel.open('build')))));
    },

    renderRecent() {
      if (!this.recentBox) return;
      this.recentBox.innerHTML = '';
      if (!this.recent.length) { this.recentBox.append($('div', { className: 'ccx-muted ccx-pad' }, 'No builds yet')); return; }
      this.recent.forEach((j) => {
        const ok = j.state === 'success';
        this.recentBox.append($('div', { className: 'ccx-recent' },
          icon(ok ? 'check_circle' : j.state === 'failed' ? 'error' : 'schedule', ok ? 'ccx-ok' : j.state === 'failed' ? 'ccx-err' : ''),
          $('div', { className: 'ccx-grow' }, $('div', {}, j.appName),
            $('div', { className: 'ccx-muted' }, `${j.buildType} · ${new Date(j.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}`)),
          ok ? $('button', { className: 'ccx-icon-btn', title: 'Install', onclick: () => Builder.install(j) }, icon('download')) : null,
          ok ? $('button', { className: 'ccx-icon-btn', title: 'Launch', onclick: () => Builder.launch(j) }, icon('rocket_launch')) : null));
      });
    },
  };
