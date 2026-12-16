package com.pocketai.ui.hub

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketai.PocketApp
import com.pocketai.device.Fit
import com.pocketai.market.GgufFile
import com.pocketai.market.HfModel
import com.pocketai.market.HuggingFace
import com.pocketai.market.InstalledModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class HubTab(val title: String, val sort: HuggingFace.Sort?) {
    RECOMMENDED("Recommended", null),
    NEWEST("Newest", HuggingFace.Sort.NEWEST),
    POPULAR("Popular", HuggingFace.Sort.POPULAR),
    TRENDING("Trending", HuggingFace.Sort.TRENDING),
    BOOKMARKED("Bookmarked", null),
}

data class ListState(val loading: Boolean = false, val items: List<HfModel> = emptyList(), val error: String? = null)

data class Detail(
    val model: HfModel,
    val loading: Boolean = true,
    val files: List<GgufFile> = emptyList(),
    val best: GgufFile? = null,
    val error: String? = null,
)

class HubViewModel(app: Application) : AndroidViewModel(app) {
    private val pocket = app as PocketApp
    val device = pocket.device
    val settings = pocket.settings
    val installed: StateFlow<List<InstalledModel>> = pocket.models.models
    val progress = pocket.models.progress
    val downloadError = pocket.models.errors

    val tab = MutableStateFlow(HubTab.RECOMMENDED)
    val query = MutableStateFlow("")

    private val _lists = MutableStateFlow<Map<HubTab, ListState>>(emptyMap())
    val lists: StateFlow<Map<HubTab, ListState>> = _lists

    private val _detail = MutableStateFlow<Detail?>(null)
    val detail: StateFlow<Detail?> = _detail

    /** Repos whose file list is being fetched for a one-tap download. */
    val resolving = MutableStateFlow<Set<String>>(emptySet())

    /** Every model seen in any list, so Bookmarked can show full cards. */
    private val seen = HuggingFace.curated.associateBy { it.id }.toMutableMap()
    private var searchJob: Job? = null

    fun recommended(): List<HfModel> {
        val q = query.value.trim()
        return HuggingFace.curated
            .filter { device.fit(it.estimatedBytes ?: Long.MAX_VALUE) != Fit.TOO_BIG }
            .filter { q.isEmpty() || it.id.contains(q, true) }
            .sortedByDescending { it.paramsB }
    }

    fun bookmarked(bookmarks: Set<String>): List<HfModel> = bookmarks.sorted().map { seen[it] ?: HfModel(it) }

    fun selectTab(t: HubTab) {
        tab.value = t
        if (t.sort != null && _lists.value[t]?.items.isNullOrEmpty()) load(t)
    }

    fun setQuery(q: String) {
        query.value = q
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(450)
            reloadLive()
        }
    }

    /** Drops cached live lists and reloads the visible one (after search or filter changes). */
    fun reloadLive() {
        _lists.value = emptyMap()
        tab.value.takeIf { it.sort != null }?.let(::load)
    }

    fun load(t: HubTab) {
        val sort = t.sort ?: return
        _lists.value = _lists.value + (t to ListState(loading = true))
        viewModelScope.launch {
            val s = runCatching {
                HuggingFace.list(sort, query.value, device, includeTooHeavy = !settings.hideTooHeavy.value)
            }.fold(
                { list -> list.forEach { seen[it.id] = it }; ListState(items = list) },
                { ListState(error = "Could not reach ${HuggingFace.host}. Check your internet connection.") },
            )
            _lists.value = _lists.value + (t to s)
        }
    }

    fun openDetail(m: HfModel) {
        _detail.value = Detail(m)
        viewModelScope.launch {
            _detail.value = runCatching { HuggingFace.files(m.id) }.fold(
                { files ->
                    Detail(
                        m, loading = false, files = files, best = HuggingFace.pickDefault(files, device),
                        error = if (files.isEmpty()) "No single-file GGUF models in this repository." else null,
                    )
                },
                { Detail(m, loading = false, error = "Could not load the file list.") },
            )
        }
    }

    fun closeDetail() {
        _detail.value = null
    }

    /** Blue download button on a card: fetch the file list, take the best file for this phone, download it. */
    fun quickDownload(m: HfModel) {
        if (m.id in resolving.value) return
        resolving.value = resolving.value + m.id
        viewModelScope.launch {
            val best = runCatching { HuggingFace.pickDefault(HuggingFace.files(m.id), device) }.getOrNull()
            resolving.value = resolving.value - m.id
            if (best != null) pocket.models.download(m.id, best) else openDetail(m)
        }
    }

    fun download(repo: String, f: GgufFile) = pocket.models.download(repo, f)
    fun delete(m: InstalledModel) = pocket.models.delete(m)
    fun clearDownloadError() = pocket.models.clearError()
    fun toggleBookmark(id: String) = settings.toggleBookmark(id)
}
