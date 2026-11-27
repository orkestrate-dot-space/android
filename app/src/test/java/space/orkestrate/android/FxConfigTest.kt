package space.orkestrate.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FxConfigTest {
  @Test
  fun buildSettingsDeniesCodingAndShellTools() {
    val s = FxConfig.buildSettings("google/gemini-2.5-flash", "http://127.0.0.1:19879/llm")
    assertEquals("auto", s.getString("permission_mode"))
    val perm = s.getJSONObject("permission")
    for (tool in listOf("bash", "write", "edit", "glob", "grep")) {
      assertEquals("deny", perm.getJSONObject(tool).getString("*"))
    }
  }

  @Test
  fun buildSettingsNeverEmbedsRealApiKey() {
    val s = FxConfig.buildSettings("m", "http://127.0.0.1:1234/llm")
    val raw = s.toString()
    assertFalse(raw.contains("sk-"))
    assertEquals("PHONE_AGENT_API_KEY", s.getJSONObject("providers").getJSONObject("custom").getJSONObject("auth").getString("env"))
  }

  @Test
  fun buildMcpJsonUsesMcpRootKeyAndBearerEnv() {
    val m = FxConfig.buildMcpJson("http://127.0.0.1:5000/mcp/phone", "http://127.0.0.1:5000/mcp/agents")
    assertTrue(m.has("mcp"))
    assertFalse(m.has("mcpServers"))
    val mcp = m.getJSONObject("mcp")
    assertEquals("PHONE_AGENT_API_KEY", mcp.getJSONObject("phone").getString("bearer_token_env"))
    assertEquals("PHONE_AGENT_API_KEY", mcp.getJSONObject("agents").getString("bearer_token_env"))
  }
}
