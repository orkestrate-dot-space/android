package space.orkestrate.android

import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import org.json.JSONObject
import space.orkestrate.android.ui.Ork
import space.orkestrate.android.ui.OrkErrorLine
import space.orkestrate.android.ui.OrkHairline
import space.orkestrate.android.ui.OrkMonoInset
import space.orkestrate.android.ui.OrkPrimaryPill
import space.orkestrate.android.ui.OrkQuietPill
import space.orkestrate.android.ui.OrkSheetContainer
import space.orkestrate.android.ui.OrkTextAction
import space.orkestrate.android.ui.OrkTwoToneHeading
import space.orkestrate.android.ui.OrkestrateTheme
import java.util.concurrent.ConcurrentHashMap

/**
 * On-glass approval and reader sheet for `needs_input` tasks.
 *
 * SAFETY: an approval completes ONLY through a real user click/touch event
 * on the Approve/Deny buttons below. There is no API endpoint, no exported
 * intent action, and no static `complete()` method that finishes an
 * approval. Touches are observed via [onTouchEvent] purely to record that a
 * human is present; the decision still requires the button tap.
 */
class ApprovalActivity : ComponentActivity() {

  private var humanTouchSeen = false

  override fun onTouchEvent(event: MotionEvent?): Boolean {
    if (event?.action == MotionEvent.ACTION_DOWN) humanTouchSeen = true
    return super.onTouchEvent(event)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    @Suppress("DEPRECATION")
    overridePendingTransition(0, 0)
    window.setWindowAnimations(0)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowCompat.getInsetsController(window, window.decorView)?.apply {
      isAppearanceLightStatusBars = false
      isAppearanceLightNavigationBars = false
    }
    val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: ""
    setContent {
      OrkestrateTheme {
        ApprovalSheet(taskId = taskId, onDone = { finish() })
      }
    }
  }

  override fun finish() {
    super.finish()
    @Suppress("DEPRECATION")
    overridePendingTransition(0, 0)
  }

  companion object {
    const val EXTRA_TASK_ID = "taskId"

    private val pendingPrompts = ConcurrentHashMap<String, String>()
    private val pendingSessions = ConcurrentHashMap<String, String>()

    /** Queues prompt text for a task. Never completes anything. */
    fun pending(taskId: String, prompt: String, sessionId: String) {
      if (taskId.isBlank()) return
      pendingPrompts[taskId] = prompt
      if (sessionId.isNotBlank()) pendingSessions[taskId] = sessionId
    }

    fun promptFor(taskId: String): String = pendingPrompts[taskId] ?: ""
    fun sessionFor(taskId: String): String = pendingSessions[taskId] ?: ""
    fun clear(taskId: String) {
      pendingPrompts.remove(taskId)
      pendingSessions.remove(taskId)
    }
  }
}

@Composable
private fun ApprovalSheet(taskId: String, onDone: () -> Unit) {
  val ctx = LocalContext.current
  val store = remember { Store(ctx) }
  var busy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf("") }
  val prompt = remember(taskId) { ApprovalActivity.promptFor(taskId) }
  val sessionId = remember(taskId) { ApprovalActivity.sessionFor(taskId) }

  fun decide(approved: Boolean) {
    if (busy) return
    busy = true
    error = ""
    Thread {
      try {
        MeshClient(store.hubUrl ?: "", store.peerId, store.token)
          .respondToTask(taskId, JSONObject().put("approved", approved))
        ApprovalActivity.clear(taskId)
        NotificationController.dismiss(ctx, taskId)
      } catch (e: Exception) {
        (ctx as? ComponentActivity)?.runOnUiThread {
          error = e.message ?: "Request failed."
          busy = false
        }
        return@Thread
      }
      (ctx as? ComponentActivity)?.runOnUiThread { onDone() }
    }.apply { isDaemon = true }.start()
  }

  OrkSheetContainer(onDismiss = onDone) {
    val metaLine = buildString {
      if (taskId.isNotBlank()) append("task ").append(taskId)
      if (sessionId.isNotBlank()) {
        if (isNotEmpty()) append(" · ")
        append("session ").append(sessionId)
      }
    }
    if (metaLine.isNotBlank()) {
      Text(
        text = metaLine,
        style = Ork.MonoSm,
        color = Ork.InkCaption,
        modifier = Modifier.padding(bottom = Ork.Space.tight),
      )
    }

    OrkTwoToneHeading(
      lead = "Approval needed.",
      rest = "Review before anything runs.",
      style = Ork.Title,
    )

    if (taskId.isNotBlank()) {
      Spacer(Modifier.height(Ork.Space.near))
      OrkMonoInset(label = "Task", text = taskId)
    }

    if (prompt.isNotBlank()) {
      Spacer(Modifier.height(Ork.Space.sm))
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 220.dp)
          .clip(Ork.Control)
          .background(Ork.Tile)
          .border(1.dp, Ork.Rule, Ork.Control)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 14.dp, vertical = 12.dp),
      ) {
        Text(text = prompt, style = Ork.BodySm, color = Ork.InkControl)
      }
    }

    if (error.isNotBlank()) {
      Spacer(Modifier.height(Ork.Space.sm))
      OrkErrorLine(message = error)
    }

    Spacer(Modifier.height(Ork.Space.near))
    OrkHairline()
    Spacer(Modifier.height(Ork.Space.sm))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(Ork.Space.sm),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // The ONLY paths that complete an approval: real button taps.
      OrkPrimaryPill(
        text = if (busy) "Sending." else "Approve",
        enabled = !busy,
        onClick = { decide(true) },
      )
      OrkQuietPill(
        text = "Deny",
        enabled = !busy,
        onSheet = true,
        onClick = { decide(false) },
      )
      Spacer(Modifier.weight(1f))
      OrkTextAction(text = "Later", onClick = onDone)
    }
  }
}
