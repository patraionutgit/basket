package app.basket.shopping.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ListsTest {

    private val today = LocalDate.of(2026, 12, 5) // a Saturday
    private val week = weekStart(today)
    private var nextId = 0
    private fun id() = "id${nextId++}"

    @Test
    fun weekStartsOnMonday() {
        assertEquals(LocalDate.of(2026, 11, 30), weekStart(today))
        assertEquals(LocalDate.of(2026, 11, 30), weekStart(LocalDate.of(2026, 11, 30)))
        assertEquals(LocalDate.of(2026, 12, 7), weekStart(LocalDate.of(2026, 12, 13)))
    }

    @Test
    fun normalizeDropsDiacriticsAndCase() {
        assertEquals("branza telemea", normalize("  Brânză   Telemea "))
        assertEquals("rosii", normalize("Roșii"))
    }

    @Test
    fun parsesQuantities() {
        assertEquals(ParsedInput("Lapte", "2"), parseInput("2 lapte"))
        assertEquals(ParsedInput("Cheese", "500g"), parseInput("500g cheese"))
        assertEquals(ParsedInput("Mere", "1.5 kg"), parseInput("mere 1.5 kg"))
        assertEquals(ParsedInput("Eggs", "x10"), parseInput("eggs x10"))
        assertEquals(ParsedInput("Ouă", "10 buc"), parseInput("10 buc ouă"))
        assertEquals(ParsedInput("Omega 3", ""), parseInput("omega 3"))
        assertEquals(ParsedInput("Pâine", ""), parseInput("pâine"))
    }

    @Test
    fun guessesCategories() {
        assertEquals(Category.DAIRY, guessCategory("Lapte"))
        assertEquals(Category.DAIRY, guessCategory("Ouă"))
        assertEquals(Category.PRODUCE, guessCategory("Roșii cherry"))
        assertEquals(Category.DRINKS, guessCategory("Suc de roșii"))
        assertEquals(Category.FROZEN, guessCategory("Înghețată de vanilie"))
        assertEquals(Category.BAKERY, guessCategory("Pâine integrală"))
        assertEquals(Category.MEAT, guessCategory("Piept de pui"))
        assertEquals(Category.PERSONAL, guessCategory("Pastă de dinți"))
        assertEquals(Category.HOUSEHOLD, guessCategory("Hârtie igienică"))
        assertEquals(Category.PANTRY, guessCategory("Ulei de măsline"))
        assertEquals(Category.SNACKS, guessCategory("Ciocolată neagră"))
        assertEquals(Category.PRODUCE, guessCategory("Bananas"))
        assertEquals(Category.OTHER, guessCategory("Cadou Maria"))
    }

    @Test
    fun addingTheSameNameTwiceKeepsOneItem() {
        var data = Lists.add(ShoppingData(), week, id(), "Lapte", "1", today)
        data = Lists.toggle(data, week, data.items(week).single().id)
        data = Lists.add(data, week, id(), "lapte", "2", today)
        val item = data.items(week).single()
        assertFalse(item.checked)
        assertEquals("2", item.quantity)
        assertEquals(1, data.history["lapte"]!!.count)
    }

    @Test
    fun editedCategoryIsRememberedForNextTime() {
        var data = Lists.add(ShoppingData(), week, id(), "Cadou Maria", "", today)
        val item = data.items(week).single()
        data = Lists.edit(data, week, item.copy(category = Category.PERSONAL), today)
        val next = week.plusWeeks(1)
        data = Lists.add(data, next, id(), "cadou maria", "", today)
        assertEquals(Category.PERSONAL, data.items(next).single().category)
    }

    @Test
    fun carriesOverOnlyUnboughtItems() {
        var data = ShoppingData()
        for (name in listOf("Lapte", "Pâine", "Mere")) data = Lists.add(data, week, id(), name, "", today)
        data = Lists.toggle(data, week, data.items(week).first { it.name == "Pâine" }.id)
        val next = week.plusWeeks(1)
        data = Lists.add(data, next, id(), "Mere", "", today)
        assertEquals(listOf("Lapte"), Lists.leftovers(data, week, next).map { it.name })
        data = Lists.carryOver(data, week, next, ::id)
        assertEquals(listOf("Mere", "Lapte"), data.items(next).map { it.name })
        assertEquals(3, data.items(week).size)
    }

    @Test
    fun suggestionsSkipWhatIsOnTheList() {
        var data = ShoppingData()
        for (name in listOf("Lapte", "Lapte bătut", "Pâine")) data = Lists.add(data, week, id(), name, "", today)
        val next = week.plusWeeks(1)
        assertEquals(3, Lists.suggestions(data, next, "").size)
        assertEquals(listOf("Lapte", "Lapte bătut"), Lists.suggestions(data, next, "lap").map { it.name }.sorted())
        assertEquals(listOf("Lapte bătut"), Lists.suggestions(data, next, "bat").map { it.name })
        data = Lists.add(data, next, id(), "Pâine", "", today)
        assertTrue(Lists.suggestions(data, next, "").none { it.name == "Pâine" })
    }

    @Test
    fun undoPutsTheItemBackInPlace() {
        var data = ShoppingData()
        for (name in listOf("A", "B", "C")) data = Lists.add(data, week, id(), name, "", today)
        val b = data.items(week)[1]
        data = Lists.delete(data, week, b.id)
        data = Lists.restore(data, week, b, 1)
        assertEquals(listOf("A", "B", "C"), data.items(week).map { it.name })
    }

    @Test
    fun pruneDropsOldAndEmptyWeeks() {
        var data = Lists.add(ShoppingData(), week.minusWeeks(30), id(), "Old", "", today)
        data = Lists.add(data, week.minusWeeks(2), id(), "Recent", "", today)
        data = Lists.setWeek(data, week.minusWeeks(1), emptyList())
        data = Lists.setWeek(data, week, emptyList())
        val pruned = Lists.prune(data, today)
        assertEquals(setOf(week.minusWeeks(2).toString(), week.toString()), pruned.weeks.keys)
    }

    @Test
    fun sharedTextGroupsBySection() {
        var data = ShoppingData()
        for (name in listOf("Mere", "2 lapte", "Pâine")) {
            val p = parseInput(name)
            data = Lists.add(data, week, id(), p.name, p.quantity, today)
        }
        val text = Lists.asText(data.items(week), "List", { it.name })
        assertEquals("List\n\n🥦 PRODUCE\n• Mere\n\n🥖 BAKERY\n• Pâine\n\n🧀 DAIRY\n• Lapte — 2", text)
    }
}
