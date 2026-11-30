# Server for Cocos – Local API (v1)

Base URL: `http://127.0.0.1:8787` (port configurable). All bodies are JSON (`Content-Type: application/json; charset=utf-8`).
CORS is open so the Acode WebView can call it. Errors: `{ "ok": false, "error": "message" }` with 4xx/5xx.

| Method | Path | Description |
|---|---|---|
| GET | `/api/status` | `{ok, version, api, github:{connected, login, repo}, activeJob, engine, ndk}` |
| POST | `/api/github/connect` | `{token}` → `{login}` |
| POST | `/api/run` | `{files:[{name, code}], stdin?, std?}` → `{ok, exitCode, stdout, stderr, compilerOutput, problems[], backend, timeMs}` |
| POST | `/api/build` | `{cocos:{...cocos.json}, buildType?, files:[{path, data(base64)}]}` → job |
| GET | `/api/jobs` | `{jobs:[job]}` |
| GET | `/api/jobs/{id}?since=N` | job + `log` lines starting at index N |
| POST | `/api/jobs/{id}/cancel` | cancels the GitHub Actions run |
| GET | `/api/jobs/{id}/apk` | APK download |
| POST | `/api/jobs/{id}/delete` | removes a finished job |

Job object:

```json
{ "id": "a1b2c3d4", "appName": "My Game", "package": "com.me.game", "buildType": "release",
  "state": "queued|uploading|waiting|building|downloading|success|failed|cancelled",
  "finished": false, "progress": 0.42, "stage": "Build APK", "runUrl": "https://github.com/...",
  "apkReady": false, "apkSize": 0, "durationMs": 81234, "error": "", "logSize": 37,
  "problems": [{ "file": "Classes/Player.cpp", "line": 12, "column": 5, "severity": "error", "message": "..." }] }
```

Deep links (open the app from Acode): `sfc://start`, `sfc://install/{id}`, `sfc://launch/{package}`,
`sfc://job/{id}`, `sfc://settings`, `sfc://guide`.
