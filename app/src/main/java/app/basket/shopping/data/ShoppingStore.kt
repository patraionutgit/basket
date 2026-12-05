package app.basket.shopping.data

import android.content.Context
import android.util.Log
import app.basket.shopping.data.RemoteList.Companion.toHistory
import app.basket.shopping.data.RemoteList.Companion.toItem
import app.basket.shopping.domain.Lists
import app.basket.shopping.domain.ShoppingData
import app.basket.shopping.domain.Sync
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID

/** The shared list this phone is in: its Firestore id and the code others join with. */
data class Sharing(val listId: String, val code: String)

/** Why creating or joining a shared list failed, for the message shown to the user. */
enum class SharingError { OFFLINE, BAD_CODE, NOT_ALLOWED, OTHER }

class SharingException(val error: SharingError, cause: Throwable? = null) : Exception(error.name, cause)

/**
 * What the screens use. Without sharing, the list lives only in [LocalStore]. In a shared
 * list, [RemoteList] is the source and the local file follows it as a copy.
 */
class ShoppingStore(context: Context) {

    private val local = LocalStore(context)
    private val prefs = context.getSharedPreferences("sharing", Context.MODE_PRIVATE)
    private val scope = MainScope()
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val auth by lazy { FirebaseAuth.getInstance() }

    private val _sharing = MutableStateFlow(savedSharing())
    val sharing: StateFlow<Sharing?> = _sharing.asStateFlow()

    private val _data = MutableStateFlow(local.data.value)
    val data: StateFlow<ShoppingData> = _data.asStateFlow()

    private val _members = MutableStateFlow(0)
    /** How many phones are in the shared list (0 when not shared). */
    val members: StateFlow<Int> = _members.asStateFlow()

    private var remote: RemoteList? = null
    private var follow: kotlinx.coroutines.Job? = null

    init {
        connect(_sharing.value)
    }

    suspend fun update(transform: (ShoppingData) -> ShoppingData) {
        val shared = remote
        if (shared != null) shared.update(transform) else local.update(transform)
    }

