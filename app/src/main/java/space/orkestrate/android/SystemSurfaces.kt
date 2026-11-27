package space.orkestrate.android

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

object DirectSharePublisher {
  private const val SHARE_CAT = "space.orkestrate.android.category.SHARE_AGENT"

  fun publish(ctx: Context, agents: List<AgentEntry>) {
    try {
      val max = ShortcutManagerCompat.getMaxShortcutCountPerActivity(ctx).coerceAtLeast(4)
      ShortcutManagerCompat.removeAllDynamicShortcuts(ctx)
      for (agent in agents.take(max)) {
        val intent = Intent(ctx, QuickSendActivity::class.java)
          .setAction(Intent.ACTION_SEND)
          .putExtra(QuickSendActivity.EXTRA_PEER_ID, agent.id)
        val sc = ShortcutInfoCompat.Builder(ctx, "agent_${agent.id}")
          .setShortLabel(agent.id)
          .setLongLabel(agent.name)
          .setIcon(IconCompat.createWithResource(ctx, android.R.drawable.ic_menu_send))
          .setCategories(setOf(SHARE_CAT))
          .setIntent(intent)
          .setLongLived(true)
          .build()
        ShortcutManagerCompat.pushDynamicShortcut(ctx, sc)
      }
    } catch (_: Exception) {}
  }

  fun clear(ctx: Context) {
    try { ShortcutManagerCompat.removeAllDynamicShortcuts(ctx) } catch (_: Exception) {}
  }
}

object NotificationController {
  const val CHANNEL_TASKS = "orkestrate_tasks"

  private fun ensureChannel(ctx: Context) {
    val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_TASKS, "Agent replies", NotificationManager.IMPORTANCE_DEFAULT)
    )
  }

  fun notifyReply(ctx: Context, agent: String, text: String, sessionId: String?) {
    ensureChannel(ctx)
    val id = (agent + (sessionId ?: "")).hashCode()
    val replyIntent = Intent(ctx, NotificationReplyReceiver::class.java)
      .putExtra("agent", agent)
      .putExtra("sessionId", sessionId ?: "")
      .putExtra("notifId", id)
    val pi = PendingIntent.getBroadcast(
      ctx,
      id,
      replyIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )
    val remoteInput = RemoteInput.Builder("reply_text").setLabel("Reply to $agent").build()
    val action = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "Reply", pi)
      .addRemoteInput(remoteInput)
      .build()

    val n = NotificationCompat.Builder(ctx, CHANNEL_TASKS)
      .setSmallIcon(android.R.drawable.ic_menu_send)
      .setContentTitle(agent)
      .setContentText(text)
      .setStyle(NotificationCompat.BigTextStyle().bigText(text))
      .addAction(action)
      .setAutoCancel(true)
      .build()
    try {
      (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(id, n)
    } catch (_: Exception) {}
  }

  fun notifyApproval(ctx: Context, taskId: String, agent: String, question: String) {
    ensureChannel(ctx)
    val open = Intent(ctx, ApprovalActivity::class.java)
      .putExtra(ApprovalActivity.EXTRA_TASK_ID, taskId)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val pi = PendingIntent.getActivity(
      ctx,
      taskId.hashCode(),
      open,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val n = NotificationCompat.Builder(ctx, CHANNEL_TASKS)
      .setSmallIcon(android.R.drawable.ic_dialog_alert)
      .setContentTitle("$agent needs approval")
      .setContentText(question)
      .setContentIntent(pi)
      .setAutoCancel(true)
      .build()
    try {
      (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(taskId.hashCode(), n)
    } catch (_: Exception) {}
  }
}

class NotificationReplyReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val bundle = RemoteInput.getResultsFromIntent(intent) ?: return
    val text = bundle.getCharSequence("reply_text")?.toString()?.trim() ?: return
    if (text.isEmpty()) return
    val agent = intent.getStringExtra("agent") ?: return
    val sessionId = intent.getStringExtra("sessionId")?.takeIf { it.isNotBlank() }

    val pending = goAsync()
    Thread {
      try {
        val svc = RuntimeState.activeService
        val reply = if (svc != null) {
          svc.ask(agent, text, sessionId)
        } else {
          val store = Store(context)
          val mcp = LocalMcpServer(context, store)
          try {
            val fx = FxRuntime(context, store, mcp)
            if (agent == "phone") {
              val r = fx.askLocal(text, sessionId)
              AskReply(r.ok, r.text, r.sessionId)
            } else {
              AgentsLink(context, store, fx, mcp).ask(agent, text, sessionId)
            }
          } finally {
            mcp.stop()
          }
        }
        NotificationController.notifyReply(context, agent, reply.text, reply.sessionId ?: sessionId)
      } finally {
        pending.finish()
      }
    }.start()
  }
}

class OrkestrateTileService : TileService() {
  override fun onStartListening() {
    val t = qsTile ?: return
    t.label = "Orkestrate"
    t.state = Tile.STATE_ACTIVE
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) t.subtitle = "Ask"
    t.icon = Icon.createWithResource(this, android.R.drawable.ic_menu_send)
    t.updateTile()
  }

  override fun onClick() {
    val intent = Intent(this, QuickSendActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Build.VERSION.SDK_INT >= 34) {
      val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
      startActivityAndCollapse(pi)
    } else {
      @Suppress("DEPRECATION")
      startActivityAndCollapse(intent)
    }
  }
}
