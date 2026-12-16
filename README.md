# Pocket AI

Chat with AI models that run **fully offline on your Android phone**.

- **Marketplace** – browse quantized GGUF models from Hugging Face: *For you* (picked by the built-in compatibility scanner), *Trending*, *Popular*, plus search. Every model and file is rated for your phone: *Runs great*, *Runs OK* or *Too heavy*.
- **Compatibility scanner** – runs silently at start-up; reads RAM, CPU cores, clock speed and CPU features (dotprod, i8mm) and works out the largest model your phone can hold.
- **Chat** – pick an installed model, chat, switch models, full chat history with a *Clear all* button.
- **Voice mode** – hands-free conversation: you talk, the AI waits, answers out loud, then listens again. Tap the circle to interrupt.
- **Dictation** – the mic button in the text bar turns your speech into text.
- **Attachments** – the **+** button sends images, PDFs and text files. Images are analysed on the phone (object labels + text recognition with ML Kit); PDFs are read with PdfBox (scanned PDFs fall back to OCR).
- **Stats under every answer** – tokens per second, total time, and how much of the context window is used.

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
| UI | Jetpack Compose, Material 3 |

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
