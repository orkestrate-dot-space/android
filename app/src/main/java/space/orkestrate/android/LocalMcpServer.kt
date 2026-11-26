package space.orkestrate.android

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

/** Android-side safe tools. Implementations live in the service layer; tests inject fakes. */
interface AndroidTools {
  @Throws(ToolException::class)
  fun observe(): JSONObject
  @Throws(ToolException::class)
  fun act(args: JSONObject): JSONObject
  @Throws(ToolException::class)
  fun apps(args: JSONObject): JSONObject
  @Throws(ToolException::class)
  fun notifications(): JSONObject
}

class ToolException(message: String) : Exception(message)

/** Gated-off default: every tool reports the missing permission, never crashes. */
class DisabledAndroidTools : AndroidTools {
  private fun gated(): JSONObject =
    throw ToolException("permission not enabled")
  override fun observe(): JSONObject = gated()
  override fun act(args: JSONObject): JSONObject = gated()
  override fun apps(args: JSONObject): JSONObject = gated()
  override fun notifications(): JSONObject = gated()
}

/** Mesh proxy for the `agents_*` tools. Implemented with [MeshClient] on device. */
interface AgentsProxy {
  @Throws(Exception::class)
  fun list(): JSONObject
  @Throws(Exception::class)
  fun session(args: JSONObject): JSONObject
  @Throws(Exception::class)
  fun send(args: JSONObject): JSONObject
  @Throws(Exception::class)
  fun task(args: JSONObject): JSONObject
}

/** Loopback LLM proxy: swaps the local token for the real key upstream. */
interface LlmForwarder {
  data class Reply(val status: Int, val contentType: String, val body: ByteArray)
  @Throws(Exception::class)
  fun forward(path: String, body: ByteArray): Reply
}

/**
 * Lightweight localhost HTTP server (127.0.0.1 only) with a random
 * per-process Bearer token:
 *
 * - `POST /mcp/android` — JSON-RPC 2.0 MCP: `observe`, `act`, `apps`,
 *   `notifications`. Zero `shell`, zero `exec`, zero `files.delete`.
 * - `POST /mcp/agents` — JSON-RPC 2.0 MCP proxying `agents_list`,
 *   `agents_session`, `agents_send`, `agents_task` to [MeshClient].
 * - `POST` under `/llm/` — loopback OpenAI-compatible proxy swapping the local
 *   token for the real `agentApiKey`.
 *
 * Tokens ride `Authorization: Bearer` headers only — never query params,
 * never logs. JVM-pure so it is unit-testable; Android wires real
 * implementations of [AndroidTools]/[AgentsProxy]/[LlmForwarder].
 */
