  const CSS = `
.ccx-mi{width:18px;height:18px;flex:none;fill:currentColor;vertical-align:middle}
.ccx-ok{color:#5bd69a}.ccx-err{color:#ff7a7a}.ccx-warn{color:#ffc857}.ccx-dim{opacity:.65}.ccx-step{color:var(--active-color,#45c8fa)}
.ccx-grow{flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis}
.ccx-spin{animation:ccx-spin 1s linear infinite;color:var(--active-color,#45c8fa)}@keyframes ccx-spin{to{transform:rotate(360deg)}}
.ccx-resize{height:10px;margin-top:-5px;cursor:ns-resize;display:flex;justify-content:center;align-items:center}
.ccx-resize::after{content:"";width:40px;height:4px;border-radius:2px;background:rgba(127,127,127,.45)}
.ccx-panel-progress{height:2px;background:transparent}.ccx-panel-progress>div{height:100%;background:var(--active-color,#45c8fa);transition:width .4s}
.ccx-filter{display:flex;gap:6px;padding:6px 10px 0}
.ccx-filter button{display:flex;align-items:center;gap:4px;background:rgba(127,127,127,.12);border:0;color:inherit;border-radius:14px;padding:4px 10px;font-size:12px}
.ccx-filter button.active{background:var(--active-color,#45c8fa);color:#002230}
.ccx-filter .ccx-mi{width:15px;height:15px}
.ccx-tab{display:flex;align-items:center;gap:6px}
.ccx-line{display:flex;gap:6px;align-items:flex-start}.ccx-line .ccx-mi{width:14px;height:14px;margin-top:2px}.ccx-line>span{flex:1;min-width:0}
.ccx-empty{display:flex;align-items:center;justify-content:center;gap:8px}
.ccx-side-head{display:flex;align-items:center;gap:10px}
.ccx-side-logo{width:38px;height:38px;border-radius:11px;display:flex;align-items:center;justify-content:center;background:var(--active-color,#2b8fd6);color:#fff}
.ccx-side-logo .ccx-mi{width:24px;height:24px}
.ccx-side-btn .ccx-mi{width:20px;height:20px;opacity:.9}
.ccx-seg{display:flex;margin:2px 0 6px;border-radius:9px;overflow:hidden;border:1px solid rgba(127,127,127,.3)}
.ccx-seg button{flex:1;background:none;border:0;color:inherit;padding:6px;font-size:12px;text-transform:capitalize}
.ccx-seg button.active{background:rgba(69,200,250,.2);color:var(--active-color,#45c8fa);font-weight:600}
.ccx-recent{display:flex;align-items:center;gap:10px;padding:6px 6px;border-radius:9px}.ccx-recent .ccx-icon-btn{width:30px;height:30px}
.ccx-pad{padding:4px 8px}
.ccx-doc-searchbox{display:flex;align-items:center;gap:8px;border:1px solid var(--border-color,#444);border-radius:10px;padding:0 10px}
.ccx-doc-searchbox .ccx-doc-search{border:0;padding:10px 0}
.ccx-doc-nav button{display:inline-flex;align-items:center;gap:5px}.ccx-doc-nav .ccx-mi{width:15px;height:15px}
.ccx-docs h2{display:flex;align-items:center;gap:8px}.ccx-docs h2 .ccx-mi{width:22px;height:22px}
.ccx-hidden{display:none!important}
.ccx-panel{position:fixed;left:0;right:0;bottom:0;height:38vh;z-index:110;display:flex;flex-direction:column;
  background:var(--primary-color,#1e1f26);color:var(--primary-text-color,#e6e6e6);border-top:1px solid var(--border-color,#3a3d4d);
  box-shadow:0 -6px 24px rgba(0,0,0,.35);font-size:13px}
.ccx-panel.ccx-tall{height:72vh}
.ccx-panel-head{display:flex;align-items:center;justify-content:space-between;padding:0 6px;min-height:38px;border-bottom:1px solid var(--border-color,#3a3d4d)}
.ccx-tabs{display:flex;gap:2px}
.ccx-tab{background:none;border:0;color:inherit;opacity:.65;padding:9px 12px;font-size:13px;border-bottom:2px solid transparent}
.ccx-tab.active{opacity:1;border-bottom-color:var(--active-color,#45c8fa)}
.ccx-badge{display:inline-block;min-width:16px;margin-left:6px;padding:0 5px;border-radius:9px;font-size:11px;background:rgba(255,255,255,.12)}
.ccx-badge:empty{display:none}.ccx-badge-err{background:#ff6b6b;color:#fff}
.ccx-panel-actions{display:flex;gap:2px}
.ccx-icon-btn{background:none;border:0;color:inherit;width:34px;height:34px;opacity:.85;display:inline-flex;align-items:center;justify-content:center}
.ccx-problem .ccx-mi{margin-top:1px}
.ccx-panel-body{flex:1;overflow:auto;padding:6px 10px;-webkit-user-select:text;user-select:text}
.ccx-mono{font-family:"Roboto Mono",ui-monospace,Menlo,Consolas,monospace;font-size:12px;line-height:1.45}
.ccx-line{white-space:pre-wrap;word-break:break-word}
.ccx-empty{opacity:.6;padding:14px;text-align:center}
.ccx-problem{display:flex;gap:8px;align-items:baseline;padding:7px 4px;border-bottom:1px solid rgba(255,255,255,.06)}
.ccx-problem:active{background:rgba(255,255,255,.06)}
.ccx-problem-msg{flex:1}.ccx-problem-loc{flex:none;opacity:.6;font-family:ui-monospace,monospace;font-size:11px}
.ccx-side{padding:10px;overflow:auto;height:100%;box-sizing:border-box}
.ccx-side-head{margin:4px 2px 12px}.ccx-side-title{font-weight:700;font-size:16px}.ccx-side-sub{opacity:.6;font-size:12px}
.ccx-card{background:rgba(127,127,127,.1);border-radius:12px;padding:10px;margin:6px 0;display:flex;flex-direction:column;gap:6px}
.ccx-row{display:flex;align-items:center;gap:8px;justify-content:space-between}
.ccx-row-btns{display:flex;gap:6px;flex-wrap:wrap}
.ccx-muted{opacity:.65;font-size:12px}
.ccx-group-title{margin:14px 2px 4px;font-size:11px;letter-spacing:.08em;text-transform:uppercase;opacity:.55}
.ccx-side-btn{display:flex;align-items:center;gap:10px;width:100%;text-align:left;background:none;border:0;color:inherit;padding:9px 8px;border-radius:9px;font-size:14px}
.ccx-row-btns .ccx-side-btn{width:auto;flex:1;justify-content:center;background:rgba(127,127,127,.14);padding:7px 8px;font-size:13px}
.ccx-side-btn:active{background:rgba(127,127,127,.2)}
.ccx-side-btn.primary{background:var(--button-background-color,#2b8fd6);color:var(--button-text-color,#fff)}
.ccx-pill{font-size:11px;padding:1px 8px;border-radius:10px;background:rgba(69,200,250,.18);color:#45c8fa;flex:none!important}
.ccx-pill.success{background:rgba(91,214,154,.18);color:#5bd69a}.ccx-pill.failed{background:rgba(255,107,107,.18);color:#ff7a7a}
.ccx-progress{height:5px;border-radius:3px;background:rgba(127,127,127,.25);overflow:hidden}
.ccx-progress>div{height:100%;background:var(--active-color,#45c8fa);transition:width .4s}
.ccx-docs{padding:14px 16px 40px;line-height:1.55;-webkit-user-select:text;user-select:text;overflow:auto;height:100%;box-sizing:border-box}
.ccx-doc-search{width:100%;box-sizing:border-box;padding:10px 12px;border-radius:10px;border:1px solid var(--border-color,#444);background:transparent;color:inherit;font-size:14px}
.ccx-doc-nav{display:flex;flex-wrap:wrap;gap:6px;margin:10px 0 4px}
.ccx-doc-nav button{background:rgba(127,127,127,.14);border:0;color:inherit;border-radius:14px;padding:5px 11px;font-size:12px}
.ccx-docs h2{margin:26px 0 8px;font-size:18px;color:var(--active-color,#45c8fa)}.ccx-docs h4{margin:16px 0 4px}
.ccx-docs code{font-family:ui-monospace,monospace;font-size:12px;background:rgba(127,127,127,.16);padding:1px 4px;border-radius:4px}
.ccx-code{background:rgba(0,0,0,.28);padding:10px;border-radius:8px;overflow:auto}.ccx-code code{background:none;padding:0;white-space:pre}
.ccx-docs kbd{border:1px solid rgba(127,127,127,.5);border-bottom-width:2px;border-radius:4px;padding:0 4px;font-size:11px}
.ccx-docs a{color:var(--active-color,#45c8fa)}.ccx-docs dt{font-weight:600;margin-top:10px}.ccx-docs dd{margin:2px 0 0 12px;opacity:.85}
.ccx-note{background:rgba(255,200,87,.1);border-left:3px solid #ffc857;padding:8px 10px;border-radius:6px}
.ccx-table{border-collapse:collapse;width:100%}.ccx-table td{padding:6px 4px;border-bottom:1px solid rgba(127,127,127,.2)}
.ccx-doc-foot{margin-top:30px;opacity:.6;font-size:12px}
`;
