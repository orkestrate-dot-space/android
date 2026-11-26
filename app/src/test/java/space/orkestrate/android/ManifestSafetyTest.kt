package space.orkestrate.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ManifestSafetyTest {

  private fun manifestText(): String {
    val candidates = listOf(
      File("src/main/AndroidManifest.xml"),
      File("app/src/main/AndroidManifest.xml"),
      File("app/app/src/main/AndroidManifest.xml"),
    )
    val found = candidates.firstOrNull { it.exists() }
      ?: findUp(File(System.getProperty("user.dir")))
      ?: throw AssertionError("AndroidManifest.xml not found from ${System.getProperty("user.dir")}")
    return found.readText()
  }

  private fun findUp(dir: File): File? {
    var cur: File? = dir
    repeat(6) {
      val f = File(cur, "app/src/main/AndroidManifest.xml")
      if (f.exists()) return f
      val g = File(cur, "src/main/AndroidManifest.xml")
      if (g.exists()) return g
      cur = cur?.parentFile
    }
    return null
  }

  @Test
  fun `no storage permissions`() {
    val xml = manifestText()
    assertFalse(xml.contains("WRITE_EXTERNAL_STORAGE"))
    assertFalse(xml.contains("READ_EXTERNAL_STORAGE"))
    assertFalse(xml.contains("MANAGE_EXTERNAL_STORAGE"))
  }

  @Test
  fun `no shizuku`() {
    val xml = manifestText().lowercase()
    assertFalse(xml.contains("shizuku"))
  }

  @Test
  fun `required intents and tile are declared`() {
    val xml = manifestText()
    assertTrue(xml.contains("android.intent.action.SEND"))
    assertTrue(xml.contains("android.intent.action.PROCESS_TEXT"))
    assertTrue(xml.contains("TileService"))
    assertTrue(xml.contains("android.service.quicksettings.action.QS_TILE"))
  }

  @Test
  fun `no dangerous permissions or providers`() {
    val xml = manifestText()
    assertFalse(xml.contains("INTERACT_ACROSS_USERS_FULL"))
    assertFalse(xml.contains("ShizukuProvider"))
    assertFalse(xml.contains("WRITE_MEDIA_IMAGES"))
    assertFalse(xml.contains("MANAGE_MEDIA"))
  }
}
