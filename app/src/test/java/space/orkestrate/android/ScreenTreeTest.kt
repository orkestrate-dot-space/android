package space.orkestrate.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenTreeTest {
  @Test
  fun formatsAndResolvesRefs() {
    val nodes = listOf(
      ScreenTree.Node("@e1", "Button", "Send", "", intArrayOf(100, 200, 300, 280), clickable = true),
      ScreenTree.Node("@e2", "EditText", "", "Message", intArrayOf(50, 100, 500, 180), editable = true, focused = true),
    )
    val tree = ScreenTree.formatCompactTree(nodes)
    assertEquals(
      "@e1 Button \"Send\" [100,200,300,280] click\n@e2 EditText \"Message\" [50,100,500,180] edit,focused",
      tree,
    )
    assertEquals(200 to 240, ScreenTree.resolveRef(nodes, "@e1"))
    assertNull(ScreenTree.resolveRef(nodes, "@e99"))
  }
}
