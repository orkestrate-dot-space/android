package space.orkestrate.android

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * `@orkestrate/agents` v0.2.0 HTTP + WebSocket client.
 *
 * REST:
 * - `POST /pair/<CODE>` exchanges a pairing code for `{peerId, token}`.
 * - `GET /agents` lists mesh peers.
 * - `POST /ask` asks a one-shot question.
 * - `POST /sessions`, `POST /sessions/:id/message`, `POST /sessions/:id/close`.
 * - `GET /tasks/:id`, `POST /tasks/:id/respond`, `POST /tasks/:id/cancel`.
 * - `GET /events?since=<cursor>` long-polls mesh events.
 *
 * Outbound `WS /join` carries `Authorization: Bearer <token>` and the first
 * frame MUST be `{"type":"hello","id":peerId,"token":token,"name":...}`.
 * Reconnect uses exponential backoff. Bearer tokens ride headers only.
 */
class MeshClient(
  var baseUrl: String,
  var peerId: String? = null,
  var token: String? = null,
  var deviceName: String = android.os.Build.MODEL,
) {
  private val http = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .build()

  interface Events {
    fun onHelloOk() {}
    fun onEvent(obj: JSONObject) {}
    fun onClosed(willRetry: Boolean) {}
  }

  var events: Events? = null

  @Volatile private var ws: WebSocket? = null
  @Volatile private var wsWanted = false
  @Volatile private var backoffMs = 1_000L

  private val json = "application/json; charset=utf-8".toMediaType()

  private fun url(path: String): String = baseUrl.trimEnd('/') + path

  private fun req(path: String, body: JSONObject? = null): Request {
    val b = Request.Builder().url(url(path))
    val t = token
    if (!t.isNullOrBlank()) b.header("Authorization", "Bearer $t")
    if (body != null) b.post(body.toString().toRequestBody(json)) else if (path.startsWith("/ask") || path.startsWith("/pair") || path.startsWith("/sessions") || path.startsWith("/tasks")) {
      // POST-only endpoints called without a body still POST an empty object.
      b.post("{}".toRequestBody(json))
    } else {
      b.get()
    }
    return b.build()
  }

  @Throws(Exception::class)
  fun call(path: String, body: JSONObject? = null): JSONObject {
    http.newCall(req(path, body)).execute().use { res ->
      val text = res.body?.string() ?: "{}"
      if (!res.isSuccessful) throw MeshException(res.code, text)
      return JSONObject(text)
    }
  }

  fun pair(code: String): JSONObject {
    val res = call("/pair/" + code.trim(), JSONObject())
    peerId = res.optString("peerId", peerId)
    token = res.optString("token", token)
    return res
  }

  fun agents(): JSONObject = call("/agents")

  fun ask(prompt: String, extra: JSONObject? = null): JSONObject {
    val body = JSONObject().put("prompt", prompt)
    if (extra != null) {
      val keys = extra.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        body.put(k, extra.get(k))
      }
    }
    return call("/ask", body)
  }

  fun openSession(peer: String, task: String? = null): JSONObject {
    val body = JSONObject().put("peer", peer)
    if (!task.isNullOrBlank()) body.put("task", task)
    return call("/sessions", body)
  }

  fun sendToSession(sessionId: String, message: String): JSONObject =
    call("/sessions/$sessionId/message", JSONObject().put("message", message))

  fun closeSession(sessionId: String): JSONObject =
    call("/sessions/$sessionId/close", JSONObject())

  fun task(id: String): JSONObject = call("/tasks/$id")

  fun respondToTask(id: String, response: JSONObject): JSONObject =
    call("/tasks/$id/respond", response)

  fun cancelTask(id: String): JSONObject = call("/tasks/$id/cancel", JSONObject())

  fun eventsSince(cursor: String?): JSONObject {
    val q = if (cursor.isNullOrBlank()) "" else "?since=" + encode(cursor)
    return call("/events$q")
  }

  // ---- WebSocket /join ----

  fun connect() {
    wsWanted = true
    backoffMs = 1_000L
    openSocket()
  }

  fun disconnect() {
    wsWanted = false
    try { ws?.close(1000, "bye") } catch (_: Exception) {}
    ws = null
  }

  private fun openSocket() {
    if (!wsWanted) return
    val wsUrl = url("/join").replaceFirst("http://", "ws://").replaceFirst("https://", "wss://")
    val b = Request.Builder().url(wsUrl)
    // Bearer in header only. Never in query params.
    val t = token
    if (!t.isNullOrBlank()) b.header("Authorization", "Bearer $t")
    val id = peerId
    ws = http.newWebSocket(b.build(), object : WebSocketListener() {
      override fun onOpen(webSocket: WebSocket, response: Response) {
        backoffMs = 1_000L
        // First frame MUST be hello with id + token + name.
        val hello = JSONObject()
          .put("type", "hello")
          .put("id", id)
          .put("token", t)
          .put("name", deviceName)
        webSocket.send(hello.toString())
        events?.onHelloOk()
      }

      override fun onMessage(webSocket: WebSocket, text: String) {
        try { events?.onEvent(JSONObject(text)) } catch (_: Exception) {}
      }

      override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
        scheduleReconnect()
      }

      override fun onFailure(webSocket: WebSocket, t2: Throwable, response: Response?) {
        scheduleReconnect()
      }
    })
  }

  private fun scheduleReconnect() {
    ws = null
    if (!wsWanted) {
      events?.onClosed(false)
      return
    }
    events?.onClosed(true)
    val delay = backoffMs.coerceAtMost(60_000L)
    backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
    Thread {
      try { Thread.sleep(delay) } catch (_: InterruptedException) {}
      openSocket()
    }.apply { isDaemon = true }.start()
  }

  private fun encode(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")

  class MeshException(val code: Int, val body: String) : Exception("mesh $code: $body")

  companion object {
    val lastError: AtomicReference<String?> = AtomicReference(null)
  }
}
