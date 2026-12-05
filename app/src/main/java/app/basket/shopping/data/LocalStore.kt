package app.basket.shopping.data

import android.content.Context
import android.util.AtomicFile
import app.basket.shopping.domain.Lists
import app.basket.shopping.domain.ShoppingData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

/**
 * The list on this phone: one small JSON file, kept in memory as a [StateFlow]. While the list
 * is shared it is a copy of the shared one, so the app opens instantly and keeps it after leaving.
 * Every change goes through [update]: serialized by a mutex and written atomically.
 */
class LocalStore(context: Context) {

    private val file = AtomicFile(File(context.filesDir, "shopping.json"))
    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _data = MutableStateFlow(Lists.prune(read(), LocalDate.now()))
    val data: StateFlow<ShoppingData> = _data.asStateFlow()

    private fun read(): ShoppingData = try {
        json.decodeFromString(ShoppingData.serializer(), file.readFully().decodeToString())
    } catch (_: Exception) {
        ShoppingData()
    }

    suspend fun update(transform: (ShoppingData) -> ShoppingData) = mutex.withLock {
        val old = _data.value
        val new = transform(old)
        if (new == old) return@withLock
        _data.value = new
        withContext(Dispatchers.IO) {
            val out = file.startWrite()
            try {
                out.write(json.encodeToString(ShoppingData.serializer(), new).encodeToByteArray())
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
                throw e
            }
        }
    }

}
