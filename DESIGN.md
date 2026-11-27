# Orkestrate for Android - DESIGN.md

Faithful Android Compose translation of `orkestrate.space/design.md`.

## Palette & Typography

- **Monochrome only:** `#000000` canvas, `#0C0C0C` raised sheets, `white/3.5%` subtle insets, `white/7%` quiet pills, `white/8%` hairlines, `#FFFFFF` / `white/85%` / `white/55%` / `white/50%` / `white/45%` ink hierarchy. Zero accent colour; `#EF4444` reserved for errors and Disconnect.
- **One solid white pill (`#FFFFFF` bg, `#000000` text) per view.**
- **Inter** (weight `400` two-tone headings, sentence case, zero em dashes) + **Geist Mono** strictly for agent IDs, codes, URLs, and versions.

## Screens (v0.1.2 Node Console)

1. **Node Console (`MainActivity`):** Single-screen live state surface, no chat UI and no composer. Top bar (`Orkestrate`, `Settings`). Computer block (live status `Connected as <peerId>`, `Connecting...`, or `Offline`, host in Mono, remote agent count; quiet `Connect your computer` pill when unpaired). On-device fx block (status `Ready`, `Running`, `Needs API key`, or `Paused`, model in Mono, active turn summary while running; `Test fx` primary pill or destructive `Stop` pill). Access block (compact `Screen access` and `Notifications` rows with `Enabled` or `Off`, each opening Android Settings). Activity block (header `Activity` with quiet `Clear`, scrolling Mono log lines `HH:mm:ss [tag] message`, errors in red, or quiet `Waiting for activity.` when empty).
2. **Connect Sheet (`orkestrate://pair` / `agents://pair`):** Instant `#0C0C0C` `20dp` bottom sheet (`Connect your computer.` + host + code + `Cancel` + `Connect`).
3. **Settings (`MainActivity`):** Computer connection + QR scanner, on-device `fx` configuration, and Android toggles (`Share Sheet contacts`, `Text actions`, `Screen access`, `Notifications`). Footer `Orkestrate 0.1.2`.
4. **Quick Ask (`QuickSendActivity`) & Approval (`ApprovalActivity`):** Instant 0ms `#0C0C0C` `20dp` sheets for Share Sheet, `PROCESS_TEXT` (with in-place replacement), Quick Tile, and real-touch-only approvals.

## Runtime

- Single shared `RuntimeState` (StateFlow connection, agents, fx state, activity log capped at 50 newest-first) owned by `AgentService`.
- `AgentService` is the only owner of `AgentsLink`, `FxRuntime`, and `LocalMcpServer`. UI observes state and calls `RuntimeState.activeService` for pair, disconnect, test, stop, and config refresh.
