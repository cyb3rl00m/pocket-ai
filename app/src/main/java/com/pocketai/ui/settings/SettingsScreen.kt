package com.pocketai.ui.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketai.PocketApp
import com.pocketai.ui.common.DarkCard
import com.pocketai.ui.common.Hint
import com.pocketai.ui.common.PillRow
import com.pocketai.ui.common.ScreenHeader
import com.pocketai.ui.common.SectionLabel
import com.pocketai.ui.common.SettingRow
import com.pocketai.ui.hub.gb
import com.pocketai.ui.theme.Accent
import com.pocketai.ui.theme.Bad
import com.pocketai.ui.theme.Good
import com.pocketai.ui.theme.Muted
import com.pocketai.voice.Speaker
import kotlinx.coroutines.launch
import java.util.Locale

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    val pocket = app as PocketApp
    val settings = pocket.settings
    private val speaker = Speaker(app)

    fun testVoice() {
        speaker.stop()
        speaker.setRate(settings.speechRate.value)
        speaker.speak("Hi! This is how Pocket AI sounds when it reads answers out loud.")
    }

    fun flush(done: () -> Unit) = viewModelScope.launch { pocket.engine.flush(); done() }

    fun export(uri: Uri) = runCatching {
        pocket.contentResolver.openOutputStream(uri)?.use { it.write(pocket.chats.exportAll().toByteArray()) }
    }.isSuccess

    fun import(uri: Uri): Int? = runCatching {
        pocket.contentResolver.openInputStream(uri)?.use { pocket.chats.importAll(it.readBytes().toString(Charsets.UTF_8)) }
    }.getOrNull()

    override fun onCleared() = speaker.shutdown()
}

private val SECTIONS = listOf("General", "AI Skills", "AI Engine", "Storage", "About")
private const val REPO = "https://github.com/cyb3rl00m/pocket-ai"

