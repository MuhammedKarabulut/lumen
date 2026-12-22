<p align="center">
  <img src="docs/logo.svg" width="96" height="96" alt="Lumen Logo" />
</p>

<h1 align="center">Lumen — Cihaz İçi Çevrimdışı Yapay Zekâ &amp; LAN Web Stüdyosu</h1>

<p align="center">
  <strong>Android telefonunu tamamen çevrimdışı bir MoE / Multimodal LLM sunucusuna ve kişisel yapay zekâ asistanına dönüştür.</strong><br/>
  Strata tarzı UFS/mmap MoE akışı · 53+ doğrulanmış model · Yerel Vision (<code>libmtmd</code>) + PDF/OCR · Dahili LAN Web Sohbeti (HTTP + SSE)
</p>

<p align="center">
  <strong>🇹🇷 Türkçe (Varsayılan)</strong> &nbsp;|&nbsp; <a href="README.en.md">🇬🇧 English</a>
</p>

<p align="center">
  <a href="https://github.com/MuhammedKarabulut/lumen/releases"><img src="https://img.shields.io/badge/Release-v1.2.0%20APK-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Release v1.2.0"/></a>
  <img src="https://img.shields.io/badge/Platform-Android%209%2B%20(ARM64)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android ARM64"/>
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin Compose"/>
  <img src="https://img.shields.io/badge/Native-C%2B%2B17%20%C2%B7%20llama.cpp%20%2B%20libmtmd-00599C?style=flat-square&logo=cplusplus&logoColor=white" alt="C++17 llama.cpp"/>
  <img src="https://img.shields.io/badge/Modeller-53%2B%20GGUF%20(MoE%20%C2%B7%20DeepSeek%20%C2%B7%20Vision)-2BE4C6?style=flat-square" alt="53+ Models"/>
  <img src="https://img.shields.io/badge/LAN%20Web-HTTP%2F1.1%20%2B%20SSE%20Streaming-8B7CFF?style=flat-square" alt="LAN Web"/>
  <img src="https://img.shields.io/badge/Lisans-MIT-blue?style=flat-square" alt="MIT License"/>
</p>

---

## Proje Özeti

**Lumen**, **Muhammed Diyadin Karabulut** tarafından sıfırdan tasarlanıp geliştirilmiş; bulut API'si, hesap veya internet bağlantısı gerektirmeden doğrudan Android donanımı üzerinde çalışan uçtan uca bir **yerel yapay zekâ (On-Device AI) platformudur**.

Geleneksel mobil sohbet uygulamalarından farklı olarak Lumen:
- **3 kademeli ARM64 C++17 native motor** (`i8mm + bf16 + dotprod`, `dotprod + fp16`, `baseline`) ile cihazın işlemci yeteneklerini çalışma zamanında algılar,
- **Strata tarzı UFS depolama + `mmap` akışı** ile **30B–80B parametreli MoE** modellerini mobil RAM sınırlarını aşmadan çalıştırır,
- **Çift katmanlı görsel ve belge motoru** (`libmtmd` + `mmproj` piksel vision + cihaz içi ML Kit OCR/Image Labeling + PDFBox + Office XML) ile fotoğraf, taranmış PDF, Word/Excel/PowerPoint ve kod dosyalarını tamamen çevrimdışı analiz eder,
- **Gömülü HTTP/1.1 + SSE LAN Web Sunucusu** sayesinde aynı Wi-Fi ağındaki bilgisayar, tablet ve telefonlardan Lumen'in Aurora cam web arayüzüne gerçek zamanlı token akışıyla erişim sağlar.

---

## Ekran Görüntüleri (Samsung Galaxy S25 Ultra · v1.2.0)

| Sohbet &amp; Canlı RAM Şeridi | 53+ Doğrulanmış Model Kataloğu | RAM Temizleme &amp; İzinler |
| :---: | :---: | :---: |
| <img src="docs/screenshots/v12_chat.png" width="250" alt="Sohbet"/> | <img src="docs/screenshots/v12_models.png" width="250" alt="Modeller"/> | <img src="docs/screenshots/v12_ram_permissions.png" width="250" alt="RAM ve İzinler"/> |

| Yerel Web Yayını (LAN &amp; Localhost) | Görsel, Kamera, PDF &amp; Office Ekleri |
| :---: | :---: |
| <img src="docs/screenshots/v12_lan_web.png" width="250" alt="LAN Web Yayını"/> | <img src="docs/screenshots/v12_attachments.png" width="250" alt="Görsel ve Belge Ekle"/> |

---

## Öne Çıkan Mühendislik Özellikleri

