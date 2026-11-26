package space.orkestrate.android

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import space.orkestrate.android.ui.Ork
import space.orkestrate.android.ui.OrkAccessRow
import space.orkestrate.android.ui.OrkErrorLine
import space.orkestrate.android.ui.OrkField
import space.orkestrate.android.ui.OrkHairline
import space.orkestrate.android.ui.OrkMonoInset
import space.orkestrate.android.ui.OrkMonochromeSwitchRow
import space.orkestrate.android.ui.OrkPeerItem
import space.orkestrate.android.ui.OrkPeerRow
import space.orkestrate.android.ui.OrkPrimaryPill
import space.orkestrate.android.ui.OrkQuietPill
import space.orkestrate.android.ui.OrkScannerReticle
import space.orkestrate.android.ui.OrkSectionLabel
import space.orkestrate.android.ui.OrkTextAction
import space.orkestrate.android.ui.OrkTwoToneHeading
import space.orkestrate.android.ui.OrkestrateTheme
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      OrkestrateTheme {
        var showScanner by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().background(Ork.Canvas)) {
          if (showScanner) {
            ScannerScreen(
              onScanned = { raw ->
                showScanner = false
                if (raw.isNotBlank()) applyScannedPayload(raw)
              },
              onDismiss = { showScanner = false },
            )
          } else {
            HomeScreen(onScan = { showScanner = true })
          }
        }
      }
    }
    handlePairIntent(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handlePairIntent(intent)
  }

  private fun handlePairIntent(intent: Intent?) {
    val uri = intent?.data ?: return
    if (intent.action != Intent.ACTION_VIEW) return
    // orkestrate://pair?hub=...&code=... or agents://pair
    val hub = uri.getQueryParameter("hub")
    val code = uri.getQueryParameter("code")
    if (!hub.isNullOrBlank()) pendingHub.value = hub
    if (!code.isNullOrBlank()) pendingCode.value = code
  }

  private fun applyScannedPayload(raw: String) {
    val trimmed = raw.trim()
    if (trimmed.contains("://")) {
      try {
        val uri = Uri.parse(trimmed)
        val hub = uri.getQueryParameter("hub")
        val code = uri.getQueryParameter("code")
        if (!hub.isNullOrBlank()) pendingHub.value = hub
        if (!code.isNullOrBlank()) {
          pendingCode.value = code
          return
        }
      } catch (_: Exception) {
      }
    }
    pendingCode.value = extractCode(trimmed)
  }

  companion object {
    val pendingHub = mutableStateOf("")
    val pendingCode = mutableStateOf("")
  }
}

