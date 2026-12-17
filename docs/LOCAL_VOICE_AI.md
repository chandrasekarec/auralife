# Local voice form filling

AuraLife can use a local speech-to-text and language-understanding stack to suggest booking fields from natural speech. Field suggestions are not saved as bookings: review and correct the form, choose consent options yourself, and submit it explicitly.

## What runs where

- **Speech recognition:** The booking form keeps browser speech recognition where available. Its implementation is browser-dependent and may send audio to a browser vendor's service. For local processing, use the form's **Local Whisper** recording option instead.
- **Local transcription:** The browser records audio and sends it to the self-hosted Spring API, which forwards it only to a loopback whisper.cpp server when enabled. Audio is limited to 8 MB by default and is not stored by AuraLife.
- **Field extraction:** The Spring API uses Ollama on loopback with `qwen3:0.6b`. The model is asked for only booking fields; its suggestions are validated and invalid suggestions are ignored. If Ollama is unavailable or disabled, the existing deterministic parser is used.
- **Fallback and confirmation:** Browser speech remains available where supported; if it is not, local recording is available when configured. If no speech option works, fill the form manually. Suggestions never submit a booking or set consent/notification choices.

The local endpoints are restricted to `localhost`, `127.0.0.1`, or `::1` over HTTP. Ollama cloud model tags are rejected. Do not expose the Ollama or whisper.cpp ports to the network.

## Voice feedback

Customers can submit voice feedback for their own completed sessions in English, Tamil, or Hindi. Healers and lead practitioners can review recordings only for sessions in their authorized case assignments; they do not submit practitioner observations through the customer voice-feedback workflow. Keep those internal observations in their existing, separate workflow. Original audio is stored separately from transcription and edited text. Transcription is disabled by default. If no provider is configured, the API reports it as unavailable, retains the recording, and leaves a retry option for after configuration. The feedback worker submits the selected language (`en`, `ta`, or `hi`) to the configured local whisper.cpp endpoint and does not request translation. A successful response for an actual recording is the signal that transcription is working; do not advertise transcription as available before testing it with representative recordings.

The worker is asynchronous and retries failed provider requests up to three times with backoff. `VOICE_FEEDBACK_TRANSCRIPTION_WORKER_ENABLED` controls the worker. Failed network uploads retain an account-scoped recovery copy in the current browser until submission succeeds or the customer deletes it; the interface advises against using shared devices. `VOICE_FEEDBACK_AUDIO_RETENTION_DAYS=0` keeps server-side feedback audio indefinitely; a positive day count enables the scheduled retention purge while retaining audit and feedback metadata. Audio is held in the existing PostgreSQL database and is served only through authenticated, role-checked API routes.

## Free components and licenses

