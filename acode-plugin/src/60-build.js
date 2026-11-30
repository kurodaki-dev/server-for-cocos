  // ================================================================ RUN & BUILD
  const Builder = {
    current: null,      // job being followed
    lastJob: null,
    following: false,

    async runActive(withInput) {
      const file = editorManager.activeFile;
      if (!file || !file.session) return toast('Open a C++ file first');
      if (!/\.(cpp|cc|cxx|c)$/i.test(file.name)) return toast('Run works on .cpp files (console programs)');
      const code = file.session.getValue();
      if (/#\s*include\s*[<"]cocos2d\.h[">]/.test(code) || /USING_NS_CC/.test(code)) {
        const ok = await confirmBox('This is a Cocos2d-x file', 'Games run on your phone as an app. Build and install the APK now?');
        if (ok) return this.buildProject();
        return;
      }
      let stdin = '';
      if (withInput) {
        stdin = await promptBox('Program input (stdin)', '', 'textarea');
        if (stdin == null) return;
      }
      await Server.ensureReady();
      const files = await RunTarget.gather(file);
      Panel.open('output');
      Panel.write('output', `▶ ${files.map((f) => f.name).join(' + ')}  (${Settings.get('cppStandard')})`, 'ccx-dim');
      const t0 = Date.now();
      let r;
      try {
        r = await Server.run(files, stdin);
      } catch (e) {
        Panel.write('output', '✖ ' + e.message, 'ccx-err');
        return;
      }
      if (r.compilerOutput) Panel.writeBlock('output', r.compilerOutput, r.ok ? 'ccx-warn' : 'ccx-err');
      if (r.stdout) Panel.writeBlock('output', r.stdout);
      if (r.stderr) Panel.writeBlock('output', r.stderr, 'ccx-err');
      const problems = (r.problems && r.problems.length ? r.problems : parseCompilerOutput(r.compilerOutput, file.name));
      Panel.setProblems(problems.map((p) => Object.assign({}, p, { file: p.file || file.name })), file.uri ? Fs.dirname(file.uri) : null);
      Panel.write('output', `${r.ok ? '✔' : '✖'} exit code ${r.exitCode} · ${fmtDuration(r.timeMs || Date.now() - t0)}${r.backend ? ' · ' + r.backend : ''}`,
        r.ok ? 'ccx-ok' : 'ccx-err');
      if (!r.ok && problems.length) toast(`${problems.length} problem(s)`);
    },

    async buildProject(opts = {}) {
      if (this.current && !this.current.finished) {
        Panel.open('build');
        return toast('A build is already running');
      }
      const project = await Project.require();
      if (!project) return;
      const errs = Project.validate(project.config);
      if (errs.length) {
        await alertBox('cocos.json has problems', errs.join('\n'));
        return;
      }
      await Server.ensureReady();
      if (Settings.get('saveBeforeBuild')) await Project.saveOpenFiles(project.root);

      Panel.open('build');
      Panel.body.build.innerHTML = '';
      Panel.write('build', `■ ${project.name} — ${opts.buildType || Settings.get('buildType') || project.config.buildType || 'release'} build`, 'ccx-title');
      const l = loader('Preparing build', 'Reading project files…');
      let collected;
      try {
        collected = await Project.collect(project, (n, p) => l.set(`${n} files · ${p}`));
      } catch (e) {
        l.close();
        Panel.write('build', '✖ ' + e.message, 'ccx-err');
        return alertBox('Cannot build', e.message);
      }
      l.set('Sending to the build server…');
      let job;
      try {
        job = await Server.build({
          cocos: project.config,
          buildType: opts.buildType || Settings.get('buildType') || project.config.buildType || 'release',
          files: collected.files,
        });
      } catch (e) {
        l.close();
        Panel.write('build', '✖ ' + e.message, 'ccx-err');
        return;
      }
      l.close();
      Panel.write('build', `Sent ${collected.files.length} files (${fmtSize(collected.bytes)}) — job #${job.id}`, 'ccx-dim');
      this.follow(job, project);
    },

    async follow(job, project) {
      this.current = job;
      this.following = true;
      bus.emit('job', job);
      let since = 0;
      let errorsInRow = 0;
      while (this.following) {
        await sleep(Settings.get('pollInterval') || 2000);
        let j;
        try {
          j = await Server.job(job.id, since);
          errorsInRow = 0;
        } catch (e) {
          if (++errorsInRow > 15) { Panel.write('build', '✖ Lost connection to the server: ' + e.message, 'ccx-err'); break; }
          continue;
        }
        (j.log || []).forEach((line) => Panel.write('build', line,
          /✖|ERROR|error:/.test(line) ? 'ccx-err' : /✔|ready|SUCCESS/.test(line) ? 'ccx-ok' : /warning:/.test(line) ? 'ccx-warn' : ''));
        since = j.logSize;
        this.current = j;
        bus.emit('job', j);
        if (j.finished) {
          this.lastJob = j;
          await this.finished(j, project);
          break;
        }
      }
      this.following = false;
    },

    async finished(j, project) {
      Panel.setProblems(j.problems || [], project ? project.root : null);
      if (j.state === 'success') {
        Panel.write('build', `✔ APK ready · ${fmtSize(j.apkSize)} · ${fmtDuration(j.durationMs)}`, 'ccx-ok');
        if (Settings.get('autoInstall')) this.install(j);
        else toast(`${j.appName} built — tap Install in the Cocos2d-x panel`);
      } else if (j.state === 'cancelled') {
        Panel.write('build', '■ Build cancelled', 'ccx-warn');
      } else {
        Panel.write('build', `✖ ${j.error || 'Build failed'}`, 'ccx-err');
        if (j.problems && j.problems.length) {
          Panel.show('problems');
          toast(`${j.problems.length} problem(s) — tap one to jump to the code`, 4000);
        }
      }
    },

    install(j) {
      j = j || this.lastJob;
      if (!j || !j.apkReady) return toast('No APK yet — build first');
      openExternal(`sfc://install/${j.id}`);
    },

    launch(j) {
      j = j || this.lastJob;
      if (!j) return toast('Build the game first');
      openExternal(`sfc://launch/${j.package}`);
    },

    async cancel() {
      if (!this.current || this.current.finished) return toast('No build running');
      try { await Server.cancel(this.current.id); toast('Cancelling…'); } catch (e) { toast(e.message); }
    },

    async history() {
      try {
        await Server.ensure();
        const { jobs } = await Server.jobs();
        if (!jobs.length) return toast('No builds yet');
        const pick = await selectBox('Build history', jobs.slice(0, 20).map((j) => [j.id,
          `${j.state === 'success' ? '✔' : j.state === 'failed' ? '✖' : '•'} ${j.appName} · ${j.buildType} · ${new Date(j.createdAt).toLocaleString()}`]));
        if (!pick) return;
        const j = jobs.find((x) => x.id === pick);
        const action = await selectBox(j.appName, [
          j.apkReady ? ['install', 'Install APK'] : null,
          j.apkReady ? ['launch', 'Launch the game'] : null,
          ['log', 'Show log'],
          ['problems', `Show problems (${(j.problems || []).length})`],
        ].filter(Boolean));
        if (action === 'install') this.install(j);
        if (action === 'launch') this.launch(j);
        if (action === 'log') {
          const full = await Server.job(j.id, 0);
          Panel.open('build'); Panel.body.build.innerHTML = '';
          (full.log || []).forEach((line) => Panel.write('build', line));
        }
        if (action === 'problems') { Panel.setProblems(j.problems || [], (await Project.find() || {}).root); Panel.show('problems'); }
      } catch (e) { toast(e.message); }
    },
  };
