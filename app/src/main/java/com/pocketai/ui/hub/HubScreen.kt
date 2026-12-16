package com.pocketai.ui.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketai.device.DeviceProfile
import com.pocketai.device.Fit
import com.pocketai.market.DownloadProgress
import com.pocketai.market.GgufFile
import com.pocketai.market.HfModel
import com.pocketai.market.InstalledModel
import com.pocketai.ui.common.DarkCard
import com.pocketai.ui.common.HeaderChip
import com.pocketai.ui.common.HeaderIconButton
import com.pocketai.ui.common.PillRow
import com.pocketai.ui.common.ScreenHeader
import com.pocketai.ui.common.SettingRow
import com.pocketai.ui.common.Tag
import com.pocketai.ui.theme.Accent
import com.pocketai.ui.theme.AccentSoft
import com.pocketai.ui.theme.Bad
import com.pocketai.ui.theme.Card
import com.pocketai.ui.theme.CardHigh
import com.pocketai.ui.theme.Good
import com.pocketai.ui.theme.Muted
import com.pocketai.ui.theme.Warn
import com.pocketai.ui.theme.WarnBg
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HubScreen(modifier: Modifier, bottomPad: PaddingValues, onChatWith: (String) -> Unit, vm: HubViewModel = viewModel()) {
    val tab by vm.tab.collectAsState()
    val query by vm.query.collectAsState()
    val lists by vm.lists.collectAsState()
    val installed by vm.installed.collectAsState()
    val progress by vm.progress.collectAsState()
    val detail by vm.detail.collectAsState()
    val dlError by vm.downloadError.collectAsState()
    val bookmarks by vm.settings.bookmarks.state.collectAsState()
    val resolving by vm.resolving.collectAsState()
    var showDownloads by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var showDevice by remember { mutableStateOf(false) }
    val d = vm.device

    Column(modifier.fillMaxSize()) {
        ScreenHeader("Hub") {
            HeaderChip("${gb(d.maxModelBytes)} AI", Icons.Outlined.Memory) { showDevice = true }
            Box {
                HeaderIconButton(Icons.Outlined.Download, "Downloads") { showDownloads = true }
                if (progress.isNotEmpty()) Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(Good).align(Alignment.TopEnd))
            }
        }
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query, onValueChange = vm::setQuery, singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null, tint = Muted) },
                placeholder = { Text("Search thousands of models…", color = Muted) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = Card, focusedContainerColor = Card,
                    unfocusedBorderColor = Color.Transparent, focusedBorderColor = Accent,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            HeaderIconButton(Icons.Outlined.Tune, "Filters") { showFilters = true }
        }
        PillRow(HubTab.entries, tab, { it.title }, vm::selectTab)

        val models: List<HfModel>? = when (tab) {
            HubTab.RECOMMENDED -> vm.recommended()
            HubTab.BOOKMARKED -> vm.bookmarked(bookmarks)
            else -> (lists[tab] ?: ListState(loading = true)).let { s ->
                when {
                    s.loading -> { Centered { CircularProgressIndicator() }; null }
                    s.error != null -> {
                        Centered {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(s.error.orEmpty(), color = Muted)
                                TextButton(onClick = { vm.load(tab) }) { Text("Retry") }
                            }
                        }
                        null
                    }
                    else -> s.items
                }
            }
        }
        if (models != null) LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = bottomPad.calculateBottomPadding() + 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (models.isEmpty()) item {
                Text(
                    if (tab == HubTab.BOOKMARKED) "No bookmarks yet. Tap the bookmark icon on a model." else "No matching models.",
                    color = Muted, modifier = Modifier.padding(24.dp),
                )
            }
            items(models, key = { it.id }) { m ->
                val inst = installed.filter { it.repo == m.id }
                ModelCard(
                    m, d,
                    bookmarked = m.id in bookmarks,
                    installed = inst.any { it.done },
                    downloading = inst.firstOrNull { !it.done }?.let { progress[it.key]?.fraction ?: 0f },
                    resolving = m.id in resolving,
                    onOpen = { vm.openDetail(m) },
                    onBookmark = { vm.toggleBookmark(m.id) },
                    onDownload = { vm.quickDownload(m) },
                    onChat = { inst.firstOrNull { it.done }?.let { onChatWith(it.key) } },
                )
            }
        }
    }

    detail?.let { det ->
        ModalBottomSheet(onDismissRequest = vm::closeDetail, containerColor = Card) {
            DetailSheet(det, d, installed, progress, onDownload = { vm.download(det.model.id, it) })
        }
    }
    if (showDownloads) ModalBottomSheet(onDismissRequest = { showDownloads = false }, containerColor = Card) {
        DownloadsSheet(installed, progress, onChat = { showDownloads = false; onChatWith(it) }, onDelete = vm::delete)
    }
    if (showFilters) ModalBottomSheet(onDismissRequest = { showFilters = false }, containerColor = Card) {
        val hide by vm.settings.hideTooHeavy.state.collectAsState()
        val source by vm.settings.downloadSource.state.collectAsState()
        Column(Modifier.padding(bottom = 32.dp)) {
            Text("Filters", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(16.dp))
            SettingRow(Icons.Outlined.Memory, "Only models my phone can run", "Hide models bigger than ${gb(d.maxModelBytes)}") {
                Switch(hide, { vm.settings.hideTooHeavy.set(it); vm.reloadLive() })
            }
            SettingRow(Icons.Outlined.Download, "Download source", source, onClick = {
                vm.settings.downloadSource.set(if (source == "huggingface.co") "hf-mirror.com" else "huggingface.co")
                vm.reloadLive()
            }) { Text("Switch", color = Accent) }
        }
    }
    if (showDevice) AlertDialog(
        onDismissRequest = { showDevice = false }, containerColor = Card,
        confirmButton = { TextButton(onClick = { showDevice = false }) { Text("OK") } },
        title = { Text("${d.tierName} phone") },
        text = {
            Text(
                "${d.chip}\n" + String.format(Locale.US, "%.1f GB RAM · %d cores · %.1f GHz", d.ramGB, d.cores, d.maxFreqGHz) +
                    (if (d.hasDotProd) " · dotprod" else "") + (if (d.hasI8mm) " · i8mm" else "") +
                    "\n\nModels up to ${gb(d.maxModelBytes)} fit in memory next to Android. Context window: ${d.contextTokens} tokens.",
            )
        },
    )
    dlError?.let {
        AlertDialog(
            onDismissRequest = vm::clearDownloadError, containerColor = Card,
            confirmButton = { TextButton(onClick = vm::clearDownloadError) { Text("OK") } },
            title = { Text("Download failed") }, text = { Text(it) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCard(
    m: HfModel,
    d: DeviceProfile,
    bookmarked: Boolean,
    installed: Boolean,
    downloading: Float?,
    resolving: Boolean,
    onOpen: () -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onChat: () -> Unit,
) {
    val size = m.estimatedBytes
    val ram = m.estimatedRamBytes
    DarkCard(onClick = onOpen) {
        Column(Modifier.padding(14.dp)) {
            Text(m.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("By: ${m.author}", color = AccentSoft, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text((m.pipeline ?: "text-generation").replace('-', ' ').uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    color = if (m.pipeline?.contains("image") == true) AccentSoft else Color.White, letterSpacing = 0.6.sp)
            }
            val meta = listOfNotNull(
                m.downloads.takeIf { it > 0 }?.let { "↓ ${compact(it)}" },
                m.likes.takeIf { it > 0 }?.let { "♥ ${compact(it)}" },
                m.createdAt,
            ).joinToString(" • ")
            if (meta.isNotEmpty()) Text(meta, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            m.blurb?.let { Text(it, fontSize = 13.sp, color = Color(0xFFD0D0D0), modifier = Modifier.padding(top = 6.dp)) }
            val tags = listOf("llama.cpp", "gguf") + m.tags.filter { it != "llama.cpp" }
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.take(6).forEach { Tag(it) }
            }
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF0B0B0B))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Stat("Size", size?.let { "~" + gb(it) } ?: "?")
                Spacer(Modifier.width(22.dp))
                Stat("RAM Est.", ram?.let { "~" + gb(it) } ?: "?", color = when (size?.let(d::fit)) {
                    Fit.GREAT -> Good; Fit.OK -> Warn; Fit.TOO_BIG -> Bad; null -> Color.White
                })
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onBookmark) {
                    Icon(if (bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, "Bookmark", tint = Accent)
                }
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (installed) Good else Accent),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        installed -> IconButton(onClick = onChat) { Icon(Icons.AutoMirrored.Outlined.Chat, "Chat", tint = Color.White) }
                        downloading != null -> CircularProgressIndicator(progress = { downloading }, Modifier.size(24.dp), color = Color.White, strokeWidth = 3.dp)
                        resolving -> CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        else -> IconButton(onClick = onDownload) { Icon(Icons.Outlined.Download, "Download best file", tint = Color.White) }
                    }
                }
            }
            val fit = size?.let(d::fit)
            if (!installed && (fit == Fit.OK || fit == Fit.TOO_BIG) && ram != null) {
                val heavy = fit == Fit.TOO_BIG
                Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (heavy) Bad.copy(alpha = .15f) else WarnBg).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.WarningAmber, null, Modifier.size(16.dp), tint = if (heavy) Bad else Warn)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        (if (heavy) "Too heavy — your device has " else "May run slowly — your device has ") +
                            "${Math.round(d.ramGB)} GB, model needs ~${gb(ram)}",
                        color = if (heavy) Bad else Warn, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color = Color.White) = Column {
    Text(label, fontSize = 10.sp, color = Muted)
    Text(value, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = color)
}

