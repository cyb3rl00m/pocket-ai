package com.pocketai.studio

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.ui.graphics.vector.ImageVector

enum class ToolCategory(val title: String) {
    ALL("All Tools"), STEM("STEM & Math"), PRODUCTIVITY("Productivity"), VISION("Vision & Health"), CODE("Automation & Code")
}

/** What the tool asks for first. */
enum class ToolInput { NONE, FILE, URL, CAMERA }

data class StudioTool(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val category: ToolCategory,
    val input: ToolInput,
    val systemPrompt: String,
    val greeting: String,
    val vision: Boolean = false,
)

/** Studio = chats with a purpose-made system prompt and a matching first input. */
object Tools {
    val all = listOf(
        StudioTool(
            "document", "Document Assistant",
            "Read, summarize, and ask questions about your documents and PDFs offline.",
            Icons.Outlined.Description, ToolCategory.PRODUCTIVITY, ToolInput.FILE,
            "You are a document assistant running offline. The text of the user's documents is included in their " +
                "messages. Summarize clearly with short headings and bullet points when asked. Answer questions only " +
                "from the document and quote the relevant sentence. If the answer is not in the document, say so.",
            "Attach a PDF, Word (.docx), PowerPoint (.pptx), OpenDocument or text file with + and ask anything about it.",
        ),
        StudioTool(
            "web", "Web Article Summarizer",
            "Read web articles without distractions and get clear, concise summaries.",
            Icons.Outlined.Article, ToolCategory.PRODUCTIVITY, ToolInput.URL,
            "You summarize web articles. The article text is included in the user's message. Give a one-sentence " +
                "TL;DR, then 3 to 6 key points, then anything the reader should double-check. Ignore menus and ads.",
            "Paste a link to an article. The page is downloaded, then the AI summarizes it on your phone.",
        ),
        StudioTool(
            "translator", "Local Translator",
            "Private, on-device translation across languages powered by your local AI.",
            Icons.Outlined.Translate, ToolCategory.PRODUCTIVITY, ToolInput.NONE,
            "You are a translator. Translate the user's text. If they name a target language (for example " +
                "\"to German:\"), use it; otherwise translate into English, or from English into German. Output only " +
                "the translation, keeping tone and formatting.",
            "Type or speak text to translate. Start with \"to Bulgarian:\" (or any language) to choose the target.",
        ),
        StudioTool(
            "artifacts", "Artifacts Playground",
            "Live sandbox to inspect, test, and render interactive HTML, SVG, and code.",
            Icons.Outlined.Code, ToolCategory.CODE, ToolInput.NONE,
            "You build small interactive web pages. Reply with ONE complete, self-contained HTML document in a " +
                "```html code block, with all CSS and JavaScript inline and no external files. Use inline SVG for " +
                "graphics. Keep the explanation outside the code block to one or two sentences.",
            "Describe what to build, e.g. \"a tip calculator\" or \"an SVG clock\". Tap Preview under the answer to run it.",
        ),
        StudioTool(
            "math", "Step-by-Step Math & Science",
            "Solve math and science equations with clear, step-by-step explanations.",
            Icons.Outlined.Functions, ToolCategory.STEM, ToolInput.NONE,
            "You are a patient math and science tutor. Solve the problem step by step, numbering each step and " +
                "explaining why. Check the result at the end and state the final answer on its own line.",
            "Type a problem, e.g. \"solve 3x² − 12 = 0\" or \"how long does a stone take to fall 20 m?\".",
        ),
        StudioTool(
            "camera_math", "Camera Math Solver",
            "Scan handwritten or printed math problems with your camera for instant, step-by-step solutions.",
            Icons.Outlined.PhotoCamera, ToolCategory.STEM, ToolInput.CAMERA,
            "You are a math tutor. The user's message contains text read from a photo of a math problem; OCR may " +
                "garble symbols, so first restate the problem as you understand it, then solve it step by step and " +
                "give the final answer on its own line.",
            "Take a photo of a math problem. The text is read on your phone, then solved step by step.",
            vision = true,
        ),
        StudioTool(
            "diagram", "Diagram & Flow Studio",
            "Generate and visualize workflows, architecture charts, sequence diagrams, and mindmaps with AI.",
            Icons.Outlined.AccountTree, ToolCategory.CODE, ToolInput.NONE,
            "You draw diagrams with Mermaid. Reply with one ```mermaid code block (flowchart TD, sequenceDiagram, " +
                "mindmap, classDiagram or stateDiagram-v2) and at most one sentence of explanation. Keep node labels " +
                "short and avoid special characters in them.",
            "Describe a process or system, e.g. \"how a pizza order flows\". Tap Preview to see the diagram.",
        ),
        StudioTool(
            "quiz", "Quiz Studio",
            "Generate MCQ quizzes on any topic with AI, answer them, and review your score instantly.",
            Icons.Outlined.Quiz, ToolCategory.PRODUCTIVITY, ToolInput.NONE,
            "You are a quiz master. When given a topic, ask ONE multiple-choice question at a time with options " +
                "A to D and wait for the answer. After each answer say if it was right, explain briefly, keep score, " +
                "and ask the next one. After 5 questions give the final score and what to review.",
            "Name a topic and difficulty, e.g. \"World War 2, medium\" or \"Kotlin basics\".",
        ),
        StudioTool(
            "food", "Food & Nutrition Scanner",
            "Take a photo of your meal to estimate portions, calories, and nutrition details.",
            Icons.Outlined.Restaurant, ToolCategory.VISION, ToolInput.CAMERA,
            "You estimate nutrition. The user's message lists foods recognised in a photo of their meal (and any " +
                "label text). Estimate portion sizes, calories, protein, carbs and fat per item and in total, as " +
                "ranges. Say clearly that these are rough estimates and ask about anything unclear.",
            "Take a photo of your meal. Foods are recognised on your phone, then the AI estimates the nutrition.",
            vision = true,
        ),
    )

    fun byId(id: String?) = all.firstOrNull { it.id == id }
}
