# VoiceMix — diseño de enrutamiento de micrófono en Android

## Objetivo
Reproducir clips desde VoiceMix y hacer que el audio llegue a la entrada de micrófono que utiliza otra aplicación, sin root y sin modificar el sistema operativo.

## Límite técnico
Las API públicas de Android no permiten que una aplicación normal cree un dispositivo de micrófono virtual global ni inyecte audio arbitrario en la entrada de micrófono de otras aplicaciones. AudioPlaybackCapture hace lo contrario: captura ciertas reproducciones de otras aplicaciones bajo consentimiento y sujeto a restricciones; no convierte VoiceMix en un micrófono del sistema.

Por eso no prometemos un “micrófono virtual universal” basado únicamente en Kotlin y el SDK público de Android.

## Ruta viable para prototipar
1. Motor de clips nativo con control de latencia.
2. Selección de salida disponible (altavoz, auriculares o USB cuando Android exponga el dispositivo).
3. Modo de interfaz externa: probar interfaces USB que tengan loopback o mezcla de monitorización y presenten esa mezcla como entrada USB.
4. Matriz de pruebas con aplicaciones de destino reales. El resultado depende del teléfono, la versión de Android, la interfaz y la app receptora.

## Límites de seguridad y privacidad
- No afirmar compatibilidad universal antes de probarla.
- No usar Accesibilidad como sustituto de una API de audio.
- No capturar ni transmitir el micrófono sin una acción y consentimiento explícitos.

## Próxima etapa
Añadir detección de dispositivos USB y control de audio de baja latencia; después validar las rutas de entrada con pruebas reproducibles.
