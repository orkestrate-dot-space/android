package space.orkestrate.android

import org.json.JSONObject

/**
 * Pure config builders for vanilla `fx` on Android (unit-testable on the JVM).
 *
 * Built-in coding/shell tools (`bash`, `write`, `edit`, `glob`, `grep`) are
 * strictly denied. The real API key is never written into `settings.json` -
 * `fx` authenticates to the loopback LLM proxy via `PHONE_AGENT_API_KEY`.
 */
object FxConfig {
  fun askArgv(fxBin: String, sessionId: String?, prompt: String): List<String> {
    val cmd = mutableListOf(fxBin, "ask", "--json", "--auto")
    if (!sessionId.isNullOrBlank()) {
      cmd.add("--resume")
      cmd.add(sessionId)
    }
    cmd.add(prompt)
    return cmd
  }

  fun acpArgv(fxBin: String): List<String> = listOf(fxBin, "acp", "--auto")

  fun buildSettings(model: String, llmUrl: String, reviewerModel: String = model): JSONObject {
    val modelMeta = JSONObject()
    for (m in setOf(model, reviewerModel)) {
      modelMeta.put(
        m,
        JSONObject()
          .put("context_window", 128000)
          .put("max_output_tokens", 8192)
          .put("supports_tool_use", true)
      )
    }
    val denyAll = JSONObject().put("*", "deny")
    val permissions = JSONObject()
      .put("bash", JSONObject(denyAll.toString()))
      .put("write", JSONObject(denyAll.toString()))
      .put("edit", JSONObject(denyAll.toString()))
      .put("glob", JSONObject(denyAll.toString()))
      .put("grep", JSONObject(denyAll.toString()))

    return JSONObject()
      .put("provider", "custom")
      .put("permission_mode", "auto")
      .put("permission", permissions)
      .put(
        "providers",
        JSONObject().put(
          "custom",
          JSONObject()
            .put("protocol", "openai-chat-completions")
            .put("base_url", llmUrl)
            .put(
              "auth",
              JSONObject()
                .put("type", "bearer")
                .put("env", "PHONE_AGENT_API_KEY")
            )
            .put("reviewer_model", reviewerModel)
            .put("model_metadata", modelMeta)
        )
      )
      .put("models", JSONObject().put("custom", model))
  }

  /**
   * `fx` uses root key `"mcp"` and `"bearer_token_env"` (never Authorization in headers).
   */
  fun buildMcpJson(phoneUrl: String, agentsUrl: String? = null): JSONObject {
    val servers = JSONObject()
    servers.put(
      "phone",
      JSONObject()
        .put("type", "http")
        .put("url", phoneUrl)
        .put("bearer_token_env", "PHONE_AGENT_API_KEY")
    )
    if (!agentsUrl.isNullOrBlank()) {
      servers.put(
        "agents",
        JSONObject()
          .put("type", "http")
          .put("url", agentsUrl)
          .put("bearer_token_env", "PHONE_AGENT_API_KEY")
      )
    }
    return JSONObject().put("mcp", servers)
  }

  fun reviewerFor(baseUrl: String, model: String): String =
    if (baseUrl.contains("opencode.ai/zen/go")) "gpt-5.6-luna" else model
}
