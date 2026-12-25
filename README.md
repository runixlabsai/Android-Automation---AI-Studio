# Android Automation - AI Studio

**Version:** `1.3.0-ai-studio` (base import: `runixlabsai/android-automation` `1.2.0`)

Native **Kotlin & Jetpack Compose** Android edition of **Android Automation**, built to pair with the Tailscale-bound Server Commander backend while preserving the original Command Center workflow, project-status snapshot viewer, terminal approval gate, and safe workspace file editing rules.

## What Was Ported

- **Command Center (4 Tabs):** `Status`, `Actions`, `Jobs`, and `Files` with adaptive `NavigationBar` (phone) / `NavigationRail` (tablet), per-tab search filter, expandable detail cards, session activity log (latest 20 events), and bottom `Details` inspector.
- **Project Status Snapshot Loader:** Pick any local `project-status.json` via Android's Storage Access Framework (`OpenDocument`, 2 MB limit, `components` validation) or load the bundled `v1.3.0-ai-studio` snapshot.
- **Tailscale Security & Connection Settings:** Real Android `NetworkInterface` Tailscale IPv4 (`100.64.0.0/10`) detection, host/port validation, separated API Bearer Token and Local Approval Token (`X-SC-Approval-Token`), and HTTP client for Server Commander endpoints (`/api/capabilities`, `/api/logs`, `/api/runTerminalScript`, `/api/terminal/*`, `/api/read-or-edit-file`).
- **Allowlisted Diagnostics (`Actions` tab):** Supports `pwd`, `ls` (with relative path check), `git-status`, `git-diff`, `git-log`, `git-branch`, `node-version`, and `npm-version`.
- **Hybrid Terminal Request & Approval Gate (`Jobs` tab):** Exact `SAFE` command classification, heuristic `HIGH RISK` detection, exact-phrase confirmation (`APPROVE` vs `APPROVE HIGH RISK`), reject, and `REVOKE ALL` confirmation, plus audit/server log viewing.
- **Safe Workspace Reader & Patcher (`Files` tab):** Relative-path policy blocking absolute paths, `..`, `.git`, `node_modules`, `state`, and secret-like names; atomic exact unique-match replacement engine with line-numbered conflict previews.

## Edition & Preview Behavior

- Runs in **Preview · simulated data only** mode until connected to a live Tailscale Server Commander server in **Server connection** settings.
- In Preview mode, no remote commands or file writes occur; policy checks, approval phrase prompts, and exact-match patch previews run locally.
- The Node.js / Termux HTTP server, MCP stdio/HTTP server, and Termux shell scripts remain in the original upstream repository (`https://github.com/runixlabsai/android-automation`).

## Notes & Limitations

- Only `INTERNET` and `ACCESS_NETWORK_STATE` permissions are requested. Local file selection uses the zero-permission Android document picker.
- `allowBackup="false"` is enabled so saved connection tokens are excluded from automatic device backups.
- Server HTTP connections are restricted in-app to Tailscale IPv4 (`100.64.0.0/10`) or loopback (`127.0.0.1` / `localhost`), matching the upstream security model.
- JavaScript AST syntax checking (`espree`) runs server-side when patching `.js`/`.mjs`/`.cjs` files through the live server; offline patch previews validate exact unique matching only.
