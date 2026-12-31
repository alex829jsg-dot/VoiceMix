# VoiceMix Assets

Paquete de recursos multimedia listo para subir a GitHub e integrar en la aplicación **VoiceMix**.

## Estructura del paquete

```text
voicemix-assets/
├── assets/
│   ├── icons/
│   │   └── voicemix_avatar.jpg      # Icono / avatar cuadrado (736x736)
│   └── splash/
│       └── voicemix_intro.mp4       # Animación de inicio / splash (360x640, 8 s, con audio)
├── manifest.json                    # Metadatos técnicos en JSON
└── README.md                        # Esta guía
```

## Especificaciones técnicas

| Archivo | Uso sugerido | Formato / Códec | Resolución | Duración | Tamaño |
|---|---|---|---|---|---|
| `assets/splash/voicemix_intro.mp4` | Pantalla de carga / intro | MP4 (H.264 + AAC) | 360 × 640 (9:16) | 8.0 s (24 fps) | ~2.0 MB |
| `assets/icons/voicemix_avatar.jpg` | Icono / avatar de la app | JPEG (RGB) | 736 × 736 (1:1) | — | ~71 KB |

## Cómo subirlo a GitHub

1. Descomprime `voicemix-assets.zip`.
2. Abre tu repositorio en GitHub.
3. Haz clic en **Add file → Upload files**.
4. Arrastra la carpeta `assets/` (y si quieres, `manifest.json` y `README.md`) y pulsa **Commit changes**.

> **Alternativa con Git:** copia `assets/` y `manifest.json` en la raíz de tu repo y ejecuta:
> ```bash
> git add assets/ manifest.json README.md
> git commit -m "Add VoiceMix splash video and avatar assets"
> git push
> ```

## Nota para ChatGPT

Usa las rutas relativas definidas en `manifest.json`:
- Video de inicio: `assets/splash/voicemix_intro.mp4` (vertical 9:16, incluye audio AAC).
- Icono/avatar: `assets/icons/voicemix_avatar.jpg` (cuadrado 1:1).
