package com.pocketai.ui.market

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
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
import com.pocketai.ui.theme.Bad
import com.pocketai.ui.theme.Good
import com.pocketai.ui.theme.Muted
import com.pocketai.ui.theme.Warn
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketScreen(modifier: Modifier, onChatWith: (String) -> Unit, vm: MarketViewModel = viewModel()) {
    val tab by vm.tab.collectAsState()
    val query by vm.query.collectAsState()
    val lists by vm.lists.collectAsState()
    val installed by vm.installed.collectAsState()
    val progress by vm.progress.collectAsState()
    val detail by vm.detail.collectAsState()
    val dlError by vm.downloadError.collectAsState()

    Column(modifier.fillMaxSize()) {
        Text(
            "Marketplace", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp),
        )
        Text(
            "Quantized GGUF models from Hugging Face, sized for your phone",
            style = MaterialTheme.typography.bodySmall, color = Muted,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        DeviceCard(vm.device)
        OutlinedTextField(
            value = query, onValueChange = vm::setQuery, singleLine = true,
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            placeholder = { Text("Search models (e.g. qwen, llama, gemma)") },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        PrimaryScrollableTabRow(selectedTabIndex = tab.ordinal, edgePadding = 12.dp) {
            MarketTab.entries.forEach { t ->
                Tab(selected = tab == t, onClick = { vm.selectTab(t) }, text = {
                    Text(if (t == MarketTab.INSTALLED && installed.isNotEmpty()) "${t.title} (${installed.size})" else t.title)
                })
            }
        }

        when (tab) {
            MarketTab.FOR_YOU -> ModelList(
                items = vm.forYou(), device = vm.device, installed = installed,
                header = "Picked for your ${vm.device.tierName.lowercase()} phone. Bigger models are smarter but slower.",
                onClick = vm::openDetail,
            )
            MarketTab.TRENDING, MarketTab.POPULAR -> {
                val s = lists[tab] ?: ListState(loading = true)
                when {
                    s.loading -> Centered { CircularProgressIndicator() }
                    s.error != null -> Centered {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(s.error.orEmpty(), color = Muted)
                            TextButton(onClick = { vm.load(tab) }) { Text("Retry") }
                        }
                    }
                    else -> ModelList(
                        items = s.items, device = vm.device, installed = installed,
                        header = if (tab == MarketTab.TRENDING) "Trending on Hugging Face right now, filtered to what your phone can run."
                        else "Most downloaded GGUF models that your phone can run.",
                        onClick = vm::openDetail,
                    )
                }
            }
            MarketTab.INSTALLED -> InstalledList(installed, progress, onChat = onChatWith, onDelete = vm::delete)
        }
    }

    detail?.let { d ->
        ModalBottomSheet(onDismissRequest = vm::closeDetail) {
            DetailSheet(d, vm.device, installed, progress, onDownload = { vm.download(d.model.id, it) })
        }
    }

    dlError?.let {
        AlertDialog(
            onDismissRequest = vm::clearDownloadError,
            confirmButton = { TextButton(onClick = vm::clearDownloadError) { Text("OK") } },
            title = { Text("Download failed") }, text = { Text(it) },
        )
    }
}

