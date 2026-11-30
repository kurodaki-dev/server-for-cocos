// Runs the built plugin inside jsdom with a fake Acode API + fake server, and exercises every main flow.
// Usage: node test/plugin.test.js   (needs `npm i jsdom`)
const fs = require('fs');
const path = require('path');
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const assert = require('assert');

const main = fs.readFileSync(path.join(__dirname, '../dist/plugin/main.js'), 'utf8');
const dom = new JSDOM('<!doctype html><html><head></head><body></body></html>', { runScripts: 'outside-only', url: 'https://localhost/' });
const w = dom.window;

// ---------------------------------------------------------------- fake file system (url -> content)
const files = new Map();
const dirs = new Set(['file:///sdcard/Projects']);
const norm = (u) => u.replace(/\/+$/, '');
const fsOp = (url) => ({
  async exists() { url = norm(url); return files.has(url) || dirs.has(url); },
  async readFile(enc) {
    const v = files.get(norm(url)); if (v == null) throw new Error('ENOENT ' + url);
    return enc ? v : new TextEncoder().encode(v).buffer;
  },
  async writeFile(c) { files.set(norm(url), c); },
  async createFile(name, c) { const u = norm(url) + '/' + name; files.set(u, c || ''); return u; },
  async createDirectory(name) { const u = norm(url) + '/' + name; dirs.add(u); return u; },
  async lsDir() {
    const base = norm(url) + '/'; const out = new Map();
    for (const k of [...files.keys(), ...dirs]) {
      if (!k.startsWith(base)) continue;
      const rest = k.slice(base.length); const name = rest.split('/')[0];
      const isDir = rest.includes('/') || dirs.has(base + name);
      out.set(name, { name, url: base + name, isDirectory: isDir, isFile: !isDir });
    }
    return [...out.values()];
  },
});
const Url = {
  join: (a, ...b) => [norm(a), ...b].join('/'),
  dirname: (u) => norm(u).replace(/\/[^/]*$/, ''),
  basename: (u) => norm(u).split('/').pop(),
};

// ---------------------------------------------------------------- fake Acode
const log = { toasts: [], alerts: [], opened: [], external: [], commands: {}, annotations: [] };
const answers = []; // queue of answers for prompt/select/confirm
const next = (title) => { if (!answers.length) throw new Error('no scripted answer for: ' + title); return answers.shift(); };
const session = (text) => ({ v: text, getValue() { return this.v; }, setAnnotations(a) { log.annotations = a; }, clearAnnotations() { log.annotations = []; }, getMode: () => ({ $id: 'ace/mode/c_cpp' }) });
let initFn, settingsObj;
const editor = {
  completers: [],
  commands: { addCommand(c) { log.commands[c.name] = c; }, removeCommand(n) { delete log.commands[n]; } },
  gotoLine(l, c) { log.goto = [l, c]; }, focus() {}, insert(t) { log.inserted = t; },
};
const settingsStore = { value: {}, update() {} };
w.editorManager = { editor, files: [], activeFile: null, on() {}, off() {}, switchFile() {} };
w.addedFolder = [{ url: 'file:///sdcard/Projects', title: 'Projects' }];
w.toast = (m) => log.toasts.push(m);
w.system = { openInBrowser: (u) => log.external.push(u) };
w.ace = { require: (m) => m === 'ace/snippets' ? { snippetManager: { parseSnippetFile: (t) => t.split('snippet ').length, register() {}, unregister() {}, insertSnippet(ed, s) { log.snippet = s; } } } : {} };
function EditorFile(name, o) { log.opened.push(o.uri); }
const pageEl = w.document.createElement('div');
pageEl.show = () => { log.pageShown = true; }; pageEl.settitle = () => {};
w.acode = {
  setPluginInit(id, fn, s) { initFn = fn; settingsObj = s; assert.strictEqual(id, 'acode.cocos2dx.studio'); },
  setPluginUnmount() {},
  addIcon() {},
  require(n) {
    return { fsOperation: fsOp, fs: fsOp, Url, settings: settingsStore, editorFile: EditorFile, page: () => pageEl,
      sidebarApps: { add(icon, id, title, init) { const el = w.document.createElement('div'); w.document.body.append(el); init(el); log.sidebar = el; }, remove() {} },
      openFolder: (u) => log.opened.push('folder:' + u) }[n];
  },
  alert: async (t, m) => { log.alerts.push(t + ': ' + m); },
  confirm: async (t) => next(t),
  prompt: async (m) => next(m),
  select: async (t) => next(t),
  loader: () => ({ setMessage() {}, destroy() {} }),
  fileBrowser: async (mode) => mode === 'file' ? { url: 'file:///sdcard/Download/hero.png', name: 'hero.png' } : { url: 'file:///sdcard/Projects' },
};

