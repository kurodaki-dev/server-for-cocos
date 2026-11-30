  // ================================================================ PROJECT
  const MAX_PROJECT_BYTES = 60 * 1024 * 1024;
  const SKIP_DIRS = new Set(['.git', '.github', 'build', 'proj.android', 'proj.ios_mac', 'proj.win32', 'proj.linux',
    'cocos2d', 'node_modules', '.vscode', '.idea', 'out', 'bin']);
  const SOURCE_EXT = /\.(cpp|cc|cxx|c|h|hpp|hh|inl)$/i;

  const Fs = {
    op(url) { const f = req('fsOperation') || req('fs'); return f(url); },
    url() { return req('Url'); },
    join(a, ...b) { const U = this.url(); return U ? U.join(a, ...b) : [a.replace(/\/$/, ''), ...b].join('/'); },
    dirname(u) { const U = this.url(); return U ? U.dirname(u) : u.replace(/\/[^/]*\/?$/, ''); },
    basename(u) { const U = this.url(); return U ? U.basename(u) : u.replace(/\/$/, '').split('/').pop(); },
    async exists(url) { try { return await this.op(url).exists(); } catch (_) { return false; } },
    async readText(url) { return this.op(url).readFile('utf-8'); },
    async readBinary(url) { return this.op(url).readFile(); },
    async ls(url) { try { return await this.op(url).lsDir(); } catch (_) { return []; } },
    async mkdir(parent, name) {
      const target = this.join(parent, name);
      if (await this.exists(target)) return target;
      return this.op(parent).createDirectory(name);
    },
    async write(parent, name, content) {
      const target = this.join(parent, name);
      if (await this.exists(target)) { await this.op(target).writeFile(content); return target; }
      return this.op(parent).createFile(name, content);
    },
    /** mkdir -p for a relative path like "Classes/scenes"; returns the url */
    async mkdirp(root, rel) {
      let cur = root;
      for (const part of rel.split('/').filter(Boolean)) cur = await this.mkdir(cur, part);
      return cur;
    },
  };

  const Project = {
    /** Finds the Cocos project containing the active file (or an opened folder). */
    async find() {
      const file = editorManager && editorManager.activeFile;
      const candidates = [];
      if (file && file.uri) {
        let dir = Fs.dirname(file.uri);
        for (let i = 0; i < 10 && dir; i++) {
          candidates.push(dir);
          const parent = Fs.dirname(dir);
          if (!parent || parent === dir) break;
          dir = parent;
        }
      }
      (window.addedFolder || []).forEach((f) => candidates.push(f.url));
      for (const dir of candidates) {
        if (await Fs.exists(Fs.join(dir, 'cocos.json'))) return this.load(dir);
      }
      return null;
    },

    async load(root) {
      let config = {};
      try { config = JSON.parse(await Fs.readText(Fs.join(root, 'cocos.json'))); } catch (e) {
        throw new Error('cocos.json is not valid JSON: ' + e.message);
      }
      return { root, config, name: config.name || Fs.basename(root) };
    },

    async require() {
      const p = await this.find();
      if (p) return p;
      const choice = await selectBox('No Cocos2d-x project found', [
        ['new', 'Create a new Cocos2d-x project'],
        ['help', 'How are projects detected?'],
      ]);
      if (choice === 'new') await Commands.newProject();
      if (choice === 'help') Docs.open('project');
      return null;
    },

    async saveOpenFiles(root) {
      const files = (editorManager && editorManager.files) || [];
      for (const f of files) {
        try {
          if (f.isUnsaved && f.uri && f.uri.startsWith(root) && typeof f.save === 'function') await f.save();
        } catch (e) { console.warn('save failed', f.name, e); }
      }
    },

    /** Collects every file that matters for a build, as base64. */
    async collect(project, onProgress) {
      const out = [];
      let total = 0;
      const walk = async (url, rel) => {
        const entries = await Fs.ls(url);
        for (const e of entries) {
          const name = e.name;
          if (!name || name.startsWith('.')) continue;
          const relPath = rel ? `${rel}/${name}` : name;
          if (e.isDirectory) {
            if (SKIP_DIRS.has(name)) continue;
            await walk(e.url, relPath);
          } else {
            const buf = await Fs.readBinary(e.url);
            total += buf.byteLength;
            if (total > MAX_PROJECT_BYTES) throw new Error('Project is larger than 60 MB. Remove big files from Resources/.');
            out.push({ path: relPath, data: bufferToBase64(buf) });
            if (onProgress) onProgress(out.length, relPath);
          }
        }
      };
      for (const top of ['Classes', 'Resources']) {
        const u = Fs.join(project.root, top);
        if (await Fs.exists(u)) await walk(u, top);
      }
      for (const single of ['icon.png', 'CMakeLists.txt']) {
        const u = Fs.join(project.root, single);
        if (await Fs.exists(u)) out.push({ path: single, data: bufferToBase64(await Fs.readBinary(u)) });
      }
      if (!out.some((f) => f.path.startsWith('Classes/'))) throw new Error('The project has no Classes/ folder with C++ sources.');
      return { files: out, bytes: total };
    },

    /** Validates cocos.json and returns a list of problems. */
    validate(config) {
      const errs = [];
      if (!config.name) errs.push('"name" is missing');
      if (!/^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$/.test(config.package || '')) errs.push('"package" must look like com.studio.game');
      if (config.orientation && !['landscape', 'portrait', 'sensorLandscape', 'sensorPortrait', 'fullSensor', 'sensor'].includes(config.orientation)) errs.push('"orientation" is invalid');
      if (config.abis && (!Array.isArray(config.abis) || config.abis.some((a) => !['armeabi-v7a', 'arm64-v8a', 'x86'].includes(a)))) errs.push('"abis" must be a list of armeabi-v7a, arm64-v8a, x86');
      if (config.buildType && !['release', 'debug'].includes(config.buildType)) errs.push('"buildType" must be release or debug');
      return errs;
    },

    async writeConfig(project, config) {
      await Fs.write(project.root, 'cocos.json', JSON.stringify(config, null, 2) + '\n');
      project.config = config;
    },
  };

  // --------------------------------------------------- console C++ (Run)
  const RunTarget = {
    /** Builds the list of files sent to the online compiler for the active file. */
    async gather(file) {
      const main = { name: file.name, code: file.session.getValue() };
      const files = [main];
      if (!file.uri) return files;
      const dir = Fs.dirname(file.uri);
      const entries = await Fs.ls(dir);
      const byName = {};
      entries.filter((e) => !e.isDirectory && SOURCE_EXT.test(e.name)).forEach((e) => { byName[e.name] = e.url; });
      const seen = new Set([main.name]);
      const queue = [main.code];
      while (queue.length) {
        const code = queue.shift();
        const re = /^\s*#\s*include\s+"([^"]+)"/gm;
        let m;
        while ((m = re.exec(code))) {
          const header = m[1].split('/').pop();
          const base = header.replace(/\.(h|hpp|hh)$/i, '');
          for (const cand of [header, base + '.cpp', base + '.cc']) {
            if (!seen.has(cand) && byName[cand]) {
              seen.add(cand);
              const open = (editorManager.files || []).find((f) => f.uri === byName[cand]);
              const c = open ? open.session.getValue() : await Fs.readText(byName[cand]);
              files.push({ name: cand, code: c });
              queue.push(c);
            }
          }
        }
      }
      return files;
    },
  };
