package space.orkestrate.android

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

data class AgentEntry(
  val id: String,
  val name: String,
  val description: String = "",
)

/**
 * Private SharedPreferences store for Orkestrate.
 * Never logs or exposes tokens.
 */
class Store {
  private val prefs: SharedPreferences

  constructor(ctx: Context) {
    prefs = ctx.getSharedPreferences("orkestrate", Context.MODE_PRIVATE)
  }

  // Test-only constructor (JVM unit tests have no Context).
  constructor(prefs: SharedPreferences) {
    this.prefs = prefs
  }

  var deviceName: String
    get() = prefs.getString("device_name", null)?.takeIf { it.isNotBlank() } ?: (Build.MODEL ?: "Android")
    set(v) = prefs.edit().putString("device_name", v.trim()).apply()

  var computerUrl: String?
    get() = prefs.getString("computer_url", null)?.takeIf { it.isNotBlank() }
    set(v) = prefs.edit().putString("computer_url", v?.trim()?.trimEnd('/')).apply()

  var peerId: String?
    get() = prefs.getString("peer_id", null)?.takeIf { it.isNotBlank() }
    set(v) = prefs.edit().putString("peer_id", v?.trim()).apply()

  var token: String?
    get() = prefs.getString("token", null)?.takeIf { it.isNotBlank() }
    set(v) = prefs.edit().putString("token", v?.trim()).apply()

  val connected: Boolean
    get() = !computerUrl.isNullOrBlank() && !token.isNullOrBlank()

  var apiKey: String?
    get() = prefs.getString("api_key", null)?.takeIf { it.isNotBlank() }
    set(v) = prefs.edit().putString("api_key", v?.trim()).apply()

  var apiBaseUrl: String
    get() = prefs.getString("api_base_url", null)?.takeIf { it.isNotBlank() } ?: "https://openrouter.ai/api/v1"
    set(v) = prefs.edit().putString("api_base_url", v.trim().trimEnd('/')).apply()

  var model: String
    get() = prefs.getString("model", null)?.takeIf { it.isNotBlank() } ?: "google/gemini-2.5-flash"
    set(v) = prefs.edit().putString("model", v.trim()).apply()

  var onDeviceFx: Boolean
    get() = prefs.getBoolean("on_device_fx", true)
    set(v) = prefs.edit().putBoolean("on_device_fx", v).apply()

  var directShare: Boolean
    get() = prefs.getBoolean("direct_share", true)
    set(v) = prefs.edit().putBoolean("direct_share", v).apply()

  var textActions: Boolean
    get() = prefs.getBoolean("text_actions", true)
    set(v) = prefs.edit().putBoolean("text_actions", v).apply()

  var cachedAgents: List<AgentEntry>
    get() {
      val raw = prefs.getString("cached_agents", null) ?: return emptyList()
      return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
          val o = arr.optJSONObject(i) ?: return@mapNotNull null
          val id = o.optString("id", "").trim()
          if (id.isEmpty()) null else AgentEntry(
            id = id,
            name = o.optString("name", id).ifBlank { id },
            description = o.optString("description", ""),
          )
        }
      } catch (_: Exception) {
        emptyList()
      }
    }
    set(list) {
      val arr = JSONArray()
      for (a in list) {
        arr.put(
          JSONObject()
            .put("id", a.id)
            .put("name", a.name)
            .put("description", a.description)
        )
      }
      prefs.edit().putString("cached_agents", arr.toString()).apply()
    }

  fun clearConnection() {
    prefs.edit()
      .remove("computer_url")
      .remove("peer_id")
      .remove("token")
      .remove("cached_agents")
      .apply()
  }
}
