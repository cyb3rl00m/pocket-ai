package com.pocketai.ui.chat

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pocketai.ui.common.PillRow

/** Full-screen sandbox that runs an HTML/SVG/Mermaid answer (Artifacts Playground, Diagram Studio). */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ArtifactViewer(html: String, onClose: () -> Unit) {
    var tab by remember { mutableStateOf("Preview") }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close") }
                Text("Artifact", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                PillRow(listOf("Preview", "Code"), tab, { it }) { tab = it }
            }
            if (tab == "Preview") AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        setBackgroundColor(android.graphics.Color.WHITE)
                        // Base URL gives access to the bundled mermaid.min.js in assets.
                        loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) else SelectionContainer {
                Text(
                    html, fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState()).padding(12.dp),
                )
            }
        }
    }
}

private val FENCE = Regex("```([a-zA-Z]*)[^\\n]*\\n(.*?)```", RegexOption.DOT_MATCHES_ALL)

/** Runnable page for an answer that contains HTML, SVG or a Mermaid diagram; null if there is nothing to show. */
fun artifactHtml(text: String): String? {
    val answer = visibleAnswer(text)
    for (m in FENCE.findAll(answer)) {
        val lang = m.groupValues[1].lowercase()
        val code = m.groupValues[2].trim()
        when {
            lang == "mermaid" -> return mermaidPage(code)
            lang == "html" || code.startsWith("<!doctype", true) || code.startsWith("<html", true) -> return code
            lang == "svg" || (lang == "xml" && "<svg" in code) || code.startsWith("<svg") -> return svgPage(code)
        }
    }
    return Regex("(?s)<svg.*?</svg>").find(answer)?.value?.let(::svgPage)
}

private fun svgPage(svg: String) =
    "<!doctype html><html><head><meta name=viewport content='width=device-width,initial-scale=1'>" +
        "<style>body{margin:0;display:flex;align-items:center;justify-content:center;min-height:100vh}svg{max-width:100%;height:auto}</style>" +
        "</head><body>$svg</body></html>"

private fun mermaidPage(code: String) =
    "<!doctype html><html><head><meta name=viewport content='width=device-width,initial-scale=1'>" +
        "<style>body{margin:0;padding:12px;background:#fff}</style><script src='mermaid.min.js'></script></head><body>" +
        "<pre class='mermaid'>" + code.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</pre>" +
        "<script>mermaid.initialize({startOnLoad:true,theme:'default'});</script></body></html>"