@Composable
private fun HomeScreen(onScan: () -> Unit) {
  val ctx = LocalContext.current
  val store = remember { Store(ctx) }
  var paired by remember { mutableStateOf(store.paired) }

  var hub by remember { mutableStateOf(MainActivity.pendingHub.value.ifBlank { store.hubUrl ?: "" }) }
  var code by remember { mutableStateOf(MainActivity.pendingCode.value) }
  var pairing by remember { mutableStateOf(false) }
  var status by remember { mutableStateOf("") }
  var error by remember { mutableStateOf("") }

  var peers by remember { mutableStateOf(emptyList<OrkPeerItem>()) }
  var peersLoaded by remember { mutableStateOf(false) }
  var refreshingPeers by remember { mutableStateOf(false) }

  var directShare by remember { mutableStateOf(store.directShare) }
  var textActions by remember { mutableStateOf(store.textActions) }
  var pocketApprovals by remember { mutableStateOf(store.pocketApprovals) }
  var onDeviceFx by remember { mutableStateOf(store.onDeviceFx) }
  var fxDrawerOpen by remember { mutableStateOf(store.onDeviceFx) }
  var agentBaseUrl by remember { mutableStateOf(store.agentBaseUrl) }
  var agentModel by remember { mutableStateOf(store.agentModel) }
  var agentApiKey by remember { mutableStateOf(store.agentApiKey ?: "") }

  // Sync deep-link or QR updates into form state.
  val incomingHub = MainActivity.pendingHub.value
  val incomingCode = MainActivity.pendingCode.value
  LaunchedEffect(incomingHub) {
    if (incomingHub.isNotBlank()) hub = incomingHub
  }
  LaunchedEffect(incomingCode) {
    if (incomingCode.isNotBlank()) code = incomingCode
  }

  val cameraPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) onScan() else error = "Camera permission is required to scan QR codes."
  }

  fun refreshPeers() {
    if (!store.paired || refreshingPeers) return
    refreshingPeers = true
    error = ""
    Thread {
      try {
        val client = MeshClient(store.hubUrl ?: "", store.peerId, store.token)
        val res = client.agents()
        val arr = res.optJSONArray("agents")
        val list = ArrayList<OrkPeerItem>()
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val id = p.optString("id")
            if (id.isBlank()) continue
            val name = p.optString("name", id)
            list.add(OrkPeerItem(id = id, name = name))
          }
        }
        peers = list
        peersLoaded = true
      } catch (e: Exception) {
        error = e.message ?: "Could not load peers."
      } finally {
        refreshingPeers = false
      }
    }.apply { isDaemon = true }.start()
  }

  fun pair() {
    val cleanHub = hub.trim()
    val cleanCode = code.trim()
    if (cleanHub.isBlank() || cleanCode.isBlank() || pairing) return
    pairing = true
    error = ""
    status = "Pairing."
    Thread {
      try {
        val client = MeshClient(cleanHub, deviceName = Build.MODEL)
        val res = client.pair(cleanCode)
        store.hubUrl = cleanHub
        store.peerId = res.optString("peerId", client.peerId)
        store.token = res.optString("token", client.token)
        MeshService.start(ctx)
        status = ""
        paired = store.paired
        if (paired) refreshPeers()
      } catch (e: Exception) {
        status = ""
        error = e.message ?: "Pairing failed."
      } finally {
        pairing = false
      }
    }.apply { isDaemon = true }.start()
  }

  LaunchedEffect(paired) {
    if (paired) refreshPeers()
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Ork.Canvas)
      .statusBarsPadding()
      .navigationBarsPadding()
      .imePadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = Ork.Space.screenGutter)
      .padding(top = Ork.Space.near, bottom = Ork.Space.section),
  ) {
    if (!paired) {
      UnpairedContent(
        hub = hub,
        onHubChange = {
          hub = it
          MainActivity.pendingHub.value = it
          error = ""
        },
        code = code,
        onCodeChange = {
          code = it
          MainActivity.pendingCode.value = it
          error = ""
        },
        pairing = pairing,
        status = status,
        error = error,
        onPair = ::pair,
        onScanQr = {
          error = ""
          if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            onScan()
          } else {
            cameraPerm.launch(Manifest.permission.CAMERA)
          }
        },
      )
    } else {
      PairedContent(
        store = store,
        peers = peers,
        peersLoaded = peersLoaded,
        refreshingPeers = refreshingPeers,
        error = error,
        directShare = directShare,
        onDirectShareChange = { directShare = it; store.directShare = it },
        textActions = textActions,
        onTextActionsChange = { textActions = it; store.textActions = it },
        pocketApprovals = pocketApprovals,
        onPocketApprovalsChange = { pocketApprovals = it; store.pocketApprovals = it },
        onDeviceFx = onDeviceFx,
        onDeviceFxChange = {
          onDeviceFx = it
          store.onDeviceFx = it
          if (it) fxDrawerOpen = true
        },
        fxDrawerOpen = fxDrawerOpen,
        onToggleFxDrawer = { fxDrawerOpen = !fxDrawerOpen },
        agentBaseUrl = agentBaseUrl,
        onAgentBaseUrlChange = { agentBaseUrl = it; store.agentBaseUrl = it },
        agentModel = agentModel,
        onAgentModelChange = { agentModel = it; store.agentModel = it },
        agentApiKey = agentApiKey,
        onAgentApiKeyChange = { agentApiKey = it; store.agentApiKey = it.ifBlank { null } },
        onRefreshPeers = ::refreshPeers,
        onQuickSend = { peer -> launchQuickSend(ctx, peer?.id, peer?.name) },
        onOpenAccessibilitySettings = {
          ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        },
        onOpenNotificationSettings = {
          ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        },
        onUnpair = {
          store.clearPairing()
          peers = emptyList()
          peersLoaded = false
          error = ""
          status = ""
          paired = false
        },
      )
    }
  }
}

