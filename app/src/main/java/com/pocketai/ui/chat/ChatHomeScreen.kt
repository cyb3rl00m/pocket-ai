package com.pocketai.ui.chat

import android.text.format.DateUtils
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketai.ui.theme.Muted

@Composable
fun ChatHomeScreen(
    vm: ChatViewModel,
    modifier: Modifier,
    onOpen: (String) -> Unit,
    onNew: (String) -> Unit,
    onGoMarket: () -> Unit,
) {
    val installed by vm.installed.collectAsState()
    val history by vm.conversations.collectAsState()
    val ready = installed.filter { it.done }
    var picked by remember { mutableStateOf<String?>(null) }
    val model = ready.firstOrNull { it.key == picked } ?: ready.firstOrNull()
    var menu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        Text(
            "Chat", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp),
        )

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                if (model == null) {
                    Text("No model installed yet", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Download a model from the Marketplace to start chatting. Everything runs offline on your phone.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onGoMarket) {
                        Icon(Icons.Outlined.Storefront, null); Spacer(Modifier.width(8.dp)); Text("Open Marketplace")
                    }
                } else {
                    Text("Chat with", style = MaterialTheme.typography.labelMedium)
                    Box {
                        Row(
                            Modifier.clickable { menu = true }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(model.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Icon(Icons.Outlined.KeyboardArrowDown, "Choose model")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            ready.forEach { m ->
                                DropdownMenuItem(text = { Text(m.displayName) }, onClick = { picked = m.key; menu = false })
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onNew(model.key) }) {
                        Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text("New chat")
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = { confirmClear = true }, enabled = history.isNotEmpty()) {
                Icon(Icons.Outlined.DeleteSweep, null); Spacer(Modifier.width(6.dp)); Text("Clear all")
            }
        }

        if (history.isEmpty()) {
            Text("Your chats will show up here.", color = Muted, modifier = Modifier.padding(20.dp))
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(history, key = { it.id }) { c ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(c.id) },
                ) {
                    Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Outlined.Chat, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${vm.modelName(c.modelKey)} · ${DateUtils.getRelativeTimeSpanString(c.updatedAt)}",
                                style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { vm.delete(c.id) }) { Icon(Icons.Outlined.Close, "Delete chat", tint = Muted) }
                    }
                }
            }
        }
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Clear all chat history?") },
        text = { Text("All ${history.size} chats will be deleted from this phone. This cannot be undone.") },
        confirmButton = { Button(onClick = { vm.clearAll(); confirmClear = false }) { Text("Clear all") } },
        dismissButton = { OutlinedButton(onClick = { confirmClear = false }) { Text("Cancel") } },
    )
}
