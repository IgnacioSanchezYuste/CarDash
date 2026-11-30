# 🚗 CarDash

**Un panel de coche para Android que vive al lado de Google Maps.** La experiencia de Android Auto en la propia pantalla del móvil: Maps real en pantalla dividida y, junto a él, música, mensajes, llamadas y datos del coche. Tema oscuro, botones de 64 dp o más, todo a uno o dos toques.

![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202026.11-4285F4?logo=jetpackcompose&logoColor=white)
![Tests](https://img.shields.io/badge/tests-79%20en%20verde-brightgreen)
![Lint](https://img.shields.io/badge/lint-limpio-brightgreen)

---

## ✨ Funciones

| | |
|---|---|
| 🔌 **Modo coche** | Al conectar el Bluetooth del coche, CarDash se abre con Maps al lado, activa No molestar (opcional) y registra el viaje. Al desconectarlo, guarda dónde has aparcado, suma los km y se cierra. |
| 🎵 **Música** | Controla cualquier reproductor. Con Spotify, además, biblioteca, búsqueda por voz, cola, playlists fijadas en Inicio y gestos (deslizar = cambiar de canción, doble toque = pausa). |
| 💬 **Mensajes** | WhatsApp, Telegram, SMS… en un aviso encima de todo. Lectura en voz alta, respuesta por voz con confirmación y respuesta automática opcional. |
| 📞 **Llamadas** | Hasta 6 favoritos a un toque, llamada entrante a pantalla completa y franja de llamada en curso. |
| 🧭 **Conducción** | Próximo giro de Maps o Waze, velocímetro con el límite de la vía, compartir la llegada por SMS, dónde aparcaste, próximo evento del calendario, gasolinera más barata y el tiempo. |
| 🔧 **Coche** | Datos del motor con un OBD-II ELM327 (solo lectura), mantenimiento (ITV, seguro, aceite…), diario de viajes y gasolineras cercanas. |
| 🌙 **Pantalla** | Siempre encendida mientras CarDash está visible. Modo noche automático según la puesta de sol, o fijo. |

## 🚀 Empezar

**Requisitos:** JDK 17 y Android SDK con la plataforma `android-37.2`.

```bash
echo "sdk.dir=/ruta/a/Android/Sdk" > local.properties

./gradlew assembleDebug          # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # 79 tests en la JVM
./gradlew lintDebug
```

> En Windows usa `gradlew.bat` o Git Bash, con `JAVA_HOME` apuntando al JDK 17.

**Primer uso:**

1. Abre CarDash y concede el **acceso a notificaciones**: el onboarding te lleva al interruptor. Si instalaste el APK a mano, primero tienes que permitir los ajustes restringidos ([cómo](docs/PRIVACY.md#ajuste-restringido-android-13)).
2. En **Coche → Ajustes → Permisos**, concede lo que quieras usar: ubicación, Bluetooth, llamadas, SMS y calendario.
3. En **Coche → Ajustes**, elige el Bluetooth del coche y, si tienes uno, el adaptador OBD-II.
4. En **Música**, pulsa *Conectar con Spotify* (requiere Premium).

## 📚 Documentación

| Documento | Contenido |
|---|---|
| [Arquitectura](docs/ARCHITECTURE.md) | Capas, paquetes, flujos principales y tests |
| [Permisos y privacidad](docs/PRIVACY.md) | Para qué sirve cada permiso y qué datos van a cada servicio |
| [Limitaciones](docs/LIMITATIONS.md) | Pantalla dividida, Maps, Spotify, OBD y lo que aún no se ha probado |
| [Changelog](CHANGELOG.md) | Historial de versiones |

## 🧱 Stack

Kotlin 2.4.21 · Jetpack Compose (BOM 2026.11.01) · Hilt 2.60.1 · DataStore · Coroutines/Flow · Spotify App Remote 0.8.0 + spotify-auth 2.1.0 · AGP 9.5.3 · Gradle 9.9.2 · minSdk 29 · targetSdk 37 · compileSdk 37.2

Todas las versiones están en [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

## 🧭 Convenciones

- Tema oscuro y botones de **64 dp como mínimo**.
- Cualquier acción a **dos toques como máximo**.
- Nombres en inglés y comentarios en español.
- Cada cambio deja el proyecto compilando, sin TODOs.
