package space.orkestrate.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.SecureRandom
import java.util.Base64

/**
 * Loopback-only (`127.0.0.1`) HTTP server exposing:
 * - `POST /mcp/phone`  - safe mobile tools ONLY (`observe`, `act`, `apps`, `notifications`)
 * - `POST /mcp/agents` - proxy to `@orkestrate/agents` (`agents_list`, `agents_session`, `agents_send`, `agents_task`)
 * - `POST /llm/...`    - swaps the random per-process localToken for `store.apiKey` upstream
 *
 * SAFETY: Never exposes `shell`, `exec`, `files`, or `delete`.
 */
class LocalMcpServer(
  private val ctx: Context?,
  private val store: Store?,
  private val onAgentsCall: ((String, JSONObject) -> JSONObject)? = null,
) {
  val localToken: String = run {
    val b = ByteArray(24)
    SecureRandom().nextBytes(b)
    Base64.getUrlEncoder().withoutPadding().encodeToString(b)
  }

  @Volatile var port: Int = 0
    private set
  @Volatile var llmUpstreamBaseUrl: String = "https://openrouter.ai/api/v1"

  val phoneMcpUrl: String get() = "http://127.0.0.1:$port/mcp/phone"
  val agentsMcpUrl: String get() = "http://127.0.0.1:$port/mcp/agents"
  val llmUrl: String get() = "http://127.0.0.1:$port/llm"

  @Volatile private var server: ServerSocket? = null
  @Volatile private var running = false
  @Volatile private var lastNodes: List<ScreenTree.Node> = emptyList()

  @Synchronized
  fun start(requestedPort: Int = 0): Int {
    if (running && server != null && port > 0) return port
    val s = ServerSocket(requestedPort, 16, InetAddress.getByName("127.0.0.1"))
    server = s
    port = s.localPort
    running = true
    Thread {
      while (running) {
        try {
          val sock = s.accept()
          Thread { handleClient(sock) }.apply { isDaemon = true; start() }
        } catch (_: Exception) {
          if (!running) break
        }
      }
    }.apply { isDaemon = true; start() }
    return port
  }

  @Synchronized
  fun stop() {
    running = false
    try { server?.close() } catch (_: Exception) {}
    server = null
  }

  private fun handleClient(sock: Socket) {
    sock.use { s ->
      val inp = BufferedInputStream(s.getInputStream())
      val out = s.getOutputStream()
      val reqLine = readLine(inp) ?: return
      val parts = reqLine.split(" ")
      if (parts.size < 2) return
      val method = parts[0].uppercase()
      val path = parts[1].substringBefore("?")

      val headers = mutableMapOf<String, String>()
      while (true) {
        val h = readLine(inp) ?: break
        if (h.isEmpty()) break
        val idx = h.indexOf(':')
        if (idx > 0) headers[h.substring(0, idx).trim().lowercase()] = h.substring(idx + 1).trim()
      }

      val auth = headers["authorization"] ?: ""
      if (auth != "Bearer $localToken") {
        writeJson(out, 401, JSONObject().put("error", "unauthorized"))
        return
      }

      val len = headers["content-length"]?.toIntOrNull() ?: 0
      val bodyBytes = if (len > 0) readExact(inp, minOf(len, 8 * 1024 * 1024)) else ByteArray(0)
      val bodyStr = bodyBytes.toString(Charsets.UTF_8)

      when {
        path == "/mcp/phone" && method == "POST" -> writeMcp(out, handlePhoneMcp(bodyStr))
        path == "/mcp/agents" && method == "POST" -> writeMcp(out, handleAgentsMcp(bodyStr))
        path.startsWith("/llm") -> proxyLlm(method, path.removePrefix("/llm"), headers, bodyBytes, out)
        else -> writeJson(out, 404, JSONObject().put("error", "not found"))
      }
    }
  }

  private val mcpSessionId: String = java.util.UUID.randomUUID().toString()

  private fun handlePhoneMcp(body: String): JSONObject? {
    val req = try { JSONObject(body) } catch (_: Exception) { return rpcErr(null, -32700, "parse error") }
    val id = if (req.has("id")) req.get("id") else null
    val method = req.optString("method", "")
    val params = req.optJSONObject("params") ?: JSONObject()

    return when {
      method == "initialize" -> {
        val pv = params.optString("protocolVersion", "").ifBlank { "2024-11-05" }
        rpcOk(
          id,
          JSONObject()
            .put("protocolVersion", pv)
            .put("capabilities", JSONObject().put("tools", JSONObject()))
            .put("serverInfo", JSONObject().put("name", "phone").put("version", "0.1.3"))
        )
      }
      method.startsWith("notifications/") -> null
      method == "tools/list" -> rpcOk(id, JSONObject().put("tools", phoneTools()))
      method == "tools/call" -> {
        val name = params.optString("name", "")
        val args = params.optJSONObject("arguments") ?: JSONObject()
        val result = callPhoneTool(name, args)
        val ok = !result.has("error")
        try { RuntimeState.log("phone", "phone.$name ${if (ok) "ok" else "error"}", isError = !ok) } catch (_: Exception) {}
        rpcOk(id, JSONObject().put("content", JSONArray().put(JSONObject().put("type", "text").put("text", result.toString(2)))))
      }
      else -> rpcErr(id, -32601, "method not found: $method")
    }
  }

  private fun handleAgentsMcp(body: String): JSONObject? {
    val req = try { JSONObject(body) } catch (_: Exception) { return rpcErr(null, -32700, "parse error") }
    val id = if (req.has("id")) req.get("id") else null
    val method = req.optString("method", "")
    val params = req.optJSONObject("params") ?: JSONObject()

    return when {
      method == "initialize" -> {
        val pv = params.optString("protocolVersion", "").ifBlank { "2024-11-05" }
        rpcOk(
          id,
          JSONObject()
            .put("protocolVersion", pv)
            .put("capabilities", JSONObject().put("tools", JSONObject()))
            .put("serverInfo", JSONObject().put("name", "agents").put("version", "0.2.0"))
        )
      }
      method.startsWith("notifications/") -> null
      method == "tools/list" -> rpcOk(id, JSONObject().put("tools", agentsTools()))
      method == "tools/call" -> {
        val name = params.optString("name", "")
        val args = params.optJSONObject("arguments") ?: JSONObject()
        val res = onAgentsCall?.invoke(name, args)
          ?: JSONObject().put("error", "Not connected to computer")
        val ok = !res.has("error")
        try { RuntimeState.log("agents", "agents.$name ${if (ok) "ok" else "error"}", isError = !ok) } catch (_: Exception) {}
        rpcOk(id, JSONObject().put("content", JSONArray().put(JSONObject().put("type", "text").put("text", res.toString(2)))))
      }
      else -> rpcErr(id, -32601, "method not found: $method")
    }
  }

  private fun phoneTools(): JSONArray {
    return JSONArray()
      .put(
        JSONObject()
          .put("name", "observe")
          .put("description", "Read the current Android screen as a compact @e1.. tree.")
          .put("annotations", JSONObject().put("readOnlyHint", true))
          .put("inputSchema", JSONObject().put("type", "object").put("properties", JSONObject()))
      )
      .put(
        JSONObject()
          .put("name", "act")
          .put("description", "Tap @eN or (x,y), type text, scroll, go back/home, or open a URL/package.")
          .put(
            "inputSchema",
            JSONObject()
              .put("type", "object")
              .put(
                "properties",
                JSONObject()
                  .put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("tap", "type", "scroll", "back", "home", "open"))))
                  .put("ref", JSONObject().put("type", "string"))
                  .put("x", JSONObject().put("type", "number"))
                  .put("y", JSONObject().put("type", "number"))
                  .put("text", JSONObject().put("type", "string"))
                  .put("direction", JSONObject().put("type", "string"))
                  .put("package", JSONObject().put("type", "string"))
                  .put("url", JSONObject().put("type", "string"))
              )
              .put("required", JSONArray().put("action"))
          )
      )
      .put(
        JSONObject()
          .put("name", "apps")
          .put("description", "List installed launchable apps or open one by package.")
          .put(
            "inputSchema",
            JSONObject()
              .put("type", "object")
              .put(
                "properties",
                JSONObject()
                  .put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("list", "open"))))
                  .put("package", JSONObject().put("type", "string"))
                  .put("query", JSONObject().put("type", "string"))
              )
          )
      )
      .put(
        JSONObject()
          .put("name", "notifications")
          .put("description", "List current Android notifications.")
          .put("annotations", JSONObject().put("readOnlyHint", true))
          .put("inputSchema", JSONObject().put("type", "object").put("properties", JSONObject()))
      )
  }

  private fun agentsTools(): JSONArray {
    fun tool(name: String, desc: String, props: JSONObject, ro: Boolean = false): JSONObject =
      JSONObject()
        .put("name", name)
        .put("description", desc)
        .apply { if (ro) put("annotations", JSONObject().put("readOnlyHint", true)) }
        .put("inputSchema", JSONObject().put("type", "object").put("properties", props))

    return JSONArray()
      .put(tool("agents_list", "List available agents on your computer.", JSONObject().put("agent", JSONObject().put("type", "string")), ro = true))
      .put(tool("agents_session", "Manage agent sessions (new, list, load, resume, fork, close, delete).", JSONObject().put("agent", JSONObject().put("type", "string")).put("action", JSONObject().put("type", "string"))))
      .put(tool("agents_send", "Send a prompt to an agent on your computer.", JSONObject().put("to", JSONObject().put("type", "string")).put("prompt", JSONObject().put("type", "string"))))
      .put(tool("agents_task", "Check, wait on, respond to, or cancel a task.", JSONObject().put("taskId", JSONObject().put("type", "string"))))
  }

  private fun callPhoneTool(name: String, args: JSONObject): JSONObject {
    return when (name) {
      "observe" -> {
        val svc = PhoneAccessibilityService.instance
          ?: return JSONObject().put("error", "Screen access permission not enabled in Android Settings.")
        val (pkg, nodes) = svc.observeNodes()
        lastNodes = nodes
        JSONObject()
          .put("package", pkg)
          .put("tree", ScreenTree.formatCompactTree(nodes))
      }
      "act" -> {
        val action = args.optString("action", "")
        if (action == "open") {
          val c = ctx ?: return JSONObject().put("error", "no context")
          val url = args.optString("url", "")
          val pkg = args.optString("package", "")
          val intent = if (url.isNotBlank()) {
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          } else {
            c.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              ?: return JSONObject().put("error", "app not found: $pkg")
          }
          c.startActivity(intent)
          return JSONObject().put("ok", true)
        }
        val svc = PhoneAccessibilityService.instance
          ?: return JSONObject().put("error", "Screen access permission not enabled in Android Settings.")
        val ok = when (action) {
          "tap" -> {
            val pt = args.optString("ref", "").takeIf { it.isNotBlank() }?.let { ScreenTree.resolveRef(lastNodes, it) }
            val x = pt?.first?.toFloat() ?: args.optDouble("x", -1.0).toFloat()
            val y = pt?.second?.toFloat() ?: args.optDouble("y", -1.0).toFloat()
            if (x < 0f || y < 0f) return JSONObject().put("error", "tap needs ref or x,y")
            svc.tap(x, y)
          }
          "type" -> svc.setFocusedText(args.optString("text", ""))
          "scroll" -> {
            val dir = args.optString("direction", "down")
            when (dir) {
              "up" -> svc.swipe(540f, 700f, 540f, 1600f)
              "left" -> svc.swipe(850f, 1100f, 200f, 1100f)
              "right" -> svc.swipe(200f, 1100f, 850f, 1100f)
              else -> svc.swipe(540f, 1600f, 540f, 700f)
            }
          }
          "back" -> svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
          "home" -> svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
          else -> return JSONObject().put("error", "unsupported action: $action")
        }
        JSONObject().put("ok", ok)
      }
      "apps" -> {
        val c = ctx ?: return JSONObject().put("error", "no context")
        val act = args.optString("action", "list")
        if (act == "open") {
          val pkg = args.optString("package", "")
          val intent = c.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return JSONObject().put("error", "app not found: $pkg")
          c.startActivity(intent)
          return JSONObject().put("ok", true)
        }
        val query = args.optString("query", "").lowercase()
        val pm = c.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(main, 0)
          .map { it.activityInfo.packageName }
          .distinct()
          .filter { query.isEmpty() || it.lowercase().contains(query) }
          .take(40)
        JSONObject().put("apps", JSONArray(apps))
      }
      "notifications" -> {
        val listener = PhoneNotificationListener.instance
          ?: return JSONObject().put("error", "Notification access permission not enabled in Android Settings.")
        JSONObject().put("notifications", listener.listCompact())
      }
      else -> JSONObject().put("error", "unknown tool: $name")
    }
  }

  private val opencodeSessionId: String = "orkestrate-${java.util.UUID.randomUUID()}"

  private fun proxyLlm(method: String, suffix: String, headers: Map<String, String>, body: ByteArray, out: OutputStream) {
    val realKey = store?.apiKey
    if (realKey.isNullOrBlank()) {
      writeJson(out, 401, JSONObject().put("error", "API key not configured"))
      return
    }
    try {
      val target = llmUpstreamBaseUrl.trimEnd('/') + suffix
      val conn = (URL(target).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 15_000
        readTimeout = 120_000
        setRequestProperty("Authorization", "Bearer $realKey")
        headers["content-type"]?.let { setRequestProperty("Content-Type", it) }
        val ocSession = headers["x-opencode-session"]?.takeIf { it.isNotBlank() }
        if (ocSession != null) {
          setRequestProperty("x-opencode-session", ocSession)
        } else if (target.contains("opencode.ai/zen/go")) {
          setRequestProperty("x-opencode-session", opencodeSessionId)
        }
        if (body.isNotEmpty()) {
          doOutput = true
          outputStream.use { it.write(body) }
        }
      }
      val code = conn.responseCode
      val stream = if (code >= 400) conn.errorStream else conn.inputStream
      val respBytes = stream?.readBytes() ?: ByteArray(0)
      val ct = conn.contentType ?: "application/json"
      val hdr = "HTTP/1.1 $code OK\r\nContent-Type: $ct\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
      out.write(hdr.toByteArray(Charsets.US_ASCII))
      out.write(respBytes)
      out.flush()
    } catch (e: Exception) {
      writeJson(out, 502, JSONObject().put("error", e.message ?: "upstream error"))
    }
  }

  private fun rpcOk(id: Any?, result: JSONObject): JSONObject =
    JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL).put("result", result)

  private fun rpcErr(id: Any?, code: Int, msg: String): JSONObject =
    JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL)
      .put("error", JSONObject().put("code", code).put("message", msg))

  private fun writeMcp(out: OutputStream, json: JSONObject?) {
    if (json == null) {
      val hdr = "HTTP/1.1 202 Accepted\r\nMcp-Session-Id: $mcpSessionId\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
      out.write(hdr.toByteArray(Charsets.US_ASCII))
      out.flush()
      return
    }
    writeJson(out, 200, json, mapOf("Mcp-Session-Id" to mcpSessionId))
  }

  private fun writeJson(out: OutputStream, status: Int, json: JSONObject, extraHeaders: Map<String, String> = emptyMap()) {
    val bytes = json.toString().toByteArray(Charsets.UTF_8)
    val sb = StringBuilder("HTTP/1.1 $status OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\n")
    for ((k, v) in extraHeaders) sb.append("$k: $v\r\n")
    sb.append("Connection: close\r\n\r\n")
    out.write(sb.toString().toByteArray(Charsets.US_ASCII))
    out.write(bytes)
    out.flush()
  }

  private fun readLine(inp: InputStream): String? {
    val buf = ByteArrayOutputStream()
    while (true) {
      val b = inp.read()
      if (b == -1) return if (buf.size() == 0) null else buf.toString(Charsets.US_ASCII.name())
      if (b == '\n'.code) break
      if (b != '\r'.code) buf.write(b)
    }
    return buf.toString(Charsets.US_ASCII.name())
  }

  private fun readExact(inp: InputStream, n: Int): ByteArray {
    val out = ByteArray(n)
    var off = 0
    while (off < n) {
      val r = inp.read(out, off, n - off)
      if (r <= 0) break
      off += r
    }
    return if (off == n) out else out.copyOf(off)
  }
}
