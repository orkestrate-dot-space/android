# AGENTS.md — orkestrate-android

## Build and test

```sh
cd /home/pracurser/Projects/android
ANDROID_HOME=$HOME/.local/share/android-sdk gradle :app:assembleDebug :app:testDebugUnitTest
```

Gradle 8.14.7, JDK 21, AGP 8.13.2, Kotlin 2.1.20.

## Working rules

- Standalone project. Never touch `../phone`, `../agents`, `../orkestrate`.
- Visual rules: `DESIGN.md`, faithful to `orkestrate.space/design.md`.
- App label everywhere: `Orkestrate`.

## Safety invariants (non-negotiable)

- Manifest MUST NOT declare `WRITE_EXTERNAL_STORAGE`,
  `READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, or Shizuku.
- `/mcp/android` MUST NEVER expose `shell`, `exec`, or `files.delete`.
  Only `observe`, `act`, `apps`, `notifications`.
- `FxConfig.buildSettings(...)` MUST deny fx builtins `bash`, `write`,
  `edit`, `glob`, `grep` (`"*": "deny"`), point the custom provider at
  the loopback LLM proxy without writing the real API key into
  `settings.json`, and configure both `/mcp/android` and `/mcp/agents`
  via `bearer_token_env`.
- `ApprovalActivity` completes ONLY on a real user click/touch event.
- Bearer tokens never in URL query params or logs.

## Design rules

- Monochrome palette only. Zero accents, zero status dots, zero gradients.
- Inter 400 two-tone headings, sentence case, zero em dashes. Geist Mono
  for peer IDs, tool names, commands, hosts.
- Radii: pill buttons, `20.dp` panels, `12.dp` controls. One solid white
  pill per view. Hairline dividers over boxes.
- QuickSend opens in 0ms.
