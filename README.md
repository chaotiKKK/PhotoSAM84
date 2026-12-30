# PhotoSAM84

Touch-first photo, PDF and text-document editor for Android 10+ (API 29+), built with Kotlin, Jetpack Compose (Material 3, Dynamic Color) and an OpenGL ES 3.0 renderer.

## Features

- **Documents**: new documents in px / mm / inch with DPI and transparent, white or coloured background. Opens JPG, PNG, WebP, HEIC, GIF (first frame), PSD (layers, masks, RLE), PDF (page render) and text documents (.txt, .md). Saves PNG, JPG, WebP, layered PSD, PDF, TXT, native `.pforge` project and shares through the Android share sheet. Autosave with crash recovery, recent gallery.
- **Layers**: unlimited layers, drag handle to reorder, visibility, opacity, 17 blend modes, paintable layer masks, clipping masks, layer effects toggle, rename, duplicate, delete, merge down, import layer.
- **Tools**: brush (round, calligraphy, texture, airbrush, spray) with size, hardness, opacity, flow, spacing, jitter, stabilizer, pressure; eraser (also on mask); smudge; clone stamp with source point; heal; eyedropper with magnifier loupe; fill bucket; gradients (linear, radial, angle, reflected, diamond); text layers; shapes (rectangle, ellipse, line, arrow, star, polygon, heart, speech bubble); rectangular, elliptical, lasso and magic-wand selection; transform (move, scale, rotate, flip); crop with thirds grid; rotate/flip canvas; offline AI-style subject cutout.
- **Smart filters** (non-destructive, editable at any time, live preview, favourites and recently used): brightness, contrast, exposure, gamma, saturation/vibrance, hue, temperature, tint, colour balance, vignette, film grain, Gaussian blur, unsharp mask, mosaic, posterize, invert.
- **History**: 80+ steps as scrollable timeline, undo/redo buttons, two-finger tap undo, three-finger tap redo (swappable), named snapshots and restore.
- **Touch DNA**: pinch zoom, two-finger pan, two-finger rotate with 90° snap, double-tap quick tool menu, long-press eyedropper, edge swipes (left tools, right layers, bottom filters), palm rejection, stylus-only mode, hover brush cursor, pen pressure for size/opacity, haptic feedback, tooltips.
- **Design**: four accessible mint-turquoise themes (Minze, Türkis, Aqua, Petrol), light/dark/auto, dynamic colour, large text, one-hand mode, adaptive phone and tablet layouts.
- **Languages**: English, Deutsch, Français, Español, Italiano, Português, Русский, 中文, 日本語, 한국어. German is fully translated; the other languages cover the main interface strings and fall back to English for the long tail.

## Architecture

```
app/src/main/java/com/photosam84/app/
 ├─ ui/        Compose screens, theme, EditorViewModel / HomeViewModel, panels
 ├─ domain/    models: Document, Layer, SmartFilter, BrushSettings, Tool, BlendMode
 ├─ data/      DocumentRepository, PsdCodec (8BPS), ProjectCodec (.pforge), RecentsStore, SettingsStore
 ├─ render/    EditorRenderer (OpenGL ES 3.0 compositor + stamp brush engine), EditorGLView (touch), Shaders, ViewState
 ├─ tools/     CpuTools (text, shapes, fill, gradient, transform bake)
 ├─ ai/        OfflineCutout (offline region-growing subject mask)
 ├─ di/        Hilt module
 └─ util/      (reserved)
```

Rendering is fully GPU accelerated: layers live in GL textures, strokes are stamped directly into the active layer texture, and compositing uses ping-pong framebuffers with a fragment-shader blend function so every blend mode, mask, clipping and smart filter works live on GPU. Export renders at full document resolution into an offscreen framebuffer.

## Build

Requirements: JDK 17+, Android SDK (compileSdk 36).

```
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Known limits

- `.dng` / RAW is opened through the platform decoders (device-dependent), not through libraw.
- Smart filters are applied on the GPU and are kept as parameters in projects and PSD layer metadata is not stored (PSD export writes layers, blend key, opacity, visibility, masks; smart filters are baked only into the flattened composite).
- The cutout is a fully offline colour-distance algorithm, not a neural model.
- Vector layers, SVG export, animation timeline, plugin sandbox, cloud sync and Stable Diffusion generative fill are not implemented in this release.
