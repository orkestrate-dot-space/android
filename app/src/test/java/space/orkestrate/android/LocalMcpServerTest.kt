package space.orkestrate.android

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

class LocalMcpServerTest {

  private val servers = ArrayList<LocalMcpServer>()

  @After
  fun tearDown() {
    servers.forEach { try { it.stop() } catch (_: Exception) {} }
    servers.clear()
  }

  private fun start(
    androidTools: AndroidTools = DisabledAndroidTools(),
    agentsProxy: AgentsProxy? = null,
  ): LocalMcpServer {
    val s = LocalMcpServer(port = 0, androidTools = androidTools, agentsProxy = agentsProxy)
    s.start()
    servers.add(s)
    return s
  }

  private fun post(port: Int, path: String, body: String, token: String?): Pair<Int, String> {
    val conn = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
    conn.requestMethod = "POST"
    conn.doOutput = true
    conn.setRequestProperty("Content-Type", "application/json")
    if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
    OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { it.write(body) }
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val text = if (stream != null) {
      BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
    } else {
      ""
    }
    conn.disconnect()
    return code to text
  }

  private fun rpcList(port: Int, path: String, token: String?): JSONObject {
    val (code, text) = post(
      port, path,
      JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", "tools/list")
        .put("params", JSONObject()).toString(),
      token,
    )
    assertEquals(200, code)
    return JSONObject(text).getJSONObject("result")
  }

  @Test
  fun `unauthorized requests get 401`() {
    val s = start()
    val (code, _) = post(s.actualPort, "/mcp/android", "{}", null)
    assertEquals(401, code)
    val (code2, _) = post(s.actualPort, "/mcp/android", "{}", "wrong-token")
    assertEquals(401, code2)
    val (code3, _) = post(s.actualPort, "/mcp/agents", "{}", null)
    assertEquals(401, code3)
  }

  @Test
  fun `android tools list exposes only safe tools`() {
    val s = start()
    val result = rpcList(s.actualPort, "/mcp/android", s.localToken)
    val names = HashSet<String>()
    val tools: JSONArray = result.getJSONArray("tools")
    for (i in 0 until tools.length()) names.add(tools.getJSONObject(i).getString("name"))

    assertEquals(setOf("observe", "act", "apps", "notifications"), names)

    // Explicitly assert the absence of every dangerous tool.
    for (danger in listOf("shell", "exec", "files", "delete", "files.delete", "write", "edit", "bash", "run", "terminal")) {
      assertTrue("must not expose $danger", !names.contains(danger))
    }
  }

  @Test
  fun `agents tools list exposes the four agents tools`() {
    val s = start(agentsProxy = object : AgentsProxy {
      override fun list(): JSONObject = JSONObject().put("agents", JSONArray())
      override fun session(args: JSONObject): JSONObject = JSONObject()
      override fun send(args: JSONObject): JSONObject = JSONObject()
      override fun task(args: JSONObject): JSONObject = JSONObject()
    })
    val result = rpcList(s.actualPort, "/mcp/agents", s.localToken)
    val names = HashSet<String>()
    val tools: JSONArray = result.getJSONArray("tools")
    for (i in 0 until tools.length()) names.add(tools.getJSONObject(i).getString("name"))

    assertEquals(setOf("agents_list", "agents_session", "agents_send", "agents_task"), names)
  }

  @Test
  fun `gated tools report permission not enabled`() {
    val s = start()
    val (code, text) = post(
      s.actualPort, "/mcp/android",
      JSONObject().put("jsonrpc", "2.0").put("id", 2).put("method", "tools/call")
        .put("params", JSONObject().put("name", "observe").put("arguments", JSONObject())).toString(),
      s.localToken,
    )
    assertEquals(200, code)
    val content = JSONObject(text).getJSONObject("result").getJSONArray("content")
    assertTrue(content.getJSONObject(0).getString("text").contains("permission not enabled"))
  }

  @Test
  fun `unknown tool is a tool error not a shell`() {
    val s = start()
    val (code, text) = post(
      s.actualPort, "/mcp/android",
      JSONObject().put("jsonrpc", "2.0").put("id", 3).put("method", "tools/call")
        .put("params", JSONObject().put("name", "shell").put("arguments", JSONObject())).toString(),
      s.localToken,
    )
    assertEquals(200, code)
    val result = JSONObject(text).getJSONObject("result")
    assertEquals(true, result.optBoolean("isError"))
  }
}
