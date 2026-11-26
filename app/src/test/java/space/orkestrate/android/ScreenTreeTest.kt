package space.orkestrate.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTreeTest {

  private fun node(
    role: String = "Button",
    text: String = "",
    desc: String = "",
    id: String = "",
    bounds: IntArray = intArrayOf(0, 0, 100, 50),
    clickable: Boolean = true,
  ) = RawUiNode(role, text, desc, id, bounds, visible = true, clickable = clickable, editable = false, scrollable = false, checked = false, focused = false)

  @Test
  fun `refs are compact and sequential`() {
    val nodes = ScreenTree.pruneAndIndex(listOf(node(text = "Send"), node(text = "Cancel")))
    assertEquals(listOf("@e1", "@e2"), nodes.map { it.ref })
  }

  @Test
  fun `invisible and empty nodes are dropped`() {
    val invisible = node(text = "x").copy(visible = false)
    val zeroArea = node(text = "x", bounds = intArrayOf(10, 10, 10, 10))
    val empty = node(role = "", bounds = intArrayOf(0, 0, 100, 50), clickable = false)
    val nodes = ScreenTree.pruneAndIndex(listOf(invisible, zeroArea, empty, node(text = "Keep")))
    assertEquals(1, nodes.size)
    assertEquals("@e1", nodes[0].ref)
  }

  @Test
  fun `compact format puts ref role label bounds and flags on one line`() {
    val nodes = ScreenTree.pruneAndIndex(listOf(node(role = "Button", text = "Send", bounds = intArrayOf(0, 100, 360, 180))))
    val text = ScreenTree.formatCompact(nodes)
    assertTrue(text.contains("@e1"))
    assertTrue(text.contains("Button"))
    assertTrue(text.contains("\"Send\""))
    assertTrue(text.contains("(0,100-360,180)"))
    assertTrue(text.contains("clickable"))
    assertEquals(1, text.trim().lines().size)
  }

  @Test
  fun `ref resolution finds the node`() {
    val nodes = ScreenTree.pruneAndIndex(listOf(node(text = "A"), node(text = "B")))
    assertEquals("B", ScreenTree.resolveRef(nodes, "@e2")?.node?.text)
    assertNull(ScreenTree.resolveRef(nodes, "@e9"))
  }

  @Test
  fun `point resolution picks the deepest container`() {
    val nodes = ScreenTree.pruneAndIndex(
      listOf(
        node(role = "Frame", text = "outer", bounds = intArrayOf(0, 0, 400, 400)),
        node(role = "Button", text = "inner", bounds = intArrayOf(100, 100, 200, 200)),
      ),
    )
    assertEquals("inner", ScreenTree.resolvePoint(nodes, 150, 150)?.node?.text)
    assertEquals("outer", ScreenTree.resolvePoint(nodes, 10, 10)?.node?.text)
    assertNull(ScreenTree.resolvePoint(nodes, 900, 900))
  }
}