@Composable
private fun UnpairedContent(
  hub: String,
  onHubChange: (String) -> Unit,
  code: String,
  onCodeChange: (String) -> Unit,
  pairing: Boolean,
  status: String,
  error: String,
  onPair: () -> Unit,
  onScanQr: () -> Unit,
) {
  OrkTwoToneHeading(
    lead = "Orkestrate on Android.",
    rest = "Pair once, reach every peer.",
  )

  Spacer(Modifier.height(Ork.Space.section))

  OrkSectionLabel("Connect")
  Spacer(Modifier.height(Ork.Space.near))

  OrkField(
    value = hub,
    onValueChange = onHubChange,
    label = "Hub URL",
    placeholder = "https://hub.example",
    isMono = true,
  )
  Spacer(Modifier.height(Ork.Space.sm))
  OrkField(
    value = code,
    onValueChange = onCodeChange,
    label = "Pair code",
    placeholder = "ABCD-1234",
    isMono = true,
  )

  Spacer(Modifier.height(Ork.Space.near))

  Row(horizontalArrangement = Arrangement.spacedBy(Ork.Space.sm)) {
    OrkPrimaryPill(
      text = if (pairing) "Pairing." else "Pair",
      enabled = !pairing && hub.isNotBlank() && code.isNotBlank(),
      onClick = onPair,
    )
    OrkQuietPill(
      text = "Scan QR",
      enabled = !pairing,
      onClick = onScanQr,
    )
  }

  if (error.isNotBlank()) {
    Spacer(Modifier.height(Ork.Space.sm))
    OrkErrorLine(error)
  } else if (status.isNotBlank()) {
    Spacer(Modifier.height(Ork.Space.sm))
    Text(text = status, style = Ork.BodySm, color = Ork.InkBody)
  }

  OrkHairline(modifier = Modifier.padding(vertical = Ork.Space.screenGutter))

  OrkMonoInset(
    label = "Mesh",
    text = "No hub paired yet. Pair to list peers and surfaces.",
  )

  OrkHairline(modifier = Modifier.padding(vertical = Ork.Space.screenGutter))

  Text(text = "Orkestrate 0.1.0", style = Ork.MonoSm, color = Ork.InkCaption)
}

