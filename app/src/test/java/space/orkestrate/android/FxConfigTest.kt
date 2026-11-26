package space.orkestrate.android

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FxConfigTest {

  @Test
  fun `dangerous builtins are denied`() {
    val settings = FxConfig.buildSettings("google/gemini-2.5-flash", "http://127.0.0.1:19877/llm")
    val denied = FxConfig.deniedTools(settings)
    for (tool in listOf("bash", "write", "edit", "glob", "grep")) {
      assertTrue("$tool must be denied", denied.contains(tool))
    }
    val permission = settings.getJSONObject("permission")
    for (tool in listOf("bash", "write", "edit", "glob", "grep")) {
      assertEquals("deny", permission.getJSONObject(tool).getString("*"))
    }
  }

  @Test
  fun `real api key is never written into settings`() {
    val settings = FxConfig.buildSettings("google/gemini-2.5-flash", "http://127.0.0.1:19877/llm")
    val text = settings.toString()
    assertFalse(text.contains("sk-or-"))
    assertFalse(text.contains("sk-ant-"))
    assertFalse(text.contains("AIza"))
    // The auth reference must be an env var pointer, not a secret.
    val auth = settings.getJSONObject("providers").getJSONObject("custom").getJSONObject("auth")
    assertEquals("bearer", auth.getString("type"))
    assertTrue(auth.getString("env").isNotBlank())
  }

  @Test
  fun `both mcp servers are configured with bearer token env`() {
    val settings = FxConfig.buildSettings("google/gemini-2.5-flash", "http://127.0.0.1:19877/llm")
    val ids = FxConfig.mcpServerIds(settings)
    assertTrue(ids.contains("android"))
    assertTrue(ids.contains("agents"))
    val servers = settings.getJSONObject("mcp_servers")
    assertTrue(servers.getJSONObject("android").getString("url").contains("/mcp/android"))
    assertTrue(servers.getJSONObject("agents").getString("url").contains("/mcp/agents"))
    assertTrue(servers.getJSONObject("android").has("bearer_token_env"))
    assertTrue(servers.getJSONObject("agents").has("bearer_token_env"))

    val mcp = FxConfig.buildMcpJson(19877)
    val mcpServers = mcp.getJSONObject("mcpServers")
    assertTrue(mcpServers.getJSONObject("android").getString("url").contains("/mcp/android"))
    assertTrue(mcpServers.getJSONObject("agents").getString("url").contains("/mcp/agents"))
    assertTrue(mcpServers.getJSONObject("android").has("bearer_token_env"))
    assertTrue(mcpServers.getJSONObject("agents").has("bearer_token_env"))
  }

  @Test
  fun `acp argv is libfx acp auto`() {
    assertEquals(listOf("/files/bin/fx", "acp", "--auto"), FxConfig.acpArgv("/files/bin/fx"))
  }

  @Test
  fun `agents md has no secrets`() {
    val md = FxConfig.buildAgentsMd("pixel")
    assertFalse(md.contains("sk-or-"))
    assertTrue(md.isNotBlank())
  }
}
