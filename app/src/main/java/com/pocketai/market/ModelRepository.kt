package com.pocketai.market

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class InstalledModel(
    val repo: String,
    val file: String,
    val sizeBytes: Long,
    val downloadId: Long,
    val done: Boolean,
) {
    val key: String get() = "$repo/$file"
    val displayName: String get() = file.substringAfterLast('/').removeSuffix(".gguf")
}

data class DownloadProgress(val bytes: Long, val total: Long) {
    val fraction: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else 0f
}

/** Downloaded GGUF files. Downloads run in Android's DownloadManager, so they survive the app closing. */
class ModelRepository(private val context: Context) {
    private val dir = File(context.getExternalFilesDir(null), "models").apply { mkdirs() }
    private val metaFile = File(context.filesDir, "models.json")
    private val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    private val _models = MutableStateFlow(readMeta())
    val models: StateFlow<List<InstalledModel>> = _models

    private val _progress = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val progress: StateFlow<Map<String, DownloadProgress>> = _progress

    private val _errors = MutableStateFlow<String?>(null)
    val errors: StateFlow<String?> = _errors
    fun clearError() { _errors.value = null }

    fun fileOf(m: InstalledModel) = File(dir, localName(m.repo, m.file))

    fun find(key: String?) = _models.value.firstOrNull { it.key == key }

    fun download(repo: String, f: GgufFile) {
        if (find("$repo/${f.path}") != null) return
        val name = localName(repo, f.path)
        val req = DownloadManager.Request(Uri.parse(HuggingFace.downloadUrl(repo, f.path)))
            .setTitle(f.fileName)
            .setDescription("Pocket AI model download")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, "models", name)
            .addRequestHeader("User-Agent", "PocketAI-Android")
            .setAllowedOverMetered(true)
        val id = dm.enqueue(req)
        update(_models.value + InstalledModel(repo, f.path, f.size, id, done = false))
    }

    fun delete(m: InstalledModel) {
        if (!m.done) dm.remove(m.downloadId)
        fileOf(m).delete()
        update(_models.value.filterNot { it.key == m.key })
        _progress.value = _progress.value - m.key
    }

    /** Runs for the app's lifetime; polls DownloadManager while something is downloading. */
    suspend fun watchDownloads() {
        while (true) {
            val active = _models.value.filter { !it.done }
            if (active.isNotEmpty()) poll(active)
            delay(700)
        }
    }

    private fun poll(active: List<InstalledModel>) {
        val prog = _progress.value.toMutableMap()
        var list = _models.value
        for (m in active) {
            val c = dm.query(DownloadManager.Query().setFilterById(m.downloadId))
            c.use {
                if (!it.moveToFirst()) {
                    list = list.filterNot { x -> x.key == m.key }
                    prog.remove(m.key)
                    return@use
                }
                val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val got = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        list = list.map { x -> if (x.key == m.key) x.copy(done = true, sizeBytes = fileOf(x).length()) else x }
                        prog.remove(m.key)
                    }
                    DownloadManager.STATUS_FAILED -> {
                        val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                        _errors.value = "Download of ${m.displayName} failed" +
                            if (reason == 401 || reason == 403) " (this model needs a Hugging Face login)." else " (code $reason)."
                        dm.remove(m.downloadId)
                        fileOf(m).delete()
                        list = list.filterNot { x -> x.key == m.key }
                        prog.remove(m.key)
                    }
                    else -> prog[m.key] = DownloadProgress(got, if (total > 0) total else m.sizeBytes)
                }
            }
        }
        _progress.value = prog
        if (list != _models.value) update(list)
    }

    private fun localName(repo: String, path: String) =
        (repo + "__" + path).replace(Regex("[^A-Za-z0-9._-]"), "_")

    @Synchronized
    private fun update(list: List<InstalledModel>) {
        _models.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("repo", it.repo).put("file", it.file).put("size", it.sizeBytes)
                    .put("id", it.downloadId).put("done", it.done)
            )
        }
        metaFile.writeText(arr.toString())
    }

    private fun readMeta(): List<InstalledModel> = runCatching {
        val arr = JSONArray(metaFile.readText())
        (0 until arr.length()).map { arr.getJSONObject(it) }.map {
            InstalledModel(it.getString("repo"), it.getString("file"), it.getLong("size"), it.getLong("id"), it.getBoolean("done"))
        }
    }.getOrDefault(emptyList())
}