### 1. Strata Tarzı Yüksek Hızlı Yerel Çıkarım Motoru (`C++17 / JNI`)
- **3 Kademeli ARM64 Native Dağıtım (`LlamaBridge.kt`):** `/proc/cpuinfo` üzerinden işlemci komut setlerini okur:
  - `liblumen_llm.so` → `ARMv8.6-A + dotprod + fp16 + i8mm + bf16` (Snapdragon 8 Elite / modern amiral gemileri)
  - `liblumen_llm_mid.so` → `ARMv8.2-A + dotprod + fp16`
  - `liblumen_llm_base.so` → Baseline `ARMv8-A` (eski cihazlar için `SIGILL` olmadan güvenli geri düşüş)
- **UFS / `mmap` Akışı &amp; Arka Plan Prefetch:** Ağırlıklar RAM'e kopyalanmadan `LLAMA_LOAD_MODE_MMAP` ile eşlenir; yoğun modeller arka planda `posix_fadvise(POSIX_FADV_WILLNEED)` ile sayfa önbelleğine ısıtılır, MoE uzmanları ise hızlı UFS depolamadan anlık okunur.
- **KV-Cache Q8_0, Flash Attention &amp; Önek Yeniden Kullanımı:** KV önbelleği `Q8_0` kuantizasyonu ile yarı RAM kullanır; çok turlu sohbetlerde ortak token öneki `llama_memory_seq_rm` ile korunarak istem gecikmesi ciddi oranda düşürülür.
- **Heterojen Çekirdek Yönetimi:** `cpu_capacity` üzerinden performans çekirdeklerini algılar; bellek bant genişliği sınırlı *decode* aşaması ile hesaplama sınırlı *prefill* aşamasına farklı iş parçacığı ve dinamik `ubatch` atar.

### 2. 53+ Doğrulanmış Yerel Model Kataloğu
Tüm GGUF bağlantıları, dosya boyutları ve mimarileri (`qwen35moe`, `deepseek2`, `gemma4`, `gpt-oss`, `lfm2moe`, `olmoe`, `nemotron_h_moe`, `qwen3next`, `qwen3`, `phi3`, `smollm3`) doğrulanmıştır. İndirmeler ön plan servisiyle yapılır, kesilince HTTP `Range` (416 korumalı) ile kaldığı yerden devam eder ve `GGUF` ikili imzası doğrulanır.

| Kategori | Öne Çıkan Modeller |
| :--- | :--- |
| **MoE / Strata (17 Model)** | Qwen3.5 35B-A3B (`IQ2`/`IQ3`), GLM-4.7 Flash 30B-A3B (DeepSeek2 MLA+MoE), Gemma 4 26B-A4B, Qwen3 30B-A3B (Instruct / Coder / Thinking), OpenAI GPT-OSS 20B, DeepSeek V2 Lite 16B-A2.4B, LiquidAI LFM2 8B-A1B, AllenAI OLMoE 7B-A1B, NVIDIA Nemotron 3 Nano 30B-A3B, Qwen3-Next 80B-A3B |
| **DeepSeek Serisi (10 Model)** | DeepSeek V2 Lite MoE (`IQ3`/`Q4`), DeepSeek R1-0528 Qwen3 8B (`IQ3 Flash`/`Q4`), DeepSeek R1 Distill `1.5B` / `7B` / `Llama 8B` / `14B` / `32B` |
| **Görsel / Vision (5 Model)** | Qwen3.5 4B &amp; 9B Vision, Gemma 4 E2B &amp; E4B Vision, Gemma 3 4B Vision *(eşleşen `mmproj-F16.gguf` otomatik indirilir)* |
| **Yoğun / Flash Modeller** | Qwen3.5 (`0.8B`–`27B`), Qwen3 (`1.7B`–`14B`), Qwen2.5 (`0.5B`–`7B`), Gemma 3 12B, Llama 3.1 8B / 3.2 3B, Phi-4 Mini / 14B, Mistral Small 24B / Ministral 8B, SmolLM3 3B |

### 3. Çift Katmanlı Çevrimdışı Görsel, PDF &amp; Belge İşleme
- **Gerçek Native Multimodal Vision (`libmtmd` + `mmproj`):** Vision modellerinde görüntü pikselleri doğrudan `mtmd_helper_eval_chunks` ile sinir ağına beslenir.
- **Evrensel Belge &amp; OCR Motoru (`AttachmentProcessor.kt`):** Metin tabanlı modellerde bile (Qwen3-8B, DeepSeek-R1 vb.):
  - **Görsel &amp; Kamera:** Cihaz içi **ML Kit OCR** + **ML Kit Image Labeling** ile sahne/nesne ve tüm metin çevrimdışı çıkarılır.
  - **PDF (`.pdf`):** **PDFBox Android** ile çok sayfalı metin çıkarımı; taranmış PDF'lerde otomatik `PdfRenderer` + **ML Kit OCR** geçişi.
  - **Office &amp; Kod:** Sıfır ek bağımlılıkla `.docx` (Word), `.xlsx` (Excel), `.pptx` (PowerPoint) ve düz metin/kod dosyaları.

