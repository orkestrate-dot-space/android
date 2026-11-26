package space.orkestrate.android

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure fx spawn/config builders (no Android: unit-testable on the JVM).
 *
 * The on-device agent runs `libfx.so acp --auto`. Safety posture for this
 * app is deny-by-default: fx's own built-in `bash`, `write`, `edit`,
 * `glob` and `grep` tools are denied (`"*": "deny"`), so the agent can only
 * act through the loopback MCP servers (`/mcp/android`, `/mcp/agents`),
 * which themselves expose only safe tools (no shell, no file deletion).
 *
 * The custom LLM provider points at the loopback LLM proxy with a local
 * token reference (`bearer_token_env`). The real `agentApiKey` is never
 * written into `settings.json`; LocalMcpServer swaps the local token for
 * the real key when forwarding upstream.
 */
object FxConfig {
  /** Tools fx must never run as built-ins. Deny-by-default. */
  val DENIED_BUILTINS = listOf("bash", "write", "edit", "glob", "grep")

  /** `libfx.so acp --auto` (native ACP-over-stdio bridge). */
  fun acpArgv(fxBin: String): List<String> = listOf(fxBin, "acp", "--auto")

  /**
   * fxhome/.fx/settings.json: custom OpenAI-compatible provider pointed at
   * the loopback LLM proxy, built-in tools denied, and both MCP servers
   * configured via `bearer_token_env` (the per-process loopback token env
   * var — never the real API key).
   */
  fun buildSettings(model: String, llmUrl: String, localTokenEnv: String = "ORK_LOOPBACK_TOKEN"): JSONObject {
    val permission = JSONObject()
    for (tool in DENIED_BUILTINS) permission.put(tool, JSONObject().put("*", "deny"))
    val mcpServers = JSONObject()
      .put("android", JSONObject()
        .put("url", "http://127.0.0.1:PORT/mcp/android")
        .put("bearer_token_env", localTokenEnv))
      .put("agents", JSONObject()
        .put("url", "http://127.0.0.1:PORT/mcp/agents")
        .put("bearer_token_env", localTokenEnv))
    return JSONObject()
      .put("provider", "custom")
      .put("permission_mode", "auto")
      .put("permission", permission)
      .put("mcp_servers", mcpServers)
      .put("providers", JSONObject().put("custom", JSONObject()
        .put("protocol", "openai-chat-completions")
        .put("base_url", llmUrl)
        // Local loopback token env (NOT the real key): the proxy swaps this
        // bearer for the real key when forwarding upstream.
        .put("auth", JSONObject().put("type", "bearer").put("env", localTokenEnv))
        .put("model_metadata", JSONObject().put(model, JSONObject()
          .put("context_window", 128000)
          .put("max_output_tokens", 8192)
          .put("supports_tool_use", true)))))
      .put("models", JSONObject().put("custom", model))
  }

  /**
   * fxhome/.fx/mcp.json: the two loopback MCP servers, both authenticated
   * via the per-process loopback token env var.
   */
  fun buildMcpJson(port: Int, localTokenEnv: String = "ORK_LOOPBACK_TOKEN"): JSONObject {
    fun server(path: String) = JSONObject()
      .put("type", "streamable-http")
      .put("url", "http://127.0.0.1:$port$path")
      .put("headers", JSONObject().put("Authorization", "Bearer \$${localTokenEnv}"))
      .put("bearer_token_env", localTokenEnv)
    return JSONObject().put("mcpServers", JSONObject()
      .put("android", server("/mcp/android"))
      .put("agents", server("/mcp/agents")))
  }

  /** fxhome/.fx/AGENTS.md: short on-device operating rules. */
  fun buildAgentsMd(peerName: String): String = """
    # On-device agent

    You run on $peerName via Orkestrate for Android.

    - Use the `android` tools to observe and act on the screen. Prefer `observe` before `act`.
    - Use the `agents` tools to reach the mesh: list peers, open sessions, send messages, track tasks.
    - Never ask for secrets. Tokens stay in headers, never in URLs or logs.
    - If a risky action needs the user, ask through the session, not through side channels.
  """.trimIndent()

  /** Substitute the real port into a settings template using PORT placeholder. */
  fun withPort(json: JSONObject, port: Int): JSONObject =
    JSONObject(json.toString().replace("127.0.0.1:PORT", "127.0.0.1:$port"))

  /** All MCP server ids configured by [buildSettings]. */
  fun mcpServerIds(settings: JSONObject): List<String> {
    val out = ArrayList<String>()
    val servers = settings.optJSONObject("mcp_servers") ?: return out
    val keys = servers.keys()
    while (keys.hasNext()) out.add(keys.next())
    return out
  }

  /** Tool names denied in [settings] (`tool -> "*" deny`). */
  fun deniedTools(settings: JSONObject): List<String> {
    val out = ArrayList<String>()
    val perm = settings.optJSONObject("permission") ?: return out
    val keys = perm.keys()
    while (keys.hasNext()) {
      val tool = keys.next()
      if (perm.optJSONObject(tool)?.optString("*") == "deny") out.add(tool)
    }
    return out
  }
}
