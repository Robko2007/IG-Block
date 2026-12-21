package com.focuslock.app.service

data class NodeInfo(
    val id: String?,
    val cls: String?,
    val text: String?,
    val desc: String?,
    val selected: Boolean,
    val parentId: String? = null,
    val parentLabel: String? = null,
    val boundsH: Int = -1,
)

/** Pure-Kotlin snapshot of an accessibility tree (unit-testable, no Android types). */
class TreeSnapshot(val nodes: List<NodeInfo>, val screenH: Int = 0) {
    val ids: Set<String> by lazy { nodes.mapNotNull { it.id }.toSet() }
    val selectedIds: Set<String> by lazy { nodes.filter { it.selected }.mapNotNull { it.id }.toSet() }
    /** Selected tabs: the *_tab node itself or its parent when only a child (tab_icon) is marked selected. */
    val selectedTabs: Set<String> by lazy {
        nodes.filter { it.selected }.mapNotNull { n ->
            when {
                n.id?.endsWith("_tab") == true -> n.id
                n.parentId?.endsWith("_tab") == true -> n.parentId
                else -> null
            }
        }.toSet()
    }
    val selectedLabels: Set<String> by lazy {
        nodes.filter { it.selected }.flatMap { listOf(it.text, it.desc, it.parentLabel) }
            .mapNotNull { it?.trim()?.lowercase()?.takeIf { s -> s.isNotEmpty() } }.toSet()
    }
    val texts: List<String> by lazy {
        nodes.flatMap { listOf(it.text, it.desc) }
            .mapNotNull { it?.trim()?.lowercase()?.takeIf { s -> s.isNotEmpty() } }
    }

    /** First view id containing one of [markers]; ids ending in "_tab" (always-present nav items) are ignored. */
    fun firstIdContaining(markers: List<String>): String? =
        ids.firstOrNull { id -> !id.endsWith("_tab") && markers.any { id.contains(it) } }

    /** All nodes whose id contains one of [markers] (ids ending in "_tab" ignored). */
    fun idHits(markers: List<String>): List<NodeInfo> =
        nodes.filter { n -> n.id != null && !n.id.endsWith("_tab") && markers.any { n.id.contains(it) } }

    fun sample(n: Int = 8): String = ids.sorted().take(n).joinToString(",")
}
