package space.orkestrate.android

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.orkestrate.android.ui.Ork
import space.orkestrate.android.ui.OrkErrorLine
import space.orkestrate.android.ui.OrkField
import space.orkestrate.android.ui.OrkHairline
import space.orkestrate.android.ui.OrkPrimaryPill
import space.orkestrate.android.ui.OrkQuietPill
import space.orkestrate.android.ui.OrkScannerReticle
import space.orkestrate.android.ui.OrkSectionLabel
import space.orkestrate.android.ui.OrkSheet
import space.orkestrate.android.ui.OrkSwitchRow
import space.orkestrate.android.ui.OrkTextAction
import space.orkestrate.android.ui.OrkTwoToneHeading
import space.orkestrate.android.ui.OrkestrateTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    AgentService.ensureStarted(this)
    handlePairIntent(intent)

    setContent {
      OrkestrateTheme {
        OrkestrateRoot()
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handlePairIntent(intent)
  }

  private fun handlePairIntent(intent: Intent?) {
    val uri = intent?.data ?: return
    if (intent.action != Intent.ACTION_VIEW) return
    val hostUrl = uri.getQueryParameter("url") ?: ""
    val code = uri.getQueryParameter("code") ?: ""
    if (hostUrl.isNotBlank() && code.isNotBlank()) {
      pendingPairUrl.value = hostUrl.trim()
      pendingPairCode.value = code.trim()
    }
  }

  companion object {
    val pendingPairUrl = mutableStateOf<String?>(null)
    val pendingPairCode = mutableStateOf<String?>(null)
  }
}

@Composable
private fun OrkestrateRoot() {
  val ctx = LocalContext.current
  val store = remember { Store(ctx) }
  val scope = rememberCoroutineScope()

  val connectionStatus by RuntimeState.connectionStatus.collectAsState()
  val peerId by RuntimeState.peerId.collectAsState()
  val computerUrl by RuntimeState.computerUrl.collectAsState()
  val agents by RuntimeState.agents.collectAsState()
  val fxState by RuntimeState.fxState.collectAsState()
  val activeTurnSummary by RuntimeState.activeTurnSummary.collectAsState()
  val logs by RuntimeState.logs.collectAsState()

  var showSettings by remember { mutableStateOf(false) }
  var showScanner by remember { mutableStateOf(false) }

  val pairUrl by MainActivity.pendingPairUrl
  val pairCode by MainActivity.pendingPairCode

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Ork.Canvas)
      .statusBarsPadding()
      .navigationBarsPadding()
      .imePadding(),
  ) {
    when {
      showScanner -> ScannerScreen(
        onScanned = { raw ->
          showScanner = false
          val parsed = parsePairPayload(raw)
          if (parsed != null) {
            MainActivity.pendingPairUrl.value = parsed.first
            MainActivity.pendingPairCode.value = parsed.second
          }
        },
        onManual = {
          showScanner = false
          showSettings = true
        },
        onDismiss = { showScanner = false },
      )

      showSettings -> SettingsScreen(
        store = store,
        onBack = { showSettings = false },
        onScanQr = {
          showSettings = false
          showScanner = true
        },
      )

      else -> NodeConsole(
        connectionStatus = connectionStatus,
        peerId = peerId,
        computerUrl = computerUrl,
        agentCount = agents.size,
        remoteAgents = agents,
        fxState = fxState,
        activeTurnSummary = activeTurnSummary,
        model = store.model,
        logs = logs,
        onOpenSettings = { showSettings = true },
        onConnectComputer = { showScanner = true },
      )
    }

    if (!pairUrl.isNullOrBlank() && !pairCode.isNullOrBlank()) {
      var pairing by remember { mutableStateOf(false) }
      var pairErr by remember { mutableStateOf<String?>(null) }
      OrkSheet(
        onDismiss = {
          if (!pairing) {
            MainActivity.pendingPairUrl.value = null
            MainActivity.pendingPairCode.value = null
          }
        },
      ) {
        OrkTwoToneHeading(
          lead = "Connect your computer.",
          rest = Uri.parse(pairUrl).host ?: pairUrl!!,
          style = Ork.Title,
        )
        Spacer(Modifier.height(12.dp))
        Text(text = "Code ${pairCode!!}", style = Ork.MonoSm, color = Ork.InkCaption)
        if (pairErr != null) {
          Spacer(Modifier.height(10.dp))
          OrkErrorLine(pairErr!!)
        }
        Spacer(Modifier.height(20.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          OrkQuietPill(
            text = "Cancel",
            onClick = {
              MainActivity.pendingPairUrl.value = null
              MainActivity.pendingPairCode.value = null
            },
            enabled = !pairing,
            onSheet = true,
          )
          Spacer(Modifier.width(10.dp))
          OrkPrimaryPill(
            text = if (pairing) "Connecting..." else "Connect",
            enabled = !pairing,
            onClick = {
              pairing = true
              pairErr = null
              scope.launch {
                val r = withContext(Dispatchers.IO) {
                  val svc = RuntimeState.activeService
                  if (svc != null) {
                    svc.pairAndConnect(pairUrl!!, pairCode!!)
                  } else {
                    Result.failure(IllegalStateException("Service starting. Try again."))
                  }
                }
                pairing = false
                if (r.isSuccess) {
                  MainActivity.pendingPairUrl.value = null
                  MainActivity.pendingPairCode.value = null
                } else {
                  pairErr = r.exceptionOrNull()?.message ?: "Could not connect"
                }
              }
            },
          )
        }
      }
    }
  }
}

