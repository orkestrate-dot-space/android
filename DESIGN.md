# Orkestrate Android design

Android translation of `orkestrate.space/design.md`. The web system is the
canonical source of truth; this document defines how its tokens, type, shape,
motion, and screen anatomy map to Android (`space.orkestrate.android`).

---

## 1. Foundations

- **One idea per screen.** Every view has one primary job. Do not pile
  unpaired setup, peer lists, and system toggles onto a single scroll.
- **Hierarchy from size and opacity.** Never from bold weight or hue.
- **Dividers over boxes.** Use `1.dp` hairlines (`Ork.Rule`) and spacing to
  separate rows. Reserve bordered surfaces (`Ork.Tile` + `Ork.Rule`) only for
  inputs, mono insets, attached context strips, and raised sheets.
- **Zero accent colour.** No green, amber, or blue status dots. No Material
  You dynamic colour or purple-tinted switches. State is shown by position,
  shape, opacity, and words.

---

## 2. Colour

Dark only (`Ork.Canvas` `#000000`).

| Token | Value | Use |
| --- | --- | --- |
| `Ork.Canvas` | `#000000` | Activity canvas, camera backdrop, primary pill text |
| `Ork.Raised` | `#0C0C0C` | Bottom sheets (`QuickSendActivity`, `ApprovalActivity`) |
| `Ork.Bar` | `#111111` | Elevated header/footer strips when needed |
| `Ork.Tile` | `white/3.5%` (`0x09FFFFFF`) | Input surfaces, mono insets, context strips, unselected pills |
| `Ork.FillQuiet` | `white/7%` (`0x12FFFFFF`) | Secondary pills on canvas |
| `Ork.FillQuietPressed` | `white/12%` (`0x1FFFFFFF`) | Pressed quiet fills |
| `Ork.FillOnSheet` | `white/10%` (`0x1AFFFFFF`) | Secondary pills and active selection fills on `#0C0C0C` sheets |
| `Ork.Scrim` | `black/40%` (`0x66000000`) | Backdrop behind raised sheets |
| `Ork.Rule` | `white/8%` (`0x14FFFFFF`) | Hairline row dividers, unfocused input borders |
| `Ork.RuleStrong` | `white/10%` (`0x1AFFFFFF`) | Section top dividers |
| `Ork.Edge` | `white/9%` (`0x17FFFFFF`) | Sheet outer edge, unchecked switch border |
| `Ork.ControlEdge` | `white/15%` (`0x26FFFFFF`) | Focused input border, active composer border |
| `Ork.Bracket` | `white/30%` (`0x4DFFFFFF`) | QR scanner reticle brackets |
| `Ork.Ink` | `#FFFFFF` | Primary headings, peer names, solid primary pill fill |
| `Ork.InkControl` | `white/85%` (`0xD9FFFFFF`) | Quiet button text, attached context text, active borders |
| `Ork.InkIcon` | `white/70%` (`0xB3FFFFFF`) | Monochrome stroke icons |
| `Ork.InkBody` | `white/55%` (`0x8CFFFFFF`) | Secondary descriptions, reply text, status lines |
| `Ork.InkCaption` | `white/50%` (`0x80FFFFFF`) | Field labels, mono peer IDs, counts. **Floor for text under 24sp.** |
| `Ork.InkMuted` | `white/45%` (`0x73FFFFFF`) | Second half of two-tone headings (`>= 24sp` only) |
| `Ork.InkDecor` | `white/30%` (`0x4DFFFFFF`) | Sheet drag handle, decorative strokes only. Never text. |
| `Ork.Destructive` | `#EF4444` | Errors (with alert icon and words) and destructive `"Unpair"` action |

---

## 3. Typography

- **Inter** (`R.font.inter`, weights `400`, `500`, `550`): everything except
  code/identifiers.
- **Geist Mono** (`R.font.geist_mono`, weight `400`): strictly peer IDs, hub
  URLs, pair codes, base URLs, model slugs, API keys, task IDs, and version
  footer. Never headings or prose.

