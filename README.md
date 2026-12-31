# AyX Enhance

AI photo enhancer — blur photo ko clear + HD banao. Package `ayx.enhance`.

## Features
- Photo pick (gallery / share-intent se bhi)
- On-device enhance: 2x HD upscale (4096px cap), sharpness, contrast,
  colour, brightness sliders — photo phone se bahar nahi jati
- Before/After drag slider
- Save to Gallery (`Pictures/AyXEnhance`) + Share
- AMOLED black, AyXlate cards style (22dp card, pill header, green accent),
  smooth spring press/enter animation
- Ads unlock: first install **1.5 hours free**, fir **1 ad = 2 hours**
  (imayx.in backend pattern, `AdUnlock.BACKEND_BASE`)

## Baki wiring (release se pehle)
- `TODO(ad-sdk)`: rewarded ad SDK; verified completion par hi
  `AdUnlock.grantAdReward()` (abhi 5s placeholder countdown hai)
- `TODO(hf-model)`: free Hugging Face model hook `EnhanceEngine.enhanceRemote()`
  — fail ho to on-device engine fallback ready hai
- Backend: device register + S2S callback se server-side credit

## Build
AGP 8.7.3, Gradle 8.9, Kotlin 1.9.24, Compose Compiler 1.5.14,
Compose BOM 2024.09, material 1.12.0. Signing env se:
`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`
(V1+V2+V3). Version 1.0.0 (1).
