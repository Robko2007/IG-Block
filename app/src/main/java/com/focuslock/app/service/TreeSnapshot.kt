package com.focuslock.app.service

data class NodeInfo(
    val id: String?,
    val cls: String?,
    val text: String?,
    val desc: String?,
    val selected: Boolean,
)

/** Pure-Kotlin snapshot of an accessibility tree (unit-testable, no Android types). */
class TreeSnapshot(val nodes: List<NodeInfo>) {
    val ids: Set<String> by lazy { nodes.mapNotNull { it.id }.toSet() }
    val selectedIds: Set<String> by lazy { nodes.filter { it.selected }.mapNotNull { it.id }.toSet() }
    val selectedLabels: Set<String> by lazy {
        nodes.filter { it.selected }.flatMap { listOf(it.text, it.desc) }
            .mapNotNull { it?.trim()?.lowercase()?.takeIf { s -> s.isNotEmpty() } }.toSet()
    }
    val texts: List<String> by lazy {
        nodes.flatMap { listOf(it.text, it.desc) }
            .mapNotNull { it?.trim()?.lowercase()?.takeIf { s -> s.isNotEmpty() } }
    }

    /** First view id containing one of [markers]; ids ending in "_tab" (always-present nav items) are ignored. */
    fun firstIdContaining(markers: List<String>): String? =
        ids.firstOrNull { id -> !id.endsWith("_tab") && markers.any { id.contains(it) } }

    fun sample(n: Int = 8): String = ids.sorted().take(n).joinToString(",")
}
