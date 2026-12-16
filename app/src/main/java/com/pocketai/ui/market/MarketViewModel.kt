package com.pocketai.ui.market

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

enum class MarketTab(val title: String) { FOR_YOU("For you"), TRENDING("Trending"), POPULAR("Popular"), INSTALLED("Installed") }

data class ListState(val loading: Boolean = false, val items: List<HfModel> = emptyList(), val error: String? = null)

data class Detail(
    val model: HfModel,
    val loading: Boolean = true,
    val files: List<GgufFile> = emptyList(),
    val best: GgufFile? = null,
    val error: String? = null,
)

class MarketViewModel(app: Application) : AndroidViewModel(app) {
    private val pocket = app as PocketApp
    val device = pocket.device
    val installed: StateFlow<List<InstalledModel>> = pocket.models.models
    val progress = pocket.models.progress
    val downloadError = pocket.models.errors

    val tab = MutableStateFlow(MarketTab.FOR_YOU)
    val query = MutableStateFlow("")

    private val _lists = MutableStateFlow<Map<MarketTab, ListState>>(emptyMap())
    val lists: StateFlow<Map<MarketTab, ListState>> = _lists

    private val _detail = MutableStateFlow<Detail?>(null)
    val detail: StateFlow<Detail?> = _detail

    private var searchJob: Job? = null

    /** Curated models that fit this phone, biggest (smartest) first. */
    fun forYou(): List<HfModel> {
        val q = query.value.trim()
        return HuggingFace.curated
            .filter { device.fit(it.estimatedBytes ?: Long.MAX_VALUE) != Fit.TOO_BIG }
            .filter { q.isEmpty() || it.id.contains(q, true) }
            .sortedByDescending { it.paramsB }
    }

    fun selectTab(t: MarketTab) {
        tab.value = t
        if (t == MarketTab.TRENDING || t == MarketTab.POPULAR) {
            if (_lists.value[t]?.items.isNullOrEmpty()) load(t)
        }
    }

    fun setQuery(q: String) {
        query.value = q
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(450)
            listOf(MarketTab.TRENDING, MarketTab.POPULAR).forEach { t ->
                if (tab.value == t) load(t) else _lists.value = _lists.value - t
            }
        }
    }

    fun load(t: MarketTab) {
        val sort = if (t == MarketTab.TRENDING) HuggingFace.Sort.TRENDING else HuggingFace.Sort.POPULAR
        _lists.value = _lists.value + (t to ListState(loading = true))
        viewModelScope.launch {
            val s = runCatching { HuggingFace.list(sort, query.value, device) }.fold(
                { ListState(items = it) },
                { ListState(error = "Could not reach Hugging Face. Check your internet connection.") },
            )
            _lists.value = _lists.value + (t to s)
        }
    }

    fun openDetail(m: HfModel) {
        _detail.value = Detail(m)
        viewModelScope.launch {
            _detail.value = runCatching { HuggingFace.files(m.id) }.fold(
                { files ->
                    Detail(m, loading = false, files = files, best = HuggingFace.pickDefault(files, device),
                        error = if (files.isEmpty()) "No single-file GGUF models in this repository." else null)
                },
                { Detail(m, loading = false, error = "Could not load the file list.") },
            )
        }
    }

    fun closeDetail() {
        _detail.value = null
    }

    fun download(repo: String, f: GgufFile) = pocket.models.download(repo, f)
    fun delete(m: InstalledModel) = pocket.models.delete(m)
    fun clearDownloadError() = pocket.models.clearError()
}
