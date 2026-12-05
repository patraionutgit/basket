package app.basket.shopping.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SyncTest {

    private val today = LocalDate.of(2026, 12, 5)
    private val week = weekStart(today)
    private val key = week.toString()
    private var nextId = 0
    private fun id() = "id${nextId++}"

    private fun shopping(vararg names: String): ShoppingData =
        names.fold(ShoppingData()) { data, name -> Lists.add(data, week, id(), name, "", today) }

    @Test
    fun diffWritesOnlyWhatChanged() {
        val before = shopping("Lapte", "Pâine", "Mere")
        val milk = before.items(week)[0]
        val bread = before.items(week)[1]
        var after = Lists.toggle(before, week, milk.id)
        after = Lists.delete(after, week, bread.id)
        val changes = Sync.diff(before, after)
        assertEquals(listOf(key to milk.copy(checked = true)), changes.itemsSet)
        assertEquals(listOf(bread.id), changes.itemsDeleted)
        assertTrue(changes.historySet.isEmpty())
        assertTrue(Sync.diff(after, after).isEmpty())
    }

    @Test
    fun diffFromEmptyUploadsEverything() {
        val data = shopping("Lapte", "Pâine")
        val changes = Sync.diff(ShoppingData(), data)
        assertEquals(2, changes.itemsSet.size)
        assertEquals(setOf("lapte", "paine"), changes.historySet.keys)
    }

    @Test
    fun assembleSortsByOrderAndRebuildsHistoryKeys() {
        val a = Item("a", "A", order = 2)
        val b = Item("b", "B", order = 1)
        val c = Item("c", "C", order = 1)
        val data = Sync.assemble(
            listOf(key to a, key to c, key to b),
            listOf(HistoryEntry("Brânză", Category.DAIRY)),
        )
        assertEquals(listOf("b", "c", "a"), data.items(week).map { it.id })
        assertEquals(setOf("branza"), data.history.keys)
    }

    @Test
    fun assembleRoundTripsTheDiff() {
        var data = shopping("Lapte", "Pâine", "Mere")
        data = Lists.toggle(data, week, data.items(week)[1].id)
        val changes = Sync.diff(ShoppingData(), data)
        val rebuilt = Sync.assemble(changes.itemsSet.shuffled(), changes.historySet.values.toList())
        assertEquals(data, rebuilt)
    }

    @Test
    fun withOrdersNumbersOldItems() {
        val old = ShoppingData(weeks = mapOf(key to listOf(Item("x", "X"), Item("y", "Y"))))
        assertEquals(listOf(1L, 2L), Sync.withOrders(old).items(week).map { it.order })
        val fine = shopping("A", "B")
        assertEquals(fine, Sync.withOrders(fine))
    }

    @Test
    fun mergeAddsMyItemsAfterTheSharedOnes() {
        val shared = shopping("Lapte", "Pâine")
        val mine = shopping("lapte", "Mere")
        val merged = Sync.merge(shared, mine)
        assertEquals(listOf("Lapte", "Pâine", "Mere"), merged.items(week).map { it.name })
        assertEquals(listOf(1L, 2L, 3L), merged.items(week).map { it.order })
        assertEquals(2, merged.history["lapte"]!!.count)
    }
}
