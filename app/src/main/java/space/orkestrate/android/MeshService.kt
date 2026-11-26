package space.orkestrate.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Foreground service (`connectedDevice|dataSync`) holding the mesh stack:
 * [MeshClient] + [LocalMcpServer] + lazy [FxRuntime] ACP bridge.
 *
 * Quiet status notification ("Orkestrate · N peers ready") taps into
 * QuickSend. A [ConnectivityManager.NetworkCallback] reconnects the socket.
 */
class MeshService : Service() {

  private lateinit var store: Store
  private var mesh: MeshClient? = null
  private var mcp: LocalMcpServer? = null
  private var fx: FxRuntime? = null

  private val netCallback = object : ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
      mesh?.connect()
    }

    override fun onLost(network: Network) {
      // Socket failure path schedules exponential-backoff reconnect.
    }
  }

  override fun onCreate() {
    super.onCreate()
    store = Store(this)
    ensureChannel()
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    try {
      cm.registerNetworkCallback(NetworkRequest.Builder().build(), netCallback)
    } catch (_: Exception) {}
    try {
      startForeground(NOTIF_ID, statusNotification(0), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } catch (_: Exception) {}
    boot()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_BOOT -> boot()
      ACTION_STOP -> {
        shutdown()
        stopSelf()
        return START_NOT_STICKY
      }
    }
    return START_STICKY
  }

  override fun onDestroy() {
    try {
      val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
      cm.unregisterNetworkCallback(netCallback)
    } catch (_: Exception) {}
    shutdown()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun boot() {
    if (!store.paired) {
      updateStatus(0)
      return
    }
    val hub = store.hubUrl ?: return
    val client = MeshClient(
      baseUrl = hub,
      peerId = store.peerId,
      token = store.token,
      deviceName = Build.MODEL,
    )
    client.events = object : MeshClient.Events {
      override fun onEvent(obj: JSONObject) {
        MeshEvents.handle(this@MeshService, store, obj)
      }
    }
    mesh = client
    val server = LocalMcpServer(
      port = 0,
      androidTools = DeviceAndroidTools(this),
      agentsProxy = MeshAgentsProxy(client),
      llm = LoopbackLlm(store),
    )
    try {
      server.start()
    } catch (e: Exception) {
      Log.e("ork", "LocalMcpServer failed: ${e.message}")
    }
    mcp = server
    fx = FxRuntime(this, store, portOf = { server.actualPort }, tokenOf = { server.localToken })
    client.connect()
    refreshPeers()
  }

  private fun refreshPeers() {
    Thread {
      try {
        val res = mesh?.agents()
        val n = res?.optJSONArray("agents")?.length() ?: 0
        updateStatus(n)
        DirectSharePublisher.publish(this, store, res)
      } catch (e: Exception) {
        Log.i("ork", "agents refresh failed: ${e.message}")
      }
    }.apply { isDaemon = true }.start()
  }

  private fun updateStatus(peers: Int) {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(NOTIF_ID, statusNotification(peers))
  }

  private fun ensureChannel() {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL, "Orkestrate", NotificationManager.IMPORTANCE_MIN),
    )
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_TASKS, "Tasks", NotificationManager.IMPORTANCE_DEFAULT),
    )
  }

  private fun statusNotification(peers: Int): Notification {
    val tap = PendingIntent.getActivity(
      this, 0, Intent(this, QuickSendActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    return Notification.Builder(this, CHANNEL)
      .setSmallIcon(android.R.drawable.stat_notify_chat)
      .setContentTitle("Orkestrate")
      .setContentText("Orkestrate · $peers peers ready")
      .setContentIntent(tap)
      .setOngoing(true)
      .build()
  }

  private fun shutdown() {
    try { mesh?.disconnect() } catch (_: Exception) {}
    try { mcp?.stop() } catch (_: Exception) {}
    try { fx?.stop() } catch (_: Exception) {}
    mesh = null
    mcp = null
    fx = null
  }

  companion object {
    const val ACTION_BOOT = "space.orkestrate.android.BOOT"
    const val ACTION_STOP = "space.orkestrate.android.STOP"
    const val CHANNEL = "orkestrate-status"
    const val CHANNEL_TASKS = "orkestrate-tasks"
    const val NOTIF_ID = 1001

    fun start(ctx: Context) {
      val i = Intent(ctx, MeshService::class.java).setAction(ACTION_BOOT)
      if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
    }

    fun onNotificationPosted(pkg: String) {
      Log.i("ork", "notif posted: $pkg")
    }
  }

  // ---- Android tool wiring ----

  private class DeviceAndroidTools(val ctx: Context) : AndroidTools {
    override fun observe(): JSONObject = OrkestrateAccessibilityService.observe()

    override fun act(args: JSONObject): JSONObject = OrkestrateAccessibilityService.perform(args)

    override fun apps(args: JSONObject): JSONObject {
      val q = args.optString("query", "").lowercase()
      val pm = ctx.packageManager
      val mains = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
      val infos = pm.queryIntentActivities(mains, 0)
      val arr = org.json.JSONArray()
      for (info in infos) {
        val label = info.loadLabel(pm)?.toString() ?: continue
        val pkg = info.activityInfo.packageName
        if (q.isNotBlank() && !label.lowercase().contains(q) && !pkg.lowercase().contains(q)) continue
        arr.put(JSONObject().put("label", label).put("package", pkg))
        if (arr.length() >= 100) break
      }
      return JSONObject().put("apps", arr)
    }

    override fun notifications(): JSONObject = OrkestrateNotificationListener.list()
  }

  private class MeshAgentsProxy(val client: MeshClient) : AgentsProxy {
    override fun list(): JSONObject = client.agents()

    override fun session(args: JSONObject): JSONObject =
      client.openSession(args.optString("peer"), args.optString("task", null).ifBlank { null })

    override fun send(args: JSONObject): JSONObject =
      client.sendToSession(args.getString("sessionId"), args.getString("message"))

    override fun task(args: JSONObject): JSONObject {
      val id = args.getString("id")
      return when (args.optString("op", "get")) {
        "respond" -> client.respondToTask(id, args.optJSONObject("response") ?: JSONObject())
        "cancel" -> client.cancelTask(id)
        else -> client.task(id)
      }
    }
  }

  /** Swaps the local loopback Bearer for the real key. Never logs tokens. */
  private class LoopbackLlm(val store: Store) : LlmForwarder {
    private val http = OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(120, TimeUnit.SECONDS)
      .build()
    private val json = "application/json".toMediaType()

    override fun forward(path: String, body: ByteArray): LlmForwarder.Reply {
      val key = store.agentApiKey ?: throw IllegalStateException("no api key")
      val base = store.agentBaseUrl.trimEnd('/')
      val req = Request.Builder()
        .url("$base/$path")
        .header("Authorization", "Bearer $key")
        .post(body.toRequestBody(json))
        .build()
      http.newCall(req).execute().use { res ->
        val bytes = res.body?.bytes() ?: ByteArray(0)
        return LlmForwarder.Reply(res.code, res.header("Content-Type") ?: "application/json", bytes)
      }
    }
  }
}
