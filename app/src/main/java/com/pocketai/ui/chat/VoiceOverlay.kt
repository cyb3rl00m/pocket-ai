package com.pocketai.ui.chat

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketai.ui.theme.Bad
import com.pocketai.ui.theme.Muted
import com.pocketai.ui.theme.Accent
import com.pocketai.ui.theme.AccentSoft
import com.pocketai.ui.theme.Violet

/** Hands-free conversation: listen → think → speak → listen again. */
@Composable
fun VoiceOverlay(vm: ChatViewModel) {
    val state by vm.voice.collectAsState()
    val heard by vm.voiceHeard.collectAsState()
    val level by vm.voiceLevel.collectAsState()
    val reply by vm.voiceReply.collectAsState()

    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.92f, targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p",
    )
    val micScale by animateFloatAsState(1f + level * 0.35f, label = "mic")
    val scale = when (state) {
        VoiceState.LISTENING -> micScale
        VoiceState.THINKING -> 1f
        else -> pulse
    }
    val colors = when (state) {
        VoiceState.LISTENING -> listOf(AccentSoft, Accent)
        VoiceState.THINKING -> listOf(Muted, Color(0xFF222222))
        else -> listOf(Violet, Accent)
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xF20D1117))
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Voice mode", style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.padding(top = 16.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(170.dp).scale(scale).clip(CircleShape)
                        .background(Brush.radialGradient(colors))
                        .clickable { vm.interruptVoice() },
                )
                Spacer(Modifier.height(28.dp))
                Text(
                    when (state) {
                        VoiceState.LISTENING -> "Listening…"
                        VoiceState.THINKING -> "Thinking…"
                        VoiceState.SPEAKING -> "Speaking · tap the circle to interrupt"
                        VoiceState.OFF -> ""
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(16.dp))
                if (heard.isNotBlank()) Text("“$heard”", color = Muted, textAlign = TextAlign.Center)
                if (reply.isNotBlank() && state != VoiceState.LISTENING) Text(
                    reply, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState()).padding(top = 12.dp),
                )
            }

            FilledIconButton(
                onClick = vm::stopVoice,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Bad),
                modifier = Modifier.size(64.dp).padding(bottom = 8.dp),
            ) { Icon(Icons.Outlined.Close, "End voice mode", tint = Color.White) }
        }
    }
}
