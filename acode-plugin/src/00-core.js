/* Cocos2d-x Studio for Acode
 * Write, run and build Cocos2d-x C++ games from Acode, with zero setup.
 * Build back-end: "Server for Cocos" (https://github.com/kurodaki-dev/server-for-cocos)
 * (c) Kurodaki - all rights reserved.
 */
(function () {
  'use strict';

  const PLUGIN_ID = 'acode.cocos2dx.studio';
  const VERSION = '1.0.0';
  const SERVER_RELEASES = 'https://github.com/kurodaki-dev/server-for-cocos/releases/latest';
  const SERVER_APK = 'https://github.com/kurodaki-dev/server-for-cocos/releases/latest/download/ServerForCocos.apk';
  const ICON_CLASS = 'cocos2dx-studio-icon';

  const DEFAULT_SETTINGS = {
    port: 8787,
    autoInstall: true,
    autoStartServer: true,
    buildType: 'release',
    cppStandard: 'c++17',
    showMarkers: true,
    saveBeforeBuild: true,
    pollInterval: 2000,
  };

  // ---------------------------------------------------------------- helpers
  const $ = (tag, props = {}, ...children) => {
    const el = document.createElement(tag);
    for (const [k, v] of Object.entries(props || {})) {
      if (v == null || v === false) continue;
      if (k === 'className') el.className = v;
      else if (k === 'html') el.innerHTML = v;
      else if (k === 'text') el.textContent = v;
      else if (k === 'style' && typeof v === 'object') Object.assign(el.style, v);
      else if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2).toLowerCase(), v);
      else el.setAttribute(k, v === true ? '' : v);
    }
    for (const c of children.flat()) {
      if (c == null || c === false) continue;
      el.append(c instanceof Node ? c : document.createTextNode(String(c)));
    }
    return el;
  };

  const esc = (s) => String(s == null ? '' : s)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

  const fmtDuration = (ms) => {
    const s = Math.max(0, Math.round(ms / 1000));
    return s >= 60 ? `${Math.floor(s / 60)}m ${s % 60}s` : `${s}s`;
  };

  const fmtSize = (b) => (b > 1048576 ? (b / 1048576).toFixed(1) + ' MB' : Math.max(1, Math.round(b / 1024)) + ' KB');

  function toast(msg, ms) {
    try {
      if (window.toast) return window.toast(msg, ms || 3000);
      const t = acode.require('toast');
      if (t) return t(msg, ms || 3000);
    } catch (_) { /* ignore */ }
    console.log('[cocos2dx]', msg);
  }

  function req(name) {
    try { return acode.require(name); } catch (_) { return null; }
  }

  async function alertBox(title, message) {
    try { return await acode.alert(title, message); } catch (_) { const a = req('alert'); if (a) return a(title, message); }
  }

  async function confirmBox(title, message) {
    try { return await acode.confirm(title, message); } catch (_) { const c = req('confirm'); return c ? c(title, message) : window.confirm(message); }
  }

  async function promptBox(message, def, type, opts) {
    try { return await acode.prompt(message, def || '', type || 'text', opts || {}); } catch (_) {
      const p = req('prompt'); return p ? p(message, def || '', type || 'text', opts || {}) : window.prompt(message, def || '');
    }
  }

  async function selectBox(title, items, opts) {
    try { return await acode.select(title, items, opts || {}); } catch (_) {
      const s = req('select'); return s ? s(title, items, opts || {}) : null;
    }
  }

  function loader(title, message) {
    try {
      const l = acode.loader(title, message, { timeout: 0 });
      return { set: (m) => { try { l.setMessage(m); } catch (_) {} }, close: () => { try { l.destroy(); } catch (_) {} } };
    } catch (_) {
      return { set() {}, close() {} };
    }
  }

  function openExternal(url) {
    try {
      if (window.system && typeof system.openInBrowser === 'function') return system.openInBrowser(url);
    } catch (_) { /* fall through */ }
    try { window.open(url, '_system'); } catch (_) { location.href = url; }
  }

  // ArrayBuffer -> base64 (chunked, safe for big files)
  function bufferToBase64(buf) {
    const bytes = buf instanceof Uint8Array ? buf : new Uint8Array(buf);
    let bin = '';
    const chunk = 0x8000;
    for (let i = 0; i < bytes.length; i += chunk) bin += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
    return btoa(bin);
  }

  function textToBase64(text) {
    return bufferToBase64(new TextEncoder().encode(text));
  }

  // tiny event bus
  const bus = {
    map: {},
    on(e, f) { (this.map[e] = this.map[e] || []).push(f); return () => this.off(e, f); },
    off(e, f) { this.map[e] = (this.map[e] || []).filter((x) => x !== f); },
    emit(e, d) { (this.map[e] || []).slice().forEach((f) => { try { f(d); } catch (err) { console.error(err); } }); },
  };

  // ---------------------------------------------------------------- settings
  const Settings = {
    get all() {
      const s = req('settings');
      const stored = (s && s.value && s.value[PLUGIN_ID]) || {};
      return Object.assign({}, DEFAULT_SETTINGS, stored);
    },
    get(k) { return this.all[k]; },
    set(k, v) {
      const s = req('settings');
      if (!s) return;
      s.value[PLUGIN_ID] = Object.assign({}, this.all, { [k]: v });
      try { s.update(false); } catch (_) { try { s.update(); } catch (__) {} }
      bus.emit('settings', { key: k, value: v });
    },
  };
