<p align="center">
  <img src="docs/logo.svg" width="96" height="96" alt="Lumen Logo" />
</p>

<h1 align="center">Lumen — On-Device Offline AI &amp; LAN Web Studio for Android</h1>

<p align="center">
  <strong>Turn your Android smartphone into a fully offline MoE / Multimodal LLM studio and local-network AI server.</strong><br/>
  Strata-style UFS/mmap MoE streaming · 53+ verified models · Native Vision (<code>libmtmd</code>) + PDF/OCR · Embedded LAN Web UI (HTTP + SSE)
</p>

<p align="center">
  <a href="README.md">🇹🇷 Türkçe (Default)</a> &nbsp;|&nbsp; <strong>🇬🇧 English</strong>
</p>

<p align="center">
  <a href="https://github.com/MuhammedKarabulut/lumen/releases"><img src="https://img.shields.io/badge/Release-v1.2.0%20APK-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Release v1.2.0"/></a>
  <img src="https://img.shields.io/badge/Platform-Android%209%2B%20(ARM64)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android ARM64"/>
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin Compose"/>
  <img src="https://img.shields.io/badge/Native-C%2B%2B17%20%C2%B7%20llama.cpp%20%2B%20libmtmd-00599C?style=flat-square&logo=cplusplus&logoColor=white" alt="C++17 llama.cpp"/>
  <img src="https://img.shields.io/badge/Models-53%2B%20GGUF%20(MoE%20%C2%B7%20DeepSeek%20%C2%B7%20Vision)-2BE4C6?style=flat-square" alt="53+ Models"/>
  <img src="https://img.shields.io/badge/LAN%20Web-HTTP%2F1.1%20%2B%20SSE%20Streaming-8B7CFF?style=flat-square" alt="LAN Web"/>
  <img src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" alt="MIT License"/>
</p>

---

## Overview

**Lumen** is an end-to-end **on-device AI platform for Android**, designed and engineered by **Muhammed Diyadin Karabulut**. It runs modern Large Language Models, Mixture-of-Experts (MoE) architectures, and Vision-Language Models completely offline with zero cloud APIs, zero accounts, and zero telemetry.

Key engineering pillars:
- **3-Tier ARM64 C++17 Native Inference Engine** (`i8mm + bf16 + dotprod`, `dotprod + fp16`, `baseline`) with automatic runtime CPU feature dispatch,
- **Strata-inspired UFS storage + `mmap` MoE streaming**, enabling **30B–80B MoE** models (only 1B–4B active parameters per token) on flagship smartphones,
- **Dual-Layer Offline Vision, PDF &amp; Document Pipeline** combining native `libmtmd` + `mmproj` pixel vision with universal PDFBox, `PdfRenderer` scanned-PDF OCR, ML Kit OCR &amp; Image Labeling, and pure-Kotlin Office XML parsing (`.docx`, `.xlsx`, `.pptx`),
- **Embedded Zero-Dependency HTTP/1.1 + SSE LAN Web Server**, letting any laptop, desktop, or tablet on the same Wi-Fi network chat with the phone's local LLM in real time with drag-and-drop &amp; clipboard image paste.

---

## Screenshots (Samsung Galaxy S25 Ultra · v1.2.0)

| Chat &amp; Live RAM Bar | 53+ Verified Model Catalog | RAM Cleaner &amp; Permissions |
| :---: | :---: | :---: |
| <img src="docs/screenshots/v12_chat.png" width="250" alt="Chat"/> | <img src="docs/screenshots/v12_models.png" width="250" alt="Models"/> | <img src="docs/screenshots/v12_ram_permissions.png" width="250" alt="RAM & Permissions"/> |

| Embedded LAN Web Server | Image, Camera, PDF &amp; Office Input |
| :---: | :---: |
| <img src="docs/screenshots/v12_lan_web.png" width="250" alt="LAN Web Server"/> | <img src="docs/screenshots/v12_attachments.png" width="250" alt="Attachments"/> |

---

## Engineering Highlights

### 1. High-Throughput Native Inference Engine (`C++17 / JNI`)
- **3-Tier ARM64 CPU Dispatch (`LlamaBridge.kt`):** Inspects `/proc/cpuinfo` at runtime and loads the fastest safe binary without `SIGILL`:
  - `liblumen_llm.so` → `ARMv8.6-A + dotprod + fp16 + i8mm + bf16` (Snapdragon 8 Elite &amp; modern flagships)
  - `liblumen_llm_mid.so` → `ARMv8.2-A + dotprod + fp16`
  - `liblumen_llm_base.so` → Baseline `ARMv8-A` fallback
