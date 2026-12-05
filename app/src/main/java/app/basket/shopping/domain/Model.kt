package app.basket.shopping.domain

import kotlinx.serialization.Serializable
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Store sections, in the order the list shows them (roughly the walk through a supermarket). */
@Serializable
enum class Category(val emoji: String) {
    PRODUCE("🥦"),
    BAKERY("🥖"),
    MEAT("🥩"),
    DAIRY("🧀"),
    PANTRY("🥫"),
    FROZEN("🧊"),
    SNACKS("🍫"),
    DRINKS("🥤"),
    HOUSEHOLD("🧽"),
    PERSONAL("🧴"),
    OTHER("🛒"),
}

@Serializable
data class Item(
    val id: String,
    val name: String,
    val quantity: String = "",
    val category: Category = Category.OTHER,
    val checked: Boolean = false,
    val note: String = "",
    /** Position in the week's list; a shared list is sorted by it (ties broken by id). */
    val order: Long = 0,
)

/** Something bought before: feeds the suggestions and remembers the category the user chose. */
@Serializable
data class HistoryEntry(
    val name: String,
    val category: Category,
    val count: Int = 1,
    val lastUsed: String = "",
)

@Serializable
data class ShoppingData(
    /** Key: the Monday of the week (ISO date). */
    val weeks: Map<String, List<Item>> = emptyMap(),
    /** Key: [normalize]d item name. */
    val history: Map<String, HistoryEntry> = emptyMap(),
) {
    fun items(week: LocalDate): List<Item> = weeks[week.toString()].orEmpty()
}

/** The Monday of the week that contains [date]. */
fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Lowercase, no diacritics, single spaces: "  Brânză  Telemea" -> "branza telemea". */
fun normalize(text: String): String =
    Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("\\s+"), " ")
