package app.basket.shopping.domain

import java.time.LocalDate

/**
 * Pure changes to [ShoppingData]. The store applies them and saves the result; keeping them
 * here, without Android, lets the unit tests cover them.
 */
object Lists {

    /** How long old weeks are kept (for looking back), in weeks. */
    const val KEEP_WEEKS = 26L

    /**
     * Adds an item to [week]. The same name already on the list is reused: an unchecked one
     * gets the new quantity, a checked one goes back on the list.
     */
    fun add(data: ShoppingData, week: LocalDate, id: String, name: String, quantity: String, today: LocalDate): ShoppingData {
        val key = normalize(name)
        if (key.isEmpty()) return data
        val items = data.items(week)
        val category = data.history[key]?.category ?: guessCategory(name)
        val existing = items.firstOrNull { normalize(it.name) == key }
        val newItems = if (existing != null) {
            items.map {
                if (it.id == existing.id) it.copy(checked = false, quantity = quantity.ifBlank { it.quantity }) else it
            }
        } else {
            items + Item(id = id, name = name.trim(), quantity = quantity.trim(), category = category, order = nextOrder(items))
        }
        return data.withWeek(week, newItems).remember(name, category, today, bump = existing == null)
    }

    fun toggle(data: ShoppingData, week: LocalDate, id: String): ShoppingData =
        data.withWeek(week, data.items(week).map { if (it.id == id) it.copy(checked = !it.checked) else it })

    /** Saves an edited item; a new category is remembered for that name. */
    fun edit(data: ShoppingData, week: LocalDate, item: Item, today: LocalDate): ShoppingData {
        if (normalize(item.name).isEmpty()) return data
        val updated = data.withWeek(week, data.items(week).map { if (it.id == item.id) item else it })
        return updated.remember(item.name, item.category, today, bump = false)
    }

    fun delete(data: ShoppingData, week: LocalDate, id: String): ShoppingData =
        data.withWeek(week, data.items(week).filterNot { it.id == id })

    /** Puts a deleted item back where it was (undo). */
    fun restore(data: ShoppingData, week: LocalDate, item: Item, index: Int): ShoppingData {
        val items = data.items(week).filterNot { it.id == item.id }.toMutableList()
        items.add(index.coerceIn(0, items.size), item)
        return data.withWeek(week, items)
    }

    fun clearChecked(data: ShoppingData, week: LocalDate): ShoppingData =
        data.withWeek(week, data.items(week).filterNot { it.checked })

    fun clearAll(data: ShoppingData, week: LocalDate): ShoppingData = data.withWeek(week, emptyList())

    /** Restores a whole week (undo of the clear actions). */
    fun setWeek(data: ShoppingData, week: LocalDate, items: List<Item>): ShoppingData = data.withWeek(week, items)

    /** The items of [from] that were not bought and are not on [to] yet. */
    fun leftovers(data: ShoppingData, from: LocalDate, to: LocalDate): List<Item> {
        val present = data.items(to).map { normalize(it.name) }.toSet()
        return data.items(from).filter { !it.checked && normalize(it.name) !in present }
    }

    /** Copies the [leftovers] of [from] to [to], with fresh ids. */
    fun carryOver(data: ShoppingData, from: LocalDate, to: LocalDate, newId: () -> String): ShoppingData {
        val start = nextOrder(data.items(to))
        val moved = leftovers(data, from, to).mapIndexed { i, it -> it.copy(id = newId(), checked = false, order = start + i) }
        if (moved.isEmpty()) return data
        return data.withWeek(to, data.items(to) + moved)
    }

    fun forget(data: ShoppingData, name: String): ShoppingData = data.copy(history = data.history - normalize(name))

    /**
     * Things bought before that are not on [week]'s list yet: the ones matching [query] when
     * something is typed, otherwise the most frequent ones.
     */
    fun suggestions(data: ShoppingData, week: LocalDate, query: String, limit: Int = 12): List<HistoryEntry> {
        val onList = data.items(week).map { normalize(it.name) }.toSet()
        val q = normalize(parseInput(query).name)
        return data.history
            .filter { (key, _) -> key !in onList }
            .filter { (key, _) ->
                q.isEmpty() || key != q && (key.startsWith(q) || key.split(' ').any { it.startsWith(q) })
            }
            .values
            .sortedWith(compareByDescending<HistoryEntry> { it.count }.thenByDescending { it.lastUsed })
            .take(limit)
    }

    /** The list as plain text, grouped by section, for sharing. */
    fun asText(items: List<Item>, title: String, sectionName: (Category) -> String): String = buildString {
        append(title)
        val open = items.filter { !it.checked }
        for ((category, group) in open.groupBy { it.category }.toSortedMap()) {
            append("\n\n").append(category.emoji).append(' ').append(sectionName(category))
            for (item in group) {
                append("\n• ").append(item.name)
                if (item.quantity.isNotBlank()) append(" — ").append(item.quantity)
            }
        }
    }

    /** Drops weeks older than [KEEP_WEEKS] and empty weeks other than the current one. */
    fun prune(data: ShoppingData, today: LocalDate): ShoppingData {
        val current = weekStart(today)
        val oldest = current.minusWeeks(KEEP_WEEKS)
        val weeks = data.weeks.filter { (key, items) ->
            val date = LocalDate.parse(key)
            !date.isBefore(oldest) && (items.isNotEmpty() || date == current)
        }
        return if (weeks.size == data.weeks.size) data else data.copy(weeks = weeks)
    }

    private fun nextOrder(items: List<Item>): Long = (items.maxOfOrNull { it.order } ?: 0) + 1

    private fun ShoppingData.withWeek(week: LocalDate, items: List<Item>) =
        copy(weeks = weeks + (weekStart(week).toString() to items))

    private fun ShoppingData.remember(name: String, category: Category, today: LocalDate, bump: Boolean): ShoppingData {
        val key = normalize(name)
        val old = history[key]
        val entry = HistoryEntry(
            name = name.trim(),
            category = category,
            count = (old?.count ?: 0) + if (bump || old == null) 1 else 0,
            lastUsed = today.toString(),
        )
        return copy(history = history + (key to entry))
    }
}