@Composable
private fun PairedContent(
  store: Store,
  peers: List<OrkPeerItem>,
  peersLoaded: Boolean,
  refreshingPeers: Boolean,
  error: String,
  directShare: Boolean,
  onDirectShareChange: (Boolean) -> Unit,
  textActions: Boolean,
  onTextActionsChange: (Boolean) -> Unit,
  pocketApprovals: Boolean,
  onPocketApprovalsChange: (Boolean) -> Unit,
  onDeviceFx: Boolean,
  onDeviceFxChange: (Boolean) -> Unit,
  fxDrawerOpen: Boolean,
  onToggleFxDrawer: () -> Unit,
  agentBaseUrl: String,
  onAgentBaseUrlChange: (String) -> Unit,
  agentModel: String,
  onAgentModelChange: (String) -> Unit,
  agentApiKey: String,
  onAgentApiKeyChange: (String) -> Unit,
  onRefreshPeers: () -> Unit,
  onQuickSend: (OrkPeerItem?) -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onOpenNotificationSettings: () -> Unit,
  onUnpair: () -> Unit,
) {
  val peerSummary = when {
    !peersLoaded -> "Refresh to check peers."
    peers.size == 1 -> "1 peer reachable."
    else -> "${peers.size} peers reachable."
  }

  OrkTwoToneHeading(
    lead = "Connected to mesh.",
    rest = peerSummary,
  )

  Spacer(Modifier.height(Ork.Space.near))

  OrkMonoInset(
    label = hubHost(store.hubUrl),
    text = store.peerId.orEmpty().ifBlank { "paired" },
  )

  Spacer(Modifier.height(Ork.Space.near))

  OrkPrimaryPill(
    text = "Quick send",
    trailingChevron = true,
    onClick = { onQuickSend(null) },
  )

  if (error.isNotBlank()) {
    Spacer(Modifier.height(Ork.Space.sm))
    OrkErrorLine(error)
  }

  OrkHairline(modifier = Modifier.padding(top = Ork.Space.section, bottom = Ork.Space.near))

  OrkSectionLabel(
    title = "Peers",
    trailingCount = if (peersLoaded) "${peers.size}" else null,
    action = {
      OrkQuietPill(
        text = if (refreshingPeers) "Refreshing." else "Refresh",
        compact = true,
        enabled = !refreshingPeers,
        onClick = onRefreshPeers,
      )
    },
  )

  Spacer(Modifier.height(Ork.Space.tight))

  if (peers.isEmpty()) {
    Text(
      text = if (peersLoaded) "No peers reachable right now." else "Loading peers.",
      style = Ork.BodySm,
      color = Ork.InkCaption,
      modifier = Modifier.padding(vertical = Ork.Space.sm),
    )
  } else {
    peers.forEachIndexed { index, peer ->
      if (index > 0) OrkHairline()
      OrkPeerRow(
        name = peer.name,
        id = peer.id,
        onClick = { onQuickSend(peer) },
      )
    }
  }

  OrkHairline(modifier = Modifier.padding(top = Ork.Space.section, bottom = Ork.Space.near))

  OrkSectionLabel("Surfaces")
  Spacer(Modifier.height(Ork.Space.tight))

  OrkMonochromeSwitchRow(
    label = "Direct Share peers",
    description = "Show peers in the Android share sheet.",
    checked = directShare,
    onCheckedChange = onDirectShareChange,
  )
  OrkHairline()
  OrkMonochromeSwitchRow(
    label = "Text actions",
    description = "Send selected text from any app.",
    checked = textActions,
    onCheckedChange = onTextActionsChange,
  )
  OrkHairline()
  OrkMonochromeSwitchRow(
    label = "Pocket approvals",
    description = "Review agent actions from this phone.",
    checked = pocketApprovals,
    onCheckedChange = onPocketApprovalsChange,
  )
  OrkHairline()
  OrkMonochromeSwitchRow(
    label = "On-device fx",
    description = "Run local agent runtime with your model key.",
    checked = onDeviceFx,
    onCheckedChange = onDeviceFxChange,
  )
  OrkHairline()

  OrkAccessRow(
    title = "Screen reading",
    status = OrkestrateAccessibilityService.statusLine(),
    actionLabel = "Settings",
    onAction = onOpenAccessibilitySettings,
  )
  OrkHairline()
  OrkAccessRow(
    title = "Notifications",
    status = if (OrkestrateNotificationListener.connected) "enabled" else "permission not enabled",
    actionLabel = "Settings",
    onAction = onOpenNotificationSettings,
  )
  OrkHairline()

  val showFxDrawer = fxDrawerOpen
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(role = Role.Button, onClick = onToggleFxDrawer)
      .padding(vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = "Model configuration", style = Ork.Body, color = Ork.Ink)
    OrkTextAction(
      text = if (showFxDrawer) "Hide" else "Configure",
      onClick = onToggleFxDrawer,
    )
  }

  if (showFxDrawer) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(top = Ork.Space.tight, bottom = Ork.Space.sm),
      verticalArrangement = Arrangement.spacedBy(Ork.Space.sm),
    ) {
      OrkField(
        value = agentBaseUrl,
        onValueChange = onAgentBaseUrlChange,
        label = "Base URL",
        isMono = true,
      )
      OrkField(
        value = agentModel,
        onValueChange = onAgentModelChange,
        label = "Model",
        isMono = true,
      )
      OrkField(
        value = agentApiKey,
        onValueChange = onAgentApiKeyChange,
        label = "API key",
        isMono = true,
        isSecret = true,
      )
    }
  }

  OrkHairline(modifier = Modifier.padding(top = Ork.Space.section, bottom = Ork.Space.near))

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = "Orkestrate 0.1.0", style = Ork.MonoSm, color = Ork.InkCaption)
    OrkTextAction(text = "Unpair", destructive = true, onClick = onUnpair)
  }
}

