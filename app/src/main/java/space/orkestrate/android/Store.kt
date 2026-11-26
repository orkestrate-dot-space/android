package space.orkestrate.android

import android.content.Context
import android.content.SharedPreferences

/** Pairing + identity + safety store. Tokens never leave prefs except as Bearer headers. */
class Store(ctx: Context) {
  private val p: SharedPreferences =
    ctx.getSharedPreferences("orkestrate", Context.MODE_PRIVATE)

  var hubUrl: String? get() = p.getString("hubUrl", null); set(v) = put("hubUrl", v)
  var peerId: String? get() = p.getString("peerId", null); set(v) = put("peerId", v)
  var token: String? get() = p.getString("token", null); set(v) = put("token", v)

  var agentApiKey: String?
    get() = p.getString("agentApiKey", null)
    set(v) = put("agentApiKey", v)

  var agentBaseUrl: String
    get() = p.getString("agentBaseUrl", DEFAULT_AGENT_BASE_URL) ?: DEFAULT_AGENT_BASE_URL
    set(v) = put("agentBaseUrl", v)

  var agentModel: String
    get() = p.getString("agentModel", DEFAULT_AGENT_MODEL) ?: DEFAULT_AGENT_MODEL
    set(v) = put("agentModel", v)

  var directShare: Boolean
    get() = p.getBoolean("directShare", true)
    set(v) = p.edit().putBoolean("directShare", v).apply()

  var textActions: Boolean
    get() = p.getBoolean("textActions", true)
    set(v) = p.edit().putBoolean("textActions", v).apply()

  var pocketApprovals: Boolean
    get() = p.getBoolean("pocketApprovals", true)
    set(v) = p.edit().putBoolean("pocketApprovals", v).apply()

  var onDeviceFx: Boolean
    get() = p.getBoolean("onDeviceFx", false)
    set(v) = p.edit().putBoolean("onDeviceFx", v).apply()

  val paired: Boolean get() = !hubUrl.isNullOrBlank() && !peerId.isNullOrBlank() && !token.isNullOrBlank()

  fun clearPairing() = p.edit().remove("hubUrl").remove("peerId").remove("token").apply()

  private fun put(k: String, v: String?) =
    p.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply()

  companion object {
    const val DEFAULT_AGENT_BASE_URL = "https://openrouter.ai/api/v1"
    const val DEFAULT_AGENT_MODEL = "google/gemini-2.5-flash"
  }
}