// ---------------------------------------------------------------- fake server
const server = { toolchain: 'ready', jobPolls: 0, builds: [], runs: [] };
w.fetch = async (url, opts = {}) => {
  const u = new URL(url); const body = opts.body ? JSON.parse(opts.body) : null;
  const json = (o, status = 200) => ({ ok: status < 400, status, text: async () => JSON.stringify(o) });
  if (u.pathname === '/api/status') return json({ ok: true, version: '1.0.9', engine: 'cocos2d-x 4.0', toolchain: { state: server.toolchain, progress: 1 } });
  if (u.pathname === '/api/run') {
    server.runs.push(body);
    return json({ ok: false, exitCode: 1, stdout: '', stderr: '', compilerOutput: 'main.cpp:3:5: error: use of undeclared identifier \'x\'', problems: [], backend: 'local/clang', timeMs: 900 });
  }
  if (u.pathname === '/api/build') { server.builds.push(body); return json({ id: 'job1', appName: body.cocos.name, state: 'queued', finished: false }); }
  if (u.pathname === '/api/jobs/job1') {
    server.jobPolls++;
    if (server.jobPolls < 2) return json({ id: 'job1', appName: 'Space Tap', state: 'building', stage: 'Compiling', progress: 0.5, finished: false, log: ['Compiling GameScene.cpp'], logSize: 1 });
    return json({ id: 'job1', appName: 'Space Tap', package: 'com.me.spacetap', state: 'success', stage: 'APK ready', progress: 1, finished: true, apkReady: true, apkSize: 4200000, durationMs: 42000, problems: [], log: ['✔ APK ready'], logSize: 2 });
  }
  return json({ error: 'not found ' + u.pathname }, 404);
};

