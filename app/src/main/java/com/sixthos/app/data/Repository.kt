package com.sixthos.app.data

import android.content.Context
import android.util.AtomicFile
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File

object Repository {
    private const val FILE_NAME = "sixth_os_v1.json"
    private const val AUTO_MIRROR_NAME = "sixth_os_auto_backup.json"
    private const val CORRUPT_BACKUP = "state.corrupt.json"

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
    private var stateFile: File? = null
    private var externalMirrorFile: File? = null
    private var corruptFile: File? = null

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext
            stateFile = File(appCtx.filesDir, FILE_NAME)
            externalMirrorFile = appCtx.getExternalFilesDir(null)?.let { File(it, AUTO_MIRROR_NAME) }
            corruptFile = File(appCtx.filesDir, CORRUPT_BACKUP)
            val loaded = loadFromDisk()
            val rolled = StateEngine.rolloverIfNeeded(loaded, NetworkClock.today())
            _state.value = rolled
            initialized = true
            scope.launch { persistLatest() }
        }
    }

    private fun read(file: File): AppState? = runCatching {
        val raw = AtomicFile(file).openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
        decodeStateOrNull(raw)
    }.getOrNull()

    private fun loadFromDisk(): AppState {
        stateFile?.let { file ->
            read(file)?.let { return it }
            if (file.exists()) runCatching { corruptFile?.let { file.copyTo(it, overwrite = true) } }
        }
        externalMirrorFile?.let { mirror ->
            read(mirror)?.let { return it }
            if (mirror.exists()) runCatching {
                mirror.copyTo(File(mirror.parentFile, "mirror.corrupt.json"), overwrite = true)
            }
        }
        return AppState()
    }

    private fun write(file: File, raw: String) {
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(raw.toByteArray(Charsets.UTF_8))
            atomic.finishWrite(stream)
        } catch (failure: Throwable) {
            atomic.failWrite(stream)
            throw failure
        }
    }

    // Jobs need not start in dispatch order. Read the latest state inside the lock
    // so an older queued write can never overwrite a newer user action or restore.
    private suspend fun persistLatest() {
        val file = stateFile ?: return
        writeMutex.withLock {
            val snapshot = _state.value
            if (snapshot === lastWritten) return@withLock
            val primaryOk = runCatching { write(file, json.encodeToString(AppState.serializer(), snapshot)) }
                .onFailure { Log.e("SixthOS", "Internal save failed", it) }
                .isSuccess
            val mirrorOk = externalMirrorFile?.let { mirror ->
                runCatching { write(mirror, encodeState(snapshot)) }
                    .onFailure { Log.w("SixthOS", "Progress mirror unavailable", it) }
                    .isSuccess
            } ?: true
            lastWritten = if (primaryOk && mirrorOk) snapshot else null
        }
    }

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
        val obj = json.parseToJsonElement(raw).jsonObject
        // Unknown keys are allowed, but an unrelated JSON object is not a backup.
        require(obj.keys.any { it in setOf("lastActiveDate", "tasks", "curriculum", "streak", "history", "monthExams", "focusXp") })
        json.decodeFromJsonElement(AppState.serializer(), obj)
    }.getOrNull()

    fun flushBlocking() {
        runBlocking { persistLatest() }
    }
}
