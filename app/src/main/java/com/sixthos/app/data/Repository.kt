package com.sixthos.app.data

import android.content.Context
import android.util.Log
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.time.NetworkClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonObject

object Repository {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        prettyPrint = false
    }

    private val prettyJson: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        prettyPrint = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
    private var lastWritten: AppState? = null // Access only under writeMutex.

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    @Volatile
    private var initialized: Boolean = false
    private var files: LocalStateFiles? = null
    private val _saveStatus = MutableStateFlow(SaveStatus.CHECKING)
    val saveStatus: StateFlow<SaveStatus> = _saveStatus.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext
            val storage = LocalStateFiles(appCtx.filesDir) { appCtx.getExternalFilesDir(null) }
            val loaded = storage.load()
            files = storage
            val rolled = StateEngine.rolloverIfNeeded(loaded, NetworkClock.today())
            _state.value = rolled
            initialized = true
            scope.launch { persistLatest() }
        }
    }

    // Jobs need not start in dispatch order. Read the latest state inside the lock
    // so an older queued write can never overwrite a newer user action or restore.
    private suspend fun persistLatest() {
        val storage = files ?: return
        writeMutex.withLock {
            val snapshot = _state.value
            if (snapshot === lastWritten) return@withLock
            val status = runCatching { storage.save(snapshot) }
                .onFailure { Log.e("SixthOS", "Progress save failed", it) }
                .getOrDefault(SaveStatus.FAILED)
            lastWritten = if (status == SaveStatus.BOTH) snapshot else null
            _saveStatus.value = status
        }
    }

    suspend fun retrySave() = withContext(Dispatchers.IO) { persistLatest() }

    /** Let a receiver finish after the latest claimed alarm or quick action reaches disk. */
    fun flushAsync(onFinished: () -> Unit) {
        scope.launch {
            try {
                persistLatest()
            } finally {
                onFinished()
            }
        }
    }

    fun update(transform: (AppState) -> AppState): AppState {
        var next: AppState
        synchronized(this) {
            val current = _state.value
            val rolled = StateEngine.rolloverIfNeeded(current, NetworkClock.today())
            next = transform(rolled)
            if (next == current) return current
            _state.value = next
        }
        scope.launch { persistLatest() }
        return next
    }

    fun replaceState(newState: AppState): AppState {
        val rolled: AppState
        synchronized(this) {
            rolled = StateEngine.rolloverIfNeeded(newState, NetworkClock.today())
            _state.value = rolled
        }
        scope.launch { persistLatest() }
        return rolled
    }

    fun encodeState(snapshot: AppState): String =
        prettyJson.encodeToString(AppState.serializer(), snapshot)

    fun decodeStateOrNull(raw: String): AppState? = runCatching {
        decodeState(json.parseToJsonElement(raw).jsonObject)
    }.getOrNull()

    internal fun decodeState(obj: JsonObject): AppState {
        // Unknown keys are allowed, but an unrelated JSON object is not a backup.
        require(obj.keys.any { it in setOf("lastActiveDate", "tasks", "curriculum", "streak", "history", "monthExams", "focusXp") })
        return json.decodeFromJsonElement(AppState.serializer(), obj)
    }

    fun flushBlocking() {
        runBlocking { persistLatest() }
    }
}
