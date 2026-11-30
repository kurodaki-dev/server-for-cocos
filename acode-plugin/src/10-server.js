  // ================================================================ SERVER API
  class ServerError extends Error {
    constructor(message, status, offline) {
      super(message);
      this.status = status || 0;
      this.offline = !!offline;
    }
  }

  const Server = {
    online: false,
    info: null,

    base() { return `http://127.0.0.1:${Settings.get('port') || 8787}`; },

    async call(path, opts = {}) {
      const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
      const timer = setTimeout(() => ctrl && ctrl.abort(), opts.timeout || 15000);
      let res;
      try {
        res = await fetch(this.base() + path, {
          method: opts.method || (opts.body ? 'POST' : 'GET'),
          headers: opts.body ? { 'Content-Type': 'application/json; charset=utf-8' } : {},
          body: opts.body ? JSON.stringify(opts.body) : undefined,
          signal: ctrl ? ctrl.signal : undefined,
          cache: 'no-store',
        });
      } catch (e) {
        clearTimeout(timer);
        this.setOnline(false);
        if (e && e.name === 'AbortError') throw new ServerError('The build server did not answer in time.', 0, true);
        throw new ServerError('Server for Cocos is not running.', 0, true);
      }
      clearTimeout(timer);
      this.setOnline(true);
      const text = await res.text();
      let data;
      try { data = text ? JSON.parse(text) : {}; } catch (_) { data = { error: text }; }
      if (!res.ok) throw new ServerError(data.error || `HTTP ${res.status}`, res.status);
      return data;
    },

    setOnline(v) {
      if (this.online !== v) { this.online = v; bus.emit('server', v); }
    },

    async status() {
      const s = await this.call('/api/status', { timeout: 4000 });
      this.info = s;
      bus.emit('status', s);
      return s;
    },

    run(files, stdin) {
      return this.call('/api/run', { body: { files, stdin: stdin || '', std: Settings.get('cppStandard') }, timeout: 90000 });
    },
    build(payload) { return this.call('/api/build', { body: payload, timeout: 180000 }); },
    job(id, since) { return this.call(`/api/jobs/${id}?since=${since || 0}`); },
    jobs() { return this.call('/api/jobs'); },
    cancel(id) { return this.call(`/api/jobs/${id}/cancel`, { method: 'POST', body: {} }); },

    /** Makes sure the server app is reachable; offers to start / install it. */
    async ensure() {
      try { return await this.status(); } catch (e) { if (!e.offline) throw e; }
      if (Settings.get('autoStartServer')) {
        openExternal('sfc://start');
        for (let i = 0; i < 12; i++) {
          await sleep(1000);
          try { return await this.status(); } catch (_) { /* keep waiting */ }
        }
      }
      const choice = await selectBox('Build server offline', [
        ['start', 'Start Server for Cocos'],
        ['download', 'Download Server for Cocos (free)'],
        ['help', 'Help'],
      ]);
      if (choice === 'start') {
        openExternal('sfc://start');
        for (let i = 0; i < 15; i++) {
          await sleep(1000);
          try { return await this.status(); } catch (_) {}
        }
        throw new ServerError('Server for Cocos did not start. Open the app once and press Start.', 0, true);
      }
      if (choice === 'download') openExternal(SERVER_RELEASES);
      if (choice === 'help') Docs.open('setup');
      throw new ServerError('Server for Cocos is not running.', 0, true);
    },

    /** Server reachable AND on-device compiler installed. */
    async ensureReady() {
      let s = await this.ensure();
      if (s.toolchain && s.toolchain.state === 'ready') return s;
      const l = loader('Preparing the compiler', 'First launch: unpacking clang + Cocos2d-x (once)...');
      try {
        if (!s.toolchain || s.toolchain.state === 'missing') await this.call('/api/toolchain/install', { body: {} });
        for (let i = 0; i < 900; i++) {
          await sleep(1000);
          s = await this.status();
          const t = s.toolchain || {};
          if (t.state === 'ready') return s;
          if (t.state === 'error') throw new ServerError('Compiler setup failed: ' + (t.error || 'unknown error'));
          l.set(`${t.stage || 'Unpacking'} ${Math.round((t.progress || 0) * 100)}%`);
        }
        throw new ServerError('Compiler setup is taking too long. Open Server for Cocos to check.');
      } finally { l.close(); }
    },
  };
