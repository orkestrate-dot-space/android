package space.orkestrate.android

import org.json.JSONArray
import org.json.JSONObject

data class RawUiNode(
  val role: String,
  val text: String,
  val desc: String,
  val id: String,
  val bounds: IntArray,
  val visible: Boolean,
  val clickable: Boolean,
  val editable: Boolean,
  val scrollable: Boolean,
  val checked: Boolean,
  val focused: Boolean,
)

data class IndexedUiNode(
  val ref: String,
  val node: RawUiNode,
) {
  fun toJson(): JSONObject = JSONObject()
    .put("ref", ref)
    .put("role", node.role)
    .put("text", node.text)
    .put("desc", node.desc)
    .put("id", node.id)
    .put("bounds", JSONArray().apply { node.bounds.forEach { put(it) } })
    .put("clickable", node.clickable)
    .put("editable", node.editable)
    .put("scrollable", node.scrollable)
    .put("checked", node.checked)
    .put("focused", node.focused)
}

/**
 * Pure tree pruning + @eN ref assignment + compact formatting, separated from
 * Android AccessibilityNodeInfo so it stays unit-testable on the JVM.
 */
object ScreenTree {
  const val MAX_NODES = 150

  fun pruneAndIndex(raw: List<RawUiNode>): List<IndexedUiNode> {
    val out = ArrayList<IndexedUiNode>(minOf(raw.size, MAX_NODES))
    var n = 1
    for (item in raw) {
      if (!item.visible) continue
      val w = item.bounds[2] - item.bounds[0]
      val h = item.bounds[3] - item.bounds[1]
      if (w <= 0 || h <= 0) continue
      val hasContent = item.text.isNotBlank() || item.desc.isNotBlank() || item.id.isNotBlank()
      val isInteractive = item.clickable || item.editable || item.scrollable || item.focused
      if (!hasContent && !isInteractive) continue
      out.add(IndexedUiNode("@e$n", item))
      n++
      if (out.size >= MAX_NODES) break
    }
    return out
  }

  /** One compact line per node: `@e3 Button "Send" (0,100-360,180) clickable`. */
  fun formatCompact(nodes: List<IndexedUiNode>): String {
    val sb = StringBuilder()
    for (n in nodes) {
      val label = n.node.text.ifBlank { n.node.desc }.ifBlank { n.node.id }.ifBlank { n.node.role }
      sb.append(n.ref).append(' ').append(n.node.role.ifBlank { "Node" })
      if (label != n.node.role) sb.append(" \"").append(label.take(80)).append('"')
      val b = n.node.bounds
      sb.append(" (").append(b[0]).append(',').append(b[1]).append('-')
        .append(b[2]).append(',').append(b[3]).append(')')
      val flags = ArrayList<String>(4)
      if (n.node.clickable) flags.add("clickable")
      if (n.node.editable) flags.add("editable")
      if (n.node.scrollable) flags.add("scrollable")
      if (n.node.checked) flags.add("checked")
      if (n.node.focused) flags.add("focused")
      if (flags.isNotEmpty()) sb.append(' ').append(flags.joinToString(","))
      sb.append('\n')
    }
    return sb.toString()
  }

  /** Resolve a `@eN` ref back to its node, or null. */
  fun resolveRef(nodes: List<IndexedUiNode>, ref: String): IndexedUiNode? =
    nodes.firstOrNull { it.ref == ref }

  /**
   * Resolve a screen point to the deepest (smallest-area) node containing it.
   * Bounds are `[left, top, right, bottom]`.
   */
  fun resolvePoint(nodes: List<IndexedUiNode>, x: Int, y: Int): IndexedUiNode? {
    var best: IndexedUiNode? = null
    var bestArea = Long.MAX_VALUE
    for (n in nodes) {
      val b = n.node.bounds
      if (x < b[0] || y < b[1] || x > b[2] || y > b[3]) continue
      val area = (b[2] - b[0]).toLong() * (b[3] - b[1]).toLong()
      if (area < bestArea) {
        bestArea = area
        best = n
      }
    }
    return best
  }
}
