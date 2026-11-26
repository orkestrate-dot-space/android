package space.orkestrate.android

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Opt-in notification listener backing the `notifications` tool.
 * Returns `"permission not enabled"` when not bound by the system.
 */
class OrkestrateNotificationListener : NotificationListenerService() {

  override fun onListenerConnected() {
    connected = true
  }

  override fun onListenerDisconnected() {
    connected = false
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    if (sbn == null) return
    val extras = sbn.notification.extras
    cache.add(
      CachedNotif(
        pkg = sbn.packageName,
        title = extras.getCharSequence("android.title")?.toString() ?: "",
        text = extras.getCharSequence("android.text")?.toString() ?: "",
        whenPosted = sbn.postTime,
      ),
    )
    while (cache.size > 50) cache.removeAt(0)
    MeshService.onNotificationPosted(sbn.packageName)
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {}

  data class CachedNotif(val pkg: String, val title: String, val text: String, val whenPosted: Long) {
    fun toJson() = JSONObject()
      .put("package", pkg)
      .put("title", title)
      .put("text", text)
      .put("when", whenPosted)
  }

  companion object {
    @Volatile var connected: Boolean = false
    private val cache = CopyOnWriteArrayList<CachedNotif>()

    fun list(): JSONObject {
      if (!connected) throw ToolException("permission not enabled")
      return JSONObject().put("notifications", JSONArray().apply {
        cache.forEach { put(it.toJson()) }
      })
    }
  }
}