class LocalMcpServer(
  port: Int = 0,
  val localToken: String = generateToken(),
  val androidTools: AndroidTools = DisabledAndroidTools(),
  val agentsProxy: AgentsProxy? = null,
  val llm: LlmForwarder? = null,
) {
  @Volatile private var server: ServerSocket? = null
  @Volatile private var running = false
  @Volatile var actualPort: Int = port
    private set

  fun start() {
    if (running) return
    running = true
    val ss = ServerSocket(actualPort, 16, InetAddress.getByName("127.0.0.1"))
    server = ss
    actualPort = ss.localPort
    Thread {
      while (running) {
        val sock = try { ss.accept() } catch (_: Exception) { break }
        Thread { handle(sock) }.apply { isDaemon = true }.start()
      }
    }.apply { isDaemon = true }.start()
  }

  fun stop() {
    running = false
    try { server?.close() } catch (_: Exception) {}
    server = null
  }

  private fun handle(sock: Socket) {
    try {
      sock.use { s ->
        s.soTimeout = 60_000
        val inp = BufferedInputStream(s.getInputStream())
        val out = s.getOutputStream()
        val head = readHeaders(inp) ?: return
        val (method, path) = parseRequestLine(head.line)
        val contentLength = head.headers["content-length"]?.toIntOrNull() ?: 0
        val body = ByteArray(contentLength.coerceAtLeast(0))
        var read = 0
        while (read < body.size) {
          val n = inp.read(body, read, body.size - read)
          if (n < 0) break
          read += n
        }
        val authed = head.headers["authorization"] == "Bearer $localToken"
        val resp = route(method, path, body, head.headers, authed)
        val bodyBytes = resp.body
        val headers = "HTTP/1.1 ${resp.status} ${resp.reason}\r\n" +
          "Content-Type: ${resp.contentType}\r\n" +
          "Content-Length: ${bodyBytes.size}\r\n" +
          "Connection: close\r\n\r\n"
        out.write(headers.toByteArray(StandardCharsets.UTF_8))
        out.write(bodyBytes)
        out.flush()
      }
    } catch (_: Exception) {
      try { sock.close() } catch (_: Exception) {}
    }
  }

  private data class Head(val line: String, val headers: Map<String, String>)
  private data class Resp(val status: Int, val reason: String, val contentType: String, val body: ByteArray)

  private fun readHeaders(inp: BufferedInputStream): Head? {
    val buf = ByteArrayOutputStream()
    var prev = intArrayOf(0, 0, 0, 0)
    while (true) {
      val c = inp.read()
      if (c < 0) return null
      buf.write(c)
      prev = intArrayOf(prev[1], prev[2], prev[3], c)
      if (prev[0] == 13 && prev[1] == 10 && prev[2] == 13 && prev[3] == 10) break
      if (buf.size() > 65536) return null
    }
    val text = buf.toString("UTF-8")
    val lines = text.split("\r\n")
    val headers = HashMap<String, String>()
    for (l in lines.drop(1)) {
      if (l.isEmpty()) continue
      val i = l.indexOf(':')
      if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
    }
    return Head(lines.firstOrNull() ?: "", headers)
  }

  private fun parseRequestLine(line: String): Pair<String, String> {
    val parts = line.split(' ')
    return if (parts.size >= 2) parts[0].uppercase() to parts[1] else "" to "/"
  }

  private fun route(
    method: String,
    path: String,
    body: ByteArray,
    headers: Map<String, String>,
    authed: Boolean,
  ): Resp {
    if (method != "POST") return Resp(405, "Method Not Allowed", "application/json", err("method_not_allowed"))
    if (!authed) return Resp(401, "Unauthorized", "application/json", err("unauthorized"))
    val cleanPath = path.substringBefore('?')
    return when {
      cleanPath == "/mcp/android" -> jsonResp(handleRpc(body, ANDROID_TOOLS, ::callAndroid))
      cleanPath == "/mcp/agents" -> jsonResp(handleRpc(body, AGENTS_TOOLS, ::callAgents))
      cleanPath.startsWith("/llm/") -> forwardLlm(cleanPath.removePrefix("/llm"), body)
      else -> Resp(404, "Not Found", "application/json", err("not_found"))
    }
  }

  private fun jsonResp(text: String) =
    Resp(200, "OK", "application/json", text.toByteArray(StandardCharsets.UTF_8))

  private fun err(code: String) =
    JSONObject().put("error", code).toString().toByteArray(StandardCharsets.UTF_8)

  // ---- JSON-RPC dispatch ----

  private fun handleRpc(body: ByteArray, tools: List<ToolDef>, call: (String, JSONObject) -> JSONObject): String {
    val req = try {
      JSONObject(body.toString(StandardCharsets.UTF_8))
    } catch (_: Exception) {
      return rpcError(null, -32700, "parse error")
    }
    val id = if (req.has("id")) req.get("id") else null
    val method = req.optString("method", "")
    val params = req.optJSONObject("params") ?: JSONObject()
    return when (method) {
      "tools/list" -> rpcResult(id, JSONObject().put("tools", JSONArray().apply {
        for (t in tools) put(JSONObject().put("name", t.name).put("description", t.description).put("inputSchema", t.schema))
      }))
      "tools/call" -> {
        val name = params.optString("name", "")
        val args = params.optJSONObject("arguments") ?: JSONObject()
        try {
          rpcResult(id, call(name, args))
        } catch (e: ToolException) {
          rpcResult(id, toolError(e.message ?: "tool failed"))
        } catch (e: Exception) {
          rpcResult(id, toolError("tool failed"))
        }
      }
      else -> rpcError(id, -32601, "method not found")
    }
  }

  private fun rpcResult(id: Any?, result: JSONObject): String {
    val o = JSONObject().put("jsonrpc", "2.0").put("result", result)
    if (id != null) o.put("id", id)
    return o.toString()
  }

  private fun rpcError(id: Any?, code: Int, message: String): String {
    val o = JSONObject().put("jsonrpc", "2.0")
      .put("error", JSONObject().put("code", code).put("message", message))
    if (id != null) o.put("id", id)
    return o.toString()
  }

  private fun toolError(message: String): JSONObject = JSONObject()
    .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", message)))
    .put("isError", true)

  private fun toolText(text: String): JSONObject = JSONObject()
    .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text)))

  // ---- /mcp/android: the ONLY safe tools ----

  data class ToolDef(val name: String, val description: String, val schema: JSONObject)

  private fun objSchema(vararg props: String): JSONObject {
    val p = JSONObject()
    for (name in props) p.put(name, JSONObject().put("type", "string"))
    return JSONObject().put("type", "object").put("properties", p)
  }

  private val ANDROID_TOOLS: List<ToolDef> by lazy {
    listOf(
      ToolDef("observe", "Read the current screen as a compact @eN accessibility tree.", objSchema()),
      ToolDef("act", "Tap, type, scroll, back, home, or open an intent/package. Args: op, ref?, text?, package?, uri?.", objSchema("op", "ref", "text", "package", "uri")),
      ToolDef("apps", "List launchable apps. Optional query filter.", objSchema("query")),
      ToolDef("notifications", "List current notifications.", objSchema()),
    )
  }

  private fun callAndroid(name: String, args: JSONObject): JSONObject {
    val text = when (name) {
      "observe" -> androidTools.observe().toString()
      "act" -> androidTools.act(args).toString()
      "apps" -> androidTools.apps(args).toString()
      "notifications" -> androidTools.notifications().toString()
      else -> throw ToolException("unknown tool: $name")
    }
    return toolText(text)
  }

  // ---- /mcp/agents ----

  private val AGENTS_TOOLS: List<ToolDef> by lazy {
    listOf(
      ToolDef("agents_list", "List mesh peers.", objSchema()),
      ToolDef("agents_session", "Open a session with a peer. Args: peer, task?.", objSchema("peer", "task")),
      ToolDef("agents_send", "Send a message on a session. Args: sessionId, message.", objSchema("sessionId", "message")),
      ToolDef("agents_task", "Inspect, respond to, or cancel a task. Args: op, id, response?.", objSchema("op", "id", "response")),
    )
  }

  private fun callAgents(name: String, args: JSONObject): JSONObject {
    val proxy = agentsProxy ?: throw ToolException("agents not connected")
    val text = when (name) {
      "agents_list" -> proxy.list().toString()
      "agents_session" -> proxy.session(args).toString()
      "agents_send" -> proxy.send(args).toString()
      "agents_task" -> proxy.task(args).toString()
      else -> throw ToolException("unknown tool: $name")
    }
    return toolText(text)
  }

  // ---- /llm/* ----

  private fun forwardLlm(path: String, body: ByteArray): Resp {
    val fwd = llm ?: return Resp(501, "Not Implemented", "application/json", err("llm_not_configured"))
    return try {
      val r = fwd.forward(path, body)
      Resp(r.status, if (r.status in 200..299) "OK" else "Upstream Error", r.contentType, r.body)
    } catch (_: Exception) {
      Resp(502, "Bad Gateway", "application/json", err("llm_upstream_failed"))
    }
  }

  companion object {
    fun generateToken(): String {
      val bytes = ByteArray(32)
      SecureRandom().nextBytes(bytes)
      val hex = StringBuilder(64)
      for (b in bytes) hex.append(String.format("%02x", b))
      return hex.toString()
    }
  }
}
