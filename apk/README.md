# Sanidad Vegetal · APK Android

Aplicación Android (Capacitor 8) que abre la app publicada en https://didpalmares.github.io/Sanidad/ y agrega:

- **Registro protegido del recorrido** (`RecorridoService.java`, `RecorridoPlugin.java` «Recorrido», `VigiaReceiver.java`): servicio de ubicación en primer plano que guarda cada punto en `files/recorrido/<jornada>.jsonl`; la App web los recupera con `puntos({jornada,desde})` aunque Android haya dormido la página. Una alarma exacta (`setAlarmClock`, cada 60 s) avisa con vibración, voz y notificación si pasa más de 1 minuto sin GPS y reanuda el servicio si Android lo cerró. Eventos (inicio, sin GPS, reinicios) en `<jornada>_eventos.jsonl`.
- **Modo jornada** (`JornadaPlugin.java` «Jornada»): App encima de la pantalla de bloqueo y pantalla siempre encendida durante la jornada; si se presiona el botón de encendido la vuelve a encender (`ACQUIRE_CAUSES_WAKEUP`) y quita el bloqueo sin PIN; fija la App (`startLockTask`); modo ahorro con brillo mínimo y desbloqueo con subir volumen 2 s; bajar volumen sostenido 10 s finaliza la jornada (vibra al empezar, a los 5 s y al finalizar; evento `finalizar`) (`MainActivity.dispatchKeyEvent`).
- **Hora real del GPS** (APK 1.0.12): el recorrido nativo guarda la hora del GPS (`Location.getTime()`) y el desfase del celular (`off`); `Recorrido.reloj()` devuelve el desfase para corregir la hora de la App.
- GPS en segundo plano de respaldo para la App con APK antiguas (`@capacitor-community/background-geolocation`).
- Voz nativa de Android (`@capacitor-community/text-to-speech`).
- Permiso de notificaciones (`@capacitor/local-notifications`).
- Reconocimiento de voz sin conexión con **Vosk** (`VoskPlugin.java`, `com.alphacephei:vosk-android`) para el diagnóstico por voz. El modelo de español (`vosk-model-small-es-0.42`, ~40 MB) se descarga la primera vez que se activa.

Descarga (última versión): https://github.com/didpalmares/Sanidad/releases/latest/download/SanidadVegetal.apk

La versión (`1.0.N`) se agrega al agente de usuario (`SanidadVegetalAPK/1 v1.0.N`) al compilar; la app la muestra en Menú → App Android y avisa cuando hay una más nueva en Releases.

Compilación: `.github/workflows/apk.yml` (GitHub Actions) en cada cambio dentro de `apk/`, firmada con los secretos
`SANIDAD_KEYSTORE_B64` y `SANIDAD_KEYSTORE_PASS`. Los cambios de la app web llegan a la APK sin recompilar.