| Role | Size / Line | Tracking | Weight | Use |
| --- | --- | --- | --- | --- |
| `Ork.Display` | `32sp / 38sp` | `-0.64sp` | `400` | Main screen two-tone heading |
| `Ork.Title` | `26sp / 32sp` | `-0.52sp` | `400` | Sheet two-tone heading (`ApprovalActivity`) |
| `Ork.Heading` | `19sp / 24sp` | `0` | `400` | Section headings, `"Quick send"` header |
| `Ork.Body` | `16sp / 24sp` | `0` | `400` | Primary rows, switch labels, input text |
| `Ork.BodySm` | `15sp / 22sp` | `0` | `400` | Descriptions, replies, error messages |
| `Ork.Label` | `14sp / 18sp` | `0` | `500` | Quiet pills, peer pills, text actions |
| `Ork.ButtonLabel` | `15sp / 18sp` | `0` | `550` | Primary white pill CTA |
| `Ork.Caption` | `13sp / 18sp` | `0` | `400` | Field labels, sub-captions, access status |
| `Ork.Mono` | `15sp / 22sp` | `0` | `400` | Mono input fields |
| `Ork.MonoSm` | `13sp / 18sp` | `0` | `400` | Peer IDs, task IDs, hub host inset, version |

### Copy rules

- **Two-tone heading formula:** `Lead fact.` (`Ork.Ink`) + `The elaboration.`
  (`Ork.InkMuted`) in one element (`OrkTwoToneHeading`), weight `400`.
- **Sentence case** everywhere. Zero all-caps eyebrows. Zero em dashes (`—`);
  use full stops and commas.

---

## 4. Shape, Spacing, and Edge-to-Edge

### Radii

- `Ork.Pill` (`CircleShape`): every button, pill action, peer pill, switch track.
- `Ork.Panel` / `Ork.SheetTop` (`20.dp`): raised sheets (`topStart = 20.dp, topEnd = 20.dp`).
- `Ork.TileShape` (`16.dp`): reserved for larger preview tiles.
- `Ork.Control` (`12.dp`): `OrkField` inputs, `OrkMonoInset`, `OrkContextStrip`, reply blocks.
- **One solid white pill (`OrkPrimaryPill`) per view.** All other buttons on
  the screen use `OrkQuietPill` or `OrkTextAction`.

### Spacing (4dp base grid via `Ork.Space`)

- `xs = 4.dp` — label to tight subline
- `tight = 8.dp` — heading to subline, peer pill gap, button row sub-gap
- `sm = 12.dp` — button-to-button horizontal gap, field vertical rhythm
- `near = 16.dp` — section label to first control, field-to-field gap
- `sheetGutter = 20.dp` — horizontal padding inside sheets
- `screenGutter = 24.dp` — horizontal padding on `MainActivity`
- `section = 32.dp` — between major sections on mobile

### Window insets

Every activity enables edge-to-edge (`enableEdgeToEdge(...)` with transparent
dark bar styles, or `WindowCompat.setDecorFitsSystemWindows(window, false)` on
translucent sheet activities):

- `MainActivity`: `statusBarsPadding()`, `navigationBarsPadding()`, `imePadding()`
  on the scrollable content column so the top heading never collides with the
  status bar and bottom items clear the gesture bar and keyboard.
- `QuickSendActivity` & `ApprovalActivity`: `OrkSheetContainer` applies
  `navigationBarsPadding()` and `imePadding()` inside the raised sheet.

---

## 5. Motion

- **QuickSend & Approval:** `0ms` instant open (`overridePendingTransition(0, 0)`,
  `window.setWindowAnimations(0)`). No enter animation, no scrim fade.
- **Controls:** monochrome switch thumb slides in `180ms`; focus border changes
  without bounce. Keep all motion under `300ms`.

---

## 6. Screen Specs

