# AyX Enhance

AI photo enhancer — blur photo ko clear + HD banao. Package `ayx.enhance`.

## Features
- Photo pick (gallery / share-intent se bhi)
- **Real AI model on-device:** Real-ESRGAN-General-x4v3 TFLite
  (`app/src/main/assets/real_esrgan_x4v3.tflite`, 4.7 MB) — 128px tiles,
  4x super-resolution, target 2x / 4096px cap, progress % UI me.
  Model fail ho to colour pipeline fallback. Photo phone se bahar nahi jati
- Sab default auto-adjust model se (face/photo type auto-detect), colour sliders nahi
- Background blur (portrait bokeh, subject sharp) on/off + strength
- HD Face Model Pack first-run download ~547 MB: GFPGAN v1.4 ONNX 170 MB
  (Hugging Face momoapps/optimix-models, SHA-256 verified, Apache-2.0) +
  CodeFormer ONNX 377 MB (zacharyhavers/crisp-local-models), ONNX Runtime se
  face restore; pack na ho to sirf Real-ESRGAN pipeline
- Before/After drag slider
- Save to Gallery (`Pictures/AyXEnhance`) + Share
- AMOLED black, AyXlate cards style (22dp card, pill header, green accent),
  smooth spring press/enter animation
- Ads unlock: first install **1.5 hours free**, fir **1 ad = 2 hours**
  (imayx.in backend pattern, `AdUnlock.BACKEND_BASE`)

## Baki wiring (release se pehle)
- `TODO(ad-sdk)`: rewarded ad SDK; verified completion par hi
  `AdUnlock.grantAdReward()` (abhi 5s placeholder countdown hai)
- Backend: device register + S2S callback se server-side credit

## Build
AGP 8.7.3, Gradle 8.9, Kotlin 1.9.24, Compose Compiler 1.5.14,
Compose BOM 2024.09, material 1.12.0. Signing env se:
`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`
(V1+V2+V3). Version 1.2.0 (3).
