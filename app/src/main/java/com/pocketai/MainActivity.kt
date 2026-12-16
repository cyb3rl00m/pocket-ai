package com.pocketai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketai.ui.chat.ChatHomeScreen
import com.pocketai.ui.chat.ChatScreen
import com.pocketai.ui.chat.ChatViewModel
import com.pocketai.ui.market.MarketScreen
import com.pocketai.ui.theme.PocketTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            PocketTheme {
                var tab by rememberSaveable { mutableStateOf(0) }
                var chatOpen by rememberSaveable { mutableStateOf(false) }
                val chatVm: ChatViewModel = viewModel()

                BackHandler(enabled = tab == 1 && chatOpen) { chatVm.close(); chatOpen = false }

                Scaffold(
                    bottomBar = {
                        if (!(tab == 1 && chatOpen)) NavigationBar {
                            NavigationBarItem(
                                selected = tab == 0, onClick = { tab = 0 },
                                icon = { Icon(Icons.Outlined.Storefront, null) }, label = { Text("Marketplace") },
                            )
                            NavigationBarItem(
                                selected = tab == 1, onClick = { tab = 1 },
                                icon = { Icon(Icons.AutoMirrored.Outlined.Chat, null) }, label = { Text("Chat") },
                            )
                        }
                    },
                ) { pad ->
                    val m = Modifier.padding(pad).consumeWindowInsets(pad)
                    when {
                        tab == 0 -> MarketScreen(m, onChatWith = { key -> chatVm.newChat(key); tab = 1; chatOpen = true })
                        chatOpen -> ChatScreen(chatVm, m, onBack = { chatVm.close(); chatOpen = false })
                        else -> ChatHomeScreen(
                            chatVm, m,
                            onOpen = { id -> chatVm.open(id); chatOpen = true },
                            onNew = { key -> chatVm.newChat(key); chatOpen = true },
                            onGoMarket = { tab = 0 },
                        )
                    }
                }
            }
        }
    }
}
