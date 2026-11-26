package space.orkestrate.android

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import space.orkestrate.android.ui.Ork
import space.orkestrate.android.ui.OrkComposerBar
import space.orkestrate.android.ui.OrkContextStrip
import space.orkestrate.android.ui.OrkErrorLine
import space.orkestrate.android.ui.OrkHairline
import space.orkestrate.android.ui.OrkPeerItem
import space.orkestrate.android.ui.OrkPeerPillRow
import space.orkestrate.android.ui.OrkQuietPill
import space.orkestrate.android.ui.OrkSheetContainer
import space.orkestrate.android.ui.OrkTextAction
import space.orkestrate.android.ui.OrkestrateTheme

/**
 * Transparent bottom sheet for sharing text into the mesh. Opens
 * instantaneously (0ms animation). Handles:
 *
 * - `ACTION_SEND` (`text/plain`) — share text with a peer.
 * - `ACTION_PROCESS_TEXT` — selection actions; completes in-place
 *   replacement via `EXTRA_PROCESS_TEXT` only after the peer answers.
 * - Direct Share peer shortcuts, the status notification tap, and the
 *   Quick Settings tile.
 */
class QuickSendActivity : ComponentActivity() {

  private var processTextMode = false
  private var intentVersion by mutableIntStateOf(0)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // 0ms: no enter animation.
    @Suppress("DEPRECATION")
    overridePendingTransition(0, 0)
    window.setWindowAnimations(0)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowCompat.getInsetsController(window, window.decorView)?.apply {
      isAppearanceLightStatusBars = false
      isAppearanceLightNavigationBars = false
    }
    handleIntent(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIntent(intent)
  }

  override fun finish() {
    super.finish()
    @Suppress("DEPRECATION")
    overridePendingTransition(0, 0)
  }

  private fun handleIntent(intent: Intent?) {
    processTextMode = intent?.action == Intent.ACTION_PROCESS_TEXT
    val shared = when (intent?.action) {
      Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
      Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString() ?: ""
      else -> ""
    }
    val peerId = intent?.getStringExtra(DirectSharePublisher.EXTRA_PEER_ID) ?: ""
    val peerName = intent?.getStringExtra(DirectSharePublisher.EXTRA_PEER_NAME) ?: ""
    val readOnly = if (Build.VERSION.SDK_INT >= 23) {
      intent?.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false) == true
    } else {
      false
    }
    intentVersion += 1
    val version = intentVersion
    setContent {
      OrkestrateTheme {
        key(version) {
          QuickSendSheet(
            initialText = shared,
            initialPeerId = peerId,
            initialPeerName = peerName,
            processTextMode = processTextMode,
            processReadOnly = readOnly,
            onReplace = { replacement ->
              setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, replacement))
              finish()
            },
            onClose = { finish() },
          )
        }
      }
    }
  }
}

