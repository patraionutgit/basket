package app.basket.shopping.data

import android.util.Log
import app.basket.shopping.domain.Category
import app.basket.shopping.domain.HistoryEntry
import app.basket.shopping.domain.Item
import app.basket.shopping.domain.ShoppingData
import app.basket.shopping.domain.Sync
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.WriteBatch
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One shared list in Firestore:
 * - `lists/{id}`: members (user ids) and the join code;
 * - `lists/{id}/items/{itemId}`: one document per item, with its week;
 * - `lists/{id}/history/{key}`: what was bought before, for the suggestions.
 *
 * Listeners and [update] run on the main thread. Writes are not awaited: Firestore applies
 * them to its local cache at once (the listeners see them) and sends them when online.
 */
class RemoteList(db: FirebaseFirestore, val listId: String) {

    private val listRef: DocumentReference = db.collection(LISTS).document(listId)
    private val itemsRef = listRef.collection(ITEMS)
    private val historyRef = listRef.collection(HISTORY)

    private val _data = MutableStateFlow<ShoppingData?>(null)
    /** Null until both collections were read once (from the cache or the server). */
    val data: StateFlow<ShoppingData?> = _data.asStateFlow()

    private val _members = MutableStateFlow(0)
    val members: StateFlow<Int> = _members.asStateFlow()

    private var items: List<Pair<String, Item>>? = null
    private var history: List<HistoryEntry>? = null
    private val registrations = mutableListOf<ListenerRegistration>()

    /** [onLost] is called when this phone may no longer read the list (it was removed from it). */
    fun start(onLost: () -> Unit) {
        fun failed(e: FirebaseFirestoreException) {
            Log.w(TAG, "Listener failed", e)
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) onLost()
        }
        registrations += listRef.addSnapshotListener { snap, e ->
            if (e != null) return@addSnapshotListener failed(e)
            _members.value = (snap?.get("members") as? List<*>)?.size ?: 0
        }
        registrations += itemsRef.addSnapshotListener { snap, e ->
            if (e != null) return@addSnapshotListener failed(e)
            items = snap?.documents?.mapNotNull { it.toItem() }.orEmpty()
            publish()
        }
        registrations += historyRef.addSnapshotListener { snap, e ->
            if (e != null) return@addSnapshotListener failed(e)
            history = snap?.documents?.mapNotNull { it.toHistory() }.orEmpty()
            publish()
        }
    }

    fun stop() {
        registrations.forEach { it.remove() }
        registrations.clear()
    }

    private fun publish() {
        val i = items ?: return
        val h = history ?: return
        _data.value = Sync.assemble(i, h)
    }

    /** Applies a change to the shared list; ignored until the list has been read once. */
    fun update(transform: (ShoppingData) -> ShoppingData) {
        val old = _data.value ?: return
        val new = transform(old)
        val changes = Sync.diff(old, new)
        if (changes.isEmpty()) return
        _data.value = new
        write(listRef.firestore, changes).forEach { task ->
            task.addOnFailureListener { Log.w(TAG, "Write failed", it) }
        }
    }

    /** Writes [changes] in batches (Firestore takes at most 500 writes per batch). */
    fun write(db: FirebaseFirestore, changes: Sync.Changes): List<Task<Void>> {
        val ops = buildList<(WriteBatch) -> Unit> {
            for ((week, item) in changes.itemsSet) add { it.set(itemsRef.document(item.id), item.toMap(week)) }
            for (id in changes.itemsDeleted) add { it.delete(itemsRef.document(id)) }
            for ((key, entry) in changes.historySet) add { it.set(historyRef.document(historyId(key)), entry.toMap()) }
            for (key in changes.historyDeleted) add { it.delete(historyRef.document(historyId(key))) }
        }
        return ops.chunked(400).map { chunk ->
            val batch = db.batch()
            chunk.forEach { op -> op(batch) }
            batch.commit()
        }
    }

    companion object {
        const val LISTS = "lists"
        const val CODES = "codes"
        const val ITEMS = "items"
        const val HISTORY = "history"
        private const val TAG = "RemoteList"

        /** Document ids may not contain "/" (and "." or ".." alone): prefix and replace. */
        fun historyId(key: String) = "h_" + key.replace('/', '_')

        private fun Item.toMap(week: String) = mapOf(
            "week" to week,
            "name" to name,
            "quantity" to quantity,
            "category" to category.name,
            "checked" to checked,
            "note" to note,
            "order" to order,
        )

        private fun HistoryEntry.toMap() = mapOf(
            "name" to name,
            "category" to category.name,
            "count" to count,
            "lastUsed" to lastUsed,
        )

        private fun category(value: String?) = Category.entries.firstOrNull { it.name == value } ?: Category.OTHER

        fun DocumentSnapshot.toItem(): Pair<String, Item>? {
            val week = getString("week") ?: return null
            val name = getString("name") ?: return null
            return week to Item(
                id = id,
                name = name,
                quantity = getString("quantity").orEmpty(),
                category = category(getString("category")),
                checked = getBoolean("checked") ?: false,
                note = getString("note").orEmpty(),
                order = getLong("order") ?: 0,
            )
        }

        fun DocumentSnapshot.toHistory(): HistoryEntry? {
            val name = getString("name") ?: return null
            return HistoryEntry(
                name = name,
                category = category(getString("category")),
                count = getLong("count")?.toInt() ?: 1,
                lastUsed = getString("lastUsed").orEmpty(),
            )
        }
    }
}
