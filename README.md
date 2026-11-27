# Orkestrate for Android

Native Android OS entry points (Share Sheet contacts, Select Text, Quick Settings Tile, Notification inline reply, and on-glass approvals) plus an optional, sandboxed on-device `fx` ACP peer (`phone`).

## Node Console (v0.1.2)

Single-screen live console with no chat UI. Computer status, on-device fx status with `Test fx` and `Stop`, access rows, and a live activity log. All runtime state flows through `RuntimeState`, owned by `AgentService`.

## Setup

Install with `@orkestrate/phone` over ADB and open the pairing link from `agents pair` on your computer, or open **Settings -> Scan QR code** in the app.

## Build & Verify

```bash
JAVA_HOME=$HOME/.local/share/mise/installs/java/21.0.2 \
ANDROID_HOME=$HOME/.local/share/android-sdk \
gradle :app:assembleDebug :app:testDebugUnitTest
```

## Safety

- Zero storage permissions (`READ/WRITE/MANAGE_EXTERNAL_STORAGE`) in `AndroidManifest.xml`.
- Local phone MCP exposes only `observe`, `act`, `apps`, and `notifications` (no `shell`, `exec`, or file delete).
- `fx` built-in `bash`, `write`, `edit`, `glob`, and `grep` tools are denied.
- Approvals complete only on a real tap in `ApprovalActivity` (`exported="false"`).