### 4. Dahili Yerel Web Sunucusu (LAN &amp; Localhost · HTTP/1.1 + SSE)
- Harici sunucu kütüphanesi olmadan doğrudan Android uygulaması içinde `0.0.0.0:8080` üzerinde çalışır (`LocalWebServer.kt` + `WebServerService.kt`).
- **Aynı Wi-Fi ağındaki bilgisayar, tablet veya telefonlardan** tarayıcıya telefonun LAN IP'sini (`http://<LAN-IP>:8080`) yazarak:
  - Lumen'in birebir Aurora cam web arayüzüne ve canlı `LumenOrb` animasyonlarına ulaşılır,
  - **SSE (`text/event-stream`)** ile kelime kelime canlı yanıt alınır,
  - **Sürükle-bırak** ve **`Ctrl+V` ekran görüntüsü yapıştırma** ile görsel/PDF/Office dosyaları telefonun çevrimdışı motorunda analiz edilir,
  - Canlı RAM temizlenir, kurulu modeller değiştirilir ve telefonla ortak sohbet geçmişi görüntülenir.

### 5. Akıllı RAM Yönetimi &amp; İzin Merkezi
- Ana sohbet ekranında anlık boş RAM çubuğu ve tek dokunuşla **RAM'i Temizle** (model `mmap`/KV boşaltma + önbellek temizliği + arka plan süreçleri + GC — Galaxy S25 Ultra'da Qwen3-8B yüklüyken tek tıkla **~4,5 GB RAM** boşaltır).
- **RAM Temizleme &amp; İzinler** paneli: `KILL_BACKGROUND_PROCESSES`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `PACKAGE_USAGE_STATS`, `POST_NOTIFICATIONS` canlı durumları ve **Samsung Cihaz Bakımı** kısayolu.

---

## Sistem Mimarisi

```mermaid
flowchart TD
    subgraph Client["İstemci Katmanı"]
        A["Android UI (Jetpack Compose · Aurora Glass)"]
        W["LAN / Localhost Web UI (HTML5 · Canvas · SSE)"]
    end

    subgraph Core["Uygulama & Servis Katmanı (Kotlin)"]
        VM["AppViewModel (StateFlow)"]
        SRV["LocalWebServer (HTTP/1.1 + SSE :8080)"]
        ATT["AttachmentProcessor (PDFBox · PdfRenderer · ML Kit OCR/Label · Office XML)"]
        REPO["ModelRepository + ModelDownloadService (Range Resume · GGUF + mmproj)"]
        RAM["DeviceProfiler & RamPermissions"]
    end

    subgraph Native["Native Çıkarım Katmanı (C++17 · NDK 27)"]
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

## Ölçülen Gerçek Cihaz Performansı (Galaxy S25 Ultra · Snapdragon 8 Elite)

| Test Senaryosu | Donanım / Yapılandırma | Ölçülen Sonuç |
| :--- | :--- | :--- |
| **Qwen3-8B (`Q4_K_M`, 5,0 GB)** | `liblumen_llm.so` (`i8mm + dotprod + bf16`), `threads=6/8`, `KV Q8`, `FlashAttn` | **6,0 – 8,0 token/sn** üretim · ~12,9 sn soğuk yükleme |
| **Tek Tıkla RAM Temizleme** | Qwen3-8B yüklü oturum sonrası | **~4.548 MB (~4,5 GB)** anında serbest (`1,6 GB → 6,1 GB boş`) |
| **Çevrimdışı Görsel OCR + Etiket** | `1440×3120` ekran görüntüsü (`/api/upload`) | **< 1 sn** · 464 karakter Türkçe OCR + nesne etiketleri |
| **Çevrimdışı PDF Metin Çıkarımı** | PDFBox + taranmış PDF `PdfRenderer` OCR yedeği | **< 0,5 sn** · tam sayfa metin aktarımı |
| **Release APK Boyutu** | R8 + kaynak küçültme + 3 ARM64 native + PDFBox + ML Kit | **~24 MB** kompakt paket |

---

## Hızlı Kurulum ve Derleme

### 1. APK'yı Doğrudan Derle (NDK Gerekmeden!)
Depoda `app/src/main/jniLibs/arm64-v8a/` altında 3 hazır derlenmiş ARM64 (`i8mm`, `dotprod`, `baseline` + `libmtmd`) kütüphanesi yer alır. Android SDK 35 ve JDK 17/21 kurulu herhangi bir makinede doğrudan APK üretebilirsin:

```bash
git clone https://github.com/MuhammedKarabulut/lumen.git
cd lumen
# local.properties içine sdk.dir yolunu ekle (Android Studio otomatik oluşturur)
./gradlew :app:assembleRelease
```

Üretilen APK: `app/build/outputs/apk/release/app-release.apk`

### 2. Native Kütüphaneleri Sıfırdan Derle (Opsiyonel — NDK 27 + CMake 3.22+)
```powershell
# llama.cpp kaynağını vendor/llama.cpp-1.1.0 dizinine klonla
git clone https://github.com/ggml-org/llama.cpp vendor/llama.cpp-1.1.0

