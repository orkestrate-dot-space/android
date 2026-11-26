package space.orkestrate.android

import android.content.Context
import org.json.JSONObject

/**
 * Routes mesh `WS /join` + `GET /events` payloads to [NotificationController]:
 * live progress notifications, finished notifications with inline reply, and
 * `needs_input` approvals launching [ApprovalActivity].
 */
object MeshEvents {
  fun handle(ctx: Context, store: Store, obj: JSONObject) {
    val type = obj.optString("type", "")
    when (type) {
      "task_progress" -> {
        val id = obj.optString("taskId", "")
        if (id.isBlank()) return
        NotificationController.progress(
          ctx,
          taskId = id,
          title = obj.optString("title", "Working"),
          detail = obj.optString("detail", ""),
          cancellable = true,
        )
      }
      "task_done" -> {
        val id = obj.optString("taskId", "")
        if (id.isBlank()) return
        NotificationController.finished(
          ctx,
          taskId = id,
          sessionId = obj.optString("sessionId", ""),
          title = "Done",
          result = obj.optString("result", ""),
          allowReply = store.pocketApprovals,
        )
      }
      "needs_input" -> {
        val id = obj.optString("taskId", "")
        if (id.isBlank()) return
        if (!store.pocketApprovals) return
        ApprovalActivity.pending(id, obj.optString("prompt", ""), obj.optString("sessionId", ""))
        NotificationController.approval(ctx, taskId = id, prompt = obj.optString("prompt", ""))
      }
      "task_cancelled" -> {
        NotificationController.dismiss(ctx, obj.optString("taskId", ""))
      }
    }
  }
}
