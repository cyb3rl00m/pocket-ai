package com.pocketai

import android.app.Application
import com.pocketai.attach.AttachmentReader
import com.pocketai.data.ChatStore
import com.pocketai.device.DeviceProfile
import com.pocketai.device.DeviceScanner
import com.pocketai.llm.LlamaEngine
import com.pocketai.market.HuggingFace
import com.pocketai.market.ModelRepository
import com.pocketai.prefs.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Model the + button and Studio tools use: the chosen one if still installed, else the first installed. */
fun PocketApp.activeModelKey(): String? {
    val ready = models.models.value.filter { it.done }
    return ready.firstOrNull { it.key == settings.activeModel.value }?.key ?: ready.firstOrNull()?.key
}

class PocketApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var device: DeviceProfile
        private set
    lateinit var models: ModelRepository
        private set
    lateinit var chats: ChatStore
        private set
    lateinit var engine: LlamaEngine
        private set
    lateinit var attachments: AttachmentReader
        private set
    lateinit var settings: Settings
        private set

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        HuggingFace.host = settings.downloadSource.value
        device = DeviceScanner.scan(this)
        models = ModelRepository(this)
        chats = ChatStore(this)
        engine = LlamaEngine(this, device)
        attachments = AttachmentReader(this)
        scope.launch { models.watchDownloads() }
        scope.launch { settings.downloadSource.state.collect { HuggingFace.host = it } }
    }
}