@Composable
private fun QuickSendSheet(
  initialText: String,
  initialPeerId: String,
  initialPeerName: String,
  processTextMode: Boolean,
  processReadOnly: Boolean,
  onReplace: (String) -> Unit,
  onClose: () -> Unit,
) {
  val ctx = LocalContext.current
  val store = remember { Store(ctx) }
  var attachedContext by remember { mutableStateOf(initialText) }
  var composerText by remember { mutableStateOf("") }
  var peerId by remember { mutableStateOf(initialPeerId) }
  var peers by remember {
    mutableStateOf(
      if (initialPeerId.isNotBlank()) {
        listOf(OrkPeerItem(id = initialPeerId, name = initialPeerName.ifBlank { initialPeerId }))
      } else {
        emptyList()
      },
    )
  }
  var busy by remember { mutableStateOf(false) }
  var reply by remember { mutableStateOf("") }
  var error by remember { mutableStateOf("") }

  LaunchedEffect(store.paired, store.hubUrl) {
    if (!store.paired) return@LaunchedEffect
    Thread {
      try {
        val client = MeshClient(store.hubUrl ?: "", store.peerId, store.token)
        val arr = client.agents().optJSONArray("agents")
        val loaded = buildList {
          if (arr != null) {
            for (i in 0 until arr.length()) {
              val obj = arr.optJSONObject(i) ?: continue
              val id = obj.optString("id")
              if (id.isNotBlank()) {
                add(OrkPeerItem(id = id, name = obj.optString("name", id)))
              }
            }
          }
          if (initialPeerId.isNotBlank() && none { it.id == initialPeerId }) {
            add(0, OrkPeerItem(id = initialPeerId, name = initialPeerName.ifBlank { initialPeerId }))
          }
        }
        (ctx as? ComponentActivity)?.runOnUiThread { peers = loaded }
      } catch (_: Exception) {
        // Keep seeded peer list if hub is unreachable right now.
      }
    }.apply { isDaemon = true }.start()
  }

  fun send() {
    val payload = when {
      composerText.isNotBlank() && attachedContext.isNotBlank() -> "$composerText\n\n$attachedContext"
      composerText.isNotBlank() -> composerText
      else -> attachedContext
    }
    if (payload.isBlank() || busy) return
    if (!store.paired) {
      error = "Pair with a hub first."
      return
    }
    busy = true
    error = ""
    reply = ""
    Thread {
      try {
        val client = MeshClient(store.hubUrl ?: "", store.peerId, store.token)
        val answer = if (peerId.isNotBlank()) {
          val session = client.openSession(peerId)
          val sid = session.optString("sessionId", session.optString("id", ""))
          val res = client.sendToSession(sid, payload)
          res.optString("message", res.optString("result", res.toString()))
        } else {
          val res = client.ask(payload)
          res.optString("message", res.optString("result", res.toString()))
        }
        (ctx as? ComponentActivity)?.runOnUiThread {
          reply = answer
          busy = false
        }
      } catch (e: Exception) {
        (ctx as? ComponentActivity)?.runOnUiThread {
          error = e.message ?: "Send failed."
          busy = false
        }
      }
    }.apply { isDaemon = true }.start()
  }

  val contextLabel = when {
    processTextMode && processReadOnly -> "Selected text (read-only)"
    processTextMode -> "Selected text"
    attachedContext.trimStart().let { it.startsWith("http://") || it.startsWith("https://") } -> "URL"
    else -> "Attached"
  }
  val composerPlaceholder = if (attachedContext.isNotBlank()) {
    "Add a note or instruction."
  } else {
    "Ask the mesh."
  }

  OrkSheetContainer(onDismiss = onClose) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Quick send", style = Ork.Heading, color = Ork.Ink)
        if (processTextMode) {
          Text(
            text = if (processReadOnly) "Read-only selection" else "Replace selection",
            style = Ork.Caption,
            color = Ork.InkCaption,
            modifier = Modifier.padding(top = 2.dp),
          )
        }
      }
      OrkTextAction(text = "Close", onClick = onClose)
    }

    Spacer(Modifier.height(Ork.Space.sm))

    OrkPeerPillRow(
      peers = peers,
      selectedPeerId = peerId,
      onSelect = { selected -> peerId = selected?.id ?: "" },
      includeMeshOption = true,
      meshLabel = "Mesh",
      isMono = true,
    )

    if (!store.paired) {
      Text(
        text = "No hub paired yet. Pair in Orkestrate to reach peers.",
        style = Ork.Caption,
        color = Ork.InkCaption,
        modifier = Modifier.padding(top = Ork.Space.tight),
      )
    }

    if (attachedContext.isNotBlank() || error.isNotBlank() || reply.isNotBlank()) {
      Spacer(Modifier.height(Ork.Space.sm))
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f, fill = false)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Ork.Space.sm),
      ) {
        if (attachedContext.isNotBlank()) {
          OrkContextStrip(
            label = contextLabel,
            text = attachedContext,
            onClear = { attachedContext = "" },
          )
        }
        if (error.isNotBlank()) {
          OrkErrorLine(message = error)
        }
        if (reply.isNotBlank()) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(Ork.Control)
              .background(Ork.Tile)
              .border(1.dp, Ork.Rule, Ork.Control)
              .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(Ork.Space.xs),
          ) {
            Text("Reply", style = Ork.Caption, color = Ork.InkCaption)
            SelectionContainer {
              Text(reply, style = Ork.BodySm, color = Ork.InkControl)
            }
          }
          if (processTextMode && !processReadOnly) {
            OrkQuietPill(
              text = "Replace",
              onClick = { onReplace(reply) },
              compact = true,
              onSheet = true,
            )
          }
        }
      }
    }

    Spacer(Modifier.height(Ork.Space.near))
    OrkHairline()
    Spacer(Modifier.height(Ork.Space.sm))

    OrkComposerBar(
      value = composerText,
      onValueChange = { composerText = it },
      placeholder = composerPlaceholder,
      actionText = if (busy) "Sending." else "Send",
      actionEnabled = !busy && (composerText.isNotBlank() || attachedContext.isNotBlank()),
      onAction = { send() },
    )
  }
}