### 6.1 `MainActivity` — Unpaired State (`!store.paired`)

Focused onboarding only. Do **not** render Peers or Surfaces while unpaired.

1. **Opening:** `OrkTwoToneHeading(lead = "Orkestrate on Android.", rest = "Pair once, reach every peer.")`
2. **Pair section (`32.dp` below opening):**
   - `OrkSectionLabel("Connect")`
   - `OrkField(hub, label = "Hub URL", placeholder = "https://hub.example", isMono = true)`
   - `OrkField(code, label = "Pair code", placeholder = "ABCD-1234", isMono = true)`
   - Action row (`12.dp` gap):
     - `OrkPrimaryPill("Pair")` (single white pill, disabled while blank or busy)
     - `OrkQuietPill("Scan QR")` (requests `CAMERA` permission if needed, opens `ScannerModal`)
   - Inline feedback (`12.dp` below): `OrkErrorLine(error)` if failed, or `Ork.BodySm` status text (`"Pairing."`).
3. **Quiet note (`OrkHairline`, `24.dp`):**
   - `OrkMonoInset(label = "Mesh", text = "No hub paired yet. Pair to list peers and surfaces.")`
4. **Footer (`OrkHairline`):**
   - `"Orkestrate 0.1.0"` in `Ork.MonoSm` `Ork.InkCaption`.

### 6.2 `MainActivity` — Paired State (`store.paired`)

Clean mesh home with flat hairline rows.

1. **Opening:**
   - `OrkTwoToneHeading(lead = "Connected to mesh.", rest = peerSummary)`
     where `peerSummary` is `"${peers.size} peers reachable."` (singular `"1 peer reachable."`, or `"Refresh to check peers."` before initial load).
   - `OrkMonoInset` showing `peerId` and `hubUrl` host in `Ork.MonoSm`.
   - Primary action row: `OrkPrimaryPill("Quick send", trailingChevron = true)` launching `QuickSendActivity` (single white pill on this view).
2. **Peers (`OrkHairline` + `OrkSectionLabel("Peers", trailing = "${peers.size}")` with `OrkQuietPill("Refresh", compact = true)`):**
   - Flat `OrkPeerRow(name, id, onClick = { launchQuickSendForPeer })` separated by `OrkHairline`.
   - Empty state: `"No peers reachable right now."` in `Ork.BodySm` `Ork.InkCaption`.
3. **Surfaces (`OrkHairline` + `OrkSectionLabel("Surfaces")`):**
   - Monochrome switches (`OrkMonochromeSwitchRow` separated by `OrkHairline`):
     - `"Direct Share peers"` — `"Show peers in the Android share sheet."`
     - `"Text actions"` — `"Send selected text from any app."`
     - `"Pocket approvals"` — `"Review agent actions from this phone."`
     - `"On-device fx"` — `"Run local agent runtime with your model key."`
   - System access rows (`OrkAccessRow` separated by `OrkHairline`):
     - `"Screen reading"` — `OrkestrateAccessibilityService.statusLine()`, trailing `OrkQuietPill("Settings", compact = true)`
     - `"Notifications"` — `"enabled"` / `"permission not enabled"`, trailing `OrkQuietPill("Settings", compact = true)`
   - **On-device fx configuration drawer:**
     - Shown when `onDeviceFx` is enabled OR expanded via a hairline `"Model configuration"` toggle row (`OrkSectionLabel` / `OrkTextAction`):
     - `OrkField(agentBaseUrl, "Base URL", isMono = true)`
     - `OrkField(agentModel, "Model", isMono = true)`
     - `OrkField(agentApiKey, "API key", isMono = true, isSecret = true)`
4. **Footer (`OrkHairline`):**
   - Row (`SpaceBetween`): `"Orkestrate 0.1.0"` (`Ork.MonoSm` `Ork.InkCaption`) on left, `OrkTextAction("Unpair", destructive = true)` on right.

### 6.3 `MainActivity` — QR Scanner Modal

