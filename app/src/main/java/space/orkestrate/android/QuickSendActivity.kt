package space.orkestrate.android

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.orkestrate.android.ui.Ork
import space.orkestrate.android.ui.OrkAgentPillRow
import space.orkestrate.android.ui.OrkComposerBar
import space.orkestrate.android.ui.OrkContextStrip
import space.orkestrate.android.ui.OrkErrorLine
import space.orkestrate.android.ui.OrkQuietPill
import space.orkestrate.android.ui.OrkSheet
import space.orkestrate.android.ui.OrkTextAction
import space.orkestrate.android.ui.OrkestrateTheme

class QuickSendActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    overridePendingTransition(0, 0)

    val initialPeer = intent.getStringExtra(EXTRA_PEER_ID)?.trim().orEmpty()
    val isProcessText = intent.action == Intent.ACTION_PROCESS_TEXT
    val readOnly = intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
    val attached = when (intent.action) {
      Intent.ACTION_SEND -> {
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (text.isNotBlank()) {
          text
        } else {
          val stream = if (intent.hasExtra(Intent.EXTRA_STREAM)) intent.getParcelableExtra<android.os.Parcelable>(Intent.EXTRA_STREAM) else null
          val uriStr = stream?.toString().orEmpty()
          if (uriStr.isNotBlank()) {
            val last = try { android.net.Uri.parse(uriStr).lastPathSegment } catch (_: Exception) { null }
            "Shared item: ${last?.takeIf { it.isNotBlank() } ?: uriStr}"
          } else {
            ""
          }
        }
      }
      Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
      else -> ""
    }

    setContent {
      OrkestrateTheme {
        val store = remember { Store(this) }
        val scope = rememberCoroutineScope()
        var agents by remember {
          mutableStateOf(
            listOf(AgentEntry("phone", "This phone (fx)")) +
              if (store.connected) store.cachedAgents.filter { it.id != "phone" } else emptyList()
          )
        }
        var selected by remember {
          mutableStateOf(initialPeer.ifBlank { agents.first().id })
        }
        var contextText by remember { mutableStateOf(attached) }
        var note by remember { mutableStateOf("") }
        var sending by remember { mutableStateOf(false) }
        var replyText by remember { mutableStateOf<String?>(null) }
        var errText by remember { mutableStateOf<String?>(null) }
        var sessions by remember { mutableStateOf(emptyMap<String, String>()) }

        LaunchedEffect(Unit) {
          AgentService.ensureStarted(this@QuickSendActivity)
          if (store.connected) {
            withContext(Dispatchers.IO) {
              try { RuntimeState.activeService?.listAgents() } catch (_: Exception) {}
            }
            val fresh = RuntimeState.agents.value.ifEmpty { store.cachedAgents }
            agents = listOf(AgentEntry("phone", "This phone (fx)")) + fresh.filter { it.id != "phone" }
          }
        }

        OrkSheet(onDismiss = { finish() }) {
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = "Ask", style = Ork.Heading, color = Ork.Ink, modifier = Modifier.weight(1f))
            if (isProcessText && !readOnly) {
              Text(text = "Replace", style = Ork.Caption, color = Ork.InkCaption)
            }
            OrkTextAction(text = "Close", onClick = { finish() })
          }
          Spacer(Modifier.height(10.dp))
          OrkAgentPillRow(agents = agents, selectedId = selected, onSelect = { selected = it })

          if (contextText.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            OrkContextStrip(
              label = if (isProcessText) "Selected text" else "Shared",
              text = contextText,
              onClear = { contextText = "" },
            )
          }

          if (replyText != null) {
            Spacer(Modifier.height(12.dp))
            OrkContextStrip(label = selected, text = replyText!!)
            if (isProcessText && !readOnly) {
              Spacer(Modifier.height(10.dp))
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OrkQuietPill(
                  text = "Replace text",
                  onSheet = true,
                  compact = true,
                  onClick = {
                    setResult(Activity.RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, replyText))
                    finish()
                  },
                )
              }
            }
          }

          if (errText != null) {
            Spacer(Modifier.height(10.dp))
            OrkErrorLine(errText!!)
          }

          Spacer(Modifier.height(14.dp))
          OrkComposerBar(
            value = note,
            onValueChange = { note = it },
            placeholder = if (contextText.isNotEmpty()) "Add instruction (optional)..." else "Ask $selected...",
            sending = sending,
            onSend = {
              val fullPrompt = listOf(note.trim(), contextText.trim()).filter { it.isNotEmpty() }.joinToString("\n\n")
              if (fullPrompt.isEmpty() || sending) return@OrkComposerBar
              sending = true
              errText = null
              scope.launch {
                val target = selected
                val res = withContext(Dispatchers.IO) {
                  val svc = RuntimeState.activeService
                  if (svc != null) {
                    svc.ask(target, fullPrompt, sessions[target])
                  } else {
                    AgentService.ensureStarted(this@QuickSendActivity)
                    val svc2 = RuntimeState.activeService
                    if (svc2 != null) {
                      svc2.ask(target, fullPrompt, sessions[target])
                    } else {
                      val mcp = LocalMcpServer(this@QuickSendActivity, store)
                      try {
                        val fx = FxRuntime(this@QuickSendActivity, store, mcp)
                        if (target == "phone") {
                          val r = fx.askLocal(fullPrompt)
                          AskReply(r.ok, r.text, r.sessionId)
                        } else {
                          AgentsLink(this@QuickSendActivity, store, fx, mcp).ask(target, fullPrompt, sessions[target])
                        }
                      } finally {
                        mcp.stop()
                      }
                    }
                  }
                }
                sending = false
                if (!res.ok) {
                  errText = res.text
                } else if (isProcessText && !readOnly) {
                  if (!res.sessionId.isNullOrBlank()) {
                    sessions = sessions + (target to res.sessionId)
                  }
                  replyText = res.text
                } else {
                  if (!res.sessionId.isNullOrBlank()) {
                    sessions = sessions + (target to res.sessionId)
                  }
                  NotificationController.notifyReply(this@QuickSendActivity, selected, res.text, res.sessionId)
                  finish()
                }
              }
            },
          )
        }
      }
    }
  }

  override fun finish() {
    super.finish()
    overridePendingTransition(0, 0)
  }

  companion object {
    const val EXTRA_PEER_ID = "peer_id"
  }
}
