package space.orkestrate.android

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput

/**
 * Live progress notifications (`Cancel`), finished notifications with
 * [RemoteInput] inline reply continuing the same `sessionId` plus `Copy`,
 * and `needs_input` notifications launching [ApprovalActivity].
 */
object NotificationController {
  const val KEY_REPLY = "ork_reply"
  private const val GROUP = "orkestrate-tasks"

  private fun taskIdInt(taskId: String): Int = taskId.hashCode()

  fun progress(ctx: Context, taskId: String, title: String, detail: String, cancellable: Boolean) {
    val b = base(ctx, taskId, title, detail, ongoing = true)
    if (cancellable) {
      val cancel = PendingIntent.getBroadcast(
        ctx, taskIdInt(taskId) + 1,
        Intent(ctx, NotificationReplyReceiver::class.java)
          .setAction(NotificationReplyReceiver.ACTION_CANCEL_TASK)
          .putExtra(NotificationReplyReceiver.EXTRA_TASK_ID, taskId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      b.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancel)
    }
    notify(ctx, taskId, b.build())
  }

  fun finished(
    ctx: Context,
    taskId: String,
    sessionId: String,
    title: String,
    result: String,
    allowReply: Boolean,
  ) {
    val b = base(ctx, taskId, title, result, ongoing = false)
    if (allowReply && sessionId.isNotBlank()) {
      val replyIntent = PendingIntent.getBroadcast(
        ctx, taskIdInt(taskId) + 2,
        Intent(ctx, NotificationReplyReceiver::class.java)
          .setAction(NotificationReplyReceiver.ACTION_REPLY)
          .putExtra(NotificationReplyReceiver.EXTRA_TASK_ID, taskId)
          .putExtra(NotificationReplyReceiver.EXTRA_SESSION_ID, sessionId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
      )
      val remoteInput = RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build()
      val action = NotificationCompat.Action.Builder(
        android.R.drawable.ic_menu_send, "Reply", replyIntent,
      ).addRemoteInput(remoteInput).build()
      b.addAction(action)
    }
    val copy = PendingIntent.getBroadcast(
      ctx, taskIdInt(taskId) + 3,
      Intent(ctx, NotificationReplyReceiver::class.java)
        .setAction(NotificationReplyReceiver.ACTION_COPY)
        .putExtra(NotificationReplyReceiver.EXTRA_TASK_ID, taskId)
        .putExtra(NotificationReplyReceiver.EXTRA_TEXT, result),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    b.addAction(android.R.drawable.ic_menu_save, "Copy", copy)
    notify(ctx, taskId, b.build())
  }

  fun approval(ctx: Context, taskId: String, prompt: String) {
    val open = PendingIntent.getActivity(
      ctx, taskIdInt(taskId) + 4,
      Intent(ctx, ApprovalActivity::class.java)
        .putExtra(ApprovalActivity.EXTRA_TASK_ID, taskId),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val b = base(ctx, taskId, "Approval needed", prompt, ongoing = false)
      .setContentIntent(open)
      .addAction(android.R.drawable.ic_menu_view, "Review", open)
    notify(ctx, taskId, b.build())
  }

  fun dismiss(ctx: Context, taskId: String) {
    if (taskId.isBlank()) return
    try {
      NotificationManagerCompat.from(ctx).cancel(taskIdInt(taskId))
    } catch (_: Exception) {}
  }

  private fun base(ctx: Context, taskId: String, title: String, text: String, ongoing: Boolean): NotificationCompat.Builder {
    val tap = PendingIntent.getActivity(
      ctx, taskIdInt(taskId),
      Intent(ctx, QuickSendActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    return NotificationCompat.Builder(ctx, MeshService.CHANNEL_TASKS)
      .setSmallIcon(android.R.drawable.stat_notify_chat)
      .setContentTitle(title)
      .setContentText(text.take(200))
      .setStyle(NotificationCompat.BigTextStyle().bigText(text))
      .setContentIntent(tap)
      .setOngoing(ongoing)
      .setOnlyAlertOnce(true)
      .setGroup(GROUP)
  }

  private fun notify(ctx: Context, taskId: String, n: Notification) {
    try {
      NotificationManagerCompat.from(ctx).notify(taskIdInt(taskId), n)
    } catch (_: Exception) {}
  }
}
