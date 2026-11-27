package space.orkestrate.android

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class LocalMcpServerTest {
  private fun post(url: String, token: String?, body: String): Pair<Int, String> {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      setRequestProperty("Content-Type", "application/json")
      if (token != null) setRequestProperty("Authorization", "Bearer $token")
      outputStream.use { it.write(body.toByteArray()) }
    }
    val code = conn.responseCode
    val stream = if (code >= 400) conn.errorStream else conn.inputStream
    val text = stream?.bufferedReader()?.readText() ?: ""
    return code to text
  }

  @Test
  fun rejectsMissingOrBadBearerToken() {
    val srv = LocalMcpServer(null, null)
    srv.start(0)
    try {
      val (c1, _) = post(srv.phoneMcpUrl, null, """{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")
      val (c2, _) = post(srv.phoneMcpUrl, "wrong", """{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")
      assertEquals(401, c1)
      assertEquals(401, c2)
    } finally {
      srv.stop()
    }
  }

  @Test
  fun phoneMcpExposesOnlySafeMobileTools() {
    val srv = LocalMcpServer(null, null)
    srv.start(0)
    try {
      val (code, text) = post(srv.phoneMcpUrl, srv.localToken, """{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")
      assertEquals(200, code)
      val tools = JSONObject(text).getJSONObject("result").getJSONArray("tools")
      val names = (0 until tools.length()).map { tools.getJSONObject(it).getString("name") }
      assertEquals(listOf("observe", "act", "apps", "notifications"), names)
      assertFalse(names.contains("shell"))
      assertFalse(names.contains("exec"))
      assertFalse(names.contains("files"))
      assertFalse(names.contains("delete"))
    } finally {
      srv.stop()
    }
  }

  @Test
  fun agentsMcpExposesFourTools() {
    val srv = LocalMcpServer(null, null)
    srv.start(0)
    try {
      val (code, text) = post(srv.agentsMcpUrl, srv.localToken, """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""")
      assertEquals(200, code)
      val tools = JSONObject(text).getJSONObject("result").getJSONArray("tools")
      val names = (0 until tools.length()).map { tools.getJSONObject(it).getString("name") }
      assertEquals(listOf("agents_list", "agents_session", "agents_send", "agents_task"), names)
      assertTrue(tools.getJSONObject(0).getJSONObject("annotations").getBoolean("readOnlyHint"))
    } finally {
      srv.stop()
    }
  }

  @Test
  fun initializeEchoesProtocolVersionAndReturnsSessionHeader() {
    val srv = LocalMcpServer(null, null)
    srv.start(0)
    try {
      val conn = (URL(srv.phoneMcpUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Authorization", "Bearer ${srv.localToken}")
        outputStream.use {
          it.write("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25"}}""".toByteArray())
        }
      }
      assertEquals(200, conn.responseCode)
      val sid = conn.getHeaderField("Mcp-Session-Id")
      assertTrue(!sid.isNullOrBlank())
      val body = conn.inputStream.bufferedReader().readText()
      assertEquals("2025-11-25", JSONObject(body).getJSONObject("result").getString("protocolVersion"))

      val (notifCode, _) = post(srv.phoneMcpUrl, srv.localToken, """{"jsonrpc":"2.0","method":"notifications/initialized"}""")
      assertEquals(202, notifCode)
    } finally {
      srv.stop()
    }
  }
}