- **Strata-Style `mmap` + UFS Streaming:** Maps GGUF weights directly via `LLAMA_LOAD_MODE_MMAP`, runs background `posix_fadvise(POSIX_FADV_WILLNEED)` cache warming for dense models, and streams sparse MoE experts on demand from fast UFS flash.
- **KV-Cache Q8_0, Flash Attention &amp; Prefix Reuse:** Cuts KV memory in half with `GGML_TYPE_Q8_0`, enables Flash Attention, and reuses shared multi-turn KV prefixes via `llama_memory_seq_rm`.
- **Heterogeneous Core Scheduling:** Reads `/sys/devices/system/cpu/cpu*/cpu_capacity` to assign separate performance-core thread counts for memory-bound decode vs. compute-bound prefill, plus RAM-aware dynamic `ubatch`.

### 2. 53+ Verified Local Models (MoE, DeepSeek, Flash, Vision &amp; Dense)
Every GGUF URL, byte size, and architecture (`qwen35moe`, `deepseek2`, `gemma4`, `gpt-oss`, `lfm2moe`, `olmoe`, `nemotron_h_moe`, `qwen3next`, `qwen3`, `phi3`, `smollm3`) is verified against the vendored `llama.cpp` runtime. Downloads run in a foreground service with HTTP `Range` resume (416-safe) and `GGUF` magic-header validation.

| Category | Highlighted Models |
| :--- | :--- |
| **MoE / Strata (17 Models)** | Qwen3.5 35B-A3B (`IQ2`/`IQ3`), GLM-4.7 Flash 30B-A3B (DeepSeek2 MLA+MoE), Gemma 4 26B-A4B, Qwen3 30B-A3B (Instruct / Coder / Thinking), OpenAI GPT-OSS 20B, DeepSeek V2 Lite 16B-A2.4B, LiquidAI LFM2 8B-A1B, AllenAI OLMoE 7B-A1B, NVIDIA Nemotron 3 Nano 30B-A3B, Qwen3-Next 80B-A3B |
| **DeepSeek Family (10 Models)** | DeepSeek V2 Lite MoE (`IQ3`/`Q4`), DeepSeek R1-0528 Qwen3 8B (`IQ3 Flash`/`Q4`), DeepSeek R1 Distill `1.5B` / `7B` / `Llama 8B` / `14B` / `32B` |
| **Multimodal Vision (5 Models)** | Qwen3.5 4B &amp; 9B Vision, Gemma 4 E2B &amp; E4B Vision, Gemma 3 4B Vision *(paired `mmproj-F16.gguf` auto-downloaded)* |
| **Dense &amp; Flash Models** | Qwen3.5 (`0.8B`–`27B`), Qwen3 (`1.7B`–`14B`), Qwen2.5 (`0.5B`–`7B`), Gemma 3 12B, Llama 3.1 8B / 3.2 3B, Phi-4 Mini / 14B, Mistral Small 24B / Ministral 8B, SmolLM3 3B |

### 3. Dual-Layer Offline Vision, PDF &amp; Document Engine
- **Native Multimodal Vision (`libmtmd` + `mmproj`):** Feeds raw image pixels directly into the vision encoder via `mtmd_helper_eval_chunks` when a Vision model is active.
- **Universal Document &amp; OCR Fallback (`AttachmentProcessor.kt`):** Works offline with **all 53 models** (including text-only Qwen3-8B &amp; DeepSeek-R1):
  - **Images &amp; Camera:** On-device **ML Kit OCR** + **ML Kit Image Labeling** extract text and visual scene labels offline.
  - **PDF (`.pdf`):** Multi-page text extraction via **PDFBox Android**, with automatic fallback to `PdfRenderer` + **ML Kit OCR** for scanned image-only PDFs.
  - **Office &amp; Code:** Zero-dependency ZIP+XML extraction for `.docx`, `.xlsx`, `.pptx`, plus source code / plain text.

### 4. Embedded LAN &amp; Localhost Web Studio (`HTTP/1.1 + SSE`)
- Runs directly inside the Android app on `0.0.0.0:8080` (`LocalWebServer.kt` + `WebServerService.kt`) with zero external server dependencies and zero CDN assets.
- Open `http://<PHONE-LAN-IP>:8080` from any device on the same Wi-Fi network for:
  - Full Aurora glassmorphic Web UI with Lumen vector logo &amp; animated `LumenOrb`,
  - Real-time **Server-Sent Events (SSE)** token streaming,
  - **Drag-and-drop** &amp; **`Ctrl+V` screenshot paste** uploading directly to the phone's offline OCR / PDF / Vision pipeline (`/api/upload`),
  - Remote **RAM Cleaning**, installed model switching, 5 synced Aurora accent themes, and shared conversation history.

