package com.sixthos.app.data

import android.content.Context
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
            scope.launch { persist(rolled) }
        }
    }

    private fun loadFromDisk(): AppState {
        val file = stateFile
        if (file != null && file.exists()) {
            val decoded = runCatching {
                val raw = file.readText(Charsets.UTF_8)
                if (raw.isBlank()) null else json.decodeFromString(AppState.serializer(), raw)
            }.getOrNull()
            if (decoded != null) return decoded
            runCatching { corruptFile?.let { backup -> file.copyTo(backup, overwrite = true) } }
        }
        // Fallback: auto-restore from external progress mirror if internal file was absent
        val mirror = externalMirrorFile
        if (mirror != null && mirror.exists()) {
            val restored = runCatching {
                val raw = mirror.readText(Charsets.UTF_8)
                if (raw.isBlank()) null else json.decodeFromString(AppState.serializer(), raw)
            }.getOrNull()
            if (restored != null) return restored
        }
        return AppState()
    }

    private suspend fun persist(snapshot: AppState) {
        val file = stateFile ?: return
        writeMutex.withLock {
            runCatching {
                val encoded = json.encodeToString(AppState.serializer(), snapshot)
                val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                tmp.writeText(encoded, Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    file.writeText(encoded, Charsets.UTF_8)
                    tmp.delete()
                }
            }
            // Also keep an ADB-readable external progress mirror for zero-loss updates
            runCatching {
                val mirror = externalMirrorFile ?: return@runCatching
                mirror.parentFile?.mkdirs()
                mirror.writeText(prettyJson.encodeToString(AppState.serializer(), snapshot), Charsets.UTF_8)
            }
        }
    }

    fun update(transform: (AppState) -> AppState): AppState {
        var next: AppState
        synchronized(this) {
            val current = _state.value
            val rolled = StateEngine.rolloverIfNeeded(current, NetworkClock.today())
            next = transform(rolled)
            _state.value = next
        }
        val snapshot = next
        scope.launch { persist(snapshot) }
        return snapshot
    }

    fun replaceState(newState: AppState): AppState {
        val rolled: AppState
        synchronized(this) {
            rolled = StateEngine.rolloverIfNeeded(newState, NetworkClock.today())
            _state.value = rolled
        }
        scope.launch { persist(rolled) }
        return rolled
    }

    fun encodeState(snapshot: AppState): String =
        prettyJson.encodeToString(AppState.serializer(), snapshot)

    fun decodeStateOrNull(raw: String): AppState? = runCatching {
        json.decodeFromString(AppState.serializer(), raw)
    }.getOrNull()

    fun flushBlocking() {
        val snapshot = _state.value
        runBlocking { persist(snapshot) }
    }
}