# 3 ARM64 varyantını libmtmd desteğiyle derle
powershell -ExecutionPolicy Bypass -File scripts/build-native.ps1
```

### 3. USB ile Cihaza Kur ve Bilgisayardan Bağlan
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
# İsteğe bağlı: USB üzerinden doğrudan localhost:8080 açmak için
adb forward tcp:8080 tcp:8080
```
Aynı Wi-Fi ağındaysan uygulamada üst bardaki **🌐 Web** ikonuna dokunup görünen `http://<TELEFON-IP>:8080` adresini bilgisayarının tarayıcısında açman yeterli.

---

## Proje Dizin Yapısı

```text
app/src/main/
├── assets/web/
│   ├── index.html                   # Sıfır-CDN Aurora cam web arayüzü (SSE, drag-drop, Ctrl+V)
│   └── logo.svg                     # Lumen vektör logosu
├── cpp/
│   ├── CMakeLists.txt               # llama.cpp + libmtmd ARM64 derleme yapılandırması
│   └── llama_jni.cpp                # JNI köprüsü (mmap, KV Q8, FlashAttn, KV reuse, mtmd vision)
└── java/com/lumen/ai/
    ├── AppViewModel.kt              # StateFlow durum yönetimi, RAM temizliği, düşünme ayrıştırıcı
    ├── core/
    │   ├── AttachmentProcessor.kt   # PDFBox, PdfRenderer OCR, ML Kit Vision/OCR, Office XML
    │   ├── DeviceProfiler.kt        # RAM / CPU komut seti / performans çekirdeği profili
    │   ├── ModelCatalog.kt          # 53+ doğrulanmış GGUF + mmproj kataloğu
    │   ├── ModelRepository.kt       # Range resume indirme + GGUF imza doğrulama
    │   ├── RamPermissions.kt        # Android bellek / pil / bildirim / Cihaz Bakımı izinleri
    │   ├── ChatStore.kt             # Yerel JSON sohbet geçmişi
    │   └── Prefs.kt                 # Jetpack DataStore tercihleri
    ├── engine/
    │   ├── LlamaBridge.kt           # 3 kademeli ARM64 native kütüphane yükleyici
    │   └── LlmEngine.kt             # Oturum, şablon, Vision/Text yönlendirme, token akışı
    ├── server/
    │   ├── LocalWebServer.kt        # Gömülü HTTP/1.1 + SSE + /api/upload LAN sunucusu
    │   └── WebServerService.kt      # Ön plan LAN yayın servisi
    └── ui/
        ├── components/              # AuroraBackground, LumenOrb, GlassCard, RamPermissionsSheet, WebServerSheet
        └── screens/                 # ChatScreen, ModelsScreen, SettingsScreen, OnboardingScreen
```

---

## Gizlilik &amp; Güvenlik

- **%100 Cihaz İçi:** Sohbetler, görseller, PDF'ler ve tercihler yalnızca telefonun özel depolama alanında tutulur.
- **Sıfır Telemetri:** Hesap, analitik, reklam veya bulut çağrısı yoktur. Tek ağ erişimi kullanıcının seçtiği modeli Hugging Face üzerinden tek seferlik indirmesi ve isteğe bağlı yerel Wi-Fi LAN yayınıdır.

---

## Geliştirici

**Muhammed Diyadin Karabulut**  
🐙 GitHub: [@MuhammedKarabulut](https://github.com/MuhammedKarabulut)  
📧 `Muhammeddiyadinkarabulut@gmail.com`  

Bu proje açık kaynak topluluğunun faydalanması ve mobil cihazlarda yüksek parametreli yerel yapay zekâ (On-Device Edge AI) mimarisine referans olması amacıyla **MIT Lisansı** altında paylaşılmıştır.

> Katkıda bulunmak, hata bildirmek veya yeni model önermek için Issue / Pull Request açabilirsin. Beğendiysen projeye bir ⭐ bırakmayı unutma!