w.eval(main);
(async () => {
  assert(initFn, 'plugin registered');
  assert(settingsObj.list.length >= 6, 'settings list');
  await initFn('https://localhost/plugins/acode.cocos2dx.studio/', pageEl, {});
  assert(w.document.getElementById('cocos2dx-studio-style'), 'css injected');
  assert(Object.keys(log.commands).length >= 16, 'commands registered: ' + Object.keys(log.commands).length);
  assert(editor.completers.length === 1, 'completer installed');
  assert(log.sidebar.textContent.includes('Build & install APK'), 'sidebar rendered');

  // completions
  const got = await new Promise((r) => editor.completers[0].getCompletions(editor, session(''), {}, 'createWithSys', (e, l) => r(l)));
  assert(got.some((c) => c.caption.includes('Label::createWithSystemFont')), 'autocomplete works');

  // ---- new project (Tap Game)
  answers.push('Space Tap', 'com.me.spacetap', 'clicker', 'landscape', 'file:///sdcard/Projects');
  log.commands['cocos2dx:new-project'].exec();
  await new Promise((r) => setTimeout(r, 300));
  const root = 'file:///sdcard/Projects/SpaceTap';
  for (const f of ['cocos.json', 'Classes/AppDelegate.cpp', 'Classes/AppDelegate.h', 'Classes/GameScene.cpp', 'Classes/GameScene.h', 'Resources/README.txt'])
    assert(files.has(root + '/' + f), 'created ' + f);
  const cfg = JSON.parse(files.get(root + '/cocos.json'));
  assert.strictEqual(cfg.package, 'com.me.spacetap');
  assert(files.get(root + '/Classes/AppDelegate.cpp').includes('GameScene::createScene()'), 'AppDelegate uses template scene');
  assert(files.get(root + '/Classes/AppDelegate.cpp').includes('#include "GameScene.h"'));

  // ---- build: active file inside the project
  w.editorManager.activeFile = { name: 'GameScene.cpp', uri: root + '/Classes/GameScene.cpp', session: session(files.get(root + '/Classes/GameScene.cpp')) };
  log.commands['cocos2dx:build'].exec();
  await new Promise((r) => setTimeout(r, 5500));
  assert.strictEqual(server.builds.length, 1, 'build sent');
  const paths = server.builds[0].files.map((f) => f.path).sort();
  assert(paths.includes('Classes/GameScene.cpp') && paths.includes('Resources/README.txt'), 'files collected: ' + paths);
  assert(!paths.includes('cocos.json'), 'cocos.json sent separately');
  assert.strictEqual(Buffer.from(server.builds[0].files.find((f) => f.path === 'Classes/GameScene.h').data, 'base64').toString(), files.get(root + '/Classes/GameScene.h'));
  assert(log.external.includes('sfc://install/job1'), 'install opened: ' + log.external);

  // ---- run console program with an error -> problems + markers
  files.set('file:///sdcard/Projects/algo/main.cpp', '');
  files.set('file:///sdcard/Projects/algo/util.h', 'int twice(int);');
  files.set('file:///sdcard/Projects/algo/util.cpp', '#include "util.h"\nint twice(int a){return 2*a;}');
  const runFile = { name: 'main.cpp', uri: 'file:///sdcard/Projects/algo/main.cpp', session: session('#include "util.h"\nint main(){\n    x = twice(2);\n}') };
  w.editorManager.activeFile = runFile; w.editorManager.files = [runFile];
  log.commands['cocos2dx:run'].exec();
  await new Promise((r) => setTimeout(r, 300));
  assert.deepStrictEqual(server.runs[0].files.map((f) => f.name), ['main.cpp', 'util.h', 'util.cpp'], 'local includes gathered');
  const probs = w.__cocos2dxStudio.Panel.problems;
  assert(probs.length === 1 && probs[0].line === 3, 'problem parsed');
  assert(log.annotations.length === 1 && log.annotations[0].row === 2, 'editor marker set');

  // ---- class generator
  answers.push('node', 'Player', 'entities');
  w.editorManager.activeFile = { name: 'GameScene.cpp', uri: root + '/Classes/GameScene.cpp', session: session('') };
  log.commands['cocos2dx:new-class'].exec();
  await new Promise((r) => setTimeout(r, 200));
  assert(files.get(root + '/Classes/entities/Player.h').includes('class Player : public cocos2d::Node'), 'class generated');

  // ---- version bump
  log.commands['cocos2dx:bump-version'].exec();
  await new Promise((r) => setTimeout(r, 100));
  const cfg2 = JSON.parse(files.get(root + '/cocos.json'));
  assert(cfg2.versionCode === 2 && cfg2.versionName === '1.1', 'version bumped: ' + cfg2.versionName + ' ' + cfg2.versionCode);

  // ---- add asset
  files.set('file:///sdcard/Download/hero.png', 'PNGDATA');
  answers.push('images', true);
  log.commands['cocos2dx:add-asset'].exec();
  await new Promise((r) => setTimeout(r, 150));
  assert(files.has(root + '/Resources/images/hero.png'), 'asset copied');
  assert.strictEqual(log.inserted, 'Sprite::create("images/hero.png")');

  // ---- Material icons, no emoji
  assert(log.sidebar.querySelectorAll('svg.ccx-mi').length > 12, 'material icons in sidebar');
  assert(!/[\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}]/u.test(main), 'no emoji in plugin');

  // ---- docs
  log.commands['cocos2dx:docs'].exec();
  assert(log.pageShown && pageEl.textContent.includes('Cocos2d-x crash course'), 'docs shown');

  // ---- snippet
  answers.push('cctouch');
  log.commands['cocos2dx:snippet'].exec();
  await new Promise((r) => setTimeout(r, 50));
  assert(log.snippet && log.snippet.includes('EventListenerTouchOneByOne'), 'snippet inserted');

  // every template generates consistent files
  for (const t of Object.keys(w.__cocos2dxStudio.TEMPLATES)) {
    const { files: f, open } = w.__cocos2dxStudio.projectFiles({ name: 'T', package: 'com.a.b', template: t, orientation: 'portrait' });
    assert(f[open], `template ${t} opens an existing file`);
    assert(f['Classes/AppDelegate.cpp'].includes('540, 960'), 'portrait resolution');
  }
  console.log('ALL PLUGIN TESTS PASSED');
  process.exit(0);
})().catch((e) => { console.error('TEST FAILED:', e); process.exit(1); });
