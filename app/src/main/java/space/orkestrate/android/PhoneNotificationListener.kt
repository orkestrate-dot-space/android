package space.orkestrate.android

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

/**
 * Opt-in NotificationListenerService so on-device `fx` can inspect notifications safely.
 */
class PhoneNotificationListener : NotificationListenerService() {
  override fun onListenerConnected() {
    instance = this
  }

  override fun onListenerDisconnected() {
    if (instance === this) instance = null
  }

  fun listCompact(limit: Int = 20): JSONArray {
    val arr = JSONArray()
    val items: Array<StatusBarNotification> = try { activeNotifications ?: emptyArray() } catch (_: Exception) { emptyArray() }
    for (sbn in items.take(limit)) {
      val extras = sbn.notification?.extras
      arr.put(
        JSONObject()
          .put("package", sbn.packageName ?: "")
          .put("title", extras?.getCharSequence("android.title")?.toString() ?: "")
          .put("text", extras?.getCharSequence("android.text")?.toString() ?: "")
      )
    }
    return arr
  }

  companion object {
    @Volatile var instance: PhoneNotificationListener? = null
    fun enabled(): Boolean = instance != null
  }
}
