UltraRaw Film Pro

Flagship-grade native manual camera application for Android (engineered for Samsung Galaxy S21 Ultra / Camera2 API) that fuses unprocessed 12-bit/16-bit RAW DNG capture, computational flagship AI features, real-time OpenGL ES 3.0 analog film emulation (68 film stocks), and a Leica + Hasselblad + Samsung Expert RAW tactile workflow.

Vision & Full Feature Set


1. Pure Optical Capture & Flagship Hardware Control

• Unprocessed RAW DNG + Computational RAW: Switch seamlessly between pure single-frame 12-bit RAW DNG (zero artificial sharpening or noise reduction) and multi-frame computational RAW fusion for maximum dynamic range.
• Dedicated Physical Quad-Lens Routing: Direct hardware access to all four rear optics (0.6x 13mm Ultra-Wide, 1x 24mm Wide, 3x 70mm Telephoto, and 10x 240mm Periscope) via OutputConfiguration.setPhysicalCameraId.
• Full Manual Controls: Tactile graduated dials with haptic feedback for ISO, Shutter Speed (SPEED), Exposure Compensation (EV), Manual Focus (FOCUS), and White Balance (WB in Kelvin), each featuring an instant AUTO toggle.

2. Flagship AI & Computational Photography Suite

• AI Scene & Subject Detection: Real-time subject tracking (eye/face AF, pets, vehicles, and street subjects) with optional automatic parameter suggestions when shooting in hybrid mode.
• Multi-Frame Night & Astrophotography Stacking: Dedicated long-exposure alignment and star-trail/Milky Way stacking engine with a night-vision red monochrome UI mode.
• AI Super-Resolution & Telephoto Stabilization: Multi-frame detail reconstruction for 3x (70mm) and 10x (240mm) periscope shots.
• Smart Computational HDR & Portrait Depth: Highlight recovery and natural optical bokeh simulation driven by depth estimation while preserving the clean RAW negative.
• Instant "Natural" Reset (NATURAL Button): One-tap hardware/software reset that disables all film simulations, LUTs, grain, halation, and manual overrides to deliver a pure, faithful natural photograph immediately.

3. Analog Film Emulation Engine & Built-in Darkroom

• 68 Classic Film Stocks: Real-time GPU rendering powered by 3D LUTs (.cube), characteristic film log curves, separable halation, and procedural organic grain across Kodak, Fujifilm, Ilford, Agfa, Cinestill, Lomography, and Rollei emulsions.
• Classic Film Roll Mode: Optional 12 / 24 / 36 exposure roll counter simulating authentic analog shooting discipline.
• Integrated Darkroom: Contact sheet and loupe viewer to inspect, compare, and develop DNG negatives into full-resolution JPEGs.

4. Flagship Hybrid Interface (Leica + Hasselblad + Expert RAW)