    /** Makes the current list shared and returns its code. Needs the internet. */
    suspend fun createShared(): String = sharingCall {
        val uid = signIn()
        val listRef = db.collection(RemoteList.LISTS).document()
        // A code that is taken cannot be written again (the rules allow only creating it).
        var code = ""
        for (attempt in 1..5) {
            val candidate = newCode()
            try {
                db.collection(RemoteList.CODES).document(candidate)
                    .set(mapOf("listId" to listRef.id, "owner" to uid)).await()
                code = candidate
                break
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED || attempt == 5) throw e
            }
        }
        listRef.set(mapOf("members" to listOf(uid), "code" to code, "createdAt" to FieldValue.serverTimestamp())).await()
        val list = RemoteList(db, listRef.id)
        list.write(db, Sync.diff(ShoppingData(), Sync.withOrders(local.data.value))).forEach { it.await() }
        save(Sharing(listRef.id, code))
        code
    }

    /** Joins the list with [code]; what this phone had is added to it. Needs the internet. */
    suspend fun join(code: String): Unit = sharingCall {
        val clean = code.trim().uppercase()
        if (clean.length != 6 || clean.any { it !in ALPHABET }) throw SharingException(SharingError.BAD_CODE)
        val uid = signIn()
        val codeDoc = db.collection(RemoteList.CODES).document(clean).get(Source.SERVER).await()
        val listId = codeDoc.getString("listId") ?: throw SharingException(SharingError.BAD_CODE)
        if (listId == _sharing.value?.listId) return@sharingCall
        val listRef = db.collection(RemoteList.LISTS).document(listId)
        listRef.update("members", FieldValue.arrayUnion(uid)).await()
        val items = listRef.collection(RemoteList.ITEMS).get(Source.SERVER).await().documents.mapNotNull { it.toItem() }
        val history = listRef.collection(RemoteList.HISTORY).get(Source.SERVER).await().documents.mapNotNull { it.toHistory() }
        val shared = Sync.assemble(items, history)
        // Leaving the current shared list first: its items come along as "mine".
        val mine = Sync.withOrders(_data.value)
        _sharing.value?.let { removeMe(it.listId) }
        val merged = Sync.merge(shared, mine)
        RemoteList(db, listId).write(db, Sync.diff(shared, merged)).forEach { it.await() }
        save(Sharing(listId, clean))
    }

    /** Stops sharing on this phone; the list stays here as it was. */
    fun leave() {
        val current = _sharing.value ?: return
        save(null)
        removeMe(current.listId)
    }

    private fun removeMe(listId: String) {
        val uid = auth.currentUser?.uid ?: return
        db.collection(RemoteList.LISTS).document(listId)
            .update("members", FieldValue.arrayRemove(uid))
            .addOnFailureListener { Log.w(TAG, "Could not leave $listId", it) }
    }

    private fun connect(sharing: Sharing?) {
        follow?.cancel()
        remote?.stop()
        remote = null
        _members.value = 0
        if (sharing == null || auth.currentUser == null) {
            if (sharing != null) save(null) // signed out (e.g. reinstalled): back to the local list
            follow = scope.launch { local.data.collect { _data.value = it } }
            return
        }
        val list = RemoteList(db, sharing.listId)
        remote = list
        list.start(onLost = { if (_sharing.value == sharing) save(null) })
        follow = scope.launch {
            launch { list.members.collect { _members.value = it } }
            var pruned = false
            list.data.collect { data ->
                if (data == null) return@collect
                _data.value = data
                local.update { data }
                if (!pruned) {
                    pruned = true
                    list.update { Lists.prune(it, LocalDate.now()) }
                }
            }
        }
    }

    private fun save(sharing: Sharing?) {
        prefs.edit().apply {
            if (sharing == null) clear() else putString(KEY_LIST, sharing.listId).putString(KEY_CODE, sharing.code)
        }.apply()
        _sharing.value = sharing
        connect(sharing)
    }

    private fun savedSharing(): Sharing? {
        val id = prefs.getString(KEY_LIST, null) ?: return null
        return Sharing(id, prefs.getString(KEY_CODE, null).orEmpty())
    }

    private suspend fun signIn(): String =
        auth.currentUser?.uid ?: auth.signInAnonymously().await().user?.uid
            ?: throw SharingException(SharingError.OTHER)

    /** Runs a call that needs the server, with a time limit, turning failures into [SharingError]s. */
    private suspend fun <T> sharingCall(block: suspend () -> T): T = try {
        withTimeout(20_000) { block() }
    } catch (e: SharingException) {
        throw e
    } catch (e: TimeoutCancellationException) {
        throw SharingException(SharingError.OFFLINE, e)
    } catch (e: FirebaseNetworkException) {
        throw SharingException(SharingError.OFFLINE, e)
    } catch (e: FirebaseFirestoreException) {
        Log.w(TAG, "Sharing failed", e)
        throw SharingException(
            when (e.code) {
                FirebaseFirestoreException.Code.UNAVAILABLE -> SharingError.OFFLINE
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> SharingError.NOT_ALLOWED
                else -> SharingError.OTHER
            },
            e,
        )
    } catch (e: Exception) {
        Log.w(TAG, "Sharing failed", e)
        // CONFIGURATION_NOT_FOUND: anonymous sign-in is not turned on in the Firebase console.
        val notSetUp = e.message.orEmpty().contains("CONFIGURATION_NOT_FOUND")
        throw SharingException(if (notSetUp) SharingError.NOT_ALLOWED else SharingError.OTHER, e)
    }

    companion object {
        private const val TAG = "ShoppingStore"
        private const val KEY_LIST = "listId"
        private const val KEY_CODE = "code"
        // No 0/O or 1/I/L: the code is read out or typed by hand.
        private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        private val random = SecureRandom()

        fun newId(): String = UUID.randomUUID().toString()
        fun newCode(): String = (1..6).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")
    }
}
