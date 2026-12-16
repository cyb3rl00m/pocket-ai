package com.pocketai.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketai.R
import com.pocketai.ui.theme.Accent
import com.pocketai.ui.theme.Card
import com.pocketai.ui.theme.CardHigh
import com.pocketai.ui.theme.Muted

/** Big uppercase screen title with the app mark, plus actions on the right (HUB, CHATS, STUDIO, SETTINGS). */
@Composable
fun ScreenHeader(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(40.dp))
        Text(
            title.uppercase(), fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp,
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** Small rounded chip used in headers ("4.1 GB AI", "No Model"). */
@Composable
fun HeaderChip(text: String, icon: ImageVector? = null, color: Color = Accent, onClick: () -> Unit = {}) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(CardHigh).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(14.dp), tint = color)
            Spacer(Modifier.width(5.dp))
        }
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 2.dp))
    }
}

/** Square dark icon button used in headers. */
@Composable
fun HeaderIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(CardHigh).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, Modifier.size(20.dp), tint = Accent) }
}

/** Horizontally scrolling filter pills; the selected one is solid blue. */
@Composable
fun <T> PillRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { o ->
            val on = o == selected
            Text(
                label(o), fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) Accent else CardHigh)
                    .clickable { onSelect(o) }.padding(horizontal = 14.dp, vertical = 9.dp),
            )
        }
    }
}

/** "FREE TOOLS", "VOICE & SPEECH" style section label. */
@Composable
fun SectionLabel(text: String, color: Color = Muted) = Text(
    text.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = color,
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
)

/** Rounded near-black card. */
@Composable
fun DarkCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) { content() }
}

/** Icon in a small dark rounded square, as on Studio and Settings rows. */
@Composable
fun IconTile(icon: ImageVector, tint: Color = Accent) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(CardHigh),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(20.dp), tint = tint) }
}

/** One settings line: icon, title, optional subtitle, trailing control. */
@Composable
fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = Accent)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = Muted, lineHeight = 16.sp)
        }
        trailing()
    }
}

/** Tag pill ("llama.cpp", "VISION", "TEXT GENERATION"). */
@Composable
fun Tag(text: String, color: Color = Color.White, bg: Color = CardHigh) = Text(
    text, fontSize = 11.sp, color = color, fontWeight = FontWeight.Medium,
    modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(bg).padding(horizontal = 8.dp, vertical = 4.dp),
)

/** Shown when the + button or a Studio tool needs a model and none is installed. */
@Composable
fun NoModelDialog(onDismiss: () -> Unit, onGoHub: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Card,
    title = { Text("No Model Available", fontWeight = FontWeight.Bold) },
    text = { Text("Download a model from the Hub to start chatting with AI on your device.", color = Muted) },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Color.White) } },
    confirmButton = { TextButton(onClick = onGoHub) { Text("Go to Hub", color = Accent, fontWeight = FontWeight.SemiBold) } },
)

/** Blue info line used for small hints. */
@Composable
fun Hint(text: String) = Text(text, fontSize = 12.sp, color = Muted, lineHeight = 16.sp,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
