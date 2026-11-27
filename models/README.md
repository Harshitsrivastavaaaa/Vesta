# Ready-made models

Files here are downloaded, not trained in this project. They get copied onto the phone (see the
main README); the app never bundles them because they're large.

## Qwen3.5-0.8B_mixed48_h1024.litertlm: Vesta's main brain

| | |
|---|---|
| Model | Qwen3.5 0.8B by the Qwen team (Alibaba), text-only, for Google LiteRT-LM |
| Why this one | The best model that fits a 3 GB phone: newer and stronger than Qwen3 0.6B, speaks Hindi, has a tool-calling chat template |
| Architecture | Hybrid: 18 Gated DeltaNet (linear attention) + 6 full-attention layers, 4,096-token context |
| Compression | Mixed 4/8-bit weights (Hadamard), fp32 activations |
| Source | https://huggingface.co/litert-community/Qwen3.5-0.8B |
| License | Apache-2.0 |
| Size | 486,539,264 bytes (464 MB) |
| SHA-256 | `61c65dbcaa86461184df1b60a82941c5d3e65fb535411d1b2192ccf222e98b35` |
| Runtime | `com.google.ai.edge.litertlm:litertlm-android:0.20.0` (needs 0.20+), CPU backend, thinking off |
| On the phone | `Android/data/com.voiceagent.minichat/files/models/` |

Copy it to the phone (from the project root, phone plugged in):
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" push models\Qwen3.5-0.8B_mixed48_h1024.litertlm /sdcard/Android/data/com.voiceagent.minichat/files/models/
```

Check a download:
```powershell
(Get-FileHash -Algorithm SHA256 Qwen3.5-0.8B_mixed48_h1024.litertlm).Hash.ToLower()
```

Models that were considered and why they weren't used on this phone (Galaxy A20, 2.8 GB RAM):
Gemma 4 E2B (1.9–2.5 GB, too big), Qwen3 1.7B (932 MB, too much memory), LFM2.5 1.2B (no Hindi).
The earlier Qwen3 0.6B was replaced by this model.
