package com.focuslock.app.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

@Suppress("DEPRECATION")
fun AccessibilityNodeInfo.recycleCompat() = recycle()

object TreeScanner {
    private class Item(val node: AccessibilityNodeInfo, val parentId: String?, val parentLabel: String?)

    /**
     * Walks the VISIBLE part of the tree (bounded). Invisible subtrees (e.g. off-screen pager pages) are skipped,
     * which is both faster and avoids false matches. Also records node heights (to tell a small Shorts shelf from the
     * full-screen Shorts player). The root is NOT recycled.
     */
    fun scan(root: AccessibilityNodeInfo, maxNodes: Int = 450): TreeSnapshot {
        val out = ArrayList<NodeInfo>()
        val stack = ArrayDeque<Item>()
        val rect = Rect()
        root.getBoundsInScreen(rect)
        val screenH = rect.height()
        stack.addLast(Item(root, null, null))
        while (stack.isNotEmpty() && out.size < maxNodes) {
            val item = stack.removeLast()
            val n = item.node
            if (n !== root && !n.isVisibleToUser) {
                n.recycleCompat()
                continue
            }
            val id = n.viewIdResourceName?.substringAfter(":id/")
            val text = n.text?.toString()
            val desc = n.contentDescription?.toString()
            n.getBoundsInScreen(rect)
            out.add(
                NodeInfo(
                    id = id, cls = n.className?.toString(), text = text, desc = desc,
                    selected = n.isSelected, parentId = item.parentId, parentLabel = item.parentLabel,
                    boundsH = rect.height(),
                )
            )
            val label = (desc ?: text)?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            val childParent = id ?: item.parentId
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(Item(it, childParent, label)) }
            if (n !== root) n.recycleCompat()
        }
        stack.forEach { if (it.node !== root) it.node.recycleCompat() }
        return TreeSnapshot(out, screenH)
    }

    /** First node matching [pred]; caller owns (and may recycle) the result. */
    fun find(root: AccessibilityNodeInfo, maxNodes: Int = 700, pred: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var seen = 0
        while (stack.isNotEmpty() && seen < maxNodes) {
            val n = stack.removeLast()
            seen++
            if (pred(n)) {
                stack.forEach { if (it !== root) it.recycleCompat() }
                return n
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(it) }
            if (n !== root) n.recycleCompat()
        }
        stack.forEach { if (it !== root) it.recycleCompat() }
        return null
    }

    /** Clicks the node or the nearest clickable ancestor. */
    fun click(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var hops = 0
        while (cur != null && hops < 6) {
            if (cur.isClickable && cur.isEnabled) return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            cur = cur.parent
            hops++
        }
        return false
    }
}
