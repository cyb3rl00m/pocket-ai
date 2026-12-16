# Pocket AI

Chat with AI models that run **fully offline on your Android phone**.

Four tabs in a floating bar, with a big **+** button for a new chat:

- **HUB** – quantized GGUF models from Hugging Face: *Recommended* (picked by the compatibility scanner), *Newest*, *Popular*, *Trending*, *Bookmarked*, plus search and filters. Each card shows size, estimated RAM, tags, a bookmark button and a one-tap download of the best file for your phone, with a warning when a model may run slowly. The chip at the top shows how much model your phone can hold.
- **CHATS** – chat history with a clear-all button. Pick or switch the model in each chat.
- **STUDIO** – ready-made tools: Document Assistant (PDF, Word .docx, PowerPoint .pptx, OpenDocument, text), Web Article Summarizer, Local Translator, Artifacts Playground (runs HTML/SVG), Step-by-Step Math & Science, Camera Math Solver, Diagram & Flow Studio (Mermaid, rendered offline), Quiz Studio, Food & Nutrition Scanner.
- **SETTINGS** – General, AI Skills (artifact mode, voice recognition status, auto read-aloud, speech rate, test voice), AI Engine (temperature, top-k, top-p, max tokens), Storage (RAM, free space, flush context cache, models, export/restore chats), About.
- **In every chat** – voice conversation mode, mic dictation, **+** for documents, PDFs, images and camera photos, and under each answer: tokens per second, time, and how much of the context window is used.

## Install

Download the latest `PocketAI-*.apk` from [Releases](../../releases) and open it on your phone (arm64, Android 9+).

## How it works

| Part | Where |
| --- | --- |
| Inference | [llama.cpp](https://github.com/ggml-org/llama.cpp) (git submodule, `third_party/llama.cpp`) through a small JNI bridge: `app/src/main/cpp/pocket_llm.cpp`. CPU kernels are picked at runtime for each phone's CPU. The prompt cache is reused between turns, so long chats stay fast. |
| Device scan | `device/DeviceScanner.kt` – model budget ≈ 45 % of RAM, scaled down for weak CPUs |
| Hugging Face | `market/HuggingFace.kt` – public Hub API, `filter=gguf`, sorted by `trendingScore` / `downloads` |
| Downloads | Android `DownloadManager` (continues in the background) into the app's own storage |
| Chats | JSON files in app-private storage (`data/ChatStore.kt`) |
| Voice | Android `SpeechRecognizer` + `TextToSpeech` (`voice/Voice.kt`) |
| Documents | PdfBox for PDF (OCR fallback for scans); .docx/.pptx/.odt read straight from their XML |
| Diagrams | Mermaid bundled in `app/src/main/assets`, rendered in a WebView |
| UI | Jetpack Compose, Material 3, OLED black theme |

## Build

```
git clone --recursive https://github.com/cyb3rl00m/pocket-ai
cd pocket-ai
./gradlew assembleRelease
```

Needs JDK 17 and the Android SDK; Gradle downloads NDK 29 and CMake 3.31.6 if missing.
Every push to `main` builds the APK with GitHub Actions and publishes a release.

### Stable signing (optional)

Without secrets, CI signs with a cached debug key. To use your own key, add these repository secrets:
`POCKETAI_KEYSTORE_B64` (base64 of the .jks), `POCKETAI_KEYSTORE_PASSWORD`, `POCKETAI_KEY_ALIAS`, `POCKETAI_KEY_PASSWORD`.

## Limits

- Text models only. Images are turned into text on the phone (labels + OCR), so the model "sees" what ML Kit found, not the pixels.
- Single-file GGUF only (split `-00001-of-0000N` files are hidden).
- Gated repos that need a Hugging Face login will fail to download.
