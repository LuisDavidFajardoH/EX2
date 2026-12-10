# Apps extra para la pantalla

## SmartTube (YouTube sin Google Services)
- Archivo: `smarttube_stable.apk` — SmartTube 32.80 (org.smarttube.stable), universal (arm64-v8a + armeabi-v7a), minSdk 17.
- Origen: release oficial `https://github.com/yuliskov/SmartTubeNext/releases/download/latest/smarttube_stable.apk`
- SHA-256: `a91a1412dc43a2ae4fd2a1ab836fcbb9a0196cf45df17d3ee5d69ef491a4f28a`
- Firmado por el autor (CN=Yurii L, O=SmartTube). No se modificó.
- Instalar: `adb connect <ip>:5555` y `adb install -r apps/smarttube_stable.apk` (o `Instalar SmartTube.bat` del ZIP de Windows).
- Está pensada para Android TV (control con flechas); en pantalla táctil puede ser torpe.

## Firefox (navegador con motor propio)
- La pantalla no tiene WebView del sistema, así que el navegador integrado no funciona; Firefox trae su propio motor (GeckoView) y no usa Google Services.
- No se guarda en el repo (139 MB > límite de GitHub): `apps.json` apunta al APK oficial en archive.mozilla.org y la app verifica el SHA-256.
- Firefox 162.0 arm64, minSdk 26, firmado por Mozilla Corporation. SHA-256: `975c78fb3d2669750a83751ba5bd23c8d5a57b225e424980c5cedcc2f1cc818e`

## VLC (reproductor de video)
- VLC para Android 3.7.1, arm64, minSdk 17. Descarga oficial de VideoLAN (get.videolan.org), sin modificar; firmado por VideoLAN (Jean-Baptiste Kempf). El catálogo la baja directo de VideoLAN y la app verifica el hash antes de instalar.
- SHA-256: `bea9ea0cdecfd8f461ef305d2afe5d1ac1459cfb9156acce2f615788a486de74`
- Para qué sirve aquí: reproduce MKV, audio AC3/E-AC3/DTS por software, subtítulos SRT y varias pistas de audio, que el reproductor de VIDEOS no hace.