@Composable
private fun NodeConsole(
  connectionStatus: String,
  peerId: String?,
  computerUrl: String?,
  agentCount: Int,
  remoteAgents: List<AgentEntry>,
  fxState: String,
  activeTurnSummary: String?,
  model: String,
  logs: List<ActivityEntry>,
  onOpenSettings: () -> Unit,
  onConnectComputer: () -> Unit,
) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  var testing by remember { mutableStateOf(false) }
  val paired = !computerUrl.isNullOrBlank()
  var resumeTick by remember { mutableStateOf(0) }
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) resumeTick++
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Orkestrate", style = Ork.Heading, color = Ork.Ink, modifier = Modifier.weight(1f))
      OrkQuietPill(text = "Settings", onClick = onOpenSettings, compact = true)
    }

    Spacer(Modifier.height(12.dp))
    OrkSectionLabel("Computer")
    Spacer(Modifier.height(10.dp))
    if (paired) {
      val statusLine = when (connectionStatus) {
        "connected" -> if (!peerId.isNullOrBlank()) "Connected as $peerId" else "Connected"
        "connecting" -> "Connecting..."
        "offline" -> "Offline"
        else -> "Offline"
      }
      Text(text = statusLine, style = Ork.BodySm, color = Ork.Ink)
      Spacer(Modifier.height(6.dp))
      Text(text = computerUrl ?: "", style = Ork.MonoSm, color = Ork.InkCaption)
      Spacer(Modifier.height(6.dp))
      Text(
        text = "$agentCount ${if (agentCount == 1) "agent" else "agents"} on computer",
        style = Ork.MonoSm,
        color = Ork.InkCaption,
      )
      if (remoteAgents.isNotEmpty() && resumeTick >= 0) {
        Spacer(Modifier.height(4.dp))
        Text(
          text = remoteAgents.joinToString(" · ") { it.id },
          style = Ork.MonoSm,
          color = Ork.InkCaption,
        )
      }
    } else {
      OrkQuietPill(text = "Connect your computer", onClick = onConnectComputer)
    }

    OrkHairline(Modifier.padding(vertical = 22.dp))
    OrkSectionLabel("On-device fx")
    Spacer(Modifier.height(10.dp))
    val fxLabel = when (fxState) {
      "running" -> "Running"
      "idle" -> "Ready"
      "needs_key" -> "Needs API key"
      else -> "Paused"
    }
    Text(text = fxLabel, style = Ork.BodySm, color = Ork.Ink)
    Spacer(Modifier.height(6.dp))
    Text(text = model, style = Ork.MonoSm, color = Ork.InkCaption)
    if (fxState == "running" && !activeTurnSummary.isNullOrBlank()) {
      Spacer(Modifier.height(6.dp))
      Text(text = activeTurnSummary, style = Ork.Caption, color = Ork.InkBody)
    }
    Spacer(Modifier.height(12.dp))
    if (fxState == "running") {
      OrkQuietPill(
        text = "Stop",
        destructive = true,
        compact = true,
        onClick = {
          scope.launch(Dispatchers.IO) {
            try { RuntimeState.activeService?.stopFx() } catch (_: Exception) {}
          }
        },
      )
    } else {
      OrkPrimaryPill(
        text = if (testing) "Testing..." else "Test fx",
        enabled = !testing,
        onClick = {
          testing = true
          scope.launch {
            withContext(Dispatchers.IO) {
              try { RuntimeState.activeService?.runTestFx() } catch (_: Exception) {}
            }
            testing = false
          }
        },
        compact = true,
      )
    }

    OrkHairline(Modifier.padding(vertical = 22.dp))
    OrkSectionLabel("Access")
    Spacer(Modifier.height(6.dp))
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        .padding(vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Screen access", style = Ork.BodySm, color = Ork.Ink, modifier = Modifier.weight(1f))
      Text(
        text = if (resumeTick >= 0 && PhoneAccessibilityService.enabled()) "Enabled" else "Off",
        style = Ork.Caption,
        color = Ork.InkCaption,
      )
    }
    OrkHairline()
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        .padding(vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Notifications", style = Ork.BodySm, color = Ork.Ink, modifier = Modifier.weight(1f))
      Text(
        text = if (resumeTick >= 0 && PhoneNotificationListener.enabled()) "Enabled" else "Off",
        style = Ork.Caption,
        color = Ork.InkCaption,
      )
    }

    OrkHairline(Modifier.padding(vertical = 22.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Activity", style = Ork.Caption, color = Ork.InkCaption, modifier = Modifier.weight(1f))
      if (logs.isNotEmpty()) {
        OrkTextAction(text = "Clear", onClick = { RuntimeState.clearLogs() })
      }
    }
    Spacer(Modifier.height(10.dp))
    if (logs.isEmpty()) {
      Text(text = "Waiting for activity.", style = Ork.MonoSm, color = Ork.InkMuted)
    } else {
      val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
      for ((idx, entry) in logs.withIndex()) {
        if (idx > 0) Spacer(Modifier.height(6.dp))
        Text(
          text = "${fmt.format(Date(entry.timeMs))}  [${entry.tag}] ${entry.message}",
          style = Ork.MonoSm,
          color = if (entry.isError) Ork.Destructive else Ork.InkBody,
        )
      }
    }
    Spacer(Modifier.height(28.dp))
  }
}