@Composable
private fun DetailSheet(
    d: Detail,
    device: DeviceProfile,
    installed: List<InstalledModel>,
    progress: Map<String, DownloadProgress>,
    onDownload: (GgufFile) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(d.model.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(d.model.id, fontSize = 12.sp, color = AccentSoft)
            d.model.blurb?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }
            Text(
                "Pick a file. Q3/Q4 are smaller and faster; Q6/Q8 are a bit smarter but heavier.",
                fontSize = 12.sp, color = Muted, modifier = Modifier.padding(vertical = 10.dp),
            )
        }
        when {
            d.loading -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            d.error != null -> item { Text(d.error.orEmpty(), color = Bad) }
        }
        items(d.files, key = { it.path }) { f ->
            val key = "${d.model.id}/${f.path}"
            val inst = installed.firstOrNull { it.key == key }
            val fit = device.fit(f.size)
            val best = f == d.best
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (best) Color(0xFF0E2A52) else CardHigh).padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.quant + if (best) "  ★ Best for your phone" else "", fontWeight = FontWeight.SemiBold)
                        Text("${gb(f.size)} · ${f.fileName}", fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(fit.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            color = when (fit) { Fit.GREAT -> Good; Fit.OK -> Warn; Fit.TOO_BIG -> Bad })
                    }
                    when {
                        inst?.done == true -> Icon(Icons.Outlined.Check, "Installed", tint = Good)
                        inst != null -> Text("${((progress[key]?.fraction ?: 0f) * 100).toInt()}%", color = Accent)
                        fit == Fit.TOO_BIG -> OutlinedButton(onClick = { onDownload(f) }) { Text("Anyway") }
                        else -> FilledTonalButton(onClick = { onDownload(f) }) { Text("Get") }
                    }
                }
                if (inst != null && !inst.done) LinearProgressIndicator(
                    progress = { progress[key]?.fraction ?: 0f }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun DownloadsSheet(
    items: List<InstalledModel>,
    progress: Map<String, DownloadProgress>,
    onChat: (String) -> Unit,
    onDelete: (InstalledModel) -> Unit,
) {
    var confirm by remember { mutableStateOf<InstalledModel?>(null) }
    Column(Modifier.padding(bottom = 32.dp)) {
        Text("My models", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(16.dp))
        if (items.isEmpty()) Text("No models downloaded.", color = Muted, modifier = Modifier.padding(16.dp))
        items.forEach { m ->
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val p = progress[m.key]
                        Text(
                            if (m.done) gb(m.sizeBytes) else "Downloading ${gb(p?.bytes ?: 0)} of ${gb(p?.total ?: m.sizeBytes)}",
                            fontSize = 12.sp, color = Muted,
                        )
                    }
                    if (m.done) IconButton(onClick = { onChat(m.key) }) { Icon(Icons.AutoMirrored.Outlined.Chat, "Chat", tint = Accent) }
                    IconButton(onClick = { confirm = m }) { Icon(if (m.done) Icons.Outlined.Delete else Icons.Outlined.Close, "Remove") }
                }
                if (!m.done) LinearProgressIndicator(progress = { progress[m.key]?.fraction ?: 0f }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    confirm?.let { m ->
        AlertDialog(
            onDismissRequest = { confirm = null }, containerColor = Card,
            title = { Text(if (m.done) "Delete model?" else "Cancel download?") },
            text = { Text("${m.displayName} will be removed from your phone.") },
            confirmButton = { Button(onClick = { onDelete(m); confirm = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Keep") } },
        )
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) =
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { content() }

fun gb(bytes: Long): String =
    if (bytes >= 1e9) String.format(Locale.US, "%.1f GB", bytes / 1e9) else String.format(Locale.US, "%.0f MB", bytes / 1e6)

private fun compact(n: Long) = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1e6)
    n >= 1_000 -> String.format(Locale.US, "%.1fk", n / 1e3)
    else -> n.toString()
}
