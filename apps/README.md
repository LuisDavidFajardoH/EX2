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