@Composable
private fun SettingsScreen(
  store: Store,
  onBack: () -> Unit,
  onScanQr: () -> Unit,
) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  val focusManager = LocalFocusManager.current
  BackHandler(onBack = onBack)

  var connected by remember { mutableStateOf(store.connected) }
  var showManual by remember { mutableStateOf(false) }
  var manualUrl by remember { mutableStateOf(store.computerUrl ?: "") }
  var manualCode by remember { mutableStateOf("") }
  var manualErr by remember { mutableStateOf<String?>(null) }
  var pairing by remember { mutableStateOf(false) }

  var onDeviceFx by remember { mutableStateOf(store.onDeviceFx) }
  var apiKey by remember { mutableStateOf(store.apiKey ?: "") }
  var baseUrl by remember { mutableStateOf(store.apiBaseUrl) }
  var model by remember { mutableStateOf(store.model) }
  var savedNote by remember { mutableStateOf(false) }

  var directShare by remember { mutableStateOf(store.directShare) }
  var textActions by remember { mutableStateOf(store.textActions) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(text = "Settings", style = Ork.Title, color = Ork.Ink, modifier = Modifier.weight(1f))
      OrkQuietPill(text = "Done", onClick = onBack, compact = true)
    }

    Spacer(Modifier.height(12.dp))
    OrkSectionLabel("Your computer")
    Spacer(Modifier.height(10.dp))

    if (connected) {
      Text(text = store.computerUrl ?: "", style = Ork.MonoSm, color = Ork.InkControl)
      Spacer(Modifier.height(12.dp))
      OrkQuietPill(
        text = "Disconnect",
        destructive = true,
        compact = true,
        onClick = {
          scope.launch(Dispatchers.IO) {
            try { RuntimeState.activeService?.disconnect() } catch (_: Exception) {
              try { store.clearConnection() } catch (_: Exception) {}
            }
          }
          connected = false
        },
      )
    } else {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OrkPrimaryPill(text = "Scan QR code", onClick = onScanQr, compact = true)
        OrkQuietPill(text = "Enter manually", onClick = { showManual = !showManual }, compact = true)
      }
      if (showManual) {
        Spacer(Modifier.height(14.dp))
        OrkField(value = manualUrl, onValueChange = { manualUrl = it }, label = "Computer URL", placeholder = "https://...", isMono = true)
        Spacer(Modifier.height(10.dp))
        OrkField(value = manualCode, onValueChange = { manualCode = it }, label = "Code", placeholder = "ABCD1234", isMono = true)
        if (manualErr != null) {
          Spacer(Modifier.height(8.dp))
          OrkErrorLine(manualErr!!)
        }
        Spacer(Modifier.height(12.dp))
        OrkQuietPill(
          text = if (pairing) "Connecting..." else "Connect",
          enabled = !pairing && manualUrl.isNotBlank() && manualCode.isNotBlank(),
          compact = true,
          onClick = {
            pairing = true
            manualErr = null
            scope.launch {
              val r = withContext(Dispatchers.IO) {
                val svc = RuntimeState.activeService
                if (svc != null) svc.pairAndConnect(manualUrl, manualCode)
                else Result.failure(IllegalStateException("Service starting. Try again."))
              }
              pairing = false
              if (r.isSuccess) {
                connected = true
              } else {
                manualErr = r.exceptionOrNull()?.message ?: "Could not connect"
              }
            }
          },
        )
      }
    }

    OrkHairline(Modifier.padding(vertical = 22.dp))
    OrkSectionLabel("On-device agent (fx)")
    Spacer(Modifier.height(6.dp))
    OrkSwitchRow(
      label = "Allow computer agents to call fx",
      description = "Runs fx on this phone with screen and app tools only.",
      checked = onDeviceFx,
      onCheckedChange = {
        onDeviceFx = it
        store.onDeviceFx = it
        scope.launch(Dispatchers.IO) {
          try { RuntimeState.activeService?.refreshConfig() } catch (_: Exception) {}
        }
      },
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      OrkQuietPill(
        text = "OpenCode Go",
        compact = true,
        onClick = {
          baseUrl = "https://opencode.ai/zen/go/v1"
          model = "muse-spark-1.3-contributor"
          savedNote = false
        },
      )
      OrkQuietPill(
        text = "OpenRouter",
        compact = true,
        onClick = {
          baseUrl = "https://openrouter.ai/api/v1"
          model = "google/gemini-2.5-flash"
          savedNote = false
        },
      )
      OrkQuietPill(
        text = "Custom",
        compact = true,
        onClick = { savedNote = false },
      )
    }
    Spacer(Modifier.height(10.dp))
    OrkField(value = apiKey, onValueChange = { apiKey = it; savedNote = false }, label = "API key", placeholder = "sk-...", isMono = true, isSecret = true)
    Spacer(Modifier.height(10.dp))
    OrkField(value = model, onValueChange = { model = it; savedNote = false }, label = "Model", placeholder = "google/gemini-2.5-flash", isMono = true)
    Spacer(Modifier.height(10.dp))
    OrkField(value = baseUrl, onValueChange = { baseUrl = it; savedNote = false }, label = "Base URL", placeholder = "https://openrouter.ai/api/v1", isMono = true)
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      OrkQuietPill(
        text = "Save",
        compact = true,
        onClick = {
          store.apiKey = apiKey
          store.model = model
          store.apiBaseUrl = baseUrl
          savedNote = true
          focusManager.clearFocus()
          scope.launch(Dispatchers.IO) {
            try { RuntimeState.activeService?.refreshConfig() } catch (_: Exception) {}
          }
        },
      )
      if (savedNote) {
        Spacer(Modifier.width(12.dp))
        Text(text = "Saved", style = Ork.Caption, color = Ork.InkCaption)
      }
    }

    OrkHairline(Modifier.padding(vertical = 22.dp))
    OrkSectionLabel("Android")
    Spacer(Modifier.height(6.dp))
    OrkSwitchRow(
      label = "Share Sheet contacts",
      description = "Show your agents in Android Share Sheet.",
      checked = directShare,
      onCheckedChange = {
        directShare = it
        store.directShare = it
        if (!it) DirectSharePublisher.clear(ctx) else DirectSharePublisher.publish(ctx, store.cachedAgents)
      },
    )
    OrkHairline()
    OrkSwitchRow(
      label = "Text actions",
      description = "Ask or rewrite selected text from any app.",
      checked = textActions,
      onCheckedChange = {
        textActions = it
        store.textActions = it
      },
    )
    OrkHairline()
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        .padding(vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = "Screen access", style = Ork.BodySm, color = Ork.Ink)
        Text(
          text = if (PhoneAccessibilityService.enabled()) "Enabled" else "Off in Android Settings",
          style = Ork.Caption,
          color = Ork.InkBody,
        )
      }
      Text(text = "Open", style = Ork.Caption, color = Ork.InkCaption)
    }
    OrkHairline()
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        .padding(vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = "Notifications", style = Ork.BodySm, color = Ork.Ink)
        Text(
          text = if (PhoneNotificationListener.enabled()) "Enabled" else "Off in Android Settings",
          style = Ork.Caption,
          color = Ork.InkBody,
        )
      }
      Text(text = "Open", style = Ork.Caption, color = Ork.InkCaption)
    }

    OrkHairline(Modifier.padding(vertical = 18.dp))
    Text(text = "Orkestrate 0.1.3", style = Ork.MonoSm, color = Ork.InkCaption)
    Spacer(Modifier.height(28.dp))
  }
}

