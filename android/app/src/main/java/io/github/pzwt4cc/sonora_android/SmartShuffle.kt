package io.github.pzwt4cc.sonora_android

internal const val SMART_SHUFFLE_SPACING = 3
internal const val SMART_SHUFFLE_REACH = 4 * SMART_SHUFFLE_SPACING

/**
 * Mixes fresh recommendation tracks into the upcoming queue after every [spacing]
 * non-recommendation songs, mirroring sonora-core's `queue.rs` smart shuffle rules.
 */
internal fun <T> weaveSmartPicks(
    queue: List<T>,
    currentIndex: Int,
    smartPickIds: Set<String>,
    candidates: List<T>,
    idOf: (T) -> String,
    spacing: Int = SMART_SHUFFLE_SPACING,
): Pair<List<T>, Set<String>> {
    if (queue.isEmpty() || currentIndex !in queue.indices || candidates.isEmpty() || spacing <= 0) {
        return queue to smartPickIds
    }
    val existingIds = queue.mapTo(HashSet()) { idOf(it) }
    val fresh = ArrayDeque<T>()
    for (candidate in candidates) {
        if (existingIds.add(idOf(candidate))) {
            fresh.addLast(candidate)
        }
    }
    if (fresh.isEmpty()) return queue to smartPickIds

    val result = queue.toMutableList()
    val updatedPickIds = smartPickIds.toMutableSet()
    val lastPickIdx = (currentIndex + 1 until result.size).lastOrNull { idOf(result[it]) in updatedPickIds }
    var cursor = if (lastPickIdx != null) lastPickIdx + 1 else currentIndex + 1
    var counted = 0

    while (cursor <= result.size && fresh.isNotEmpty()) {
        if (counted >= spacing) {
            val pick = fresh.removeFirst()
            updatedPickIds.add(idOf(pick))
            result.add(cursor, pick)
            counted = 0
            cursor += 1
            continue
        }
        if (cursor == result.size) break
        if (idOf(result[cursor]) !in updatedPickIds) {
            counted += 1
        }
        cursor += 1
    }
    return result to updatedPickIds
}

internal fun <T> needsSmartShuffleRefill(
    queue: List<T>,
    currentIndex: Int,
    smartPickIds: Set<String>,
    idOf: (T) -> String,
): Boolean {
    if (queue.isEmpty() || currentIndex !in queue.indices) return false
    val lastPickIdx = (currentIndex + 1 until queue.size).lastOrNull { idOf(queue[it]) in smartPickIds }
    val reach = if (lastPickIdx != null) lastPickIdx - currentIndex else 0
    if (reach >= SMART_SHUFFLE_REACH) return false
    val tailStart = if (lastPickIdx != null) lastPickIdx + 1 else currentIndex + 1
    val unmixedAhead = (tailStart until queue.size).count { idOf(queue[it]) !in smartPickIds }
    return unmixedAhead >= SMART_SHUFFLE_SPACING
}
