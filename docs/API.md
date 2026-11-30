# Server for Cocos – Local API (v1)

Base URL: `http://127.0.0.1:8787` (port configurable). All bodies are JSON (`Content-Type: application/json; charset=utf-8`).
CORS is open so the Acode WebView can call it. Errors: `{ "ok": false, "error": "message" }` with 4xx/5xx.

| Method | Path | Description |
|---|---|---|
| GET | `/api/status` | `{ok, version, api, toolchain:{state, progress, stage, error}, activeJob, engine, abi}` |
| POST | `/api/toolchain/install` | unpacks the compiler if needed (also automatic on first launch) |
| POST | `/api/run` | `{files:[{name, code}], stdin?, std?}` → compiled + executed on the phone → `{ok, exitCode, stdout, compilerOutput, problems[], backend, timeMs}` |
| POST | `/api/build` | `{cocos:{...cocos.json}, buildType?, files:[{path, data(base64)}]}` → job |
| GET | `/api/jobs` | `{jobs:[job]}` |
| GET | `/api/jobs/{id}?since=N` | job + `log` lines starting at index N |
| POST | `/api/jobs/{id}/cancel` | kills the running compiler processes |
| GET | `/api/jobs/{id}/apk` | APK download |
| POST | `/api/jobs/{id}/delete` | removes a finished job |

Job object:

```json
{ "id": "a1b2c3d4", "appName": "My Game", "package": "com.me.game", "buildType": "release",
  "state": "queued|preparing|compiling|linking|packaging|success|failed|cancelled",
  "finished": false, "progress": 0.42, "stage": "Compiling (3/7)",
  "apkReady": false, "apkSize": 0, "durationMs": 81234, "error": "", "logSize": 37,
  "problems": [{ "file": "Classes/Player.cpp", "line": 12, "column": 5, "severity": "error", "message": "..." }] }
```

Deep links (open the app from Acode): `sfc://start`, `sfc://install/{id}`, `sfc://launch/{package}`,
`sfc://job/{id}`, `sfc://settings`, `sfc://guide`.
