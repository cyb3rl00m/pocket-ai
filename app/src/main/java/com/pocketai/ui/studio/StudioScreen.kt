package com.pocketai.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketai.PocketApp
import com.pocketai.activeModelKey
import com.pocketai.studio.StudioTool
import com.pocketai.studio.ToolCategory
import com.pocketai.studio.Tools
import com.pocketai.ui.common.DarkCard
import com.pocketai.ui.common.HeaderChip
import com.pocketai.ui.common.IconTile
import com.pocketai.ui.common.PillRow
import com.pocketai.ui.common.ScreenHeader
import com.pocketai.ui.common.SectionLabel
import com.pocketai.ui.common.Tag
import com.pocketai.ui.theme.AccentSoft
import com.pocketai.ui.theme.Muted

/** STUDIO tab: purpose-built tools, each a chat with its own instructions. */
@Composable
fun StudioScreen(modifier: Modifier, bottomPad: PaddingValues, onTool: (StudioTool) -> Unit, onGoHub: () -> Unit) {
    val app = LocalContext.current.applicationContext as PocketApp
    val installed by app.models.models.collectAsState()
    val active by app.settings.activeModel.state.collectAsState()
    var category by rememberSaveable { mutableStateOf(ToolCategory.ALL) }
    var menu by remember { mutableStateOf(false) }
    val ready = installed.filter { it.done }
    val activeKey = remember(installed, active) { app.activeModelKey() }

    Column(modifier.fillMaxSize()) {
        ScreenHeader("Studio") {
            Box {
                if (activeKey == null) HeaderChip("No Model", Icons.Outlined.Download, onClick = onGoHub)
                else HeaderChip(
                    ready.first { it.key == activeKey }.displayName.take(18), Icons.Outlined.Memory, onClick = { menu = true },
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    ready.forEach { m ->
                        DropdownMenuItem(text = { Text(m.displayName) }, onClick = { app.settings.activeModel.set(m.key); menu = false })
                    }
                }
            }
        }
        PillRow(ToolCategory.entries, category, { it.title }) { category = it }
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bottomPad.calculateBottomPadding() + 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { SectionLabel("Tools · free & offline") }
            items(Tools.all.filter { category == ToolCategory.ALL || it.category == category }, key = { it.id }) { t ->
                DarkCard(onClick = { onTool(t) }) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconTile(t.icon)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                if (t.vision) Tag("◉ VISION", color = AccentSoft)
                            }
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Muted)
                        }
                        Text(t.description, fontSize = 13.sp, color = Muted, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
        }
    }
}
