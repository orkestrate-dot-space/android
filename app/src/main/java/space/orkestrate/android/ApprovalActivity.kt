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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import space.orkestrate.android.ui.Ork
import space.orkestrate.android.ui.OrkHairline
import space.orkestrate.android.ui.OrkPrimaryPill
import space.orkestrate.android.ui.OrkQuietPill
import space.orkestrate.android.ui.OrkSheet
import space.orkestrate.android.ui.OrkTwoToneHeading
import space.orkestrate.android.ui.OrkestrateTheme
import java.util.concurrent.ConcurrentHashMap

/**
 * On-glass approval sheet.
 *
 * SAFETY: exported="false", and decisions execute ONLY on a real button tap
 * after a human touch event has been observed.
 */
class ApprovalActivity : ComponentActivity() {
  private var humanTouchSeen = false

  override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
    if (ev.action == MotionEvent.ACTION_DOWN) humanTouchSeen = true
    return super.dispatchTouchEvent(ev)
  }

  override fun onTouchEvent(event: MotionEvent?): Boolean {
    if (event?.action == MotionEvent.ACTION_DOWN) humanTouchSeen = true
    return super.onTouchEvent(event)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    overridePendingTransition(0, 0)

    val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: ""
    val question = pendingPrompts[taskId] ?: "Allow agent action?"

    setContent {
      OrkestrateTheme {
        var submitted by remember { mutableStateOf(false) }
        OrkSheet(onDismiss = { finish() }) {
          Text(text = taskId.ifBlank { "approval" }, style = Ork.MonoSm, color = Ork.InkCaption)
          Spacer(Modifier.height(6.dp))
          OrkTwoToneHeading(lead = "Allow action?", rest = "Tap to respond.", style = Ork.Title)
          Spacer(Modifier.height(14.dp))
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .clip(Ork.ControlShape)
              .background(Ork.Tile)
              .border(1.dp, Ork.Edge, Ork.ControlShape)
              .padding(14.dp),
          ) {
            Text(text = question, style = Ork.MonoSm, color = Ork.InkControl)
          }
          OrkHairline(Modifier.padding(vertical = 18.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            OrkQuietPill(
              text = "Deny",
              onSheet = true,
              enabled = !submitted,
              onClick = {
                if (!humanTouchSeen) return@OrkQuietPill
                submitted = true
                AgentsLink.respondApproval(this@ApprovalActivity, taskId, allow = false)
                pendingPrompts.remove(taskId)
                finish()
              },
            )
            Spacer(Modifier.width(10.dp))
            OrkPrimaryPill(
              text = "Allow",
              enabled = !submitted,
              onClick = {
                if (!humanTouchSeen) return@OrkPrimaryPill
                submitted = true
                AgentsLink.respondApproval(this@ApprovalActivity, taskId, allow = true)
                pendingPrompts.remove(taskId)
                finish()
              },
            )
          }
        }
      }
    }
  }

  override fun finish() {
    super.finish()
    overridePendingTransition(0, 0)
  }

  companion object {
    const val EXTRA_TASK_ID = "taskId"
    private val pendingPrompts = ConcurrentHashMap<String, String>()

    fun pending(taskId: String, prompt: String, @Suppress("UNUSED_PARAMETER") sessionId: String) {
      if (taskId.isNotBlank()) pendingPrompts[taskId] = prompt
    }
  }
}
