# UltraRawFilmPro Architecture Summary
UltraRawFilmPro is a professional camera application designed for high-fidelity image capture.
It leverages the Camera2 API to capture raw DNG data directly for maximum dynamic range.
The app features an extensive library of 68 analog films, each with unique chemical properties.
Advanced OpenGL ES 3.0 shaders simulate authentic grain and color characteristics of each stock.
A sophisticated "Cuarto Oscuro" (Darkroom) provides a dedicated post-capture development workspace.
The UI is heavily inspired by professional systems like Leica, Hasselblad, and Expert RAW.
It supports 9 specialized camera modes, including ASTRO, CINE, and MACRO_ESTUDIO.
A master HUD tools button allows instant toggling of focus peaking and exposure meters.
Users can manage a personal Favorites system (★) for films, modes, and custom recipes.
The Celestial Planner tool assists in planning high-precision astronomical photography.
The architecture separates state management via ViewModels from the UI components.
Real-time preview rendering incorporates mode-specific cropping and color grading.
The bottom control panel provides a tactile interface for manual ISO and shutter adjustments.
Roll management tracks film capacity and usage with an analog-inspired workflow.
The visual language uses Matte Black with Leica Red and Hasselblad Orange accents.

## Lecciones Aprendidas y Reglas Críticas (No Repetir)
1. **Nunca apagar el `ExecutorService` dentro de `closeCamera()` al cambiar de lente.** Hacerlo solo en `release()` para evitar `RejectedExecutionException`.
2. **En `FilmRenderer.kt`, intercambiar siempre `previewWidth` y `previewHeight` cuando `SENSOR_ORIENTATION` sea 90° o 270°** antes de calcular la relación de aspecto 3:4, para evitar imágenes estiradas.
3. **En Samsung Galaxy S21 Ultra (Android 15), enrutar las lentes 0.6x / 1x / 3x / 10x mediante `OutputConfiguration.setPhysicalCameraId()`** con respaldo en `CONTROL_ZOOM_RATIO`.
4. **Después de cada cambio de código, validar compilación con `.\gradlew assembleDebug`.**