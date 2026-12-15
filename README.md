# UltraRaw Film Pro 🎞️📸

An advanced, professional Android Pro Camera application inspired by Leica, Samsung Expert RAW, and PhotonCamera, built with Kotlin, Jetpack Compose, and OpenGL ES 3.0.

## Key Features & Architecture

### 1. Mirrorless EVF UI & Real Manual Dials
- **OLED Black (`#000000`) Aesthetic** with amber (`#FFD600`) accents.
- **Top EVF Bar**: Instant `NATURAL` reset button, `RAW / COMP` toggle, `2X EXP` Double Exposure, Pure Viewfinder mode, and Tools Drawer (`☰`).
- **Lens Selector Ring**: Direct optical switching for **13mm (0.6x)**, **24mm (1x)**, **70mm (3x)**, and **240mm (10x)**.
- **Graduated Touch Dials**: Real-time tactile sliders for **ISO**, **SPEED**, **EV**, **FOCUS**, and **WB (Kelvin)** with true Camera2 `CaptureRequest` parameter binding.

### 2. M-Film 3D Canister Carousel (68+ Emulsions)
- **3D 35mm Film Canisters**: Realistic metallic top/bottom caps, spool axis, and vertical sprocket perforations.
- **Coverflow 3D Perspective**: Smooth horizontal swiping with depth scaling from small to large.
- **Live Preview Simulation**: Real-time OpenGL ES 3.0 3D LUT (`.cube`) processing, optical halation, and correlated organic grain.

### 3. Darkroom v2 & TIFF 16-bit Export
- **Contact Sheet & Loupe**: Perforated film strip borders, EXIF telemetry, and favorite protection (`★`).
- **Before / After Split-View**: Draggable vertical comparison line.
- **Tone Curves & Enlarging Papers**: M-Film Logistic, AgX Cinematic, and Sigmoid High-DR curves, plus enlarging paper profiles (Glossy, Matte, Baryta).
- **Lossless Export**: 16-bit TIFF uncompressed export alongside JPEG with negative print borders and EXIF metadata.

### 4. Computational RAW Stacking
- **Super Resolution (3x & 10x)**: Multi-frame sub-pixel alignment and robust weighted averaging.
- **Astro / Night Stacking**: Star alignment (Sky-Align) and max-luminance star trails.
- **Linear HDR (16-bit)**: Fast multi-exposure fusion for extreme dynamic range.

### 5. Advanced Photographic Tools & Watch Remote
- **Ghost Reference / Framing Trace**: Superimpose gallery photos or viewfinder snapshots with opacity control and edge tracing (`CONTORNOS`).
- **Leica Rangefinder Frame**: 35mm and 50mm framing lines with dimmed outer area.
- **Analog Imperfections**: Optional Light Leaks, Vintage Optics (vignette & chromatic aberration), and Irregular Chemistry.
- **Bluetooth AVRCP Remote**: Control shutter, lens switching, and timer wirelessly from smartwatch media controls (Huawei Watch Fit 3 / Galaxy Watch).
- **AI Shot Advisor & Subject Tracker**: Offline scene analysis recommending optimal lenses and M-Film stocks.
