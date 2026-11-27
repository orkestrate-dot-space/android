package space.orkestrate.android

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakePrefs(initial: Map<String, Any?> = emptyMap()) : SharedPreferences {
  private val map = initial.toMutableMap()

  override fun getAll(): Map<String, *> = map.toMap()
  @Suppress("UNCHECKED_CAST")
  override fun getString(key: String, defValue: String?): String? = (map[key] as? String) ?: defValue
  @Suppress("UNCHECKED_CAST")
  override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
    (map[key] as? Set<String>) ?: defValues
  override fun getInt(key: String, defValue: Int): Int = (map[key] as? Int) ?: defValue
  override fun getLong(key: String, defValue: Long): Long = (map[key] as? Long) ?: defValue
  override fun getFloat(key: String, defValue: Float): Float = (map[key] as? Float) ?: defValue
  override fun getBoolean(key: String, defValue: Boolean): Boolean = (map[key] as? Boolean) ?: defValue
  override fun contains(key: String): Boolean = map.containsKey(key)
  override fun edit(): SharedPreferences.Editor = FakeEditor(map)
  override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
  override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
}

private class FakeEditor(private val map: MutableMap<String, Any?>) : SharedPreferences.Editor {
  override fun putString(key: String, value: String?): SharedPreferences.Editor { map[key] = value; return this }
  override fun putStringSet(key: String, values: Set<String>?): SharedPreferences.Editor { map[key] = values; return this }
  override fun putInt(key: String, value: Int): SharedPreferences.Editor { map[key] = value; return this }
  override fun putLong(key: String, value: Long): SharedPreferences.Editor { map[key] = value; return this }
  override fun putFloat(key: String, value: Float): SharedPreferences.Editor { map[key] = value; return this }
  override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor { map[key] = value; return this }
  override fun remove(key: String): SharedPreferences.Editor { map.remove(key); return this }
  override fun clear(): SharedPreferences.Editor { map.clear(); return this }
  override fun commit(): Boolean = true
  override fun apply() {}
}

class RuntimeStateTest {
  private fun store(onDeviceFx: Boolean, apiKey: String?): Store {
    val initial = mutableMapOf<String, Any?>("on_device_fx" to onDeviceFx)
    if (apiKey != null) initial["api_key"] = apiKey
    return Store(FakePrefs(initial))
  }

  @Test
  fun ringBufferCapsAt50NewestFirst() {
    RuntimeState.clearLogs()
    for (i in 1..60) {
      RuntimeState.log("t", "m$i")
    }
    val logs = RuntimeState.logs.value
    assertEquals(50, logs.size)
    assertEquals("m60", logs.first().message)
    assertEquals("m11", logs.last().message)
    RuntimeState.clearLogs()
    assertTrue(RuntimeState.logs.value.isEmpty())
  }

  @Test
  fun clearEmptiesLogs() {
    RuntimeState.log("t", "hello")
    RuntimeState.clearLogs()
    assertTrue(RuntimeState.logs.value.isEmpty())
  }

  @Test
  fun runningSticksWithoutClearRunning() {
    val s = store(onDeviceFx = true, apiKey = "sk-test")
    RuntimeState.setFxState("running", "doing work")
    RuntimeState.syncFromStore(s)
    assertEquals("running", RuntimeState.fxState.value)
    // cleanup
    RuntimeState.syncFromStore(s, clearRunning = true)
  }

  @Test
  fun clearRunningTransitionsToIdle() {
    val s = store(onDeviceFx = true, apiKey = "sk-test")
    RuntimeState.setFxState("running", "doing work")
    RuntimeState.syncFromStore(s, clearRunning = true)
    assertEquals("idle", RuntimeState.fxState.value)
    assertNull(RuntimeState.activeTurnSummary.value)
  }

  @Test
  fun clearRunningTransitionsToNeedsKey() {
    val s = store(onDeviceFx = true, apiKey = null)
    RuntimeState.setFxState("running", "doing work")
    RuntimeState.syncFromStore(s, clearRunning = true)
    assertEquals("needs_key", RuntimeState.fxState.value)
    assertNull(RuntimeState.activeTurnSummary.value)
  }

  @Test
  fun clearRunningTransitionsToOff() {
    val s = store(onDeviceFx = false, apiKey = "sk-test")
    RuntimeState.setFxState("running", "doing work")
    RuntimeState.syncFromStore(s, clearRunning = true)
    assertEquals("off", RuntimeState.fxState.value)
    assertNull(RuntimeState.activeTurnSummary.value)
  }
}
