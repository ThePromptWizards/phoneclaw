package com.example.universal

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import androidx.annotation.RequiresApi

// What a finger or a pair of eyes would do. Each returns once it is done, so the next line of a script finds the new screen.

/** Draws a line with one finger, given in fractions of the screen's width and height. */
internal fun AccessibilityService.swipe(fromX: Float, fromY: Float, toX: Float, toY: Float) {
    val screen = resources.displayMetrics
    val path = Path().apply {
        moveTo(fromX * screen.widthPixels, fromY * screen.heightPixels)
        lineTo(toX * screen.widthPixels, toY * screen.heightPixels)
    }
    touch(path, 350)
}

// Where the finger lands decides what scrolls, so both start below a page's header and above an open keyboard.
internal fun AccessibilityService.swipeUp() = swipe(0.5f, 0.52f, 0.5f, 0.12f)
internal fun AccessibilityService.swipeDown() = swipe(0.5f, 0.32f, 0.5f, 0.75f)

internal fun AccessibilityService.hold(x: Float, y: Float) = touch(Path().apply { moveTo(x, y) }, 900)

private fun AccessibilityService.touch(path: Path, ms: Long) {
    dispatchGesture(GestureDescription.Builder().addStroke(StrokeDescription(path, 0, ms)).build(), null, null)
    Thread.sleep(ms + 400) // the finger, then the screen settling
}

internal fun AccessibilityService.shows(text: String): Boolean =
    text.isNotBlank() && thingsOnScreen(rootInActiveWindow).any { it.name.contains(text.trim(), ignoreCase = true) }

internal fun AccessibilityService.waitFor(text: String, seconds: Int): Boolean {
    val end = System.nanoTime() + seconds.coerceIn(1, 120) * 1_000_000_000L
    while (!shows(text)) {
        if (System.nanoTime() > end) return false
        Thread.sleep(400)
    }
    return true
}

/** Scrolls down until [text] is on screen. Stops at the end of the page. */
internal fun AccessibilityService.scrollTo(text: String): Boolean {
    var before = emptyList<String>()
    repeat(20) {
        if (shows(text)) return true
        val now = thingsOnScreen(rootInActiveWindow).map { it.name }
        if (now == before) return false
        before = now
        swipeUp()
    }
    return shows(text)
}

/** Swipes until the page stops moving. An endless page stops after 12 swipes. */
internal fun AccessibilityService.scrollToEnd(down: Boolean) {
    var before: List<String>? = null
    repeat(12) {
        val now = thingsOnScreen(rootInActiveWindow).map { it.name }
        if (now == before) return
        before = now
        if (down) swipeUp() else swipeDown()
    }
}

/** Types into the box the cursor is in, or else into the first one on screen. */
internal fun AccessibilityService.type(text: String): Boolean {
    repeat(8) { // the box may still be opening
        val root = rootInActiveWindow
        val box = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable } ?: root?.let { firstBox(it, 0) }
        if (box != null) {
            box.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val typed = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
            return box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, typed).also { Thread.sleep(400) } // buttons such as Send turn up
        }
        Thread.sleep(400)
    }
    return false
}

private fun firstBox(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
    if (node.isEditable && node.isEnabled && node.isVisibleToUser) return node
    if (depth > 80) return null
    return (0 until node.childCount).firstNotNullOfOrNull { i -> node.getChild(i)?.let { firstBox(it, depth + 1) } }
}

/** Does what the corner key of the keyboard does in this box: Search, Send, Go or a plain Enter. */
internal fun AccessibilityService.enter(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && pressCornerKey()) return true
    val root = rootInActiveWindow ?: return false
    if (tapButton(root, "send")) return true
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val box = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (box?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) == true) return true
    }
    return tapButton(root, "go", "search", "done", "enter", "return", "next")
}

/** False when the key would only start a new line, as in most chats. Those have a Send button on the screen. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun AccessibilityService.pressCornerKey(): Boolean {
    val options = inputMethod?.currentInputEditorInfo?.imeOptions ?: return false
    val action = options and EditorInfo.IME_MASK_ACTION
    if (action <= EditorInfo.IME_ACTION_NONE || options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return false
    val box = inputMethod?.currentInputConnection ?: return false
    box.performEditorAction(action)
    return true
}

private fun AccessibilityService.tapButton(root: AccessibilityNodeInfo, vararg names: String): Boolean {
    val buttons = thingsOnScreen(root).filter { it.tappable }
    val spot = names.firstNotNullOfOrNull { name -> buttons.firstOrNull { it.name.trim().equals(name, ignoreCase = true) }?.spot() } ?: return false
    touch(Path().apply { moveTo(spot.first, spot.second) }, 60)
    return true
}
