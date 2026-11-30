  // ================================================================ PLUGIN LIFECYCLE
  const STYLE_ID = 'cocos2dx-studio-style';

  function settingsUi() {
    const s = Settings.all;
    return {
      list: [
        { key: 'port', text: 'Build server port', value: s.port, prompt: 'Port (same as in Server for Cocos)', promptType: 'number', info: 'Default 8787' },
        { key: 'buildType', text: 'Default build type', value: s.buildType, select: ['release', 'debug'] },
        { key: 'cppStandard', text: 'C++ standard for Run', value: s.cppStandard, select: ['c++11', 'c++14', 'c++17', 'c++20'] },
        { key: 'autoInstall', text: 'Install APK after build', checkbox: !!s.autoInstall },
        { key: 'autoStartServer', text: 'Auto-start the build server', checkbox: !!s.autoStartServer },
        { key: 'saveBeforeBuild', text: 'Save files before build', checkbox: !!s.saveBeforeBuild },
        { key: 'showMarkers', text: 'Show errors in the editor', checkbox: !!s.showMarkers },
      ],
      cb: (key, value) => {
        if (key === 'port') value = parseInt(value, 10) || 8787;
        Settings.set(key, value);
        if (key === 'port') Server.status().catch(() => {});
        if (key === 'showMarkers') Panel.applyMarkers();
      },
    };
  }

  const onSwitch = () => Panel.applyMarkers();

  async function init(baseUrl, $page) {
    window.__ccxPage = $page;
    if (!document.getElementById(STYLE_ID)) {
      document.head.append($('style', { id: STYLE_ID, text: CSS }));
    }
    // the sidebar uses the plugin's icon.png, so replacing that file changes every icon
    Sidebar.install((baseUrl.endsWith('/') ? baseUrl : baseUrl + '/') + 'icon.png');
    registerCommands();
    Completions.install();
    Panel.mount();
    try { editorManager.on('switch-file', onSwitch); } catch (_) {}
    Server.status().catch(() => {});
  }

  function destroy() {
    try { editorManager.off('switch-file', onSwitch); } catch (_) {}
    Builder.following = false;
    unregisterCommands();
    Completions.uninstall();
    Sidebar.uninstall();
    Panel.unmount();
    const st = document.getElementById(STYLE_ID);
    if (st) st.remove();
  }

  if (window.acode) {
    acode.setPluginInit(PLUGIN_ID, init, settingsUi());
    acode.setPluginUnmount(PLUGIN_ID, destroy);
  }

  // exposed for tests
  window.__cocos2dxStudio = { Server, Project, Panel, Builder, Commands, Docs, Completions, TEMPLATES, projectFiles, classFiles, parseCompilerOutput, VERSION };
})();