@Composable
private fun ScannerScreen(
  onScanned: (String) -> Unit,
  onManual: () -> Unit,
  onDismiss: () -> Unit,
) {
  val ctx = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  BackHandler(onBack = onDismiss)
  var hasCam by remember {
    mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
  }
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> hasCam = ok }

  LaunchedEffect(Unit) {
    if (!hasCam) launcher.launch(Manifest.permission.CAMERA)
  }

  Box(modifier = Modifier.fillMaxSize().background(Ork.Canvas)) {
    if (hasCam) {
      val executor = remember { Executors.newSingleThreadExecutor() }
      DisposableEffect(Unit) { onDispose { executor.shutdown() } }

      AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
          val previewView = PreviewView(c)
          val future = ProcessCameraProvider.getInstance(c)
          future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val reader = MultiFormatReader().apply {
              setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
            }
            @Suppress("DEPRECATION")
            val analysis = ImageAnalysis.Builder()
              .setTargetResolution(Size(1280, 720))
              .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
              .build()
              .also { ia ->
                ia.setAnalyzer(executor) { proxy ->
                  try {
                    val buf = proxy.planes[0].buffer
                    val data = ByteArray(buf.remaining()).also { buf.get(it) }
                    val src = PlanarYUVLuminanceSource(data, proxy.width, proxy.height, 0, 0, proxy.width, proxy.height, false)
                    val res = reader.decodeWithState(BinaryBitmap(HybridBinarizer(src)))
                    if (res.text.isNotBlank()) onScanned(res.text)
                  } catch (_: Exception) {
                  } finally {
                    reader.reset()
                    proxy.close()
                  }
                }
              }
            try {
              provider.unbindAll()
              provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (_: Exception) {}
          }, ContextCompat.getMainExecutor(c))
          previewView
        },
      )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      OrkScannerReticle()
    }

    Column(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OrkTwoToneHeading(
          lead = "Scan code.",
          rest = "Run agents pair on your computer.",
          style = Ork.Title,
          modifier = Modifier.weight(1f),
        )
        OrkQuietPill(text = "Close", onClick = onDismiss, compact = true)
      }
      OrkQuietPill(
        text = "Enter code manually",
        onClick = onManual,
        modifier = Modifier.align(Alignment.CenterHorizontally),
      )
    }
  }
}

private fun parsePairPayload(raw: String): Pair<String, String>? {
  return try {
    val u = Uri.parse(raw.trim())
    val url = u.getQueryParameter("url") ?: return null
    val code = u.getQueryParameter("code") ?: return null
    if (url.isNotBlank() && code.isNotBlank()) url.trim() to code.trim() else null
  } catch (_: Exception) {
    null
  }
}
