package space.orkestrate.android

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicReference

/**
 * Opt-in accessibility service backing the safe `observe`/`act` tools.
 *
 * When the user has not enabled it, every tool call gracefully returns
 * `"permission not enabled"` instead of failing. No shell, no file access.
 */
class OrkestrateAccessibilityService : AccessibilityService() {

  override fun onServiceConnected() {
    instance.set(this)
  }

  override fun onDestroy() {
    instance.compareAndSet(this, null)
    super.onDestroy()
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    lastEvent.set(System.currentTimeMillis())
    if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
      lastPackage.set(event.packageName?.toString())
    }
  }

  override fun onInterrupt() {}

  companion object {
    private val instance = AtomicReference<OrkestrateAccessibilityService?>(null)
    private val lastEvent = AtomicReference(0L)
    private val lastPackage = AtomicReference<String?>(null)

    fun connected(): Boolean = instance.get() != null

    fun gate(): String? =
      if (connected()) null else "permission not enabled"

    fun observe(): JSONObject {
      val svc = instance.get() ?: throw ToolException("permission not enabled")
      return svc.snapshot()
    }

    fun perform(args: JSONObject): JSONObject {
      val svc = instance.get() ?: throw ToolException("permission not enabled")
      return svc.act(args)
    }

    fun statusLine(): String =
      if (connected()) "accessibility on" else "permission not enabled"
  }

  private fun snapshot(): JSONObject {
    val root = rootInActiveWindow ?: throw ToolException("permission not enabled")
    val raw = ArrayList<RawUiNode>()
    collect(root, raw, 0)
    root.recycle()
    val nodes = ScreenTree.pruneAndIndex(raw)
    return JSONObject()
      .put("package", lastPackage.get())
      .put("tree", ScreenTree.formatCompact(nodes))
      .put("nodes", JSONArray().apply { nodes.forEach { put(it.toJson()) } })
  }

  private fun collect(node: AccessibilityNodeInfo, out: MutableList<RawUiNode>, depth: Int) {
    if (depth > 32 || out.size >= 2000) return
    val bounds = Rect()
    node.getBoundsInScreen(bounds)
    val role = (node.className ?: "").toString().substringAfterLast('.')
    val cs = node.contentDescription?.toString() ?: ""
    out.add(
      RawUiNode(
        role = role,
        text = node.text?.toString() ?: "",
        desc = cs,
        id = (node.viewIdResourceName ?: "").substringAfterLast('/').substringAfterLast(':'),
        bounds = intArrayOf(bounds.left, bounds.top, bounds.right, bounds.bottom),
        visible = node.isVisibleToUser,
        clickable = node.isClickable,
        editable = node.isEditable,
        scrollable = node.isScrollable,
        checked = node.isChecked,
        focused = node.isFocused,
      ),
    )
    for (i in 0 until node.childCount) {
      val c = node.getChild(i) ?: continue
      collect(c, out, depth + 1)
      c.recycle()
    }
  }

  private fun act(args: JSONObject): JSONObject {
    when (val op = args.optString("op", "tap")) {
      "tap" -> {
        val ref = args.optString("ref", "")
        val node = findRef(ref) ?: return err("unknown ref $ref")
        val b = Rect()
        node.getBoundsInScreen(b)
        node.recycle()
        tap(b.centerX().toFloat(), b.centerY().toFloat())
        return ok("tapped $ref")
      }
      "type" -> {
        val ref = args.optString("ref", "")
        val text = args.optString("text", "")
        val node = findRef(ref) ?: if (focusedEditable() != null) focusedEditable()!! else return err("unknown ref $ref")
        val bundle = Bundle()
        bundle.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        val okAction = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
        node.recycle()
        return if (okAction) ok("typed into $ref") else err("type failed")
      }
      "scroll" -> {
        val ref = args.optString("ref", "")
        val dir = args.optString("direction", "down")
        val node = findRef(ref) ?: rootInActiveWindow ?: return err("unknown ref $ref")
        val action = if (dir == "up") AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        val okAction = node.performAction(action)
        if (node != rootInActiveWindow) node.recycle()
        return if (okAction) ok("scrolled $dir") else err("scroll failed")
      }
      "back" -> {
        performGlobalAction(GLOBAL_ACTION_BACK)
        return ok("back")
      }
      "home" -> {
        performGlobalAction(GLOBAL_ACTION_HOME)
        return ok("home")
      }
      "open" -> {
        val pkg = args.optString("package", "")
        val uri = args.optString("uri", "")
        val ctx = this
        val intent = if (uri.isNotBlank()) {
          android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(uri))
        } else if (pkg.isNotBlank()) {
          packageManager.getLaunchIntentForPackage(pkg) ?: return err("cannot open $pkg")
        } else {
          return err("open needs package or uri")
        }
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        return ok("opened ${pkg.ifBlank { uri }}")
      }
      "copy" -> {
        val text = args.optString("text", "")
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("orkestrate", text))
        return ok("copied")
      }
      else -> return err("unknown op $op")
    }
  }

  private var focusedEditableCache: AccessibilityNodeInfo? = null

  private fun focusedEditable(): AccessibilityNodeInfo? {
    focusedEditableCache = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
    return focusedEditableCache
  }

  private fun findRef(ref: String): AccessibilityNodeInfo? {
    val root = rootInActiveWindow ?: return null
    val raw = ArrayList<RawUiNode>()
    collect(root, raw, 0)
    val nodes = ScreenTree.pruneAndIndex(raw)
    val target = ScreenTree.resolveRef(nodes, ref) ?: run { root.recycle(); return null }
    val found = findByBounds(root, target.node.bounds)
    root.recycle()
    return found
  }

  private fun findByBounds(node: AccessibilityNodeInfo, bounds: IntArray): AccessibilityNodeInfo? {
    val b = Rect()
    node.getBoundsInScreen(b)
    if (b.left == bounds[0] && b.top == bounds[1] && b.right == bounds[2] && b.bottom == bounds[3]) return node
    for (i in 0 until node.childCount) {
      val c = node.getChild(i) ?: continue
      val hit = findByBounds(c, bounds)
      if (hit != null) {
        if (hit != c) c.recycle()
        return hit
      }
      c.recycle()
    }
    return null
  }

  private fun tap(x: Float, y: Float) {
    if (Build.VERSION.SDK_INT < 24) return
    val path = Path().apply { moveTo(x, y) }
    val gesture = GestureDescription.Builder()
      .addStroke(GestureDescription.StrokeDescription(path, 0, 50))
      .build()
    dispatchGesture(gesture, null, null)
  }

  private fun ok(detail: String) = JSONObject().put("ok", true).put("detail", detail)
  private fun err(detail: String) = JSONObject().put("ok", false).put("detail", detail)
}
