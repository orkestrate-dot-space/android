package space.orkestrate.android

import android.content.Context
import android.util.Log
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Lazy-spawned on-device fx (`libfx.so acp --auto`) manager.
 *
 * - The process spawns only when first needed and only if [Store.onDeviceFx]
 *   is enabled. A 5-minute idle reaper kills it when unused.
 * - Writes `filesDir/.fx/settings.json`, `mcp.json`, `AGENTS.md` plus a CA
 *   bundle before spawn. The real API key is NEVER written to disk here:
 *   fx receives only the per-process loopback token via environment.
 * - The ACP bridge talks to [LocalMcpServer] over loopback.
 */
class FxRuntime(
  private val ctx: Context,
  private val store: Store,
  private val portOf: () -> Int,
  private val tokenOf: () -> String,
) {
  private val lock = Any()
  private var proc: Process? = null
  private var reaper: ScheduledFuture<*>? = null
  private val scheduler = Executors.newSingleThreadScheduledExecutor { r ->
    Thread(r, "fx-reaper").apply { isDaemon = true }
  }

  @Volatile var lastUsedAt: Long = 0L
    private set

  val running: Boolean get() = synchronized(lock) { proc?.let { isAlive(it) } == true }

  /** Ensure the bridge is up; spawns it lazily. Returns false when disabled. */
  fun ensureRunning(): Boolean {
    if (!store.onDeviceFx) return false
    synchronized(lock) {
      val p = proc
      if (p != null && isAlive(p)) {
        touchLocked()
        return true
      }
      return try {
        writeFxHome()
        val fxBin = installFxBin()
        val pb = ProcessBuilder(FxConfig.acpArgv(fxBin))
          .redirectErrorStream(true)
          .apply {
            environment()["ORK_LOOPBACK_TOKEN"] = tokenOf()
            environment()["ORK_LOOPBACK_PORT"] = portOf().toString()
          }
        proc = pb.start()
        touchLocked()
        Log.i("ork", "FxRuntime spawned ${proc.hashCode()}")
        true
      } catch (e: Exception) {
        Log.e("ork", "FxRuntime spawn failed: ${e.message}")
        false
      }
    }
  }

  fun markUsed() = synchronized(lock) { touchLocked() }

  fun stop() {
    synchronized(lock) {
      reaper?.cancel(false)
      reaper = null
      try { proc?.destroy() } catch (_: Exception) {}
      proc = null
    }
  }

  private fun touchLocked() {
    lastUsedAt = System.currentTimeMillis()
    reaper?.cancel(false)
    // 5-minute idle reaper.
    reaper = scheduler.schedule({
      synchronized(lock) {
        if (System.currentTimeMillis() - lastUsedAt >= IDLE_MS) {
          try { proc?.destroy() } catch (_: Exception) {}
          proc = null
        }
      }
    }, IDLE_MS, TimeUnit.MILLISECONDS)
  }

  private fun isAlive(p: Process): Boolean = try {
    p.exitValue()
    false
  } catch (_: IllegalThreadStateException) {
    true
  }

  /** Copies libfx.so out of the APK into a private executable file. */
  private fun installFxBin(): String {
    val out = File(ctx.filesDir, "bin/fx")
    if (!out.exists()) {
      out.parentFile?.mkdirs()
      val lib = File(ctx.applicationInfo.nativeLibraryDir, "libfx.so")
      lib.copyTo(out, overwrite = true)
      out.setExecutable(true, true)
    }
    return out.absolutePath
  }

  /** Writes `.fx/settings.json`, `mcp.json`, `AGENTS.md` and the CA bundle. */
  private fun writeFxHome() {
    val port = portOf()
    val dir = File(ctx.filesDir, ".fx")
    dir.mkdirs()
    val model = store.agentModel.ifBlank { Store.DEFAULT_AGENT_MODEL }
    val llmUrl = "http://127.0.0.1:$port/llm"
    File(dir, "settings.json").writeText(
      FxConfig.withPort(FxConfig.buildSettings(model, "http://127.0.0.1:PORT/llm"), port).toString(2),
    )
    File(dir, "mcp.json").writeText(FxConfig.buildMcpJson(port).toString(2))
    File(dir, "AGENTS.md").writeText(FxConfig.buildAgentsMd(store.peerId ?: "android"))
    // CA bundle placeholder: system trust is used on-device; the file keeps
    // fx's TLS stack pointed at a known-good path when present.
    val ca = File(dir, "ca-bundle.crt")
    if (!ca.exists()) ca.writeText("")
    // llmUrl is referenced by settings.json; keep the local for clarity.
    Log.i("ork", "FxRuntime wrote .fx home for model=$model llm=$llmUrl")
  }

  companion object {
    const val IDLE_MS = 5 * 60 * 1000L
  }
}
