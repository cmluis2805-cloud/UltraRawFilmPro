# UltraRaw Film Pro — RAW Pipeline & OpenGL ES 3.0 Architecture

## Overview
UltraRaw Film Pro implements a state-of-the-art, non-destructive RAW DNG and analog film emulation pipeline designed for flagship Android hardware (Samsung Galaxy S21 Ultra).

---

## 1. Capture Pipeline (`CameraController.kt` & `RawDngSaver.kt`)
- **Raw Capture**: Captures 12-bit `RAW_SENSOR` buffers via Camera2 API.
- **Strict Separation**: Guarantees exact pairing by `SENSOR_TIMESTAMP` between `Image` and `TotalCaptureResult` to save valid, uncorrupted `.dng` files in DCIM/UltraRawFilmPro.
- **Single ExecutorService**: Background operations run on dedicated single-thread executors to maintain 60 FPS viewfinder fluidity.

---

## 2. Real-Time GPU Preview (`FilmRenderer.kt` & Shaders)
- **OpenGL ES 3.0 Pipeline**:
  - 3D LUT texture (`sampler3D`) loaded from 59+ `.cube` files or imported HaldCLUT `.png`.
  - Halation optical blur grid (180x120 separable blur).
  - Correlated procedural organic grain.
  - False Color IRE cinema map, Focus Peaking edge detection, and highlight Zebras.

---

## 3. Computational Stacking (`ComputationalRawStacker.kt`)
- **Multi-Frame Fusion**:
  - Telephoto Super Resolution (3x / 10x) via sub-pixel block alignment and weighted average.
  - Astro / Night Stacking with sky alignment.
  - 16-bit Linear HDR multi-exposure merging.

---

## 4. Darkroom v2 Development (`DarkroomDeveloper.kt`)
- **Non-Destructive Processing**:
  - Operates on decoded bitmaps without modifying original `.dng` files.
  - Tone response curves: M-Film Logistic, AgX Cinematic, Sigmoid High-DR.
  - Enlarging paper profiles & AI Shadow Denoise.
  - Lossless 16-bit TIFF export & JPEG with 35mm negative borders.
