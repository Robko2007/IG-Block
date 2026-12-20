package com.focuslock.app.service

import android.view.accessibility.AccessibilityNodeInfo

@Suppress("DEPRECATION")
fun AccessibilityNodeInfo.recycleCompat() = recycle()

object TreeScanner {
    /** Walks the tree (bounded) and records ids / labels / selection. The root is NOT recycled. */
    fun scan(root: AccessibilityNodeInfo, maxNodes: Int = 700): TreeSnapshot {
        val out = ArrayList<NodeInfo>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        while (stack.isNotEmpty() && out.size < maxNodes) {
            val n = stack.removeLast()
            out.add(
                NodeInfo(
                    id = n.viewIdResourceName?.substringAfter(":id/"),
                    cls = n.className?.toString(),
                    text = n.text?.toString(),
                    desc = n.contentDescription?.toString(),
                    selected = n.isSelected,
                )
            )
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(it) }
            if (n !== root) n.recycleCompat()
        }
        stack.forEach { if (it !== root) it.recycleCompat() }
        return TreeSnapshot(out)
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
