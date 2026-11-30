  // ================================================================ COMMANDS
  const Commands = {
    async newProject() {
      const name = await promptBox('Game name', 'My Game', 'text', { required: true });
      if (!name) return;
      const slug = name.toLowerCase().replace(/[^a-z0-9]+/g, '') || 'mygame';
      const pkg = await promptBox('Package name (unique app id)', `com.mystudio.${slug}`, 'text', {
        required: true, match: /^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$/,
      });
      if (!pkg) return;
      const template = await selectBox('Template', Object.entries(TEMPLATES).map(([k, t]) => [k, t.label]));
      if (!template) return;
      const orientation = await selectBox('Orientation', [['landscape', 'Landscape'], ['portrait', 'Portrait'], ['sensorLandscape', 'Landscape (auto-rotate)']]);
      if (!orientation) return;

      let parent = null;
      const folders = window.addedFolder || [];
      if (folders.length) {
        parent = await selectBox('Create the project in', folders.map((f) => [f.url, f.title || Fs.basename(f.url)]).concat([['__pick', 'Choose another folder…']]));
        if (!parent) return;
      }
      if (!parent || parent === '__pick') {
        try {
          const r = await acode.fileBrowser('folder', 'Choose where to create the project');
          parent = r && r.url;
        } catch (_) { /* cancelled */ }
      }
      if (!parent) return toast('No folder selected');

      const dirName = name.replace(/[^A-Za-z0-9 _-]/g, '').trim().replace(/\s+/g, '') || 'MyGame';
      if (await Fs.exists(Fs.join(parent, dirName))) return alertBox('Folder exists', `"${dirName}" already exists here.`);
      const l = loader('New Cocos2d-x project', 'Creating files…');
      try {
        const root = await Fs.mkdir(parent, dirName);
        const { files, open } = projectFiles({ name, package: pkg, template, orientation });
        for (const [rel, content] of Object.entries(files)) {
          const parts = rel.split('/');
          const fileName = parts.pop();
          const dir = parts.length ? await Fs.mkdirp(root, parts.join('/')) : root;
          await Fs.write(dir, fileName, content);
        }
        l.close();
        try { const openFolder = req('openFolder'); if (openFolder) openFolder(root, { name: dirName }); } catch (_) {}
        try {
          const EditorFile = req('editorFile');
          const uri = Fs.join(root, open);
          if (EditorFile) new EditorFile(open.split('/').pop(), { uri, render: true });
        } catch (_) {}
        toast(`${name} created — press Ctrl+Alt+B to build it`, 4000);
      } catch (e) {
        l.close();
        alertBox('Could not create the project', e.message);
      }
    },

    async newClass() {
      const project = await Project.require();
      if (!project) return;
      const kind = await selectBox('New class', Object.entries(CLASS_KINDS).map(([k, v]) => [k, v.label]));
      if (!kind) return;
      const name = await promptBox('Class name', kind === 'scene' ? 'MenuScene' : kind === 'node' ? 'Player' : 'MyClass', 'text', {
        required: true, match: /^[A-Za-z_][A-Za-z0-9_]*$/,
      });
      if (!name) return;
      const sub = await promptBox('Folder inside Classes/ (empty = Classes/)', '', 'text');
      if (sub == null) return;
      const dir = await Fs.mkdirp(project.root, ['Classes', sub].filter(Boolean).join('/'));
      for (const [file, content] of Object.entries(classFiles(name, kind))) {
        if (await Fs.exists(Fs.join(dir, file))) return alertBox('File exists', file);
        await Fs.write(dir, file, content);
      }
      try { const EditorFile = req('editorFile'); if (EditorFile) new EditorFile(`${name}.cpp`, { uri: Fs.join(dir, `${name}.cpp`), render: true }); } catch (_) {}
      toast(`${name}.h / ${name}.cpp created (picked up automatically by the build)`);
    },

    async insertSnippet() {
      const names = Completions.snippetNames();
      const pick = await selectBox('Insert Cocos2d-x snippet', names.map((n) => [n, n]));
      if (pick) Completions.insertSnippet(pick);
    },

    async projectSettings() {
      const project = await Project.require();
      if (!project) return;
      const c = Object.assign({ versionName: '1.0', versionCode: 1, abis: ['arm64-v8a'], buildType: 'release', orientation: 'landscape' }, project.config);
      const field = await selectBox(`${project.name} — cocos.json`, [
        ['name', `Name: ${c.name}`],
        ['package', `Package: ${c.package}`],
        ['orientation', `Orientation: ${c.orientation}`],
        ['version', `Version: ${c.versionName} (${c.versionCode})`],
        ['buildType', `Build type: ${c.buildType}`],
        ['open', 'Open cocos.json'],
      ]);
      if (!field) return;
      if (field === 'open') {
        const EditorFile = req('editorFile');
        if (EditorFile) new EditorFile('cocos.json', { uri: Fs.join(project.root, 'cocos.json'), render: true });
        return;
      }
      if (field === 'name') { const v = await promptBox('Game name', c.name); if (v) c.name = v; }
      if (field === 'package') {
        const v = await promptBox('Package name', c.package, 'text', { match: /^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$/ });
        if (v) c.package = v;
      }
      if (field === 'orientation') {
        const v = await selectBox('Orientation', ['landscape', 'portrait', 'sensorLandscape', 'sensorPortrait', 'fullSensor'].map((o) => [o, o]));
        if (v) c.orientation = v;
      }
      if (field === 'version') {
        const v = await promptBox('Version name', c.versionName); if (v) c.versionName = v;
        const code = await promptBox('Version code (integer, increase it for every update)', String((+c.versionCode || 1) + 1), 'number');
        if (code) c.versionCode = parseInt(code, 10) || c.versionCode;
      }
      if (field === 'buildType') {
        const v = await selectBox('Build type', [['release', 'release (fast, small)'], ['debug', 'debug (debuggable)']]);
        if (v) c.buildType = v;
      }
      const errs = Project.validate(c);
      if (errs.length) return alertBox('Invalid value', errs.join('\n'));
      await Project.writeConfig(project, c);
      toast('cocos.json saved');
    },

    async addAsset() {
      const project = await Project.require();
      if (!project) return;
      let picked;
      try { picked = await acode.fileBrowser('file', 'Pick an image, sound, font or data file'); } catch (_) { return; }
      if (!picked || !picked.url) return;
      const name = picked.name || Fs.basename(picked.url);
      const sub = await selectBox(`Copy "${name}" to`, [['', 'Resources/'], ['images', 'Resources/images/'], ['sounds', 'Resources/sounds/'],
        ['fonts', 'Resources/fonts/'], ['data', 'Resources/data/']]);
      if (sub == null) return;
      const dir = await Fs.mkdirp(project.root, ['Resources', sub].filter(Boolean).join('/'));
      if (await Fs.exists(Fs.join(dir, name)) && !(await confirmBox('Replace file?', `${name} already exists.`))) return;
      const data = await Fs.readBinary(picked.url);
      await Fs.write(dir, name, data);
      const rel = [sub, name].filter(Boolean).join('/');
      const ext = name.split('.').pop().toLowerCase();
      const usage = ['png', 'jpg', 'jpeg', 'webp'].includes(ext) ? `Sprite::create("${rel}")`
        : ['mp3', 'ogg', 'wav'].includes(ext) ? `AudioEngine::play2d("${rel}")`
          : ['ttf', 'otf'].includes(ext) ? `Label::createWithTTF("Text", "${rel}", 32)` : `FileUtils::getInstance()->getStringFromFile("${rel}")`;
      const insert = await confirmBox('Asset added', `Resources/${rel}\n\nInsert ${usage} at the cursor?`);
      if (insert && editorManager.editor) editorManager.editor.insert(usage);
    },

    async bumpVersion() {
      const project = await Project.require();
      if (!project) return;
      const c = Object.assign({ versionName: '1.0', versionCode: 1 }, project.config);
      c.versionCode = (parseInt(c.versionCode, 10) || 1) + 1;
      const parts = String(c.versionName).split('.');
      const last = parseInt(parts[parts.length - 1], 10);
      if (!isNaN(last)) { parts[parts.length - 1] = String(last + 1); c.versionName = parts.join('.'); }
      await Project.writeConfig(project, c);
      toast(`Version ${c.versionName} (${c.versionCode})`);
    },

    startServer() { openExternal('sfc://start'); setTimeout(() => Server.status().catch(() => {}), 2500); },
    openServerApp() { openExternal('sfc://start?back=0'); },
  };

  const COMMANDS = [
    { name: 'cocos2dx:run', description: 'Cocos2d-x: Run C++ file', key: 'Ctrl-Alt-R', exec: () => Builder.runActive(false) },
    { name: 'cocos2dx:run-input', description: 'Cocos2d-x: Run C++ file with input', key: 'Ctrl-Alt-I', exec: () => Builder.runActive(true) },
    { name: 'cocos2dx:build', description: 'Cocos2d-x: Build & install APK', key: 'Ctrl-Alt-B', exec: () => Builder.buildProject() },
    { name: 'cocos2dx:build-debug', description: 'Cocos2d-x: Build debug APK', exec: () => Builder.buildProject({ buildType: 'debug' }) },
    { name: 'cocos2dx:install', description: 'Cocos2d-x: Install last APK', exec: () => Builder.install() },
    { name: 'cocos2dx:launch', description: 'Cocos2d-x: Launch last game', exec: () => Builder.launch() },
    { name: 'cocos2dx:cancel', description: 'Cocos2d-x: Cancel build', exec: () => Builder.cancel() },
    { name: 'cocos2dx:history', description: 'Cocos2d-x: Build history', exec: () => Builder.history() },
    { name: 'cocos2dx:new-project', description: 'Cocos2d-x: New project', key: 'Ctrl-Alt-N', exec: () => Commands.newProject() },
    { name: 'cocos2dx:new-class', description: 'Cocos2d-x: New class (Scene, Node, Sprite…)', exec: () => Commands.newClass() },
    { name: 'cocos2dx:snippet', description: 'Cocos2d-x: Insert snippet', key: 'Ctrl-Alt-S', exec: () => Commands.insertSnippet() },
    { name: 'cocos2dx:add-asset', description: 'Cocos2d-x: Add image / sound / font to Resources', exec: () => Commands.addAsset() },
    { name: 'cocos2dx:bump-version', description: 'Cocos2d-x: Increase version', exec: () => Commands.bumpVersion() },
    { name: 'cocos2dx:settings', description: 'Cocos2d-x: Project settings (cocos.json)', exec: () => Commands.projectSettings() },
    { name: 'cocos2dx:panel', description: 'Cocos2d-x: Toggle output panel', key: 'Ctrl-Alt-O', exec: () => Panel.toggle() },
    { name: 'cocos2dx:docs', description: 'Cocos2d-x: Documentation', key: 'Ctrl-Alt-H', exec: () => Docs.open() },
    { name: 'cocos2dx:start-server', description: 'Cocos2d-x: Start build server', exec: () => Commands.startServer() },
  ];

  function registerCommands() {
    const cmds = editorManager.editor.commands;
    COMMANDS.forEach((c) => {
      cmds.addCommand({
        name: c.name,
        description: c.description,
        bindKey: c.key ? { win: c.key, mac: c.key.replace('Ctrl', 'Cmd') } : undefined,
        exec: () => { Promise.resolve(c.exec()).catch((e) => { console.error(e); toast(e.message || String(e)); }); },
      });
    });
  }

  function unregisterCommands() {
    const cmds = editorManager.editor.commands;
    COMMANDS.forEach((c) => { try { cmds.removeCommand(c.name); } catch (_) {} });
  }
