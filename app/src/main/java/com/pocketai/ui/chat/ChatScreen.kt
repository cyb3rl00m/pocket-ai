package com.pocketai.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pocketai.data.Attachment
import com.pocketai.data.ChatMessage
import com.pocketai.llm.GenStats
import com.pocketai.studio.ToolInput
import com.pocketai.studio.Tools
import com.pocketai.ui.common.DarkCard
import com.pocketai.ui.common.IconTile
import com.pocketai.ui.theme.Accent
import com.pocketai.ui.theme.Card
import com.pocketai.ui.theme.Muted
import androidx.core.content.FileProvider
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.TopAppBarDefaults
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: ChatViewModel, modifier: Modifier, onBack: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val input by vm.input.collectAsState()
    val pending by vm.pending.collectAsState()
    val reading by vm.readingAttachment.collectAsState()
    val dictating by vm.dictating.collectAsState()
    val voice by vm.voice.collectAsState()
    val installed by vm.installed.collectAsState()
    val conv = ui.conversation ?: return
    val context = LocalContext.current
    var modelMenu by remember { mutableStateOf(false) }
    var afterMicGrant by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) afterMicGrant?.invoke()
        afterMicGrant = null
    }
    fun withMic(action: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) action()
        else { afterMicGrant = action; micPermission.launch(Manifest.permission.RECORD_AUDIO) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::addAttachment) }
    val cameraUri = remember {
        val f = java.io.File(context.cacheDir, "camera/photo.jpg").apply { parentFile?.mkdirs() }
        FileProvider.getUriForFile(context, "${context.packageName}.files", f)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) vm.addAttachment(cameraUri) }
    var attachMenu by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<String?>(null) }
    val artifactMode by vm.artifactMode.collectAsState()
    val tool = Tools.byId(conv.toolId)

    // Studio tools open their first input straight away (file picker, camera).
    LaunchedEffect(conv.id) {
        if (conv.messages.isEmpty()) when (tool?.input) {
            ToolInput.FILE -> picker.launch(ATTACH_TYPES)
            ToolInput.CAMERA -> camera.launch(cameraUri)
            else -> {}
        }
    }

    val list = rememberLazyListState()
    val count = conv.messages.size + if (ui.generating) 1 else 0
    LaunchedEffect(count, ui.streaming.length / 80) { if (count > 0) list.animateScrollToItem(count - 1) }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding()) {
            TopAppBar(
                windowInsets = WindowInsets(0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                title = {
                    Column {
                        Text(conv.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Box {
                            Row(Modifier.clickable { modelMenu = true }, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    when {
                                        ui.modelLoading -> "Loading ${vm.modelName(conv.modelKey)}…"
                                        else -> vm.modelName(conv.modelKey)
                                    },
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Icon(Icons.Outlined.KeyboardArrowDown, "Switch model", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                                installed.filter { it.done }.forEach { m ->
                                    DropdownMenuItem(text = { Text(m.displayName) }, onClick = { modelMenu = false; vm.switchModel(m.key) })
                                }
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { withMic(vm::startVoice) }, enabled = ui.modelReady) {
                        Icon(Icons.Outlined.GraphicEq, "Voice mode", tint = if (ui.modelReady) MaterialTheme.colorScheme.primary else Muted)
                    }
                },
            )

            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (conv.messages.isEmpty() && !ui.generating) item {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (tool != null) {
                            DarkCard {
                                Column(Modifier.padding(18.dp)) {
                                    IconTile(tool.icon)
                                    Text(tool.title, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 10.dp))
                                    Text(tool.greeting, color = Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                                }
                            }
                        }
                        if (ui.modelLoading) CircularProgressIndicator(Modifier.padding(top = 24.dp))
                        Text(
                            if (ui.modelLoading) "Loading model into memory…" else "Everything stays on your phone.",
                            color = Muted, modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
                items(conv.messages, key = { it.id }) { m ->
                    MessageBubble(m, onPreview = { html: String -> preview = html }.takeIf { artifactMode })
                }
                if (ui.generating) item(key = "streaming") {
                    MessageBubble(ChatMessage(id = "streaming", role = "assistant", text = ui.streaming), streaming = true)
                }
            }

            if (pending.isNotEmpty() || reading) Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                pending.forEachIndexed { i, a -> AttachmentChip(a.attachment, onRemove = { vm.removeAttachment(i) }) }
                if (reading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Reading file…", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    IconButton(onClick = { attachMenu = true }) { Icon(Icons.Outlined.Add, "Attach") }
                    DropdownMenu(expanded = attachMenu, onDismissRequest = { attachMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Document, PDF or image") },
                            leadingIcon = { Icon(Icons.Outlined.Description, null) },
                            onClick = { attachMenu = false; picker.launch(ATTACH_TYPES) },
                        )
                        DropdownMenuItem(
                            text = { Text("Take a photo") },
                            leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null) },
                            onClick = { attachMenu = false; camera.launch(cameraUri) },
                        )
                    }
                }
                TextField(
                    value = input, onValueChange = { vm.input.value = it },
                    placeholder = {
                        Text(if (dictating) "Listening…" else if (tool?.input == ToolInput.URL) "Paste a link…" else "Message")
                    },
                    maxLines = 5,
                    shape = RoundedCornerShape(24.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { withMic(vm::toggleDictation) }) {
                    Icon(Icons.Outlined.Mic, "Speak to type", tint = if (dictating) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (ui.generating) {
                    FilledIconButton(onClick = vm::stopGenerating) { Icon(Icons.Outlined.Stop, "Stop") }
                } else {
                    FilledIconButton(
                        onClick = vm::send,
                        enabled = ui.modelReady && !reading && (input.isNotBlank() || pending.isNotEmpty()),
                        colors = IconButtonDefaults.filledIconButtonColors(),
                    ) { Icon(Icons.AutoMirrored.Outlined.Send, "Send") }
                }
            }
        }

        if (voice != VoiceState.OFF) VoiceOverlay(vm)
    }

    preview?.let { ArtifactViewer(it, onClose = { preview = null }) }

    ui.error?.let {
        AlertDialog(
            onDismissRequest = vm::dismissError,
            confirmButton = { TextButton(onClick = vm::dismissError) { Text("OK") } },
            text = { Text(it) },
        )
    }
}

@Composable
private fun MessageBubble(m: ChatMessage, streaming: Boolean = false, onPreview: ((String) -> Unit)? = null) {
    val mine = m.role == "user"
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        if (m.attachments.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
            m.attachments.forEach { AttachmentChip(it) }
        }
        if (mine) {
            if (m.text.isNotBlank()) Box(
                Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp))
                    .background(Accent).padding(horizontal = 14.dp, vertical = 10.dp),
            ) { SelectionContainer { Text(m.text, color = Color.White) } }
        } else {
            AssistantText(m.text, streaming, m.error)
            if (!streaming && onPreview != null) artifactHtml(m.text)?.let { html ->
                TextButton(onClick = { onPreview(html) }) {
                    Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Preview")
                }
            }
            when {
                streaming -> Text("generating…", fontSize = 11.sp, color = Muted, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
                m.stats != null -> Text(statsLine(m.stats), fontSize = 11.sp, color = Muted, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
            }
        }
    }
}

@Composable
private fun AssistantText(raw: String, streaming: Boolean, error: Boolean) {
    val thinking = thinkingPart(raw)
    val answer = visibleAnswer(raw)
    var showThoughts by remember { mutableStateOf(false) }
    Column(
        Modifier.widthIn(max = 340.dp).clip(RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp))
            .background(Card).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (thinking.isNotBlank()) {
            Text(
                if (answer.isEmpty() && streaming) "Thinking…" else if (showThoughts) "Hide reasoning ▴" else "Show reasoning ▾",
                fontSize = 12.sp, color = Muted, fontStyle = FontStyle.Italic,
                modifier = Modifier.clickable { showThoughts = !showThoughts }.padding(bottom = 4.dp),
            )
            if (showThoughts) Text(thinking.trim(), fontSize = 12.sp, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (answer.isEmpty() && streaming && thinking.isBlank()) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        } else {
            SelectionContainer {
                Text(markdown(answer), color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun AttachmentChip(a: Attachment, onRemove: (() -> Unit)? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(start = 8.dp, end = if (onRemove == null) 10.dp else 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            when (a.kind) { "image" -> Icons.Outlined.Image; "pdf" -> Icons.Outlined.PictureAsPdf; else -> Icons.Outlined.Description },
            null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(6.dp))
        Text(a.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
        if (onRemove != null) IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Outlined.Close, "Remove", Modifier.size(14.dp))
        }
    }
}

/** Types the + button accepts: images, PDF, Word/PowerPoint/OpenDocument, web pages, plain text. */
val ATTACH_TYPES = arrayOf(
    "image/*", "application/pdf", "text/*", "application/json",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/vnd.oasis.opendocument.text", "application/vnd.oasis.opendocument.presentation",
)

fun statsLine(s: GenStats): String =
    String.format(Locale.US, "%.1f tok/s · %.1f s · %d%% of context used", s.tokensPerSec, s.seconds, s.contextPercent)

private fun thinkingPart(raw: String): String {
    val start = raw.indexOf("<think>")
    val end = raw.indexOf("</think>")
    return when {
        start >= 0 && end > start -> raw.substring(start + 7, end)
        start >= 0 -> raw.substring(start + 7)
        end >= 0 -> raw.substring(0, end)
        else -> ""
    }
}

/** Minimal markdown: **bold**, *italic*, `code` and ``` blocks. */
private fun markdown(text: String): AnnotatedString = buildAnnotatedString {
    val code = SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x33FFFFFF))
    text.split("```").forEachIndexed { i, part ->
        if (i % 2 == 1) {
            withStyle(code) { append(part.substringAfter('\n').trimEnd()) }
            append('\n')
            return@forEachIndexed
        }
        var rest = part.replace(Regex("(?m)^#{1,6} "), "").replace(Regex("(?m)^[*-] "), "• ")
        val token = Regex("\\*\\*(.+?)\\*\\*|`([^`]+)`|(?<![*\\w])\\*([^*\\n]+)\\*(?!\\*)")
        while (true) {
            val m = token.find(rest) ?: break
            append(rest.substring(0, m.range.first))
            when {
                m.groupValues[1].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
                m.groupValues[2].isNotEmpty() -> withStyle(code) { append(m.groupValues[2]) }
                else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[3]) }
            }
            rest = rest.substring(m.range.last + 1)
        }
        append(rest)
    }
}
