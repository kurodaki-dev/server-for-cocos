#!/usr/bin/env node
// Builds dist/cocos2dx-studio.zip (the file you upload to acode.app or install from file in Acode).
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const root = __dirname;
const dist = path.join(root, 'dist');
const stage = path.join(dist, 'plugin');
fs.rmSync(dist, { recursive: true, force: true });
fs.mkdirSync(stage, { recursive: true });

const manifest = JSON.parse(fs.readFileSync(path.join(root, 'plugin.json'), 'utf8'));
if (process.env.PLUGIN_VERSION) manifest.version = process.env.PLUGIN_VERSION;

const src = fs.readdirSync(path.join(root, 'src')).filter((f) => f.endsWith('.js')).sort()
  .map((f) => `// ---- ${f}\n` + fs.readFileSync(path.join(root, 'src', f), 'utf8')).join('\n');
const main = src.replace("const VERSION = '1.0.0';", `const VERSION = '${manifest.version}';`);
fs.writeFileSync(path.join(stage, 'main.js'), main);
for (const f of ['readme.md', 'changelogs.md', 'icon.png']) fs.copyFileSync(path.join(root, f), path.join(stage, f));
fs.writeFileSync(path.join(stage, 'plugin.json'), JSON.stringify(manifest, null, 2));

execFileSync(process.execPath, ['--check', path.join(stage, 'main.js')], { stdio: 'inherit' });
const zip = path.join(dist, 'cocos2dx-studio.zip');
execFileSync('zip', ['-q', '-j', '-X', zip, ...fs.readdirSync(stage).map((f) => path.join(stage, f))], { stdio: 'inherit' });
console.log(`built ${zip} (v${manifest.version}, ${fs.statSync(zip).size} bytes)`);