@Composable
fun SettingsScreen(modifier: Modifier, bottomPad: PaddingValues, vm: SettingsViewModel = viewModel()) {
    val context = LocalContext.current
    val s = vm.settings
    val device = vm.pocket.device
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val offsets = remember { mutableStateMapOf<Int, Int>() }
    val current = SECTIONS.indices.lastOrNull { (offsets[it] ?: Int.MAX_VALUE) <= scroll.value + 40 } ?: 0
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) toast(if (vm.export(uri)) "Chats exported" else "Export failed")
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) toast(vm.import(uri)?.let { "Restored $it chats" } ?: "That file is not a Pocket AI backup")
    }

    val temperature by s.temperature.state.collectAsState()
    val topK by s.topK.state.collectAsState()
    val topP by s.topP.state.collectAsState()
    val maxTokens by s.maxTokens.state.collectAsState()
    val artifactMode by s.artifactMode.state.collectAsState()
    val readAloud by s.autoReadAloud.state.collectAsState()
    val rate by s.speechRate.state.collectAsState()
    val source by s.downloadSource.state.collectAsState()
    val hideHeavy by s.hideTooHeavy.state.collectAsState()
    val active by s.activeModel.state.collectAsState()
    val installed by vm.pocket.models.models.collectAsState()
    val ready = installed.filter { it.done }
    var modelMenu by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        ScreenHeader("Settings")
        PillRow(SECTIONS.indices.toList(), current, { SECTIONS[it] }) { i ->
            scope.launch { scroll.animateScrollTo(offsets[i] ?: 0) }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll)
                .padding(start = 12.dp, end = 12.dp, bottom = bottomPad.calculateBottomPadding() + 12.dp),
        ) {
            // ---- General ----
            Section(offsets, 0, "General")
            DarkCard {
                Column {
                    Box {
                        SettingRow(Icons.Outlined.Memory, "Active model", "Used by the + button and Studio tools", onClick = { modelMenu = true }) {
                            Text(ready.firstOrNull { it.key == active }?.displayName?.take(16) ?: ready.firstOrNull()?.displayName?.take(16) ?: "None",
                                color = Muted, fontSize = 12.sp)
                        }
                        DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                            ready.forEach { m -> DropdownMenuItem(text = { Text(m.displayName) }, onClick = { s.activeModel.set(m.key); modelMenu = false }) }
                        }
                    }
                    SettingRow(Icons.Outlined.Download, "Download source", source, onClick = {
                        s.downloadSource.set(if (source == "huggingface.co") "hf-mirror.com" else "huggingface.co")
                    }) { Text("Switch", color = Accent, fontSize = 13.sp) }
                    SettingRow(Icons.Outlined.FilterAlt, "Only show models my phone can run") { Switch(hideHeavy, s.hideTooHeavy::set) }
                    SettingRow(Icons.Outlined.BugReport, "Report Bug / Feature", onClick = { open("$REPO/issues") }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = Muted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // ---- AI Skills ----
            Section(offsets, 1, "AI Skills")
            DarkCard {
                SettingRow(Icons.Outlined.Widgets, "Artifact Mode", "Show a Preview button to run HTML, SVG and diagrams the AI writes") {
                    Switch(artifactMode, s.artifactMode::set)
                }
            }
            SectionLabel("Voice & Speech")
            DarkCard {
                Column {
                    val onDevice = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
                    val any = SpeechRecognizer.isRecognitionAvailable(context)
                    SettingRow(Icons.Outlined.Mic, "Offline Voice Recognition", "Android on-device speech service") {
                        StatusPill(if (onDevice) "Ready" else if (any) "Online" else "Unavailable", if (onDevice) Good else if (any) Accent else Bad)
                    }
                    SettingRow(Icons.Outlined.RecordVoiceOver, "Voice Engine", "System default · tap to change voice", onClick = {
                        runCatching { context.startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                    })
                    SettingRow(Icons.AutoMirrored.Outlined.VolumeUp, "Auto Read-Aloud", "Automatically speak AI responses") {
                        Switch(readAloud, s.autoReadAloud::set)
                    }
                    SettingRow(Icons.Outlined.Speed, "Speech Rate")
                    PillRow(listOf(0.8f, 1f, 1.25f, 1.5f), rate, { "${it}x".replace(".0x", "x") }, s.speechRate::set)
                    Button(
                        onClick = vm::testVoice, modifier = Modifier.fillMaxWidth().padding(12.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) { Icon(Icons.Outlined.PlayArrow, null); Text(" Test Voice Playback") }
                }
            }
            Hint("Speech recognition and text-to-speech use your phone's own engines.")

            // ---- AI Engine ----
            Section(offsets, 2, "AI Engine & Inference")
            DarkCard {
                Column(Modifier.padding(vertical = 6.dp)) {
                    SliderRow(Icons.Outlined.Thermostat, "Temperature", "Creativity level", String.format(Locale.US, "%.2f", temperature),
                        temperature, 0f..2f, { s.temperature.set((it * 20).toInt() / 20f) }, "Precise" to "Creative")
                    SliderRow(Icons.Outlined.FilterAlt, "Top K", "Token pool size", "$topK", topK.toFloat(), 1f..100f, { s.topK.set(it.toInt()) })
                    SliderRow(Icons.Outlined.Tune, "Top P", "Probability threshold", String.format(Locale.US, "%.2f", topP),
                        topP, 0.05f..1f, { s.topP.set((it * 20).toInt() / 20f) })
                    SliderRow(Icons.Outlined.Code, "Max Tokens", "Response length limit", "$maxTokens",
                        maxTokens.coerceAtMost(device.contextTokens).toFloat(), 256f..device.contextTokens.toFloat(),
                        { s.maxTokens.set((it / 64).toInt() * 64) }, "256" to "Device limit: ${device.contextTokens}")
                }
            }
            OutlinedButton(
                onClick = { s.resetEngine() }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Bad), shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Bad),
            ) { Text("Reset to Defaults") }
            Hint("Temperature controls how the AI responds: higher is more creative, lower is more focused.")

            // ---- Storage ----
            Section(offsets, 3, "Data & Storage")
            DarkCard {
                Column {
                    SettingRow(Icons.Outlined.Memory, "Total RAM") { Text(String.format(Locale.US, "%.2f GB", device.ramGB), color = Muted) }
                    SettingRow(Icons.Outlined.SdStorage, "Free Storage") { Text(gb(StatFs(context.filesDir.path).availableBytes), color = Muted) }
                    SettingRow(Icons.Outlined.Refresh, "Flush Context Cache", "Frees the model's memory of the current chat",
                        onClick = { vm.flush { toast("Context cache flushed") } })
                }
            }
            SectionLabel("Downloaded models")
            DarkCard {
                Column {
                    if (ready.isEmpty()) Text("No models downloaded.", color = Muted, modifier = Modifier.padding(14.dp))
                    ready.forEachIndexed { i, m ->
                        if (i > 0) HorizontalDivider(color = Color(0xFF222222))
                        SettingRow(Icons.Outlined.Memory, m.displayName, gb(m.sizeBytes)) {
                            IconButton(onClick = { vm.pocket.models.delete(m) }) { Icon(Icons.Outlined.Delete, "Delete", tint = Muted) }
                        }
                    }
                }
            }
            SectionLabel("Backup & Restore")
            DarkCard {
                Column {
                    SettingRow(Icons.Outlined.Upload, "Export All Chats", "Save every chat to a JSON file",
                        onClick = { exporter.launch("pocket-ai-chats.json") })
                    SettingRow(Icons.Outlined.Restore, "Restore from Backup", "Load chats from an exported file",
                        onClick = { importer.launch(arrayOf("application/json", "text/*", "application/octet-stream")) })
                }
            }

            // ---- About ----
            Section(offsets, 4, "About")
            DarkCard {
                Column {
                    val version = remember {
                        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
                    }
                    SettingRow(Icons.Outlined.Info, "Pocket AI", "On-device AI engine · llama.cpp") { Text(version, color = Muted) }
                    SettingRow(Icons.Outlined.Code, "Source code", "Open source on GitHub", onClick = { open(REPO) }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = Muted, modifier = Modifier.size(18.dp))
                    }
                    SettingRow(Icons.Outlined.Download, "Models", "From Hugging Face; each model has its own license", onClick = { open("https://huggingface.co/models?library=gguf") })
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "All AI processing happens locally on your device. Your chats never leave your phone. " +
                    "The internet is only used to download models and, if you ask, to fetch a web article.",
                color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(8.dp),
            )
        }
    }
}

/** Section title that reports its scroll position so the pills can jump to it. */
@Composable
private fun Section(offsets: MutableMap<Int, Int>, i: Int, label: String) =
    Box(Modifier.onGloballyPositioned { offsets[i] = it.positionInParent().y.toInt() }) { SectionLabel(label) }

@Composable
private fun StatusPill(text: String, color: Color) = Text(
    "● $text", color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.background(color.copy(alpha = .15f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
)

@Composable
private fun SliderRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    ends: Pair<String, String>? = null,
) {
    Column(Modifier.padding(bottom = 6.dp)) {
        SettingRow(icon, title, subtitle) {
            Text(
                valueText, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.background(Color(0xFF262626), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range, modifier = Modifier.padding(horizontal = 14.dp))
        if (ends != null) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(ends.first, fontSize = 11.sp, color = Muted)
            Text(ends.second, fontSize = 11.sp, color = Muted)
        }
    }
}
