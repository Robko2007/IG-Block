package com.focuslock.app.service

import android.view.accessibility.AccessibilityNodeInfo

@Suppress("DEPRECATION")
fun AccessibilityNodeInfo.recycleCompat() = recycle()

object TreeScanner {
    /**
     * Walks the VISIBLE part of the tree (bounded). Invisible subtrees (e.g. off-screen pager pages) are skipped,
     * which is both faster and avoids false matches. The root is NOT recycled.
     */
    fun scan(root: AccessibilityNodeInfo, maxNodes: Int = 450): TreeSnapshot {
        val out = ArrayList<NodeInfo>()
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, String?>>()
        stack.addLast(root to null)
        while (stack.isNotEmpty() && out.size < maxNodes) {
            val (n, parentId) = stack.removeLast()
            if (n !== root && !n.isVisibleToUser) {
                n.recycleCompat()
                continue
            }
            val id = n.viewIdResourceName?.substringAfter(":id/")
            out.add(
                NodeInfo(
                    id = id,
                    cls = n.className?.toString(),
                    text = n.text?.toString(),
                    desc = n.contentDescription?.toString(),
                    selected = n.isSelected,
                    parentId = parentId,
                )
            )
            val childParent = id ?: parentId
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(it to childParent) }
            if (n !== root) n.recycleCompat()
        }
        stack.forEach { if (it.first !== root) it.first.recycleCompat() }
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
