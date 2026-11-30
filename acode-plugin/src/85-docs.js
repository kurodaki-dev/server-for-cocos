  // ================================================================ DOCUMENTATION
  const code = (s) => `<pre class="ccx-code"><code>${esc(s.trim())}</code></pre>`;

  const DOCS = [
    { id: 'start', icon: 'rocket_launch', title: 'Getting started', html: `
      <p><b>Cocos2d-x Studio</b> turns Acode into a complete Cocos2d-x 4.0 IDE. You write C++ on your phone,
      press <kbd>Ctrl</kbd>+<kbd>Alt</kbd>+<kbd>B</kbd>, and your game is compiled, packaged into an APK and installed — on the phone itself,
      offline, without an Android SDK, NDK, PC or Termux.</p>
      <ol>
        <li>Install <b>Server for Cocos</b> (free) — the companion app that contains the compiler. <a href="#" data-ext="${SERVER_RELEASES}">Download it</a>.</li>
        <li>Open it once. On first launch it unpacks its compiler (clang + Cocos2d-x engine, about a minute).</li>
        <li>In Acode: <b>Command palette → Cocos2d-x: New project</b> (or the Cocos2d-x icon in the sidebar).</li>
        <li>Press <b>Build &amp; Install APK</b>. Accept the Android install prompt. Your game opens.</li>
      </ol>
      <p class="ccx-note">Phones with a 64-bit ARM CPU (arm64-v8a) are supported — that is virtually every phone sold since 2017.</p>` },

    { id: 'setup', icon: 'memory', title: 'The build server', html: `
      <p>Acode runs inside a WebView and cannot execute a compiler. <b>Server for Cocos</b> is a small Android app that does
      it for Acode: it listens only on <code>127.0.0.1:8787</code> (nothing is exposed to your network) and contains:</p>
      <ul><li>clang / lld for ARM64 Android</li><li>Cocos2d-x 4.0 prebuilt for arm64-v8a, its headers and the NDK r21e sysroot</li>
      <li>an APK packager and signer</li></ul>
      <p>The plugin starts the server automatically when needed (setting <i>Auto-start server</i>). If Android kills it in the background,
      disable battery optimisation for Server for Cocos.</p>
      <p>The port can be changed in the app and in this plugin's settings — they must match.</p>` },

    { id: 'project', icon: 'folder_open', title: 'Project structure', html: `
      <p>A folder is a Cocos2d-x project when it contains a <code>cocos.json</code> file. The plugin finds it from the file you are editing
      (walking up the folders) or from the folders opened in Acode.</p>
      ${code(`MyGame/
├── cocos.json          project settings
├── Classes/            your C++ code (.cpp / .h), sub-folders allowed
│   ├── AppDelegate.cpp starts the game, picks the first scene
│   ├── AppDelegate.h
│   └── HelloWorldScene.cpp / .h
├── Resources/          images, sounds, fonts, json… (packaged as assets)
└── icon.png            optional launcher icon (512×512 PNG)`)}
      <p>Every <code>.cpp</code> in <code>Classes/</code> is compiled automatically — no CMakeLists to edit. Every folder inside
      <code>Classes/</code> is an include path, so <code>#include "Player.h"</code> works from anywhere.</p>
      <p>Files in <code>Resources/</code> are loaded by their relative path: <code>Sprite::create("images/hero.png")</code>.</p>` },

    { id: 'cocosjson', icon: 'tune', title: 'cocos.json reference', html: `
      ${code(`{
  "name": "My Game",                 // app name under the icon
  "package": "com.mystudio.mygame",  // unique id; never change it after publishing
  "orientation": "landscape",        // landscape | portrait | sensorLandscape | sensorPortrait | fullSensor
  "versionName": "1.0",              // shown to users
  "versionCode": 1,                  // integer, increase it for every update
  "buildType": "release",            // release | debug
  "cppFlags": "-DMY_FLAG=1"          // optional extra compiler flags
}`)}
      <p>Edit it directly or with <b>Cocos2d-x: Project settings</b>.</p>` },

    { id: 'assets', icon: 'add_photo_alternate', title: 'Images, sounds and versions', html: `
      <p><b>Add image or sound</b> copies a file from your phone into <code>Resources/</code> (optionally into
      <code>images/</code>, <code>sounds/</code>, <code>fonts/</code> or <code>data/</code>) and can insert the code that loads it.</p>
      ${code(`auto hero = Sprite::create("images/hero.png");
AudioEngine::play2d("sounds/jump.mp3");
auto title = Label::createWithTTF("My Game", "fonts/title.ttf", 48);`)}
      <p><b>Increase version</b> adds 1 to <code>versionCode</code> and to the last number of <code>versionName</code>
      (1.0.4 becomes 1.0.5). Android needs a higher <code>versionCode</code> to install an update over the previous one.</p>` },

    { id: 'run', icon: 'bolt', title: 'Run console C++', html: `
      <p><b>Run C++ file</b> (<kbd>Ctrl</kbd>+<kbd>Alt</kbd>+<kbd>R</kbd>) compiles the current <code>.cpp</code> as a console program and
      shows its output in the <b>Output</b> panel. It is perfect for testing algorithms or learning C++.</p>
      <ul><li>Local headers you <code>#include "…"</code> and their matching <code>.cpp</code> files in the same folder are compiled too.</li>
      <li><b>Run with input</b> (<kbd>Ctrl</kbd>+<kbd>Alt</kbd>+<kbd>I</kbd>) lets you type what the program reads from <code>std::cin</code>.</li>
      <li>The C++ standard (C++11 → C++20) is set in the plugin settings.</li></ul>
      <p>Files that include <code>cocos2d.h</code> are games: the plugin offers to build the APK instead.</p>` },

    { id: 'build', icon: 'build', title: 'Build, install & launch', html: `
      <p><b>Build &amp; Install APK</b> (<kbd>Ctrl</kbd>+<kbd>Alt</kbd>+<kbd>B</kbd>) saves your open files, sends the project to the server,
      compiles every source, links it with the engine, packages and signs the APK, then opens the Android installer.</p>
      <ul>
        <li><b>Incremental</b>: only files you changed are recompiled. The first build of a project takes the longest.</li>
        <li><b>Problems</b>: compiler errors appear in the <b>Problems</b> tab and as red markers in the editor. Tap one to jump to the line.</li>
        <li><b>Debug builds</b>: <i>Cocos2d-x: Build debug APK</i> keeps the app debuggable.</li>
        <li><b>Signing</b>: APKs are signed with a key created on your phone by the server, so updates install over the previous version.
        Uninstall the game first if you built it elsewhere before.</li>
      </ul>
      <p>The first time, Android asks you to allow <b>Server for Cocos</b> to install apps.</p>` },

    { id: 'commands', icon: 'keyboard', title: 'Commands & shortcuts', html: `
      <table class="ccx-table">${COMMANDS.map((c) => `<tr><td>${esc(c.description.replace('Cocos2d-x: ', ''))}</td><td>${c.key ? `<kbd>${esc(c.key.replace(/-/g, '+'))}</kbd>` : ''}</td></tr>`).join('')}</table>
      <p>All commands are in the Acode command palette (search "Cocos2d-x") and in the Cocos2d-x sidebar.</p>` },

    { id: 'cocos', icon: 'deployed_code', title: 'Cocos2d-x crash course', html: `
      <h4>Scenes and nodes</h4>
      <p>Everything on screen is a <code>Node</code> in a tree. A <code>Scene</code> is the root; you add children with <code>addChild</code>.</p>
      ${code(`auto size = Director::getInstance()->getVisibleSize();
auto origin = Director::getInstance()->getVisibleOrigin();

auto hero = Sprite::create("hero.png");          // from Resources/
hero->setPosition(Vec2(origin.x + size.width / 2, origin.y + size.height / 2));
addChild(hero, 1);                                // z-order 1`)}
      <h4>Actions</h4>
      ${code(`hero->runAction(Sequence::create(
    MoveBy::create(0.5f, Vec2(200, 0)),
    EaseBounceOut::create(MoveBy::create(0.6f, Vec2(0, -100))),
    CallFunc::create([]() { CCLOG("done"); }),
    nullptr));`)}
      <h4>Touch input</h4>
      ${code(`auto touch = EventListenerTouchOneByOne::create();
touch->onTouchBegan = [this](Touch* t, Event*) {
    CCLOG("tap at %f, %f", t->getLocation().x, t->getLocation().y);
    return true;   // true = we want moved/ended events too
};
_eventDispatcher->addEventListenerWithSceneGraphPriority(touch, this);`)}
      <h4>Game loop</h4>
      ${code(`// in init():  scheduleUpdate();
void GameScene::update(float dt) {
    _player->setPositionX(_player->getPositionX() + 200 * dt);  // 200 px per second
}`)}
      <h4>Changing scene</h4>
      ${code(`Director::getInstance()->replaceScene(TransitionFade::create(0.5f, MenuScene::createScene()));`)}
      <h4>Physics</h4>
      ${code(`bool GameScene::init() {
    if (!Scene::initWithPhysics()) return false;
    getPhysicsWorld()->setGravity(Vec2(0, -980));
    auto body = PhysicsBody::createBox(Size(50, 50));
    _box->setPhysicsBody(body);
    return true;
}`)}
      <h4>Sound and saving</h4>
      ${code(`#include "audio/include/AudioEngine.h"
AudioEngine::play2d("jump.mp3");

UserDefault::getInstance()->setIntegerForKey("best", score);
int best = UserDefault::getInstance()->getIntegerForKey("best", 0);`)}
      <h4>Android back button</h4>
      ${code(`auto keys = EventListenerKeyboard::create();
keys->onKeyReleased = [](EventKeyboard::KeyCode code, Event*) {
    if (code == EventKeyboard::KeyCode::KEY_BACK) Director::getInstance()->end();
};
_eventDispatcher->addEventListenerWithSceneGraphPriority(keys, this);`)}
      <p>Official API reference: <a href="#" data-ext="https://docs.cocos2d-x.org/api-ref/cplusplus/v4x/">docs.cocos2d-x.org</a>.</p>` },

    { id: 'snippets', icon: 'code', title: 'Snippets & autocomplete', html: `
      <p>In C++ files the editor suggests Cocos2d-x classes, methods and macros as you type. Type a snippet keyword then accept it
      from the suggestions, or use <b>Insert snippet</b> (<kbd>Ctrl</kbd>+<kbd>Alt</kbd>+<kbd>S</kbd>):</p>
      <p>${Completions.snippetNames().map((n) => `<code>${n}</code>`).join(' ')}</p>` },

    { id: 'troubleshooting', icon: 'bug_report', title: 'Troubleshooting', html: `
      <dl>
        <dt>"Build server offline"</dt><dd>Open Server for Cocos and press Start, or tap <i>Start server</i> in the sidebar. Disable battery optimisation for it.</dd>
        <dt>"App not installed" / "conflicts with an existing package"</dt><dd>A version signed with another key is installed. Uninstall it, then install again.</dd>
        <dt>Black screen or the game closes</dt><dd>Check <code>AppDelegate.cpp</code> creates your first scene and that every file loaded from <code>Resources/</code> exists (names are case-sensitive).</dd>
        <dt>"undefined reference to …"</dt><dd>A function is declared but not implemented, or its <code>.cpp</code> is not in <code>Classes/</code>.</dd>
        <dt>Errors point to the wrong line</dt><dd>Save the file and build again; unsaved buffers are saved automatically when <i>Save before build</i> is on.</dd>
        <dt>The plugin cannot reach the server</dt><dd>Check the port is the same in the app and in the plugin settings (default 8787).</dd>
      </dl>` },

    { id: 'faq', icon: 'help', title: 'FAQ', html: `
      <dl>
        <dt>Does it need internet?</dt><dd>No. Compilation, packaging and signing happen on the phone.</dd>
        <dt>Which Cocos2d-x version?</dt><dd>Cocos2d-x 4.0 (C++14/17, OpenGL ES 2), the latest official release.</dd>
        <dt>Can I publish my game on Google Play?</dt><dd>Yes, the APK is a normal signed app. Google Play now requires AAB bundles and your own upload key for new apps; use the APK for testing and sideloading.</dd>
        <dt>Other platforms?</dt><dd>The plugin builds Android APKs (arm64-v8a).</dd>
        <dt>Is my code sent anywhere?</dt><dd>No. It stays on your phone; the server only listens on localhost.</dd>
      </dl>` },
  ];

  const Docs = {
    page: null,
    open(section) {
      const Page = req('page');
      let page = this.page;
      if (!page) {
        page = Page ? Page('Cocos2d-x Studio — Docs') : null;
        if (!page && window.__ccxPage) page = window.__ccxPage;
        this.page = page;
      }
      if (!page) return alertBox('Documentation', DOCS.map((d) => d.title).join('\n'));
      const search = $('input', { className: 'ccx-doc-search', type: 'search', placeholder: 'Search the docs' });
      const searchWrap = $('div', { className: 'ccx-doc-searchbox' }, icon('search'), search);
      const nav = $('div', { className: 'ccx-doc-nav' }, DOCS.map((d) => $('button', { 'data-id': d.id, onclick: () => go(d.id) }, icon(d.icon), d.title)));
      const content = $('div', { className: 'ccx-doc-content' }, DOCS.map((d) =>
        $('section', { id: 'ccx-doc-' + d.id, 'data-id': d.id }, $('h2', {}, icon(d.icon), d.title), $('div', { html: d.html }))));
      const wrap = $('div', { className: 'ccx-docs' }, searchWrap, nav, content,
        $('div', { className: 'ccx-doc-foot' }, `Cocos2d-x Studio ${VERSION} · Server for Cocos: `,
          $('a', { href: '#', 'data-ext': SERVER_RELEASES }, 'releases')));
      const go = (id) => { const s = content.querySelector('#ccx-doc-' + id); if (s) s.scrollIntoView({ behavior: 'smooth', block: 'start' }); };
      search.addEventListener('input', () => {
        const q = search.value.trim().toLowerCase();
        content.querySelectorAll('section').forEach((s) => { s.style.display = !q || s.textContent.toLowerCase().includes(q) ? '' : 'none'; });
      });
      wrap.addEventListener('click', (e) => {
        const a = e.target.closest('[data-ext]');
        if (a) { e.preventDefault(); openExternal(a.getAttribute('data-ext')); }
      });
      if (this.wrap) this.wrap.remove();
      this.wrap = wrap;
      (page.body || page).append(wrap);
      if (typeof page.settitle === 'function') page.settitle('Cocos2d-x Studio — Docs');
      page.show();
      if (section) setTimeout(() => go(section), 150);
    },
  };