| Component | Purpose | License / cost |
|---|---|---|
| Browser MediaRecorder and Web Speech APIs | Audio capture and optional browser-native recognition | Included with supported browsers. Browser-native recognition's processing location/provider is browser-controlled; it is not guaranteed to be local. |
| [whisper.cpp](https://github.com/ggml-org/whisper.cpp) | Local multilingual speech recognition | MIT-licensed software; downloaded model files are separate and have their own license terms. |
| [Whisper `tiny` multilingual model](https://huggingface.co/ggerganov/whisper.cpp) | Local speech model | Free weights; approximately 75 MiB to download. The upstream [OpenAI Whisper model license](https://github.com/openai/whisper/blob/main/LICENSE) is MIT. |
| [Ollama](https://github.com/ollama/ollama) | Local model runner | MIT-licensed software; runs on the machine with no hosted API. |
| [Qwen3 0.6B in Ollama](https://ollama.com/library/qwen3:0.6b) | Natural-language field extraction | Apache-2.0 model; Q4_K_M quantization, approximately 523 MB to download. |

No new frontend or backend package dependency is required. There are no paid API keys, subscriptions, or commercial AI services in the local path. Installing the applications and downloading models requires an internet connection; transcription and extraction can run offline after setup.

## Requirements

- Windows 10/11 x64 (the commands below are PowerShell), Java 25, Node.js/npm, Git, and the project's existing backend/frontend prerequisites.
- Visual Studio 2022 with the **Desktop development with C++** workload and CMake to build whisper.cpp.
- FFmpeg on `PATH` so whisper.cpp can convert browser-recorded WebM/Opus audio.
- Ollama for Windows and a local disk with about 600 MB free for the default Qwen model, plus about 75 MiB for Whisper `tiny` and build/runtime files.
- **8 GB RAM recommended** for running the browser, Next.js, Spring Boot, Ollama, and Whisper together. Both inference servers support CPU-only operation; two inference threads are a low-resource starting point. Actual memory, speed, and accuracy depend on hardware and audio.

## Install on Windows

### 1. Install Ollama and its model

Install Ollama from [ollama.com/download/windows](https://ollama.com/download/windows). In PowerShell:

```powershell
ollama pull qwen3:0.6b
ollama run qwen3:0.6b
```

Exit the interactive prompt after confirming it responds. Ollama's local service normally listens on `http://127.0.0.1:11434`; keep it local.

### 2. Build whisper.cpp and download the multilingual model

Install Git, CMake, and Visual Studio 2022 C++ build tools first. Then:

```powershell
git clone https://github.com/ggml-org/whisper.cpp.git
Set-Location whisper.cpp
cmake -S . -B build -DWHISPER_BUILD_SERVER=ON -DWHISPER_BUILD_TESTS=OFF -DWHISPER_BUILD_EXAMPLES=ON
cmake --build build --config Release --target whisper-server --parallel 4
New-Item -ItemType Directory -Force models | Out-Null
Invoke-WebRequest `
  -Uri "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin" `
  -OutFile "models\ggml-tiny.bin"
```

Install FFmpeg and verify `ffmpeg -version` works in the same shell. Start the server from the whisper.cpp checkout and leave it running:

```powershell
.\build\bin\whisper-server.exe `
  -m .\models\ggml-tiny.bin `
  --host 127.0.0.1 `
  --port 8178 `
  --threads 2 `
  --language auto `
  --convert
```

The server's `/inference` endpoint accepts the browser's recorded audio format. `--convert` requires FFmpeg. Do not run this upload-accepting server as Administrator or expose its port to a network.

### 3. Enable local mode in AuraLife

Copy the example environment files if you have not already:

```powershell
Copy-Item backend\.env.example backend\.env
Copy-Item frontend\.env.example frontend\.env.local
```

Keep the existing database, JWT, and CORS values needed to run AuraLife. In `backend\.env`, set:

```dotenv
SERVER_ADDRESS=127.0.0.1
VOICE_OLLAMA_ENABLED=true
VOICE_OLLAMA_BASE_URL=http://127.0.0.1:11434
VOICE_OLLAMA_MODEL=qwen3:0.6b
VOICE_WHISPER_ENABLED=true
VOICE_WHISPER_BASE_URL=http://127.0.0.1:8178
```

In `frontend\.env.local`, make sure the API base URL points to the local backend and enable the local recording option:

```dotenv
NEXT_PUBLIC_API_BASE_URL=http://localhost:8087/api/v1
NEXT_PUBLIC_LOCAL_VOICE_AI_ENABLED=true
```

Restart the backend and frontend after changing environment variables. Start the backend from `backend\` with `.\mvnw.cmd spring-boot:run`, then start the frontend from `frontend\` with `npm run dev`. The existing Supabase database configuration is still needed by the backend. The local recording option is hidden if the API URL is not loopback, preventing browser audio from being sent to a remote AuraLife API through that control.

To disable local AI, set both `VOICE_OLLAMA_ENABLED` and `VOICE_WHISPER_ENABLED` to `false` and `NEXT_PUBLIC_LOCAL_VOICE_AI_ENABLED` to `false`, then restart both applications.

## Resource tuning and limitations

- `qwen3:0.6b` is intentionally small, but a small model can misunderstand context or Tamil-English code-switching. Qwen advertises support for 100+ languages and dialects; that is not a guarantee of accuracy for Tamil, Tanglish, accents, or a particular microphone.
- Whisper `tiny` is the low-resource choice. If transcription quality is insufficient, test a larger multilingual Whisper model (at the cost of more RAM, disk, and CPU). Review every field; the system does not guarantee a correct transcript or extraction.
- `VOICE_OLLAMA_TIMEOUT` defaults to 20 seconds; `VOICE_WHISPER_TIMEOUT` defaults to 90 seconds. Audio is capped at 8 MB by default (`VOICE_MAX_AUDIO_BYTES`, with matching Spring multipart limits in `VOICE_MAX_AUDIO_SIZE` and `VOICE_MAX_REQUEST_SIZE`).
- Speech recognition and model inference run synchronously. Long recordings, low-end CPUs, or model cold starts can take time. If either local service is unavailable, the UI reports the error and the deterministic parser/manual form remain available.
- The browser-native SpeechRecognition option may use a remote browser-vendor speech service. Choose **Local Whisper** when audio must stay on the local machine. With a remote hosted AuraLife API, the local Whisper option is deliberately unavailable.
- AI output only suggests values. The user must verify/edit them; consent, notifications, and booking submission remain explicit user actions.

## References

- [whisper.cpp server usage and options](https://github.com/ggml-org/whisper.cpp/tree/master/examples/server)
- [whisper.cpp model downloads](https://github.com/ggml-org/whisper.cpp/tree/master/models)
- [Ollama Windows installation](https://ollama.com/download/windows)
- [Qwen3 0.6B model details and license](https://ollama.com/library/qwen3:0.6b)
