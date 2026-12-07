# ShadeRemote — Control Remoto Android para ShadeTube PC

Aplicación nativa para Android (**Kotlin + Jetpack Compose**) diseñada para conectarse por Wi-Fi a **ShadeTube** en Windows (`shadesofdeath/ShadeTube`) y controlar la reproducción de música desde tu teléfono.

## Características
- **Escáner QR Integrado (CameraX + ML Kit):** Escanea directamente el QR de `Settings › Phone remote` de ShadeTube en tu PC.
- **Radar Wi-Fi LAN + Conexión Directa:** Escaneo paralelo de red local o ingreso manual de `IP:Puerto` / URL con historial de PCs guardadas.
- **Control con Botones Físicos de Volumen:** Usa las teclas físicas `Vol +` y `Vol -` de tu celular para subir y bajar el volumen de ShadeTube en la PC.
- **Notificación y Pantalla de Bloqueo (`MediaSession`):** Pausa, reanuda o cambia de canción desde la pantalla de bloqueo de Android.
- **Compilación Automática en la Nube (GitHub Actions):** Genera el `.apk` directamente en GitHub sin instalar Android Studio.

## Cómo compilar el APK desde tu teléfono usando GitHub
1. Crea un repositorio nuevo en GitHub (`github.com/new`).
2. Sube todos los archivos de este proyecto (incluyendo la carpeta `.github/workflows/build-apk.yml`).
3. Ve a la pestaña **Actions** de tu repositorio en GitHub.
4. Espera ~2 minutos a que termine el flujo **Build ShadeRemote APK** y descarga **`ShadeRemote-v1.0-APK`** desde la sección **Artifacts** al final de la página.
5. Descomprime e instala `ShadeRemote-v1.0.apk` en tu Android.
