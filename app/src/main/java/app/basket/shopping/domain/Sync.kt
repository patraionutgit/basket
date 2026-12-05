package app.basket.shopping.domain

/**
 * What a shared list needs on top of [Lists]: the app still changes a whole [ShoppingData],
 * and [diff] turns that change into per-item writes, so two phones editing at the same time
 * only collide on the same item, never on the whole list.
 */
object Sync {

    data class Changes(
        /** Items to write, with their week (Monday, ISO). */
        val itemsSet: List<Pair<String, Item>> = emptyList(),
        val itemsDeleted: List<String> = emptyList(),
        val historySet: Map<String, HistoryEntry> = emptyMap(),
        val historyDeleted: List<String> = emptyList(),
    ) {
        fun isEmpty() = itemsSet.isEmpty() && itemsDeleted.isEmpty() && historySet.isEmpty() && historyDeleted.isEmpty()
    }

    fun diff(old: ShoppingData, new: ShoppingData): Changes {
        val oldItems = flatten(old)
        val newItems = flatten(new)
        return Changes(
            itemsSet = newItems.filter { (id, entry) -> oldItems[id] != entry }.values.toList(),
            itemsDeleted = (oldItems.keys - newItems.keys).toList(),
            historySet = new.history.filter { (key, entry) -> old.history[key] != entry },
            historyDeleted = (old.history.keys - new.history.keys).toList(),
        )
    }

    private fun flatten(data: ShoppingData): Map<String, Pair<String, Item>> =
        data.weeks.flatMap { (week, items) -> items.map { it.id to (week to it) } }.toMap()

    /** Builds the data from stored items (in any order) and history entries. */
    fun assemble(items: List<Pair<String, Item>>, history: List<HistoryEntry>): ShoppingData = ShoppingData(
        weeks = items.groupBy({ it.first }, { it.second })
            .mapValues { (_, list) -> list.sortedWith(compareBy<Item> { it.order }.thenBy { it.id }) },
        history = history.associateBy { normalize(it.name) },
    )

    /** Numbers the items of each week 1, 2, 3... in their current order (older data has no order yet). */
    fun withOrders(data: ShoppingData): ShoppingData = data.copy(
        weeks = data.weeks.mapValues { (_, items) ->
            if (items.zipWithNext().all { (a, b) -> a.order < b.order } && items.all { it.order > 0 }) {
                items
            } else {
                items.mapIndexed { i, item -> item.copy(order = i + 1L) }
            }
        },
    )

    /**
     * Joining a shared list: what this phone had is added to it. Items whose name is already
     * on that week stay as they are on the shared list; history counts add up.
     */
    fun merge(shared: ShoppingData, mine: ShoppingData): ShoppingData {
        val weeks = shared.weeks.toMutableMap()
        for ((week, items) in mine.weeks) {
            val existing = weeks[week].orEmpty()
            val names = existing.map { normalize(it.name) }.toSet()
            var next = (existing.maxOfOrNull { it.order } ?: 0) + 1
            val added = items.filter { normalize(it.name) !in names }.map { it.copy(order = next++) }
            if (added.isNotEmpty() || week !in weeks) weeks[week] = existing + added
        }
        val history = shared.history.toMutableMap()
        for ((key, entry) in mine.history) {
            val other = history[key]
            history[key] = if (other == null) entry else other.copy(
                count = other.count + entry.count,
                lastUsed = maxOf(other.lastUsed, entry.lastUsed),
            )
        }
        return ShoppingData(weeks, history)
    }
}
