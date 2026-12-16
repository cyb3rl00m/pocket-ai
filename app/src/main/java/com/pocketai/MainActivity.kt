package com.pocketai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketai.ui.chat.ChatScreen
import com.pocketai.ui.chat.ChatViewModel
import com.pocketai.ui.chat.ChatsScreen
import com.pocketai.ui.common.NoModelDialog
import com.pocketai.ui.hub.HubScreen
import com.pocketai.ui.settings.SettingsScreen
import com.pocketai.ui.studio.StudioScreen
import com.pocketai.ui.theme.Accent
import com.pocketai.ui.theme.CardHigh
import com.pocketai.ui.theme.Muted
import com.pocketai.ui.theme.PocketTheme

private enum class Tab(val icon: ImageVector, val label: String) {
    HUB(Icons.Outlined.Storefront, "Hub"),
    CHATS(Icons.AutoMirrored.Outlined.Chat, "Chats"),
    STUDIO(Icons.Outlined.GridView, "Studio"),
    SETTINGS(Icons.Outlined.Settings, "Settings"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val app = application as PocketApp
        setContent {
            PocketTheme {
                var tab by rememberSaveable { mutableStateOf(Tab.HUB) }
                var chatOpen by rememberSaveable { mutableStateOf(false) }
                var noModel by rememberSaveable { mutableStateOf(false) }
                val chatVm: ChatViewModel = viewModel()

                fun startChat(modelKey: String?, toolId: String? = null) {
                    if (modelKey == null) { noModel = true; return }
                    chatVm.newChat(modelKey, toolId)
                    chatOpen = true
                }

                BackHandler(enabled = chatOpen) { chatVm.close(); chatOpen = false }
                BackHandler(enabled = !chatOpen && tab != Tab.HUB) { tab = Tab.HUB }

                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    if (chatOpen) {
                        ChatScreen(chatVm, Modifier.safeDrawingPadding(), onBack = { chatVm.close(); chatOpen = false })
                    } else {
                        val content = Modifier.statusBarsPadding()
                        val bottom = PaddingValues(bottom = 96.dp)
                        when (tab) {
                            Tab.HUB -> HubScreen(content, bottom, onChatWith = { startChat(it) })
                            Tab.CHATS -> ChatsScreen(chatVm, content, bottom, onOpen = { chatVm.open(it); chatOpen = true })
                            Tab.STUDIO -> StudioScreen(content, bottom, onTool = { startChat(app.activeModelKey(), it.id) }, onGoHub = { tab = Tab.HUB })
                            Tab.SETTINGS -> SettingsScreen(content, bottom)
                        }
                        BottomBar(
                            tab, onSelect = { tab = it }, onPlus = { startChat(app.activeModelKey()) },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
                if (noModel) NoModelDialog(onDismiss = { noModel = false }, onGoHub = { noModel = false; tab = Tab.HUB })
            }
        }
    }
}

/** Floating pill with the four tabs, plus the big blue + (new chat) button on the right. */
@androidx.compose.runtime.Composable
private fun BottomBar(tab: Tab, onSelect: (Tab) -> Unit, onPlus: () -> Unit, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.shadow(12.dp, RoundedCornerShape(32.dp)).clip(RoundedCornerShape(32.dp)).background(Color(0xFF161616))
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Tab.entries.forEach { t ->
                val on = t == tab
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(if (on) CardHigh else Color.Transparent).clickable { onSelect(t) },
                    contentAlignment = Alignment.Center,
                ) { Icon(t.icon, t.label, tint = if (on) Accent else Muted) }
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(64.dp).shadow(12.dp, CircleShape).clip(CircleShape).background(Accent).clickable(onClick = onPlus),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Add, "New chat", Modifier.size(32.dp), tint = Color.White) }
    }
}
