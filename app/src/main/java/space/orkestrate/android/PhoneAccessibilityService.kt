package space.orkestrate.android

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Opt-in AccessibilityService for local safe `observe` / `act` when `fx` runs on-device.
 */
class PhoneAccessibilityService : AccessibilityService() {
  override fun onServiceConnected() {
    instance = this
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

  override fun onInterrupt() {}

  override fun onDestroy() {
    if (instance === this) instance = null
    super.onDestroy()
  }

  fun observeNodes(): Pair<String, List<ScreenTree.Node>> {
    val root = rootInActiveWindow ?: return "" to emptyList()
    val pkg = root.packageName?.toString() ?: ""
    val out = mutableListOf<ScreenTree.Node>()
    var idx = 1

    fun walk(n: AccessibilityNodeInfo) {
      if (!n.isVisibleToUser) return
      val rect = Rect()
      n.getBoundsInScreen(rect)
      val text = n.text?.toString()?.trim() ?: ""
      val desc = n.contentDescription?.toString()?.trim() ?: ""
      val interactive = n.isClickable || n.isEditable || n.isScrollable
      if ((interactive || text.isNotBlank() || desc.isNotBlank()) && rect.width() > 0 && rect.height() > 0) {
        val role = n.className?.toString()?.substringAfterLast('.') ?: "View"
        out.add(
          ScreenTree.Node(
            ref = "@e${idx++}",
            role = role,
            text = text,
            desc = desc,
            bounds = intArrayOf(rect.left, rect.top, rect.right, rect.bottom),
            clickable = n.isClickable,
            editable = n.isEditable,
            scrollable = n.isScrollable,
            checked = n.isChecked,
            focused = n.isFocused,
          )
        )
      }
      for (i in 0 until n.childCount) {
        val child = n.getChild(i) ?: continue
        walk(child)
      }
    }
    walk(root)
    return pkg to out
  }

  fun tap(x: Float, y: Float, durationMs: Long = 60L): Boolean {
    val path = Path().apply { moveTo(x, y) }
    val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
    return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
  }

  fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 280L): Boolean {
    val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
    val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
    return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
  }

  fun setFocusedText(text: String): Boolean {
    val root = rootInActiveWindow ?: return false
    val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
    val args = Bundle().apply {
      putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
    }
    return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
  }

  companion object {
    @Volatile var instance: PhoneAccessibilityService? = null
    fun enabled(): Boolean = instance != null
  }
}
