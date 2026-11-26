package space.orkestrate.android

import android.content.Context
import android.content.Intent
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import org.json.JSONObject

/**
 * Publishes one long-lived sharing shortcut per mesh peer so every peer
 * appears as a 1-tap contact in the Android Share Sheet (Direct Share).
 * Gated by [Store.directShare]. Shortcuts deep-link into [QuickSendActivity]
 * with the peer preselected.
 */
object DirectSharePublisher {
  const val CATEGORY = "space.orkestrate.android.category.PEER"
  const val EXTRA_PEER_ID = "peerId"
  const val EXTRA_PEER_NAME = "peerName"
  const val MAX_SHORTCUTS = 8

  fun publish(ctx: Context, store: Store, agents: JSONObject?) {
    if (!store.directShare) {
      try { ShortcutManagerCompat.removeAllDynamicShortcuts(ctx) } catch (_: Exception) {}
      return
    }
    val arr = agents?.optJSONArray("agents") ?: return
    val shortcuts = ArrayList<ShortcutInfoCompat>()
    for (i in 0 until minOf(arr.length(), MAX_SHORTCUTS)) {
      val peer = arr.optJSONObject(i) ?: continue
      val rawId = peer.optString("id")
      if (rawId.isBlank()) continue
      val id = rawId
      val name = peer.optString("name", id)
      val intent = Intent(ctx, QuickSendActivity::class.java)
        .setAction(Intent.ACTION_SEND)
        .putExtra(EXTRA_PEER_ID, id)
        .putExtra(EXTRA_PEER_NAME, name)
      val shortcut = ShortcutInfoCompat.Builder(ctx, "peer-$id")
        .setShortLabel(name.take(20))
        .setLongLabel(name)
        .setIntent(intent)
        .setLongLived(true)
        .setCategories(setOf(CATEGORY))
        .setPerson(Person.Builder().setName(name).setKey(id).build())
        .build()
      shortcuts.add(shortcut)
    }
    try {
      ShortcutManagerCompat.setDynamicShortcuts(ctx, shortcuts)
    } catch (_: Exception) {}
  }
}
