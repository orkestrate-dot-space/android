package space.orkestrate.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.json.JSONObject

/**
 * Lightweight background service holding the outbound `WS /join` connection,
 * localhost MCP server, and lazy `fx` idle reaper.
 */
class AgentService : Service() {
  private lateinit var store: Store
  private lateinit var mcp: LocalMcpServer
  private lateinit var fx: FxRuntime
  private lateinit var link: AgentsLink
  @Volatile private var running = false

  private val netCallback = object : ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
      if (store.connected) link.startJoinLoop()
    }
  }

  override fun onCreate() {
    super.onCreate()
    store = Store(this)
    mcp = LocalMcpServer(this, store) { name, args -> dispatchAgentsTool(name, args) }
    mcp.start()
    fx = FxRuntime(this, store, mcp)
    link = AgentsLink(this, store, fx, mcp)
    RuntimeState.activeService = this
    try { RuntimeState.syncFromStore(store) } catch (_: Exception) {}
    try {
      RuntimeState.setConnection(link.status, store.peerId, store.computerUrl)
      RuntimeState.setAgents(store.cachedAgents)
    } catch (_: Exception) {}
    link.onAgentsChanged = { list ->
      if (store.directShare) DirectSharePublisher.publish(this, list)
      updateStatusNotification(list.size)
    }
    link.onStatus = { updateStatusNotification(store.cachedAgents.size) }

    ensureChannel()
    try {
      startForeground(NOTIF_ID, statusNotification(store.cachedAgents.size), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } catch (_: Exception) {}

    try {
      val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
      cm.registerNetworkCallback(NetworkRequest.Builder().build(), netCallback)
    } catch (_: Exception) {}

    running = true
    Thread {
      while (running) {
        try { Thread.sleep(60_000L) } catch (_: InterruptedException) { break }
        fx.reapIfIdle()
      }
    }.apply { isDaemon = true; start() }

    if (store.connected) link.startJoinLoop()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_SYNC -> {
        try { RuntimeState.syncFromStore(store) } catch (_: Exception) {}
        if (store.connected) link.startJoinLoop() else link.stopJoinLoop()
      }
      ACTION_STOP -> {
        link.stopJoinLoop()
        stopSelf()
        return START_NOT_STICKY
      }
    }
    return START_STICKY
  }

  override fun onDestroy() {
    running = false
    RuntimeState.activeService = null
    try {
      val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
      cm.unregisterNetworkCallback(netCallback)
    } catch (_: Exception) {}
    link.stopJoinLoop()
    mcp.stop()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  fun pairAndConnect(url: String, code: String): Result<String> {
    val res = link.pair(url, code)
    if (res.isSuccess) {
      try { link.listAgents() } catch (_: Exception) {}
      try { link.startJoinLoop() } catch (_: Exception) {}
      updateStatusNotification(store.cachedAgents.size)
    }
    return res
  }

  fun disconnect() {
    try { store.clearConnection() } catch (_: Exception) {}
    try { DirectSharePublisher.clear(this) } catch (_: Exception) {}
    try { link.stopJoinLoop() } catch (_: Exception) {}
    try { RuntimeState.setConnection("disconnected", null, null) } catch (_: Exception) {}
    try { RuntimeState.setAgents(emptyList()) } catch (_: Exception) {}
    updateStatusNotification(0)
  }

  fun runTestFx(): FxReply {
    return try { fx.testFx() } catch (e: Exception) { FxReply(false, e.message ?: "Test failed") }
  }

  fun listAgents(): Result<List<AgentEntry>> = link.listAgents()

  fun ask(to: String, prompt: String, sessionId: String? = null): AskReply {
    return if (to == "phone") {
      fx.askLocal(prompt, sessionId).let { AskReply(it.ok, it.text, it.sessionId) }
    } else {
      link.ask(to, prompt, sessionId)
    }
  }

  fun stopFx() {
    try { fx.stopAll() } catch (_: Exception) {}
  }

  fun refreshConfig() {
    try { RuntimeState.syncFromStore(store) } catch (_: Exception) {}
    try { mcp.llmUpstreamBaseUrl = store.apiBaseUrl.trimEnd('/') } catch (_: Exception) {}
    try { fx.killAcp() } catch (_: Exception) {}
  }

  private fun dispatchAgentsTool(name: String, args: JSONObject): JSONObject {
    return when (name) {
      "agents_list" -> link.rawJson("GET", "/agents")
      "agents_session" -> {
        val action = args.optString("action", "list")
        link.rawJson("POST", "/sessions/$action", args)
      }
      "agents_send" -> {
        val to = args.optString("to", "")
        val prompt = args.optString("prompt", "")
        val r = link.ask(to, prompt, args.optString("sessionId", "").ifBlank { null })
        JSONObject().put("ok", r.ok).put("text", r.text).apply {
          if (r.sessionId != null) put("sessionId", r.sessionId)
          if (r.taskId != null) put("taskId", r.taskId)
        }
      }
      "agents_task" -> {
        val id = args.optString("taskId", "")
        link.rawJson("GET", "/tasks/$id")
      }
      else -> JSONObject().put("error", "unknown tool: $name")
    }
  }

  private fun ensureChannel() {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_STATUS, "Orkestrate", NotificationManager.IMPORTANCE_MIN)
    )
  }

  private fun statusNotification(agentCount: Int): Notification {
    val open = PendingIntent.getActivity(
      this,
      1,
      Intent(this, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val text = if (!store.connected) "Tap to open" else if (agentCount > 0) "$agentCount agents ready" else "Connected"
    return NotificationCompat.Builder(this, CHANNEL_STATUS)
      .setSmallIcon(android.R.drawable.stat_notify_sync)
      .setContentTitle("Orkestrate")
      .setContentText(text)
      .setContentIntent(open)
      .setOngoing(true)
      .build()
  }

  private fun updateStatusNotification(count: Int) {
    try {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.notify(NOTIF_ID, statusNotification(count))
    } catch (_: Exception) {}
  }

  companion object {
    const val CHANNEL_STATUS = "orkestrate_status"
    const val NOTIF_ID = 1001
    const val ACTION_SYNC = "space.orkestrate.android.SYNC"
    const val ACTION_STOP = "space.orkestrate.android.STOP"

    fun ensureStarted(ctx: Context) {
      try {
        val connected = try { Store(ctx).connected } catch (_: Exception) { false }
        val intent = Intent(ctx, AgentService::class.java).setAction(ACTION_SYNC)
        if (connected) {
          ctx.startForegroundService(intent)
        } else {
          try {
            ctx.startService(intent)
          } catch (_: Exception) {
            ctx.startForegroundService(intent)
          }
        }
      } catch (_: Exception) {}
    }

    fun sync(ctx: Context) {
      val i = Intent(ctx, AgentService::class.java).setAction(ACTION_SYNC)
      try {
        if (Store(ctx).connected) ctx.startForegroundService(i)
      } catch (_: Exception) {}
    }
  }
}