- Full-bleed `PreviewView` on `Ork.Canvas`.
- `OrkScannerReticle` centered (`220.dp`, `Ork.Bracket` corner marks).
- Top-start `OrkQuietPill("Close", compact = true)` inside `statusBarsPadding()` + `20.dp` padding.
- Bottom centered pill caption `"Align the hub QR code."` inside `navigationBarsPadding()`, or `OrkErrorLine(error)` if camera fails.

### 6.4 `QuickSendActivity` — Instant OS Overlay

Uses `OrkSheetContainer` (`0ms` open, `Ork.Raised`, `navigationBarsPadding()`, `imePadding()`).

1. **Header row:** `"Quick send"` (`Ork.Heading` `Ork.Ink`) + optional `"Replace selection"` (`Ork.Caption` `Ork.InkCaption` when `processTextMode`), right-aligned `OrkTextAction("Close")`.
2. **Horizontal peer pill strip (`OrkPeerPillRow`):**
   - Loads live peers from `MeshClient.agents()` quietly on open, seeded immediately with `initialPeerId`/`initialPeerName` if opened from Direct Share.
   - `"Mesh"` pill (`id = ""`) + one pill per peer. Active pill uses `Ork.FillOnSheet` + `1.dp` `Ork.InkControl` border (not solid white, preserving the single white pill rule for `Send`).
3. **Attached-context strip (when `attachedContext.isNotBlank()`):**
   - `OrkContextStrip(label = if (processTextMode) "Selected text" else "Attached", text = attachedContext, onClear = { attachedContext = "" })`.
4. **Response / Error area:**
   - `OrkErrorLine(error)` when non-blank.
   - When `reply.isNotBlank()`: `OrkMonoInset` / reply block (`12.dp` radius, `Ork.Rule` border) showing `"Reply"` and selectable `Ork.BodySm` `Ork.InkControl` text. If `processTextMode && !processReadOnly`, include `OrkQuietPill("Replace", onSheet = true)` below reply.
5. **Sleek composer bar (`OrkComposerBar`):**
   - Unified `Ork.Tile` rounded bar (`24.dp` corners, `1.dp` `Ork.Rule` / `Ork.ControlEdge` border) with `BasicTextField` (`"Add a note or instruction."` when context is attached, `"Ask the mesh."` otherwise) and trailing `OrkPrimaryPill(text = if (busy) "Sending." else "Send", compact = true)` — the **one solid white pill** on the sheet.
   - Sending dispatches `composerText` if context was cleared, `attachedContext` if composer is blank, or `"$composerText\n\n$attachedContext"` if both are present.

### 6.5 `ApprovalActivity` — On-Glass Approval Sheet

Uses `OrkSheetContainer` (`0ms` open, `Ork.Raised`, `navigationBarsPadding()`).
Safety invariant: approvals complete **only** on a real click on `Approve` or `Deny`.

1. **Heading:** `OrkTwoToneHeading(lead = "Approval needed.", rest = "Review before anything runs.", style = Ork.Title)`
2. **Task ID (`if taskId.isNotBlank()`):** `OrkMonoInset(label = "Task", text = taskId)`
3. **Prompt (`if prompt.isNotBlank()`):** `Ork.Tile` inset (`12.dp` radius, `Ork.Rule` border, max height `220.dp` scrollable) in `Ork.BodySm` `Ork.InkControl`.
4. **Error (`if error.isNotBlank()`):** `OrkErrorLine(error)`
5. **Action row (`12.dp` gap, `Alignment.CenterVertically`):**
   - `OrkPrimaryPill(text = if (busy) "Sending." else "Approve", enabled = !busy, onClick = { decide(true) })` (single white pill)
   - `OrkQuietPill(text = "Deny", enabled = !busy, onSheet = true, onClick = { decide(false) })`
   - Spacer(`weight(1f)`) + `OrkTextAction("Later", onClick = onDone)`
