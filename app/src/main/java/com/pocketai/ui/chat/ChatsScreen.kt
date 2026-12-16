package com.pocketai.ui.chat

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketai.studio.Tools
import com.pocketai.ui.common.DarkCard
import com.pocketai.ui.common.HeaderIconButton
import com.pocketai.ui.common.IconTile
import com.pocketai.ui.common.ScreenHeader
import com.pocketai.ui.theme.Card
import com.pocketai.ui.theme.Muted

/** CHATS tab: history list with a clear-all button top right. New chats start from the + button. */
@Composable
fun ChatsScreen(vm: ChatViewModel, modifier: Modifier, bottomPad: PaddingValues, onOpen: (String) -> Unit) {
    val history by vm.conversations.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        ScreenHeader("Chats") {
            if (history.isNotEmpty()) HeaderIconButton(Icons.Outlined.CleaningServices, "Clear all history") { confirmClear = true }
        }
        if (history.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(bottom = 120.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.AutoMirrored.Outlined.Chat, null, Modifier.size(44.dp), tint = Muted)
                    Spacer(Modifier.height(14.dp))
                    Text("No conversations yet", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Tap + to start your first chat", color = Muted, fontSize = 13.sp)
                }
            }
        } else LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = bottomPad.calculateBottomPadding() + 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(history, key = { it.id }) { c ->
                val tool = Tools.byId(c.toolId)
                DarkCard(onClick = { onOpen(c.id) }) {
                    Row(Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(tool?.icon ?: Icons.AutoMirrored.Outlined.Chat)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(tool?.title, vm.modelName(c.modelKey), DateUtils.getRelativeTimeSpanString(c.updatedAt).toString())
                                    .joinToString(" · "),
                                fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { vm.delete(c.id) }) { Icon(Icons.Outlined.Close, "Delete chat", tint = Muted) }
                    }
                }
            }
        }
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false }, containerColor = Card,
        title = { Text("Clear all chat history?") },
        text = { Text("All ${history.size} chats will be deleted from this phone. This cannot be undone.") },
        confirmButton = { Button(onClick = { vm.clearAll(); confirmClear = false }) { Text("Clear all") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = Color.White) } },
    )
}
