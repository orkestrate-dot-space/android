package space.orkestrate.android

import android.content.Context
import android.content.Intent
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class AskReply(
  val ok: Boolean,
  val text: String,
  val sessionId: String? = null,
  val taskId: String? = null,
  val needsInput: Boolean = false,
)

/**
 * Client & inbound WS `/join` bridge for `@orkestrate/agents` v0.2.0.
 */
class AgentsLink(
  private val ctx: Context,
  private val store: Store,
  private val fx: FxRuntime,
  private val mcp: LocalMcpServer,
) {
  private val jsonMedia = "application/json; charset=utf-8".toMediaType()
  private val http = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(120, TimeUnit.SECONDS)
    .pingInterval(20, TimeUnit.SECONDS)
    .build()

  @Volatile private var ws: WebSocket? = null
  @Volatile private var wantUp = false
  @Volatile private var joinThread: Thread? = null
  @Volatile var status: String = "disconnected"
    private set

  var onStatus: ((String) -> Unit)? = null
  var onAgentsChanged: ((List<AgentEntry>) -> Unit)? = null

  private fun setStatus(s: String) {
    status = s
    try { onStatus?.invoke(s) } catch (_: Exception) {}
    try { RuntimeState.setConnection(s, store.peerId, store.computerUrl) } catch (_: Exception) {}
  }

  fun pair(url: String, code: String): Result<String> {
    return try {
      val base = url.trim().trimEnd('/')
      val cleanCode = code.trim().uppercase().replace("-", "")
      val req = Request.Builder()
        .url("$base/pair/$cleanCode")
        .post(
          JSONObject()
            .put("id", "phone")
            .put("name", store.deviceName)
            .toString()
            .toRequestBody(jsonMedia)
        )
        .build()
      http.newCall(req).execute().use { res ->
        val body = res.body?.string() ?: ""
        if (!res.isSuccessful) {
          val msg = try { JSONObject(body).optString("error", body) } catch (_: Exception) { body }
          return Result.failure(IllegalStateException(msg.ifBlank { "HTTP ${res.code}" }))
        }
        val j = JSONObject(body)
        val peerId = j.optString("peerId", "").ifBlank { j.optString("id", "phone") }
        val token = j.optString("token", "")
        if (token.isBlank()) return Result.failure(IllegalStateException("Missing token in response"))
        store.computerUrl = base
        store.peerId = peerId
        store.token = token
        Result.success(peerId)
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun listAgents(): Result<List<AgentEntry>> {
    val base = store.computerUrl ?: return Result.failure(IllegalStateException("Not connected"))
    val tok = store.token ?: return Result.failure(IllegalStateException("Not connected"))
    return try {
      val req = Request.Builder()
        .url("$base/agents")
        .header("Authorization", "Bearer $tok")
        .build()
      http.newCall(req).execute().use { res ->
        val body = res.body?.string() ?: ""
        if (!res.isSuccessful) return Result.failure(IllegalStateException("HTTP ${res.code}"))
        val arr = JSONObject(body).optJSONArray("agents") ?: JSONArray()
        val list = (0 until arr.length()).mapNotNull { i ->
          val o = arr.optJSONObject(i) ?: return@mapNotNull null
          val id = o.optString("id", "").trim()
          if (id.isEmpty()) null else AgentEntry(
            id = id,
            name = o.optString("title", "").ifBlank { o.optString("name", id) }.ifBlank { id },
            description = o.optString("description", ""),
          )
        }
        store.cachedAgents = list
        try { onAgentsChanged?.invoke(list) } catch (_: Exception) {}
        try { RuntimeState.setAgents(list) } catch (_: Exception) {}
        Result.success(list)
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun ask(
    to: String,
    prompt: String,
    sessionId: String? = null,
    wait: Boolean = true,
  ): AskReply {
    val base = store.computerUrl ?: return AskReply(false, "Connect your computer in Settings first.")
    val tok = store.token ?: return AskReply(false, "Connect your computer in Settings first.")
    return try {
      val payload = JSONObject()
        .put("to", to)
        .put("prompt", prompt)
        .put("wait", wait)
      if (!sessionId.isNullOrBlank()) payload.put("sessionId", sessionId)
      val req = Request.Builder()
        .url("$base/ask")
        .header("Authorization", "Bearer $tok")
        .post(payload.toString().toRequestBody(jsonMedia))
        .build()
      http.newCall(req).execute().use { res ->
        val body = res.body?.string() ?: ""
        val j = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        if (!res.isSuccessful) {
          return AskReply(false, j.optString("error", "HTTP ${res.code}"))
        }
        val st = j.optString("status", "")
        val tid = j.optString("taskId", "").takeIf { it.isNotBlank() }
        val sid = j.optString("sessionId", "").takeIf { it.isNotBlank() }
        if (st == "needs_input" && tid != null) {
          val question = j.optJSONObject("pendingInput")?.optString("message", "")
            ?.ifBlank { j.optString("text", "Approval requested") } ?: "Approval requested"
          ApprovalActivity.pending(tid, question, sid ?: "")
          NotificationController.notifyApproval(ctx, tid, to, question)
          return AskReply(true, "Waiting for approval on this phone.", sid, tid, needsInput = true)
        }
        val text = extractAskText(body)
        AskReply(true, text, sid, tid)
      }
    } catch (e: Exception) {
      AskReply(false, e.message ?: "Request failed")
    }
  }

  fun rawJson(method: String, path: String, body: JSONObject? = null): JSONObject {
    val base = store.computerUrl ?: return JSONObject().put("error", "Not connected")
    val tok = store.token ?: return JSONObject().put("error", "Not connected")
    return try {
      val b = Request.Builder()
        .url("$base$path")
        .header("Authorization", "Bearer $tok")
      if (method == "POST") {
        b.post((body ?: JSONObject()).toString().toRequestBody(jsonMedia))
      }
      http.newCall(b.build()).execute().use { res ->
        val raw = res.body?.string() ?: "{}"
        try { JSONObject(raw) } catch (_: Exception) { JSONObject().put("raw", raw) }
      }
    } catch (e: Exception) {
      JSONObject().put("error", e.message ?: "Request failed")
    }
  }

  @Synchronized
  fun startJoinLoop() {
    if (wantUp && joinThread?.isAlive == true) return
    wantUp = true
    val t = Thread {
      var backoffMs = 1000L
      while (wantUp) {
        val t0 = System.currentTimeMillis()
        try {
          setStatus("connecting")
          dialOnce()
          if (System.currentTimeMillis() - t0 > 30_000L) backoffMs = 1000L
        } catch (_: Exception) {}
        if (!wantUp) break
        setStatus("offline")
        try { Thread.sleep(backoffMs) } catch (_: InterruptedException) { break }
        backoffMs = minOf(backoffMs * 2L, 30_000L)
      }
    }
    joinThread = t
    t.apply { isDaemon = true; start() }
  }

  @Synchronized
  fun stopJoinLoop() {
    wantUp = false
    try { joinThread?.interrupt() } catch (_: Exception) {}
    joinThread = null
    try { ws?.close(1000, "disconnect") } catch (_: Exception) {}
    ws = null
    fx.killAcp()
    try { RuntimeState.syncFromStore(store, clearRunning = true) } catch (_: Exception) {}
    setStatus("disconnected")
  }

  private fun dialOnce() {
    val base = store.computerUrl ?: return
    val tok = store.token ?: return
    val peerId = store.peerId ?: "phone"
    val wsUrl = base.replaceFirst("http", "ws") + "/join"
    val gone = CountDownLatch(1)

    val req = Request.Builder()
      .url(wsUrl)
      .header("Authorization", "Bearer $tok")
      .build()

    val socket = http.newWebSocket(req, object : WebSocketListener() {
      override fun onOpen(webSocket: WebSocket, response: Response) {
        val hello = JSONObject()
          .put("t", "hello")
          .put("id", peerId)
          .put("token", tok)
          .put("name", store.deviceName)
          .put("description", "On-device Android fx agent")
        try { webSocket.send(hello.toString()) } catch (_: Exception) {}
        try { RuntimeState.log("link", "Connected as $peerId") } catch (_: Exception) {}
        setStatus("connected")
        listAgents()
      }

      override fun onMessage(webSocket: WebSocket, text: String) {
        try {
          val j = JSONObject(text)
          val method = j.optString("method", "")
          if (method == "session/new" || method == "session/prompt") {
            val preview = formatPromptPreview(text)
            RuntimeState.log("link", "$method $preview")
            if (method == "session/prompt") {
              RuntimeState.setFxState("running", preview.ifBlank { method })
            }
          }
        } catch (_: Exception) {}
        if (!store.onDeviceFx) {
          replyMethodUnsupported(webSocket, text)
          return
        }
        val proc = fx.ensureAcpProcess { line ->
          try {
            val trimmed = line.trim()
            if (trimmed.contains("\"result\"") || trimmed.contains("\"error\"")) {
              try { RuntimeState.syncFromStore(store, clearRunning = true) } catch (_: Exception) {}
            }
            webSocket.send(line)
          } catch (_: Exception) {}
        }
        if (proc == null) {
          try { RuntimeState.log("link", "fx acp spawn failed", isError = true) } catch (_: Exception) {}
          return
        }

        val outbound = injectSessionMcp(text)
        try {
          proc.outputStream.write((outbound + "\n").toByteArray(Charsets.UTF_8))
          proc.outputStream.flush()
        } catch (_: Exception) {}
      }

      override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
        try { RuntimeState.log("link", "closed $code $reason") } catch (_: Exception) {}
        fx.killAcp()
        try { RuntimeState.syncFromStore(store, clearRunning = true) } catch (_: Exception) {}
        gone.countDown()
      }

      override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        try { RuntimeState.log("link", "failure ${t.message}", isError = true) } catch (_: Exception) {}
        fx.killAcp()
        try { RuntimeState.syncFromStore(store, clearRunning = true) } catch (_: Exception) {}
        gone.countDown()
      }
    })
    ws = socket
    gone.await()
    ws = null
  }

  private fun injectSessionMcp(raw: String): String {
    return try {
      val j = JSONObject(raw)
      if (j.optString("method", "") != "session/new") return raw
      val params = j.optJSONObject("params") ?: JSONObject()
      params.put("cwd", fx.homeDir.absolutePath)

      val hdrs = JSONArray().put(
        JSONObject().put("name", "Authorization").put("value", "Bearer ${mcp.localToken}")
      )
      val servers = JSONArray().put(
        JSONObject()
          .put("name", "phone")
          .put("type", "http")
          .put("url", mcp.phoneMcpUrl)
          .put("headers", hdrs)
      )
      if (store.connected) {
        servers.put(
          JSONObject()
            .put("name", "agents")
            .put("type", "http")
            .put("url", mcp.agentsMcpUrl)
            .put("headers", JSONArray(hdrs.toString()))
        )
      }
      params.put("mcpServers", servers)
      j.put("params", params)

      val meta = j.optJSONObject("_meta") ?: JSONObject()
      val fxMeta = meta.optJSONObject("fx") ?: JSONObject()
      fxMeta.put("profileMcpServers", true)
      meta.put("fx", fxMeta)
      j.put("_meta", meta)
      j.toString()
    } catch (_: Exception) {
      raw
    }
  }

  private fun replyMethodUnsupported(webSocket: WebSocket, text: String) {
    try {
      val j = JSONObject(text)
      if (!j.has("id") || !j.has("method")) return
      val err = JSONObject()
        .put("jsonrpc", "2.0")
        .put("id", j.get("id"))
        .put("error", JSONObject().put("code", -32000).put("message", "On-device fx is off in Settings."))
      webSocket.send(err.toString())
    } catch (_: Exception) {}
  }

  companion object {
    fun formatPromptPreview(raw: String): String {
      return try {
        val j = JSONObject(raw)
        val params = j.optJSONObject("params") ?: return raw.take(100)
        val promptRaw = params.opt("prompt")
        if (promptRaw is JSONArray) {
          val sb = StringBuilder()
          for (i in 0 until promptRaw.length()) {
            val block = promptRaw.optJSONObject(i) ?: continue
            if (block.optString("type", "") == "text") {
              val t = block.optString("text", "").trim()
              if (t.isNotBlank()) {
                if (sb.isNotEmpty()) sb.append(" ")
                sb.append(t)
              }
            }
          }
          val text = sb.toString().take(100)
          if (text.isNotBlank()) "Prompt: $text" else j.optString("method", "session/prompt")
        } else {
          val prompt = params.optString("prompt", "").trim()
          if (prompt.isNotBlank()) "Prompt: ${prompt.take(100)}" else j.optString("method", "session/prompt")
        }
      } catch (_: Exception) {
        raw.take(100)
      }
    }

    fun extractAskText(body: String): String {
      val j = try { JSONObject(body) } catch (_: Exception) { null }
      if (j == null) {
        return body.ifBlank { "No text reply (done)" }
      }
      val text = j.optString("text", "")
      if (text.isNotBlank()) return text
      val err = j.optString("error", "")
      if (err.isNotBlank()) return err
      val tid = j.optString("taskId", "").takeIf { it.isNotBlank() }
      val st = j.optString("status", "")
      return "No text reply (${tid ?: st.ifBlank { "done" }})"
    }

    fun respondApproval(ctx: Context, taskId: String, allow: Boolean, note: String = "") {
      val store = Store(ctx)
      val base = store.computerUrl ?: return
      val tok = store.token ?: return
      Thread {
        try {
          val client = OkHttpClient()
          val resp = JSONObject()
            .put("decision", if (allow) "allow" else "deny")
          if (note.isNotBlank()) resp.put("note", note)
          val body = JSONObject().put("response", resp).put("wait", false)
          val req = Request.Builder()
            .url("$base/tasks/$taskId/respond")
            .header("Authorization", "Bearer $tok")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
          client.newCall(req).execute().close()
        } catch (_: Exception) {}
      }.start()
    }
  }
}
