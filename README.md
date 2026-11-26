# Orkestrate for Android

Standalone Android companion for the Orkestrate mesh (`@orkestrate/agents`
v0.2.0). Pair once with `agents pair`, then reach every peer from the
phone: share sheet, selected text, quick tile, notifications, approvals.

App label everywhere: **Orkestrate**.

## Setup

1. On your machine: `agents pair` prints a hub URL and a code.
2. Open the app, enter both (or scan the QR), tap Pair.
3. Enable screen access and notification access when prompted.
4. Toggle surfaces: Direct Share, text actions, pocket approvals,
   on-device fx.

No storage permissions. No Shizuku. Tokens ride `Authorization: Bearer`
headers only, never URLs or logs.

## OS surfaces

- **Direct Share** — every mesh peer as a 1-tap Share Sheet contact.
- **Text actions** — `ACTION_PROCESS_TEXT` with in-place replacement via
  `EXTRA_PROCESS_TEXT`.
- **Quick tile** — opens QuickSend from Quick Settings.
- **Notifications** — live progress with Cancel, finished with inline
  Reply (same `sessionId`) and Copy, `needs_input` opens approval.
- **Approvals** — on-glass sheet completing only on a real tap.

## Safety guarantees

- Manifest declares no `WRITE_EXTERNAL_STORAGE`,
  `READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, no Shizuku.
- `/mcp/android` exposes only `observe`, `act`, `apps`, `notifications`.
  Zero `shell`, zero `exec`, zero `files.delete`.
- `FxConfig` denies fx builtins `bash`, `write`, `edit`, `glob`, `grep`
  and points the custom provider at the loopback LLM proxy with a
  `bearer_token_env` reference. The real API key is never written into
  `settings.json`.
- Approvals complete only on a real user click/touch event.
