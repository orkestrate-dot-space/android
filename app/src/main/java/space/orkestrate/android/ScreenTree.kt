package space.orkestrate.android

/**
 * Pure compact `@e1..` UI tree representation and ref resolver (unit-testable on JVM).
 */
object ScreenTree {
  data class Node(
    val ref: String,
    val role: String,
    val text: String,
    val desc: String,
    val bounds: IntArray,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
    val checked: Boolean = false,
    val focused: Boolean = false,
  ) {
    val centerX: Int get() = (bounds[0] + bounds[2]) / 2
    val centerY: Int get() = (bounds[1] + bounds[3]) / 2
  }

  fun formatCompactTree(nodes: List<Node>): String =
    nodes.joinToString("\n") { n ->
      val label = listOf(n.text, n.desc)
        .filter { it.isNotBlank() }
        .joinToString(" ") { "\"${it.replace("\"", "\\\"")}\"" }
      val flags = listOfNotNull(
        if (n.clickable) "click" else null,
        if (n.editable) "edit" else null,
        if (n.scrollable) "scroll" else null,
        if (n.checked) "checked" else null,
        if (n.focused) "focused" else null,
      ).joinToString(",")
      val b = "[${n.bounds.joinToString(",")}]"
      listOf(n.ref, n.role.ifBlank { "View" }, label, b, flags)
        .filter { it.isNotBlank() }
        .joinToString(" ")
    }

  fun resolveRef(nodes: List<Node>, ref: String): Pair<Int, Int>? {
    val clean = ref.trim()
    val hit = nodes.firstOrNull { it.ref == clean } ?: return null
    return hit.centerX to hit.centerY
  }
}
