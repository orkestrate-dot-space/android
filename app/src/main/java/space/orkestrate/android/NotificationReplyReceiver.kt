package space.orkestrate.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.app.RemoteInput
import org.json.JSONObject

/**
 * Handles notification actions: inline [RemoteInput] reply (continuing the
 * same `sessionId`), `Copy`, and task `Cancel`. Replies are POSTed to the
 * mesh off the main thread. Never touches URL query params for tokens.
 */
class NotificationReplyReceiver : android.content.BroadcastReceiver() {

  override fun onReceive(ctx: Context, intent: Intent) {
    val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
    val store = Store(ctx)
    when (intent.action) {
      ACTION_REPLY -> {
        val results = RemoteInput.getResultsFromIntent(intent)
        val text = results?.getCharSequence(NotificationController.KEY_REPLY)?.toString()
          ?: intent.getStringExtra(EXTRA_TEXT)
          ?: return
        val sessionId = intent.getStringExtra(EXTRA_SESSION_ID) ?: return
        goAsync {
          try {
            MeshClient(store.hubUrl ?: return@goAsync, store.peerId, store.token)
              .sendToSession(sessionId, text)
          } catch (_: Exception) {}
        }
        NotificationController.dismiss(ctx, taskId)
      }
      ACTION_COPY -> {
        val text = intent.getStringExtra(EXTRA_TEXT) ?: return
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("orkestrate", text))
        NotificationController.dismiss(ctx, taskId)
      }
      ACTION_CANCEL_TASK -> {
        goAsync {
          try {
            MeshClient(store.hubUrl ?: return@goAsync, store.peerId, store.token)
              .cancelTask(taskId)
          } catch (_: Exception) {}
        }
        NotificationController.dismiss(ctx, taskId)
      }
    }
  }

  private fun goAsync(block: () -> Unit) {
    val pending = goAsync()
    Thread {
      try {
        block()
      } finally {
        pending.finish()
      }
    }.apply { isDaemon = true }.start()
  }

  companion object {
    const val ACTION_REPLY = "space.orkestrate.android.REPLY"
    const val ACTION_COPY = "space.orkestrate.android.COPY"
    const val ACTION_CANCEL_TASK = "space.orkestrate.android.CANCEL_TASK"
    const val EXTRA_TASK_ID = "taskId"
    const val EXTRA_SESSION_ID = "sessionId"
    const val EXTRA_TEXT = "text"

    fun resultPayload(taskId: String, text: String): JSONObject =
      JSONObject().put("taskId", taskId).put("text", text)

    fun replyBundle(text: String): Bundle =
      Bundle().apply { putCharSequence(NotificationController.KEY_REPLY, text) }
  }
}