@Composable
private fun ScannerScreen(
  onScanned: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val lifecycle = LocalLifecycleOwner.current
  var error by remember { mutableStateOf("") }
  val analysisExec = remember { Executors.newSingleThreadExecutor() }
  val mainHandler = remember { Handler(Looper.getMainLooper()) }

  Box(Modifier.fillMaxSize().background(Ork.Canvas)) {
    AndroidView(
      factory = { c ->
        PreviewView(c).also { preview ->
          val future = ProcessCameraProvider.getInstance(c)
          future.addListener({
            try {
              val provider = future.get()
              val previewUse = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
              val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
              val reader = MultiFormatReader()
              var done = false
              analysis.setAnalyzer(analysisExec) { image ->
                if (done) {
                  image.close()
                  return@setAnalyzer
                }
                try {
                  val plane = image.planes[0]
                  val buf = plane.buffer
                  val bytes = ByteArray(buf.remaining())
                  buf.get(bytes)
                  val source = PlanarYUVLuminanceSource(
                    bytes,
                    image.width,
                    image.height,
                    0,
                    0,
                    image.width,
                    image.height,
                    false,
                  )
                  val result = reader.decode(BinaryBitmap(HybridBinarizer(source)))
                  done = true
                  val text = result.text
                  mainHandler.post { onScanned(text) }
                } catch (_: Exception) {
                } finally {
                  image.close()
                }
              }
              provider.unbindAll()
              provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, previewUse, analysis)
            } catch (e: Exception) {
              error = e.message ?: "Camera failed."
            }
          }, ContextCompat.getMainExecutor(c))
        }
      },
      modifier = Modifier.fillMaxSize(),
    )

    OrkScannerReticle(modifier = Modifier.align(Alignment.Center))

    OrkQuietPill(
      text = "Close",
      compact = true,
      onClick = onDismiss,
      modifier = Modifier
        .align(Alignment.TopStart)
        .statusBarsPadding()
        .padding(Ork.Space.sheetGutter),
    )

    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(Ork.Space.screenGutter),
    ) {
      if (error.isNotBlank()) {
        Box(
          modifier = Modifier
            .clip(Ork.Control)
            .background(Ork.Raised)
            .border(1.dp, Ork.Rule, Ork.Control)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
          OrkErrorLine(error)
        }
      } else {
        Box(
          modifier = Modifier
            .clip(Ork.Pill)
            .background(Ork.Raised)
            .border(1.dp, Ork.Rule, Ork.Pill)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        ) {
          Text(
            text = "Align the hub QR code.",
            style = Ork.Caption,
            color = Ork.InkControl,
          )
        }
      }
    }
  }
}

private fun launchQuickSend(ctx: Context, peerId: String? = null, peerName: String? = null) {
  val intent = Intent(ctx, QuickSendActivity::class.java).apply {
    if (!peerId.isNullOrBlank()) putExtra(DirectSharePublisher.EXTRA_PEER_ID, peerId)
    if (!peerName.isNullOrBlank()) putExtra(DirectSharePublisher.EXTRA_PEER_NAME, peerName)
  }
  ctx.startActivity(intent)
}

private fun hubHost(hubUrl: String?): String {
  val raw = hubUrl?.trim().orEmpty()
  if (raw.isBlank()) return "Mesh"
  return try {
    Uri.parse(raw).host?.takeIf { it.isNotBlank() } ?: raw
  } catch (_: Exception) {
    raw
  }
}

/** Accepts a raw code or a pair URL carrying hub + code params. */
fun extractCode(text: String): String {
  val t = text.trim()
  if (!t.contains("://")) return t
  return try {
    val uri = Uri.parse(t)
    uri.getQueryParameter("code") ?: t
  } catch (_: Exception) {
    t
  }
}