### 5. One-Tap RAM Manager &amp; Android Permissions Center
- Live available RAM bar at the top of the chat screen with 1-tap **Clean RAM** (unloads `mmap`/KV buffers, clears temp cache, invokes `killBackgroundProcesses`, runs GC — freeing **~4.5 GB RAM** in a single tap on Galaxy S25 Ultra).
- Built-in Permissions Dashboard inspecting `KILL_BACKGROUND_PROCESSES`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `PACKAGE_USAGE_STATS`, `POST_NOTIFICATIONS`, plus a shortcut to **Device Care / System Memory**.

---

## System Architecture

```mermaid
flowchart TD
    subgraph Client["Client Layer"]
        A["Android App (Jetpack Compose · Aurora Glass)"]
        W["LAN / Localhost Web UI (HTML5 · Canvas · SSE)"]
    end

    subgraph Core["Application & Service Layer (Kotlin)"]
        VM["AppViewModel (StateFlow)"]
        SRV["LocalWebServer (HTTP/1.1 + SSE :8080)"]
        ATT["AttachmentProcessor (PDFBox · PdfRenderer · ML Kit OCR/Label · Office XML)"]
        REPO["ModelRepository + ModelDownloadService (Range Resume · GGUF + mmproj)"]
        RAM["DeviceProfiler & RamPermissions"]
    end

    subgraph Native["Native Inference Layer (C++17 · NDK 27)"]
        JNI["LlamaBridge (3-Tier CPU Dispatch: i8mm / dotprod / base)"]
        CPP["llama_jni.cpp (llama.cpp + libmtmd + KV Q8 + FlashAttn + mmap)"]
    end

    A --> VM
    W <-->|"HTTP / SSE / Upload"| SRV
    VM --> ATT
    SRV --> ATT
    VM --> REPO
    VM --> RAM
    VM --> JNI
    SRV --> JNI
    JNI --> CPP
```

---

## Real Hardware Benchmarks (Samsung Galaxy S25 Ultra · Snapdragon 8 Elite)

| Benchmark | Configuration | Measured Result |
| :--- | :--- | :--- |
| **Qwen3-8B (`Q4_K_M`, 5.0 GB)** | `liblumen_llm.so` (`i8mm + dotprod + bf16`), `threads=6/8`, `KV Q8`, `FlashAttn` | **6.0 – 8.0 tok/s** decode · ~12.9s cold load |
| **One-Tap RAM Cleanup** | After loading Qwen3-8B | **~4,548 MB (~4.5 GB)** freed instantly (`1.6 GB → 6.1 GB free`) |
| **Offline Image OCR + Labeling** | `1440×3120` screenshot via `/api/upload` | **< 1s** · 464 chars Turkish OCR + scene labels |
| **Offline PDF Extraction** | PDFBox + scanned-PDF `PdfRenderer` OCR fallback | **< 0.5s** · clean text extraction |
| **Release APK Size** | R8 + resource shrinking + 3 ARM64 `.so` + PDFBox + ML Kit | **~24 MB** |

---

## Quick Start &amp; Build

### 1. Build the APK Directly (No NDK Required)
All three prebuilt ARM64 native libraries (`i8mm`, `dotprod`, `baseline` with `libmtmd`) are included in `app/src/main/jniLibs/arm64-v8a/`. With Android SDK 35 and JDK 17/21 installed:

```bash
git clone https://github.com/MuhammedKarabulut/lumen.git
cd lumen
# Ensure local.properties points to your Android SDK (Android Studio creates this automatically)
./gradlew :app:assembleRelease
```

Output APK: `app/build/outputs/apk/release/app-release.apk`

### 2. Rebuild Native C++ Libraries from Scratch (Optional — NDK 27 + CMake 3.22+)
```powershell
git clone https://github.com/ggml-org/llama.cpp vendor/llama.cpp-1.1.0
powershell -ExecutionPolicy Bypass -File scripts/build-native.ps1
```

### 3. Install &amp; Access from Your PC
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
# Optional USB port forward for localhost access:
adb forward tcp:8080 tcp:8080
```
Or tap the **🌐 Web** icon in the app's top bar to view and copy your phone's live `http://<PHONE-LAN-IP>:8080` URL on the same Wi-Fi network.

---

## Privacy &amp; Security

- **100% On-Device:** All chats, images, PDFs, and preferences stay strictly in the app's private storage.
- **Zero Telemetry:** No analytics, no ads, no accounts, no cloud inference. Network access is used solely for one-time Hugging Face model downloads and the optional local Wi-Fi web server.

---

## Author

**Muhammed Diyadin Karabulut**  
🐙 GitHub: [@MuhammedKarabulut](https://github.com/MuhammedKarabulut)  
📧 `Muhammeddiyadinkarabulut@gmail.com`  

Released under the **MIT License** so developers, students, and AI enthusiasts can freely learn from, extend, and build upon on-device mobile AI engineering.

> Contributions, issues, and model suggestions are welcome. If you find Lumen useful, consider giving it a ⭐!
