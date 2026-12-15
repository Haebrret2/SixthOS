package com.sixthos.app.data

import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

enum class SaveStatus { CHECKING, BOTH, INTERNAL_ONLY, MIRROR_ONLY, FAILED }

/**
 * One revision per write attempt across both files. Clock changes and restoring an older
 * backup cannot reverse the local ordering. Repository serializes calls after startup.
 */
internal class LocalStateFiles(
    filesDir: File,
    private val externalDir: () -> File?,
) {
    private val primary = File(filesDir, "sixth_os_v1.json")
    private var revision = 0L
    private data class Saved(val state: AppState, val revision: Long)

    private fun mirror(): File? = runCatching { externalDir()?.let { File(it, "sixth_os_auto_backup.json") } }.getOrNull()

    private fun read(file: File, corruptName: String): Saved? {
        val saved = runCatching {
            val raw = AtomicFile(file).openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
            val obj = Repository.json.parseToJsonElement(raw).jsonObject
            val number = (obj["_localRevision"] as? JsonPrimitive)?.longOrNull
                ?.takeIf { it in 0..9_007_199_254_740_991L } ?: 0L
            Saved(Repository.decodeState(obj), number)
        }.getOrNull()
        if (saved == null && file.isFile) runCatching {
            file.copyTo(File(file.parentFile, corruptName), overwrite = true)
        }
        return saved
    }

    fun load(): AppState {
        val internal = read(primary, "state.corrupt.json")
        val external = mirror()?.let { read(it, "mirror.corrupt.json") }
        // Prefer internal storage on ties, including two legacy v3.3 files.
        val latest = if (external != null && (internal == null || external.revision > internal.revision)) external else internal
        revision = latest?.revision ?: 0L
        return latest?.state ?: AppState()
    }

    private fun write(file: File, raw: ByteArray): Boolean = runCatching {
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(raw)
            atomic.finishWrite(stream)
        } catch (failure: Throwable) {
            atomic.failWrite(stream)
            throw failure
        }
        val newFile = File(file.path + ".new")
        if (newFile.isFile) {
            // On Windows NTFS (Robolectric host) and some FUSE mounts, File.renameTo() inside
            // AtomicFile.finishWrite() refuses to replace an existing file. Complete the replace.
            Files.move(newFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        // Android may log a failed rename in finishWrite without throwing.
        check(!newFile.exists() && file.isFile && file.length() == raw.size.toLong())
    }.onFailure { Log.w("SixthOS", "Could not save ${file.name}", it) }.isSuccess

    fun save(state: AppState): SaveStatus {
        val json = Repository.json
        val fields = json.encodeToJsonElement(AppState.serializer(), state).jsonObject
        val obj = JsonObject(fields + ("_localRevision" to JsonPrimitive(++revision)))
        val raw = json.encodeToString(JsonObject.serializer(), obj).toByteArray(Charsets.UTF_8)
        val internal = write(primary, raw)
        val external = mirror()?.let { write(it, raw) } == true
        return when {
            internal && external -> SaveStatus.BOTH
            internal -> SaveStatus.INTERNAL_ONLY
            external -> SaveStatus.MIRROR_ONLY
            else -> SaveStatus.FAILED
        }
    }
}