• Clean One UI Expert RAW Layout: Pure OLED black (#000000) interface with a completely unobstructed 3:4 portrait viewfinder, amber-yellow (#FFD600) active manual accents, and a master Tools / Options drawer organized into 5 workflow tabs:
	1. Modes & Recipes (★): 9 specialized camera modes (Street, Landscape, Portrait, Astro, Master, 1:1 Medium Format, 2.39:1 Cinema, Macro Studio, Monochrom) plus custom saved presets.
	2. Films & Roll: Full 68-film catalog with ★ Favorites, grain/halation toggles, and roll length selector.
	3. Exposure & Focus (HUD): Live RGB Histogram, Hasselblad-style exposure meter (-2..0..+2), Focus Peaking (Red/Green/Yellow), Highlight Zebras, and a one-tap Pure Viewfinder toggle.
	4. Framing & Level: Gyroscope Horizon Level, composition grids (Rule of Thirds, Golden Ratio, Fibonacci Spiral, Diagonals), and aspect ratio masks.
	5. Field & RAW Tools: Offline Celestial Planner (Golden Hour, Blue Hour, Sun/Moon rise & set, Moon phase, and Milky Way Galactic Center window), RAW / RAW+JPEG selector, self-timer (2s/5s/10s), and haptic controls.

Current Status & Implementation Roadmap

1. Camera Lifecycle & Orientation Stability: Finalize ExecutorService lifecycle handling in CameraController.kt to eliminate RejectedExecutionException on startup and verify 3:4 portrait SurfaceTexture matrix alignment in FilmRenderer.kt.
2. Physical Quad-Lens Verification: Confirm seamless switching across all four Galaxy S21 Ultra physical lenses (0.6x, 1x, 3x, 10x).
3. One UI Polish & Instant Natural Button: Finalize the 5-tab Options drawer and top-bar NATURAL instant reset button.
4. AI & Computational Modules Integration: Implement multi-frame night/astro stacking, AI subject tracking AF, and super-resolution telephoto fusion on top of the stable Camera2 RAW pipeline.

Build & Automated Device Testing

1. Open the root directory in Android Studio or run .\gradlew assembleDebug in PowerShell.
2. With an Android device connected via USB (USB Debugging enabled), run .\probar_en_celular.ps1 to automatically install the APK, grant runtime permissions, capture UI verification screenshots, and validate .dng RAW file creation.

Credits & Legal Disclaimer

• Trademarks Notice: Film stock names, optical manufacturers, and camera references (Kodak, Fujifilm, Ilford, Agfa, Leica, Hasselblad, Samsung Expert RAW) are trademarks of their respective owners and are used strictly for descriptive and colorimetric reference purposes.
• Colorimetric Resources: The .cube LUT tables and response curves are based on open-source profiles from the analog photography and RAW processing community.




ESPAÑOL

UltraRaw Film Pro

Aplicación nativa de cámara manual de nivel buque insignia para Android (diseñada y optimizada para Samsung Galaxy S21 Ultra / Camera2 API) que fusiona captura RAW DNG pura de 12-bit/16-bit, funciones de IA y fotografía computacional, emulación analógica en tiempo real mediante OpenGL ES 3.0 (68 películas) y una experiencia táctil inspirada en Leica + Hasselblad + Samsung Expert RAW.

Visión y Conjunto Completo de Funciones


1. Captura Óptica Pura y Control de Hardware Insignia

• RAW DNG Puro + RAW Computacional: Alterna al instante entre captura RAW DNG de un solo cuadro de 12-bit sin procesar (cero reducción de ruido o nitidez artificial) y fusión RAW computacional multi-cuadro para rango dinámico extremo.
• Enrutamiento Dedicado de Cuádruple Lente Física: Acceso directo por hardware a las cuatro ópticas traseras (0.6x 13mm Ultra Gran Angular, 1x 24mm Principal, 3x 70mm Teleobjetivo y 10x 240mm Periscopio) mediante OutputConfiguration.setPhysicalCameraId.
• Controles Manuales Completos: Diales táctiles graduados con vibración háptica para ISO, Velocidad de Obturación (SPEED), Compensación de Exposición (EV), Enfoque Manual (FOCUS) y Balance de Blancos (WB en Kelvin), cada uno con botón instantáneo AUTO.

2. Suite de IA y Fotografía Computacional de Buque Insignia

• Detección de Escena y Seguimiento de Sujeto por IA: Enfoque automático inteligente en tiempo real (detección de ojos/rostros, mascotas, vehículos y sujetos urbanos) con sugerencias opcionales de parámetros en modo híbrido.
• Apilado Multi-Cuadro Nocturno y Astrofotografía: Motor de alineación de larga exposición y apilado de estrellas / Vía Láctea con interfaz monocromática roja de visión nocturna.
• Súper Resolución por IA y Estabilización Teleobjetivo: Reconstrucción de detalle multi-cuadro para tomas a 3x (70mm) y 10x (240mm).
• HDR Computacional Inteligente y Profundidad de Retrato: Recuperación de altas luces y desenfoque óptico natural guiado por estimación de profundidad, conservando siempre el negativo RAW limpio.
• Botón Instantáneo "Toma Natural" (NATURAL): Restablecimiento de un toque que desactiva simulaciones de película, LUTs, grano, halación y ajustes manuales para entregar una fotografía pura y fiel al instante.

3. Motor de Emulación Analógica y Cuarto Oscuro Integrado

• 68 Películas Clásicas: Renderizado en vivo en GPU con tablas 3D LUT (.cube), curvas logarítmicas características de película, halación separada y grano procedural orgánico de Kodak, Fujifilm, Ilford, Agfa, Cinestill, Lomography y Rollei.
• Modo Carrete Clásico: Contador opcional de 12 / 24 / 36 exposiciones que simula la disciplina de un rollo analógico real.
• Cuarto Oscuro Integrado: Hoja de contactos y lupa para inspeccionar, comparar y revelar negativos DNG directamente a JPEG de máxima resolución.

4. Interfaz Híbrida Insignia (Leica + Hasselblad + Expert RAW)

• Diseño Limpio One UI Expert RAW: Interfaz en negro OLED puro (#000000) con visor vertical 3:4 completamente despejado, acentos amarillo ámbar (#FFD600) en controles manuales/activos y un panel desplegable de Herramientas / Opciones organizado en 5 pestañas por flujo de trabajo:
	1. Modos y Recetas (★): 9 modos especializados (Calle, Paisaje, Retrato, Astro, Maestro, 1:1 Medio Formato, 2.39:1 Cine, Macro Estudio, Monochrom) más recetas personalizadas guardadas.
	2. Películas y Carrete: Catálogo completo de 68 emulsiones con ★ Favoritos, interruptores de grano/halación y selector de capacidad de carrete.
	3. Exposición y Enfoque (HUD): Histograma RGB en vivo, exposímetro estilo Hasselblad (-2..0..+2), Focus Peaking (Rojo/Verde/Amarillo), Cebras de altas luces y botón Visor Puro de un toque.
	4. Encuadre y Nivel: Nivel de horizonte por giroscopio, rejillas de composición (Regla de Tercios, Proporción Áurea, Espiral de Fibonacci, Diagonales) y máscaras de relación de aspecto.
	5. Campo y Archivos RAW: Planificador Celeste offline (Hora Dorada, Hora Azul, salida/puesta de Sol y Luna, fase lunar y ventana del Centro Galáctico de la Vía Láctea), selector RAW / RAW+JPEG, temporizador (2s/5s/10s) y control háptico.

Estado Actual y Hoja de Ruta (Objetivo Final)

1. Estabilidad de Ciclo de Vida y Orientación: Finalizar el manejo del ExecutorService en CameraController.kt para eliminar RejectedExecutionException al iniciar y confirmar la alineación vertical 3:4 del SurfaceTexture en FilmRenderer.kt.
2. Verificación de Cuádruple Lente Física: Confirmar la conmutación fluida entre las cuatro lentes físicas del Galaxy S21 Ultra (0.6x, 1x, 3x, 10x).
3. Pulido One UI y Botón Natural: Consolidar el panel de Opciones de 5 pestañas y el botón superior de restauración instantánea NATURAL.
4. Integración de Módulos de IA y Computacional: Implementar apilado multi-cuadro nocturno/astro, seguimiento de sujetos por IA y fusión de súper resolución teleobjetivo sobre la tubería estable Camera2 RAW.

Compilación y Pruebas Automatizadas en Dispositivo

1. Abre la carpeta raíz en Android Studio o ejecuta .\gradlew assembleDebug en PowerShell.
2. Con tu teléfono Android conectado por USB (Depuración USB activada), ejecuta .\probar_en_celular.ps1 para instalar automáticamente el APK, conceder permisos, tomar capturas de verificación y validar la creación de archivos .dng.

Créditos y Aviso Legal

• Aviso de Marcas: Los nombres de películas, fabricantes ópticos y cámaras mencionados (Kodak, Fujifilm, Ilford, Agfa, Leica, Hasselblad, Samsung Expert RAW) son marcas registradas de sus respectivos propietarios y se utilizan únicamente con fines descriptivos y de referencia colorimétrica.
• Recursos Colorimétricos: Las tablas .cube y curvas de respuesta están basadas en perfiles abiertos de la comunidad de fotografía analógica y procesamiento RAW.
