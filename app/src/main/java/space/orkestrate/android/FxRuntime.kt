package space.orkestrate.android

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class FxReply(
  val ok: Boolean,
  val text: String,
  val sessionId: String? = null,
)

/**
 * Manages the bundled `libfx.so` binary (`fx ask` for local queries and lazy
 * `fx acp --auto` with a 5-minute idle reaper for inbound ACP turns).
 */
class FxRuntime(
  private val ctx: Context,
  private val store: Store,
  private val mcp: LocalMcpServer,
) {
  val homeDir = File(ctx.filesDir, "fxhome")
  private val fxDir = File(homeDir, ".fx")
  private val caBundle = File(ctx.cacheDir, "cacerts.pem")

  @Volatile private var acpProc: Process? = null
  @Volatile private var activeLocalProc: Process? = null
  @Volatile private var lastAcpUseMs: Long = 0L

  private fun fxBinary(): File = File(ctx.applicationInfo.nativeLibraryDir, "libfx.so")

  fun prepareHome(): File {
    mcp.start()
    val baseUrl = store.apiBaseUrl.trimEnd('/')
    val model = store.model
    mcp.llmUpstreamBaseUrl = baseUrl

    for (d in listOf(".fx/skills", ".agents/skills", ".claude/skills", ".codex/skills", ".config/opencode/skills")) {
      try {
        File(homeDir, d).mkdirs()
      } catch (_: Exception) {}
    }
    fxDir.mkdirs()

    val agentsUrl = if (store.connected) mcp.agentsMcpUrl else null
    File(fxDir, "mcp.json").writeText(FxConfig.buildMcpJson(mcp.phoneMcpUrl, agentsUrl).toString(2))
    File(fxDir, "settings.json").writeText(
      FxConfig.buildSettings(model, mcp.llmUrl, FxConfig.reviewerFor(baseUrl, model)).toString(2)
    )
    File(fxDir, "AGENTS.md").writeText(
      """
      You are the on-device Android agent running inside Orkestrate.
      Use `phone` MCP (`observe`, `act`, `apps`, `notifications`) to inspect and operate this phone.
      Use `agents` MCP (`agents_list`, `agents_session`, `agents_send`, `agents_task`) when a task belongs on the user's computer.
      Rules:
      - Always call `observe` before tapping; never guess coordinates.
      - Never ask for or expect shell/file-delete tools; they do not exist on this phone.
      - Return a concise, factual answer.
      """.trimIndent()
    )
    ensureCaBundle()
    return homeDir
  }

  private fun configureEnv(pb: ProcessBuilder) {
    pb.directory(homeDir.apply { mkdirs() })
    val env = pb.environment()
    env["HOME"] = homeDir.absolutePath
    env["TMPDIR"] = ctx.cacheDir.absolutePath
    env["SSL_CERT_FILE"] = caBundle.absolutePath
    env["SHELL"] = "/system/bin/sh"
    env["PATH"] = "/system/bin:/system/xbin"
    // Loopback token only; the real API key never enters fx's environment.
    env["PHONE_AGENT_API_KEY"] = mcp.localToken
  }

  fun askLocal(prompt: String, sessionId: String? = null, timeoutSec: Long = 120L): FxReply {
    val bin = fxBinary()
    if (!bin.exists()) return FxReply(false, "fx binary not found in nativeLibraryDir")
    if (store.apiKey.isNullOrBlank()) return FxReply(false, "Add an API key in Settings to run fx on this phone.")

    prepareHome()
    RuntimeState.setFxState("running", prompt.take(80))
    val cmd = FxConfig.askArgv(bin.absolutePath, sessionId, prompt)
    val pb = ProcessBuilder(cmd)
    configureEnv(pb)

    val proc = try {
      pb.start()
    } catch (e: Exception) {
      RuntimeState.syncFromStore(store, clearRunning = true)
      return FxReply(false, "Failed to start fx: ${e.message}")
    }
    activeLocalProc = proc
    var outText = ""
    try {
      try { proc.outputStream.close() } catch (_: Exception) {}

      val stdoutBuf = StringBuilder()
      val stderrBuf = StringBuilder()
      val tOut = Thread {
        try { proc.inputStream.bufferedReader().forEachLine { stdoutBuf.append(it).append('\n') } } catch (_: Exception) {}
      }.apply { isDaemon = true; start() }
      val tErr = Thread {
        try {
          proc.errorStream.bufferedReader().forEachLine { line ->
            if (line.isNotBlank()) {
              stderrBuf.append(line).append('\n')
              RuntimeState.log("fx", line, isError = true)
            }
          }
        } catch (_: Exception) {}
      }.apply { isDaemon = true; start() }

      val finished = try { proc.waitFor(timeoutSec, TimeUnit.SECONDS) } catch (_: Exception) { false }
      if (!finished) {
        try { proc.destroyForcibly() } catch (_: Exception) {}
        return FxReply(false, "fx timed out after ${timeoutSec}s")
      }
      try { tOut.join(1000) } catch (_: Exception) {}
      try { tErr.join(1000) } catch (_: Exception) {}

      val stdout = stdoutBuf.toString().trim()
      val stderr = stderrBuf.toString().trim()
      if (proc.exitValue() != 0) {
        return FxReply(false, stderr.ifBlank { stdout }.ifBlank { "fx exited ${proc.exitValue()}" })
      }
      outText = stdout
    } finally {
      activeLocalProc = null
      RuntimeState.syncFromStore(store, clearRunning = true)
    }
    val parsed = try { JSONObject(outText) } catch (_: Exception) { null }
    val text = parsed?.optString("final_output", "")?.takeIf { it.isNotBlank() } ?: outText
    val sid = parsed?.optString("session_id", "")?.takeIf { it.isNotBlank() }
      ?: parsed?.optJSONObject("session")?.optString("id", "")?.takeIf { it.isNotBlank() }
    return FxReply(true, text, sid)
  }

  @Synchronized
  fun ensureAcpProcess(onLine: (String) -> Unit): Process? {
    lastAcpUseMs = System.currentTimeMillis()
    val cur = acpProc
    if (cur != null && cur.isAlive) return cur

    val bin = fxBinary()
    if (!bin.exists()) return null
    prepareHome()

    val pb = ProcessBuilder(FxConfig.acpArgv(bin.absolutePath))
    configureEnv(pb)
    val proc = try {
      pb.start()
    } catch (_: Exception) {
      return null
    }
    acpProc = proc
    RuntimeState.log("fx", "fx acp started")
    Thread {
      try {
        proc.inputStream.bufferedReader().forEachLine { line ->
          if (line.isNotBlank()) {
            val trimmed = line.trim()
            if (trimmed.contains("\"result\"") || trimmed.contains("\"error\"")) {
              RuntimeState.syncFromStore(store, clearRunning = true)
            }
            onLine(line)
          }
        }
      } catch (_: Exception) {
      } finally {
        try {
          val code = if (proc.isAlive) null else proc.exitValue()
          if (code != null) RuntimeState.log("fx", "acp exited $code", isError = code != 0)
        } catch (_: Exception) {}
      }
    }.apply { isDaemon = true; start() }
    Thread {
      try {
        proc.errorStream.bufferedReader().forEachLine { line ->
          if (line.isNotBlank()) RuntimeState.log("fx", line, isError = true)
        }
      } catch (_: Exception) {
      } finally {
        try {
          val code = if (proc.isAlive) null else proc.exitValue()
          if (code != null) RuntimeState.log("fx", "acp exited $code", isError = code != 0)
        } catch (_: Exception) {}
      }
    }.apply { isDaemon = true; start() }
    return proc
  }

  @Synchronized
  fun reapIfIdle(idleMs: Long = 5 * 60 * 1000L) {
    val cur = acpProc ?: return
    if (cur.isAlive && System.currentTimeMillis() - lastAcpUseMs > idleMs) {
      killAcp()
    }
  }

  @Synchronized
  fun killAcp() {
    try { acpProc?.destroyForcibly() } catch (_: Exception) {}
    acpProc = null
  }

  @Synchronized
  fun stopAll() {
    try { activeLocalProc?.destroyForcibly() } catch (_: Exception) {}
    activeLocalProc = null
    try { acpProc?.destroyForcibly() } catch (_: Exception) {}
    acpProc = null
    RuntimeState.log("fx", "Stopped fx")
    RuntimeState.syncFromStore(store, clearRunning = true)
  }

  fun testFx(): FxReply {
    val bin = fxBinary()
    if (!bin.exists()) {
      RuntimeState.log("fx", "test failed: binary missing", isError = true)
      return FxReply(false, "fx binary not found in nativeLibraryDir")
    }
    val ver = try {
      val proc = ProcessBuilder(listOf(bin.absolutePath, "--version"))
        .redirectErrorStream(true)
        .start()
      val finished = try { proc.waitFor(10, TimeUnit.SECONDS) } catch (_: Exception) { false }
      if (!finished) {
        try { proc.destroyForcibly() } catch (_: Exception) {}
        "unknown"
      } else {
        try { proc.inputStream.bufferedReader().readText().trim().ifBlank { "unknown" } } catch (_: Exception) { "unknown" }
      }
    } catch (e: Exception) {
      RuntimeState.log("fx", "test failed: ${e.message}", isError = true)
      return FxReply(false, "Failed to start fx: ${e.message}")
    }
    RuntimeState.log("fx", "test: fx $ver")
    if (store.apiKey.isNullOrBlank()) {
      return FxReply(true, "fx $ver ready. Add an API key in Settings to run turns.")
    }
    val t0 = System.currentTimeMillis()
    val reply = askLocal("Reply with only: ok", timeoutSec = 45L)
    val ms = System.currentTimeMillis() - t0
    RuntimeState.log("fx", "Test fx (${ms}ms): ${reply.text.take(80)}", isError = !reply.ok)
    return reply
  }

  private fun ensureCaBundle() {
    try {
      if (caBundle.exists() && caBundle.length() > 1024) return
      val sysCerts = File("/system/etc/security/cacerts")
      if (!sysCerts.isDirectory) return
      caBundle.outputStream().buffered().use { out ->
        sysCerts.listFiles()?.forEach { f ->
          if (f.isFile) {
            try {
              out.write(f.readBytes())
              out.write('\n'.code)
            } catch (_: Exception) {}
          }
        }
      }
    } catch (_: Exception) {}
  }
}
