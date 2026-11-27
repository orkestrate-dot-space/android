package space.orkestrate.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ManifestSafetyTest {
  private fun findRepoRoot(): File {
    var cur: File? = File(System.getProperty("user.dir") ?: ".")
    while (cur != null) {
      if (File(cur, "app/src/main/AndroidManifest.xml").exists()) return cur
      cur = cur.parentFile
    }
    return File(".")
  }

  @Test
  fun manifestHasNoStorageOrShizukuOrConnectedDeviceFgs() {
    val root = findRepoRoot()
    val xml = File(root, "app/src/main/AndroidManifest.xml").readText()
    assertFalse(xml.contains("WRITE_EXTERNAL_STORAGE"))
    assertFalse(xml.contains("READ_EXTERNAL_STORAGE"))
    assertFalse(xml.contains("MANAGE_EXTERNAL_STORAGE"))
    assertFalse(xml.contains("FOREGROUND_SERVICE_CONNECTED_DEVICE"))
    assertFalse(xml.lowercase().contains("shizuku"))
    assertTrue(xml.contains("android.intent.action.SEND"))
    assertTrue(xml.contains("android.intent.action.PROCESS_TEXT"))
    assertTrue(xml.contains("OrkestrateTileService"))
    assertTrue(xml.contains("""android:name=".ApprovalActivity""""))
    assertTrue(xml.contains("""android:exported="false""""))
  }

  @Test
  fun uiContainsZeroBannedJargon() {
    val root = findRepoRoot()
    val uiFiles = listOf(
      "app/src/main/java/space/orkestrate/android/MainActivity.kt",
      "app/src/main/java/space/orkestrate/android/QuickSendActivity.kt",
      "app/src/main/java/space/orkestrate/android/ApprovalActivity.kt",
      "app/src/main/res/values/strings.xml",
      "DESIGN.md",
    )
    for (rel in uiFiles) {
      val text = File(root, rel).readText().lowercase()
      assertFalse("$rel must not contain 'mesh'", text.contains("mesh"))
      assertFalse("$rel must not contain 'hub'", text.contains("hub"))
    }
  }
}