@Composable
private fun DeviceCard(d: DeviceProfile) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary.copy(alpha = .25f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Memory, null, tint = MaterialTheme.colorScheme.secondary) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("${d.tierName} phone · ${d.chip}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    String.format(Locale.US, "%.1f GB RAM · %d cores · %.1f GHz", d.ramGB, d.cores, d.maxFreqGHz) +
                        (if (d.hasI8mm) " · i8mm" else ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    "Runs models up to ${gb(d.maxModelBytes)} (~${String.format(Locale.US, "%.0f", d.maxParamsB)}B params at 4-bit)",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun ModelList(
    items: List<HfModel>,
    device: DeviceProfile,
    installed: List<InstalledModel>,
    header: String,
    onClick: (HfModel) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(header, style = MaterialTheme.typography.bodySmall, color = Muted) }
        if (items.isEmpty()) item { Text("No matching models.", color = Muted, modifier = Modifier.padding(top = 24.dp)) }
        items(items, key = { it.id }) { m ->
            val est = m.estimatedBytes
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth().clickable { onClick(m) },
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (installed.any { it.repo == m.id }) Badge("Installed", MaterialTheme.colorScheme.primary)
                        else if (est != null) FitBadge(device.fit(est))
                    }
                    Text("by ${m.author}", style = MaterialTheme.typography.bodySmall, color = Muted)
                    m.blurb?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp)) }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        m.paramsB?.let { Meta("${trim(it)}B params") }
                        est?.let { Meta("~${gb(it)} at Q4") }
                        if (m.downloads > 0) Meta("↓ ${compact(m.downloads)}")
                        if (m.likes > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Favorite, null, tint = Muted, modifier = Modifier.size(12.dp))
                            Meta(" ${compact(m.likes)}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSheet(
    d: Detail,
    device: DeviceProfile,
    installed: List<InstalledModel>,
    progress: Map<String, DownloadProgress>,
    onDownload: (GgufFile) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(d.model.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(d.model.id, style = MaterialTheme.typography.bodySmall, color = Muted)
            d.model.blurb?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }
            Text(
                "Pick a file. Lower quantization (Q3, Q4) is smaller and faster; higher (Q6, Q8) is a bit smarter but heavier.",
                style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(vertical = 10.dp),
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
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (best) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.quant + if (best) "  ★ Best for your phone" else "", fontWeight = FontWeight.SemiBold)
                            Text("${gb(f.size)} · ${f.fileName}", style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            FitBadge(fit, Modifier.padding(top = 4.dp))
                        }
                        when {
                            inst?.done == true -> Badge("Installed", MaterialTheme.colorScheme.primary)
                            inst != null -> Text("${((progress[key]?.fraction ?: 0f) * 100).toInt()}%", color = MaterialTheme.colorScheme.primary)
                            fit == Fit.TOO_BIG -> OutlinedButton(onClick = { onDownload(f) }) { Text("Anyway") }
                            else -> FilledTonalButton(onClick = { onDownload(f) }) {
                                Icon(Icons.Outlined.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Get")
                            }
                        }
                    }
                    if (inst != null && !inst.done) LinearProgressIndicator(
                        progress = { progress[key]?.fraction ?: 0f }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun InstalledList(
    items: List<InstalledModel>,
    progress: Map<String, DownloadProgress>,
    onChat: (String) -> Unit,
    onDelete: (InstalledModel) -> Unit,
) {
    var confirm by remember { mutableStateOf<InstalledModel?>(null) }
    if (items.isEmpty()) {
        Centered { Text("No models yet. Get one from \"For you\".", color = Muted) }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items, key = { it.key }) { m ->
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val p = progress[m.key]
                            Text(
                                if (m.done) gb(m.sizeBytes) else "Downloading ${gb(p?.bytes ?: 0)} of ${gb(p?.total ?: m.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall, color = Muted,
                            )
                        }
                        if (m.done) IconButton(onClick = { onChat(m.key) }) { Icon(Icons.AutoMirrored.Outlined.Chat, "Chat", tint = MaterialTheme.colorScheme.primary) }
                        IconButton(onClick = { confirm = m }) { Icon(if (m.done) Icons.Outlined.Delete else Icons.Outlined.Close, "Remove") }
                    }
                    if (!m.done) LinearProgressIndicator(progress = { progress[m.key]?.fraction ?: 0f }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        }
    }
    confirm?.let { m ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (m.done) "Delete model?" else "Cancel download?") },
            text = { Text("${m.displayName} will be removed from your phone.") },
            confirmButton = { Button(onClick = { onDelete(m); confirm = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Keep") } },
        )
    }
}

@Composable
fun FitBadge(fit: Fit, modifier: Modifier = Modifier) =
    Badge(fit.label, when (fit) { Fit.GREAT -> Good; Fit.OK -> Warn; Fit.TOO_BIG -> Bad }, modifier)

@Composable
private fun Badge(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        modifier = modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = .15f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun Meta(text: String) = Text(text, style = MaterialTheme.typography.labelSmall, color = Muted)

@Composable
private fun Centered(content: @Composable () -> Unit) =
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { content() }

fun gb(bytes: Long): String =
    if (bytes >= 1e9) String.format(Locale.US, "%.1f GB", bytes / 1e9) else String.format(Locale.US, "%.0f MB", bytes / 1e6)

private fun trim(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else String.format(Locale.US, "%.1f", d)

private fun compact(n: Long) = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1e6)
    n >= 1_000 -> String.format(Locale.US, "%.1fk", n / 1e3)
    else -> n.toString()
}
