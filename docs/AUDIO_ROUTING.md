# VOICEMIX — arquitectura de salida de audio

## Objetivo y límite del sistema

VOICEMIX puede generar audio local y enviarlo a una **salida física seleccionada**. En Android estándar, una aplicación normal no puede convertir esa reproducción en una entrada virtual del micrófono de Roblox.

Por tanto, la ruta sin root soportable es:

1. VOICEMIX reproduce una señal local con ganancia controlada.
2. Android enruta esa señal a una salida física compatible (USB Audio o salida analógica).
3. Una interfaz/cable loopback compatible devuelve la señal a una entrada de micrófono real.
4. Roblox recibe esa entrada como audio del dispositivo de captura, sujeto a selección de micrófono, compatibilidad del adaptador, AEC y restricciones de Roblox.

No se garantiza que todos los teléfonos, adaptadores o configuraciones de Roblox admitan simultáneamente la salida y entrada descritas. Un cable TRRS pasivo no es universal; hay que comprobar el pinout, niveles y compatibilidad de la interfaz. Evitar conectar salidas de auriculares de nivel alto directamente a entradas de micrófono sin atenuación/aislamiento apropiados.

## APIs evaluadas

- `AudioPlaybackCaptureConfiguration`: captura playback de otras apps que permiten captura y cumplen las reglas de uso; no escribe en el `AudioRecord` de Roblox.
- `AudioRecord`: captura desde una fuente de entrada autorizada; una app normal no puede sustituir el flujo interno de captura de otra app.
- `AudioManager.getDevices(GET_DEVICES_OUTPUTS)`: enumera salidas físicas disponibles.
- `MediaPlayer.setPreferredDevice(AudioDeviceInfo)`: solicita salida preferida para un reproductor compatible. El enrutamiento final depende de Android, el dispositivo y el hardware.
- `AudioTrack`: permite generar PCM propio y solicitar baja latencia cuando el dispositivo/stream lo admite; no es una API de micrófono virtual. La primera implementación del motor usa `MediaPlayer` para decodificar los formatos importados y enrutar la reproducción; por ello no promete latencia mínima ni control de búfer de `AudioTrack`. Una futura ruta PCM puede añadir decodificación/resampling y `AudioTrack` de forma específica.
- `AudioFocus`: el modo superposición evita solicitar foco para no pedir a Android que pause/atenúe otras apps. No garantiza que Roblox no aplique su propio ducking, AEC o políticas del fabricante.

## Privilegios de sistema

Las rutas basadas en `AudioPolicy`, `AudioMix` o `REMOTE_SUBMIX` están restringidas por permisos privilegiados como `MODIFY_AUDIO_ROUTING` y/o `CAPTURE_AUDIO_OUTPUT`, según la API y el uso. Una app normal distribuida como APK no puede concedérselos a sí misma. Un hook en AudioFlinger, HAL o AudioRecord requeriría modificaciones de sistema/root y compatibilidad específica; no forma parte del flujo normal de VOICEMIX.

## Arquitectura implementada

- `VoiceMixAudioEngine`: motor local, reproducción concurrente de URIs, enumeración de salidas, selección preferida cuando MediaPlayer lo admite, ganancia maestra y política de no solicitar foco en modo superposición. Fuera del modo superposición solicita solo foco transitorio, no exclusivo.
- `AudioPlaybackService`: servicio foreground de tipo mediaPlayback, notificación persistente con acción Detener todo.
- La salida seleccionada es una ruta de audio de hardware, no un micrófono virtual.
- El motor no solicita AUDIOFOCUS_GAIN en modo superposición. La reproducción simultánea con Roblox sigue dependiendo del comportamiento del dispositivo y de sus políticas de audio.

## Ruta experimental con root

Solo como investigación separada: un módulo de sistema podría modificar la política de audio o integrar un endpoint de captura virtual a nivel de HAL/AudioFlinger. Esto exige root/firma de plataforma, varía por versión y fabricante, puede romper seguridad/estabilidad y no se incluye en el APK estándar.

## Verificación física

1. Conectar una interfaz USB de audio compatible que ofrezca salida y entrada simultáneas.
2. Seleccionar esa salida en VOICEMIX y conectar la salida a la entrada adecuada mediante un cable/interfaz con nivel y aislamiento apropiados.
3. En Android y Roblox, seleccionar el micrófono de esa interfaz si Roblox permite elegirlo.
4. Probar con volumen bajo y subir gradualmente; comprobar clipping, ruido, latencia, AEC y que la voz normal siga siendo inteligible.

No conectar salidas amplificadas a entradas de micrófono. La ganancia de software no sustituye la adaptación eléctrica del nivel de señal.
